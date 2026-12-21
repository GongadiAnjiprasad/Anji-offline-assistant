package com.anji.offlineassistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationPolicyTest {
    @Test fun punchlineRequestGetsAPlayfulTeluguMassLine() {
        val reply = ConversationPolicy.reply("Mitra, oka punch vey mawa", null)!!
        assertEquals("punchline", reply.intent)
        assertTrue(reply.text.contains("మావా"))
    }

    @Test fun punchlineCanUseTheConversationTopic() {
        val reply = ConversationPolicy.reply("Love meedha punch dialogue cheppu", null)!!
        assertEquals("punchline", reply.intent)
        assertTrue(reply.text.contains("ప్రేమ"))
    }

    @Test fun explicitPlayRequestEnablesLightTeasing() {
        assertEquals("playful", ConversationPolicy.reply("tease me", null)!!.intent)
    }

    @Test fun distressOutranksPlayfulCue() {
        assertEquals("supportive", ConversationPolicy.reply("I feel sad 😂", null)!!.intent)
    }

    @Test fun tiredMessageGetsSupportiveReply() {
        assertEquals("supportive", ConversationPolicy.reply("I am tired", null)!!.intent)
    }

    @Test fun shortFollowUpKeepsPreviousIntent() {
        assertEquals("playful", ConversationPolicy.reply("inka cheppu", "playful")!!.intent)
        assertEquals("supportive", ConversationPolicy.reply("ఇంకా చెప్పు", "supportive")!!.intent)
    }

    @Test fun laughterAloneDoesNotTriggerTeasing() {
        assertEquals("friendly", ConversationPolicy.reply("haha", null)!!.intent)
    }

    @Test fun tenglishEmotionalCuesOutrankLaughter() {
        assertEquals("supportive", ConversationPolicy.reply("naaku tension ga undi 😂", null)!!.intent)
        assertEquals("supportive", ConversationPolicy.reply("badha ga undi", null)!!.intent)
        assertEquals("supportive", ConversationPolicy.reply("baagoledu", null)!!.intent)
    }

    @Test fun tenglishTiredAndPlayfulRequestsAreRecognized() {
        assertEquals("supportive", ConversationPolicy.reply("nenu alisipoya", null)!!.intent)
        assertEquals("playful", ConversationPolicy.reply("aatapattinchu", null)!!.intent)
    }

    @Test fun friendlyCheckInsMirrorTeluguAndTenglishNaturally() {
        val tenglish = ConversationPolicy.reply("Mitra, ela unnav?", null)!!
        assertEquals("friendly_check_in", tenglish.intent)
        assertTrue(tenglish.text.startsWith("Nenu super ga unna mawa"))

        val telugu = ConversationPolicy.reply("మిత్రా, ఎలా ఉన్నావు?", null)!!
        assertEquals("friendly_check_in", telugu.intent)
        assertTrue(telugu.text.contains("నువ్వెలా ఉన్నావు"))
    }

    @Test fun asksWhatMitraIsDoingGetsCasualMirroredReply() {
        val reply = ConversationPolicy.reply("Mitra, em chesthunav?", null)!!
        assertEquals("friendly_check_in", reply.intent)
        assertTrue(reply.text.startsWith("Neetho matladuthunna mawa"))
    }

    @Test fun unrelatedMessageFallsThroughToLocalBrain() {
        assertNull(ConversationPolicy.reply("Explain photosynthesis", null))
    }
    @Test fun greetingSentenceRecognizesTheUsersSelfIntroduction() {
        val reply = ConversationPolicy.reply("Hi Mitra. I\'m Anji. Say hello in one short sentence.", null)!!
        assertEquals("friendly_greeting", reply.intent)
        assertTrue(reply.text.contains("Anji"))
    }

    @Test fun nameRecallUsesTheRecentTranscriptInsteadOfAskingAgain() {
        val context = listOf("USER: Hi Mitra. I\'m Anji.")
        val reply = ConversationPolicy.reply("What name did I tell you?", null, recentContext = context)!!
        assertEquals("memory_recall", reply.intent)
        assertTrue(reply.text.contains("Anji"))
    }

    @Test fun userInitiatedMawaAddressIsMirroredNaturally() {
        val reply = ConversationPolicy.reply("రేయ్ మావా", null)!!
        assertEquals("friendly_banter", reply.intent)
        assertTrue(reply.text.startsWith("రేయ్ మావా"))
    }

    @Test fun tiredTenglishGetsSupportiveTenglishInsteadOfFormalEnglish() {
        val reply = ConversationPolicy.reply("Mitra, nenu konchem tired ga unna. Natho friendly ga Tenglish lo matladu.", null)!!
        assertEquals("supportive", reply.intent)
        assertTrue(reply.text.startsWith("Ayyo mawa"))
    }

    @Test fun tiredTeluguGetsSupportiveTelugu() {
        val reply = ConversationPolicy.reply("నేను అలసిపోయాను", null)!!
        assertEquals("supportive", reply.intent)
        assertTrue(reply.text.contains("విశ్రాంతి"))
    }
    @Test fun TeluguGreetingReceivesATeluguReply() {
        val reply = ConversationPolicy.reply("హాయ్ మిత్రా, ఎలా ఉన్నావు?", null)!!
        assertEquals("friendly_greeting", reply.intent)
        assertTrue(reply.text.contains("చెప్పు"))
    }
    @Test fun EnglishGreetingWithCheckInDoesNotGetMisclassifiedAsCheckIn() {
        val reply = ConversationPolicy.reply("Hi Mitra, how are you?", null)!!
        assertEquals("friendly_greeting", reply.intent)
        assertTrue(reply.text.startsWith("Hey friend!"))
    }

}
