package com.codepotro.borno.feature.ime.voice

import android.content.Context
import com.codepotro.borno.data.DebugLog
import com.codepotro.borno.data.GeminiKeyStore
import com.codepotro.borno.data.GroqKeyStore
import com.codepotro.borno.data.ProviderQuotaState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Quota guard (user concern 2026-12-11: Gemini quota শেষ হয়ে যায়).
 * Pure logic, unit-tested: one call per final utterance, identical
 * utterances served from cache, and after a 429 the provider is
 * not called again until the cooldown passes — no retry loop
 * burning quota. Groq gets the same treatment as fallback.
 */
internal class VoicePunctuationQuotaGuard(
    private val cooldownMs: Long = 30 * 60 * 1000L,
    private val cacheTtlMs: Long = 10 * 60 * 1000L,
    private val maxCache: Int = 64
) {
    private data class Entry(val candidate: String?, val atMs: Long, val provider: String = "ondevice")

    private val cache = LinkedHashMap<String, Entry>()
    private var geminiCooldownUntil = 0L
    private var groqCooldownUntil = 0L

    fun cached(raw: String, nowMs: Long): Triple<Boolean, String?, String> {
        val e = cache[raw] ?: return Triple(false, null, "ondevice")
        if (nowMs - e.atMs > cacheTtlMs) {
            cache.remove(raw)
            return Triple(false, null, "ondevice")
        }
        return Triple(true, e.candidate, e.provider)
    }

    fun remember(raw: String, candidate: String?, nowMs: Long, provider: String = "ondevice") {
        cache[raw] = Entry(candidate, nowMs, provider)
        while (cache.size > maxCache) cache.remove(cache.keys.first())
    }

    fun geminiAllowed(nowMs: Long): Boolean = nowMs >= geminiCooldownUntil
    fun groqAllowed(nowMs: Long): Boolean = nowMs >= groqCooldownUntil

    /** Provider the next call will actually start with, for the
     *  voice-bar logo before onProvider fires. Without this the
     *  bar reset to the Gemini logo at every utterance/voice
     *  start even during the 30-min quota cooldown, so while
     *  Groq was doing all the work its logo only flashed during
     *  the HTTP call itself (user report 2026-12-11). */
    // Auto-switch state machine (user 2026-12-11): Gemini
    // limit -> Groq automatically; cooldown/reset passes ->
    // Gemini comes back by itself; Groq limit too -> on-device.
    // Key presence is part of the state: with no Gemini key the
    // bar must not show Gemini and then flip to Groq mid-call.
    fun expectedProvider(
        nowMs: Long,
        geminiKeyPresent: Boolean = true,
        groqKeyPresent: Boolean = true,
        // Provider the user chose in the long-press popup
        // (persisted): it stays first always; the other cloud
        // provider is only a quota fallback, and the chosen
        // one returns by itself after its cooldown/reset.
        preferred: String = "gemini"
    ): String {
        val order = if (preferred == "groq") {
            listOf("groq" to (groqKeyPresent && groqAllowed(nowMs)),
                "gemini" to (geminiKeyPresent && geminiAllowed(nowMs)))
        } else {
            listOf("gemini" to (geminiKeyPresent && geminiAllowed(nowMs)),
                "groq" to (groqKeyPresent && groqAllowed(nowMs)))
        }
        return order.firstOrNull { it.second }?.first ?: "ondevice"
    }
    fun geminiQuotaHit(nowMs: Long) { geminiCooldownUntil = nowMs + cooldownMs }
    fun groqQuotaHit(nowMs: Long) { groqCooldownUntil = nowMs + cooldownMs }
    val geminiCooldownUntilMs: Long get() = geminiCooldownUntil
    val groqCooldownUntilMs: Long get() = groqCooldownUntil
    fun restoreCooldowns(geminiUntilMs: Long, groqUntilMs: Long) {
        geminiCooldownUntil = geminiUntilMs
        groqCooldownUntil = groqUntilMs
    }
}

/**
 * When a batched Gemini call is worth its quota (user
 * 2026-12-11: limit কম কাটাও, performance ঠিক রেখে; mic off
 * পর্যন্ত সব word track). On-device Pause/Yellow punctuation is
 * already in the editor instantly for every segment, so Gemini
 * is a revision pass, not the live path: finals accumulate and
 * ONE call re-reads the whole session when enough context has
 * gathered (>=15 pending words or >=3 pending segments) or the
 * mic turns off. A whole session of <=5 words never calls at
 * all — the on-device terminal/comma rules already settle a
 * short statement/question, so skipping is safe. Identical
 * session text is still cache-served by the quota guard.
 */
internal object VoiceGeminiBatchPolicy {
    enum class Decision { WAIT, FLUSH, SKIP_ONDEVICE }

    const val FLUSH_PENDING_WORDS = 15
    const val FLUSH_PENDING_SEGMENTS = 3
    const val SHORT_SESSION_WORDS = 5

    fun decide(
        pendingSegments: Int,
        pendingWords: Int,
        sessionWords: Int,
        micOff: Boolean,
        // Provider-icon tap re-check (user 2026-12-11): explicit
        // user request, so the whole session is re-read now even
        // when the batch is small / already flushed / short.
        // Quota cooldowns in the punctuator still apply.
        force: Boolean = false
    ): Decision = when {
        force -> Decision.FLUSH
        pendingSegments <= 0 -> Decision.WAIT
        micOff && sessionWords <= SHORT_SESSION_WORDS ->
            Decision.SKIP_ONDEVICE
        micOff -> Decision.FLUSH
        pendingWords >= FLUSH_PENDING_WORDS ||
            pendingSegments >= FLUSH_PENDING_SEGMENTS -> Decision.FLUSH
        else -> Decision.WAIT
    }
}

/**
 * Gemini voice punctuation (user 2026-12-11: Gemini feature voice-e).
 *
 * Privacy contract: this runs ONLY when the user explicitly
 * selected the Gemini punctuation mode, and ONLY the dictated
 * final utterance text is sent — never general typing/keystrokes,
 * never partials. Own API keys reused from translator Settings
 * (encrypted stores), never logged; dictated text never logged.
 *
 * Quota contract: exactly one Gemini call per final utterance
 * (identical utterances cached), no retries. On quota/429/error
 * one Groq call if its key exists, then the caller keeps the
 * Pause/Yellow fallback already in the editor. Mic stays on.
 */
class GeminiVoicePunctuator(private val context: Context) {

    data class Result(val candidate: String?, val status: String, val provider: String = "ondevice")

    private val guard = VoicePunctuationQuotaGuard().apply {
        // Cooldowns survive process death: in-memory only meant
        // every keyboard restart forgot the Gemini limit, tried
        // Gemini again, showed its logo, then flipped to Groq —
        // exactly the "সবগুলোই দেখাচ্ছে" confusion (2026-12-11).
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        restoreCooldowns(
            prefs.getLong(KEY_GEMINI_UNTIL, 0L),
            prefs.getLong(KEY_GROQ_UNTIL, 0L)
        )
    }

    // Finals can arrive while the previous call is still in
    // flight: without serializing, identical utterances both
    // miss the cache and both spend quota, two 429s both pass
    // the cooldown check, and the plain LinkedHashMap cache is
    // mutated from several IO threads at once.
    private val mutex = Mutex()

    /** Translator and voice share ProviderQuotaState prefs, but
     *  the guard only restored them at construction: a translator
     *  429 (or success clearing the cooldown) never reached the
     *  voice logo/calls until process restart. Re-read before
     *  every decision; voice's own hits write the same prefs. */
    private fun refreshCooldownsFromPrefs() {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        guard.restoreCooldowns(
            prefs.getLong(KEY_GEMINI_UNTIL, 0L),
            prefs.getLong(KEY_GROQ_UNTIL, 0L)
        )
    }

    /** Logo to show before the next call starts (quota-aware). */
    fun expectedProvider(preferred: String = "gemini"): String {
        refreshCooldownsFromPrefs()
        return guard.expectedProvider(
        System.currentTimeMillis(),
        preferred = preferred,
        geminiKeyPresent = !try {
            GeminiKeyStore.load(context)
        } catch (_: Throwable) { null }.isNullOrBlank(),
        groqKeyPresent = !try {
            GroqKeyStore.load(context)
        } catch (_: Throwable) { null }.isNullOrBlank()
        )
    }

    suspend fun punctuate(
        raw: String,
        geminiModel: String,
        groqModel: String,
        // Fired on the IO thread just before each provider call
        // (and on cache hit) so the voice-bar icon can animate
        // the provider actually working, translator-style.
        onProvider: (String) -> Unit = {},
        // Provider-icon tap re-check: bypass the cache (same
        // regenerate-on-logo-tap contract as the translator) so
        // a wrong cached candidate can actually be fixed.
        // Cooldowns are NOT bypassed: a 429 provider is still
        // not called again until its cooldown passes.
        forceRefresh: Boolean = false,
        preferredProvider: String = "gemini"
    ): Result = mutex.withLock {
        withContext(Dispatchers.IO) {
        val text = raw.trim()
        if (text.isEmpty() || text.length > MAX_CHARS) {
            return@withContext Result(null, "", "ondevice")
        }
        refreshCooldownsFromPrefs()
        val now = System.currentTimeMillis()
        // Cache is per preferred provider: a Gemini candidate
        // must not pose as the chosen Groq provider (or back).
        val cacheKey = preferredProvider + "\n" + text
        val (hit, cachedCandidate, cachedProvider) = guard.cached(cacheKey, now)
        if (hit && !forceRefresh) {
            onProvider(cachedProvider)
            DebugLog.log(context, "voice punct cache hit, no request")
            return@withContext Result(
                cachedCandidate,
                if (cachedCandidate != null) "" else fallbackStatus(preferredProvider),
                cachedProvider
            )
        }

        var status = fallbackStatus(preferredProvider)
        var candidate: String? = null
        var provider = "ondevice"
        // Chosen provider first, always (long-press popup choice
        // persists); the other is quota/no-key fallback only,
        // then on-device. After cooldown the chosen one is
        // tried first again by itself.
        val order = if (preferredProvider == "groq") {
            listOf("groq", "gemini")
        } else {
            listOf("gemini", "groq")
        }
        var primaryQuotaOrNoKey = false
        var primaryNoKey = false
        for ((index, name) in order.withIndex()) {
            if (candidate != null) break
            val key = try {
                if (name == "gemini") GeminiKeyStore.load(context)
                else GroqKeyStore.load(context)
            } catch (_: Throwable) { null }
            val allowed = if (name == "gemini") {
                guard.geminiAllowed(System.currentTimeMillis())
            } else {
                guard.groqAllowed(System.currentTimeMillis())
            }
            if (key.isNullOrBlank() || !allowed) {
                if (index == 0) {
                    primaryQuotaOrNoKey = true
                    primaryNoKey = key.isNullOrBlank()
                    status = if (key.isNullOrBlank()) {
                        if (name == "gemini") STATUS_NO_GEMINI_KEY_GROQ
                        else STATUS_NO_GROQ_KEY_GEMINI
                    } else if (name == "gemini") {
                        STATUS_GEMINI_QUOTA_GROQ
                    } else {
                        STATUS_GROQ_QUOTA_GEMINI
                    }
                }
                continue
            }
            onProvider(name)
            val t0 = System.currentTimeMillis()
            val (out, error) = if (name == "gemini") {
                callGemini(key, geminiModel, text)
            } else {
                callGroq(key, groqModel, text)
            }
            candidate = out?.let { validated(text, it) }
            DebugLog.log(
                context,
                "voice punct $name " +
                    if (candidate != null) "OK ${System.currentTimeMillis() - t0}ms"
                    else "FAIL $error ${System.currentTimeMillis() - t0}ms"
            )
            if (candidate != null) {
                provider = name
                ProviderQuotaState.recordSuccess(
                    context, name, System.currentTimeMillis()
                )
                if (!primaryQuotaOrNoKey) status = ""
            }
            if (error.contains("429")) {
                if (name == "gemini") {
                    guard.geminiQuotaHit(System.currentTimeMillis())
                } else {
                    guard.groqQuotaHit(System.currentTimeMillis())
                }
                ProviderQuotaState.recordQuotaHit(
                    context, name, System.currentTimeMillis()
                )
                if (index == 0) {
                    primaryQuotaOrNoKey = true
                    status = if (name == "gemini") {
                        STATUS_GEMINI_QUOTA_GROQ
                    } else {
                        STATUS_GROQ_QUOTA_GEMINI
                    }
                } else if (candidate == null) {
                    // Both-quota only when the chosen provider
                    // really hit quota; chosen-with-no-key plus
                    // fallback 429 is not "both quota".
                    status = if (primaryNoKey) {
                        fallbackStatus(preferredProvider)
                    } else {
                        STATUS_BOTH_QUOTA
                    }
                }
            } else if (candidate == null && index == order.lastIndex &&
                !primaryQuotaOrNoKey
            ) {
                status = fallbackStatus(preferredProvider)
            }
        }
        if (candidate == null && primaryQuotaOrNoKey &&
            status != STATUS_BOTH_QUOTA
        ) {
            // Fallback could not run either (no key/cooldown):
            // on-device rules already in the editor stay.
            status = fallbackStatus(preferredProvider)
        }

        // Never cache a failure: a no-key/network/429 miss cached
        // for 10 min made the same sentence keep failing (with a
        // false "quota" status) even after the user added a key.
        if (candidate != null) {
            guard.remember(cacheKey, candidate, System.currentTimeMillis(), provider)
        }
        Result(candidate, status, provider)
        }
    }

    /** On-device fallback status naming the CHOSEN provider:
     *  Groq-first mode must not report "Gemini quota sesh" when
     *  Groq was the one that could not run (bug hunt 2026-12-12). */
    private fun fallbackStatus(preferredProvider: String): String =
        if (preferredProvider == "groq") STATUS_GROQ_FALLBACK
        else STATUS_FALLBACK

    private fun validated(raw: String, out: String): String? {
        var clean = out.trim()
            .removePrefix("```").removeSuffix("```").trim()
            .trim('"', '“', '”')
            .lineSequence().firstOrNull()?.trim().orEmpty()
        // English utterance: a dari from the model is a period.
        if (raw.none { it in '\u0980'..'\u09FF' }) clean = clean.replace('।', '.')
        clean = VoiceSessionTracker.repairQuestionOveruse(clean)
        return clean.takeIf {
            VoiceSessionTracker.isPunctuationOnlyRevision(raw, it)
        }
    }

    private fun prompt(text: String): String =
        if (text.none { it in '\u0980'..'\u09FF' }) {
            // English dictation must not get the Bangla-only prompt:
            // it forbade the period and invited a dari instead.
            "Add punctuation only to this dictated English text. " +
                "Use only . , ? ! where they belong. Do not change, " +
                "add, remove or reorder any word or spelling. " +
                "Return only the punctuated text, nothing else." +
                "\n\nText: $text"
        } else "Add punctuation only to this dictated Bangla text. " +
            "Use only । , ? ! where they belong. Do not change, " +
            "add, remove or reorder any word or spelling. " +
            "Examples: \"তুমি এখানে দাঁড়িয়ে কি যেন করছো\" -> " +
            "\"তুমি এখানে দাঁড়িয়ে কি যেন করছো।\" (কি যেন = " +
            "something, not a question); \"কি বললা এটা\" -> " +
            "\"কি বললা এটা?\"; \"কোন কিছু হইতেছে কিনা এটা " +
            "তো আমি বুঝতে পারতেছি না\" -> \"কোন কিছু হইতেছে " +
            "কিনা এটা তো আমি বুঝতে পারতেছি না।\" (indirect " +
            "কিনা statement, not a question); a spoken list " +
            "keeps commas, no " +
            "দাঁড়ি inside the list. Return only the punctuated " +
            "text, nothing else. Use ? only for a real question; " +
            "a statement ends with দাঁড়ি, never ?.\n\nText: $text"

    private fun callGemini(
        apiKey: String,
        model: String,
        text: String
    ): Pair<String?, String> {
        val safeKey = apiKey.filter { !it.isWhitespace() }
        if (safeKey.isEmpty()) return null to "empty key"
        val configured = model.trim().removePrefix("models/")
            .takeIf { it.matches(Regex("[A-Za-z0-9._-]+")) }
        val useModel = configured
            ?.takeIf { it != "gemini-flash-latest" && !it.startsWith("gemini-2.5") }
            ?: "gemini-3.5-flash-lite"
        val body = JSONObject()
            .put("contents", JSONArray().put(
                JSONObject().put("parts",
                    JSONArray().put(JSONObject().put("text", prompt(text))))))
            .put("generationConfig", JSONObject()
                .put("temperature", 0.0)
                .put("maxOutputTokens", (text.length * 2).coerceIn(256, 2048)))
            .toString()
        return try {
            val url = URL(
                "https://generativelanguage.googleapis.com/v1beta/models/" +
                    URLEncoder.encode(useModel, "UTF-8") + ":generateContent"
            )
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; connectTimeout = 5000; readTimeout = 8000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("x-goog-api-key", safeKey)
            }
            try {
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code !in 200..299) return null to "HTTP $code"
                val resp = conn.inputStream.use { readCapped(it) }
                val parts = JSONObject(resp).optJSONArray("candidates")
                    ?.takeIf { it.length() > 0 }?.getJSONObject(0)
                    ?.optJSONObject("content")?.optJSONArray("parts")
                    ?: return null to "empty"
                val sb = StringBuilder()
                for (i in 0 until parts.length()) {
                    sb.append(parts.getJSONObject(i).optString("text"))
                }
                sb.toString().trim().takeIf { it.isNotEmpty() } to ""
            } finally {
                try { conn.disconnect() } catch (_: Throwable) {}
            }
        } catch (e: Throwable) {
            null to e.javaClass.simpleName
        }
    }

    private fun callGroq(
        apiKey: String,
        model: String,
        text: String
    ): Pair<String?, String> {
        val safeKey = apiKey.filter { !it.isWhitespace() }
        if (safeKey.isEmpty()) return null to "empty key"
        val useModel = model.trim()
            .takeIf { it.isNotBlank() && !it.startsWith("gemini") && !it.startsWith("llama") }
            ?: "openai/gpt-oss-20b"
        val body = JSONObject()
            .put("model", useModel)
            .put("messages", JSONArray().put(
                JSONObject().put("role", "user").put("content", prompt(text))))
            .put("temperature", 0.0)
            .put("max_tokens", (text.length * 2).coerceIn(256, 2048))
            .toString()
        return try {
            val conn = (URL("https://api.groq.com/openai/v1/chat/completions")
                .openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; connectTimeout = 5000; readTimeout = 8000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $safeKey")
            }
            try {
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code !in 200..299) return null to "HTTP $code"
                val resp = conn.inputStream.use { readCapped(it) }
                val out = JSONObject(resp).optJSONArray("choices")
                    ?.takeIf { it.length() > 0 }?.getJSONObject(0)
                    ?.optJSONObject("message")?.optString("content")?.trim()
                    ?.takeIf { it.isNotEmpty() }
                out to if (out == null) "empty" else ""
            } finally {
                try { conn.disconnect() } catch (_: Throwable) {}
            }
        } catch (e: Throwable) {
            null to e.javaClass.simpleName
        }
    }

    // Capped streaming read, same as the translator: readBytes()
    // on a chunked/endless body OOMs the IME before any check.
    private fun readCapped(input: java.io.InputStream): String {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > 200_000) throw IllegalStateException("response too large")
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    companion object {
        const val MAX_CHARS = 1000
        const val STATUS_GEMINI_QUOTA_GROQ =
            "Gemini quota শেষ — Groq চলছে"
        const val STATUS_NO_GEMINI_KEY_GROQ =
            "Gemini key নেই — Groq চলছে"
        const val STATUS_GROQ_QUOTA_GEMINI =
            "Groq quota শেষ — Gemini চলছে"
        const val STATUS_NO_GROQ_KEY_GEMINI =
            "Groq key নেই — Gemini চলছে"
        const val STATUS_FALLBACK =
            "Gemini quota শেষ — Pause/Yellow চলছে"
        const val STATUS_GROQ_FALLBACK =
            "Groq quota শেষ — Pause/Yellow চলছে"
        const val STATUS_BOTH_QUOTA =
            "Gemini/Groq quota শেষ — on-device চলছে"
        private const val PREFS = "voice_punctuation_quota"
        private const val KEY_GEMINI_UNTIL = "gemini_cooldown_until"
        private const val KEY_GROQ_UNTIL = "groq_cooldown_until"
    }
}
