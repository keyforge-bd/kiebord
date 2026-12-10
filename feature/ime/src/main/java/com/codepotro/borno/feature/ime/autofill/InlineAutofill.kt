package com.codepotro.borno.feature.ime.autofill

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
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
 * One inline autofill suggestion (password / credential chip) ready to
 * be hosted in the toolbar row.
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

    /**
     * Inflate the system-rendered chip view at exactly
     * [widthPx] x [heightPx]. [onInflated] is called on the main
     * thread; it may never be called if the suggestion is stale.
     */
    fun inflateInto(
        context: Context,
        widthPx: Int,
        heightPx: Int,
        onInflated: (View) -> Unit
    )
}

@RequiresApi(Build.VERSION_CODES.R)
private class PlatformInlineAutofillItem(
    override val id: Long,
    private val suggestion: InlineSuggestion
) : InlineAutofillItem {

    override val isPinned: Boolean
        get() = try {
            suggestion.info.isPinned
        } catch (_: Throwable) {
            false
        }

    override fun inflateInto(
        context: Context,
        widthPx: Int,
        heightPx: Int,
        onInflated: (View) -> Unit
    ) {
        try {
            suggestion.inflate(
                context,
                Size(widthPx, heightPx),
                context.mainExecutor
            ) { view ->
                try {
                    // The chip surface must draw above the toolbar
                    // background; without this it can stay invisible
                    // behind the IME window content on some devices.
                    view.setZOrderedOnTop(true)
                } catch (_: Throwable) {
                }
                onInflated(view)
            }
        } catch (_: Throwable) {
            // Stale suggestion (field already left): leave the slot
            // empty; the next response / finish-input clears the row.
        }
    }
}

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

        return InlineSuggestionsRequest.Builder(listOf(chipSpec, pinnedSpec))
            .setMaxSuggestionCount(6)
            .build()
    }

    @RequiresApi(Build.VERSION_CODES.R)
    fun itemsFromResponse(response: InlineSuggestionsResponse): List<InlineAutofillItem> {
        return try {
            response.inlineSuggestions.map { suggestion ->
                PlatformInlineAutofillItem(nextItemId++, suggestion)
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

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
