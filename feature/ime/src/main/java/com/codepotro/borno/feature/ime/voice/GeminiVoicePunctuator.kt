package com.codepotro.borno.feature.ime.voice

import android.content.Context
import com.codepotro.borno.data.DebugLog
import com.codepotro.borno.data.GeminiKeyStore
import com.codepotro.borno.data.GroqKeyStore
import com.codepotro.borno.data.CloudflareKeyStore
import kotlinx.coroutines.Dispatchers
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
    private data class Entry(val candidate: String?, val atMs: Long)

    private val cache = LinkedHashMap<String, Entry>()
    private var geminiCooldownUntil = 0L
    private var groqCooldownUntil = 0L
    private var cloudflareCooldownUntil = 0L

    fun cached(raw: String, nowMs: Long): Pair<Boolean, String?> {
        val e = cache[raw] ?: return false to null
        if (nowMs - e.atMs > cacheTtlMs) {
            cache.remove(raw)
            return false to null
        }
        return true to e.candidate
    }

    fun remember(raw: String, candidate: String?, nowMs: Long) {
        cache[raw] = Entry(candidate, nowMs)
        while (cache.size > maxCache) cache.remove(cache.keys.first())
    }

    fun geminiAllowed(nowMs: Long): Boolean = nowMs >= geminiCooldownUntil
    fun groqAllowed(nowMs: Long): Boolean = nowMs >= groqCooldownUntil
    fun geminiQuotaHit(nowMs: Long) { geminiCooldownUntil = nowMs + cooldownMs }
    fun groqQuotaHit(nowMs: Long) { groqCooldownUntil = nowMs + cooldownMs }
    fun cloudflareAllowed(nowMs: Long): Boolean = nowMs >= cloudflareCooldownUntil
    fun cloudflareQuotaHit(nowMs: Long) { cloudflareCooldownUntil = nowMs + cooldownMs }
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

    data class Result(val candidate: String?, val status: String)

    private val guard = VoicePunctuationQuotaGuard()

    suspend fun punctuate(
        raw: String,
        geminiModel: String,
        groqModel: String
    ): Result = withContext(Dispatchers.IO) {
        val text = raw.trim()
        if (text.isEmpty() || text.length > MAX_CHARS) {
            return@withContext Result(null, "")
        }
        val now = System.currentTimeMillis()
        val (hit, cachedCandidate) = guard.cached(text, now)
        if (hit) {
            DebugLog.log(context, "voice punct cache hit, no request")
            return@withContext Result(
                cachedCandidate,
                if (cachedCandidate != null) "" else STATUS_FALLBACK
            )
        }

        var status = STATUS_FALLBACK
        var candidate: String? = null

        val geminiKey = try { GeminiKeyStore.load(context) } catch (_: Throwable) { null }
        if (!geminiKey.isNullOrBlank() && guard.geminiAllowed(now)) {
            val t0 = System.currentTimeMillis()
            val (out, error) = callGemini(geminiKey, geminiModel, text)
            candidate = out?.let { validated(text, it) }
            DebugLog.log(
                context,
                "voice punct gemini " +
                    if (candidate != null) "OK ${System.currentTimeMillis() - t0}ms"
                    else "FAIL $error ${System.currentTimeMillis() - t0}ms"
            )
            if (candidate != null) status = ""
            if (error.contains("429")) {
                guard.geminiQuotaHit(System.currentTimeMillis())
                status = STATUS_GEMINI_QUOTA_GROQ
            }
        } else if (geminiKey.isNullOrBlank()) {
            status = STATUS_NO_GEMINI_KEY_GROQ
        } else {
            // In quota cooldown: do not call Gemini at all.
            status = STATUS_GEMINI_QUOTA_GROQ
            DebugLog.log(context, "voice punct gemini quota cooldown, no request")
        }

        if (candidate == null) {
            val groqKey = try { GroqKeyStore.load(context) } catch (_: Throwable) { null }
            if (!groqKey.isNullOrBlank() &&
                guard.groqAllowed(System.currentTimeMillis())
            ) {
                val t0 = System.currentTimeMillis()
                val (out, error) = callGroq(groqKey, groqModel, text)
                candidate = out?.let { validated(text, it) }
                DebugLog.log(
                    context,
                    "voice punct groq fallback " +
                        if (candidate != null) "OK ${System.currentTimeMillis() - t0}ms"
                        else "FAIL $error ${System.currentTimeMillis() - t0}ms"
                )
                if (error.contains("429")) {
                    guard.groqQuotaHit(System.currentTimeMillis())
                }
                if (candidate == null) status = STATUS_FALLBACK
            } else {
                // No Groq key / Groq cooldown: Pause/Yellow rules
                // already in the editor stay. Say so plainly.
                status = if (status == STATUS_GEMINI_QUOTA_GROQ ||
                    status == STATUS_NO_GEMINI_KEY_GROQ
                ) STATUS_FALLBACK else status
            }
        }

        if (candidate == null) {
            val cf = if (CloudflareKeyStore.isEnabled(context)) {
                try { CloudflareKeyStore.load(context) } catch (_: Throwable) { null }
            } else null // backup off by default: Gemini -> Groq -> offline
            if (cf != null && guard.cloudflareAllowed(System.currentTimeMillis())) {
                val t0 = System.currentTimeMillis()
                val (out, error) = callCloudflare(cf.first, cf.second, text)
                candidate = out?.let { validated(text, it) }
                DebugLog.log(context, "voice punct cloudflare fallback " + if (candidate != null) "OK ${System.currentTimeMillis() - t0}ms" else "FAIL $error ${System.currentTimeMillis() - t0}ms")
                if (error.contains("429")) guard.cloudflareQuotaHit(System.currentTimeMillis())
                status = if (candidate != null) STATUS_CLOUDFLARE else STATUS_FALLBACK
            }
        }
        guard.remember(text, candidate, System.currentTimeMillis())
        Result(candidate, status)
    }

    private fun validated(raw: String, out: String): String? {
        val clean = out.trim()
            .removePrefix("```").removeSuffix("```").trim()
            .trim('"', '“', '”')
            .lineSequence().firstOrNull()?.trim().orEmpty()
        return clean.takeIf {
            VoiceSessionTracker.isPunctuationOnlyRevision(raw, it)
        }
    }

    private fun prompt(text: String): String =
        "Add punctuation only to this dictated Bangla text. " +
            "Use only । , ? ! where they belong. Do not change, " +
            "add, remove or reorder any word or spelling. " +
            "Examples: \"তুমি এখানে দাঁড়িয়ে কি যেন করছো\" -> " +
            "\"তুমি এখানে দাঁড়িয়ে কি যেন করছো।\" (কি যেন = " +
            "something, not a question); \"কি বললা এটা\" -> " +
            "\"কি বললা এটা?\"; a spoken list keeps commas, no " +
            "দাঁড়ি inside the list. Return only the punctuated " +
            "text, nothing else.\n\nText: $text"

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
                val resp = conn.inputStream.use { it.readBytes().decodeToString() }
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
                val resp = conn.inputStream.use { it.readBytes().decodeToString() }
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

    private fun callCloudflare(accountId: String, token: String, text: String): Pair<String?, String> {
        val acct = accountId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
        val safe = token.filter { !it.isWhitespace() }
        if (acct.isEmpty() || safe.isEmpty()) return null to "empty key"
        val body = JSONObject().put("model", "@cf/google/gemma-4-26b-a4b-it")
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt(text))))
            .put("temperature", 0.0).put("max_tokens", (text.length * 2).coerceIn(256, 2048)).toString()
        return try {
            val conn = (URL("https://api.cloudflare.com/client/v4/accounts/$acct/ai/v1/chat/completions").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"; connectTimeout = 5000; readTimeout = 10000; doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $safe")
            }
            try {
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code !in 200..299) return null to "HTTP $code"
                val resp = conn.inputStream.use { it.readBytes().decodeToString() }
                val out = JSONObject(resp).optJSONArray("choices")?.takeIf { it.length() > 0 }?.getJSONObject(0)?.optJSONObject("message")?.optString("content")?.trim()?.takeIf { it.isNotEmpty() }
                out to if (out == null) "empty" else ""
            } finally { try { conn.disconnect() } catch (_: Throwable) {} }
        } catch (e: Throwable) { null to e.javaClass.simpleName }
    }

    companion object {
        private const val MAX_CHARS = 1000
        const val STATUS_GEMINI_QUOTA_GROQ =
            "Gemini quota শেষ — Groq চলছে"
        const val STATUS_NO_GEMINI_KEY_GROQ =
            "Gemini key নেই — Groq চলছে"
        const val STATUS_CLOUDFLARE = "Gemini/Groq quota শেষ — Cloudflare চলছে"
        const val STATUS_FALLBACK =
            "Gemini quota শেষ — Pause/Yellow চলছে"
    }
}
