package com.codepotro.borno.feature.ime.ui.autofill

import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.codepotro.borno.feature.ime.autofill.InlineAutofillItem
import com.codepotro.borno.feature.ime.autofill.InlineAutofillLayout
import kotlin.math.roundToInt

/**
 * Inline autofill chips (password / credential suggestions) inside the
 * existing toolbar row: same row height, no keyboard height change,
 * no animation of its own. Non-pinned chips scroll horizontally when
 * they do not fit; the pinned password-manager chip stays visible at
 * the end. Chip content is rendered by the system autofill service —
 * tapping a chip fills the field through the system, the keyboard
 * never sees the credential.
 */
@Composable
fun InlineAutofillStrip(
    items: List<InlineAutofillItem>,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val pinned = items.filter { it.isPinned }
    val regular = items.filter { !it.isPinned }

    BoxWithConstraints(modifier = modifier.fillMaxHeight()) {
        val pinnedWidthDp = if (pinned.isEmpty()) {
            0f
        } else {
            pinned.size * InlineAutofillLayout.PINNED_WIDTH_DP +
                InlineAutofillLayout.GAP_DP * pinned.size
        }
        val availableDp = (maxWidth.value - pinnedWidthDp).coerceAtLeast(0f)
        val chipWidths = InlineAutofillLayout.chipWidthsDp(availableDp, regular.size)

        Row(
            modifier = Modifier.fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(InlineAutofillLayout.GAP_DP.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxHeight()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(InlineAutofillLayout.GAP_DP.dp)
            ) {
                regular.forEachIndexed { index, item ->
                    key(item.id) {
                        InlineAutofillChip(
                            item = item,
                            widthDp = chipWidths.getOrElse(index) {
                                InlineAutofillLayout.SCROLL_CHIP_WIDTH_DP
                            }
                        )
                    }
                }
            }
            pinned.forEach { item ->
                key(item.id) {
                    InlineAutofillChip(
                        item = item,
                        widthDp = InlineAutofillLayout.PINNED_WIDTH_DP
                    )
                }
            }
        }
    }
}

@Composable
private fun InlineAutofillChip(
    item: InlineAutofillItem,
    widthDp: Float
) {
    val density = LocalDensity.current
    val widthPx = with(density) { widthDp.dp.toPx() }.roundToInt().coerceAtLeast(1)
    val heightPx = with(density) {
        InlineAutofillLayout.CHIP_HEIGHT_DP.dp.toPx()
    }.roundToInt().coerceAtLeast(1)

    AndroidView(
        factory = { context ->
            FrameLayout(context).apply {
                tag = ChipHost(item.id, widthPx, heightPx)
                inflateChip(item, widthPx, heightPx)
            }
        },
        update = { container ->
            val host = container.tag as? ChipHost
            // Re-inflate only when the chip or its size really changed
            // (rotation / row resize); a plain recomposition must not
            // restart the system surface and blank the chip.
            if (host == null || host.itemId != item.id ||
                host.widthPx != widthPx || host.heightPx != heightPx
            ) {
                container.tag = ChipHost(item.id, widthPx, heightPx)
                container.removeAllViews()
                container.inflateChip(item, widthPx, heightPx)
            }
        },
        modifier = Modifier
            .width(widthDp.dp)
            .height(InlineAutofillLayout.CHIP_HEIGHT_DP.dp)
    )
}

private data class ChipHost(val itemId: Long, val widthPx: Int, val heightPx: Int)

private fun FrameLayout.inflateChip(item: InlineAutofillItem, widthPx: Int, heightPx: Int) {
    val host = tag as? ChipHost ?: return
    item.inflateInto(context, widthPx, heightPx) { view ->
        // The response may have been replaced (or the field left)
        // while inflation was in flight: only attach if this host is
        // still showing the same chip at the same size.
        if (tag == host) {
            removeAllViews()
            addView(
                view,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            view.visibility = View.VISIBLE
        }
    }
}
