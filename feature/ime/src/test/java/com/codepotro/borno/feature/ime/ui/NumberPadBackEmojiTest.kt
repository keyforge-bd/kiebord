package com.codepotro.borno.feature.ime.ui

import com.codepotro.borno.feature.ime.ui.emoji.emojiGridColumnCount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regression tests for the 0.3.20 number-pad back + emoji size fixes. */
class NumberPadBackEmojiTest {

    @Test
    fun backReturnsToAlphaOnlyFromNumberPad() {
        assertTrue(shouldReturnToAlphaOnBack(isNumberPadActive = true, backContextActive = true))
        assertFalse(shouldReturnToAlphaOnBack(isNumberPadActive = false, backContextActive = true))
        assertFalse(shouldReturnToAlphaOnBack(isNumberPadActive = true, backContextActive = false))
        assertFalse(shouldReturnToAlphaOnBack(isNumberPadActive = false, backContextActive = false))
    }

    @Test
    fun emojiColumnsKeepGlyphsBigInPortrait() {
        // 412dp portrait phone: 9 columns of ~44dp cells (was 10 small ones).
        assertEquals(9, emojiGridColumnCount(412f))
        assertEquals(8, emojiGridColumnCount(360f))
    }

    @Test
    fun emojiColumnsClampInLandscapeAndTinyWidths() {
        assertEquals(18, emojiGridColumnCount(800f))
        assertEquals(22, emojiGridColumnCount(1200f))
        assertEquals(8, emojiGridColumnCount(200f))
    }
}
