package com.codepotro.borno.feature.ime.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Auto source language detection: script first, Latin stopwords. */
class TranslatorAutoDetectTest {

    @Test
    fun banglaScriptDetectsBangla() {
        assertEquals("bn", detectTranslateLanguage("আমি বাড়ি যাব"))
        assertEquals("bn", detectTranslateLanguage("কেমন আছো?"))
    }

    @Test
    fun englishDetectsEnglish() {
        assertEquals("en", detectTranslateLanguage("How are you today?"))
        assertEquals("en", detectTranslateLanguage("hello"))
    }

    @Test
    fun otherScriptsDetect() {
        assertEquals("hi", detectTranslateLanguage("आप कैसे हैं"))
        assertEquals("ar", detectTranslateLanguage("كيف حالك"))
        assertEquals("ur", detectTranslateLanguage("آپ کیسے ہیں ٹھیک"))
    }

    @Test
    fun latinStopwordsDetect() {
        assertEquals("es", detectTranslateLanguage("gracias por la ayuda"))
        assertEquals("fr", detectTranslateLanguage("merci pour le cadeau"))
        assertEquals("de", detectTranslateLanguage("danke für die Hilfe"))
    }

    @Test
    fun emptyIsNull() {
        assertNull(detectTranslateLanguage(""))
        assertNull(detectTranslateLanguage("   "))
        assertNull(detectTranslateLanguage("123 ?!"))
    }
}
