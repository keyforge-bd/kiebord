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

    fun isPasswordOrNullInput(): Boolean
    fun isDirectCommitEditor(): Boolean
    /** Terminal / non-text (number, phone, datetime) editor: raw hardware
     *  keys must pass through untouched whatever the active layout is. */
    fun isRawPassthroughEditor(): Boolean
    fun isPrecededByDigit(): Boolean

    fun handleHardwareCharacter(text: String)
    fun handleHardwareSpace()
    fun handleHardwareBackspace(): Boolean
    fun finishComposing()
    fun switchLayoutNext()
}

class HardwareKeyEventProcessor(
    private val host: HardwareImeHost
) {
    private val consumedKeys = HashSet<Int>()

    fun reset() {
        consumedKeys.clear()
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

        val keyCode = input.keyCode
        if (isModifierOrSystemKey(keyCode)) return false

        if (keyCode == KeyEvent.KEYCODE_LANGUAGE_SWITCH ||
            keyCode == KeyEvent.KEYCODE_SWITCH_CHARSET ||
            (keyCode == KeyEvent.KEYCODE_SPACE && input.isCtrlPressed && !input.isAltPressed && !input.isMetaPressed)
        ) {
            if (input.repeatCount == 0) {
                host.switchLayoutNext()
            }
            consumedKeys.add(keyCode)
            return true
        }

        if (host.isPasswordOrNullInput()) return false

        if (input.isCtrlPressed || input.isAltPressed || input.isMetaPressed) {
            if (host.isComposing) {
                host.finishComposing()
            }
            return false
        }

        when (keyCode) {
            KeyEvent.KEYCODE_ESCAPE -> {
                if (host.isComposing) {
                    host.finishComposing()
                    consumedKeys.add(keyCode)
                    return true
                }
                return false
            }
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                if (host.isComposing) {
                    host.finishComposing()
                }
                return false
            }
            KeyEvent.KEYCODE_DEL -> {
                if (host.isComposing && host.handleHardwareBackspace()) {
                    consumedKeys.add(keyCode)
                    return true
                }
                return false
            }
            KeyEvent.KEYCODE_SPACE -> {
                if (host.isComposing) {
                    host.handleHardwareSpace()
                    consumedKeys.add(keyCode)
                    return true
                }
                return false
            }
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_MOVE_HOME,
            KeyEvent.KEYCODE_MOVE_END,
            KeyEvent.KEYCODE_PAGE_UP,
            KeyEvent.KEYCODE_PAGE_DOWN,
            KeyEvent.KEYCODE_FORWARD_DEL,
            KeyEvent.KEYCODE_TAB -> {
                if (host.isComposing) {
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

        val mapped = HardwareKeyMapper.mapKey(
            layout = host.activeLayout,
            input = input,
            isTransliterationLayout = host.isTransliterationLayout,
            isM17nLayout = host.isM17nLayout,
            isPrecededByDigit = host.isPrecededByDigit()
        ) ?: return false

        host.handleHardwareCharacter(mapped)
        consumedKeys.add(keyCode)
        return true
    }

    fun onKeyUp(input: HardwareKeyInput): Boolean {
        if (input.deviceId == KeyCharacterMap.VIRTUAL_KEYBOARD) return false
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
