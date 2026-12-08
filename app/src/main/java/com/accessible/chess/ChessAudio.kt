package com.accessible.chess

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale

data class AudioFeedbackEvent(
    val speech: String,
    val cue: SoundCue? = null,
    val forceRepeat: Boolean = false
)

/**
 * Coordinates Android TextToSpeech (with installed voice selection + English/Hindi support)
 * and synthesized wooden chess board audio cues.
 * Deduplicates rapid identical speech and uses QUEUE_FLUSH to prevent double announcements.
 */
class ChessAudioController(
    context: Context,
    initialLanguage: AppLanguage,
    initialVoiceName: String?,
    private val onVoicesLoaded: (voices: List<TtsVoiceOption>, activeVoiceName: String?, supportsHindi: Boolean) -> Unit
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeech: String? = null
    private val soundPlayer = ChessSoundPlayer()

    private var installedVoices: List<Voice> = emptyList()
    private var selectedLanguage: AppLanguage = initialLanguage
    private var selectedVoiceName: String? = initialVoiceName
    private var hindiSupported: Boolean = false

    private var lastSpokenText: String? = null
    private var lastSpokenAtMs: Long = 0L

    init {
        try {
            tts = TextToSpeech(context.applicationContext, this)
        } catch (_: Throwable) {
            tts = null
        }
    }

    override fun onInit(status: Int) {
        try {
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return
                engine.setSpeechRate(1.0f)
                loadInstalledVoices(engine)
                applyVoiceAndLanguage(engine)
                ttsReady = true
                notifyVoicesUpdated()

                pendingSpeech?.let { text ->
                    pendingSpeech = null
                    speak(text, forceRepeat = true)
                }
            } else {
                notifyVoicesUpdated()
            }
        } catch (_: Throwable) {
            ttsReady = false
            notifyVoicesUpdated()
        }
    }

    fun dispatch(event: AudioFeedbackEvent) {
        if (event.cue != null) {
            soundPlayer.play(event.cue)
        }
        if (event.speech.isNotBlank()) {
            speak(event.speech, forceRepeat = event.forceRepeat)
        }
    }

    fun playTone(cue: SoundCue) {
        soundPlayer.play(cue)
    }

    fun speak(text: String, forceRepeat: Boolean = false) {
        if (text.isBlank()) return
        val now = System.currentTimeMillis()
        // Prevent duplicate back-to-back speech of the exact same utterance.
        if (!forceRepeat && text == lastSpokenText && (now - lastSpokenAtMs) < 700L) {
            return
        }
        lastSpokenText = text
        lastSpokenAtMs = now
        try {
            if (ttsReady) {
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "chess_${System.nanoTime()}")
            } else {
                pendingSpeech = text
            }
        } catch (_: Throwable) {
        }
    }

    /** Selects an installed voice by name and plays a short voice sample. */
    fun selectVoiceAndPlaySample(voiceName: String): Boolean {
        selectedVoiceName = voiceName
        val engine = tts
        if (engine != null && ttsReady) {
            applyVoiceAndLanguage(engine)
        }
        notifyVoicesUpdated()
        val chosenVoice = installedVoices.firstOrNull { it.name == voiceName }
        val isHindiVoice = chosenVoice?.locale?.language.equals("hi", ignoreCase = true)
        speak(ChessStrings.voiceSample(hindiVoice = isHindiVoice), forceRepeat = true)
        return hindiSupported
    }

    /** Updates announcement language and switches to a Hindi voice automatically if needed and installed. */
    fun selectLanguage(language: AppLanguage): Boolean {
        selectedLanguage = language
        val engine = tts
        if (engine != null && ttsReady) {
            if (language == AppLanguage.HINDI) {
                val current = installedVoices.firstOrNull { it.name == selectedVoiceName }
                if (current == null || !current.locale.language.equals("hi", ignoreCase = true)) {
                    val hindiVoice = installedVoices.firstOrNull { it.locale.language.equals("hi", ignoreCase = true) }
                    if (hindiVoice != null) {
                        selectedVoiceName = hindiVoice.name
                    }
                }
            } else if (language == AppLanguage.ENGLISH) {
                val current = installedVoices.firstOrNull { it.name == selectedVoiceName }
                if (current != null && current.locale.language.equals("hi", ignoreCase = true)) {
                    val englishVoice = installedVoices.firstOrNull { it.locale.language.equals("en", ignoreCase = true) }
                    if (englishVoice != null) {
                        selectedVoiceName = englishVoice.name
                    }
                }
            }
            applyVoiceAndLanguage(engine)
        }
        notifyVoicesUpdated()
        val effective = if (language == AppLanguage.HINDI && hindiSupported) AppLanguage.HINDI else AppLanguage.ENGLISH
        val sample = ChessStrings.languageChangedSample(
            effectiveLang = effective,
            requestedHindiUnsupported = language == AppLanguage.HINDI && !hindiSupported
        )
        speak(sample, forceRepeat = true)
        return hindiSupported
    }

    fun currentActiveVoiceName(): String? = selectedVoiceName

    private fun loadInstalledVoices(engine: TextToSpeech) {
        val raw = try {
            engine.voices?.toList().orEmpty()
        } catch (_: Throwable) {
            emptyList()
        }
        val offlineFirst = raw.filter { !it.isNetworkConnectionRequired }
        val candidates = if (offlineFirst.isNotEmpty()) offlineFirst else raw

        installedVoices = candidates.sortedWith(
            compareBy<Voice>(
                {
                    when (it.locale?.language?.lowercase(Locale.ROOT)) {
                        "en" -> 0
                        "hi" -> 1
                        else -> 2
                    }
                },
                { it.locale?.displayName.orEmpty() },
                { it.name }
            )
        )
    }

    private fun applyVoiceAndLanguage(engine: TextToSpeech) {
        val chosen = installedVoices.firstOrNull { it.name == selectedVoiceName }
        if (chosen != null) {
            try {
                engine.voice = chosen
                hindiSupported = chosen.locale?.language.equals("hi", ignoreCase = true)
                return
            } catch (_: Throwable) {
            }
        }

        // Fall back to explicit locale if no specific voice is selected or found.
        if (selectedLanguage == AppLanguage.HINDI) {
            val hiLocale = Locale.forLanguageTag("hi-IN")
            val res = engine.setLanguage(hiLocale)
            hindiSupported = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
            if (!hindiSupported) {
                engine.setLanguage(Locale.US)
            }
        } else {
            val res = engine.setLanguage(Locale.US)
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.ENGLISH)
            }
            hindiSupported = false
        }
        selectedVoiceName = try {
            engine.voice?.name
        } catch (_: Throwable) {
            selectedVoiceName
        }
    }

    private fun notifyVoicesUpdated() {
        val countsByLocale = mutableMapOf<String, Int>()
        val options = installedVoices.map { voice ->
            val locale = voice.locale ?: Locale.US
            val localeTitle = locale.getDisplayName(Locale.ENGLISH).ifBlank { locale.toLanguageTag() }
            val idx = (countsByLocale[localeTitle] ?: 0) + 1
            countsByLocale[localeTitle] = idx
            val supportsHi = locale.language.equals("hi", ignoreCase = true)
            TtsVoiceOption(
                name = voice.name,
                label = "$localeTitle · Voice $idx",
                languageCode = locale.language.lowercase(Locale.ROOT),
                supportsHindi = supportsHi
            )
        }
        onVoicesLoaded(options, selectedVoiceName, hindiSupported)
    }

    fun release() {
        soundPlayer.release()
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Throwable) {
        }
        tts = null
        ttsReady = false
    }
}
