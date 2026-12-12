package com.codepotro.borno.feature.ime.voice

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.codepotro.borno.data.DebugLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * State of the voice typing recognition lifecycle.
 */
sealed class VoiceInputState {
    data object Idle : VoiceInputState()
    // No RMS level in Listening (waveform removed 2026-12-12 at
    // user direction, back to pre-wave voice bar): onRmsChanged
    // must never publish state, or the whole keyboard recomposes
    // many times a second and starves recognizer text callbacks.
    data class Listening(val statusText: String = "Speak now") : VoiceInputState()
    data class Error(val message: String) : VoiceInputState()
}

/**
 * Manages Google Speech Recognizer lifecycle, continuous listening, locale mapping,
 * and input connection text streaming.
 */
class VoiceInputManager(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null

    private val _state = MutableStateFlow<VoiceInputState>(VoiceInputState.Idle)
    val state: StateFlow<VoiceInputState> = _state.asStateFlow()

    /** Only publish when the status actually changes. */
    private fun setListening(statusText: String) {
        val next = VoiceInputState.Listening(statusText)
        if (_state.value != next) _state.value = next
    }

    var onPartialResult: ((String) -> Unit)? = null
    var onFinalResult: ((String) -> Unit)? = null
    var onSpeechDismissed: (() -> Unit)? = null

    private var isListeningActive = false
    private var currentLanguage = "en"
    private var currentLocaleTag = "en-US"
    // Bangla fallback chain step (device log 2026-12-12: bn-BD
    // AND bn-IN both died with ERROR_NETWORK, zero BN text,
    // while EN worked): 0=bn-BD, 1=bn-IN, 2=bn, 3=bn-IN on the
    // default recognizer instead of the explicit Google
    // component. Kept across mic taps (companion) AND persisted
    // across keyboard process restarts (user 2026-12-12: mic
    // reconnect/reset hoise): in-memory only meant every process
    // restart re-discovered the working BN step through network
    // -error reconnect cycles before Bangla text appeared.
    private var localeFallbackStep: Int
        get() {
            if (banglaFallbackStep < 0) {
                banglaFallbackStep = try {
                    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .getInt(PREF_BN_FALLBACK_STEP, 0).coerceIn(0, 3)
                } catch (_: Exception) {
                    0
                }
            }
            return banglaFallbackStep
        }
        set(value) {
            // In-memory only until proven: persisting every
            // error-driven increment meant a genuine network
            // outage permanently locked Bangla to the last
            // fallback step (bug hunt 2026-12-12). The step is
            // persisted when text actually arrives at it.
            banglaFallbackStep = value
        }
    private fun persistBanglaFallbackStep() {
        if (currentLanguage.lowercase(Locale.ROOT) != "bn") return
        try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putInt(PREF_BN_FALLBACK_STEP, localeFallbackStep)
                .apply()
        } catch (_: Exception) {}
    }
    // Speech heard (onBeginningOfSpeech) but session ended with
    // no partial/final text: bn-BD unsupported on this device
    // shows up exactly like this (mic hears, no lekha).
    private var speechHeardSinceResult = false
    private var heardNoResultErrorCount = 0
    private var currentIntent: Intent? = null
    private var activeSessionId: Long = 0L
    private var lastEmittedPartial: String = ""
    private var consecutiveErrorCount = 0
    private var pendingRestartRunnable: Runnable? = null
    // Tone diagnostic only (2026-12-11): does the recognizer send
    // audio buffers we could measure final pitch rise from?
    // Numbers-only log at utterance end; no behaviour change.
    private val toneDiagnostic = ToneBufferDiagnostic()

    private fun flushToneDiagnostic(reason: String, onlyIfActivity: Boolean = false) {
        // stop() after a final/error flush would log a duplicate
        // buffers=0 line that looks like a fresh zero-buffer
        // utterance; only report stop when buffers actually came.
        if (onlyIfActivity && !toneDiagnostic.hasActivitySinceReset) return
        try {
            DebugLog.log(context, toneDiagnostic.summaryAndReset(reason))
        } catch (_: Throwable) {}
    }
    private var pendingErrorResetRunnable: Runnable? = null
    private var pendingWatchdogRunnable: Runnable? = null
    // Last recognizer callback that proves the session is alive
    // (ready / beginning / rms / partial / end). The watchdog
    // must not restart a session that is still producing these.
    private var lastVoiceActivityMs: Long = 0L

    private fun touchVoiceActivity() {
        lastVoiceActivityMs = System.currentTimeMillis()
    }

    private fun logVoice(event: String) {
        // Lifecycle only (error codes, lengths) — never dictated text.
        try {
            DebugLog.log(context, "voice $event")
        } catch (_: Throwable) {}
    }

    /**
     * Continuous dictation must not die silently if the recognizer
     * hangs (no partial/final/error after ready or end-of-speech):
     * finalize any pending partial, then recreate and keep
     * listening until the user stops.
     */
    private fun armWatchdog(
        sessionId: Long,
        delayMs: Long,
        // Hard cap on activity deferral: RMS callbacks keep
        // arriving while the mic is open even when transcription
        // has hung, so deferring on any activity deferred the
        // hang restart forever. Progress callbacks (ready /
        // beginning / partial / end) re-arm with a fresh cap.
        // Waiting-for-speech arms (ready/silence) pass a long
        // finite cap: RMS alive there means the mic is simply
        // open in a thinking pause, and the forced restart at
        // the old cap was a periodic mic reset every ~50s
        // (user 2026-12-12). No cap at all meant a recognizer
        // hung with live RMS never recovered (bug hunt
        // 2026-12-12); 15 minutes is not a thinking pause.
        hardDeadlineMs: Long =
            System.currentTimeMillis() + delayMs + WATCHDOG_MAX_DEFERRAL_MS
    ) {
        pendingWatchdogRunnable?.let { mainHandler.removeCallbacks(it) }
        val watchdog = Runnable {
            pendingWatchdogRunnable = null
            if (!isListeningActive || sessionId != activeSessionId) return@Runnable
            // Activity check: callbacks (rms/partial/…) since this
            // watchdog was armed prove the recognizer is alive —
            // silence with a live recognizer is not a hang, and
            // restarting here is what turned the mic off after a
            // pause. Re-check shortly instead, but never past the
            // hard deadline.
            val nowMs = System.currentTimeMillis()
            val sinceActivityMs = nowMs - lastVoiceActivityMs
            if (lastVoiceActivityMs > 0L && sinceActivityMs < WATCHDOG_ACTIVITY_MS &&
                nowMs < hardDeadlineMs
            ) {
                armWatchdog(
                    sessionId,
                    minOf(
                        WATCHDOG_ACTIVITY_MS - sinceActivityMs,
                        hardDeadlineMs - nowMs
                    ).coerceAtLeast(250L),
                    hardDeadlineMs
                )
                return@Runnable
            }
            logVoice("watchdog restart session=$sessionId")
            val pendingPartial = lastEmittedPartial
            lastEmittedPartial = ""
            if (pendingPartial.isNotBlank()) onFinalResult?.invoke(pendingPartial)
            restartListening(delayMs = 300L)
        }
        pendingWatchdogRunnable = watchdog
        mainHandler.postDelayed(watchdog, delayMs)
    }

    private fun waitingDeadlineMs(): Long =
        System.currentTimeMillis() + WATCHDOG_WAITING_CAP_MS

    private fun cancelWatchdog() {
        pendingWatchdogRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingWatchdogRunnable = null
    }

    init {
        activeManagerInstance = this
    }

    val isListening: Boolean
        get() = isListeningActive

    /**
     * Resolves the BCP-47 locale tag matching the current keyboard layout.
     */
    private fun getLocaleTagForLanguage(language: String): String {
        return when (language.lowercase(Locale.ROOT)) {
            "bn" -> "bn-BD"
            "en" -> "en-US"
            "hi" -> "hi-IN"
            "ar" -> "ar-SA"
            "es" -> "es-ES"
            "fr" -> "fr-FR"
            else -> {
                try {
                    Locale.forLanguageTag(language).toLanguageTag().ifBlank {
                        Locale.getDefault().toLanguageTag()
                    }
                } catch (_: Exception) {
                    Locale.getDefault().toLanguageTag()
                }
            }
        }
    }

    private fun isGoogleServiceAvailable(): Boolean {
        return try {
            val component = ComponentName(
                GOOGLE_VOICE_PACKAGE,
                GOOGLE_VOICE_SERVICE
            )
            val intent = Intent("android.speech.RecognitionService").setComponent(component)
            val services = context.packageManager.queryIntentServices(intent, 0)
            services.isNotEmpty()
        } catch (_: Exception) {
            false
        }
    }

    private fun createSpeechRecognizer(): SpeechRecognizer {
        return try {
            if (currentLanguage.lowercase(Locale.ROOT) == "bn" &&
                localeFallbackStep >= 3
            ) {
                // Last chain step: default recognizer service,
                // not the explicit Google component.
                SpeechRecognizer.createSpeechRecognizer(context)
            } else if (isGoogleServiceAvailable()) {
                val googleComponent = ComponentName(
                    GOOGLE_VOICE_PACKAGE,
                    GOOGLE_VOICE_SERVICE
                )
                SpeechRecognizer.createSpeechRecognizer(context, googleComponent)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
        } catch (_: Exception) {
            SpeechRecognizer.createSpeechRecognizer(context)
        }
    }

    private fun cancelPendingCallbacks() {
        pendingRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRestartRunnable = null
        pendingErrorResetRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingErrorResetRunnable = null
        cancelWatchdog()
    }

    fun start(layoutLanguage: String) {
        currentLanguage = layoutLanguage
        speechHeardSinceResult = false
        heardNoResultErrorCount = 0
        consecutiveErrorCount = 0
        cancelPendingCallbacks()
        lastEmittedPartial = ""

        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPermission) {
            isPendingStart = true
            pendingLanguage = layoutLanguage
            pendingStartAtMs = System.currentTimeMillis()
            val intent = Intent(context, VoicePermissionActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            context.startActivity(intent)
            return
        }

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _state.value = VoiceInputState.Error("Speech recognition not available")
            val resetRunnable = Runnable {
                pendingErrorResetRunnable = null
                if (_state.value is VoiceInputState.Error) {
                    _state.value = VoiceInputState.Idle
                }
            }
            pendingErrorResetRunnable = resetRunnable
            mainHandler.postDelayed(resetRunnable, 2500)
            return
        }

        isListeningActive = true
        setListening("Speak now")

        val localeTag = if (layoutLanguage.lowercase(Locale.ROOT) == "bn") {
            banglaLocaleForStep(localeFallbackStep)
        } else {
            getLocaleTagForLanguage(layoutLanguage)
        }
        currentLocaleTag = localeTag
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            // Bangla has no offline pack on this device; never
            // let the recognizer prefer an offline path that
            // then dies as ERROR_NETWORK with no text.
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
            // No EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE: strict
            // mode made bn-BD sessions die with ERROR_NETWORK
            // and no text (device log 2026-12-12).
            // Longer silence tolerance so a thinking pause does
            // not end the session every few seconds (recognizers
            // may ignore these; the restart policy is the guard).
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
                3000L
            )
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                2500L
            )
            // No MINIMUM_LENGTH: 10s held EN partials back so
            // live text appeared late (user 2026-12-12).
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        currentIntent = intent
        initAndStart(intent)
    }

    private fun banglaLocaleForStep(step: Int): String = when (step) {
        0 -> "bn-BD"
        2 -> "bn"
        else -> "bn-IN"
    }

    private fun initAndStart(intent: Intent) {
        cancelPendingCallbacks()
        lastEmittedPartial = ""
        val sessionId = ++activeSessionId
        try {
            speechRecognizer?.destroy()
            speechRecognizer = null
            touchVoiceActivity()
            speechRecognizer = createSpeechRecognizer().apply {
                setRecognitionListener(createListener(sessionId))
                startListening(intent)
            }
            logVoice("start session=$sessionId lang=$currentLanguage locale=$currentLocaleTag step=$localeFallbackStep")
            armWatchdog(sessionId, WATCHDOG_READY_MS, waitingDeadlineMs())
        } catch (e: Exception) {
            // A create/start failure (audio device busy right
            // after the previous recognizer was destroyed is the
            // common one) must not turn the mic off: keep
            // Listening and retry with backoff. Only a missing
            // microphone permission stops dictation.
            logVoice("start failed ${e.javaClass.simpleName}")
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (!isListeningActive || !hasPermission) {
                _state.value = VoiceInputState.Error(e.message ?: "Recognition failed")
                stop()
                return
            }
            consecutiveErrorCount++
            if (VoiceRestartPolicy.showReconnecting(consecutiveErrorCount)) {
                setListening("Reconnecting...")
            }
            restartListening(
                delayMs = VoiceRestartPolicy.restartDelayMs(
                    SpeechRecognizer.ERROR_AUDIO, consecutiveErrorCount
                )
            )
        }
    }

    /**
     * Continuous restart for the next phrase.
     *
     * Clean final / silence (reuse=true): the recognizer is
     * idle, so start the next phrase on the SAME instance after
     * a short delay. Destroy+recreate after every phrase was
     * the visible mic reconnect/reset (user 2026-12-12) — mic
     * gap, status flip, first words lost. If the reused
     * instance answers BUSY/CLIENT or throws, that path below
     * destroy+recreates, so reuse cannot loop or break BN
     * (same intent, same persisted locale step).
     *
     * Hard errors (reuse=false): destroy the old recognizer
     * FIRST, wait, then create a new one: destroying and
     * creating in the same moment raced the audio device and
     * earned ERROR_AUDIO / ERROR_TOO_MANY_REQUESTS, which used
     * to stop dictation after a pause (user 2026-12-11: kotha
     * bola bondho korle mic bondho hoye jay). The mic UI stays
     * Listening for the whole restart.
     */
    private fun restartListening(delayMs: Long = 300L, reuse: Boolean = false) {
        pendingRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRestartRunnable = null
        if (!isListeningActive) return
        val intent = currentIntent ?: return
        cancelWatchdog()
        // Invalidate the old listener now; the next session
        // (reused or recreated) gets a fresh id below.
        activeSessionId++
        if (!reuse || speechRecognizer == null) {
            try {
                speechRecognizer?.destroy()
            } catch (_: Exception) {}
            speechRecognizer = null
        }
        if (_state.value !is VoiceInputState.Listening) {
            setListening("Speak now")
        }
        val restartRunnable = Runnable {
            pendingRestartRunnable = null
            if (!isListeningActive) return@Runnable
            lastEmittedPartial = ""
            val existing = speechRecognizer
            if (reuse && existing != null) {
                val sessionId = ++activeSessionId
                try {
                    touchVoiceActivity()
                    existing.setRecognitionListener(createListener(sessionId))
                    existing.startListening(intent)
                    logVoice(
                        "reuse restart session=$sessionId " +
                            "locale=$currentLocaleTag step=$localeFallbackStep"
                    )
                    armWatchdog(sessionId, WATCHDOG_READY_MS, waitingDeadlineMs())
                } catch (e: Exception) {
                    // Reused instance refused: fall back to the
                    // proven destroy+recreate path, same intent.
                    logVoice("reuse failed ${e.javaClass.simpleName}, recreating")
                    initAndStart(intent)
                }
            } else {
                initAndStart(intent)
            }
            // Do NOT clear Reconnecting... here: the attempt has
            // not succeeded yet, clearing made the status flicker
            // every retry and hid it entirely when start threw
            // synchronously. onReadyForSpeech clears it on real
            // recovery (bug hunt 2026-12-12).
        }
        pendingRestartRunnable = restartRunnable
        mainHandler.postDelayed(restartRunnable, delayMs)
    }

    private fun createListener(sessionId: Long): RecognitionListener {
        return object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (sessionId != activeSessionId || !isListeningActive) return
                touchVoiceActivity()
                // Do NOT reset the error count here: ready/beginning
                // precede almost every failure, so resetting made
                // the backoff always return its floor and a
                // persistent failure restart-looped at minimum
                // delay. Only a final result proves recovery.
                armWatchdog(sessionId, WATCHDOG_SILENCE_MS, waitingDeadlineMs())
                // Steady status: ready after every phrase restart
                // flipping the bar text was part of the reset
                // feel. Only clear a prolonged-failure notice.
                if ((_state.value as? VoiceInputState.Listening)?.statusText ==
                    "Reconnecting..."
                ) {
                    setListening("Speak now")
                }
            }

            override fun onBeginningOfSpeech() {
                if (sessionId != activeSessionId || !isListeningActive) return
                speechHeardSinceResult = true
                touchVoiceActivity()
                armWatchdog(sessionId, WATCHDOG_SPEECH_MS)
                setListening("Listening...")
            }

            override fun onRmsChanged(rmsdB: Float) {
                if (sessionId != activeSessionId || !isListeningActive) return
                // Activity only (waveform removed): never publish
                // state here, recognizer text callbacks come first.
                touchVoiceActivity()
            }

            override fun onBufferReceived(buffer: ByteArray?) {
                if (sessionId != activeSessionId || !isListeningActive) return
                toneDiagnostic.onBuffer(buffer, System.currentTimeMillis())
            }

            override fun onEndOfSpeech() {
                if (sessionId != activeSessionId || !isListeningActive) return
                touchVoiceActivity()
                armWatchdog(sessionId, WATCHDOG_TRANSCRIBE_MS)
                // No "Transcribing..." flip: status churn every
                // phrase read as mic reset (user 2026-12-12).
                // Status stays Listening... until the final
                // returns it to Speak now for the next phrase.
            }

            override fun onError(error: Int) {
                if (sessionId != activeSessionId) return
                cancelWatchdog()
                flushToneDiagnostic("error$error")
                activeSessionId++
                logVoice("error=$error listening=$isListeningActive")
                // A partial already committed to the editor is a real
                // utterance even when the recognizer then errors
                // (NO_MATCH after a pause is the common end): finalize
                // it so it gets terminal punctuation instead of being
                // glued to the next sentence with only a space.
                // An empty utterance must NOT dismiss the session
                // while continuous listening restarts: dismissal
                // reset the rolling tracker, so earlier punctuation
                // could never be revised and dictation felt broken.
                val pendingPartial = lastEmittedPartial
                lastEmittedPartial = ""
                fun endUtterance(restarting: Boolean) {
                    if (pendingPartial.isNotBlank()) {
                        onFinalResult?.invoke(pendingPartial)
                    } else if (VoiceRestartPolicy.dismissOnEmptyUtterance(restarting)) {
                        onSpeechDismissed?.invoke()
                    }
                }
                when (VoiceRestartPolicy.actionForError(error, isListeningActive)) {
                    VoiceRestartPolicy.ErrorAction.STOP_PERMISSION -> {
                        endUtterance(restarting = false)
                        stop()
                        _state.value =
                            VoiceInputState.Error("Microphone permission required")
                        return
                    }
                    VoiceRestartPolicy.ErrorAction.STOP_USER -> {
                        // User already stopped: finalize any partial,
                        // stay off.
                        endUtterance(restarting = false)
                        return
                    }
                    VoiceRestartPolicy.ErrorAction.RESTART -> Unit
                }
                if (VoiceRestartPolicy.countsTowardCap(error)) {
                    consecutiveErrorCount++
                }
                // Silence, busy/client restart races, audio,
                // too-many-requests, server and network errors all
                // restart (destroy, delay, recreate) and keep the
                // mic Listening until the user stops. No error cap
                // turns the mic off; backoff only spaces retries.
                endUtterance(restarting = true)
                // Steady status (user 2026-12-12: bar bar
                // reconnecting): silence returns to Speak now for
                // the next phrase; a transient network/server
                // blip keeps the current status and only a
                // prolonged failure shows Reconnecting...
                when {
                    VoiceRestartPolicy.isSilence(error) ->
                        setListening("Speak now")
                    (error == SpeechRecognizer.ERROR_NETWORK ||
                        error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_SERVER ||
                        error == SpeechRecognizer.ERROR_TOO_MANY_REQUESTS) &&
                        VoiceRestartPolicy.showReconnecting(consecutiveErrorCount) ->
                        setListening("Reconnecting...")
                    // Other errors (audio/client/busy/language,
                    // early network): back to Speak now, else the
                    // bar stayed on Listening... while waiting
                    // for speech (bug hunt 2026-12-12). A shown
                    // Reconnecting... is left untouched.
                    (_state.value as? VoiceInputState.Listening)
                        ?.statusText == "Listening..." ->
                        setListening("Speak now")
                }
                // bn-BD is not installed/supported on every device:
                // a language error there must not loop forever
                // hearing nothing, and neither may heard-speech-
                // but-no-text NO_MATCH loops (user 2026-12-12:
                // Bangla shune kintu lekha othe na). Fall back
                // once to bn-IN (same Bangla recognition).
                if (speechHeardSinceResult && pendingPartial.isBlank()) {
                    heardNoResultErrorCount++
                }
                speechHeardSinceResult = false
                var localeFellBack = false
                if (currentLanguage.lowercase(Locale.ROOT) == "bn" &&
                    localeFallbackStep < 3 &&
                    VoiceRestartPolicy.shouldFallbackBanglaLocale(
                        error, heardNoResultErrorCount
                    )
                ) {
                    val from = currentLocaleTag
                    localeFellBack = true
                    localeFallbackStep++
                    currentLocaleTag = banglaLocaleForStep(localeFallbackStep)
                    heardNoResultErrorCount = 0
                    currentIntent?.apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, currentLocaleTag)
                        putExtra(
                            RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE,
                            currentLocaleTag
                        )
                    }
                    logVoice(
                        "locale fallback $from -> $currentLocaleTag " +
                            "step=$localeFallbackStep"
                    )
                }
                restartListening(
                    delayMs = VoiceRestartPolicy.restartDelayMs(
                        error, consecutiveErrorCount
                    ),
                    // Silence reuses the idle recognizer (no
                    // reset); a locale fallback step changes
                    // intent/component, so it must recreate.
                    reuse = VoiceRestartPolicy.reuseRecognizer(error) &&
                        !localeFellBack
                )
            }

            override fun onResults(results: Bundle?) {
                if (sessionId != activeSessionId) return
                cancelWatchdog()
                flushToneDiagnostic("final")
                consecutiveErrorCount = 0
                activeSessionId++
                val pendingPartial = lastEmittedPartial
                lastEmittedPartial = ""
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = matches?.firstOrNull()?.trim().orEmpty()
                if (text.isNotBlank() || pendingPartial.isNotBlank()) {
                    heardNoResultErrorCount = 0
                    persistBanglaFallbackStep()
                }
                speechHeardSinceResult = false
                logVoice("final chars=${text.length} listening=$isListeningActive")
                if (text.isNotBlank()) {
                    onFinalResult?.invoke(text)
                } else if (pendingPartial.isNotBlank()) {
                    onFinalResult?.invoke(pendingPartial)
                }
                // Empty final (a pause): keep the rolling session,
                // keep the mic Listening and restart; dismissal is
                // only explicit stop / missing permission.
                if (isListeningActive) {
                    setListening("Speak now")
                    restartListening(
                        delayMs = VoiceRestartPolicy.restartDelayMs(null, 0),
                        // Clean final: reuse the idle recognizer
                        // for the next phrase, no destroy/reset.
                        reuse = VoiceRestartPolicy.reuseRecognizer(null)
                    )
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (sessionId != activeSessionId || !isListeningActive) return
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val primary = matches?.firstOrNull()?.trim().orEmpty()
                val text = if (primary.isNotEmpty()) {
                    primary
                } else {
                    partialResults?.getStringArrayList(EXTRA_UNSTABLE_TEXT)?.firstOrNull()?.trim().orEmpty()
                }
                if (text.isNotEmpty()) touchVoiceActivity()
                if (text.isNotEmpty()) {
                    heardNoResultErrorCount = 0
                    persistBanglaFallbackStep()
                }
                if (text.isNotEmpty() && text != lastEmittedPartial) {
                    // Do NOT reset the error cap on a partial: a flaky
                    // network that emits one partial then errors every
                    // session would restart forever, cap never reached.
                    // Only a final result (onResults) resets it.
                    lastEmittedPartial = text
                    logVoice("partial chars=${text.length}")
                    armWatchdog(sessionId, WATCHDOG_SPEECH_MS)
                    setListening("Listening...")
                    onPartialResult?.invoke(text)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        }
    }

    fun stop() {
        // Cancel any pending permission-grant start first: stop() is called
        // when the keyboard hides, and a grant arriving afterwards must not
        // start the recognizer with no keyboard on screen.
        isPendingStart = false
        if (!isListeningActive && _state.value is VoiceInputState.Idle && speechRecognizer == null) return
        isListeningActive = false
        activeSessionId++
        // Mic off must finalize the on-screen partial like every
        // other utterance end (watchdog/error/empty final):
        // dropping it left the fragment unpunctuated, out of the
        // session segments and out of the Gemini flush, and the
        // next dictation glued onto it (bug hunt 2026-12-12).
        // The service handler still drops it if the editor
        // changed, so editor-switch stops stay safe.
        val pendingPartial = lastEmittedPartial
        lastEmittedPartial = ""
        flushToneDiagnostic("stop", onlyIfActivity = true)
        cancelPendingCallbacks()
        val cleanup: () -> Unit = {
            try {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
                speechRecognizer = null
            } catch (_: Exception) {}
            _state.value = VoiceInputState.Idle
            if (pendingPartial.isNotBlank()) {
                onFinalResult?.invoke(pendingPartial)
            }
            onSpeechDismissed?.invoke()
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            cleanup()
        } else {
            mainHandler.post(cleanup)
        }
    }

    fun destroy() {
        stop()
        if (activeManagerInstance === this) {
            activeManagerInstance = null
        }
    }

    companion object {
        private const val GOOGLE_VOICE_PACKAGE = "com.google.android.googlequicksearchbox"
        private const val GOOGLE_VOICE_SERVICE = "com.google.android.voicesearch.service.RecognitionService"
        private const val EXTRA_UNSTABLE_TEXT = "android.speech.extra.UNSTABLE_TEXT"
        // Watchdog: recognizer hang guard for continuous dictation.
        private const val WATCHDOG_READY_MS = 12_000L
        private const val WATCHDOG_SILENCE_MS = 20_000L
        private const val WATCHDOG_SPEECH_MS = 20_000L
        private const val WATCHDOG_TRANSCRIBE_MS = 10_000L
        // Recognizer callback this recent = alive, not hung.
        private const val WATCHDOG_ACTIVITY_MS = 5_000L
        // Max extra time activity may defer a watchdog restart.
        private const val WATCHDOG_MAX_DEFERRAL_MS = 30_000L
        private const val WATCHDOG_WAITING_CAP_MS = 15 * 60_000L

        @Volatile
        private var activeManagerInstance: VoiceInputManager? = null

        private const val PREFS_NAME = "kiebord_voice"
        private const val PREF_BN_FALLBACK_STEP = "bn_locale_fallback_step"

        // -1 = not loaded from prefs yet in this process.
        @Volatile
        private var banglaFallbackStep = -1

        private var isPendingStart = false
        private var pendingLanguage = "en"
        private var pendingStartAtMs = 0L

        fun onPermissionResult(granted: Boolean) {
            // Only honour a fresh request: a grant tapped long after the mic
            // tap (e.g. later in Settings) must not start listening cold.
            val fresh = System.currentTimeMillis() - pendingStartAtMs < 60_000L
            if (granted && isPendingStart && fresh) {
                isPendingStart = false
                activeManagerInstance?.start(pendingLanguage)
            } else {
                isPendingStart = false
            }
        }
    }
}
