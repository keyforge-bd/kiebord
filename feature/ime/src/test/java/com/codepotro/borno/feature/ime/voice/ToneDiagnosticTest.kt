package com.codepotro.borno.feature.ime.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class ToneDiagnosticTest {

    private fun sineBuffer(freqHz: Double, bigEndian: Boolean, samples: Int = 1600): ByteArray {
        val out = ByteArray(samples * 2)
        for (i in 0 until samples) {
            val v = (sin(2.0 * PI * freqHz * i / 16000.0) * 12000).toInt()
            if (bigEndian) {
                out[i * 2] = (v shr 8).toByte()
                out[i * 2 + 1] = v.toByte()
            } else {
                out[i * 2] = v.toByte()
                out[i * 2 + 1] = (v shr 8).toByte()
            }
        }
        return out
    }

    @Test
    fun pitchEstimateFindsSineFrequency() {
        val samples = ToneBufferDiagnostic.decodePcm16(sineBuffer(150.0, bigEndian = true), true)
        val hz = ToneBufferDiagnostic.estimatePitchHz(samples)
        assertTrue("expected ~150Hz, got $hz", hz != null && hz in 135.0..165.0)
    }

    @Test
    fun silenceHasNoPitch() {
        assertNull(ToneBufferDiagnostic.estimatePitchHz(ShortArray(1600)))
    }

    @Test
    fun summaryReportsBuffersAndFinalRise() {
        val diag = ToneBufferDiagnostic()
        // Statement-like flat part, then a rising tail (question tone).
        repeat(6) { diag.onBuffer(sineBuffer(120.0, bigEndian = true), 1_000L + it * 100L) }
        repeat(3) { diag.onBuffer(sineBuffer(180.0, bigEndian = true), 1_600L + it * 100L) }
        assertTrue(diag.hasActivitySinceReset)
        val line = diag.summaryAndReset("final")
        assertTrue(line, line.contains("buffers=9"))
        assertTrue(line, line.contains("pitchBE=9f"))
        assertTrue(line, line.contains("rise"))
        // Reset: next summary is the zero-buffer proof line.
        assertEquals(false, diag.hasActivitySinceReset)
        assertTrue(diag.summaryAndReset("final").contains("buffers=0"))
    }

    @Test
    fun emptyCallbacksAreCounted() {
        val diag = ToneBufferDiagnostic()
        diag.onBuffer(null, 1_000L)
        diag.onBuffer(ByteArray(0), 1_100L)
        val line = diag.summaryAndReset("error7")
        assertTrue(line, line.contains("buffers=2"))
        assertTrue(line, line.contains("bytes=0"))
        assertTrue(line, line.contains("pitchBE=none"))
    }
}
