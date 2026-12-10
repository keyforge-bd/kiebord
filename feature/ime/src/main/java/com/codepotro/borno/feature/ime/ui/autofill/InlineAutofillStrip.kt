package com.codepotro.borno.feature.ime.ui.autofill

import android.view.ViewGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.codepotro.borno.feature.ime.autofill.InlineAutofillItem
import com.codepotro.borno.feature.ime.autofill.InlineAutofillLayout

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
 *
 * Hosting stays as plain as possible: the chip is a system surface
 * view, and manually clipping/toggling its visibility from Compose
 * (the previous scroll-clip hack) is exactly the kind of surface
 * manipulation that can take the IME down when a tap triggers the
 * fill and the surface is resized/reparented (user report
 * 2026-12-11: tapping autofill crashed the software). No clipBounds,
 * no visibility toggling, no position tracking - attach, and detach
 * defensively on release.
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
                    InlineAutofillChip(item = item)
                }
            }
        }
        pinned.forEach { item ->
            key(item.id) {
                InlineAutofillChip(item = item)
            }
        }
    }
}

@Composable
private fun InlineAutofillChip(item: InlineAutofillItem) {
    AndroidView(
        factory = {
            // The inflated chip view is attached directly; detach it
            // from any previous host first (recomposition /
            // hardware-bar switch must not crash on reparenting).
            try {
                (item.view.parent as? ViewGroup)?.removeView(item.view)
            } catch (_: Throwable) {
            }
            item.view
        },
        onRelease = { view ->
            // A tap-fill can clear the strip while the system surface
            // is mid-transaction; detaching must never throw into
            // composition disposal and crash the IME.
            try {
                (view.parent as? ViewGroup)?.removeView(view)
            } catch (_: Throwable) {
            }
        },
        modifier = Modifier
            .height(InlineAutofillLayout.CHIP_HEIGHT_DP.dp)
            .padding(horizontal = 2.dp)
    )
}
