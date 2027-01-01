package com.accessible.chess

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** Available Leela Chess Zero neural network weights ordered from smallest to largest. */
enum class LeelaNetwork(
    val id: String,
    val label: String,
    val sizeMb: Int,
    val memoryText: String,
    val description: String,
    val url: String
) {
    SMALL(
        id = "small",
        label = "Small",
        sizeMb = 37,
        memoryText = "about 1.6 GB memory",
        description = "fastest and lightest, works on most phones",
        url = "https://storage.lczero.org/files/networks-contrib/t1-256x10-distilled-swa-2432500.pb.gz"
    ),
    MEDIUM(
        id = "medium",
        label = "Medium",
        sizeMb = 143,
        memoryText = "about 1.8 GB memory",
        description = "stronger than Small, still fine on a phone",
        url = "https://storage.lczero.org/files/networks-contrib/t1-512x15x8h-distilled-swa-3395000.pb.gz"
    ),
    MEDIUM_2(
        id = "medium_2",
        label = "Medium 2",
        sizeMb = 148,
        memoryText = "about 1.8 GB memory",
        description = "a little stronger than Medium, similar memory",
        url = "https://storage.lczero.org/files/networks-contrib/big-transformers/t3-512x15x16h-distill2-swa-03477500.pb.gz"
    ),
    LARGE(
        id = "large",
        label = "Large",
        sizeMb = 162,
        memoryText = "about 2.4 GB memory",
        description = "strong play, needs a phone with plenty of memory",
        url = "https://storage.lczero.org/files/768x15x24h-t82-swa-7464000.pb.gz"
    ),
    LARGE_2(
        id = "large_2",
        label = "Large 2",
        sizeMb = 182,
        memoryText = "about 2.6 GB memory",
        description = "a bit stronger than Large, similar memory",
        url = "https://storage.lczero.org/files/networks-contrib/BT3-768x15x24h-swa-2790000.pb.gz"
    ),
    VERY_LARGE(
        id = "very_large",
        label = "Very large",
        sizeMb = 320,
        memoryText = "about 4 GB memory",
        description = "strongest play, needs a lot of memory",
        url = "https://storage.lczero.org/files/networks-contrib/big-transformers/BT4-1024x15x32h-swa-6147500.pb.gz"
    ),
    VERY_LARGE_2(
        id = "very_large_2",
        label = "Very large 2",
        sizeMb = 365,
        memoryText = "about 4 GB memory",
        description = "strongest play, needs a lot of memory",
        url = "https://storage.lczero.org/files/networks-contrib/BT4-1024x15x32h-swa-6147500-policytune-332.pb.gz"
    );

    val fileName: String
        get() = url.substringAfterLast('/')

    val rowLine: String
        get() = "$label, $memoryText, $description"

    companion object {
        val DEFAULT: LeelaNetwork = SMALL

        fun fromId(id: String?): LeelaNetwork =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/**
 * Manages on-demand downloads and local persistence of Leela Chess Zero network files
 * inside app filesDir/leela.
 */
class LeelaNetworkStore(context: Context) {
    val networkDir: File = File(context.filesDir, "leela")

    @Volatile
    private var cancelRequested: Boolean = false

    fun networkFile(network: LeelaNetwork): File = File(networkDir, network.fileName)

    private fun partFile(network: LeelaNetwork): File = File(networkDir, "${network.fileName}.part")

    fun installedNetworks(): Set<LeelaNetwork> =
        LeelaNetwork.entries.filterTo(mutableSetOf()) { isInstalled(it) }

    fun isInstalled(network: LeelaNetwork = LeelaNetwork.DEFAULT): Boolean {
        val file = networkFile(network)
        return file.exists() && file.isFile && file.length() > 0L
    }

    fun delete(network: LeelaNetwork) {
        partFile(network).delete()
        networkFile(network).delete()
    }

    fun cancelDownload() {
        cancelRequested = true
    }

    suspend fun download(
        network: LeelaNetwork = LeelaNetwork.DEFAULT,
        onProgress: (Float) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        if (isInstalled(network)) {
            onProgress(1f)
            return@withContext true
        }
        cancelRequested = false
        val target = networkFile(network)
        val part = partFile(network)
        networkDir.mkdirs()
        part.delete()

        var connection: HttpURLConnection? = null
        try {
            onProgress(0f)
            var currentUrl = URL(network.url)
            var redirects = 0
            while (true) {
                connection?.disconnect()
                val conn = (currentUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    instanceFollowRedirects = true
                }
                connection = conn
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                    if (location.isNullOrBlank() || redirects >= MAX_REDIRECTS) {
                        part.delete()
                        return@withContext false
                    }
                    currentUrl = URL(currentUrl, location)
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    part.delete()
                    return@withContext false
                }
                break
            }

            val conn = connection
            val contentLength = conn.contentLengthLong.takeIf { it > 0L } ?: ESTIMATED_BYTE_SIZE
            var downloadedBytes = 0L
            var nextReportBytes = PROGRESS_STEP_BYTES

            BufferedInputStream(conn.inputStream).use { input ->
                FileOutputStream(part).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        if (cancelRequested) {
                            part.delete()
                            return@withContext false
                        }
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (cancelRequested) {
                            part.delete()
                            return@withContext false
                        }
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        if (downloadedBytes >= nextReportBytes) {
                            val fraction = (downloadedBytes.toFloat() / contentLength.toFloat())
                                .coerceIn(0f, MAX_STREAM_PROGRESS)
                            onProgress(fraction)
                            while (nextReportBytes <= downloadedBytes) {
                                nextReportBytes += PROGRESS_STEP_BYTES
                            }
                        }
                    }
                }
            }

            if (cancelRequested || downloadedBytes <= 0L || part.length() <= 0L) {
                part.delete()
                return@withContext false
            }
            if (conn.contentLengthLong > 0L && downloadedBytes != conn.contentLengthLong) {
                part.delete()
                return@withContext false
            }

            if (target.exists() && !target.delete()) {
                part.delete()
                return@withContext false
            }
            if (!part.renameTo(target) || target.length() <= 0L) {
                part.delete()
                target.delete()
                return@withContext false
            }

            onProgress(1f)
            true
        } catch (_: Throwable) {
            part.delete()
            false
        } finally {
            connection?.disconnect()
        }
    }

    companion object {
        const val ESTIMATED_BYTE_SIZE = 35L * 1024L * 1024L
        private const val TIMEOUT_MS = 20_000
        private const val MAX_REDIRECTS = 5
        private const val PROGRESS_STEP_BYTES = 256L * 1024L
        private const val MAX_STREAM_PROGRESS = 0.98f
    }
}
