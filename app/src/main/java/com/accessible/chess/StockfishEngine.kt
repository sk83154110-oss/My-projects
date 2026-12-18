package com.accessible.chess

import android.content.Context
import android.os.Build
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.Locale
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

internal interface UciProcessSession {
    val isAlive: Boolean
    fun writeLine(line: String)
    fun readLine(timeoutMs: Long): String?
    fun destroy()
}

/**
 * Long-lived UCI client for the packaged Stockfish native binary.
 * Starts one process for the session from nativeLibraryDir, guards every I/O operation
 * with a lock, enforces a 3-second read timeout, restarts if the process dies, and sends
 * "quit" before destroying on engine switch or app exit.
 */
object StockfishEngine {
    const val DEFAULT_READ_TIMEOUT_MS = 8_000L
    const val DEFAULT_HANDSHAKE_TIMEOUT_MS = 20_000L
    private const val START_ATTEMPTS = 2
    private const val RETRY_DELAY_MS = 250L

    internal enum class StockfishFailure {
        NONE, NO_PATH, FILE_MISSING, START_FAILED, HANDSHAKE_FAILED, MOVE_FAILED
    }

    private val lock = ReentrantLock()
    private val defaultFactory: (String) -> UciProcessSession? = ::defaultSessionFactory

    @Volatile
    private var binaryPath: String? = null

    @Volatile
    private var activeSession: UciProcessSession? = null

    @Volatile
    internal var readTimeoutMs: Long = DEFAULT_READ_TIMEOUT_MS

    @Volatile
    private var handshakeTimeoutMs: Long = DEFAULT_HANDSHAKE_TIMEOUT_MS

    @Volatile
    internal var lastFailure: StockfishFailure = StockfishFailure.NONE
        private set

    @Volatile
    internal var sessionFactory: (String) -> UciProcessSession? = defaultFactory

    fun init(context: Context) {
        binaryPath = context.applicationInfo.nativeLibraryDir + "/libstockfish.so"
    }

    /** Starts the Stockfish process and finishes the UCI handshake if not already running. */
    fun ensureStarted(): Boolean = lock.withLock {
        ensureSessionLocked() != null
    }

    /** Runs one throwaway search so the engine's first real search is not the one that pays for start-up. */
    fun warmUp(): Boolean = lock.withLock {
        val session = ensureSessionLocked() ?: return@withLock false
        try {
            session.writeLine("position startpos")
            session.writeLine("go movetime 1")
            while (true) {
                val line = session.readLine(readTimeoutMs) ?: break
                if (line.trim().startsWith("bestmove ")) return@withLock true
            }
            false
        } catch (_: Throwable) {
            destroySessionLocked()
            false
        }
    }

    /**
     * Sends optional UCI setoption commands, "position fen <fen>", and "go movetime <moveTimeMs>",
     * returning the 4-character (or 5-character promotion) move string, or null on failure/timeout.
     * Retries once with a fresh session if the move read fails, dies, or returns an unparseable move.
     */
    fun chooseUciMove(
        fen: String,
        optionLines: List<String>,
        moveTimeMs: Long
    ): String? = lock.withLock {
        lastFailure = StockfishFailure.NONE
        for (attempt in 0 until 2) {
            val session = ensureSessionLocked() ?: return@withLock null
            var moveResult: String? = null
            try {
                for (option in optionLines) {
                    session.writeLine(option)
                }
                session.writeLine("position fen $fen")
                session.writeLine("go movetime $moveTimeMs")

                while (true) {
                    val line = session.readLine(readTimeoutMs) ?: break
                    val trimmed = line.trim()
                    if (trimmed.startsWith("bestmove ")) {
                        moveResult = parseBestMove(trimmed)
                        break
                    }
                }
            } catch (_: Throwable) {
                moveResult = null
            }

            if (moveResult != null) {
                return@withLock moveResult
            }
            destroySessionLocked()
            if (attempt == 1) {
                lastFailure = StockfishFailure.MOVE_FAILED
            }
        }
        null
    }

    /** Sends "quit" and destroys the active Stockfish process if running. */
    fun shutdown() {
        if (lock.tryLock()) {
            try {
                shutdownLocked()
            } finally {
                lock.unlock()
            }
        } else {
            Thread({
                lock.withLock {
                    shutdownLocked()
                }
            }, "stockfish-shutdown").apply {
                isDaemon = true
                start()
            }
        }
    }

    internal fun isSessionActive(): Boolean = lock.withLock {
        activeSession?.isAlive == true
    }

    internal fun resetForTest(
        testBinaryPath: String? = null,
        timeoutMs: Long = DEFAULT_READ_TIMEOUT_MS,
        handshakeTimeoutMs: Long = timeoutMs,
        factory: (String) -> UciProcessSession? = defaultFactory
    ) {
        lock.withLock {
            shutdownLocked()
            binaryPath = testBinaryPath
            readTimeoutMs = timeoutMs
            this.handshakeTimeoutMs = handshakeTimeoutMs
            sessionFactory = factory
            lastFailure = StockfishFailure.NONE
        }
    }

    internal fun parseBestMove(bestMoveLine: String): String? {
        val rest = bestMoveLine.trim().removePrefix("bestmove ").trim()
        val token = rest.substringBefore(' ').trim().lowercase(Locale.ROOT)
        if (token.length < 4 || token == "(none)" || token == "0000") return null
        val hasPromo = token.length >= 5 && token[4] in charArrayOf('q', 'r', 'b', 'n')
        return if (hasPromo) token.substring(0, 5) else token.substring(0, 4)
    }

    private fun ensureSessionLocked(): UciProcessSession? {
        val current = activeSession
        if (current != null && current.isAlive) {
            return current
        }
        destroySessionLocked()
        return startSessionLocked()
    }

    private fun startSessionLocked(): UciProcessSession? {
        val path = binaryPath?.takeIf { it.isNotBlank() } ?: run {
            lastFailure = StockfishFailure.NO_PATH
            return null
        }
        if (sessionFactory === defaultFactory && !File(path).exists()) {
            lastFailure = StockfishFailure.FILE_MISSING
            return null
        }

        var attemptFailure = StockfishFailure.START_FAILED
        for (attempt in 0 until START_ATTEMPTS) {
            val session = try {
                sessionFactory(path)
            } catch (_: Throwable) {
                null
            }
            if (session == null) {
                attemptFailure = StockfishFailure.START_FAILED
                if (attempt < START_ATTEMPTS - 1) {
                    try {
                        Thread.sleep(RETRY_DELAY_MS)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        break
                    }
                }
                continue
            }

            try {
                session.writeLine("uci")
                var gotUciOk = false
                while (true) {
                    val line = session.readLine(handshakeTimeoutMs) ?: break
                    if (line.trim() == "uciok") {
                        gotUciOk = true
                        break
                    }
                }
                if (!gotUciOk) {
                    attemptFailure = StockfishFailure.HANDSHAKE_FAILED
                    try {
                        session.destroy()
                    } catch (_: Throwable) {
                    }
                } else {
                    session.writeLine("setoption name Threads value 1")
                    session.writeLine("setoption name Hash value 32")
                    session.writeLine("setoption name Move Overhead value 300")
                    session.writeLine("isready")

                    var gotReadyOk = false
                    while (true) {
                        val line = session.readLine(handshakeTimeoutMs) ?: break
                        if (line.trim() == "readyok") {
                            gotReadyOk = true
                            break
                        }
                    }
                    if (!gotReadyOk) {
                        attemptFailure = StockfishFailure.HANDSHAKE_FAILED
                        try {
                            session.destroy()
                        } catch (_: Throwable) {
                        }
                    } else {
                        activeSession = session
                        return session
                    }
                }
            } catch (_: Throwable) {
                attemptFailure = StockfishFailure.HANDSHAKE_FAILED
                try {
                    session.destroy()
                } catch (_: Throwable) {
                }
            }

            if (attempt < START_ATTEMPTS - 1) {
                try {
                    Thread.sleep(RETRY_DELAY_MS)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
            }
        }
        lastFailure = attemptFailure
        return null
    }

    private fun shutdownLocked() {
        val session = activeSession ?: return
        activeSession = null
        try {
            if (session.isAlive) {
                session.writeLine("quit")
            }
        } catch (_: Throwable) {
        }
        try {
            session.destroy()
        } catch (_: Throwable) {
        }
    }

    private fun destroySessionLocked() {
        val session = activeSession ?: return
        activeSession = null
        try {
            session.destroy()
        } catch (_: Throwable) {
        }
    }

    private fun defaultSessionFactory(path: String): UciProcessSession? {
        if (path.isBlank()) return null
        val binary = File(path)
        if (!binary.exists()) return null
        return SystemUciProcessSession(path)
    }

    private class SystemUciProcessSession(binaryPath: String) : UciProcessSession {
        private val process: Process = ProcessBuilder(binaryPath)
            .redirectErrorStream(true)
            .start()
        private val writer: BufferedWriter =
            BufferedWriter(OutputStreamWriter(process.outputStream, Charsets.UTF_8))
        private val lines = LinkedBlockingQueue<ReadSignal>()

        @Volatile
        private var eofReached = false

        private val readerThread: Thread

        private sealed interface ReadSignal {
            data class Line(val text: String) : ReadSignal
            data object Eof : ReadSignal
        }

        init {
            readerThread = Thread({
                try {
                    BufferedReader(InputStreamReader(process.inputStream, Charsets.UTF_8)).use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            lines.offer(ReadSignal.Line(line))
                        }
                    }
                } catch (_: Throwable) {
                } finally {
                    eofReached = true
                    lines.offer(ReadSignal.Eof)
                }
            }, "stockfish-uci-reader").apply {
                isDaemon = true
                start()
            }
        }

        override val isAlive: Boolean
            get() = !eofReached && isProcessAliveCompat(process)

        override fun writeLine(line: String) {
            writer.write(line)
            writer.newLine()
            writer.flush()
        }

        override fun readLine(timeoutMs: Long): String? {
            val signal = try {
                lines.poll(timeoutMs, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                null
            }
            return when (signal) {
                is ReadSignal.Line -> signal.text
                ReadSignal.Eof, null -> null
            }
        }

        override fun destroy() {
            eofReached = true
            try {
                writer.close()
            } catch (_: Throwable) {
            }
            try {
                process.destroy()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && process.isAlive) {
                    process.destroyForcibly()
                }
            } catch (_: Throwable) {
            }
            readerThread.interrupt()
        }

        private fun isProcessAliveCompat(proc: Process): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                proc.isAlive
            } else {
                try {
                    proc.exitValue()
                    false
                } catch (_: IllegalThreadStateException) {
                    true
                }
            }
        }
    }
}
