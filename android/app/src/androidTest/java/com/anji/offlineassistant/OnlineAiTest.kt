package com.anji.offlineassistant

import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConversationLanguageRouterTest {
    @Test
    fun detectsTeluguScriptAndRomanizedCodeMix() {
        assertEquals(ConversationStyle.TELUGU, ConversationLanguageRouter.detect("హాయ్ మిత్రా, ఎలా ఉన్నావు?"))
        assertEquals(
            ConversationStyle.TENGLISH,
            ConversationLanguageRouter.detect("Nenu ivala konchem tired ga unna")
        )
        assertEquals(ConversationStyle.ENGLISH, ConversationLanguageRouter.detect("Hello Mitra, how are you?"))
        assertEquals(ConversationStyle.TENGLISH, ConversationLanguageRouter.detect("hello", "teng-IN"))
    }

    @Test
    fun replyInstructionFollowsTheDetectedStyle() {
        assertTrue(ConversationLanguageRouter.replyInstruction("హాయ్").contains("Telugu script"))
        assertTrue(ConversationLanguageRouter.replyInstruction("naaku oka joke cheppu").contains("Tenglish"))
        assertTrue(ConversationLanguageRouter.replyInstruction("Tell me a joke").contains("English"))
    }
}

@RunWith(AndroidJUnit4::class)
class OnlineAiConfigTest {
    @Test
    fun defaultConfigurationIsHttpsAndUsesTheFreeRouterCandidate() {
        val config = OnlineAiConfig.validate(OnlineAiConfig.DEFAULT_ENDPOINT, OnlineAiConfig.DEFAULT_MODEL)
        assertEquals(OnlineAiConfig.DEFAULT_ENDPOINT, config.endpoint)
        assertEquals(OnlineAiConfig.DEFAULT_MODEL, config.model)
    }

    @Test
    fun normalizesEndpointAndRejectsUnsafeOrPaidOpenRouterRoutes() {
        assertEquals(
            "https://openrouter.ai/api/v1",
            OnlineAiConfig.normalizeEndpoint("https://openrouter.ai/api/v1/chat/completions//")
        )
        expectRejected { OnlineAiConfig.validate("https://openrouter.ai/api/v1\n", "openrouter/free") }
        expectRejected { OnlineAiConfig.validate("https://openrouter.ai/api/v1", "openrouter/free\n") }
        expectRejected { OnlineAiConfig.validate("http://openrouter.ai/api/v1", "openrouter/free") }
        expectRejected { OnlineAiConfig.validate("https://openrouter.ai/api/v1", "openai/gpt-4o") }
        expectRejected { OnlineAiConfig.validate("https://openrouter.ai./api/v1", "openai/gpt-4o") }
        expectRejected { OnlineAiConfig.validate("https://EU.OPENROUTER.AI/api/v1", "openai/gpt-4o") }
        expectRejected { OnlineAiConfig.validate("https://user:pass@openrouter.ai/api/v1", "openrouter/free") }
        assertEquals(
            "vendor/model:free",
            OnlineAiConfig.validate("https://example.com/v1", "vendor/model:free").model
        )
    }

    private fun expectRejected(block: () -> Unit) {
        try {
            block()
            fail("Expected invalid online AI configuration to be rejected")
        } catch (_: Exception) {
            // URI syntax errors and validation errors are both configuration errors.
        }
    }
}

@RunWith(AndroidJUnit4::class)
class OnlineResponseParsingTest {
    @Test
    fun parsesStringAndTextArrayContent() {
        assertEquals(
            "Hello Mitra",
            parseOnlineAnswer("""{"choices":[{"message":{"content":"  Hello Mitra  "}}]}""")
        )
        assertEquals(
            "Hello Mitra",
            parseOnlineAnswer(
                """{"choices":[{"message":{"content":[{"type":"text","text":"Hello "},{"type":"text","text":"Mitra"}]}}]}"""
            )
        )
    }

    @Test
    fun responseByteLimitDoesNotDependOnContentLength() {
        val exact = ByteArray(200_000) { 1 }
        assertEquals(
            exact.size,
            readBoundedBytes(ByteArrayInputStream(exact), 200_000).size
        )
        try {
            readBoundedBytes(ByteArrayInputStream(ByteArray(200_001) { 1 }), 200_000)
            fail("Oversized chunked response was accepted")
        } catch (_: OnlineRequestException) {
            // Expected.
        }
    }

    @Test
    fun rejectsMalformedEmptyAndMissingMessageResponses() {
        listOf(
            "",
            "not json",
            "{}",
            """{"choices":[]}""",
            """{"choices":[{"message":{"content":"  "}}]}"""
        ).forEach { body ->
            try {
                parseOnlineAnswer(body)
                fail("Invalid provider response was accepted: $body")
            } catch (_: Exception) {
                // Expected: malformed JSON and missing/empty message content.
            }
        }
    }
}

@RunWith(AndroidJUnit4::class)
class OnlineAiCommandsTest {
    @Test
    fun settingsAndDisableCommandsAreExactAndPunctuationTolerant() {
        assertTrue(OnlineAiCommands.isSettings("Online AI settings!"))
        assertTrue(OnlineAiCommands.isSettings("cloud settings"))
        assertFalse(OnlineAiCommands.isSettings("tell me about online AI settings"))
        assertTrue(OnlineAiCommands.isDisable("local only."))
    }
}

@RunWith(AndroidJUnit4::class)
class HybridBrainTest {
    @Test
    fun enabledOnlineReplyIsPreferredAndLocalReplyIsFallback() {
        runBlocking {
            val local = FakeLocalBrain()
            val online = FakeOnlineGateway(enabled = true)
            val brain = HybridBrain(local, online)

            assertTrue(brain.onlineEnabled)
            assertEquals("online:hello", brain.reply("hello", emptyList(), "persona"))
            assertEquals(ReplySource.ONLINE, brain.lastReplySource)
            assertEquals(0, local.replyCalls)

            online.fail = true
            assertEquals("local:hello", brain.reply("hello", emptyList(), "persona"))
            assertEquals(ReplySource.ONLINE_FALLBACK, brain.lastReplySource)
            assertEquals(1, local.replyCalls)
        }
    }

    @Test
    fun withdrawalDuringRequestFallsBackInsteadOfReturningOnlineText() {
        runBlocking {
            val local = FakeLocalBrain()
            val online = FakeOnlineGateway(enabled = true)
            online.disableDuringReply = true
            val brain = HybridBrain(local, online)

            assertEquals("local:hello", brain.reply("hello", emptyList(), "persona"))
            assertEquals(ReplySource.ONLINE_FALLBACK, brain.lastReplySource)
            assertEquals(1, local.replyCalls)
        }
    }

    @Test
    fun consentWithdrawalCancellationCanUseLocalFallback() {
        runBlocking {
            val local = FakeLocalBrain()
            val online = FakeOnlineGateway(enabled = true)
            online.disableDuringReply = true
            online.cancelWhenDisabled = true
            val brain = HybridBrain(local, online)

            assertEquals("local:hello", brain.reply("hello", emptyList(), "persona"))
            assertEquals(ReplySource.ONLINE_FALLBACK, brain.lastReplySource)
            assertEquals(1, local.replyCalls)
        }
    }

    @Test
    fun callerCancellationIsNotConvertedIntoALocalReply() {
        runBlocking {
            val local = FakeLocalBrain()
            val online = FakeOnlineGateway(enabled = true)
            online.cancelDuringReply = true
            val brain = HybridBrain(local, online)

            try {
                brain.reply("hello", emptyList(), "persona")
                fail("Caller cancellation must be propagated")
            } catch (_: CancellationException) {
                // Expected: the caller cancelled, not the provider.
            }
            assertEquals(0, local.replyCalls)
        }
    }

    @Test
    fun cancellingOnlyOnlineDoesNotCancelTheLocalModel() {
        val local = FakeLocalBrain()
        val online = FakeOnlineGateway(enabled = true)
        val brain = HybridBrain(local, online)

        brain.cancelOnline()
        assertEquals(1, online.cancelCalls)
        assertEquals(0, local.cancelCalls)
        brain.cancel()
        assertEquals(2, online.cancelCalls)
        assertEquals(1, local.cancelCalls)
    }

    @Test
    fun disabledOnlineGatewayNeverReceivesTextAndToolsStayLocal() {
        runBlocking {
            val local = FakeLocalBrain()
            val online = FakeOnlineGateway(enabled = false)
            val brain = HybridBrain(local, online)

            assertFalse(brain.onlineEnabled)
            assertEquals("local:hello", brain.reply("hello", emptyList(), "persona"))
            assertEquals(ReplySource.LOCAL, brain.lastReplySource)
            assertEquals(0, online.calls)

            val plan = brain.planAgentStep("goal", emptyList(), emptyList(), emptyList(), "persona")
            assertEquals("local plan", plan)
            assertEquals(1, local.plannerCalls)
            assertEquals(0, online.calls)
        }
    }

    private class FakeLocalBrain : LocalBrain {
        var replyCalls = 0
        var plannerCalls = 0
        var cancelCalls = 0
        override val state: LocalBrain.State = LocalBrain.State.READY
        override val lastError: String? = null
        override suspend fun initialize(modelDirectory: File) = Unit
        override suspend fun reply(userMessage: String, recentContext: List<String>, personaInstructions: String): String {
            replyCalls++
            return "local:$userMessage"
        }
        override suspend fun expandMemoryQuery(query: String): List<String> = listOf(query)
        override suspend fun planAgentStep(
            goal: String,
            context: List<String>,
            tools: List<Pair<String, String>>,
            results: List<String>,
            personaInstructions: String
        ): String? {
            plannerCalls++
            return "local plan"
        }
        override fun cancel() {
            cancelCalls++
        }
        override fun close() = Unit
    }

    private class FakeOnlineGateway(override var enabled: Boolean) : OnlineReplyGateway {
        var calls = 0
        var cancelCalls = 0
        var fail = false
        var disableDuringReply = false
        var cancelDuringReply = false
        var cancelWhenDisabled = false
        override suspend fun reply(userMessage: String, recentContext: List<String>, personaInstructions: String): String {
            calls++
            if (fail) throw IOException("simulated offline")
            if (cancelDuringReply) throw CancellationException("simulated caller cancellation")
            if (disableDuringReply) enabled = false
            if (cancelWhenDisabled && !enabled) {
                throw CancellationException("simulated consent withdrawal")
            }
            return "online:$userMessage"
        }
        override fun cancel() {
            cancelCalls++
        }
    }
}

@RunWith(AndroidJUnit4::class)
class OnlineManifestPermissionTest {
    @Test
    fun mergedPackagePermissionMatchesTheCompiledVariant() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val requested = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        ).requestedPermissions.orEmpty().toSet()
        assertEquals(
            BuildConfig.ONLINE_ENABLED,
            "android.permission.INTERNET" in requested
        )
    }
}

@RunWith(AndroidJUnit4::class)
class BrainFactoryTest {
    @Test
    fun factoryMatchesTheCompiledVariantWithoutMakingARequest() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val brain = createAssistantBrain(context) { File(context.cacheDir, "mitra-brain-factory-test") }
        try {
            assertEquals(BuildConfig.ONLINE_ENABLED, brain is HybridBrain)
        } finally {
            brain.close()
        }
    }
}

@RunWith(AndroidJUnit4::class)
class OnlineCredentialStoreTest {
    @Test
    fun keyIsEncryptedAtRestAndCanBeCleared() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = OnlineCredentialStore(context)
        store.clear()
        try {
            store.save("test-only-secret")
            assertEquals("test-only-secret", store.load())
            val preferences = context.getSharedPreferences("mitra_online_credentials", 0)
            val ciphertext = preferences.getString("ciphertext", "").orEmpty()
            assertFalse(ciphertext.contains("test-only-secret"))
        } finally {
            store.clear()
        }
        assertNull(store.load())
    }

    @Test
    fun credentialValidationRejectsControlsAndOversizedKeysBeforeTrimming() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = OnlineSettingsStore(context)
        store.clear()
        try {
            val invalidKeys = listOf(
                "secret\n", "secret\r", "secret\u0000", "secret\u007f", "x".repeat(4_097)
            )
            invalidKeys.forEach { invalid ->
                try {
                    store.save(OnlineAiConfig.DEFAULT_ENDPOINT, OnlineAiConfig.DEFAULT_MODEL, invalid)
                    fail("Unsafe API key was accepted")
                } catch (_: IllegalArgumentException) {
                    // Expected.
                }
            }
            assertFalse(store.enabled)
            assertNull(store.credentials.load())
        } finally {
            store.clear()
        }
    }

    @Test
    fun settingsRequireExplicitOptInAndDisableRetainsTheKey() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = OnlineSettingsStore(context)
        store.clear()
        try {
            assertFalse(store.enabled)
            try {
                store.save(OnlineAiConfig.DEFAULT_ENDPOINT, OnlineAiConfig.DEFAULT_MODEL, "")
                fail("A key is required before enabling online AI")
            } catch (_: IllegalArgumentException) {
                // Expected.
            }
            store.save(OnlineAiConfig.DEFAULT_ENDPOINT, OnlineAiConfig.DEFAULT_MODEL, "test-only-secret")
            assertTrue(store.enabled)
            assertEquals("test-only-secret", store.credentials.load())
            store.disable()
            assertFalse(store.enabled)
            assertEquals("test-only-secret", store.credentials.load())
            store.clear()
            assertFalse(store.enabled)
            assertNull(store.credentials.load())
        } finally {
            store.clear()
        }
    }
}
