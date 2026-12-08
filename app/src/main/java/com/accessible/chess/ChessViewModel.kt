package com.accessible.chess

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface AppScreen {
    data object Start : AppScreen
    data object VsComputerSetup : AppScreen
    data object Settings : AppScreen
    data object Board : AppScreen
}

sealed interface GameMode {
    data object TwoPlayers : GameMode
    data class VsComputer(val humanColor: PieceColor, val difficulty: AiDifficulty) : GameMode
    data object Demo : GameMode
    data object Puzzles : GameMode
}

data class PendingPromotion(
    val from: Square,
    val to: Square,
    val options: List<ChessMove>
)

data class ChessUiState(
    val screen: AppScreen = AppScreen.Start,
    val mode: GameMode = GameMode.TwoPlayers,
    val setupHumanColor: PieceColor = PieceColor.WHITE,
    val setupDifficulty: AiDifficulty = AiDifficulty.MEDIUM,
    val selectedLanguage: AppLanguage = AppLanguage.ENGLISH,
    val selectedVoiceName: String? = null,
    val availableVoices: List<TtsVoiceOption> = emptyList(),
    val voiceSupportsHindi: Boolean = false,
    val gameState: ChessState = ChessEngine.initialState(),
    val selectedSquare: Square? = null,
    val legalMovesForSelection: List<ChessMove> = emptyList(),
    val pendingPromotion: PendingPromotion? = null,
    val history: List<ChessState> = emptyList(),
    val isComputerThinking: Boolean = false,
    val isDemoRunning: Boolean = false,
    val puzzleIndex: Int = 0,
    val puzzleRemainingMoves: Int = 1,
    val puzzleSolved: Boolean = false,
    val lastAnnouncement: String = ""
) {
    /** Uses Hindi only when Hindi is selected and the chosen TTS voice supports Hindi. */
    val effectiveLanguage: AppLanguage
        get() = if (selectedLanguage == AppLanguage.HINDI && voiceSupportsHindi) {
            AppLanguage.HINDI
        } else {
            AppLanguage.ENGLISH
        }

    val canUndo: Boolean
        get() = when (mode) {
            is GameMode.Demo -> false
            is GameMode.Puzzles -> history.isNotEmpty() && !isComputerThinking
            is GameMode.VsComputer -> history.isNotEmpty()
            is GameMode.TwoPlayers -> history.isNotEmpty()
        }

    val currentPuzzle: ChessPuzzle
        get() = ChessPuzzleRepository.puzzles[puzzleIndex]

    val legalTargets: Map<Square, List<ChessMove>>
        get() = legalMovesForSelection.groupBy { it.to }

    val checkedKingSquare: Square?
        get() = if (gameState.status is GameStatus.Check || gameState.status is GameStatus.Checkmate) {
            ChessEngine.findKingSquare(gameState.board, gameState.turn)
        } else {
            null
        }

    /** True when the board and surrounding layout should be hidden behind the end-of-game dialog. */
    val showEndDialog: Boolean
        get() = screen == AppScreen.Board && (
            (mode is GameMode.Puzzles && puzzleSolved) ||
                (mode !is GameMode.Puzzles && gameState.status.isGameOver)
            )
}

class ChessViewModel @JvmOverloads constructor(
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val aiDelayMs: Long = 1600L,
    private val demoMoveIntervalMs: Long = 3500L
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChessUiState())
    val uiState: StateFlow<ChessUiState> = _uiState.asStateFlow()

    private val _audioEvents = MutableSharedFlow<AudioFeedbackEvent>(extraBufferCapacity = 16)
    val audioEvents: SharedFlow<AudioFeedbackEvent> = _audioEvents.asSharedFlow()

    private var engineJob: Job? = null
    private val demoPositionCounts = mutableMapOf<String, Int>()

    private val lang: AppLanguage get() = _uiState.value.effectiveLanguage

    // ------------------------------------------------------------------------
    // Settings & TTS State Sync
    // ------------------------------------------------------------------------

    fun applyInitialSettings(language: AppLanguage, voiceName: String?) {
        _uiState.update {
            it.copy(
                selectedLanguage = language,
                selectedVoiceName = voiceName
            )
        }
    }

    fun updateAvailableVoices(
        voices: List<TtsVoiceOption>,
        activeVoiceName: String?,
        supportsHindi: Boolean
    ) {
        _uiState.update {
            it.copy(
                availableVoices = voices,
                selectedVoiceName = activeVoiceName ?: it.selectedVoiceName,
                voiceSupportsHindi = supportsHindi
            )
        }
    }

    fun onLanguageUpdated(language: AppLanguage, activeVoiceName: String?, supportsHindi: Boolean) {
        _uiState.update {
            it.copy(
                selectedLanguage = language,
                selectedVoiceName = activeVoiceName ?: it.selectedVoiceName,
                voiceSupportsHindi = supportsHindi
            )
        }
    }

    fun onVoiceUpdated(voiceName: String, supportsHindi: Boolean) {
        _uiState.update {
            it.copy(
                selectedVoiceName = voiceName,
                voiceSupportsHindi = supportsHindi
            )
        }
    }

    // ------------------------------------------------------------------------
    // Start Screen & Navigation (No redundant TTS over TalkBack screen focus)
    // ------------------------------------------------------------------------

    fun openStartMenu() {
        cancelEngineJob()
        _uiState.update {
            it.copy(
                screen = AppScreen.Start,
                selectedSquare = null,
                legalMovesForSelection = emptyList(),
                pendingPromotion = null,
                isComputerThinking = false,
                isDemoRunning = false
            )
        }
    }

    fun openSettings() {
        cancelEngineJob()
        _uiState.update {
            it.copy(
                screen = AppScreen.Settings,
                isComputerThinking = false,
                isDemoRunning = false
            )
        }
    }

    fun openVsComputerSetup() {
        cancelEngineJob()
        _uiState.update {
            it.copy(
                screen = AppScreen.VsComputerSetup,
                isComputerThinking = false,
                isDemoRunning = false
            )
        }
    }

    fun selectSetupColor(color: PieceColor) {
        // Silent state update: TalkBack already announces the button's selected state once.
        _uiState.update { it.copy(setupHumanColor = color) }
    }

    fun selectSetupDifficulty(difficulty: AiDifficulty) {
        // Silent state update: TalkBack already announces the button's selected state once.
        _uiState.update { it.copy(setupDifficulty = difficulty) }
    }

    fun confirmStartVsComputer() {
        val cur = _uiState.value
        startVsComputerGame(cur.setupHumanColor, cur.setupDifficulty)
    }

    fun startTwoPlayerGame() {
        cancelEngineJob()
        val message = ChessStrings.twoPlayersStart(lang)
        _uiState.update {
            it.copy(
                screen = AppScreen.Board,
                mode = GameMode.TwoPlayers,
                gameState = ChessEngine.initialState(),
                selectedSquare = null,
                legalMovesForSelection = emptyList(),
                pendingPromotion = null,
                history = emptyList(),
                isComputerThinking = false,
                isDemoRunning = false,
                lastAnnouncement = message
            )
        }
        emitFeedback(message, SoundCue.MOVE)
    }

    fun startVsComputerGame(humanColor: PieceColor, difficulty: AiDifficulty) {
        cancelEngineJob()
        val initial = ChessEngine.initialState()
        val message = ChessStrings.vsComputerStart(humanColor, difficulty, lang)
        _uiState.update {
            it.copy(
                screen = AppScreen.Board,
                mode = GameMode.VsComputer(humanColor, difficulty),
                setupHumanColor = humanColor,
                setupDifficulty = difficulty,
                gameState = initial,
                selectedSquare = null,
                legalMovesForSelection = emptyList(),
                pendingPromotion = null,
                history = emptyList(),
                isComputerThinking = false,
                isDemoRunning = false,
                lastAnnouncement = message
            )
        }
        emitFeedback(message, SoundCue.MOVE)

        if (humanColor == PieceColor.BLACK) {
            scheduleComputerTurn(difficulty, initialDelayMs = aiDelayMs)
        }
    }

    fun startComputerDemo() {
        cancelEngineJob()
        val initial = ChessEngine.initialState()
        demoPositionCounts.clear()
        demoPositionCounts[initial.positionKey()] = 1

        val message = ChessStrings.demoStarted(lang)
        _uiState.update {
            it.copy(
                screen = AppScreen.Board,
                mode = GameMode.Demo,
                gameState = initial,
                selectedSquare = null,
                legalMovesForSelection = emptyList(),
                pendingPromotion = null,
                history = emptyList(),
                isComputerThinking = false,
                isDemoRunning = true,
                lastAnnouncement = message
            )
        }
        emitFeedback(message, SoundCue.MOVE)
        launchDemoLoop()
    }

    fun stopDemo() {
        if (!_uiState.value.isDemoRunning) {
            val message = ChessStrings.demoAlreadyStopped(lang)
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }
        cancelEngineJob()
        val message = ChessStrings.demoStopped(lang)
        _uiState.update {
            it.copy(
                isDemoRunning = false,
                isComputerThinking = false,
                lastAnnouncement = message
            )
        }
        emitFeedback(message, null)
    }

    fun startPuzzles(index: Int = 0) {
        cancelEngineJob()
        val safeIndex = index.mod(ChessPuzzleRepository.puzzles.size)
        val puzzle = ChessPuzzleRepository.puzzles[safeIndex]
        val state = ChessEngine.fromFen(puzzle.fen)
        val announcement = ChessPuzzleRepository.formatPuzzleStartAnnouncement(puzzle, safeIndex, state, lang)
        _uiState.update {
            it.copy(
                screen = AppScreen.Board,
                mode = GameMode.Puzzles,
                gameState = state,
                selectedSquare = null,
                legalMovesForSelection = emptyList(),
                pendingPromotion = null,
                history = emptyList(),
                isComputerThinking = false,
                isDemoRunning = false,
                puzzleIndex = safeIndex,
                puzzleRemainingMoves = puzzle.mateIn,
                puzzleSolved = false,
                lastAnnouncement = announcement
            )
        }
        emitFeedback(announcement, SoundCue.MOVE)
    }

    fun nextPuzzle() {
        val nextIndex = (_uiState.value.puzzleIndex + 1) % ChessPuzzleRepository.puzzles.size
        startPuzzles(nextIndex)
    }

    /** Speaks which piece to move in the current puzzle without revealing the target square. */
    fun requestPuzzleHint() {
        val cur = _uiState.value
        if (cur.mode !is GameMode.Puzzles) return
        if (cur.puzzleSolved) {
            val message = ChessStrings.puzzleAlreadySolved(lang)
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }
        if (cur.isComputerThinking) {
            val message = ChessStrings.waitForReply(lang)
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }
        val hint = ChessPuzzleRepository.formatHintAnnouncement(
            state = cur.gameState,
            puzzle = cur.currentPuzzle,
            remainingMoves = cur.puzzleRemainingMoves,
            lang = lang
        )
        recordAnnouncement(hint)
        emitFeedback(hint, null, forceRepeat = true)
    }

    // ------------------------------------------------------------------------
    // Board Interaction
    // ------------------------------------------------------------------------

    fun onSquareTapped(square: Square) {
        val current = _uiState.value
        val state = current.gameState

        if (current.mode is GameMode.Demo) {
            val message = if (current.isDemoRunning) {
                ChessStrings.demoRunningTapHint(lang)
            } else {
                ChessStrings.demoStoppedTapHint(lang)
            }
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }

        if (current.isComputerThinking) {
            val message = ChessStrings.waitForComputer(lang)
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }

        if (current.mode is GameMode.VsComputer && state.turn != current.mode.humanColor) {
            val message = ChessStrings.waitForComputer(lang)
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }

        if (current.mode is GameMode.Puzzles && current.puzzleSolved) {
            val message = ChessStrings.puzzleAlreadySolved(lang)
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }

        if (state.status.isGameOver) {
            val message = ChessStrings.gameAlreadyOver(lang)
            recordAnnouncement(message)
            emitFeedback(message, SoundCue.ILLEGAL)
            return
        }

        val selected = current.selectedSquare
        val tappedPiece = state.pieceAt(square)

        // Case 1: No piece selected yet.
        if (selected == null) {
            if (tappedPiece == null) {
                val message = ChessStrings.emptySquare(square, state.turn, lang)
                recordAnnouncement(message)
                emitFeedback(message, null)
                return
            }
            if (tappedPiece.color != state.turn) {
                val message = ChessStrings.wrongTurnPiece(square, tappedPiece, state.turn, lang)
                recordAnnouncement(message)
                emitFeedback(message, SoundCue.ILLEGAL)
                return
            }
            val moves = ChessEngine.legalMovesFrom(state, square)
            val distinctTargets = moves.map { it.to }.distinct().size
            val message = ChessStrings.pieceSelected(tappedPiece, square, distinctTargets, lang)
            _uiState.update {
                it.copy(
                    selectedSquare = square,
                    legalMovesForSelection = moves,
                    lastAnnouncement = message
                )
            }
            emitFeedback(message, null)
            return
        }

        // Case 2: Tapping the selected square deselects it.
        if (square == selected) {
            val message = ChessStrings.pieceDeselected(state.pieceAt(selected), selected, lang)
            _uiState.update {
                it.copy(
                    selectedSquare = null,
                    legalMovesForSelection = emptyList(),
                    lastAnnouncement = message
                )
            }
            emitFeedback(message, null)
            return
        }

        // Case 3: Check if destination is a legal move for the selected piece.
        val matchingMoves = current.legalMovesForSelection.filter { it.to == square }
        if (matchingMoves.isNotEmpty()) {
            if (matchingMoves.size > 1 && matchingMoves.all { it.promotion != null }) {
                val message = ChessStrings.promotionPrompt(square, lang)
                _uiState.update {
                    it.copy(
                        pendingPromotion = PendingPromotion(selected, square, matchingMoves),
                        lastAnnouncement = message
                    )
                }
                emitFeedback(message, null)
            } else {
                handleValidatedHumanMove(matchingMoves.first())
            }
            return
        }

        // Case 4: Illegal destination — keep piece in place and announce exact reason.
        val reason = ChessEngine.explainIllegalMove(state, selected, square, lang)
        recordAnnouncement(reason)
        emitFeedback(reason, SoundCue.ILLEGAL)
    }

    fun onPromotionSelected(choice: PieceType) {
        val pending = _uiState.value.pendingPromotion ?: return
        val chosenMove = pending.options.firstOrNull { it.promotion == choice } ?: return
        _uiState.update { it.copy(pendingPromotion = null) }
        handleValidatedHumanMove(chosenMove)
    }

    fun onPromotionCanceled() {
        if (_uiState.value.pendingPromotion == null) return
        val message = ChessStrings.promotionCanceled(_uiState.value.gameState.turn, lang)
        _uiState.update {
            it.copy(
                pendingPromotion = null,
                lastAnnouncement = message
            )
        }
        emitFeedback(message, null)
    }

    // ------------------------------------------------------------------------
    // Existing Controls (New game, Undo, Repeat last announcement, Read my pieces)
    // ------------------------------------------------------------------------

    fun onNewGame() {
        when (val mode = _uiState.value.mode) {
            is GameMode.TwoPlayers -> startTwoPlayerGame()
            is GameMode.VsComputer -> startVsComputerGame(mode.humanColor, mode.difficulty)
            is GameMode.Demo -> startComputerDemo()
            is GameMode.Puzzles -> startPuzzles(_uiState.value.puzzleIndex)
        }
    }

    fun onUndo() {
        val current = _uiState.value
        if (current.mode is GameMode.Demo) {
            val message = ChessStrings.undoNotAvailableInDemo(lang)
            recordAnnouncement(message)
            emitFeedback(message, SoundCue.ILLEGAL)
            return
        }

        cancelEngineJob()

        if (current.mode is GameMode.Puzzles) {
            if (current.history.isEmpty()) {
                val message = ChessStrings.nothingToUndo(lang)
                recordAnnouncement(message)
                emitFeedback(message, SoundCue.ILLEGAL)
                return
            }
            startPuzzles(current.puzzleIndex)
            return
        }

        if (current.history.isEmpty()) {
            val message = ChessStrings.nothingToUndo(lang)
            recordAnnouncement(message)
            emitFeedback(message, SoundCue.ILLEGAL)
            return
        }

        var remainingHistory = current.history
        var restored = remainingHistory.last()
        remainingHistory = remainingHistory.dropLast(1)

        if (current.mode is GameMode.VsComputer) {
            while (restored.turn != current.mode.humanColor && remainingHistory.isNotEmpty()) {
                restored = remainingHistory.last()
                remainingHistory = remainingHistory.dropLast(1)
            }
        }

        val message = ChessStrings.moveUndone(restored, lang)
        _uiState.update {
            it.copy(
                gameState = restored,
                selectedSquare = null,
                legalMovesForSelection = emptyList(),
                pendingPromotion = null,
                history = remainingHistory,
                isComputerThinking = false,
                lastAnnouncement = message
            )
        }
        emitFeedback(message, SoundCue.MOVE)

        if (current.mode is GameMode.VsComputer && restored.turn != current.mode.humanColor) {
            scheduleComputerTurn(current.mode.difficulty, initialDelayMs = aiDelayMs)
        }
    }

    fun onRepeatLastAnnouncement() {
        val last = _uiState.value.lastAnnouncement
        if (last.isNotBlank()) {
            emitFeedback(last, null, forceRepeat = true)
        }
    }

    fun onReadMyPieces() {
        val cur = _uiState.value
        val state = cur.gameState
        val color = when (val mode = cur.mode) {
            is GameMode.VsComputer -> mode.humanColor
            else -> state.turn
        }
        val piecesText = ChessEngine.describePiecesForColor(state, color, lang)
        val checkSuffix = if (ChessEngine.isKingInCheck(state.board, color)) {
            " ${ChessStrings.yourKingInCheck(lang)}"
        } else {
            ""
        }
        val message = "$piecesText$checkSuffix"
        recordAnnouncement(message)
        emitFeedback(message, null, forceRepeat = true)
    }

    // ------------------------------------------------------------------------
    // Move Execution, AI Search, Demo Loop, and Puzzle Validation
    // ------------------------------------------------------------------------

    private fun handleValidatedHumanMove(move: ChessMove) {
        val current = _uiState.value
        when (val mode = current.mode) {
            is GameMode.Puzzles -> handlePuzzleMove(move)
            is GameMode.TwoPlayers -> commitMove(move)
            is GameMode.VsComputer -> {
                val nextState = commitMove(move)
                if (!nextState.status.isGameOver && nextState.turn != mode.humanColor) {
                    scheduleComputerTurn(mode.difficulty, initialDelayMs = aiDelayMs)
                }
            }
            is GameMode.Demo -> Unit
        }
    }

    private fun handlePuzzleMove(move: ChessMove) {
        val current = _uiState.value
        val state = current.gameState
        val remaining = current.puzzleRemainingMoves

        val isWinning = if (remaining == 1) {
            ChessPuzzleRepository.isMateInOneMove(state, move)
        } else {
            ChessPuzzleRepository.isForcedMateInTwoMove(state, move)
        }

        if (!isWinning) {
            val message = ChessStrings.puzzleWrongMove(move, remaining, lang)
            _uiState.update {
                it.copy(
                    selectedSquare = null,
                    legalMovesForSelection = emptyList(),
                    lastAnnouncement = message
                )
            }
            emitFeedback(message, SoundCue.ILLEGAL)
            return
        }

        val nextState = ChessEngine.applyMove(state, move)
        val baseAnnouncement = ChessEngine.formatMoveAnnouncement(move, nextState, lang)
        val cue = soundCueForMove(move, nextState)

        if (nextState.status is GameStatus.Checkmate) {
            val message = "$baseAnnouncement ${ChessStrings.puzzleSolvedSuffix(lang)}"
            _uiState.update {
                it.copy(
                    gameState = nextState,
                    selectedSquare = null,
                    legalMovesForSelection = emptyList(),
                    pendingPromotion = null,
                    history = it.history + state,
                    puzzleRemainingMoves = 0,
                    puzzleSolved = true,
                    lastAnnouncement = message
                )
            }
            emitFeedback(message, SoundCue.CHECKMATE)
            return
        }

        val goodMessage = "${ChessStrings.puzzleGoodMovePrefix(lang)} $baseAnnouncement"
        _uiState.update {
            it.copy(
                gameState = nextState,
                selectedSquare = null,
                legalMovesForSelection = emptyList(),
                pendingPromotion = null,
                history = it.history + state,
                isComputerThinking = true,
                lastAnnouncement = goodMessage
            )
        }
        emitFeedback(goodMessage, cue)

        engineJob = viewModelScope.launch {
            delay(aiDelayMs)
            val reply = withContext(computeDispatcher) {
                ChessPuzzleRepository.chooseDefenseReply(nextState)
            }
            if (!isActive || reply == null) {
                _uiState.update { it.copy(isComputerThinking = false) }
                return@launch
            }
            val afterReply = ChessEngine.applyMove(nextState, reply)
            val replyMessage = "${ChessEngine.formatMoveAnnouncement(reply, afterReply, lang)} ${ChessStrings.puzzleFindCheckmateSuffix(lang)}"
            val replyCue = soundCueForMove(reply, afterReply)
            _uiState.update {
                it.copy(
                    gameState = afterReply,
                    history = it.history + nextState,
                    puzzleRemainingMoves = 1,
                    isComputerThinking = false,
                    lastAnnouncement = replyMessage
                )
            }
            emitFeedback(replyMessage, replyCue)
        }
    }

    private fun scheduleComputerTurn(difficulty: AiDifficulty, initialDelayMs: Long) {
        cancelEngineJob()
        _uiState.update { it.copy(isComputerThinking = true) }

        engineJob = viewModelScope.launch {
            delay(initialDelayMs)
            val snapshot = _uiState.value
            if (!isActive || snapshot.gameState.status.isGameOver) {
                _uiState.update { it.copy(isComputerThinking = false) }
                return@launch
            }
            val chosen = withContext(computeDispatcher) {
                ChessAi.chooseMove(snapshot.gameState, difficulty)
            }
            if (!isActive || chosen == null) {
                _uiState.update { it.copy(isComputerThinking = false) }
                return@launch
            }
            _uiState.update { it.copy(isComputerThinking = false) }
            commitMove(chosen)
        }
    }

    private fun launchDemoLoop() {
        engineJob = viewModelScope.launch {
            var isFirstMove = true
            while (isActive) {
                delay(if (isFirstMove) 1800L else demoMoveIntervalMs)
                isFirstMove = false

                val snapshot = _uiState.value
                if (!snapshot.isDemoRunning || snapshot.mode !is GameMode.Demo) break
                if (snapshot.gameState.status.isGameOver) {
                    _uiState.update { it.copy(isDemoRunning = false, isComputerThinking = false) }
                    break
                }

                _uiState.update { it.copy(isComputerThinking = true) }
                val chosen = withContext(computeDispatcher) {
                    ChessAi.chooseMove(
                        state = snapshot.gameState,
                        difficulty = AiDifficulty.MEDIUM,
                        recentPositionKeys = demoPositionCounts.toMap()
                    )
                }
                if (!isActive || !_uiState.value.isDemoRunning) {
                    _uiState.update { it.copy(isComputerThinking = false) }
                    break
                }
                if (chosen == null) {
                    _uiState.update { it.copy(isDemoRunning = false, isComputerThinking = false) }
                    break
                }

                val nextState = commitMove(chosen)
                val key = nextState.positionKey()
                demoPositionCounts[key] = (demoPositionCounts[key] ?: 0) + 1

                if (nextState.status.isGameOver) {
                    _uiState.update { it.copy(isDemoRunning = false, isComputerThinking = false) }
                    break
                }
            }
        }
    }

    /** Commits a validated legal move (human or AI) and speaks + plays distinct sound identically. */
    private fun commitMove(move: ChessMove): ChessState {
        val current = _uiState.value
        val nextState = ChessEngine.applyMove(current.gameState, move)
        val announcement = ChessEngine.formatMoveAnnouncement(move, nextState, lang)
        val cue = soundCueForMove(move, nextState)
        _uiState.update {
            it.copy(
                gameState = nextState,
                selectedSquare = null,
                legalMovesForSelection = emptyList(),
                pendingPromotion = null,
                history = it.history + current.gameState,
                isComputerThinking = false,
                lastAnnouncement = announcement
            )
        }
        emitFeedback(announcement, cue)
        return nextState
    }

    internal fun soundCueForMove(move: ChessMove, nextState: ChessState): SoundCue {
        return when (nextState.status) {
            is GameStatus.Checkmate -> SoundCue.CHECKMATE
            is GameStatus.Stalemate -> SoundCue.STALEMATE
            is GameStatus.DrawInsufficientMaterial,
            is GameStatus.DrawFiftyMove -> SoundCue.DRAW
            is GameStatus.Check -> SoundCue.CHECK
            is GameStatus.Active -> if (move.isCapture) SoundCue.CAPTURE else SoundCue.MOVE
        }
    }

    private fun cancelEngineJob() {
        engineJob?.cancel()
        engineJob = null
    }

    private fun recordAnnouncement(message: String) {
        _uiState.update { it.copy(lastAnnouncement = message) }
    }

    private fun emitFeedback(message: String, cue: SoundCue?, forceRepeat: Boolean = false) {
        _audioEvents.tryEmit(AudioFeedbackEvent(speech = message, cue = cue, forceRepeat = forceRepeat))
    }

    override fun onCleared() {
        cancelEngineJob()
        super.onCleared()
    }
}
