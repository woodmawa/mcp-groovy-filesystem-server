package com.softwood.mcp.controller

import com.softwood.mcp.config.CommandWhitelistConfig
import com.softwood.mcp.model.McpRequest
import com.softwood.mcp.model.McpResponse
import com.softwood.mcp.service.ExecuteJob
import com.softwood.mcp.service.ExecuteJobRegistry
import com.softwood.mcp.service.ExecuteService
import com.softwood.mcp.service.JobTaskSource
import com.softwood.mcp.service.ToolHandler
import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.springframework.http.ResponseEntity
import org.springframework.mock.web.MockHttpServletRequest
import spock.lang.Requires
import spock.lang.Specification

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The MCP tasks extension on FS (Will, 2026-12-22): a background execute job is a task, but only to a request that
 * declares the extension. Through the controller; the jobs are real registry jobs whose work a latch holds open.
 *
 *  JT-1..3  negotiation
 *  JT-4..8  tasks/get: working, finished as execute would have answered, non-zero exit, cancelled, unknown
 *  JT-9..10 refusals, HTTP headers and status codes
 *  JT-11    a real command, end to end
 */
@groovy.transform.CompileDynamic
class JobTaskSourceSpec extends Specification {

    static final String VER = 'io.modelcontextprotocol/protocolVersion'
    static final String CAPS = 'io.modelcontextprotocol/clientCapabilities'
    static final String EXT = 'io.modelcontextprotocol/tasks'
    static final Map PLAIN = [(VER): '2026-07-28', (CAPS): [:]]
    static final Map TASKS = [(VER): '2026-07-28', (CAPS): [extensions: [(EXT): [:]]]]

    ExecuteJobRegistry registry = new ExecuteJobRegistry()
    ExecuteService service = new ExecuteService()
    McpController controller
    CountDownLatch hold = new CountDownLatch(1)
    Closure<McpResponse> answer

    def setup() {
        service.jobRegistry = registry
        ToolHandler handler = Stub(ToolHandler) {
            canHandle(_) >> true
            getToolDefinitions() >> [[name: 'execute', description: 'Run.', inputSchema: [type: 'object', properties: [:]]]]
            handleToolCall(*_) >> { List a -> answer.call(a[1], a.last()) }
        }
        controller = new McpController([handler] as List<ToolHandler>)
        controller.taskSource = new JobTaskSource(registry, service)
    }

    def cleanup() {
        hold.countDown()
        registry.shutdownHeartbeat()
    }

    private static Map cap(int exit, String out, String err = '') {
        [timedOut: false, exitCode: exit, success: exit == 0, streamsOk: true, durationMs: 5L, stdout: out, stderr: err,
         capturedOut: out.length(), capturedErr: err.length()]
    }

    /** A job the latch holds open; it then ends with {@code result}. */
    private ExecuteJob submit(Map result, Map options = [:]) {
        ExecuteJob job = registry.submit('powershell', 'gradlew test', 'C:/work', { ExecuteJob j ->
            j.appendStdout('compiling\n')
            hold.await(10, TimeUnit.SECONDS)
            return result
        } as Closure<Map<String, Object>>)
        job.options = options
        job.timeoutSec = 60
        answer = { Map args, Object id ->
            McpResponse.success(id, [content: [[type: 'text', text: JsonOutput.toJson([async: true, jobId: job.jobId, status: 'running'])]]])
        }
        return job
    }

    private static void until(Closure<Boolean> cond) {
        long end = System.currentTimeMillis() + 10_000L
        while (!cond.call() && System.currentTimeMillis() < end) { Thread.sleep(10) }
        assert cond.call()
    }

    private McpResponse send(String method, Map params, Map meta = TASKS) {
        controller.handleRequest(new McpRequest(id: 1, method: method, params: params + [_meta: meta]))
    }

    private static Map body(Map task) { new JsonSlurper().parseText(task.result.content[0].text) as Map }

    def "JT-1 server/discover advertises the extension"() {
        expect:
        (send('server/discover', [:]).result as Map).capabilities == [tools: [listChanged: true], extensions: [(EXT): [:]]]
    }

    def "JT-2 a background job is answered with a task to a request that declares the extension"() {
        given:
        ExecuteJob job = submit(cap(0, 'ok\n'))

        when:
        Map r = send('tools/call', [name: 'execute', arguments: [action: 'powershell', script: 'x']]).result as Map

        then:
        r.resultType == 'task'
        r.taskId == job.jobId
        r.status == 'working'
        r.statusMessage == 'gradlew test'
        r.ttlMs >= 60_000L + ExecuteJobRegistry.RETAIN_COMPLETED_MS
        r.pollIntervalMs > 0
        !r.containsKey('content')
    }

    def "JT-3 no task without the declaration, for a finished answer, or for a read of a job: #why"() {
        given:
        ExecuteJob job = submit(cap(0, 'ok\n'))
        if (text != null) {
            answer = { Map args, Object id -> McpResponse.success(id, [content: [[type: 'text', text: text.replace('JOB', job.jobId)]]]) }
        }

        when:
        Map r = send('tools/call', [name: 'execute', arguments: [action: 'powershell', script: 'x']], meta).result as Map

        then:
        r.content[0].text
        r.resultType != 'task'

        where:
        why                 | meta  | text
        'capability absent' | PLAIN | null
        'an older client'   | [:]   | null
        'already finished'  | TASKS | '{"success":true,"exitCode":0,"stdout":"ok"}'
        'job_status'        | TASKS | '{"jobId":"JOB","status":"running"}'
    }

    def "JT-4 a running job is working and shows its output moving"() {
        given:
        ExecuteJob job = submit(cap(0, 'ok\n'))
        until { job.lineCount == 1 }

        when:
        Map t = send('tasks/get', [taskId: job.jobId]).result as Map

        then:
        t.resultType == 'complete'
        t.status == 'working'
        t.statusMessage == 'gradlew test: 1 lines, last: compiling'
        !t.containsKey('result')
    }

    def "JT-5 a finished job carries what execute would have answered, filtered and capped as asked"() {
        given:
        ExecuteJob job = submit(cap(0, 'noise\nFAILED a\nFAILED b\n'), [grepPattern: 'FAILED', maxStdout: 9])
        hold.countDown()
        until { job.finished }

        when:
        Map t = send('tasks/get', [taskId: job.jobId]).result as Map

        then:
        t.status == 'completed'
        body(t).success == true
        body(t).exitCode == 0
        body(t).stdout == 'FAILED a\n'
        body(t).stdout_truncated == true
    }

    def "JT-6 a command that failed is a completed task: its exit code is the result"() {
        given:
        ExecuteJob job = submit(cap(1, '', 'boom'))
        hold.countDown()
        until { job.finished }

        when:
        Map t = send('tasks/get', [taskId: job.jobId]).result as Map

        then:
        t.status == 'completed'
        !t.containsKey('error')
        body(t).success == false
        body(t).exitCode == 1
        body(t).stderr == 'boom'
    }

    def "JT-7 tasks/cancel stops the job, and the task is cancelled"() {
        given:
        ExecuteJob job = submit(cap(0, 'ok\n'))

        when:
        Map ack = send('tasks/cancel', [taskId: job.jobId]).result as Map

        then:
        ack.keySet() == ['resultType', '_meta'] as Set
        ack.resultType == 'complete'
        job.status == 'cancelled'
        (send('tasks/get', [taskId: job.jobId]).result as Map).status == 'cancelled'
    }

    def "JT-8 an unknown id is -32602 on every method"() {
        expect:
        send(method, [taskId: 'nope', inputResponses: [:]]).error.code == -32602

        where:
        method << ['tasks/get', 'tasks/update', 'tasks/cancel']
    }

    def "JT-9 a client that does not declare the extension is refused, told what is missing, and cancels nothing"() {
        given:
        ExecuteJob job = submit(cap(0, 'ok\n'))

        when:
        McpResponse r = send(method, [taskId: job.jobId, inputResponses: [:]], PLAIN)

        then:
        r.error.code == -32021
        r.error.data == [requiredCapabilities: [extensions: [(EXT): [:]]]]
        job.status == 'running'

        where:
        method << ['tasks/get', 'tasks/update', 'tasks/cancel']
    }

    private ResponseEntity post(String method, Map params, Map meta, String name) {
        MockHttpServletRequest http = new MockHttpServletRequest()
        http.addHeader('MCP-Protocol-Version', '2026-07-28')
        http.addHeader('Mcp-Method', method)
        if (name != null) http.addHeader('Mcp-Name', name)
        new HttpMcpController(mcpController: controller)
            .handleRequest(new McpRequest(id: 1, method: method, params: params + [_meta: meta]), null, http)
    }

    def "JT-10 over HTTP the task id is mirrored in Mcp-Name, and refusals carry their status"() {
        given:
        ExecuteJob job = submit(cap(0, 'ok\n'))

        when:
        ResponseEntity e = post(method, params.call(job.jobId), meta, named ? job.jobId : null)

        then:
        e.statusCode.value() == status
        ((e.body as McpResponse).error?.code ?: 0) == code

        where:
        method                 | params                                        | meta  | named | status | code
        'tasks/get'            | { [taskId: it] }                              | TASKS | true  | 200    | 0
        'tasks/get'            | { [taskId: it] }                              | TASKS | false | 400    | -32020
        'tasks/get'            | { [taskId: it] }                              | PLAIN | true  | 400    | -32021
        'subscriptions/listen' | { [notifications: [taskIds: [it]]] }          | PLAIN | false | 400    | -32021
    }

    @Requires({ os.windows })
    def "JT-11 a real async command: handed back as a task, polled to the same answer a wait gives"() {
        given:
        service.enableCmd = true
        service.maxExecutionTimeSeconds = 60
        CommandWhitelistConfig cfg = new CommandWhitelistConfig()
        cfg.initPatterns()
        service.whitelistConfig = cfg
        String dir = System.getProperty('java.io.tmpdir')
        Map options = [async: true, grepPattern: 'TWO'] as Map<String, Object>
        answer = { Map args, Object id -> service.doCmd('echo ONE\necho TWO', dir, 60, null, options, id) }

        when:
        Map r = send('tools/call', [name: 'execute', arguments: [action: 'cmd', script: 'x']]).result as Map
        until { registry.get(r.taskId as String).finished }
        Map t = send('tasks/get', [taskId: r.taskId]).result as Map

        then:
        r.resultType == 'task'
        t.status == 'completed'
        body(t).exitCode == 0
        body(t).stdout.trim() == 'TWO'
    }
}
