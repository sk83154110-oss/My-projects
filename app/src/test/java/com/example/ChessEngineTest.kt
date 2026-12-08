package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessEngineTest {

    private fun sq(code: String) = Square.fromAlgebraic(code)

    @Test
    fun initialPositionHas20LegalMoves() {
        val state = ChessEngine.initialState()
        assertEquals(20, ChessEngine.allLegalMoves(state).size)
        assertEquals(GameStatus.Active, state.status)
    }

    @Test
    fun enPassantCaptureWorksAndRespectsHorizontalPin() {
        // Normal en passant: White pawn e5 captures Black pawn that just moved d7->d5.
        var state = ChessEngine.createState(
            pieces = mapOf(
                sq("e1") to Piece(PieceColor.WHITE, PieceType.KING),
                sq("e8") to Piece(PieceColor.BLACK, PieceType.KING),
                sq("e5") to Piece(PieceColor.WHITE, PieceType.PAWN),
                sq("d7") to Piece(PieceColor.BLACK, PieceType.PAWN)
            ),
            turn = PieceColor.BLACK
        )
        val d7d5 = ChessEngine.legalMovesFrom(state, sq("d7")).first { it.to == sq("d5") }
        state = ChessEngine.applyMove(state, d7d5)
        assertEquals(sq("d6"), state.enPassantTarget)

        val epMove = ChessEngine.legalMovesFrom(state, sq("e5")).firstOrNull { it.to == sq("d6") }
        assertTrue("En passant should be legal", epMove != null && epMove.isEnPassant)
        val afterEp = ChessEngine.applyMove(state, epMove!!)
        assertNull(afterEp.pieceAt(sq("d5")))
        assertEquals(Piece(PieceColor.WHITE, PieceType.PAWN), afterEp.pieceAt(sq("d6")))

        // Horizontal pin: White King on a5, White Pawn on d5, Black Pawn on e5 (just moved e7->e5), Black Rook on h5.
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
        val pinnedEp = ChessEngine.legalMovesFrom(pinnedState, sq("d5")).firstOrNull { it.to == sq("e6") }
        assertNull("En passant exposing king to rook pin must be illegal", pinnedEp)
    }

    @Test
    fun castlingChecksAllLegalityConditions() {
        // Both sides legal when path is empty and unattacked.
        val openState = ChessEngine.createState(
            pieces = mapOf(
                sq("e1") to Piece(PieceColor.WHITE, PieceType.KING),
                sq("h1") to Piece(PieceColor.WHITE, PieceType.ROOK),
                sq("a1") to Piece(PieceColor.WHITE, PieceType.ROOK),
                sq("e8") to Piece(PieceColor.BLACK, PieceType.KING)
            ),
            turn = PieceColor.WHITE,
            castlingRights = CastlingRights(true, true, false, false)
        )
        val kingMoves = ChessEngine.legalMovesFrom(openState, sq("e1"))
        assertTrue(kingMoves.any { it.to == sq("g1") && it.isCastleKingSide })
        assertTrue(kingMoves.any { it.to == sq("c1") && it.isCastleQueenSide })

        // Execute queenside castling and verify king + rook placement.
        val afterQueenCastle = ChessEngine.applyMove(openState, kingMoves.first { it.isCastleQueenSide })
        assertEquals(Piece(PieceColor.WHITE, PieceType.KING), afterQueenCastle.pieceAt(sq("c1")))
        assertEquals(Piece(PieceColor.WHITE, PieceType.ROOK), afterQueenCastle.pieceAt(sq("d1")))
        assertNull(afterQueenCastle.pieceAt(sq("a1")))

        // Blocked transit square attack prevents castling kingside with clear reason.
        val attackedTransit = ChessEngine.createState(
            pieces = mapOf(
                sq("e1") to Piece(PieceColor.WHITE, PieceType.KING),
                sq("h1") to Piece(PieceColor.WHITE, PieceType.ROOK),
                sq("f8") to Piece(PieceColor.BLACK, PieceType.ROOK),
                sq("e8") to Piece(PieceColor.BLACK, PieceType.KING)
            ),
            turn = PieceColor.WHITE,
            castlingRights = CastlingRights(true, false, false, false)
        )
        assertFalse(ChessEngine.legalMovesFrom(attackedTransit, sq("e1")).any { it.to == sq("g1") })
        val reason = ChessEngine.explainIllegalMove(attackedTransit, sq("e1"), sq("g1"))
        assertTrue(reason.startsWith("Illegal move."))
        assertTrue(reason.contains("pass through check"))
    }

    @Test
    fun foolsMateProducesCheckmateWithBlackWinner() {
        var state = ChessEngine.initialState()
        val sequence = listOf("f2" to "f3", "e7" to "e5", "g2" to "g4", "d8" to "h4")
        for ((from, to) in sequence) {
            val move = ChessEngine.legalMovesFrom(state, sq(from)).first { it.to == sq(to) }
            state = ChessEngine.applyMove(state, move)
        }
        assertEquals(GameStatus.Checkmate(PieceColor.BLACK), state.status)
    }

    @Test
    fun stalemateDetected() {
        val state = ChessEngine.createState(
            pieces = mapOf(
                sq("a8") to Piece(PieceColor.BLACK, PieceType.KING),
                sq("c7") to Piece(PieceColor.WHITE, PieceType.QUEEN),
                sq("b6") to Piece(PieceColor.WHITE, PieceType.KING)
            ),
            turn = PieceColor.BLACK
        )
        assertEquals(GameStatus.Stalemate, state.status)
    }

    @Test
    fun insufficientMaterialAndFiftyMoveRuleDetected() {
        val kbVsKbSameColor = ChessEngine.createState(
            pieces = mapOf(
                sq("e1") to Piece(PieceColor.WHITE, PieceType.KING),
                sq("c1") to Piece(PieceColor.WHITE, PieceType.BISHOP), // dark square
                sq("e8") to Piece(PieceColor.BLACK, PieceType.KING),
                sq("f8") to Piece(PieceColor.BLACK, PieceType.BISHOP)  // dark square
            ),
            turn = PieceColor.WHITE
        )
        assertEquals(GameStatus.DrawInsufficientMaterial, kbVsKbSameColor.status)

        val fiftyMove = ChessEngine.createState(
            pieces = mapOf(
                sq("e1") to Piece(PieceColor.WHITE, PieceType.KING),
                sq("a1") to Piece(PieceColor.WHITE, PieceType.ROOK),
                sq("e8") to Piece(PieceColor.BLACK, PieceType.KING)
            ),
            turn = PieceColor.WHITE,
            halfMoveClock = 100
        )
        assertEquals(GameStatus.DrawFiftyMove, fiftyMove.status)
    }

    @Test
    fun promotionGeneratesAllFourChoicesAndAppliesSelectedPiece() {
        val state = ChessEngine.createState(
            pieces = mapOf(
                sq("e1") to Piece(PieceColor.WHITE, PieceType.KING),
                sq("a8") to Piece(PieceColor.BLACK, PieceType.KING),
                sq("e7") to Piece(PieceColor.WHITE, PieceType.PAWN)
            ),
            turn = PieceColor.WHITE
        )
        val promoMoves = ChessEngine.legalMovesFrom(state, sq("e7")).filter { it.to == sq("e8") }
        assertEquals(4, promoMoves.size)
        val knightPromo = promoMoves.first { it.promotion == PieceType.KNIGHT }
        val next = ChessEngine.applyMove(state, knightPromo)
        assertEquals(Piece(PieceColor.WHITE, PieceType.KNIGHT), next.pieceAt(sq("e8")))
    }

    @Test
    fun talkBackSquareContentDescriptionMatchesRequestedFormat() {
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
    fun viewModelSelectDeselectMoveIllegalUndoAndReadMyPieces() {
        val vm = ChessViewModel()
        val messages = mutableListOf<String>()
        val cues = mutableListOf<SoundCue?>()
        val cb: (String, SoundCue?) -> Unit = { m, c -> messages.add(m); cues.add(c) }

        // Select e2 pawn, then deselect e2.
        vm.onSquareTapped(sq("e2"), cb)
        assertEquals(sq("e2"), vm.uiState.value.selectedSquare)
        vm.onSquareTapped(sq("e2"), cb)
        assertNull(vm.uiState.value.selectedSquare)

        // Select e2 pawn, attempt illegal move e2->e5 (never moves piece).
        vm.onSquareTapped(sq("e2"), cb)
        vm.onSquareTapped(sq("e5"), cb)
        assertEquals(Piece(PieceColor.WHITE, PieceType.PAWN), vm.uiState.value.gameState.pieceAt(sq("e2")))
        assertTrue(messages.last().startsWith("Illegal move."))
        assertEquals(SoundCue.ILLEGAL, cues.last())

        // Execute legal move e2->e4.
        vm.onSquareTapped(sq("e4"), cb)
        assertEquals(Piece(PieceColor.WHITE, PieceType.PAWN), vm.uiState.value.gameState.pieceAt(sq("e4")))
        assertEquals(PieceColor.BLACK, vm.uiState.value.gameState.turn)
        assertEquals(SoundCue.MOVE, cues.last())

        // Read my pieces (Black's turn).
        vm.onReadMyPieces(cb)
        assertTrue(messages.last().startsWith("Black pieces."))
        assertTrue(messages.last().contains("King on e 8"))

        // Undo restores White's turn and pawn on e2.
        vm.onUndo(cb)
        assertEquals(PieceColor.WHITE, vm.uiState.value.gameState.turn)
        assertEquals(Piece(PieceColor.WHITE, PieceType.PAWN), vm.uiState.value.gameState.pieceAt(sq("e2")))
    }
}
