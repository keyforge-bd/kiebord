package com.codepotro.borno.feature.ime.voice

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import com.codepotro.borno.data.DebugLog
import com.codepotro.borno.data.voice.EnglishPunctuationPack
import java.nio.IntBuffer
import java.util.Locale

/**
 * On-device English punctuation model (Edge-Punct-Casing,
 * CNN-BiLSTM int8 ONNX, Apache-2.0, sherpa-onnx packaging).
 * Optional download pack (Settings > Voice Typing, see
 * EnglishPunctuationPack), not bundled in the APK; without it
 * every call returns null and the pause rule punctuates.
 *
 * Word-level model: each word is unigram-encoded (bpe.vocab,
 * piece + log-score), the first subword of each word is the
 * labelled position, and the model predicts NO_PUNCT / COMMA /
 * PERIOD / QUESTION after each word. It never forces a final
 * mark (streaming design); the caller's final rule adds the
 * terminal period/question. Measured on our 20-sentence
 * voice-style set with that final rule: exact 11/20, F1 0.687
 * (strict gold commas); published breakpoint F1 92.3.
 * Everything stays on the phone; any failure returns null.
 */
class EnglishPunctuationModel(context: Context) {

    private val appContext = context.applicationContext

    @Volatile
    private var session: OrtSession? = null

    @Volatile
    private var vocab: Map<String, Pair<Int, Float>>? = null

    @Volatile
    private var maxPieceLen: Int = 0

    @Volatile
    private var loadFailed = false

    @Volatile
    private var loadFailedAtMs = 0L

    @Volatile
    private var loading = false

    fun isPackInstalled(): Boolean =
        EnglishPunctuationPack.isInstalled(appContext)

    /** Session + vocab loaded: inference will actually run. */
    fun isReady(): Boolean = session != null && vocab != null

    /** Load attempted and failed (corrupt pack): a re-check
     *  must not burn its whole wait on every tap. */
    fun isLoadFailed(): Boolean = loadFailed && !loading

    fun preload() {
        if (session != null || loading) return
        if (loadFailed) {
            val modelMtime =
                EnglishPunctuationPack.modelFile(appContext).lastModified()
            if (modelMtime <= loadFailedAtMs) return
            loadFailed = false
        }
        if (!EnglishPunctuationPack.isInstalled(appContext)) {
            loadFailed = false
            return
        }
        loading = true
        Thread {
            val started = System.currentTimeMillis()
            try {
                val map = HashMap<String, Pair<Int, Float>>(8192)
                var maxLen = 0
                EnglishPunctuationPack.vocabFile(appContext)
                    .bufferedReader(Charsets.UTF_8).useLines { lines ->
                        var index = 0
                        for (line in lines) {
                            val tab = line.lastIndexOf('\t')
                            if (tab <= 0) continue
                            val piece = line.substring(0, tab)
                            val score =
                                line.substring(tab + 1).trim().toFloatOrNull()
                                    ?: continue
                            map[piece] = index to score
                            if (piece.length > maxLen) maxLen = piece.length
                            index++
                        }
                    }
                val modelBytes =
                    EnglishPunctuationPack.modelFile(appContext).readBytes()
                val options = OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(2)
                    setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                }
                val created = OrtEnvironment.getEnvironment()
                    .createSession(modelBytes, options)
                vocab = map
                maxPieceLen = maxLen
                session = created
                DebugLog.log(
                    appContext,
                    "punct en model loaded ms=${System.currentTimeMillis() - started}"
                )
            } catch (t: Throwable) {
                loadFailed = true
                loadFailedAtMs = System.currentTimeMillis()
                DebugLog.log(
                    appContext,
                    "punct en model load failed ${t.javaClass.simpleName}"
                )
            } finally {
                loading = false
            }
        }.apply {
            name = "kiebord-punct-en-load"
            isDaemon = true
        }.start()
    }

    /** Unigram (Viterbi) encode of one word, sherpa-onnx style. */
    private fun encodeWord(
        word: String,
        vocab: Map<String, Pair<Int, Float>>
    ): List<Int> {
        val text = "▁" + word.lowercase(Locale.ROOT)
            .trim(',', '.', '?', '!', ';', ':', '"', '\'')
        if (text.length <= 1) return listOf(UNK_ID)
        val n = text.length
        val dp = FloatArray(n + 1) { Float.NEGATIVE_INFINITY }
        val backPos = IntArray(n + 1) { -1 }
        val backId = IntArray(n + 1) { UNK_ID }
        dp[0] = 0f
        for (i in 0 until n) {
            if (dp[i] == Float.NEGATIVE_INFINITY) continue
            val end = minOf(n, i + maxPieceLen)
            for (j in i + 1..end) {
                val entry = vocab[text.substring(i, j)] ?: continue
                val value = dp[i] + entry.second
                if (value > dp[j]) {
                    dp[j] = value
                    backPos[j] = i
                    backId[j] = entry.first
                }
            }
        }
        if (backPos[n] < 0) return listOf(UNK_ID)
        val out = mutableListOf<Int>()
        var j = n
        while (j > 0) {
            out += backId[j]
            j = backPos[j]
        }
        return out.reversed()
    }

    /**
     * Returns [text] with model marks (, . ?) inserted after
     * words, original words/casing untouched, or null when the
     * model is not ready / fails / text is too long.
     */
    fun punctuateOrNull(text: String): String? {
        if (!EnglishPunctuationPack.isInstalled(appContext)) return null
        val activeSession = session ?: run {
            preload()
            return null
        }
        val activeVocab = vocab ?: return null
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty() || words.size > MAX_WORDS) return null
        val started = System.currentTimeMillis()
        return try {
            val tokens = mutableListOf(BOS_ID)
            val valids = mutableListOf(1)
            for (word in words) {
                val wordTokens = encodeWord(word, activeVocab)
                if (tokens.size + wordTokens.size > SEQ_LENGTH - 1) return null
                tokens += wordTokens
                valids += 1
                repeat(wordTokens.size - 1) { valids += 0 }
            }
            tokens += EOS_ID
            valids += 1
            val labelLen = valids.count { it == 1 }
            while (tokens.size < SEQ_LENGTH) {
                tokens += 0
                valids += 0
            }
            val env = OrtEnvironment.getEnvironment()
            val shape = longArrayOf(1, SEQ_LENGTH.toLong())
            OnnxTensor.createTensor(
                env, IntBuffer.wrap(tokens.toIntArray()), shape
            ).use { tokenTensor ->
                OnnxTensor.createTensor(
                    env, IntBuffer.wrap(valids.toIntArray()), shape
                ).use { validTensor ->
                    OnnxTensor.createTensor(
                        env, IntBuffer.wrap(intArrayOf(labelLen)),
                        longArrayOf(1)
                    ).use { labelTensor ->
                        activeSession.run(
                            mapOf(
                                "token_ids" to tokenTensor,
                                "valid_ids" to validTensor,
                                "label_lens" to labelTensor
                            )
                        ).use { result ->
                            @Suppress("UNCHECKED_CAST")
                            val punct =
                                (result[1].value as Array<FloatArray>)
                            if (punct.size < words.size) return null
                            val out = StringBuilder(text.length + 8)
                            for (i in words.indices) {
                                if (i > 0) out.append(' ')
                                out.append(words[i])
                                val scores = punct[i]
                                var best = 0
                                for (c in 1 until scores.size) {
                                    if (scores[c] > scores[best]) best = c
                                }
                                // Existing recognizer mark wins.
                                if (best in 1..3 &&
                                    words[i].lastOrNull()?.let { it !in ",.?!" } ?: true
                                ) {
                                    out.append(GLYPHS[best])
                                }
                            }
                            DebugLog.log(
                                appContext,
                                "punct en model run words=${words.size} " +
                                    "ms=${System.currentTimeMillis() - started}"
                            )
                            out.toString()
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            DebugLog.log(
                appContext,
                "punct en model run failed ${t.javaClass.simpleName}"
            )
            null
        }
    }

    companion object {
        private const val UNK_ID = 0
        private const val BOS_ID = 1
        private const val EOS_ID = 2
        private const val SEQ_LENGTH = 200
        const val MAX_WORDS = 80

        // Classes: none, comma, period, question.
        private val GLYPHS = charArrayOf(' ', ',', '.', '?')
    }
}
