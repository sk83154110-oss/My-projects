package com.accessible.chess

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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
    fun `learn tab shows English heading, bottom label, chapter and part labels, and list semantics in Hindi mode`() {
        var openedPartId: String? = null
        var openedSectionId: String? = null
        composeRule.setContent {
            LearnPartsScreen(
                selectedLanguage = AppLanguage.HINDI,
                onOpenPart = { openedPartId = it },
                onOpenSection = { openedSectionId = it },
                onSelectPlay = {},
                onSelectLearn = {}
            )
        }
        composeRule.waitForIdle()

        assertEquals("Learn", LearnContent.learnHeading(AppLanguage.HINDI))
        assertEquals("Learn", LearnContent.learnHeading(AppLanguage.ENGLISH_US))
        assertEquals("Learn", LearnContent.tabLearnLabel())
        assertEquals(2, LearnContent.tabEntries.size)

        // Both heading and bottom tab always read "Learn" even in Hindi mode.
        val learnNodes = composeRule.onAllNodesWithText("Learn", useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertEquals("Expected heading and bottom nav label to both read Learn", 2, learnNodes.size)
        composeRule.onNodeWithText("सीखें", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("nav_tab_learn").assertIsDisplayed()

        val bChapter = composeRule.onNodeWithTag("learn_part_1").getUnclippedBoundsInRoot()
        val bSection = composeRule.onNodeWithTag("learn_section_1").getUnclippedBoundsInRoot()
        assertTrue("Chapter row must sit above section row", bChapter.top < bSection.top)

        // Chapters 2..6 must not appear on the top-level Learn tab.
        for (i in 2..6) {
            composeRule.onNodeWithTag("learn_part_$i").assertDoesNotExist()
        }

        // Fixed English visible labels even when app language is Hindi.
        composeRule.onNodeWithText("Part 1: Chess and the Board", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("The Pieces", useUnmergedTree = true).assertExists()

        // Exact single TalkBack announcement with English kind words and English number words.
        val chapterNode = composeRule.onNodeWithTag("learn_part_1")
        chapterNode.assertContentDescriptionEquals("Part 1: Chess and the Board, chapter")
        val chapterSemantics = chapterNode.fetchSemanticsNode()
        assertEquals(Role.Button, chapterSemantics.config.getOrNull(SemanticsProperties.Role))
        assertEquals(1f, chapterSemantics.config.getOrNull(SemanticsProperties.TraversalIndex))
        val chapterItemInfo = chapterSemantics.config.getOrNull(SemanticsProperties.CollectionItemInfo)
        assertNotNull("Chapter row must declare CollectionItemInfo", chapterItemInfo)
        assertEquals(0, chapterItemInfo!!.rowIndex)
        assertEquals(1, chapterItemInfo.rowSpan)
        assertEquals(0, chapterItemInfo.columnIndex)
        assertEquals(1, chapterItemInfo.columnSpan)

        val sectionNode = composeRule.onNodeWithTag("learn_section_1")
        sectionNode.assertContentDescriptionEquals("The Pieces, part, five chapters")
        val sectionSemantics = sectionNode.fetchSemanticsNode()
        assertEquals(Role.Button, sectionSemantics.config.getOrNull(SemanticsProperties.Role))
        assertEquals(2f, sectionSemantics.config.getOrNull(SemanticsProperties.TraversalIndex))
        val sectionItemInfo = sectionSemantics.config.getOrNull(SemanticsProperties.CollectionItemInfo)
        assertNotNull("Section row must declare CollectionItemInfo", sectionItemInfo)
        assertEquals(1, sectionItemInfo!!.rowIndex)
        assertEquals(1, sectionItemInfo.rowSpan)
        assertEquals(0, sectionItemInfo.columnIndex)
        assertEquals(1, sectionItemInfo.columnSpan)

        val listInfo = chapterSemantics.parent?.config?.getOrNull(SemanticsProperties.CollectionInfo)
        assertNotNull("Learn tab list container must declare CollectionInfo", listInfo)
        assertEquals(2, listInfo!!.rowCount)
        assertEquals(1, listInfo.columnCount)

        chapterNode.performClick()
        assertEquals(LearnContent.PART_1_ID, openedPartId)
        sectionNode.performClick()
        assertEquals(LearnContent.SECTION_THE_PIECES_ID, openedSectionId)
    }

    @Test
    fun `learn tab announces chapter and part labels in English with singular and plural word counts`() {
        composeRule.setContent {
            LearnPartsScreen(
                selectedLanguage = AppLanguage.ENGLISH_US,
                onOpenPart = {},
                onOpenSection = {},
                onSelectPlay = {},
                onSelectLearn = {}
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("learn_part_1")
            .assertContentDescriptionEquals("Part 1: Chess and the Board, chapter")
        composeRule.onNodeWithTag("learn_section_1")
            .assertContentDescriptionEquals("The Pieces, part, five chapters")

        val singleChapterSection = LearnSection(
            id = "single",
            titleEnglish = "Basics",
            partIds = listOf(LearnContent.PART_1_ID)
        )
        assertEquals(
            "Basics, part, one chapter",
            LearnContent.sectionRowSpokenLabel(singleChapterSection, AppLanguage.HINDI)
        )
        assertEquals(
            "Basics, part, one chapter",
            LearnContent.sectionRowSpokenLabel(singleChapterSection, AppLanguage.ENGLISH_US)
        )
    }

    @Test
    fun `section screen lists all five piece chapters in order with English names, heading, back button, and bottom nav`() {
        var openedPartId: String? = null
        var backClicked = false
        composeRule.setContent {
            LearnSectionScreen(
                selectedLanguage = AppLanguage.HINDI,
                sectionId = LearnContent.SECTION_THE_PIECES_ID,
                onOpenPart = { openedPartId = it },
                onBack = { backClicked = true },
                onSelectPlay = {},
                onSelectLearn = {}
            )
        }
        composeRule.waitForIdle()

        val headingNode = composeRule.onNodeWithTag("learn_section_heading")
        headingNode.assertExists()
        assertNotNull(headingNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Heading))
        assertEquals(1f, headingNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.TraversalIndex))
        composeRule.onNodeWithText("The Pieces").assertExists()

        val backNode = composeRule.onNodeWithTag("learn_section_back")
        backNode.assertExists()
        assertEquals(0f, backNode.fetchSemanticsNode().config.getOrNull(SemanticsProperties.TraversalIndex))

        // Bottom navigation bar remains visible and working.
        composeRule.onNodeWithTag("nav_tab_play").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_learn").assertIsDisplayed()

        // Part 1 is not inside the section.
        composeRule.onNodeWithTag("learn_part_1").assertDoesNotExist()

        val expected = listOf(
            2 to "Part 2: The Pawn",
            3 to "Part 3: The Knight",
            4 to "Part 4: The Rook",
            5 to "Part 5: The Bishop",
            6 to "Part 6: The Queen"
        )
        val bounds = expected.map { (num, _) ->
            composeRule.onNodeWithTag("learn_part_$num").getUnclippedBoundsInRoot()
        }
        for (i in 0 until bounds.lastIndex) {
            assertTrue("Part ${i + 2} must sit above Part ${i + 3}", bounds[i].top < bounds[i + 1].top)
        }
        expected.forEachIndexed { idx, (num, englishTitle) ->
            val node = composeRule.onNodeWithTag("learn_part_$num")
            node.assertContentDescriptionEquals("$englishTitle, chapter")
            val semantics = node.fetchSemanticsNode()
            assertEquals(Role.Button, semantics.config.getOrNull(SemanticsProperties.Role))
            assertEquals((idx + 2).toFloat(), semantics.config.getOrNull(SemanticsProperties.TraversalIndex))
            val itemInfo = semantics.config.getOrNull(SemanticsProperties.CollectionItemInfo)
            assertNotNull("Section row $num must declare CollectionItemInfo", itemInfo)
            assertEquals(idx, itemInfo!!.rowIndex)
            assertEquals(1, itemInfo.rowSpan)
            assertEquals(0, itemInfo.columnIndex)
            assertEquals(1, itemInfo.columnSpan)
        }

        val sectionListInfo = composeRule.onNodeWithTag("learn_part_2")
            .fetchSemanticsNode().parent?.config?.getOrNull(SemanticsProperties.CollectionInfo)
        assertNotNull("Section list container must declare CollectionInfo", sectionListInfo)
        assertEquals(5, sectionListInfo!!.rowCount)
        assertEquals(1, sectionListInfo.columnCount)

        composeRule.onNodeWithTag("learn_part_5").performScrollTo().performClick()
        assertEquals(LearnContent.PART_5_ID, openedPartId)
        backNode.performScrollTo().performClick()
        assertTrue(backClicked)
    }

    @Test
    fun `practical prompts name the piece square in English notation for chapters 2 to 6 and preserve unchanged tasks`() {
        val allTasks = LearnContent.parts.flatMap { it.practicalPool }.associateBy { it.id }

        val expectedUpdated = mapOf(
            LearnPracticalTaskId.PAWN_CAPTURE to ("e4 वाले प्यादे से कैप्चर करो।" to "Capture with the pawn on e4."),
            LearnPracticalTaskId.KNIGHT_ANY_MOVE_B1 to ("b1 वाले घोड़े को चलाओ।" to "Move the knight on b1."),
            LearnPracticalTaskId.KNIGHT_CAPTURE_F3 to ("f3 वाले घोड़े से कैप्चर करो।" to "Capture with the knight on f3."),
            LearnPracticalTaskId.KNIGHT_ANY_MOVE_G1 to ("g1 वाले घोड़े को चलाओ।" to "Move the knight on g1."),
            LearnPracticalTaskId.KNIGHT_CAPTURE_D4 to ("d4 वाले घोड़े से कैप्चर करो।" to "Capture with the knight on d4."),
            LearnPracticalTaskId.ROOK_ANY_MOVE_A1 to ("a1 वाले हाथी को चलाओ।" to "Move the rook on a1."),
            LearnPracticalTaskId.ROOK_CAPTURE_A1_A5 to ("a1 वाले हाथी से कैप्चर करो।" to "Capture with the rook on a1."),
            LearnPracticalTaskId.ROOK_ANY_MOVE_H1 to ("h1 वाले हाथी को चलाओ।" to "Move the rook on h1."),
            LearnPracticalTaskId.ROOK_CAPTURE_H1_D1 to ("h1 वाले हाथी से कैप्चर करो।" to "Capture with the rook on h1."),
            LearnPracticalTaskId.BISHOP_MOVE_C1 to ("c1 वाले ऊँट को चलाओ।" to "Move the bishop on c1."),
            LearnPracticalTaskId.BISHOP_CAPTURE_C1_F4 to ("c1 वाले ऊँट से कैप्चर करो।" to "Capture with the bishop on c1."),
            LearnPracticalTaskId.BISHOP_MOVE_F1 to ("f1 वाले ऊँट को चलाओ।" to "Move the bishop on f1."),
            LearnPracticalTaskId.BISHOP_CAPTURE_F1_C4 to ("f1 वाले ऊँट से कैप्चर करो।" to "Capture with the bishop on f1."),
            LearnPracticalTaskId.QUEEN_MOVE_D1 to ("d1 वाली रानी को चलाओ।" to "Move the queen on d1."),
            LearnPracticalTaskId.QUEEN_CAPTURE_D1_D6 to ("d1 वाली रानी से कैप्चर करो।" to "Capture with the queen on d1."),
            LearnPracticalTaskId.QUEEN_MOVE_E4 to ("e4 वाली रानी को चलाओ।" to "Move the queen on e4."),
            LearnPracticalTaskId.QUEEN_CAPTURE_D1_H5 to ("d1 वाली रानी से कैप्चर करो।" to "Capture with the queen on d1.")
        )
        assertEquals(17, expectedUpdated.size)
        expectedUpdated.forEach { (id, prompts) ->
            val task = requireNotNull(allTasks[id]) { "Missing task $id" }
            assertEquals("$id Hindi prompt", prompts.first, task.promptHindi)
            assertEquals("$id English prompt", prompts.second, task.promptEnglish)
        }

        // Verify unchanged pawn prompts.
        assertEquals(
            "कोई भी प्यादा एक खाना आगे बढ़ाओ।",
            allTasks[LearnPracticalTaskId.PAWN_ANY_ONE_STEP]?.promptHindi
        )
        assertEquals(
            "Move any pawn one square forward.",
            allTasks[LearnPracticalTaskId.PAWN_ANY_ONE_STEP]?.promptEnglish
        )
        assertEquals(
            "कोई भी प्यादा दो खाने आगे बढ़ाओ।",
            allTasks[LearnPracticalTaskId.PAWN_TWO_SQUARE_FIRST_MOVE]?.promptHindi
        )
        assertEquals(
            "Move any pawn two squares forward.",
            allTasks[LearnPracticalTaskId.PAWN_TWO_SQUARE_FIRST_MOVE]?.promptEnglish
        )
        assertEquals(
            "h7 वाले प्यादे को h8 पर ले आकर ऊँट, हाथी, रानी या घोड़ा में से किसी एक में बदलिए।",
            allTasks[LearnPracticalTaskId.PAWN_PROMOTION]?.promptHindi
        )
        assertEquals(
            "Take the pawn on h7 to h8 and change it into a bishop, rook, queen or knight.",
            allTasks[LearnPracticalTaskId.PAWN_PROMOTION]?.promptEnglish
        )
        assertEquals(4, LearnContent.part1Practicals.size)
    }

    @Test
    fun `viewModel opens section and returns to Learn tab on back`() = runTest {
        val vm = ChessViewModel(computeDispatcher = UnconfinedTestDispatcher(testScheduler))
        vm.onLanguageUpdated(AppLanguage.HINDI, activeVoiceName = null, supportsHindi = true)

        vm.openLearnTab()
        assertEquals(AppScreen.LearnParts, vm.uiState.value.screen)

        vm.openLearnSection(LearnContent.SECTION_THE_PIECES_ID)
        assertEquals(AppScreen.LearnSection, vm.uiState.value.screen)
        assertEquals(LearnContent.SECTION_THE_PIECES_ID, vm.uiState.value.activeLearnSectionId)

        vm.backFromLearnSection()
        assertEquals(AppScreen.LearnParts, vm.uiState.value.screen)

        // Spoken lesson title stays English while lesson paragraphs stay Hindi.
        vm.openLearnLesson(LearnContent.PART_5_ID)
        val speechParts = LearnContent.partById(LearnContent.PART_5_ID).speechParts(AppLanguage.HINDI)
        assertEquals("Part 5: The Bishop", speechParts.first())
        assertEquals(LearnContent.part5ParagraphsHindi, speechParts.drop(1))
    }

    @Test
    fun `chapters 5 and 6 display exact Hindi and English lesson text`() {
        composeRule.setContent {
            LearnLessonScreen(
                selectedLanguage = AppLanguage.HINDI,
                partId = LearnContent.PART_5_ID,
                onListen = {},
                onStartPractice = {},
                onBack = {}
            )
        }
        composeRule.waitForIdle()
        // Chapter heading is always English even when app language is Hindi.
        composeRule.onNodeWithText("Part 5: The Bishop").assertExists()
        val expectedPart5Hi = listOf(
            "ऊँट तिरछे चलता है।",
            "वह जितने खाने चाहे चल सकता है, एक से सात तक।",
            "ऊँट सीधा नहीं चलता, न फाइल पर, न रैंक पर।",
            "ऊँट हमेशा अपने रंग के खाने पर ही रहता है।",
            "ऊँट दूसरे मोहरों के ऊपर से नहीं कूद सकता।",
            "शुरू में हर तरफ दो ऊँट होते हैं, राजा और रानी के बगल में।"
        )
        assertEquals(expectedPart5Hi, LearnContent.part5ParagraphsHindi)
        expectedPart5Hi.forEachIndexed { idx, p ->
            composeRule.onNodeWithTag("learn_paragraph_$idx").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText(p).assertExists()
        }

        val expectedPart5En = listOf(
            "A bishop moves diagonally.",
            "It can move as many squares as it likes, from one to seven.",
            "A bishop does not move straight, along a file or a rank.",
            "A bishop always stays on squares of its own colour.",
            "A bishop cannot jump over other pieces.",
            "Each side starts with two bishops, next to the king and queen."
        )
        assertEquals(expectedPart5En, LearnContent.part5ParagraphsEnglish)

        val expectedPart6Hi = listOf(
            "रानी बोर्ड की सबसे ताकतवर मोहरा है।",
            "वह हाथी और ऊँट दोनों की तरह चलती है। सीधी लाइन में भी, और तिरछे भी।",
            "वह जितने खाने चाहे चल सकती है, एक से सात तक।",
            "रानी दूसरे मोहरों के ऊपर से नहीं कूद सकती।",
            "शुरू में हर तरफ एक रानी होती है। सफ़ेद रानी सफ़ेद खाने पर, काली रानी काले खाने पर।"
        )
        assertEquals(expectedPart6Hi, LearnContent.part6ParagraphsHindi)

        val expectedPart6En = listOf(
            "The queen is the most powerful piece on the board.",
            "She moves like a rook and a bishop together, in a straight line and diagonally.",
            "She can move as many squares as she likes, from one to seven.",
            "The queen cannot jump over other pieces.",
            "Each side starts with one queen. The white queen starts on a white square and the black queen on a black square."
        )
        assertEquals(expectedPart6En, LearnContent.part6ParagraphsEnglish)
    }

    @Test
    fun `chapter 6 displays exact English lesson text`() {
        composeRule.setContent {
            LearnLessonScreen(
                selectedLanguage = AppLanguage.ENGLISH_US,
                partId = LearnContent.PART_6_ID,
                onListen = {},
                onStartPractice = {},
                onBack = {}
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Part 6: The Queen").assertExists()
        LearnContent.part6ParagraphsEnglish.forEachIndexed { idx, p ->
            composeRule.onNodeWithTag("learn_paragraph_$idx").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText(p).assertExists()
        }
    }

    @Test
    fun `all chapters strictly run all MCQ questions before all practical tasks with variable 2-4 counts and no repeats`() {
        assertEquals(6, LearnContent.parts.size)
        for (part in LearnContent.parts) {
            assertTrue("${part.id} must have at least 4 practical tasks", part.practicalPool.size >= 4)
            for (q in part.questionPool) {
                assertEquals(4, q.optionsHindi.size)
                assertEquals(4, q.optionsEnglish.size)
                assertEquals(4, q.optionsHindi.toSet().size)
                assertEquals(4, q.optionsEnglish.toSet().size)
                assertTrue(q.correctIndex in 0..3)
            }

            val questionCounts = mutableSetOf<Int>()
            val practicalCounts = mutableSetOf<Int>()
            val correctOptionIndices = mutableSetOf<Int>()

            for (seed in 1..60) {
                val items = LearnContent.buildMixedPracticeItems(part, random = Random(seed))
                val quizzes = items.filterIsInstance<LearnPracticeItem.Quiz>()
                val practicals = items.filterIsInstance<LearnPracticeItem.Practical>()

                assertTrue("${part.id} question count must be 2..4", quizzes.size in 2..4)
                assertTrue("${part.id} practical count must be 2..4", practicals.size in 2..4)
                assertEquals("No duplicate questions inside attempt", quizzes.size, quizzes.map { it.question.promptEnglish }.toSet().size)
                assertEquals("No duplicate practicals inside attempt", practicals.size, practicals.map { it.task.id }.toSet().size)

                // Strict two-block order: every Quiz precedes every Practical.
                val firstPracticalIndex = items.indexOfFirst { it is LearnPracticeItem.Practical }
                val lastQuizIndex = items.indexOfLast { it is LearnPracticeItem.Quiz }
                assertTrue("${part.id} must place all quizzes before all practicals", lastQuizIndex < firstPracticalIndex)

                questionCounts.add(quizzes.size)
                practicalCounts.add(practicals.size)
                quizzes.forEach { correctOptionIndices.add(it.question.correctIndex) }
            }

            assertTrue("${part.id} question count should vary (got $questionCounts)", questionCounts.size >= 2)
            assertTrue("${part.id} practical count should vary (got $practicalCounts)", practicalCounts.size >= 2)
            assertTrue("${part.id} should shuffle option indices (got $correctOptionIndices)", correctOptionIndices.size > 1)

            val firstAttempt = LearnContent.buildMixedPracticeItems(part, random = Random(5))
            val repeatAttempt = LearnContent.buildMixedPracticeItems(
                part = part,
                previousSignature = firstAttempt.map { it.signatureKey },
                random = Random(5)
            )
            assertNotEquals(firstAttempt.map { it.signatureKey }, repeatAttempt.map { it.signatureKey })
            val repeatFirstPractical = repeatAttempt.indexOfFirst { it is LearnPracticeItem.Practical }
            val repeatLastQuiz = repeatAttempt.indexOfLast { it is LearnPracticeItem.Quiz }
            assertTrue(repeatLastQuiz < repeatFirstPractical)
        }
    }

    @Test
    fun `every single practical task across chapters 1 to 6 loads its required piece and can be legally completed`() {
        // Chapter 1: empty board tap tasks
        for (task in LearnContent.part1Practicals) {
            val state = task.initialBoardState()
            assertEquals(LearnPracticalKind.EMPTY_BOARD_TAP, task.kind)
            assertEquals(0, state.board.count { it != null })
            val hasTarget = (0..7).any { r ->
                (0..7).any { f -> LearnContent.isEmptyBoardTarget(task, Square(r, f)) }
            }
            assertTrue("${task.id} must have a valid target square", hasTarget)
        }

        // Chapters 2–6: full board move/capture/promotion tasks
        val boardChapters = listOf(
            LearnContent.part2,
            LearnContent.part3,
            LearnContent.part4,
            LearnContent.part5,
            LearnContent.part6
        )
        for (part in boardChapters) {
            for (task in part.practicalPool) {
                val state = task.initialBoardState()
                assertEquals("${task.id} must be FULL_BOARD_MOVE", LearnPracticalKind.FULL_BOARD_MOVE, task.kind)
                assertEquals("${task.id} must be Active so legalMovesFrom works", GameStatus.Active, state.status)
                val requiredType = requireNotNull(task.requiredPieceType) { "${task.id} must specify requiredPieceType" }
                val pieceSquares = (0..63)
                    .map { Square(it / 8, it % 8) }
                    .filter { state.pieceAt(it) == Piece(PieceColor.WHITE, requiredType) }
                assertTrue("${task.id} board must contain white $requiredType", pieceSquares.isNotEmpty())

                val legalMoves = pieceSquares.flatMap { ChessEngine.legalMovesFrom(state, it) }
                assertTrue("${task.id} must have legal moves for white $requiredType", legalMoves.isNotEmpty())

                val winningMoves = legalMoves.filter {
                    LearnContent.validatePracticalMove(task, it, AppLanguage.HINDI) is LearnMoveValidationResult.Success
                }
                assertTrue("${task.id} must have at least one winning legal move", winningMoves.isNotEmpty())

                if (task.requiresCapture) {
                    val capMove = winningMoves.first()
                    assertTrue("${task.id} winning move must be a capture", capMove.isCapture)
                    val targetSq = capMove.to
                    assertNotNull("${task.id} target square must hold an enemy piece", state.pieceAt(targetSq))
                    val after = ChessEngine.applyMove(state, capMove)
                    assertEquals(Piece(PieceColor.WHITE, requiredType), after.pieceAt(targetSq))
                    assertEquals(state.board.count { it != null } - 1, after.board.count { it != null })
                }

                if (task.requiresPromotion) {
                    assertEquals(
                        "h7 वाले प्यादे को h8 पर ले आकर ऊँट, हाथी, रानी या घोड़ा में से किसी एक में बदलिए।",
                        task.promptHindi
                    )
                    assertEquals(
                        "Take the pawn on h7 to h8 and change it into a bishop, rook, queen or knight.",
                        task.promptEnglish
                    )
                    val promoTypes = winningMoves.mapNotNull { it.promotion }.toSet()
                    assertEquals(
                        setOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT),
                        promoTypes
                    )
                }

                // If another white piece exists on the board, moving it must be rejected and named.
                val otherWhiteSquares = (0..63)
                    .map { Square(it / 8, it % 8) }
                    .filter {
                        val p = state.pieceAt(it)
                        p != null && p.color == PieceColor.WHITE && p.type != requiredType
                    }
                for (otherSq in otherWhiteSquares) {
                    val otherMoves = ChessEngine.legalMovesFrom(state, otherSq)
                    if (otherMoves.isNotEmpty()) {
                        val wrongMove = otherMoves.first()
                        val res = LearnContent.validatePracticalMove(task, wrongMove, AppLanguage.HINDI)
                        assertTrue("${task.id} must reject non-$requiredType move", res is LearnMoveValidationResult.RetryTakeBack)
                        val expectedName = ChessStrings.pieceTypeName(wrongMove.piece.type, AppLanguage.HINDI)
                        assertTrue(
                            "Rejection message should name $expectedName: ${(res as LearnMoveValidationResult.RetryTakeBack).message}",
                            res.message.contains(expectedName)
                        )
                        break
                    }
                }
            }
        }
    }

    @Test
    fun `exact required positions match specification for chapters 2 to 6`() {
        val pawnCap = LearnContent.part2Practicals.first { it.id == LearnPracticalTaskId.PAWN_CAPTURE }.initialBoardState()
        assertEquals(Piece(PieceColor.WHITE, PieceType.PAWN), pawnCap.pieceAt(Square.fromAlgebraic("e4")))
        assertEquals(Piece(PieceColor.BLACK, PieceType.PAWN), pawnCap.pieceAt(Square.fromAlgebraic("d5")))

        val pawnPromo = LearnContent.part2Practicals.first { it.id == LearnPracticalTaskId.PAWN_PROMOTION }.initialBoardState()
        assertEquals(Piece(PieceColor.WHITE, PieceType.PAWN), pawnPromo.pieceAt(Square.fromAlgebraic("h7")))
        assertNull(pawnPromo.pieceAt(Square.fromAlgebraic("h8")))

        val knightMove = LearnContent.part3Practicals.first { it.id == LearnPracticalTaskId.KNIGHT_ANY_MOVE_B1 }.initialBoardState()
        assertEquals(Piece(PieceColor.WHITE, PieceType.KNIGHT), knightMove.pieceAt(Square.fromAlgebraic("b1")))
        assertEquals(Piece(PieceColor.WHITE, PieceType.PAWN), knightMove.pieceAt(Square.fromAlgebraic("d2")))
        assertEquals(Piece(PieceColor.BLACK, PieceType.PAWN), knightMove.pieceAt(Square.fromAlgebraic("d5")))

        val knightCap = LearnContent.part3Practicals.first { it.id == LearnPracticalTaskId.KNIGHT_CAPTURE_F3 }.initialBoardState()
        assertEquals(Piece(PieceColor.WHITE, PieceType.KNIGHT), knightCap.pieceAt(Square.fromAlgebraic("f3")))
        assertEquals(Piece(PieceColor.BLACK, PieceType.PAWN), knightCap.pieceAt(Square.fromAlgebraic("e5")))

        val rookCap = LearnContent.part4Practicals.first { it.id == LearnPracticalTaskId.ROOK_CAPTURE_A1_A5 }.initialBoardState()
        assertEquals(Piece(PieceColor.WHITE, PieceType.ROOK), rookCap.pieceAt(Square.fromAlgebraic("a1")))
        assertEquals(Piece(PieceColor.BLACK, PieceType.PAWN), rookCap.pieceAt(Square.fromAlgebraic("a5")))

        val bishopMove = LearnContent.part5Practicals.first { it.id == LearnPracticalTaskId.BISHOP_MOVE_C1 }.initialBoardState()
        assertEquals(Piece(PieceColor.WHITE, PieceType.BISHOP), bishopMove.pieceAt(Square.fromAlgebraic("c1")))

        val bishopCap = LearnContent.part5Practicals.first { it.id == LearnPracticalTaskId.BISHOP_CAPTURE_C1_F4 }.initialBoardState()
        assertEquals(Piece(PieceColor.WHITE, PieceType.BISHOP), bishopCap.pieceAt(Square.fromAlgebraic("c1")))
        assertEquals(Piece(PieceColor.BLACK, PieceType.PAWN), bishopCap.pieceAt(Square.fromAlgebraic("f4")))

        val queenMove = LearnContent.part6Practicals.first { it.id == LearnPracticalTaskId.QUEEN_MOVE_D1 }.initialBoardState()
        assertEquals(Piece(PieceColor.WHITE, PieceType.QUEEN), queenMove.pieceAt(Square.fromAlgebraic("d1")))

        val queenCap = LearnContent.part6Practicals.first { it.id == LearnPracticalTaskId.QUEEN_CAPTURE_D1_D6 }.initialBoardState()
        assertEquals(Piece(PieceColor.WHITE, PieceType.QUEEN), queenCap.pieceAt(Square.fromAlgebraic("d1")))
        assertEquals(Piece(PieceColor.BLACK, PieceType.PAWN), queenCap.pieceAt(Square.fromAlgebraic("d6")))
    }

    @Test
    fun `chapter 3 knight practical UI renders real knight on b1 and never empty board`() {
        val task = LearnContent.part3Practicals.first { it.id == LearnPracticalTaskId.KNIGHT_ANY_MOVE_B1 }
        val staleUiState = ChessUiState(
            screen = AppScreen.LearnPracticeBoard,
            selectedLanguage = AppLanguage.HINDI,
            activeLearnPartId = LearnContent.PART_3_ID,
            learnBoardTask = null,
            learnBoardState = ChessEngine.createState(emptyMap())
        )
        composeRule.setContent {
            LearnPracticeBoardScreen(
                selectedLanguage = AppLanguage.HINDI,
                partId = LearnContent.PART_3_ID,
                task = task,
                uiState = staleUiState,
                tappedSquare = null,
                feedback = "",
                isComplete = false,
                onSquareTap = {},
                onNext = {},
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("chess_board").assertExists()
        composeRule.onNodeWithTag("learn_empty_board").assertDoesNotExist()
        composeRule.onNodeWithTag("square_b1").assertContentDescriptionContains("सफ़ेद घोड़ा", substring = true)
        composeRule.onNodeWithTag("square_d2").assertContentDescriptionContains("सफ़ेद प्यादा", substring = true)
        composeRule.onNodeWithTag("square_d5").assertContentDescriptionContains("काला प्यादा", substring = true)
    }

    @Test
    fun `announcement settings shows question and options announcement toggles`() {
        var qToggled: Boolean? = null
        var oToggled: Boolean? = null
        composeRule.setContent {
            AnnouncementSettingsScreen(
                selectedLanguage = AppLanguage.HINDI,
                selectedEnginePackage = null,
                availableEngines = emptyList(),
                selectedVoiceName = null,
                availableVoices = emptyList(),
                questionAnnouncementEnabled = true,
                optionsAnnouncementEnabled = true,
                onSelectLanguage = {},
                onSelectEngine = {},
                onSelectVoice = {},
                onPlaySample = {},
                onToggleQuestionAnnouncement = { qToggled = it },
                onToggleOptionsAnnouncement = { oToggled = it },
                onBack = {}
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_question_announcement_switch").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("settings_options_announcement_switch").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(false, qToggled)
        assertEquals(false, oToggled)
    }

    @Test
    fun `viewModel honors question and options announcement toggles for quizzes and practicals`() = runTest {
        val vm = ChessViewModel(
            computeDispatcher = UnconfinedTestDispatcher(testScheduler),
            learnRandom = Random(7)
        )
        vm.onLanguageUpdated(AppLanguage.HINDI, activeVoiceName = null, supportsHindi = true)

        val emitted = mutableListOf<AudioFeedbackEvent>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.audioEvents.collect { emitted.add(it) }
        }

        // 1. Question OFF, Options ON: MCQ speaks only options; Practical speaks no task prompt.
        vm.setQuestionAnnouncementEnabled(false)
        vm.setOptionsAnnouncementEnabled(true)
        vm.openLearnTab()
        vm.openLearnLesson(LearnContent.PART_3_ID)
        vm.startLearnPractice()

        val firstItem = vm.uiState.value.learnPracticeItems.first() as LearnPracticeItem.Quiz
        assertEquals(1, emitted.last().queuedParts.orEmpty().size)
        assertTrue(emitted.last().queuedParts.orEmpty().first().startsWith("विकल्प:"))
        assertFalse(emitted.last().queuedParts.orEmpty().first().contains(firstItem.question.promptHindi))

        // 2. Question ON, Options OFF: MCQ speaks only question.
        emitted.clear()
        vm.setQuestionAnnouncementEnabled(true)
        vm.setOptionsAnnouncementEnabled(false)
        vm.startLearnPractice()
        val q2 = vm.uiState.value.learnPracticeItems.first() as LearnPracticeItem.Quiz
        assertEquals(listOf(q2.question.promptHindi), emitted.last().queuedParts)

        // 3. Both OFF: MCQ speaks nothing at all.
        emitted.clear()
        vm.setQuestionAnnouncementEnabled(false)
        vm.setOptionsAnnouncementEnabled(false)
        vm.startLearnPractice()
        assertTrue(emitted.isEmpty())

        // 4. Question OFF silences practical task prompt too (only praise prefix if advancing).
        val items = vm.uiState.value.learnPracticeItems
        var idx = 0
        while (idx < items.size && items[idx] is LearnPracticeItem.Quiz) {
            emitted.clear()
            vm.answerLearnQuiz((items[idx] as LearnPracticeItem.Quiz).question.correctIndex)
            idx++
        }
        assertEquals(AppScreen.LearnPracticeBoard, vm.uiState.value.screen)
        val task = vm.uiState.value.learnBoardTask!!
        assertFalse(emitted.last().queuedParts.orEmpty().any { it.contains(task.promptHindi) })

        collectJob.cancel()
    }

    @Test
    fun `viewModel executes chapter 2 two-block practice including pawn capture and promotion dialog`() = runTest {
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
        val firstPractical = items.indexOfFirst { it is LearnPracticeItem.Practical }
        val lastQuiz = items.indexOfLast { it is LearnPracticeItem.Quiz }
        assertTrue(lastQuiz < firstPractical)

        var safety = 0
        while (vm.uiState.value.screen != AppScreen.LearnParts && safety < 25) {
            safety++
            val state = vm.uiState.value
            when (val current = state.learnPracticeItems[state.learnPracticeIndex]) {
                is LearnPracticeItem.Quiz -> vm.answerLearnQuiz(current.question.correctIndex)
                is LearnPracticeItem.Practical -> {
                    when (current.task.id) {
                        LearnPracticalTaskId.PAWN_ANY_ONE_STEP -> {
                            val before = vm.uiState.value.learnBoardState
                            vm.onLearnBoardSquareTap(Square.fromAlgebraic("b1"))
                            vm.onLearnBoardSquareTap(Square.fromAlgebraic("c3"))
                            assertEquals(before, vm.uiState.value.learnBoardState)
                            assertFalse(vm.uiState.value.learnBoardPracticeComplete)
                            assertTrue(emitted.last().speech.contains("घोड़ा"))

                            vm.onLearnBoardSquareTap(Square.fromAlgebraic("e2"))
                            vm.onLearnBoardSquareTap(Square.fromAlgebraic("e4"))
                            assertEquals(before, vm.uiState.value.learnBoardState)
                            assertTrue(emitted.last().speech.contains("दो खाने"))

                            vm.onLearnBoardSquareTap(Square.fromAlgebraic("a2"))
                            vm.onLearnBoardSquareTap(Square.fromAlgebraic("a3"))
                        }
                        LearnPracticalTaskId.PAWN_TWO_SQUARE_FIRST_MOVE -> {
                            val before = vm.uiState.value.learnBoardState
                            vm.onLearnBoardSquareTap(Square.fromAlgebraic("a2"))
                            vm.onLearnBoardSquareTap(Square.fromAlgebraic("a3"))
                            assertEquals(before, vm.uiState.value.learnBoardState)
                            assertFalse(vm.uiState.value.learnBoardPracticeComplete)

                            vm.onLearnBoardSquareTap(Square.fromAlgebraic("e2"))
                            vm.onLearnBoardSquareTap(Square.fromAlgebraic("e4"))
                        }
                        LearnPracticalTaskId.PAWN_CAPTURE -> {
                            vm.onLearnBoardSquareTap(Square.fromAlgebraic("e4"))
                            vm.onLearnBoardSquareTap(Square.fromAlgebraic("d5"))
                            assertEquals(
                                Piece(PieceColor.WHITE, PieceType.PAWN),
                                vm.uiState.value.learnBoardState.pieceAt(Square.fromAlgebraic("d5"))
                            )
                            assertEquals(1, vm.uiState.value.learnBoardState.board.count { it != null })
                        }
                        LearnPracticalTaskId.PAWN_PROMOTION -> {
                            vm.onLearnBoardSquareTap(Square.fromAlgebraic("h7"))
                            vm.onLearnBoardSquareTap(Square.fromAlgebraic("h8"))
                            assertNotNull("Promotion dialog must open on h8", vm.uiState.value.learnPendingPromotion)
                            assertEquals(4, vm.uiState.value.learnPendingPromotion!!.options.size)
                            assertFalse(vm.uiState.value.learnBoardPracticeComplete)
                            vm.onLearnPromotionSelected(PieceType.BISHOP)
                            assertNull(vm.uiState.value.learnPendingPromotion)
                            assertEquals(
                                Piece(PieceColor.WHITE, PieceType.BISHOP),
                                vm.uiState.value.learnBoardState.pieceAt(Square.fromAlgebraic("h8"))
                            )
                        }
                        else -> Unit
                    }
                    assertTrue(vm.uiState.value.learnBoardPracticeComplete)
                    vm.finishLearnPractice()
                }
            }
        }

        assertEquals(AppScreen.LearnParts, vm.uiState.value.screen)
        collectJob.cancel()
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
        composeRule.onNodeWithTag("control_speak_move").performScrollTo().assertExists()
        composeRule.onNodeWithTag("control_move_history").performScrollTo().assertExists()
        composeRule.onNodeWithTag("control_white_pieces").performScrollTo().assertExists()
        composeRule.onNodeWithTag("control_black_pieces").performScrollTo().assertExists()
        composeRule.onNodeWithTag("control_undo").performScrollTo().assertExists()
        composeRule.onNodeWithTag("control_repeat_announcement").performScrollTo().assertExists()
        composeRule.onNodeWithTag("control_read_my_pieces").performScrollTo().assertExists()
        composeRule.onNodeWithTag("control_live_hint").assertDoesNotExist()
        composeRule.onNodeWithTag("control_hint").assertDoesNotExist()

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
}
