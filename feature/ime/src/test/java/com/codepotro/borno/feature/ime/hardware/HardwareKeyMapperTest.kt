package com.codepotro.borno.feature.ime.hardware

import android.view.KeyEvent
import com.codepotro.borno.data.layout.PredefinedLayouts
import org.junit.Assert.assertEquals
import org.junit.Test

class HardwareKeyMapperTest {

    private fun input(
        keyCode: Int,
        char: Char = '\u0000',
        charNoCaps: Char = char,
        shift: Boolean = false,
        capsLock: Boolean = false
    ) = HardwareKeyInput(
        keyCode = keyCode,
        deviceId = 3,
        repeatCount = 0,
        isShiftPressed = shift,
        isCtrlPressed = false,
        isAltPressed = false,
        isMetaPressed = false,
        isCapsLockOn = capsLock,
        unicodeChar = char.code,
        unicodeCharNoCapsLock = charNoCaps.code
    )

    @Test
    fun nationalLayoutMapsQwertyRowsAndPunctuation() {
        val layout = PredefinedLayouts.BengaliNational
        assertEquals("ক", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_J, 'j'), false, false, false))
        assertEquals("খ", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_J, 'J', shift = true), false, false, false))
        assertEquals("া", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_F, 'f'), false, false, false))
        assertEquals("অ", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_F, 'F', shift = true), false, false, false))
        assertEquals("৪", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_4, '4'), false, false, false))
        assertEquals("৳", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_4, '$', shift = true), false, false, false))
        assertEquals("।", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_PERIOD, '.'), false, false, false))
        assertEquals(",", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_COMMA, ','), false, false, false))
        assertEquals("/", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_SLASH, '/'), false, false, false))
    }

    @Test
    fun probhatLayoutMapsTwelveKeyTopRowAndBottomPunctuation() {
        val layout = PredefinedLayouts.BengaliProbhat
        assertEquals("দ", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_Q, 'q'), false, false, false))
        assertEquals("ধ", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_Q, 'Q', shift = true), false, false, false))
        assertEquals("ে", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_LEFT_BRACKET, '['), false, false, false))
        assertEquals("ৈ", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_LEFT_BRACKET, '{', shift = true), false, false, false))
        assertEquals("ো", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_RIGHT_BRACKET, ']'), false, false, false))
        assertEquals("ৌ", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_RIGHT_BRACKET, '}', shift = true), false, false, false))
        assertEquals("ৃ", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_COMMA, ','), false, false, false))
        assertEquals("্", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_PERIOD, '.'), false, false, false))
    }

    @Test
    fun phoneticLayoutUsesAsciiCharsBanglaDigitsAndDari() {
        val layout = PredefinedLayouts.BengaliBorno
        assertEquals("a", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_A, 'A', 'a', capsLock = true), true, false, false))
        assertEquals("T", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_T, 'T', 'T', shift = true), true, false, false))
        assertEquals("৫", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_5, '5'), true, false, false))
        assertEquals("।", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_PERIOD, '.'), true, false, false))
        assertEquals(".", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_PERIOD, '.'), true, false, true))
    }

    @Test
    fun englishQwertyUsesUnicodeDirectly() {
        val layout = PredefinedLayouts.EnglishQwerty
        assertEquals("h", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_H, 'h'), false, false, false))
        assertEquals("H", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_H, 'H', shift = true), false, false, false))
        assertEquals(";", HardwareKeyMapper.mapKey(layout, input(KeyEvent.KEYCODE_SEMICOLON, ';'), false, false, false))
    }

    @Test
    fun banglaDigitsOffTypesEnglishDigitsOnBanglaLayouts() {
        val national = PredefinedLayouts.BengaliNational
        assertEquals("৪", HardwareKeyMapper.mapKey(national, input(KeyEvent.KEYCODE_4, '4'), false, false, false, banglaDigits = true))
        assertEquals("4", HardwareKeyMapper.mapKey(national, input(KeyEvent.KEYCODE_4, '4'), false, false, false, banglaDigits = false))
        assertEquals("0", HardwareKeyMapper.mapKey(national, input(KeyEvent.KEYCODE_NUMPAD_0, '0'), false, false, false, banglaDigits = false))

        val phonetic = PredefinedLayouts.BengaliBorno
        assertEquals("৫", HardwareKeyMapper.mapKey(phonetic, input(KeyEvent.KEYCODE_5, '5'), true, false, false, banglaDigits = true))
        assertEquals("5", HardwareKeyMapper.mapKey(phonetic, input(KeyEvent.KEYCODE_5, '5'), true, false, false, banglaDigits = false))
    }

    @Test
    fun deadKeyCombiningAccentDoesNotCrash() {
        // KeyEvent.COMBINING_ACCENT (0x80000000) or acute accent U+0301.
        val dead = HardwareKeyInput(
            keyCode = KeyEvent.KEYCODE_APOSTROPHE, deviceId = 3, repeatCount = 0,
            isShiftPressed = false, isCtrlPressed = false, isAltPressed = false,
            isMetaPressed = false, isCapsLockOn = false,
            unicodeChar = 0x80000000.toInt() or 0x0301,
            unicodeCharNoCapsLock = 0x80000000.toInt() or 0x0301
        )
        assertEquals("\u0301", HardwareKeyMapper.mapKey(PredefinedLayouts.EnglishQwerty, dead, false, false, false))
    }
}
