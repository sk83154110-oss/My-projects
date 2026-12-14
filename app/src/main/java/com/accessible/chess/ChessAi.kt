package com.accessible.chess

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** Offline AI difficulty levels driven by the unified 10..100 strength scale. */
enum class AiDifficulty(
    val label: String,
    val strength: Int,
    val depth: Int,
    val description: String
) {
    EASY("Easy", 25, 1, "Strength 25%"),
    MEDIUM("Medium", 60, 2, "Strength 60%"),
    HARD("Hard", 100, 3, "Strength 100%")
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

    private val openingHistoryLock = Any()
    private val lastOpeningChoiceByKey = mutableMapOf<String, String>()
    private val recentInitialOpenings = ArrayDeque<String>()

    /**
     * Curated classical opening book keyed by board positionKey().
     * Built lazily from legal move sequences so every entry is guaranteed legal.
     */
    private val openingBook: Map<String, List<String>> by lazy { buildOpeningBook() }

    /** Resets opening repetition memory (helpful for deterministic tests). */
    internal fun resetOpeningHistory() {
        synchronized(openingHistoryLock) {
            lastOpeningChoiceByKey.clear()
            recentInitialOpenings.clear()
        }
    }

    /** Maps Computer vs Computer level 1..10 directly onto strength 10..100. */
    fun strengthForDemoLevel(level: Int): Int = level.coerceIn(1, 10) * 10

    /**
     * Probability (0.0..0.85) of playing a random legal move instead of the searched move.
     * Strictly decreasing from strength 10 (almost random) down to strength 100 (never random).
     */
    fun randomMoveProbabilityForStrength(strength: Int): Double {
        val s = strength.coerceIn(10, 100)
        if (s >= 100) return 0.0
        val t = (100 - s) / 90.0
        return (0.85 * t * t * (0.45 + 0.55 * t)).coerceIn(0.0, 0.85)
    }

    /** Search depth controlled monotonically by strength 10..100. */
    fun searchDepthForStrength(strength: Int, nonKingPieceCount: Int = 30): Int {
        val s = strength.coerceIn(10, 100)
        return when {
            s <= 30 -> 1
            s <= 65 -> 2
            s >= 100 && nonKingPieceCount <= 10 -> 4
            else -> 3
        }
    }

    /** Capture-only quiescence depth controlled monotonically by strength 10..100. */
    fun quiescenceDepthForStrength(strength: Int): Int {
        val s = strength.coerceIn(10, 100)
        return when {
            s < 45 -> 0
            s < 75 -> 1
            s < 95 -> 2
            else -> 3
        }
    }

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
     * Picks a legal move for [state.turn] driven by [difficulty.strength] (Easy=25, Medium=60, Hard=100).
     */
    fun chooseMove(
        state: ChessState,
        difficulty: AiDifficulty,
        recentPositionKeys: Map<String, Int> = emptyMap(),
        random: Random = Random.Default
    ): ChessMove? {
        return chooseMoveWithStrength(
            state = state,
            strength = difficulty.strength,
            recentPositionKeys = recentPositionKeys,
            random = random
        )
    }

    /**
     * Picks a live AI move for unscripted Computer vs Computer level 1..10.
     * Scales defense of threatened pieces, king safety, development, reply lookahead,
     * soundness-checked tactical bait, and believable mistakes with level while keeping
     * per-move search strictly bounded. Play vs Computer (`chooseMove`) is unchanged.
     */
    fun chooseMoveForDemoLevel(
        state: ChessState,
        level: Int,
        recentPositionKeys: Map<String, Int> = emptyMap(),
        random: Random = Random.Default
    ): ChessMove? {
        return chooseDemoMoveInternal(
            state = state,
            level = level.coerceIn(1, 10),
            recentPositionKeys = recentPositionKeys,
            random = random
        )
    }

    /**
     * Unified move selector parameterized by [strength] in 10..100.
     * Controls both random-move frequency and search/quiescence depth together,
     * and selects a fresh opening every game (sound at high strength, optionally careless at low strength).
     */
    fun chooseMoveWithStrength(
        state: ChessState,
        strength: Int,
        recentPositionKeys: Map<String, Int> = emptyMap(),
        random: Random = Random.Default
    ): ChessMove? {
        val legalMoves = ChessEngine.allLegalMoves(state)
        if (legalMoves.isEmpty()) return null
        if (legalMoves.size == 1) return legalMoves.first()

        val clampedStrength = strength.coerceIn(10, 100)
        val randomProb = randomMoveProbabilityForStrength(clampedStrength)

        // 1. Fresh opening selection whenever the position is in the classical opening book.
        val posKey = state.positionKey()
        val bookCandidates = openingBook[posKey]
        if (!bookCandidates.isNullOrEmpty()) {
            val openingMove = selectOpeningMove(
                posKey = posKey,
                isInitialPosition = state.fullMoveNumber == 1 && state.turn == PieceColor.WHITE,
                legalMoves = legalMoves,
                bookUcis = bookCandidates,
                strength = clampedStrength,
                randomProb = randomProb,
                random = random
            )
            if (openingMove != null) return openingMove
        }

        // 2. Strength-controlled random legal move chance (almost random at 10%, 0% at 100%).
        if (randomProb > 0.0 && random.nextDouble() < randomProb) {
            // Medium+ (strength >= 55) still takes an obvious checkmate-in-1 if on the board.
            if (clampedStrength >= 55) {
                val mateInOne = legalMoves.firstOrNull { ChessEngine.applyMove(state, it).status is GameStatus.Checkmate }
                if (mateInOne != null) return mateInOne
            }
            return legalMoves[random.nextInt(legalMoves.size)]
        }

        // 3. Strength-controlled minimax + quiescence search.
        val nonKingPieces = state.board.count { it != null && it.type != PieceType.KING }
        val depth = searchDepthForStrength(clampedStrength, nonKingPieces)
        val qDepth = quiescenceDepthForStrength(clampedStrength)
        val evalNoise = when {
            clampedStrength >= 100 -> 0
            clampedStrength >= 90 -> 8
            clampedStrength >= 80 -> 15
            clampedStrength >= 70 -> 24
            clampedStrength >= 60 -> 38
            clampedStrength >= 50 -> 58
            clampedStrength >= 40 -> 85
            clampedStrength >= 30 -> 115
            clampedStrength >= 20 -> 145
            else -> 180
        }

        return chooseMoveInternal(
            state = state,
            depth = depth,
            baseTolerance = if (clampedStrength >= 100) 0 else max(2, evalNoise / 5),
            quiescenceDepth = qDepth,
            recentPositionKeys = recentPositionKeys,
            random = random,
            evalNoise = evalNoise
        )
    }

    private fun selectOpeningMove(
        posKey: String,
        isInitialPosition: Boolean,
        legalMoves: List<ChessMove>,
        bookUcis: List<String>,
        strength: Int,
        randomProb: Double,
        random: Random
    ): ChessMove? {
        val legalByUci = legalMoves.associateBy { moveUci(it) }
        val soundMoves = bookUcis.mapNotNull { legalByUci[it] }
        if (soundMoves.isEmpty()) return null

        // Low strength (< 55) may play a careless random legal opening move; higher strength stays sound.
        val playCarelessOpening = strength < 55 && random.nextDouble() < randomProb
        val candidatePool = if (playCarelessOpening) legalMoves else soundMoves

        val chosen = synchronized(openingHistoryLock) {
            val lastChoice = lastOpeningChoiceByKey[posKey]
            val filtered = if (isInitialPosition) {
                candidatePool.filterNot { moveUci(it) in recentInitialOpenings }
                    .ifEmpty { candidatePool.filterNot { moveUci(it) == lastChoice } }
                    .ifEmpty { candidatePool }
            } else {
                candidatePool.filterNot { moveUci(it) == lastChoice }
                    .ifEmpty { candidatePool }
            }
            val pick = filtered[random.nextInt(filtered.size)]
            val pickUci = moveUci(pick)
            lastOpeningChoiceByKey[posKey] = pickUci
            if (isInitialPosition) {
                recentInitialOpenings.addLast(pickUci)
                val maxRecent = min(4, max(1, candidatePool.size - 1))
                while (recentInitialOpenings.size > maxRecent) {
                    recentInitialOpenings.removeFirst()
                }
            }
            pick
        }
        return chosen
    }

    private fun moveUci(move: ChessMove): String =
        "${move.from.toAlgebraic()}${move.to.toAlgebraic()}"

    private fun buildOpeningBook(): Map<String, List<String>> {
        val book = mutableMapOf<String, MutableList<String>>()
        val start = ChessEngine.initialState()

        fun register(prefixUcis: List<String>, replies: List<String>) {
            var state = start
            for (uci in prefixUcis) {
                val move = ChessEngine.allLegalMoves(state).firstOrNull { moveUci(it) == uci } ?: return
                state = ChessEngine.applyMove(state, move)
            }
            val legalUcis = ChessEngine.allLegalMoves(state).map { moveUci(it) }.toSet()
            val validReplies = replies.filter { it in legalUcis }
            if (validReplies.isNotEmpty()) {
                val list = book.getOrPut(state.positionKey()) { mutableListOf() }
                for (r in validReplies) {
                    if (r !in list) list.add(r)
                }
            }
        }

        // Move 1 for White: 7 diverse sound classical openings
        register(emptyList(), listOf("e2e4", "d2d4", "c2c4", "g1f3", "b2b3", "g2g3", "b1c3"))

        // Move 1 replies for Black against each sound White opening
        register(listOf("e2e4"), listOf("e7e5", "c7c5", "e7e6", "c7c6", "d7d6", "g8f6"))
        register(listOf("d2d4"), listOf("d7d5", "g8f6", "e7e6", "f7f5", "c7c5"))
        register(listOf("c2c4"), listOf("e7e5", "g8f6", "c7c5", "e7e6", "c7c6"))
        register(listOf("g1f3"), listOf("d7d5", "g8f6", "c7c5", "e7e6", "b8c6"))
        register(listOf("b2b3"), listOf("e7e5", "d7d5", "g8f6", "c7c5"))
        register(listOf("g2g3"), listOf("d7d5", "e7e5", "g8f6", "c7c5"))
        register(listOf("b1c3"), listOf("d7d5", "e7e5", "g8f6", "c7c5"))

        // Move 2 and Move 3 sound continuations
        register(listOf("e2e4", "e7e5"), listOf("g1f3", "f1c4", "b1c3", "d2d4"))
        register(listOf("e2e4", "e7e5", "g1f3"), listOf("b8c6", "g8f6", "d7d6"))
        register(listOf("e2e4", "e7e5", "g1f3", "b8c6"), listOf("f1b5", "f1c4", "d2d4", "b1c3"))
        register(listOf("e2e4", "c7c5"), listOf("g1f3", "b1c3", "c2c3", "d2d4"))
        register(listOf("e2e4", "c7c5", "g1f3"), listOf("d7d6", "b8c6", "e7e6"))
        register(listOf("e2e4", "e7e6"), listOf("d2d4", "g1f3", "b1c3"))
        register(listOf("e2e4", "e7e6", "d2d4"), listOf("d7d5"))
        register(listOf("e2e4", "c7c6"), listOf("d2d4", "b1c3", "g1f3"))
        register(listOf("e2e4", "c7c6", "d2d4"), listOf("d7d5"))

        register(listOf("d2d4", "d7d5"), listOf("c2c4", "g1f3", "c1f4", "b1c3"))
        register(listOf("d2d4", "d7d5", "c2c4"), listOf("e7e6", "c7c6", "d5c4"))
        register(listOf("d2d4", "g8f6"), listOf("c2c4", "g1f3", "c1f4", "b1c3"))
        register(listOf("d2d4", "g8f6", "c2c4"), listOf("e7e6", "g7g6", "c7c5"))
        register(listOf("d2d4", "e7e6"), listOf("c2c4", "g1f3", "c1f4"))

        register(listOf("c2c4", "e7e5"), listOf("b1c3", "g2g3", "g1f3"))
        register(listOf("c2c4", "g8f6"), listOf("b1c3", "g1f3", "g2g3"))
        register(listOf("c2c4", "c7c5"), listOf("b1c3", "g1f3", "g2g3"))

        register(listOf("g1f3", "d7d5"), listOf("d2d4", "g2g3", "c2c4", "b2b3"))
        register(listOf("g1f3", "g8f6"), listOf("c2c4", "g2g3", "d2d4", "b2b3"))
        register(listOf("b2b3", "e7e5"), listOf("c1b2", "e2e3", "g1f3"))
        register(listOf("g2g3", "d7d5"), listOf("f1g2", "g1f3", "d2d3"))
        register(listOf("b1c3", "d7d5"), listOf("e2e4", "d2d4", "g1f3"))

        return book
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
        useMopUp: Boolean = false,
        evalNoise: Int = 0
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
            // Keep root search window strictly wider than tie-break tolerance + eval noise
            // so an alpha-beta cutoff can never distort noisy candidate scoring.
            val currentTol = if (abs(bestScore) >= MATE_SCORE / 2) 0 else (baseTolerance + evalNoise)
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

            // Apply strength-controlled root evaluation noise on non-mate positions.
            if (evalNoise > 0 && abs(score) < MATE_SCORE / 2) {
                score += random.nextInt(-evalNoise, evalNoise + 1)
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

    // =========================================================================
    // Realistic Skill-Level Engine for Live Computer vs Computer (Levels 1..10)
    // =========================================================================

    private class DemoSearchBudget(
        private val maxNodes: Int,
        private val deadlineNanos: Long
    ) {
        var nodes: Int = 0
            private set
        var exhausted: Boolean = false
            private set

        fun tick(): Boolean {
            if (exhausted) return true
            nodes++
            if (nodes >= maxNodes) {
                exhausted = true
                return true
            }
            if ((nodes and 63) == 0 && System.nanoTime() >= deadlineNanos) {
                exhausted = true
                return true
            }
            return false
        }
    }

    private data class ScoredDemoMove(
        val move: ChessMove,
        val nextState: ChessState,
        val deepScore: Int,      // Mover's perspective (higher is better for side to move)
        val shallowScore: Int    // 1-ply static score from mover's perspective (tempting immediate gain)
    )

    private fun chooseDemoMoveInternal(
        state: ChessState,
        level: Int,
        recentPositionKeys: Map<String, Int>,
        random: Random
    ): ChessMove? {
        val legalMoves = ChessEngine.allLegalMoves(state)
        if (legalMoves.isEmpty()) return null
        if (legalMoves.size == 1) return legalMoves.first()

        val strength = strengthForDemoLevel(level)
        val randomProb = randomMoveProbabilityForStrength(strength)

        // 1. Preserve existing fresh opening book variety (sound at high levels, careless allowed at low levels).
        val posKey = state.positionKey()
        val bookCandidates = openingBook[posKey]
        if (!bookCandidates.isNullOrEmpty()) {
            val openingMove = selectOpeningMove(
                posKey = posKey,
                isInitialPosition = state.fullMoveNumber == 1 && state.turn == PieceColor.WHITE,
                legalMoves = legalMoves,
                bookUcis = bookCandidates,
                strength = strength,
                randomProb = randomProb,
                random = random
            )
            if (openingMove != null) return openingMove
        }

        val mover = state.turn
        val maximizing = mover == PieceColor.WHITE
        val nonKingPieces = state.board.count { it != null && it.type != PieceType.KING }

        // 2. Level-scaled depth, quiescence, and strict node/time budget so moves never stall.
        val depth = when {
            level <= 2 -> 1
            level <= 6 -> 2
            level == 10 && nonKingPieces <= 10 -> 4
            else -> 3
        }
        val qDepth = when {
            level <= 2 -> 0
            level <= 4 -> 1
            level <= 8 -> 2
            else -> 3
        }
        val allowCheckQuiescence = level >= 7
        val maxNodes = when {
            level <= 2 -> 2_500
            level <= 4 -> 5_000
            level <= 6 -> 8_500
            level <= 8 -> 13_000
            else -> 18_000
        }
        val maxTimeMs = when {
            level <= 4 -> 120L
            level <= 7 -> 160L
            else -> 220L
        }
        val budget = DemoSearchBudget(
            maxNodes = maxNodes,
            deadlineNanos = System.nanoTime() + maxTimeMs * 1_000_000L
        )

        val orderedMoves = orderMoves(legalMoves)

        // Always take an immediate checkmate at level 5+.
        if (level >= 5) {
            val mateNow = orderedMoves.firstOrNull { ChessEngine.applyMove(state, it).status is GameStatus.Checkmate }
            if (mateNow != null) return mateNow
        }

        // 3. Score every legal move using level-aware search + 1-ply shallow view.
        val scored = ArrayList<ScoredDemoMove>(orderedMoves.size)
        var bestWhiteScore = if (maximizing) -INF else INF

        for (move in orderedMoves) {
            val nextState = ChessEngine.applyMove(state, move)
            val rawShallowWhite = when (val st = nextState.status) {
                is GameStatus.Checkmate -> if (st.winner == PieceColor.WHITE) MATE_SCORE - 1 else -(MATE_SCORE - 1)
                is GameStatus.Stalemate,
                is GameStatus.DrawInsufficientMaterial,
                is GameStatus.DrawFiftyMove -> 0
                else -> evaluateBoard(nextState)
            }
            val shallowMoverScore = if (maximizing) rawShallowWhite else -rawShallowWhite

            var whiteScore = if (budget.exhausted) {
                evaluateDemoBoard(nextState, level)
            } else {
                val rootAlpha = if (maximizing && bestWhiteScore > -INF / 2) bestWhiteScore - 350 else -INF
                val rootBeta = if (!maximizing && bestWhiteScore < INF / 2) bestWhiteScore + 350 else INF
                demoMinimax(
                    state = nextState,
                    depth = depth - 1,
                    alpha = rootAlpha,
                    beta = rootBeta,
                    maximizingWhite = !maximizing,
                    ply = 1,
                    quiescenceDepth = qDepth,
                    allowCheckQuiescence = allowCheckQuiescence,
                    level = level,
                    budget = budget
                )
            }

            // Discourage repeating recent positions so games keep progressing.
            val repeats = recentPositionKeys[nextState.positionKey()] ?: 0
            if (repeats > 0 && abs(whiteScore) < MATE_SCORE / 2) {
                whiteScore += if (maximizing) -65 * repeats else 65 * repeats
            }

            val moverScore = if (maximizing) whiteScore else -whiteScore
            scored.add(
                ScoredDemoMove(
                    move = move,
                    nextState = nextState,
                    deepScore = moverScore,
                    shallowScore = shallowMoverScore
                )
            )
            if (maximizing) {
                if (whiteScore > bestWhiteScore) bestWhiteScore = whiteScore
            } else {
                if (whiteScore < bestWhiteScore) bestWhiteScore = whiteScore
            }
        }

        val sortedByDeep = scored.sortedByDescending { it.deepScore }
        val bestDeepScore = sortedByDeep.first().deepScore

        // 4. Purposeful bait / sound tactical trap bonus (levels 5..10, bounded & soundness-checked).
        val adjusted = if (level >= 5 && abs(bestDeepScore) < MATE_SCORE / 2 && !budget.exhausted) {
            applySoundBaitBonuses(
                sortedCandidates = sortedByDeep,
                bestDeepScore = bestDeepScore,
                mover = mover,
                level = level,
                budget = budget
            )
        } else {
            sortedByDeep
        }

        val ranked = adjusted.sortedByDescending { it.deepScore }
        val topScore = ranked.first().deepScore

        // 5. Level 10 plays cleanly with zero mistakes and zero noise.
        if (level >= 10) {
            val tieTol = if (abs(topScore) >= MATE_SCORE / 2) 0 else 4
            val bestMoves = ranked.filter { it.deepScore >= topScore - tieTol }.map { it.move }
            return bestMoves[random.nextInt(bestMoves.size)]
        }

        // 6. Human-like believable mistake roll (decreases smoothly from Level 1 to Level 9).
        val mistakeProb = when (level) {
            1 -> 0.74
            2 -> 0.58
            3 -> 0.45
            4 -> 0.34
            5 -> 0.25
            6 -> 0.17
            7 -> 0.11
            8 -> 0.06
            else -> 0.03
        }

        if (random.nextDouble() < mistakeProb && ranked.size > 1) {
            val mistakePick = pickBelievableDemoMistake(
                ranked = ranked,
                level = level,
                random = random
            )
            if (mistakePick != null) return mistakePick
        }

        // 7. Standard move selection with mild level-scaled evaluation noise on non-mate positions.
        val evalNoise = when (level) {
            9 -> 6
            8 -> 12
            7 -> 18
            6 -> 28
            5 -> 40
            4 -> 56
            3 -> 72
            2 -> 90
            else -> 110
        }
        val noisyRanked = ranked.map { candidate ->
            val noisy = if (evalNoise > 0 && abs(candidate.deepScore) < MATE_SCORE / 2) {
                candidate.deepScore + random.nextInt(-evalNoise, evalNoise + 1)
            } else {
                candidate.deepScore
            }
            candidate.move to noisy
        }
        val bestNoisy = noisyRanked.maxOf { it.second }
        val tol = if (abs(topScore) >= MATE_SCORE / 2) 0 else max(4, evalNoise / 4)
        val picks = noisyRanked.filter { it.second >= bestNoisy - tol }.map { it.first }
        return picks[random.nextInt(picks.size)]
    }

    /**
     * Checks top sound candidate moves to see whether any offers a pawn or minor piece as
     * genuine tactical bait: if the opponent accepts, the mover wins stronger material / decisive
     * advantage; if the opponent declines, the move remains sound (close to [bestDeepScore]).
     */
    private fun applySoundBaitBonuses(
        sortedCandidates: List<ScoredDemoMove>,
        bestDeepScore: Int,
        mover: PieceColor,
        level: Int,
        budget: DemoSearchBudget
    ): List<ScoredDemoMove> {
        val maximizing = mover == PieceColor.WHITE
        val maxBonus = if (level >= 9) 28 else 45
        val soundWindow = if (level >= 9) 25 else 42
        val result = sortedCandidates.toMutableList()
        var inspected = 0

        for (i in result.indices) {
            if (inspected >= 4 || budget.exhausted) break
            val candidate = result[i]
            // Never reward a clearly losing or unsound trap when a sound move exists.
            if (candidate.deepScore < bestDeepScore - soundWindow) break
            if (abs(candidate.deepScore) >= MATE_SCORE / 2) continue

            // Find opponent legal captures of our pawn or minor piece (bait candidates).
            val oppMoves = ChessEngine.allLegalMoves(candidate.nextState)
            val baitCaptures = oppMoves
                .filter { cap ->
                    val victim = cap.capturedPiece
                    victim != null && victim.color == mover &&
                        (victim.type == PieceType.PAWN || victim.type == PieceType.KNIGHT || victim.type == PieceType.BISHOP)
                }
                .sortedByDescending { pieceValue(it.capturedPiece!!.type) }
                .take(2)
            if (baitCaptures.isEmpty()) continue
            inspected++

            var bestTrapGain = 0
            for (oppCap in baitCaptures) {
                if (budget.exhausted) break
                val afterAccept = ChessEngine.applyMove(candidate.nextState, oppCap)
                val acceptWhiteScore = demoMinimax(
                    state = afterAccept,
                    depth = 2,
                    alpha = -INF,
                    beta = INF,
                    maximizingWhite = maximizing,
                    ply = 2,
                    quiescenceDepth = 2,
                    allowCheckQuiescence = true,
                    level = level,
                    budget = budget
                )
                val moverAcceptScore = if (maximizing) acceptWhiteScore else -acceptWhiteScore
                val gainIfAccepted = moverAcceptScore - candidate.deepScore
                // Require genuine tactical payoff (>= 1.6 pawns / winning back stronger material).
                if (gainIfAccepted >= 160 && moverAcceptScore >= bestDeepScore + 120) {
                    if (gainIfAccepted > bestTrapGain) bestTrapGain = gainIfAccepted
                }
            }

            if (bestTrapGain > 0) {
                val bonus = min(maxBonus, bestTrapGain / 7)
                result[i] = candidate.copy(deepScore = candidate.deepScore + bonus)
            }
        }
        return result
    }

    /**
     * Chooses a plausible, human-like mistake among legal moves rather than uniform random noise:
     * - Low/mid levels can be tempted by shallow-looking moves (such as grabbing a poisoned pawn
     *   or playing an active move that overlooks a threat).
     * - High levels (7..9) only make occasional mild positional inaccuracies, avoiding gross blunders.
     */
    private fun pickBelievableDemoMistake(
        ranked: List<ScoredDemoMove>,
        level: Int,
        random: Random
    ): ChessMove? {
        if (ranked.size <= 1) return null
        val topScore = ranked.first().deepScore
        val nonSelfMate = ranked.filter { it.deepScore > -(MATE_SCORE / 2) }
        val safePool = if (nonSelfMate.size > 1) nonSelfMate else ranked

        // 1. Tempting shallow-horizon trap (e.g., poisoned pawn that looks great at 1-ply
        //    but loses material after the opponent's tactical reply).
        if (level <= 7) {
            val bestShallow = safePool.maxOf { it.shallowScore }
            val temptingTraps = safePool.filter { candidate ->
                candidate.shallowScore >= bestShallow - 60 &&
                    candidate.deepScore < topScore - 90 &&
                    (candidate.move.isCapture || candidate.nextState.status is GameStatus.Check)
            }
            val trapChance = when {
                level <= 3 -> 0.55
                level <= 5 -> 0.38
                else -> 0.18
            }
            if (temptingTraps.isNotEmpty() && random.nextDouble() < trapChance) {
                return temptingTraps[random.nextInt(temptingTraps.size)].move
            }
        }

        // 2. High levels (7..9): mild human inaccuracies among genuinely playable alternatives.
        if (level >= 7) {
            val maxDrop = when (level) {
                9 -> 65
                8 -> 115
                else -> 165
            }
            val mildAlternatives = safePool.drop(1).filter { it.deepScore >= topScore - maxDrop }
            if (mildAlternatives.isNotEmpty()) {
                return mildAlternatives[random.nextInt(min(3, mildAlternatives.size))].move
            }
            return null
        }

        // 3. Middle levels (4..6): plausible active/developing moves from upper half of candidates.
        if (level >= 4) {
            val blended = safePool.drop(1).sortedByDescending { candidate ->
                val activityBonus = when {
                    candidate.move.isCastling -> 45
                    candidate.move.isCapture -> 30
                    candidate.move.piece.type == PieceType.KNIGHT || candidate.move.piece.type == PieceType.BISHOP -> 22
                    else -> 0
                }
                (candidate.deepScore * 2 + candidate.shallowScore) / 3 + activityBonus
            }
            val poolSize = max(2, min(6, (blended.size + 1) / 2))
            val slice = blended.take(poolSize)
            return slice[random.nextInt(slice.size)].move
        }

        // 4. Lower levels (1..3): overlook tactics/threats and pick from plausible non-best moves
        //    (biased toward piece moves, captures, and central pushes rather than uniform nonsense).
        val nonBest = ranked.drop(1)
        val plausible = nonBest.sortedByDescending { candidate ->
            val pieceActivity = when {
                candidate.move.isCapture -> 35
                candidate.move.piece.type == PieceType.KNIGHT || candidate.move.piece.type == PieceType.BISHOP -> 24
                candidate.move.to.file in 2..5 && candidate.move.to.rank in 2..5 -> 18
                else -> 0
            }
            candidate.shallowScore + pieceActivity
        }
        val poolSize = max(2, min(plausible.size, (plausible.size * 3 + 4) / 5))
        val slice = plausible.take(poolSize)
        return slice[random.nextInt(slice.size)].move
    }

    private fun demoMinimax(
        state: ChessState,
        depth: Int,
        alpha: Int,
        beta: Int,
        maximizingWhite: Boolean,
        ply: Int,
        quiescenceDepth: Int,
        allowCheckQuiescence: Boolean,
        level: Int,
        budget: DemoSearchBudget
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

        if (budget.tick()) {
            return evaluateDemoBoard(state, level)
        }

        if (depth <= 0) {
            return if (quiescenceDepth > 0) {
                demoQuiescence(
                    state = state,
                    alpha = alpha,
                    beta = beta,
                    maximizingWhite = maximizingWhite,
                    qDepth = quiescenceDepth,
                    qPly = 0,
                    allowCheckQuiescence = allowCheckQuiescence,
                    level = level,
                    budget = budget
                )
            } else {
                evaluateDemoBoard(state, level)
            }
        }

        val legalMoves = orderMoves(ChessEngine.allLegalMoves(state))
        if (legalMoves.isEmpty()) {
            return evaluateDemoBoard(state, level)
        }

        var currentAlpha = alpha
        var currentBeta = beta

        if (maximizingWhite) {
            var maxEval = -INF
            for (move in legalMoves) {
                val child = ChessEngine.applyMove(state, move)
                val eval = demoMinimax(
                    state = child,
                    depth = depth - 1,
                    alpha = currentAlpha,
                    beta = currentBeta,
                    maximizingWhite = false,
                    ply = ply + 1,
                    quiescenceDepth = quiescenceDepth,
                    allowCheckQuiescence = allowCheckQuiescence,
                    level = level,
                    budget = budget
                )
                if (eval > maxEval) maxEval = eval
                if (maxEval > currentAlpha) currentAlpha = maxEval
                if (currentBeta <= currentAlpha || budget.exhausted) break
            }
            return maxEval
        } else {
            var minEval = INF
            for (move in legalMoves) {
                val child = ChessEngine.applyMove(state, move)
                val eval = demoMinimax(
                    state = child,
                    depth = depth - 1,
                    alpha = currentAlpha,
                    beta = currentBeta,
                    maximizingWhite = true,
                    ply = ply + 1,
                    quiescenceDepth = quiescenceDepth,
                    allowCheckQuiescence = allowCheckQuiescence,
                    level = level,
                    budget = budget
                )
                if (eval < minEval) minEval = eval
                if (minEval < currentBeta) currentBeta = minEval
                if (currentBeta <= currentAlpha || budget.exhausted) break
            }
            return minEval
        }
    }

    /**
     * Tactical quiescence for Computer vs Computer: resolves captures and promotions,
     * and at higher levels resolves immediate checking replies at the first quiescence ply
     * so forks/discovered checks (such as poisoned-pawn refutations) are caught.
     */
    private fun demoQuiescence(
        state: ChessState,
        alpha: Int,
        beta: Int,
        maximizingWhite: Boolean,
        qDepth: Int,
        qPly: Int,
        allowCheckQuiescence: Boolean,
        level: Int,
        budget: DemoSearchBudget
    ): Int {
        when (val status = state.status) {
            is GameStatus.Checkmate -> {
                return if (status.winner == PieceColor.WHITE) {
                    MATE_SCORE - (10 + qPly)
                } else {
                    -(MATE_SCORE - (10 + qPly))
                }
            }
            is GameStatus.Stalemate,
            is GameStatus.DrawInsufficientMaterial,
            is GameStatus.DrawFiftyMove -> return 0
            else -> Unit
        }

        val inCheck = state.status is GameStatus.Check
        val standPat = evaluateDemoBoard(state, level)
        if (qDepth <= 0 || budget.tick()) return standPat

        var currentAlpha = alpha
        var currentBeta = beta

        // When in check, side to move cannot stand pat — must resolve the check!
        if (!inCheck) {
            if (maximizingWhite) {
                if (standPat >= currentBeta) return currentBeta
                if (standPat > currentAlpha) currentAlpha = standPat
            } else {
                if (standPat <= currentAlpha) return currentAlpha
                if (standPat < currentBeta) currentBeta = standPat
            }
        }

        val allMoves = ChessEngine.allLegalMoves(state)
        if (allMoves.isEmpty()) return standPat

        val tacticalMoves = if (inCheck) {
            orderMoves(allMoves)
        } else {
            val filtered = allMoves.filter { move ->
                move.isCapture || move.promotion != null ||
                    (allowCheckQuiescence && qPly == 0 && givesCheckFast(state, move))
            }
            if (filtered.isEmpty()) return standPat
            orderMoves(filtered)
        }

        if (maximizingWhite) {
            var best = if (inCheck) -INF else standPat
            for (move in tacticalMoves) {
                val child = ChessEngine.applyMove(state, move)
                val eval = demoQuiescence(
                    state = child,
                    alpha = currentAlpha,
                    beta = currentBeta,
                    maximizingWhite = false,
                    qDepth = qDepth - 1,
                    qPly = qPly + 1,
                    allowCheckQuiescence = allowCheckQuiescence,
                    level = level,
                    budget = budget
                )
                if (eval > best) best = eval
                if (best > currentAlpha) currentAlpha = best
                if (currentBeta <= currentAlpha || budget.exhausted) break
            }
            return best
        } else {
            var best = if (inCheck) INF else standPat
            for (move in tacticalMoves) {
                val child = ChessEngine.applyMove(state, move)
                val eval = demoQuiescence(
                    state = child,
                    alpha = currentAlpha,
                    beta = currentBeta,
                    maximizingWhite = true,
                    qDepth = qDepth - 1,
                    qPly = qPly + 1,
                    allowCheckQuiescence = allowCheckQuiescence,
                    level = level,
                    budget = budget
                )
                if (eval < best) best = eval
                if (best < currentBeta) currentBeta = best
                if (currentBeta <= currentAlpha || budget.exhausted) break
            }
            return best
        }
    }

    private fun givesCheckFast(state: ChessState, move: ChessMove): Boolean {
        val next = ChessEngine.applyMove(state, move)
        return next.status is GameStatus.Check || next.status is GameStatus.Checkmate
    }

    /**
     * Level-scaled static evaluator for Computer vs Computer:
     * combines base material/PST with defense of threatened pieces, king safety,
     * and opening development/piece coordination.
     */
    private fun evaluateDemoBoard(state: ChessState, level: Int): Int {
        var score = evaluateBoard(state)
        val board = state.board
        val skillT = (level - 1) / 9.0

        val defenseWeight = 0.12 + 0.88 * skillT
        val kingSafetyWeight = 0.15 + 0.85 * skillT
        val devWeight = 0.10 + 0.90 * skillT

        var whiteKing: Square? = null
        var blackKing: Square? = null
        var whiteAttackMat = 0
        var blackAttackMat = 0
        var whiteHasQueen = false
        var blackHasQueen = false
        var whiteUndevelopedMinors = 0
        var blackUndevelopedMinors = 0
        var whiteQueenSq: Square? = null
        var blackQueenSq: Square? = null
        val whitePawnFiles = IntArray(8)
        val blackPawnFiles = IntArray(8)

        var defenseScore = 0
        var devScore = 0

        for (idx in 0..63) {
            val piece = board[idx] ?: continue
            val rank = idx / 8
            val file = idx % 8
            val sq = Square(rank, file)
            val isWhite = piece.color == PieceColor.WHITE
            val sign = if (isWhite) 1 else -1

            when (piece.type) {
                PieceType.KING -> if (isWhite) whiteKing = sq else blackKing = sq
                PieceType.PAWN -> {
                    if (isWhite) whitePawnFiles[file]++ else blackPawnFiles[file]++
                    if (state.fullMoveNumber <= 16) {
                        if (isWhite) {
                            if (rank == 3 && (file == 3 || file == 4)) devScore += 14
                            else if ((rank == 2 || rank == 3) && file in 2..5) devScore += 7
                        } else {
                            if (rank == 4 && (file == 3 || file == 4)) devScore -= 14
                            else if ((rank == 5 || rank == 4) && file in 2..5) devScore -= 7
                        }
                    }
                }
                PieceType.KNIGHT, PieceType.BISHOP -> {
                    val v = pieceValue(piece.type)
                    if (isWhite) whiteAttackMat += v else blackAttackMat += v
                    val onHomeRank = (isWhite && rank == 0) || (!isWhite && rank == 7)
                    if (onHomeRank) {
                        if (isWhite) whiteUndevelopedMinors++ else blackUndevelopedMinors++
                    } else if (state.fullMoveNumber <= 16) {
                        devScore += sign * 20
                        if (piece.type == PieceType.KNIGHT && (file == 0 || file == 7)) {
                            devScore -= sign * 12
                        }
                    }
                }
                PieceType.ROOK -> {
                    if (isWhite) whiteAttackMat += 500 else blackAttackMat += 500
                    if ((isWhite && rank == 6) || (!isWhite && rank == 1)) {
                        devScore += sign * 18
                    }
                }
                PieceType.QUEEN -> {
                    if (isWhite) {
                        whiteAttackMat += 900
                        whiteHasQueen = true
                        whiteQueenSq = sq
                    } else {
                        blackAttackMat += 900
                        blackHasQueen = true
                        blackQueenSq = sq
                    }
                }
            }

            // Hanging & threatened piece awareness (non-king pieces).
            if (piece.type != PieceType.KING) {
                val oppColor = piece.color.opposite()
                val oppAttacker = lowestAttackerValue(board, sq, oppColor)
                if (oppAttacker > 0) {
                    val v = pieceValue(piece.type)
                    val defended = lowestAttackerValue(board, sq, piece.color) > 0
                    val oppToMove = state.turn == oppColor
                    if (!defended) {
                        val penalty = if (oppToMove) (v * 68) / 100 else (v * 22) / 100
                        defenseScore -= sign * penalty
                    } else if (oppAttacker < v) {
                        val diff = v - oppAttacker
                        val penalty = if (oppToMove) (diff * 58) / 100 else (diff * 18) / 100
                        defenseScore -= sign * penalty
                    }
                } else if (level >= 4 && piece.type != PieceType.PAWN) {
                    if (lowestAttackerValue(board, sq, piece.color) > 0) {
                        defenseScore += sign * 8
                    }
                }
            }
        }

        // Penalize bringing the queen out early while minor pieces remain undeveloped.
        if (state.fullMoveNumber <= 14) {
            if (whiteQueenSq != null && whiteQueenSq.rank > 1 && whiteUndevelopedMinors >= 2) {
                devScore -= 24
            }
            if (blackQueenSq != null && blackQueenSq.rank < 6 && blackUndevelopedMinors >= 2) {
                devScore += 24
            }
        }

        // Rook open-file coordination.
        for (idx in 0..63) {
            val piece = board[idx] ?: continue
            if (piece.type != PieceType.ROOK) continue
            val file = idx % 8
            if (piece.color == PieceColor.WHITE) {
                if (whitePawnFiles[file] == 0) devScore += if (blackPawnFiles[file] == 0) 16 else 10
            } else {
                if (blackPawnFiles[file] == 0) devScore -= if (whitePawnFiles[file] == 0) 16 else 10
            }
        }

        // King safety (castled king pawn shield vs exposed center/mid-board king).
        var kingSafetyScore = 0
        if (whiteKing != null && blackAttackMat >= 900) {
            kingSafetyScore += evaluateSingleKingSafety(
                board = board,
                kingSq = whiteKing,
                color = PieceColor.WHITE,
                oppHasQueen = blackHasQueen,
                fullMoveNumber = state.fullMoveNumber
            )
        }
        if (blackKing != null && whiteAttackMat >= 900) {
            kingSafetyScore -= evaluateSingleKingSafety(
                board = board,
                kingSq = blackKing,
                color = PieceColor.BLACK,
                oppHasQueen = whiteHasQueen,
                fullMoveNumber = state.fullMoveNumber
            )
        }

        score += (defenseScore * defenseWeight).toInt()
        score += (kingSafetyScore * kingSafetyWeight).toInt()
        score += (devScore * devWeight).toInt()
        return score
    }

    private fun evaluateSingleKingSafety(
        board: List<Piece?>,
        kingSq: Square,
        color: PieceColor,
        oppHasQueen: Boolean,
        fullMoveNumber: Int
    ): Int {
        val homeRank = if (color == PieceColor.WHITE) 0 else 7
        val shieldRank1 = if (color == PieceColor.WHITE) 1 else 6
        val shieldRank2 = if (color == PieceColor.WHITE) 2 else 5
        var safety = 0

        val isCastledZone = kingSq.rank == homeRank && (kingSq.file >= 6 || kingSq.file <= 2)
        if (isCastledZone) {
            safety += 34
            val fStart = max(0, kingSq.file - 1)
            val fEnd = min(7, kingSq.file + 1)
            for (f in fStart..fEnd) {
                val p1 = board[shieldRank1 * 8 + f]
                val p2 = board[shieldRank2 * 8 + f]
                when {
                    p1?.color == color && p1.type == PieceType.PAWN -> safety += 14
                    p2?.color == color && p2.type == PieceType.PAWN -> safety += 6
                    else -> safety -= 16
                }
            }
        } else {
            if (fullMoveNumber >= 6 && kingSq.rank == homeRank && kingSq.file in 3..4) {
                safety -= 28
            }
            if (oppHasQueen && kingSq.rank in 2..5) {
                safety -= 55
            }
        }
        return safety
    }

    /**
     * Fast O(1) board scan returning the lowest piece value of [byColor] attacking [target],
     * or 0 if [target] is not attacked by [byColor]. Avoids allocating legal move lists.
     */
    private fun lowestAttackerValue(board: List<Piece?>, target: Square, byColor: PieceColor): Int {
        // 1. Pawn attacks (value 100 — cheapest possible attacker)
        val pawnSourceRank = if (byColor == PieceColor.WHITE) target.rank - 1 else target.rank + 1
        if (pawnSourceRank in 0..7) {
            for (df in intArrayOf(-1, 1)) {
                val pf = target.file + df
                if (pf in 0..7) {
                    val p = board[pawnSourceRank * 8 + pf]
                    if (p?.color == byColor && p.type == PieceType.PAWN) return 100
                }
            }
        }

        // 2. Knight attacks (value 320)
        var lowest = Int.MAX_VALUE
        val knightDr = intArrayOf(-2, -2, -1, -1, 1, 1, 2, 2)
        val knightDf = intArrayOf(-1, 1, -2, 2, -2, 2, -1, 1)
        for (i in 0..7) {
            val r = target.rank + knightDr[i]
            val f = target.file + knightDf[i]
            if (r in 0..7 && f in 0..7) {
                val p = board[r * 8 + f]
                if (p?.color == byColor && p.type == PieceType.KNIGHT) {
                    return 320
                }
            }
        }

        // 3. Diagonal rays: Bishop (330) or Queen (900)
        val diagDr = intArrayOf(-1, -1, 1, 1)
        val diagDf = intArrayOf(-1, 1, -1, 1)
        for (d in 0..3) {
            var r = target.rank + diagDr[d]
            var f = target.file + diagDf[d]
            while (r in 0..7 && f in 0..7) {
                val p = board[r * 8 + f]
                if (p != null) {
                    if (p.color == byColor) {
                        if (p.type == PieceType.BISHOP) return 330
                        if (p.type == PieceType.QUEEN && 900 < lowest) lowest = 900
                    }
                    break
                }
                r += diagDr[d]
                f += diagDf[d]
            }
        }

        // 4. Orthogonal rays: Rook (500) or Queen (900)
        val orthoDr = intArrayOf(-1, 1, 0, 0)
        val orthoDf = intArrayOf(0, 0, -1, 1)
        for (d in 0..3) {
            var r = target.rank + orthoDr[d]
            var f = target.file + orthoDf[d]
            while (r in 0..7 && f in 0..7) {
                val p = board[r * 8 + f]
                if (p != null) {
                    if (p.color == byColor) {
                        if (p.type == PieceType.ROOK && 500 < lowest) lowest = 500
                        if (p.type == PieceType.QUEEN && 900 < lowest) lowest = 900
                    }
                    break
                }
                r += orthoDr[d]
                f += orthoDf[d]
            }
        }

        if (lowest < Int.MAX_VALUE) return lowest

        // 5. Adjacent King (20_000)
        for (dr in -1..1) {
            for (df in -1..1) {
                if (dr == 0 && df == 0) continue
                val r = target.rank + dr
                val f = target.file + df
                if (r in 0..7 && f in 0..7) {
                    val p = board[r * 8 + f]
                    if (p?.color == byColor && p.type == PieceType.KING) return 20_000
                }
            }
        }
        return 0
    }
}
