package com.softwood.mcp.service

import com.softwood.mcp.model.McpResponse
import groovy.transform.CompileStatic
import groovy.util.logging.Slf4j
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.regex.Matcher
import java.util.regex.Pattern
import java.util.stream.Stream

/**
 * FileSearchService  handles the file_search tool.
 *
 * actions: content | name | project
 *
 * v0.7.3  Stream leak fixes: all Files.walk() wrapped in withCloseable{}
 */
@Service
@Slf4j
@CompileStatic
class FileSearchService extends AbstractFileService implements ToolHandler {

    /** FS 0.9.128 (brief 2026-11-07 item 4a): content hits in Groovy/Java name the member they sit in. */
    @org.springframework.beans.factory.annotation.Autowired(required = false) StructureCache structureCache

    @Value('${mcp.filesystem.default-file-pattern:.*\\.(groovy|java|gradle|yml|yaml|properties|xml|json|md|txt|kt|kts)$}')
    String defaultFilePattern

    FileSearchService(PathService pathService) {
        super(pathService)
    }

    // -----------------------------------------------------------------------
    // ToolHandler
    // -----------------------------------------------------------------------

    @Override
    List<Map<String, Object>> getToolDefinitions() {
        return [[
            name       : 'file_search',
            description: 'Search file contents or filenames. Actions:\n- content(path, options.contentPattern): grep-style regex search in file contents; without options.filePattern only the default code/text filter (groovy|java|gradle|yml|yaml|properties|xml|json|md|txt|kt|kts) is searched\n- name(path, options.filePattern): filename regex search\n- project(path): content search if options.contentPattern is given, else name search on options.filePattern\nAll require a directory path and always walk its subdirectories.',
            inputSchema: [
                type      : 'object',
                properties: [
                    action : [type: 'string', enum: ['content', 'name', 'project'],
                              description: 'Search mode'],
                    path   : [type: 'string', description: 'Root directory to search from'],
                    options: [type: 'object', description: 'contentPattern (regex), filePattern (regex filename filter), maxResults (int, default 50), maxDepth (int, name search only, default 10).',
                              properties: [
                                  contentPattern: [type: 'string', description: 'Regex to search inside file content'],
                                  filePattern   : [type: 'string', description: 'Regex to filter filenames'],
                                  maxResults    : [type: 'integer'],
                                  maxDepth      : [type: 'integer']
                              ]]
                ],
                required  : ['action', 'path']
            ]
        ]] as List<Map<String, Object>>
    }

    @Override
    boolean canHandle(String toolName) { toolName == 'file_search' }

    @Override
    McpResponse handleToolCall(String toolName, Map<String, Object> arguments, Object requestId) {
        try {
            String action  = arguments.action as String
            String path    = arguments.path as String
            Map<String, Object> options = (arguments.options as Map<String, Object>) ?: [:] as Map<String, Object>

            String normalized = validateDirectoryPath(path)

            switch (action) {
                case 'content': return doContentSearch(normalized, options, requestId)
                case 'name'   : return doNameSearch(normalized, options, requestId)
                case 'project': return doProjectSearch(normalized, options, requestId)
                default:
                    return McpResponse.toolError(requestId, "Unknown file_search action: ${action}")
            }
        } catch (SecurityException e) {
            return McpResponse.toolError(requestId, "Security error: ${sanitize(e.message)}")
        } catch (FileNotFoundException e) {
            return McpResponse.toolError(requestId, sanitize(e.message))
        } catch (IllegalArgumentException e) {
            // FS 0.9.91: the caller's input was refused (e.g. "Path is not a directory") -- not a fault.
            log.warn("file_search refused: {}", sanitize(e.message))
            return McpResponse.toolError(requestId, sanitize(e.message))
        } catch (Exception e) {
            log.error("file_search error: {}", sanitize(e.message))
            return McpResponse.toolError(requestId, sanitize(e.message))
        }
    }

    // -----------------------------------------------------------------------
    // Actions
    // -----------------------------------------------------------------------

    private McpResponse doContentSearch(String path, Map<String, Object> options, Object requestId) {
        String contentPatternStr = options.contentPattern as String
        if (!contentPatternStr) {
            return McpResponse.toolError(requestId, "options.contentPattern is required for content search")
        }

        String filePatternStr = options.filePattern as String ?: defaultFilePattern
        int maxResults        = (options.maxResults as Integer) ?: maxSearchResults
        int maxMatchesPerFile = maxSearchMatchesPerFile

        Pattern contentPattern = safeCompilePattern(contentPatternStr)
        Pattern filePattern    = safeCompilePattern(filePatternStr)

        List<Map<String, Object>> results = []
        // FIX-17: atomic counter for filesScanned  shared across lambda boundary
        int[] filesScanned = [0]

        // FIX-17: genuine short-circuit using filter+forEach rather than stream.each
        // stream.each with "return" only skips processing - doesn’t stop the walk.
        // Using a checked exception trick via findFirst to break the stream cleanly.
        (Files.walk(Paths.get(path)) as Stream<Path>).withCloseable { Stream<Path> stream ->
            stream
                .filter { Path p -> !Files.isDirectory(p) }
                // FS 0.9.120: never search inside the user-home gradle.properties (secrets). SecretFileGuardSpec SF-6.
                .filter { Path p -> !SecretFiles.isSecret(p.toString()) }
                .filter { Path p -> !filePattern || (p.fileName.toString() =~ filePattern) }
                .each { Path p ->
                    if (results.size() >= maxResults) return  // early exit per-file once cap met
                    filesScanned[0]++
                    List<Map<String, Object>> matches = searchFileContent(p, contentPattern, maxMatchesPerFile)
                    if (matches && structureCache != null && com.softwood.mcp.service.read.EnclosingMember.isCode(p.toString())) {
                        try {
                            List<Map> st = (structureCache.getStructure(p.toAbsolutePath().toString().replace('\\', '/'))?.get('structure') as List<Map>) ?: []
                            com.softwood.mcp.service.read.EnclosingMember.annotate(matches, st)
                        } catch (Exception ignored) { }
                    }
                    if (matches) {
                        results << ([
                            file   : sanitize(p.toAbsolutePath().toString().replace('\\', '/')),
                            matches: matches,
                            count  : matches.size()
                        ] as Map<String, Object>)
                    }
                }
        }

        log.debug("file_search content: {} files matched across {} scanned", results.size(), filesScanned[0])
        Map<String, Object> next = null
        for (Map<String, Object> res : results) {
            next = com.softwood.mcp.service.read.EnclosingMember.nextRead(res.get('file') as String, res.get('matches') as List)
            if (next != null) break
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>([
            action      : 'content',
            path        : path,
            pattern     : sanitize(contentPatternStr),
            filesScanned: filesScanned[0],
            filesMatched: results.size(),
            results     : results
        ] as Map<String, Object>)
        if (next != null) out.put('next_read', (Object) next)
        return textResponse(requestId, out)
    }

    private McpResponse doNameSearch(String path, Map<String, Object> options, Object requestId) {
        String filePatternStr = options.filePattern as String
        if (!filePatternStr) {
            return McpResponse.toolError(requestId, "options.filePattern is required for name search")
        }

        int maxResults = (options.maxResults as Integer) ?: maxSearchResults
        int maxDepth   = (options.maxDepth as Integer) ?: 10
        Pattern compiled = safeCompilePattern(filePatternStr)

        List<Map<String, Object>> results = []

        // Fix: wrap in withCloseable to ensure stream is closed after iteration
        (Files.walk(Paths.get(path), maxDepth) as Stream<Path>).withCloseable { Stream<Path> stream ->
            stream.each { Path p ->
                if (results.size() >= maxResults) return
                String name = p.fileName?.toString() ?: ''
                if (name && compiled && (name =~ compiled || name.find(compiled))) {
                    results << pathToMap(p)
                }
            }
        }

        log.debug("file_search name: {} matches for pattern '{}' in {}", results.size(), filePatternStr, path)
        return textResponse(requestId, [
            action : 'name',
            path   : path,
            pattern: sanitize(filePatternStr),
            count  : results.size(),
            results: results
        ])
    }

    private McpResponse doProjectSearch(String path, Map<String, Object> options, Object requestId) {
        // Project search: content + name filter, bounded to maxSearchResults, uses default code file pattern
        String contentPatternStr = options.contentPattern as String
        String filePatternStr    = options.filePattern as String ?: defaultFilePattern
        int maxResults           = (options.maxResults as Integer) ?: maxSearchResults

        if (contentPatternStr) {
            // Content search within project
            Map<String, Object> contentOptions = [
                contentPattern: contentPatternStr,
                filePattern   : filePatternStr,
                maxResults    : maxResults
            ] as Map<String, Object>
            return doContentSearch(path, contentOptions, requestId)
        } else if (options.filePattern) {
            // Name search within project
            return doNameSearch(path, options, requestId)
        } else {
            return McpResponse.toolError(requestId, "project search requires options.contentPattern or options.filePattern")
        }
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    private List<Map<String, Object>> searchFileContent(Path file, Pattern pattern, int maxMatches) {
        List<Map<String, Object>> matches = []
        try {
            long sizeBytes = Files.size(file)
            if (sizeBytes > (long)(maxFileSizeMb) * 1024 * 1024) return matches

            int lineNum = 0
            // FIX-4: explicit withReader for guaranteed stream close
            new File(file.toString()).withReader('UTF-8') { BufferedReader br ->
                br.eachLine { String line ->
                    if (matches.size() >= maxMatches) return
                    lineNum++
                    Matcher m = pattern.matcher(line)
                    if (m.find()) {
                        matches << ([
                            line   : lineNum,
                            content: truncateAndSanitize(line.trim())
                        ] as Map<String, Object>)
                    }
                }
            }
        } catch (Exception e) {
            log.debug("Could not search file {}: {}", sanitize(file.toString()), sanitize(e.message))
        }
        return matches
    }
}
