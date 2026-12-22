package com.softwood.mcp.controller

import groovy.transform.CompileStatic

import java.nio.charset.StandardCharsets

/**
 * MCP revision 2026-07-28, the stateless one, served beside the handshake revisions.
 *
 * <p>A modern request carries its protocol version and the client's capabilities in {@code params._meta}; there is no
 * initialize. A legacy request carries neither and is served exactly as before. Which era applies is read from each
 * request, never remembered from an earlier one.</p>
 *
 * <p>Pure: protocol rules only, no transport and no Spring. CS, FS and AW each hold a copy (decision of 2026-10-23, no
 * shared library); keep the three alike. Spec: modelcontextprotocol.io/specification/2026-07-28.</p>
 */
@CompileStatic
final class ModernProtocol {

    static final List<String> MODERN_VERSIONS = Collections.unmodifiableList(['2026-07-28'])

    static final String META_VERSION      = 'io.modelcontextprotocol/protocolVersion'
    static final String META_CAPABILITIES = 'io.modelcontextprotocol/clientCapabilities'
    static final String META_CLIENT       = 'io.modelcontextprotocol/clientInfo'
    static final String META_SERVER       = 'io.modelcontextprotocol/serverInfo'
    static final String META_SUBSCRIPTION = 'io.modelcontextprotocol/subscriptionId'

    static final String DISCOVER = 'server/discover'
    static final String LISTEN   = 'subscriptions/listen'

    static final int INVALID_PARAMS      = -32602
    static final int METHOD_NOT_FOUND    = -32601
    static final int HEADER_MISMATCH     = -32020
    static final int UNSUPPORTED_VERSION = -32022

    /** Methods of the handshake revisions that 2026-07-28 removed. */
    static final Set<String> REMOVED = Collections.unmodifiableSet(['initialize', 'ping'] as Set<String>)

    /** Tool descriptions are live, so a list is fresh for minutes, not hours. Private: descriptions name local paths. */
    static final long LIST_TTL_MS = 300_000L
    private static final Set<String> CACHEABLE = [DISCOVER, 'tools/list'] as Set<String>
    private static final Set<String> NAMED = ['tools/call', 'resources/read', 'prompts/get'] as Set<String>

    private ModernProtocol() { }

    static Map meta(Map params) {
        Object m = params?.get('_meta')
        return m instanceof Map ? (Map) m : Collections.emptyMap()
    }

    /** True when 2026-07-28 rules apply. A request naming a legacy version in _meta is a legacy request. */
    static boolean isModern(String method, Map params, List<String> legacy) {
        if (method == DISCOVER) return true
        Map m = meta(params)
        Object v = m.get(META_VERSION)
        if (v == null) return m.containsKey(META_CAPABILITIES)
        return !legacy.contains(String.valueOf(v))
    }

    static List<String> supported(List<String> legacy) {
        List<String> all = new ArrayList<String>(MODERN_VERSIONS)
        all.addAll(legacy)
        return all
    }

    /** {code, message, data} when the request must be refused before it runs; null when it may run. */
    static Map<String, Object> check(String method, Map params, List<String> legacy) {
        Map m = meta(params)
        Object v = m.get(META_VERSION)
        if (!(v instanceof CharSequence) || !v.toString()) return err(INVALID_PARAMS, 'Missing _meta field ' + META_VERSION, null)
        String version = v.toString()
        // A probe naming an older revision is still answered: the answer is how the client learns what to use.
        boolean known = MODERN_VERSIONS.contains(version) || (method == DISCOVER && legacy.contains(version))
        if (!known) {
            return err(UNSUPPORTED_VERSION, 'Unsupported protocol version',
                [supported: supported(legacy), requested: version] as Map<String, Object>)
        }
        if (!(m.get(META_CAPABILITIES) instanceof Map)) return err(INVALID_PARAMS, 'Missing _meta field ' + META_CAPABILITIES, null)
        return null
    }

    /**
     * Streamable HTTP mirrors body fields into headers, and a server must refuse a request where they disagree.
     * Null when they agree, or when neither header nor body is modern.
     */
    static Map<String, Object> checkHeaders(String method, Map params, List<String> legacy,
                                            String versionHeader, String methodHeader, String nameHeader) {
        if (!isModern(method, params, legacy) && !MODERN_VERSIONS.contains(versionHeader)) return null
        String bodyVersion = meta(params).get(META_VERSION) as String
        // A body with no version is malformed in its own right; check() names the field.
        if (bodyVersion != null && versionHeader != bodyVersion) return mismatch('MCP-Protocol-Version', versionHeader, bodyVersion)
        if (methodHeader != method) return mismatch('Mcp-Method', methodHeader, method)
        if (NAMED.contains(method)) {
            String bodyName = (params?.get('name') ?: params?.get('uri')) as String
            String name = decodeHeader(nameHeader)
            if (name != bodyName) return mismatch('Mcp-Name', name, bodyName)
        }
        return null
    }

    private static Map<String, Object> mismatch(String header, String got, String body) {
        String why = got == null ? "Header mismatch: ${header} is required" :
            "Header mismatch: ${header} header value '${got}' does not match body value '${body}'"
        return err(HEADER_MISMATCH, why, null)
    }

    /** Header values that are not plain ASCII arrive as {@code =?base64?...?=}. Undecodable text is returned as sent. */
    static String decodeHeader(String value) {
        if (value == null || !value.startsWith('=?base64?') || !value.endsWith('?=')) return value
        try {
            return new String(Base64.decoder.decode(value.substring(9, value.length() - 2)), StandardCharsets.UTF_8)
        } catch (IllegalArgumentException ignored) {
            return value
        }
    }

    /** The HTTP status a refused or unanswerable modern request carries. */
    static int httpStatus(int code) {
        if (code == METHOD_NOT_FOUND) return 404
        return (code == INVALID_PARAMS || code == HEADER_MISMATCH || code == UNSUPPORTED_VERSION) ? 400 : 200
    }

    static Map<String, Object> discover(List<String> legacy) {
        Map<String, Object> r = new LinkedHashMap<String, Object>()
        r.put('supportedVersions', (Object) supported(legacy))
        r.put('capabilities', (Object) [tools: [listChanged: true]])
        return r
    }

    /** A copy of {@code result} with what every modern result carries. The handler's own fields are not touched. */
    static Map<String, Object> complete(String method, Map result, String serverName, String serverVersion) {
        Map<String, Object> out = new LinkedHashMap<String, Object>()
        out.put('resultType', (Object) 'complete')
        out.putAll((Map<String, Object>) result)
        Map<String, Object> m = new LinkedHashMap<String, Object>()
        if (result.get('_meta') instanceof Map) m.putAll((Map<String, Object>) result.get('_meta'))
        m.put(META_SERVER, (Object) [name: serverName, version: serverVersion])
        out.put('_meta', (Object) m)
        if (CACHEABLE.contains(method)) {
            out.put('ttlMs', (Object) LIST_TTL_MS)
            out.put('cacheScope', (Object) 'private')
        }
        return out
    }

    /** Who is calling, for one log line: name, version, and the extensions it declares. */
    static String clientLine(Map params) {
        Map m = meta(params)
        Map info = m.get(META_CLIENT) instanceof Map ? (Map) m.get(META_CLIENT) : Collections.emptyMap()
        Map caps = m.get(META_CAPABILITIES) instanceof Map ? (Map) m.get(META_CAPABILITIES) : Collections.emptyMap()
        Object ext = caps.get('extensions')
        return "client='${info.get('name')}' v='${info.get('version')}' protocol='${m.get(META_VERSION)}'" +
            " capabilities=${caps.keySet()} extensions=${ext instanceof Map ? ((Map) ext).keySet() : []}" as String
    }

    private static Map<String, Object> err(int code, String message, Map<String, Object> data) {
        Map<String, Object> e = new LinkedHashMap<String, Object>()
        e.put('code', (Object) code)
        e.put('message', (Object) message)
        if (data != null) e.put('data', (Object) data)
        return e
    }
}
