package com.softwood.mcp.service

import groovy.transform.CompileDynamic
import groovy.transform.CompileStatic
import groovy.util.logging.Slf4j
import org.softwood.promise.Promise
import org.softwood.promise.PromiseFactory
import org.softwood.promise.core.PromiseConfiguration
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.stereotype.Service

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit

/**
 * FS-EXEC-2 — background execution jobs.
 *
 * <h3>Why this exists</h3>
 * {@code execute} is bounded by a hard ~60s timeout imposed at the MCP client boundary, and
 * {@code options.timeout} does NOT extend it — FS honours that value in
 * {@code process.waitFor}, but the caller has already given up. Worse, the blocked call
 * serialises everything behind it: a cold Gradle compile timed out at the tool boundary while
 * still running, then blocked the next two calls (observation 9821, chain ef8cae5c).
 *
 * The 60s ceiling is not ours to raise. The fix is to stop blocking underneath it: submit the
 * work, return a job id immediately, and let the caller poll cheaply.
 *
 * <h3>Why GCU</h3>
 * {@code org.softwood:GroovyConcurrentUtils} is already an FS dependency and is the async
 * primitive the rest of this platform is built on (AW's TaskGraph runs on the same Promise
 * abstraction). {@link PromiseFactory#executeAsync} gives cancellation and completion state
 * without hand-rolling an executor, and keeps FS consistent with AW rather than inventing a
 * second concurrency model in the same stack.
 */
@Slf4j
@Service
@CompileStatic
class ExecuteJobRegistry {

    /** Jobs are evicted once complete and older than this. */
    static final long RETAIN_COMPLETED_MS = 30L * 60L * 1000L

    /** Hard ceiling on retained jobs; oldest finished jobs are evicted first. */
    static final int MAX_JOBS = 100

    private final Map<String, ExecuteJob> jobs = new ConcurrentHashMap<String, ExecuteJob>()

    private PromiseFactory promiseFactory

    /**
     * FS 0.9.92 P3: told when a job starts and, ONCE, when it ends -- in production {@link AwJobEventClient}, so AW
     * {@code action=progress} sees FS jobs and they outlive this process. Optional and fail-open.
     */
    private volatile JobEventSink jobEventSink
    private final Set<String> finishPosted = ConcurrentHashMap.newKeySet()

    @Autowired(required = false)
    void setJobEventSink(JobEventSink sink) { this.jobEventSink = sink }

    /**
     * FS 0.9.97 -- live output. Every {@code heartbeatMs} a running job whose output has grown since its last report is
     * reported again as 'running' (the sink sends its line count and last line). Silence posts nothing. The tick and
     * the finish post share the job's monitor and the finish is recorded first, so a 'running' can never follow the
     * end -- a late one would make AW show the job running for ever. Test seam: set heartbeatMs before submitting.
     */
    long heartbeatMs = 5000L
    private volatile ScheduledExecutorService ticker
    private final Map<String, Integer> lastBeatLines = new ConcurrentHashMap<String, Integer>()

    private synchronized void ensureHeartbeat() {
        if (ticker != null) return
        ticker = Executors.newSingleThreadScheduledExecutor({ Runnable r ->
            Thread t = new Thread(r, 'fs-job-heartbeat')
            t.daemon = true
            return t
        } as ThreadFactory)
        ticker.scheduleWithFixedDelay({ beat() } as Runnable, heartbeatMs, heartbeatMs, TimeUnit.MILLISECONDS)
    }

    /** Test cleanup; production lets the daemon thread live with the process. */
    synchronized void shutdownHeartbeat() {
        ticker?.shutdownNow()
        ticker = null
    }

    /** One heartbeat over the running jobs. Never throws: a failed tick must not cancel the schedule. */
    void beat() {
        try {
            jobs.values().each { ExecuteJob j ->
                if (j.finished) return
                synchronized (j) {
                    if (finishPosted.contains(j.jobId) || j.finished) return
                    int n = j.lineCount
                    Integer prev = lastBeatLines.get(j.jobId)
                    if (prev != null && prev == n) return
                    lastBeatLines.put(j.jobId, n)
                    postEvent(j, 'running')
                }
            }
        } catch (Throwable t) {
            log.debug('ExecuteJobRegistry: heartbeat tick failed - {}', t.message)
        }
    }

    /**
     * Test seam (practice #1166 seam 1): explicit setter so a @CompileDynamic spec can inject
     * a factory. Production resolves lazily from GCU's static configuration.
     */
    @CompileDynamic
    void setPromiseFactory(PromiseFactory f) { this.promiseFactory = f }

    PromiseFactory getPromiseFactory() {
        if (promiseFactory == null) promiseFactory = PromiseConfiguration.getFactory()
        return promiseFactory
    }

    /**
     * Submit work to run in the background.
     *
     * @param action         executor label (bash|cmd|powershell|python|groovy)
     * @param commandSummary short, sanitised description for listings
     * @param workingDir     resolved working directory
     * @param work           the actual execution; receives the job so it can stream output
     *                       into it and register the Process for cancellation
     * @return the registered job, already running
     */
    ExecuteJob submit(String action, String commandSummary, String workingDir,
                      Closure<Map<String, Object>> work) {
        evict()
        ExecuteJob job = new ExecuteJob(
            jobId         : UUID.randomUUID().toString(),
            action        : action,
            commandSummary: commandSummary,
            workingDir    : workingDir,
            startedAt     : System.currentTimeMillis(),
            // FS 0.9.97 (G2): read HERE, on the request thread -- the work runs on another, where it is gone.
            // FS 0.9.121 (X86 P3-4): a chat's callerSession ARG first, then a flow's declared header -- the same
            // order readActiveSessionId uses. Before this only the header was read, so a chat's async job fell to the
            // claim. ExecuteJobVisibilitySpec JV-1b.
            callerSession : CallerSession.currentArg() ?: AwCallContext.session(),
            awRun         : AwCallContext.run(),
            awNode        : AwCallContext.node()
        )
        jobs.put(job.jobId, job)
        lastBeatLines.put(job.jobId, 0)
        postEvent(job, 'running')
        ensureHeartbeat()
        job.promise = getPromiseFactory().executeAsync({ ->
            try {
                Map<String, Object> result = work.call(job)
                job.result = result   // FS 0.9.73: set before status, so finished implies the result is there
                job.exitCode = result?.exitCode as Integer
                // A timed-out job is not a failed one: the distinction matters to the caller.
                if (job.status == 'running') {
                    job.status = (result?.timedOut) ? 'timeout'
                               : (result?.success) ? 'completed' : 'failed'
                }
                return result
            } catch (Throwable t) {
                // FS 0.9.74: cancel() kills the tree, which usually makes the work throw -- a cancelled job stays cancelled.
                if (job.status == 'running') job.status = 'failed'
                job.error = t.message ?: t.class.simpleName
                log.warn('ExecuteJobRegistry: job {} failed - {}', job.jobId, job.error)
                throw t
            } finally {
                job.finishedAt = System.currentTimeMillis()
                // The job owns its script file (see ExecuteService.submitAsyncJob) precisely
                // because the submitting call has long since returned.
                try { job.tempScript?.delete() } catch (Exception ignored) { }
                postFinish(job)
            }
        } as Closure<Map<String, Object>>)
        log.info('ExecuteJobRegistry: submitted job {} action={} dir={}', job.jobId, action, workingDir)
        return job
    }

    ExecuteJob get(String jobId) { jobId ? jobs.get(jobId) : null }

    /** FS 0.9.98: the event sink's health -- null while job events are reaching AW. Never throws. */
    Map<String, Object> eventHealth() {
        try { return jobEventSink?.health() } catch (Throwable ignored) { return null }
    }

    /** A job's status, plus aw_events when its events are not reaching AW (so progress cannot show it). */
    Map<String, Object> statusOf(ExecuteJob job) {
        Map<String, Object> m = job.statusMap()
        Map<String, Object> h = eventHealth()
        if (h != null) m.aw_events = h
        return m
    }

    /** Newest first. */
    List<ExecuteJob> list() {
        return jobs.values().toList().sort { ExecuteJob a, ExecuteJob b -> b.startedAt <=> a.startedAt }
    }

    /**
     * Cancel a running job. Destroys the OS process first — cancelling only the promise would
     * leave the build running and the caller believing it had stopped.
     */
    boolean cancel(String jobId) {
        ExecuteJob job = jobs.get(jobId)
        if (!job || job.finished) return false
        job.status = 'cancelled'
        // FS 0.9.73: the tree, not just the shell -- the shell's children kept running (and kept its pipes open).
        try { ProcessWaits.killTree(job.process) } catch (Exception ignored) { }
        try { job.promise?.cancel(true) } catch (Exception ignored) { }
        try { job.tempScript?.delete() } catch (Exception ignored) { }
        job.finishedAt = System.currentTimeMillis()
        log.info('ExecuteJobRegistry: cancelled job {}', jobId)
        postFinish(job)
        return true
    }

    /** The end of a job is reported once, by whichever of the work's finally and cancel() gets there first. */
    private void postFinish(ExecuteJob job) {
        synchronized (job) {
            if (finishPosted.add(job.jobId)) postEvent(job, job.status)
        }
        lastBeatLines.remove(job.jobId)
    }

    /** FAIL-OPEN: a job never fails, or waits, because its event could not be reported. */
    private void postEvent(ExecuteJob job, String status) {
        JobEventSink sink = jobEventSink
        if (sink == null) return
        try {
            sink.jobEvent(job, status)
        } catch (Throwable t) {
            log.debug('ExecuteJobRegistry: job event {} for {} dropped - {}', status, job.jobId, t.message)
        }
    }

    /** Drop finished jobs past the retention window, then trim to MAX_JOBS oldest-finished-first. */
    private void evict() {
        long now = System.currentTimeMillis()
        jobs.values().findAll { ExecuteJob j -> j.finished && (now - j.finishedAt) > RETAIN_COMPLETED_MS }
            .each { ExecuteJob j -> jobs.remove(j.jobId); finishPosted.remove(j.jobId) }
        if (jobs.size() >= MAX_JOBS) {
            jobs.values().findAll { ExecuteJob j -> j.finished }
                .sort { ExecuteJob a, ExecuteJob b -> a.finishedAt <=> b.finishedAt }
                .take(Math.max(1, jobs.size() - MAX_JOBS + 1))
                .each { ExecuteJob j -> jobs.remove(j.jobId); finishPosted.remove(j.jobId) }
        }
    }
}

/**
 * One background execution. Mutable fields are written by the executing virtual thread and read
 * by polling MCP calls, hence volatile; the output buffers are guarded by their own monitor.
 */
@CompileStatic
class ExecuteJob {
    String jobId
    String action
    String commandSummary
    String workingDir
    long startedAt

    /** FS 0.9.97 (G2): who started it -- the declared caller session and the AW run/node, when there were any. */
    String callerSession
    String awRun
    String awNode

    /** FS 0.9.97: output so far, kept as it is appended so a heartbeat never rescans the buffer. */
    volatile int lineCount
    volatile String lastLine

    volatile long finishedAt
    volatile String status = 'running'
    volatile Integer exitCode
    volatile String error
    volatile Process process
    /** FS 0.9.73: what the work returned -- read by a synchronous call that waited for it. */
    volatile Map<String, Object> result

    /** How the caller asked for the output (caps, grepPattern), so the finished answer is the one a wait would give. */
    volatile Map<String, Object> options
    volatile int timeoutSec

    /** Temp script backing this job; deleted once the job finishes, not when submit returns. */
    volatile File tempScript

    Promise<Map<String, Object>> promise

    private final StringBuilder stdoutBuf = new StringBuilder()
    private final StringBuilder stderrBuf = new StringBuilder()

    boolean isFinished() { status != 'running' }

    void appendStdout(String s) {
        if (s == null) return
        synchronized (stdoutBuf) {
            stdoutBuf.append(s)
            int nl = 0
            for (int i = 0; i < s.length(); i++) { if (s.charAt(i) == ('\n' as char)) nl++ }
            lineCount += nl
            for (String part : s.split('\n').reverse()) {
                String t = part.replace('\r', '')
                if (t.trim()) { lastLine = t.length() > 200 ? t.substring(0, 200) : t; break }
            }
        }
    }
    void appendStderr(String s) { synchronized (stderrBuf) { stderrBuf.append(s) } }

    int stdoutLength() { synchronized (stdoutBuf) { return stdoutBuf.length() } }
    int stderrLength() { synchronized (stderrBuf) { return stderrBuf.length() } }

    /** Incremental read so a caller can tail a long build without re-sending what it has. */
    String stdoutFrom(int offset) {
        synchronized (stdoutBuf) {
            int from = Math.max(0, Math.min(offset, stdoutBuf.length()))
            return stdoutBuf.substring(from)
        }
    }

    String stderrFrom(int offset) {
        synchronized (stderrBuf) {
            int from = Math.max(0, Math.min(offset, stderrBuf.length()))
            return stderrBuf.substring(from)
        }
    }

    long elapsedMs() {
        return (finished && finishedAt > 0 ? finishedAt : System.currentTimeMillis()) - startedAt
    }

    Map<String, Object> statusMap() {
        return [
            jobId         : jobId,
            status        : status,
            action        : action,
            command       : commandSummary,
            workingDir    : workingDir,
            exitCode      : exitCode,
            error         : error,
            elapsedMs     : elapsedMs(),
            stdoutBytes   : stdoutLength(),
            stderrBytes   : stderrLength(),
            finished      : finished
        ] as Map<String, Object>
    }
}
