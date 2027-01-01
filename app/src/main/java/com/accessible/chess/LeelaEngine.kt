package com.accessible.chess

import android.content.Context
import android.os.Build
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Long-lived UCI client for the packaged Leela Chess Zero (lc0) binary.
 * On first use, extracts assets/lc0-arm64 into app filesDir/lc0/lc0-arm64, marks it executable,
 * starts it as a process, configures WeightsFile to the downloaded network, and drives it over UCI
 * with node- and time-limited searches.
 */
object LeelaEngine {
    const val ASSET_NAME = "lc0-arm64"
    const val DEFAULT_READ_TIMEOUT_MS = 10_000L
    const val DEFAULT_HANDSHAKE_TIMEOUT_MS = 25_000L
    private const val START_ATTEMPTS = 2
    private const val RETRY_DELAY_MS = 250L

    internal enum class LeelaFailure {
        NONE,
        NO_CONTEXT,
        ASSET_MISSING,
        NETWORK_MISSING,
        START_FAILED,
        HANDSHAKE_FAILED,
        MOVE_FAILED
    }

    private val lock = ReentrantLock()
    private val defaultFactory: (String, String) -> UciProcessSession? = ::defaultSessionFactory

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var binaryFile: File? = null

    @Volatile
    private var networkFile: File? = null

    @Volatile
    private var activeSession: UciProcessSession? = null

    @Volatile
    private var configuredNetworkPath: String? = null

    @Volatile
    internal var readTimeoutMs: Long = DEFAULT_READ_TIMEOUT_MS

    @Volatile
    private var handshakeTimeoutMs: Long = DEFAULT_HANDSHAKE_TIMEOUT_MS

    @Volatile
    internal var lastFailure: LeelaFailure = LeelaFailure.NONE
        private set

    @Volatile
    internal var sessionFactory: (String, String) -> UciProcessSession? = defaultFactory

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        binaryFile = File(File(app.filesDir, "lc0"), ASSET_NAME)
        networkFile = File(File(app.filesDir, "leela"), LeelaNetworkStore.NETWORK_FILE_NAME)
    }

    /** Copies assets/lc0-arm64 to filesDir/lc0/lc0-arm64 if missing and ensures it is executable. */
    fun ensureBinaryExtracted(): File? = lock.withLock {
        ensureBinaryExtractedLocked()
    }

    /** Returns true when the downloaded network file is present and non-empty. */
    fun isNetworkInstalled(): Boolean {
        val file = networkFile ?: return false
        return file.exists() && file.isFile && file.length() > 0L
    }

    /** Starts lc0 and completes the UCI handshake with the downloaded network if ready. */
    fun ensureStarted(): Boolean = lock.withLock {
        ensureSessionLocked() != null
    }

    /**
     * Runs a UCI search with "position fen <fen>" and "go nodes <nodes> movetime <moveTimeMs>",
     * returning a 4-character (or 5-character promotion) move string, or null on failure/timeout.
     */
    fun chooseUciMove(
        fen: String,
        nodes: Int,
        moveTimeMs: Long = LeelaStrength.MOVE_TIME_MS
    ): String? = lock.withLock {
        lastFailure = LeelaFailure.NONE
        val clampedNodes = nodes.coerceAtLeast(1)
        val clampedTimeMs = moveTimeMs.coerceAtLeast(1L)
        for (attempt in 0 until 2) {
            val session = ensureSessionLocked() ?: return@withLock null
            var moveResult: String? = null
            try {
                session.writeLine("position fen $fen")
                session.writeLine("go nodes $clampedNodes movetime $clampedTimeMs")

                while (true) {
                    val line = session.readLine(readTimeoutMs) ?: break
                    val trimmed = line.trim()
                    if (trimmed.startsWith("bestmove ")) {
                        moveResult = StockfishEngine.parseBestMove(trimmed)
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
                lastFailure = LeelaFailure.MOVE_FAILED
            }
        }
        null
    }

    /** Sends "quit" and destroys the active lc0 process if running. */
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
            }, "leela-shutdown").apply {
                isDaemon = true
                start()
            }
        }
    }

    internal fun isSessionActive(): Boolean = lock.withLock {
        activeSession?.isAlive == true
    }

    internal fun copyAssetToExecutableFile(
        inputProvider: () -> InputStream,
        destination: File
    ): File? {
        return try {
            destination.parentFile?.mkdirs()
            if (!destination.exists() || destination.length() <= 0L) {
                val part = File(destination.parentFile, "${destination.name}.part")
                part.delete()
                inputProvider().use { input ->
                    FileOutputStream(part).use { output ->
                        input.copyTo(output, bufferSize = 32 * 1024)
                    }
                }
                if (part.length() <= 0L) {
                    part.delete()
                    return null
                }
                if (destination.exists() && !destination.delete()) {
                    part.delete()
                    return null
                }
                if (!part.renameTo(destination)) {
                    part.delete()
                    return null
                }
            }
            destination.setExecutable(true, false)
            destination
        } catch (_: Throwable) {
            null
        }
    }

    internal fun resetForTest(
        testBinaryFile: File? = null,
        testNetworkFile: File? = null,
        timeoutMs: Long = DEFAULT_READ_TIMEOUT_MS,
        handshakeTimeoutMs: Long = timeoutMs,
        factory: (String, String) -> UciProcessSession? = defaultFactory
    ) {
        lock.withLock {
            shutdownLocked()
            appContext = null
            binaryFile = testBinaryFile
            networkFile = testNetworkFile
            readTimeoutMs = timeoutMs
            this.handshakeTimeoutMs = handshakeTimeoutMs
            sessionFactory = factory
            lastFailure = LeelaFailure.NONE
        }
    }

    private fun ensureBinaryExtractedLocked(): File? {
        val target = binaryFile ?: run {
            lastFailure = LeelaFailure.NO_CONTEXT
            return null
        }
        if (target.exists() && target.isFile && target.length() > 0L) {
            target.setExecutable(true, false)
            return target
        }
        if (sessionFactory !== defaultFactory) {
            return target
        }
        val context = appContext ?: run {
            lastFailure = LeelaFailure.NO_CONTEXT
            return null
        }
        val extracted = copyAssetToExecutableFile(
            inputProvider = { context.assets.open(ASSET_NAME) },
            destination = target
        )
        if (extracted == null) {
            lastFailure = LeelaFailure.ASSET_MISSING
        }
        return extracted
    }

    private fun ensureSessionLocked(): UciProcessSession? {
        val network = networkFile?.takeIf { it.exists() && it.isFile && it.length() > 0L }
            ?: run {
                if (sessionFactory === defaultFactory) {
                    lastFailure = LeelaFailure.NETWORK_MISSING
                    return null
                }
                networkFile
            }
        val networkPath = network?.absolutePath ?: run {
            lastFailure = LeelaFailure.NETWORK_MISSING
            return null
        }
        val current = activeSession
        if (current != null && current.isAlive && configuredNetworkPath == networkPath) {
            return current
        }
        destroySessionLocked()
        return startSessionLocked(networkPath)
    }

    private fun startSessionLocked(networkPath: String): UciProcessSession? {
        val binary = ensureBinaryExtractedLocked() ?: return null
        val binaryPath = binary.absolutePath
        if (sessionFactory === defaultFactory && !binary.exists()) {
            lastFailure = LeelaFailure.ASSET_MISSING
            return null
        }

        var attemptFailure = LeelaFailure.START_FAILED
        for (attempt in 0 until START_ATTEMPTS) {
            val session = try {
                sessionFactory(binaryPath, networkPath)
            } catch (_: Throwable) {
                null
            }
            if (session == null) {
                attemptFailure = LeelaFailure.START_FAILED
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
                    attemptFailure = LeelaFailure.HANDSHAKE_FAILED
                    try {
                        session.destroy()
                    } catch (_: Throwable) {
                    }
                } else {
                    session.writeLine("setoption name WeightsFile value $networkPath")
                    session.writeLine("setoption name Threads value 1")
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
                        attemptFailure = LeelaFailure.HANDSHAKE_FAILED
                        try {
                            session.destroy()
                        } catch (_: Throwable) {
                        }
                    } else {
                        activeSession = session
                        configuredNetworkPath = networkPath
                        return session
                    }
                }
            } catch (_: Throwable) {
                attemptFailure = LeelaFailure.HANDSHAKE_FAILED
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
        configuredNetworkPath = null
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
        configuredNetworkPath = null
        try {
            session.destroy()
        } catch (_: Throwable) {
        }
    }

    private fun defaultSessionFactory(binaryPath: String, networkPath: String): UciProcessSession? {
        if (binaryPath.isBlank() || networkPath.isBlank()) return null
        val binary = File(binaryPath)
        val network = File(networkPath)
        if (!binary.exists() || !network.exists()) return null
        return SystemLeelaUciSession(binaryPath, networkPath)
    }

    private class SystemLeelaUciSession(
        binaryPath: String,
        networkPath: String
    ) : UciProcessSession {
        private val process: Process = ProcessBuilder(binaryPath, "--weights=$networkPath")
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
            }, "leela-uci-reader").apply {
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
