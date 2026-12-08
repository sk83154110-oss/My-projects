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
    private lateinit var audioController: ChessAudioController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        audioController = ChessAudioController(this)

        if (savedInstanceState == null) {
            audioController.speak(viewModel.uiState.value.lastAnnouncement)
        }

        setContent {
            MaterialTheme(colorScheme = AccessibleChessColorScheme) {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()

                // Collect speech and tone events from human moves, AI moves, demo mode, and puzzles.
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
                    onSelectSetupColor = viewModel::selectSetupColor,
                    onSelectSetupDifficulty = viewModel::selectSetupDifficulty,
                    onConfirmStartVsComputer = viewModel::confirmStartVsComputer,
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
