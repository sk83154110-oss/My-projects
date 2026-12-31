package com.accessible.chess

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class BottomNavTab {
    PLAY,
    LEARN,
    SETTINGS
}

@Composable
internal fun AccessibleBottomNavBar(
    selectedTab: BottomNavTab,
    onSelectPlay: () -> Unit,
    onSelectLearn: () -> Unit,
    onSelectSettings: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(
            thickness = 1.dp,
            color = HighContrastPalette.Border
        )
        NavigationBar(
            containerColor = HighContrastPalette.Surface,
            contentColor = HighContrastPalette.TextPrimary,
            windowInsets = WindowInsets.navigationBars
        ) {
            val itemColors = NavigationBarItemDefaults.colors(
                selectedIconColor = HighContrastPalette.AccentGold,
                selectedTextColor = HighContrastPalette.AccentGold,
                indicatorColor = HighContrastPalette.SurfaceElevated,
                unselectedIconColor = HighContrastPalette.TextSecondary,
                unselectedTextColor = HighContrastPalette.TextSecondary
            )
            val playSelected = selectedTab == BottomNavTab.PLAY
            NavigationBarItem(
                selected = playSelected,
                onClick = onSelectPlay,
                icon = {
                    Icon(
                        imageVector = if (playSelected) {
                            Icons.Rounded.SportsEsports
                        } else {
                            Icons.Outlined.SportsEsports
                        },
                        contentDescription = null
                    )
                },
                label = {
                    Text(
                        text = LearnContent.tabPlayLabel(),
                        fontWeight = if (playSelected) FontWeight.Bold else FontWeight.Medium
                    )
                },
                colors = itemColors,
                modifier = Modifier.testTag("nav_tab_play")
            )
            val learnSelected = selectedTab == BottomNavTab.LEARN
            NavigationBarItem(
                selected = learnSelected,
                onClick = onSelectLearn,
                icon = {
                    Icon(
                        imageVector = if (learnSelected) {
                            Icons.Rounded.School
                        } else {
                            Icons.Outlined.School
                        },
                        contentDescription = null
                    )
                },
                label = {
                    Text(
                        text = LearnContent.tabLearnLabel(),
                        fontWeight = if (learnSelected) FontWeight.Bold else FontWeight.Medium
                    )
                },
                colors = itemColors,
                modifier = Modifier.testTag("nav_tab_learn")
            )
            val settingsSelected = selectedTab == BottomNavTab.SETTINGS
            NavigationBarItem(
                selected = settingsSelected,
                onClick = onSelectSettings,
                icon = {
                    Icon(
                        imageVector = if (settingsSelected) {
                            Icons.Rounded.Settings
                        } else {
                            Icons.Outlined.Settings
                        },
                        contentDescription = null
                    )
                },
                label = {
                    Text(
                        text = LearnContent.tabSettingsLabel(),
                        fontWeight = if (settingsSelected) FontWeight.Bold else FontWeight.Medium
                    )
                },
                colors = itemColors,
                modifier = Modifier.testTag("nav_tab_settings")
            )
        }
    }
}

@Composable
internal fun LearnPartsScreen(
    selectedLanguage: AppLanguage,
    onOpenPart: (String) -> Unit,
    onOpenSection: (String) -> Unit = {},
    onSelectPlay: () -> Unit,
    onSelectLearn: () -> Unit,
    onSelectSettings: () -> Unit = {}
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = HighContrastPalette.Background,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            AccessibleBottomNavBar(
                selectedTab = BottomNavTab.LEARN,
                onSelectPlay = onSelectPlay,
                onSelectLearn = onSelectLearn,
                onSelectSettings = onSelectSettings
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .semantics { isTraversalGroup = true },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = LearnContent.learnHeading(selectedLanguage),
                color = HighContrastPalette.TextPrimary,
                fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .semantics {
                        heading()
                        traversalIndex = 0f
                    }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .semantics {
                        collectionInfo = CollectionInfo(
                            rowCount = LearnContent.tabEntries.size,
                            columnCount = 1
                        )
                    },
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                var sectionCounter = 0
                LearnContent.tabEntries.forEachIndexed { index, entry ->
                    when (entry) {
                        is LearnTabEntry.Chapter -> {
                            val part = entry.part
                            LearnListRowCard(
                                title = part.titleEnglish,
                                spokenLabel = LearnContent.chapterRowSpokenLabel(part, selectedLanguage),
                                testTag = "learn_${part.id}",
                                traversalOrder = (index + 1).toFloat(),
                                collectionItemIndex = index,
                                isSection = false,
                                onClick = { onOpenPart(part.id) }
                            )
                        }
                        is LearnTabEntry.Section -> {
                            sectionCounter++
                            val section = entry.section
                            LearnListRowCard(
                                title = section.titleEnglish,
                                spokenLabel = LearnContent.sectionRowSpokenLabel(section, selectedLanguage),
                                testTag = "learn_section_$sectionCounter",
                                traversalOrder = (index + 1).toFloat(),
                                collectionItemIndex = index,
                                isSection = true,
                                onClick = { onOpenSection(section.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LearnSectionScreen(
    selectedLanguage: AppLanguage,
    sectionId: String = LearnContent.SECTION_THE_BASICS_ID,
    onOpenPart: (String) -> Unit,
    onBack: () -> Unit,
    onSelectPlay: () -> Unit,
    onSelectLearn: () -> Unit,
    onSelectSettings: () -> Unit = {}
) {
    BackHandler(onBack = onBack)
    val section = remember(sectionId) { LearnContent.sectionById(sectionId) }
    val parts = remember(section) { section.parts() }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = HighContrastPalette.Background,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            AccessibleBottomNavBar(
                selectedTab = BottomNavTab.LEARN,
                onSelectPlay = onSelectPlay,
                onSelectLearn = onSelectLearn,
                onSelectSettings = onSelectSettings
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .testTag("learn_section_list")
                .semantics { isTraversalGroup = true },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            LearnTopBackRow(
                label = LearnContent.backLabel(AppLanguage.ENGLISH_US),
                testTag = "learn_section_back",
                onBack = onBack
            )

            Text(
                text = section.titleEnglish,
                color = HighContrastPalette.TextPrimary,
                fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .testTag("learn_section_heading")
                    .semantics {
                        heading()
                        traversalIndex = 1f
                    }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .semantics {
                        collectionInfo = CollectionInfo(
                            rowCount = parts.size,
                            columnCount = 1
                        )
                    },
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                parts.forEachIndexed { index, part ->
                    LearnListRowCard(
                        title = part.titleEnglish,
                        spokenLabel = LearnContent.chapterRowSpokenLabel(part, selectedLanguage),
                        testTag = "learn_${part.id}",
                        traversalOrder = (index + 2).toFloat(),
                        collectionItemIndex = index,
                        isSection = false,
                        onClick = { onOpenPart(part.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun LearnListRowCard(
    title: String,
    spokenLabel: String,
    testTag: String,
    traversalOrder: Float,
    collectionItemIndex: Int,
    isSection: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .heightIn(min = 68.dp)
            .testTag(testTag)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = spokenLabel
                traversalIndex = traversalOrder
                collectionItemInfo = CollectionItemInfo(
                    rowIndex = collectionItemIndex,
                    rowSpan = 1,
                    columnIndex = 0,
                    columnSpan = 1
                )
            },
        shape = RoundedCornerShape(16.dp),
        color = HighContrastPalette.Surface,
        border = BorderStroke(2.dp, HighContrastPalette.AccentCyan)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp)
                .clearAndSetSemantics {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = if (isSection) Icons.Rounded.MenuBook else Icons.Rounded.School,
                contentDescription = null,
                tint = HighContrastPalette.AccentCyan,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = title,
                color = HighContrastPalette.TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (isSection) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = HighContrastPalette.AccentCyan,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

@Composable
internal fun LearnLessonScreen(
    selectedLanguage: AppLanguage,
    partId: String = LearnContent.PART_1_ID,
    onListen: () -> Unit,
    onStartPractice: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val part = remember(partId) { LearnContent.partById(partId) }
    val paragraphs = remember(partId, selectedLanguage) {
        part.paragraphs(selectedLanguage)
    }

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
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .semantics { isTraversalGroup = true },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            LearnTopBackRow(
                label = LearnContent.backLabel(selectedLanguage),
                testTag = "learn_lesson_back",
                onBack = onBack
            )

            Text(
                text = part.titleEnglish,
                color = HighContrastPalette.AccentGold,
                fontSize = 26.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .semantics {
                        heading()
                        traversalIndex = 1f
                    }
            )

            paragraphs.forEachIndexed { idx, paragraph ->
                Text(
                    text = paragraph,
                    color = HighContrastPalette.TextPrimary,
                    fontSize = 19.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Normal,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                        .testTag("learn_paragraph_$idx")
                        .semantics { traversalIndex = (idx + 2).toFloat() }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Button(
                onClick = onListen,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = HighContrastPalette.AccentGold,
                    contentColor = Color(0xFF0B0F17)
                ),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(min = 56.dp)
                    .testTag("learn_listen_button")
                    .semantics { traversalIndex = 20f }
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = LearnContent.listenButtonLabel(selectedLanguage),
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            OutlinedButton(
                onClick = onStartPractice,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(2.dp, HighContrastPalette.AccentCyan),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(min = 56.dp)
                    .testTag("learn_practice_button")
                    .semantics { traversalIndex = 21f }
            ) {
                Icon(
                    imageVector = Icons.Rounded.School,
                    contentDescription = null,
                    tint = HighContrastPalette.AccentCyan,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = LearnContent.practiceButtonLabel(selectedLanguage),
                    color = HighContrastPalette.TextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
internal fun LearnPracticeQuizScreen(
    selectedLanguage: AppLanguage,
    questions: List<LearnShuffledQuestion>,
    questionIndex: Int,
    stepIndex: Int = questionIndex,
    totalSteps: Int = questions.size,
    feedback: String,
    onSelectOption: (Int) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val effectiveQuestions = remember(questions) {
        questions.ifEmpty { LearnContent.buildShuffledPracticeQuiz(LearnContent.part1) }
    }
    val safeIndex = questionIndex.coerceIn(0, effectiveQuestions.lastIndex)
    val question = effectiveQuestions[safeIndex]
    val options = question.options(selectedLanguage)
    val progressText = if (totalSteps > 0) {
        LearnContent.practiceStepLabel(stepIndex.coerceIn(0, totalSteps - 1), totalSteps, selectedLanguage)
    } else {
        LearnContent.quizProgressLabel(safeIndex, effectiveQuestions.size, selectedLanguage)
    }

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
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .semantics { isTraversalGroup = true },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            LearnTopBackRow(
                label = LearnContent.backLabel(selectedLanguage),
                testTag = "learn_quiz_back",
                onBack = onBack
            )

            Text(
                text = progressText,
                color = HighContrastPalette.AccentCyan,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .semantics {
                        heading()
                        traversalIndex = 1f
                    }
            )

            Text(
                text = question.prompt(selectedLanguage),
                color = HighContrastPalette.TextPrimary,
                fontSize = 24.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .testTag("learn_quiz_prompt")
                    .semantics {
                        heading()
                        traversalIndex = 2f
                    }
            )

            options.forEachIndexed { idx, optionText ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                        .heightIn(min = 58.dp)
                        .testTag("learn_quiz_option_$idx")
                        .clickable(role = Role.Button, onClick = { onSelectOption(idx) })
                        .semantics(mergeDescendants = true) {
                            traversalIndex = (idx + 3).toFloat()
                        },
                    shape = RoundedCornerShape(14.dp),
                    color = HighContrastPalette.Surface,
                    border = BorderStroke(2.dp, HighContrastPalette.Border)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = optionText,
                            color = HighContrastPalette.TextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (feedback.isNotBlank()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                        .testTag("learn_quiz_feedback"),
                    shape = RoundedCornerShape(14.dp),
                    color = HighContrastPalette.SurfaceElevated,
                    border = BorderStroke(2.dp, HighContrastPalette.AccentGold)
                ) {
                    Text(
                        text = feedback,
                        color = HighContrastPalette.TextPrimary,
                        fontSize = 18.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun LearnPracticeBoardScreen(
    selectedLanguage: AppLanguage,
    partId: String = LearnContent.PART_1_ID,
    task: LearnPracticalTask? = null,
    uiState: ChessUiState = ChessUiState(
        screen = AppScreen.LearnPracticeBoard,
        selectedLanguage = selectedLanguage,
        activeLearnPartId = partId,
        learnBoardTask = task,
        learnBoardState = task?.initialBoardState() ?: ChessEngine.initialState()
    ),
    stepIndex: Int = 0,
    totalSteps: Int = 0,
    tappedSquare: Square?,
    feedback: String,
    isComplete: Boolean,
    onSquareTap: (Square) -> Unit,
    onPromotionSelected: (PieceType) -> Unit = {},
    onPromotionCanceled: () -> Unit = {},
    onUndo: () -> Unit = {},
    onRepeat: () -> Unit = {},
    onReadMyPieces: () -> Unit = {},
    onSpeakMove: () -> Unit = {},
    onNext: () -> Unit,
    onBack: () -> Unit
) {
    val activeTask = task ?: LearnContent.partById(partId).practicalPool.first()
    var activeListDialog by remember { mutableStateOf<BoardListDialog?>(null) }
    val moveHistoryFocus = remember { FocusRequester() }
    val whitePiecesFocus = remember { FocusRequester() }
    val blackPiecesFocus = remember { FocusRequester() }

    BackHandler {
        if (activeListDialog != null) {
            activeListDialog = null
        } else {
            onBack()
        }
    }

    val isFullBoard = activeTask.kind == LearnPracticalKind.FULL_BOARD_MOVE
    val effectiveBoardState = remember(uiState.learnBoardTask, uiState.learnBoardState, activeTask) {
        if (uiState.learnBoardTask?.id == activeTask.id) {
            uiState.learnBoardState
        } else {
            activeTask.initialBoardState()
        }
    }
    val boardUiState = remember(uiState, isFullBoard, effectiveBoardState) {
        uiState.copy(
            mode = GameMode.TwoPlayers,
            gameState = effectiveBoardState,
            selectedSquare = uiState.learnBoardSelectedSquare,
            legalMovesForSelection = emptyList() // No "Show Moves" dots in Learn practice
        )
    }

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
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .semantics { isTraversalGroup = true },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LearnTopBackRow(
                label = LearnContent.backLabel(selectedLanguage),
                testTag = "learn_board_back",
                onBack = onBack
            )

            if (totalSteps > 0) {
                Text(
                    text = LearnContent.practiceStepLabel(
                        stepIndex.coerceIn(0, totalSteps - 1),
                        totalSteps,
                        selectedLanguage
                    ),
                    color = HighContrastPalette.AccentCyan,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                        .semantics { heading() }
                )
            }

            Text(
                text = activeTask.prompt(selectedLanguage),
                color = HighContrastPalette.AccentGold,
                fontSize = 23.sp,
                lineHeight = 29.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .testTag("learn_board_prompt")
                    .semantics {
                        heading()
                        traversalIndex = 1f
                    }
            )

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp),
                contentAlignment = Alignment.Center
            ) {
                val boardSize = maxWidth.coerceAtMost(420.dp)
                if (isFullBoard) {
                    ChessBoardGrid(
                        uiState = boardUiState,
                        boardSize = boardSize,
                        onSquareTap = onSquareTap,
                        languageOverride = selectedLanguage
                    )
                } else {
                    LearnEmptyBoard(
                        boardSize = boardSize,
                        task = activeTask,
                        selectedLanguage = selectedLanguage,
                        tappedSquare = tappedSquare,
                        onSquareTap = onSquareTap
                    )
                }
            }

            if (feedback.isNotBlank()) {
                val borderColor = if (isComplete) {
                    HighContrastPalette.AccentGreen
                } else {
                    HighContrastPalette.AccentDanger
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                        .testTag("learn_board_feedback"),
                    shape = RoundedCornerShape(14.dp),
                    color = HighContrastPalette.SurfaceElevated,
                    border = BorderStroke(2.dp, borderColor)
                ) {
                    Text(
                        text = feedback,
                        color = HighContrastPalette.TextPrimary,
                        fontSize = 18.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            if (isComplete) {
                Button(
                    onClick = onNext,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HighContrastPalette.AccentGreen,
                        contentColor = Color(0xFF0B0F17)
                    ),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                        .heightIn(min = 56.dp)
                        .testTag("learn_next_button")
                ) {
                    Text(
                        text = LearnContent.nextButtonLabel(selectedLanguage),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (isFullBoard) {
                // Exact Play tab controls except Hint and Show Moves.
                SpeakMoveButton(
                    isListening = uiState.isListeningForVoiceMove,
                    onClick = onSpeakMove,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                )

                ControlsGrid(
                    canUndo = uiState.learnBoardMoveHistory.isNotEmpty() || isComplete,
                    showHint = false,
                    hintLabel = "",
                    showBoardLists = true,
                    moveHistoryFocus = moveHistoryFocus,
                    whitePiecesFocus = whitePiecesFocus,
                    blackPiecesFocus = blackPiecesFocus,
                    onUndo = onUndo,
                    onRepeat = onRepeat,
                    onReadMyPieces = onReadMyPieces,
                    onHint = {},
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

    if (isFullBoard) {
        when (activeListDialog) {
            BoardListDialog.MOVE_HISTORY -> MoveHistoryDialog(
                moveHistory = uiState.learnBoardMoveHistory,
                language = selectedLanguage,
                onDismiss = { activeListDialog = null }
            )
            BoardListDialog.WHITE_PIECES -> BoardPiecesDialog(
                color = PieceColor.WHITE,
                gameState = effectiveBoardState,
                language = selectedLanguage,
                onDismiss = { activeListDialog = null }
            )
            BoardListDialog.BLACK_PIECES -> BoardPiecesDialog(
                color = PieceColor.BLACK,
                gameState = effectiveBoardState,
                language = selectedLanguage,
                onDismiss = { activeListDialog = null }
            )
            null -> Unit
        }
        val pendingPromo = uiState.learnPendingPromotion
        if (pendingPromo != null) {
            PromotionDialog(
                color = PieceColor.WHITE,
                targetSquare = pendingPromo.to,
                onSelect = onPromotionSelected,
                onDismiss = onPromotionCanceled
            )
        }
    }
}

@Composable
private fun LearnTopBackRow(
    label: String,
    testTag: String,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = onBack,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(2.dp, HighContrastPalette.Border),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag(testTag)
                .semantics { traversalIndex = 0f }
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = null,
                tint = HighContrastPalette.TextPrimary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                color = HighContrastPalette.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun LearnEmptyBoard(
    boardSize: Dp,
    task: LearnPracticalTask,
    selectedLanguage: AppLanguage,
    tappedSquare: Square?,
    onSquareTap: (Square) -> Unit
) {
    val coordLabelWidth = 14.dp
    val innerBoardSize = (boardSize - coordLabelWidth - 6.dp).coerceAtLeast(240.dp)

    Surface(
        modifier = Modifier
            .width(boardSize)
            .testTag("learn_empty_board"),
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
            for (rank in 7 downTo 0) {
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
                        for (file in 0..7) {
                            val square = Square(rank, file)
                            val isTapped = tappedSquare == square
                            val isCorrectTap = isTapped && LearnContent.isEmptyBoardTarget(task, square)
                            val isWrongTap = isTapped && !LearnContent.isEmptyBoardTarget(task, square)
                            val baseColor = if (square.isLightSquare) {
                                HighContrastPalette.LightSquare
                            } else {
                                HighContrastPalette.DarkSquare
                            }
                            val overlayColor = when {
                                isCorrectTap -> HighContrastPalette.AccentGreen.copy(alpha = 0.65f)
                                isWrongTap -> HighContrastPalette.AccentDanger.copy(alpha = 0.65f)
                                else -> Color.Transparent
                            }
                            val borderColor = when {
                                isCorrectTap -> HighContrastPalette.AccentGreen
                                isWrongTap -> HighContrastPalette.AccentDanger
                                else -> Color.Transparent
                            }
                            val description = remember(square, selectedLanguage) {
                                LearnContent.emptySquareLabel(square, selectedLanguage)
                            }
                            val swipeIndex = ((7 - rank) * 8 + file).toFloat()

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .background(baseColor)
                                    .background(overlayColor)
                                    .then(
                                        if (isTapped) Modifier.border(3.dp, borderColor) else Modifier
                                    )
                                    .testTag("learn_square_${square.toAlgebraic()}")
                                    .clickable(role = Role.Button, onClick = { onSquareTap(square) })
                                    .semantics(mergeDescendants = true) {
                                        contentDescription = description
                                        traversalIndex = swipeIndex
                                    }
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
                    for (file in 0..7) {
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
