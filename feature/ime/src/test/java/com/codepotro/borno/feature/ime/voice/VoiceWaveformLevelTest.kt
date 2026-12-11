package com.codepotro.borno.feature.ime.voice

import org.junit.Assert.assertEquals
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
    fun midSpeechIsMid() {
        assertEquals(0.5f, voiceWaveformLevel(4f), 0.001f)
    }
}
