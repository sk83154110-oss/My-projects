package com.accessible.chess

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale

data class AudioFeedbackEvent(
    val speech: String,
    val cue: SoundCue? = null,
    val forceRepeat: Boolean = false,
    val followUpSpeech: String? = null,
    val trailingSpeech: String? = null,
    val completionId: Long? = null,
    val stopOnly: Boolean = false,
    val restartBackgroundMusic: Boolean = false
)

/**
 * Coordinates Android TextToSpeech (with automatic engine & voice discovery, English/Hindi
 * support, per-event customizable sounds, and sequential move-explanation callbacks) while
 * preventing double announcements.
 */
class ChessAudioController(
    context: Context,
    initialLanguage: AppLanguage,
    initialEnginePackage: String?,
    initialVoiceName: String?,
    initialSoundChoices: Map<SoundEvent, SoundChoice>,
    private val onTtsStateChanged: (
        engines: List<TtsEngineOption>,
        activeEnginePackage: String?,
        voices: List<TtsVoiceOption>,
        activeVoiceName: String?,
        supportsHindi: Boolean
    ) -> Unit,
    private val onSpeechSequenceCompleted: (Long) -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val soundPlayer = ChessSoundPlayer(appContext)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var initGeneration = 0
    private var pendingSpeech: String? = null
    private var pendingRunnable: Runnable? = null
    private var activeCompletionId: Long? = null

    private var installedEngines: List<TtsEngineOption> = emptyList()
    private var installedVoices: List<Voice> = emptyList()

    private var selectedLanguage: AppLanguage = initialLanguage
    private var selectedEnginePackage: String? = initialEnginePackage
    private var selectedVoiceName: String? = initialVoiceName
    private var hindiSupported: Boolean = false

    @Volatile
    private var soundChoices: Map<SoundEvent, SoundChoice> = initialSoundChoices

    private var lastSpokenText: String? = null
    private var lastSpokenAtMs: Long = 0L

    init {
        installedEngines = queryInstalledEnginesFromPackageManager()
        initializeEngine(selectedEnginePackage)
    }

    /** Re-initializes TextToSpeech bound to [targetEnginePackage] (or system default if null). */
    private fun initializeEngine(targetEnginePackage: String?) {
        shutdownCurrentTts()
        val generation = ++initGeneration
        ttsReady = false

        val listener = TextToSpeech.OnInitListener { status ->
            if (generation != initGeneration) return@OnInitListener
            handleEngineInit(status)
        }

        try {
            tts = if (!targetEnginePackage.isNullOrBlank()) {
                TextToSpeech(appContext, listener, targetEnginePackage)
            } else {
                TextToSpeech(appContext, listener)
            }
        } catch (_: Throwable) {
            try {
                tts = TextToSpeech(appContext, listener)
            } catch (_: Throwable) {
                tts = null
                notifyState()
            }
        }
    }

    private fun handleEngineInit(status: Int) {
        try {
            val engine = tts
            if (status == TextToSpeech.SUCCESS && engine != null) {
                engine.setSpeechRate(1.0f)
                attachUtteranceListener(engine)
                loadInstalledEngines(engine)

                // Resolve active engine package name cleanly.
                if (selectedEnginePackage.isNullOrBlank() ||
                    installedEngines.none { it.packageName == selectedEnginePackage }
                ) {
                    selectedEnginePackage = engine.defaultEngine?.takeIf { it.isNotBlank() }
                        ?: installedEngines.firstOrNull()?.packageName
                }

                loadInstalledVoices(engine)
                applyVoiceAndLanguage(engine)
                ttsReady = true
                notifyState()

                pendingSpeech?.let { text ->
                    pendingSpeech = null
                    speak(text, forceRepeat = true)
                }
            } else {
                // If a saved engine was uninstalled or failed to bind, fall back to system default.
                if (!selectedEnginePackage.isNullOrBlank()) {
                    selectedEnginePackage = null
                    initializeEngine(null)
                } else {
                    notifyState()
                }
            }
        } catch (_: Throwable) {
            ttsReady = false
            notifyState()
        }
    }

    /**
     * Automatically refreshes installed TTS engines and voices of the active engine.
     * Invoked from system BroadcastReceivers (package install/remove, TTS data installed)
     * and Activity.onResume() with no manual refresh button needed.
     */
    fun refreshEnginesAndVoices() {
        val currentEngine = tts
        val pmEngines = queryInstalledEnginesFromPackageManager()
        val engineList = if (currentEngine != null && ttsReady) {
            loadInstalledEngines(currentEngine)
            installedEngines
        } else {
            installedEngines = pmEngines
            pmEngines
        }

        val currentPkg = selectedEnginePackage
        val selectedStillInstalled = currentPkg == null || engineList.any { it.packageName == currentPkg }

        if (!selectedStillInstalled) {
            // Selected engine was uninstalled — switch automatically to the system default engine.
            selectedEnginePackage = null
            selectedVoiceName = null
            initializeEngine(null)
            return
        }

        if (currentEngine != null && ttsReady) {
            // Re-query voices from the active engine in case voices were added or removed.
            loadInstalledVoices(currentEngine)
            applyVoiceAndLanguage(currentEngine)
            notifyState()
        } else {
            initializeEngine(selectedEnginePackage)
        }
    }

    /** Switches to another installed TTS engine and reloads its voices. */
    fun selectEngine(packageName: String) {
        if (packageName == selectedEnginePackage && ttsReady) {
            refreshEnginesAndVoices()
            return
        }
        selectedEnginePackage = packageName
        // Reset voice so the new engine picks an appropriate default voice for the active language.
        selectedVoiceName = null
        installedVoices = emptyList()
        notifyState()
        initializeEngine(packageName)
    }

    /** Selects a voice belonging to the active engine (silent so TalkBack does not double-speak). */
    fun selectVoice(voiceName: String): Boolean {
        selectedVoiceName = voiceName
        val engine = tts
        if (engine != null && ttsReady) {
            applyVoiceAndLanguage(engine)
        }
        notifyState()
        return hindiSupported
    }

    /** Updates announcement language and automatically picks a matching voice if current voice no longer matches. */
    fun selectLanguage(language: AppLanguage): Boolean {
        selectedLanguage = language
        val engine = tts
        if (engine != null && ttsReady) {
            val current = installedVoices.firstOrNull { it.name == selectedVoiceName }
            if (current == null || !voiceMatchesLanguage(current.locale?.language.orEmpty(), language)) {
                val matchingVoice = installedVoices.firstOrNull {
                    voiceMatchesLanguage(it.locale?.language.orEmpty(), language)
                }
                selectedVoiceName = matchingVoice?.name
            }
            applyVoiceAndLanguage(engine)
        } else {
            selectedVoiceName = null
        }
        notifyState()
        return hindiSupported
    }

    /** Speaks a short sample using the currently selected engine, voice, and language. */
    fun playSample() {
        val sample = ChessStrings.voiceSample(selectedLanguage, hindiSupported)
        speak(sample, forceRepeat = true)
    }

    fun updateSoundChoices(choices: Map<SoundEvent, SoundChoice>) {
        soundChoices = choices
    }

    fun previewSoundChoice(event: SoundEvent, choice: SoundChoice) {
        soundPlayer.playEventChoice(event, choice)
    }

    fun startSoundPreview(event: SoundEvent, choice: SoundChoice, onFinished: () -> Unit) {
        soundPlayer.startPreview(event, choice, onFinished)
    }

    fun stopSoundPreview() {
        soundPlayer.stopPreview()
    }

    fun dispatch(event: AudioFeedbackEvent) {
        cancelPendingSequence()
        if (event.stopOnly) {
            stopSpeech()
            return
        }
        if (event.cue != null) {
            soundPlayer.playCue(event.cue, soundChoices)
        }

        val followUp = event.followUpSpeech?.takeIf { it.isNotBlank() }
        val trailing = event.trailingSpeech?.takeIf { it.isNotBlank() }
        val completionId = event.completionId
        if (followUp != null) {
            // Wait briefly for the short move sound to finish, then speak move -> explanation -> next turn in order.
            val delayAfterSoundMs = if (event.cue != null) 380L else 0L
            val runnable = Runnable {
                pendingRunnable = null
                speakWithFollowUp(
                    primary = event.speech,
                    followUp = followUp,
                    trailing = trailing,
                    completionId = completionId
                )
            }
            pendingRunnable = runnable
            if (delayAfterSoundMs > 0L) {
                mainHandler.postDelayed(runnable, delayAfterSoundMs)
            } else {
                runnable.run()
            }
            return
        }

        if (event.speech.isNotBlank()) {
            speak(event.speech, forceRepeat = event.forceRepeat)
        }
        if (completionId != null) {
            notifySequenceCompleted(completionId)
        }
    }

    fun stopSpeech() {
        cancelPendingSequence()
        try {
            tts?.stop()
        } catch (_: Throwable) {
        }
        activeCompletionId?.let { id ->
            activeCompletionId = null
            notifySequenceCompleted(id)
        }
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

    /** Speaks move -> explanation -> optional trailing turn announcement in strict order without overlap. */
    private fun speakWithFollowUp(
        primary: String,
        followUp: String,
        trailing: String?,
        completionId: Long?
    ) {
        val engine = tts
        if (!ttsReady || engine == null) {
            if (completionId != null) {
                val fallback = Runnable {
                    pendingRunnable = null
                    notifySequenceCompleted(completionId)
                }
                pendingRunnable = fallback
                mainHandler.postDelayed(fallback, 1200L)
            }
            return
        }

        activeCompletionId = completionId
        lastSpokenText = trailing ?: followUp
        lastSpokenAtMs = System.currentTimeMillis()
        try {
            val baseId = System.nanoTime()
            if (primary.isNotBlank()) {
                engine.speak(primary, TextToSpeech.QUEUE_FLUSH, null, "chess_move_$baseId")
                engine.playSilentUtterance(280L, TextToSpeech.QUEUE_ADD, "chess_gap_$baseId")
            }
            val finalUtteranceId = if (completionId != null) {
                "$SEQ_UTTERANCE_PREFIX$completionId"
            } else {
                "chess_final_$baseId"
            }
            val queueMode = if (primary.isNotBlank()) TextToSpeech.QUEUE_ADD else TextToSpeech.QUEUE_FLUSH
            val queued = if (!trailing.isNullOrBlank()) {
                engine.speak(followUp, queueMode, null, "chess_explain_$baseId")
                engine.playSilentUtterance(300L, TextToSpeech.QUEUE_ADD, "chess_turn_gap_$baseId")
                engine.speak(trailing, TextToSpeech.QUEUE_ADD, null, finalUtteranceId)
            } else {
                engine.speak(followUp, queueMode, null, finalUtteranceId)
            }
            if (queued != TextToSpeech.SUCCESS && completionId != null) {
                activeCompletionId = null
                notifySequenceCompleted(completionId)
            }
        } catch (_: Throwable) {
            if (completionId != null) {
                activeCompletionId = null
                notifySequenceCompleted(completionId)
            }
        }
    }

    private fun attachUtteranceListener(engine: TextToSpeech) {
        try {
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) {
                    handleUtteranceFinished(utteranceId)
                }

                @Deprecated("Deprecated in Android SDK")
                override fun onError(utteranceId: String?) {
                    handleUtteranceFinished(utteranceId)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    handleUtteranceFinished(utteranceId)
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    handleUtteranceFinished(utteranceId)
                }
            })
        } catch (_: Throwable) {
        }
    }

    private fun handleUtteranceFinished(utteranceId: String?) {
        if (utteranceId == null || !utteranceId.startsWith(SEQ_UTTERANCE_PREFIX)) return
        val id = utteranceId.removePrefix(SEQ_UTTERANCE_PREFIX).toLongOrNull() ?: return
        if (activeCompletionId == id) {
            activeCompletionId = null
        }
        notifySequenceCompleted(id)
    }

    private fun notifySequenceCompleted(completionId: Long) {
        mainHandler.post {
            onSpeechSequenceCompleted(completionId)
        }
    }

    private fun cancelPendingSequence() {
        pendingRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRunnable = null
    }

    fun currentActiveEnginePackage(): String? = selectedEnginePackage
    fun currentActiveVoiceName(): String? = selectedVoiceName

    private fun queryInstalledEnginesFromPackageManager(): List<TtsEngineOption> {
        return try {
            val pm = appContext.packageManager
            val intent = Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE)
            @Suppress("DEPRECATION")
            val resolved = pm.queryIntentServices(intent, 0)
            resolved.mapNotNull { info ->
                val pkg = info.serviceInfo?.packageName ?: return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
                TtsEngineOption(packageName = pkg, label = label)
            }.distinctBy { it.packageName }.sortedBy { it.label.lowercase(Locale.ROOT) }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun loadInstalledEngines(engine: TextToSpeech) {
        val fromTts = try {
            engine.engines.orEmpty().mapNotNull { info ->
                val pkg = info.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val label = info.label?.takeIf { it.isNotBlank() } ?: pkg
                TtsEngineOption(packageName = pkg, label = label)
            }
        } catch (_: Throwable) {
            emptyList()
        }

        val combined = (fromTts + queryInstalledEnginesFromPackageManager())
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase(Locale.ROOT) }

        installedEngines = combined
    }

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
        val matchingVoices = installedVoices.filter {
            voiceMatchesLanguage(it.locale?.language.orEmpty(), selectedLanguage)
        }

        // Only reuse the saved/selected voice if it actually matches the selected app language.
        val chosen = matchingVoices.firstOrNull { it.name == selectedVoiceName }
        if (chosen != null) {
            try {
                engine.voice = chosen
                hindiSupported = selectedLanguage == AppLanguage.HINDI &&
                    voiceMatchesLanguage(chosen.locale?.language.orEmpty(), AppLanguage.HINDI)
                return
            } catch (_: Throwable) {
            }
        }

        // Automatically pick a matching voice for the selected language so speech keeps working.
        val autoMatched = matchingVoices.firstOrNull()
        if (autoMatched != null) {
            try {
                engine.voice = autoMatched
                selectedVoiceName = autoMatched.name
                hindiSupported = selectedLanguage == AppLanguage.HINDI
                return
            } catch (_: Throwable) {
            }
        }

        // Engine has no named voice matching this language; set engine language cleanly.
        selectedVoiceName = null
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
    }

    private fun notifyState() {
        val countsByLocale = mutableMapOf<String, Int>()
        val filteredVoices = installedVoices.filter {
            voiceMatchesLanguage(it.locale?.language.orEmpty(), selectedLanguage)
        }
        val voiceOptions = filteredVoices.map { voice ->
            val locale = voice.locale ?: Locale.US
            val localeTitle = locale.getDisplayName(Locale.ENGLISH).ifBlank { locale.toLanguageTag() }
            val idx = (countsByLocale[localeTitle] ?: 0) + 1
            countsByLocale[localeTitle] = idx
            val supportsHi = voiceMatchesLanguage(locale.language, AppLanguage.HINDI)
            TtsVoiceOption(
                name = voice.name,
                label = "$localeTitle · Voice $idx",
                languageCode = locale.language.lowercase(Locale.ROOT),
                supportsHindi = supportsHi
            )
        }
        val activeMatchingVoice = selectedVoiceName?.takeIf { name ->
            voiceOptions.any { it.name == name }
        }
        onTtsStateChanged(
            installedEngines,
            selectedEnginePackage,
            voiceOptions,
            activeMatchingVoice,
            hindiSupported
        )
    }

    private fun shutdownCurrentTts() {
        cancelPendingSequence()
        activeCompletionId = null
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Throwable) {
        }
        tts = null
        ttsReady = false
    }

    fun release() {
        initGeneration++
        soundPlayer.release()
        shutdownCurrentTts()
    }

    companion object {
        private const val SEQ_UTTERANCE_PREFIX = "chess_seq_"

        /** True when a TTS voice's language code matches [language] (English or Hindi only). */
        fun voiceMatchesLanguage(languageCode: String, language: AppLanguage): Boolean {
            val primary = languageCode
                .trim()
                .lowercase(Locale.ROOT)
                .substringBefore('-')
                .substringBefore('_')
            return when (language) {
                AppLanguage.ENGLISH -> primary == "en" || primary == "eng"
                AppLanguage.HINDI -> primary == "hi" || primary == "hin"
            }
        }

        /** Returns only voices that support [language]. */
        fun filterVoicesForLanguage(
            voices: List<TtsVoiceOption>,
            language: AppLanguage
        ): List<TtsVoiceOption> = voices.filter { voiceMatchesLanguage(it.languageCode, language) }

        /**
         * Keeps [currentVoiceName] if it supports [language]; otherwise automatically picks
         * the first matching voice (or null if none exist for that language).
         */
        fun resolveVoiceForLanguage(
            currentVoiceName: String?,
            voices: List<TtsVoiceOption>,
            language: AppLanguage
        ): TtsVoiceOption? {
            val matching = filterVoicesForLanguage(voices, language)
            return matching.firstOrNull { it.name == currentVoiceName } ?: matching.firstOrNull()
        }
    }
}
