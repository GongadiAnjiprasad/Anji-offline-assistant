package com.anji.offlineassistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirstRunWelcomeTest {
    @Test fun greetingMakesTheUserTheBossAndIsLanguageAware() {
        assertTrue(FirstRunWelcome.greeting("en-IN").contains("you're the Boss"))
        assertTrue(FirstRunWelcome.greeting("te-IN").contains("బాస్ నువ్వే"))
    }

    @Test fun extractsExplicitEnglishAndTenglishNames() {
        assertEquals("Alex", FirstRunWelcome.extractName("My name is Alex"))
        assertEquals("Sam Lee", FirstRunWelcome.extractName("I am Sam Lee"))
        assertEquals("Ravi", FirstRunWelcome.extractName("naa peru Ravi"))
        assertEquals("Kiran", FirstRunWelcome.extractName("nenu Kiran"))
    }

    @Test fun extractsTeluguAndStandaloneNames() {
        assertEquals("రవి", FirstRunWelcome.extractName("నా పేరు రవి"))
        assertEquals("Priya", FirstRunWelcome.extractName("Priya"))
    }

    @Test fun rejectsNonAnswersAndLongSentences() {
        assertNull(FirstRunWelcome.extractName("I don't know"))
        assertNull(FirstRunWelcome.extractName("no idea"))
        assertNull(FirstRunWelcome.extractName("yes"))
        assertNull(FirstRunWelcome.extractName("skip"))
        assertNull(FirstRunWelcome.extractName("I would rather not tell you my name"))
    }
}
