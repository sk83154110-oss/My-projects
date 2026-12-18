package com.accessible.chess

import kotlin.math.abs
import kotlin.random.Random

/** Built-in or procedurally varied offline checkmate puzzle definition. */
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
 * Built-in mate-in-one and mate-in-two puzzle bank plus random 10-puzzle session generator.
 * Each session combines freshly generated random mate positions and randomly mirrored/color-flipped
 * tactical puzzles so no two sessions repeat the same order or board pattern.
 */
object ChessPuzzleRepository {

    const val SESSION_SIZE = 10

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

    /**
     * Generates a fresh session of [count] (default 10) puzzles in random order with random positions.
     * Combines newly procedurally generated mate positions and randomly symmetry-transformed puzzles
     * (mirrored files and/or swapped sides) while avoiding repeating [previousFens].
     */
    fun generateRandomSession(
        count: Int = SESSION_SIZE,
        previousFens: Set<String> = emptySet(),
        random: Random = Random.Default
    ): List<ChessPuzzle> {
        val selected = mutableListOf<ChessPuzzle>()
        val usedFens = mutableSetOf<String>()
        var nextId = 1000

        // Step 1: Generate 4-5 completely fresh random procedural mate-in-1 / mate-in-2 positions.
        val proceduralTarget = (count / 2).coerceIn(1, count)
        var attempts = 0
        while (selected.size < proceduralTarget && attempts < 140) {
            attempts++
            val generated = generateProceduralMatePuzzle(nextId, random)
            if (generated != null && generated.fen !in usedFens && generated.fen !in previousFens) {
                selected.add(generated)
                usedFens.add(generated.fen)
                nextId++
            }
        }

        // Step 2: Fill remaining slots from shuffled templates with random horizontal & color symmetries.
        val shuffledTemplates = puzzles.shuffled(random)
        for (template in shuffledTemplates) {
            if (selected.size >= count) break
            val variant = randomizeTemplateSymmetry(template, nextId, random)
            if (variant.fen !in usedFens && variant.fen !in previousFens) {
                selected.add(variant)
                usedFens.add(variant.fen)
                nextId++
            }
        }

        // Fallback if previousFens excluded too many templates.
        if (selected.size < count) {
            for (template in puzzles.shuffled(random)) {
                if (selected.size >= count) break
                val variant = randomizeTemplateSymmetry(template, nextId, random)
                if (variant.fen !in usedFens) {
                    selected.add(variant)
                    usedFens.add(variant.fen)
                    nextId++
                }
            }
        }

        // Shuffle final session order so procedural and curated puzzles are interleaved freshly.
        return selected.shuffled(random).mapIndexed { index, puzzle ->
            puzzle.copy(id = index + 1)
        }
    }

    /**
     * Applies random valid chess symmetries (file mirror and/or rank+color swap) to puzzles
     * without castling rights, preserving exact mate legality while creating fresh board positions.
     */
    private fun randomizeTemplateSymmetry(
        template: ChessPuzzle,
        newId: Int,
        random: Random
    ): ChessPuzzle {
        val parts = template.fen.split(" ")
        val hasCastling = parts.getOrNull(2)?.let { it != "-" } == true
        if (hasCastling) return template.copy(id = newId)

        val flipFiles = random.nextBoolean()
        val swapSides = random.nextBoolean()
        if (!flipFiles && !swapSides) return template.copy(id = newId)

        val originalState = ChessEngine.fromFen(template.fen)
        val transformedPieces = mutableMapOf<Square, Piece>()
        for (rank in 0..7) {
            for (file in 0..7) {
                val piece = originalState.pieceAt(Square(rank, file)) ?: continue
                val newRank = if (swapSides) 7 - rank else rank
                val newFile = if (flipFiles) 7 - file else file
                val newColor = if (swapSides) piece.color.opposite() else piece.color
                transformedPieces[Square(newRank, newFile)] = Piece(newColor, piece.type)
            }
        }

        val newTurn = if (swapSides) originalState.turn.opposite() else originalState.turn
        val origFrom = Square.fromAlgebraic(template.keyFrom)
        val origTo = Square.fromAlgebraic(template.keyTo)
        val newFrom = Square(
            rank = if (swapSides) 7 - origFrom.rank else origFrom.rank,
            file = if (flipFiles) 7 - origFrom.file else origFrom.file
        )
        val newTo = Square(
            rank = if (swapSides) 7 - origTo.rank else origTo.rank,
            file = if (flipFiles) 7 - origTo.file else origTo.file
        )

        val newState = ChessEngine.createState(pieces = transformedPieces, turn = newTurn)
        if (newState.status.isGameOver || ChessEngine.isKingInCheck(newState.board, newTurn.opposite())) {
            return template.copy(id = newId)
        }
        val keyMove = ChessEngine.allLegalMoves(newState).firstOrNull {
            it.from == newFrom && it.to == newTo &&
                (template.keyPromotion == null || it.promotion == template.keyPromotion)
        } ?: return template.copy(id = newId)

        val valid = if (template.mateIn == 1) {
            isMateInOneMove(newState, keyMove)
        } else {
            !ChessEngine.allLegalMoves(newState).any { isMateInOneMove(newState, it) } &&
                isForcedMateInTwoMove(newState, keyMove)
        }
        if (!valid) return template.copy(id = newId)

        val cleanTitle = template.title.removePrefix("Black ")
        return ChessPuzzle(
            id = newId,
            title = cleanTitle,
            mateIn = template.mateIn,
            fen = toFen(newState),
            keyFrom = newFrom.toAlgebraic(),
            keyTo = newTo.toAlgebraic(),
            keyPromotion = template.keyPromotion
        )
    }

    /**
     * Procedurally generates a fresh, mathematically verified mate-in-1 or mate-in-2 position
     * with randomized attacker color, defender king placement, and piece coordinates.
     */
    private fun generateProceduralMatePuzzle(id: Int, random: Random): ChessPuzzle? {
        return when (random.nextInt(4)) {
            0 -> generateRandomEdgeQueenMateInOne(id, random)
            1 -> generateRandomLadderMateInOne(id, random)
            2 -> generateRandomCornerMateInOne(id, random)
            else -> generateRandomQueenKingMateInTwo(id, random)
        }
    }

    /** Random King + Queen mate-in-1 along any of the 4 board edges, with random side to move. */
    private fun generateRandomEdgeQueenMateInOne(id: Int, random: Random): ChessPuzzle? {
        val attacker = if (random.nextBoolean()) PieceColor.WHITE else PieceColor.BLACK
        val defender = attacker.opposite()
        val edge = random.nextInt(4) // 0=top, 1=bottom, 2=left, 3=right
        val offset = random.nextInt(1, 7)

        val (defKing, attKing) = when (edge) {
            0 -> Square(7, offset) to Square(5, offset)
            1 -> Square(0, offset) to Square(2, offset)
            2 -> Square(offset, 0) to Square(offset, 2)
            else -> Square(offset, 7) to Square(offset, 5)
        }

        // Pick a random queen start square not adjacent to the defender king and not currently giving check.
        val candidates = (0..63).map { Square(it / 8, it % 8) }.shuffled(random)
        for (queenSq in candidates) {
            if (queenSq == defKing || queenSq == attKing) continue
            if (abs(queenSq.rank - defKing.rank) <= 1 && abs(queenSq.file - defKing.file) <= 1) continue
            val pieces = mapOf(
                defKing to Piece(defender, PieceType.KING),
                attKing to Piece(attacker, PieceType.KING),
                queenSq to Piece(attacker, PieceType.QUEEN)
            )
            val state = ChessEngine.createState(pieces = pieces, turn = attacker)
            if (state.status.isGameOver || ChessEngine.isKingInCheck(state.board, defender)) continue
            val mateMove = ChessEngine.allLegalMoves(state).firstOrNull { isMateInOneMove(state, it) }
                ?: continue
            return ChessPuzzle(
                id = id,
                title = "Queen Edge Mate",
                mateIn = 1,
                fen = toFen(state),
                keyFrom = mateMove.from.toAlgebraic(),
                keyTo = mateMove.to.toAlgebraic()
            )
        }
        return null
    }

    /** Random Two-Rook Ladder mate-in-1 along any board edge with randomized rook files/ranks. */
    private fun generateRandomLadderMateInOne(id: Int, random: Random): ChessPuzzle? {
        val attacker = if (random.nextBoolean()) PieceColor.WHITE else PieceColor.BLACK
        val defender = attacker.opposite()
        val horizontal = random.nextBoolean()
        val highSide = random.nextBoolean()

        val defKing: Square
        val guardRook: Square
        val matingRook: Square
        val attKing: Square

        if (horizontal) {
            val edgeRank = if (highSide) 7 else 0
            val guardRank = if (highSide) 6 else 1
            val matingRank = if (highSide) random.nextInt(2, 5) else random.nextInt(3, 6)
            val defFile = random.nextInt(1, 7)
            val guardFile = (0..7).filter { abs(it - defFile) >= 2 }.random(random)
            val matingFile = (0..7).filter { it != guardFile && abs(it - defFile) >= 2 }.random(random)
            val attKingRank = if (highSide) random.nextInt(0, 3) else random.nextInt(5, 8)
            val attKingFile = (0..7).filter { it != guardFile && it != matingFile }.random(random)

            defKing = Square(edgeRank, defFile)
            guardRook = Square(guardRank, guardFile)
            matingRook = Square(matingRank, matingFile)
            attKing = Square(attKingRank, attKingFile)
        } else {
            val edgeFile = if (highSide) 7 else 0
            val guardFile = if (highSide) 6 else 1
            val matingFile = if (highSide) random.nextInt(2, 5) else random.nextInt(3, 6)
            val defRank = random.nextInt(1, 7)
            val guardRank = (0..7).filter { abs(it - defRank) >= 2 }.random(random)
            val matingRank = (0..7).filter { it != guardRank && abs(it - defRank) >= 2 }.random(random)
            val attKingFile = if (highSide) random.nextInt(0, 3) else random.nextInt(5, 8)
            val attKingRank = (0..7).filter { it != guardRank && it != matingRank }.random(random)

            defKing = Square(defRank, edgeFile)
            guardRook = Square(guardRank, guardFile)
            matingRook = Square(matingRank, matingFile)
            attKing = Square(attKingRank, attKingFile)
        }

        val squares = setOf(defKing, guardRook, matingRook, attKing)
        if (squares.size < 4) return null
        if (abs(defKing.rank - attKing.rank) <= 1 && abs(defKing.file - attKing.file) <= 1) return null

        val pieces = mapOf(
            defKing to Piece(defender, PieceType.KING),
            attKing to Piece(attacker, PieceType.KING),
            guardRook to Piece(attacker, PieceType.ROOK),
            matingRook to Piece(attacker, PieceType.ROOK)
        )
        val state = ChessEngine.createState(pieces = pieces, turn = attacker)
        if (state.status.isGameOver || ChessEngine.isKingInCheck(state.board, defender)) return null
        val mateMove = ChessEngine.allLegalMoves(state).firstOrNull { isMateInOneMove(state, it) }
            ?: return null

        return ChessPuzzle(
            id = id,
            title = "Ladder Mate",
            mateIn = 1,
            fen = toFen(state),
            keyFrom = mateMove.from.toAlgebraic(),
            keyTo = mateMove.to.toAlgebraic()
        )
    }

    /** Random Rook + Knight corner mate-in-1 in any of the 4 board corners. */
    private fun generateRandomCornerMateInOne(id: Int, random: Random): ChessPuzzle? {
        val attacker = if (random.nextBoolean()) PieceColor.WHITE else PieceColor.BLACK
        val defender = attacker.opposite()
        val top = random.nextBoolean()
        val right = random.nextBoolean()

        val defRank = if (top) 7 else 0
        val defFile = if (right) 7 else 0
        val knightRank = if (top) 5 else 2
        val knightFile = if (right) 5 else 2
        val rookRank = if (top) 6 else 1
        val rookFile = if (right) random.nextInt(0, 4) else random.nextInt(4, 8)
        val attKingRank = if (top) random.nextInt(0, 3) else random.nextInt(5, 8)
        val attKingFile = if (right) random.nextInt(0, 5) else random.nextInt(3, 8)

        val defKing = Square(defRank, defFile)
        val knightSq = Square(knightRank, knightFile)
        val rookSq = Square(rookRank, rookFile)
        val attKing = Square(attKingRank, attKingFile)
        if (setOf(defKing, knightSq, rookSq, attKing).size < 4) return null

        val pieces = mapOf(
            defKing to Piece(defender, PieceType.KING),
            attKing to Piece(attacker, PieceType.KING),
            knightSq to Piece(attacker, PieceType.KNIGHT),
            rookSq to Piece(attacker, PieceType.ROOK)
        )
        val state = ChessEngine.createState(pieces = pieces, turn = attacker)
        if (state.status.isGameOver || ChessEngine.isKingInCheck(state.board, defender)) return null
        val mateMove = ChessEngine.allLegalMoves(state).firstOrNull { isMateInOneMove(state, it) }
            ?: return null

        return ChessPuzzle(
            id = id,
            title = "Corner Arabian Mate",
            mateIn = 1,
            fen = toFen(state),
            keyFrom = mateMove.from.toAlgebraic(),
            keyTo = mateMove.to.toAlgebraic()
        )
    }

    /** Random corner Queen + King mate-in-2 (strictly no mate-in-1 shortcut). */
    private fun generateRandomQueenKingMateInTwo(id: Int, random: Random): ChessPuzzle? {
        val attacker = if (random.nextBoolean()) PieceColor.WHITE else PieceColor.BLACK
        val defender = attacker.opposite()
        val top = random.nextBoolean()
        val right = random.nextBoolean()

        val defKing = Square(if (top) 7 else 0, if (right) 7 else 0)
        val attKing = Square(if (top) 5 else 2, if (right) 5 else 2)

        val candidates = (0..63).map { Square(it / 8, it % 8) }.shuffled(random)
        for (queenSq in candidates) {
            if (queenSq == defKing || queenSq == attKing) continue
            if (abs(queenSq.rank - defKing.rank) <= 1 && abs(queenSq.file - defKing.file) <= 1) continue
            val pieces = mapOf(
                defKing to Piece(defender, PieceType.KING),
                attKing to Piece(attacker, PieceType.KING),
                queenSq to Piece(attacker, PieceType.QUEEN)
            )
            val state = ChessEngine.createState(pieces = pieces, turn = attacker)
            if (state.status.isGameOver || ChessEngine.isKingInCheck(state.board, defender)) continue
            val legal = ChessEngine.allLegalMoves(state)
            if (legal.any { isMateInOneMove(state, it) }) continue
            val winningMove = legal.firstOrNull { isForcedMateInTwoMove(state, it) } ?: continue
            return ChessPuzzle(
                id = id,
                title = "Corner Queen Trap",
                mateIn = 2,
                fen = toFen(state),
                keyFrom = winningMove.from.toAlgebraic(),
                keyTo = winningMove.to.toAlgebraic()
            )
        }
        return null
    }

    /** Serializes a [ChessState] back to standard FEN notation. */
    fun toFen(state: ChessState): String {
        val placement = buildString {
            for (rank in 7 downTo 0) {
                var emptyCount = 0
                for (file in 0..7) {
                    val piece = state.pieceAt(Square(rank, file))
                    if (piece == null) {
                        emptyCount++
                    } else {
                        if (emptyCount > 0) {
                            append(emptyCount)
                            emptyCount = 0
                        }
                        val ch = when (piece.type) {
                            PieceType.KING -> 'k'
                            PieceType.QUEEN -> 'q'
                            PieceType.ROOK -> 'r'
                            PieceType.BISHOP -> 'b'
                            PieceType.KNIGHT -> 'n'
                            PieceType.PAWN -> 'p'
                        }
                        append(if (piece.color == PieceColor.WHITE) ch.uppercaseChar() else ch)
                    }
                }
                if (emptyCount > 0) append(emptyCount)
                if (rank > 0) append('/')
            }
        }
        val turnChar = if (state.turn == PieceColor.WHITE) "w" else "b"
        val castling = buildString {
            if (state.castlingRights.whiteKingSide) append('K')
            if (state.castlingRights.whiteQueenSide) append('Q')
            if (state.castlingRights.blackKingSide) append('k')
            if (state.castlingRights.blackQueenSide) append('q')
            if (isEmpty()) append('-')
        }
        val ep = state.enPassantTarget?.toAlgebraic() ?: "-"
        return "$placement $turnChar $castling $ep ${state.halfMoveClock} ${state.fullMoveNumber}"
    }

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
        return replies.firstOrNull { it.isCapture } ?: replies.first()
    }

    /** Announces the puzzle title, goal, turn, and full piece positions for blind players. */
    fun formatPuzzleStartAnnouncement(
        puzzle: ChessPuzzle,
        index: Int,
        total: Int,
        state: ChessState,
        lang: AppLanguage = AppLanguage.ENGLISH_US,
        announceTurn: Boolean = true
    ): String = ChessStrings.puzzleStartAnnouncement(
        puzzle = puzzle,
        index = index,
        total = total,
        state = state,
        lang = lang,
        announceTurn = announceTurn
    )

    /**
     * Speaks ONLY which piece to move (its color, type, and current square) — never the target square.
     */
    fun formatHintAnnouncement(
        state: ChessState,
        puzzle: ChessPuzzle,
        remainingMoves: Int,
        lang: AppLanguage = AppLanguage.ENGLISH_US
    ): String {
        val winningMove = findWinningMove(state, puzzle, remainingMoves)
            ?: return ChessStrings.noHintAvailable(lang)
        return ChessStrings.puzzleHint(winningMove.piece, winningMove.from, lang)
    }
}
