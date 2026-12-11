package com.codepotro.borno.feature.ime.hardware

import android.view.KeyCharacterMap
import android.view.KeyEvent
import com.codepotro.borno.common.model.KeyboardLayoutDef
import com.codepotro.borno.data.layout.PredefinedLayouts
import com.codepotro.borno.feature.ime.translit.BengaliBstiEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HardwareKeyEventProcessorTest {

    private class FakeHost(
        override var activeLayout: KeyboardLayoutDef = PredefinedLayouts.BengaliBorno,
        override var isTransliterationLayout: Boolean = true,
        override var isM17nLayout: Boolean = false
    ) : HardwareImeHost {
        override var isComposing: Boolean = false
        var passwordOrNull: Boolean = false
        var directCommit: Boolean = false
        var rawPassthrough: Boolean = false
        var precededByDigit: Boolean = false

        val typedChars = mutableListOf<String>()
        var spacesHandled = 0
        var lastSpaceAllowDouble = false
        var backspacesHandled = 0
        var finishComposingCalls = 0
        var switchLayoutCalls = 0

        override var isHardwareKeyboardEnabled: Boolean = true
        override var hardwareLayoutSwitchShortcut: String = "ctrl_space"
        override var hardwareBanglaDigits: Boolean = true
        override var hardwareEnglishCompose: Boolean = true
        override var hardwareCandidateSelection: Boolean = true
        override var hardwareDoubleSpacePeriod: Boolean = true
        override var isHardwareCandidateUiVisible: Boolean = true
        override var isHardwareInputIsolated: Boolean = false
        val isolatedKeys = mutableListOf<Pair<String, String>>()
        override fun handleHardwareIsolatedKey(action: String, text: String): Boolean {
            isolatedKeys.add(action to text)
            return true
        }

        var candidateCount = 0
        var candidateIndex = -1
        val selectedCandidates = mutableListOf<Int>()

        override fun hardwareCandidateCount(): Int = candidateCount
        override fun moveHardwareCandidateSelection(delta: Int): Boolean {
            if (candidateCount == 0) return false
            candidateIndex = if (candidateIndex < 0) {
                if (delta >= 0) 0 else candidateCount - 1
            } else {
                (candidateIndex + delta).mod(candidateCount)
            }
            return true
        }
        override fun hasHardwareCandidateSelection(): Boolean =
            candidateIndex in 0 until candidateCount
        override fun commitHardwareCandidateSelection(): Boolean {
            if (!hasHardwareCandidateSelection()) return false
            selectedCandidates.add(candidateIndex)
            candidateIndex = -1
            isComposing = false
            return true
        }
        override fun clearHardwareCandidateSelection() { candidateIndex = -1 }
        override fun selectHardwareCandidate(index: Int): Boolean {
            if (index !in 0 until candidateCount) return false
            selectedCandidates.add(index)
            candidateIndex = -1
            isComposing = false
            return true
        }

        override fun isPasswordOrNullInput(): Boolean = passwordOrNull
        override fun isDirectCommitEditor(): Boolean = directCommit
        override fun isRawPassthroughEditor(): Boolean = rawPassthrough
        override fun isPrecededByDigit(): Boolean = precededByDigit

        override fun handleHardwareCharacter(text: String) {
            typedChars.add(text)
            isComposing = true
        }

        override fun handleHardwareSpace(allowDoubleSpacePeriod: Boolean) {
            spacesHandled++
            lastSpaceAllowDouble = allowDoubleSpacePeriod
            isComposing = false
        }

        override fun handleHardwareBackspace(): Boolean {
            backspacesHandled++
            return true
        }

        override fun finishComposing() {
            finishComposingCalls++
            isComposing = false
        }

        override fun switchLayoutNext() {
            switchLayoutCalls++
        }
    }

    private fun key(
        keyCode: Int,
        char: Char = '\u0000',
        charNoCaps: Char = char,
        deviceId: Int = 3,
        repeatCount: Int = 0,
        shift: Boolean = false,
        ctrl: Boolean = false,
        alt: Boolean = false,
        meta: Boolean = false,
        capsLock: Boolean = false
    ) = HardwareKeyInput(
        keyCode = keyCode,
        deviceId = deviceId,
        repeatCount = repeatCount,
        isShiftPressed = shift,
        isCtrlPressed = ctrl,
        isAltPressed = alt,
        isMetaPressed = meta,
        isCapsLockOn = capsLock,
        unicodeChar = char.code,
        unicodeCharNoCapsLock = charNoCaps.code
    )

    @Test
    fun ignoresVirtualKeyboardAndPasswordFields() {
        val host = FakeHost()
        val processor = HardwareKeyEventProcessor(host)

        val virtualEvent = key(KeyEvent.KEYCODE_A, 'a', deviceId = KeyCharacterMap.VIRTUAL_KEYBOARD)
        assertFalse(processor.onKeyDown(virtualEvent))
        assertFalse(processor.onKeyUp(virtualEvent))

        host.passwordOrNull = true
        assertFalse(processor.onKeyDown(key(KeyEvent.KEYCODE_A, 'a')))
        assertTrue(host.typedChars.isEmpty())
    }

    @Test
    fun pairsConsumedKeyDownAndKeyUp() {
        val host = FakeHost()
        val processor = HardwareKeyEventProcessor(host)

        val ev = key(KeyEvent.KEYCODE_A, 'a')
        assertTrue(processor.onKeyDown(ev))
        assertTrue(processor.onKeyUp(ev))
        assertFalse(processor.onKeyUp(ev))
        assertEquals(listOf("a"), host.typedChars)
    }

    @Test
    fun ctrlSpaceAndLanguageKeySwitchLayout() {
        val host = FakeHost()
        val processor = HardwareKeyEventProcessor(host)

        val ctrlSpace = key(KeyEvent.KEYCODE_SPACE, ' ', ctrl = true)
        assertTrue(processor.onKeyDown(ctrlSpace))
        assertTrue(processor.onKeyUp(ctrlSpace))
        assertEquals(1, host.switchLayoutCalls)

        val langKey = key(KeyEvent.KEYCODE_LANGUAGE_SWITCH)
        assertTrue(processor.onKeyDown(langKey))
        assertTrue(processor.onKeyUp(langKey))
        assertEquals(2, host.switchLayoutCalls)
    }

    @Test
    fun appShortcutsFlushComposingAndPassThrough() {
        val host = FakeHost().apply { isComposing = true }
        val processor = HardwareKeyEventProcessor(host)

        assertFalse(processor.onKeyDown(key(KeyEvent.KEYCODE_C, 'c', ctrl = true)))
        assertEquals(1, host.finishComposingCalls)
        assertFalse(host.isComposing)
    }

    @Test
    fun nationalLayoutWorksWithBstiTraditionalReordering() {
        val host = FakeHost(
            activeLayout = PredefinedLayouts.BengaliNational,
            isTransliterationLayout = false
        )
        val processor = HardwareKeyEventProcessor(host)

        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_D, 'd')))
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_J, 'j')))
        assertEquals(listOf("ি", "ক"), host.typedChars)

        var buffer = ""
        for (ch in host.typedChars) {
            buffer += ch
            buffer = BengaliBstiEngine.applyBstiRules(buffer, ch.codePointAt(0), isTraditionalMode = true)
        }
        assertEquals("কি", buffer)
    }

    @Test
    fun banglaLayoutRawPassthroughEditorPassesThrough() {
        // Terminal/number field with Bangla layout active: hardware keys
        // must reach the app raw, not layout-mapped/transliterated.
        val host = FakeHost().apply { rawPassthrough = true; directCommit = true }
        val processor = HardwareKeyEventProcessor(host)

        assertFalse(processor.onKeyDown(key(KeyEvent.KEYCODE_L, 'l')))
        assertFalse(processor.onKeyDown(key(KeyEvent.KEYCODE_S, 's')))
        assertTrue(host.typedChars.isEmpty())
    }

    @Test
    fun englishDirectCommitPassesThrough() {
        val host = FakeHost(
            activeLayout = PredefinedLayouts.EnglishQwerty,
            isTransliterationLayout = false
        ).apply { directCommit = true }
        val processor = HardwareKeyEventProcessor(host)

        assertFalse(processor.onKeyDown(key(KeyEvent.KEYCODE_H, 'h')))
        assertTrue(host.typedChars.isEmpty())
    }

    @Test
    fun disabledSupportPassesEveryKeyThrough() {
        val host = FakeHost().apply { isHardwareKeyboardEnabled = false }
        val processor = HardwareKeyEventProcessor(host)
        assertFalse(processor.onKeyDown(key(KeyEvent.KEYCODE_A, 'a')))
        assertFalse(processor.onKeyDown(key(KeyEvent.KEYCODE_SPACE, ' ', ctrl = true)))
        assertTrue(host.typedChars.isEmpty())
        assertEquals(0, host.switchLayoutCalls)
    }

    @Test
    fun layoutSwitchShortcutFollowsSetting() {
        val host = FakeHost().apply { hardwareLayoutSwitchShortcut = "shift_space" }
        val processor = HardwareKeyEventProcessor(host)
        // Ctrl+Space no longer switches; it passes to the app.
        assertFalse(processor.onKeyDown(key(KeyEvent.KEYCODE_SPACE, ' ', ctrl = true)))
        assertEquals(0, host.switchLayoutCalls)
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_SPACE, ' ', shift = true)))
        assertEquals(1, host.switchLayoutCalls)

        host.hardwareLayoutSwitchShortcut = "meta_space"
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_SPACE, ' ', meta = true)))
        assertEquals(2, host.switchLayoutCalls)

        host.hardwareLayoutSwitchShortcut = "alt_shift"
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_SHIFT_LEFT, alt = true)))
        assertEquals(3, host.switchLayoutCalls)
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_ALT_LEFT, shift = true)))
        assertEquals(4, host.switchLayoutCalls)
        // Plain Shift alone still passes through.
        assertFalse(processor.onKeyDown(key(KeyEvent.KEYCODE_SHIFT_LEFT)))
    }

    @Test
    fun englishComposeOffPassesEnglishRaw() {
        val host = FakeHost(
            activeLayout = PredefinedLayouts.EnglishQwerty,
            isTransliterationLayout = false
        ).apply { hardwareEnglishCompose = false }
        val processor = HardwareKeyEventProcessor(host)
        assertFalse(processor.onKeyDown(key(KeyEvent.KEYCODE_H, 'h')))
        assertTrue(host.typedChars.isEmpty())

        host.hardwareEnglishCompose = true
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_H, 'h')))
        assertEquals(listOf("h"), host.typedChars)
    }

    @Test
    fun doubleSpacePeriodInterceptsSecondSpaceOnlyWhenOn() {
        val host = FakeHost()
        val processor = HardwareKeyEventProcessor(host)
        // Not composing: Space is intercepted so the second quick Space
        // can become a period/dari.
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_SPACE, ' ')))
        assertEquals(1, host.spacesHandled)
        assertTrue(host.lastSpaceAllowDouble)
        // Held Space (repeat) must not turn into a period.
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_SPACE, ' ', repeatCount = 3)))
        assertFalse(host.lastSpaceAllowDouble)

        host.hardwareDoubleSpacePeriod = false
        assertFalse(processor.onKeyDown(key(KeyEvent.KEYCODE_SPACE, ' ')))
        assertEquals(2, host.spacesHandled)
    }

    @Test
    fun candidateSelectionTabArrowsEnterAndAltDigits() {
        val host = FakeHost().apply {
            isComposing = true
            candidateCount = 3
        }
        val processor = HardwareKeyEventProcessor(host)

        // Alt+2 picks the second candidate directly.
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_2, '@', alt = true)))
        assertEquals(listOf(1), host.selectedCandidates)

        // Tab highlights, Right moves, Enter commits the highlight.
        host.isComposing = true
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_TAB)))
        assertEquals(0, host.candidateIndex)
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_DPAD_RIGHT)))
        assertEquals(1, host.candidateIndex)
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_ENTER)))
        assertEquals(listOf(1, 1), host.selectedCandidates)

        // Escape cancels the highlight without finishing composing.
        host.isComposing = true
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_TAB)))
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_ESCAPE)))
        assertEquals(-1, host.candidateIndex)
        assertTrue(host.isComposing)

        // Setting off: Tab/Alt+digit keep normal app behaviour.
        host.hardwareCandidateSelection = false
        assertFalse(processor.onKeyDown(key(KeyEvent.KEYCODE_TAB)))
        assertFalse(processor.onKeyDown(key(KeyEvent.KEYCODE_1, '!', alt = true)))
    }

    @Test
    fun candidateCommitRepeatDoesNotLeakToApp() {
        val host = FakeHost().apply {
            isComposing = true
            candidateCount = 3
        }
        val processor = HardwareKeyEventProcessor(host)
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_TAB)))
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_ENTER)))
        assertEquals(listOf(0), host.selectedCandidates)
        // Held Enter auto-repeat: swallowed, not a newline/send.
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_ENTER, repeatCount = 1)))
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_ENTER, repeatCount = 2)))
        assertEquals(listOf(0), host.selectedCandidates)
        // After key-up, Enter is the app's again.
        assertTrue(processor.onKeyUp(key(KeyEvent.KEYCODE_ENTER)))
        assertFalse(processor.onKeyDown(key(KeyEvent.KEYCODE_ENTER)))
    }

    @Test
    fun invisibleCandidatesDoNotSwallowKeys() {
        val host = FakeHost().apply {
            isComposing = true
            candidateCount = 3
            isHardwareCandidateUiVisible = false
        }
        val processor = HardwareKeyEventProcessor(host)
        assertFalse(processor.onKeyDown(key(KeyEvent.KEYCODE_TAB)))
        assertFalse(processor.onKeyDown(key(KeyEvent.KEYCODE_1, '!', alt = true)))
        assertTrue(host.selectedCandidates.isEmpty())
    }

    @Test
    fun shiftSpacePassesThroughToApp() {
        val host = FakeHost()
        val processor = HardwareKeyEventProcessor(host)
        assertFalse(processor.onKeyDown(key(KeyEvent.KEYCODE_SPACE, ' ', shift = true)))
        assertEquals(0, host.spacesHandled)
        // While composing, Shift+Space finishes composing, still raw.
        host.isComposing = true
        assertFalse(processor.onKeyDown(key(KeyEvent.KEYCODE_SPACE, ' ', shift = true)))
        assertEquals(1, host.finishComposingCalls)
        assertEquals(0, host.spacesHandled)
    }

    @Test
    fun altShiftRolloverSwitchesOnlyOnce() {
        val host = FakeHost().apply { hardwareLayoutSwitchShortcut = "alt_shift" }
        val processor = HardwareKeyEventProcessor(host)
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_SHIFT_LEFT, shift = true, alt = true)))
        assertEquals(1, host.switchLayoutCalls)
        // Other Shift pressed while combo still held: no second switch.
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_SHIFT_RIGHT, shift = true, alt = true)))
        assertEquals(1, host.switchLayoutCalls)
        // Release and press again: switches again.
        processor.onKeyUp(key(KeyEvent.KEYCODE_SHIFT_LEFT, alt = true))
        processor.onKeyUp(key(KeyEvent.KEYCODE_SHIFT_RIGHT, alt = true))
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_SHIFT_LEFT, shift = true, alt = true)))
        assertEquals(2, host.switchLayoutCalls)
    }

    @Test
    fun arrowsWithoutHighlightMoveCursor() {
        val host = FakeHost().apply {
            isComposing = true
            candidateCount = 3
        }
        val processor = HardwareKeyEventProcessor(host)
        assertFalse(processor.onKeyDown(key(KeyEvent.KEYCODE_DPAD_LEFT)))
        assertEquals(-1, host.candidateIndex)
    }

    @Test
    fun isolatedSurfaceRoutesHardwareKeysAwayFromEditor() {
        val host = FakeHost().apply { isHardwareInputIsolated = true }
        val processor = HardwareKeyEventProcessor(host)
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_A, 'a')))
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_SPACE, ' ')))
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_DEL)))
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_ENTER)))
        assertEquals(
            listOf("CHAR" to "a", "SPACE" to " ", "DELETE" to "", "ENTER" to ""),
            host.isolatedKeys
        )
        assertTrue(host.typedChars.isEmpty())
        assertEquals(0, host.spacesHandled)
        assertEquals(0, host.backspacesHandled)
        // Layout switch still works while isolated.
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_SPACE, ' ', ctrl = true)))
        assertEquals(1, host.switchLayoutCalls)
    }

    @Test
    fun bornoEasyHardwareLatinIsConsumedNotRaw() {
        val host = FakeHost(
            activeLayout = PredefinedLayouts.BengaliBornoEasy,
            isTransliterationLayout = false
        )
        val processor = HardwareKeyEventProcessor(host)
        // Letter keys map to null on BornoEasy; they must be
        // consumed, not passed raw to the app.
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_A, 'a')))
        assertTrue(processor.onKeyDown(key(KeyEvent.KEYCODE_Z, 'z')))
        assertTrue(host.typedChars.isEmpty())
    }
}
