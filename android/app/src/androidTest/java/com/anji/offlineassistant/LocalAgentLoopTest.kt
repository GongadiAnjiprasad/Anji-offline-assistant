package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalAgentLoopTest {
    @Test
    fun agentCanUseSeveralRegisteredReadOnlyToolsBeforeFinalAnswer() {
        var calls = 0
        val loop = LocalAgentLoop(
            planner = { _, _, _, _ ->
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
            assertTrue(malformed.run("Do a task").answer.contains("couldn't understand"))
        }
    }

    @Test
    fun agentStopsWhenTheModelRepeatsAnIdenticalToolCall() {
        var executions = 0
        val loop = LocalAgentLoop(
            planner = { _, _, _, _ -> """{"tool":"read_note","arguments":{"id":7}}""" },
            tools = listOf(LocalAgentTool("read_note", "Read one local note") {
                executions++
                "note"
            })
        )
        kotlinx.coroutines.runBlocking {
            val result = loop.run("Read my note")
            assertEquals(2, result.steps)
            assertEquals(1, executions)
            assertTrue(result.answer.contains("repeated the same tool request"))
        }
    }

    @Test
    fun agentRejectsNonObjectToolArguments() {
        var executed = false
        val loop = LocalAgentLoop(
            planner = { _, _, _, _ -> """{"tool":"read_note","arguments":["unexpected"]}""" },
            tools = listOf(LocalAgentTool("read_note", "Read one note") {
                executed = true
                "note"
            })
        )
        kotlinx.coroutines.runBlocking {
            val result = loop.run("Read a note")
            assertTrue(result.answer.contains("invalid arguments"))
            assertTrue(!executed)
        }
    }

    @Test
    fun onlyUnavailableOrUnreadableLocalPlansRequestHostReplyFallback() {
        kotlinx.coroutines.runBlocking {
            val unavailable = LocalAgentLoop(planner = { _, _, _, _ -> null }, tools = emptyList())
                .run("Open-ended question")
            assertTrue(unavailable.allowOnlineFallback)

            val malformed = LocalAgentLoop(planner = { _, _, _, _ -> "not json" }, tools = emptyList())
                .run("Open-ended question")
            assertTrue(malformed.allowOnlineFallback)

            val finalAnswer = LocalAgentLoop(
                planner = { _, _, _, _ -> """{"final":"local answer"}""" },
                tools = emptyList()
            ).run("Open-ended question")
            assertFalse(finalAnswer.allowOnlineFallback)

            val unsafeTool = LocalAgentLoop(
                planner = { _, _, _, _ -> """{"tool":"run_shell","arguments":{}}""" },
                tools = emptyList()
            ).run("Run a command")
            assertFalse(unsafeTool.allowOnlineFallback)
        }
    }

    @Test
    fun agentEnforcesStepLimit() {
        var plannerCalls = 0
        val loop = LocalAgentLoop(
            planner = { _, _, _, _ ->
                plannerCalls++
                """{"tool":"read","arguments":{"sequence":$plannerCalls}}"""
            },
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
