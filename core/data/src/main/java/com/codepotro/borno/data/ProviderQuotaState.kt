package com.codepotro.borno.data

import android.content.Context

/**
 * Gemini/Groq credit state for Settings (user 2026-12-11:
 * Settings-e dekhao credit sesh kina, kokhon reset, reset
 * hoyeche kina). Providers do not tell us the exact reset
 * time, so the reset shown is our 30-minute cooldown estimate:
 * after it passes the keyboard retries the provider and, on
 * success, the state flips to available/reset-done.
 * Same prefs file/keys the voice punctuator already used, so
 * existing cooldowns carry over.
 */
object ProviderQuotaState {
    const val COOLDOWN_MS = 30 * 60 * 1000L
    private const val PREFS = "voice_punctuation_quota"

    enum class Status { AVAILABLE, EXHAUSTED, RESET_DONE }

    data class Info(
        val provider: String,
        val status: Status,
        val cooldownUntilMs: Long,
        val lastQuotaHitMs: Long,
        val lastSuccessMs: Long
    )

    /** Pure status logic, unit-tested. */
    fun statusOf(
        cooldownUntilMs: Long,
        lastSuccessMs: Long,
        nowMs: Long
    ): Status = when {
        cooldownUntilMs > nowMs -> Status.EXHAUSTED
        cooldownUntilMs > 0L && lastSuccessMs < cooldownUntilMs ->
            Status.RESET_DONE
        else -> Status.AVAILABLE
    }

    private fun untilKey(provider: String) =
        if (provider == "groq") "groq_cooldown_until"
        else "gemini_cooldown_until"

    private fun hitKey(provider: String) =
        if (provider == "groq") "groq_quota_hit_at"
        else "gemini_quota_hit_at"

    private fun okKey(provider: String) =
        if (provider == "groq") "groq_last_success_at"
        else "gemini_last_success_at"

    fun recordQuotaHit(context: Context, provider: String, nowMs: Long) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(untilKey(provider), nowMs + COOLDOWN_MS)
            .putLong(hitKey(provider), nowMs)
            .apply()
    }

    fun recordSuccess(context: Context, provider: String, nowMs: Long) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(okKey(provider), nowMs)
            .apply()
    }

    fun info(context: Context, provider: String, nowMs: Long): Info {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val until = prefs.getLong(untilKey(provider), 0L)
        val ok = prefs.getLong(okKey(provider), 0L)
        return Info(
            provider = provider,
            status = statusOf(until, ok, nowMs),
            cooldownUntilMs = until,
            lastQuotaHitMs = prefs.getLong(hitKey(provider), 0L),
            lastSuccessMs = ok
        )
    }
}
