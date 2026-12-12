package com.codepotro.borno.feature.ime.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Borno-like smooth panel motion (v34, tuned v35) — ONE animation type
 * everywhere, kept stable from now on (skill rule 6: do not change type
 * per build; v35 only tunes curve/duration, same slide).
 *
 * Enter: content rises 12dp into place, 220ms emphasized-decelerate
 * (long soft settle, Borno-like).
 * Exit:  content sinks 12dp, 180ms emphasized-accelerate, then removed.
 * Reversing mid-flight scales duration by the remaining distance, so a
 * fast open/close toggle never crawls.
 *
 * Anti-glitch rules baked in (learned from device videos v19-v33):
 * - Alpha is ALWAYS 1. No fade: semi-transparent panel over keys IS the
 *   ghost/double-row glitch.
 * - No height/window resize: the slot is final size from frame 1, only a
 *   graphicsLayer translation settles inside it. Per-frame IME window
 *   resize caused the teal flash + chat shift.
 * - Outer Box clips to bounds: sliding content never overlaps the rows
 *   below/above its slot (v32 had no outer clip, so the panel bottom
 *   overlapped what was underneath). The strip revealed at the top
 *   during the rise is the opaque theme background behind the panel,
 *   same colour family as the panel itself — no blank slab, no ghost.
 * - One panel composed at a time; exit finishes before the caller swaps
 *   the next panel/keyboard in (onExitFinished).
 * - Progress is read only inside the graphicsLayer lambda (draw phase),
 *   so animation frames never recompose the panel or slow typing.
 * Design/size/colours unchanged — only the transition.
 */
private const val PANEL_ENTER_MS = 220
private const val PANEL_EXIT_MS = 180
private val PanelEnterEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
private val PanelExitEasing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)

@Composable
fun PanelSlideIn(
    modifier: Modifier = Modifier,
    slideDistance: Dp = 12.dp,
    durationMillis: Int = PANEL_ENTER_MS,
    // Returning from a panel that just sank out: the keyboard must
    // appear stationary. Rising again right after the panel's sink
    // was two opposite motions back to back = the visible dhakka
    // (jerk) on emoji/clipboard/text-edit close (device video
    // 2026-12-10). Same slide type, just not replayed on return.
    animate: Boolean = true,
    content: @Composable () -> Unit
) {
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (animate) {
            progress.animateTo(1f, tween(durationMillis, easing = PanelEnterEasing))
        }
    }
    val slidePx = with(LocalDensity.current) { slideDistance.toPx() }
    Box(modifier = modifier.clipToBounds()) {
        Box(
            modifier = Modifier.graphicsLayer {
                translationY = (1f - progress.value) * slidePx
                alpha = 1f
            }
        ) { content() }
    }
}

@Composable
fun PanelAnimatedVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    slideDistance: Dp = 12.dp,
    onShownChange: (Boolean) -> Unit = {},
    onExitFinished: () -> Unit = {},
    // Panel-to-panel swap: incoming panel appears stationary instead
    // of rising while the old one vanished instantly (abrupt swap
    // dhakka). Rise is only for keyboard -> panel.
    enterSlide: Boolean = true,
    // Slot-height panels (translator/search/row): the slot height
    // changes instantly, so sliding inside it was a second motion
    // and the height drop at exit end was the visible jump.
    // Instant in/out = one single step, no dhakka.
    exitSlide: Boolean = true,
    contentAlignment: Alignment = Alignment.TopStart,
    // Applied to the sliding inner box (background must travel
    // with the content, or a stationary opaque slab covers the
    // keyboard instantly = blank panel).
    contentModifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    var composed by remember { mutableStateOf(visible) }
    val progress = remember { Animatable(if (visible && !enterSlide) 1f else 0f) }
    // If this panel leaves composition before its exit finishes (e.g.
    // tools drawer open -> clipboard panel swaps the whole branch out),
    // the exit coroutine is cancelled and onShownChange(false) would
    // never fire — the caller's shown flag stayed true forever, so the
    // keys stayed alpha=0 and coming back showed a blank panel under
    // the toolbar (device video 2026-12-10). Disposal means not shown.
    val currentOnShownChange by rememberUpdatedState(onShownChange)
    DisposableEffect(Unit) {
        onDispose { currentOnShownChange(false) }
    }
    LaunchedEffect(visible) {
        if (visible) {
            composed = true
            onShownChange(true)
            if (!enterSlide) {
                // Slot-height panels (grammar/translator/search):
                // enterSlide=false must be truly instant. It only
                // set the INITIAL progress before, so every open
                // still slid 12dp inside the slot = panel flicker
                // (device 2026-12-12).
                progress.snapTo(1f)
            } else {
                val enterMs = (PANEL_ENTER_MS * abs(1f - progress.value)).roundToInt()
                    .coerceAtLeast(1)
                progress.animateTo(1f, tween(enterMs, easing = PanelEnterEasing))
            }
        } else if (composed && !exitSlide) {
            composed = false
            onShownChange(false)
            onExitFinished()
        } else if (composed) {
            val exitMs = (PANEL_EXIT_MS * abs(progress.value)).roundToInt()
                .coerceAtLeast(1)
            progress.animateTo(0f, tween(exitMs, easing = PanelExitEasing))
            composed = false
            onShownChange(false)
            onExitFinished()
        } else {
            // Remounted already-closed (keyboard hidden mid-exit, then
            // reopened): nothing to animate, but the caller still waits
            // for onExitFinished to swap the keyboard back in — without
            // this the slot stayed blank.
            onShownChange(false)
            onExitFinished()
        }
    }
    // Render synchronously when visible flips true: composed is
    // only set in LaunchedEffect AFTER the first frame, while the
    // caller's layout (heights, collapsed keys) already swapped in
    // that frame — one blank/jerk frame on every panel open
    // (frame-checked device video 2026-12-12).
    if (visible || composed) {
        val slidePx = with(LocalDensity.current) { slideDistance.toPx() }
        Box(modifier = modifier.clipToBounds(), contentAlignment = contentAlignment) {
            Box(
                modifier = contentModifier.graphicsLayer {
                    translationY = (1f - progress.value) * slidePx
                    alpha = 1f
                },
                contentAlignment = contentAlignment
            ) { content() }
        }
    }
}
