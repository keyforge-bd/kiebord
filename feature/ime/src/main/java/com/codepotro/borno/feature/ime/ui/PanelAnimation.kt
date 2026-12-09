package com.codepotro.borno.feature.ime.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
 * bounds: slide-up 12dp + fade, 200ms ease-out (LinearOutSlowIn).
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
        progress.animateTo(1f, tween(durationMillis, easing = LinearOutSlowInEasing))
    }
    val slidePx = with(LocalDensity.current) { slideDistance.toPx() }
    Box(modifier = modifier) {
        Box(
            modifier = Modifier.graphicsLayer {
                val p = progress.value
                translationY = (1f - p) * slidePx
                alpha = 0.15f + 0.85f * p
                clip = true
                shape = RectangleShape
            }
        ) {
            content()
        }
    }
}
