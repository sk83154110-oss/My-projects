package com.accessible.chess

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import java.io.File
import java.nio.FloatBuffer
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

internal interface MaiaSession {
    fun moveLogits(tokens: FloatArray, eloSelf: Float, eloOppo: Float): FloatArray?
    fun close()
}

/**
 * ONNX Runtime inference engine for downloaded Maia 3 models.
 * Lazily loads a single cached [OrtSession] for the active [MaiaModel], encodes positions into
 * [1, 64, 12] tokens + [1] elo tensors, decodes [1, 4352] policy logits, and falls back cleanly
 * to [StrongChessEngine] on any missing library, missing/corrupt model, OOM, or 10s timeout.
 */
object MaiaEngine {
    const val DEFAULT_INFERENCE_TIMEOUT_MS = 10_000L
    internal const val NUM_SQUARES = 64
    internal const val NUM_CHANNELS = 12
    internal const val NUM_TOKENS = NUM_SQUARES * NUM_CHANNELS
    internal const val NUM_MOVE_LOGITS = 4352

    private val lock = ReentrantLock()
    private val workerExecutor = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "maia-onnx-worker").apply { isDaemon = true }
    }

    @Volatile
    private var modelDir: File? = null

    @Volatile
    private var activeModel: MaiaModel? = null

    @Volatile
    private var loadedModel: MaiaModel? = null

    @Volatile
    private var activeSession: MaiaSession? = null

    @Volatile
    internal var inferenceTimeoutMs: Long = DEFAULT_INFERENCE_TIMEOUT_MS

    @Volatile
    internal var sessionFactory: (File, MaiaModel) -> MaiaSession? = ::defaultSessionFactory

    fun init(context: Context) {
        modelDir = File(context.filesDir, "maia")
    }

    fun setActiveModel(model: MaiaModel?) {
        activeModel = model
        if (lock.tryLock()) {
            try {
                closeSessionLocked()
            } finally {
                lock.unlock()
            }
        } else {
            Thread({
                lock.withLock {
                    if (loadedModel != activeModel) {
                        closeSessionLocked()
                    }
                }
            }, "maia-model-switch").apply {
                isDaemon = true
                start()
            }
        }
    }

    /** Loads the active model session lazily if configured; returns false if unavailable. */
    fun ensureLoaded(): Boolean {
        val model = activeModel ?: return false
        if (modelDir == null && sessionFactory === ::defaultSessionFactory) return false
        val future = try {
            workerExecutor.submit<Boolean> {
                lock.withLock {
                    ensureSessionLocked(model) != null
                }
            }
        } catch (_: Throwable) {
            return false
        }
        return try {
            future.get(inferenceTimeoutMs, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            future.cancel(true)
            invalidateSessionAsync()
            false
        } catch (_: Throwable) {
            false
        }
    }

    fun shutdown() {
        if (lock.tryLock()) {
            try {
                closeSessionLocked()
            } finally {
                lock.unlock()
            }
        } else {
            Thread({
                lock.withLock {
                    closeSessionLocked()
                }
            }, "maia-shutdown").apply {
                isDaemon = true
                start()
            }
        }
    }

    internal fun resetForTest(
        testModelDir: File? = null,
        activeModel: MaiaModel? = null,
        timeoutMs: Long = DEFAULT_INFERENCE_TIMEOUT_MS,
        factory: (File, MaiaModel) -> MaiaSession? = ::defaultSessionFactory
    ) {
        lock.withLock {
            closeSessionLocked()
            modelDir = testModelDir
            this.activeModel = activeModel
            inferenceTimeoutMs = timeoutMs
            sessionFactory = factory
        }
    }

    fun chooseMoveVsComputerWithFallback(
        state: ChessState,
        difficulty: AiDifficulty,
        recentPositionKeys: Map<String, Int> = emptyMap(),
        maiaRating: Int? = null
    ): EngineMoveSelection {
        if (state.status.isGameOver) return EngineMoveSelection(null, false)
        val maiaMove = tryChooseMaiaMove(state, maiaRating)
        if (maiaMove != null) {
            return EngineMoveSelection(
                move = maiaMove,
                usedStockfishFallback = false,
                usedMaiaFallback = false
            )
        }
        val fallback = StrongChessEngine.chooseMoveVsComputer(
            state = state,
            difficulty = difficulty,
            recentPositionKeys = recentPositionKeys
        )
        return EngineMoveSelection(
            move = fallback,
            usedStockfishFallback = false,
            usedMaiaFallback = true
        )
    }

    fun chooseMoveForDemoWithFallback(
        state: ChessState,
        level: Int,
        recentPositionKeys: Map<String, Int> = emptyMap(),
        maiaRating: Int? = null
    ): EngineMoveSelection {
        if (state.status.isGameOver) return EngineMoveSelection(null, false)
        val maiaMove = tryChooseMaiaMove(state, maiaRating)
        if (maiaMove != null) {
            return EngineMoveSelection(
                move = maiaMove,
                usedStockfishFallback = false,
                usedMaiaFallback = false
            )
        }
        val fallback = StrongChessEngine.chooseMoveForDemo(
            state = state,
            level = level,
            recentPositionKeys = recentPositionKeys
        )
        return EngineMoveSelection(
            move = fallback,
            usedStockfishFallback = false,
            usedMaiaFallback = true
        )
    }

    private fun tryChooseMaiaMove(state: ChessState, maiaRating: Int?): ChessMove? {
        return try {
            val model = activeModel ?: return null
            if (modelDir == null && sessionFactory === ::defaultSessionFactory) return null
            val legalMoves = ChessEngine.allLegalMoves(state)
            if (legalMoves.isEmpty()) return null

            val tokens = encodeBoardTokens(state)
            val elo = MaiaRatings.normalize(maiaRating).toFloat()
            val logits = runTimedInference(model, tokens, elo, elo) ?: return null
            if (logits.size < NUM_MOVE_LOGITS) return null
            selectBestLegalMove(legalMoves, state.turn, logits)
        } catch (_: Throwable) {
            null
        }
    }

    private fun runTimedInference(
        model: MaiaModel,
        tokens: FloatArray,
        eloSelf: Float,
        eloOppo: Float
    ): FloatArray? {
        val future = try {
            workerExecutor.submit<FloatArray?> {
                lock.withLock {
                    val session = ensureSessionLocked(model) ?: return@withLock null
                    try {
                        session.moveLogits(tokens, eloSelf, eloOppo)
                    } catch (_: Throwable) {
                        closeSessionLocked()
                        null
                    }
                }
            }
        } catch (_: Throwable) {
            return null
        }

        return try {
            future.get(inferenceTimeoutMs, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            future.cancel(true)
            invalidateSessionAsync()
            null
        } catch (_: Throwable) {
            null
        }
    }

    private fun invalidateSessionAsync() {
        if (lock.tryLock()) {
            try {
                closeSessionLocked()
            } finally {
                lock.unlock()
            }
        } else {
            val stale = activeSession
            activeSession = null
            loadedModel = null
            Thread({
                lock.withLock {
                    closeSessionLocked()
                    try {
                        stale?.close()
                    } catch (_: Throwable) {
                    }
                }
            }, "maia-timeout-close").apply {
                isDaemon = true
                start()
            }
        }
    }

    private fun ensureSessionLocked(model: MaiaModel): MaiaSession? {
        if (activeModel != model) return null
        val current = activeSession
        if (current != null && loadedModel == model) {
            return current
        }
        closeSessionLocked()
        val baseDir = modelDir ?: File("maia")
        val modelFile = File(baseDir, model.fileName)
        val created = try {
            sessionFactory(modelFile, model)
        } catch (_: Throwable) {
            null
        } ?: return null

        if (activeModel != model) {
            try {
                created.close()
            } catch (_: Throwable) {
            }
            return null
        }
        activeSession = created
        loadedModel = model
        return created
    }

    private fun closeSessionLocked() {
        val session = activeSession
        activeSession = null
        loadedModel = null
        if (session != null) {
            try {
                session.close()
            } catch (_: Throwable) {
            }
        }
    }

    internal fun encodeBoardTokens(state: ChessState): FloatArray {
        val tokens = FloatArray(NUM_TOKENS)
        val flipForBlack = state.turn == PieceColor.BLACK
        for (sqIndex in 0 until NUM_SQUARES) {
            val piece = state.board[sqIndex] ?: continue
            val tokenSquare = if (flipForBlack) sqIndex xor 56 else sqIndex
            val typeChannel = pieceTypeChannel(piece.type)
            val channel = if (piece.color == PieceColor.WHITE) typeChannel else typeChannel + 6
            tokens[tokenSquare * NUM_CHANNELS + channel] = 1f
        }
        return tokens
    }

    internal fun pieceTypeChannel(type: PieceType): Int = when (type) {
        PieceType.PAWN -> 0
        PieceType.KNIGHT -> 1
        PieceType.BISHOP -> 2
        PieceType.ROOK -> 3
        PieceType.QUEEN -> 4
        PieceType.KING -> 5
    }

    internal fun movePolicyIndex(move: ChessMove, turn: PieceColor): Int {
        val promotion = move.promotion
        if (promotion == null) {
            val fromSquare = if (turn == PieceColor.WHITE) move.from.index else move.from.index xor 56
            val toSquare = if (turn == PieceColor.WHITE) move.to.index else move.to.index xor 56
            return fromSquare * 64 + toSquare
        }
        val pieceIndex = when (promotion) {
            PieceType.QUEEN -> 0
            PieceType.ROOK -> 1
            PieceType.BISHOP -> 2
            PieceType.KNIGHT -> 3
            else -> return -1
        }
        return 4096 + (move.from.file * 8 + move.to.file) * 4 + pieceIndex
    }

    internal fun selectBestLegalMove(
        legalMoves: List<ChessMove>,
        turn: PieceColor,
        logits: FloatArray
    ): ChessMove? {
        var bestMove: ChessMove? = null
        var bestLogit = Float.NEGATIVE_INFINITY
        for (move in legalMoves) {
            val index = movePolicyIndex(move, turn)
            if (index !in logits.indices) continue
            val logit = logits[index]
            if (logit.isNaN()) continue
            if (bestMove == null || logit > bestLogit) {
                bestLogit = logit
                bestMove = move
            }
        }
        return bestMove
    }

    private fun defaultSessionFactory(modelFile: File, model: MaiaModel): MaiaSession? {
        if (!modelFile.isFile || modelFile.length() != model.byteSize) return null
        try {
            android.system.Os.setenv("ORT_DISABLE_TELEMETRY", "1", true)
        } catch (_: Throwable) {
        }
        val env = OrtEnvironment.getEnvironment()
        var options: OrtSession.SessionOptions? = null
        return try {
            options = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(2)
                setInterOpNumThreads(1)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            }
            val session = env.createSession(modelFile.absolutePath, options)
            RealMaiaSession(env, session)
        } finally {
            try {
                options?.close()
            } catch (_: Throwable) {
            }
        }
    }

    private class RealMaiaSession(
        private val env: OrtEnvironment,
        private val session: OrtSession
    ) : MaiaSession {
        override fun moveLogits(tokens: FloatArray, eloSelf: Float, eloOppo: Float): FloatArray? {
            var tokensTensor: OnnxTensor? = null
            var eloSelfTensor: OnnxTensor? = null
            var eloOppoTensor: OnnxTensor? = null
            return try {
                tokensTensor = OnnxTensor.createTensor(
                    env,
                    FloatBuffer.wrap(tokens),
                    longArrayOf(1L, 64L, 12L)
                )
                eloSelfTensor = OnnxTensor.createTensor(
                    env,
                    FloatBuffer.wrap(floatArrayOf(eloSelf)),
                    longArrayOf(1L)
                )
                eloOppoTensor = OnnxTensor.createTensor(
                    env,
                    FloatBuffer.wrap(floatArrayOf(eloOppo)),
                    longArrayOf(1L)
                )
                val inputs = mapOf(
                    "tokens" to tokensTensor,
                    "elo_self" to eloSelfTensor,
                    "elo_oppo" to eloOppoTensor
                )
                session.run(inputs).use { results ->
                    val outputOpt = results.get("logits_move")
                    if (!outputOpt.isPresent) return null
                    val tensor = outputOpt.get() as? OnnxTensor ?: return null
                    val buffer = tensor.floatBuffer
                    if (buffer.remaining() < NUM_MOVE_LOGITS) return null
                    FloatArray(NUM_MOVE_LOGITS).also { buffer.get(it) }
                }
            } finally {
                try {
                    eloOppoTensor?.close()
                } catch (_: Throwable) {
                }
                try {
                    eloSelfTensor?.close()
                } catch (_: Throwable) {
                }
                try {
                    tokensTensor?.close()
                } catch (_: Throwable) {
                }
            }
        }

        override fun close() {
            try {
                session.close()
            } catch (_: Throwable) {
            }
        }
    }
}
