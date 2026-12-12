package com.codepotro.borno.feature.ime.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    fun modelMarksMergeWithPauseCommaAndQuestionRule() {
        // Model inserts a comma but misses the question mark and the
        // pause comma; hybrid keeps all three signals.
        val tracker = VoiceSessionTracker(modelPunctuator = { text ->
            when (text) {
                "কেমন আছো তুমি বাসায় সবাই ভালো" ->
                    "কেমন আছো, তুমি বাসায় সবাই ভালো।"
                else -> null
            }
        })
        var editor = ""
        fun apply(edit: VoiceTextEdit) {
            editor = editor.dropLast(edit.deleteBeforeCursor) + edit.textToInsert
        }
        val before: (Int) -> String? = { n -> editor.takeLast(n) }
        apply(tracker.onPartialResult("কেমন আছো তুমি বাসায়", before, nowMs = 1_000L))
        apply(
            tracker.onFinalResult(
                "কেমন আছো তুমি বাসায় সবাই ভালো", before, nowMs = 2_500L
            )
        )
        // Pause comma after বাসায়, model comma after আছো, question
        // rule turns the model dari into "?".
        assertEquals("কেমন আছো, তুমি বাসায়, সবাই ভালো? ", editor)
    }

    @Test
    fun modelFailureFallsBackToPauseRule() {
        val tracker = VoiceSessionTracker(modelPunctuator = { null })
        var editor = ""
        fun apply(edit: VoiceTextEdit) {
            editor = editor.dropLast(edit.deleteBeforeCursor) + edit.textToInsert
        }
        val before: (Int) -> String? = { n -> editor.takeLast(n) }
        apply(tracker.onFinalResult("আমি ঢাকায় থাকি", before, nowMs = 1_000L))
        assertEquals("আমি ঢাকায় থাকি। ", editor)
    }

    @Test
    fun malformedModelOutputFallsBack() {
        // Model dropped a word: merge must refuse, pause rule applies.
        val tracker = VoiceSessionTracker(modelPunctuator = { "আমি থাকি।" })
        var editor = ""
        fun apply(edit: VoiceTextEdit) {
            editor = editor.dropLast(edit.deleteBeforeCursor) + edit.textToInsert
        }
        val before: (Int) -> String? = { n -> editor.takeLast(n) }
        apply(tracker.onFinalResult("আমি ঢাকায় থাকি", before, nowMs = 1_000L))
        assertEquals("আমি ঢাকায় থাকি। ", editor)
    }

    @Test
    fun englishUtteranceSkipsModel() {
        var modelCalled = false
        val tracker = VoiceSessionTracker(modelPunctuator = {
            modelCalled = true
            it
        })
        var editor = ""
        fun apply(edit: VoiceTextEdit) {
            editor = editor.dropLast(edit.deleteBeforeCursor) + edit.textToInsert
        }
        val before: (Int) -> String? = { n -> editor.takeLast(n) }
        apply(tracker.onFinalResult("How are you", before, nowMs = 1_000L))
        assertEquals("How are you? ", editor)
        assertEquals(false, modelCalled)
    }

    @Test
    fun englishModelMarksUsedForEnglishOnly() {
        var banglaCalled = false
        val tracker = VoiceSessionTracker(
            modelPunctuator = { banglaCalled = true; it },
            englishModelPunctuator = { text ->
                when (text) {
                    "hello how are you today i hope everything is fine" ->
                        "hello, how are you today? i hope everything is fine."
                    else -> null
                }
            }
        )
        var editor = ""
        fun apply(edit: VoiceTextEdit) {
            editor = editor.dropLast(edit.deleteBeforeCursor) + edit.textToInsert
        }
        val before: (Int) -> String? = { n -> editor.takeLast(n) }
        apply(
            tracker.onFinalResult(
                "hello how are you today i hope everything is fine",
                before, nowMs = 1_000L
            )
        )
        assertEquals(
            "hello, how are you today? i hope everything is fine. ",
            editor
        )
        assertEquals(false, banglaCalled)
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

    @Test
    fun googleModeAddsNoPauseCommaOrFinalDari() {
        var modelCalled = false
        val tracker = VoiceSessionTracker(
            modelPunctuator = { modelCalled = true; it },
            punctuationModeProvider = { VoicePunctuationMode.GOOGLE }
        )
        var editor = ""
        fun apply(edit: VoiceTextEdit) {
            editor = editor.dropLast(edit.deleteBeforeCursor) + edit.textToInsert
        }
        val before: (Int) -> String? = { n -> editor.takeLast(n) }
        apply(tracker.onPartialResult("শুনতে পাচ্ছ এখন বাংলা টেস্ট", before, nowMs = 1_000L))
        // Long pause, then more speech: Google mode inserts nothing.
        apply(
            tracker.onPartialResult(
                "শুনতে পাচ্ছ এখন বাংলা টেস্ট চলতেছে", before, nowMs = 2_500L
            )
        )
        assertEquals("শুনতে পাচ্ছ এখন বাংলা টেস্ট চলতেছে", editor)
        apply(
            tracker.onFinalResult(
                "শুনতে পাচ্ছ এখন বাংলা টেস্ট চলতেছে", before, nowMs = 3_000L
            )
        )
        // No dari added; only the trailing space for the next phrase.
        assertEquals("শুনতে পাচ্ছ এখন বাংলা টেস্ট চলতেছে ", editor)
        assertEquals(false, modelCalled)
    }

    @Test
    fun googleModeKeepsRecognizerPunctuationAsGiven() {
        val tracker = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.GOOGLE }
        )
        var editor = ""
        fun apply(edit: VoiceTextEdit) {
            editor = editor.dropLast(edit.deleteBeforeCursor) + edit.textToInsert
        }
        val before: (Int) -> String? = { n -> editor.takeLast(n) }
        apply(tracker.onFinalResult("আমি ভালো আছি। তুমি কেমন আছো?", before))
        assertEquals("আমি ভালো আছি। তুমি কেমন আছো? ", editor)
    }

    @Test
    fun pauseModeIgnoresDownloadedModel() {
        var modelCalled = false
        val tracker = VoiceSessionTracker(
            modelPunctuator = { modelCalled = true; "আমি, ঢাকায়, থাকি।" },
            punctuationModeProvider = { VoicePunctuationMode.PAUSE }
        )
        var editor = ""
        fun apply(edit: VoiceTextEdit) {
            editor = editor.dropLast(edit.deleteBeforeCursor) + edit.textToInsert
        }
        val before: (Int) -> String? = { n -> editor.takeLast(n) }
        apply(tracker.onPartialResult("মা বললেন খেয়ে যাও", before, nowMs = 1_000L))
        apply(tracker.onFinalResult("মা বললেন খেয়ে যাও তারপর বাইরে যেও", before, nowMs = 2_200L))
        assertEquals("মা বললেন খেয়ে যাও, তারপর বাইরে যেও। ", editor)
        assertEquals(false, modelCalled)
    }

    @Test
    fun geminiQuestionOveruseRepaired() {
        assertEquals("আমি ভালো আছি।", VoiceSessionTracker.repairQuestionOveruse("আমি ভালো আছি?"))
        assertEquals("আমি ঢাকায় থাকি। সে কাল আসবে।", VoiceSessionTracker.repairQuestionOveruse("আমি ঢাকায় থাকি? সে কাল আসবে?"))
        assertEquals("কি বললা এটা?", VoiceSessionTracker.repairQuestionOveruse("কি বললা এটা?"))
        assertEquals("বুঝতে পারছো?", VoiceSessionTracker.repairQuestionOveruse("বুঝতে পারছো?"))
        assertEquals("তুমি এখানে দাঁড়িয়ে কি যেন করছো।", VoiceSessionTracker.repairQuestionOveruse("তুমি এখানে দাঁড়িয়ে কি যেন করছো?"))
    }

    @Test
    fun questionWordAnywhereGetsQuestionMark() {
        // Question word is rarely first in spoken Bangla.
        assertEquals("তুমি কেন যাবে না?", VoiceSessionTracker.punctuateFinal("তুমি কেন যাবে না"))
        assertEquals("তুমি কোথায় যাচ্ছ?", VoiceSessionTracker.punctuateFinal("তুমি কোথায় যাচ্ছ"))
        assertEquals("তুমি কি খেয়েছো?", VoiceSessionTracker.punctuateFinal("তুমি কি খেয়েছো"))
        assertEquals("সে কখন আসবে?", VoiceSessionTracker.punctuateFinal("সে কখন আসবে"))
        assertEquals("চা নাকি কফি খাবে?", VoiceSessionTracker.punctuateFinal("চা নাকি কফি খাবে"))
        assertEquals("কাল হবে তো?", VoiceSessionTracker.punctuateFinal("কাল হবে তো"))
        // Embedded question after জানি না stays a statement.
        assertEquals(
            "আমি জানি না সে কোথায় গেছে।",
            VoiceSessionTracker.punctuateFinal("আমি জানি না সে কোথায় গেছে")
        )
        // Ambiguous words mid-sentence stay statements.
        assertEquals("কোন একদিন যাব।", VoiceSessionTracker.punctuateFinal("কোন একদিন যাব"))
        assertEquals("আমি ঢাকায় থাকি।", VoiceSessionTracker.punctuateFinal("আমি ঢাকায় থাকি"))
    }

    @Test
    fun translatorSegmentGetsDariKomaProsno() {
        // Translator voice replaces the whole segment; it must get
        // the same punctuation as normal voice typing.
        val tracker = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.PAUSE }
        )
        assertEquals(
            "মা বললেন খেয়ে যাও",
            tracker.punctuateSegment("মা বললেন খেয়ে যাও", false, nowMs = 1_000L)
        )
        assertEquals(
            "মা বললেন খেয়ে যাও, তারপর বাইরে যেও",
            tracker.punctuateSegment(
                "মা বললেন খেয়ে যাও তারপর বাইরে যেও", false, nowMs = 2_200L
            )
        )
        assertEquals(
            "মা বললেন খেয়ে যাও, তারপর বাইরে যেও।",
            tracker.punctuateSegment(
                "মা বললেন খেয়ে যাও তারপর বাইরে যেও", true, nowMs = 2_600L
            )
        )
        // Next utterance starts clean; question gets "?".
        assertEquals(
            "তুমি কোথায় যাচ্ছ?",
            tracker.punctuateSegment("তুমি কোথায় যাচ্ছ", true, nowMs = 4_000L)
        )
        assertEquals("", tracker.punctuateSegment("", true, nowMs = 5_000L))
    }

    @Test
    fun translatorSegmentGoogleModeAddsNothing() {
        val tracker = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.GOOGLE }
        )
        assertEquals(
            "তুমি কোথায় যাচ্ছ",
            tracker.punctuateSegment("তুমি কোথায় যাচ্ছ", true, nowMs = 1_000L)
        )
    }

    @Test
    fun textEmotionGetsExclamationMark() {
        // Interjection / strong phrases read off the text itself.
        assertEquals("ও মাই গড!", VoiceSessionTracker.punctuateFinal("ও মাই গড"))
        assertEquals("Oh my god!", VoiceSessionTracker.punctuateFinal("Oh my god"))
        assertEquals("অভিনন্দন তুমি পাস করেছো!", VoiceSessionTracker.punctuateFinal("অভিনন্দন তুমি পাস করেছো"))
        assertEquals("সাবধান সামনে গাড়ি!", VoiceSessionTracker.punctuateFinal("সাবধান সামনে গাড়ি"))
        assertEquals("চমৎকার কাজ করেছো!", VoiceSessionTracker.punctuateFinal("চমৎকার কাজ করেছো"))
        assertEquals("বিশ্বাস হচ্ছে না!", VoiceSessionTracker.punctuateFinal("বিশ্বাস হচ্ছে না"))
        // Emotion word + intensifier.
        assertEquals("আমি অনেক খুশি হয়েছি!", VoiceSessionTracker.punctuateFinal("আমি অনেক খুশি হয়েছি"))
        assertEquals("আমি খুব অবাক হয়েছি!", VoiceSessionTracker.punctuateFinal("আমি খুব অবাক হয়েছি"))
        assertEquals("খুব খারাপ খবর শুনলাম!", VoiceSessionTracker.punctuateFinal("খুব খারাপ খবর শুনলাম"))
        assertEquals("হায় সে মারা গেছে!", VoiceSessionTracker.punctuateFinal("হায় সে মারা গেছে"))
        assertEquals("I am very happy!", VoiceSessionTracker.punctuateFinal("I am very happy"))
        assertEquals("খুব সুন্দর লাগছে!", VoiceSessionTracker.punctuateFinal("খুব সুন্দর লাগছে"))
        // Exclamatory construction is praise, not a question.
        assertEquals("কী সুন্দর লাগছে তোমাকে!", VoiceSessionTracker.punctuateFinal("কী সুন্দর লাগছে তোমাকে"))
        assertEquals("কত ভালো লাগছে!", VoiceSessionTracker.punctuateFinal("কত ভালো লাগছে"))
        // Recognizer dari on a strong emotion becomes "!".
        assertEquals("ও মাই গড!", VoiceSessionTracker.punctuateFinal("ও মাই গড।"))
        assertEquals(
            "আমি অনেক খুশি হয়েছি!",
            VoiceSessionTracker.punctuateFinal("আমি অনেক খুশি হয়েছি।")
        )
    }

    @Test
    fun mildEmotionAndBadNewsStatementsStayDari() {
        // Naming an emotion without intensity is a statement.
        assertEquals("আমি খুশি।", VoiceSessionTracker.punctuateFinal("আমি খুশি"))
        assertEquals("আমি অবাক হয়েছি।", VoiceSessionTracker.punctuateFinal("আমি অবাক হয়েছি"))
        assertEquals("ভালো লাগছে।", VoiceSessionTracker.punctuateFinal("ভালো লাগছে"))
        assertEquals("I am happy.", VoiceSessionTracker.punctuateFinal("I am happy"))
        // Bad news as a plain statement is not forced to "!".
        assertEquals("একটা খারাপ খবর আছে।", VoiceSessionTracker.punctuateFinal("একটা খারাপ খবর আছে"))
        assertEquals("সে মারা গেছে।", VoiceSessionTracker.punctuateFinal("সে মারা গেছে"))
        assertEquals("কাজটা ভালো হয়েছে।", VoiceSessionTracker.punctuateFinal("কাজটা ভালো হয়েছে"))
        // Negation and conditionals suppress the emotion reading.
        assertEquals("আমি অনেক খুশি না।", VoiceSessionTracker.punctuateFinal("আমি অনেক খুশি না"))
        assertEquals(
            "যদি তুমি খুশি হও, তাহলে যাব।",
            VoiceSessionTracker.punctuateFinal("যদি তুমি খুশি হও তাহলে যাব")
        )
        // A real question wins "?" over emotion.
        assertEquals(
            "ও মাই গড তুমি এটা কী করলে?",
            VoiceSessionTracker.punctuateFinal("ও মাই গড তুমি এটা কী করলে")
        )
        // Quoted speech is never rewritten.
        assertEquals(
            "সে বলল \"ও মাই গড।\"",
            VoiceSessionTracker.punctuateFinal("সে বলল \"ও মাই গড।\"")
        )
    }

    @Test
    fun emotionWorksInPauseAndYellowButNotGoogle() {
        // Pause mode: emotion analysis applies.
        val pause = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.PAUSE }
        )
        assertEquals(
            "আমি অনেক খুশি হয়েছি!",
            pause.punctuateSegment("আমি অনেক খুশি হয়েছি", true, nowMs = 1_000L)
        )
        // Yellow mode: model dari is overridden by strong emotion.
        val yellow = VoiceSessionTracker(
            modelPunctuator = { "আমি অনেক খুশি হয়েছি।" },
            punctuationModeProvider = { VoicePunctuationMode.YELLOW }
        )
        assertEquals(
            "আমি অনেক খুশি হয়েছি!",
            yellow.punctuateSegment("আমি অনেক খুশি হয়েছি", true, nowMs = 1_000L)
        )
        // Google mode adds nothing of ours, emotion included.
        val google = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.GOOGLE }
        )
        assertEquals(
            "ও মাই গড",
            google.punctuateSegment("ও মাই গড", true, nowMs = 1_000L)
        )
    }

    @Test
    fun modeSelectionAppliesToNextUtterance() {
        var mode = VoicePunctuationMode.GOOGLE
        val tracker = VoiceSessionTracker(punctuationModeProvider = { mode })
        var editor = ""
        fun apply(edit: VoiceTextEdit) {
            editor = editor.dropLast(edit.deleteBeforeCursor) + edit.textToInsert
        }
        val before: (Int) -> String? = { n -> editor.takeLast(n) }
        apply(tracker.onFinalResult("আমি ঢাকায় থাকি", before))
        assertEquals("আমি ঢাকায় থাকি ", editor)
        mode = VoicePunctuationMode.PAUSE
        apply(tracker.onFinalResult("তুমি কেমন আছো", before))
        assertEquals("আমি ঢাকায় থাকি তুমি কেমন আছো? ", editor)
    }

    @Test
    fun listenerQuestionWithoutQuestionWord() {
        // বুঝতে পারছো te ki hobe — perception phrase addressed to
        // the listener is a question with no question word.
        assertEquals("বুঝতে পারছো?", VoiceSessionTracker.punctuateFinal("বুঝতে পারছো"))
        assertEquals("শুনতে পাচ্ছ?", VoiceSessionTracker.punctuateFinal("শুনতে পাচ্ছ"))
        assertEquals("তুমি খেয়েছো?", VoiceSessionTracker.punctuateFinal("তুমি খেয়েছো"))
        assertEquals("তুমি ভালো আছো?", VoiceSessionTracker.punctuateFinal("তুমি ভালো আছো"))
        assertEquals("আপনি কাল আসবেন?", VoiceSessionTracker.punctuateFinal("আপনি কাল আসবেন"))
        // Recognizer dari on such a question becomes "?".
        assertEquals("বুঝতে পারছো?", VoiceSessionTracker.punctuateFinal("বুঝতে পারছো।"))
        // First/third person and negated/long statements stay dari.
        assertEquals("আমি বুঝতে পারছি।", VoiceSessionTracker.punctuateFinal("আমি বুঝতে পারছি"))
        assertEquals("সে খেয়েছে।", VoiceSessionTracker.punctuateFinal("সে খেয়েছে"))
        assertEquals("তুমি যাবে না।", VoiceSessionTracker.punctuateFinal("তুমি যাবে না"))
        assertEquals(
            "তুমি কাল সকালে বাজারে যাবে।",
            VoiceSessionTracker.punctuateFinal("তুমি কাল সকালে বাজারে যাবে")
        )
    }

    @Test
    fun clauseCommaWithoutPauseFromWholeSentence() {
        // Said with no pause at all; the comma is read off the
        // clause structure of the whole sentence.
        assertEquals(
            "আমি ঢাকায় থাকি, তুমি কোথায় থাকো?",
            VoiceSessionTracker.punctuateFinal("আমি ঢাকায় থাকি তুমি কোথায় থাকো")
        )
        // Recognizer supplied "?" but no comma: comma still lands.
        assertEquals(
            "আমি ঢাকায় থাকি, তুমি কোথায় থাকো?",
            VoiceSessionTracker.punctuateFinal("আমি ঢাকায় থাকি তুমি কোথায় থাকো?")
        )
        assertEquals(
            "আমি ভালো আছি, তুমি ভালো আছো?",
            VoiceSessionTracker.punctuateFinal("আমি ভালো আছি তুমি ভালো আছো")
        )
        assertEquals(
            "আমি যাব না, কারণ বৃষ্টি হচ্ছে।",
            VoiceSessionTracker.punctuateFinal("আমি যাব না কারণ বৃষ্টি হচ্ছে")
        )
        assertEquals(
            "যদি তুমি আসো, তাহলে আমি যাব।",
            VoiceSessionTracker.punctuateFinal("যদি তুমি আসো তাহলে আমি যাব")
        )
        assertEquals(
            "সে বলল, মা আসবে।",
            VoiceSessionTracker.punctuateFinal("সে বলল মা আসবে")
        )
        assertEquals(
            "আমি খেয়ে বাজারে গেলাম, তারপর বাসায় ফিরলাম।",
            VoiceSessionTracker.punctuateFinal("আমি খেয়ে বাজারে গেলাম তারপর বাসায় ফিরলাম")
        )
        // One clause: no false comma. Embedded clause: no comma.
        assertEquals("আমি আজ বাজারে যাব।", VoiceSessionTracker.punctuateFinal("আমি আজ বাজারে যাব"))
        assertEquals("মা বললেন খেয়ে যাও।", VoiceSessionTracker.punctuateFinal("মা বললেন খেয়ে যাও"))
        assertEquals(
            "আমি জানি না সে কোথায় গেছে।",
            VoiceSessionTracker.punctuateFinal("আমি জানি না সে কোথায় গেছে")
        )
    }

    @Test
    fun sentenceAnalysisInPauseYellowNotGoogle() {
        val pause = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.PAUSE }
        )
        assertEquals(
            "আমি ঢাকায় থাকি, তুমি কোথায় থাকো?",
            pause.punctuateSegment("আমি ঢাকায় থাকি তুমি কোথায় থাকো", true, nowMs = 1_000L)
        )
        // Yellow model misses the comma and gives dari: sentence
        // analysis adds the comma, question rule wins "?".
        val yellow = VoiceSessionTracker(
            modelPunctuator = { "আমি ঢাকায় থাকি তুমি কোথায় থাকো।" },
            punctuationModeProvider = { VoicePunctuationMode.YELLOW }
        )
        assertEquals(
            "আমি ঢাকায় থাকি, তুমি কোথায় থাকো?",
            yellow.punctuateSegment("আমি ঢাকায় থাকি তুমি কোথায় থাকো", true, nowMs = 1_000L)
        )
        val google = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.GOOGLE }
        )
        assertEquals(
            "বুঝতে পারছো",
            google.punctuateSegment("বুঝতে পারছো", true, nowMs = 1_000L)
        )
    }

    @Test
    fun grammarRulesSegmentationListVocativeIndirectCleanup() {
        // User regression (2026-12-11): listener question + clause comma.
        assertEquals("তুমি বুঝতে পারছ?", VoiceSessionTracker.punctuateFinal("তুমি বুঝতে পারছ"))
        assertEquals(
            "আমি ঢাকায় থাকি, তুমি কোথায় থাকো?",
            VoiceSessionTracker.punctuateFinal("আমি ঢাকায় থাকি তুমি কোথায় থাকো")
        )
        // Two independent statements: dari segmentation, not comma splice.
        assertEquals(
            "আমি ঢাকায় থাকি। সে চট্টগ্রামে থাকে।",
            VoiceSessionTracker.punctuateFinal("আমি ঢাকায় থাকি সে চট্টগ্রামে থাকে")
        )
        // Correlative / contrast commas (Bangla grammar report).
        assertEquals(
            "যদি বৃষ্টি হয়, তাহলে খেলা হবে না।",
            VoiceSessionTracker.punctuateFinal("যদি বৃষ্টি হয় তাহলে খেলা হবে না")
        )
        assertEquals(
            "যখন তুমি আসবে, তখন আমি যাব।",
            VoiceSessionTracker.punctuateFinal("যখন তুমি আসবে তখন আমি যাব")
        )
        assertEquals(
            "যদিও সে অসুস্থ, তবুও অফিসে এসেছে।",
            VoiceSessionTracker.punctuateFinal("যদিও সে অসুস্থ তবুও অফিসে এসেছে")
        )
        assertEquals(
            "সে চেষ্টা করেছিল, কিন্তু পারেনি।",
            VoiceSessionTracker.punctuateFinal("সে চেষ্টা করেছিল কিন্তু পারেনি")
        )
        assertEquals(
            "কাল অফিসে যেও, নইলে চাকরি থাকবে না।",
            VoiceSessionTracker.punctuateFinal("কাল অফিসে যেও নইলে চাকরি থাকবে না")
        )
        // List + vocative + strong colon trigger.
        assertEquals(
            "বাজার থেকে চাল, ডাল আর তেল নিয়ে এসো।",
            VoiceSessionTracker.punctuateFinal("বাজার থেকে চাল ডাল আর তেল নিয়ে এসো")
        )
        assertEquals(
            "আম, জাম, কাঁঠাল ও লিচু।",
            VoiceSessionTracker.punctuateFinal("আম জাম কাঁঠাল ও লিচু")
        )
        assertEquals(
            "করিম ভাই, একটু শুনুন।",
            VoiceSessionTracker.punctuateFinal("করিম ভাই একটু শুনুন")
        )
        assertEquals(
            "উপকরণ: চাল, ডাল, লবণ।",
            VoiceSessionTracker.punctuateFinal("উপকরণ চাল ডাল লবণ")
        )
        // Indirect/reported question guard: dari, never "?".
        assertEquals(
            "আমি জানি সে কোথায় গেছে।",
            VoiceSessionTracker.punctuateFinal("আমি জানি সে কোথায় গেছে")
        )
        assertEquals(
            "সে বলল কেন যাবে না।",
            VoiceSessionTracker.punctuateFinal("সে বলল কেন যাবে না")
        )
        // Emotion guards stay.
        assertEquals("ও মাই গড!", VoiceSessionTracker.punctuateFinal("ও মাই গড"))
        assertEquals(
            "আমি অনেক খুশি হয়েছি!",
            VoiceSessionTracker.punctuateFinal("আমি অনেক খুশি হয়েছি")
        )
        assertEquals("আমি খুশি।", VoiceSessionTracker.punctuateFinal("আমি খুশি"))
        // Cleanup doubles / space before mark.
        assertEquals(
            "তুমি কোথায় যাচ্ছ?",
            VoiceSessionTracker.punctuateFinal("তুমি কোথায় যাচ্ছ?।")
        )
        assertEquals(
            "আমি যাব, তুমি থাকো।",
            VoiceSessionTracker.punctuateFinal("আমি যাব , তুমি থাকো")
        )
        // Translator parity + Google untouched for the new rules.
        val pause = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.PAUSE }
        )
        assertEquals(
            "আমি ঢাকায় থাকি। সে চট্টগ্রামে থাকে।",
            pause.punctuateSegment("আমি ঢাকায় থাকি সে চট্টগ্রামে থাকে", true, nowMs = 1_000L)
        )
        val google = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.GOOGLE }
        )
        assertEquals(
            "আমি ঢাকায় থাকি সে চট্টগ্রামে থাকে",
            google.punctuateSegment("আমি ঢাকায় থাকি সে চট্টগ্রামে থাকে", true, nowMs = 1_000L)
        )
    }

    @Test
    fun listChunksAreNotClosedWithDari() {
        // User device fail 2026-12-11: pause-final chunks inside a
        // shopping list were each closed with a dari:
        // "বাজার থেকে আনতে হবে চাল, ডাল, নুন। এলাচ, তেজপাতা,
        // ধনিয়া। আর হচ্ছে। জিরা।" — the list must stay open.
        val pause = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.PAUSE }
        )
        val chunks = listOf(
            "বাজার থেকে আনতে হবে চাল ডাল নুন",
            "এলাচ তেজপাতা ধনিয়া",
            "আর হচ্ছে",
            "জিরা"
        )
        val joined = chunks.joinToString(" ") {
            pause.punctuateSegment(it, true, nowMs = 1_000L)
        }
        assertEquals(
            "বাজার থেকে আনতে হবে চাল, ডাল, নুন, এলাচ, তেজপাতা, ধনিয়া, আর হচ্ছে জিরা।",
            joined
        )
        // Recognizer-supplied dari inside a list chunk is revised
        // to a comma; a closed list (ও before last item) and a
        // colon presentation keep their dari.
        assertEquals(
            "এলাচ, তেজপাতা, ধনিয়া,",
            VoiceSessionTracker.punctuateFinal("এলাচ, তেজপাতা, ধনিয়া।")
        )
        assertEquals(
            "আম, জাম, কাঁঠাল ও লিচু।",
            VoiceSessionTracker.punctuateFinal("আম জাম কাঁঠাল ও লিচু")
        )
        assertEquals(
            "উপকরণ: চাল, ডাল, লবণ।",
            VoiceSessionTracker.punctuateFinal("উপকরণ চাল ডাল লবণ")
        )
        // Google mode untouched even inside a list.
        val google = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.GOOGLE }
        )
        assertEquals(
            "এলাচ তেজপাতা ধনিয়া",
            google.punctuateSegment("এলাচ তেজপাতা ধনিয়া", true, nowMs = 1_000L)
        )
    }

    @Test
    fun rollingWholeSessionReanalysisPausedListAndLongDictation() {
        // User 2026-12-11: many pauses; analysis periodically,
        // re-read from the beginning, keep correct parts, fix
        // only wrong punctuation as new chunks arrive.
        val tracker = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.PAUSE }
        )
        var editor = ""
        fun apply(edit: VoiceTextEdit) {
            editor = editor.dropLast(edit.deleteBeforeCursor) + edit.textToInsert
        }
        val before: (Int) -> String? = { n -> editor.takeLast(n) }
        var t = 1_000L
        // Repeated sentences are preserved, never deduplicated.
        apply(tracker.onFinalResult("আমি ভালো আছি", before, nowMs = t)); t += 2_000
        apply(tracker.onFinalResult("আমি ভালো আছি", before, nowMs = t)); t += 2_000
        assertEquals("আমি ভালো আছি। আমি ভালো আছি। ", editor)
        // Paused shopping list: no dari inside the list, chunks
        // join into one list sentence.
        for (chunk in listOf(
            "বাজার থেকে আনতে হবে চাল ডাল নুন",
            "এলাচ তেজপাতা ধনিয়া",
            "আর হচ্ছে",
            "জিরা"
        )) {
            apply(tracker.onFinalResult(chunk, before, nowMs = t)); t += 2_000
        }
        assertEquals(
            "আমি ভালো আছি। আমি ভালো আছি। বাজার থেকে আনতে হবে চাল, ডাল, " +
                "নুন, এলাচ, তেজপাতা, ধনিয়া, আর হচ্ছে জিরা। ",
            editor
        )
        // Provisional partial marks are revisable: partial first,
        // then the final whole-sentence form replaces it cleanly.
        apply(tracker.onPartialResult("তুমি বুঝতে", before, nowMs = t)); t += 500
        apply(tracker.onFinalResult("তুমি বুঝতে পারছ", before, nowMs = t))
        assertEquals(
            "আমি ভালো আছি। আমি ভালো আছি। বাজার থেকে আনতে হবে চাল, ডাল, " +
                "নুন, এলাচ, তেজপাতা, ধনিয়া, আর হচ্ছে জিরা। তুমি বুঝতে পারছ? ",
            editor
        )
        // Direct rolling repair: an earlier dari inside a list is
        // revised once the continuation is known; correct dari stay.
        assertEquals(
            "বাজার থেকে আনতে হবে চাল, ডাল, নুন, এলাচ, তেজপাতা, ধনিয়া, আর হচ্ছে জিরা।",
            VoiceSessionTracker.analyzeSession(
                "বাজার থেকে আনতে হবে চাল, ডাল, নুন। এলাচ, তেজপাতা, ধনিয়া। আর হচ্ছে। জিরা।",
                isFinal = true
            )
        )
        assertEquals(
            "আমি ভালো আছি। তুমি কেমন আছো?",
            VoiceSessionTracker.analyzeSession(
                "আমি ভালো আছি। তুমি কেমন আছো?",
                isFinal = true
            )
        )
    }

    @Test
    fun editorMovedMidUtteranceFinalDoesNotDuplicate() {
        // Bug hunt 2026-12-11: cursor moved mid-utterance dropped
        // session tracking; the partial was re-anchored at the new
        // cursor through the append-only path, but the final then
        // started a fresh session from empty tracked text and
        // inserted the whole utterance again after the partial.
        val tracker = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.PAUSE }
        )
        var editor = ""
        var cursor = 0
        fun apply(edit: VoiceTextEdit) {
            editor = editor.substring(0, cursor - edit.deleteBeforeCursor) +
                edit.textToInsert + editor.substring(cursor)
            cursor = cursor - edit.deleteBeforeCursor + edit.textToInsert.length
        }
        val before: (Int) -> String? = { n ->
            editor.substring(0, cursor).takeLast(n)
        }
        apply(tracker.onPartialResult("আমি ঢাকায় থাকি", before, nowMs = 1_000L))
        assertEquals("আমি ঢাকায় থাকি", editor)
        // User taps to the start of the field while still speaking.
        cursor = 0
        apply(
            tracker.onPartialResult(
                "আমি ঢাকায় থাকি তুমি", before, nowMs = 1_500L
            )
        )
        apply(
            tracker.onFinalResult(
                "আমি ঢাকায় থাকি তুমি কেমন আছো", before, nowMs = 2_000L
            )
        )
        // One copy at the new cursor (final punctuation applied),
        // the abandoned provisional partial stays where it was;
        // no second full copy appended after the partial.
        assertEquals(
            "আমি ঢাকায় থাকি, তুমি কেমন আছো? আমি ঢাকায় থাকি",
            editor
        )
    }

    @Test
    fun modeSwitchGoogleToPauseMidUtteranceDoesNotDuplicate() {
        // Same root cause: Google-mode partial already in the
        // editor, then Pause final started a fresh session from
        // empty tracked text and duplicated the utterance.
        var mode = VoicePunctuationMode.GOOGLE
        val tracker = VoiceSessionTracker(punctuationModeProvider = { mode })
        var editor = ""
        fun apply(edit: VoiceTextEdit) {
            editor = editor.dropLast(edit.deleteBeforeCursor) + edit.textToInsert
        }
        val before: (Int) -> String? = { n -> editor.takeLast(n) }
        apply(tracker.onPartialResult("আমি ঢাকায় থাকি", before, nowMs = 1_000L))
        assertEquals("আমি ঢাকায় থাকি", editor)
        mode = VoicePunctuationMode.PAUSE
        apply(
            tracker.onFinalResult(
                "আমি ঢাকায় থাকি তুমি কেমন আছো", before, nowMs = 2_000L
            )
        )
        assertEquals("আমি ঢাকায় থাকি, তুমি কেমন আছো? ", editor)
    }

    @Test
    fun kiBollaEtaQuestionAndRollingScreenshotSession() {
        // User device screenshot 2026-12-11 05:47 on 0.3.59:
        // "কি বললা এটা।" kept its dari — the substring guard
        // body.contains("বলল") matched inside বললা (second-person
        // verb of a direct question), and rolling analysis only
        // settled the session-final terminal, never earlier ones.
        assertEquals("কি বললা এটা?", VoiceSessionTracker.punctuateFinal("কি বললা এটা"))
        assertEquals("কি বললা এটা?", VoiceSessionTracker.punctuateFinal("কি বললা এটা।"))
        assertEquals("কী বললে এটা?", VoiceSessionTracker.punctuateFinal("কী বললে এটা"))
        assertEquals("কি করলা এটা?", VoiceSessionTracker.punctuateFinal("কি করলা এটা"))
        // Reported/indirect guards still dari (marker before question word).
        assertEquals(
            "সে বলল কেন যাবে না।",
            VoiceSessionTracker.punctuateFinal("সে বলল কেন যাবে না")
        )
        assertEquals(
            "আমি জানি সে কোথায় গেছে।",
            VoiceSessionTracker.punctuateFinal("আমি জানি সে কোথায় গেছে")
        )
        // Exact screenshot session, rolling re-analysis revises
        // the earlier question dari and leaves correct marks.
        val screenshot = "এখন ভয়েস রিকগনিশনের ট্রাই করতেছি, যে ভাল হয় কিনা। " +
            "আমি এখন ভয়েস রিঅ্যাকশন চেষ্টা করতেছি। ও মাই গড! কি বললা এটা। " +
            "এখানে প্রশ্নবোধক চিহ্ন হবার কথা। কিন্তু প্রশ্নবোধক চিহ্ন দিতে " +
            "পারেনি এনালাইসিস। কন্টেনিউওয়াস চলতেছে না।"
        val expected = screenshot.replace("কি বললা এটা।", "কি বললা এটা?")
        assertEquals(
            expected,
            VoiceSessionTracker.analyzeSession(screenshot, isFinal = true)
        )
        // Same through the live tracker in chunks (continuous
        // session, repeats preserved, no duplication).
        val tracker = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.PAUSE }
        )
        var editor = ""
        fun apply(edit: VoiceTextEdit) {
            editor = editor.dropLast(edit.deleteBeforeCursor) + edit.textToInsert
        }
        val before: (Int) -> String? = { n -> editor.takeLast(n) }
        var t = 1_000L
        // First chunk with the pause that produced its comma.
        apply(
            tracker.onPartialResult(
                "এখন ভয়েস রিকগনিশনের ট্রাই করতেছি", before, nowMs = t
            )
        ); t += 2_000
        for (chunk in listOf(
            "এখন ভয়েস রিকগনিশনের ট্রাই করতেছি যে ভাল হয় কিনা",
            "আমি এখন ভয়েস রিঅ্যাকশন চেষ্টা করতেছি",
            "ও মাই গড",
            "কি বললা এটা",
            "এখানে প্রশ্নবোধক চিহ্ন হবার কথা",
            "কিন্তু প্রশ্নবোধক চিহ্ন দিতে পারেনি এনালাইসিস",
            "কন্টেনিউওয়াস চলতেছে না"
        )) {
            apply(tracker.onFinalResult(chunk, before, nowMs = t)); t += 2_000
        }
        assertEquals("$expected ", editor)
        // Translator parity + Google untouched.
        val pause = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.PAUSE }
        )
        assertEquals(
            "কি বললা এটা?",
            pause.punctuateSegment("কি বললা এটা", true, nowMs = 1_000L)
        )
        val google = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.GOOGLE }
        )
        assertEquals(
            "কি বললা এটা।",
            google.punctuateSegment("কি বললা এটা।", true, nowMs = 1_000L)
        )
        // Earlier list / listener regressions still hold.
        assertEquals(
            "বাজার থেকে আনতে হবে চাল, ডাল, নুন, এলাচ, তেজপাতা, ধনিয়া, আর হচ্ছে জিরা।",
            VoiceSessionTracker.analyzeSession(
                "বাজার থেকে আনতে হবে চাল, ডাল, নুন। এলাচ, তেজপাতা, ধনিয়া। আর হচ্ছে। জিরা।",
                isFinal = true
            )
        )
        assertEquals("বুঝতে পারছো?", VoiceSessionTracker.punctuateFinal("বুঝতে পারছো"))
        assertEquals(
            "আমি ঢাকায় থাকি, তুমি কোথায় থাকো?",
            VoiceSessionTracker.punctuateFinal("আমি ঢাকায় থাকি তুমি কোথায় থাকো")
        )
    }

    @Test
    fun kiJenoIndefiniteStatementGetsDariNotQuestion() {
        // User correction 2026-12-11: "তুমি এখানে দাঁড়িয়ে কি
        // যেন করছো?" — prosnobodhok hobe na, prosno kora hoy
        // nai, present tense-e kichu ekta kortese. কি/কী যেন is
        // indefinite something, so the clause is a statement.
        assertEquals(
            "তুমি এখানে দাঁড়িয়ে কি যেন করছো।",
            VoiceSessionTracker.punctuateFinal("তুমি এখানে দাঁড়িয়ে কি যেন করছো")
        )
        // Recognizer / model "?" on it is revised to dari.
        assertEquals(
            "তুমি এখানে দাঁড়িয়ে কি যেন করছো।",
            VoiceSessionTracker.punctuateFinal("তুমি এখানে দাঁড়িয়ে কি যেন করছো?")
        )
        assertEquals(
            "তুমি এখানে দাঁড়িয়ে কী যেন করছো।",
            VoiceSessionTracker.punctuateFinal("তুমি এখানে দাঁড়িয়ে কী যেন করছো?")
        )
        assertEquals("সে কি যেন বলল।", VoiceSessionTracker.punctuateFinal("সে কি যেন বলল"))
        assertEquals(
            "কি যেন একটা হয়েছে।",
            VoiceSessionTracker.punctuateFinal("কি যেন একটা হয়েছে")
        )
        assertEquals(
            "কি যেন একটা হয়েছে।",
            VoiceSessionTracker.punctuateFinal("কি যেন একটা হয়েছে?")
        )
        // Same indefinite যেন after other interrogatives.
        assertEquals("কে যেন এসেছে।", VoiceSessionTracker.punctuateFinal("কে যেন এসেছে"))
        assertEquals(
            "কোথায় যেন রেখেছি।",
            VoiceSessionTracker.punctuateFinal("কোথায় যেন রেখেছি")
        )
        assertEquals(
            "কেন যেন ভালো লাগছে না।",
            VoiceSessionTracker.punctuateFinal("কেন যেন ভালো লাগছে না")
        )
        // Contrast: real questions keep "?".
        assertEquals("কি বললা এটা?", VoiceSessionTracker.punctuateFinal("কি বললা এটা"))
        assertEquals("তুমি কি করছো?", VoiceSessionTracker.punctuateFinal("তুমি কি করছো"))
        // Recall question: যেন phrase fronted with a
        // second-person verb / trailing listener subject.
        assertEquals(
            "কি যেন বললে তুমি?",
            VoiceSessionTracker.punctuateFinal("কি যেন বললে তুমি")
        )
        assertEquals(
            "কি যেন বললে?",
            VoiceSessionTracker.punctuateFinal("কি যেন বললে")
        )
        // Rolling re-analysis revises an earlier wrong "?" and
        // leaves a real question and "!" untouched.
        assertEquals(
            "ও মাই গড! তুমি এখানে দাঁড়িয়ে কি যেন করছো। কি বললা এটা?",
            VoiceSessionTracker.analyzeSession(
                "ও মাই গড! তুমি এখানে দাঁড়িয়ে কি যেন করছো? কি বললা এটা?",
                isFinal = true
            )
        )
        // Live tracker: chunk arrives with recognizer "?",
        // later chunk triggers whole-session re-read.
        val tracker = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.PAUSE }
        )
        var editor = ""
        fun apply(edit: VoiceTextEdit) {
            editor = editor.dropLast(edit.deleteBeforeCursor) + edit.textToInsert
        }
        val before: (Int) -> String? = { n -> editor.takeLast(n) }
        apply(
            tracker.onFinalResult(
                "তুমি এখানে দাঁড়িয়ে কি যেন করছো?", before, nowMs = 1_000L
            )
        )
        apply(tracker.onFinalResult("আমি দেখছি", before, nowMs = 3_000L))
        assertEquals("তুমি এখানে দাঁড়িয়ে কি যেন করছো। আমি দেখছি। ", editor)
        // Yellow model "?" overridden; translator parity;
        // Google mode untouched.
        val yellow = VoiceSessionTracker(
            modelPunctuator = { "তুমি এখানে দাঁড়িয়ে কি যেন করছো?" },
            punctuationModeProvider = { VoicePunctuationMode.YELLOW }
        )
        assertEquals(
            "তুমি এখানে দাঁড়িয়ে কি যেন করছো।",
            yellow.punctuateSegment(
                "তুমি এখানে দাঁড়িয়ে কি যেন করছো", true, nowMs = 1_000L
            )
        )
        val pause = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.PAUSE }
        )
        assertEquals(
            "সে কি যেন বলল।",
            pause.punctuateSegment("সে কি যেন বলল?", true, nowMs = 1_000L)
        )
        val google = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.GOOGLE }
        )
        assertEquals(
            "তুমি এখানে দাঁড়িয়ে কি যেন করছো?",
            google.punctuateSegment(
                "তুমি এখানে দাঁড়িয়ে কি যেন করছো?", true, nowMs = 1_000L
            )
        )
        // Earlier regressions still hold.
        assertEquals("বুঝতে পারছো?", VoiceSessionTracker.punctuateFinal("বুঝতে পারছো"))
        assertEquals(
            "আমি ঢাকায় থাকি, তুমি কোথায় থাকো?",
            VoiceSessionTracker.punctuateFinal("আমি ঢাকায় থাকি তুমি কোথায় থাকো")
        )
        assertEquals(
            "আমি জানি সে কোথায় গেছে।",
            VoiceSessionTracker.punctuateFinal("আমি জানি সে কোথায় গেছে")
        )
        assertEquals("ও মাই গড!", VoiceSessionTracker.punctuateFinal("ও মাই গড"))
    }

    @Test
    fun indirectKinaStatementGetsDariDirectKinaKeepsQuestion() {
        // User 2026-12-11: "কোন কিছু হইতেছে কিনা এটা তো আমি
        // বুঝতে পারতেছি না?" — ekhane dari hobe, ? na. The
        // কিনা clause is embedded inside a negated-cognition
        // statement. Fixed 28-line sheet: statements, real
        // questions, and the new indirect cases.
        val sheet = listOf(
            "তুমি এখানে দাঁড়িয়ে কি যেন করছো" to "তুমি এখানে দাঁড়িয়ে কি যেন করছো।",
            "সে কি যেন বলল" to "সে কি যেন বলল।",
            "আমি ঢাকায় থাকি" to "আমি ঢাকায় থাকি।",
            "আমি অনেক খুশি" to "আমি অনেক খুশি।",
            "একটা খারাপ খবর আছে" to "একটা খারাপ খবর আছে।",
            "কোন একদিন যাব" to "কোন একদিন যাব।",
            "আমি জানি সে কোথায় গেছে" to "আমি জানি সে কোথায় গেছে।",
            "সে বলল কেন যাবে না" to "সে বলল কেন যাবে না।",
            "বাজার থেকে আনতে হবে চাল ডাল আর তেল" to
                "বাজার থেকে আনতে হবে চাল, ডাল আর তেল।",
            "আমি ভালো আছি" to "আমি ভালো আছি।",
            "কি বললা এটা" to "কি বললা এটা?",
            "বুঝতে পারছো" to "বুঝতে পারছো?",
            "শুনতে পাচ্ছ" to "শুনতে পাচ্ছ?",
            "তুমি কোথায় থাকো" to "তুমি কোথায় থাকো?",
            "তুমি খেয়েছো" to "তুমি খেয়েছো?",
            "তুমি কেন যাবে না" to "তুমি কেন যাবে না?",
            "কি যেন বললে" to "কি যেন বললে?",
            "তুমি আসবে কিনা" to "তুমি আসবে কিনা?",
            "সে আসবে কিনা তুমি জানো" to "সে আসবে কিনা তুমি জানো?",
            "ও মাই গড" to "ও মাই গড!",
            "কোন কিছু হইতেছে কিনা এটা তো আমি বুঝতে পারতেছি না" to
                "কোন কিছু হইতেছে কিনা এটা তো আমি বুঝতে পারতেছি না।",
            "সে আসবে কিনা জানি না" to "সে আসবে কিনা জানি না।",
            "কি হইতেছে আমি বুঝতে পারতেছি না" to
                "কি হইতেছে আমি বুঝতে পারতেছি না।",
            "কেন এমন হচ্ছে বুঝতে পারছি না" to "কেন এমন হচ্ছে বুঝতে পারছি না।",
            "কোথায় গেছে জানি না" to "কোথায় গেছে জানি না।",
            "তুমি যাবে কিনা বলো" to "তুমি যাবে কিনা বলো।",
            "এটা ঠিক হবে কিনা বোঝা যাচ্ছে না" to "এটা ঠিক হবে কিনা বোঝা যাচ্ছে না।",
            "কোনো সমস্যা আছে কিনা সেটা আমি জানি না" to
                "কোনো সমস্যা আছে কিনা সেটা আমি জানি না।"
        )
        assertEquals(28, sheet.size)
        for ((input, expected) in sheet) {
            assertEquals(expected, VoiceSessionTracker.punctuateFinal(input))
        }
        // Recognizer / Gemini "?" on the indirect statement is
        // revised to dari; rolling session repair too.
        assertEquals(
            "কোন কিছু হইতেছে কিনা এটা তো আমি বুঝতে পারতেছি না।",
            VoiceSessionTracker.punctuateFinal(
                "কোন কিছু হইতেছে কিনা এটা তো আমি বুঝতে পারতেছি না?"
            )
        )
        assertEquals(
            "কোন কিছু হইতেছে কিনা এটা তো আমি বুঝতে পারতেছি না। কি বললা এটা?",
            VoiceSessionTracker.analyzeSession(
                "কোন কিছু হইতেছে কিনা এটা তো আমি বুঝতে পারতেছি না? কি বললা এটা?",
                isFinal = true
            )
        )
        assertEquals(
            "কি হইতেছে আমি বুঝতে পারতেছি না।",
            VoiceSessionTracker.repairQuestionOveruse(
                "কি হইতেছে আমি বুঝতে পারতেছি না?"
            )
        )
    }

    @Test
    fun continuousRestartPolicyNeverStopsOnSilenceOrBusy() {
        // User 2026-12-11: continuous cholteshe na. Silence and
        // restart-race busy/client must restart without counting
        // toward the cap and without dismissing the session.
        assertTrue(VoiceRestartPolicy.isSilence(VoiceRestartPolicy.ERROR_NO_MATCH))
        assertTrue(VoiceRestartPolicy.isSilence(VoiceRestartPolicy.ERROR_SPEECH_TIMEOUT))
        assertTrue(VoiceRestartPolicy.isTransient(VoiceRestartPolicy.ERROR_RECOGNIZER_BUSY))
        assertTrue(VoiceRestartPolicy.isTransient(VoiceRestartPolicy.ERROR_CLIENT))
        assertFalse(VoiceRestartPolicy.countsTowardCap(VoiceRestartPolicy.ERROR_NO_MATCH))
        assertFalse(VoiceRestartPolicy.countsTowardCap(VoiceRestartPolicy.ERROR_RECOGNIZER_BUSY))
        assertFalse(VoiceRestartPolicy.countsTowardCap(VoiceRestartPolicy.ERROR_CLIENT))
        assertTrue(VoiceRestartPolicy.countsTowardCap(VoiceRestartPolicy.ERROR_NETWORK))
        assertFalse(VoiceRestartPolicy.dismissOnEmptyUtterance(restarting = true))
        assertTrue(VoiceRestartPolicy.dismissOnEmptyUtterance(restarting = false))
        assertTrue(VoiceRestartPolicy.restartDelayMs(null, 0) >= 250L)
        assertTrue(
            VoiceRestartPolicy.restartDelayMs(
                VoiceRestartPolicy.ERROR_RECOGNIZER_BUSY, 0
            ) >= 500L
        )
    }

    @Test
    fun micStaysOnAfterSilenceOnlyUserStopOrPermissionTurnsItOff() {
        // User 2026-12-11: kotha bola bondho korle mic bondho
        // hoye jay. Silence ends the recognizer session and the
        // restart could earn AUDIO / TOO_MANY_REQUESTS, which
        // were terminal and stop()ed dictation. State machine:
        // silence and every recoverable error restart with the
        // mic still Listening; only user stop (listeningActive
        // false) or missing permission turns it off.
        val restart = VoiceRestartPolicy.ErrorAction.RESTART
        for (error in listOf(
            VoiceRestartPolicy.ERROR_NO_MATCH,
            VoiceRestartPolicy.ERROR_SPEECH_TIMEOUT,
            VoiceRestartPolicy.ERROR_AUDIO,
            VoiceRestartPolicy.ERROR_TOO_MANY_REQUESTS,
            VoiceRestartPolicy.ERROR_SERVER,
            VoiceRestartPolicy.ERROR_NETWORK,
            VoiceRestartPolicy.ERROR_NETWORK_TIMEOUT,
            VoiceRestartPolicy.ERROR_RECOGNIZER_BUSY,
            VoiceRestartPolicy.ERROR_CLIENT,
            VoiceRestartPolicy.ERROR_LANGUAGE_NOT_SUPPORTED,
            VoiceRestartPolicy.ERROR_LANGUAGE_UNAVAILABLE
        )) {
            assertEquals(
                "error=$error must restart, mic stays on",
                restart,
                VoiceRestartPolicy.actionForError(error, listeningActive = true)
            )
            assertFalse(
                "error=$error must not be terminal",
                VoiceRestartPolicy.isTerminal(error)
            )
            // User stop wins over every error: stay off.
            assertEquals(
                VoiceRestartPolicy.ErrorAction.STOP_USER,
                VoiceRestartPolicy.actionForError(error, listeningActive = false)
            )
        }
        assertEquals(
            VoiceRestartPolicy.ErrorAction.STOP_PERMISSION,
            VoiceRestartPolicy.actionForError(
                VoiceRestartPolicy.ERROR_INSUFFICIENT_PERMISSIONS,
                listeningActive = true
            )
        )
        // Backoff escalates for real failures but is capped, so
        // recovery keeps trying without hammering the service.
        assertTrue(
            VoiceRestartPolicy.restartDelayMs(
                VoiceRestartPolicy.ERROR_TOO_MANY_REQUESTS, 1
            ) >= 2000L
        )
        assertTrue(
            VoiceRestartPolicy.restartDelayMs(
                VoiceRestartPolicy.ERROR_AUDIO, 3
            ) > VoiceRestartPolicy.restartDelayMs(
                VoiceRestartPolicy.ERROR_AUDIO, 1
            )
        )
        assertTrue(
            VoiceRestartPolicy.restartDelayMs(
                VoiceRestartPolicy.ERROR_SERVER, 99
            ) <= 8000L
        )
        // Silence never escalates: pause after pause stays fast.
        assertEquals(
            300L,
            VoiceRestartPolicy.restartDelayMs(
                VoiceRestartPolicy.ERROR_SPEECH_TIMEOUT, 99
            )
        )
        // Bug hunt 2026-12-11: language errors retrying the same
        // intent looped every ~400ms; they get a long floor and
        // still escalate (error count no longer resets on
        // ready/beginning, only on a final result).
        assertTrue(
            VoiceRestartPolicy.restartDelayMs(
                VoiceRestartPolicy.ERROR_LANGUAGE_NOT_SUPPORTED, 1
            ) >= 4000L
        )
        assertTrue(
            VoiceRestartPolicy.restartDelayMs(
                VoiceRestartPolicy.ERROR_LANGUAGE_UNAVAILABLE, 5
            ) > VoiceRestartPolicy.restartDelayMs(
                VoiceRestartPolicy.ERROR_LANGUAGE_UNAVAILABLE, 1
            )
        )
    }

    @Test
    fun micReconnectResetReuseAndSteadyStatus() {
        // User 2026-12-12: BN text ashe kintu mic reconnect/
        // reset hoise, Gboard smooth. Clean final and silence
        // reuse the idle recognizer (no destroy+recreate reset);
        // hard errors still recreate so reuse cannot loop and
        // the BN locale fallback chain is untouched.
        assertTrue(VoiceRestartPolicy.reuseRecognizer(null))
        assertTrue(
            VoiceRestartPolicy.reuseRecognizer(
                VoiceRestartPolicy.ERROR_NO_MATCH
            )
        )
        assertTrue(
            VoiceRestartPolicy.reuseRecognizer(
                VoiceRestartPolicy.ERROR_SPEECH_TIMEOUT
            )
        )
        for (error in listOf(
            VoiceRestartPolicy.ERROR_NETWORK,
            VoiceRestartPolicy.ERROR_SERVER,
            VoiceRestartPolicy.ERROR_AUDIO,
            VoiceRestartPolicy.ERROR_RECOGNIZER_BUSY,
            VoiceRestartPolicy.ERROR_CLIENT,
            VoiceRestartPolicy.ERROR_TOO_MANY_REQUESTS,
            VoiceRestartPolicy.ERROR_LANGUAGE_NOT_SUPPORTED
        )) {
            assertFalse(
                "error=$error must recreate, not reuse",
                VoiceRestartPolicy.reuseRecognizer(error)
            )
        }
        // Reconnecting... only on prolonged failure, never on
        // the first transient blips / BN fallback steps.
        assertFalse(VoiceRestartPolicy.showReconnecting(0))
        assertFalse(VoiceRestartPolicy.showReconnecting(1))
        assertFalse(VoiceRestartPolicy.showReconnecting(2))
        assertTrue(VoiceRestartPolicy.showReconnecting(3))
        assertTrue(VoiceRestartPolicy.showReconnecting(9))
    }

    @Test
    fun banglaLocaleFallbackOnHeardSpeechButNoText() {
        // User 2026-12-12: Bangla shune kintu lekha othe na.
        // Unsupported bn-BD does not always raise a language
        // error; heard speech ending in NO_MATCH twice must
        // fall back to bn-IN, one mumble must not.
        assertTrue(
            VoiceRestartPolicy.shouldFallbackBanglaLocale(
                VoiceRestartPolicy.ERROR_LANGUAGE_NOT_SUPPORTED, 0
            )
        )
        assertTrue(
            VoiceRestartPolicy.shouldFallbackBanglaLocale(
                VoiceRestartPolicy.ERROR_NO_MATCH, 2
            )
        )
        assertTrue(
            VoiceRestartPolicy.shouldFallbackBanglaLocale(
                VoiceRestartPolicy.ERROR_CLIENT, 3
            )
        )
        assertFalse(
            VoiceRestartPolicy.shouldFallbackBanglaLocale(
                VoiceRestartPolicy.ERROR_NO_MATCH, 1
            )
        )
        assertFalse(
            VoiceRestartPolicy.shouldFallbackBanglaLocale(
                VoiceRestartPolicy.ERROR_AUDIO, 5
            )
        )
        // bn-BD ERROR_NETWORK loop with EN working = unsupported
        // locale symptom: fall back immediately.
        assertTrue(
            VoiceRestartPolicy.shouldFallbackBanglaLocale(
                VoiceRestartPolicy.ERROR_NETWORK, 0
            )
        )
    }

    // Gemini voice mode (2026-12-11): fallback first, async
    // punctuation-only revision, quota guard.
    @Test
    fun geminiModeFallsBackAndRevisionApplies() {
        val tracker = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.GEMINI }
        )
        var editor = ""
        fun apply(edit: VoiceTextEdit?) {
            if (edit == null || edit.isNoOp) return
            editor = editor.dropLast(edit.deleteBeforeCursor) + edit.textToInsert
        }
        apply(tracker.onFinalResult("বাজার থেকে আনতে হবে চাল ডাল নুন এলাচ", { editor.takeLast(it) }))
        assertTrue(editor.contains("নুন"))
        val edit = tracker.reviseFinalSegment(
            0,
            "বাজার থেকে আনতে হবে চাল, ডাল, নুন, এলাচ।",
            { editor.takeLast(it) }
        )
        apply(edit)
        assertEquals(
            "বাজার থেকে আনতে হবে চাল, ডাল, নুন, এলাচ। ",
            editor
        )
    }

    @Test
    fun geminiRevisionRejectsWordChanges() {
        assertTrue(
            VoiceSessionTracker.isPunctuationOnlyRevision(
                "তুমি এখানে দাঁড়িয়ে কি যেন করছো",
                "তুমি এখানে দাঁড়িয়ে কি যেন করছো।"
            )
        )
        assertTrue(
            VoiceSessionTracker.isPunctuationOnlyRevision(
                "কি বললা এটা", "কি বললা এটা?"
            )
        )
        assertEquals(
            false,
            VoiceSessionTracker.isPunctuationOnlyRevision(
                "কি বললা এটা", "তুমি কি বললে এটা?"
            )
        )
        assertEquals(
            false,
            VoiceSessionTracker.isPunctuationOnlyRevision(
                "আমি ঢাকায় থাকি", "I live in Dhaka."
            )
        )
    }

    @Test
    fun geminiQuotaGuardCacheAndCooldown() {
        val guard = VoicePunctuationQuotaGuard(
            cooldownMs = 1000, cacheTtlMs = 500, maxCache = 2
        )
        assertTrue(guard.geminiAllowed(0))
        assertEquals("gemini", guard.expectedProvider(0))
        guard.geminiQuotaHit(0)
        assertEquals(false, guard.geminiAllowed(999))
        // During Gemini cooldown the bar must show Groq, not reset
        // to the Gemini logo at every utterance (user 2026-12-11).
        assertEquals("groq", guard.expectedProvider(999))
        assertTrue(guard.geminiAllowed(1000))
        assertEquals("gemini", guard.expectedProvider(1000))
        guard.remember("একই বাক্য", "একই বাক্য।", 0, "groq")
        assertEquals(Triple(true, "একই বাক্য।", "groq"), guard.cached("একই বাক্য", 100))
        assertEquals(Triple(false, null, "ondevice"), guard.cached("একই বাক্য", 600))
        guard.groqQuotaHit(0)
        assertEquals(false, guard.groqAllowed(10))
        // Both in cooldown: on-device logo.
        assertEquals("ondevice", guard.expectedProvider(10))
        // Reset: Groq cooldown passes first -> Groq, then Gemini
        // cooldown passes -> Gemini back automatically.
        guard.geminiQuotaHit(500)
        assertEquals("groq", guard.expectedProvider(1000))
        assertEquals("gemini", guard.expectedProvider(1500))
        // No Gemini key: never show Gemini, Groq from the start;
        // no keys at all: on-device.
        val fresh = VoicePunctuationQuotaGuard(cooldownMs = 1000)
        assertEquals("groq", fresh.expectedProvider(0, geminiKeyPresent = false))
        assertEquals(
            "ondevice",
            fresh.expectedProvider(0, geminiKeyPresent = false, groqKeyPresent = false)
        )
        // Persisted cooldown restore keeps the switch after a
        // keyboard process restart.
        fresh.restoreCooldowns(5000, 0)
        assertEquals("groq", fresh.expectedProvider(1000))
        assertEquals("gemini", fresh.expectedProvider(5000))
        // Long-press popup choice persists as preferred provider
        // (user 2026-12-12): Groq chosen stays first, Gemini is
        // only its quota fallback, Groq returns after reset.
        val chosen = VoicePunctuationQuotaGuard(cooldownMs = 1000)
        assertEquals(
            "groq", chosen.expectedProvider(0, preferred = "groq")
        )
        chosen.groqQuotaHit(0)
        assertEquals(
            "gemini", chosen.expectedProvider(999, preferred = "groq")
        )
        assertEquals(
            "groq", chosen.expectedProvider(1000, preferred = "groq")
        )
        assertEquals(
            VoicePunctuationMode.GROQ,
            VoicePunctuationMode.fromPreference("groq")
        )
        // Groq-first fallback status must name Groq, not Gemini
        // (bug hunt 2026-12-12: STATUS_FALLBACK was hardcoded).
        assertTrue(
            GeminiVoicePunctuator.STATUS_GROQ_FALLBACK
                .startsWith("Groq")
        )
        assertTrue(
            GeminiVoicePunctuator.STATUS_FALLBACK
                .startsWith("Gemini")
        )
    }

    @Test
    fun bugHunt20261211Evening() {
        // Decimal dot is not a sentence terminal.
        assertEquals(
            "কত টাকা 3.5 হাজার?",
            VoiceSessionTracker.analyzeSession("কত টাকা 3.5 হাজার", true)
        )
        assertEquals(
            "what is 3.5 plus 2?",
            VoiceSessionTracker.analyzeSession("what is 3.5 plus 2", true)
        )
        // Hearsay নাকি after a pronoun is a statement; alternative
        // নাকি stays a question.
        assertEquals(
            "সে নাকি কাল আসবে।",
            VoiceSessionTracker.punctuateFinal("সে নাকি কাল আসবে")
        )
        assertTrue(VoiceSessionTracker.isQuestionText("চা নাকি কফি খাবে"))
        // English am/shall/n't starters keep their "?".
        assertTrue(VoiceSessionTracker.isQuestionText("am i late"))
        assertTrue(VoiceSessionTracker.isQuestionText("shall we go"))
        assertTrue(VoiceSessionTracker.isQuestionText("don't you know"))
        assertEquals(
            "Am I late?",
            VoiceSessionTracker.repairQuestionOveruse("Am I late?")
        )
        // Present-tense listener forms.
        assertEquals(
            "তুমি জানো?",
            VoiceSessionTracker.punctuateFinal("তুমি জানো")
        )
        assertEquals(
            "আপনি বোঝেন?",
            VoiceSessionTracker.punctuateFinal("আপনি বোঝেন")
        )
        assertEquals(
            "তুমি জানো?",
            VoiceSessionTracker.repairQuestionOveruse("তুমি জানো?")
        )
        // Indirect-question guard: more negated-cognition forms
        // and reversed order are statements.
        assertTrue(
            VoiceSentenceAnalysis.isIndirectQuestionStatement(
                "কি হইতেছে আমি বুঝতেছি না"
            )
        )
        assertTrue(
            VoiceSentenceAnalysis.isIndirectQuestionStatement(
                "কোথায় গেছে ও জানে না"
            )
        )
        assertTrue(
            VoiceSentenceAnalysis.isIndirectQuestionStatement(
                "বুঝতে পারতেছি না কি হইতেছে"
            )
        )
        assertEquals(
            "কেন এমন হচ্ছে বুঝলাম না।",
            VoiceSessionTracker.punctuateFinal("কেন এমন হচ্ছে বুঝলাম না")
        )
    }

    // Session tracking until mic off + batched Gemini (user
    // 2026-12-11): every word tracked, one whole-session call,
    // short sessions never spend quota.
    @Test
    fun geminiBatchPolicyQuotaSaving() {
        val d = VoiceGeminiBatchPolicy::decide
        // Short final alone: wait for more context, no call yet.
        assertEquals(
            VoiceGeminiBatchPolicy.Decision.WAIT, d(1, 4, 4, false)
        )
        // Whole short session at mic off: on-device already
        // settled it, zero quota spent.
        assertEquals(
            VoiceGeminiBatchPolicy.Decision.SKIP_ONDEVICE, d(1, 4, 4, true)
        )
        // Enough pending words / segments: one batched call.
        assertEquals(
            VoiceGeminiBatchPolicy.Decision.FLUSH, d(1, 15, 15, false)
        )
        assertEquals(
            VoiceGeminiBatchPolicy.Decision.FLUSH, d(3, 9, 9, false)
        )
        // Mic off with a real session: final whole-session call.
        assertEquals(
            VoiceGeminiBatchPolicy.Decision.FLUSH, d(2, 8, 8, true)
        )
        // Nothing pending: never call.
        assertEquals(
            VoiceGeminiBatchPolicy.Decision.WAIT, d(0, 0, 20, true)
        )
        // Provider-icon tap re-check: explicit user request
        // flushes the whole session even when short / already
        // flushed (cooldowns still apply in the punctuator).
        assertEquals(
            VoiceGeminiBatchPolicy.Decision.FLUSH,
            VoiceGeminiBatchPolicy.decide(0, 0, 4, false, force = true)
        )
        assertEquals(
            VoiceGeminiBatchPolicy.Decision.FLUSH,
            VoiceGeminiBatchPolicy.decide(1, 4, 4, false, force = true)
        )
    }

    // Provider-icon tap re-check (user 2026-12-11): whole
    // dictated session re-read with the selected model, correct
    // marks kept, editor-moved text never blind-deleted.
    @Test
    fun providerIconRecheckWholeSession() {
        // Merge: pause comma already in the editor survives a
        // fresh run that missed it; fresh terminal wins.
        assertEquals(
            "আমি বাজারে গেলাম, তারপর বাড়ি ফিরলাম?",
            VoiceSessionTracker.mergeRecheckMarks(
                "আমি আজ, বাজারে গেলাম।",
                "আমি বাজারে গেলাম তারপর বাড়ি ফিরলাম?"
            )
        )
        // Word-changing fresh text never merges.
        assertEquals(
            null,
            VoiceSessionTracker.mergeRecheckMarks(
                "আমি ঢাকায় থাকি।", "আমি চট্টগ্রামে থাকি।"
            )
        )

        var modelReady = false
        val tracker = VoiceSessionTracker(
            modelPunctuator = { raw ->
                // Model pack finished loading only after the
                // final landed: re-check must pick its marks up.
                if (!modelReady) null
                else raw.replace("গেলাম", "গেলাম,")
                    .replace("ফিরলাম", "ফিরলাম!")
                    .replace("থাকো", "থাকো?")
            },
            punctuationModeProvider = { VoicePunctuationMode.YELLOW }
        )
        var editor = ""
        fun apply(edit: VoiceTextEdit?) {
            if (edit == null || edit.isNoOp) return
            editor = editor.dropLast(edit.deleteBeforeCursor) +
                edit.textToInsert
        }
        apply(tracker.onFinalResult(
            "আমি বাজারে গেলাম তারপর বাড়ি ফিরলাম",
            { editor.takeLast(it) }
        ))
        apply(tracker.onFinalResult(
            "তুমি কোথায় থাকো", { editor.takeLast(it) }
        ))
        val snapshot = tracker.recheckSnapshot()
        assertTrue(snapshot != null)
        assertEquals(2, snapshot!!.endIndex)
        modelReady = true
        val candidate = tracker.onDeviceRecheckCandidate(
            snapshot, VoicePunctuationMode.YELLOW
        )
        assertEquals(
            "আমি বাজারে গেলাম, তারপর বাড়ি ফিরলাম! " +
                "তুমি কোথায় থাকো?",
            candidate
        )
        // Google mode has no engine of ours to re-check with.
        assertEquals(
            null,
            tracker.onDeviceRecheckCandidate(
                snapshot, VoicePunctuationMode.GOOGLE
            )
        )
        // Editor moved away: revision dropped, text untouched.
        assertEquals(
            null,
            tracker.reviseFinalRange(
                0, snapshot.endIndex, candidate!!,
                { "অন্য লেখা".takeLast(it) }
            )
        )
        // Same editor: whole session fixed in place.
        apply(tracker.reviseFinalRange(
            0, snapshot.endIndex, candidate,
            { editor.takeLast(it) }
        ))
        assertEquals(
            "আমি বাজারে গেলাম, তারপর বাড়ি ফিরলাম! " +
                "তুমি কোথায় থাকো? ",
            editor
        )
        // Nothing dictated yet: no snapshot, tap is a no-op.
        assertEquals(null, VoiceSessionTracker().recheckSnapshot())
    }

    // User 2026-12-11: পুরনো লেখা recheck হবে না — icon tap
    // re-checks only what was dictated in this voice session;
    // text already in the editor stays byte-identical.
    @Test
    fun providerIconRecheckDictatedPortionOnly() {
        val tracker = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.PAUSE }
        )
        var editor = "আগের লেখা, ভুল চিহ্ন? "
        fun apply(edit: VoiceTextEdit?) {
            if (edit == null || edit.isNoOp) return
            editor = editor.dropLast(edit.deleteBeforeCursor) +
                edit.textToInsert
        }
        apply(tracker.onFinalResult(
            "তুমি কোথায় থাকো", { editor.takeLast(it) }
        ))
        val snapshot = tracker.recheckSnapshot()!!
        assertEquals(listOf("তুমি কোথায় থাকো"), snapshot.rawSegments)
        assertTrue(!snapshot.currentText.contains("আগের"))
        val candidate = tracker.onDeviceRecheckCandidate(
            snapshot, VoicePunctuationMode.PAUSE
        )!!
        apply(tracker.reviseFinalRange(
            0, snapshot.endIndex, candidate,
            { editor.takeLast(it) }
        ))
        assertEquals(
            "আগের লেখা, ভুল চিহ্ন? তুমি কোথায় থাকো? ",
            editor
        )
    }

    // User 2026-12-11: on-device recheck mone hoy kortese na.
    // Cause: re-running the same model on the same raw text is
    // a deterministic no-op, and a recognizer-supplied terminal
    // mark skipped the model entirely both times, so a wrong
    // recognizer comma could never be removed. Re-check now
    // strips the marks and re-punctuates the bare words, fresh
    // marks winning.
    @Test
    fun providerIconRecheckStripsRecognizerMarks() {
        var modelCalls = 0
        val tracker = VoiceSessionTracker(
            modelPunctuator = { raw ->
                modelCalls++
                raw.replace("গেলাম", "গেলাম!")
            },
            punctuationModeProvider = { VoicePunctuationMode.YELLOW }
        )
        var editor = ""
        fun apply(edit: VoiceTextEdit?) {
            if (edit == null || edit.isNoOp) return
            editor = editor.dropLast(edit.deleteBeforeCursor) +
                edit.textToInsert
        }
        // Google supplied a wrong comma + dari: the model is
        // skipped on the final, wrong comma lands in the editor.
        apply(tracker.onFinalResult(
            "আমি আজ, বাজারে গেলাম।",
            { editor.takeLast(it) }
        ))
        assertEquals(0, modelCalls)
        assertEquals(
            "আমি আজ, বাজারে গেলাম। ", editor
        )
        // Icon tap: marks stripped, model decides from bare
        // words, wrong comma gone, model's mark lands.
        val snapshot = tracker.recheckSnapshot()!!
        val candidate = tracker.onDeviceRecheckCandidate(
            snapshot, VoicePunctuationMode.YELLOW
        )!!
        assertTrue(modelCalls > 0)
        assertEquals(
            "আমি আজ বাজারে গেলাম!", candidate
        )
        apply(tracker.reviseFinalRange(
            0, snapshot.endIndex, candidate,
            { editor.takeLast(it) }
        ))
        assertEquals(
            "আমি আজ বাজারে গেলাম! ", editor
        )
        // Live partial only: no snapshot yet, but the tracker
        // knows text is on screen for an honest status line.
        val partialTracker = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.YELLOW }
        )
        var partialEditor = ""
        val partialEdit = partialTracker.onPartialResult(
            "আমি বাজারে", { partialEditor.takeLast(it) }
        )
        if (!partialEdit.isNoOp) {
            partialEditor = partialEditor
                .dropLast(partialEdit.deleteBeforeCursor) +
                partialEdit.textToInsert
        }
        assertEquals(null, partialTracker.recheckSnapshot())
        assertTrue(partialTracker.hasLivePartial)
    }

    @Test
    fun wholeSessionRevisionTracksAllWords() {
        val tracker = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.GEMINI }
        )
        var editor = ""
        fun apply(edit: VoiceTextEdit?) {
            if (edit == null || edit.isNoOp) return
            editor = editor.dropLast(edit.deleteBeforeCursor) + edit.textToInsert
        }
        // Pause-separated finals, different feel per chunk: the
        // session must keep every word until mic off.
        apply(tracker.onFinalResult("আমি ঢাকায় থাকি", { editor.takeLast(it) }))
        apply(tracker.onFinalResult("তুমি কোথায় থাকো", { editor.takeLast(it) }))
        apply(tracker.onFinalResult("ও মাই গড", { editor.takeLast(it) }))
        assertEquals(3, tracker.rawSegmentCount)
        assertEquals(
            "আমি ঢাকায় থাকি তুমি কোথায় থাকো ও মাই গড",
            tracker.sessionRawText()
        )
        assertEquals(8, tracker.sessionWordCount)
        // One batched candidate re-reads the whole session:
        // first sentence comma+question, last exclamation.
        apply(
            tracker.reviseFinalRange(
                0, 3,
                "আমি ঢাকায় থাকি, তুমি কোথায় থাকো? ও মাই গড!",
                { editor.takeLast(it) }
            )
        )
        assertEquals(
            "আমি ঢাকায় থাকি, তুমি কোথায় থাকো? ও মাই গড! ",
            editor
        )
        // A later final still appends after the revised range,
        // raw tracking stays aligned for the next batch.
        apply(tracker.onFinalResult("বুঝতে পারছো", { editor.takeLast(it) }))
        assertEquals(4, tracker.rawSegmentCount)
        assertTrue(editor.contains("ও মাই গড!"))
        assertTrue(editor.contains("বুঝতে পারছো?"))
        // Word-changing candidate for the whole range rejected.
        assertEquals(
            null,
            tracker.reviseFinalRange(
                0, 4, "আমি ঢাকায় থাকি।", { editor.takeLast(it) }
            )
        )
    }

    // Bug hunt 2026-12-11: re-check strip/validator mismatch and
    // Pause-mode pause-comma loss.
    @Test
    fun providerIconRecheckKeepsNonEngineMarksAndPauseCommas() {
        // ; : numeric comma and abbreviation dots are not engine
        // marks: keeping them must validate, introducing new
        // ones must not.
        assertTrue(
            VoiceSessionTracker.isPunctuationOnlyRevision(
                "আমি যাব; তারপর 10:30 এ 1,000 টাকা নিয়ে আসব",
                "আমি যাব; তারপর 10:30 এ 1,000 টাকা নিয়ে আসব।"
            )
        )
        assertTrue(
            !VoiceSessionTracker.isPunctuationOnlyRevision(
                "আমি যাব তারপর আসব",
                "আমি যাব; তারপর আসব।"
            )
        )
        // Pause mode: the editor comma came from speech timing;
        // grammar re-derive alone cannot re-add it, so the
        // re-check must keep it instead of "fixing" it away.
        val tracker = VoiceSessionTracker(
            punctuationModeProvider = { VoicePunctuationMode.PAUSE }
        )
        var editor = ""
        fun apply(edit: VoiceTextEdit?) {
            if (edit == null || edit.isNoOp) return
            editor = editor.dropLast(edit.deleteBeforeCursor) +
                edit.textToInsert
        }
        apply(tracker.onFinalResult(
            "আমি আমার ছোট ভাইয়ের সাথে, কাল বাজারে গিয়েছিলাম",
            { editor.takeLast(it) }
        ))
        val snapshot = tracker.recheckSnapshot()!!
        val candidate = tracker.onDeviceRecheckCandidate(
            snapshot, VoicePunctuationMode.PAUSE
        )
        assertTrue(candidate != null)
        assertTrue(candidate!!.contains("সাথে,"))
        // Abbreviation dot survives a model-mode re-check.
        val enTracker = VoiceSessionTracker(
            modelPunctuator = { raw -> raw },
            punctuationModeProvider = { VoicePunctuationMode.YELLOW }
        )
        var enEditor = ""
        val enEdit = enTracker.onFinalResult(
            "Mr. Smith went home", { enEditor.takeLast(it) }
        )
        if (!enEdit.isNoOp) {
            enEditor = enEditor.dropLast(enEdit.deleteBeforeCursor) +
                enEdit.textToInsert
        }
        val enCandidate = enTracker.onDeviceRecheckCandidate(
            enTracker.recheckSnapshot()!!, VoicePunctuationMode.YELLOW
        )
        assertTrue(enCandidate != null)
        assertTrue(enCandidate!!.contains("Mr. Smith"))
    }
}
