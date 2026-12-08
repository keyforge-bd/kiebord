package com.codepotro.borno.feature.ime.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shared panel enter animation, matching the translator panel standard
 * (slide-up + fade, FastOutSlowInEasing) and ANIMATION_GUIDELINE.md
 * (panel 220-300ms, ease-out in). Used by surfaces that appear inside
 * the keyboard (tools drawer, expanded suggestions, emoji search/row,
 * screenshot pill) so every panel opens with the same flow.
 * Pure graphicsLayer transform: no layout change, no input blocking.
 */
@Composable
fun PanelSlideIn(
    modifier: Modifier = Modifier,
    slideDistance: Dp = 28.dp,
    durationMillis: Int = 240,
    content: @Composable () -> Unit
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMillis, easing = FastOutSlowInEasing))
    }
    val slidePx = with(LocalDensity.current) { slideDistance.toPx() }
    Box(
        modifier = modifier.graphicsLayer {
            // Opaque slide only: alpha fade over the keys made panels look
            // semi-transparent/ghosted during the transition.
            translationY = (1f - progress.value) * slidePx
        }
    ) {
        content()
    }
}
