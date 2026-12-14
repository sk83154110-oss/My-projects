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
    fun settingsStoragePersistsSpeechRateAndThreeSpokenPartSwitches() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = SettingsStorage(context)

        // Defaults
        assertEquals(1.0f, storage.loadSpeechRate(), 0.0001f)
        assertTrue(storage.loadMoveAnnouncementEnabled())
        assertTrue(storage.loadMoveExplanationDetailEnabled())
        assertTrue(storage.loadTurnAnnouncementEnabled())

        // Save new values and reload from a fresh SettingsStorage instance (simulating app restart).
        storage.saveSpeechRate(1.6f)
        storage.saveMoveAnnouncementEnabled(false)
        storage.saveMoveExplanationDetailEnabled(true)
        storage.saveTurnAnnouncementEnabled(false)

        val reloaded = SettingsStorage(context)
        assertEquals(1.6f, reloaded.loadSpeechRate(), 0.0001f)
        assertFalse(reloaded.loadMoveAnnouncementEnabled())
        assertTrue(reloaded.loadMoveExplanationDetailEnabled())
        assertFalse(reloaded.loadTurnAnnouncementEnabled())
    }

    @Test
    fun settingsScreenHasVoiceSpeechRatePlaySampleSwipeOrderAndIndependentSwitches() {
        var speechRate by mutableFloatStateOf(1.0f)
        var moveExplanation by mutableStateOf(true)
        var moveAnnouncement by mutableStateOf(true)
        var moveDetail by mutableStateOf(true)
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
                moveAnnouncementEnabled = moveAnnouncement,
                moveExplanationDetailEnabled = moveDetail,
                turnAnnouncementEnabled = turnAnnouncement,
                onSelectLanguage = {},
                onSelectEngine = {},
                onSelectVoice = {},
                onSpeechRateChange = { speechRate = it },
                onPlaySample = { samplePlayedAtRate = speechRate },
                onOpenSoundSettings = {},
                onToggleMoveExplanation = { moveExplanation = it },
                onToggleMoveAnnouncement = { moveAnnouncement = it },
                onToggleMoveExplanationDetail = { moveDetail = it },
                onToggleTurnAnnouncement = { turnAnnouncement = it },
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        // 1. Move delay dropdown is completely removed.
        composeRule.onNodeWithTag("settings_move_delay_dropdown").assertDoesNotExist()
        composeRule.onNodeWithText("Move delay").assertDoesNotExist()

        // 2. Verify TalkBack traversal order: Voice dropdown -> Speech rate slider -> Play sample
        // with NO separate heading or extra value focus stop between them!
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

        // Play sample uses the updated speech rate.
        composeRule.onNodeWithTag("settings_play_sample").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1.4f, samplePlayedAtRate ?: -1f, 0.0001f)

        // 4. Verify the 3 independent switches appear below Move explanation with Role.Switch and preserve state when hidden.
        val moveAnnSwitch = composeRule.onNodeWithTag("settings_move_announcement_switch")
        val detailSwitch = composeRule.onNodeWithTag("settings_move_explanation_detail_switch")
        val turnSwitch = composeRule.onNodeWithTag("settings_turn_announcement_switch")

        moveAnnSwitch.performScrollTo().assertIsOn()
        detailSwitch.performScrollTo().assertIsOn()
        turnSwitch.performScrollTo().assertIsOn()
        assertEquals(Role.Switch, moveAnnSwitch.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        assertEquals(Role.Switch, detailSwitch.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        assertEquals(Role.Switch, turnSwitch.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))

        // Turn Move announcement OFF, then turn Move explanation OFF -> all 3 hide without resetting!
        moveAnnSwitch.performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(moveAnnouncement)
        moveAnnSwitch.assertIsOff()

        composeRule.onNodeWithTag("settings_move_explanation_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(moveExplanation)
        moveAnnSwitch.assertDoesNotExist()
        detailSwitch.assertDoesNotExist()
        turnSwitch.assertDoesNotExist()
        assertFalse("Saved Move announcement value must NOT reset when hidden", moveAnnouncement)
        assertTrue(moveDetail)
        assertTrue(turnAnnouncement)

        // Turn Move explanation back ON -> all 3 reappear with their saved values!
        composeRule.onNodeWithTag("settings_move_explanation_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        moveAnnSwitch.performScrollTo().assertIsOff()
        detailSwitch.performScrollTo().assertIsOn()
        turnSwitch.performScrollTo().assertIsOn()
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
