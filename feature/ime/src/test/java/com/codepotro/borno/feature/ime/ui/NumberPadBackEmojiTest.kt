package com.codepotro.borno.feature.ime.ui

import com.codepotro.borno.feature.ime.ui.emoji.emojiGridColumnCount
import com.codepotro.borno.feature.ime.ui.emoji.emojiSmoothScale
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
    fun emojiColumnsBackToOriginalSizeInPortrait() {
        // Original size the user asked back (0.3.21): ~40dp cells.
        assertEquals(10, emojiGridColumnCount(412f))
        assertEquals(9, emojiGridColumnCount(360f))
    }

    @Test
    fun emojiColumnsClampInLandscapeAndTinyWidths() {
        assertEquals(20, emojiGridColumnCount(800f))
        assertEquals(25, emojiGridColumnCount(1200f))
        assertEquals(9, emojiGridColumnCount(200f))
    }

    @Test
    fun emojiSmoothScaleRestoresOriginalGlyphSize() {
        // 41dp cell at density 3 = 123px, old 6dp inset = 18px.
        assertEquals(105f / 123f, emojiSmoothScale(123, 18), 0.0001f)
        assertEquals(1f, emojiSmoothScale(0, 18), 0.0001f)
        assertEquals(0.5f, emojiSmoothScale(10, 18), 0.0001f)
    }
}
