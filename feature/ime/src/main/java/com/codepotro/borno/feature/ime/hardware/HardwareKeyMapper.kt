package com.codepotro.borno.feature.ime.hardware

import android.view.KeyEvent
import com.codepotro.borno.common.model.KeyDef
import com.codepotro.borno.common.model.KeyType
import com.codepotro.borno.common.model.KeyboardLayoutDef
import com.codepotro.borno.common.model.ShiftState
import com.codepotro.borno.data.layout.PredefinedLayouts

object HardwareKeyMapper {

    private val ROW_0_KEYS = intArrayOf(
        KeyEvent.KEYCODE_Q, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_R,
        KeyEvent.KEYCODE_T, KeyEvent.KEYCODE_Y, KeyEvent.KEYCODE_U, KeyEvent.KEYCODE_I,
        KeyEvent.KEYCODE_O, KeyEvent.KEYCODE_P, KeyEvent.KEYCODE_LEFT_BRACKET, KeyEvent.KEYCODE_RIGHT_BRACKET
    )

    private val ROW_1_KEYS = intArrayOf(
        KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_F,
        KeyEvent.KEYCODE_G, KeyEvent.KEYCODE_H, KeyEvent.KEYCODE_J, KeyEvent.KEYCODE_K,
        KeyEvent.KEYCODE_L, KeyEvent.KEYCODE_SEMICOLON, KeyEvent.KEYCODE_APOSTROPHE
    )

    private val ROW_2_KEYS = intArrayOf(
        KeyEvent.KEYCODE_Z, KeyEvent.KEYCODE_X, KeyEvent.KEYCODE_C, KeyEvent.KEYCODE_V,
        KeyEvent.KEYCODE_B, KeyEvent.KEYCODE_N, KeyEvent.KEYCODE_M, KeyEvent.KEYCODE_COMMA,
        KeyEvent.KEYCODE_PERIOD, KeyEvent.KEYCODE_SLASH
    )

    private val NUMBER_ROW_KEYS = intArrayOf(
        KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_3, KeyEvent.KEYCODE_4,
        KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_7, KeyEvent.KEYCODE_8,
        KeyEvent.KEYCODE_9, KeyEvent.KEYCODE_0
    )

    private val NUMPAD_KEYS = intArrayOf(
        KeyEvent.KEYCODE_NUMPAD_1, KeyEvent.KEYCODE_NUMPAD_2, KeyEvent.KEYCODE_NUMPAD_3,
        KeyEvent.KEYCODE_NUMPAD_4, KeyEvent.KEYCODE_NUMPAD_5, KeyEvent.KEYCODE_NUMPAD_6,
        KeyEvent.KEYCODE_NUMPAD_7, KeyEvent.KEYCODE_NUMPAD_8, KeyEvent.KEYCODE_NUMPAD_9,
        KeyEvent.KEYCODE_NUMPAD_0
    )

    fun mapKey(
        layout: KeyboardLayoutDef,
        input: HardwareKeyInput,
        isTransliterationLayout: Boolean,
        isM17nLayout: Boolean,
        isPrecededByDigit: Boolean,
        banglaDigits: Boolean = true
    ): String? {
        if (isTransliterationLayout) {
            if (!isM17nLayout) {
                if (!input.isShiftPressed) {
                    resolveNumberKey(layout, input.keyCode, shifted = false, banglaDigits = banglaDigits)?.let { return it }
                    if (input.keyCode == KeyEvent.KEYCODE_PERIOD && !isPrecededByDigit) {
                        findSpaceRowPunctuation(layout, rightOfSpace = true)?.let { return it }
                    }
                }
            }
            return unicodeToString(input.unicodeCharNoCapsLock)
        }

        if (layout.id == "en_qwerty") {
            return unicodeToString(input.unicodeChar)
        }

        if (PredefinedLayouts.isBornoEasy(layout.id)) {
            if (!input.isShiftPressed) {
                resolveNumberKey(layout, input.keyCode, shifted = false, banglaDigits = banglaDigits)?.let { return it }
            }
            return null
        }

        val useCapsLock = layout.language != "bn" && layout.language != "ar"
        val effectiveShift = if (useCapsLock) {
            input.isShiftPressed xor input.isCapsLockOn
        } else {
            input.isShiftPressed
        }

        resolveNumberKey(layout, input.keyCode, shifted = input.isShiftPressed, banglaDigits = banglaDigits)?.let { return it }
        resolveFromLayoutRows(layout, input.keyCode, effectiveShift)?.let { return it }

        return unicodeToString(if (useCapsLock) input.unicodeChar else input.unicodeCharNoCapsLock)
    }

    private fun resolveNumberKey(
        layout: KeyboardLayoutDef,
        keyCode: Int,
        shifted: Boolean,
        banglaDigits: Boolean = true
    ): String? {
        // Bangla Digits off: Bangla layouts use the English number row
        // (0-9, and its shifted symbols) on number row / numpad.
        val numRow = if (!banglaDigits && layout.language == "bn") {
            PredefinedLayouts.NumberRowEn
        } else {
            layout.numberRow ?: PredefinedLayouts.createNumberRow(layout.language)
        }
        val topIdx = NUMBER_ROW_KEYS.indexOf(keyCode)
        if (topIdx in numRow.keys.indices) {
            val state = if (shifted) ShiftState.ONE_SHOT else ShiftState.UNSHIFTED
            return numRow.keys[topIdx].textToCommit(state)
        }
        val padIdx = NUMPAD_KEYS.indexOf(keyCode)
        if (padIdx in numRow.keys.indices) {
            return numRow.keys[padIdx].textToCommit(ShiftState.UNSHIFTED)
        }
        return null
    }

    private fun resolveFromLayoutRows(
        layout: KeyboardLayoutDef,
        keyCode: Int,
        shifted: Boolean
    ): String? {
        val state = if (shifted) ShiftState.ONE_SHOT else ShiftState.UNSHIFTED
        val charRows = layout.rows.map { row ->
            row.keys.filter { it.type == KeyType.CHARACTER }
        }

        val keyDef: KeyDef? = when {
            keyCode in ROW_0_KEYS -> charRows.getOrNull(0)?.getOrNull(ROW_0_KEYS.indexOf(keyCode))
            keyCode in ROW_1_KEYS -> charRows.getOrNull(1)?.getOrNull(ROW_1_KEYS.indexOf(keyCode))
            keyCode in ROW_2_KEYS -> charRows.getOrNull(2)?.getOrNull(ROW_2_KEYS.indexOf(keyCode))
            else -> null
        }
        if (keyDef != null) {
            return keyDef.textToCommit(state)
        }

        if (!shifted) {
            when (keyCode) {
                KeyEvent.KEYCODE_COMMA -> return findSpaceRowPunctuation(layout, rightOfSpace = false)
                KeyEvent.KEYCODE_PERIOD -> return findSpaceRowPunctuation(layout, rightOfSpace = true)
            }
        }
        return null
    }

    private fun findSpaceRowPunctuation(layout: KeyboardLayoutDef, rightOfSpace: Boolean): String? {
        val spaceRow = layout.rows.lastOrNull { row -> row.keys.any { it.type == KeyType.SPACE } } ?: return null
        val spaceIdx = spaceRow.keys.indexOfFirst { it.type == KeyType.SPACE }
        if (spaceIdx < 0) return null
        val key = if (rightOfSpace) {
            spaceRow.keys.drop(spaceIdx + 1).firstOrNull { it.type == KeyType.CHARACTER }
        } else {
            spaceRow.keys.take(spaceIdx).lastOrNull { it.type == KeyType.CHARACTER }
        }
        return key?.textToCommit(ShiftState.UNSHIFTED)?.takeIf { it.isNotEmpty() }
    }

    private fun unicodeToString(unicode: Int): String? {
        // Dead keys (US-International / European layouts): getUnicodeChar
        // returns KeyEvent.COMBINING_ACCENT (0x80000000) or'ed with the
        // accent. Passing that to Character.toChars threw
        // IllegalArgumentException and crashed the IME. Emit the
        // combining accent itself so the next typed letter composes.
        val codePoint = unicode and 0x7FFFFFFF
        if (codePoint < 0x20 || codePoint == 0x7F || codePoint > Character.MAX_CODE_POINT) return null
        return String(Character.toChars(codePoint))
    }
}
