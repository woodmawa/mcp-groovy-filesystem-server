package com.softwood.mcp.service

import com.softwood.mcp.config.CommandWhitelistConfig
import com.softwood.mcp.model.McpResponse
import com.softwood.mcp.script.PathConfinementCustomizer
import com.softwood.mcp.script.SecureMcpScript
import groovy.transform.CompileStatic
import groovy.util.logging.Slf4j
import org.codehaus.groovy.control.CompilerConfiguration
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service

import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

/**
 * ExecuteService — handles the execute tool.
 *
 * actions: bash | powershell | groovy | cmd
 *
 * Security: all scripts validated by SecurityService before execution.
 * Timeouts enforced via Process.waitFor with configurable limit.
 *
 * v0.0.7 — Phase 3 Execution + Tools
 */
@Service
@Slf4j
@CompileStatic
class ExecuteService extends AbstractFileService implements ToolHandler {

    /**
     * Every action a caller may pass to this tool, in one place, named by the
     * unknown-action error. Script actions dispatch from the switch in handle();
     * the job_* actions are intercepted before it. A caller sees one tool, so
     * the error names one set.
     *
     * Derived by hand from two dispatch points rather than from them, which is the
     * schema-drift shape practice #195 warns about -- so ExecuteServiceGroovySpec
     * FS-EXEC-4 asserts every name here actually dispatches, which is the half that
     * goes wrong (a name advertised and not handled). Adding a case without adding
     * it here leaves it merely unadvertised.
     */
    static final List<String> VALID_EXECUTE_ACTIONS =
        ['bash', 'powershell', 'groovy', 'cmd', 'python',
         'job_status', 'job_output', 'job_cancel', 'job_list'].asImmutable()

    @Autowired
    SecurityService securityService

    @Autowired
    CommandWhitelistConfig whitelistConfig

    @Autowired
    ExecuteJobRegistry jobRegistry

    @Autowired(required = false)
    PlanGateGuard planGateGuard

    /** FS 0.9.128 (brief 2026-11-07 item 2): a chat's command an approved flow covers is refused FLOW_COVERS. */
    @Autowired(required = false)
    FlowCoversGuard flowCoversGuard

    @Value('${mcp.script.max-execution-time-seconds:60}')
    int maxExecutionTimeSeconds

    /**
     * Chain 18eb7c8d (FS 0.9.69): the default bound for an ASYNC job submitted without
     * options.timeout. Before this, async jobs inherited the 60 s synchronous default, so a
     * gradle suite submitted async -- the whole reason async exists -- was killed at the very
     * ceiling it was meant to get out from under. An explicit options.timeout still wins.
     * Not applied to action=groovy: it runs in-process and never goes async (practice 3506),
     * so a 30-minute bound there would only let a blocking call outlive the bridge.
     */
    @Value('${mcp.script.max-async-execution-time-seconds:1800}')
    int maxAsyncExecutionTimeSeconds

    /**
     * FS 0.9.73 (chain bacfc195): how long a SYNCHRONOUS execute may hold the stdio main thread before it is
     * moved to the background and answered with a job id. Below the ~60 s bridge deadline. SKELETON: unused.
     */
    @Value('${mcp.script.sync-wait-seconds:45}')
    int syncWaitSeconds = 45

    /**
     * WS10-C (FS 0.9.101): how long readers get to finish after the child exits before the output is reported as
     * held open (ProcessWaits). Default is the constant; a field only so ExecuteServiceWedgeSpec WEDGE-1 can prove the
     * held-open path on a short drain. Production never sets it.
     */
    long exitDrainMs = ProcessWaits.EXIT_DRAIN_MS

    @Value('${mcp.script.enable-bash:true}')
    boolean enableBash

    @Value('${mcp.script.enable-powershell:true}')
    boolean enablePowershell

    @Value('${mcp.script.enable-groovy:true}')
    boolean enableGroovy

    @Value('${mcp.script.enable-cmd:true}')
    boolean enableCmd

    @Value('${mcp.script.enable-python:false}')
    boolean enablePython

    /**
     * FS-EXEC-PY: an explicit python home. Left unset in the MCPB launch arguments on purpose -- a
     * system property here beats everything below it, which is how FS stayed on 3.14 after
     * PYTHON_HOME moved to 3.15 (2026-12-09). A PYTHON_HOME in the process environment lands here
     * through application.yml.
     */
    @Value('${mcp.script.python-home:}')
    String pythonHome

    /**
     * FS-EXEC-PY: reads one environment variable as Windows PERSISTS it. Claude Desktop starts this
     * process with a filtered environment (PATH arrives, PYTHON_HOME does not), so System.getenv
     * cannot see it. A field so a spec can stand in for the registry.
     */
    Closure<String> persistedEnvReader = { String name -> readWindowsPersistedEnv(name) }

    /** The python home to use, or null to fall back to python on PATH. */
    String resolvePythonHome() {
        if (pythonHome != null && pythonHome.trim()) return pythonHome.trim()
        String persisted = persistedEnvReader != null ? persistedEnvReader.call('PYTHON_HOME') : null
        return (persisted != null && persisted.trim()) ? persisted.trim() : null
    }

    /** User scope first, then Machine: the order Windows itself applies when a name is set in both. */
    static String readWindowsPersistedEnv(String name) {
        if (!System.getProperty('os.name', '').toLowerCase().contains('win')) return null
        String sysRoot = System.getenv('SYSTEMROOT') ?: 'C:/Windows'
        File regExe = new File(sysRoot, 'System32/reg.exe')
        String reg = regExe.exists() ? regExe.absolutePath : 'reg'
        List<String> keys = ['HKCU\\Environment',
                             'HKLM\\SYSTEM\\CurrentControlSet\\Control\\Session Manager\\Environment']
        for (String key : keys) {
            try {
                Process p = new ProcessBuilder(reg, 'query', key, '/v', name).redirectErrorStream(true).start()
                p.outputStream.close()
                String out = p.inputStream.getText('UTF-8')
                if (!p.waitFor(5, TimeUnit.SECONDS)) {
                    p.destroyForcibly()
                    continue
                }
                if (p.exitValue() != 0) continue
                for (String line : out.readLines()) {
                    java.util.regex.Matcher m = (line =~ /^\s+\S+\s+REG_(?:EXPAND_)?SZ\s+(.+)$/)
                    if (m.find()) {
                        String v = m.group(1).trim()
                        if (v) return v
                    }
                }
            } catch (Exception e) {
                log.warn('readWindowsPersistedEnv {} from {} failed: {} {}', name, key, e.class.simpleName, e.message)
            }
        }
        return null
    }

    ExecuteService(PathService pathService) {
        super(pathService)
    }

    // -----------------------------------------------------------------------
    // ToolHandler
    // -----------------------------------------------------------------------

    @Override
    List<Map<String, Object>> getToolDefinitions() {
        return [[
            name       : 'execute',
            description: 'Execute scripts or shell commands. Actions: bash|powershell|groovy|cmd|python.\nScripts validated against dangerous patterns. Working directory must be in allowed directories.\nGROOVY IS IN-PROCESS (FS 0.9.50, stated): action=groovy compiles and runs inside the FS JVM. options.workingDir is validated and handed to the script as the binding variable `workingDir` -- it is NOT a chdir, but the sandbox rewrites new File(..) / Paths.get(..) / Path.of(..) so relative names resolve against workingDir and a path outside the allowed directories throws SANDBOX. FileInputStream/FileWriter-style constructors and temp-file factories are refused at compile time. bash/powershell/cmd/python are child processes and DO run in workingDir.\nBASH (FS 0.9.50): the script never travels through argv -- double-quoted phrases with spaces and CRLF line endings are safe; before 0.9.50 `echo "one two"` silently truncated the script at the quote.\nMULTI-LINE: all actions run every line of a multi-line script. Lines execute in order and the LAST command\'s exit code is returned -- a mid-script failure does not abort the rest (same contract as bash -c, which has no set -e). Check state explicitly rather than trusting a single exitCode when a script mutates something. (cmd silently ran only the first line before FS 0.9.11.)\nASYNC: set options.async=true for work that may exceed the ~60s MCP client deadline (gradle builds, full test suites). It returns a jobId immediately instead of blocking -- the deadline is imposed by the client, not by FS, so a longer options.timeout on a BLOCKING call cannot help, and a blocked call also serialises the calls behind it. An async job IS bounded by options.timeout; without one it gets the async default (1800 s), not the 60 s synchronous one (FS 0.9.69). Poll with action=job_status jobId=<id>; tail incrementally with action=job_output jobId=<id> sinceOffset=<nextOffset from the previous read>; stop with action=job_cancel; enumerate with action=job_list. Jobs are retained for 30 minutes after finishing.',
            inputSchema: [
                type      : 'object',
                properties: [
                    action : [type: 'string', enum: VALID_EXECUTE_ACTIONS,
                              description: 'Execution environment, or a job_* action for background jobs (FS-EXEC-2)'],
                    script : [type: 'string', description: 'Script or command to execute'],
                    options: [type: 'object', description: 'workingDir (string), timeout (int seconds, default 60), args (list, groovy only: bound as args), env (map), verbose (bool). IMPORTANT: maxStdout (int chars, default 50000 ~12K tokens): cap stdout in response - set lower to save context window. maxStderr (int chars, default 5000 ~1.2K tokens)',
                              properties: [
                                  workingDir: [type: 'string'],
                                  timeout   : [type: 'integer'],
                                  args      : [type: 'array', items: [type: 'string']],
                                  env       : [type: 'object'],
                                  verbose   : [type: 'boolean', description: 'Set true for full response with action/durationMs. Default: compact (success/exitCode/stdout/stderr only)'],
                                  maxStdout   : [type: 'integer', description: 'Max chars of stdout to return (default 50000)'],
                                  maxStderr   : [type: 'integer', description: 'Max chars of stderr to return (default 5000)'],
                                  grepPattern : [type: 'string', description: 'Java regex applied to stdout lines after execution. Only matching lines returned. Supports full Java regex including | alternation, e.g. "foo|bar", "RequestBuilder\\.class$".'],
                                  async       : [type: 'boolean', description: 'FS-EXEC-2: run in the background and return a jobId immediately. Use for anything that may exceed the ~60s client deadline. The job is still bounded by options.timeout; without one an async job gets the async default (1800 s, FS 0.9.69), not the 60 s synchronous one. Not for action=groovy, which always runs in-process.'],
                                  jobId       : [type: 'string', description: 'Job id, for job_status / job_output / job_cancel.'],
                                  intent      : [type: 'string', description: 'FS 0.9.38: one sentence on what this build/git call is for. PLAN-GATE selects the practices it shows on the command plus this.'],
                planAck     : [type: 'string', description: PlanGateGuard.PLAN_ACK_DESCRIPTION],
                                  flowAck     : [type: 'string', description: FlowCoversGuard.FLOW_ACK_DESCRIPTION],
                                  sinceOffset : [type: 'integer', description: 'job_output: resume reading stdout from this character offset. Pass the nextOffset returned by the previous job_output call to tail without re-sending output you already have.']
                              ]]
                ],
                // script is required for the executor actions but meaningless for job_* ones,
                // which are rejected before validation if it is demanded here.
                required  : ['action']
            ]
        ]] as List<Map<String, Object>>
    }

    @Override
    boolean canHandle(String toolName) { toolName == 'execute' }

    @Override
    McpResponse handleToolCall(String toolName, Map<String, Object> arguments, Object requestId) {
        try {
            String action  = arguments.action as String
            String script  = arguments.script as String
            Map<String, Object> options = (arguments.options as Map<String, Object>) ?: [:] as Map<String, Object>

            // FS-EXEC-2: job actions carry no script and no working directory, so they must be
            // handled before script/path validation rejects them for lacking both.
            if (action in ['job_status', 'job_output', 'job_cancel', 'job_list']) {
                return handleJobAction(action, options, requestId)
            }

            // FS 0.9.47: refuse an unknown action HERE, for the same reason the job actions
            // are handled above -- everything below resolves and validates a working directory,
            // so a typo'd action was being refused for a path it never needed. The spec that
            // proves this error text could not even reach it until this moved.
            if (!(action in VALID_EXECUTE_ACTIONS)) {
                return McpResponse.toolError(requestId,
                    "Unknown execute action: '${action}'. Valid actions: " +
                    "${VALID_EXECUTE_ACTIONS.join('|')}")
            }

            String workingDir = options.workingDir as String ?: activeProjectRoot ?: allowedDirectories[0]
            boolean goesAsync = options.async && action != 'groovy'
            int timeout       = (options.timeout as Integer) ?:
                                (goesAsync ? maxAsyncExecutionTimeSeconds : maxExecutionTimeSeconds)

            // Normalize and validate working dir
            workingDir = pathService.normalizePath(workingDir)
            // Normalize and validate working dir
            workingDir = pathService.normalizePath(workingDir)
            if (!isPathAllowed(workingDir)) {
                String allowed = allowedDirectories.join(', ')
                throw new SecurityException("Working directory '${sanitize(workingDir)}' is not in the allowed list. Allowed directories: ${allowed}")
            }

            // Security validation -- pass executor type for per-executor pattern rules
            securityService.validateScript(script, workingDir, action)

            // optimised-learning WS1-D: a script that cannot do what was meant is refused before it runs, and before
            // PLAN-GATE so it costs no gate (ScriptLint, ScriptLintSpec, ExecuteServiceDispatchSpec FS-EXEC-OL-1/2).
            Map<String, Object> lint = ScriptLint.check(action, script)
            if (lint.get('refusal')) return McpResponse.toolError(requestId, lint.get('refusal') as String)
            List<String> lintWarnings = (lint.get('warnings') ?: []) as List<String>

            // FS 0.9.128: FLOW_COVERS first -- a command a flow covers is refused before PLAN-GATE shows it practices.
            String flowRefusal = flowCoversGuard?.check(script, workingDir, options?.flowAck as String)
            if (flowRefusal) return McpResponse.toolError(requestId, flowRefusal)

            // FS 0.9.37 C1: PLAN-GATE on the first build/git call per repo this session.
            String planRefusal = planGateGuard?.checkExecute(script, workingDir, options.intent as String, options?.planAck as String)
            if (planRefusal) return McpResponse.toolError(requestId, planRefusal)

            // Extract env overrides from options (was previously silently ignored)
            Map<String, String> envOverrides = options.env ? (options.env as Map<String, String>) : null

            switch (action) {
                case 'bash'      : return withLintWarnings(doBash(script, workingDir, timeout, envOverrides, options, requestId), lintWarnings)
                case 'powershell': return withLintWarnings(doPowershell(script, workingDir, timeout, envOverrides, options, requestId), lintWarnings)
                case 'groovy'    : return withLintWarnings(doGroovy(script, workingDir, timeout, options, requestId), lintWarnings)
                case 'cmd'       : return withLintWarnings(doCmd(script, workingDir, timeout, envOverrides, options, requestId), lintWarnings)
                case 'python'    : return withLintWarnings(doPython(script, workingDir, timeout, envOverrides, options, requestId), lintWarnings)
                default:
                    // FS 0.9.47: NAME THE VALID SET. file_read has always done this and
                    // file_write was given it in 0.9.46; execute was the last one guessing.
                    // Four probe calls were spent this session discovering 'cmd' against a
                    // server that knew the answer and would not say it.
                    return McpResponse.toolError(requestId,
                        "Unknown execute action: '${action}'. Valid actions: " +
                        "${VALID_EXECUTE_ACTIONS.join('|')}")
            }
        } catch (SecurityException e) {
            log.warn("execute security violation: {}", sanitize(e.message))
            return McpResponse.toolError(requestId, "Security error: ${sanitize(e.message)}")
        } catch (Exception e) {
            log.error("execute error: {}", sanitize(e.message))
            return McpResponse.toolError(requestId, sanitize(e.message))
        }
    }

    // -----------------------------------------------------------------------
    // Actions
    // -----------------------------------------------------------------------

    protected McpResponse doBash(String script, String workingDir, int timeout,
                               Map<String, String> envOverrides, Map<String, Object> options, Object requestId) {
        if (!enableBash) return McpResponse.toolError(requestId, "Bash execution is disabled")
        if (!whitelistConfig.isBashAllowed(script)) {
            log.warn("Bash script rejected by whitelist/blacklist config")
            return McpResponse.toolError(requestId, "Bash command not permitted by whitelist configuration")
        }
        // FS-EXEC-6 (0.9.50): NEVER put the script itself into argv. ['bash','-c',script]
        // hands the script to ProcessBuilder, which on Windows wraps it in double quotes for
        // the child's command line and does not escape the quotes INSIDE it. An inner quote
        // adjacent to whitespace closes the wrapper early: `echo "one two"` reached bash as
        // `echo "one` and the remainder arrived as positional parameters. bash printed `one`,
        // exited 0, and everything after the phrase -- a file write, a git commit -- never
        // ran. `echo "one"; echo "two"` was fine, which is why forty versions of specs missed it
        // and why today's stats read execute:cmd 94 / execute:bash 8.
        //
        // doPowershell/doCmd/doPython write a temp file for this class of problem, but bash on
        // this machine is WSL's and a Windows temp path is not a bash path. Base64 sidesteps
        // both problems: the token contains no quote, space or backslash, so argv cannot split
        // it, and no path crosses the boundary. The pipeline's exit status is the inner bash's.
        // Scripts that READ STDIN would consume their own text -- a temp file is used for those
        // and for anything too large for a Windows command line.
        // CRLF -> LF: bash treats a trailing \r as part of the last token on the line, so a
        // Windows-authored script `echo done > out.txt\r\n` creates a file named `out.txt\r`.
        // Spec FS-EXEC-6b found this on the first run after the argv fix. doCmd does the
        // reverse normalisation for its shell; this is the same rule facing the other way.
        String body = script.replaceAll('\\r\\n', '\n')
        String b64 = Base64.encoder.encodeToString(body.getBytes('UTF-8'))
        boolean readsStdin = (body =~ /(^|[^\w])read\s/).find() || body.contains('/dev/stdin') || body.contains('<&0')
        List<String> cmd
        File tempScript = null
        if (b64.length() > 20000 || readsStdin) {
            tempScript = File.createTempFile('mcp-sh-', '.sh')
            tempScript.text = body
            // Forward slashes and no quoting: a temp path has no spaces on this platform's
            // default temp dir, and wslpath translates it for WSL while git-bash takes it as is.
            String p = tempScript.absolutePath.replace('\\', '/')
            cmd = ['bash', '-c', "bash \$(wslpath -u ${p} 2>/dev/null || echo ${p})".toString()]
        } else {
            cmd = ['bash', '-c', "echo ${b64} | base64 -d | bash".toString()]
        }
        return runProcess(cmd, workingDir, timeout, 'bash', requestId, envOverrides, options, tempScript)
    }

    // protected, not private: @CompileStatic private methods are unreachable from a
    // @CompileDynamic Spock spec even in the same package (practice #1166 seam 2).
    // Seam added for ExecuteServiceNativeCommandSpec (FS-EXEC-PATHEXT).
    /** X74: appended to every powershell temp script -- see doPowershell. Single quotes: Groovy must not interpolate $. */
    static final String PS_EXIT_TRAILER = '\r\nif (-not $? -and $LASTEXITCODE) { exit $LASTEXITCODE }\r\n'

    protected McpResponse doPowershell(String script, String workingDir, int timeout,
                                    Map<String, String> envOverrides, Map<String, Object> options, Object requestId) {
        if (!enablePowershell) return McpResponse.toolError(requestId, "PowerShell execution is disabled")
        if (!whitelistConfig.isPowershellAllowed(script)) {
            log.warn("PowerShell script rejected by whitelist/blacklist config")
            return McpResponse.toolError(requestId, "PowerShell command not permitted by whitelist configuration")
        }
        // Always write script to a temp .ps1 file and invoke via -File.
        // Passing scripts via -Command mangles multi-line scripts, backtick escapes,
        // and regex string literals during MCP JSON serialisation -> ProcessBuilder arg passing.
        // -File bypasses all of that: PowerShell reads the file directly, no quoting issues.
        // FS-EXEC-2: runProcess owns the temp file's lifetime from here. An async job outlives
        // this method, so deleting the script in a finally block here destroyed it before the
        // background job could run it.
        File tempScript = File.createTempFile('mcp-ps-', '.ps1')
        // FS 0.9.104 (X74, chain ae8b7c25): a -File script exits 0 at its end unless it calls exit
        // itself, so a failing LAST native command (gradlew.bat BUILD FAILED) was reported as exit 0.
        // The trailer exits with that code only when the last statement failed AND a native exit code
        // exists: an explicit `exit N` never reaches it, a succeeding last command leaves $? true, and a
        // cmdlet's non-terminating error keeps reporting 0 as before. ExecutePowershellExitCodeSpec.
        tempScript.text = script + PS_EXIT_TRAILER
        // -InputFormat None: ProcessBuilder hands powershell a stdin pipe that is never written
        // to and never closed. Without this, PowerShell negotiates input on that dead pipe.
        List<String> cmd = ['powershell', '-NoProfile', '-NonInteractive', '-InputFormat', 'None',
                            '-ExecutionPolicy', 'Bypass', '-File', tempScript.absolutePath]
        return runProcess(cmd, workingDir, timeout, 'powershell', requestId, envOverrides, options, tempScript)
    }

    // protected, not private: @CompileStatic private methods are unreachable from a
    // @CompileDynamic Spock spec even in the same package (practice #1166 seam 2).
    protected McpResponse doCmd(String script, String workingDir, int timeout,
                             Map<String, String> envOverrides, Map<String, Object> options, Object requestId) {
        if (!enableCmd) return McpResponse.toolError(requestId, "CMD execution is disabled")
        if (!whitelistConfig.isCmdAllowed(script)) {
            log.warn("CMD script rejected by whitelist/blacklist config")
            return McpResponse.toolError(requestId, "CMD command not permitted by whitelist configuration")
        }
        // FS-EXEC-1: `cmd /c <script>` accepts a SINGLE command. Every line after the first was
        // discarded SILENTLY -- exitCode 0 plus the first command's stdout, indistinguishable
        // from full success. It cost a real `git commit` (observation 9881): the preceding
        // `git add` ran, the commit vanished, and the follow-up push said "Everything
        // up-to-date", which was true and read like success.
        //
        // doPowershell and doPython already write the script to a temp file for exactly this
        // class of problem, each with a comment saying so. cmd never got the same treatment.
        //
        // Semantics: all lines run in order and the LAST command's exit code is returned --
        // the same contract as `bash -c` here, which has no `set -e`. A mid-script failure does
        // not abort the remaining lines.
        // FS-EXEC-2: see doPowershell -- runProcess owns the temp file.
        File tempScript = File.createTempFile('mcp-cmd-', '.cmd')
        // @echo off, or the interpreter echoes each command into stdout beside its output.
        // CRLF: batch files are line-oriented and LF-only files misparse on some shells.
        String body = script.replaceAll('\r?\n', '\r\n')
        tempScript.text = '@echo off\r\n' + body
        List<String> cmd = ['cmd', '/c', tempScript.absolutePath]
        return runProcess(cmd, workingDir, timeout, 'cmd', requestId, envOverrides, options, tempScript)
    }

    private McpResponse doPython(String script, String workingDir, int timeout,
                                  Map<String, String> envOverrides, Map<String, Object> options,
                                  Object requestId) {
        if (!enablePython) {
            return McpResponse.toolError(requestId, 'Python execution is disabled. Set mcp.script.enable-python=true and ensure PYTHON_HOME is configured.')
        }

        // FS-EXEC-PY: explicit mcp.script.python-home, else PYTHON_HOME as Windows persists it, else PATH.
        // Resolved on every call, so a changed PYTHON_HOME takes effect without a restart.
        String interpreter
        String resolvedHome = resolvePythonHome()
        if (resolvedHome) {
            // Normalise separators -- the value may arrive with backslashes or forward slashes
            String home = resolvedHome.replace('\\', '/')
            while (home.endsWith('/')) home = home.substring(0, home.length() - 1)
            interpreter = "${home}/python.exe"
            File exe = new File(interpreter)
            if (!exe.exists()) {
                return McpResponse.toolError(requestId, "Python interpreter not found at PYTHON_HOME: ${sanitize(resolvedHome)}. " +
                    "Expected: ${sanitize(interpreter)}")
            }
        } else {
            // No PYTHON_HOME anywhere -- warn but attempt PATH fallback
            log.warn('PYTHON_HOME not set (mcp.script.python-home, User or Machine environment); ' +
                     'attempting PATH fallback for python.')
            interpreter = 'python'
        }

        // Always write script to a temp .py file and invoke via the file path.
        // Passing scripts via '-c' mangles curly braces and other shell-special characters
        // during ProcessBuilder argument passing on Windows (Groovy GString / shell escaping).
        // Writing to a temp file bypasses all quoting issues: Python reads the file directly.
        // FS-EXEC-2: see doPowershell -- runProcess owns the temp file.
        File tempScript = File.createTempFile('mcp-py-', '.py')
        tempScript.text = script
        List<String> cmd = [interpreter, tempScript.absolutePath]
        return runProcess(cmd, workingDir, timeout, 'python', requestId, envOverrides, options, tempScript)
    }

    private McpResponse doGroovy(String script, String workingDir, int timeout,
                                 Map<String, Object> options, Object requestId) {
        if (!enableGroovy) return McpResponse.toolError(requestId, "Groovy execution is disabled")

        long start = System.currentTimeMillis()
        try {
            CompilerConfiguration config = new CompilerConfiguration()
            config.scriptBaseClass = SecureMcpScript.name
            // FS 0.9.51 FS-GS: the sandbox. Rewrites new File / Paths.get / Path.of into the
            // confined DSL helpers and refuses unconfinable stream constructors at compile time.
            config.addCompilationCustomizers(new PathConfinementCustomizer())

            Binding binding = new Binding()
            binding.setVariable('workingDir', workingDir)
            binding.setVariable('args', (options.args as List<String>) ?: [])
            binding.setVariable('__allowedDirs', new ArrayList<String>(allowedDirectories ?: [] as List<String>))

            GroovyShell shell = new GroovyShell(this.class.classLoader, binding, config)
            // FS 0.9.51: options.timeout was accepted and never applied here -- evaluate ran
            // unbounded on the caller's thread while executeWithTimeout sat unused one service
            // over. A script that hangs now returns 'Execution timed out after Ns'.
            Object result = securityService.executeWithTimeout("groovy-${requestId}".toString(),
                { -> shell.evaluate(script) } as java.util.concurrent.Callable<Object>, timeout)

            long durationMs = System.currentTimeMillis() - start

            // FS 0.9.47 FS-EXEC-3: READ THE BUFFER BACK.
            //
            // This used to be result.toString() and nothing else -- the script's last expression.
            // SecureMcpScript.println writes into the scriptOutput binding, and doGroovy threw it
            // away unread, so the whole output-capture mechanism the base class exists to provide
            // produced nothing. That is the SECOND defect and it survives a fix to the first: with
            // getScriptOutput made protected, println works and its output still vanished.
            //
            // Printed lines first, then the return value if there is one, so neither is lost.
            List<String> printed = binding.hasVariable('scriptOutput') ?
                ((binding.getVariable('scriptOutput') ?: []) as List<String>) : ([] as List<String>)
            String returned = result != null ? result.toString() : ''
            List<String> parts = new ArrayList<String>()
            if (printed) parts.addAll(printed)
            if (returned) parts.add(returned)
            String output = parts ? sanitize(parts.join(System.lineSeparator())) : ''

            log.info("Groovy script executed in {}ms, workingDir={}", durationMs, workingDir)
            if (isWriteCompact(options)) {
                return textResponse(requestId, [success: true, output: output])
            }
            return textResponse(requestId, [
                action    : 'groovy',
                success   : true,
                output    : output,
                durationMs: durationMs
            ])
        } catch (Exception e) {
            long durationMs = System.currentTimeMillis() - start
            log.warn("Groovy script failed: {}", sanitize(e.message))
            if (isWriteCompact(options)) {
                return textResponse(requestId, [success: false, error: sanitize(e.message)])
            }
            return textResponse(requestId, [
                action    : 'groovy',
                success   : false,
                error     : sanitize(e.message),
                durationMs: durationMs
            ])
        }
    }

    // -----------------------------------------------------------------------
    // Process runner
    // -----------------------------------------------------------------------

    private McpResponse runProcess(List<String> cmd, String workingDir, int timeout,
                                   String action, Object requestId,
                                   Map<String, String> envOverrides = null,
                                   Map<String, Object> options = null,
                                   File tempScript = null) {
        int maxStdout        = (options?.maxStdout as Integer) ?: 50000
        int maxStderr        = (options?.maxStderr as Integer) ?: 5000
        String grepPattern   = options?.grepPattern as String

        // FS-EXEC-2: async submit. The ~60s MCP-client deadline is not ours to raise, so for
        // long work we stop blocking underneath it -- return a job id now, poll cheaply later.
        if (options?.async) {
            return submitAsyncJob(cmd, workingDir, timeout, action, requestId, envOverrides, options, tempScript)
        }

        boolean handedOff = false
        try {
            Map<String, Object> cap
            // FS 0.9.73 (chain bacfc195): the stdio server reads requests on the thread that runs this call, so a
            // synchronous execute that outlives the bridge's ~60 s deadline left every later request unread. It now
            // runs as a job; if it is not done within syncWaitSeconds the caller gets the job id instead.
            if (jobRegistry != null && syncWaitSeconds > 0 && timeout > syncWaitSeconds) {
                String summary = jobSummary(cmd, tempScript)
                ExecuteJob job = jobRegistry.submit(action, summary, workingDir, { ExecuteJob j ->
                    runAndCapture(cmd, workingDir, timeout, action, envOverrides, maxStdout, maxStderr, grepPattern, j)
                } as Closure<Map<String, Object>>)
                // The job deletes the script when it finishes; this call deletes it only if it was never handed off.
                job.tempScript = tempScript
                job.timeoutSec = timeout
                job.options = options
                long until = System.currentTimeMillis() + syncWaitSeconds * 1000L
                while (!job.finished && System.currentTimeMillis() < until) { Thread.sleep(50L) }
                if (!job.finished) {
                    handedOff = true
                    log.info('execute {}: still running after {}s -- moved to background job {}', action, syncWaitSeconds, job.jobId)
                    return textResponse(requestId, [
                        async              : true,
                        moved_to_background: true,
                        jobId              : job.jobId,
                        status             : job.status,
                        action             : action,
                        command            : summary,
                        workingDir         : workingDir,
                        timeoutSec         : timeout,
                        note               : ("still running after ${syncWaitSeconds}s -- moved to the background so this " +
                                              'server keeps answering (the bridge gives up at about 60 s)') as String,
                        hint               : 'Poll with action=job_status jobId=<id>; tail with action=job_output ' +
                                             'jobId=<id> sinceOffset=<n>; stop with action=job_cancel.'
                    ] as Map<String, Object>)
                }
                if (job.result == null) {
                    throw new IllegalStateException(job.error ?: 'execute job ended without a result')
                }
                cap = job.result
            } else {
                cap = runAndCapture(cmd, workingDir, timeout, action, envOverrides, maxStdout, maxStderr, grepPattern, null)
            }
            return finishedResponse(requestId, cap, action, workingDir, timeout, options)
        } catch (Exception e) {
            log.error("execute {} failed: {}", action, sanitize(e.message))
            return failedResponse(requestId, e.message)
        } finally {
            if (!handedOff) { tempScript?.delete() }
        }
    }

    private McpResponse failedResponse(Object requestId, String message) {
        return textResponse(requestId, [
            success   : false,
            error     : sanitize(message),
            durationMs: 0
        ])
    }

    /** What execute answers for a job that has ended: the answer it would have given had the caller waited. */
    McpResponse jobResponse(ExecuteJob job, Object requestId) {
        if (job.result == null) return failedResponse(requestId, job.error ?: 'execute job ended without a result')
        return finishedResponse(requestId, job.result, job.action, job.workingDir, job.timeoutSec, job.options)
    }

    /** The answer for a command that has run: exit code and output, filtered and capped as the caller asked. */
    private McpResponse finishedResponse(Object requestId, Map<String, Object> cap, String action, String workingDir,
                                         int timeout, Map<String, Object> options) {
        int maxStdout        = (options?.maxStdout as Integer) ?: 50000
        int maxStderr        = (options?.maxStderr as Integer) ?: 5000
        String grepPattern   = options?.grepPattern as String
        boolean compact      = isWriteCompact(options ?: ([:] as Map<String, Object>))

        if (cap.timedOut) {
            return textResponse(requestId, [
                success: false,
                error  : "Process timed out after ${timeout}s"
            ])
        }

        int exitCode     = cap.exitCode as Integer
        long durationMs  = cap.durationMs as Long
        int capturedErr  = cap.capturedErr as Integer
        log.info("execute {}: exitCode={}, duration={}ms, workingDir={}", action, exitCode, durationMs, workingDir)

        String stdoutStr = cap.stdout as String
        if (grepPattern) {
            Pattern gp = Pattern.compile(grepPattern)
            stdoutStr = stdoutStr.readLines().findAll { gp.matcher(it).find() }.join('\n')
            if (stdoutStr) stdoutStr += '\n'
        }
        boolean stdoutTruncated = stdoutStr.length() > maxStdout
        if (stdoutTruncated) stdoutStr = stdoutStr.take(maxStdout)
        String stderrStr = cap.stderr as String
        boolean stderrTruncated = capturedErr >= maxStderr || stderrStr.length() > maxStderr
        if (stderrStr.length() > maxStderr) stderrStr = stderrStr.take(maxStderr)
        String streamNote = cap.streamNote as String

        // FS 0.9.16: an unread stream is not an empty one. If a reader died or was abandoned
        // we cannot claim to know what the child printed, so success is withheld and the
        // reason is carried in EVERY response shape -- compact included, because compact is
        // the shape most callers actually read, and a guard only present in the verbose form
        // is a guard most callers never see.
        boolean streamsOk  = (cap.streamsOk != false)
        String streamError = cap.streamError as String
        if (!streamsOk) {
            log.warn("execute {}: stream capture incomplete -- {}", action, streamError)
        }

        if (compact) {
            Map<String, Object> cr = [success: exitCode == 0 && streamsOk, exitCode: exitCode,
                                      stdout: stdoutStr, stderr: stderrStr] as Map<String, Object>
            if (stdoutTruncated) cr.stdout_truncated = true
            if (stderrTruncated) cr.stderr_truncated = true
            if (streamError) cr.stream_error = streamError
            if (streamNote) cr.stream_note = streamNote
            return textResponse(requestId, cr)
        }
        Map<String, Object> er = [action: action, success: exitCode == 0 && streamsOk, exitCode: exitCode,
                                  stdout: stdoutStr, stderr: stderrStr, durationMs: durationMs] as Map<String, Object>
        if (stdoutTruncated) er.stdout_truncated = true
        if (stderrTruncated) er.stderr_truncated = true
        if (streamError) er.stream_error = streamError
        if (streamNote) er.stream_note = streamNote
        return textResponse(requestId, er)
    }

    /**
     * Run the process and stream both streams into buffers.
     *
     * Shared by the synchronous path and by background jobs so there is exactly one copy of the
     * draining logic -- the child blocks if a pipe fills, so this must never be duplicated
     * carelessly. When {@code job} is non-null, output is mirrored into it as it arrives so a
     * caller can tail a running build, and the Process is registered so it can be cancelled.
     */
    /**
     * The PATHEXT a Windows child needs in order to run native executables at all.
     * Standard Windows default; extras found in the inherited value are appended, not discarded.
     */
    private static final String BASE_PATHEXT = '.COM;.EXE;.BAT;.CMD;.VBS;.JS;.WS;.MSC'

    /**
     * FS 0.9.15 FS-EXEC-PATHEXT -- repair an inherited PATHEXT that cannot run executables.
     *
     * <p>Observed live 2026-09-02: this server inherited {@code PATHEXT=.CPL}. With {@code .EXE}
     * absent, PowerShell classifies {@code git.exe} as a DOCUMENT rather than an application and
     * hands it to file-association activation instead of running it. The failure is silent in
     * every channel: {@code $LASTEXITCODE} is never set, {@code $?} stays True, {@code $Error} is
     * empty, stdout and stderr are empty, and the process exits 0. An empty
     * {@code git status --porcelain} then reads as a CLEAN TREE, and a push check comparing
     * {@code git rev-parse HEAD} with {@code origin/&lt;branch&gt;} compares two empty strings and
     * passes. cmd.exe was immune because it normalises PATHEXT itself rather than trusting what
     * it inherits.</p>
     *
     * <p>Applied AFTER envOverrides, and only when the effective value is unusable, so a caller
     * who passes a working PATHEXT keeps exactly that one. Existing entries are preserved rather
     * than replaced -- the inherited value may be wrong without being worthless.
     * See ExecuteServiceNativeCommandSpec.</p>
     */
    @groovy.transform.CompileDynamic
    private static void repairPathExt(Map<String, String> env) {
        if (!System.getProperty('os.name', '').toLowerCase().contains('win')) return
        String key = env.keySet().find { it?.equalsIgnoreCase('PATHEXT') } ?: 'PATHEXT'
        String current = env.get(key) ?: ''
        List<String> entries = current.split(';').collect { it.trim() }.findAll { it }
        boolean usable = entries.any { it.equalsIgnoreCase('.EXE') }
        if (usable) return
        List<String> base = BASE_PATHEXT.split(';').toList()
        List<String> extras = entries.findAll { String e -> !base.any { it.equalsIgnoreCase(e) } }
        String repaired = (base + extras).join(';')
        env.put(key, repaired)
        log.warn('ExecuteService: inherited PATHEXT [{}] cannot run executables (.EXE absent); ' +
                 'repaired to [{}] for the child process', current, repaired)
    }

    /**
     * FS 0.9.16 -- per-stream drain outcome.
     *
     * <p>Before this, a reader thread that died mid-drain left an empty StringBuilder and nothing
     * recorded the death, so the call returned exitCode 0 with empty stdout: indistinguishable
     * from a command that legitimately printed nothing. That is the same shape as the PATHEXT
     * defect one layer up, and the same shape as catch(Exception ignored) around a counter --
     * the failure presents as a legitimate zero.</p>
     */
    private static class StreamState {
        volatile String  error    = null
        volatile boolean complete = false
    }

    /**
     * The drain loop, as a seam.
     *
     * <p>protected, not private: a @CompileStatic private method is unreachable from a
     * @CompileDynamic Spock spec even in the same package (practice #1166 seam 2). Without a
     * seam there is no way to force a reader failure, which is exactly why the swallow below
     * went uncovered -- the condition could not be constructed in a test.</p>
     */
    protected void pumpStream(InputStream stream, Closure<?> onLine) {
        stream.eachLine { String line -> onLine.call(line) }
    }

    private Map<String, Object> runAndCapture(List<String> cmd, String workingDir, int timeout,
                                              String action, Map<String, String> envOverrides,
                                              int maxStdout, int maxStderr, String grepPattern,
                                              ExecuteJob job) {
        long start = System.currentTimeMillis()
        Process process = null
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd)
            pb.directory(new File(workingDir))
            pb.redirectErrorStream(false)
            if (envOverrides) pb.environment().putAll(envOverrides)
            repairPathExt(pb.environment())

            process = pb.start()
            if (job) job.process = process

            StringBuilder stdout = new StringBuilder()
            StringBuilder stderr = new StringBuilder()
            int capturedOut = 0
            int capturedErr = 0

            // A job tails live, so it is never capped during collection -- job_output applies
            // caps at read time instead. The sync path keeps the original cap-in-loop guard.
            boolean uncapped = (grepPattern != null) || (job != null)

            Process p = process
            StreamState outState = new StreamState()
            StreamState errState = new StreamState()
            Thread stdoutThread = Thread.ofVirtual().start({
                try {
                    pumpStream(p.inputStream) { String line ->
                        if (uncapped || capturedOut < maxStdout) {
                            String s = sanitize(line)
                            stdout.append(s).append('\n')
                            capturedOut += s.length() + 1
                            if (job) job.appendStdout(s + '\n')
                        }
                    }
                    outState.complete = true
                } catch (Throwable t) {
                    // Recorded, never swallowed. Throwable rather than Exception: an Error in a
                    // virtual thread would otherwise vanish just as quietly.
                    outState.error = t.class.simpleName + ': ' + (t.message ?: 'no message')
                }
            })
            Thread stderrThread = Thread.ofVirtual().start({
                try {
                    pumpStream(p.errorStream) { String line ->
                        if (uncapped || capturedErr < maxStderr) {
                            String s = sanitize(line)
                            stderr.append(s).append('\n')
                            capturedErr += s.length() + 1
                            if (job) job.appendStderr(s + '\n')
                        }
                    }
                    errState.complete = true
                } catch (Throwable t) {
                    errState.error = t.class.simpleName + ': ' + (t.message ?: 'no message')
                }
            })

            // FS 0.9.73 (chain bacfc195): ONE deadline for the child and its readers, a short drain once the child
            // has exited, and the whole tree killed on timeout. Before this each reader was joined for the full
            // remaining budget in turn, on the stdio thread: a Gradle daemon holding the pipe made a 300 s timeout
            // last 494 s and wedged the server.
            ProcessWaits.Outcome waited = ProcessWaits.await(process, [stdoutThread, stderrThread] as List<Thread>,
                    start + timeout * 1000L, exitDrainMs)
            boolean finished = waited.finished

            // A reader still alive after the drain is held open by something the command started (the command
            // itself has exited): stated, not counted as a failed read. A reader that THREW is still an error.
            String streamNote = waited.heldOpen ? ProcessWaits.HELD_OPEN_NOTE : null
            List<String> streamErrors = [outState.error, errState.error].findAll { it } as List<String>
            boolean streamsOk = streamErrors.isEmpty() &&
                    (waited.heldOpen || (outState.complete && errState.complete))

            if (!finished) {
                return [timedOut: true, durationMs: System.currentTimeMillis() - start,
                        stdout: stdout.toString(), stderr: stderr.toString(),
                        capturedOut: capturedOut, capturedErr: capturedErr] as Map<String, Object>
            }

            return [timedOut    : false,
                    exitCode    : process.exitValue(),
                    // success now requires that we actually READ the streams. An exit code is
                    // evidence the child finished, not evidence we know what it said.
                    success     : process.exitValue() == 0 && streamsOk,
                    streamsOk   : streamsOk,
                    streamError : streamErrors.isEmpty() ? null : streamErrors.join('; '),
                    streamNote  : streamNote,
                    durationMs  : System.currentTimeMillis() - start,
                    stdout      : stdout.toString(),
                    stderr      : stderr.toString(),
                    capturedOut : capturedOut,
                    capturedErr : capturedErr] as Map<String, Object>
        } catch (Exception e) {
            ProcessWaits.killTree(process)
            throw e
        }
    }

    /**
     * FS 0.9.94: what a job is, for job_list and AW progress. The argv of a script action is the shell plus a temp
     * file path -- it names nothing (measured 2026-10-14: "powershell ... -File ...\mcp-ps-9602718752786609684.ps1").
     * So: the script's first non-blank line, clipped to 120 characters, with "(+N lines)" for the rest. The argv,
     * as before, when there is no readable script file.
     */
    static String jobSummary(List<String> cmd, File tempScript) {
        try {
            if (tempScript != null && tempScript.isFile()) {
                List<String> lines = tempScript.getText('UTF-8').readLines()*.trim().findAll { String l -> l }
                if (lines) {
                    String first = sanitize(lines[0])
                    String more = lines.size() > 1 ? " (+${lines.size() - 1} lines)".toString() : ''
                    String out = first + more
                    return out.length() > 120 ? out.substring(0, 120) : out
                }
            }
        } catch (Exception ignored) { /* fall back to the argv */ }
        return sanitize(cmd.join(' ')).take(200)
    }

    /** FS-EXEC-2: register the work as a background job and return its id immediately. */
    private McpResponse submitAsyncJob(List<String> cmd, String workingDir, int timeout,
                                       String action, Object requestId,
                                       Map<String, String> envOverrides, Map<String, Object> options,
                                       File tempScript = null) {
        int maxStdout      = (options?.maxStdout as Integer) ?: 50000
        int maxStderr      = (options?.maxStderr as Integer) ?: 5000
        String summary     = jobSummary(cmd, tempScript)
        ExecuteJob job = jobRegistry.submit(action, summary, workingDir, { ExecuteJob j ->
            runAndCapture(cmd, workingDir, timeout, action, envOverrides,
                          maxStdout, maxStderr, null, j)
        } as Closure<Map<String, Object>>)
        // The job outlives this call, so it owns the script file and deletes it on completion.
        job.tempScript = tempScript
        job.timeoutSec = timeout
        job.options = options

        Map<String, Object> submitted = [
            async     : true,
            jobId     : job.jobId,
            status    : job.status,
            action    : action,
            command   : summary,
            workingDir: workingDir,
            timeoutSec: timeout,
            hint      : 'Poll with action=job_status jobId=<id>; tail with action=job_output ' +
                        'jobId=<id> sinceOffset=<n>; stop with action=job_cancel.'
        ] as Map<String, Object>
        // FS 0.9.98: say so at once when this job's events cannot reach AW progress.
        Map<String, Object> h = jobRegistry.eventHealth()
        if (h != null) submitted.aw_events = h
        return textResponse(requestId, submitted)
    }

    /** FS-EXEC-2: status / incremental output / cancel / list for background jobs. */
    private McpResponse handleJobAction(String action, Map<String, Object> options, Object requestId) {
        String jobId = options?.jobId as String

        if (action == 'job_list') {
            List<Map<String, Object>> rows = jobRegistry.list().collect { ExecuteJob j -> j.statusMap() }
            Map<String, Object> listed = [jobs: rows, count: rows.size()] as Map<String, Object>
            Map<String, Object> h = jobRegistry.eventHealth()
            if (h != null) listed.aw_events = h
            return textResponse(requestId, listed)
        }

        if (!jobId) return McpResponse.toolError(requestId, "${action} requires options.jobId" as String)
        ExecuteJob job = jobRegistry.get(jobId)
        if (!job) {
            return McpResponse.toolError(requestId,
                "Unknown jobId '${jobId}'. Jobs are retained for 30 minutes after finishing; use action=job_list." as String)
        }

        switch (action) {
            case 'job_status':
                return textResponse(requestId, jobRegistry.statusOf(job))

            case 'job_cancel':
                boolean cancelled = jobRegistry.cancel(jobId)
                Map<String, Object> cm = jobRegistry.statusOf(job)
                cm.cancelled = cancelled
                if (!cancelled) cm.note = 'Job had already finished; nothing to cancel.'
                return textResponse(requestId, cm)

            case 'job_output':
                int sinceOffset = (options?.sinceOffset as Integer) ?: 0
                int maxStdout   = (options?.maxStdout as Integer) ?: 50000
                int maxStderr   = (options?.maxStderr as Integer) ?: 5000
                String out = job.stdoutFrom(sinceOffset)
                String err = job.stderrFrom(0)
                boolean outTrunc = out.length() > maxStdout
                boolean errTrunc = err.length() > maxStderr
                if (outTrunc) out = out.take(maxStdout)
                if (errTrunc) err = err.take(maxStderr)
                Map<String, Object> om = jobRegistry.statusOf(job)
                om.stdout = out
                om.stderr = err
                // nextOffset lets the caller resume exactly where this read stopped.
                om.nextOffset = sinceOffset + out.length()
                if (outTrunc) om.stdout_truncated = true
                if (errTrunc) om.stderr_truncated = true
                return textResponse(requestId, om)

            default:
                return McpResponse.toolError(requestId, "Unknown job action: ${action}" as String)
        }
    }

    /**
     * optimised-learning WS1-D: a ScriptLint warning rides on the response as ONE extra content element
     * ({"lint_warnings":[...]}) -- the run's own payload is not parsed or touched. Unchanged when there is nothing to say.
     */
    static McpResponse withLintWarnings(McpResponse r, List<String> warnings) {
        if (!warnings || !(r?.result instanceof Map)) return r
        Map<String, Object> result = (Map<String, Object>) r.result
        Object content = result.get('content')
        if (!(content instanceof List)) return r
        List<Object> extended = new ArrayList<Object>((List<Object>) content)
        extended.add([type: 'text', text: groovy.json.JsonOutput.toJson([lint_warnings: warnings])] as Map<String, Object>)
        result.put('content', (Object) extended)
        return r
    }

}