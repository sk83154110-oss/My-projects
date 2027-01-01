package com.accessible.chess

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val viewModel: ChessViewModel by viewModels()
    private lateinit var settingsStorage: SettingsStorage
    private lateinit var audioController: ChessAudioController
    private lateinit var backgroundMusicPlayer: BackgroundMusicPlayer
    private lateinit var voiceModelManager: VoiceModelManager
    private lateinit var voiceMoveRecognizer: VoiceMoveRecognizer
    private lateinit var maiaModelStore: MaiaModelStore
    private lateinit var leelaNetworkStore: LeelaNetworkStore

    private var receiversRegistered = false

    // Automatically refreshes installed TTS engines and voices when packages or voice packs change.
    private val ttsChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (::audioController.isInitialized) {
                audioController.refreshEnginesAndVoices()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        settingsStorage = SettingsStorage(this)
        val savedLanguage = settingsStorage.loadLanguage()
        val savedPlayerName = settingsStorage.loadPlayerName().orEmpty()
        val savedPlayerRating = settingsStorage.loadPlayerRating()
        val savedGamesPlayed = settingsStorage.loadGamesPlayed()
        val savedGamesWon = settingsStorage.loadGamesWon()
        val savedGamesDrawn = settingsStorage.loadGamesDrawn()
        val savedEngine = settingsStorage.loadEnginePackage()
        val savedVoice = settingsStorage.loadVoiceName()
        val savedSounds = settingsStorage.loadSoundChoices()
        val savedSoundEnabled = settingsStorage.loadSoundEnabledStates()
        val savedCustomSounds = settingsStorage.loadCustomSounds()
        val savedMoveExplanation = settingsStorage.loadMoveExplanationEnabled()
        val savedMoveAndExplanation = settingsStorage.loadMoveAndExplanationEnabled()
        val savedTurnAnnouncement = settingsStorage.loadTurnAnnouncementEnabled()
        val savedListeningAnnouncement = settingsStorage.loadListeningAnnouncementEnabled()
        val savedRecognisedMoveAnnouncement = settingsStorage.loadRecognisedMoveAnnouncementEnabled()
        val savedQuestionAnnouncement = settingsStorage.loadQuestionAnnouncementEnabled()
        val savedOptionsAnnouncement = settingsStorage.loadOptionsAnnouncementEnabled()
        val savedSpeechRate = settingsStorage.loadSpeechRate()
        val savedBgMusicTracks = settingsStorage.loadBackgroundMusicTracks()
        val savedBgMusicEnabled = settingsStorage.loadBackgroundMusicEnabled()
        val savedBgMusicVolume = settingsStorage.loadBackgroundMusicVolume()
        val savedBgMusicTrackId = settingsStorage.loadBackgroundMusicTrackId()
        val savedBgMusicDucking = settingsStorage.loadBackgroundMusicDucking()
        val savedDefaultEngine = settingsStorage.loadDefaultEngineChoice()
        val savedSeparateEngines = settingsStorage.loadSeparateEnginesEnabled()
        val savedWhiteEngine = settingsStorage.loadWhiteEngineChoice()
        val savedBlackEngine = settingsStorage.loadBlackEngineChoice()
        val savedVsComputerStockfishRating = settingsStorage.loadVsComputerStockfishRating()
        val savedWhiteStockfishRating = settingsStorage.loadWhiteStockfishRating()
        val savedBlackStockfishRating = settingsStorage.loadBlackStockfishRating()
        val savedVsComputerMaiaRating = settingsStorage.loadVsComputerMaiaRating()
        val savedWhiteMaiaRating = settingsStorage.loadWhiteMaiaRating()
        val savedBlackMaiaRating = settingsStorage.loadBlackMaiaRating()
        val savedVsComputerLeelaLevel = settingsStorage.loadVsComputerLeelaLevel()
        val savedWhiteLeelaLevel = settingsStorage.loadWhiteLeelaLevel()
        val savedBlackLeelaLevel = settingsStorage.loadBlackLeelaLevel()
        val savedDemoWhiteLevel = settingsStorage.loadDemoWhiteLevel()
        val savedDemoBlackLevel = settingsStorage.loadDemoBlackLevel()
        val savedVoiceInputLanguage = settingsStorage.loadVoiceInputLanguage()
        val hasMicPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        EngineLearning.init(applicationContext)
        StockfishEngine.init(applicationContext)
        MaiaEngine.init(applicationContext)
        LeelaEngine.init(applicationContext)
        voiceModelManager = VoiceModelManager(applicationContext)
        voiceMoveRecognizer = VoiceMoveRecognizer(applicationContext, voiceModelManager)
        maiaModelStore = MaiaModelStore(applicationContext)
        leelaNetworkStore = LeelaNetworkStore(applicationContext)
        val downloadedVoicePacks = voiceModelManager.downloadedLanguages()
        val downloadedMaiaModels = maiaModelStore.installedModels()
        val savedMaiaActiveModelId = settingsStorage.loadMaiaActiveModelId()
        val savedLeelaActiveNetworkId = settingsStorage.loadLeelaActiveNetworkId()
        val downloadedLeelaNetworks = leelaNetworkStore.installedNetworks()
        val leelaNetworkInstalled = LeelaNetwork.fromId(savedLeelaActiveNetworkId) in downloadedLeelaNetworks

        viewModel.applyInitialSettings(
            language = savedLanguage,
            playerName = savedPlayerName,
            playerRating = savedPlayerRating,
            gamesPlayed = savedGamesPlayed,
            gamesWon = savedGamesWon,
            gamesDrawn = savedGamesDrawn,
            enginePackage = savedEngine,
            voiceName = savedVoice,
            soundChoices = savedSounds,
            soundEnabled = savedSoundEnabled,
            customSounds = savedCustomSounds,
            moveExplanationEnabled = savedMoveExplanation,
            moveAndExplanationEnabled = savedMoveAndExplanation,
            turnAnnouncementEnabled = savedTurnAnnouncement,
            listeningAnnouncementEnabled = savedListeningAnnouncement,
            recognisedMoveAnnouncementEnabled = savedRecognisedMoveAnnouncement,
            questionAnnouncementEnabled = savedQuestionAnnouncement,
            optionsAnnouncementEnabled = savedOptionsAnnouncement,
            speechRate = savedSpeechRate,
            bgMusicTracks = savedBgMusicTracks,
            bgMusicEnabled = savedBgMusicEnabled,
            bgMusicVolume = savedBgMusicVolume,
            bgMusicSelectedTrackId = savedBgMusicTrackId,
            bgMusicDuckingEnabled = savedBgMusicDucking,
            defaultEngine = savedDefaultEngine,
            separateEnginesEnabled = savedSeparateEngines,
            whiteEngineChoice = savedWhiteEngine,
            blackEngineChoice = savedBlackEngine,
            vsComputerStockfishRating = savedVsComputerStockfishRating,
            whiteStockfishRating = savedWhiteStockfishRating,
            blackStockfishRating = savedBlackStockfishRating,
            vsComputerMaiaRating = savedVsComputerMaiaRating,
            whiteMaiaRating = savedWhiteMaiaRating,
            blackMaiaRating = savedBlackMaiaRating,
            vsComputerLeelaLevel = savedVsComputerLeelaLevel,
            whiteLeelaLevel = savedWhiteLeelaLevel,
            blackLeelaLevel = savedBlackLeelaLevel,
            demoWhiteLevel = savedDemoWhiteLevel,
            demoBlackLevel = savedDemoBlackLevel,
            voiceInputLanguage = savedVoiceInputLanguage,
            hasMicPermission = hasMicPermission,
            downloadedVoicePacks = downloadedVoicePacks,
            maiaActiveModelId = savedMaiaActiveModelId,
            downloadedMaiaModels = downloadedMaiaModels,
            leelaActiveNetworkId = savedLeelaActiveNetworkId,
            downloadedLeelaNetworks = downloadedLeelaNetworks,
            leelaNetworkInstalled = leelaNetworkInstalled,
            settingsStorage = settingsStorage
        )
        if (savedVoiceInputLanguage in downloadedVoicePacks) {
            lifecycleScope.launch {
                voiceMoveRecognizer.preload(savedVoiceInputLanguage)
            }
        }

        backgroundMusicPlayer = BackgroundMusicPlayer(this)
        val initialBgState = viewModel.uiState.value
        backgroundMusicPlayer.setDuckingEnabled(initialBgState.bgMusicDuckingEnabled)
        backgroundMusicPlayer.applySavedState(
            enabled = initialBgState.bgMusicEnabled,
            trackUri = initialBgState.savedBgMusicTrack?.uri,
            volume = initialBgState.bgMusicVolume
        )

        audioController = ChessAudioController(
            context = this,
            initialLanguage = savedLanguage,
            initialEnginePackage = savedEngine,
            initialVoiceName = savedVoice,
            initialSoundChoices = savedSounds,
            initialSoundEnabled = savedSoundEnabled,
            initialSpeechRate = savedSpeechRate,
            onTtsStateChanged = { engines, activeEngine, voices, activeVoice, supportsHindi ->
                runOnUiThread {
                    viewModel.updateTtsState(
                        engines = engines,
                        activeEnginePackage = activeEngine,
                        voices = voices,
                        activeVoiceName = activeVoice,
                        supportsHindi = supportsHindi
                    )
                }
            },
            onSpeechSequenceCompleted = { completionId ->
                runOnUiThread {
                    viewModel.onSpeechSequenceCompleted(completionId)
                }
            },
            onAppSpeechDuckChanged = { active ->
                backgroundMusicPlayer.setAppSpeechDucked(active)
            }
        )

        registerTtsChangeReceivers()
        // Non-blocking background check for a newer release version on app launch.
        viewModel.checkForUpdatesOnLaunch(installedVersionCode())

        setContent {
            MaterialTheme(colorScheme = AccessibleChessColorScheme) {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                var pendingFilePickerEvent by remember { mutableStateOf<SoundEvent?>(null) }

                // Zero-permission Android system document picker (ACTION_OPEN_DOCUMENT).
                // Grants persistent read access only for the single audio file chosen by the user.
                val audioFilePicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri: Uri? ->
                    val event = pendingFilePickerEvent
                    pendingFilePickerEvent = null
                    if (uri != null && event != null) {
                        try {
                            contentResolver.takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        } catch (_: Throwable) {
                        }
                        val displayName = resolveAudioDisplayName(uri)
                        val (_, updatedList) = viewModel.addCustomSound(
                            event = event,
                            uri = uri.toString(),
                            displayName = displayName
                        )
                        settingsStorage.saveCustomSoundsForEvent(event, updatedList)
                    }
                    // If the user cancels (uri == null), keep the current sound unchanged.
                }

                // Zero-permission Android system document picker for background music tracks.
                val bgMusicFilePicker = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri: Uri? ->
                    if (uri != null) {
                        try {
                            contentResolver.takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        } catch (_: Throwable) {
                        }
                        val displayName = resolveAudioDisplayName(uri)
                        val (_, updatedTracks) = viewModel.addBackgroundMusicTrack(
                            uri = uri.toString(),
                            displayName = displayName
                        )
                        settingsStorage.saveBackgroundMusicTracks(updatedTracks)
                    }
                }

                val micPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted: Boolean ->
                    viewModel.onVoicePermissionResult(granted)
                }

                // Dispatch game speech and sound cues once per event, and restart background music on new game.
                LaunchedEffect(viewModel) {
                    viewModel.audioEvents.collect { event ->
                        if (event.restartBackgroundMusic) {
                            val current = viewModel.uiState.value
                            if (current.bgMusicEnabled) {
                                current.savedBgMusicTrack?.let { track ->
                                    backgroundMusicPlayer.restartFromBeginning(track.uri, current.bgMusicVolume)
                                }
                            }
                        }
                        audioController.dispatch(event)
                    }
                }

                LaunchedEffect(viewModel) {
                    viewModel.voicePermissionRequests.collect {
                        try {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        } catch (_: Throwable) {
                            viewModel.onVoicePermissionResult(false)
                        }
                    }
                }

                LaunchedEffect(viewModel) {
                    viewModel.voiceListenRequests.collect { request ->
                        backgroundMusicPlayer.setAppSpeechDucked(true)
                        val outcome = try {
                            voiceMoveRecognizer.listen(request.language, request.grammarJson)
                        } finally {
                            backgroundMusicPlayer.setAppSpeechDucked(false)
                        }
                        when (outcome) {
                            is VoiceListenOutcome.Success -> viewModel.onVoiceRecognitionResult(outcome.tokens)
                            is VoiceListenOutcome.Failure -> viewModel.onVoiceRecognitionError(outcome.error)
                        }
                    }
                }

                AccessibleChessApp(
                    uiState = uiState,
                    onStartTwoPlayers = viewModel::startTwoPlayerGame,
                    onSavePlayerName = { name ->
                        settingsStorage.savePlayerName(name)
                        viewModel.savePlayerName(name)
                    },
                    onResetPlayerName = {
                        settingsStorage.savePlayerName(null)
                        viewModel.resetPlayerName()
                    },
                    onResetPlayerRating = viewModel::resetPlayerRating,
                    onOpenVsComputerSetup = viewModel::openVsComputerSetup,
                    onOpenDemoSetup = viewModel::openDemoSetup,
                    onStartPuzzles = { viewModel.startRandomPuzzleSession() },
                    onOpenSettings = {
                        audioController.refreshEnginesAndVoices()
                        viewModel.openSettings()
                    },
                    onSelectSetupColor = viewModel::selectSetupColor,
                    onSelectSetupDifficulty = viewModel::selectSetupDifficulty,
                    onConfirmStartVsComputer = {
                        val opponentEngine = viewModel.uiState.value.effectiveVsComputerEngine(
                            viewModel.uiState.value.setupHumanColor
                        )
                        if (opponentEngine == EngineChoice.LEELA) {
                            startLeelaNetworkDownloadIfNeeded()
                        }
                        viewModel.confirmStartVsComputer()
                    },
                    onSelectDemoSide = viewModel::selectSetupDemoSide,
                    onSelectDemoWhiteLevel = { level ->
                        settingsStorage.saveDemoWhiteLevel(level)
                        viewModel.selectSetupWhiteDemoLevel(level)
                    },
                    onSelectDemoBlackLevel = { level ->
                        settingsStorage.saveDemoBlackLevel(level)
                        viewModel.selectSetupBlackDemoLevel(level)
                    },
                    onConfirmStartDemo = {
                        val state = viewModel.uiState.value
                        if (state.effectiveWhiteEngine() == EngineChoice.LEELA ||
                            state.effectiveBlackEngine() == EngineChoice.LEELA
                        ) {
                            startLeelaNetworkDownloadIfNeeded()
                        }
                        viewModel.confirmStartDemo()
                    },
                    onStartPatternDemo = { pattern -> viewModel.startPatternDemo(pattern) },
                    onSelectLanguage = { language ->
                        settingsStorage.saveLanguage(language)
                        val supportsHindi = audioController.selectLanguage(language)
                        val activeEngine = audioController.currentActiveEnginePackage()
                        val activeVoice = audioController.currentActiveVoiceName()
                        if (activeEngine != null) {
                            settingsStorage.saveEnginePackage(activeEngine)
                        }
                        settingsStorage.saveVoiceName(activeVoice)
                        viewModel.onLanguageUpdated(language, activeVoice, supportsHindi, activeEngine)
                    },
                    onSelectEngine = { enginePackage ->
                        settingsStorage.saveEnginePackage(enginePackage)
                        settingsStorage.saveVoiceName(null)
                        audioController.selectEngine(enginePackage)
                    },
                    onSelectVoice = { voiceName ->
                        settingsStorage.saveVoiceName(voiceName)
                        val supportsHindi = audioController.selectVoice(voiceName)
                        viewModel.onVoiceUpdated(voiceName, supportsHindi)
                    },
                    onSpeechRateChange = { rate ->
                        val normalized = viewModel.setSpeechRate(rate)
                        settingsStorage.saveSpeechRate(normalized)
                        audioController.setSpeechRate(normalized)
                    },
                    onPlaySample = {
                        audioController.playSample()
                    },
                    onOpenAnnouncementSettings = viewModel::openAnnouncementSettings,
                    onBackFromAnnouncementSettings = viewModel::openSettings,
                    onAnnouncementFocusHandled = viewModel::consumeAnnouncementReturnFocus,
                    onOpenSoundSettings = viewModel::openSoundSettings,
                    onBackFromSoundSettings = viewModel::openSettings,
                    onOpenTtsAndLanguageSettings = viewModel::openTtsAndLanguageSettings,
                    onBackFromTtsAndLanguageSettings = viewModel::openSettings,
                    onOpenEngineSettings = viewModel::openEngineSettings,
                    onSelectDefaultEngine = { choice ->
                        settingsStorage.saveDefaultEngineChoice(choice)
                        viewModel.selectDefaultEngine(choice)
                        if (choice == EngineChoice.LEELA) {
                            startLeelaNetworkDownloadIfNeeded()
                        }
                    },
                    onToggleSeparateEngines = { enabled ->
                        settingsStorage.saveSeparateEnginesEnabled(enabled)
                        viewModel.setSeparateEnginesEnabled(enabled)
                        val state = viewModel.uiState.value
                        val usesLeela = if (enabled) {
                            state.whiteEngineChoice == EngineChoice.LEELA ||
                                state.blackEngineChoice == EngineChoice.LEELA
                        } else {
                            state.defaultEngine == EngineChoice.LEELA
                        }
                        if (usesLeela) {
                            startLeelaNetworkDownloadIfNeeded()
                        }
                    },
                    onSelectWhiteEngine = { choice ->
                        settingsStorage.saveWhiteEngineChoice(choice)
                        viewModel.selectWhiteEngine(choice)
                        if (choice == EngineChoice.LEELA) {
                            startLeelaNetworkDownloadIfNeeded()
                        }
                    },
                    onSelectBlackEngine = { choice ->
                        settingsStorage.saveBlackEngineChoice(choice)
                        viewModel.selectBlackEngine(choice)
                        if (choice == EngineChoice.LEELA) {
                            startLeelaNetworkDownloadIfNeeded()
                        }
                    },
                    onVsComputerStockfishRatingChange = { rating ->
                        val normalized = StockfishRatings.normalize(rating)
                        settingsStorage.saveVsComputerStockfishRating(normalized)
                        viewModel.setVsComputerStockfishRating(normalized)
                    },
                    onWhiteStockfishRatingChange = { rating ->
                        val normalized = StockfishRatings.normalize(rating)
                        settingsStorage.saveWhiteStockfishRating(normalized)
                        viewModel.setWhiteStockfishRating(normalized)
                    },
                    onBlackStockfishRatingChange = { rating ->
                        val normalized = StockfishRatings.normalize(rating)
                        settingsStorage.saveBlackStockfishRating(normalized)
                        viewModel.setBlackStockfishRating(normalized)
                    },
                    onVsComputerMaiaRatingChange = { rating ->
                        val normalized = MaiaRatings.normalize(rating)
                        settingsStorage.saveVsComputerMaiaRating(normalized)
                        viewModel.setVsComputerMaiaRating(normalized)
                    },
                    onWhiteMaiaRatingChange = { rating ->
                        val normalized = MaiaRatings.normalize(rating)
                        settingsStorage.saveWhiteMaiaRating(normalized)
                        viewModel.setWhiteMaiaRating(normalized)
                    },
                    onBlackMaiaRatingChange = { rating ->
                        val normalized = MaiaRatings.normalize(rating)
                        settingsStorage.saveBlackMaiaRating(normalized)
                        viewModel.setBlackMaiaRating(normalized)
                    },
                    onVsComputerLeelaLevelChange = { level ->
                        val normalized = LeelaStrength.normalize(level)
                        settingsStorage.saveVsComputerLeelaLevel(normalized)
                        viewModel.setVsComputerLeelaLevel(normalized)
                    },
                    onWhiteLeelaLevelChange = { level ->
                        val normalized = LeelaStrength.normalize(level)
                        settingsStorage.saveWhiteLeelaLevel(normalized)
                        viewModel.setWhiteLeelaLevel(normalized)
                    },
                    onBlackLeelaLevelChange = { level ->
                        val normalized = LeelaStrength.normalize(level)
                        settingsStorage.saveBlackLeelaLevel(normalized)
                        viewModel.setBlackLeelaLevel(normalized)
                    },
                    onSelectSetupEngine = { choice ->
                        val state = viewModel.uiState.value
                        if (state.separateEnginesEnabled) {
                            if (state.setupHumanColor == PieceColor.WHITE) {
                                settingsStorage.saveBlackEngineChoice(choice)
                                viewModel.selectBlackEngine(choice)
                            } else {
                                settingsStorage.saveWhiteEngineChoice(choice)
                                viewModel.selectWhiteEngine(choice)
                            }
                        } else {
                            settingsStorage.saveDefaultEngineChoice(choice)
                            viewModel.selectDefaultEngine(choice)
                        }
                        if (choice == EngineChoice.LEELA) {
                            startLeelaNetworkDownloadIfNeeded()
                        }
                    },
                    onSelectDemoWhiteEngine = { choice ->
                        val state = viewModel.uiState.value
                        if (!state.separateEnginesEnabled) {
                            val currentBlack = state.effectiveBlackEngine()
                            settingsStorage.saveBlackEngineChoice(currentBlack)
                            viewModel.selectBlackEngine(currentBlack)
                            settingsStorage.saveSeparateEnginesEnabled(true)
                            viewModel.setSeparateEnginesEnabled(true)
                        }
                        settingsStorage.saveWhiteEngineChoice(choice)
                        viewModel.selectWhiteEngine(choice)
                        if (choice == EngineChoice.LEELA) {
                            startLeelaNetworkDownloadIfNeeded()
                        }
                    },
                    onSelectDemoBlackEngine = { choice ->
                        val state = viewModel.uiState.value
                        if (!state.separateEnginesEnabled) {
                            val currentWhite = state.effectiveWhiteEngine()
                            settingsStorage.saveWhiteEngineChoice(currentWhite)
                            viewModel.selectWhiteEngine(currentWhite)
                            settingsStorage.saveSeparateEnginesEnabled(true)
                            viewModel.setSeparateEnginesEnabled(true)
                        }
                        settingsStorage.saveBlackEngineChoice(choice)
                        viewModel.selectBlackEngine(choice)
                        if (choice == EngineChoice.LEELA) {
                            startLeelaNetworkDownloadIfNeeded()
                        }
                    },
                    onDownloadLeelaNetwork = {
                        startLeelaNetworkDownloadIfNeeded()
                    },
                    onCancelLeelaDownload = {
                        leelaNetworkStore.cancelDownload()
                        viewModel.onLeelaDownloadCancelled()
                    },
                    onOpenLeelaNetwork = viewModel::openLeelaNetworkScreen,
                    onBackFromLeelaNetwork = viewModel::backFromLeelaNetworkScreen,
                    onSelectLeelaNetwork = { network ->
                        if (leelaNetworkStore.isInstalled(network)) {
                            viewModel.selectLeelaNetwork(network)
                        } else {
                            startLeelaNetworkDownloadIfNeeded(network)
                        }
                    },
                    onDownloadLeelaNetworkForModel = { network ->
                        startLeelaNetworkDownloadIfNeeded(network)
                    },
                    onDeleteLeelaNetwork = { network ->
                        val wasInUse = viewModel.uiState.value.leelaActiveNetworkId == network.id
                        leelaNetworkStore.delete(network)
                        val remaining = leelaNetworkStore.installedNetworks()
                        val nextInUse = if (wasInUse) {
                            LeelaNetwork.entries.firstOrNull { it in remaining }
                        } else {
                            null
                        }
                        viewModel.onLeelaNetworkDeleted(network, nextInUse)
                    },
                    onBackFromEngineSettings = viewModel::openSettings,
                    onOpenMaiaModel = viewModel::openMaiaModelScreen,
                    onBackFromMaiaModel = viewModel::backFromMaiaModelScreen,
                    onUseMaiaModel = { model ->
                        viewModel.useMaiaModel(model)
                    },
                    onDeleteMaiaModel = { model ->
                        val wasInUse = viewModel.uiState.value.maiaActiveModelId == model.id
                        maiaModelStore.delete(model)
                        val remaining = maiaModelStore.installedModels()
                        viewModel.updateDownloadedMaiaModels(remaining)
                        val nextInUse = if (wasInUse) {
                            MaiaModel.entries.firstOrNull { it in remaining }
                        } else {
                            null
                        }
                        viewModel.onMaiaModelDeleted(model, nextInUse)
                    },
                    onDownloadMaiaModel = { model ->
                        if (viewModel.uiState.value.maiaDownload == null &&
                            !maiaModelStore.isInstalled(model)
                        ) {
                            lifecycleScope.launch {
                                viewModel.setMaiaDownloading(model, 0f)
                                val succeeded = maiaModelStore.download(model) { progress ->
                                    runOnUiThread {
                                        if (viewModel.uiState.value.maiaDownload?.model == model) {
                                            viewModel.setMaiaDownloading(model, progress)
                                        }
                                    }
                                }
                                viewModel.updateDownloadedMaiaModels(maiaModelStore.installedModels())
                                if (viewModel.uiState.value.maiaDownload?.model == model) {
                                    if (succeeded) {
                                        viewModel.onMaiaDownloadReady(model)
                                    } else {
                                        viewModel.onMaiaDownloadFailed(model)
                                    }
                                    if (viewModel.uiState.value.maiaDownload?.model == model) {
                                        viewModel.setMaiaDownloading(null, 0f)
                                    }
                                }
                            }
                        }
                    },
                    onCancelMaiaDownload = {
                        maiaModelStore.cancelDownload()
                        viewModel.setMaiaDownloading(null, 0f)
                        viewModel.onMaiaDownloadCancelled()
                    },
                    onOpenVoiceInputSettings = viewModel::openVoiceInputSettings,
                    onSelectVoiceInputLanguage = { language ->
                        settingsStorage.saveVoiceInputLanguage(language)
                        viewModel.selectVoiceInputLanguage(language)
                        if (voiceModelManager.isDownloaded(language)) {
                            lifecycleScope.launch {
                                voiceMoveRecognizer.preload(language)
                            }
                        }
                    },
                    onDownloadVoicePack = { language ->
                        if (viewModel.uiState.value.downloadingVoicePack == null &&
                            !voiceModelManager.isDownloaded(language)
                        ) {
                            lifecycleScope.launch {
                                viewModel.setVoicePackDownloading(language, 0f)
                                try {
                                    voiceModelManager.download(language) { progress ->
                                        runOnUiThread {
                                            viewModel.setVoicePackDownloading(language, progress)
                                        }
                                    }
                                    viewModel.updateDownloadedVoicePacks(voiceModelManager.downloadedLanguages())
                                    voiceMoveRecognizer.preload(language)
                                } catch (_: Throwable) {
                                    viewModel.updateDownloadedVoicePacks(voiceModelManager.downloadedLanguages())
                                } finally {
                                    viewModel.setVoicePackDownloading(null, 0f)
                                }
                            }
                        }
                    },
                    onDeleteVoicePack = { language ->
                        lifecycleScope.launch {
                            try {
                                voiceMoveRecognizer.release(language)
                                voiceModelManager.delete(language)
                                viewModel.updateDownloadedVoicePacks(voiceModelManager.downloadedLanguages())
                                viewModel.onVoicePackDeleted(language)
                            } catch (_: Throwable) {
                                viewModel.updateDownloadedVoicePacks(voiceModelManager.downloadedLanguages())
                            }
                        }
                    },
                    onBackFromVoiceInputSettings = viewModel::openSettings,
                    onOpenBackgroundMusicSettings = {
                        viewModel.openBackgroundMusicSettings(currentlyPlaying = backgroundMusicPlayer.isPlaying)
                    },
                    onToggleBgMusicEnabled = { enabled ->
                        val action = viewModel.setDraftBgMusicEnabled(enabled)
                        settingsStorage.saveBackgroundMusicEnabled(enabled)
                        settingsStorage.saveBackgroundMusicTrackId(null)
                        if (action.stopPreview) {
                            backgroundMusicPlayer.stopPreview()
                            audioController.stopSoundPreview()
                        }
                        if (action.stopMain) {
                            backgroundMusicPlayer.stop()
                        }
                    },
                    onChangeBgMusicVolume = { volume ->
                        val clamped = viewModel.setDraftBgMusicVolume(volume)
                        settingsStorage.saveBackgroundMusicVolume(clamped)
                        backgroundMusicPlayer.setVolume(clamped)
                    },
                    onToggleBgMusicDucking = { enabled ->
                        viewModel.setDraftBgMusicDuckingEnabled(enabled)
                        settingsStorage.saveBackgroundMusicDucking(enabled)
                        backgroundMusicPlayer.setDuckingEnabled(enabled)
                    },
                    onSelectBgMusicTrack = { trackId ->
                        val track = viewModel.selectBgMusicTrackImmediate(trackId)
                        if (track != null) {
                            audioController.stopSoundPreview()
                            backgroundMusicPlayer.stopPreview()
                            settingsStorage.saveBackgroundMusicEnabled(true)
                            settingsStorage.saveBackgroundMusicTrackId(track.id)
                            backgroundMusicPlayer.playFromStart(
                                track.uri,
                                viewModel.uiState.value.bgMusicVolume
                            )
                        }
                    },
                    onRemoveBgMusicTrack = { trackId ->
                        val (updatedList, savedCleared, stopNow) = viewModel.removeBackgroundMusicTrack(trackId)
                        settingsStorage.saveBackgroundMusicTracks(updatedList)
                        if (savedCleared) {
                            settingsStorage.saveBackgroundMusicTrackId(null)
                        }
                        if (stopNow) {
                            backgroundMusicPlayer.stopPreview()
                            backgroundMusicPlayer.stop()
                        }
                    },
                    onChooseBgMusicFromFile = {
                        try {
                            bgMusicFilePicker.launch(arrayOf("audio/*"))
                        } catch (_: Throwable) {
                        }
                    },
                    onBackFromBgMusicSettings = {
                        viewModel.closeBackgroundMusicSettings()
                    },
                    onOpenSoundPicker = { event ->
                        audioController.stopSoundPreview()
                        viewModel.openSoundPicker(event)
                    },
                    onToggleSoundEnabled = { event, enabled ->
                        audioController.stopSoundPreview()
                        viewModel.setSoundEventEnabled(event, enabled)
                        settingsStorage.saveSoundEnabled(event, enabled)
                        settingsStorage.saveSoundChoice(event, null)
                        audioController.updateSoundEnabled(viewModel.uiState.value.soundEnabled)
                        audioController.updateSoundChoices(viewModel.uiState.value.soundChoices)
                    },
                    onSelectBuiltInSound = { event, index ->
                        val (_, choice) = viewModel.selectSoundImmediate(event, SoundChoice.BuiltIn(index))
                        settingsStorage.saveSoundEnabled(event, true)
                        settingsStorage.saveSoundChoice(event, choice)
                        audioController.updateSoundEnabled(viewModel.uiState.value.soundEnabled)
                        audioController.updateSoundChoices(viewModel.uiState.value.soundChoices)
                        val key = ChessViewModel.soundPreviewKey(choice)
                        audioController.startSoundPreview(event, choice) {
                            viewModel.onSoundPreviewFinished(key)
                        }
                    },
                    onSelectCustomSound = { event, entry ->
                        val customChoice = SoundChoice.CustomFile(
                            id = entry.id,
                            uri = entry.uri,
                            displayName = entry.displayName
                        )
                        val (_, choice) = viewModel.selectSoundImmediate(event, customChoice)
                        settingsStorage.saveSoundEnabled(event, true)
                        settingsStorage.saveSoundChoice(event, choice)
                        audioController.updateSoundEnabled(viewModel.uiState.value.soundEnabled)
                        audioController.updateSoundChoices(viewModel.uiState.value.soundChoices)
                        val key = ChessViewModel.soundPreviewKey(choice)
                        audioController.startSoundPreview(event, choice) {
                            viewModel.onSoundPreviewFinished(key)
                        }
                    },
                    onRemoveCustomSound = { event, entryId ->
                        if (viewModel.uiState.value.playingSoundPreviewKey == "custom:$entryId") {
                            audioController.stopSoundPreview()
                        }
                        val (updatedList, savedCleared) = viewModel.removeCustomSound(event, entryId)
                        settingsStorage.saveCustomSoundsForEvent(event, updatedList)
                        if (savedCleared) {
                            settingsStorage.saveSoundChoice(event, null)
                            audioController.updateSoundChoices(viewModel.uiState.value.soundChoices)
                        }
                    },
                    onChooseSoundFromFiles = { event ->
                        pendingFilePickerEvent = event
                        try {
                            audioFilePicker.launch(arrayOf("audio/*"))
                        } catch (_: Throwable) {
                            pendingFilePickerEvent = null
                        }
                    },
                    onBackFromSoundPicker = {
                        audioController.stopSoundPreview()
                        viewModel.closeSoundPickerWithoutSaving()
                    },
                    onBackToStart = {
                        if (viewModel.uiState.value.screen == AppScreen.Board) {
                            audioController.stopSpeech()
                            backgroundMusicPlayer.onGameLeft()
                        }
                        viewModel.openStartMenu()
                    },
                    onRequestLeaveGame = viewModel::requestLeaveGame,
                    onConfirmLeaveGame = {
                        audioController.stopSpeech()
                        backgroundMusicPlayer.onGameLeft()
                        viewModel.confirmLeaveGame()
                    },
                    onCancelLeaveGame = viewModel::cancelLeaveGame,
                    onReturnFocusHandled = viewModel::consumeReturnFocus,
                    onSquareTap = viewModel::onSquareTapped,
                    onPromotionSelected = viewModel::onPromotionSelected,
                    onPromotionCanceled = viewModel::onPromotionCanceled,
                    onUndo = viewModel::onUndo,
                    onRepeat = viewModel::onRepeatLastAnnouncement,
                    onReadMyPieces = viewModel::onReadMyPieces,
                    onPauseDemo = viewModel::pauseDemo,
                    onResumeDemo = viewModel::resumeDemo,
                    onHint = viewModel::requestPuzzleHint,
                    onGameHint = viewModel::requestGameHint,
                    onPreviousPuzzle = viewModel::previousPuzzle,
                    onNextPuzzle = viewModel::nextPuzzle,
                    onToggleMoveExplanation = { enabled ->
                        settingsStorage.saveMoveExplanationEnabled(enabled)
                        viewModel.setMoveExplanationEnabled(enabled)
                    },
                    onToggleMoveAndExplanation = { enabled ->
                        settingsStorage.saveMoveAndExplanationEnabled(enabled)
                        viewModel.setMoveAndExplanationEnabled(enabled)
                    },
                    onToggleTurnAnnouncement = { enabled ->
                        settingsStorage.saveTurnAnnouncementEnabled(enabled)
                        viewModel.setTurnAnnouncementEnabled(enabled)
                    },
                    onToggleListeningAnnouncement = { enabled ->
                        settingsStorage.saveListeningAnnouncementEnabled(enabled)
                        viewModel.setListeningAnnouncementEnabled(enabled)
                    },
                    onToggleRecognisedMoveAnnouncement = { enabled ->
                        settingsStorage.saveRecognisedMoveAnnouncementEnabled(enabled)
                        viewModel.setRecognisedMoveAnnouncementEnabled(enabled)
                    },
                    onToggleQuestionAnnouncement = { enabled ->
                        settingsStorage.saveQuestionAnnouncementEnabled(enabled)
                        viewModel.setQuestionAnnouncementEnabled(enabled)
                    },
                    onToggleOptionsAnnouncement = { enabled ->
                        settingsStorage.saveOptionsAnnouncementEnabled(enabled)
                        viewModel.setOptionsAnnouncementEnabled(enabled)
                    },
                    onCheckForUpdates = {
                        viewModel.checkForUpdatesManually(installedVersionCode())
                    },
                    onUpdateNow = { url ->
                        viewModel.dismissUpdateDialog()
                        openUrlInBrowser(url)
                    },
                    onDismissUpdate = viewModel::dismissUpdateDialog,
                    onSpeakMove = viewModel::onVoiceMovePressed,
                    onSelectPlayTab = viewModel::openPlayTab,
                    onSelectLearnTab = viewModel::openLearnTab,
                    onOpenLearnSection = viewModel::openLearnSection,
                    onBackFromLearnSection = viewModel::backFromLearnSection,
                    onOpenLearnLesson = viewModel::openLearnLesson,
                    onBackFromLearnLesson = viewModel::backFromLearnLesson,
                    onListenLearnLesson = viewModel::listenLearnLesson,
                    onStartLearnPractice = viewModel::startLearnPractice,
                    onBackFromLearnPractice = viewModel::backFromLearnPractice,
                    onAnswerLearnQuiz = viewModel::answerLearnQuiz,
                    onLearnBoardSquareTap = viewModel::onLearnBoardSquareTap,
                    onLearnPromotionSelected = viewModel::onLearnPromotionSelected,
                    onLearnPromotionCanceled = viewModel::onLearnPromotionCanceled,
                    onLearnBoardUndo = viewModel::onLearnBoardUndo,
                    onLearnBoardReadPieces = viewModel::onLearnBoardReadPieces,
                    onFinishLearnPractice = viewModel::finishLearnPractice
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (::backgroundMusicPlayer.isInitialized) {
            backgroundMusicPlayer.onAppForegrounded()
        }
    }

    override fun onResume() {
        super.onResume()
        // Immediately reflect TTS engines or voices installed/removed while outside the app.
        if (::audioController.isInitialized) {
            audioController.refreshEnginesAndVoices()
        }
        val micGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.setHasMicPermission(micGranted)
        if (::voiceModelManager.isInitialized || ::maiaModelStore.isInitialized || ::leelaNetworkStore.isInitialized) {
            val checkVoicePacks = ::voiceModelManager.isInitialized
            val checkMaiaModels = ::maiaModelStore.isInitialized
            val checkLeelaNetwork = ::leelaNetworkStore.isInitialized
            lifecycleScope.launch {
                val (packs, models) = withContext(Dispatchers.IO) {
                    val downloadedPacks = if (checkVoicePacks) {
                        voiceModelManager.downloadedLanguages()
                    } else {
                        null
                    }
                    val installedMaia = if (checkMaiaModels) {
                        maiaModelStore.installedModels()
                    } else {
                        null
                    }
                    downloadedPacks to installedMaia
                }
                val leelaNetworks = if (checkLeelaNetwork) {
                    withContext(Dispatchers.IO) { leelaNetworkStore.installedNetworks() }
                } else {
                    null
                }
                if (packs != null) {
                    viewModel.updateDownloadedVoicePacks(packs)
                }
                if (models != null) {
                    viewModel.updateDownloadedMaiaModels(models)
                }
                if (leelaNetworks != null) {
                    viewModel.updateDownloadedLeelaNetworks(leelaNetworks)
                }
            }
        }
    }

    private fun startLeelaNetworkDownloadIfNeeded(
        network: LeelaNetwork = LeelaNetwork.fromId(viewModel.uiState.value.leelaActiveNetworkId)
    ) {
        if (!::leelaNetworkStore.isInitialized) return
        if (viewModel.uiState.value.leelaDownload != null) return
        if (leelaNetworkStore.isInstalled(network)) {
            val installedNetworks = leelaNetworkStore.installedNetworks()
            viewModel.updateDownloadedLeelaNetworks(installedNetworks)
            if (viewModel.uiState.value.leelaActiveNetworkId != network.id) {
                viewModel.selectLeelaNetwork(network)
            }
            return
        }
        lifecycleScope.launch {
            viewModel.setLeelaDownloading(network = network, progress = 0f)
            val succeeded = leelaNetworkStore.download(network) { progress ->
                runOnUiThread {
                    if (viewModel.uiState.value.leelaDownload?.network == network) {
                        viewModel.setLeelaDownloading(network = network, progress = progress)
                    }
                }
            }
            val installedNetworks = withContext(Dispatchers.IO) { leelaNetworkStore.installedNetworks() }
            val installedNow = network in installedNetworks
            viewModel.updateDownloadedLeelaNetworks(installedNetworks)
            if (viewModel.uiState.value.leelaDownload?.network == network) {
                if (succeeded && installedNow) {
                    viewModel.onLeelaDownloadReady(network)
                } else {
                    viewModel.onLeelaDownloadFailed(network)
                }
            }
        }
    }

    override fun onStop() {
        if (::backgroundMusicPlayer.isInitialized && !isChangingConfigurations) {
            backgroundMusicPlayer.onAppBackgrounded()
        }
        super.onStop()
    }

    private fun registerTtsChangeReceivers() {
        if (receiversRegistered) return
        try {
            val pkgFilter = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addDataScheme("package")
            }
            ContextCompat.registerReceiver(
                this,
                ttsChangeReceiver,
                pkgFilter,
                ContextCompat.RECEIVER_EXPORTED
            )

            val ttsDataFilter = IntentFilter(TextToSpeech.Engine.ACTION_TTS_DATA_INSTALLED)
            ContextCompat.registerReceiver(
                this,
                ttsChangeReceiver,
                ttsDataFilter,
                ContextCompat.RECEIVER_EXPORTED
            )
            receiversRegistered = true
        } catch (_: Throwable) {
        }
    }

    private fun resolveAudioDisplayName(uri: Uri): String {
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        } catch (_: Throwable) {
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "Custom audio file"
    }

    private fun installedVersionCode(): Long {
        return try {
            val info = packageManager.getPackageInfo(packageName, 0)
            PackageInfoCompat.getLongVersionCode(info)
        } catch (_: Throwable) {
            BuildConfig.VERSION_CODE.toLong()
        }
    }

    private fun openUrlInBrowser(url: String) {
        if (!AppUpdateChecker.isSafeHttpUrl(url)) return
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url.trim())).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
            startActivity(intent)
        } catch (_: Throwable) {
        }
    }

    override fun onDestroy() {
        if (receiversRegistered) {
            try {
                unregisterReceiver(ttsChangeReceiver)
            } catch (_: Throwable) {
            }
            receiversRegistered = false
        }
        super.onDestroy()
        if (::backgroundMusicPlayer.isInitialized) {
            backgroundMusicPlayer.release()
        }
        if (::audioController.isInitialized) {
            audioController.release()
        }
        if (::voiceMoveRecognizer.isInitialized) {
            voiceMoveRecognizer.close()
        }
        if (!isChangingConfigurations) {
            StockfishEngine.shutdown()
            MaiaEngine.shutdown()
            LeelaEngine.shutdown()
        }
    }
}
