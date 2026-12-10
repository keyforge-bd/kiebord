package com.codepotro.borno.feature.ime.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditHistoryTest {

    private fun op(deleted: String, inserted: String, context: String = "") =
        EditHistory.Op(deleted, inserted, context)

    @Test
    fun diffFindsInsertDeleteReplace() {
        assertEquals(op("", "hi", "say "), EditHistory.diff("say ", "say hi"))
        assertEquals(op("hi", "", "say "), EditHistory.diff("say hi", "say "))
        assertEquals(op("hi", "yo", "say "), EditHistory.diff("say hi!", "say yo!"))
        assertNull(EditHistory.diff("same", "same"))
    }

    @Test
    fun typingBurstCoalescesPerWord() {
        val h = EditHistory()
        h.record(op("", "h"))
        h.record(op("", "i"))
        h.record(op("", " "))
        h.record(op("", "y"))
        h.record(op("", "o"))
        assertEquals(2, h.undoDepth)
        assertEquals("yo", h.peekUndo()?.inserted)
        h.commitUndo()
        assertEquals("hi ", h.peekUndo()?.inserted)
    }

    @Test
    fun deleteBurstCoalesces() {
        val h = EditHistory()
        h.record(op("i", ""))
        h.record(op("h", ""))
        assertEquals(1, h.undoDepth)
        assertEquals("hi", h.peekUndo()?.deleted)
    }

    @Test
    fun multiStepUndoRedo() {
        val h = EditHistory()
        h.record(op("", "hello "))
        h.breakBurst()
        h.record(op("", "world"))
        h.breakBurst()
        h.record(op("world", ""))
        assertEquals(3, h.undoDepth)
        // Undo delete, undo insert, redo insert, redo delete.
        assertEquals("world", h.peekUndo()?.deleted); h.commitUndo()
        assertEquals("world", h.peekUndo()?.inserted); h.commitUndo()
        assertTrue(h.canRedo)
        assertEquals("world", h.peekRedo()?.inserted); h.commitRedo()
        assertEquals("world", h.peekRedo()?.deleted); h.commitRedo()
        assertFalse(h.canRedo)
    }

    @Test
    fun newEditClearsRedo() {
        val h = EditHistory()
        h.record(op("", "a"))
        h.commitUndo()
        assertTrue(h.canRedo)
        h.record(op("", "b"))
        assertFalse(h.canRedo)
    }

    @Test
    fun replaceDoesNotCoalesce() {
        val h = EditHistory()
        h.record(op("", "hello"))
        h.record(op("hello", "hallo"))
        assertEquals(2, h.undoDepth)
    }

    @Test
    fun capsHistorySize() {
        val h = EditHistory(maxOps = 3)
        repeat(5) {
            h.record(op("", "w$it"))
            h.breakBurst()
        }
        assertEquals(3, h.undoDepth)
        assertEquals("w4", h.peekUndo()?.inserted)
    }

    @Test
    fun hugePasteNotRecorded() {
        val h = EditHistory(maxChars = 10)
        assertFalse(h.record(op("", "x".repeat(50))))
        assertFalse(h.canUndo)
    }

    @Test
    fun discardStaleOps() {
        val h = EditHistory()
        h.record(op("", "a"))
        h.discardTopUndo()
        assertFalse(h.canUndo)
        assertFalse(h.canRedo)
    }
}
