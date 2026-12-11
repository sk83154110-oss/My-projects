package com.accessible.chess

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Supported announcement languages (Hindi written in Devanagari script). */
enum class AppLanguage(val code: String, val displayLabel: String) {
    ENGLISH("en", "English"),
    HINDI("hi", "हिन्दी");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}

/** Represents one installed Android TextToSpeech engine. */
data class TtsEngineOption(
    val packageName: String,
    val label: String
)

/** Represents one installed TTS voice belonging to the currently selected engine. */
data class TtsVoiceOption(
    val name: String,
    val label: String,
    val languageCode: String,
    val supportsHindi: Boolean
)

/** Persists language, TTS engine, TTS voice, custom sound lists, and per-event sound choices. */
class SettingsStorage(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadLanguage(): AppLanguage = AppLanguage.fromCode(prefs.getString(KEY_LANGUAGE, AppLanguage.ENGLISH.code))

    fun saveLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.code).apply()
    }

    fun loadEnginePackage(): String? = prefs.getString(KEY_ENGINE_PACKAGE, null)?.takeIf { it.isNotBlank() }

    fun saveEnginePackage(packageName: String?) {
        prefs.edit().putString(KEY_ENGINE_PACKAGE, packageName.orEmpty()).apply()
    }

    fun loadVoiceName(): String? = prefs.getString(KEY_VOICE_NAME, null)?.takeIf { it.isNotBlank() }

    fun saveVoiceName(voiceName: String?) {
        prefs.edit().putString(KEY_VOICE_NAME, voiceName.orEmpty()).apply()
    }

    fun loadCustomSounds(): Map<SoundEvent, List<CustomSoundEntry>> {
        return SoundEvent.entries.associateWith { event -> loadCustomSoundsForEvent(event) }
    }

    fun loadCustomSoundsForEvent(event: SoundEvent): List<CustomSoundEntry> {
        val raw = prefs.getString("custom_sounds_${event.key}", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val uri = obj.optString("uri").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("name", "Custom audio file").ifBlank { "Custom audio file" }
                    add(CustomSoundEntry(id = id, uri = uri, displayName = name))
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun saveCustomSoundsForEvent(event: SoundEvent, entries: List<CustomSoundEntry>) {
        val arr = JSONArray()
        for (entry in entries) {
            arr.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("uri", entry.uri)
                    put("name", entry.displayName)
                }
            )
        }
        prefs.edit().putString("custom_sounds_${event.key}", arr.toString()).apply()
    }

    fun loadSoundChoices(): Map<SoundEvent, SoundChoice> {
        return SoundEvent.entries.associateWith { event -> loadSoundChoice(event) }
    }

    fun loadSoundChoice(event: SoundEvent): SoundChoice {
        val type = prefs.getString("sound_type_${event.key}", TYPE_BUILTIN)
        if (type == TYPE_CUSTOM) {
            val uri = prefs.getString("sound_uri_${event.key}", null)
            val id = prefs.getString("sound_id_${event.key}", null)?.takeIf { it.isNotBlank() } ?: uri
            val name = prefs.getString("sound_name_${event.key}", "Custom audio file").orEmpty()
            if (!uri.isNullOrBlank() && !id.isNullOrBlank()) {
                return SoundChoice.CustomFile(id = id, uri = uri, displayName = name)
            }
        }
        val index = prefs.getInt("sound_idx_${event.key}", 0).coerceIn(0, SoundChoice.BUILT_IN_COUNT - 1)
        return SoundChoice.BuiltIn(index)
    }

    fun saveSoundChoice(event: SoundEvent, choice: SoundChoice) {
        prefs.edit().apply {
            when (choice) {
                is SoundChoice.BuiltIn -> {
                    putString("sound_type_${event.key}", TYPE_BUILTIN)
                    putInt("sound_idx_${event.key}", choice.index.coerceIn(0, SoundChoice.BUILT_IN_COUNT - 1))
                    remove("sound_id_${event.key}")
                    remove("sound_uri_${event.key}")
                    remove("sound_name_${event.key}")
                }
                is SoundChoice.CustomFile -> {
                    putString("sound_type_${event.key}", TYPE_CUSTOM)
                    putString("sound_id_${event.key}", choice.id)
                    putString("sound_uri_${event.key}", choice.uri)
                    putString("sound_name_${event.key}", choice.displayName)
                }
            }
        }.apply()
    }

    /** Move explanations in Computer vs Computer mode default to ON. */
    fun loadMoveExplanationEnabled(): Boolean = prefs.getBoolean(KEY_MOVE_EXPLANATION, true)

    fun saveMoveExplanationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MOVE_EXPLANATION, enabled).apply()
    }

    // ------------------------------------------------------------------------
    // Background Music Settings Persistence
    // ------------------------------------------------------------------------

    fun loadBackgroundMusicEnabled(): Boolean = prefs.getBoolean(KEY_BG_MUSIC_ENABLED, false)

    fun saveBackgroundMusicEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BG_MUSIC_ENABLED, enabled).apply()
    }

    fun loadBackgroundMusicVolume(): Int =
        prefs.getInt(KEY_BG_MUSIC_VOLUME, BackgroundMusicPlayer.DEFAULT_VOLUME)
            .coerceIn(BackgroundMusicPlayer.MIN_VOLUME, BackgroundMusicPlayer.MAX_VOLUME)

    fun saveBackgroundMusicVolume(volume: Int) {
        val clamped = volume.coerceIn(BackgroundMusicPlayer.MIN_VOLUME, BackgroundMusicPlayer.MAX_VOLUME)
        prefs.edit().putInt(KEY_BG_MUSIC_VOLUME, clamped).apply()
    }

    fun loadBackgroundMusicTrackId(): String? =
        prefs.getString(KEY_BG_MUSIC_TRACK_ID, null)?.takeIf { it.isNotBlank() }

    fun saveBackgroundMusicTrackId(trackId: String?) {
        prefs.edit().putString(KEY_BG_MUSIC_TRACK_ID, trackId.orEmpty()).apply()
    }

    fun loadBackgroundMusicTracks(): List<CustomSoundEntry> {
        val raw = prefs.getString(KEY_BG_MUSIC_TRACKS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val uri = obj.optString("uri").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("name", "Music track").ifBlank { "Music track" }
                    add(CustomSoundEntry(id = id, uri = uri, displayName = name))
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun saveBackgroundMusicTracks(entries: List<CustomSoundEntry>) {
        val arr = JSONArray()
        for (entry in entries) {
            arr.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("uri", entry.uri)
                    put("name", entry.displayName)
                }
            )
        }
        prefs.edit().putString(KEY_BG_MUSIC_TRACKS, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "accessible_chess_settings"
        private const val KEY_LANGUAGE = "announcement_language"
        private const val KEY_ENGINE_PACKAGE = "tts_engine_package"
        private const val KEY_VOICE_NAME = "tts_voice_name"
        private const val KEY_MOVE_EXPLANATION = "move_explanation_enabled"
        private const val KEY_BG_MUSIC_ENABLED = "bg_music_enabled"
        private const val KEY_BG_MUSIC_VOLUME = "bg_music_volume"
        private const val KEY_BG_MUSIC_TRACK_ID = "bg_music_track_id"
        private const val KEY_BG_MUSIC_TRACKS = "bg_music_tracks"
        private const val TYPE_BUILTIN = "builtin"
        private const val TYPE_CUSTOM = "custom"
    }
}

/**
 * Centralized English and Hindi (Devanagari) announcement strings.
 * When Hindi is active and supported by the selected TTS voice, every game announcement uses Hindi.
 */
object ChessStrings {

    private val HINDI_FILES = arrayOf("ए", "बी", "सी", "डी", "ई", "एफ़", "जी", "एच")

    /** Returns true when a chess piece is grammatically feminine in Hindi (only the queen). */
    fun isFeminineHindi(type: PieceType): Boolean = type == PieceType.QUEEN

    /** Side name in nominative (doer) form: "सफ़ेद" / "काला". */
    fun colorName(color: PieceColor, lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> color.label
        AppLanguage.HINDI -> if (color == PieceColor.WHITE) "सफ़ेद" else "काला"
    }

    /** Side name in Hindi oblique form before postpositions (को, की, का, के, ने, पर) and oblique nouns. */
    fun colorOblique(color: PieceColor, lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> color.label
        AppLanguage.HINDI -> if (color == PieceColor.WHITE) "सफ़ेद" else "काले"
    }

    fun colorCapitalized(color: PieceColor, lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> color.capitalized()
        AppLanguage.HINDI -> colorName(color, lang)
    }

    fun colorPossessive(color: PieceColor, lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "${color.label}'s"
        AppLanguage.HINDI -> "${colorOblique(color, lang)} की"
    }

    fun pieceTypeName(type: PieceType, lang: AppLanguage, plural: Boolean = false): String = when (lang) {
        AppLanguage.ENGLISH -> if (plural) type.pluralLabel else type.label
        AppLanguage.HINDI -> when (type) {
            PieceType.KING -> "राजा"
            PieceType.QUEEN -> if (plural) "रानियाँ" else "रानी"
            PieceType.ROOK -> "हाथी"
            PieceType.BISHOP -> "ऊँट"
            PieceType.KNIGHT -> if (plural) "घोड़े" else "घोड़ा"
            PieceType.PAWN -> if (plural) "प्यादे" else "प्यादा"
        }
    }

    /** Singular Hindi piece noun in oblique form before postpositions (को, पर, ने, की, के). */
    fun pieceTypeObliqueHindi(type: PieceType): String = when (type) {
        PieceType.KING -> "राजा"
        PieceType.QUEEN -> "रानी"
        PieceType.ROOK -> "हाथी"
        PieceType.BISHOP -> "ऊँट"
        PieceType.KNIGHT -> "घोड़े"
        PieceType.PAWN -> "प्यादे"
    }

    /** Nominative piece name with gender-matched Hindi color ("काली रानी", "काला घोड़ा", "सफ़ेद रानी"). */
    fun pieceName(piece: Piece, lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "${colorName(piece.color, lang)} ${pieceTypeName(piece.type, lang)}"
        AppLanguage.HINDI -> {
            val colorWord = if (piece.color == PieceColor.BLACK && isFeminineHindi(piece.type)) {
                "काली"
            } else {
                colorName(piece.color, lang)
            }
            "$colorWord ${pieceTypeName(piece.type, lang)}"
        }
    }

    /** Oblique Hindi piece name before postpositions ("काले घोड़े", "काले प्यादे", "काली रानी", "सफ़ेद राजा"). */
    fun pieceNameObliqueHindi(piece: Piece): String {
        return if (isFeminineHindi(piece.type)) {
            val colorWord = if (piece.color == PieceColor.WHITE) "सफ़ेद" else "काली"
            "$colorWord रानी"
        } else {
            "${colorOblique(piece.color, AppLanguage.HINDI)} ${pieceTypeObliqueHindi(piece.type)}"
        }
    }

    fun squareSpoken(square: Square, lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> square.toSpoken()
        AppLanguage.HINDI -> "${HINDI_FILES[square.file]} ${square.rankNumber}"
    }

    fun difficultyName(difficulty: AiDifficulty, lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> difficulty.label
        AppLanguage.HINDI -> when (difficulty) {
            AiDifficulty.EASY -> "आसान"
            AiDifficulty.MEDIUM -> "मध्यम"
            AiDifficulty.HARD -> "कठिन"
        }
    }

    fun turnToMove(color: PieceColor, lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "${color.capitalized()} to move."
        AppLanguage.HINDI -> "अब ${colorPossessive(color, lang)} चाल है।"
    }

    fun twoPlayersStart(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Two players. New game. White to move."
        AppLanguage.HINDI -> "दो खिलाड़ी। नया खेल। अब सफ़ेद की चाल है।"
    }

    fun vsComputerStart(humanColor: PieceColor, difficulty: AiDifficulty, lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH ->
            "Play versus computer, ${difficulty.label}. You play ${humanColor.label}. White to move."
        AppLanguage.HINDI ->
            "कंप्यूटर के साथ खेल, ${difficultyName(difficulty, lang)} स्तर। आप ${colorName(humanColor, lang)} खेल रहे हैं। अब सफ़ेद की चाल है।"
    }

    fun demoStarted(level: Int, userSide: PieceColor, lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH ->
            "Computer vs Computer, Level $level. You chose ${userSide.label}. White to move."
        AppLanguage.HINDI ->
            "Computer vs Computer, Level $level। आपने ${colorName(userSide, lang)} चुना। अब सफ़ेद की चाल है।"
    }

    fun patternDemoStarted(pattern: DemoPattern, userSide: PieceColor, turn: PieceColor, lang: AppLanguage): String = when (pattern) {
        DemoPattern.CHECKMATE -> when (lang) {
            AppLanguage.ENGLISH -> "Checkmate demo started. You chose ${userSide.label}. ${turn.capitalized()} to move."
            AppLanguage.HINDI -> "शह और मात डेमो शुरू हुआ। आपने ${colorName(userSide, lang)} चुना। ${turnToMove(turn, lang)}"
        }
        DemoPattern.STALEMATE -> when (lang) {
            AppLanguage.ENGLISH -> "Stalemate demo started. You chose ${userSide.label}. ${turn.capitalized()} to move."
            AppLanguage.HINDI -> "स्टेलमेट डेमो शुरू हुआ। आपने ${colorName(userSide, lang)} चुना। ${turnToMove(turn, lang)}"
        }
        DemoPattern.DRAW -> when (lang) {
            AppLanguage.ENGLISH -> "Draw demo started. You chose ${userSide.label}. ${turn.capitalized()} to move."
            AppLanguage.HINDI -> "ड्रॉ डेमो शुरू हुआ। आपने ${colorName(userSide, lang)} चुना। ${turnToMove(turn, lang)}"
        }
        DemoPattern.EN_PASSANT -> when (lang) {
            AppLanguage.ENGLISH ->
                "En passant demo started. Watch the enemy pawn move two squares beside the pawn to set up en passant. ${turn.capitalized()} to move."
            AppLanguage.HINDI ->
                "एन पासां डेमो शुरू हुआ। देखें कैसे विपक्षी प्यादा दो खाने आगे आकर बगल में रुकता है और एन पासां बनता है। ${turnToMove(turn, lang)}"
        }
    }

    fun enPassantDemoSetupSuffix(capturingColor: PieceColor, lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH ->
            "The pawn moved two squares and landed beside ${capturingColor.label}'s pawn. En passant capture is now legal on the very next move."
        AppLanguage.HINDI ->
            "प्यादा दो खाने आगे चलकर ${colorOblique(capturingColor, lang)} प्यादे के ठीक बगल में रुका। अब अगली ही चाल में एन पासां से मारना वैध है।"
    }

    fun enPassantDemoCaptureSuffix(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "That was an en passant capture!"
        AppLanguage.HINDI -> "यह एन पासां चाल से मारना था!"
    }

    fun demoPaused(turn: PieceColor, lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Demo paused. ${turn.capitalized()} to move. You can move any piece or tap Resume demo."
        AppLanguage.HINDI -> "डेमो रुक गया। ${turnToMove(turn, lang)} आप कोई भी मोहरा चल सकते हैं या डेमो फिर शुरू करें।"
    }

    fun demoResumed(turn: PieceColor, lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Demo resumed. ${turn.capitalized()} to move."
        AppLanguage.HINDI -> "डेमो फिर से शुरू हुआ। ${turnToMove(turn, lang)}"
    }

    fun demoStopped(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Demo stopped."
        AppLanguage.HINDI -> "डेमो समाप्त हुआ।"
    }

    fun demoAlreadyStopped(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Demo is already stopped."
        AppLanguage.HINDI -> "डेमो पहले से रुका हुआ है।"
    }

    fun demoRunningTapHint(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Demo is running. Tap Pause demo to move a piece."
        AppLanguage.HINDI -> "डेमो चल रहा है। मोहरा चलने के लिए पॉज़ डेमो दबाएं।"
    }

    fun demoStoppedTapHint(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Demo stopped. Tap New game or Menu."
        AppLanguage.HINDI -> "डेमो रुका है। नया खेल या मेनू चुनें।"
    }

    fun waitForComputer(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Wait for the computer to move."
        AppLanguage.HINDI -> "कंप्यूटर की चाल की प्रतीक्षा करें।"
    }

    fun waitForReply(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Wait for the opponent's reply."
        AppLanguage.HINDI -> "प्रतिद्वंदी की चाल की प्रतीक्षा करें।"
    }

    fun emptySquare(square: Square, turn: PieceColor, lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "${square.toSpoken()} is empty. ${turn.capitalized()} to move."
        AppLanguage.HINDI -> "${squareSpoken(square, lang)} खाली है। ${turnToMove(turn, lang)}"
    }

    fun wrongTurnPiece(square: Square, piece: Piece, turn: PieceColor, lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH ->
            "Illegal move. ${square.toSpoken()} has a ${piece.spokenName()}. It is ${turn.label}'s turn."
        AppLanguage.HINDI ->
            "अवैध चाल। ${squareSpoken(square, lang)} पर ${pieceName(piece, lang)} है। अभी ${colorPossessive(turn, lang)} चाल है।"
    }

    fun pieceSelected(piece: Piece, square: Square, legalTargetCount: Int, lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> {
            val moves = when (legalTargetCount) {
                0 -> "No legal moves."
                1 -> "1 legal move."
                else -> "$legalTargetCount legal moves."
            }
            "${piece.spokenName().replaceFirstChar { it.uppercase() }} on ${square.toSpoken()} selected. $moves"
        }
        AppLanguage.HINDI -> {
            val moves = when (legalTargetCount) {
                0 -> "कोई वैध चाल नहीं।"
                1 -> "1 वैध चाल।"
                else -> "$legalTargetCount वैध चालें।"
            }
            val selectedVerb = if (isFeminineHindi(piece.type)) "चुनी गई" else "चुना गया"
            "${squareSpoken(square, lang)} पर ${pieceName(piece, lang)} $selectedVerb। $moves"
        }
    }

    fun pieceDeselected(piece: Piece?, square: Square, lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> {
            val name = piece?.spokenName()?.replaceFirstChar { it.uppercase() } ?: "Piece"
            "$name on ${square.toSpoken()} deselected."
        }
        AppLanguage.HINDI -> {
            val name = if (piece != null) pieceName(piece, lang) else "मोहरा"
            val deselectedVerb = if (piece != null && isFeminineHindi(piece.type)) "हटाई गई" else "हटाया गया"
            "${squareSpoken(square, lang)} से $name $deselectedVerb।"
        }
    }

    fun promotionPrompt(square: Square, lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Pawn promotion on ${square.toSpoken()}. Choose queen, rook, bishop, or knight."
        AppLanguage.HINDI -> "${squareSpoken(square, lang)} पर प्यादा प्रमोशन। रानी, हाथी, ऊँट या घोड़ा चुनें।"
    }

    fun promotionCanceled(turn: PieceColor, lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Promotion canceled. ${turn.capitalized()} to move."
        AppLanguage.HINDI -> "प्रमोशन रद्द किया गया। ${turnToMove(turn, lang)}"
    }

    fun undoNotAvailableInDemo(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Undo is not available in demo mode."
        AppLanguage.HINDI -> "डेमो में चाल वापस नहीं ली जा सकती।"
    }

    fun nothingToUndo(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Nothing to undo."
        AppLanguage.HINDI -> "वापस लेने के लिए कोई चाल नहीं है।"
    }

    fun moveUndone(restored: ChessState, lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> {
            val suffix = if (restored.status is GameStatus.Check) {
                "${restored.turn.capitalized()} is in check."
            } else {
                "${restored.turn.capitalized()} to move."
            }
            "Move undone. $suffix"
        }
        AppLanguage.HINDI -> {
            val suffix = if (restored.status is GameStatus.Check) {
                "${colorName(restored.turn, lang)} राजा शह में है।"
            } else {
                turnToMove(restored.turn, lang)
            }
            "चाल वापस ली गई। $suffix"
        }
    }

    fun yourKingInCheck(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Your king is in check."
        AppLanguage.HINDI -> "आपका राजा शह में है।"
    }

    fun gameAlreadyOver(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Illegal move. The game is already over."
        AppLanguage.HINDI -> "अवैध चाल। खेल पहले ही समाप्त हो चुका है।"
    }

    fun puzzleAlreadySolved(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Puzzle already solved. Tap Next puzzle."
        AppLanguage.HINDI -> "पहेली पहले ही हल हो चुकी है। अगली पहेली दबाएं।"
    }

    fun puzzleSolvedSuffix(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Puzzle solved!"
        AppLanguage.HINDI -> "पहेली हल हुई!"
    }

    fun puzzleGoodMovePrefix(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Good move!"
        AppLanguage.HINDI -> "बढ़िया चाल!"
    }

    fun puzzleFindCheckmateSuffix(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Find checkmate."
        AppLanguage.HINDI -> "अब शह और मात दें।"
    }

    fun puzzleWrongMove(move: ChessMove, remainingMoves: Int, lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> {
            val goal = if (remainingMoves == 1) "is not checkmate" else "does not force checkmate in two"
            val actor = move.piece.spokenName().replaceFirstChar { it.uppercase() }
            "Wrong move. $actor ${move.from.toSpoken()} to ${move.to.toSpoken()} $goal. Try again or tap Hint."
        }
        AppLanguage.HINDI -> {
            val goal = if (remainingMoves == 1) "से शह और मात नहीं हुई" else "से दो चाल में शह और मात नहीं बनी"
            "गलत चाल। ${pieceName(move.piece, lang)} ${squareSpoken(move.from, lang)} से ${squareSpoken(move.to, lang)} $goal। फिर कोशिश करें या संकेत लें।"
        }
    }

    fun puzzleHint(piece: Piece, from: Square, lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Hint. Move your ${piece.spokenName()} on ${from.toSpoken()}."
        AppLanguage.HINDI -> {
            val possessive = if (isFeminineHindi(piece.type)) "अपनी" else "अपना"
            "संकेत। ${squareSpoken(from, lang)} पर $possessive ${pieceName(piece, lang)} चलें।"
        }
    }

    /** Formats a live-game hint suggestion with Latin coordinates and the position-based reason. */
    fun liveGameHint(
        move: ChessMove,
        nextState: ChessState,
        reason: String,
        lang: AppLanguage
    ): String {
        val fromSq = move.from.toAlgebraic()
        val toSq = move.to.toAlgebraic()
        return when (lang) {
            AppLanguage.ENGLISH -> {
                val movePhrase = buildString {
                    when {
                        move.isCastleKingSide -> append("Castle kingside, king $fromSq to $toSq")
                        move.isCastleQueenSide -> append("Castle queenside, king $fromSq to $toSq")
                        else -> append("Move ${move.piece.type.label} from $fromSq to $toSq")
                    }
                    if (move.capturedPiece != null) {
                        append(", captures ${move.capturedPiece.spokenName()}")
                        if (move.isEnPassant) append(" en passant")
                    }
                    if (move.promotion != null) {
                        append(", promotes to ${move.promotion.label}")
                    }
                    append(".")
                }
                val statusSuffix = when (nextState.status) {
                    is GameStatus.Checkmate -> " Checkmate!"
                    is GameStatus.Check -> " Check!"
                    else -> ""
                }
                "Suggestion. $movePhrase$statusSuffix $reason"
            }
            AppLanguage.HINDI -> {
                val movePhrase = buildString {
                    when {
                        move.isCastleKingSide -> append("राजा की तरफ़ कैसलिंग करें, राजा $fromSq से $toSq चलें")
                        move.isCastleQueenSide -> append("रानी की तरफ़ कैसलिंग करें, राजा $fromSq से $toSq चलें")
                        else -> append("${pieceTypeName(move.piece.type, lang)} $fromSq से $toSq चलें")
                    }
                    if (move.capturedPiece != null) {
                        append(", ${pieceNameObliqueHindi(move.capturedPiece)} को मारें")
                        if (move.isEnPassant) append(" एन पासां से")
                    }
                    if (move.promotion != null) {
                        append(", ${pieceTypeName(move.promotion, lang)} बनाएं")
                    }
                    append("।")
                }
                val statusSuffix = when (nextState.status) {
                    is GameStatus.Checkmate -> " शह और मात!"
                    is GameStatus.Check -> " शह!"
                    else -> ""
                }
                "सुझाव। $movePhrase$statusSuffix $reason"
            }
        }
    }

    fun noHintAvailable(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "No hint available."
        AppLanguage.HINDI -> "कोई संकेत उपलब्ध नहीं है।"
    }

    /** Sample utterance played by the "Play sample" button in Settings. */
    fun voiceSample(language: AppLanguage, supportsHindi: Boolean): String {
        return if (language == AppLanguage.HINDI && supportsHindi) {
            "नमस्ते, सफ़ेद घोड़ा ई 4 से एफ़ 6। यह चुनी गई आवाज़ का नमूना है।"
        } else {
            "Hello, white knight e 4 to f 6. This is a sample of your selected voice."
        }
    }

    fun formatMoveAnnouncement(
        move: ChessMove,
        nextState: ChessState,
        lang: AppLanguage,
        includeTurnSuffix: Boolean = true
    ): String = when (lang) {
        AppLanguage.ENGLISH -> {
            val movePhrase = buildString {
                val actor = move.piece.spokenName().replaceFirstChar { it.uppercase() }
                when {
                    move.isCastleKingSide ->
                        append("${move.piece.color.capitalized()} castles kingside, king ${move.from.toSpoken()} to ${move.to.toSpoken()}")
                    move.isCastleQueenSide ->
                        append("${move.piece.color.capitalized()} castles queenside, king ${move.from.toSpoken()} to ${move.to.toSpoken()}")
                    else ->
                        append("$actor ${move.from.toSpoken()} to ${move.to.toSpoken()}")
                }
                if (move.capturedPiece != null) {
                    append(", captures ${move.capturedPiece.spokenName()}")
                    if (move.isEnPassant) append(" en passant")
                }
                if (move.promotion != null) {
                    append(", promotes to ${move.promotion.label}")
                }
                append(".")
            }
            val statusPhrase = when (val status = nextState.status) {
                is GameStatus.Checkmate -> "Checkmate! ${status.winner.capitalized()} wins."
                is GameStatus.Stalemate -> "Stalemate. The game is a draw."
                is GameStatus.DrawInsufficientMaterial -> "Draw by insufficient material."
                is GameStatus.DrawFiftyMove -> "Draw by the fifty move rule."
                is GameStatus.Check -> if (includeTurnSuffix) {
                    "Check! ${nextState.turn.capitalized()} to move."
                } else {
                    "Check!"
                }
                is GameStatus.Active -> if (includeTurnSuffix) {
                    "${nextState.turn.capitalized()} to move."
                } else {
                    ""
                }
            }
            if (statusPhrase.isNotEmpty()) "$movePhrase $statusPhrase" else movePhrase
        }
        AppLanguage.HINDI -> {
            val movePhrase = buildString {
                val actor = pieceName(move.piece, lang)
                val fromSq = squareSpoken(move.from, lang)
                val toSq = squareSpoken(move.to, lang)
                when {
                    move.isCastleKingSide ->
                        append("${colorOblique(move.piece.color, lang)} ने राजा की तरफ़ कैसलिंग की, राजा $fromSq से $toSq")
                    move.isCastleQueenSide ->
                        append("${colorOblique(move.piece.color, lang)} ने रानी की तरफ़ कैसलिंग की, राजा $fromSq से $toSq")
                    else ->
                        append("$actor $fromSq से $toSq")
                }
                if (move.capturedPiece != null) {
                    append(", ${pieceNameObliqueHindi(move.capturedPiece)} को मारा")
                    if (move.isEnPassant) append(" एन पासां से")
                }
                if (move.promotion != null) {
                    val becameVerb = if (isFeminineHindi(move.promotion)) "बनी" else "बना"
                    append(", ${pieceTypeName(move.promotion, lang)} $becameVerb")
                }
                append("।")
            }
            val statusPhrase = when (val status = nextState.status) {
                is GameStatus.Checkmate -> "शह और मात! ${colorName(status.winner, lang)} जीता।"
                is GameStatus.Stalemate -> "स्टेलमेट। खेल बराबरी पर छूटा।"
                is GameStatus.DrawInsufficientMaterial -> "अपर्याप्त मोहरों के कारण ड्रॉ।"
                is GameStatus.DrawFiftyMove -> "पचास चाल नियम से ड्रॉ।"
                is GameStatus.Check -> if (includeTurnSuffix) {
                    "शह! ${turnToMove(nextState.turn, lang)}"
                } else {
                    "शह!"
                }
                is GameStatus.Active -> if (includeTurnSuffix) {
                    turnToMove(nextState.turn, lang)
                } else {
                    ""
                }
            }
            if (statusPhrase.isNotEmpty()) "$movePhrase $statusPhrase" else movePhrase
        }
    }

    fun describePiecesForColor(state: ChessState, color: PieceColor, lang: AppLanguage): String {
        val grouped = linkedMapOf<PieceType, MutableList<Square>>()
        for (type in PieceType.entries) grouped[type] = mutableListOf()
        for (rank in 7 downTo 0) {
            for (file in 0..7) {
                val sq = Square(rank, file)
                val piece = state.pieceAt(sq)
                if (piece != null && piece.color == color) {
                    grouped[piece.type]?.add(sq)
                }
            }
        }
        return when (lang) {
            AppLanguage.ENGLISH -> {
                val parts = mutableListOf("${color.capitalized()} pieces.")
                for ((type, squares) in grouped) {
                    if (squares.isEmpty()) continue
                    val coords = squares.joinToString(", ") { it.toSpoken() }
                    val label = if (squares.size == 1) {
                        type.label.replaceFirstChar { it.uppercase() }
                    } else {
                        type.pluralLabel.replaceFirstChar { it.uppercase() }
                    }
                    parts.add("$label on $coords.")
                }
                parts.joinToString(" ")
            }
            AppLanguage.HINDI -> {
                val parts = mutableListOf("${colorOblique(color, lang)} मोहरे।")
                for ((type, squares) in grouped) {
                    if (squares.isEmpty()) continue
                    val coords = squares.joinToString(", ") { squareSpoken(it, lang) }
                    val label = pieceTypeName(type, lang, plural = squares.size > 1)
                    parts.add("$label $coords पर।")
                }
                parts.joinToString(" ")
            }
        }
    }

    fun puzzleStartAnnouncement(
        puzzle: ChessPuzzle,
        index: Int,
        total: Int,
        state: ChessState,
        lang: AppLanguage
    ): String {
        val whitePieces = describePiecesForColor(state, PieceColor.WHITE, lang)
        val blackPieces = describePiecesForColor(state, PieceColor.BLACK, lang)
        return when (lang) {
            AppLanguage.ENGLISH -> {
                val mateLabel = if (puzzle.mateIn == 1) "Mate in 1" else "Mate in 2"
                "Puzzle ${index + 1} of $total. ${puzzle.title}. $mateLabel. " +
                    "${state.turn.capitalized()} to move. $whitePieces $blackPieces Find the winning move."
            }
            AppLanguage.HINDI -> {
                val mateLabel = if (puzzle.mateIn == 1) "1 चाल में शह और मात" else "2 चाल में शह और मात"
                "पहेली ${index + 1}, कुल $total। $mateLabel। ${turnToMove(state.turn, lang)} $whitePieces $blackPieces जीतने वाली चाल खोजें।"
            }
        }
    }

    fun updateLatestVersionAnnouncement(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "You are on the latest version"
        AppLanguage.HINDI -> "आपके पास नवीनतम वर्ज़न है"
    }

    fun updateAvailableAnnouncement(versionName: String, lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Update available, version $versionName"
        AppLanguage.HINDI -> "नया अपडेट उपलब्ध है, वर्ज़न $versionName"
    }

    fun updateCheckFailedAnnouncement(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Could not check for updates"
        AppLanguage.HINDI -> "अपडेट की जांच नहीं हो सकी"
    }
}
