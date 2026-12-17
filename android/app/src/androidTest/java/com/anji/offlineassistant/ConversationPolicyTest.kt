package com.anji.offlineassistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConversationPolicyTest {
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

    @Test fun unrelatedMessageFallsThroughToLocalBrain() {
        assertNull(ConversationPolicy.reply("Explain photosynthesis", null))
    }
}
