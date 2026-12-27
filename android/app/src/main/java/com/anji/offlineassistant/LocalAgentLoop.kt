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
    val pendingApprovalTool: String? = null,
    /** True when no safe local plan was available and the host may try its configured reply gateway. */
    val allowOnlineFallback: Boolean = false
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
        val executedCalls = mutableSetOf<String>()
        repeat(maxSteps) { step ->
            val raw = try {
                planner(request, context.takeLast(12), toolDescriptions, results.takeLast(8))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                return LocalAgentResult(
                    "I couldn't continue because the local planner failed: ${error.message ?: error.javaClass.simpleName}.",
                    step,
                    allowOnlineFallback = true
                )
            } ?: return LocalAgentResult(
                "I couldn't get a usable plan from the local model. Please rephrase the request.",
                step,
                allowOnlineFallback = true
            )

            val action = parse(raw)
                ?: return LocalAgentResult(
                    "I couldn't understand the local model's action plan, so I stopped without running a tool.",
                    step + 1,
                    allowOnlineFallback = true
                )
            val final = action.optString("final").trim()
            val toolName = action.optString("tool").trim()
            if (final.isNotEmpty() && toolName.isNotEmpty()) {
                return LocalAgentResult("The local model returned an ambiguous plan. I stopped without running a tool.", step + 1)
            }
            if (final.isNotEmpty()) return LocalAgentResult(final.take(6000), step + 1)
            if (toolName.isEmpty()) {
                return LocalAgentResult("The local model did not provide a final answer or a valid tool. I stopped safely.", step + 1)
            }
            val tool = toolsByName[toolName]
                ?: return LocalAgentResult("I stopped because the local model requested an unavailable tool: $toolName.", step + 1)
            val rawArguments = action.opt("arguments")
            if (rawArguments != null && rawArguments !is JSONObject) {
                return LocalAgentResult("I stopped because the local model supplied invalid arguments for $toolName.", step + 1)
            }
            val args = rawArguments as? JSONObject ?: JSONObject()
            if (tool.requiresApproval) {
                return LocalAgentResult(
                    "This action needs your approval before Mitra can run it: ${tool.description}",
                    step + 1,
                    pendingApprovalTool = tool.name
                )
            }
            val callKey = "$toolName:${args}"
            if (!executedCalls.add(callKey)) {
                return LocalAgentResult("I stopped because the local model repeated the same tool request. No duplicate action was run.", step + 1)
            }
            val result = try {
                tool.execute(args).take(2000)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                "Tool failed safely: ${error.message ?: error.javaClass.simpleName}"
            }
            results += "$toolName: $result"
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
