package com.codepotro.borno.feature.ime.autofill

/**
 * Pure sizing rules for inline autofill chips (password / credential
 * suggestions rendered by the system autofill service inside the
 * toolbar row). Kept Android-free so the rules are unit-testable.
 */
object InlineAutofillLayout {
    /** Chip height; the toolbar row itself never grows for autofill. */
    const val CHIP_HEIGHT_DP = 36f

    /** Pinned suggestion (e.g. password-manager icon) is icon-only. */
    const val PINNED_WIDTH_DP = 44f

    const val MIN_CHIP_WIDTH_DP = 96f
    const val MAX_CHIP_WIDTH_DP = 240f

    /** Fixed width used when the chips do not all fit and must scroll. */
    const val SCROLL_CHIP_WIDTH_DP = 180f

    const val GAP_DP = 8f

    /**
     * Toolbar-row space (dp) the chips can never use: row padding,
     * the leading tools button, the trailing mic button and the
     * strip's own horizontal padding. Used at inflation time (before
     * Compose measures the row) to size chips to the real available
     * width instead of wrap-content.
     */
    const val RESERVED_ROW_DP = 100f

    /**
     * Width (dp) available to the non-pinned chips on a screen
     * [screenWidthDp] wide, after the reserved toolbar space and
     * the pinned chip (plus its gap) are taken out.
     */
    fun availableForRegularDp(screenWidthDp: Float, hasPinned: Boolean): Float {
        val pinned = if (hasPinned) PINNED_WIDTH_DP + GAP_DP else 0f
        return (screenWidthDp - RESERVED_ROW_DP - pinned).coerceAtLeast(MIN_CHIP_WIDTH_DP)
    }

    /**
     * Widths (dp) for the non-pinned chips inside [availableWidthDp]
     * (the pinned chip, when present, is laid out separately at the
     * end and its width is already excluded by the caller).
     *
     * When every chip fits at or above the minimum width they share
     * the space equally (capped, so one lone credential chip does not
     * stretch across the whole keyboard). Otherwise each chip gets
     * the fixed scroll width and the row scrolls horizontally; the
     * pinned chip stays visible at the end either way.
     */
    fun chipWidthsDp(availableWidthDp: Float, suggestionCount: Int): List<Float> {
        if (suggestionCount <= 0) return emptyList()
        val gaps = GAP_DP * (suggestionCount - 1)
        val equalShare = (availableWidthDp - gaps) / suggestionCount
        return if (equalShare >= MIN_CHIP_WIDTH_DP) {
            List(suggestionCount) { equalShare.coerceAtMost(MAX_CHIP_WIDTH_DP) }
        } else {
            List(suggestionCount) { SCROLL_CHIP_WIDTH_DP }
        }
    }
}
