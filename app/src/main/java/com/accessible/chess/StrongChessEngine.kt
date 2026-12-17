package com.accessible.chess

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Stronger pure-Kotlin search engine built strictly on [ChessEngine].
 * Uses iterative deepening negamax with alpha-beta pruning, quiescence search,
 * single-ply check extensions, a per-search transposition table, killer/history/MVV-LVA
 * move ordering, rich static evaluation, and [EngineLearning] mistake avoidance.
 */
object StrongChessEngine {

    private const val INFINITE = 50_000
    private const val MATE_SCORE = 30_000
    private const val TT_MATE_THRESHOLD = 28_000
    private const val MAX_QUIESCENCE_PLY = 6
    private const val MAX_CHECK_EXTENSIONS = 3
    private const val MAX_TOTAL_PLY = 32
    private const val TIME_CHECK_INTERVAL_MASK = 2047 // check elapsed time every 2048 nodes

    private enum class Bound {
        EXACT,
        LOWER,
        UPPER
    }

    private data class TtEntry(
        val depth: Int,
        val score: Int,
        val bound: Bound,
        val bestMoveKey: String?
    )

    private class SearchContext(
        val deadlineNanos: Long,
        val boostActive: Boolean
    ) {
        val tt = HashMap<String, TtEntry>(4096)
        val killers = Array(MAX_TOTAL_PLY + 2) { arrayOfNulls<String>(2) }
        val history = Array(2) { Array(64) { IntArray(64) } }
        var nodes: Long = 0L
        var aborted: Boolean = false
        var checkTimeLimit: Boolean = false

        fun checkTime(): Boolean {
            if (aborted) return true
            nodes++
            if (checkTimeLimit && (nodes and TIME_CHECK_INTERVAL_MASK.toLong()) == 0L) {
                if (System.nanoTime() >= deadlineNanos) {
                    aborted = true
                }
            }
            return aborted
        }

        fun isBudgetExhaustedNow(): Boolean = System.nanoTime() >= deadlineNanos
    }

    fun chooseMoveVsComputer(
        state: ChessState,
        difficulty: AiDifficulty,
        recentPositionKeys: Map<String, Int> = emptyMap(),
        random: Random = Random.Default
    ): ChessMove? {
        val baseBudgetMs = when (difficulty) {
            AiDifficulty.EASY -> 200L
            AiDifficulty.MEDIUM -> 500L
            AiDifficulty.HARD -> 900L
        }
        val maxDepth = when (difficulty) {
            AiDifficulty.EASY -> 2
            AiDifficulty.MEDIUM -> 4
            AiDifficulty.HARD -> 6
        }
        return searchBestMove(
            state = state,
            baseBudgetMs = baseBudgetMs,
            maxDepth = maxDepth,
            noiseCp = 0,
            recentPositionKeys = recentPositionKeys,
            random = random
        )
    }

    fun chooseMoveForDemo(
        state: ChessState,
        level: Int,
        recentPositionKeys: Map<String, Int> = emptyMap(),
        random: Random = Random.Default
    ): ChessMove? {
        val clamped = level.coerceIn(1, 10)
        val baseBudgetMs = 150L + (clamped - 1) * 80L
        val maxDepth = when (clamped) {
            in 1..3 -> 3
            in 4..6 -> 4
            in 7..8 -> 5
            else -> 6
        }
        val noiseCp = when (clamped) {
            1 -> 60
            2 -> 40
            3 -> 20
            else -> 0
        }
        return searchBestMove(
            state = state,
            baseBudgetMs = baseBudgetMs,
            maxDepth = maxDepth,
            noiseCp = noiseCp,
            recentPositionKeys = recentPositionKeys,
            random = random
        )
    }

    private fun searchBestMove(
        state: ChessState,
        baseBudgetMs: Long,
        maxDepth: Int,
        noiseCp: Int,
        recentPositionKeys: Map<String, Int>,
        random: Random
    ): ChessMove? {
        val normalizedState = if (state.status == GameStatus.Active) {
            state.copy(status = ChessEngine.evaluateStatus(state))
        } else {
            state
        }
        if (normalizedState.status.isGameOver) return null

        val legalMoves = ChessEngine.allLegalMoves(normalizedState)
        if (legalMoves.isEmpty()) return null

        val boostActive = EngineLearning.consumeOpponentBlunderBoost(normalizedState.turn)
        if (legalMoves.size == 1) return legalMoves.first()

        val budgetMs = if (boostActive) {
            min(1200L, (baseBudgetMs * 1.5).toLong())
        } else {
            baseBudgetMs
        }.coerceAtLeast(1L)

        val deadlineNanos = System.nanoTime() + budgetMs * 1_000_000L
        val ctx = SearchContext(deadlineNanos = deadlineNanos, boostActive = boostActive)

        // Precompute child states and root adjustments once per root move.
        val moveKeys = legalMoves.map { EngineLearning.moveKey(it) }
        val childStates = legalMoves.map { ChessEngine.applyMove(normalizedState, it) }
        val rootOffsets = IntArray(legalMoves.size) { i ->
            val repetitionPenalty = if ((recentPositionKeys[childStates[i].positionKey()] ?: 0) >= 2) 150 else 0
            val blunderPenalty = EngineLearning.penaltyFor(normalizedState, legalMoves[i])
            val randomNoise = if (noiseCp > 0) random.nextInt(-noiseCp, noiseCp + 1) else 0
            -repetitionPenalty - blunderPenalty + randomNoise
        }

        val initialOrder = orderRootIndices(
            state = normalizedState,
            moves = legalMoves,
            moveKeys = moveKeys,
            childStates = childStates,
            pvIndex = -1,
            boostActive = boostActive
        )

        var completedScores: List<Pair<ChessMove, Int>> = emptyList()
        var bestMoveIndex = initialOrder.first()

        for (depth in 1..maxDepth) {
            if (depth > 1 && ctx.isBudgetExhaustedNow()) break
            // Depth 1 must always complete cleanly even under tiny budgets; check timer from depth 2 onward.
            ctx.checkTimeLimit = depth > 1
            ctx.aborted = false

            val orderedIndices = orderRootIndices(
                state = normalizedState,
                moves = legalMoves,
                moveKeys = moveKeys,
                childStates = childStates,
                pvIndex = bestMoveIndex,
                boostActive = boostActive
            )

            val depthScores = ArrayList<Pair<ChessMove, Int>>(legalMoves.size)
            var bestAdjusted = -INFINITE
            var depthBestIdx = bestMoveIndex
            val varietyMargin = if (normalizedState.fullMoveNumber <= 3) 20 else 0

            for ((posInOrder, idx) in orderedIndices.withIndex()) {
                val move = legalMoves[idx]
                val child = childStates[idx]
                val offset = rootOffsets[idx]

                val childBeta = if (posInOrder == 0) {
                    INFINITE
                } else {
                    val threshold = bestAdjusted - varietyMargin - offset
                    (-threshold + 1).coerceIn(-INFINITE, INFINITE)
                }

                val childScore = negamax(
                    state = child,
                    depth = depth - 1,
                    alpha = -INFINITE,
                    beta = childBeta,
                    ply = 1,
                    extensionsUsed = 0,
                    ctx = ctx
                )
                if (ctx.aborted) break

                val adjusted = -childScore + offset
                depthScores.add(move to adjusted)
                if (adjusted > bestAdjusted) {
                    bestAdjusted = adjusted
                    depthBestIdx = idx
                }
            }

            if (ctx.aborted || depthScores.size != legalMoves.size) {
                break
            }
            completedScores = depthScores
            bestMoveIndex = depthBestIdx

            // Forced mate found at current depth: no need to spend remaining budget searching deeper.
            if (bestAdjusted >= TT_MATE_THRESHOLD - 100) break
        }

        if (completedScores.isEmpty()) {
            return legalMoves.first()
        }

        val topScore = completedScores.maxOf { it.second }
        if (normalizedState.fullMoveNumber <= 3) {
            val openingPool = completedScores
                .filter { topScore - it.second <= 15 }
                .map { it.first }
            if (openingPool.isNotEmpty()) {
                return openingPool[random.nextInt(openingPool.size)]
            }
        }
        return completedScores.first { it.second == topScore }.first
    }

    private fun orderRootIndices(
        state: ChessState,
        moves: List<ChessMove>,
        moveKeys: List<String>,
        childStates: List<ChessState>,
        pvIndex: Int,
        boostActive: Boolean
    ): List<Int> {
        val ttMoveKey = ctxBestMoveHintFromRoot(pvIndex, moveKeys)
        return moves.indices.sortedByDescending { idx ->
            val m = moves[idx]
            var score = when {
                idx == pvIndex -> 20_000_000
                moveKeys[idx] == ttMoveKey -> 10_000_000
                m.isCapture -> 1_000_000 + mvvLva(m)
                m.promotion != null -> 900_000 + pieceMaterialValue(m.promotion)
                else -> 0
            }
            val givesCheck = childStates[idx].status is GameStatus.Check ||
                childStates[idx].status is GameStatus.Checkmate
            if (givesCheck && idx != pvIndex) {
                score = max(score, 800_000)
            }
            if (boostActive && idx != pvIndex && (m.isCapture || givesCheck)) {
                score += 2_000_000
            }
            score
        }
    }

    private fun ctxBestMoveHintFromRoot(pvIndex: Int, moveKeys: List<String>): String? =
        if (pvIndex in moveKeys.indices) moveKeys[pvIndex] else null

    private fun negamax(
        state: ChessState,
        depth: Int,
        alpha: Int,
        beta: Int,
        ply: Int,
        extensionsUsed: Int,
        ctx: SearchContext
    ): Int {
        if (ctx.checkTime()) return 0

        val status = state.status
        if (status.isGameOver) {
            return when (status) {
                is GameStatus.Checkmate -> -(MATE_SCORE - ply)
                else -> 0
            }
        }

        val inCheck = status is GameStatus.Check
        val extension = if (inCheck && extensionsUsed < MAX_CHECK_EXTENSIONS && ply < MAX_TOTAL_PLY - 4) 1 else 0
        val effectiveDepth = depth + extension

        if (effectiveDepth <= 0 || ply >= MAX_TOTAL_PLY) {
            return quiescence(state, alpha, beta, ply, qPly = 0, ctx = ctx)
        }

        val posKey = state.positionKey()
        val ttEntry = ctx.tt[posKey]
        var localAlpha = alpha
        var localBeta = beta
        if (ttEntry != null && ttEntry.depth >= effectiveDepth) {
            val ttScore = scoreFromTt(ttEntry.score, ply)
            when (ttEntry.bound) {
                Bound.EXACT -> return ttScore
                Bound.LOWER -> if (ttScore > localAlpha) localAlpha = ttScore
                Bound.UPPER -> if (ttScore < localBeta) localBeta = ttScore
            }
            if (localAlpha >= localBeta) return ttScore
        }

        val legalMoves = ChessEngine.allLegalMoves(state)
        if (legalMoves.isEmpty()) {
            return if (ChessEngine.isKingInCheck(state.board, state.turn)) -(MATE_SCORE - ply) else 0
        }

        val orderedMoves = orderMoves(
            state = state,
            moves = legalMoves,
            ttMoveKey = ttEntry?.bestMoveKey,
            ply = ply,
            ctx = ctx
        )

        var bestScore = -INFINITE
        var bestMove: ChessMove = orderedMoves.first()
        val origAlpha = localAlpha

        for (move in orderedMoves) {
            val nextState = ChessEngine.applyMove(state, move)
            val score = -negamax(
                state = nextState,
                depth = effectiveDepth - 1,
                alpha = -localBeta,
                beta = -localAlpha,
                ply = ply + 1,
                extensionsUsed = extensionsUsed + extension,
                ctx = ctx
            )
            if (ctx.aborted) return 0

            if (score > bestScore) {
                bestScore = score
                bestMove = move
            }
            if (score > localAlpha) {
                localAlpha = score
                if (localAlpha >= localBeta) {
                    if (!move.isCapture && move.promotion == null) {
                        val mKey = EngineLearning.moveKey(move)
                        val slot = ctx.killers[ply.coerceIn(0, MAX_TOTAL_PLY)]
                        if (slot[0] != mKey) {
                            slot[1] = slot[0]
                            slot[0] = mKey
                        }
                        val colorIdx = if (state.turn == PieceColor.WHITE) 0 else 1
                        ctx.history[colorIdx][move.from.index][move.to.index] +=
                            effectiveDepth * effectiveDepth
                    }
                    break
                }
            }
        }

        val bound = when {
            bestScore <= origAlpha -> Bound.UPPER
            bestScore >= localBeta -> Bound.LOWER
            else -> Bound.EXACT
        }
        ctx.tt[posKey] = TtEntry(
            depth = effectiveDepth,
            score = scoreToTt(bestScore, ply),
            bound = bound,
            bestMoveKey = EngineLearning.moveKey(bestMove)
        )
        return bestScore
    }

    private fun quiescence(
        state: ChessState,
        alpha: Int,
        beta: Int,
        ply: Int,
        qPly: Int,
        ctx: SearchContext
    ): Int {
        if (ctx.checkTime()) return 0

        val status = state.status
        if (status.isGameOver) {
            return when (status) {
                is GameStatus.Checkmate -> -(MATE_SCORE - ply)
                else -> 0
            }
        }

        val inCheck = status is GameStatus.Check
        var localAlpha = alpha
        if (!inCheck) {
            val standPat = evaluateForSideToMove(state)
            if (standPat >= beta) return beta
            if (standPat > localAlpha) localAlpha = standPat
            if (qPly >= MAX_QUIESCENCE_PLY || ply >= MAX_TOTAL_PLY) return localAlpha
        } else if (qPly >= MAX_QUIESCENCE_PLY || ply >= MAX_TOTAL_PLY) {
            return evaluateForSideToMove(state)
        }

        val legalMoves = ChessEngine.allLegalMoves(state)
        if (legalMoves.isEmpty()) {
            return if (ChessEngine.isKingInCheck(state.board, state.turn)) -(MATE_SCORE - ply) else 0
        }

        val tacticalMoves = if (inCheck) {
            legalMoves
        } else {
            legalMoves.filter { it.isCapture || it.promotion != null }
        }
        if (tacticalMoves.isEmpty()) return localAlpha

        val ordered = tacticalMoves.sortedByDescending { move ->
            var s = when {
                move.isCapture -> 1_000_000 + mvvLva(move)
                move.promotion != null -> 900_000 + pieceMaterialValue(move.promotion)
                else -> 0
            }
            if (ctx.boostActive && move.isCapture) s += 2_000_000
            s
        }

        for (move in ordered) {
            val nextState = ChessEngine.applyMove(state, move)
            val score = -quiescence(
                state = nextState,
                alpha = -beta,
                beta = -localAlpha,
                ply = ply + 1,
                qPly = qPly + 1,
                ctx = ctx
            )
            if (ctx.aborted) return 0
            if (score >= beta) return beta
            if (score > localAlpha) localAlpha = score
        }
        return localAlpha
    }

    private fun orderMoves(
        state: ChessState,
        moves: List<ChessMove>,
        ttMoveKey: String?,
        ply: Int,
        ctx: SearchContext
    ): List<ChessMove> {
        val colorIdx = if (state.turn == PieceColor.WHITE) 0 else 1
        val killerPair = ctx.killers[ply.coerceIn(0, MAX_TOTAL_PLY)]
        val enemy = state.turn.opposite()
        val enemyKingSq = ChessEngine.findKingSquare(state.board, enemy)
        val checkBoost = ctx.boostActive

        return moves.sortedByDescending { move ->
            val mKey = EngineLearning.moveKey(move)
            if (ttMoveKey != null && mKey == ttMoveKey) {
                return@sortedByDescending 10_000_000
            }
            val givesCheck = enemyKingSq != null && wouldMoveGiveCheck(state.board, move, enemy)
            var priority = when {
                move.isCapture -> 1_000_000 + mvvLva(move)
                move.promotion != null -> 900_000 + pieceMaterialValue(move.promotion)
                givesCheck -> 800_000
                killerPair[0] == mKey -> 500_000
                killerPair[1] == mKey -> 400_000
                else -> ctx.history[colorIdx][move.from.index][move.to.index].coerceAtMost(350_000)
            }
            if (checkBoost && (move.isCapture || givesCheck)) {
                priority += 2_000_000
            }
            priority
        }
    }

    private fun wouldMoveGiveCheck(
        board: List<Piece?>,
        move: ChessMove,
        enemyColor: PieceColor
    ): Boolean {
        val next = board.toMutableList()
        next[move.from.index] = null
        if (move.isEnPassant && move.capturedSquare != null) {
            next[move.capturedSquare.index] = null
        }
        next[move.to.index] = if (move.promotion != null) {
            Piece(move.piece.color, move.promotion)
        } else {
            move.piece
        }
        if (move.isCastleKingSide) {
            val r = move.from.rank
            next[r * 8 + 5] = next[r * 8 + 7]
            next[r * 8 + 7] = null
        } else if (move.isCastleQueenSide) {
            val r = move.from.rank
            next[r * 8 + 3] = next[r * 8 + 0]
            next[r * 8 + 0] = null
        }
        return ChessEngine.isKingInCheck(next, enemyColor)
    }

    private fun evaluateForSideToMove(state: ChessState): Int {
        val whiteScore = evaluateStatic(state)
        return if (state.turn == PieceColor.WHITE) whiteScore else -whiteScore
    }

    /**
     * Static position evaluation in centipawns from White's perspective.
     * Used directly both by search leaves and by [EngineLearning].
     */
    internal fun evaluateStatic(state: ChessState): Int {
        when (val status = state.status) {
            is GameStatus.Checkmate -> return if (status.winner == PieceColor.WHITE) MATE_SCORE else -MATE_SCORE
            GameStatus.Stalemate,
            GameStatus.DrawFiftyMove,
            GameStatus.DrawInsufficientMaterial -> return 0
            else -> Unit
        }

        val board = state.board
        var score = 0

        var whiteBishops = 0
        var blackBishops = 0
        var anyQueenOnBoard = false

        val whitePawnsPerFile = IntArray(8)
        val blackPawnsPerFile = IntArray(8)
        var whiteKingSq: Square? = null
        var blackKingSq: Square? = null

        for (i in 0..63) {
            val p = board[i] ?: continue
            if (p.type == PieceType.QUEEN) anyQueenOnBoard = true
            val rank = i / 8
            val file = i % 8
            when (p.color) {
                PieceColor.WHITE -> when (p.type) {
                    PieceType.PAWN -> whitePawnsPerFile[file]++
                    PieceType.BISHOP -> whiteBishops++
                    PieceType.KING -> whiteKingSq = Square(rank, file)
                    else -> Unit
                }
                PieceColor.BLACK -> when (p.type) {
                    PieceType.PAWN -> blackPawnsPerFile[file]++
                    PieceType.BISHOP -> blackBishops++
                    PieceType.KING -> blackKingSq = Square(rank, file)
                    else -> Unit
                }
            }
        }

        for (i in 0..63) {
            val p = board[i] ?: continue
            val rank = i / 8
            val file = i % 8
            val sign = if (p.color == PieceColor.WHITE) 1 else -1

            // Material
            score += sign * pieceMaterialValue(p.type)

            // Midgame piece-square table per piece type
            val pstScore = when (p.type) {
                PieceType.PAWN -> pstAt(PAWN_PST, rank, file, p.color)
                PieceType.KNIGHT -> pstAt(KNIGHT_PST, rank, file, p.color)
                PieceType.BISHOP -> pstAt(BISHOP_PST, rank, file, p.color)
                PieceType.ROOK -> pstAt(ROOK_PST, rank, file, p.color)
                PieceType.QUEEN -> pstAt(QUEEN_PST, rank, file, p.color)
                PieceType.KING -> if (anyQueenOnBoard) {
                    pstAt(KING_MIDGAME_PST, rank, file, p.color)
                } else {
                    pstAt(KING_ENDGAME_PST, rank, file, p.color)
                }
            }
            score += sign * pstScore

            // Rook on an open file +20
            if (p.type == PieceType.ROOK) {
                if (whitePawnsPerFile[file] == 0 && blackPawnsPerFile[file] == 0) {
                    score += sign * 20
                }
            }

            // Pawn structure: isolated (-12) and passed (+10/+20/+35/+60/+100 by rank)
            if (p.type == PieceType.PAWN) {
                val friendlyFiles = if (p.color == PieceColor.WHITE) whitePawnsPerFile else blackPawnsPerFile
                val hasAdjacentFriendly =
                    (file > 0 && friendlyFiles[file - 1] > 0) ||
                        (file < 7 && friendlyFiles[file + 1] > 0)
                if (!hasAdjacentFriendly) {
                    score -= sign * 12
                }
                if (isPassedPawn(board, rank, file, p.color)) {
                    val adv = if (p.color == PieceColor.WHITE) rank else (7 - rank)
                    val passedBonus = when (adv) {
                        6 -> 100
                        5 -> 60
                        4 -> 35
                        3 -> 20
                        else -> 10
                    }
                    score += sign * passedBonus
                }
            }
        }

        // Bishop pair +30
        if (whiteBishops >= 2) score += 30
        if (blackBishops >= 2) score -= 30

        // Doubled pawns -15 per extra pawn on the file
        for (f in 0..7) {
            if (whitePawnsPerFile[f] > 1) {
                score -= (whitePawnsPerFile[f] - 1) * 15
            }
            if (blackPawnsPerFile[f] > 1) {
                score += (blackPawnsPerFile[f] - 1) * 15
            }
        }

        // King pawn shield in middlegame (-20 per missing shield pawn)
        if (anyQueenOnBoard) {
            if (whiteKingSq != null) {
                score -= missingShieldPawns(board, whiteKingSq, PieceColor.WHITE) * 20
            }
            if (blackKingSq != null) {
                score += missingShieldPawns(board, blackKingSq, PieceColor.BLACK) * 20
            }
        }

        // Mobility: +4 per extra legal move, capped at +-40
        val whiteMoves = ChessEngine.allLegalMoves(
            state.copy(turn = PieceColor.WHITE, status = GameStatus.Active)
        ).size
        val blackMoves = ChessEngine.allLegalMoves(
            state.copy(turn = PieceColor.BLACK, status = GameStatus.Active)
        ).size
        val mobilityBonus = ((whiteMoves - blackMoves) * 4).coerceIn(-40, 40)
        score += mobilityBonus

        return score
    }

    private fun isPassedPawn(
        board: List<Piece?>,
        rank: Int,
        file: Int,
        color: PieceColor
    ): Boolean {
        val enemy = color.opposite()
        val fMin = max(0, file - 1)
        val fMax = min(7, file + 1)
        val ranksAhead = if (color == PieceColor.WHITE) (rank + 1)..7 else 0 until rank
        for (r in ranksAhead) {
            for (f in fMin..fMax) {
                val occupant = board[r * 8 + f]
                if (occupant != null && occupant.color == enemy && occupant.type == PieceType.PAWN) {
                    return false
                }
            }
        }
        return true
    }

    private fun missingShieldPawns(
        board: List<Piece?>,
        kingSq: Square,
        color: PieceColor
    ): Int {
        val backZone = if (color == PieceColor.WHITE) kingSq.rank <= 1 else kingSq.rank >= 6
        if (!backZone) return 3
        val dir = if (color == PieceColor.WHITE) 1 else -1
        val centerFile = kingSq.file.coerceIn(1, 6)
        var missing = 0
        for (f in (centerFile - 1)..(centerFile + 1)) {
            val r1 = kingSq.rank + dir
            val r2 = kingSq.rank + 2 * dir
            val hasShield1 = Square.isValid(r1, f) &&
                board[r1 * 8 + f]?.let { it.color == color && it.type == PieceType.PAWN } == true
            val hasShield2 = Square.isValid(r2, f) &&
                board[r2 * 8 + f]?.let { it.color == color && it.type == PieceType.PAWN } == true
            if (!hasShield1 && !hasShield2) {
                missing++
            }
        }
        return missing
    }

    private fun mvvLva(move: ChessMove): Int {
        val victim = move.capturedPiece?.let { pieceMaterialValue(it.type) } ?: 0
        val attacker = pieceMaterialValue(move.piece.type)
        val promo = move.promotion?.let { pieceMaterialValue(it) } ?: 0
        return victim * 10 - attacker + promo
    }

    private fun pieceMaterialValue(type: PieceType): Int = when (type) {
        PieceType.PAWN -> 100
        PieceType.KNIGHT -> 320
        PieceType.BISHOP -> 330
        PieceType.ROOK -> 500
        PieceType.QUEEN -> 900
        PieceType.KING -> 0
    }

    private fun pstAt(table: IntArray, rank: Int, file: Int, color: PieceColor): Int {
        val r = if (color == PieceColor.WHITE) rank else (7 - rank)
        return table[r * 8 + file]
    }

    private fun scoreToTt(score: Int, ply: Int): Int = when {
        score >= TT_MATE_THRESHOLD -> score + ply
        score <= -TT_MATE_THRESHOLD -> score - ply
        else -> score
    }

    private fun scoreFromTt(score: Int, ply: Int): Int = when {
        score >= TT_MATE_THRESHOLD -> score - ply
        score <= -TT_MATE_THRESHOLD -> score + ply
        else -> score
    }

    // Midgame piece-square tables ordered from Rank 1 (index 0..7) up to Rank 8 (index 56..63).
    private val PAWN_PST = intArrayOf(
        0,   0,   0,   0,   0,   0,   0,   0,   // Rank 1
        5,  10,  10, -20, -20,  10,  10,   5,   // Rank 2
        5,  -5, -10,   5,   5, -10,  -5,   5,   // Rank 3
        0,   0,   5,  22,  22,   5,   0,   0,   // Rank 4
        5,   5,  10,  26,  26,  10,   5,   5,   // Rank 5
        10, 10,  20,  30,  30,  20,  10,  10,   // Rank 6
        50, 50,  50,  50,  50,  50,  50,  50,   // Rank 7
        0,   0,   0,   0,   0,   0,   0,   0    // Rank 8
    )

    private val KNIGHT_PST = intArrayOf(
        -50, -40, -30, -30, -30, -30, -40, -50, // Rank 1
        -40, -20,   0,   5,   5,   0, -20, -40, // Rank 2
        -30,   5,  12,  16,  16,  12,   5, -30, // Rank 3
        -30,   0,  16,  22,  22,  16,   0, -30, // Rank 4
        -30,   5,  16,  22,  22,  16,   5, -30, // Rank 5
        -30,   0,  12,  16,  16,  12,   0, -30, // Rank 6
        -40, -20,   0,   0,   0,   0, -20, -40, // Rank 7
        -50, -40, -30, -30, -30, -30, -40, -50  // Rank 8
    )

    private val BISHOP_PST = intArrayOf(
        -20, -10, -10, -10, -10, -10, -10, -20, // Rank 1
        -10,   8,   0,   0,   0,   0,   8, -10, // Rank 2
        -10,  10,  10,  12,  12,  10,  10, -10, // Rank 3
        -10,   2,  12,  14,  14,  12,   2, -10, // Rank 4
        -10,   6,   8,  14,  14,   8,   6, -10, // Rank 5
        -10,   8,  10,  10,  10,  10,   8, -10, // Rank 6
        -10,   5,   0,   0,   0,   0,   5, -10, // Rank 7
        -20, -10, -10, -10, -10, -10, -10, -20  // Rank 8
    )

    private val ROOK_PST = intArrayOf(
        -5,   0,   5,  10,  10,   5,   0,  -5,  // Rank 1
        -5,   0,   0,   0,   0,   0,   0,  -5,  // Rank 2
        -5,   0,   0,   0,   0,   0,   0,  -5,  // Rank 3
        -5,   0,   0,   0,   0,   0,   0,  -5,  // Rank 4
        -5,   0,   0,   0,   0,   0,   0,  -5,  // Rank 5
        -5,   0,   0,   0,   0,   0,   0,  -5,  // Rank 6
         5,  12,  12,  12,  12,  12,  12,   5,  // Rank 7
         0,   0,   0,   5,   5,   0,   0,   0   // Rank 8
    )

    private val QUEEN_PST = intArrayOf(
        -20, -10, -10,  -5,  -5, -10, -10, -20, // Rank 1
        -10,   0,   5,   0,   0,   0,   0, -10, // Rank 2
        -10,   5,   6,   6,   6,   6,   0, -10, // Rank 3
         -5,   0,   6,   8,   8,   6,   0,  -5, // Rank 4
          0,   0,   6,   8,   8,   6,   0,  -5, // Rank 5
        -10,   0,   6,   6,   6,   6,   0, -10, // Rank 6
        -10,   0,   0,   0,   0,   0,   0, -10, // Rank 7
        -20, -10, -10,  -5,  -5, -10, -10, -20  // Rank 8
    )

    private val KING_MIDGAME_PST = intArrayOf(
         20,  30,  15,   0,   0,  10,  35,  25, // Rank 1 (castled g1/b1/c1 encouraged)
         15,  15,   0, -10, -10,   0,  15,  15, // Rank 2
        -10, -20, -20, -20, -20, -20, -20, -10, // Rank 3
        -20, -30, -30, -40, -40, -30, -30, -20, // Rank 4
        -30, -40, -40, -50, -50, -40, -40, -30, // Rank 5
        -30, -40, -40, -50, -50, -40, -40, -30, // Rank 6
        -30, -40, -40, -50, -50, -40, -40, -30, // Rank 7
        -30, -40, -40, -50, -50, -40, -40, -30  // Rank 8
    )

    private val KING_ENDGAME_PST = intArrayOf(
        -30, -20, -10,   0,   0, -10, -20, -30, // Rank 1
        -20, -10,   0,  10,  10,   0, -10, -20, // Rank 2
        -10,   0,  15,  20,  20,  15,   0, -10, // Rank 3
        -10,   5,  20,  25,  25,  20,   5, -10, // Rank 4
        -10,   5,  20,  25,  25,  20,   5, -10, // Rank 5
        -10,   0,  15,  20,  20,  15,   0, -10, // Rank 6
        -20, -10,   0,  10,  10,   0, -10, -20, // Rank 7
        -30, -20, -10,   0,   0, -10, -20, -30  // Rank 8
    )
}
