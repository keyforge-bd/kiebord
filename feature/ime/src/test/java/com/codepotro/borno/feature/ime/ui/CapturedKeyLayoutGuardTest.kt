package com.codepotro.borno.feature.ime.ui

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
}
