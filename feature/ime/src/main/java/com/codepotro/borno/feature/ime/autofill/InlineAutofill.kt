package com.codepotro.borno.feature.ime.autofill

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Size
import android.util.TypedValue
import android.view.View
import android.view.inputmethod.InlineSuggestion
import android.view.inputmethod.InlineSuggestionsRequest
import android.view.inputmethod.InlineSuggestionsResponse
import android.widget.ImageView
import android.widget.inline.InlinePresentationSpec
import androidx.annotation.RequiresApi
import androidx.autofill.inline.UiVersions
import androidx.autofill.inline.common.ImageViewStyle
import androidx.autofill.inline.common.TextViewStyle
import androidx.autofill.inline.common.ViewStyle
import androidx.autofill.inline.v1.InlineSuggestionUi

/**
 * One inline autofill suggestion (password / credential chip) whose
 * system-rendered view is already inflated and ready to be hosted in
 * the toolbar row.
 *
 * Chips are inflated BEFORE they are published to the UI, and only
 * chips that inflated successfully are ever shown. The first version
 * published un-inflated items and inflated them inside the Compose
 * AndroidView factory: on the user's phone (2026-12-11, Google
 * sign-in field) the toolbar centre went blank - the strip replaced
 * the toolbar icons but no chip surface ever drew, and the claimed
 * inline suggestions also suppressed the classic dropdown, so
 * autofill was lost entirely. A chip surface attached while its host
 * is not yet attached/visible can give up its surface for good, so
 * inflation now happens up front (wrap-content width, the size the
 * platform chooses) and the inflated view goes straight into the
 * already-visible toolbar row. If inflation fails or never answers,
 * nothing is published and the normal toolbar stays.
 *
 * The Compose UI only ever sees this interface, never the API-30
 * [InlineSuggestion] type, so the keyboard classes stay loadable on
 * older Android versions (minSdk 24). The chip content itself is
 * rendered by the system autofill service in its own surface: the
 * keyboard never sees the password, tapping the chip lets the system
 * fill the field directly.
 */
interface InlineAutofillItem {
    /** Stable identity within one response, for Compose keying. */
    val id: Long

    /** Pinned suggestions (password-manager icon) stay at the row end. */
    val isPinned: Boolean

    /** Already-inflated system chip view, ready to attach. */
    val view: View

    /**
     * Exact width (dp) the chip was inflated at. The host must lay
     * the chip out at this width: wrap-content inflation let the
     * first credential chip take its full content width (up to the
     * 240dp spec max), so the next chip was cut off at the row end
     * on device (2026-12-11, Rail Sheba login vs Gboard, where both
     * chips fit with ellipsized text).
     */
    val widthDp: Float
}

@RequiresApi(Build.VERSION_CODES.R)
private class PlatformInlineAutofillItem(
    override val id: Long,
    override val isPinned: Boolean,
    override val view: View,
    override val widthDp: Float
) : InlineAutofillItem

/**
 * Builds the inline-suggestions request the system sends to the
 * autofill service, and converts responses into [InlineAutofillItem]s.
 *
 * Colours come from the current keyboard theme at request time so the
 * chips look like the rest of the toolbar (key-background pill,
 * toolbar foreground text) in light and dark themes alike.
 */
object InlineAutofill {

    private var nextItemId = 1L

    @RequiresApi(Build.VERSION_CODES.R)
    fun createRequest(
        context: Context,
        chipBackgroundArgb: Int,
        titleArgb: Int,
        subtitleArgb: Int
    ): InlineSuggestionsRequest {
        val density = context.resources.displayMetrics.density
        fun dp(value: Float): Int = (value * density).toInt().coerceAtLeast(1)

        val style = buildStyle(density, chipBackgroundArgb, titleArgb, subtitleArgb)
        val chipHeightPx = dp(InlineAutofillLayout.CHIP_HEIGHT_DP)

        // Normal credential chips: icon + title (+ subtitle).
        val chipSpec = InlinePresentationSpec.Builder(
            Size(dp(InlineAutofillLayout.MIN_CHIP_WIDTH_DP), chipHeightPx),
            Size(dp(InlineAutofillLayout.MAX_CHIP_WIDTH_DP), chipHeightPx)
        ).setStyle(style).build()

        // The last spec is used for the pinned suggestion: icon only,
        // always visible at the end of the row.
        val pinnedSpec = InlinePresentationSpec.Builder(
            Size(dp(InlineAutofillLayout.PINNED_WIDTH_DP), chipHeightPx),
            Size(dp(InlineAutofillLayout.PINNED_WIDTH_DP), chipHeightPx)
        ).setStyle(style).build()

        // One spec per suggestion, pinned spec LAST. The platform
        // reuses the LAST spec for every suggestion beyond the list,
        // so the old 2-spec list with max 6 rendered suggestion #2+
        // (e.g. the "Open Proton Pass" action chip, not pinned) at
        // the 44dp pinned spec, then we inflated/hosted it far wider
        // than its spec - chip cut off, surface size mismatch, and
        // tap-fill from a mis-sized surface is the prime suspect for
        // the target app closing on tap (user device 2026-12-11).
        return InlineSuggestionsRequest.Builder(
            listOf(chipSpec, chipSpec, pinnedSpec)
        )
            .setMaxSuggestionCount(InlineAutofillLayout.MAX_SUGGESTIONS)
            .build()
    }

    /**
     * Inflate every suggestion in [response] and call [onReady] with
     * the chips that inflated successfully (pinned last), on the
     * main thread. [onReady] is called with an empty list when the
     * response is empty or every inflation fails - the caller then
     * keeps the normal toolbar instead of a blank strip. If inflation
     * does not answer within [INFLATE_TIMEOUT_MS], [onReady] fires
     * with whatever has inflated and AGAIN as late chips arrive, so
     * a slow autofill service does not lose autofill entirely.
     */
    @RequiresApi(Build.VERSION_CODES.R)
    fun inflateItems(
        context: Context,
        response: InlineSuggestionsResponse,
        onReady: (List<InlineAutofillItem>) -> Unit
    ) {
        val suggestions = try {
            response.inlineSuggestions
        } catch (_: Throwable) {
            emptyList()
        }
        if (suggestions.isEmpty()) {
            onReady(emptyList())
            return
        }
        val density = context.resources.displayMetrics.density
        val chipHeightPx = (InlineAutofillLayout.CHIP_HEIGHT_DP * density)
            .toInt().coerceAtLeast(1)
        // Size every chip to the space it will really get, Gboard
        // style: regular chips share the row width left after the
        // toolbar buttons and the pinned chip, text ellipsizing
        // inside its chip. Wrap-content inflation (the old size)
        // gave the first chip its full content width and cut the
        // next chip off at the row end; a z-ordered surface view
        // also does not clip/scroll like a normal view, so the cut
        // chip could not even be scrolled into view reliably.
        val pinnedFlags = suggestions.map { suggestion ->
            try {
                suggestion.info.isPinned
            } catch (_: Throwable) {
                false
            }
        }
        val screenWidthDp = context.resources.displayMetrics.widthPixels / density
        val regularWidths = InlineAutofillLayout.chipWidthsDp(
            availableWidthDp = InlineAutofillLayout.availableForRegularDp(
                screenWidthDp = screenWidthDp,
                hasPinned = pinnedFlags.any { it }
            ),
            suggestionCount = pinnedFlags.count { !it }
        )
        var regularIndex = 0
        val widthDpByIndex = suggestions.mapIndexed { index, suggestion ->
            val wanted = if (pinnedFlags[index]) {
                InlineAutofillLayout.PINNED_WIDTH_DP
            } else {
                regularWidths.getOrElse(regularIndex++) {
                    InlineAutofillLayout.MIN_CHIP_WIDTH_DP
                }
            }
            // Inflate size must stay inside this suggestion's own
            // presentation spec min/max (platform contract); outside
            // it the surface renders at a different size than hosted.
            val spec = try {
                suggestion.info.inlinePresentationSpec
            } catch (_: Throwable) {
                null
            }
            val minDp = spec?.let { it.minSize.width / density }
            val maxDp = spec?.let { it.maxSize.width / density }
            val clamped = if (minDp != null && maxDp != null && maxDp >= minDp) {
                wanted.coerceIn(minDp, maxDp)
            } else {
                wanted
            }
            // Content-free diagnosis for the next bug log: spec the
            // provider actually used vs the width we host at.
            try {
                com.codepotro.borno.data.DebugLog.log(
                    context,
                    "inline autofill spec pinned=" + pinnedFlags[index] +
                        " minDp=" + (minDp?.toInt() ?: -1) +
                        " maxDp=" + (maxDp?.toInt() ?: -1) +
                        " widthDp=" + clamped.toInt()
                )
            } catch (_: Throwable) {
            }
            clamped
        }
        val inflated = arrayOfNulls<InlineAutofillItem>(suggestions.size)
        var remaining = suggestions.size
        var timedOut = false
        val handler = Handler(Looper.getMainLooper())

        fun publish() {
            // Pinned chips (password-manager entry point) go last so
            // they stay visible at the end of the row.
            onReady(inflated.filterNotNull().sortedBy { it.isPinned })
        }

        fun finishOne() {
            if (--remaining == 0) {
                handler.removeCallbacksAndMessages(null)
                publish()
            } else if (timedOut) {
                // Late chip after the timeout publish: claiming the
                // response already suppressed the classic dropdown,
                // so discarding late chips (the old behaviour) lost
                // autofill entirely on a slow autofill service.
                // Publish the grown set; the caller's generation
                // guard drops it if the field was already left.
                publish()
            }
        }

        handler.postDelayed({
            timedOut = true
            publish()
        }, INFLATE_TIMEOUT_MS)
        suggestions.forEachIndexed { index, suggestion ->
            val pinned = pinnedFlags[index]
            val widthDp = widthDpByIndex[index]
            try {
                suggestion.inflate(
                    context,
                    Size(
                        (widthDp * density).toInt().coerceAtLeast(1),
                        chipHeightPx
                    ),
                    context.mainExecutor
                ) { view ->
                    if (view != null) {
                        try {
                            // The chip surface must draw above the
                            // toolbar background; without this the
                            // opaque toolbar row hides it.
                            view.setZOrderedOnTop(true)
                        } catch (_: Throwable) {
                        }
                        inflated[index] = PlatformInlineAutofillItem(
                            id = nextItemId++,
                            isPinned = pinned,
                            view = view,
                            widthDp = widthDp
                        )
                    }
                    finishOne()
                }
            } catch (_: Throwable) {
                // Stale suggestion (field already left): skip this
                // chip, the rest can still show.
                finishOne()
            }
        }
    }

    private const val INFLATE_TIMEOUT_MS = 1500L

    private fun buildStyle(
        density: Float,
        chipBackgroundArgb: Int,
        titleArgb: Int,
        subtitleArgb: Int
    ): Bundle {
        fun dp(value: Float): Int = (value * density).toInt().coerceAtLeast(1)

        val chipBackground = Icon.createWithBitmap(
            roundedRectBitmap(
                widthPx = dp(InlineAutofillLayout.MAX_CHIP_WIDTH_DP),
                heightPx = dp(InlineAutofillLayout.CHIP_HEIGHT_DP),
                radiusPx = dp(InlineAutofillLayout.CHIP_HEIGHT_DP / 2f).toFloat(),
                colorArgb = chipBackgroundArgb
            )
        )
        val pinnedBackground = Icon.createWithBitmap(
            roundedRectBitmap(
                widthPx = dp(InlineAutofillLayout.PINNED_WIDTH_DP),
                heightPx = dp(InlineAutofillLayout.CHIP_HEIGHT_DP),
                radiusPx = dp(InlineAutofillLayout.CHIP_HEIGHT_DP / 2f).toFloat(),
                colorArgb = chipBackgroundArgb
            )
        )

        val chipStyle = ViewStyle.Builder()
            .setBackground(chipBackground)
            .setPadding(dp(12f), dp(4f), dp(12f), dp(4f))
            .build()
        val singleIconChipStyle = ViewStyle.Builder()
            .setBackground(pinnedBackground)
            .setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
            .build()
        val titleStyle = TextViewStyle.Builder()
            .setTextColor(titleArgb)
            .setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            .build()
        val subtitleStyle = TextViewStyle.Builder()
            .setTextColor(subtitleArgb)
            .setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            .build()
        val iconStyle = ImageViewStyle.Builder()
            .setMaxWidth(dp(20f))
            .setMaxHeight(dp(20f))
            .setScaleType(ImageView.ScaleType.CENTER_INSIDE)
            .build()
        val singleIconStyle = ImageViewStyle.Builder()
            .setMaxWidth(dp(24f))
            .setMaxHeight(dp(24f))
            .setScaleType(ImageView.ScaleType.CENTER_INSIDE)
            .build()

        val style = InlineSuggestionUi.newStyleBuilder()
            .setChipStyle(chipStyle)
            .setSingleIconChipStyle(singleIconChipStyle)
            .setTitleStyle(titleStyle)
            .setSubtitleStyle(subtitleStyle)
            .setStartIconStyle(iconStyle)
            .setEndIconStyle(iconStyle)
            .setSingleIconChipIconStyle(singleIconStyle)
            .build()

        return UiVersions.newStylesBuilder()
            .addStyle(style)
            .build()
    }

    private fun roundedRectBitmap(
        widthPx: Int,
        heightPx: Int,
        radiusPx: Float,
        colorArgb: Int
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorArgb
            style = Paint.Style.FILL
        }
        Canvas(bitmap).drawRoundRect(
            0f,
            0f,
            widthPx.toFloat(),
            heightPx.toFloat(),
            radiusPx,
            radiusPx,
            paint
        )
        return bitmap
    }
}
