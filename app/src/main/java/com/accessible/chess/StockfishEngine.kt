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
    const val DEFAULT_READ_TIMEOUT_MS = 3_000L

    private val lock = ReentrantLock()

    @Volatile
    private var binaryPath: String? = null

    @Volatile
    private var activeSession: UciProcessSession? = null

    @Volatile
    internal var readTimeoutMs: Long = DEFAULT_READ_TIMEOUT_MS

    @Volatile
    internal var sessionFactory: (String) -> UciProcessSession? = ::defaultSessionFactory

    fun init(context: Context) {
        binaryPath = context.applicationInfo.nativeLibraryDir + "/libstockfish.so"
    }

    /** Starts the Stockfish process and finishes the UCI handshake if not already running. */
    fun ensureStarted(): Boolean = lock.withLock {
        ensureSessionLocked() != null
    }

    /**
     * Sends optional UCI setoption commands, "position fen <fen>", and "go movetime <moveTimeMs>",
     * returning the 4-character (or 5-character promotion) move string, or null on failure/timeout.
     */
    fun chooseUciMove(
        fen: String,
        optionLines: List<String>,
        moveTimeMs: Long
    ): String? = lock.withLock {
        val session = ensureSessionLocked() ?: return@withLock null
        try {
            for (option in optionLines) {
                session.writeLine(option)
            }
            session.writeLine("position fen $fen")
            session.writeLine("go movetime $moveTimeMs")

            while (true) {
                val line = session.readLine(readTimeoutMs)
                if (line == null) {
                    destroySessionLocked()
                    return@withLock null
                }
                val trimmed = line.trim()
                if (trimmed.startsWith("bestmove ")) {
                    return@withLock parseBestMove(trimmed)
                }
            }
        } catch (_: Throwable) {
            destroySessionLocked()
            return@withLock null
        }
        @Suppress("UNREACHABLE_CODE")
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
        factory: (String) -> UciProcessSession? = ::defaultSessionFactory
    ) {
        lock.withLock {
            shutdownLocked()
            binaryPath = testBinaryPath
            readTimeoutMs = timeoutMs
            sessionFactory = factory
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
        val path = binaryPath?.takeIf { it.isNotBlank() } ?: return null
        val session = try {
            sessionFactory(path)
        } catch (_: Throwable) {
            null
        } ?: return null

        try {
            session.writeLine("uci")
            var gotUciOk = false
            while (true) {
                val line = session.readLine(readTimeoutMs) ?: break
                if (line.trim() == "uciok") {
                    gotUciOk = true
                    break
                }
            }
            if (!gotUciOk) {
                try {
                    session.destroy()
                } catch (_: Throwable) {
                }
                return null
            }

            session.writeLine("setoption name Threads value 1")
            session.writeLine("setoption name Hash value 32")
            session.writeLine("setoption name Move Overhead value 300")
            session.writeLine("isready")

            var gotReadyOk = false
            while (true) {
                val line = session.readLine(readTimeoutMs) ?: break
                if (line.trim() == "readyok") {
                    gotReadyOk = true
                    break
                }
            }
            if (!gotReadyOk) {
                try {
                    session.destroy()
                } catch (_: Throwable) {
                }
                return null
            }

            activeSession = session
            return session
        } catch (_: Throwable) {
            try {
                session.destroy()
            } catch (_: Throwable) {
            }
            return null
        }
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
