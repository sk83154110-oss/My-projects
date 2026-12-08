package com.accessible.chess

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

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
                assertTrue(
                    "Puzzle ${puzzle.id} (${puzzle.title}): key move must be mate in 1",
                    ChessPuzzleRepository.isMateInOneMove(state, keyMove!!)
                )
            } else {
                assertFalse(
                    "Puzzle ${puzzle.id} (${puzzle.title}): mate-in-2 should not have a mate-in-1",
                    legal.any { ChessPuzzleRepository.isMateInOneMove(state, it) }
                )
                assertTrue(
                    "Puzzle ${puzzle.id} (${puzzle.title}): key move must force mate in 2 against all replies",
                    ChessPuzzleRepository.isForcedMateInTwoMove(state, keyMove!!)
                )
            }

            // English hint hides target square.
            val hintEn = ChessPuzzleRepository.formatHintAnnouncement(state, puzzle, puzzle.mateIn, AppLanguage.ENGLISH)
            assertTrue(hintEn.startsWith("Hint."))
            assertTrue(hintEn.contains(keyFromSq.toSpoken()))
            assertFalse(hintEn.contains(keyToSq.toSpoken()))

            // Hindi hint hides target square too.
            val hintHi = ChessPuzzleRepository.formatHintAnnouncement(state, puzzle, puzzle.mateIn, AppLanguage.HINDI)
            assertTrue(hintHi.startsWith("संकेत।"))
            assertTrue(hintHi.contains(ChessStrings.squareSpoken(keyFromSq, AppLanguage.HINDI)))
            assertFalse(hintHi.contains(ChessStrings.squareSpoken(keyToSq, AppLanguage.HINDI)))
        }
    }

    @Test
    fun allSevenSynthesizedSoundCuesAreNonEmptyAndDistinct() {
        val buffers = SoundCue.entries.associateWith { ChessSoundSynthesizer.synthesize(it) }
        for ((cue, pcm) in buffers) {
            assertTrue("$cue buffer must not be empty", pcm.size > 1000)
            assertTrue("$cue buffer must contain non-zero signal", pcm.any { it != 0.toShort() })
        }
        val cues = SoundCue.entries
        for (i in cues.indices) {
            for (j in i + 1 until cues.size) {
                val a = buffers[cues[i]]!!
                val b = buffers[cues[j]]!!
                assertFalse(
                    "${cues[i]} and ${cues[j]} must have distinct waveforms",
                    a.contentEquals(b)
                )
            }
        }
    }

    @Test
    fun soundCueMappingDistinguishesCheckmateStalemateDrawCheckCaptureMove() {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalMs = 10L)
        val dummyMove = ChessMove(sq("e2"), sq("e4"), Piece(PieceColor.WHITE, PieceType.PAWN))
        val captureMove = dummyMove.copy(capturedPiece = Piece(PieceColor.BLACK, PieceType.PAWN), capturedSquare = sq("e4"))
        val base = ChessEngine.initialState()

        assertEquals(SoundCue.MOVE, vm.soundCueForMove(dummyMove, base.copy(status = GameStatus.Active)))
        assertEquals(SoundCue.CAPTURE, vm.soundCueForMove(captureMove, base.copy(status = GameStatus.Active)))
        assertEquals(SoundCue.CHECK, vm.soundCueForMove(dummyMove, base.copy(status = GameStatus.Check)))
        assertEquals(SoundCue.CHECKMATE, vm.soundCueForMove(dummyMove, base.copy(status = GameStatus.Checkmate(PieceColor.WHITE))))
        assertEquals(SoundCue.STALEMATE, vm.soundCueForMove(dummyMove, base.copy(status = GameStatus.Stalemate)))
        assertEquals(SoundCue.DRAW, vm.soundCueForMove(dummyMove, base.copy(status = GameStatus.DrawInsufficientMaterial)))
        assertEquals(SoundCue.DRAW, vm.soundCueForMove(dummyMove, base.copy(status = GameStatus.DrawFiftyMove)))
    }

    @Test
    fun hindiAnnouncementsActivateOnlyWhenHindiSelectedAndVoiceSupportsHindi() {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalMs = 10L)

        // Hindi requested without a Hindi-capable voice falls back to English.
        vm.onLanguageUpdated(AppLanguage.HINDI, activeVoiceName = "en-us-voice", supportsHindi = false)
        assertEquals(AppLanguage.ENGLISH, vm.uiState.value.effectiveLanguage)

        // Hindi requested with a Hindi-capable voice switches every announcement to Hindi Devanagari.
        vm.onLanguageUpdated(AppLanguage.HINDI, activeVoiceName = "hi-in-voice", supportsHindi = true)
        assertEquals(AppLanguage.HINDI, vm.uiState.value.effectiveLanguage)

        vm.startTwoPlayerGame()
        assertTrue(vm.uiState.value.lastAnnouncement.contains("सफ़ेद की चाल"))

        // Illegal move in Hindi.
        vm.onSquareTapped(sq("e2"))
        vm.onSquareTapped(sq("e5"))
        assertTrue(vm.uiState.value.lastAnnouncement.startsWith("अवैध चाल।"))

        // Legal move in Hindi.
        vm.onSquareTapped(sq("e4"))
        assertTrue(vm.uiState.value.lastAnnouncement.contains("सफ़ेद प्यादा ई 2 से ई 4"))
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
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalMs = 10L)
        vm.startPuzzles(0)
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
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalMs = 10L)
        val emitted = mutableListOf<AudioFeedbackEvent>()
        val job = launch { vm.audioEvents.collect { emitted.add(it) } }
        advanceUntilIdle()

        vm.openVsComputerSetup()
        vm.selectSetupColor(PieceColor.BLACK)
        vm.selectSetupDifficulty(AiDifficulty.HARD)
        vm.openSettings()
        vm.openStartMenu()
        advanceUntilIdle()

        assertTrue("Navigation/setup toggles must not emit redundant TTS over TalkBack", emitted.isEmpty())
        job.cancel()
    }
}
