package com.codepotro.borno.feature.ime.ui

import com.codepotro.borno.common.model.KeyDef
import com.codepotro.borno.common.model.ShiftState

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression: English UI showed "hh yl" + Bengali ৃ (2026-12-11).
 * The Jatiyo home-row key was captured at touch-down, the layout
 * switched to English under the finger, and the captured key
 * committed on release. A captured key must only commit while its
 * own layout is still active.
 */
class CapturedKeyLayoutGuardTest {

    @Test
    fun sameLayoutCommits() {
        assertTrue(shouldCommitCapturedKey("en_qwerty", "en_qwerty"))
        assertTrue(shouldCommitCapturedKey("bn_national", "bn_national"))
    }

    @Test
    fun jatiyoKeyDoesNotCommitIntoEnglish() {
        assertFalse(shouldCommitCapturedKey("bn_national", "en_qwerty"))
    }

    @Test
    fun englishKeyDoesNotCommitIntoJatiyo() {
        assertFalse(shouldCommitCapturedKey("en_qwerty", "bn_national"))
    }

    @Test
    fun symbolsSwitchDropsCapturedKey() {
        assertFalse(shouldCommitCapturedKey("en_qwerty", "symbols_en"))
        assertFalse(shouldCommitCapturedKey("symbols_en", "en_qwerty"))
    }

    @Test
    fun missingCapturedIdKeepsOldBehaviour() {
        assertTrue(shouldCommitCapturedKey("", "en_qwerty"))
    }

    // Recurrence 2026-12-11: gap-tap proximity fallback resolved
    // through stale Jatiyo rows after switching to English, so ৃ
    // committed while typing English words ("Hৃrdcore"). The service
    // guard drops any Bengali letter/kar on the English layout.
    @Test
    fun staleBanglaKarDroppedOnEnglishLayout() {
        assertTrue(isStaleBanglaKeyForEnglishLayout("en_qwerty", "ৃ"))
        assertTrue(isStaleBanglaKeyForEnglishLayout("en_qwerty", "ঋ"))
        assertTrue(isStaleBanglaKeyForEnglishLayout("en_qwerty", "ক"))
    }

    @Test
    fun englishKeysAndBanglaMoreKeysKeptOnEnglishLayout() {
        assertFalse(isStaleBanglaKeyForEnglishLayout("en_qwerty", "a"))
        assertFalse(isStaleBanglaKeyForEnglishLayout("en_qwerty", "A"))
        assertFalse(isStaleBanglaKeyForEnglishLayout("en_qwerty", "@"))
        assertFalse(isStaleBanglaKeyForEnglishLayout("en_qwerty", "à"))
        // Bengali digits / taka / visarga are real English more-keys.
        assertFalse(isStaleBanglaKeyForEnglishLayout("en_qwerty", "১"))
        assertFalse(isStaleBanglaKeyForEnglishLayout("en_qwerty", "৳"))
        assertFalse(isStaleBanglaKeyForEnglishLayout("en_qwerty", "ঃ"))
    }

    @Test
    fun banglaLayoutsUnaffectedByStaleGuard() {
        assertFalse(isStaleBanglaKeyForEnglishLayout("bn_national", "ৃ"))
        assertFalse(isStaleBanglaKeyForEnglishLayout("bn_unijoy", "ৃ"))
        assertFalse(isStaleBanglaKeyForEnglishLayout("bn_borno", "ক"))
    }

    // Audit 2026-12-11: same stale-key class on every other layout.
    @Test
    fun staleCrossScriptDroppedOnAllAlphaLayouts() {
        assertTrue(isStaleCrossScriptKey("en_qwerty", "ৃ"))
        assertTrue(isStaleCrossScriptKey("en_qwerty", "ب"))
        assertTrue(isStaleCrossScriptKey("tr_q", "ক"))
        assertTrue(isStaleCrossScriptKey("ar_arabic", "ক"))
        assertTrue(isStaleCrossScriptKey("bn_national", "a"))
        assertTrue(isStaleCrossScriptKey("bn_unijoy", "ب"))
        assertTrue(isStaleCrossScriptKey("bn_borno", "ب"))
    }

    @Test
    fun legitimateCrossScriptKeysKept() {
        assertFalse(isStaleCrossScriptKey("en_qwerty", "১"))
        assertFalse(isStaleCrossScriptKey("en_qwerty", "৳"))
        assertFalse(isStaleCrossScriptKey("bn_national_2004", "ﷺ"))
        assertFalse(isStaleCrossScriptKey("bn_borno", "a"))
        assertFalse(isStaleCrossScriptKey("bn_avro", "k"))
        assertFalse(isStaleCrossScriptKey("ar_arabic", "ب"))
        assertFalse(isStaleCrossScriptKey("symbols_1", "ক"))
        assertFalse(isStaleCrossScriptKey("borno_math", "α"))
        assertFalse(isStaleCrossScriptKey("custom_layout_1", "ক"))
    }

    // Audit 2026-12-11: learned/personal candidates had an isLearned
    // bypass and tr/ar/math/symbols were unguarded.
    @Test
    fun crossScriptCandidatesDroppedOnAllLayouts() {
        // Turkish-specific letters into English/Bangla/Arabic/math.
        assertTrue(isCrossScriptCandidate("en_qwerty", "a\u011fa\u00e7"))
        assertTrue(isCrossScriptCandidate("bn_national", "\u015feker"))
        assertTrue(isCrossScriptCandidate("ar_arabic", "hello"))
        assertTrue(isCrossScriptCandidate("ar_arabic", "\u015feker"))
        assertTrue(isCrossScriptCandidate("tr_q", "\u0995\u09cd\u09b7"))
        assertTrue(isCrossScriptCandidate("tr_q", "\u0628"))
        assertTrue(isCrossScriptCandidate("borno_math", "\u0995"))
        assertTrue(isCrossScriptCandidate("borno_math", "\u0628"))
        assertTrue(isCrossScriptCandidate("borno_math", "a\u011f"))
        assertTrue(isCrossScriptCandidate("symbols_1", "hello"))
        assertTrue(isCrossScriptCandidate("num_phone", "\u0995"))
        assertTrue(isCrossScriptCandidate("bn_borno_symbols", "hello"))
    }

    @Test
    fun legitimateCandidatesKept() {
        assertFalse(isCrossScriptCandidate("en_qwerty", "hello"))
        assertFalse(isCrossScriptCandidate("en_qwerty", "caf\u00e9"))
        assertFalse(isCrossScriptCandidate("tr_q", "a\u011fa\u00e7"))
        assertFalse(isCrossScriptCandidate("ar_arabic", "\u0633\u0644\u0627\u0645"))
        assertFalse(isCrossScriptCandidate("borno_math", "alpha"))
        assertFalse(isCrossScriptCandidate("borno_math", "\u03b1"))
        assertFalse(isCrossScriptCandidate("bn_borno", "\u0986\u09ae\u09bf"))
        assertFalse(isCrossScriptCandidate("symbols_1", "123"))
    }

    @Test
    fun capturedKeyContentFreezesShiftAtTouchDown() {
        val key = KeyDef(
            label = "a", shiftedLabel = "A",
            commitText = "a", shiftedCommitText = "A",
            moreKeys = listOf("\u00e0"), shiftedMoreKeys = listOf("\u00c0")
        )
        val captured = capturedKeyContent(key, ShiftState.ONE_SHOT)
        // Whatever shift is at release, content is what was pressed.
        assertTrue(captured.textToCommit(ShiftState.UNSHIFTED) == "A")
        assertTrue(captured.textToCommit(ShiftState.CAPS_LOCK) == "A")
        assertTrue(captured.moreKeys(ShiftState.UNSHIFTED) == listOf("\u00c0"))
        val capturedLower = capturedKeyContent(key, ShiftState.UNSHIFTED)
        assertTrue(capturedLower.textToCommit(ShiftState.CAPS_LOCK) == "a")
    }
}
