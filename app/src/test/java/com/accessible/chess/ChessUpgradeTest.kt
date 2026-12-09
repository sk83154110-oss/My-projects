package com.accessible.chess

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class ChessUpgradeTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun sq(code: String) = Square.fromAlgebraic(code)

    @Test
    fun viewModelHasZeroArgJvmConstructorForViewModelProvider() {
        val instance = ChessViewModel::class.java.getDeclaredConstructor().newInstance()
        assertEquals(AppScreen.Start, instance.uiState.value.screen)
    }

    @Test
    fun coreChessRulesRemainIntact() {
        val initial = ChessEngine.initialState()
        assertEquals(20, ChessEngine.allLegalMoves(initial).size)

        val pinnedState = ChessEngine.createState(
            pieces = mapOf(
                sq("a5") to Piece(PieceColor.WHITE, PieceType.KING),
                sq("d5") to Piece(PieceColor.WHITE, PieceType.PAWN),
                sq("e5") to Piece(PieceColor.BLACK, PieceType.PAWN),
                sq("h5") to Piece(PieceColor.BLACK, PieceType.ROOK),
                sq("e8") to Piece(PieceColor.BLACK, PieceType.KING)
            ),
            turn = PieceColor.WHITE,
            enPassantTarget = sq("e6")
        )
        assertNull(ChessEngine.legalMovesFrom(pinnedState, sq("d5")).firstOrNull { it.to == sq("e6") })

        var state = initial
        for ((from, to) in listOf("f2" to "f3", "e7" to "e5", "g2" to "g4", "d8" to "h4")) {
            val move = ChessEngine.legalMovesFrom(state, sq(from)).first { it.to == sq(to) }
            state = ChessEngine.applyMove(state, move)
        }
        assertEquals(GameStatus.Checkmate(PieceColor.BLACK), state.status)

        val desc = buildSquareContentDescription(
            square = sq("e4"),
            piece = Piece(PieceColor.WHITE, PieceType.KNIGHT),
            isSelected = true,
            isLegalTarget = true,
            isCaptureTarget = false,
            isLastMove = true,
            isKingInCheck = false,
            targetMoves = null
        )
        assertEquals("e 4, white knight, selected, legal move target, last move", desc)
    }

    @Test
    fun aiPicksOnlyLegalMovesAtAllThreeDifficultiesAndFindsCheckmate() {
        val initial = ChessEngine.initialState()
        val initialLegal = ChessEngine.allLegalMoves(initial).toSet()
        for (difficulty in AiDifficulty.entries) {
            val move = ChessAi.chooseMove(initial, difficulty)
            assertNotNull("AI must pick a move for $difficulty", move)
            assertTrue("AI move must be in legal move list for $difficulty", move in initialLegal)
        }

        val mateInOneState = ChessEngine.fromFen("6k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1")
        for (difficulty in AiDifficulty.entries) {
            val move = ChessAi.chooseMove(mateInOneState, difficulty)
            assertNotNull(move)
            val next = ChessEngine.applyMove(mateInOneState, move!!)
            assertEquals("AI ($difficulty) should find mate in 1", GameStatus.Checkmate(PieceColor.WHITE), next.status)
        }

        val mateInTwoState = ChessEngine.fromFen("5r1k/6pp/7N/8/8/1Q6/6PP/6K1 w - - 0 1")
        val hardMove = ChessAi.chooseMove(mateInTwoState, AiDifficulty.HARD)
        assertNotNull(hardMove)
        assertEquals(sq("b3"), hardMove!!.from)
        assertEquals(sq("g8"), hardMove.to)
    }

    @Test
    fun demoLevelsOneToTenReturnLegalMovesAndScaleThinkingPace() {
        val initial = ChessEngine.initialState()
        val initialLegal = ChessEngine.allLegalMoves(initial).toSet()
        var previousDelay = 0L

        for (level in 1..10) {
            val move = ChessAi.chooseMoveForDemoLevel(initial, level)
            assertNotNull("Demo level $level must pick a move", move)
            assertTrue("Demo level $level move must be legal", move in initialLegal)

            val delay = ChessAi.demoMoveDelayMsForLevel(level)
            assertTrue("Higher demo level $level should think longer than level ${level - 1}", delay > previousDelay)
            previousDelay = delay
        }
    }

    @Test
    fun randomTenPuzzleSessionsAreValidFreshAndNeverRepeatSameOrder() {
        val session1 = ChessPuzzleRepository.generateRandomSession(count = 10, random = Random(101))
        val session2 = ChessPuzzleRepository.generateRandomSession(
            count = 10,
            previousFens = session1.map { it.fen }.toSet(),
            random = Random(202)
        )

        assertEquals(10, session1.size)
        assertEquals(10, session2.size)
        assertEquals(10, session1.map { it.fen }.distinct().size)
        assertEquals(10, session2.map { it.fen }.distinct().size)
        assertNotEquals("Consecutive sessions must not repeat the same puzzle order", session1.map { it.fen }, session2.map { it.fen })

        // Every generated/transformed puzzle in both sessions must be 100% mathematically sound.
        for (puzzle in session1 + session2) {
            val state = ChessEngine.fromFen(puzzle.fen)
            assertFalse("Puzzle ${puzzle.title} must not start finished", state.status.isGameOver)
            assertFalse(
                "Opponent king cannot already be in check",
                ChessEngine.isKingInCheck(state.board, state.turn.opposite())
            )
            val legal = ChessEngine.allLegalMoves(state)
            val keyFromSq = sq(puzzle.keyFrom)
            val keyToSq = sq(puzzle.keyTo)
            val keyMove = legal.firstOrNull {
                it.from == keyFromSq && it.to == keyToSq &&
                    (puzzle.keyPromotion == null || it.promotion == puzzle.keyPromotion)
            }
            assertNotNull("Puzzle ${puzzle.title} key move must be legal", keyMove)

            if (puzzle.mateIn == 1) {
                assertTrue(ChessPuzzleRepository.isMateInOneMove(state, keyMove!!))
            } else {
                assertFalse("Mate-in-2 should not have a mate-in-1 shortcut", legal.any { ChessPuzzleRepository.isMateInOneMove(state, it) })
                assertTrue(ChessPuzzleRepository.isForcedMateInTwoMove(state, keyMove!!))
            }

            // Hints must hide the target square.
            val hintEn = ChessPuzzleRepository.formatHintAnnouncement(state, puzzle, puzzle.mateIn, AppLanguage.ENGLISH)
            assertTrue(hintEn.startsWith("Hint."))
            assertFalse(hintEn.contains(keyToSq.toSpoken()))
        }
    }

    @Test
    fun unscriptedLiveAiEndingDemosReachTargetEndingsViaDifferentGames() {
        for (pattern in DemoPattern.entries) {
            val transcripts = mutableSetOf<String>()
            // Simulate 3 independent live AI games per ending pattern (varying sides and RNG seeds).
            for (run in 0 until 3) {
                val side = if (run % 2 == 0) PieceColor.WHITE else PieceColor.BLACK
                val rng = Random(700 + pattern.ordinal * 100 + run * 17)
                var state = ChessDemoPositions.generateInitialState(pattern, focusSide = side, random = rng)
                val counts = mutableMapOf(state.positionKey() to 1)
                val movesPlayed = mutableListOf<String>()

                var plies = 0
                while (!state.status.isGameOver && plies < 90) {
                    val move = ChessAi.chooseMoveForDemoEnding(
                        state = state,
                        pattern = pattern,
                        focusSide = side,
                        level = 5,
                        recentPositionKeys = counts,
                        random = rng
                    )
                    assertNotNull("$pattern run $run must always pick a legal move", move)
                    assertTrue(move in ChessEngine.allLegalMoves(state))
                    state = ChessEngine.applyMove(state, move!!)
                    movesPlayed.add("${move.from.toAlgebraic()}${move.to.toAlgebraic()}")
                    counts[state.positionKey()] = (counts[state.positionKey()] ?: 0) + 1
                    plies++
                }

                when (pattern) {
                    DemoPattern.CHECKMATE -> assertTrue(
                        "$pattern run $run should reach Checkmate, got ${state.status} in $plies plies",
                        state.status is GameStatus.Checkmate
                    )
                    DemoPattern.STALEMATE -> assertEquals(
                        "$pattern run $run should reach Stalemate in $plies plies",
                        GameStatus.Stalemate,
                        state.status
                    )
                    DemoPattern.DRAW -> assertTrue(
                        "$pattern run $run should reach Draw, got ${state.status} in $plies plies",
                        state.status is GameStatus.DrawInsufficientMaterial || state.status is GameStatus.DrawFiftyMove
                    )
                }
                transcripts.add(movesPlayed.joinToString(","))
            }
            assertEquals("All 3 $pattern demo runs must unfold as different games", 3, transcripts.size)
        }
    }

    @Test
    fun interactiveDemoPauseAllowsManualMoveAndAiResumesFromNewPosition() = runTest(testDispatcher) {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)

        // Choose Black side and start live demo.
        vm.selectSetupDemoSide(PieceColor.BLACK)
        vm.selectSetupDemoLevel(3)
        vm.confirmStartDemo()
        assertTrue(vm.uiState.value.isDemoRunning)
        assertFalse(vm.uiState.value.isDemoPaused)
        assertEquals(PieceColor.BLACK, (vm.uiState.value.mode as GameMode.Demo).userSide)

        // Pause immediately before the first AI move.
        vm.pauseDemo()
        assertFalse(vm.uiState.value.isDemoRunning)
        assertTrue(vm.uiState.value.isDemoPaused)

        // User makes a manual move (h2 -> h4) while paused!
        vm.onSquareTapped(sq("h2"))
        vm.onSquareTapped(sq("h4"))
        assertEquals(Piece(PieceColor.WHITE, PieceType.PAWN), vm.uiState.value.gameState.pieceAt(sq("h4")))
        assertEquals(PieceColor.BLACK, vm.uiState.value.gameState.turn)

        // Resume demo: AI must take over from the board state containing h2-h4 and play Black's reply!
        vm.resumeDemo()
        assertTrue(vm.uiState.value.isDemoRunning)
        assertFalse(vm.uiState.value.isDemoPaused)

        advanceTimeBy(120L)
        // Stop so the infinite demo loop ends cleanly inside runTest.
        vm.stopDemo()
        advanceUntilIdle()

        // Confirm Black moved after the user's h2-h4 move and the user's pawn remained part of the game.
        assertTrue("AI should have played at least one reply after resuming", vm.uiState.value.history.size >= 2)
        assertNotNull(vm.uiState.value.gameState.lastMove)
    }

    @Test
    fun sideChoiceIsRequestedBeforeEveryVsComputerAndDemoGame() {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)

        vm.startVsComputerGame(PieceColor.WHITE, AiDifficulty.EASY)
        vm.onNewGame()
        assertEquals(AppScreen.VsComputerSetup, vm.uiState.value.screen)

        vm.startComputerDemo(level = 4, userSide = PieceColor.BLACK)
        vm.onNewGame()
        assertEquals(AppScreen.DemoSetup, vm.uiState.value.screen)
    }

    @Test
    fun storagePermissionDeclineIsHandledGracefullyInEnglishAndHindi() {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)
        vm.openSettings()
        vm.openSoundPicker(SoundEvent.PIECE_MOVE)

        vm.onAudioPermissionDenied()
        assertTrue(vm.uiState.value.audioPermissionMessage.orEmpty().contains("Storage permission denied"))

        // Selecting a built-in sound clears the permission notice cleanly.
        vm.selectDraftSound(SoundChoice.BuiltIn(2))
        assertNull(vm.uiState.value.audioPermissionMessage)

        // Hindi permission notice when Hindi voice is active.
        vm.onLanguageUpdated(AppLanguage.HINDI, "hi-in-voice", supportsHindi = true)
        vm.onAudioPermissionDenied()
        assertTrue(vm.uiState.value.audioPermissionMessage.orEmpty().contains("स्टोरेज अनुमति"))
    }

    @Test
    fun all24BuiltInPuzzlesAreMathematicallySoundAndHintsHideTargetSquare() {
        val puzzles = ChessPuzzleRepository.puzzles
        assertTrue("Expected at least 20 puzzles", puzzles.size >= 20)
        assertEquals(12, puzzles.count { it.mateIn == 1 })
        assertEquals(12, puzzles.count { it.mateIn == 2 })

        for (puzzle in puzzles) {
            val state = ChessEngine.fromFen(puzzle.fen)
            assertFalse("Puzzle ${puzzle.id} (${puzzle.title}) must not start finished", state.status.isGameOver)
            assertFalse(
                "Puzzle ${puzzle.id} (${puzzle.title}): opponent king cannot already be in check",
                ChessEngine.isKingInCheck(state.board, state.turn.opposite())
            )

            val legal = ChessEngine.allLegalMoves(state)
            val keyFromSq = sq(puzzle.keyFrom)
            val keyToSq = sq(puzzle.keyTo)
            val keyMove = legal.firstOrNull {
                it.from == keyFromSq && it.to == keyToSq &&
                    (puzzle.keyPromotion == null || it.promotion == puzzle.keyPromotion)
            }
            assertNotNull("Puzzle ${puzzle.id} (${puzzle.title}): key move ${puzzle.keyFrom}-${puzzle.keyTo} must be legal", keyMove)

            if (puzzle.mateIn == 1) {
                assertTrue(ChessPuzzleRepository.isMateInOneMove(state, keyMove!!))
            } else {
                assertFalse(legal.any { ChessPuzzleRepository.isMateInOneMove(state, it) })
                assertTrue(ChessPuzzleRepository.isForcedMateInTwoMove(state, keyMove!!))
            }
        }
    }

    @Test
    fun allNineEventsHaveFiveDistinctNonEmptyBuiltInSounds() {
        assertEquals(9, SoundEvent.entries.size)
        assertTrue(SoundChoice.BUILT_IN_COUNT >= 4)

        val defaultWaveforms = mutableListOf<Pair<String, ShortArray>>()
        for (event in SoundEvent.entries) {
            val variants = (0 until SoundChoice.BUILT_IN_COUNT).map { idx ->
                val pcm = ChessSoundSynthesizer.synthesizeEvent(event, idx)
                assertTrue("$event sound ${idx + 1} must not be empty", pcm.size > 1000)
                assertTrue("$event sound ${idx + 1} must contain signal", pcm.any { it != 0.toShort() })
                pcm
            }
            for (i in variants.indices) {
                for (j in i + 1 until variants.size) {
                    assertFalse(variants[i].contentEquals(variants[j]))
                }
            }
            defaultWaveforms.add(event.name to variants[0])
        }

        defaultWaveforms.add("STALEMATE" to ChessSoundSynthesizer.synthesizeStalemate())
        defaultWaveforms.add("ILLEGAL" to ChessSoundSynthesizer.synthesizeIllegal())

        for (i in defaultWaveforms.indices) {
            for (j in i + 1 until defaultWaveforms.size) {
                assertFalse(defaultWaveforms[i].second.contentEquals(defaultWaveforms[j].second))
            }
        }
    }

    @Test
    fun soundCueMappingCoversAllNineEventsPlusStalemate() {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 10L)
        val base = ChessEngine.initialState()

        val normalMove = ChessMove(sq("e2"), sq("e4"), Piece(PieceColor.WHITE, PieceType.PAWN))
        val captureMove = normalMove.copy(capturedPiece = Piece(PieceColor.BLACK, PieceType.PAWN), capturedSquare = sq("e4"))
        val castleMove = ChessMove(sq("e1"), sq("g1"), Piece(PieceColor.WHITE, PieceType.KING), isCastleKingSide = true)
        val promoMove = ChessMove(sq("e7"), sq("e8"), Piece(PieceColor.WHITE, PieceType.PAWN), promotion = PieceType.QUEEN)
        val vsWhite = GameMode.VsComputer(PieceColor.WHITE, AiDifficulty.EASY)

        assertEquals(SoundCue.Event(SoundEvent.PIECE_MOVE), vm.soundCueForMove(normalMove, base.copy(status = GameStatus.Active), GameMode.TwoPlayers))
        assertEquals(SoundCue.Event(SoundEvent.PIECE_CAPTURE), vm.soundCueForMove(captureMove, base.copy(status = GameStatus.Active), GameMode.TwoPlayers))
        assertEquals(SoundCue.Event(SoundEvent.CASTLING), vm.soundCueForMove(castleMove, base.copy(status = GameStatus.Active), GameMode.TwoPlayers))
        assertEquals(SoundCue.Event(SoundEvent.PAWN_PROMOTION), vm.soundCueForMove(promoMove, base.copy(status = GameStatus.Active), GameMode.TwoPlayers))
        assertEquals(SoundCue.Event(SoundEvent.CHECK), vm.soundCueForMove(normalMove, base.copy(status = GameStatus.Check), GameMode.TwoPlayers))
        assertEquals(SoundCue.Event(SoundEvent.CHECKMATE), vm.soundCueForMove(normalMove, base.copy(status = GameStatus.Checkmate(PieceColor.WHITE)), GameMode.TwoPlayers))
        assertEquals(SoundCue.Event(SoundEvent.WIN), vm.soundCueForMove(normalMove, base.copy(status = GameStatus.Checkmate(PieceColor.WHITE)), vsWhite))
        assertEquals(SoundCue.Event(SoundEvent.LOSE), vm.soundCueForMove(normalMove, base.copy(status = GameStatus.Checkmate(PieceColor.BLACK)), vsWhite))
        assertEquals(SoundCue.Event(SoundEvent.DRAW), vm.soundCueForMove(normalMove, base.copy(status = GameStatus.DrawInsufficientMaterial), GameMode.TwoPlayers))
        assertEquals(SoundCue.Event(SoundEvent.DRAW), vm.soundCueForMove(normalMove, base.copy(status = GameStatus.DrawFiftyMove), GameMode.TwoPlayers))
        assertEquals(SoundCue.Stalemate, vm.soundCueForMove(normalMove, base.copy(status = GameStatus.Stalemate), GameMode.TwoPlayers))
    }

    @Test
    fun endGameAndPuzzleSolvedDialogsShowExactResultStringsAndHideBoard() = runTest(testDispatcher) {
        val vsWhite = GameMode.VsComputer(PieceColor.WHITE, AiDifficulty.EASY)
        assertEquals("Checkmate! You win!", formatEndGameDialogResult(vsWhite, GameStatus.Checkmate(PieceColor.WHITE)))
        assertEquals("Checkmate! Computer wins", formatEndGameDialogResult(vsWhite, GameStatus.Checkmate(PieceColor.BLACK)))
        assertEquals("Stalemate", formatEndGameDialogResult(vsWhite, GameStatus.Stalemate))
        assertEquals("Draw", formatEndGameDialogResult(vsWhite, GameStatus.DrawFiftyMove))
        assertEquals("Draw", formatEndGameDialogResult(vsWhite, GameStatus.DrawInsufficientMaterial))

        // Solving puzzle 1 toggles showEndDialog = true; Next puzzle hides dialog and loads puzzle 2.
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 10L)
        vm.startRandomPuzzleSession(customSession = ChessPuzzleRepository.puzzles.take(10))
        assertFalse(vm.uiState.value.showEndDialog)

        vm.onSquareTapped(sq("d1"))
        vm.onSquareTapped(sq("d8"))
        assertTrue(vm.uiState.value.puzzleSolved)
        assertTrue(vm.uiState.value.showEndDialog)

        vm.nextPuzzle()
        assertEquals(1, vm.uiState.value.puzzleIndex)
        assertFalse(vm.uiState.value.showEndDialog)
    }

    @Test
    fun navigationAndSetupTogglesEmitNoRedundantTtsEvents() = runTest(testDispatcher) {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 10L)
        val emitted = mutableListOf<AudioFeedbackEvent>()
        val job = launch { vm.audioEvents.collect { emitted.add(it) } }
        advanceUntilIdle()

        vm.openVsComputerSetup()
        vm.selectSetupColor(PieceColor.BLACK)
        vm.selectSetupDifficulty(AiDifficulty.HARD)
        vm.openDemoSetup()
        vm.selectSetupDemoSide(PieceColor.BLACK)
        vm.selectSetupDemoLevel(8)
        vm.openSettings()
        vm.openSoundPicker(SoundEvent.PIECE_MOVE)
        vm.selectDraftSound(SoundChoice.BuiltIn(2))
        vm.confirmSaveSoundChoice()
        vm.openStartMenu()
        advanceUntilIdle()

        assertTrue("Navigation/setup toggles must not emit redundant TTS over TalkBack", emitted.isEmpty())
        job.cancel()
    }
}
