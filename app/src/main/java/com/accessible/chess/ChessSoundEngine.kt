package com.accessible.chess

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import android.os.SystemClock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Customizable game sound events exposed in Settings -> Sounds. */
enum class SoundEvent(val key: String, val label: String) {
    GAME_START("game_start", "Game start"),
    PIECE_MOVE("piece_move", "Piece move"),
    PIECE_CAPTURE("piece_capture", "Piece capture"),
    EN_PASSANT("en_passant", "En passant"),
    CASTLING("castling", "Castling"),
    PAWN_PROMOTION("pawn_promotion", "Pawn promotion"),
    PIN("pin", "Pin"),
    CHECK("check", "Check"),
    CHECKMATE("checkmate", "Checkmate"),
    WIN("win", "Win"),
    LOSE("lose", "Lose"),
    DRAW("draw", "Draw"),
    LISTENING_START("listening_start", "Listening start"),
    LISTENING_SUCCESS("listening_success", "Listening success"),
    LISTENING_ERROR("listening_error", "Listening error")
}

/** Internal playback cue: either one of the customizable events, or illegal/stalemate. */
sealed interface SoundCue {
    data class Event(val event: SoundEvent) : SoundCue
    data object Stalemate : SoundCue
    data object Illegal : SoundCue
}

/** Represents a permanently saved custom audio file in an event's sound list (Sound 6, Sound 7, ...). */
data class CustomSoundEntry(
    val id: String,
    val uri: String,
    val displayName: String
)

/** Represents a user's selected sound for one SoundEvent. */
sealed interface SoundChoice {
    data class BuiltIn(val index: Int) : SoundChoice {
        val displayLabel: String get() = "Sound ${index + 1}"
    }

    data class CustomFile(
        val id: String,
        val uri: String,
        val displayName: String
    ) : SoundChoice {
        val displayLabel: String get() = displayName.ifBlank { "Custom audio file" }
    }

    companion object {
        const val BUILT_IN_COUNT = 5
        val DEFAULT: SoundChoice = BuiltIn(0)
    }
}

/** Returns the numbered label (e.g. "Sound 1", "Sound 6") for any selected built-in or custom sound. */
fun soundChoiceDisplayLabel(
    choice: SoundChoice,
    customSounds: List<CustomSoundEntry>
): String = when (choice) {
    is SoundChoice.BuiltIn -> choice.displayLabel
    is SoundChoice.CustomFile -> {
        val idx = customSounds.indexOfFirst { it.id == choice.id }
            .takeIf { it >= 0 }
            ?: customSounds.indexOfFirst { it.uri == choice.uri }
        if (idx >= 0) {
            "Sound ${SoundChoice.BUILT_IN_COUNT + idx + 1}"
        } else {
            choice.displayLabel
        }
    }
}

/**
 * Offline PCM audio synthesizer providing 5 distinct built-in sound sets per game event:
 * - Sound 1 (index 0): Classic realistic wooden board set (existing app sounds).
 * - Sound 2 (index 1): Heavy tournament ebony & resonance wood set.
 * - Sound 3 (index 2): Clean classic digital / electronic chess clock tone set.
 * - Sound 4 (index 3): Warm wooden marimba & bamboo percussion set.
 * - Sound 5 (index 4): Soft felt placement & bright crystal chime set.
 */
object ChessSoundSynthesizer {
    const val SAMPLE_RATE = 22_050

    fun synthesizeEvent(event: SoundEvent, variantIndex: Int): ShortArray {
        val idx = variantIndex.coerceIn(0, SoundChoice.BUILT_IN_COUNT - 1)
        return when (event) {
            SoundEvent.GAME_START -> when (idx) {
                0 -> buildWoodGameStart()
                1 -> buildHeavyWoodGameStart()
                2 -> buildDigitalGameStart()
                3 -> buildMarimbaGameStart()
                else -> buildCrystalGameStart()
            }
            SoundEvent.PIECE_MOVE -> when (idx) {
                0 -> buildWoodMove()
                1 -> buildHeavyWoodMove()
                2 -> buildDigitalMove()
                3 -> buildMarimbaMove()
                else -> buildSoftFeltMove()
            }
            SoundEvent.PIECE_CAPTURE -> when (idx) {
                0 -> buildWoodCapture()
                1 -> buildHeavyWoodCapture()
                2 -> buildDigitalCapture()
                3 -> buildMarimbaCapture()
                else -> buildCrystalCapture()
            }
            SoundEvent.EN_PASSANT -> when (idx) {
                0 -> buildWoodEnPassant()
                1 -> buildHeavyWoodEnPassant()
                2 -> buildDigitalEnPassant()
                3 -> buildMarimbaEnPassant()
                else -> buildCrystalEnPassant()
            }
            SoundEvent.CASTLING -> when (idx) {
                0 -> buildWoodCastling()
                1 -> buildHeavyWoodCastling()
                2 -> buildDigitalCastling()
                3 -> buildMarimbaCastling()
                else -> buildCrystalCastling()
            }
            SoundEvent.PAWN_PROMOTION -> when (idx) {
                0 -> buildWoodPromotion()
                1 -> buildHeavyWoodPromotion()
                2 -> buildDigitalPromotion()
                3 -> buildMarimbaPromotion()
                else -> buildCrystalPromotion()
            }
            SoundEvent.PIN -> when (idx) {
                0 -> buildWoodPin()
                1 -> buildHeavyWoodPin()
                2 -> buildDigitalPin()
                3 -> buildMarimbaPin()
                else -> buildCrystalPin()
            }
            SoundEvent.CHECK -> when (idx) {
                0 -> buildCheckAlert()
                1 -> buildHeavyCheckAlert()
                2 -> buildDigitalCheck()
                3 -> buildMarimbaCheck()
                else -> buildCrystalCheck()
            }
            SoundEvent.CHECKMATE -> when (idx) {
                0 -> buildCheckmateFanfare()
                1 -> buildHeavyCheckmateFanfare()
                2 -> buildDigitalCheckmate()
                3 -> buildMarimbaCheckmate()
                else -> buildCrystalCheckmate()
            }
            SoundEvent.WIN -> when (idx) {
                0 -> buildWinFanfare()
                1 -> buildHeavyWinFanfare()
                2 -> buildDigitalWin()
                3 -> buildMarimbaWin()
                else -> buildCrystalWin()
            }
            SoundEvent.LOSE -> when (idx) {
                0 -> buildLoseCadence()
                1 -> buildHeavyLoseCadence()
                2 -> buildDigitalLose()
                3 -> buildMarimbaLose()
                else -> buildCrystalLose()
            }
            SoundEvent.DRAW -> when (idx) {
                0 -> buildDrawChime()
                1 -> buildHeavyDrawChime()
                2 -> buildDigitalDraw()
                3 -> buildMarimbaDraw()
                else -> buildCrystalDraw()
            }
            SoundEvent.LISTENING_START -> when (idx) {
                0 -> buildListeningStartSoft()
                1 -> buildListeningStartWood()
                2 -> buildListeningStartDigital()
                3 -> buildListeningStartMarimba()
                else -> buildListeningStartGentleBell()
            }
            SoundEvent.LISTENING_SUCCESS -> when (idx) {
                0 -> buildListeningSuccessBell()
                1 -> buildListeningSuccessWarm()
                2 -> buildListeningSuccessDigital()
                3 -> buildListeningSuccessMarimba()
                else -> buildListeningSuccessBright()
            }
            SoundEvent.LISTENING_ERROR -> when (idx) {
                0 -> buildListeningErrorDescendingBuzz()
                1 -> buildListeningErrorWoodBuzz()
                2 -> buildListeningErrorDigitalBuzz()
                3 -> buildListeningErrorMarimbaBuzz()
                else -> buildListeningErrorDoubleLowBuzz()
            }
        }
    }

    fun synthesizeStalemate(): ShortArray = buildStalemateCadence()

    fun synthesizeIllegal(): ShortArray = buildIllegalBuzz()

    // ------------------------------------------------------------------------
    // Game Start (bright inviting match-opening cues, 5 distinct sets)
    // ------------------------------------------------------------------------

    private fun buildWoodGameStart(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.44).toInt())
        addWoodThock(buf, startSec = 0.004, bodyFreq = 195.0, overtoneFreq = 410.0, clickGain = 0.42, bodyGain = 0.60, decay = 40.0, seed = 811)
        addBellTone(buf, startSec = 0.055, durationSec = 0.16, freq = 523.25, gain = 0.34, decay = 13.0) // C5
        addBellTone(buf, startSec = 0.155, durationSec = 0.26, freq = 783.99, gain = 0.40, decay = 9.0)  // G5
        return toPcm16(buf)
    }

    private fun buildHeavyWoodGameStart(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.50).toInt())
        addWoodThock(buf, startSec = 0.005, bodyFreq = 138.0, overtoneFreq = 285.0, clickGain = 0.50, bodyGain = 0.78, decay = 32.0, seed = 812)
        addBellTone(buf, startSec = 0.080, durationSec = 0.19, freq = 392.00, gain = 0.36, decay = 11.0) // G4
        addBellTone(buf, startSec = 0.205, durationSec = 0.28, freq = 587.33, gain = 0.42, decay = 8.5)  // D5
        return toPcm16(buf)
    }

    private fun buildDigitalGameStart(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.38).toInt())
        addPureTone(buf, startSec = 0.005, durationSec = 0.095, freq = 587.33, gain = 0.42, decay = 18.0) // D5
        addPureTone(buf, startSec = 0.115, durationSec = 0.095, freq = 880.00, gain = 0.44, decay = 18.0) // A5
        addPureTone(buf, startSec = 0.225, durationSec = 0.145, freq = 1174.66, gain = 0.48, decay = 13.0) // D6
        return toPcm16(buf)
    }

    private fun buildMarimbaGameStart(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.46).toInt())
        addMarimbaHit(buf, startSec = 0.005, durationSec = 0.15, freq = 392.00, gain = 0.56, decay = 17.0) // G4
        addMarimbaHit(buf, startSec = 0.105, durationSec = 0.15, freq = 493.88, gain = 0.58, decay = 16.0) // B4
        addMarimbaHit(buf, startSec = 0.205, durationSec = 0.24, freq = 783.99, gain = 0.64, decay = 12.0) // G5
        return toPcm16(buf)
    }

    private fun buildCrystalGameStart(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.52).toInt())
        addBellTone(buf, startSec = 0.005, durationSec = 0.20, freq = 659.25, gain = 0.34, decay = 11.0) // E5
        addBellTone(buf, startSec = 0.120, durationSec = 0.22, freq = 987.77, gain = 0.36, decay = 10.0) // B5
        addBellTone(buf, startSec = 0.235, durationSec = 0.27, freq = 1318.51, gain = 0.42, decay = 8.0) // E6
        return toPcm16(buf)
    }

    // ------------------------------------------------------------------------
    // Piece Move (5 distinct sets)
    // ------------------------------------------------------------------------

    private fun buildWoodMove(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.11).toInt())
        addWoodSlide(buf, endSec = 0.018, gain = 0.08, seed = 42)
        addWoodThock(buf, startSec = 0.016, bodyFreq = 185.0, overtoneFreq = 390.0, clickGain = 0.45, bodyGain = 0.72, decay = 42.0, seed = 101)
        return toPcm16(buf)
    }

    private fun buildHeavyWoodMove(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.14).toInt())
        addWoodSlide(buf, endSec = 0.022, gain = 0.10, seed = 43)
        addWoodThock(buf, startSec = 0.020, bodyFreq = 132.0, overtoneFreq = 278.0, clickGain = 0.55, bodyGain = 0.86, decay = 30.0, seed = 102)
        return toPcm16(buf)
    }

    private fun buildDigitalMove(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.10).toInt())
        addPureTone(buf, startSec = 0.004, durationSec = 0.085, freq = 620.0, gain = 0.48, decay = 28.0)
        return toPcm16(buf)
    }

    private fun buildMarimbaMove(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.14).toInt())
        addMarimbaHit(buf, startSec = 0.004, durationSec = 0.13, freq = 349.23, gain = 0.62, decay = 22.0)
        return toPcm16(buf)
    }

    private fun buildSoftFeltMove(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.13).toInt())
        addWoodThock(buf, startSec = 0.006, bodyFreq = 235.0, overtoneFreq = 470.0, clickGain = 0.18, bodyGain = 0.58, decay = 48.0, seed = 105)
        addBellTone(buf, startSec = 0.015, durationSec = 0.10, freq = 1046.5, gain = 0.20, decay = 24.0)
        return toPcm16(buf)
    }

    // ------------------------------------------------------------------------
    // Piece Capture (5 distinct sets)
    // ------------------------------------------------------------------------

    private fun buildWoodCapture(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.20).toInt())
        addWoodThock(buf, startSec = 0.005, bodyFreq = 460.0, overtoneFreq = 980.0, clickGain = 0.55, bodyGain = 0.55, decay = 65.0, seed = 202)
        addWoodThock(buf, startSec = 0.058, bodyFreq = 150.0, overtoneFreq = 310.0, clickGain = 0.50, bodyGain = 0.85, decay = 34.0, seed = 303)
        return toPcm16(buf)
    }

    private fun buildHeavyWoodCapture(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.24).toInt())
        addWoodThock(buf, startSec = 0.004, bodyFreq = 540.0, overtoneFreq = 1120.0, clickGain = 0.65, bodyGain = 0.55, decay = 58.0, seed = 203)
        addWoodThock(buf, startSec = 0.072, bodyFreq = 118.0, overtoneFreq = 250.0, clickGain = 0.58, bodyGain = 0.92, decay = 26.0, seed = 304)
        return toPcm16(buf)
    }

    private fun buildDigitalCapture(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.19).toInt())
        addPureTone(buf, startSec = 0.004, durationSec = 0.07, freq = 780.0, gain = 0.45, decay = 26.0)
        addPureTone(buf, startSec = 0.082, durationSec = 0.10, freq = 480.0, gain = 0.52, decay = 20.0)
        return toPcm16(buf)
    }

    private fun buildMarimbaCapture(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.23).toInt())
        addMarimbaHit(buf, startSec = 0.004, durationSec = 0.11, freq = 523.25, gain = 0.55, decay = 24.0)
        addMarimbaHit(buf, startSec = 0.068, durationSec = 0.15, freq = 261.63, gain = 0.68, decay = 18.0)
        return toPcm16(buf)
    }

    private fun buildCrystalCapture(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.24).toInt())
        addWoodThock(buf, startSec = 0.004, bodyFreq = 320.0, overtoneFreq = 680.0, clickGain = 0.35, bodyGain = 0.48, decay = 50.0, seed = 208)
        addBellTone(buf, startSec = 0.045, durationSec = 0.18, freq = 1318.5, gain = 0.36, decay = 16.0)
        addBellTone(buf, startSec = 0.095, durationSec = 0.14, freq = 880.0, gain = 0.34, decay = 18.0)
        return toPcm16(buf)
    }

    // ------------------------------------------------------------------------
    // En Passant (brisk slide + passing pawn sweep, 5 distinct sets)
    // ------------------------------------------------------------------------

    private fun buildWoodEnPassant(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.25).toInt())
        addWoodSlide(buf, startSec = 0.0, endSec = 0.055, gain = 0.16, seed = 261)
        addWoodThock(buf, startSec = 0.048, bodyFreq = 380.0, overtoneFreq = 790.0, clickGain = 0.52, bodyGain = 0.58, decay = 54.0, seed = 262)
        addBellTone(buf, startSec = 0.095, durationSec = 0.14, freq = 740.0, gain = 0.26, decay = 18.0)
        return toPcm16(buf)
    }

    private fun buildHeavyWoodEnPassant(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.28).toInt())
        addWoodSlide(buf, startSec = 0.0, endSec = 0.065, gain = 0.18, seed = 263)
        addWoodThock(buf, startSec = 0.058, bodyFreq = 260.0, overtoneFreq = 520.0, clickGain = 0.60, bodyGain = 0.78, decay = 38.0, seed = 264)
        addWoodThock(buf, startSec = 0.145, bodyFreq = 165.0, overtoneFreq = 330.0, clickGain = 0.42, bodyGain = 0.68, decay = 34.0, seed = 265)
        return toPcm16(buf)
    }

    private fun buildDigitalEnPassant(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.24).toInt())
        addPureTone(buf, startSec = 0.004, durationSec = 0.065, freq = 660.0, gain = 0.44, decay = 24.0)
        addPureTone(buf, startSec = 0.072, durationSec = 0.065, freq = 880.0, gain = 0.46, decay = 24.0)
        addPureTone(buf, startSec = 0.140, durationSec = 0.090, freq = 587.33, gain = 0.48, decay = 20.0)
        return toPcm16(buf)
    }

    private fun buildMarimbaEnPassant(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.28).toInt())
        addMarimbaHit(buf, startSec = 0.004, durationSec = 0.10, freq = 440.0, gain = 0.56, decay = 24.0)
        addMarimbaHit(buf, startSec = 0.075, durationSec = 0.10, freq = 587.33, gain = 0.58, decay = 22.0)
        addMarimbaHit(buf, startSec = 0.145, durationSec = 0.13, freq = 392.0, gain = 0.62, decay = 18.0)
        return toPcm16(buf)
    }

    private fun buildCrystalEnPassant(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.30).toInt())
        addBellTone(buf, startSec = 0.004, durationSec = 0.12, freq = 987.77, gain = 0.34, decay = 18.0)
        addBellTone(buf, startSec = 0.080, durationSec = 0.12, freq = 1318.51, gain = 0.36, decay = 17.0)
        addBellTone(buf, startSec = 0.160, durationSec = 0.14, freq = 880.0, gain = 0.36, decay = 15.0)
        return toPcm16(buf)
    }

    // ------------------------------------------------------------------------
    // Castling (double piece placement, 5 distinct sets)
    // ------------------------------------------------------------------------

    private fun buildWoodCastling(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.28).toInt())
        addWoodThock(buf, startSec = 0.008, bodyFreq = 180.0, overtoneFreq = 370.0, clickGain = 0.42, bodyGain = 0.70, decay = 42.0, seed = 310)
        addWoodSlide(buf, startSec = 0.105, endSec = 0.145, gain = 0.10, seed = 311)
        addWoodThock(buf, startSec = 0.142, bodyFreq = 225.0, overtoneFreq = 455.0, clickGain = 0.48, bodyGain = 0.74, decay = 40.0, seed = 312)
        return toPcm16(buf)
    }

    private fun buildHeavyWoodCastling(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.32).toInt())
        addWoodThock(buf, startSec = 0.008, bodyFreq = 135.0, overtoneFreq = 280.0, clickGain = 0.52, bodyGain = 0.82, decay = 32.0, seed = 313)
        addWoodThock(buf, startSec = 0.155, bodyFreq = 165.0, overtoneFreq = 345.0, clickGain = 0.54, bodyGain = 0.84, decay = 30.0, seed = 314)
        return toPcm16(buf)
    }

    private fun buildDigitalCastling(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.25).toInt())
        addPureTone(buf, startSec = 0.005, durationSec = 0.09, freq = 523.25, gain = 0.44, decay = 22.0)
        addPureTone(buf, startSec = 0.115, durationSec = 0.12, freq = 783.99, gain = 0.48, decay = 18.0)
        return toPcm16(buf)
    }

    private fun buildMarimbaCastling(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.30).toInt())
        addMarimbaHit(buf, startSec = 0.006, durationSec = 0.13, freq = 329.63, gain = 0.58, decay = 20.0)
        addMarimbaHit(buf, startSec = 0.125, durationSec = 0.16, freq = 493.88, gain = 0.62, decay = 18.0)
        return toPcm16(buf)
    }

    private fun buildCrystalCastling(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.32).toInt())
        addBellTone(buf, startSec = 0.006, durationSec = 0.14, freq = 783.99, gain = 0.36, decay = 16.0)
        addBellTone(buf, startSec = 0.120, durationSec = 0.19, freq = 1174.66, gain = 0.40, decay = 14.0)
        return toPcm16(buf)
    }

    // ------------------------------------------------------------------------
    // Pawn Promotion (ascending flourish, 5 distinct sets)
    // ------------------------------------------------------------------------

    private fun buildWoodPromotion(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.46).toInt())
        addWoodThock(buf, startSec = 0.006, bodyFreq = 195.0, overtoneFreq = 400.0, clickGain = 0.42, bodyGain = 0.65, decay = 42.0, seed = 350)
        addBellTone(buf, startSec = 0.075, durationSec = 0.15, freq = 587.33, gain = 0.36, decay = 12.0)
        addBellTone(buf, startSec = 0.175, durationSec = 0.16, freq = 739.99, gain = 0.38, decay = 11.0)
        addBellTone(buf, startSec = 0.275, durationSec = 0.18, freq = 1174.66, gain = 0.44, decay = 9.0)
        return toPcm16(buf)
    }

    private fun buildHeavyWoodPromotion(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.50).toInt())
        addWoodThock(buf, startSec = 0.006, bodyFreq = 140.0, overtoneFreq = 290.0, clickGain = 0.48, bodyGain = 0.78, decay = 32.0, seed = 351)
        addBellTone(buf, startSec = 0.08, durationSec = 0.18, freq = 440.0, gain = 0.38, decay = 10.0)
        addBellTone(buf, startSec = 0.19, durationSec = 0.18, freq = 659.25, gain = 0.40, decay = 10.0)
        addBellTone(buf, startSec = 0.30, durationSec = 0.20, freq = 880.0, gain = 0.44, decay = 8.5)
        return toPcm16(buf)
    }

    private fun buildDigitalPromotion(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.40).toInt())
        addPureTone(buf, startSec = 0.005, durationSec = 0.11, freq = 523.25, gain = 0.42, decay = 18.0)
        addPureTone(buf, startSec = 0.115, durationSec = 0.11, freq = 659.25, gain = 0.44, decay = 18.0)
        addPureTone(buf, startSec = 0.225, durationSec = 0.16, freq = 1046.5, gain = 0.48, decay = 13.0)
        return toPcm16(buf)
    }

    private fun buildMarimbaPromotion(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.46).toInt())
        addMarimbaHit(buf, startSec = 0.005, durationSec = 0.14, freq = 440.0, gain = 0.55, decay = 18.0)
        addMarimbaHit(buf, startSec = 0.11, durationSec = 0.14, freq = 554.37, gain = 0.58, decay = 17.0)
        addMarimbaHit(buf, startSec = 0.22, durationSec = 0.22, freq = 880.0, gain = 0.64, decay = 13.0)
        return toPcm16(buf)
    }

    private fun buildCrystalPromotion(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.50).toInt())
        addBellTone(buf, startSec = 0.005, durationSec = 0.16, freq = 880.0, gain = 0.34, decay = 13.0)
        addBellTone(buf, startSec = 0.12, durationSec = 0.17, freq = 1108.73, gain = 0.36, decay = 12.0)
        addBellTone(buf, startSec = 0.24, durationSec = 0.25, freq = 1760.0, gain = 0.40, decay = 9.0)
        return toPcm16(buf)
    }

    // ------------------------------------------------------------------------
    // Pin (taut lock-in tension cue, 5 distinct sets)
    // ------------------------------------------------------------------------

    private fun buildWoodPin(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.30).toInt())
        addWoodThock(buf, startSec = 0.004, bodyFreq = 210.0, overtoneFreq = 445.0, clickGain = 0.44, bodyGain = 0.56, decay = 46.0, seed = 381)
        // Tight minor-second / tritone metallic shimmer conveying a piece locked to the king.
        addBellTone(buf, startSec = 0.055, durationSec = 0.23, freq = 622.25, gain = 0.34, decay = 12.0)
        addBellTone(buf, startSec = 0.055, durationSec = 0.23, freq = 880.0, gain = 0.26, decay = 13.0)
        return toPcm16(buf)
    }

    private fun buildHeavyWoodPin(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.34).toInt())
        addWoodThock(buf, startSec = 0.004, bodyFreq = 148.0, overtoneFreq = 318.0, clickGain = 0.52, bodyGain = 0.76, decay = 36.0, seed = 382)
        addBellTone(buf, startSec = 0.065, durationSec = 0.26, freq = 466.16, gain = 0.38, decay = 11.0)
        addBellTone(buf, startSec = 0.145, durationSec = 0.18, freq = 659.25, gain = 0.34, decay = 12.0)
        return toPcm16(buf)
    }

    private fun buildDigitalPin(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.26).toInt())
        addPureTone(buf, startSec = 0.004, durationSec = 0.10, freq = 739.99, gain = 0.44, decay = 20.0)
        addPureTone(buf, startSec = 0.105, durationSec = 0.14, freq = 1046.5, gain = 0.46, decay = 16.0)
        return toPcm16(buf)
    }

    private fun buildMarimbaPin(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.32).toInt())
        addMarimbaHit(buf, startSec = 0.004, durationSec = 0.15, freq = 466.16, gain = 0.56, decay = 18.0)
        addMarimbaHit(buf, startSec = 0.115, durationSec = 0.19, freq = 659.25, gain = 0.60, decay = 15.0)
        return toPcm16(buf)
    }

    private fun buildCrystalPin(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.34).toInt())
        addBellTone(buf, startSec = 0.005, durationSec = 0.30, freq = 1108.73, gain = 0.34, decay = 11.0)
        addBellTone(buf, startSec = 0.085, durationSec = 0.24, freq = 1567.98, gain = 0.32, decay = 12.0)
        return toPcm16(buf)
    }

    // ------------------------------------------------------------------------
    // Check (5 distinct sets)
    // ------------------------------------------------------------------------

    private fun buildCheckAlert(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.32).toInt())
        addWoodThock(buf, startSec = 0.004, bodyFreq = 200.0, overtoneFreq = 430.0, clickGain = 0.40, bodyGain = 0.55, decay = 48.0, seed = 404)
        addBellTone(buf, startSec = 0.065, durationSec = 0.11, freq = 880.0, gain = 0.42, decay = 18.0)
        addBellTone(buf, startSec = 0.165, durationSec = 0.14, freq = 1174.66, gain = 0.46, decay = 16.0)
        return toPcm16(buf)
    }

    private fun buildHeavyCheckAlert(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.36).toInt())
        addWoodThock(buf, startSec = 0.004, bodyFreq = 140.0, overtoneFreq = 310.0, clickGain = 0.50, bodyGain = 0.72, decay = 36.0, seed = 405)
        addBellTone(buf, startSec = 0.07, durationSec = 0.12, freq = 698.46, gain = 0.44, decay = 16.0)
        addBellTone(buf, startSec = 0.185, durationSec = 0.16, freq = 932.33, gain = 0.48, decay = 14.0)
        return toPcm16(buf)
    }

    private fun buildDigitalCheck(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.28).toInt())
        addPureTone(buf, startSec = 0.004, durationSec = 0.10, freq = 987.77, gain = 0.46, decay = 18.0)
        addPureTone(buf, startSec = 0.13, durationSec = 0.13, freq = 1318.51, gain = 0.48, decay = 16.0)
        return toPcm16(buf)
    }

    private fun buildMarimbaCheck(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.34).toInt())
        addMarimbaHit(buf, startSec = 0.005, durationSec = 0.14, freq = 587.33, gain = 0.60, decay = 18.0)
        addMarimbaHit(buf, startSec = 0.135, durationSec = 0.19, freq = 783.99, gain = 0.64, decay = 15.0)
        return toPcm16(buf)
    }

    private fun buildCrystalCheck(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.36).toInt())
        addBellTone(buf, startSec = 0.005, durationSec = 0.15, freq = 1396.91, gain = 0.38, decay = 15.0)
        addBellTone(buf, startSec = 0.14, durationSec = 0.20, freq = 1760.0, gain = 0.42, decay = 12.0)
        return toPcm16(buf)
    }

    // ------------------------------------------------------------------------
    // Checkmate (5 distinct sets)
    // ------------------------------------------------------------------------

    private fun buildCheckmateFanfare(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.78).toInt())
        addWoodThock(buf, startSec = 0.005, bodyFreq = 165.0, overtoneFreq = 330.0, clickGain = 0.40, bodyGain = 0.65, decay = 38.0, seed = 505)
        addBellTone(buf, startSec = 0.07, durationSec = 0.24, freq = 523.25, gain = 0.36, decay = 9.0)
        addBellTone(buf, startSec = 0.18, durationSec = 0.26, freq = 659.25, gain = 0.38, decay = 8.5)
        addBellTone(buf, startSec = 0.29, durationSec = 0.30, freq = 783.99, gain = 0.40, decay = 8.0)
        addBellTone(buf, startSec = 0.40, durationSec = 0.37, freq = 1046.50, gain = 0.48, decay = 6.5)
        return toPcm16(buf)
    }

    private fun buildHeavyCheckmateFanfare(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.84).toInt())
        addWoodThock(buf, startSec = 0.005, bodyFreq = 120.0, overtoneFreq = 250.0, clickGain = 0.52, bodyGain = 0.84, decay = 28.0, seed = 506)
        addBellTone(buf, startSec = 0.08, durationSec = 0.25, freq = 392.0, gain = 0.38, decay = 8.0)
        addBellTone(buf, startSec = 0.21, durationSec = 0.26, freq = 493.88, gain = 0.40, decay = 8.0)
        addBellTone(buf, startSec = 0.34, durationSec = 0.28, freq = 587.33, gain = 0.42, decay = 7.5)
        addBellTone(buf, startSec = 0.46, durationSec = 0.36, freq = 783.99, gain = 0.48, decay = 6.0)
        return toPcm16(buf)
    }

    private fun buildDigitalCheckmate(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.66).toInt())
        addPureTone(buf, startSec = 0.005, durationSec = 0.14, freq = 523.25, gain = 0.42, decay = 13.0)
        addPureTone(buf, startSec = 0.15, durationSec = 0.14, freq = 659.25, gain = 0.44, decay = 13.0)
        addPureTone(buf, startSec = 0.30, durationSec = 0.14, freq = 783.99, gain = 0.46, decay = 13.0)
        addPureTone(buf, startSec = 0.45, durationSec = 0.20, freq = 1046.5, gain = 0.50, decay = 9.0)
        return toPcm16(buf)
    }

    private fun buildMarimbaCheckmate(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.74).toInt())
        addMarimbaHit(buf, startSec = 0.005, durationSec = 0.20, freq = 392.0, gain = 0.56, decay = 14.0)
        addMarimbaHit(buf, startSec = 0.14, durationSec = 0.20, freq = 523.25, gain = 0.58, decay = 14.0)
        addMarimbaHit(buf, startSec = 0.28, durationSec = 0.22, freq = 659.25, gain = 0.60, decay = 12.0)
        addMarimbaHit(buf, startSec = 0.42, durationSec = 0.30, freq = 783.99, gain = 0.66, decay = 10.0)
        return toPcm16(buf)
    }

    private fun buildCrystalCheckmate(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.80).toInt())
        addBellTone(buf, startSec = 0.005, durationSec = 0.28, freq = 659.25, gain = 0.34, decay = 8.0)
        addBellTone(buf, startSec = 0.15, durationSec = 0.30, freq = 987.77, gain = 0.38, decay = 7.5)
        addBellTone(buf, startSec = 0.30, durationSec = 0.46, freq = 1318.51, gain = 0.44, decay = 6.0)
        addBellTone(buf, startSec = 0.30, durationSec = 0.46, freq = 1975.53, gain = 0.26, decay = 7.0)
        return toPcm16(buf)
    }

    // ------------------------------------------------------------------------
    // Win (bright triumphant chord, 5 distinct sets)
    // ------------------------------------------------------------------------

    private fun buildWinFanfare(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.76).toInt())
        addBellTone(buf, startSec = 0.01, durationSec = 0.20, freq = 587.33, gain = 0.36, decay = 9.0)  // D5
        addBellTone(buf, startSec = 0.15, durationSec = 0.22, freq = 739.99, gain = 0.38, decay = 8.5)  // F#5
        addBellTone(buf, startSec = 0.29, durationSec = 0.24, freq = 880.00, gain = 0.40, decay = 8.0)  // A5
        addBellTone(buf, startSec = 0.42, durationSec = 0.33, freq = 1174.66, gain = 0.48, decay = 6.5) // D6
        return toPcm16(buf)
    }

    private fun buildHeavyWinFanfare(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.82).toInt())
        addWoodThock(buf, startSec = 0.004, bodyFreq = 155.0, overtoneFreq = 310.0, clickGain = 0.42, bodyGain = 0.68, decay = 34.0, seed = 551)
        addBellTone(buf, startSec = 0.08, durationSec = 0.28, freq = 440.0, gain = 0.36, decay = 8.0)
        addBellTone(buf, startSec = 0.22, durationSec = 0.30, freq = 554.37, gain = 0.38, decay = 7.5)
        addBellTone(buf, startSec = 0.36, durationSec = 0.44, freq = 659.25, gain = 0.38, decay = 6.0)
        addBellTone(buf, startSec = 0.36, durationSec = 0.44, freq = 880.00, gain = 0.42, decay = 6.0)
        return toPcm16(buf)
    }

    private fun buildDigitalWin(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.64).toInt())
        addPureTone(buf, startSec = 0.005, durationSec = 0.12, freq = 659.25, gain = 0.42, decay = 14.0)
        addPureTone(buf, startSec = 0.13, durationSec = 0.12, freq = 783.99, gain = 0.44, decay = 14.0)
        addPureTone(buf, startSec = 0.26, durationSec = 0.14, freq = 987.77, gain = 0.46, decay = 13.0)
        addPureTone(buf, startSec = 0.41, durationSec = 0.22, freq = 1318.51, gain = 0.50, decay = 9.0)
        return toPcm16(buf)
    }

    private fun buildMarimbaWin(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.72).toInt())
        addMarimbaHit(buf, startSec = 0.006, durationSec = 0.18, freq = 523.25, gain = 0.56, decay = 15.0)
        addMarimbaHit(buf, startSec = 0.14, durationSec = 0.18, freq = 659.25, gain = 0.58, decay = 14.0)
        addMarimbaHit(buf, startSec = 0.28, durationSec = 0.20, freq = 783.99, gain = 0.62, decay = 13.0)
        addMarimbaHit(buf, startSec = 0.42, durationSec = 0.29, freq = 1046.50, gain = 0.68, decay = 10.0)
        return toPcm16(buf)
    }

    private fun buildCrystalWin(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.78).toInt())
        addBellTone(buf, startSec = 0.005, durationSec = 0.26, freq = 1046.50, gain = 0.34, decay = 8.5)
        addBellTone(buf, startSec = 0.15, durationSec = 0.28, freq = 1318.51, gain = 0.36, decay = 8.0)
        addBellTone(buf, startSec = 0.30, durationSec = 0.46, freq = 1567.98, gain = 0.40, decay = 6.5)
        addBellTone(buf, startSec = 0.30, durationSec = 0.46, freq = 2093.00, gain = 0.28, decay = 7.0)
        return toPcm16(buf)
    }

    // ------------------------------------------------------------------------
    // Lose (descending minor cadence, 5 distinct sets)
    // ------------------------------------------------------------------------

    private fun buildLoseCadence(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.68).toInt())
        addBellTone(buf, startSec = 0.01, durationSec = 0.22, freq = 440.0, gain = 0.38, decay = 9.0)  // A4
        addBellTone(buf, startSec = 0.21, durationSec = 0.22, freq = 349.23, gain = 0.38, decay = 9.0) // F4
        addBellTone(buf, startSec = 0.41, durationSec = 0.26, freq = 293.66, gain = 0.42, decay = 7.5) // D4
        return toPcm16(buf)
    }

    private fun buildHeavyLoseCadence(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.72).toInt())
        addWoodThock(buf, startSec = 0.005, bodyFreq = 125.0, overtoneFreq = 240.0, clickGain = 0.40, bodyGain = 0.70, decay = 30.0, seed = 591)
        addBellTone(buf, startSec = 0.08, durationSec = 0.24, freq = 329.63, gain = 0.40, decay = 8.5)
        addBellTone(buf, startSec = 0.30, durationSec = 0.38, freq = 220.00, gain = 0.44, decay = 6.5)
        return toPcm16(buf)
    }

    private fun buildDigitalLose(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.56).toInt())
        addPureTone(buf, startSec = 0.005, durationSec = 0.16, freq = 493.88, gain = 0.44, decay = 12.0)
        addPureTone(buf, startSec = 0.18, durationSec = 0.16, freq = 392.00, gain = 0.44, decay = 12.0)
        addPureTone(buf, startSec = 0.36, durationSec = 0.19, freq = 293.66, gain = 0.46, decay = 10.0)
        return toPcm16(buf)
    }

    private fun buildMarimbaLose(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.64).toInt())
        addMarimbaHit(buf, startSec = 0.006, durationSec = 0.20, freq = 392.00, gain = 0.58, decay = 14.0)
        addMarimbaHit(buf, startSec = 0.19, durationSec = 0.20, freq = 311.13, gain = 0.58, decay = 13.0)
        addMarimbaHit(buf, startSec = 0.38, durationSec = 0.25, freq = 261.63, gain = 0.62, decay = 11.0)
        return toPcm16(buf)
    }

    private fun buildCrystalLose(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.70).toInt())
        addBellTone(buf, startSec = 0.005, durationSec = 0.24, freq = 659.25, gain = 0.34, decay = 9.0)
        addBellTone(buf, startSec = 0.22, durationSec = 0.24, freq = 523.25, gain = 0.34, decay = 9.0)
        addBellTone(buf, startSec = 0.42, durationSec = 0.27, freq = 440.00, gain = 0.38, decay = 7.5)
        return toPcm16(buf)
    }

    // ------------------------------------------------------------------------
    // Draw (calm balanced harmonic chime, 5 distinct sets)
    // ------------------------------------------------------------------------

    private fun buildDrawChime(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.54).toInt())
        addWoodThock(buf, startSec = 0.004, bodyFreq = 190.0, overtoneFreq = 370.0, clickGain = 0.28, bodyGain = 0.42, decay = 45.0, seed = 707)
        addBellTone(buf, startSec = 0.06, durationSec = 0.22, freq = 587.33, gain = 0.28, decay = 11.0)
        addBellTone(buf, startSec = 0.06, durationSec = 0.22, freq = 440.00, gain = 0.24, decay = 11.0)
        addBellTone(buf, startSec = 0.26, durationSec = 0.26, freq = 587.33, gain = 0.26, decay = 9.0)
        addBellTone(buf, startSec = 0.26, durationSec = 0.26, freq = 440.00, gain = 0.22, decay = 9.0)
        return toPcm16(buf)
    }

    private fun buildHeavyDrawChime(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.58).toInt())
        addWoodThock(buf, startSec = 0.004, bodyFreq = 145.0, overtoneFreq = 290.0, clickGain = 0.34, bodyGain = 0.56, decay = 36.0, seed = 708)
        addBellTone(buf, startSec = 0.07, durationSec = 0.24, freq = 440.0, gain = 0.32, decay = 9.5)
        addBellTone(buf, startSec = 0.28, durationSec = 0.28, freq = 440.0, gain = 0.32, decay = 8.5)
        return toPcm16(buf)
    }

    private fun buildDigitalDraw(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.44).toInt())
        addPureTone(buf, startSec = 0.005, durationSec = 0.16, freq = 523.25, gain = 0.42, decay = 13.0)
        addPureTone(buf, startSec = 0.21, durationSec = 0.20, freq = 523.25, gain = 0.42, decay = 11.0)
        return toPcm16(buf)
    }

    private fun buildMarimbaDraw(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.52).toInt())
        addMarimbaHit(buf, startSec = 0.005, durationSec = 0.22, freq = 440.0, gain = 0.54, decay = 14.0)
        addMarimbaHit(buf, startSec = 0.23, durationSec = 0.26, freq = 440.0, gain = 0.54, decay = 12.0)
        return toPcm16(buf)
    }

    private fun buildCrystalDraw(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.56).toInt())
        addBellTone(buf, startSec = 0.005, durationSec = 0.26, freq = 783.99, gain = 0.30, decay = 9.5)
        addBellTone(buf, startSec = 0.005, durationSec = 0.26, freq = 1174.66, gain = 0.24, decay = 9.5)
        addBellTone(buf, startSec = 0.26, durationSec = 0.29, freq = 783.99, gain = 0.28, decay = 8.5)
        return toPcm16(buf)
    }

    // ------------------------------------------------------------------------
    // Stalemate & Illegal (distinct non-event cues)
    // ------------------------------------------------------------------------

    private fun buildStalemateCadence(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.52).toInt())
        addWoodThock(buf, startSec = 0.004, bodyFreq = 180.0, overtoneFreq = 360.0, clickGain = 0.30, bodyGain = 0.45, decay = 44.0, seed = 606)
        addBellTone(buf, startSec = 0.07, durationSec = 0.20, freq = 440.0, gain = 0.40, decay = 10.0)
        addBellTone(buf, startSec = 0.24, durationSec = 0.27, freq = 392.0, gain = 0.40, decay = 8.0)
        return toPcm16(buf)
    }

    private fun buildIllegalBuzz(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.24).toInt())
        addLowBuzz(buf, startSec = 0.005, durationSec = 0.09, freq = 145.0, gain = 0.52)
        addLowBuzz(buf, startSec = 0.115, durationSec = 0.11, freq = 115.0, gain = 0.56)
        return toPcm16(buf)
    }

    // ------------------------------------------------------------------------
    // Listening Start (soft, low, short microphone-open blips, 5 distinct sets)
    // ------------------------------------------------------------------------

    private fun buildListeningStartSoft(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.11).toInt())
        addBellTone(buf, startSec = 0.004, durationSec = 0.095, freq = 330.0, gain = 0.22, decay = 24.0)
        return toPcm16(buf)
    }

    private fun buildListeningStartWood(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.12).toInt())
        addWoodThock(buf, startSec = 0.004, bodyFreq = 145.0, overtoneFreq = 290.0, clickGain = 0.16, bodyGain = 0.34, decay = 38.0, seed = 901)
        addBellTone(buf, startSec = 0.012, durationSec = 0.095, freq = 261.63, gain = 0.18, decay = 25.0)
        return toPcm16(buf)
    }

    private fun buildListeningStartDigital(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.10).toInt())
        addPureTone(buf, startSec = 0.004, durationSec = 0.088, freq = 392.00, gain = 0.22, decay = 26.0)
        return toPcm16(buf)
    }

    private fun buildListeningStartMarimba(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.12).toInt())
        addMarimbaHit(buf, startSec = 0.004, durationSec = 0.105, freq = 293.66, gain = 0.30, decay = 26.0)
        return toPcm16(buf)
    }

    private fun buildListeningStartGentleBell(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.12).toInt())
        addBellTone(buf, startSec = 0.004, durationSec = 0.105, freq = 440.00, gain = 0.18, decay = 24.0)
        return toPcm16(buf)
    }

    // ------------------------------------------------------------------------
    // Listening Success (bright two-note rise, 5 distinct sets)
    // ------------------------------------------------------------------------

    private fun buildListeningSuccessBell(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.22).toInt())
        addBellTone(buf, startSec = 0.004, durationSec = 0.095, freq = 523.25, gain = 0.32, decay = 20.0) // C5
        addBellTone(buf, startSec = 0.085, durationSec = 0.130, freq = 783.99, gain = 0.38, decay = 16.0) // G5
        return toPcm16(buf)
    }

    private fun buildListeningSuccessWarm(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.24).toInt())
        addWoodThock(buf, startSec = 0.004, bodyFreq = 210.0, overtoneFreq = 420.0, clickGain = 0.22, bodyGain = 0.38, decay = 42.0, seed = 911)
        addBellTone(buf, startSec = 0.015, durationSec = 0.095, freq = 587.33, gain = 0.30, decay = 19.0) // D5
        addBellTone(buf, startSec = 0.095, durationSec = 0.135, freq = 880.00, gain = 0.38, decay = 15.0) // A5
        return toPcm16(buf)
    }

    private fun buildListeningSuccessDigital(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.20).toInt())
        addPureTone(buf, startSec = 0.004, durationSec = 0.080, freq = 659.25, gain = 0.38, decay = 22.0) // E5
        addPureTone(buf, startSec = 0.082, durationSec = 0.110, freq = 987.77, gain = 0.44, decay = 18.0) // B5
        return toPcm16(buf)
    }

    private fun buildListeningSuccessMarimba(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.24).toInt())
        addMarimbaHit(buf, startSec = 0.004, durationSec = 0.105, freq = 698.46, gain = 0.48, decay = 20.0)  // F5
        addMarimbaHit(buf, startSec = 0.090, durationSec = 0.140, freq = 1046.50, gain = 0.56, decay = 16.0) // C6
        return toPcm16(buf)
    }

    private fun buildListeningSuccessBright(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.25).toInt())
        addBellTone(buf, startSec = 0.004, durationSec = 0.105, freq = 783.99, gain = 0.32, decay = 18.0)  // G5
        addBellTone(buf, startSec = 0.095, durationSec = 0.145, freq = 1174.66, gain = 0.38, decay = 14.0) // D6
        return toPcm16(buf)
    }

    // ------------------------------------------------------------------------
    // Listening Error (low descending / double buzz, 5 distinct sets)
    // ------------------------------------------------------------------------

    private fun buildListeningErrorDescendingBuzz(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.26).toInt())
        addLowBuzz(buf, startSec = 0.004, durationSec = 0.100, freq = 196.0, gain = 0.38)
        addLowBuzz(buf, startSec = 0.120, durationSec = 0.125, freq = 130.0, gain = 0.42)
        return toPcm16(buf)
    }

    private fun buildListeningErrorWoodBuzz(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.27).toInt())
        addWoodThock(buf, startSec = 0.004, bodyFreq = 125.0, overtoneFreq = 240.0, clickGain = 0.30, bodyGain = 0.46, decay = 36.0, seed = 921)
        addLowBuzz(buf, startSec = 0.030, durationSec = 0.095, freq = 175.0, gain = 0.36)
        addLowBuzz(buf, startSec = 0.140, durationSec = 0.120, freq = 110.0, gain = 0.42)
        return toPcm16(buf)
    }

    private fun buildListeningErrorDigitalBuzz(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.24).toInt())
        addLowBuzz(buf, startSec = 0.004, durationSec = 0.090, freq = 220.0, gain = 0.36)
        addLowBuzz(buf, startSec = 0.110, durationSec = 0.115, freq = 165.0, gain = 0.40)
        return toPcm16(buf)
    }

    private fun buildListeningErrorMarimbaBuzz(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.26).toInt())
        addMarimbaHit(buf, startSec = 0.004, durationSec = 0.095, freq = 207.65, gain = 0.40, decay = 22.0)
        addLowBuzz(buf, startSec = 0.095, durationSec = 0.145, freq = 138.59, gain = 0.42)
        return toPcm16(buf)
    }

    private fun buildListeningErrorDoubleLowBuzz(): ShortArray {
        val buf = DoubleArray((SAMPLE_RATE * 0.27).toInt())
        addLowBuzz(buf, startSec = 0.004, durationSec = 0.090, freq = 205.0, gain = 0.36)
        addLowBuzz(buf, startSec = 0.105, durationSec = 0.085, freq = 155.0, gain = 0.38)
        addBellTone(buf, startSec = 0.195, durationSec = 0.070, freq = 185.0, gain = 0.24, decay = 26.0)
        return toPcm16(buf)
    }

    // ------------------------------------------------------------------------
    // Acoustic Synthesis Primitives
    // ------------------------------------------------------------------------

    private fun addWoodSlide(
        buf: DoubleArray,
        startSec: Double = 0.0,
        endSec: Double,
        gain: Double,
        seed: Int
    ) {
        val startIdx = (startSec * SAMPLE_RATE).toInt().coerceAtLeast(0)
        val endIdx = (endSec * SAMPLE_RATE).toInt().coerceAtMost(buf.size)
        val len = (endIdx - startIdx).coerceAtLeast(1)
        val rng = Random(seed)
        var prevNoise = 0.0
        for (i in startIdx until endIdx) {
            val env = sin(PI * (i - startIdx) / len) * gain
            val white = rng.nextDouble(-1.0, 1.0)
            prevNoise = 0.7 * prevNoise + 0.3 * white
            buf[i] += prevNoise * env
        }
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
            val rawNoise = rng.nextDouble(-1.0, 1.0)
            lp = 0.55 * lp + 0.45 * rawNoise
            val click = (rawNoise - lp * 0.4) * exp(-t * 320.0) * clickGain
            val pitchDrop = 1.0 + 0.18 * exp(-t * 140.0)
            val body = (
                0.72 * sin(2.0 * PI * bodyFreq * pitchDrop * t) +
                    0.28 * sin(2.0 * PI * overtoneFreq * t)
                ) * exp(-t * decay) * bodyGain
            buf[i] += click + body
        }
    }

    private fun addMarimbaHit(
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
            val attack = (t / 0.003).coerceAtMost(1.0)
            val fundamental = sin(2.0 * PI * freq * t) * exp(-t * decay)
            // Marimba bars naturally emphasize the 4th harmonic briefly on impact.
            val barOvertone = 0.25 * sin(2.0 * PI * freq * 4.0 * t) * exp(-t * decay * 3.0)
            buf[i] += (fundamental + barOvertone) * attack * gain
        }
    }

    private fun addPureTone(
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
            val attack = (t / 0.004).coerceAtMost(1.0)
            val env = attack * exp(-t * decay)
            val wave = 0.86 * sin(2.0 * PI * freq * t) + 0.14 * sin(2.0 * PI * freq * 2.0 * t)
            buf[i] += wave * env * gain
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

/**
 * Plays synthesized built-in sound sets (via AudioTrack) and user-selected local audio files
 * (via MediaPlayer) off the main thread. All audio calls are wrapped in try/catch.
 */
class ChessSoundPlayer(context: Context) {
    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "chess-sound-play").apply { isDaemon = true }
    }
    private val releaseScheduler = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "chess-sound-release").apply { isDaemon = true }
    }
    private val liveTracks = ConcurrentHashMap.newKeySet<AudioTrack>()
    private val eventCache = ConcurrentHashMap<Pair<SoundEvent, Int>, ShortArray>()
    private val stalemateClip: ShortArray by lazy { ChessSoundSynthesizer.synthesizeStalemate() }
    private val illegalClip: ShortArray by lazy { ChessSoundSynthesizer.synthesizeIllegal() }

    @Volatile
    private var activeMediaPlayer: MediaPlayer? = null

    @Volatile
    private var previewMediaPlayer: MediaPlayer? = null

    @Volatile
    private var previewAudioTrack: AudioTrack? = null

    private val previewGeneration = java.util.concurrent.atomic.AtomicLong(0L)
    private val previewExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val queueLock = Any()
    private var queuedCueCount = 0
    private val idleCallbacks = mutableListOf<Runnable>()

    @Volatile
    private var released = false

    val isIdle: Boolean
        get() = synchronized(queueLock) { queuedCueCount <= 0 }

    /** Pre-renders built-in PCM clips for the active choices plus stalemate/illegal off the main thread. */
    fun prewarm(eventChoices: Map<SoundEvent, SoundChoice>) {
        if (released) return
        val snapshot = eventChoices.toMap()
        try {
            executor.execute {
                if (released) return@execute
                for ((event, choice) in snapshot) {
                    if (released) return@execute
                    if (choice is SoundChoice.BuiltIn) {
                        eventCache.getOrPut(event to choice.index) {
                            ChessSoundSynthesizer.synthesizeEvent(event, choice.index)
                        }
                    }
                }
                if (!released) {
                    stalemateClip
                    illegalClip
                }
            }
        } catch (_: Throwable) {
        }
    }

    fun playCue(
        cue: SoundCue,
        eventChoices: Map<SoundEvent, SoundChoice>,
        eventEnabled: Map<SoundEvent, Boolean> = emptyMap(),
        onStarted: (() -> Unit)? = null
    ): Boolean {
        if (released) return false
        return when (cue) {
            is SoundCue.Event -> {
                if (eventEnabled[cue.event] == false) return false
                val choice = eventChoices[cue.event] ?: SoundChoice.DEFAULT
                playEventChoiceQueued(cue.event, choice, onStarted)
            }
            SoundCue.Stalemate -> enqueuePcmProvider(onStarted) { stalemateClip }
            SoundCue.Illegal -> enqueuePcmProvider(onStarted) { illegalClip }
        }
    }

    fun playEventChoice(event: SoundEvent, choice: SoundChoice) {
        playEventChoiceQueued(event, choice, onStarted = null)
    }

    private fun playEventChoiceQueued(
        event: SoundEvent,
        choice: SoundChoice,
        onStarted: (() -> Unit)? = null
    ): Boolean {
        if (released) return false
        return when (choice) {
            is SoundChoice.BuiltIn -> {
                val cached = eventCache[event to choice.index]
                if (cached != null) {
                    enqueuePcmProvider(onStarted) { cached }
                } else {
                    enqueuePcmProvider(onStarted) {
                        eventCache.getOrPut(event to choice.index) {
                            ChessSoundSynthesizer.synthesizeEvent(event, choice.index)
                        }
                    }
                }
            }
            is SoundChoice.CustomFile -> {
                val queuedAtMs = SystemClock.elapsedRealtime()
                incrementQueuedCount()
                try {
                    executor.execute {
                        if (released || isCueLate(queuedAtMs)) {
                            onCueTaskFinished()
                            return@execute
                        }
                        val finishOnce = AtomicBoolean(false)
                        val onFinished = {
                            if (finishOnce.compareAndSet(false, true)) {
                                onCueTaskFinished()
                            }
                        }
                        val started = playCustomUriAsync(
                            uriString = choice.uri,
                            onStarted = onStarted,
                            onFinished = onFinished
                        )
                        if (!started && !released) {
                            // Fall back to default built-in sound if the custom file was moved or removed.
                            val fallback = eventCache.getOrPut(event to 0) {
                                ChessSoundSynthesizer.synthesizeEvent(event, 0)
                            }
                            playPcm(fallback, onStarted, onFinished)
                        } else if (!started) {
                            onFinished()
                        }
                    }
                    true
                } catch (_: Throwable) {
                    onCueTaskFinished()
                    false
                }
            }
        }
    }

    private fun isCueLate(queuedAtMs: Long): Boolean =
        SystemClock.elapsedRealtime() - queuedAtMs > LATE_CUE_DROP_MS

    fun runWhenQueueIdle(action: Runnable): Runnable {
        val wrapper = Runnable { action.run() }
        val runNow: Boolean
        synchronized(queueLock) {
            if (queuedCueCount <= 0 || released) {
                runNow = true
            } else {
                idleCallbacks.add(wrapper)
                runNow = false
            }
        }
        if (runNow) {
            wrapper.run()
        }
        return wrapper
    }

    fun cancelIdleCallback(callback: Runnable) {
        synchronized(queueLock) {
            idleCallbacks.remove(callback)
        }
        mainHandler.removeCallbacks(callback)
    }

    private fun incrementQueuedCount() {
        synchronized(queueLock) {
            queuedCueCount++
        }
    }

    private fun onCueTaskFinished() {
        val toRun: List<Runnable>
        synchronized(queueLock) {
            if (queuedCueCount > 0) queuedCueCount--
            toRun = if (queuedCueCount == 0 && idleCallbacks.isNotEmpty()) {
                val copy = idleCallbacks.toList()
                idleCallbacks.clear()
                copy
            } else {
                emptyList()
            }
        }
        toRun.forEach { mainHandler.post(it) }
    }

    /**
     * Starts an interruptible preview for a single sound choice in Sound Settings.
     * Calls [onFinished] on the main thread when playback completes naturally.
     */
    fun startPreview(event: SoundEvent, choice: SoundChoice, onFinished: () -> Unit) {
        if (released) {
            mainHandler.post(onFinished)
            return
        }
        stopPreview()
        val gen = previewGeneration.incrementAndGet()

        when (choice) {
            is SoundChoice.BuiltIn -> {
                val pcm = eventCache.getOrPut(event to choice.index) {
                    ChessSoundSynthesizer.synthesizeEvent(event, choice.index)
                }
                try {
                    previewExecutor.execute {
                        if (released || previewGeneration.get() != gen) return@execute
                        playPreviewPcmBlocking(pcm, gen)
                        if (!released && previewGeneration.get() == gen) {
                            mainHandler.post(onFinished)
                        }
                    }
                } catch (_: Throwable) {
                    mainHandler.post(onFinished)
                }
            }
            is SoundChoice.CustomFile -> {
                try {
                    val uri = Uri.parse(choice.uri)
                    val player = MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        setDataSource(appContext, uri)
                        setOnCompletionListener { mp ->
                            if (previewGeneration.get() == gen) {
                                stopPreviewPlayerOnly(mp)
                                mainHandler.post(onFinished)
                            }
                        }
                        setOnErrorListener { mp, _, _ ->
                            if (previewGeneration.get() == gen) {
                                stopPreviewPlayerOnly(mp)
                                mainHandler.post(onFinished)
                            }
                            true
                        }
                        prepare()
                        start()
                    }
                    if (previewGeneration.get() == gen && !released) {
                        previewMediaPlayer = player
                    } else {
                        stopPreviewPlayerOnly(player)
                    }
                } catch (_: Throwable) {
                    // Fall back to default built-in sound if the custom file cannot be opened.
                    val fallback = eventCache.getOrPut(event to 0) {
                        ChessSoundSynthesizer.synthesizeEvent(event, 0)
                    }
                    try {
                        previewExecutor.execute {
                            if (released || previewGeneration.get() != gen) return@execute
                            playPreviewPcmBlocking(fallback, gen)
                            if (!released && previewGeneration.get() == gen) {
                                mainHandler.post(onFinished)
                            }
                        }
                    } catch (_: Throwable) {
                        mainHandler.post(onFinished)
                    }
                }
            }
        }
    }

    /** Immediately stops any currently playing sound preview. */
    fun stopPreview() {
        previewGeneration.incrementAndGet()
        val mp = previewMediaPlayer
        previewMediaPlayer = null
        if (mp != null) {
            stopPreviewPlayerOnly(mp)
        }
        val track = previewAudioTrack
        previewAudioTrack = null
        if (track != null) {
            try {
                track.pause()
                track.flush()
                track.stop()
                track.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun stopPreviewPlayerOnly(player: MediaPlayer) {
        if (previewMediaPlayer === player) {
            previewMediaPlayer = null
        }
        try {
            if (player.isPlaying) {
                player.stop()
            }
        } catch (_: Throwable) {
        }
        try {
            player.release()
        } catch (_: Throwable) {
        }
    }

    private fun playPreviewPcmBlocking(pcm: ShortArray, gen: Long) {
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

            if (previewGeneration.get() != gen || released) return
            previewAudioTrack = track
            track.write(pcm, 0, pcm.size)
            track.play()
            val totalMs = (pcm.size * 1000L) / ChessSoundSynthesizer.SAMPLE_RATE + 30L
            var elapsed = 0L
            while (elapsed < totalMs && previewGeneration.get() == gen && !released) {
                val slice = minOf(25L, totalMs - elapsed)
                Thread.sleep(slice)
                elapsed += slice
            }
        } catch (_: Throwable) {
        } finally {
            if (previewAudioTrack === track) {
                previewAudioTrack = null
            }
            try {
                track?.stop()
                track?.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun enqueuePcmProvider(
        onStarted: (() -> Unit)?,
        provider: () -> ShortArray
    ): Boolean {
        val queuedAtMs = SystemClock.elapsedRealtime()
        incrementQueuedCount()
        return try {
            executor.execute {
                if (released || isCueLate(queuedAtMs)) {
                    onCueTaskFinished()
                    return@execute
                }
                val finishOnce = AtomicBoolean(false)
                val onFinished = {
                    if (finishOnce.compareAndSet(false, true)) {
                        onCueTaskFinished()
                    }
                }
                val pcm = try {
                    provider()
                } catch (_: Throwable) {
                    onFinished()
                    return@execute
                }
                playPcm(pcm, onStarted, onFinished)
            }
            true
        } catch (_: Throwable) {
            onCueTaskFinished()
            false
        }
    }

    private fun playCustomUriAsync(
        uriString: String,
        onStarted: (() -> Unit)?,
        onFinished: () -> Unit
    ): Boolean {
        stopActiveMediaPlayer()
        var player: MediaPlayer? = null
        val cleanedUp = AtomicBoolean(false)
        fun releasePlayer() {
            if (!cleanedUp.compareAndSet(false, true)) return
            val target = player
            if (activeMediaPlayer === target) {
                activeMediaPlayer = null
            }
            try {
                if (target?.isPlaying == true) {
                    target.stop()
                }
            } catch (_: Throwable) {
            }
            try {
                target?.release()
            } catch (_: Throwable) {
            }
            onFinished()
        }

        return try {
            val uri = Uri.parse(uriString)
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(appContext, uri)
                setOnCompletionListener {
                    releasePlayer()
                }
                setOnErrorListener { _, _, _ ->
                    releasePlayer()
                    true
                }
                prepare()
            }
            if (released) {
                try {
                    player.release()
                } catch (_: Throwable) {
                }
                return false
            }
            activeMediaPlayer = player
            val durationMs = player.duration.coerceIn(100, 4000).toLong()
            player.start()
            if (onStarted != null) {
                mainHandler.post(onStarted)
            }
            try {
                releaseScheduler.schedule(
                    { releasePlayer() },
                    durationMs + 40L,
                    TimeUnit.MILLISECONDS
                )
            } catch (_: Throwable) {
                releasePlayer()
            }
            true
        } catch (_: Throwable) {
            try {
                if (activeMediaPlayer === player) {
                    activeMediaPlayer = null
                }
                player?.release()
            } catch (_: Throwable) {
            }
            false
        }
    }

    private fun stopActiveMediaPlayer() {
        try {
            activeMediaPlayer?.stop()
            activeMediaPlayer?.release()
        } catch (_: Throwable) {
        } finally {
            activeMediaPlayer = null
        }
    }

    private fun playPcm(
        pcm: ShortArray,
        onStarted: (() -> Unit)?,
        onFinished: () -> Unit
    ) {
        var track: AudioTrack? = null
        val cleanedUp = AtomicBoolean(false)
        fun releaseTrack() {
            if (!cleanedUp.compareAndSet(false, true)) return
            val target = track
            if (target != null) {
                liveTracks.remove(target)
                try {
                    target.stop()
                } catch (_: Throwable) {
                }
                try {
                    target.release()
                } catch (_: Throwable) {
                }
            }
            onFinished()
        }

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

            if (released) {
                releaseTrack()
                return
            }
            liveTracks.add(track)
            track.write(pcm, 0, pcm.size)
            track.play()
            if (onStarted != null) {
                mainHandler.post(onStarted)
            }
            val durationMs = (pcm.size * 1000L) / ChessSoundSynthesizer.SAMPLE_RATE + 30L
            try {
                releaseScheduler.schedule(
                    { releaseTrack() },
                    durationMs,
                    TimeUnit.MILLISECONDS
                )
            } catch (_: Throwable) {
                releaseTrack()
            }
        } catch (_: Throwable) {
            // Safely ignore AudioTrack failures on devices without audio hardware.
            releaseTrack()
        }
    }

    fun release() {
        released = true
        synchronized(queueLock) {
            queuedCueCount = 0
            idleCallbacks.forEach { mainHandler.removeCallbacks(it) }
            idleCallbacks.clear()
        }
        stopPreview()
        stopActiveMediaPlayer()
        val tracksToRelease = liveTracks.toList()
        liveTracks.clear()
        for (track in tracksToRelease) {
            try {
                track.stop()
            } catch (_: Throwable) {
            }
            try {
                track.release()
            } catch (_: Throwable) {
            }
        }
        try {
            releaseScheduler.shutdownNow()
        } catch (_: Throwable) {
        }
        try {
            previewExecutor.shutdownNow()
        } catch (_: Throwable) {
        }
        try {
            executor.shutdownNow()
        } catch (_: Throwable) {
        }
    }

    companion object {
        private const val LATE_CUE_DROP_MS = 1_500L
    }
}
