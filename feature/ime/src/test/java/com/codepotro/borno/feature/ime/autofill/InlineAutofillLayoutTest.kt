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
    fun manyChipsStillFitNoScroll() {
        // No scroll overflow (surface views do not clip/scroll):
        // chips share the space and always fit the row.
        val widths = InlineAutofillLayout.chipWidthsDp(320f, 5)
        assertEquals(5, widths.size)
        assertTrue(widths.sum() + InlineAutofillLayout.GAP_DP * 4 <= 320f)
    }

    @Test
    fun maxSuggestionsIsTwoRegularPlusPinned() {
        assertEquals(3, InlineAutofillLayout.MAX_SUGGESTIONS)
    }

    @Test
    fun twoChipsPlusPinnedFitPhoneRow() {
        // User device case (2026-12-11, Rail Sheba): credential chip
        // + "Open Proton Pass" chip + pinned icon on a ~393dp phone.
        // Wrap-content inflation cut the second chip; sized chips
        // must fit the row together.
        val available = InlineAutofillLayout.availableForRegularDp(
            screenWidthDp = 393f,
            hasPinned = true
        )
        val widths = InlineAutofillLayout.chipWidthsDp(available, 2)
        assertEquals(2, widths.size)
        val total = widths.sum() + InlineAutofillLayout.GAP_DP +
            InlineAutofillLayout.PINNED_WIDTH_DP + InlineAutofillLayout.GAP_DP +
            InlineAutofillLayout.RESERVED_ROW_DP
        assertTrue("chips must fit the row: $total", total <= 393f)
        assertTrue(widths.all { it >= InlineAutofillLayout.MIN_CHIP_WIDTH_DP })
    }

    @Test
    fun narrowRowChipsShareAndFit() {
        // One-handed / floating narrow keyboard: chips share what
        // there is (text ellipsizes) instead of overflowing into a
        // scroll the surface view cannot clip.
        val widths = InlineAutofillLayout.chipWidthsDp(120f, 2)
        assertEquals(listOf(56f, 56f), widths)
        assertTrue(widths.sum() + InlineAutofillLayout.GAP_DP <= 120f)
    }
}
