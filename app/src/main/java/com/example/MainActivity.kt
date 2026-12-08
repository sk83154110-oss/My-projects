package com.example // Change this package line if you move MainActivity.kt to another project.

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

// ============================================================================
// High-Contrast Palette (Self-Contained for Easy Portability)
// ============================================================================

private object HighContrastPalette {
    val Background = Color(0xFF0B0F17)
    val Surface = Color(0xFF141B29)
    val SurfaceElevated = Color(0xFF1E293B)
    val Border = Color(0xFF384763)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFD6E0F0)

    val LightSquare = Color(0xFFE9DEC9)
    val DarkSquare = Color(0xFF475A72)

    val WhiteDiscFill = Color(0xFFFFFFFF)
    val WhiteDiscStroke = Color(0xFF0B0F17)
    val WhiteGlyphColor = Color(0xFF000000)

    val BlackDiscFill = Color(0xFF0B0F17)
    val BlackDiscStroke = Color(0xFFF8FAFC)
    val BlackGlyphColor = Color(0xFFFFFFFF)

    val SelectedFill = Color(0x66FFD60A)
    val SelectedBorder = Color(0xFFFFD60A)

    val LegalMoveDot = Color(0xFF00E5FF)
    val LegalMoveBorder = Color(0xFF00E5FF)

    val CaptureBorder = Color(0xFFFF4D4F)
    val CaptureFill = Color(0x4DFF4D4F)

    val LastMoveFill = Color(0x55F59E0B)
    val LastMoveBorder = Color(0xFFF59E0B)

    val CheckFill = Color(0xCCE5002B)
    val CheckBorder = Color(0xFFFFFFFF)

    val AccentGold = Color(0xFFFFD60A)
    val AccentCyan = Color(0xFF38BDF8)
    val AccentDanger = Color(0xFFFF4D4F)
}

private val AccessibleChessColorScheme = darkColorScheme(
    primary = HighContrastPalette.AccentGold,
    onPrimary = Color(0xFF0B0F17),
    secondary = HighContrastPalette.AccentCyan,
    onSecondary = Color(0xFF0B0F17),
    background = HighContrastPalette.Background,
    onBackground = HighContrastPalette.TextPrimary,
    surface = HighContrastPalette.Surface,
    onSurface = HighContrastPalette.TextPrimary,
    surfaceVariant = HighContrastPalette.SurfaceElevated,
    onSurfaceVariant = HighContrastPalette.TextSecondary,
    error = HighContrastPalette.AccentDanger,
    onError = Color(0xFFFFFFFF)
)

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

    /** Creates a custom board state and computes its current game status (used for tests too). */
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

    /** Explains in plain, short English why moving from [from] to [to] is illegal. */
    fun explainIllegalMove(state: ChessState, from: Square, to: Square): String {
        if (state.status.isGameOver) {
            return "Illegal move. The game is already over."
        }
        val piece = state.pieceAt(from)
            ?: return "Illegal move. ${from.toSpoken()} is empty."
        if (piece.color != state.turn) {
            return "Illegal move. It is ${state.turn.label}'s turn."
        }
        val target = state.pieceAt(to)
        if (target != null && target.color == piece.color) {
            return "Illegal move. ${to.toSpoken()} has your own ${target.type.label}."
        }

        val dRank = to.rank - from.rank
        val dFile = to.file - from.file

        // Specific castling diagnostics when the king attempts a two-square horizontal move.
        if (piece.type == PieceType.KING && dRank == 0 && abs(dFile) == 2) {
            val homeRank = if (piece.color == PieceColor.WHITE) 0 else 7
            val kingSide = dFile > 0
            val sideName = if (kingSide) "kingside" else "queenside"
            if (from.rank != homeRank || from.file != 4) {
                return "Illegal move. Your king must be on its starting square to castle."
            }
            val hasRight = when {
                piece.color == PieceColor.WHITE && kingSide -> state.castlingRights.whiteKingSide
                piece.color == PieceColor.WHITE && !kingSide -> state.castlingRights.whiteQueenSide
                piece.color == PieceColor.BLACK && kingSide -> state.castlingRights.blackKingSide
                else -> state.castlingRights.blackQueenSide
            }
            if (!hasRight) {
                return "Illegal move. Castling $sideName is no longer allowed because the king or rook already moved."
            }
            val rookSquare = Square(homeRank, if (kingSide) 7 else 0)
            val rook = state.pieceAt(rookSquare)
            if (rook == null || rook.color != piece.color || rook.type != PieceType.ROOK) {
                return "Illegal move. There is no rook on ${rookSquare.toSpoken()} to castle with."
            }
            val emptyFiles = if (kingSide) listOf(5, 6) else listOf(1, 2, 3)
            if (emptyFiles.any { f -> state.pieceAt(homeRank, f) != null }) {
                return "Illegal move. Squares between your king and rook are blocked."
            }
            if (isKingInCheck(state.board, piece.color)) {
                return "Illegal move. You cannot castle while in check."
            }
            val passSquare = Square(homeRank, if (kingSide) 5 else 3)
            if (isSquareAttacked(state.board, passSquare, piece.color.opposite())) {
                return "Illegal move. Your king cannot pass through check on ${passSquare.toSpoken()}."
            }
            if (isSquareAttacked(state.board, to, piece.color.opposite())) {
                return "Illegal move. Your king cannot castle into check on ${to.toSpoken()}."
            }
        }

        // Check if the move is pseudo-legal; if so, king safety is the reason it is illegal.
        val pseudoLegal = pseudoLegalMovesFrom(state, from, piece).any { it.to == to }
        if (pseudoLegal) {
            return when {
                isKingInCheck(state.board, piece.color) ->
                    "Illegal move. That move does not get your king out of check."
                piece.type == PieceType.KING ->
                    "Illegal move. Your king cannot move into check."
                else ->
                    "Illegal move. That move would leave your king in check."
            }
        }

        // Piece-specific movement pattern or obstruction reasons.
        return when (piece.type) {
            PieceType.PAWN -> explainIllegalPawnMove(state, from, to, piece.color, target)
            PieceType.ROOK -> {
                if (dRank == 0 || dFile == 0) {
                    "Illegal move. The rook's path is blocked."
                } else {
                    "Illegal move. A rook moves only in straight lines."
                }
            }
            PieceType.BISHOP -> {
                if (abs(dRank) == abs(dFile)) {
                    "Illegal move. The bishop's path is blocked."
                } else {
                    "Illegal move. A bishop moves only diagonally."
                }
            }
            PieceType.QUEEN -> {
                if (dRank == 0 || dFile == 0 || abs(dRank) == abs(dFile)) {
                    "Illegal move. The queen's path is blocked."
                } else {
                    "Illegal move. A queen moves only in straight lines or diagonals."
                }
            }
            PieceType.KNIGHT ->
                "Illegal move. A knight moves in an L shape."
            PieceType.KING ->
                "Illegal move. A king moves only one square at a time."
        }
    }

    private fun explainIllegalPawnMove(
        state: ChessState,
        from: Square,
        to: Square,
        color: PieceColor,
        target: Piece?
    ): String {
        val dir = if (color == PieceColor.WHITE) 1 else -1
        val startRank = if (color == PieceColor.WHITE) 1 else 6
        val dRank = to.rank - from.rank
        val dFile = to.file - from.file

        if (dRank * dir <= 0) {
            return "Illegal move. A pawn cannot move backward or sideways."
        }
        if (dFile == 0 && dRank == dir && target != null) {
            return "Illegal move. A pawn cannot capture straight ahead."
        }
        if (dFile == 0 && dRank == 2 * dir) {
            if (from.rank != startRank) {
                return "Illegal move. A pawn can move two squares only from its starting rank."
            }
            return "Illegal move. The pawn's path is blocked."
        }
        if (abs(dFile) == 1 && dRank == dir && target == null) {
            return "Illegal move. A pawn moves diagonally only to capture."
        }
        return "Illegal move. A pawn cannot move from ${from.toSpoken()} to ${to.toSpoken()}."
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
        // Pawn attacks: look backward from target to where an attacking pawn would sit.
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

        // Knight attacks.
        for ((dr, df) in KNIGHT_OFFSETS) {
            val r = target.rank + dr
            val f = target.file + df
            if (Square.isValid(r, f)) {
                val p = board[r * 8 + f]
                if (p != null && p.color == byColor && p.type == PieceType.KNIGHT) return true
            }
        }

        // King attacks.
        for ((dr, df) in KING_OFFSETS) {
            val r = target.rank + dr
            val f = target.file + df
            if (Square.isValid(r, f)) {
                val p = board[r * 8 + f]
                if (p != null && p.color == byColor && p.type == PieceType.KING) return true
            }
        }

        // Orthogonal sliding attacks (Rook, Queen).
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

        // Diagonal sliding attacks (Bishop, Queen).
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

    /**
     * Insufficient material check:
     * - K vs K
     * - K + B vs K or K + N vs K
     * - K + Bishop(s) vs K + Bishop(s) where all bishops share the same square color.
     */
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
        val totalMinors = knights + bishopSquareColors.size
        if (knights == 0 && bishopSquareColors.size <= 1) {
            // Covers K vs K, K+B vs K, and any number of bishops all on the same square color.
            return true
        }
        if (knights == 1 && bishopSquareColors.isEmpty()) {
            // Covers K+N vs K.
            return true
        }
        return totalMinors == 0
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

        // Single step forward.
        val oneRank = from.rank + dir
        if (Square.isValid(oneRank, from.file) && state.pieceAt(oneRank, from.file) == null) {
            addPawnMove(Square(oneRank, from.file))

            // Two-step advance from starting rank if both squares are empty.
            val twoRank = from.rank + 2 * dir
            if (from.rank == startRank && state.pieceAt(twoRank, from.file) == null) {
                addPawnMove(Square(twoRank, from.file))
            }
        }

        // Diagonal captures and en passant.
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

        // Castling requires the king to be on e1/e8 and not currently in check.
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
                    moves.add(
                        ChessMove(
                            from = from,
                            to = gSq,
                            piece = piece,
                            isCastleKingSide = true
                        )
                    )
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
                    moves.add(
                        ChessMove(
                            from = from,
                            to = cSq,
                            piece = piece,
                            isCastleQueenSide = true
                        )
                    )
                }
            }
        }
        return moves
    }

    private fun applyMoveToBoard(board: List<Piece?>, move: ChessMove): List<Piece?> {
        val next = board.toMutableList()
        next[move.from.index] = null

        // Remove captured piece (for en passant, capturedSquare differs from move.to).
        if (move.isEnPassant && move.capturedSquare != null) {
            next[move.capturedSquare.index] = null
        }

        // Place moved or promoted piece on destination.
        val placedPiece = if (move.promotion != null) {
            Piece(move.piece.color, move.promotion)
        } else {
            move.piece
        }
        next[move.to.index] = placedPiece

        // Move the rook alongside the king when castling.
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

        // Moving king or rook revokes respective castling rights.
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

// ============================================================================
// Audio Feedback (TextToSpeech + ToneGenerator, All Safely Wrapped)
// ============================================================================

enum class SoundCue {
    MOVE,
    CAPTURE,
    CHECK,
    CHECKMATE,
    ILLEGAL
}

class ChessAudioController(activity: ComponentActivity) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeech: String? = null
    private var toneGenerator: ToneGenerator? = null

    init {
        try {
            tts = TextToSpeech(activity.applicationContext, this)
        } catch (_: Throwable) {
            tts = null
        }
        try {
            toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, 85)
        } catch (_: Throwable) {
            toneGenerator = null
        }
    }

    override fun onInit(status: Int) {
        try {
            if (status == TextToSpeech.SUCCESS) {
                val engine = tts ?: return
                val res = engine.setLanguage(Locale.US)
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.setLanguage(Locale.ENGLISH)
                }
                engine.setSpeechRate(1.0f)
                ttsReady = true
                pendingSpeech?.let { text ->
                    pendingSpeech = null
                    speak(text)
                }
            }
        } catch (_: Throwable) {
            ttsReady = false
        }
    }

    fun speak(text: String) {
        if (text.isBlank()) return
        try {
            if (ttsReady) {
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "chess_${System.nanoTime()}")
            } else {
                pendingSpeech = text
            }
        } catch (_: Throwable) {
            // Ignore audio failures so gameplay is never interrupted.
        }
    }

    fun playTone(cue: SoundCue) {
        try {
            val tg = toneGenerator ?: return
            tg.stopTone()
            when (cue) {
                SoundCue.MOVE -> tg.startTone(ToneGenerator.TONE_PROP_BEEP, 85)
                SoundCue.CAPTURE -> tg.startTone(ToneGenerator.TONE_PROP_ACK, 150)
                SoundCue.CHECK -> tg.startTone(ToneGenerator.TONE_CDMA_ABBR_ALERT, 220)
                SoundCue.CHECKMATE -> tg.startTone(ToneGenerator.TONE_CDMA_CONFIRM, 380)
                SoundCue.ILLEGAL -> tg.startTone(ToneGenerator.TONE_PROP_NACK, 200)
            }
        } catch (_: Throwable) {
            // Ignore ToneGenerator failures on devices without audio output.
        }
    }

    fun release() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Throwable) {
        }
        tts = null
        ttsReady = false
        try {
            toneGenerator?.release()
        } catch (_: Throwable) {
        }
        toneGenerator = null
    }
}

// ============================================================================
// UI State & ViewModel
// ============================================================================

data class PendingPromotion(
    val from: Square,
    val to: Square,
    val options: List<ChessMove>
)

data class ChessUiState(
    val gameState: ChessState = ChessEngine.initialState(),
    val selectedSquare: Square? = null,
    val legalMovesForSelection: List<ChessMove> = emptyList(),
    val pendingPromotion: PendingPromotion? = null,
    val history: List<ChessState> = emptyList(),
    val lastAnnouncement: String = "New game. White to move."
) {
    val canUndo: Boolean get() = history.isNotEmpty()
    val legalTargets: Map<Square, List<ChessMove>>
        get() = legalMovesForSelection.groupBy { it.to }
    val checkedKingSquare: Square?
        get() = if (gameState.status is GameStatus.Check || gameState.status is GameStatus.Checkmate) {
            ChessEngine.findKingSquare(gameState.board, gameState.turn)
        } else {
            null
        }
}

class ChessViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(ChessUiState())
    val uiState: StateFlow<ChessUiState> = _uiState.asStateFlow()

    /** Handles tapping (or TalkBack double-tapping) any square on the 8x8 board. */
    fun onSquareTapped(square: Square, onFeedback: (String, SoundCue?) -> Unit) {
        val current = _uiState.value
        val state = current.gameState

        if (state.status.isGameOver) {
            val message = "Illegal move. The game is over. Tap new game or undo."
            recordAnnouncement(message)
            onFeedback(message, SoundCue.ILLEGAL)
            return
        }

        val selected = current.selectedSquare
        val tappedPiece = state.pieceAt(square)

        // Case 1: No piece is selected yet.
        if (selected == null) {
            if (tappedPiece == null) {
                val message = "${square.toSpoken()} is empty. ${state.turn.capitalized()} to move."
                recordAnnouncement(message)
                onFeedback(message, null)
                return
            }
            if (tappedPiece.color != state.turn) {
                val message = "Illegal move. ${square.toSpoken()} has a ${tappedPiece.spokenName()}. It is ${state.turn.label}'s turn."
                recordAnnouncement(message)
                onFeedback(message, SoundCue.ILLEGAL)
                return
            }
            val moves = ChessEngine.legalMovesFrom(state, square)
            val distinctTargets = moves.map { it.to }.distinct().size
            val moveSummary = when (distinctTargets) {
                0 -> "No legal moves."
                1 -> "1 legal move."
                else -> "$distinctTargets legal moves."
            }
            val message = "${tappedPiece.spokenName().replaceFirstChar { it.uppercase() }} on ${square.toSpoken()} selected. $moveSummary"
            _uiState.update {
                it.copy(
                    selectedSquare = square,
                    legalMovesForSelection = moves,
                    lastAnnouncement = message
                )
            }
            onFeedback(message, null)
            return
        }

        // Case 2: Tapping the currently selected square deselects it.
        if (square == selected) {
            val pieceName = state.pieceAt(selected)?.spokenName()?.replaceFirstChar { it.uppercase() } ?: "Piece"
            val message = "$pieceName on ${selected.toSpoken()} deselected."
            _uiState.update {
                it.copy(
                    selectedSquare = null,
                    legalMovesForSelection = emptyList(),
                    lastAnnouncement = message
                )
            }
            onFeedback(message, null)
            return
        }

        // Case 3: Check whether the destination is a legal move for the selected piece.
        val matchingMoves = current.legalMovesForSelection.filter { it.to == square }
        if (matchingMoves.isNotEmpty()) {
            if (matchingMoves.size > 1 && matchingMoves.all { it.promotion != null }) {
                val message = "Pawn promotion on ${square.toSpoken()}. Choose queen, rook, bishop, or knight."
                _uiState.update {
                    it.copy(
                        pendingPromotion = PendingPromotion(selected, square, matchingMoves),
                        lastAnnouncement = message
                    )
                }
                onFeedback(message, null)
            } else {
                executeMove(matchingMoves.first(), onFeedback)
            }
            return
        }

        // Case 4: Illegal destination — keep piece in place and announce exact reason.
        val reason = ChessEngine.explainIllegalMove(state, selected, square)
        recordAnnouncement(reason)
        onFeedback(reason, SoundCue.ILLEGAL)
    }

    /** Completes a pending pawn promotion once the user picks a piece in the dialog. */
    fun onPromotionSelected(choice: PieceType, onFeedback: (String, SoundCue?) -> Unit) {
        val pending = _uiState.value.pendingPromotion ?: return
        val chosenMove = pending.options.firstOrNull { it.promotion == choice } ?: return
        _uiState.update { it.copy(pendingPromotion = null) }
        executeMove(chosenMove, onFeedback)
    }

    fun onPromotionCanceled(onFeedback: (String, SoundCue?) -> Unit) {
        if (_uiState.value.pendingPromotion == null) return
        val message = "Promotion canceled. ${_uiState.value.gameState.turn.capitalized()} to move."
        _uiState.update {
            it.copy(
                pendingPromotion = null,
                lastAnnouncement = message
            )
        }
        onFeedback(message, null)
    }

    fun onNewGame(onFeedback: (String, SoundCue?) -> Unit) {
        val message = "New game. White to move."
        _uiState.value = ChessUiState(
            gameState = ChessEngine.initialState(),
            lastAnnouncement = message
        )
        onFeedback(message, SoundCue.MOVE)
    }

    fun onUndo(onFeedback: (String, SoundCue?) -> Unit) {
        val current = _uiState.value
        if (current.history.isEmpty()) {
            val message = "Nothing to undo."
            recordAnnouncement(message)
            onFeedback(message, SoundCue.ILLEGAL)
            return
        }
        val restored = current.history.last()
        val statusSuffix = if (restored.status is GameStatus.Check) {
            "${restored.turn.capitalized()} is in check."
        } else {
            "${restored.turn.capitalized()} to move."
        }
        val message = "Move undone. $statusSuffix"
        _uiState.value = current.copy(
            gameState = restored,
            selectedSquare = null,
            legalMovesForSelection = emptyList(),
            pendingPromotion = null,
            history = current.history.dropLast(1),
            lastAnnouncement = message
        )
        onFeedback(message, SoundCue.MOVE)
    }

    fun onRepeatLastAnnouncement(onFeedback: (String, SoundCue?) -> Unit) {
        onFeedback(_uiState.value.lastAnnouncement, null)
    }

    /** Reads all remaining pieces belonging to the player whose turn it is. */
    fun onReadMyPieces(onFeedback: (String, SoundCue?) -> Unit) {
        val state = _uiState.value.gameState
        val color = state.turn
        val grouped = linkedMapOf<PieceType, MutableList<Square>>()
        for (type in PieceType.entries) {
            grouped[type] = mutableListOf()
        }
        for (rank in 7 downTo 0) {
            for (file in 0..7) {
                val sq = Square(rank, file)
                val piece = state.pieceAt(sq)
                if (piece != null && piece.color == color) {
                    grouped[piece.type]?.add(sq)
                }
            }
        }
        val parts = mutableListOf("${color.capitalized()} pieces.")
        for ((type, squares) in grouped) {
            if (squares.isEmpty()) continue
            val coords = squares.joinToString(", ") { it.toSpoken() }
            val label = if (squares.size == 1) type.label.replaceFirstChar { it.uppercase() } else type.pluralLabel.replaceFirstChar { it.uppercase() }
            parts.add("$label on $coords.")
        }
        if (state.status is GameStatus.Check) {
            parts.add("Your king is in check.")
        }
        val message = parts.joinToString(" ")
        recordAnnouncement(message)
        onFeedback(message, null)
    }

    private fun executeMove(move: ChessMove, onFeedback: (String, SoundCue?) -> Unit) {
        val current = _uiState.value
        val nextState = ChessEngine.applyMove(current.gameState, move)
        val announcement = formatMoveAnnouncement(move, nextState)
        val cue = when (nextState.status) {
            is GameStatus.Checkmate -> SoundCue.CHECKMATE
            is GameStatus.Check -> SoundCue.CHECK
            else -> if (move.isCapture) SoundCue.CAPTURE else SoundCue.MOVE
        }
        _uiState.value = current.copy(
            gameState = nextState,
            selectedSquare = null,
            legalMovesForSelection = emptyList(),
            pendingPromotion = null,
            history = current.history + current.gameState,
            lastAnnouncement = announcement
        )
        onFeedback(announcement, cue)
    }

    private fun recordAnnouncement(message: String) {
        _uiState.update { it.copy(lastAnnouncement = message) }
    }

    private fun formatMoveAnnouncement(move: ChessMove, nextState: ChessState): String {
        val movePhrase = buildString {
            val actor = move.piece.spokenName().replaceFirstChar { it.uppercase() }
            when {
                move.isCastleKingSide -> {
                    append("${move.piece.color.capitalized()} castles kingside, king ${move.from.toSpoken()} to ${move.to.toSpoken()}")
                }
                move.isCastleQueenSide -> {
                    append("${move.piece.color.capitalized()} castles queenside, king ${move.from.toSpoken()} to ${move.to.toSpoken()}")
                }
                else -> {
                    append("$actor ${move.from.toSpoken()} to ${move.to.toSpoken()}")
                }
            }
            if (move.capturedPiece != null) {
                append(", captures ${move.capturedPiece.spokenName()}")
                if (move.isEnPassant) append(" en passant")
            }
            if (move.promotion != null) {
                append(", promotes to ${move.promotion.label}")
            }
            append(".")
        }

        val statusPhrase = when (val status = nextState.status) {
            is GameStatus.Checkmate -> "Checkmate! ${status.winner.capitalized()} wins."
            is GameStatus.Stalemate -> "Stalemate. The game is a draw."
            is GameStatus.DrawInsufficientMaterial -> "Draw by insufficient material."
            is GameStatus.DrawFiftyMove -> "Draw by the fifty move rule."
            is GameStatus.Check -> "Check! ${nextState.turn.capitalized()} to move."
            is GameStatus.Active -> "${nextState.turn.capitalized()} to move."
        }
        return "$movePhrase $statusPhrase"
    }
}

// ============================================================================
// MainActivity
// ============================================================================

class MainActivity : ComponentActivity() {
    private val viewModel: ChessViewModel by viewModels()
    private lateinit var audioController: ChessAudioController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        audioController = ChessAudioController(this)

        // Announce initial turn once TTS finishes initializing on fresh launch.
        if (savedInstanceState == null) {
            audioController.speak(viewModel.uiState.value.lastAnnouncement)
        }

        setContent {
            MaterialTheme(colorScheme = AccessibleChessColorScheme) {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val handleFeedback: (String, SoundCue?) -> Unit = remember {
                    { text, cue ->
                        if (cue != null) audioController.playTone(cue)
                        audioController.speak(text)
                    }
                }

                AccessibleChessScreen(
                    uiState = uiState,
                    onSquareTap = { sq -> viewModel.onSquareTapped(sq, handleFeedback) },
                    onPromotionSelected = { type -> viewModel.onPromotionSelected(type, handleFeedback) },
                    onPromotionCanceled = { viewModel.onPromotionCanceled(handleFeedback) },
                    onNewGame = { viewModel.onNewGame(handleFeedback) },
                    onUndo = { viewModel.onUndo(handleFeedback) },
                    onRepeat = { viewModel.onRepeatLastAnnouncement(handleFeedback) },
                    onReadMyPieces = { viewModel.onReadMyPieces(handleFeedback) }
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::audioController.isInitialized) {
            audioController.release()
        }
    }
}

// ============================================================================
// TalkBack-First High-Contrast Compose UI
// ============================================================================

@Composable
private fun AccessibleChessScreen(
    uiState: ChessUiState,
    onSquareTap: (Square) -> Unit,
    onPromotionSelected: (PieceType) -> Unit,
    onPromotionCanceled: () -> Unit,
    onNewGame: () -> Unit,
    onUndo: () -> Unit,
    onRepeat: () -> Unit,
    onReadMyPieces: () -> Unit
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = HighContrastPalette.Background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            val availableWidth = maxWidth
            val availableHeight = maxHeight
            val isWideLayout = availableWidth > availableHeight && availableWidth >= 600.dp

            if (isWideLayout) {
                val boardSize = minOf(availableHeight, availableWidth * 0.56f)
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1.2f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        ChessBoardGrid(
                            uiState = uiState,
                            boardSize = boardSize,
                            onSquareTap = onSquareTap
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StatusHeaderCard(uiState = uiState)
                        ControlsGrid(
                            canUndo = uiState.canUndo,
                            onNewGame = onNewGame,
                            onUndo = onUndo,
                            onRepeat = onRepeat,
                            onReadMyPieces = onReadMyPieces
                        )
                    }
                }
            } else {
                val boardSize = minOf(availableWidth, 560.dp)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatusHeaderCard(
                        uiState = uiState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 560.dp)
                    )

                    ChessBoardGrid(
                        uiState = uiState,
                        boardSize = boardSize,
                        onSquareTap = onSquareTap
                    )

                    ControlsGrid(
                        canUndo = uiState.canUndo,
                        onNewGame = onNewGame,
                        onUndo = onUndo,
                        onRepeat = onRepeat,
                        onReadMyPieces = onReadMyPieces,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 560.dp)
                    )
                }
            }
        }
    }

    // Accessible modal dialog for pawn promotion (Queen, Rook, Bishop, Knight).
    val pending = uiState.pendingPromotion
    if (pending != null) {
        PromotionDialog(
            color = uiState.gameState.turn,
            targetSquare = pending.to,
            onSelect = onPromotionSelected,
            onDismiss = onPromotionCanceled
        )
    }
}

@Composable
private fun StatusHeaderCard(
    uiState: ChessUiState,
    modifier: Modifier = Modifier
) {
    val state = uiState.gameState
    val statusHeadline = when (val status = state.status) {
        is GameStatus.Active -> "${state.turn.capitalized()} to move"
        is GameStatus.Check -> "${state.turn.capitalized()} to move — CHECK"
        is GameStatus.Checkmate -> "Checkmate — ${status.winner.capitalized()} wins"
        is GameStatus.Stalemate -> "Draw — Stalemate"
        is GameStatus.DrawInsufficientMaterial -> "Draw — Insufficient material"
        is GameStatus.DrawFiftyMove -> "Draw — Fifty-move rule"
    }
    val borderColor = when (state.status) {
        is GameStatus.Check, is GameStatus.Checkmate -> HighContrastPalette.AccentDanger
        is GameStatus.Stalemate,
        is GameStatus.DrawInsufficientMaterial,
        is GameStatus.DrawFiftyMove -> HighContrastPalette.AccentCyan
        is GameStatus.Active -> HighContrastPalette.Border
    }

    Surface(
        modifier = modifier
            .testTag("status_header_card")
            .semantics(mergeDescendants = true) {
                heading()
                contentDescription = "$statusHeadline. ${uiState.lastAnnouncement}"
            },
        shape = RoundedCornerShape(16.dp),
        color = HighContrastPalette.Surface,
        border = BorderStroke(2.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Visual turn disc matching the active player's piece styling.
                val isWhiteTurn = state.turn == PieceColor.WHITE
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(
                            if (isWhiteTurn) HighContrastPalette.WhiteDiscFill
                            else HighContrastPalette.BlackDiscFill
                        )
                        .border(
                            width = 2.dp,
                            color = if (isWhiteTurn) HighContrastPalette.WhiteDiscStroke
                            else HighContrastPalette.BlackDiscStroke,
                            shape = CircleShape
                        )
                        .clearAndSetSemantics {}
                )
                Text(
                    text = statusHeadline,
                    color = HighContrastPalette.TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clearAndSetSemantics {}
                )
            }
            Text(
                text = uiState.lastAnnouncement,
                color = HighContrastPalette.TextSecondary,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clearAndSetSemantics {}
            )
        }
    }
}

@Composable
private fun ChessBoardGrid(
    uiState: ChessUiState,
    boardSize: Dp,
    onSquareTap: (Square) -> Unit
) {
    val state = uiState.gameState
    val legalTargets = remember(uiState.legalMovesForSelection) { uiState.legalTargets }
    val checkedKingSq = uiState.checkedKingSquare
    val lastMove = state.lastMove
    val coordLabelWidth = 14.dp
    val innerBoardSize = (boardSize - coordLabelWidth - 6.dp).coerceAtLeast(240.dp)

    Surface(
        modifier = Modifier
            .width(boardSize)
            .testTag("chess_board"),
        shape = RoundedCornerShape(14.dp),
        color = HighContrastPalette.Surface,
        border = BorderStroke(2.dp, HighContrastPalette.Border)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp)
                .semantics { isTraversalGroup = true }
        ) {
            // Ranks 8 down to 1, files a to h — exact deterministic TalkBack swipe order.
            for (rank in 7 downTo 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Decorative rank label excluded from TalkBack swipe order.
                    Text(
                        text = "${rank + 1}",
                        color = HighContrastPalette.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .width(coordLabelWidth)
                            .clearAndSetSemantics {}
                    )

                    Row(
                        modifier = Modifier
                            .width(innerBoardSize)
                            .height(innerBoardSize / 8f)
                    ) {
                        for (file in 0..7) {
                            val square = Square(rank, file)
                            val piece = state.pieceAt(square)
                            val isSelected = uiState.selectedSquare == square
                            val targetMoves = legalTargets[square]
                            val isLegalTarget = targetMoves != null
                            val isCaptureTarget = targetMoves?.any { it.isCapture } == true
                            val isLastMove = lastMove != null && (lastMove.from == square || lastMove.to == square)
                            val isKingInCheck = checkedKingSq == square
                            val swipeIndex = ((7 - rank) * 8 + file).toFloat()

                            ChessSquareCell(
                                square = square,
                                piece = piece,
                                isSelected = isSelected,
                                isLegalTarget = isLegalTarget,
                                isCaptureTarget = isCaptureTarget,
                                isLastMove = isLastMove,
                                isKingInCheck = isKingInCheck,
                                targetMoves = targetMoves,
                                traversalOrder = swipeIndex,
                                onTap = { onSquareTap(square) },
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                            )
                        }
                    }
                }
            }

            // Decorative file labels (a..h) excluded from TalkBack swipe order.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
                    .clearAndSetSemantics {},
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(modifier = Modifier.width(coordLabelWidth))
                Row(modifier = Modifier.width(innerBoardSize)) {
                    for (file in 0..7) {
                        Text(
                            text = ('a'.code + file).toChar().toString(),
                            color = HighContrastPalette.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChessSquareCell(
    square: Square,
    piece: Piece?,
    isSelected: Boolean,
    isLegalTarget: Boolean,
    isCaptureTarget: Boolean,
    isLastMove: Boolean,
    isKingInCheck: Boolean,
    targetMoves: List<ChessMove>?,
    traversalOrder: Float,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val description = remember(
        square, piece, isSelected, isLegalTarget, isCaptureTarget, isLastMove, isKingInCheck, targetMoves
    ) {
        buildSquareContentDescription(
            square = square,
            piece = piece,
            isSelected = isSelected,
            isLegalTarget = isLegalTarget,
            isCaptureTarget = isCaptureTarget,
            isLastMove = isLastMove,
            isKingInCheck = isKingInCheck,
            targetMoves = targetMoves
        )
    }

    val actionLabel = when {
        isSelected -> "deselect piece"
        isCaptureTarget -> "capture piece"
        isLegalTarget -> "move here"
        piece != null -> "select piece"
        else -> "select square"
    }

    val baseColor = if (square.isLightSquare) {
        HighContrastPalette.LightSquare
    } else {
        HighContrastPalette.DarkSquare
    }

    val overlayColor = when {
        isKingInCheck -> HighContrastPalette.CheckFill
        isSelected -> HighContrastPalette.SelectedFill
        isCaptureTarget -> HighContrastPalette.CaptureFill
        isLastMove -> HighContrastPalette.LastMoveFill
        else -> Color.Transparent
    }

    val borderColor = when {
        isKingInCheck -> HighContrastPalette.CheckBorder
        isSelected -> HighContrastPalette.SelectedBorder
        isCaptureTarget -> HighContrastPalette.CaptureBorder
        isLegalTarget -> HighContrastPalette.LegalMoveBorder
        isLastMove -> HighContrastPalette.LastMoveBorder
        else -> Color.Transparent
    }

    val borderWidth = when {
        isKingInCheck || isSelected || isCaptureTarget -> 3.dp
        isLegalTarget || isLastMove -> 2.dp
        else -> 0.dp
    }

    Box(
        modifier = modifier
            .background(baseColor)
            .background(overlayColor)
            .then(
                if (borderWidth > 0.dp) Modifier.border(borderWidth, borderColor)
                else Modifier
            )
            .testTag("square_${square.toAlgebraic()}")
            .clickable(role = Role.Button, onClickLabel = actionLabel, onClick = onTap)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                traversalIndex = traversalOrder
            },
        contentAlignment = Alignment.Center
    ) {
        // Piece rendered as bold Unicode glyph centered on a high-contrast black or white disc.
        if (piece != null) {
            PieceDisc(
                piece = piece,
                isCaptureHighlighted = isCaptureTarget,
                modifier = Modifier
                    .fillMaxSize(0.84f)
                    .clearAndSetSemantics {}
            )
        } else if (isLegalTarget) {
            // Bold tactile dot for legal empty target squares (clearly visible on both square shades).
            Box(
                modifier = Modifier
                    .fillMaxSize(0.36f)
                    .clip(CircleShape)
                    .background(HighContrastPalette.LegalMoveDot)
                    .border(2.dp, HighContrastPalette.Background, CircleShape)
                    .clearAndSetSemantics {}
            )
        }
    }
}

@Composable
private fun PieceDisc(
    piece: Piece,
    isCaptureHighlighted: Boolean,
    modifier: Modifier = Modifier
) {
    val isWhite = piece.color == PieceColor.WHITE
    val discFill = if (isWhite) HighContrastPalette.WhiteDiscFill else HighContrastPalette.BlackDiscFill
    val discStroke = when {
        isCaptureHighlighted -> HighContrastPalette.CaptureBorder
        isWhite -> HighContrastPalette.WhiteDiscStroke
        else -> HighContrastPalette.BlackDiscStroke
    }
    val glyphColor = if (isWhite) HighContrastPalette.WhiteGlyphColor else HighContrastPalette.BlackGlyphColor

    BoxWithConstraints(
        modifier = modifier
            .clip(CircleShape)
            .background(discFill)
            .border(width = 2.dp, color = discStroke, shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        // Normalize against fontScale so glyphs stay centered inside the disc even at 200% system font size.
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val glyphSizeSp = ((maxWidth.value * 0.68f) / fontScale).coerceIn(14f, 48f).sp
        Text(
            text = piece.type.glyph,
            color = glyphColor,
            fontSize = glyphSizeSp,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
private fun ControlsGrid(
    canUndo: Boolean,
    onNewGame: () -> Unit,
    onUndo: () -> Unit,
    onRepeat: () -> Unit,
    onReadMyPieces: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ControlActionButton(
                label = "New game",
                icon = Icons.Rounded.RestartAlt,
                onClick = onNewGame,
                containerColor = HighContrastPalette.SurfaceElevated,
                contentColor = HighContrastPalette.TextPrimary,
                borderColor = HighContrastPalette.AccentGold,
                tag = "control_new_game",
                modifier = Modifier.weight(1f)
            )
            ControlActionButton(
                label = "Undo",
                icon = Icons.AutoMirrored.Rounded.Undo,
                onClick = onUndo,
                enabled = canUndo,
                containerColor = HighContrastPalette.SurfaceElevated,
                contentColor = HighContrastPalette.TextPrimary,
                borderColor = if (canUndo) HighContrastPalette.AccentCyan else HighContrastPalette.Border,
                tag = "control_undo",
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ControlActionButton(
                label = "Repeat last announcement",
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                onClick = onRepeat,
                containerColor = HighContrastPalette.SurfaceElevated,
                contentColor = HighContrastPalette.TextPrimary,
                borderColor = HighContrastPalette.AccentCyan,
                tag = "control_repeat_announcement",
                modifier = Modifier.weight(1f)
            )
            ControlActionButton(
                label = "Read my pieces",
                icon = Icons.Rounded.RecordVoiceOver,
                onClick = onReadMyPieces,
                containerColor = HighContrastPalette.AccentGold,
                contentColor = HighContrastPalette.Background,
                borderColor = HighContrastPalette.AccentGold,
                tag = "control_read_my_pieces",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ControlActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    tag: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(2.dp, if (enabled) borderColor else HighContrastPalette.Border),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = HighContrastPalette.Surface,
            disabledContentColor = Color(0xFF7B879D)
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        modifier = modifier
            .heightIn(min = 58.dp)
            .testTag(tag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 18.sp,
            textAlign = TextAlign.Start
        )
    }
}

@Composable
private fun PromotionDialog(
    color: PieceColor,
    targetSquare: Square,
    onSelect: (PieceType) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true)
    ) {
        BackHandler(onBack = onDismiss)
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = HighContrastPalette.Surface,
            border = BorderStroke(2.dp, HighContrastPalette.AccentGold),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("promotion_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Promote pawn on ${targetSquare.toSpoken()}",
                    color = HighContrastPalette.TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = "Choose a piece for ${color.label}.",
                    color = HighContrastPalette.TextSecondary,
                    fontSize = 15.sp
                )

                for (type in ChessEngine.PROMOTION_CHOICES) {
                    val label = type.label.replaceFirstChar { it.uppercase() }
                    Button(
                        onClick = { onSelect(type) },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(2.dp, HighContrastPalette.AccentCyan),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HighContrastPalette.SurfaceElevated,
                            contentColor = HighContrastPalette.TextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("promote_${type.label}")
                            .semantics {
                                contentDescription = "Promote to ${color.label} ${type.label}"
                            }
                    ) {
                        PieceDisc(
                            piece = Piece(color, type),
                            isCaptureHighlighted = false,
                            modifier = Modifier
                                .size(34.dp)
                                .clearAndSetSemantics {}
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = label,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(2.dp, HighContrastPalette.Border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("promote_cancel")
                ) {
                    Text(
                        text = "Cancel",
                        color = HighContrastPalette.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * Builds TalkBack square description like:
 * "e 4, white knight, selected, legal move target, last move"
 */
internal fun buildSquareContentDescription(
    square: Square,
    piece: Piece?,
    isSelected: Boolean,
    isLegalTarget: Boolean,
    isCaptureTarget: Boolean,
    isLastMove: Boolean,
    isKingInCheck: Boolean,
    targetMoves: List<ChessMove>?
): String {
    val parts = mutableListOf<String>()
    parts.add(square.toSpoken())
    parts.add(piece?.spokenName() ?: "empty")
    if (isSelected) parts.add("selected")
    if (isLegalTarget) {
        parts.add("legal move target")
        if (isCaptureTarget) parts.add("capture")
        if (targetMoves?.any { it.isCastleKingSide } == true) parts.add("castle kingside")
        if (targetMoves?.any { it.isCastleQueenSide } == true) parts.add("castle queenside")
        if (targetMoves?.any { it.promotion != null } == true) parts.add("promotion")
    }
    if (isLastMove) parts.add("last move")
    if (isKingInCheck) parts.add("in check")
    return parts.joinToString(", ")
}
