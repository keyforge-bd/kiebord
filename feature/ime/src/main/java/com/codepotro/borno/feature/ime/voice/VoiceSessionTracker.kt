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
 * Immutable snapshot of everything dictated so far in this voice
 * session, for a provider-icon tap re-check (user 2026-12-11:
 * icon click -> whole dictated text punctuation re-check kore
 * vul thik koro). Taken on the main thread; candidate generation
 * (model inference) can then run off-thread without racing the
 * recognizer callbacks that mutate the tracker.
 */
data class VoiceRecheckSnapshot(
    val rawSegments: List<String>,
    val currentText: String,
    val endIndex: Int,
    // Exact editor suffix before the cursor that a re-check may
    // replace: pre-existing text (notepad-এ আগে থেকে থাকা লেখা,
    // user 2026-12-11) plus this session's dictated text. The
    // apply step re-verifies this exact suffix, so moved/edited
    // text is never blind-deleted.
    val originalText: String = currentText,
    val existingWordCount: Int = 0,
    val hasDictated: Boolean = endIndex > 0
) {
    val rawText: String get() = rawSegments.joinToString(" ")
}

/**
 * Where voice-typing dari/comma comes from, selected separately in
 * Settings > Voice Typing (user 2026-12-11: Google ba Pause ba
 * Yellow, download korle Yellow). Exactly one source runs:
 * [GOOGLE] adds nothing of ours, [PAUSE] is the pause rule alone,
 * [YELLOW] is the downloaded YellowMIST model hybrid.
 */
enum class VoicePunctuationMode {
    GOOGLE,
    PAUSE,
    YELLOW,
    // Gemini (user 2026-12-11, voice-e): only the dictated final
    // utterance is sent, with the user's own key, when this mode
    // is explicitly selected. Synchronous fallback below is the
    // Yellow/Pause hybrid; the async Gemini result revises the
    // segment afterwards. General typing never goes to cloud.
    GEMINI;

    companion object {
        fun fromPreference(value: String): VoicePunctuationMode = when (value) {
            "google" -> GOOGLE
            "yellow" -> YELLOW
            "gemini" -> GEMINI
            else -> PAUSE
        }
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
class VoiceSessionTracker(
    /**
     * Optional on-device Bangla punctuation model: given the raw final
     * transcript, returns it with model marks inserted, or null to
     * fall back to the pause rule alone. Hybrid measured best:
     * model per pause-segmented utterance + pause commas +
     * question-word rule (YellowMIST test, 2026-12-11).
     * Only consulted in [VoicePunctuationMode.YELLOW].
     */
    private val modelPunctuator: ((String) -> String?)? = null,
    /**
     * Optional on-device English punctuation model (Edge-Punct
     * download pack). Consulted for Latin-dominant utterances in
     * YELLOW/GEMINI-fallback mode; null/failure = pause rule.
     * Bangla utterances never reach it.
     */
    private val englishModelPunctuator: ((String) -> String?)? = null,
    /**
     * Current selected mode, read per result so a Settings change
     * applies to the next utterance without recreating the tracker.
     * Default YELLOW preserves the pre-selection behaviour for
     * callers/tests that supply a model (no model = pause fallback).
     */
    private val punctuationModeProvider: () -> VoicePunctuationMode =
        { VoicePunctuationMode.YELLOW }
) {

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

    // Rolling whole-session re-analysis (user 2026-12-11: many
    // pauses, analysis periodically, re-read from the beginning,
    // keep correct parts, fix only wrong punctuation). Every
    // partial and every final re-analyses the whole dictated
    // session text; the editor edit is the minimal diff from the
    // first changed character, so the correct prefix is never
    // touched and the cursor ends where it was. Provisional
    // marks from partials are revisable by later chunks.
    private val sessionFinalSegments = mutableListOf<String>()
    // Raw (pre-punctuation) final segments, index-aligned with
    // sessionFinalSegments: every dictated word of the session is
    // tracked until mic off / reset (user 2026-12-11), so a
    // batched Gemini call can re-read the whole session and the
    // first/last sentence marks stay consistent. A range revision
    // stores its candidate in the first slot and blanks the rest,
    // keeping the two lists aligned.
    private val sessionRawSegments = mutableListOf<String>()
    private var sessionEditorText: String = ""
    private var sessionPrefix: String = ""
    private var sessionStarted: Boolean = false
    private var sessionPartialText: String = ""

    private fun clearUtterance() {
        activeUtterance = ""
        utterancePrefix = ""
        commaInsertions.clear()
        lastRawPartial = ""
        lastPartialAtMs = 0L
    }

    private fun clearSession() {
        sessionFinalSegments.clear()
        sessionRawSegments.clear()
        sessionEditorText = ""
        sessionPrefix = ""
        sessionStarted = false
        sessionPartialText = ""
    }

    val finalSegmentCount: Int get() = sessionFinalSegments.size

    /** Raw dictated segments of this session (all words, mic-off
     *  পর্যন্ত), index-aligned with the punctuated segments. */
    val rawSegmentCount: Int get() = sessionRawSegments.size

    fun sessionRawText(start: Int = 0, end: Int = sessionRawSegments.size): String =
        sessionRawSegments.subList(
            start.coerceIn(0, sessionRawSegments.size),
            end.coerceIn(0, sessionRawSegments.size)
        ).joinToString(" ")

    val sessionWordCount: Int
        get() = sessionRawSegments.sumOf { seg ->
            seg.split(' ').count { it.isNotBlank() }
        }

    /**
     * Batched Gemini revision of a range of final segments
     * (usually the whole session): punctuation-only against the
     * raw words of that range, then the whole session is re-read
     * on-device so earlier/later marks stay consistent and
     * correct parts are untouched. Null = editor moved/invalid.
     */
    fun reviseFinalRange(
        start: Int,
        end: Int,
        candidate: String,
        textBeforeCursorProvider: (Int) -> String?
    ): VoiceTextEdit? {
        if (!sessionStarted || start < 0 || end > sessionRawSegments.size ||
            start >= end
        ) return null
        val clean = cleanPunctuation(candidate.trim())
        if (!isPunctuationOnlyRevision(sessionRawText(start, end), clean)) {
            return null
        }
        val previous = sessionFinalSegments.subList(start, end).toList()
        sessionFinalSegments[start] = clean
        for (i in start + 1 until end) sessionFinalSegments[i] = ""
        val parts = sessionFinalSegments.filter { it.isNotBlank() } +
            listOfNotNull(sessionPartialText.takeIf { it.isNotEmpty() })
        val target = sessionPrefix +
            analyzeSession(parts.joinToString(" "), isFinal = sessionPartialText.isEmpty()) +
            if (sessionPartialText.isEmpty()) " " else ""
        val edit = sessionEdit(target, textBeforeCursorProvider)
        if (edit == null) {
            for (i in start until end) {
                sessionFinalSegments[i] = previous[i - start]
            }
        }
        return edit
    }

    val hasLivePartial: Boolean get() = sessionPartialText.isNotEmpty()

    /**
     * Snapshot for a provider-icon tap re-check. Covers the text
     * already in the editor before the cursor (user 2026-12-11:
     * notepad-এ আগে থেকে শব্দ থাকলে সেটাও recheck হবে) plus
     * everything dictated this session. [editorTextBeforeCursor]
     * is the exact suffix read from the InputConnection; when
     * dictation is tracked it must still end with the tracked
     * session text, otherwise the cursor/text moved and the tap
     * must do nothing. Long text is capped to the newest
     * [maxChars] at a sentence/word boundary — never mid-word.
     * Null = nothing re-checkable (empty editor, live partial
     * still streaming, or editor moved away).
     */
    fun recheckSnapshot(
        editorTextBeforeCursor: String? = null,
        maxChars: Int = 4000
    ): VoiceRecheckSnapshot? {
        if (sessionPartialText.isNotEmpty()) return null
        val dictated = sessionStarted && sessionRawSegments.isNotEmpty()
        val original: String
        val existingPart: String
        if (dictated) {
            val editor = editorTextBeforeCursor ?: return null
            if (sessionEditorText.isEmpty() ||
                !editor.endsWith(sessionEditorText)
            ) return null
            val pre = editor.dropLast(sessionEditorText.length)
            val room = (maxChars - sessionEditorText.length)
                .coerceAtLeast(0)
            existingPart = recheckTail(pre, room)
            original = existingPart + sessionEditorText
        } else {
            val editor = editorTextBeforeCursor ?: return null
            original = recheckTail(editor, maxChars)
            existingPart = original
        }
        if (original.isBlank()) return null
        val existingSegments = existingRawSegments(existingPart)
        val rawSegments = existingSegments +
            if (dictated) sessionRawSegments.toList() else emptyList()
        if (rawSegments.isEmpty()) return null
        return VoiceRecheckSnapshot(
            rawSegments = rawSegments,
            currentText = original.trim(),
            endIndex = if (dictated) sessionRawSegments.size else 0,
            originalText = original,
            existingWordCount = wordTokens(existingPart).size,
            hasDictated = dictated
        )
    }

    /** Newest [maxChars] of [text], cut at a boundary. */
    private fun recheckTail(text: String, maxChars: Int): String {
        if (maxChars <= 0) return ""
        if (text.length <= maxChars) return text
        val from = text.length - maxChars
        // Prefer a paragraph/sentence boundary, else a word one.
        val boundary = listOf("\n", "। ", "? ", "! ", ". ")
            .map { text.indexOf(it, from) }
            .filter { it >= 0 }
            .minOrNull()
        if (boundary != null) {
            return text.substring(boundary + 1).trimStart('\n')
                .let { if (text[boundary] == '\n') it else " " + it }
                .trimStart()
        }
        val space = text.indexOf(' ', from)
        return if (space >= 0) text.substring(space + 1)
        else text.substring(from)
    }

    private fun wordTokens(text: String): List<String> =
        text.split(Regex("\\s+")).filter { it.isNotBlank() }

    /** Existing editor text -> raw (mark-stripped) chunks the
     *  model/grammar can re-read, sentence by sentence, each
     *  inside the Bangla model's context. */
    private fun existingRawSegments(text: String): List<String> {
        val core = text.trim()
        if (core.isEmpty()) return emptyList()
        val sentences = core.split(Regex("(?<=[।?!.])\\s+|\\n+"))
        val out = mutableListOf<String>()
        for (sentence in sentences) {
            val raw = sentence.trim()
                .trimEnd('।', '?', '!', '.', ',', ';', ':')
                .trim()
            if (raw.isEmpty()) continue
            var rest = raw
            while (rest.length > 180) {
                val cut = rest.lastIndexOf(' ', 180)
                if (cut <= 0) break
                out += rest.substring(0, cut).trim()
                rest = rest.substring(cut + 1).trim()
            }
            if (rest.isNotEmpty()) out += rest
        }
        return out
    }

    /**
     * On-device re-check candidate for the WHOLE snapshot
     * (existing editor text + dictated session): Pause re-reads
     * the grammar analysis; Yellow/KeyForge (and the Gemini-mode
     * fallback) re-runs the model per raw segment — this also
     * catches marks missed because the model pack was still
     * loading when the final landed, and marks on text that was
     * in the editor before dictation started. Fresh marks are
     * merged back onto the original text word by word, so
     * newlines/layout and correct existing marks survive; only
     * punctuation may change. Pure snapshot work, safe off the
     * main thread. Null = nothing safe to apply.
     */
    fun onDeviceRecheckCandidate(
        snapshot: VoiceRecheckSnapshot,
        mode: VoicePunctuationMode
    ): String? {
        if (mode == VoicePunctuationMode.GOOGLE) return null
        val fresh = when (mode) {
            VoicePunctuationMode.PAUSE ->
                analyzeSession(snapshot.rawText, isFinal = true)
            else -> {
                // Per-segment model runs force a terminal mark;
                // a segment that continues into the next one
                // (existing text flowing into dictation, or a
                // long sentence chunked for the model) must not
                // gain a dari mid-sentence — strip it when the
                // original word there had no terminal.
                val originalTokens = wordTokens(snapshot.currentText)
                var wordCursor = 0
                val freshSegments = snapshot.rawSegments.mapIndexed {
                        index, segment ->
                    var freshSegment =
                        punctuateFinalHybrid(segment, emptyList())
                    val words = wordTokens(segment).size
                    wordCursor += words
                    val originalMark = originalTokens
                        .getOrNull(wordCursor - 1)
                        ?.let { splitTokenMark(it).second }
                        .orEmpty()
                    if (index < snapshot.rawSegments.lastIndex &&
                        originalMark.none { it in "।.?!" }
                    ) {
                        freshSegment = freshSegment
                            .trimEnd('।', '.', '?', '!')
                    }
                    freshSegment
                }
                val modelText = freshSegments.joinToString(" ")
                analyzeSession(
                    mergeRecheckMarks(snapshot.currentText, modelText)
                        ?: modelText,
                    isFinal = true
                )
            }
        }
        return mergeRecheckCandidate(snapshot, fresh)
    }

    /**
     * Merge a fresh punctuated candidate (on-device or
     * Gemini/Groq) onto the snapshot's exact original text:
     * same words, same layout/whitespace, only marks change.
     * Null when the word sequence differs.
     */
    fun mergeRecheckCandidate(
        snapshot: VoiceRecheckSnapshot,
        fresh: String
    ): String? {
        val original = snapshot.originalText
        val leading = original.takeWhile { it.isWhitespace() }
        val trailing = original.takeLastWhile { it.isWhitespace() }
        val core = original.trim()
        if (core.isEmpty()) return null
        val merged = mergeMarksPreservingLayout(core, fresh.trim())
            ?: return null
        val candidate = leading + merged + trailing
        return candidate.takeIf {
            isPunctuationOnlyRevision(original, it)
        }
    }

    private fun mergeMarksPreservingLayout(
        original: String,
        fresh: String
    ): String? {
        val freshTokens = wordTokens(fresh)
        val tokenRegex = Regex("\\S+")
        val originalTokens = tokenRegex.findAll(original).toList()
        if (originalTokens.isEmpty() ||
            originalTokens.size != freshTokens.size
        ) return null
        val out = StringBuilder()
        var cursor = 0
        for ((index, match) in originalTokens.withIndex()) {
            out.append(original, cursor, match.range.first)
            val (core, mark, closing) = splitTokenMark(match.value)
            val (freshCore, freshMark, _) =
                splitTokenMark(freshTokens[index])
            if (core != freshCore || core.isEmpty()) return null
            val chosen = when {
                freshMark.any { it in "।.?!" } ->
                    freshMark.first { it in "।.?!" }.toString()
                mark.any { it in "।.?!" } ->
                    mark.first { it in "।.?!" }.toString()
                ',' in freshMark || ',' in mark -> ","
                else -> mark.ifEmpty { freshMark }
            }
            out.append(core).append(chosen).append(closing)
            cursor = match.range.last + 1
        }
        out.append(original, cursor, original.length)
        return out.toString()
    }

    /** Token -> (word core, trailing marks, closing brackets). */
    private fun splitTokenMark(
        token: String
    ): Triple<String, String, String> {
        var end = token.length
        while (end > 0 && token[end - 1] in ")]}”’\"'") end--
        val closing = token.substring(end)
        var coreEnd = end
        while (coreEnd > 0 && token[coreEnd - 1] in "।,?!.;:") {
            // A decimal/abbreviation dot inside a word is not a
            // sentence mark: 3.5 / এ.টি.এম. keep their dots.
            if (token[coreEnd - 1] == '.' && coreEnd == end &&
                coreEnd > 1 && token[coreEnd - 2].isDigit()
            ) break
            coreEnd--
        }
        return Triple(
            token.substring(0, coreEnd),
            token.substring(coreEnd, end),
            closing
        )
    }

    /**
     * Apply a merged re-check candidate: verifies the exact
     * original suffix still sits before the cursor (never a
     * blind delete), punctuation-only, minimal diff. When the
     * snapshot includes dictated text, session tracking adopts
     * the re-checked existing text as its prefix so the next
     * partial/final does not revert or duplicate it. Null =
     * editor moved/edited, text stands untouched.
     */
    fun applyRecheckCandidate(
        snapshot: VoiceRecheckSnapshot,
        candidate: String,
        textBeforeCursorProvider: (Int) -> String?
    ): VoiceTextEdit? {
        val original = snapshot.originalText
        if (original.isEmpty() ||
            !isPunctuationOnlyRevision(original, candidate)
        ) return null
        val actual = textBeforeCursorProvider(original.length + 1)
            ?: return null
        if (!actual.endsWith(original)) return null
        var prefix = 0
        val minLen = minOf(original.length, candidate.length)
        while (prefix < minLen &&
            original[prefix] == candidate[prefix]
        ) prefix++
        if (prefix > 0 && prefix < original.length &&
            Character.isHighSurrogate(original[prefix - 1])
        ) prefix--
        val edit = if (candidate == original) VoiceTextEdit.NO_OP
        else VoiceTextEdit(
            deleteBeforeCursor = original.length - prefix,
            textToInsert = candidate.substring(prefix)
        )
        if (snapshot.hasDictated && sessionStarted) {
            // Prefix = re-checked existing text + separator up to
            // the first dictated word in the candidate.
            val tokens = Regex("\\S+").findAll(candidate).toList()
            val dictatedStart = if (
                snapshot.existingWordCount in tokens.indices
            ) {
                tokens[snapshot.existingWordCount].range.first
            } else if (snapshot.existingWordCount == 0) {
                candidate.length - candidate.trimStart().length
            } else {
                candidate.length
            }
            sessionPrefix = candidate.substring(0, dictatedStart)
            sessionEditorText = candidate
            val dictatedCandidate =
                candidate.substring(dictatedStart).trim()
            if (sessionFinalSegments.isNotEmpty()) {
                sessionFinalSegments[0] = dictatedCandidate
                for (i in 1 until sessionFinalSegments.size) {
                    sessionFinalSegments[i] = ""
                }
            }
            sessionPartialText = ""
        }
        return edit
    }

    /**
     * Async Gemini revision of one already-committed final segment.
     * Accepted only if the candidate is punctuation-only (same word
     * sequence as the segment); the whole session is then re-read
     * so list / ki-jeno / question repairs still apply and correct
     * parts stay untouched. Null = editor moved / invalid, keep
     * the fallback text already in the editor.
     */
    fun reviseFinalSegment(
        index: Int,
        candidate: String,
        textBeforeCursorProvider: (Int) -> String?
    ): VoiceTextEdit? {
        if (!sessionStarted || index !in sessionFinalSegments.indices) return null
        val clean = cleanPunctuation(candidate.trim())
        if (!isPunctuationOnlyRevision(sessionFinalSegments[index], clean)) return null
        val previous = sessionFinalSegments[index]
        sessionFinalSegments[index] = clean
        val parts = sessionFinalSegments.filter { it.isNotBlank() } +
            listOfNotNull(sessionPartialText.takeIf { it.isNotEmpty() })
        val target = sessionPrefix +
            analyzeSession(parts.joinToString(" "), isFinal = sessionPartialText.isEmpty()) +
            if (sessionPartialText.isEmpty()) " " else ""
        val edit = sessionEdit(target, textBeforeCursorProvider)
        if (edit == null) sessionFinalSegments[index] = previous
        return edit
    }

    /**
     * Starts rolling-session tracking if needed. If an utterance
     * partial is already committed in the editor through the
     * append-only path (editor moved mid-utterance and the session
     * was dropped, or the mode switched Google -> Pause/Yellow
     * mid-utterance), seed the tracked editor text from it:
     * starting from an empty tracked text made sessionEdit insert
     * the whole target again after the partial, duplicating the
     * utterance in the editor.
     */
    private fun startSessionIfNeeded(
        textBeforeCursorProvider: (Int) -> String?
    ) {
        if (sessionStarted) return
        if (activeUtterance.isNotEmpty()) {
            sessionPrefix = utterancePrefix
            sessionEditorText = activeUtterance
        } else {
            sessionPrefix =
                if (needsLeadingSpace(textBeforeCursorProvider(1))) " " else ""
        }
        sessionStarted = true
    }

    /** Minimal-diff edit to [target]; null if editor moved away. */
    private fun sessionEdit(
        target: String,
        textBeforeCursorProvider: (Int) -> String?
    ): VoiceTextEdit? {
        val tracked = sessionEditorText
        if (target == tracked) return VoiceTextEdit.NO_OP
        if (tracked.isNotEmpty()) {
            val actual = textBeforeCursorProvider(tracked.length + 1)
            if (actual != null && !actual.endsWith(tracked)) return null
        }
        var prefix = 0
        val minLen = minOf(tracked.length, target.length)
        while (prefix < minLen && tracked[prefix] == target[prefix]) prefix++
        if (prefix > 0 && prefix < tracked.length &&
            Character.isHighSurrogate(tracked[prefix - 1])
        ) prefix--
        // Punctuation-only revision stays character-level (only
        // the wrong mark is replaced); a word revision backs up
        // to the word boundary so conjuncts are never split.
        val punctDiff = (prefix < tracked.length &&
            tracked[prefix] in "।,?!;: ") ||
            (prefix < target.length && target[prefix] in "।,?!;: ")
        if (!punctDiff && prefix < tracked.length) {
            prefix = safeCommonPrefixLength(tracked, target)
        }
        sessionEditorText = target
        return VoiceTextEdit(
            deleteBeforeCursor = tracked.length - prefix,
            textToInsert = target.substring(prefix)
        )
    }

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
        val mode = punctuationModeProvider()
        if (mode == VoicePunctuationMode.GOOGLE) {
            // Google only: no pause commas of ours, and drop any
            // remembered ones if the mode changed mid-utterance.
            commaInsertions.clear()
        } else {
            maybeInsertCommaForPause(raw, nowMs)
        }
        lastRawPartial = raw
        lastPartialAtMs = nowMs
        val normalized = if (mode == VoicePunctuationMode.GOOGLE) {
            raw
        } else {
            applyCommaInsertions(raw)
        }
        if (mode != VoicePunctuationMode.GOOGLE) {
            startSessionIfNeeded(textBeforeCursorProvider)
            val sessionText = (sessionFinalSegments.filter { it.isNotBlank() } + normalized)
                .joinToString(" ")
            val target = sessionPrefix + analyzeSession(sessionText, isFinal = false)
            val edit = sessionEdit(target, textBeforeCursorProvider)
            if (edit != null) {
                activeUtterance = normalized
                sessionPartialText = normalized
                return edit
            }
            // Editor moved away: drop session tracking, fall
            // through to the safe append-only path below.
            clearSession()
        } else {
            clearSession()
        }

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
        val raw = rawText.trim()
        val mode = punctuationModeProvider()
        val normalized = normalizeFinal(raw, nowMs)
        if (normalized.isEmpty()) {
            clearUtterance()
            return VoiceTextEdit.NO_OP
        }
        if (mode != VoicePunctuationMode.GOOGLE) {
            startSessionIfNeeded(textBeforeCursorProvider)
            sessionPartialText = ""
            sessionFinalSegments += normalized
            sessionRawSegments += raw
            // Re-read the whole session from the beginning: a
            // later chunk can turn an earlier pause-dari inside a
            // list into a comma; correct parts stay byte-identical.
            val target = sessionPrefix +
                analyzeSession(sessionFinalSegments.filter { it.isNotBlank() }.joinToString(" "), isFinal = true) +
                " "
            val edit = sessionEdit(target, textBeforeCursorProvider)
            clearUtterance()
            if (edit != null) return edit
            // Editor moved away: never delete blindly; append
            // only this segment and restart session tracking.
            clearSession()
            val prefix =
                if (needsLeadingSpace(textBeforeCursorProvider(1))) " " else ""
            return VoiceTextEdit(0, "$prefix$normalized ")
        }
        clearSession()
        if (activeUtterance.isEmpty()) {
            val beforeOne = textBeforeCursorProvider(1)
            val prefix = if (needsLeadingSpace(beforeOne)) " " else ""
            val target = "$prefix$normalized "
            clearUtterance()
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
        clearUtterance()
        return edit
    }

    private fun normalizeFinal(raw: String, nowMs: Long): String =
        when (punctuationModeProvider()) {
            // Google only: recognizer text exactly as supplied; if
            // Google gave no dari/comma, none is added.
            VoicePunctuationMode.GOOGLE -> raw
            VoicePunctuationMode.PAUSE -> {
                // The extension after a pause may arrive only as the
                // final result (partials are not guaranteed); the
                // pause comma must still land at that boundary.
                maybeInsertCommaForPause(raw, nowMs)
                punctuateFinal(applyCommaInsertions(raw))
            }
            // Gemini mode: immediate Yellow/Pause fallback so text
            // and mic never wait on the network; the async Gemini
            // result revises this segment when it arrives, and on
            // quota/error the fallback simply stays.
            VoicePunctuationMode.YELLOW, VoicePunctuationMode.GEMINI -> {
                maybeInsertCommaForPause(raw, nowMs)
                punctuateFinalHybrid(raw)
            }
        }

    /**
     * Punctuates one utterance for a caller that replaces the whole
     * segment itself (translator source): partials get pause commas,
     * the final gets dari/comma/"?" exactly like normal voice typing
     * in the selected Google/Pause/Yellow mode. Before this, the
     * translator sink inserted the raw transcript, so translator
     * voice never got dari/koma/prosno at all. No trailing space:
     * the translator segment logic adds its own separator.
     * Use a dedicated tracker instance for this path.
     */
    fun punctuateSegment(
        rawText: String,
        isFinal: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val raw = rawText.trim()
        if (raw.isEmpty()) {
            if (isFinal) reset()
            return ""
        }
        if (isFinal) {
            val normalized = normalizeFinal(raw, nowMs)
            reset()
            return normalized
        }
        val mode = punctuationModeProvider()
        if (mode == VoicePunctuationMode.GOOGLE) {
            commaInsertions.clear()
        } else {
            maybeInsertCommaForPause(raw, nowMs)
        }
        lastRawPartial = raw
        lastPartialAtMs = nowMs
        return if (mode == VoicePunctuationMode.GOOGLE) {
            raw
        } else {
            applyCommaInsertions(raw)
        }
    }

    /**
     * Resets tracking without deleting text already committed in the editor.
     */
    fun reset() {
        clearUtterance()
        clearSession()
    }

    /**
     * Final punctuation, hybrid: model marks (when the on-device
     * Bangla model is ready and the utterance is Bangla-dominant and
     * not already punctuated by the recognizer) merged with the
     * pause commas, then the question-word rule wins the final mark.
     * Any model failure falls back to the pause rule unchanged.
     */
    private fun punctuateFinalHybrid(
        raw: String,
        // Explicit so a re-check snapshot can run off-thread with
        // no pause commas of its own (existing commas are merged
        // back by mergeRecheckMarks) instead of reading the live
        // utterance state.
        commas: List<CommaInsertion> = commaInsertions
    ): String {
        val withPauseCommas = applyCommaInsertions(raw, commas)
        val bangla = isBanglaDominant(raw)
        val punctuator = if (bangla) modelPunctuator else englishModelPunctuator
        if (punctuator == null || raw.isEmpty() ||
            // 240 is the Bangla char-model's context; the English
            // model has its own word cap, and real 45+ word English
            // finals exceed 240 chars.
            (bangla && raw.length > BanglaPunctuationModel.MAX_CHARS) ||
            raw.trimEnd('"', '\'', '”', '’', ')', ']', '}', '»')
                .lastOrNull() in TERMINAL_PUNCTUATION_CHARS
        ) {
            return punctuateFinal(withPauseCommas)
        }
        val modelOutput = try {
            punctuator(raw)
        } catch (_: Throwable) {
            null
        } ?: return punctuateFinal(withPauseCommas)
        val modelMarks = modelMarksByRawIndex(raw, modelOutput)
            ?: return punctuateFinal(withPauseCommas)
        // Pause commas the model did not mark still land; a model
        // mark at the same boundary is stronger and stays.
        val marks = modelMarks.toMutableMap()
        for (ins in commas) {
            if (raw.length > ins.rawIndex && raw.startsWith(ins.rawPrefix) &&
                ins.rawIndex !in marks
            ) {
                marks[ins.rawIndex] = ','
            }
        }
        val withAll = buildString {
            for (i in raw.indices) {
                append(raw[i])
                marks[i + 1]?.let { append(it) }
            }
        }
        // Whole-sentence clause commas the model and the pause
        // both missed (no pause was given): আমি ঢাকায় থাকি |
        // তুমি কোথায় থাকো. Existing model commas are respected.
        val withSentenceCommas = repairSentenceTerminals(
            cleanPunctuation(
                VoiceSentenceAnalysis.addInternalCommas(withAll)
            )
        )
        val core = withSentenceCommas.trimEnd('"', '\'', '”', '’', ')', ']', '}', '»')
        if (core.isNotEmpty() && core.last() in TERMINAL_PUNCTUATION_CHARS) {
            // Question-word rule overrides a model dari at the end
            // (তুমি কেমন আছো। -> ?), never the reverse. Text
            // emotion analysis likewise overrides a model dari or
            // period (ও মাই গড। -> !, আমি অনেক খুশি হয়েছি। -> !);
            // a real question still wins "?" over "!".
            val emotion = VoiceTextEmotion.analyze(raw)
            val listTerminal = VoiceSentenceAnalysis
                .listContinuationTerminal(withSentenceCommas)
            if (listTerminal != null && core.last() in "।.") {
                return if (listTerminal == ',') {
                    withSentenceCommas.replaceRange(core.length - 1, core.length, ",")
                } else {
                    withSentenceCommas.removeRange(core.length - 1, core.length)
                }
            }
            return when {
                core.last() in "।." && emotion.exclamatory &&
                    (emotion.exclamatoryConstruction || !isQuestionText(raw)) ->
                    withSentenceCommas.replaceRange(core.length - 1, core.length, "!")
                core.last() == '?' && emotion.exclamatoryConstruction ->
                    withSentenceCommas.replaceRange(core.length - 1, core.length, "!")
                // Model "?" on an indefinite কি যেন statement
                // becomes a dari, same as the recognizer path.
                core.last() == '?' && isNonQuestionFinalClause(raw) &&
                    !emotion.exclamatory ->
                    withSentenceCommas.replaceRange(core.length - 1, core.length, "।")
                core.last() == '।' && isQuestionText(raw) ->
                    withSentenceCommas.replaceRange(core.length - 1, core.length, "?")
                else -> withSentenceCommas
            }
        }
        return punctuateFinal(withSentenceCommas)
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

    private fun applyCommaInsertions(
        raw: String,
        commas: List<CommaInsertion> = commaInsertions
    ): String {
        if (commas.isEmpty()) return raw
        // Suppress (do not drop) insertions whose transcript prefix
        // was momentarily revised away: recognizer partials routinely
        // shrink then re-extend to the same text, and dropping the
        // insertion loses the pause comma for good (the re-extension
        // gap is too short to re-trigger it).
        var result = raw
        val applicable = commas.filter { ins ->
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
        private val TERMINAL_PUNCTUATION_CHARS = TERMINAL_PUNCTUATION.toSet()
        private const val MODEL_MARKS = "।,?!"
        internal const val COMMA_PAUSE_MS = 900L

        private val BANGLA_QUESTION_STARTERS = setOf(
            "কি", "কী", "কেন", "কখন", "কোথায়", "কোথায়", "কিভাবে", "কীভাবে",
            "কে", "কারা", "কার", "কাকে", "কোন", "কোনটা", "কত", "কয়টা", "কয়টা", "কেমন"
        )
        private val BANGLA_QUESTION_ENDINGS = listOf(
            "কি", "কী", "নাকি", "তাই না", "ঠিক না", "কেমন আছো", "কেমন আছেন", "কেমন আছিস",
            "হবে তো", "ঠিক আছে তো", "আছো তো", "আছেন তো"
        )
        // Strong interrogatives question wherever they sit in the
        // sentence: "তুমি কেন যাবে না", "তুমি কোথায় যাচ্ছ",
        // "তুমি কি খেয়েছো" were missed when only the first word
        // was checked. Ambiguous starters (কোন/কত/কেমন/কে) stay
        // first-word-only: "কোন একদিন", "কত সুন্দর", "কেমন যেন".
        private val BANGLA_QUESTION_ANYWHERE = setOf(
            "কি", "কী", "কেন", "কখন", "কোথায়", "কোথায়", "কিভাবে", "কীভাবে",
            "কারা", "কাকে", "কোনটা", "কয়টা", "কয়টা", "নাকি"
        )
        private val ENGLISH_QUESTION_STARTERS = setOf(
            "what", "why", "when", "where", "how", "who", "whom", "whose", "which",
            "is", "are", "was", "were", "do", "does", "did", "can", "could",
            "will", "would", "should", "have", "has", "am", "shall",
            "may", "might", "must"
        )

        /**
         * End-of-utterance punctuation: question -> "?", Bangla -> dari,
         * otherwise period. Text that already ends with terminal
         * punctuation (recognizer supplied it) is left untouched.
         */
        /** Grammar cleanup: ?।/!।/।। doubles and space before a mark. */
        /**
         * Gemini output guard: same words, same spelling, same
         * order; only । , ? ! . marks may differ. Anything else
         * (rewritten/translated/extra words) is rejected and the
         * on-device fallback stays.
         */
        internal fun isPunctuationOnlyRevision(
            original: String,
            candidate: String
        ): Boolean {
            if (candidate.isBlank()) return false
            // Brackets/quotes may only survive from the original
            // (existing notepad text), never be invented; ; and :
            // are punctuation a re-check may legitimately settle.
            if (candidate.any {
                    it in "()[]{}<>\"“”«»" && it !in original
                }
            ) return false
            fun words(s: String) = s
                .replace(Regex("[।,?!…;:]"), " ")
                .replace(Regex("(?<=\\S)\\.(?=\\s|$)"), " ")
                .split(Regex("\\s+"))
                .map { it.trim('(', ')', '[', ']', '{', '}', '<', '>',
                    '"', '“', '”', '«', '»', '\'', '’') }
                .filter { it.isNotBlank() }
            return words(original) == words(candidate)
        }

        /**
         * Gemini/Groq over-use "?": a question mark closing a
         * segment with no question syntax (no question word, no
         * listener-question form, কি যেন statement) becomes a
         * dari/period. Real questions keep "?".
         */
        internal fun repairQuestionOveruse(text: String): String {
            if ('?' !in text) return text
            val out = StringBuilder(); var start = 0
            for (i in text.indices) {
                val c = text[i]
                if (c !in "।.?!") continue
                // Decimal/abbreviation dot is not a terminal:
                // "কত টাকা 3.5 হাজার" must not become "3?5".
                if (c == '.' && i + 1 < text.length &&
                    !text[i + 1].isWhitespace()
                ) continue
                val segment = text.substring(start, i)
                val replacement = if (c == '?' && segment.isNotBlank() &&
                    !isQuestionText(segment.trim())
                ) {
                    if (isBanglaDominant(segment)) '।' else '.'
                } else c
                out.append(segment).append(replacement); start = i + 1
            }
            out.append(text.substring(start)); return out.toString()
        }

        /**
         * Re-check merge: fresh model/grammar marks plus the
         * marks already in the editor (pause commas a fresh
         * per-segment run cannot know about). Per word: a fresh
         * terminal (। . ? !) wins, else the existing terminal
         * stays; a comma from either side stays when no terminal
         * closes the word. Null when the word sequences differ
         * (caller then uses the fresh text alone, still guarded
         * punctuation-only against the raw words).
         */
        internal fun mergeRecheckMarks(
            current: String,
            fresh: String
        ): String? {
            fun tokens(s: String) = s.split(Regex("\\s+"))
                .filter { it.isNotBlank() }
            val cur = tokens(current)
            val new = tokens(fresh)
            if (cur.size != new.size || cur.isEmpty()) return null
            val markChars = charArrayOf('।', ',', '?', '!', '.', ';', ':')
            val out = ArrayList<String>(cur.size)
            for (i in cur.indices) {
                val curCore = cur[i].trimEnd(*markChars)
                val newCore = new[i].trimEnd(*markChars)
                if (curCore != newCore || curCore.isEmpty()) return null
                val curMark = cur[i].substring(curCore.length)
                val newMark = new[i].substring(newCore.length)
                val mark = when {
                    newMark.any { it in "।.?!" } ->
                        newMark.first { it in "।.?!" }.toString()
                    curMark.any { it in "।.?!" } ->
                        curMark.first { it in "।.?!" }.toString()
                    ',' in newMark || ',' in curMark -> ","
                    else -> newMark.ifEmpty { curMark }
                }
                out += curCore + mark
            }
            return out.joinToString(" ")
        }

        internal fun cleanPunctuation(text: String): String = text
            .replace(Regex("\\s+([।,?!;:])"), "$1")
            .replace("?।", "?").replace("!।", "!")
            .replace("।।", "।").replace("??", "?").replace("!!", "!")
            .replace(Regex("([।?!])\\s+([।?!])"), "$1")

        /**
         * Whole-session re-analysis: repair list dari, read
         * grammar commas off the full text, and (final only)
         * settle the terminal mark. Provisional partial analysis
         * adds no terminal mark, so marks stay revisable.
         */
        internal fun analyzeSession(text: String, isFinal: Boolean): String {
            val repaired = repairSentenceTerminals(
                VoiceSentenceAnalysis.repairListDari(
                    cleanPunctuation(text.trim())
                )
            )
            val withCommas = VoiceSentenceAnalysis.addInternalCommas(repaired)
            if (!isFinal) return withCommas
            val core = withCommas.trimEnd('"', '\'', '”', '’', ')', ']', '}', '»')
            if (core.isNotEmpty() && core.last() in TERMINAL_PUNCTUATION &&
                VoiceSentenceAnalysis.listContinuationTerminal(withCommas) == null
            ) {
                return withCommas
            }
            return punctuateFinal(withCommas)
        }

        /**
         * Rolling repair of earlier sentence terminals: a dari
         * that closed a question/emotion sentence mid-session
         * becomes "?" / "!" once the whole session is re-read
         * (user device 2026-12-11: "ও মাই গড! কি বললা এটা।" —
         * the question sentence kept its dari because only the
         * final terminal of the session was ever settled).
         * Correct dari, "?" and "!" are untouched; quoted
         * segments are never rewritten.
         */
        internal fun repairSentenceTerminals(text: String): String {
            if (text.none { it in "।.?" }) return text
            val out = StringBuilder()
            var start = 0
            for (i in text.indices) {
                val c = text[i]
                if (c !in "।.?!") continue
                val segment = text.substring(start, i)
                val trimmed = segment.trim()
                val replacement = when {
                    trimmed.isEmpty() ||
                        trimmed.any { it in "\"“”" } -> c
                    // Rolling revision the other way: a "?" that
                    // closed an indefinite কি যেন statement
                    // ("তুমি এখানে দাঁড়িয়ে কি যেন করছো?" —
                    // user correction 2026-12-11, prosno kora
                    // hoy nai) becomes a dari once the whole
                    // session is re-read. A real question's "?"
                    // and every "!" stay untouched.
                    c == '?' &&
                        (VoiceSentenceAnalysis
                            .isIndefiniteJenoStatement(trimmed) ||
                            VoiceSentenceAnalysis
                                .isIndirectQuestionStatement(trimmed)) &&
                        !VoiceTextEmotion.analyze(trimmed).exclamatory -> '।'
                    c !in "।." -> c
                    isQuestionText(trimmed) -> '?'
                    VoiceTextEmotion.analyze(trimmed).exclamatory -> '!'
                    else -> c
                }
                out.append(segment).append(replacement)
                start = i + 1
            }
            out.append(text.substring(start))
            return out.toString()
        }

        internal fun punctuateFinal(text: String): String {
            val trimmed = cleanPunctuation(text.trim())
            if (trimmed.isEmpty()) return trimmed
            // Already punctuated, possibly inside a closing quote or
            // bracket: সে বলল "আমি যাব।" must not gain another dari.
            val core = trimmed.trimEnd('"', '\'', '”', '’', ')', ']', '}', '»')
            if (core.isNotEmpty() && core.last() in TERMINAL_PUNCTUATION) {
                // Whole-sentence clause comma even when the
                // recognizer already supplied the final mark:
                // আমি ঢাকায় থাকি তুমি কোথায় থাকো? gains its comma.
                // Quoted speech (core shorter than trimmed) is
                // never rewritten inside the quote.
                val withCommas = if (core.length == trimmed.length) {
                    repairSentenceTerminals(
                        VoiceSentenceAnalysis.addInternalCommas(trimmed)
                    )
                } else {
                    trimmed
                }
                val commaCore = withCommas.trimEnd(
                    '"', '\'', '”', '’', ')', ']', '}', '»'
                )
                // Recognizer dari/period on a strongly emotional
                // utterance becomes "!": ও মাই গড। -> ও মাই গড!
                // Quoted speech (closing quote after the mark) and
                // "?" / "!" / "…" are never rewritten.
                val emotion = VoiceTextEmotion.analyze(commaCore)
                val listTerminal = VoiceSentenceAnalysis
                    .listContinuationTerminal(withCommas)
                if (listTerminal != null &&
                    commaCore.length == withCommas.length &&
                    commaCore.last() in "।."
                ) {
                    return if (listTerminal == ',') {
                        withCommas.replaceRange(commaCore.length - 1, commaCore.length, ",")
                    } else {
                        withCommas.removeRange(commaCore.length - 1, commaCore.length)
                    }
                }
                return when {
                    // Recognizer "?" on an indefinite কি যেন
                    // statement becomes a dari ("তুমি এখানে
                    // দাঁড়িয়ে কি যেন করছো?" -> "…করছো।").
                    commaCore.length == withCommas.length &&
                        commaCore.last() == '?' &&
                        isNonQuestionFinalClause(commaCore) &&
                        !emotion.exclamatory ->
                        withCommas.replaceRange(
                            commaCore.length - 1, commaCore.length, "।"
                        )
                    commaCore.length == withCommas.length &&
                        commaCore.last() in "।." && emotion.exclamatory &&
                        (emotion.exclamatoryConstruction ||
                            !isQuestionText(commaCore)) ->
                        withCommas.replaceRange(
                            commaCore.length - 1, commaCore.length, "!"
                        )
                    // Recognizer dari on a question the whole
                    // sentence makes clear (বুঝতে পারছো।,
                    // তুমি কোথায় থাকো।) becomes "?".
                    commaCore.length == withCommas.length &&
                        commaCore.last() in "।." &&
                        isQuestionText(commaCore) ->
                        withCommas.replaceRange(
                            commaCore.length - 1, commaCore.length, "?"
                        )
                    else -> withCommas
                }
            }
            val body = repairSentenceTerminals(
                VoiceSentenceAnalysis.addInternalCommas(
                    trimmed.trimEnd(',', ';', ':', '،')
                )
            )
            if (body.isEmpty()) return trimmed
            // "Really?," -> comma stripped above would re-add "?".
            val bodyCore = body.trimEnd('"', '\'', '”', '’', ')', ']', '}', '»')
            if (bodyCore.isNotEmpty() && bodyCore.last() in TERMINAL_PUNCTUATION) return body
            // Text emotion analysis (ও মাই গড, আমি অনেক খুশি
            // হয়েছি, খুব খারাপ খবর শুনলাম) earns "!"; a real
            // question still wins "?", except the কী সুন্দর /
            // কত ভালো exclamatory construction, which is praise.
            val emotion = VoiceTextEmotion.analyze(body)
            // Mixed Bangla/English is common: check question markers
            // in both languages, and pick dari vs period by which
            // script dominates ("I live in ঢাকা" gets a period).
            val listTerminal = VoiceSentenceAnalysis
                .listContinuationTerminal(body)
            if (listTerminal != null) {
                return if (listTerminal == ',') "$body," else body
            }
            return body + when {
                emotion.exclamatory &&
                    (emotion.exclamatoryConstruction || !isQuestionText(body)) -> "!"
                isQuestionText(body) -> "?"
                isBanglaDominant(body) -> "।"
                else -> "."
            }
        }

        internal fun isBanglaDominant(text: String): Boolean {
            val banglaChars = text.count { it in '\u0980'..'\u09FF' }
            val latinChars = text.count { it in 'a'..'z' || it in 'A'..'Z' }
            return banglaChars >= latinChars && banglaChars > 0
        }

        /**
         * The final clause (after the last terminal mark) is an
         * indefinite কি যেন or indirect কিনা/wh statement
         * ("কোন কিছু হইতেছে কিনা এটা তো আমি বুঝতে পারতেছি
         * না।"), so its terminal is a dari
         * even when an earlier sentence in the same text really
         * was a question.
         */
        internal fun isNonQuestionFinalClause(text: String): Boolean {
            val core = text.trim()
                .trimEnd('"', '\'', '”', '’', ')', ']', '}', '»')
                .trimEnd('।', '.', '?', '!', '…')
            val lastTerminal = core.lastIndexOfAny(charArrayOf('।', '?', '!'))
            val finalClause = if (lastTerminal >= 0) {
                core.substring(lastTerminal + 1)
            } else {
                core
            }
            val clause = finalClause.trim()
            return VoiceSentenceAnalysis
                .isIndefiniteJenoStatement(clause) ||
                VoiceSentenceAnalysis
                    .isIndirectQuestionStatement(clause)
        }

        internal fun isQuestionText(text: String): Boolean {
            val body = text.trim()
            // কি/কী যেন + verb is indefinite something, a
            // statement ("তুমি এখানে দাঁড়িয়ে কি যেন করছো।",
            // "সে কি যেন বলল।", "কি যেন একটা হয়েছে।"), not a
            // question — unless direct-question syntax sits
            // outside the যেন phrase ("কি যেন বললে তুমি?"),
            // which the helper already excludes.
            if (isNonQuestionFinalClause(body)) return false
            val words = body.split(' ').filter { it.isNotBlank() }
                .map { it.trim('“', '‘', '"', '\'', ',', '।', '.', '?', '!', ';', ':') }
            val first = words.firstOrNull()?.lowercase() ?: ""
            // Indirect/reported question is a statement:
            // "আমি জানি সে কোথায় গেছে।", "সে বলল কেন যাবে না।"
            // — unless it still ends with a direct question
            // ending ("...নাকি?") or a final listener clause
            // after a comma/dari boundary.
            // Word-boundary + position aware (user device
            // 2026-12-11: "কি বললা এটা।" stayed dari because the
            // substring check body.contains("বলল") matched inside
            // বললা, the second-person verb of a direct question).
            // A reporting marker only embeds what follows it:
            // marker before the question word = reported, question
            // word first = direct ("কি বললে এটা?").
            val finalClause = body.substringAfterLast(',').substringAfterLast('।')
            val reportingMarkers = setOf(
                "জানি", "জানতাম", "বুঝি", "বলল", "বললো", "বললেন",
                "বলেছে", "বলেছেন", "বললাম", "শুনলাম", "শুনেছি"
            )
            val markerIndex = words.indexOfFirst { it in reportingMarkers }
            val questionIndex = words.indexOfFirst {
                it in BANGLA_QUESTION_ANYWHERE || it in BANGLA_QUESTION_STARTERS
            }
            val embedded = markerIndex >= 0 &&
                (questionIndex < 0 || markerIndex < questionIndex) &&
                !VoiceSentenceAnalysis.isListenerQuestion(finalClause)
            val directEnding = BANGLA_QUESTION_ENDINGS.any {
                body == it || body.endsWith(" " + it)
            }
            if (embedded && !directEnding) return false
            // "কোন একদিন যাব।" is an idiom, not a question.
            if ((body.startsWith("কোন এক") || body.startsWith("কোনো ")) &&
                !directEnding
            ) return false
            return first in BANGLA_QUESTION_STARTERS ||
                // Hearsay নাকি after a subject pronoun is a
                // statement ("সে নাকি কাল আসবে।"), not a question;
                // alternative/end নাকি stays interrogative.
                words.indices.any { i ->
                    words[i] in BANGLA_QUESTION_ANYWHERE &&
                        !(words[i] == "নাকি" && i > 0 &&
                            words[i - 1] in setOf(
                                "সে", "ও", "তারা", "তিনি", "এ", "এরা",
                                "ওরা", "আমি", "তুমি", "আপনি"
                            ) && i < words.size - 1)
                } ||
                directEnding ||
                // Direct কিনা question: final কিনা ("তুমি আসবে
                // কিনা?") or listener tail ("সে আসবে কিনা তুমি
                // জানো?"). Indirect কিনা statements already
                // returned false above.
                words.lastOrNull() == "কিনা" ||
                (words.contains("কিনা") && (body.endsWith("তুমি জানো") ||
                    body.endsWith("আপনি জানেন") ||
                    body.endsWith("বুঝতে পারছো") ||
                    body.endsWith("বুঝতে পারছেন"))) ||
                // No question word, but the whole sentence is
                // addressed to the listener: বুঝতে পারছো?,
                // শুনতে পাচ্ছ?, তুমি খেয়েছো?
                VoiceSentenceAnalysis.isListenerQuestion(body) ||
                first in ENGLISH_QUESTION_STARTERS ||
                // "Don't you know?" / "Can't you hear me?"
                first.removeSuffix("n't") in ENGLISH_QUESTION_STARTERS
        }

        /**
         * Maps model-inserted marks back onto the original transcript:
         * key = number of original chars before the mark. The model
         * output is the lowercased transcript with marks inserted;
         * anything else (revised/dropped/added chars) returns null so
         * the caller falls back to the pause rule instead of guessing.
         * Marks the recognizer already supplied are not model marks.
         */
        internal fun modelMarksByRawIndex(
            raw: String,
            modelOutput: String
        ): Map<Int, Char>? {
            val marks = mutableMapOf<Int, Char>()
            var r = 0
            var m = 0
            while (m < modelOutput.length) {
                val mc = modelOutput[m]
                if (r < raw.length &&
                    mc.lowercaseChar() == raw[r].lowercaseChar()
                ) {
                    r++
                    m++
                } else if (mc in MODEL_MARKS) {
                    // Ignore stray marks (start / after a space); one
                    // mark per boundary, a second one is malformed.
                    if (r > 0 && raw[r - 1] != ' ') {
                        if (r in marks) return null
                        marks[r] = mc
                    }
                    m++
                } else {
                    return null
                }
            }
            if (r != raw.length) return null
            return marks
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
