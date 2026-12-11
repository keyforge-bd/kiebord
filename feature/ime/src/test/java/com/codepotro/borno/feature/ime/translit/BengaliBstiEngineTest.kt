package com.codepotro.borno.feature.ime.translit

import org.junit.Assert.assertEquals
import org.junit.Test

class BengaliBstiEngineTest {

    private fun simulateTyping(sequence: List<String>, isTraditional: Boolean = false): String {
        var current = ""
        for (charStr in sequence) {
            current += charStr
            if (charStr == "র্" && isTraditional) {
                current = BengaliBstiEngine.applyRephReordering(current)
            } else {
                var idx = 0
                val isMacro = charStr.length > 1
                while (idx < charStr.length) {
                    val cp = charStr.codePointAt(idx)
                    current = BengaliBstiEngine.applyBstiRules(current, cp, isTraditional, isMacro)
                    idx += Character.charCount(cp)
                }
            }
        }
        return BengaliBstiEngine.cleanPending(current)
    }

    @Test
    fun testHasantaPlusKarIndependentVowelsBothModes() {
        val pairs = listOf(
            listOf("্", "া") to "আ",
            listOf("্", "ি") to "ই",
            listOf("্", "ী") to "ঈ",
            listOf("্", "ু") to "উ",
            listOf("্", "ূ") to "ঊ",
            listOf("্", "ৃ") to "ঋ",
            listOf("্", "ে") to "এ",
            listOf("্", "ৈ") to "ঐ",
            listOf("্", "ো") to "ও",
            listOf("্", "ৌ") to "ঔ",
            listOf("্", "ৗ") to "ঔ"
        )

        for ((input, expected) in pairs) {
            assertEquals("Traditional: $input", expected, simulateTyping(input, isTraditional = true))
            assertEquals("Modern: $input", expected, simulateTyping(input, isTraditional = false))
        }
    }

    @Test
    fun testDoubleHasantaAndA() {
        assertEquals("্\u200C", simulateTyping(listOf("্", "্"), isTraditional = true))
        assertEquals("্\u200C", simulateTyping(listOf("্", "্"), isTraditional = false))

        assertEquals("আ", simulateTyping(listOf("অ", "া"), isTraditional = true))
        assertEquals("আ", simulateTyping(listOf("অ", "া"), isTraditional = false))
    }

    @Test
    fun testExplicitZwjAfterHasantaSurvivesCleanPending() {
        // Bug hunt 2026-12-11: ক্ + ZWJ (half-form request, ZWNJ
        // key long-press) was stripped on commit while the ZWNJ
        // form was preserved.
        assertEquals(
            "ক্\u200D",
            BengaliBstiEngine.cleanPending("ক্\u200D")
        )
        assertEquals(
            "ক্\u200C",
            BengaliBstiEngine.cleanPending("ক্\u200C")
        )
        // A joiner after a plain letter is still dropped.
        assertEquals("ক", BengaliBstiEngine.cleanPending("ক\u200D"))
        assertEquals("ক", BengaliBstiEngine.cleanPending("ক\u200C"))
    }

    @Test
    fun testRaPlusJaPhala() {
        assertEquals("ব়্য", simulateTyping(listOf("র", "্য"), isTraditional = true))
        assertEquals("ব়্য", simulateTyping(listOf("র", "্য"), isTraditional = false))
    }

    @Test
    fun testTraditionalPreKarReordering() {
        // Typing 'ki': ি then ক -> কি
        assertEquals("কি", simulateTyping(listOf("ি", "ক"), isTraditional = true))
        // Typing 'ke': ে then ক -> কে
        assertEquals("কে", simulateTyping(listOf("ে", "ক"), isTraditional = true))
        // Typing 'koi': ৈ then ক -> কৈ
        assertEquals("কৈ", simulateTyping(listOf("ৈ", "ক"), isTraditional = true))

        // In Modern mode, typing ি then ক stays িক
        assertEquals("িক", simulateTyping(listOf("ি", "ক"), isTraditional = false))
    }

    @Test
    fun testDualKarCombination() {
        // Typing 'ko': ে then ক then া -> কো
        assertEquals("কো", simulateTyping(listOf("ে", "ক", "া"), isTraditional = true))
        // Typing 'kou': ে then ক then ৗ -> কৌ
        assertEquals("কৌ", simulateTyping(listOf("ে", "ক", "ৗ"), isTraditional = true))
        // Typing 'kai': ে then ক then ি -> কৈ
        assertEquals("কৈ", simulateTyping(listOf("ে", "ক", "ি"), isTraditional = true))
    }

    @Test
    fun testConjunctContinuationWithPreKar() {
        // ক + ি + ্ + ল -> ক্লি
        assertEquals("ক্লি", simulateTyping(listOf("ক", "ি", "্", "ল"), isTraditional = true))
    }

    @Test
    fun testParkedPreKarWithZwsp() {
        // Typing 'kali': কা + ি + ল -> কা + (parked ি) + ল -> কালি
        assertEquals("কালি", simulateTyping(listOf("ক", "া", "ি", "ল"), isTraditional = true))
        // Bijoy visual order for 'keli' is ে + ক + ি + ল, but ে+ক+ি is the
        // dual-kar ৈ syllable (কৈ), so this is কৈল — dual-kar wins, as in Bijoy.
        assertEquals("কৈল", simulateTyping(listOf("ে", "ক", "ি", "ল"), isTraditional = true))
    }

    @Test
    fun testDualKarAiFullWord() {
        // বৈঠক in Bijoy order: ে + ব + ি + ঠ + ক (was বেঠিক)
        assertEquals("বৈঠক", simulateTyping(listOf("ে", "ব", "ি", "ঠ", "ক"), isTraditional = true))
        // Conjunct dual-kar: ে + ক + ্ + ল + ি -> ক্লৈ
        assertEquals("ক্লৈ", simulateTyping(listOf("ে", "ক", "্", "ল", "ি"), isTraditional = true))
    }

    @Test
    fun testChandrabinduBeforePreKar() {
        // Facebook report: চাঁদের was coming out চােঁদর
        assertEquals("চাঁদের", simulateTyping(listOf("চ", "া", "ঁ", "ে", "দ", "র"), isTraditional = true))
        assertEquals("তাঁদের", simulateTyping(listOf("ত", "া", "ঁ", "ে", "দ", "র"), isTraditional = true))
        // ঁ + ি + দ -> ঁদি part
        assertEquals("চাঁদি", simulateTyping(listOf("চ", "া", "ঁ", "ি", "দ"), isTraditional = true))
        // Plain chandrabindu still works
        assertEquals("চাঁদ", simulateTyping(listOf("চ", "া", "ঁ", "দ"), isTraditional = true))
    }

    @Test
    fun testTraditionalRegressionWords() {
        assertEquals("কি", simulateTyping(listOf("ি", "ক"), isTraditional = true))
        assertEquals("কে", simulateTyping(listOf("ে", "ক"), isTraditional = true))
        assertEquals("কো", simulateTyping(listOf("ে", "ক", "া"), isTraditional = true))
        assertEquals("কৌ", simulateTyping(listOf("ে", "ক", "ৗ"), isTraditional = true))
        assertEquals("কর্ম", simulateTyping(listOf("ক", "ম", "র্"), isTraditional = true))
        assertEquals("ক্ষ", simulateTyping(listOf("ক", "্", "ষ"), isTraditional = true))
        assertEquals("বিদ্যা", simulateTyping(listOf("ি", "ব", "দ", "্য", "া"), isTraditional = true))
    }

    @Test
    fun testRephReordering() {
        // ক + র্ -> র্ক
        assertEquals("র্ক", simulateTyping(listOf("ক", "র্"), isTraditional = true))
        // কি + র্ -> র্কি
        assertEquals("র্কি", simulateTyping(listOf("ি", "ক", "র্"), isTraditional = true))
        // ভা + র্ -> র্ভা
        assertEquals("র্ভা", simulateTyping(listOf("ভ", "া", "র্"), isTraditional = true))
    }

    @Test
    fun testManualRephTraditional() {
        // Pack layouts (অক্ষর/InScript/Unijoy) have no র্ macro key:
        // cluster + র + ্ as separate keys must reorder like the র্ key.
        assertEquals("কর্ম", simulateTyping(listOf("ক", "ম", "র", "্"), isTraditional = true))
        assertEquals("সূর্য", simulateTyping(listOf("স", "ূ", "য", "র", "্"), isTraditional = true))
        assertEquals("বর্ণ", simulateTyping(listOf("ব", "ণ", "র", "্"), isTraditional = true))
        assertEquals("অর্থ", simulateTyping(listOf("অ", "থ", "র", "্"), isTraditional = true))
        assertEquals("কার্য", simulateTyping(listOf("ক", "া", "য", "র", "্"), isTraditional = true))
        assertEquals("কর্তা", simulateTyping(listOf("ক", "ত", "র", "্", "া"), isTraditional = true))
        assertEquals("বর্ণমালা", simulateTyping(listOf("ব", "ণ", "র", "্", "ম", "া", "ল", "া"), isTraditional = true))
        assertEquals("র্ত্র", simulateTyping(listOf("ত", "্", "র", "র", "্"), isTraditional = true))
        assertEquals("র্ব্য", simulateTyping(listOf("ব", "্", "য", "র", "্"), isTraditional = true))
        // Pre-kar on the reph cluster only occurs in Bijoy order.
        assertEquals("র্কি", simulateTyping(listOf("ি", "ক", "র", "্"), isTraditional = true))
        assertEquals("র্কে", simulateTyping(listOf("ে", "ক", "র", "্"), isTraditional = true))
    }

    @Test
    fun testManualRephLogicalOrderPreserved() {
        // Logical-first র+্ in Traditional mode must not flip: the র্
        // belongs to the following consonant.
        assertEquals("কর্ম", simulateTyping(listOf("ক", "র", "্", "ম"), isTraditional = true))
        assertEquals("বর্ণমালা", simulateTyping(listOf("ব", "র", "্", "ণ", "ম", "া", "ল", "া"), isTraditional = true))
        assertEquals("সূর্য", simulateTyping(listOf("স", "ূ", "র", "্", "য"), isTraditional = true))
        assertEquals("কার্য", simulateTyping(listOf("ক", "া", "র", "্", "য"), isTraditional = true))
        // Modern mode (Unijoy default) also reorders manual Bijoy-order
        // reph; logical order stays intact via the guards above.
        assertEquals("কর্ম", simulateTyping(listOf("ক", "ম", "র", "্"), isTraditional = false))
        assertEquals("বর্ণ", simulateTyping(listOf("ব", "ণ", "র", "্"), isTraditional = false))
        assertEquals("শর্মা", simulateTyping(listOf("শ", "ম", "া", "র", "্"), isTraditional = false))
        assertEquals("কর্ম", simulateTyping(listOf("ক", "র", "্", "ম"), isTraditional = false))
        assertEquals("সূর্য", simulateTyping(listOf("স", "ূ", "র", "্", "য"), isTraditional = false))
        assertEquals("কার্য", simulateTyping(listOf("ক", "া", "র", "্", "য"), isTraditional = false))
        // Modern Bijoy manual reph still works for bare target after
        // a short syllable and for kar-clusters.
        assertEquals("অর্থ", simulateTyping(listOf("অ", "থ", "র", "্"), isTraditional = false))
        assertEquals("সূর্য", simulateTyping(listOf("স", "ূ", "য", "র", "্"), isTraditional = false))
        assertEquals("দুর্গা", simulateTyping(listOf("দ", "ু", "গ", "া", "র", "্"), isTraditional = false))
    }

    @Test
    fun testModernManualRephDoesNotFlipLogicalConjuncts() {
        // Regression 2026-12-11: both-modes manual reph flipped
        // logical-order র্ in modern mode (corpus 1644/1647,
        // prose 408/415). Conjunct cluster + র্, bare onset after a
        // long prefix, and pre-kar cluster + র্ are logical typing.
        assertEquals("ঐশ্বর্য", simulateTyping(listOf("ঐ", "শ", "্", "ব", "র", "্", "য"), isTraditional = false))
        assertEquals("স্বর্ণ", simulateTyping(listOf("স", "্", "ব", "র", "্", "ণ"), isTraditional = false))
        assertEquals("স্পর্শ", simulateTyping(listOf("স", "্", "প", "র", "্", "শ"), isTraditional = false))
        assertEquals("যুক্তবর্ণ", simulateTyping(listOf("য", "ু", "ক", "্", "ত", "ব", "র", "্", "ণ"), isTraditional = false))
        assertEquals("স্বরবর্ণ", simulateTyping(listOf("স", "্", "ব", "র", "ব", "র", "্", "ণ"), isTraditional = false))
        assertEquals("কীবোর্ড", simulateTyping(listOf("ক", "ী", "ব", "ো", "র", "্", "ড"), isTraditional = false))
    }

    @Test
    fun testManualRephAfterKarClusterAndDecomposedNukta() {
        // Bijoy full cluster + kar before manual reph (bug hunt
        // 2026-12-11): শমা+র্ came out শমার্, দুগা+র্ দুগার্.
        assertEquals("শর্মা", simulateTyping(listOf("শ", "ম", "া", "র", "্"), isTraditional = true))
        assertEquals("দুর্গা", simulateTyping(listOf("দ", "ু", "গ", "া", "র", "্"), isTraditional = true))
        // Vowel-initial logical order still preserved.
        assertEquals("অকার্য", simulateTyping(listOf("অ", "ক", "া", "র", "্", "য"), isTraditional = true))
        // Decomposed ড় (ড+় from the alone-nukta key): nukta after
        // the jumped ি swapped before it; manual reph matches ড়.
        assertEquals("বাড়ি", simulateTyping(listOf("ব", "া", "ি", "ড", "়"), isTraditional = true))
        assertEquals("কার্ড়", simulateTyping(listOf("ক", "া", "ড", "়", "র", "্"), isTraditional = true))
    }

    @Test
    fun testChandrabinduReordering() {
        // ঁ + া -> া + ঁ
        assertEquals("াঁ", simulateTyping(listOf("ঁ", "া"), isTraditional = true))
        // ঁ + ্য -> ্য + ঁ
        assertEquals("্যঁ", simulateTyping(listOf("ঁ", "্য"), isTraditional = true))
    }
}
