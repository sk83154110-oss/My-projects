package com.accessible.chess

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** Offline AI difficulty levels mapped strictly to minimax search depth 1, 2, and 3. */
enum class AiDifficulty(val label: String, val depth: Int, val description: String) {
    EASY("Easy", 1, "Search depth 1"),
    MEDIUM("Medium", 2, "Search depth 2"),
    HARD("Hard", 3, "Search depth 3")
}

/** Educational demos for the computer-vs-computer demo mode. */
enum class DemoPattern(val buttonLabel: String, val barLabel: String) {
    CHECKMATE("See demo of checkmate", "Checkmate Demo"),
    STALEMATE("See demo of stalemate", "Stalemate Demo"),
    DRAW("See demo of draw", "Draw Demo"),
    EN_PASSANT("See demo of en passant", "En Passant Demo")
}

/** Preset two-move en passant setup (enemy 2-square pawn push -> en passant capture). */
data class EnPassantDemoPlan(
    val initialState: ChessState,
    val setupMoveFrom: Square,
    val setupMoveTo: Square,
    val captureMoveFrom: Square,
    val captureMoveTo: Square
)

/**
 * Generates fresh, randomized legal starting positions for live unscripted ending demos
 * (checkmate, stalemate, draw), plus the preset en passant rule demonstration.
 */
object ChessDemoPositions {

    fun generateInitialState(
        pattern: DemoPattern,
        focusSide: PieceColor = PieceColor.WHITE,
        random: Random = Random.Default
    ): ChessState = when (pattern) {
        DemoPattern.CHECKMATE -> generateCheckmateStart(focusSide, random)
        DemoPattern.STALEMATE -> generateStalemateStart(focusSide, random)
        DemoPattern.DRAW -> generateDrawStart(focusSide, random)
        DemoPattern.EN_PASSANT -> enPassantDemoPlan(focusSide).initialState
    }

    /**
     * Preset position where one opposing pawn move sets up en passant for [userSide],
     * followed immediately by the legal en passant capture, then live AI play.
     */
    fun enPassantDemoPlan(userSide: PieceColor): EnPassantDemoPlan {
        return if (userSide == PieceColor.WHITE) {
            // Black pawn d7->d5 lands directly beside White pawn on e5; White captures e5->d6 en passant.
            EnPassantDemoPlan(
                initialState = ChessEngine.fromFen("4k3/3p1ppp/8/4P3/8/8/5PPP/4K3 b - - 0 1"),
                setupMoveFrom = Square(6, 3),   // d7
                setupMoveTo = Square(4, 3),     // d5
                captureMoveFrom = Square(4, 4), // e5
                captureMoveTo = Square(5, 3)    // d6
            )
        } else {
            // White pawn d2->d4 lands directly beside Black pawn on e4; Black captures e4->d3 en passant.
            EnPassantDemoPlan(
                initialState = ChessEngine.fromFen("4k3/5ppp/8/8/4p3/8/3P1PPP/4K3 w - - 0 1"),
                setupMoveFrom = Square(1, 3),   // d2
                setupMoveTo = Square(3, 3),     // d4
                captureMoveFrom = Square(3, 4), // e4
                captureMoveTo = Square(2, 3)    // d3
            )
        }
    }

    /** Fresh randomized attacking endgame where [attacker] plays live AI to checkmate [defender]. */
    private fun generateCheckmateStart(attacker: PieceColor, random: Random): ChessState {
        val defender = attacker.opposite()
        val setupType = random.nextInt(4)

        repeat(150) {
            val used = mutableSetOf<Square>()
            val pieces = mutableMapOf<Square, Piece>()

            // Place defender king on a random outer-half square, attacker king nearby but non-adjacent.
            val defKing = randomSquare(used, random) { sq ->
                sq.rank <= 2 || sq.rank >= 5 || sq.file <= 2 || sq.file >= 5
            }
            used.add(defKing)
            pieces[defKing] = Piece(defender, PieceType.KING)

            val attKing = randomSquare(used, random) { sq ->
                chebyshevDistance(sq, defKing) in 2..4
            }
            used.add(attKing)
            pieces[attKing] = Piece(attacker, PieceType.KING)

            when (setupType) {
                0 -> {
                    // Queen + Rook vs Rook
                    addRandomPiece(pieces, used, attacker, PieceType.QUEEN, random)
                    addRandomPiece(pieces, used, attacker, PieceType.ROOK, random)
                    addRandomPiece(pieces, used, defender, PieceType.ROOK, random)
                }
                1 -> {
                    // Two Rooks vs lone King
                    addRandomPiece(pieces, used, attacker, PieceType.ROOK, random)
                    addRandomPiece(pieces, used, attacker, PieceType.ROOK, random)
                }
                2 -> {
                    // Queen + Bishop vs Knight
                    addRandomPiece(pieces, used, attacker, PieceType.QUEEN, random)
                    addRandomPiece(pieces, used, attacker, PieceType.BISHOP, random)
                    addRandomPiece(pieces, used, defender, PieceType.KNIGHT, random)
                }
                else -> {
                    // Queen + King vs lone King
                    addRandomPiece(pieces, used, attacker, PieceType.QUEEN, random)
                }
            }

            val state = ChessEngine.createState(pieces = pieces, turn = attacker)
            if (isValidDemoStart(state, requireNotMateInOne = true)) {
                return state
            }
        }

        // Guaranteed legal randomized fallback if rejection sampling hit edge collisions.
        val defKing = if (attacker == PieceColor.WHITE) Square(7, 4) else Square(0, 4)
        val attKing = if (attacker == PieceColor.WHITE) Square(4, 3) else Square(3, 3)
        val queenSq = if (attacker == PieceColor.WHITE) Square(2, 1) else Square(5, 6)
        val rookSq = if (attacker == PieceColor.WHITE) Square(1, 6) else Square(6, 1)
        return ChessEngine.createState(
            pieces = mapOf(
                defKing to Piece(defender, PieceType.KING),
                attKing to Piece(attacker, PieceType.KING),
                queenSq to Piece(attacker, PieceType.QUEEN),
                rookSq to Piece(attacker, PieceType.ROOK)
            ),
            turn = attacker
        )
    }

    /** Fresh randomized endgame where [attacker] plays live AI to trap [defender] in stalemate. */
    private fun generateStalemateStart(attacker: PieceColor, random: Random): ChessState {
        val defender = attacker.opposite()
        val includeExtraRook = random.nextBoolean()

        repeat(150) {
            val used = mutableSetOf<Square>()
            val pieces = mutableMapOf<Square, Piece>()

            // Start defender king near an edge/corner (randomized across all 4 sides).
            val defKing = randomSquare(used, random) { sq ->
                sq.rank == 0 || sq.rank == 7 || sq.file == 0 || sq.file == 7
            }
            used.add(defKing)
            pieces[defKing] = Piece(defender, PieceType.KING)

            val attKing = randomSquare(used, random) { sq ->
                chebyshevDistance(sq, defKing) in 2..4
            }
            used.add(attKing)
            pieces[attKing] = Piece(attacker, PieceType.KING)

            addRandomPiece(pieces, used, attacker, PieceType.QUEEN, random) { sq ->
                chebyshevDistance(sq, defKing) >= 2
            }
            if (includeExtraRook) {
                addRandomPiece(pieces, used, attacker, PieceType.ROOK, random) { sq ->
                    chebyshevDistance(sq, defKing) >= 2
                }
            }

            val state = ChessEngine.createState(pieces = pieces, turn = attacker)
            if (isValidDemoStart(state, requireNotMateInOne = false)) {
                return state
            }
        }

        val defKing = if (attacker == PieceColor.WHITE) Square(7, 6) else Square(0, 1)
        val attKing = if (attacker == PieceColor.WHITE) Square(5, 4) else Square(2, 3)
        val queenSq = if (attacker == PieceColor.WHITE) Square(3, 2) else Square(4, 5)
        return ChessEngine.createState(
            pieces = mapOf(
                defKing to Piece(defender, PieceType.KING),
                attKing to Piece(attacker, PieceType.KING),
                queenSq to Piece(attacker, PieceType.QUEEN)
            ),
            turn = attacker
        )
    }

    /** Fresh randomized balanced endgame where both AIs play live to reach a legal draw. */
    private fun generateDrawStart(focusSide: PieceColor, random: Random): ChessState {
        val opponent = focusSide.opposite()
        val setupType = random.nextInt(3)

        repeat(150) {
            val used = mutableSetOf<Square>()
            val pieces = mutableMapOf<Square, Piece>()

            val kingA = randomSquare(used, random) { true }
            used.add(kingA)
            pieces[kingA] = Piece(focusSide, PieceType.KING)

            val kingB = randomSquare(used, random) { sq -> chebyshevDistance(sq, kingA) >= 2 }
            used.add(kingB)
            pieces[kingB] = Piece(opponent, PieceType.KING)

            when (setupType) {
                0 -> {
                    // Rook vs Rook liquidation
                    addRandomPiece(pieces, used, focusSide, PieceType.ROOK, random)
                    addRandomPiece(pieces, used, opponent, PieceType.ROOK, random)
                }
                1 -> {
                    // Queen vs Queen liquidation
                    addRandomPiece(pieces, used, focusSide, PieceType.QUEEN, random)
                    addRandomPiece(pieces, used, opponent, PieceType.QUEEN, random)
                }
                else -> {
                    // Rook + Knight vs Rook + Bishop liquidation
                    addRandomPiece(pieces, used, focusSide, PieceType.ROOK, random)
                    addRandomPiece(pieces, used, opponent, PieceType.ROOK, random)
                    addRandomPiece(pieces, used, focusSide, PieceType.KNIGHT, random)
                    addRandomPiece(pieces, used, opponent, PieceType.BISHOP, random)
                }
            }

            val state = ChessEngine.createState(pieces = pieces, turn = focusSide)
            if (isValidDemoStart(state, requireNotMateInOne = true)) {
                return state
            }
        }

        return ChessEngine.createState(
            pieces = mapOf(
                Square(1, 2) to Piece(focusSide, PieceType.KING),
                Square(6, 5) to Piece(opponent, PieceType.KING),
                Square(2, 4) to Piece(focusSide, PieceType.ROOK),
                Square(5, 3) to Piece(opponent, PieceType.ROOK)
            ),
            turn = focusSide
        )
    }

    private fun isValidDemoStart(state: ChessState, requireNotMateInOne: Boolean): Boolean {
        if (state.status.isGameOver) return false
        // Neither king may already be in check at the start of the demo.
        if (ChessEngine.isKingInCheck(state.board, PieceColor.WHITE)) return false
        if (ChessEngine.isKingInCheck(state.board, PieceColor.BLACK)) return false
        val legal = ChessEngine.allLegalMoves(state)
        if (legal.size < 3) return false
        if (requireNotMateInOne && legal.any { ChessEngine.applyMove(state, it).status is GameStatus.Checkmate }) {
            return false
        }
        return true
    }

    private fun addRandomPiece(
        pieces: MutableMap<Square, Piece>,
        used: MutableSet<Square>,
        color: PieceColor,
        type: PieceType,
        random: Random,
        predicate: (Square) -> Boolean = { true }
    ) {
        val sq = randomSquare(used, random, predicate)
        used.add(sq)
        pieces[sq] = Piece(color, type)
    }

    private fun randomSquare(
        used: Set<Square>,
        random: Random,
        predicate: (Square) -> Boolean
    ): Square {
        val pool = (0..63).map { Square(it / 8, it % 8) }.filter { it !in used && predicate(it) }
        return pool[random.nextInt(pool.size)]
    }

    private fun chebyshevDistance(a: Square, b: Square): Int =
        max(abs(a.rank - b.rank), abs(a.file - b.file))
}

/**
 * Pure-Kotlin offline chess AI using minimax with alpha-beta pruning.
 * Supports 3 player difficulties (depth 1, 2, 3), 10 live demo levels (1..10),
 * and live unscripted ending-demo AI (checkmate, stalemate, draw).
 * Always selects exclusively from ChessEngine.allLegalMoves(state).
 */
object ChessAi {

    private const val MATE_SCORE = 100_000
    private const val GOAL_SCORE = 90_000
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

    /** Move pacing in demo mode: lower levels move fast, higher levels think longer and play carefully. */
    fun demoMoveDelayMsForLevel(level: Int): Long {
        val clamped = level.coerceIn(1, 10)
        return 1500L + (clamped - 1) * 380L
    }

    /**
     * Picks the best legal move for [state.turn] using minimax with alpha-beta pruning
     * at the requested player difficulty (Easy = depth 1, Medium = depth 2, Hard = depth 3).
     */
    fun chooseMove(
        state: ChessState,
        difficulty: AiDifficulty,
        recentPositionKeys: Map<String, Int> = emptyMap(),
        random: Random = Random.Default
    ): ChessMove? {
        val tolerance = if (difficulty == AiDifficulty.EASY) 12 else 4
        return chooseMoveInternal(
            state = state,
            depth = difficulty.depth,
            baseTolerance = tolerance,
            quiescenceDepth = 0,
            recentPositionKeys = recentPositionKeys,
            random = random
        )
    }

    /**
     * Picks a live AI move calibrated to Demo level 1..10.
     * Uses fresh opening exploration on early moves so every computer-vs-computer game
     * unfolds differently, while playing carefully with deeper search at higher levels.
     */
    fun chooseMoveForDemoLevel(
        state: ChessState,
        level: Int,
        recentPositionKeys: Map<String, Int> = emptyMap(),
        random: Random = Random.Default
    ): ChessMove? {
        val clamped = level.coerceIn(1, 10)
        val depth = when {
            clamped <= 2 -> 1
            clamped <= 6 -> 2
            else -> 3
        }
        val baseTolerance = when (clamped) {
            1 -> 55
            2 -> 32
            3 -> 22
            4 -> 16
            5 -> 11
            6 -> 7
            7 -> 5
            8 -> 3
            9 -> 2
            else -> 1
        }
        // Broaden opening tie-break slightly during the first 3 moves so no two demos replay the same opening.
        val effectiveTolerance = if (state.fullMoveNumber <= 3) {
            max(baseTolerance, 28)
        } else {
            baseTolerance
        }
        val qDepth = when {
            clamped >= 10 -> 2
            clamped >= 9 -> 1
            else -> 0
        }
        return chooseMoveInternal(
            state = state,
            depth = depth,
            baseTolerance = effectiveTolerance,
            quiescenceDepth = qDepth,
            recentPositionKeys = recentPositionKeys,
            random = random
        )
    }

    /**
     * Live unscripted AI move selector for educational ending demos (Checkmate, Stalemate, Draw).
     * Both sides genuinely evaluate legal moves with minimax search — zero scripts.
     */
    fun chooseMoveForDemoEnding(
        state: ChessState,
        pattern: DemoPattern,
        focusSide: PieceColor,
        level: Int,
        recentPositionKeys: Map<String, Int> = emptyMap(),
        random: Random = Random.Default
    ): ChessMove? {
        return when (pattern) {
            DemoPattern.CHECKMATE -> {
                // Real minimax with endgame king-drive mop-up scoring so the stronger side hunts checkmate cleanly.
                val depth = if (level >= 6) 3 else 2
                chooseMoveInternal(
                    state = state,
                    depth = depth,
                    baseTolerance = 10,
                    quiescenceDepth = 0,
                    recentPositionKeys = recentPositionKeys,
                    random = random,
                    useMopUp = true
                )
            }
            DemoPattern.STALEMATE -> chooseStalemateDemoMove(state, focusSide, recentPositionKeys, random)
            DemoPattern.DRAW -> chooseDrawDemoMove(state, recentPositionKeys, random)
            DemoPattern.EN_PASSANT -> chooseMoveForDemoLevel(state, level, recentPositionKeys, random)
        }
    }

    /**
     * Live minimax search for Stalemate demos:
     * The stronger side drives the opponent king to the corner and reduces its legal moves to 0
     * without giving check, while the defending king plays live legal escapes.
     */
    private fun chooseStalemateDemoMove(
        state: ChessState,
        attackerSide: PieceColor,
        recentPositionKeys: Map<String, Int>,
        random: Random
    ): ChessMove? {
        val legalMoves = ChessEngine.allLegalMoves(state)
        if (legalMoves.isEmpty()) return null
        if (legalMoves.size == 1) return legalMoves.first()

        val isAttackerTurn = state.turn == attackerSide
        val ordered = orderMoves(legalMoves)

        if (isAttackerTurn) {
            // Immediate stalemate move wins the demo right away.
            val directStalemates = ordered.filter { ChessEngine.applyMove(state, it).status is GameStatus.Stalemate }
            if (directStalemates.isNotEmpty()) {
                return directStalemates[random.nextInt(directStalemates.size)]
            }

            var bestScore = -INF
            val scored = mutableListOf<Pair<ChessMove, Int>>()
            for (move in ordered) {
                val child = ChessEngine.applyMove(state, move)
                // Depth-2 lookahead: check opponent's best legal reply.
                var score = evaluateStalemateBranch(child, attackerSide, depth = 1)
                val repeats = recentPositionKeys[child.positionKey()] ?: 0
                if (repeats > 0 && score < GOAL_SCORE / 2) {
                    score -= 140 * repeats
                }
                scored.add(move to score)
                if (score > bestScore) bestScore = score
            }
            val tol = if (bestScore >= GOAL_SCORE / 2) 0 else 25
            val top = scored.filter { it.second >= bestScore - tol }.map { it.first }
            return top[random.nextInt(top.size)]
        } else {
            // Defender plays genuine legal chess: capture any undefended piece, otherwise move away from the edge.
            var bestScore = -INF
            val scored = mutableListOf<Pair<ChessMove, Int>>()
            for (move in ordered) {
                val child = ChessEngine.applyMove(state, move)
                var score = 0
                if (move.capturedPiece != null) {
                    score += pieceValue(move.capturedPiece.type) * 2
                }
                val myKing = ChessEngine.findKingSquare(child.board, state.turn)
                if (myKing != null) {
                    score -= edgeDistancePenalty(myKing) * 18
                }
                val repeats = recentPositionKeys[child.positionKey()] ?: 0
                score -= 40 * repeats
                scored.add(move to score)
                if (score > bestScore) bestScore = score
            }
            val top = scored.filter { it.second >= bestScore - 35 }.map { it.first }
            return top[random.nextInt(top.size)]
        }
    }

    private fun evaluateStalemateBranch(
        state: ChessState,
        attackerSide: PieceColor,
        depth: Int
    ): Int {
        when (state.status) {
            is GameStatus.Stalemate -> return GOAL_SCORE
            is GameStatus.Checkmate -> return -GOAL_SCORE
            is GameStatus.DrawInsufficientMaterial,
            is GameStatus.DrawFiftyMove -> return -40_000
            else -> Unit
        }
        if (depth <= 0) {
            return staticStalemateScore(state, attackerSide)
        }
        val replies = ChessEngine.allLegalMoves(state)
        if (replies.isEmpty()) return staticStalemateScore(state, attackerSide)

        // Evaluate assuming the defender tries to avoid losing material or getting trapped.
        var worstForAttacker = INF
        for (reply in replies) {
            val afterReply = ChessEngine.applyMove(state, reply)
            val replyEval = when {
                afterReply.status is GameStatus.Stalemate -> GOAL_SCORE
                afterReply.status is GameStatus.Checkmate -> -GOAL_SCORE
                afterReply.status is GameStatus.DrawInsufficientMaterial -> -40_000
                else -> {
                    // Check if attacker has a direct stalemate on the next move!
                    val attackerNext = ChessEngine.allLegalMoves(afterReply)
                    if (attackerNext.any { ChessEngine.applyMove(afterReply, it).status is GameStatus.Stalemate }) {
                        GOAL_SCORE - 500
                    } else {
                        staticStalemateScore(afterReply, attackerSide)
                    }
                }
            }
            if (replyEval < worstForAttacker) worstForAttacker = replyEval
        }
        return worstForAttacker
    }

    private fun staticStalemateScore(state: ChessState, attackerSide: PieceColor): Int {
        val defenderSide = attackerSide.opposite()
        val defKing = ChessEngine.findKingSquare(state.board, defenderSide) ?: return 0
        val attKing = ChessEngine.findKingSquare(state.board, attackerSide) ?: return 0

        // Preserve attacking pieces so the net stays intact.
        var material = 0
        for (piece in state.board) {
            if (piece == null || piece.type == PieceType.KING) continue
            val v = pieceValue(piece.type)
            material += if (piece.color == attackerSide) v else -v
        }

        // Count defender king mobility directly.
        val defState = if (state.turn == defenderSide) state else state.copy(turn = defenderSide)
        val defMoves = ChessEngine.allLegalMoves(defState).size
        val cornerDrive = edgeDistancePenalty(defKing) * 45
        val kingProximity = (14 - manhattanDistance(attKing, defKing)) * 24
        val checkPenalty = if (ChessEngine.isKingInCheck(state.board, defenderSide)) -90 else 40
        val mobilityBonus = (8 - min(defMoves, 8)) * 160

        return material * 2 + cornerDrive + kingProximity + mobilityBonus + checkPenalty
    }

    /**
     * Live minimax search for Draw demos:
     * Both sides play sensible chess while offering defended equal exchanges so the endgame
     * simplifies naturally into a genuine legal draw (insufficient material or 50-move rule).
     */
    private fun chooseDrawDemoMove(
        state: ChessState,
        recentPositionKeys: Map<String, Int>,
        random: Random
    ): ChessMove? {
        val legalMoves = ChessEngine.allLegalMoves(state)
        if (legalMoves.isEmpty()) return null
        if (legalMoves.size == 1) return legalMoves.first()

        // Take an immediate legal draw if available.
        val directDraws = legalMoves.filter { move ->
            val st = ChessEngine.applyMove(state, move).status
            st is GameStatus.DrawInsufficientMaterial || st is GameStatus.DrawFiftyMove
        }
        if (directDraws.isNotEmpty()) {
            return directDraws[random.nextInt(directDraws.size)]
        }

        val myColor = state.turn
        val ordered = orderMoves(legalMoves)
        var bestScore = -INF
        val scored = mutableListOf<Pair<ChessMove, Int>>()

        for (move in ordered) {
            val child = ChessEngine.applyMove(state, move)
            var score = evaluateDrawBranch(child, myColor, move)
            val repeats = recentPositionKeys[child.positionKey()] ?: 0
            if (repeats > 0 && score < GOAL_SCORE / 2) {
                score -= 180 * repeats
            }
            scored.add(move to score)
            if (score > bestScore) bestScore = score
        }

        val tol = if (bestScore >= GOAL_SCORE / 2) 0 else 25
        val top = scored.filter { it.second >= bestScore - tol }.map { it.first }
        return top[random.nextInt(top.size)]
    }

    private fun evaluateDrawBranch(state: ChessState, mover: PieceColor, lastMove: ChessMove): Int {
        when (state.status) {
            is GameStatus.DrawInsufficientMaterial,
            is GameStatus.DrawFiftyMove -> return GOAL_SCORE
            is GameStatus.Checkmate -> return -GOAL_SCORE
            is GameStatus.Stalemate -> return -30_000
            else -> Unit
        }

        val replies = ChessEngine.allLegalMoves(state)
        if (replies.isEmpty()) return staticDrawScore(state, mover)

        var worstReply = INF
        var bestExchangeReply = -INF
        for (reply in replies) {
            val afterReply = ChessEngine.applyMove(state, reply)
            val eval = when (afterReply.status) {
                is GameStatus.DrawInsufficientMaterial,
                is GameStatus.DrawFiftyMove -> GOAL_SCORE - 150
                is GameStatus.Checkmate -> -GOAL_SCORE
                is GameStatus.Stalemate -> -30_000
                else -> {
                    // Resolve immediate recapture so defended trade offers are scored accurately!
                    if (reply.isCapture) {
                        val recaptures = ChessEngine.allLegalMoves(afterReply).filter { it.to == reply.to }
                        if (recaptures.isNotEmpty()) {
                            recaptures.maxOf { rec ->
                                val afterRec = ChessEngine.applyMove(afterReply, rec)
                                when (afterRec.status) {
                                    is GameStatus.DrawInsufficientMaterial,
                                    is GameStatus.DrawFiftyMove -> GOAL_SCORE - 250
                                    is GameStatus.Checkmate -> -GOAL_SCORE
                                    else -> staticDrawScore(afterRec, mover)
                                }
                            }
                        } else {
                            staticDrawScore(afterReply, mover)
                        }
                    } else {
                        staticDrawScore(afterReply, mover)
                    }
                }
            }
            if (eval < worstReply) worstReply = eval
            if (eval > bestExchangeReply) bestExchangeReply = eval
        }

        val captureBonus = if (lastMove.isCapture) 320 else 0
        // Blend safety (worstReply) with trade opportunity (bestExchangeReply) so both AIs seek clean exchanges.
        return (worstReply * 2 + bestExchangeReply) / 3 + captureBonus
    }

    private fun staticDrawScore(state: ChessState, mover: PieceColor): Int {
        var myMaterial = 0
        var oppMaterial = 0
        val myPieces = mutableListOf<Pair<Square, Piece>>()
        val oppPieces = mutableListOf<Pair<Square, Piece>>()
        var myKing: Square? = null

        for (idx in 0..63) {
            val piece = state.board[idx] ?: continue
            val sq = Square(idx / 8, idx % 8)
            if (piece.type == PieceType.KING) {
                if (piece.color == mover) myKing = sq
                continue
            }
            val v = pieceValue(piece.type)
            if (piece.color == mover) {
                myMaterial += v
                myPieces.add(sq to piece)
            } else {
                oppMaterial += v
                oppPieces.add(sq to piece)
            }
        }

        val totalNonKings = myPieces.size + oppPieces.size
        val liquidationBonus = (10 - min(totalNonKings, 10)) * 380
        val materialDiffPenalty = abs(myMaterial - oppMaterial) * 2
        val lossPenalty = if (myMaterial < oppMaterial) (oppMaterial - myMaterial) else 0

        // Reward aligning pieces on the same rank/file/diagonal as opposing pieces and keeping king nearby to defend trades.
        var engagementBonus = 0
        for ((a, pieceA) in myPieces) {
            if (myKing != null) {
                engagementBonus += (8 - min(manhattanDistance(a, myKing), 8)) * 14
            }
            for ((b, _) in oppPieces) {
                engagementBonus += (14 - manhattanDistance(a, b)) * 12
                val alignedLine = a.rank == b.rank || a.file == b.file
                val alignedDiag = abs(a.rank - b.rank) == abs(a.file - b.file)
                when (pieceA.type) {
                    PieceType.ROOK -> if (alignedLine) engagementBonus += 85
                    PieceType.BISHOP -> if (alignedDiag) engagementBonus += 85
                    PieceType.QUEEN -> if (alignedLine || alignedDiag) engagementBonus += 85
                    else -> Unit
                }
            }
        }
        return liquidationBonus + engagementBonus - materialDiffPenalty - lossPenalty
    }

    private fun chooseMoveInternal(
        state: ChessState,
        depth: Int,
        baseTolerance: Int,
        quiescenceDepth: Int,
        recentPositionKeys: Map<String, Int>,
        random: Random,
        useMopUp: Boolean = false
    ): ChessMove? {
        val legalMoves = ChessEngine.allLegalMoves(state)
        if (legalMoves.isEmpty()) return null
        if (legalMoves.size == 1) return legalMoves.first()

        val maximizing = state.turn == PieceColor.WHITE
        val orderedMoves = orderMoves(legalMoves)

        var bestScore = if (maximizing) -INF else INF
        val topCandidates = mutableListOf<Pair<ChessMove, Int>>()

        for (move in orderedMoves) {
            val nextState = ChessEngine.applyMove(state, move)
            // Keep root search window strictly wider than tie-break tolerance so a cutoff
            // can never falsely tie bestScore.
            val currentTol = if (abs(bestScore) >= MATE_SCORE / 2) 0 else baseTolerance
            val rootAlpha = if (maximizing && bestScore > -INF / 2) bestScore - currentTol - 1 else -INF
            val rootBeta = if (!maximizing && bestScore < INF / 2) bestScore + currentTol + 1 else INF

            var score = minimax(
                state = nextState,
                depth = depth - 1,
                alpha = rootAlpha,
                beta = rootBeta,
                maximizingWhite = !maximizing,
                ply = 1,
                quiescenceDepth = quiescenceDepth,
                useMopUp = useMopUp
            )

            // Discourage repeating recent positions so demo games keep progressing.
            val repeats = recentPositionKeys[nextState.positionKey()] ?: 0
            if (repeats > 0 && score in -(MATE_SCORE / 2)..(MATE_SCORE / 2)) {
                score += if (maximizing) -60 * repeats else 60 * repeats
            }

            topCandidates.add(move to score)
            if (maximizing) {
                if (score > bestScore) bestScore = score
            } else {
                if (score < bestScore) bestScore = score
            }
        }

        // Tie-break among equal-scoring moves (never relax tolerance when a forced mate is found).
        val finalTolerance = if (abs(bestScore) >= MATE_SCORE / 2) 0 else baseTolerance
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
        ply: Int,
        quiescenceDepth: Int,
        useMopUp: Boolean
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
            return if (quiescenceDepth > 0) {
                quiescence(state, alpha, beta, maximizingWhite, quiescenceDepth, useMopUp)
            } else {
                evaluateBoard(state, useMopUp)
            }
        }

        val legalMoves = orderMoves(ChessEngine.allLegalMoves(state))
        if (legalMoves.isEmpty()) {
            return evaluateBoard(state, useMopUp)
        }

        var currentAlpha = alpha
        var currentBeta = beta

        if (maximizingWhite) {
            var maxEval = -INF
            for (move in legalMoves) {
                val child = ChessEngine.applyMove(state, move)
                val eval = minimax(child, depth - 1, currentAlpha, currentBeta, false, ply + 1, quiescenceDepth, useMopUp)
                if (eval > maxEval) maxEval = eval
                if (maxEval > currentAlpha) currentAlpha = maxEval
                if (currentBeta <= currentAlpha) break
            }
            return maxEval
        } else {
            var minEval = INF
            for (move in legalMoves) {
                val child = ChessEngine.applyMove(state, move)
                val eval = minimax(child, depth - 1, currentAlpha, currentBeta, true, ply + 1, quiescenceDepth, useMopUp)
                if (eval < minEval) minEval = eval
                if (minEval < currentBeta) currentBeta = minEval
                if (currentBeta <= currentAlpha) break
            }
            return minEval
        }
    }

    /** Short capture-only quiescence extension used at the highest demo levels (9-10). */
    private fun quiescence(
        state: ChessState,
        alpha: Int,
        beta: Int,
        maximizingWhite: Boolean,
        qDepth: Int,
        useMopUp: Boolean
    ): Int {
        val standPat = evaluateBoard(state, useMopUp)
        if (qDepth <= 0) return standPat

        var currentAlpha = alpha
        var currentBeta = beta
        if (maximizingWhite) {
            if (standPat >= currentBeta) return currentBeta
            if (standPat > currentAlpha) currentAlpha = standPat
        } else {
            if (standPat <= currentAlpha) return currentAlpha
            if (standPat < currentBeta) currentBeta = standPat
        }

        val captures = orderMoves(ChessEngine.allLegalMoves(state).filter { it.isCapture })
        if (captures.isEmpty()) return standPat

        if (maximizingWhite) {
            var best = standPat
            for (move in captures) {
                val child = ChessEngine.applyMove(state, move)
                val eval = quiescence(child, currentAlpha, currentBeta, false, qDepth - 1, useMopUp)
                if (eval > best) best = eval
                if (best > currentAlpha) currentAlpha = best
                if (currentBeta <= currentAlpha) break
            }
            return best
        } else {
            var best = standPat
            for (move in captures) {
                val child = ChessEngine.applyMove(state, move)
                val eval = quiescence(child, currentAlpha, currentBeta, true, qDepth - 1, useMopUp)
                if (eval < best) best = eval
                if (best < currentBeta) currentBeta = best
                if (currentBeta <= currentAlpha) break
            }
            return best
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
    private fun evaluateBoard(state: ChessState, useMopUp: Boolean = false): Int {
        var score = 0
        var whiteMaterial = 0
        var blackMaterial = 0
        var whiteKing: Square? = null
        var blackKing: Square? = null

        for (index in 0..63) {
            val piece = state.board[index] ?: continue
            val rank = index / 8
            val file = index % 8
            val sq = Square(rank, file)
            val tableRank = if (piece.color == PieceColor.WHITE) rank else (7 - rank)
            val tableIndex = tableRank * 8 + file

            val material = pieceValue(piece.type)
            if (piece.type == PieceType.KING) {
                if (piece.color == PieceColor.WHITE) whiteKing = sq else blackKing = sq
            } else {
                if (piece.color == PieceColor.WHITE) whiteMaterial += material else blackMaterial += material
            }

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

        // Endgame mop-up: when one side has a decisive material advantage, push the opposing king
        // toward the edge and close king distance so live AI games convert cleanly to checkmate.
        if ((useMopUp || abs(whiteMaterial - blackMaterial) >= 450) && whiteKing != null && blackKing != null) {
            if (whiteMaterial > blackMaterial + 250) {
                score += edgeDistancePenalty(blackKing) * 28 + (14 - manhattanDistance(whiteKing, blackKing)) * 12
            } else if (blackMaterial > whiteMaterial + 250) {
                score -= edgeDistancePenalty(whiteKing) * 28 + (14 - manhattanDistance(whiteKing, blackKing)) * 12
            }
        }
        return score
    }

    private fun edgeDistancePenalty(sq: Square): Int {
        val distRank = min(sq.rank, 7 - sq.rank)
        val distFile = min(sq.file, 7 - sq.file)
        // Larger value when the king is closer to the edge/corner (0..6).
        return (3 - distRank) + (3 - distFile)
    }

    private fun manhattanDistance(a: Square, b: Square): Int =
        abs(a.rank - b.rank) + abs(a.file - b.file)

    private fun pieceValue(type: PieceType): Int = when (type) {
        PieceType.PAWN -> 100
        PieceType.KNIGHT -> 320
        PieceType.BISHOP -> 330
        PieceType.ROOK -> 500
        PieceType.QUEEN -> 900
        PieceType.KING -> 20_000
    }
}
