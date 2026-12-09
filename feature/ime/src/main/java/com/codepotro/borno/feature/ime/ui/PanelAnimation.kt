package com.codepotro.borno.feature.ime.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Simplest stable panel motion (v32): a tiny 6dp opaque slide, 140ms.
 * No fade (semi-transparent content ghosted over keys), no clip-reveal
 * (v31 hid content progressively = blank dark slab in user video),
 * no height/window resize (per-frame resize flashed teal). Content is
 * fully opaque from frame 1, final bounds from frame 1; only a small
 * graphicsLayer translation settles. Design/size unchanged.
 */
@Composable
fun PanelSlideIn(
    modifier: Modifier = Modifier,
    slideDistance: Dp = 6.dp,
    durationMillis: Int = 140,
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
                translationY = (1f - progress.value) * slidePx
                alpha = 1f
                clip = true
                shape = RectangleShape
            }
        ) { content() }
    }
}

@Composable
fun PanelAnimatedVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    slideDistance: Dp = 6.dp,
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
            progress.animateTo(1f, tween(140, easing = LinearOutSlowInEasing))
        } else if (progress.value > 0f) {
            exiting = true
            progress.animateTo(0f, tween(120, easing = LinearOutSlowInEasing))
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
                    translationY = (1f - progress.value) * slidePx
                    alpha = 1f
                    clip = true
                    shape = RectangleShape
                }
            ) { content() }
        }
    }
}
