package com.codepotro.borno.feature.ime.ui

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Grammar panel behaviour (user 2026-12-12, device reports):
 * 1. ABC: Grammar opens panel-only — keys do NOT open directly;
 *    keys appear below the panel only after ABC tap, hide on
 *    the next ABC tap while the panel stays.
 * 2. Keys work: keys below the panel edit the panel text
 *    (append / transliterated run / backspace / word delete),
 *    never the editor behind it.
 * Cursor visibility is covered by scripts/test-grammar-panel.py
 * (explicit blinking cursor bar in the empty field).
 */
class GrammarPanelBehaviorTest {

    @Before fun setUp() = GrammarSession.clear()
    @After fun tearDown() = GrammarSession.clear()

    @Test
    fun grammarOpensPanelOnlyKeysNotDirect() {
        // Just opened: ABC not pressed yet.
        assertFalse(grammarKeysVisible(grammarOpen = true, abcPressed = false))
        assertTrue(grammarPanelOnly(grammarOpen = true, abcPressed = false))
    }

    @Test
    fun abcTapShowsKeysBelowPanel() {
        assertTrue(grammarKeysVisible(grammarOpen = true, abcPressed = true))
        assertFalse(grammarPanelOnly(grammarOpen = true, abcPressed = true))
    }

    @Test
    fun abcTapAgainHidesKeysPanelStays() {
        var abc = false
        abc = !abc // ABC tap: keys show
        assertTrue(grammarKeysVisible(true, abc))
        abc = !abc // ABC tap again: keys hide, panel still open
        assertFalse(grammarKeysVisible(true, abc))
        assertTrue(grammarPanelOnly(true, abc))
    }

    @Test
    fun closedGrammarNeverShowsGrammarKeys() {
        assertFalse(grammarKeysVisible(grammarOpen = false, abcPressed = true))
        assertFalse(grammarPanelOnly(grammarOpen = false, abcPressed = true))
        assertFalse(grammarKeysVisible(grammarOpen = false, abcPressed = false))
    }

    @Test
    fun keysAppendIntoPanelText() {
        GrammarSession.save("", null, "", "", baseText = "")
        var text = GrammarSession.appendKey("w") { it }
        GrammarSession.save(text, null, "", "", keepRawSuffix = true)
        text = GrammarSession.appendKey("h") { it }
        GrammarSession.save(text, null, "", "", keepRawSuffix = true)
        text = GrammarSession.appendKey("a") { it }
        assertEquals("wha", text)
    }

    @Test
    fun phoneticRunTransliteratesAsWhole() {
        GrammarSession.save("", null, "", "", baseText = "")
        val table = mapOf("a" to "আ", "am" to "আম", "ami" to "আমি")
        var text = ""
        for (raw in listOf("a", "m", "i")) {
            text = GrammarSession.appendKey(raw) { table[it] ?: it }
            GrammarSession.save(text, null, "", "", keepRawSuffix = true)
        }
        assertEquals("আমি", text)
        // Backspace drops one raw keystroke, run re-transliterates.
        text = GrammarSession.deleteKey { table[it] ?: it }
        assertEquals("আম", text)
    }

    @Test
    fun backspaceAndWordDeleteEditPanelText() {
        GrammarSession.save("hello world", null, "", "", baseText = "hello world")
        assertEquals("hello worl", GrammarSession.deleteKey { it })
        GrammarSession.save("hello world", null, "", "", baseText = "hello world")
        assertEquals("hello ", GrammarSession.deleteWord())
    }

    @Test
    fun backspaceCutsSourceResultStays() {
        // Checked text with a result; backspace cuts the SOURCE
        // one char and the result is preserved (Apply is gated
        // by resultFor mismatch in the panel, not by wiping).
        GrammarSession.save(
            "whot ar yuo", "What are you", "On-device", "Checked",
            baseText = "whot ar yuo", resultFor = "whot ar yuo"
        )
        val updated = GrammarSession.deleteKey { it }
        assertEquals("whot ar yu", updated)
        GrammarSession.save(
            updated, GrammarSession.result, GrammarSession.provider,
            GrammarSession.status, baseText = "whot ar yuo",
            keepRawSuffix = true
        )
        assertEquals("whot ar yu", GrammarSession.text)
        assertEquals("What are you", GrammarSession.result)
        assertEquals("whot ar yuo", GrammarSession.resultFor)
    }

    @Test
    fun directAppendSpaceAndEnter() {
        GrammarSession.save("hi", null, "", "", baseText = "hi")
        assertEquals("hi ", GrammarSession.appendDirect(" "))
        GrammarSession.save("hi ", null, "", "", baseText = "hi")
        assertEquals("hi \n", GrammarSession.appendDirect("\n"))
    }
}
