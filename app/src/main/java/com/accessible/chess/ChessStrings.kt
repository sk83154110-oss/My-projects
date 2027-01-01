package com.accessible.chess

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

import java.util.Locale
import kotlin.math.roundToInt

/**
 * Supported announcement languages: English US, English UK, English India, and Hindi (Devanagari).
 * No other English regional variants are offered.
 */
enum class AppLanguage(
    val code: String,
    val displayLabel: String,
    val languageTag: String
) {
    ENGLISH_US("en-US", "English US", "en-US"),
    ENGLISH_UK("en-GB", "English UK", "en-GB"),
    ENGLISH_INDIA("en-IN", "English India", "en-IN"),
    HINDI("hi", "हिन्दी", "hi-IN");

    val isEnglish: Boolean
        get() = this != HINDI

    val isHindi: Boolean
        get() = this == HINDI

    fun toLocale(): Locale = Locale.forLanguageTag(languageTag)

    companion object {
        fun fromCode(code: String?): AppLanguage = when (
            code?.trim()?.lowercase(Locale.ROOT)?.replace('_', '-')
        ) {
            "en-us", "en", "eng-us", "eng-usa" -> ENGLISH_US
            "en-gb", "en-uk", "eng-gb", "eng-gbr" -> ENGLISH_UK
            "en-in", "eng-in", "eng-ind" -> ENGLISH_INDIA
            "hi", "hi-in", "hin", "hin-in", "hin-ind" -> HINDI
            else -> ENGLISH_US
        }
    }
}

/** Represents one installed Android TextToSpeech engine and the app languages it can speak. */
data class TtsEngineOption(
    val packageName: String,
    val label: String,
    val supportedLanguages: Set<AppLanguage> = AppLanguage.entries.toSet()
)

/** Represents one installed TTS voice belonging to the currently selected engine. */
data class TtsVoiceOption(
    val name: String,
    val label: String,
    val languageCode: String,
    val supportsHindi: Boolean
)

/** App-only TTS speech rate configuration (0.5x to 2.0x in 0.1 steps; 1.0 is normal speed). */
object SpeechRateConfig {
    const val MIN_RATE = 0.5f
    const val MAX_RATE = 2.0f
    const val DEFAULT_RATE = 1.0f
    const val STEP = 0.1f
    const val SLIDER_STEPS = 14 // 16 discrete positions: 0.5, 0.6, ..., 2.0

    fun normalize(rate: Float): Float {
        if (!rate.isFinite()) return DEFAULT_RATE
        return (rate * 10f).roundToInt().coerceIn(5, 20) / 10f
    }

    fun formatValue(rate: Float): String = String.format(Locale.US, "%.1f", normalize(rate))

    fun formatStateDescription(rate: Float): String {
        val normalized = normalize(rate)
        val formatted = formatValue(normalized)
        return if (normalized == DEFAULT_RATE) "$formatted, normal speed" else formatted
    }
}

/** Persists language, TTS engine, TTS voice, app-only speech rate, custom sound lists, per-event sound choices/switches, and speech part toggles. */
class SettingsStorage(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadLanguage(): AppLanguage = AppLanguage.fromCode(prefs.getString(KEY_LANGUAGE, AppLanguage.ENGLISH_US.code))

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

    fun loadSoundChoices(): Map<SoundEvent, SoundChoice?> {
        return SoundEvent.entries.associateWith { event -> loadSoundChoice(event) }
    }

    fun loadSoundChoice(event: SoundEvent): SoundChoice? {
        val type = prefs.getString("sound_type_${event.key}", TYPE_BUILTIN)
        if (type == TYPE_NONE) {
            return null
        }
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

    fun saveSoundChoice(event: SoundEvent, choice: SoundChoice?) {
        prefs.edit().apply {
            when (choice) {
                null -> {
                    putString("sound_type_${event.key}", TYPE_NONE)
                    remove("sound_idx_${event.key}")
                    remove("sound_id_${event.key}")
                    remove("sound_uri_${event.key}")
                    remove("sound_name_${event.key}")
                }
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

    fun loadSoundEnabledStates(): Map<SoundEvent, Boolean> {
        return SoundEvent.entries.associateWith { event -> loadSoundEnabled(event) }
    }

    /** Existing game sounds stay ON by default unless explicitly turned off. */
    fun loadSoundEnabled(event: SoundEvent): Boolean =
        prefs.getBoolean("sound_enabled_${event.key}", true)

    fun saveSoundEnabled(event: SoundEvent, enabled: Boolean) {
        prefs.edit().putBoolean("sound_enabled_${event.key}", enabled).apply()
    }

    /** Move explanations in Computer vs Computer mode default to ON. */
    fun loadMoveExplanationEnabled(): Boolean = prefs.getBoolean(KEY_MOVE_EXPLANATION, true)

    fun saveMoveExplanationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MOVE_EXPLANATION, enabled).apply()
    }

    /**
     * Merged switch for speaking the move and its explanation (defaults to ON for new installs).
     * Migrates existing installs: OFF only when both previous switches were OFF; ON if either was ON.
     */
    fun loadMoveAndExplanationEnabled(): Boolean {
        if (prefs.contains(KEY_MOVE_AND_EXPLANATION)) {
            return prefs.getBoolean(KEY_MOVE_AND_EXPLANATION, true)
        }
        val hasLegacyMove = prefs.contains(KEY_LEGACY_MOVE_ANNOUNCEMENT)
        val hasLegacyDetail = prefs.contains(KEY_LEGACY_MOVE_EXPLANATION_DETAIL)
        if (!hasLegacyMove && !hasLegacyDetail) {
            return true
        }
        val legacyMove = prefs.getBoolean(KEY_LEGACY_MOVE_ANNOUNCEMENT, true)
        val legacyDetail = prefs.getBoolean(KEY_LEGACY_MOVE_EXPLANATION_DETAIL, true)
        return legacyMove || legacyDetail
    }

    fun saveMoveAndExplanationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MOVE_AND_EXPLANATION, enabled).apply()
    }

    /** Independent switch for speaking whose turn is next (defaults to ON). */
    fun loadTurnAnnouncementEnabled(): Boolean = prefs.getBoolean(KEY_TURN_ANNOUNCEMENT, true)

    fun saveTurnAnnouncementEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TURN_ANNOUNCEMENT, enabled).apply()
    }

    /** Independent switch for speaking the listening prompt before voice input (defaults to ON). */
    fun loadListeningAnnouncementEnabled(): Boolean =
        prefs.getBoolean(KEY_LISTENING_ANNOUNCEMENT, true)

    fun saveListeningAnnouncementEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LISTENING_ANNOUNCEMENT, enabled).apply()
    }

    /** Independent switch for speaking the "Heard:" prefix on recognised voice actions (defaults to ON). */
    fun loadRecognisedMoveAnnouncementEnabled(): Boolean =
        prefs.getBoolean(KEY_RECOGNISED_MOVE_ANNOUNCEMENT, true)

    fun saveRecognisedMoveAnnouncementEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_RECOGNISED_MOVE_ANNOUNCEMENT, enabled).apply()
    }

    /** Independent switch for speaking Learn practice MCQ questions and practical prompts (defaults to ON). */
    fun loadQuestionAnnouncementEnabled(): Boolean =
        prefs.getBoolean(KEY_QUESTION_ANNOUNCEMENT, true)

    fun saveQuestionAnnouncementEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_QUESTION_ANNOUNCEMENT, enabled).apply()
    }

    /** Independent switch for speaking Learn practice MCQ answer options (defaults to ON). */
    fun loadOptionsAnnouncementEnabled(): Boolean =
        prefs.getBoolean(KEY_OPTIONS_ANNOUNCEMENT, true)

    fun saveOptionsAnnouncementEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_OPTIONS_ANNOUNCEMENT, enabled).apply()
    }

    /** App-only TTS speech rate (0.5..2.0 in 0.1 steps; defaults to 1.0). */
    fun loadSpeechRate(): Float =
        SpeechRateConfig.normalize(prefs.getFloat(KEY_SPEECH_RATE, SpeechRateConfig.DEFAULT_RATE))

    fun saveSpeechRate(rate: Float) {
        prefs.edit().putFloat(KEY_SPEECH_RATE, SpeechRateConfig.normalize(rate)).apply()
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

    /** App-only background music audio ducking (defaults to ON). */
    fun loadBackgroundMusicDucking(): Boolean = prefs.getBoolean(KEY_BG_MUSIC_DUCKING, true)

    fun saveBackgroundMusicDucking(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BG_MUSIC_DUCKING, enabled).apply()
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

    // ------------------------------------------------------------------------
    // Default Chess Engine Persistence
    // ------------------------------------------------------------------------

    fun loadDefaultEngineChoice(): EngineChoice =
        EngineChoice.fromId(prefs.getString(KEY_DEFAULT_ENGINE_CHOICE, EngineChoice.CLASSIC.id))

    fun saveDefaultEngineChoice(choice: EngineChoice) {
        prefs.edit().putString(KEY_DEFAULT_ENGINE_CHOICE, choice.id).apply()
    }

    fun loadSeparateEnginesEnabled(): Boolean =
        prefs.getBoolean(KEY_SEPARATE_ENGINES, false)

    fun saveSeparateEnginesEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SEPARATE_ENGINES, enabled).apply()
    }

    fun loadWhiteEngineChoice(): EngineChoice {
        if (!prefs.contains(KEY_WHITE_ENGINE)) {
            return loadDefaultEngineChoice()
        }
        return EngineChoice.fromId(prefs.getString(KEY_WHITE_ENGINE, null))
    }

    fun saveWhiteEngineChoice(choice: EngineChoice) {
        prefs.edit().putString(KEY_WHITE_ENGINE, choice.id).apply()
    }

    fun loadBlackEngineChoice(): EngineChoice {
        if (!prefs.contains(KEY_BLACK_ENGINE)) {
            return loadDefaultEngineChoice()
        }
        return EngineChoice.fromId(prefs.getString(KEY_BLACK_ENGINE, null))
    }

    fun saveBlackEngineChoice(choice: EngineChoice) {
        prefs.edit().putString(KEY_BLACK_ENGINE, choice.id).apply()
    }

    fun loadVsComputerStockfishRating(): Int =
        StockfishRatings.normalize(
            prefs.getInt(KEY_VS_COMPUTER_STOCKFISH_RATING, StockfishRatings.DEFAULT_RATING)
        )

    fun saveVsComputerStockfishRating(rating: Int) {
        prefs.edit().putInt(KEY_VS_COMPUTER_STOCKFISH_RATING, StockfishRatings.normalize(rating)).apply()
    }

    fun loadWhiteStockfishRating(): Int =
        StockfishRatings.normalize(
            prefs.getInt(KEY_WHITE_STOCKFISH_RATING, StockfishRatings.DEFAULT_RATING)
        )

    fun saveWhiteStockfishRating(rating: Int) {
        prefs.edit().putInt(KEY_WHITE_STOCKFISH_RATING, StockfishRatings.normalize(rating)).apply()
    }

    fun loadBlackStockfishRating(): Int =
        StockfishRatings.normalize(
            prefs.getInt(KEY_BLACK_STOCKFISH_RATING, StockfishRatings.DEFAULT_RATING)
        )

    fun saveBlackStockfishRating(rating: Int) {
        prefs.edit().putInt(KEY_BLACK_STOCKFISH_RATING, StockfishRatings.normalize(rating)).apply()
    }

    fun loadVsComputerMaiaRating(): Int =
        MaiaRatings.normalize(
            prefs.getInt(KEY_VS_COMPUTER_MAIA_RATING, MaiaRatings.DEFAULT_RATING)
        )

    fun saveVsComputerMaiaRating(rating: Int) {
        prefs.edit().putInt(KEY_VS_COMPUTER_MAIA_RATING, MaiaRatings.normalize(rating)).apply()
    }

    fun loadWhiteMaiaRating(): Int =
        MaiaRatings.normalize(
            prefs.getInt(KEY_WHITE_MAIA_RATING, MaiaRatings.DEFAULT_RATING)
        )

    fun saveWhiteMaiaRating(rating: Int) {
        prefs.edit().putInt(KEY_WHITE_MAIA_RATING, MaiaRatings.normalize(rating)).apply()
    }

    fun loadBlackMaiaRating(): Int =
        MaiaRatings.normalize(
            prefs.getInt(KEY_BLACK_MAIA_RATING, MaiaRatings.DEFAULT_RATING)
        )

    fun saveBlackMaiaRating(rating: Int) {
        prefs.edit().putInt(KEY_BLACK_MAIA_RATING, MaiaRatings.normalize(rating)).apply()
    }

    fun loadVsComputerLeelaLevel(): Int =
        LeelaStrength.normalize(
            prefs.getInt(KEY_VS_COMPUTER_LEELA_LEVEL, LeelaStrength.DEFAULT_LEVEL)
        )

    fun saveVsComputerLeelaLevel(level: Int) {
        prefs.edit().putInt(KEY_VS_COMPUTER_LEELA_LEVEL, LeelaStrength.normalize(level)).apply()
    }

    fun loadWhiteLeelaLevel(): Int =
        LeelaStrength.normalize(
            prefs.getInt(KEY_WHITE_LEELA_LEVEL, LeelaStrength.DEFAULT_LEVEL)
        )

    fun saveWhiteLeelaLevel(level: Int) {
        prefs.edit().putInt(KEY_WHITE_LEELA_LEVEL, LeelaStrength.normalize(level)).apply()
    }

    fun loadBlackLeelaLevel(): Int =
        LeelaStrength.normalize(
            prefs.getInt(KEY_BLACK_LEELA_LEVEL, LeelaStrength.DEFAULT_LEVEL)
        )

    fun saveBlackLeelaLevel(level: Int) {
        prefs.edit().putInt(KEY_BLACK_LEELA_LEVEL, LeelaStrength.normalize(level)).apply()
    }

    fun loadLeelaActiveNetworkId(): String =
        prefs.getString(KEY_LEELA_ACTIVE_NETWORK_ID, LeelaNetwork.DEFAULT.id)
            ?.takeIf { it.isNotBlank() }
            ?: LeelaNetwork.DEFAULT.id

    fun saveLeelaActiveNetworkId(id: String) {
        val valid = LeelaNetwork.fromId(id)
        prefs.edit().putString(KEY_LEELA_ACTIVE_NETWORK_ID, valid.id).apply()
    }

    fun loadVoiceInputLanguage(): VoiceInputLanguage =
        VoiceInputLanguage.fromCode(prefs.getString(KEY_VOICE_INPUT_LANGUAGE, VoiceInputLanguage.HINDI.code))

    fun saveVoiceInputLanguage(language: VoiceInputLanguage) {
        prefs.edit().putString(KEY_VOICE_INPUT_LANGUAGE, language.code).apply()
    }

    fun loadMaiaActiveModelId(): String =
        prefs.getString(KEY_MAIA_ACTIVE_MODEL_ID, "").orEmpty()

    fun saveMaiaActiveModelId(id: String?) {
        prefs.edit().putString(KEY_MAIA_ACTIVE_MODEL_ID, id.orEmpty()).apply()
    }

    fun loadPlayerName(): String? = prefs.getString(KEY_PLAYER_NAME, null)?.takeIf { it.isNotBlank() }

    fun savePlayerName(name: String?) {
        prefs.edit().putString(KEY_PLAYER_NAME, name?.trim().orEmpty()).apply()
    }

    fun loadPlayerRating(): Int = prefs.getInt(KEY_PLAYER_RATING, 0).coerceAtLeast(0)

    fun savePlayerRating(rating: Int) {
        prefs.edit().putInt(KEY_PLAYER_RATING, PlayerRating.clamp(rating)).apply()
    }

    fun loadGamesPlayed(): Int = prefs.getInt(KEY_GAMES_PLAYED, 0).coerceAtLeast(0)

    fun saveGamesPlayed(count: Int) {
        prefs.edit().putInt(KEY_GAMES_PLAYED, count.coerceAtLeast(0)).apply()
    }

    fun loadGamesWon(): Int = prefs.getInt(KEY_GAMES_WON, 0).coerceAtLeast(0)

    fun saveGamesWon(count: Int) {
        prefs.edit().putInt(KEY_GAMES_WON, count.coerceAtLeast(0)).apply()
    }

    fun loadGamesDrawn(): Int = prefs.getInt(KEY_GAMES_DRAWN, 0).coerceAtLeast(0)

    fun saveGamesDrawn(count: Int) {
        prefs.edit().putInt(KEY_GAMES_DRAWN, count.coerceAtLeast(0)).apply()
    }

    fun loadDemoWhiteLevel(): Int =
        prefs.getInt(KEY_DEMO_WHITE_LEVEL, 1).coerceIn(1, 10)

    fun saveDemoWhiteLevel(level: Int) {
        prefs.edit().putInt(KEY_DEMO_WHITE_LEVEL, level.coerceIn(1, 10)).apply()
    }

    fun loadDemoBlackLevel(): Int =
        prefs.getInt(KEY_DEMO_BLACK_LEVEL, 1).coerceIn(1, 10)

    fun saveDemoBlackLevel(level: Int) {
        prefs.edit().putInt(KEY_DEMO_BLACK_LEVEL, level.coerceIn(1, 10)).apply()
    }

    /** Highest versionCode for which the update dialog has already been shown on this device. */
    fun loadLastShownUpdateVersionCode(): Long =
        prefs.getLong(KEY_LAST_SHOWN_UPDATE_VERSION_CODE, 0L).coerceAtLeast(0L)

    /** Stores the max of the existing value and [versionCode] so it never moves backward. */
    fun saveLastShownUpdateVersionCode(versionCode: Long) {
        val current = loadLastShownUpdateVersionCode()
        if (versionCode > current) {
            prefs.edit().putLong(KEY_LAST_SHOWN_UPDATE_VERSION_CODE, versionCode).apply()
        }
    }

    companion object {
        private const val PREFS_NAME = "accessible_chess_settings"
        private const val KEY_LANGUAGE = "announcement_language"
        private const val KEY_ENGINE_PACKAGE = "tts_engine_package"
        private const val KEY_VOICE_NAME = "tts_voice_name"
        private const val KEY_MOVE_EXPLANATION = "move_explanation_enabled"
        private const val KEY_MOVE_AND_EXPLANATION = "move_and_explanation_enabled"
        private const val KEY_LEGACY_MOVE_ANNOUNCEMENT = "move_announcement_enabled"
        private const val KEY_LEGACY_MOVE_EXPLANATION_DETAIL = "move_explanation_detail_enabled"
        private const val KEY_TURN_ANNOUNCEMENT = "turn_announcement_enabled"
        private const val KEY_LISTENING_ANNOUNCEMENT = "listening_announcement_enabled"
        private const val KEY_RECOGNISED_MOVE_ANNOUNCEMENT = "recognised_move_announcement_enabled"
        private const val KEY_QUESTION_ANNOUNCEMENT = "question_announcement_enabled"
        private const val KEY_OPTIONS_ANNOUNCEMENT = "options_announcement_enabled"
        private const val KEY_SPEECH_RATE = "speech_rate"
        private const val KEY_BG_MUSIC_ENABLED = "bg_music_enabled"
        private const val KEY_BG_MUSIC_VOLUME = "bg_music_volume"
        private const val KEY_BG_MUSIC_TRACK_ID = "bg_music_track_id"
        private const val KEY_BG_MUSIC_TRACKS = "bg_music_tracks"
        private const val KEY_BG_MUSIC_DUCKING = "bg_music_ducking"
        private const val KEY_DEFAULT_ENGINE_CHOICE = "default_engine_choice"
        private const val KEY_SEPARATE_ENGINES = "separate_engines_enabled"
        private const val KEY_WHITE_ENGINE = "white_engine_choice"
        private const val KEY_BLACK_ENGINE = "black_engine_choice"
        private const val KEY_VS_COMPUTER_STOCKFISH_RATING = "vs_computer_stockfish_rating"
        private const val KEY_WHITE_STOCKFISH_RATING = "white_stockfish_rating"
        private const val KEY_BLACK_STOCKFISH_RATING = "black_stockfish_rating"
        private const val KEY_VS_COMPUTER_MAIA_RATING = "vs_computer_maia_rating"
        private const val KEY_WHITE_MAIA_RATING = "white_maia_rating"
        private const val KEY_BLACK_MAIA_RATING = "black_maia_rating"
        private const val KEY_VS_COMPUTER_LEELA_LEVEL = "vs_computer_leela_level"
        private const val KEY_WHITE_LEELA_LEVEL = "white_leela_level"
        private const val KEY_BLACK_LEELA_LEVEL = "black_leela_level"
        private const val KEY_LEELA_ACTIVE_NETWORK_ID = "leela_active_network_id"
        private const val KEY_DEMO_WHITE_LEVEL = "demo_white_level"
        private const val KEY_DEMO_BLACK_LEVEL = "demo_black_level"
        private const val KEY_VOICE_INPUT_LANGUAGE = "voice_input_language"
        private const val KEY_MAIA_ACTIVE_MODEL_ID = "maia_active_model_id"
        private const val KEY_PLAYER_NAME = "player_name"
        private const val KEY_PLAYER_RATING = "player_rating"
        private const val KEY_GAMES_PLAYED = "games_played"
        private const val KEY_GAMES_WON = "games_won"
        private const val KEY_GAMES_DRAWN = "games_drawn"
        private const val KEY_LAST_SHOWN_UPDATE_VERSION_CODE = "last_shown_update_version_code"
        private const val TYPE_BUILTIN = "builtin"
        private const val TYPE_CUSTOM = "custom"
        private const val TYPE_NONE = "none"
    }
}

/**
 * Centralized English and Hindi (Devanagari) announcement strings.
 * When Hindi is active and supported by the selected TTS voice, every game announcement uses Hindi.
 */
object ChessStrings {

    /** The language of the app's own visible text: every label, heading and dialog. All visible
     *  labels are English today, so this is ENGLISH_US. Visible dialog text follows this constant,
     *  never the announcement language; spoken lines keep following [AppLanguage]. */
    val UI_LANGUAGE: AppLanguage = AppLanguage.ENGLISH_US

    private val HINDI_FILES = arrayOf("ए", "बी", "सी", "डी", "ई", "एफ़", "जी", "एच")
    private val HINDI_RANKS = arrayOf("एक", "दो", "तीन", "चार", "पांच", "छह", "सात", "आठ")

    /** Returns true when a chess piece is grammatically feminine in Hindi (only the queen). */
    fun isFeminineHindi(type: PieceType): Boolean = type == PieceType.QUEEN

    /** Side name in nominative (doer) form: "सफ़ेद" / "काला". */
    fun colorName(color: PieceColor, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> if (color == PieceColor.WHITE) "सफ़ेद" else "काला"
        else -> color.label
    }

    /** Side name in Hindi oblique form before postpositions (को, की, का, के, ने, पर) and oblique nouns. */
    fun colorOblique(color: PieceColor, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> if (color == PieceColor.WHITE) "सफ़ेद" else "काले"
        else -> color.label
    }

    fun colorCapitalized(color: PieceColor, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> colorName(color, lang)
        else -> color.capitalized()
    }

    fun colorPossessive(color: PieceColor, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "${colorOblique(color, lang)} की"
        else -> "${color.label}'s"
    }

    fun pieceTypeName(type: PieceType, lang: AppLanguage, plural: Boolean = false): String = when (lang) {
        AppLanguage.HINDI -> when (type) {
            PieceType.KING -> "राजा"
            PieceType.QUEEN -> if (plural) "रानियाँ" else "रानी"
            PieceType.ROOK -> "हाथी"
            PieceType.BISHOP -> "ऊँट"
            PieceType.KNIGHT -> if (plural) "घोड़े" else "घोड़ा"
            PieceType.PAWN -> if (plural) "प्यादे" else "प्यादा"
        }
        else -> if (plural) type.pluralLabel else type.label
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
        AppLanguage.HINDI -> {
            val colorWord = if (piece.color == PieceColor.BLACK && isFeminineHindi(piece.type)) {
                "काली"
            } else {
                colorName(piece.color, lang)
            }
            "$colorWord ${pieceTypeName(piece.type, lang)}"
        }
        else -> "${colorName(piece.color, lang)} ${pieceTypeName(piece.type, lang)}"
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
        AppLanguage.HINDI -> "${HINDI_FILES[square.file]} ${square.rankNumber}"
        else -> square.toSpoken()
    }

    /** Spoken Hindi square using Devanagari number words, e.g. A5 -> "ए पांच", E2 -> "ई दो". */
    fun squareSpokenHindiWords(square: Square): String =
        "${HINDI_FILES[square.file]} ${HINDI_RANKS[square.rank]}"

    fun difficultyName(difficulty: AiDifficulty, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> when (difficulty) {
            AiDifficulty.EASY -> "आसान"
            AiDifficulty.MEDIUM -> "मध्यम"
            AiDifficulty.HARD -> "कठिन"
        }
        else -> difficulty.label
    }

    fun turnToMove(color: PieceColor, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "अब ${colorPossessive(color, lang)} चाल है।"
        else -> "${color.capitalized()} to move."
    }

    fun twoPlayersStart(lang: AppLanguage, announceTurn: Boolean = true): String {
        val turnSuffix = if (announceTurn) " ${turnToMove(PieceColor.WHITE, lang)}" else ""
        return when (lang) {
            AppLanguage.HINDI -> "दो खिलाड़ी। नया खेल।$turnSuffix"
            else -> "Two players. New game.$turnSuffix"
        }
    }

    fun vsComputerStart(
        humanColor: PieceColor,
        difficulty: AiDifficulty,
        lang: AppLanguage,
        includeDifficulty: Boolean = true,
        announceTurn: Boolean = true
    ): String {
        val turnSuffix = if (announceTurn) " ${turnToMove(PieceColor.WHITE, lang)}" else ""
        return when (lang) {
            AppLanguage.HINDI -> if (includeDifficulty) {
                "कंप्यूटर के साथ खेल, ${difficultyName(difficulty, lang)} स्तर। आप ${colorName(humanColor, lang)} खेल रहे हैं।$turnSuffix"
            } else {
                "कंप्यूटर के साथ खेल। आप ${colorName(humanColor, lang)} खेल रहे हैं।$turnSuffix"
            }
            else -> if (includeDifficulty) {
                "Play versus computer, ${difficulty.label}. You are playing ${humanColor.label}.$turnSuffix"
            } else {
                "Play versus computer. You are playing ${humanColor.label}.$turnSuffix"
            }
        }
    }

    fun demoLevelsDetail(
        whiteLevel: Int,
        blackLevel: Int,
        whiteRating: Int?,
        blackRating: Int?,
        lang: AppLanguage
    ): String {
        val whiteText = if (whiteRating != null) {
            if (lang == AppLanguage.HINDI) "रेटिंग $whiteRating" else "rating $whiteRating"
        } else {
            "Level $whiteLevel"
        }
        val blackText = if (blackRating != null) {
            if (lang == AppLanguage.HINDI) "रेटिंग $blackRating" else "rating $blackRating"
        } else {
            "Level $blackLevel"
        }
        return when {
            whiteText == blackText -> whiteText
            lang == AppLanguage.HINDI -> "सफ़ेद $whiteText, काला $blackText"
            else -> "White $whiteText, Black $blackText"
        }
    }

    fun demoStarted(
        level: Int,
        userSide: PieceColor,
        lang: AppLanguage,
        whiteStockfishRating: Int? = null,
        blackStockfishRating: Int? = null,
        announceTurn: Boolean = true,
        whiteLevel: Int = level,
        blackLevel: Int = level
    ): String {
        val detail = demoLevelsDetail(
            whiteLevel = whiteLevel,
            blackLevel = blackLevel,
            whiteRating = whiteStockfishRating,
            blackRating = blackStockfishRating,
            lang = lang
        )
        val turnSuffix = if (announceTurn) " ${turnToMove(PieceColor.WHITE, lang)}" else ""
        return when (lang) {
            AppLanguage.HINDI ->
                "Computer vs Computer, $detail। आपने ${colorName(userSide, lang)} चुना।$turnSuffix"
            else ->
                "Computer vs Computer, $detail. You chose ${userSide.label}.$turnSuffix"
        }
    }

    fun patternDemoStarted(
        pattern: DemoPattern,
        userSide: PieceColor,
        turn: PieceColor,
        lang: AppLanguage,
        announceTurn: Boolean = true
    ): String {
        val turnSuffix = if (announceTurn) " ${turnToMove(turn, lang)}" else ""
        return when (pattern) {
            DemoPattern.CHECKMATE -> when (lang) {
                AppLanguage.HINDI -> "शह और मात डेमो शुरू हुआ। आपने ${colorName(userSide, lang)} चुना।$turnSuffix"
                else -> "Checkmate demo started. You chose ${userSide.label}.$turnSuffix"
            }
            DemoPattern.STALEMATE -> when (lang) {
                AppLanguage.HINDI -> "स्टेलमेट डेमो शुरू हुआ। आपने ${colorName(userSide, lang)} चुना।$turnSuffix"
                else -> "Stalemate demo started. You chose ${userSide.label}.$turnSuffix"
            }
            DemoPattern.DRAW -> when (lang) {
                AppLanguage.HINDI -> "ड्रॉ डेमो शुरू हुआ। आपने ${colorName(userSide, lang)} चुना।$turnSuffix"
                else -> "Draw demo started. You chose ${userSide.label}.$turnSuffix"
            }
            DemoPattern.EN_PASSANT -> when (lang) {
                AppLanguage.HINDI ->
                    "एन पासां डेमो शुरू हुआ। देखें कैसे विपक्षी प्यादा दो खाने आगे आकर बगल में रुकता है और एन पासां बनता है।$turnSuffix"
                else ->
                    "En passant demo started. Watch the enemy pawn move two squares beside the pawn to set up en passant.$turnSuffix"
            }
        }
    }

    fun enPassantDemoSetupSuffix(capturingColor: PieceColor, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI ->
            "प्यादा दो खाने आगे चलकर ${colorOblique(capturingColor, lang)} प्यादे के ठीक बगल में रुका। अब अगली ही चाल में एन पासां से मारना वैध है।"
        else ->
            "The pawn moved two squares and landed beside ${capturingColor.label}'s pawn. En passant capture is now legal on the very next move."
    }

    fun enPassantDemoCaptureSuffix(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "यह एन पासां चाल से मारना था!"
        else -> "That was an en passant capture!"
    }

    fun demoPaused(turn: PieceColor, lang: AppLanguage, announceTurn: Boolean = true): String {
        val turnSegment = if (announceTurn) " ${turnToMove(turn, lang)}" else ""
        return when (lang) {
            AppLanguage.HINDI -> "डेमो रुक गया।$turnSegment आप कोई भी मोहरा चल सकते हैं या डेमो फिर शुरू करें।"
            else -> "Demo paused.$turnSegment You can move any piece or tap Resume demo."
        }
    }

    fun demoResumed(turn: PieceColor, lang: AppLanguage, announceTurn: Boolean = true): String {
        val turnSuffix = if (announceTurn) " ${turnToMove(turn, lang)}" else ""
        return when (lang) {
            AppLanguage.HINDI -> "डेमो फिर से शुरू हुआ।$turnSuffix"
            else -> "Demo resumed.$turnSuffix"
        }
    }

    fun demoStopped(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "डेमो समाप्त हुआ।"
        else -> "Demo stopped."
    }

    fun demoAlreadyStopped(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "डेमो पहले से रुका हुआ है।"
        else -> "Demo is already stopped."
    }

    fun demoRunningTapHint(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "डेमो चल रहा है। मोहरा चलने के लिए पॉज़ डेमो दबाएं।"
        else -> "Demo is running. Tap Pause demo to move a piece."
    }

    fun demoStoppedTapHint(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "डेमो रुका है। मेनू चुनें।"
        else -> "Demo stopped. Tap Menu."
    }

    fun waitForComputer(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "कंप्यूटर की चाल की प्रतीक्षा करें।"
        else -> "Wait for the computer to move."
    }

    fun waitForReply(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "प्रतिद्वंदी की चाल की प्रतीक्षा करें।"
        else -> "Wait for the opponent's reply."
    }

    fun emptySquare(square: Square, turn: PieceColor, lang: AppLanguage, announceTurn: Boolean = true): String {
        val turnSuffix = if (announceTurn) " ${turnToMove(turn, lang)}" else ""
        return when (lang) {
            AppLanguage.HINDI -> "${squareSpoken(square, lang)} खाली है।$turnSuffix"
            else -> "${square.toSpoken()} is empty.$turnSuffix"
        }
    }

    fun wrongTurnPiece(square: Square, piece: Piece, turn: PieceColor, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI ->
            "अवैध चाल। ${squareSpoken(square, lang)} पर ${pieceName(piece, lang)} है। अभी ${colorPossessive(turn, lang)} चाल है।"
        else ->
            "Illegal move. ${square.toSpoken()} has a ${piece.spokenName()}. It is ${turn.label}'s turn."
    }

    fun pieceSelected(piece: Piece, square: Square, legalTargetCount: Int, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> {
            val moves = when (legalTargetCount) {
                0 -> "कोई वैध चाल नहीं।"
                1 -> "1 वैध चाल।"
                else -> "$legalTargetCount वैध चालें।"
            }
            val selectedVerb = if (isFeminineHindi(piece.type)) "चुनी गई" else "चुना गया"
            "${squareSpoken(square, lang)} पर ${pieceName(piece, lang)} $selectedVerb। $moves"
        }
        else -> {
            val moves = when (legalTargetCount) {
                0 -> "No legal moves."
                1 -> "1 legal move."
                else -> "$legalTargetCount legal moves."
            }
            "${piece.spokenName().replaceFirstChar { it.uppercase() }} on ${square.toSpoken()} selected. $moves"
        }
    }

    fun pieceDeselected(piece: Piece?, square: Square, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> {
            val name = if (piece != null) pieceName(piece, lang) else "मोहरा"
            val deselectedVerb = if (piece != null && isFeminineHindi(piece.type)) "हटाई गई" else "हटाया गया"
            "${squareSpoken(square, lang)} से $name $deselectedVerb।"
        }
        else -> {
            val name = piece?.spokenName()?.replaceFirstChar { it.uppercase() } ?: "Piece"
            "$name on ${square.toSpoken()} deselected."
        }
    }

    fun promotionPrompt(square: Square, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "${squareSpoken(square, lang)} पर प्यादा प्रमोशन। रानी, हाथी, ऊँट या घोड़ा चुनें।"
        else -> "Pawn promotion on ${square.toSpoken()}. Choose queen, rook, bishop, or knight."
    }

    fun promotionCanceled(turn: PieceColor, lang: AppLanguage, announceTurn: Boolean = true): String {
        val turnSuffix = if (announceTurn) " ${turnToMove(turn, lang)}" else ""
        return when (lang) {
            AppLanguage.HINDI -> "प्रमोशन रद्द किया गया।$turnSuffix"
            else -> "Promotion canceled.$turnSuffix"
        }
    }

    fun undoNotAvailableInDemo(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "डेमो में चाल वापस नहीं ली जा सकती।"
        else -> "Undo is not available in demo mode."
    }

    fun nothingToUndo(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "वापस लेने के लिए कोई चाल नहीं है।"
        else -> "Nothing to undo."
    }

    fun moveUndone(restored: ChessState, lang: AppLanguage, announceTurn: Boolean = true): String = when (lang) {
        AppLanguage.HINDI -> when {
            restored.status is GameStatus.Check ->
                "चाल वापस ली गई। ${colorName(restored.turn, lang)} राजा शह में है।"
            announceTurn ->
                "चाल वापस ली गई। ${turnToMove(restored.turn, lang)}"
            else ->
                "चाल वापस ली गई।"
        }
        else -> when {
            restored.status is GameStatus.Check ->
                "Move undone. ${restored.turn.capitalized()} is in check."
            announceTurn ->
                "Move undone. ${restored.turn.capitalized()} to move."
            else ->
                "Move undone."
        }
    }

    fun yourKingInCheck(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "आपका राजा शह में है।"
        else -> "Your king is in check."
    }

    fun kingInCheckForSide(color: PieceColor, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "${colorOblique(color, lang)} का राजा शह में है।"
        else -> "${color.capitalized()} is in check."
    }

    fun gameAlreadyOver(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "अवैध चाल। खेल पहले ही समाप्त हो चुका है।"
        else -> "Illegal move. The game is already over."
    }

    fun puzzleAlreadySolved(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "पहेली पहले ही हल हो चुकी है। अगली पहेली दबाएं।"
        else -> "Puzzle already solved. Tap Next puzzle."
    }

    fun puzzleSolvedSuffix(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "पहेली हल हुई!"
        else -> "Puzzle solved!"
    }

    fun puzzleGoodMovePrefix(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "बढ़िया चाल!"
        else -> "Good move!"
    }

    fun puzzleFindCheckmateSuffix(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "अब शह और मात दें।"
        else -> "Find checkmate."
    }

    fun puzzleWrongMove(move: ChessMove, remainingMoves: Int, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> {
            val goal = if (remainingMoves == 1) "से शह और मात नहीं हुई" else "से दो चाल में शह और मात नहीं बनी"
            "गलत चाल। ${pieceName(move.piece, lang)} ${squareSpoken(move.from, lang)} से ${squareSpoken(move.to, lang)} $goal। फिर कोशिश करें या संकेत लें।"
        }
        else -> {
            val goal = if (remainingMoves == 1) "was not checkmate" else "did not force checkmate in two"
            val actor = move.piece.spokenName().replaceFirstChar { it.uppercase() }
            "Wrong move. $actor from ${move.from.toSpoken()} to ${move.to.toSpoken()} $goal. Try again or tap Hint."
        }
    }

    fun puzzleHint(piece: Piece, from: Square, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> {
            val possessive = if (isFeminineHindi(piece.type)) "अपनी" else "अपना"
            "संकेत। ${squareSpoken(from, lang)} पर $possessive ${pieceName(piece, lang)} चलें।"
        }
        else -> "Hint. Move your ${piece.spokenName()} on ${from.toSpoken()}."
    }

    /**
     * Returns an optional castling availability sentence in the selected language when legal castling
     * exists for the active side and is not already named by [suggestedMove].
     */
    fun formatCastlingSuggestionSuffix(
        suggestedMove: ChessMove,
        canCastleKingside: Boolean,
        canCastleQueenside: Boolean,
        lang: AppLanguage
    ): String {
        val offerKingside = canCastleKingside && !suggestedMove.isCastleKingSide
        val offerQueenside = canCastleQueenside && !suggestedMove.isCastleQueenSide
        return when {
            offerKingside && offerQueenside -> when (lang) {
                AppLanguage.HINDI -> "आप राजा या रानी की तरफ़ कैसलिंग भी कर सकते हैं।"
                else -> "You can also castle kingside or queenside."
            }
            offerKingside -> when (lang) {
                AppLanguage.HINDI -> "आप राजा की तरफ़ कैसलिंग भी कर सकते हैं।"
                else -> "You can also castle kingside."
            }
            offerQueenside -> when (lang) {
                AppLanguage.HINDI -> "आप रानी की तरफ़ कैसलिंग भी कर सकते हैं।"
                else -> "You can also castle queenside."
            }
            else -> ""
        }
    }

    /** Formats a live-game suggestion with the position-based future-tense reason and optional castling note in English or Hindi. */
    fun liveGameHint(
        move: ChessMove,
        nextState: ChessState,
        reason: String,
        lang: AppLanguage,
        canCastleKingside: Boolean = false,
        canCastleQueenside: Boolean = false
    ): String {
        val fromSq = move.from.toAlgebraic()
        val toSq = move.to.toAlgebraic()
        val castlingSuffix = formatCastlingSuggestionSuffix(
            suggestedMove = move,
            canCastleKingside = canCastleKingside,
            canCastleQueenside = canCastleQueenside,
            lang = lang
        )
        val base = when (lang) {
            AppLanguage.HINDI -> {
                val fromHi = squareSpokenHindiWords(move.from)
                val toHi = squareSpokenHindiWords(move.to)
                val trimmedReason = reason.trim()
                val movePhrase = buildString {
                    when {
                        move.isCastleKingSide -> append("राजा की तरफ़ कैसलिंग करें, राजा को $fromHi से $toHi पर चलें")
                        move.isCastleQueenSide -> append("रानी की तरफ़ कैसलिंग करें, राजा को $fromHi से $toHi पर चलें")
                        else -> append("${pieceTypeObliqueHindi(move.piece.type)} को $fromHi से $toHi पर चलें")
                    }
                    if (move.capturedPiece != null && !trimmedReason.contains("मार")) {
                        append(" और ${pieceNameObliqueHindi(move.capturedPiece)} को मारें")
                        if (move.isEnPassant) append(" एन पासां से")
                    }
                    if (move.promotion != null && !trimmedReason.contains("बन जाए")) {
                        append(" और ${pieceTypeName(move.promotion, lang)} बनाएं")
                    }
                }
                if (trimmedReason.startsWith("क्योंकि")) {
                    "सुझाव। $movePhrase, $trimmedReason"
                } else {
                    "सुझाव। $movePhrase। $trimmedReason"
                }
            }
            else -> {
                val movePhrase = buildString {
                    when {
                        move.isCastleKingSide -> append("Castle kingside, moving the king from $fromSq to $toSq")
                        move.isCastleQueenSide -> append("Castle queenside, moving the king from $fromSq to $toSq")
                        else -> append("Move the ${move.piece.type.label} from $fromSq to $toSq")
                    }
                    if (move.capturedPiece != null) {
                        append(" to capture the ${move.capturedPiece.spokenName()}")
                        if (move.isEnPassant) append(" en passant")
                    }
                    if (move.promotion != null) {
                        append(" and promote to a ${move.promotion.label}")
                    }
                    append(".")
                }
                "Suggestion. $movePhrase $reason"
            }
        }
        return if (castlingSuffix.isNotBlank()) "$base $castlingSuffix" else base
    }

    /** Spoken/displayed empty-state text for Move History when no moves have been played yet. */
    fun noMovesYet(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "अभी तक कोई चाल नहीं चली गई है।"
        else -> "No moves have been played yet."
    }

    /**
     * Formats one played move for Move History in past tense with the piece name and actual squares.
     * English example: "Pawn moved from A5 to A6."
     * Hindi example: "प्यादा ए पांच से ए छह पर चला।"
     */
    fun formatMoveHistoryEntry(move: ChessMove, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> {
            val pieceLabel = pieceTypeName(move.piece.type, lang)
            val fromHi = squareSpokenHindiWords(move.from)
            val toHi = squareSpokenHindiWords(move.to)
            val movedVerb = if (isFeminineHindi(move.piece.type)) "चली" else "चला"
            buildString {
                append("$pieceLabel $fromHi से $toHi पर $movedVerb")
                when {
                    move.isCastleKingSide -> append(", राजा की तरफ़ कैसलिंग की")
                    move.isCastleQueenSide -> append(", रानी की तरफ़ कैसलिंग की")
                }
                if (move.capturedPiece != null) {
                    append(", ${pieceNameObliqueHindi(move.capturedPiece)} को मारा")
                    if (move.isEnPassant) append(" एन पासां से")
                }
                if (move.promotion != null) {
                    val became = if (isFeminineHindi(move.promotion)) "बनी" else "बना"
                    append(", ${pieceTypeName(move.promotion, lang)} $became")
                }
                append("।")
            }
        }
        else -> {
            val pieceLabel = move.piece.type.label.replaceFirstChar { it.uppercase() }
            val fromSq = move.from.toAlgebraic().uppercase(Locale.ROOT)
            val toSq = move.to.toAlgebraic().uppercase(Locale.ROOT)
            buildString {
                append("$pieceLabel moved from $fromSq to $toSq")
                when {
                    move.isCastleKingSide -> append(", castled kingside")
                    move.isCastleQueenSide -> append(", castled queenside")
                }
                if (move.capturedPiece != null) {
                    append(" and captured the ${move.capturedPiece.spokenName()}")
                    if (move.isEnPassant) append(" en passant")
                }
                if (move.promotion != null) {
                    append(" and promoted to a ${move.promotion.label}")
                }
                append(".")
            }
        }
    }

    /** Returns only the pieces of [color] still present on [state]'s board (excluding captured pieces). */
    fun listPiecesOnBoard(state: ChessState, color: PieceColor): List<Pair<Piece, Square>> {
        val result = mutableListOf<Pair<Piece, Square>>()
        val order = listOf(
            PieceType.KING,
            PieceType.QUEEN,
            PieceType.ROOK,
            PieceType.BISHOP,
            PieceType.KNIGHT,
            PieceType.PAWN
        )
        for (type in order) {
            for (file in 0..7) {
                for (rank in 0..7) {
                    val sq = Square(rank, file)
                    val piece = state.pieceAt(sq)
                    if (piece != null && piece.color == color && piece.type == type) {
                        result.add(piece to sq)
                    }
                }
            }
        }
        return result
    }

    /** Formats a single active piece and its current square for the White/Black Pieces TalkBack list. */
    fun formatPieceListEntry(piece: Piece, square: Square, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "${pieceName(piece, lang)} ${squareSpokenHindiWords(square)} पर"
        else -> "${pieceName(piece, lang).replaceFirstChar { it.uppercase() }} on ${square.toAlgebraic().uppercase(Locale.ROOT)}"
    }

    fun noHintAvailable(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "कोई संकेत उपलब्ध नहीं है।"
        else -> "No hint available."
    }

    /** Sample utterance played by the "Play sample" button in Settings. */
    fun voiceSample(language: AppLanguage, supportsHindi: Boolean): String {
        return if (language == AppLanguage.HINDI && supportsHindi) {
            "नमस्ते, सफ़ेद घोड़ा ई 4 से एफ़ 6। यह चुनी गई आवाज़ का नमूना है।"
        } else {
            "Hello, white knight moved from e 4 to f 6. This is a sample of your selected voice."
        }
    }

    /** Short castling event announcement used when optional move speech is off. */
    fun formatCastlingAnnouncement(move: ChessMove, lang: AppLanguage): String = when {
        move.isCastleKingSide -> when (lang) {
            AppLanguage.HINDI -> "${colorOblique(move.piece.color, lang)} ने राजा की तरफ़ कैसलिंग की।"
            else -> "${move.piece.color.capitalized()} castled kingside."
        }
        move.isCastleQueenSide -> when (lang) {
            AppLanguage.HINDI -> "${colorOblique(move.piece.color, lang)} ने रानी की तरफ़ कैसलिंग की।"
            else -> "${move.piece.color.capitalized()} castled queenside."
        }
        else -> ""
    }

    /** Spoken announcement for one or more pieces newly pinned against their king. */
    fun formatPinAnnouncement(
        newlyPinned: List<PinnedPieceInfo>,
        lang: AppLanguage
    ): String {
        if (newlyPinned.isEmpty()) return ""
        return when (lang) {
            AppLanguage.HINDI -> {
                val details = newlyPinned.joinToString(" ") { info ->
                    val verb = if (isFeminineHindi(info.piece.type)) "हो गई है" else "हो गया है"
                    "${pieceName(info.piece, lang)} ${squareSpokenHindiWords(info.square)} पर राजा के सामने पिन $verb।"
                }
                "पिन! $details"
            }
            else -> {
                val details = newlyPinned.joinToString(" ") { info ->
                    val pieceLabel = pieceName(info.piece, lang).replaceFirstChar { it.uppercase() }
                    "$pieceLabel on ${info.square.toSpoken()} is pinned to the king."
                }
                "Pin! $details"
            }
        }
    }

    /** Status-only event phrase (check, checkmate, stalemate, or draw; empty when active). */
    fun formatStatusPhrase(nextState: ChessState, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> when (val status = nextState.status) {
            is GameStatus.Checkmate -> "शह और मात! ${colorName(status.winner, lang)} जीता।"
            is GameStatus.Stalemate -> "स्टेलमेट। खेल बराबरी पर छूटा।"
            is GameStatus.DrawInsufficientMaterial -> "अपर्याप्त मोहरों के कारण ड्रॉ।"
            is GameStatus.DrawFiftyMove -> "पचास चाल नियम से ड्रॉ।"
            is GameStatus.Check -> "शह!"
            is GameStatus.Active -> ""
        }
        else -> when (val status = nextState.status) {
            is GameStatus.Checkmate -> "Checkmate! ${status.winner.capitalized()} won."
            is GameStatus.Stalemate -> "Stalemate. The game ended in a draw."
            is GameStatus.DrawInsufficientMaterial -> "Draw by insufficient material."
            is GameStatus.DrawFiftyMove -> "Draw by the fifty move rule."
            is GameStatus.Check -> "Check!"
            is GameStatus.Active -> ""
        }
    }

    /**
     * Mandatory game-event announcements (castling, check/checkmate/draw, and newly created pins)
     * spoken even when optional move and explanation speech is turned off.
     */
    fun formatMandatoryEventAnnouncement(
        move: ChessMove,
        nextState: ChessState,
        newlyPinned: List<PinnedPieceInfo>,
        lang: AppLanguage
    ): String {
        return listOf(
            formatCastlingAnnouncement(move, lang),
            formatStatusPhrase(nextState, lang),
            formatPinAnnouncement(newlyPinned, lang)
        ).filter { it.isNotBlank() }.joinToString(" ")
    }

    fun formatMoveAnnouncement(
        move: ChessMove,
        nextState: ChessState,
        lang: AppLanguage,
        includeTurnSuffix: Boolean = true,
        newlyPinned: List<PinnedPieceInfo> = emptyList()
    ): String {
        val movePhrase = when (lang) {
            AppLanguage.HINDI -> buildString {
                val actor = pieceName(move.piece, lang)
                val fromSq = squareSpokenHindiWords(move.from)
                val toSq = squareSpokenHindiWords(move.to)
                val wentVerb = if (isFeminineHindi(move.piece.type)) "गई" else "गया"
                when {
                    move.isCastleKingSide ->
                        append("${colorOblique(move.piece.color, lang)} ने राजा की तरफ़ कैसलिंग की, राजा $fromSq से $toSq पर गया")
                    move.isCastleQueenSide ->
                        append("${colorOblique(move.piece.color, lang)} ने रानी की तरफ़ कैसलिंग की, राजा $fromSq से $toSq पर गया")
                    else ->
                        append("$actor $fromSq से $toSq पर $wentVerb")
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
            else -> buildString {
                val actor = move.piece.spokenName().replaceFirstChar { it.uppercase() }
                when {
                    move.isCastleKingSide ->
                        append("${move.piece.color.capitalized()} castled kingside, king moved from ${move.from.toSpoken()} to ${move.to.toSpoken()}")
                    move.isCastleQueenSide ->
                        append("${move.piece.color.capitalized()} castled queenside, king moved from ${move.from.toSpoken()} to ${move.to.toSpoken()}")
                    else ->
                        append("$actor moved from ${move.from.toSpoken()} to ${move.to.toSpoken()}")
                }
                if (move.capturedPiece != null) {
                    append(", and captured the ${move.capturedPiece.spokenName()}")
                    if (move.isEnPassant) append(" en passant")
                }
                if (move.promotion != null) {
                    append(", and promoted to a ${move.promotion.label}")
                }
                append(".")
            }
        }
        val statusPhrase = formatStatusPhrase(nextState, lang)
        val pinPhrase = formatPinAnnouncement(newlyPinned, lang)
        val turnPhrase = if (includeTurnSuffix && !nextState.status.isGameOver) {
            turnToMove(nextState.turn, lang)
        } else {
            ""
        }
        return listOf(movePhrase, statusPhrase, pinPhrase, turnPhrase)
            .filter { it.isNotBlank() }
            .joinToString(" ")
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
            else -> {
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
        }
    }

    fun puzzleStartAnnouncement(
        puzzle: ChessPuzzle,
        index: Int,
        total: Int,
        state: ChessState,
        lang: AppLanguage,
        announceTurn: Boolean = true
    ): String {
        val whitePieces = describePiecesForColor(state, PieceColor.WHITE, lang)
        val blackPieces = describePiecesForColor(state, PieceColor.BLACK, lang)
        val turnSegment = if (announceTurn) " ${turnToMove(state.turn, lang)}" else ""
        return when (lang) {
            AppLanguage.HINDI -> {
                val mateLabel = if (puzzle.mateIn == 1) "1 चाल में शह और मात" else "2 चाल में शह और मात"
                "पहेली ${index + 1}, कुल $total। $mateLabel।$turnSegment $whitePieces $blackPieces जीतने वाली चाल खोजें।"
            }
            else -> {
                val mateLabel = if (puzzle.mateIn == 1) "Mate in 1" else "Mate in 2"
                "Puzzle ${index + 1} of $total. ${puzzle.title}. $mateLabel.$turnSegment $whitePieces $blackPieces Find the winning move."
            }
        }
    }

    fun updateLatestVersionAnnouncement(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "आपके पास नवीनतम वर्ज़न है"
        else -> "You are on the latest version"
    }

    fun updateAvailableAnnouncement(versionName: String, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "नया अपडेट उपलब्ध है, वर्ज़न $versionName"
        else -> "Update available, version $versionName"
    }

    fun updateCheckFailedAnnouncement(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "अपडेट की जांच नहीं हो सकी"
        else -> "Could not check for updates"
    }

    const val STOCKFISH_LICENCE_LINE = "Stockfish 19, GPLv3 licence, stockfishchess.org"
    const val MAIA_LICENCE_LINE = "Maia 3, AGPLv3 licence, CSSLab, University of Toronto"
    const val LEELA_LICENCE_LINE = "Leela Chess Zero, GPLv3 licence, lczero.org"

    fun engineName(choice: EngineChoice, lang: AppLanguage): String = choice.displayName

    fun engineSummary(choice: EngineChoice, lang: AppLanguage): String = choice.summary

    fun leelaLevelHeading(side: String?, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> when (side) {
            "white" -> "सफ़ेद लीला स्तर"
            "black" -> "काला लीला स्तर"
            else -> "लीला स्तर"
        }
        else -> when (side) {
            "white" -> "White Leela level"
            "black" -> "Black Leela level"
            else -> "Leela level"
        }
    }

    fun leelaLevelValueText(level: Int, lang: AppLanguage): String {
        val normalized = LeelaStrength.normalize(level)
        val nodes = LeelaStrength.nodesForLevel(normalized)
        val timeMs = LeelaStrength.MOVE_TIME_MS
        val nodeWord = if (lang == AppLanguage.HINDI) {
            "नोड"
        } else {
            if (nodes == 1) "node" else "nodes"
        }
        return if (lang == AppLanguage.HINDI) {
            "स्तर $normalized, $nodes $nodeWord, $timeMs मिलीसेकंड"
        } else {
            "Level $normalized, $nodes $nodeWord, $timeMs ms"
        }
    }

    const val LEELA_NETWORK_WARNING_HEADING =
        "Some models may not run on your phone. It depends on RAM and storage."

    fun leelaFallbackAnnouncement(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "लीला तैयार नहीं है। मज़बूत इंजन का उपयोग किया जा रहा है।"
        else -> "Leela is not ready. Using the strong engine."
    }

    fun leelaDownloadStarted(networkLabel: String, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "लीला $networkLabel नेटवर्क डाउनलोड हो रहा है।"
        else -> "Downloading Leela $networkLabel network."
    }

    fun leelaDownloadProgress(networkLabel: String, percent: Int, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "लीला $networkLabel नेटवर्क डाउनलोड हो रहा है, $percent प्रतिशत।"
        else -> "Downloading Leela $networkLabel network, $percent percent."
    }

    fun leelaDownloadReady(networkLabel: String, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "लीला $networkLabel नेटवर्क तैयार और चुना गया है।"
        else -> "Leela $networkLabel network is installed and selected."
    }

    fun leelaDownloadFailed(networkLabel: String, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "लीला $networkLabel नेटवर्क डाउनलोड नहीं हो सका। कनेक्शन जांचें।"
        else -> "Leela $networkLabel network could not be downloaded. Check your connection."
    }

    fun leelaDownloadCancelled(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "लीला नेटवर्क डाउनलोड रद्द किया गया।"
        else -> "Leela network download cancelled."
    }

    fun leelaNetworkInUse(networkLabel: String, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "लीला $networkLabel नेटवर्क चुना गया।"
        else -> "Leela $networkLabel network selected."
    }

    fun leelaNetworkDeleted(networkLabel: String, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "लीला चेस $networkLabel हटा दिया गया।"
        else -> "Leela Chess $networkLabel deleted."
    }

    fun leelaNetworkDeletedAndSwitched(deleted: String, next: String, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "लीला चेस $deleted हटा दिया गया। लीला चेस $next अब उपयोग में है।"
        else -> "Leela Chess $deleted deleted. Leela Chess $next is in use."
    }

    fun leelaNetworkStatusLabel(
        installed: Boolean,
        downloadProgress: Float?,
        lang: AppLanguage,
        networkLabel: String? = null
    ): String {
        val labelPart = networkLabel?.let { " $it" }.orEmpty()
        if (downloadProgress != null) {
            val pct = (downloadProgress * 100f).roundToInt().coerceIn(0, 100)
            return if (lang == AppLanguage.HINDI) {
                "लीला$labelPart नेटवर्क डाउनलोड हो रहा है, $pct प्रतिशत"
            } else {
                "Downloading Leela$labelPart network, $pct%"
            }
        }
        return if (installed) {
            if (lang == AppLanguage.HINDI) {
                "लीला$labelPart नेटवर्क तैयार है"
            } else {
                "Leela$labelPart network ready"
            }
        } else {
            if (lang == AppLanguage.HINDI) {
                "लीला$labelPart नेटवर्क अभी डाउनलोड नहीं हुआ है"
            } else {
                "Leela$labelPart network not downloaded yet"
            }
        }
    }

    fun leelaDownloadRetryLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "लीला नेटवर्क डाउनलोड करें"
        else -> "Download Leela network"
    }

    fun leelaCancelLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "डाउनलोड रद्द करें"
        else -> "Cancel download"
    }

    fun engineSelectHeading(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "इंजन चुनें"
        else -> "Choose engine"
    }

    fun whiteEngineHeading(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "सफ़ेद इंजन"
        else -> "White engine"
    }

    fun blackEngineHeading(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "काला इंजन"
        else -> "Black engine"
    }

    fun stockfishFallbackAnnouncement(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "इस फ़ोन पर स्टॉकफ़िश उपलब्ध नहीं है। मज़बूत इंजन का उपयोग किया जा रहा है।"
        else -> "Stockfish is not available on this phone. Using the strong engine."
    }

    fun stockfishTimeoutAnnouncement(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "स्टॉकफ़िश ने समय पर जवाब नहीं दिया। मज़बूत इंजन का उपयोग किया जा रहा है।"
        else -> "Stockfish did not answer in time. Using the strong engine."
    }

    fun stockfishStartFailedAnnouncement(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "स्टॉकफ़िश शुरू नहीं हो सका। मज़बूत इंजन का उपयोग किया जा रहा है।"
        else -> "Stockfish could not start. Using the strong engine."
    }

    fun maiaFallbackAnnouncement(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "माया तैयार नहीं है। मज़बूत इंजन का उपयोग किया जा रहा है।"
        else -> "Maia is not ready. Using the strong engine."
    }

    fun maiaDownloadStarted(model: String, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "माया $model डाउनलोड हो रहा है।"
        else -> "Downloading Maia $model."
    }

    fun maiaDownloadProgress(model: String, percent: Int, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "माया $model डाउनलोड हो रहा है, $percent प्रतिशत।"
        else -> "Downloading Maia $model, $percent percent."
    }

    fun maiaDownloadReady(model: String, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "माया $model तैयार है।"
        else -> "Maia $model is ready."
    }

    fun maiaDownloadFailed(model: String, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "माया $model डाउनलोड नहीं हो सका। कनेक्शन जांचें।"
        else -> "Maia $model could not be downloaded. Check your connection."
    }

    fun maiaDownloadCancelled(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "डाउनलोड रद्द किया गया।"
        else -> "Download cancelled."
    }

    fun maiaModelDeleted(model: String, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "माया $model हटा दिया गया।"
        else -> "Maia $model deleted."
    }

    fun maiaModelDeletedAndSwitched(deleted: String, next: String, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "माया $deleted हटा दिया गया। माया $next अब उपयोग में है।"
        else -> "Maia $deleted deleted. Maia $next is in use."
    }

    fun maiaModelInUse(model: String, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "माया $model उपयोग में है।"
        else -> "Maia $model is in use."
    }

    // ------------------------------------------------------------------------
    // Voice Move Announcements (always in app announcement language)
    // ------------------------------------------------------------------------

    fun voiceListening(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "सुन रहा हूं। अपनी चाल बोलिए।"
        else -> "Listening. Say your move."
    }

    fun voiceHeard(heard: String, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "सुना: $heard।"
        else -> "Heard: $heard."
    }

    fun voiceNothingHeard(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "कुछ सुनाई नहीं दिया। फिर से बोलिए।"
        else -> "I did not hear anything. Try again."
    }

    fun voiceNotUnderstood(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "समझ नहीं आया। ऐसे बोलिए: घोड़ा जी एक से एफ तीन।"
        else -> "I did not understand that. Say it like: knight g 1 to f 3."
    }

    fun voiceAmbiguous(
        target: Square,
        candidates: List<ChessMove>,
        lang: AppLanguage
    ): String {
        val distinctTypes = candidates.map { it.piece.type }.distinct()
        val itemLabels = if (distinctTypes.size >= 2) {
            distinctTypes.map { pieceTypeName(it, lang) }
        } else {
            candidates.map { move ->
                when (lang) {
                    AppLanguage.HINDI -> "${squareSpokenHindiWords(move.from)} वाला ${pieceTypeName(move.piece.type, lang)}"
                    else -> "${pieceTypeName(move.piece.type, lang)} on ${squareSpoken(move.from, lang)}"
                }
            }
        }
        val count = itemLabels.size
        val pieceList = when (count) {
            0 -> ""
            1 -> itemLabels.first()
            2 -> if (lang == AppLanguage.HINDI) "${itemLabels[0]} और ${itemLabels[1]}" else "${itemLabels[0]} and ${itemLabels[1]}"
            else -> if (lang == AppLanguage.HINDI) {
                "${itemLabels.dropLast(1).joinToString(", ")} और ${itemLabels.last()}"
            } else {
                "${itemLabels.dropLast(1).joinToString(", ")} and ${itemLabels.last()}"
            }
        }
        return when (lang) {
            AppLanguage.HINDI -> {
                val targetSpoken = squareSpokenHindiWords(target)
                if (count == 2) {
                    "$targetSpoken पर $pieceList दोनों आ सकते हैं। शुरुआती खाना भी बोलिए।"
                } else {
                    "$targetSpoken पर $pieceList आ सकते हैं। शुरुआती खाना भी बोलिए।"
                }
            }
            else -> {
                val targetSpoken = squareSpoken(target, lang)
                val capitalizedPieces = pieceList.replaceFirstChar { it.uppercase() }
                if (count == 2) {
                    "$capitalizedPieces can both move to $targetSpoken. Say the starting square too."
                } else {
                    "$capitalizedPieces can move to $targetSpoken. Say the starting square too."
                }
            }
        }
    }

    fun voiceNoMove(target: Square, pieceType: PieceType?, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "इस खाने पर कोई मोहरा नहीं जा सकता।"
        else -> "No piece can move there."
    }

    fun voicePackNotDownloaded(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "वॉइस पैक डाउनलोड नहीं है। सेटिंग्स, वॉइस इनपुट सेटिंग्स में जाकर पैक डाउनलोड करें।"
        else -> "The voice pack is not downloaded. Open Settings, Voice input settings, and download it."
    }

    fun voicePermissionNeeded(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "वॉइस चाल के लिए माइक्रोफ़ोन की अनुमति चाहिए। अगली स्क्रीन में अनुमति दें।"
        else -> "Voice moves need microphone permission. Please allow it in the next dialog."
    }

    fun voicePermissionDenied(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "माइक्रोफ़ोन की अनुमति नहीं मिली, इसलिए वॉइस चाल काम नहीं करेगी।"
        else -> "Microphone permission was not given, so voice moves will not work."
    }

    fun voiceUnavailable(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "इस डिवाइस पर वॉइस पहचान उपलब्ध नहीं है।"
        else -> "Voice recognition is not available on this device."
    }

    fun voiceModelLanguageName(language: VoiceInputLanguage, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> when (language) {
            VoiceInputLanguage.HINDI -> "हिंदी"
            VoiceInputLanguage.ENGLISH -> "अंग्रेज़ी"
        }
        else -> when (language) {
            VoiceInputLanguage.HINDI -> "Hindi"
            VoiceInputLanguage.ENGLISH -> "English"
        }
    }

    fun voiceModelDeleteTitle(): String = if (UI_LANGUAGE == AppLanguage.HINDI) "मॉडल डिलीट करें?" else "Delete model?"

    fun voiceModelDeleteMessage(language: VoiceInputLanguage): String =
        "The downloaded ${voiceModelLanguageName(language, UI_LANGUAGE)} voice model will be removed. You can download it again later."

    fun voiceModelDeleteCancel(): String = if (UI_LANGUAGE == AppLanguage.HINDI) "रद्द करें" else "Cancel"

    fun voiceModelDeleteConfirm(): String = if (UI_LANGUAGE == AppLanguage.HINDI) "मॉडल डिलीट करें" else "Delete model"

    fun voiceModelDeleted(language: VoiceInputLanguage, lang: AppLanguage): String {
        val modelLang = voiceModelLanguageName(language, lang)
        return when (lang) {
            AppLanguage.HINDI -> "$modelLang मॉडल डिलीट हो गया।"
            else -> "$modelLang model deleted."
        }
    }

    fun playerNameSaved(name: String, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "नाम सहेज लिया गया, $name।"
        else -> "Name saved, $name."
    }

    fun playerNameReset(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "नाम रीसेट हो गया। अब नया नाम डाल सकते हैं।"
        else -> "Name reset. You can enter a new name now."
    }

    fun playerRatingUpdated(rating: Int, change: Int, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> when {
            change > 0 -> "आपकी रेटिंग अब $rating है, $change अंक बढ़ गई।"
            change < 0 -> "आपकी रेटिंग अब $rating है, ${-change} अंक घट गई।"
            else -> "आपकी रेटिंग अब $rating है, कोई बदलाव नहीं।"
        }
        else -> when {
            change > 0 -> "Your rating is now $rating, up $change."
            change < 0 -> "Your rating is now $rating, down ${-change}."
            else -> "Your rating is now $rating, unchanged."
        }
    }

    fun playerRatingStarted(rating: Int, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "आपकी रेटिंग शुरू हो गई है, $rating।"
        else -> "Your rating has started at $rating."
    }

    fun playerLevelReached(level: PlayerLevel, lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "अब आप ${level.hindiName} हैं, लेवल ${level.number}।"
        else -> "You are now ${level.displayName}, level ${level.number}."
    }

    fun playerRatingReset(lang: AppLanguage): String = when (lang) {
        AppLanguage.HINDI -> "रेटिंग रीसेट हो गई। अब आप फिर अनरेटेड हैं, 5 में से 0 गेम खेले।"
        else -> "Rating reset. You are unrated again, 0 of 5 games played."
    }
}
