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
    val lastAnnouncement: String = "Accessible Chess. Choose a game mode: Two players, Play vs computer, Computer vs computer demo, or Puzzles."
) {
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

    // ------------------------------------------------------------------------
    // Start Screen & Navigation
    // ------------------------------------------------------------------------

    fun openStartMenu() {
        cancelEngineJob()
        val message = "Main menu. Choose Two players, Play vs computer, Computer vs computer demo, or Puzzles."
        _uiState.update {
            it.copy(
                screen = AppScreen.Start,
                selectedSquare = null,
                legalMovesForSelection = emptyList(),
                pendingPromotion = null,
                isComputerThinking = false,
                isDemoRunning = false,
                lastAnnouncement = message
            )
        }
        emitFeedback(message, null)
    }

    fun startTwoPlayerGame() {
        cancelEngineJob()
        val message = "Two players. New game. White to move."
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

    fun openVsComputerSetup() {
        cancelEngineJob()
        val cur = _uiState.value
        val message = "Play versus computer. Choose White or Black, and choose Easy, Medium, or Hard difficulty. Currently ${cur.setupHumanColor.label}, ${cur.setupDifficulty.label}."
        _uiState.update {
            it.copy(
                screen = AppScreen.VsComputerSetup,
                isComputerThinking = false,
                isDemoRunning = false,
                lastAnnouncement = message
            )
        }
        emitFeedback(message, null)
    }

    fun selectSetupColor(color: PieceColor) {
        val message = "Side set to ${color.label}."
        _uiState.update { it.copy(setupHumanColor = color, lastAnnouncement = message) }
        emitFeedback(message, null)
    }

    fun selectSetupDifficulty(difficulty: AiDifficulty) {
        val message = "Difficulty set to ${difficulty.label}, depth ${difficulty.depth}."
        _uiState.update { it.copy(setupDifficulty = difficulty, lastAnnouncement = message) }
        emitFeedback(message, null)
    }

    fun confirmStartVsComputer() {
        val cur = _uiState.value
        startVsComputerGame(cur.setupHumanColor, cur.setupDifficulty)
    }

    fun startVsComputerGame(humanColor: PieceColor, difficulty: AiDifficulty) {
        cancelEngineJob()
        val initial = ChessEngine.initialState()
        val message = "Play versus computer, ${difficulty.label}. You play ${humanColor.label}. White to move."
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

        val message = "Computer versus computer demo started. White to move."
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
            val message = "Demo is already stopped."
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }
        cancelEngineJob()
        val message = "Demo stopped."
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
        val announcement = ChessPuzzleRepository.formatPuzzleStartAnnouncement(puzzle, safeIndex, state)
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
            val message = "Puzzle already solved. Tap Next puzzle."
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }
        if (cur.isComputerThinking) {
            val message = "Wait for the opponent's reply."
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }
        val hint = ChessPuzzleRepository.formatHintAnnouncement(
            state = cur.gameState,
            puzzle = cur.currentPuzzle,
            remainingMoves = cur.puzzleRemainingMoves
        )
        recordAnnouncement(hint)
        emitFeedback(hint, null)
    }

    // ------------------------------------------------------------------------
    // Board Interaction
    // ------------------------------------------------------------------------

    fun onSquareTapped(square: Square) {
        val current = _uiState.value
        val state = current.gameState

        if (current.mode is GameMode.Demo) {
            val message = if (current.isDemoRunning) {
                "Demo is running. Tap Stop demo to pause."
            } else {
                "Demo stopped. Tap New game to watch again, or Menu to choose another mode."
            }
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }

        if (current.isComputerThinking) {
            val message = "Wait for the computer to move."
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }

        if (current.mode is GameMode.VsComputer && state.turn != current.mode.humanColor) {
            val message = "Wait for the computer to move."
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }

        if (current.mode is GameMode.Puzzles && current.puzzleSolved) {
            val message = "Puzzle already solved. Tap Next puzzle or New game."
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }

        if (state.status.isGameOver) {
            val message = "Illegal move. The game is over. Tap new game or undo."
            recordAnnouncement(message)
            emitFeedback(message, SoundCue.ILLEGAL)
            return
        }

        val selected = current.selectedSquare
        val tappedPiece = state.pieceAt(square)

        // Case 1: No piece selected yet.
        if (selected == null) {
            if (tappedPiece == null) {
                val message = "${square.toSpoken()} is empty. ${state.turn.capitalized()} to move."
                recordAnnouncement(message)
                emitFeedback(message, null)
                return
            }
            if (tappedPiece.color != state.turn) {
                val message = "Illegal move. ${square.toSpoken()} has a ${tappedPiece.spokenName()}. It is ${state.turn.label}'s turn."
                recordAnnouncement(message)
                emitFeedback(message, SoundCue.ILLEGAL)
                return
            }
            val moves = ChessEngine.legalMovesFrom(state, square)
            val distinctTargets = moves.map { it.to }.distinct().size
            val moveSummary = when (distinctTargets) {
                0 -> "No legal moves."
                1 -> "1 legal move."
                else -> "$distinctTargets legal moves."
            }
            val message = "${tappedPiece.spokenName().replaceFirstChar { it.uppercase() }} on ${square.toSpoken()} selected. $moveSummary"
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
            val pieceName = state.pieceAt(selected)?.spokenName()?.replaceFirstChar { it.uppercase() } ?: "Piece"
            val message = "$pieceName on ${selected.toSpoken()} deselected."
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
                val message = "Pawn promotion on ${square.toSpoken()}. Choose queen, rook, bishop, or knight."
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
        val reason = ChessEngine.explainIllegalMove(state, selected, square)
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
        val message = "Promotion canceled. ${_uiState.value.gameState.turn.capitalized()} to move."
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
            val message = "Undo is not available in demo mode."
            recordAnnouncement(message)
            emitFeedback(message, SoundCue.ILLEGAL)
            return
        }

        cancelEngineJob()

        if (current.mode is GameMode.Puzzles) {
            if (current.history.isEmpty()) {
                val message = "Nothing to undo."
                recordAnnouncement(message)
                emitFeedback(message, SoundCue.ILLEGAL)
                return
            }
            startPuzzles(current.puzzleIndex)
            return
        }

        if (current.history.isEmpty()) {
            val message = "Nothing to undo."
            recordAnnouncement(message)
            emitFeedback(message, SoundCue.ILLEGAL)
            return
        }

        var remainingHistory = current.history
        var restored = remainingHistory.last()
        remainingHistory = remainingHistory.dropLast(1)

        // In Play vs Computer, undo back to the human's turn so the computer does not immediately replay.
        if (current.mode is GameMode.VsComputer) {
            while (restored.turn != current.mode.humanColor && remainingHistory.isNotEmpty()) {
                restored = remainingHistory.last()
                remainingHistory = remainingHistory.dropLast(1)
            }
        }

        val statusSuffix = if (restored.status is GameStatus.Check) {
            "${restored.turn.capitalized()} is in check."
        } else {
            "${restored.turn.capitalized()} to move."
        }
        val message = "Move undone. $statusSuffix"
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
        emitFeedback(_uiState.value.lastAnnouncement, null)
    }

    fun onReadMyPieces() {
        val cur = _uiState.value
        val state = cur.gameState
        val color = when (val mode = cur.mode) {
            is GameMode.VsComputer -> mode.humanColor
            else -> state.turn
        }
        val piecesText = ChessEngine.describePiecesForColor(state, color)
        val checkSuffix = if (ChessEngine.isKingInCheck(state.board, color)) {
            " Your king is in check."
        } else {
            ""
        }
        val message = "$piecesText$checkSuffix"
        recordAnnouncement(message)
        emitFeedback(message, null)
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
            // Piece stays put on a wrong puzzle move.
            val goal = if (remaining == 1) "is not checkmate" else "does not force checkmate in two"
            val actor = move.piece.spokenName().replaceFirstChar { it.uppercase() }
            val message = "Wrong move. $actor ${move.from.toSpoken()} to ${move.to.toSpoken()} $goal. Try again or tap Hint."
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
        val baseAnnouncement = ChessEngine.formatMoveAnnouncement(move, nextState)
        val cue = soundCueForMove(move, nextState)

        if (nextState.status is GameStatus.Checkmate) {
            val message = "$baseAnnouncement Puzzle solved!"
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

        // First move of a mate-in-two puzzle succeeded — play opponent's defense reply.
        val goodMessage = "Good move! $baseAnnouncement"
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
            val replyMessage = "${ChessEngine.formatMoveAnnouncement(reply, afterReply)} Find checkmate."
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

    /** Commits a validated legal move (human or AI) and speaks + plays tones identically. */
    private fun commitMove(move: ChessMove): ChessState {
        val current = _uiState.value
        val nextState = ChessEngine.applyMove(current.gameState, move)
        val announcement = ChessEngine.formatMoveAnnouncement(move, nextState)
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

    private fun soundCueForMove(move: ChessMove, nextState: ChessState): SoundCue {
        return when (nextState.status) {
            is GameStatus.Checkmate -> SoundCue.CHECKMATE
            is GameStatus.Check -> SoundCue.CHECK
            else -> if (move.isCapture) SoundCue.CAPTURE else SoundCue.MOVE
        }
    }

    private fun cancelEngineJob() {
        engineJob?.cancel()
        engineJob = null
    }

    private fun recordAnnouncement(message: String) {
        _uiState.update { it.copy(lastAnnouncement = message) }
    }

    private fun emitFeedback(message: String, cue: SoundCue?) {
        _audioEvents.tryEmit(AudioFeedbackEvent(speech = message, cue = cue))
    }

    override fun onCleared() {
        cancelEngineJob()
        super.onCleared()
    }
}
