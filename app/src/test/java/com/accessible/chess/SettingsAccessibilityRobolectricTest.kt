package com.accessible.chess

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun settingsScreenHasVoiceSpeechRatePlaySampleSwipeOrderAndTwoMergedSwitches() {
        var speechRate by mutableFloatStateOf(1.0f)
        var moveExplanation by mutableStateOf(true)
        var moveAndExplanation by mutableStateOf(true)
        var turnAnnouncement by mutableStateOf(true)
        var samplePlayedAtRate: Float? = null

        composeRule.setContent {
            SettingsScreen(
                selectedLanguage = AppLanguage.ENGLISH_US,
                selectedEnginePackage = "pkg.tts",
                availableEngines = listOf(TtsEngineOption("pkg.tts", "Google TTS")),
                selectedVoiceName = "en-us-1",
                availableVoices = listOf(TtsVoiceOption("en-us-1", "English US · Voice 1", "en-US", false)),
                speechRate = speechRate,
                moveExplanationEnabled = moveExplanation,
                moveAndExplanationEnabled = moveAndExplanation,
                turnAnnouncementEnabled = turnAnnouncement,
                onSelectLanguage = {},
                onSelectEngine = {},
                onSelectVoice = {},
                onSpeechRateChange = { speechRate = it },
                onPlaySample = { samplePlayedAtRate = speechRate },
                onOpenSoundSettings = {},
                onToggleMoveExplanation = { moveExplanation = it },
                onToggleMoveAndExplanation = { moveAndExplanation = it },
                onToggleTurnAnnouncement = { turnAnnouncement = it },
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        // 1. Move delay and old split switches are completely removed.
        composeRule.onNodeWithTag("settings_move_delay_dropdown").assertDoesNotExist()
        composeRule.onNodeWithText("Move delay").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_move_announcement_switch").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_move_explanation_detail_switch").assertDoesNotExist()
        composeRule.onNodeWithText("Move announcement").assertDoesNotExist()
        composeRule.onNodeWithText("Move explanation detail").assertDoesNotExist()

        // 2. Verify TalkBack traversal order: Voice dropdown -> Speech rate slider -> Play sample
        val focusableTags = collectFocusStops(composeRule.onRoot().fetchSemanticsNode())
        val voiceIdx = focusableTags.indexOf("settings_voice_dropdown")
        val sliderIdx = focusableTags.indexOf("settings_speech_rate_slider")
        val sampleIdx = focusableTags.indexOf("settings_play_sample")
        assertTrue("Expected Voice, Speech rate slider, and Play sample in TalkBack focus stops: $focusableTags",
            voiceIdx >= 0 && sliderIdx >= 0 && sampleIdx >= 0)
        assertEquals("Speech rate slider must come directly after Voice dropdown", voiceIdx + 1, sliderIdx)
        assertEquals("One right swipe from Speech rate slider must land directly on Play sample", sliderIdx + 1, sampleIdx)

        // 3. Verify Speech rate slider semantics at default 1.0 and after adjusting to 1.4.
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

        // 4. Verify the 2 switches below Move explanation: "Move and explanation" and "Turn announcement".
        val mergedSwitch = composeRule.onNodeWithTag("settings_move_and_explanation_switch")
        val turnSwitch = composeRule.onNodeWithTag("settings_turn_announcement_switch")

        mergedSwitch.performScrollTo().assertIsOn()
        turnSwitch.performScrollTo().assertIsOn()
        assertEquals(Role.Switch, mergedSwitch.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        assertEquals(Role.Switch, turnSwitch.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        assertTrue(
            mergedSwitch.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)
                ?.any { it.text == "Move and explanation" } == true
        )

        // Turn Move and explanation OFF, then turn Move explanation OFF -> both hide without resetting!
        mergedSwitch.performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(moveAndExplanation)
        mergedSwitch.assertIsOff()

        composeRule.onNodeWithTag("settings_move_explanation_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(moveExplanation)
        mergedSwitch.assertDoesNotExist()
        turnSwitch.assertDoesNotExist()
        assertFalse("Saved Move and explanation value must NOT reset when hidden", moveAndExplanation)
        assertTrue("Saved Turn announcement value must NOT reset when hidden", turnAnnouncement)

        // Turn Move explanation back ON -> both reappear with their saved values!
        composeRule.onNodeWithTag("settings_move_explanation_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        mergedSwitch.performScrollTo().assertIsOff()
        turnSwitch.performScrollTo().assertIsOn()
    }

    @Test
    fun computerVsComputerRemovesStopDemoFromUiAndTalkBackWhileKeepingPauseResumeAndLeaveGame() {
        var uiState by mutableStateOf(
            ChessUiState(
                screen = AppScreen.Board,
                mode = GameMode.Demo(level = 2, userSide = PieceColor.WHITE),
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

        // 1. Stop Demo must NOT exist in the UI or TalkBack focus stops.
        composeRule.onNodeWithTag("control_stop_demo").assertDoesNotExist()
        composeRule.onNodeWithText("Stop demo").assertDoesNotExist()
        val runningStops = collectFocusStops(composeRule.onRoot().fetchSemanticsNode())
        assertFalse("Stop demo tag must not be reachable via TalkBack: $runningStops",
            runningStops.any { it.contains("stop_demo", ignoreCase = true) || it.contains("Stop demo", ignoreCase = true) })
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
}
