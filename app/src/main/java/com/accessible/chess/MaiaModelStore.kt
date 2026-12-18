package com.accessible.chess

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** Manages on-demand downloads and verification of Maia ONNX model files inside app filesDir/maia. */
class MaiaModelStore(context: Context) {
    val modelDir: File = File(context.filesDir, "maia")

    @Volatile
    private var cancelRequested: Boolean = false

    private fun modelFile(model: MaiaModel): File = File(modelDir, model.fileName)

    private fun partFile(model: MaiaModel): File = File(modelDir, "${model.fileName}.part")

    fun installedModels(): Set<MaiaModel> =
        MaiaModel.entries.filterTo(mutableSetOf()) { isInstalled(it) }

    fun isInstalled(model: MaiaModel): Boolean {
        val file = modelFile(model)
        if (!file.exists()) return false
        if (!file.isFile || file.length() != model.byteSize) {
            file.delete()
            return false
        }
        return true
    }

    fun delete(model: MaiaModel) {
        partFile(model).delete()
        modelFile(model).delete()
    }

    fun cancelDownload() {
        cancelRequested = true
    }

    suspend fun download(model: MaiaModel, onProgress: (Float) -> Unit): Boolean =
        withContext(Dispatchers.IO) {
            cancelRequested = false
            val target = modelFile(model)
            val part = partFile(model)
            modelDir.mkdirs()
            part.delete()

            var connection: HttpURLConnection? = null
            try {
                onProgress(0f)
                var currentUrl = URL(model.url)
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
                val contentLength = conn.contentLengthLong.takeIf { it > 0L } ?: model.byteSize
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

                if (cancelRequested || downloadedBytes != model.byteSize || part.length() != model.byteSize) {
                    part.delete()
                    return@withContext false
                }

                if (target.exists() && !target.delete()) {
                    part.delete()
                    return@withContext false
                }
                if (!part.renameTo(target) || target.length() != model.byteSize) {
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
        private const val TIMEOUT_MS = 15_000
        private const val MAX_REDIRECTS = 5
        private const val PROGRESS_STEP_BYTES = 256L * 1024L
        private const val MAX_STREAM_PROGRESS = 0.98f
    }
}
