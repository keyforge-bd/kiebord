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

    const val MIN_CHIP_WIDTH_DP = 48f
    const val MAX_CHIP_WIDTH_DP = 240f

    /**
     * Most suggestions asked for: 2 regular chips + the pinned
     * password-manager chip, Gboard style. Asking for more made
     * chips overflow the row (cut off / invisible scroll overflow
     * swallowing touches, user device 2026-12-11).
     */
    const val MAX_SUGGESTIONS = 3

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
     * Chips always share the available space equally and always fit:
     * no horizontal scroll. A chip surface view does not clip/scroll
     * like a normal view, so overflow chips were cut off at the row
     * end and their invisible overflow could swallow touches (user
     * device 2026-12-11, Rail Sheba vs Gboard). Text ellipsizes
     * inside its chip instead. One lone chip is capped so it does
     * not stretch across the whole keyboard.
     */
    fun chipWidthsDp(availableWidthDp: Float, suggestionCount: Int): List<Float> {
        if (suggestionCount <= 0) return emptyList()
        val gaps = GAP_DP * (suggestionCount - 1)
        val equalShare = (availableWidthDp - gaps) / suggestionCount
        return List(suggestionCount) {
            equalShare.coerceIn(MIN_CHIP_WIDTH_DP, MAX_CHIP_WIDTH_DP)
        }
    }
}
