package com.accessible.chess

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import kotlin.math.ceil
import kotlin.math.min

/**
 * Pure heuristic mistake memory backed by persistent blunder patterns.
 * Records positions where a side dropped at least 150 centipawns and steers future
 * searches away from repeating those mistakes without any decay or reset.
 */
object EngineLearning {

    private const val PREFS_NAME = "accessible_chess_engine_learning"
    private const val KEY_BLUNDER_PATTERNS = "blunder_patterns"
    private const val BLUNDER_THRESHOLD_CP = 150
    private const val ROLLING_WINDOW_SIZE = 10
    private const val MAX_STORED_PATTERNS = 2000

    private data class PatternEntry(
        val key: String,
        val resultingKey: String,
        var count: Double,
        var timestamp: Long
    )

    private val lock = Any()
    private val persistExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "chess-learning-save").apply { isDaemon = true }
    }
    private var prefs: SharedPreferences? = null
    private val patterns = LinkedHashMap<String, PatternEntry>()
    private val maxCountByResultingKey = HashMap<String, Double>()
    private val rollingWindow = ArrayDeque<String>(ROLLING_WINDOW_SIZE)
    private val opponentBlunderBoost = mutableMapOf(
        PieceColor.WHITE to false,
        PieceColor.BLACK to false
    )

    fun init(context: Context) {
        try {
            persistExecutor.submit {}.get()
        } catch (_: Throwable) {
        }
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        synchronized(lock) {
            prefs = sp
            patterns.clear()
            maxCountByResultingKey.clear()

            val raw = sp.getString(KEY_BLUNDER_PATTERNS, null)
            if (!raw.isNullOrBlank()) {
                try {
                    val arr = JSONArray(raw)
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val k = obj.optString("k").takeIf { it.isNotBlank() } ?: continue
                        val r = obj.optString("r").takeIf { it.isNotBlank() } ?: continue
                        val c = obj.optDouble("c", 1.0)
                        val t = obj.optLong("t", 0L)
                        val existing = patterns[k]
                        if (existing == null || t >= existing.timestamp) {
                            patterns[k] = PatternEntry(key = k, resultingKey = r, count = c, timestamp = t)
                        }
                    }
                } catch (_: Throwable) {
                }
            }
            enforceCapAndRebuildIndexLocked()
        }
    }

    fun beginNewGame() {
        synchronized(lock) {
            rollingWindow.clear()
            opponentBlunderBoost[PieceColor.WHITE] = false
            opponentBlunderBoost[PieceColor.BLACK] = false
        }
    }

    fun recordMove(before: ChessState, move: ChessMove, after: ChessState) {
        val moverSign = if (before.turn == PieceColor.WHITE) 1 else -1
        val scoreBefore = StrongChessEngine.evaluateStatic(before) * moverSign
        val scoreAfter = StrongChessEngine.evaluateStatic(after) * moverSign
        val loss = scoreBefore - scoreAfter
        val blundered = loss >= BLUNDER_THRESHOLD_CP
        val mKey = moveKey(move)

        synchronized(lock) {
            while (rollingWindow.size >= ROLLING_WINDOW_SIZE) {
                rollingWindow.removeFirst()
            }
            rollingWindow.addLast(mKey)

            val opponent = before.turn.opposite()
            opponentBlunderBoost[opponent] = blundered

            if (blundered) {
                val patternKey = "${before.positionKey()}|$mKey"
                val resultingKey = after.positionKey()
                val now = System.currentTimeMillis()
                val existing = patterns[patternKey]
                if (existing != null) {
                    existing.count += 1.0
                    existing.timestamp = now
                    val prevMax = maxCountByResultingKey[resultingKey] ?: 0.0
                    if (existing.count > prevMax) {
                        maxCountByResultingKey[resultingKey] = existing.count
                    }
                } else {
                    val created = PatternEntry(
                        key = patternKey,
                        resultingKey = resultingKey,
                        count = 1.0,
                        timestamp = now
                    )
                    patterns[patternKey] = created
                    val prevMax = maxCountByResultingKey[resultingKey] ?: 0.0
                    if (created.count > prevMax) {
                        maxCountByResultingKey[resultingKey] = created.count
                    }
                }
                enforceCapAndRebuildIndexLocked()
                persistLocked()
            }
        }
    }

    fun penaltyFor(before: ChessState, move: ChessMove): Int {
        val mKey = moveKey(move)
        val exactKey = "${before.positionKey()}|$mKey"
        val resultingKey = ChessEngine.applyMove(before, move).positionKey()

        synchronized(lock) {
            var penalty = 0
            val exactEntry = patterns[exactKey]
            if (exactEntry != null) {
                val steps = min(5, ceil(exactEntry.count).toInt().coerceAtLeast(1))
                penalty += steps * 25
            }
            val resultingCount = maxCountByResultingKey[resultingKey]
            if (resultingCount != null && resultingCount > 0.0) {
                val steps = min(5, ceil(resultingCount).toInt().coerceAtLeast(1))
                penalty += steps * 15
            }
            if (mKey in rollingWindow) {
                penalty += 400
            }
            return penalty
        }
    }

    fun consumeOpponentBlunderBoost(color: PieceColor): Boolean {
        synchronized(lock) {
            val active = opponentBlunderBoost[color] == true
            opponentBlunderBoost[color] = false
            return active
        }
    }

    internal fun storedPatternCount(): Int = synchronized(lock) { patterns.size }

    internal fun currentRollingWindow(): List<String> = synchronized(lock) { rollingWindow.toList() }

    internal fun moveKey(move: ChessMove): String {
        val promo = when (move.promotion) {
            PieceType.QUEEN -> "q"
            PieceType.ROOK -> "r"
            PieceType.BISHOP -> "b"
            PieceType.KNIGHT -> "n"
            null, PieceType.KING, PieceType.PAWN -> ""
        }
        return "${move.from.toAlgebraic()}${move.to.toAlgebraic()}$promo"
    }

    private fun enforceCapAndRebuildIndexLocked() {
        if (patterns.size > MAX_STORED_PATTERNS) {
            val sortedOldestFirst = patterns.values.sortedBy { it.timestamp }
            val excess = patterns.size - MAX_STORED_PATTERNS
            for (i in 0 until excess) {
                patterns.remove(sortedOldestFirst[i].key)
            }
        }
        maxCountByResultingKey.clear()
        for (entry in patterns.values) {
            val prev = maxCountByResultingKey[entry.resultingKey] ?: 0.0
            if (entry.count > prev) {
                maxCountByResultingKey[entry.resultingKey] = entry.count
            }
        }
    }

    private fun persistLocked() {
        val sp = prefs ?: return
        val snapshot = patterns.values.map { it.copy() }
        persistExecutor.execute {
            val arr = JSONArray()
            for (entry in snapshot) {
                arr.put(
                    JSONObject().apply {
                        put("k", entry.key)
                        put("r", entry.resultingKey)
                        put("c", entry.count)
                        put("t", entry.timestamp)
                    }
                )
            }
            sp.edit().putString(KEY_BLUNDER_PATTERNS, arr.toString()).apply()
        }
    }
}
