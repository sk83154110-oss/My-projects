package com.accessible.chess

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Distinct chess audio cues — every event has its own unique synthesized sound. */
enum class SoundCue {
    MOVE,
    CAPTURE,
    CHECK,
    CHECKMATE,
    STALEMATE,
    DRAW,
    ILLEGAL
}

/**
 * Offline PCM audio synthesizer generating realistic wooden chess board sounds
 * and distinct tonal cues for move, capture, check, checkmate, stalemate, draw, and illegal move.
 * All Android audio calls are safely wrapped in try/catch.
 */
object ChessSoundSynthesizer {
    const val SAMPLE_RATE = 22_050

    fun synthesize(cue: SoundCue): ShortArray = when (cue) {
        SoundCue.MOVE -> buildWoodMove()
        SoundCue.CAPTURE -> buildWoodCapture()
        SoundCue.CHECK -> buildCheckAlert()
        SoundCue.CHECKMATE -> buildCheckmateFanfare()
        SoundCue.STALEMATE -> buildStalemateCadence()
        SoundCue.DRAW -> buildDrawChime()
        SoundCue.ILLEGAL -> buildIllegalBuzz()
    }

    /** Realistic weighted wooden piece placed on a wooden chess board. */
    private fun buildWoodMove(): ShortArray {
        val totalSamples = (SAMPLE_RATE * 0.11).toInt()
        val buf = DoubleArray(totalSamples)
        val rng = Random(42)

        // Subtle brief wood slide right before the piece seats (0..18ms).
        val slideEnd = (SAMPLE_RATE * 0.018).toInt()
        var prevNoise = 0.0
        for (i in 0 until slideEnd) {
            val env = sin(PI * i / slideEnd) * 0.08
            val white = rng.nextDouble(-1.0, 1.0)
            prevNoise = 0.7 * prevNoise + 0.3 * white
            buf[i] += prevNoise * env
        }

        // Sharp wooden board thock starting at 16ms.
        addWoodThock(buf, startSec = 0.016, bodyFreq = 185.0, overtoneFreq = 390.0, clickGain = 0.45, bodyGain = 0.72, decay = 42.0, seed = 101)
        return toPcm16(buf)
    }

    /** Distinct wooden capture: crisp piece-on-piece clack followed by a heavier board thud. */
    private fun buildWoodCapture(): ShortArray {
        val totalSamples = (SAMPLE_RATE * 0.20).toInt()
        val buf = DoubleArray(totalSamples)
        // First: bright clack of pieces colliding.
        addWoodThock(buf, startSec = 0.005, bodyFreq = 460.0, overtoneFreq = 980.0, clickGain = 0.55, bodyGain = 0.55, decay = 65.0, seed = 202)
        // Second: solid lower thud as the capturing piece lands.
        addWoodThock(buf, startSec = 0.058, bodyFreq = 150.0, overtoneFreq = 310.0, clickGain = 0.50, bodyGain = 0.85, decay = 34.0, seed = 303)
        return toPcm16(buf)
    }

    /** Urgent check sound: firm wooden thock + crisp two-pulse high alert chime. */
    private fun buildCheckAlert(): ShortArray {
        val totalSamples = (SAMPLE_RATE * 0.32).toInt()
        val buf = DoubleArray(totalSamples)
        addWoodThock(buf, startSec = 0.004, bodyFreq = 200.0, overtoneFreq = 430.0, clickGain = 0.40, bodyGain = 0.55, decay = 48.0, seed = 404)
        addBellTone(buf, startSec = 0.065, durationSec = 0.11, freq = 880.0, gain = 0.42, decay = 18.0)
        addBellTone(buf, startSec = 0.165, durationSec = 0.14, freq = 1174.66, gain = 0.46, decay = 16.0)
        return toPcm16(buf)
    }

    /** Triumphant checkmate fanfare: grounded wooden thock + rising C major chord arpeggio. */
    private fun buildCheckmateFanfare(): ShortArray {
        val totalSamples = (SAMPLE_RATE * 0.78).toInt()
        val buf = DoubleArray(totalSamples)
        addWoodThock(buf, startSec = 0.005, bodyFreq = 165.0, overtoneFreq = 330.0, clickGain = 0.40, bodyGain = 0.65, decay = 38.0, seed = 505)
        addBellTone(buf, startSec = 0.07, durationSec = 0.24, freq = 523.25, gain = 0.36, decay = 9.0)  // C5
        addBellTone(buf, startSec = 0.18, durationSec = 0.26, freq = 659.25, gain = 0.38, decay = 8.5)  // E5
        addBellTone(buf, startSec = 0.29, durationSec = 0.30, freq = 783.99, gain = 0.40, decay = 8.0)  // G5
        addBellTone(buf, startSec = 0.40, durationSec = 0.37, freq = 1046.50, gain = 0.48, decay = 6.5) // C6
        return toPcm16(buf)
    }

    /** Distinct stalemate sound: suspended descending two-note cadence (A4 -> G4). */
    private fun buildStalemateCadence(): ShortArray {
        val totalSamples = (SAMPLE_RATE * 0.52).toInt()
        val buf = DoubleArray(totalSamples)
        addWoodThock(buf, startSec = 0.004, bodyFreq = 180.0, overtoneFreq = 360.0, clickGain = 0.30, bodyGain = 0.45, decay = 44.0, seed = 606)
        addBellTone(buf, startSec = 0.07, durationSec = 0.20, freq = 440.0, gain = 0.40, decay = 10.0)  // A4
        addBellTone(buf, startSec = 0.24, durationSec = 0.27, freq = 392.0, gain = 0.40, decay = 8.0)   // G4
        return toPcm16(buf)
    }

    /** Distinct draw sound: balanced calm fifth-interval double chime (D5 + A4). */
    private fun buildDrawChime(): ShortArray {
        val totalSamples = (SAMPLE_RATE * 0.54).toInt()
        val buf = DoubleArray(totalSamples)
        addWoodThock(buf, startSec = 0.004, bodyFreq = 190.0, overtoneFreq = 370.0, clickGain = 0.28, bodyGain = 0.42, decay = 45.0, seed = 707)
        // Two even harmonic fifth pulses.
        addBellTone(buf, startSec = 0.06, durationSec = 0.22, freq = 587.33, gain = 0.28, decay = 11.0)
        addBellTone(buf, startSec = 0.06, durationSec = 0.22, freq = 440.00, gain = 0.24, decay = 11.0)
        addBellTone(buf, startSec = 0.26, durationSec = 0.26, freq = 587.33, gain = 0.26, decay = 9.0)
        addBellTone(buf, startSec = 0.26, durationSec = 0.26, freq = 440.00, gain = 0.22, decay = 9.0)
        return toPcm16(buf)
    }

    /** Distinct illegal move sound: two low muted dull thuds. */
    private fun buildIllegalBuzz(): ShortArray {
        val totalSamples = (SAMPLE_RATE * 0.24).toInt()
        val buf = DoubleArray(totalSamples)
        addLowBuzz(buf, startSec = 0.005, durationSec = 0.09, freq = 145.0, gain = 0.52)
        addLowBuzz(buf, startSec = 0.115, durationSec = 0.11, freq = 115.0, gain = 0.56)
        return toPcm16(buf)
    }

    private fun addWoodThock(
        buf: DoubleArray,
        startSec: Double,
        bodyFreq: Double,
        overtoneFreq: Double,
        clickGain: Double,
        bodyGain: Double,
        decay: Double,
        seed: Int
    ) {
        val startIdx = (startSec * SAMPLE_RATE).toInt().coerceAtLeast(0)
        val rng = Random(seed)
        var lp = 0.0
        for (i in startIdx until buf.size) {
            val t = (i - startIdx).toDouble() / SAMPLE_RATE
            if (t > 0.12) break
            // Crisp short surface knock transient (~6ms).
            val rawNoise = rng.nextDouble(-1.0, 1.0)
            lp = 0.55 * lp + 0.45 * rawNoise
            val click = (rawNoise - lp * 0.4) * exp(-t * 320.0) * clickGain
            // Hollow wooden board cavity resonance with slight pitch drop on impact.
            val pitchDrop = 1.0 + 0.18 * exp(-t * 140.0)
            val body = (
                0.72 * sin(2.0 * PI * bodyFreq * pitchDrop * t) +
                    0.28 * sin(2.0 * PI * overtoneFreq * t)
                ) * exp(-t * decay) * bodyGain
            buf[i] += click + body
        }
    }

    private fun addBellTone(
        buf: DoubleArray,
        startSec: Double,
        durationSec: Double,
        freq: Double,
        gain: Double,
        decay: Double
    ) {
        val startIdx = (startSec * SAMPLE_RATE).toInt().coerceAtLeast(0)
        val endIdx = ((startSec + durationSec) * SAMPLE_RATE).toInt().coerceAtMost(buf.size)
        for (i in startIdx until endIdx) {
            val t = (i - startIdx).toDouble() / SAMPLE_RATE
            val attack = (t / 0.006).coerceAtMost(1.0)
            val env = attack * exp(-t * decay)
            val wave = 0.74 * sin(2.0 * PI * freq * t) +
                0.18 * sin(2.0 * PI * freq * 2.0 * t) +
                0.08 * sin(2.0 * PI * freq * 3.0 * t)
            buf[i] += wave * env * gain
        }
    }

    private fun addLowBuzz(
        buf: DoubleArray,
        startSec: Double,
        durationSec: Double,
        freq: Double,
        gain: Double
    ) {
        val startIdx = (startSec * SAMPLE_RATE).toInt().coerceAtLeast(0)
        val endIdx = ((startSec + durationSec) * SAMPLE_RATE).toInt().coerceAtMost(buf.size)
        for (i in startIdx until endIdx) {
            val t = (i - startIdx).toDouble() / SAMPLE_RATE
            val env = sin(PI * (t / durationSec).coerceIn(0.0, 1.0))
            val wave = 0.65 * sin(2.0 * PI * freq * t) +
                0.35 * sin(2.0 * PI * freq * 1.48 * t)
            buf[i] += wave * env * gain
        }
    }

    private fun toPcm16(buf: DoubleArray): ShortArray {
        val out = ShortArray(buf.size)
        for (i in buf.indices) {
            val clamped = buf[i].coerceIn(-0.98, 0.98)
            out[i] = (clamped * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }
}

/** Plays pre-synthesized PCM sound cues off the main thread via Android AudioTrack. */
class ChessSoundPlayer {
    private val executor = Executors.newSingleThreadExecutor()
    private val clips: Map<SoundCue, ShortArray> = SoundCue.entries.associateWith {
        ChessSoundSynthesizer.synthesize(it)
    }

    @Volatile
    private var released = false

    fun play(cue: SoundCue) {
        if (released) return
        val pcm = clips[cue] ?: return
        try {
            executor.execute {
                if (released) return@execute
                playPcmBlocking(pcm)
            }
        } catch (_: Throwable) {
            // Never interrupt gameplay if audio executor is unavailable.
        }
    }

    private fun playPcmBlocking(pcm: ShortArray) {
        var track: AudioTrack? = null
        try {
            val byteSize = pcm.size * 2
            val minBuf = AudioTrack.getMinBufferSize(
                ChessSoundSynthesizer.SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(byteSize)

            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(ChessSoundSynthesizer.SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(pcm, 0, pcm.size)
            track.play()
            val durationMs = (pcm.size * 1000L) / ChessSoundSynthesizer.SAMPLE_RATE + 30L
            Thread.sleep(durationMs)
        } catch (_: Throwable) {
            // Safely ignore AudioTrack failures on devices without audio hardware.
        } finally {
            try {
                track?.stop()
                track?.release()
            } catch (_: Throwable) {
            }
        }
    }

    fun release() {
        released = true
        try {
            executor.shutdownNow()
        } catch (_: Throwable) {
        }
    }
}
