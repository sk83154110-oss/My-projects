package com.accessible.chess

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

import java.util.UUID
import kotlin.math.roundToInt

sealed interface AppScreen {
    data object Welcome : AppScreen
    data object Start : AppScreen
    data object VsComputerSetup : AppScreen
    data object DemoSetup : AppScreen
    data object Settings : AppScreen
    data object EngineSettings : AppScreen
    data object MaiaModel : AppScreen
    data object LeelaNetwork : AppScreen
    data object VoiceInputSettings : AppScreen
    data object AnnouncementSettings : AppScreen
    data object TtsAndLanguageSettings : AppScreen
    data object SoundSettings : AppScreen
    data object BackgroundMusicSettings : AppScreen
    data class SoundPicker(val event: SoundEvent) : AppScreen
    data object Board : AppScreen
    data object LearnParts : AppScreen
    data object LearnSection : AppScreen
    data object LearnLesson : AppScreen
    data object LearnPracticeQuiz : AppScreen
    data object LearnPracticeBoard : AppScreen
}

/** Identifies which mode button on the Start screen should receive TalkBack focus on return. */
enum class StartModeKey {
    TWO_PLAYERS,
    VS_COMPUTER,
    DEMO,
    PUZZLES
}

sealed interface GameMode {
    data object TwoPlayers : GameMode
    data class VsComputer(
        val humanColor: PieceColor,
        val difficulty: AiDifficulty,
        val engine: EngineChoice = EngineChoice.CLASSIC,
        val stockfishRating: Int? = null,
        val maiaRating: Int? = null,
        val leelaLevel: Int? = null
    ) : GameMode
    data class Demo(
        val whiteLevel: Int = 5,
        val blackLevel: Int = 5,
        val userSide: PieceColor = PieceColor.WHITE,
        val pattern: DemoPattern? = null,
        val whiteEngine: EngineChoice = EngineChoice.CLASSIC,
        val blackEngine: EngineChoice = EngineChoice.CLASSIC,
        val whiteStockfishRating: Int? = null,
        val blackStockfishRating: Int? = null,
        val whiteMaiaRating: Int? = null,
        val blackMaiaRating: Int? = null,
        val whiteLeelaLevel: Int? = null,
        val blackLeelaLevel: Int? = null
    ) : GameMode
    data object Puzzles : GameMode
}

data class PendingPromotion(
    val from: Square,
    val to: Square,
    val options: List<ChessMove>
)

data class BgMusicToggleAction(
    val stopPreview: Boolean,
    val startMainFromBeginningUri: String?,
    val stopMain: Boolean
)

data class SoundPreviewAction(
    val shouldPlay: Boolean,
    val turnedOffBackgroundMusic: Boolean
)

data class BgMusicTrackPreviewAction(
    val shouldPlayPreview: Boolean,
    val trackUri: String?,
    val turnedOffBackgroundMusic: Boolean
)

data class MaiaDownloadState(
    val model: MaiaModel,
    val progress: Float
)

data class LeelaDownloadState(
    val network: LeelaNetwork,
    val progress: Float
)

enum class PlayerLevel(
    val number: Int,
    val displayName: String,
    val hindiName: String,
    val minRating: Int,
    val maxRating: Int
) {
    BEGINNER(1, "Beginner", "शुरुआती", 600, 749),
    NOVICE(2, "Novice", "नौसिखिया", 750, 899),
    LEARNER(3, "Learner", "सीखने वाला", 900, 1049),
    APPRENTICE(4, "Apprentice", "प्रशिक्षु", 1050, 1199),
    CLUB_PLAYER(5, "Club Player", "क्लब खिलाड़ी", 1200, 1349),
    STEADY_PLAYER(6, "Steady Player", "स्थिर खिलाड़ी", 1350, 1499),
    TACTICIAN(7, "Tactician", "युक्ति-कुशल खिलाड़ी", 1500, 1649),
    SHARP_PLAYER(8, "Sharp Player", "तेज़ खिलाड़ी", 1650, 1799),
    STRATEGIST(9, "Strategist", "रणनीतिकार", 1800, 1949),
    ADVANCED(10, "Advanced", "उन्नत खिलाड़ी", 1950, 2099),
    STRONG_PLAYER(11, "Strong Player", "मज़बूत खिलाड़ी", 2100, 2249),
    EXPERT(12, "Expert", "विशेषज्ञ", 2250, 2399),
    CANDIDATE_MASTER(13, "Candidate Master", "कैंडिडेट मास्टर", 2400, 2549),
    CHAMPION(14, "Champion", "चैंपियन", 2550, 2699),
    MASTER(15, "Master", "मास्टर", 2700, 2849),
    INTERNATIONAL_MASTER(16, "International Master", "इंटरनेशनल मास्टर", 2850, 2999),
    SENIOR_MASTER(17, "Senior Master", "सीनियर मास्टर", 3000, 3149),
    GRANDMASTER(18, "Grandmaster", "ग्रैंडमास्टर", 3150, PlayerRating.MAX_RATING);

    companion object {
        fun all(): List<PlayerLevel> = values().toList()

        /** A rating below the lowest band reads as the lowest, one above the highest as the highest, so a rating of 0 (no rating yet) reads as Beginner. */
        fun forRating(rating: Int): PlayerLevel {
            val clamped = rating.coerceIn(PlayerRating.MIN_RATING, PlayerRating.MAX_RATING)
            return values().first { clamped in it.minRating..it.maxRating }
        }
    }
}

object PlayerRating {
    const val UNRATED_GAMES = 5
    const val STARTING_RATING = 600
    const val MIN_RATING = 600
    const val MAX_RATING = 3190
    const val K_FACTOR = 32
    fun clamp(rating: Int): Int = if (rating <= 0) 0 else rating.coerceIn(MIN_RATING, MAX_RATING)
    fun opponentRating(difficulty: AiDifficulty, stockfishRating: Int? = null, maiaRating: Int? = null): Int = when {
        maiaRating != null -> MaiaRatings.normalize(maiaRating)
        stockfishRating != null -> StockfishRatings.normalize(stockfishRating)
        else -> when (difficulty) {
            AiDifficulty.EASY -> 800
            AiDifficulty.MEDIUM -> 1200
            AiDifficulty.HARD -> 1600
        }
    }
    fun expectedScore(rating: Int, opponentRating: Int): Double =
        1.0 / (1.0 + Math.pow(10.0, (opponentRating - rating) / 400.0))
    fun updatedRating(rating: Int, opponentRating: Int, score: Double): Int {
        val base = rating.coerceIn(MIN_RATING, MAX_RATING)
        return (base + K_FACTOR * (score - expectedScore(base, opponentRating))).roundToInt()
            .coerceIn(MIN_RATING, MAX_RATING)
    }
}

data class ChessUiState(
    val screen: AppScreen = AppScreen.Start,
    val playerName: String = "",
    val playerRating: Int = 0,
    val gamesPlayed: Int = 0,
    val gamesWon: Int = 0,
    val gamesDrawn: Int = 0,
    val mode: GameMode = GameMode.TwoPlayers,
    val setupHumanColor: PieceColor = PieceColor.WHITE,
    val setupDifficulty: AiDifficulty = AiDifficulty.EASY,
    val setupDemoSide: PieceColor = PieceColor.WHITE,
    val demoWhiteLevel: Int = 1,
    val demoBlackLevel: Int = 1,
    val defaultEngine: EngineChoice = EngineChoice.CLASSIC,
    val separateEnginesEnabled: Boolean = false,
    val whiteEngineChoice: EngineChoice = EngineChoice.CLASSIC,
    val blackEngineChoice: EngineChoice = EngineChoice.CLASSIC,
    val vsComputerStockfishRating: Int = StockfishRatings.DEFAULT_RATING,
    val whiteStockfishRating: Int = StockfishRatings.DEFAULT_RATING,
    val blackStockfishRating: Int = StockfishRatings.DEFAULT_RATING,
    val vsComputerMaiaRating: Int = MaiaRatings.DEFAULT_RATING,
    val whiteMaiaRating: Int = MaiaRatings.DEFAULT_RATING,
    val blackMaiaRating: Int = MaiaRatings.DEFAULT_RATING,
    val vsComputerLeelaLevel: Int = LeelaStrength.DEFAULT_LEVEL,
    val whiteLeelaLevel: Int = LeelaStrength.DEFAULT_LEVEL,
    val blackLeelaLevel: Int = LeelaStrength.DEFAULT_LEVEL,
    val selectedLanguage: AppLanguage = AppLanguage.ENGLISH_US,
    val selectedEnginePackage: String? = null,
    val availableEngines: List<TtsEngineOption> = emptyList(),
    val selectedVoiceName: String? = null,
    val availableVoices: List<TtsVoiceOption> = emptyList(),
    val voiceSupportsHindi: Boolean = false,
    val soundChoices: Map<SoundEvent, SoundChoice?> = SoundEvent.entries.associateWith { SoundChoice.DEFAULT },
    val soundEnabled: Map<SoundEvent, Boolean> = SoundEvent.entries.associateWith { true },
    val customSounds: Map<SoundEvent, List<CustomSoundEntry>> = SoundEvent.entries.associateWith { emptyList() },
    val draftSoundChoice: SoundChoice? = null,
    val playingSoundPreviewKey: String? = null,
    val bgMusicTracks: List<CustomSoundEntry> = emptyList(),
    val bgMusicEnabled: Boolean = false,
    val bgMusicVolume: Int = BackgroundMusicPlayer.DEFAULT_VOLUME,
    val bgMusicSelectedTrackId: String? = null,
    val bgMusicDuckingEnabled: Boolean = true,
    val draftBgMusicEnabled: Boolean = false,
    val draftBgMusicVolume: Int = BackgroundMusicPlayer.DEFAULT_VOLUME,
    val draftBgMusicSelectedTrackId: String? = null,
    val draftBgMusicDuckingEnabled: Boolean = true,
    val isBgMusicPreviewPlaying: Boolean = false,
    val previewingBgMusicTrackId: String? = null,
    val gameState: ChessState = ChessEngine.initialState(),
    val selectedSquare: Square? = null,
    val legalMovesForSelection: List<ChessMove> = emptyList(),
    val pendingPromotion: PendingPromotion? = null,
    val history: List<ChessState> = emptyList(),
    val moveHistory: List<ChessMove> = emptyList(),
    val isComputerThinking: Boolean = false,
    val isDemoRunning: Boolean = false,
    val isDemoPaused: Boolean = false,
    val showLeaveConfirmDialog: Boolean = false,
    val returnFocusMode: StartModeKey? = null,
    val returnFocusToAnnouncementSettings: Boolean = false,
    val gameEndExplanation: String = "",
    val sessionPuzzles: List<ChessPuzzle> = ChessPuzzleRepository.puzzles.take(ChessPuzzleRepository.SESSION_SIZE),
    val puzzleIndex: Int = 0,
    val puzzleRemainingMoves: Int = 1,
    val puzzleSolved: Boolean = false,
    val solvedPuzzleIndices: Set<Int> = emptySet(),
    val lastAnnouncement: String = "",
    val moveExplanationEnabled: Boolean = true,
    val moveAndExplanationEnabled: Boolean = true,
    val turnAnnouncementEnabled: Boolean = true,
    val listeningAnnouncementEnabled: Boolean = true,
    val recognisedMoveAnnouncementEnabled: Boolean = true,
    val questionAnnouncementEnabled: Boolean = true,
    val optionsAnnouncementEnabled: Boolean = true,
    val speechRate: Float = SpeechRateConfig.DEFAULT_RATE,
    val currentMoveExplanation: String = "",
    val availableUpdate: AppUpdateInfo? = null,
    val isCheckingForUpdates: Boolean = false,
    val voiceInputLanguage: VoiceInputLanguage = VoiceInputLanguage.HINDI,
    val isListeningForVoiceMove: Boolean = false,
    val hasMicPermission: Boolean = false,
    val downloadingVoicePack: VoiceInputLanguage? = null,
    val voicePackDownloadProgress: Float = 0f,
    val downloadedVoicePacks: Set<VoiceInputLanguage> = emptySet(),
    val maiaActiveModelId: String = "",
    val downloadedMaiaModels: Set<MaiaModel> = emptySet(),
    val maiaDownload: MaiaDownloadState? = null,
    val leelaActiveNetworkId: String = LeelaNetwork.DEFAULT.id,
    val downloadedLeelaNetworks: Set<LeelaNetwork> = emptySet(),
    val leelaNetworkInstalled: Boolean = false,
    val leelaDownload: LeelaDownloadState? = null,
    val learnQuizIndex: Int = 0,
    val learnQuizFeedback: String = "",
    val learnBoardFeedback: String = "",
    val learnBoardTappedSquare: Square? = null,
    val learnBoardPracticeComplete: Boolean = false,
    val activeLearnPartId: String = LearnContent.PART_1_ID,
    val activeLearnSectionId: String = LearnContent.SECTION_THE_BASICS_ID,
    val learnQuizQuestions: List<LearnShuffledQuestion> = emptyList(),
    val learnPracticeItems: List<LearnPracticeItem> = emptyList(),
    val learnPracticeIndex: Int = 0,
    val learnBoardTask: LearnPracticalTask? = null,
    val learnBoardState: ChessState = ChessEngine.initialState(),
    val learnBoardSelectedSquare: Square? = null,
    val learnBoardMoveHistory: List<ChessMove> = emptyList(),
    val learnPendingPromotion: PendingPromotion? = null
) {
    fun isSoundEnabled(event: SoundEvent): Boolean = soundEnabled[event] ?: true

    fun effectiveVsComputerEngine(humanColor: PieceColor = setupHumanColor): EngineChoice =
        if (separateEnginesEnabled) {
            if (humanColor == PieceColor.WHITE) blackEngineChoice else whiteEngineChoice
        } else {
            defaultEngine
        }

    fun effectiveWhiteEngine(): EngineChoice =
        if (separateEnginesEnabled) whiteEngineChoice else defaultEngine

    fun effectiveBlackEngine(): EngineChoice =
        if (separateEnginesEnabled) blackEngineChoice else defaultEngine

    fun effectiveVsComputerStockfishRating(humanColor: PieceColor = setupHumanColor): Int? =
        if (effectiveVsComputerEngine(humanColor) == EngineChoice.STOCKFISH) {
            StockfishRatings.normalize(vsComputerStockfishRating)
        } else {
            null
        }

    fun effectiveVsComputerMaiaRating(humanColor: PieceColor = setupHumanColor): Int? =
        if (effectiveVsComputerEngine(humanColor) == EngineChoice.MAIA) {
            MaiaRatings.normalize(vsComputerMaiaRating)
        } else {
            null
        }

    fun effectiveVsComputerLeelaLevel(humanColor: PieceColor = setupHumanColor): Int? =
        if (effectiveVsComputerEngine(humanColor) == EngineChoice.LEELA) {
            LeelaStrength.normalize(vsComputerLeelaLevel)
        } else {
            null
        }

    val hasPlayerRating: Boolean get() = playerRating > 0
    /** The player's level: the band the rating falls in, worked out here and never stored. */
    val playerLevel: PlayerLevel get() = PlayerLevel.forRating(playerRating)
    val ratingSummary: String
        get() = if (hasPlayerRating) "your level is ${playerLevel.displayName}, your rating is $playerRating"
        else "you are unrated, ${gamesPlayed.coerceAtMost(PlayerRating.UNRATED_GAMES)} of ${PlayerRating.UNRATED_GAMES} games played"
    val homeGreeting: String
        get() = if (playerName.isBlank()) "Welcome, $ratingSummary" else "Welcome to $playerName, $ratingSummary"
    val ratingRowLabel: String
        get() = if (hasPlayerRating) "${playerLevel.displayName}, rating $playerRating"
        else "Unrated, ${gamesPlayed.coerceAtMost(PlayerRating.UNRATED_GAMES)} of ${PlayerRating.UNRATED_GAMES} games played"
    val savedBgMusicTrack: CustomSoundEntry?
        get() = bgMusicTracks.firstOrNull { it.id == bgMusicSelectedTrackId }

    val draftBgMusicTrack: CustomSoundEntry?
        get() = bgMusicTracks.firstOrNull { it.id == draftBgMusicSelectedTrackId }

    val isAnyBgMusicAudible: Boolean
        get() = isBgMusicPreviewPlaying || previewingBgMusicTrackId != null

    /** Uses Hindi only when Hindi is selected and the chosen TTS voice supports Hindi. */
    val effectiveLanguage: AppLanguage
        get() = if (selectedLanguage == AppLanguage.HINDI) {
            if (voiceSupportsHindi) AppLanguage.HINDI else AppLanguage.ENGLISH_US
        } else {
            selectedLanguage
        }

    val canUndo: Boolean
        get() = when (mode) {
            is GameMode.Demo -> isDemoPaused && history.isNotEmpty()
            is GameMode.Puzzles -> history.isNotEmpty() && !isComputerThinking
            is GameMode.VsComputer -> history.isNotEmpty()
            is GameMode.TwoPlayers -> history.isNotEmpty()
        }

    val canGoPreviousPuzzle: Boolean
        get() = mode is GameMode.Puzzles && puzzleIndex > 0

    val canGoNextPuzzle: Boolean
        get() = mode is GameMode.Puzzles && (puzzleSolved || puzzleIndex in solvedPuzzleIndices)

    val currentPuzzle: ChessPuzzle
        get() = sessionPuzzles.getOrElse(puzzleIndex) { ChessPuzzleRepository.puzzles.first() }

    val legalTargets: Map<Square, List<ChessMove>>
        get() = legalMovesForSelection.groupBy { it.to }

    val checkedKingSquare: Square?
        get() = if (gameState.status is GameStatus.Check || gameState.status is GameStatus.Checkmate) {
            ChessEngine.findKingSquare(gameState.board, gameState.turn)
        } else {
            null
        }

    /** True when the board and surrounding layout should be hidden behind the end-of-game dialog. */
    val showEndDialog: Boolean
        get() = screen == AppScreen.Board && (
            (mode is GameMode.Puzzles && puzzleSolved) ||
                (mode !is GameMode.Puzzles && gameState.status.isGameOver)
            )
}

class ChessViewModel @JvmOverloads constructor(
    private val computeDispatcher: CoroutineDispatcher = ENGINE_DISPATCHER,
    private val aiDelayMs: Long = 1600L,
    private val demoMoveIntervalOverrideMs: Long? = null,
    private val updateChecker: suspend (Long) -> UpdateCheckResult = { installedCode ->
        AppUpdateChecker.checkForUpdate(installedCode)
    },
    private val awaitSpeechCompletionInDemo: Boolean = (demoMoveIntervalOverrideMs == null),
    private val speechCompletionTimeoutMs: Long = 20_000L,
    initialSettingsStorage: SettingsStorage? = null,
    private val learnRandom: kotlin.random.Random = kotlin.random.Random.Default
) : ViewModel() {

    private val _uiState = MutableStateFlow(ChessUiState())
    val uiState: StateFlow<ChessUiState> = _uiState.asStateFlow()

    private val _audioEvents = MutableSharedFlow<AudioFeedbackEvent>(extraBufferCapacity = 16)
    val audioEvents: SharedFlow<AudioFeedbackEvent> = _audioEvents.asSharedFlow()

    private val _voiceListenRequests = MutableSharedFlow<VoiceListenRequest>(extraBufferCapacity = 4)
    val voiceListenRequests: SharedFlow<VoiceListenRequest> = _voiceListenRequests.asSharedFlow()

    private val _voicePermissionRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val voicePermissionRequests: SharedFlow<Unit> = _voicePermissionRequests.asSharedFlow()

    private var settingsStorage: SettingsStorage? = initialSettingsStorage
    private var vsComputerGameRecorded = false
    private var engineJob: Job? = null
    private var warmupJob: Job? = null
    private var maiaWarmupJob: Job? = null
    private var leelaWarmupJob: Job? = null
    private var hintJob: Job? = null
    private var updateJob: Job? = null
    private var voiceListenJob: Job? = null
    private var hasRunLaunchUpdateCheck: Boolean = false
    private var lastShownUpdateVersionCode: Long =
        initialSettingsStorage?.loadLastShownUpdateVersionCode() ?: 0L
    private var hasAnnouncedStockfishFallback: Boolean = false
    private var hasAnnouncedMaiaFallback: Boolean = false
    private var hasAnnouncedLeelaFallback: Boolean = false
    private var lastAnnouncedMaiaDownloadStep: Int = 0
    private var lastAnnouncedLeelaDownloadStep: Int = 0
    private var nextSpeechCompletionId: Long = 1L
    private val pendingSpeechCompletions = mutableMapOf<Long, CompletableDeferred<Unit>>()
    private val demoPositionCounts = mutableMapOf<String, Int>()
    private var previousPuzzleFens: Set<String> = emptySet()
    private var demoWasRunningBeforeLeaveDialog: Boolean = false
    private var activeEnPassantDemoPlan: EnPassantDemoPlan? = null
    private var enPassantDemoStep: Int = 0
    private val lastLearnQuizPromptsByPart = mutableMapOf<String, List<String>>()
    private val lastLearnPracticeSignatureByPart = mutableMapOf<String, List<String>>()

    private val lang: AppLanguage get() = _uiState.value.effectiveLanguage

    /** Marks a queued move + explanation speech sequence as completed so the demo can advance. */
    fun onSpeechSequenceCompleted(completionId: Long) {
        pendingSpeechCompletions.remove(completionId)?.complete(Unit)
    }

    /** Toggles Computer vs Computer move explanations on or off without resetting sub-switches. */
    fun setMoveExplanationEnabled(enabled: Boolean) {
        _uiState.update {
            it.copy(
                moveExplanationEnabled = enabled,
                currentMoveExplanation = if (enabled) it.currentMoveExplanation else ""
            )
        }
    }

    /** Toggles the merged Move and explanation spoken part independently (persisted by MainActivity). */
    fun setMoveAndExplanationEnabled(enabled: Boolean) {
        _uiState.update {
            it.copy(
                moveAndExplanationEnabled = enabled,
                currentMoveExplanation = if (enabled) it.currentMoveExplanation else ""
            )
        }
    }

    /** Toggles the Turn announcement spoken part independently (persisted by MainActivity). */
    fun setTurnAnnouncementEnabled(enabled: Boolean) {
        _uiState.update { it.copy(turnAnnouncementEnabled = enabled) }
    }

    /** Toggles the spoken listening prompt before voice input (persisted by MainActivity). */
    fun setListeningAnnouncementEnabled(enabled: Boolean) {
        _uiState.update { it.copy(listeningAnnouncementEnabled = enabled) }
    }

    /** Toggles the "Heard:" prefix on recognised voice actions (persisted by MainActivity). */
    fun setRecognisedMoveAnnouncementEnabled(enabled: Boolean) {
        _uiState.update { it.copy(recognisedMoveAnnouncementEnabled = enabled) }
    }

    /** Toggles speaking Learn MCQ questions and practical task prompts (persisted by MainActivity). */
    fun setQuestionAnnouncementEnabled(enabled: Boolean) {
        _uiState.update { it.copy(questionAnnouncementEnabled = enabled) }
    }

    /** Toggles speaking Learn MCQ answer options (persisted by MainActivity). */
    fun setOptionsAnnouncementEnabled(enabled: Boolean) {
        _uiState.update { it.copy(optionsAnnouncementEnabled = enabled) }
    }

    /** Updates the app-only TTS speech rate (0.5..2.0 in 0.1 steps; persisted by MainActivity). */
    fun setSpeechRate(rate: Float): Float {
        val normalized = SpeechRateConfig.normalize(rate)
        _uiState.update { it.copy(speechRate = normalized) }
        return normalized
    }

    // ------------------------------------------------------------------------
    // App Update Check (Silent Launch Check & On-Demand Settings Check)
    // ------------------------------------------------------------------------

    /**
     * Records [info] as shown and returns true if its versionCode is higher than any previously
     * shown update dialog on this device; returns false if it must stay hidden.
     */
    private fun recordAndShouldShowUpdateDialog(info: AppUpdateInfo): Boolean {
        val persisted = settingsStorage?.loadLastShownUpdateVersionCode() ?: 0L
        val highestShown = maxOf(lastShownUpdateVersionCode, persisted)
        if (info.versionCode <= highestShown) {
            lastShownUpdateVersionCode = highestShown
            return false
        }
        lastShownUpdateVersionCode = info.versionCode
        settingsStorage?.saveLastShownUpdateVersionCode(info.versionCode)
        return true
    }

    /** Runs once on app launch off the main thread; fails silently with zero delay or message. */
    fun checkForUpdatesOnLaunch(installedVersionCode: Long) {
        if (hasRunLaunchUpdateCheck) return
        hasRunLaunchUpdateCheck = true
        viewModelScope.launch {
            val result = try {
                updateChecker(installedVersionCode)
            } catch (_: Throwable) {
                UpdateCheckResult.Failed
            }
            if (result is UpdateCheckResult.UpdateAvailable && recordAndShouldShowUpdateDialog(result.info)) {
                _uiState.update { it.copy(availableUpdate = result.info) }
            }
        }
    }

    /** Runs an on-demand update check from Settings and speaks the result aloud. */
    fun checkForUpdatesManually(installedVersionCode: Long) {
        if (_uiState.value.isCheckingForUpdates) return
        _uiState.update { it.copy(isCheckingForUpdates = true) }
        updateJob?.cancel()
        updateJob = viewModelScope.launch {
            val result = try {
                updateChecker(installedVersionCode)
            } catch (_: Throwable) {
                UpdateCheckResult.Failed
            }
            val dialogUpdate = if (result is UpdateCheckResult.UpdateAvailable) {
                result.info
            } else {
                null
            }
            _uiState.update { state ->
                state.copy(
                    isCheckingForUpdates = false,
                    availableUpdate = dialogUpdate ?: state.availableUpdate
                )
            }
            val message = when (result) {
                is UpdateCheckResult.UpdateAvailable ->
                    ChessStrings.updateAvailableAnnouncement(result.info.versionName, lang)
                UpdateCheckResult.UpToDate ->
                    ChessStrings.updateLatestVersionAnnouncement(lang)
                UpdateCheckResult.Failed ->
                    ChessStrings.updateCheckFailedAnnouncement(lang)
            }
            emitFeedback(message, cue = null, forceRepeat = true)
        }
    }

    /** Closes the update dialog and continues normally. */
    fun dismissUpdateDialog() {
        _uiState.update { it.copy(availableUpdate = null) }
    }

    // ------------------------------------------------------------------------
    // Settings, TTS & Permanent Custom Sounds State Sync
    // ------------------------------------------------------------------------

    fun applyInitialSettings(
        language: AppLanguage,
        playerName: String = "",
        playerRating: Int = 0,
        gamesPlayed: Int = 0,
        gamesWon: Int = 0,
        gamesDrawn: Int = 0,
        enginePackage: String?,
        voiceName: String?,
        soundChoices: Map<SoundEvent, SoundChoice?>,
        customSounds: Map<SoundEvent, List<CustomSoundEntry>> = emptyMap(),
        soundEnabled: Map<SoundEvent, Boolean> = emptyMap(),
        moveExplanationEnabled: Boolean = true,
        moveAndExplanationEnabled: Boolean = true,
        turnAnnouncementEnabled: Boolean = true,
        listeningAnnouncementEnabled: Boolean = true,
        recognisedMoveAnnouncementEnabled: Boolean = true,
        questionAnnouncementEnabled: Boolean = true,
        optionsAnnouncementEnabled: Boolean = true,
        speechRate: Float = SpeechRateConfig.DEFAULT_RATE,
        bgMusicTracks: List<CustomSoundEntry> = emptyList(),
        bgMusicEnabled: Boolean = false,
        bgMusicVolume: Int = BackgroundMusicPlayer.DEFAULT_VOLUME,
        bgMusicSelectedTrackId: String? = null,
        bgMusicDuckingEnabled: Boolean = true,
        defaultEngine: EngineChoice = EngineChoice.CLASSIC,
        separateEnginesEnabled: Boolean = false,
        whiteEngineChoice: EngineChoice = EngineChoice.CLASSIC,
        blackEngineChoice: EngineChoice = EngineChoice.CLASSIC,
        vsComputerStockfishRating: Int = StockfishRatings.DEFAULT_RATING,
        whiteStockfishRating: Int = StockfishRatings.DEFAULT_RATING,
        blackStockfishRating: Int = StockfishRatings.DEFAULT_RATING,
        vsComputerMaiaRating: Int = MaiaRatings.DEFAULT_RATING,
        whiteMaiaRating: Int = MaiaRatings.DEFAULT_RATING,
        blackMaiaRating: Int = MaiaRatings.DEFAULT_RATING,
        vsComputerLeelaLevel: Int = LeelaStrength.DEFAULT_LEVEL,
        whiteLeelaLevel: Int = LeelaStrength.DEFAULT_LEVEL,
        blackLeelaLevel: Int = LeelaStrength.DEFAULT_LEVEL,
        demoWhiteLevel: Int = 1,
        demoBlackLevel: Int = 1,
        voiceInputLanguage: VoiceInputLanguage = VoiceInputLanguage.HINDI,
        hasMicPermission: Boolean = false,
        downloadedVoicePacks: Set<VoiceInputLanguage> = emptySet(),
        maiaActiveModelId: String = "",
        downloadedMaiaModels: Set<MaiaModel> = emptySet(),
        leelaActiveNetworkId: String = LeelaNetwork.DEFAULT.id,
        downloadedLeelaNetworks: Set<LeelaNetwork> = emptySet(),
        leelaNetworkInstalled: Boolean = false,
        settingsStorage: SettingsStorage? = this.settingsStorage
    ) {
        this.settingsStorage = settingsStorage
        lastShownUpdateVersionCode = maxOf(
            lastShownUpdateVersionCode,
            settingsStorage?.loadLastShownUpdateVersionCode() ?: 0L
        )
        val normalizedCustom = SoundEvent.entries.associateWith { event ->
            customSounds[event].orEmpty()
        }
        val normalizedChoices: Map<SoundEvent, SoundChoice?> = SoundEvent.entries.associateWith { event ->
            val saved = if (soundChoices.containsKey(event)) soundChoices[event] else SoundChoice.DEFAULT
            if (saved is SoundChoice.CustomFile) {
                val list = normalizedCustom[event].orEmpty()
                if (list.any { it.id == saved.id || it.uri == saved.uri }) saved else null
            } else {
                saved
            }
        }
        val normalizedEnabled = SoundEvent.entries.associateWith { event ->
            soundEnabled[event] ?: true
        }
        val normalizedSpeechRate = SpeechRateConfig.normalize(speechRate)
        val resolvedPlayerName = playerName.trim()
        val resolvedGamesPlayed = gamesPlayed.coerceAtLeast(0)
        val resolvedGamesWon = gamesWon.coerceIn(0, resolvedGamesPlayed)
        val resolvedGamesDrawn = gamesDrawn.coerceIn(0, resolvedGamesPlayed - resolvedGamesWon)
        val resolvedRating = PlayerRating.clamp(playerRating)
        val validBgTrackId = bgMusicSelectedTrackId?.takeIf { id -> bgMusicTracks.any { it.id == id } }
        val clampedBgVolume = bgMusicVolume.coerceIn(
            BackgroundMusicPlayer.MIN_VOLUME,
            BackgroundMusicPlayer.MAX_VOLUME
        )
        _uiState.update {
            it.copy(
                selectedLanguage = language,
                playerName = resolvedPlayerName,
                playerRating = resolvedRating,
                gamesPlayed = resolvedGamesPlayed,
                gamesWon = resolvedGamesWon,
                gamesDrawn = resolvedGamesDrawn,
                screen = if (resolvedPlayerName.isBlank()) AppScreen.Welcome else AppScreen.Start,
                selectedEnginePackage = enginePackage,
                selectedVoiceName = voiceName,
                defaultEngine = defaultEngine,
                separateEnginesEnabled = separateEnginesEnabled,
                whiteEngineChoice = whiteEngineChoice,
                blackEngineChoice = blackEngineChoice,
                vsComputerStockfishRating = StockfishRatings.normalize(vsComputerStockfishRating),
                whiteStockfishRating = StockfishRatings.normalize(whiteStockfishRating),
                blackStockfishRating = StockfishRatings.normalize(blackStockfishRating),
                vsComputerMaiaRating = MaiaRatings.normalize(vsComputerMaiaRating),
                whiteMaiaRating = MaiaRatings.normalize(whiteMaiaRating),
                blackMaiaRating = MaiaRatings.normalize(blackMaiaRating),
                vsComputerLeelaLevel = LeelaStrength.normalize(vsComputerLeelaLevel),
                whiteLeelaLevel = LeelaStrength.normalize(whiteLeelaLevel),
                blackLeelaLevel = LeelaStrength.normalize(blackLeelaLevel),
                demoWhiteLevel = demoWhiteLevel.coerceIn(1, 10),
                demoBlackLevel = demoBlackLevel.coerceIn(1, 10),
                soundChoices = normalizedChoices,
                soundEnabled = normalizedEnabled,
                customSounds = normalizedCustom,
                moveExplanationEnabled = moveExplanationEnabled,
                moveAndExplanationEnabled = moveAndExplanationEnabled,
                turnAnnouncementEnabled = turnAnnouncementEnabled,
                listeningAnnouncementEnabled = listeningAnnouncementEnabled,
                recognisedMoveAnnouncementEnabled = recognisedMoveAnnouncementEnabled,
                questionAnnouncementEnabled = questionAnnouncementEnabled,
                optionsAnnouncementEnabled = optionsAnnouncementEnabled,
                speechRate = normalizedSpeechRate,
                bgMusicTracks = bgMusicTracks,
                bgMusicEnabled = bgMusicEnabled,
                bgMusicVolume = clampedBgVolume,
                bgMusicSelectedTrackId = validBgTrackId,
                bgMusicDuckingEnabled = bgMusicDuckingEnabled,
                draftBgMusicEnabled = bgMusicEnabled && validBgTrackId != null,
                draftBgMusicVolume = clampedBgVolume,
                draftBgMusicSelectedTrackId = validBgTrackId,
                draftBgMusicDuckingEnabled = bgMusicDuckingEnabled,
                isBgMusicPreviewPlaying = bgMusicEnabled && validBgTrackId != null,
                voiceInputLanguage = voiceInputLanguage,
                hasMicPermission = hasMicPermission,
                downloadedVoicePacks = downloadedVoicePacks,
                maiaActiveModelId = maiaActiveModelId,
                downloadedMaiaModels = downloadedMaiaModels,
                leelaActiveNetworkId = LeelaNetwork.fromId(leelaActiveNetworkId).id,
                downloadedLeelaNetworks = downloadedLeelaNetworks,
                leelaNetworkInstalled = leelaNetworkInstalled ||
                    (LeelaNetwork.fromId(leelaActiveNetworkId) in downloadedLeelaNetworks)
            )
        }
        MaiaEngine.setActiveModel(MaiaModel.fromId(maiaActiveModelId))
        LeelaEngine.setActiveNetwork(LeelaNetwork.fromId(leelaActiveNetworkId))
    }

    fun updateTtsState(
        engines: List<TtsEngineOption>,
        activeEnginePackage: String?,
        voices: List<TtsVoiceOption>,
        activeVoiceName: String?,
        supportsHindi: Boolean
    ) {
        _uiState.update {
            it.copy(
                availableEngines = engines,
                selectedEnginePackage = activeEnginePackage ?: it.selectedEnginePackage,
                availableVoices = voices,
                selectedVoiceName = activeVoiceName,
                voiceSupportsHindi = supportsHindi
            )
        }
    }

    fun onLanguageUpdated(
        language: AppLanguage,
        activeVoiceName: String?,
        supportsHindi: Boolean,
        activeEnginePackage: String? = null
    ) {
        _uiState.update { state ->
            val filteredEngines = ChessAudioController.filterEnginesForLanguage(state.availableEngines, language)
            val resolvedEngine = activeEnginePackage
                ?: ChessAudioController.resolveEngineForLanguage(
                    state.selectedEnginePackage,
                    filteredEngines,
                    language
                )?.packageName
                ?: state.selectedEnginePackage
            val filteredVoices = ChessAudioController.filterVoicesForLanguage(state.availableVoices, language)
            val resolvedVoice = activeVoiceName
                ?: ChessAudioController.resolveVoiceForLanguage(state.selectedVoiceName, filteredVoices, language)?.name
            state.copy(
                selectedLanguage = language,
                selectedEnginePackage = resolvedEngine,
                availableVoices = if (state.availableVoices.isEmpty()) state.availableVoices else filteredVoices,
                selectedVoiceName = resolvedVoice,
                voiceSupportsHindi = supportsHindi
            )
        }
    }

    fun onVoiceUpdated(voiceName: String, supportsHindi: Boolean) {
        _uiState.update {
            it.copy(
                selectedVoiceName = voiceName,
                voiceSupportsHindi = supportsHindi
            )
        }
    }

    fun openEngineSettings() {
        _uiState.update {
            it.copy(
                screen = AppScreen.EngineSettings,
                draftSoundChoice = null,
                playingSoundPreviewKey = null,
                previewingBgMusicTrackId = null
            )
        }
    }

    fun selectDefaultEngine(choice: EngineChoice) {
        _uiState.update { it.copy(defaultEngine = choice) }
        settingsStorage?.saveDefaultEngineChoice(choice)
        shutdownStockfishIfUnused()
        shutdownMaiaIfUnused()
        shutdownLeelaIfUnused()
    }

    fun setSeparateEnginesEnabled(enabled: Boolean) {
        _uiState.update { it.copy(separateEnginesEnabled = enabled) }
        settingsStorage?.saveSeparateEnginesEnabled(enabled)
        shutdownStockfishIfUnused()
        shutdownMaiaIfUnused()
        shutdownLeelaIfUnused()
    }

    fun selectWhiteEngine(choice: EngineChoice) {
        _uiState.update { it.copy(whiteEngineChoice = choice) }
        settingsStorage?.saveWhiteEngineChoice(choice)
        shutdownStockfishIfUnused()
        shutdownMaiaIfUnused()
        shutdownLeelaIfUnused()
    }

    fun selectBlackEngine(choice: EngineChoice) {
        _uiState.update { it.copy(blackEngineChoice = choice) }
        settingsStorage?.saveBlackEngineChoice(choice)
        shutdownStockfishIfUnused()
        shutdownMaiaIfUnused()
        shutdownLeelaIfUnused()
    }

    fun setVsComputerStockfishRating(rating: Int) {
        val normalized = StockfishRatings.normalize(rating)
        _uiState.update { it.copy(vsComputerStockfishRating = normalized) }
        settingsStorage?.saveVsComputerStockfishRating(normalized)
    }

    fun setWhiteStockfishRating(rating: Int) {
        val normalized = StockfishRatings.normalize(rating)
        _uiState.update { it.copy(whiteStockfishRating = normalized) }
        settingsStorage?.saveWhiteStockfishRating(normalized)
    }

    fun setBlackStockfishRating(rating: Int) {
        val normalized = StockfishRatings.normalize(rating)
        _uiState.update { it.copy(blackStockfishRating = normalized) }
        settingsStorage?.saveBlackStockfishRating(normalized)
    }

    fun setVsComputerMaiaRating(rating: Int) {
        val normalized = MaiaRatings.normalize(rating)
        _uiState.update { it.copy(vsComputerMaiaRating = normalized) }
        settingsStorage?.saveVsComputerMaiaRating(normalized)
    }

    fun setWhiteMaiaRating(rating: Int) {
        val normalized = MaiaRatings.normalize(rating)
        _uiState.update { it.copy(whiteMaiaRating = normalized) }
        settingsStorage?.saveWhiteMaiaRating(normalized)
    }

    fun setBlackMaiaRating(rating: Int) {
        val normalized = MaiaRatings.normalize(rating)
        _uiState.update { it.copy(blackMaiaRating = normalized) }
        settingsStorage?.saveBlackMaiaRating(normalized)
    }

    fun setVsComputerLeelaLevel(level: Int) {
        val normalized = LeelaStrength.normalize(level)
        _uiState.update { it.copy(vsComputerLeelaLevel = normalized) }
        settingsStorage?.saveVsComputerLeelaLevel(normalized)
    }

    fun setWhiteLeelaLevel(level: Int) {
        val normalized = LeelaStrength.normalize(level)
        _uiState.update { it.copy(whiteLeelaLevel = normalized) }
        settingsStorage?.saveWhiteLeelaLevel(normalized)
    }

    fun setBlackLeelaLevel(level: Int) {
        val normalized = LeelaStrength.normalize(level)
        _uiState.update { it.copy(blackLeelaLevel = normalized) }
        settingsStorage?.saveBlackLeelaLevel(normalized)
    }

    fun effectiveWhiteEngine(): EngineChoice = with(_uiState.value) {
        if (separateEnginesEnabled) whiteEngineChoice else defaultEngine
    }

    fun effectiveBlackEngine(): EngineChoice = with(_uiState.value) {
        if (separateEnginesEnabled) blackEngineChoice else defaultEngine
    }

    private fun isStockfishConfiguredOrActiveInDemo(): Boolean {
        val state = _uiState.value
        val configured = if (state.separateEnginesEnabled) {
            state.whiteEngineChoice == EngineChoice.STOCKFISH ||
                state.blackEngineChoice == EngineChoice.STOCKFISH
        } else {
            state.defaultEngine == EngineChoice.STOCKFISH
        }
        val activeDemo = (state.screen == AppScreen.Board) &&
            (state.mode as? GameMode.Demo)?.let {
                it.whiteEngine == EngineChoice.STOCKFISH || it.blackEngine == EngineChoice.STOCKFISH
            } == true
        val activeVsComputer = (state.screen == AppScreen.Board) &&
            (state.mode as? GameMode.VsComputer)?.engine == EngineChoice.STOCKFISH
        return configured || activeDemo || activeVsComputer
    }

    private fun shutdownStockfishIfUnused() {
        if (!isStockfishConfiguredOrActiveInDemo()) {
            warmupJob?.cancel()
            warmupJob = null
            StockfishEngine.shutdown()
        }
    }

    private fun warmupStockfishInBackground() {
        warmupJob?.cancel()
        warmupJob = viewModelScope.launch(computeDispatcher) {
            StockfishEngine.ensureStarted()
            StockfishEngine.warmUp()
        }
    }

    private fun stockfishFallbackLine(lang: AppLanguage): String = when (StockfishEngine.lastFailure) {
        StockfishEngine.StockfishFailure.HANDSHAKE_FAILED,
        StockfishEngine.StockfishFailure.MOVE_FAILED -> ChessStrings.stockfishTimeoutAnnouncement(lang)
        StockfishEngine.StockfishFailure.START_FAILED -> ChessStrings.stockfishStartFailedAnnouncement(lang)
        else -> ChessStrings.stockfishFallbackAnnouncement(lang)
    }

    private fun isMaiaConfiguredOrActiveInDemo(): Boolean {
        val state = _uiState.value
        val configured = if (state.separateEnginesEnabled) {
            state.whiteEngineChoice == EngineChoice.MAIA ||
                state.blackEngineChoice == EngineChoice.MAIA
        } else {
            state.defaultEngine == EngineChoice.MAIA
        }
        val activeDemo = (state.screen == AppScreen.Board) &&
            (state.mode as? GameMode.Demo)?.let {
                it.whiteEngine == EngineChoice.MAIA || it.blackEngine == EngineChoice.MAIA
            } == true
        val activeVsComputer = (state.screen == AppScreen.Board) &&
            (state.mode as? GameMode.VsComputer)?.engine == EngineChoice.MAIA
        return configured || activeDemo || activeVsComputer
    }

    private fun shutdownMaiaIfUnused() {
        if (!isMaiaConfiguredOrActiveInDemo()) {
            maiaWarmupJob?.cancel()
            maiaWarmupJob = null
            MaiaEngine.shutdown()
        }
    }

    private fun warmupMaiaInBackground() {
        maiaWarmupJob?.cancel()
        maiaWarmupJob = viewModelScope.launch(computeDispatcher) {
            MaiaEngine.ensureLoaded()
        }
    }

    private fun isLeelaConfiguredOrActiveInDemo(): Boolean {
        val state = _uiState.value
        val configured = if (state.separateEnginesEnabled) {
            state.whiteEngineChoice == EngineChoice.LEELA ||
                state.blackEngineChoice == EngineChoice.LEELA
        } else {
            state.defaultEngine == EngineChoice.LEELA
        }
        val activeDemo = (state.screen == AppScreen.Board) &&
            (state.mode as? GameMode.Demo)?.let {
                it.whiteEngine == EngineChoice.LEELA || it.blackEngine == EngineChoice.LEELA
            } == true
        val activeVsComputer = (state.screen == AppScreen.Board) &&
            (state.mode as? GameMode.VsComputer)?.engine == EngineChoice.LEELA
        return configured || activeDemo || activeVsComputer
    }

    private fun shutdownLeelaIfUnused() {
        if (!isLeelaConfiguredOrActiveInDemo()) {
            leelaWarmupJob?.cancel()
            leelaWarmupJob = null
            LeelaEngine.shutdown()
        }
    }

    private fun warmupLeelaInBackground() {
        leelaWarmupJob?.cancel()
        leelaWarmupJob = viewModelScope.launch(computeDispatcher) {
            if (LeelaEngine.isNetworkInstalled()) {
                LeelaEngine.ensureStarted()
            }
        }
    }

    fun openLeelaNetworkScreen() {
        _uiState.update {
            it.copy(
                screen = AppScreen.LeelaNetwork,
                draftSoundChoice = null,
                playingSoundPreviewKey = null,
                previewingBgMusicTrackId = null
            )
        }
    }

    fun backFromLeelaNetworkScreen() {
        _uiState.update { it.copy(screen = AppScreen.EngineSettings) }
    }

    fun updateDownloadedLeelaNetworks(networks: Set<LeelaNetwork>) {
        _uiState.update { state ->
            val active = LeelaNetwork.fromId(state.leelaActiveNetworkId)
            state.copy(
                downloadedLeelaNetworks = networks,
                leelaNetworkInstalled = active in networks
            )
        }
    }

    fun updateLeelaNetworkInstalled(installed: Boolean) {
        _uiState.update { it.copy(leelaNetworkInstalled = installed) }
    }

    fun selectLeelaNetwork(network: LeelaNetwork) {
        val message = ChessStrings.leelaNetworkInUse(network.label, lang)
        hasAnnouncedLeelaFallback = false
        _uiState.update { state ->
            state.copy(
                leelaActiveNetworkId = network.id,
                leelaNetworkInstalled = network in state.downloadedLeelaNetworks,
                lastAnnouncement = message
            )
        }
        settingsStorage?.saveLeelaActiveNetworkId(network.id)
        LeelaEngine.setActiveNetwork(network)
        emitFeedback(message, null, forceRepeat = true)
    }

    fun setLeelaDownloading(network: LeelaNetwork?, progress: Float = 0f) {
        if (network == null) {
            lastAnnouncedLeelaDownloadStep = 0
            _uiState.update { it.copy(leelaDownload = null) }
            return
        }
        val clamped = progress.coerceIn(0f, 1f)
        val percent = (clamped * 100f).roundToInt().coerceIn(0, 100)
        val prev = _uiState.value.leelaDownload
        val isStarting = prev == null || prev.network != network
        val spokenMessage: String? = if (isStarting) {
            lastAnnouncedLeelaDownloadStep = 0
            ChessStrings.leelaDownloadStarted(network.label, lang)
        } else {
            val step = (percent / 10) * 10
            if (step >= 10 && step < 100 && step > lastAnnouncedLeelaDownloadStep) {
                lastAnnouncedLeelaDownloadStep = step
                ChessStrings.leelaDownloadProgress(network.label, percent, lang)
            } else {
                null
            }
        }
        _uiState.update {
            it.copy(
                leelaDownload = LeelaDownloadState(network = network, progress = clamped),
                lastAnnouncement = spokenMessage ?: it.lastAnnouncement
            )
        }
        if (spokenMessage != null) {
            emitFeedback(spokenMessage, null, forceRepeat = true)
        }
    }

    fun onLeelaDownloadReady(network: LeelaNetwork) {
        val message = ChessStrings.leelaDownloadReady(network.label, lang)
        hasAnnouncedLeelaFallback = false
        _uiState.update { state ->
            state.copy(
                leelaActiveNetworkId = network.id,
                downloadedLeelaNetworks = state.downloadedLeelaNetworks + network,
                leelaNetworkInstalled = true,
                leelaDownload = null,
                lastAnnouncement = message
            )
        }
        settingsStorage?.saveLeelaActiveNetworkId(network.id)
        LeelaEngine.setActiveNetwork(network)
        emitFeedback(message, null, forceRepeat = true)
    }

    fun onLeelaDownloadFailed(network: LeelaNetwork) {
        val message = ChessStrings.leelaDownloadFailed(network.label, lang)
        _uiState.update {
            it.copy(
                leelaDownload = null,
                lastAnnouncement = message
            )
        }
        emitFeedback(message, null, forceRepeat = true)
    }

    fun onLeelaDownloadCancelled() {
        val message = ChessStrings.leelaDownloadCancelled(lang)
        _uiState.update {
            it.copy(
                leelaDownload = null,
                lastAnnouncement = message
            )
        }
        emitFeedback(message, null, forceRepeat = true)
    }

    fun onLeelaNetworkDeleted(network: LeelaNetwork, nextInUse: LeelaNetwork?) {
        val message = if (nextInUse == null) {
            ChessStrings.leelaNetworkDeleted(network.label, lang)
        } else {
            ChessStrings.leelaNetworkDeletedAndSwitched(network.label, nextInUse.label, lang)
        }
        var updatedActiveId = _uiState.value.leelaActiveNetworkId
        var activeChanged = false
        var wasInUse = false
        _uiState.update { state ->
            val remaining = state.downloadedLeelaNetworks - network
            wasInUse = state.leelaActiveNetworkId == network.id
            activeChanged = nextInUse != null || wasInUse
            val nextId = when {
                nextInUse != null -> nextInUse.id
                wasInUse -> LeelaNetwork.DEFAULT.id
                else -> state.leelaActiveNetworkId
            }
            updatedActiveId = nextId
            state.copy(
                downloadedLeelaNetworks = remaining,
                leelaActiveNetworkId = nextId,
                leelaNetworkInstalled = LeelaNetwork.fromId(nextId) in remaining,
                lastAnnouncement = message
            )
        }
        settingsStorage?.saveLeelaActiveNetworkId(updatedActiveId)
        if (activeChanged) {
            if (nextInUse != null) {
                LeelaEngine.setActiveNetwork(nextInUse)
            } else if (wasInUse) {
                LeelaEngine.setActiveNetwork(LeelaNetwork.DEFAULT)
                LeelaEngine.shutdown()
            }
        }
        emitFeedback(message, null, forceRepeat = true)
    }

    fun openMaiaModelScreen() {
        _uiState.update {
            it.copy(
                screen = AppScreen.MaiaModel,
                draftSoundChoice = null,
                playingSoundPreviewKey = null,
                previewingBgMusicTrackId = null
            )
        }
    }

    fun backFromMaiaModelScreen() {
        _uiState.update { it.copy(screen = AppScreen.EngineSettings) }
    }

    fun setMaiaActiveModel(model: MaiaModel?) {
        val id = model?.id.orEmpty()
        _uiState.update { it.copy(maiaActiveModelId = id) }
        settingsStorage?.saveMaiaActiveModelId(id)
        MaiaEngine.setActiveModel(model)
    }

    fun updateDownloadedMaiaModels(models: Set<MaiaModel>) {
        _uiState.update { it.copy(downloadedMaiaModels = models) }
    }

    fun setMaiaDownloading(model: MaiaModel?, progress: Float = 0f) {
        if (model == null) {
            lastAnnouncedMaiaDownloadStep = 0
            _uiState.update { it.copy(maiaDownload = null) }
            return
        }
        val clamped = progress.coerceIn(0f, 1f)
        val percent = (clamped * 100f).roundToInt().coerceIn(0, 100)
        val prev = _uiState.value.maiaDownload
        val isStarting = prev == null || prev.model != model
        val spokenMessage: String? = if (isStarting) {
            lastAnnouncedMaiaDownloadStep = 0
            ChessStrings.maiaDownloadStarted(model.label, lang)
        } else {
            val step = (percent / 10) * 10
            if (step >= 10 && step < 100 && step > lastAnnouncedMaiaDownloadStep) {
                lastAnnouncedMaiaDownloadStep = step
                ChessStrings.maiaDownloadProgress(model.label, percent, lang)
            } else {
                null
            }
        }
        _uiState.update {
            it.copy(
                maiaDownload = MaiaDownloadState(model, clamped),
                lastAnnouncement = spokenMessage ?: it.lastAnnouncement
            )
        }
        if (spokenMessage != null) {
            emitFeedback(spokenMessage, null, forceRepeat = true)
        }
    }

    fun useMaiaModel(model: MaiaModel) {
        val message = ChessStrings.maiaModelInUse(model.label, lang)
        _uiState.update {
            it.copy(
                maiaActiveModelId = model.id,
                lastAnnouncement = message
            )
        }
        settingsStorage?.saveMaiaActiveModelId(model.id)
        MaiaEngine.setActiveModel(model)
        emitFeedback(message, null, forceRepeat = true)
    }

    fun onMaiaModelDeleted(model: MaiaModel, nextInUse: MaiaModel?) {
        val message = if (nextInUse == null) {
            ChessStrings.maiaModelDeleted(model.label, lang)
        } else {
            ChessStrings.maiaModelDeletedAndSwitched(model.label, nextInUse.label, lang)
        }
        var updatedActiveId = _uiState.value.maiaActiveModelId
        var activeModelChanged = false
        _uiState.update { state ->
            val remaining = state.downloadedMaiaModels - model
            val changed = nextInUse != null || state.maiaActiveModelId == model.id
            activeModelChanged = changed
            val nextId = if (changed) {
                nextInUse?.id.orEmpty()
            } else {
                state.maiaActiveModelId
            }
            updatedActiveId = nextId
            state.copy(
                downloadedMaiaModels = remaining,
                maiaActiveModelId = nextId,
                lastAnnouncement = message
            )
        }
        settingsStorage?.saveMaiaActiveModelId(updatedActiveId)
        if (activeModelChanged) {
            MaiaEngine.setActiveModel(MaiaModel.fromId(updatedActiveId))
        }
        emitFeedback(message, null, forceRepeat = true)
    }

    fun onMaiaDownloadReady(model: MaiaModel) {
        val message = ChessStrings.maiaDownloadReady(model.label, lang)
        var savedId: String? = null
        _uiState.update { state ->
            val noModelInUse = state.maiaActiveModelId.isBlank() ||
                MaiaModel.fromId(state.maiaActiveModelId) == null
            val nextActiveId = if (noModelInUse) {
                savedId = model.id
                model.id
            } else {
                state.maiaActiveModelId
            }
            state.copy(
                maiaActiveModelId = nextActiveId,
                lastAnnouncement = message
            )
        }
        if (savedId != null) {
            settingsStorage?.saveMaiaActiveModelId(savedId)
            MaiaEngine.setActiveModel(model)
        }
        emitFeedback(message, null, forceRepeat = true)
    }

    fun onMaiaDownloadFailed(model: MaiaModel) {
        val message = ChessStrings.maiaDownloadFailed(model.label, lang)
        _uiState.update { it.copy(lastAnnouncement = message) }
        emitFeedback(message, null, forceRepeat = true)
    }

    fun onMaiaDownloadCancelled() {
        val message = ChessStrings.maiaDownloadCancelled(lang)
        _uiState.update { it.copy(lastAnnouncement = message) }
        emitFeedback(message, null, forceRepeat = true)
    }

    fun openAnnouncementSettings() {
        _uiState.update {
            it.copy(
                screen = AppScreen.AnnouncementSettings,
                draftSoundChoice = null,
                playingSoundPreviewKey = null,
                previewingBgMusicTrackId = null,
                returnFocusToAnnouncementSettings = false
            )
        }
    }

    fun openTtsAndLanguageSettings() {
        _uiState.update {
            it.copy(
                screen = AppScreen.TtsAndLanguageSettings,
                draftSoundChoice = null,
                playingSoundPreviewKey = null,
                previewingBgMusicTrackId = null,
                returnFocusToAnnouncementSettings = false
            )
        }
    }

    fun openVoiceInputSettings() {
        _uiState.update {
            it.copy(
                screen = AppScreen.VoiceInputSettings,
                draftSoundChoice = null,
                playingSoundPreviewKey = null,
                previewingBgMusicTrackId = null
            )
        }
    }

    fun selectVoiceInputLanguage(language: VoiceInputLanguage) {
        _uiState.update { it.copy(voiceInputLanguage = language) }
        settingsStorage?.saveVoiceInputLanguage(language)
    }

    fun setHasMicPermission(granted: Boolean) {
        _uiState.update { it.copy(hasMicPermission = granted) }
    }

    fun updateDownloadedVoicePacks(packs: Set<VoiceInputLanguage>) {
        _uiState.update { it.copy(downloadedVoicePacks = packs) }
    }

    fun setVoicePackDownloading(language: VoiceInputLanguage?, progress: Float = 0f) {
        _uiState.update {
            it.copy(
                downloadingVoicePack = language,
                voicePackDownloadProgress = progress.coerceIn(0f, 1f)
            )
        }
    }

    fun onVoicePackDeleted(language: VoiceInputLanguage) {
        val message = ChessStrings.voiceModelDeleted(language, lang)
        _uiState.update {
            it.copy(
                downloadedVoicePacks = it.downloadedVoicePacks - language,
                downloadingVoicePack = if (it.downloadingVoicePack == language) null else it.downloadingVoicePack,
                voicePackDownloadProgress = if (it.downloadingVoicePack == language) 0f else it.voicePackDownloadProgress,
                lastAnnouncement = message
            )
        }
        emitFeedback(message, null, forceRepeat = true)
    }

    fun openSoundSettings() {
        _uiState.update {
            it.copy(
                screen = AppScreen.SoundSettings,
                draftSoundChoice = null,
                playingSoundPreviewKey = null,
                previewingBgMusicTrackId = null
            )
        }
    }

    fun openSoundPicker(event: SoundEvent) {
        val state = _uiState.value
        val current = if (state.isSoundEnabled(event)) state.soundChoices[event] else null
        _uiState.update {
            it.copy(
                screen = AppScreen.SoundPicker(event),
                draftSoundChoice = current,
                playingSoundPreviewKey = null
            )
        }
    }

    /**
     * Toggles a single game sound event ON or OFF immediately.
     * Turning OFF clears any selection and stops playback.
     * Turning ON leaves nothing selected and plays nothing until a row is tapped.
     */
    fun setSoundEventEnabled(event: SoundEvent, enabled: Boolean) {
        _uiState.update { state ->
            val isViewingEvent = (state.screen as? AppScreen.SoundPicker)?.event == event
            state.copy(
                soundEnabled = state.soundEnabled + (event to enabled),
                soundChoices = state.soundChoices + (event to null),
                playingSoundPreviewKey = if (isViewingEvent) null else state.playingSoundPreviewKey,
                draftSoundChoice = if (isViewingEvent) null else state.draftSoundChoice
            )
        }
    }

    /**
     * Selects [choice] immediately for [event], turns the toggle ON, and persists it in state.
     * Returns the saved (event, choice) pair so MainActivity persists it and plays it immediately.
     */
    fun selectSoundImmediate(event: SoundEvent, choice: SoundChoice): Pair<SoundEvent, SoundChoice> {
        val key = soundPreviewKey(choice)
        _uiState.update { state ->
            state.copy(
                soundEnabled = state.soundEnabled + (event to true),
                soundChoices = state.soundChoices + (event to choice),
                draftSoundChoice = if ((state.screen as? AppScreen.SoundPicker)?.event == event) choice else state.draftSoundChoice,
                playingSoundPreviewKey = if ((state.screen as? AppScreen.SoundPicker)?.event == event) key else state.playingSoundPreviewKey
            )
        }
        return event to choice
    }

    /**
     * Selects [choice] for the active sound picker event, turns the toggle ON, and saves immediately.
     */
    fun selectDraftSound(choice: SoundChoice) {
        val activeEvent = (_uiState.value.screen as? AppScreen.SoundPicker)?.event ?: return
        selectSoundImmediate(activeEvent, choice)
    }

    fun onSoundPreviewFinished(previewKey: String) {
        _uiState.update { state ->
            if (state.playingSoundPreviewKey == previewKey) {
                state.copy(playingSoundPreviewKey = null)
            } else {
                state
            }
        }
    }

    fun stopSoundPreview() {
        _uiState.update { it.copy(playingSoundPreviewKey = null) }
    }

    /**
     * Permanently appends a chosen audio file to [event]'s sound list as an unselected row.
     */
    fun addCustomSound(
        event: SoundEvent,
        uri: String,
        displayName: String
    ): Pair<SoundChoice.CustomFile, List<CustomSoundEntry>> {
        val entry = CustomSoundEntry(
            id = "custom_${UUID.randomUUID()}",
            uri = uri,
            displayName = displayName.ifBlank { "Custom audio file" }
        )
        val updatedList = _uiState.value.customSounds[event].orEmpty() + entry
        val choice = SoundChoice.CustomFile(
            id = entry.id,
            uri = entry.uri,
            displayName = entry.displayName
        )
        _uiState.update {
            it.copy(
                customSounds = it.customSounds + (event to updatedList)
            )
        }
        return choice to updatedList
    }

    /**
     * Removes a custom sound entry from [event]'s list.
     * Clears selection if the removed sound was currently selected or saved.
     * Returns (updatedList, savedChoiceCleared).
     */
    fun removeCustomSound(
        event: SoundEvent,
        entryId: String
    ): Pair<List<CustomSoundEntry>, Boolean> {
        val current = _uiState.value
        val existingList = current.customSounds[event].orEmpty()
        val updatedList = existingList.filterNot { it.id == entryId }

        val draftWasRemoved = (current.draftSoundChoice as? SoundChoice.CustomFile)?.id == entryId
        val savedWasRemoved = (current.soundChoices[event] as? SoundChoice.CustomFile)?.id == entryId
        val previewWasRemoved = current.playingSoundPreviewKey == "custom:$entryId"

        _uiState.update {
            it.copy(
                customSounds = it.customSounds + (event to updatedList),
                draftSoundChoice = if (draftWasRemoved) null else it.draftSoundChoice,
                playingSoundPreviewKey = if (previewWasRemoved) null else it.playingSoundPreviewKey,
                soundChoices = if (savedWasRemoved) {
                    it.soundChoices + (event to null)
                } else {
                    it.soundChoices
                }
            )
        }
        return updatedList to savedWasRemoved
    }

    /** Leaves SoundPicker and returns to Sound settings (selections are already saved immediately). */
    fun closeSoundPickerWithoutSaving() {
        _uiState.update {
            it.copy(
                screen = AppScreen.SoundSettings,
                draftSoundChoice = null,
                playingSoundPreviewKey = null
            )
        }
    }

    // ------------------------------------------------------------------------
    // Background Music Settings (Immediate Save, Persistent Track List)
    // ------------------------------------------------------------------------

    fun openBackgroundMusicSettings(currentlyPlaying: Boolean = _uiState.value.bgMusicEnabled) {
        _uiState.update { state ->
            state.copy(
                screen = AppScreen.BackgroundMusicSettings,
                draftBgMusicEnabled = state.bgMusicEnabled,
                draftBgMusicVolume = state.bgMusicVolume,
                draftBgMusicSelectedTrackId = if (state.bgMusicEnabled) state.bgMusicSelectedTrackId else null,
                draftBgMusicDuckingEnabled = state.bgMusicDuckingEnabled,
                isBgMusicPreviewPlaying = currentlyPlaying && state.bgMusicEnabled && state.bgMusicSelectedTrackId != null,
                previewingBgMusicTrackId = null
            )
        }
    }

    /**
     * Toggles background music ON or OFF immediately.
     * Turning OFF clears the selected track and stops playback immediately.
     * Turning ON enables the list with nothing selected and plays nothing until a track is tapped.
     */
    fun setDraftBgMusicEnabled(enabled: Boolean): BgMusicToggleAction {
        if (enabled) {
            _uiState.update {
                it.copy(
                    bgMusicEnabled = true,
                    draftBgMusicEnabled = true,
                    bgMusicSelectedTrackId = null,
                    draftBgMusicSelectedTrackId = null,
                    previewingBgMusicTrackId = null,
                    playingSoundPreviewKey = null,
                    isBgMusicPreviewPlaying = false
                )
            }
            return BgMusicToggleAction(
                stopPreview = false,
                startMainFromBeginningUri = null,
                stopMain = false
            )
        }

        _uiState.update {
            it.copy(
                bgMusicEnabled = false,
                draftBgMusicEnabled = false,
                bgMusicSelectedTrackId = null,
                draftBgMusicSelectedTrackId = null,
                previewingBgMusicTrackId = null,
                isBgMusicPreviewPlaying = false
            )
        }
        return BgMusicToggleAction(
            stopPreview = true,
            startMainFromBeginningUri = null,
            stopMain = true
        )
    }

    /** Updates and immediately saves volume (1..10). */
    fun setDraftBgMusicVolume(volume: Int): Int {
        val clamped = volume.coerceIn(
            BackgroundMusicPlayer.MIN_VOLUME,
            BackgroundMusicPlayer.MAX_VOLUME
        )
        _uiState.update { it.copy(bgMusicVolume = clamped, draftBgMusicVolume = clamped) }
        return clamped
    }

    /** Updates and immediately saves Audio ducking toggle. */
    fun setDraftBgMusicDuckingEnabled(enabled: Boolean) {
        _uiState.update { it.copy(bgMusicDuckingEnabled = enabled, draftBgMusicDuckingEnabled = enabled) }
    }

    /**
     * Selects [trackId], turns background music ON, and saves permanently.
     * Returns the selected track so MainActivity plays it immediately.
     */
    fun selectBgMusicTrackImmediate(trackId: String): CustomSoundEntry? {
        val track = _uiState.value.bgMusicTracks.firstOrNull { it.id == trackId } ?: return null
        _uiState.update {
            it.copy(
                bgMusicEnabled = true,
                draftBgMusicEnabled = true,
                bgMusicSelectedTrackId = track.id,
                draftBgMusicSelectedTrackId = track.id,
                previewingBgMusicTrackId = null,
                isBgMusicPreviewPlaying = true
            )
        }
        return track
    }

    /** Permanently adds a chosen music file to the track list as an unselected row. */
    fun addBackgroundMusicTrack(
        uri: String,
        displayName: String
    ): Pair<CustomSoundEntry, List<CustomSoundEntry>> {
        val entry = CustomSoundEntry(
            id = "bgm_${UUID.randomUUID()}",
            uri = uri,
            displayName = displayName.ifBlank { "Music track" }
        )
        val updatedList = _uiState.value.bgMusicTracks + entry
        _uiState.update {
            it.copy(
                bgMusicTracks = updatedList
            )
        }
        return entry to updatedList
    }

    /**
     * Removes a track from the user's background music list.
     * Returns (updatedList, savedTrackCleared, stopPlaybackNow).
     */
    fun removeBackgroundMusicTrack(trackId: String): Triple<List<CustomSoundEntry>, Boolean, Boolean> {
        val cur = _uiState.value
        val updatedList = cur.bgMusicTracks.filterNot { it.id == trackId }
        val draftRemoved = cur.draftBgMusicSelectedTrackId == trackId
        val savedRemoved = cur.bgMusicSelectedTrackId == trackId
        val previewRemoved = cur.previewingBgMusicTrackId == trackId
        _uiState.update {
            it.copy(
                bgMusicTracks = updatedList,
                draftBgMusicSelectedTrackId = if (draftRemoved) null else it.draftBgMusicSelectedTrackId,
                isBgMusicPreviewPlaying = if (draftRemoved || savedRemoved) false else it.isBgMusicPreviewPlaying,
                previewingBgMusicTrackId = if (previewRemoved) null else it.previewingBgMusicTrackId,
                bgMusicSelectedTrackId = if (savedRemoved) null else it.bgMusicSelectedTrackId
            )
        }
        return Triple(updatedList, savedRemoved, draftRemoved || savedRemoved || previewRemoved)
    }

    /** Leaves Background music settings and returns to Sound settings (changes are already saved immediately). */
    fun closeBackgroundMusicSettings() {
        _uiState.update { state ->
            state.copy(
                screen = AppScreen.SoundSettings,
                draftBgMusicEnabled = state.bgMusicEnabled,
                draftBgMusicVolume = state.bgMusicVolume,
                draftBgMusicSelectedTrackId = state.bgMusicSelectedTrackId,
                draftBgMusicDuckingEnabled = state.bgMusicDuckingEnabled,
                previewingBgMusicTrackId = null
            )
        }
    }

    // ------------------------------------------------------------------------
    // Start Screen, Leave Confirmation & Focus Restoration
    // ------------------------------------------------------------------------

    private fun modeKeyFor(mode: GameMode): StartModeKey = when (mode) {
        is GameMode.TwoPlayers -> StartModeKey.TWO_PLAYERS
        is GameMode.VsComputer -> StartModeKey.VS_COMPUTER
        is GameMode.Demo -> StartModeKey.DEMO
        is GameMode.Puzzles -> StartModeKey.PUZZLES
    }

    /**
     * Triggered when the user presses Back or Menu during a game.
     * Shows a confirmation dialog during an in-progress game; exits directly if already ended.
     */
    fun requestLeaveGame() {
        val current = _uiState.value
        if (current.screen != AppScreen.Board) {
            openStartMenu()
            return
        }
        if (current.showEndDialog) {
            openStartMenu(focusMode = modeKeyFor(current.mode))
            return
        }
        // Pause active demo timer while the confirmation dialog is shown so moves don't play behind it.
        demoWasRunningBeforeLeaveDialog = current.isDemoRunning
        if (current.isDemoRunning) {
            cancelEngineJob()
        }
        _uiState.update {
            it.copy(
                showLeaveConfirmDialog = true,
                isDemoRunning = false,
                isComputerThinking = false
            )
        }
    }

    /** Dismisses the leave-game confirmation dialog and returns seamlessly to the active game. */
    fun cancelLeaveGame() {
        val shouldResumeDemo = demoWasRunningBeforeLeaveDialog
        demoWasRunningBeforeLeaveDialog = false
        val current = _uiState.value
        _uiState.update {
            it.copy(
                showLeaveConfirmDialog = false,
                isDemoRunning = shouldResumeDemo
            )
        }
        val demoMode = current.mode as? GameMode.Demo
        if (shouldResumeDemo && demoMode != null && !current.gameState.status.isGameOver) {
            launchLiveDemoLoop(
                whiteLevel = demoMode.whiteLevel,
                blackLevel = demoMode.blackLevel,
                userSide = demoMode.userSide,
                pattern = demoMode.pattern,
                whiteEngine = demoMode.whiteEngine,
                blackEngine = demoMode.blackEngine,
                whiteStockfishRating = demoMode.whiteStockfishRating,
                blackStockfishRating = demoMode.blackStockfishRating,
                whiteMaiaRating = demoMode.whiteMaiaRating,
                blackMaiaRating = demoMode.blackMaiaRating
            )
        }
    }

    /** Confirms leaving the current game and returns to Start with focus on the chosen mode button. */
    fun confirmLeaveGame() {
        demoWasRunningBeforeLeaveDialog = false
        val focusMode = modeKeyFor(_uiState.value.mode)
        openStartMenu(focusMode = focusMode)
    }

    /** Clears the one-shot Start screen focus request after TalkBack focus has been placed. */
    fun consumeReturnFocus() {
        _uiState.update { it.copy(returnFocusMode = null) }
    }

    fun consumeAnnouncementReturnFocus() {
        _uiState.update { it.copy(returnFocusToAnnouncementSettings = false) }
    }

    /** Saves the player's name for good and opens the home screen. */
    fun savePlayerName(rawName: String) {
        val name = rawName.trim()
        if (name.isEmpty()) return
        val message = ChessStrings.playerNameSaved(name, lang)
        _uiState.update { it.copy(playerName = name, screen = AppScreen.Start, lastAnnouncement = message) }
        emitFeedback(message, null, forceRepeat = true)
    }

    /** Clears the saved name and goes back to the welcome screen so a new one can be entered. */
    fun resetPlayerName() {
        val message = ChessStrings.playerNameReset(lang)
        _uiState.update { it.copy(playerName = "", screen = AppScreen.Welcome, lastAnnouncement = message) }
        emitFeedback(message, null, forceRepeat = true)
    }

    fun resetPlayerRating() {
        val message = ChessStrings.playerRatingReset(lang)
        _uiState.update { it.copy(playerRating = 0, gamesPlayed = 0, gamesWon = 0, gamesDrawn = 0, lastAnnouncement = message) }
        settingsStorage?.savePlayerRating(0)
        settingsStorage?.saveGamesPlayed(0)
        settingsStorage?.saveGamesWon(0)
        settingsStorage?.saveGamesDrawn(0)
        emitFeedback(message, null, forceRepeat = true)
    }

    fun openStartMenu(focusMode: StartModeKey? = null) {
        cancelEngineJob()
        demoWasRunningBeforeLeaveDialog = false
        activeEnPassantDemoPlan = null
        enPassantDemoStep = 0
        val resolvedFocus = focusMode ?: when (_uiState.value.screen) {
            AppScreen.VsComputerSetup -> StartModeKey.VS_COMPUTER
            AppScreen.DemoSetup -> StartModeKey.DEMO
            AppScreen.Board -> modeKeyFor(_uiState.value.mode)
            else -> null
        }
        _uiState.update {
            it.copy(
                screen = AppScreen.Start,
                selectedSquare = null,
                legalMovesForSelection = emptyList(),
                pendingPromotion = null,
                draftSoundChoice = null,
                showLeaveConfirmDialog = false,
                gameEndExplanation = "",
                currentMoveExplanation = "",
                isComputerThinking = false,
                isDemoRunning = false,
                isDemoPaused = false,
                isListeningForVoiceMove = false,
                returnFocusMode = resolvedFocus,
                returnFocusToAnnouncementSettings = false
            )
        }
    }

    // ------------------------------------------------------------------------
    // Learn tab (Chapters 1-4: Board, Pawn, Knight, Rook)
    // ------------------------------------------------------------------------

    fun openPlayTab() {
        val wasInLearn = isLearnScreen(_uiState.value.screen)
        if (wasInLearn) {
            _audioEvents.tryEmit(AudioFeedbackEvent(speech = "", stopOnly = true))
        }
        _uiState.update {
            it.copy(
                screen = AppScreen.Start,
                returnFocusMode = null,
                learnPracticeItems = emptyList(),
                learnPracticeIndex = 0,
                learnQuizQuestions = emptyList(),
                learnQuizIndex = 0,
                learnQuizFeedback = "",
                learnBoardTask = null,
                learnBoardState = ChessEngine.initialState(),
                learnBoardSelectedSquare = null,
                learnBoardMoveHistory = emptyList(),
                learnBoardFeedback = "",
                learnBoardTappedSquare = null,
                learnBoardPracticeComplete = false,
                learnPendingPromotion = null
            )
        }
    }

    fun openLearnTab() {
        val wasInLearn = isLearnScreen(_uiState.value.screen)
        if (wasInLearn && _uiState.value.screen != AppScreen.LearnParts) {
            _audioEvents.tryEmit(AudioFeedbackEvent(speech = "", stopOnly = true))
        }
        cancelEngineJob()
        _uiState.update {
            it.copy(
                screen = AppScreen.LearnParts,
                showLeaveConfirmDialog = false,
                returnFocusMode = null,
                isComputerThinking = false,
                isDemoRunning = false,
                isDemoPaused = false,
                isListeningForVoiceMove = false,
                learnPracticeItems = emptyList(),
                learnPracticeIndex = 0,
                learnQuizQuestions = emptyList(),
                learnQuizIndex = 0,
                learnQuizFeedback = "",
                learnBoardTask = null,
                learnBoardState = ChessEngine.initialState(),
                learnBoardSelectedSquare = null,
                learnBoardMoveHistory = emptyList(),
                learnBoardFeedback = "",
                learnBoardTappedSquare = null,
                learnBoardPracticeComplete = false,
                learnPendingPromotion = null
            )
        }
    }

    fun openLearnSection(sectionId: String = LearnContent.SECTION_THE_BASICS_ID) {
        val resolvedSection = LearnContent.sectionById(sectionId)
        _uiState.update {
            it.copy(
                screen = AppScreen.LearnSection,
                activeLearnSectionId = resolvedSection.id,
                learnPracticeItems = emptyList(),
                learnPracticeIndex = 0,
                learnQuizQuestions = emptyList(),
                learnQuizIndex = 0,
                learnQuizFeedback = "",
                learnBoardTask = null,
                learnBoardState = ChessEngine.initialState(),
                learnBoardSelectedSquare = null,
                learnBoardMoveHistory = emptyList(),
                learnBoardFeedback = "",
                learnBoardTappedSquare = null,
                learnBoardPracticeComplete = false,
                learnPendingPromotion = null
            )
        }
    }

    fun backFromLearnSection() {
        _audioEvents.tryEmit(AudioFeedbackEvent(speech = "", stopOnly = true))
        _uiState.update {
            it.copy(screen = AppScreen.LearnParts)
        }
    }

    fun openLearnLesson(partId: String = LearnContent.PART_1_ID) {
        val resolvedPart = LearnContent.partById(partId)
        _uiState.update {
            it.copy(
                screen = AppScreen.LearnLesson,
                activeLearnPartId = resolvedPart.id,
                learnPracticeItems = emptyList(),
                learnPracticeIndex = 0,
                learnQuizQuestions = emptyList(),
                learnQuizIndex = 0,
                learnQuizFeedback = "",
                learnBoardTask = null,
                learnBoardState = ChessEngine.initialState(),
                learnBoardSelectedSquare = null,
                learnBoardMoveHistory = emptyList(),
                learnBoardFeedback = "",
                learnBoardTappedSquare = null,
                learnBoardPracticeComplete = false,
                learnPendingPromotion = null
            )
        }
    }

    fun backFromLearnLesson() {
        _audioEvents.tryEmit(AudioFeedbackEvent(speech = "", stopOnly = true))
        _uiState.update {
            it.copy(screen = AppScreen.LearnParts)
        }
    }

    fun listenLearnLesson() {
        val state = _uiState.value
        val part = LearnContent.partById(state.activeLearnPartId)
        val parts = part.speechParts(state.selectedLanguage)
        recordAnnouncement(parts.joinToString(" "))
        _audioEvents.tryEmit(
            AudioFeedbackEvent(
                speech = parts.first(),
                forceRepeat = true,
                queuedParts = parts
            )
        )
    }

    fun startLearnPractice() {
        val state = _uiState.value
        val selectedLang = state.selectedLanguage
        val part = LearnContent.partById(state.activeLearnPartId)
        val previousSignature = lastLearnPracticeSignatureByPart[part.id].orEmpty()
        val items = LearnContent.buildMixedPracticeItems(
            part = part,
            previousSignature = previousSignature,
            random = learnRandom
        )
        lastLearnPracticeSignatureByPart[part.id] = items.map { it.signatureKey }
        val quizQuestions = items.filterIsInstance<LearnPracticeItem.Quiz>().map { it.question }
        lastLearnQuizPromptsByPart[part.id] = quizQuestions.map { it.promptEnglish }

        presentLearnPracticeItem(
            items = items,
            itemIndex = 0,
            selectedLang = selectedLang,
            praisePrefix = null,
            queueBehindCurrent = false
        )
    }

    private fun presentLearnPracticeItem(
        items: List<LearnPracticeItem>,
        itemIndex: Int,
        selectedLang: AppLanguage,
        praisePrefix: String?,
        queueBehindCurrent: Boolean
    ) {
        val safeIndex = itemIndex.coerceIn(0, items.lastIndex)
        val item = items[safeIndex]
        val currentState = _uiState.value
        val quizQuestions = items.filterIsInstance<LearnPracticeItem.Quiz>().map { it.question }
        val quizIndex = items.take(safeIndex).count { it is LearnPracticeItem.Quiz }

        when (item) {
            is LearnPracticeItem.Quiz -> {
                val promptParts = LearnContent.quizQuestionSpeechParts(
                    question = item.question,
                    lang = selectedLang,
                    includeQuestion = currentState.questionAnnouncementEnabled,
                    includeOptions = currentState.optionsAnnouncementEnabled
                )
                val speechParts = listOfNotNull(praisePrefix) + promptParts
                _uiState.update {
                    it.copy(
                        screen = AppScreen.LearnPracticeQuiz,
                        learnPracticeItems = items,
                        learnPracticeIndex = safeIndex,
                        learnQuizQuestions = quizQuestions,
                        learnQuizIndex = quizIndex,
                        learnQuizFeedback = praisePrefix.orEmpty(),
                        learnBoardTask = null,
                        learnBoardSelectedSquare = null,
                        learnBoardMoveHistory = emptyList(),
                        learnBoardFeedback = "",
                        learnBoardTappedSquare = null,
                        learnBoardPracticeComplete = false,
                        learnPendingPromotion = null
                    )
                }
                if (speechParts.isNotEmpty()) {
                    recordAnnouncement(speechParts.joinToString(" "))
                    _audioEvents.tryEmit(
                        AudioFeedbackEvent(
                            speech = speechParts.first(),
                            forceRepeat = true,
                            queuedParts = speechParts,
                            queueBehindCurrent = queueBehindCurrent
                        )
                    )
                }
            }

            is LearnPracticeItem.Practical -> {
                val prompt = item.task.prompt(selectedLang).takeIf { currentState.questionAnnouncementEnabled }
                val speechParts = listOfNotNull(praisePrefix, prompt)
                _uiState.update {
                    it.copy(
                        screen = AppScreen.LearnPracticeBoard,
                        learnPracticeItems = items,
                        learnPracticeIndex = safeIndex,
                        learnQuizQuestions = quizQuestions,
                        learnQuizIndex = quizIndex,
                        learnQuizFeedback = "",
                        learnBoardTask = item.task,
                        learnBoardState = item.task.initialBoardState(),
                        learnBoardSelectedSquare = null,
                        learnBoardMoveHistory = emptyList(),
                        learnBoardFeedback = "",
                        learnBoardTappedSquare = null,
                        learnBoardPracticeComplete = false,
                        learnPendingPromotion = null
                    )
                }
                if (speechParts.isNotEmpty()) {
                    recordAnnouncement(speechParts.joinToString(" "))
                    _audioEvents.tryEmit(
                        AudioFeedbackEvent(
                            speech = speechParts.first(),
                            forceRepeat = true,
                            queuedParts = speechParts,
                            queueBehindCurrent = queueBehindCurrent
                        )
                    )
                }
            }
        }
    }

    fun backFromLearnPractice() {
        _audioEvents.tryEmit(AudioFeedbackEvent(speech = "", stopOnly = true))
        _uiState.update {
            it.copy(
                screen = AppScreen.LearnLesson,
                learnPracticeItems = emptyList(),
                learnPracticeIndex = 0,
                learnQuizQuestions = emptyList(),
                learnQuizIndex = 0,
                learnQuizFeedback = "",
                learnBoardTask = null,
                learnBoardState = ChessEngine.initialState(),
                learnBoardSelectedSquare = null,
                learnBoardMoveHistory = emptyList(),
                learnBoardFeedback = "",
                learnBoardTappedSquare = null,
                learnBoardPracticeComplete = false,
                learnPendingPromotion = null
            )
        }
    }

    fun answerLearnQuiz(optionIndex: Int) {
        val state = _uiState.value
        val selectedLang = state.selectedLanguage
        val items = state.learnPracticeItems
        val currentItem = items.getOrNull(state.learnPracticeIndex) as? LearnPracticeItem.Quiz
        val currentQuestion = currentItem?.question ?: run {
            val part = LearnContent.partById(state.activeLearnPartId)
            val fallback = state.learnQuizQuestions.ifEmpty {
                LearnContent.buildShuffledPracticeQuiz(part, random = learnRandom)
            }
            fallback[state.learnQuizIndex.coerceIn(0, fallback.lastIndex)]
        }

        if (optionIndex == currentQuestion.correctIndex) {
            val praise = LearnContent.quizCorrectPraise(selectedLang)
            if (items.isNotEmpty() && state.learnPracticeIndex < items.lastIndex) {
                presentLearnPracticeItem(
                    items = items,
                    itemIndex = state.learnPracticeIndex + 1,
                    selectedLang = selectedLang,
                    praisePrefix = praise,
                    queueBehindCurrent = true
                )
            } else if (items.isNotEmpty()) {
                // Finished last item in a mixed attempt (which was a quiz).
                _audioEvents.tryEmit(
                    AudioFeedbackEvent(
                        speech = praise,
                        forceRepeat = true,
                        queueBehindCurrent = true
                    )
                )
                recordAnnouncement(praise)
                openLearnTabAfterCompletion()
            } else {
                val part = LearnContent.partById(state.activeLearnPartId)
                val fallbackTask = part.practicalPool.first()
                presentLearnPracticeItem(
                    items = listOf(LearnPracticeItem.Practical(fallbackTask)),
                    itemIndex = 0,
                    selectedLang = selectedLang,
                    praisePrefix = praise,
                    queueBehindCurrent = true
                )
            }
        } else {
            val wrongLine = LearnContent.quizWrongFeedback(currentQuestion, selectedLang)
            _uiState.update {
                it.copy(learnQuizFeedback = wrongLine)
            }
            recordAnnouncement(wrongLine)
            _audioEvents.tryEmit(
                AudioFeedbackEvent(
                    speech = wrongLine,
                    forceRepeat = true,
                    queueBehindCurrent = true
                )
            )
        }
    }

    private fun openLearnTabAfterCompletion() {
        _uiState.update {
            it.copy(
                screen = AppScreen.LearnParts,
                learnPracticeItems = emptyList(),
                learnPracticeIndex = 0,
                learnQuizQuestions = emptyList(),
                learnQuizIndex = 0,
                learnQuizFeedback = "",
                learnBoardTask = null,
                learnBoardState = ChessEngine.initialState(),
                learnBoardSelectedSquare = null,
                learnBoardMoveHistory = emptyList(),
                learnBoardFeedback = "",
                learnBoardTappedSquare = null,
                learnBoardPracticeComplete = false,
                learnPendingPromotion = null
            )
        }
    }

    fun onLearnBoardSquareTap(square: Square) {
        val state = _uiState.value
        val selectedLang = state.selectedLanguage
        val part = LearnContent.partById(state.activeLearnPartId)
        val task = state.learnBoardTask ?: part.practicalPool.first()

        if (task.kind == LearnPracticalKind.EMPTY_BOARD_TAP) {
            val isCorrect = LearnContent.isEmptyBoardTarget(task, square)
            val message = LearnContent.emptyBoardFeedback(task, square, isCorrect, selectedLang)
            _uiState.update {
                it.copy(
                    learnBoardTappedSquare = square,
                    learnBoardFeedback = message,
                    learnBoardPracticeComplete = it.learnBoardPracticeComplete || isCorrect
                )
            }
            recordAnnouncement(message)
            _audioEvents.tryEmit(
                AudioFeedbackEvent(
                    speech = message,
                    forceRepeat = true,
                    queueBehindCurrent = true
                )
            )
            return
        }

        // Full-board move practical (Chapters 2, 3, and 4).
        if (state.learnBoardPracticeComplete) {
            val piece = state.learnBoardState.pieceAt(square)
            val label = if (piece != null) {
                "${LearnContent.squareSpokenName(square, selectedLang)}, ${ChessStrings.pieceName(piece, selectedLang)}"
            } else {
                LearnContent.emptySquareLabel(square, selectedLang)
            }
            recordAnnouncement(label)
            _audioEvents.tryEmit(
                AudioFeedbackEvent(
                    speech = label,
                    forceRepeat = true,
                    queueBehindCurrent = true
                )
            )
            return
        }

        val boardState = state.learnBoardState
        val tappedPiece = boardState.pieceAt(square)
        val currentSelection = state.learnBoardSelectedSquare

        if (currentSelection == null) {
            if (tappedPiece != null && tappedPiece.color == PieceColor.WHITE) {
                val msg = if (selectedLang.isHindi) {
                    "${ChessStrings.pieceName(tappedPiece, selectedLang)} ${LearnContent.squareSpokenName(square, selectedLang)} चुना गया।"
                } else {
                    "${ChessStrings.pieceName(tappedPiece, selectedLang)} on ${LearnContent.squareSpokenName(square, selectedLang)} selected."
                }
                _uiState.update {
                    it.copy(
                        learnBoardSelectedSquare = square,
                        learnBoardTappedSquare = square
                    )
                }
                recordAnnouncement(msg)
                _audioEvents.tryEmit(
                    AudioFeedbackEvent(speech = msg, forceRepeat = true, queueBehindCurrent = true)
                )
            } else {
                val msg = if (tappedPiece != null) {
                    "${LearnContent.squareSpokenName(square, selectedLang)}, ${ChessStrings.pieceName(tappedPiece, selectedLang)}"
                } else {
                    LearnContent.emptySquareLabel(square, selectedLang)
                }
                _uiState.update { it.copy(learnBoardTappedSquare = square) }
                recordAnnouncement(msg)
                _audioEvents.tryEmit(
                    AudioFeedbackEvent(speech = msg, forceRepeat = true, queueBehindCurrent = true)
                )
            }
            return
        }

        if (currentSelection == square) {
            val msg = if (selectedLang.isHindi) "चयन हटाया गया।" else "Selection cleared."
            _uiState.update { it.copy(learnBoardSelectedSquare = null) }
            recordAnnouncement(msg)
            _audioEvents.tryEmit(
                AudioFeedbackEvent(speech = msg, forceRepeat = true, queueBehindCurrent = true)
            )
            return
        }

        if (tappedPiece != null && tappedPiece.color == PieceColor.WHITE) {
            val msg = if (selectedLang.isHindi) {
                "${ChessStrings.pieceName(tappedPiece, selectedLang)} ${LearnContent.squareSpokenName(square, selectedLang)} चुना गया।"
            } else {
                "${ChessStrings.pieceName(tappedPiece, selectedLang)} on ${LearnContent.squareSpokenName(square, selectedLang)} selected."
            }
            _uiState.update {
                it.copy(
                    learnBoardSelectedSquare = square,
                    learnBoardTappedSquare = square
                )
            }
            recordAnnouncement(msg)
            _audioEvents.tryEmit(
                AudioFeedbackEvent(speech = msg, forceRepeat = true, queueBehindCurrent = true)
            )
            return
        }

        val matchingMoves = ChessEngine.legalMovesFrom(boardState, currentSelection)
            .filter { it.to == square }

        if (matchingMoves.isEmpty()) {
            val msg = if (selectedLang.isHindi) {
                "अवैध चाल। ${task.promptHindi}"
            } else {
                "Illegal move. ${task.promptEnglish}"
            }
            _uiState.update {
                it.copy(
                    learnBoardTappedSquare = square,
                    learnBoardFeedback = msg
                )
            }
            recordAnnouncement(msg)
            _audioEvents.tryEmit(
                AudioFeedbackEvent(
                    speech = msg,
                    cue = SoundCue.Illegal,
                    forceRepeat = true,
                    queueBehindCurrent = true
                )
            )
            return
        }

        if (matchingMoves.size > 1 && matchingMoves.all { it.promotion != null }) {
            val message = ChessStrings.promotionPrompt(square, selectedLang)
            _uiState.update {
                it.copy(
                    learnPendingPromotion = PendingPromotion(currentSelection, square, matchingMoves),
                    learnBoardTappedSquare = square,
                    lastAnnouncement = message
                )
            }
            recordAnnouncement(message)
            _audioEvents.tryEmit(
                AudioFeedbackEvent(
                    speech = message,
                    forceRepeat = true,
                    queueBehindCurrent = true
                )
            )
            return
        }

        handleLearnPracticalMove(matchingMoves.first())
    }

    fun onLearnPromotionSelected(choice: PieceType) {
        val pending = _uiState.value.learnPendingPromotion ?: return
        val chosenMove = pending.options.firstOrNull { it.promotion == choice } ?: return
        _uiState.update { it.copy(learnPendingPromotion = null) }
        handleLearnPracticalMove(chosenMove)
    }

    fun onLearnPromotionCanceled() {
        val current = _uiState.value
        if (current.learnPendingPromotion == null) return
        val task = current.learnBoardTask
        val msg = task?.prompt(current.selectedLanguage).orEmpty()
        _uiState.update {
            it.copy(
                learnPendingPromotion = null,
                learnBoardSelectedSquare = null
            )
        }
        if (msg.isNotBlank()) {
            recordAnnouncement(msg)
            _audioEvents.tryEmit(
                AudioFeedbackEvent(speech = msg, forceRepeat = true, queueBehindCurrent = true)
            )
        }
    }

    private fun handleLearnPracticalMove(
        move: ChessMove,
        extraAnnouncementPrefix: String? = null
    ) {
        val state = _uiState.value
        val selectedLang = state.selectedLanguage
        val task = state.learnBoardTask ?: return
        val boardState = state.learnBoardState
        val validation = LearnContent.validatePracticalMove(task, move, selectedLang)

        when (validation) {
            is LearnMoveValidationResult.Success -> {
                val appliedBoard = applyMoveKeepingActive(boardState, move)
                val fullMessage = listOfNotNull(
                    extraAnnouncementPrefix?.takeIf { it.isNotBlank() },
                    validation.message
                ).joinToString(" ")
                _uiState.update {
                    it.copy(
                        learnBoardState = appliedBoard,
                        learnBoardSelectedSquare = null,
                        learnBoardTappedSquare = move.to,
                        learnBoardMoveHistory = it.learnBoardMoveHistory + move,
                        learnBoardFeedback = validation.message,
                        learnBoardPracticeComplete = true,
                        learnPendingPromotion = null
                    )
                }
                val moveCue = SoundCue.Event(
                    when {
                        move.promotion != null -> SoundEvent.PAWN_PROMOTION
                        move.isCapture -> SoundEvent.PIECE_CAPTURE
                        else -> SoundEvent.PIECE_MOVE
                    }
                )
                recordAnnouncement(fullMessage)
                _audioEvents.tryEmit(
                    AudioFeedbackEvent(
                        speech = fullMessage,
                        cue = moveCue,
                        forceRepeat = true
                    )
                )
            }

            is LearnMoveValidationResult.RetryTakeBack -> {
                // Take the move back immediately by restoring the task's board state.
                val fullMessage = listOfNotNull(
                    extraAnnouncementPrefix?.takeIf { it.isNotBlank() },
                    validation.message
                ).joinToString(" ")
                _uiState.update {
                    it.copy(
                        learnBoardState = boardState,
                        learnBoardSelectedSquare = null,
                        learnBoardTappedSquare = move.to,
                        learnBoardFeedback = validation.message,
                        learnBoardPracticeComplete = false,
                        learnPendingPromotion = null
                    )
                }
                recordAnnouncement(fullMessage)
                _audioEvents.tryEmit(
                    AudioFeedbackEvent(
                        speech = fullMessage,
                        cue = SoundCue.Illegal,
                        forceRepeat = true
                    )
                )
            }
        }
    }

    private fun applyMoveKeepingActive(state: ChessState, move: ChessMove): ChessState {
        val next = ChessEngine.applyMove(state, move)
        return next.copy(status = GameStatus.Active)
    }

    fun onLearnBoardUndo() {
        val state = _uiState.value
        val task = state.learnBoardTask ?: return
        if (state.learnBoardMoveHistory.isEmpty() && !state.learnBoardPracticeComplete) return
        val msg = if (state.selectedLanguage.isHindi) "चाल वापस ली गई।" else "Move undone."
        _uiState.update {
            it.copy(
                learnBoardState = task.initialBoardState(),
                learnBoardSelectedSquare = null,
                learnBoardTappedSquare = null,
                learnBoardMoveHistory = emptyList(),
                learnBoardFeedback = "",
                learnBoardPracticeComplete = false,
                learnPendingPromotion = null
            )
        }
        recordAnnouncement(msg)
        emitFeedback(msg, null, forceRepeat = true)
    }

    fun onLearnBoardReadPieces() {
        val state = _uiState.value
        val message = ChessEngine.describePiecesForColor(
            state.learnBoardState,
            PieceColor.WHITE,
            state.selectedLanguage
        )
        recordAnnouncement(message)
        emitFeedback(message, null, forceRepeat = true)
    }

    fun finishLearnPractice() {
        val state = _uiState.value
        val items = state.learnPracticeItems
        if (items.isNotEmpty() && state.learnPracticeIndex < items.lastIndex) {
            presentLearnPracticeItem(
                items = items,
                itemIndex = state.learnPracticeIndex + 1,
                selectedLang = state.selectedLanguage,
                praisePrefix = null,
                queueBehindCurrent = true
            )
        } else {
            openLearnTab()
        }
    }

    private fun isLearnScreen(screen: AppScreen): Boolean = when (screen) {
        AppScreen.LearnParts,
        AppScreen.LearnSection,
        AppScreen.LearnLesson,
        AppScreen.LearnPracticeQuiz,
        AppScreen.LearnPracticeBoard -> true
        else -> false
    }

    fun openSettings() {
        val returningFromAnnouncements = _uiState.value.screen == AppScreen.AnnouncementSettings
        cancelEngineJob()
        _uiState.update {
            it.copy(
                screen = AppScreen.Settings,
                draftSoundChoice = null,
                showLeaveConfirmDialog = false,
                returnFocusMode = null,
                returnFocusToAnnouncementSettings = returningFromAnnouncements,
                isComputerThinking = false,
                isDemoRunning = false,
                isDemoPaused = false,
                isListeningForVoiceMove = false
            )
        }
    }

    fun openVsComputerSetup() {
        cancelEngineJob()
        _uiState.update {
            it.copy(
                screen = AppScreen.VsComputerSetup,
                showLeaveConfirmDialog = false,
                returnFocusMode = null,
                isComputerThinking = false,
                isDemoRunning = false,
                isDemoPaused = false,
                isListeningForVoiceMove = false
            )
        }
    }

    fun openDemoSetup() {
        cancelEngineJob()
        _uiState.update {
            it.copy(
                screen = AppScreen.DemoSetup,
                showLeaveConfirmDialog = false,
                returnFocusMode = null,
                isComputerThinking = false,
                isDemoRunning = false,
                isDemoPaused = false,
                isListeningForVoiceMove = false
            )
        }
    }

    fun selectSetupColor(color: PieceColor) {
        // Silent state update: TalkBack already announces the button's selected state once.
        _uiState.update { it.copy(setupHumanColor = color) }
    }

    fun selectSetupDifficulty(difficulty: AiDifficulty) {
        // Silent state update: TalkBack already announces the button's selected state once.
        _uiState.update { it.copy(setupDifficulty = difficulty) }
    }

    fun selectSetupDemoSide(color: PieceColor) {
        // Silent state update: TalkBack already announces the button's selected state once.
        _uiState.update { it.copy(setupDemoSide = color) }
    }

    fun selectSetupWhiteDemoLevel(level: Int) {
        // Silent state update: TalkBack already announces the selected level once.
        _uiState.update { it.copy(demoWhiteLevel = level.coerceIn(1, 10)) }
    }

    fun selectSetupBlackDemoLevel(level: Int) {
        // Silent state update: TalkBack already announces the selected level once.
        _uiState.update { it.copy(demoBlackLevel = level.coerceIn(1, 10)) }
    }

    fun confirmStartVsComputer() {
        val cur = _uiState.value
        startVsComputerGame(cur.setupHumanColor, cur.setupDifficulty)
    }

    fun confirmStartDemo() {
        val cur = _uiState.value
        startComputerDemo(
            whiteLevel = cur.demoWhiteLevel,
            blackLevel = cur.demoBlackLevel,
            userSide = cur.setupDemoSide
        )
    }

    fun startTwoPlayerGame() {
        cancelEngineJob()
        EngineLearning.beginNewGame()
        activeEnPassantDemoPlan = null
        enPassantDemoStep = 0
        val message = ChessStrings.twoPlayersStart(
            lang = lang,
            announceTurn = _uiState.value.turnAnnouncementEnabled
        )
        _uiState.update {
            it.copy(
                screen = AppScreen.Board,
                mode = GameMode.TwoPlayers,
                gameState = ChessEngine.initialState(),
                selectedSquare = null,
                legalMovesForSelection = emptyList(),
                pendingPromotion = null,
                history = emptyList(),
                moveHistory = emptyList(),
                showLeaveConfirmDialog = false,
                returnFocusMode = null,
                gameEndExplanation = "",
                isComputerThinking = false,
                isDemoRunning = false,
                isDemoPaused = false,
                lastAnnouncement = message
            )
        }
        emitFeedback(message, SoundCue.Event(SoundEvent.GAME_START), restartBackgroundMusic = true)
    }

    fun startVsComputerGame(humanColor: PieceColor, difficulty: AiDifficulty) {
        cancelEngineJob()
        vsComputerGameRecorded = false
        EngineLearning.beginNewGame()
        activeEnPassantDemoPlan = null
        enPassantDemoStep = 0
        val current = _uiState.value
        val opponentEngine = current.effectiveVsComputerEngine(humanColor)
        val appliedRating = current.effectiveVsComputerStockfishRating(humanColor)
        val appliedMaiaRating = current.effectiveVsComputerMaiaRating(humanColor)
        val appliedLeelaLevel = current.effectiveVsComputerLeelaLevel(humanColor)
        val initial = ChessEngine.initialState()
        val message = ChessStrings.vsComputerStart(
            humanColor = humanColor,
            difficulty = difficulty,
            lang = lang,
            includeDifficulty = (appliedRating == null && appliedMaiaRating == null && appliedLeelaLevel == null),
            announceTurn = current.turnAnnouncementEnabled
        )
        _uiState.update {
            it.copy(
                screen = AppScreen.Board,
                mode = GameMode.VsComputer(
                    humanColor = humanColor,
                    difficulty = difficulty,
                    engine = opponentEngine,
                    stockfishRating = appliedRating,
                    maiaRating = appliedMaiaRating,
                    leelaLevel = appliedLeelaLevel
                ),
                setupHumanColor = humanColor,
                setupDifficulty = difficulty,
                gameState = initial,
                selectedSquare = null,
                legalMovesForSelection = emptyList(),
                pendingPromotion = null,
                history = emptyList(),
                moveHistory = emptyList(),
                showLeaveConfirmDialog = false,
                returnFocusMode = null,
                gameEndExplanation = "",
                isComputerThinking = false,
                isDemoRunning = false,
                isDemoPaused = false,
                lastAnnouncement = message
            )
        }
        emitFeedback(message, SoundCue.Event(SoundEvent.GAME_START), restartBackgroundMusic = true)

        if (opponentEngine == EngineChoice.STOCKFISH) {
            warmupStockfishInBackground()
        } else if (opponentEngine == EngineChoice.MAIA) {
            warmupMaiaInBackground()
        } else if (opponentEngine == EngineChoice.LEELA) {
            warmupLeelaInBackground()
        }

        if (humanColor == PieceColor.BLACK) {
            scheduleComputerTurn(difficulty, initialDelayMs = aiDelayMs)
        }
    }

    /** Starts an unscripted live AI-vs-AI demo game at [whiteLevel] and [blackLevel] with the user's chosen [userSide] using the configured engines. */
    fun startComputerDemo(
        whiteLevel: Int = _uiState.value.demoWhiteLevel,
        blackLevel: Int = _uiState.value.demoBlackLevel,
        userSide: PieceColor = _uiState.value.setupDemoSide
    ) {
        cancelEngineJob()
        EngineLearning.beginNewGame()
        activeEnPassantDemoPlan = null
        enPassantDemoStep = 0
        val cur = _uiState.value
        val clampedWhiteLevel = whiteLevel.coerceIn(1, 10)
        val clampedBlackLevel = blackLevel.coerceIn(1, 10)
        val whiteEngine = effectiveWhiteEngine()
        val blackEngine = effectiveBlackEngine()
        val whiteRating = if (whiteEngine == EngineChoice.STOCKFISH) {
            StockfishRatings.normalize(cur.whiteStockfishRating)
        } else {
            null
        }
        val blackRating = if (blackEngine == EngineChoice.STOCKFISH) {
            StockfishRatings.normalize(cur.blackStockfishRating)
        } else {
            null
        }
        val whiteMaiaRating = if (whiteEngine == EngineChoice.MAIA) {
            MaiaRatings.normalize(cur.whiteMaiaRating)
        } else {
            null
        }
        val blackMaiaRating = if (blackEngine == EngineChoice.MAIA) {
            MaiaRatings.normalize(cur.blackMaiaRating)
        } else {
            null
        }
        val whiteLeelaLevel = if (whiteEngine == EngineChoice.LEELA) {
            LeelaStrength.normalize(cur.whiteLeelaLevel)
        } else {
            null
        }
        val blackLeelaLevel = if (blackEngine == EngineChoice.LEELA) {
            LeelaStrength.normalize(cur.blackLeelaLevel)
        } else {
            null
        }
        val initial = ChessEngine.initialState()
        demoPositionCounts.clear()
        demoPositionCounts[initial.positionKey()] = 1

        val message = ChessStrings.demoStarted(
            level = clampedWhiteLevel,
            userSide = userSide,
            lang = lang,
            whiteStockfishRating = whiteRating ?: whiteMaiaRating,
            blackStockfishRating = blackRating ?: blackMaiaRating,
            announceTurn = cur.turnAnnouncementEnabled,
            whiteLevel = whiteLeelaLevel ?: clampedWhiteLevel,
            blackLevel = blackLeelaLevel ?: clampedBlackLevel
        )
        _uiState.update {
            it.copy(
                screen = AppScreen.Board,
                mode = GameMode.Demo(
                    whiteLevel = clampedWhiteLevel,
                    blackLevel = clampedBlackLevel,
                    userSide = userSide,
                    pattern = null,
                    whiteEngine = whiteEngine,
                    blackEngine = blackEngine,
                    whiteStockfishRating = whiteRating,
                    blackStockfishRating = blackRating,
                    whiteMaiaRating = whiteMaiaRating,
                    blackMaiaRating = blackMaiaRating,
                    whiteLeelaLevel = whiteLeelaLevel,
                    blackLeelaLevel = blackLeelaLevel
                ),
                demoWhiteLevel = clampedWhiteLevel,
                demoBlackLevel = clampedBlackLevel,
                setupDemoSide = userSide,
                gameState = initial,
                selectedSquare = null,
                legalMovesForSelection = emptyList(),
                pendingPromotion = null,
                history = emptyList(),
                moveHistory = emptyList(),
                showLeaveConfirmDialog = false,
                returnFocusMode = null,
                gameEndExplanation = "",
                currentMoveExplanation = "",
                isComputerThinking = false,
                isDemoRunning = true,
                isDemoPaused = false,
                lastAnnouncement = message
            )
        }
        emitFeedback(message, SoundCue.Event(SoundEvent.GAME_START), restartBackgroundMusic = true)
        if (whiteEngine == EngineChoice.STOCKFISH || blackEngine == EngineChoice.STOCKFISH) {
            warmupStockfishInBackground()
        }
        if (whiteEngine == EngineChoice.MAIA || blackEngine == EngineChoice.MAIA) {
            warmupMaiaInBackground()
        }
        if (whiteEngine == EngineChoice.LEELA || blackEngine == EngineChoice.LEELA) {
            warmupLeelaInBackground()
        }
        launchLiveDemoLoop(
            whiteLevel = clampedWhiteLevel,
            blackLevel = clampedBlackLevel,
            userSide = userSide,
            pattern = null,
            whiteEngine = whiteEngine,
            blackEngine = blackEngine,
            whiteStockfishRating = whiteRating,
            blackStockfishRating = blackRating,
            whiteMaiaRating = whiteMaiaRating,
            blackMaiaRating = blackMaiaRating,
            whiteLeelaLevel = whiteLeelaLevel,
            blackLeelaLevel = blackLeelaLevel
        )
    }

    /**
     * Starts an educational demo (checkmate, stalemate, draw, or preset en passant)
     * using the user's chosen side.
     */
    fun startPatternDemo(
        pattern: DemoPattern,
        userSide: PieceColor = _uiState.value.setupDemoSide,
        whiteLevel: Int = _uiState.value.demoWhiteLevel,
        blackLevel: Int = _uiState.value.demoBlackLevel
    ) {
        cancelEngineJob()
        EngineLearning.beginNewGame()
        val cur = _uiState.value
        val clampedWhiteLevel = whiteLevel.coerceIn(1, 10)
        val clampedBlackLevel = blackLevel.coerceIn(1, 10)
        val whiteEngine = effectiveWhiteEngine()
        val blackEngine = effectiveBlackEngine()
        val whiteRating = if (whiteEngine == EngineChoice.STOCKFISH) {
            StockfishRatings.normalize(cur.whiteStockfishRating)
        } else {
            null
        }
        val blackRating = if (blackEngine == EngineChoice.STOCKFISH) {
            StockfishRatings.normalize(cur.blackStockfishRating)
        } else {
            null
        }
        val whiteMaiaRating = if (whiteEngine == EngineChoice.MAIA) {
            MaiaRatings.normalize(cur.whiteMaiaRating)
        } else {
            null
        }
        val blackMaiaRating = if (blackEngine == EngineChoice.MAIA) {
            MaiaRatings.normalize(cur.blackMaiaRating)
        } else {
            null
        }
        val epPlan = if (pattern == DemoPattern.EN_PASSANT) {
            ChessDemoPositions.enPassantDemoPlan(userSide)
        } else {
            null
        }
        activeEnPassantDemoPlan = epPlan
        enPassantDemoStep = 0

        val initial = epPlan?.initialState ?: ChessDemoPositions.generateInitialState(pattern, focusSide = userSide)
        demoPositionCounts.clear()
        demoPositionCounts[initial.positionKey()] = 1

        val message = ChessStrings.patternDemoStarted(
            pattern = pattern,
            userSide = userSide,
            turn = initial.turn,
            lang = lang,
            announceTurn = cur.turnAnnouncementEnabled
        )
        _uiState.update {
            it.copy(
                screen = AppScreen.Board,
                mode = GameMode.Demo(
                    whiteLevel = clampedWhiteLevel,
                    blackLevel = clampedBlackLevel,
                    userSide = userSide,
                    pattern = pattern,
                    whiteEngine = whiteEngine,
                    blackEngine = blackEngine,
                    whiteStockfishRating = whiteRating,
                    blackStockfishRating = blackRating,
                    whiteMaiaRating = whiteMaiaRating,
                    blackMaiaRating = blackMaiaRating
                ),
                demoWhiteLevel = clampedWhiteLevel,
                demoBlackLevel = clampedBlackLevel,
                setupDemoSide = userSide,
                gameState = initial,
                selectedSquare = null,
                legalMovesForSelection = emptyList(),
                pendingPromotion = null,
                history = emptyList(),
                moveHistory = emptyList(),
                showLeaveConfirmDialog = false,
                returnFocusMode = null,
                gameEndExplanation = "",
                currentMoveExplanation = "",
                isComputerThinking = false,
                isDemoRunning = true,
                isDemoPaused = false,
                lastAnnouncement = message
            )
        }
        emitFeedback(message, SoundCue.Event(SoundEvent.GAME_START), restartBackgroundMusic = true)
        launchLiveDemoLoop(
            whiteLevel = clampedWhiteLevel,
            blackLevel = clampedBlackLevel,
            userSide = userSide,
            pattern = pattern,
            whiteEngine = whiteEngine,
            blackEngine = blackEngine,
            whiteStockfishRating = whiteRating,
            blackStockfishRating = blackRating,
            whiteMaiaRating = whiteMaiaRating,
            blackMaiaRating = blackMaiaRating
        )
    }

    /** Pauses the running computer-vs-computer demo so the user can move pieces manually. */
    fun pauseDemo() {
        val cur = _uiState.value
        if (cur.mode !is GameMode.Demo || !cur.isDemoRunning) return
        cancelEngineJob()
        val message = ChessStrings.demoPaused(
            turn = cur.gameState.turn,
            lang = lang,
            announceTurn = cur.turnAnnouncementEnabled
        )
        _uiState.update {
            it.copy(
                isDemoRunning = false,
                isDemoPaused = true,
                isComputerThinking = false,
                selectedSquare = null,
                legalMovesForSelection = emptyList(),
                pendingPromotion = null,
                lastAnnouncement = message
            )
        }
        emitFeedback(message, null)
    }

    /** Resumes the paused demo with real AI taking over from the current board position. */
    fun resumeDemo() {
        val cur = _uiState.value
        val demoMode = cur.mode as? GameMode.Demo ?: return
        if (!cur.isDemoPaused || cur.gameState.status.isGameOver) return
        cancelEngineJob()

        val message = ChessStrings.demoResumed(
            turn = cur.gameState.turn,
            lang = lang,
            announceTurn = cur.turnAnnouncementEnabled
        )
        demoPositionCounts[cur.gameState.positionKey()] =
            (demoPositionCounts[cur.gameState.positionKey()] ?: 0) + 1

        _uiState.update {
            it.copy(
                isDemoRunning = true,
                isDemoPaused = false,
                isComputerThinking = false,
                selectedSquare = null,
                legalMovesForSelection = emptyList(),
                pendingPromotion = null,
                lastAnnouncement = message
            )
        }
        emitFeedback(message, null)
        launchLiveDemoLoop(
            whiteLevel = demoMode.whiteLevel,
            blackLevel = demoMode.blackLevel,
            userSide = demoMode.userSide,
            pattern = demoMode.pattern,
            whiteEngine = demoMode.whiteEngine,
            blackEngine = demoMode.blackEngine,
            whiteStockfishRating = demoMode.whiteStockfishRating,
            blackStockfishRating = demoMode.blackStockfishRating,
            whiteMaiaRating = demoMode.whiteMaiaRating,
            blackMaiaRating = demoMode.blackMaiaRating
        )
    }

    fun stopDemo() {
        val cur = _uiState.value
        if (!cur.isDemoRunning && !cur.isDemoPaused) {
            val message = ChessStrings.demoAlreadyStopped(lang)
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }
        cancelEngineJob()
        val message = ChessStrings.demoStopped(lang)
        _uiState.update {
            it.copy(
                isDemoRunning = false,
                isDemoPaused = false,
                isComputerThinking = false,
                selectedSquare = null,
                legalMovesForSelection = emptyList(),
                pendingPromotion = null,
                lastAnnouncement = message
            )
        }
        emitFeedback(message, null)
    }

    /** Starts a fresh 10-puzzle session in random order with randomized positions every time. */
    fun startRandomPuzzleSession(
        customSession: List<ChessPuzzle>? = null
    ) {
        cancelEngineJob()
        val session = customSession ?: ChessPuzzleRepository.generateRandomSession(
            count = ChessPuzzleRepository.SESSION_SIZE,
            previousFens = previousPuzzleFens
        )
        previousPuzzleFens = session.map { it.fen }.toSet()
        loadPuzzleAtIndex(session, 0, isNewGame = true, resetSolvedIndices = true)
    }

    private fun loadPuzzleAtIndex(
        session: List<ChessPuzzle>,
        index: Int,
        isNewGame: Boolean = false,
        resetSolvedIndices: Boolean = false,
        extraAnnouncementPrefix: String? = null
    ) {
        cancelEngineJob()
        val safeIndex = index.coerceIn(0, (session.size - 1).coerceAtLeast(0))
        val puzzle = session[safeIndex]
        val state = ChessEngine.fromFen(puzzle.fen)
        val baseAnnouncement = ChessPuzzleRepository.formatPuzzleStartAnnouncement(
            puzzle = puzzle,
            index = safeIndex,
            total = session.size,
            state = state,
            lang = lang,
            announceTurn = _uiState.value.turnAnnouncementEnabled
        )
        val announcement = listOfNotNull(
            extraAnnouncementPrefix?.takeIf { it.isNotBlank() },
            baseAnnouncement
        ).joinToString(" ")
        _uiState.update {
            it.copy(
                screen = AppScreen.Board,
                mode = GameMode.Puzzles,
                sessionPuzzles = session,
                gameState = state,
                selectedSquare = null,
                legalMovesForSelection = emptyList(),
                pendingPromotion = null,
                history = emptyList(),
                moveHistory = emptyList(),
                showLeaveConfirmDialog = false,
                returnFocusMode = null,
                gameEndExplanation = "",
                isComputerThinking = false,
                isDemoRunning = false,
                isDemoPaused = false,
                isListeningForVoiceMove = false,
                puzzleIndex = safeIndex,
                puzzleRemainingMoves = puzzle.mateIn,
                puzzleSolved = false,
                solvedPuzzleIndices = if (resetSolvedIndices) emptySet() else it.solvedPuzzleIndices,
                lastAnnouncement = announcement
            )
        }
        emitFeedback(
            announcement,
            SoundCue.Event(SoundEvent.GAME_START),
            restartBackgroundMusic = isNewGame
        )
    }

    /** Advances to the next puzzle only after the current puzzle has been solved. */
    fun nextPuzzle() {
        val cur = _uiState.value
        if (!cur.canGoNextPuzzle) return
        val nextIndex = cur.puzzleIndex + 1
        if (nextIndex >= cur.sessionPuzzles.size) {
            // Finished all 10 puzzles in this session — generate a brand-new random 10-puzzle session.
            startRandomPuzzleSession()
        } else {
            loadPuzzleAtIndex(cur.sessionPuzzles, nextIndex, isNewGame = false)
        }
    }

    /** Goes back to the earlier puzzle in the current session (disabled on the first puzzle). */
    fun previousPuzzle() {
        val cur = _uiState.value
        if (!cur.canGoPreviousPuzzle) return
        loadPuzzleAtIndex(cur.sessionPuzzles, cur.puzzleIndex - 1, isNewGame = false)
    }

    /** Speaks which piece to move in the current puzzle without revealing the target square. */
    fun requestPuzzleHint() {
        val cur = _uiState.value
        if (cur.mode !is GameMode.Puzzles) return
        if (cur.puzzleSolved) {
            val message = ChessStrings.puzzleAlreadySolved(lang)
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }
        if (cur.isComputerThinking) {
            val message = ChessStrings.waitForReply(lang)
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }
        val hint = ChessPuzzleRepository.formatHintAnnouncement(
            state = cur.gameState,
            puzzle = cur.currentPuzzle,
            remainingMoves = cur.puzzleRemainingMoves,
            lang = lang
        )
        recordAnnouncement(hint)
        emitFeedback(hint, null, forceRepeat = true)
    }

    /**
     * Speaks the engine's best move, position-based reason, and any legal castling options
     * for the active side in Play vs Computer mode.
     */
    fun requestGameHint() {
        val cur = _uiState.value
        val difficulty = when (val mode = cur.mode) {
            is GameMode.VsComputer -> mode.difficulty
            else -> return
        }
        if (cur.gameState.status.isGameOver) {
            val message = ChessStrings.gameAlreadyOver(lang)
            recordAnnouncement(message)
            emitFeedback(message, null, forceRepeat = true)
            return
        }
        if (cur.isComputerThinking) {
            val message = ChessStrings.waitForComputer(lang)
            recordAnnouncement(message)
            emitFeedback(message, null, forceRepeat = true)
            return
        }

        val state = cur.gameState
        val recentPositionKeys = (cur.history + state).groupingBy { it.positionKey() }.eachCount()

        hintJob?.cancel()
        hintJob = viewModelScope.launch {
            val bestMove = withContext(computeDispatcher) {
                ChessAi.chooseMove(state, difficulty, recentPositionKeys)
            }
            val latest = _uiState.value
            if (!isActive || latest.gameState != state || latest.isComputerThinking) return@launch
            if (bestMove == null) {
                val message = ChessStrings.noHintAvailable(lang)
                recordAnnouncement(message)
                emitFeedback(message, null, forceRepeat = true)
                return@launch
            }
            val legalMoves = ChessEngine.allLegalMoves(state)
            val canCastleKingside = legalMoves.any { it.isCastleKingSide }
            val canCastleQueenside = legalMoves.any { it.isCastleQueenSide }
            val nextState = ChessEngine.applyMove(state, bestMove)
            val reason = ChessMoveExplainer.explainHintReason(state, bestMove, nextState, lang)
            val message = ChessStrings.liveGameHint(
                move = bestMove,
                nextState = nextState,
                reason = reason,
                lang = lang,
                canCastleKingside = canCastleKingside,
                canCastleQueenside = canCastleQueenside
            )
            recordAnnouncement(message)
            emitFeedback(message, null, forceRepeat = true)
        }
    }

    // ------------------------------------------------------------------------
    // Board Interaction
    // ------------------------------------------------------------------------

    fun onSquareTapped(square: Square) {
        val current = _uiState.value
        val state = current.gameState

        if (current.mode is GameMode.Demo && !current.isDemoPaused) {
            val message = if (current.isDemoRunning) {
                ChessStrings.demoRunningTapHint(lang)
            } else {
                ChessStrings.demoStoppedTapHint(lang)
            }
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }

        if (current.isComputerThinking) {
            val message = ChessStrings.waitForComputer(lang)
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }

        if (current.mode is GameMode.VsComputer && state.turn != current.mode.humanColor) {
            val message = ChessStrings.waitForComputer(lang)
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }

        if (current.mode is GameMode.Puzzles && current.puzzleSolved) {
            val message = ChessStrings.puzzleAlreadySolved(lang)
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }

        if (state.status.isGameOver) {
            val message = ChessStrings.gameAlreadyOver(lang)
            recordAnnouncement(message)
            emitFeedback(message, SoundCue.Illegal)
            return
        }

        val selected = current.selectedSquare
        val tappedPiece = state.pieceAt(square)

        // Case 1: No piece selected yet.
        if (selected == null) {
            if (tappedPiece == null) {
                val message = ChessStrings.emptySquare(
                    square = square,
                    turn = state.turn,
                    lang = lang,
                    announceTurn = current.turnAnnouncementEnabled
                )
                recordAnnouncement(message)
                emitFeedback(message, null)
                return
            }
            if (tappedPiece.color != state.turn) {
                val message = ChessStrings.wrongTurnPiece(square, tappedPiece, state.turn, lang)
                recordAnnouncement(message)
                emitFeedback(message, SoundCue.Illegal)
                return
            }
            val moves = ChessEngine.legalMovesFrom(state, square)
            val distinctTargets = moves.map { it.to }.distinct().size
            val message = ChessStrings.pieceSelected(tappedPiece, square, distinctTargets, lang)
            _uiState.update {
                it.copy(
                    selectedSquare = square,
                    legalMovesForSelection = moves,
                    lastAnnouncement = message
                )
            }
            emitFeedback(message, null)
            return
        }

        // Case 2: Tapping the selected square deselects it.
        if (square == selected) {
            val message = ChessStrings.pieceDeselected(state.pieceAt(selected), selected, lang)
            _uiState.update {
                it.copy(
                    selectedSquare = null,
                    legalMovesForSelection = emptyList(),
                    lastAnnouncement = message
                )
            }
            emitFeedback(message, null)
            return
        }

        // Case 3: Check if destination is a legal move for the selected piece.
        val matchingMoves = current.legalMovesForSelection.filter { it.to == square }
        if (matchingMoves.isNotEmpty()) {
            if (matchingMoves.size > 1 && matchingMoves.all { it.promotion != null }) {
                val message = ChessStrings.promotionPrompt(square, lang)
                _uiState.update {
                    it.copy(
                        pendingPromotion = PendingPromotion(selected, square, matchingMoves),
                        lastAnnouncement = message
                    )
                }
                emitFeedback(message, null)
            } else {
                handleValidatedHumanMove(matchingMoves.first())
            }
            return
        }

        // Case 4: Illegal destination — keep piece in place and announce exact reason.
        val reason = ChessEngine.explainIllegalMove(state, selected, square, lang)
        recordAnnouncement(reason)
        emitFeedback(reason, SoundCue.Illegal)
    }

    fun onPromotionSelected(choice: PieceType) {
        val pending = _uiState.value.pendingPromotion ?: return
        val chosenMove = pending.options.firstOrNull { it.promotion == choice } ?: return
        _uiState.update { it.copy(pendingPromotion = null) }
        handleValidatedHumanMove(chosenMove)
    }

    fun onPromotionCanceled() {
        val current = _uiState.value
        if (current.pendingPromotion == null) return
        val message = ChessStrings.promotionCanceled(
            turn = current.gameState.turn,
            lang = lang,
            announceTurn = current.turnAnnouncementEnabled
        )
        _uiState.update {
            it.copy(
                pendingPromotion = null,
                lastAnnouncement = message
            )
        }
        emitFeedback(message, null)
    }

    // ------------------------------------------------------------------------
    // Voice Move Input (Play vs Computer, Two Players, Puzzles)
    // ------------------------------------------------------------------------

    fun onVoiceMovePressed() {
        val current = _uiState.value
        val isLearnBoard = current.screen == AppScreen.LearnPracticeBoard &&
            current.learnBoardTask?.kind == LearnPracticalKind.FULL_BOARD_MOVE
        val state = if (isLearnBoard) current.learnBoardState else current.gameState
        if (!isLearnBoard && current.mode is GameMode.Demo) return
        if (current.isListeningForVoiceMove) return
        if (!isLearnBoard && current.screen != AppScreen.Board) return
        if (isLearnBoard && current.learnBoardPracticeComplete) return

        if (!current.hasMicPermission) {
            val message = ChessStrings.voicePermissionNeeded(lang)
            recordAnnouncement(message)
            emitFeedback(message, null, forceRepeat = true)
            _voicePermissionRequests.tryEmit(Unit)
            return
        }

        if (current.voiceInputLanguage !in current.downloadedVoicePacks) {
            val message = ChessStrings.voicePackNotDownloaded(lang)
            recordAnnouncement(message)
            emitFeedback(message, null, forceRepeat = true)
            return
        }

        if (current.isComputerThinking) {
            val message = ChessStrings.waitForComputer(lang)
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }

        if (current.mode is GameMode.VsComputer && state.turn != current.mode.humanColor) {
            val message = ChessStrings.waitForComputer(lang)
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }

        if (current.mode is GameMode.Puzzles && current.puzzleSolved) {
            val message = ChessStrings.puzzleAlreadySolved(lang)
            recordAnnouncement(message)
            emitFeedback(message, null)
            return
        }

        if (state.status.isGameOver) {
            val message = ChessStrings.gameAlreadyOver(lang)
            recordAnnouncement(message)
            emitFeedback(message, SoundCue.Illegal)
            return
        }

        if (current.pendingPromotion != null) {
            val message = ChessStrings.promotionPrompt(current.pendingPromotion.to, lang)
            recordAnnouncement(message)
            emitFeedback(message, null, forceRepeat = true)
            return
        }

        val listenLang = current.voiceInputLanguage
        val grammarJson = ChessVoiceVocabulary.grammarJson(listenLang)
        voiceListenJob?.cancel()

        if (current.listeningAnnouncementEnabled) {
            val promptSpeech = ChessStrings.voiceListening(lang)
            val completionId = nextSpeechCompletionId++
            val speechDone = CompletableDeferred<Unit>().also { deferred ->
                pendingSpeechCompletions[completionId] = deferred
            }

            _uiState.update {
                it.copy(
                    isListeningForVoiceMove = true,
                    lastAnnouncement = promptSpeech
                )
            }
            _audioEvents.tryEmit(
                AudioFeedbackEvent(
                    speech = promptSpeech,
                    cue = null,
                    forceRepeat = true,
                    completionId = completionId
                )
            )

            voiceListenJob = viewModelScope.launch {
                try {
                    withTimeoutOrNull(4_000L) {
                        speechDone.await()
                    }
                } finally {
                    pendingSpeechCompletions.remove(completionId)
                }
                val latest = _uiState.value
                if (!isActive || !latest.isListeningForVoiceMove || (latest.screen != AppScreen.Board && latest.screen != AppScreen.LearnPracticeBoard) || (latest.screen == AppScreen.Board && latest.mode is GameMode.Demo)) {
                    return@launch
                }
                _audioEvents.tryEmit(
                    AudioFeedbackEvent(
                        speech = "",
                        cue = SoundCue.Event(SoundEvent.LISTENING_START)
                    )
                )
                delay(VOICE_LISTEN_START_CUE_DELAY_MS)
                val afterCue = _uiState.value
                if (!isActive || !afterCue.isListeningForVoiceMove || (afterCue.screen != AppScreen.Board && afterCue.screen != AppScreen.LearnPracticeBoard) || (afterCue.screen == AppScreen.Board && afterCue.mode is GameMode.Demo)) {
                    return@launch
                }
                _voiceListenRequests.tryEmit(VoiceListenRequest(listenLang, grammarJson))
            }
        } else {
            _uiState.update { it.copy(isListeningForVoiceMove = true) }
            _audioEvents.tryEmit(
                AudioFeedbackEvent(
                    speech = "",
                    cue = SoundCue.Event(SoundEvent.LISTENING_START)
                )
            )
            voiceListenJob = viewModelScope.launch {
                delay(VOICE_LISTEN_START_CUE_DELAY_MS)
                val afterCue = _uiState.value
                if (!isActive || !afterCue.isListeningForVoiceMove || (afterCue.screen != AppScreen.Board && afterCue.screen != AppScreen.LearnPracticeBoard) || (afterCue.screen == AppScreen.Board && afterCue.mode is GameMode.Demo)) {
                    return@launch
                }
                _voiceListenRequests.tryEmit(VoiceListenRequest(listenLang, grammarJson))
            }
        }
    }

    fun onVoicePermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasMicPermission = granted) }
        if (granted) {
            onVoiceMovePressed()
        } else {
            val message = ChessStrings.voicePermissionDenied(lang)
            recordAnnouncement(message)
            emitFeedback(message, SoundCue.Illegal, forceRepeat = true)
        }
    }

    fun onVoiceRecognitionError(error: VoiceListenError) {
        voiceListenJob?.cancel()
        voiceListenJob = null
        val wasListening = _uiState.value.isListeningForVoiceMove
        _uiState.update { it.copy(isListeningForVoiceMove = false) }
        if (!wasListening && _uiState.value.screen != AppScreen.Board) return
        if (_uiState.value.mode is GameMode.Demo) return
        val message = when (error) {
            VoiceListenError.NothingHeard -> ChessStrings.voiceNothingHeard(lang)
            VoiceListenError.RuntimeUnavailable -> ChessStrings.voiceUnavailable(lang)
        }
        recordAnnouncement(message)
        emitFeedback(message, SoundCue.Event(SoundEvent.LISTENING_ERROR), forceRepeat = true)
    }

    fun onVoiceRecognitionResult(tokens: List<String>) {
        voiceListenJob?.cancel()
        voiceListenJob = null
        val current = _uiState.value
        _uiState.update { it.copy(isListeningForVoiceMove = false) }
        val isLearnBoard = current.screen == AppScreen.LearnPracticeBoard &&
            current.learnBoardTask?.kind == LearnPracticalKind.FULL_BOARD_MOVE
        if (!isLearnBoard && (current.screen != AppScreen.Board || current.mode is GameMode.Demo)) return
        val state = if (isLearnBoard) current.learnBoardState else current.gameState
        if (!isLearnBoard) {
            if (current.isComputerThinking) return
            if (current.mode is GameMode.VsComputer && state.turn != current.mode.humanColor) return
            if (current.mode is GameMode.Puzzles && current.puzzleSolved) return
            if (state.status.isGameOver) return
        } else if (current.learnBoardPracticeComplete) {
            return
        }

        val cleanTokens = tokens
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.equals("[unk]", ignoreCase = true) && !it.equals("unk", ignoreCase = true) }
        if (cleanTokens.isEmpty()) {
            val message = ChessStrings.voiceNothingHeard(lang)
            recordAnnouncement(message)
            emitFeedback(message, SoundCue.Event(SoundEvent.LISTENING_ERROR), forceRepeat = true)
            return
        }

        val failureHeardPrefix = ChessStrings.voiceHeard(cleanTokens.joinToString(" "), lang)
        val successHeardPrefix = if (current.recognisedMoveAnnouncementEnabled) {
            failureHeardPrefix
        } else {
            null
        }
        when (val parsed = ChessVoiceMoveParser.parse(cleanTokens, current.voiceInputLanguage, state, state.turn)) {
            is VoiceMoveParseResult.Move -> {
                emitFeedback("", SoundCue.Event(SoundEvent.LISTENING_SUCCESS))
                if (isLearnBoard) {
                    handleLearnPracticalMove(
                        parsed.move,
                        extraAnnouncementPrefix = successHeardPrefix
                    )
                } else {
                    handleValidatedHumanMove(
                        parsed.move,
                        extraAnnouncementPrefix = successHeardPrefix,
                        fromVoice = true
                    )
                }
            }
            is VoiceMoveParseResult.NeedsPromotion -> {
                emitFeedback("", SoundCue.Event(SoundEvent.LISTENING_SUCCESS))
                val promoMsg = listOfNotNull(
                    successHeardPrefix?.takeIf { it.isNotBlank() },
                    ChessStrings.promotionPrompt(parsed.to, lang)
                ).joinToString(" ")
                if (isLearnBoard) {
                    _uiState.update {
                        it.copy(
                            learnPendingPromotion = PendingPromotion(parsed.from, parsed.to, parsed.options),
                            lastAnnouncement = promoMsg
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            pendingPromotion = PendingPromotion(parsed.from, parsed.to, parsed.options),
                            lastAnnouncement = promoMsg
                        )
                    }
                }
                emitFeedback(promoMsg, null, forceRepeat = true)
            }
            is VoiceMoveParseResult.Castle -> {
                val homeRank = if (state.turn == PieceColor.WHITE) 0 else 7
                val kingStart = Square(homeRank, 4)
                val castleTo = Square(homeRank, if (parsed.kingside) 6 else 2)
                val castleMove = ChessEngine.legalMovesFrom(state, kingStart).firstOrNull { move ->
                    if (parsed.kingside) move.isCastleKingSide else move.isCastleQueenSide
                }
                if (castleMove != null) {
                    emitFeedback("", SoundCue.Event(SoundEvent.LISTENING_SUCCESS))
                    handleValidatedHumanMove(
                        castleMove,
                        extraAnnouncementPrefix = successHeardPrefix,
                        fromVoice = true
                    )
                } else {
                    val kingNow = ChessEngine.findKingSquare(state.board, state.turn)
                    val reason = if (kingNow != kingStart) {
                        if (lang == AppLanguage.HINDI) {
                            "अवैध चाल। कैसलिंग के लिए राजा को शुरुआती खाने पर होना चाहिए।"
                        } else {
                            "Illegal move. Your king must be on its starting square to castle."
                        }
                    } else {
                        ChessEngine.explainIllegalMove(state, kingStart, castleTo, lang)
                    }
                    val message = "$failureHeardPrefix $reason"
                    recordAnnouncement(message)
                    emitFeedback(message, SoundCue.Event(SoundEvent.LISTENING_ERROR), forceRepeat = true)
                }
            }
            VoiceMoveParseResult.Undo -> {
                performUndo(
                    extraAnnouncementPrefix = successHeardPrefix,
                    failureAnnouncementPrefix = failureHeardPrefix,
                    fromVoice = true
                )
            }
            is VoiceMoveParseResult.Ambiguous -> {
                val message = "$failureHeardPrefix ${ChessStrings.voiceAmbiguous(parsed.to, parsed.candidates, lang)}"
                recordAnnouncement(message)
                emitFeedback(message, SoundCue.Event(SoundEvent.LISTENING_ERROR), forceRepeat = true)
            }
            is VoiceMoveParseResult.NoMove -> {
                val message = "$failureHeardPrefix ${ChessStrings.voiceNoMove(parsed.to, parsed.pieceType, lang)}"
                recordAnnouncement(message)
                emitFeedback(message, SoundCue.Event(SoundEvent.LISTENING_ERROR), forceRepeat = true)
            }
            is VoiceMoveParseResult.Illegal -> {
                val reason = ChessEngine.explainIllegalMove(state, parsed.from, parsed.to, lang)
                val message = "$failureHeardPrefix $reason"
                recordAnnouncement(message)
                emitFeedback(message, SoundCue.Event(SoundEvent.LISTENING_ERROR), forceRepeat = true)
            }
            VoiceMoveParseResult.NotUnderstood -> {
                val message = ChessStrings.voiceNotUnderstood(lang)
                recordAnnouncement(message)
                emitFeedback(message, SoundCue.Event(SoundEvent.LISTENING_ERROR), forceRepeat = true)
            }
        }
    }

    // ------------------------------------------------------------------------
    // Existing Controls (New game, Undo, Repeat last announcement, Read my pieces)
    // ------------------------------------------------------------------------

    fun onNewGame() {
        when (_uiState.value.mode) {
            is GameMode.TwoPlayers -> startTwoPlayerGame()
            // Ask for side choice before every new Play-vs-Computer or Demo game.
            is GameMode.VsComputer -> openVsComputerSetup()
            is GameMode.Demo -> openDemoSetup()
            is GameMode.Puzzles -> loadPuzzleAtIndex(_uiState.value.sessionPuzzles, _uiState.value.puzzleIndex)
        }
    }

    fun onUndo() {
        performUndo(extraAnnouncementPrefix = null, failureAnnouncementPrefix = null, fromVoice = false)
    }

    private fun performUndo(
        extraAnnouncementPrefix: String? = null,
        failureAnnouncementPrefix: String? = extraAnnouncementPrefix,
        fromVoice: Boolean = false
    ) {
        val current = _uiState.value
        val errorCue = if (fromVoice) SoundCue.Event(SoundEvent.LISTENING_ERROR) else SoundCue.Illegal
        if (current.mode is GameMode.Demo && !current.isDemoPaused) {
            val baseMessage = ChessStrings.undoNotAvailableInDemo(lang)
            val message = listOfNotNull(failureAnnouncementPrefix?.takeIf { it.isNotBlank() }, baseMessage).joinToString(" ")
            recordAnnouncement(message)
            emitFeedback(message, errorCue)
            return
        }

        cancelEngineJob()

        if (current.mode is GameMode.Puzzles) {
            if (current.history.isEmpty()) {
                val baseMessage = ChessStrings.nothingToUndo(lang)
                val message = listOfNotNull(failureAnnouncementPrefix?.takeIf { it.isNotBlank() }, baseMessage).joinToString(" ")
                recordAnnouncement(message)
                emitFeedback(message, errorCue)
                return
            }
            if (fromVoice) {
                emitFeedback("", SoundCue.Event(SoundEvent.LISTENING_SUCCESS))
            }
            loadPuzzleAtIndex(
                session = current.sessionPuzzles,
                index = current.puzzleIndex,
                extraAnnouncementPrefix = extraAnnouncementPrefix
            )
            return
        }

        if (current.history.isEmpty()) {
            val baseMessage = ChessStrings.nothingToUndo(lang)
            val message = listOfNotNull(failureAnnouncementPrefix?.takeIf { it.isNotBlank() }, baseMessage).joinToString(" ")
            recordAnnouncement(message)
            emitFeedback(message, errorCue)
            return
        }

        if (fromVoice) {
            emitFeedback("", SoundCue.Event(SoundEvent.LISTENING_SUCCESS))
        }

        var remainingHistory = current.history
        var restored = remainingHistory.last()
        remainingHistory = remainingHistory.dropLast(1)

        if (current.mode is GameMode.VsComputer) {
            while (restored.turn != current.mode.humanColor && remainingHistory.isNotEmpty()) {
                restored = remainingHistory.last()
                remainingHistory = remainingHistory.dropLast(1)
            }
        }

        val baseMessage = ChessStrings.moveUndone(
            restored = restored,
            lang = lang,
            announceTurn = current.turnAnnouncementEnabled
        )
        val message = listOfNotNull(extraAnnouncementPrefix?.takeIf { it.isNotBlank() }, baseMessage).joinToString(" ")
        val shouldAwaitHumanSpeech = fromVoice &&
            current.mode is GameMode.VsComputer &&
            restored.turn != current.mode.humanColor &&
            current.moveExplanationEnabled &&
            message.isNotBlank()
        val completionId = if (shouldAwaitHumanSpeech) nextSpeechCompletionId++ else null
        val completionDeferred = if (completionId != null) {
            CompletableDeferred<Unit>().also { pendingSpeechCompletions[completionId] = it }
        } else {
            null
        }
        _uiState.update {
            it.copy(
                gameState = restored,
                selectedSquare = null,
                legalMovesForSelection = emptyList(),
                pendingPromotion = null,
                history = remainingHistory,
                moveHistory = current.moveHistory.take(remainingHistory.size),
                isComputerThinking = false,
                lastAnnouncement = message
            )
        }
        _audioEvents.tryEmit(
            AudioFeedbackEvent(
                speech = message,
                cue = SoundCue.Event(SoundEvent.PIECE_MOVE),
                forceRepeat = false,
                completionId = completionId
            )
        )

        if (current.mode is GameMode.VsComputer && restored.turn != current.mode.humanColor) {
            scheduleComputerTurn(
                difficulty = current.mode.difficulty,
                initialDelayMs = aiDelayMs,
                waitForSpeechCompletionId = completionId,
                waitForSpeechDone = completionDeferred
            )
        }
    }

    fun onRepeatLastAnnouncement() {
        val last = _uiState.value.lastAnnouncement
        if (last.isNotBlank()) {
            emitFeedback(last, null, forceRepeat = true)
        }
    }

    fun onReadMyPieces() {
        val state = _uiState.value.gameState
        val color = state.turn
        val piecesText = ChessEngine.describePiecesForColor(state, color, lang)
        val checkSuffix = if (ChessEngine.isKingInCheck(state.board, color)) {
            " ${ChessStrings.kingInCheckForSide(color, lang)}"
        } else {
            ""
        }
        val message = "$piecesText$checkSuffix"
        recordAnnouncement(message)
        emitFeedback(message, null, forceRepeat = true)
    }

    // ------------------------------------------------------------------------
    // Move Execution, Live AI Search, Interactive Demo Loop, and Puzzles
    // ------------------------------------------------------------------------

    private fun handleValidatedHumanMove(
        move: ChessMove,
        extraAnnouncementPrefix: String? = null,
        fromVoice: Boolean = false
    ) {
        val current = _uiState.value
        when (val mode = current.mode) {
            is GameMode.Puzzles -> handlePuzzleMove(move, extraAnnouncementPrefix = extraAnnouncementPrefix)
            is GameMode.TwoPlayers -> commitMove(move, extraAnnouncementPrefix = extraAnnouncementPrefix)
            is GameMode.VsComputer -> {
                val (nextState, speechCompletionId, speechDone) = commitMoveWithSpeechTracking(
                    move = move,
                    extraAnnouncementPrefix = extraAnnouncementPrefix,
                    fromVoice = fromVoice
                )
                if (!nextState.status.isGameOver && nextState.turn != mode.humanColor) {
                    scheduleComputerTurn(
                        difficulty = mode.difficulty,
                        initialDelayMs = aiDelayMs,
                        waitForSpeechCompletionId = speechCompletionId,
                        waitForSpeechDone = speechDone
                    )
                }
            }
            is GameMode.Demo -> {
                // Allow manual piece moves while the demo is paused; AI resumes from here later.
                if (current.isDemoPaused) {
                    val nextState = commitMove(move, extraAnnouncementPrefix = extraAnnouncementPrefix)
                    if (nextState.status.isGameOver) {
                        _uiState.update { it.copy(isDemoPaused = false, isDemoRunning = false) }
                    }
                }
            }
        }
    }

    private fun handlePuzzleMove(
        move: ChessMove,
        extraAnnouncementPrefix: String? = null
    ) {
        val current = _uiState.value
        val state = current.gameState
        val remaining = current.puzzleRemainingMoves

        val isWinning = if (remaining == 1) {
            ChessPuzzleRepository.isMateInOneMove(state, move)
        } else {
            ChessPuzzleRepository.isForcedMateInTwoMove(state, move)
        }

        if (!isWinning) {
            val baseWrong = ChessStrings.puzzleWrongMove(move, remaining, lang)
            val message = listOfNotNull(extraAnnouncementPrefix?.takeIf { it.isNotBlank() }, baseWrong).joinToString(" ")
            _uiState.update {
                it.copy(
                    selectedSquare = null,
                    legalMovesForSelection = emptyList(),
                    lastAnnouncement = message
                )
            }
            emitFeedback(message, SoundCue.Illegal)
            return
        }

        val nextState = ChessEngine.applyMove(state, move)
        val newlyPinned = ChessEngine.findNewlyPinnedPieces(state, nextState, move)
        val baseAnnouncement = ChessEngine.formatMoveAnnouncement(
            move = move,
            nextState = nextState,
            lang = lang,
            includeTurnSuffix = current.turnAnnouncementEnabled,
            newlyPinned = newlyPinned
        )
        val cue = soundCueForMove(state, move, nextState, current.mode)

        if (nextState.status is GameStatus.Checkmate) {
            val message = listOfNotNull(
                extraAnnouncementPrefix?.takeIf { it.isNotBlank() },
                "$baseAnnouncement ${ChessStrings.puzzleSolvedSuffix(lang)}"
            ).joinToString(" ")
            _uiState.update {
                it.copy(
                    gameState = nextState,
                    selectedSquare = null,
                    legalMovesForSelection = emptyList(),
                    pendingPromotion = null,
                    history = it.history + state,
                    moveHistory = it.moveHistory + move,
                    puzzleRemainingMoves = 0,
                    puzzleSolved = true,
                    solvedPuzzleIndices = it.solvedPuzzleIndices + it.puzzleIndex,
                    lastAnnouncement = message
                )
            }
            emitFeedback(message, SoundCue.Event(SoundEvent.WIN))
            return
        }

        val goodMessage = listOfNotNull(
            extraAnnouncementPrefix?.takeIf { it.isNotBlank() },
            "${ChessStrings.puzzleGoodMovePrefix(lang)} $baseAnnouncement"
        ).joinToString(" ")
        _uiState.update {
            it.copy(
                gameState = nextState,
                selectedSquare = null,
                legalMovesForSelection = emptyList(),
                pendingPromotion = null,
                history = it.history + state,
                moveHistory = it.moveHistory + move,
                isComputerThinking = true,
                lastAnnouncement = goodMessage
            )
        }
        emitFeedback(goodMessage, cue)

        engineJob = viewModelScope.launch {
            delay(aiDelayMs)
            val reply = withContext(computeDispatcher) {
                ChessPuzzleRepository.chooseDefenseReply(nextState)
            }
            if (!isActive || reply == null) {
                _uiState.update { it.copy(isComputerThinking = false) }
                return@launch
            }
            val afterReply = ChessEngine.applyMove(nextState, reply)
            val replyNewlyPinned = ChessEngine.findNewlyPinnedPieces(nextState, afterReply, reply)
            val replyMessage = "${ChessEngine.formatMoveAnnouncement(reply, afterReply, lang, includeTurnSuffix = _uiState.value.turnAnnouncementEnabled, newlyPinned = replyNewlyPinned)} ${ChessStrings.puzzleFindCheckmateSuffix(lang)}"
            val replyCue = soundCueForMove(nextState, reply, afterReply, _uiState.value.mode)
            _uiState.update {
                it.copy(
                    gameState = afterReply,
                    history = it.history + nextState,
                    moveHistory = it.moveHistory + reply,
                    puzzleRemainingMoves = 1,
                    isComputerThinking = false,
                    lastAnnouncement = replyMessage
                )
            }
            emitFeedback(replyMessage, replyCue)
        }
    }

    private fun scheduleComputerTurn(
        difficulty: AiDifficulty,
        initialDelayMs: Long,
        waitForSpeechCompletionId: Long? = null,
        waitForSpeechDone: CompletableDeferred<Unit>? = null
    ) {
        cancelEngineJob(preserveCompletionId = waitForSpeechCompletionId)
        _uiState.update { it.copy(isComputerThinking = true) }

        engineJob = viewModelScope.launch {
            coroutineScope {
                val minDelayJob = launch { delay(initialDelayMs) }
                if (awaitSpeechCompletionInDemo && waitForSpeechDone != null) {
                    try {
                        withTimeoutOrNull(speechCompletionTimeoutMs) {
                            waitForSpeechDone.await()
                        }
                    } finally {
                        if (waitForSpeechCompletionId != null) {
                            pendingSpeechCompletions.remove(waitForSpeechCompletionId)
                        }
                    }
                }
                minDelayJob.join()
            }
            val snapshot = _uiState.value
            if (!isActive || snapshot.gameState.status.isGameOver) {
                _uiState.update { it.copy(isComputerThinking = false) }
                return@launch
            }
            val recentPositionKeys = (snapshot.history + snapshot.gameState)
                .groupingBy { it.positionKey() }
                .eachCount()
            val selection = withContext(computeDispatcher) {
                val vsMode = snapshot.mode as? GameMode.VsComputer
                val engineChoice = vsMode?.engine
                    ?: snapshot.effectiveVsComputerEngine(snapshot.setupHumanColor)
                val stockfishRating = vsMode?.stockfishRating
                when (val engine = ChessEngines.engineFor(engineChoice)) {
                    is StockfishMoveEngine -> engine.chooseMoveVsComputerWithFallback(
                        state = snapshot.gameState,
                        difficulty = difficulty,
                        recentPositionKeys = recentPositionKeys,
                        stockfishRating = stockfishRating
                    )
                    is MaiaMoveEngine -> engine.chooseMoveVsComputerWithFallback(
                        state = snapshot.gameState,
                        difficulty = difficulty,
                        recentPositionKeys = recentPositionKeys,
                        maiaRating = vsMode?.maiaRating
                            ?: snapshot.effectiveVsComputerMaiaRating(snapshot.setupHumanColor)
                            ?: MaiaRatings.DEFAULT_RATING
                    )
                    is LeelaMoveEngine -> engine.chooseMoveVsComputerWithFallback(
                        state = snapshot.gameState,
                        difficulty = difficulty,
                        recentPositionKeys = recentPositionKeys,
                        leelaLevel = vsMode?.leelaLevel
                            ?: snapshot.effectiveVsComputerLeelaLevel(snapshot.setupHumanColor)
                            ?: LeelaStrength.DEFAULT_LEVEL
                    )
                    else -> EngineMoveSelection(
                        move = engine.chooseMoveVsComputer(
                            state = snapshot.gameState,
                            difficulty = difficulty,
                            recentPositionKeys = recentPositionKeys
                        )
                    )
                }
            }
            val chosen = selection.move
            if (!isActive || chosen == null) {
                _uiState.update { it.copy(isComputerThinking = false) }
                return@launch
            }
            val fallbackPrefix = when {
                selection.usedStockfishFallback && !hasAnnouncedStockfishFallback -> {
                    hasAnnouncedStockfishFallback = true
                    stockfishFallbackLine(lang)
                }
                selection.usedMaiaFallback && !hasAnnouncedMaiaFallback -> {
                    hasAnnouncedMaiaFallback = true
                    ChessStrings.maiaFallbackAnnouncement(lang)
                }
                selection.usedLeelaFallback && !hasAnnouncedLeelaFallback -> {
                    hasAnnouncedLeelaFallback = true
                    ChessStrings.leelaFallbackAnnouncement(lang)
                }
                else -> null
            }
            _uiState.update { it.copy(isComputerThinking = false) }
            commitMove(chosen, extraAnnouncementPrefix = fallbackPrefix)
        }
    }

    /**
     * Runs live, unscripted AI-vs-AI thinking from the current board position.
     * When "Move explanation" is enabled, waits for the explanation to finish speaking plus
     * a 2.5-second gap before the next side moves automatically.
     */
    private fun launchLiveDemoLoop(
        whiteLevel: Int,
        blackLevel: Int,
        userSide: PieceColor,
        pattern: DemoPattern?,
        whiteEngine: EngineChoice = EngineChoice.CLASSIC,
        blackEngine: EngineChoice = EngineChoice.CLASSIC,
        whiteStockfishRating: Int? = null,
        blackStockfishRating: Int? = null,
        whiteMaiaRating: Int? = null,
        blackMaiaRating: Int? = null,
        whiteLeelaLevel: Int? = null,
        blackLeelaLevel: Int? = null
    ) {
        val initialLevel = if (_uiState.value.gameState.turn == PieceColor.WHITE) whiteLevel else blackLevel
        val initialStepDelayMs = demoMoveIntervalOverrideMs ?: ChessAi.demoMoveDelayMsForLevel(initialLevel)
        val firstDelayMs = demoMoveIntervalOverrideMs ?: (initialStepDelayMs * 0.65).toLong().coerceAtLeast(1200L)

        engineJob = viewModelScope.launch {
            var isFirstMove = true
            while (isActive) {
                if (isFirstMove) {
                    delay(firstDelayMs)
                    isFirstMove = false
                }

                val snapshot = _uiState.value
                if (!snapshot.isDemoRunning || snapshot.mode !is GameMode.Demo) break
                if (snapshot.gameState.status.isGameOver) {
                    _uiState.update { it.copy(isDemoRunning = false, isDemoPaused = false, isComputerThinking = false) }
                    break
                }

                val activeTurn = snapshot.gameState.turn
                val sideLevel = if (activeTurn == PieceColor.WHITE) whiteLevel else blackLevel
                val stepDelayMs = demoMoveIntervalOverrideMs ?: ChessAi.demoMoveDelayMsForLevel(sideLevel)

                _uiState.update { it.copy(isComputerThinking = true) }

                // In the En Passant demo, play the preset setup push (step 0) and en passant capture (step 1),
                // then continue seamlessly with live AI moves.
                var extraSuffix: String? = null
                var stockfishFallbackUsedForMove = false
                var maiaFallbackUsedForMove = false
                var leelaFallbackUsedForMove = false
                val chosen: ChessMove? = run {
                    val epPlan = activeEnPassantDemoPlan
                    if (pattern == DemoPattern.EN_PASSANT && epPlan != null && enPassantDemoStep < 2) {
                        val legal = ChessEngine.allLegalMoves(snapshot.gameState)
                        val scriptedMove = if (enPassantDemoStep == 0) {
                            legal.firstOrNull { it.from == epPlan.setupMoveFrom && it.to == epPlan.setupMoveTo }
                        } else {
                            legal.firstOrNull {
                                it.isEnPassant && it.from == epPlan.captureMoveFrom && it.to == epPlan.captureMoveTo
                            }
                        }
                        if (scriptedMove != null) {
                            extraSuffix = if (enPassantDemoStep == 0) {
                                ChessStrings.enPassantDemoSetupSuffix(userSide, lang)
                            } else {
                                ChessStrings.enPassantDemoCaptureSuffix(lang)
                            }
                            enPassantDemoStep++
                            scriptedMove
                        } else {
                            enPassantDemoStep = 2
                            null
                        }
                    } else {
                        null
                    }
                } ?: withContext(computeDispatcher) {
                    if (pattern != null) {
                        ChessAi.chooseMoveForDemoEnding(
                            state = snapshot.gameState,
                            pattern = pattern,
                            focusSide = userSide,
                            level = sideLevel,
                            recentPositionKeys = demoPositionCounts.toMap()
                        )
                    } else {
                        val engine = ChessEngines.engineFor(
                            if (activeTurn == PieceColor.WHITE) whiteEngine else blackEngine
                        )
                        val sideRating = if (activeTurn == PieceColor.WHITE) {
                            whiteStockfishRating
                        } else {
                            blackStockfishRating
                        }
                        when (engine) {
                            is StockfishMoveEngine -> {
                                val result = engine.chooseMoveForDemoWithFallback(
                                    state = snapshot.gameState,
                                    level = sideLevel,
                                    recentPositionKeys = demoPositionCounts.toMap(),
                                    stockfishRating = sideRating
                                )
                                stockfishFallbackUsedForMove = result.usedStockfishFallback
                                result.move
                            }
                            is MaiaMoveEngine -> {
                                val sideMaiaRating = if (activeTurn == PieceColor.WHITE) {
                                    whiteMaiaRating
                                } else {
                                    blackMaiaRating
                                }
                                val result = engine.chooseMoveForDemoWithFallback(
                                    state = snapshot.gameState,
                                    level = sideLevel,
                                    recentPositionKeys = demoPositionCounts.toMap(),
                                    maiaRating = sideMaiaRating ?: MaiaRatings.DEFAULT_RATING
                                )
                                maiaFallbackUsedForMove = result.usedMaiaFallback
                                result.move
                            }
                            is LeelaMoveEngine -> {
                                val sideLeelaLevel = if (activeTurn == PieceColor.WHITE) {
                                    whiteLeelaLevel
                                } else {
                                    blackLeelaLevel
                                }
                                val result = engine.chooseMoveForDemoWithFallback(
                                    state = snapshot.gameState,
                                    level = sideLevel,
                                    recentPositionKeys = demoPositionCounts.toMap(),
                                    leelaLevel = sideLeelaLevel ?: LeelaStrength.DEFAULT_LEVEL
                                )
                                leelaFallbackUsedForMove = result.usedLeelaFallback
                                result.move
                            }
                            else -> {
                                engine.chooseMoveForDemo(
                                    state = snapshot.gameState,
                                    level = sideLevel,
                                    recentPositionKeys = demoPositionCounts.toMap()
                                )
                            }
                        }
                    }
                }

                if (!isActive || !_uiState.value.isDemoRunning) {
                    _uiState.update { it.copy(isComputerThinking = false) }
                    break
                }
                if (chosen == null) {
                    _uiState.update { it.copy(isDemoRunning = false, isDemoPaused = false, isComputerThinking = false) }
                    break
                }

                val fallbackPrefix = when {
                    stockfishFallbackUsedForMove && !hasAnnouncedStockfishFallback -> {
                        hasAnnouncedStockfishFallback = true
                        stockfishFallbackLine(lang)
                    }
                    maiaFallbackUsedForMove && !hasAnnouncedMaiaFallback -> {
                        hasAnnouncedMaiaFallback = true
                        ChessStrings.maiaFallbackAnnouncement(lang)
                    }
                    leelaFallbackUsedForMove && !hasAnnouncedLeelaFallback -> {
                        hasAnnouncedLeelaFallback = true
                        ChessStrings.leelaFallbackAnnouncement(lang)
                    }
                    else -> null
                }
                val (nextState, _, speechDone) = commitMoveWithSpeechTracking(
                    chosen,
                    extraAnnouncementPrefix = fallbackPrefix,
                    extraAnnouncementSuffix = extraSuffix
                )
                val key = nextState.positionKey()
                demoPositionCounts[key] = (demoPositionCounts[key] ?: 0) + 1

                if (nextState.status.isGameOver) {
                    _uiState.update { it.copy(isDemoRunning = false, isDemoPaused = false, isComputerThinking = false) }
                    break
                }

                // Live Computer vs Computer (pattern == null) with Move explanation ON:
                // start the next turn as soon as TTS finishes the last spoken part, with no extra
                // timer or pause after speech. If nothing was spoken (all 3 parts off) or Move
                // explanation is off (speechDone == null), use the existing explanation-off pacing.
                // Scripted rule/ending demos (pattern != null) keep their existing pacing unchanged.
                if (speechDone != null) {
                    if (pattern == null) {
                        if (awaitSpeechCompletionInDemo) {
                            withTimeoutOrNull(speechCompletionTimeoutMs) {
                                speechDone.await()
                            }
                        } else {
                            delay(stepDelayMs)
                        }
                    } else {
                        val scriptedDelayMs = demoMoveIntervalOverrideMs ?: SCRIPTED_DEMO_MOVE_GAP_MS
                        coroutineScope {
                            val minDelayJob = launch { delay(scriptedDelayMs) }
                            if (awaitSpeechCompletionInDemo) {
                                withTimeoutOrNull(speechCompletionTimeoutMs) {
                                    speechDone.await()
                                }
                            }
                            minDelayJob.join()
                        }
                    }
                    val afterWait = _uiState.value
                    if (!isActive || !afterWait.isDemoRunning || afterWait.isDemoPaused || afterWait.gameState.status.isGameOver) {
                        break
                    }
                } else {
                    delay(stepDelayMs)
                }
            }
        }
    }

    /** Commits a validated legal move (human or AI) and speaks + plays distinct sound identically. */
    private fun commitMove(
        move: ChessMove,
        extraAnnouncementPrefix: String? = null,
        extraAnnouncementSuffix: String? = null
    ): ChessState {
        return commitMoveWithSpeechTracking(move, extraAnnouncementPrefix, extraAnnouncementSuffix).first
    }

    private fun recordCompletedVsComputerGame(mode: GameMode, status: GameStatus): String {
        val vsMode = mode as? GameMode.VsComputer ?: return ""
        if (vsComputerGameRecorded) return ""
        vsComputerGameRecorded = true
        val score = when (status) {
            is GameStatus.Checkmate -> if (status.winner == vsMode.humanColor) 1.0 else 0.0
            is GameStatus.Stalemate, is GameStatus.DrawInsufficientMaterial, is GameStatus.DrawFiftyMove -> 0.5
            else -> return ""
        }
        val current = _uiState.value
        val played = current.gamesPlayed + 1
        val won = current.gamesWon + if (score == 1.0) 1 else 0
        val drawn = current.gamesDrawn + if (score == 0.5) 1 else 0
        val opponentRating = PlayerRating.opponentRating(vsMode.difficulty, vsMode.stockfishRating, vsMode.maiaRating)
        var rating = current.playerRating
        val previousLevel = if (rating > 0) PlayerLevel.forRating(rating) else null
        val speech = when {
            rating > 0 -> {
                val updated = PlayerRating.updatedRating(rating, opponentRating, score)
                val change = updated - rating
                rating = updated
                val ratingLine = ChessStrings.playerRatingUpdated(updated, change, lang)
                val newLevel = PlayerLevel.forRating(updated)
                if (newLevel != previousLevel) ratingLine + " " + ChessStrings.playerLevelReached(newLevel, lang) else ratingLine
            }
            played >= PlayerRating.UNRATED_GAMES -> {
                rating = PlayerRating.STARTING_RATING
                ChessStrings.playerRatingStarted(rating, lang) + " " +
                    ChessStrings.playerLevelReached(PlayerLevel.forRating(rating), lang)
            }
            else -> ""
        }
        _uiState.update { it.copy(playerRating = rating, gamesPlayed = played, gamesWon = won, gamesDrawn = drawn) }
        settingsStorage?.savePlayerRating(rating)
        settingsStorage?.saveGamesPlayed(played)
        settingsStorage?.saveGamesWon(won)
        settingsStorage?.saveGamesDrawn(drawn)
        return speech
    }

    private fun commitMoveWithSpeechTracking(
        move: ChessMove,
        extraAnnouncementPrefix: String? = null,
        extraAnnouncementSuffix: String? = null,
        fromVoice: Boolean = false
    ): Triple<ChessState, Long?, CompletableDeferred<Unit>?> {
        hintJob?.cancel()
        hintJob = null
        val current = _uiState.value
        val previousState = current.gameState
        val nextState = ChessEngine.applyMove(previousState, move)
        if (current.mode is GameMode.VsComputer || current.mode is GameMode.Demo) {
            EngineLearning.recordMove(previousState, move, nextState)
        }
        val updatedHistory = current.history + previousState
        val newlyPinned = ChessEngine.findNewlyPinnedPieces(previousState, nextState, move)
        val shouldExplainMove = current.mode is GameMode.Demo && current.moveExplanationEnabled

        val baseMoveSpeech = if (shouldExplainMove) {
            if (current.moveAndExplanationEnabled) {
                val baseAnnouncement = ChessEngine.formatMoveAnnouncement(
                    move = move,
                    nextState = nextState,
                    lang = lang,
                    includeTurnSuffix = false,
                    newlyPinned = newlyPinned
                )
                if (!extraAnnouncementSuffix.isNullOrBlank()) {
                    "$baseAnnouncement $extraAnnouncementSuffix"
                } else {
                    baseAnnouncement
                }
            } else {
                // Keep mandatory game events (castling, check/checkmate/draw, and newly created pins)
                // audible even when optional move and explanation speech is off.
                ChessStrings.formatMandatoryEventAnnouncement(
                    move = move,
                    nextState = nextState,
                    newlyPinned = newlyPinned,
                    lang = lang
                )
            }
        } else {
            val baseAnnouncement = ChessEngine.formatMoveAnnouncement(
                move = move,
                nextState = nextState,
                lang = lang,
                includeTurnSuffix = current.turnAnnouncementEnabled,
                newlyPinned = newlyPinned
            )
            if (!extraAnnouncementSuffix.isNullOrBlank()) {
                "$baseAnnouncement $extraAnnouncementSuffix"
            } else {
                baseAnnouncement
            }
        }
        val announcement = listOfNotNull(
            extraAnnouncementPrefix?.takeIf { it.isNotBlank() },
            baseMoveSpeech.takeIf { it.isNotBlank() }
        ).joinToString(" ")

        val gameEndExplanation = if (nextState.status.isGameOver && current.mode !is GameMode.Puzzles) {
            ChessGameEndExplainer.explainGameEnd(nextState, updatedHistory, lang)
        } else {
            ""
        }
        val ratingSpeech = if (nextState.status.isGameOver) recordCompletedVsComputerGame(current.mode, nextState.status) else ""
        val moveExplanation = if (shouldExplainMove && current.moveAndExplanationEnabled) {
            ChessMoveExplainer.explainMoveDetail(previousState, move, nextState, lang)
        } else {
            ""
        }
        // Speak the next side's turn only when Turn announcement is enabled and the game has not ended.
        val trailingTurnSpeech = if (shouldExplainMove && current.turnAnnouncementEnabled && !nextState.status.isGameOver) {
            ChessStrings.turnToMove(nextState.turn, lang)
        } else {
            null
        }
        val trailingSpeech = listOfNotNull(
            trailingTurnSpeech?.takeIf { it.isNotBlank() },
            ratingSpeech.takeIf { it.isNotBlank() }
        ).joinToString(" ").takeIf { it.isNotBlank() }
        val cue = soundCueForMove(previousState, move, nextState, current.mode)

        val hasSpokenParts = announcement.isNotBlank() ||
            moveExplanation.isNotBlank() ||
            !trailingSpeech.isNullOrBlank()
        val vsComputerMode = current.mode as? GameMode.VsComputer
        val shouldAwaitVoiceComputerReply = fromVoice &&
            vsComputerMode != null &&
            current.moveExplanationEnabled &&
            !nextState.status.isGameOver &&
            nextState.turn != vsComputerMode.humanColor
        var completionId: Long? = null
        var completionDeferred: CompletableDeferred<Unit>? = null
        if ((shouldExplainMove || shouldAwaitVoiceComputerReply) && hasSpokenParts) {
            completionId = nextSpeechCompletionId++
            completionDeferred = CompletableDeferred<Unit>().also { deferred ->
                pendingSpeechCompletions[completionId] = deferred
            }
        }

        val fullAnnouncement = listOfNotNull(
            announcement.takeIf { it.isNotBlank() },
            moveExplanation.takeIf { it.isNotBlank() },
            trailingSpeech
        ).joinToString(" ")

        _uiState.update {
            it.copy(
                gameState = nextState,
                selectedSquare = null,
                legalMovesForSelection = emptyList(),
                pendingPromotion = null,
                history = updatedHistory,
                moveHistory = current.moveHistory + move,
                gameEndExplanation = gameEndExplanation,
                currentMoveExplanation = moveExplanation,
                isComputerThinking = false,
                lastAnnouncement = fullAnnouncement
            )
        }
        _audioEvents.tryEmit(
            AudioFeedbackEvent(
                speech = announcement,
                cue = cue,
                forceRepeat = false,
                followUpSpeech = moveExplanation.takeIf { it.isNotBlank() },
                trailingSpeech = trailingSpeech,
                completionId = completionId
            )
        )
        return Triple(nextState, completionId, completionDeferred)
    }

    /** Maps every move and game state cleanly to its corresponding SoundEvent or special cue. */
    internal fun soundCueForMove(
        previousState: ChessState,
        move: ChessMove,
        nextState: ChessState,
        mode: GameMode = _uiState.value.mode
    ): SoundCue {
        return when (val status = nextState.status) {
            is GameStatus.Checkmate -> when (mode) {
                is GameMode.VsComputer -> if (status.winner == mode.humanColor) {
                    SoundCue.Event(SoundEvent.WIN)
                } else {
                    SoundCue.Event(SoundEvent.LOSE)
                }
                is GameMode.Puzzles -> SoundCue.Event(SoundEvent.WIN)
                else -> SoundCue.Event(SoundEvent.CHECKMATE)
            }
            is GameStatus.Stalemate -> SoundCue.Stalemate
            is GameStatus.DrawInsufficientMaterial,
            is GameStatus.DrawFiftyMove -> SoundCue.Event(SoundEvent.DRAW)
            is GameStatus.Check -> SoundCue.Event(SoundEvent.CHECK)
            is GameStatus.Active -> when {
                move.promotion != null -> SoundCue.Event(SoundEvent.PAWN_PROMOTION)
                move.isCastling -> SoundCue.Event(SoundEvent.CASTLING)
                move.isEnPassant -> SoundCue.Event(SoundEvent.EN_PASSANT)
                ChessEngine.hasNewlyPinnedPiece(previousState, nextState, move) -> SoundCue.Event(SoundEvent.PIN)
                move.isCapture -> SoundCue.Event(SoundEvent.PIECE_CAPTURE)
                else -> SoundCue.Event(SoundEvent.PIECE_MOVE)
            }
        }
    }

    private fun cancelEngineJob(preserveCompletionId: Long? = null) {
        engineJob?.cancel()
        engineJob = null
        hintJob?.cancel()
        hintJob = null
        voiceListenJob?.cancel()
        voiceListenJob = null
        _uiState.update {
            if (it.isListeningForVoiceMove) it.copy(isListeningForVoiceMove = false) else it
        }
        if (pendingSpeechCompletions.isNotEmpty()) {
            val iterator = pendingSpeechCompletions.entries.iterator()
            while (iterator.hasNext()) {
                val (id, deferred) = iterator.next()
                if (id != preserveCompletionId) {
                    deferred.cancel()
                    iterator.remove()
                }
            }
        }
    }

    private fun recordAnnouncement(message: String) {
        _uiState.update { it.copy(lastAnnouncement = message) }
    }

    private fun emitFeedback(
        message: String,
        cue: SoundCue?,
        forceRepeat: Boolean = false,
        restartBackgroundMusic: Boolean = false
    ) {
        _audioEvents.tryEmit(
            AudioFeedbackEvent(
                speech = message,
                cue = cue,
                forceRepeat = forceRepeat,
                restartBackgroundMusic = restartBackgroundMusic
            )
        )
    }

    override fun onCleared() {
        cancelEngineJob()
        warmupJob?.cancel()
        warmupJob = null
        maiaWarmupJob?.cancel()
        maiaWarmupJob = null
        leelaWarmupJob?.cancel()
        leelaWarmupJob = null
        updateJob?.cancel()
        StockfishEngine.shutdown()
        MaiaEngine.shutdown()
        LeelaEngine.shutdown()
        super.onCleared()
    }

    companion object {
        internal val ENGINE_DISPATCHER: CoroutineDispatcher =
            java.util.concurrent.Executors.newFixedThreadPool(3) { r ->
                Thread(r, "chess-engine").apply {
                    isDaemon = true
                    priority = Thread.NORM_PRIORITY - 1
                }
            }.asCoroutineDispatcher()

        internal const val SCRIPTED_DEMO_MOVE_GAP_MS = 2500L
        internal const val VOICE_LISTEN_START_CUE_DELAY_MS = 350L

        fun soundPreviewKey(choice: SoundChoice): String = when (choice) {
            is SoundChoice.BuiltIn -> "builtin:${choice.index}"
            is SoundChoice.CustomFile -> "custom:${choice.id}"
        }
    }
}
