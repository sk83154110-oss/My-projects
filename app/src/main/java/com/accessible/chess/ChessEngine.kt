package com.accessible.chess

import kotlin.math.abs

// ============================================================================
// Chess Domain Models
// ============================================================================

enum class PieceColor(val label: String) {
    WHITE("white"),
    BLACK("black");

    fun opposite(): PieceColor = if (this == WHITE) BLACK else WHITE
    fun capitalized(): String = if (this == WHITE) "White" else "Black"
}

enum class PieceType(val label: String, val pluralLabel: String, val glyph: String) {
    // Text variation selector (\uFE0E) prevents Android from rendering chess pawns as color emoji.
    KING("king", "kings", "\u265A\uFE0E"),
    QUEEN("queen", "queens", "\u265B\uFE0E"),
    ROOK("rook", "rooks", "\u265C\uFE0E"),
    BISHOP("bishop", "bishops", "\u265D\uFE0E"),
    KNIGHT("knight", "knights", "\u265E\uFE0E"),
    PAWN("pawn", "pawns", "\u265F\uFE0E")
}

data class Piece(val color: PieceColor, val type: PieceType) {
    fun spokenName(): String = "${color.label} ${type.label}"
}

/** A piece currently pinned against its own king and the square it stands on. */
data class PinnedPieceInfo(val piece: Piece, val square: Square)

/** Board coordinate: rank 0..7 corresponds to chess ranks 1..8, file 0..7 to files a..h. */
data class Square(val rank: Int, val file: Int) {
    val index: Int get() = rank * 8 + file
    val fileChar: Char get() = ('a'.code + file).toChar()
    val rankNumber: Int get() = rank + 1
    val isLightSquare: Boolean get() = (rank + file) % 2 == 1

    fun toAlgebraic(): String = "$fileChar$rankNumber"

    /** Spoken format like "e 4" so TTS and TalkBack articulate the file letter clearly. */
    fun toSpoken(): String = "$fileChar $rankNumber"

    companion object {
        fun isValid(rank: Int, file: Int): Boolean = rank in 0..7 && file in 0..7

        fun fromAlgebraic(code: String): Square {
            require(code.length == 2) { "Invalid algebraic square: $code" }
            val file = code[0].lowercaseChar() - 'a'
            val rank = code[1] - '1'
            require(isValid(rank, file)) { "Out-of-bounds algebraic square: $code" }
            return Square(rank, file)
        }
    }
}

data class CastlingRights(
    val whiteKingSide: Boolean = true,
    val whiteQueenSide: Boolean = true,
    val blackKingSide: Boolean = true,
    val blackQueenSide: Boolean = true
)

data class ChessMove(
    val from: Square,
    val to: Square,
    val piece: Piece,
    val capturedPiece: Piece? = null,
    val capturedSquare: Square? = null,
    val promotion: PieceType? = null,
    val isEnPassant: Boolean = false,
    val isCastleKingSide: Boolean = false,
    val isCastleQueenSide: Boolean = false
) {
    val isCapture: Boolean get() = capturedPiece != null
    val isCastling: Boolean get() = isCastleKingSide || isCastleQueenSide
}

sealed interface GameStatus {
    data object Active : GameStatus
    data object Check : GameStatus
    data class Checkmate(val winner: PieceColor) : GameStatus
    data object Stalemate : GameStatus
    data object DrawInsufficientMaterial : GameStatus
    data object DrawFiftyMove : GameStatus

    val isGameOver: Boolean
        get() = this is Checkmate ||
            this is Stalemate ||
            this is DrawInsufficientMaterial ||
            this is DrawFiftyMove
}

data class ChessState(
    val board: List<Piece?>,
    val turn: PieceColor = PieceColor.WHITE,
    val castlingRights: CastlingRights = CastlingRights(),
    val enPassantTarget: Square? = null,
    val halfMoveClock: Int = 0,
    val fullMoveNumber: Int = 1,
    val lastMove: ChessMove? = null,
    val status: GameStatus = GameStatus.Active
) {
    fun pieceAt(square: Square): Piece? = board[square.index]
    fun pieceAt(rank: Int, file: Int): Piece? = board[rank * 8 + file]

    /** Compact key for detecting repeated positions during demo games. */
    fun positionKey(): String = buildString(72) {
        for (i in 0..63) {
            val p = board[i]
            append(
                if (p == null) '.'
                else {
                    val c = when (p.type) {
                        PieceType.KING -> 'k'
                        PieceType.QUEEN -> 'q'
                        PieceType.ROOK -> 'r'
                        PieceType.BISHOP -> 'b'
                        PieceType.KNIGHT -> 'n'
                        PieceType.PAWN -> 'p'
                    }
                    if (p.color == PieceColor.WHITE) c.uppercaseChar() else c
                }
            )
        }
        append(if (turn == PieceColor.WHITE) 'w' else 'b')
    }
}

/** Converts a [ChessState] into a standard 6-field FEN string. */
fun ChessState.toFen(): String = buildString(80) {
    for (rank in 7 downTo 0) {
        var emptyCount = 0
        for (file in 0..7) {
            val p = board[rank * 8 + file]
            if (p == null) {
                emptyCount++
            } else {
                if (emptyCount > 0) {
                    append(emptyCount)
                    emptyCount = 0
                }
                val letter = when (p.type) {
                    PieceType.KING -> 'k'
                    PieceType.QUEEN -> 'q'
                    PieceType.ROOK -> 'r'
                    PieceType.BISHOP -> 'b'
                    PieceType.KNIGHT -> 'n'
                    PieceType.PAWN -> 'p'
                }
                append(if (p.color == PieceColor.WHITE) letter.uppercaseChar() else letter)
            }
        }
        if (emptyCount > 0) {
            append(emptyCount)
        }
        if (rank > 0) {
            append('/')
        }
    }
    append(' ')
    append(if (turn == PieceColor.WHITE) 'w' else 'b')
    append(' ')
    val castling = buildString(4) {
        if (castlingRights.whiteKingSide) append('K')
        if (castlingRights.whiteQueenSide) append('Q')
        if (castlingRights.blackKingSide) append('k')
        if (castlingRights.blackQueenSide) append('q')
    }
    append(castling.ifEmpty { "-" })
    append(' ')
    append(enPassantTarget?.toAlgebraic() ?: "-")
    append(' ')
    append(halfMoveClock)
    append(' ')
    append(fullMoveNumber)
}

// ============================================================================
// Full Legal Chess Engine (Pure Kotlin, Deterministic, Side-Effect Free)
// ============================================================================

object ChessEngine {

    private val KNIGHT_OFFSETS = listOf(
        -2 to -1, -2 to 1, -1 to -2, -1 to 2,
        1 to -2, 1 to 2, 2 to -1, 2 to 1
    )
    private val KING_OFFSETS = listOf(
        -1 to -1, -1 to 0, -1 to 1,
        0 to -1,           0 to 1,
        1 to -1,  1 to 0,  1 to 1
    )
    private val BISHOP_DIRECTIONS = listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)
    private val ROOK_DIRECTIONS = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
    private val QUEEN_DIRECTIONS = BISHOP_DIRECTIONS + ROOK_DIRECTIONS

    val PROMOTION_CHOICES = listOf(
        PieceType.QUEEN,
        PieceType.ROOK,
        PieceType.BISHOP,
        PieceType.KNIGHT
    )

    fun initialState(): ChessState {
        val board = MutableList<Piece?>(64) { null }
        val backRank = listOf(
            PieceType.ROOK, PieceType.KNIGHT, PieceType.BISHOP, PieceType.QUEEN,
            PieceType.KING, PieceType.BISHOP, PieceType.KNIGHT, PieceType.ROOK
        )
        for (file in 0..7) {
            board[Square(0, file).index] = Piece(PieceColor.WHITE, backRank[file])
            board[Square(1, file).index] = Piece(PieceColor.WHITE, PieceType.PAWN)
            board[Square(6, file).index] = Piece(PieceColor.BLACK, PieceType.PAWN)
            board[Square(7, file).index] = Piece(PieceColor.BLACK, backRank[file])
        }
        return ChessState(board = board.toList())
    }

    /** Creates a custom board state and evaluates its current game status. */
    fun createState(
        pieces: Map<Square, Piece>,
        turn: PieceColor = PieceColor.WHITE,
        castlingRights: CastlingRights = CastlingRights(false, false, false, false),
        enPassantTarget: Square? = null,
        halfMoveClock: Int = 0,
        fullMoveNumber: Int = 1,
        lastMove: ChessMove? = null
    ): ChessState {
        val board = MutableList<Piece?>(64) { null }
        for ((sq, piece) in pieces) {
            board[sq.index] = piece
        }
        val base = ChessState(
            board = board.toList(),
            turn = turn,
            castlingRights = castlingRights,
            enPassantTarget = enPassantTarget,
            halfMoveClock = halfMoveClock,
            fullMoveNumber = fullMoveNumber,
            lastMove = lastMove
        )
        return base.copy(status = evaluateStatus(base))
    }

    /** Parses a standard FEN string into an immutable ChessState (used for built-in puzzles). */
    fun fromFen(fen: String): ChessState {
        val parts = fen.trim().split(Regex("\\s+"))
        require(parts.size >= 4) { "Invalid FEN: $fen" }
        val board = MutableList<Piece?>(64) { null }
        val ranks = parts[0].split("/")
        require(ranks.size == 8) { "Invalid FEN ranks: $fen" }

        for (fenRankIndex in 0..7) {
            val rank = 7 - fenRankIndex
            var file = 0
            for (ch in ranks[fenRankIndex]) {
                if (ch.isDigit()) {
                    file += ch.digitToInt()
                } else {
                    val color = if (ch.isUpperCase()) PieceColor.WHITE else PieceColor.BLACK
                    val type = when (ch.lowercaseChar()) {
                        'k' -> PieceType.KING
                        'q' -> PieceType.QUEEN
                        'r' -> PieceType.ROOK
                        'b' -> PieceType.BISHOP
                        'n' -> PieceType.KNIGHT
                        'p' -> PieceType.PAWN
                        else -> throw IllegalArgumentException("Unknown FEN piece: $ch")
                    }
                    board[Square(rank, file).index] = Piece(color, type)
                    file++
                }
            }
        }

        val turn = if (parts[1] == "b") PieceColor.BLACK else PieceColor.WHITE
        val castlingStr = parts[2]
        val castling = CastlingRights(
            whiteKingSide = 'K' in castlingStr,
            whiteQueenSide = 'Q' in castlingStr,
            blackKingSide = 'k' in castlingStr,
            blackQueenSide = 'q' in castlingStr
        )
        val ep = if (parts[3] != "-") Square.fromAlgebraic(parts[3]) else null
        val halfMove = parts.getOrNull(4)?.toIntOrNull() ?: 0
        val fullMove = parts.getOrNull(5)?.toIntOrNull() ?: 1

        val base = ChessState(
            board = board.toList(),
            turn = turn,
            castlingRights = castling,
            enPassantTarget = ep,
            halfMoveClock = halfMove,
            fullMoveNumber = fullMove
        )
        return base.copy(status = evaluateStatus(base))
    }

    /** Returns all legal moves for the side to move from a specific square. */
    fun legalMovesFrom(state: ChessState, from: Square): List<ChessMove> {
        if (state.status.isGameOver) return emptyList()
        val piece = state.pieceAt(from) ?: return emptyList()
        if (piece.color != state.turn) return emptyList()
        return pseudoLegalMovesFrom(state, from, piece).filter { move ->
            val nextBoard = applyMoveToBoard(state.board, move)
            !isKingInCheck(nextBoard, piece.color)
        }
    }

    /** Returns every legal move available to the current player. */
    fun allLegalMoves(state: ChessState): List<ChessMove> {
        if (state.status.isGameOver) return emptyList()
        val result = mutableListOf<ChessMove>()
        for (rank in 0..7) {
            for (file in 0..7) {
                val sq = Square(rank, file)
                val piece = state.pieceAt(sq)
                if (piece != null && piece.color == state.turn) {
                    val pseudo = pseudoLegalMovesFrom(state, sq, piece)
                    for (move in pseudo) {
                        val nextBoard = applyMoveToBoard(state.board, move)
                        if (!isKingInCheck(nextBoard, piece.color)) {
                            result.add(move)
                        }
                    }
                }
            }
        }
        return result
    }

    /** Matches a 4- or 5-character UCI move (e.g. "e2e4", "e7e8q") against legal moves. */
    fun findLegalMoveForUci(state: ChessState, uciMove: String?): ChessMove? {
        if (uciMove == null) return null
        val trimmed = uciMove.trim().lowercase()
        if (trimmed.length < 4) return null
        val from = try {
            Square.fromAlgebraic(trimmed.substring(0, 2))
        } catch (_: IllegalArgumentException) {
            return null
        }
        val to = try {
            Square.fromAlgebraic(trimmed.substring(2, 4))
        } catch (_: IllegalArgumentException) {
            return null
        }
        val promo = if (trimmed.length >= 5) {
            when (trimmed[4]) {
                'q' -> PieceType.QUEEN
                'r' -> PieceType.ROOK
                'b' -> PieceType.BISHOP
                'n' -> PieceType.KNIGHT
                else -> return null
            }
        } else {
            null
        }
        return allLegalMoves(state).firstOrNull { move ->
            move.from == from && move.to == to && move.promotion == promo
        }
    }

    /** Executes an already-validated legal move and returns the updated immutable game state. */
    fun applyMove(state: ChessState, move: ChessMove): ChessState {
        val nextBoard = applyMoveToBoard(state.board, move)
        val nextTurn = state.turn.opposite()
        val nextCastling = updateCastlingRights(state.castlingRights, move)

        // Set en passant square only when a pawn advances two ranks.
        val nextEnPassant = if (
            move.piece.type == PieceType.PAWN &&
            abs(move.to.rank - move.from.rank) == 2
        ) {
            Square((move.from.rank + move.to.rank) / 2, move.from.file)
        } else {
            null
        }

        // Half-move clock resets on any pawn move or capture (for the fifty-move rule).
        val nextHalfMoveClock = if (move.piece.type == PieceType.PAWN || move.isCapture) {
            0
        } else {
            state.halfMoveClock + 1
        }
        val nextFullMoveNumber = if (state.turn == PieceColor.BLACK) {
            state.fullMoveNumber + 1
        } else {
            state.fullMoveNumber
        }

        val provisional = ChessState(
            board = nextBoard,
            turn = nextTurn,
            castlingRights = nextCastling,
            enPassantTarget = nextEnPassant,
            halfMoveClock = nextHalfMoveClock,
            fullMoveNumber = nextFullMoveNumber,
            lastMove = move
        )
        return provisional.copy(status = evaluateStatus(provisional))
    }

    /** Formats a spoken move announcement in English or Hindi (Devanagari). */
    fun formatMoveAnnouncement(
        move: ChessMove,
        nextState: ChessState,
        lang: AppLanguage = AppLanguage.ENGLISH_US,
        includeTurnSuffix: Boolean = true,
        newlyPinned: List<PinnedPieceInfo> = emptyList()
    ): String = ChessStrings.formatMoveAnnouncement(move, nextState, lang, includeTurnSuffix, newlyPinned)

    /** Formats all remaining pieces for one color into short spoken sentences. */
    fun describePiecesForColor(
        state: ChessState,
        color: PieceColor,
        lang: AppLanguage = AppLanguage.ENGLISH_US
    ): String = ChessStrings.describePiecesForColor(state, color, lang)

    /** Explains in plain, short English or Hindi why moving from [from] to [to] is illegal. */
    fun explainIllegalMove(
        state: ChessState,
        from: Square,
        to: Square,
        lang: AppLanguage = AppLanguage.ENGLISH_US
    ): String {
        if (state.status.isGameOver) {
            return ChessStrings.gameAlreadyOver(lang)
        }
        val piece = state.pieceAt(from)
            ?: return if (lang == AppLanguage.HINDI) {
                "अवैध चाल। ${ChessStrings.squareSpoken(from, lang)} खाली है।"
            } else {
                "Illegal move. ${from.toSpoken()} is empty."
            }
        if (piece.color != state.turn) {
            return if (lang == AppLanguage.HINDI) {
                "अवैध चाल। अभी ${ChessStrings.colorPossessive(state.turn, lang)} चाल है।"
            } else {
                "Illegal move. It is ${state.turn.label}'s turn."
            }
        }
        val target = state.pieceAt(to)
        if (target != null && target.color == piece.color) {
            return if (lang == AppLanguage.HINDI) {
                val ownPhrase = if (ChessStrings.isFeminineHindi(target.type)) "आपकी अपनी" else "आपका अपना"
                "अवैध चाल। ${ChessStrings.squareSpoken(to, lang)} पर $ownPhrase ${ChessStrings.pieceTypeName(target.type, lang)} है।"
            } else {
                "Illegal move. ${to.toSpoken()} has your own ${target.type.label}."
            }
        }

        val dRank = to.rank - from.rank
        val dFile = to.file - from.file

        // Specific castling diagnostics when the king attempts a two-square horizontal move.
        if (piece.type == PieceType.KING && dRank == 0 && abs(dFile) == 2) {
            val homeRank = if (piece.color == PieceColor.WHITE) 0 else 7
            val kingSide = dFile > 0
            val sideName = if (kingSide) "kingside" else "queenside"
            val sideNameHi = if (kingSide) "राजा की तरफ़" else "रानी की तरफ़"
            if (from.rank != homeRank || from.file != 4) {
                return if (lang == AppLanguage.HINDI) {
                    "अवैध चाल। कैसलिंग के लिए राजा को शुरुआती खाने पर होना चाहिए।"
                } else {
                    "Illegal move. Your king must be on its starting square to castle."
                }
            }
            val hasRight = when {
                piece.color == PieceColor.WHITE && kingSide -> state.castlingRights.whiteKingSide
                piece.color == PieceColor.WHITE && !kingSide -> state.castlingRights.whiteQueenSide
                piece.color == PieceColor.BLACK && kingSide -> state.castlingRights.blackKingSide
                else -> state.castlingRights.blackQueenSide
            }
            if (!hasRight) {
                return if (lang == AppLanguage.HINDI) {
                    "अवैध चाल। $sideNameHi कैसलिंग अब संभव नहीं है क्योंकि राजा या हाथी पहले चल चुके हैं।"
                } else {
                    "Illegal move. Castling $sideName is no longer allowed because the king or rook already moved."
                }
            }
            val rookSquare = Square(homeRank, if (kingSide) 7 else 0)
            val rook = state.pieceAt(rookSquare)
            if (rook == null || rook.color != piece.color || rook.type != PieceType.ROOK) {
                return if (lang == AppLanguage.HINDI) {
                    "अवैध चाल। कैसलिंग के लिए ${ChessStrings.squareSpoken(rookSquare, lang)} पर हाथी नहीं है।"
                } else {
                    "Illegal move. There is no rook on ${rookSquare.toSpoken()} to castle with."
                }
            }
            val emptyFiles = if (kingSide) listOf(5, 6) else listOf(1, 2, 3)
            if (emptyFiles.any { f -> state.pieceAt(homeRank, f) != null }) {
                return if (lang == AppLanguage.HINDI) {
                    "अवैध चाल। राजा और हाथी के बीच के खाने खाली नहीं हैं।"
                } else {
                    "Illegal move. Squares between your king and rook are blocked."
                }
            }
            if (isKingInCheck(state.board, piece.color)) {
                return if (lang == AppLanguage.HINDI) {
                    "अवैध चाल। शह में रहते हुए कैसलिंग नहीं कर सकते।"
                } else {
                    "Illegal move. You cannot castle while in check."
                }
            }
            val passSquare = Square(homeRank, if (kingSide) 5 else 3)
            if (isSquareAttacked(state.board, passSquare, piece.color.opposite())) {
                return if (lang == AppLanguage.HINDI) {
                    "अवैध चाल। कैसलिंग में राजा ${ChessStrings.squareSpoken(passSquare, lang)} पर हमले से नहीं गुजर सकता।"
                } else {
                    "Illegal move. Your king cannot pass through check on ${passSquare.toSpoken()}."
                }
            }
            if (isSquareAttacked(state.board, to, piece.color.opposite())) {
                return if (lang == AppLanguage.HINDI) {
                    "अवैध चाल। राजा ${ChessStrings.squareSpoken(to, lang)} पर शह में कैसलिंग नहीं कर सकता।"
                } else {
                    "Illegal move. Your king cannot castle into check on ${to.toSpoken()}."
                }
            }
        }

        // If the move is pseudo-legal, king safety is the reason it is illegal.
        val pseudoLegal = pseudoLegalMovesFrom(state, from, piece).any { it.to == to }
        if (pseudoLegal) {
            return when {
                isKingInCheck(state.board, piece.color) -> if (lang == AppLanguage.HINDI) {
                    "अवैध चाल। इस चाल से आपका राजा शह से बाहर नहीं आता।"
                } else {
                    "Illegal move. That move would not get your king out of check."
                }
                piece.type == PieceType.KING -> if (lang == AppLanguage.HINDI) {
                    "अवैध चाल। आपका राजा शह में नहीं जा सकता।"
                } else {
                    "Illegal move. Your king cannot move into check."
                }
                else -> if (lang == AppLanguage.HINDI) {
                    "अवैध चाल। इस चाल से आपका राजा शह में आ जाएगा।"
                } else {
                    "Illegal move. That move would leave your king in check."
                }
            }
        }

        return when (piece.type) {
            PieceType.PAWN -> explainIllegalPawnMove(from, to, piece.color, target, lang)
            PieceType.ROOK -> {
                if (dRank == 0 || dFile == 0) {
                    if (lang == AppLanguage.HINDI) "अवैध चाल। हाथी का रास्ता रुका हुआ है।"
                    else "Illegal move. The rook's path is blocked."
                } else {
                    if (lang == AppLanguage.HINDI) "अवैध चाल। हाथी केवल सीधी रेखा में चलता है।"
                    else "Illegal move. A rook moves only in straight lines."
                }
            }
            PieceType.BISHOP -> {
                if (abs(dRank) == abs(dFile)) {
                    if (lang == AppLanguage.HINDI) "अवैध चाल। ऊँट का रास्ता रुका हुआ है।"
                    else "Illegal move. The bishop's path is blocked."
                } else {
                    if (lang == AppLanguage.HINDI) "अवैध चाल। ऊँट केवल तिरछा चलता है।"
                    else "Illegal move. A bishop moves only diagonally."
                }
            }
            PieceType.QUEEN -> {
                if (dRank == 0 || dFile == 0 || abs(dRank) == abs(dFile)) {
                    if (lang == AppLanguage.HINDI) "अवैध चाल। रानी का रास्ता रुका हुआ है।"
                    else "Illegal move. The queen's path is blocked."
                } else {
                    if (lang == AppLanguage.HINDI) "अवैध चाल। रानी केवल सीधी या तिरछी रेखा में चलती है।"
                    else "Illegal move. A queen moves only in straight lines or diagonals."
                }
            }
            PieceType.KNIGHT ->
                if (lang == AppLanguage.HINDI) "अवैध चाल। घोड़ा ढाई घर एल आकार में चलता है।"
                else "Illegal move. A knight moves in an L shape."
            PieceType.KING ->
                if (lang == AppLanguage.HINDI) "अवैध चाल। राजा एक बार में केवल एक खाना चलता है।"
                else "Illegal move. A king moves only one square at a time."
        }
    }

    private fun explainIllegalPawnMove(
        from: Square,
        to: Square,
        color: PieceColor,
        target: Piece?,
        lang: AppLanguage
    ): String {
        val dir = if (color == PieceColor.WHITE) 1 else -1
        val startRank = if (color == PieceColor.WHITE) 1 else 6
        val dRank = to.rank - from.rank
        val dFile = to.file - from.file

        if (dRank * dir <= 0) {
            return if (lang == AppLanguage.HINDI) "अवैध चाल। प्यादा पीछे या बगल में नहीं चल सकता।"
            else "Illegal move. A pawn cannot move backward or sideways."
        }
        if (dFile == 0 && dRank == dir && target != null) {
            return if (lang == AppLanguage.HINDI) "अवैध चाल। प्यादा सीधे आगे नहीं मार सकता।"
            else "Illegal move. A pawn cannot capture straight ahead."
        }
        if (dFile == 0 && dRank == 2 * dir) {
            if (from.rank != startRank) {
                return if (lang == AppLanguage.HINDI) "अवैध चाल। प्यादा केवल शुरुआती पंक्ति से दो खाने चल सकता है।"
                else "Illegal move. A pawn can move two squares only from its starting rank."
            }
            return if (lang == AppLanguage.HINDI) "अवैध चाल। प्यादे का रास्ता रुका हुआ है।"
            else "Illegal move. The pawn's path is blocked."
        }
        if (abs(dFile) == 1 && dRank == dir && target == null) {
            return if (lang == AppLanguage.HINDI) "अवैध चाल। प्यादा केवल मारने के लिए तिरछा चलता है।"
            else "Illegal move. A pawn moves diagonally only to capture."
        }
        return if (lang == AppLanguage.HINDI) {
            "अवैध चाल। प्यादा ${ChessStrings.squareSpoken(from, lang)} से ${ChessStrings.squareSpoken(to, lang)} नहीं चल सकता।"
        } else {
            "Illegal move. A pawn cannot move from ${from.toSpoken()} to ${to.toSpoken()}."
        }
    }

    fun findKingSquare(board: List<Piece?>, color: PieceColor): Square? {
        for (i in 0..63) {
            val piece = board[i]
            if (piece != null && piece.color == color && piece.type == PieceType.KING) {
                return Square(i / 8, i % 8)
            }
        }
        return null
    }

    fun isKingInCheck(board: List<Piece?>, color: PieceColor): Boolean {
        val kingSq = findKingSquare(board, color) ?: return false
        return isSquareAttacked(board, kingSq, color.opposite())
    }

    fun isSquareAttacked(board: List<Piece?>, target: Square, byColor: PieceColor): Boolean {
        val pawnSourceRank = target.rank + if (byColor == PieceColor.WHITE) -1 else 1
        if (pawnSourceRank in 0..7) {
            for (df in listOf(-1, 1)) {
                val f = target.file + df
                if (f in 0..7) {
                    val p = board[pawnSourceRank * 8 + f]
                    if (p != null && p.color == byColor && p.type == PieceType.PAWN) return true
                }
            }
        }

        for ((dr, df) in KNIGHT_OFFSETS) {
            val r = target.rank + dr
            val f = target.file + df
            if (Square.isValid(r, f)) {
                val p = board[r * 8 + f]
                if (p != null && p.color == byColor && p.type == PieceType.KNIGHT) return true
            }
        }

        for ((dr, df) in KING_OFFSETS) {
            val r = target.rank + dr
            val f = target.file + df
            if (Square.isValid(r, f)) {
                val p = board[r * 8 + f]
                if (p != null && p.color == byColor && p.type == PieceType.KING) return true
            }
        }

        for ((dr, df) in ROOK_DIRECTIONS) {
            var r = target.rank + dr
            var f = target.file + df
            while (Square.isValid(r, f)) {
                val p = board[r * 8 + f]
                if (p != null) {
                    if (p.color == byColor && (p.type == PieceType.ROOK || p.type == PieceType.QUEEN)) {
                        return true
                    }
                    break
                }
                r += dr
                f += df
            }
        }

        for ((dr, df) in BISHOP_DIRECTIONS) {
            var r = target.rank + dr
            var f = target.file + df
            while (Square.isValid(r, f)) {
                val p = board[r * 8 + f]
                if (p != null) {
                    if (p.color == byColor && (p.type == PieceType.BISHOP || p.type == PieceType.QUEEN)) {
                        return true
                    }
                    break
                }
                r += dr
                f += df
            }
        }

        return false
    }

    /**
     * Returns all squares occupied by [color] pieces that are currently absolutely pinned
     * against [color]'s own king by an opposing rook, bishop, or queen.
     */
    fun findPinnedSquares(board: List<Piece?>, color: PieceColor): Set<Square> {
        val kingSq = findKingSquare(board, color) ?: return emptySet()
        val enemy = color.opposite()
        val pinned = mutableSetOf<Square>()

        fun scanRay(dr: Int, df: Int, isDiagonal: Boolean) {
            var r = kingSq.rank + dr
            var f = kingSq.file + df
            var candidate: Square? = null
            while (Square.isValid(r, f)) {
                val p = board[r * 8 + f]
                if (p != null) {
                    if (p.color == color) {
                        // A second friendly piece shields the king, so neither is pinned along this ray.
                        if (candidate != null) return
                        candidate = Square(r, f)
                    } else {
                        val isSliderPinner = if (isDiagonal) {
                            p.type == PieceType.BISHOP || p.type == PieceType.QUEEN
                        } else {
                            p.type == PieceType.ROOK || p.type == PieceType.QUEEN
                        }
                        if (candidate != null && isSliderPinner) {
                            pinned.add(candidate)
                        }
                        return
                    }
                }
                r += dr
                f += df
            }
        }

        for ((dr, df) in ROOK_DIRECTIONS) scanRay(dr, df, isDiagonal = false)
        for ((dr, df) in BISHOP_DIRECTIONS) scanRay(dr, df, isDiagonal = true)
        return pinned
    }

    /**
     * Returns all pieces that became newly pinned against their own king by the move from
     * [previousState] to [nextState], using [findPinnedSquares]. Already-pinned pieces that remain
     * pinned (including a pinned piece sliding along its own pin ray) are not returned again.
     */
    fun findNewlyPinnedPieces(
        previousState: ChessState,
        nextState: ChessState,
        move: ChessMove? = null
    ): List<PinnedPieceInfo> {
        val newlyPinned = mutableListOf<PinnedPieceInfo>()
        val colorOrder = if (move != null) {
            listOf(move.piece.color.opposite(), move.piece.color)
        } else {
            PieceColor.entries.toList()
        }
        for (color in colorOrder) {
            val prevPinned = findPinnedSquares(previousState.board, color)
            val nextPinned = findPinnedSquares(nextState.board, color)
            for (sq in nextPinned.sortedWith(compareBy<Square> { it.file }.thenBy { it.rank })) {
                // Sliding an already-pinned piece along its own pin ray is not a newly created pin.
                if (move != null && sq == move.to && move.from in prevPinned) {
                    continue
                }
                val pieceNow = nextState.pieceAt(sq) ?: continue
                val pieceBefore = previousState.pieceAt(sq)
                if (sq !in prevPinned || pieceNow != pieceBefore) {
                    newlyPinned.add(PinnedPieceInfo(piece = pieceNow, square = sq))
                }
            }
        }
        return newlyPinned
    }

    /**
     * Returns true if the move from [previousState] to [nextState] caused at least one piece
     * to become newly pinned against its own king.
     */
    fun hasNewlyPinnedPiece(
        previousState: ChessState,
        nextState: ChessState,
        move: ChessMove? = null
    ): Boolean = findNewlyPinnedPieces(previousState, nextState, move).isNotEmpty()

    /** Evaluates checkmate, stalemate, insufficient material, fifty-move draw, check, or active. */
    fun evaluateStatus(state: ChessState): GameStatus {
        val inCheck = isKingInCheck(state.board, state.turn)
        val hasLegalMove = hasAnyLegalMove(state)
        if (!hasLegalMove) {
            return if (inCheck) {
                GameStatus.Checkmate(winner = state.turn.opposite())
            } else {
                GameStatus.Stalemate
            }
        }
        if (state.halfMoveClock >= 100) {
            return GameStatus.DrawFiftyMove
        }
        if (isInsufficientMaterial(state.board)) {
            return GameStatus.DrawInsufficientMaterial
        }
        return if (inCheck) GameStatus.Check else GameStatus.Active
    }

    private fun hasAnyLegalMove(state: ChessState): Boolean {
        for (rank in 0..7) {
            for (file in 0..7) {
                val sq = Square(rank, file)
                val piece = state.pieceAt(sq)
                if (piece != null && piece.color == state.turn) {
                    for (move in pseudoLegalMovesFrom(state, sq, piece)) {
                        val nextBoard = applyMoveToBoard(state.board, move)
                        if (!isKingInCheck(nextBoard, piece.color)) {
                            return true
                        }
                    }
                }
            }
        }
        return false
    }

    fun isInsufficientMaterial(board: List<Piece?>): Boolean {
        var knights = 0
        val bishopSquareColors = mutableSetOf<Boolean>()
        for (i in 0..63) {
            val piece = board[i] ?: continue
            when (piece.type) {
                PieceType.PAWN, PieceType.ROOK, PieceType.QUEEN -> return false
                PieceType.KNIGHT -> knights++
                PieceType.BISHOP -> {
                    val sq = Square(i / 8, i % 8)
                    bishopSquareColors.add(sq.isLightSquare)
                }
                PieceType.KING -> Unit
            }
        }
        if (knights == 0 && bishopSquareColors.size <= 1) return true
        if (knights == 1 && bishopSquareColors.isEmpty()) return true
        return false
    }

    private fun pseudoLegalMovesFrom(state: ChessState, from: Square, piece: Piece): List<ChessMove> {
        return when (piece.type) {
            PieceType.PAWN -> generatePawnMoves(state, from, piece)
            PieceType.KNIGHT -> generateStepMoves(state, from, piece, KNIGHT_OFFSETS)
            PieceType.BISHOP -> generateSlidingMoves(state, from, piece, BISHOP_DIRECTIONS)
            PieceType.ROOK -> generateSlidingMoves(state, from, piece, ROOK_DIRECTIONS)
            PieceType.QUEEN -> generateSlidingMoves(state, from, piece, QUEEN_DIRECTIONS)
            PieceType.KING -> generateKingMoves(state, from, piece)
        }
    }

    private fun generatePawnMoves(state: ChessState, from: Square, piece: Piece): List<ChessMove> {
        val moves = mutableListOf<ChessMove>()
        val dir = if (piece.color == PieceColor.WHITE) 1 else -1
        val startRank = if (piece.color == PieceColor.WHITE) 1 else 6
        val promoRank = if (piece.color == PieceColor.WHITE) 7 else 0

        fun addPawnMove(to: Square, captured: Piece? = null, capturedSq: Square? = null, isEp: Boolean = false) {
            if (to.rank == promoRank) {
                for (promoType in PROMOTION_CHOICES) {
                    moves.add(
                        ChessMove(
                            from = from,
                            to = to,
                            piece = piece,
                            capturedPiece = captured,
                            capturedSquare = capturedSq,
                            promotion = promoType,
                            isEnPassant = isEp
                        )
                    )
                }
            } else {
                moves.add(
                    ChessMove(
                        from = from,
                        to = to,
                        piece = piece,
                        capturedPiece = captured,
                        capturedSquare = capturedSq,
                        isEnPassant = isEp
                    )
                )
            }
        }

        val oneRank = from.rank + dir
        if (Square.isValid(oneRank, from.file) && state.pieceAt(oneRank, from.file) == null) {
            addPawnMove(Square(oneRank, from.file))

            val twoRank = from.rank + 2 * dir
            if (from.rank == startRank && state.pieceAt(twoRank, from.file) == null) {
                addPawnMove(Square(twoRank, from.file))
            }
        }

        for (df in listOf(-1, 1)) {
            val targetFile = from.file + df
            if (!Square.isValid(oneRank, targetFile)) continue
            val targetSq = Square(oneRank, targetFile)
            val occupant = state.pieceAt(targetSq)
            if (occupant != null && occupant.color != piece.color) {
                addPawnMove(targetSq, captured = occupant, capturedSq = targetSq)
            } else if (state.enPassantTarget == targetSq) {
                val epCapturedSq = Square(from.rank, targetFile)
                val epPawn = state.pieceAt(epCapturedSq)
                if (epPawn != null && epPawn.color != piece.color && epPawn.type == PieceType.PAWN) {
                    addPawnMove(targetSq, captured = epPawn, capturedSq = epCapturedSq, isEp = true)
                }
            }
        }

        return moves
    }

    private fun generateStepMoves(
        state: ChessState,
        from: Square,
        piece: Piece,
        offsets: List<Pair<Int, Int>>
    ): List<ChessMove> {
        val moves = mutableListOf<ChessMove>()
        for ((dr, df) in offsets) {
            val r = from.rank + dr
            val f = from.file + df
            if (!Square.isValid(r, f)) continue
            val to = Square(r, f)
            val occupant = state.pieceAt(to)
            if (occupant == null) {
                moves.add(ChessMove(from = from, to = to, piece = piece))
            } else if (occupant.color != piece.color) {
                moves.add(
                    ChessMove(
                        from = from,
                        to = to,
                        piece = piece,
                        capturedPiece = occupant,
                        capturedSquare = to
                    )
                )
            }
        }
        return moves
    }

    private fun generateSlidingMoves(
        state: ChessState,
        from: Square,
        piece: Piece,
        directions: List<Pair<Int, Int>>
    ): List<ChessMove> {
        val moves = mutableListOf<ChessMove>()
        for ((dr, df) in directions) {
            var r = from.rank + dr
            var f = from.file + df
            while (Square.isValid(r, f)) {
                val to = Square(r, f)
                val occupant = state.pieceAt(to)
                if (occupant == null) {
                    moves.add(ChessMove(from = from, to = to, piece = piece))
                } else {
                    if (occupant.color != piece.color) {
                        moves.add(
                            ChessMove(
                                from = from,
                                to = to,
                                piece = piece,
                                capturedPiece = occupant,
                                capturedSquare = to
                            )
                        )
                    }
                    break
                }
                r += dr
                f += df
            }
        }
        return moves
    }

    private fun generateKingMoves(state: ChessState, from: Square, piece: Piece): List<ChessMove> {
        val moves = generateStepMoves(state, from, piece, KING_OFFSETS).toMutableList()
        val homeRank = if (piece.color == PieceColor.WHITE) 0 else 7
        val enemy = piece.color.opposite()

        if (from.rank == homeRank && from.file == 4 && !isSquareAttacked(state.board, from, enemy)) {
            val canKingSide = if (piece.color == PieceColor.WHITE) {
                state.castlingRights.whiteKingSide
            } else {
                state.castlingRights.blackKingSide
            }
            if (canKingSide) {
                val rook = state.pieceAt(homeRank, 7)
                val fSq = Square(homeRank, 5)
                val gSq = Square(homeRank, 6)
                if (
                    rook != null && rook.color == piece.color && rook.type == PieceType.ROOK &&
                    state.pieceAt(fSq) == null && state.pieceAt(gSq) == null &&
                    !isSquareAttacked(state.board, fSq, enemy) &&
                    !isSquareAttacked(state.board, gSq, enemy)
                ) {
                    moves.add(ChessMove(from = from, to = gSq, piece = piece, isCastleKingSide = true))
                }
            }

            val canQueenSide = if (piece.color == PieceColor.WHITE) {
                state.castlingRights.whiteQueenSide
            } else {
                state.castlingRights.blackQueenSide
            }
            if (canQueenSide) {
                val rook = state.pieceAt(homeRank, 0)
                val bSq = Square(homeRank, 1)
                val cSq = Square(homeRank, 2)
                val dSq = Square(homeRank, 3)
                if (
                    rook != null && rook.color == piece.color && rook.type == PieceType.ROOK &&
                    state.pieceAt(bSq) == null && state.pieceAt(cSq) == null && state.pieceAt(dSq) == null &&
                    !isSquareAttacked(state.board, dSq, enemy) &&
                    !isSquareAttacked(state.board, cSq, enemy)
                ) {
                    moves.add(ChessMove(from = from, to = cSq, piece = piece, isCastleQueenSide = true))
                }
            }
        }
        return moves
    }

    private fun applyMoveToBoard(board: List<Piece?>, move: ChessMove): List<Piece?> {
        val next = board.toMutableList()
        next[move.from.index] = null

        if (move.isEnPassant && move.capturedSquare != null) {
            next[move.capturedSquare.index] = null
        }

        val placedPiece = if (move.promotion != null) {
            Piece(move.piece.color, move.promotion)
        } else {
            move.piece
        }
        next[move.to.index] = placedPiece

        if (move.isCastleKingSide) {
            val rank = move.from.rank
            next[Square(rank, 5).index] = next[Square(rank, 7).index]
            next[Square(rank, 7).index] = null
        } else if (move.isCastleQueenSide) {
            val rank = move.from.rank
            next[Square(rank, 3).index] = next[Square(rank, 0).index]
            next[Square(rank, 0).index] = null
        }

        return next.toList()
    }

    private fun updateCastlingRights(rights: CastlingRights, move: ChessMove): CastlingRights {
        var wk = rights.whiteKingSide
        var wq = rights.whiteQueenSide
        var bk = rights.blackKingSide
        var bq = rights.blackQueenSide

        if (move.piece.type == PieceType.KING) {
            if (move.piece.color == PieceColor.WHITE) {
                wk = false; wq = false
            } else {
                bk = false; bq = false
            }
        }
        if (move.from == Square(0, 7) || move.to == Square(0, 7)) wk = false
        if (move.from == Square(0, 0) || move.to == Square(0, 0)) wq = false
        if (move.from == Square(7, 7) || move.to == Square(7, 7)) bk = false
        if (move.from == Square(7, 0) || move.to == Square(7, 0)) bq = false

        return CastlingRights(wk, wq, bk, bq)
    }
}
