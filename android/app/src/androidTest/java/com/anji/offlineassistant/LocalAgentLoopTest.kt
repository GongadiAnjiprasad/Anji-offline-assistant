package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalAgentLoopTest {
    @Test
    fun agentCanUseSeveralRegisteredReadOnlyToolsBeforeFinalAnswer() {
        var calls = 0
        val loop = LocalAgentLoop(
            planner = { _, _, _, results ->
                calls++
                when (calls) {
                    1 -> """{"tool":"get_time","arguments":{}}"""
                    2 -> """{"tool":"search_memory","arguments":{"query":"career"}}"""
                    else -> """{"final":"I checked the local time and your saved career notes."}"""
                }
            },
            tools = listOf(
                LocalAgentTool("get_time", "Read local time") { "10:30 AM" },
                LocalAgentTool("search_memory", "Search local memory") { args ->
                    assertEquals("career", args.getString("query"))
                    "You saved a career plan."
                }
            )
        )
        kotlinx.coroutines.runBlocking {
            val result = loop.run("Summarize my saved career context")
            assertEquals(3, result.steps)
            assertTrue(result.answer.contains("career notes"))
            assertEquals(null, result.pendingApprovalTool)
        }
    }

    @Test
    fun agentNeverExecutesApprovalRequiredTools() {
        var executed = false
        val loop = LocalAgentLoop(
            planner = { _, _, _, _ -> """{"tool":"send_message","arguments":{"text":"hello"}}""" },
            tools = listOf(LocalAgentTool("send_message", "Send a message", requiresApproval = true) {
                executed = true
                "sent"
            })
        )
        kotlinx.coroutines.runBlocking {
            val result = loop.run("Send a message")
            assertEquals("send_message", result.pendingApprovalTool)
            assertTrue(!executed)
        }
    }

    @Test
    fun agentRejectsUnknownToolsAndMalformedJsonWithoutExecutingAnything() {
        val loop = LocalAgentLoop(
            planner = { _, _, _, _ -> """{"tool":"run_shell","arguments":{"cmd":"whoami"}}""" },
            tools = emptyList()
        )
        kotlinx.coroutines.runBlocking {
            assertTrue(loop.run("Run a command").answer.contains("unavailable tool"))
        }
        val malformed = LocalAgentLoop(
            planner = { _, _, _, _ -> "not json" },
            tools = emptyList()
        )
        kotlinx.coroutines.runBlocking {
            assertEquals("", malformed.run("Do a task").answer)
        }
    }

    @Test
    fun agentEnforcesStepLimit() {
        val loop = LocalAgentLoop(
            planner = { _, _, _, _ -> """{"tool":"read","arguments":{}}""" },
            tools = listOf(LocalAgentTool("read", "Read-only tool") { "ok" }),
            maxSteps = 2
        )
        kotlinx.coroutines.runBlocking {
            val result = loop.run("Keep working")
            assertEquals(2, result.steps)
            assertTrue(result.answer.contains("step limit"))
        }
    }
}
