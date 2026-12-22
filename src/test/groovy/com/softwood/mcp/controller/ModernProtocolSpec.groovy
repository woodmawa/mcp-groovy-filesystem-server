package com.softwood.mcp.controller

import com.softwood.mcp.StdioMcpServer
import com.softwood.mcp.model.McpRequest
import com.softwood.mcp.model.McpResponse
import com.softwood.mcp.service.ToolHandler
import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.springframework.http.ResponseEntity
import org.springframework.mock.web.MockHttpServletRequest
import spock.lang.Specification

import java.nio.charset.StandardCharsets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.function.IntConsumer

/**
 * MCP 2026-07-28 on FS, beside the older revisions (Will, 2026-12-22). The revision is stateless: no initialize; every
 * request carries its version and the client's capabilities in params._meta. One server serves both eras.
 *
 *  MP-1..7  the controller: discover, version refusal, malformed _meta, result shape, legacy unchanged
 *  HP-1..5  POST /mcp: the mirrored headers, status codes, no transport session, listen answered on its own stream
 *  SP-1..3  stdio: no unsolicited notification to a modern client, subscriptions/listen, cancellation
 */
@groovy.transform.CompileDynamic
class ModernProtocolSpec extends Specification {

    static final String VER = 'io.modelcontextprotocol/protocolVersion'
    static final String CAPS = 'io.modelcontextprotocol/clientCapabilities'
    static final String SERVER = 'io.modelcontextprotocol/serverInfo'
    static final String SUB = 'io.modelcontextprotocol/subscriptionId'
    static final Map MODERN = [(VER): '2026-07-28', (CAPS): [:]]

    McpController controller
    int handled = 0
    private InputStream originalIn
    private PrintStream originalOut

    def setup() {
        originalIn = System.in
        originalOut = System.out
        ToolHandler handler = Stub(ToolHandler) {
            canHandle(_) >> true
            getToolDefinitions() >> [[name: 'echo', description: 'Echo.', inputSchema: [type: 'object', properties: [:]]]]
            handleToolCall(*_) >> { List a ->
                handled++
                return McpResponse.success(a.last(), [content: [[type: 'text', text: 'hello']]])
            }
        }
        controller = new McpController([handler] as List<ToolHandler>)
    }

    def cleanup() {
        System.setIn(originalIn)
        System.setOut(originalOut)
        StdioMcpServer.exitAction = StdioMcpServer.DEFAULT_EXIT_ACTION
    }

    private static McpRequest req(Object id, String method, Map params) {
        new McpRequest(id: id, method: method, params: params)
    }

    // ---- controller ----------------------------------------------------------------------------------------------

    def "MP-1 server/discover advertises both eras, identity and caching hints"() {
        when:
        Map r = controller.handleRequest(req('d1', 'server/discover', [_meta: MODERN])).result as Map

        then:
        r.resultType == 'complete'
        r.supportedVersions == ['2026-07-28', '2025-11-25', '2025-06-18', '2024-11-05']
        r.capabilities == [tools: [listChanged: true]]
        r._meta[SERVER] == [name: 'mcp-groovy-filesystem-server', version: McpController.SERVER_VERSION]
        r.ttlMs >= 0
        r.cacheScope == 'private'
    }

    def "MP-2 a version FS does not speak is refused -32022 with the versions it does, and nothing runs"() {
        when:
        McpResponse r = controller.handleRequest(req(2, 'tools/call',
            [name: 'echo', arguments: [:], _meta: [(VER): '2099-01-01', (CAPS): [:]]]))

        then:
        r.result == null
        r.error.code == -32022
        (r.error.data as Map).requested == '2099-01-01'
        (r.error.data as Map).supported.contains('2026-07-28')
        handled == 0
    }

    def "MP-3 a modern request missing a required _meta field is malformed: -32602, nothing runs"() {
        expect:
        controller.handleRequest(req(3, method, [name: 'echo', arguments: [:], _meta: meta])).error?.code == -32602
        handled == 0

        where:
        method            | meta
        'tools/call'      | [(VER): '2026-07-28']
        'tools/call'      | [(CAPS): [:]]
        'server/discover' | [:]
        'server/discover' | null
    }

    def "MP-4 tools/list: the modern answer carries resultType and caching hints, the legacy answer is as it was"() {
        when:
        Map modern = controller.handleRequest(req(4, 'tools/list', [_meta: MODERN])).result as Map
        Map legacy = controller.handleRequest(req(5, 'tools/list', [:])).result as Map

        then:
        modern.tools == legacy.tools
        modern.resultType == 'complete'
        modern.ttlMs >= 0
        modern.cacheScope == 'private'
        legacy.keySet() == ['tools'] as Set
    }

    def "MP-5 tools/call: the handler's payload survives; a progressToken alone does not make a request modern"() {
        when:
        Map modern = controller.handleRequest(req(6, 'tools/call', [name: 'echo', arguments: [:], _meta: MODERN])).result as Map
        Map legacy = controller.handleRequest(req(7, 'tools/call', [name: 'echo', arguments: [:], _meta: [progressToken: 1]])).result as Map

        then:
        modern.content[0].text == 'hello'
        modern.resultType == 'complete'
        modern._meta[SERVER].name == 'mcp-groovy-filesystem-server'
        !modern.containsKey('ttlMs')
        legacy.content[0].text == 'hello'
        !legacy.containsKey('resultType')
        handled == 2
    }

    def "MP-6 initialize belongs to the older revisions: unknown when modern, unchanged when legacy"() {
        expect:
        controller.handleRequest(req(8, 'initialize', [_meta: MODERN])).error.code == -32601
        (controller.handleRequest(req(9, 'initialize', [protocolVersion: asked])).result as Map).protocolVersion == answered

        where:
        asked        | answered
        '2025-11-25' | '2025-11-25'
        '2026-07-28' | '2025-11-25'
    }

    def "MP-7 a request naming an older version in _meta is served as that older version"() {
        when:
        Map r = controller.handleRequest(req(10, 'tools/list', [_meta: [(VER): '2025-11-25']])).result as Map

        then:
        r.tools.size() == 1
        !r.containsKey('resultType')
    }

    // ---- POST /mcp -----------------------------------------------------------------------------------------------

    private ResponseEntity post(McpRequest r, Map headers) {
        MockHttpServletRequest http = new MockHttpServletRequest()
        headers.each { k, v -> http.addHeader(k as String, v) }
        new HttpMcpController(mcpController: controller).handleRequest(r, null, http)
    }

    private static Map headers(String method, String name = null) {
        Map h = ['MCP-Protocol-Version': '2026-07-28', 'Mcp-Method': method]
        if (name != null) h['Mcp-Name'] = name
        return h
    }

    def "HP-1 a modern POST whose headers are missing or disagree with the body is refused 400 -32020"() {
        when:
        ResponseEntity e = post(req(1, 'tools/call', [name: 'echo', arguments: [:], _meta: MODERN]), h)

        then:
        e.statusCode.value() == 400
        (e.body as McpResponse).error.code == -32020
        handled == 0

        where:
        h << [[:],
              ['MCP-Protocol-Version': '2026-07-28', 'Mcp-Method': 'tools/call'],
              headers('tools/call', 'other'),
              headers('tools/list', 'echo'),
              ['MCP-Protocol-Version': '2025-11-25', 'Mcp-Method': 'tools/call', 'Mcp-Name': 'echo']]
    }

    def "HP-2 a well-formed modern POST runs and mints no transport session; Mcp-Name may be base64"() {
        when:
        ResponseEntity e = post(req(1, 'tools/call', [name: 'echo', arguments: [:], _meta: MODERN]), headers('tools/call', name))

        then:
        e.statusCode.value() == 200
        ((e.body as McpResponse).result as Map).resultType == 'complete'
        e.headers.getFirst('Mcp-Session-Id') == null

        where:
        name << ['echo', '=?base64?ZWNobw==?=']
    }

    def "HP-3 status codes: unsupported version and malformed _meta 400, unknown method 404"() {
        expect:
        ResponseEntity e = post(req(1, method, [_meta: meta]), ['MCP-Protocol-Version': meta[VER], 'Mcp-Method': method])
        e.statusCode.value() == status
        (e.body as McpResponse).error.code == code

        where:
        method            | meta                               | status | code
        'tools/list'      | [(VER): '2099-01-01', (CAPS): [:]] | 400    | -32022
        'tools/list'      | [(VER): '2026-07-28']              | 400    | -32602
        'resources/list'  | MODERN                             | 404    | -32601
    }

    def "HP-4 a legacy POST is untouched: without a transport session it is still refused as before"() {
        when:
        ResponseEntity e = post(req(1, 'tools/list', [:]), [:])

        then:
        e.statusCode.value() == 400
        (e.body as McpResponse).error.code == -32600
    }

    def "HP-5 subscriptions/listen over HTTP acknowledges that nothing is pushed there and closes cleanly"() {
        when:
        ResponseEntity e = post(req(7, 'subscriptions/listen', [_meta: MODERN, notifications: [toolsListChanged: true]]),
            headers('subscriptions/listen'))
        List<Map> events = (e.body as String).readLines().findAll { it.startsWith('data:') }
            .collect { new JsonSlurper().parseText(it.substring(5)) as Map }

        then:
        e.headers.getContentType().toString().startsWith('text/event-stream')
        events[0].method == 'notifications/subscriptions/acknowledged'
        events[0].params._meta[SUB] == 7
        events[0].params.notifications == [:]
        events[1].id == 7
        events[1].result.resultType == 'complete'
        events.size() == 2
    }

    // ---- stdio ---------------------------------------------------------------------------------------------------

    private List<Map> stdio(List<Map> input, Closure after = null) {
        CountDownLatch exited = new CountDownLatch(1)
        StdioMcpServer.exitAction = { int code -> exited.countDown() } as IntConsumer
        String text = input.collect { JsonOutput.toJson([jsonrpc: '2.0'] + it) }.join('\n') + '\n'
        System.setIn(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)))
        ByteArrayOutputStream buf = new ByteArrayOutputStream()
        System.setOut(new PrintStream(buf, true, 'UTF-8'))
        StdioMcpServer server = new StdioMcpServer(controller, null, null)
        server.run()
        assert exited.await(10, TimeUnit.SECONDS)
        after?.call(server)
        return new String(buf.toByteArray(), StandardCharsets.UTF_8).readLines().findAll { it.trim().startsWith('{') }
            .collect { new JsonSlurper().parseText(it) as Map }
    }

    def "SP-1 a modern client is sent nothing it did not ask for"() {
        when:
        List<Map> out = stdio([[id: 1, method: 'server/discover', params: [_meta: MODERN]]]) { it.sendListChanged() }

        then:
        out*.id == [1]
        out[0].result.supportedVersions[0] == '2026-07-28'
    }

    def "SP-2 subscriptions/listen is acknowledged, stays open, and a tool-list change carries its id"() {
        when:
        List<Map> out = stdio([[id: 5, method: 'subscriptions/listen',
                                params: [_meta: MODERN, notifications: [toolsListChanged: true, promptsListChanged: true]]]]) {
            it.sendListChanged()
        }

        then:
        out.size() == 2
        out[0].method == 'notifications/subscriptions/acknowledged'
        out[0].params._meta[SUB] == 5
        out[0].params.notifications == [toolsListChanged: true]
        out[1].method == 'notifications/tools/list_changed'
        out[1].params._meta[SUB] == 5
        !out[1].containsKey('id')
    }

    def "SP-3 after notifications/cancelled the subscription is silent; a malformed listen is refused"() {
        when:
        List<Map> out = stdio([
            [id: 5, method: 'subscriptions/listen', params: [_meta: MODERN, notifications: [toolsListChanged: true]]],
            [method: 'notifications/cancelled', params: [requestId: 5]],
            [id: 6, method: 'subscriptions/listen', params: [_meta: [(VER): '2026-07-28'], notifications: [toolsListChanged: true]]]
        ]) { it.sendListChanged() }

        then:
        out.size() == 2
        out[0].method == 'notifications/subscriptions/acknowledged'
        out[1].id == 6
        out[1].error.code == -32602
    }
}
