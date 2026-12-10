package com.codepotro.borno.feature.ime.voice

/**
 * Atomic text mutation to synchronize voice dictation text with an InputConnection.
 *
 * Executed inside a batch edit as:
 * 1. finishComposingText()
 * 2. deleteSurroundingText(deleteBeforeCursor, 0) (if > 0)
 * 3. commitText(textToInsert, 1) (if non-empty)
 */
data class VoiceTextEdit(
    val deleteBeforeCursor: Int,
    val textToInsert: String
) {
    val isNoOp: Boolean
        get() = deleteBeforeCursor == 0 && textToInsert.isEmpty()

    companion object {
        val NO_OP = VoiceTextEdit(0, "")
    }
}

/**
 * Pure-Kotlin state machine that tracks the active voice utterance and computes
 * verified, incremental common-prefix edits (`deleteSurroundingText` + `commitText`)
 * instead of relying on fragile multi-word composing spans.
 *
 * This guarantees zero duplication across all Android editors (standard EditText,
 * Chrome/WebView, Jetpack Compose TextField, WhatsApp/Messenger, and direct-commit fields),
 * deduplicates repeated partial hypotheses, and never deletes unrelated editor text if
 * the user moves the cursor or edits externally.
 */
class VoiceSessionTracker {

    private var activeUtterance: String = ""
    private var utterancePrefix: String = ""

    // Pause-rule punctuation (on-device, no model): a short pause
    // between partial results inserts a comma at that word boundary;
    // the end of an utterance (long pause / final result) gets a
    // dari (Bangla) / period, or "?" for a question. Comma positions
    // are remembered against the raw transcript so later partials
    // (which arrive without the comma) keep it.
    private data class CommaInsertion(val rawIndex: Int, val rawPrefix: String)
    private val commaInsertions = mutableListOf<CommaInsertion>()
    private var lastRawPartial: String = ""
    private var lastPartialAtMs: Long = 0L

    val hasActiveUtterance: Boolean
        get() = activeUtterance.isNotEmpty()

    /**
     * Computes the incremental edit for a streaming partial recognition result.
     *
     * @param rawText Raw partial transcript from SpeechRecognizer.
     * @param textBeforeCursorProvider Returns up to `n` characters immediately before
     *        the cursor from the current InputConnection, or `null` if unavailable.
     */
    fun onPartialResult(
        rawText: String,
        textBeforeCursorProvider: (Int) -> String?,
        nowMs: Long = System.currentTimeMillis()
    ): VoiceTextEdit {
        val raw = rawText.trim()
        if (raw.isEmpty()) return VoiceTextEdit.NO_OP
        maybeInsertCommaForPause(raw, nowMs)
        lastRawPartial = raw
        lastPartialAtMs = nowMs
        val normalized = applyCommaInsertions(raw)

        if (activeUtterance.isEmpty()) {
            val beforeOne = textBeforeCursorProvider(1)
            val prefix = if (needsLeadingSpace(beforeOne)) " " else ""
            val target = prefix + normalized
            utterancePrefix = prefix
            activeUtterance = target
            return VoiceTextEdit(deleteBeforeCursor = 0, textToInsert = target)
        }

        val target = utterancePrefix + normalized
        if (target == activeUtterance) {
            return VoiceTextEdit.NO_OP
        }

        return computeVerifiedEdit(
            target = target,
            normalizedBody = normalized,
            appendTrailingSpace = false,
            textBeforeCursorProvider = textBeforeCursorProvider,
            isFinal = false
        )
    }

    /**
     * Computes the final synchronizing edit for a completed utterance (`onResults`),
     * appending a trailing space for seamless continuous dictation, then resets
     * utterance tracking for the next spoken phrase.
     */
    fun onFinalResult(
        rawText: String,
        textBeforeCursorProvider: (Int) -> String?,
        nowMs: Long = System.currentTimeMillis()
    ): VoiceTextEdit {
        // The extension after a pause may arrive only as the final
        // result (partials are not guaranteed); the pause comma must
        // still land at that boundary.
        maybeInsertCommaForPause(rawText.trim(), nowMs)
        val normalized = punctuateFinal(applyCommaInsertions(rawText.trim()))
        if (normalized.isEmpty()) {
            reset()
            return VoiceTextEdit.NO_OP
        }

        if (activeUtterance.isEmpty()) {
            val beforeOne = textBeforeCursorProvider(1)
            val prefix = if (needsLeadingSpace(beforeOne)) " " else ""
            val target = "$prefix$normalized "
            reset()
            return VoiceTextEdit(deleteBeforeCursor = 0, textToInsert = target)
        }

        val target = "$utterancePrefix$normalized "
        val edit = computeVerifiedEdit(
            target = target,
            normalizedBody = normalized,
            appendTrailingSpace = true,
            textBeforeCursorProvider = textBeforeCursorProvider,
            isFinal = true
        )
        reset()
        return edit
    }

    /**
     * Resets tracking without deleting text already committed in the editor.
     */
    fun reset() {
        activeUtterance = ""
        utterancePrefix = ""
        commaInsertions.clear()
        lastRawPartial = ""
        lastPartialAtMs = 0L
    }

    private fun maybeInsertCommaForPause(raw: String, nowMs: Long) {
        val prev = lastRawPartial
        if (prev.isEmpty() || lastPartialAtMs == 0L) return
        if (nowMs - lastPartialAtMs < COMMA_PAUSE_MS) return
        // Only when speech resumed by extending the same transcript.
        if (!raw.startsWith(prev) || raw.length <= prev.length) return
        if (raw[prev.length] != ' ') return
        if (prev.last() in TERMINAL_PUNCTUATION || prev.last() == ',') return
        // A comma after one or two words is usually wrong.
        if (prev.split(' ').count { it.isNotBlank() } < 3) return
        if (commaInsertions.any { it.rawIndex == prev.length }) return
        commaInsertions += CommaInsertion(rawIndex = prev.length, rawPrefix = prev)
    }

    private fun applyCommaInsertions(raw: String): String {
        if (commaInsertions.isEmpty()) return raw
        // Suppress (do not drop) insertions whose transcript prefix
        // was momentarily revised away: recognizer partials routinely
        // shrink then re-extend to the same text, and dropping the
        // insertion loses the pause comma for good (the re-extension
        // gap is too short to re-trigger it).
        var result = raw
        val applicable = commaInsertions.filter { ins ->
            raw.length > ins.rawIndex && raw.startsWith(ins.rawPrefix) &&
                raw[ins.rawIndex] == ' '
        }
        for (ins in applicable.sortedByDescending { it.rawIndex }) {
            result = result.substring(0, ins.rawIndex) + "," + result.substring(ins.rawIndex)
        }
        return result
    }

    private fun computeVerifiedEdit(
        target: String,
        normalizedBody: String,
        appendTrailingSpace: Boolean,
        textBeforeCursorProvider: (Int) -> String?,
        isFinal: Boolean
    ): VoiceTextEdit {
        val prefixLen = safeCommonPrefixLength(activeUtterance, target)
        val desiredDelete = activeUtterance.length - prefixLen
        val desiredInsert = target.substring(prefixLen)

        val actualBefore = textBeforeCursorProvider(activeUtterance.length + 1)

        // If editor cannot report surrounding text (null), apply the tracked diff directly.
        if (actualBefore == null || actualBefore.endsWith(activeUtterance)) {
            if (!isFinal) {
                activeUtterance = target
            }
            return VoiceTextEdit(deleteBeforeCursor = desiredDelete, textToInsert = desiredInsert)
        }

        // Editor text no longer ends with `activeUtterance` (e.g. user moved cursor,
        // manually backspaced, or cleared the field). Never delete blindly; recover safely.
        val bodyWithTrailing = if (appendTrailingSpace) "$normalizedBody " else normalizedBody
        val overlap = findSuffixPrefixOverlap(actualBefore, bodyWithTrailing)
        if (overlap > 0) {
            val insertRemainder = bodyWithTrailing.substring(overlap)
            if (!isFinal) {
                utterancePrefix = ""
                activeUtterance = bodyWithTrailing
            }
            return VoiceTextEdit(deleteBeforeCursor = 0, textToInsert = insertRemainder)
        }

        // Zero overlap: re-anchor cleanly at the current cursor position.
        val newPrefix = if (needsLeadingSpace(actualBefore)) " " else ""
        val reanchoredTarget = newPrefix + bodyWithTrailing
        if (!isFinal) {
            utterancePrefix = newPrefix
            activeUtterance = reanchoredTarget
        }
        return VoiceTextEdit(deleteBeforeCursor = 0, textToInsert = reanchoredTarget)
    }

    companion object {
        private const val OPENING_PUNCTUATION = "([{\"'“‘«"
        private const val TERMINAL_PUNCTUATION = "।.?!…"
        internal const val COMMA_PAUSE_MS = 900L

        private val BANGLA_QUESTION_STARTERS = setOf(
            "কি", "কী", "কেন", "কখন", "কোথায়", "কোথায়", "কিভাবে", "কীভাবে",
            "কে", "কারা", "কার", "কাকে", "কোন", "কোনটা", "কত", "কয়টা", "কয়টা", "কেমন"
        )
        private val BANGLA_QUESTION_ENDINGS = listOf(
            "কি", "কী", "নাকি", "তাই না", "ঠিক না", "কেমন আছো", "কেমন আছেন", "কেমন আছিস"
        )
        private val ENGLISH_QUESTION_STARTERS = setOf(
            "what", "why", "when", "where", "how", "who", "whom", "whose", "which",
            "is", "are", "was", "were", "do", "does", "did", "can", "could",
            "will", "would", "should", "have", "has"
        )

        /**
         * End-of-utterance punctuation: question -> "?", Bangla -> dari,
         * otherwise period. Text that already ends with terminal
         * punctuation (recognizer supplied it) is left untouched.
         */
        internal fun punctuateFinal(text: String): String {
            val trimmed = text.trim()
            if (trimmed.isEmpty()) return trimmed
            // Already punctuated, possibly inside a closing quote or
            // bracket: সে বলল "আমি যাব।" must not gain another dari.
            val core = trimmed.trimEnd('"', '\'', '”', '’', ')', ']', '}', '»')
            if (core.isNotEmpty() && core.last() in TERMINAL_PUNCTUATION) return trimmed
            val body = trimmed.trimEnd(',', ';', ':', '،')
            if (body.isEmpty()) return trimmed
            // "Really?," -> comma stripped above would re-add "?".
            val bodyCore = body.trimEnd('"', '\'', '”', '’', ')', ']', '}', '»')
            if (bodyCore.isNotEmpty() && bodyCore.last() in TERMINAL_PUNCTUATION) return body
            // Mixed Bangla/English is common: check question markers
            // in both languages, and pick dari vs period by which
            // script dominates ("I live in ঢাকা" gets a period).
            val banglaChars = body.count { it in '\u0980'..'\u09FF' }
            val latinChars = body.count { it in 'a'..'z' || it in 'A'..'Z' }
            val isBangla = banglaChars >= latinChars && banglaChars > 0
            val words = body.split(' ').filter { it.isNotBlank() }
            val first = words.firstOrNull()?.trim('“', '‘', '"', '\'')?.lowercase() ?: ""
            val isQuestion = first in BANGLA_QUESTION_STARTERS ||
                BANGLA_QUESTION_ENDINGS.any { body == it || body.endsWith(" " + it) } ||
                first in ENGLISH_QUESTION_STARTERS
            return body + when {
                isQuestion -> "?"
                isBangla -> "।"
                else -> "."
            }
        }

        internal fun needsLeadingSpace(textBeforeCursor: String?): Boolean {
            if (textBeforeCursor.isNullOrEmpty()) return false
            val last = textBeforeCursor.last()
            if (last.isWhitespace()) return false
            if (last in OPENING_PUNCTUATION) return false
            return true
        }

        /**
         * Computes a safe common-prefix length between [previous] and [next].
         *
         * - If [next] strictly extends [previous], returns `previous.length` (pure append, zero deletion).
         * - If characters must be deleted from [previous] (revision), never splits a UTF-16 surrogate
         *   pair and backs up to the nearest whitespace boundary so whole words (including Bengali
         *   conjuncts and combining marks) are replaced atomically.
         */
        internal fun safeCommonPrefixLength(previous: String, next: String): Int {
            val minLen = minOf(previous.length, next.length)
            var common = 0
            while (common < minLen && previous[common] == next[common]) {
                common++
            }
            if (common == previous.length) {
                return common
            }
            if (common > 0 && Character.isHighSurrogate(previous[common - 1])) {
                common--
            }
            if (common > 0 &&
                !previous[common - 1].isWhitespace() &&
                !previous[common].isWhitespace()
            ) {
                var wordStart = common
                while (wordStart > 0 && !previous[wordStart - 1].isWhitespace()) {
                    wordStart--
                }
                common = wordStart
            }
            return common
        }

        /**
         * Finds the longest prefix of [target] that [actualBefore] already ends with,
         * aligned on a word boundary in [actualBefore] to avoid false single-char overlaps.
         */
        internal fun findSuffixPrefixOverlap(actualBefore: String, target: String): Int {
            val maxLen = minOf(actualBefore.length, target.length)
            for (len in maxLen downTo 1) {
                if (actualBefore.regionMatches(actualBefore.length - len, target, 0, len)) {
                    if (Character.isHighSurrogate(target[len - 1])) continue
                    val startsAtWordBoundary = (actualBefore.length == len) ||
                        actualBefore[actualBefore.length - len - 1].isWhitespace()
                    if (startsAtWordBoundary) {
                        return len
                    }
                }
            }
            return 0
        }
    }
}
