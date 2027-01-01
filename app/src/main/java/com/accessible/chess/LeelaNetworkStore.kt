package com.accessible.chess

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Manages the one-time download and local persistence of Leela Chess Zero's first network file
 * inside app filesDir/leela.
 */
class LeelaNetworkStore(context: Context) {
    val networkDir: File = File(context.filesDir, "leela")
    val networkFile: File = File(networkDir, NETWORK_FILE_NAME)

    @Volatile
    private var cancelRequested: Boolean = false

    private fun partFile(): File = File(networkDir, "$NETWORK_FILE_NAME.part")

    fun isInstalled(): Boolean {
        val file = networkFile
        return file.exists() && file.isFile && file.length() > 0L
    }

    fun delete() {
        partFile().delete()
        networkFile.delete()
    }

    fun cancelDownload() {
        cancelRequested = true
    }

    suspend fun download(onProgress: (Float) -> Unit): Boolean =
        withContext(Dispatchers.IO) {
            if (isInstalled()) {
                onProgress(1f)
                return@withContext true
            }
            cancelRequested = false
            val target = networkFile
            val part = partFile()
            networkDir.mkdirs()
            part.delete()

            var connection: HttpURLConnection? = null
            try {
                onProgress(0f)
                var currentUrl = URL(NETWORK_URL)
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
        const val NETWORK_FILE_NAME = "t1-256x10-distilled-swa-2432500.pb.gz"
        const val NETWORK_URL =
            "https://storage.lczero.org/files/networks-contrib/$NETWORK_FILE_NAME"
        const val ESTIMATED_BYTE_SIZE = 35L * 1024L * 1024L
        private const val TIMEOUT_MS = 20_000
        private const val MAX_REDIRECTS = 5
        private const val PROGRESS_STEP_BYTES = 256L * 1024L
        private const val MAX_STREAM_PROGRESS = 0.98f
    }
}
