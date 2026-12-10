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
}
