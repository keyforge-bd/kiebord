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
        h.record(op("", "h", ""))
        h.record(op("", "i", "h"))
        h.record(op("", " ", "hi"))
        h.record(op("", "y", "hi "))
        h.record(op("", "o", "hi y"))
        assertEquals(2, h.undoDepth)
        assertEquals("yo", h.peekUndo()?.inserted)
        h.commitUndo()
        assertEquals("hi ", h.peekUndo()?.inserted)
    }

    @Test
    fun deleteBurstCoalesces() {
        val h = EditHistory()
        h.record(op("i", "", "say h"))
        h.record(op("h", "", "say "))
        assertEquals(1, h.undoDepth)
        assertEquals("hi", h.peekUndo()?.deleted)
        // Context must move left with the deletions or undo's
        // context check against "say " can never match.
        assertEquals("say ", h.peekUndo()?.contextBefore)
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
    fun burstDoesNotCoalesceAcrossCursorMove() {
        val h = EditHistory()
        h.record(op("", "a", "start "))
        // Cursor tapped elsewhere; context does not continue "a".
        h.record(op("", "b", "other "))
        assertEquals(2, h.undoDepth)
    }

    @Test
    fun hugeEditClearsRedo() {
        val h = EditHistory(maxChars = 10)
        h.record(op("", "a"))
        h.commitUndo()
        assertTrue(h.canRedo)
        assertFalse(h.record(op("", "x".repeat(50))))
        assertFalse(h.canRedo)
    }

    @Test
    fun slidingWindowGarbageOpNotRecorded() {
        // Long-document snapshot window shift: one typed char diffs
        // as a ~1200-char both-sides replace. Recording/replaying it
        // corrupts text; it must be dropped (and clear redo).
        val h = EditHistory()
        h.record(op("", "a"))
        h.commitUndo()
        val window = "abcdefghij".repeat(120)
        assertFalse(h.record(op(window, window.drop(1) + "x", "")))
        assertFalse(h.canUndo)
        assertFalse(h.canRedo)
    }

    @Test
    fun discardStaleOps() {
        val h = EditHistory()
        h.record(op("", "a"))
        h.discardTopUndo()
        assertFalse(h.canUndo)
        assertFalse(h.canRedo)
    }

    @Test
    fun undoContextMustMatchFullContext() {
        val op = EditHistory.Op(deleted = "old", inserted = "new", contextBefore = "say ")
        assertTrue(EditHistory.contextValidForUndo(op, "say new"))
        // Same inserted word, different place: not this op.
        assertFalse(EditHistory.contextValidForUndo(op, "other new"))
        assertFalse(EditHistory.contextValidForUndo(op, "new"))
        assertFalse(EditHistory.contextValidForUndo(op, null))
        assertTrue(EditHistory.contextValidForRedo(op, "say old"))
        assertFalse(EditHistory.contextValidForRedo(op, "other old"))
    }

    @Test
    fun undoAtDocumentStartRequiresNothingBefore() {
        val op = EditHistory.Op(deleted = "", inserted = "hi", contextBefore = "")
        assertTrue(EditHistory.contextValidForUndo(op, "hi"))
        assertFalse(EditHistory.contextValidForUndo(op, "xhi"))
        assertFalse(EditHistory.contextValidForUndo(op, ""))
    }
}
