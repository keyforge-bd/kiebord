package com.codepotro.borno.feature.ime.ui.autofill

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.codepotro.borno.feature.ime.autofill.InlineAutofillItem
import com.codepotro.borno.feature.ime.autofill.InlineAutofillLayout
import kotlin.math.roundToInt

/**
 * Inline autofill chips (password / credential suggestions) inside the
 * existing toolbar row: same row height, no keyboard height change,
 * no animation of its own. Items arrive already inflated (see
 * InlineAutofill.inflateItems) and the inflated view is attached
 * directly into this already-visible row - inflating inside the
 * Compose factory left a blank strip on device (2026-12-11).
 * Non-pinned chips scroll horizontally when they do not fit; the
 * pinned password-manager chip stays visible at the end. Chip content
 * is rendered by the system autofill service - tapping a chip fills
 * the field through the system, the keyboard never sees the
 * credential.
 */
@Composable
fun InlineAutofillStrip(
    items: List<InlineAutofillItem>,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val pinned = items.filter { it.isPinned }
    val regular = items.filter { !it.isPinned }
    val scrollState = rememberScrollState()

    Row(
        modifier = modifier.fillMaxHeight(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(InlineAutofillLayout.GAP_DP.dp)
    ) {
        Row(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxHeight()
                .horizontalScroll(scrollState),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(InlineAutofillLayout.GAP_DP.dp)
        ) {
            regular.forEach { item ->
                key(item.id) {
                    InlineAutofillChip(
                        item = item,
                        leftBound = scrollState.value,
                        rightBound = scrollState.value + scrollState.viewportSize
                    )
                }
            }
        }
        pinned.forEach { item ->
            key(item.id) {
                InlineAutofillChip(item = item, leftBound = 0, rightBound = Int.MAX_VALUE)
            }
        }
    }
}

@Composable
private fun InlineAutofillChip(
    item: InlineAutofillItem,
    leftBound: Int,
    rightBound: Int
) {
    var pos by remember(item.id) { mutableStateOf(IntOffset.Zero) }
    key(item.id) {
        AndroidView(
            factory = {
                // The inflated chip view is attached directly; detach
                // it from any previous host first (recomposition /
                // hardware-bar switch must not crash on reparenting).
                (item.view.parent as? ViewGroup)?.removeView(item.view)
                item.view
            },
            update = { view ->
                // Chip surfaces draw above the window (z-ordered on
                // top), so Compose clipping does not apply to them:
                // clip manually to the scroll viewport, otherwise a
                // scrolled chip paints over the toolbar buttons.
                if (view.width > 0) {
                    view.clipBounds = Rect(
                        (leftBound - pos.x).coerceAtLeast(0),
                        0,
                        (rightBound - pos.x).coerceAtMost(view.width).coerceAtLeast(0),
                        view.height
                    )
                    view.visibility =
                        if (view.clipBounds.isEmpty) View.INVISIBLE else View.VISIBLE
                }
            },
            modifier = Modifier
                .height(InlineAutofillLayout.CHIP_HEIGHT_DP.dp)
                .padding(horizontal = 2.dp)
                .onGloballyPositioned { coordinates ->
                    val position = coordinates.positionInParent()
                    pos = IntOffset(position.x.roundToInt(), position.y.roundToInt())
                }
        )
    }
}
