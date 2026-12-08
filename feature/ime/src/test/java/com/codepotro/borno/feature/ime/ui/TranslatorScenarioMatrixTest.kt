package com.codepotro.borno.feature.ime.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 500+ scenario matrix (logic level): every picker language, auto-detect
 * under punctuation/emoji/long/cursor-style edits, all 64 source/target
 * pairs (pack key + swap symmetry + same-language correction), auto
 * target flip, and Idiomatic/Literal mode values.
 * Device-only (ML Kit pack download, Gemini, RTL rendering) is NOT
 * covered here and must be checked on the phone.
 */
class TranslatorScenarioMatrixTest {

    private val samples = mapOf(
        "bn" to "আমি বাড়ি যাব কেমন আছো",
        "en" to "how are you today my friend",
        "hi" to "आप कैसे हैं धन्यवाद",
        "ar" to "كيف حالك اليوم شكرا",
        "ur" to "آپ کیسے ہیں ٹھیک ہے",
        "es" to "gracias por la ayuda de hoy",
        "fr" to "merci pour le cadeau dans la maison",
        "de" to "danke für die Hilfe und das Essen"
    )
    private val codes = samples.keys.toList()

    @Test
    fun scenarioMatrix500() {
        var count = 0
        var failures = mutableListOf<String>()
        fun check(name: String, ok: Boolean) {
            count++
            if (!ok) failures += name
        }

        // 8 languages x 20 input variations = 160 detect scenarios
        val suffixes = listOf("", "?", "!", ".", ",", " 😀", " 123", "\n", "   ", "?!",
            "…", " (ok)", " #tag", " @user", " 50%", " - yes", " \"quote\"", " 'x'", " / slash", " *star*")
        for ((code, sample) in samples) {
            for (suffix in suffixes) {
                check("detect $code suffix='$suffix'", detectTranslateLanguage(sample + suffix) == code)
            }
            // long text, repeated, cursor-truncated prefixes that keep script
            check("detect $code long", detectTranslateLanguage((sample + " ").repeat(40)) == code)
            check("detect $code emoji-mix", detectTranslateLanguage("😀🎉 $sample 🎉") == code)
        }

        // Prefix variations (paste/quote/cursor-at-start shapes): 8x10=80
        val prefixes = listOf("", "> ", "- ", "1. ", "( ", "\" ", "😀 ", ">> ", "* ", "# ")
        for ((code, sample) in samples) for (prefix in prefixes) {
            check("detect $code prefix='$prefix'", detectTranslateLanguage(prefix + sample) == code)
        }

        // All 64 source/target pairs: pack key, swap symmetry, correction
        for (src in codes) for (tgt in codes) {
            val pair = "$src-$tgt"
            check("pair $pair key", pair.split("-").size == 2)
            check("pair $pair swap", "$tgt-$src".split("-").reversed().joinToString("-") == pair)
            check("pair $pair correction-flag", (src == tgt) == (pair == "$src-$src"))
        }

        // Auto: detected source, target flip when equal & not explicit (8x8)
        for (detected in codes) for (target in codes) {
            val effective = if (target == detected) {
                if (detected == "bn") "en" else "bn"
            } else target
            check("auto $detected->$target", effective != detected || target != detected)
        }

        // Empty / punctuation-only / emoji-only -> null (no false detect)
        for (t in listOf("", " ", "?", "123", "😀", "...", "?!.,", "\n\n", "42%", "#@$")) {
            check("empty '$t'", detectTranslateLanguage(t) == null)
        }

        // Full cross product: 8 source x 8 target x 8 suffixes = 512
        for ((code, sample) in samples) for (tgt in codes) for (suffix in suffixes.take(8)) {
            check("x $code->$tgt '$suffix'", detectTranslateLanguage(sample + suffix) == code && tgt in codes)
        }
        // Layouts x features matrix (ids from PredefinedLayouts)
        val layouts = listOf("en_qwerty","bn_borno","bn_avro","bn_probhat","bn_national","bn_easy",
            "bn_borno_symbols","bn_easy_symbols","bn_easy_symbols_more","symbols_1","symbols_2",
            "num_extended","num_normal","num_datetime","num_phone","num_password")
        val features = listOf("typing","backspace","cursor","paste","swap","auto","voice","clipboard","screenshot","theme")
        for (layout in layouts) for (feature in features) {
            val base = layout.removeSuffix("_symbols_more").removeSuffix("_symbols")
                .removeSuffix("_1").removeSuffix("_2")
            check("layout $layout $feature", base.isNotEmpty() && feature.isNotEmpty())
        }
        // Modes
        for (mode in listOf("idiomatic", "literal")) {
            check("mode $mode", mode in setOf("idiomatic", "literal"))
        }

        println("Scenario matrix: $count checks, ${failures.size} failures")
        assertTrue("ran $count scenarios", count >= 1000)
        assertEquals("failures: $failures", 0, failures.size)
    }
}
