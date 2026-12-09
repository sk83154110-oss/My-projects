package com.accessible.chess

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    private val viewModel: ChessViewModel by viewModels()
    private lateinit var settingsStorage: SettingsStorage
    private lateinit var audioController: ChessAudioController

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
        val savedEngine = settingsStorage.loadEnginePackage()
        val savedVoice = settingsStorage.loadVoiceName()
        val savedSounds = settingsStorage.loadSoundChoices()

        viewModel.applyInitialSettings(
            language = savedLanguage,
            enginePackage = savedEngine,
            voiceName = savedVoice,
            soundChoices = savedSounds
        )

        audioController = ChessAudioController(
            context = this,
            initialLanguage = savedLanguage,
            initialEnginePackage = savedEngine,
            initialVoiceName = savedVoice,
            initialSoundChoices = savedSounds,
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
            }
        )

        registerTtsChangeReceivers()

        setContent {
            MaterialTheme(colorScheme = AccessibleChessColorScheme) {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                var pendingFilePickerEvent by remember { mutableStateOf<SoundEvent?>(null) }

                // System file picker for custom audio sounds.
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
                        val choice = SoundChoice.CustomFile(
                            uri = uri.toString(),
                            displayName = displayName
                        )
                        viewModel.selectDraftSound(choice)
                        audioController.previewSoundChoice(event, choice)
                    }
                }

                // Runtime audio/storage permission launcher asked before opening audio files.
                val audioPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (granted) {
                        viewModel.clearAudioPermissionMessage()
                        try {
                            audioFilePicker.launch(arrayOf("audio/*"))
                        } catch (_: Throwable) {
                            pendingFilePickerEvent = null
                        }
                    } else {
                        pendingFilePickerEvent = null
                        viewModel.onAudioPermissionDenied()
                    }
                }

                // Dispatch game speech and sound cues once per event.
                LaunchedEffect(viewModel) {
                    viewModel.audioEvents.collect { event ->
                        audioController.dispatch(event)
                    }
                }

                AccessibleChessApp(
                    uiState = uiState,
                    onStartTwoPlayers = viewModel::startTwoPlayerGame,
                    onOpenVsComputerSetup = viewModel::openVsComputerSetup,
                    onOpenDemoSetup = viewModel::openDemoSetup,
                    onStartPuzzles = { viewModel.startRandomPuzzleSession() },
                    onOpenSettings = {
                        audioController.refreshEnginesAndVoices()
                        viewModel.openSettings()
                    },
                    onSelectSetupColor = viewModel::selectSetupColor,
                    onSelectSetupDifficulty = viewModel::selectSetupDifficulty,
                    onConfirmStartVsComputer = viewModel::confirmStartVsComputer,
                    onSelectDemoSide = viewModel::selectSetupDemoSide,
                    onSelectDemoLevel = viewModel::selectSetupDemoLevel,
                    onConfirmStartDemo = viewModel::confirmStartDemo,
                    onStartPatternDemo = { pattern -> viewModel.startPatternDemo(pattern) },
                    onSelectLanguage = { language ->
                        settingsStorage.saveLanguage(language)
                        val supportsHindi = audioController.selectLanguage(language)
                        val activeVoice = audioController.currentActiveVoiceName()
                        settingsStorage.saveVoiceName(activeVoice)
                        viewModel.onLanguageUpdated(language, activeVoice, supportsHindi)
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
                    onPlaySample = {
                        audioController.playSample()
                    },
                    onOpenSoundPicker = viewModel::openSoundPicker,
                    onSelectBuiltInSound = { event, index ->
                        val choice = SoundChoice.BuiltIn(index)
                        viewModel.selectDraftSound(choice)
                        audioController.previewSoundChoice(event, choice)
                    },
                    onChooseSoundFromFiles = { event ->
                        pendingFilePickerEvent = event
                        val permission = requiredAudioStoragePermission()
                        val alreadyGranted = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            permission
                        ) == PackageManager.PERMISSION_GRANTED

                        if (alreadyGranted) {
                            viewModel.clearAudioPermissionMessage()
                            try {
                                audioFilePicker.launch(arrayOf("audio/*"))
                            } catch (_: Throwable) {
                                pendingFilePickerEvent = null
                            }
                        } else {
                            audioPermissionLauncher.launch(permission)
                        }
                    },
                    onPlaySoundExample = { event ->
                        val choice = viewModel.uiState.value.draftSoundChoice
                            ?: viewModel.uiState.value.soundChoices[event]
                            ?: SoundChoice.DEFAULT
                        audioController.previewSoundChoice(event, choice)
                    },
                    onSaveSoundChoice = {
                        val saved = viewModel.confirmSaveSoundChoice()
                        if (saved != null) {
                            settingsStorage.saveSoundChoice(saved.first, saved.second)
                            audioController.updateSoundChoices(viewModel.uiState.value.soundChoices)
                        }
                    },
                    onBackFromSoundPicker = viewModel::closeSoundPickerWithoutSaving,
                    onBackToStart = viewModel::openStartMenu,
                    onSquareTap = viewModel::onSquareTapped,
                    onPromotionSelected = viewModel::onPromotionSelected,
                    onPromotionCanceled = viewModel::onPromotionCanceled,
                    onNewGame = viewModel::onNewGame,
                    onUndo = viewModel::onUndo,
                    onRepeat = viewModel::onRepeatLastAnnouncement,
                    onReadMyPieces = viewModel::onReadMyPieces,
                    onPauseDemo = viewModel::pauseDemo,
                    onResumeDemo = viewModel::resumeDemo,
                    onStopDemo = viewModel::stopDemo,
                    onHint = viewModel::requestPuzzleHint,
                    onNextPuzzle = viewModel::nextPuzzle
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Immediately reflect TTS engines or voices installed/removed while outside the app.
        if (::audioController.isInitialized) {
            audioController.refreshEnginesAndVoices()
        }
    }

    private fun requiredAudioStoragePermission(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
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

    override fun onDestroy() {
        if (receiversRegistered) {
            try {
                unregisterReceiver(ttsChangeReceiver)
            } catch (_: Throwable) {
            }
            receiversRegistered = false
        }
        super.onDestroy()
        if (::audioController.isInitialized) {
            audioController.release()
        }
    }
}
