package com.accessible.chess

import java.util.Locale
import kotlin.random.Random

/** Selectable chess engine options for Play vs Computer and Computer vs Computer. */
enum class EngineChoice(
    val id: String,
    val displayName: String,
    val summary: String
) {
    CLASSIC(
        id = "classic",
        displayName = "Classic engine",
        summary = "The engine the app has always used."
    ),
    STRONG(
        id = "strong",
        displayName = "Strong engine",
        summary = "Searches deeper and remembers its past mistakes."
    ),
    STOCKFISH(
        id = "stockfish",
        displayName = "Stockfish",
        summary = "The full Stockfish engine. The strongest engine in the app."
    ),
    MAIA(
        id = "maia",
        displayName = "Maia",
        summary = "Plays like a human at the rating you choose. Needs a downloaded model."
    ),
    LEELA(
        id = "leela",
        displayName = "Leela Chess Zero",
        summary = "Neural network that learned by playing itself. Strong, positional, and human-like, unlike Stockfish."
    );

    companion object {
        fun fromId(id: String?): EngineChoice {
            val normalized = id?.trim()?.lowercase(Locale.ROOT)
            return entries.firstOrNull { it.id == normalized } ?: CLASSIC
        }
    }
}

/** Result of selecting a move, indicating whether Stockfish, Maia, or Leela fell back to StrongChessEngine. */
data class EngineMoveSelection(
    val move: ChessMove?,
    val usedStockfishFallback: Boolean = false,
    val usedMaiaFallback: Boolean = false,
    val usedLeelaFallback: Boolean = false
)

/** Pure, blocking move selection contract used off the main thread by ViewModel coroutines. */
interface MoveEngine {
    val choice: EngineChoice

    fun chooseMoveVsComputer(
        state: ChessState,
        difficulty: AiDifficulty,
        recentPositionKeys: Map<String, Int> = emptyMap(),
        random: Random = Random.Default
    ): ChessMove?

    fun chooseMoveForDemo(
        state: ChessState,
        level: Int,
        recentPositionKeys: Map<String, Int> = emptyMap(),
        random: Random = Random.Default
    ): ChessMove?
}

/** Delegates directly to the existing [ChessAi] without altering any behavior. */
object ClassicMoveEngine : MoveEngine {
    override val choice: EngineChoice = EngineChoice.CLASSIC

    override fun chooseMoveVsComputer(
        state: ChessState,
        difficulty: AiDifficulty,
        recentPositionKeys: Map<String, Int>,
        random: Random
    ): ChessMove? = ChessAi.chooseMove(
        state = state,
        difficulty = difficulty,
        recentPositionKeys = recentPositionKeys,
        random = random
    )

    override fun chooseMoveForDemo(
        state: ChessState,
        level: Int,
        recentPositionKeys: Map<String, Int>,
        random: Random
    ): ChessMove? = ChessAi.chooseMoveForDemoLevel(
        state = state,
        level = level,
        recentPositionKeys = recentPositionKeys,
        random = random
    )
}

/** Delegates to [StrongChessEngine] backed by [EngineLearning] mistake memory. */
object StrongMoveEngine : MoveEngine {
    override val choice: EngineChoice = EngineChoice.STRONG

    override fun chooseMoveVsComputer(
        state: ChessState,
        difficulty: AiDifficulty,
        recentPositionKeys: Map<String, Int>,
        random: Random
    ): ChessMove? = StrongChessEngine.chooseMoveVsComputer(
        state = state,
        difficulty = difficulty,
        recentPositionKeys = recentPositionKeys,
        random = random
    )

    override fun chooseMoveForDemo(
        state: ChessState,
        level: Int,
        recentPositionKeys: Map<String, Int>,
        random: Random
    ): ChessMove? = StrongChessEngine.chooseMoveForDemo(
        state = state,
        level = level,
        recentPositionKeys = recentPositionKeys,
        random = random
    )
}

/** Discrete Elo stops and helpers for Stockfish rating sliders (1320 to 3190). */
object StockfishRatings {
    const val DEFAULT_RATING: Int = 1320

    val STOPS: List<Int> = listOf(
        1320, 1400, 1500, 1600, 1700, 1800, 1900, 2000, 2100, 2200,
        2300, 2400, 2500, 2600, 2700, 2800, 2900, 3000, 3100, 3190
    )

    val MAX_INDEX: Int get() = STOPS.lastIndex
    val SLIDER_STEPS: Int get() = (STOPS.size - 2).coerceAtLeast(0)

    fun normalize(rating: Int?): Int =
        if (rating != null && rating in STOPS) rating else DEFAULT_RATING

    fun indexFor(rating: Int?): Int =
        STOPS.indexOf(normalize(rating)).coerceAtLeast(0)

    fun ratingForIndex(index: Int): Int =
        STOPS[index.coerceIn(0, STOPS.lastIndex)]
}

/** Delegates to [StockfishEngine] over UCI and falls back transparently to [StrongChessEngine]. */
object StockfishMoveEngine : MoveEngine {
    override val choice: EngineChoice = EngineChoice.STOCKFISH

    override fun chooseMoveVsComputer(
        state: ChessState,
        difficulty: AiDifficulty,
        recentPositionKeys: Map<String, Int>,
        random: Random
    ): ChessMove? = chooseMoveVsComputerWithFallback(
        state = state,
        difficulty = difficulty,
        recentPositionKeys = recentPositionKeys,
        random = random
    ).move

    override fun chooseMoveForDemo(
        state: ChessState,
        level: Int,
        recentPositionKeys: Map<String, Int>,
        random: Random
    ): ChessMove? = chooseMoveForDemoWithFallback(
        state = state,
        level = level,
        recentPositionKeys = recentPositionKeys,
        random = random
    ).move

    fun chooseMoveVsComputerWithFallback(
        state: ChessState,
        difficulty: AiDifficulty,
        recentPositionKeys: Map<String, Int> = emptyMap(),
        random: Random = Random.Default,
        stockfishRating: Int? = null
    ): EngineMoveSelection {
        if (state.status.isGameOver) return EngineMoveSelection(null, false)
        val (options, moveTimeMs) = if (stockfishRating != null) {
            ratingUciConfig(stockfishRating)
        } else {
            vsComputerUciConfig(difficulty)
        }
        val uci = StockfishEngine.chooseUciMove(state.toFen(), options, moveTimeMs)
        val legal = ChessEngine.findLegalMoveForUci(state, uci)
        if (legal != null) {
            return EngineMoveSelection(legal, usedStockfishFallback = false)
        }
        val fallback = StrongChessEngine.chooseMoveVsComputer(
            state = state,
            difficulty = difficulty,
            recentPositionKeys = recentPositionKeys,
            random = random
        )
        return EngineMoveSelection(fallback, usedStockfishFallback = true)
    }

    fun chooseMoveForDemoWithFallback(
        state: ChessState,
        level: Int,
        recentPositionKeys: Map<String, Int> = emptyMap(),
        random: Random = Random.Default,
        stockfishRating: Int? = null
    ): EngineMoveSelection {
        if (state.status.isGameOver) return EngineMoveSelection(null, false)
        val (options, moveTimeMs) = if (stockfishRating != null) {
            ratingUciConfig(stockfishRating)
        } else {
            demoUciConfig(level)
        }
        val uci = StockfishEngine.chooseUciMove(state.toFen(), options, moveTimeMs)
        val legal = ChessEngine.findLegalMoveForUci(state, uci)
        if (legal != null) {
            return EngineMoveSelection(legal, usedStockfishFallback = false)
        }
        val fallback = StrongChessEngine.chooseMoveForDemo(
            state = state,
            level = level,
            recentPositionKeys = recentPositionKeys,
            random = random
        )
        return EngineMoveSelection(fallback, usedStockfishFallback = true)
    }

    internal fun ratingUciConfig(elo: Int): Pair<List<String>, Long> {
        val validElo = StockfishRatings.normalize(elo)
        val moveTimeMs = if (validElo <= 1600) 400L else 800L
        return listOf(
            "setoption name Skill Level value 20",
            "setoption name UCI_LimitStrength value true",
            "setoption name UCI_Elo value $validElo"
        ) to moveTimeMs
    }

    internal fun vsComputerUciConfig(difficulty: AiDifficulty): Pair<List<String>, Long> = when (difficulty) {
        AiDifficulty.EASY -> listOf(
            "setoption name Skill Level value 20",
            "setoption name UCI_LimitStrength value true",
            "setoption name UCI_Elo value 1400"
        ) to 300L
        AiDifficulty.MEDIUM -> listOf(
            "setoption name Skill Level value 20",
            "setoption name UCI_LimitStrength value true",
            "setoption name UCI_Elo value 2000"
        ) to 600L
        AiDifficulty.HARD -> listOf(
            "setoption name UCI_LimitStrength value false",
            "setoption name Skill Level value 20"
        ) to 1000L
    }

    internal fun demoUciConfig(level: Int): Pair<List<String>, Long> {
        val clamped = level.coerceIn(1, 10)
        val skillLevel = (clamped - 1) * 2
        return listOf(
            "setoption name UCI_LimitStrength value false",
            "setoption name Skill Level value $skillLevel"
        ) to 400L
    }
}

/** Delegates to [MaiaEngine] ONNX inference and falls back cleanly to [StrongChessEngine]. */
object MaiaMoveEngine : MoveEngine {
    override val choice: EngineChoice = EngineChoice.MAIA

    override fun chooseMoveVsComputer(
        state: ChessState,
        difficulty: AiDifficulty,
        recentPositionKeys: Map<String, Int>,
        random: Random
    ): ChessMove? = chooseMoveVsComputerWithFallback(
        state = state,
        difficulty = difficulty,
        recentPositionKeys = recentPositionKeys,
        random = random
    ).move

    override fun chooseMoveForDemo(
        state: ChessState,
        level: Int,
        recentPositionKeys: Map<String, Int>,
        random: Random
    ): ChessMove? = chooseMoveForDemoWithFallback(
        state = state,
        level = level,
        recentPositionKeys = recentPositionKeys,
        random = random
    ).move

    fun chooseMoveVsComputerWithFallback(
        state: ChessState,
        difficulty: AiDifficulty,
        recentPositionKeys: Map<String, Int> = emptyMap(),
        random: Random = Random.Default,
        maiaRating: Int? = null
    ): EngineMoveSelection = MaiaEngine.chooseMoveVsComputerWithFallback(
        state = state,
        difficulty = difficulty,
        recentPositionKeys = recentPositionKeys,
        maiaRating = maiaRating
    )

    fun chooseMoveForDemoWithFallback(
        state: ChessState,
        level: Int,
        recentPositionKeys: Map<String, Int> = emptyMap(),
        random: Random = Random.Default,
        maiaRating: Int? = null
    ): EngineMoveSelection = MaiaEngine.chooseMoveForDemoWithFallback(
        state = state,
        level = level,
        recentPositionKeys = recentPositionKeys,
        maiaRating = maiaRating
    )
}

/** Discrete strength levels for Leela Chess Zero based on nodes and time per move. */
object LeelaStrength {
    const val MIN_LEVEL: Int = 1
    const val MAX_LEVEL: Int = 4
    const val DEFAULT_LEVEL: Int = 1
    const val MOVE_TIME_MS: Long = 1000L
    const val SLIDER_STEPS: Int = 2

    fun normalize(level: Int?): Int =
        (level ?: DEFAULT_LEVEL).coerceIn(MIN_LEVEL, MAX_LEVEL)

    fun nodesForLevel(level: Int): Int = when (normalize(level)) {
        1 -> 10
        2 -> 100
        3 -> 1000
        else -> 10000
    }

    fun moveTimeMsForLevel(level: Int): Long = when (normalize(level)) {
        1 -> 1000L
        2 -> 1000L
        3 -> 2000L
        else -> 4000L
    }
}

/** Delegates to [LeelaEngine] over UCI and falls back cleanly to [StrongChessEngine]. */
object LeelaMoveEngine : MoveEngine {
    override val choice: EngineChoice = EngineChoice.LEELA

    override fun chooseMoveVsComputer(
        state: ChessState,
        difficulty: AiDifficulty,
        recentPositionKeys: Map<String, Int>,
        random: Random
    ): ChessMove? = chooseMoveVsComputerWithFallback(
        state = state,
        difficulty = difficulty,
        recentPositionKeys = recentPositionKeys,
        random = random
    ).move

    override fun chooseMoveForDemo(
        state: ChessState,
        level: Int,
        recentPositionKeys: Map<String, Int>,
        random: Random
    ): ChessMove? = chooseMoveForDemoWithFallback(
        state = state,
        level = level,
        recentPositionKeys = recentPositionKeys,
        random = random
    ).move

    fun chooseMoveVsComputerWithFallback(
        state: ChessState,
        difficulty: AiDifficulty,
        recentPositionKeys: Map<String, Int> = emptyMap(),
        random: Random = Random.Default,
        leelaLevel: Int? = null
    ): EngineMoveSelection {
        if (state.status.isGameOver) return EngineMoveSelection(null)
        val resolvedLevel = leelaLevel ?: when (difficulty) {
            AiDifficulty.EASY -> 1
            AiDifficulty.MEDIUM -> 2
            AiDifficulty.HARD -> 4
        }
        val nodes = LeelaStrength.nodesForLevel(resolvedLevel)
        val moveTimeMs = LeelaStrength.moveTimeMsForLevel(resolvedLevel)
        val uci = LeelaEngine.chooseUciMove(state.toFen(), nodes, moveTimeMs)
        val legal = ChessEngine.findLegalMoveForUci(state, uci)
        if (legal != null) {
            return EngineMoveSelection(legal, usedLeelaFallback = false)
        }
        val fallback = StrongChessEngine.chooseMoveVsComputer(
            state = state,
            difficulty = difficulty,
            recentPositionKeys = recentPositionKeys,
            random = random
        )
        return EngineMoveSelection(fallback, usedLeelaFallback = true)
    }

    fun chooseMoveForDemoWithFallback(
        state: ChessState,
        level: Int,
        recentPositionKeys: Map<String, Int> = emptyMap(),
        random: Random = Random.Default,
        leelaLevel: Int? = null
    ): EngineMoveSelection {
        if (state.status.isGameOver) return EngineMoveSelection(null)
        val resolvedLevel = LeelaStrength.normalize(leelaLevel ?: level)
        val nodes = LeelaStrength.nodesForLevel(resolvedLevel)
        val moveTimeMs = LeelaStrength.moveTimeMsForLevel(resolvedLevel)
        val uci = LeelaEngine.chooseUciMove(state.toFen(), nodes, moveTimeMs)
        val legal = ChessEngine.findLegalMoveForUci(state, uci)
        if (legal != null) {
            return EngineMoveSelection(legal, usedLeelaFallback = false)
        }
        val fallback = StrongChessEngine.chooseMoveForDemo(
            state = state,
            level = level,
            recentPositionKeys = recentPositionKeys,
            random = random
        )
        return EngineMoveSelection(fallback, usedLeelaFallback = true)
    }
}

object ChessEngines {
    val all: List<MoveEngine> = listOf(
        ClassicMoveEngine,
        StrongMoveEngine,
        StockfishMoveEngine,
        MaiaMoveEngine,
        LeelaMoveEngine
    )

    fun engineFor(choice: EngineChoice): MoveEngine = when (choice) {
        EngineChoice.CLASSIC -> ClassicMoveEngine
        EngineChoice.STRONG -> StrongMoveEngine
        EngineChoice.STOCKFISH -> StockfishMoveEngine
        EngineChoice.MAIA -> MaiaMoveEngine
        EngineChoice.LEELA -> LeelaMoveEngine
    }
}
