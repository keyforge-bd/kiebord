package com.codepotro.borno.feature.ime.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class VoicePunctuationTest {

    @Test
    fun finalBanglaGetsDari() {
        assertEquals("আমি ঢাকায় থাকি।", VoiceSessionTracker.punctuateFinal("আমি ঢাকায় থাকি"))
    }

    @Test
    fun finalBanglaQuestionGetsQuestionMark() {
        assertEquals("তুমি কেমন আছো?", VoiceSessionTracker.punctuateFinal("তুমি কেমন আছো"))
        assertEquals("কিভাবে আসবে?", VoiceSessionTracker.punctuateFinal("কিভাবে আসবে"))
        assertEquals("তুমি খেয়েছো কি?", VoiceSessionTracker.punctuateFinal("তুমি খেয়েছো কি"))
    }

    @Test
    fun finalEnglishGetsPeriodOrQuestionMark() {
        assertEquals("I am going home.", VoiceSessionTracker.punctuateFinal("I am going home"))
        assertEquals("How are you?", VoiceSessionTracker.punctuateFinal("How are you"))
    }

    @Test
    fun recognizerPunctuationIsKept() {
        assertEquals("আমি ভালো আছি।", VoiceSessionTracker.punctuateFinal("আমি ভালো আছি।"))
        assertEquals("Really?", VoiceSessionTracker.punctuateFinal("Really?"))
    }

    @Test
    fun shortPauseInsertsCommaAndFinalAddsDari() {
        val tracker = VoiceSessionTracker()
        var editor = ""
        fun apply(edit: VoiceTextEdit) {
            editor = editor.dropLast(edit.deleteBeforeCursor) + edit.textToInsert
        }
        val before: (Int) -> String? = { n -> editor.takeLast(n) }

        apply(tracker.onPartialResult("মা বললেন খেয়ে যাও", before, nowMs = 1_000L))
        // 1.2s pause, then speech resumes extending the transcript.
        apply(tracker.onPartialResult("মা বললেন খেয়ে যাও তারপর বাইরে যেও", before, nowMs = 2_200L))
        assertEquals("মা বললেন খেয়ে যাও, তারপর বাইরে যেও", editor)

        apply(tracker.onFinalResult("মা বললেন খেয়ে যাও তারপর বাইরে যেও", before))
        assertEquals("মা বললেন খেয়ে যাও, তারপর বাইরে যেও। ", editor)
    }

    @Test
    fun mixedLanguagePunctuation() {
        assertEquals("How do you say ঢাকা?", VoiceSessionTracker.punctuateFinal("How do you say ঢাকা"))
        assertEquals("I live in ঢাকা.", VoiceSessionTracker.punctuateFinal("I live in ঢাকা"))
        assertEquals("আমি Dhaka যাব।", VoiceSessionTracker.punctuateFinal("আমি Dhaka যাব"))
    }

    @Test
    fun terminalInsideClosingQuoteNotDoubled() {
        assertEquals("সে বলল \"আমি যাব।\"", VoiceSessionTracker.punctuateFinal("সে বলল \"আমি যাব।\""))
        assertEquals("Really?", VoiceSessionTracker.punctuateFinal("Really?,"))
    }

    @Test
    fun pauseCommaSurvivesPartialRevisionAndFinalOnlyExtension() {
        val tracker = VoiceSessionTracker()
        var editor = ""
        fun apply(edit: VoiceTextEdit) {
            editor = editor.dropLast(edit.deleteBeforeCursor) + edit.textToInsert
        }
        val before: (Int) -> String? = { n -> editor.takeLast(n) }
        apply(tracker.onPartialResult("মা বললেন খেয়ে যাও", before, nowMs = 1_000L))
        apply(tracker.onPartialResult("মা বললেন খেয়ে যাও তারপর বাইরে যেও", before, nowMs = 2_200L))
        // Recognizer revises back, then re-extends quickly.
        apply(tracker.onPartialResult("মা বললেন খেয়ে যাও", before, nowMs = 2_400L))
        apply(tracker.onPartialResult("মা বললেন খেয়ে যাও তারপর বাইরে যেও", before, nowMs = 2_600L))
        assertEquals("মা বললেন খেয়ে যাও, তারপর বাইরে যেও", editor)

        val tracker2 = VoiceSessionTracker()
        editor = ""
        apply(tracker2.onPartialResult("মা বললেন খেয়ে যাও", before, nowMs = 1_000L))
        // Extension arrives only as the final result after a pause.
        apply(tracker2.onFinalResult("মা বললেন খেয়ে যাও তারপর বাইরে যেও", before, nowMs = 2_500L))
        assertEquals("মা বললেন খেয়ে যাও, তারপর বাইরে যেও। ", editor)
    }

    @Test
    fun noPauseNoComma() {
        val tracker = VoiceSessionTracker()
        var editor = ""
        fun apply(edit: VoiceTextEdit) {
            editor = editor.dropLast(edit.deleteBeforeCursor) + edit.textToInsert
        }
        val before: (Int) -> String? = { n -> editor.takeLast(n) }

        apply(tracker.onPartialResult("আমি আজ বাজারে", before, nowMs = 1_000L))
        apply(tracker.onPartialResult("আমি আজ বাজারে যাব", before, nowMs = 1_300L))
        assertEquals("আমি আজ বাজারে যাব", editor)
    }
}
