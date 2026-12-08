package com.accessible.chess

import kotlin.random.Random

/** Offline AI difficulty levels mapped strictly to minimax search depth 1, 2, and 3. */
enum class AiDifficulty(val label: String, val depth: Int, val description: String) {
    EASY("Easy", 1, "Search depth 1"),
    MEDIUM("Medium", 2, "Search depth 2"),
    HARD("Hard", 3, "Search depth 3")
}

/**
 * Pure-Kotlin offline chess AI using minimax with alpha-beta pruning.
 * Always selects exclusively from ChessEngine.allLegalMoves(state).
 */
object ChessAi {

    private const val MATE_SCORE = 100_000
    private const val INF = 1_000_000

    private val PAWN_TABLE = intArrayOf(
        0,  0,  0,  0,  0,  0,  0,  0,
        5, 10, 10,-20,-20, 10, 10,  5,
        5, -5,-10,  0,  0,-10, -5,  5,
        0,  0,  0, 20, 20,  0,  0,  0,
        5,  5, 10, 25, 25, 10,  5,  5,
        10, 10, 20, 30, 30, 20, 10, 10,
        50, 50, 50, 50, 50, 50, 50, 50,
        0,  0,  0,  0,  0,  0,  0,  0
    )

    private val KNIGHT_TABLE = intArrayOf(
        -50,-40,-30,-30,-30,-30,-40,-50,
        -40,-20,  0,  5,  5,  0,-20,-40,
        -30,  5, 10, 15, 15, 10,  5,-30,
        -30,  0, 15, 20, 20, 15,  0,-30,
        -30,  5, 15, 20, 20, 15,  5,-30,
        -30,  0, 10, 15, 15, 10,  0,-30,
        -40,-20,  0,  0,  0,  0,-20,-40,
        -50,-40,-30,-30,-30,-30,-40,-50
    )

    private val BISHOP_TABLE = intArrayOf(
        -20,-10,-10,-10,-10,-10,-10,-20,
        -10,  5,  0,  0,  0,  0,  5,-10,
        -10, 10, 10, 10, 10, 10, 10,-10,
        -10,  0, 10, 10, 10, 10,  0,-10,
        -10,  5,  5, 10, 10,  5,  5,-10,
        -10,  0,  5, 10, 10,  5,  0,-10,
        -10,  0,  0,  0,  0,  0,  0,-10,
        -20,-10,-10,-10,-10,-10,-10,-20
    )

    private val ROOK_TABLE = intArrayOf(
        0,  0,  0,  5,  5,  0,  0,  0,
        -5,  0,  0,  0,  0,  0,  0, -5,
        -5,  0,  0,  0,  0,  0,  0, -5,
        -5,  0,  0,  0,  0,  0,  0, -5,
        -5,  0,  0,  0,  0,  0,  0, -5,
        -5,  0,  0,  0,  0,  0,  0, -5,
        5, 10, 10, 10, 10, 10, 10,  5,
        0,  0,  0,  0,  0,  0,  0,  0
    )

    private val QUEEN_TABLE = intArrayOf(
        -20,-10,-10, -5, -5,-10,-10,-20,
        -10,  0,  5,  0,  0,  0,  0,-10,
        -10,  5,  5,  5,  5,  5,  0,-10,
        0,  0,  5,  5,  5,  5,  0, -5,
        -5,  0,  5,  5,  5,  5,  0, -5,
        -10,  0,  5,  5,  5,  5,  0,-10,
        -10,  0,  0,  0,  0,  0,  0,-10,
        -20,-10,-10, -5, -5,-10,-10,-20
    )

    private val KING_TABLE = intArrayOf(
        20, 30, 10,  0,  0, 10, 30, 20,
        20, 20,  0,  0,  0,  0, 20, 20,
        -10,-20,-20,-20,-20,-20,-20,-10,
        -20,-30,-30,-40,-40,-30,-30,-20,
        -30,-40,-40,-50,-50,-40,-40,-30,
        -30,-40,-40,-50,-50,-40,-40,-30,
        -30,-40,-40,-50,-50,-40,-40,-30,
        -30,-40,-40,-50,-50,-40,-40,-30
    )

    /**
     * Picks the best legal move for [state.turn] using minimax with alpha-beta pruning.
     * [recentPositionKeys] gently discourages endless move repetition in demo mode.
     */
    fun chooseMove(
        state: ChessState,
        difficulty: AiDifficulty,
        recentPositionKeys: Map<String, Int> = emptyMap(),
        random: Random = Random.Default
    ): ChessMove? {
        val legalMoves = ChessEngine.allLegalMoves(state)
        if (legalMoves.isEmpty()) return null
        if (legalMoves.size == 1) return legalMoves.first()

        val maximizing = state.turn == PieceColor.WHITE
        val orderedMoves = orderMoves(legalMoves)

        var bestScore = if (maximizing) -INF else INF
        val topCandidates = mutableListOf<Pair<ChessMove, Int>>()
        val baseTolerance = if (difficulty == AiDifficulty.EASY) 12 else 4

        for (move in orderedMoves) {
            val nextState = ChessEngine.applyMove(state, move)
            // Keep root search window strictly wider than tie-break tolerance so a cutoff
            // can never falsely tie bestScore.
            val currentTol = if (kotlin.math.abs(bestScore) >= MATE_SCORE / 2) 0 else baseTolerance
            val rootAlpha = if (maximizing && bestScore > -INF / 2) bestScore - currentTol - 1 else -INF
            val rootBeta = if (!maximizing && bestScore < INF / 2) bestScore + currentTol + 1 else INF

            var score = minimax(
                state = nextState,
                depth = difficulty.depth - 1,
                alpha = rootAlpha,
                beta = rootBeta,
                maximizingWhite = !maximizing,
                ply = 1
            )

            // Discourage repeating recent positions so demo games stay lively.
            val repeats = recentPositionKeys[nextState.positionKey()] ?: 0
            if (repeats > 0 && score in -(MATE_SCORE / 2)..(MATE_SCORE / 2)) {
                score += if (maximizing) -45 * repeats else 45 * repeats
            }

            topCandidates.add(move to score)
            if (maximizing) {
                if (score > bestScore) bestScore = score
            } else {
                if (score < bestScore) bestScore = score
            }
        }

        // Tie-break among equal-scoring moves (never relax tolerance when a forced mate is found).
        val finalTolerance = if (kotlin.math.abs(bestScore) >= MATE_SCORE / 2) 0 else baseTolerance
        val bestMoves = topCandidates.filter { (_, s) ->
            if (maximizing) s >= bestScore - finalTolerance else s <= bestScore + finalTolerance
        }.map { it.first }

        return bestMoves[random.nextInt(bestMoves.size)]
    }

    private fun minimax(
        state: ChessState,
        depth: Int,
        alpha: Int,
        beta: Int,
        maximizingWhite: Boolean,
        ply: Int
    ): Int {
        when (val status = state.status) {
            is GameStatus.Checkmate -> {
                return if (status.winner == PieceColor.WHITE) {
                    MATE_SCORE - ply
                } else {
                    -(MATE_SCORE - ply)
                }
            }
            is GameStatus.Stalemate,
            is GameStatus.DrawInsufficientMaterial,
            is GameStatus.DrawFiftyMove -> return 0
            is GameStatus.Active, is GameStatus.Check -> Unit
        }

        if (depth <= 0) {
            return evaluateBoard(state)
        }

        val legalMoves = orderMoves(ChessEngine.allLegalMoves(state))
        if (legalMoves.isEmpty()) {
            return evaluateBoard(state)
        }

        var currentAlpha = alpha
        var currentBeta = beta

        if (maximizingWhite) {
            var maxEval = -INF
            for (move in legalMoves) {
                val child = ChessEngine.applyMove(state, move)
                val eval = minimax(child, depth - 1, currentAlpha, currentBeta, false, ply + 1)
                if (eval > maxEval) maxEval = eval
                if (maxEval > currentAlpha) currentAlpha = maxEval
                if (currentBeta <= currentAlpha) break
            }
            return maxEval
        } else {
            var minEval = INF
            for (move in legalMoves) {
                val child = ChessEngine.applyMove(state, move)
                val eval = minimax(child, depth - 1, currentAlpha, currentBeta, true, ply + 1)
                if (eval < minEval) minEval = eval
                if (minEval < currentBeta) currentBeta = minEval
                if (currentBeta <= currentAlpha) break
            }
            return minEval
        }
    }

    /** Orders captures and promotions first to maximize alpha-beta cutoffs. */
    private fun orderMoves(moves: List<ChessMove>): List<ChessMove> {
        return moves.sortedByDescending { move ->
            var priority = 0
            if (move.capturedPiece != null) {
                priority += 10 * pieceValue(move.capturedPiece.type) - pieceValue(move.piece.type)
            }
            if (move.promotion != null) {
                priority += pieceValue(move.promotion)
            }
            if (move.isCastling) {
                priority += 60
            }
            priority
        }
    }

    /** Static evaluation from White's perspective (positive favors White, negative favors Black). */
    private fun evaluateBoard(state: ChessState): Int {
        var score = 0
        for (index in 0..63) {
            val piece = state.board[index] ?: continue
            val rank = index / 8
            val file = index % 8
            val tableRank = if (piece.color == PieceColor.WHITE) rank else (7 - rank)
            val tableIndex = tableRank * 8 + file

            val material = pieceValue(piece.type)
            val positional = when (piece.type) {
                PieceType.PAWN -> PAWN_TABLE[tableIndex]
                PieceType.KNIGHT -> KNIGHT_TABLE[tableIndex]
                PieceType.BISHOP -> BISHOP_TABLE[tableIndex]
                PieceType.ROOK -> ROOK_TABLE[tableIndex]
                PieceType.QUEEN -> QUEEN_TABLE[tableIndex]
                PieceType.KING -> KING_TABLE[tableIndex]
            }
            val value = material + positional
            score += if (piece.color == PieceColor.WHITE) value else -value
        }
        return score
    }

    private fun pieceValue(type: PieceType): Int = when (type) {
        PieceType.PAWN -> 100
        PieceType.KNIGHT -> 320
        PieceType.BISHOP -> 330
        PieceType.ROOK -> 500
        PieceType.QUEEN -> 900
        PieceType.KING -> 20_000
    }
}
