package com.softwood.mcp.controller

import com.softwood.mcp.model.McpResponse

/** What this server keeps running after a call has been answered, seen as MCP tasks ({@link TaskProtocol}). */
interface TaskSource {

    /** The task an answered tools/call left running, or null when the answer is already the result. */
    Map<String, Object> taskFor(String tool, Map<String, Object> arguments, McpResponse answer)

    /** The task now: a finished one carries {@code result}, a waiting one {@code inputRequests}. Null when unknown. */
    Map<String, Object> get(String taskId, boolean canElicit)

    /** Deliver answers to the requests a waiting task raised; others are ignored. False when the task is unknown. */
    boolean update(String taskId, Map<String, Object> inputResponses)

    /** Ask for the work to stop. True means the request was accepted, not that it stopped. False when unknown. */
    boolean cancel(String taskId)
}
