package com.codepotro.borno.feature.ime.ui

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class KeyboardBottomPaddingTest {

    @Test
    fun threeButtonNavBarDoesNotStackChinPadding() {
        // Infinix SMART 8 Pro: 48dp button nav + default 22dp chin was a
        // 70dp empty gap below the keys; now only 4dp above the nav buttons.
        assertEquals(52.dp, keyboardBottomPadding(navBarBottom = 48.dp, chinPadding = 22.dp))
        assertEquals(48.dp, keyboardBottomPadding(navBarBottom = 48.dp, chinPadding = 0.dp))
    }

    @Test
    fun gestureNavKeepsExistingPadding() {
        assertEquals(22.dp, keyboardBottomPadding(navBarBottom = 0.dp, chinPadding = 22.dp))
        assertEquals(38.dp, keyboardBottomPadding(navBarBottom = 16.dp, chinPadding = 22.dp))
        assertEquals(8.dp, keyboardBottomPadding(navBarBottom = 0.dp, chinPadding = 8.dp))
    }

    @Test
    fun neverNegative() {
        assertEquals(0.dp, keyboardBottomPadding(navBarBottom = 0.dp, chinPadding = (-10).dp))
    }
}
