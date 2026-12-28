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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LearnFeatureRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `bottom nav shows Play on left and Learn on right on Start`() {
        val state = ChessUiState(screen = AppScreen.Start, selectedLanguage = AppLanguage.HINDI)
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
    fun `parts list shows Chapter 1 followed by Chapter 2`() {
        var openedPartId: String? = null
        composeRule.setContent {
            LearnPartsScreen(
                selectedLanguage = AppLanguage.HINDI,
                onOpenPart = { openedPartId = it },
                onSelectPlay = {},
                onSelectLearn = {}
            )
        }
        composeRule.waitForIdle()

        val part1Bounds = composeRule.onNodeWithTag("learn_part_1").getUnclippedBoundsInRoot()
        val part2Bounds = composeRule.onNodeWithTag("learn_part_2").getUnclippedBoundsInRoot()
        assertTrue("Part 2 must sit below Part 1", part1Bounds.top < part2Bounds.top)
        composeRule.onNodeWithText("भाग 1: शतरंज और बोर्ड").assertExists()
        composeRule.onNodeWithText("भाग 2: प्यादा").assertExists()

        composeRule.onNodeWithTag("learn_part_2").performClick()
        assertEquals(LearnContent.PART_2_ID, openedPartId)
    }

    @Test
    fun `lesson screen displays exact Hindi headings and paragraphs for Part 1`() {
        composeRule.setContent {
            LearnLessonScreen(
                selectedLanguage = AppLanguage.HINDI,
                partId = LearnContent.PART_1_ID,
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
    fun `lesson screen displays exact Hindi and English text for Part 2 The Pawn`() {
        composeRule.setContent {
            LearnLessonScreen(
                selectedLanguage = AppLanguage.HINDI,
                partId = LearnContent.PART_2_ID,
                onListen = {},
                onStartPractice = {},
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("भाग 2: प्यादा").assertExists()
        LearnContent.part2ParagraphsHindi.forEachIndexed { idx, paragraph ->
            composeRule.onNodeWithTag("learn_paragraph_$idx")
                .performScrollTo()
                .assertIsDisplayed()
            composeRule.onNodeWithText(paragraph).assertExists()
        }
    }

    @Test
    fun `lesson screen displays exact English text for Part 2 The Pawn`() {
        composeRule.setContent {
            LearnLessonScreen(
                selectedLanguage = AppLanguage.ENGLISH_US,
                partId = LearnContent.PART_2_ID,
                onListen = {},
                onStartPractice = {},
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Part 2: The Pawn").assertExists()
        LearnContent.part2ParagraphsEnglish.forEachIndexed { idx, paragraph ->
            composeRule.onNodeWithTag("learn_paragraph_$idx")
                .performScrollTo()
                .assertIsDisplayed()
            composeRule.onNodeWithText(paragraph).assertExists()
        }
        composeRule.onNodeWithText("Listen").assertExists()
        composeRule.onNodeWithText("Practice").assertExists()
    }

    @Test
    fun `every question has four unique options and repeat attempts shuffle questions and options`() {
        for (part in LearnContent.parts) {
            for (q in part.questionPool) {
                assertEquals(4, q.optionsHindi.size)
                assertEquals(4, q.optionsEnglish.size)
                assertEquals(4, q.optionsHindi.toSet().size)
                assertEquals(4, q.optionsEnglish.toSet().size)
                assertTrue(q.correctIndex in 0..3)
            }
        }

        val attempt1 = LearnContent.buildShuffledPracticeQuiz(LearnContent.part1, random = Random(10))
        val attempt2 = LearnContent.buildShuffledPracticeQuiz(
            part = LearnContent.part1,
            previousPrompts = attempt1.map { it.promptEnglish },
            random = Random(10)
        )
        assertEquals(3, attempt1.size)
        assertEquals(3, attempt1.map { it.promptEnglish }.toSet().size)
        assertEquals(3, attempt2.size)
        assertEquals(3, attempt2.map { it.promptEnglish }.toSet().size)
        assertNotEquals(attempt1.map { it.promptEnglish }, attempt2.map { it.promptEnglish })

        // Verify option order shuffles away from always placing correct answer at index 0.
        val samplePool = (1..20).map { seed ->
            LearnContent.buildShuffledPracticeQuiz(LearnContent.part2, random = Random(seed))
        }.flatten()
        assertTrue(samplePool.all { it.optionsHindi.size == 4 && it.optionsEnglish.size == 4 })
        assertTrue(samplePool.map { it.correctIndex }.toSet().size > 1)
    }

    @Test
    fun `viewModel Part 1 shuffled quiz and board flow queues speech without cutting off`() = runTest {
        val vm = ChessViewModel(
            computeDispatcher = UnconfinedTestDispatcher(testScheduler),
            learnRandom = Random(42)
        )
        vm.onLanguageUpdated(AppLanguage.HINDI, activeVoiceName = null, supportsHindi = true)

        val emitted = mutableListOf<AudioFeedbackEvent>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.audioEvents.collect { emitted.add(it) }
        }

        vm.openLearnTab()
        vm.openLearnLesson(LearnContent.PART_1_ID)
        vm.listenLearnLesson()
        assertEquals(LearnContent.part1.speechParts(AppLanguage.HINDI), emitted.last().queuedParts)

        vm.startLearnPractice()
        val questions = vm.uiState.value.learnQuizQuestions
        assertEquals(3, questions.size)
        assertEquals(3, questions.map { it.promptEnglish }.toSet().size)
        assertTrue(questions.all { it.optionsHindi.size == 4 })

        val q0 = questions[0]
        val wrongOption = (0..3).first { it != q0.correctIndex }
        vm.answerLearnQuiz(wrongOption)
        assertEquals(0, vm.uiState.value.learnQuizIndex)
        assertTrue(emitted.last().queueBehindCurrent)
        assertTrue(emitted.last().speech.contains(q0.correctAnswer(AppLanguage.HINDI)))

        questions.forEachIndexed { idx, q ->
            vm.answerLearnQuiz(q.correctIndex)
            assertTrue(emitted.last().queueBehindCurrent)
            if (idx < questions.lastIndex) {
                assertEquals(idx + 1, vm.uiState.value.learnQuizIndex)
                assertTrue(emitted.last().queuedParts!!.first().contains("शाबाश"))
            }
        }

        assertEquals(AppScreen.LearnPracticeBoard, vm.uiState.value.screen)
        assertEquals("ई फाइल पर क्लिक करो।", emitted.last().queuedParts!!.last())

        vm.onLearnBoardSquareTap(Square(rank = 3, file = 0)) // a4
        assertFalse(vm.uiState.value.learnBoardPracticeComplete)
        assertTrue(emitted.last().speech.contains("ए चार"))

        vm.onLearnBoardSquareTap(Square(rank = 3, file = 4)) // e4
        assertTrue(vm.uiState.value.learnBoardPracticeComplete)
        assertTrue(emitted.last().speech.contains("शाबाश"))

        vm.finishLearnPractice()
        assertEquals(AppScreen.LearnParts, vm.uiState.value.screen)

        collectJob.cancel()
    }

    @Test
    fun `viewModel Part 2 runs 4 shuffled questions and white pawn e2 to e3 practical`() = runTest {
        val vm = ChessViewModel(
            computeDispatcher = UnconfinedTestDispatcher(testScheduler),
            learnRandom = Random(7)
        )
        vm.onLanguageUpdated(AppLanguage.HINDI, activeVoiceName = null, supportsHindi = true)

        val emitted = mutableListOf<AudioFeedbackEvent>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.audioEvents.collect { emitted.add(it) }
        }

        vm.openLearnTab()
        vm.openLearnLesson(LearnContent.PART_2_ID)
        assertEquals(LearnContent.PART_2_ID, vm.uiState.value.activeLearnPartId)

        vm.listenLearnLesson()
        assertEquals(LearnContent.part2.speechParts(AppLanguage.HINDI), emitted.last().queuedParts)

        vm.startLearnPractice()
        val questions = vm.uiState.value.learnQuizQuestions
        assertEquals(4, questions.size)
        assertEquals(4, questions.map { it.promptEnglish }.toSet().size)
        assertTrue(questions.all { it.optionsHindi.size == 4 && it.optionsEnglish.size == 4 })

        questions.forEach { q ->
            vm.answerLearnQuiz(q.correctIndex)
        }

        assertEquals(AppScreen.LearnPracticeBoard, vm.uiState.value.screen)
        assertEquals("प्यादे को एक खाना आगे बढ़ाओ।", emitted.last().queuedParts!!.last())

        // Wrong square names the square and explains straight forward one square.
        vm.onLearnBoardSquareTap(Square(rank = 3, file = 4)) // e4 (two squares ahead)
        assertFalse(vm.uiState.value.learnBoardPracticeComplete)
        val wrongMsg = emitted.last().speech
        assertTrue(wrongMsg.contains("ई चार"))
        assertTrue(wrongMsg.contains("प्यादा सीधा आगे एक खाना चलता है"))

        // Target square e3 completes the practical.
        vm.onLearnBoardSquareTap(Square(rank = 2, file = 4)) // e3
        assertTrue(vm.uiState.value.learnBoardPracticeComplete)
        assertTrue(emitted.last().speech.contains("शाबाश"))

        vm.finishLearnPractice()
        assertEquals(AppScreen.LearnParts, vm.uiState.value.screen)

        collectJob.cancel()
    }

    @Test
    fun `Part 2 practical board shows white pawn on e2 moves to e3 on completion and keeps all 64 squares clickable`() {
        var complete by mutableStateOf(false)
        var tapped by mutableStateOf<Square?>(null)
        var nextClicked = false

        composeRule.setContent {
            LearnPracticeBoardScreen(
                selectedLanguage = AppLanguage.HINDI,
                partId = LearnContent.PART_2_ID,
                tappedSquare = tapped,
                feedback = "",
                isComplete = complete,
                onSquareTap = { sq ->
                    tapped = sq
                    if (sq == LearnContent.PART_2_PAWN_TARGET) complete = true
                },
                onNext = { nextClicked = true },
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("प्यादे को एक खाना आगे बढ़ाओ।").assertExists()
        composeRule.onNodeWithTag("learn_square_e2")
            .assertContentDescriptionEquals("ई दो, सफ़ेद प्यादा")
        composeRule.onNodeWithTag("learn_square_e3")
            .assertContentDescriptionEquals("ई तीन, खाली")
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

        composeRule.onNodeWithTag("learn_square_e3").performClick()
        composeRule.waitForIdle()

        assertTrue(complete)
        composeRule.onNodeWithTag("learn_square_e2")
            .assertContentDescriptionEquals("ई दो, खाली")
        composeRule.onNodeWithTag("learn_square_e3")
            .assertContentDescriptionEquals("ई तीन, सफ़ेद प्यादा")
        composeRule.onNodeWithTag("learn_next_button").performScrollTo().performClick()
        assertTrue(nextClicked)
    }

    @Test
    fun `empty practice board uses English empty labels when English is selected`() {
        composeRule.setContent {
            LearnPracticeBoardScreen(
                selectedLanguage = AppLanguage.ENGLISH_US,
                partId = LearnContent.PART_1_ID,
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
