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
    );

    companion object {
        fun fromId(id: String?): EngineChoice {
            val normalized = id?.trim()?.lowercase(Locale.ROOT)
            return entries.firstOrNull { it.id == normalized } ?: CLASSIC
        }
    }
}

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

object ChessEngines {
    val all: List<MoveEngine> = listOf(ClassicMoveEngine, StrongMoveEngine)

    fun engineFor(choice: EngineChoice): MoveEngine = when (choice) {
        EngineChoice.CLASSIC -> ClassicMoveEngine
        EngineChoice.STRONG -> StrongMoveEngine
    }
}
