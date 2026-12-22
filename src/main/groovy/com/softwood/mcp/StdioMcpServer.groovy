package com.softwood.mcp

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.annotation.JsonInclude
import com.softwood.mcp.controller.McpController
import com.softwood.mcp.event.McpRequestEvent
import com.softwood.mcp.event.McpRequestEvent.Stage
import com.softwood.mcp.model.McpRequest
import com.softwood.mcp.model.McpResponse
import com.softwood.mcp.support.JsonRpcWriter
import com.softwood.mcp.support.LogCleaner
import com.softwood.mcp.support.McpHeartbeat
import com.softwood.mcp.support.Sanitizer
import groovy.transform.CompileStatic
import groovy.util.logging.Slf4j
import org.springframework.boot.CommandLineRunner
import org.springframework.boot.ExitCodeGenerator
import org.springframework.boot.SpringApplication
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.context.ApplicationContext
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component

import java.util.function.IntConsumer

/**
 * STDIO MCP Server - reads JSON-RPC from stdin, writes responses to stdout.
 *
 * Responsibilities (this class only handles the read loop + event publishing):
 *   - Sanitization         → Sanitizer
 *   - JSON-RPC output      → JsonRpcWriter
 *   - Log cleanup          → LogCleaner
 *   - Lifecycle events     → McpRequestEvent / McpDiagnosticsListener
 *
 * v0.0.5: Refactored from 357 lines to ~150. Support classes extracted.
 *         Added request lifecycle events for stall diagnosis.
 * v0.7.17: On EOF/stdin-close, call SpringApplication.exit() then System.exit() to ensure
 *          all @PreDestroy hooks fire (UsageTracker flush, ServerLifecycleService child
 *          process teardown) before JVM exits. Prevents stray java processes after
 *          Claude Desktop closes.
 */
@Component
@ConditionalOnProperty(name = "mcp.mode", havingValue = "stdio")
@Slf4j
@CompileStatic
class StdioMcpServer implements CommandLineRunner {

    private static final boolean DEBUG = System.getenv("MCP_DEBUG") != null

    /**
     * What terminating the JVM means in production. Held as a field, not called inline, purely so
     * that a spec can drive the real read loop to EOF and assert the exit path fired without
     * killing the test runner. See StdioMcpServerEofShutdownSpec.
     *
     * FS 0.9.22: this server has shut down correctly on EOF since v0.7.17 and needed no fix. The
     * seam and its spec exist because AW did NOT - it logged an EOF message, returned from
     * CommandLineRunner.run() and left the JVM resident, which went unnoticed until two AW
     * instances survived a Claude Desktop auto-update on 2026-09-09. Nothing in any of the three
     * servers tested this path. The guard is identical in all three so none can drift into AW's
     * state unobserved again.
     */
    static final IntConsumer DEFAULT_EXIT_ACTION = new IntConsumer() {
        @Override
        void accept(int code) { System.exit(code) }
    }

    /** Replaced only by tests. Restore to DEFAULT_EXIT_ACTION in cleanup. */
    static volatile IntConsumer exitAction = DEFAULT_EXIT_ACTION

    private final McpController mcpController
    private final ApplicationEventPublisher eventPublisher
    private final ApplicationContext applicationContext
    private final ObjectMapper objectMapper = new ObjectMapper()
        .setSerializationInclusion(JsonInclude.Include.NON_NULL)
    private final JsonRpcWriter writer = new JsonRpcWriter()

    /** Align kit 2026-09-25: source of the tools/list_changed signal. Optional; null in the EOF spec. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    com.softwood.mcp.service.ToolDescriptionRegistry toolDescriptionRegistry

    void setToolDescriptionRegistry(com.softwood.mcp.service.ToolDescriptionRegistry r) { this.toolDescriptionRegistry = r }

    static final String LIST_CHANGED = 'notifications/tools/list_changed'
    private final java.util.concurrent.atomic.AtomicBoolean startupNudgeSent = new java.util.concurrent.atomic.AtomicBoolean(false)

    /** One JSON-RPC notification line on stdout: no id, so the client does not answer it. */
    private void sendListChanged() {
        if (subscriptions.unsolicitedAllowed()) writer.sendResponse([jsonrpc: '2.0', method: LIST_CHANGED] as Map<String, Object>)
        for (Map<String, Object> n : subscriptions.listChanged()) writer.sendResponse(n)
    }

    /** MCP 2026-07-28: who asked, on this pipe, to be told about tool-list changes. */
    private final com.softwood.mcp.controller.ListenSubscriptions subscriptions = new com.softwood.mcp.controller.ListenSubscriptions()

    /**
     * subscriptions/listen stays open, so it is answered with a notification rather than a result.
     * @return true when the request was dealt with here
     */
    private boolean handledAsSubscription(McpRequest request) {
        boolean modern = request.id != null && com.softwood.mcp.controller.ModernProtocol.isModern(
            request.method, request.params, McpController.legacyVersions())
        subscriptions.saw(request.method, modern)
        if (request.method == 'notifications/cancelled') subscriptions.cancel(request.params)
        if (!modern || request.method != com.softwood.mcp.controller.ModernProtocol.LISTEN) return false
        Object answer = McpController.modernRefusal(request) ?: subscriptions.open(request.id, request.params, true)
        writer.sendResponse(answer)
        return true
    }

    StdioMcpServer(McpController mcpController, ApplicationEventPublisher eventPublisher,
                   ApplicationContext applicationContext) {
        this.mcpController = mcpController
        this.eventPublisher = eventPublisher
        this.applicationContext = applicationContext
    }

    @Override
    void run(String... args) {
        LogCleaner.clearLogsOnStartup()

        debugLog("Starting MCP stdio server v0.0.5...")

        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in, java.nio.charset.StandardCharsets.UTF_8), 1024 * 1024)  // v0.8.6: 1MB buffer; v0.8.39: explicit UTF-8 charset -- default JVM charset (Cp1252 on Windows) corrupts U+2192 and other non-Latin-1 Unicode in tool params
        int requestCount = 0

        // Log when server is ready for input
        log.info("STDIO server ready, waiting for input...")

        // FS 0.9.20: a server receiving nothing logs nothing, which is why the 2026-09-08
        // tool-list drops were invisible in every log we had. See McpHeartbeat.
        McpHeartbeat.start('filesystem', '0.9.23')

        // Align kit 2026-09-25: a description change found by the registry poll is announced here.
        toolDescriptionRegistry?.addChangeListener({ -> sendListChanged() } as Runnable)

        try {
            while (true) {
                String line
                try {
                    // Check for available input with a polling approach for diagnostics
                    if (!reader.ready()) {
                        log.trace("Waiting for input...")
                    }
                    line = reader.readLine()
                } catch (IOException e) {
                    debugLog("Error reading input: ${Sanitizer.sanitize(e.message)}")
                    break
                }

                if (line == null) {
                    debugLog("EOF received, shutting down")
                    break
                }

                line = line.trim()
                if (line.isEmpty()) continue

                requestCount++
                McpHeartbeat.recordRequest()
                long startNanos = System.nanoTime()
                int payloadSize = line.length()

                debugLog("Request ${requestCount} (${payloadSize}B): ${line.take(200)}${payloadSize > 200 ? '...' : ''}")
                publishEvent(Stage.RECEIVED, null, null, null, requestCount, startNanos, payloadSize)

                // --- Parse ---
                McpRequest request
                Object requestId = "unknown-${requestCount}" as String
                String method = null
                String toolName = null

                try {
                    request = objectMapper.readValue(line, McpRequest.class)
                    // FS 0.9.76: != null, not Groovy truth -- id 0 is a valid JSON-RPC id.
                    requestId = request.id != null ? request.id : requestId
                    method = request.method
                    toolName = request.params?.name as String
                    publishEvent(Stage.PARSED, requestId, method, toolName, requestCount, startNanos, payloadSize)
                } catch (Exception e) {
                    debugLog("Parse error: ${Sanitizer.sanitize(e.message)}")
                    publishEvent(Stage.ERROR, requestId, null, null, requestCount, startNanos, payloadSize, 0, Sanitizer.sanitize(e.message))
                    // FS 0.9.76: JSON-RPC answers a request it could not parse with id null; requestId here is only
                    // the synthetic telemetry label "unknown-<n>", which no client sent.
                    writer.sendError(null, -32700, "Parse error: ${Sanitizer.sanitize(e.message)}")
                    continue
                }

                // --- Dispatch ---
                // v0.0.6: Extract tool args for efficiency tracking
                Map<String, Object> toolArgs = (method == 'tools/call')
                    ? (request.params?.arguments as Map<String, Object>) : null

                try {
                    if (handledAsSubscription(request)) continue
                    publishEvent(Stage.DISPATCHED, requestId, method, toolName, requestCount, startNanos, payloadSize, 0, null, toolArgs)

                    // FS 0.9.73 (d): the heartbeat names what this thread is busy with -- while it is, nothing
                    // else is read, and "client has sent nothing" was the wrong reading of that silence.
                    McpHeartbeat.begin("req#${requestCount} ${method}" + (toolName ? "/${toolName}" : '') as String)
                    McpResponse response
                    try {
                        response = mcpController.handleRequest(request)
                    } finally {
                        McpHeartbeat.end()
                    }

                    if (response == null) {
                        debugLog("Notification, no response")
                        // Startup nudge: a client that cached an older list re-fetches it now.
                        if (method == 'notifications/initialized' && startupNudgeSent.compareAndSet(false, true)) {
                            sendListChanged()
                        }
                        continue
                    }

                    publishEvent(Stage.COMPLETED, requestId, method, toolName, requestCount, startNanos, payloadSize, 0, null, toolArgs)

                    int responseSize = writer.sendResponse(response)
                    long elapsedMs = (long)((System.nanoTime() - startNanos) / 1_000_000L)

                    publishEvent(Stage.SENT, requestId, method, toolName, requestCount, startNanos, payloadSize, responseSize, null, toolArgs)
                    debugLog("Request ${requestCount} done in ${elapsedMs}ms (in=${payloadSize}B out=${responseSize}B)")

                } catch (SecurityException e) {
                    handleError(e, requestId, request?.id, method, toolName, requestCount, startNanos, payloadSize, -32001, "Security error")
                } catch (FileNotFoundException e) {
                    handleError(e, requestId, request?.id, method, toolName, requestCount, startNanos, payloadSize, -32002, "File not found")
                } catch (IllegalArgumentException e) {
                    handleError(e, requestId, request?.id, method, toolName, requestCount, startNanos, payloadSize, -32602, "Invalid params")
                } catch (Throwable t) {
                    handleError(t, requestId, request?.id, method, toolName, requestCount, startNanos, payloadSize, -32603, t.class.simpleName)
                }
            }
        } catch (Throwable t) {
            debugLog("Fatal: ${t.class.simpleName}: ${Sanitizer.sanitize(t.message)}")
            t.printStackTrace(System.err)
        } finally {
            debugLog("Stdio server stopped after ${requestCount} requests")
            triggerCleanShutdown()
        }
    }

    /**
     * Trigger a clean Spring shutdown so all @PreDestroy hooks fire:
     *   - UsageTracker.shutdown()  -> flush stats to SQLite
     *   - ServerLifecycleService.stopAllOnShutdown() -> kill child processes
     *
     * SpringApplication.exit() runs the Spring shutdown sequence.
     * System.exit() then ensures the JVM actually terminates even if
     * non-daemon threads (virtual thread pools, etc.) are still alive.
     *
     * Without this, returning from CommandLineRunner.run() leaves the
     * Spring context alive, child processes orphaned, and the JVM hanging
     * until Claude Desktop force-kills it.
     */
    private void triggerCleanShutdown() {
        log.info('STDIO server EOF - triggering clean Spring shutdown')
        try {
            int exitCode = SpringApplication.exit(applicationContext, [] as ExitCodeGenerator[])
            log.info('Spring context closed cleanly (exitCode={})', exitCode)
            exitAction.accept(exitCode)
        } catch (Exception e) {
            log.warn('Clean shutdown failed, forcing exit: {}', e.message)
            exitAction.accept(1)
        }
    }

    /**
     * @param requestId the telemetry label (the request id, or "unknown-<n>")
     * @param wireId    the id exactly as the client sent it -- what the response must echo (FS 0.9.76: it was the
     *                  label cast to String, so a numeric id survived only through JsonRpcWriter's digit coercion and a
     *                  string id that looked numeric came back as a number)
     */
    private void handleError(Throwable error, Object requestId, Object wireId, String method, String toolName,
                             int requestNumber, long startNanos, int payloadSize, int code, String prefix) {
        String msg = Sanitizer.sanitize(error.message ?: 'Unknown error')
        debugLog("${prefix}: ${msg}")
        publishEvent(Stage.ERROR, requestId, method, toolName, requestNumber, startNanos, payloadSize, 0, msg)
        writer.sendError(wireId, code, "${prefix}: ${msg}")
    }

    private void publishEvent(Stage stage, Object requestId, String method, String toolName,
                              int requestNumber, long startNanos, int payloadSize = 0,
                              int responseSize = 0, String errorMessage = null,
                              Map<String, Object> toolArgs = null) {
        try {
            eventPublisher.publishEvent(new McpRequestEvent(
                this, stage, requestId, method, toolName, requestNumber, startNanos,
                payloadSize, responseSize, errorMessage, toolArgs
            ))
        } catch (Exception e) {
            debugLog("Event publish failed: ${e.message}")
        }
    }

    private static void debugLog(String message) {
        if (DEBUG) {
            try {
                System.err.println("[${java.time.LocalTime.now()}] MCP: ${message}")
                System.err.flush()
            } catch (Exception ignored) {}
        }
    }
}
