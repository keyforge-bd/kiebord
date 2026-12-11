package com.codepotro.borno.feature.ime.voice

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import com.codepotro.borno.data.DebugLog
import com.codepotro.borno.data.voice.PunctuationPack
import org.json.JSONObject
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.text.Normalizer
import java.util.Locale

/**
 * On-device Bangla punctuation model (YellowMIST-Punct-1.0-INN, int8
 * ONNX, Apache-2.0). The model is an optional download pack
 * (Settings > Voice Typing, see PunctuationPack), not bundled in
 * the APK; without it every call returns null and the pause rule
 * punctuates. Runs once per final
 * voice utterance; the pause-segmented utterance is where the model
 * measured well (F1 0.811 on our voice-style test set, vs 0.657 on
 * joined multi-sentence text). Everything stays on the phone: no
 * network, dictated text never leaves the device.
 *
 * Failure of any kind (model not loaded yet, load error, inference
 * error) returns null and the caller falls back to the pause rule,
 * so voice typing can never break because of the model.
 */
class BanglaPunctuationModel(context: Context) {

    private val appContext = context.applicationContext

    @Volatile
    private var session: OrtSession? = null

    @Volatile
    private var vocab: Map<String, Int>? = null

    @Volatile
    private var loadFailed = false

    @Volatile
    private var loadFailedAtMs = 0L

    @Volatile
    private var loading = false

    /** Pack downloaded (Settings > Voice Typing). */
    fun isPackInstalled(): Boolean =
        PunctuationPack.isInstalled(appContext)

    /** Session + vocab loaded: inference will actually run.
     *  A provider-icon re-check waits briefly for this instead
     *  of silently falling back to the pause rule while the
     *  pack is still loading (that read as "recheck does
     *  nothing" on device). */
    fun isReady(): Boolean = session != null && vocab != null

    /** Load attempted and failed (corrupt pack): a re-check
     *  must not burn its whole 3s wait on every tap. */
    fun isLoadFailed(): Boolean = loadFailed && !loading

    /** Loads the model on a background thread; safe to call repeatedly. */
    fun preload() {
        if (session != null || loading) return
        if (loadFailed) {
            // A pack deleted and re-downloaded after a load failure
            // (corrupt file) must get a fresh load attempt: the old
            // sticky flag blocked the model for the process lifetime
            // because the not-installed reset below never ran once
            // the new pack was in place.
            val modelMtime = PunctuationPack.modelFile(appContext).lastModified()
            if (modelMtime <= loadFailedAtMs) return
            loadFailed = false
        }
        // Pack not downloaded yet: stay on the pause rule. This is
        // not a load failure - after the user downloads the pack in
        // Settings, the next voice start must load it.
        if (!PunctuationPack.isInstalled(appContext)) {
            // Allow a fresh load after delete + re-download.
            loadFailed = false
            return
        }
        loading = true
        Thread {
            val started = System.currentTimeMillis()
            try {
                val vocabJson = PunctuationPack.vocabFile(appContext)
                    .bufferedReader(Charsets.UTF_8).use { it.readText() }
                val vocabArray = JSONObject(vocabJson).getJSONArray("vocab")
                val map = HashMap<String, Int>(vocabArray.length() * 2)
                for (i in 0 until vocabArray.length()) {
                    map[vocabArray.getString(i)] = i
                }
                val modelBytes = PunctuationPack.modelFile(appContext).readBytes()
                val options = OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(2)
                    setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                }
                val created = OrtEnvironment.getEnvironment()
                    .createSession(modelBytes, options)
                vocab = map
                session = created
                DebugLog.log(
                    appContext,
                    "punct model loaded ms=${System.currentTimeMillis() - started}"
                )
            } catch (t: Throwable) {
                loadFailed = true
                loadFailedAtMs = System.currentTimeMillis()
                DebugLog.log(appContext, "punct model load failed ${t.javaClass.simpleName}")
            } finally {
                loading = false
            }
        }.apply {
            name = "kiebord-punct-load"
            isDaemon = true
        }.start()
    }

    /**
     * Returns [text] with model punctuation marks inserted
     * (। , ? !), or null when the model is not ready / fails /
     * the text is too long for the 256-char context. The returned
     * text is lowercased (model input form); the caller maps the
     * marks back onto the original transcript.
     */
    fun punctuateOrNull(text: String): String? {
        // Pack deleted in Settings after the session loaded: stop
        // using the in-memory model immediately.
        if (!PunctuationPack.isInstalled(appContext)) return null
        val activeSession = session ?: run {
            preload()
            return null
        }
        val activeVocab = vocab ?: return null
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFC)
            .lowercase(Locale.ROOT)
        if (normalized.isEmpty() || normalized.length > MAX_CHARS) return null
        val started = System.currentTimeMillis()
        return try {
            val seqLen = normalized.length + 1
            val ids = LongArray(SEQ_LENGTH)
            val mask = FloatArray(SEQ_LENGTH)
            ids[0] = (activeVocab[LANG_TOKEN] ?: return null).toLong()
            mask[0] = 1f
            for (i in normalized.indices) {
                ids[i + 1] = (activeVocab[normalized[i].toString()] ?: UNK_ID).toLong()
                mask[i + 1] = 1f
            }
            val env = OrtEnvironment.getEnvironment()
            val shape = longArrayOf(1, SEQ_LENGTH.toLong())
            OnnxTensor.createTensor(env, LongBuffer.wrap(ids), shape).use { idsTensor ->
                OnnxTensor.createTensor(env, FloatBuffer.wrap(mask), shape).use { maskTensor ->
                    activeSession.run(mapOf("ids" to idsTensor, "mask" to maskTensor)).use { result ->
                        @Suppress("UNCHECKED_CAST")
                        val punct = (result[0].value as Array<Array<FloatArray>>)[0]
                        val out = StringBuilder(normalized.length + 8)
                        for (i in normalized.indices) {
                            out.append(normalized[i])
                            val scores = punct[i + 1]
                            var best = 0
                            for (c in 1 until scores.size) {
                                if (scores[c] > scores[best]) best = c
                            }
                            if (best in 1..4) out.append(GLYPHS[best])
                        }
                        DebugLog.log(
                            appContext,
                            "punct model run chars=${normalized.length} " +
                                "ms=${System.currentTimeMillis() - started}"
                        )
                        out.toString()
                    }
                }
            }
        } catch (t: Throwable) {
            DebugLog.log(appContext, "punct model run failed ${t.javaClass.simpleName}")
            null
        }
    }

    companion object {
        private const val LANG_TOKEN = "<|lang:ben_Beng|>"
        private const val UNK_ID = 1
        private const val SEQ_LENGTH = 256

        /** One slot is the language token; keep a small safety margin. */
        const val MAX_CHARS = 240

        // Classes: none, period, comma, question, exclaim (ben_Beng glyphs).
        private val GLYPHS = charArrayOf(' ', '।', ',', '?', '!')
    }
}
