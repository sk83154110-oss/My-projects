package com.accessible.chess

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream
import kotlin.math.sqrt

/** Independent spoken input language for offline voice move recognition. */
enum class VoiceInputLanguage(
    val code: String,
    val displayLabel: String,
    val packUrl: String,
    val modelFolder: String,
    val downloadSizeLabel: String
) {
    HINDI(
        "hi",
        "Hindi",
        "https://alphacephei.com/vosk/models/vosk-model-small-hi-0.22.zip",
        "vosk-model-small-hi-0.22",
        "42 MB"
    ),
    ENGLISH(
        "en",
        "English",
        "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip",
        "vosk-model-small-en-us-0.15",
        "40 MB"
    );

    companion object {
        fun fromCode(code: String?): VoiceInputLanguage =
            entries.firstOrNull { it.code == code } ?: HINDI
    }
}

sealed interface VoiceListenError {
    data object NothingHeard : VoiceListenError
    data object RuntimeUnavailable : VoiceListenError
}

sealed interface VoiceListenOutcome {
    data class Success(val tokens: List<String>) : VoiceListenOutcome
    data class Failure(val error: VoiceListenError) : VoiceListenOutcome
}

data class VoiceListenRequest(
    val language: VoiceInputLanguage,
    val grammarJson: String
)

sealed interface VoiceMoveParseResult {
    data class Move(val move: ChessMove) : VoiceMoveParseResult
    data class NeedsPromotion(val from: Square, val to: Square, val options: List<ChessMove>) : VoiceMoveParseResult
    data class Castle(val kingside: Boolean) : VoiceMoveParseResult
    data object Undo : VoiceMoveParseResult
    data class Ambiguous(val to: Square, val candidates: List<ChessMove>) : VoiceMoveParseResult
    data class NoMove(val to: Square, val pieceType: PieceType?) : VoiceMoveParseResult
    data class Illegal(val from: Square, val to: Square) : VoiceMoveParseResult
    data object NotUnderstood : VoiceMoveParseResult
}

/**
 * Generates Vosk bigram grammar JSON at runtime from small slot vocabularies (~29k short entries)
 * and holds canonical token definitions shared with [ChessVoiceMoveParser].
 */
object ChessVoiceVocabulary {
    val hindiPieces = listOf("राजा", "रानी", "हाथी", "ऊँट", "घोड़ा", "प्यादा")
    val hindiPieceVariants = listOf("घोड़े", "प्यादे", "वजीर", "ऊंट", "बादशाह")
    val hindiFiles = listOf("ए", "बी", "सी", "डी", "ई", "एफ़", "जी", "एच")
    val hindiRanks = listOf("एक", "दो", "तीन", "चार", "पांच", "छह", "सात", "आठ")
    val hindiJoiningWords = listOf("से", "पर", "को", "कर", "करो", "दो", "चलो", "जाओ", "ले", "मार", "मोहरा", "खाना")
    val hindiCommands = listOf("कैसलिंग", "छोटी", "बड़ी", "वापस", "अनडू")

    val englishPieces = listOf("king", "queen", "rook", "bishop", "knight", "pawn")
    val englishFiles = listOf("a", "b", "c", "d", "e", "f", "g", "h")
    val englishRanks = listOf("one", "two", "three", "four", "five", "six", "seven", "eight")
    val englishJoiningWords = listOf("to", "from", "move", "the", "a", "capture", "captures", "takes")
    val englishCommands = listOf("castle", "short", "long", "kingside", "queenside", "undo")

    private val cachedGrammars = ConcurrentHashMap<VoiceInputLanguage, String>()

    fun grammarJson(language: VoiceInputLanguage): String =
        cachedGrammars.getOrPut(language) {
            val sentences = when (language) {
                VoiceInputLanguage.HINDI -> buildHindiSentences()
                VoiceInputLanguage.ENGLISH -> buildEnglishSentences()
            }
            buildString(sentences.size * 28) {
                append('[')
                sentences.forEachIndexed { idx, phrase ->
                    if (idx > 0) append(',')
                    append('"')
                    append(phrase)
                    append('"')
                }
                append(']')
            }
        }

    internal fun buildHindiSentences(): List<String> {
        val squares = buildList(64) {
            for (f in hindiFiles) {
                for (r in hindiRanks) {
                    add("$f $r")
                }
            }
        }
        val out = ArrayList<String>(29_600)
        // 1. {piece} {file} {rank}
        for (p in hindiPieces) {
            for (sq in squares) out.add("$p $sq")
        }
        // 2. {piece} को {file} {rank} से {file} {rank}
        for (p in hindiPieces) {
            for (from in squares) {
                for (to in squares) out.add("$p को $from से $to")
            }
        }
        // 3. {file} {rank} से {file} {rank}
        for (from in squares) {
            for (to in squares) out.add("$from से $to")
        }
        // 4. {file} {rank} पर
        for (sq in squares) out.add("$sq पर")
        // 5. {file} {rank} पर कर दो
        for (sq in squares) out.add("$sq पर कर दो")
        // 6. {file} {rank}
        out.addAll(squares)
        // 7. Commands
        out.add("कैसलिंग छोटी")
        out.add("कैसलिंग बड़ी")
        out.add("छोटी कैसलिंग")
        out.add("बड़ी कैसलिंग")
        out.add("वापस")
        out.add("अनडू")
        // Natural inflected/variant piece bigrams without exceeding ~30k
        for (sq in squares) {
            out.add("घोड़े को $sq")
            out.add("प्यादे को $sq")
            out.add("वजीर $sq")
            out.add("ऊंट $sq")
            out.add("बादशाह $sq")
        }
        out.add("[unk]")
        return out
    }

    internal fun buildEnglishSentences(): List<String> {
        val squares = buildList(64) {
            for (f in englishFiles) {
                for (r in englishRanks) {
                    add("$f $r")
                }
            }
        }
        val out = ArrayList<String>(29_600)
        // 1. {piece} {file} {rank}
        for (p in englishPieces) {
            for (sq in squares) out.add("$p $sq")
        }
        // 1b. {piece} to {file} {rank}
        for (p in englishPieces) {
            for (sq in squares) out.add("$p to $sq")
        }
        // 2. {piece} {file} {rank} to {file} {rank}
        for (p in englishPieces) {
            for (from in squares) {
                for (to in squares) out.add("$p $from to $to")
            }
        }
        // 3. {file} {rank} to {file} {rank}
        for (from in squares) {
            for (to in squares) out.add("$from to $to")
        }
        // 4. {file} {rank}
        out.addAll(squares)
        // 5. Commands
        out.add("castle short")
        out.add("castle long")
        out.add("short castle")
        out.add("long castle")
        out.add("castle kingside")
        out.add("castle queenside")
        out.add("undo")
        out.add("[unk]")
        return out
    }
}

/** Pure Kotlin voice command parser with no Android imports so unit tests run directly on JVM. */
object ChessVoiceMoveParser {
    private sealed interface CanonToken {
        data class Piece(val type: PieceType) : CanonToken
        data class File(val file: Int) : CanonToken
        data class Rank(val rank: Int) : CanonToken
        data object Castle : CanonToken
        data object ShortSide : CanonToken
        data object LongSide : CanonToken
        data object Undo : CanonToken
        data object Filler : CanonToken
    }

    private val rawHindiMap: Map<String, CanonToken> = mapOf(
        // Pieces
        "राजा" to CanonToken.Piece(PieceType.KING),
        "बादशाह" to CanonToken.Piece(PieceType.KING),
        "रानी" to CanonToken.Piece(PieceType.QUEEN),
        "वजीर" to CanonToken.Piece(PieceType.QUEEN),
        "हाथी" to CanonToken.Piece(PieceType.ROOK),
        "ऊँट" to CanonToken.Piece(PieceType.BISHOP),
        "ऊंट" to CanonToken.Piece(PieceType.BISHOP),
        "घोड़ा" to CanonToken.Piece(PieceType.KNIGHT),
        "घोड़े" to CanonToken.Piece(PieceType.KNIGHT),
        "प्यादा" to CanonToken.Piece(PieceType.PAWN),
        "प्यादे" to CanonToken.Piece(PieceType.PAWN),
        // Files
        "ए" to CanonToken.File(0),
        "बी" to CanonToken.File(1),
        "सी" to CanonToken.File(2),
        "डी" to CanonToken.File(3),
        "ई" to CanonToken.File(4),
        "एफ" to CanonToken.File(5),
        "जी" to CanonToken.File(6),
        "एच" to CanonToken.File(7),
        // Ranks
        "एक" to CanonToken.Rank(1),
        "दो" to CanonToken.Rank(2),
        "तीन" to CanonToken.Rank(3),
        "चार" to CanonToken.Rank(4),
        "पांच" to CanonToken.Rank(5),
        "पाँच" to CanonToken.Rank(5),
        "छह" to CanonToken.Rank(6),
        "सात" to CanonToken.Rank(7),
        "आठ" to CanonToken.Rank(8),
        "1" to CanonToken.Rank(1),
        "2" to CanonToken.Rank(2),
        "3" to CanonToken.Rank(3),
        "4" to CanonToken.Rank(4),
        "5" to CanonToken.Rank(5),
        "6" to CanonToken.Rank(6),
        "7" to CanonToken.Rank(7),
        "8" to CanonToken.Rank(8),
        // Commands
        "कैसलिंग" to CanonToken.Castle,
        "छोटी" to CanonToken.ShortSide,
        "बड़ी" to CanonToken.LongSide,
        "वापस" to CanonToken.Undo,
        "अनडू" to CanonToken.Undo,
        // Joining & verb fillers
        "से" to CanonToken.Filler,
        "पर" to CanonToken.Filler,
        "को" to CanonToken.Filler,
        "कर" to CanonToken.Filler,
        "करो" to CanonToken.Filler,
        "चलो" to CanonToken.Filler,
        "जाओ" to CanonToken.Filler,
        "ले" to CanonToken.Filler,
        "मार" to CanonToken.Filler,
        "मोहरा" to CanonToken.Filler,
        "खाना" to CanonToken.Filler
    )

    private val hindiMap: Map<String, CanonToken> =
        rawHindiMap.mapKeys { (key, _) -> normalizeWord(key) }

    private val englishMap: Map<String, CanonToken> = mapOf(
        // Pieces
        "king" to CanonToken.Piece(PieceType.KING),
        "queen" to CanonToken.Piece(PieceType.QUEEN),
        "rook" to CanonToken.Piece(PieceType.ROOK),
        "bishop" to CanonToken.Piece(PieceType.BISHOP),
        "knight" to CanonToken.Piece(PieceType.KNIGHT),
        "pawn" to CanonToken.Piece(PieceType.PAWN),
        // Files
        "a" to CanonToken.File(0),
        "b" to CanonToken.File(1),
        "c" to CanonToken.File(2),
        "d" to CanonToken.File(3),
        "e" to CanonToken.File(4),
        "f" to CanonToken.File(5),
        "g" to CanonToken.File(6),
        "h" to CanonToken.File(7),
        // Ranks
        "one" to CanonToken.Rank(1),
        "two" to CanonToken.Rank(2),
        "three" to CanonToken.Rank(3),
        "four" to CanonToken.Rank(4),
        "five" to CanonToken.Rank(5),
        "six" to CanonToken.Rank(6),
        "seven" to CanonToken.Rank(7),
        "eight" to CanonToken.Rank(8),
        "1" to CanonToken.Rank(1),
        "2" to CanonToken.Rank(2),
        "3" to CanonToken.Rank(3),
        "4" to CanonToken.Rank(4),
        "5" to CanonToken.Rank(5),
        "6" to CanonToken.Rank(6),
        "7" to CanonToken.Rank(7),
        "8" to CanonToken.Rank(8),
        // Commands
        "castle" to CanonToken.Castle,
        "short" to CanonToken.ShortSide,
        "long" to CanonToken.LongSide,
        "kingside" to CanonToken.ShortSide,
        "queenside" to CanonToken.LongSide,
        "undo" to CanonToken.Undo,
        // Joining & verb fillers
        "to" to CanonToken.Filler,
        "from" to CanonToken.Filler,
        "move" to CanonToken.Filler,
        "the" to CanonToken.Filler,
        "capture" to CanonToken.Filler,
        "captures" to CanonToken.Filler,
        "takes" to CanonToken.Filler
    )

    fun normalizeWord(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw.trim().lowercase(Locale.ROOT)) {
            if (ch == '\u093C' || ch == '\u200C' || ch == '\u200D') continue
            if (ch == '.' || ch == ',' || ch == '!' || ch == '?' || ch == ';' || ch == ':' ||
                ch == '\'' || ch == '"' || ch == '(' || ch == ')' || ch == '-' || ch == '।' || ch == '॥'
            ) {
                continue
            }
            val normalized = when (ch) {
                '\u0958' -> '\u0915'
                '\u0959' -> '\u0916'
                '\u095A' -> '\u0917'
                '\u095B' -> '\u091C'
                '\u095C' -> '\u0921'
                '\u095D' -> '\u0922'
                '\u095E' -> '\u092B'
                '\u095F' -> '\u092F'
                else -> ch
            }
            sb.append(normalized)
        }
        return sb.toString()
    }

    fun parse(
        tokens: List<String>,
        language: VoiceInputLanguage,
        state: ChessState,
        turn: PieceColor
    ): VoiceMoveParseResult {
        val vocab = when (language) {
            VoiceInputLanguage.HINDI -> hindiMap
            VoiceInputLanguage.ENGLISH -> englishMap
        }

        val canonical = buildList {
            for (raw in tokens) {
                val word = normalizeWord(raw)
                if (word.isEmpty() || word == "[unk]" || word == "unk") continue
                if (word.length == 2 && word[0] in 'a'..'h' && word[1] in '1'..'8') {
                    add(CanonToken.File(word[0] - 'a'))
                    add(CanonToken.Rank(word[1] - '0'))
                } else {
                    vocab[word]?.let(::add)
                }
            }
        }

        if (canonical.isEmpty()) return VoiceMoveParseResult.NotUnderstood

        // 1. Commands
        if (canonical.any { it is CanonToken.Undo }) {
            return VoiceMoveParseResult.Undo
        }
        val hasCastle = canonical.any { it is CanonToken.Castle }
        val hasShort = canonical.any { it is CanonToken.ShortSide }
        val hasLong = canonical.any { it is CanonToken.LongSide }
        if (hasCastle && (hasShort || hasLong)) {
            return VoiceMoveParseResult.Castle(kingside = hasShort && !hasLong)
        }

        // 2. Collect squares in spoken order: file token immediately followed by rank token.
        val squares = mutableListOf<Square>()
        var idx = 0
        while (idx < canonical.size) {
            val cur = canonical[idx]
            val next = canonical.getOrNull(idx + 1)
            if (cur is CanonToken.File && next is CanonToken.Rank) {
                squares.add(Square(next.rank - 1, cur.file))
                idx += 2
            } else {
                idx += 1
            }
        }

        if (squares.isEmpty()) return VoiceMoveParseResult.NotUnderstood

        val heardPiece = canonical.filterIsInstance<CanonToken.Piece>().firstOrNull()?.type
        val effectiveState = if (state.turn == turn) state else state.copy(turn = turn)

        // 3 & 5a. Two or more squares -> first is from, second is to.
        if (squares.size >= 2) {
            val from = squares[0]
            val to = squares[1]
            val matching = ChessEngine.legalMovesFrom(effectiveState, from)
                .filter { it.to == to }
                .let { moves ->
                    if (heardPiece != null) moves.filter { it.piece.type == heardPiece } else moves
                }
            return when {
                matching.size == 1 -> VoiceMoveParseResult.Move(matching.first())
                matching.size > 1 && matching.all { it.promotion != null } ->
                    VoiceMoveParseResult.NeedsPromotion(from, to, matching)
                else -> VoiceMoveParseResult.Illegal(from, to)
            }
        }

        // 4 & 5b. Exactly one square -> destination square; from-square is unknown.
        val to = squares[0]
        val matching = ChessEngine.allLegalMoves(effectiveState)
            .filter { it.to == to }
            .let { moves ->
                if (heardPiece != null) moves.filter { it.piece.type == heardPiece } else moves
            }

        if (matching.isEmpty()) {
            return VoiceMoveParseResult.NoMove(to, heardPiece)
        }
        if (matching.size == 1) {
            return VoiceMoveParseResult.Move(matching.first())
        }
        if (matching.all { it.promotion != null } && matching.map { it.from }.distinct().size == 1) {
            return VoiceMoveParseResult.NeedsPromotion(matching.first().from, to, matching)
        }
        val candidates = matching.distinctBy { it.piece.type to it.from }
        if (candidates.size == 1) {
            return VoiceMoveParseResult.Move(candidates.first())
        }
        return VoiceMoveParseResult.Ambiguous(to, candidates)
    }
}

/** Downloads and manages on-demand offline Vosk language packs inside app-private storage. */
class VoiceModelManager(private val context: Context) {
    fun modelDir(lang: VoiceInputLanguage): File =
        File(context.filesDir, "voice_models/${lang.code}")

    fun isDownloaded(lang: VoiceInputLanguage): Boolean {
        val dir = modelDir(lang)
        return File(dir, "am").isDirectory && File(dir, "conf").isDirectory
    }

    fun downloadedLanguages(): Set<VoiceInputLanguage> =
        VoiceInputLanguage.entries.filterTo(mutableSetOf()) { isDownloaded(it) }

    suspend fun delete(lang: VoiceInputLanguage) = withContext(Dispatchers.IO) {
        File(context.cacheDir, "voice_model_${lang.code}.zip.tmp").delete()
        modelDir(lang).deleteRecursively()
    }

    suspend fun download(lang: VoiceInputLanguage, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val tempZip = File(context.cacheDir, "voice_model_${lang.code}.zip.tmp")
            val targetDir = modelDir(lang)
            tempZip.delete()
            targetDir.deleteRecursively()

            var connection: HttpURLConnection? = null
            try {
                onProgress(0f)
                val url = URL(lang.packUrl)
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 20_000
                    readTimeout = 30_000
                    instanceFollowRedirects = true
                }
                val code = connection.responseCode
                if (code !in 200..299) {
                    throw IOException("Unexpected HTTP status $code while downloading ${lang.code} voice pack")
                }

                val totalBytes = connection.contentLengthLong.takeIf { it > 0L }
                    ?: connection.contentLength.toLong().takeIf { it > 0L }
                    ?: -1L
                var downloadedBytes = 0L

                BufferedInputStream(connection.inputStream).use { input ->
                    FileOutputStream(tempZip).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read
                            if (totalBytes > 0L) {
                                onProgress((downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 0.98f))
                            }
                        }
                    }
                }

                targetDir.mkdirs()
                val canonicalRoot = targetDir.canonicalPath + File.separator
                val topPrefix = "${lang.modelFolder}/"

                ZipInputStream(BufferedInputStream(FileInputStream(tempZip))).use { zis ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        val rawName = entry.name.replace('\\', '/')
                        val stripped = when {
                            rawName == lang.modelFolder || rawName == topPrefix -> ""
                            rawName.startsWith(topPrefix) -> rawName.removePrefix(topPrefix)
                            rawName.contains('/') -> rawName.substringAfter('/')
                            else -> rawName
                        }.trimStart('/')

                        if (stripped.isEmpty()) {
                            zis.closeEntry()
                            continue
                        }

                        val outFile = File(targetDir, stripped)
                        val outCanonical = outFile.canonicalPath
                        if (!outCanonical.startsWith(canonicalRoot) && outCanonical != targetDir.canonicalPath) {
                            throw IOException("Unsafe zip entry: ${entry.name}")
                        }

                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            outFile.parentFile?.mkdirs()
                            BufferedOutputStream(FileOutputStream(outFile)).use { bos ->
                                while (true) {
                                    val count = zis.read(buffer)
                                    if (count < 0) break
                                    bos.write(buffer, 0, count)
                                }
                            }
                        }
                        zis.closeEntry()
                    }
                }

                if (!isDownloaded(lang)) {
                    throw IOException("Downloaded archive for ${lang.code} did not contain expected am/ and conf/ directories")
                }

                tempZip.delete()
                onProgress(1f)
                targetDir
            } catch (t: Throwable) {
                tempZip.delete()
                targetDir.deleteRecursively()
                throw t
            } finally {
                connection?.disconnect()
            }
        }
}

/** Offline Vosk speech recognizer driven by AudioRecord PCM chunks and runtime grammar JSON. */
class VoiceMoveRecognizer(
    private val context: Context,
    private val modelManager: VoiceModelManager
) {
    private val modelMutex = Mutex()
    private var loadedLanguage: VoiceInputLanguage? = null
    private var loadedModel: Model? = null

    suspend fun preload(lang: VoiceInputLanguage) {
        if (!modelManager.isDownloaded(lang)) return
        withContext(Dispatchers.IO) {
            try {
                getOrLoadModel(lang)
            } catch (_: Throwable) {
            }
        }
    }

    suspend fun release(lang: VoiceInputLanguage) {
        modelMutex.withLock {
            if (loadedLanguage == lang) {
                try {
                    loadedModel?.close()
                } catch (_: Throwable) {
                }
                loadedModel = null
                loadedLanguage = null
            }
        }
    }

    private suspend fun getOrLoadModel(lang: VoiceInputLanguage): Model {
        return modelMutex.withLock {
            val existing = loadedModel
            if (loadedLanguage == lang && existing != null) {
                return@withLock existing
            }
            loadedModel?.close()
            loadedModel = null
            loadedLanguage = null
            val model = Model(modelManager.modelDir(lang).absolutePath)
            loadedModel = model
            loadedLanguage = lang
            model
        }
    }

    suspend fun listen(lang: VoiceInputLanguage, grammarJson: String): VoiceListenOutcome =
        withContext(Dispatchers.IO) {
            if (!modelManager.isDownloaded(lang)) {
                return@withContext VoiceListenOutcome.Failure(VoiceListenError.RuntimeUnavailable)
            }

            val model = try {
                getOrLoadModel(lang)
            } catch (t: CancellationException) {
                throw t
            } catch (_: Throwable) {
                return@withContext VoiceListenOutcome.Failure(VoiceListenError.RuntimeUnavailable)
            }

            val recognizer = try {
                Recognizer(model, SAMPLE_RATE.toFloat(), grammarJson)
            } catch (t: CancellationException) {
                throw t
            } catch (_: Throwable) {
                return@withContext VoiceListenOutcome.Failure(VoiceListenError.RuntimeUnavailable)
            }

            try {
                val chunkSamples = SAMPLE_RATE / 10 // 100 ms chunks
                val minBuffer = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                val bufferBytes = maxOf(minBuffer, chunkSamples * 2 * 4)
                val recorder = try {
                    AudioRecord(
                        MediaRecorder.AudioSource.VOICE_RECOGNITION,
                        SAMPLE_RATE,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        bufferBytes
                    )
                } catch (_: SecurityException) {
                    return@withContext VoiceListenOutcome.Failure(VoiceListenError.NothingHeard)
                } catch (_: Throwable) {
                    return@withContext VoiceListenOutcome.Failure(VoiceListenError.NothingHeard)
                }

                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    try {
                        recorder.release()
                    } catch (_: Throwable) {
                    }
                    return@withContext VoiceListenOutcome.Failure(VoiceListenError.NothingHeard)
                }

                val pcmBuffer = ShortArray(chunkSamples)
                var heardSpeech = false
                var speechDurationMs = 0L
                var silenceAfterSpeechMs = 0L
                val startTimeMs = SystemClock.elapsedRealtime()

                try {
                    recorder.startRecording()
                    while (true) {
                        val readCount = recorder.read(pcmBuffer, 0, pcmBuffer.size)
                        val elapsedMs = SystemClock.elapsedRealtime() - startTimeMs
                        if (readCount > 0) {
                            recognizer.acceptWaveForm(pcmBuffer, readCount)
                            val chunkMs = (readCount * 1000L) / SAMPLE_RATE
                            val rms = computeRms(pcmBuffer, readCount)
                            if (rms >= SPEECH_RMS_THRESHOLD) {
                                heardSpeech = true
                                speechDurationMs += chunkMs
                                silenceAfterSpeechMs = 0L
                            } else if (heardSpeech) {
                                silenceAfterSpeechMs += chunkMs
                            }
                        }

                        if (!heardSpeech && elapsedMs >= NO_SPEECH_TIMEOUT_MS) {
                            return@withContext VoiceListenOutcome.Failure(VoiceListenError.NothingHeard)
                        }
                        if (speechDurationMs >= MIN_SPEECH_MS && silenceAfterSpeechMs >= TRAILING_SILENCE_MS) {
                            break
                        }
                        if (elapsedMs >= TOTAL_LISTEN_TIMEOUT_MS) {
                            if (!heardSpeech) {
                                return@withContext VoiceListenOutcome.Failure(VoiceListenError.NothingHeard)
                            }
                            break
                        }
                    }
                } catch (t: CancellationException) {
                    throw t
                } catch (_: UnsatisfiedLinkError) {
                    return@withContext VoiceListenOutcome.Failure(VoiceListenError.RuntimeUnavailable)
                } catch (_: Throwable) {
                    return@withContext VoiceListenOutcome.Failure(VoiceListenError.NothingHeard)
                } finally {
                    try {
                        recorder.stop()
                    } catch (_: Throwable) {
                    }
                    try {
                        recorder.release()
                    } catch (_: Throwable) {
                    }
                }

                val rawText = try {
                    val json = JSONObject(recognizer.finalResult)
                    json.optString("text", "")
                } catch (_: Throwable) {
                    ""
                }

                val tokens = rawText
                    .split(Regex("\\s+"))
                    .map { ChessVoiceMoveParser.normalizeWord(it) }
                    .filter { it.isNotEmpty() && it != "[unk]" && it != "unk" }

                if (tokens.isEmpty()) {
                    VoiceListenOutcome.Failure(VoiceListenError.NothingHeard)
                } else {
                    VoiceListenOutcome.Success(tokens)
                }
            } finally {
                try {
                    recognizer.close()
                } catch (_: Throwable) {
                }
            }
        }

    fun close() {
        loadedLanguage = null
        try {
            loadedModel?.close()
        } catch (_: Throwable) {
        }
        loadedModel = null
    }

    private fun computeRms(samples: ShortArray, count: Int): Double {
        if (count <= 0) return 0.0
        var sumSquares = 0.0
        for (i in 0 until count) {
            val s = samples[i].toDouble()
            sumSquares += s * s
        }
        return sqrt(sumSquares / count.toDouble())
    }

    companion object {
        private const val SAMPLE_RATE = 16_000
        private const val SPEECH_RMS_THRESHOLD = 800.0
        private const val MIN_SPEECH_MS = 300L
        private const val TRAILING_SILENCE_MS = 1200L
        private const val NO_SPEECH_TIMEOUT_MS = 4000L
        private const val TOTAL_LISTEN_TIMEOUT_MS = 7000L
    }
}
