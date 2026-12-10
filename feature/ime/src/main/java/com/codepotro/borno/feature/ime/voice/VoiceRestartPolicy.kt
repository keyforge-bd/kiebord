package com.codepotro.borno.feature.ime.voice

/**
 * Continuous-dictation restart policy (user device 2026-12-11:
 * "continuous চলতেছে না" — the mic stopped by itself mid-session).
 *
 * Root causes this guards against:
 * - Restarting by cancel()+startListening() on the same
 *   recognizer right after a final/error races the service and
 *   earns ERROR_RECOGNIZER_BUSY / ERROR_CLIENT; those counted
 *   toward the error cap, so a few phrase boundaries in a row
 *   stopped dictation entirely. Restarts now recreate the
 *   recognizer after a short delay, and busy/client are
 *   transient, never cap-counted.
 * - An empty silence/final invoked onSpeechDismissed, which
 *   reset the rolling session tracker; only an explicit stop
 *   or a terminal error may dismiss the session.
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

    /** User pause / silence: normal continuous listening. */
    fun isSilence(error: Int): Boolean =
        error == ERROR_NO_MATCH || error == ERROR_SPEECH_TIMEOUT

    /** Restart-race errors: recreate and retry, never cap-count. */
    fun isTransient(error: Int): Boolean =
        error == ERROR_RECOGNIZER_BUSY || error == ERROR_CLIENT

    /** Errors retrying cannot fix; dictation stops with a message. */
    fun isTerminal(error: Int): Boolean =
        error == ERROR_LANGUAGE_NOT_SUPPORTED ||
            error == ERROR_LANGUAGE_UNAVAILABLE ||
            error == ERROR_AUDIO ||
            error == ERROR_TOO_MANY_REQUESTS

    /** Only real failures (network/server) count toward the cap. */
    fun countsTowardCap(error: Int): Boolean =
        !isSilence(error) && !isTransient(error) && !isTerminal(error) &&
            error != ERROR_INSUFFICIENT_PERMISSIONS

    const val ERROR_CAP = 5

    /** Delay before recreating the recognizer for the next phrase. */
    fun restartDelayMs(error: Int?, consecutiveFailures: Int): Long =
        when {
            error == null -> 300L // clean final: next phrase
            isSilence(error) -> 300L
            isTransient(error) -> 600L
            error == ERROR_NETWORK || error == ERROR_NETWORK_TIMEOUT ->
                maxOf(1200L, backoffMs(consecutiveFailures))
            else -> backoffMs(consecutiveFailures)
        }

    private fun backoffMs(consecutiveFailures: Int): Long =
        (400L shl (consecutiveFailures - 1).coerceIn(0, 4)).coerceAtMost(8000L)

    /**
     * An empty utterance (silence, empty final) must not dismiss
     * the session while continuous listening restarts; dismissal
     * is only for explicit stop / terminal failure.
     */
    fun dismissOnEmptyUtterance(restarting: Boolean): Boolean = !restarting
}
