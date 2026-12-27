package com.accessible.chess

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LearnFeatureRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `bottom nav shows Play on left and Learn on right on Start and LearnParts`() {
        var state = ChessUiState(screen = AppScreen.Start, selectedLanguage = AppLanguage.HINDI)
        composeRule.setContent {
            AccessibleChessApp(
                uiState = state,
                onStartTwoPlayers = {},
                onOpenVsComputerSetup = {},
                onOpenDemoSetup = {},
                onStartPuzzles = {},
                onOpenSettings = {},
                onSelectSetupColor = {},
                onSelectSetupDifficulty = {},
                onConfirmStartVsComputer = {},
                onSelectDemoSide = {},
                onSelectDemoWhiteLevel = {},
                onSelectDemoBlackLevel = {},
                onConfirmStartDemo = {},
                onStartPatternDemo = {},
                onSelectLanguage = {},
                onSelectEngine = {},
                onSelectVoice = {},
                onPlaySample = {},
                onOpenSoundPicker = {},
                onSelectBuiltInSound = { _, _ -> },
                onSelectCustomSound = { _, _ -> },
                onRemoveCustomSound = { _, _ -> },
                onChooseSoundFromFiles = {},
                onSaveSoundChoice = {},
                onBackFromSoundPicker = {},
                onBackToStart = {},
                onRequestLeaveGame = {},
                onConfirmLeaveGame = {},
                onCancelLeaveGame = {},
                onReturnFocusHandled = {},
                onSquareTap = {},
                onPromotionSelected = {},
                onPromotionCanceled = {},
                onUndo = {},
                onRepeat = {},
                onReadMyPieces = {},
                onPauseDemo = {},
                onResumeDemo = {},
                onHint = {},
                onNextPuzzle = {}
            )
        }
        composeRule.waitForIdle()

        val playBounds = composeRule.onNodeWithTag("nav_tab_play").getUnclippedBoundsInRoot()
        val learnBounds = composeRule.onNodeWithTag("nav_tab_learn").getUnclippedBoundsInRoot()
        assertTrue("Play tab must sit left of Learn tab", playBounds.left < learnBounds.left)
        composeRule.onNodeWithTag("nav_tab_play").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_learn").assertIsDisplayed()
    }

    @Test
    fun `lesson screen displays exact Hindi headings and paragraphs`() {
        composeRule.setContent {
            LearnLessonScreen(
                selectedLanguage = AppLanguage.HINDI,
                onListen = {},
                onStartPractice = {},
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("भाग 1: शतरंज और बोर्ड").assertExists()
        LearnContent.part1ParagraphsHindi.forEachIndexed { idx, paragraph ->
            composeRule.onNodeWithTag("learn_paragraph_$idx")
                .performScrollTo()
                .assertIsDisplayed()
            composeRule.onNodeWithText(paragraph).assertExists()
        }
        composeRule.onNodeWithTag("learn_listen_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("सुनो").assertExists()
        composeRule.onNodeWithTag("learn_practice_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("अभ्यास").assertExists()
    }

    @Test
    fun `lesson screen displays exact English headings and paragraphs`() {
        composeRule.setContent {
            LearnLessonScreen(
                selectedLanguage = AppLanguage.ENGLISH_US,
                onListen = {},
                onStartPractice = {},
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Part 1: Chess and the Board").assertExists()
        LearnContent.part1ParagraphsEnglish.forEachIndexed { idx, paragraph ->
            composeRule.onNodeWithTag("learn_paragraph_$idx")
                .performScrollTo()
                .assertIsDisplayed()
            composeRule.onNodeWithText(paragraph).assertExists()
        }
        composeRule.onNodeWithText("Listen").assertExists()
        composeRule.onNodeWithText("Practice").assertExists()
    }

    @Test
    fun `viewModel quiz and board flow queues speech without cutting off`() = runTest {
        val vm = ChessViewModel(computeDispatcher = UnconfinedTestDispatcher(testScheduler))
        vm.onLanguageUpdated(AppLanguage.HINDI, activeVoiceName = null, supportsHindi = true)

        val emitted = mutableListOf<AudioFeedbackEvent>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.audioEvents.collect { emitted.add(it) }
        }

        vm.openLearnTab()
        assertEquals(AppScreen.LearnParts, vm.uiState.value.screen)

        vm.openLearnLesson()
        assertEquals(AppScreen.LearnLesson, vm.uiState.value.screen)

        vm.listenLearnLesson()
        val listenEvent = emitted.last()
        assertEquals(LearnContent.lessonSpeechParts(AppLanguage.HINDI), listenEvent.queuedParts)
        assertTrue(listenEvent.forceRepeat)

        vm.startLearnPractice()
        assertEquals(AppScreen.LearnPracticeQuiz, vm.uiState.value.screen)
        assertEquals(0, vm.uiState.value.learnQuizIndex)
        val q1Event = emitted.last()
        assertTrue(q1Event.queuedParts!!.first().contains("बोर्ड पर कितनी फाइलें होती हैं?"))

        // Wrong answer stays on Q1 and speaks the right answer queued behind current speech.
        vm.answerLearnQuiz(optionIndex = 1)
        assertEquals(0, vm.uiState.value.learnQuizIndex)
        val wrongEvent = emitted.last()
        assertTrue(wrongEvent.queueBehindCurrent)
        assertTrue(wrongEvent.speech.contains("आठ"))

        // Correct answers advance Q1 -> Q2 -> Q3 -> empty board with queued praise + prompt.
        vm.answerLearnQuiz(optionIndex = 0)
        assertEquals(1, vm.uiState.value.learnQuizIndex)
        val q2Event = emitted.last()
        assertTrue(q2Event.queueBehindCurrent)
        assertEquals(3, q2Event.queuedParts!!.size)
        assertTrue(q2Event.queuedParts.first().contains("शाबाश"))
        assertTrue(q2Event.queuedParts[1].contains("ई चार में पहले क्या आता है?"))

        vm.answerLearnQuiz(optionIndex = 0)
        assertEquals(2, vm.uiState.value.learnQuizIndex)
        val q3Event = emitted.last()
        assertTrue(q3Event.queueBehindCurrent)
        assertTrue(q3Event.queuedParts!![1].contains("बाईं तरफ नीचे वाला कोना कौन सा है?"))

        vm.answerLearnQuiz(optionIndex = 0)
        assertEquals(AppScreen.LearnPracticeBoard, vm.uiState.value.screen)
        assertFalse(vm.uiState.value.learnBoardPracticeComplete)
        val boardStartEvent = emitted.last()
        assertTrue(boardStartEvent.queueBehindCurrent)
        assertEquals("ई फाइल पर क्लिक करो।", boardStartEvent.queuedParts!!.last())

        // Wrong square names the clicked square and does not complete the practice.
        vm.onLearnBoardSquareTap(Square(rank = 3, file = 0)) // a4
        assertFalse(vm.uiState.value.learnBoardPracticeComplete)
        val wrongSquareEvent = emitted.last()
        assertTrue(wrongSquareEvent.queueBehindCurrent)
        assertTrue(wrongSquareEvent.speech.contains("ए चार"))
        assertTrue(wrongSquareEvent.speech.contains("ई फाइल"))

        // Correct e-file square completes practice and allows returning to LearnParts.
        vm.onLearnBoardSquareTap(Square(rank = 3, file = 4)) // e4
        assertTrue(vm.uiState.value.learnBoardPracticeComplete)
        val rightSquareEvent = emitted.last()
        assertTrue(rightSquareEvent.queueBehindCurrent)
        assertTrue(rightSquareEvent.speech.contains("शाबाश"))

        vm.finishLearnPractice()
        assertEquals(AppScreen.LearnParts, vm.uiState.value.screen)

        collectJob.cancel()
    }

    @Test
    fun `empty practice board exposes all 64 clickable squares with Hindi empty labels and Next button`() {
        var complete by androidx.compose.runtime.mutableStateOf(false)
        var tapped by androidx.compose.runtime.mutableStateOf<Square?>(null)
        var nextClicked = false

        composeRule.setContent {
            LearnPracticeBoardScreen(
                selectedLanguage = AppLanguage.HINDI,
                tappedSquare = tapped,
                feedback = "",
                isComplete = complete,
                onSquareTap = { sq ->
                    tapped = sq
                    if (sq.file == 4) complete = true
                },
                onNext = { nextClicked = true },
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("learn_board_prompt").assertExists()
        composeRule.onNodeWithText("ई फाइल पर क्लिक करो।").assertExists()
        composeRule.onNodeWithTag("learn_next_button").assertDoesNotExist()

        for (rank in 0..7) {
            for (file in 0..7) {
                val sq = Square(rank, file)
                val node = composeRule.onNodeWithTag("learn_square_${sq.toAlgebraic()}")
                node.assertExists()
                val role = node.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role)
                assertEquals(Role.Button, role)
            }
        }

        composeRule.onNodeWithTag("learn_square_e4")
            .assertContentDescriptionEquals("ई चार, खाली")
            .performClick()
        composeRule.waitForIdle()

        assertTrue(complete)
        composeRule.onNodeWithTag("learn_next_button").performScrollTo().performClick()
        assertTrue(nextClicked)
    }

    @Test
    fun `empty practice board uses English empty labels when English is selected`() {
        composeRule.setContent {
            LearnPracticeBoardScreen(
                selectedLanguage = AppLanguage.ENGLISH_US,
                tappedSquare = null,
                feedback = "",
                isComplete = false,
                onSquareTap = {},
                onNext = {},
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Click on the e file.").assertExists()
        composeRule.onNodeWithTag("learn_square_e4")
            .assertContentDescriptionEquals("e four, empty")
        composeRule.onNodeWithTag("learn_square_a1")
            .assertContentDescriptionEquals("a one, empty")
        composeRule.onNodeWithTag("learn_square_h8")
            .assertContentDescriptionEquals("h eight, empty")
    }
}
