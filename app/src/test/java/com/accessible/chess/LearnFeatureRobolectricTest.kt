package com.accessible.chess

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertContentDescriptionContains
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    fun `parts list shows all four chapters in order`() {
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

        val b1 = composeRule.onNodeWithTag("learn_part_1").getUnclippedBoundsInRoot()
        val b2 = composeRule.onNodeWithTag("learn_part_2").getUnclippedBoundsInRoot()
        val b3 = composeRule.onNodeWithTag("learn_part_3").getUnclippedBoundsInRoot()
        val b4 = composeRule.onNodeWithTag("learn_part_4").getUnclippedBoundsInRoot()
        assertTrue(b1.top < b2.top && b2.top < b3.top && b3.top < b4.top)

        composeRule.onNodeWithText("भाग 1: शतरंज और बोर्ड").assertExists()
        composeRule.onNodeWithText("भाग 2: प्यादा").assertExists()
        composeRule.onNodeWithText("भाग 3: घोड़ा").assertExists()
        composeRule.onNodeWithText("भाग 4: हाथी").assertExists()

        composeRule.onNodeWithTag("learn_part_3").performClick()
        assertEquals(LearnContent.PART_3_ID, openedPartId)
        composeRule.onNodeWithTag("learn_part_4").performClick()
        assertEquals(LearnContent.PART_4_ID, openedPartId)
    }

    @Test
    fun `chapters 3 and 4 display exact Hindi and English lesson text`() {
        composeRule.setContent {
            LearnLessonScreen(
                selectedLanguage = AppLanguage.HINDI,
                partId = LearnContent.PART_3_ID,
                onListen = {},
                onStartPractice = {},
                onBack = {}
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("भाग 3: घोड़ा").assertExists()
        LearnContent.part3ParagraphsHindi.forEachIndexed { idx, p ->
            composeRule.onNodeWithTag("learn_paragraph_$idx").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText(p).assertExists()
        }
    }

    @Test
    fun `chapter 4 displays exact English lesson text`() {
        composeRule.setContent {
            LearnLessonScreen(
                selectedLanguage = AppLanguage.ENGLISH_US,
                partId = LearnContent.PART_4_ID,
                onListen = {},
                onStartPractice = {},
                onBack = {}
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Part 4: The Rook").assertExists()
        LearnContent.part4ParagraphsEnglish.forEachIndexed { idx, p ->
            composeRule.onNodeWithTag("learn_paragraph_$idx").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText(p).assertExists()
        }
    }

    @Test
    fun `all chapters have 4-option pools, 3+ practicals, variable 2-4 practical counts, and shuffled order without repeats`() {
        for (part in LearnContent.parts) {
            assertTrue("${part.id} must have at least 3 practical tasks", part.practicalPool.size >= 3)
            for (q in part.questionPool) {
                assertEquals(4, q.optionsHindi.size)
                assertEquals(4, q.optionsEnglish.size)
                assertEquals(4, q.optionsHindi.toSet().size)
                assertEquals(4, q.optionsEnglish.toSet().size)
                assertTrue(q.correctIndex in 0..3)
            }

            val practicalCounts = mutableSetOf<Int>()
            val firstItemTypes = mutableSetOf<Boolean>()
            val correctOptionIndices = mutableSetOf<Int>()

            for (seed in 1..40) {
                val items = LearnContent.buildMixedPracticeItems(part, random = Random(seed))
                val quizzes = items.filterIsInstance<LearnPracticeItem.Quiz>()
                val practicals = items.filterIsInstance<LearnPracticeItem.Practical>()

                assertTrue("Practical count must be 2..4", practicals.size in 2..4)
                assertEquals("No duplicate questions inside attempt", quizzes.size, quizzes.map { it.question.promptEnglish }.toSet().size)
                assertEquals("No duplicate practicals inside attempt", practicals.size, practicals.map { it.task.id }.toSet().size)

                practicalCounts.add(practicals.size)
                firstItemTypes.add(items.first() is LearnPracticeItem.Practical)
                quizzes.forEach { correctOptionIndices.add(it.question.correctIndex) }
            }

            assertTrue("${part.id} practical count should vary (got $practicalCounts)", practicalCounts.size >= 2)
            assertTrue("${part.id} should mix quiz and practical first (got $firstItemTypes)", firstItemTypes.size == 2)
            assertTrue("${part.id} should shuffle option indices (got $correctOptionIndices)", correctOptionIndices.size > 1)

            val firstAttempt = LearnContent.buildMixedPracticeItems(part, random = Random(5))
            val repeatAttempt = LearnContent.buildMixedPracticeItems(
                part = part,
                previousSignature = firstAttempt.map { it.signatureKey },
                random = Random(5)
            )
            assertNotEquals(firstAttempt.map { it.signatureKey }, repeatAttempt.map { it.signatureKey })
        }
    }

    @Test
    fun `chapter 2 full-board pawn practical validates non-pawn, two-square push, and any one-square pawn move`() {
        val task = LearnContent.part2Practicals.first { it.id == LearnPracticalTaskId.PAWN_ANY_ONE_STEP }
        val start = task.initialBoardState()
        assertEquals(32, start.board.count { it != null })
        assertEquals("कोई भी प्यादा एक खाना आगे बढ़ाओ।", task.promptHindi)

        // Non-pawn move: knight b1 -> c3
        val knightMove = ChessEngine.legalMovesFrom(start, Square(0, 1)).first { it.to == Square(2, 2) }
        val knightResult = LearnContent.validatePracticalMove(task, knightMove, AppLanguage.HINDI)
        assertTrue(knightResult is LearnMoveValidationResult.RetryTakeBack)
        assertTrue((knightResult as LearnMoveValidationResult.RetryTakeBack).message.contains("घोड़ा"))

        // Two-square pawn push: e2 -> e4
        val twoSqMove = ChessEngine.legalMovesFrom(start, Square(1, 4)).first { it.to == Square(3, 4) }
        val twoSqResult = LearnContent.validatePracticalMove(task, twoSqMove, AppLanguage.HINDI)
        assertTrue(twoSqResult is LearnMoveValidationResult.RetryTakeBack)
        assertTrue((twoSqResult as LearnMoveValidationResult.RetryTakeBack).message.contains("दो खाने"))

        // Any pawn one square forward: a2 -> a3
        val oneSqMove = ChessEngine.legalMovesFrom(start, Square(1, 0)).first { it.to == Square(2, 0) }
        val okResult = LearnContent.validatePracticalMove(task, oneSqMove, AppLanguage.HINDI)
        assertTrue(okResult is LearnMoveValidationResult.Success)
    }

    @Test
    fun `chapter 3 knight practical uses prepared b1-d2-d5 position and rejects pawn moves`() {
        val task = LearnContent.part3Practicals.first { it.id == LearnPracticalTaskId.KNIGHT_ANY_MOVE_B1 }
        val state = task.initialBoardState()
        assertEquals("घोड़े को चलाओ।", task.promptHindi)
        assertEquals(Piece(PieceColor.WHITE, PieceType.KNIGHT), state.pieceAt(Square(0, 1)))
        assertEquals(Piece(PieceColor.WHITE, PieceType.PAWN), state.pieceAt(Square(1, 3)))
        assertEquals(Piece(PieceColor.BLACK, PieceType.PAWN), state.pieceAt(Square(4, 3)))
        assertEquals(3, state.board.count { it != null })

        // Moving pawn must say it is not a knight and take the move back.
        val pawnMove = ChessEngine.legalMovesFrom(state, Square(1, 3)).first { it.to == Square(2, 3) }
        val pawnResult = LearnContent.validatePracticalMove(task, pawnMove, AppLanguage.HINDI)
        assertTrue(pawnResult is LearnMoveValidationResult.RetryTakeBack)
        assertTrue((pawnResult as LearnMoveValidationResult.RetryTakeBack).message.contains("प्यादा"))

        // Any legal knight move succeeds.
        val knightMoves = ChessEngine.legalMovesFrom(state, Square(0, 1))
        assertTrue(knightMoves.isNotEmpty())
        knightMoves.forEach { move ->
            val res = LearnContent.validatePracticalMove(task, move, AppLanguage.HINDI)
            assertTrue("Expected success for knight move $move", res is LearnMoveValidationResult.Success)
        }
    }

    @Test
    fun `chapter 4 rook practical uses a1 rook with clear a file and first rank and rejects non-rook`() {
        val task = LearnContent.part4Practicals.first { it.id == LearnPracticalTaskId.ROOK_ANY_MOVE_A1 }
        val state = task.initialBoardState()
        assertEquals("हाथी को चलाओ।", task.promptHindi)
        assertEquals(Piece(PieceColor.WHITE, PieceType.ROOK), state.pieceAt(Square(0, 0)))
        assertEquals(1, state.board.count { it != null })

        val rookMoves = ChessEngine.legalMovesFrom(state, Square(0, 0))
        assertEquals(14, rookMoves.size)
        rookMoves.forEach { move ->
            val res = LearnContent.validatePracticalMove(task, move, AppLanguage.HINDI)
            assertTrue("Expected success for rook move $move", res is LearnMoveValidationResult.Success)
        }

        // Also confirm non-rook rejection on the h1 rook + pawn task.
        val h1Task = LearnContent.part4Practicals.first { it.id == LearnPracticalTaskId.ROOK_ANY_MOVE_H1 }
        val h1State = h1Task.initialBoardState()
        val pawnMove = ChessEngine.legalMovesFrom(h1State, Square(3, 2)).first()
        val pawnRes = LearnContent.validatePracticalMove(h1Task, pawnMove, AppLanguage.HINDI)
        assertTrue(pawnRes is LearnMoveValidationResult.RetryTakeBack)
        assertTrue((pawnRes as LearnMoveValidationResult.RetryTakeBack).message.contains("प्यादा"))
    }

    @Test
    fun `chapter 2 full-board practical UI shows Play tab board and controls without Hint or Show Moves`() {
        val task = LearnContent.part2Practicals.first { it.id == LearnPracticalTaskId.PAWN_ANY_ONE_STEP }
        val uiState = ChessUiState(
            screen = AppScreen.LearnPracticeBoard,
            selectedLanguage = AppLanguage.HINDI,
            activeLearnPartId = LearnContent.PART_2_ID,
            learnBoardTask = task,
            learnBoardState = task.initialBoardState()
        )
        composeRule.setContent {
            LearnPracticeBoardScreen(
                selectedLanguage = AppLanguage.HINDI,
                partId = LearnContent.PART_2_ID,
                task = task,
                uiState = uiState,
                tappedSquare = null,
                feedback = "",
                isComplete = false,
                onSquareTap = {},
                onNext = {},
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("कोई भी प्यादा एक खाना आगे बढ़ाओ।").assertExists()
        composeRule.onNodeWithTag("chess_board").assertExists()
        composeRule.onNodeWithTag("square_e2").assertContentDescriptionContains("सफ़ेद प्यादा", substring = true)
        composeRule.onNodeWithTag("square_b1").assertContentDescriptionContains("सफ़ेद घोड़ा", substring = true)
        composeRule.onNodeWithTag("square_a1").assertContentDescriptionContains("सफ़ेद हाथी", substring = true)

        // All Play controls present except Hint.
        composeRule.onNodeWithTag("control_speak_move").performScrollTo().assertExists()
        composeRule.onNodeWithTag("control_move_history").performScrollTo().assertExists()
        composeRule.onNodeWithTag("control_white_pieces").performScrollTo().assertExists()
        composeRule.onNodeWithTag("control_black_pieces").performScrollTo().assertExists()
        composeRule.onNodeWithTag("control_undo").performScrollTo().assertExists()
        composeRule.onNodeWithTag("control_repeat_announcement").performScrollTo().assertExists()
        composeRule.onNodeWithTag("control_read_my_pieces").performScrollTo().assertExists()
        composeRule.onNodeWithTag("control_live_hint").assertDoesNotExist()
        composeRule.onNodeWithTag("control_hint").assertDoesNotExist()

        // All 64 squares clickable with Role.Button.
        for (rank in 0..7) {
            for (file in 0..7) {
                val sq = Square(rank, file)
                val node = composeRule.onNodeWithTag("square_${sq.toAlgebraic()}")
                node.assertExists()
                val role = node.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role)
                assertEquals(Role.Button, role)
            }
        }
    }

    @Test
    fun `viewModel executes mixed practice end to end and takes wrong moves back`() = runTest {
        val vm = ChessViewModel(
            computeDispatcher = UnconfinedTestDispatcher(testScheduler),
            learnRandom = Random(12)
        )
        vm.onLanguageUpdated(AppLanguage.HINDI, activeVoiceName = null, supportsHindi = true)

        val emitted = mutableListOf<AudioFeedbackEvent>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.audioEvents.collect { emitted.add(it) }
        }

        vm.openLearnTab()
        vm.openLearnLesson(LearnContent.PART_2_ID)
        vm.startLearnPractice()

        val items = vm.uiState.value.learnPracticeItems
        assertTrue(items.isNotEmpty())
        assertTrue(items.count { it is LearnPracticeItem.Practical } in 2..4)

        var safety = 0
        while (vm.uiState.value.screen != AppScreen.LearnParts && safety < 25) {
            safety++
            val state = vm.uiState.value
            when (val current = state.learnPracticeItems[state.learnPracticeIndex]) {
                is LearnPracticeItem.Quiz -> {
                    vm.answerLearnQuiz(current.question.correctIndex)
                }
                is LearnPracticeItem.Practical -> {
                    // First verify wrong piece / 2-square rejection takes move back on PAWN_ANY_ONE_STEP.
                    if (current.task.id == LearnPracticalTaskId.PAWN_ANY_ONE_STEP) {
                        val before = vm.uiState.value.learnBoardState
                        vm.onLearnBoardSquareTap(Square(0, 1)) // knight b1
                        vm.onLearnBoardSquareTap(Square(2, 2)) // c3
                        assertEquals(before, vm.uiState.value.learnBoardState)
                        assertFalse(vm.uiState.value.learnBoardPracticeComplete)
                        assertTrue(emitted.last().speech.contains("घोड़ा"))
                        assertNotNull(vm.uiState.value.learnBoardFeedback)

                        vm.onLearnBoardSquareTap(Square(1, 4)) // pawn e2
                        vm.onLearnBoardSquareTap(Square(3, 4)) // e4 (two squares)
                        assertEquals(before, vm.uiState.value.learnBoardState)
                        assertFalse(vm.uiState.value.learnBoardPracticeComplete)
                        assertTrue(emitted.last().speech.contains("दो खाने"))
                    }
                    val targetFile = when (current.task.id) {
                        LearnPracticalTaskId.PAWN_E_ONE_STEP -> 4
                        LearnPracticalTaskId.PAWN_D_ONE_STEP -> 3
                        LearnPracticalTaskId.PAWN_C_ONE_STEP -> 2
                        else -> 0
                    }
                    vm.onLearnBoardSquareTap(Square(1, targetFile))
                    vm.onLearnBoardSquareTap(Square(2, targetFile))
                    assertTrue(vm.uiState.value.learnBoardPracticeComplete)
                    assertNull(vm.uiState.value.learnBoardSelectedSquare)
                    vm.finishLearnPractice()
                }
            }
        }

        assertEquals(AppScreen.LearnParts, vm.uiState.value.screen)
        collectJob.cancel()
    }
}
