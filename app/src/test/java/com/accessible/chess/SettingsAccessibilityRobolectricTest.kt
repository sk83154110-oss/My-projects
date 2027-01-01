package com.accessible.chess

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SettingsAccessibilityRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun settingsStoragePersistsSpeechRateAndMigratesLegacyMoveSwitchesCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("accessible_chess_settings", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val fresh = SettingsStorage(context)
        // Fresh install defaults
        assertEquals(1.0f, fresh.loadSpeechRate(), 0.0001f)
        assertTrue(fresh.loadMoveAndExplanationEnabled())
        assertTrue(fresh.loadTurnAnnouncementEnabled())

        // Migration 1: existing install with BOTH legacy switches OFF -> merged is OFF; Turn stays untouched.
        prefs.edit().clear()
            .putBoolean("move_announcement_enabled", false)
            .putBoolean("move_explanation_detail_enabled", false)
            .putBoolean("turn_announcement_enabled", false)
            .commit()
        assertFalse(SettingsStorage(context).loadMoveAndExplanationEnabled())
        assertFalse(SettingsStorage(context).loadTurnAnnouncementEnabled())

        // Migration 2: existing install with ONLY move announcement ON -> merged is ON.
        prefs.edit().clear()
            .putBoolean("move_announcement_enabled", true)
            .putBoolean("move_explanation_detail_enabled", false)
            .putBoolean("turn_announcement_enabled", true)
            .commit()
        assertTrue(SettingsStorage(context).loadMoveAndExplanationEnabled())
        assertTrue(SettingsStorage(context).loadTurnAnnouncementEnabled())

        // Migration 3: existing install with ONLY explanation detail ON -> merged is ON.
        prefs.edit().clear()
            .putBoolean("move_announcement_enabled", false)
            .putBoolean("move_explanation_detail_enabled", true)
            .putBoolean("turn_announcement_enabled", false)
            .commit()
        assertTrue(SettingsStorage(context).loadMoveAndExplanationEnabled())
        assertFalse(SettingsStorage(context).loadTurnAnnouncementEnabled())

        // Saving new merged switch persists across restart and overrides legacy keys.
        val storage = SettingsStorage(context)
        storage.saveSpeechRate(1.6f)
        storage.saveMoveAndExplanationEnabled(false)
        storage.saveTurnAnnouncementEnabled(true)

        val reloaded = SettingsStorage(context)
        assertEquals(1.6f, reloaded.loadSpeechRate(), 0.0001f)
        assertFalse(reloaded.loadMoveAndExplanationEnabled())
        assertTrue(reloaded.loadTurnAnnouncementEnabled())
    }

    @Test
    fun settingsStoragePersistsListeningAndRecognisedMoveSwitches() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("accessible_chess_settings", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val fresh = SettingsStorage(context)
        assertTrue(fresh.loadListeningAnnouncementEnabled())
        assertTrue(fresh.loadRecognisedMoveAnnouncementEnabled())
        assertTrue(fresh.loadSoundEnabledStates()[SoundEvent.LISTENING_START] == true)
        assertTrue(fresh.loadSoundEnabledStates()[SoundEvent.LISTENING_SUCCESS] == true)
        assertTrue(fresh.loadSoundEnabledStates()[SoundEvent.LISTENING_ERROR] == true)

        fresh.saveListeningAnnouncementEnabled(false)
        fresh.saveRecognisedMoveAnnouncementEnabled(false)
        fresh.saveSoundEnabled(SoundEvent.LISTENING_START, false)
        fresh.saveSoundChoice(SoundEvent.LISTENING_ERROR, SoundChoice.BuiltIn(3))

        val reloaded = SettingsStorage(context)
        assertFalse(reloaded.loadListeningAnnouncementEnabled())
        assertFalse(reloaded.loadRecognisedMoveAnnouncementEnabled())
        assertFalse(reloaded.loadSoundEnabledStates()[SoundEvent.LISTENING_START] ?: true)
        assertEquals(SoundChoice.BuiltIn(3), reloaded.loadSoundChoices()[SoundEvent.LISTENING_ERROR])
    }

    @Test
    fun settingsScreenHasVoiceSpeechRatePlaySampleSwipeOrderAndTwoMergedSwitches() {
        var speechRate by mutableFloatStateOf(1.0f)
        var moveExplanation by mutableStateOf(true)
        var moveAndExplanation by mutableStateOf(true)
        var turnAnnouncement by mutableStateOf(true)
        var listeningAnnouncement by mutableStateOf(true)
        var recognisedMoveAnnouncement by mutableStateOf(true)
        var samplePlayedAtRate: Float? = null
        var onAnnouncementScreen by mutableStateOf(false)
        var onTtsScreen by mutableStateOf(false)
        var focusAnnouncementButton by mutableStateOf(false)

        composeRule.setContent {
            when {
                onTtsScreen -> TtsAndLanguageSettingsScreen(
                    selectedLanguage = AppLanguage.ENGLISH_US,
                    selectedEnginePackage = "pkg.tts",
                    availableEngines = listOf(TtsEngineOption("pkg.tts", "Google TTS")),
                    selectedVoiceName = "en-us-1",
                    availableVoices = listOf(TtsVoiceOption("en-us-1", "English US · Voice 1", "en-US", false)),
                    speechRate = speechRate,
                    onSelectLanguage = {},
                    onSelectEngine = {},
                    onSelectVoice = {},
                    onSpeechRateChange = { speechRate = it },
                    onPlaySample = { samplePlayedAtRate = speechRate },
                    onBack = { onTtsScreen = false }
                )
                onAnnouncementScreen -> AnnouncementSettingsScreen(
                    moveExplanationEnabled = moveExplanation,
                    moveAndExplanationEnabled = moveAndExplanation,
                    turnAnnouncementEnabled = turnAnnouncement,
                    listeningAnnouncementEnabled = listeningAnnouncement,
                    recognisedMoveAnnouncementEnabled = recognisedMoveAnnouncement,
                    onToggleMoveExplanation = { moveExplanation = it },
                    onToggleMoveAndExplanation = { moveAndExplanation = it },
                    onToggleTurnAnnouncement = { turnAnnouncement = it },
                    onToggleListeningAnnouncement = { listeningAnnouncement = it },
                    onToggleRecognisedMoveAnnouncement = { recognisedMoveAnnouncement = it },
                    onBack = {
                        onAnnouncementScreen = false
                        focusAnnouncementButton = true
                    }
                )
                else -> SettingsScreen(
                    focusAnnouncementSettings = focusAnnouncementButton,
                    onAnnouncementFocusHandled = { focusAnnouncementButton = false },
                    onOpenAnnouncementSettings = { onAnnouncementScreen = true },
                    onOpenSoundSettings = {},
                    onOpenTtsAndLanguageSettings = { onTtsScreen = true },
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        // 0. SettingsScreen shows Announcements -> Sounds -> TTS and language -> Chess engine,
        //    and none of the announcement/TTS controls or Stockfish licence line remain directly on SettingsScreen.
        val settingsStops = collectFocusStops(composeRule.onRoot().fetchSemanticsNode())
        val annHeadingIdx = settingsStops.indexOf("Announcements")
        val annBtnIdx = settingsStops.indexOf("settings_announcement_settings")
        val soundsHeadingIdx = settingsStops.indexOf("Sounds")
        val soundBtnIdx = settingsStops.indexOf("settings_sound_settings")
        val ttsBtnIdx = settingsStops.indexOf("settings_tts_language_settings")
        val engineBtnIdx = settingsStops.indexOf("settings_engine_settings")
        assertTrue("Expected Announcements -> Sounds -> TTS and language -> Engine on SettingsScreen: $settingsStops",
            annHeadingIdx >= 0 && annBtnIdx == annHeadingIdx + 1 &&
                soundsHeadingIdx > annBtnIdx && soundBtnIdx > soundsHeadingIdx &&
                ttsBtnIdx > soundBtnIdx && engineBtnIdx > ttsBtnIdx)
        composeRule.onNodeWithTag("settings_language_dropdown").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_voice_dropdown").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_speech_rate_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_play_sample").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_move_explanation_switch").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_stockfish_licence").assertDoesNotExist()

        // Open TTS and language settings page and verify ordered controls + speech rate + play sample.
        composeRule.onNodeWithTag("settings_tts_language_settings").performScrollTo().performClick()
        composeRule.waitForIdle()

        val ttsStops = collectFocusStops(composeRule.onRoot().fetchSemanticsNode())
        val langIdx = ttsStops.indexOf("settings_language_dropdown")
        val engineIdx = ttsStops.indexOf("settings_engine_dropdown")
        val voiceIdx = ttsStops.indexOf("settings_voice_dropdown")
        val sliderIdx = ttsStops.indexOf("settings_speech_rate_slider")
        val sampleIdx = ttsStops.indexOf("settings_play_sample")
        assertTrue(
            "Expected ordered focus stops on TtsAndLanguageSettingsScreen: $ttsStops",
            langIdx >= 0 && engineIdx > langIdx && voiceIdx > engineIdx &&
                sliderIdx == voiceIdx + 1 && sampleIdx == sliderIdx + 1
        )

        // Verify Speech rate slider semantics at default 1.0 and after adjusting to 1.4.
        val sliderNode = composeRule.onNodeWithTag("settings_speech_rate_slider")
        sliderNode.assertContentDescriptionEquals("Speech rate")
        assertEquals(
            "1.0, normal speed",
            sliderNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)
        )

        sliderNode.performSemanticsAction(SemanticsActions.SetProgress) { action -> action(1.4f) }
        composeRule.waitForIdle()
        assertEquals(1.4f, speechRate, 0.0001f)
        assertEquals(
            "1.4",
            sliderNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)
        )

        composeRule.onNodeWithTag("settings_play_sample").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1.4f, samplePlayedAtRate ?: -1f, 0.0001f)

        composeRule.onNodeWithTag("tts_language_settings_back").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Open Announcement settings page and confirm none of the TTS/language items appear twice.
        composeRule.onNodeWithTag("settings_announcement_settings").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_language_dropdown").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_engine_dropdown").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_voice_dropdown").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_speech_rate_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_play_sample").assertDoesNotExist()

        // 1. Move delay and old split switches are completely removed.
        composeRule.onNodeWithTag("settings_move_delay_dropdown").assertDoesNotExist()
        composeRule.onNodeWithText("Move delay").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_move_announcement_switch").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_move_explanation_detail_switch").assertDoesNotExist()
        composeRule.onNodeWithText("Move announcement").assertDoesNotExist()
        composeRule.onNodeWithText("Move explanation detail").assertDoesNotExist()

        // 2. Verify TalkBack traversal order on AnnouncementSettingsScreen:
        //    Move explanation -> Detail -> Turn -> Listening -> Recognised move
        val focusableTags = collectFocusStops(composeRule.onRoot().fetchSemanticsNode())
        val moveExpIdx = focusableTags.indexOf("settings_move_explanation_switch")
        val detailIdx = focusableTags.indexOf("settings_move_and_explanation_switch")
        val turnIdx = focusableTags.indexOf("settings_turn_announcement_switch")
        val listenSwitchIdx = focusableTags.indexOf("settings_listening_announcement_switch")
        val recogSwitchIdx = focusableTags.indexOf("settings_recognised_move_announcement_switch")
        assertTrue(
            "Expected ordered switch focus stops on AnnouncementSettingsScreen: $focusableTags",
            moveExpIdx >= 0 && detailIdx == moveExpIdx + 1 &&
                turnIdx == detailIdx + 1 && listenSwitchIdx == turnIdx + 1 && recogSwitchIdx == listenSwitchIdx + 1
        )

        // 4. Verify the switches below Move explanation: Detail, Turn, Listening, Recognised move.
        val mergedSwitch = composeRule.onNodeWithTag("settings_move_and_explanation_switch")
        val turnSwitch = composeRule.onNodeWithTag("settings_turn_announcement_switch")
        val listeningSwitch = composeRule.onNodeWithTag("settings_listening_announcement_switch")
        val recognisedSwitch = composeRule.onNodeWithTag("settings_recognised_move_announcement_switch")

        mergedSwitch.performScrollTo().assertIsOn()
        turnSwitch.performScrollTo().assertIsOn()
        listeningSwitch.performScrollTo().assertIsOn()
        recognisedSwitch.performScrollTo().assertIsOn()
        assertEquals(Role.Switch, mergedSwitch.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        assertEquals(Role.Switch, turnSwitch.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        assertEquals(Role.Switch, listeningSwitch.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        assertEquals(Role.Switch, recognisedSwitch.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        assertTrue(
            mergedSwitch.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)
                ?.any { it.text == "Detail announcement" } == true
        )
        assertTrue(
            listeningSwitch.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)
                ?.any { it.text == "Listening announcement" } == true
        )
        assertTrue(
            recognisedSwitch.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)
                ?.any { it.text == "Recognised move announcement" } == true
        )

        // Turn Detail announcement OFF and Listening announcement OFF, then turn Move explanation OFF ->
        // Detail & Turn hide without resetting, while Listening & Recognised move stay visible!
        mergedSwitch.performScrollTo().performClick()
        listeningSwitch.performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(moveAndExplanation)
        assertFalse(listeningAnnouncement)
        mergedSwitch.assertIsOff()
        listeningSwitch.assertIsOff()

        composeRule.onNodeWithTag("settings_move_explanation_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(moveExplanation)
        mergedSwitch.assertDoesNotExist()
        turnSwitch.assertDoesNotExist()
        listeningSwitch.performScrollTo().assertIsOff()
        recognisedSwitch.performScrollTo().assertIsOn()
        assertFalse("Saved Detail announcement value must NOT reset when hidden", moveAndExplanation)
        assertTrue("Saved Turn announcement value must NOT reset when hidden", turnAnnouncement)

        // Turn Move explanation back ON -> Detail & Turn reappear with their saved values!
        composeRule.onNodeWithTag("settings_move_explanation_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        mergedSwitch.performScrollTo().assertIsOff()
        turnSwitch.performScrollTo().assertIsOn()
        listeningSwitch.performScrollTo().assertIsOff()
        recognisedSwitch.performScrollTo().assertIsOn()

        // 5. Back returns to Settings and moves focus back to Announcement settings button.
        composeRule.onNodeWithTag("announcement_settings_back").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(200L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_announcement_settings").assertIsFocused()

        // 6. Verify ViewModel opens AnnouncementSettings clearing draft/preview fields and restores focus on return.
        val vm = ChessViewModel()
        vm.openSettings()
        assertEquals(AppScreen.Settings, vm.uiState.value.screen)
        assertFalse(vm.uiState.value.returnFocusToAnnouncementSettings)
        vm.openAnnouncementSettings()
        assertEquals(AppScreen.AnnouncementSettings, vm.uiState.value.screen)
        assertNull(vm.uiState.value.draftSoundChoice)
        assertNull(vm.uiState.value.playingSoundPreviewKey)
        assertNull(vm.uiState.value.previewingBgMusicTrackId)
        vm.openSettings()
        assertEquals(AppScreen.Settings, vm.uiState.value.screen)
        assertTrue(vm.uiState.value.returnFocusToAnnouncementSettings)
        vm.consumeAnnouncementReturnFocus()
        assertFalse(vm.uiState.value.returnFocusToAnnouncementSettings)
    }

    @Test
    fun computerVsComputerRemovesStopDemoFromUiAndTalkBackWhileKeepingPauseResumeAndLeaveGame() {
        var uiState by mutableStateOf(
            ChessUiState(
                screen = AppScreen.Board,
                mode = GameMode.Demo(whiteLevel = 2, blackLevel = 2, userSide = PieceColor.WHITE),
                isDemoRunning = true,
                isDemoPaused = false,
                showLeaveConfirmDialog = false
            )
        )
        var leftGame = false

        composeRule.setContent {
            ChessBoardScreen(
                uiState = uiState,
                onRequestLeaveGame = { uiState = uiState.copy(showLeaveConfirmDialog = true) },
                onConfirmLeaveGame = {
                    leftGame = true
                    uiState = uiState.copy(showLeaveConfirmDialog = false)
                },
                onCancelLeaveGame = { uiState = uiState.copy(showLeaveConfirmDialog = false) },
                onBackToStart = { leftGame = true },
                onSquareTap = {},
                onPromotionSelected = {},
                onPromotionCanceled = {},
                onUndo = {},
                onRepeat = {},
                onReadMyPieces = {},
                onPauseDemo = { uiState = uiState.copy(isDemoRunning = false, isDemoPaused = true) },
                onResumeDemo = { uiState = uiState.copy(isDemoRunning = true, isDemoPaused = false) },
                onHint = {},
                onGameHint = {},
                onPreviousPuzzle = {},
                onNextPuzzle = {}
            )
        }
        composeRule.waitForIdle()

        // 1. Stop Demo and Speak your move must NOT exist in the UI or TalkBack focus stops.
        composeRule.onNodeWithTag("control_stop_demo").assertDoesNotExist()
        composeRule.onNodeWithText("Stop demo").assertDoesNotExist()
        composeRule.onNodeWithTag("control_speak_move").assertDoesNotExist()
        composeRule.onNodeWithText("Speak your move").assertDoesNotExist()
        val runningStops = collectFocusStops(composeRule.onRoot().fetchSemanticsNode())
        assertFalse("Stop demo tag must not be reachable via TalkBack: $runningStops",
            runningStops.any { it.contains("stop_demo", ignoreCase = true) || it.contains("Stop demo", ignoreCase = true) })
        assertFalse("Speak move must not be reachable in Demo: $runningStops",
            runningStops.any { it.contains("speak_move", ignoreCase = true) || it.contains("Speak your move", ignoreCase = true) })
        assertTrue("Pause demo must be reachable via TalkBack", "control_pause_demo" in runningStops)

        // 2. Pause Demo -> switches to Resume Demo, still no Stop Demo!
        composeRule.onNodeWithTag("control_pause_demo").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(uiState.isDemoPaused)
        assertFalse(uiState.isDemoRunning)
        composeRule.onNodeWithTag("control_stop_demo").assertDoesNotExist()
        composeRule.onNodeWithTag("control_resume_demo").performScrollTo().assertIsDisplayed()

        // 3. Resume Demo -> resumes running cleanly.
        composeRule.onNodeWithTag("control_resume_demo").performClick()
        composeRule.waitForIdle()
        assertTrue(uiState.isDemoRunning)
        assertFalse(uiState.isDemoPaused)
        composeRule.onNodeWithTag("control_pause_demo").performScrollTo().assertIsDisplayed()

        // 4. Menu opens leave-game dialog; No cancels and Yes confirms leaving.
        composeRule.onNodeWithTag("control_menu").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(uiState.showLeaveConfirmDialog)
        composeRule.onNodeWithTag("leave_confirm_no").performClick()
        composeRule.waitForIdle()
        assertFalse(uiState.showLeaveConfirmDialog)
        assertFalse(leftGame)

        composeRule.onNodeWithTag("control_menu").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("leave_confirm_yes").performClick()
        composeRule.waitForIdle()
        assertTrue(leftGame)
    }

    @Test
    fun twoPlayersRemovesHintFromUiAndTalkBackWhileVsComputerKeepsShowSuggestionAndAnnouncePieces() {
        var uiState by mutableStateOf(
            ChessUiState(
                screen = AppScreen.Board,
                mode = GameMode.TwoPlayers,
                selectedLanguage = AppLanguage.ENGLISH_US
            )
        )

        composeRule.setContent {
            ChessBoardScreen(
                uiState = uiState,
                onRequestLeaveGame = {},
                onConfirmLeaveGame = {},
                onCancelLeaveGame = {},
                onBackToStart = {},
                onSquareTap = {},
                onPromotionSelected = {},
                onPromotionCanceled = {},
                onUndo = {},
                onRepeat = {},
                onReadMyPieces = {},
                onPauseDemo = {},
                onResumeDemo = {},
                onHint = {},
                onGameHint = {},
                onPreviousPuzzle = {},
                onNextPuzzle = {}
            )
        }
        composeRule.waitForIdle()

        // 1. Two Players: no live hint button in UI or TalkBack stops; Speak your move & Announce pieces present.
        composeRule.onNodeWithTag("control_live_hint").assertDoesNotExist()
        composeRule.onNodeWithText("Hint").assertDoesNotExist()
        composeRule.onNodeWithTag("control_speak_move").performScrollTo().assertIsDisplayed()
        val twoPlayerStops = collectFocusStops(composeRule.onRoot().fetchSemanticsNode())
        assertFalse("Hint must not appear in Two Players TalkBack traversal: $twoPlayerStops",
            twoPlayerStops.any { it.contains("live_hint", ignoreCase = true) || it.equals("Hint", ignoreCase = true) })
        assertTrue("Speak move must appear in Two Players TalkBack traversal: $twoPlayerStops",
            "control_speak_move" in twoPlayerStops)
        composeRule.onNodeWithTag("control_read_my_pieces").performScrollTo().assertIsDisplayed()
        val announceNode = composeRule.onNodeWithTag("control_read_my_pieces").fetchSemanticsNode()
        assertTrue(
            "Announce pieces control must expose exact text 'Announce pieces'",
            announceNode.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Announce pieces" } == true
        )
        composeRule.onNodeWithText("Read my pieces").assertDoesNotExist()

        // 2. Play vs Computer: Show Suggestion and Speak your move remain visible and reachable (even in Hindi).
        uiState = uiState.copy(
            mode = GameMode.VsComputer(PieceColor.WHITE, AiDifficulty.MEDIUM),
            selectedLanguage = AppLanguage.HINDI
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("control_speak_move").performScrollTo().assertIsDisplayed()
        val suggestionNode = composeRule.onNodeWithTag("control_live_hint").performScrollTo().fetchSemanticsNode()
        assertTrue(
            "Play vs Computer must keep Show Suggestion in English",
            suggestionNode.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Show Suggestion" } == true
        )

        // 3. Puzzles: Hint remains visible in ModeSpecificControls and Speak your move right before it.
        uiState = uiState.copy(
            mode = GameMode.Puzzles,
            selectedLanguage = AppLanguage.ENGLISH_US
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("control_live_hint").assertDoesNotExist()
        composeRule.onNodeWithTag("control_speak_move").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("control_hint").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun moveHistoryShowsLatestMoveOnceOmitsAllMovesForSingleMoveAndOrdersEarlierMovesNewestFirst() {
        var state = ChessEngine.initialState()
        val sampleMoves = mutableListOf<ChessMove>()
        val uciSequence = listOf(
            "e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "f8c5",
            "c2c3", "g8f6", "d2d3", "d7d6", "b1d2", "a7a6",
            "c4b3", "c5a7", "h2h3", "h7h6", "d2f1", "c8e6"
        )
        for (uci in uciSequence) {
            val from = Square.fromAlgebraic(uci.substring(0, 2))
            val to = Square.fromAlgebraic(uci.substring(2, 4))
            val move = ChessEngine.legalMovesFrom(state, from).first { it.to == to }
            state = ChessEngine.applyMove(state, move)
            sampleMoves.add(move)
        }
        assertEquals(18, sampleMoves.size)

        var displayedMoves by mutableStateOf(sampleMoves.take(1))
        var language by mutableStateOf(AppLanguage.ENGLISH_US)

        composeRule.setContent {
            MoveHistoryDialog(
                moveHistory = displayedMoves,
                language = language,
                onDismiss = {}
            )
        }
        composeRule.waitForIdle()

        // 1. Single move: shown under Last move ONLY; All moves heading and list items omitted.
        composeRule.onNodeWithTag("move_history_last_heading").assertIsDisplayed()
        val singleLastText = composeRule.onNodeWithTag("move_history_last_move")
            .fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") ?: ""
        assertTrue("Single move must be numbered 1: $singleLastText", singleLastText.startsWith("1. White."))
        composeRule.onNodeWithTag("move_history_all_heading").assertDoesNotExist()
        composeRule.onNodeWithTag("move_history_item_0").assertDoesNotExist()

        // 2. 18 moves: Last move shows 18 only; All moves shows 17 down to 1 with original numbers & TalkBack order.
        displayedMoves = sampleMoves
        composeRule.waitForIdle()

        val lastHeadingNode = composeRule.onNodeWithTag("move_history_last_heading").fetchSemanticsNode()
        val lastMoveNode = composeRule.onNodeWithTag("move_history_last_move").fetchSemanticsNode()
        val allHeadingNode = composeRule.onNodeWithTag("move_history_all_heading").fetchSemanticsNode()
        val closeNode = composeRule.onNodeWithTag("move_history_close").fetchSemanticsNode()

        val lastMoveText = lastMoveNode.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") ?: ""
        assertTrue("Last move must show move 18: $lastMoveText", lastMoveText.startsWith("18. Black."))
        composeRule.onNodeWithTag("move_history_item_17").assertDoesNotExist()

        assertEquals(1f, lastHeadingNode.config.getOrNull(SemanticsProperties.TraversalIndex))
        assertEquals(2f, lastMoveNode.config.getOrNull(SemanticsProperties.TraversalIndex))
        assertEquals(3f, allHeadingNode.config.getOrNull(SemanticsProperties.TraversalIndex))

        // Verify items 17 down to 1 exist as separate TalkBack items in ascending traversalIndex order without renumbering.
        for (i in 16 downTo 0) {
            val expectedDisplayOrder = 16 - i
            val itemNode = composeRule.onNodeWithTag("move_history_item_$i").fetchSemanticsNode()
            val text = itemNode.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") ?: ""
            assertTrue(
                "Earlier move at index $i must keep original number ${i + 1}: $text",
                text.startsWith("${i + 1}. ")
            )
            assertEquals(
                "Earlier move ${i + 1} must have TalkBack traversalIndex ${4f + expectedDisplayOrder}",
                4f + expectedDisplayOrder,
                itemNode.config.getOrNull(SemanticsProperties.TraversalIndex)
            )
        }
        assertEquals(21f, closeNode.config.getOrNull(SemanticsProperties.TraversalIndex))

        // 3. Hindi localization preserves the same ordering and headings.
        language = AppLanguage.HINDI
        composeRule.waitForIdle()
        val hiLastHeading = composeRule.onNodeWithTag("move_history_last_heading")
            .fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") ?: ""
        val hiAllHeading = composeRule.onNodeWithTag("move_history_all_heading")
            .fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") ?: ""
        val hiItem17 = composeRule.onNodeWithTag("move_history_item_16")
            .fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") ?: ""
        assertEquals("आखिरी चाल", hiLastHeading)
        assertEquals("सभी चालें", hiAllHeading)
        assertTrue("Hindi All moves must start with move 17: $hiItem17", hiItem17.startsWith("17. "))
    }

    /** Collects TalkBack-reachable semantic nodes in pre-order traversal, returning testTag or text/desc label. */
    private fun collectFocusStops(node: SemanticsNode, out: MutableList<String> = mutableListOf()): List<String> {
        val cfg = node.config
        val tag = cfg.getOrNull(SemanticsProperties.TestTag)
        val hasInteractiveOrText =
            cfg.contains(SemanticsActions.OnClick) ||
                cfg.contains(SemanticsActions.SetProgress) ||
                cfg.contains(SemanticsProperties.Heading) ||
                !cfg.getOrNull(SemanticsProperties.ContentDescription).isNullOrEmpty() ||
                !cfg.getOrNull(SemanticsProperties.Text).isNullOrEmpty()
        if (hasInteractiveOrText) {
            val label = tag
                ?: cfg.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(",")
                ?: cfg.getOrNull(SemanticsProperties.Text)?.joinToString(",")
                ?: "node_${node.id}"
            out.add(label)
        }
        // Only descend into children if this node does not merge descendants into itself (like Button/Toggleable).
        if (!cfg.isMergingSemanticsOfDescendants) {
            for (child in node.children) {
                collectFocusStops(child, out)
            }
        }
        return out
    }

    @Test
    fun playingAsBlackInVsComputerFlipsBoardVisuallyWhilePreservingSquareNamesAndTalkBackOrder() {
        var uiState by mutableStateOf(
            ChessUiState(
                screen = AppScreen.Board,
                mode = GameMode.VsComputer(PieceColor.BLACK, AiDifficulty.MEDIUM),
                isComputerThinking = true,
                selectedLanguage = AppLanguage.ENGLISH_US
            )
        )

        composeRule.setContent {
            ChessBoardScreen(
                uiState = uiState,
                onRequestLeaveGame = {},
                onConfirmLeaveGame = {},
                onCancelLeaveGame = {},
                onBackToStart = {},
                onSquareTap = {},
                onPromotionSelected = {},
                onPromotionCanceled = {},
                onUndo = {},
                onRepeat = {},
                onReadMyPieces = {},
                onPauseDemo = {},
                onResumeDemo = {},
                onHint = {},
                onGameHint = {},
                onPreviousPuzzle = {},
                onNextPuzzle = {}
            )
        }
        composeRule.waitForIdle()

        // 1. From frame 1 (even while White AI is thinking), VsComputer(BLACK) flips 180 degrees:
        //    h8 is bottom-left, a8 is bottom-right, h1 is top-left, a1 is top-right.
        val h8Bounds = composeRule.onNodeWithTag("square_h8").getUnclippedBoundsInRoot()
        val a8Bounds = composeRule.onNodeWithTag("square_a8").getUnclippedBoundsInRoot()
        val h1Bounds = composeRule.onNodeWithTag("square_h1").getUnclippedBoundsInRoot()
        val a1Bounds = composeRule.onNodeWithTag("square_a1").getUnclippedBoundsInRoot()

        assertTrue("h8 must be to the left of a8 when playing Black", h8Bounds.left < a8Bounds.left)
        assertTrue("h8 (rank 8) must be below h1 (rank 1) when playing Black", h8Bounds.top > h1Bounds.top)
        assertTrue("h1 must be to the left of a1 when playing Black", h1Bounds.left < a1Bounds.left)
        assertTrue("a8 (rank 8) must be below a1 (rank 1) when playing Black", a8Bounds.top > a1Bounds.top)

        // 2. Square names and piece wording stay identical (h8 is still h 8, black rook; a8 is still a 8, black rook).
        val h8DescEn = composeRule.onNodeWithTag("square_h8").fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ") ?: ""
        val a8DescEn = composeRule.onNodeWithTag("square_a8").fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ") ?: ""
        assertTrue("h8 must still announce as h 8, black rook: $h8DescEn", h8DescEn.startsWith("h 8, black rook"))
        assertTrue("a8 must still announce as a 8, black rook: $a8DescEn", a8DescEn.startsWith("a 8, black rook"))

        // 3. TalkBack traversalIndex for EVERY ONE of the 64 squares stays ((7 - rank) * 8 + file).toFloat():
        //    rank 8 row (a8=0..h8=7) first, down to rank 1 row (a1=56..h1=63) last!
        for (rank in 7 downTo 0) {
            for (file in 0..7) {
                val algebraic = Square(rank, file).toAlgebraic()
                val expectedIdx = ((7 - rank) * 8 + file).toFloat()
                val actualIdx = composeRule.onNodeWithTag("square_$algebraic")
                    .fetchSemanticsNode().config.getOrNull(SemanticsProperties.TraversalIndex)
                assertEquals("TraversalIndex for $algebraic must stay unchanged when flipped", expectedIdx, actualIdx)
            }
        }

        // 4. In Hindi, h8 is still announced as एच आठ with काला हाथी and stays at bottom-left,
        //    and remains flipped after moves and across the leave-game dialog.
        val start = ChessEngine.initialState()
        val e2e4 = ChessEngine.legalMovesFrom(start, Square.fromAlgebraic("e2")).first { it.to == Square.fromAlgebraic("e4") }
        val afterE4 = ChessEngine.applyMove(start, e2e4)
        uiState = uiState.copy(
            gameState = afterE4,
            isComputerThinking = false,
            selectedLanguage = AppLanguage.HINDI,
            voiceSupportsHindi = true,
            showLeaveConfirmDialog = true
        )
        composeRule.waitForIdle()
        uiState = uiState.copy(showLeaveConfirmDialog = false)
        composeRule.waitForIdle()

        val h8BoundsAfter = composeRule.onNodeWithTag("square_h8").getUnclippedBoundsInRoot()
        val a1BoundsAfter = composeRule.onNodeWithTag("square_a1").getUnclippedBoundsInRoot()
        assertTrue("Board must remain flipped after moves and dialog dismissal", h8BoundsAfter.top > a1BoundsAfter.top && h8BoundsAfter.left < a1BoundsAfter.left)
        val h8DescHi = composeRule.onNodeWithTag("square_h8").fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ") ?: ""
        val expectedH8Hi = ChessStrings.squareSpoken(Square.fromAlgebraic("h8"), AppLanguage.HINDI)
        assertTrue("Hindi h8 must still announce $expectedH8Hi and काला हाथी: $h8DescHi",
            h8DescHi.contains(expectedH8Hi) && h8DescHi.contains("काला हाथी"))

        // 5. All other modes MUST keep White at the bottom (a8 top-left, h1 bottom-right).
        val unflippedModes = listOf(
            GameMode.VsComputer(PieceColor.WHITE, AiDifficulty.EASY),
            GameMode.TwoPlayers,
            GameMode.Puzzles,
            GameMode.Demo(whiteLevel = 3, blackLevel = 3, userSide = PieceColor.BLACK)
        )
        for (mode in unflippedModes) {
            uiState = uiState.copy(mode = mode, gameState = ChessEngine.initialState(), selectedLanguage = AppLanguage.ENGLISH_US)
            composeRule.waitForIdle()
            val a8 = composeRule.onNodeWithTag("square_a8").getUnclippedBoundsInRoot()
            val h8 = composeRule.onNodeWithTag("square_h8").getUnclippedBoundsInRoot()
            val a1 = composeRule.onNodeWithTag("square_a1").getUnclippedBoundsInRoot()
            val h1 = composeRule.onNodeWithTag("square_h1").getUnclippedBoundsInRoot()
            assertTrue("$mode must keep a8 left of h8", a8.left < h8.left)
            assertTrue("$mode must keep a8 above a1 (White at bottom)", a8.top < a1.top)
            assertTrue("$mode must keep h8 above h1 (White at bottom)", h8.top < h1.top)
        }
    }

    @Test
    fun audioDuckingSwitchPersistsAndSitsBelowVolumeSliderAndAboveTracksHeading() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("accessible_chess_settings", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        // 1. SettingsStorage defaults to ON (true) and persists under bg_music_ducking.
        val storage = SettingsStorage(context)
        assertTrue("Audio ducking must default to ON on fresh install", storage.loadBackgroundMusicDucking())
        storage.saveBackgroundMusicDucking(false)
        assertFalse(prefs.getBoolean("bg_music_ducking", true))
        assertFalse(SettingsStorage(context).loadBackgroundMusicDucking())
        storage.saveBackgroundMusicDucking(true)
        assertTrue(SettingsStorage(context).loadBackgroundMusicDucking())

        // 2. UI placement & semantics: directly below Volume slider and above Tracks heading.
        var draftDucking by mutableStateOf(true)
        var draftEnabled by mutableStateOf(true)
        var draftVolume by mutableIntStateOf(5)

        composeRule.setContent {
            BackgroundMusicSettingsScreen(
                draftEnabled = draftEnabled,
                draftVolume = draftVolume,
                draftDuckingEnabled = draftDucking,
                draftSelectedTrackId = null,
                tracks = emptyList(),
                onToggleEnabled = { draftEnabled = it },
                onVolumeChange = { draftVolume = it },
                onToggleDuckingEnabled = { draftDucking = it },
                onSelectTrack = {},
                onRemoveTrack = {},
                onChooseFromFile = {},
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        val duckingSwitch = composeRule.onNodeWithTag("audio_ducking_toggle")
        duckingSwitch.assertIsDisplayed()
        duckingSwitch.assertIsOn()
        val switchNode = duckingSwitch.fetchSemanticsNode()
        assertEquals(Role.Switch, switchNode.config.getOrNull(SemanticsProperties.Role))
        assertTrue(
            "Audio ducking switch must expose exact label 'Audio ducking'",
            switchNode.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Audio ducking" } == true
        )

        val sliderBounds = composeRule.onNodeWithTag("bg_music_volume_slider").getUnclippedBoundsInRoot()
        val duckingBounds = duckingSwitch.getUnclippedBoundsInRoot()
        val tracksHeadingBounds = composeRule.onNodeWithText("Tracks").getUnclippedBoundsInRoot()
        assertTrue("Audio ducking must sit below the Volume slider", duckingBounds.top >= sliderBounds.bottom)
        assertTrue("Audio ducking must sit above the Tracks heading", duckingBounds.bottom <= tracksHeadingBounds.top)

        duckingSwitch.performClick()
        composeRule.waitForIdle()
        assertFalse(draftDucking)
        duckingSwitch.assertIsOff()

        // 3. Turning Background music OFF hides both Volume slider and Audio ducking switch; turning ON restores them.
        composeRule.onNodeWithTag("bg_music_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(draftEnabled)
        composeRule.onNodeWithTag("bg_music_volume_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("audio_ducking_toggle").assertDoesNotExist()

        composeRule.onNodeWithTag("bg_music_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(draftEnabled)
        composeRule.onNodeWithTag("bg_music_volume_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("audio_ducking_toggle").assertIsDisplayed()
    }

    @Test
    fun soundPickerAndBgMusicListsShowSingleChoiceRowsWithoutSaveOrPreviewButtons() {
        val customSound = CustomSoundEntry("c1", "content://sound/chime.mp3", "Custom Chime")
        var soundEnabled by mutableStateOf(true)
        var soundChoice by mutableStateOf<SoundChoice?>(SoundChoice.BuiltIn(1))

        composeRule.setContent {
            SoundPickerScreen(
                event = SoundEvent.PIECE_MOVE,
                isEventEnabled = soundEnabled,
                selectedChoice = soundChoice,
                customSounds = listOf(customSound),
                onToggleEnabled = { enabled ->
                    soundEnabled = enabled
                    soundChoice = null
                },
                onSelectBuiltIn = { idx ->
                    soundEnabled = true
                    soundChoice = SoundChoice.BuiltIn(idx)
                },
                onSelectCustomSound = { entry ->
                    soundEnabled = true
                    soundChoice = SoundChoice.CustomFile(entry.id, entry.uri, entry.displayName)
                },
                onRemoveCustomSound = {},
                onChooseFromFiles = {},
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        // No Save or preview buttons anywhere.
        composeRule.onNodeWithTag("sound_save").assertDoesNotExist()
        composeRule.onNodeWithTag("sound_preview_1").assertDoesNotExist()
        composeRule.onNodeWithTag("sound_preview_6").assertDoesNotExist()

        // Selected row adds ", selected"; unselected rows show only the name; custom row uses its own name only.
        composeRule.onNodeWithTag("sound_option_1").assertTextEquals("Sound 1")
        composeRule.onNodeWithTag("sound_option_2").assertTextEquals("Sound 2, selected")
        composeRule.onNodeWithTag("sound_option_6").assertTextEquals("Custom Chime")
        composeRule.onNodeWithTag("sound_choose_from_files").assertIsEnabled()

        // Tapping custom sound row selects it immediately.
        composeRule.onNodeWithTag("sound_option_6").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sound_option_2").assertTextEquals("Sound 2")
        composeRule.onNodeWithTag("sound_option_6").assertTextEquals("Custom Chime, selected")

        // Turning toggle OFF clears selection, disables rows and file picker, keeps only the name, and removes click actions.
        composeRule.onNodeWithTag("sound_event_enabled_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sound_option_1")
            .assertTextEquals("Sound 1")
            .assertIsNotEnabled()
            .assertHasNoClickAction()
        composeRule.onNodeWithTag("sound_option_6")
            .assertTextEquals("Custom Chime")
            .assertIsNotEnabled()
            .assertHasNoClickAction()
        assertNull(
            composeRule.onNodeWithTag("sound_option_6").fetchSemanticsNode()
                .config.getOrNull(SemanticsActions.OnLongClick)
        )
        composeRule.onNodeWithTag("sound_choose_from_files")
            .assertIsNotEnabled()
            .assertHasNoClickAction()
        assertNull(
            composeRule.onNodeWithTag("sound_choose_from_files").fetchSemanticsNode()
                .config.getOrNull(SemanticsProperties.Role)
        )

        // Turning toggle ON re-enables rows and file picker with nothing selected.
        composeRule.onNodeWithTag("sound_event_enabled_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sound_option_1").assertTextEquals("Sound 1").assertIsEnabled()
        composeRule.onNodeWithTag("sound_option_6").assertTextEquals("Custom Chime").assertIsEnabled()
        composeRule.onNodeWithTag("sound_choose_from_files").assertIsEnabled()
    }

    @Test
    fun bgMusicListShowsSingleChoiceRowsAndDisablesEverythingWhenOff() {
        val track1 = CustomSoundEntry("t1", "content://music/calm.mp3", "Calm Piano")
        val track2 = CustomSoundEntry("t2", "content://music/focus.mp3", "Focus Loop")
        var enabled by mutableStateOf(true)
        var selectedTrackId by mutableStateOf<String?>(track1.id)

        composeRule.setContent {
            BackgroundMusicSettingsScreen(
                draftEnabled = enabled,
                draftVolume = 5,
                draftDuckingEnabled = true,
                draftSelectedTrackId = selectedTrackId,
                tracks = listOf(track1, track2),
                onToggleEnabled = { next ->
                    enabled = next
                    selectedTrackId = null
                },
                onVolumeChange = {},
                onToggleDuckingEnabled = {},
                onSelectTrack = { id ->
                    enabled = true
                    selectedTrackId = id
                },
                onRemoveTrack = {},
                onChooseFromFile = {},
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("bg_music_save").assertDoesNotExist()
        composeRule.onNodeWithTag("bg_music_preview_1").assertDoesNotExist()
        composeRule.onNodeWithTag("bg_music_preview_2").assertDoesNotExist()

        composeRule.onNodeWithTag("bg_music_track_1").assertTextEquals("Calm Piano, selected")
        composeRule.onNodeWithTag("bg_music_track_2").assertTextEquals("Focus Loop")
        composeRule.onNodeWithTag("bg_music_choose_from_file").assertIsEnabled()

        composeRule.onNodeWithTag("bg_music_track_2").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bg_music_track_1").assertTextEquals("Calm Piano")
        composeRule.onNodeWithTag("bg_music_track_2").assertTextEquals("Focus Loop, selected")

        composeRule.onNodeWithTag("bg_music_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bg_music_track_1")
            .assertTextEquals("Calm Piano")
            .assertIsNotEnabled()
            .assertHasNoClickAction()
        composeRule.onNodeWithTag("bg_music_track_2")
            .assertTextEquals("Focus Loop")
            .assertIsNotEnabled()
            .assertHasNoClickAction()
        assertNull(
            composeRule.onNodeWithTag("bg_music_track_1").fetchSemanticsNode()
                .config.getOrNull(SemanticsActions.OnLongClick)
        )
        composeRule.onNodeWithTag("bg_music_choose_from_file")
            .assertIsNotEnabled()
            .assertHasNoClickAction()
        assertNull(
            composeRule.onNodeWithTag("bg_music_choose_from_file").fetchSemanticsNode()
                .config.getOrNull(SemanticsProperties.Role)
        )

        composeRule.onNodeWithTag("bg_music_toggle").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bg_music_track_1").assertTextEquals("Calm Piano").assertIsEnabled()
        composeRule.onNodeWithTag("bg_music_track_2").assertTextEquals("Focus Loop").assertIsEnabled()
        composeRule.onNodeWithTag("bg_music_choose_from_file").assertIsEnabled()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun updateDialogHeadingShowsVersionNameAndNeverRepeatsShownOrLowerVersionCode() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(testDispatcher)
        try {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val prefs = context.getSharedPreferences("accessible_chess_settings", Context.MODE_PRIVATE)
            prefs.edit().clear().commit()
            val storage = SettingsStorage(context)

            val v47 = AppUpdateInfo(
                versionCode = 47L,
                versionName = "1.47",
                whatsNew = "First change\nSecond change",
                downloadUrl = "https://github.com/sk83154110-oss/My-projects/releases/download/build-12/app-debug.apk"
            )
            val v46 = v47.copy(versionCode = 46L, versionName = "1.46")
            val v48 = v47.copy(versionCode = 48L, versionName = "1.48")

            // 1. First launch sees 47 -> dialog shows and persists 47.
            val vm1 = ChessViewModel(
                computeDispatcher = testDispatcher,
                aiDelayMs = 0L,
                demoMoveIntervalOverrideMs = 10L,
                updateChecker = { UpdateCheckResult.UpdateAvailable(v47) },
                initialSettingsStorage = storage
            )
            vm1.checkForUpdatesOnLaunch(installedVersionCode = 45L)
            advanceUntilIdle()
            assertEquals(v47, vm1.uiState.value.availableUpdate)
            assertEquals(47L, storage.loadLastShownUpdateVersionCode())

            // 2. Second launch seeing 47 -> dialog stays hidden.
            val vm2 = ChessViewModel(
                computeDispatcher = testDispatcher,
                aiDelayMs = 0L,
                demoMoveIntervalOverrideMs = 10L,
                updateChecker = { UpdateCheckResult.UpdateAvailable(v47) },
                initialSettingsStorage = storage
            )
            vm2.checkForUpdatesOnLaunch(installedVersionCode = 45L)
            advanceUntilIdle()
            assertNull(vm2.uiState.value.availableUpdate)

            // 3. Launch seeing lower version 46 -> dialog stays hidden.
            val vm3 = ChessViewModel(
                computeDispatcher = testDispatcher,
                aiDelayMs = 0L,
                demoMoveIntervalOverrideMs = 10L,
                updateChecker = { UpdateCheckResult.UpdateAvailable(v46) },
                initialSettingsStorage = storage
            )
            vm3.checkForUpdatesOnLaunch(installedVersionCode = 45L)
            advanceUntilIdle()
            assertNull(vm3.uiState.value.availableUpdate)

            // 4. Launch seeing higher version 48 -> dialog shows and updates stored version to 48.
            val vm4 = ChessViewModel(
                computeDispatcher = testDispatcher,
                aiDelayMs = 0L,
                demoMoveIntervalOverrideMs = 10L,
                updateChecker = { UpdateCheckResult.UpdateAvailable(v48) },
                initialSettingsStorage = storage
            )
            vm4.checkForUpdatesOnLaunch(installedVersionCode = 45L)
            advanceUntilIdle()
            assertEquals(v48, vm4.uiState.value.availableUpdate)
            assertEquals(48L, storage.loadLastShownUpdateVersionCode())

            // 5. Dialog heading dynamically displays "What's new in Version 1.48" on one line.
            val v48HeadingInfo = v48.copy(versionName = "1.48")
            composeRule.setContent {
                UpdateAvailableDialog(
                    updateInfo = v48HeadingInfo,
                    onUpdateNow = {},
                    onDismissLater = {}
                )
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("update_dialog_whats_new_heading")
                .assertTextEquals("What's new in Version 1.48")
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun backgroundMusicPlayerAudioDuckingLifecycleAndFocusRulesAreExact() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        class FakeBgAudioHandle : BgAudioPlayerHandle {
            override var isPlaying: Boolean = false
            val volumes = mutableListOf<Float>()
            var pauseCount = 0
            var stopCount = 0
            var seekCount = 0
            var released = false
            var completionListener: (() -> Unit)? = null

            override fun setVolume(leftVolume: Float, rightVolume: Float) {
                assertEquals("Left and right volume must always match", leftVolume, rightVolume, 0.0001f)
                volumes.add(leftVolume)
            }

            override fun start() {
                isPlaying = true
            }

            override fun pause() {
                isPlaying = false
                pauseCount++
            }

            override fun stop() {
                isPlaying = false
                stopCount++
            }

            override fun seekTo(msec: Int) {
                seekCount++
            }

            override fun release() {
                isPlaying = false
                released = true
            }

            override fun setOnCompletionListener(listener: () -> Unit) {
                completionListener = listener
            }
        }

        val createdHandles = mutableListOf<FakeBgAudioHandle>()
        val player = BackgroundMusicPlayer(context) { _, _, _ ->
            FakeBgAudioHandle().also { createdHandles.add(it) }
        }
        val audioController = ChessAudioController(
            context = context,
            initialLanguage = AppLanguage.ENGLISH_US,
            initialEnginePackage = null,
            initialVoiceName = null,
            initialSoundChoices = SoundEvent.entries.associateWith { SoundChoice.BuiltIn(0) },
            onTtsStateChanged = { _, _, _, _, _ -> },
            onAppSpeechDuckChanged = { active -> player.setAppSpeechDucked(active) }
        )

        // 1. Switch ON (default) + start playback at volume 5 -> requests exact AudioFocusRequest.
        player.play("content://music/track1.mp3", volume = 5)
        val mainHandle = createdHandles.last()
        assertTrue(player.isPlaying)
        assertTrue("Must request audio focus when switch is ON and music plays", player.hasActiveAudioFocus)
        val req = player.currentFocusRequest
        assertNotNull("API 26+ must build an AudioFocusRequest", req)
        assertEquals(AudioManager.AUDIOFOCUS_GAIN, req!!.focusGain)
        assertEquals(AudioAttributes.USAGE_GAME, req.audioAttributes.usage)
        assertEquals(AudioAttributes.CONTENT_TYPE_MUSIC, req.audioAttributes.contentType)
        assertTrue(req.willPauseWhenDucked())
        assertFalse(req.acceptsDelayedFocusGain())
        assertEquals(0.5f, mainHandle.volumes.last(), 0.0001f)

        // 2. AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> single instant setVolume to 20% (0.10f), never pauses/stops/seeks.
        val countBeforeDuck = mainHandle.volumes.size
        player.handleAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        assertTrue(player.isDucked)
        assertEquals("Ducking must make a single instant setVolume call", countBeforeDuck + 1, mainHandle.volumes.size)
        assertEquals(0.10f, mainHandle.volumes.last(), 0.0001f)
        assertTrue(mainHandle.volumes.last() > 0f)
        assertEquals(0, mainHandle.pauseCount)
        assertEquals(0, mainHandle.stopCount)
        assertEquals(0, mainHandle.seekCount)

        // 3. Volume change while ducked (5 -> 8) applies 20% of new volume (0.16f) and restores to 0.80f.
        player.setVolume(8)
        assertEquals(0.16f, mainHandle.volumes.last(), 0.0001f)
        val countBeforeRestore = mainHandle.volumes.size
        player.handleAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertFalse(player.isDucked)
        assertEquals("Restore must make a single instant setVolume call", countBeforeRestore + 1, mainHandle.volumes.size)
        assertEquals(0.80f, mainHandle.volumes.last(), 0.0001f)

        // 4. AUDIOFOCUS_LOSS_TRANSIENT also ducks cleanly to 20% and restores on AUDIOFOCUS_GAIN.
        player.handleAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertTrue(player.isDucked)
        assertEquals(0.16f, mainHandle.volumes.last(), 0.0001f)
        player.handleAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertFalse(player.isDucked)
        assertEquals(0.80f, mainHandle.volumes.last(), 0.0001f)

        // 5. App announcements via ChessAudioController: ducks on onStart, stays ducked across QUEUE_FLUSH
        //    interruption, and restores cleanly when the last live utterance ends.
        audioController.replaceQueuedUtterances(listOf("utt_1"))
        audioController.handleSpeechUtteranceStarted("utt_1")
        assertTrue(player.isDucked)
        assertEquals(0.16f, mainHandle.volumes.last(), 0.0001f)

        // Interrupting announcement 1 with announcement 2 (QUEUE_FLUSH):
        audioController.replaceQueuedUtterances(listOf("utt_2"))
        audioController.handleSpeechUtteranceEnded("utt_1") // old utterance stopped
        assertTrue("Must remain ducked while interrupting announcement 2 is pending/speaking", player.isDucked)
        audioController.handleSpeechUtteranceStarted("utt_2")
        assertTrue(player.isDucked)
        audioController.handleSpeechUtteranceEnded("utt_2") // new utterance done
        assertFalse("Must restore immediately when announcement 2 finishes", player.isDucked)
        assertEquals(0.80f, mainHandle.volumes.last(), 0.0001f)

        // stopSpeech() also restores immediately even if an utterance never fired onDone.
        audioController.replaceQueuedUtterances(listOf("utt_stuck"))
        audioController.handleSpeechUtteranceStarted("utt_stuck")
        assertTrue(player.isDucked)
        audioController.stopSpeech()
        assertFalse(player.isDucked)
        assertEquals(0.80f, mainHandle.volumes.last(), 0.0001f)

        // 6. AUDIOFOCUS_LOSS restores normal volume, abandons focus, and does NOT re-request until next playback start.
        player.handleAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        assertTrue(player.isDucked)
        player.handleAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS)
        assertFalse(player.isDucked)
        assertFalse(player.hasActiveAudioFocus)
        assertNull(player.currentFocusRequest)
        assertEquals(0.80f, mainHandle.volumes.last(), 0.0001f)

        // Starting playback again in foreground re-requests focus.
        player.playFromStart("content://music/track1.mp3", volume = 5)
        val restartedHandle = createdHandles.last()
        assertTrue(player.hasActiveAudioFocus)
        assertEquals(0.50f, restartedHandle.volumes.last(), 0.0001f)

        // 7. Leaving the game abandons focus and restores normal volume immediately.
        player.handleAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        assertTrue(player.isDucked)
        player.onGameLeft()
        assertFalse(player.isDucked)
        assertFalse(player.hasActiveAudioFocus)
        assertEquals(0.50f, restartedHandle.volumes.last(), 0.0001f)

        // 8. Backgrounding (ON_STOP) restores normal volume, abandons focus, and ignores ducking in background.
        player.playFromStart("content://music/track1.mp3", volume = 6)
        val fgHandle = createdHandles.last()
        player.handleAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        assertTrue(player.isDucked)
        player.onAppBackgrounded()
        assertFalse(player.isDucked)
        assertFalse(player.hasActiveAudioFocus)
        assertEquals(0.60f, fgHandle.volumes.last(), 0.0001f)
        player.handleAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        player.setAppSpeechDucked(true)
        assertFalse("Must never duck while app is in background", player.isDucked)
        player.onAppForegrounded()
        assertTrue("Foregrounding resumes music and focus", player.hasActiveAudioFocus)

        // 9. Track preview player also ducks to 20% and restores cleanly.
        player.playPreview("content://music/preview.mp3", volume = 10)
        val previewHandle = createdHandles.last()
        assertTrue(player.isPreviewPlaying)
        assertTrue(player.hasActiveAudioFocus)
        assertEquals(1.0f, previewHandle.volumes.last(), 0.0001f)
        player.handleAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        assertEquals(0.20f, previewHandle.volumes.last(), 0.0001f)
        player.handleAudioFocusChange(AudioManager.AUDIOFOCUS_GAIN)
        assertEquals(1.0f, previewHandle.volumes.last(), 0.0001f)
        player.stopPreview()
        assertFalse(player.hasActiveAudioFocus)

        // 10. Switch OFF -> immediately restores & abandons, and NEVER requests focus or ducks while OFF.
        player.play("content://music/track1.mp3", volume = 5)
        val switchHandle = createdHandles.last()
        player.handleAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        assertTrue(player.isDucked)
        player.setDuckingEnabled(false)
        assertFalse(player.isDucked)
        assertFalse(player.hasActiveAudioFocus)
        assertEquals(0.50f, switchHandle.volumes.last(), 0.0001f)

        player.playFromStart("content://music/track2.mp3", volume = 5)
        val offHandle = createdHandles.last()
        assertFalse("Must never request audio focus when Audio ducking is OFF", player.hasActiveAudioFocus)
        player.handleAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        player.setAppSpeechDucked(true)
        assertFalse("Must never duck when Audio ducking is OFF", player.isDucked)
        assertEquals(0.50f, offHandle.volumes.last(), 0.0001f)

        audioController.release()
        player.release()
    }

    @Test
    fun defaultEngineChoiceAndBlunderPatternsPersistWithCapAndNoDecay() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settingsPrefs = context.getSharedPreferences("accessible_chess_settings", Context.MODE_PRIVATE)
        settingsPrefs.edit().clear().commit()

        val storage = SettingsStorage(context)
        assertEquals(EngineChoice.CLASSIC, storage.loadDefaultEngineChoice())
        assertFalse(storage.loadSeparateEnginesEnabled())

        storage.saveDefaultEngineChoice(EngineChoice.STRONG)
        assertEquals("strong", settingsPrefs.getString("default_engine_choice", null))
        assertEquals(EngineChoice.STRONG, SettingsStorage(context).loadDefaultEngineChoice())

        // When white/black engine keys are absent, they default to loadDefaultEngineChoice().
        assertEquals(EngineChoice.STRONG, storage.loadWhiteEngineChoice())
        assertEquals(EngineChoice.STRONG, storage.loadBlackEngineChoice())

        // Unknown stored id falls back to CLASSIC via EngineChoice.fromId.
        settingsPrefs.edit().putString("white_engine_choice", "unknown_id").commit()
        assertEquals(EngineChoice.CLASSIC, SettingsStorage(context).loadWhiteEngineChoice())

        // Saving separate toggle and per-side choices persists independently from defaultEngineChoice.
        storage.saveSeparateEnginesEnabled(true)
        storage.saveWhiteEngineChoice(EngineChoice.CLASSIC)
        storage.saveBlackEngineChoice(EngineChoice.STRONG)
        storage.saveDefaultEngineChoice(EngineChoice.CLASSIC)

        val reloaded = SettingsStorage(context)
        assertTrue(reloaded.loadSeparateEnginesEnabled())
        assertEquals(EngineChoice.CLASSIC, reloaded.loadDefaultEngineChoice())
        assertEquals(EngineChoice.CLASSIC, reloaded.loadWhiteEngineChoice())
        assertEquals(EngineChoice.STRONG, reloaded.loadBlackEngineChoice())

        // Clear and re-init EngineLearning mistake memory.
        val learningPrefs = context.getSharedPreferences("accessible_chess_engine_learning", Context.MODE_PRIVATE)
        learningPrefs.edit().clear().commit()
        EngineLearning.init(context)
        EngineLearning.beginNewGame()
        assertEquals(0, EngineLearning.storedPatternCount())

        // Record the same static blunder twice: once creates pattern count=1, twice increments count=2.
        val stalemateBlunderPos = ChessEngine.fromFen("7k/8/5K2/6Q1/8/8/8/8 w - - 0 1")
        val blunderMove = ChessEngine.legalMovesFrom(stalemateBlunderPos, Square.fromAlgebraic("g5"))
            .first { it.to == Square.fromAlgebraic("g6") }
        val afterBlunder = ChessEngine.applyMove(stalemateBlunderPos, blunderMove)

        EngineLearning.recordMove(stalemateBlunderPos, blunderMove, afterBlunder)
        EngineLearning.recordMove(stalemateBlunderPos, blunderMove, afterBlunder)
        assertEquals(1, EngineLearning.storedPatternCount())

        // Simulate app restart via EngineLearning.init(context) and beginNewGame() (no rolling window, 0 decay):
        // Penalty = exact (2 * 25 = 50) + resulting (2 * 15 = 30) = 80.
        EngineLearning.init(context)
        EngineLearning.beginNewGame()
        assertEquals(1, EngineLearning.storedPatternCount())
        assertEquals(80, EngineLearning.penaltyFor(stalemateBlunderPos, blunderMove))

        // Verify 2000-entry oldest-timestamp eviction cap across reload.
        val largeArr = org.json.JSONArray()
        for (i in 0 until 2050) {
            largeArr.put(
                org.json.JSONObject().apply {
                    put("k", "pos_$i|e2e4")
                    put("r", "res_$i")
                    put("c", 1.0)
                    put("t", 1000L + i)
                }
            )
        }
        learningPrefs.edit().putString("blunder_patterns", largeArr.toString()).commit()
        EngineLearning.init(context)
        assertEquals(2000, EngineLearning.storedPatternCount())
    }

    @Test
    fun settingsScreenEngineSettingsScreenAndDemoSetupMeetV116Accessibility() {
        var defaultEngine by mutableStateOf(EngineChoice.CLASSIC)
        var separateEnginesEnabled by mutableStateOf(false)
        var whiteEngine by mutableStateOf(EngineChoice.CLASSIC)
        var blackEngine by mutableStateOf(EngineChoice.CLASSIC)
        var engineLanguage by mutableStateOf(AppLanguage.ENGLISH_US)
        var openedEngineSettings = false
        var backFromEngineSettings = false

        var screenMode by mutableStateOf("settings") // "settings", "engine", "demo"

        composeRule.setContent {
            when (screenMode) {
                "settings" -> SettingsScreen(
                    selectedLanguage = engineLanguage,
                    onSelectLanguage = {},
                    defaultEngine = defaultEngine,
                    separateEnginesEnabled = separateEnginesEnabled,
                    whiteEngineChoice = whiteEngine,
                    blackEngineChoice = blackEngine,
                    onOpenAnnouncementSettings = {},
                    onOpenSoundSettings = {},
                    onOpenEngineSettings = {
                        openedEngineSettings = true
                        screenMode = "engine"
                    },
                    onBack = {}
                )
                "engine" -> EngineSettingsScreen(
                    selectedEngine = defaultEngine,
                    separateEnginesEnabled = separateEnginesEnabled,
                    selectedWhiteEngine = whiteEngine,
                    selectedBlackEngine = blackEngine,
                    language = engineLanguage,
                    onSelectEngine = { defaultEngine = it },
                    onToggleSeparateEngines = { separateEnginesEnabled = it },
                    onSelectWhiteEngine = { whiteEngine = it },
                    onSelectBlackEngine = { blackEngine = it },
                    onBack = {
                        backFromEngineSettings = true
                        screenMode = "settings"
                    }
                )
                else -> DemoSetupScreen(
                    selectedSide = PieceColor.WHITE,
                    whiteEngine = whiteEngine,
                    blackEngine = blackEngine,
                    whiteLevel = 5,
                    blackLevel = 5,
                    whiteStockfishRating = StockfishRatings.DEFAULT_RATING,
                    blackStockfishRating = StockfishRatings.DEFAULT_RATING,
                    whiteMaiaRating = MaiaRatings.DEFAULT_RATING,
                    blackMaiaRating = MaiaRatings.DEFAULT_RATING,
                    onSelectSide = {},
                    onSelectWhiteLevel = {},
                    onSelectBlackLevel = {},
                    onWhiteStockfishRatingChange = {},
                    onBlackStockfishRatingChange = {},
                    onWhiteMaiaRatingChange = {},
                    onBlackMaiaRatingChange = {},
                    onStartDemo = {},
                    onStartPatternDemo = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        // 1. Settings screen has Chess engine heading & Chess engine settings button before Updates, no Stockfish licence.
        val engineBtn = composeRule.onNodeWithTag("settings_engine_settings")
        engineBtn.performScrollTo().assertIsDisplayed()
        val engineBtnText = engineBtn.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)
            ?.map { it.text } ?: emptyList()
        assertTrue(engineBtnText.contains("Chess engine settings"))
        assertTrue(engineBtnText.contains("Classic engine"))
        composeRule.onNodeWithTag("settings_stockfish_licence").assertDoesNotExist()

        val chessEngineHeadingBounds = composeRule.onNodeWithText("Chess engine").performScrollTo().getUnclippedBoundsInRoot()
        val updatesHeadingBounds = composeRule.onNodeWithText("Updates").performScrollTo().getUnclippedBoundsInRoot()
        assertTrue("Chess engine section must appear before Updates", chessEngineHeadingBounds.bottom <= updatesHeadingBounds.top)

        // Open EngineSettingsScreen via tap.
        engineBtn.performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(openedEngineSettings)

        // 2. EngineSettingsScreen: old paragraphs, Default engine heading, and separate switch are removed.
        composeRule.onNodeWithText(
            "The strong engine searches deeper and remembers positions where it went wrong in earlier games, so it plays a little better each time."
        ).assertDoesNotExist()
        composeRule.onNodeWithText(
            "This engine plays for both sides unless you turn on separate engines below."
        ).assertDoesNotExist()
        composeRule.onNodeWithTag("engine_separate_switch").assertDoesNotExist()
        composeRule.onNodeWithText("Default engine").assertDoesNotExist()
        composeRule.onNodeWithText("Save").assertDoesNotExist()
        composeRule.onNodeWithText("Reset").assertDoesNotExist()

        // Single mode (separateEnginesEnabled == false):
        composeRule.onNodeWithText("Select default engine").assertIsDisplayed()
        composeRule.onNodeWithText("Select your engine").assertIsDisplayed()
        composeRule.onNodeWithTag("engine_white_dropdown").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_black_dropdown").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_stockfish_licence").assertDoesNotExist()

        // Dropdown buttons do not set redundant ContentDescription repeating the engine name.
        val modeDropNode = composeRule.onNodeWithTag("engine_mode_dropdown").fetchSemanticsNode()
        val defaultDropNode = composeRule.onNodeWithTag("engine_default_dropdown").fetchSemanticsNode()
        assertNull("Mode dropdown must not repeat value via contentDescription",
            modeDropNode.config.getOrNull(SemanticsProperties.ContentDescription))
        assertNull("Engine dropdown must not repeat engine name via contentDescription",
            defaultDropNode.config.getOrNull(SemanticsProperties.ContentDescription))

        val singleDescNode = composeRule.onNodeWithTag("engine_single_description").fetchSemanticsNode()
        assertTrue("Single description must be marked as a heading",
            singleDescNode.config.contains(SemanticsProperties.Heading))
        assertEquals(
            listOf(EngineChoice.CLASSIC.summary),
            singleDescNode.config.getOrNull(SemanticsProperties.Text)?.map { it.text }
        )

        val initialStops = collectFocusStops(composeRule.onRoot().fetchSemanticsNode())
        val modeIdx = initialStops.indexOf("engine_mode_dropdown")
        val defaultIdx = initialStops.indexOf("engine_default_dropdown")
        val singleDescIdx = initialStops.indexOf("engine_single_description")
        assertTrue(
            "Single mode stops must read mode dropdown -> engine dropdown -> description heading: $initialStops",
            modeIdx >= 0 && defaultIdx > modeIdx && singleDescIdx == defaultIdx + 1
        )

        // Change engine to Strong, then Stockfish -> description updates and Stockfish licence appears only for Stockfish.
        composeRule.onNodeWithTag("engine_default_dropdown").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_default_strong").performClick()
        composeRule.waitForIdle()
        assertEquals(EngineChoice.STRONG, defaultEngine)
        composeRule.onNodeWithTag("engine_stockfish_licence").assertDoesNotExist()

        composeRule.onNodeWithTag("engine_default_dropdown").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_default_stockfish").performClick()
        composeRule.waitForIdle()
        assertEquals(EngineChoice.STOCKFISH, defaultEngine)
        composeRule.onNodeWithTag("engine_stockfish_licence").performScrollTo().assertIsDisplayed()

        // Hindi language keeps Stockfish name and summary in English.
        engineLanguage = AppLanguage.HINDI
        composeRule.waitForIdle()
        val hiBtnText = composeRule.onNodeWithTag("engine_default_dropdown").fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.Text)?.map { it.text } ?: emptyList()
        assertTrue("Hindi engine dropdown must display Stockfish in English: $hiBtnText", hiBtnText.contains("Stockfish"))
        val hiDescText = composeRule.onNodeWithTag("engine_single_description").fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.Text)?.map { it.text } ?: emptyList()
        assertEquals(listOf(EngineChoice.STOCKFISH.summary), hiDescText)
        engineLanguage = AppLanguage.ENGLISH_US
        composeRule.waitForIdle()

        // Switch mode to Dual engine via "Select default engine" dropdown -> White & Black pickers + descriptions appear.
        composeRule.onNodeWithTag("engine_mode_dropdown").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_mode_dual").performClick()
        composeRule.waitForIdle()
        assertTrue(separateEnginesEnabled)
        composeRule.onNodeWithTag("engine_default_dropdown").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_single_description").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_stockfish_licence").assertDoesNotExist()

        val whiteDropNode = composeRule.onNodeWithTag("engine_white_dropdown").fetchSemanticsNode()
        val blackDropNode = composeRule.onNodeWithTag("engine_black_dropdown").fetchSemanticsNode()
        assertNull(whiteDropNode.config.getOrNull(SemanticsProperties.ContentDescription))
        assertNull(blackDropNode.config.getOrNull(SemanticsProperties.ContentDescription))
        assertTrue(composeRule.onNodeWithTag("engine_white_description").fetchSemanticsNode()
            .config.contains(SemanticsProperties.Heading))
        assertTrue(composeRule.onNodeWithTag("engine_black_description").fetchSemanticsNode()
            .config.contains(SemanticsProperties.Heading))

        val expandedStops = collectFocusStops(composeRule.onRoot().fetchSemanticsNode())
        val dualModeIdx = expandedStops.indexOf("engine_mode_dropdown")
        val whiteDropIdx = expandedStops.indexOf("engine_white_dropdown")
        val whiteDescIdx = expandedStops.indexOf("engine_white_description")
        val blackDropIdx = expandedStops.indexOf("engine_black_dropdown")
        val blackDescIdx = expandedStops.indexOf("engine_black_description")
        assertTrue(
            "Dual mode focus order must be mode -> white -> white desc -> black -> black desc: $expandedStops",
            dualModeIdx >= 0 && whiteDropIdx > dualModeIdx && whiteDescIdx == whiteDropIdx + 1 &&
                blackDropIdx > whiteDescIdx && blackDescIdx == blackDropIdx + 1
        )

        // Choose Strong for both sides first, then Classic for White.
        composeRule.onNodeWithTag("engine_white_dropdown").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_white_strong").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_black_dropdown").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_black_strong").performClick()
        composeRule.waitForIdle()
        assertEquals(EngineChoice.STRONG, whiteEngine)
        assertEquals(EngineChoice.STRONG, blackEngine)

        composeRule.onNodeWithTag("engine_white_dropdown").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_white_classic").performClick()
        composeRule.waitForIdle()
        assertEquals(EngineChoice.CLASSIC, whiteEngine)

        // Back button returns to Settings displaying per-side summary subtitle.
        composeRule.onNodeWithTag("engine_settings_back").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(backFromEngineSettings)
        val updatedBtnText = composeRule.onNodeWithTag("settings_engine_settings").performScrollTo()
            .fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text } ?: emptyList()
        assertTrue(
            "Settings button must show White & Black engines when separate mode is on: $updatedBtnText",
            updatedBtnText.contains("White: Classic engine, Black: Strong engine")
        )

        // 3. DemoSetupScreen: shows per-side engine dropdowns alongside side, level, Start game, patterns.
        screenMode = "demo"
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("demo_white_engine_dropdown").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("demo_black_engine_dropdown").performScrollTo().assertIsDisplayed()

        val demoStops = collectFocusStops(composeRule.onRoot().fetchSemanticsNode())
        val whiteEngineIdx = demoStops.indexOf("demo_white_engine_dropdown")
        val whiteLevelIdx = demoStops.indexOf("demo_white_level_dropdown")
        val blackEngineIdx = demoStops.indexOf("demo_black_engine_dropdown")
        val blackLevelIdx = demoStops.indexOf("demo_black_level_dropdown")
        val startIdx = demoStops.indexOf("demo_start_button")
        assertTrue(
            "Expected White engine, White level, Black engine, Black level, and Start button in demo stops: $demoStops",
            whiteEngineIdx >= 0 && whiteLevelIdx > whiteEngineIdx &&
                blackEngineIdx > whiteLevelIdx && blackLevelIdx > blackEngineIdx && startIdx > blackLevelIdx
        )
    }

    @Test
    fun demoSetupScreenAlwaysStaysInEnglishEvenWhenLanguageIsHindi() {
        composeRule.setContent {
            DemoSetupScreen(
                selectedSide = PieceColor.WHITE,
                whiteEngine = EngineChoice.LEELA,
                blackEngine = EngineChoice.CLASSIC,
                whiteLevel = 3,
                blackLevel = 4,
                whiteStockfishRating = 1500,
                blackStockfishRating = 1500,
                whiteMaiaRating = 1500,
                blackMaiaRating = 1500,
                whiteLeelaLevel = 2,
                blackLeelaLevel = 2,
                leelaNetworkInstalled = false,
                leelaDownload = LeelaDownloadState(LeelaNetwork.SMALL, progress = 0.5f),
                selectedLanguage = AppLanguage.HINDI,
                onSelectSide = {},
                onSelectWhiteLevel = {},
                onSelectBlackLevel = {},
                onWhiteStockfishRatingChange = {},
                onBlackStockfishRatingChange = {},
                onWhiteMaiaRatingChange = {},
                onBlackMaiaRatingChange = {},
                onStartDemo = {},
                onStartPatternDemo = {},
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("White engine").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Black engine").performScrollTo().assertIsDisplayed()
        val whiteLeelaSlider = composeRule.onNodeWithTag("demo_white_leela_level_slider")
        whiteLeelaSlider.performScrollTo().assertIsDisplayed()
        whiteLeelaSlider.assertContentDescriptionEquals("White Leela level")
        assertEquals(
            "Level 2, 100 nodes, 1000 ms",
            whiteLeelaSlider.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)
        )
        composeRule.onNodeWithTag("demo_leela_network_status").assertDoesNotExist()
        composeRule.onNodeWithTag("demo_leela_network_card").assertDoesNotExist()
        composeRule.onNodeWithText("सफेद इंजन").assertDoesNotExist()
        composeRule.onNodeWithText("काला इंजन").assertDoesNotExist()
    }

    @Test
    fun stockfishRowAppearsThirdInAllEnginePickersWithNameThenSummaryAndSettingsShowsLicence() {
        assertEquals("Stockfish", ChessStrings.engineName(EngineChoice.STOCKFISH, AppLanguage.ENGLISH_US))
        assertEquals("Stockfish", ChessStrings.engineName(EngineChoice.STOCKFISH, AppLanguage.HINDI))
        assertEquals(EngineChoice.STOCKFISH.summary, ChessStrings.engineSummary(EngineChoice.STOCKFISH, AppLanguage.HINDI))
        assertTrue(ChessStrings.stockfishFallbackAnnouncement(AppLanguage.ENGLISH_US).contains("Stockfish"))
        assertTrue(ChessStrings.stockfishFallbackAnnouncement(AppLanguage.HINDI).contains("स्टॉकफ़िश"))

        var defaultEngine by mutableStateOf(EngineChoice.CLASSIC)
        var separateEnginesEnabled by mutableStateOf(false)
        var whiteEngine by mutableStateOf(EngineChoice.CLASSIC)
        var blackEngine by mutableStateOf(EngineChoice.STRONG)
        var screenMode by mutableStateOf("settings")

        composeRule.setContent {
            if (screenMode == "settings") {
                SettingsScreen(
                    defaultEngine = defaultEngine,
                    separateEnginesEnabled = separateEnginesEnabled,
                    whiteEngineChoice = whiteEngine,
                    blackEngineChoice = blackEngine,
                    onOpenAnnouncementSettings = {},
                    onOpenSoundSettings = {},
                    onOpenEngineSettings = { screenMode = "engine" },
                    onBack = {}
                )
            } else {
                EngineSettingsScreen(
                    selectedEngine = defaultEngine,
                    separateEnginesEnabled = separateEnginesEnabled,
                    selectedWhiteEngine = whiteEngine,
                    selectedBlackEngine = blackEngine,
                    language = AppLanguage.ENGLISH_US,
                    onSelectEngine = { defaultEngine = it },
                    onToggleSeparateEngines = { separateEnginesEnabled = it },
                    onSelectWhiteEngine = { whiteEngine = it },
                    onSelectBlackEngine = { blackEngine = it },
                    onBack = { screenMode = "settings" }
                )
            }
        }
        composeRule.waitForIdle()

        // Settings must NOT show Stockfish GPLv3 licence line anymore.
        composeRule.onNodeWithTag("settings_stockfish_licence").assertDoesNotExist()
        composeRule.onNodeWithText("Stockfish 19, GPLv3 licence, stockfishchess.org").assertDoesNotExist()

        // Open EngineSettingsScreen
        composeRule.onNodeWithTag("settings_engine_settings").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Verify Single-mode engine picker has Classic, Strong, Stockfish (3rd row), each reading name+summary once.
        composeRule.onNodeWithTag("engine_default_dropdown").performClick()
        composeRule.waitForIdle()

        val classicRow = composeRule.onNodeWithTag("engine_default_classic").fetchSemanticsNode()
        val strongRow = composeRule.onNodeWithTag("engine_default_strong").fetchSemanticsNode()
        val stockfishRow = composeRule.onNodeWithTag("engine_default_stockfish").fetchSemanticsNode()
        assertTrue("Row must merge descendants so TalkBack reads name+summary once", stockfishRow.config.isMergingSemanticsOfDescendants)
        assertNull("Picker row must not duplicate name via contentDescription",
            stockfishRow.config.getOrNull(SemanticsProperties.ContentDescription))
        val stockfishTexts = stockfishRow.config.getOrNull(SemanticsProperties.Text)?.map { it.text } ?: emptyList()
        assertEquals(
            listOf("Stockfish", "The full Stockfish engine. The strongest engine in the app."),
            stockfishTexts
        )
        assertTrue(stockfishRow.boundsInRoot.top >= strongRow.boundsInRoot.bottom)
        assertTrue(strongRow.boundsInRoot.top >= classicRow.boundsInRoot.bottom)

        composeRule.onNodeWithTag("engine_default_stockfish").performClick()
        composeRule.waitForIdle()
        assertEquals(EngineChoice.STOCKFISH, defaultEngine)
        composeRule.onNodeWithTag("engine_stockfish_licence").performScrollTo().assertIsDisplayed()
        val singleStops = collectFocusStops(composeRule.onRoot().fetchSemanticsNode())
        assertEquals(
            singleStops.indexOf("engine_single_description") + 1,
            singleStops.indexOf("engine_stockfish_licence")
        )

        // Switch to Dual engine -> White and Black pickers include Stockfish 3rd row and show licence only under Stockfish.
        composeRule.onNodeWithTag("engine_mode_dropdown").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_mode_dual").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_white_stockfish_licence").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_black_stockfish_licence").assertDoesNotExist()

        composeRule.onNodeWithTag("engine_white_dropdown").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_white_stockfish").performClick()
        composeRule.waitForIdle()
        assertEquals(EngineChoice.STOCKFISH, whiteEngine)
        composeRule.onNodeWithTag("engine_white_stockfish_licence").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("engine_black_stockfish_licence").assertDoesNotExist()

        composeRule.onNodeWithTag("engine_black_dropdown").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_black_stockfish").performClick()
        composeRule.waitForIdle()
        assertEquals(EngineChoice.STOCKFISH, blackEngine)
        composeRule.onNodeWithTag("engine_black_stockfish_licence").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun maiaRowAppearsFourthInAllEnginePickersWithEnglishNameAndSummary() {
        var defaultEngine by mutableStateOf(EngineChoice.CLASSIC)
        var separateEnginesEnabled by mutableStateOf(false)
        var whiteEngine by mutableStateOf(EngineChoice.CLASSIC)
        var blackEngine by mutableStateOf(EngineChoice.CLASSIC)
        var appLang by mutableStateOf(AppLanguage.ENGLISH_US)

        composeRule.setContent {
            EngineSettingsScreen(
                selectedEngine = defaultEngine,
                separateEnginesEnabled = separateEnginesEnabled,
                selectedWhiteEngine = whiteEngine,
                selectedBlackEngine = blackEngine,
                language = appLang,
                onSelectEngine = { defaultEngine = it },
                onToggleSeparateEngines = { separateEnginesEnabled = it },
                onSelectWhiteEngine = { whiteEngine = it },
                onSelectBlackEngine = { blackEngine = it },
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        // Classic/Strong show no licence lines.
        composeRule.onNodeWithTag("engine_maia_licence").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_white_maia_licence").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_black_maia_licence").assertDoesNotExist()

        // Single mode picker lists Classic, Strong, Stockfish, Maia in order.
        composeRule.onNodeWithTag("engine_default_dropdown").performClick()
        composeRule.waitForIdle()

        val classicRow = composeRule.onNodeWithTag("engine_default_classic").fetchSemanticsNode()
        val strongRow = composeRule.onNodeWithTag("engine_default_strong").fetchSemanticsNode()
        val stockfishRow = composeRule.onNodeWithTag("engine_default_stockfish").fetchSemanticsNode()
        val maiaRow = composeRule.onNodeWithTag("engine_default_maia").fetchSemanticsNode()

        assertTrue(strongRow.boundsInRoot.top >= classicRow.boundsInRoot.bottom)
        assertTrue(stockfishRow.boundsInRoot.top >= strongRow.boundsInRoot.bottom)
        assertTrue(maiaRow.boundsInRoot.top >= stockfishRow.boundsInRoot.bottom)

        assertTrue(maiaRow.config.isMergingSemanticsOfDescendants)
        assertNull(maiaRow.config.getOrNull(SemanticsProperties.ContentDescription))
        val maiaEnglishTexts = maiaRow.config.getOrNull(SemanticsProperties.Text)?.map { it.text }
        assertEquals(
            listOf("Maia", "Plays like a human at the rating you choose. Needs a downloaded model."),
            maiaEnglishTexts
        )

        composeRule.onNodeWithTag("engine_default_maia").performClick()
        composeRule.waitForIdle()
        assertEquals(EngineChoice.MAIA, defaultEngine)

        composeRule.onNodeWithTag("engine_maia_licence").performScrollTo().assertIsDisplayed()
        val licenceText = composeRule.onNodeWithTag("engine_maia_licence")
            .fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text }
        assertEquals(listOf(ChessStrings.MAIA_LICENCE_LINE), licenceText)

        // Single mode swipe order: dropdown -> description -> licence -> white Maia slider -> black Maia slider -> model row.
        val singleStops = collectFocusStops(composeRule.onRoot().fetchSemanticsNode())
        val dropIdx = singleStops.indexOf("engine_default_dropdown")
        val descIdx = singleStops.indexOf("engine_single_description")
        val licIdx = singleStops.indexOf("engine_maia_licence")
        val whiteMaiaIdx = singleStops.indexOf("engine_white_maia_rating_slider")
        val blackMaiaIdx = singleStops.indexOf("engine_black_maia_rating_slider")
        val modelIdx = singleStops.indexOf("engine_maia_model_row")
        assertTrue(
            "Single Maia swipe order invalid: $singleStops",
            dropIdx >= 0 && descIdx == dropIdx + 1 && licIdx == descIdx + 1 &&
                whiteMaiaIdx == licIdx + 1 && blackMaiaIdx == whiteMaiaIdx + 1 && modelIdx == blackMaiaIdx + 1
        )

        // Same English name, summary, and licence in Hindi.
        appLang = AppLanguage.HINDI
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_default_dropdown").performClick()
        composeRule.waitForIdle()
        val maiaHindiTexts = composeRule.onNodeWithTag("engine_default_maia")
            .fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text }
        assertEquals(maiaEnglishTexts, maiaHindiTexts)
        composeRule.onNodeWithTag("engine_default_maia").performClick()
        composeRule.waitForIdle()
        assertEquals(
            listOf(ChessStrings.MAIA_LICENCE_LINE),
            composeRule.onNodeWithTag("engine_maia_licence")
                .fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text }
        )

        // Dual mode pickers also include Maia 4th and show licence only under sides choosing Maia.
        separateEnginesEnabled = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_white_maia_licence").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_black_maia_licence").assertDoesNotExist()

        composeRule.onNodeWithTag("engine_white_dropdown").performScrollTo().performClick()
        composeRule.waitForIdle()
        val wStockfish = composeRule.onNodeWithTag("engine_white_stockfish").fetchSemanticsNode()
        val wMaia = composeRule.onNodeWithTag("engine_white_maia").fetchSemanticsNode()
        assertTrue(wMaia.boundsInRoot.top >= wStockfish.boundsInRoot.bottom)
        composeRule.onNodeWithTag("engine_white_maia").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_white_maia_licence").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("engine_black_maia_licence").assertDoesNotExist()

        composeRule.onNodeWithTag("engine_black_dropdown").performScrollTo().performClick()
        composeRule.waitForIdle()
        val bStockfish = composeRule.onNodeWithTag("engine_black_stockfish").fetchSemanticsNode()
        val bMaia = composeRule.onNodeWithTag("engine_black_maia").fetchSemanticsNode()
        assertTrue(bMaia.boundsInRoot.top >= bStockfish.boundsInRoot.bottom)
        composeRule.onNodeWithTag("engine_black_maia").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_black_maia_licence").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun engineSettingsScreenShowsMaiaModelRowOnlyWhenMaiaIsChosen() {
        var defaultEngine by mutableStateOf(EngineChoice.CLASSIC)
        var separateEngines by mutableStateOf(false)
        var whiteEngine by mutableStateOf(EngineChoice.CLASSIC)
        var blackEngine by mutableStateOf(EngineChoice.CLASSIC)
        var downloadedModels by mutableStateOf(emptySet<MaiaModel>())
        var activeModelId by mutableStateOf("")
        var maiaDownload by mutableStateOf<MaiaDownloadState?>(null)
        var openedMaiaCount by mutableIntStateOf(0)

        composeRule.setContent {
            EngineSettingsScreen(
                selectedEngine = defaultEngine,
                separateEnginesEnabled = separateEngines,
                selectedWhiteEngine = whiteEngine,
                selectedBlackEngine = blackEngine,
                downloadedMaiaModels = downloadedModels,
                maiaActiveModelId = activeModelId,
                maiaDownload = maiaDownload,
                language = AppLanguage.ENGLISH_US,
                onSelectEngine = { defaultEngine = it },
                onToggleSeparateEngines = { separateEngines = it },
                onSelectWhiteEngine = { whiteEngine = it },
                onSelectBlackEngine = { blackEngine = it },
                onOpenMaiaModel = { openedMaiaCount++ },
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        // Classic, Strong, Stockfish in Single mode show no Maia model row.
        for (choice in listOf(EngineChoice.CLASSIC, EngineChoice.STRONG, EngineChoice.STOCKFISH)) {
            defaultEngine = choice
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("engine_maia_model_row").assertDoesNotExist()
        }

        // Single mode with Maia shows all 4 row states cleanly.
        defaultEngine = EngineChoice.MAIA
        composeRule.waitForIdle()
        val rowNode = composeRule.onNodeWithTag("engine_maia_model_row")
        rowNode.performScrollTo().assertIsDisplayed()
        assertEquals(Role.Button, rowNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        assertEquals(
            listOf("Maia model, no model downloaded"),
            rowNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text }
        )

        downloadedModels = setOf(MaiaModel.M23)
        activeModelId = MaiaModel.M23.id
        composeRule.waitForIdle()
        assertEquals(
            listOf("Maia model, 23M in use"),
            rowNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text }
        )

        maiaDownload = MaiaDownloadState(MaiaModel.M79, 0.45f)
        composeRule.waitForIdle()
        assertEquals(
            listOf("Maia model, downloading 79M, 45 percent"),
            rowNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text }
        )

        maiaDownload = null
        activeModelId = ""
        composeRule.waitForIdle()
        assertEquals(
            listOf("Maia model, no model in use"),
            rowNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text }
        )

        rowNode.performClick()
        assertEquals(1, openedMaiaCount)

        // Dual mode with Classic / Strong / Stockfish shows no Maia row; Maia only on White shows it last.
        separateEngines = true
        whiteEngine = EngineChoice.STOCKFISH
        blackEngine = EngineChoice.STRONG
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_maia_model_row").assertDoesNotExist()

        whiteEngine = EngineChoice.MAIA
        blackEngine = EngineChoice.CLASSIC
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_maia_model_row").performScrollTo().assertIsDisplayed()
        val dualStops = collectFocusStops(composeRule.onRoot().fetchSemanticsNode())
        assertEquals("engine_maia_model_row", dualStops.last())
        val wDrop = dualStops.indexOf("engine_white_dropdown")
        val wMaia = dualStops.indexOf("engine_white_maia_rating_slider")
        val wDesc = dualStops.indexOf("engine_white_description")
        val wLic = dualStops.indexOf("engine_white_maia_licence")
        val bHeading = dualStops.indexOf("Black engine")
        val bDrop = dualStops.indexOf("engine_black_dropdown")
        val bDesc = dualStops.indexOf("engine_black_description")
        val modelStop = dualStops.indexOf("engine_maia_model_row")
        assertTrue(
            "Dual Maia focus order invalid: $dualStops",
            wDrop >= 0 && wMaia == wDrop + 1 && wDesc == wMaia + 1 && wLic == wDesc + 1 &&
                bHeading == wLic + 1 && bDrop == bHeading + 1 &&
                bDesc == bDrop + 1 && modelStop == bDesc + 1
        )
    }

    @Test
    fun maiaModelScreenListsDownloadedAndAvailableModelsInEnglish() {
        var downloadedModels by mutableStateOf(setOf(MaiaModel.M23))
        var activeModelId by mutableStateOf(MaiaModel.M23.id)

        composeRule.setContent {
            MaiaModelScreen(
                downloadedModels = downloadedModels,
                activeModelId = activeModelId,
                download = null,
                onUseModel = {},
                onDeleteModel = {},
                onDownloadModel = {},
                onCancelDownload = {},
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        // Single bottom Download model button and picker dialog are removed.
        composeRule.onNodeWithTag("maia_download_button").assertDoesNotExist()
        composeRule.onNodeWithTag("maia_download_picker_dialog").assertDoesNotExist()

        val row5m = composeRule.onNodeWithTag("maia_available_5m")
        val dl5m = composeRule.onNodeWithTag("maia_download_5m")
        val row23m = composeRule.onNodeWithTag("maia_downloaded_23m")
        val row79m = composeRule.onNodeWithTag("maia_available_79m")
        val dl79m = composeRule.onNodeWithTag("maia_download_79m")

        assertEquals(
            listOf("Maia 3, 5 million parameters, 21 MB, about a quarter of a second per move, available to download"),
            composeRule.onNodeWithText(
                "Maia 3, 5 million parameters, 21 MB, about a quarter of a second per move, available to download",
                useUnmergedTree = true
            ).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text }
        )
        assertTrue(dl5m.fetchSemanticsNode().boundsInRoot.left >= composeRule.onNodeWithText(
            "Maia 3, 5 million parameters, 21 MB, about a quarter of a second per move, available to download",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot.right - 1f)
        dl5m.assertIsEnabled()
        assertEquals(
            listOf("Download, 21 MB"),
            dl5m.fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentDescription)
        )
        assertNull(dl5m.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text))

        assertEquals(
            listOf("Maia 3, 23 million parameters, 91 MB, about half a second per move, downloaded, in use"),
            row23m.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text }
        )
        assertEquals(Role.Button, row23m.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        assertNull(row23m.fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentDescription))
        composeRule.onNodeWithTag("maia_download_23m").assertDoesNotExist()

        composeRule.onNodeWithText(
            "Maia 3, 79 million parameters, 312 MB, about one and a half seconds per move, available to download",
            useUnmergedTree = true
        ).assertExists()
        dl79m.assertIsEnabled()
        assertEquals(
            listOf("Download, 312 MB"),
            dl79m.fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentDescription)
        )
        assertNull(dl79m.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text))

        assertTrue(row23m.fetchSemanticsNode().boundsInRoot.top >= row5m.fetchSemanticsNode().boundsInRoot.bottom)
        assertTrue(row79m.fetchSemanticsNode().boundsInRoot.top >= row23m.fetchSemanticsNode().boundsInRoot.bottom)

        // When all models are downloaded, every row is downloaded and no Download buttons remain.
        downloadedModels = MaiaModel.entries.toSet()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("maia_download_5m").assertDoesNotExist()
        composeRule.onNodeWithTag("maia_download_23m").assertDoesNotExist()
        composeRule.onNodeWithTag("maia_download_79m").assertDoesNotExist()
        composeRule.onNodeWithTag("maia_downloaded_5m").assertExists()
        composeRule.onNodeWithTag("maia_downloaded_23m").assertExists()
        composeRule.onNodeWithTag("maia_downloaded_79m").assertExists()
    }

    @Test
    fun maiaRowDownloadButtonStartsDownloadDirectlyAndShowsProgressAndCancel() {
        var download by mutableStateOf<MaiaDownloadState?>(null)
        val downloadCalls = mutableListOf<MaiaModel>()
        var cancelCalls by mutableIntStateOf(0)

        composeRule.setContent {
            MaiaModelScreen(
                downloadedModels = emptySet(),
                activeModelId = "",
                download = download,
                onUseModel = {},
                onDeleteModel = {},
                onDownloadModel = { downloadCalls.add(it) },
                onCancelDownload = { cancelCalls++ },
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("maia_download_button").assertDoesNotExist()
        composeRule.onNodeWithTag("maia_download_picker_dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("maia_download_progress").assertDoesNotExist()
        composeRule.onNodeWithTag("maia_cancel_download").assertDoesNotExist()

        composeRule.onNodeWithTag("maia_download_5m").assertIsEnabled()
        val dl23m = composeRule.onNodeWithTag("maia_download_23m").assertIsEnabled()
        assertEquals(
            listOf("Download, 91 MB"),
            dl23m.fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentDescription)
        )
        assertNull(dl23m.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text))
        composeRule.onNodeWithTag("maia_download_79m").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals(listOf(MaiaModel.M79), downloadCalls)

        download = MaiaDownloadState(MaiaModel.M79, 0.45f)
        composeRule.waitForIdle()

        val progressNode = composeRule.onNodeWithTag("maia_download_progress").fetchSemanticsNode()
        assertEquals(
            listOf("Downloading 79M, 45 percent"),
            progressNode.config.getOrNull(SemanticsProperties.Text)?.map { it.text }
        )
        assertEquals(
            "Downloading 79M, 45 percent",
            progressNode.config.getOrNull(SemanticsProperties.StateDescription)
        )
        composeRule.onNodeWithTag("maia_download_5m").assertIsNotEnabled()
        composeRule.onNodeWithTag("maia_download_23m").assertIsNotEnabled()
        composeRule.onNodeWithTag("maia_download_79m").assertIsNotEnabled()

        composeRule.onNodeWithTag("maia_cancel_download").performScrollTo().performClick()
        assertEquals(1, cancelCalls)
    }

    @Test
    fun maiaModelActionsPopupOffersUseDeleteCancelAndUsesModel() {
        var downloadedModels by mutableStateOf(setOf(MaiaModel.M23, MaiaModel.M79))
        var activeModelId by mutableStateOf(MaiaModel.M23.id)
        val useCalls = mutableListOf<MaiaModel>()
        val deleteCalls = mutableListOf<MaiaModel>()

        composeRule.setContent {
            MaiaModelScreen(
                downloadedModels = downloadedModels,
                activeModelId = activeModelId,
                download = null,
                onUseModel = {
                    useCalls.add(it)
                    activeModelId = it.id
                },
                onDeleteModel = { deleteCalls.add(it) },
                onDownloadModel = {},
                onCancelDownload = {},
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        // Tapping downloaded 79M row opens actions popup.
        composeRule.onNodeWithTag("maia_downloaded_79m").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("maia_model_actions_dialog").assertIsDisplayed()
        val titleNode = composeRule.onNodeWithTag("maia_model_actions_title").fetchSemanticsNode()
        assertEquals(listOf(MaiaModel.M79.rowLine), titleNode.config.getOrNull(SemanticsProperties.Text)?.map { it.text })
        assertTrue(titleNode.config.contains(SemanticsProperties.Heading))

        val useNode = composeRule.onNodeWithTag("maia_use_model").fetchSemanticsNode()
        val delNode = composeRule.onNodeWithTag("maia_delete_model").fetchSemanticsNode()
        val cancelNode = composeRule.onNodeWithTag("maia_cancel_model_actions").fetchSemanticsNode()
        assertEquals(listOf("Use this model"), useNode.config.getOrNull(SemanticsProperties.Text)?.map { it.text })
        assertEquals(listOf("Delete model"), delNode.config.getOrNull(SemanticsProperties.Text)?.map { it.text })
        assertEquals(listOf("Cancel"), cancelNode.config.getOrNull(SemanticsProperties.Text)?.map { it.text })
        assertTrue(useNode.boundsInRoot.top >= titleNode.boundsInRoot.bottom)
        assertTrue(delNode.boundsInRoot.top >= useNode.boundsInRoot.bottom)
        assertTrue(cancelNode.boundsInRoot.top >= delNode.boundsInRoot.bottom)

        // Cancel closes without calling use or delete.
        composeRule.onNodeWithTag("maia_cancel_model_actions").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("maia_model_actions_dialog").assertDoesNotExist()
        assertTrue(useCalls.isEmpty())
        assertTrue(deleteCalls.isEmpty())

        // Use this model switches active model and closes dialog.
        composeRule.onNodeWithTag("maia_downloaded_79m").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("maia_use_model").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("maia_model_actions_dialog").assertDoesNotExist()
        assertEquals(listOf(MaiaModel.M79), useCalls)
        assertEquals(
            listOf("${MaiaModel.M79.rowLine}, downloaded, in use"),
            composeRule.onNodeWithTag("maia_downloaded_79m")
                .fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text }
        )

        // Delete model invokes delete callback and closes dialog.
        composeRule.onNodeWithTag("maia_downloaded_79m").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("maia_delete_model").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("maia_model_actions_dialog").assertDoesNotExist()
        assertEquals(listOf(MaiaModel.M79), deleteCalls)
    }

    @Test
    fun maiaRatingsStopsAndModelTableAreExact() {
        val expectedStops = (0..20).map { 600 + it * 100 }
        assertEquals(21, MaiaRatings.STOPS.size)
        assertEquals(expectedStops, MaiaRatings.STOPS)
        assertEquals(1500, MaiaRatings.DEFAULT_RATING)
        assertEquals(20, MaiaRatings.MAX_INDEX)
        assertEquals(19, MaiaRatings.SLIDER_STEPS)

        assertEquals(1500, MaiaRatings.normalize(null))
        assertEquals(1500, MaiaRatings.normalize(1550))
        for ((idx, stop) in expectedStops.withIndex()) {
            assertEquals(stop, MaiaRatings.normalize(stop))
            assertEquals(idx, MaiaRatings.indexFor(stop))
            assertEquals(stop, MaiaRatings.ratingForIndex(idx))
        }

        assertEquals(listOf(MaiaModel.M5, MaiaModel.M23, MaiaModel.M79), MaiaModel.entries)
        assertEquals("maia3-5m", MaiaModel.M5.id)
        assertEquals("5M", MaiaModel.M5.label)
        assertEquals(21, MaiaModel.M5.megabytes)
        assertEquals(20_968_519L, MaiaModel.M5.byteSize)
        assertEquals("https://huggingface.co/bqrio/maia3-onnx/resolve/main/maia3-5m.fp32.onnx", MaiaModel.M5.url)

        assertEquals("maia3-23m", MaiaModel.M23.id)
        assertEquals("23M", MaiaModel.M23.label)
        assertEquals(91, MaiaModel.M23.megabytes)
        assertEquals(91_018_126L, MaiaModel.M23.byteSize)
        assertEquals("https://huggingface.co/bqrio/maia3-onnx/resolve/main/maia3-23m.fp32.onnx", MaiaModel.M23.url)

        assertEquals("maia3-79m", MaiaModel.M79.id)
        assertEquals("79M", MaiaModel.M79.label)
        assertEquals(312, MaiaModel.M79.megabytes)
        assertEquals(311_720_935L, MaiaModel.M79.byteSize)
        assertEquals("https://huggingface.co/bqrio/maia3-onnx/resolve/main/maia3-79m.fp32.onnx", MaiaModel.M79.url)
    }

    @Test
    fun stockfishRatingsStopsStorageAndUciConfigAreExact() {
        val expectedStops = listOf(
            1320, 1400, 1500, 1600, 1700, 1800, 1900, 2000, 2100, 2200,
            2300, 2400, 2500, 2600, 2700, 2800, 2900, 3000, 3100, 3190
        )
        assertEquals(expectedStops, StockfishRatings.STOPS)
        assertEquals(1320, StockfishRatings.DEFAULT_RATING)
        assertEquals(18, StockfishRatings.SLIDER_STEPS)
        assertEquals(1320, StockfishRatings.normalize(null))
        assertEquals(1320, StockfishRatings.normalize(1550))
        assertEquals(1320, StockfishRatings.normalize(4000))
        assertEquals(0, StockfishRatings.indexFor(null))
        assertEquals(0, StockfishRatings.indexFor(999))
        assertEquals(19, StockfishRatings.indexFor(3190))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("accessible_chess_settings", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val fresh = SettingsStorage(context)
        assertEquals(1320, fresh.loadVsComputerStockfishRating())
        assertEquals(1320, fresh.loadWhiteStockfishRating())
        assertEquals(1320, fresh.loadBlackStockfishRating())
        assertEquals(1, fresh.loadDemoWhiteLevel())
        assertEquals(1, fresh.loadDemoBlackLevel())

        // Invalid stored value defaults to 1320.
        prefs.edit()
            .putInt("vs_computer_stockfish_rating", 1555)
            .putInt("white_stockfish_rating", 500)
            .putInt("black_stockfish_rating", 9999)
            .commit()
        assertEquals(1320, fresh.loadVsComputerStockfishRating())
        assertEquals(1320, fresh.loadWhiteStockfishRating())
        assertEquals(1320, fresh.loadBlackStockfishRating())

        // Persist independent rating preferences and demo levels across reload.
        fresh.saveVsComputerStockfishRating(2100)
        fresh.saveWhiteStockfishRating(1600)
        fresh.saveBlackStockfishRating(3190)
        fresh.saveDemoWhiteLevel(4)
        fresh.saveDemoBlackLevel(8)

        val reloaded = SettingsStorage(context)
        assertEquals(2100, reloaded.loadVsComputerStockfishRating())
        assertEquals(1600, reloaded.loadWhiteStockfishRating())
        assertEquals(3190, reloaded.loadBlackStockfishRating())
        assertEquals(4, reloaded.loadDemoWhiteLevel())
        assertEquals(8, reloaded.loadDemoBlackLevel())

        // UCI config: <= 1600 uses 400ms, > 1600 uses 800ms.
        val cfg1320 = StockfishMoveEngine.ratingUciConfig(1320)
        assertEquals(400L, cfg1320.second)
        assertTrue(cfg1320.first.contains("setoption name UCI_LimitStrength value true"))
        assertTrue(cfg1320.first.contains("setoption name UCI_Elo value 1320"))

        val cfg1600 = StockfishMoveEngine.ratingUciConfig(1600)
        assertEquals(400L, cfg1600.second)
        assertTrue(cfg1600.first.contains("setoption name UCI_Elo value 1600"))

        val cfg1700 = StockfishMoveEngine.ratingUciConfig(1700)
        assertEquals(800L, cfg1700.second)
        assertTrue(cfg1700.first.contains("setoption name UCI_Elo value 1700"))

        val cfg3190 = StockfishMoveEngine.ratingUciConfig(3190)
        assertEquals(800L, cfg3190.second)
        assertTrue(cfg3190.first.contains("setoption name UCI_Elo value 3190"))

        // Existing presets and demo configs remain unchanged.
        assertEquals(300L, StockfishMoveEngine.vsComputerUciConfig(AiDifficulty.EASY).second)
        assertEquals(600L, StockfishMoveEngine.vsComputerUciConfig(AiDifficulty.MEDIUM).second)
        assertEquals(1000L, StockfishMoveEngine.vsComputerUciConfig(AiDifficulty.HARD).second)
        assertEquals(400L, StockfishMoveEngine.demoUciConfig(4).second)
    }

    @Test
    fun vsComputerSetupScreenShowsCheckboxAndRatingSliderConditionallyWithAccessibleSemantics() {
        var humanColor by mutableStateOf(PieceColor.WHITE)
        var difficulty by mutableStateOf(AiDifficulty.MEDIUM)
        var separateEngines by mutableStateOf(false)
        var defaultEngine by mutableStateOf(EngineChoice.CLASSIC)
        var whiteEngine by mutableStateOf(EngineChoice.CLASSIC)
        var blackEngine by mutableStateOf(EngineChoice.STOCKFISH)
        var stockfishRating by mutableIntStateOf(StockfishRatings.DEFAULT_RATING)

        composeRule.setContent {
            val opponent = ChessUiState(
                defaultEngine = defaultEngine,
                separateEnginesEnabled = separateEngines,
                whiteEngineChoice = whiteEngine,
                blackEngineChoice = blackEngine,
                setupHumanColor = humanColor
            ).effectiveVsComputerEngine(humanColor)
            VsComputerSetupScreen(
                selectedColor = humanColor,
                selectedDifficulty = difficulty,
                effectiveOpponentEngine = opponent,
                stockfishRating = stockfishRating,
                onSelectColor = { humanColor = it },
                onSelectDifficulty = { difficulty = it },
                onStockfishRatingChange = { stockfishRating = it },
                onStart = {},
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        // 1. Classic in Single mode: no checkbox, no slider, presets shown.
        composeRule.onNodeWithTag("setup_rating_slider_checkbox").assertDoesNotExist()
        composeRule.onNodeWithTag("setup_stockfish_rating_slider").assertDoesNotExist()
        composeRule.onNodeWithText("Choose difficulty").assertIsDisplayed()
        composeRule.onNodeWithTag("setup_difficulty_easy").assertIsDisplayed()

        // 2. Single mode Strong: still no checkbox or slider, presets shown.
        defaultEngine = EngineChoice.STRONG
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("setup_rating_slider_checkbox").assertDoesNotExist()
        composeRule.onNodeWithTag("setup_stockfish_rating_slider").assertDoesNotExist()
        composeRule.onNodeWithText("Choose difficulty").assertIsDisplayed()

        // 3. Single mode Stockfish: no checkbox, no presets, Stockfish rating slider appears immediately at 1320.
        defaultEngine = EngineChoice.STOCKFISH
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("setup_rating_slider_checkbox").assertDoesNotExist()
        composeRule.onNodeWithText("Choose difficulty").assertDoesNotExist()
        composeRule.onNodeWithTag("setup_difficulty_easy").assertDoesNotExist()
        composeRule.onNodeWithTag("setup_difficulty_medium").assertDoesNotExist()
        composeRule.onNodeWithTag("setup_difficulty_hard").assertDoesNotExist()

        val sliderNode = composeRule.onNodeWithTag("setup_stockfish_rating_slider")
        sliderNode.performScrollTo().assertIsDisplayed()
        sliderNode.assertContentDescriptionEquals("Stockfish rating")
        assertEquals("1320", sliderNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription))

        val stops = collectFocusStops(composeRule.onRoot().fetchSemanticsNode())
        val blackSideIdx = stops.indexOf("setup_side_black")
        val engineDropIdx = stops.indexOf("setup_engine_dropdown")
        val sliderIdx = stops.indexOf("setup_stockfish_rating_slider")
        val startIdx = stops.indexOf("setup_start_game")
        assertTrue(
            "Focus order must go side -> engine dropdown -> slider -> start without checkbox or duplicate label stop: $stops",
            blackSideIdx >= 0 && engineDropIdx > blackSideIdx &&
                sliderIdx == engineDropIdx + 1 && startIdx == sliderIdx + 1
        )

        // Step slider up through discrete stops & clamp at ends.
        sliderNode.performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        composeRule.waitForIdle()
        assertEquals(1400, stockfishRating)
        assertEquals("1400", sliderNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription))

        sliderNode.performSemanticsAction(SemanticsActions.SetProgress) { it(19f) }
        composeRule.waitForIdle()
        assertEquals(3190, stockfishRating)
        assertEquals("3190", sliderNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription))

        sliderNode.performSemanticsAction(SemanticsActions.SetProgress) { it(25f) }
        composeRule.waitForIdle()
        assertEquals(3190, stockfishRating)

        // 4. Dual engine mode: White = Classic, Black = Stockfish.
        // Human = White -> opponent Black (Stockfish) -> slider at saved 3190, no checkbox.
        separateEngines = true
        humanColor = PieceColor.WHITE
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("setup_rating_slider_checkbox").assertDoesNotExist()
        composeRule.onNodeWithTag("setup_stockfish_rating_slider").assertIsDisplayed()

        // Human switches to Black -> opponent White (Classic) -> slider hides without wiping state!
        composeRule.onNodeWithTag("setup_side_black").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(PieceColor.BLACK, humanColor)
        composeRule.onNodeWithTag("setup_rating_slider_checkbox").assertDoesNotExist()
        composeRule.onNodeWithTag("setup_stockfish_rating_slider").assertDoesNotExist()
        composeRule.onNodeWithText("Choose difficulty").assertIsDisplayed()
        assertEquals("Saved rating must stay 3190 when hidden", 3190, stockfishRating)
        assertEquals(AiDifficulty.MEDIUM, difficulty)

        // Switch human back to White -> saved rating 3190 returns intact.
        composeRule.onNodeWithTag("setup_side_white").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("setup_rating_slider_checkbox").assertDoesNotExist()
        assertEquals(
            "3190",
            composeRule.onNodeWithTag("setup_stockfish_rating_slider").fetchSemanticsNode()
                .config.getOrNull(SemanticsProperties.StateDescription)
        )
    }

    @Test
    fun engineSettingsScreenShowsDualModeWhiteAndBlackStockfishRatingSlidersCleanly() {
        var defaultEngine by mutableStateOf(EngineChoice.CLASSIC)
        var separateEngines by mutableStateOf(true)
        var whiteEngine by mutableStateOf(EngineChoice.STOCKFISH)
        var blackEngine by mutableStateOf(EngineChoice.STOCKFISH)
        var whiteRating by mutableIntStateOf(1320)
        var blackRating by mutableIntStateOf(1320)

        composeRule.setContent {
            EngineSettingsScreen(
                selectedEngine = defaultEngine,
                separateEnginesEnabled = separateEngines,
                selectedWhiteEngine = whiteEngine,
                selectedBlackEngine = blackEngine,
                whiteStockfishRating = whiteRating,
                blackStockfishRating = blackRating,
                language = AppLanguage.HINDI,
                onSelectEngine = { defaultEngine = it },
                onToggleSeparateEngines = { separateEngines = it },
                onSelectWhiteEngine = { whiteEngine = it },
                onSelectBlackEngine = { blackEngine = it },
                onWhiteStockfishRatingChange = { whiteRating = it },
                onBlackStockfishRatingChange = { blackRating = it },
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        // 1. Dual engine with both Stockfish: no checkboxes, both sliders shown directly.
        composeRule.onNodeWithTag("engine_white_rating_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_black_rating_toggle").assertDoesNotExist()

        val whiteSlider = composeRule.onNodeWithTag("engine_white_rating_slider")
        val blackSlider = composeRule.onNodeWithTag("engine_black_rating_slider")
        whiteSlider.performScrollTo().assertIsDisplayed()
        whiteSlider.assertContentDescriptionEquals("White Stockfish rating")
        assertEquals("1320", whiteSlider.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription))
        blackSlider.performScrollTo().assertIsDisplayed()
        blackSlider.assertContentDescriptionEquals("Black Stockfish rating")
        assertEquals("1320", blackSlider.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription))

        val dualStops = collectFocusStops(composeRule.onRoot().fetchSemanticsNode())
        val wDropIdx = dualStops.indexOf("engine_white_dropdown")
        val wSliderIdx = dualStops.indexOf("engine_white_rating_slider")
        val wDescIdx = dualStops.indexOf("engine_white_description")
        val wLicIdx = dualStops.indexOf("engine_white_stockfish_licence")
        val bDropIdx = dualStops.indexOf("engine_black_dropdown")
        val bSliderIdx = dualStops.indexOf("engine_black_rating_slider")
        val bDescIdx = dualStops.indexOf("engine_black_description")
        val bLicIdx = dualStops.indexOf("engine_black_stockfish_licence")
        assertTrue(
            "Dual Stockfish focus order must match dropdown -> slider -> description -> licence: $dualStops",
            wDropIdx >= 0 && wSliderIdx == wDropIdx + 1 &&
                wDescIdx == wSliderIdx + 1 && wLicIdx == wDescIdx + 1 &&
                bDropIdx > wLicIdx && bSliderIdx == bDropIdx + 1 &&
                bDescIdx == bSliderIdx + 1 && bLicIdx == bDescIdx + 1
        )

        // 2. When Black is Classic, Black has no slider while White keeps its slider.
        blackEngine = EngineChoice.CLASSIC
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_white_rating_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_white_rating_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("engine_black_rating_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_black_rating_slider").assertDoesNotExist()

        // 3. Adjust White rating (1600), set Black back to Stockfish, adjust Black rating (2200).
        whiteSlider.performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(3f) }
        blackEngine = EngineChoice.STOCKFISH
        composeRule.waitForIdle()
        assertEquals(1600, whiteRating)

        blackSlider.performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(9f) }
        composeRule.waitForIdle()
        assertEquals(2200, blackRating)
        assertEquals(1600, whiteRating)
    }

    @Test
    fun engineSettingsScreenSingleModeWithStockfishShowsBothRatingSlidersWithoutCheckboxes() {
        var defaultEngine by mutableStateOf(EngineChoice.CLASSIC)
        var whiteRating by mutableIntStateOf(1320)
        var blackRating by mutableIntStateOf(1320)

        composeRule.setContent {
            EngineSettingsScreen(
                selectedEngine = defaultEngine,
                separateEnginesEnabled = false,
                selectedWhiteEngine = EngineChoice.CLASSIC,
                selectedBlackEngine = EngineChoice.CLASSIC,
                whiteStockfishRating = whiteRating,
                blackStockfishRating = blackRating,
                language = AppLanguage.ENGLISH_US,
                onSelectEngine = { defaultEngine = it },
                onToggleSeparateEngines = {},
                onSelectWhiteEngine = {},
                onSelectBlackEngine = {},
                onWhiteStockfishRatingChange = { whiteRating = it },
                onBlackStockfishRatingChange = { blackRating = it },
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        // Classic: no sliders and no checkboxes.
        composeRule.onNodeWithTag("engine_white_rating_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_black_rating_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_white_rating_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_black_rating_toggle").assertDoesNotExist()

        // Strong: still no sliders and no checkboxes.
        defaultEngine = EngineChoice.STRONG
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_white_rating_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_black_rating_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_white_rating_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_black_rating_toggle").assertDoesNotExist()

        // Stockfish in Single engine mode: White and Black rating sliders appear directly after licence, with no checkboxes.
        defaultEngine = EngineChoice.STOCKFISH
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_white_rating_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_black_rating_toggle").assertDoesNotExist()

        val whiteSlider = composeRule.onNodeWithTag("engine_white_rating_slider")
        val blackSlider = composeRule.onNodeWithTag("engine_black_rating_slider")
        whiteSlider.performScrollTo().assertIsDisplayed()
        whiteSlider.assertContentDescriptionEquals("White Stockfish rating")
        blackSlider.performScrollTo().assertIsDisplayed()
        blackSlider.assertContentDescriptionEquals("Black Stockfish rating")

        val singleStops = collectFocusStops(composeRule.onRoot().fetchSemanticsNode())
        val dropIdx = singleStops.indexOf("engine_default_dropdown")
        val descIdx = singleStops.indexOf("engine_single_description")
        val licIdx = singleStops.indexOf("engine_stockfish_licence")
        val whiteIdx = singleStops.indexOf("engine_white_rating_slider")
        val blackIdx = singleStops.indexOf("engine_black_rating_slider")
        assertTrue(
            "Single Stockfish focus order must be dropdown -> description -> licence -> white slider -> black slider: $singleStops",
            dropIdx >= 0 && descIdx == dropIdx + 1 && licIdx == descIdx + 1 &&
                whiteIdx == licIdx + 1 && blackIdx == whiteIdx + 1
        )

        whiteSlider.performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(4f) }
        blackSlider.performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(10f) }
        composeRule.waitForIdle()
        assertEquals(1700, whiteRating)
        assertEquals(2300, blackRating)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun viewModelRoutesVsComputerAndDemoStockfishRatingsOnlyWhereConfigured() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)

        val recordedCommands = mutableListOf<List<String>>()
        val moveLinesQueue = ArrayDeque<String>()

        class RecordingSession : UciProcessSession {
            override var isAlive: Boolean = true
            private val responseQueue = ArrayDeque<String>()
            private val currentSearch = mutableListOf<String>()

            override fun writeLine(line: String) {
                when {
                    line == "uci" -> responseQueue.addLast("uciok")
                    line == "isready" -> responseQueue.addLast("readyok")
                    line == "quit" -> isAlive = false
                    line.startsWith("setoption ") || line.startsWith("position ") -> {
                        currentSearch.add(line)
                    }
                    line == "go movetime 1" -> {
                        currentSearch.clear()
                        responseQueue.addLast("bestmove e2e4")
                    }
                    line.startsWith("go movetime ") -> {
                        currentSearch.add(line)
                        recordedCommands.add(currentSearch.toList())
                        currentSearch.clear()
                        val reply = if (moveLinesQueue.isNotEmpty()) moveLinesQueue.removeFirst() else "e2e4"
                        responseQueue.addLast("bestmove $reply")
                    }
                }
            }

            override fun readLine(timeoutMs: Long): String? =
                if (responseQueue.isEmpty()) null else responseQueue.removeFirst()

            override fun destroy() {
                isAlive = false
            }
        }

        try {
            StockfishEngine.resetForTest(
                testBinaryPath = "/fake/libstockfish.so",
                timeoutMs = 50L
            ) { RecordingSession() }

            val vm = ChessViewModel(
                computeDispatcher = dispatcher,
                aiDelayMs = 0L,
                demoMoveIntervalOverrideMs = 50L
            )

            // 1. Dual mode VsComputer: White = Classic, Black = Stockfish; human = Black -> opponent is Classic!
            recordedCommands.clear()
            vm.setSeparateEnginesEnabled(true)
            vm.selectWhiteEngine(EngineChoice.CLASSIC)
            vm.selectBlackEngine(EngineChoice.STOCKFISH)
            vm.setVsComputerStockfishRating(2400)
            vm.selectSetupColor(PieceColor.BLACK)
            vm.selectSetupDifficulty(AiDifficulty.EASY)
            vm.confirmStartVsComputer()
            advanceUntilIdle()
            assertEquals("White opponent is Classic so Stockfish must not be called", 0, recordedCommands.size)
            assertEquals(EngineChoice.CLASSIC, (vm.uiState.value.mode as GameMode.VsComputer).engine)
            assertNull((vm.uiState.value.mode as GameMode.VsComputer).stockfishRating)

            // 2. Dual mode VsComputer: White = Stockfish, Black = Classic; human = Black (1800)
            // Also verify game-start announcement omits Easy/Medium/Hard in both English and Hindi!
            assertEquals(
                "Play versus computer. You are playing black. White to move.",
                ChessStrings.vsComputerStart(PieceColor.BLACK, AiDifficulty.MEDIUM, AppLanguage.ENGLISH_US, includeDifficulty = false)
            )
            assertEquals(
                "कंप्यूटर के साथ खेल। आप काला खेल रहे हैं। अब सफ़ेद की चाल है।",
                ChessStrings.vsComputerStart(PieceColor.BLACK, AiDifficulty.MEDIUM, AppLanguage.HINDI, includeDifficulty = false)
            )
            recordedCommands.clear()
            moveLinesQueue.clear()
            moveLinesQueue.addLast("e2e4")
            vm.selectWhiteEngine(EngineChoice.STOCKFISH)
            vm.selectBlackEngine(EngineChoice.CLASSIC)
            vm.setVsComputerStockfishRating(1800)
            vm.selectSetupColor(PieceColor.BLACK)
            vm.selectSetupDifficulty(AiDifficulty.EASY)
            vm.confirmStartVsComputer()
            assertEquals(
                "Play versus computer. You are playing black. White to move.",
                vm.uiState.value.lastAnnouncement
            )
            advanceUntilIdle()

            assertEquals(1, recordedCommands.size)
            val whiteRatingCmds = recordedCommands[0]
            assertTrue(whiteRatingCmds.contains("setoption name UCI_LimitStrength value true"))
            assertTrue(whiteRatingCmds.contains("setoption name UCI_Elo value 1800"))
            assertTrue(whiteRatingCmds.contains("go movetime 800"))

            // 3. Single mode Stockfish always uses its rating (2400, 800ms) and omits Easy/Medium/Hard.
            recordedCommands.clear()
            moveLinesQueue.clear()
            moveLinesQueue.addLast("d2d4")
            vm.setSeparateEnginesEnabled(false)
            vm.selectDefaultEngine(EngineChoice.STOCKFISH)
            vm.setVsComputerStockfishRating(2400)
            vm.selectSetupColor(PieceColor.BLACK)
            vm.selectSetupDifficulty(AiDifficulty.EASY)
            vm.confirmStartVsComputer()
            assertFalse(vm.uiState.value.lastAnnouncement.contains("Easy"))
            advanceUntilIdle()

            assertEquals(1, recordedCommands.size)
            val ratingCmds = recordedCommands[0]
            assertTrue(ratingCmds.contains("setoption name UCI_Elo value 2400"))
            assertTrue(ratingCmds.contains("go movetime 800"))

            // 4. Dual-engine Computer vs Computer demo uses White 1500 (400ms) & Black 2500 (800ms), preserved across pause/resume,
            //    and speaks ratings instead of Level 4.
            recordedCommands.clear()
            moveLinesQueue.clear()
            moveLinesQueue.addLast("e2e4")
            moveLinesQueue.addLast("e7e5")
            moveLinesQueue.addLast("g1f3")
            vm.setSeparateEnginesEnabled(true)
            vm.selectWhiteEngine(EngineChoice.STOCKFISH)
            vm.selectBlackEngine(EngineChoice.STOCKFISH)
            vm.setWhiteStockfishRating(1500)
            vm.setBlackStockfishRating(2500)
            vm.startComputerDemo(whiteLevel = 4, blackLevel = 4, userSide = PieceColor.WHITE)
            assertTrue(vm.uiState.value.lastAnnouncement.contains("White rating 1500, Black rating 2500"))
            assertFalse(vm.uiState.value.lastAnnouncement.contains("Level 4"))
            advanceTimeBy(130L) // runs White move 1 and Black move 2

            assertTrue("Expected at least 2 demo moves: $recordedCommands", recordedCommands.size >= 2)
            assertTrue(recordedCommands[0].contains("setoption name UCI_Elo value 1500"))
            assertTrue(recordedCommands[0].contains("go movetime 400"))
            assertTrue(recordedCommands[1].contains("setoption name UCI_Elo value 2500"))
            assertTrue(recordedCommands[1].contains("go movetime 800"))

            vm.pauseDemo()
            val afterPause = vm.uiState.value.mode as GameMode.Demo
            assertEquals(1500, afterPause.whiteStockfishRating)
            assertEquals(2500, afterPause.blackStockfishRating)
            val countBeforeResume = recordedCommands.size
            vm.resumeDemo()
            advanceTimeBy(60L)
            assertTrue(recordedCommands.size > countBeforeResume)
            vm.stopDemo()

            // 5. Single-engine Stockfish demo at level 3 uses stored White (1700) and Black (2300) ratings,
            //    and speaks ratings instead of Level 3.
            recordedCommands.clear()
            moveLinesQueue.clear()
            moveLinesQueue.addLast("c2c4")
            moveLinesQueue.addLast("e7e5")
            vm.setSeparateEnginesEnabled(false)
            vm.selectDefaultEngine(EngineChoice.STOCKFISH)
            vm.setWhiteStockfishRating(1700)
            vm.setBlackStockfishRating(2300)
            vm.startComputerDemo(whiteLevel = 3, blackLevel = 3, userSide = PieceColor.WHITE)
            assertTrue(vm.uiState.value.lastAnnouncement.contains("White rating 1700, Black rating 2300"))
            assertFalse(vm.uiState.value.lastAnnouncement.contains("Level 3"))
            advanceTimeBy(130L)
            vm.stopDemo()
            assertTrue("Expected at least 2 single-Stockfish demo moves: $recordedCommands", recordedCommands.size >= 2)
            assertTrue(recordedCommands[0].contains("setoption name UCI_LimitStrength value true"))
            assertTrue(recordedCommands[0].contains("setoption name UCI_Elo value 1700"))
            assertTrue(recordedCommands[0].contains("go movetime 800"))
            assertTrue(recordedCommands[1].contains("setoption name UCI_LimitStrength value true"))
            assertTrue(recordedCommands[1].contains("setoption name UCI_Elo value 2300"))
            assertTrue(recordedCommands[1].contains("go movetime 800"))

            // 5b. Single-engine Classic demo at level 3 keeps level behavior and speaks Level 3.
            recordedCommands.clear()
            vm.setSeparateEnginesEnabled(false)
            vm.selectDefaultEngine(EngineChoice.CLASSIC)
            vm.startComputerDemo(whiteLevel = 3, blackLevel = 3, userSide = PieceColor.WHITE)
            assertTrue(vm.uiState.value.lastAnnouncement.contains("Level 3"))
            advanceTimeBy(70L)
            vm.stopDemo()
            assertEquals("Classic single-engine demo must not call Stockfish UCI", 0, recordedCommands.size)

            // 5c. Dual-engine White Stockfish (1900) vs Black Classic (level 4):
            //     White uses rating 1900, announcement speaks "White rating 1900, Black Level 4".
            recordedCommands.clear()
            moveLinesQueue.clear()
            moveLinesQueue.addLast("e2e4")
            vm.setSeparateEnginesEnabled(true)
            vm.selectWhiteEngine(EngineChoice.STOCKFISH)
            vm.selectBlackEngine(EngineChoice.CLASSIC)
            vm.setWhiteStockfishRating(1900)
            vm.setBlackStockfishRating(2800)
            vm.startComputerDemo(whiteLevel = 4, blackLevel = 4, userSide = PieceColor.WHITE)
            assertTrue(vm.uiState.value.lastAnnouncement.contains("White rating 1900, Black Level 4"))
            advanceTimeBy(130L)
            vm.stopDemo()
            assertTrue("Expected at least 1 mixed Stockfish/Classic demo move: $recordedCommands", recordedCommands.isNotEmpty())
            assertTrue(recordedCommands[0].contains("setoption name UCI_LimitStrength value true"))
            assertTrue(recordedCommands[0].contains("setoption name UCI_Elo value 1900"))
            assertTrue(recordedCommands[0].contains("go movetime 800"))

            // 6. Scripted ending demo does not call Stockfish rating options.
            recordedCommands.clear()
            vm.setSeparateEnginesEnabled(true)
            vm.selectWhiteEngine(EngineChoice.STOCKFISH)
            vm.selectBlackEngine(EngineChoice.STOCKFISH)
            vm.startPatternDemo(DemoPattern.CHECKMATE, userSide = PieceColor.WHITE, whiteLevel = 5, blackLevel = 5)
            advanceTimeBy(70L)
            vm.stopDemo()
            assertEquals("Scripted pattern demo must not use Stockfish UCI", 0, recordedCommands.size)
        } finally {
            StockfishEngine.resetForTest()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun voiceInputSettingsPersistsDefaultHindiAndShowsThreePackStatesWithExactSwipeOrder() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("accessible_chess_settings", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        // 1. Storage defaults to Hindi, saves/reloads English, falls back cleanly on unknown codes.
        val fresh = SettingsStorage(context)
        assertEquals(VoiceInputLanguage.HINDI, fresh.loadVoiceInputLanguage())
        fresh.saveVoiceInputLanguage(VoiceInputLanguage.ENGLISH)
        assertEquals("en", prefs.getString("voice_input_language", null))
        assertEquals(VoiceInputLanguage.ENGLISH, SettingsStorage(context).loadVoiceInputLanguage())
        prefs.edit().putString("voice_input_language", "invalid").commit()
        assertEquals(VoiceInputLanguage.HINDI, SettingsStorage(context).loadVoiceInputLanguage())

        // 2. SettingsScreen placement & VoiceInputSettingsScreen dropdown + pack button states.
        var voiceLang by mutableStateOf(VoiceInputLanguage.HINDI)
        var downloadedPacks by mutableStateOf(emptySet<VoiceInputLanguage>())
        var downloadingPack by mutableStateOf<VoiceInputLanguage?>(null)
        var downloadProgress by mutableFloatStateOf(0f)
        var onVoiceSettingsScreen by mutableStateOf(false)
        var downloadTriggeredFor by mutableStateOf<VoiceInputLanguage?>(null)
        var deleteTriggeredFor by mutableStateOf<VoiceInputLanguage?>(null)

        composeRule.setContent {
            if (!onVoiceSettingsScreen) {
                SettingsScreen(
                    voiceInputLanguage = voiceLang,
                    onOpenAnnouncementSettings = {},
                    onOpenSoundSettings = {},
                    onOpenEngineSettings = {},
                    onOpenVoiceInputSettings = { onVoiceSettingsScreen = true },
                    onBack = {}
                )
            } else {
                VoiceInputSettingsScreen(
                    selectedLanguage = voiceLang,
                    downloadedPacks = downloadedPacks,
                    downloadingPack = downloadingPack,
                    downloadProgress = downloadProgress,
                    onSelectLanguage = { voiceLang = it },
                    onDownloadPack = { downloadTriggeredFor = it },
                    onDeletePack = {
                        deleteTriggeredFor = it
                        downloadedPacks = downloadedPacks - it
                    },
                    onBack = { onVoiceSettingsScreen = false }
                )
            }
        }
        composeRule.waitForIdle()

        // Voice input sits between Chess engine and Updates on SettingsScreen.
        val settingsStops = collectFocusStops(composeRule.onRoot().fetchSemanticsNode())
        val engineIdx = settingsStops.indexOf("settings_engine_settings")
        val voiceHeadingIdx = settingsStops.indexOf("Voice input")
        val voiceBtnIdx = settingsStops.indexOf("settings_voice_input_settings")
        val updatesHeadingIdx = settingsStops.indexOf("Updates")
        assertTrue(
            "Voice input section must sit after Chess engine and before Updates: $settingsStops",
            engineIdx >= 0 && voiceHeadingIdx > engineIdx && voiceBtnIdx == voiceHeadingIdx + 1 && updatesHeadingIdx > voiceBtnIdx
        )
        val settingsVoiceBtnTexts = composeRule.onNodeWithTag("settings_voice_input_settings")
            .fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text } ?: emptyList()
        assertEquals(listOf("Voice input settings", "Hindi"), settingsVoiceBtnTexts)

        // Open Voice input settings
        composeRule.onNodeWithTag("settings_voice_input_settings").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Focus order: back -> Voice input language heading -> dropdown -> pack button
        val voiceStops = collectFocusStops(composeRule.onRoot().fetchSemanticsNode())
        val backIdx = voiceStops.indexOf("voice_input_settings_back")
        val langHeadingIdx = voiceStops.indexOf("Voice input language")
        val langDropIdx = voiceStops.indexOf("voice_input_language_dropdown")
        val packBtnIdx = voiceStops.indexOf("voice_input_pack_button")
        assertTrue(
            "VoiceInputSettingsScreen TalkBack order invalid: $voiceStops",
            backIdx >= 0 && langHeadingIdx > backIdx && langDropIdx == langHeadingIdx + 1 && packBtnIdx == langDropIdx + 1
        )

        // State 1: Hindi not downloaded -> Download, 42 MB (enabled)
        val packBtn = composeRule.onNodeWithTag("voice_input_pack_button")
        packBtn.assertIsEnabled()
        assertEquals(
            listOf("Hindi voice pack", "Download, 42 MB"),
            packBtn.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text }
        )
        packBtn.performClick()
        assertEquals(VoiceInputLanguage.HINDI, downloadTriggeredFor)

        // State 2: Downloading at 37% -> "Downloading, 37 percent" (disabled)
        downloadingPack = VoiceInputLanguage.HINDI
        downloadProgress = 0.37f
        composeRule.waitForIdle()
        packBtn.assertIsNotEnabled()
        assertEquals(
            listOf("Hindi voice pack", "Downloading, 37 percent"),
            packBtn.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text }
        )

        // State 3: Downloaded -> single line "Hindi voice pack downloaded" (enabled, tappable)
        downloadingPack = null
        downloadedPacks = setOf(VoiceInputLanguage.HINDI)
        composeRule.waitForIdle()
        packBtn.assertIsEnabled()
        assertEquals(
            listOf("Hindi voice pack downloaded"),
            packBtn.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text }
        )

        // Clicking downloaded pack row opens confirmation popup with Cancel (left) and Delete model (right)
        packBtn.performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice_pack_delete_dialog").assertIsDisplayed()
        val promptNode = composeRule.onNodeWithTag("voice_pack_delete_prompt")
        val msgNode = composeRule.onNodeWithText("The downloaded Hindi voice model will be removed. You can download it again later.")
        val cancelNode = composeRule.onNodeWithTag("voice_pack_delete_cancel")
        val confirmNode = composeRule.onNodeWithTag("voice_pack_delete_confirm")

        promptNode.assertIsDisplayed()
        msgNode.assertIsDisplayed()
        cancelNode.assertIsDisplayed()
        confirmNode.assertIsDisplayed()

        assertEquals(listOf("Delete model?"), promptNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text })
        assertEquals(listOf("Cancel"), cancelNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text })
        assertEquals(listOf("Delete model"), confirmNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text })

        val cancelBounds = cancelNode.fetchSemanticsNode().boundsInRoot
        val confirmBounds = confirmNode.fetchSemanticsNode().boundsInRoot
        assertTrue("Cancel must be left of Delete model ($cancelBounds vs $confirmBounds)", cancelBounds.right <= confirmBounds.left)

        // Cancel closes dialog without calling delete callback
        cancelNode.performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice_pack_delete_dialog").assertDoesNotExist()
        assertNull(deleteTriggeredFor)

        // Reopen and click Delete model -> invokes callback, closes dialog, row returns to "Download, 42 MB"
        packBtn.performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice_pack_delete_confirm").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice_pack_delete_dialog").assertDoesNotExist()
        assertEquals(VoiceInputLanguage.HINDI, deleteTriggeredFor)
        packBtn.assertIsEnabled()
        assertEquals(
            listOf("Hindi voice pack", "Download, 42 MB"),
            packBtn.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text }
        )

        // Switch dropdown to English (not downloaded) -> "English voice pack", "Download, 40 MB" (enabled)
        composeRule.onNodeWithTag("voice_input_language_dropdown").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voice_input_lang_en").performClick()
        composeRule.waitForIdle()
        assertEquals(VoiceInputLanguage.ENGLISH, voiceLang)
        packBtn.assertIsEnabled()
        assertEquals(
            listOf("English voice pack", "Download, 40 MB"),
            packBtn.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text }
        )

        // With English selected and downloaded -> single line "English voice pack downloaded" (enabled)
        downloadedPacks = setOf(VoiceInputLanguage.ENGLISH)
        composeRule.waitForIdle()
        packBtn.assertIsEnabled()
        assertEquals(
            listOf("English voice pack downloaded"),
            packBtn.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text }
        )
    }

    @Test
    fun speakMoveButtonShowsSingleFocusStopAcrossModesAndListeningStateWhileHiddenInDemo() {
        var uiState by mutableStateOf(
            ChessUiState(
                screen = AppScreen.Board,
                mode = GameMode.TwoPlayers,
                isListeningForVoiceMove = false
            )
        )

        composeRule.setContent {
            ChessBoardScreen(
                uiState = uiState,
                onRequestLeaveGame = {},
                onConfirmLeaveGame = {},
                onCancelLeaveGame = {},
                onBackToStart = {},
                onSquareTap = {},
                onPromotionSelected = {},
                onPromotionCanceled = {},
                onUndo = {},
                onRepeat = {},
                onReadMyPieces = {},
                onPauseDemo = {},
                onResumeDemo = {},
                onHint = {},
                onGameHint = {},
                onPreviousPuzzle = {},
                onNextPuzzle = {},
                onSpeakMove = {}
            )
        }
        composeRule.waitForIdle()

        // Interactive modes: Speak your move appears as 1 focus stop after board and before controls/mode controls.
        for (mode in listOf(
            GameMode.TwoPlayers,
            GameMode.VsComputer(PieceColor.WHITE, AiDifficulty.EASY),
            GameMode.Puzzles
        )) {
            uiState = uiState.copy(mode = mode, isListeningForVoiceMove = false)
            composeRule.waitForIdle()
            val speakBtn = composeRule.onNodeWithTag("control_speak_move").performScrollTo()
            speakBtn.assertIsDisplayed()
            speakBtn.assertIsEnabled()
            val speakNode = speakBtn.fetchSemanticsNode()
            assertTrue("Speak move button must merge descendants", speakNode.config.isMergingSemanticsOfDescendants)
            assertEquals(listOf("Speak your move"), speakNode.config.getOrNull(SemanticsProperties.Text)?.map { it.text })

            val stops = collectFocusStops(composeRule.onRoot().fetchSemanticsNode())
            assertEquals("Expected exact single focus stop for Speak your move in $mode: $stops",
                1, stops.count { it == "control_speak_move" || it == "Speak your move" })
            val h1Idx = stops.indexOf("square_h1")
            val speakIdx = stops.indexOf("control_speak_move")
            val afterControlIdx = when (mode) {
                is GameMode.Puzzles -> stops.indexOf("control_hint")
                is GameMode.VsComputer -> stops.indexOf("control_live_hint")
                else -> stops.indexOf("control_move_history")
            }
            assertTrue(
                "Speak move must sit right after board and before controls in $mode: $stops",
                h1Idx >= 0 && speakIdx == h1Idx + 1 && afterControlIdx == speakIdx + 1
            )
        }

        // Listening state: disabled and label reads "Listening".
        uiState = uiState.copy(mode = GameMode.TwoPlayers, isListeningForVoiceMove = true)
        composeRule.waitForIdle()
        val listeningBtn = composeRule.onNodeWithTag("control_speak_move").performScrollTo()
        listeningBtn.assertIsNotEnabled()
        assertEquals(
            listOf("Listening"),
            listeningBtn.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text }
        )

        // Demo mode (running or paused): absent from UI and TalkBack.
        uiState = uiState.copy(
            mode = GameMode.Demo(whiteLevel = 3, blackLevel = 3, userSide = PieceColor.WHITE),
            isDemoRunning = false,
            isDemoPaused = true,
            isListeningForVoiceMove = false
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("control_speak_move").assertDoesNotExist()
        composeRule.onNodeWithText("Speak your move").assertDoesNotExist()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun viewModelHandlesVoiceGuardsListenSequenceMovesAndHindiEnglishAnnouncements() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val vm = ChessViewModel(computeDispatcher = dispatcher, aiDelayMs = 0L)
            val listenRequests = mutableListOf<VoiceListenRequest>()
            val permissionRequests = mutableListOf<Unit>()
            val audioEvents = mutableListOf<AudioFeedbackEvent>()
            val collectDispatcher = UnconfinedTestDispatcher(testScheduler)
            backgroundScope.launch(collectDispatcher) { vm.voiceListenRequests.collect { listenRequests.add(it) } }
            backgroundScope.launch(collectDispatcher) { vm.voicePermissionRequests.collect { permissionRequests.add(it) } }
            backgroundScope.launch(collectDispatcher) { vm.audioEvents.collect { audioEvents.add(it) } }
            advanceUntilIdle()

            vm.startTwoPlayerGame()
            advanceUntilIdle()

            // 1. Missing mic permission -> speaks voicePermissionNeeded and requests permission.
            vm.onVoiceMovePressed()
            advanceUntilIdle()
            assertEquals(1, permissionRequests.size)
            assertTrue(vm.uiState.value.lastAnnouncement.contains("microphone permission", ignoreCase = true))

            // Permission denied -> announces denied.
            vm.onVoicePermissionResult(false)
            advanceUntilIdle()
            assertTrue(vm.uiState.value.lastAnnouncement.contains("Microphone permission was not given"))

            // Grant permission with no pack downloaded -> announces pack not downloaded.
            vm.onVoicePermissionResult(true)
            advanceUntilIdle()
            assertTrue(vm.uiState.value.lastAnnouncement.contains("voice pack is not downloaded"))

            // 2. Pack downloaded + ready -> speaks voiceListening with completionId, then emits LISTENING_START, delays 350ms, then emits listen request.
            vm.selectVoiceInputLanguage(VoiceInputLanguage.ENGLISH)
            vm.updateDownloadedVoicePacks(setOf(VoiceInputLanguage.ENGLISH))
            vm.onVoiceMovePressed()
            assertTrue(vm.uiState.value.isListeningForVoiceMove)
            assertEquals(0, listenRequests.size)
            val promptEvent = audioEvents.last()
            assertEquals("Listening. Say your move.", promptEvent.speech)
            assertNotNull(promptEvent.completionId)
            val eventsBeforePromptDone = audioEvents.size
            vm.onSpeechSequenceCompleted(promptEvent.completionId!!)
            advanceTimeBy(1L)
            assertEquals(eventsBeforePromptDone + 1, audioEvents.size)
            assertEquals(SoundCue.Event(SoundEvent.LISTENING_START), audioEvents.last().cue)
            assertEquals("", audioEvents.last().speech)
            assertEquals(0, listenRequests.size)
            advanceTimeBy(300L)
            assertEquals(0, listenRequests.size)
            advanceTimeBy(100L)
            assertEquals(1, listenRequests.size)
            assertEquals(VoiceInputLanguage.ENGLISH, listenRequests.last().language)

            // Speak legal move in English while app language is HINDI -> LISTENING_SUCCESS + Hindi announcement!
            vm.onLanguageUpdated(AppLanguage.HINDI, activeVoiceName = null, supportsHindi = true)
            val eventsBeforeMove = audioEvents.size
            vm.onVoiceRecognitionResult(listOf("e", "four"))
            assertFalse(vm.uiState.value.isListeningForVoiceMove)
            val moveBatch = audioEvents.drop(eventsBeforeMove)
            assertEquals(2, moveBatch.size)
            assertEquals(SoundCue.Event(SoundEvent.LISTENING_SUCCESS), moveBatch[0].cue)
            assertEquals("", moveBatch[0].speech)
            assertTrue("Heard prefix must be in app announcement language (Hindi): ${vm.uiState.value.lastAnnouncement}",
                vm.uiState.value.lastAnnouncement.startsWith("सुना: e four।"))
            assertEquals(PieceType.PAWN, vm.uiState.value.gameState.pieceAt(Square.fromAlgebraic("e4"))?.type)

            // Undo by voice in English while app language is ENGLISH_US -> LISTENING_SUCCESS + English undo announcement + board reverted!
            vm.onLanguageUpdated(AppLanguage.ENGLISH_US, activeVoiceName = null, supportsHindi = false)
            val eventsBeforeUndo = audioEvents.size
            vm.onVoiceRecognitionResult(listOf("undo"))
            val undoBatch = audioEvents.drop(eventsBeforeUndo)
            assertEquals(SoundCue.Event(SoundEvent.LISTENING_SUCCESS), undoBatch[0].cue)
            assertEquals("", undoBatch[0].speech)
            assertTrue(vm.uiState.value.lastAnnouncement.startsWith("Heard: undo."))
            assertNull(vm.uiState.value.gameState.pieceAt(Square.fromAlgebraic("e4")))

            // Undo on empty history by voice -> LISTENING_ERROR!
            val eventsBeforeEmptyUndo = audioEvents.size
            vm.onVoiceRecognitionResult(listOf("undo"))
            assertEquals(
                SoundCue.Event(SoundEvent.LISTENING_ERROR),
                audioEvents.drop(eventsBeforeEmptyUndo).last().cue
            )

            // Illegal two-square command -> voiceHeard + explainIllegalMove + LISTENING_ERROR.
            vm.onVoiceRecognitionResult(listOf("knight", "g", "one", "to", "c", "three"))
            assertTrue(vm.uiState.value.lastAnnouncement.startsWith("Heard: knight g one to c three."))
            assertTrue(vm.uiState.value.lastAnnouncement.contains("Illegal move", ignoreCase = true))
            assertEquals(SoundCue.Event(SoundEvent.LISTENING_ERROR), audioEvents.last().cue)

            // Invalid castling -> voiceHeard + castling illegal reason + LISTENING_ERROR.
            vm.onVoiceRecognitionResult(listOf("castle", "short"))
            assertTrue(vm.uiState.value.lastAnnouncement.startsWith("Heard: castle short."))
            assertTrue(vm.uiState.value.lastAnnouncement.contains("Illegal move", ignoreCase = true))
            assertEquals(SoundCue.Event(SoundEvent.LISTENING_ERROR), audioEvents.last().cue)

            // Not understood, NothingHeard, RuntimeUnavailable -> LISTENING_ERROR.
            vm.onVoiceRecognitionResult(listOf("move", "the"))
            assertEquals(ChessStrings.voiceNotUnderstood(AppLanguage.ENGLISH_US), vm.uiState.value.lastAnnouncement)
            assertEquals(SoundCue.Event(SoundEvent.LISTENING_ERROR), audioEvents.last().cue)

            vm.onVoiceRecognitionError(VoiceListenError.NothingHeard)
            assertEquals(ChessStrings.voiceNothingHeard(AppLanguage.ENGLISH_US), vm.uiState.value.lastAnnouncement)
            assertEquals(SoundCue.Event(SoundEvent.LISTENING_ERROR), audioEvents.last().cue)

            vm.onVoiceRecognitionError(VoiceListenError.RuntimeUnavailable)
            assertEquals(ChessStrings.voiceUnavailable(AppLanguage.ENGLISH_US), vm.uiState.value.lastAnnouncement)
            assertEquals(SoundCue.Event(SoundEvent.LISTENING_ERROR), audioEvents.last().cue)

            // 3. Puzzle voice promotion + Demo mode ignores voice actions.
            val promoPuzzle = ChessPuzzle(
                id = 999,
                title = "Voice Promo",
                mateIn = 1,
                fen = "6k1/4P3/6K1/8/8/8/8/8 w - - 0 1",
                keyFrom = "e7",
                keyTo = "e8",
                keyPromotion = PieceType.QUEEN
            )
            vm.startRandomPuzzleSession(listOf(promoPuzzle))
            advanceUntilIdle()
            val eventsBeforePromo = audioEvents.size
            vm.onVoiceRecognitionResult(listOf("e", "eight"))
            val promoBatch = audioEvents.drop(eventsBeforePromo)
            assertEquals(SoundCue.Event(SoundEvent.LISTENING_SUCCESS), promoBatch[0].cue)
            assertNotNull(vm.uiState.value.pendingPromotion)
            assertTrue(vm.uiState.value.lastAnnouncement.startsWith("Heard: e eight."))
            vm.onPromotionSelected(PieceType.QUEEN)
            assertTrue(vm.uiState.value.puzzleSolved)

            // Demo mode must ignore voice requests and voice results completely.
            val reqCountBeforeDemo = listenRequests.size
            vm.startComputerDemo(whiteLevel = 2, blackLevel = 2, userSide = PieceColor.WHITE)
            vm.onVoiceMovePressed()
            advanceUntilIdle()
            assertEquals(reqCountBeforeDemo, listenRequests.size)
            assertFalse(vm.uiState.value.isListeningForVoiceMove)
            vm.stopDemo()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun voiceCycleSoundsSwitchesAndVsComputerSpeechWaitBehaveCorrectly() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val vm = ChessViewModel(computeDispatcher = dispatcher, aiDelayMs = 100L)
            val listenRequests = mutableListOf<VoiceListenRequest>()
            val audioEvents = mutableListOf<AudioFeedbackEvent>()
            val collectDispatcher = UnconfinedTestDispatcher(testScheduler)
            backgroundScope.launch(collectDispatcher) { vm.voiceListenRequests.collect { listenRequests.add(it) } }
            backgroundScope.launch(collectDispatcher) { vm.audioEvents.collect { audioEvents.add(it) } }
            advanceUntilIdle()

            val newVoiceCues = setOf(
                SoundCue.Event(SoundEvent.LISTENING_START),
                SoundCue.Event(SoundEvent.LISTENING_SUCCESS),
                SoundCue.Event(SoundEvent.LISTENING_ERROR)
            )

            // 1. Refused presses emit NONE of the three new cues.
            vm.startTwoPlayerGame()
            advanceUntilIdle()
            val beforeMissingPerm = audioEvents.size
            vm.onVoiceMovePressed()
            assertTrue(audioEvents.drop(beforeMissingPerm).none { it.cue in newVoiceCues })

            vm.onVoicePermissionResult(false)
            val beforeDeniedPerm = audioEvents.size
            vm.onVoiceMovePressed()
            vm.onVoicePermissionResult(true)
            assertTrue(audioEvents.drop(beforeDeniedPerm).none { it.cue in newVoiceCues })

            // Enable mic + English pack, then test listeningAnnouncementEnabled = false.
            vm.selectVoiceInputLanguage(VoiceInputLanguage.ENGLISH)
            vm.updateDownloadedVoicePacks(setOf(VoiceInputLanguage.ENGLISH))
            vm.setListeningAnnouncementEnabled(false)
            val prevAnnouncement = vm.uiState.value.lastAnnouncement
            val eventsBeforeSilentListen = audioEvents.size
            vm.onVoiceMovePressed()
            assertEquals(prevAnnouncement, vm.uiState.value.lastAnnouncement)
            val silentEvents = audioEvents.drop(eventsBeforeSilentListen)
            assertEquals(1, silentEvents.size)
            assertEquals(SoundCue.Event(SoundEvent.LISTENING_START), silentEvents[0].cue)
            assertEquals("", silentEvents[0].speech)
            assertEquals(0, listenRequests.size)
            advanceTimeBy(300L)
            assertEquals(0, listenRequests.size)
            advanceTimeBy(100L)
            assertEquals(1, listenRequests.size)

            // Test recognisedMoveAnnouncementEnabled = false omits "Heard:" on successes, keeps it on failures.
            vm.setRecognisedMoveAnnouncementEnabled(false)
            vm.onVoiceRecognitionResult(listOf("e", "four"))
            assertFalse(vm.uiState.value.lastAnnouncement.startsWith(" "))
            assertFalse(vm.uiState.value.lastAnnouncement.startsWith("Heard:"))
            assertEquals(PieceType.PAWN, vm.uiState.value.gameState.pieceAt(Square.fromAlgebraic("e4"))?.type)

            // Promotion prompt without "Heard:"
            val promoPuzzle = ChessPuzzle(
                id = 998,
                title = "Voice Promo Quiet",
                mateIn = 1,
                fen = "6k1/4P3/6K1/8/8/8/8/8 w - - 0 1",
                keyFrom = "e7",
                keyTo = "e8",
                keyPromotion = PieceType.QUEEN
            )
            vm.startRandomPuzzleSession(listOf(promoPuzzle))
            advanceUntilIdle()
            vm.onVoiceRecognitionResult(listOf("e", "eight"))
            assertFalse(vm.uiState.value.lastAnnouncement.startsWith(" "))
            assertFalse(vm.uiState.value.lastAnnouncement.startsWith("Heard:"))
            assertEquals(
                ChessStrings.promotionPrompt(Square.fromAlgebraic("e8"), AppLanguage.ENGLISH_US),
                vm.uiState.value.lastAnnouncement
            )

            // Two Players undo without "Heard:", and illegal move KEEPS "Heard:".
            vm.startTwoPlayerGame()
            advanceUntilIdle()
            vm.onVoiceRecognitionResult(listOf("e", "four"))
            vm.onVoiceRecognitionResult(listOf("undo"))
            assertFalse(vm.uiState.value.lastAnnouncement.startsWith(" "))
            assertFalse(vm.uiState.value.lastAnnouncement.startsWith("Heard:"))

            vm.onVoiceRecognitionResult(listOf("knight", "g", "one", "to", "c", "three"))
            assertTrue(vm.uiState.value.lastAnnouncement.startsWith("Heard:"))
            assertEquals(SoundCue.Event(SoundEvent.LISTENING_ERROR), audioEvents.last().cue)

            // 2. Play vs Computer: voice move waits for speech completion when Move explanation is ON.
            vm.setRecognisedMoveAnnouncementEnabled(true)
            vm.setMoveExplanationEnabled(true)
            vm.selectSetupColor(PieceColor.WHITE)
            vm.confirmStartVsComputer()
            advanceUntilIdle()

            val beforeVoiceMove = audioEvents.size
            vm.onVoiceRecognitionResult(listOf("e", "four"))
            val moveEvent = audioEvents.drop(beforeVoiceMove).last()
            assertNotNull("Voice move in Play vs Computer must attach completionId when Move explanation is ON", moveEvent.completionId)
            advanceTimeBy(500L)
            assertEquals(PieceColor.BLACK, vm.uiState.value.gameState.turn)
            assertTrue(vm.uiState.value.isComputerThinking)
            vm.onSpeechSequenceCompleted(moveEvent.completionId!!)
            advanceUntilIdle()
            assertEquals(PieceColor.WHITE, vm.uiState.value.gameState.turn)
            assertFalse(vm.uiState.value.isComputerThinking)

            // Voice undo when restored turn != humanColor (Play as Black, after White's 1st reply) also waits!
            vm.selectSetupColor(PieceColor.BLACK)
            vm.confirmStartVsComputer()
            advanceUntilIdle()
            // After White opens and Black speaks c5, White replies -> undo pops to White's turn? No, undo pops to Black?
            // Let's undo once right after White's opening? History size == 1 (before White's 1st move -> turn is WHITE != BLACK).
            assertEquals(1, vm.uiState.value.history.size)
            val beforeVoiceUndo = audioEvents.size
            vm.onVoiceRecognitionResult(listOf("undo"))
            val undoEvent = audioEvents.drop(beforeVoiceUndo).last()
            assertEquals(PieceColor.WHITE, vm.uiState.value.gameState.turn)
            assertNotNull("Voice undo restoring computer's turn must attach completionId", undoEvent.completionId)
            advanceTimeBy(500L)
            assertEquals(PieceColor.WHITE, vm.uiState.value.gameState.turn)
            assertTrue(vm.uiState.value.isComputerThinking)
            vm.onSpeechSequenceCompleted(undoEvent.completionId!!)
            advanceUntilIdle()
            assertEquals(PieceColor.BLACK, vm.uiState.value.gameState.turn)

            // 3. With Move explanation OFF, voice move in VsComputer does NOT wait for onSpeechSequenceCompleted.
            vm.setMoveExplanationEnabled(false)
            val beforeQuietVsComp = audioEvents.size
            vm.onVoiceRecognitionResult(listOf("c", "five"))
            val noWaitEvent = audioEvents.drop(beforeQuietVsComp).last()
            assertNull(noWaitEvent.completionId)
            advanceUntilIdle()
            assertEquals(PieceColor.BLACK, vm.uiState.value.gameState.turn)

            // 4. Tapped move in VsComputer with Move explanation ON also keeps normal delay without waiting.
            vm.setMoveExplanationEnabled(true)
            val beforeTapMove = audioEvents.size
            vm.onSquareTapped(Square.fromAlgebraic("d7"))
            vm.onSquareTapped(Square.fromAlgebraic("d6"))
            val tapEvent = audioEvents.drop(beforeTapMove).last()
            assertNull(tapEvent.completionId)
            advanceUntilIdle()
            assertEquals(PieceColor.BLACK, vm.uiState.value.gameState.turn)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun maiaRatingSlidersAppearOnlyWhereMaiaIsChosen() {
        var separateEngines by mutableStateOf(false)
        var defaultEngine by mutableStateOf(EngineChoice.MAIA)
        var whiteEngine by mutableStateOf(EngineChoice.MAIA)
        var blackEngine by mutableStateOf(EngineChoice.CLASSIC)
        var whiteMaiaRating by mutableIntStateOf(MaiaRatings.DEFAULT_RATING)
        var blackMaiaRating by mutableIntStateOf(MaiaRatings.DEFAULT_RATING)
        var whiteStockfishRating by mutableIntStateOf(StockfishRatings.DEFAULT_RATING)
        var blackStockfishRating by mutableIntStateOf(StockfishRatings.DEFAULT_RATING)

        composeRule.setContent {
            EngineSettingsScreen(
                selectedEngine = defaultEngine,
                separateEnginesEnabled = separateEngines,
                selectedWhiteEngine = whiteEngine,
                selectedBlackEngine = blackEngine,
                whiteStockfishRating = whiteStockfishRating,
                blackStockfishRating = blackStockfishRating,
                whiteMaiaRating = whiteMaiaRating,
                blackMaiaRating = blackMaiaRating,
                language = AppLanguage.ENGLISH_US,
                onSelectEngine = { defaultEngine = it },
                onToggleSeparateEngines = { separateEngines = it },
                onSelectWhiteEngine = { whiteEngine = it },
                onSelectBlackEngine = { blackEngine = it },
                onWhiteStockfishRatingChange = { whiteStockfishRating = it },
                onBlackStockfishRatingChange = { blackStockfishRating = it },
                onWhiteMaiaRatingChange = { whiteMaiaRating = it },
                onBlackMaiaRatingChange = { blackMaiaRating = it },
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        // 1. Single engine mode with Maia: White then Black Maia rating sliders, no checkbox, no Stockfish slider.
        composeRule.onNodeWithTag("engine_white_rating_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_black_rating_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_white_rating_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_black_rating_toggle").assertDoesNotExist()

        val singleWhiteMaia = composeRule.onNodeWithTag("engine_white_maia_rating_slider")
        val singleBlackMaia = composeRule.onNodeWithTag("engine_black_maia_rating_slider")
        singleWhiteMaia.performScrollTo().assertIsDisplayed()
        singleWhiteMaia.assertContentDescriptionEquals("White Maia rating")
        assertEquals("1500", singleWhiteMaia.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription))
        singleBlackMaia.performScrollTo().assertIsDisplayed()
        singleBlackMaia.assertContentDescriptionEquals("Black Maia rating")
        assertEquals("1500", singleBlackMaia.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription))

        val singleStops = collectFocusStops(composeRule.onRoot().fetchSemanticsNode())
        val dropIdx = singleStops.indexOf("engine_default_dropdown")
        val descIdx = singleStops.indexOf("engine_single_description")
        val licIdx = singleStops.indexOf("engine_maia_licence")
        val wMaiaIdx = singleStops.indexOf("engine_white_maia_rating_slider")
        val bMaiaIdx = singleStops.indexOf("engine_black_maia_rating_slider")
        val modelIdx = singleStops.indexOf("engine_maia_model_row")
        assertTrue(
            "Single Maia focus order must be dropdown -> desc -> licence -> white slider -> black slider -> model row: $singleStops",
            dropIdx >= 0 && descIdx == dropIdx + 1 && licIdx == descIdx + 1 &&
                wMaiaIdx == licIdx + 1 && bMaiaIdx == wMaiaIdx + 1 && modelIdx == bMaiaIdx + 1
        )

        // Move White slider to 1600 (index 10) and Black slider to 1200 (index 6).
        singleWhiteMaia.performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(10f) }
        singleBlackMaia.performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(6f) }
        composeRule.waitForIdle()
        assertEquals(1600, whiteMaiaRating)
        assertEquals(1200, blackMaiaRating)

        // 2. Classic and Strong show no Maia sliders at all.
        defaultEngine = EngineChoice.CLASSIC
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_white_maia_rating_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_black_maia_rating_slider").assertDoesNotExist()

        defaultEngine = EngineChoice.STRONG
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_white_maia_rating_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_black_maia_rating_slider").assertDoesNotExist()

        // 3. Stockfish keeps its own sliders and no Maia slider.
        defaultEngine = EngineChoice.STOCKFISH
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_white_maia_rating_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_black_maia_rating_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_white_rating_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("engine_black_rating_slider").performScrollTo().assertIsDisplayed()

        // 4. Dual mode with Maia only on White: exactly one Maia slider directly under White dropdown and above White description.
        separateEngines = true
        whiteEngine = EngineChoice.MAIA
        blackEngine = EngineChoice.CLASSIC
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_white_maia_rating_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("engine_black_maia_rating_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_white_rating_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_white_rating_slider").assertDoesNotExist()

        val dualStops = collectFocusStops(composeRule.onRoot().fetchSemanticsNode())
        val dwDropIdx = dualStops.indexOf("engine_white_dropdown")
        val dwMaiaIdx = dualStops.indexOf("engine_white_maia_rating_slider")
        val dwDescIdx = dualStops.indexOf("engine_white_description")
        val dwLicIdx = dualStops.indexOf("engine_white_maia_licence")
        val dModelIdx = dualStops.indexOf("engine_maia_model_row")
        assertTrue(
            "Dual Maia White focus order must be dropdown -> slider -> desc -> licence -> ... -> model row: $dualStops",
            dwDropIdx >= 0 && dwMaiaIdx == dwDropIdx + 1 && dwDescIdx == dwMaiaIdx + 1 &&
                dwLicIdx == dwDescIdx + 1 && dModelIdx > dwLicIdx
        )

        // 5. Dual mode with Maia on White and Stockfish on Black shows both sliders simultaneously with independent values.
        blackEngine = EngineChoice.STOCKFISH
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("engine_white_maia_rating_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("engine_black_rating_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("engine_black_rating_slider").performScrollTo().assertIsDisplayed()
        assertEquals(
            "1600",
            composeRule.onNodeWithTag("engine_white_maia_rating_slider")
                .fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)
        )
        assertEquals(
            StockfishRatings.DEFAULT_RATING.toString(),
            composeRule.onNodeWithTag("engine_black_rating_slider")
                .fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)
        )
    }

    @Test
    fun maiaRatingSliderOnSetupReplacesTheDifficultyPresets() {
        var opponentEngine by mutableStateOf(EngineChoice.MAIA)
        var stockfishRating by mutableIntStateOf(StockfishRatings.DEFAULT_RATING)
        var maiaRating by mutableIntStateOf(MaiaRatings.DEFAULT_RATING)

        composeRule.setContent {
            VsComputerSetupScreen(
                selectedColor = PieceColor.WHITE,
                selectedDifficulty = AiDifficulty.EASY,
                effectiveOpponentEngine = opponentEngine,
                stockfishRating = stockfishRating,
                maiaRating = maiaRating,
                onSelectColor = {},
                onSelectDifficulty = {},
                onStockfishRatingChange = { stockfishRating = it },
                onMaiaRatingChange = { maiaRating = it },
                onStart = {},
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        // 1. Maia opponent: Maia rating slider replaces heading, presets, and Stockfish checkbox.
        val slider = composeRule.onNodeWithTag("setup_maia_rating_slider")
        slider.performScrollTo().assertIsDisplayed()
        slider.assertContentDescriptionEquals("Maia rating")
        assertEquals("1500", slider.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription))
        composeRule.onNodeWithText("Choose difficulty").assertDoesNotExist()
        composeRule.onNodeWithTag("setup_difficulty_easy").assertDoesNotExist()
        composeRule.onNodeWithTag("setup_difficulty_medium").assertDoesNotExist()
        composeRule.onNodeWithTag("setup_difficulty_hard").assertDoesNotExist()
        composeRule.onNodeWithTag("setup_rating_slider_checkbox").assertDoesNotExist()

        val maiaStops = collectFocusStops(composeRule.onRoot().fetchSemanticsNode())
        val blackSideIdx = maiaStops.indexOf("setup_side_black")
        val engineDropIdx = maiaStops.indexOf("setup_engine_dropdown")
        val sliderIdx = maiaStops.indexOf("setup_maia_rating_slider")
        val startIdx = maiaStops.indexOf("setup_start_game")
        assertTrue(
            "Maia setup focus order must go side -> engine dropdown -> Maia slider -> Start: $maiaStops",
            blackSideIdx >= 0 && engineDropIdx > blackSideIdx &&
                sliderIdx == engineDropIdx + 1 && startIdx == sliderIdx + 1
        )

        slider.performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(15f) }
        composeRule.waitForIdle()
        assertEquals(2100, maiaRating)

        // 2. Stockfish opponent always shows rating slider with no checkbox or presets.
        opponentEngine = EngineChoice.STOCKFISH
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("setup_maia_rating_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("setup_rating_slider_checkbox").assertDoesNotExist()
        composeRule.onNodeWithText("Choose difficulty").assertDoesNotExist()
        composeRule.onNodeWithTag("setup_difficulty_easy").assertDoesNotExist()
        composeRule.onNodeWithTag("setup_difficulty_medium").assertDoesNotExist()
        composeRule.onNodeWithTag("setup_difficulty_hard").assertDoesNotExist()
        composeRule.onNodeWithTag("setup_stockfish_rating_slider").performScrollTo().assertIsDisplayed()

        // 3. Classic and Strong keep the three presets and heading unchanged, with no checkbox or Maia slider.
        opponentEngine = EngineChoice.CLASSIC
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("setup_maia_rating_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("setup_rating_slider_checkbox").assertDoesNotExist()
        composeRule.onNodeWithText("Choose difficulty").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("setup_difficulty_easy").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("setup_difficulty_medium").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("setup_difficulty_hard").performScrollTo().assertIsDisplayed()

        opponentEngine = EngineChoice.STRONG
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("setup_maia_rating_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("setup_rating_slider_checkbox").assertDoesNotExist()
        composeRule.onNodeWithText("Choose difficulty").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("setup_difficulty_easy").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("setup_difficulty_medium").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("setup_difficulty_hard").performScrollTo().assertIsDisplayed()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun maiaRatingIsStoredNormalizedAndUsedInTheGame() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("accessible_chess_settings", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val storage = SettingsStorage(context)

        // Round-trip valid ratings across all three Maia keys.
        storage.saveVsComputerMaiaRating(1800)
        storage.saveWhiteMaiaRating(1600)
        storage.saveBlackMaiaRating(1200)
        assertEquals(1800, prefs.getInt("vs_computer_maia_rating", -1))
        assertEquals(1600, prefs.getInt("white_maia_rating", -1))
        assertEquals(1200, prefs.getInt("black_maia_rating", -1))
        assertEquals(1800, storage.loadVsComputerMaiaRating())
        assertEquals(1600, storage.loadWhiteMaiaRating())
        assertEquals(1200, storage.loadBlackMaiaRating())

        // Invalid stored value reads back as 1500.
        prefs.edit()
            .putInt("vs_computer_maia_rating", 1234)
            .putInt("white_maia_rating", 9999)
            .putInt("black_maia_rating", 100)
            .commit()
        assertEquals(1500, storage.loadVsComputerMaiaRating())
        assertEquals(1500, storage.loadWhiteMaiaRating())
        assertEquals(1500, storage.loadBlackMaiaRating())

        // effectiveVsComputerMaiaRating returns normalized rating only when opponent is Maia.
        val classicState = ChessUiState(defaultEngine = EngineChoice.CLASSIC, vsComputerMaiaRating = 1900)
        assertNull(classicState.effectiveVsComputerMaiaRating(PieceColor.WHITE))
        val maiaState = ChessUiState(defaultEngine = EngineChoice.MAIA, vsComputerMaiaRating = 1900)
        assertEquals(1900, maiaState.effectiveVsComputerMaiaRating(PieceColor.WHITE))
        val invalidMaiaState = ChessUiState(defaultEngine = EngineChoice.MAIA, vsComputerMaiaRating = 777)
        assertEquals(1500, invalidMaiaState.effectiveVsComputerMaiaRating(PieceColor.WHITE))
        val dualState = ChessUiState(
            separateEnginesEnabled = true,
            whiteEngineChoice = EngineChoice.MAIA,
            blackEngineChoice = EngineChoice.STOCKFISH,
            vsComputerMaiaRating = 2000
        )
        assertNull(dualState.effectiveVsComputerMaiaRating(PieceColor.WHITE))
        assertEquals(2000, dualState.effectiveVsComputerMaiaRating(PieceColor.BLACK))

        // startVsComputerGame with Maia sets maiaRating in mode and omits difficulty level in announcement.
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val vm = ChessViewModel(
                computeDispatcher = dispatcher,
                aiDelayMs = 0L,
                demoMoveIntervalOverrideMs = 50L,
                initialSettingsStorage = storage
            )
            vm.selectDefaultEngine(EngineChoice.MAIA)
            vm.setVsComputerMaiaRating(1900)
            vm.startVsComputerGame(PieceColor.WHITE, AiDifficulty.HARD)

            val mode = vm.uiState.value.mode as GameMode.VsComputer
            assertEquals(EngineChoice.MAIA, mode.engine)
            assertEquals(1900, mode.maiaRating)
            assertEquals(
                "Play versus computer. You are playing white. White to move.",
                vm.uiState.value.lastAnnouncement
            )
            assertEquals(1900, storage.loadVsComputerMaiaRating())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun maiaRatingReachesTheEngineAndTheDemoStart() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val capturedElos = mutableListOf<Pair<Float, Float>>()

        try {
            MaiaEngine.resetForTest(
                testModelDir = java.io.File("/fake/maia"),
                activeModel = MaiaModel.M5
            ) { _, _ ->
                object : MaiaSession {
                    override fun moveLogits(tokens: FloatArray, eloSelf: Float, eloOppo: Float): FloatArray {
                        capturedElos.add(eloSelf to eloOppo)
                        return FloatArray(MaiaEngine.NUM_MOVE_LOGITS) { -10f }.apply { this[796] = 10f }
                    }
                    override fun close() {}
                }
            }

            // 1. Live demo with Maia as White at rating 2100 and Classic as Black at level 5.
            val vm = ChessViewModel(
                computeDispatcher = dispatcher,
                aiDelayMs = 0L,
                demoMoveIntervalOverrideMs = 50L
            )
            vm.setMaiaActiveModel(MaiaModel.M5)
            vm.setSeparateEnginesEnabled(true)
            vm.selectWhiteEngine(EngineChoice.MAIA)
            vm.selectBlackEngine(EngineChoice.CLASSIC)
            vm.setWhiteMaiaRating(2100)
            vm.startComputerDemo(whiteLevel = 5, blackLevel = 5, userSide = PieceColor.WHITE)

            val demoMode = vm.uiState.value.mode as GameMode.Demo
            assertEquals(2100, demoMode.whiteMaiaRating)
            assertNull(demoMode.blackMaiaRating)
            assertEquals(
                ChessStrings.demoStarted(
                    level = 5,
                    userSide = PieceColor.WHITE,
                    lang = AppLanguage.ENGLISH_US,
                    whiteStockfishRating = 2100,
                    blackStockfishRating = null
                ),
                vm.uiState.value.lastAnnouncement
            )
            assertTrue(vm.uiState.value.lastAnnouncement.contains("White rating 2100"))

            advanceTimeBy(70L)
            vm.stopDemo()
            assertTrue("Expected Maia engine to receive 2100 elo: $capturedElos", capturedElos.isNotEmpty())
            assertEquals(2100f, capturedElos.first().first, 0.001f)
            assertEquals(2100f, capturedElos.first().second, 0.001f)

            // 2. Stockfish on both sides keeps exact existing demoStarted wording.
            vm.selectWhiteEngine(EngineChoice.STOCKFISH)
            vm.selectBlackEngine(EngineChoice.STOCKFISH)
            vm.setWhiteStockfishRating(1500)
            vm.setBlackStockfishRating(2500)
            vm.startComputerDemo(whiteLevel = 4, blackLevel = 4, userSide = PieceColor.WHITE)
            assertEquals(
                ChessStrings.demoStarted(
                    level = 4,
                    userSide = PieceColor.WHITE,
                    lang = AppLanguage.ENGLISH_US,
                    whiteStockfishRating = 1500,
                    blackStockfishRating = 2500
                ),
                vm.uiState.value.lastAnnouncement
            )
            vm.stopDemo()
        } finally {
            MaiaEngine.resetForTest()
            Dispatchers.resetMain()
        }
    }
}
