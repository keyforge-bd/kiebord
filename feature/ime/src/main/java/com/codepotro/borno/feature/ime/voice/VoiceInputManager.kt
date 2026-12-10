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
    data class Listening(val statusText: String = "Speak now", val rmsDb: Float = 0f) : VoiceInputState()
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

    var onPartialResult: ((String) -> Unit)? = null
    var onFinalResult: ((String) -> Unit)? = null
    var onSpeechDismissed: (() -> Unit)? = null

    private var isListeningActive = false
    private var currentLanguage = "en"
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
            if (isGoogleServiceAvailable()) {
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
    }

    fun start(layoutLanguage: String) {
        currentLanguage = layoutLanguage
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
        _state.value = VoiceInputState.Listening("Speak now")

        val localeTag = getLocaleTagForLanguage(layoutLanguage)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra("android.speech.extra.DICTATION_MODE", true)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        currentIntent = intent

        initAndStart(intent)
    }

    private fun initAndStart(intent: Intent) {
        cancelPendingCallbacks()
        lastEmittedPartial = ""
        val sessionId = ++activeSessionId
        try {
            speechRecognizer?.destroy()
            speechRecognizer = createSpeechRecognizer().apply {
                setRecognitionListener(createListener(sessionId))
                startListening(intent)
            }
        } catch (e: Exception) {
            _state.value = VoiceInputState.Error(e.message ?: "Recognition failed")
            stop()
        }
    }

    private fun restartListening(recreate: Boolean = false, delayMs: Long = 0L) {
        pendingRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRestartRunnable = null
        if (!isListeningActive) return
        val intent = currentIntent ?: return
        val restartRunnable = Runnable {
            pendingRestartRunnable = null
            if (!isListeningActive) return@Runnable
            lastEmittedPartial = ""
            try {
                if (recreate || speechRecognizer == null) {
                    initAndStart(intent)
                } else {
                    val sessionId = ++activeSessionId
                    speechRecognizer?.cancel()
                    speechRecognizer?.setRecognitionListener(createListener(sessionId))
                    speechRecognizer?.startListening(intent)
                }
                _state.value = VoiceInputState.Listening("Speak now")
            } catch (_: Exception) {
                initAndStart(intent)
            }
        }
        pendingRestartRunnable = restartRunnable
        if (delayMs > 0L) {
            mainHandler.postDelayed(restartRunnable, delayMs)
        } else {
            mainHandler.post(restartRunnable)
        }
    }

    private fun createListener(sessionId: Long): RecognitionListener {
        return object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (sessionId != activeSessionId || !isListeningActive) return
                _state.value = VoiceInputState.Listening("Speak now")
            }

            override fun onBeginningOfSpeech() {
                if (sessionId != activeSessionId || !isListeningActive) return
                _state.value = VoiceInputState.Listening("Listening...")
            }

            override fun onRmsChanged(rmsdB: Float) {
                if (sessionId != activeSessionId || !isListeningActive) return
                val current = _state.value
                if (current is VoiceInputState.Listening) {
                    _state.value = VoiceInputState.Listening(current.statusText, rmsdB)
                }
            }

            override fun onBufferReceived(buffer: ByteArray?) {
                if (sessionId != activeSessionId || !isListeningActive) return
                toneDiagnostic.onBuffer(buffer, System.currentTimeMillis())
            }

            override fun onEndOfSpeech() {
                if (sessionId != activeSessionId || !isListeningActive) return
                _state.value = VoiceInputState.Listening("Transcribing...")
            }

            override fun onError(error: Int) {
                if (sessionId != activeSessionId) return
                flushToneDiagnostic("error$error")
                activeSessionId++
                // A partial already committed to the editor is a real
                // utterance even when the recognizer then errors
                // (NO_MATCH after a pause is the common end): finalize
                // it so it gets terminal punctuation instead of being
                // glued to the next sentence with only a space.
                val pendingPartial = lastEmittedPartial
                lastEmittedPartial = ""
                fun endUtterance() {
                    if (pendingPartial.isNotBlank()) onFinalResult?.invoke(pendingPartial)
                    else onSpeechDismissed?.invoke()
                }
                // Persistent errors (unsupported language, no network,
                // rate limit) used to restart every 0.4-1.2s forever:
                // mic churn + stuck "Reconnecting" until manual dismiss.
                // Silence (NO_MATCH/TIMEOUT) is normal continuous
                // listening and does not count toward the cap.
                val isSilence = error == SpeechRecognizer.ERROR_NO_MATCH ||
                    error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                if (!isSilence) consecutiveErrorCount++
                val isTerminal = error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                    error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
                    error == SpeechRecognizer.ERROR_AUDIO ||
                    error == SpeechRecognizer.ERROR_TOO_MANY_REQUESTS
                if (isTerminal || consecutiveErrorCount >= 5) {
                    endUtterance()
                    stop()
                    _state.value = VoiceInputState.Error(
                        if (isTerminal) "Voice typing unavailable for this language"
                        else "Voice typing stopped — check connection and try again"
                    )
                    return
                }
                val backoffMs = (400L shl (consecutiveErrorCount - 1).coerceIn(0, 4)).coerceAtMost(8000L)
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        // User pause / silence in continuous listening: finalize utterance tracking and restart smoothly
                        endUtterance()
                        if (isListeningActive) {
                            restartListening()
                        }
                    }
                    SpeechRecognizer.ERROR_CLIENT,
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                        endUtterance()
                        if (isListeningActive) {
                            restartListening(recreate = true, delayMs = maxOf(150L, backoffMs))
                        }
                    }
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        stop()
                        _state.value = VoiceInputState.Error("Microphone permission required")
                    }
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                        endUtterance()
                        if (isListeningActive) {
                            _state.value = VoiceInputState.Listening("Reconnecting...")
                            restartListening(delayMs = maxOf(1200L, backoffMs))
                        }
                    }
                    else -> {
                        endUtterance()
                        if (isListeningActive) {
                            restartListening(delayMs = backoffMs)
                        }
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                if (sessionId != activeSessionId) return
                flushToneDiagnostic("final")
                consecutiveErrorCount = 0
                activeSessionId++
                val pendingPartial = lastEmittedPartial
                lastEmittedPartial = ""
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = matches?.firstOrNull()?.trim().orEmpty()
                if (text.isNotBlank()) {
                    onFinalResult?.invoke(text)
                } else if (pendingPartial.isNotBlank()) {
                    onFinalResult?.invoke(pendingPartial)
                } else {
                    onSpeechDismissed?.invoke()
                }
                // Continuous listening: keep listening for next phrase as long as voice typing is active
                if (isListeningActive) {
                    restartListening()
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
                if (text.isNotEmpty() && text != lastEmittedPartial) {
                    // Do NOT reset the error cap on a partial: a flaky
                    // network that emits one partial then errors every
                    // session would restart forever, cap never reached.
                    // Only a final result (onResults) resets it.
                    lastEmittedPartial = text
                    _state.value = VoiceInputState.Listening("Listening...")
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

        @Volatile
        private var activeManagerInstance: VoiceInputManager? = null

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
