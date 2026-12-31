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
    val restartBackgroundMusic: Boolean = false,
    val queuedParts: List<String>? = null,
    val queueBehindCurrent: Boolean = false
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
    initialSoundChoices: Map<SoundEvent, SoundChoice?>,
    initialSoundEnabled: Map<SoundEvent, Boolean> = SoundEvent.entries.associateWith { true },
    initialSpeechRate: Float = SpeechRateConfig.DEFAULT_RATE,
    private val onTtsStateChanged: (
        engines: List<TtsEngineOption>,
        activeEnginePackage: String?,
        voices: List<TtsVoiceOption>,
        activeVoiceName: String?,
        supportsHindi: Boolean
    ) -> Unit,
    private val onSpeechSequenceCompleted: (Long) -> Unit = {},
    private val onAppSpeechDuckChanged: (Boolean) -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val soundPlayer = ChessSoundPlayer(appContext)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val speechDuckLock = Any()

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var initGeneration = 0
    private var pendingSpeech: String? = null
    private var pendingRunnable: Runnable? = null
    private var pendingSafetyRunnable: Runnable? = null
    private var pendingSoundIdleCallback: Runnable? = null
    private var pendingListeningSuccessAudio: Boolean = false
    private var dispatchGeneration: Long = 0L
    private var activeCompletionId: Long? = null
    private val liveUtterances = linkedSetOf<String>()
    private var speechDuckActive = false

    private var installedEngines: List<TtsEngineOption> = emptyList()
    private var installedVoices: List<Voice> = emptyList()
    private val engineSupportedLanguages = mutableMapOf<String, Set<AppLanguage>>()
    private var probeGeneration = 0
    private var activeProbeTts: TextToSpeech? = null
    private var probePending = false
    private var pendingProbeRunnable: Runnable? = null

    private var selectedLanguage: AppLanguage = initialLanguage
    private var selectedEnginePackage: String? = initialEnginePackage
    private var selectedVoiceName: String? = initialVoiceName
    private var hindiSupported: Boolean = false

    @Volatile
    private var speechRate: Float = SpeechRateConfig.normalize(initialSpeechRate)

    private var appliedSpeechRate: Float = Float.NaN

    @Volatile
    private var soundChoices: Map<SoundEvent, SoundChoice?> = initialSoundChoices

    @Volatile
    private var soundEnabled: Map<SoundEvent, Boolean> = initialSoundEnabled

    private var lastSpokenText: String? = null
    private var lastSpokenAtMs: Long = 0L

    init {
        soundPlayer.prewarm(initialSoundChoices)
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
                engine.setSpeechRate(speechRate)
                appliedSpeechRate = speechRate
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
                selectedEnginePackage?.let { pkg ->
                    engineSupportedLanguages[pkg] = detectSupportedLanguages(engine)
                }
                applyVoiceAndLanguage(engine)
                ttsReady = true
                notifyState()
                probeOtherInstalledEngines()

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
        val prevEngines = installedEngines
        val prevVoiceNames = installedVoices.map { it.name }
        val prevSelectedPkg = selectedEnginePackage

        val currentEngine = tts
        val pmEngines = queryInstalledEnginesFromPackageManager()
        val engineList = if (currentEngine != null && ttsReady) {
            loadInstalledEngines(currentEngine)
            installedEngines
        } else {
            installedEngines = pmEngines
            pmEngines
        }

        val installedPackages = engineList.map { it.packageName }.toSet()
        engineSupportedLanguages.keys.retainAll(installedPackages)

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
            val newVoiceNames = installedVoices.map { it.name }
            if (installedEngines == prevEngines &&
                newVoiceNames == prevVoiceNames &&
                selectedEnginePackage == prevSelectedPkg
            ) {
                return
            }
            if (currentPkg != null) {
                engineSupportedLanguages[currentPkg] = detectSupportedLanguages(currentEngine)
            }
            applyVoiceAndLanguage(currentEngine)
            notifyState()
            probeOtherInstalledEngines()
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

    /** Updates announcement language, switches away from unsupported engines, and picks a matching variant voice. */
    fun selectLanguage(language: AppLanguage): Boolean {
        selectedLanguage = language
        val currentPkg = selectedEnginePackage
        val currentSupported = currentPkg?.let { engineSupportedLanguages[it] }
        if (currentSupported != null && language !in currentSupported) {
            val fallbackEngine = filterEnginesForLanguage(buildEngineOptions(), language).firstOrNull()
            if (fallbackEngine != null && fallbackEngine.packageName != currentPkg) {
                selectedEnginePackage = fallbackEngine.packageName
                selectedVoiceName = null
                installedVoices = emptyList()
                notifyState()
                initializeEngine(fallbackEngine.packageName)
                return hindiSupported
            }
        }
        val engine = tts
        if (engine != null && ttsReady) {
            val matching = matchingVoicesFor(language)
            val current = matching.firstOrNull { it.name == selectedVoiceName }
            if (current == null) {
                selectedVoiceName = matching.firstOrNull()?.name
            }
            applyVoiceAndLanguage(engine)
        } else {
            selectedVoiceName = null
        }
        notifyState()
        return hindiSupported
    }

    /** Updates the app-only TTS speech rate without changing TalkBack or system TTS settings. */
    fun setSpeechRate(rate: Float) {
        speechRate = SpeechRateConfig.normalize(rate)
        val engine = tts
        if (engine != null && ttsReady) {
            try {
                engine.setSpeechRate(speechRate)
                appliedSpeechRate = speechRate
            } catch (_: Throwable) {
            }
        }
    }

    private fun applySpeechRateIfChanged(engine: TextToSpeech) {
        if (speechRate != appliedSpeechRate) {
            engine.setSpeechRate(speechRate)
            appliedSpeechRate = speechRate
        }
    }

    fun currentSpeechRate(): Float = speechRate

    /** Speaks a short sample using the currently selected engine, voice, language, and app speech rate. */
    fun playSample() {
        val sample = ChessStrings.voiceSample(selectedLanguage, hindiSupported)
        speak(sample, forceRepeat = true)
    }

    fun updateSoundChoices(choices: Map<SoundEvent, SoundChoice?>) {
        soundChoices = choices
        soundPlayer.prewarm(choices)
    }

    fun updateSoundEnabled(enabledStates: Map<SoundEvent, Boolean>) {
        soundEnabled = enabledStates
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
        val rawSpeechParts = event.queuedParts
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.takeIf { it.isNotEmpty() }
            ?: buildList {
                event.speech.trim().takeIf { it.isNotEmpty() }?.let(::add)
                event.followUpSpeech?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
                event.trailingSpeech?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
            }
        val completionId = event.completionId

        if (event.queueBehindCurrent && !event.stopOnly && event.cue == null && completionId == null) {
            if (rawSpeechParts.isNotEmpty()) {
                appendPartsInOrder(rawSpeechParts)
            }
            return
        }

        cancelPendingSequence()
        val generation = ++dispatchGeneration
        if (event.stopOnly) {
            pendingListeningSuccessAudio = false
            stopSpeech()
            return
        }
        val effectiveCue = when (val cue = event.cue) {
            is SoundCue.Event -> if (soundEnabled[cue.event] != false) cue else null
            else -> cue
        }
        val onSoundStarted = java.util.concurrent.atomic.AtomicReference<(() -> Unit)?>(null)
        val queuedSound = if (effectiveCue != null) {
            soundPlayer.playCue(effectiveCue, soundChoices, soundEnabled) {
                if (dispatchGeneration == generation) {
                    onSoundStarted.get()?.invoke()
                }
            }
        } else {
            false
        }

        val speechParts = rawSpeechParts

        // Listening-success is emitted with empty speech right before the move/undo/promotion event;
        // mark it so the upcoming announcement waits for BOTH Listening success and the move sound.
        if (speechParts.isEmpty() && effectiveCue == SoundCue.Event(SoundEvent.LISTENING_SUCCESS) && queuedSound) {
            pendingListeningSuccessAudio = true
            if (completionId != null) {
                notifySequenceCompleted(completionId)
            }
            return
        }

        val awaitQueuedSound = pendingListeningSuccessAudio
        pendingListeningSuccessAudio = false

        if (awaitQueuedSound) {
            if (speechParts.isEmpty()) {
                if (completionId != null) {
                    notifySequenceCompleted(completionId)
                }
                return
            }
            val startSpeech = {
                if (dispatchGeneration == generation) {
                    if (completionId != null || speechParts.size > 1) {
                        speakPartsInOrder(parts = speechParts, completionId = completionId)
                    } else {
                        speak(speechParts.first(), forceRepeat = event.forceRepeat)
                    }
                }
            }
            pendingSoundIdleCallback = soundPlayer.runWhenQueueIdle {
                pendingSoundIdleCallback = null
                startSpeech()
            }
            return
        }

        if (completionId != null || speechParts.size > 1) {
            if (speechParts.isEmpty()) {
                if (completionId != null) {
                    notifySequenceCompleted(completionId)
                }
                return
            }
            // Wait briefly for the short move sound to finish, then speak only the enabled parts
            // in strict order and fire completionId when the LAST actually spoken part finishes.
            if (queuedSound) {
                var started = false
                lateinit var afterSoundRunnable: Runnable
                lateinit var safetyRunnable: Runnable
                val runSpeechOnce = {
                    if (!started && dispatchGeneration == generation) {
                        started = true
                        mainHandler.removeCallbacks(afterSoundRunnable)
                        mainHandler.removeCallbacks(safetyRunnable)
                        pendingRunnable = null
                        pendingSafetyRunnable = null
                        speakPartsInOrder(parts = speechParts, completionId = completionId)
                    }
                }
                afterSoundRunnable = Runnable { runSpeechOnce() }
                safetyRunnable = Runnable { runSpeechOnce() }
                pendingRunnable = afterSoundRunnable
                pendingSafetyRunnable = safetyRunnable
                onSoundStarted.set {
                    if (!started && dispatchGeneration == generation) {
                        mainHandler.postDelayed(afterSoundRunnable, 380L)
                    }
                }
                mainHandler.postDelayed(safetyRunnable, 900L)
            } else {
                val delayAfterSoundMs = if (effectiveCue != null) 380L else 0L
                val runnable = Runnable {
                    pendingRunnable = null
                    speakPartsInOrder(parts = speechParts, completionId = completionId)
                }
                pendingRunnable = runnable
                if (delayAfterSoundMs > 0L) {
                    mainHandler.postDelayed(runnable, delayAfterSoundMs)
                } else {
                    runnable.run()
                }
            }
            return
        }

        if (speechParts.size == 1) {
            speak(speechParts.first(), forceRepeat = event.forceRepeat)
        }
    }

    fun stopSpeech() {
        cancelPendingSequence()
        try {
            tts?.stop()
        } catch (_: Throwable) {
        }
        clearLiveUtterancesAndRestoreDuck()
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
            val engine = tts
            if (ttsReady && engine != null) {
                applySpeechRateIfChanged(engine)
                val utteranceId = "chess_${System.nanoTime()}"
                replaceQueuedUtterances(listOf(utteranceId))
                val res = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                if (res != TextToSpeech.SUCCESS) {
                    handleSpeechUtteranceEnded(utteranceId)
                }
            } else {
                pendingSpeech = text
            }
        } catch (_: Throwable) {
            clearLiveUtterancesAndRestoreDuck()
        }
    }

    /** Speaks all enabled speech parts in strict order and attaches [completionId] to the last part. */
    private fun speakPartsInOrder(
        parts: List<String>,
        completionId: Long?
    ) {
        if (parts.isEmpty()) {
            if (completionId != null) {
                notifySequenceCompleted(completionId)
            }
            return
        }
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
        lastSpokenText = parts.last()
        lastSpokenAtMs = System.currentTimeMillis()
        try {
            applySpeechRateIfChanged(engine)
            val baseId = System.nanoTime()
            val queuedIds = mutableListOf<String>()
            parts.forEachIndexed { idx, _ ->
                if (idx > 0) {
                    queuedIds.add("chess_gap_${baseId}_$idx")
                }
                val isLast = idx == parts.lastIndex
                val utteranceId = if (isLast && completionId != null) {
                    "$SEQ_UTTERANCE_PREFIX$completionId"
                } else {
                    "chess_part_${baseId}_$idx"
                }
                queuedIds.add(utteranceId)
            }
            replaceQueuedUtterances(queuedIds)

            var lastQueueResult = TextToSpeech.SUCCESS
            parts.forEachIndexed { idx, part ->
                val isFirst = idx == 0
                val isLast = idx == parts.lastIndex
                if (!isFirst) {
                    val gapId = "chess_gap_${baseId}_$idx"
                    val gapRes = engine.playSilentUtterance(280L, TextToSpeech.QUEUE_ADD, gapId)
                    if (gapRes != TextToSpeech.SUCCESS) {
                        handleSpeechUtteranceEnded(gapId)
                    }
                }
                val queueMode = if (isFirst) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                val utteranceId = if (isLast && completionId != null) {
                    "$SEQ_UTTERANCE_PREFIX$completionId"
                } else {
                    "chess_part_${baseId}_$idx"
                }
                lastQueueResult = engine.speak(part, queueMode, null, utteranceId)
                if (lastQueueResult != TextToSpeech.SUCCESS) {
                    handleSpeechUtteranceEnded(utteranceId)
                }
            }
            if (lastQueueResult != TextToSpeech.SUCCESS && completionId != null) {
                activeCompletionId = null
                notifySequenceCompleted(completionId)
            }
        } catch (_: Throwable) {
            clearLiveUtterancesAndRestoreDuck()
            if (completionId != null) {
                activeCompletionId = null
                notifySequenceCompleted(completionId)
            }
        }
    }

    private fun attachUtteranceListener(engine: TextToSpeech) {
        try {
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    handleSpeechUtteranceStarted(utteranceId)
                }

                override fun onDone(utteranceId: String?) {
                    handleSpeechUtteranceEnded(utteranceId)
                    handleUtteranceFinished(utteranceId)
                }

                @Deprecated("Deprecated in Android SDK")
                override fun onError(utteranceId: String?) {
                    handleSpeechUtteranceEnded(utteranceId)
                    handleUtteranceFinished(utteranceId)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    handleSpeechUtteranceEnded(utteranceId)
                    handleUtteranceFinished(utteranceId)
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    handleSpeechUtteranceEnded(utteranceId)
                    handleUtteranceFinished(utteranceId)
                }
            })
        } catch (_: Throwable) {
        }
    }

    internal fun replaceQueuedUtterances(utteranceIds: List<String>) {
        synchronized(speechDuckLock) {
            liveUtterances.clear()
            liveUtterances.addAll(utteranceIds)
        }
    }

    /** Queues speech parts behind any currently active utterance without cutting it off. */
    private fun appendPartsInOrder(parts: List<String>) {
        if (parts.isEmpty()) return
        val engine = tts
        if (!ttsReady || engine == null) {
            val combined = parts.joinToString(" ")
            pendingSpeech = pendingSpeech?.takeIf { it.isNotBlank() }?.let { "$it $combined" } ?: combined
            return
        }
        lastSpokenText = parts.last()
        lastSpokenAtMs = System.currentTimeMillis()
        try {
            applySpeechRateIfChanged(engine)
            val baseId = System.nanoTime()
            val hadLiveSpeech: Boolean
            val newIds = mutableListOf<String>()
            synchronized(speechDuckLock) {
                hadLiveSpeech = liveUtterances.isNotEmpty()
                parts.forEachIndexed { idx, _ ->
                    if (hadLiveSpeech || idx > 0) {
                        newIds.add("chess_qgap_${baseId}_$idx")
                    }
                    newIds.add("chess_qpart_${baseId}_$idx")
                }
                liveUtterances.addAll(newIds)
            }
            parts.forEachIndexed { idx, part ->
                if (hadLiveSpeech || idx > 0) {
                    val gapId = "chess_qgap_${baseId}_$idx"
                    val gapRes = engine.playSilentUtterance(280L, TextToSpeech.QUEUE_ADD, gapId)
                    if (gapRes != TextToSpeech.SUCCESS) {
                        handleSpeechUtteranceEnded(gapId)
                    }
                }
                val utteranceId = "chess_qpart_${baseId}_$idx"
                val res = engine.speak(part, TextToSpeech.QUEUE_ADD, null, utteranceId)
                if (res != TextToSpeech.SUCCESS) {
                    handleSpeechUtteranceEnded(utteranceId)
                }
            }
        } catch (_: Throwable) {
            // Leave existing utterances intact on transient errors.
        }
    }

    internal fun handleSpeechUtteranceStarted(utteranceId: String?) {
        val shouldNotifyDuck: Boolean
        synchronized(speechDuckLock) {
            val id = utteranceId?.takeIf { it.isNotBlank() } ?: "__unnamed__"
            liveUtterances.add(id)
            shouldNotifyDuck = !speechDuckActive
            speechDuckActive = true
        }
        if (shouldNotifyDuck) {
            onAppSpeechDuckChanged(true)
        }
    }

    internal fun handleSpeechUtteranceEnded(utteranceId: String?) {
        val shouldRestore: Boolean
        val scheduleProbe: Boolean
        synchronized(speechDuckLock) {
            val id = utteranceId?.takeIf { it.isNotBlank() } ?: "__unnamed__"
            liveUtterances.remove(id)
            shouldRestore = speechDuckActive && liveUtterances.isEmpty()
            if (shouldRestore) {
                speechDuckActive = false
            }
            scheduleProbe = liveUtterances.isEmpty() && probePending
            if (scheduleProbe) {
                probePending = false
            }
        }
        if (shouldRestore) {
            onAppSpeechDuckChanged(false)
        }
        if (scheduleProbe) {
            pendingProbeRunnable?.let { mainHandler.removeCallbacks(it) }
            val runnable = Runnable {
                pendingProbeRunnable = null
                probeOtherInstalledEngines()
            }
            pendingProbeRunnable = runnable
            mainHandler.postDelayed(runnable, 2_000L)
        }
    }

    private fun clearLiveUtterancesAndRestoreDuck() {
        synchronized(speechDuckLock) {
            liveUtterances.clear()
            speechDuckActive = false
        }
        onAppSpeechDuckChanged(false)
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
        dispatchGeneration++
        pendingRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRunnable = null
        pendingSafetyRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingSafetyRunnable = null
        pendingSoundIdleCallback?.let { soundPlayer.cancelIdleCallback(it) }
        pendingSoundIdleCallback = null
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
                val label = info.loadLabel(pm).toString().takeIf { it.isNotBlank() } ?: pkg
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

        installedVoices = raw.sortedWith(
            compareBy<Voice>(
                {
                    when (canonicalLocaleTag(it.locale)) {
                        "en-US" -> 0
                        "en-GB" -> 1
                        "en-IN" -> 2
                        "hi-IN", "hi" -> 3
                        else -> 4
                    }
                },
                { if (it.isNetworkConnectionRequired) 1 else 0 },
                { it.locale?.displayName.orEmpty() },
                { it.name }
            )
        )
    }

    private fun matchingVoicesFor(language: AppLanguage): List<Voice> {
        val matching = installedVoices.filter { voiceMatchesLocale(it.locale, language) }
        val offline = matching.filter { !it.isNetworkConnectionRequired }
        return if (offline.isNotEmpty()) offline else matching
    }

    private fun detectSupportedLanguages(engine: TextToSpeech): Set<AppLanguage> {
        val voices = try {
            engine.voices?.toList().orEmpty()
        } catch (_: Throwable) {
            emptyList()
        }
        val supported = mutableSetOf<AppLanguage>()
        for (lang in AppLanguage.entries) {
            val hasMatchingVoice = voices.any { voiceMatchesLocale(it.locale, lang) }
            if (hasMatchingVoice) {
                supported.add(lang)
            } else if (voices.isEmpty()) {
                val availability = try {
                    engine.isLanguageAvailable(lang.toLocale())
                } catch (_: Throwable) {
                    TextToSpeech.LANG_NOT_SUPPORTED
                }
                val isSupported = if (lang == AppLanguage.HINDI) {
                    availability >= TextToSpeech.LANG_AVAILABLE
                } else {
                    availability >= TextToSpeech.LANG_COUNTRY_AVAILABLE
                }
                if (isSupported) {
                    supported.add(lang)
                }
            }
        }
        return supported
    }

    private fun probeOtherInstalledEngines() {
        val isSpeaking = synchronized(speechDuckLock) { liveUtterances.isNotEmpty() }
        if (isSpeaking || !soundPlayer.isIdle) {
            synchronized(speechDuckLock) {
                probePending = true
            }
            return
        }
        synchronized(speechDuckLock) {
            probePending = false
        }
        val pending = installedEngines
            .map { it.packageName }
            .filter { it !in engineSupportedLanguages }
        if (pending.isEmpty()) return
        val generation = ++probeGeneration
        shutdownProbeTts()
        probeNextEngine(pending, 0, generation)
    }

    private fun probeNextEngine(packages: List<String>, index: Int, generation: Int) {
        if (generation != probeGeneration || index >= packages.size) return
        val pkg = packages[index]
        if (pkg in engineSupportedLanguages) {
            probeNextEngine(packages, index + 1, generation)
            return
        }
        var probeInstance: TextToSpeech? = null
        val listener = TextToSpeech.OnInitListener { status ->
            mainHandler.post {
                if (generation != probeGeneration) {
                    try {
                        probeInstance?.shutdown()
                    } catch (_: Throwable) {
                    }
                    return@post
                }
                val supported = if (status == TextToSpeech.SUCCESS && probeInstance != null) {
                    detectSupportedLanguages(probeInstance!!)
                } else {
                    emptySet()
                }
                engineSupportedLanguages[pkg] = supported
                try {
                    probeInstance?.shutdown()
                } catch (_: Throwable) {
                }
                if (activeProbeTts === probeInstance) {
                    activeProbeTts = null
                }
                notifyState()
                probeNextEngine(packages, index + 1, generation)
            }
        }
        try {
            probeInstance = TextToSpeech(appContext, listener, pkg)
            activeProbeTts = probeInstance
        } catch (_: Throwable) {
            engineSupportedLanguages[pkg] = emptySet()
            notifyState()
            probeNextEngine(packages, index + 1, generation)
        }
    }

    private fun shutdownProbeTts() {
        try {
            activeProbeTts?.shutdown()
        } catch (_: Throwable) {
        }
        activeProbeTts = null
    }

    private fun buildEngineOptions(): List<TtsEngineOption> = installedEngines.map { option ->
        val probed = engineSupportedLanguages[option.packageName]
        if (probed != null) option.copy(supportedLanguages = probed) else option
    }

    private fun applyVoiceAndLanguage(engine: TextToSpeech) {
        try {
            applyVoiceAndLanguageInternal(engine)
        } finally {
            // Re-apply the app's saved speech rate after every language/voice switch.
            try {
                engine.setSpeechRate(speechRate)
                appliedSpeechRate = speechRate
            } catch (_: Throwable) {
            }
        }
    }

    private fun applyVoiceAndLanguageInternal(engine: TextToSpeech) {
        val matchingVoices = matchingVoicesFor(selectedLanguage)

        // Only reuse the saved/selected voice if it matches the exact chosen language variant.
        val chosen = matchingVoices.firstOrNull { it.name == selectedVoiceName }
        if (chosen != null) {
            try {
                engine.voice = chosen
                hindiSupported = selectedLanguage == AppLanguage.HINDI &&
                    voiceMatchesLocale(chosen.locale, AppLanguage.HINDI)
                return
            } catch (_: Throwable) {
            }
        }

        // Automatically pick a matching voice for the selected variant so speech keeps working.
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

        // Engine has no named voice matching this variant; set engine language cleanly.
        selectedVoiceName = null
        val targetLocale = selectedLanguage.toLocale()
        val res = engine.setLanguage(targetLocale)
        if (selectedLanguage == AppLanguage.HINDI) {
            hindiSupported = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
            if (!hindiSupported) {
                engine.setLanguage(Locale.US)
            }
        } else {
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
            }
            hindiSupported = false
        }
    }

    private fun notifyState() {
        val filteredEngines = filterEnginesForLanguage(buildEngineOptions(), selectedLanguage)
        val countsByLocale = mutableMapOf<String, Int>()
        val filteredVoices = matchingVoicesFor(selectedLanguage)
        val voiceOptions = filteredVoices.map { voice ->
            val locale = voice.locale ?: selectedLanguage.toLocale()
            val localeTitle = locale.getDisplayName(Locale.ENGLISH).ifBlank { locale.toLanguageTag() }
            val idx = (countsByLocale[localeTitle] ?: 0) + 1
            countsByLocale[localeTitle] = idx
            val tag = canonicalLocaleTag(locale)
            val supportsHi = voiceMatchesLanguage(tag, AppLanguage.HINDI)
            TtsVoiceOption(
                name = voice.name,
                label = "$localeTitle · Voice $idx",
                languageCode = tag,
                supportsHindi = supportsHi
            )
        }
        val activeEngine = selectedEnginePackage?.takeIf { pkg ->
            filteredEngines.any { it.packageName == pkg }
        }
        val activeMatchingVoice = selectedVoiceName?.takeIf { name ->
            voiceOptions.any { it.name == name }
        }
        onTtsStateChanged(
            filteredEngines,
            activeEngine,
            voiceOptions,
            activeMatchingVoice,
            hindiSupported
        )
    }

    private fun shutdownCurrentTts() {
        cancelPendingSequence()
        activeCompletionId = null
        clearLiveUtterancesAndRestoreDuck()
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
        probeGeneration++
        pendingProbeRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingProbeRunnable = null
        probePending = false
        shutdownProbeTts()
        soundPlayer.release()
        shutdownCurrentTts()
    }

    companion object {
        private const val SEQ_UTTERANCE_PREFIX = "chess_seq_"

        /** Normalizes an Android Locale (including 3-letter ISO codes) to a canonical tag such as en-US, en-GB, en-IN, hi-IN. */
        fun canonicalLocaleTag(locale: Locale?): String {
            if (locale == null) return ""
            val rawLang = locale.language.trim().lowercase(Locale.ROOT)
            val lang = when (rawLang) {
                "eng" -> "en"
                "hin" -> "hi"
                else -> rawLang
            }
            val rawCountry = locale.country.trim().uppercase(Locale.ROOT)
            val country = when (rawCountry) {
                "USA" -> "US"
                "GBR", "UK" -> "GB"
                "IND" -> "IN"
                else -> rawCountry
            }
            if (lang.isBlank()) return ""
            return if (country.isNotBlank()) "$lang-$country" else lang
        }

        private fun parseLanguageAndRegion(code: String): Pair<String, String> {
            val tokens = code
                .trim()
                .lowercase(Locale.ROOT)
                .split('-', '_')
                .filter { it.isNotBlank() }
            if (tokens.isEmpty()) return "" to ""
            val lang = when (tokens[0]) {
                "eng" -> "en"
                "hin" -> "hi"
                else -> tokens[0]
            }
            // Skip 4-letter script subtags (e.g. "latn", "deva") to locate the country/region subtag.
            val regionToken = tokens.drop(1).firstOrNull { it.length == 2 || it.length == 3 } ?: ""
            val region = when (regionToken) {
                "usa" -> "us"
                "gbr", "uk" -> "gb"
                "ind" -> "in"
                else -> regionToken
            }
            return lang to region
        }

        /** True when [locale] matches the exact variant in [language] (US, UK, India, or Hindi). */
        fun voiceMatchesLocale(locale: Locale?, language: AppLanguage): Boolean =
            voiceMatchesLanguage(canonicalLocaleTag(locale), language)

        /**
         * True when a TTS voice's locale tag matches [language] strictly:
         * - English US matches en-US only (rejects en-GB, en-IN, en-AU, en-CA, bare en).
         * - English UK matches en-GB only.
         * - English India matches en-IN only.
         * - Hindi matches hi or hi-IN.
         */
        fun voiceMatchesLanguage(languageCode: String, language: AppLanguage): Boolean {
            val (lang, region) = parseLanguageAndRegion(languageCode)
            return when (language) {
                AppLanguage.ENGLISH_US -> lang == "en" && region == "us"
                AppLanguage.ENGLISH_UK -> lang == "en" && region == "gb"
                AppLanguage.ENGLISH_INDIA -> lang == "en" && region == "in"
                AppLanguage.HINDI -> lang == "hi"
            }
        }

        /** Returns only voices that match the exact variant in [language]. */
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

        /** Returns only TTS engines that can speak the chosen [language] variant. */
        fun filterEnginesForLanguage(
            engines: List<TtsEngineOption>,
            language: AppLanguage
        ): List<TtsEngineOption> = engines.filter { language in it.supportedLanguages }

        /**
         * Keeps [currentEnginePackage] if it supports [language]; otherwise picks the first
         * supporting engine (or null if none exist).
         */
        fun resolveEngineForLanguage(
            currentEnginePackage: String?,
            engines: List<TtsEngineOption>,
            language: AppLanguage
        ): TtsEngineOption? {
            val matching = filterEnginesForLanguage(engines, language)
            return matching.firstOrNull { it.packageName == currentEnginePackage } ?: matching.firstOrNull()
        }
    }
}
