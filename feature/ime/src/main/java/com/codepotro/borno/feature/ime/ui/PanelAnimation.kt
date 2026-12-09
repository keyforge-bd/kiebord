package com.codepotro.borno.feature.ime.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Smooth panel enter WITHOUT layout/window resize (v27).
 *
 * v26 made translator/panels instant ("dhup kore khule"). Expand/shrink
 * height animation resized the IME window every frame and flashed the
 * whole screen teal on device. This keeps the ONE instant height change
 * (final bounds from frame 1) and animates only the CONTENT inside those
 * bounds: slide-up 12dp + fade, spring physics (damping 0.9, medium-low stiffness).
 *
 * No ghost/teal: the outer Box (with any opaque background in [modifier])
 * stays static and opaque; only the inner content layer moves/fades over
 * that opaque background, clipped to its own bounds so it never overlaps
 * the toolbar/keys/chat. Pure graphicsLayer: no relayout, no resize.
 */
@Composable
fun PanelSlideIn(
    modifier: Modifier = Modifier,
    slideDistance: Dp = 12.dp,
    durationMillis: Int = 200,
    content: @Composable () -> Unit
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow))
    }
    val slidePx = with(LocalDensity.current) { slideDistance.toPx() }
    Box(modifier = modifier) {
        Box(
            modifier = Modifier.graphicsLayer {
                val p = progress.value
                translationY = (1f - p) * slidePx
                alpha = (0.15f + 0.85f * p).coerceIn(0f, 1f)
                clip = true
                shape = RectangleShape
            }
        ) {
            content()
        }
    }
}

/**
 * Enter AND exit with the same spring timing (v28): closing used to be
 * instant ("dhup kore" off) while opening slid/faded in. Content stays
 * composed while it slides down + fades out inside its final bounds,
 * then is removed — no per-frame height/window resize, no ghost panel
 * left behind, no flash. [onShownChange] reports true while entering,
 * shown or exiting so callers can keep underlying keys hidden until
 * the exit finishes.
 */
@Composable
fun PanelAnimatedVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    slideDistance: Dp = 12.dp,
    onShownChange: (Boolean) -> Unit = {},
    onExitFinished: () -> Unit = {},
    content: @Composable () -> Unit
) {
    var exiting by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(visible) {
        if (visible) {
            exiting = false
            onShownChange(true)
            progress.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow))
        } else if (progress.value > 0f) {
            exiting = true
            progress.animateTo(0f, spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow))
            exiting = false
            onShownChange(false)
            onExitFinished()
        }
    }
    if (visible || exiting) {
        val slidePx = with(LocalDensity.current) { slideDistance.toPx() }
        Box(modifier = modifier) {
            Box(
                modifier = Modifier.graphicsLayer {
                    val p = progress.value
                    translationY = (1f - p) * slidePx
                    alpha = p.coerceIn(0f, 1f)
                    clip = true
                    shape = RectangleShape
                }
            ) {
                content()
            }
        }
    }
}
