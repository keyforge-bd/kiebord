package com.codepotro.borno.feature.ime.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
 * Enter: content rises 12dp into place, 240ms FastOutSlowIn.
 * Exit:  content sinks 12dp, 200ms, same curve, then removed.
 * v36 tuning only (user video 2026-12-09: "halka patla dhakka"):
 * the v35 emphasized-decelerate curve (0.05,0.7,0.1,1) has a very
 * steep initial slope, so the first frames jumped most of the 12dp
 * at once = the light jolt. FastOutSlowIn starts and ends at zero
 * velocity, so no jolt at either end. Same slide type/distance.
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
private const val PANEL_ENTER_MS = 240
private const val PANEL_EXIT_MS = 200
private val PanelEnterEasing = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)
private val PanelExitEasing = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)

@Composable
fun PanelSlideIn(
    modifier: Modifier = Modifier,
    slideDistance: Dp = 12.dp,
    durationMillis: Int = PANEL_ENTER_MS,
    content: @Composable () -> Unit
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMillis, easing = PanelEnterEasing))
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
    content: @Composable () -> Unit
) {
    var composed by remember { mutableStateOf(visible) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(visible) {
        if (visible) {
            composed = true
            onShownChange(true)
            val enterMs = (PANEL_ENTER_MS * abs(1f - progress.value)).roundToInt()
                .coerceAtLeast(1)
            progress.animateTo(1f, tween(enterMs, easing = PanelEnterEasing))
        } else if (composed) {
            val exitMs = (PANEL_EXIT_MS * abs(progress.value)).roundToInt()
                .coerceAtLeast(1)
            progress.animateTo(0f, tween(exitMs, easing = PanelExitEasing))
            composed = false
            onShownChange(false)
            onExitFinished()
        }
    }
    if (composed) {
        val slidePx = with(LocalDensity.current) { slideDistance.toPx() }
        Box(modifier = modifier.clipToBounds()) {
            Box(
                modifier = Modifier.graphicsLayer {
                    translationY = (1f - progress.value) * slidePx
                    alpha = 1f
                }
            ) { content() }
            // Exiting panel must not take taps (emoji/clip landing after
            // close was already pressed).
            if (!visible) {
                Box(
                    Modifier.matchParentSize().pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent().changes.forEach { it.consume() }
                            }
                        }
                    }
                )
            }
        }
    }
}
