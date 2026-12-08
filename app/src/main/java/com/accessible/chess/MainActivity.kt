package com.accessible.chess

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    private val viewModel: ChessViewModel by viewModels()
    private lateinit var settingsStorage: SettingsStorage
    private lateinit var audioController: ChessAudioController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        settingsStorage = SettingsStorage(this)
        val savedLanguage = settingsStorage.loadLanguage()
        val savedVoice = settingsStorage.loadVoiceName()
        viewModel.applyInitialSettings(savedLanguage, savedVoice)

        audioController = ChessAudioController(
            context = this,
            initialLanguage = savedLanguage,
            initialVoiceName = savedVoice,
            onVoicesLoaded = { voices, activeVoice, supportsHindi ->
                runOnUiThread {
                    viewModel.updateAvailableVoices(voices, activeVoice, supportsHindi)
                }
            }
        )

        setContent {
            MaterialTheme(colorScheme = AccessibleChessColorScheme) {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()

                // Dispatch game speech and realistic sound cues once per event.
                LaunchedEffect(viewModel) {
                    viewModel.audioEvents.collect { event ->
                        audioController.dispatch(event)
                    }
                }

                AccessibleChessApp(
                    uiState = uiState,
                    onStartTwoPlayers = viewModel::startTwoPlayerGame,
                    onOpenVsComputerSetup = viewModel::openVsComputerSetup,
                    onStartDemo = viewModel::startComputerDemo,
                    onStartPuzzles = { viewModel.startPuzzles(0) },
                    onOpenSettings = viewModel::openSettings,
                    onSelectSetupColor = viewModel::selectSetupColor,
                    onSelectSetupDifficulty = viewModel::selectSetupDifficulty,
                    onConfirmStartVsComputer = viewModel::confirmStartVsComputer,
                    onSelectLanguage = { language ->
                        settingsStorage.saveLanguage(language)
                        val supportsHindi = audioController.selectLanguage(language)
                        val activeVoice = audioController.currentActiveVoiceName()
                        settingsStorage.saveVoiceName(activeVoice)
                        viewModel.onLanguageUpdated(language, activeVoice, supportsHindi)
                    },
                    onSelectVoice = { voiceName ->
                        settingsStorage.saveVoiceName(voiceName)
                        val supportsHindi = audioController.selectVoiceAndPlaySample(voiceName)
                        viewModel.onVoiceUpdated(voiceName, supportsHindi)
                    },
                    onBackToStart = viewModel::openStartMenu,
                    onSquareTap = viewModel::onSquareTapped,
                    onPromotionSelected = viewModel::onPromotionSelected,
                    onPromotionCanceled = viewModel::onPromotionCanceled,
                    onNewGame = viewModel::onNewGame,
                    onUndo = viewModel::onUndo,
                    onRepeat = viewModel::onRepeatLastAnnouncement,
                    onReadMyPieces = viewModel::onReadMyPieces,
                    onStopDemo = viewModel::stopDemo,
                    onHint = viewModel::requestPuzzleHint,
                    onNextPuzzle = viewModel::nextPuzzle
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::audioController.isInitialized) {
            audioController.release()
        }
    }
}
