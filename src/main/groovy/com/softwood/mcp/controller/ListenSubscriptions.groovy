package com.softwood.mcp.controller

import groovy.transform.CompileStatic

import java.util.concurrent.ConcurrentHashMap

/**
 * The open {@code subscriptions/listen} requests of one transport (MCP 2026-07-28), and whether that transport may
 * still send the older, unsolicited list_changed. A modern client is sent only what it asked for, tagged with the id of
 * the request that asked. The only event these servers have is a tool-list change.
 *
 * <p>Builds messages, writes nothing: the transport owns its stream. Thread-safe -- the read loop opens and cancels,
 * the change monitor asks for notifications.</p>
 */
@CompileStatic
final class ListenSubscriptions {

    static final String LIST_CHANGED = 'notifications/tools/list_changed'
    static final String ACKNOWLEDGED = 'notifications/subscriptions/acknowledged'

    /** Subscription id (as text, so 5 and 5L are one) to the id as the client sent it. */
    private final Map<String, Object> toolListeners = new ConcurrentHashMap<String, Object>()
    private volatile boolean modernSeen = false
    private volatile boolean legacySeen = false

    /** Note the era of a request that arrived. */
    void saw(String method, boolean modern) {
        if (method == 'initialize') legacySeen = true
        else if (modern) modernSeen = true
    }

    /** False only for a client that has spoken 2026-07-28 and never sent initialize. */
    boolean unsolicitedAllowed() { return legacySeen || !modernSeen }

    /**
     * Open a subscription and return its acknowledgement, which must be the first message on it.
     * @param canPush false when the transport cannot push, so nothing is agreed and nothing is kept
     */
    Map<String, Object> open(Object id, Map params, boolean canPush) {
        Object wanted = params?.get('notifications')
        boolean tools = canPush && wanted instanceof Map && ((Map) wanted).get('toolsListChanged') == true
        if (tools) toolListeners.put(String.valueOf(id), id)
        return notification(ACKNOWLEDGED, id, [notifications: tools ? [toolsListChanged: true] : [:]] as Map<String, Object>)
    }

    /** The client's {@code notifications/cancelled}. An id that is not a subscription is ignored. */
    void cancel(Map params) {
        Object id = params?.get('requestId')
        if (id != null) toolListeners.remove(String.valueOf(id))
    }

    /** One list_changed for each client that subscribed to it. */
    List<Map<String, Object>> listChanged() {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>()
        for (Object id : toolListeners.values()) out.add(notification(LIST_CHANGED, id, [:] as Map<String, Object>))
        return out
    }

    /** The result that ends a subscription cleanly, for a transport with nothing to push. */
    static Map<String, Object> closed(Object id) {
        return [resultType: 'complete', _meta: subscription(id)] as Map<String, Object>
    }

    private static Map<String, Object> notification(String method, Object id, Map<String, Object> params) {
        Map<String, Object> p = new LinkedHashMap<String, Object>()
        p.put('_meta', (Object) subscription(id))
        p.putAll(params)
        return [jsonrpc: '2.0', method: method, params: p] as Map<String, Object>
    }

    private static Map<String, Object> subscription(Object id) {
        Map<String, Object> m = new LinkedHashMap<String, Object>()
        m.put(ModernProtocol.META_SUBSCRIPTION, id)
        return m
    }
}
