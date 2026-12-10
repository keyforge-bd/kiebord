package com.codepotro.borno.feature.ime.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PillDismissTest {

    @Test
    fun `cross dismisses screenshot pill and copy pill both`() {
        val dismissed = mutableListOf<String>()
        dismissScreenshotAndCopyPills(
            dismissScreenshot = { dismissed += "screenshot" },
            clearQuickPaste = { dismissed += "copy" }
        )
        assertEquals(listOf("screenshot", "copy"), dismissed)
    }
}
