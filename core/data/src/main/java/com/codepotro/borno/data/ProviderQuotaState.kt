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

    /** Pure status logic, unit-tested. A success AFTER the quota
     *  hit proves the provider works again (translator ignores
     *  the voice cooldown and can succeed inside it): that must
     *  flip the state to available at once, not stay "exhausted"
     *  for the full estimate and then "reset done" after it.
     *  RESET_DONE also expires: a reset from days ago is just
     *  available, not a permanent badge. */
    fun statusOf(
        cooldownUntilMs: Long,
        lastSuccessMs: Long,
        nowMs: Long,
        lastQuotaHitMs: Long = 0L
    ): Status = when {
        lastQuotaHitMs > 0L && lastSuccessMs > lastQuotaHitMs ->
            Status.AVAILABLE
        cooldownUntilMs > nowMs -> Status.EXHAUSTED
        cooldownUntilMs > 0L && lastSuccessMs < cooldownUntilMs &&
            nowMs - cooldownUntilMs < RESET_DONE_WINDOW_MS ->
            Status.RESET_DONE
        else -> Status.AVAILABLE
    }

    private const val RESET_DONE_WINDOW_MS = 24 * 60 * 60 * 1000L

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
        // Proven working: clear any cooldown so the voice guard
        // (which re-reads these prefs) stops skipping a provider
        // the translator just used successfully.
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(okKey(provider), nowMs)
            .putLong(untilKey(provider), 0L)
            .apply()
    }

    fun info(context: Context, provider: String, nowMs: Long): Info {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val until = prefs.getLong(untilKey(provider), 0L)
        val ok = prefs.getLong(okKey(provider), 0L)
        return Info(
            provider = provider,
            status = statusOf(until, ok, nowMs, prefs.getLong(hitKey(provider), 0L)),
            cooldownUntilMs = until,
            lastQuotaHitMs = prefs.getLong(hitKey(provider), 0L),
            lastSuccessMs = ok
        )
    }
}
