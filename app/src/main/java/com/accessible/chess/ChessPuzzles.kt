package com.accessible.chess

/** Built-in offline checkmate puzzle definition. */
data class ChessPuzzle(
    val id: Int,
    val title: String,
    val mateIn: Int,
    val fen: String,
    val keyFrom: String,
    val keyTo: String,
    val keyPromotion: PieceType? = null
)

/**
 * 24 built-in offline mate-in-one (12) and mate-in-two (12) chess puzzles,
 * plus exact verification and hint helpers.
 */
object ChessPuzzleRepository {

    val puzzles: List<ChessPuzzle> = listOf(
        // -------------------- 12 Mate-in-One Puzzles --------------------
        ChessPuzzle(
            id = 1,
            title = "Back Rank Mate",
            mateIn = 1,
            fen = "6k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1",
            keyFrom = "d1",
            keyTo = "d8"
        ),
        ChessPuzzle(
            id = 2,
            title = "Queen and Bishop Mate",
            mateIn = 1,
            fen = "6k1/5p1p/5Bp1/8/8/8/4Q1PP/6K1 w - - 0 1",
            keyFrom = "e2",
            keyTo = "e8"
        ),
        ChessPuzzle(
            id = 3,
            title = "Smothered Knight Mate",
            mateIn = 1,
            fen = "6rk/6pp/8/6N1/8/8/5PPP/6K1 w - - 0 1",
            keyFrom = "g5",
            keyTo = "f7"
        ),
        ChessPuzzle(
            id = 4,
            title = "Arabian Mate",
            mateIn = 1,
            fen = "7k/R7/5N2/8/8/8/8/6K1 w - - 0 1",
            keyFrom = "a7",
            keyTo = "h7"
        ),
        ChessPuzzle(
            id = 5,
            title = "Anastasia's Mate",
            mateIn = 1,
            fen = "8/4Nppk/8/8/8/3R4/6PP/6K1 w - - 0 1",
            keyFrom = "d3",
            keyTo = "h3"
        ),
        ChessPuzzle(
            id = 6,
            title = "Scholar's Mate",
            mateIn = 1,
            fen = "r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4",
            keyFrom = "h5",
            keyTo = "f7"
        ),
        ChessPuzzle(
            id = 7,
            title = "Epaulette Mate",
            mateIn = 1,
            fen = "3rkr2/8/8/8/2Q5/8/6PP/6K1 w - - 0 1",
            keyFrom = "c4",
            keyTo = "e6"
        ),
        ChessPuzzle(
            id = 8,
            title = "Black Back Rank Mate",
            mateIn = 1,
            fen = "3r2k1/5ppp/8/8/8/8/5PPP/6K1 b - - 0 1",
            keyFrom = "d8",
            keyTo = "d1"
        ),
        ChessPuzzle(
            id = 9,
            title = "Boden's Two-Bishop Mate",
            mateIn = 1,
            fen = "2kr4/p2p4/8/8/5B2/8/5PPP/5BK1 w - - 0 1",
            keyFrom = "f1",
            keyTo = "a6"
        ),
        ChessPuzzle(
            id = 10,
            title = "Black Queen and Bishop Mate",
            mateIn = 1,
            fen = "6k1/5ppp/8/6q1/8/7b/5PPP/5RK1 b - - 0 1",
            keyFrom = "g5",
            keyTo = "g2"
        ),
        ChessPuzzle(
            id = 11,
            title = "Pawn Promotion Mate",
            mateIn = 1,
            fen = "6k1/2P2ppp/8/8/8/8/5PPP/6K1 w - - 0 1",
            keyFrom = "c7",
            keyTo = "c8",
            keyPromotion = PieceType.QUEEN
        ),
        ChessPuzzle(
            id = 12,
            title = "Black Ladder Mate",
            mateIn = 1,
            fen = "6k1/5ppp/8/8/8/8/r1r5/6K1 b - - 0 1",
            keyFrom = "a2",
            keyTo = "a1"
        ),

        // -------------------- 12 Mate-in-Two Puzzles --------------------
        ChessPuzzle(
            id = 13,
            title = "Back Rank Deflection",
            mateIn = 2,
            fen = "2rr2k1/5ppp/8/8/8/8/3Q1PPP/3R2K1 w - - 0 1",
            keyFrom = "d2",
            keyTo = "d8"
        ),
        ChessPuzzle(
            id = 14,
            title = "Philidor's Smothered Mate",
            mateIn = 2,
            fen = "5r1k/6pp/7N/8/8/1Q6/6PP/6K1 w - - 0 1",
            keyFrom = "b3",
            keyTo = "g8"
        ),
        ChessPuzzle(
            id = 15,
            title = "Back Rank Clearance",
            mateIn = 2,
            fen = "2r1r1k1/5ppp/8/8/8/8/4QPPP/4R1K1 w - - 0 1",
            keyFrom = "e2",
            keyTo = "e8"
        ),
        ChessPuzzle(
            id = 16,
            title = "Queen Sacrifice on f8",
            mateIn = 2,
            fen = "Q4rk1/4pp1p/5Bp1/8/8/8/3R2PP/6K1 w - - 0 1",
            keyFrom = "a8",
            keyTo = "f8"
        ),
        ChessPuzzle(
            id = 17,
            title = "Black Back Rank Deflection",
            mateIn = 2,
            fen = "3r2k1/5ppp/8/8/8/8/3q1PPP/2RR2K1 b - - 0 1",
            keyFrom = "d2",
            keyTo = "d1"
        ),
        ChessPuzzle(
            id = 18,
            title = "Queen Corner Trap",
            mateIn = 2,
            fen = "7k/8/5K2/8/8/8/3Q4/8 w - - 0 1",
            keyFrom = "d2",
            keyTo = "h6"
        ),
        ChessPuzzle(
            id = 19,
            title = "Black Smothered Mate",
            mateIn = 2,
            fen = "6k1/6pp/1q6/8/8/7n/6PP/5R1K b - - 0 1",
            keyFrom = "b6",
            keyTo = "g1"
        ),
        ChessPuzzle(
            id = 20,
            title = "Black Queen Sacrifice on f1",
            mateIn = 2,
            fen = "6k1/3r2pp/8/8/8/5bP1/4PP1P/q4RK1 b - - 0 1",
            keyFrom = "a1",
            keyTo = "f1"
        ),
        ChessPuzzle(
            id = 21,
            title = "Anastasia's Queen Sacrifice",
            mateIn = 2,
            fen = "r6k/4N1pp/8/7Q/8/3R4/6PP/6K1 w - - 0 1",
            keyFrom = "h5",
            keyTo = "h7"
        ),
        ChessPuzzle(
            id = 22,
            title = "Morphy's Opera Mate",
            mateIn = 2,
            fen = "4kb1r/p2n1ppp/4q3/4p1B1/4P3/1Q6/PPP2PPP/2KR4 w k - 1 16",
            keyFrom = "b3",
            keyTo = "b8"
        ),
        ChessPuzzle(
            id = 23,
            title = "Rook Sacrifice Promotion",
            mateIn = 2,
            fen = "r4k2/2P2p2/5K2/8/8/8/8/3R4 w - - 0 1",
            keyFrom = "d1",
            keyTo = "d8"
        ),
        ChessPuzzle(
            id = 24,
            title = "Black Promotion Mate in Two",
            mateIn = 2,
            fen = "3r4/8/8/8/8/5k2/2p2P2/R4K2 b - - 0 1",
            keyFrom = "d8",
            keyTo = "d1"
        )
    )

    /** Checks if [move] delivers immediate checkmate. */
    fun isMateInOneMove(state: ChessState, move: ChessMove): Boolean {
        val next = ChessEngine.applyMove(state, move)
        return next.status is GameStatus.Checkmate && next.status.winner == state.turn
    }

    /** Checks if [move] forces mate in at most 2 player moves against every legal defense. */
    fun isForcedMateInTwoMove(state: ChessState, move: ChessMove): Boolean {
        val afterFirst = ChessEngine.applyMove(state, move)
        if (afterFirst.status is GameStatus.Checkmate) return true
        if (afterFirst.status.isGameOver) return false
        val replies = ChessEngine.allLegalMoves(afterFirst)
        if (replies.isEmpty()) return false
        return replies.all { reply ->
            val afterReply = ChessEngine.applyMove(afterFirst, reply)
            ChessEngine.allLegalMoves(afterReply).any { second ->
                isMateInOneMove(afterReply, second)
            }
        }
    }

    /** Finds a legal winning move for the current step of a puzzle (remainingMoves == 1 or 2). */
    fun findWinningMove(state: ChessState, puzzle: ChessPuzzle, remainingMoves: Int): ChessMove? {
        val legal = ChessEngine.allLegalMoves(state)
        if (remainingMoves == 1) {
            return legal.firstOrNull { isMateInOneMove(state, it) }
        }
        // Prefer the canonical key move first when starting a mate-in-2 puzzle.
        val keyFromSq = Square.fromAlgebraic(puzzle.keyFrom)
        val keyToSq = Square.fromAlgebraic(puzzle.keyTo)
        val canonical = legal.firstOrNull {
            it.from == keyFromSq && it.to == keyToSq &&
                (puzzle.keyPromotion == null || it.promotion == puzzle.keyPromotion)
        }
        if (canonical != null && isForcedMateInTwoMove(state, canonical)) {
            return canonical
        }
        return legal.firstOrNull { isForcedMateInTwoMove(state, it) }
    }

    /** Chooses the opponent's defense after move 1 of a mate-in-2 puzzle. */
    fun chooseDefenseReply(stateAfterMove1: ChessState): ChessMove? {
        val replies = ChessEngine.allLegalMoves(stateAfterMove1)
        if (replies.isEmpty()) return null
        // Prefer captures first (most natural forced defense).
        return replies.firstOrNull { it.isCapture } ?: replies.first()
    }

    /** Announces the puzzle title, goal, turn, and full piece positions for blind players. */
    fun formatPuzzleStartAnnouncement(puzzle: ChessPuzzle, index: Int, state: ChessState): String {
        val mateLabel = if (puzzle.mateIn == 1) "Mate in 1" else "Mate in 2"
        val whitePieces = ChessEngine.describePiecesForColor(state, PieceColor.WHITE)
        val blackPieces = ChessEngine.describePiecesForColor(state, PieceColor.BLACK)
        return "Puzzle ${index + 1} of ${puzzles.size}. ${puzzle.title}. $mateLabel. " +
            "${state.turn.capitalized()} to move. $whitePieces $blackPieces Find the winning move."
    }

    /**
     * Speaks ONLY which piece to move (its color, type, and current square) — never the target square.
     */
    fun formatHintAnnouncement(state: ChessState, puzzle: ChessPuzzle, remainingMoves: Int): String {
        val winningMove = findWinningMove(state, puzzle, remainingMoves)
            ?: return "No hint available."
        val pieceName = winningMove.piece.spokenName()
        return "Hint. Move your $pieceName on ${winningMove.from.toSpoken()}."
    }
}
