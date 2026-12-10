package com.codepotro.borno.feature.ime.autofill

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InlineAutofillLayoutTest {

    @Test
    fun noSuggestionsNoChips() {
        assertTrue(InlineAutofillLayout.chipWidthsDp(320f, 0).isEmpty())
    }

    @Test
    fun singleChipCappedNotFullWidth() {
        val widths = InlineAutofillLayout.chipWidthsDp(320f, 1)
        assertEquals(listOf(InlineAutofillLayout.MAX_CHIP_WIDTH_DP), widths)
    }

    @Test
    fun twoChipsShareSpaceEqually() {
        val widths = InlineAutofillLayout.chipWidthsDp(320f, 2)
        // (320 - 8 gap) / 2 = 156 each, above the minimum.
        assertEquals(listOf(156f, 156f), widths)
    }

    @Test
    fun manyChipsFallBackToScrollWidth() {
        val widths = InlineAutofillLayout.chipWidthsDp(320f, 5)
        assertEquals(
            List(5) { InlineAutofillLayout.SCROLL_CHIP_WIDTH_DP },
            widths
        )
    }

    @Test
    fun narrowRowStillGivesUsableChip() {
        // One-handed / floating narrow keyboard: equal share below the
        // minimum switches to the scroll width instead of squeezing
        // the credential text into an unreadable sliver.
        val widths = InlineAutofillLayout.chipWidthsDp(120f, 2)
        assertEquals(
            List(2) { InlineAutofillLayout.SCROLL_CHIP_WIDTH_DP },
            widths
        )
    }
}
