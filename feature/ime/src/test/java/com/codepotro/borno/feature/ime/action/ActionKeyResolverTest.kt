package com.codepotro.borno.feature.ime.action

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.codepotro.borno.common.model.ShiftState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionKeyResolverTest {

    @Test
    fun testNullEditorInfoDefaultsToEnter() {
        val visual = ActionKeyResolver.resolve(null, ShiftState.UNSHIFTED)
        assertEquals(ActionKeyType.ENTER, visual.type)
        assertFalse(visual.isAction)
        assertFalse(visual.isAccentStyle)
    }

    @Test
    fun testSearchAction() {
        val info = EditorInfo().apply {
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            inputType = InputType.TYPE_CLASS_TEXT
        }
        val visual = ActionKeyResolver.resolve(info, ShiftState.UNSHIFTED)
        assertEquals(ActionKeyType.SEARCH, visual.type)
        assertTrue(visual.isAction)
        assertTrue(visual.isAccentStyle)
        assertEquals(EditorInfo.IME_ACTION_SEARCH, visual.actionId)
    }

    @Test
    fun testSendAction() {
        val info = EditorInfo().apply {
            imeOptions = EditorInfo.IME_ACTION_SEND
            inputType = InputType.TYPE_CLASS_TEXT
        }
        val visual = ActionKeyResolver.resolve(info, ShiftState.UNSHIFTED)
        assertEquals(ActionKeyType.SEND, visual.type)
        assertTrue(visual.isAction)
        assertTrue(visual.isAccentStyle)
        assertEquals(EditorInfo.IME_ACTION_SEND, visual.actionId)
    }

    @Test
    fun testFacebookCommentBoxMultilineWithNoEnterAction() {
        // Facebook comment box or multiline edit texts typically set IME_FLAG_NO_ENTER_ACTION
        // and TYPE_TEXT_FLAG_MULTI_LINE so Enter creates a newline
        val info = EditorInfo().apply {
            imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_ENTER_ACTION
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }
        val visual = ActionKeyResolver.resolve(info, ShiftState.UNSHIFTED)
        assertEquals(ActionKeyType.ENTER, visual.type)
        assertFalse(visual.isAction)
        assertFalse(visual.isAccentStyle)
    }

    @Test
    fun testMultilineFieldUnspecifiedActionDefaultsToEnter() {
        val info = EditorInfo().apply {
            imeOptions = EditorInfo.IME_ACTION_UNSPECIFIED
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }
        val visual = ActionKeyResolver.resolve(info, ShiftState.UNSHIFTED)
        assertEquals(ActionKeyType.ENTER, visual.type)
        assertFalse(visual.isAction)
        assertFalse(visual.isAccentStyle)
    }

    @Test
    fun testShiftEnterOverridesActionToNewline() {
        val info = EditorInfo().apply {
            imeOptions = EditorInfo.IME_ACTION_SEND
            inputType = InputType.TYPE_CLASS_TEXT
        }
        // Manual Shift+Enter still overrides Send to newline...
        val visual = ActionKeyResolver.resolve(info, ShiftState.ONE_SHOT, manualShiftOneShot = true)
        assertEquals(ActionKeyType.ENTER, visual.type)
        assertFalse(visual.isAction)
        assertFalse(visual.isAccentStyle)
        // ...but auto-capitalization ONE_SHOT and Caps Lock must not:
        // they made Send unreachable after "Hello. " / with Caps Lock on.
        val autoCap = ActionKeyResolver.resolve(info, ShiftState.ONE_SHOT)
        assertEquals(ActionKeyType.SEND, autoCap.type)
        val caps = ActionKeyResolver.resolve(info, ShiftState.CAPS_LOCK, manualShiftOneShot = true)
        assertEquals(ActionKeyType.SEND, caps.type)
    }

    @Test
    fun testNextAndDoneActions() {
        val nextInfo = EditorInfo().apply {
            imeOptions = EditorInfo.IME_ACTION_NEXT
            inputType = InputType.TYPE_CLASS_TEXT
        }
        val nextVisual = ActionKeyResolver.resolve(nextInfo, ShiftState.UNSHIFTED)
        assertEquals(ActionKeyType.NEXT, nextVisual.type)
        assertTrue(nextVisual.isAction)
        assertTrue(nextVisual.isAccentStyle)

        val doneInfo = EditorInfo().apply {
            imeOptions = EditorInfo.IME_ACTION_DONE
            inputType = InputType.TYPE_CLASS_TEXT
        }
        val doneVisual = ActionKeyResolver.resolve(doneInfo, ShiftState.UNSHIFTED)
        assertEquals(ActionKeyType.DONE, doneVisual.type)
        assertTrue(doneVisual.isAction)
        assertTrue(doneVisual.isAccentStyle)
    }

    @Test
    fun testCustomActionLabel() {
        val info = EditorInfo().apply {
            imeOptions = EditorInfo.IME_ACTION_DONE
            actionLabel = "Post"
            actionId = 99
            inputType = InputType.TYPE_CLASS_TEXT
        }
        val visual = ActionKeyResolver.resolve(info, ShiftState.UNSHIFTED)
        assertEquals(ActionKeyType.CUSTOM_LABEL, visual.type)
        assertEquals("Post", visual.customLabel)
        assertEquals(99, visual.actionId)
        assertTrue(visual.isAction)
        assertTrue(visual.isAccentStyle)
    }

    @Test
    fun testStandardImeOptionsPrioritizedOverActionLabel() {
        val searchInfo = EditorInfo().apply {
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            actionLabel = "搜索"
            inputType = InputType.TYPE_CLASS_TEXT
        }
        val searchVisual = ActionKeyResolver.resolve(searchInfo, ShiftState.UNSHIFTED)
        assertEquals(ActionKeyType.SEARCH, searchVisual.type)
        assertNull(searchVisual.customLabel)
        assertEquals(EditorInfo.IME_ACTION_SEARCH, searchVisual.actionId)

        val sendInfo = EditorInfo().apply {
            imeOptions = EditorInfo.IME_ACTION_SEND
            actionLabel = "发送"
            inputType = InputType.TYPE_CLASS_TEXT
        }
        val sendVisual = ActionKeyResolver.resolve(sendInfo, ShiftState.UNSHIFTED)
        assertEquals(ActionKeyType.SEND, sendVisual.type)
        assertNull(sendVisual.customLabel)
        assertEquals(EditorInfo.IME_ACTION_SEND, sendVisual.actionId)

        val nextInfo = EditorInfo().apply {
            imeOptions = EditorInfo.IME_ACTION_NEXT
            actionLabel = "Continue"
            inputType = InputType.TYPE_CLASS_TEXT
        }
        val nextVisual = ActionKeyResolver.resolve(nextInfo, ShiftState.UNSHIFTED)
        assertEquals(ActionKeyType.NEXT, nextVisual.type)
        assertNull(nextVisual.customLabel)
        assertEquals(EditorInfo.IME_ACTION_NEXT, nextVisual.actionId)
    }

    @Test
    fun testCustomActionLabelWithoutStandardAction() {
        val info = EditorInfo().apply {
            imeOptions = EditorInfo.IME_ACTION_UNSPECIFIED
            actionLabel = "Post"
            inputType = InputType.TYPE_CLASS_TEXT
        }
        val visual = ActionKeyResolver.resolve(info, ShiftState.UNSHIFTED)
        assertEquals(ActionKeyType.CUSTOM_LABEL, visual.type)
        assertEquals("Post", visual.customLabel)
        assertEquals(EditorInfo.IME_ACTION_UNSPECIFIED, visual.actionId)
        assertTrue(visual.isAction)
        assertTrue(visual.isAccentStyle)
    }
}

