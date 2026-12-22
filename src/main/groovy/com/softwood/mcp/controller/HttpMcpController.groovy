package com.softwood.mcp.controller

import com.softwood.mcp.model.McpRequest
import com.softwood.mcp.model.McpResponse
import groovy.transform.CompileStatic
import groovy.util.logging.Slf4j
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter

import jakarta.servlet.http.HttpServletRequest
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * HTTP transport endpoint for the filesystem server.
 *
 * MCP 2026-07-28 (stateless) and the 2025-03-26 Streamable HTTP transport share POST /mcp. A 2026-07-28 request is
 * recognised by its body or its MCP-Protocol-Version header and answered by {@link #handleModern}; the rest of this
 * comment describes the older one:
 *   POST /mcp  — JSON-RPC dispatch. On 'initialize': issues Mcp-Session-Id header.
 *                Subsequent requests must include Mcp-Session-Id or receive 400.
 *   GET  /mcp  — Opens SSE stream on the unified endpoint for clients that want
 *                server-push. Claude Desktop/CC uses POST-only; GET provided for
 *                spec compliance and future streaming tool responses.
 *
 * Legacy SSE transport (GET /sse + POST /message) kept in McpSseController for
 * backward compat during transition. Do not remove until Desktop bug #31864 fixed
 * and Streamable HTTP confirmed working end-to-end.
 *
 * Protocol negotiation is CLIENT-DRIVEN: client POSTs InitializeRequest to /mcp;
 * success = Streamable HTTP; 4xx = fall back to legacy SSE. No server logic needed.
 *
 * Origin validation: null origin allowed (Claude Desktop/CC don't send one for
 * localhost servers). Non-localhost origins rejected with 403 to prevent DNS rebinding.
 *
 * Always registered when web context is active. STDIO safety guaranteed by
 * web-application-type=none in the stdio Spring profile.
 *
 * v0.8.5: Added Streamable HTTP transport — replaces SSE-only transport as primary
 * HTTP channel for Claude Desktop 1.2+ and Claude Code.
 */
@RestController
@Slf4j
@CompileStatic
class HttpMcpController {

    private static final long SSE_TIMEOUT_MS     = 30 * 60 * 1000L
    private static final long HEARTBEAT_INTERVAL = 30L

    private static final Set<String> TRUSTED_ORIGINS = [
        'http://localhost', 'https://localhost',
        'http://127.0.0.1', 'https://127.0.0.1',
        'http://[::1]',     'https://[::1]'
    ] as Set<String>

    @Autowired McpController mcpController

    /** Align kit 2026-09-25: this controller already has a server-to-client stream (GET /mcp), so a
     *  description change is pushed on it. POST-only clients rely on capabilities.tools.listChanged. */
    @Autowired(required = false)
    com.softwood.mcp.service.ToolDescriptionRegistry toolDescriptionRegistry

    @jakarta.annotation.PostConstruct
    void registerListChanged() {
        toolDescriptionRegistry?.addChangeListener({ -> broadcastListChanged() } as Runnable)
    }

    /** Sends notifications/tools/list_changed to every open SSE stream; drops dead ones. */
    int broadcastListChanged() {
        String json = '{"jsonrpc":"2.0","method":"notifications/tools/list_changed"}'
        int sent = 0
        List<String> dead = []
        sseEmitters.each { String sid, SseEmitter emitter ->
            try {
                emitter.send(SseEmitter.event().name('message').data(json, MediaType.APPLICATION_JSON))
                sent++
            } catch (Exception ignored) {
                dead << sid
            }
        }
        dead.each { sseEmitters.remove(it) }
        return sent
    }

    /** All known Streamable HTTP session IDs (POST-only + SSE) */
    private final Set<String> knownSessions = Collections.newSetFromMap(new ConcurrentHashMap<>())
    /** Active SSE emitters for GET /mcp streaming clients: sessionId -> SseEmitter */
    private final Map<String, SseEmitter> sseEmitters = new ConcurrentHashMap<>()

    private final ScheduledExecutorService heartbeatScheduler =
        Executors.newSingleThreadScheduledExecutor { Runnable r ->
            Thread t = new Thread(r, 'mcp-streamable-heartbeat')
            t.daemon = true
            t
        }

    HttpMcpController() {
        heartbeatScheduler.scheduleAtFixedRate({
            List<String> dead = []
            sseEmitters.each { String sid, SseEmitter emitter ->
                try {
                    emitter.send(SseEmitter.event().comment('ping'))
                } catch (Exception ignored) {
                    dead << sid
                }
            }
            dead.each { sseEmitters.remove(it) }
        } as Runnable, HEARTBEAT_INTERVAL, HEARTBEAT_INTERVAL, TimeUnit.SECONDS)
    }

    // -------------------------------------------------------------------------
    // POST /mcp  — Streamable HTTP primary channel
    // -------------------------------------------------------------------------

    @PostMapping(value = '/mcp',
                 consumes = MediaType.APPLICATION_JSON_VALUE,
                 produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> handleRequest(
            @RequestBody McpRequest request,
            @RequestHeader(value = 'Mcp-Session-Id', required = false) String sessionId,
            HttpServletRequest servletRequest) {

        ResponseEntity<McpResponse> originDenied = checkOrigin(servletRequest)
        if (originDenied) return originDenied

        ResponseEntity<?> modern = handleModern(request, servletRequest)
        if (modern != null) return modern

        boolean isInitialize = (request.method == 'initialize')

        if (isInitialize) {
            String newSessionId = UUID.randomUUID().toString()
            log.info('Streamable HTTP: initialize — issuing session {}', newSessionId)
            knownSessions.add(newSessionId)
            McpResponse response = mcpController.handleRequest(request)
            return ResponseEntity.ok()
                .header('Mcp-Session-Id', newSessionId)
                .body(response)
        }

        if (!sessionId) {
            log.debug('Streamable HTTP: missing Mcp-Session-Id on {} request', request.method)
            return ResponseEntity.badRequest()
                .body(McpResponse.protocolError(request.id, -32600, 'Missing Mcp-Session-Id header'))
        }
        if (!knownSessions.contains(sessionId)) {
            log.debug('Streamable HTTP: unknown Mcp-Session-Id {} on {} request', sessionId, request.method)
            return ResponseEntity.badRequest()
                .body(McpResponse.protocolError(request.id, -32600, 'Unknown Mcp-Session-Id'))
        }

        log.debug('Streamable HTTP POST: method={} session={}', request.method, sessionId)
        // FS 0.9.59: THIS is the route AW's mcp.tool_call uses. 0.9.58 read X-Mcp-Caller-Session only on
        // McpController's POST / and was proven there, but /mcp delegated to the one-argument form, so the
        // header never arrived live: the first flow call after the install still filed as 'unknown'.
        String callerSession = servletRequest?.getHeader(McpController.CALLER_SESSION_HEADER)
        // FS 0.9.95: and the AW run/node the call is for (X-Aw-Run / X-Aw-Node) -- same route, same lesson as 0.9.59.
        McpResponse response = mcpController.handleRequest(request, callerSession,
            servletRequest?.getHeader(com.softwood.mcp.service.AwCallContext.RUN_HEADER),
            servletRequest?.getHeader(com.softwood.mcp.service.AwCallContext.NODE_HEADER),
            // WP3 (decision 389): the run's start, for PLAN-GATE's same-batch check on a flow node's ask.
            servletRequest?.getHeader(com.softwood.mcp.service.AwCallContext.RUN_STARTED_HEADER))
        return ResponseEntity.ok()
            .header('Mcp-Session-Id', sessionId)
            .body(response)
    }

    /**
     * A 2026-07-28 request, or null when the request belongs to an older revision. No transport session is read or
     * minted. Nothing is pushed over a modern POST, so subscriptions/listen agrees to nothing and closes.
     */
    private ResponseEntity<?> handleModern(McpRequest request, HttpServletRequest http) {
        List<String> legacy = McpController.legacyVersions()
        Map<String, Object> bad = ModernProtocol.checkHeaders(request.method, request.params, legacy,
            http?.getHeader('MCP-Protocol-Version'), http?.getHeader('Mcp-Method'), http?.getHeader('Mcp-Name'))
        if (bad != null) return ResponseEntity.status(400).body(McpController.modernError(request.id, bad))
        if (request.id == null || !ModernProtocol.isModern(request.method, request.params, legacy)) return null
        bad = TaskProtocol.checkHeader(request.method, request.params, http?.getHeader('Mcp-Name'))
        if (bad != null) return ResponseEntity.status(400).body(McpController.modernError(request.id, bad))
        McpResponse refused = McpController.modernRefusal(request)
        if (refused != null) return ResponseEntity.status(TaskProtocol.httpStatus(refused.error.code)).body(refused)
        if (request.method == ModernProtocol.LISTEN) {
            Map ack = new ListenSubscriptions().open(request.id, request.params, false)
            Map end = [jsonrpc: '2.0', id: request.id, result: ListenSubscriptions.closed(request.id)]
            String events = [ack, end].collect { 'event: message\ndata: ' + groovy.json.JsonOutput.toJson(it) + '\n\n' }.join('')
            return ResponseEntity.ok().contentType(MediaType.TEXT_EVENT_STREAM).body(events)
        }
        McpResponse response = mcpController.handleRequest(request, http?.getHeader(McpController.CALLER_SESSION_HEADER),
            http?.getHeader(com.softwood.mcp.service.AwCallContext.RUN_HEADER),
            http?.getHeader(com.softwood.mcp.service.AwCallContext.NODE_HEADER),
            http?.getHeader(com.softwood.mcp.service.AwCallContext.RUN_STARTED_HEADER))
        boolean unknown = response?.error != null && response.error.code == ModernProtocol.METHOD_NOT_FOUND
        return ResponseEntity.status(unknown ? 404 : 200).body(response)
    }

    // -------------------------------------------------------------------------
    // GET /mcp  — Streamable HTTP SSE channel (spec compliance + future streaming)
    // -------------------------------------------------------------------------

    @GetMapping(value = '/mcp', produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter openStream(
            @RequestHeader(value = 'Mcp-Session-Id', required = false) String sessionId,
            HttpServletRequest servletRequest) {

        String origin = servletRequest.getHeader('Origin')
        if (origin != null && !isTrustedOrigin(origin)) {
            log.warn('Streamable HTTP GET: rejected Origin={}', origin)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Origin not permitted: ${origin}")
        }

        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS)

        if (sessionId && knownSessions.contains(sessionId)) {
            sseEmitters.put(sessionId, emitter)
            log.info('Streamable HTTP: GET stream attached to existing session {}', sessionId)
        } else {
            String newSessionId = UUID.randomUUID().toString()
            knownSessions.add(newSessionId)
            sseEmitters.put(newSessionId, emitter)
            log.info('Streamable HTTP: GET stream opened, new session {}', newSessionId)
            try {
                emitter.send(SseEmitter.event()
                    .name('session')
                    .data(newSessionId))
            } catch (Exception e) {
                log.error('Streamable HTTP: failed to send session event: {}', e.message)
                knownSessions.remove(newSessionId)
                sseEmitters.remove(newSessionId)
                emitter.completeWithError(e)
                return emitter
            }
        }

        emitter.onCompletion {
            sseEmitters.entrySet().removeIf { it.value.is(emitter) }
        }
        emitter.onTimeout {
            log.debug('Streamable HTTP: SSE stream timed out')
            sseEmitters.entrySet().removeIf { it.value.is(emitter) }
        }
        emitter.onError { Throwable e ->
            log.debug('Streamable HTTP: SSE stream error: {}', e.message)
            sseEmitters.entrySet().removeIf { it.value.is(emitter) }
        }

        return emitter
    }

    // -------------------------------------------------------------------------
    // Private helpers
    // -------------------------------------------------------------------------

    private ResponseEntity<McpResponse> checkOrigin(HttpServletRequest request) {
        String origin = request.getHeader('Origin')
        if (origin != null && !isTrustedOrigin(origin)) {
            log.warn('Streamable HTTP POST: rejected Origin={}', origin)
            return ResponseEntity.status(403)
                .body(McpResponse.protocolError(null, -32600, "Origin not permitted: ${origin}"))
        }
        return null
    }

    private boolean isTrustedOrigin(String origin) {
        String normalised = origin?.endsWith('/') ? origin[0..-2] : origin
        if (!normalised) return true
        return TRUSTED_ORIGINS.any { normalised.startsWith(it) }
    }
}
