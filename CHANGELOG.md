# Changelog — mcp-groovy-filesystem-server

All notable changes to this project are documented in this file.
Entries are **oldest-first** — new entries are always appended at the bottom.

---

## [0.7.49]
ContextServerClient postToContextServer+postWithTimeout endpoint / -> /mcp (fixes 404 on file-structure registry calls).

## [0.7.50]
Fix sanitize() stripping non-ASCII Unicode (em-dashes, smart quotes, accented chars) — removed \p{Print} filter that only matched ASCII; added NFC normalization fallback in replace/multi_replace; normalized oldText line endings in doReplace.

## [0.8.5]
Streamable HTTP transport (POST /mcp + GET /mcp SSE) — HttpMcpController; keeps legacy McpSseController for backward compat.

## [0.8.7]
Fix mkdirs silent failure — WriteUtils.atomicWrite redundant !Files.exists guard raced with createDirectories.

## [0.8.8]
Fix mkdirs boolean cast — Boolean.valueOf(toString()) not 'as boolean' under @CompileStatic.

## [0.8.9]
CODE-DEFECT-004 ContextServerClient liveness guard (contextServerReachable flag, ConnectException silenced after first hit); SKILL-UPDATE-004 server_transform file-type guard with descriptive error for non-Groovy/Java targets.

## [0.8.10]
@PostConstruct autoStartHttpCompanions — servers with autoHttpCompanion:true in mcp-http-servers.json start as HTTP child processes when filesystem stdio server starts; killed cleanly on DT/CC exit via existing stopAllOnShutdown().

## [0.8.11]
OfficeDocumentHandler — read_office/write_office actions for .xlsx/.docx/.pptx via Apache POI; wired into FileReadService + FileWriteService dispatch.

## [0.8.12]
OfficeDocumentHandler DSL bridge — XlsxAdapter/DocxAdapter/PptxAdapter via GCU; legacy flat-map paths preserved.

## [0.8.13]
ServerLifecycleService port-conflict race fix — killStalePidIfPresent guards on isPortListening + retry loop; HttpMcpController session-id poll noise already at DEBUG.

## [0.8.18]
Toon encoding support on file_read action=list (toon=true in options).

## [0.8.21]
file_read action=list returns listing_hash + knownHash short-circuit; file_list action=list wired to listing cache; file_read action=multi_grep — grep one pattern across options.paths[] in one call.

## [0.8.22]
Fix multi_grep path guard — add multi_grep to path-exempt action list so it works without a path param. SKILL.md/CLAUDE.md/USAGE.md/README doc sync.

## [0.8.23]
file_list action=list returns listing_hash + knownHash short-circuit (parity with file_read action=list).

## [0.8.25]
Fixed the create directory under missing parent problem.

## [0.8.31]
BUGFIX ServerLifecycleService.startServer() now passes -Dspring.profiles.active=http + -DMCP_MODE=http to ProcessBuilder cmd. Without these, HTTP companion processes inherited/defaulted to stdio profile, binding no port and running as useless duplicate stdio processes.

## [0.8.33]
replace_section headingStyle=text for arbitrary anchor matching in source files.

## [0.8.35]
FileReplaceService replace+multi_replace: add NFKC normalisation fallback after NFC (handles em-dash/en-dash variants, smart quotes). Fix contradictory error guidance — patch is now correctly recommended when oldText contains non-ASCII. See practice #214.

## [0.8.40]
Fix Unicode corruption on stdio transport. Two changes: (1) StdioMcpServer.groovy — InputStreamReader(System.in) now uses explicit StandardCharsets.UTF_8 (was JVM default Cp1252 on Windows, corrupted U+2192 and other non-Latin-1 chars in tool params causing file_write replace to fail silently). (2) McpGroovyFileSystemServerApplication.main() — System.setOut(PrintStream UTF-8) so JsonRpcWriter output also encodes Unicode correctly.

## [0.8.41]
ServerLifecycleService.doEnsure() early-exit via isPortListening(port,1,0) before startServer. ContextServerClient @PostConstruct eagerResolveSessionId() — async session ID prime at startup eliminates 'new session unknown' log spam. FileReplaceService new replace-threshold-kb=150 separate property. FileReadService unknown-action error lists valid actions. ExecuteService workingDir error shows allowed dirs.

## [0.8.42]
ContextServerClient.resolveSessionId() fix — null result from JDBC no longer cached (was blocking retries). HTTP fallback log message clarified as expected-in-MCPB. resolveSessionId() now retries JDBC on every call until active_session row exists. Fixes session_working_files always getting session_id='unknown' in MCPB mode.

## [0.8.44]
FS-T7: FileStructureReader.doGetMethod() surfaces fallback:true + fallback_note when regex scanner used (AST compile error). FS-T8: ChunkBufferService.getWriteChunkStatus() + FileChunkWriter.doChunkStatus() + FileWriteService action=chunk_status — returns receivedChunks/missingChunks/ready:bool so callers can verify all chunks arrived before finalise_write.

## [0.8.46]
FS-T6 — doPatch empty/missing options.replacements now returns textResponse([error:..., hint:...]) instead of McpResponse.error(-32602). DT was rendering -32602 as opaque 'Tool execution failed' rather than showing the message. textResponse wraps in MCP content block so DT shows the error map as readable text.

## [0.8.47]
Fix A'' — positionalReplace in doReplace/doMultiReplace: unicode NFC/NFKC normalisation now uses per-position replace so only the matched region is rewritten, not the whole file (ideation #35). Fix B — per-entry normalisation tracking in doMultiReplace: each entry independently resolved, no global NFKC clobber of ASCII entries. Fix C — sequential boundary patch (endLine==EOF) within 60s now BLOCKED with clear error. Fix D — lines_shifted added to all patch responses. Fix E — tail_content (last 5 lines) included in boundary patch responses. Fix F — pre-apply brace balance check for .groovy/.java boundary patches. Fix G — removed_lines snippet in patch response.

## [0.8.48]
RCA-1 McpResponse.toolError() — all tool handler errors now return isError:true content (not JSON-RPC error object); Claude Desktop was silently swallowing -326xx errors. RCA-2 doMultiReplace: suffix/prefix partial overlap detection + simulation pass before apply (entry-makes-entry-unfindable fails whole batch). RCA-3 requires_reread:true on boundary patches (startLine==1 OR endLine==last); recentPatches only updated after successful write. RCA-5 doMultiReplace applies in reverse position order. RCA-6 FileTransformService all errors via toolError. RCA-7 checkBraceBalance runs on simulated result BEFORE atomicWrite. RCA-8 legacy specs updated to new isError:true contract. TDD: FileContractSpec CT-1..CT-13 all green.

## [0.8.49]
Fix F extended — FilePatchService brace delta check now covers ALL mid-file .groovy/.java patches, not just boundary patches. New algorithm: per-replacement brace delta check (removedLines delta must equal newText delta). Catches the exact failure mode where a patch removes 'if (!x) {\n body' (delta +1) but replaces with flat content (delta 0), orphaning the closing } in the surrounding scope. TDD: CT-14 (delta mismatch blocked) + CT-15 (balanced replacement passes). Full suite CT-1..CT-15 green. Root cause of PipelineExecutionService corruption session.

## [0.8.50]
RCA-1 COMPLETION — bulk McpResponse.error(requestId,-326xx) -> toolError() across 14 service files (92 replacements). v0.8.48 claimed this fix but only converted a subset of call sites; the remainder were silently left as JSON-RPC error objects that Claude Desktop swallows. Root cause of incomplete 0.8.48 fix: fix applied manually file-by-file using server_transform/multi_replace with too-narrow scope; deep service subpackages (ExecuteService, ToolsService, FileChunkWriter, FileContentReader, FileMetaReader, FileStructureReader, ReadResponseHelper, OfficeDocumentHandler) were missed entirely. Fix verified via Python bulk regex replace + post-scan clean check. 92 occurrences in 14 files. McpController.groovy + HttpMcpController.groovy excluded (correct to use .error() for protocol-level dispatch). FileReplaceService already clean from 0.8.48. TDD: FileContractSpec CT-1..CT-15 preserved; CT-16 added (containment overlap surfacing). FileServicesSmokeSpec: chunk_status unknown-session test updated to isError:true contract.

## [0.8.51]
ServiceErrorContractSpec — static analysis contract test added. Walks src/main/groovy recursively via Files.walkFileTree, asserts zero matches of McpResponse.error(requestId,-326xx) in service handlers. Excludes McpController.groovy + HttpMcpController.groovy (protocol level, correct). Prevents silent re-introduction of swallowed errors in any future edit. TDD: 59 tests, 0 failures, 0 skipped (+2: zero-violations scan + exclusions sanity check).

## [0.8.52]
McpResponse.error() renamed to protocolError() — compiler-enforced + spec-enforced contract. McpController + HttpMcpController updated to call protocolError(). ServiceErrorContractSpec rewritten (v0.8.52): 4 tests, fully recursive via Files.walkFileTree. Test 1: McpResponse.error() must not exist anywhere (compile-level removal). Test 2: McpResponse.protocolError() must not appear in non-controller service files. Test 3: controller files exist and actually use protocolError() (exclusion is real). Test 4: src/main/groovy accessible + non-empty (guards vacuous scan on CWD drift). findProjectRoot() resolves project root by walking up to build.gradle — no fragile CWD reliance. TDD: 61 tests, 0 failures, 0 skipped.

## [0.8.53]
Fix C — session-scoped range read cache intercept (ContextServerClient.checkRangeCache/recordRangeCacheAsync, FileReadService range+get_method cache check/record). CT-19..CT-23 added to FileContractSpec (all pass). CT-17 pre-existing failure logged to idea #52 (ReplaceMethodTransformer signature validation missing).

## [0.8.54]
Fix D — action=multi guard for unranged ontology-indexed files (ContextServerClient.isOntologyIndexed, FileReadService BLOCKED_UNRANGED_INDEXED_READ per-path). Fix F FS — ContextServerClient.invalidateFileAsync (POST /invalidate), FileWriteService post-write invalidation hook. Fix #52 — ReplaceMethodTransformer signature validation (CT-17 now green). FileContractSpec CT-23: 23/23 pass.

## [0.8.58]
MCP-EFFICIENCY-BUILD-BRIEF-V1 Turn 4 — New-3: _tok estimate injected into every textResponse payload (Map payloads only, chars/4). AbstractFileService.textResponse enriched. CT-32: append_section wrong option name returns structured error. FileContractSpec 32 tests. Practice #424 (section transforms use content not newContent). Turn 2 — Fix C (get_method now records real startLine/endLine to range cache, parseResponsePayload helper added). CT-30 (server_transform extension guard), CT-31 (replace_method wrong option name). Practice #422 (replace_method requires newBody not newMethod). Fix E — InsertBeforeMatchTransformer: matchLast=true (alias for occurrence=-1) and fromLine=N (1-based, skip occurrences before line N) options. Both compose: fromLine restricts window first, matchLast/occurrence resolves within window.

## [0.8.59]
CT-33..CT-53 contract tests (checksum/stat/exists/diff/write/append/head/tail/info/grep — 21 new, total 100). Idea #62: file_read action=multi with knownHashes or compact=true now exempt from BLOCKED_UNRANGED_INDEXED_READ guard. Idea #16: server_transform insert_before_match — options.matchIsRegex=true compiles match as Pattern.find() not contains(). copyToJarsDir: auto-updates mcp-http-servers.json jar ref + server_versions in best_practices.db on every deploy.

## [0.8.60]
CT-54..CT-58 from log analysis 2026-04-16. doGetMethod: add isFile() guard before hash-check (was missing — directory paths returned 'method not found' instead of toolError). CT-57: patch without expectedHash confirmed working (degraded safety). CT-54/55/56: grep/read/range on dir already toolError-safe — contracts added to lock that in. URLClassLoader fix: use Thread.currentThread().contextClassLoader as parent (not null) so java.sql.Driver is visible to sqlite-jdbc driver loaded in isolated CL.

## [0.8.61]
CT-59..CT-63 replace contract tests (happy-path, multi-match ambiguity, no-hash degraded safety, multi_replace happy-path, missing-file guard). FileReplaceService.doReplace: Files.exists() check added before Files.size() — missing file now returns toolError instead of uncaught NoSuchFileException (CT-63). CT-60 spec assertion updated to match FS actual wording ('appears N times / must be unique'). Practice #433. 110 tests total, all green.

## [0.8.62]
CT-64..CT-65 non-ASCII oldText contracts. CT-64: replace where oldText contains non-ASCII chars (e.g. section-sign U+00A7 in doc comments) returns toolError with non_ascii_hint field directing use of action=patch. CT-65: ASCII-only not-found omits non_ascii_hint (no false positives). Root cause: G4 session AwToCsSignalClient resolveActiveSession() doc comment had \u00a7 in oldText — FS correctly blocked it. Behaviour was already correct; contracts added to lock it in. 112 tests total.

## [0.8.63]
CT-66b..CT-69 bare-box-drawing-at-line-start contracts + FS-T10 check. Root cause (G1 session): multi_replace oldText ended mid-section-divider, leaving trailing \u2500\u2500\u2500 chars without // prefix -> Groovy 'Unexpected character'. Fix: checkBareBoxDrawing() runs on simulated result for .groovy/.java/.kt files before atomicWrite in both doReplace and doMultiReplace. Returns structured error with bare_box_drawing_hint if any line starts with U+2500..U+257F outside a comment. .txt/.md/.adoc exempt. CT-67 (correct // prefix passes) + CT-69 (.txt exempt) green.

## [0.8.64]
Tool hint clarity — knownHash verbose description updated for action=range to warn that passing knownHash suppresses content (returns unchanged:true). Prevents caller confusion from misleading hint wording.

## [0.8.65]
D5 fix — McpController.handleRequest() session ID hardcode resolved.

## [0.8.66]
CT-74 fix — doPatch now validates startLine/endLine presence before int cast. Missing line numbers return structured toolError instead of NullPointerException/ClassCastException.

## [0.8.67]
CT-DR-1..CT-DR-4 destructive-replace ratio guard. doReplace now rejects when removed content exceeds threshold and added content is less than 20% of removed (guards accidental wipe). force=true escape hatch available. Structured error includes removed/added char counts.

## [0.8.68]
CT-77..CT-79 patch expectedRemovedText content guard. doPatch validates that the lines being replaced actually match options.expectedRemovedText when supplied. Prevents wrong-range patches from silently corrupting files.

## [0.8.69]
FIX-6A — BLOCKED_UNRANGED_INDEXED_READ error now includes known_hash field so callers can immediately pass knownHash on retry without a separate read round-trip.

## [0.8.70]
FileReadService.getToolDefinitions() now DB-driven via ContextServerClient.getHelpSection(). Tool description for file_read loadable from CS help_sections at startup; falls back to DEFAULT_DESC if CS unreachable. DT restart required to reload after CS section update.

## [0.8.71]
CT-80/CT-81 — patch paren-delta guard (FilePatchService). Patch on .groovy/.java that removes/adds unbalanced parentheses is now a hard reject (file NOT modified). Mirrors the brace-delta guard added in 0.8.49. CT-80: delta mismatch blocked. CT-81: balanced replacement passes.

## [0.8.72]
CT-RW-1..5 — replace structural safety (TDD). CT-RW-1: replace on .groovy/.java with unbalanced brace in newText is now a hard error (file NOT modified) — same as patch/multi_replace. Previously only a warning. CT-RW-3: DESTRUCTIVE_REPLACE guard now accepts force=true escape hatch for legitimate large deletions. CT-RW-4: DESTRUCTIVE_REPLACE error message now includes 'pass options.force=true' hint. CT-RW-5: replace with oldText not found returns clear not-found error (pre-existing behaviour, now contract-tested). Full suite: 143 tests, 0 failures.

## [0.8.73]
CT-EH-1 — expectedHash is now MANDATORY for replace|patch|multi_replace (FS TDD). Root cause: absent expectedHash allowed silent double-writes and cross-session file bleed. FileReplaceService.doReplace: warn->toolError when expectedHash absent. FileReplaceService.doMultiReplace: same. FilePatchService.doPatch: same. FileWriteService.promoteTopLevelParams: fix — when oldText+expectedHash both top-level, case 'replace' block now seeds from merged (not raw options), so expectedHash carried forward. CT-EH-1a/b/c: reject replace|multi_replace|patch when expectedHash absent. CT-EH-2: stale expectedHash -> drift guard fires, file unchanged. CT-EH-3: correct expectedHash -> succeeds (guard not over-blocking). CT-57/CT-61: updated from 'succeeds without hash' to 'rejected, file unchanged'. CT-63: updated to pass dummy expectedHash so file-not-found fires (not hash guard). FileServicesSmokeSpec patch tests: expectedHash added. FileWriteService.getToolDefinitions: compact+verbose descriptions updated to reflect mandatory. CS tool_descriptions row inserted for file_write with correct mandatory language. CS help_sections tool_desc_file_read updated: last line corrected from 'optional' to 'mandatory'. Full suite: 153 tests, 0 failures.

## [0.8.74]
DB-driven tool description for FileWriteService (idea #109 completion). @PostConstruct init() loads tool_desc_file_write (compact) and tool_desc_file_write_verbose from CS help_sections at FS startup. Falls back to DEFAULT_DESC_COMPACT/VERBOSE static constants if CS unreachable. help_sections rows seeded: tool_desc_file_write + tool_desc_file_write_verbose. Tool description for file_write is now updatable via CS context_write without a build or jar deploy. DT restart required to reload after CS section update. ContextServerClient.getHelpSection() already implemented (v0.8.70) — reused. FileReadService (v0.8.70) + FileWriteService (v0.8.74) are now both DB-driven. Idea #109 status updated to delivered.

## [0.8.76]
knownHash hint injection. ReadResponseHelper.injectKnownHashHint() added. FileContentReader.doRead/doRange and FileStructureReader.doGetMethod now inject _knownhash_hint into every content response where options.knownHash was NOT passed. Root cause: @PostConstruct fires before CS HTTP companion (:8082) is ready to accept connections. ServerLifecycleService.autoStartHttpCompanions() spawns the companion process but returns immediately after fork — :8082 is not yet listening when FileReadService/FileWriteService init() call getHelpSection(). Fix: both init() methods now retry 3 times (0ms / 300ms / 700ms) before falling back to DEFAULT_DESC. Covers the typical 200-500ms companion startup window. Safe: Thread.sleep on Spring @PostConstruct thread; no blocking on hot path. Fallback unchanged — DEFAULT_DESC_* always used if all retries fail.

## [0.8.77]
FIX-KH-AUTO: ContextServerClient.storeFileHashAsync/lookupFileHash via CS /fileHashCache. ReadResponseHelper: checkKnownHash(autoLookup=true) for doRead only (Option A, brief s18.3); storeAndHintKnownHash replaces injectKnownHashHint; feature flag auto-kh-lookup.enabled.

## [0.8.78]
FIX-KH-AUTO hardening. ReadResponseHelper.autoKhHintsSuppressed flag: hint suppressed when autoLookup active+CS available (token noise reduction). FileHashAutoLookupSpec CT-KH-AUTO-9..13 (malformed hash, persistent null, same-length content change, hint suppression, hint restored when auto disabled).

## [0.8.79]
FIX-5 circuit breaker (CLOSED/OPEN/HALF_OPEN) replaces permanent boolean latch in ContextServerClient. Fixes KH-AUTO being permanently disabled for entire sessions when CS starts after FS. CS recovers after backoff [5s,15s,30s,60s]. onCsSuccess() closes circuit on any successful fileHashCache hit. All contextServerReachable references replaced with isCsReachable()/onCsConnectFailure()/onCsSuccess(). CT-KH-AUTO-14..17 added.

## [0.8.80]
FIX-6 shadow auto-KH for range/get_method (E2E-FIX-BRIEF-2026-05-01). ReadResponseHelper.shadowAutoKhProbe() called after doRange (FileContentReader) and doGetMethod (FileStructureReader) builds its response map. Shadow mode: CS hash lookup + disk hash compare; if match annotates _shadow_kh:true, if stale annotates _shadow_kh:false and updates cache async. Never returns unchanged:true (read semantics unchanged). Graduate to active once shadow accuracy >=99% over 3 sessions. New field: ReadResponseHelper.autoKhShadowEnabled (@Value auto-kh-shadow.enabled, default true). CT-KH-AUTO-18..20 added and GREEN (20/20 total).

## [0.8.81]
FIX-KH-RANGE-AUTO — server-side auto range-cache lookup without caller supplying knownHash. FileReadService: @Autowired StructureCache; case 'range' derives fileHash from structureCache before the existing Fix C gate, enabling checkRangeCache to fire on repeat reads. case 'get_method': same auto-lookup using (0,0) sentinel entry; recordRangeCacheAsync now records both the actual line range AND the (0,0) sentinel for next-call detection. ReadResponseHelper.storeAndHintKnownHash: hint suppression now scoped to autoStore=true (whole-file reads only) — range/get_method always emit _knownhash_hint. CT-FS-RANGE-AUTO-1..4, CT-FS-GM-AUTO-1, CT-FS-HINT-RANGE-1 added and GREEN. Source: KH-BOOTSTRAP-ANALYSIS-2026-05-03.md v2.0 PART 1 FIX.

## [0.8.82]
OW-3 fix — ContextServerClient.resolveSessionId stale cache root cause. Removed permanent cache-on-first-resolve pattern. resolveSessionId now calls telemetryService.readActiveSessionId() on every invocation and compares against cached value. If live active_session differs (DT restart or new context_lifecycle start), cache is updated before returning. JDBC read is sub-millisecond; cost is negligible. Root cause: cache-forever meant all recordRangeCacheAsync writes and checkRangeCache lookups used the prior session ID after a DT restart, causing 100% cache misses and real_kh_pct stuck at ~15% despite FS 0.8.81 auto-range-cache.

## [0.8.83]
SecurityService — make DANGEROUS_SCRIPT_PATTERNS configurable via application.yml. Replaced hardcoded private static final List with @Value-bound dangerousPatternsConfig, allowedLiteralsConfig, and executorExtraPatternsConfig. Allowlist scrubs known-safe literals (Class.forName('org.sqlite.JDBC')) before pattern check so JDBC boilerplate is never blocked. Per-executor extras let python/bash keep .execute() blocked while groovy eval stays clean. ProcessBuilder removed from global list (internal tooling). application.yml: new mcp.script.dangerous-patterns, allowed-literals, executor-extra-patterns keys. No behaviour change for existing blocked patterns.

## [0.9.0]
FS Read/Write Architecture refactor — clean-sheet extraction of six helper classes resolving 13 accumulated defects across FileReplaceService, FilePatchService, FileContentReader, and WriteUtils. Source: FS-READWRITE-ARCHITECTURE-BRIEF-0.9.0.md.

New helpers: WriteContext (D1/D3/D4/D13 — unified file load, size cap, strict charset decode, binary guard), TextMatcher (D2 — NFC/NFKC/box-drawing Unicode match with original-span offsets, eliminating wrong-offset replacement bug), MultiReplaceValidator (D9 — three validation phases extracted from doMultiReplace), StructuralGuard (D5/D8 — pre-write brace/paren/bare-box guards with string-strip heuristic; dead post-write advisory removed; brace_warning field eliminated), DestructiveChangeGuard (D6/D10 — bounded LRU maps capped at 200 entries; ratio guard now uniform across replace/multi_replace/patch), WriteCommitter (D11 — final pre-commit drift gate re-reads file hash before atomicWrite).

Read-side: D7 fix — _knownhash_hint for range reads corrected to explicitly say do NOT pass knownHash to action=range. D12 fix — normaliseOptions throws InvalidOptionsException on malformed JSON (invalid_options error) instead of silently returning empty map. doGrep unified to single-pass implementation (D8).

FileReplaceService: 615 → 327 lines. FilePatchService: 405 → 348 lines. All existing CT-1..CT-81 tests preserved and green. New test specs: WriteContextSpec, WriteCommitterSpec, TextMatcherSpec, StructuralGuardSpec, DestructiveChangeGuardSpec, MultiReplaceValidatorSpec, FileWriteContractSpec, FileReadContractSpec.

Changelog migrated from build.gradle comments to CHANGELOG.md.

---

## [0.9.1]
Ontology-first guard — `ReadResponseHelper.maybeAddOntologyGuardHint()` injects `_ontology_guard_warn` on `action=read` of any `.groovy` or `.java` file that is confirmed indexed in the ontology (via `ContextServerClient.isOntologyIndexed(fileStem)`, 500 ms timeout, fail-silent). Reminds Claude to call `context_read scope=ontology action=locate` before expensive whole-file reads; targeted range reads are unaffected. Feature-flagged: `mcp.filesystem.ontology-guard.enabled` (default `true`). No behaviour change when CS is unreachable.

## [0.9.2]
Ontology guard range hint — `ContextServerClient.getOntologyRange(fileStem)` replaces the separate `isOntologyIndexed` call: one HTTP call to `scope=ontology action=locate` now returns `{found, source_line, end_line}` in a single round-trip. `ReadResponseHelper.maybeAddOntologyGuardHint()` updated to use this; when class bounds are available it additionally injects `_ontology_guard_hint: "Call range startLine=N maxLines=M instead (source: ontology index)"` alongside the existing `_ontology_guard_warn`, converting the advisory from "you did the wrong thing" to "here is the correct call". Guard behaviour unchanged when CS is unreachable or file is not indexed. New test spec: `OntologyGuardHintSpec` (OGH-CT-1..6, including transport-independence contract).

## [0.9.3]
Replace pre-flight guard (Bug #107 fix) — two layered defects closed.

**Bug A — post-write side-effects on toolError:** `McpResponse.toolError()` is implemented as `success()` wrapping `isError:true`, so `response.error == null` was `true` even for error responses. The post-write integrity block (structure cache invalidation, file-registry upsert, ontology reindex) fired unconditionally after every `action=replace` call, including rejected ones. Fixed by extracting `boolean isToolError = (response.result as Map)?.get('isError') == true` and gating the post-write block on `&& !isToolError`. Fix is transport-invariant: both STDIO and HTTP paths converge at `handler.handleToolCall()` in `FileWriteService`; neither controller layer is touched.

**Bug B — no early pre-flight gate for replace:** Validation of required `oldText` / `newText` params only existed deep inside `doReplace()`, after the dispatch switch, meaning the post-write block was always reachable on the error path. Added an explicit pre-flight gate in `FileWriteService.handleToolCall()` immediately after `promoteTopLevelParams()`, before dispatch. Gate uses `return` (not `response =`) so it exits the method entirely, bypassing both the switch and the post-write block. Defence-in-depth: `doReplace()` validation retained as secondary guard.

**Doc gap — options field descriptions:** `oldText` and `newText` descriptions in `getToolDefinitions()` now explicitly state `REQUIRED for action=replace` (not just "required for replace" buried in prose). The `options` object description now leads with an action-specific required-field summary so schema-aware clients see the constraint before sending.

**TDD:** 4 new named contracts in `FileWriteContractSpec` — CT-FW-RG-1 (empty options → toolError, file unchanged), CT-FW-RG-2 (newText only → toolError, file unchanged), CT-FW-RG-3 (oldText only, newText key absent → toolError, file unchanged), CT-FW-RG-4 (pre-flight toolError does not trigger post-write side-effects, verified by hash stability). All 7 specs in `FileWriteContractSpec` green.

## [0.9.4]
ServerLifecycleService adopt fix (BUILD-5) — `startServer` and `doEnsure` now adopt
untracked processes when a port is already listening at eager-start or ensure time.

**Root cause:** `pingMcp(port)` (used in `killStalePidIfPresent`) sends an MCP
`initialize` JSON-RPC request. AW's HTTP port 8084 is a REST endpoint (`/aw/*`), not an
MCP protocol endpoint, so `pingMcp` always returns `null` for AW. This caused
`killStalePidIfPresent` to fall through to the evict path, which failed (process alive),
leaving the port occupied. `startServer` then returned early with no `registry.adopt()`
call, so AW always appeared as `managedBySession=false, processAlive=false` even though it
was genuinely running.

**Fix:** Added adopt-on-detect guard in both `startServer` and `doEnsure`:
```groovy
if (!registry.isOwned(name) && !registry.isAdopted(port)) {
    registry.adopt(name, port)
    result.put('adopted', true)
}
```
Result: AW and any other untracked eager process is now adopted on first `start_eager` or
`ensure` call. `managedBySession=true` confirmed via `server_lifecycle status verbose=true`
after DT restart. `processAlive` remains `false` for adopted processes (no Process handle
held); this is correct and expected.

## v0.9.5

v0.9.5: BUILD-16B — `extractOutcome` handles tool-level `isError=true`; package-accessible for TDD.

### Fixed: `McpController.extractOutcome` — tool-level error detection

Prior to this version `extractOutcome` only detected protocol-level errors (`response.error != null`).
Tool-level errors returned via `McpResponse.toolError` (which sets `result.isError=true`) were
recorded as `outcome='success'` instead of `outcome='error'` in `tool_call_telemetry`.
Fixed by adding `result instanceof Map && isError==true` check, matching the CS `deriveOutcome` logic.
`extractOutcome` visibility changed from `private static` to package-accessible so `TelemetryOutcomeSpec` can call it directly.

### New spec: `TelemetryOutcomeSpec` CT-16B-1..5 (5/5 GREEN)


## v0.9.6 — StructuralGuard `allowStructuralEdit` bypass + append-on-code warning

v0.9.6: fix #142 (StructuralGuard no-bypass trap) + append-on-code soft warning. Brief: FS-CS-FRICTION-FIXES-2026-05-22.

### Fixed: `StructuralGuard.checkAll` — add `allowStructuralEdit` bypass (fix #142)

Prior to this version, when a prior `action=append` on a code file left an orphaned `}`,
every subsequent targeted repair attempt was also rejected by `StructuralGuard` (net-negative
brace delta) with no escape path. The only workaround was a full-file rewrite costing ~8
extra tool calls.

`checkAll` now accepts `boolean allowStructuralEdit = false`. When `true`:
- `checkBraceDelta` and `checkParenDelta` are **skipped**
- The brace mismatch is still **logged as WARN** for observability
- `checkBareBoxDrawing` is **never bypassed** — it guards against corrupted AI output

Callers pass the flag via `options.allowStructuralEdit=true` in `file_write` options.
Threaded through `FileReplaceService` at both `replace` and `multi_replace` call sites,
and through `FilePatchService` at the `patch` call site (missed in initial implementation).
Static `org.slf4j.Logger log` field added to `StructuralGuard` to support the WARN.

### Feature: append-on-code soft warning

`FileContentWriter.doAppend` now detects when `action=append` targets a `.groovy/.java/.kt/.kts`
file and includes a `code_append_warning` field in the response:

```
action=append on a code file may corrupt brace structure.
Prefer action=replace or server_transform add_method.
Set options.suppressCodeAppendWarning=true to suppress this warning.
```

The write is **not blocked** — advisory only. Suppressible via `options.suppressCodeAppendWarning=true`.

**Contracts:** `StructuralGuardBypassSpec` CT-SG-BYPASS-1..5 (5/5 GREEN)

<!-- New entries go HERE at the bottom — append only, never edit above this line -->

## [0.9.7]

**Fix: `file_write action=write` now correctly interprets `\n` escape sequences as actual newlines.**

Claude's tool-call serialiser sends `\n` as the two-character literal sequence (backslash + n,
bytes `0x5C 0x6E`) rather than as the actual newline character (`0x0A`). Previously `doWrite`
wrote these literals verbatim, producing a single-line file containing embedded `\n` sequences
that compilers and editors could not parse.

`FileContentWriter.doWrite` now unescapes Java-style sequences before writing:
- `\n` → newline (`0x0A`)
- `\t` → tab (`0x09`)
- `\r` → carriage return (`0x0D`)
- `\\` → single backslash (double-backslash preserved)

Opt-out: pass `options.raw=true` to write content verbatim (for JSON, binary text, or any content
where literal backslash sequences are intentional).

Applies to `action=write` only. `action=replace` and `action=append` are unaffected — those paths
receive content with actual newlines already embedded.

**Contracts:** `FileContractSpec` CT-82 (write unescapes `\n`), CT-83 (raw=true preserves literals) — 2/2 GREEN. Full FileContractSpec CT-1..CT-83 clean.


## [0.9.8]
**E-5: ONTOLOGY-GATE promoted from warn-only to `block_and_observe` with `allowNoLocate` override (A6 Phase E-5 / NS-1+NS-2).**

`file_read` actions `read`, `range`, and `get_method` on ontology-indexed `.groovy`/`.java` files are now
**blocked** when no `context_read scope=ontology action=locate` call has been recorded for that file stem
this session. Mirrors the SQL-GATE pattern in CS `ContextLifecycleActionRouter.handleExecuteSql`.

**Gate behaviour:**
- Block returns `BLOCKED_ONTOLOGY_GATE` error with `locate_query`, `action`, `file`, and `hint` fields.
- `options.allowNoLocate=true` bypasses the block but increments the blocked-token telemetry counter on CS.
- Fail-open: CS unreachable, file not in ontology, or path mismatch → gate not applied.
- Path-scope guard: CS `source_file` must match the exact normalized path being read — prevents spurious
  blocks from residual ontology entries for unrelated files with the same stem.
- Feature flag: `mcp.filesystem.ontology-gate.enforced=false` reverts to warn-only.

**New API on `ContextServerClient`:** `locateCalledThisSession(stem)`, `recordLocateCalled(stem)`,
`incrementOntologyGateBlockedToken(stem)`, `writeOntologyGateObservationAsync(stem, action)`.

**New on `ReadResponseHelper`:** `ontologyGateEnforced` flag, `checkOntologyGate(normalized, options, requestId, action)`.

**`FileContentReader`:** gate callsite in `doRead` and `doRange`; new `doGetMethod` test seam delegating
to `FileStructureReader`. **`FileReadService`:** gate callsite in `get_method` case.

**Bugfix (CT-PCOMMIT-2):** `WriteCommitterSpec.readContent` helper now retries up to 3× on transient
`File not found` errors after concurrent writes, eliminating a pre-existing flaky test failure on Windows.

**Contracts:** `OntologyGateEnforcementSpec` OGE-1..11 (11/11 GREEN).
Full suite: 289/289 GREEN.

## [0.9.9] — Missing-knownHash detection + StructureCache peekHash

### Problem
`knownhash_pct=0` in `sessions_index` for sessions with eligible reads meant Claude was
issuing `file_read action=read` without `options.knownHash` on files already seen this
session, wasting 400-2000 tokens per re-read. The violation was completely silent —
nothing in the response or telemetry indicated it had occurred, so distillation had nothing
to learn from.

### Changes

**`StructureCache`** (`+peekHash`):
New `peekHash(String normalizedPath)` method — checks the internal `CacheEntry` map
without triggering any disk I/O. Returns the cached hash only if an entry exists AND the
file has not been modified since it was cached; returns `null` otherwise. Used by
`ReadResponseHelper.maybeWarnMissingKnownHash` to distinguish "file already seen this
session" from "first-time encounter" without polluting the `getHash` call sequence.

**`FilesystemTelemetryService`** (`+incrementMissingKhCount`, `+getMissingKhCount`):
New `missingKhCount` `AtomicInteger` field, reset in `resetSessionAccumulator()` alongside
the existing token/call accumulators. `incrementMissingKhCount()` and `getMissingKhCount()`
are public; the count is available to `handleRecordSessionTelemetry` for inclusion in
session telemetry summaries.

**`ContextServerClient`** (`+writeMissingKnownHashObservationAsync`):
Fire-and-forget POST to `context_write scope=session type=observation` recording the
violation. Includes file stem, action, and remediation hint. Feeds the distillation
pipeline so the gap surfaces at next bootstrap via the learning loop.

**`ReadResponseHelper`** (`+missingKhWarnEnabled`, `+maybeWarnMissingKnownHash`, `+peekStructureCache`):
- `@Value('${mcp.filesystem.missing-kh-warn.enabled:true}') boolean missingKhWarnEnabled`
  — feature flag; default on.
- `maybeWarnMissingKnownHash(response, normalized, options, action, preCachedHash)` —
  advisory check. If `preCachedHash` is non-null (file was in cache before this call) AND
  caller omitted `options.knownHash`, injects `_missing_knownhash` hint into the response
  map, fires the async observation, and increments the session counter. Does NOT block.
- `peekStructureCache(normalized)` — convenience wrapper over `StructureCache.peekHash`.
  Called by `FileContentReader` **before** the read to capture pre-read cache state.

**`FileContentReader`** (callsites in `doRead` and `doGetMethod`):
- `doRead`: captures `preCachedHash = helper.peekStructureCache(normalized)` AFTER the
  ontology-gate check but BEFORE `checkKnownHash`/`storeAndHintKnownHash`. Passes it to
  `maybeWarnMissingKnownHash` after content is assembled.
- `doGetMethod`: same pattern — `peekStructureCache` before the `structureReader` delegate
  call; `maybeWarnMissingKnownHash` injected into the parsed response map if a hint is added.

**`MissingKnownHashDetectionSpec`** (MKH-1..9, all GREEN):
- MKH-1: read without knownHash, file in StructureCache → `_missing_knownhash` injected
- MKH-2: read WITH knownHash supplied → no hint
- MKH-3: read, file NOT in StructureCache → no hint
- MKH-4: hint contains the correct cached hash
- MKH-5: correction observation written async to CS on violation
- MKH-6: `FilesystemTelemetryService.incrementMissingKhCount` called on violation
- MKH-7: feature flag disabled → no hint
- MKH-8: hint is additive — read still returns content and `file_content_hash` normally
- MKH-9: `doGetMethod` without knownHash on cached file → hint injected

## [0.9.10]
ServerLifecycleService.startServer() HTTP companion jar resolution now prefers the MCPB extension master over the claude-sync/jars snapshot. New resolveCompanionJar() reads the extension manifest.json entry_point (%APPDATA%/Claude/Claude Extensions/<mcpbExtDir>/server/<jar>) and launches that jar; falls back to jarsDir/<pinned> only when the extension/manifest is absent (e.g. mcpb:false servers like ms-graph). Start result now carries jarSource=extension|jarsDir|none. Retires the drift class where a stale or removed jarsDir copy silently took an HTTP companion down - root cause of the 2026-07-30 context-server :8082 handshake outage (flow lifecycle-start / session-end ConnectException: Connection refused, while the stdio path stayed healthy). New helpers resolveCompanionJar/jarResult/extensionsBaseDir; manifest read try/catch logs exception class (practice #626). Verified: compileGroovy clean; behavioural replay resolves all four MCPB servers from the extension, ms-graph from jarsDir, and a forced-stale pin still resolves to the real deployed jar.


## [0.9.11]
FS-EXEC-1: `execute action=cmd` ran only the FIRST LINE of a multi-line script, silently.

`doCmd` passed the script as `['cmd', '/c', script]`. `cmd /c` accepts a **single** command, so
every line after the first was discarded — with `exitCode 0` and the first command's stdout,
which is indistinguishable from full success. There was no error, no warning, and no clue in the
response that anything had been dropped.

Cost, 2026-08-21 (observation 9881): a script of `git add <paths>` then `git commit -F msg`
returned success with only CRLF warnings on stderr. The add ran; the commit never happened. The
next call, `git push`, reported "Everything up-to-date" — technically true, and reading exactly
like success. Only `git status -sb`, showing the files still staged rather than committed,
revealed it. An earlier four-command diagnostic script silently lost three of its four commands
and returned just the branch name.

`doPowershell` and `doPython` already write the script to a temp file for precisely this class of
problem, each carrying a comment that says so. `cmd` never got the same treatment. It now writes a
temp `.cmd` (with `@echo off`, and CRLF-normalised body) and invokes `cmd /c <file>`.

**Semantics, now documented in the tool description:** every line runs, in order, and the LAST
command's exit code is returned. A mid-script failure does not abort the remaining lines — the same
contract as `bash -c`, which has no `set -e`. Callers mutating state should check that state
explicitly rather than trusting a single `exitCode`. `bash` was already correct (`bash -c` handles
multi-line input); `powershell` and `python` were already correct via their temp files.

`ExecuteServiceMultilineSpec` (FS-EXEC-1/1b/1c/1d) covers three-line and two-line scripts, a
single-line script to guard the common case against regression, and asserts `@echo off` keeps
command text out of stdout. 1c and 1d passed on the old code and 1/1b failed, which is what
isolated the defect to multi-line handling rather than the test harness.

`doCmd` and `doBash` are now `protected` rather than `private` — `@CompileStatic` private methods
are unreachable from a `@CompileDynamic` Spock spec even in the same package (practice #1166,
seam 2).


## [0.9.12]
FS-EXEC-2: background execution jobs — `execute` no longer has to finish inside the client's deadline.

### The problem

`execute` is bounded by a hard **~60s timeout imposed at the MCP client boundary**, and
`options.timeout` does **not** extend it. FS honours that value in `process.waitFor`, so the work
keeps running — but the caller has already given up, and the blocked call **serialises everything
behind it**. A cold Gradle compile of `mcp-agentic-workflow` timed out at the tool boundary while
still running, then blocked the next two calls (observation 9821, chain `ef8cae5c`).

The ceiling is not ours to raise. The only real fix is to stop blocking underneath it.

### The mechanism

`options.async: true` submits the work and returns a `jobId` immediately:

| action | purpose |
|---|---|
| `execute` + `options.async` | submit, returns `{jobId, status:'running', …}` |
| `job_status` | poll — status, exitCode, elapsedMs, stdout/stderr byte counts |
| `job_output` | read output; `sinceOffset` + returned `nextOffset` tail incrementally |
| `job_cancel` | destroy the process, then cancel the promise |
| `job_list` | enumerate, newest first |

Jobs are retained 30 minutes after finishing, capped at 100 (oldest finished evicted first).

Built on **GroovyConcurrentUtils** — already an FS dependency, and the async primitive the rest of
the platform uses (AW's TaskGraph runs on the same `Promise` abstraction). `PromiseFactory.executeAsync`
supplies completion state and cancellation without hand-rolling an executor, and avoids a second
concurrency model in the same stack.

`runProcess` was refactored so the process-and-drain loop lives once, in `runAndCapture`, shared by
the synchronous path and by jobs. The child blocks if a pipe fills, so that logic must not be
duplicated carelessly. When a job is present its output is mirrored in as it arrives — so a running
build can be tailed — and the `Process` is registered so `job_cancel` kills the OS process rather
than only the promise.

### Temp-file ownership moved

`doCmd`/`doPowershell`/`doPython` deleted their temp script in a `finally`. On the async path that
`finally` fires **immediately**, deleting the script before the background job could run it — the
first async run failed with *"'…mcp-cmd-….cmd' is not recognized as an internal or external
command"*. Caught by the new specs, not in production. `runProcess` now owns the file on the sync
path, and the job owns it on the async path, deleting it on completion or cancellation.

### Tests

`ExecuteServiceAsyncSpec` (FS-EXEC-2/2b/2c/2d/2e): submit returns in <2s for a 5-second job and the
work still completes; `job_output` tails via `nextOffset` and re-reads return nothing; `job_cancel`
leaves `process.isAlive() == false`; `job_list`/`job_status` round-trip; an unknown `jobId` is an
explicit error rather than a blank status a caller could misread.

This is new capability rather than a defect fix, so there is no red-then-green here — the ~60s
ceiling is external and cannot be fixed in FS at all.

Note for anyone reading a failure in these specs: the gradle test worker's `PATH` does not include
`System32`, so cmd builtins resolve but external executables do not. The specs use an absolute
`%SystemRoot%\System32\ping.exe` for their delays. Nothing to do with FS.

Full suite 307 tests, 0 failures.


## 0.9.13 - 2026-08-26 - The companion nobody owned

**`stopAllOnShutdown` was killing shared HTTP companions, and it cost an entire session.**

On 2026-08-26 every CS-to-AW local inference call failed silently for a whole afternoon. Zero
`llm_delegations`, zero AW `workflow_events`, while `reconcile_chain_failure_class` cheerfully
returned `submitted: 25`. The cause is four lines in this file's `@PreDestroy`. From the FS log:

```
16:51:21.912  started agentic-workflow on port 8084 (pid=16436)
16:51:22.638  server_lifecycle: stopped agentic-workflow on shutdown
```

The FS instance that started AW's companion shut down **0.7 seconds later** and its `@PreDestroy`
destroyed the companion it owned. Claude Desktop starts two launcher+child pairs of every server,
so a short-lived FS instance takes down a companion that every other live instance depends on.
Nothing retries: `autoStartHttpCompanions` is `@PostConstruct`, one shot at boot.

**The category error.** `ServerRegistry` knew two kinds of process: *owned* (we started it, kill it
on shutdown) and *adopted* (someone else started it, leave it alone). An HTTP companion on a fixed
port is neither. It is **shared infrastructure** — started by whichever instance won the race to
find the port free, depended on by all of them, expected to outlive any one of them.

CS's companion survived on :8082 purely because that FS instance found it already listening and
adopted it — the log line `HTTP companion context failed to start: already listening on port 8082`
is what saved it. AW's did not, because that instance started it. The asymmetry was ordering luck,
which is the definition of a race the code does not know it is running.

**The fix: `stopAllOnShutdown` now stops nothing.** It logs what it is leaving running and writes
the runtime record. No `destroy()`, no `clearOwned()` — the registry entry and the runtime record
are exactly what let the next start find, ping and *adopt* a live companion instead of spawning a
duplicate that loses the bind race.

This is not a new policy so much as removing the one place that disagreed with the existing one.
`killStalePidIfPresent` already pings a live port, **adopts** a healthy server and evicts only an
unresponsive one. Cleanup at next start was always the design.

Trade-off, stated plainly: companions now outlive Claude Desktop until something evicts them. That
is strictly better than the previous behaviour, which was not "clean shutdown" but "killed at a
random moment mid-session, whenever a transient instance happened to exit". To stop one
deliberately, `server_lifecycle action=stop` still does exactly that — an explicit request from a
caller who means it, rather than a side effect of one instance exiting.

**New spec `ServerLifecycleShutdownSpec`** — the first test this service has ever had, which is
its own finding for the component that failed. SL-1 shutdown does not destroy a companion, SL-2 it
stays in the registry so an explicit stop can still reach it, SL-3 the runtime state still records
it so the next start adopts rather than re-spawns (practice #1485, assert on persisted state). All
three confirmed failing on 0.9.12 first — SL-1 with `TooManyInvocationsError`, which is the defect
reproduced rather than merely a missing method.

**Corrected from the same investigation.** An earlier reading claimed `startServer` reports the
spawn rather than the bind. It does not: it calls `waitForPort(port, 10)` and only logs `started`
on success. The 8084 companion really did bind. It was killed 0.7s afterwards.

**Not fixed here, deliberately.** Two FS instances can still both pass `isPortListening` and both
spawn a companion; the loser dies with "Port 8084 was already in use". With this fix the winner
survives, so the cost is one wasted JVM start rather than a dead companion. A cross-process lock
is the real answer and is worth doing on its own, not inside a fix for something else.

Also noted: `dtOwned` in `mcp-http-servers.json` is read by no code at all. It sits on the
filesystem and context entries and not on agentic-workflow, so it reads exactly like the flag that
explains all of this. It explains nothing. Wire it up or delete it.

Suite 310 / 0.

---

## v0.9.15 (2026-09-02) — FS-EXEC-PATHEXT: powershell silently refused to run native executables

**Symptom.** `execute action=powershell` returned `exitCode: 0` with empty stdout AND empty stderr
for every invocation of `git.exe`, while cmdlet output from the same script came back normally.
The identical query via `action=cmd` returned the correct output immediately. Forty minutes
earlier, before the server process was restarted, the same powershell script had worked — same
version, so the trigger was environmental rather than a code change.

**Why it was dangerous rather than merely annoying.** An empty `git status --porcelain` reads as a
CLEAN TREE. This platform's own working practice requires checking `git rev-parse HEAD` against
`origin/<branch>` before believing a push happened; under this defect both sides return the empty
string and compare equal. A verification step that passes because both of its inputs are missing.
Same family as `catch(Exception ignored)` around a call feeding a counter: the failure presents as
a legitimate zero.

**Diagnosis.** Both actions share one `runProcess`, one `ProcessBuilder`, one set of reader
threads — only the interpreter differs — so the divergence could not be in FS's process plumbing,
environment inheritance, reader threads or charset handling. Redirecting the native command to a
file produced an *empty file*, which eliminated every remaining stream-capture explanation.
`Start-Process` on the same path worked and printed the version.

**Root cause.** The child inherited `PATHEXT=.CPL`. With `.EXE` absent from PATHEXT, PowerShell
classifies `git.exe` as a **document** rather than an application and hands it to file-association
activation instead of running it. `$LASTEXITCODE` is never set, `$?` stays `True`,
`$Error.Count` is 0, both streams are empty, exit code 0. Inside a pipeline it surfaces as
`CantActivateDocumentInPipeline`, which was the tell. `cmd.exe` was immune because it normalises
PATHEXT itself rather than trusting what it inherits.

**Fix.**

- `ExecuteService.repairPathExt(env)` — applied to every spawned child, AFTER caller
  `envOverrides` and only when the effective value cannot run executables, so a caller passing a
  working PATHEXT keeps exactly that one. Existing entries are preserved and appended to the
  standard set rather than replaced; the inherited value may be wrong without being worthless.
  Logs a warning when it repairs, so the condition is visible rather than silently corrected.
- `-InputFormat None` added to the powershell invocation. ProcessBuilder hands powershell a stdin
  pipe that is never written to and never closed.
- `doPowershell` made `protected` — a `@CompileStatic` private method is unreachable from a
  `@CompileDynamic` Spock spec even in the same package (practice #1166 seam 2), so there was no
  seam to test it through. `doCmd` already had this treatment; powershell never got it, which is
  why no spec covered this path at all.

**Specs.** `ExecuteServiceNativeCommandSpec`, confirmed red before the fix.

- PATHEXT-1 — a native executable's stdout is captured when PATHEXT lacks `.EXE`. Asserts the
  cmdlet half first, so the native assertion cannot pass or fail for the wrong reason.
- PATHEXT-2 — `cmd` and `powershell` agree on the same native command under the same hostile
  PATHEXT. This is the controlled comparison that would have caught it on day one: neither path
  looked wrong on its own, only the difference between them did.
- PATHEXT-3 — a caller PATHEXT that already works is preserved. The repair fixes a broken
  inheritance, it does not overwrite intent.

Suite 320 tests, 0 failures.

**Known residue.** The reader-thread bodies in `runAndCapture` still have no try/catch, and
`stdoutThread.join(remainingMs)` can time out and return a partially-drained buffer as if
complete. Neither caused this defect — the marker text proved the stdout thread survived — but
together they are why the failure was invisible: FS cannot currently distinguish "the child
produced nothing" from "our reader died or was abandoned". Worth closing separately.

### v0.9.15 — verified live after restart (2026-09-02)

`server_versions` reads `filesystem 0.9.15`. The exact call that returned nothing an hour earlier
now returns, via `execute action=powershell`:

```
inheritedPATHEXT_seen_by_script = .COM;.EXE;.BAT;.CMD;.VBS;.JS;.WS;.MSC;.CPL
git version 2.55.0.windows.2
lastexit = 0
master                        <- git -C <repo> rev-parse --abbrev-ref HEAD
```

The repaired value is the load-bearing detail: the standard set is restored **and the inherited
`.CPL` is preserved on the end** rather than discarded. That is the difference between repairing a
broken inheritance and overwriting the caller's environment, and it is what PATHEXT-3 exists to
hold. The push check the working practice mandates — `git rev-parse HEAD` against
`origin/<branch>` — now compares two real hashes rather than two empty strings.

---

## v0.9.16 (2026-09-03) — FS-EXEC-STREAM: a dead reader was reported as an empty one

Closes the known residue recorded when 0.9.15 shipped.

**The defect.** `runAndCapture` started two virtual threads whose bodies had no try/catch and
whose completion was never checked. An exception inside the drain loop — `IOException: Stream
closed`, a decode fault — killed the thread silently and left an empty StringBuilder, and the
method returned `exitCode 0` with empty stdout and nothing to distinguish it from a command that
legitimately printed nothing. The second half has the same effect: `join(remainingMs)` can time
out, leaving the thread alive and the buffer partially drained, and that partial buffer was
returned as though it were the whole output.

So FS could not tell "the child produced nothing" from "our reader died", and reported the second
as the first. Identical in shape to the PATHEXT defect fixed one layer up in 0.9.15, and to
`catch(Exception ignored)` around a value feeding a counter: the failure presents as a legitimate
zero. An empty `git status --porcelain` reads as a clean tree.

**Why it had never been covered.** The drain loop was inline in a private method, so the failure
could not be constructed from a spec at all. An untestable condition is one nobody tests.

**Fix.**

- `pumpStream(InputStream, Closure)` extracted as a **protected** seam — practice #1166 seam 2,
  the same treatment `doCmd` and then `doPowershell` needed.
- Both reader closures wrapped, catching `Throwable` rather than `Exception` so an Error in a
  virtual thread cannot vanish either. The failure is recorded in a per-stream `StreamState`,
  never swallowed.
- After the joins, a thread still alive is recorded as `abandoned: join timed out after Nms` —
  the partial-drain half of the defect.
- `runAndCapture` now returns `streamsOk` and `streamError`, and `success` requires
  `exitCode == 0 && streamsOk`. **An exit code is evidence the child finished, not evidence we
  know what it said.**
- `runProcess` surfaces `stream_error` in **both** response shapes. Compact is what most callers
  read, and a guard present only in the verbose shape is one most callers never see.

**Specs.** `ExecuteServiceStreamCaptureSpec`, confirmed red against the pre-fix behaviour by
reverting the response-side gating and re-running:

- STREAM-1 — the control. A healthy run still succeeds and reports no stream error, so the fix
  cannot pass by failing everything. Passed both before and after.
- STREAM-2 — a reader that throws must not yield success with empty output. Failed before on
  `r.success == false`; the pre-fix code returned `success: true` with empty stdout.
- STREAM-3 — the compact shape carries the reason too. Failed before.

Suite 323 tests, 0 failures (320 before).

## [0.9.17]

Session identity moved off the machine-wide singleton, and a manifest that had been understating
the server by half.

**FS no longer reads `active_session`.** It was `SELECT session_id FROM active_session ORDER BY id
DESC LIMIT 1` against a table declared `CHECK (id = 1)` — one row per machine, while the MCP stdio
contract is one JVM per client connection. With two Claude chats open, the second chat's bootstrap
overwrote the row the first was resolving through, and FS attributed one chat's telemetry and
range-cache keys to the other. Nothing errored. **The process is the chat**, so identity is now
per-process.

- `ProcessIdentity` (new) — `OWNER_KEY` = `fs-<pid>-<jvmStartMillis>-<random>`. The JVM start time
  is load-bearing: an OS reuses pids, so pid alone would let a new process inherit a dead one's
  claim.
- `FilesystemTelemetryService.readActiveSessionId()` resolves in three steps and stops: in-process
  claim → own `session_claims` row (keyed on `OWNER_KEY`) → **null**. It returns null rather than a
  sentinel, because a manufactured value lands upstream of every guard that checks for absence.
- `server_lifecycle action=claim_session | release_claim | claim_status`. The claim is model-issued
  from your own connection; a server cannot tell from the inside which chat it is serving.
- One table, one liveness rule: FS writes rows tagged `server='fs'` and **CS's reaper decides
  liveness for all three servers**, so FS gets no separate bookkeeping to drift out of step with.
- This makes the 0.8.82 stale-cache fix (OW-3) structurally unnecessary rather than merely correct:
  a restarted process is a new process with a new `OWNER_KEY` and no claim, so it reports UNBOUND
  instead of holding a previous session's id.

**The MCPB manifest declared four tools against eight served.** `file_list`, `file_lifecycle`,
`execute` and `tools` were missing. The Claude Desktop extensions panel renders that manifest, so
the server had been advertising half of itself — and the installed copy had been regenerated the
same day and still said four. A literal cannot go stale loudly.

**Deriving it at build time was built and rejected on evidence.** A `--emit-tool-manifest` mode
that boots the app and asks Spring for `List<ToolHandler>` does produce the true set, and the
attempt bound **Tomcat on 8081 — FS's own port** — opened the live `best_practices.db` in WAL, had
`ContextServerClient` resolve the running session, and had `ServerLifecycleService` probe the
companions on 8082 and 8084. It cannot be made inert either, because `ServerLifecycleService` *is*
one of the `ToolHandler` beans being enumerated. A packaging step must not be able to disturb the
running platform.

The guarantee moved into `McpbManifestToolCoverageSpec`, which compares the manifest against the
live Spring context's `List<ToolHandler>` by an independent path — the same pattern as CS's
`ActionSurfaceDriftSpec`, and the same property: the list cannot drift without the build going red.
When derivation has side effects, assert the equality instead.

**A regression this work caused, attributed properly.** `WriteCommitterSpec` CT-PCOMMIT-2 (20
concurrent writes) went deterministically red, attributed by `git stash` experiment rather than
assumption. `McpController` calls `readActiveSessionId()` once per tool call, and that had meant a
JDBC connection per call; the latency was accidentally serialising the twenty threads. An unclaimed
process now resolves in memory, the writes became genuinely concurrent, and the atomic-rename
window the spec's own helper comment already described started being hit — its direct-`File`
fallback was a single shot returning null, which NPE'd the assertion. The fallback now retries.

**The underlying property is unchanged and unmeasured.** FS's write path still has a window in
which the target file does not exist on disk, and nothing measures how wide it is. It was tolerable
while every tool call paid for a JDBC connect; it is worth measuring now that they do not. Do not
read the green spec as evidence the window closed — only that the test no longer trips over it.

Specs red first: `McpbManifestToolCoverageSpec` 2 tests / 1 failed, `FsSessionClaimSpec` 6 tests /
5 failed. Suite 331 tests, 0 failures.

---

## [0.9.18] — 2026-09-08

**Losing a companion start race is a normal outcome, not a failure.**
See `BUILD-BRIEF-2026-09-08-the-companions-that-race` in the mcp-servers project.

`ServerLifecycleService.autoStartHttpCompanions` checks `isPortListening(port)` and then spawns a
JVM that takes **~24 seconds** to bind. Four stdio instances boot within four seconds of a desktop
restart and each runs that pass, so two can both pass the check before either has bound. The loser
aborted with `APPLICATION FAILED TO START — Port 8081 was already in use`, printed twice into the
log every instance shares.

Measured on the 14:05 restart: one FS companion won 8081 (pid 50000); a second attempt died at
14:06:02. AW's companion on 8084 was started **twice**, pids 45440 and 52520 ten seconds apart, and
neither owns the port now — orphans accumulate. CS showed the identical failure on 8082.

**The cost was not the wasted JVM.** It was the banner: `APPLICATION FAILED TO START` is the first
thing anyone finds when investigating something unrelated, and on 2026-09-08 it sent an
investigation into an unrelated tool-listing problem down the wrong path for an hour.

### The fix, and where it had to go

The check cannot be made safe where it is — it sits 24 seconds and one process away from the bind
it is predicting. So the arbiter moves **into the child**, immediately before Spring starts, where
the window is milliseconds; the residual case is caught after `run()` and exits 0.

- `configuredHttpPort()` — the port this process will actually bind, or null. **Only the `http`
  profile takes a fixed port.** A stdio instance must never resolve one.
- `isServed(port)` — a **connect** test, deliberately not a trial bind: a trial bind would briefly
  occupy the port and make a competing instance's probe fail for the wrong reason, turning one race
  into two.
- `portInUseFrom(t)` — walks the cause chain for `PortInUseException`, matched by simple name and
  read reflectively so it survives the exception moving package between Boot versions. Carries a
  cycle guard, because a looping cause chain would hang startup — a worse defect than the one being
  fixed.

**Neither is a lock.** Who *owns* companions is F-4 of the brief and is a decision, not something to
invent here.

### The dangerous case is this fix, not the defect

If `configuredHttpPort()` ever returned a port for a **stdio** instance, every stdio FS instance
would exit the moment a companion happened to be listening — and FS stdio serves every file read,
write and shell command there is. `FRE-1` asserts the profile guard holds with `MCP_HTTP_PORT`
explicitly set, which is exactly the state a stdio instance is in while a companion runs.

A/B'd in both directions by removing the guard: `FRE-1` and the no-profile row of `FRE-3` fail, the
other nine stay green. Restored to a byte-identical hash. `FRE-5` is the other half — an unrelated
startup failure must still throw, so this never becomes a blanket catch.

Suite: 30 suites, 342 tests, 0 failures.

### Deliberately NOT done

FS's `stdio` profile sets `server.port: 0` but, unlike CS's, does **not** set
`spring.main.web-application-type: none` — so every stdio FS instance boots a full Tomcat on a
random port that nothing connects to, four per restart, and it is a plausible contributor to the
24-second startup. Left alone on purpose: `StdioMcpServer` holds an `@RestController`
(`McpController`), and disabling the servlet context is a change that cannot be verified without a
restart, with FS stdio — the thing that serves everything — as the blast radius. It is F-3 of the
brief, and it needs its own pass, not a ride-along on an unrelated fix.

---

## [0.9.19] — 2026-09-08

**ROOT CAUSE of the intermittent tool-list drops. In stdio mode the server must not write to
stderr at all.** Observation 10497. Aligned across FS, CS and AW in the same pass.
> **[WITHDRAWN in 0.9.20]** The root-cause claim on the two lines above is withdrawn. The blocking hazard is real and was measured; it was not shown to cause the drops. See the correction at the end of this file.

### The mechanism

stderr is a pipe with a fixed OS buffer, and whether it is drained is the **client's** choice, not
ours. If the client is slow to read it, pauses, or stops, the buffer fills and the next log write
**blocks the writing thread** — which is the thread reading stdin and answering MCP. The process
stays alive, healthy, holding its session claim, with no restart and no new pid, and answers
nothing. From the outside that is indistinguishable from the server being gone: the tool list
empties and later refills on its own.

FS emitted **6,676 bytes / 50 lines** to stderr on a bare stdio startup — root at INFO plus
`com.softwood.mcp` at DEBUG, through an unconditional `ConsoleAppender`.

### Measured, not argued

A probe performs the real MCP handshake over stdio with stderr redirected and **deliberately never
read**, which is exactly what a stalled client looks like from the server's side. One variable:

| | undrained stderr |
|---|---|
| FS 0.9.18 | **no answer in 40s** |
| FS 0.9.19 | **answered in 2.48s** |
| AW 1.30.9 | **no answer in 35s** |
| AW 1.30.10 | answered in 3.68s |
| CS 1.0.39 | answered in 2.41s *(never vulnerable)* |

CS was never exposed, and not because of its logback: its `application.yml` stdio profile sets
logging levels to `OFF`, a block its own config marks **CRITICAL**. FS and AW never received it.
The correct strategy existed in this codebase, in writing, applied to one server of three.

### The fix

`logback-spring.xml` now defines two complete `<root>` blocks, each inside a top-level
`<springProfile>`: stdio gets FILE only, everything else gets STDERR + FILE. The FILE appender is
what makes detaching stderr free — the logs do not disappear, they stop going down a pipe we do not
control.

The comment that justified the unconditional appender said *"stderr is a separate pipe from stdout,
it does NOT corrupt MCP JSON-RPC messages"*. True about corruption, and it answers a question
nobody asked. The hazard is blocking. That comment is replaced with the measurement.

### Two traps on the way, both worth keeping

**The first fix appeared not to work.** XML comments may not contain a double hyphen; I had used
them as dashes. Logback failed to parse the file, Spring Boot fell back to its **default console
appender**, and the server blocked on stderr exactly as before. *An invalid config fails in the
shape of the bug it fixes*, and that is very easy to read as the diagnosis being wrong.

**The second fix broke 279 of 342 tests.** `<springProfile>` nested *inside* `<root>` around a
single `appender-ref` is the tidier-looking form and does not work: logback resolves the ref outside
the appender registry and every Spring test failed with `Failed to find appender named [STDERR]`.
`springProfile` as a direct child of `<configuration>` is the documented, supported shape. The suite
caught this immediately, which is the machinery working.

Suite: 30 suites, 342 tests, 0 failures.

## [0.9.20]

**Two-day rolling logs, a heartbeat, and a correction to 0.9.19's claim.**

### Retention that survives being useful

0.9.19 gave stdio a FILE appender and took stderr away. That was the right move, and it
immediately created the problem it was always going to create: the reason stderr output had
been truncated by hand was file growth, and moving the volume into a file we keep does not
make the volume smaller.

The FILE appender now uses `SizeAndTimeBasedRollingPolicy`: 20MB per file, `maxHistory=2`
days, `totalSizeCap=100MB`. Two days is the window that matters. A tool-list drop is noticed
within minutes to hours, never next week; and the size cap is what stops one runaway loop
filling the disk before the daily roll arrives. All three servers now carry identical policy.

### HEARTBEAT

`McpHeartbeat` (new, `com.softwood.mcp.support`): a daemon thread on a 60s interval, started
by `StdioMcpServer` before the read loop and fed by `recordRequest()` on every accepted
request line. It emits

    HEARTBEAT server=<name> v=<version> pid=<pid> uptime=<n>s requests=<n> idle=<n>s

at INFO, promoted to WARN once idle passes 120s, and reports `idle=never-any-request` before
the first request arrives.

This is the instrument the last three days lacked. When the tool list next goes empty, the log
distinguishes two very different situations without anyone being present:

- **heartbeats continuing, `idle` climbing** - the server is alive and nothing is being sent
  to it. The fault is upstream of the server.
- **heartbeats stopped** - the server is wedged or gone, and the last line before the gap is
  the evidence.

Until now that question could only be answered by attaching to a live process at the moment of
failure, which requires someone to be watching.

### Correction to the 0.9.19 entry

The 0.9.19 entry calls the stderr fix "ROOT CAUSE of the intermittent tool-list drops". That
claim was not supported by the evidence and is withdrawn.

What *was* established: writing to an undrained stderr pipe in stdio mode is a real blocking
hazard, and it was measured - 0.9.18 gave no answer to `initialize` in 40s where 0.9.19
answered in 2.48s. A genuine latent defect, correctly found and correctly fixed.

What was **not** established is that it caused the observed drops. `jstack` taken against live
FS stdio PIDs *while the tool list was empty* showed `main` RUNNABLE inside `System.in.read()`
- healthy, idle, receiving nothing. A server blocked on a stderr write does not look like
that. The cause of the drops lies upstream of the server, in the client or the bridge, and
remains open. Observation 10507.

The heartbeat above exists so that the next occurrence is settled from a log file rather than
from a hypothesis.

Suite: 30 suites, 342 tests, 0 failures.

## [0.9.21]
WP-1 — companion startup is off the Spring startup path, and the claim on each port is atomic.

`autoStartHttpCompanions` used to spawn each companion and wait up to 10s per port for it to
listen, inline, inside `@PostConstruct`, so the stdio server did not reach its read loop until
every companion was up. Measured 2026-09-08 on one machine, one jar: a cold start (companions
absent) took **49.595s** to `Started McpGroovyFileSystemServerApplication`; a warm start 34
minutes later, where all three ports were already served and the method did nothing, took
**2.07s**, with `STDIO server ready` 0.04s behind it. The 24x is entirely this work, and it is
why the tool-list drops are intermittent: the drop follows the cold path, not the warm one.
The work now runs on a daemon thread (`fs-companion-starter`) started from `@PostConstruct`.

The guard on each port was `isPortListening(port)` and then spawn — check-then-act across
processes, which is not a guard. On the 17:22 restart six FS JVMs ran it at once: three raced
for :8081 (two lost and exited quietly), :8082 was attempted 19 times across the log, and six
AW companions were spawned for one port. Replaced with `startCompanionUnderClaim`, an OS file
lock (`FileChannel.tryLock()` on `claude-sync/locks/companion-<name>-<port>.lock`) with the
port re-checked inside the claim. tryLock either succeeds or returns null, atomically; the OS
drops the lock if the JVM dies, so there is no stale-lock case; and a loser now pays
microseconds instead of a 50-second startup.

Also off the startup path: the `@PostConstruct` retry loops in `FileReadService.init` and
`FileWriteService.init`, which slept 0/500/1000/2000/3000ms inline waiting for CS help_sections.
On a cold start they always spent the full budget and fell back to the baked-in defaults anyway,
because the CS companion they were waiting for had not been spawned yet — 13.5s of measured
cold-start time (17:23:11–24) to arrive at the string they now start with. Defaults are installed
synchronously; the CS refresh runs on a daemon thread; `reloadDescriptionsFromCs()` after the
companions come up is unchanged.

WP-0 — this server no longer writes into Claude Desktop's log directory, in either direction.

`LogCleaner` cleared nothing any more (it truncated `mcp-server-groovy-filesystem.log` and
`mcp.log` under `%APPDATA%/Roaming/Claude/logs` on every start), and `startServer` no longer
redirects companion stderr there: it writes `claude-sync/logs/mcp-companion-<name>-stderr.log`,
inside our own rotation.

**Correction to the WP-0 rationale in BUILD-BRIEF-2026-09-08-the-four-that-were-spawned.**
The brief says LogCleaner was destroying Claude Desktop's own client-side logs, and that this is
why three investigations had no client-side evidence. Measured: Claude Desktop app-1.46388.4
writes **no** MCP log to that directory at all — nothing in it has been touched by the client
since 2026-08-26. Every `mcp-server-*.log` sitting there today was written by *us*, by the
stderr redirect above, under Claude Desktop's own naming convention. The 154-byte file at
17:23:35 that read as erased evidence was our own header over a file that never held any.
Historical client logs do exist and do carry the right lines (`main1.log`:
`[LocalMcpServerManager] Connected to mcp-groovy-filesystem-server (8 tools)`,
`[localMcpBridge] announcing ... 8 tool(s)`, `... disconnected`) but the newest is 2026-08-04,
before the drops began. The section 3 hypothesis therefore cannot be settled from Claude
Desktop's logs and needs a different instrument. Both changes above stand on their own merits —
neither is ours to write and neither is ours to erase — but WP-0 does not unlock the proof it
was written to unlock.

Tests: 344 (342 + 2 new in `LogCleanerSpec`), 0 regressions. `WriteCommitterSpec` CT-PCOMMIT-2
fails roughly one run in four **on unmodified master** (verified by stashing this change and
re-running: 1 failure in 4 baseline runs, 1 in 4 with the change), so the "FS 342 / 0" baseline
in the brief is not a reliable gate — that spec is flaky and needs its own fix.

## [0.9.22]
No behaviour change. The EOF shutdown path gets a test, and a seam so it can have one.

FS has shut down correctly on stdin EOF since v0.7.17 and needed no fix. The reason this version
exists is that **nothing in any of the three servers tested that path**, and AW turned out not to
do it at all — found from the process table on 2026-09-09 when two AW instances survived a Claude
Desktop auto-update that replaced every FS and CS instance. A contract that three servers are
supposed to share, which one of them silently broke and no test noticed, needs a test in all three.

`System.exit(...)` inside `triggerCleanShutdown()` is now `exitAction.accept(...)`, where
`exitAction` is a static seam defaulting to `System.exit`. That is the only production-visible
change and it is behaviour-preserving.

`StdioMcpServerEofShutdownSpec` — 3 tests, identical in shape to the AW and CS copies. They drive
the real `run()` loop with `System.in` replaced by an empty stream, which is what Claude Desktop
closing the pipe looks like to `readLine()`, and use a real refreshed `GenericApplicationContext`
rather than a mock so that removing `SpringApplication.exit` would fail rather than pass. The
efficacy of this spec shape was proven by mutation in the AW repository, where deleting the
`triggerCleanShutdown()` call fails 2 of 3 tests.

Suite: 32 suites, 347 tests, 0 failures (344 + 3). `WriteCommitterSpec` CT-PCOMMIT-2 passed this
run; it remains flaky at roughly 1 in 4 on master and is still not a gate.

## [0.9.23]
Log rotation starts working, and `LogCleaner` earns its name back.

### Why the rolling policy was never bounding anything

FS 0.9.19 specified 20MB per file, `maxHistory=2`, `totalSizeCap=100MB` for the FILE appender, and
a note warned that logback's size trigger counts bytes written by the *current* appender instance
rather than the length of the file it appends to. Measured on 2026-09-09, that note understated it.

**Exactly one rolled archive existed on the entire machine.** It rolled at a process *restart*, not
on reaching 20MB and not at a date boundary, while `mcp-agentic-workflow.log` sat at 16.85MB having
never rolled and `mcp-context.log` had previously reached 96.6MB.

The mechanism fits both: the byte counter belongs to the appender instance and **every restart
resets it**. These processes restart constantly — the companions on every client restart, the stdio
instances on every replacement wave — so no instance ever lives long enough to count 20MB however
large the file on disk becomes. Several JVMs appending to one file compounds it, since logback does
not support that at all without `prudent` mode and each instance counts only its own bytes. So
`maxHistory` and `totalSizeCap` only act *once a roll occurs*, and rolls were not occurring.

### One file per pid

`<file>` and `fileNamePattern` now carry `${PID:-nopid}`, so each JVM owns the file it counts bytes
against and the size trigger has something to reach. `prudent` mode was the alternative and was
rejected: it takes a file lock on every append and logback documents it as materially slower, which
on a stdio server is latency on the path FS 0.9.21 just spent two days clearing.

### The consequence that per-pid brings, and its fix

`maxHistory` prunes only archives matching the pattern of the appender that wrote them, so a dead
pid's file is managed by nobody and stays forever. At four to five instances per server per restart
that accumulates quickly — per-pid on its own trades a file that grows without bound for a
directory that does.

`LogCleaner`, which had done nothing since 0.9.21 removed its Claude-Desktop clearing, now prunes
**our own** logs: names beginning `mcp-filesystem` and ending `.log`, under `claude-sync/logs` only,
older than 2 days — the same window `maxHistory` promises — never its own live file, never another
server's prefix, and still never anything under Claude Desktop's directory. That last point has its
own test, because it is the behaviour that was removed and must not come back.

6 tests, including that a sibling's recent file is kept whatever its pid, and that a stale file
belonging to CS or AW is left alone: a sweep that reached across servers would delete a sibling's
live file the moment that sibling had been idle for two days.

Verified live: every instance wrote `mcp-filesystem-<pid>.log`, each a few tens of KB, and every one
logged the sweep. The pre-per-pid files are correctly left in place for now — they were modified
today, so they are inside the retention window, and will be collected once they age out.

Suite: 32 suites, 350 tests, 0 failures.


## 0.9.25 — the flake that was losing writes

The suite failed exactly one spec per full run and a different one each time —
`WriteCommitterSpec CT-PCOMMIT-2` on one tree, `FileContractSpec CT-18` on a clean one — while
every one of them passed in isolation. Carried as "the suite is flaky", which is the reading that
makes a suite useless: a check that fails at random is a check nobody can read, and it had already
been written up as *"Suite: 32 suites, 350 tests, 0 failures"* on the strength of a run that
happened to be green.

It was never flakiness. It was a real, intermittent, **data-losing** defect in
`WriteUtils.atomicWrite`, and the suite had been reporting it honestly all along.

The CT-18 failure text was the whole diagnosis, sitting in the XML the entire time:

```
...\ct18.groovy.tmp -> ...\ct18.groovy    isError:true
```

A bare `source -> target` with no reason is `java.nio.file.FileSystemException.toString()`.
Reproduced deliberately rather than inferred: hold any open handle on the target and
`Files.move(tmp, target, REPLACE_EXISTING, ATOMIC_MOVE)` throws `AccessDeniedException` with
message `"<tmp> -> <target>"` and `getReason()` null — the exact shape observed — and the same move
succeeds the instant the handle closes.

On Windows that handle is routinely somebody else's and gone milliseconds later: Defender scanning
the freshly created `.tmp`, the search indexer, an editor, a sibling thread. `atomicWrite` caught
only `AtomicMoveNotSupportedException`, so the transient case propagated as permanent, the
enclosing `catch` deleted the `.tmp`, and **the write was lost** — surfaced to the caller as
"atomic write failed". Under a 350-test suite hammering `%TEMP%` the odds of hitting one such
window per run are high; inside a single spec they are nearly nil. That asymmetry is exactly what
made a real defect look like test noise, and why it survived: every investigation re-ran the one
spec, alone, and it passed.

`moveIntoPlace` now retries the rename 10 times with linear backoff (25ms … 225ms, 1125ms total).
`NoSuchFileException` is never retried — a missing source cannot appear — and the last exception is
rethrown unchanged so the caller still sees the real reason.

**Bounded on purpose, and the spec says so.** `AtomicWriteRetrySpec` CT-AWR-3 holds a lock that is
never released and asserts the write still throws, within 15s, with the original content intact and
no `.tmp` left behind. A retry loop that turned a permanent failure into a hang, or into silence,
would pass CT-AWR-1 and be worse than the defect it replaced. CT-AWR-4 pins the uncontended path:
exact bytes, no backoff paid by a write that never needed one.

This also retires an assumption in `WriteCommitterSpec`'s own comment — *"WriteCommitter reduces
(but cannot eliminate on Windows) the concurrent-write race window"*. The window it could not
eliminate was this one, and it was in the layer below.

Suite: 33 suites, 354 tests, 0 failures — measured over **6 consecutive full runs**, not one.
Before the fix it was one failure per run, reliably, and a different spec each time.


## 0.9.26 — ONTOLOGY-GATE: one question, asked at dispatch

Paired with **CS 1.0.56**, which carries the measurement and the two-defect analysis in full.
Neither half works alone: repair the path lookup on its own and every read blocks, repair the
locate recorder on its own and nothing changes.

**`checkOntologyGate` no longer decides anything itself.** It asks CS one question about one path —
`ontologyGateCheck(normalizedPath, claimedSessionId)` — and takes the answer. Gone with the old
implementation:

- the bare-**stem** fuzzy lookup and the path-scope guard that followed it, which between them
  switched the gate off for every file with a sibling `Spec` (which is most of the tree);
- `sessionLocatedStems` and `recordLocateCalled`, an in-memory Set and **a writer with no callers**;
- the `.groovy`/`.java` extension filter. Whether a file is gated is now decided by whether the
  **ontology** holds it, which is the actual question — `.md`, `.adoc` and anything else an indexer
  covers are gated on the same terms, and anything unindexed passes.

**The session passed to CS is this process's CLAIMED session** (`readActiveSessionId()`), not a
singleton and not CS's own idea of it. A claim arrives on this process's own pipe, so it is the one
thing that actually identifies the chat.

### The gate moved to dispatch, because three actions out of eight was gating the exception

It used to be applied inside `doRead`, `doRange` and `doGetMethod`. `grep`, `head`, `tail`,
`structure` and `summary` walked straight past — and those are the *cheap* calls, which is to say
the ones actually used. The check now runs once in `FileReadService` **before the action switch**,
the same correction CS 1.0.52 made when it moved its knowledge dirty-flag ahead of the handler
fast path.

The exempt set is **named explicitly** rather than left to fall through, so an action added later is
gated by default and has to be argued out of the set instead of quietly missing it. Exempt because
they return no file content (`exists`, `stat`, `info`, `checksum`, `normalize`, `project_root`,
`allowed_dirs`, `list`, `help`) or carry no single path (`multi`, `multi_grep`, `chunk_read`,
`finalise_read`). `multi` applies its own per-path guard; **`multi_grep` does not, and that is a
known remaining gap rather than a decision.**

### The specs that proved a world that does not exist

`OntologyGateEnforcementSpec` OGE-1..11 passed the whole time the gate was inert. It stubbed
`getOntologyRange` to return the file's own path — in reality the stem resolves to the Spec — and
stubbed `locateCalledThisSession` to be capable of returning `true` — in reality its writer had no
callers. The stubs hand-built the exact conditions production never produces. They now stub the
single gate answer: a stub can still lie, but only about the answer, not about the shape of the
world.

`OntologyGateCoverageSpec` OGC-1..4 holds both defects shut and pins the gate ahead of the switch,
with every assertion run over **code lines only** — this release's own comments discuss
`getOntologyRange` and `recordLocateCalled` at length, and a raw-source absence check would be
satisfied by that prose, which is exactly how CS 1.0.55 red-built earlier the same day.

Suite: FS **358 tests, 34 suites, 0 failures** — counted from the JUnit XML.

---

## 0.9.27 — 2026-09-11 — the warning that was not raised

W11.1 of `BUILD-BRIEF-2026-09-11-the-sweep-that-would-have-doubled-the-count.md`.

CS shouts when a process holds no session claim: an observation write comes back carrying
`unbound: true`, `unbound_warning` and `owner_key` (`ContextWriteActionRouter.markIfUnbound`).
**FS said nothing**, and quietly filed every subsequent call into the `session_id='unknown'`
holding pen. The asymmetry is the defect — a lost FS claim was invisible from inside the chat.

### What it cost, measured

A Claude Desktop auto-update respawned all three JVMs mid-session on 2026-09-11. CS was re-claimed
within the minute because it complained. FS was not. Session `2026-09-11-08-52` then filed
**13 `file_read`/`file_search` calls to the pen** — every read it made after the restart — so
`read_count` and `ontology_pct` both recorded **0** for a session that had located before every
indexed read it made.

Worth correcting the record: the five FS rows that *were* attributed to that session are all
pre-restart and contain **no read action at all** (`claim_session`, `file_write:write`,
`file_write:multi_replace`, `execute:powershell` ×2). So "every FS row went to unknown" is not what
happened, and a startup-time claim check would have passed. The warning has to fire **mid-session,
on a claim that was previously good**.

### What 0.9.27 does

`McpController.handleToolsCall` already resolved the session on every call and coalesced `null`
straight to `'unknown'`, throwing away the only signal that the row was about to be unattributed.
That `null` is now kept, and when it is seen the response carries the warning.

`unboundWarningMap(ownerKey)` returns CS's three keys with FS wording and the FS claim call.
`withUnboundWarning(response, ownerKey)` returns a **copy** of the response with that map appended
as a **second `content` element**.

Three deliberate properties, each the reason it is not done the way CS does it:

1. The handler's payload — a JSON string in `content[0].text` — is not parsed, not re-serialised
   and not touched. Injecting a key into it at the dispatch boundary would mean round-tripping
   every handler's output through a parser to add a warning.
2. It is appended **outside the handler**, so no response trim can reach it. CS computed its
   unbound warning correctly in 1.0.25 and never delivered it, because `KEEP_KEYS` dropped it —
   the sixth time that list ate the evidence a fix existed to produce. This is deliberately not
   the seventh.
3. It is appended **after** `estimateResponseSize` and `recordToolCall`, and `withUnboundWarning`
   does not mutate its input, so the warning never inflates
   `tool_call_telemetry.response_char_count` and never trips the global response backstop. The
   loudness costs nothing in the metric it would otherwise pollute.

The warning is attached to whatever is actually returned, **backstop error included**: being
unbound is orthogonal to the call having failed, and a session whose response was just refused is
precisely the one that needs telling why its telemetry will not count either.

The **response** warning fires on every call while unbound, deliberately, and extinguishes itself
on the next `claim_session`. The **log** line does not: one WARN per unbound streak, reset when a
claim is seen, because a flow-node process can make thousands of calls it was never meant to claim
for.

### Specs — and the A/B that matters

`FsUnboundLoudnessSpec` CT-UBW-1..6. CT-UBW-4 derives the expected key set from
`unboundWarningMap`'s own `keySet()` rather than transcribing it, so a key added later fails the
spec instead of vanishing — CS's CT-UBW-3 trick, and the reason that list stopped rotting.

CT-UBW-6 asserts end to end through `handleRequest`, one layer out from the helper. **A/B'd in both
directions before shipping:** with the dispatch wiring removed and the helper left in place,
CT-UBW-1..5 stay green and **only CT-UBW-6 goes red**. That is the point of it — a guard that runs
only in the test is this platform's signature defect, and this release is the one that proves the
guard is reached in production, not merely that it exists.

### Contract

`fs-telemetry-not-stranded-in-unknown` (code, warn) registered red at **356**. It fires only when
an FS row is *still* `unknown` after a later session has started — not when one is created
unknown, because flow nodes legitimately write from unclaimed processes and a contract counting
those would be permanently red for correct behaviour.

Suite: FS **364 tests, 35 suites, 0 failures** — counted from the JUnit XML (was 358/34 at 0.9.26;
the delta is exactly `FsUnboundLoudnessSpec`).

---

## 0.9.28 — 2026-09-11 — the row carries the key

W11.2, paired with CS 1.0.59. FS's half is small; the reasoning is in CS's entry and in
`SqliteSchemaManager`'s migration comment.

`tool_call_telemetry` gains `owner_key` and `caller_session`, and FS stamps `owner_key` with its own
`ProcessIdentity.OWNER_KEY` on every row it writes. It does **not** set `caller_session`: that is
declared over HTTP by non-chat callers, and this is the stdio write path.

**Why FS migrates a table it does not own.** FS writes into CS's database. Both JVMs are respawned
together by a Desktop restart with no ordering guarantee, and FS's telemetry INSERT is wrapped in a
`log.debug` catch — so an FS that started before CS had migrated would have lost **every** telemetry
row, silently, which is the same shape of silence 0.9.27 exists to end. `owner_key` and
`caller_session` are therefore added to the existing idempotent column-migration list in
`FilesystemTelemetryService.init()` alongside `action`, `path_hash` and `outcome`. Both migrations
are idempotent; whichever process arrives first wins.

**What the column is for.** `owner_key` says which JVM wrote the row. That is what distinguishes a
call from a process that never claimed and never will — an AW flow node through the shared HTTP
companion — from a chat's call whose claim was lost to a respawn. From `session_id` alone the two
are identical, which is why the time-ordered sweep that repairs `session_observations` cannot
simply be pointed at this table: it would have moved 790 companion rows onto session
`2026-09-11-08-52` and taken its `tool_call_count` from 709 to about 1,499.

No sweep ships in this release. This is the measurement leg: the column has to exist and be
populated before the repair can be designed on evidence rather than on assumption.

Suite: FS **364 tests, 35 suites, 0 failures** — unchanged from 0.9.27.

---

## 0.9.29 — 2026-09-11 — a database is owned by its server alone

Reverts the boundary breach in 0.9.28 and removes the direct write that made it possible.
Paired with CS 1.0.60, which adds the route that replaces it.

### What 0.9.28 did wrong

`FilesystemTelemetryService.init()` ran `ALTER TABLE tool_call_telemetry ADD COLUMN …` against
`best_practices.db` — CS's database, CS's table. The justification was a genuine hazard: a Desktop
restart respawns both JVMs with no ordering guarantee, and FS's telemetry INSERT is wrapped in a
`log.debug` catch, so an FS that started before CS had migrated would have lost every row in
silence.

The hazard was real. The conclusion was backwards. It is an argument for FS **not writing the
table**, and it disappears entirely the moment FS stops — which is what this release does. Writing
rows was at least sanctioned by `CLAUDE.md §11`; owning schema never was.

### What 0.9.29 does

`tool_call_telemetry` is no longer written by FS. `FilesystemTelemetryService.recordToolCall` keeps
every piece of in-memory bookkeeping it already owned — session resolution, repeat detection via
`sessionCallCache`, the token accumulator — builds the row, and hands it to
`ContextServerClient.recordToolCall(sessionId, row)`, which issues a normal MCP `tools/call` to
`context_lifecycle action=record_tool_call`. Same shape as `ontologyGateCheck` (0.9.26), same
circuit breaker, same fail-open posture.

`owner_key` travels **as data**, carrying this process's `ProcessIdentity.OWNER_KEY`. CS cannot
resolve it and must not try: the call arrives over HTTP and is served by the shared companion, which
is neither this JVM nor this chat. That is the same distinction that made `owner_key` useless for
FB-2, and the same reason `ontologyGateCheck` passes `sessionId` explicitly.

`response_token_est` is no longer computed here. CS derives it from `char_count` — two writers
computing the same estimate is how they drift.

### The trade, stated rather than discovered later

The JDBC path worked when CS was not running; FS would even `CREATE TABLE` for standalone mode. This
one does not. `isCsReachable()` short-circuits through the existing breaker and **the row is
dropped, never queued**. Telemetry is evidence about a call, never part of it: it must not become a
backlog, and it must never affect the call it describes.

### Wiring note

`ContextServerClient` already injects `FilesystemTelemetryService`, so the new field on
`FilesystemTelemetryService` carries `@Lazy` alongside `@Autowired(required = false)`. That is
load-bearing, not decoration — Spring refuses circular references at startup without it.

### What is left

`session_claims` and `pending_reindex` are still direct JDBC. Both should move; neither is trivial.
The claim row is load-bearing for CLAIM-GATE, and `pending_reindex` is explicitly the fallback for
when CS HTTP is unreachable, so routing it through CS HTTP is circular. `CLAUDE.md §11` now records
those as the open questions rather than as permissions.

Suite: FS **364 tests, 35 suites, 0 failures**.

## 0.9.30 — 2026-09-11 — one gate, asked once, by everyone

W2 and W3 of `BUILD-BRIEF-2026-09-11-the-exception-that-named-itself.md`, taken together because
they are the same file and the same defect seen twice.

### W2 — the gate ran twice, and one copy of it ran only in the test

0.9.26 moved the gate to dispatch but left the old per-action calls in place. Five call sites for
one decision:

| where | reached in production? |
|---|---|
| `FileReadService` dispatch | yes |
| `FileReadService` `case 'get_method'` | yes — second call |
| `FileContentReader.doRead` | yes — second call |
| `FileContentReader.doRange` | yes — second call |
| `FileContentReader.doGetMethod` | **no** |

`FileReadService` calls `structureReader.doGetMethod` directly, so the `FileContentReader` wrapper
is unreachable. Its own javadoc said specs call it "while exercising the same gate" — a guard that
runs only in the test, which is this platform's signature defect wearing its other face.

Deleted: the three duplicate calls and the wrapper. Dispatch decides; the exempt list beside it is
the statement of what it covers.

**And the wrapper was hiding more than a gate.** It also carried the FS 0.9.9 missing-knownHash
advisory — `peekStructureCache` before the call, `maybeWarnMissingKnownHash` after — and that
advisory exists nowhere else for `get_method`. So `get_method` has never emitted it to a real
caller, while MKH-9 proved it worked by calling the wrapper. The advisory moved to the dispatch
case with the gate, which is the first time it has ever run for a user.

**Found by the A/B, not by reading:** the duplicate gate was inflating its own telemetry. On
0.9.29, one `allowNoLocate=true` read produced **two** `incrementOntologyGateBlockedToken` calls.
The override counter has been ~2x for `read`, `range` and `get_method` and 1x for `grep`, `head`,
`tail` and `structure` since 0.9.26 — a metric that cannot be compared across the actions it
counts. Collapsing the call sites fixes the count going forward. The historic rows are **not**
being hand-repaired: the FB-2 lesson is that a metric repaired by hand is the measurement stopping.

### W3 — `multi_grep` was ungated, and `multi`'s own guard was the defect CS 1.0.62 removed

`multi_grep` was the last `file_read` action returning file content with no gate at all. The brief
said to mirror `case 'multi'`'s Fix D guard. Reading it first was worth the minute: Fix D asks a
different question (`isOntologyIndexed(stem)`), answers with a different error code
(`BLOCKED_UNRANGED_INDEXED_READ`), and hands back a bare file **stem** as the `locate_query` —
precisely the hint CS 1.0.62 shipped to remove, because 6 files are named `CLAUDE.md` and 2,012
symbol names are shared across `source_file`s, so following it resolves to a different file and
leaves the caller still blocked. Mirroring it would have planted a second copy of a dead end.

Both actions now route through one decision. `ReadResponseHelper.ontologyGateEntry` returns the
blocked entry map or null; `checkOntologyGate` is a thin wrapper over it for the single-path
actions, and `FileReadService.gateMultiPaths` collects one entry per path for the multi-path ones.
`multi`'s hash-only exemptions (a supplied `knownHashes` entry, or `compact=true`) are kept and are
passed for `multi` only — `multi_grep` has no hash-only mode, so there is nothing there to exempt.

**A third thing, small and silent.** `options._blocked` has been written by the multi guard since
v0.8.54 and read by nobody. A mixed request quietly returned fewer files than it was asked for and
said nothing about the difference. Both `doMulti` and `doMultiGrep` now report `blocked` in the
response.

### Specs, and the A/B that proves they can fail

`OntologyGateCoverageSpec` becomes a `@SpringBootTest` and gains two behavioural cases beside its
four source-text ones:

- **OGC-5** — a counting mock on `ContextServerClient.ontologyGateCheck`: one gated `file_read`
  dispatch must produce **exactly one** invocation, for `read`, `range` and `get_method`.
- **OGC-6** — `multi_grep` and `multi`, given the same unlocated indexed path in a mixed request,
  must return the same `error` and the same `locate_query`, and that query must be the node_id.

`OntologyGateEnforcementSpec` OGE-1..11 and `MissingKnownHashDetectionSpec` MKH-9 were repointed
from the reader methods to `fileReadService.handleToolCall`. *Assert at the layer that decides* —
OGE-3 had been proving a gate on a path no caller can reach.

A/B with `src/main` stashed and only the specs in place, on 0.9.29:

| spec | red at 0.9.29 | reason |
|---|---|---|
| OGC-5 `[read]` `[range]` `[get_method]` | `TooManyInvocations` | the duplicate gate |
| OGC-6 | `grepBlocked == null` | `multi_grep` had no gate |
| MKH-9 | `_missing_knownhash` absent | the advisory never reached production |
| OGE-6 | `2 invocations` | the override telemetry double-count |

All green on 0.9.30. Suite **368 / 35 suites / 0 failures** (was 364).

Practice 459 says to use `(1.._)*` rather than `1*` for interaction counts in `@CompileDynamic`
specs. It was not followed here, deliberately: OGC-5 exists to detect a second call, and `(1.._)`
cannot fail on the defect it was written to catch. The A/B discriminates instead — if the replay
artefact that practice describes were present, 0.9.30 would be red too.


## 0.9.31 — 2026-09-11 — a config key named jvmArgs that did not set JVM args

W17. Found while arming `aw.shaper.strictGlobals` on the AW companion for W4 step two, by reading
the live process command line instead of trusting the config that produced it.

`ServerLifecycleService.startServer` built the companion command as `java … -jar <jar>` and **then**
appended the server's `jvmArgs`. Everything after `-jar <jar>` is a PROGRAM argument. So every
`-D` in the `jvmArgs` array of `mcp-http-servers.json` has been handed to `main(String[])` and
dropped, for as long as that method has existed:

| server | jvmArg | effect on the companion |
|---|---|---|
| filesystem | `-Dmcp.filesystem.allowed-directories=…` | none |
| filesystem | `-Dmcp.usage.db-path=…` | none |
| agentic-workflow | `-Dmcp.shared.db-path=…` | none |

Spring Boot does bind program arguments, but only in `--key=value` form, so the `-D` spelling used
throughout that file binds nothing by that route either. The companions have been running on
defaults while the config read as applied — and the stdio processes, whose args come from the
Desktop extension manifest and are correctly placed, have not, which is why nothing ever looked
odd in one place at a time.

**Fix:** `jvmArgs` are added before `-jar`, and the jar path is now the last element on the line.

### Specs

`CompanionJvmArgPlacementSpec` CJA-1 and CJA-2, asserted over comment-stripped source because the
command is assembled inside `startServer` and there is no seam that returns the argument list.
Adding one is the better answer and is not done here; this is the cheaper one that ships today, and
it is the technique `OntologyGateCoverageSpec` already uses for the dispatch gate. Whole-line
comments are stripped first — this release's own comment block discusses `-jar` and `jvmArgs` at
length, and a raw-source check would be satisfied by that prose.

CJA-2 is the regression guard: nothing may be added to `cmd` between the jar path and the
`ProcessBuilder`, because an append in exactly that gap is what the defect was.

**A/B, run today:** with `src/main` stashed, both cases go red — CJA-1 at `argsAt 23052 < jarAt
22921` false, CJA-2 on the append it finds in the gap. Green after.

### The shape, again

A setting that does nothing, in a file that reads as configuration, with no way to tell from either
end. The config says the flag is set; the process says the flag is present; only the argument
**order** says otherwise, and nothing was looking at the order.

---

## 0.9.32 — 2026-09-11 — a database is owned by its server alone (R2, the FS half)

`pending_reindex` had **three creators and two shapes**. FS's `CREATE TABLE` omitted the `source`
column; CS's queue handler carried a `CREATE` plus an `ALTER` plus a `CREATE UNIQUE INDEX`, each
wrapped in its own swallow, for no reason other than to survive losing the startup race to whichever
process got there first. `SqliteSchemaManager` in CS now owns the table outright and the
three-legged "idempotent migration" is gone with the race that required it.

**FS keeps its INSERT and that is deliberate.** It is the CS-HTTP-unreachable fallback; routing it
through CS would make it a no-op in the only situation it ever runs.

**FS stopped creating `tool_call_telemetry`.** It had not written a row into that table since 0.9.29,
when the telemetry write moved to `context_lifecycle action=record_tool_call`. Its own comment had
set the removal condition three releases earlier and nothing was watching for the condition being
met — which is the same shape as everything else in this arc.

`busy_timeout` added to FS's connections as **hardening, not as a fix**: 119 FS log files carry zero
`SQLITE_BUSY` between them, so there is no incident behind this. Recorded as hardening so that a
later reader does not infer a defect that never happened.

Specs: `FSO-1`, `FSO-2`, `FSO-4` seen red on 0.9.31; `FSO-3` green both sides by design.

---

## 0.9.33 — 2026-09-11 — a tool description that mandated a metric nobody could produce (W14)

The KNOWNHASH OBLIGATION block in the `file_read` description ran to 2,512 characters and demanded a
discipline whose metric, `knownhash_pct`, is NULL in 79% of sessions — a rule stated at length,
against a measurement that mostly does not exist. Cut to **1,593 characters**: a sentence saying what
`knownHash` does and how to obtain one.

**Updated in BOTH places the description lives**, which is the part worth remembering: `DEFAULT_DESC`
in the code, and the `help_sections` row CS serves it from. Changing one and not the other leaves the
running server serving the old text while the source reads as fixed.

**Deliberately kept:** the `action=range` caveat — it is real, a `knownHash` there returns
`unchanged:true` instead of content — and `writeMissingKnownHashObservationAsync`, which is the
narrow, reachable version of the same claim.

Verified live: FS logged `FileReadService tool description reloaded from CS` at 22:19:50 and the
served row is the new text.

Specs: `KH-1` and `KH-2` seen red on 0.9.32; `KH-3` and `KH-4` green both sides by design.

---

## 0.9.34 — 2026-09-12 — the unescape pass that reported nothing (W22)

`file_write action=write` applies an unescape pass to `content`: the two-character sequences
backslash-n, backslash-t and backslash-r become real control characters, because Claude's serialiser
sends them that way. **The unescaping was never the defect.** Probed byte by byte, doubling works
exactly as documented and practice 2363 already recorded the behaviour.

**The defect was the silence.** `FileContentWriter`'s own comment already ended *"a hash of what was
written confirms nothing about what was asked for"* (obs 10102). 0.9.14 fixed the escape hatch —
`options.raw=true` — and left the reporting untouched, so the unfinished half of that fix sat there
for twenty releases.

### What 0.9.34 does

The write response now carries an `unescaped` field with per-sequence counts, a total, and a note
naming `options.raw=true`. It is present **only when something was actually changed**, so a write
that needed no substitution says nothing rather than saying zero.

Two details are load-bearing:

- **It rides on the `compact` response**, which is the default for write. Reporting only in `verbose`
  would have left the common path exactly as silent as before — the same defect wearing a flag.
- **It reports substitutions performed, not resulting control characters.** These are not the same
  number: `WriteUtils.shouldNormaliseLf` rewrites CR to LF for text targets *after* unescaping, so a
  content string carrying two backslash-n, one backslash-t and one backslash-r ends up on disk with
  four LF and no CR. "Here is what I did to your content" is the right semantic for this field, but
  it will not match a count of control characters in the result, and anyone reconciling the two
  should know which question the field answers.

**Verified live on the wire, 2026-09-12 18:51**, and the count was checked against the bytes rather
than trusted: a write carrying two backslash-n, one backslash-t, one backslash-r and one deliberately
doubled backslash returned `total: 4, n: 2, t: 1, r: 1`. `n: 2` looked one low for what was sent; it
is correct, because the doubled backslash arrived doubled, was protected, and survives on disk as a
literal two-character sequence.

**Known, unfixed, documented rather than quietly left:** the stale `0.9.33` jar remains in `server/`
although practice 187 says `installMcpbLocal` removes it. Harmless — the manifest names 0.9.34
explicitly — but documented behaviour and actual behaviour disagree, and that gap is worth a line.

Specs: `WE-1` through `WE-5`, seen red (no field written at all). `WE-7` is the property that the
field rides on the compact response.

---

## Why 0.9.32 through 0.9.34 were written up on 2026-09-13, a day to two days late

They were not. The entries above are backfill, and the reason is the finding: **there was no
freshness contract watching this repository.** CS had `docs-markdown-fresh`, AW had
`docs-markdown-fresh-aw`, and FS had nothing — so `CLAUDE.md` sat at a `0.9.27` baseline through
seven releases and every light on the platform stayed green. Contract `docs-markdown-fresh-fs` was
registered on 2026-09-13 to close that, reading the `**Baseline stack:** FS x.y.z` line in this
repository's markdown against the live `server_versions` row.

A missing light is not a green one. It is the same class of defect as a check whose failing branch is
unreachable, which this platform has now found five times.

## [0.9.35]
WP-G known-hash reads (paired with CS 1.0.75). `file_read action=range` now asks CS for the intervals already
served for the file's current hash: fully covered -> `{unchanged, cached, already_served}` with no content;
partly covered -> only the unserved window is read, with `already_served` and `requested` in the payload.
`grep` (pattern+context+max) and `get_method` (class#method) record a served key and return `unchanged`
on a repeat against the same hash. The dead get_method (0,0) sentinel is removed. `force=true` bypasses all
of it. Cached responses now record telemetry outcome `unchanged` (previously `success`). New `RangeCoverage`
helper; specs CT-RD-1..8.
## [0.9.36]

**WP-G G5: the local-model digest can be found where Claude will look for it.** The `file_read` tool description, which is always in Claude's context, now describes the AW `file-digest` flow: how to start it, what it returns (`outline_exact`, a lossy `digest_lossy` with line citations, and `verify_with` range calls), and how to page through a long file with `startLine`. The more-than-N-lines refusal now lists it as option 5, with the file's own path filled in. There is no behaviour change to any read action. Paired with AW 1.30.26.

## [0.9.37]
C1 PLAN-GATE (with CS 1.0.82). New `PlanGateGuard`: before any writing `file_write` action, and before `execute` scripts that run gradlew or git, FS asks CS (`context_read scope=knowledge action=plan_gate_check`, via `ContextServerClient.planGateCheck`) with its claimed session. A refusal becomes a tool error that lists the practices and says a retry passes. CS decides and keeps the record, so a (session, component) pair is refused at most once. Every uncertain path passes (no CS, no claimed session, timeout, error) and is counted in `unavailable`. Switch: `mcp.filesystem.plan-gate.enforced` (default true). Spec: `PlanGateGuardSpec` PGG-1..8.

## [0.9.38]
PLAN-GATE tuning (with CS 1.0.83).
- **Commands, not text.** `PlanGateGuard.findGatedCommands` parses the script into statements: it splits on newline ; | & { } ( ) outside quotes, drops here-string and heredoc bodies and `#` comments, and strips `$x =`, `&` and `.` prefixes. `cmd /c`, `powershell -Command` and `bash -c` bodies are rescanned. Only `git` or `gradlew` in command position is gated. 0.9.37 scanned the whole script, so a PowerShell edit whose string content mentioned git was refused.
- **Housekeeping is not gated:** read-only git subcommands (status, log, diff, show, rev-parse and similar) and gradle runs with no real task (`--stop`, tasks, help).
- **The real directory.** `cd`, `Set-Location`, `pushd`, `git -C`, `gradlew -p` and a pathed `gradlew` decide the repo, instead of the default workingDir (which in 0.9.37 attributed the edit to the FS repo).
- **One retry clears the script.** Every distinct (kind, dir) in a script is asked about in one pass, and the refusals are joined.
- **CS gets `kind`, `command` and the new `options.intent`** (execute schema) to select on.

Specs: `PlanGateGuardSpec` PGG-9..12 (all four fail on 0.9.37).

Running version (CS chain 63e4d174). `ProcessIdentity.VERSION`/`REGISTRY_NAME` and `stampRunningVersion(conn)`: the claim records this process's manifest version on its `session_claims` row and moves `server_versions.version` unless a later-started process already has. It never throws, so it cannot cost the claim on an unmigrated schema. `installMcpbLocal` writes `installed_version`/`installed_at` instead of `version`. Spec: `ProcessIdentityVersionStampSpec` PIV-1..3.
## [0.9.39]
PLAN-GATE follow-ups found live on 0.9.38 (with CS 1.0.84).
- **Shell-variable directories.** A `cd` / `git -C` / `-p` argument holding a shell variable (`$r`, `%REPO%`, a backtick) keeps the current directory. Before this, the variable itself became the component (`$r:git`).
- **Listing forms are not gated:** `tag` (bare or `-l`), `branch` (bare or listing flags, and not -d/-m/-c), `remote` (bare, show, get-url), `stash list|show`, `config --get|--list`, `worktree list`. Their writing forms are still gated.

Specs: `PlanGateGuardSpec` PGG-13 and PGG-14 (both fail on 0.9.38).

## [0.9.40]
Every read action asks the served ledger (decision 206, with CS 1.0.85). Repeat reads are de-duplicated without the caller passing anything.
- **head and tail are ranges.** They use the same coverage check, the same partial answers and the same recording as `range`. The fallback to the old readers is kept for `lines > 500`, for an explicit `knownHash`, and for when CS is unavailable.
- **Whole-file `read`** answers `unchanged` when the chat holds lines 1..N at this hash, and records 1..N after an untruncated read. The auto-lookup path now honours `force=true`.
- **`structure`** has a served key (`structure:<class>|compact=`). **`multi`** answers held files as `unchanged` and reads only the rest. **`multi_grep`** skips paths the same grep already ran on and lists them in `unchanged_paths`.
- **Range truncation cuts at a line boundary** and reports the lines actually sent: `endLine` and `lines` are correct, and the note names the next `startLine`. Before this, `endLine` named the last line asked for, so the ledger recorded lines nobody saw and the next range said they were already served. The narrowed (partial) range records its real end too.
- **`force=true` is the documented way back** after compaction, or when a subagent made the read (a subagent shares the chat's connection). Every `unchanged` hint says so.
- **Telemetry outcomes:** `forced` (a re-send of held content, marked `forced_repeat:true`) and `partial` (`already_served` / `unchanged_paths`).
- **`_knownhash_hint` is no longer sent while the ledger is live.** It was about 350 characters on every partial read. The tool description now leads with automatic de-duplication. The caveat against `knownHash` on `range` stays, because it is still true.
- **The `tools` tool is PLAN-GATEd (chain f33d662f).** git and gradle calls go through `PlanGateGuard.checkExecute`, like `execute`. A new `intent` option selects the practices shown.

Specs: `ServedReadDedupSpec` SRD-1..9 and `TelemetryOutcomeSpec` CT-K2-1..2 (all fail on 0.9.39); `ToolsServicePlanGateSpec` TPG-1..5. `RangeAutoKhSpec`, `FileReadContractSpec` CT-KH-3, `KnownHashObligationSpec` KH-2 and `FileHashAutoLookupSpec` CT-KH-AUTO-7 were updated for the removed hint.

## [0.9.41]
Follow-ups found in the live proof of 0.9.40 (with CS 1.0.85). 0.9.40 was verified live in session 2026-09-17-13-56: every outcome (unchanged, partial, forced, truncated) was recorded as designed, and 9 of 10 repeats were served from the ledger.
- The `_missing_knownhash` advisory is off by default (`mcp.filesystem.missing-kh-warn.enabled=false`). It still nagged on whole-file reads and filed a false correction observation.
- An ontology-gate refusal is recorded with outcome `refused`, not `success`.
- The grep and get_method hints now use the same force wording as the others.

Specs: `ServedReadDedupSpec` SRD-10, `TelemetryOutcomeSpec` CT-K2-3. `MissingKnownHashDetectionSpec` now switches the advisory on in its own setup.

## [0.9.42]
WP-1a of `BUILD-BRIEF-2026-09-17-close-the-loop-at-the-gate`, paired with CS 1.0.88.
- **The ontology-gate and missing-knownHash notices are no longer written as corrections.** They are written as `signal_type='gate'`, `source='system'` and `fault='caller'`. A correct refusal is the gate working. Filed as a correction, it fed the learning loop FS's own refusals as if DT had authored them (135 of 380 corrections in the 7 days to 2026-09-17). CS 1.0.88 applies the same normalisation on its side, so an older FS jar is covered too.

Verification is live, not by spec. The writer builds an HTTP body inline, and CS `MachineNoticeSpec` pins the stored row.

## [0.9.43]
WP-5d N11 of `BUILD-BRIEF-2026-09-17-close-the-loop-at-the-gate`, paired with CS 1.0.89.
- **A search hit is locate evidence.** ONTOLOGY-GATE asks whether you know where in a file to read. A `file_search` content hit answers that — it returns the file AND the line, which is what `locate` returns — and the gate refused anyway. Live on 2026-09-17 one session searched, got file and line, and was still refused the read of that exact file twice, both refusals filed against the caller. New `LocateEvidenceRegistry` (in-memory, per session, 45-minute TTL, bounded at 2000) records the paths a content search pinpointed; `ReadResponseHelper.ontologyGateEntry` treats them as located.
- **grep is exempt from the gate.** It is the navigation primitive the gate should be sending people to, and gating it made finding a symbol cost a locate first. The other content actions (read, range, get_method, head, tail, structure) are unchanged.
- **Spec:** `LocateEvidenceSpec` LE-1..LE-6. LE-1 and LE-3 are the controls — an unsearched indexed file still blocks, and evidence for one path does not unlock another. LE-6 asserts the exempt set from source and fails if its anchor is not found.

## [0.9.44]
WP-2a of `BUILD-BRIEF-2026-09-17-close-the-loop-at-the-gate`, paired with CS 1.0.90.
- **`options.planAck` is carried to the gate.** `file_write` and `execute` both take it and pass it through `PlanGateGuard` to CS: `"<id>:y|n,..."`, your verdict on the practices PLAN-GATE just showed. A retry carrying an ack is never refused; without one the retry is refused once more, then allowed and recorded unjudged. Both tool schemas document it (practice #310: a new parameter that is not in the schema is a parameter Claude calls blind).


## 0.9.45 — file_write can say what it is for

`file_write options.intent` — free text, optional, passed straight through to CS's PLAN-GATE.

Until now only `execute` carried an intent, so a `file_write` was gated on the **component** alone: the gate answered "what does the corpus know about `ContextWriteActionRouter`" when the question was "what does it know about the thing I am about to do to it", and the component is the one part of that the caller could not have got wrong. CS 1.0.96 WP-3c added the selection on intent and the fallback to the session's last stated intent; this is the parameter that makes the stated half reachable.

It is also kept on the retrieval ledger (`practice_use_events.intent_text`), so what the gate showed you can be scored afterwards — 146 of 209 `for-action` retrievals up to 2026-09-17 recorded a blank `task_signal` because free-text intent was read by nothing and kept nowhere.

Without one, nothing changes: the gate falls back exactly as before. Suite: **432 tests, 0 failures**, run fresh this session.


## 0.9.46 — file_read speaks the same language it answers in

`file_read action=range` silently answered a different question than the one asked, twice in one session, and reported success both times.

`startLine`/`endLine` passed at **top level** are not declared there, so they were dropped before `FileReadService` ever saw them and the defaults answered instead — lines 1-100 of a file where 412-505 were wanted. Moved inside `options`, `endLine` was not a parameter of `range` at all, so `maxLines` defaulted to 100 and answered again. Neither call errored. That is worse than an error: an error prompts a retry, a plausible wrong answer gets acted on.

Both halves were the server's, not the caller's.

`file_write` has had `promoteTopLevelParams` for exactly this since 0.9.0 — it quietly rescues a top-level `expectedHash`, `oldText`, `newText` or `replacements`. `file_read` never got it, so the same mistake is forgiven on one tool and silently punished on the other.

And `endLine` was never an exotic guess. `get_method`, `structure`, `range` and the served ledger all **report** `endLine`; `file_write action=patch` **accepts** it. `range` was the single place it was refused. The caller was reading the server's own vocabulary back to it and being told it did not exist.

### normaliseReadOptions

Promotes recognised option keys sent at top level, case-corrects keys already inside `options` (`startline` → `startLine` — a caller who got both the key and the nesting right should not lose to a shift key), and translates `endLine` into `maxLines` inclusively.

The key set is **derived from the schema map**, not hand-listed. The first cut kept a parallel hand-written list beside the schema; PLAN-GATE surfaced practice #195 — schema drift, where the fix is to derive from one source rather than maintain a copy — and a second hand-kept list would have been that defect in a new place. `READ_OPTION_SCHEMA` is now the single object the server both advertises and normalises against, lifted out of `getToolDefinitions`.

Four keys the read path genuinely reads are in no schema and are named explicitly in `UNDECLARED_OPTION_KEYS` rather than folded in silently: `knownFileHash` (an undeclared alias for `knownHash`), `_blocked` (set after dispatch, never by a caller), `allowNoLocate`, `intent`. A list of four is auditable; a permissive allowlist is not. Each is arguably a schema bug.

Deliberately a **translation and not a refusal**. Two of those keys are live and undeclared, so a strict allowlist built from the schema would refuse working calls — and making a call mean what the caller intended beats making it fail.

### file_write names its actions

`Unknown file_write action: bogus` now enumerates the valid set, which `file_read` has done since it was written. Two probe calls were burned this session discovering that, against a server that already knew the answer.

Suite: **432 tests, 0 failures**, run fresh this session.

---

## [0.9.47]

### `action=groovy` has been dead for roughly forty minor versions

Every Groovy script submitted to `execute` failed, including `println 'hello'`:

```
No such property: scriptOutput for class: Script1
```

Found by accident on 2026-09-21 while rewriting a flow template. `action=python` and
`action=powershell` were used instead and the whole backend stayed dark. Chain `816b2861`.

**Two defects, and the second survives a fix to the first.**

1. `SecureMcpScript.getScriptOutput()` was `private`. `println` is declared on
   `SecureMcpScript` but dispatches on the *runtime* class — the caller's compiled `Script1`,
   which extends it. Groovy resolves `scriptOutput` as a property against `Script1`'s
   metaclass, where a private superclass getter is not visible. Hence "No such property"
   rather than an access error. Introduced by `e259442` (v0.7.1). Now `protected`, and it
   lazily seeds the binding rather than assuming someone else did.

2. `doGroovy` never **read** the buffer. It returned `result.toString()` — the script's last
   expression — and ignored the `scriptOutput` binding entirely. So with (1) fixed,
   `println 'hello'` still returned an empty string: the output capture the base class exists
   to provide was written and then thrown away. `doGroovy` now reads the printed lines back
   and appends the return value, so neither is lost.

**Why it stayed dead: there was no spec for `action=groovy`.** Four `ExecuteService` specs
existed — async, multiline, native-command, stream-capture — and not one ran a Groovy script.
A backend with no test can go dark and stay dark for forty versions. `ExecuteServiceGroovySpec`
is new and was confirmed **4 of 5 red** on 0.9.46 before either fix, with FS-EXEC-3c (return
value only) passing as the control.

### `execute` now names its valid actions

`Unknown execute action: native` said nothing about what *was* valid. `file_read` has
enumerated since it was written and `file_write` was given it in 0.9.46; `execute` was the
last one leaving callers to guess. Four probe calls were spent this session discovering `cmd`
against a server that knew the answer and would not say it — the same cost 0.9.46 recorded,
in the same release, one tool over.

The check also **moved earlier**, above working-directory resolution, for the same reason the
job actions are handled there: everything below resolves and validates a path, so a typo'd
action was being refused for a path it never needed. Its spec could not reach the error text
until this moved. `job_list` joined the advertised set — it dispatched and was never named.

### A deleted spec, and the gap it leaves open

`FS-EXEC-4b` claimed to prove every advertised name actually dispatches. **Its mutation check
stayed green** — remove `case 'python'` from the switch, leave `'python'` advertised, run:
pass. Twice, for two different reasons. Unwired, every script action NPE'd before reaching the
switch; wired, every script action is refused by working-directory validation before reaching
the switch. Both refusals satisfy "the payload does not say Unknown execute action", so the
case was true of its fixture and blind to the defect it existed for.

It was **deleted rather than weakened**. A check that cannot fail is worse than no check: it is
a green light over an untested claim.

What that leaves open, recorded here rather than quietly: `VALID_EXECUTE_ACTIONS` is
hand-derived from two dispatch points and nothing guards the correspondence. Covering it needs
a fixture that reaches the dispatch switch — a working directory surviving `normalizePath` +
`isPathAllowed` — and **no `ExecuteService` spec has ever had one**. All five construct the
service with a null `PathService`. That is the larger gap, and it is why `handleToolCall` is
effectively untested across this service, not just for this one list.

### Found while writing this entry, not fixed here

`file_write action=append` with `content` absent returns `success: true` and writes nothing.
It was caught only because the returned `content_hash` came back **identical to the
`expectedHash` sent in**, which for an append is impossible. Unnoticed, this entry would have
been committed missing behind a green write. Chain `8216fbea`. The fix belongs with the 0.9.46
enumeration work — a `doAppend` that refuses null or blank content — and its spec must assert
the file is unchanged *and* a refusal returned, not that a flag was true.

Suite: **438 tests, 0 failures**, run fresh this session. Mutation check run in both
directions on FS-EXEC-4 (red with the guard disabled, nothing else red; green restored).

---

## [0.9.48]

Two entries, and they are the same entry twice: a step that reported success without
doing the work, and the fixture that could not have caught it.

### `append` with no content returned `success: true` and wrote nothing

`doAppend` did `(content ?: '')`, so a null content wrote zero bytes and answered
success. Found on 2026-09-22 while writing the 0.9.47 changelog — `content` had been
passed inside `options` rather than at top level, where `doAppend` never looks.

It was caught **only** because the response's `content_hash` came back **identical to
the `expectedHash` sent in**, which for an append is impossible. One commit later that
changelog entry would simply have been missing, behind a green write. Chain `8216fbea`.

Three things changed:

1. **The refusal lives at the dispatch layer**, in `FileWriteService.handleToolCall`,
   beside the `path`-required guard — because that is the layer that reads the
   arguments, and it raises a proper `McpResponse.toolError`. The first cut returned
   `success: false` from inside `doAppend` and the spec stayed red: `isError` is the
   flag the protocol carries, and a caller reading only the body sees an ordinary
   result. *That is the same mistake as the defect being fixed, one layer down.*
2. `doAppend` keeps a backstop that **throws** rather than returning a body, so no
   future path that skips dispatch can turn a zero-byte append back into a success.
3. **`appended` is now on the compact response.** It was on the verbose path only —
   so the single field that would have shown `0 bytes` was the single field the
   default response dropped.

**Empty, not blank.** `'\n'` and `' '` are legitimate content; appending a trailing
newline is an ordinary thing to want. CT-APPEND-3 pins that boundary and passed as the
control while CT-APPEND-1, -2 and -4 were red.

The mutation check needed two passes and the first one is the interesting one.
Disabling the dispatch guard alone left the suite **green** — the `doAppend` backstop
was covering it. Only disabling both guards *and* restoring `(content ?: '')` turned
CT-APPEND-1 and -2 red, with nothing else red. The specs pin the behaviour rather than
either particular guard, which is the right contract for deliberate redundancy — but it
is worth knowing that a single-line mutation could not distinguish them.

### `ExecuteService` gets the fixture it never had — `ExecuteServiceDispatchSpec`

**All five existing `ExecuteService` specs construct the service with
`new ExecuteService()`, leaving the final `pathService` null.** Every one calls
`doGroovy` / `doBash` / `doCmd` directly; **not one had ever gone through
`handleToolCall`**. Working-directory resolution, `normalizePath`, `isPathAllowed`, the
plan-gate guard, option promotion, the action guard — none of it was asserted by
anything, in a service whose entry point is the only thing a caller ever reaches.

That gap is what produced the vacuous spec deleted in 0.9.47: with a null `PathService`
every script action NPE'd before the dispatch switch, and an NPE message does not
contain the string the assertion looked for.

The fix was embarrassingly small. `@SpringBootTest` supplies a real `PathService`, the
test profile already allows `${java.io.tmpdir}`, and that is exactly what `@TempDir`
hands out. `FileWriteContractSpec` had been doing this for the write side all along.

Three cases, ordered deliberately:

- **FS-EXEC-5** proves the fixture reaches the dispatcher and the script actually runs.
  It is the guard on the other two: if anything starts refusing before the switch, this
  goes red and names it, instead of the others passing for an unrelated reason.
- **FS-EXEC-5b** restores the deleted correspondence check — every name in
  `VALID_EXECUTE_ACTIONS` must dispatch. It now **goes red** on the mutation that beat
  its predecessor twice (remove `case 'python'`, leave `'python'` advertised), and only
  it goes red.
- **FS-EXEC-5c** asserts the converse, so 5b cannot pass by the error text vanishing.

One Groovy trap worth recording: the helper could not be named `call()`. Inside a
closure, `call(...)` binds to the closure's own `call`, and the failure surfaces as a
`MissingMethodException` naming `doCall` — which reads like the spec is broken rather
than the name being taken.

### What this still does not cover

`VALID_EXECUTE_ACTIONS` is now guarded, but it is still **hand-derived from two dispatch
points**. 5b catches a name advertised without a handler; nothing catches a `case` added
without the name, which leaves the action merely unadvertised.

Suite: **445 tests, 0 failures**, run fresh this session. Mutation checks run in both
directions on CT-APPEND (two passes, as above) and on FS-EXEC-5b.

---

## [0.9.49]

### `installed_version` recorded builds, not installs

`copyToJarsDir` writes `server_versions.installed_version`, and its guard was
`jar.exists()` — the jar in `build/libs`, which exists because the **build** succeeded and
says nothing whatever about whether the **install** did.

The wiring makes that worse rather than harmless:

```groovy
tasks.named('installMcpbLocal').configure { finalizedBy 'copyToJarsDir' }
```

`finalizedBy` is Gradle's `finally` block. **It runs when the finalized task fails.** So a
failed install ran the finalizer, the finalizer saw a built jar, and the registry recorded
an install that had not happened.

**Why this one mattered more than its size.** `WP4c-installed-is-running` and `WP4d` read
`installed_version` to decide whether the installed version is the running one. A contract
was being disarmed by its own data source — the third instance of that shape in this arc,
after `INSERT OR REPLACE` nulling the column WP4c guarded on, and `gate-shows-are-applicable`
measuring session hygiene. Observation 11412, chain `fea4265c`.

Not hypothetical: on 2026-09-22 an install failed because the filename was unchanged and the
running JVM held the jar open. The registry recorded it anyway.

**The fix asserts the install's own evidence** — the jar sitting in the DT extension cache,
carrying this build's bytes — and not the task's exit state, not a flag, not the build output.

**Hash, not length.** A failed copy over a locked file of the same name leaves the *old* jar
in place, and two builds of one version are near enough in size to match. Length would have
passed the exact case that motivated this.

**And it fails loudly.** The skip prints which of the two reasons applies — no jar for this
version at all, or a jar whose contents differ — and says plainly that `installed_version` was
left alone because it records installs, not builds. Silence is what let a phantom install
stand.

### A/B, run live in both directions

Not on a fixture — against the real registry, with 0.9.48 genuinely installed:

| | guard | `copyToJarsDir` on uninstalled 0.9.49 | `installed_version` after |
|---|---|---|---|
| **old** | `jar.exists()` | wrote `-> 0.9.49` | **0.9.49 — a phantom** |
| **new** | install-evidence hash | refused, with the reason | **0.9.48 — unchanged** |

The row was restored to `0.9.48` afterwards. Three builds across FS, CS and AW then ran with
the new guard and produced **zero** phantom rows between them.

Suite: **445 tests, 0 failures**, run fresh this session (CS 3118/0 and AW 889/0 alongside;
CS first reported `BUILD SUCCESSFUL in 959ms`, which was `UP-TO-DATE` against results two
hours stale — re-run with `cleanTest`, and the result-file timestamps checked rather than the
word "successful").


## [0.9.50]

**A full probe of every FS tool and action, with scratch files, before anything else.** Session
`2026-09-22-13-03` (Fable), on Will's instruction that FS has to be provably wired before it can be
trusted to drive. Every action of all eight tools was exercised against `claude-sync/fs-probe-2026-09-22`
and asserted on bytes on disk, not on flags. The file tools held: every hash, guard and refusal behaved,
path security refused a `..` escape, the served ledger de-duplicated correctly. The defects were in
`execute` and in one Groovy idiom repeated five times.

### `execute action=bash` silently truncated any script at a double-quoted phrase containing whitespace

`['bash', '-c', script]` handed the script to `ProcessBuilder`, which on Windows wraps the argument in
double quotes for the child's command line and does not escape the quotes inside it. An inner quote next
to a space closes the wrapper early: `echo "one two"` reached bash as `echo "one` and the remainder
arrived as positional parameters. bash printed `one`, exited 0, `success:true` -- and every command after
the phrase (`echo marker > file`, a `git commit -m "..."`) never ran. `echo "one"; echo "two"` was fine,
which is why the common test strings never tripped it. `doPowershell`/`doCmd`/`doPython` had all been
moved to temp files for the same class of problem; bash was assumed safe because `bash -c` accepts
multi-line input, which is true and irrelevant to quoting. Practices #77 and #202 had recorded the identical
silent-blank-output shape for python-via-cmd; the knowledge was one executor away and never crossed.

The script now never travels through argv: it is base64-encoded (`echo <b64> | base64 -d | bash`), which
no argv parser can split and which needs no path translation between Windows and WSL; scripts that read
stdin, or exceed a Windows command line, go through a temp file. CRLF is normalised to LF, because the
spec's second case found that a Windows-authored script created a file literally named `out.txt<CR>`.

`ExecuteServiceBashQuotingSpec` (5 cases) asserts stdout **and** a file the script writes after the quoted
phrase, so a fix that repairs the echo but still truncates the tail cannot pass. 5/5 red on 0.9.49, for
the right reason (every payload showed the truncated first word with `success:true`).

Today's FS stats made the cost visible before the cause was known: `execute:cmd` 94 calls,
`execute:bash` 8 -- all eight from the probe. Claude had learned to avoid bash without anyone knowing why.

### `file_lifecycle` copy/move/touch, `file_write` append and chunked finalise: `mkdirs` never created a missing parent

Groovy truth on a `java.nio.file.Path` is `Files.exists(path)` (`NioExtensions.asBoolean`). So
`if (dstPath.parent && mkdirs) Files.createDirectories(dstPath.parent)` reads, literally, "create the
parent only if it already exists", and copy into a new folder failed with a bare `src -> dst`
`NoSuchFileException`. `doWrite` had already been corrected to `parentDir != null`; the other five sites
had not. All five now compare to null. The companion idiom `options.mkdirs as boolean ?: true` was not a
default either -- `false ?: true` is `true` -- so `mkdirs:false` was unhonourable; `create` also
defaulted to `false` while its own description said `true`. One `flag()` helper reads absent, present and
explicitly-false as three different answers. `FileLifecycleMkdirsSpec` (5 cases) asserts the file exists
afterwards; 3/3 red first, and the append case went red again under a deliberate re-mutation.
Practice #3505 records the trap alongside #311 (the `Integer` variant).

### The advertised surface is now a contract

`ToolSurfaceContractSpec` dispatches every value of every tool's `action.enum` through `handleToolCall`
on the real Spring fixture and fails if any dispatcher answers "Unknown <tool> action" for a name it
advertises. A control case asserts the converse; enum floors stop it going vacuous (practice #1958).
Mutation-checked by unwiring `file_list action=sizes`. `execute` and `file_read` now publish the same list
they refuse against (`VALID_EXECUTE_ACTIONS`, new `VALID_READ_ACTIONS`); `file_read`'s unknown-action
message had drifted four actions behind its enum (`summary`, `project_root`, `allowed_dirs`, `read_office`).

### Hints that had been sending callers into refusals

- `file_write` schema now advertises the whole `server_transform` family (`transform` enum and every
  per-transform key: `method`, `newBody`/`body`, `import`, `heading`, `newContent`, `content`, `match`,
  `occurrence`, `startAnchor`, `endAnchor`, `after`, `before`) plus `raw`, `allowStructuralEdit` and
  `suppressCodeAppendWarning`. Probing the transforms cost three refused calls to learn three option names
  the server already knew.
- `add_method` accepts `newBody` as an alias of `body`: the served help said `newBody`, the code wanted
  `body`, and a caller following the help was refused.
- `file_read` schema advertises `allowNoLocate`, which the ONTOLOGY-GATE refusal names and the schema hid.
- `execute` description states groovy's real semantics: in-process, `options.workingDir` is a binding
  variable and not a chdir (a relative `new File('x')` resolves against the Claude app folder), and the
  groovy path is not confined to the allowed directories. Practice #3506.
- `USAGE.md` (served by `file_read action=help`): PLAN-GATE text updated from "repeat unchanged and it
  passes" (0.9.37) to the `planAck` contract (0.9.44).
- `tools` git/gradle now forward `options.planAck` to PLAN-GATE (and advertise it). Found while committing
  this very release: the retry carrying the ack was refused again ("Second ask") and the third call
  recorded unjudged -- three round trips per git call, and the git component's applicability numerator
  starved because `ToolsService` called the three-argument `checkExecute`.

Still known and not changed here: `file_search action=project` reports itself as `content` and applies no
code-file filter; `file_list action=list` and `file_read action=list` produce `listing_hash` values of
different lengths, so a hash from one never matches the other; `file_read action=normalize` does not
collapse `..` (security still refuses the escape). A stray top-level directory `C` + U+F03A sits in the
repo root -- something once created `C:...` as a relative path.


## [0.9.51]

**`execute action=groovy` runs inside a sandbox, and `options.timeout` is applied.** Will's decision after
0.9.50's probe read `C:/Windows/win.ini` from a groovy script: protect groovy within a secure sandbox that
still supports what Claude routinely writes.

- `PathConfinementCustomizer` (CONVERSION phase) rewrites `new File(...)`, `Paths.get(...)` and `Path.of(...)`
  into `SecureMcpScript.file(...)` / `path(...)`, which resolve a relative name against `workingDir` and refuse
  a canonical path outside the allowed directories. The ordinary script keeps its shape and gains the
  confinement -- `new File('rel.txt')` now lands in `workingDir` instead of the Claude app folder. Closure
  bodies are walked explicitly (`ClosureExpression.transformExpression` returns itself).
- Stream constructors that open a path directly (`FileInputStream`, `FileWriter`, `RandomAccessFile`,
  `PrintWriter` ...) and unconfined factories (`File.createTempFile`, `Files.createTemp*`, `FileSystems.*`)
  are refused at compile time with a message naming the helper.
- `doGroovy` evaluates through `SecurityService.executeWithTimeout` -- the helper existed and was never called,
  so `options.timeout` was accepted and ignored. A hung script now returns `Execution timed out after Ns`.
- The DSL `bash()` helper had the same argv-quoting defect as `doBash`; base64 now.
- `SecureMcpScript.confine()` calls `getAllowedDirs()` explicitly: inside a `Script`, a bare property name
  resolves to the binding before the class, and the first build compared against the raw list. The binding
  key is `__allowedDirs` so nothing a script declares can shadow it.
- `ExecuteServiceGroovySpec` moved onto the Spring fixture (a hand-built service has no `SecurityService`).

`ExecuteServiceGroovySandboxSpec` (8 cases) 8/8 red on 0.9.50 for the intended reasons -- win.ini read three
ways, `..` escape, timeout ignored, bash helper truncated, relative file missing -- and green on 0.9.51 with the
control case (`new File(workingDir, 'a.txt')`, `writeText`, `Paths.get(workingDir, ...)`, `listDir`) unchanged.
Practice #3506 rewritten to describe the sandbox.


## [0.9.52]

**The two per-call frictions the value review measured, and the instrument M3 has waited two months for.**

- **ONTOLOGY-GATE no longer gates navigation.** `multi_grep` and `structure` join `grep` in the exempt set.
  FS 0.9.30 gated `multi_grep` as "the last action returning content with no gate"; FS 0.9.43 N11 then exempted
  single-file `grep` because matching lines *are* the navigation. Both could not stand: on 2026-09-22 one grep
  per file was free while the same pattern across eight files was refused eight times, each demanding a locate
  that could not answer the question the grep asked. `structure` returns signatures with line numbers -- the
  call the gate's own hint recommends *instead* of reading -- and was gated on a 31-line interface and on a file
  the chat had written seconds earlier. `multi` (whole files), `read`, `range`, `get_method`, `head`, `tail`
  are gated exactly as before. OGC-4 and OGC-6 rewritten with the reasoning; LE-6/LE-7 pin the exemptions.
  Practices #199 and #435 amended -- #435 had said "locate first, no exceptions" for grep since March and
  contradicted #199 as amended in September.
- **PLAN-GATE asks only about writes that are plans.** `PlanGateGuard.isPlannedArtefact`: the file must sit in a
  git repository and not carry a scratch extension (`txt log csv tsv tmp bak out backup orig`). A scratch
  `alpha.txt` had drawn three CS migration practices, `hello.txt` a sandbox-tool practice, and `ARC-STATE.md`
  in `claude-sync` the ontology-first rule; 24 of 43 judged shows that session were `n` and the wrong half was
  almost entirely files that belong to no codebase. PGG-9/10; `PlanGateGuardSpec` now uses a real temp
  repository with a `.git` marker instead of `C:/r/Foo.groovy`.
- **A gate is not a fault.** `McpController.extractOutcome` records a PLAN-GATE refusal as
  `outcome='plan_gate_fired'` and an ontology block as `refused` instead of folding both into `error`.
  `M3-advice-changed-the-next-call` is specified against that literal (WP-C C1) and read the `-1` sentinel for
  two months because nothing ever wrote it: 20 refusals on 2026-09-22 alone, zero rows. CT-M3-1/2; CT-16B-4
  remains the control that a real fault still reads `error`. Verify live after the restart (practice #3454):
  `SELECT outcome, COUNT(*) FROM tool_call_telemetry WHERE called_at >= datetime('now','-1 hour') GROUP BY 1`.

Still known: `file_write action=replace` with `newText == oldText` reports success over an unchanged file
(same class as the 0.9.48 empty append).


## [0.9.53]

**`args_hash` identifies the call, not the gate conversation around it.** `M3-advice-changed-the-next-call`
scores a PLAN-GATE refusal as "followed" when the next call from the same process differs in action or
`args_hash`. The first `plan_gate_fired` rows the platform ever wrote (0.9.52, verified live 2026-09-22) showed
the flaw at once: every acked retry adds `options.planAck`, so it always hashed differently, and M3 would have
read close to 100% for a caller who acknowledged every practice and changed nothing. `buildArgsHash` now removes
`planAck` and `intent` -- the caller talking to the gate, not the work -- and sorts nested options so key order
cannot move the hash. The same change makes `is_repeat` honest for a retry that changed nothing else.

`ArgsHashGateKeysSpec` FS-M3-HASH-1..5, with two controls: a retry whose content changed, and one whose real
options changed, still hash differently. Red-first was by construction rather than by mutation --
`buildArgsHash` was private and the spec did not compile against 0.9.52 -- so HASH-1/2 are the ones to watch if
this method is touched again.


## [0.9.54]

**Two things built and never on the path, found by asking who calls them** (value review items 9 and 13,
session `2026-09-22-15-43`, finished 2026-09-23).

### A file_read grep or multi_grep hit is locate evidence

N11 (0.9.43) exempted grep from ONTOLOGY-GATE on the grounds that a match names the file and the line --
exactly what locate returns -- and `LocateEvidenceRegistry` was built to remember it. Only `file_search` ever
recorded into it. A `file_read grep` that found a method was followed by a refused `get_method` on that same
file (live 2026-09-22; `WP5d-gate-blocks-after-a-search-hit` read 14). Found by grepping for a caller of
`recordHit` (practice #3502): none on the file_read side.

`ReadResponseHelper.recordLocateEvidence` sits beside the gate check so both read the session from
`telemetryService.readActiveSessionId()`; `FileReadService.recordGrepEvidence` records every file a grep or
multi_grep actually matched, normalised the way the gate normalises. A file with no match records nothing.
`GrepLocateEvidenceSpec` GE-1..3 through `handleToolCall` on the Spring fixture, asserted on the registry the gate
consults; GE-1 and GE-3 red under mutation, GE-2 the control.

### The directory-listing and file-structure "CS persistence" was dead, and wrong

`persistStructureAsync` and `persistDirectoryListingAsync` wrote every file's structure and every directory
listing into the CS **practice corpus** as practices (categories `file-structure`, `directory-listing`).
Measured: **zero** rows of either exist -- CS has refused knowledge adds without a valence since that became
mandatory, and these were fire-and-forget, so every write was refused silently. Had they landed, one practice
per file would have sat in the corpus PLAN-GATE and for-action select from.

The read side was worse: on every directory-cache miss, `fetchDirectoryListingFromServer` read the whole
mcp-servers practice list to look for a row that could not exist, and CS ledgered 20 practice "shows" per call
under `group-practices` -- 285 rows in 30 days, none ever judged. (The 2026-09-22 value review listed this as
"stop the group-practices pull on execute"; it was the directory cache, not execute.)

Both server halves are removed; the in-memory directory cache, the only part that ever hit, stays.
`persistStructureAsync` is a no-op kept for its caller. `DirectoryListingCacheSpec` DC-1..4 -- the first spec
this cache has had.

**Verify live after the restart:**
`SELECT COUNT(*) FROM practice_use_events WHERE route='group-practices' AND used_at >= <restart time>` stays 0;
and a `get_method` straight after a matching `grep` on an indexed file is not refused.


## [0.9.55]

**An edit that changes nothing is refused, not reported as success; `normalize` says where a path lands.**
The FS small items from the value review (ARC-STATE section 5), 2026-09-23.

- **`replace` with `newText` identical to `oldText`** returned `success:true` over an unchanged file. It happened
  three times in two days, each time an intended edit whose new text had not been filled in, and each time
  the caller believed the fix had landed. Now refused before anything is loaded. Same class as the empty append
  (0.9.48) and the bash truncation (0.9.50).
- **`multi_replace`** counted every entry as `applied`, including the branch that logs "became unfindable --
  skipping". It now counts only entries that changed the text, reports `skipped`, and refuses when the file
  would come out unchanged.
- **`file_read action=normalize`** gains `resolved`: the path with dot-segments collapsed, lexically.
  `normalizePath` is unchanged (the security check canonicalises on its own); `windows`/`wsl` derive from
  `resolved`.

`NoChangeEditSpec` NC-1..4 through `handleToolCall`, asserted on bytes on disk; NC-1/3/4 red under mutation, NC-2
the control. Suite 488/0.

Closed without a change, after measuring: `file_search action=project` does apply its default file filter -- the
filter includes `md` and `txt`, which is why a probe saw `.txt` files; only the response label says `content`.
The two `listing_hash` lengths come from two tools hashing different entry sets (`file_list` includes the
directory itself), so a hash from one could never match the other; each is correct for its own repeat calls.
And the empty `C`+U+F03A directory tree in the repo root (a WSL `mkdir -p C:/Users/...` from 31 May, the colon
mapped to a private-use character) was removed.



## [0.9.56]

**The planAck schema description is one constant and names three verdicts** (with CS 1.1.17, 2026-09-23).

CS 1.1.17 accepts a third plan-gate ack verdict: `y` = applies and I am changing the call because of it; `c` =
applies and my call already complies; `n` = not about what I am doing. The split lets M3 tell a gate that changed the
plan from one whose advice was already being followed (baseline 2026-09-23: 15 of 19 `y`-fires were unreadable).

The `planAck` property description the model reads was three hand-copied strings (execute, file_write, tools), and
the tools one had already drifted ("FS 0.9.50 ... Before 0.9.50 tools ignored this key"). All three now show
`PlanGateGuard.PLAN_ACK_DESCRIPTION`, which uses the same words as CS's refusal text so the two surfaces agree.

`PlanAckDescriptionSpec` PAD-1 (x3, one per tool) and PAD-2 (one description, not three): all four red on 0.9.55,
asserted on the runtime `getToolDefinitions()` output in positive form. No behaviour change: FS forwards `planAck`
verbatim and already excluded it from `args_hash` (0.9.53).


## [0.9.57]

**Documentation is not a plan: `.md` and `.adoc` writes are not gated by PLAN-GATE** (with CS 1.1.18, 2026-09-23).

Measured over the 7 days to 2026-09-23: 47 gate refusals landed on `.md`/`.adoc` files inside repositories
(CHANGELOG, CLAUDE, README, the asciidoc books, usage and architecture docs). They were acked `y` as readily as code
fires -- #478, the release checklist, "applies" to every one -- but in the telemetry window their next call changed
0 of 17 times, against 6 of 27 for code. The advice was already being followed; the refusal bought a round trip and a
re-sent payload.

`PlanGateGuard.DOC_EXTENSIONS = ['md', 'adoc']` joins `SCRATCH_EXTENSIONS` in `isPlannedArtefact`, so CS is never
asked. `build.gradle` is deliberately NOT exempt: it carries build logic as well as version stamps.

`PlanGateGuardSpec` PGG-11 red on 0.9.56. PGG-10 asserted `repo/CHANGELOG.md` IS a plan -- the old discriminator --
and now asserts `repo/build.gradle` instead.

## [0.9.58]

**Telemetry honours the caller's declared session (`X-Mcp-Caller-Session`).** Measured first, 2026-09-23:
`fs-telemetry-not-stranded-in-unknown` went 60 -> 85 -> 102 over the day and was suspected to be restart-driven. It
is not. Of 61 FS rows filed as `unknown` in two days, 55 were `tool_name='tools'` -- `gradle-test-summary`'s
`mcp.tool_call` to this server's HTTP companion, which holds no chat's claim. AW has stamped the header on every
outbound tool call since 1.30.22 and CS has read it since 1.0.59; FS never referenced it. The count rose with flow use.

The HTTP entry reads the header into a per-request thread-local (removed in `finally`, so a pooled thread never carries
it forward). A declared session wins over this process's own claim for the TELEMETRY row and the unbound warning, and
for nothing else: PLAN-GATE and the read ledger still read the process's own claim, so a flow's gradle call is not
newly gated because its caller declared a session. The one-argument `handleRequest` is kept for direct callers.
`FsCallerSessionSpec` CS-1..5 (CS-1/3/5 red first; CS-2 and CS-4 are the controls); 498 tests, 0 failures.


## [0.9.59]

**0.9.58's caller-session fix did not run live -- this one does.** Verified straight after the 0.9.58 install: the next
flow call to FS (`mutation-check`'s gradle run) still filed its telemetry as `unknown`. AW's `mcp.tool_call` posts to
`/mcp`, served by `HttpMcpController`, which delegated to the ONE-argument `McpController.handleRequest` -- so the header
never reached the code 0.9.58 changed and `FsCallerSessionSpec` proved. The spec asserted one layer short of the real
entry point. Practice 3502 (grep for the caller before believing a method is on the path) was shown at the gate for
that edit and acked `c` without the grep being done.

`HttpMcpController` now reads `X-Mcp-Caller-Session` from the servlet request and calls the two-argument form.
`HttpCallerSessionSpec` drives `POST /mcp` exactly as AW does -- `initialize` for a transport session, then `tools/call`
with both headers: HC-1 red on 0.9.58, HC-2 the control. The grep this time found one more HTTP caller of the
one-argument form, the legacy SSE `POST /message`; nothing on this platform calls it, and it is left unchanged rather
than changed without a spec. Stdio has no headers and needs none.


## [0.9.60]

**Every call FS makes to CS declares the session it is for** (2026-09-23, carry-forward brief section 4). Measured over
six hours on 2026-09-23: CS attributed 2,342 of 5,273 telemetry rows, and the FS-originated ones carried no declared
session at all -- 1,018 file-registry upserts (one per FS file read), 215 ontology gate checks, 115 plan-gate checks,
46 locates. `ContextServerClient` already knew the session (`resolveSessionId()`, sent as a tool ARGUMENT on some
calls), but never sent `X-Mcp-Caller-Session`, and CS attributes HTTP telemetry only from that header. 0.9.58 fixed the
receiving half for FS's own companion; this is the sending half.

New `openCs(url)` is the one place the client opens a connection to CS: it sets the header when a session is active
and invents nothing when none is. All 20 CS call sites go through it; the only raw `openConnection()` left is
`resolveSessionId()`'s own HTTP fallback, which would otherwise recurse. `ContextServerClientCallerHeaderSpec` runs a
real `HttpServer` and asserts on the header that arrives -- a synchronous call, the async file-registry upsert, and the
no-session control. CH-1/CH-2 red first; `mutation-check` removing the header line turned exactly those two red.
503 tests, 0 failures.

## [0.9.61]

**An FS test run can no longer write into the live context server** (value-review-phase2; CS decision 255).

- The test Spring context (`src/test/resources/application.yml`) never set `mcp.context-server.url`, so the real
  `ContextServerClient` bean took its `@Value` default, `http://localhost:8082` -- the live CS HTTP companion. Every
  `@SpringBootTest` that read a file (23 of the 31 use the real bean) upserted its temp path into the live store and
  asked the live gate, locate and range-cache endpoints. Measured 2026-09-24: 20,247 of 22,504 rows in the live
  `file_hash_registry` (90%) were Spock `@TempDir` paths, 5,008 in the last 7 days.
- The test context now points at `http://127.0.0.1:1`: refused at once, so every call fails fast and fail-open. A full
  suite run afterwards left the live table untouched. The rows were deleted in CS after a backup; CS contract
  `fs-tests-never-write-live-cs` goes red if they ever return.
- Also found: the 160 structure / directory-listing rows FS wrote into CS `project_group_practices` before 0.9.54 were
  still there -- 0.9.54's comment said "ZERO rows exist", having measured `best_practices`. Deleted; CS contract
  `group-practices-hold-no-fs-cache`.
- Spec `TestsNeverReachLiveCsSpec` TNL-1, on the value Spring injected into the shared bean, not the YAML text. Red on
  0.9.60 (`http://localhost:8082`); mutation removing the setting caught.

504 tests, 0 failures.

## [0.9.62]

**The structural guard counts code, not text; the dead CS cache persistence is gone** (CS decision 256).

- **Brace/paren guard.** The paren check never applied the string strip the brace check had, so removing code that
  held a string such as `'recordPracticeUse(practices,'` was refused as "paren structure mismatch" (CS chain
  2eb2555e), and the only way through was `allowStructuralEdit`, which also switches off the checks that are right.
  Both checks now blank string literals AND comments in one left-to-right pass (whichever opener comes first wins), and
  the strip is trusted only when every literal and block comment closes inside the snippet -- a snippet that starts or
  ends mid-literal falls back to raw counts. The first cut, a straight reuse of the brace strip, turned CT-80 red: a
  patched line that closes a triple-quoted string opened three lines earlier read as an OPENER and hid the dropped `)`.
  That case is now also SG-L8. The old comment ("too risky for triple-quote context") was right about a real risk.
- Spec `GuardIgnoresLiteralsAndCommentsSpec` SG-L1..8: the live case, comments, triple quotes, and four controls (a
  stray apostrophe in a comment, a real unclosed call, a URL in a string, a range starting mid-literal). Mutations
  caught: paren strip removed (L1-L3), line-comment handling removed (L2, L7), unclosed-literal rule removed (L8).
- **Dead cache persistence.** `persistStructureAsync` (a no-op since 0.9.54) and its caller in `FileStructureReader`,
  the unused `structureGroupId` setting and `structure-group-id` key, and the comments that said "ZERO rows exist" --
  160 did, in `project_group_practices` (deleted 2026-09-24). The in-memory directory cache is live and kept, renamed
  `cacheDirectoryListing` (it has persisted nothing since 0.9.54). Spec `DeadCachePersistenceRemovedSpec` DCR-1..2;
  mutation re-adding the method caught.

514 tests, 0 failures.


## [0.9.63]

**A chat's FS process brings its own unbound telemetry home when it claims** (arc value-review-phase2, 3a(i);
session 2026-09-24-15-06).

- Measured first. `fs-telemetry-not-stranded-in-unknown` read 91. The 66 `tools/gradle` rows the brief blamed stop at
  2026-09-23 13:37 -- 0.9.58's `X-Mcp-Caller-Session` had already fixed them, and they age out of the 7-day window by
  2026-09-30. What still arrives is ~1-2 rows per session from the chat's own stdio process, made before
  `claim_session` (reading the arc brief while bootstrap runs). 16 of the 93 were written after the session they
  belonged to had started.
- CS has repaired exactly that for its own process since 1.0.73; FS claims by writing its own `session_claims` row and
  never reached the repair. `claimSession` now queues `ContextServerClient.reattributeClaim(sessionId, OWNER_KEY)`
  (CS 1.1.34 `context_lifecycle action=reattribute_claim`) on the single telemetry-writer thread -- so every row
  recorded before the claim is sent first -- and off the MCP hot path. Only a chat process asks:
  `isCompanionProcess()` (Spring profile `http`) skips it, because the companion serves every chat.
- Rows written before the session existed stay `unknown` by design (one stdio process served four sessions), so the
  contract falls toward a floor, not to 0.
- Spec `FsClaimReattributionSpec` FCR-1..3, asserted on what arrives over HTTP. Mutations caught: companion guard
  removed (FCR-3), wrong owner key sent (FCR-1).

517 tests, 0 failures.

## [0.9.64]

**Tool text made to match the code** (session 2026-09-25-09-19). No behaviour change.

- `execute`: the groovy sandbox DOES confine file access -- `PathConfinementCustomizer` / `SecureMcpScript.confine()`
  refuse `new File` / `Paths.get` / `Path.of` outside the allowed dirs and resolve relative names against workingDir.
  The description said the opposite. Timeout default (60) and `args` (groovy only) stated.
- `file_read`: `read_office` in the action list; the file-digest paragraph describes the real output (one text block,
  OUTLINE / DIGEST (LOSSY) / VERIFY BEFORE RELYING ON IT) instead of three keys it never returns; `allowNoLocate`
  names the gated actions (grep, multi_grep, structure never are); `maxMatches` notes multi_grep's 5 per file.
- `file_write`: `write_office` listed; expectedHash required for replace|patch|multi_replace|server_transform, not
  write/append; `raw` applies to write only (append never unescapes). DB rows `tool_desc_file_read`,
  `tool_desc_file_write`, `tool_desc_file_write_verbose` brought level with source -- two were missing whole paragraphs.
- `file_search`: content search covers the default code/text types unless filePattern is given; `project` searches the
  given path; `recursive` is ignored; maxDepth / maxResults defaults stated.
- `server_lifecycle`: `ms-graph` in the name list; stop with no name stops all.
- `tools`: allowed gradle / mvn / npm subcommand lists completed.
- CLAUDE.md: "SQL -- no query before the manifest" block at the top.

## [0.9.65]

**The code defects the 0.9.64 tool-text audit found** (FsToolAuditDefectsSpec, 3 of 4 red first).

- `file_lifecycle create` honours `mkdirs=false`: a missing parent is refused and nothing is created (it used to create
  the parent unconditionally). The default (mkdirs omitted = true) is unchanged. Uses the same `ensureParent` as copy/move.
- `file_search` no longer declares `recursive`, which nothing read (every search walks subdirectories). No caller passed it.
  USAGE.md corrected.
- `server_lifecycle stop` declares `force`, which it already read: without it, stop refuses a server this process did not
  start; with it, whatever holds the port is killed (companions are shared by other chats).

## [0.9.66]

**Every FS tool's description is served live from CS.** `ToolDescriptionRegistry` reads `tool_desc_<tool>` for all
eight tools (file_write verbose -> `tool_desc_file_write_verbose`), 45 s TTL, poll every 60 s; last good, else the
source text; tools/list never fails. McpController swaps in the live top-level description (parameter text untouched)
for both transports. `initialize` declares `tools.listChanged=true`; stdio sends `notifications/tools/list_changed`
after `notifications/initialized` and on a detected change; the GET /mcp SSE stream gets it too. Served hashes are
reported to CS (`record_tool_descriptions`, server 'fs'). ToolDescriptionLiveSpec 8/10 red first, StdioToolListChangedSpec 2/2.


## [0.9.67]

(Entry backfilled 2026-10-05 -- the release shipped without one.) Range-read telemetry for value-review-phase3
item 3 (decision 272): `file_read action=range` records the requested window (`req_start_line`, `req_max_lines`)
and `lines_returned` on its `tool_call_telemetry` row (`RangeTelemetry`, `FsRangeTelemetrySpec`).

## [0.9.68]

**`--tests` wildcards are no longer glob-expanded on Windows (chain 2e0ad21b).** `gradle-test-summary`
tests=`*Telemetry*` in the CS repo failed "No tests found for given includes: [ontology-telemetry-dashboard-brief.md]".
Measured, not guessed: cmd and the gradlew.bat hop pass the pattern literally; the java launcher, starting
GradleWrapperMain as a main class, expands any argument containing `*`/`?` against its working directory --
case-insensitively, quoted or not -- whenever a file matches, and leaves it alone when none does (hence silent and
input-dependent). Gradle 9.3 accepts `--tests=<pattern>` as the filter and no file is named `--tests=...`, so
`GradleArgs.launcherSafe` folds `--tests X` into `--tests=X`; used by `ToolsService.doGradle` and the script DSL
`SecureMcpScript.gradle(...)`. `ToolsServiceGradleGlobSpec` GG-1..4 drives the real doGradle -> gradlew.bat -> java
route against a wrapper whose main prints its argv (red first: `[test, --no-daemon, --tests, x-Telemetry-y.md]`);
`GradleArgsSpec` GA-1..3 pins the fold's edges. Mutation (fold removed) -> exactly GG-1 and GG-4 red. Suite 546/0
before the version bump.

## [0.9.69]

**An async `execute` job is no longer killed at the synchronous default timeout (chain 18eb7c8d).** `options.async`
exists so long work (gradle suites, builds) stops blocking under the ~60 s client deadline, but `handleToolCall`
resolved one timeout for both paths -- `options.timeout ?: maxExecutionTimeSeconds` (60) -- so an async job submitted
without a timeout was killed at the very ceiling it was meant to escape. Now an async job with no `options.timeout`
gets `mcp.script.max-async-execution-time-seconds` (default 1800); an explicit timeout still wins on both paths.
`action=groovy` is excluded: it always runs in-process and never goes async. The tool description no longer says
`options.timeout` "cannot extend" anything -- it says what bounds an async job. `ExecuteServiceAsyncTimeoutSpec`
AT-1..3 through the real route (`@SpringBootTest`, `handleToolCall`), asserting the job's final registry status:
AT-1 red first (`timeoutSec` 2, job killed), AT-2 control green throughout, AT-3 mutation-checked (strip the timeout
sentence -> AT-3 alone red, file restored to the same hash).

**multi_replace's "missing oldText" refusal says what it actually received (chain 3a03369a).** Three states --
key absent, value null, value `''` -- collapsed to one message under Groovy truth, with a 0-based index, so a refusal
reported for a payload remembered as carrying oldText could not be explained. Phase A now reports which state,
echoes the entry's received keys, and adds a 1-based ordinal: `Entry 1 (#2 of 2): missing oldText -- value is
empty; received keys [oldText, newText]`. The 0-based index stays, so existing assertions hold.
`MultiReplaceValidatorSpec` MR-ECHO-1..3, red first. Suite 552/0.

## 0.9.70 — the stdio JVM is sized

Memory flags for the FS stdio JVM (2026-10-06, obs 11942). The MCPB manifest args gain `-Xms64m -Xmx1g -XX:G1PeriodicGCInterval=60000 -XX:+ExitOnOutOfMemoryError`. Claude Desktop starts every extension twice, and with no sizing each JVM took this 128 GB host's defaults (2 GB initial, 30 GB max heap) and returned nothing while idle; FS heap in use measured 270-365 MB. The FS companion takes the same flags from `mcp-http-servers.json` (`jvmArgs`, placed before `-jar` since 0.9.31). No production code changed. The census of every CS/AW/FS process is in CS 1.1.53 `claim_status`, not here: CS owns the claims, the telemetry and the process reports it joins.


## 0.9.71 — a forced stop kills the listener, not its clients

`server_lifecycle stop force=true` falls back to `killByPort`, which took every `netstat -ano` line containing `:<port> ` that was LISTENING **or ESTABLISHED**, without asking which column the port was in. On 2026-10-07 15:21:18 a forced stop of the AW companion (:8084) destroyed the companion AND a CS stdio JVM that merely held a client connection to 8084; Desktop showed "mcp-groovy-context-server: Server disconnected". `killByPort` now targets only TCP rows in state LISTENING whose LOCAL address (column 2) ends in `:<port>`, and refuses this process's own PID and any PID whose command line runs `-Dspring.profiles.active=stdio` (read through `Win32_Process`, since `ProcessHandle` has no arguments on Windows). netstat, the command-line lookup and the destroyer are package-scope seams. `ServerLifecycleKillByPortSpec` KP-1..3 with a canned netstat (a listener, a client of the port, a server whose foreign address is the port, a `:80840` prefix trap, a UDP row): red first on the old predicate (`[59956, 45296, 33333]`), and three mutation checks caught — restoring the old predicate, dropping the stdio guard, dropping the own-PID guard. Suite 555/0.

## [0.9.72]

agent-orchestration WP6 S3 (BUILD BRIEF 8D.5). The retired llm-orchestrator (decision 310; registry row deleted 2026-10-08) is no longer offered: `server_lifecycle` name text now reads filesystem|context|agentic-workflow|ms-graph, the stop-order comment drops it, and USAGE.md lists the same four. Spec FsToolAuditDefectsSpec S3 asserts the served text, positive and negative halves.

## [0.9.73]

**An `execute` can no longer wedge the stdio server** (chain bacfc195, critical; local-model-reliability WP-FS, ARC-STATE C3a). On 2026-10-08 13:52 a synchronous `execute` of `gradlew packageMcpbThin` held FS for 494 s. Gradle finished in 11 s, but the daemon it started inherited the PowerShell output pipe; `runAndCapture` then joined the stdout reader for the whole remaining budget AND THEN the stderr reader for the whole budget again (11 + 289 + 194 s) -- so `options.timeout=300` bounded none of it -- all on the stdio main thread, where every later request sat unread while the heartbeat said "client has sent nothing". The bridge reported the device unresponsive; the PC was fine. Killing the orphan daemon released it: the stuck call returned and the two queued calls answered in 28 ms and 5 ms.
- `ProcessWaits` (new): the child and its readers share ONE deadline; after the child exits the readers get 5 s to drain, then FS stops waiting and says `stream_note: output still held open by a process the command started (e.g. a Gradle daemon) ...`. Held open is not a failed read: success follows the exit code. On timeout the whole process tree is killed, descendants first. Used by `execute` (`runAndCapture`) AND `tools` (`runToolRaw`), which had the same sequential joins; `job_cancel` kills the tree too.
- A synchronous `execute` runs as a job and the stdio thread waits at most `mcp.script.sync-wait-seconds` (45 s, under the ~60 s bridge deadline); still running then, it answers `async:true, moved_to_background:true, jobId` and the work carries on. A call whose timeout is within the window runs inline. `ExecuteJob.result` holds what the work returned; the temp script is deleted by the job once handed off, never under a running command.
- The heartbeat names the request in flight (`busy: req#N tools/call/execute for Ns -- requests behind it are not read until it returns`) instead of "client has sent nothing"; `StdioMcpServer` marks begin/end around dispatch.
- Practice 268 (2026-04-04, "never 2>&1 with Gradle ... pipe buffer deadlock") described this symptom with the wrong mechanism; the cause is handle inheritance by the daemon, now handled by FS rather than by caller discipline.
Specs red first: `ExecuteServiceWedgeSpec` WEDGE-1 (held pipe: 29.4 s before, under 12 s after), WEDGE-2 (a ping under cmd survived the timeout before), WEDGE-3 (a 7 s call blocked 7 s before; answered with a job inside the 2 s window after), WEDGE-4 (heartbeat), WEDGE-5 CONTROL (a quick call still answers inline). Mutations caught: drain -> full deadline (WEDGE-1 only); descendants not killed (WEDGE-2 only); sync window disabled (WEDGE-3 only); heartbeat ignores the in-flight request (WEDGE-4 only). AW book ch11 edited in place.

## [0.9.74]

**A cancelled async job stays `cancelled`.** Found by the C4 blind graders (local-model-reliability arc, 2026-10-08) when a path-only local reviewer said `ExecuteJobRegistry` had no defects; checked against the file. `submit()`'s catch set `status = 'failed'` unconditionally, while `cancel()` sets `cancelled` and then kills the process tree -- which is exactly what makes the work throw (stream closed, interrupted). The catch then overwrote the cancel, so `job_status` reported a job the caller had cancelled as failed. The success path already guarded on `status == 'running'`; the catch now does the same. `ExecuteJobRegistryCancelSpec` JC-1 (cancel, then the work throws: stays cancelled) red first on 0.9.73; JC-2 (a throw with no cancel is still failed, error recorded). Mutation (drop the guard) turns JC-1 red.

## [0.9.75]

**`patch` and `multi_replace` keep a top-level `expectedHash` when `replacements` is also at top level.** Found by the C5 review-sample blind graders (local-model-reliability arc, 2026-10-08) in a file a local reviewer had passed; checked against the file. `promoteTopLevelParams` promoted a top-level `expectedHash` into `merged`, then the patch/multi_replace branch re-seeded `merged` from `options` to promote top-level `replacements`, dropping the hash -- the call was refused "options.expectedHash required" although the caller had sent one. `replace` got exactly this fix as CT-EH-1 (seed from `merged ?: options`); the other two never did. `TopLevelReplacementsHashSpec` TLH-1 (multi_replace) and TLH-2 (patch) red first on 0.9.74 with that refusal; TLH-3 confirms the promoted hash is still enforced (a stale one is refused, file unchanged). Mutation (seed from `options` again) turns TLH-1/2 red. Suite 566/0.

## [0.9.76]

**stdio error responses echo the request id as the client sent it** (local-model-reliability C5, decision 328 item 3). Found by the C5 review-holdout blind graders in `JsonRpcWriter`, which two local reviewers had passed; checked against the code.

`StdioMcpServer` passed `requestId as String` to `JsonRpcWriter.sendError`, and the writer turned any all-digit string back into a number. That compensated for numeric ids, but it also meant a client's STRING id `"123"` came back as the NUMBER 123, which a client keyed on `"123"` never matches. Now:
- `handleError` takes the id exactly as sent (`request?.id`) and the writer no longer coerces;
- a request that cannot be parsed is answered with `"id": null` (it was the synthetic telemetry label `unknown-<n>`). The error writer keeps null members (`errorMapper`), because JSON-RPC requires the id member and `NON_NULL` dropped it;
- the serialization fallback quotes a string id, where unquoted it was invalid JSON;
- the telemetry label uses `!= null`, so id 0 is not "unknown".

`StdioErrorIdSpec` drives the real `run()` loop:
- EI-1 (string "123" stays a string) and EI-3 (parse error answers null) were red first on 0.9.75.
- EI-2: number and non-numeric string ids.
- EI-4: id 0. It was added with the fix, so it is guarded by the `wireId` change, not shown red. A mutation of the `?:` line survives, because that line now only labels telemetry.
- Mutations caught: coercion back in turns EI-1 red; the synthetic id back on parse errors turns EI-3 red.

Also checked from the same grading, NOT changed: `McpController`'s global response cap is computed only inside `if (telemetryService != null)`, so it never fires without telemetry. This is latent, because the live server has telemetry.

## [0.9.77]

**The global response cap applies whether or not telemetry is wired** (Will 2026-10-08 19:32: "fix the known issues"). Found by the C5 review-sample graders, checked against the code. `McpController` computed `charCount` only inside `if (telemetryService != null)`. With no telemetry bean (absent whenever `-Dmcp.usage.db-path` is missing, practice #380), the 64,000-char backstop compared against 0 and never fired. The response is now measured first, independently of telemetry. `ResponseCapWithoutTelemetrySpec`: RC-1 (no telemetry, over the cap, so the backstop error) was red first with the oversize response passed through. RC-2: under the cap passes unchanged. Mutation (measure only with telemetry) turns RC-1 red.


## [0.9.78]

**A ninth tool, `worktree`: a private copy of a repository for a local coding agent** (agents-working-together WP3; Will 2026-10-09 12:52: have FS do the file work rather than AW writing in a worktree itself). AW 1.30.73's code harness is the caller.

- `WorktreeService`, actions `create | read | edit | diff | hashes | apply | remove`. A worktree is `git worktree add --detach` under one root outside the repositories (`WorktreeRoots`, `mcp.filesystem.worktree-root`). `create` copies the named spec files in from the main working tree and returns their hashes, so the caller can prove later that the spec it was judged by is the one it was given.
- `edit` is FS's own replace (`FileReplaceService.doReplace`): one match exactly, hash check, structural guard, line-ending policy. The expected hash is computed here from the bytes about to be replaced; the caller is a model and holds none. Refusals are returned as data (`WORKTREE_FIND_NOT_FOUND`, `FIND_AMBIGUOUS`, `FIND_REQUIRED`, `EDIT_REFUSED`); a path that leaves the worktree is a tool error.
- `apply` is the only action that writes to a real repository. It is a guarded copy, not a patch: a file is copied only if the main tree's copy is still what the worktree started from, every file is checked before any is written (`WORKTREE_APPLY_CONFLICT`), and each written file gets the after-write step. It does not commit.
- `FileWriteService.afterWrite` is that step, extracted (structure cache, registry upsert, ontology re-index) so `apply` runs the same one a write does.
- Three mechanisms stand down for paths under the worktree root, and only there: the ontology re-index (a copy would become a second node for the same class), ONTOLOGY-GATE (it decides on the file stem, so a read of the copy would be refused for want of a locate on the original) and PLAN-GATE (a worktree has a `.git`, so every file in it reads as a planned artefact).

`WorktreeServiceSpec` WT-1..11 runs against a real temporary git repository. WT-9, WT-10 and WT-11 each carry a control outside the root. The specs were written with the code, not before it; the mutation checks below are the evidence that they bite. Tool surface: manifest list, `ToolSurfaceContractSpec`, `McpControllerSmokeSpec` (nine tools).

Mutation checks (`mutation-check` flow, each restored), all caught:
- the re-index exemption in `afterWrite` removed: WT-9 red;
- the PLAN-GATE exemption removed in `checkWrite`, and separately in `checkExecute`: WT-10 red both times;
- the ONTOLOGY-GATE exemption removed: WT-11 red;
- `inside()` returning the path whether or not it is in the worktree: WT-2 and WT-4 red;
- the main-tree hash comparison in `apply` removed: WT-7b red.

Suite 587: 586 green in the release run. `ExecuteServiceAsyncSpec` FS-EXEC-2c (job_cancel kills the process) failed in two of three full runs (the last with the AW suite running beside it) and passed in the third and alone (5/5): a process-kill timing check, not touched by this release. It is intermittent under load and is not fixed here.


## [0.9.79]

**`worktree apply` forgives a difference in line endings, and only that.** Found on the first change a local model got past the judge (AW task 5d3f1edc, qwen3.8:27b, `WorktreeRoots.nameOf`, 2026-10-09): `apply` refused it `WORKTREE_APPLY_CONFLICT` although nobody had touched the file. `core.autocrlf=true` on this machine, so git checked the worktree out CRLF, while the main tree's copy -- written by FS, whose policy for source files is LF -- held LF. `apply` compared the hash of the worktree's starting bytes with the main tree's bytes: same text, different bytes, a conflict for every source file FS had ever written. The 0.9.78 brief said line endings never come into the comparison; they did. `sameText` now accepts the main tree's copy if its bytes, or its bytes with the line endings the other way, hash to what the worktree started from. A change in the text is a conflict as before.

`WorktreeServiceSpec` WT-7c (only the line endings differ: applied) and WT-7d (line endings differ and the text changed: conflict, nothing written). WT-7 passed on 0.9.78 because the test's temporary repository has no autocrlf. Not red first -- the live refusal was the red; the mutation (the byte comparison back) turns WT-7c red.

Not in this release: `WorktreeRoots.nameOf(path)` itself. The passed change waits in its worktree until 0.9.79 is installed and `apply` can take it; it and `WorktreeRootsNameSpec` (written by Claude, the judge) are committed then, and ship with the next FS build. Until that commit the FS suite is red on that spec's 14 cases, on purpose.


## [0.9.80] (2026-10-12) -- stabilisation round 1

From `claude-sync/briefs/agents-working-together/BUILD-BRIEF-2026-10-12-stabilisation-round-1.md` (decisions D1-D8, CS decision 348). Ships with CS 1.1.68 and AW 1.30.78.

- **PLAN-GATE says which rung it is** (SB-3; chains f2e7f616, ebbe59f1). `PlanGateGuard.refusal` printed "first mutating call ... The corpus already holds this for it:" for every refusal, and CS sent the second ask with no practices -- a list-less refusal, nothing to ack, a full resend. Now: `ack-required` -> "PLAN-GATE (second ask) on X ... may not have reached you"; `refired` -> "PLAN-GATE (shown again)"; a refusal naming no practice is never shown (passed, counted in `emptyRefusals`). PGG-15..17; three older fixtures given a practice (a CS fire always names one).
- **A restarted FS process says so** (SB-1; chain d45c51cf). After a Claude Desktop stealth update relaunched every stdio child (2026-10-11 16:24 local), the new FS served unbound with no word of what it replaced. `McpController.restartNotice` asks CS once (`ContextServerClient.claimPredecessor`, `context_lifecycle action=claim_predecessor`), stdio only, and the unbound warning carries `restart_notice` naming the session to claim. RN-1..RN-4 in `FsUnboundLoudnessSpec`.
- **Every FS call names who it is for** (SB-2). `ContextServerClient.applyCaller`: claimed -> `X-Mcp-Caller-Session`; unclaimed -> `X-Mcp-Actor: system:fs-unclaimed`. An unbound FS call's own telemetry row is `system:fs-unclaimed`, not `unknown`. `CsCallerHeaderSpec`; `FsCallerSessionSpec` CS-2/CS-5 and `HttpCallerSessionSpec` HC-2 updated from the old rule.
- **`multi_grep` refuses a directory by name** (S6 item 1, obs 12291): `MULTI_GREP_DIRECTORY`, pointing at `file_search action=content`, instead of a success with `totalMatches 0`. `MultiGrepDirectorySpec` MG-1/2.
- **`WorktreeRoots.nameOf(path)`** -- which worktree a path belongs to (the directory name directly under the worktree root, in the caller's case), or null. Not yet called by anything; it is for tagging telemetry rows by worktree. `WorktreeRootsNameSpec` (14 cases) was written by Claude as the judge. The method was written by qwen3.8:27b in AW's code harness (task 5d3f1edc, 2026-10-09): four edits, each judged, 14/14 on the last; read by Claude; applied with `worktree apply` on 0.9.79. It is the first change to reach a repository that way.

Every new case red first except RN-1..4 (written after the code; a mutation check stands in). Mutations caught: second-ask wording -> PGG-15; stdio test -> RN-3; directory guard -> MG-1. Full suite 613/0 before the S6 change. AW book ch10 (FS part) edited in place.

**`WorktreeRoots.nameOf(path)`** -- which worktree a path belongs to (the directory name directly under the worktree root, in the caller's case), or null. Not yet called by anything; it is for tagging telemetry rows by worktree. `WorktreeRootsNameSpec` (14 cases) was written by Claude as the judge. The method was written by qwen3.8:27b in AW's code harness (task 5d3f1edc, 2026-10-09): four edits, each judged, 14/14 on the last; read by Claude; applied with `worktree apply` on 0.9.79. It is the first change to reach a repository that way. Ships with the next FS build.

## [0.9.81] (2026-10-12) -- stabilisation round 2

- **A PLAN-GATE fail-open is reported** (R2-2; chain e05a071a). On 2026-10-12 CS recorded a fire that FS let through on a slow answer, and nothing showed it. `PlanGateGuard.reportAsk`: every ask that reaches for CS is sent to CS telemetry as `tool_name plan_gate`, `action` = the gated tool, outcome `plan_gate_answered` or `plan_gate_unavailable`, with `duration_ms`; no claimed session -> nothing written. The 1500 ms timeout is unchanged until the latency is measured. `PlanGateFailOpenSpec` PGF-1..6. Needs CS 1.1.70 for the `duration_ms` column.

Red first; mutation caught (eb34ef92, 4/6). AW book ch11 (FS part, PLAN-GATE) edited in place.

## [0.9.82] (2026-10-12) -- stabilisation round 3

- **Tool-description alignment hashes prose only** (R3-3; Will 2026-10-12). `ToolDescriptionRegistry.prose` / `alignHash12` strip a trailing generated "Registered actions:" line and trailing whitespace before hashing; `servedHashes` reports it. Same algorithm and GOLDEN value (`83b0094c7df4`) as CS 1.1.71 and AW 1.30.80 -- ship together. `ToolDescriptionProseHashSpec` TDP-1..3.

Red first; mutation (servedHashes hashing full text) caught by TDP-3 only.


## [0.9.83] (2026-10-12) -- stabilisation round 3b

- **A passed empty PLAN-GATE refusal is reported as one** (chain fd3f3867). SB-3 (0.9.80) already lets a refusal that names no practice through, but CS telemetry recorded it as `plan_gate_answered` and only an in-process `AtomicInteger` knew -- so a fire CS recorded and FS passed could not be reconciled. `PlanGateGuard.ask` now reports outcome `plan_gate_empty_refusal` for it. `PlanGateGuardSpec` PGG-18 (red on 0.9.82: one `plan_gate_answered` row too many), PGG-19 pins the ordinary `plan_gate_answered`. CS has recorded no refusal with empty ids since 2026-10-05, so this should stay at zero; now it can be seen if it does not.



## [0.9.84] (2026-10-12) -- stabilisation round 4

- **`multi_replace` judges a boundary overlap by where each entry matched** (chain 60dcb53a). RCA-2b compared the entry strings, so two entries hundreds of lines apart whose texts shared a seam word were refused (live: AW ch14, 39 entries, `... A local agent` / `agents are judged by`). Every entry has already matched exactly once, so a real overlap is two matched regions that intersect (`origStart`/`origEnd`); the string comparison survives only as the fail-closed fallback for a pair whose position is unknown. `MultiReplaceValidatorSpec` CT-MR-VAL-4 (red with the live message); CT-4 and CT-MR-VAL-2, genuine intersections, stay refused.

Mutations: disjoint pairs falling through to the string check -> VAL-4 only; intersection never true -> VAL-2 only; both restored by hash. MultiReplace* 15/0, FileContractSpec 85/0.


## [0.9.85] (2026-10-12) -- R5c: PLAN-GATE waits two seconds

- **`ContextServerClient.PLAN_GATE_READ_TIMEOUT_MS` = 2000** (decision 356, Will 2026-10-12; was a bare 1500). R2-2 (0.9.81) said to measure before touching it, and the measurement came in: 26 of 138 plan-gate asks in 7 days hit 1,500 ms and failed open, a first ask taking 1.0-1.8 s on the live store. CS 1.1.77 removes most of that cost on its side; the longer wait is the margin. A gate that cannot answer still fails open -- CS is never a dependency. `PlanGateTimeoutSpec` through a real HTTP stub: PGT-1 a 1.7 s answer is answered (red on 0.9.84: `null`), PGT-2 CONTROL a 2.6 s answer still fails open inside 2.5 s. `*PlanGate*` 35/0. AW book ch11 (FS part, PLAN-GATE) edited in place.


## [0.9.86] (2026-10-13) -- WP4 slice B: worktree spec files from a commit

- **`worktree action=create specRef=<commit>`** (decision 357). Each `specFiles` entry is written from `git show <specRef>:<path>` -- bytes, through `gitShowBytes`, not the charset-dependent text helper -- instead of copied from the main tree. Every one is checked with `git cat-file -e <specRef>:<path>` BEFORE the worktree is made, so a bad ref or path leaves nothing behind. Without `specRef`: unchanged. This is how an old fix becomes a gold case for AW 1.30.82's harness evals: code at the fix's parent (`baseRef`), the fix's own spec as the judge, when the spec at HEAD has grown cases the old code cannot meet. `WorktreeSpecRefSpec` WR-1 (red first: the copied spec was the main tree's), WR-2 (absent at the ref -> refused, no directory), WR-3 CONTROL (no specRef = main tree), WR-4 (remove of a worktree holding a path past MAX_PATH succeeds -- already true through `remove`'s delete fallback; only a raw `git worktree remove` fails, so no change). Mutation: specRef ignored -> WR-1 only. `*Worktree*` 35/0. Schema and USAGE.md.


## [0.9.87] (2026-10-13) -- worktree outline

- **`worktree action=outline(worktree, file)`** (decision 358, Will 2026-10-13). Where things are in a file without reading it: classes, methods and constructors with their start and end lines, from the same `AstStructureScanner` `file_read structure` uses (regex fallback for Java/Kotlin, no entries for a file with no code structure), at most 150 entries with `cut` reported. Same path rules and refusals as `read` (`WORKTREE_READ_REFUSED` outside the worktree or for a missing file). Why: the first harness eval (AW run d0dbe851) failed two of three cases with zero edits -- a local coder spent all 12 steps paging lines 1-200 of a 1,588- and a 552-line file; AW 1.30.84 now gives it an outline of each target on its first step, and AW does no file work, so FS answers it. `WorktreeOutlineSpec` WO-1..3 (red first: `Unknown worktree action: 'outline'`; WO-3 CONTROL). `Worktree*` 38/0.

## [0.9.88] (2026-10-13) -- a deletion is not a truncated rewrite

- `DestructiveChangeGuard.check(..., fileLength)`: a removal under half the file (`SMALL_SHARE = 0.50`) is allowed.
  `replace` now checks after the load so the length is known; `multi_replace` and `patch` pass theirs. The patcher
  agent (task 98c53eda) was refused twice for deleting one dead method.
- Specs: DestructiveChangeGuardSpec CT-DR-8..11, mutation-checked (8..10 red without the share rule; 11 stays refused).

## [0.9.89] (2026-10-14) -- two specs in one run; a refusal that says what it measured (learning-loop-follow-through)

- **T3** `GradleArgs.launcherSafe` (obs 12593): a `--tests` value holding several patterns, separated by spaces or commas
  (which a gradle filter never contains), becomes one `--tests=` per pattern; an already-folded `--tests=A,B` too. So
  `gradle-test-summary tests="*A* *B*"` runs both specs in one gradle call, where it used to need two runs.
- **T2** `DestructiveChangeGuard`: the five-argument `check` (file length unknown) is removed -- no production caller
  used it -- and the refusal states the measured share (`removes 75% of the file`) instead of "removes at least half
  the file" on every path, including the one that had not measured the file.
- Specs: GradleArgsSpec GA-4/GA-5 (GA-5's first line the CONTROL); DestructiveChangeGuardSpec CT-DR-12/13. All red
  first on 0.9.88. Mutation (no split) turned GA-4/GA-5 red alone.

## [0.9.90] (2026-10-14) -- test JVMs stop writing into claude-sync/logs (learning-loop-verdict)

- Found by AW 1.30.91's new app-error scan: 29 of the FS per-pid logs in `claude-sync/logs` were gradle test JVMs
  (`[Test worker]`, "Starting ...Spec"), because `logback-spring.xml` attaches the FILE appender in every profile.
  The specs' deliberate failures read as live incidents: SecurityService 57, FileLifecycleService 40,
  ServerLifecycleService 16, most of FileReadService 45. CS and AW tests write none.
- New `src/test/resources/logback-test.xml` (console only). Spring Boot loads it ahead of `logback-spring.xml` in a
  test JVM; production logging is unchanged.
- Spec: `TestLogTargetSpec` LT-1 (boots a Spring context; no file appender under claude-sync/logs, root still has
  an appender). Red without the file (`mcp-filesystem-11344.log` attached), green with it.
- Data: the 29 existing test-JVM logs moved to `claude-sync/logs/test-jvm-archive/` (not deleted), out of the glob.

## [0.9.91] (2026-10-14) -- a refusal of the caller's input is a WARN, not an ERROR

- Found by AW's app-error scan: FileReadService, FileSearchService and FileLifecycleService logged every exception
  from a catch-all at ERROR, so "Path is not a file", "Path is not a directory" and "Source not found" -- the tool
  correctly refusing a bad request -- read as server faults and became incidents.
- `IllegalArgumentException` (and in file_lifecycle `FileNotFoundException`) now logs `<tool> refused: ...` at WARN
  and returns the same tool error; ERROR is kept for everything else.
- `AbstractFileService.isPathAllowed`: a null or blank path is a plain `false` (it used to surface as
  `Error checking path allowed: null` at ERROR); an unexpected failure now names its exception class.
- Spec: `CallerRefusalLogLevelSpec` CR-1..CR-4, red first on 0.9.90 (the live ERROR lines); mutation (CR-1's WARN back
  to ERROR) -> CR-1 red.

## [0.9.92]
Async jobs report their lifecycle to AW (BUILD-BRIEF-2026-10-14-progress-and-aw-fixes, P3). ExecuteJobRegistry tells a JobEventSink when a job starts and, exactly once, when it ends (a cancel and the work's own failure cannot both report). AwJobEventClient posts it to AW flow_management action=record_job_event on the companion (:8084/mcp, mcp.agentic-workflow.url) with this process's claimed session, exit code, duration and the last ten output lines, from one daemon thread, short timeouts, fail-open: a job never fails or waits because AW is unreachable. Claude reads it with AW action=progress instead of polling job_status per job. Specs JE-1..3, AJ-1..2; mutation-checked (once-guard).

## [0.9.93]
Fix: async job events never reached AW (found in live verification of 0.9.92, obs 12722). The AW companion speaks Streamable HTTP -- `initialize` issues an `Mcp-Session-Id` and any other call without a known one is answered 400 -- and AwJobEventClient posted bare tools/call, so every event was refused and, being fail-open, silently dropped. It now opens a session on first use, reuses it, and on a 400 (companion restarted, session forgotten) opens a fresh one once and retries. The 0.9.92 spec's stand-in accepted any request; ExecuteJobEventsSpec's stand-in now enforces sessions exactly as HttpMcpController does. Specs AJ-1 (one handshake, session reused), AJ-3 (companion restart) red on 0.9.92, green here; mutation-checked.

## [0.9.94]
An async job is summarised by what it runs. Its command summary (job_list, and AW progress) was the shell's argv -- "powershell -NoProfile ... -File ...\mcp-ps-9602718752786609684.ps1", which names a temp file and nothing about the work (measured live 2026-10-14). ExecuteService.jobSummary now uses the script's first non-blank line, with "(+N lines)" for the rest, clipped to 120 characters; the argv remains the fallback with no script file. Both submit paths (async and moved-to-background) use it. Specs JS-1..4; mutation-checked.


## [0.9.95]
A gradle test run reports from inside (HANDOFF-2026-10-14-live-step-progress G1). gradle-test-summary's run-gradle node is one synchronous tools call, so AW progress read "run-gradle, 0/3" for the whole suite. POST /mcp now reads X-Aw-Run / X-Aw-Node (AW 1.30.95) into AwCallContext for that request only, cleared in finally like the caller session. tools action=gradle for test/build/check made for an AW node adds an init script (GradleProgress.INIT_SCRIPT, written once per process) that prints one ##AWTEST marker per finished test -- no repo's build.gradle is touched; counting JUnit XML would show nothing, since gradle writes it at the end of the task. runToolRaw offers every stdout line to a listener, past the 50k capture cap. GradleProgress counts run/failed and the current spec class and posts record_node_progress through AwJobEventClient (new sendAction/nodeProgress, same fail-open single sender thread): at once for the first test, then at most every 5 s, then at the end. Specs GP-1..3, TG-1..4, HC-3 red on 0.9.94, green here; mutation-checked (listener past the cap, route header, throttle).


## [0.9.96]
Progress markers stay out of the build's output. 0.9.95 captured the `##AWTEST|result|class|test name` lines its init script prints into the gradle call's stdout, so they reached gradle-test-summary: its compile-failure check matched `compileGroovy` inside a test NAME (ToolsGradleProgressSpec TG-1) and an 11/11 green run read COMPILE_FAILED (run dd9cc919, 2026-10-14), and a full suite would have added ~1,600 lines to the node's output. runToolRaw still hands every line to the progress listener, then skips marker lines before capture. TG-5 (marker heard, not captured; build lines kept as control) red under mutation, 1/9. gradle-test-summary 1.11 also drops marker lines, for any FS that still returns them.


## [0.9.97]
Everything FS runs for a session is visible while it runs (HANDOFF-2026-10-15 D1, G2, G4; agreed with Will 2026-10-15 12:03). D1: the test Spring context never set `mcp.agentic-workflow.url`, so AwJobEventClient took its default (live AW :8084) and every FS suite on 2026-10-14 posted fsjob:* record_job_event rows with sessionId null into the live AW database (15:36-16:39Z, short-lived test owner keys). Test application.yml now points it at 127.0.0.1:1, as 0.9.61 did for CS; TestsNeverReachLiveAwSpec TNA-1 asserts the injected value (red before, green after); a full suite after the fix added 0 fsjob rows. (The four llm-classify runs seen at the same moment were the live AW classifying chains the chat had just opened, not the tests -- obs 12751.) G2: a job is filed under whoever started it. AwCallContext also carries the declared caller session (X-Mcp-Caller-Session), set by McpController with X-Aw-Run / X-Aw-Node; ExecuteJobRegistry.submit captures callerSession / awRun / awNode on the request thread, and AwJobEventClient sends job.callerSession ahead of this process's claim -- the FS companion a flow calls holds none, so flow-started jobs reached AW with sessionId null and never appeared in progress. Live output: ExecuteJob keeps lineCount and lastLine as output is appended; a heartbeat (every 5 s, heartbeatMs seam) re-reports a running job as 'running' with lines / lastLine only when its output has grown, never after the finish (tick and finish share the job monitor, the finish is recorded first). Since 0.9.73 every long synchronous execute already runs as a job, so this covers async jobs, long sync calls and execute from flow nodes; a job made for an AW node also posts the same detail as that node's record_node_progress. G4 gradle: every gradle task list made for an AW node now gets the init script (0.9.95 limited it to test/build/check), which also prints ##AWTASKS|<graph size> and ##AWTASK|<path> as each task starts; GradleProgress reports '<detail>: tasks' (done = tasks started, total = graph size, current = task path) until the first test, then test counts as before. Up-to-date tasks run no action and are not counted, so done can stop below total. A project with org.gradle.configuration-cache=true gets no init script (its closures are not cache-safe) and shows node age only. GradleProgress.isMarker keeps all three markers out of captured output. Specs: ExecuteJobVisibilitySpec JV-1..5 (asserted on what a strict stand-in AW accepted), HttpCallerSessionSpec HC-3 (session on the real POST /mcp route), GradleProgressSpec GP-3..6, ToolsGradleProgressSpec TG-1 (rewritten: it pinned the old test-only rule), TG-6, TG-7. Init script proven on Gradle 9.3 (AW repo: ##AWTASKS|2, ##AWTASK|:help, ##AWTASK|:processResources; the one deprecation warning is pre-existing, 1 with and 1 without the script).


## [0.9.98]
A job says when its events are not reaching AW (Will 2026-10-15: make it visible). Found live: an install killed the AW companion at 13:15 and for 11 minutes every job event was refused (logged at DEBUG only) while AW progress read quiet:true over a running build. AwJobEventClient counts posts refused since the last one AW accepted (connection refused, or a non-200 after the session retry) and exposes them through JobEventSink.health() (a default method, null while events get through): reachable:false, since, dropped, lastError, and a note that flow_management progress cannot see this work but job_status can. ExecuteJobRegistry.statusOf(job) adds it as aw_events, and job_status, job_output, job_cancel, job_list and the async-submit answer all carry it; the first accepted post clears it. Specs ExecuteJobVisibilitySpec JV-6 (refused posts counted and named, cleared on the first accepted post) and JV-7 (job_status through ExecuteService carries aw_events only while unhealthy); both red under mutation. With AW 1.30.100, which warns AW_COMPANION_DOWN in progress.

## v0.9.99 (2026-10-15)

optimised-learning Release 1, FS half (design `claude-sync/briefs/optimised-learning/DESIGN-2026-10-15-optimised-learning.md`,
decisions 372-374). WS1-D: catch the execute and file_write caller mistakes before anything runs.

**`ScriptLint`**, called in `ExecuteService` next to `validateScript` and BEFORE PLAN-GATE (a script that cannot do what
was meant costs no gate):
- REFUSED `SLEEP_REFUSED` when the first statement waits (sleep N, Start-Sleep, timeout /t, ping -n) -- a wait is a bridge
  call that dies at ~60 s; waiting is one flow_management action=progress, or send_later.
- REFUSED `EXECUTE_ACTION_MISMATCH` when action=python is given one line of shell (`python x.py`): action=python runs the
  script AS Python source, so it could only ever fail with no output (2026-10-15, spec census).
- WARNED: a stray % under action=cmd (git log --format=%h); gradle -q with test (hides per-test FAILED lines). The warning
  rides on the response as ONE extra content element (`{"lint_warnings":[...]}`); the run's own payload is untouched.
This mechanises the first line of Rule2c lesson #3556.

**`PLACEHOLDER_HASH`.** An `expectedHash` that is not a file_content_hash at all (`<hash>`, `PLACEHOLDER`) is refused by name
rather than as a mismatch -- it means the file was never read, not that it changed (brief C9: two such calls on 2026-10-15).

**`error_code` sent to CS.** `McpController.errorCodeOf` names an FS refusal (SLEEP_REFUSED, PLAN_GATE, HASH_MISMATCH,
BLOCKED_ONTOLOGY_GATE, ...) and sends it as `telemetry.error_code`, which CS 1.1.92 writes to `tool_call_telemetry.error_code`.
`outcome` is unchanged.

New cases were added to the specs that already own each area (`ExecuteServiceDispatchSpec` FS-EXEC-OL-1/2,
`WriteContextSpec` CT-HASH-PH, `TelemetryOutcomeSpec` CT-OL-1/2) plus `ScriptLintSpec` for the new class.
Mutations caught by exactly the named cases.

## [0.9.100] -- optimised-learning Release 2 (WS2 triggered lessons)

**Added: triggered lessons on FS calls.** `FsTriggerCache` fetches FS's `practice_triggers` rows from CS
(`context_lifecycle action=trigger_rows server=fs`, via the new `ContextServerClient.lifecycleCall`) and matches every
tool call locally. On a match new to this session the response gains ONE extra content element `{"lesson":{...}}` --
after telemetry and the global backstop, so it never inflates the measured size -- and the show is reported to CS
(`record_trigger_show`) on a daemon thread. CS is never a dependency of an FS call (#377): only the first load is
inline (1.5 s read, else empty); later refreshes run in the background. Spec `FsTriggerSpec` FT-1..4.

## [0.9.101] -- optimised-learning WS10-C (faster suite; tests never reach the live environment)

**X58 -- FS test runs no longer touch the live claude-sync or start companions (chain dd40c060, critical).** Found on
2026-10-16 by the new live-port tripwire. The test Spring context never set `MCP_CONTEXT_STORAGE_PATH`, so
`ServerLifecycleService` took DERIVE = `user.home/claude-sync`: it read the REAL `mcp-http-servers.json`, auto-started
a real agentic-workflow companion from the INSTALLED extension jar at every context boot (it lost 8084 to the live
companion and exited) and rewrote the LIVE `mcp-http-servers-runtime.json` with the test worker as its stdioPid. Every
FS test run had done this. The test `application.yml` now points `MCP_CONTEXT_STORAGE_PATH` at a build-output fixture
(`build/resources/test/test-claude-sync`, one lazy dead-port entry, no auto-start companion, no extension lookup).
New `TestsNeverReachLiveClaudeSyncSpec` TNS-1..3 asserts on the injected path, the config read and that boot started
no process. Verified: the live runtime file's timestamp did not move across the full suite.

**Live-port tripwire (decision 377).** `support/LivePortTripwire` is installed as the test JVM's default
`ProxySelector` by a global Spock extension (`META-INF/services/...IGlobalExtension`); HttpURLConnection, OkHttp,
java.net.http and raw `Socket` connects consult it, so a connection to localhost on 8081-8084 is refused and recorded
and the feature that made it fails, naming the URL -- even when fail-open client code swallows the refusal.
`-Dtests.allowLive=true` for a deliberate live run. `support/TestPorts.deadPort()/deadUrl()` give specs a dynamic port.
First run: 23 failures in 16 specs; 22 were the claude-sync path above, the last was `ServerLifecycleKillByPortSpec`,
whose fake netstat named the live AW port so killByPort's post-kill probe reached the live companion -- now built on a
dynamic dead port. `LivePortTripwireSpec` LPT-1..3; mutation (no install) turns LPT-1 and LPT-3 red.

**Suite time 78.9 s -> 54.3 s** (release run: 729 tests, 0 failures; live runtime file untouched across it).
- Awaitility 4.3.0 as a test dependency (as CS and AW).
- `ExecuteService.exitDrainMs` (default `ProcessWaits.EXIT_DRAIN_MS`, 5 s; production unchanged) -- the post-exit
  reader drain, passed to `ProcessWaits.await`; WEDGE-1 proves the held-open path on 500 ms and now asserts the call
  returns within the CONFIGURED drain (mutation: drain not passed -> WEDGE-1 red only).
- `ExecuteServiceWedgeSpec` 27.4 -> 9.2 s: cleanup kills only the ping markers a feature used (was three PowerShell CIM
  queries per feature, WEDGE-4/5 included); WEDGE-2 waits for the tree kill instead of 1.5 s; WEDGE-3 `ping -n 4`.
- `ExecuteServiceAsyncSpec` 5.0 -> 3.9 s and `ExecuteServiceAsyncTimeoutSpec`: the same proofs on a ~2 s job.

## [0.9.102] -- WS10-C item 4: fast/slow test tiers (Will, 2026-10-16, decision 375)

**`tools action=gradle` runs the tier tasks.** `testFast` and `checkTiering` join the gradle allowlist, which is now
`ToolsService.GRADLE_ALLOWED` with `rejectedGradleTasks(subcommand)` (refactor, same refusals). Without it the tiers
below were unreachable through FS and so through the `gradle-test-summary` flow (1.12 adds `task=testFast`).
`ToolsGradleAllowlistSpec` TA-1..4 (red on today's allowlist for testFast/checkTiering; controls green).

**Test tiers (tests and build only), identical in CS, AW and FS.** `gradle/test-tiers.gradle`, applied from
build.gradle: `test` is unchanged -- the full suite and the release gate; `testFast` is the same JVM set-up (classpath,
system properties, JVM args, environment, includes/excludes, timeout) minus specs tagged `@spock.lang.Tag('slow')` or
`@Tag('integration')`; `checkTiering` follows every `test` run and fails the build if a spec class took >= 1 s in
that run without either tag (tags read by reflection from the compiled classes, as JUnit sees them; Spock 2.4's
`Tag.value()` is a single String). FS tags: 9 `integration` (specs that start real shells, git or javac -- the
ExecuteService, Worktree and gradle-progress specs) and 8 `slow` (>= 0.8 s in-JVM).


## [0.9.103] (2026-10-19) -- optimised-learning small defects B5, B6 (session 2026-10-19-10-39)

- **One line-ending policy for every edit (B5; Will 2026-10-19: "LF everywhere").** `multi_replace` restored CRLF
  unconditionally, while `replace` (WriteContext.toBytes) and `patch` (FilePatchService) write LF for
  `WriteUtils.LF_EXTENSIONS` -- so the same CRLF .groovy file came out differently by action. `multi_replace` now
  commits through `ctxMr.toBytes(current)` like the other two: a CRLF file of an LF extension is written LF by every
  edit, any other CRLF file keeps CRLF. `LineEndingPolicySpec` LE-1 (x3 actions) / LE-2 (x3 CRLF .bat controls):
  only LE-1 multi_replace red on 0.9.102; all green after, with the replace/patch/multi_replace contract specs (144/0).
- **A cleared tool-description refusal is logged (B6).** `ToolDescriptionRegistry.report` logged the first refused
  `record_tool_descriptions` and never the later success, so the log read as a CS still refusing after it had
  accepted (X68 item 1). It now logs `accepted after an earlier refusal` once. `ToolDescriptionReportRecoverySpec`
  TDR-2 red on 0.9.102, TDR-1/TDR-3 controls green both ways. Paired with AW 1.30.108 (same defect in AW).

## [0.9.104] (2026-10-19) -- execute action=powershell carries a failing native exit code out (X74, chain ae8b7c25)

`doPowershell` runs the script with `-File`, and PowerShell exits 0 at the end of a `-File` script unless the script
calls `exit` itself -- so a failing LAST native command was reported as exit 0. Found live: async job a3f3f163 ran
`.\gradlew.bat test --rerun -Ptests.forks=1`, gradle printed BUILD FAILED (PowerShell had split the -P argument), and
the job came back `completed exitCode=0` -- a release gate reading green for a build that ran no test. Every
powershell temp script now ends with `if (-not $? -and $LASTEXITCODE) { exit $LASTEXITCODE }`: it fires only when the
last statement failed AND a native exit code exists. An explicit `exit N` never reaches it, a succeeding last command
leaves `$?` true (the tool's "last command's exit code" contract), and a cmdlet's own non-terminating error still
reports 0 as before. `ExecutePowershellExitCodeSpec` (integration): PSX-1 (last native exit 3) and PSX-2 (a .bat
exiting 1, the gradlew shape) red on 0.9.103; PSX-3/4/5 controls (fail-then-succeed = 0, explicit exit 5, plain
cmdlet) green both ways. 54/0 across the ExecuteService specs.

## [0.9.105] (2026-10-19) -- remedies, not lessons: R3 FS half, R4 (decision 381)

Will, 2026-10-19: the learning loop's output is changes to the platform. Hand classing of 71 caller corrections showed
every class given a tool change stopped recurring and every lesson-only class recurred. Paired with CS 1.1.98.
- **R3, FS half -- no test run on an edit that did not land.** CS now refuses a gradle call (direct, or a flow's
  run-gradle node) while this session's edit to the same repo was refused by PLAN-GATE and not retried, reason
  PENDING_EDIT, with a message and no practices -- nothing to ack, only landing the edit clears it. `PlanGateGuard`
  passed every practice-less refusal (0.9.80 SB-3), which would have dropped exactly this one; it now shows a
  PENDING_EDIT refusal and still passes any other. `PendingEditRefusalSpec` PER-1 red on 0.9.104, PER-2 control.
- **R4 -- briefs and CHANGELOGs are not gated.** `ReadResponseHelper.isGateExemptProse`: a .md/.adoc under
  claude-sync/briefs, or a CHANGELOG.md, skips ONTOLOGY-GATE. It refused them six times in a week and every refusal
  was answered by an override or a locate of the same lines. Code, CLAUDE.md and asciidoc chapters stay gated.
  `ProseGateExemptionSpec` PG-1/2 red on 0.9.104, PG-3/4 controls. 41/0 with the PLAN-GATE and gate specs.

## [0.9.106] (2026-10-19) -- inputs that cannot be ignored: refuse a key the tool does not read (WP1, decisions 382/383)

The 2026-10-19 assessment found that only refusals change what Claude does under pressure; a key FS did not read was
dropped and the call answered a different question, with nothing to say so. Paired with CS 1.1.99 and AW 1.30.109.
- **UNREAD_ARG -- an unknown key is refused before dispatch.** `ArgsSchemaGuard`, called from
  `McpController.handleToolsCall` on the chat's stdio process only: after file_read's own case-fix and top-level
  promotion (0.9.46), a top-level or `options` key the tool's declared inputSchema does not have -- and no code of
  that tool reads (`EXTRA_TOP` / `EXTRA_OPTIONS`: aliases, promotion sources, transform and office plan keys) -- is
  refused with a did-you-mean, and nothing runs. Schema-derived, not a ledger of reads: file_read iterates its args
  and copies options by design, so a recording map fails open on the most-used tool; and the check is in-memory, so
  the stdio hot path gains no I/O (#260). Accepted gap: a key valid for another action of the same tool passes.
  `allowUnread=true` is the escape and is advertised on every tool schema. The companion keeps today's behaviour.
- **KNOWNHASH_ON_RANGE.** `options.knownHash` on file_read action=range is refused with the fix: the key is read
  there and turns the answer into `{unchanged:true}` instead of the lines asked for.
- `UnreadArgSchemaGuardSpec`: AG-1/2/3 red on 0.9.105; AG-4..8 controls; AG-9 re-scans each tool's source for the
  keys it reads and proves every one passes the guard (mutation-checked: dropping `headingStyle` from the file_write
  extras turned AG-9 red on exactly that key).

## [0.9.107] (2026-10-19) -- every warning becomes a refusal or goes (WP2, decision 384)

Advice on a successful response is read and then lost when work is busy; only a refusal changes the next call.
Paired with CS 1.1.100.
- **CODE_APPEND -- an append to a code file is refused** before anything is written (`FileContentWriter.doAppend`).
  It was a warning after the fact since 0.9.6. `options.suppressCodeAppendWarning=true` is the escape.
  StructuralGuardBypassSpec CT-SG-BYPASS-5 inverted.
- **NOT_CLAIMED -- an unclaimed chat process refuses a mutating call** (file_write, file_lifecycle, execute, tools,
  worktree) before dispatch; execute's job_* actions and all reads still run, and the companion is unchanged. It used
  to run the call and append unbound_warning, filing it unattributed and outside PLAN-GATE. The claim check is the
  in-memory one telemetry already made on this path (#260). `ClaimBeforeWriteSpec` CB-1 x5 red on 0.9.106, CB-2..5 controls.
- **Patch responses carry data, not advice.** `boundary_warning` (generic advice on every last-line patch; the
  duplicated-brace mistake is refused by StructuralGuard) and the "patched recently" hint (a stale patch is refused by
  expectedHash) are gone; `tail_content` and `requires_reread` stay. A failed post-write verification still answers
  `success:false` and now says the write LANDED and to re-read first.
- **Reads carry no nags.** `_sizeWarning`, `_session_read_tokens`, `_session_health`, `_session_budget_warn` and the
  ontology-first `_ontology_guard_warn`/`_hint` (which repeated a decision ONTOLOGY-GATE had already made) are gone; the
  read-token accounting stays. `getOntologyRange`, a sync CS call made on every indexed read only for that warning, is
  removed. OntologyGuardHintSpec deleted with its subject.
- `NoAdviceOnSuccessSpec` (integration): NA-1/3/4/5 red on 0.9.106 (stash A/B), NA-2 control. Full suite single fork
  780/0, checkTiering OK.


## [0.9.108] (2026-10-19) -- the brace/paren guard judges the whole file; the missing-knownHash advisory goes (chain 43e2fdb5, decision 385)

**StructuralGuard, whole-file.** Probed live on 0.9.107, the snippet guard (removed text vs new text, net counts)
had four defects: F1 a code brace swapped for one inside a string passed (raw counts matched, so the literal strip
never ran); F2 a closing brace moved ahead of its opener passed (net count only, no order); F3 a Groovy slashy regex
holding a brace was refused (no slashy support); WF-8 an edit inside a SQL text block whose snippet held no quote
was refused.

- New `CodeDelimiterScanner.profile(text, groovy)` lexes a whole file -- line/block comments, ' " ''' """ strings,
  GString `${}` with nested quotes, slashy and dollar-slashy (Groovy only), slash-as-division after an identifier,
  digit or closer -- and returns final and minimum brace/paren depth, or null when it cannot lex with confidence.
- New `StructuralGuard.checkEdit(original, updated, removed, newText, path, allow)`: refuses when the edit changes a
  final depth, or takes a depth below zero where the original did not. A file already unbalanced takes unrelated
  edits; it cannot get worse. replace, multi_replace and patch all use it (patch previews the bottom-up result).
- When either file cannot be lexed, the snippet checks decide -- now strip-first: the literal-aware deltas decide
  whenever both snippets strip, raw counts only otherwise (F1 fixed in the fallback too).
- Limit, stated: a brace moved INSIDE a nesting that still balances (method closes early, block re-balances) is
  delimiter-identical to splitting a method, which is legitimate; the compiler catches the former. WF-11 pins the split.
- allowStructuralEdit and the bare box-drawing check are unchanged.
- Specs: StructuralGuardWholeFileSpec WF-1..11 (WF-1..5, WF-8 red on 0.9.107; controls green both ways),
  CodeDelimiterScannerSpec CDS-1..6.

**Missing-knownHash advisory deleted (decision 385).** It was off by default since 0.9.40; the served ledger answers
repeat reads without a hash. Removed `missingKhWarnEnabled`, `maybeWarnMissingKnownHash`, `peekStructureCache`, the
get_method call site, `ContextServerClient.writeMissingKnownHashObservationAsync` and the telemetry counter.
MissingKnownHashDetectionSpec deleted; KnownHashObligationSpec KH-4 removed; ServedReadDedupSpec SRD-10 now checks at
runtime that a cached re-read carries no `_missing_knownhash`.


## [0.9.109] -- 2026-10-19 -- optimised-learning WP4: remove the mistake, not report it
- **multi_grep expands a directory** (mistake class `multi-grep-directory`, obs 12292/12928). A directory in `options.paths` used to be refused `MULTI_GREP_DIRECTORY` (FS 0.9.80); the refusal was honest but the mistake kept recurring. It is now walked with file_search's default code/text filter, skipping `.git`, `.gradle`, `.idea`, `build`, `out`, `target`, `node_modules`, capped at `mcp.filesystem.multi-grep-dir-max-files` (200) across the call. The expansion is REPORTED: `expanded:[{dir,files}]`, and over the cap `expansion_capped`, `files_not_searched`, `expansion_note` -- never cut in silence. A directory outside the allowed dirs is not walked; it is reported `path not allowed`. MultiGrepDirectorySpec MG-1..4 (red first; mutation check caught), tagged slow.
- **file_write / file_read source descriptions** now state the CODE_APPEND refusal (live since 0.9.107) and the directory expansion. NOTE: FS serves descriptions from CS help_sections (`tool_desc_file_*`); the source text is only the fallback, which is why the stale append warning outlived 0.9.107. The `tool_desc_file_write(_verbose)` rows were corrected 2026-10-19; `tool_desc_file_read` is updated once this release is live.
- **checkSpecLint** (`gradle/spec-lint.gradle`, shared verbatim with CS and AW) runs before every test run: SPEC_CALL_METHOD, NON_CLASS_PROPERTIES, MOCK_RETURNS_SHARED_COLLECTION (mistake class `spec-lint`). FS: 108 files clean.
- Full suite: 801 tests, 0 failures, single fork; checkTiering OK.


## [0.9.110] -- 2026-10-19 -- optimised-learning WP3: a flow node's gradle call reaches PLAN-GATE
- **PlanGateGuard asks for flow nodes** (obs 13000, chain 1e7cd887). A flow node's call arrives on the HTTP companion,
  whose own active session is null, and the guard took its session only from there -- so no flow-node call ever asked
  PLAN-GATE (every `plan_gate` telemetry row in 3 days came from a stdio process). R3 (CS 1.1.98) and its same-batch half
  (CS 1.1.101) therefore never covered gradle-test-summary, the route of every edit-test-same-batch mistake; the live
  proof of 1.1.101 showed it. A call carrying an AW run/node (`AwCallContext`) now asks as the session the flow declared
  (X-Mcp-Caller-Session), flagged `flowNode`; CS 1.1.102 answers it with the pending-edit checks only, because a flow
  cannot ack. A PENDING_EDIT answer fails the node with CS's message. Chat calls are unchanged.
  FlowNodePlanGateSpec FN-1/2 red on 0.9.109, FN-3/4 controls. Paired with CS 1.1.102.
- Live 2026-10-19 17:29: the FS companion asked PLAN-GATE for a gradle-test-summary node as the flow's session (the first
  flow-node ask on record). Full suite 805/0. The same-batch window itself is closed next session (CS obs 13009).

## [0.9.111] -- 2026-10-20 -- optimised-learning WP3: a flow node's PLAN-GATE ask carries its run's start (decision 389)

- 0.9.110's flow-node ask reached CS ~3 s after the batch that started the flow, past CS's 2 s same-batch window, so a
  chat edit and a gradle-test-summary sent together still passed (CS obs 13009). AW 1.30.110 now sends when the run was
  asked for as `X-Aw-Run-Started` (epoch ms). `HttpMcpController` (POST /mcp, the route AW uses) passes it to
  `McpController.handleRequest`, which holds it in `AwCallContext` with the run/node pair for that request only
  (`runStartedAt()`; anything that is not a whole number of ms is dropped). `PlanGateGuard.ask` adds it to a flow-node
  ask as `runStartedAt`; CS 1.1.103 judges the batched edit against it. Chat asks are unchanged. The four-argument
  `McpController.handleRequest` is kept for callers that predate the header.
  RunStartedPlanGateSpec RSF-1/2/4 red on 0.9.110 (RSF-3 control); RSF-1 drives the real POST /mcp entry.
  Mutation-checked: dropping `runStartedAt` from the ask turns RSF-2 red. Paired with AW 1.30.110 and CS 1.1.103.
- ExecuteServiceAsyncSpec FS-EXEC-2c de-flaked: it asserted `isAlive() == false` the instant `job_cancel` returned, but
  the Windows kill lands asynchronously (seen once in a full run alongside the CS and AW suites: `isAlive` true,
  `exitValue=1` by the time it printed). It now awaits the process's death, and its fixed 500 ms sleep became an
  Awaitility wait for the process to start. Full suite 809/0.
- Live 2026-10-20 11:25: the FS companion carried `runStartedAt` on a gradle-test-summary node's ask and CS refused it
  same-batch, 1968 ms before the run start (run 16e27e04; CS 1.1.103 CHANGELOG, decision 390 on the margin).

## [0.9.112] -- 2026-10-21, a chat call names its session (caller-session phase 1, D1)
- Claude Desktop runs one stdio process set for every chat, so this process's claim names whichever chat claimed last
  (chain 98b61a2c). `McpController` now reads a chat call's `callerSession`, strips it BEFORE the unread-argument guard
  (it is in no tool's own schema; the controller owns it) and any handler, checks its shape (`CallerSession.SHAPE`;
  `CALLER_SESSION_INVALID`, nothing runs -- existence is CS's to check), and holds it for the call (new
  `CallerSession`). `tools/list` advertises it on every tool.
- While held, `FilesystemTelemetryService.readActiveSessionId` answers it first (step 0), so PLAN-GATE, the ontology
  gate, the read ledger and every call FS makes to CS on the request thread follow the chat. Work handed to another
  thread (an async job, the re-index writer) keeps the claim.
- The telemetry row is filed under it: `arg ?: header ?: claim`, with `session_source` (arg|header|claim|none),
  `claim_session` (read with the argument set aside) and `caller_session` in the detail CS stores. Without it nothing
  changes.
- FsCallerSessionArgSpec FCA-1..7 (new), red on 0.9.111 (7/7). FsRangeTelemetrySpec RT-6 updated for the detail map.
  Mutation-checked: dropping the argument from the resolution turns exactly FCA-1 red. Full suite 816/0.
- Paired with CS 1.1.106 and AW 1.30.112.

## [0.9.113] -- 2026-10-21, an allowNoLocate override stops calling an action CS never had

- **Removed `ContextServerClient.incrementOntologyGateBlockedToken`.** Every `allowNoLocate=true` override posted
  `context_lifecycle action=increment_hard_gate_token` to CS -- an action CS has never had (`git log -S` finds no CS
  commit naming it). 397 calls in 14 days, every one refused UNKNOWN_ACTION (classified as such from 10-16; the 315
  before that were the same failure logged without a code), and no count was ever kept. The `blocked_tokens` it was
  meant to bump is read only as an entry count, which the seeded placeholder already satisfies.
- Wording: the block hint no longer says "telemetry still incremented" and the `allowNoLocate` schema text no longer
  says "the override is counted in telemetry" -- neither was ever true. CS help section `ontology_locate_mandatory`
  updated to match (data).
- OntologyGateEnforcementSpec OGE-6 now asserts no CS counter call and no block observation on an override (red on
  0.9.112). Full suite 816/0.

## v0.9.114 (2026-10-21)

Connection-neutral claims -- the FS half of CS 1.1.113 (Will, 2026-10-21).

- **Why.** Mid-chat the tool route moved to a second stdio process set whose FS process was still claimed to a closed
  session; it had to be re-claimed by hand.
- **Adopt.** `FilesystemTelemetryService.adoptCallerSession`: a chat process receiving a `callerSession` that names an
  open session adopts it, through `claimSession` (the same write as `server_lifecycle claim_session`, reattribution
  included), when it holds no claim or one on a session a real session-end closed. Never over another open session's
  claim; never on the companion (`isCompanionProcess`); group from the session's claims, else its binding.
- **Off the hot path.** `McpController` calls `adoptCallerSessionAsync` (practice #260): in-memory checks only, the
  read and write on the telemetry writer thread, one in flight per pair, a declined pair not re-read for 10 min.
- Specs: FsClaimAdoptionSpec FCA-1..6 (FCA-1/2/6 red on 0.9.113; FCA-3/4/5 CONTROLs). Mutation-checked: a held open
  claim treated as dead -> exactly FCA-3 red. AW book ch11 (FS part) updated in place.

## v0.9.115 (2026-10-22)

productive-learning WP1 1a (decision 403; `claude-sync/briefs/productive-learning/DESIGN-2026-10-22-productive-learning.md`).

- **ONTOLOGY-GATE never refuses config and data files**: `.json .yml .yaml .properties .toml .xml .csv .txt .html`
  (`ReadResponseHelper.CONFIG_DATA_EXTENSIONS`, checked in `isGateExemptProse`). A locate answers "where in the file" for
  code and long prose, but a config or data file has no such place, so its refusal could only ever be overridden. The
  one non-code refusal since R4 was `claude_desktop_config.json` (obs 13190/13191). R4's briefs and CHANGELOG exemption
  is unchanged; CLAUDE.md and asciidoc chapters stay gated (PG-4).
- Spec: ProseGateExemptionSpec PG-5 (10 cases, red on 0.9.114); PG-1..4 unchanged and green.


## v0.9.116 (2026-10-22)

productive-learning round 1b (decisions 403/404; `claude-sync/briefs/productive-learning/DESIGN-2026-10-22-productive-learning.md`).

- **2b -- a platform build.gradle `version` line is bump-baseline's to change** (class tool-bypass, newest instance
  2026-10-21 got_through). `VersionLineGuard`: a write that changes the `version = '...'` line of a `build.gradle` in
  `mcp-groovy-context-server`, `mcp-groovy-filesystem-server` or `mcp-agentic-workflow` (or a worktree named with the
  repo as prefix) is refused `VERSION_VIA_BUMP_BASELINE`, naming the flow with its serverName, and nothing is written.
  Wired into `WriteCommitter.commit` (replace, multi_replace, patch) and `FileContentWriter.doWrite` (full write).
  Creating a build.gradle and every other edit to one pass. bump-baseline writes through CS, so it is never refused.
  Not covered: server_transform's eight transformers write directly; none applies to a .gradle file except
  replace_between / insert_before_match, carried forward.
- **3b' -- practice #260 as a check.** `ControllerHotPathSpec` HP-1: McpController names no blocking call (file I/O,
  JDBC, HTTP client, sleep, blocking future wait); HP-2 proves the scanner catches each form and passes in-memory
  `ThreadLocal`/`AtomicReference` reads. Same spec in CS and AW.
- Specs: VersionLineGuardSpec VL-1..3 red on 0.9.115, VL-4/5 CONTROLs (and every seed write is VL-6, a new
  build.gradle passing); ControllerHotPathSpec HP-1/2.

## [0.9.117] (2026-10-22)
productive-learning R3 (the 2b gap). `server_transform`'s eight transformers wrote with `WriteUtils.atomicWrite` directly, never through `WriteCommitter`, so `replace_between` / `insert_before_match` could still change a platform build.gradle version line that `write`/`replace`/`multi_replace`/`patch` refuse. They now write through `VersionLineGuard.writeChecked` -- the same check on the same before/after bytes: refused `VERSION_VIA_BUMP_BASELINE`, nothing written. VersionLineGuardSpec VL-7/VL-8 (red on 0.9.116), VL-9 CONTROL; mutation (refusal line disabled) turns exactly VL-7/VL-8 red.


## [0.9.118] (2026-10-23)
Range reads are kept narrow at the tool (Will, session 2026-10-23-15-28, CS decision 422). The read guards stopped whole-file reads (full_read_pct 0 across the CS trend window) and repeats, but nothing limited range width: session 2026-10-23-13-06 made 9 range reads averaging 149 lines and 2.1k tokens, and avg_read_tok read regressing. A remedy, not a lesson (2026-10-19).
- `file_read action=range` refuses a span wider than 80 lines with `RANGE_TOO_WIDE` -- nothing read; the message names locate, get_method and grep. `options.force=true` reads the full width. The endLine form is checked after its conversion to maxLines, so it is caught too.
- A range with no maxLines reads 80 lines (was 100): one constant, `FileContentReader.DEFAULT_RANGE_LINES`, shared with the guard. head and tail share the served-ledger path but are not range reads and are not limited.
- Tool description and USAGE.md say so; AW book chapter 10 (FS tool surface) edited in place.
- Specs: RangeWidthGuardSpec RW-1..3 red on 0.9.117, RW-4/5 CONTROLs. Mutation (limit raised to 100000) turns exactly RW-1/RW-2 red. ReadDedupSpec CT-RD-1/2 used 100- and 101-line windows, now refused: scaled to 80 with the same overlap shape (they prove de-duplication, not width). Full suite 847/0.


## [0.9.119] (2026-10-23)
A multi read is held to the range width per file (Will, session 2026-10-23-16-52, CS decision 424). 0.9.118 capped range at 80 lines, but `multi` (up to 10 files, each whole) was untouched: over the 14 days to 2026-10-23 it made 25 calls averaging 3.6k tokens, 19 over 2k, the largest 6.4k.
- `file_read action=multi` serves each file at most 80 lines (`FileContentReader.DEFAULT_RANGE_LINES`, the range width) unless `options.force=true`. A capped file comes back `_truncated: true` with `total_lines`, `next_startLine` and a hint; servedMulti already skips `_truncated` files, so the served ledger never records a partial file as whole.
- USAGE.md says so; AW book chapter 10 (FS tool surface) edited in place.
- Specs: MultiWidthGuardSpec MW-1 red on 0.9.118, MW-2/MW-3 CONTROLs. Mutation (cap disabled) turns exactly MW-1 red. Full suite 850/0. Single-fork `test checkTiering`: OK, 112 spec classes, every one >= 1 s tagged (X53 FS tail confirmed closed).

## [0.9.120] (2026-11-04)
Caller-session phase 2 on FS, a secret-file guard, and the read ledger pinned per chat (session 2026-11-03-15-52, handoff 2026-11-04 step 1; CS decisions 436, 437, 438).
- **callerSession required.** On the chat's stdio process a tools/call without `callerSession` is refused `CALLER_SESSION_REQUIRED` before anything runs (`McpController.callerSessionRequiredRefusal`), as on CS 1.1.127. Exempt: `server_lifecycle` `claim_session`, `claim_status`, `status`. The companion is never refused. The refusal leaves one row through `record_tool_call` -- filed under `unknown`, never resolved to the claim, `session_source` `none`, `error_code` `CALLER_SESSION_REQUIRED`, the claim as `claim_session` -- via `FilesystemTelemetryService.recordRefusedCall`, which reads the claim on the async writer (#260). `drainWrites` is a test seam.
- **Secret-file guard.** The user-home `.gradle/gradle.properties` (signing and Sonatype credentials) is never served: `SecretFiles` names it; `AbstractFileService.isPathAllowed` refuses it by given and real path (every read, write, multi, multi_grep); the content-search walk skips it; `SecurityService.validateScript` refuses a script naming it, or naming `gradle.properties` from inside `~/.gradle`. A project's own `gradle.properties` is unaffected; Gradle still reads the file. Prompted by a `Get-Content` of it whose output AW stored (password rotated; the stored copies deleted).
- **Read ledger per chat.** The ledger already resolved its session on the calling thread (`readActiveSessionId` answers `callerSession` first) before the async record; now pinned.
- Specs: FsCallerSessionRequiredSpec FCR-1..6 (FCR-1/2/6 red first; mutations on the gate and on the `unknown` filing caught). SecretFileGuardSpec SF-1..6 (SF-2/4/5/6 red first; mutations on the path gate and the search filter caught). ServedLedgerPerSessionSpec SL-1..3 (mutation on the precedence turns all three red). FsUnboundLoudnessSpec RN-1/2/4 hold the guard off -- they test the restart notice, which production now reaches through the exempt `claim_status`; RN-4 would otherwise pass vacuously. Full suite 873/0.
- AW book chapter 11 (FS safety) edited in place: Allowed Directories, The Session Claim and Telemetry.

## [0.9.121] (2026-11-04)
Caller-session phase 3 on FS: the process claim no longer attributes anything (session 2026-11-04-15-23, X86; CS decision 439).
- **Claim retired as attribution (P3-3).** `FilesystemTelemetryService.readActiveSessionId()` is now the attribution resolver: the call's `callerSession`, then the declared header (`AwCallContext.session()`), else null -- never the claim, and `recordToolCall` no longer falls back to the previous call's session either. New `processClaim()` holds the claim for the claim record (`claim_status`, `notClaimedRefusal` when a call names no session) and as evidence (`claim_session` on telemetry and refusal rows). Telemetry: `server_lifecycle claim_session` files the session being claimed with source `claim`; any other call naming no session files `system:fs-unclaimed`, source `none`.
- **Hand-offs carry the caller's session (P3-4).** `CallerSession.carrying(executor)` captures the submitting call's session (arg, else header) and holds it on the worker for that task only; `ContextServerClient`'s writer uses it, so async CS calls (re-index, invalidate, range cache, file registry) declare the calling chat, not the claim. `ExecuteJobRegistry.submit` reads the `callerSession` arg as well as the header, so a chat's async job reports under that chat.
- **exists on the secret file (P3-6.1).** `file_read action=exists` on the user-home `.gradle/gradle.properties` answers `allowed:false` with the reason instead of `exists:false`.
- Specs: NoClaimAttributionSpec NCA-1..5d (6/10 red first; mutation restoring the claim fallback caught). ContextServerClientCallerHeaderSpec CH-4/CH-5/CH-6, ExecuteJobVisibilitySpec JV-1b (red first; mutation on the carrier caught). SecretFileGuardSpec SF-7. Inverted for the new rule (marked X86 P3-3): FsCallerSessionArgSpec FCA-2, FsCallerSessionSpec CS-4, CH-5, JV-2, FsSessionClaimSpec, FsRangeTelemetrySpec RT-6. Full suite 891/0.

## [0.9.122] (2026-11-05)
CS re-architecture phase 1, FS half (session 2026-11-05-13-19; CS decision 440). Released with CS 1.1.130.
- **ONTOLOGY-GATE deleted (WP1.3).** The dispatch gate on content reads, `LocateEvidenceRegistry` (search hits held as locate evidence), the CS `ontology gate_check` call in `ContextServerClient`, and the `BLOCKED_ONTOLOGY_GATE` refusal are gone; no read is refused for want of a locate. `allowNoLocate` is removed from the file_read schema, so a caller still passing it is refused `UNREAD_ARG` -- no template or AW code passed it. The read path's undeclared `intent` option, read by nothing, is removed too.
- **PLAN-GATE never refuses a write (WP1.1).** `PlanGateGuard.checkWrite` is now `noteWrite`: a write to a planned artefact is still sent to CS -- the same-batch check needs it -- and the answer is ignored. `file_write` loses `planAck` and `intent`. `execute` and `tools` keep both: CS still shows practices on outward git (`push`, `tag`) and refuses a gradle run sent with an edit (`PENDING_EDIT`).
- USAGE.md and the `WorktreeRoots` doc describe what stands down in a worktree (re-index, PLAN-GATE).
- Specs: PlanGateGuardSpec rewritten -- the refusal wording cases (PGG-1, 15..19) run on `git push`, PGG-20 pins that a write is noted and never refused; PlanGateFailOpenSpec, WorktreeServiceSpec WT-10, PlanAckDescriptionSpec (PAD-3: file_write offers no planAck) moved with it. Deleted with their code: OntologyGateCoverageSpec, OntologyGateEnforcementSpec, ProseGateExemptionSpec, LocateEvidenceSpec, GrepLocateEvidenceSpec. `allowNoLocate` dropped from ReadDedupSpec, SecretFileGuardSpec, CallerRefusalLogLevelSpec, ToolSurfaceContractSpec. Full suite 844/0.
- AW book chapters 10 (Locate First) and 11 (PLAN-GATE) and the glossary edited in place.

## [0.9.123] (2026-11-05)
`allowNoLocate` back as an accepted no-op (Will, 2026-11-05; WP1.3 as the verified brief had it). 0.9.122 deleted it from the file_read schema, which would refuse every caller still passing it `UNREAD_ARG` -- a new protocol mistake with no class to count it. It is declared again and read by nothing. 0.9.122 was tagged and pushed but never installed; this release supersedes it.
- Specs: AllowNoLocateNoOpSpec NL-1 (a read carrying it reaches the handler; mutation removing the schema line caught) and NL-2 (control: an undeclared options key is still refused). Full suite in the release.
- The ontology gate's removal is now measured: CS contracts `ONT-read-cost-after-gate` (measure) and `ONT-read-cost-held` (warn) compare tokens per content read and the whole-file share since this install with the gated baseline (906 reads, 832 tokens, 8% whole-file, 13 gate blocks). AW book chapter 10 says so in place of an unmeasured claim.

## [0.9.124] (2026-11-05)
CS re-architecture Phase 2 WP2.4, FS half (CS decision 443). Released with CS 1.1.131.
- **NOT_CLAIMED deleted.** `McpController.notClaimedRefusal` (WP2 C1, FS 0.9.107: a mutating call on an unclaimed chat process refused before dispatch), its `requireClaimForWrites` seam and `MUTATING_TOOLS` are gone. Every chat call must name its session (`CALLER_SESSION_REQUIRED`, FS 0.9.120) and one that names it was already let through, so with both guards live it could not fire. A claim says the chat is alive; it is not needed to write.
- Specs: ClaimOptionalForWritesSpec CW-1 (an unclaimed chat process runs a write that names its session, across all five mutating tools) and CW-2 (a write naming none is refused CALLER_SESSION_REQUIRED, never NOT_CLAIMED) -- both green on 0.9.123 with NOT_CLAIMED switched on, which is the proof it was unreachable. ClaimBeforeWriteSpec deleted with the code. Full suite 843/0.
- AW book chapter 11 (The Session Claim and Telemetry) edited in place.

## [0.9.125] (2026-11-06)
Released with CS 1.1.135 (session 2026-11-05-13-19, chain feb90148).
- **Project-defined test tasks are allowed.** `tools action=gradle` (and so gradle-test-summary `task=`) refused integrationTest, integrationTestJava25, testJava25 and releaseGate, which groovy-libraries defines; the caller fell back to raw gradlew through execute and lost the flow's result parsing. `ToolsService.PROJECT_TEST_TASK` allows `test` / `integrationTest` followed by an upper-case letter or digit, and `releaseGate`; a name that only starts with the letters test (testsDeleteAll) is still refused.
- Specs: ToolsGradleAllowlistSpec TA-5, TA-6 (TA-5 red first; TA-6 is the control).

## [0.9.126] (2026-11-06)
Released with CS 1.1.136 and AW 1.30.118 (session 2026-11-05-13-19, decision 451; chain 8cc8d12f).
- **An edit while gradle is running on its repo is refused `REPO_BUILDING`.** PENDING_EDIT catches an edit and a test in the same batch; it cannot see an edit made while a run on that repo is still in flight, which compiled the old source and whose verdict was then read against the new (obs 12955, 13090, 13193 -- all got_through; class edit-test-same-batch). Every `tools action=gradle` now leaves a marker in `<workingDir>/.gradle/fs-inflight/` for its duration (`GradleInFlight`), and a mutating file_write to a source or build-script file under it is refused while the marker's owner process is alive. On disk, not in memory, because the chat's FS (stdio) and the FS that runs a flow's gradle (HTTP companion) are different JVMs; under `.gradle/`, so a `clean` does not delete it. A dead owner's marker is deleted on sight. `options.allowWhileBuilding=true` writes anyway.
- **file_list children with a pattern that matches nothing answers count 0.** `sum {}` over an empty list is null and `null as int` threw `Cannot invoke "java.lang.Integer.intValue()"` (three sites in FileListService).
- Specs: GradleInFlightSpec GIF-1..6 (GIF-5/6 through FileWriteService; mutation disabling the guard caught by GIF-5, run 8d262d9c); FileServicesSmokeSpec FL-NM. 91/0.

## [0.9.127] (2026-11-07)
Read efficiency (a)-(c), handoff 2026-11-07 (session 2026-11-07-16-57). The bars it is meant to move: CS contracts `RE-read-after-write-share` (92, bar 95) and `RE-ranges-preceded-by-locate` (7, bar 30).
- **(a) A partial edit returns what it changed.** `replace`, `multi_replace`, `patch` and `server_transform` answer with `region`: the changed lines plus 3 lines of context, `startLine`/`endLine`, `changed` (`10-11`, or `deleted 2 at 10`), the new `file_content_hash`, `region_truncated` past 80 lines (with `region_note` naming the lines left out). The region is recorded on the read ledger as served at the NEW hash before the response returns (`ContextServerClient.recordRangeCoverageSync`; the async writer gives no order against a read made straight after), so reading it back answers `unchanged`. One span prefix-to-suffix (`WriteRegion`): a multi_replace with two edits far apart returns the lines between them too.
- **(b) An edit no longer throws away what the chat held.** The intervals this chat held at the old hash are carried to the new one: the unchanged prefix keeps its line numbers, the unchanged suffix moves by the line delta, the changed middle is dropped. A later read is sent only lines the chat was never given, with `already_served` for the rest. Per caller session: another chat holding the file is sent the edit in full. Done at write time from the before- and after-image rather than by keeping served content per range: it needs no change to the CS ledger, and an edit FS did not make (git, worktree apply, another process) still re-sends the file, which is the safe direction.
- **(c) `file_read action=range options.symbol=Class.method`** (or `method`, or `Class`). Resolved by CS ontology locate, sent over /mcp as this chat (so the locate is the chat's `ontology:locate` telemetry row and the RE measure credits it); trusted only when it names this file, its line still holds the name, and it has an end line. No end line: FS structure bounds for the entry at that line (`locate+structure`). Stale, absent, or another file: FS structure by name (`structure`). Neither: refused `SYMBOL_NOT_FOUND` with the locate answer, nothing read. Up to 200 lines without force (`SYMBOL_TOO_WIDE`); read through the same served ledger as any range. Before this the key was not declared and was ignored: lines 1-80 came back. Range telemetry for a symbol read records the resolved window, not the 1-100 default.
- Specs: WriteRegionLedgerSpec WR-1..10 (9 red on 0.9.126; WR-9, another chat is not carried, is the control and was green), asserted on the records that reach a stub CS ledger and on what a read returns; mutation-check runs 4f2b8445 (ledger record removed: 8/10 red) and b3fd0ae0 (carry removed: WR-8, WR-10 red). SymbolRangeSpec SR-1..8 (8 red on 0.9.126).

## [0.9.128] (2026-11-09)
Claude uses what it has -- brief 2026-11-07 items 2 (FS), 4 and 5 (telemetry). Released with CS 1.1.141 and AW 1.30.122 (session 2026-11-09-09-49).
- **FLOW_COVERS.** A chat's execute (bash|powershell|cmd|...) or tools git/gradle call whose git/gradle statement -- found by PLAN-GATE's own classifier, `findGatedCommands` -- matches an approved flow's `covers` is refused `FLOW_COVERS`, naming the flow, its catalogue line and the `flow_management action=start` call with its directory param filled. Checked before PLAN-GATE, so a refused command shows no practices. The same command from a flow node (X-Aw-Node) is the flow and passes. `options.flowAck="<why>"` runs it and is counted (and stripped from args_hash like planAck). Fails open: no AW companion, no answer, a bad regex. Covers are asked of AW (`flow_management catalogue rows=true`, through AwJobEventClient) at most once a minute -- AW owns its tables (decision 311), so FS asks AW, not CS and not the DB.
- **(c) One region per hunk.** WriteRegion aligns the middle between the unchanged prefix and suffix (LCS; past 2,000 x 2,000 line pairs, one span as before), so an edit touching places far apart returns one region per hunk -- `region.regions[]` -- instead of everything between them; hunks whose regions touch merge, and a single region keeps the 0.9.127 shape. The 80-line cap is across all regions; what does not fit is named. **Carry** maps held lines through the alignment, so unchanged lines the chat held BETWEEN hunks stay held at the new hash (0.9.127 dropped the whole middle).
- **(a) Hits name their member.** grep, multi_grep and file_search action=content hits in Groovy/Java carry `in: Class.method` (EnclosingMember, from FS structure; methods and constructors only). **(b)** A line range lying inside one method carries `symbol` and `symbol_lines` -- the call `range symbol=` takes. 2026-11-07 read CompilerQueue.groovy 98-142 to reach dispose().
- **resolved_by** rides on a symbol read's telemetry (locate | locate+structure | structure); CS 1.1.141 stores it.
- Specs: WriteRegionLedgerSpec WR-11..13 (WR-11/12 red on 0.9.127, WR-13 the control); EnclosingMemberSpec EM-1..4 (3 red, EM-4 the control); AwFlowCoversClientSpec AFC-1..3 (what FS asks AW, on the wire); FlowCoversGuardSpec FC-1..6 (written before the class -- mutation disabling the match caught, 4/6 red, run 1f4b05f0); SymbolRangeSpec SR-9 (mutation caught, run 14eb123b). Full suite 898/0.

## [0.9.129] (2026-11-09)
Tidy-up after "claude uses what it has" -- brief 2026-11-09 item C. Released with CS 1.1.142 (session 2026-11-09-12-06).
- **FLOW_COVERS names every covering flow.** `FlowCoversGuard` took the first match only, so `git push` named git-commit although git-release also covers it. `matchAll` now collects every covering flow in catalogue order (at most 3, `MAX_NAMED`), and the refusal names each one with its own `flow_management action=start` call (its directory param filled) and its catalogue line. One match keeps the 0.9.128 wording. `match` stays, returning the first.
- Specs: FlowCoversGuardSpec FC-7 (git-commit and git-release both named, each with its start call) and FC-7b (cap of three) -- red first on 0.9.128; FC-1..6 green. FlowCovers + PlanGate related suite 55/0.

## [0.10.0] (2026-11-10)
New baseline -- the end of the CS re-architecture cycle (brief `cs-rearchitecture/BRIEF-2026-11-10-cycle-close-and-1.2.0-baseline.md`). Released with CS 1.2.0 and AW 1.31.0 (session 2026-11-10-11-09). No behaviour change from 0.9.129.

## [0.10.1] (2026-11-10)
Telemetry outcome of edits (CS chain 7c7690dd). Released with CS 1.2.2 (session 2026-11-10-12-46).
- **`region_truncated:false` is not a truncation.** `McpController.extractOutcome` returned `truncated` for any answer containing the substring `_truncated`, so every replace / multi_replace / server_transform (whose answer carries `region.region_truncated:false`) was recorded `truncated`, not `success`. CS EditedFiles then missed those edits and the gradle flows added no related specs. Now: a key ending `_truncated` whose value is not `false` (`TRUNCATED_FLAG`).
- Specs: TelemetryOutcomeSpec CT-16B-6 (false is success; red first on 0.10.0), CT-16B-7 (true still truncated); mutation-check 87c77e06 caught.


## [0.10.2] (2026-11-12)
Brief 2026-11-12-04 WP4 and the assessment 2026-11-12 tidy-up. Sessions 2026-11-12-10-17 and 2026-11-12-12-15. Joint release with CS 1.2.9 and AW 1.31.4.
- **WP4 (commit b6b815b):** FS caller_session = the call's argument, else the header.
- **A compact grep hit names its member.** `withMembers` took the file from the response's `path` echo, which `options.compact=true` omits, so a compact grep (the form the description recommends) lost `in: Class.method` and the next read went back to a guessed line window. It now falls back to the path that was asked for.
- **file_read no longer advertises file-digest** (Will 2026-11-12: park the local model for reading; started once in seven days). Removed from the built-in description and from the too-long read refusal, which still names structure, get_method, range and grep.
- Specs: EnclosingMemberSpec EM-1c (red first on 0.10.1; mutation-check 2a166b15 caught, EM-1c alone), LocalModelParkedSpec LP-1, LP-2 (both red first; mutation-check aef47312 caught).


## [0.11.0] (2026-11-16)
Groovy 6.0.0 and Spock 2.5-groovy-6.0. Session 2026-11-16-09-30. Joint release with CS 1.3.0 and AW 1.32.0. No behaviour change in FS.
- build.gradle: `groovyVersion` 5.0.4 -> 6.0.0; spock-core and spock-spring 2.5-groovy-6.0; GroovyConcurrentUtils 1.1.1 -> 1.1.2 (the same library compiled on Groovy 6); mcp-toon-service 1.0-SNAPSHOT rebuilt on Groovy 6.
- Main and test sources compile unchanged. Suite on Groovy 6: 909 tests, 0 failures (the in-process `execute action=groovy` sandbox specs included).
- **Every Groovy module in the bundle is 6.0.0.** The first 0.11.0 bundle carried groovy 6.0.0 beside groovy-sql and groovy-xml 5.0.3: Spring Boot's dependency management pins transitive org.apache.groovy modules to its own `groovy.version`. `set('groovy.version', groovyVersion)` in build.gradle; checked by listing BOOT-INF/lib in the bundle jar. (The 0.10.x bundles had the same mix at 5.0.4 / 5.0.3.)

## [0.11.1] (2026-11-19)
GroovyConcurrentUtils 1.1.2 -> 1.2.0 (core hardening). Session 2026-11-19-08-51. Joint release with AW 1.32.1. No FS source change.
- build.gradle: `org.softwood:GroovyConcurrentUtils` 1.1.2 -> 1.2.0. FS uses it for the Xlsx/Docx/Pptx adapter DSL bridge only.
- Suite over GCU 1.2.0 from mavenLocal: 120 suites, 909 tests, 0 failures; `dependencyInsight` shows 1.2.0 on testRuntimeClasspath.

## [0.11.2] (2026-11-23)
GroovyConcurrentUtils 1.2.0 -> 2.0.0, now the `gcu-taskgraph` module (new baseline). Session 2026-11-23-11-14. Joint release with AW 1.32.2. No FS source change.
- build.gradle: `org.softwood:GroovyConcurrentUtils:1.2.0` -> `org.softwood:gcu-taskgraph:2.0.0`. `gcu-taskgraph` brings `gcu-core` and `gcu-cluster` with it; `gcu-actors` and `gcu-reactive` are no longer on FS's classpath. FS uses GCU for the Xlsx/Docx/Pptx adapter DSL bridge and for `Promise` in `ExecuteJobRegistry`.
- GCU versions passed over on the way, each regression-tested against FS's full suite on 2026-11-20 and 2026-11-23 (909 tests): 1.2.1, 1.2.2, 1.3.0, 1.4.0, 1.4.1, 1.4.2, 2.0.0 aggregate, 2.0.0 `gcu-taskgraph`. Two first runs failed and passed on re-run, neither on a GCU path: on 1.2.2 `ExecuteServiceBashQuotingSpec` / `ExecuteServiceGroovySandboxSpec` (WSL `Bash/Service/E_UNEXPECTED`), on 1.3.0 `WriteCommitterSpec` CT-PCOMMIT-2 (the Windows atomic-rename race).

## [0.11.3] (2026-11-23)
`write_office` to an xlsx that already exists works. Session 2026-11-23-11-14. Same GCU 2.0.0 (`gcu-taskgraph`) baseline as 0.11.2, which was installed but never published; AW 1.32.2 is unchanged.
- **Defect:** writing to an existing `.xlsx` failed with "The part /docProps/app.xml failed to be saved in the stream". `OfficeDocumentHandler.writeXlsx` opened the workbook with `new XSSFWorkbook(File)`, which keeps the file open as a lazily-read package, and then saved to that same path while it was still open. Found live after the 0.11.2 install. Not a GCU 2.0.0 regression: POI and FS code only.
- **Fix:** an existing workbook is loaded into memory from an input stream, and the result is saved through `WriteUtils.atomicWrite` (temp file, then move into place), so a failed save no longer truncates the original.
- **Spec:** new `OfficeXlsxRoundTripSpec` (FS had no office spec), through `file_write write_office` / `file_read read_office`: new-file round trip, overwrite of an existing sheet with no temp file left, a second sheet keeps the first, a read leaves the file unchanged and not held open. Red first: 2 of 4 red on 0.11.2 with the live error. Mutation check (old open restored): the same 2 red, the others green.
- **Not changed:** `readXlsx` still opens with `new XSSFWorkbook(File)`; the read spec shows it leaves the file unchanged and deletable, so it was left alone. `readDocx` opens an input stream it never closes (not touched). The `workbookPlan` / `queryPlan` / `documentPlan` / `presentationPlan` paths still pass raw JSON maps to the GCU adapters, which expect typed plan objects; nothing converts nested JSON to them, and no spec covers them.

## [0.11.4] (2026-11-23)
The office path works end to end, inside the allowed directories, with real integration tests. Session 2026-11-23-11-14 (Will, 17:00: "fix the office path capability and ensure we have real integration tests"; 17:43: rebaseline everything on the new GCU). GroovyConcurrentUtils `gcu-taskgraph` 2.0.0 -> 2.0.2. Joint release with AW 1.32.3.
- **Plans work:** `workbookPlan`, `documentPlan`, `presentationPlan` (write_office) and `queryPlan` (read_office) are bound from JSON to GCU's typed plans by the new `OfficePlanBinder` (Jackson, unknown fields refused naming the field, its place in the plan and the known fields). Before, the raw JSON map reached a GCU adapter that expects typed plans and every plan call failed. `options.action` for an xlsx plan is GENERATE | APPEND | TRANSFORM (anything else refused); `options.data` feeds deferredRows. A docx plan takes `options.templatePath`; a pptx plan refuses one. A queryPlan takes `where` instead of code: `rowPredicate` is refused, and coercions name a type from a fixed list (no class is loaded from input).
- **Allowed directories:** read_office and write_office skipped the allowed-directories check every other FS action makes. Both now check the path first (a refused write creates no directory), and the binder checks every templatePath and imagePath in a plan; URLs are refused.
- **GCU refusals surface:** a plan GCU 2.0.2 cannot apply comes back as `write_office refused: <Adapter>: nothing written -- ...`, logged at WARN, not as a server failure.
- **POI:** `poi-ooxml-full` replaces `poi-ooxml-lite` (docx page setup threw NoClassDefFoundError STConformanceClass under lite). The Groovy compiler heap is set to 4g (compileTestGroovy ran out with the full schemas on the classpath), as GCU and AW already do.
- **Streams and atomic writes:** readDocx / readPptx closed nothing (the file stayed open on Windows); readXlsx and template opens now load from a closed stream; legacy docx / pptx writes go through `WriteUtils.atomicWrite`.
- **Docs:** new help topic `office` (file_read action=help topic=office) with the plan reference; the CS tool descriptions `tool_desc_file_write`, `tool_desc_file_write_verbose` and `tool_desc_file_read` gained an OFFICE line pointing to it.
- **Spec:** new `OfficePlanIntegrationSpec` (22 tests) through the tool route, each file opened with POI: an xlsx plan with styles, validation, conditional format, freeze pane and deferred rows; APPEND and TRANSFORM keep the rest of the workbook; an unknown field and a GCU refusal each write nothing; an unknown action; read and write outside the allowed directories, and a template, image or URL path outside them; queryPlan columns / where / coercions / map_by_key, and code, unknown fields, types and columns refused; a docx plan (headings, lists, table, landscape page, properties) read back; a pptx plan (notes, a rectangle, an image) read back; a pptx theme refused; legacy docx and pptx overwrites leave the file deletable. The spec found a GCU defect, map_by_key never worked, fixed in GCU 2.0.2. The plan defect was seen live on 0.11.3 (a raw map where a typed plan was needed: "No signature of method ... SheetPlan"); the spec itself was not run on 0.11.3 source -- the guards are proved by the mutation checks. Mutation checks, all caught: the write path check (1 red), the read path check (1), the binder's plan-path check (4: template x2, cell image, shape image), unknown fields allowed (1).
- **Schema:** `data` added to the file_read / file_write option allow-list (`ArgsSchemaGuard.EXTRA_OPTIONS`); AG-9 caught that a live call with `options.data` would have been refused UNREAD_ARG -- the integration spec calls the services directly, behind that guard.
- Suite: 935 tests, 0 failures (release-gate). The FS 0.11.3 suite was 909.

## [0.11.5] (2026-11-24)
GroovyConcurrentUtils `gcu-taskgraph` 2.0.2 -> 2.0.3. Session 2026-11-23-11-14. Joint release with AW 1.32.4. No FS source change. 0.11.4 was installed and checked live but never published; this release carries it.
- **Found live on 0.11.4** (the post-install checks, through the real tool route): an xlsx plan whose range had only a data validation and a conditional format (`B2:B20`) created an empty cell in every row of the range, so `read_office` with a queryPlan returned 16 blank rows and a `map_by_key` query failed with "Maps with null keys can't be converted to JSON". GCU 2.0.3 creates cells only when a range writes something, skips rows blank in every returned column, and refuses a map_by_key row with an empty key naming the spreadsheet row.
- **Passed live on 0.11.4:** the `office` help topic; a workbookPlan with styles, a validation, a conditional format, a freeze pane and deferredRows from `options.data` (through ArgsSchemaGuard); a queryPlan with `columns` + `where`; a documentPlan (landscape A4, headings, bullet and numbered lists, a table, author) read back; a presentationPlan with notes and a rectangle, notes read back; a write outside the allowed directories refused with no directory created; a misspelt plan field (`rowz`) refused naming it and the known fields, no file written.
- **Known, not changed:** a pptx plan slide with no `layout` gets the title as a text box (the default layout has no title placeholder), so `read_office` reports an empty title and the title text in `content`.
- New spec: `OfficePlanIntegrationSpec` gains the live failure (a validation-only range, then a list and a map_by_key query read the plan data only), 23 tests. Suite: 936 tests, 0 failures (release-gate).

## [0.11.6] (2026-11-24)
pptx slide titles and layouts. Session 2026-11-23-11-14 (Will, 09:03: "lets get that layout problem fixed now and get that closed"). GroovyConcurrentUtils `gcu-taskgraph` 2.0.3 -> 2.0.4. Joint release with AW 1.32.5.
- **Plan path (GCU 2.0.4):** a presentationPlan slide with a title and no `layout` is placed on the Title Only layout, so its title is a real title. Found live on 0.11.4 and noted as known in 0.11.5: `read_office` reported `title: ""` and the title text in `content`.
- **Simple `slides` path (FS):** a `layout` the caller names must exist in the presentation; an unknown one is refused naming the layouts there are, before any slide is written. Before, it fell back to the first layout silently, and a name with spaces (`Title Only`) never matched, because only the master's side of the comparison was normalised. Names now match without case or the space/underscore difference. The default (Title and Content, else the first layout) is unchanged.
- **Docs:** help topic `office` -- the layout rules for both paths.
- **Spec:** `OfficePlanIntegrationSpec` +2: a titled plan slide with no layout reads back its title (red on GCU 2.0.3 with the live symptom); a simple-slides layout given as `Title Only`, `TITLE_ONLY` or `title only` is used, and an unknown one is refused, naming it and the known layouts, with no file written. Mutation checks, both caught: the unknown-layout refusal off; the space/underscore normalisation off (it survived the first version of the test, which gave only the display name -- the spec now gives all three forms). Suite: 938 tests, 0 failures (release-gate).

## [0.11.7] (2026-11-24)
Simple `slides`: nothing the layout cannot hold is dropped. Session 2026-11-23-11-14. Same GCU 2.0.4 baseline as 0.11.6 (installed, checked live, never published; this release carries it). AW 1.32.5 is unchanged and published with it.
- **Found live on 0.11.6:** `write_office` simple slides `[{title: 'A', content: 'first', layout: 'TITLE_ONLY'}]` reported success, and `read_office` returned the slide with `content: ""` -- Title Only has no body placeholder, so the content was skipped silently. The same held for a title on a layout with no title placeholder (Blank), and any `setText` failure on title, content or notes was caught and ignored.
- **Fix:** every slide is checked; a title, content or notes the layout has no place for is reported by slide index and layout name, and nothing is written (`write_office refused: write_office: nothing written -- slides[0]: layout 'Title Only' has no body placeholder ...`).
- **Live on 0.11.6, passed:** a presentationPlan slide with a title and no layout reads back title `One`, content `box` and its notes; simple slides with `TITLE_ONLY` and `Title and Content` are placed on those layouts; `No Such Layout` is refused listing the 11 layouts there are, no file written.
- **Spec:** `OfficePlanIntegrationSpec` +1: content on Title Only and a title on Blank refused in one call, naming both slides, the good third slide not named, no file. Mutation check (the refusal off): caught (1 red). Suite: 939 tests, 0 failures (release-gate).

## [0.11.8] (2026-11-24)
Simple `slides` write their speaker notes. Session 2026-11-23-11-14. Same GCU 2.0.4 baseline; 0.11.7 was installed and checked live but never published, this release carries it. AW 1.32.5 is unchanged and published with it.
- **Found live on 0.11.7:** `write_office` simple slides with `notes` was refused ("the notes slide has no text placeholder for the notes"). The notes code read `slide.notes`, which is null on a new slide (POI creates the notes slide only through `getNotesSlide`), so it never had a placeholder: notes on the simple path were dropped silently in every version before 0.11.7, which made the drop visible.
- **Fix:** the notes slide is created with `ppt.getNotesSlide(slide)` (as GCU's PptxAdapter does) and the notes go into its body placeholder.
- **Live on 0.11.7, passed:** content on a Title Only slide refused naming the slide and layout, no file written; a presentationPlan slide with a title, no layout, notes and a rectangle written.
- **Spec:** `OfficePlanIntegrationSpec` +1: simple slides with titles, content and notes read back all three (red on 0.11.7 with the live refusal). Suite: 940 tests, 0 failures (release-gate).

## [0.11.9] (2026-11-24)
docx sections keep the order the caller gives. Session 2026-11-23-11-14. Same GCU 2.0.4 baseline; 0.11.8 was installed and checked live (simple-slide notes read back) but never published, this release carries it. Joint release with AW 1.32.7.
- **Found live on 0.11.8:** `write_office` docx `content: {Zeta, Alpha, Mid}` came back as Alpha, Mid, Zeta. A JSON object's key order does not survive the tool call -- the keys reach FS (and AW) sorted, before any server code runs (FS's own parsing keeps order), so `{heading: body}` can never carry an order.
- **Fix:** docx `content` also takes an ordered list -- `[{heading, body}, ...]` or `[[heading, body], ...]` (body: text, or a list of bullets) -- written in list order; an entry in neither form, or with a field other than heading/body, is refused by index and nothing is written. The object form still works, in key order.
- **Docs:** help topic `office`: order lives in lists; the docx list form.
- **Spec:** `OfficePlanIntegrationSpec` +1: both list forms keep order (Zeta, Alpha, Mid) with bullets; `{heading, text}` refused naming `text`, no file. Red on 0.11.8 (a list is not a Map). Mutation checks, both caught: the unknown-field refusal off; the [heading, body] form refused. Suite: 941 tests, 0 failures (release-gate).

## [0.12.0] (2026-11-24)
read_office / write_office run on GCU gcu-office's OfficeTools -- the one office implementation FS and AW share. Session 2026-11-24-13-31, decision 499 (Will: "one dependency and one implementation to manage going forward"). GCU baseline 2.1.0. Joint release with AW 1.33.0.
- **Why:** FS had its own POI path for plain-map requests and templates beside the GCU plan path, AW had a third copy of the same code, and the copies drifted (AW received none of FS's fixes). Separately, Spring Boot's BOM downgraded the Hazelcast gcu-cluster asks for: 5.6.0 -> 5.5.0, "selected by rule".
- **Change:** `OfficeDocumentHandler` keeps the tool concerns only -- the allowed-directories check, the format, the response shape -- and calls `OfficeTools`. `OfficePlanBinder` moved into gcu-office (FS passes its path rule). FS has no POI code and no POI dependency of its own: `build.gradle` names `org.softwood:gcu-office:2.1.0` (it brings gcu-taskgraph and POI, full OOXML schemas) and imports `org.softwood:gcu-bom:2.1.0` after Spring Boot's BOM. FS now resolves hazelcast 5.6.0.
- **What a caller sees:** an option the action does not read is refused by name and nothing is written (it used to be ignored). Plain docx sections get real heading styles and list numbering (they were Heading1 in a document that defined no such style, and bullets were "• " text; READ still returns "• item"). A documentPlan / presentationPlan write's `result` is `{path, sections}` / `{path, slidesWritten}`. Atomic writes keep FS 0.9.25's bounded retry, now in GCU OfficeFiles.
- **Survey (installed 0.11.9, before the change):** docx ordered content + list body, documentPlan unknown field refused, pptx Title Only + notes, Title Only with content refused, xlsx write + read -- all green; the acceptance list is claude/SURVEY-2026-11-24-office-acceptance-and-hazelcast.md.
- Suite: 941 tests, 0 failures (gcu-consumer-regression on GCU 2.1.0, run 7a4ace38). `OfficePlanIntegrationSpec` and `OfficeXlsxRoundTripSpec` green through the real tool entry point.

## [0.12.1] (2026-11-24)
GCU 3.0.0 is the new shared baseline. Session 2026-11-24-13-31. Joint release with AW 1.33.1.
- **Why:** GCU 2.1.0 moved the office adapters out of gcu-taskgraph -- a breaking change -- so Will re-versioned it 3.0.0 and made it the baseline. FS's code is unchanged from 0.12.0 (GCU 3.0.0 is 2.1.0's code).
- **build.gradle:** `org.softwood:gcu-office:3.0.0` and `mavenBom 'org.softwood:gcu-bom:3.0.0'` (bump-baseline serverName=gcu; stamp contracts stamp-gcu-dep-fs, stamp-gcu-bom-fs).


## [0.12.2] (2026-12-09)
FS-EXEC-PY: execute action=python follows the machine's PYTHON_HOME instead of a pinned path. Session 2026-12-09-09-50.
- **Why:** Will installed Python 3.15.3 and moved the Machine PYTHON_HOME to it; FS kept running 3.14. Two causes hid each other: build.gradle baked `-Dmcp.script.python-home=C:/python314` into the MCPB launch arguments (a system property beats the `${PYTHON_HOME:}` placeholder), and Claude Desktop starts the extension with a filtered environment in which PATH arrives and PYTHON_HOME does not, so removing the pin alone would not have helped.
- **ExecuteService:** `resolvePythonHome()` -- explicit `mcp.script.python-home` if set, else PYTHON_HOME as Windows persists it (`reg query`, User then Machine), else python on PATH. Resolved on every python call, so changing PYTHON_HOME needs no FS release and no restart.
- **build.gradle:** the python-home pin is removed from `fsJvmArgs`.
- **What a caller sees:** a Python upgrade is an env-var change. A PYTHON_HOME naming a directory with no python.exe is refused by name, as before.
- **Specs:** `ExecuteServicePythonHomeSpec` (6), red first on 0.12.1; mutation-check caught both the resolver bypass (run bd57290c) and a re-added pin (run c7802d17).

## [0.13.0] (2026-12-22)
The latest MCP protocol, and the symbol read made the easy next step. Session 2026-12-22-15-37. Joint release with CS 1.4.0 and AW 1.34.0.
- **MCP 2026-07-28 served beside the older revisions.** Stateless: no initialize; version and client capabilities arrive in `params._meta` on every request. `server/discover`, `resultType` and `serverInfo` on every result, `ttlMs`/`cacheScope` on discover and tools/list, -32022 with the supported list for an unknown version, -32602 for a malformed `_meta`. POST /mcp checks the mirrored headers (-32020, 400), answers an unknown method 404 and mints no transport session. `subscriptions/listen`: on stdio, tool-list changes tagged with the subscription id; over HTTP it agrees to nothing and closes.
- **Older clients see no change.** The era is read from each request. Desktop 19.28495 still opens with initialize at 2025-11-25.
- **Not included:** the skills and tasks extensions, and elicitation. Each needs a decision first (BRIEF-2026-11-27).
- New: `ModernProtocol` (rules, pure) and `ListenSubscriptions`, a copy in each server (decision of 2026-10-23).
- **`next_read` on grep, multi_grep and content search.** The arguments of the symbol read for the first hit inside a method, ready to send back. `in` alone was not acted on: 14 of 269 range reads named a symbol in six weeks. An exception to decision 384 (no advice on a success), approved by Will 2026-12-22.
- **`options.symbol` sends the file to CS locate**, so CS picks this file's copy of a class name that several projects hold. Needs CS 1.4.0; an older CS ignores it.
- Specs: ModernProtocolSpec (26), EnclosingMemberSpec EM-NR1/NR2, SymbolRangeSpec SR-1 extended; red first on 0.12.2. mutation-check b2d75ca6 (next_read dropped) and 7bf23787 (file not sent); both caught and restored.

## [0.14.0] (2026-12-22)
The MCP tasks extension: a background job can be a task the client waits on. Session 2026-12-22-15-37. Joint release with AW 1.35.0.
- **A background `execute` job is an MCP task** (`io.modelcontextprotocol/tasks`, protocol 2026-07-28), whether it was submitted with `async=true` or outran the synchronous wait. `tasks/get`, `tasks/update` and `tasks/cancel` follow it. The task id is the job id.
- **Only for a request that declares the extension.** Any other client gets the job id and polls as before.
- **A finished task carries what `execute` would have answered had the caller waited**: same shape, `grepPattern` and output caps applied, a non-zero exit code included. The formatting is now one method, `finishedResponse`, used by the synchronous path and by tasks; the synchronous answer is unchanged.
- A task lives as long as its job: 30 minutes after it ends, and not past a restart of the FS process that ran it.
- New: `TaskProtocol` and `TaskSource` (copies of AW's), `JobTaskSource`. `ExecuteJob` keeps the caller's options and timeout.
- Specs: JobTaskSourceSpec JT-1..11, red first (17 of 21; the 4 green were the no-task controls), JT-11 with a real command. mutation-check dbb7925d (declaration ignored: JT-3 red) and 834f8cc2 (the caller's options dropped: JT-5 red); both restored.
