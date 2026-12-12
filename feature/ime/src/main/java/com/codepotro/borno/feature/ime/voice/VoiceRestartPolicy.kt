package com.codepotro.borno.feature.ime.voice

/**
 * Continuous-dictation restart policy (user device 2026-12-11:
 * "continuous চলতেছে না", then "কথা বলা বন্ধ করলে মাইক বন্ধ
 * হয়ে যায়" — speaking stops, mic turns itself off).
 *
 * Root causes this guards against:
 * - Restarting by cancel()+startListening() on the same
 *   recognizer right after a final/error races the service and
 *   earns ERROR_RECOGNIZER_BUSY / ERROR_CLIENT. Restarts now
 *   destroy the old recognizer first, wait, then create a new
 *   one; busy/client are transient, never cap-counted.
 * - Silence ends a recognizer session (final / NO_MATCH /
 *   SPEECH_TIMEOUT). The restart that follows can earn
 *   ERROR_AUDIO or ERROR_TOO_MANY_REQUESTS, which used to be
 *   treated as terminal and stop()ed dictation — so a pause
 *   turned the mic off and the user had to tap it again. No
 *   recognizer error is terminal now: audio, too-many-requests,
 *   server and network errors all auto-recover with backoff.
 *   Only the user (stop / back / dismiss) or a missing
 *   microphone permission turns the mic off.
 * - An empty silence/final invoked onSpeechDismissed, which
 *   reset the rolling session tracker; only an explicit stop
 *   or missing permission may dismiss the session.
 *
 * Error codes mirror android.speech.SpeechRecognizer constants
 * (kept as plain ints so the policy is unit-testable off-device).
 */
internal object VoiceRestartPolicy {
    const val ERROR_NETWORK_TIMEOUT = 1
    const val ERROR_NETWORK = 2
    const val ERROR_AUDIO = 3
    const val ERROR_SERVER = 4
    const val ERROR_CLIENT = 5
    const val ERROR_SPEECH_TIMEOUT = 6
    const val ERROR_NO_MATCH = 7
    const val ERROR_RECOGNIZER_BUSY = 8
    const val ERROR_INSUFFICIENT_PERMISSIONS = 9
    const val ERROR_TOO_MANY_REQUESTS = 11
    const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
    const val ERROR_LANGUAGE_UNAVAILABLE = 13

    /** What the lifecycle does after a recognizer error. */
    enum class ErrorAction {
        /** Keep the mic on (Listening) and restart the recognizer. */
        RESTART,

        /** Microphone permission missing: mic off with a message. */
        STOP_PERMISSION,

        /** User already stopped: stay off. */
        STOP_USER,
    }

    /**
     * State-machine decision for an error. While the user has
     * dictation switched on, every error except missing
     * permission restarts — silence included — so the mic
     * never turns itself off.
     */
    fun actionForError(error: Int, listeningActive: Boolean): ErrorAction = when {
        !listeningActive -> ErrorAction.STOP_USER
        error == ERROR_INSUFFICIENT_PERMISSIONS -> ErrorAction.STOP_PERMISSION
        else -> ErrorAction.RESTART
    }

    /** User pause / silence: normal continuous listening. */
    fun isSilence(error: Int): Boolean =
        error == ERROR_NO_MATCH || error == ERROR_SPEECH_TIMEOUT

    /** Restart-race errors: recreate and retry, never cap-count. */
    fun isTransient(error: Int): Boolean =
        error == ERROR_RECOGNIZER_BUSY || error == ERROR_CLIENT

    /**
     * No recognizer error is terminal while dictation is on:
     * AUDIO / TOO_MANY_REQUESTS / SERVER / NETWORK / language
     * errors all auto-recover with backoff. Kept for callers
     * and tests that assert this explicitly.
     */
    fun isTerminal(error: Int): Boolean = false

    /**
     * Failures that escalate the restart backoff. Silence and
     * restart races never escalate; there is no cap that stops
     * dictation, the delay is simply capped.
     */
    fun countsTowardCap(error: Int): Boolean =
        !isSilence(error) && !isTransient(error) &&
            error != ERROR_INSUFFICIENT_PERMISSIONS

    /** Delay before creating the next recognizer. */
    fun restartDelayMs(error: Int?, consecutiveFailures: Int): Long =
        when {
            error == null -> 300L // clean final: next phrase
            isSilence(error) -> 300L
            isTransient(error) -> 600L
            error == ERROR_AUDIO ->
                maxOf(800L, backoffMs(consecutiveFailures))
            error == ERROR_TOO_MANY_REQUESTS ->
                maxOf(2000L, backoffMs(consecutiveFailures))
            error == ERROR_NETWORK || error == ERROR_NETWORK_TIMEOUT ||
                error == ERROR_SERVER ->
                maxOf(1200L, backoffMs(consecutiveFailures))
            // Retrying the identical intent cannot fix an
            // unsupported/unavailable language quickly; space
            // retries out instead of looping every ~400ms. The
            // mic still stays on until the user stops it.
            error == ERROR_LANGUAGE_NOT_SUPPORTED ||
                error == ERROR_LANGUAGE_UNAVAILABLE ->
                maxOf(4000L, backoffMs(consecutiveFailures))
            else -> backoffMs(consecutiveFailures)
        }

    private fun backoffMs(consecutiveFailures: Int): Long =
        (400L shl (consecutiveFailures - 1).coerceIn(0, 4)).coerceAtMost(8000L)

    /**
     * Clean final (null) and silence errors leave the recognizer
     * idle, so the next phrase reuses the SAME recognizer
     * instance instead of destroy+recreate (user 2026-12-12:
     * mic reconnect/reset hoise, Gboard smooth). Destroying and
     * recreating after every phrase was the visible reset: mic
     * gap, status flip, lost first words. Hard errors (network,
     * audio, busy/client race, language/locale change) still
     * destroy+recreate, and a busy/client answer to a reused
     * instance falls into that path, so reuse cannot loop.
     */
    fun reuseRecognizer(error: Int?): Boolean =
        error == null || isSilence(error)

    /**
     * "Reconnecting..." only for a prolonged failure, never for
     * the first transient errors (user 2026-12-12: bar bar
     * reconnecting hoy). One network blip or one BN locale
     * fallback step recovering in a second must keep the steady
     * "Speak now" status; flashing Reconnecting on every blip
     * is what made dictation feel like it kept resetting.
     */
    fun showReconnecting(consecutiveFailures: Int): Boolean =
        consecutiveFailures >= 3

    /**
     * An empty utterance (silence, empty final) must not dismiss
     * the session while continuous listening restarts; dismissal
     * is only for explicit stop / missing permission.
     */
    fun dismissOnEmptyUtterance(restarting: Boolean): Boolean = !restarting

    /**
     * bn-BD -> bn-IN locale fallback (user 2026-12-12: Bangla
     * shune kintu lekha othe na). Google recognizer does not
     * always report ERROR_LANGUAGE_* for an unsupported bn-BD:
     * on some devices it hears speech (waveform moves) and then
     * ends every session with NO_MATCH / SPEECH_TIMEOUT / CLIENT
     * and no text at all. Language errors fall back at once;
     * heard-speech-but-no-result errors fall back after two in a
     * row (one can be a mumble). Pure silence never counts, so a
     * thinking pause does not switch locale.
     */
    fun shouldFallbackBanglaLocale(
        error: Int,
        consecutiveHeardNoResultErrors: Int
    ): Boolean =
        error == ERROR_LANGUAGE_NOT_SUPPORTED ||
            error == ERROR_LANGUAGE_UNAVAILABLE ||
            // Device log 2026-12-12: bn-BD sessions ended in
            // ERROR_NETWORK 14x with zero BN finals while EN
            // finals worked on the same network — the network
            // error is the unsupported-locale symptom here, not
            // connectivity. Fall back at once instead of looping.
            error == ERROR_NETWORK ||
            error == ERROR_NETWORK_TIMEOUT ||
            error == ERROR_SERVER ||
            ((error == ERROR_NO_MATCH ||
                error == ERROR_SPEECH_TIMEOUT ||
                error == ERROR_CLIENT) &&
                consecutiveHeardNoResultErrors >= 2)
}
