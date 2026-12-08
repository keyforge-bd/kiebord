package com.codepotro.borno.feature.ime.translit

import com.codepotro.borno.feature.ime.NativeEngine
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Translator source must resolve Avro/Borno words exactly like normal
 * composing: autocorrect + suggestion choice + native engine.
 */
class TranslatorAvroParityTest {

    @Test
    fun avroAutoCorrectExamplesMatchNormalTyping() {
        if (!NativeEngine.isAvailable()) return
        assertEquals("আমরা", PhoneticTransliteration.resolve("bn_avro", "amra", true))
        assertEquals("আপনি", PhoneticTransliteration.resolve("bn_avro", "apni", true))
        assertEquals("বললে", PhoneticTransliteration.resolve("bn_avro", "bolle", true))
        assertEquals("আমরা", PhoneticTransliteration.resolve("bn_borno", "amra", true))
    }

    @Test
    fun autoCorrectOffIsDirectNative() {
        if (!NativeEngine.isAvailable()) return
        assertEquals(
            NativeEngine.transliterate("bn_avro", "amra"),
            PhoneticTransliteration.resolve("bn_avro", "amra", false)
        )
    }

    @Test
    fun suggestionChoiceWins() {
        assertEquals(
            "কাস্টম",
            PhoneticTransliteration.resolve("bn_borno", "amra", true) { "কাস্টম" }
        )
    }
}
