package com.softwood.mcp.service

import com.softwood.mcp.config.CommandWhitelistConfig
import groovy.json.JsonOutput
import groovy.transform.CompileDynamic
import spock.lang.Requires
import spock.lang.Specification
import spock.lang.TempDir
import spock.lang.Title

/**
 * FS-EXEC-PY -- execute action=python follows the machine's PYTHON_HOME, not a pin.
 *
 * Observed 2026-12-09: Will installed Python 3.15.3 and pointed the Machine PYTHON_HOME at it.
 * FS kept running 3.14, for two reasons that hid each other:
 *
 *  1. build.gradle baked -Dmcp.script.python-home=C:/python314 into the MCPB manifest, and a
 *     system property beats the ${PYTHON_HOME:} placeholder in application.yml.
 *  2. Claude Desktop starts the extension with a filtered environment: PATH arrives, PYTHON_HOME
 *     does not. So deleting the pin alone would never have made the env var visible.
 *
 * Resolution order now: an explicit mcp.script.python-home (which is also where a PYTHON_HOME in
 * the process environment lands), then PYTHON_HOME as Windows persists it (User, then Machine),
 * then python on PATH.
 *
 * These specs MUST FAIL on today's code.
 */
@Title('ExecuteService -- FS-EXEC-PY python home resolution')
@Requires({ os.windows })
@CompileDynamic
class ExecuteServicePythonHomeSpec extends Specification {

    @TempDir
    File emptyHome

    ExecuteService service
    String workDir = System.getProperty('java.io.tmpdir')
    List<String> asked

    def setup() {
        service = new ExecuteService()
        service.enablePython = true
        service.maxExecutionTimeSeconds = 30
        service.pythonHome = ''
        CommandWhitelistConfig cfg = new CommandWhitelistConfig()
        cfg.initPatterns()
        service.whitelistConfig = cfg
        asked = []
    }

    private static String textOf(def response) {
        return JsonOutput.toJson(response)
    }

    /** sys.prefix of whatever python is first on PATH, or null when there is none. */
    static String pathPythonHome() {
        try {
            Process p = new ProcessBuilder('python', '-c', 'import sys;print(sys.prefix)')
                .redirectErrorStream(true).start()
            String out = p.inputStream.getText('UTF-8').trim()
            p.waitFor()
            return (p.exitValue() == 0 && new File(out, 'python.exe').exists()) ? out : null
        } catch (Exception ignored) {
            return null
        }
    }

    def 'FS-EXEC-PY-1: an explicit python-home wins and the persisted environment is not consulted'() {
        given:
        service.pythonHome = 'D:/explicit/python'
        service.persistedEnvReader = { String name -> asked << name; 'C:/from/registry' }

        expect:
        service.resolvePythonHome() == 'D:/explicit/python'
        asked.isEmpty()
    }

    def 'FS-EXEC-PY-2: with no explicit home, the persisted PYTHON_HOME is the one doPython uses'() {
        given: 'a persisted PYTHON_HOME naming a directory that holds no interpreter'
        service.persistedEnvReader = { String name -> asked << name; emptyHome.absolutePath }

        when:
        def response = service.doPython('print("HELLO")', workDir, 30, null, [:] as Map<String, Object>, 'py-2')
        String out = textOf(response)

        then: 'PYTHON_HOME was asked for, and the refusal names that directory -- python on PATH was not used instead'
        asked == ['PYTHON_HOME']
        out.contains('not found')
        out.contains(emptyHome.name)
        !out.contains('HELLO')
    }

    def 'FS-EXEC-PY-3: neither explicit nor persisted leaves the PATH fallback'() {
        given:
        service.persistedEnvReader = { String name -> asked << name; null }

        expect:
        service.resolvePythonHome() == null
        asked == ['PYTHON_HOME']
    }

    def 'FS-EXEC-PY-4: a blank persisted value is treated as absent'() {
        given:
        service.persistedEnvReader = { String name -> '   ' }

        expect:
        service.resolvePythonHome() == null
    }

    @Requires({ ExecuteServicePythonHomeSpec.pathPythonHome() != null })
    def 'FS-EXEC-PY-5: a script runs under the interpreter the persisted PYTHON_HOME names'() {
        given: 'a real interpreter home (it may contain spaces, e.g. Program Files)'
        String realHome = pathPythonHome()
        service.persistedEnvReader = { String name -> realHome }

        when:
        def response = service.doPython('import sys\nprint("PREFIX=" + sys.prefix.lower().replace(chr(92), "/"))',
            workDir, 30, null, [:] as Map<String, Object>, 'py-5')
        String out = textOf(response)

        then: 'forward slashes on both sides -- the payload is JSON inside JSON, so backslashes arrive multiplied'
        out.contains('PREFIX=' + realHome.toLowerCase().replace('\\', '/'))
    }

    def 'FS-EXEC-PY-6: the MCPB launch arguments do not pin a python home'() {
        given:
        File gradle = new File('build.gradle')
        String text = gradle.exists() ? gradle.text : ''

        expect: 'the anchors are really there, so this cannot pass on an empty or moved file'
        text.contains('def fsJvmArgs')
        text.contains("'-Dmcp.script.enable-python=true'")

        and: 'no launch argument sets mcp.script.python-home'
        !text.contains("'-Dmcp.script.python-home")
    }
}
