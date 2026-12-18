package com.anji.offlineassistant

/**
 * Runs an ordered list of already-approved queue entries. It validates the entire
 * sequence before the first side effect, executes one task at a time, and stops
 * immediately on the first failure. Each task's durable queue state is the recovery
 * record if Android kills the process between steps.
 */
internal object AutomationWorkflowRunner {
    data class Result(val completedIds: List<Long>, val error: String? = null)

    fun run(
        ids: List<Long>,
        loadTask: (Long) -> AgentTaskStore.Task?,
        execute: (Long) -> AgentTaskStore.Task?
    ): Result {
        if (ids.size !in 2..10) return Result(emptyList(), "A workflow must contain 2 to 10 approved tasks.")
        if (ids.any { it <= 0L } || ids.distinct().size != ids.size) {
            return Result(emptyList(), "Workflow task IDs must be positive and unique.")
        }
        val tasks = ids.map { id -> loadTask(id) ?: return Result(emptyList(), "Task #$id was not found; nothing was run.") }
        val notReady = tasks.firstOrNull { it.state != AgentTaskStore.State.QUEUED }
        if (notReady != null) {
            return Result(emptyList(), "Task #${notReady.id} is ${notReady.state}; approve every step before running the workflow. Nothing was run.")
        }
        val completed = mutableListOf<Long>()
        for (id in ids) {
            val result = execute(id)
                ?: return Result(completed, "Workflow stopped: task #$id could not be claimed. Completed: ${completed.joinToString()}.")
            if (result.state != AgentTaskStore.State.SUCCEEDED) {
                return Result(completed, "Workflow stopped at task #$id: ${result.lastError ?: result.state}. Completed: ${completed.joinToString()}.")
            }
            completed += id
        }
        return Result(completed)
    }
}
