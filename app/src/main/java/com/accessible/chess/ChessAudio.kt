package com.accessible.chess

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.speech.tts.TextToSpeech
import java.util.Locale

enum class SoundCue {
    MOVE,
    CAPTURE,
    CHECK,
    CHECKMATE,
    ILLEGAL
}

data class AudioFeedbackEvent(
    val speech: String,
    val cue: SoundCue? = null
)

/**
 * Manages English TextToSpeech announcements and ToneGenerator sound cues.
 * Every audio call is wrapped in try/catch so missing audio hardware never crashes gameplay.
 */
class ChessAudioController(context: Context) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeech: String? = null
    private var toneGenerator: ToneGenerator? = null

    init {
        try {
            tts = TextToSpeech(context.applicationContext, this)
        } catch (_: Throwable) {
            tts = null
        }
        try {
            toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, 85)
        } catch (_: Throwable) {
            toneGenerator = null
        }
    }

    override fun onInit(status: Int) {
        try {
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return
                val res = engine.setLanguage(Locale.US)
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.setLanguage(Locale.ENGLISH)
                }
                engine.setSpeechRate(1.0f)
                ttsReady = true
                pendingSpeech?.let { text ->
                    pendingSpeech = null
                    speak(text)
                }
            }
        } catch (_: Throwable) {
            ttsReady = false
        }
    }

    fun dispatch(event: AudioFeedbackEvent) {
        if (event.cue != null) {
            playTone(event.cue)
        }
        speak(event.speech)
    }

    fun speak(text: String) {
        if (text.isBlank()) return
        try {
            if (ttsReady) {
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "chess_${System.nanoTime()}")
            } else {
                pendingSpeech = text
            }
        } catch (_: Throwable) {
            // Keep game responsive even if TTS fails.
        }
    }

    fun playTone(cue: SoundCue) {
        try {
            val tg = toneGenerator ?: return
            tg.stopTone()
            when (cue) {
                SoundCue.MOVE -> tg.startTone(ToneGenerator.TONE_PROP_BEEP, 85)
                SoundCue.CAPTURE -> tg.startTone(ToneGenerator.TONE_PROP_ACK, 150)
                SoundCue.CHECK -> tg.startTone(ToneGenerator.TONE_CDMA_ABBR_ALERT, 220)
                SoundCue.CHECKMATE -> tg.startTone(ToneGenerator.TONE_CDMA_CONFIRM, 380)
                SoundCue.ILLEGAL -> tg.startTone(ToneGenerator.TONE_PROP_NACK, 200)
            }
        } catch (_: Throwable) {
            // Keep game responsive if ToneGenerator is unavailable.
        }
    }

    fun release() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Throwable) {
        }
        tts = null
        ttsReady = false
        try {
            toneGenerator?.release()
        } catch (_: Throwable) {
        }
        toneGenerator = null
    }
}
