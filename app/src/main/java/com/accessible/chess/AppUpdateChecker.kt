package com.accessible.chess

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/** Parsed metadata for an available app update from the remote version JSON. */
data class AppUpdateInfo(
    val versionCode: Long,
    val versionName: String,
    val whatsNew: String,
    val downloadUrl: String
) {
    /** Individual non-empty change items parsed one per line from [whatsNew]. */
    val whatsNewItems: List<String>
        get() = AppUpdateChecker.parseWhatsNewItems(whatsNew)
}

/** Outcome of checking the remote version JSON against the installed version code. */
sealed interface UpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data object Failed : UpdateCheckResult
}

/**
 * Fetches and validates the remote version.json file off the main thread.
 * Fails silently with [UpdateCheckResult.Failed] on network, timeout, or JSON errors.
 */
object AppUpdateChecker {
    const val UPDATE_JSON_URL =
        "https://raw.githubusercontent.com/sk83154110-oss/My-projects/main/version.json"

    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 5_000
    private const val MAX_RESPONSE_BYTES = 64 * 1024

    /** Downloads and evaluates the update manifest completely off the main thread. */
    suspend fun checkForUpdate(
        installedVersionCode: Long,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        urlString: String = UPDATE_JSON_URL
    ): UpdateCheckResult = withContext(ioDispatcher) {
        if (!isSafeHttpUrl(urlString)) return@withContext UpdateCheckResult.Failed
        val requestUrl = appendCacheBuster(urlString, System.currentTimeMillis())
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(requestUrl).openConnection() as? HttpURLConnection)
                ?: return@withContext UpdateCheckResult.Failed
            connection.requestMethod = "GET"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept", "application/json")
            connection.useCaches = false

            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return@withContext UpdateCheckResult.Failed
            }
            if (!isSafeHttpUrl(connection.url.toString())) {
                return@withContext UpdateCheckResult.Failed
            }

            val body = connection.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(2048)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    total += read
                    if (total > MAX_RESPONSE_BYTES) {
                        return@withContext UpdateCheckResult.Failed
                    }
                    out.write(buffer, 0, read)
                }
                out.toString(Charsets.UTF_8.name())
            }

            evaluateUpdate(body, installedVersionCode)
        } catch (_: Throwable) {
            UpdateCheckResult.Failed
        } finally {
            try {
                connection?.disconnect()
            } catch (_: Throwable) {
            }
        }
    }

    /** Compares parsed JSON versionCode against [installedVersionCode]. */
    fun evaluateUpdate(jsonText: String, installedVersionCode: Long): UpdateCheckResult {
        val info = parseUpdateJson(jsonText) ?: return UpdateCheckResult.Failed
        return if (info.versionCode > installedVersionCode) {
            UpdateCheckResult.UpdateAvailable(info)
        } else {
            UpdateCheckResult.UpToDate
        }
    }

    /** Parses and strictly validates versionCode, versionName, whatsNew, and downloadUrl. */
    fun parseUpdateJson(jsonText: String): AppUpdateInfo? {
        if (jsonText.isBlank()) return null
        val fields = try {
            SimpleJsonParser(jsonText).parseRootObject()
        } catch (_: Throwable) {
            null
        } ?: return null

        val versionCode = (fields["versionCode"] as? Long) ?: return null
        if (versionCode <= 0L) return null

        val versionName = (fields["versionName"] as? String)?.trim().orEmpty()
        if (versionName.isBlank()) return null

        val whatsNew = when (val raw = fields["whatsNew"]) {
            null -> ""
            is String -> raw.trim()
            is List<*> -> raw.mapNotNull { (it as? String)?.trim()?.takeIf(String::isNotEmpty) }.joinToString("\n")
            else -> return null
        }

        val downloadUrl = (fields["downloadUrl"] as? String)?.trim().orEmpty()
        if (!isSafeHttpUrl(downloadUrl)) return null

        return AppUpdateInfo(
            versionCode = versionCode,
            versionName = versionName,
            whatsNew = whatsNew,
            downloadUrl = downloadUrl
        )
    }

    /** Splits [whatsNew] into one trimmed non-empty item per line for TalkBack swipe-by-item reading. */
    fun parseWhatsNewItems(whatsNew: String): List<String> =
        whatsNew
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()

    /** Appends a millisecond timestamp query parameter so version.json is never served stale. */
    internal fun appendCacheBuster(urlString: String, timestampMs: Long): String {
        val separator = if ('?' in urlString) "&" else "?"
        return "$urlString${separator}t=$timestampMs"
    }

    /** Allows only http/https URLs with a valid host before network fetch or browser launch. */
    fun isSafeHttpUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return false
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase()
            (scheme == "https" || scheme == "http") && !uri.host.isNullOrBlank()
        } catch (_: Throwable) {
            false
        }
    }
}

/** Lightweight strict JSON object parser so update manifest parsing needs no extra dependencies. */
private class SimpleJsonParser(private val text: String) {
    private var pos = 0

    fun parseRootObject(): Map<String, Any?>? {
        skipWhitespace()
        if (pos >= text.length || text[pos] != '{') return null
        val map = parseObject() ?: return null
        skipWhitespace()
        return if (pos == text.length) map else null
    }

    private fun parseObject(): Map<String, Any?>? {
        if (pos >= text.length || text[pos] != '{') return null
        pos++
        val result = linkedMapOf<String, Any?>()
        skipWhitespace()
        if (pos < text.length && text[pos] == '}') {
            pos++
            return result
        }
        while (pos < text.length) {
            skipWhitespace()
            val key = parseString() ?: return null
            skipWhitespace()
            if (pos >= text.length || text[pos] != ':') return null
            pos++
            skipWhitespace()
            val value = parseValue()
            if (value === INVALID) return null
            result[key] = value
            skipWhitespace()
            if (pos >= text.length) return null
            when (text[pos]) {
                ',' -> pos++
                '}' -> {
                    pos++
                    return result
                }
                else -> return null
            }
        }
        return null
    }

    private fun parseArray(): List<Any?>? {
        if (pos >= text.length || text[pos] != '[') return null
        pos++
        val list = mutableListOf<Any?>()
        skipWhitespace()
        if (pos < text.length && text[pos] == ']') {
            pos++
            return list
        }
        while (pos < text.length) {
            skipWhitespace()
            val value = parseValue()
            if (value === INVALID) return null
            list.add(value)
            skipWhitespace()
            if (pos >= text.length) return null
            when (text[pos]) {
                ',' -> pos++
                ']' -> {
                    pos++
                    return list
                }
                else -> return null
            }
        }
        return null
    }

    private fun parseValue(): Any? {
        if (pos >= text.length) return INVALID
        return when (text[pos]) {
            '"' -> parseString() ?: INVALID
            '{' -> parseObject() ?: INVALID
            '[' -> parseArray() ?: INVALID
            't' -> if (text.startsWith("true", pos)) { pos += 4; true } else INVALID
            'f' -> if (text.startsWith("false", pos)) { pos += 5; false } else INVALID
            'n' -> if (text.startsWith("null", pos)) { pos += 4; null } else INVALID
            '-', in '0'..'9' -> parseNumber() ?: INVALID
            else -> INVALID
        }
    }

    private fun parseString(): String? {
        if (pos >= text.length || text[pos] != '"') return null
        pos++
        val sb = StringBuilder()
        while (pos < text.length) {
            val c = text[pos++]
            when {
                c == '"' -> return sb.toString()
                c == '\\' -> {
                    if (pos >= text.length) return null
                    when (val esc = text[pos++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 > text.length) return null
                            val hex = text.substring(pos, pos + 4)
                            val code = hex.toIntOrNull(16) ?: return null
                            sb.append(code.toChar())
                            pos += 4
                        }
                        else -> return null
                    }
                }
                c.code < 0x20 -> return null
                else -> sb.append(c)
            }
        }
        return null
    }

    private fun parseNumber(): Number? {
        val start = pos
        if (text[pos] == '-') pos++
        val digitsStart = pos
        while (pos < text.length && text[pos] in '0'..'9') pos++
        if (pos == digitsStart) return null
        var isFloat = false
        if (pos < text.length && text[pos] == '.') {
            isFloat = true
            pos++
            val fracStart = pos
            while (pos < text.length && text[pos] in '0'..'9') pos++
            if (pos == fracStart) return null
        }
        if (pos < text.length && (text[pos] == 'e' || text[pos] == 'E')) {
            isFloat = true
            pos++
            if (pos < text.length && (text[pos] == '+' || text[pos] == '-')) pos++
            val expStart = pos
            while (pos < text.length && text[pos] in '0'..'9') pos++
            if (pos == expStart) return null
        }
        val token = text.substring(start, pos)
        return if (isFloat) token.toDoubleOrNull() else token.toLongOrNull()
    }

    private fun skipWhitespace() {
        while (pos < text.length && text[pos] in " \t\r\n") pos++
    }

    private companion object {
        val INVALID = Any()
    }
}
