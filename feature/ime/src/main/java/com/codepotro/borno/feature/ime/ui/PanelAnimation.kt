package com.codepotro.borno.feature.ime.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Animation OFF (v33, user direction after repeated device glitches):
 * instant opaque swap for every panel. No slide, no fade, no clip, no
 * height/window resize — content appears/disappears in one frame at its
 * final bounds, fully opaque, one panel at a time. Design/size unchanged.
 * slideDistance/durationMillis kept only so call sites stay untouched.
 */
@Composable
fun PanelSlideIn(
    modifier: Modifier = Modifier,
    slideDistance: Dp = 6.dp,
    durationMillis: Int = 140,
    content: @Composable () -> Unit
) {
    Box(modifier = modifier) { content() }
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
    // Instant swap: report shown/hidden and finish exit immediately so
    // callers (displayedPanel, tools/suggestions shown flags) update in
    // the same frame the panel disappears — never a blank/ghost frame.
    LaunchedEffect(visible) {
        onShownChange(visible)
        if (!visible) onExitFinished()
    }
    if (visible) {
        Box(modifier = modifier) { content() }
    }
}
