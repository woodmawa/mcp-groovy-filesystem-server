package com.softwood.mcp.controller

import groovy.transform.CompileStatic

/**
 * The MCP tasks extension, {@code io.modelcontextprotocol/tasks}, on top of {@link ModernProtocol}.
 *
 * <p>A server may answer {@code tools/call} with a task handle instead of a result, and the client then polls
 * {@code tasks/get}. It may do so only for a request that itself declares the extension, so a client that has never
 * heard of tasks is answered exactly as before.</p>
 *
 * <p>Pure: rules and shapes only. AW and FS each hold a copy (decision of 2026-10-23); keep the two alike. CS has no
 * call long enough to need it. Spec: github.com/modelcontextprotocol/ext-tasks, specification/2026-07-28.</p>
 */
@CompileStatic
final class TaskProtocol {

    static final String EXTENSION = 'io.modelcontextprotocol/tasks'

    static final String GET    = 'tasks/get'
    static final String UPDATE = 'tasks/update'
    static final String CANCEL = 'tasks/cancel'
    static final Set<String> METHODS = Collections.unmodifiableSet([GET, UPDATE, CANCEL] as Set<String>)

    static final int MISSING_CAPABILITY = -32021

    private TaskProtocol() { }

    private static Map capabilities(Map params) {
        Object c = ModernProtocol.meta(params).get(ModernProtocol.META_CAPABILITIES)
        return c instanceof Map ? (Map) c : Collections.emptyMap()
    }

    /** True when THIS request declares the extension. Never remembered from an earlier request. */
    static boolean declared(Map params) {
        Object ext = capabilities(params).get('extensions')
        return ext instanceof Map && ((Map) ext).containsKey(EXTENSION)
    }

    /** True when this request's client can show a form. An empty elicitation capability means form mode. */
    static boolean canElicit(Map params) {
        Object e = capabilities(params).get('elicitation')
        return e instanceof Map && (((Map) e).isEmpty() || ((Map) e).containsKey('form'))
    }

    /** {code, message, data} when a request that uses the extension must be refused; null when it may run. */
    static Map<String, Object> refusal(String method, Map params) {
        boolean uses = METHODS.contains(method) || (method == ModernProtocol.LISTEN && namesTasks(params))
        if (!uses) return null
        if (!declared(params)) {
            Map<String, Object> e = err(MISSING_CAPABILITY, 'Missing required client capability')
            e.put('data', (Object) [requiredCapabilities: [extensions: [(EXTENSION): [:]]]])
            return e
        }
        if (METHODS.contains(method) && !taskId(params)) return err(ModernProtocol.INVALID_PARAMS, method + ' requires taskId')
        if (method == UPDATE && !(params?.get('inputResponses') instanceof Map)) {
            return err(ModernProtocol.INVALID_PARAMS, 'tasks/update requires inputResponses')
        }
        return null
    }

    private static boolean namesTasks(Map params) {
        Object n = params?.get('notifications')
        Object ids = n instanceof Map ? ((Map) n).get('taskIds') : null
        return ids instanceof Collection && !((Collection) ids).isEmpty()
    }

    static String taskId(Map params) {
        Object id = params?.get('taskId')
        return id instanceof CharSequence && id.toString() ? id.toString() : null
    }

    /** Over HTTP a tasks request mirrors its taskId in Mcp-Name. Null when it agrees, or the request is not one. */
    static Map<String, Object> checkHeader(String method, Map params, String nameHeader) {
        if (!METHODS.contains(method)) return null
        String name = ModernProtocol.decodeHeader(nameHeader)
        if (name != null && name == taskId(params)) return null
        return err(ModernProtocol.HEADER_MISMATCH, 'Header mismatch: Mcp-Name must carry params.taskId')
    }

    static int httpStatus(int code) { return code == MISSING_CAPABILITY ? 400 : ModernProtocol.httpStatus(code) }

    /** A copy of a server/discover result that advertises the extension. */
    static Map<String, Object> advertise(Map<String, Object> discover) {
        Map<String, Object> out = new LinkedHashMap<String, Object>(discover)
        Map<String, Object> caps = new LinkedHashMap<String, Object>((Map<String, Object>) discover.get('capabilities'))
        caps.put('extensions', (Object) [(EXTENSION): [:]])
        out.put('capabilities', (Object) caps)
        return out
    }

    /** The fields every task carries. {@code status}: working, input_required, completed, failed or cancelled. */
    static Map<String, Object> task(String id, String status, String message, String createdAt, String updatedAt,
                                    long ttlMs, long pollIntervalMs) {
        Map<String, Object> t = new LinkedHashMap<String, Object>()
        t.put('taskId', (Object) id)
        t.put('status', (Object) status)
        if (message) t.put('statusMessage', (Object) message)
        t.put('createdAt', (Object) createdAt)
        t.put('lastUpdatedAt', (Object) updatedAt)
        t.put('ttlMs', (Object) ttlMs)
        t.put('pollIntervalMs', (Object) pollIntervalMs)
        return t
    }

    /** The answer to tools/call that hands the client a task. Only this result may say resultType task. */
    static Map<String, Object> created(Map<String, Object> task) {
        Map<String, Object> r = new LinkedHashMap<String, Object>()
        r.put('resultType', (Object) 'task')
        r.putAll(task)
        return r
    }

    static Map<String, Object> notFound() {
        return err(ModernProtocol.INVALID_PARAMS, 'Task not found: it was never issued here, or it has expired')
    }

    private static Map<String, Object> err(int code, String message) {
        Map<String, Object> e = new LinkedHashMap<String, Object>()
        e.put('code', (Object) code)
        e.put('message', (Object) message)
        return e
    }
}
