package com.codepotro.borno.feature.ime.hardware

import android.view.KeyCharacterMap
import android.view.KeyEvent
import com.codepotro.borno.common.model.KeyboardLayoutDef

data class HardwareKeyInput(
    val keyCode: Int,
    val deviceId: Int,
    val repeatCount: Int,
    val isShiftPressed: Boolean,
    val isCtrlPressed: Boolean,
    val isAltPressed: Boolean,
    val isMetaPressed: Boolean,
    val isCapsLockOn: Boolean,
    val unicodeChar: Int,
    val unicodeCharNoCapsLock: Int = unicodeChar
) {
    companion object {
        fun fromKeyEvent(event: KeyEvent): HardwareKeyInput {
            val meta = event.metaState
            val metaNoCaps = meta and KeyEvent.META_CAPS_LOCK_ON.inv()
            return HardwareKeyInput(
                keyCode = event.keyCode,
                deviceId = event.deviceId,
                repeatCount = event.repeatCount,
                isShiftPressed = event.isShiftPressed,
                isCtrlPressed = event.isCtrlPressed,
                isAltPressed = event.isAltPressed,
                isMetaPressed = event.isMetaPressed,
                isCapsLockOn = event.isCapsLockOn,
                unicodeChar = event.getUnicodeChar(meta),
                unicodeCharNoCapsLock = event.getUnicodeChar(metaNoCaps)
            )
        }
    }
}

interface HardwareImeHost {
    val activeLayout: KeyboardLayoutDef
    val isComposing: Boolean
    val isTransliterationLayout: Boolean
    val isM17nLayout: Boolean

    // Physical / USB Keyboard settings (Preferences). Defaults keep the
    // pre-wiring behaviour for hosts that do not supply them.
    val isHardwareKeyboardEnabled: Boolean get() = true
    val hardwareLayoutSwitchShortcut: String get() = "ctrl_space"
    val hardwareBanglaDigits: Boolean get() = true
    val hardwareEnglishCompose: Boolean get() = true
    val hardwareCandidateSelection: Boolean get() = true
    val hardwareDoubleSpacePeriod: Boolean get() = true
    /** False when no suggestion UI is on screen (input view hidden or
     *  suggestions off): Tab/Enter/Alt+1-9 must not act on candidates
     *  the user cannot see. */
    val isHardwareCandidateUiVisible: Boolean get() = true
    /** True while translator/emoji-search/a panel owns input:
     *  hardware keys route to that surface, never the editor. */
    val isHardwareInputIsolated: Boolean get() = false
    /** Route one isolated key ("CHAR"/"SPACE"/"DELETE"/"ENTER",
     *  text for CHAR). True = consumed by the surface. */
    fun handleHardwareIsolatedKey(action: String, text: String): Boolean = false

    fun isPasswordOrNullInput(): Boolean
    fun isDirectCommitEditor(): Boolean
    /** Terminal / non-text (number, phone, datetime) editor: raw hardware
     *  keys must pass through untouched whatever the active layout is. */
    fun isRawPassthroughEditor(): Boolean
    fun isPrecededByDigit(): Boolean

    fun handleHardwareCharacter(text: String)
    /** [allowDoubleSpacePeriod] is true only for a fresh (non-repeat)
     *  Space press while the hardware double-space setting is on. */
    fun handleHardwareSpace(allowDoubleSpacePeriod: Boolean = false)
    fun handleHardwareBackspace(): Boolean
    fun finishComposing()
    fun switchLayoutNext()

    // Candidate selection (Tab / Arrows + Enter, Alt+1-9). Default: no
    // candidates, so the keys keep their normal app behaviour.
    fun hardwareCandidateCount(): Int = 0
    /** Move the highlighted candidate by [delta] (wrapping); false when
     *  there is nothing to highlight. */
    fun moveHardwareCandidateSelection(delta: Int): Boolean = false
    fun hasHardwareCandidateSelection(): Boolean = false
    /** Commit the highlighted candidate; false when none is highlighted. */
    fun commitHardwareCandidateSelection(): Boolean = false
    fun clearHardwareCandidateSelection() {}
    /** Commit candidate [index] directly; false when out of range. */
    fun selectHardwareCandidate(index: Int): Boolean = false
}

class HardwareKeyEventProcessor(
    private val host: HardwareImeHost
) {
    private val consumedKeys = HashSet<Int>()
    // Alt+Shift latch: pressing the other Shift/Alt while the combo is
    // still held must not switch layout a second time.
    private var altShiftLatched = false

    fun reset() {
        consumedKeys.clear()
        altShiftLatched = false
    }

    fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event == null) return false
        return onKeyDown(HardwareKeyInput.fromKeyEvent(event))
    }

    fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (event == null) return false
        return onKeyUp(HardwareKeyInput.fromKeyEvent(event))
    }

    fun onKeyDown(input: HardwareKeyInput): Boolean {
        if (input.deviceId == KeyCharacterMap.VIRTUAL_KEYBOARD) return false
        // Auto-repeat of a consumed candidate-commit key (Enter /
        // Alt+1-9 / Escape): the first press ended composing, so
        // repeats would fall through to the app as newline / Alt-digit
        // shortcut. Swallow repeats while the key stays held.
        if (input.repeatCount > 0 && input.keyCode in consumedKeys &&
            (input.keyCode == KeyEvent.KEYCODE_ENTER ||
                input.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                input.keyCode == KeyEvent.KEYCODE_ESCAPE ||
                (input.isAltPressed && candidateIndexForKey(input.keyCode) != null))
        ) {
            return true
        }
        // Physical Keyboard Support off: every hardware key goes to the
        // app untouched, exactly as if Kiebord were not routing it.
        if (!host.isHardwareKeyboardEnabled) return false

        val keyCode = input.keyCode

        if (isLayoutSwitchShortcut(input)) {
            val isAltShift = host.hardwareLayoutSwitchShortcut == "alt_shift"
            if (input.repeatCount == 0 && !(isAltShift && altShiftLatched)) {
                host.clearHardwareCandidateSelection()
                host.switchLayoutNext()
                if (isAltShift) altShiftLatched = true
            }
            consumedKeys.add(keyCode)
            return true
        }

        if (isModifierOrSystemKey(keyCode)) return false

        if (host.isPasswordOrNullInput()) return false

        if (host.isHardwareInputIsolated) {
            // Translator/emoji-search/panel open: hardware typing
            // must not land in the editor behind the surface.
            // Layout-switch shortcut above still works; modifier
            // combos pass through to the app.
            if (input.isCtrlPressed || input.isAltPressed || input.isMetaPressed) {
                return false
            }
            val action = when (keyCode) {
                KeyEvent.KEYCODE_DEL -> "DELETE" to ""
                KeyEvent.KEYCODE_SPACE -> "SPACE" to " "
                KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> "ENTER" to ""
                KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_TAB,
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> return false
                else -> {
                    val mapped = HardwareKeyMapper.mapKey(
                        layout = host.activeLayout,
                        input = input,
                        isTransliterationLayout = host.isTransliterationLayout,
                        isM17nLayout = host.isM17nLayout,
                        isPrecededByDigit = host.isPrecededByDigit(),
                        banglaDigits = host.hardwareBanglaDigits
                    ) ?: return true // swallow unmapped (BornoEasy Latin)
                    "CHAR" to mapped
                }
            }
            if (host.handleHardwareIsolatedKey(action.first, action.second)) {
                consumedKeys.add(keyCode)
                return true
            }
            return true // surface owns input; never fall through
        }

        val candidateSelectionActive = host.hardwareCandidateSelection &&
            host.isHardwareCandidateUiVisible &&
            host.isComposing && host.hardwareCandidateCount() > 0

        // Alt+1-9 picks a suggestion directly (before the generic
        // Alt-shortcut passthrough below).
        if (candidateSelectionActive && input.isAltPressed &&
            !input.isCtrlPressed && !input.isMetaPressed
        ) {
            val index = candidateIndexForKey(keyCode)
            if (index != null && host.selectHardwareCandidate(index)) {
                consumedKeys.add(keyCode)
                return true
            }
        }

        if (input.isCtrlPressed || input.isAltPressed || input.isMetaPressed) {
            if (host.isComposing) {
                host.clearHardwareCandidateSelection()
                host.finishComposing()
            }
            return false
        }

        when (keyCode) {
            KeyEvent.KEYCODE_ESCAPE -> {
                if (host.hardwareCandidateSelection &&
                    host.hasHardwareCandidateSelection()
                ) {
                    host.clearHardwareCandidateSelection()
                    consumedKeys.add(keyCode)
                    return true
                }
                if (host.isComposing) {
                    host.finishComposing()
                    consumedKeys.add(keyCode)
                    return true
                }
                return false
            }
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                if (candidateSelectionActive && host.commitHardwareCandidateSelection()) {
                    consumedKeys.add(keyCode)
                    return true
                }
                if (host.isComposing) {
                    host.clearHardwareCandidateSelection()
                    host.finishComposing()
                }
                return false
            }
            KeyEvent.KEYCODE_DEL -> {
                host.clearHardwareCandidateSelection()
                if (host.isComposing && host.handleHardwareBackspace()) {
                    consumedKeys.add(keyCode)
                    return true
                }
                return false
            }
            KeyEvent.KEYCODE_SPACE -> {
                // Shift+Space (when it is not the layout shortcut,
                // handled above) belongs to the app: selection extend
                // and editor key handling must not become a plain space.
                if (input.isShiftPressed) {
                    if (host.isComposing) {
                        host.clearHardwareCandidateSelection()
                        host.finishComposing()
                    }
                    return false
                }
                host.clearHardwareCandidateSelection()
                if (host.isComposing) {
                    host.handleHardwareSpace(
                        allowDoubleSpacePeriod = host.hardwareDoubleSpacePeriod &&
                            input.repeatCount == 0
                    )
                    consumedKeys.add(keyCode)
                    return true
                }
                // Not composing: only intercept Space when the hardware
                // double-space period is on, so a second quick Space can
                // become ". " / "। ". Terminal/direct-commit fields keep
                // the raw key event.
                if (host.hardwareDoubleSpacePeriod &&
                    !host.isRawPassthroughEditor() && !host.isDirectCommitEditor()
                ) {
                    host.handleHardwareSpace(allowDoubleSpacePeriod = input.repeatCount == 0)
                    consumedKeys.add(keyCode)
                    return true
                }
                return false
            }
            KeyEvent.KEYCODE_TAB -> {
                if (candidateSelectionActive &&
                    host.moveHardwareCandidateSelection(if (input.isShiftPressed) -1 else 1)
                ) {
                    consumedKeys.add(keyCode)
                    return true
                }
                if (host.isComposing) {
                    host.clearHardwareCandidateSelection()
                    host.finishComposing()
                }
                return false
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN -> {
                // Arrows only steer the candidate highlight once Tab has
                // activated it; otherwise they move the cursor as usual.
                if (candidateSelectionActive && host.hasHardwareCandidateSelection()) {
                    val delta = if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                        keyCode == KeyEvent.KEYCODE_DPAD_UP
                    ) -1 else 1
                    if (host.moveHardwareCandidateSelection(delta)) {
                        consumedKeys.add(keyCode)
                        return true
                    }
                }
                if (host.isComposing) {
                    host.clearHardwareCandidateSelection()
                    host.finishComposing()
                }
                return false
            }
            KeyEvent.KEYCODE_MOVE_HOME,
            KeyEvent.KEYCODE_MOVE_END,
            KeyEvent.KEYCODE_PAGE_UP,
            KeyEvent.KEYCODE_PAGE_DOWN,
            KeyEvent.KEYCODE_FORWARD_DEL -> {
                if (host.isComposing) {
                    host.clearHardwareCandidateSelection()
                    host.finishComposing()
                }
                return false
            }
        }

        // Terminal/number/phone fields: never layout-map hardware keys
        // (Bangla layout in Termux turned `ls` into transliteration).
        // URL/code/search direct-commit keeps the English-only bypass so
        // Bangla hardware typing still works there.
        if (host.isRawPassthroughEditor()) {
            return false
        }
        if (host.activeLayout.id == "en_qwerty" && host.isDirectCommitEditor()) {
            return false
        }

        // English Suggestions & Shortcuts off: English hardware typing
        // goes to the app raw — no composing word, no suggestions, no
        // personal-dictionary shortcut expansion.
        if (!host.hardwareEnglishCompose && host.activeLayout.language == "en") {
            if (host.isComposing) {
                host.clearHardwareCandidateSelection()
                host.finishComposing()
            }
            return false
        }

        val mapped = HardwareKeyMapper.mapKey(
            layout = host.activeLayout,
            input = input,
            isTransliterationLayout = host.isTransliterationLayout,
            isM17nLayout = host.isM17nLayout,
            isPrecededByDigit = host.isPrecededByDigit(),
            banglaDigits = host.hardwareBanglaDigits
        ) ?: run {
            // BornoEasy has no Latin keys: mapper returns null for
            // letters, which used to pass the raw Latin key event
            // to the app. Consume it instead.
            if (com.codepotro.borno.data.layout.PredefinedLayouts
                    .isBornoEasy(host.activeLayout.id) &&
                input.unicodeChar >= 0x20
            ) {
                consumedKeys.add(keyCode)
                return true
            }
            return false
        }

        host.clearHardwareCandidateSelection()
        host.handleHardwareCharacter(mapped)
        consumedKeys.add(keyCode)
        return true
    }

    private fun isLayoutSwitchShortcut(input: HardwareKeyInput): Boolean {
        if (input.keyCode == KeyEvent.KEYCODE_LANGUAGE_SWITCH ||
            input.keyCode == KeyEvent.KEYCODE_SWITCH_CHARSET
        ) {
            return true
        }
        return when (host.hardwareLayoutSwitchShortcut) {
            "shift_space" -> input.keyCode == KeyEvent.KEYCODE_SPACE &&
                input.isShiftPressed && !input.isCtrlPressed &&
                !input.isAltPressed && !input.isMetaPressed
            "alt_shift" ->
                ((input.keyCode == KeyEvent.KEYCODE_SHIFT_LEFT ||
                    input.keyCode == KeyEvent.KEYCODE_SHIFT_RIGHT) && input.isAltPressed) ||
                    ((input.keyCode == KeyEvent.KEYCODE_ALT_LEFT ||
                        input.keyCode == KeyEvent.KEYCODE_ALT_RIGHT) && input.isShiftPressed)
            "meta_space" -> input.keyCode == KeyEvent.KEYCODE_SPACE &&
                input.isMetaPressed && !input.isCtrlPressed && !input.isAltPressed
            // "ctrl_space" (default) and any unknown stored value.
            else -> input.keyCode == KeyEvent.KEYCODE_SPACE &&
                input.isCtrlPressed && !input.isAltPressed && !input.isMetaPressed
        }
    }

    private fun candidateIndexForKey(keyCode: Int): Int? = when (keyCode) {
        KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_NUMPAD_1 -> 0
        KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_NUMPAD_2 -> 1
        KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_NUMPAD_3 -> 2
        KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_NUMPAD_4 -> 3
        KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_NUMPAD_5 -> 4
        KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_NUMPAD_6 -> 5
        KeyEvent.KEYCODE_7, KeyEvent.KEYCODE_NUMPAD_7 -> 6
        KeyEvent.KEYCODE_8, KeyEvent.KEYCODE_NUMPAD_8 -> 7
        KeyEvent.KEYCODE_9, KeyEvent.KEYCODE_NUMPAD_9 -> 8
        else -> null
    }

    fun onKeyUp(input: HardwareKeyInput): Boolean {
        if (input.deviceId == KeyCharacterMap.VIRTUAL_KEYBOARD) return false
        if (input.keyCode == KeyEvent.KEYCODE_ALT_LEFT ||
            input.keyCode == KeyEvent.KEYCODE_ALT_RIGHT ||
            input.keyCode == KeyEvent.KEYCODE_SHIFT_LEFT ||
            input.keyCode == KeyEvent.KEYCODE_SHIFT_RIGHT
        ) {
            altShiftLatched = false
        }
        return consumedKeys.remove(input.keyCode)
    }

    private fun isModifierOrSystemKey(keyCode: Int): Boolean {
        return keyCode == KeyEvent.KEYCODE_SHIFT_LEFT ||
            keyCode == KeyEvent.KEYCODE_SHIFT_RIGHT ||
            keyCode == KeyEvent.KEYCODE_CTRL_LEFT ||
            keyCode == KeyEvent.KEYCODE_CTRL_RIGHT ||
            keyCode == KeyEvent.KEYCODE_ALT_LEFT ||
            keyCode == KeyEvent.KEYCODE_ALT_RIGHT ||
            keyCode == KeyEvent.KEYCODE_META_LEFT ||
            keyCode == KeyEvent.KEYCODE_META_RIGHT ||
            keyCode == KeyEvent.KEYCODE_CAPS_LOCK ||
            keyCode == KeyEvent.KEYCODE_NUM_LOCK ||
            keyCode == KeyEvent.KEYCODE_SCROLL_LOCK ||
            keyCode == KeyEvent.KEYCODE_FUNCTION ||
            keyCode == KeyEvent.KEYCODE_SYM ||
            keyCode == KeyEvent.KEYCODE_BACK ||
            keyCode == KeyEvent.KEYCODE_HOME ||
            keyCode == KeyEvent.KEYCODE_APP_SWITCH ||
            keyCode == KeyEvent.KEYCODE_POWER ||
            keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
            keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
            keyCode == KeyEvent.KEYCODE_VOLUME_MUTE ||
            keyCode == KeyEvent.KEYCODE_MENU ||
            keyCode == KeyEvent.KEYCODE_SEARCH ||
            (keyCode in KeyEvent.KEYCODE_F1..KeyEvent.KEYCODE_F12)
    }
}
