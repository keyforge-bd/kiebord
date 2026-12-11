package com.codepotro.borno.feature.ime.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceWaveformLevelTest {

    @Test
    fun silenceIsFloor() {
        assertEquals(0f, voiceWaveformLevel(-2f), 0.001f)
        assertEquals(0f, voiceWaveformLevel(-10f), 0.001f)
    }

    @Test
    fun loudSpeechIsCeiling() {
        assertEquals(1f, voiceWaveformLevel(10f), 0.001f)
        assertEquals(1f, voiceWaveformLevel(20f), 0.001f)
    }

    @Test
    fun listeningStateCarriesNoRmsLevel() {
        // Regression 0.3.80: RMS inside Listening made every
        // onRmsChanged a new state, recomposing the whole keyboard
        // and starving recognizer text callbacks. RMS must stay in
        // its own flow; Listening is status text only.
        val fields = VoiceInputState.Listening::class.java.declaredFields
            .map { it.name }
        assertTrue(fields.none { it.contains("rms", ignoreCase = true) })
        assertEquals(
            VoiceInputState.Listening("Listening..."),
            VoiceInputState.Listening("Listening...")
        )
    }

    @Test
    fun nanAndInfinityDoNotPoisonBars() {
        // NaN through coerceIn stays NaN and would kill every
        // eased bar height permanently; it must read as silence.
        assertEquals(0f, voiceWaveformLevel(Float.NaN), 0.001f)
        assertEquals(1f, voiceWaveformLevel(Float.POSITIVE_INFINITY), 0.001f)
        assertEquals(0f, voiceWaveformLevel(Float.NEGATIVE_INFINITY), 0.001f)
    }

    @Test
    fun midSpeechIsMid() {
        assertEquals(0.5f, voiceWaveformLevel(4f), 0.001f)
    }
}
