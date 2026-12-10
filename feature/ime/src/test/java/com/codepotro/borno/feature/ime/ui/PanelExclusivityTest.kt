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
 *
 * Exception (user, 2026-12-10): translator + voice stay open
 * together — pressing the mic with the translator open must not
 * turn the translator off; dictation goes into the translator
 * source. Every other pair remains exclusive.
 */
class PanelExclusivityTest {

    /** Expected open set: opening alone, plus its compatible partner. */
    private fun expectedOpen(
        opening: KeyboardSurface,
        currentlyOpen: Set<KeyboardSurface>
    ): Set<KeyboardSurface> = when {
        opening == KeyboardSurface.VOICE &&
            KeyboardSurface.TRANSLATOR in currentlyOpen ->
            setOf(KeyboardSurface.TRANSLATOR, KeyboardSurface.VOICE)
        opening == KeyboardSurface.TRANSLATOR &&
            KeyboardSurface.VOICE in currentlyOpen ->
            setOf(KeyboardSurface.TRANSLATOR, KeyboardSurface.VOICE)
        else -> setOf(opening)
    }

    @Test
    fun everyOpeningLeavesExactlyOneSurfaceOpen() {
        val all = KeyboardSurface.entries
        // All 2^7 currently-open combinations x every opening surface.
        for (mask in 0 until (1 shl all.size)) {
            val currentlyOpen = all.filterIndexed { i, _ -> mask and (1 shl i) != 0 }.toSet()
            for (opening in all) {
                val expected = expectedOpen(opening, currentlyOpen)
                assertEquals(
                    "opening $opening with $currentlyOpen open",
                    expected,
                    openSurfaceExclusively(opening, currentlyOpen)
                )
                assertEquals(
                    "closing for $opening with $currentlyOpen open",
                    currentlyOpen - expected,
                    surfacesToCloseOnOpen(opening, currentlyOpen)
                )
            }
        }
    }

    /** Apply a sequence of opens the way the UI does; return final open set. */
    private fun runSequence(vararg opens: KeyboardSurface): Set<KeyboardSurface> {
        var open = emptySet<KeyboardSurface>()
        for (opening in opens) {
            val expected = expectedOpen(opening, open)
            open = openSurfaceExclusively(opening, open)
            assertEquals("after opening $opening", expected, open)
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
            // Voice is the one exception: translator stays open so
            // dictation can go into the translator source.
            if (next == KeyboardSurface.VOICE) continue
            val end = runSequence(KeyboardSurface.TRANSLATOR, next)
            assertEquals(setOf(next), end)
            assertTrue(KeyboardSurface.TRANSLATOR !in end)
        }
    }

    @Test
    fun translatorThenVoiceKeepsTranslatorOpen() {
        // Exact user report: translator open, press voice button,
        // translator turned off. It must stay open.
        val end = runSequence(KeyboardSurface.TRANSLATOR, KeyboardSurface.VOICE)
        assertEquals(
            setOf(KeyboardSurface.TRANSLATOR, KeyboardSurface.VOICE),
            end
        )
    }

    @Test
    fun voiceThenTranslatorKeepsBothOpen() {
        val end = runSequence(KeyboardSurface.VOICE, KeyboardSurface.TRANSLATOR)
        assertEquals(
            setOf(KeyboardSurface.TRANSLATOR, KeyboardSurface.VOICE),
            end
        )
    }

    @Test
    fun translatorAndVoiceThenEmojiClosesBoth() {
        // The pair is compatible only with each other: any third
        // surface still closes both, so nothing stacks.
        val end = runSequence(
            KeyboardSurface.TRANSLATOR,
            KeyboardSurface.VOICE,
            KeyboardSurface.EMOJI
        )
        assertEquals(setOf(KeyboardSurface.EMOJI), end)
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
