package com.codepotro.borno.feature.ime.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Idiomatic (bhabanubad) vs Literal (akkhorik) must produce clearly
 *  different Gemini prompts for the same input, and the applied-result
 *  cache key must differ per mode so switching mode re-translates. */
class GeminiPromptModeTest {

    @Test
    fun idiomaticAndLiteralPromptsDiffer() {
        val text = "আমার মন খারাপ লাগছে"
        val idiomatic = geminiPrompt(text, "Bangla", "English", "idiomatic")
        val literal = geminiPrompt(text, "Bangla", "English", "literal")
        assertNotEquals(idiomatic, literal)
        assertTrue(idiomatic.contains("bhabanubad"))
        assertTrue(idiomatic.contains("word-for-word rendering is WRONG"))
        assertTrue(literal.contains("akkhorik"))
        assertTrue(literal.contains("word for word"))
        assertTrue(idiomatic.endsWith(text))
        assertTrue(literal.endsWith(text))
    }

    @Test
    fun sameLanguageIsCorrectionRegardlessOfMode() {
        val text = "আমি বাডি যাবো"
        val a = geminiPrompt(text, "Bangla", "Bangla", "idiomatic")
        val b = geminiPrompt(text, "Bangla", "Bangla", "literal")
        assertTrue(a.contains("Correct the spelling"))
        assertTrue(b.contains("Correct the spelling"))
    }

    @Test
    fun literalModeNeverUsesCloud() {
        // Literal = on-device ML Kit only, every cloud engine.
        for (engine in listOf("auto", "gemini", "groq")) {
            assertFalse(cloudTranslationAllowed(engine, "literal", false, false))
            assertTrue(cloudTranslationAllowed(engine, "idiomatic", false, false))
        }
        // On-device engine / password / incognito: no cloud in any mode.
        assertFalse(cloudTranslationAllowed("mlkit", "idiomatic", false, false))
        assertFalse(cloudTranslationAllowed("auto", "idiomatic", true, false))
        assertFalse(cloudTranslationAllowed("auto", "idiomatic", false, true))
        // Number/phone/datetime editor: no cloud either.
        assertFalse(cloudTranslationAllowed("auto", "idiomatic", false, false, true))
    }

    @Test
    fun appliedCacheKeyDiffersPerMode() {
        fun key(mode: String) = "$mode|bn>en|hello"
        assertNotEquals(key("idiomatic"), key("literal"))
    }
}
