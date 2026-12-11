package com.codepotro.borno.feature.ime.history

/**
 * Gboard-style multi-step undo/redo history for one editor session.
 *
 * An [Op] is one reversible edit at the cursor: [Op.deleted] is the text
 * the edit removed, [Op.inserted] is the text it put in its place.
 * Undo removes [Op.inserted] and puts [Op.deleted] back; redo does the
 * reverse. Pure logic, no Android types, so it is unit-testable; the
 * service captures ops by diffing editor snapshots around each edit and
 * applies them through the InputConnection.
 */
class EditHistory(
    private val maxOps: Int = 100,
    private val maxChars: Int = 100_000
) {
    data class Op(val deleted: String, val inserted: String, val contextBefore: String = "") {
        val isNoOp: Boolean get() = deleted == inserted
        val size: Int get() = deleted.length + inserted.length
    }

    private val undoStack = ArrayDeque<Op>()
    private val redoStack = ArrayDeque<Op>()

    // Coalescing only merges a continuous typing/deleting burst; any
    // undo/redo or non-burst edit breaks the burst.
    private var burstOpen = false

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val undoDepth: Int get() = undoStack.size
    val redoDepth: Int get() = redoStack.size

    fun clear() {
        undoStack.clear()
        redoStack.clear()
        burstOpen = false
    }

    /** Breaks typing-burst coalescing (cursor move, panel switch, …). */
    fun breakBurst() {
        burstOpen = false
    }

    /**
     * Records one edit. Returns true when the history changed.
     * Consecutive word-character inserts (and the trailing space that
     * ends the word) coalesce into one op, as do consecutive deletions,
     * so undo steps back word by word instead of letter by letter.
     */
    fun record(op: Op): Boolean {
        val deleted = op.deleted
        val inserted = op.inserted
        if (deleted == inserted) return false
        if (deleted.length + inserted.length > maxChars) {
            // One huge paste must not evict the whole history or be
            // replayed from memory; it simply is not undoable here.
            // It is still a real edit, so redo must not survive it.
            redoStack.clear()
            burstOpen = false
            return false
        }
        if (deleted.length > MAX_REPLACE_SIDE && inserted.length > MAX_REPLACE_SIDE) {
            // The service diffs a sliding snapshot window (1200 chars
            // before + 300 after the cursor). In a long document the
            // window shifts on every edit, so diff() reports a huge
            // both-sides "replace" for a one-character edit; replaying
            // that op corrupts text at the window boundary. A genuine
            // large replace loses undo here, but never corrupts.
            redoStack.clear()
            burstOpen = false
            return false
        }
        redoStack.clear()
        val prev = undoStack.lastOrNull()
        if (burstOpen && prev != null && canCoalesce(prev, op) &&
            prev.size + deleted.length + inserted.length <= maxChars
        ) {
            undoStack.removeLast()
            undoStack.addLast(
                Op(
                    deleted = deleted + prev.deleted,
                    inserted = prev.inserted + inserted,
                    // Inserts keep the first context; deletions must
                    // move left to the newest deletion's context, or
                    // undo's context check never matches (the text
                    // before the cursor no longer ends with the old
                    // context once more chars are deleted).
                    contextBefore = if (inserted.isNotEmpty()) prev.contextBefore
                    else op.contextBefore
                )
            )
        } else {
            undoStack.addLast(op)
        }
        burstOpen = isBurstEdit(deleted, inserted)
        trim()
        return true
    }

    private fun canCoalesce(prev: Op, op: Op): Boolean {
        val deleted = op.deleted
        val inserted = op.inserted
        // Typing burst: pure inserts, previous op also a pure insert
        // that has not been closed by a space yet. The new edit must
        // continue where the previous one ended: if the cursor was
        // tapped/trackpad-moved elsewhere between bursts (no
        // breakBurst on those paths), merging would make undo delete
        // pre-existing text at the new location.
        if (prev.deleted.isEmpty() && deleted.isEmpty() && inserted.isNotEmpty()) {
            if (prev.inserted.endsWith(' ') || prev.inserted.endsWith('\n')) return false
            val expected = (prev.contextBefore + prev.inserted).takeLast(CONTEXT_LEN)
            return op.contextBefore == expected ||
                // Context is truncated to CONTEXT_LEN; a long burst
                // insert still has to be the tail of the new context.
                op.contextBefore.endsWith(prev.inserted.takeLast(CONTEXT_LEN))
        }
        // Deleting burst: pure deletions, previous op also a pure
        // deletion that has not crossed a space yet, continuing at
        // the same cursor (new context + just-deleted text must end
        // with the previous context).
        if (prev.inserted.isEmpty() && inserted.isEmpty() && deleted.isNotEmpty()) {
            if (prev.deleted.startsWith(' ') || prev.deleted.startsWith('\n')) return false
            return (op.contextBefore + deleted).endsWith(prev.contextBefore) ||
                prev.contextBefore.endsWith(op.contextBefore + deleted)
        }
        return false
    }

    private fun isBurstEdit(deleted: String, inserted: String): Boolean {
        if (deleted.isEmpty() && inserted.isNotEmpty()) {
            // A space/newline closes the word; the next word is a new op.
            return inserted.none { it == ' ' || it == '\n' } ||
                (inserted.length == 1 && (inserted[0] == ' ' || inserted[0] == '\n'))
        }
        if (inserted.isEmpty() && deleted.isNotEmpty()) {
            return deleted.none { it == ' ' || it == '\n' } ||
                (deleted.length == 1 && (deleted[0] == ' ' || deleted[0] == '\n'))
        }
        return false
    }

    private fun trim() {
        var total = undoStack.sumOf { it.size } + redoStack.sumOf { it.size }
        while (undoStack.size > maxOps || (total > maxChars && undoStack.size > 1)) {
            total -= undoStack.removeFirst().size
        }
    }

    fun peekUndo(): Op? = undoStack.lastOrNull()
    fun peekRedo(): Op? = redoStack.lastOrNull()

    /** Moves the top undo op to the redo stack after it was applied. */
    fun commitUndo() {
        val op = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(op)
        burstOpen = false
    }

    fun commitRedo() {
        val op = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(op)
        burstOpen = false
    }

    /** Drops the top undo op without applying (stale cursor position). */
    fun discardTopUndo() {
        undoStack.removeLastOrNull()
        burstOpen = false
    }

    fun discardTopRedo() {
        redoStack.removeLastOrNull()
        burstOpen = false
    }

    companion object {
        internal const val CONTEXT_LEN = 20
        // Both sides of a replace larger than this is treated as a
        // sliding-window diff artifact, not a real edit (see record).
        internal const val MAX_REPLACE_SIDE = 300

        /**
         * Undo is valid only where the op actually happened: text
         * before the cursor must end with context + inserted (empty
         * context = edit at document start, so nothing may precede
         * the inserted text). Inserted-text-only matching deleted
         * the same word at a different place after raw/external
         * edits or an editor switch.
         */
        fun contextValidForUndo(op: Op, textBeforeCursor: String?): Boolean {
            val before = textBeforeCursor ?: return false
            if (op.contextBefore.isEmpty()) return before == op.inserted
            return before.endsWith(op.contextBefore + op.inserted)
        }

        fun contextValidForRedo(op: Op, textBeforeCursor: String?): Boolean {
            val before = textBeforeCursor ?: return false
            if (op.contextBefore.isEmpty()) return before == op.deleted
            return before.endsWith(op.contextBefore + op.deleted)
        }

        /**
         * Diffs two editor snapshots (text around the cursor, before and
         * after one edit) into an [Op] via common prefix/suffix.
         * Returns null when nothing changed.
         */
        fun diff(before: String, after: String): Op? {
            if (before == after) return null
            var prefix = 0
            val maxPrefix = minOf(before.length, after.length)
            while (prefix < maxPrefix && before[prefix] == after[prefix]) prefix++
            var suffix = 0
            val maxSuffix = minOf(before.length, after.length) - prefix
            while (suffix < maxSuffix &&
                before[before.length - 1 - suffix] == after[after.length - 1 - suffix]
            ) suffix++
            val deleted = before.substring(prefix, before.length - suffix)
            val inserted = after.substring(prefix, after.length - suffix)
            if (deleted == inserted) return null
            return Op(deleted, inserted, before.substring(0, prefix).takeLast(CONTEXT_LEN))
        }
    }
}
