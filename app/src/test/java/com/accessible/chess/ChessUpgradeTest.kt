package com.accessible.chess

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
        // Initial 20 legal moves
        val initial = ChessEngine.initialState()
        assertEquals(20, ChessEngine.allLegalMoves(initial).size)

        // En passant horizontal pin rejected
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

        // Fool's mate
        var state = initial
        for ((from, to) in listOf("f2" to "f3", "e7" to "e5", "g2" to "g4", "d8" to "h4")) {
            val move = ChessEngine.legalMovesFrom(state, sq(from)).first { it.to == sq(to) }
            state = ChessEngine.applyMove(state, move)
        }
        assertEquals(GameStatus.Checkmate(PieceColor.BLACK), state.status)

        // TalkBack contentDescription format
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

        // Depth 1, 2, 3 all find back-rank mate-in-1
        val mateInOneState = ChessEngine.fromFen("6k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1")
        for (difficulty in AiDifficulty.entries) {
            val move = ChessAi.chooseMove(mateInOneState, difficulty)
            assertNotNull(move)
            val next = ChessEngine.applyMove(mateInOneState, move!!)
            assertEquals("AI ($difficulty) should find mate in 1", GameStatus.Checkmate(PieceColor.WHITE), next.status)
        }

        // Hard (depth 3) finds forced mate-in-2 (Philidor smothered mate: Qb3-g8+)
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
                // Verify no mate-in-1 shortcut exists in mate-in-2 puzzles
                assertFalse(
                    "Puzzle ${puzzle.id} (${puzzle.title}): mate-in-2 should not have a mate-in-1",
                    legal.any { ChessPuzzleRepository.isMateInOneMove(state, it) }
                )
                assertTrue(
                    "Puzzle ${puzzle.id} (${puzzle.title}): key move must force mate in 2 against all replies",
                    ChessPuzzleRepository.isForcedMateInTwoMove(state, keyMove!!)
                )
            }

            // Hint must speak the moving piece & origin square, never the target square
            val hint = ChessPuzzleRepository.formatHintAnnouncement(state, puzzle, puzzle.mateIn)
            assertTrue("Hint for puzzle ${puzzle.id} should start with Hint.", hint.startsWith("Hint."))
            assertTrue("Hint for puzzle ${puzzle.id} should mention origin ${keyFromSq.toSpoken()}", hint.contains(keyFromSq.toSpoken()))
            assertFalse("Hint for puzzle ${puzzle.id} must NOT reveal target ${keyToSq.toSpoken()}", hint.contains(keyToSq.toSpoken()))
        }
    }

    @Test
    fun puzzleWrongMoveKeepsPieceInPlaceAndCorrectMateInTwoSolves() = runTest(testDispatcher) {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalMs = 10L)

        // Start Puzzle 1 (Back Rank Mate: Rd1-d8#)
        vm.startPuzzles(0)
        assertEquals(AppScreen.Board, vm.uiState.value.screen)
        assertTrue(vm.uiState.value.lastAnnouncement.contains("Puzzle 1"))

        // Wrong legal move: Rd1-d2 leaves rook on d1
        vm.onSquareTapped(sq("d1"))
        vm.onSquareTapped(sq("d2"))
        assertEquals(Piece(PieceColor.WHITE, PieceType.ROOK), vm.uiState.value.gameState.pieceAt(sq("d1")))
        assertNull(vm.uiState.value.gameState.pieceAt(sq("d2")))
        assertTrue(vm.uiState.value.lastAnnouncement.startsWith("Wrong move."))

        // Hint names the rook on d 1, not d 8
        vm.requestPuzzleHint()
        assertTrue(vm.uiState.value.lastAnnouncement.contains("d 1"))
        assertFalse(vm.uiState.value.lastAnnouncement.contains("d 8"))

        // Winning move Rd1-d8# solves Puzzle 1
        vm.onSquareTapped(sq("d1"))
        vm.onSquareTapped(sq("d8"))
        assertTrue(vm.uiState.value.puzzleSolved)
        assertEquals(GameStatus.Checkmate(PieceColor.WHITE), vm.uiState.value.gameState.status)

        // Mate-in-2 puzzle (#13: Back Rank Deflection, 1. Qxd8+ Rxd8 2. Rxd8#)
        vm.startPuzzles(12)
        vm.onSquareTapped(sq("d2"))
        vm.onSquareTapped(sq("d8"))
        advanceUntilIdle()
        // Black replied Rc8xd8; now White plays Rd1xd8#
        assertEquals(Piece(PieceColor.BLACK, PieceType.ROOK), vm.uiState.value.gameState.pieceAt(sq("d8")))
        assertEquals(1, vm.uiState.value.puzzleRemainingMoves)

        vm.onSquareTapped(sq("d1"))
        vm.onSquareTapped(sq("d8"))
        assertTrue(vm.uiState.value.puzzleSolved)
        assertEquals(GameStatus.Checkmate(PieceColor.WHITE), vm.uiState.value.gameState.status)
    }

    @Test
    fun vsComputerAsBlackTriggersAiFirstMoveAndDemoStopsCleanly() = runTest(testDispatcher) {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalMs = 50L)

        // Play vs computer as Black (Easy, depth 1) — computer moves first as White
        vm.openVsComputerSetup()
        vm.selectSetupColor(PieceColor.BLACK)
        vm.selectSetupDifficulty(AiDifficulty.EASY)
        vm.confirmStartVsComputer()
        advanceUntilIdle()
        assertEquals(PieceColor.BLACK, vm.uiState.value.gameState.turn)
        assertNotNull(vm.uiState.value.gameState.lastMove)

        // Start demo and stop it cleanly
        vm.startComputerDemo()
        assertTrue(vm.uiState.value.isDemoRunning)
        vm.stopDemo()
        assertFalse(vm.uiState.value.isDemoRunning)
        assertEquals("Demo stopped.", vm.uiState.value.lastAnnouncement)
    }
}
