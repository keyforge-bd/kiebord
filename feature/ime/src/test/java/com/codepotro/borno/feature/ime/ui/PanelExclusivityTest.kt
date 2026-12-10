package com.codepotro.borno.feature.ime.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Hardcore panel-sequence matrix (user, 2026-12-10): translator and
 * emoji search were open together, the translator stayed behind the
 * emoji panel, and emoji search stayed after tapping other tools.
 * Every open path in KeyboardRootView goes through
 * closeOtherSurfaces(), whose decision logic is tested here for
 * every opening surface against every possible currently-open set.
 */
class PanelExclusivityTest {

    @Test
    fun everyOpeningLeavesExactlyOneSurfaceOpen() {
        val all = KeyboardSurface.entries
        // All 2^7 currently-open combinations x every opening surface.
        for (mask in 0 until (1 shl all.size)) {
            val currentlyOpen = all.filterIndexed { i, _ -> mask and (1 shl i) != 0 }.toSet()
            for (opening in all) {
                assertEquals(
                    "opening $opening with $currentlyOpen open",
                    setOf(opening),
                    openSurfaceExclusively(opening, currentlyOpen)
                )
                assertEquals(
                    "closing for $opening with $currentlyOpen open",
                    currentlyOpen - opening,
                    surfacesToCloseOnOpen(opening, currentlyOpen)
                )
            }
        }
    }

    /** Apply a sequence of opens the way the UI does; return final open set. */
    private fun runSequence(vararg opens: KeyboardSurface): Set<KeyboardSurface> {
        var open = emptySet<KeyboardSurface>()
        for (opening in opens) {
            open = openSurfaceExclusively(opening, open)
            assertEquals("after opening $opening", setOf(opening), open)
        }
        return open
    }

    @Test
    fun translatorThenEmojiPanelThenSearchLeavesOnlySearch() {
        // The exact user screenshot sequence: translator open, tap
        // emoji, tap search inside the emoji panel.
        val end = runSequence(
            KeyboardSurface.TRANSLATOR,
            KeyboardSurface.EMOJI,
            KeyboardSurface.EMOJI_SEARCH
        )
        assertEquals(setOf(KeyboardSurface.EMOJI_SEARCH), end)
    }

    @Test
    fun searchThenAnyOtherSurfaceClosesSearch() {
        for (next in KeyboardSurface.entries) {
            if (next == KeyboardSurface.EMOJI_SEARCH) continue
            val end = runSequence(KeyboardSurface.EMOJI_SEARCH, next)
            assertEquals(setOf(next), end)
            assertTrue(KeyboardSurface.EMOJI_SEARCH !in end)
        }
    }

    @Test
    fun translatorThenAnyOtherSurfaceClosesTranslator() {
        for (next in KeyboardSurface.entries) {
            if (next == KeyboardSurface.TRANSLATOR) continue
            val end = runSequence(KeyboardSurface.TRANSLATOR, next)
            assertEquals(setOf(next), end)
            assertTrue(KeyboardSurface.TRANSLATOR !in end)
        }
    }

    @Test
    fun longMixedSequenceNeverStacks() {
        val end = runSequence(
            KeyboardSurface.TRANSLATOR,
            KeyboardSurface.CLIPBOARD,
            KeyboardSurface.TEXT_EDIT,
            KeyboardSurface.EMOJI,
            KeyboardSurface.EMOJI_SEARCH,
            KeyboardSurface.VOICE,
            KeyboardSurface.RESIZER,
            KeyboardSurface.TRANSLATOR,
            KeyboardSurface.EMOJI_SEARCH,
            KeyboardSurface.EMOJI
        )
        assertEquals(setOf(KeyboardSurface.EMOJI), end)
    }
}
