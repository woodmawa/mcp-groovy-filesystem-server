package com.softwood.mcp.service

import com.softwood.mcp.controller.TaskProtocol
import com.softwood.mcp.controller.TaskSource
import com.softwood.mcp.model.McpResponse
import groovy.json.JsonSlurper
import groovy.transform.CompileStatic
import org.springframework.stereotype.Component

import java.time.Instant

/**
 * A background execute job as an MCP task: one submitted with async=true, or one that outran the synchronous wait. The
 * task id IS the job id. A finished task carries exactly what execute would have answered had the caller waited, a
 * non-zero exit code included -- that is a result, not a JSON-RPC fault.
 *
 * <p>Jobs live in the FS process that started them, so a task does not outlive it: after a restart its id is unknown.
 * JobTaskSourceSpec.</p>
 */
@Component
@CompileStatic
class JobTaskSource implements TaskSource {

    static final long POLL_MS = 1000L

    private final ExecuteJobRegistry jobRegistry
    private final ExecuteService executeService

    JobTaskSource(ExecuteJobRegistry jobRegistry, ExecuteService executeService) {
        this.jobRegistry = jobRegistry
        this.executeService = executeService
    }

    @Override
    Map<String, Object> taskFor(String tool, Map<String, Object> arguments, McpResponse answer) {
        if (tool != 'execute') return null
        Map submitted = payload(answer)
        if (submitted.get('async') != true) return null
        ExecuteJob job = jobRegistry.get(submitted.get('jobId') as String)
        return job == null ? null : base(job, 'working', job.commandSummary)
    }

    @Override
    Map<String, Object> get(String taskId, boolean canElicit) {
        ExecuteJob job = jobRegistry.get(taskId)
        if (job == null) return null
        if (!job.finished) {
            String last = job.lastLine ? ', last: ' + job.lastLine : ''
            return base(job, 'working', (job.commandSummary + ': ' + job.lineCount + ' lines' + last).toString())
        }
        if (job.status == 'cancelled') return base(job, 'cancelled', job.commandSummary + ' was stopped')
        Map<String, Object> done = base(job, 'completed', (job.commandSummary + ' ' + job.status).toString())
        done.put('result', (Object) executeService.jobResponse(job, null).result)
        return done
    }

    /** A job asks nobody anything, so there is never an outstanding request to answer. */
    @Override
    boolean update(String taskId, Map<String, Object> inputResponses) { return jobRegistry.get(taskId) != null }

    @Override
    boolean cancel(String taskId) {
        if (jobRegistry.get(taskId) == null) return false
        jobRegistry.cancel(taskId)
        return true
    }

    /** ttlMs counts from creation; the registry keeps a job for its retention period after it ENDS. */
    private static Map<String, Object> base(ExecuteJob job, String status, String message) {
        long ended = job.finishedAt > 0 ? job.finishedAt : 0L
        long runs = ended > 0 ? ended - job.startedAt : job.timeoutSec * 1000L
        return TaskProtocol.task(job.jobId, status, message, Instant.ofEpochMilli(job.startedAt).toString(),
            (ended > 0 ? Instant.ofEpochMilli(ended) : Instant.now()).toString(),
            runs + ExecuteJobRegistry.RETAIN_COMPLETED_MS, POLL_MS)
    }

    private static Map payload(McpResponse answer) {
        Object content = answer?.result?.get('content')
        Object first = content instanceof List && !((List) content).isEmpty() ? ((List) content).get(0) : null
        String text = first instanceof Map ? ((Map) first).get('text') as String : null
        if (!text || !text.startsWith('{')) return [:]
        try {
            Object parsed = new JsonSlurper().parseText(text)
            return parsed instanceof Map ? (Map) parsed : [:]
        } catch (Exception ignored) {
            return [:]
        }
    }
}
