package com.accessible.chess

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay

// ============================================================================
// High-Contrast Palette
// ============================================================================

internal object HighContrastPalette {
    val Background = Color(0xFF0B0F17)
    val Surface = Color(0xFF141B29)
    val SurfaceElevated = Color(0xFF1E293B)
    val Border = Color(0xFF384763)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFD6E0F0)

    val LightSquare = Color(0xFFE9DEC9)
    val DarkSquare = Color(0xFF475A72)

    val WhiteDiscFill = Color(0xFFFFFFFF)
    val WhiteDiscStroke = Color(0xFF0B0F17)
    val WhiteGlyphColor = Color(0xFF000000)

    val BlackDiscFill = Color(0xFF0B0F17)
    val BlackDiscStroke = Color(0xFFF8FAFC)
    val BlackGlyphColor = Color(0xFFFFFFFF)

    val SelectedFill = Color(0x66FFD60A)
    val SelectedBorder = Color(0xFFFFD60A)

    val LegalMoveDot = Color(0xFF00E5FF)
    val LegalMoveBorder = Color(0xFF00E5FF)

    val CaptureBorder = Color(0xFFFF4D4F)
    val CaptureFill = Color(0x4DFF4D4F)

    val LastMoveFill = Color(0x55F59E0B)
    val LastMoveBorder = Color(0xFFF59E0B)

    val CheckFill = Color(0xCCE5002B)
    val CheckBorder = Color(0xFFFFFFFF)

    val AccentGold = Color(0xFFFFD60A)
    val AccentCyan = Color(0xFF38BDF8)
    val AccentDanger = Color(0xFFFF4D4F)
    val AccentGreen = Color(0xFF22C55E)
}

internal val AccessibleChessColorScheme = darkColorScheme(
    primary = HighContrastPalette.AccentGold,
    onPrimary = Color(0xFF0B0F17),
    secondary = HighContrastPalette.AccentCyan,
    onSecondary = Color(0xFF0B0F17),
    background = HighContrastPalette.Background,
    onBackground = HighContrastPalette.TextPrimary,
    surface = HighContrastPalette.Surface,
    onSurface = HighContrastPalette.TextPrimary,
    surfaceVariant = HighContrastPalette.SurfaceElevated,
    onSurfaceVariant = HighContrastPalette.TextSecondary,
    error = HighContrastPalette.AccentDanger,
    onError = Color(0xFFFFFFFF)
)

// ============================================================================
// Root App Router
// ============================================================================

@Composable
fun AccessibleChessApp(
    uiState: ChessUiState,
    onStartTwoPlayers: () -> Unit,
    onSavePlayerName: (String) -> Unit = {},
    onResetPlayerName: () -> Unit = {},
    onResetPlayerRating: () -> Unit = {},
    onOpenVsComputerSetup: () -> Unit,
    onOpenDemoSetup: () -> Unit,
    onStartPuzzles: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectSetupColor: (PieceColor) -> Unit,
    onSelectSetupDifficulty: (AiDifficulty) -> Unit,
    onConfirmStartVsComputer: () -> Unit,
    onSelectDemoSide: (PieceColor) -> Unit,
    onSelectDemoWhiteLevel: (Int) -> Unit,
    onSelectDemoBlackLevel: (Int) -> Unit,
    onConfirmStartDemo: () -> Unit,
    onStartPatternDemo: (DemoPattern) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectEngine: (String) -> Unit,
    onSelectVoice: (String) -> Unit,
    onSpeechRateChange: (Float) -> Unit = {},
    onPlaySample: () -> Unit,
    onOpenAnnouncementSettings: () -> Unit = {},
    onBackFromAnnouncementSettings: () -> Unit = {},
    onAnnouncementFocusHandled: () -> Unit = {},
    onOpenSoundSettings: () -> Unit = {},
    onBackFromSoundSettings: () -> Unit = {},
    onOpenTtsAndLanguageSettings: () -> Unit = {},
    onBackFromTtsAndLanguageSettings: () -> Unit = {},
    onOpenEngineSettings: () -> Unit = {},
    onSelectDefaultEngine: (EngineChoice) -> Unit = {},
    onToggleSeparateEngines: (Boolean) -> Unit = {},
    onSelectWhiteEngine: (EngineChoice) -> Unit = {},
    onSelectBlackEngine: (EngineChoice) -> Unit = {},
    onVsComputerStockfishRatingChange: (Int) -> Unit = {},
    onWhiteStockfishRatingChange: (Int) -> Unit = {},
    onBlackStockfishRatingChange: (Int) -> Unit = {},
    onVsComputerMaiaRatingChange: (Int) -> Unit = {},
    onWhiteMaiaRatingChange: (Int) -> Unit = {},
    onBlackMaiaRatingChange: (Int) -> Unit = {},
    onVsComputerLeelaLevelChange: (Int) -> Unit = {},
    onWhiteLeelaLevelChange: (Int) -> Unit = {},
    onBlackLeelaLevelChange: (Int) -> Unit = {},
    onSelectSetupEngine: (EngineChoice) -> Unit = {},
    onSelectDemoWhiteEngine: (EngineChoice) -> Unit = {},
    onSelectDemoBlackEngine: (EngineChoice) -> Unit = {},
    onDownloadLeelaNetwork: () -> Unit = {},
    onCancelLeelaDownload: () -> Unit = {},
    onOpenLeelaNetwork: () -> Unit = {},
    onBackFromLeelaNetwork: () -> Unit = {},
    onSelectLeelaNetwork: (LeelaNetwork) -> Unit = {},
    onDownloadLeelaNetworkForModel: (LeelaNetwork) -> Unit = onSelectLeelaNetwork,
    onDeleteLeelaNetwork: (LeelaNetwork) -> Unit = {},
    onBackFromEngineSettings: () -> Unit = {},
    onOpenMaiaModel: () -> Unit = {},
    onBackFromMaiaModel: () -> Unit = {},
    onUseMaiaModel: (MaiaModel) -> Unit = {},
    onDeleteMaiaModel: (MaiaModel) -> Unit = {},
    onDownloadMaiaModel: (MaiaModel) -> Unit = {},
    onCancelMaiaDownload: () -> Unit = {},
    onOpenVoiceInputSettings: () -> Unit = {},
    onSelectVoiceInputLanguage: (VoiceInputLanguage) -> Unit = {},
    onDownloadVoicePack: (VoiceInputLanguage) -> Unit = {},
    onDeleteVoicePack: (VoiceInputLanguage) -> Unit = {},
    onBackFromVoiceInputSettings: () -> Unit = {},
    onOpenBackgroundMusicSettings: () -> Unit = {},
    onToggleBgMusicEnabled: (Boolean) -> Unit = {},
    onChangeBgMusicVolume: (Int) -> Unit = {},
    onToggleBgMusicDucking: (Boolean) -> Unit = {},
    onSelectBgMusicTrack: (String) -> Unit = {},
    onRemoveBgMusicTrack: (String) -> Unit = {},
    onChooseBgMusicFromFile: () -> Unit = {},
    onBackFromBgMusicSettings: () -> Unit = {},
    onOpenSoundPicker: (SoundEvent) -> Unit,
    onToggleSoundEnabled: (SoundEvent, Boolean) -> Unit = { _, _ -> },
    onSelectBuiltInSound: (SoundEvent, Int) -> Unit,
    onSelectCustomSound: (SoundEvent, CustomSoundEntry) -> Unit,
    onRemoveCustomSound: (SoundEvent, String) -> Unit,
    onChooseSoundFromFiles: (SoundEvent) -> Unit,
    onBackFromSoundPicker: () -> Unit,
    onBackToStart: () -> Unit,
    onRequestLeaveGame: () -> Unit,
    onConfirmLeaveGame: () -> Unit,
    onCancelLeaveGame: () -> Unit,
    onReturnFocusHandled: () -> Unit,
    onSquareTap: (Square) -> Unit,
    onPromotionSelected: (PieceType) -> Unit,
    onPromotionCanceled: () -> Unit,
    onUndo: () -> Unit,
    onRepeat: () -> Unit,
    onReadMyPieces: () -> Unit,
    onPauseDemo: () -> Unit,
    onResumeDemo: () -> Unit,
    onHint: () -> Unit,
    onGameHint: () -> Unit = {},
    onPreviousPuzzle: () -> Unit = {},
    onNextPuzzle: () -> Unit,
    onToggleMoveExplanation: (Boolean) -> Unit = {},
    onToggleMoveAndExplanation: (Boolean) -> Unit = {},
    onToggleTurnAnnouncement: (Boolean) -> Unit = {},
    onToggleListeningAnnouncement: (Boolean) -> Unit = {},
    onToggleRecognisedMoveAnnouncement: (Boolean) -> Unit = {},
    onToggleQuestionAnnouncement: (Boolean) -> Unit = {},
    onToggleOptionsAnnouncement: (Boolean) -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onUpdateNow: (String) -> Unit = {},
    onDismissUpdate: () -> Unit = {},
    onSpeakMove: () -> Unit = {},
    onSelectPlayTab: () -> Unit = {},
    onSelectLearnTab: () -> Unit = {},
    onOpenLearnSection: (String) -> Unit = {},
    onBackFromLearnSection: () -> Unit = {},
    onOpenLearnLesson: (String) -> Unit = {},
    onBackFromLearnLesson: () -> Unit = {},
    onListenLearnLesson: () -> Unit = {},
    onStartLearnPractice: () -> Unit = {},
    onBackFromLearnPractice: () -> Unit = {},
    onAnswerLearnQuiz: (Int) -> Unit = {},
    onLearnBoardSquareTap: (Square) -> Unit = {},
    onLearnPromotionSelected: (PieceType) -> Unit = {},
    onLearnPromotionCanceled: () -> Unit = {},
    onLearnBoardUndo: () -> Unit = {},
    onLearnBoardReadPieces: () -> Unit = {},
    onFinishLearnPractice: () -> Unit = {}
) {
    when (val screen = uiState.screen) {
        AppScreen.Welcome -> WelcomeScreen(
            onSaveName = onSavePlayerName
        )
        AppScreen.Start -> StartModeScreen(
            greeting = uiState.homeGreeting,
            selectedLanguage = uiState.selectedLanguage,
            returnFocusMode = uiState.returnFocusMode,
            onReturnFocusHandled = onReturnFocusHandled,
            onStartTwoPlayers = onStartTwoPlayers,
            onOpenVsComputerSetup = onOpenVsComputerSetup,
            onOpenDemoSetup = onOpenDemoSetup,
            onStartPuzzles = onStartPuzzles,
            bottomBar = {
                AccessibleBottomNavBar(
                    selectedTab = BottomNavTab.PLAY,
                    onSelectPlay = onSelectPlayTab,
                    onSelectLearn = onSelectLearnTab,
                    onSelectSettings = onOpenSettings
                )
            }
        )
        AppScreen.VsComputerSetup -> VsComputerSetupScreen(
            selectedColor = uiState.setupHumanColor,
            selectedDifficulty = uiState.setupDifficulty,
            effectiveOpponentEngine = uiState.effectiveVsComputerEngine(uiState.setupHumanColor),
            stockfishRating = uiState.vsComputerStockfishRating,
            maiaRating = uiState.vsComputerMaiaRating,
            leelaLevel = uiState.vsComputerLeelaLevel,
            leelaNetworkInstalled = uiState.leelaNetworkInstalled,
            leelaDownload = uiState.leelaDownload,
            selectedLanguage = uiState.selectedLanguage,
            onSelectColor = onSelectSetupColor,
            onSelectEngine = onSelectSetupEngine,
            onSelectDifficulty = onSelectSetupDifficulty,
            onStockfishRatingChange = onVsComputerStockfishRatingChange,
            onMaiaRatingChange = onVsComputerMaiaRatingChange,
            onLeelaLevelChange = onVsComputerLeelaLevelChange,
            onDownloadLeelaNetwork = onDownloadLeelaNetwork,
            onCancelLeelaDownload = onCancelLeelaDownload,
            onStart = onConfirmStartVsComputer,
            onBack = onBackToStart
        )
        AppScreen.DemoSetup -> DemoSetupScreen(
            selectedSide = uiState.setupDemoSide,
            whiteEngine = uiState.effectiveWhiteEngine(),
            blackEngine = uiState.effectiveBlackEngine(),
            whiteLevel = uiState.demoWhiteLevel,
            blackLevel = uiState.demoBlackLevel,
            whiteStockfishRating = uiState.whiteStockfishRating,
            blackStockfishRating = uiState.blackStockfishRating,
            whiteMaiaRating = uiState.whiteMaiaRating,
            blackMaiaRating = uiState.blackMaiaRating,
            whiteLeelaLevel = uiState.whiteLeelaLevel,
            blackLeelaLevel = uiState.blackLeelaLevel,
            leelaNetworkInstalled = uiState.leelaNetworkInstalled,
            leelaDownload = uiState.leelaDownload,
            selectedLanguage = uiState.selectedLanguage,
            onSelectSide = onSelectDemoSide,
            onSelectWhiteEngine = onSelectDemoWhiteEngine,
            onSelectBlackEngine = onSelectDemoBlackEngine,
            onSelectWhiteLevel = onSelectDemoWhiteLevel,
            onSelectBlackLevel = onSelectDemoBlackLevel,
            onWhiteStockfishRatingChange = onWhiteStockfishRatingChange,
            onBlackStockfishRatingChange = onBlackStockfishRatingChange,
            onWhiteMaiaRatingChange = onWhiteMaiaRatingChange,
            onBlackMaiaRatingChange = onBlackMaiaRatingChange,
            onWhiteLeelaLevelChange = onWhiteLeelaLevelChange,
            onBlackLeelaLevelChange = onBlackLeelaLevelChange,
            onDownloadLeelaNetwork = onDownloadLeelaNetwork,
            onCancelLeelaDownload = onCancelLeelaDownload,
            onStartDemo = onConfirmStartDemo,
            onStartPatternDemo = onStartPatternDemo,
            onBack = onBackToStart
        )
        AppScreen.Settings -> SettingsScreen(
            selectedLanguage = uiState.selectedLanguage,
            onSelectLanguage = onSelectLanguage,
            defaultEngine = uiState.defaultEngine,
            separateEnginesEnabled = uiState.separateEnginesEnabled,
            whiteEngineChoice = uiState.whiteEngineChoice,
            blackEngineChoice = uiState.blackEngineChoice,
            voiceInputLanguage = uiState.voiceInputLanguage,
            isCheckingForUpdates = uiState.isCheckingForUpdates,
            focusAnnouncementSettings = uiState.returnFocusToAnnouncementSettings,
            onAnnouncementFocusHandled = onAnnouncementFocusHandled,
            onOpenAnnouncementSettings = onOpenAnnouncementSettings,
            onOpenSoundSettings = onOpenSoundSettings,
            onOpenTtsAndLanguageSettings = onOpenTtsAndLanguageSettings,
            onOpenEngineSettings = onOpenEngineSettings,
            onOpenVoiceInputSettings = onOpenVoiceInputSettings,
            playerName = uiState.playerName,
            onResetPlayerName = onResetPlayerName,
            ratingRowLabel = uiState.ratingRowLabel,
            onResetPlayerRating = onResetPlayerRating,
            onCheckForUpdates = onCheckForUpdates,
            bottomBar = {
                AccessibleBottomNavBar(
                    selectedTab = BottomNavTab.SETTINGS,
                    onSelectPlay = onSelectPlayTab,
                    onSelectLearn = onSelectLearnTab,
                    onSelectSettings = onOpenSettings
                )
            },
            onBack = onBackToStart
        )
        AppScreen.TtsAndLanguageSettings -> TtsAndLanguageSettingsScreen(
            selectedLanguage = uiState.selectedLanguage,
            selectedEnginePackage = uiState.selectedEnginePackage,
            availableEngines = uiState.availableEngines,
            selectedVoiceName = uiState.selectedVoiceName,
            availableVoices = uiState.availableVoices,
            speechRate = uiState.speechRate,
            onSelectLanguage = onSelectLanguage,
            onSelectEngine = onSelectEngine,
            onSelectVoice = onSelectVoice,
            onSpeechRateChange = onSpeechRateChange,
            onPlaySample = onPlaySample,
            onBack = onBackFromTtsAndLanguageSettings
        )
        AppScreen.AnnouncementSettings -> AnnouncementSettingsScreen(
            moveExplanationEnabled = uiState.moveExplanationEnabled,
            moveAndExplanationEnabled = uiState.moveAndExplanationEnabled,
            turnAnnouncementEnabled = uiState.turnAnnouncementEnabled,
            listeningAnnouncementEnabled = uiState.listeningAnnouncementEnabled,
            recognisedMoveAnnouncementEnabled = uiState.recognisedMoveAnnouncementEnabled,
            questionAnnouncementEnabled = uiState.questionAnnouncementEnabled,
            optionsAnnouncementEnabled = uiState.optionsAnnouncementEnabled,
            onToggleMoveExplanation = onToggleMoveExplanation,
            onToggleMoveAndExplanation = onToggleMoveAndExplanation,
            onToggleTurnAnnouncement = onToggleTurnAnnouncement,
            onToggleListeningAnnouncement = onToggleListeningAnnouncement,
            onToggleRecognisedMoveAnnouncement = onToggleRecognisedMoveAnnouncement,
            onToggleQuestionAnnouncement = onToggleQuestionAnnouncement,
            onToggleOptionsAnnouncement = onToggleOptionsAnnouncement,
            onBack = onBackFromAnnouncementSettings
        )
        AppScreen.EngineSettings -> EngineSettingsScreen(
            selectedEngine = uiState.defaultEngine,
            separateEnginesEnabled = uiState.separateEnginesEnabled,
            selectedWhiteEngine = uiState.whiteEngineChoice,
            selectedBlackEngine = uiState.blackEngineChoice,
            whiteStockfishRating = uiState.whiteStockfishRating,
            blackStockfishRating = uiState.blackStockfishRating,
            whiteMaiaRating = uiState.whiteMaiaRating,
            blackMaiaRating = uiState.blackMaiaRating,
            whiteLeelaLevel = uiState.whiteLeelaLevel,
            blackLeelaLevel = uiState.blackLeelaLevel,
            leelaActiveNetworkId = uiState.leelaActiveNetworkId,
            downloadedLeelaNetworks = uiState.downloadedLeelaNetworks,
            leelaNetworkInstalled = uiState.leelaNetworkInstalled,
            leelaDownload = uiState.leelaDownload,
            downloadedMaiaModels = uiState.downloadedMaiaModels,
            maiaActiveModelId = uiState.maiaActiveModelId,
            maiaDownload = uiState.maiaDownload,
            language = uiState.selectedLanguage,
            onSelectEngine = onSelectDefaultEngine,
            onToggleSeparateEngines = onToggleSeparateEngines,
            onSelectWhiteEngine = onSelectWhiteEngine,
            onSelectBlackEngine = onSelectBlackEngine,
            onWhiteStockfishRatingChange = onWhiteStockfishRatingChange,
            onBlackStockfishRatingChange = onBlackStockfishRatingChange,
            onWhiteMaiaRatingChange = onWhiteMaiaRatingChange,
            onBlackMaiaRatingChange = onBlackMaiaRatingChange,
            onWhiteLeelaLevelChange = onWhiteLeelaLevelChange,
            onBlackLeelaLevelChange = onBlackLeelaLevelChange,
            onDownloadLeelaNetwork = onDownloadLeelaNetwork,
            onCancelLeelaDownload = onCancelLeelaDownload,
            onOpenLeelaNetwork = onOpenLeelaNetwork,
            onOpenMaiaModel = onOpenMaiaModel,
            onBack = onBackFromEngineSettings
        )
        AppScreen.LeelaNetwork -> LeelaNetworkScreen(
            downloadedNetworks = uiState.downloadedLeelaNetworks,
            activeNetworkId = uiState.leelaActiveNetworkId,
            download = uiState.leelaDownload,
            language = uiState.selectedLanguage,
            onSelectNetwork = onSelectLeelaNetwork,
            onDownloadNetwork = onDownloadLeelaNetworkForModel,
            onDeleteNetwork = onDeleteLeelaNetwork,
            onCancelDownload = onCancelLeelaDownload,
            onBack = onBackFromLeelaNetwork
        )
        AppScreen.MaiaModel -> MaiaModelScreen(
            downloadedModels = uiState.downloadedMaiaModels,
            activeModelId = uiState.maiaActiveModelId,
            download = uiState.maiaDownload,
            onUseModel = onUseMaiaModel,
            onDeleteModel = onDeleteMaiaModel,
            onDownloadModel = onDownloadMaiaModel,
            onCancelDownload = onCancelMaiaDownload,
            onBack = onBackFromMaiaModel
        )
        AppScreen.VoiceInputSettings -> VoiceInputSettingsScreen(
            selectedLanguage = uiState.voiceInputLanguage,
            downloadedPacks = uiState.downloadedVoicePacks,
            downloadingPack = uiState.downloadingVoicePack,
            downloadProgress = uiState.voicePackDownloadProgress,
            onSelectLanguage = onSelectVoiceInputLanguage,
            onDownloadPack = onDownloadVoicePack,
            onDeletePack = onDeleteVoicePack,
            onBack = onBackFromVoiceInputSettings
        )
        AppScreen.SoundSettings -> SoundSettingsScreen(
            soundChoices = uiState.soundChoices,
            soundEnabled = uiState.soundEnabled,
            customSounds = uiState.customSounds,
            onOpenBackgroundMusicSettings = onOpenBackgroundMusicSettings,
            onOpenSoundPicker = onOpenSoundPicker,
            onBack = onBackFromSoundSettings
        )
        AppScreen.BackgroundMusicSettings -> BackgroundMusicSettingsScreen(
            draftEnabled = uiState.draftBgMusicEnabled,
            draftVolume = uiState.draftBgMusicVolume,
            draftDuckingEnabled = uiState.draftBgMusicDuckingEnabled,
            draftSelectedTrackId = if (uiState.draftBgMusicEnabled) uiState.draftBgMusicSelectedTrackId else null,
            tracks = uiState.bgMusicTracks,
            onToggleEnabled = onToggleBgMusicEnabled,
            onVolumeChange = onChangeBgMusicVolume,
            onToggleDuckingEnabled = onToggleBgMusicDucking,
            onSelectTrack = onSelectBgMusicTrack,
            onRemoveTrack = onRemoveBgMusicTrack,
            onChooseFromFile = onChooseBgMusicFromFile,
            onBack = onBackFromBgMusicSettings
        )
        is AppScreen.SoundPicker -> SoundPickerScreen(
            event = screen.event,
            isEventEnabled = uiState.isSoundEnabled(screen.event),
            selectedChoice = if (uiState.isSoundEnabled(screen.event)) {
                uiState.draftSoundChoice ?: uiState.soundChoices[screen.event]
            } else {
                null
            },
            customSounds = uiState.customSounds[screen.event].orEmpty(),
            onToggleEnabled = { enabled -> onToggleSoundEnabled(screen.event, enabled) },
            onSelectBuiltIn = { idx -> onSelectBuiltInSound(screen.event, idx) },
            onSelectCustomSound = { entry -> onSelectCustomSound(screen.event, entry) },
            onRemoveCustomSound = { entryId -> onRemoveCustomSound(screen.event, entryId) },
            onChooseFromFiles = { onChooseSoundFromFiles(screen.event) },
            onBack = onBackFromSoundPicker
        )
        AppScreen.Board -> ChessBoardScreen(
            uiState = uiState,
            onRequestLeaveGame = onRequestLeaveGame,
            onConfirmLeaveGame = onConfirmLeaveGame,
            onCancelLeaveGame = onCancelLeaveGame,
            onBackToStart = onBackToStart,
            onSquareTap = onSquareTap,
            onPromotionSelected = onPromotionSelected,
            onPromotionCanceled = onPromotionCanceled,
            onUndo = onUndo,
            onRepeat = onRepeat,
            onReadMyPieces = onReadMyPieces,
            onPauseDemo = onPauseDemo,
            onResumeDemo = onResumeDemo,
            onHint = onHint,
            onGameHint = onGameHint,
            onPreviousPuzzle = onPreviousPuzzle,
            onNextPuzzle = onNextPuzzle,
            onSpeakMove = onSpeakMove
        )
        AppScreen.LearnParts -> LearnPartsScreen(
            selectedLanguage = uiState.selectedLanguage,
            onOpenPart = onOpenLearnLesson,
            onOpenSection = onOpenLearnSection,
            onSelectPlay = onSelectPlayTab,
            onSelectLearn = onSelectLearnTab,
            onSelectSettings = onOpenSettings
        )
        AppScreen.LearnSection -> LearnSectionScreen(
            selectedLanguage = uiState.selectedLanguage,
            sectionId = uiState.activeLearnSectionId,
            onOpenPart = onOpenLearnLesson,
            onBack = onBackFromLearnSection,
            onSelectPlay = onSelectPlayTab,
            onSelectLearn = onSelectLearnTab,
            onSelectSettings = onOpenSettings
        )
        AppScreen.LearnLesson -> LearnLessonScreen(
            selectedLanguage = uiState.selectedLanguage,
            partId = uiState.activeLearnPartId,
            onListen = onListenLearnLesson,
            onStartPractice = onStartLearnPractice,
            onBack = onBackFromLearnLesson
        )
        AppScreen.LearnPracticeQuiz -> LearnPracticeQuizScreen(
            selectedLanguage = uiState.selectedLanguage,
            questions = uiState.learnQuizQuestions,
            questionIndex = uiState.learnQuizIndex,
            stepIndex = uiState.learnPracticeIndex,
            totalSteps = uiState.learnPracticeItems.size,
            feedback = uiState.learnQuizFeedback,
            onSelectOption = onAnswerLearnQuiz,
            onBack = onBackFromLearnPractice
        )
        AppScreen.LearnPracticeBoard -> LearnPracticeBoardScreen(
            uiState = uiState,
            selectedLanguage = uiState.selectedLanguage,
            partId = uiState.activeLearnPartId,
            task = uiState.learnBoardTask,
            stepIndex = uiState.learnPracticeIndex,
            totalSteps = uiState.learnPracticeItems.size,
            tappedSquare = uiState.learnBoardTappedSquare,
            feedback = uiState.learnBoardFeedback,
            isComplete = uiState.learnBoardPracticeComplete,
            onSquareTap = onLearnBoardSquareTap,
            onPromotionSelected = onLearnPromotionSelected,
            onPromotionCanceled = onLearnPromotionCanceled,
            onUndo = onLearnBoardUndo,
            onRepeat = onRepeat,
            onReadMyPieces = onLearnBoardReadPieces,
            onSpeakMove = onSpeakMove,
            onNext = onFinishLearnPractice,
            onBack = onBackFromLearnPractice
        )
    }

    val availableUpdate = uiState.availableUpdate
    if (availableUpdate != null) {
        UpdateAvailableDialog(
            updateInfo = availableUpdate,
            onUpdateNow = { onUpdateNow(availableUpdate.downloadUrl) },
            onDismissLater = onDismissUpdate
        )
    }
}

// ============================================================================
// Start Screen (App Name, "Choose a mode" Heading, and Buttons Only)
// ============================================================================

@Composable
private fun StartModeScreen(
    greeting: String,
    selectedLanguage: AppLanguage,
    returnFocusMode: StartModeKey?,
    onReturnFocusHandled: () -> Unit,
    onStartTwoPlayers: () -> Unit,
    onOpenVsComputerSetup: () -> Unit,
    onOpenDemoSetup: () -> Unit,
    onStartPuzzles: () -> Unit,
    bottomBar: @Composable () -> Unit = {}
) {
    val windowInfo = LocalWindowInfo.current
    val twoPlayersFocus = remember { FocusRequester() }
    val vsComputerFocus = remember { FocusRequester() }
    val demoFocus = remember { FocusRequester() }
    val puzzlesFocus = remember { FocusRequester() }

    // One-shot TalkBack focus placement after leaving a game: waits until the leave dialog's
    // popup window has closed and the Activity window regains focus, then moves focus once onto
    // the chosen mode button and immediately clears the trigger so focus is never trapped.
    LaunchedEffect(returnFocusMode, windowInfo.isWindowFocused) {
        val target = returnFocusMode ?: return@LaunchedEffect
        if (!windowInfo.isWindowFocused) return@LaunchedEffect
        delay(320L)
        try {
            when (target) {
                StartModeKey.TWO_PLAYERS -> twoPlayersFocus.requestFocus()
                StartModeKey.VS_COMPUTER -> vsComputerFocus.requestFocus()
                StartModeKey.DEMO -> demoFocus.requestFocus()
                StartModeKey.PUZZLES -> puzzlesFocus.requestFocus()
            }
        } catch (_: Throwable) {
        } finally {
            onReturnFocusHandled()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = HighContrastPalette.Background,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = bottomBar
    ) { innerPadding ->
        // Single flat scrollable column with explicit linear traversal order so TalkBack swipes
        // cleanly from the title through Puzzles and never gets stuck or repeats boundary sounds.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp)
                .semantics { isTraversalGroup = true },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // App title banner without extra Surface traversal-group nesting.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(HighContrastPalette.Surface)
                    .border(2.dp, HighContrastPalette.AccentGold, RoundedCornerShape(20.dp))
                    .padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(HighContrastPalette.WhiteDiscFill)
                        .border(3.dp, HighContrastPalette.AccentGold, CircleShape)
                        .clearAndSetSemantics {},
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = PieceType.KNIGHT.glyph,
                        color = HighContrastPalette.WhiteGlyphColor,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Black
                    )
                }
                Text(
                    text = "Accessible Chess",
                    color = HighContrastPalette.TextPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.semantics {
                        heading()
                        traversalIndex = 1f
                    }
                )
            }

            Text(
                text = greeting,
                color = HighContrastPalette.TextSecondary,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .testTag("start_greeting")
                    .semantics { traversalIndex = 2f }
            )

            Text(
                text = "Choose a mode",
                color = HighContrastPalette.AccentGold,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .semantics {
                        heading()
                        traversalIndex = 2.5f
                    }
            )

            ModeCardButton(
                title = "Two players",
                icon = Icons.Rounded.People,
                accentColor = HighContrastPalette.AccentGold,
                tag = "mode_two_players",
                traversalOrder = 3f,
                focusRequester = twoPlayersFocus,
                onClick = onStartTwoPlayers
            )

            ModeCardButton(
                title = "Play vs computer",
                icon = Icons.Rounded.SmartToy,
                accentColor = HighContrastPalette.AccentCyan,
                tag = "mode_vs_computer",
                traversalOrder = 4f,
                focusRequester = vsComputerFocus,
                onClick = onOpenVsComputerSetup
            )

            ModeCardButton(
                title = "Computer vs Computer",
                icon = Icons.Rounded.AutoAwesome,
                accentColor = HighContrastPalette.AccentGreen,
                tag = "mode_demo",
                traversalOrder = 5f,
                focusRequester = demoFocus,
                onClick = onOpenDemoSetup
            )

            ModeCardButton(
                title = "Puzzles",
                icon = Icons.Rounded.Extension,
                accentColor = HighContrastPalette.AccentGold,
                tag = "mode_puzzles",
                traversalOrder = 6f,
                focusRequester = puzzlesFocus,
                onClick = onStartPuzzles
            )
        }
    }
}

@Composable
private fun WelcomeScreen(
    onSaveName: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    val trimmedName = name.trim()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = HighContrastPalette.Background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp)
                .semantics { isTraversalGroup = true },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Welcome to Accessible Chess",
                    color = HighContrastPalette.TextPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .testTag("welcome_title")
                        .semantics {
                            heading()
                            traversalIndex = 0f
                        }
                )
                Text(
                    text = "This app is a chess game you play entirely by ear, with spoken moves and full TalkBack support.",
                    color = HighContrastPalette.TextSecondary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .testTag("welcome_intro_1")
                        .semantics { traversalIndex = 1f }
                )
                Text(
                    text = "You can play against another player, play against the computer, watch two computers play, or solve puzzles.",
                    color = HighContrastPalette.TextSecondary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .testTag("welcome_intro_2")
                        .semantics { traversalIndex = 2f }
                )
                Text(
                    text = "In a game, double tap a piece to select it, then double tap a square to move it.",
                    color = HighContrastPalette.TextSecondary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .testTag("welcome_intro_3")
                        .semantics { traversalIndex = 3f }
                )
                Text(
                    text = "Enter your name",
                    color = HighContrastPalette.AccentGold,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .testTag("welcome_name_heading")
                        .semantics {
                            heading()
                            traversalIndex = 4f
                        }
                )
                Text(
                    text = "Your name is needed to create your profile and to check your status and your rating.",
                    color = HighContrastPalette.TextSecondary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .testTag("welcome_name_description")
                        .semantics { traversalIndex = 5f }
                )
                Text(
                    text = "Your name stays saved until you reset it in Settings",
                    color = HighContrastPalette.AccentGold,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .testTag("welcome_name_saved_heading")
                        .semantics {
                            heading()
                            traversalIndex = 6f
                        }
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Your name") },
                    placeholder = { Text("Type your name") },
                    singleLine = true,
                    textStyle = TextStyle(color = HighContrastPalette.TextPrimary, fontSize = 18.sp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (trimmedName.isNotEmpty()) onSaveName(trimmedName) }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .testTag("welcome_name_field")
                        .semantics { traversalIndex = 7f }
                )
                Button(
                    onClick = { onSaveName(trimmedName) },
                    enabled = trimmedName.isNotEmpty(),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HighContrastPalette.AccentGold,
                        contentColor = HighContrastPalette.Background,
                        disabledContainerColor = HighContrastPalette.Surface,
                        disabledContentColor = Color(0xFF7B879D)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 62.dp)
                        .testTag("welcome_save_name")
                        .semantics { traversalIndex = 8f }
                ) {
                    Text("Save", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun ModeCardButton(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    tag: String,
    traversalOrder: Float,
    focusRequester: FocusRequester,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    val interactionSource = remember { MutableInteractionSource() }

    // Uses a single touch-mode-capable focusable target (without clickable's focusableInNonTouchMode)
    // so FocusRequester.requestFocus() reliably emits TYPE_VIEW_FOCUSED to TalkBack on real phones,
    // announcing the button label exactly once and allowing unobstructed forward/backward swiping.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .heightIn(min = 68.dp)
            .clip(shape)
            .background(HighContrastPalette.SurfaceElevated)
            .border(2.dp, accentColor, shape)
            .indication(interactionSource, ripple(color = accentColor))
            .focusRequester(focusRequester)
            .focusable(interactionSource = interactionSource)
            .pointerInput(onClick) {
                detectTapGestures(
                    onPress = { offset ->
                        val press = PressInteraction.Press(offset)
                        interactionSource.emit(press)
                        val released = tryAwaitRelease()
                        interactionSource.emit(
                            if (released) PressInteraction.Release(press)
                            else PressInteraction.Cancel(press)
                        )
                    },
                    onTap = { onClick() }
                )
            }
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp &&
                    (event.key == Key.Enter || event.key == Key.Spacebar || event.key == Key.DirectionCenter)
                ) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                traversalIndex = traversalOrder
                onClick(label = null) {
                    onClick()
                    true
                }
            }
            .testTag(tag)
            .padding(horizontal = 18.dp, vertical = 18.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(HighContrastPalette.Surface)
                    .border(2.dp, accentColor, CircleShape)
                    .clearAndSetSemantics {},
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(24.dp)
                )
            }
            Text(
                text = title,
                color = HighContrastPalette.TextPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

// ============================================================================
// Play vs Computer Setup Screen
// ============================================================================

@Composable
internal fun VsComputerSetupScreen(
    selectedColor: PieceColor,
    selectedDifficulty: AiDifficulty,
    effectiveOpponentEngine: EngineChoice = EngineChoice.CLASSIC,
    stockfishRating: Int = StockfishRatings.DEFAULT_RATING,
    maiaRating: Int = MaiaRatings.DEFAULT_RATING,
    leelaLevel: Int = LeelaStrength.DEFAULT_LEVEL,
    leelaNetworkInstalled: Boolean = false,
    leelaDownload: LeelaDownloadState? = null,
    selectedLanguage: AppLanguage = AppLanguage.ENGLISH_US,
    onSelectColor: (PieceColor) -> Unit,
    onSelectEngine: (EngineChoice) -> Unit = {},
    onSelectDifficulty: (AiDifficulty) -> Unit,
    onStockfishRatingChange: (Int) -> Unit = {},
    onMaiaRatingChange: (Int) -> Unit = {},
    onLeelaLevelChange: (Int) -> Unit = {},
    onDownloadLeelaNetwork: () -> Unit = {},
    onCancelLeelaDownload: () -> Unit = {},
    onStart: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = HighContrastPalette.Background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onBack,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(2.dp, HighContrastPalette.Border),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .testTag("setup_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = null,
                            tint = HighContrastPalette.TextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Back",
                            color = HighContrastPalette.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Play vs computer",
                        color = HighContrastPalette.TextPrimary,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.semantics { heading() }
                    )
                }

                Text(
                    text = "Choose your side",
                    color = HighContrastPalette.AccentGold,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SelectableOptionButton(
                        label = "White",
                        isSelected = selectedColor == PieceColor.WHITE,
                        tag = "setup_side_white",
                        onClick = { onSelectColor(PieceColor.WHITE) },
                        modifier = Modifier.weight(1f)
                    )
                    SelectableOptionButton(
                        label = "Black",
                        isSelected = selectedColor == PieceColor.BLACK,
                        tag = "setup_side_black",
                        onClick = { onSelectColor(PieceColor.BLACK) },
                        modifier = Modifier.weight(1f)
                    )
                }

                AccessibleDropdownSection(
                    headingText = ChessStrings.engineSelectHeading(selectedLanguage),
                    currentValue = ChessStrings.engineName(effectiveOpponentEngine, selectedLanguage),
                    dropdownTag = "setup_engine_dropdown",
                    items = ChessEngines.all.map { engine ->
                        DropdownOption(
                            id = engine.choice.id,
                            label = ChessStrings.engineName(engine.choice, selectedLanguage),
                            isSelected = engine.choice == effectiveOpponentEngine,
                            tag = "setup_engine_${engine.choice.id}",
                            summary = ChessStrings.engineSummary(engine.choice, selectedLanguage)
                        )
                    },
                    onItemSelected = { id ->
                        onSelectEngine(EngineChoice.fromId(id))
                    }
                )

                when (effectiveOpponentEngine) {
                    EngineChoice.MAIA -> MaiaRatingSliderCard(
                        label = "Maia rating",
                        rating = maiaRating,
                        sliderTag = "setup_maia_rating_slider",
                        onRatingChange = onMaiaRatingChange
                    )
                    EngineChoice.STOCKFISH -> StockfishRatingSliderCard(
                        label = "Stockfish rating",
                        rating = stockfishRating,
                        sliderTag = "setup_stockfish_rating_slider",
                        onRatingChange = onStockfishRatingChange
                    )
                    EngineChoice.LEELA -> {
                        LeelaLevelSliderCard(
                            label = ChessStrings.leelaLevelHeading(null, selectedLanguage),
                            level = leelaLevel,
                            language = selectedLanguage,
                            sliderTag = "setup_leela_level_slider",
                            onLevelChange = onLeelaLevelChange
                        )
                        LeelaNetworkStatusCard(
                            installed = leelaNetworkInstalled,
                            download = leelaDownload,
                            language = selectedLanguage,
                            onDownload = onDownloadLeelaNetwork,
                            onCancel = onCancelLeelaDownload,
                            testTagPrefix = "setup_leela"
                        )
                    }
                    else -> {
                    Text(
                        text = "Choose difficulty",
                        color = HighContrastPalette.AccentGold,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (difficulty in AiDifficulty.entries) {
                            SelectableOptionButton(
                                label = difficulty.label,
                                isSelected = selectedDifficulty == difficulty,
                                tag = "setup_difficulty_${difficulty.label.lowercase()}",
                                onClick = { onSelectDifficulty(difficulty) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Button(
                    onClick = onStart,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HighContrastPalette.AccentGold,
                        contentColor = HighContrastPalette.Background
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 62.dp)
                        .testTag("setup_start_game")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Start game",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

@Composable
internal fun SelectableOptionButton(
    label: String,
    isSelected: Boolean,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isSelected) HighContrastPalette.AccentGold else HighContrastPalette.Border
    val containerColor = if (isSelected) HighContrastPalette.SurfaceElevated else HighContrastPalette.Surface

    // Let child Text provide the label and semantics { selected } convey selection state once.
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(if (isSelected) 3.dp else 2.dp, borderColor),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = HighContrastPalette.TextPrimary
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        modifier = modifier
            .heightIn(min = 58.dp)
            .testTag(tag)
            .semantics { selected = isSelected }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                color = if (isSelected) HighContrastPalette.AccentGold else HighContrastPalette.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f)
            )
            if (isSelected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = HighContrastPalette.AccentGold,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

// ============================================================================
// Main Board Screen & Centered End-of-Game / Puzzle Solved Dialog
// ============================================================================

@Composable
internal fun ChessBoardScreen(
    uiState: ChessUiState,
    onRequestLeaveGame: () -> Unit,
    onConfirmLeaveGame: () -> Unit,
    onCancelLeaveGame: () -> Unit,
    onBackToStart: () -> Unit,
    onSquareTap: (Square) -> Unit,
    onPromotionSelected: (PieceType) -> Unit,
    onPromotionCanceled: () -> Unit,
    onUndo: () -> Unit,
    onRepeat: () -> Unit,
    onReadMyPieces: () -> Unit,
    onPauseDemo: () -> Unit,
    onResumeDemo: () -> Unit,
    onHint: () -> Unit,
    onGameHint: () -> Unit = {},
    onPreviousPuzzle: () -> Unit = {},
    onNextPuzzle: () -> Unit,
    onSpeakMove: () -> Unit = {}
) {
    var activeListDialog by remember { mutableStateOf<BoardListDialog?>(null) }
    var pendingFocusReturn by remember { mutableStateOf<BoardListDialog?>(null) }
    val windowInfo = LocalWindowInfo.current
    val moveHistoryFocus = remember { FocusRequester() }
    val whitePiecesFocus = remember { FocusRequester() }
    val blackPiecesFocus = remember { FocusRequester() }

    val closeListDialog: () -> Unit = {
        val closing = activeListDialog
        activeListDialog = null
        if (closing != null) {
            pendingFocusReturn = closing
        }
    }

    // Restore TalkBack focus to the exact button that opened Move History / White Pieces / Black Pieces.
    LaunchedEffect(activeListDialog, pendingFocusReturn, windowInfo.isWindowFocused) {
        if (activeListDialog != null) return@LaunchedEffect
        val target = pendingFocusReturn ?: return@LaunchedEffect
        if (!windowInfo.isWindowFocused) return@LaunchedEffect
        delay(240L)
        try {
            when (target) {
                BoardListDialog.MOVE_HISTORY -> moveHistoryFocus.requestFocus()
                BoardListDialog.WHITE_PIECES -> whitePiecesFocus.requestFocus()
                BoardListDialog.BLACK_PIECES -> blackPiecesFocus.requestFocus()
            }
        } catch (_: Throwable) {
        } finally {
            pendingFocusReturn = null
        }
    }

    BackHandler {
        when {
            activeListDialog != null -> closeListDialog()
            uiState.showLeaveConfirmDialog -> onCancelLeaveGame()
            else -> onRequestLeaveGame()
        }
    }

    // Hide the whole board and surrounding layout when a game ends or a puzzle is solved.
    if (uiState.showEndDialog) {
        val isPuzzleSolved = uiState.mode is GameMode.Puzzles && uiState.puzzleSolved
        val resultText = if (isPuzzleSolved) {
            "Puzzle solved!"
        } else {
            formatEndGameDialogResult(uiState.mode, uiState.gameState.status)
        }
        val explanationText = if (isPuzzleSolved) "" else uiState.gameEndExplanation
        val actionLabel = if (isPuzzleSolved) "Next puzzle" else "Go to home"
        val actionIcon = if (isPuzzleSolved) Icons.AutoMirrored.Rounded.NavigateNext else Icons.Rounded.Home
        val onAction = if (isPuzzleSolved) onNextPuzzle else onBackToStart

        EndResultCenteredDialog(
            resultText = resultText,
            explanationText = explanationText,
            actionLabel = actionLabel,
            actionIcon = actionIcon,
            onAction = onAction
        )
        return
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = HighContrastPalette.Background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            val availableWidth = maxWidth
            val availableHeight = maxHeight
            val isWideLayout = availableWidth > availableHeight && availableWidth >= 600.dp

            if (isWideLayout) {
                val showSpeakMove = uiState.mode !is GameMode.Demo
                val boardSize = if (showSpeakMove) {
                    minOf((availableHeight - 72.dp).coerceAtLeast(240.dp), availableWidth * 0.56f)
                } else {
                    minOf(availableHeight, availableWidth * 0.56f)
                }
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1.2f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        ChessBoardGrid(
                            uiState = uiState,
                            boardSize = boardSize,
                            onSquareTap = onSquareTap
                        )
                        if (showSpeakMove) {
                            Spacer(modifier = Modifier.height(8.dp))
                            SpeakMoveButton(
                                isListening = uiState.isListeningForVoiceMove,
                                onClick = onSpeakMove,
                                modifier = Modifier.width(boardSize)
                            )
                        }
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TopModeBar(uiState = uiState, onBackToStart = onRequestLeaveGame)
                        StatusHeaderCard(uiState = uiState)
                        ModeSpecificControls(
                            uiState = uiState,
                            onPauseDemo = onPauseDemo,
                            onResumeDemo = onResumeDemo,
                            onHint = onHint,
                            onPreviousPuzzle = onPreviousPuzzle,
                            onNextPuzzle = onNextPuzzle
                        )
                        if (uiState.mode is GameMode.Demo && uiState.moveExplanationEnabled) {
                            MoveExplanationCard(
                                explanationText = uiState.currentMoveExplanation
                            )
                        }
                        ControlsGrid(
                            canUndo = uiState.canUndo,
                            showHint = uiState.mode is GameMode.VsComputer,
                            hintLabel = liveHintButtonLabel(uiState.mode, uiState.selectedLanguage),
                            showBoardLists = uiState.mode !is GameMode.Puzzles,
                            moveHistoryFocus = moveHistoryFocus,
                            whitePiecesFocus = whitePiecesFocus,
                            blackPiecesFocus = blackPiecesFocus,
                            onUndo = onUndo,
                            onRepeat = onRepeat,
                            onReadMyPieces = onReadMyPieces,
                            onHint = onGameHint,
                            onOpenMoveHistory = { activeListDialog = BoardListDialog.MOVE_HISTORY },
                            onOpenWhitePieces = { activeListDialog = BoardListDialog.WHITE_PIECES },
                            onOpenBlackPieces = { activeListDialog = BoardListDialog.BLACK_PIECES }
                        )
                    }
                }
            } else {
                val boardSize = minOf(availableWidth, 560.dp)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TopModeBar(
                        uiState = uiState,
                        onBackToStart = onRequestLeaveGame,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 560.dp)
                    )

                    StatusHeaderCard(
                        uiState = uiState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 560.dp)
                    )

                    ChessBoardGrid(
                        uiState = uiState,
                        boardSize = boardSize,
                        onSquareTap = onSquareTap
                    )

                    if (uiState.mode !is GameMode.Demo) {
                        SpeakMoveButton(
                            isListening = uiState.isListeningForVoiceMove,
                            onClick = onSpeakMove,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 560.dp)
                        )
                    }

                    ModeSpecificControls(
                        uiState = uiState,
                        onPauseDemo = onPauseDemo,
                        onResumeDemo = onResumeDemo,
                        onHint = onHint,
                        onPreviousPuzzle = onPreviousPuzzle,
                        onNextPuzzle = onNextPuzzle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 560.dp)
                    )

                    if (uiState.mode is GameMode.Demo && uiState.moveExplanationEnabled) {
                        MoveExplanationCard(
                            explanationText = uiState.currentMoveExplanation,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 560.dp)
                        )
                    }

                    ControlsGrid(
                        canUndo = uiState.canUndo,
                        showHint = uiState.mode is GameMode.VsComputer,
                        hintLabel = liveHintButtonLabel(uiState.mode, uiState.selectedLanguage),
                        showBoardLists = uiState.mode !is GameMode.Puzzles,
                        moveHistoryFocus = moveHistoryFocus,
                        whitePiecesFocus = whitePiecesFocus,
                        blackPiecesFocus = blackPiecesFocus,
                        onUndo = onUndo,
                        onRepeat = onRepeat,
                        onReadMyPieces = onReadMyPieces,
                        onHint = onGameHint,
                        onOpenMoveHistory = { activeListDialog = BoardListDialog.MOVE_HISTORY },
                        onOpenWhitePieces = { activeListDialog = BoardListDialog.WHITE_PIECES },
                        onOpenBlackPieces = { activeListDialog = BoardListDialog.BLACK_PIECES },
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 560.dp)
                    )
                }
            }
        }
    }

    val pending = uiState.pendingPromotion
    if (pending != null) {
        PromotionDialog(
            color = uiState.gameState.turn,
            targetSquare = pending.to,
            onSelect = onPromotionSelected,
            onDismiss = onPromotionCanceled
        )
    }

    when (activeListDialog) {
        BoardListDialog.MOVE_HISTORY -> MoveHistoryDialog(
            moveHistory = uiState.moveHistory,
            language = uiState.effectiveLanguage,
            onDismiss = closeListDialog
        )
        BoardListDialog.WHITE_PIECES -> BoardPiecesDialog(
            color = PieceColor.WHITE,
            gameState = uiState.gameState,
            language = uiState.effectiveLanguage,
            onDismiss = closeListDialog
        )
        BoardListDialog.BLACK_PIECES -> BoardPiecesDialog(
            color = PieceColor.BLACK,
            gameState = uiState.gameState,
            language = uiState.effectiveLanguage,
            onDismiss = closeListDialog
        )
        null -> Unit
    }

    if (uiState.showLeaveConfirmDialog) {
        LeaveGameConfirmDialog(
            onConfirmYes = onConfirmLeaveGame,
            onDismissNo = onCancelLeaveGame
        )
    }
}

@Composable
private fun LeaveGameConfirmDialog(
    onConfirmYes: () -> Unit,
    onDismissNo: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismissNo,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = HighContrastPalette.Surface,
            border = BorderStroke(2.dp, HighContrastPalette.AccentGold),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("leave_game_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Do you want to leave the game?",
                    color = HighContrastPalette.TextPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .testTag("leave_game_prompt")
                        .semantics { heading() }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismissNo,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(2.dp, HighContrastPalette.AccentCyan),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp)
                            .testTag("leave_confirm_no")
                    ) {
                        Text(
                            text = "No",
                            color = HighContrastPalette.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Button(
                        onClick = onConfirmYes,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HighContrastPalette.AccentGold,
                            contentColor = HighContrastPalette.Background
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp)
                            .testTag("leave_confirm_yes")
                    ) {
                        Text(
                            text = "Yes",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun UpdateAvailableDialog(
    updateInfo: AppUpdateInfo,
    onUpdateNow: () -> Unit,
    onDismissLater: () -> Unit
) {
    val versionLabel = if (updateInfo.versionName.startsWith("version", ignoreCase = true)) {
        updateInfo.versionName
    } else {
        "Version ${updateInfo.versionName}"
    }

    Dialog(
        onDismissRequest = onDismissLater,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false)
    ) {
        val dialogWindowInfo = LocalWindowInfo.current
        val headingFocus = remember { FocusRequester() }

        // Move TalkBack focus cleanly onto the dialog heading once the dialog window is focused.
        LaunchedEffect(updateInfo, dialogWindowInfo.isWindowFocused) {
            if (!dialogWindowInfo.isWindowFocused) return@LaunchedEffect
            delay(180L)
            try {
                headingFocus.requestFocus()
            } catch (_: Throwable) {
            }
        }

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = HighContrastPalette.Surface,
            border = BorderStroke(2.dp, HighContrastPalette.AccentGold),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("update_available_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp)
                    .semantics { isTraversalGroup = true },
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = "Update available",
                    color = HighContrastPalette.TextPrimary,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(headingFocus)
                        .focusable()
                        .testTag("update_dialog_title")
                        .semantics {
                            heading()
                            traversalIndex = 0f
                        }
                )

                Text(
                    text = versionLabel,
                    color = HighContrastPalette.AccentGold,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("update_dialog_version")
                        .semantics { traversalIndex = 1f }
                )

                val whatsNewItems = updateInfo.whatsNewItems
                if (whatsNewItems.isNotEmpty()) {
                    val cleanVersionName = updateInfo.versionName
                        .trim()
                        .removePrefix("Version")
                        .removePrefix("version")
                        .trim()
                    Text(
                        text = "What's new in Version $cleanVersionName",
                        color = HighContrastPalette.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_dialog_whats_new_heading")
                            .semantics {
                                heading()
                                traversalIndex = 2f
                            }
                    )

                    whatsNewItems.forEachIndexed { index, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("update_dialog_whats_new_item_$index")
                                .semantics(mergeDescendants = true) {
                                    traversalIndex = 3f + index
                                },
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "• ",
                                color = HighContrastPalette.AccentGold,
                                fontSize = 16.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clearAndSetSemantics {}
                            )
                            Text(
                                text = item,
                                color = HighContrastPalette.TextSecondary,
                                fontSize = 16.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                val buttonsStartIndex = if (whatsNewItems.isNotEmpty()) 3f + whatsNewItems.size else 2f

                Button(
                    onClick = onUpdateNow,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HighContrastPalette.AccentGold,
                        contentColor = HighContrastPalette.Background
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .testTag("update_dialog_now")
                        .semantics { traversalIndex = buttonsStartIndex }
                ) {
                    Text(
                        text = "Update now",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                OutlinedButton(
                    onClick = onDismissLater,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(2.dp, HighContrastPalette.AccentCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .testTag("update_dialog_later")
                        .semantics { traversalIndex = buttonsStartIndex + 1f }
                ) {
                    Text(
                        text = "Later",
                        color = HighContrastPalette.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

@Composable
private fun EndResultCenteredDialog(
    resultText: String,
    explanationText: String,
    actionLabel: String,
    actionIcon: ImageVector,
    onAction: () -> Unit
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = HighContrastPalette.Background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = HighContrastPalette.Surface,
                border = BorderStroke(3.dp, HighContrastPalette.AccentGold),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .testTag("end_result_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Text(
                        text = resultText,
                        color = HighContrastPalette.TextPrimary,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .testTag("end_result_text")
                            .semantics { heading() }
                    )

                    if (explanationText.isNotBlank()) {
                        Text(
                            text = explanationText,
                            color = HighContrastPalette.TextSecondary,
                            fontSize = 16.sp,
                            lineHeight = 23.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Start,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("end_result_explanation")
                        )
                    }

                    Button(
                        onClick = onAction,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HighContrastPalette.AccentGold,
                            contentColor = HighContrastPalette.Background
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .testTag("end_result_action_button")
                    ) {
                        Icon(
                            imageVector = actionIcon,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = actionLabel,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopModeBar(
    uiState: ChessUiState,
    onBackToStart: () -> Unit,
    modifier: Modifier = Modifier
) {
    val modeLabel = when (val mode = uiState.mode) {
        is GameMode.TwoPlayers -> "Two players"
        is GameMode.VsComputer -> {
            val levelOrRating = mode.stockfishRating?.toString() ?: mode.difficulty.label
            "Vs Computer ($levelOrRating) · ${mode.humanColor.capitalized()}"
        }
        is GameMode.Demo -> {
            val detail = ChessStrings.demoLevelsDetail(
                whiteLevel = mode.whiteLevel,
                blackLevel = mode.blackLevel,
                whiteRating = mode.whiteStockfishRating ?: mode.whiteMaiaRating,
                blackRating = mode.blackStockfishRating ?: mode.blackMaiaRating,
                lang = ChessStrings.UI_LANGUAGE
            )
            val base = mode.pattern?.barLabel ?: "Computer vs Computer · $detail"
            val side = mode.userSide.capitalized()
            when {
                uiState.isDemoRunning -> "$base · $side"
                uiState.isDemoPaused -> "$base · $side (Paused)"
                else -> "$base · $side (Stopped)"
            }
        }
        is GameMode.Puzzles -> {
            val puzzle = uiState.currentPuzzle
            "Puzzle ${uiState.puzzleIndex + 1}/${uiState.sessionPuzzles.size} · Mate in ${puzzle.mateIn}"
        }
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(
            onClick = onBackToStart,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(2.dp, HighContrastPalette.Border),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("control_menu")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = null,
                tint = HighContrastPalette.TextPrimary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Menu",
                color = HighContrastPalette.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = HighContrastPalette.Surface,
            border = BorderStroke(1.5.dp, HighContrastPalette.Border),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = modeLabel,
                color = HighContrastPalette.AccentGold,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
            )
        }
    }
}

@Composable
private fun ModeSpecificControls(
    uiState: ChessUiState,
    onPauseDemo: () -> Unit,
    onResumeDemo: () -> Unit,
    onHint: () -> Unit,
    onPreviousPuzzle: () -> Unit,
    onNextPuzzle: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (uiState.mode) {
        is GameMode.Demo -> {
            Row(
                modifier = modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (uiState.isDemoPaused) {
                    ControlActionButton(
                        label = "Resume demo",
                        icon = Icons.Rounded.PlayArrow,
                        onClick = onResumeDemo,
                        enabled = !uiState.gameState.status.isGameOver,
                        containerColor = HighContrastPalette.AccentGreen,
                        contentColor = HighContrastPalette.Background,
                        borderColor = HighContrastPalette.AccentGreen,
                        tag = "control_resume_demo",
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    ControlActionButton(
                        label = "Pause demo",
                        icon = Icons.Rounded.Pause,
                        onClick = onPauseDemo,
                        enabled = uiState.isDemoRunning,
                        containerColor = HighContrastPalette.AccentGold,
                        contentColor = HighContrastPalette.Background,
                        borderColor = HighContrastPalette.AccentGold,
                        tag = "control_pause_demo",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        is GameMode.Puzzles -> {
            Column(
                modifier = modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ControlActionButton(
                    label = "Hint",
                    icon = Icons.Rounded.Lightbulb,
                    onClick = onHint,
                    enabled = !uiState.puzzleSolved && !uiState.isComputerThinking,
                    containerColor = HighContrastPalette.SurfaceElevated,
                    contentColor = HighContrastPalette.TextPrimary,
                    borderColor = HighContrastPalette.AccentGold,
                    tag = "control_hint",
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ControlActionButton(
                        label = "Previous puzzle",
                        icon = Icons.AutoMirrored.Rounded.NavigateBefore,
                        onClick = onPreviousPuzzle,
                        enabled = uiState.canGoPreviousPuzzle,
                        containerColor = HighContrastPalette.SurfaceElevated,
                        contentColor = HighContrastPalette.TextPrimary,
                        borderColor = HighContrastPalette.AccentCyan,
                        tag = "control_previous_puzzle",
                        modifier = Modifier.weight(1f)
                    )
                    ControlActionButton(
                        label = "Next puzzle",
                        icon = Icons.AutoMirrored.Rounded.NavigateNext,
                        onClick = onNextPuzzle,
                        enabled = uiState.canGoNextPuzzle,
                        containerColor = HighContrastPalette.AccentGreen,
                        contentColor = HighContrastPalette.Background,
                        borderColor = HighContrastPalette.AccentGreen,
                        tag = "control_next_puzzle",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        else -> Unit
    }
}

/**
 * Small scrolling area displaying the latest Computer vs Computer move explanation.
 * Does not set a liveRegion so TalkBack never repeats what TTS already announces once.
 */
@Composable
private fun MoveExplanationCard(
    explanationText: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = HighContrastPalette.Surface,
        border = BorderStroke(2.dp, HighContrastPalette.AccentCyan),
        modifier = modifier
            .fillMaxWidth()
            .testTag("demo_move_explanation_box")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Move explanation",
                color = HighContrastPalette.AccentGold,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.semantics { heading() }
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp, max = 112.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = explanationText.ifBlank { "Waiting for the first move." },
                    color = HighContrastPalette.TextPrimary,
                    fontSize = 15.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("demo_move_explanation_text")
                )
            }
        }
    }
}

@Composable
private fun StatusHeaderCard(
    uiState: ChessUiState,
    modifier: Modifier = Modifier
) {
    val state = uiState.gameState
    val statusHeadline = when {
        uiState.isComputerThinking -> "Computer thinking"
        uiState.mode is GameMode.Demo && uiState.isDemoPaused -> "Paused — ${state.turn.capitalized()} to move"
        else -> when (val status = state.status) {
            is GameStatus.Active -> "${state.turn.capitalized()} to move"
            is GameStatus.Check -> "${state.turn.capitalized()} to move — CHECK"
            is GameStatus.Checkmate -> "Checkmate — ${status.winner.capitalized()} wins"
            is GameStatus.Stalemate -> "Stalemate"
            is GameStatus.DrawInsufficientMaterial,
            is GameStatus.DrawFiftyMove -> "Draw"
        }
    }
    val borderColor = when {
        state.status is GameStatus.Check || state.status is GameStatus.Checkmate -> HighContrastPalette.AccentDanger
        state.status.isGameOver -> HighContrastPalette.AccentCyan
        else -> HighContrastPalette.Border
    }

    Surface(
        modifier = modifier
            .testTag("status_header_card")
            .semantics(mergeDescendants = true) { heading() },
        shape = RoundedCornerShape(16.dp),
        color = HighContrastPalette.Surface,
        border = BorderStroke(2.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val isWhiteTurn = state.turn == PieceColor.WHITE
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(
                        if (isWhiteTurn) HighContrastPalette.WhiteDiscFill
                        else HighContrastPalette.BlackDiscFill
                    )
                    .border(
                        width = 2.dp,
                        color = if (isWhiteTurn) HighContrastPalette.WhiteDiscStroke
                        else HighContrastPalette.BlackDiscStroke,
                        shape = CircleShape
                    )
                    .clearAndSetSemantics {}
            )
            Text(
                text = statusHeadline,
                color = HighContrastPalette.TextPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal fun shouldFlipBoard(mode: GameMode): Boolean =
    mode is GameMode.VsComputer && mode.humanColor == PieceColor.BLACK

internal fun boardDisplayRanks(flipped: Boolean): List<Int> =
    if (flipped) (0..7).toList() else (7 downTo 0).toList()

internal fun boardDisplayFiles(flipped: Boolean): List<Int> =
    if (flipped) (7 downTo 0).toList() else (0..7).toList()

@Composable
internal fun ChessBoardGrid(
    uiState: ChessUiState,
    boardSize: Dp,
    onSquareTap: (Square) -> Unit,
    languageOverride: AppLanguage? = null
) {
    val state = uiState.gameState
    val legalTargets = remember(uiState.legalMovesForSelection) { uiState.legalTargets }
    val checkedKingSq = uiState.checkedKingSquare
    val lastMove = state.lastMove
    val flipped = shouldFlipBoard(uiState.mode)
    val effectiveLang = languageOverride ?: uiState.effectiveLanguage
    val displayRanks = remember(flipped) { boardDisplayRanks(flipped) }
    val displayFiles = remember(flipped) { boardDisplayFiles(flipped) }
    val coordLabelWidth = 14.dp
    val innerBoardSize = (boardSize - coordLabelWidth - 6.dp).coerceAtLeast(240.dp)

    Surface(
        modifier = Modifier
            .width(boardSize)
            .testTag("chess_board"),
        shape = RoundedCornerShape(14.dp),
        color = HighContrastPalette.Surface,
        border = BorderStroke(2.dp, HighContrastPalette.Border)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp)
                .semantics { isTraversalGroup = true }
        ) {
            // Visual row/column orientation flips 180 degrees for Black in Play vs Computer only.
            // TalkBack traversalIndex stays computed strictly from each square's own rank and file
            // (rank 8 first down to rank 1 last, file a first to file h last).
            for (rank in displayRanks) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${rank + 1}",
                        color = HighContrastPalette.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .width(coordLabelWidth)
                            .clearAndSetSemantics {}
                    )

                    Row(
                        modifier = Modifier
                            .width(innerBoardSize)
                            .height(innerBoardSize / 8f)
                    ) {
                        for (file in displayFiles) {
                            val square = Square(rank, file)
                            val piece = state.pieceAt(square)
                            val isSelected = uiState.selectedSquare == square
                            val targetMoves = legalTargets[square]
                            val isLegalTarget = targetMoves != null
                            val isCaptureTarget = targetMoves?.any { it.isCapture } == true
                            val isLastMove = lastMove != null && (lastMove.from == square || lastMove.to == square)
                            val isKingInCheck = checkedKingSq == square
                            val swipeIndex = ((7 - rank) * 8 + file).toFloat()

                            ChessSquareCell(
                                square = square,
                                piece = piece,
                                isSelected = isSelected,
                                isLegalTarget = isLegalTarget,
                                isCaptureTarget = isCaptureTarget,
                                isLastMove = isLastMove,
                                isKingInCheck = isKingInCheck,
                                targetMoves = targetMoves,
                                language = effectiveLang,
                                traversalOrder = swipeIndex,
                                onTap = { onSquareTap(square) },
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp)
                    .clearAndSetSemantics {},
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(modifier = Modifier.width(coordLabelWidth))
                Row(modifier = Modifier.width(innerBoardSize)) {
                    for (file in displayFiles) {
                        Text(
                            text = ('a'.code + file).toChar().toString(),
                            color = HighContrastPalette.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChessSquareCell(
    square: Square,
    piece: Piece?,
    isSelected: Boolean,
    isLegalTarget: Boolean,
    isCaptureTarget: Boolean,
    isLastMove: Boolean,
    isKingInCheck: Boolean,
    targetMoves: List<ChessMove>?,
    language: AppLanguage,
    traversalOrder: Float,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val description = remember(
        square, piece, isSelected, isLegalTarget, isCaptureTarget, isLastMove, isKingInCheck, targetMoves, language
    ) {
        buildSquareContentDescription(
            square = square,
            piece = piece,
            isSelected = isSelected,
            isLegalTarget = isLegalTarget,
            isCaptureTarget = isCaptureTarget,
            isLastMove = isLastMove,
            isKingInCheck = isKingInCheck,
            targetMoves = targetMoves,
            language = language
        )
    }

    val baseColor = if (square.isLightSquare) HighContrastPalette.LightSquare else HighContrastPalette.DarkSquare
    val overlayColor = when {
        isKingInCheck -> HighContrastPalette.CheckFill
        isSelected -> HighContrastPalette.SelectedFill
        isCaptureTarget -> HighContrastPalette.CaptureFill
        isLastMove -> HighContrastPalette.LastMoveFill
        else -> Color.Transparent
    }
    val borderColor = when {
        isKingInCheck -> HighContrastPalette.CheckBorder
        isSelected -> HighContrastPalette.SelectedBorder
        isCaptureTarget -> HighContrastPalette.CaptureBorder
        isLegalTarget -> HighContrastPalette.LegalMoveBorder
        isLastMove -> HighContrastPalette.LastMoveBorder
        else -> Color.Transparent
    }
    val borderWidth = when {
        isKingInCheck || isSelected || isCaptureTarget -> 3.dp
        isLegalTarget || isLastMove -> 2.dp
        else -> 0.dp
    }

    Box(
        modifier = modifier
            .background(baseColor)
            .background(overlayColor)
            .then(if (borderWidth > 0.dp) Modifier.border(borderWidth, borderColor) else Modifier)
            .testTag("square_${square.toAlgebraic()}")
            .clickable(role = Role.Button, onClick = onTap)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                traversalIndex = traversalOrder
            },
        contentAlignment = Alignment.Center
    ) {
        if (piece != null) {
            PieceDisc(
                piece = piece,
                isCaptureHighlighted = isCaptureTarget,
                modifier = Modifier
                    .fillMaxSize(0.84f)
                    .clearAndSetSemantics {}
            )
        } else if (isLegalTarget) {
            Box(
                modifier = Modifier
                    .fillMaxSize(0.36f)
                    .clip(CircleShape)
                    .background(HighContrastPalette.LegalMoveDot)
                    .border(2.dp, HighContrastPalette.Background, CircleShape)
                    .clearAndSetSemantics {}
            )
        }
    }
}

@Composable
internal fun PieceDisc(
    piece: Piece,
    isCaptureHighlighted: Boolean,
    modifier: Modifier = Modifier
) {
    val isWhite = piece.color == PieceColor.WHITE
    val discFill = if (isWhite) HighContrastPalette.WhiteDiscFill else HighContrastPalette.BlackDiscFill
    val discStroke = when {
        isCaptureHighlighted -> HighContrastPalette.CaptureBorder
        isWhite -> HighContrastPalette.WhiteDiscStroke
        else -> HighContrastPalette.BlackDiscStroke
    }
    val glyphColor = if (isWhite) HighContrastPalette.WhiteGlyphColor else HighContrastPalette.BlackGlyphColor

    BoxWithConstraints(
        modifier = modifier
            .clip(CircleShape)
            .background(discFill)
            .border(width = 2.dp, color = discStroke, shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val glyphSizeSp = ((maxWidth.value * 0.68f) / fontScale).coerceIn(14f, 48f).sp
        Text(
            text = piece.type.glyph,
            color = glyphColor,
            fontSize = glyphSizeSp,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

internal enum class BoardListDialog {
    MOVE_HISTORY,
    WHITE_PIECES,
    BLACK_PIECES
}

/**
 * Returns the exact live-game suggestion button label:
 * - Play vs Computer ALWAYS uses "Show Suggestion" in English (even when Hindi is selected).
 * - Other modes keep their existing Hint label untouched.
 */
internal fun liveHintButtonLabel(mode: GameMode, selectedLanguage: AppLanguage): String = when (mode) {
    is GameMode.VsComputer -> "Show Suggestion"
    else -> if (selectedLanguage == AppLanguage.HINDI) "हिंट" else "Hint"
}

@Composable
internal fun ControlsGrid(
    canUndo: Boolean,
    showHint: Boolean,
    hintLabel: String,
    showBoardLists: Boolean,
    moveHistoryFocus: FocusRequester,
    whitePiecesFocus: FocusRequester,
    blackPiecesFocus: FocusRequester,
    onUndo: () -> Unit,
    onRepeat: () -> Unit,
    onReadMyPieces: () -> Unit,
    onHint: () -> Unit,
    onOpenMoveHistory: () -> Unit,
    onOpenWhitePieces: () -> Unit,
    onOpenBlackPieces: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (showHint) {
            ControlActionButton(
                label = hintLabel,
                icon = Icons.Rounded.Lightbulb,
                onClick = onHint,
                containerColor = HighContrastPalette.SurfaceElevated,
                contentColor = HighContrastPalette.TextPrimary,
                borderColor = HighContrastPalette.AccentGold,
                tag = "control_live_hint",
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (showBoardLists) {
            ControlActionButton(
                label = "Move History",
                icon = Icons.Rounded.History,
                onClick = onOpenMoveHistory,
                containerColor = HighContrastPalette.SurfaceElevated,
                contentColor = HighContrastPalette.TextPrimary,
                borderColor = HighContrastPalette.AccentCyan,
                tag = "control_move_history",
                focusRequester = moveHistoryFocus,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PieceListControlButton(
                    label = "White Pieces",
                    pieceColor = PieceColor.WHITE,
                    onClick = onOpenWhitePieces,
                    borderColor = HighContrastPalette.AccentGold,
                    tag = "control_white_pieces",
                    focusRequester = whitePiecesFocus,
                    modifier = Modifier.weight(1f)
                )
                PieceListControlButton(
                    label = "Black Pieces",
                    pieceColor = PieceColor.BLACK,
                    onClick = onOpenBlackPieces,
                    borderColor = HighContrastPalette.AccentCyan,
                    tag = "control_black_pieces",
                    focusRequester = blackPiecesFocus,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        ControlActionButton(
            label = "Undo",
            icon = Icons.AutoMirrored.Rounded.Undo,
            onClick = onUndo,
            enabled = canUndo,
            containerColor = HighContrastPalette.SurfaceElevated,
            contentColor = HighContrastPalette.TextPrimary,
            borderColor = if (canUndo) HighContrastPalette.AccentCyan else HighContrastPalette.Border,
            tag = "control_undo",
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ControlActionButton(
                label = "Repeat last announcement",
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                onClick = onRepeat,
                containerColor = HighContrastPalette.SurfaceElevated,
                contentColor = HighContrastPalette.TextPrimary,
                borderColor = HighContrastPalette.AccentCyan,
                tag = "control_repeat_announcement",
                modifier = Modifier.weight(1f)
            )
            ControlActionButton(
                label = "Announce pieces",
                icon = Icons.Rounded.RecordVoiceOver,
                onClick = onReadMyPieces,
                containerColor = HighContrastPalette.AccentGold,
                contentColor = HighContrastPalette.Background,
                borderColor = HighContrastPalette.AccentGold,
                tag = "control_read_my_pieces",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
internal fun SpeakMoveButton(
    isListening: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ControlActionButton(
        label = if (isListening) "Listening" else "Speak your move",
        icon = Icons.Rounded.Mic,
        onClick = onClick,
        enabled = !isListening,
        containerColor = if (isListening) HighContrastPalette.Surface else HighContrastPalette.AccentCyan,
        contentColor = if (isListening) Color(0xFF7B879D) else HighContrastPalette.Background,
        borderColor = HighContrastPalette.AccentCyan,
        tag = "control_speak_move",
        modifier = modifier
    )
}

@Composable
private fun ControlActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    tag: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    focusRequester: FocusRequester? = null
) {
    val focusModifier = if (focusRequester != null) {
        Modifier
            .focusRequester(focusRequester)
            .focusable()
    } else {
        Modifier
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(2.dp, if (enabled) borderColor else HighContrastPalette.Border),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = HighContrastPalette.Surface,
            disabledContentColor = Color(0xFF7B879D)
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        modifier = modifier
            .then(focusModifier)
            .heightIn(min = 56.dp)
            .testTag(tag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 18.sp,
            textAlign = TextAlign.Start
        )
    }
}

@Composable
private fun PieceListControlButton(
    label: String,
    pieceColor: PieceColor,
    onClick: () -> Unit,
    borderColor: Color,
    tag: String,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(2.dp, borderColor),
        colors = ButtonDefaults.buttonColors(
            containerColor = HighContrastPalette.SurfaceElevated,
            contentColor = HighContrastPalette.TextPrimary
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        modifier = modifier
            .focusRequester(focusRequester)
            .focusable()
            .heightIn(min = 56.dp)
            .testTag(tag)
    ) {
        PieceDisc(
            piece = Piece(pieceColor, PieceType.KING),
            isCaptureHighlighted = false,
            modifier = Modifier
                .size(24.dp)
                .clearAndSetSemantics {}
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 18.sp,
            textAlign = TextAlign.Start
        )
    }
}

@Composable
internal fun MoveHistoryDialog(
    moveHistory: List<ChessMove>,
    language: AppLanguage,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true)
    ) {
        BackHandler(onBack = onDismiss)
        val dialogWindowInfo = LocalWindowInfo.current
        val headingFocus = remember { FocusRequester() }

        LaunchedEffect(dialogWindowInfo.isWindowFocused) {
            if (!dialogWindowInfo.isWindowFocused) return@LaunchedEffect
            delay(180L)
            try {
                headingFocus.requestFocus()
            } catch (_: Throwable) {
            }
        }

        val lastMoveHeading = if (language == AppLanguage.HINDI) "आखिरी चाल" else "Last move"
        val allMovesHeading = if (language == AppLanguage.HINDI) "सभी चालें" else "All moves"

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = HighContrastPalette.Surface,
            border = BorderStroke(2.dp, HighContrastPalette.AccentGold),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .testTag("move_history_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .semantics { isTraversalGroup = true },
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Move History",
                    color = HighContrastPalette.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(headingFocus)
                        .focusable()
                        .testTag("move_history_title")
                        .semantics {
                            heading()
                            traversalIndex = 0f
                        }
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (moveHistory.isEmpty()) {
                        Text(
                            text = ChessStrings.noMovesYet(language),
                            color = HighContrastPalette.TextSecondary,
                            fontSize = 17.sp,
                            lineHeight = 23.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                                .testTag("move_history_empty")
                                .semantics { traversalIndex = 1f }
                        )
                    } else {
                        val lastMove = moveHistory.last()
                        val lastSideLabel = ChessStrings.colorName(lastMove.piece.color, language)
                            .replaceFirstChar { it.uppercase() }
                        val lastEntryText = if (language == AppLanguage.HINDI) {
                            "${moveHistory.size}. $lastSideLabel। ${ChessStrings.formatMoveHistoryEntry(lastMove, language)}"
                        } else {
                            "${moveHistory.size}. $lastSideLabel. ${ChessStrings.formatMoveHistoryEntry(lastMove, language)}"
                        }

                        Text(
                            text = lastMoveHeading,
                            color = HighContrastPalette.AccentGold,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("move_history_last_heading")
                                .semantics {
                                    heading()
                                    traversalIndex = 1f
                                }
                        )

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = HighContrastPalette.SurfaceElevated,
                            border = BorderStroke(2.dp, HighContrastPalette.AccentGold),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("move_history_last_move")
                                .semantics(mergeDescendants = true) { traversalIndex = 2f }
                        ) {
                            Text(
                                text = lastEntryText,
                                color = HighContrastPalette.TextPrimary,
                                fontSize = 17.sp,
                                lineHeight = 23.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            )
                        }

                        val earlierMoveCount = moveHistory.size - 1
                        if (earlierMoveCount > 0) {
                            Text(
                                text = allMovesHeading,
                                color = HighContrastPalette.AccentCyan,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp)
                                    .testTag("move_history_all_heading")
                                    .semantics {
                                        heading()
                                        traversalIndex = 3f
                                    }
                            )

                            for (index in (moveHistory.size - 2) downTo 0) {
                                val move = moveHistory[index]
                                val displayOrder = (moveHistory.size - 2) - index
                                val sideLabel = ChessStrings.colorName(move.piece.color, language)
                                    .replaceFirstChar { it.uppercase() }
                                val entryText = if (language == AppLanguage.HINDI) {
                                    "${index + 1}. $sideLabel। ${ChessStrings.formatMoveHistoryEntry(move, language)}"
                                } else {
                                    "${index + 1}. $sideLabel. ${ChessStrings.formatMoveHistoryEntry(move, language)}"
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = HighContrastPalette.Background,
                                    border = BorderStroke(1.5.dp, HighContrastPalette.Border),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("move_history_item_$index")
                                        .semantics(mergeDescendants = true) {
                                            traversalIndex = 4f + displayOrder
                                        }
                                ) {
                                    Text(
                                        text = entryText,
                                        color = HighContrastPalette.TextPrimary,
                                        fontSize = 16.sp,
                                        lineHeight = 22.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 11.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                val closeIndex = when {
                    moveHistory.isEmpty() -> 2f
                    moveHistory.size == 1 -> 3f
                    else -> 4f + (moveHistory.size - 1)
                }
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(2.dp, HighContrastPalette.AccentCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("move_history_close")
                        .semantics { traversalIndex = closeIndex }
                ) {
                    Text(
                        text = "Close",
                        color = HighContrastPalette.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

@Composable
internal fun BoardPiecesDialog(
    color: PieceColor,
    gameState: ChessState,
    language: AppLanguage,
    onDismiss: () -> Unit
) {
    val title = if (color == PieceColor.WHITE) "White Pieces" else "Black Pieces"
    val entries = remember(gameState, color) {
        ChessStrings.listPiecesOnBoard(gameState, color)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true)
    ) {
        BackHandler(onBack = onDismiss)
        val dialogWindowInfo = LocalWindowInfo.current
        val headingFocus = remember { FocusRequester() }

        LaunchedEffect(color, dialogWindowInfo.isWindowFocused) {
            if (!dialogWindowInfo.isWindowFocused) return@LaunchedEffect
            delay(180L)
            try {
                headingFocus.requestFocus()
            } catch (_: Throwable) {
            }
        }

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = HighContrastPalette.Surface,
            border = BorderStroke(
                2.dp,
                if (color == PieceColor.WHITE) HighContrastPalette.AccentGold else HighContrastPalette.AccentCyan
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .testTag(if (color == PieceColor.WHITE) "white_pieces_dialog" else "black_pieces_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .semantics { isTraversalGroup = true },
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = title,
                    color = HighContrastPalette.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(headingFocus)
                        .focusable()
                        .testTag("piece_list_title")
                        .semantics {
                            heading()
                            traversalIndex = 0f
                        }
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    entries.forEachIndexed { index, (piece, square) ->
                        val itemText = ChessStrings.formatPieceListEntry(piece, square, language)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = HighContrastPalette.SurfaceElevated,
                            border = BorderStroke(1.5.dp, HighContrastPalette.Border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("piece_list_item_$index")
                                .semantics(mergeDescendants = true) {
                                    traversalIndex = 1f + index
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                PieceDisc(
                                    piece = piece,
                                    isCaptureHighlighted = false,
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clearAndSetSemantics {}
                                )
                                Text(
                                    text = itemText,
                                    color = HighContrastPalette.TextPrimary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(2.dp, HighContrastPalette.AccentCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("piece_list_close")
                        .semantics { traversalIndex = 1f + entries.size }
                ) {
                    Text(
                        text = "Close",
                        color = HighContrastPalette.TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

@Composable
internal fun PromotionDialog(
    color: PieceColor,
    targetSquare: Square,
    onSelect: (PieceType) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true)
    ) {
        BackHandler(onBack = onDismiss)
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = HighContrastPalette.Surface,
            border = BorderStroke(2.dp, HighContrastPalette.AccentGold),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("promotion_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Promote pawn on ${targetSquare.toSpoken()}",
                    color = HighContrastPalette.TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.semantics { heading() }
                )

                for (type in ChessEngine.PROMOTION_CHOICES) {
                    val label = type.label.replaceFirstChar { it.uppercase() }
                    Button(
                        onClick = { onSelect(type) },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(2.dp, HighContrastPalette.AccentCyan),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HighContrastPalette.SurfaceElevated,
                            contentColor = HighContrastPalette.TextPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("promote_${type.label}")
                    ) {
                        PieceDisc(
                            piece = Piece(color, type),
                            isCaptureHighlighted = false,
                            modifier = Modifier
                                .size(34.dp)
                                .clearAndSetSemantics {}
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = label,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(2.dp, HighContrastPalette.Border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("promote_cancel")
                ) {
                    Text(
                        text = "Cancel",
                        color = HighContrastPalette.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/** Formats the clear centered end-of-game dialog text per mode and game outcome. */
internal fun formatEndGameDialogResult(mode: GameMode, status: GameStatus): String = when (status) {
    is GameStatus.Checkmate -> when (mode) {
        is GameMode.VsComputer -> if (status.winner == mode.humanColor) {
            "Checkmate! You win!"
        } else {
            "Checkmate! Computer wins"
        }
        else -> "Checkmate! ${status.winner.capitalized()} wins"
    }
    is GameStatus.Stalemate -> "Stalemate"
    is GameStatus.DrawInsufficientMaterial,
    is GameStatus.DrawFiftyMove -> "Draw"
    else -> ""
}

/**
 * Builds TalkBack square description like:
 * "e 4, white knight, selected, legal move target, last move"
 */
internal fun buildSquareContentDescription(
    square: Square,
    piece: Piece?,
    isSelected: Boolean,
    isLegalTarget: Boolean,
    isCaptureTarget: Boolean,
    isLastMove: Boolean,
    isKingInCheck: Boolean,
    targetMoves: List<ChessMove>?,
    language: AppLanguage = AppLanguage.ENGLISH_US
): String {
    if (language == AppLanguage.HINDI) {
        val parts = mutableListOf<String>()
        parts.add(ChessStrings.squareSpoken(square, AppLanguage.HINDI))
        parts.add(if (piece != null) ChessStrings.pieceName(piece, AppLanguage.HINDI) else "खाली")
        if (isSelected) {
            parts.add(if (piece != null && ChessStrings.isFeminineHindi(piece.type)) "चुनी हुई" else "चुना हुआ")
        }
        if (isLegalTarget) {
            parts.add("वैध चाल")
            if (isCaptureTarget) parts.add("मारें")
            if (targetMoves?.any { it.isEnPassant } == true) parts.add("एन पासां")
            if (targetMoves?.any { it.isCastleKingSide } == true) parts.add("राजा की तरफ़ कैसलिंग")
            if (targetMoves?.any { it.isCastleQueenSide } == true) parts.add("रानी की तरफ़ कैसलिंग")
            if (targetMoves?.any { it.promotion != null } == true) parts.add("प्रमोशन")
        }
        if (isLastMove) parts.add("पिछली चाल")
        if (isKingInCheck) parts.add("शह में")
        return parts.joinToString(", ")
    }

    val parts = mutableListOf<String>()
    parts.add(square.toSpoken())
    parts.add(piece?.spokenName() ?: "empty")
    if (isSelected) parts.add("selected")
    if (isLegalTarget) {
        parts.add("legal move target")
        if (isCaptureTarget) parts.add("capture")
        if (targetMoves?.any { it.isEnPassant } == true) parts.add("en passant")
        if (targetMoves?.any { it.isCastleKingSide } == true) parts.add("castle kingside")
        if (targetMoves?.any { it.isCastleQueenSide } == true) parts.add("castle queenside")
        if (targetMoves?.any { it.promotion != null } == true) parts.add("promotion")
    }
    if (isLastMove) parts.add("last move")
    if (isKingInCheck) parts.add("in check")
    return parts.joinToString(", ")
}
