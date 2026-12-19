package com.anji.offlineassistant

import kotlinx.coroutines.CancellationException
import org.json.JSONObject

/** A tool exposed to the on-device reasoning loop. Mutating tools must require approval. */
data class LocalAgentTool(
    val name: String,
    val description: String,
    val requiresApproval: Boolean = false,
    val execute: suspend (JSONObject) -> String
)

data class LocalAgentResult(
    val answer: String,
    val steps: Int,
    val pendingApprovalTool: String? = null
)

/**
 * Model-driven local tool loop. The tool registry is supplied by the host app, so
 * capabilities can grow without hard-coding multi-step workflows into this runner.
 * The loop itself never executes a tool marked as approval-required.
 */
class LocalAgentLoop(
    private val planner: suspend (goal: String, context: List<String>, tools: List<Pair<String, String>>, results: List<String>) -> String?,
    tools: List<LocalAgentTool>,
    private val maxSteps: Int = 8
) {
    private val toolsByName = tools.associateBy { it.name }

    init {
        require(maxSteps in 1..12)
        require(toolsByName.size == tools.size) { "Agent tool names must be unique." }
        require(tools.all { it.name.matches(Regex("[a-z][a-z0-9_]{1,47}")) })
    }

    suspend fun run(goal: String, context: List<String> = emptyList()): LocalAgentResult {
        val request = goal.trim().take(2000)
        require(request.isNotBlank()) { "Agent goal cannot be empty." }
        val toolDescriptions = toolsByName.values.map { it.name to it.description.take(300) }
        val results = mutableListOf<String>()
        repeat(maxSteps) { step ->
            val raw = planner(request, context.takeLast(12), toolDescriptions, results.takeLast(8))
                ?: return LocalAgentResult("", step)
            val action = parse(raw) ?: return LocalAgentResult("", step)
            val final = action.optString("final").trim()
            if (final.isNotEmpty()) return LocalAgentResult(final.take(6000), step + 1)
            val toolName = action.optString("tool").trim()
            val tool = toolsByName[toolName]
                ?: return LocalAgentResult("I stopped because the local model requested an unavailable tool: $toolName.", step + 1)
            val args = action.optJSONObject("arguments") ?: JSONObject()
            if (tool.requiresApproval) {
                return LocalAgentResult(
                    "This action needs your approval before Mitra can run it: ${tool.description}",
                    step + 1,
                    pendingApprovalTool = tool.name
                )
            }
            val result = try {
                tool.execute(args).take(2000)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                "Tool failed safely: ${error.message ?: error.javaClass.simpleName}"
            }
            results += "${tool.name}: $result"
        }
        return LocalAgentResult(
            "I reached the local agent step limit after ${maxSteps} steps. Ask me to continue with a narrower goal.",
            maxSteps
        )
    }

    private fun parse(raw: String): JSONObject? {
        val text = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return try { JSONObject(text.substring(start, end + 1)) } catch (_: Exception) { null }
    }
}
