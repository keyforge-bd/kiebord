package com.codepotro.borno.feature.ime.voice

import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Diagnostic only (2026-12-11, user: question mark bujhe na, amar tone
 * bujhte hobe, model dite hobe? na, dekho).
 *
 * Intonation-only questions ("শুনতে পাচ্ছ?") carry no question word, so
 * text rules cannot see them; the final pitch rise has to be measured
 * from audio. But the mic belongs to the Google recognizer, and
 * RecognitionListener.onBufferReceived is not guaranteed to be called.
 * Before claiming tone detection, this measures on the user's phone:
 * does the recognizer send audio buffers at all, how big, are they
 * non-silent, and does a plain autocorrelation pitch estimate on them
 * look sane (both byte orders, sample rate assumed 16 kHz)?
 *
 * Privacy: numbers only. Audio is analysed in memory and dropped;
 * nothing here stores or logs audio or text. Behaviour is unchanged —
 * punctuation decisions do not read this yet.
 */
class ToneBufferDiagnostic {

    private var buffers = 0
    private var bytes = 0L
    private var nonzeroBytes = 0L
    private var maxAbsSample = 0
    private var firstAtMs = 0L
    private var lastAtMs = 0L
    private var minBufferBytes = 0
    private var maxBufferBytes = 0
    private val pitchBeHz = mutableListOf<Double>()
    private val pitchLeHz = mutableListOf<Double>()

    /** True once any buffer callback arrived since the last summary. */
    var hasActivitySinceReset = false
        private set

    fun onBuffer(buffer: ByteArray?, nowMs: Long) {
        hasActivitySinceReset = true
        if (buffer == null || buffer.isEmpty()) {
            // Count empty callbacks too: "called but empty" is a
            // different answer from "never called".
            buffers++
            if (firstAtMs == 0L) firstAtMs = nowMs
            lastAtMs = nowMs
            return
        }
        buffers++
        bytes += buffer.size
        if (minBufferBytes == 0 || buffer.size < minBufferBytes) minBufferBytes = buffer.size
        if (buffer.size > maxBufferBytes) maxBufferBytes = buffer.size
        if (firstAtMs == 0L) firstAtMs = nowMs
        lastAtMs = nowMs
        for (b in buffer) if (b.toInt() != 0) nonzeroBytes++

        val be = decodePcm16(buffer, bigEndian = true)
        for (s in be) {
            val a = abs(s.toInt())
            if (a > maxAbsSample) maxAbsSample = a
        }
        estimatePitchHz(be)?.let { pitchBeHz.add(it) }
        estimatePitchHz(decodePcm16(buffer, bigEndian = false))?.let { pitchLeHz.add(it) }
    }

    /** One log line (DebugLog caps at 220 chars), then reset. */
    fun summaryAndReset(reason: String): String {
        val spanMs = if (firstAtMs == 0L) 0L else lastAtMs - firstAtMs
        val line = buildString {
            append("voice tone diag $reason buffers=$buffers bytes=$bytes")
            append(" nonzero=$nonzeroBytes maxAbs=$maxAbsSample spanMs=$spanMs")
            append(" bufBytes=$minBufferBytes-$maxBufferBytes")
            append(" pitchBE=${pitchSummary(pitchBeHz)}")
            append(" pitchLE=${pitchSummary(pitchLeHz)} rateAssumed=16000")
        }
        buffers = 0
        bytes = 0L
        nonzeroBytes = 0L
        maxAbsSample = 0
        firstAtMs = 0L
        lastAtMs = 0L
        minBufferBytes = 0
        maxBufferBytes = 0
        pitchBeHz.clear()
        pitchLeHz.clear()
        hasActivitySinceReset = false
        return line
    }

    private fun pitchSummary(pitches: List<Double>): String {
        if (pitches.isEmpty()) return "none"
        val median = median(pitches)
        // Final rise: median of the last third vs whole-utterance
        // median, in semitones — the feature a yes/no question
        // should push up. Diagnostic only, no threshold yet.
        val tail = pitches.takeLast(maxOf(1, pitches.size / 3))
        val tailMedian = median(tail)
        val rise = if (median > 0.0 && tailMedian > 0.0) {
            (12.0 * log2(tailMedian / median) * 10).roundToInt() / 10.0
        } else 0.0
        return "${pitches.size}f med${median.roundToInt()}Hz tail${tailMedian.roundToInt()}Hz rise${rise}st"
    }

    companion object {
        fun decodePcm16(buffer: ByteArray, bigEndian: Boolean): ShortArray {
            val count = buffer.size / 2
            val out = ShortArray(count)
            for (i in 0 until count) {
                val b0 = buffer[i * 2].toInt() and 0xFF
                val b1 = buffer[i * 2 + 1].toInt() and 0xFF
                out[i] = if (bigEndian) ((b0 shl 8) or b1).toShort()
                else ((b1 shl 8) or b0).toShort()
            }
            return out
        }

        /**
         * Plain autocorrelation pitch, 70–400 Hz at [sampleRate].
         * Returns null for silence / unvoiced / too-short frames.
         * No model needed; calibration against the user's voice
         * comes after the buffer question is answered.
         */
        fun estimatePitchHz(samples: ShortArray, sampleRate: Int = 16000): Double? {
            if (samples.size < sampleRate / 70 * 2) return null
            var sumSq = 0.0
            for (s in samples) sumSq += s.toDouble() * s.toDouble()
            val rms = sqrt(sumSq / samples.size)
            if (rms < 300.0) return null

            val minLag = sampleRate / 400
            val maxLag = minOf(sampleRate / 70, samples.size / 2)
            if (maxLag <= minLag) return null

            var bestLag = -1
            var bestCorr = 0.0
            for (lag in minLag..maxLag) {
                var corr = 0.0
                var energy = 0.0
                val limit = samples.size - lag
                for (i in 0 until limit) {
                    corr += samples[i].toDouble() * samples[i + lag].toDouble()
                    energy += samples[i].toDouble() * samples[i].toDouble()
                }
                val normalized = if (energy > 0.0) corr / energy else 0.0
                if (normalized > bestCorr) {
                    bestCorr = normalized
                    bestLag = lag
                }
            }
            // Unvoiced/noise frames correlate weakly at every lag.
            if (bestLag <= 0 || bestCorr < 0.35) return null
            return sampleRate.toDouble() / bestLag
        }

        private fun median(values: List<Double>): Double {
            val sorted = values.sorted()
            val mid = sorted.size / 2
            return if (sorted.size % 2 == 1) sorted[mid]
            else (sorted[mid - 1] + sorted[mid]) / 2.0
        }
    }
}
