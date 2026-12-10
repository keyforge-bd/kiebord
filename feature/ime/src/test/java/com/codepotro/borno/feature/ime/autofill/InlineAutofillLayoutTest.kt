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
