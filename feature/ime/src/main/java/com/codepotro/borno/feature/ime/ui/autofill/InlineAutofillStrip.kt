package com.codepotro.borno.feature.ime.ui.autofill

import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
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
    // Keyed to the item set: an unkeyed scroll state carried the
    // previous field's scroll offset into the next response, leaving
    // the first credential chip off-screen.
    val scrollState = remember(items.firstOrNull()?.id) { ScrollState(0) }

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

// Which host instance currently owns each chip view. On a host
// switch (compact hardware bar <-> full keyboard) the new host's
// factory can reparent the chip before the old host's onRelease
// runs; an unconditional detach in onRelease then ripped the chip
// out of its NEW host, leaving a blank-but-claimed strip.
private val chipHosts = java.util.Collections.synchronizedMap(
    java.util.WeakHashMap<View, Any>()
)

@Composable
private fun InlineAutofillChip(item: InlineAutofillItem) {
    val hostToken = remember { Any() }
    AndroidView(
        factory = { context ->
            // The inflated chip view is attached directly; detach it
            // from any previous host first (recomposition /
            // hardware-bar switch must not crash on reparenting).
            try {
                (item.view.parent as? ViewGroup)?.removeView(item.view)
            } catch (_: Throwable) {
            }
            if (item.view.parent != null) {
                // Detach failed: returning the still-parented view
                // makes Compose throw "child already has a parent"
                // uncaught in composition. Host an empty placeholder
                // instead - one missing chip, no crash.
                View(context)
            } else {
                chipHosts[item.view] = hostToken
                item.view
            }
        },
        onRelease = { view ->
            // A tap-fill can clear the strip while the system surface
            // is mid-transaction; detaching must never throw into
            // composition disposal and crash the IME. Only detach if
            // this host still owns the view (see chipHosts).
            try {
                if (chipHosts[view] === hostToken) {
                    chipHosts.remove(view)
                    (view.parent as? ViewGroup)?.removeView(view)
                }
            } catch (_: Throwable) {
            }
        },
        // Exact inflated width: chips are sized at inflation to
        // share the available row (see InlineAutofill.inflateItems),
        // so laying them out wrap-content here re-expanded the
        // first chip and cut the next one off at the row end.
        modifier = Modifier
            .width(item.widthDp.dp)
            .height(InlineAutofillLayout.CHIP_HEIGHT_DP.dp)
    )
}
