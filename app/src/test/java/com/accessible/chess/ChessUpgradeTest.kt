package com.accessible.chess

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class ChessUpgradeTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun sq(code: String) = Square.fromAlgebraic(code)

    @Test
    fun viewModelHasZeroArgJvmConstructorForViewModelProvider() {
        val instance = ChessViewModel::class.java.getDeclaredConstructor().newInstance()
        assertEquals(AppScreen.Start, instance.uiState.value.screen)
    }

    @Test
    fun coreChessRulesRemainIntact() {
        val initial = ChessEngine.initialState()
        assertEquals(20, ChessEngine.allLegalMoves(initial).size)

        val pinnedState = ChessEngine.createState(
            pieces = mapOf(
                sq("a5") to Piece(PieceColor.WHITE, PieceType.KING),
                sq("d5") to Piece(PieceColor.WHITE, PieceType.PAWN),
                sq("e5") to Piece(PieceColor.BLACK, PieceType.PAWN),
                sq("h5") to Piece(PieceColor.BLACK, PieceType.ROOK),
                sq("e8") to Piece(PieceColor.BLACK, PieceType.KING)
            ),
            turn = PieceColor.WHITE,
            enPassantTarget = sq("e6")
        )
        assertNull(ChessEngine.legalMovesFrom(pinnedState, sq("d5")).firstOrNull { it.to == sq("e6") })

        var state = initial
        for ((from, to) in listOf("f2" to "f3", "e7" to "e5", "g2" to "g4", "d8" to "h4")) {
            val move = ChessEngine.legalMovesFrom(state, sq(from)).first { it.to == sq(to) }
            state = ChessEngine.applyMove(state, move)
        }
        assertEquals(GameStatus.Checkmate(PieceColor.BLACK), state.status)

        val desc = buildSquareContentDescription(
            square = sq("e4"),
            piece = Piece(PieceColor.WHITE, PieceType.KNIGHT),
            isSelected = true,
            isLegalTarget = true,
            isCaptureTarget = false,
            isLastMove = true,
            isKingInCheck = false,
            targetMoves = null
        )
        assertEquals("e 4, white knight, selected, legal move target, last move", desc)
    }

    @Test
    fun aiPicksOnlyLegalMovesAtAllThreeDifficultiesAndFindsCheckmate() {
        val initial = ChessEngine.initialState()
        val initialLegal = ChessEngine.allLegalMoves(initial).toSet()
        for (difficulty in AiDifficulty.entries) {
            val move = ChessAi.chooseMove(initial, difficulty)
            assertNotNull("AI must pick a move for $difficulty", move)
            assertTrue("AI move must be in legal move list for $difficulty", move in initialLegal)
        }

        val mateInOneState = ChessEngine.fromFen("6k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1")
        val mateInOneLegal = ChessEngine.allLegalMoves(mateInOneState).toSet()
        for (difficulty in AiDifficulty.entries) {
            val move = ChessAi.chooseMove(mateInOneState, difficulty)
            assertNotNull(move)
            assertTrue("AI ($difficulty) must pick a legal move", move in mateInOneLegal)
            if (difficulty != AiDifficulty.EASY) {
                val next = ChessEngine.applyMove(mateInOneState, move!!)
                assertEquals("AI ($difficulty) should find mate in 1", GameStatus.Checkmate(PieceColor.WHITE), next.status)
            }
        }

        val mateInTwoState = ChessEngine.fromFen("5r1k/6pp/7N/8/8/1Q6/6PP/6K1 w - - 0 1")
        val hardMove = ChessAi.chooseMove(mateInTwoState, AiDifficulty.HARD)
        assertNotNull(hardMove)
        assertEquals(sq("b3"), hardMove!!.from)
        assertEquals(sq("g8"), hardMove.to)
    }

    @Test
    fun demoLevelsOneToTenReturnLegalMovesAndScaleThinkingPace() {
        val initial = ChessEngine.initialState()
        val initialLegal = ChessEngine.allLegalMoves(initial).toSet()
        var previousDelay = 0L

        for (level in 1..10) {
            val move = ChessAi.chooseMoveForDemoLevel(initial, level)
            assertNotNull("Demo level $level must pick a move", move)
            assertTrue("Demo level $level move must be legal", move in initialLegal)

            val delay = ChessAi.demoMoveDelayMsForLevel(level)
            assertTrue("Higher demo level $level should think longer than level ${level - 1}", delay > previousDelay)
            previousDelay = delay
        }
    }

    @Test
    fun randomTenPuzzleSessionsAreValidFreshAndNeverRepeatSameOrder() {
        val session1 = ChessPuzzleRepository.generateRandomSession(count = 10, random = Random(101))
        val session2 = ChessPuzzleRepository.generateRandomSession(
            count = 10,
            previousFens = session1.map { it.fen }.toSet(),
            random = Random(202)
        )

        assertEquals(10, session1.size)
        assertEquals(10, session2.size)
        assertEquals(10, session1.map { it.fen }.distinct().size)
        assertEquals(10, session2.map { it.fen }.distinct().size)
        assertNotEquals("Consecutive sessions must not repeat the same puzzle order", session1.map { it.fen }, session2.map { it.fen })

        // Every generated/transformed puzzle in both sessions must be 100% mathematically sound.
        for (puzzle in session1 + session2) {
            val state = ChessEngine.fromFen(puzzle.fen)
            assertFalse("Puzzle ${puzzle.title} must not start finished", state.status.isGameOver)
            assertFalse(
                "Opponent king cannot already be in check",
                ChessEngine.isKingInCheck(state.board, state.turn.opposite())
            )
            val legal = ChessEngine.allLegalMoves(state)
            val keyFromSq = sq(puzzle.keyFrom)
            val keyToSq = sq(puzzle.keyTo)
            val keyMove = legal.firstOrNull {
                it.from == keyFromSq && it.to == keyToSq &&
                    (puzzle.keyPromotion == null || it.promotion == puzzle.keyPromotion)
            }
            assertNotNull("Puzzle ${puzzle.title} key move must be legal", keyMove)

            if (puzzle.mateIn == 1) {
                assertTrue(ChessPuzzleRepository.isMateInOneMove(state, keyMove!!))
            } else {
                assertFalse("Mate-in-2 should not have a mate-in-1 shortcut", legal.any { ChessPuzzleRepository.isMateInOneMove(state, it) })
                assertTrue(ChessPuzzleRepository.isForcedMateInTwoMove(state, keyMove!!))
            }

            // Hints must hide the target square.
            val hintEn = ChessPuzzleRepository.formatHintAnnouncement(state, puzzle, puzzle.mateIn, AppLanguage.ENGLISH_US)
            assertTrue(hintEn.startsWith("Hint."))
            assertFalse(hintEn.contains(keyToSq.toSpoken()))
        }
    }

    @Test
    fun unscriptedLiveAiEndingDemosReachTargetEndingsViaDifferentGames() {
        val endingPatterns = listOf(DemoPattern.CHECKMATE, DemoPattern.STALEMATE, DemoPattern.DRAW)
        for (pattern in endingPatterns) {
            val transcripts = mutableSetOf<String>()
            // Simulate 3 independent live AI games per ending pattern (varying sides and RNG seeds).
            for (run in 0 until 3) {
                val side = if (run % 2 == 0) PieceColor.WHITE else PieceColor.BLACK
                val rng = Random(700 + pattern.ordinal * 100 + run * 17)
                var state = ChessDemoPositions.generateInitialState(pattern, focusSide = side, random = rng)
                val counts = mutableMapOf(state.positionKey() to 1)
                val movesPlayed = mutableListOf<String>()

                var plies = 0
                while (!state.status.isGameOver && plies < 90) {
                    val move = ChessAi.chooseMoveForDemoEnding(
                        state = state,
                        pattern = pattern,
                        focusSide = side,
                        level = 5,
                        recentPositionKeys = counts,
                        random = rng
                    )
                    assertNotNull("$pattern run $run must always pick a legal move", move)
                    assertTrue(move in ChessEngine.allLegalMoves(state))
                    state = ChessEngine.applyMove(state, move!!)
                    movesPlayed.add("${move.from.toAlgebraic()}${move.to.toAlgebraic()}")
                    counts[state.positionKey()] = (counts[state.positionKey()] ?: 0) + 1
                    plies++
                }

                when (pattern) {
                    DemoPattern.CHECKMATE -> assertTrue(
                        "$pattern run $run should reach Checkmate, got ${state.status} in $plies plies",
                        state.status is GameStatus.Checkmate
                    )
                    DemoPattern.STALEMATE -> assertEquals(
                        "$pattern run $run should reach Stalemate in $plies plies",
                        GameStatus.Stalemate,
                        state.status
                    )
                    DemoPattern.DRAW -> assertTrue(
                        "$pattern run $run should reach Draw, got ${state.status} in $plies plies",
                        state.status is GameStatus.DrawInsufficientMaterial || state.status is GameStatus.DrawFiftyMove
                    )
                    DemoPattern.EN_PASSANT -> Unit
                }
                transcripts.add(movesPlayed.joinToString(","))
            }
            assertEquals("All 3 $pattern demo runs must unfold as different games", 3, transcripts.size)
        }
    }

    @Test
    fun interactiveDemoPauseAllowsManualMoveAndAiResumesFromNewPosition() = runTest(testDispatcher) {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)

        // Choose Black side and start live demo.
        vm.selectSetupDemoSide(PieceColor.BLACK)
        vm.selectSetupWhiteDemoLevel(3)
        vm.selectSetupBlackDemoLevel(3)
        vm.confirmStartDemo()
        assertTrue(vm.uiState.value.isDemoRunning)
        assertFalse(vm.uiState.value.isDemoPaused)
        assertEquals(PieceColor.BLACK, (vm.uiState.value.mode as GameMode.Demo).userSide)

        // Pause immediately before the first AI move.
        vm.pauseDemo()
        assertFalse(vm.uiState.value.isDemoRunning)
        assertTrue(vm.uiState.value.isDemoPaused)

        // User makes a manual move (h2 -> h4) while paused!
        vm.onSquareTapped(sq("h2"))
        vm.onSquareTapped(sq("h4"))
        assertEquals(Piece(PieceColor.WHITE, PieceType.PAWN), vm.uiState.value.gameState.pieceAt(sq("h4")))
        assertEquals(PieceColor.BLACK, vm.uiState.value.gameState.turn)

        // Resume demo: AI must take over from the board state containing h2-h4 and play Black's reply!
        vm.resumeDemo()
        assertTrue(vm.uiState.value.isDemoRunning)
        assertFalse(vm.uiState.value.isDemoPaused)

        advanceTimeBy(120L)
        // Stop so the infinite demo loop ends cleanly inside runTest.
        vm.stopDemo()
        advanceUntilIdle()

        // Confirm Black moved after the user's h2-h4 move and the user's pawn remained part of the game.
        assertTrue("AI should have played at least one reply after resuming", vm.uiState.value.history.size >= 2)
        assertNotNull(vm.uiState.value.gameState.lastMove)
    }

    @Test
    fun sideChoiceIsRequestedBeforeEveryVsComputerAndDemoGame() {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)

        vm.startVsComputerGame(PieceColor.WHITE, AiDifficulty.EASY)
        vm.onNewGame()
        assertEquals(AppScreen.VsComputerSetup, vm.uiState.value.screen)

        vm.startComputerDemo(whiteLevel = 4, blackLevel = 4, userSide = PieceColor.BLACK)
        vm.onNewGame()
        assertEquals(AppScreen.DemoSetup, vm.uiState.value.screen)
    }

    @Test
    fun permanentCustomSoundsCanBeAddedRemovedRenumberedAndFallbackToSound1() {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)
        vm.openSettings()
        vm.openSoundPicker(SoundEvent.EN_PASSANT)

        val (choice6, list1) = vm.addCustomSound(SoundEvent.EN_PASSANT, "content://audio/one.mp3", "one.mp3")
        val (choice7, list2) = vm.addCustomSound(SoundEvent.EN_PASSANT, "content://audio/two.mp3", "two.mp3")
        val (choice8, list3) = vm.addCustomSound(SoundEvent.EN_PASSANT, "content://audio/three.mp3", "three.mp3")

        assertEquals(1, list1.size)
        assertEquals(2, list2.size)
        assertEquals(3, list3.size)
        assertEquals("Sound 6", soundChoiceDisplayLabel(choice6, list3))
        assertEquals("Sound 7", soundChoiceDisplayLabel(choice7, list3))
        assertEquals("Sound 8", soundChoiceDisplayLabel(choice8, list3))

        // Select and save Sound 7, then re-open picker and remove Sound 7.
        vm.selectDraftSound(choice7)
        val saved = vm.confirmSaveSoundChoice()
        assertEquals(choice7, saved?.second)

        vm.openSoundPicker(SoundEvent.EN_PASSANT)
        val (afterRemove, fallbackSaved) = vm.removeCustomSound(SoundEvent.EN_PASSANT, choice7.id)
        assertEquals(2, afterRemove.size)
        // Former Sound 8 automatically becomes Sound 7!
        assertEquals("Sound 6", soundChoiceDisplayLabel(choice6, afterRemove))
        assertEquals("Sound 7", soundChoiceDisplayLabel(choice8, afterRemove))
        // Removing the active saved sound falls back cleanly to Sound 1.
        assertEquals(SoundChoice.BuiltIn(0), fallbackSaved)
        assertEquals(SoundChoice.BuiltIn(0), vm.uiState.value.soundChoices[SoundEvent.EN_PASSANT])
        assertEquals(SoundChoice.BuiltIn(0), vm.uiState.value.draftSoundChoice)
    }

    @Test
    fun all24BuiltInPuzzlesAreMathematicallySoundAndHintsHideTargetSquare() {
        val puzzles = ChessPuzzleRepository.puzzles
        assertTrue("Expected at least 20 puzzles", puzzles.size >= 20)
        assertEquals(12, puzzles.count { it.mateIn == 1 })
        assertEquals(12, puzzles.count { it.mateIn == 2 })

        for (puzzle in puzzles) {
            val state = ChessEngine.fromFen(puzzle.fen)
            assertFalse("Puzzle ${puzzle.id} (${puzzle.title}) must not start finished", state.status.isGameOver)
            assertFalse(
                "Puzzle ${puzzle.id} (${puzzle.title}): opponent king cannot already be in check",
                ChessEngine.isKingInCheck(state.board, state.turn.opposite())
            )

            val legal = ChessEngine.allLegalMoves(state)
            val keyFromSq = sq(puzzle.keyFrom)
            val keyToSq = sq(puzzle.keyTo)
            val keyMove = legal.firstOrNull {
                it.from == keyFromSq && it.to == keyToSq &&
                    (puzzle.keyPromotion == null || it.promotion == puzzle.keyPromotion)
            }
            assertNotNull("Puzzle ${puzzle.id} (${puzzle.title}): key move ${puzzle.keyFrom}-${puzzle.keyTo} must be legal", keyMove)

            if (puzzle.mateIn == 1) {
                assertTrue(ChessPuzzleRepository.isMateInOneMove(state, keyMove!!))
            } else {
                assertFalse(legal.any { ChessPuzzleRepository.isMateInOneMove(state, it) })
                assertTrue(ChessPuzzleRepository.isForcedMateInTwoMove(state, keyMove!!))
            }
        }
    }

    @Test
    fun allSoundEventsHaveFiveDistinctNonEmptyBuiltInSounds() {
        assertEquals(15, SoundEvent.entries.size)
        assertTrue(SoundEvent.GAME_START in SoundEvent.entries)
        assertTrue(SoundEvent.EN_PASSANT in SoundEvent.entries)
        assertTrue(SoundEvent.PIN in SoundEvent.entries)
        assertTrue(SoundEvent.LISTENING_START in SoundEvent.entries)
        assertTrue(SoundEvent.LISTENING_SUCCESS in SoundEvent.entries)
        assertTrue(SoundEvent.LISTENING_ERROR in SoundEvent.entries)
        assertTrue(SoundChoice.BUILT_IN_COUNT >= 4)

        val defaultWaveforms = mutableListOf<Pair<String, ShortArray>>()
        for (event in SoundEvent.entries) {
            val variants = (0 until SoundChoice.BUILT_IN_COUNT).map { idx ->
                val pcm = ChessSoundSynthesizer.synthesizeEvent(event, idx)
                assertTrue("$event sound ${idx + 1} must not be empty", pcm.size > 1000)
                assertTrue("$event sound ${idx + 1} must contain signal", pcm.any { it != 0.toShort() })
                pcm
            }
            for (i in variants.indices) {
                for (j in i + 1 until variants.size) {
                    assertFalse(variants[i].contentEquals(variants[j]))
                }
            }
            defaultWaveforms.add(event.name to variants[0])
        }

        defaultWaveforms.add("STALEMATE" to ChessSoundSynthesizer.synthesizeStalemate())
        defaultWaveforms.add("ILLEGAL" to ChessSoundSynthesizer.synthesizeIllegal())

        for (i in defaultWaveforms.indices) {
            for (j in i + 1 until defaultWaveforms.size) {
                assertFalse(defaultWaveforms[i].second.contentEquals(defaultWaveforms[j].second))
            }
        }
    }

    @Test
    fun soundCueMappingCoversAllMoveEventsPlusStalemate() {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 10L)
        val base = ChessEngine.initialState()

        val normalMove = ChessMove(sq("e2"), sq("e4"), Piece(PieceColor.WHITE, PieceType.PAWN))
        val captureMove = normalMove.copy(capturedPiece = Piece(PieceColor.BLACK, PieceType.PAWN), capturedSquare = sq("e4"))
        val enPassantMove = ChessMove(
            from = sq("e5"),
            to = sq("d6"),
            piece = Piece(PieceColor.WHITE, PieceType.PAWN),
            capturedPiece = Piece(PieceColor.BLACK, PieceType.PAWN),
            capturedSquare = sq("d5"),
            isEnPassant = true
        )
        val castleMove = ChessMove(sq("e1"), sq("g1"), Piece(PieceColor.WHITE, PieceType.KING), isCastleKingSide = true)
        val promoMove = ChessMove(sq("e7"), sq("e8"), Piece(PieceColor.WHITE, PieceType.PAWN), promotion = PieceType.QUEEN)
        val vsWhite = GameMode.VsComputer(PieceColor.WHITE, AiDifficulty.EASY)

        assertEquals(SoundCue.Event(SoundEvent.PIECE_MOVE), vm.soundCueForMove(base, normalMove, base.copy(status = GameStatus.Active), GameMode.TwoPlayers))
        assertEquals(SoundCue.Event(SoundEvent.PIECE_CAPTURE), vm.soundCueForMove(base, captureMove, base.copy(status = GameStatus.Active), GameMode.TwoPlayers))
        assertEquals(SoundCue.Event(SoundEvent.EN_PASSANT), vm.soundCueForMove(base, enPassantMove, base.copy(status = GameStatus.Active), GameMode.TwoPlayers))
        assertEquals(SoundCue.Event(SoundEvent.CASTLING), vm.soundCueForMove(base, castleMove, base.copy(status = GameStatus.Active), GameMode.TwoPlayers))
        assertEquals(SoundCue.Event(SoundEvent.PAWN_PROMOTION), vm.soundCueForMove(base, promoMove, base.copy(status = GameStatus.Active), GameMode.TwoPlayers))
        assertEquals(SoundCue.Event(SoundEvent.CHECK), vm.soundCueForMove(base, normalMove, base.copy(status = GameStatus.Check), GameMode.TwoPlayers))
        assertEquals(SoundCue.Event(SoundEvent.CHECKMATE), vm.soundCueForMove(base, normalMove, base.copy(status = GameStatus.Checkmate(PieceColor.WHITE)), GameMode.TwoPlayers))
        assertEquals(SoundCue.Event(SoundEvent.WIN), vm.soundCueForMove(base, normalMove, base.copy(status = GameStatus.Checkmate(PieceColor.WHITE)), vsWhite))
        assertEquals(SoundCue.Event(SoundEvent.LOSE), vm.soundCueForMove(base, normalMove, base.copy(status = GameStatus.Checkmate(PieceColor.BLACK)), vsWhite))
        assertEquals(SoundCue.Event(SoundEvent.DRAW), vm.soundCueForMove(base, normalMove, base.copy(status = GameStatus.DrawInsufficientMaterial), GameMode.TwoPlayers))
        assertEquals(SoundCue.Event(SoundEvent.DRAW), vm.soundCueForMove(base, normalMove, base.copy(status = GameStatus.DrawFiftyMove), GameMode.TwoPlayers))
        assertEquals(SoundCue.Stalemate, vm.soundCueForMove(base, normalMove, base.copy(status = GameStatus.Stalemate), GameMode.TwoPlayers))

        // Bishop moving to b5 pins Black's knight on c6 against the king on e8 -> SoundEvent.PIN.
        val beforePin = ChessEngine.fromFen("4k3/8/2n5/8/8/8/8/4KB2 w - - 0 1")
        val pinMove = ChessEngine.legalMovesFrom(beforePin, sq("f1")).first { it.to == sq("b5") }
        val afterPin = ChessEngine.applyMove(beforePin, pinMove)
        assertTrue(ChessEngine.hasNewlyPinnedPiece(beforePin, afterPin, pinMove))
        assertEquals(setOf(sq("c6")), ChessEngine.findPinnedSquares(afterPin.board, PieceColor.BLACK))
        assertEquals(SoundCue.Event(SoundEvent.PIN), vm.soundCueForMove(beforePin, pinMove, afterPin, GameMode.TwoPlayers))

        // Sliding an already-pinned rook along its own pin ray must NOT re-trigger SoundEvent.PIN.
        val alreadyPinned = ChessEngine.fromFen("4k3/4r3/8/8/8/8/4R3/4K3 b - - 0 1")
        val slideAlongRay = ChessEngine.legalMovesFrom(alreadyPinned, sq("e7")).first { it.to == sq("e6") }
        val afterSlide = ChessEngine.applyMove(alreadyPinned, slideAlongRay)
        assertFalse(ChessEngine.hasNewlyPinnedPiece(alreadyPinned, afterSlide, slideAlongRay))
        assertEquals(SoundCue.Event(SoundEvent.PIECE_MOVE), vm.soundCueForMove(alreadyPinned, slideAlongRay, afterSlide, GameMode.TwoPlayers))
    }

    @Test
    fun leaveGameConfirmationFlowRestoresFocusToChosenModeWithoutRedundantSpeech() = runTest(testDispatcher) {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)

        // Verify all 4 modes show the confirmation dialog, handle No, and restore exact StartModeKey on Yes.
        val cases = listOf(
            StartModeKey.TWO_PLAYERS to { vm.startTwoPlayerGame() },
            StartModeKey.VS_COMPUTER to { vm.startVsComputerGame(PieceColor.WHITE, AiDifficulty.EASY) },
            StartModeKey.DEMO to { vm.startComputerDemo(whiteLevel = 2, blackLevel = 2, userSide = PieceColor.WHITE) },
            StartModeKey.PUZZLES to { vm.startRandomPuzzleSession(ChessPuzzleRepository.puzzles.take(10)) }
        )

        for ((expectedKey, launchMode) in cases) {
            launchMode()
            assertEquals(AppScreen.Board, vm.uiState.value.screen)
            assertFalse(vm.uiState.value.showLeaveConfirmDialog)

            val emitted = mutableListOf<AudioFeedbackEvent>()
            val job = launch { vm.audioEvents.collect { emitted.add(it) } }
            testDispatcher.scheduler.runCurrent()

            // Press back -> shows leave confirmation dialog with zero redundant TTS.
            vm.requestLeaveGame()
            assertTrue(vm.uiState.value.showLeaveConfirmDialog)
            assertEquals(AppScreen.Board, vm.uiState.value.screen)

            // Press No -> dismisses dialog and stays in game (demo resumes automatically).
            vm.cancelLeaveGame()
            assertFalse(vm.uiState.value.showLeaveConfirmDialog)
            assertEquals(AppScreen.Board, vm.uiState.value.screen)
            if (expectedKey == StartModeKey.DEMO) {
                assertTrue("Demo should resume when user chooses No", vm.uiState.value.isDemoRunning)
            }

            // Press back -> Yes -> ends game and focuses chosen mode button once.
            vm.requestLeaveGame()
            vm.confirmLeaveGame()
            assertEquals(AppScreen.Start, vm.uiState.value.screen)
            assertFalse(vm.uiState.value.showLeaveConfirmDialog)
            assertEquals(expectedKey, vm.uiState.value.returnFocusMode)

            // Consuming focus clears returnFocusMode so focus is never trapped.
            vm.consumeReturnFocus()
            assertNull(vm.uiState.value.returnFocusMode)

            advanceUntilIdle()
            assertTrue("Leave dialog & returning to Start must not emit redundant TTS", emitted.isEmpty())
            job.cancel()
        }
    }

    @Test
    fun enPassantDemoExecutesSetupPushAndEnPassantCaptureWithClearAnnouncements() = runTest(testDispatcher) {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)
        val events = mutableListOf<AudioFeedbackEvent>()
        val job = launch { vm.audioEvents.collect { events.add(it) } }

        vm.startPatternDemo(DemoPattern.EN_PASSANT, userSide = PieceColor.WHITE, whiteLevel = 3, blackLevel = 3)
        // Step 1 (d7->d5) at 50ms, Step 2 (e5->d6 en passant) at 100ms.
        advanceTimeBy(115L)
        vm.stopDemo()
        advanceUntilIdle()
        job.cancel()

        // Confirm Black's d5 pawn was captured en passant and White's pawn landed on d6.
        assertEquals(Piece(PieceColor.WHITE, PieceType.PAWN), vm.uiState.value.gameState.pieceAt(sq("d6")))
        assertNull(vm.uiState.value.gameState.pieceAt(sq("d5")))
        assertTrue(events.any { it.cue == SoundCue.Event(SoundEvent.EN_PASSANT) })
        assertTrue(events.any { it.speech.contains("en passant", ignoreCase = true) })

        // Verify TalkBack square description includes en passant in English and Hindi.
        val plan = ChessDemoPositions.enPassantDemoPlan(PieceColor.BLACK)
        val afterSetup = ChessEngine.applyMove(
            plan.initialState,
            ChessEngine.legalMovesFrom(plan.initialState, plan.setupMoveFrom).first { it.to == plan.setupMoveTo }
        )
        val epMoves = ChessEngine.legalMovesFrom(afterSetup, plan.captureMoveFrom).filter { it.to == plan.captureMoveTo }
        assertTrue(epMoves.any { it.isEnPassant })

        val enDesc = buildSquareContentDescription(
            square = plan.captureMoveTo,
            piece = null,
            isSelected = false,
            isLegalTarget = true,
            isCaptureTarget = true,
            isLastMove = false,
            isKingInCheck = false,
            targetMoves = epMoves,
            language = AppLanguage.ENGLISH_US
        )
        val hiDesc = buildSquareContentDescription(
            square = plan.captureMoveTo,
            piece = null,
            isSelected = false,
            isLegalTarget = true,
            isCaptureTarget = true,
            isLastMove = false,
            isKingInCheck = false,
            targetMoves = epMoves,
            language = AppLanguage.HINDI
        )
        assertTrue(enDesc.contains("en passant"))
        assertTrue(hiDesc.contains("एन पासां"))
    }

    @Test
    fun gameEndExplainerProvidesClearEnglishAndHindiExplanationsForAllEndings() {
        // 1. Checkmate with concrete saving move for the losing side (Fool's mate).
        val s0 = ChessEngine.initialState()
        val s1 = ChessEngine.applyMove(s0, ChessEngine.legalMovesFrom(s0, sq("f2")).first { it.to == sq("f3") })
        val s2 = ChessEngine.applyMove(s1, ChessEngine.legalMovesFrom(s1, sq("e7")).first { it.to == sq("e5") })
        val s3 = ChessEngine.applyMove(s2, ChessEngine.legalMovesFrom(s2, sq("g2")).first { it.to == sq("g4") })
        val mateState = ChessEngine.applyMove(s3, ChessEngine.legalMovesFrom(s3, sq("d8")).first { it.to == sq("h4") })
        val mateHistory = listOf(s0, s1, s2, s3)

        val mateEn = ChessGameEndExplainer.explainGameEnd(mateState, mateHistory, AppLanguage.ENGLISH_US)
        val mateHi = ChessGameEndExplainer.explainGameEnd(mateState, mateHistory, AppLanguage.HINDI)
        assertTrue(mateEn.contains("avoided checkmate", ignoreCase = true))
        assertTrue(mateEn.contains("instead", ignoreCase = true))
        assertTrue(mateHi.contains("शह और मात"))

        // 2. Stalemate with concrete winning/avoiding move suggestion (Kf6, Qg5 vs Kh8 -> Qg6 stalemates, Qg7# wins).
        val exactStaleBefore = ChessEngine.fromFen("7k/8/5K2/6Q1/8/8/8/8 w - - 0 1")
        val exactStaleMove = ChessEngine.legalMovesFrom(exactStaleBefore, sq("g5")).first { it.to == sq("g6") }
        val staleAfter = ChessEngine.applyMove(exactStaleBefore, exactStaleMove)
        assertEquals(GameStatus.Stalemate, staleAfter.status)
        val staleEn = ChessGameEndExplainer.explainGameEnd(staleAfter, listOf(exactStaleBefore), AppLanguage.ENGLISH_US)
        val staleHi = ChessGameEndExplainer.explainGameEnd(staleAfter, listOf(exactStaleBefore), AppLanguage.HINDI)
        assertTrue(staleEn.contains("no legal moves", ignoreCase = true))
        assertTrue(staleEn.contains("won by checkmate", ignoreCase = true))
        assertTrue(staleHi.contains("स्टेलमेट") || staleHi.contains("शह और मात"))

        // 3. Draw by insufficient material.
        val beforeDraw = ChessEngine.fromFen("4k3/8/8/4r3/4K3/8/8/8 w - - 0 1")
        val captureLastRook = ChessEngine.legalMovesFrom(beforeDraw, sq("e4")).first { it.to == sq("e5") }
        val drawAfter = ChessEngine.applyMove(beforeDraw, captureLastRook)
        assertEquals(GameStatus.DrawInsufficientMaterial, drawAfter.status)
        val drawEn = ChessGameEndExplainer.explainGameEnd(drawAfter, listOf(beforeDraw), AppLanguage.ENGLISH_US)
        val drawHi = ChessGameEndExplainer.explainGameEnd(drawAfter, listOf(beforeDraw), AppLanguage.HINDI)
        assertTrue(drawEn.contains("enough pieces", ignoreCase = true))
        assertTrue(drawHi.contains("मोहरे"))

        // 4. Draw by fifty-move rule.
        val fiftyState = exactStaleBefore.copy(status = GameStatus.DrawFiftyMove)
        val fiftyEn = ChessGameEndExplainer.explainGameEnd(fiftyState, emptyList(), AppLanguage.ENGLISH_US)
        val fiftyHi = ChessGameEndExplainer.explainGameEnd(fiftyState, emptyList(), AppLanguage.HINDI)
        assertTrue(fiftyEn.contains("Fifty consecutive moves"))
        assertTrue(fiftyHi.contains("पचास चालें"))
    }

    @Test
    fun endGameAndPuzzleSolvedDialogsShowExactResultStringsAndHideBoard() = runTest(testDispatcher) {
        val vsWhite = GameMode.VsComputer(PieceColor.WHITE, AiDifficulty.EASY)
        assertEquals("Checkmate! You win!", formatEndGameDialogResult(vsWhite, GameStatus.Checkmate(PieceColor.WHITE)))
        assertEquals("Checkmate! Computer wins", formatEndGameDialogResult(vsWhite, GameStatus.Checkmate(PieceColor.BLACK)))
        assertEquals("Stalemate", formatEndGameDialogResult(vsWhite, GameStatus.Stalemate))
        assertEquals("Draw", formatEndGameDialogResult(vsWhite, GameStatus.DrawFiftyMove))
        assertEquals("Draw", formatEndGameDialogResult(vsWhite, GameStatus.DrawInsufficientMaterial))

        // Playing Fool's mate in Two Players triggers showEndDialog and populates gameEndExplanation.
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 10L)
        vm.startTwoPlayerGame()
        for ((from, to) in listOf("f2" to "f3", "e7" to "e5", "g2" to "g4", "d8" to "h4")) {
            vm.onSquareTapped(sq(from))
            vm.onSquareTapped(sq(to))
        }
        assertTrue(vm.uiState.value.showEndDialog)
        assertTrue(vm.uiState.value.gameEndExplanation.contains("avoided checkmate", ignoreCase = true))

        // Solving puzzle 1 toggles showEndDialog = true; Next puzzle hides dialog and loads puzzle 2.
        vm.startRandomPuzzleSession(customSession = ChessPuzzleRepository.puzzles.take(10))
        assertFalse(vm.uiState.value.showEndDialog)

        vm.onSquareTapped(sq("d1"))
        vm.onSquareTapped(sq("d8"))
        assertTrue(vm.uiState.value.puzzleSolved)
        assertTrue(vm.uiState.value.showEndDialog)

        vm.nextPuzzle()
        assertEquals(1, vm.uiState.value.puzzleIndex)
        assertFalse(vm.uiState.value.showEndDialog)
    }

    @Test
    fun navigationAndSetupTogglesEmitNoRedundantTtsEvents() = runTest(testDispatcher) {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 10L)
        val emitted = mutableListOf<AudioFeedbackEvent>()
        val job = launch { vm.audioEvents.collect { emitted.add(it) } }
        advanceUntilIdle()

        vm.openVsComputerSetup()
        vm.selectSetupColor(PieceColor.BLACK)
        vm.selectSetupDifficulty(AiDifficulty.HARD)
        vm.openDemoSetup()
        vm.selectSetupDemoSide(PieceColor.BLACK)
        vm.selectSetupWhiteDemoLevel(8)
        vm.selectSetupBlackDemoLevel(8)
        vm.openSettings()
        vm.openSoundPicker(SoundEvent.PIECE_MOVE)
        vm.selectDraftSound(SoundChoice.BuiltIn(2))
        vm.confirmSaveSoundChoice()
        vm.openStartMenu()
        advanceUntilIdle()

        assertTrue("Navigation/setup toggles must not emit redundant TTS over TalkBack", emitted.isEmpty())
        job.cancel()
    }

    @Test
    fun launchUpdateCheckIsSilentOnFailureAndShowsDialogWhenNewerVersionExists() = runTest(testDispatcher) {
        // Offline / failure on launch: no dialog, no TTS announcement, no error.
        val offlineVm = ChessViewModel(
            computeDispatcher = testDispatcher,
            aiDelayMs = 0L,
            demoMoveIntervalOverrideMs = 10L,
            updateChecker = { UpdateCheckResult.Failed }
        )
        val offlineEvents = mutableListOf<AudioFeedbackEvent>()
        val offlineJob = launch { offlineVm.audioEvents.collect { offlineEvents.add(it) } }
        offlineVm.checkForUpdatesOnLaunch(installedVersionCode = 1L)
        advanceUntilIdle()
        assertNull(offlineVm.uiState.value.availableUpdate)
        assertTrue("Offline launch check must be completely silent", offlineEvents.isEmpty())
        offlineJob.cancel()

        // Newer version available on launch: shows dialog cleanly with no redundant TTS, Later dismisses it.
        val updateInfo = AppUpdateInfo(
            versionCode = 2L,
            versionName = "2.0",
            whatsNew = "New endgame training",
            downloadUrl = "https://example.com/release.apk"
        )
        val updateVm = ChessViewModel(
            computeDispatcher = testDispatcher,
            aiDelayMs = 0L,
            demoMoveIntervalOverrideMs = 10L,
            updateChecker = { UpdateCheckResult.UpdateAvailable(updateInfo) }
        )
        val launchEvents = mutableListOf<AudioFeedbackEvent>()
        val launchJob = launch { updateVm.audioEvents.collect { launchEvents.add(it) } }
        updateVm.checkForUpdatesOnLaunch(installedVersionCode = 1L)
        advanceUntilIdle()
        assertEquals(updateInfo, updateVm.uiState.value.availableUpdate)
        assertTrue("Launch dialog should let TalkBack announce dialog elements once without duplicate TTS", launchEvents.isEmpty())

        updateVm.dismissUpdateDialog()
        assertNull(updateVm.uiState.value.availableUpdate)
        launchJob.cancel()
    }

    @Test
    fun manualUpdateCheckInSettingsAnnouncesExactResultAloud() = runTest(testDispatcher) {
        // 1. Latest version announcement
        val upToDateVm = ChessViewModel(
            computeDispatcher = testDispatcher,
            aiDelayMs = 0L,
            demoMoveIntervalOverrideMs = 10L,
            updateChecker = { UpdateCheckResult.UpToDate }
        )
        val upToDateEvents = mutableListOf<AudioFeedbackEvent>()
        val job1 = launch { upToDateVm.audioEvents.collect { upToDateEvents.add(it) } }
        upToDateVm.checkForUpdatesManually(installedVersionCode = 1L)
        advanceUntilIdle()
        assertEquals(1, upToDateEvents.size)
        assertEquals("You are on the latest version", upToDateEvents.first().speech)
        assertNull(upToDateVm.uiState.value.availableUpdate)
        job1.cancel()

        // 2. Update available announcement + dialog shown
        val updateInfo = AppUpdateInfo(
            versionCode = 2L,
            versionName = "2.0",
            whatsNew = "Bug fixes",
            downloadUrl = "https://example.com/app-2.0.apk"
        )
        val updateVm = ChessViewModel(
            computeDispatcher = testDispatcher,
            aiDelayMs = 0L,
            demoMoveIntervalOverrideMs = 10L,
            updateChecker = { UpdateCheckResult.UpdateAvailable(updateInfo) }
        )
        val updateEvents = mutableListOf<AudioFeedbackEvent>()
        val job2 = launch { updateVm.audioEvents.collect { updateEvents.add(it) } }
        updateVm.checkForUpdatesManually(installedVersionCode = 1L)
        advanceUntilIdle()
        assertEquals(1, updateEvents.size)
        assertEquals("Update available, version 2.0", updateEvents.first().speech)
        assertEquals(updateInfo, updateVm.uiState.value.availableUpdate)
        job2.cancel()
    }

    @Test
    fun moveExplainerBuildsAccurateThreeSentencePositionReasonsInEnglishAndHindi() {
        // 1. Pawn e2 -> e3 opens a diagonal path for the bishop (3 short sentences).
        val start = ChessEngine.initialState()
        val e2e3 = ChessEngine.legalMovesFrom(start, sq("e2")).first { it.to == sq("e3") }
        val afterE3 = ChessEngine.applyMove(start, e2e3)
        val e3En = ChessMoveExplainer.explainMove(start, e2e3, afterE3, AppLanguage.ENGLISH_US)
        val e3Hi = ChessMoveExplainer.explainMove(start, e2e3, afterE3, AppLanguage.HINDI)
        assertTrue(e3En.startsWith("White pawn moved from e2 to e3."))
        assertTrue(e3En.contains("opened the path for the bishop", ignoreCase = true))
        assertEquals(3, e3En.count { it == '.' })
        assertTrue(e3Hi.contains("ऊँट"))
        assertEquals(3, e3Hi.count { it == '।' })

        // 2. Escaping check explains getting the king out of check in past tense.
        val inCheck = ChessEngine.fromFen("4k3/8/8/8/8/8/4r3/4K3 w - - 0 1")
        val kingEscape = ChessEngine.legalMovesFrom(inCheck, sq("e1")).first { it.to == sq("f1") }
        val afterEscape = ChessEngine.applyMove(inCheck, kingEscape)
        val escapeEn = ChessMoveExplainer.explainMove(inCheck, kingEscape, afterEscape, AppLanguage.ENGLISH_US)
        assertTrue(escapeEn.contains("got the king out of check", ignoreCase = true))
        assertEquals(3, escapeEn.count { it == '.' })

        // 3. Attacking a valuable enemy piece explains the attack in past tense and expects it to move away.
        val attackPos = ChessEngine.fromFen("4k3/8/3q4/8/8/8/1N6/4K3 w - - 0 1")
        val attackQueen = ChessEngine.legalMovesFrom(attackPos, sq("b2")).first { it.to == sq("c4") }
        val afterAttack = ChessEngine.applyMove(attackPos, attackQueen)
        val attackEn = ChessMoveExplainer.explainMove(attackPos, attackQueen, afterAttack, AppLanguage.ENGLISH_US)
        assertTrue(attackEn.contains("attacked the black queen", ignoreCase = true))
        assertTrue(attackEn.contains("queen has to move away", ignoreCase = true))
        assertEquals(3, attackEn.count { it == '.' })
    }

    @Test
    fun demoWaitsForExplanationSpeechAndGapWhenEnabledAndPlaysFastWhenDisabled() = runTest(testDispatcher) {
        // 1. Live Computer vs Computer with Move explanation ON:
        // waits for TTS completion, then starts the next move IMMEDIATELY with NO post-speech delay.
        val liveVm = ChessViewModel(
            computeDispatcher = testDispatcher,
            aiDelayMs = 0L,
            demoMoveIntervalOverrideMs = 50L,
            awaitSpeechCompletionInDemo = true
        )
        assertTrue(liveVm.uiState.value.moveExplanationEnabled)

        val events = mutableListOf<AudioFeedbackEvent>()
        val job = launch { liveVm.audioEvents.collect { events.add(it) } }

        liveVm.startComputerDemo(whiteLevel = 2, blackLevel = 2, userSide = PieceColor.WHITE)
        advanceTimeBy(60L)

        // Move 1 has happened with non-empty explanation detail and pending completionId.
        assertEquals(1, liveVm.uiState.value.history.size)
        assertTrue(liveVm.uiState.value.currentMoveExplanation.isNotBlank())
        val firstMoveEvent = events.last { it.completionId != null }
        assertNotNull(firstMoveEvent.followUpSpeech)
        assertEquals(liveVm.uiState.value.currentMoveExplanation, firstMoveEvent.followUpSpeech)

        // While TTS is still speaking (5s elapsed), move 2 MUST NOT happen!
        advanceTimeBy(5000L)
        assertEquals(1, liveVm.uiState.value.history.size)

        // As soon as speech finishes, move 2 plays immediately with no extra timer or pause.
        liveVm.onSpeechSequenceCompleted(firstMoveEvent.completionId!!)
        runCurrent()
        assertEquals(2, liveVm.uiState.value.history.size)

        // Even if move 2 speech finishes very quickly (e.g. 200ms), move 3 starts immediately with zero delay.
        val secondMoveEvent = events.last { it.completionId != null && it.completionId != firstMoveEvent.completionId }
        advanceTimeBy(200L)
        assertEquals(2, liveVm.uiState.value.history.size)
        liveVm.onSpeechSequenceCompleted(secondMoveEvent.completionId!!)
        runCurrent()
        assertEquals(3, liveVm.uiState.value.history.size)

        liveVm.stopDemo()
        advanceUntilIdle()
        job.cancel()

        // 2. Move explanation OFF: no explanation text/speech and fast pacing.
        val fastVm = ChessViewModel(
            computeDispatcher = testDispatcher,
            aiDelayMs = 0L,
            demoMoveIntervalOverrideMs = 50L,
            awaitSpeechCompletionInDemo = true
        )
        fastVm.setMoveExplanationEnabled(false)
        assertFalse(fastVm.uiState.value.moveExplanationEnabled)

        val fastEvents = mutableListOf<AudioFeedbackEvent>()
        val fastJob = launch { fastVm.audioEvents.collect { fastEvents.add(it) } }

        fastVm.startComputerDemo(whiteLevel = 2, blackLevel = 2, userSide = PieceColor.WHITE)
        advanceTimeBy(160L)
        fastVm.stopDemo()
        advanceUntilIdle()
        fastJob.cancel()

        assertTrue("Demo with explanations off should play multiple fast moves", fastVm.uiState.value.history.size >= 2)
        assertEquals("", fastVm.uiState.value.currentMoveExplanation)
        assertTrue("No follow-up explanation speech when switch is off", fastEvents.all { it.followUpSpeech == null })
    }

    @Test
    fun hindiGrammarAgreesWithPieceGenderAndSideForms() {
        // 1. White queen giving check uses feminine "गई", "देती है", and oblique "काले राजा को".
        val queenCheckPos = ChessEngine.fromFen("4k3/8/8/8/8/8/3Q4/4K3 w - - 0 1")
        val qCheckMove = ChessEngine.legalMovesFrom(queenCheckPos, sq("d2")).first { it.to == sq("e2") }
        val afterQCheck = ChessEngine.applyMove(queenCheckPos, qCheckMove)
        val qCheckHi = ChessMoveExplainer.explainMove(queenCheckPos, qCheckMove, afterQCheck, AppLanguage.HINDI)
        assertTrue("Expected feminine 'रानी ... गई': $qCheckHi", qCheckHi.contains("सफ़ेद रानी डी 2 से ई 2 पर गई।"))
        assertFalse("Must never say 'रानी गया': $qCheckHi", qCheckHi.contains("गया"))
        assertTrue("Expected ergative completed past check verb 'इसने ... शह दे दिया है': $qCheckHi", qCheckHi.contains("इसने काले राजा को शह दे दिया है।"))
        assertTrue("Expected 'अब काले राजा को': $qCheckHi", qCheckHi.contains("अब काले राजा को शह से बचना होगा।"))

        // 2. Black queen moving uses "काली रानी ... गई।" and never "काली को" or "काला को".
        val blackQueenPos = ChessEngine.fromFen("4k3/3q4/8/8/8/8/8/4K3 b - - 0 1")
        val bqMove = ChessEngine.legalMovesFrom(blackQueenPos, sq("d7")).first { it.to == sq("c6") }
        val afterBq = ChessEngine.applyMove(blackQueenPos, bqMove)
        val bqHi = ChessMoveExplainer.explainMove(blackQueenPos, bqMove, afterBq, AppLanguage.HINDI)
        assertTrue("Expected 'काली रानी ... गई': $bqHi", bqHi.contains("काली रानी डी 7 से सी 6 पर गई।"))
        assertFalse(bqHi.contains("काला को") || bqHi.contains("काली को"))

        // 3. Masculine knight moving uses "गया" and oblique "काले" (never "काला को" or "काली को").
        val knightPos = ChessEngine.fromFen("4k3/p7/8/8/8/8/1N6/4K3 w - - 0 1")
        val knMove = ChessEngine.legalMovesFrom(knightPos, sq("b2")).first { it.to == sq("a4") }
        val afterKn = ChessEngine.applyMove(knightPos, knMove)
        val knHi = ChessMoveExplainer.explainMove(knightPos, knMove, afterKn, AppLanguage.HINDI)
        assertTrue("Expected masculine 'घोड़ा ... गया': $knHi", knHi.contains("सफ़ेद घोड़ा बी 2 से ए 4 पर गया।"))
        assertTrue("Expected 'अब काले को' before postposition: $knHi", knHi.contains("अब काले को"))
        assertFalse("Must never say 'काला को': $knHi", knHi.contains("काला को"))
        assertFalse("Must never say 'काली को': $knHi", knHi.contains("काली को"))

        // 4. Turn announcements & selection/promotion verbs agree with gender and oblique case.
        assertEquals("अब काले की चाल है।", ChessStrings.turnToMove(PieceColor.BLACK, AppLanguage.HINDI))
        assertEquals("अब सफ़ेद की चाल है।", ChessStrings.turnToMove(PieceColor.WHITE, AppLanguage.HINDI))
        assertTrue(ChessStrings.pieceSelected(Piece(PieceColor.BLACK, PieceType.QUEEN), sq("d8"), 2, AppLanguage.HINDI).contains("काली रानी चुनी गई"))
        assertTrue(ChessStrings.pieceSelected(Piece(PieceColor.BLACK, PieceType.KNIGHT), sq("g8"), 2, AppLanguage.HINDI).contains("काला घोड़ा चुना गया"))
    }

    @Test
    fun demoAnnouncementOrderSpeaksMoveThenExplanationThenNextTurn() = runTest(testDispatcher) {
        // Hindi mode with Move explanation ON: speech = move only, followUp = explanation, trailing = "अब काले की चाल है।"
        val vm = ChessViewModel(
            computeDispatcher = testDispatcher,
            aiDelayMs = 0L,
            demoMoveIntervalOverrideMs = 50L,
            awaitSpeechCompletionInDemo = true
        )
        vm.onLanguageUpdated(
            language = AppLanguage.HINDI,
            activeVoiceName = null,
            supportsHindi = true
        )
        assertTrue(vm.uiState.value.moveExplanationEnabled)

        val events = mutableListOf<AudioFeedbackEvent>()
        val job = launch { vm.audioEvents.collect { events.add(it) } }

        vm.startComputerDemo(whiteLevel = 2, blackLevel = 2, userSide = PieceColor.WHITE)
        advanceTimeBy(60L)
        vm.stopDemo()
        advanceUntilIdle()
        job.cancel()

        val moveEvent = events.last { it.completionId != null }
        assertFalse(
            "Primary move speech must NOT announce next turn before explanation: ${moveEvent.speech}",
            moveEvent.speech.contains("की चाल") || moveEvent.speech.contains("to move")
        )
        assertNotNull("Move explanation must be spoken second", moveEvent.followUpSpeech)
        assertEquals("अब काले की चाल है।", moveEvent.trailingSpeech)

        // When Move explanation is OFF: turn suffix stays in primary speech and trailingSpeech is null.
        val offVm = ChessViewModel(
            computeDispatcher = testDispatcher,
            aiDelayMs = 0L,
            demoMoveIntervalOverrideMs = 50L
        )
        offVm.setMoveExplanationEnabled(false)
        val offEvents = mutableListOf<AudioFeedbackEvent>()
        val offJob = launch { offVm.audioEvents.collect { offEvents.add(it) } }
        offVm.startComputerDemo(whiteLevel = 2, blackLevel = 2, userSide = PieceColor.WHITE)
        advanceTimeBy(60L)
        offVm.stopDemo()
        advanceUntilIdle()
        offJob.cancel()

        val offMoveEvent = offEvents.last { it.speech.contains("to move") }
        assertNull(offMoveEvent.followUpSpeech)
        assertNull(offMoveEvent.trailingSpeech)
    }

    @Test
    fun hindiMoveExplanationsUseCompletedPastTenseAndPresentContinuousForDefense() {
        // 1. Open path (e2->e3) uses ergative completed past tense "इसने ... खोल दिया है।".
        val start = ChessEngine.initialState()
        val e2e3 = ChessEngine.legalMovesFrom(start, sq("e2")).first { it.to == sq("e3") }
        val afterE3 = ChessEngine.applyMove(start, e2e3)
        val e3Reason = ChessMoveExplainer.explainMoveReason(start, e2e3, afterE3, AppLanguage.HINDI)
        assertEquals("क्योंकि इसने ऊँट के लिए रास्ता खोल दिया है।", e3Reason)
        assertTrue(ChessMoveExplainer.explainMove(start, e2e3, afterE3, AppLanguage.HINDI).contains(e3Reason))

        // 2. Capture by queen uses ergative completed past tense "इसने ... मार दिया है।" (not "मारती है").
        val capPos = ChessEngine.fromFen("4k3/8/8/3p4/8/8/3Q4/4K3 w - - 0 1")
        val capMove = ChessEngine.legalMovesFrom(capPos, sq("d2")).first { it.to == sq("d5") }
        val afterCap = ChessEngine.applyMove(capPos, capMove)
        assertEquals(
            "क्योंकि इसने काले प्यादे को मार दिया है।",
            ChessMoveExplainer.explainMoveReason(capPos, capMove, afterCap, AppLanguage.HINDI)
        )

        // 3. King escaping check keeps intransitive completed past tense "निकल गया।".
        val inCheck = ChessEngine.fromFen("4k3/8/8/8/8/8/4r3/4K3 w - - 0 1")
        val escapeMove = ChessEngine.legalMovesFrom(inCheck, sq("e1")).first { it.to == sq("f1") }
        val afterEscape = ChessEngine.applyMove(inCheck, escapeMove)
        assertEquals(
            "क्योंकि राजा शह से बाहर निकल गया।",
            ChessMoveExplainer.explainMoveReason(inCheck, escapeMove, afterEscape, AppLanguage.HINDI)
        )

        // 4. Ongoing protection keeps present continuous "यह ... रक्षा कर रहा है।".
        val defPos = ChessEngine.fromFen("4k3/8/8/3r4/8/3P4/8/4KB2 w - - 0 1")
        val defMove = ChessEngine.legalMovesFrom(defPos, sq("f1")).first { it.to == sq("e2") }
        val afterDef = ChessEngine.applyMove(defPos, defMove)
        assertEquals(
            "क्योंकि यह ख़तरे में पड़े प्यादे की रक्षा कर रहा है।",
            ChessMoveExplainer.explainMoveReason(defPos, defMove, afterDef, AppLanguage.HINDI)
        )

        // 5. Centre control by knight b1->c3 uses completed past tense for played moves and future tense for unplayed suggestions.
        val nb1c3 = ChessEngine.legalMovesFrom(start, sq("b1")).first { it.to == sq("c3") }
        val afterNc3 = ChessEngine.applyMove(start, nb1c3)
        val nc3Reason = ChessMoveExplainer.explainMoveReason(start, nb1c3, afterNc3, AppLanguage.HINDI)
        assertEquals("क्योंकि इसने बोर्ड के बीच पर नियंत्रण बना लिया है।", nc3Reason)
        val nc3HintReason = ChessMoveExplainer.explainHintReason(start, nb1c3, afterNc3, AppLanguage.HINDI)
        assertEquals("क्योंकि इससे बोर्ड के बीच पर नियंत्रण बन जाएगा।", nc3HintReason)
        assertEquals(
            "सुझाव। घोड़े को बी एक से सी तीन पर चलें, क्योंकि इससे बोर्ड के बीच पर नियंत्रण बन जाएगा।",
            ChessStrings.liveGameHint(nb1c3, afterNc3, nc3HintReason, AppLanguage.HINDI)
        )

        // 6. Attacking an enemy piece uses ergative completed past tense "इसने ... पर हमला कर दिया है।".
        val atkPos = ChessEngine.fromFen("4k3/8/3r4/8/8/8/5N2/4K3 w - - 0 1")
        val atkMove = ChessEngine.legalMovesFrom(atkPos, sq("f2")).first { it.to == sq("e4") }
        val afterAtk = ChessEngine.applyMove(atkPos, atkMove)
        assertEquals(
            "क्योंकि इसने काले हाथी पर हमला कर दिया है।",
            ChessMoveExplainer.explainMoveReason(atkPos, atkMove, afterAtk, AppLanguage.HINDI)
        )

        // 7. Pinning an enemy piece uses ergative completed past tense "इसने ... पिन कर दिया है।".
        val pinPos = ChessEngine.fromFen("4k3/4n3/8/8/8/8/8/R6K w - - 0 1")
        val pinMove = ChessEngine.legalMovesFrom(pinPos, sq("a1")).first { it.to == sq("e1") }
        val afterPin = ChessEngine.applyMove(pinPos, pinMove)
        assertEquals(
            "क्योंकि इसने काले घोड़े को राजा के सामने पिन कर दिया है।",
            ChessMoveExplainer.explainMoveReason(pinPos, pinMove, afterPin, AppLanguage.HINDI)
        )

        // 8. Non-king blocking check uses ergative completed past tense "इसने राजा को शह से बचा लिया है।".
        val blockCheckPos = ChessEngine.fromFen("4k3/8/8/4r3/8/8/3R4/4K3 w - - 0 1")
        val blockMove = ChessEngine.legalMovesFrom(blockCheckPos, sq("d2")).first { it.to == sq("e2") }
        val afterBlock = ChessEngine.applyMove(blockCheckPos, blockMove)
        assertEquals(
            "क्योंकि इसने राजा को शह से बचा लिया है।",
            ChessMoveExplainer.explainMoveReason(blockCheckPos, blockMove, afterBlock, AppLanguage.HINDI)
        )
    }

    @Test
    fun liveGameHintSpeaksBestMoveAndReasonAndHandlesThinkingAndGameOver() = runTest(testDispatcher) {
        // 1. Play vs Computer in Hindi: speaks suggestion with natural Hindi squares + future-tense reason, replayable via Repeat.
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 500L, demoMoveIntervalOverrideMs = 50L)
        vm.onLanguageUpdated(AppLanguage.HINDI, activeVoiceName = null, supportsHindi = true)
        vm.startVsComputerGame(humanColor = PieceColor.WHITE, difficulty = AiDifficulty.HARD)

        val events = mutableListOf<AudioFeedbackEvent>()
        val job = launch { vm.audioEvents.collect { events.add(it) } }
        advanceUntilIdle()

        vm.requestGameHint()
        advanceUntilIdle()

        val hintSpeech = events.last().speech
        assertTrue("Hint must start with 'सुझाव।': $hintSpeech", hintSpeech.startsWith("सुझाव।"))
        assertTrue("Hint must include reason starting with 'क्योंकि': $hintSpeech", hintSpeech.contains("क्योंकि"))
        assertTrue(
            "Hint must speak natural Hindi squares and future tense: $hintSpeech",
            hintSpeech.contains(" से ") &&
                hintSpeech.contains(" पर चलें") &&
                (hintSpeech.contains("गा।") || hintSpeech.contains("गी।") || hintSpeech.contains("गे।"))
        )
        assertEquals(hintSpeech, vm.uiState.value.lastAnnouncement)

        // Repeat last announcement replays the exact hint speech.
        vm.onRepeatLastAnnouncement()
        advanceUntilIdle()
        assertEquals(hintSpeech, events.last().speech)

        // 2. Two Players mode no longer provides live Hint (requestGameHint is a no-op).
        vm.startTwoPlayerGame()
        advanceUntilIdle()
        val countBeforeTwoPlayerHint = events.size
        vm.requestGameHint()
        advanceUntilIdle()
        assertEquals("Two Players must not emit any hint speech", countBeforeTwoPlayerHint, events.size)

        // 3. Vs Computer while computer is thinking: speaks existing wait message.
        vm.startVsComputerGame(humanColor = PieceColor.BLACK, difficulty = AiDifficulty.EASY)
        assertTrue(vm.uiState.value.isComputerThinking)
        vm.requestGameHint()
        testDispatcher.scheduler.runCurrent()
        assertEquals(ChessStrings.waitForComputer(AppLanguage.HINDI), events.last().speech)

        // 4. Computer vs Computer stays in English in both languages; teaching demos stay localized.
        assertEquals(
            "Computer vs Computer, Level 5। आपने सफ़ेद चुना। अब सफ़ेद की चाल है।",
            ChessStrings.demoStarted(5, PieceColor.WHITE, AppLanguage.HINDI)
        )
        assertEquals(
            "Computer vs Computer, Level 5. You chose white. White to move.",
            ChessStrings.demoStarted(5, PieceColor.WHITE, AppLanguage.ENGLISH_US)
        )
        assertFalse(ChessStrings.demoStarted(5, PieceColor.WHITE, AppLanguage.ENGLISH_US).contains("demo", ignoreCase = true))
        assertTrue(ChessStrings.patternDemoStarted(DemoPattern.CHECKMATE, PieceColor.WHITE, PieceColor.WHITE, AppLanguage.HINDI).contains("डेमो"))

        job.cancel()
    }

    @Test
    fun soundSettingsHasDedicatedPageAndReturnsFromSoundPicker() {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)
        vm.openSettings()
        assertEquals(AppScreen.Settings, vm.uiState.value.screen)

        // Opening Sound settings navigates to its own screen with all 15 sound events available.
        vm.openSoundSettings()
        assertEquals(AppScreen.SoundSettings, vm.uiState.value.screen)
        assertEquals(15, SoundEvent.entries.size)

        // Opening a sound picker and saving returns to Sound settings (not main Settings).
        vm.openSoundPicker(SoundEvent.CHECK)
        assertEquals(AppScreen.SoundPicker(SoundEvent.CHECK), vm.uiState.value.screen)
        vm.selectDraftSound(SoundChoice.BuiltIn(2))
        val saved = vm.confirmSaveSoundChoice()
        assertEquals(SoundEvent.CHECK to SoundChoice.BuiltIn(2), saved)
        assertEquals(AppScreen.SoundSettings, vm.uiState.value.screen)
        assertEquals(SoundChoice.BuiltIn(2), vm.uiState.value.soundChoices[SoundEvent.CHECK])

        // Canceling out of SoundPicker also returns to Sound settings.
        vm.openSoundPicker(SoundEvent.WIN)
        vm.closeSoundPickerWithoutSaving()
        assertEquals(AppScreen.SoundSettings, vm.uiState.value.screen)

        // Back from Sound settings returns to main Settings.
        vm.openSettings()
        assertEquals(AppScreen.Settings, vm.uiState.value.screen)
    }

    @Test
    fun backgroundMusicSettingsDraftSaveDiscardAndTrackListBehavior() {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)

        // Navigate: Settings -> Sound settings -> Background music settings.
        vm.openSettings()
        vm.openSoundSettings()
        vm.openBackgroundMusicSettings(currentlyPlaying = false)
        assertEquals(AppScreen.BackgroundMusicSettings, vm.uiState.value.screen)
        assertFalse(vm.uiState.value.bgMusicEnabled)
        assertEquals(BackgroundMusicPlayer.DEFAULT_VOLUME, vm.uiState.value.bgMusicVolume)

        // Volume gain scales monotonically across 1..10.
        var prevGain = 0f
        for (vol in 1..10) {
            val gain = BackgroundMusicPlayer.volumeToGain(vol)
            assertTrue("Volume $vol gain ($gain) should exceed previous ($prevGain)", gain > prevGain)
            prevGain = gain
        }
        assertEquals(1.0f, BackgroundMusicPlayer.volumeToGain(10), 0.001f)

        // Adding tracks accumulates the list over time and selects latest in draft without auto-playing.
        val (track1, list1) = vm.addBackgroundMusicTrack("content://music/calm.mp3", "Calm Piano")
        val (track2, list2) = vm.addBackgroundMusicTrack("content://music/focus.mp3", "Focus Loop")
        assertEquals(1, list1.size)
        assertEquals(2, list2.size)
        assertEquals(track2.id, vm.uiState.value.draftBgMusicSelectedTrackId)
        assertNull(vm.uiState.value.previewingBgMusicTrackId)
        assertFalse(vm.uiState.value.isBgMusicPreviewPlaying)

        // Tapping a track name only selects it (does not play); tapping selected name again stays selected.
        vm.selectDraftBgMusicTrack(track1.id)
        assertEquals(track1.id, vm.uiState.value.draftBgMusicSelectedTrackId)
        assertNull(vm.uiState.value.previewingBgMusicTrackId)
        vm.selectDraftBgMusicTrack(track1.id)
        assertEquals("Tapping selected track again must keep it selected", track1.id, vm.uiState.value.draftBgMusicSelectedTrackId)

        // Separate preview button plays and pauses that one track without changing which track is selected.
        val previewActionT2 = vm.toggleBgMusicTrackPreview(track2.id)
        assertTrue(previewActionT2.shouldPlayPreview)
        assertEquals(track2.uri, previewActionT2.trackUri)
        assertEquals(track2.id, vm.uiState.value.previewingBgMusicTrackId)
        assertEquals("Previewing another track must not change selection", track1.id, vm.uiState.value.draftBgMusicSelectedTrackId)

        val pauseActionT2 = vm.toggleBgMusicTrackPreview(track2.id)
        assertFalse(pauseActionT2.shouldPlayPreview)
        assertNull(vm.uiState.value.previewingBgMusicTrackId)
        assertEquals(track1.id, vm.uiState.value.draftBgMusicSelectedTrackId)

        // If toggle is OFF and a preview is playing, turning toggle ON stops active preview
        // and starts the chosen background track from the very beginning.
        val previewStarted = vm.toggleBgMusicTrackPreview(track2.id)
        assertTrue(previewStarted.shouldPlayPreview)
        assertFalse(vm.uiState.value.draftBgMusicEnabled)
        val toggleOnAction = vm.setDraftBgMusicEnabled(true)
        assertTrue("Turning toggle ON must stop active preview", toggleOnAction.stopPreview)
        assertEquals("Turning toggle ON must start the chosen background track from beginning", track1.uri, toggleOnAction.startMainFromBeginningUri)
        assertFalse(toggleOnAction.stopMain)
        assertNull(vm.uiState.value.previewingBgMusicTrackId)
        assertTrue(vm.uiState.value.isBgMusicPreviewPlaying)

        // Changing toggle and volume in draft does NOT commit until Save.
        assertEquals(9, vm.setDraftBgMusicVolume(9))
        assertEquals(10, vm.setDraftBgMusicVolume(42)) // clamped to 10
        assertEquals(1, vm.setDraftBgMusicVolume(0))   // clamped to 1
        vm.setDraftBgMusicVolume(8)

        assertFalse("Saved enabled state must stay false before Save", vm.uiState.value.bgMusicEnabled)
        assertNull("Saved track must stay null before Save", vm.uiState.value.bgMusicSelectedTrackId)
        assertEquals(BackgroundMusicPlayer.DEFAULT_VOLUME, vm.uiState.value.bgMusicVolume)

        // Leaving without saving discards draft edits and returns to SoundSettings.
        vm.closeBackgroundMusicSettingsWithoutSaving()
        assertEquals(AppScreen.SoundSettings, vm.uiState.value.screen)
        assertFalse(vm.uiState.value.bgMusicEnabled)
        assertNull(vm.uiState.value.bgMusicSelectedTrackId)
        assertEquals(BackgroundMusicPlayer.DEFAULT_VOLUME, vm.uiState.value.bgMusicVolume)

        // Re-open, configure, and press Save: all three choices commit and survive navigation.
        vm.openBackgroundMusicSettings(currentlyPlaying = false)
        vm.selectDraftBgMusicTrack(track2.id)
        vm.setDraftBgMusicEnabled(true)
        vm.setDraftBgMusicVolume(7)
        val (savedEnabled, savedVol, savedTrackId) = vm.confirmSaveBackgroundMusicSettings()
        assertEquals(AppScreen.SoundSettings, vm.uiState.value.screen)
        assertTrue(savedEnabled)
        assertEquals(7, savedVol)
        assertEquals(track2.id, savedTrackId)
        assertTrue(vm.uiState.value.bgMusicEnabled)
        assertEquals(7, vm.uiState.value.bgMusicVolume)
        assertEquals(track2.id, vm.uiState.value.bgMusicSelectedTrackId)

        // Removing the saved track updates the list and cleanly clears saved selection + disables music.
        vm.openBackgroundMusicSettings(currentlyPlaying = true)
        val (afterRemove, savedCleared, stopNow) = vm.removeBackgroundMusicTrack(track2.id)
        assertEquals(1, afterRemove.size)
        assertEquals(track1.id, afterRemove.first().id)
        assertTrue(savedCleared)
        assertTrue(stopNow)
        assertNull(vm.uiState.value.bgMusicSelectedTrackId)
        assertFalse(vm.uiState.value.bgMusicEnabled)
    }

    @Test
    fun gameStartSoundPlaysWhenNewGameBeginsInEveryMode() = runTest(testDispatcher) {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)
        val events = mutableListOf<AudioFeedbackEvent>()
        val job = launch { vm.audioEvents.collect { events.add(it) } }
        testDispatcher.scheduler.runCurrent()

        vm.startTwoPlayerGame()
        testDispatcher.scheduler.runCurrent()
        assertEquals(SoundCue.Event(SoundEvent.GAME_START), events.last().cue)
        assertTrue("Starting Two Players must restart background music from beginning", events.last().restartBackgroundMusic)

        vm.startVsComputerGame(PieceColor.WHITE, AiDifficulty.MEDIUM)
        testDispatcher.scheduler.runCurrent()
        assertEquals(SoundCue.Event(SoundEvent.GAME_START), events.last().cue)
        assertTrue("Starting Vs Computer must restart background music from beginning", events.last().restartBackgroundMusic)

        vm.startComputerDemo(whiteLevel = 4, blackLevel = 4, userSide = PieceColor.WHITE)
        testDispatcher.scheduler.runCurrent()
        assertEquals(SoundCue.Event(SoundEvent.GAME_START), events.last().cue)
        assertTrue("Starting Computer vs Computer must restart background music from beginning", events.last().restartBackgroundMusic)
        vm.stopDemo()
        advanceUntilIdle()

        vm.startRandomPuzzleSession(ChessPuzzleRepository.puzzles.take(10))
        testDispatcher.scheduler.runCurrent()
        assertEquals(SoundCue.Event(SoundEvent.GAME_START), events.last().cue)
        assertTrue("Starting a new puzzle session must restart background music from beginning", events.last().restartBackgroundMusic)

        job.cancel()
    }

    @Test
    fun unifiedStrengthScaleMakesHardStrongerThanMediumAndEasyAndLevelTenStrongerThanLevelOne() {
        // 1. Difficulty strengths & Computer vs Computer levels 1..10 share the exact 10..100 scale.
        assertEquals(25, AiDifficulty.EASY.strength)
        assertEquals(60, AiDifficulty.MEDIUM.strength)
        assertEquals(100, AiDifficulty.HARD.strength)
        for (level in 1..10) {
            assertEquals(level * 10, ChessAi.strengthForDemoLevel(level))
        }

        // 2. Random move probability strictly decreases from strength 10 down to 0.0 at strength 100,
        //    and search + quiescence depth never decreases as strength rises.
        var prevProb = 1.0
        var prevTotalDepth = 0
        for (strength in 10..100 step 10) {
            val prob = ChessAi.randomMoveProbabilityForStrength(strength)
            assertTrue("Random prob at $strength ($prob) must be < previous ($prevProb)", prob < prevProb)
            prevProb = prob

            val totalDepth = ChessAi.searchDepthForStrength(strength) + ChessAi.quiescenceDepthForStrength(strength)
            assertTrue("Total search depth at $strength ($totalDepth) must be >= previous ($prevTotalDepth)", totalDepth >= prevTotalDepth)
            prevTotalDepth = totalDepth
        }
        assertEquals(0.0, ChessAi.randomMoveProbabilityForStrength(100), 0.0001)
        assertTrue(ChessAi.randomMoveProbabilityForStrength(10) >= 0.80)

        // 3. Tactical free-queen capture position: Hard captures 100%, Medium captures most of the time,
        //    Easy sometimes ignores the free queen, and Demo Level 10 dramatically beats Level 1.
        val freeQueenPos = ChessEngine.fromFen("4k3/8/8/3q4/8/8/3R4/4K3 w - - 0 1")
        val trials = 40
        var hardTakes = 0
        var mediumTakes = 0
        var easyTakes = 0
        var level10Takes = 0
        var level1Takes = 0

        for (i in 0 until trials) {
            if (ChessAi.chooseMove(freeQueenPos, AiDifficulty.HARD, random = Random(1000 + i))?.to == sq("d5")) hardTakes++
            if (ChessAi.chooseMove(freeQueenPos, AiDifficulty.MEDIUM, random = Random(2000 + i))?.to == sq("d5")) mediumTakes++
            if (ChessAi.chooseMove(freeQueenPos, AiDifficulty.EASY, random = Random(3000 + i))?.to == sq("d5")) easyTakes++
            if (ChessAi.chooseMoveForDemoLevel(freeQueenPos, 10, random = Random(4000 + i))?.to == sq("d5")) level10Takes++
            if (ChessAi.chooseMoveForDemoLevel(freeQueenPos, 1, random = Random(5000 + i))?.to == sq("d5")) level1Takes++
        }

        assertEquals("Hard (100%) must always capture the free queen", trials, hardTakes)
        assertEquals("Demo Level 10 (100%) must always capture the free queen", trials, level10Takes)
        assertTrue("Medium ($mediumTakes) should capture free queen more often than Easy ($easyTakes)", mediumTakes > easyTakes)
        assertTrue("Easy ($easyTakes/$trials) must sometimes ignore the free queen", easyTakes < trials)
        assertTrue("Level 10 ($level10Takes) must vastly outperform Level 1 ($level1Takes)", level10Takes > level1Takes + 15)
    }

    @Test
    fun freshOpeningEveryGameVariesSoundOpeningsAtHighStrengthAndAllowsCarelessAtLowStrength() {
        ChessAi.resetOpeningHistory()
        val initial = ChessEngine.initialState()
        val soundWhiteFirstMoves = setOf("e2e4", "d2d4", "c2c4", "g1f3", "b1c3", "g2g3", "b2b3")

        val hardOpenings = mutableListOf<String>()
        for (game in 0 until 6) {
            val move = ChessAi.chooseMove(initial, AiDifficulty.HARD, random = Random(800 + game))
            assertNotNull(move)
            val uci = "${move!!.from.toAlgebraic()}${move.to.toAlgebraic()}"
            assertTrue("Hard opening $uci must be a sound classical opening", uci in soundWhiteFirstMoves)
            if (hardOpenings.isNotEmpty()) {
                assertNotEquals("Consecutive games must not repeat the same opening", hardOpenings.last(), uci)
            }
            hardOpenings.add(uci)
        }
        assertTrue("6 games should produce at least 4 distinct openings: $hardOpenings", hardOpenings.toSet().size >= 4)

        // Low strength (Level 1 / strength 10) varies move 1 and allows careless non-book openings.
        ChessAi.resetOpeningHistory()
        val lowOpenings = (0 until 20).map { game ->
            val move = ChessAi.chooseMoveForDemoLevel(initial, level = 1, random = Random(900 + game))!!
            "${move.from.toAlgebraic()}${move.to.toAlgebraic()}"
        }
        assertTrue("Low strength should sometimes play careless non-book openings: $lowOpenings", lowOpenings.any { it !in soundWhiteFirstMoves })
        assertTrue("Low strength should vary openings across games: $lowOpenings", lowOpenings.toSet().size >= 5)
    }

    @Test
    fun scriptedDemoGapPreservesExistingPacing() {
        assertEquals(2500L, ChessViewModel.SCRIPTED_DEMO_MOVE_GAP_MS)
    }

    @Test
    fun soundPickerRowsSeparateSelectionFromPreviewAndKeepNothingUntilSave() {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)
        vm.openSoundSettings()
        vm.openSoundPicker(SoundEvent.PIECE_MOVE)

        // Initially Sound 1 is selected and no preview is playing.
        assertEquals(SoundChoice.BuiltIn(0), vm.uiState.value.draftSoundChoice)
        assertNull(vm.uiState.value.playingSoundPreviewKey)

        // Tapping another sound selects it and deselects the previous one without starting preview.
        vm.selectDraftSound(SoundChoice.BuiltIn(2))
        assertEquals(SoundChoice.BuiltIn(2), vm.uiState.value.draftSoundChoice)
        assertNull(vm.uiState.value.playingSoundPreviewKey)
        // Tapping the already-selected sound again keeps it selected.
        vm.selectDraftSound(SoundChoice.BuiltIn(2))
        assertEquals(SoundChoice.BuiltIn(2), vm.uiState.value.draftSoundChoice)
        // Nothing stored in saved choices until Save.
        assertEquals(SoundChoice.BuiltIn(0), vm.uiState.value.soundChoices[SoundEvent.PIECE_MOVE])

        // Separate preview button starts and stops preview for a single sound without altering selection.
        assertTrue(vm.toggleSoundPreview(SoundChoice.BuiltIn(4)).shouldPlay)
        assertEquals(ChessViewModel.soundPreviewKey(SoundChoice.BuiltIn(4)), vm.uiState.value.playingSoundPreviewKey)
        assertEquals(SoundChoice.BuiltIn(2), vm.uiState.value.draftSoundChoice)

        // Pausing the preview stops it and resets key to null.
        assertFalse(vm.toggleSoundPreview(SoundChoice.BuiltIn(4)).shouldPlay)
        assertNull(vm.uiState.value.playingSoundPreviewKey)

        // Leaving without saving discards selection; re-opening & pressing Save stores it permanently.
        vm.closeSoundPickerWithoutSaving()
        assertEquals(SoundChoice.BuiltIn(0), vm.uiState.value.soundChoices[SoundEvent.PIECE_MOVE])

        vm.openSoundPicker(SoundEvent.PIECE_MOVE)
        vm.selectDraftSound(SoundChoice.BuiltIn(3))
        vm.toggleSoundPreview(SoundChoice.BuiltIn(3))
        val saved = vm.confirmSaveSoundChoice()
        assertEquals(SoundEvent.PIECE_MOVE to SoundChoice.BuiltIn(3), saved)
        assertEquals(SoundChoice.BuiltIn(3), vm.uiState.value.soundChoices[SoundEvent.PIECE_MOVE])
        assertNull("Saving must clear any active preview", vm.uiState.value.playingSoundPreviewKey)
    }

    @Test
    fun puzzlesGateNextUntilSolvedAndSupportPreviousPuzzleNavigation() {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)
        val session = ChessPuzzleRepository.puzzles.take(10)
        vm.startRandomPuzzleSession(customSession = session)

        // On Puzzle 1 (unsolved): both Previous puzzle and Next puzzle are disabled.
        assertEquals(0, vm.uiState.value.puzzleIndex)
        assertFalse("Previous puzzle must be disabled on first puzzle", vm.uiState.value.canGoPreviousPuzzle)
        assertFalse("Next puzzle must be disabled until current puzzle is solved", vm.uiState.value.canGoNextPuzzle)

        // Calling nextPuzzle() or previousPuzzle() while disabled must not move away from Puzzle 1.
        vm.nextPuzzle()
        vm.previousPuzzle()
        assertEquals(0, vm.uiState.value.puzzleIndex)

        // Solve Puzzle 1 (d1 -> d8 checkmate): Next puzzle becomes enabled and advances to Puzzle 2.
        vm.onSquareTapped(sq("d1"))
        vm.onSquareTapped(sq("d8"))
        assertTrue(vm.uiState.value.puzzleSolved)
        assertTrue(vm.uiState.value.canGoNextPuzzle)

        vm.nextPuzzle()
        assertEquals(1, vm.uiState.value.puzzleIndex)
        assertTrue("Previous puzzle must be enabled on puzzle 2", vm.uiState.value.canGoPreviousPuzzle)
        assertFalse("Next puzzle must be disabled again on unsolved puzzle 2", vm.uiState.value.canGoNextPuzzle)

        // Calling nextPuzzle() on unsolved puzzle 2 stays on puzzle 2.
        vm.nextPuzzle()
        assertEquals(1, vm.uiState.value.puzzleIndex)

        // Previous puzzle returns to puzzle 1 (where Previous is disabled again, and Next remains allowed since puzzle 1 was solved).
        vm.previousPuzzle()
        assertEquals(0, vm.uiState.value.puzzleIndex)
        assertFalse(vm.uiState.value.canGoPreviousPuzzle)
        assertTrue(vm.uiState.value.canGoNextPuzzle)
    }

    @Test
    fun voiceListFiltersStrictlyByLanguageAndAutoSelectsMatchingVoice() {
        val allVoices = listOf(
            TtsVoiceOption(name = "en-us-1", label = "English (US) · Voice 1", languageCode = "en-US", supportsHindi = false),
            TtsVoiceOption(name = "en-gb-1", label = "English (UK) · Voice 1", languageCode = "en-GB", supportsHindi = false),
            TtsVoiceOption(name = "en-in-1", label = "English (India) · Voice 1", languageCode = "en-IN", supportsHindi = false),
            TtsVoiceOption(name = "en-au-1", label = "English (Australia) · Voice 1", languageCode = "en-AU", supportsHindi = false),
            TtsVoiceOption(name = "en-bare", label = "English · Voice 1", languageCode = "en", supportsHindi = false),
            TtsVoiceOption(name = "hi-in-1", label = "Hindi (India) · Voice 1", languageCode = "hi", supportsHindi = true),
            TtsVoiceOption(name = "hi-in-2", label = "Hindi (India) · Voice 2", languageCode = "hi-IN", supportsHindi = true),
            TtsVoiceOption(name = "fr-fr-1", label = "French (France) · Voice 1", languageCode = "fr", supportsHindi = false),
            TtsVoiceOption(name = "es-es-1", label = "Spanish (Spain) · Voice 1", languageCode = "es", supportsHindi = false)
        )

        val usOnly = ChessAudioController.filterVoicesForLanguage(allVoices, AppLanguage.ENGLISH_US)
        assertEquals(listOf("en-us-1"), usOnly.map { it.name })

        val ukOnly = ChessAudioController.filterVoicesForLanguage(allVoices, AppLanguage.ENGLISH_UK)
        assertEquals(listOf("en-gb-1"), ukOnly.map { it.name })

        val indiaOnly = ChessAudioController.filterVoicesForLanguage(allVoices, AppLanguage.ENGLISH_INDIA)
        assertEquals(listOf("en-in-1"), indiaOnly.map { it.name })

        val hindiOnly = ChessAudioController.filterVoicesForLanguage(allVoices, AppLanguage.HINDI)
        assertEquals(listOf("hi-in-1", "hi-in-2"), hindiOnly.map { it.name })

        // Switching from English US voice to Hindi automatically selects a matching Hindi voice.
        val resolvedHi = ChessAudioController.resolveVoiceForLanguage("en-us-1", allVoices, AppLanguage.HINDI)
        assertEquals("hi-in-1", resolvedHi?.name)

        // Switching from Hindi voice to English US automatically selects an English US voice.
        val resolvedUs = ChessAudioController.resolveVoiceForLanguage("hi-in-2", allVoices, AppLanguage.ENGLISH_US)
        assertEquals("en-us-1", resolvedUs?.name)

        // Keeping an already-matching variant voice preserves the user's pick.
        val keptUk = ChessAudioController.resolveVoiceForLanguage("en-gb-1", allVoices, AppLanguage.ENGLISH_UK)
        assertEquals("en-gb-1", keptUk?.name)
    }

    @Test
    fun previewTakesOverFromBackgroundMusicAndStaysOffOnPauseUntilToggleOn() {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)
        vm.openSettings()
        vm.openSoundSettings()
        vm.openBackgroundMusicSettings(currentlyPlaying = false)

        val (track1, _) = vm.addBackgroundMusicTrack("content://music/one.mp3", "Track One")
        val (track2, _) = vm.addBackgroundMusicTrack("content://music/two.mp3", "Track Two")
        vm.selectDraftBgMusicTrack(track1.id)
        vm.setDraftBgMusicEnabled(true)
        vm.confirmSaveBackgroundMusicSettings()
        assertTrue(vm.uiState.value.bgMusicEnabled)

        // 1. Pressing Play preview on Background Music page while bg music is ON turns bg music OFF automatically.
        vm.openBackgroundMusicSettings(currentlyPlaying = true)
        assertTrue(vm.uiState.value.draftBgMusicEnabled)
        val bgPreviewStart = vm.toggleBgMusicTrackPreview(track2.id)
        assertTrue(bgPreviewStart.shouldPlayPreview)
        assertTrue("Play preview must turn background music off", bgPreviewStart.turnedOffBackgroundMusic)
        assertFalse(vm.uiState.value.draftBgMusicEnabled)
        assertFalse(vm.uiState.value.bgMusicEnabled)
        assertFalse(vm.uiState.value.isBgMusicPreviewPlaying)
        assertEquals(track2.id, vm.uiState.value.previewingBgMusicTrackId)

        // 2. Pressing Pause preview stops preview and keeps background music OFF.
        val bgPreviewPause = vm.toggleBgMusicTrackPreview(track2.id)
        assertFalse(bgPreviewPause.shouldPlayPreview)
        assertNull(vm.uiState.value.previewingBgMusicTrackId)
        assertFalse(vm.uiState.value.draftBgMusicEnabled)
        assertFalse(vm.uiState.value.bgMusicEnabled)

        // 3. Turning the background toggle ON while a preview is playing stops preview & starts track from beginning.
        vm.toggleBgMusicTrackPreview(track2.id)
        assertEquals(track2.id, vm.uiState.value.previewingBgMusicTrackId)
        val toggleOn = vm.setDraftBgMusicEnabled(true)
        assertTrue(toggleOn.stopPreview)
        assertEquals(track1.uri, toggleOn.startMainFromBeginningUri)
        assertNull(vm.uiState.value.previewingBgMusicTrackId)
        assertTrue(vm.uiState.value.draftBgMusicEnabled)

        // Save bg music ON again, then verify game sound previews play alongside background music without turning it off.
        vm.confirmSaveBackgroundMusicSettings()
        assertTrue(vm.uiState.value.bgMusicEnabled)

        vm.openSoundPicker(SoundEvent.CHECK)
        val soundPreviewStart = vm.toggleSoundPreview(SoundChoice.BuiltIn(1))
        assertTrue(soundPreviewStart.shouldPlay)
        assertFalse("Game sound preview must NOT turn background music off", soundPreviewStart.turnedOffBackgroundMusic)
        assertTrue(vm.uiState.value.bgMusicEnabled)
        assertTrue(vm.uiState.value.draftBgMusicEnabled)

        // Pausing the game sound preview leaves background music ON.
        val soundPreviewPause = vm.toggleSoundPreview(SoundChoice.BuiltIn(1))
        assertFalse(soundPreviewPause.shouldPlay)
        assertTrue(vm.uiState.value.bgMusicEnabled)
        assertNull(vm.uiState.value.playingSoundPreviewKey)

        // If background music is OFF, starting/stopping a game sound preview leaves it OFF.
        vm.openBackgroundMusicSettings(currentlyPlaying = false)
        vm.setDraftBgMusicEnabled(false)
        vm.confirmSaveBackgroundMusicSettings()
        assertFalse(vm.uiState.value.bgMusicEnabled)

        vm.openSoundPicker(SoundEvent.PIECE_CAPTURE)
        val customSoundPreview = vm.toggleSoundPreview(SoundChoice.BuiltIn(2))
        assertTrue(customSoundPreview.shouldPlay)
        assertFalse(customSoundPreview.turnedOffBackgroundMusic)
        assertFalse(vm.uiState.value.bgMusicEnabled)
        vm.toggleSoundPreview(SoundChoice.BuiltIn(2))
        assertFalse(vm.uiState.value.bgMusicEnabled)
    }

    @Test
    fun englishVariantsAndEngineFilteringRestrictToUsUkIndiaOnly() {
        // Only English US, English UK, English India, and Hindi exist in AppLanguage.
        assertEquals(
            listOf(AppLanguage.ENGLISH_US, AppLanguage.ENGLISH_UK, AppLanguage.ENGLISH_INDIA, AppLanguage.HINDI),
            AppLanguage.entries
        )
        assertEquals(
            listOf("English US", "English UK", "English India", "हिन्दी"),
            AppLanguage.entries.map { it.displayLabel }
        )
        assertEquals(AppLanguage.ENGLISH_US, AppLanguage.fromCode("en"))
        assertEquals(AppLanguage.ENGLISH_UK, AppLanguage.fromCode("en-GB"))
        assertEquals(AppLanguage.ENGLISH_INDIA, AppLanguage.fromCode("en-IN"))

        // 3-letter ISO codes & script subtags match strictly; other English variants are rejected.
        assertTrue(ChessAudioController.voiceMatchesLanguage("eng-USA", AppLanguage.ENGLISH_US))
        assertTrue(ChessAudioController.voiceMatchesLanguage("en-Latn-GB", AppLanguage.ENGLISH_UK))
        assertTrue(ChessAudioController.voiceMatchesLanguage("eng-IND", AppLanguage.ENGLISH_INDIA))
        assertFalse(ChessAudioController.voiceMatchesLanguage("en-AU", AppLanguage.ENGLISH_US))
        assertFalse(ChessAudioController.voiceMatchesLanguage("en-CA", AppLanguage.ENGLISH_UK))
        assertFalse(ChessAudioController.voiceMatchesLanguage("en-US", AppLanguage.ENGLISH_INDIA))
        assertFalse(ChessAudioController.voiceMatchesLanguage("en", AppLanguage.ENGLISH_US))

        // Engines that cannot speak the chosen variant are excluded from the engine dropdown.
        val engines = listOf(
            TtsEngineOption("pkg.google", "Google TTS", setOf(AppLanguage.ENGLISH_US, AppLanguage.ENGLISH_UK, AppLanguage.ENGLISH_INDIA, AppLanguage.HINDI)),
            TtsEngineOption("pkg.us_only", "US Only TTS", setOf(AppLanguage.ENGLISH_US)),
            TtsEngineOption("pkg.hindi_in", "India TTS", setOf(AppLanguage.ENGLISH_INDIA, AppLanguage.HINDI))
        )
        assertEquals(
            listOf("pkg.google", "pkg.us_only"),
            ChessAudioController.filterEnginesForLanguage(engines, AppLanguage.ENGLISH_US).map { it.packageName }
        )
        assertEquals(
            listOf("pkg.google"),
            ChessAudioController.filterEnginesForLanguage(engines, AppLanguage.ENGLISH_UK).map { it.packageName }
        )
        assertEquals(
            listOf("pkg.google", "pkg.hindi_in"),
            ChessAudioController.filterEnginesForLanguage(engines, AppLanguage.ENGLISH_INDIA).map { it.packageName }
        )
        assertEquals(
            "pkg.google",
            ChessAudioController.resolveEngineForLanguage("pkg.us_only", engines, AppLanguage.ENGLISH_UK)?.packageName
        )
    }

    @Test
    fun englishAnnouncementsUsePastTenseAndHintsUseFutureTense() {
        val start = ChessEngine.initialState()
        val e2e3 = ChessEngine.legalMovesFrom(start, sq("e2")).first { it.to == sq("e3") }
        val afterE3 = ChessEngine.applyMove(start, e2e3)

        // Move announcement uses past tense.
        val moveAnn = ChessStrings.formatMoveAnnouncement(e2e3, afterE3, AppLanguage.ENGLISH_US, includeTurnSuffix = false)
        assertTrue("Move announcement should use past tense: $moveAnn", moveAnn.contains("moved from e 2 to e 3"))

        // Explanation of played move uses past tense.
        val explanation = ChessMoveExplainer.explainMove(start, e2e3, afterE3, AppLanguage.ENGLISH_UK)
        assertTrue(explanation.startsWith("White pawn moved from e2 to e3."))
        assertTrue(explanation.contains("Because it opened the path for the bishop."))

        // Hint for unplayed move uses future tense ("This will ...").
        val hintReason = ChessMoveExplainer.explainHintReason(start, e2e3, afterE3, AppLanguage.ENGLISH_INDIA)
        assertEquals("This will open the path for the bishop.", hintReason)
        val hintText = ChessStrings.liveGameHint(e2e3, afterE3, hintReason, AppLanguage.ENGLISH_US)
        assertEquals(
            "Suggestion. Move the pawn from e2 to e3. This will open the path for the bishop.",
            hintText
        )
        assertFalse(hintText.contains("This opens"))

        // Check escape hint also uses future tense.
        val inCheck = ChessEngine.fromFen("4k3/8/8/8/8/8/4r3/4K3 w - - 0 1")
        val kingEscape = ChessEngine.legalMovesFrom(inCheck, sq("e1")).first { it.to == sq("f1") }
        val afterEscape = ChessEngine.applyMove(inCheck, kingEscape)
        assertEquals(
            "This will get your king out of check.",
            ChessMoveExplainer.explainHintReason(inCheck, kingEscape, afterEscape, AppLanguage.ENGLISH_US)
        )
    }

    @Test
    fun showSuggestionButtonKeepsEnglishLabelInVsComputerOnly() {
        val vsComputer = GameMode.VsComputer(PieceColor.WHITE, AiDifficulty.MEDIUM)
        // Play vs Computer ALWAYS displays and announces "Show Suggestion" in English, even in Hindi mode.
        for (lang in AppLanguage.entries) {
            assertEquals("Show Suggestion", liveHintButtonLabel(vsComputer, lang))
        }
        // Two Players keeps its existing Hint label in both English and Hindi (not renamed).
        assertEquals("Hint", liveHintButtonLabel(GameMode.TwoPlayers, AppLanguage.ENGLISH_US))
        assertEquals("Hint", liveHintButtonLabel(GameMode.TwoPlayers, AppLanguage.ENGLISH_UK))
        assertEquals("Hint", liveHintButtonLabel(GameMode.TwoPlayers, AppLanguage.ENGLISH_INDIA))
        assertEquals("हिंट", liveHintButtonLabel(GameMode.TwoPlayers, AppLanguage.HINDI))
    }

    @Test
    fun hindiAndEnglishSuggestionsUseFutureTenseWhilePlayedMovesUsePastTense() {
        val start = ChessEngine.initialState()
        val e2e3 = ChessEngine.legalMovesFrom(start, sq("e2")).first { it.to == sq("e3") }
        val afterE3 = ChessEngine.applyMove(start, e2e3)

        // Hindi suggestion (unplayed) uses future tense with natural Devanagari square words.
        val hiHintReason = ChessMoveExplainer.explainHintReason(start, e2e3, afterE3, AppLanguage.HINDI)
        assertEquals("क्योंकि इससे ऊँट के लिए रास्ता खुल जाएगा।", hiHintReason)
        assertEquals(
            "सुझाव। प्यादे को ई दो से ई तीन पर चलें, क्योंकि इससे ऊँट के लिए रास्ता खुल जाएगा।",
            ChessStrings.liveGameHint(e2e3, afterE3, hiHintReason, AppLanguage.HINDI)
        )
        // Played move explanation in Hindi stays in completed past tense.
        assertEquals(
            "क्योंकि इसने ऊँट के लिए रास्ता खोल दिया है।",
            ChessMoveExplainer.explainMoveReason(start, e2e3, afterE3, AppLanguage.HINDI)
        )

        // English suggestion (unplayed) uses future tense while played move explanation uses past tense.
        val enHintReason = ChessMoveExplainer.explainHintReason(start, e2e3, afterE3, AppLanguage.ENGLISH_US)
        assertEquals("This will open the path for the bishop.", enHintReason)
        assertEquals(
            "Suggestion. Move the pawn from e2 to e3. This will open the path for the bishop.",
            ChessStrings.liveGameHint(e2e3, afterE3, enHintReason, AppLanguage.ENGLISH_US)
        )
        assertEquals(
            "Because it opened the path for the bishop.",
            ChessMoveExplainer.explainMoveReason(start, e2e3, afterE3, AppLanguage.ENGLISH_US)
        )

        // Queen escaping attack uses feminine future tense in Hindi suggestion and feminine past tense when played.
        val queenDanger = ChessEngine.fromFen("4k3/8/8/4r3/8/8/4Q3/K7 w - - 0 1")
        val queenMove = ChessEngine.legalMovesFrom(queenDanger, sq("e2")).first { it.to == sq("f3") }
        val afterQueenMove = ChessEngine.applyMove(queenDanger, queenMove)
        assertEquals(
            "क्योंकि इससे रानी ख़तरे से बाहर निकल जाएगी।",
            ChessMoveExplainer.explainHintReason(queenDanger, queenMove, afterQueenMove, AppLanguage.HINDI)
        )
        assertEquals(
            "क्योंकि रानी ख़तरे से बाहर निकल गई।",
            ChessMoveExplainer.explainMoveReason(queenDanger, queenMove, afterQueenMove, AppLanguage.HINDI)
        )
    }

    @Test
    fun moveHistoryTracksPlayedMovesInSyncAndFormatsEnglishAndHindi() = runTest(testDispatcher) {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)

        // Empty state messaging in both English and Hindi.
        assertEquals("No moves have been played yet.", ChessStrings.noMovesYet(AppLanguage.ENGLISH_US))
        assertEquals("अभी तक कोई चाल नहीं चली गई है।", ChessStrings.noMovesYet(AppLanguage.HINDI))

        // Start Two Players game -> history starts empty.
        vm.startTwoPlayerGame()
        assertTrue(vm.uiState.value.moveHistory.isEmpty())

        // Play a sequence including a5->a6 and a queen move to test English & Hindi past tense + gender agreement.
        val moves = listOf(
            "a2" to "a4",
            "e7" to "e5",
            "a4" to "a5",
            "d8" to "h4",
            "a5" to "a6"
        )
        for ((from, to) in moves) {
            vm.onSquareTapped(sq(from))
            vm.onSquareTapped(sq(to))
        }

        val history = vm.uiState.value.moveHistory
        assertEquals(5, history.size)
        assertEquals(vm.uiState.value.history.size, history.size)

        // Verify chronological order and exact past-tense formatting for Pawn a5->a6 (last move).
        val lastMove = history.last()
        assertEquals(sq("a5"), lastMove.from)
        assertEquals(sq("a6"), lastMove.to)
        assertEquals("Pawn moved from A5 to A6.", ChessStrings.formatMoveHistoryEntry(lastMove, AppLanguage.ENGLISH_US))
        assertEquals("प्यादा ए पांच से ए छह पर चला।", ChessStrings.formatMoveHistoryEntry(lastMove, AppLanguage.HINDI))

        // Verify feminine verb form for Queen in Hindi move history.
        val queenMove = history[3]
        assertEquals(PieceType.QUEEN, queenMove.piece.type)
        assertEquals("Queen moved from D8 to H4.", ChessStrings.formatMoveHistoryEntry(queenMove, AppLanguage.ENGLISH_UK))
        assertEquals("रानी डी आठ से एच चार पर चली।", ChessStrings.formatMoveHistoryEntry(queenMove, AppLanguage.HINDI))

        // Undo removes the last move from moveHistory in sync with board state.
        vm.onUndo()
        assertEquals(4, vm.uiState.value.moveHistory.size)
        assertEquals(sq("h4"), vm.uiState.value.moveHistory.last().to)

        // Starting a new game resets moveHistory to empty.
        vm.startVsComputerGame(PieceColor.WHITE, AiDifficulty.EASY)
        assertTrue(vm.uiState.value.moveHistory.isEmpty())
    }

    @Test
    fun whiteAndBlackPieceListsShowActivePiecesOnlyAndRemoveCapturedPieces() = runTest(testDispatcher) {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)
        vm.startTwoPlayerGame()

        // Initially 16 white pieces and 16 black pieces on the board.
        val initialWhite = ChessStrings.listPiecesOnBoard(vm.uiState.value.gameState, PieceColor.WHITE)
        val initialBlack = ChessStrings.listPiecesOnBoard(vm.uiState.value.gameState, PieceColor.BLACK)
        assertEquals(16, initialWhite.size)
        assertEquals(16, initialBlack.size)
        assertEquals("White king on E1", ChessStrings.formatPieceListEntry(initialWhite.first().first, initialWhite.first().second, AppLanguage.ENGLISH_US))
        assertEquals("सफ़ेद राजा ई एक पर", ChessStrings.formatPieceListEntry(initialWhite.first().first, initialWhite.first().second, AppLanguage.HINDI))
        assertEquals("Black queen on D8", ChessStrings.formatPieceListEntry(initialBlack[1].first, initialBlack[1].second, AppLanguage.ENGLISH_INDIA))
        assertEquals("काली रानी डी आठ पर", ChessStrings.formatPieceListEntry(initialBlack[1].first, initialBlack[1].second, AppLanguage.HINDI))

        // Play e2->e4, d7->d5, e4xd5 (white pawn captures black pawn on d5).
        for ((from, to) in listOf("e2" to "e4", "d7" to "d5", "e4" to "d5")) {
            vm.onSquareTapped(sq(from))
            vm.onSquareTapped(sq(to))
        }

        val afterCaptureState = vm.uiState.value.gameState
        val whiteAfterCapture = ChessStrings.listPiecesOnBoard(afterCaptureState, PieceColor.WHITE)
        val blackAfterCapture = ChessStrings.listPiecesOnBoard(afterCaptureState, PieceColor.BLACK)

        assertEquals(16, whiteAfterCapture.size)
        assertEquals(15, blackAfterCapture.size)
        // Captured black pawn on d5 must NOT appear in Black Pieces; white pawn on d5 MUST appear in White Pieces.
        assertFalse(blackAfterCapture.any { (_, square) -> square == sq("d5") })
        assertTrue(whiteAfterCapture.any { (piece, square) -> piece == Piece(PieceColor.WHITE, PieceType.PAWN) && square == sq("d5") })

        // Verify Undo restores the captured black pawn back into Black Pieces.
        vm.onUndo()
        val blackAfterUndo = ChessStrings.listPiecesOnBoard(vm.uiState.value.gameState, PieceColor.BLACK)
        assertEquals(16, blackAfterUndo.size)
        assertTrue(blackAfterUndo.any { (piece, square) -> piece == Piece(PieceColor.BLACK, PieceType.PAWN) && square == sq("d5") })
    }

    @Test
    fun defaultSetupChoicesAreEasyAndLevelOneAndStillSelectable() = runTest(testDispatcher) {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)

        // Default setup choices: Easy for Play vs Computer, Level 1 for Computer vs Computer.
        assertEquals(AiDifficulty.EASY, vm.uiState.value.setupDifficulty)
        assertEquals(1, vm.uiState.value.demoWhiteLevel)
        assertEquals(1, vm.uiState.value.demoBlackLevel)

        // Confirming defaults starts Easy / Level 1 respectively.
        vm.openVsComputerSetup()
        vm.confirmStartVsComputer()
        val vsMode = vm.uiState.value.mode as GameMode.VsComputer
        assertEquals(AiDifficulty.EASY, vsMode.difficulty)

        vm.openDemoSetup()
        vm.confirmStartDemo()
        val demoMode = vm.uiState.value.mode as GameMode.Demo
        assertEquals(1, demoMode.whiteLevel)
        assertEquals(1, demoMode.blackLevel)
        vm.stopDemo()
        advanceUntilIdle()

        // Selecting other options still works normally on both screens.
        vm.openVsComputerSetup()
        vm.selectSetupDifficulty(AiDifficulty.HARD)
        vm.confirmStartVsComputer()
        assertEquals(AiDifficulty.HARD, (vm.uiState.value.mode as GameMode.VsComputer).difficulty)

        vm.openDemoSetup()
        vm.selectSetupWhiteDemoLevel(7)
        vm.selectSetupBlackDemoLevel(4)
        vm.confirmStartDemo()
        val updatedDemo = vm.uiState.value.mode as GameMode.Demo
        assertEquals(7, updatedDemo.whiteLevel)
        assertEquals(4, updatedDemo.blackLevel)
        vm.stopDemo()
        advanceUntilIdle()
    }

    @Test
    fun perEventGameSoundSwitchIsIndependentStopsPreviewAndRestoresSavedChoice() {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)

        // All game sounds start ON by default.
        for (event in SoundEvent.entries) {
            assertTrue("Expected ${event.label} enabled by default", vm.uiState.value.isSoundEnabled(event))
        }

        // Enable background music to ensure per-sound switches never affect background music.
        vm.openBackgroundMusicSettings(currentlyPlaying = false)
        val (track, _) = vm.addBackgroundMusicTrack("content://music/bg.mp3", "Background")
        vm.selectDraftBgMusicTrack(track.id)
        vm.setDraftBgMusicEnabled(true)
        vm.confirmSaveBackgroundMusicSettings()
        assertTrue(vm.uiState.value.bgMusicEnabled)

        // Save Sound 3 for Piece Move.
        vm.openSoundPicker(SoundEvent.PIECE_MOVE)
        vm.selectDraftSound(SoundChoice.BuiltIn(2))
        val saved = vm.confirmSaveSoundChoice()
        assertEquals(SoundEvent.PIECE_MOVE to SoundChoice.BuiltIn(2), saved)

        // Reopen Piece Move, start a preview, make an unsaved draft selection, then turn Piece Move OFF.
        vm.openSoundPicker(SoundEvent.PIECE_MOVE)
        vm.selectDraftSound(SoundChoice.BuiltIn(4))
        val previewOn = vm.toggleSoundPreview(SoundChoice.BuiltIn(4))
        assertTrue(previewOn.shouldPlay)
        assertNotNull(vm.uiState.value.playingSoundPreviewKey)

        vm.setSoundEventEnabled(SoundEvent.PIECE_MOVE, false)
        assertFalse(vm.uiState.value.isSoundEnabled(SoundEvent.PIECE_MOVE))
        assertNull("Turning sound off must stop its active preview", vm.uiState.value.playingSoundPreviewKey)
        assertTrue("Other game sounds remain ON", vm.uiState.value.isSoundEnabled(SoundEvent.PIECE_CAPTURE))
        assertTrue("Background music remains ON", vm.uiState.value.bgMusicEnabled)

        // While OFF, preview, selection, and save are disabled/no-ops.
        val blockedPreview = vm.toggleSoundPreview(SoundChoice.BuiltIn(1))
        assertFalse(blockedPreview.shouldPlay)
        vm.selectDraftSound(SoundChoice.BuiltIn(0))
        assertNull(vm.confirmSaveSoundChoice())
        assertEquals(SoundChoice.BuiltIn(2), vm.uiState.value.soundChoices[SoundEvent.PIECE_MOVE])

        // Turning Piece Move back ON restores the already saved sound choice (Sound 3) and re-enables controls.
        vm.setSoundEventEnabled(SoundEvent.PIECE_MOVE, true)
        assertTrue(vm.uiState.value.isSoundEnabled(SoundEvent.PIECE_MOVE))
        assertEquals(SoundChoice.BuiltIn(2), vm.uiState.value.draftSoundChoice)
        val previewAfterReEnable = vm.toggleSoundPreview(SoundChoice.BuiltIn(2))
        assertTrue(previewAfterReEnable.shouldPlay)
    }

    @Test
    fun spokenPartSwitchesWorkInHindiAndEnglishForAllRequiredCombinations() = runTest(testDispatcher) {
        val languages = listOf(AppLanguage.ENGLISH_US, AppLanguage.HINDI)

        for (lang in languages) {
            val isHi = lang == AppLanguage.HINDI

            // Helper to run 1 live demo move with specific switch states and capture its AudioFeedbackEvent.
            suspend fun runSingleMove(
                moveAndExplOn: Boolean,
                turnOn: Boolean
            ): Pair<ChessViewModel, AudioFeedbackEvent> {
                val vm = ChessViewModel(
                    computeDispatcher = testDispatcher,
                    aiDelayMs = 0L,
                    demoMoveIntervalOverrideMs = 50L,
                    awaitSpeechCompletionInDemo = true
                )
                vm.onLanguageUpdated(lang, activeVoiceName = null, supportsHindi = isHi)
                vm.setMoveExplanationEnabled(true)
                vm.setMoveAndExplanationEnabled(moveAndExplOn)
                vm.setTurnAnnouncementEnabled(turnOn)

                val captured = mutableListOf<AudioFeedbackEvent>()
                val job = launch { vm.audioEvents.collect { captured.add(it) } }
                runCurrent()
                vm.startComputerDemo(whiteLevel = 1, blackLevel = 1, userSide = PieceColor.WHITE)
                advanceTimeBy(60L)
                runCurrent()
                val moveEvent = captured.last { it.cue != SoundCue.Event(SoundEvent.GAME_START) }
                vm.stopDemo()
                advanceUntilIdle()
                job.cancel()
                return vm to moveEvent
            }

            // A. Move and explanation ON, Turn announcement ON -> move + detail (no repetition) + turn
            val (_, bothOn) = runSingleMove(moveAndExplOn = true, turnOn = true)
            assertTrue("Move announcement should be spoken ($lang): ${bothOn.speech}", bothOn.speech.isNotBlank())
            if (isHi) {
                assertTrue("Hindi move announcement should include पर गया/गई: ${bothOn.speech}",
                    bothOn.speech.contains("पर गया") || bothOn.speech.contains("पर गई"))
            } else {
                assertTrue("English move announcement should include moved from: ${bothOn.speech}",
                    bothOn.speech.contains("moved from") || bothOn.speech.contains("castled"))
            }
            val detail = bothOn.followUpSpeech
            assertNotNull("Explanation detail must be spoken when merged switch is on ($lang)", detail)
            assertFalse("Detail must NOT repeat move announcement ($lang): $detail",
                detail!!.contains("moved from") || detail.contains("पर गया") || detail.contains("पर गई"))
            assertFalse("Detail must NOT announce next turn ($lang): $detail",
                detail.contains("to move") || detail.contains("की चाल है"))
            assertEquals(if (isHi) "अब काले की चाल है।" else "Black to move.", bothOn.trailingSpeech)
            assertNotNull("Must wait on last spoken part completion ($lang)", bothOn.completionId)

            // B. Move and explanation ON, Turn announcement OFF -> move + detail, NO turn
            val (_, moveAndExplOnly) = runSingleMove(moveAndExplOn = true, turnOn = false)
            assertTrue(moveAndExplOnly.speech.isNotBlank())
            assertNotNull(moveAndExplOnly.followUpSpeech)
            assertNull("Turn must be omitted when off ($lang)", moveAndExplOnly.trailingSpeech)
            assertNotNull("Must wait on explanation completion ($lang)", moveAndExplOnly.completionId)

            // C. Move and explanation OFF, Turn announcement ON -> skips optional move/detail, speaks turn only
            val (_, turnOnly) = runSingleMove(moveAndExplOn = false, turnOn = true)
            assertEquals("Optional move speech skipped on ordinary opening move ($lang)", "", turnOnly.speech)
            assertNull("Explanation skipped when merged switch is off ($lang)", turnOnly.followUpSpeech)
            assertEquals(
                if (isHi) "अब काले की चाल है।" else "Black to move.",
                turnOnly.trailingSpeech
            )
            assertNotNull("Must wait on turn completion ($lang)", turnOnly.completionId)

            // D. Both switches OFF -> ordinary moves have no speech, completionId == null, uses fast pacing
            val silentVm = ChessViewModel(
                computeDispatcher = testDispatcher,
                aiDelayMs = 0L,
                demoMoveIntervalOverrideMs = 50L,
                awaitSpeechCompletionInDemo = true
            )
            silentVm.onLanguageUpdated(lang, activeVoiceName = null, supportsHindi = isHi)
            silentVm.setMoveExplanationEnabled(true)
            silentVm.setMoveAndExplanationEnabled(false)
            silentVm.setTurnAnnouncementEnabled(false)

            val silentEvents = mutableListOf<AudioFeedbackEvent>()
            val silentJob = launch { silentVm.audioEvents.collect { silentEvents.add(it) } }
            runCurrent()
            silentVm.startComputerDemo(whiteLevel = 1, blackLevel = 1, userSide = PieceColor.WHITE)
            advanceTimeBy(160L)
            runCurrent()
            silentJob.cancel()
            silentVm.stopDemo()
            advanceUntilIdle()

            assertTrue("With both switches off, demo should advance using explanation-off pacing ($lang)",
                silentVm.uiState.value.history.size >= 2)
            val silentMoveEvents = silentEvents.filter { it.cue != SoundCue.Event(SoundEvent.GAME_START) }
            assertTrue("Expected silent move events", silentMoveEvents.isNotEmpty())
            assertTrue("No speech parts or completionId on ordinary moves when both are off ($lang)",
                silentMoveEvents.all {
                    it.speech.isEmpty() && it.followUpSpeech == null && it.trailingSpeech == null && it.completionId == null
                }
            )
        }

        // Verify Hindi move announcement example matches expected format: "... प्यादा ई दो से ई तीन पर गया।"
        val start = ChessEngine.initialState()
        val e2e3 = ChessEngine.legalMovesFrom(start, sq("e2")).first { it.to == sq("e3") }
        val afterE3 = ChessEngine.applyMove(start, e2e3)
        val hiMoveAnn = ChessStrings.formatMoveAnnouncement(e2e3, afterE3, AppLanguage.HINDI, includeTurnSuffix = false)
        assertEquals("सफ़ेद प्यादा ई दो से ई तीन पर गया।", hiMoveAnn)

        // Verify Turn announcement is NOT spoken after checkmate (game over).
        val mateInOne = ChessEngine.fromFen("6k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1")
        val mateMove = ChessEngine.legalMovesFrom(mateInOne, sq("e1")).first { it.to == sq("e8") }
        val afterMate = ChessEngine.applyMove(mateInOne, mateMove)
        assertTrue(afterMate.status is GameStatus.Checkmate)
        val detailAfterMate = ChessMoveExplainer.explainMoveDetail(mateInOne, mateMove, afterMate, AppLanguage.HINDI)
        assertFalse(detailAfterMate.contains("की चाल है"))
    }

    @Test
    fun mainSwitchPreservesSubSwitchesAndPausingDuringSpeechPreventsNextMove() = runTest(testDispatcher) {
        val vm = ChessViewModel(
            computeDispatcher = testDispatcher,
            aiDelayMs = 0L,
            demoMoveIntervalOverrideMs = 50L,
            awaitSpeechCompletionInDemo = true,
            speechCompletionTimeoutMs = 5000L
        )
        // Configure custom sub-switch combination, then toggle main Move explanation OFF and back ON.
        vm.setMoveAndExplanationEnabled(false)
        vm.setTurnAnnouncementEnabled(true)

        vm.setMoveExplanationEnabled(false)
        // Sub-switch values stay saved without resetting!
        assertFalse(vm.uiState.value.moveExplanationEnabled)
        assertFalse(vm.uiState.value.moveAndExplanationEnabled)
        assertTrue(vm.uiState.value.turnAnnouncementEnabled)

        vm.setMoveExplanationEnabled(true)
        assertTrue(vm.uiState.value.moveExplanationEnabled)
        assertFalse(vm.uiState.value.moveAndExplanationEnabled)
        assertTrue(vm.uiState.value.turnAnnouncementEnabled)

        // Pausing during speech must prevent the next move even if speech completion callback fires.
        val events = mutableListOf<AudioFeedbackEvent>()
        val job = launch { vm.audioEvents.collect { events.add(it) } }
        runCurrent()
        vm.startComputerDemo(whiteLevel = 1, blackLevel = 1, userSide = PieceColor.WHITE)
        advanceTimeBy(60L)
        runCurrent()
        assertEquals(1, vm.uiState.value.history.size)
        val move1CompletionId = events.last { it.completionId != null }.completionId!!

        vm.pauseDemo()
        assertTrue(vm.uiState.value.isDemoPaused)
        assertFalse(vm.uiState.value.isDemoRunning)
        vm.onSpeechSequenceCompleted(move1CompletionId)
        advanceTimeBy(10_000L)
        assertEquals("Paused demo must NOT play another turn", 1, vm.uiState.value.history.size)

        // Missing speech callback safety timeout still advances when running.
        vm.resumeDemo()
        advanceTimeBy(60L)
        assertEquals(2, vm.uiState.value.history.size)
        // Do NOT call onSpeechSequenceCompleted; after 5000ms safety timeout, move 3 should play.
        advanceTimeBy(4900L)
        assertEquals(2, vm.uiState.value.history.size)
        advanceTimeBy(200L)
        assertEquals(3, vm.uiState.value.history.size)

        vm.stopDemo()
        advanceUntilIdle()
        job.cancel()
    }

    @Test
    fun pinsAndCastlingAreAnnouncedOnceInHindiAndEnglishAcrossModesAndWhenMergedSwitchOff() = runTest(testDispatcher) {
        fun countOccurrences(text: String, needle: String): Int {
            var count = 0
            var idx = text.indexOf(needle)
            while (idx >= 0) {
                count++
                idx = text.indexOf(needle, idx + needle.length)
            }
            return count
        }

        // 1. Direct pin detection & announcements for both colors (and feminine queen in Hindi),
        //    plus verifying a persistent pin is NOT announced again on later moves.
        // Black played ...d6 so d7 is empty and Bb5 pins Nc6 directly against Ke8.
        val beforeWhitePin = ChessEngine.fromFen("r1bqkbnr/ppp2ppp/2np4/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 0 4")
        val bb5 = ChessEngine.legalMovesFrom(beforeWhitePin, sq("f1")).first { it.to == sq("b5") }
        val afterWhitePin = ChessEngine.applyMove(beforeWhitePin, bb5)
        val whiteNewlyPinned = ChessEngine.findNewlyPinnedPieces(beforeWhitePin, afterWhitePin, bb5)
        assertEquals(1, whiteNewlyPinned.size)
        assertEquals(Piece(PieceColor.BLACK, PieceType.KNIGHT), whiteNewlyPinned.first().piece)
        assertEquals(sq("c6"), whiteNewlyPinned.first().square)

        val enWhitePinAnn = ChessEngine.formatMoveAnnouncement(bb5, afterWhitePin, AppLanguage.ENGLISH_US, includeTurnSuffix = true, newlyPinned = whiteNewlyPinned)
        assertTrue("EN pin announcement must name pinned piece and square: $enWhitePinAnn",
            enWhitePinAnn.contains("Pin! Black knight on c 6 is pinned to the king."))
        assertTrue(enWhitePinAnn.endsWith("Black to move."))
        assertEquals(1, countOccurrences(enWhitePinAnn, "Pin!"))

        val hiWhitePinAnn = ChessEngine.formatMoveAnnouncement(bb5, afterWhitePin, AppLanguage.HINDI, includeTurnSuffix = true, newlyPinned = whiteNewlyPinned)
        assertTrue("HI pin announcement must name pinned piece and square: $hiWhitePinAnn",
            hiWhitePinAnn.contains("पिन! काला घोड़ा सी छह पर राजा के सामने पिन हो गया है।"))
        assertTrue(hiWhitePinAnn.endsWith("अब काले की चाल है।"))
        assertEquals(1, countOccurrences(hiWhitePinAnn, "पिन!"))

        // Later move while the pin on c6 stays in place (a7 -> a6): MUST NOT announce the same pin again!
        val a6Move = ChessEngine.legalMovesFrom(afterWhitePin, sq("a7")).first { it.to == sq("a6") }
        val afterA6 = ChessEngine.applyMove(afterWhitePin, a6Move)
        val repeatedPinned = ChessEngine.findNewlyPinnedPieces(afterWhitePin, afterA6, a6Move)
        assertTrue("Existing pin still in place must NOT be reported again", repeatedPinned.isEmpty())
        val enAfterA6 = ChessEngine.formatMoveAnnouncement(a6Move, afterA6, AppLanguage.ENGLISH_US, newlyPinned = repeatedPinned)
        val hiAfterA6 = ChessEngine.formatMoveAnnouncement(a6Move, afterA6, AppLanguage.HINDI, newlyPinned = repeatedPinned)
        assertFalse(enAfterA6.contains("Pin!"))
        assertFalse(hiAfterA6.contains("पिन!"))

        // Black pinning a White piece (Bb4 pinning White knight on c3 to king on e1 with d2 empty).
        val beforeBlackPin = ChessEngine.fromFen("rnbqkbnr/pppp1ppp/8/4p3/4P3/2NP4/PPP2PPP/R1BQKBNR b KQkq - 0 3")
        val bb4 = ChessEngine.legalMovesFrom(beforeBlackPin, sq("f8")).first { it.to == sq("b4") }
        val afterBlackPin = ChessEngine.applyMove(beforeBlackPin, bb4)
        val blackNewlyPinned = ChessEngine.findNewlyPinnedPieces(beforeBlackPin, afterBlackPin, bb4)
        assertEquals(listOf(PinnedPieceInfo(Piece(PieceColor.WHITE, PieceType.KNIGHT), sq("c3"))), blackNewlyPinned)
        assertTrue(ChessStrings.formatPinAnnouncement(blackNewlyPinned, AppLanguage.ENGLISH_US)
            .contains("Pin! White knight on c 3 is pinned to the king."))
        assertTrue(ChessStrings.formatPinAnnouncement(blackNewlyPinned, AppLanguage.HINDI)
            .contains("पिन! सफ़ेद घोड़ा सी तीन पर राजा के सामने पिन हो गया है।"))

        // Feminine Hindi piece (Black queen pinned on d7) uses feminine verb "हो गई है".
        val beforeQueenPin = ChessEngine.fromFen("3k4/3q4/8/8/8/8/8/R3K3 w - - 0 1")
        val rd1 = ChessEngine.legalMovesFrom(beforeQueenPin, sq("a1")).first { it.to == sq("d1") }
        val afterQueenPin = ChessEngine.applyMove(beforeQueenPin, rd1)
        val queenPinned = ChessEngine.findNewlyPinnedPieces(beforeQueenPin, afterQueenPin, rd1)
        assertEquals("पिन! काली रानी डी सात पर राजा के सामने पिन हो गई है।",
            ChessStrings.formatPinAnnouncement(queenPinned, AppLanguage.HINDI))

        // 2. Kingside & queenside castling for both colors in English & Hindi — spoken ONCE whether optional speech is ON or OFF.
        val castleStateWhite = ChessEngine.fromFen("r3k2r/pppppppp/8/8/8/8/PPPPPPPP/R3K2R w KQkq - 0 1")
        val whiteOO = ChessEngine.legalMovesFrom(castleStateWhite, sq("e1")).first { it.isCastleKingSide }
        val whiteOOO = ChessEngine.legalMovesFrom(castleStateWhite, sq("e1")).first { it.isCastleQueenSide }
        val castleStateBlack = ChessEngine.fromFen("r3k2r/pppppppp/8/8/8/8/PPPPPPPP/R3K2R b KQkq - 0 1")
        val blackOO = ChessEngine.legalMovesFrom(castleStateBlack, sq("e8")).first { it.isCastleKingSide }
        val blackOOO = ChessEngine.legalMovesFrom(castleStateBlack, sq("e8")).first { it.isCastleQueenSide }

        for (lang in listOf(AppLanguage.ENGLISH_US, AppLanguage.HINDI)) {
            val isHi = lang == AppLanguage.HINDI
            val castleWord = if (isHi) "कैसलिंग" else "castled"

            // Move & explanation ON (uses existing move announcement; must speak castling exactly ONCE)
            val wOOOn = ChessEngine.formatMoveAnnouncement(whiteOO, ChessEngine.applyMove(castleStateWhite, whiteOO), lang, includeTurnSuffix = false)
            val wOOOOn = ChessEngine.formatMoveAnnouncement(whiteOOO, ChessEngine.applyMove(castleStateWhite, whiteOOO), lang, includeTurnSuffix = false)
            val bOOOn = ChessEngine.formatMoveAnnouncement(blackOO, ChessEngine.applyMove(castleStateBlack, blackOO), lang, includeTurnSuffix = false)
            val bOOOOn = ChessEngine.formatMoveAnnouncement(blackOOO, ChessEngine.applyMove(castleStateBlack, blackOOO), lang, includeTurnSuffix = false)
            assertEquals(1, countOccurrences(wOOOn, castleWord))
            assertEquals(1, countOccurrences(wOOOOn, castleWord))
            assertEquals(1, countOccurrences(bOOOn, castleWord))
            assertEquals(1, countOccurrences(bOOOOn, castleWord))

            // Move & explanation OFF (mandatory event announcement; STILL speaks castling ONCE with color + side)
            val wOOOff = ChessStrings.formatMandatoryEventAnnouncement(whiteOO, ChessEngine.applyMove(castleStateWhite, whiteOO), emptyList(), lang)
            val wOOOOff = ChessStrings.formatMandatoryEventAnnouncement(whiteOOO, ChessEngine.applyMove(castleStateWhite, whiteOOO), emptyList(), lang)
            val bOOOff = ChessStrings.formatMandatoryEventAnnouncement(blackOO, ChessEngine.applyMove(castleStateBlack, blackOO), emptyList(), lang)
            val bOOOOff = ChessStrings.formatMandatoryEventAnnouncement(blackOOO, ChessEngine.applyMove(castleStateBlack, blackOOO), emptyList(), lang)

            if (isHi) {
                assertEquals("सफ़ेद ने राजा की तरफ़ कैसलिंग की।", wOOOff)
                assertEquals("सफ़ेद ने रानी की तरफ़ कैसलिंग की।", wOOOOff)
                assertEquals("काले ने राजा की तरफ़ कैसलिंग की।", bOOOff)
                assertEquals("काले ने रानी की तरफ़ कैसलिंग की।", bOOOOff)
            } else {
                assertEquals("White castled kingside.", wOOOff)
                assertEquals("White castled queenside.", wOOOOff)
                assertEquals("Black castled kingside.", bOOOff)
                assertEquals("Black castled queenside.", bOOOOff)
            }
            assertEquals(1, countOccurrences(wOOOff, castleWord))
            assertEquals(1, countOccurrences(bOOOOff, castleWord))

            // Newly created pin when merged switch is OFF -> still audible!
            val pinOff = ChessStrings.formatMandatoryEventAnnouncement(bb5, afterWhitePin, whiteNewlyPinned, lang)
            assertTrue("Pin must remain audible when merged switch is off ($lang): $pinOff",
                pinOff.contains(if (isHi) "पिन! काला घोड़ा सी छह पर राजा के सामने पिन हो गया है।" else "Pin! Black knight on c 6 is pinned to the king."))

            // Check & Checkmate remain audible and unchanged when merged switch is OFF!
            val checkBefore = ChessEngine.fromFen("4k3/8/8/8/8/8/8/4K2R w - - 0 1")
            val checkMove = ChessEngine.legalMovesFrom(checkBefore, sq("h1")).first { it.to == sq("h8") }
            val checkOff = ChessStrings.formatMandatoryEventAnnouncement(checkMove, ChessEngine.applyMove(checkBefore, checkMove), emptyList(), lang)
            assertEquals(if (isHi) "शह!" else "Check!", checkOff)

            val mateBefore = ChessEngine.fromFen("6k1/5ppp/8/8/8/8/5PPP/4R1K1 w - - 0 1")
            val mateMove = ChessEngine.legalMovesFrom(mateBefore, sq("e1")).first { it.to == sq("e8") }
            val mateOff = ChessStrings.formatMandatoryEventAnnouncement(mateMove, ChessEngine.applyMove(mateBefore, mateMove), emptyList(), lang)
            assertEquals(if (isHi) "शह और मात! सफ़ेद जीता।" else "Checkmate! White won.", mateOff)
        }

        // 3. End-to-end Two Players mode: Ruy Lopez pin (1. e4 e5 2. Nf3 Nc6 3. Bb5 a6)
        //    announces pin on move 3 and does NOT repeat it on move 3...a6.
        for (lang in listOf(AppLanguage.ENGLISH_US, AppLanguage.HINDI)) {
            val isHi = lang == AppLanguage.HINDI
            val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L)
            vm.onLanguageUpdated(lang, activeVoiceName = null, supportsHindi = isHi)
            val events = mutableListOf<AudioFeedbackEvent>()
            val job = launch { vm.audioEvents.collect { events.add(it) } }
            runCurrent()

            vm.startTwoPlayerGame()
            runCurrent()

            fun play(from: String, to: String): AudioFeedbackEvent {
                vm.onSquareTapped(sq(from))
                vm.onSquareTapped(sq(to))
                runCurrent()
                return events.last()
            }

            play("e2", "e4")
            play("e7", "e5")
            play("g1", "f3")
            play("d7", "d6")
            play("b1", "c3")
            play("b8", "c6")
            val pinEvent = play("f1", "b5")
            assertEquals(SoundCue.Event(SoundEvent.PIN), pinEvent.cue)
            assertTrue("Two Players must announce newly created pin ($lang): ${pinEvent.speech}",
                pinEvent.speech.contains(if (isHi) "पिन! काला घोड़ा सी छह पर राजा के सामने पिन हो गया है।" else "Pin! Black knight on c 6 is pinned to the king."))

            val nextEvent = play("a7", "a6")
            assertFalse("Two Players must NOT repeat existing pin on later move ($lang): ${nextEvent.speech}",
                nextEvent.speech.contains(if (isHi) "पिन!" else "Pin!"))
            job.cancel()
        }

        // 4. End-to-end Computer vs Computer (Demo) with Move and explanation OFF:
        //    paused manual castling and pin moves MUST still announce castling/pin once and preserve sound effects.
        for (lang in listOf(AppLanguage.ENGLISH_US, AppLanguage.HINDI)) {
            val isHi = lang == AppLanguage.HINDI
            val vm = ChessViewModel(
                computeDispatcher = testDispatcher,
                aiDelayMs = 0L,
                demoMoveIntervalOverrideMs = 50L,
                awaitSpeechCompletionInDemo = true
            )
            vm.onLanguageUpdated(lang, activeVoiceName = null, supportsHindi = isHi)
            vm.setMoveExplanationEnabled(true)
            vm.setMoveAndExplanationEnabled(false)
            vm.setTurnAnnouncementEnabled(false)

            val events = mutableListOf<AudioFeedbackEvent>()
            val job = launch { vm.audioEvents.collect { events.add(it) } }
            runCurrent()

            // Start demo, pause immediately, and play manual opening leading to White kingside castling.
            vm.startComputerDemo(whiteLevel = 1, blackLevel = 1, userSide = PieceColor.WHITE)
            vm.pauseDemo()
            runCurrent()

            // Build a quick sequence via Two Players -> no, test directly in Demo mode by playing e2e4, e7e5, Nf3, Nc6, Bc4, Bc5, O-O.
            fun playDemoManual(from: String, to: String): AudioFeedbackEvent {
                vm.onSquareTapped(sq(from))
                vm.onSquareTapped(sq(to))
                runCurrent()
                return events.last()
            }

            playDemoManual("e2", "e4")
            playDemoManual("e7", "e5")
            playDemoManual("g1", "f3")
            playDemoManual("d7", "d6")
            playDemoManual("b1", "c3")
            playDemoManual("b8", "c6")
            val pinDemoEvent = playDemoManual("f1", "b5")
            assertEquals(SoundCue.Event(SoundEvent.PIN), pinDemoEvent.cue)
            assertEquals(
                if (isHi) "पिन! काला घोड़ा सी छह पर राजा के सामने पिन हो गया है।" else "Pin! Black knight on c 6 is pinned to the king.",
                pinDemoEvent.speech
            )
            assertNull("Optional explanation must stay skipped when merged switch is off", pinDemoEvent.followUpSpeech)
            assertNull("Turn announcement stays off", pinDemoEvent.trailingSpeech)
            assertNotNull("Must wait for mandatory pin announcement completion", pinDemoEvent.completionId)

            // Black plays a7-a6 while c6 is still pinned -> no speech and no repeated pin!
            val stillPinnedEvent = playDemoManual("a7", "a6")
            assertEquals("", stillPinnedEvent.speech)
            assertNull(stillPinnedEvent.completionId)

            // Now White castles kingside (e1 -> g1): castling is spoken ONCE even with merged switch OFF!
            val castleDemoEvent = playDemoManual("e1", "g1")
            assertEquals(SoundCue.Event(SoundEvent.CASTLING), castleDemoEvent.cue)
            assertEquals(
                if (isHi) "सफ़ेद ने राजा की तरफ़ कैसलिंग की।" else "White castled kingside.",
                castleDemoEvent.speech
            )
            assertNull(castleDemoEvent.followUpSpeech)
            assertNotNull("Must wait for mandatory castling announcement completion", castleDemoEvent.completionId)

            vm.stopDemo()
            advanceUntilIdle()
            job.cancel()
        }

        // 5. Puzzles mode: a winning castling checkmate puzzle announces castling once and preserves checkmate.
        val castleMatePuzzle = ChessPuzzle(
            id = 999,
            title = "Castling Mate Test",
            mateIn = 1,
            fen = "4rkr1/4p1pp/4P3/8/8/8/8/4K2R w K - 0 1",
            keyFrom = "e1",
            keyTo = "g1"
        )
        val puzVm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L)
        val puzEvents = mutableListOf<AudioFeedbackEvent>()
        val puzJob = launch { puzVm.audioEvents.collect { puzEvents.add(it) } }
        runCurrent()
        puzVm.startRandomPuzzleSession(customSession = listOf(castleMatePuzzle))
        runCurrent()
        puzVm.onSquareTapped(sq("e1"))
        puzVm.onSquareTapped(sq("g1"))
        runCurrent()
        val puzSpeech = puzEvents.last().speech
        assertTrue("Puzzle castling checkmate must announce castling and checkmate: $puzSpeech",
            puzSpeech.contains("White castled kingside") && puzSpeech.contains("Checkmate!"))
        assertEquals(1, countOccurrences(puzSpeech, "castled"))
        puzJob.cancel()
    }

    @Test
    fun speechRateNormalizesFormatsAndStaysSavedAcrossLanguageEngineAndVoiceChanges() {
        assertEquals(0.5f, SpeechRateConfig.normalize(0.2f), 0.0001f)
        assertEquals(2.0f, SpeechRateConfig.normalize(3.5f), 0.0001f)
        assertEquals(1.0f, SpeechRateConfig.normalize(Float.NaN), 0.0001f)
        assertEquals(1.4f, SpeechRateConfig.normalize(1.42f), 0.0001f)
        assertEquals("1.0, normal speed", SpeechRateConfig.formatStateDescription(1.0f))
        assertEquals("0.5", SpeechRateConfig.formatStateDescription(0.5f))
        assertEquals("1.4", SpeechRateConfig.formatStateDescription(1.4f))
        assertEquals("2.0", SpeechRateConfig.formatStateDescription(2.0f))

        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)
        assertEquals(1.0f, vm.uiState.value.speechRate, 0.0001f)

        val savedRate = vm.setSpeechRate(1.5f)
        assertEquals(1.5f, savedRate, 0.0001f)
        assertEquals(1.5f, vm.uiState.value.speechRate, 0.0001f)

        // Changing language, engine, and voice keeps the saved speech rate intact.
        vm.onLanguageUpdated(AppLanguage.HINDI, activeVoiceName = "hi-in-1", supportsHindi = true, activeEnginePackage = "pkg.google")
        vm.onVoiceUpdated("hi-in-2", supportsHindi = true)
        vm.updateTtsState(
            engines = listOf(TtsEngineOption("pkg.google", "Google")),
            activeEnginePackage = "pkg.google",
            voices = listOf(TtsVoiceOption("en-us-1", "US 1", "en-US", false)),
            activeVoiceName = "en-us-1",
            supportsHindi = false
        )
        assertEquals(1.5f, vm.uiState.value.speechRate, 0.0001f)
    }

    @Test
    fun leavingGameWithBackAndReEnteringRestartsBgMusicWithoutRestartingOnCancelOrPuzzleSwitch() = runTest(testDispatcher) {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)
        val events = mutableListOf<AudioFeedbackEvent>()
        val job = launch { vm.audioEvents.collect { events.add(it) } }
        runCurrent()

        // Configure saved background music ON at custom volume 7.
        vm.openBackgroundMusicSettings(currentlyPlaying = false)
        val (track, _) = vm.addBackgroundMusicTrack("content://music/theme.mp3", "Theme")
        vm.selectDraftBgMusicTrack(track.id)
        vm.setDraftBgMusicVolume(7)
        vm.setDraftBgMusicEnabled(true)
        vm.confirmSaveBackgroundMusicSettings()
        runCurrent()
        assertEquals(7, vm.uiState.value.bgMusicVolume)
        assertTrue(vm.uiState.value.bgMusicEnabled)

        // Enter a game -> restarts music from 0:00.
        vm.startTwoPlayerGame()
        runCurrent()
        assertTrue(events.last().restartBackgroundMusic)
        assertEquals(7, vm.uiState.value.bgMusicVolume)

        // Open leave-game dialog and cancel -> must NOT restart music!
        val countBeforeCancel = events.size
        vm.requestLeaveGame()
        vm.cancelLeaveGame()
        runCurrent()
        assertTrue(events.drop(countBeforeCancel).none { it.restartBackgroundMusic })

        // Leave game with Back (confirm) and enter a game again -> restarts music from 0:00, volume unchanged.
        vm.requestLeaveGame()
        vm.confirmLeaveGame()
        runCurrent()
        assertEquals(AppScreen.Start, vm.uiState.value.screen)
        vm.openVsComputerSetup()
        vm.confirmStartVsComputer()
        runCurrent()
        assertTrue("Re-entering a game after leaving must restart background music", events.last().restartBackgroundMusic)
        assertEquals(7, vm.uiState.value.bgMusicVolume)

        // Pausing and resuming Computer vs Computer must NOT restart music.
        vm.requestLeaveGame()
        vm.confirmLeaveGame()
        runCurrent()
        vm.startComputerDemo(whiteLevel = 1, blackLevel = 1, userSide = PieceColor.WHITE)
        runCurrent()
        assertTrue(events.last().restartBackgroundMusic)
        val countBeforePauseResume = events.size
        vm.pauseDemo()
        vm.resumeDemo()
        runCurrent()
        assertTrue("Resuming same game must NOT restart music", events.drop(countBeforePauseResume).none { it.restartBackgroundMusic })
        vm.stopDemo()
        advanceUntilIdle()

        // Starting a puzzle session restarts music once, but moving between puzzles does NOT restart it.
        val mateInOneSession = ChessPuzzleRepository.puzzles.filter { it.mateIn == 1 }.take(3)
        vm.startRandomPuzzleSession(customSession = mateInOneSession)
        runCurrent()
        assertTrue(events.last().restartBackgroundMusic)
        val puzzle = vm.uiState.value.currentPuzzle
        // Solve puzzle 1 so Next puzzle is enabled.
        vm.onSquareTapped(sq(puzzle.keyFrom))
        vm.onSquareTapped(sq(puzzle.keyTo))
        advanceUntilIdle()
        assertTrue("Puzzle 1 should be solved", vm.uiState.value.canGoNextPuzzle)
        val countBeforePuzzleSwitch = events.size
        vm.nextPuzzle()
        runCurrent()
        assertEquals(1, vm.uiState.value.puzzleIndex)
        vm.previousPuzzle()
        runCurrent()
        assertEquals(0, vm.uiState.value.puzzleIndex)
        assertTrue(
            "Moving between puzzles in same session must NOT restart music",
            events.drop(countBeforePuzzleSwitch).none { it.restartBackgroundMusic }
        )

        job.cancel()
    }

    @Test
    fun announcePiecesReadsOnlySideToMoveRegardlessOfPlayerColorInEnglishAndHindi() = runTest(testDispatcher) {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 500L, demoMoveIntervalOverrideMs = 500L)
        val events = mutableListOf<AudioFeedbackEvent>()
        val job = launch { vm.audioEvents.collect { events.add(it) } }

        // 1. Two Players (English): White to move -> reads White pieces only. After 1. e4 -> Black to move -> reads Black pieces only.
        vm.onLanguageUpdated(AppLanguage.ENGLISH_US, activeVoiceName = null, supportsHindi = true)
        vm.startTwoPlayerGame()
        advanceUntilIdle()

        vm.onReadMyPieces()
        runCurrent()
        val whiteSpeechEn = events.last().speech
        assertTrue("White turn must announce White pieces: $whiteSpeechEn", whiteSpeechEn.startsWith("White pieces."))
        assertTrue("Must include King on e 1: $whiteSpeechEn", whiteSpeechEn.contains("King on e 1"))
        assertFalse("Must NOT announce Black pieces on White turn: $whiteSpeechEn", whiteSpeechEn.contains("Black pieces."))

        vm.onSquareTapped(sq("e2"))
        vm.onSquareTapped(sq("e4"))
        runCurrent()
        assertEquals(PieceColor.BLACK, vm.uiState.value.gameState.turn)

        vm.onReadMyPieces()
        runCurrent()
        val blackSpeechEn = events.last().speech
        assertTrue("Black turn must announce Black pieces: $blackSpeechEn", blackSpeechEn.startsWith("Black pieces."))
        assertTrue("Must include King on e 8: $blackSpeechEn", blackSpeechEn.contains("King on e 8"))
        assertFalse("Must NOT announce White pieces on Black turn: $blackSpeechEn", blackSpeechEn.contains("White pieces."))

        // 2. Play vs Computer when player chose BLACK, before White computer moves (White's turn on board!):
        //    Must announce WHITE's pieces (side to move), NOT player's chosen Black color.
        vm.startVsComputerGame(humanColor = PieceColor.BLACK, difficulty = AiDifficulty.EASY)
        assertEquals(PieceColor.WHITE, vm.uiState.value.gameState.turn)
        vm.onReadMyPieces()
        runCurrent()
        val vsCompWhiteTurn = events.last().speech
        assertTrue("Must use board turn (White), not chosen humanColor (Black): $vsCompWhiteTurn", vsCompWhiteTurn.startsWith("White pieces."))

        // Let computer play its first White move -> now it is Black's turn -> announces Black pieces in Hindi.
        advanceUntilIdle()
        assertEquals(PieceColor.BLACK, vm.uiState.value.gameState.turn)
        vm.onLanguageUpdated(AppLanguage.HINDI, activeVoiceName = null, supportsHindi = true)
        vm.onReadMyPieces()
        runCurrent()
        val blackSpeechHi = events.last().speech
        assertTrue("Hindi Black turn must announce Black pieces: $blackSpeechHi", blackSpeechHi.startsWith("काले मोहरे।"))
        assertFalse("Hindi Black turn must NOT announce White pieces: $blackSpeechHi", blackSpeechHi.contains("सफ़ेद मोहरे"))

        // 3. Computer vs Computer when user chose WHITE, paused on Black's turn -> announces Black's pieces.
        vm.startComputerDemo(whiteLevel = 5, blackLevel = 5, userSide = PieceColor.WHITE)
        vm.pauseDemo()
        runCurrent()
        assertEquals(PieceColor.WHITE, vm.uiState.value.gameState.turn)
        vm.onReadMyPieces()
        runCurrent()
        assertTrue(events.last().speech.startsWith("सफ़ेद मोहरे।"))

        vm.stopDemo()
        job.cancel()
    }

    @Test
    fun showSuggestionIncludesLegalCastlingOptionsInEnglishAndHindiWithoutDuplication() {
        // Position where BOTH kingside and queenside castling are legal for White.
        val bothCastleState = ChessEngine.fromFen("4k3/8/8/8/8/8/4P3/R3K2R w KQ - 0 1")
        val allMoves = ChessEngine.allLegalMoves(bothCastleState)
        assertTrue(allMoves.any { it.isCastleKingSide })
        assertTrue(allMoves.any { it.isCastleQueenSide })

        val quietMove = allMoves.first { it.from == sq("e2") && it.to == sq("e4") }
        val castleKingMove = allMoves.first { it.isCastleKingSide }
        val castleQueenMove = allMoves.first { it.isCastleQueenSide }

        // 1. Both legal & suggestion is non-castling -> announces both options in EN and HI.
        val bothEn = ChessStrings.liveGameHint(
            move = quietMove,
            nextState = ChessEngine.applyMove(bothCastleState, quietMove),
            reason = "This will control the center of the board.",
            lang = AppLanguage.ENGLISH_US,
            canCastleKingside = true,
            canCastleQueenside = true
        )
        assertTrue("EN both castling: $bothEn", bothEn.endsWith("You can also castle kingside or queenside."))

        val bothHi = ChessStrings.liveGameHint(
            move = quietMove,
            nextState = ChessEngine.applyMove(bothCastleState, quietMove),
            reason = "क्योंकि इससे बोर्ड के बीच पर नियंत्रण बन जाएगा।",
            lang = AppLanguage.HINDI,
            canCastleKingside = true,
            canCastleQueenside = true
        )
        assertTrue("HI both castling: $bothHi", bothHi.endsWith("आप राजा या रानी की तरफ़ कैसलिंग भी कर सकते हैं।"))

        // 2. Kingside only legal & suggestion is non-castling.
        val kingOnlyEn = ChessStrings.liveGameHint(
            move = quietMove,
            nextState = ChessEngine.applyMove(bothCastleState, quietMove),
            reason = "This will control the center of the board.",
            lang = AppLanguage.ENGLISH_UK,
            canCastleKingside = true,
            canCastleQueenside = false
        )
        assertTrue("EN kingside only: $kingOnlyEn", kingOnlyEn.endsWith("You can also castle kingside."))

        val kingOnlyHi = ChessStrings.liveGameHint(
            move = quietMove,
            nextState = ChessEngine.applyMove(bothCastleState, quietMove),
            reason = "क्योंकि इससे बोर्ड के बीच पर नियंत्रण बन जाएगा।",
            lang = AppLanguage.HINDI,
            canCastleKingside = true,
            canCastleQueenside = false
        )
        assertTrue("HI kingside only: $kingOnlyHi", kingOnlyHi.endsWith("आप राजा की तरफ़ कैसलिंग भी कर सकते हैं।"))

        // 3. Queenside only legal & suggestion is non-castling.
        val queenOnlyEn = ChessStrings.liveGameHint(
            move = quietMove,
            nextState = ChessEngine.applyMove(bothCastleState, quietMove),
            reason = "This will control the center of the board.",
            lang = AppLanguage.ENGLISH_INDIA,
            canCastleKingside = false,
            canCastleQueenside = true
        )
        assertTrue("EN queenside only: $queenOnlyEn", queenOnlyEn.endsWith("You can also castle queenside."))

        val queenOnlyHi = ChessStrings.liveGameHint(
            move = quietMove,
            nextState = ChessEngine.applyMove(bothCastleState, quietMove),
            reason = "क्योंकि इससे बोर्ड के बीच पर नियंत्रण बन जाएगा।",
            lang = AppLanguage.HINDI,
            canCastleKingside = false,
            canCastleQueenside = true
        )
        assertTrue("HI queenside only: $queenOnlyHi", queenOnlyHi.endsWith("आप रानी की तरफ़ कैसलिंग भी कर सकते हैं।"))

        // 4. Suggested move ALREADY is kingside castling when only kingside is legal -> NO extra castling text.
        val alreadyKingEn = ChessStrings.liveGameHint(
            move = castleKingMove,
            nextState = ChessEngine.applyMove(bothCastleState, castleKingMove),
            reason = "This will keep the king safe.",
            lang = AppLanguage.ENGLISH_US,
            canCastleKingside = true,
            canCastleQueenside = false
        )
        assertFalse("Must not duplicate kingside castling: $alreadyKingEn", alreadyKingEn.contains("You can also castle"))

        val alreadyKingHi = ChessStrings.liveGameHint(
            move = castleKingMove,
            nextState = ChessEngine.applyMove(bothCastleState, castleKingMove),
            reason = "क्योंकि इससे राजा सुरक्षित हो जाएगा।",
            lang = AppLanguage.HINDI,
            canCastleKingside = true,
            canCastleQueenside = false
        )
        assertFalse("Must not duplicate Hindi kingside castling: $alreadyKingHi", alreadyKingHi.contains("कैसलिंग भी कर सकते हैं"))

        // 5. Suggested move is kingside castling while queenside is ALSO legal -> only mention queenside as extra option.
        val kingPlusQueenEn = ChessStrings.liveGameHint(
            move = castleKingMove,
            nextState = ChessEngine.applyMove(bothCastleState, castleKingMove),
            reason = "This will keep the king safe.",
            lang = AppLanguage.ENGLISH_US,
            canCastleKingside = true,
            canCastleQueenside = true
        )
        assertTrue("Must mention remaining queenside option: $kingPlusQueenEn", kingPlusQueenEn.endsWith("You can also castle queenside."))

        // 6. Suggested move already is queenside castling when only queenside is legal -> NO extra text.
        val alreadyQueenHi = ChessStrings.liveGameHint(
            move = castleQueenMove,
            nextState = ChessEngine.applyMove(bothCastleState, castleQueenMove),
            reason = "क्योंकि इससे राजा सुरक्षित हो जाएगा।",
            lang = AppLanguage.HINDI,
            canCastleKingside = false,
            canCastleQueenside = true
        )
        assertFalse("Must not duplicate Hindi queenside castling: $alreadyQueenHi", alreadyQueenHi.contains("कैसलिंग भी कर सकते हैं"))

        // 7. No castling legal -> no castling suffix at all.
        val noneEn = ChessStrings.liveGameHint(
            move = quietMove,
            nextState = ChessEngine.applyMove(bothCastleState, quietMove),
            reason = "This will control the center of the board.",
            lang = AppLanguage.ENGLISH_US,
            canCastleKingside = false,
            canCastleQueenside = false
        )
        assertFalse("Must not mention castling when illegal: $noneEn", noneEn.contains("castle", ignoreCase = true))
    }

    @Test
    fun computerVsComputerDemoAiSpotsPoisonedPawnsDefendsThreatsAndHigherLevelsOutperformLowerLevels() {
        // 1. Poisoned pawn tactical test:
        //    Black's d4 pawn is undefended, but 1. Qxd4 walks into 1... Nc2+ forking Ke1, Qd4, and Ra1 (losing the Queen!).
        //    High demo levels (9-10) must spot the fork and avoid grabbing d4; low levels (1-2) grab the poisoned pawn far more often.
        val poisonedPawnPos = ChessEngine.fromFen("4k3/5ppp/8/8/1n1p4/8/P4PPP/R2QK3 w - - 0 1")
        val trials = 16
        var lowFallsForTrap = 0
        var highFallsForTrap = 0
        for (i in 0 until trials) {
            val lowMove = ChessAi.chooseMoveForDemoLevel(poisonedPawnPos, level = 1, random = Random(100 + i))!!
            val highMove = ChessAi.chooseMoveForDemoLevel(poisonedPawnPos, level = 10, random = Random(200 + i))!!
            assertTrue(lowMove in ChessEngine.allLegalMoves(poisonedPawnPos))
            assertTrue(highMove in ChessEngine.allLegalMoves(poisonedPawnPos))
            if (lowMove.from == sq("d1") && lowMove.to == sq("d4")) lowFallsForTrap++
            if (highMove.from == sq("d1") && highMove.to == sq("d4")) highFallsForTrap++
        }
        assertEquals("Level 10 must NEVER walk into the poisoned-pawn royal fork", 0, highFallsForTrap)
        assertTrue(
            "Level 1 ($lowFallsForTrap/$trials) should fall for the poisoned pawn more often than Level 10 ($highFallsForTrap/$trials)",
            lowFallsForTrap > highFallsForTrap
        )

        // 2. Defense of a threatened hanging rook: Level 9-10 rescues or defends the attacked rook reliably.
        val hangingRookPos = ChessEngine.fromFen("4k3/5ppp/8/8/1b6/8/5PPP/4R1K1 w - - 0 1")
        var highSavesRook = 0
        for (i in 0 until 8) {
            val move = ChessAi.chooseMoveForDemoLevel(hangingRookPos, level = 9, random = Random(300 + i))!!
            val after = ChessEngine.applyMove(hangingRookPos, move)
            val rookSquare = (0..63).map { Square(it / 8, it % 8) }
                .firstOrNull { after.pieceAt(it) == Piece(PieceColor.WHITE, PieceType.ROOK) }
            val rookSafe = rookSquare != null && !ChessEngine.isSquareAttacked(after.board, rookSquare, PieceColor.BLACK)
            val bishopCaptured = move.capturedPiece?.type == PieceType.BISHOP
            if (rookSafe || bishopCaptured) highSavesRook++
        }
        assertTrue("Level 9 must defend/rescue the hanging rook reliably ($highSavesRook/8)", highSavesRook >= 7)

        // 3. Multi-game Head-to-Head comparison (Level 9 vs Level 2) with bounded per-move time:
        //    Every move must be legal, no move stalls, and Level 9 decisively outscores Level 2.
        var level9AdvantageGames = 0
        val games = 4
        val maxPliesPerGame = 40
        for (g in 0 until games) {
            ChessAi.resetOpeningHistory()
            var state = ChessEngine.initialState()
            val historyCounts = mutableMapOf<String, Int>()
            val level9Color = if (g % 2 == 0) PieceColor.WHITE else PieceColor.BLACK
            val rng = Random(7000 + g)

            for (ply in 0 until maxPliesPerGame) {
                if (state.status.isGameOver) break
                val level = if (state.turn == level9Color) 9 else 2
                val startNs = System.nanoTime()
                val move = ChessAi.chooseMoveForDemoLevel(state, level = level, recentPositionKeys = historyCounts, random = rng)
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                assertNotNull("AI must always return a legal move on non-terminal board", move)
                assertTrue("Move must be strictly legal", move in ChessEngine.allLegalMoves(state))
                assertTrue("Per-move search must stay bounded (was ${elapsedMs}ms at level $level)", elapsedMs < 2_000L)
                state = ChessEngine.applyMove(state, move!!)
                val key = state.positionKey()
                historyCounts[key] = (historyCounts[key] ?: 0) + 1
            }

            val finalScore = when (val st = state.status) {
                is GameStatus.Checkmate -> if (st.winner == level9Color) 10_000 else -10_000
                else -> {
                    var whiteMat = 0
                    var blackMat = 0
                    for (p in state.board) {
                        if (p == null || p.type == PieceType.KING) continue
                        val v = when (p.type) {
                            PieceType.PAWN -> 100
                            PieceType.KNIGHT -> 320
                            PieceType.BISHOP -> 330
                            PieceType.ROOK -> 500
                            PieceType.QUEEN -> 900
                            PieceType.KING -> 0
                        }
                        if (p.color == PieceColor.WHITE) whiteMat += v else blackMat += v
                    }
                    if (level9Color == PieceColor.WHITE) whiteMat - blackMat else blackMat - whiteMat
                }
            }
            if (finalScore >= 0) level9AdvantageGames++
        }
        assertTrue(
            "Level 9 should finish equal or ahead against Level 2 in at least 3 of $games games (got $level9AdvantageGames)",
            level9AdvantageGames >= 3
        )
    }

    @Test
    fun backgroundMusicAudioDuckingUsesDraftSaveAndBackCancelFlow() {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 10L)

        // Default is ON (true).
        assertTrue(vm.uiState.value.bgMusicDuckingEnabled)
        assertTrue(vm.uiState.value.draftBgMusicDuckingEnabled)

        // Open Background music settings, toggle draft OFF, then press Back -> discarded, saved stays ON.
        vm.openBackgroundMusicSettings()
        vm.setDraftBgMusicDuckingEnabled(false)
        assertFalse(vm.uiState.value.draftBgMusicDuckingEnabled)
        assertTrue("Saved setting must not change before Save", vm.uiState.value.bgMusicDuckingEnabled)

        vm.closeBackgroundMusicSettingsWithoutSaving()
        assertTrue(vm.uiState.value.bgMusicDuckingEnabled)
        assertTrue(vm.uiState.value.draftBgMusicDuckingEnabled)

        // Reopen, toggle draft OFF, then press Save -> committed cleanly and retained when reopened.
        vm.openBackgroundMusicSettings()
        vm.setDraftBgMusicDuckingEnabled(false)
        vm.confirmSaveBackgroundMusicSettings()
        assertFalse(vm.uiState.value.bgMusicDuckingEnabled)
        assertFalse(vm.uiState.value.draftBgMusicDuckingEnabled)

        vm.openBackgroundMusicSettings()
        assertFalse(vm.uiState.value.draftBgMusicDuckingEnabled)

        // Verify shouldFlipBoard helper strictly matches VsComputer(BLACK) only.
        assertTrue(shouldFlipBoard(GameMode.VsComputer(PieceColor.BLACK, AiDifficulty.EASY)))
        assertTrue(shouldFlipBoard(GameMode.VsComputer(PieceColor.BLACK, AiDifficulty.HARD)))
        assertFalse(shouldFlipBoard(GameMode.VsComputer(PieceColor.WHITE, AiDifficulty.MEDIUM)))
        assertFalse(shouldFlipBoard(GameMode.TwoPlayers))
        assertFalse(shouldFlipBoard(GameMode.Puzzles))
        assertFalse(shouldFlipBoard(GameMode.Demo(whiteLevel = 5, blackLevel = 5, userSide = PieceColor.BLACK)))
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6, 7), boardDisplayRanks(flipped = true))
        assertEquals(listOf(7, 6, 5, 4, 3, 2, 1, 0), boardDisplayFiles(flipped = true))
        assertEquals(listOf(7, 6, 5, 4, 3, 2, 1, 0), boardDisplayRanks(flipped = false))
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6, 7), boardDisplayFiles(flipped = false))
    }

    @Test
    fun engineAbstractionAndClassicParityWorkAcrossModes() {
        assertEquals(EngineChoice.CLASSIC, EngineChoice.fromId(null))
        assertEquals(EngineChoice.CLASSIC, EngineChoice.fromId(""))
        assertEquals(EngineChoice.CLASSIC, EngineChoice.fromId("unknown_engine"))
        assertEquals(EngineChoice.CLASSIC, EngineChoice.fromId("classic"))
        assertEquals(EngineChoice.STRONG, EngineChoice.fromId("strong"))
        assertEquals(EngineChoice.STRONG, EngineChoice.fromId(" STRONG "))
        assertEquals(EngineChoice.STOCKFISH, EngineChoice.fromId("stockfish"))
        assertEquals(EngineChoice.STOCKFISH, EngineChoice.fromId(" STOCKFISH "))
        assertEquals(EngineChoice.MAIA, EngineChoice.fromId("maia"))
        assertEquals(EngineChoice.MAIA, EngineChoice.fromId(" MAIA "))

        assertEquals(listOf(ClassicMoveEngine, StrongMoveEngine, StockfishMoveEngine, MaiaMoveEngine), ChessEngines.all)
        assertEquals(ClassicMoveEngine, ChessEngines.engineFor(EngineChoice.CLASSIC))
        assertEquals(StrongMoveEngine, ChessEngines.engineFor(EngineChoice.STRONG))
        assertEquals(StockfishMoveEngine, ChessEngines.engineFor(EngineChoice.STOCKFISH))
        assertEquals(MaiaMoveEngine, ChessEngines.engineFor(EngineChoice.MAIA))

        val initial = ChessEngine.initialState()
        ChessAi.resetOpeningHistory()
        val classicMove = ChessEngines.engineFor(EngineChoice.CLASSIC).chooseMoveVsComputer(
            state = initial,
            difficulty = AiDifficulty.MEDIUM,
            random = Random(42)
        )
        ChessAi.resetOpeningHistory()
        val directMove = ChessAi.chooseMove(
            state = initial,
            difficulty = AiDifficulty.MEDIUM,
            random = Random(42)
        )
        assertEquals(directMove, classicMove)

        ChessAi.resetOpeningHistory()
        val demoClassic = ChessEngines.engineFor(EngineChoice.CLASSIC).chooseMoveForDemo(
            state = initial,
            level = 4,
            random = Random(99)
        )
        ChessAi.resetOpeningHistory()
        val demoDirect = ChessAi.chooseMoveForDemoLevel(
            state = initial,
            level = 4,
            random = Random(99)
        )
        assertEquals(demoDirect, demoClassic)
    }

    @Test
    fun strongChessEngineEvaluatesTacticsFindsMatesRespectsBudgetsAndVariesOpenings() {
        EngineLearning.beginNewGame()

        // 1. Returns legal moves across all VsComputer difficulties and Demo levels 1..10 within bounded time.
        val initial = ChessEngine.initialState()
        val legalInitial = ChessEngine.allLegalMoves(initial).toSet()
        for (diff in AiDifficulty.entries) {
            val startNs = System.nanoTime()
            val move = StrongChessEngine.chooseMoveVsComputer(initial, diff, random = Random(123 + diff.ordinal))
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            assertNotNull("Strong engine must return a move on $diff", move)
            assertTrue("Move must be legal on $diff", move in legalInitial)
            val maxAllowedMs = when (diff) {
                AiDifficulty.EASY -> 800L
                AiDifficulty.MEDIUM -> 1200L
                AiDifficulty.HARD -> 1600L
            }
            assertTrue("Time budget exceeded on $diff (${elapsedMs}ms)", elapsedMs <= maxAllowedMs)
        }
        for (level in 1..10) {
            val move = StrongChessEngine.chooseMoveForDemo(initial, level, random = Random(200 + level))
            assertNotNull("Strong demo level $level must pick a move", move)
            assertTrue(move in legalInitial)
        }

        // 2. evaluateStatic sign and terminal scores.
        val extraQueenWhite = ChessEngine.fromFen("4k3/8/8/8/8/8/3Q4/4K3 w - - 0 1")
        val extraQueenBlack = ChessEngine.fromFen("4k3/3q4/8/8/8/8/8/4K3 b - - 0 1")
        assertTrue(StrongChessEngine.evaluateStatic(extraQueenWhite) > 500)
        assertTrue(StrongChessEngine.evaluateStatic(extraQueenBlack) < -500)
        assertEquals(0, StrongChessEngine.evaluateStatic(extraQueenWhite.copy(status = GameStatus.Stalemate)))

        // 3. Mate-in-1 and hanging-queen capture.
        val mateInOne = ChessEngine.fromFen("6k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1")
        for (diff in AiDifficulty.entries) {
            EngineLearning.beginNewGame()
            val move = StrongChessEngine.chooseMoveVsComputer(mateInOne, diff, random = Random(7))!!
            val next = ChessEngine.applyMove(mateInOne, move)
            assertEquals("Strong engine ($diff) must find mate in 1", GameStatus.Checkmate(PieceColor.WHITE), next.status)
        }

        val captureHangingQueen = ChessEngine.fromFen("4k3/8/8/3q4/8/8/3R4/4K3 w - - 0 1")
        EngineLearning.beginNewGame()
        val capMove = StrongChessEngine.chooseMoveVsComputer(captureHangingQueen, AiDifficulty.MEDIUM, random = Random(1))!!
        assertEquals(sq("d5"), capMove.to)

        // 4. Opening variety within fullMoveNumber <= 3.
        val openingChoices = (0 until 12).map { seed ->
            EngineLearning.beginNewGame()
            StrongChessEngine.chooseMoveVsComputer(initial, AiDifficulty.MEDIUM, random = Random(seed * 31 + 5))!!
                .let { "${it.from.toAlgebraic()}${it.to.toAlgebraic()}" }
        }.toSet()
        assertTrue("Expected opening variety in first 3 moves, got $openingChoices", openingChoices.size >= 2)

        // 5. Repetition avoidance when resulting position key appears >= 2 times in recentPositionKeys.
        val repPos = ChessEngine.fromFen("4k3/8/8/8/8/8/R7/4K3 w - - 0 1")
        val ra2 = ChessEngine.legalMovesFrom(repPos, sq("a2")).first { it.to == sq("b2") }
        val repChildKey = ChessEngine.applyMove(repPos, ra2).positionKey()
        EngineLearning.beginNewGame()
        val nonRepeat = StrongChessEngine.chooseMoveVsComputer(
            state = repPos,
            difficulty = AiDifficulty.EASY,
            recentPositionKeys = mapOf(repChildKey to 2),
            random = Random(11)
        )
        assertNotNull(nonRepeat)
        assertNotEquals("Should penalize repeating position seen >= 2 times", sq("b2"), nonRepeat!!.to)
    }

    @Test
    fun engineLearningDetectsBlundersTracksTenMoveWindowAndBoostsOpponent() {
        EngineLearning.beginNewGame()
        assertTrue(EngineLearning.currentRollingWindow().isEmpty())

        // Play 11 alternating legal moves from starting position -> rolling window holds at most 10 (oldest dropped).
        var state = ChessEngine.initialState()
        val playedKeys = mutableListOf<String>()
        for (i in 0 until 11) {
            val move = ChessEngine.allLegalMoves(state).first()
            val next = ChessEngine.applyMove(state, move)
            EngineLearning.recordMove(state, move, next)
            playedKeys.add(EngineLearning.moveKey(move))
            state = next
        }
        val window = EngineLearning.currentRollingWindow()
        assertEquals(10, window.size)
        assertFalse("1st move should have dropped out of 10-move rolling window", playedKeys[0] in window)
        assertEquals(playedKeys[10], window.last())

        // New game resets rolling window and any opponent blunder boost.
        EngineLearning.beginNewGame()
        assertTrue(EngineLearning.currentRollingWindow().isEmpty())
        assertFalse(EngineLearning.consumeOpponentBlunderBoost(PieceColor.WHITE))
        assertFalse(EngineLearning.consumeOpponentBlunderBoost(PieceColor.BLACK))

        // Throwing away a winning position via stalemate (White drops >= 150 cp statically) triggers Black's opponent blunder boost once.
        val stalemateBlunderPos = ChessEngine.fromFen("7k/8/5K2/6Q1/8/8/8/8 w - - 0 1")
        val blunderMove = ChessEngine.legalMovesFrom(stalemateBlunderPos, sq("g5")).first { it.to == sq("g6") }
        val afterBlunder = ChessEngine.applyMove(stalemateBlunderPos, blunderMove)
        EngineLearning.recordMove(stalemateBlunderPos, blunderMove, afterBlunder)

        assertTrue(
            "Rolling window must add 400 cp penalty for move just recorded",
            EngineLearning.penaltyFor(stalemateBlunderPos, blunderMove) >= 400
        )
        assertTrue("Opponent (Black) should receive blunder boost after White's blunder", EngineLearning.consumeOpponentBlunderBoost(PieceColor.BLACK))
        assertFalse("Boost must be consumed on single use", EngineLearning.consumeOpponentBlunderBoost(PieceColor.BLACK))
        assertFalse("Blundering side does not get boost", EngineLearning.consumeOpponentBlunderBoost(PieceColor.WHITE))
    }

    @Test
    fun viewModelWiresDefaultEnginePerSideDemoEnginesAndMistakeMemory() = runTest(testDispatcher) {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)
        assertEquals(EngineChoice.CLASSIC, vm.uiState.value.defaultEngine)
        assertFalse(vm.uiState.value.separateEnginesEnabled)
        assertEquals(EngineChoice.CLASSIC, vm.uiState.value.whiteEngineChoice)
        assertEquals(EngineChoice.CLASSIC, vm.uiState.value.blackEngineChoice)

        vm.openEngineSettings()
        assertEquals(AppScreen.EngineSettings, vm.uiState.value.screen)

        // Changing Default engine updates both effective sides when separate engines is OFF,
        // without overwriting stored per-side choices.
        vm.selectDefaultEngine(EngineChoice.STRONG)
        assertEquals(EngineChoice.STRONG, vm.uiState.value.defaultEngine)
        assertEquals(EngineChoice.STRONG, vm.effectiveWhiteEngine())
        assertEquals(EngineChoice.STRONG, vm.effectiveBlackEngine())
        assertEquals(EngineChoice.CLASSIC, vm.uiState.value.whiteEngineChoice)
        assertEquals(EngineChoice.CLASSIC, vm.uiState.value.blackEngineChoice)

        // Turning separate engines ON and configuring White=Classic, Black=Strong.
        vm.setSeparateEnginesEnabled(true)
        vm.selectWhiteEngine(EngineChoice.CLASSIC)
        vm.selectBlackEngine(EngineChoice.STRONG)
        assertEquals(EngineChoice.CLASSIC, vm.effectiveWhiteEngine())
        assertEquals(EngineChoice.STRONG, vm.effectiveBlackEngine())

        // Changing Default engine never overwrites stored White/Black choices.
        vm.selectDefaultEngine(EngineChoice.CLASSIC)
        assertEquals(EngineChoice.CLASSIC, vm.uiState.value.whiteEngineChoice)
        assertEquals(EngineChoice.STRONG, vm.uiState.value.blackEngineChoice)

        // Demo uses effective White and Black engines at game start.
        vm.openDemoSetup()
        vm.confirmStartDemo()
        val demoMode = vm.uiState.value.mode as GameMode.Demo
        assertEquals(EngineChoice.CLASSIC, demoMode.whiteEngine)
        assertEquals(EngineChoice.STRONG, demoMode.blackEngine)

        // Changing separate engine setting mid-game keeps the active Demo game on its starting engines.
        vm.setSeparateEnginesEnabled(false)
        val runningDemoMode = vm.uiState.value.mode as GameMode.Demo
        assertEquals(EngineChoice.CLASSIC, runningDemoMode.whiteEngine)
        assertEquals(EngineChoice.STRONG, runningDemoMode.blackEngine)
        vm.stopDemo()
        advanceUntilIdle()

        // Starting a new Demo or pattern Demo picks up the updated engine settings (Classic on both sides).
        vm.startPatternDemo(DemoPattern.CHECKMATE)
        val patternDemoMode = vm.uiState.value.mode as GameMode.Demo
        assertEquals(EngineChoice.CLASSIC, patternDemoMode.whiteEngine)
        assertEquals(EngineChoice.CLASSIC, patternDemoMode.blackEngine)
        vm.stopDemo()
        advanceUntilIdle()

        // TwoPlayers & Puzzles must NEVER record moves into EngineLearning rolling window.
        EngineLearning.beginNewGame()
        vm.startTwoPlayerGame()
        vm.onSquareTapped(sq("e2"))
        vm.onSquareTapped(sq("e4"))
        assertTrue(
            "TwoPlayers must not record moves in EngineLearning",
            EngineLearning.currentRollingWindow().isEmpty()
        )

        EngineLearning.beginNewGame()
        vm.startRandomPuzzleSession(ChessPuzzleRepository.puzzles.take(10))
        val puzzle = ChessPuzzleRepository.puzzles.first()
        vm.onSquareTapped(sq(puzzle.keyFrom))
        vm.onSquareTapped(sq(puzzle.keyTo))
        assertTrue(
            "Puzzles must not record moves in EngineLearning",
            EngineLearning.currentRollingWindow().isEmpty()
        )

        // VsComputer DOES record moves in EngineLearning.
        vm.startVsComputerGame(PieceColor.WHITE, AiDifficulty.EASY)
        vm.onSquareTapped(sq("e2"))
        vm.onSquareTapped(sq("e4"))
        advanceUntilIdle()
        assertTrue(
            "VsComputer must record moves in EngineLearning rolling window",
            EngineLearning.currentRollingWindow().isNotEmpty()
        )
    }

    @Test
    fun chessStateToFenAndFindLegalMoveForUciCoverStandardCastlingPromotionAndEnPassant() {
        val initial = ChessEngine.initialState()
        assertEquals(
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
            initial.toFen()
        )

        val e2e4 = ChessEngine.findLegalMoveForUci(initial, "e2e4")
        assertNotNull(e2e4)
        val afterE4 = ChessEngine.applyMove(initial, e2e4!!)
        assertEquals(
            "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1",
            afterE4.toFen()
        )

        // Castling UCI e1g1 and promotion UCI e7e8q / e7e8n
        val castlePos = ChessEngine.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w Kq - 4 12")
        assertEquals("r3k2r/8/8/8/8/8/8/R3K2R w Kq - 4 12", castlePos.toFen())
        val castleMove = ChessEngine.findLegalMoveForUci(castlePos, "e1g1")
        assertNotNull(castleMove)
        assertTrue(castleMove!!.isCastleKingSide)
        assertNull(ChessEngine.findLegalMoveForUci(castlePos, "e1c1")) // whiteQueenSide is false

        val promoPos = ChessEngine.fromFen("7k/4P3/8/8/8/8/8/4K3 w - - 0 30")
        assertEquals("7k/4P3/8/8/8/8/8/4K3 w - - 0 30", promoPos.toFen())
        val promoQueen = ChessEngine.findLegalMoveForUci(promoPos, "e7e8q")
        val promoKnight = ChessEngine.findLegalMoveForUci(promoPos, "e7e8n")
        assertEquals(PieceType.QUEEN, promoQueen?.promotion)
        assertEquals(PieceType.KNIGHT, promoKnight?.promotion)
    }

    @Test
    fun stockfishEngineProtocolTimeoutRestartShutdownAndMoveEngineOptionsAreExact() {
        class FakeUciSession(
            private val script: (written: String, responses: ArrayDeque<String?>) -> Unit
        ) : UciProcessSession {
            override var isAlive: Boolean = true
            val writtenLines = mutableListOf<String>()
            var destroyed = false
            private val responses = ArrayDeque<String?>()

            override fun writeLine(line: String) {
                writtenLines.add(line)
                script(line, responses)
            }

            override fun readLine(timeoutMs: Long): String? =
                if (responses.isEmpty()) null else responses.removeFirst()

            override fun destroy() {
                isAlive = false
                destroyed = true
            }
        }

        val sessions = mutableListOf<FakeUciSession>()
        try {
            StockfishEngine.resetForTest(
                testBinaryPath = "/fake/libstockfish.so",
                timeoutMs = 50L
            ) {
                FakeUciSession { line, q ->
                    when {
                        line == "uci" -> {
                            q.addLast("id name Stockfish 19")
                            q.addLast("uciok")
                        }
                        line == "isready" -> q.addLast("readyok")
                        line.startsWith("go movetime ") -> {
                            q.addLast("info depth 12 score cp 25")
                            if (sessions.size == 1 && writtenLinesCountFor(sessions.first(), "go movetime ") == 1) {
                                q.addLast("bestmove e2e4 ponder c7c5")
                            } else {
                                q.addLast("bestmove e7e8q ponder a1a2")
                            }
                        }
                    }
                }.also { sessions.add(it) }
            }

            // 1. Handshake + first move (4 chars)
            val easyCfg = StockfishMoveEngine.vsComputerUciConfig(AiDifficulty.EASY)
            assertEquals(300L, easyCfg.second)
            assertTrue(easyCfg.first.contains("setoption name UCI_LimitStrength value true"))
            assertTrue(easyCfg.first.contains("setoption name UCI_Elo value 1400"))

            val move1 = StockfishEngine.chooseUciMove(
                fen = ChessEngine.initialState().toFen(),
                optionLines = easyCfg.first,
                moveTimeMs = easyCfg.second
            )
            assertEquals("e2e4", move1)
            assertEquals(1, sessions.size)
            val s1 = sessions[0]
            assertTrue(s1.writtenLines.contains("uci"))
            assertTrue(s1.writtenLines.contains("setoption name Threads value 1"))
            assertTrue(s1.writtenLines.contains("setoption name Hash value 32"))
            assertTrue(s1.writtenLines.contains("setoption name Move Overhead value 300"))
            assertTrue(s1.writtenLines.contains("isready"))
            assertTrue(s1.writtenLines.contains("go movetime 300"))

            // 2. Same session reused; promotion move (5 chars) + Demo level option check
            val demoCfg = StockfishMoveEngine.demoUciConfig(6)
            assertEquals(400L, demoCfg.second)
            assertTrue(demoCfg.first.contains("setoption name UCI_LimitStrength value false"))
            assertTrue(demoCfg.first.contains("setoption name Skill Level value 10"))

            val promoMove = StockfishEngine.chooseUciMove(
                fen = "7k/4P3/8/8/8/8/8/4K3 w - - 0 30",
                optionLines = demoCfg.first,
                moveTimeMs = demoCfg.second
            )
            assertEquals("e7e8q", promoMove)
            assertEquals(1, sessions.size)

            // 3. Dead session is restarted cleanly
            s1.isAlive = false
            val hardCfg = StockfishMoveEngine.vsComputerUciConfig(AiDifficulty.HARD)
            assertEquals(1000L, hardCfg.second)
            assertTrue(hardCfg.first.contains("setoption name UCI_LimitStrength value false"))
            assertTrue(hardCfg.first.contains("setoption name Skill Level value 20"))

            val medCfg = StockfishMoveEngine.vsComputerUciConfig(AiDifficulty.MEDIUM)
            assertEquals(600L, medCfg.second)
            assertTrue(medCfg.first.contains("setoption name UCI_LimitStrength value true"))
            assertTrue(medCfg.first.contains("setoption name UCI_Elo value 2000"))

            val afterRestart = StockfishEngine.chooseUciMove(
                fen = "7k/4P3/8/8/8/8/8/4K3 w - - 0 30",
                optionLines = hardCfg.first,
                moveTimeMs = hardCfg.second
            )
            assertEquals("e7e8q", afterRestart)
            assertEquals(2, sessions.size)
            assertTrue(s1.destroyed)

            // 4. shutdown() sends "quit" and destroys
            StockfishEngine.shutdown()
            assertTrue(sessions[1].writtenLines.contains("quit"))
            assertTrue(sessions[1].destroyed)
            assertFalse(StockfishEngine.isSessionActive())

            // 5. Timeout / missing bestmove triggers StrongChessEngine fallback cleanly
            StockfishEngine.resetForTest(
                testBinaryPath = "/fake/libstockfish.so",
                timeoutMs = 20L
            ) {
                FakeUciSession { line, q ->
                    when (line) {
                        "uci" -> q.addLast("uciok")
                        "isready" -> q.addLast("readyok")
                        // "go movetime ..." intentionally leaves queue empty -> readLine returns null (timeout)
                    }
                }
            }
            val fallbackSel = StockfishMoveEngine.chooseMoveVsComputerWithFallback(
                state = ChessEngine.initialState(),
                difficulty = AiDifficulty.MEDIUM
            )
            assertTrue(fallbackSel.usedStockfishFallback)
            assertNotNull(fallbackSel.move)
        } finally {
            StockfishEngine.resetForTest()
        }
    }

    private fun writtenLinesCountFor(session: Any, prefix: String): Int {
        val field = session.javaClass.getDeclaredField("writtenLines")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val lines = field.get(session) as List<String>
        return lines.count { it.startsWith(prefix) }
    }

    @Test
    fun viewModelWarmsUpStockfishAnnouncesFallbackOnceAndShutsDownOnEngineSwitch() = runTest(testDispatcher) {
        var sessionStartCount = 0
        var quitCount = 0
        var failStart = true

        class StubSession : UciProcessSession {
            override var isAlive: Boolean = true
            private val queue = ArrayDeque<String?>()
            override fun writeLine(line: String) {
                when {
                    line == "uci" -> queue.addLast("uciok")
                    line == "isready" -> queue.addLast("readyok")
                    line == "quit" -> quitCount++
                    line.startsWith("go movetime ") -> queue.addLast("bestmove e7e5")
                }
            }
            override fun readLine(timeoutMs: Long): String? =
                if (queue.isEmpty()) null else queue.removeFirst()
            override fun destroy() {
                isAlive = false
            }
        }

        try {
            StockfishEngine.resetForTest(
                testBinaryPath = "/fake/libstockfish.so",
                timeoutMs = 50L
            ) {
                if (failStart) {
                    null
                } else {
                    sessionStartCount++
                    StubSession()
                }
            }

            val vm = ChessViewModel(
                computeDispatcher = testDispatcher,
                aiDelayMs = 0L,
                demoMoveIntervalOverrideMs = 50L
            )
            val emitted = mutableListOf<AudioFeedbackEvent>()
            val collector = launch { vm.audioEvents.collect { emitted.add(it) } }

            // 1. In Hindi, fallback plays StrongChessEngine move and announces fallback ONCE across multiple moves.
            vm.onLanguageUpdated(AppLanguage.HINDI, "hi-voice", supportsHindi = true)
            vm.selectDefaultEngine(EngineChoice.STOCKFISH)
            vm.startVsComputerGame(PieceColor.WHITE, AiDifficulty.EASY)
            advanceUntilIdle()

            vm.onSquareTapped(sq("e2"))
            vm.onSquareTapped(sq("e4"))
            advanceUntilIdle()

            val expectedStartFailure = ChessStrings.stockfishStartFailedAnnouncement(AppLanguage.HINDI)
            val firstMoveEvents = emitted.filter { it.speech.contains(expectedStartFailure) }
            assertEquals("Fallback message must be spoken once on first fallback move", 1, firstMoveEvents.size)

            vm.onSquareTapped(sq("d2"))
            vm.onSquareTapped(sq("d4"))
            advanceUntilIdle()

            val totalFallbackEvents = emitted.count { it.speech.contains(expectedStartFailure) }
            assertEquals("Fallback message must NOT repeat on subsequent moves", 1, totalFallbackEvents)

            // 2. When Stockfish binary starts, background warmup happens on game start and shutdown sends quit on engine switch.
            failStart = false
            val vm2 = ChessViewModel(
                computeDispatcher = testDispatcher,
                aiDelayMs = 0L,
                demoMoveIntervalOverrideMs = 50L
            )
            vm2.selectDefaultEngine(EngineChoice.STOCKFISH)
            vm2.startVsComputerGame(PieceColor.WHITE, AiDifficulty.HARD)
            advanceUntilIdle()
            assertEquals("Background warmup should start Stockfish immediately", 1, sessionStartCount)
            assertTrue(StockfishEngine.isSessionActive())

            vm2.openEngineSettings()
            vm2.selectDefaultEngine(EngineChoice.CLASSIC)
            assertFalse("Switching away from Stockfish must destroy process", StockfishEngine.isSessionActive())
            assertEquals(1, quitCount)

            collector.cancel()
        } finally {
            StockfishEngine.resetForTest()
        }
    }

    @Test
    fun maiaEngineEncodesBoardAndDecodesPolicyExactly() {
        val capturedTokens = mutableListOf<FloatArray>()
        val capturedElos = mutableListOf<Pair<Float, Float>>()
        var nextLogits = FloatArray(MaiaEngine.NUM_MOVE_LOGITS) { -10f }

        try {
            MaiaEngine.resetForTest(
                testModelDir = File("/fake/maia"),
                activeModel = MaiaModel.M5
            ) { _, _ ->
                object : MaiaSession {
                    override fun moveLogits(tokens: FloatArray, eloSelf: Float, eloOppo: Float): FloatArray {
                        capturedTokens.add(tokens.copyOf())
                        capturedElos.add(eloSelf to eloOppo)
                        return nextLogits.copyOf()
                    }
                    override fun close() {}
                }
            }

            // 1. White to move in starting position: highest logit at 796 -> e2e4.
            nextLogits = FloatArray(MaiaEngine.NUM_MOVE_LOGITS) { -10f }.apply { this[796] = 5f }
            val whiteStart = ChessEngine.initialState()
            val whiteSel = MaiaMoveEngine.chooseMoveVsComputerWithFallback(whiteStart, AiDifficulty.EASY)
            assertFalse(whiteSel.usedMaiaFallback)
            assertEquals(sq("e2"), whiteSel.move?.from)
            assertEquals(sq("e4"), whiteSel.move?.to)
            assertEquals(1500f to 1500f, capturedElos.last())

            val whiteTokens = capturedTokens.last()
            assertEquals(32, whiteTokens.count { it == 1f })
            assertEquals(1f, whiteTokens[12 * 12 + 0], 0f) // White pawn on e2
            assertEquals(1f, whiteTokens[52 * 12 + 6], 0f) // Black pawn on e7
            assertEquals(1f, whiteTokens[3 * 12 + 4], 0f)  // White queen on d1 -> channel 4
            assertEquals(1f, whiteTokens[57 * 12 + 7], 0f) // Black knight on b8 -> channel 7
            assertEquals(1f, whiteTokens[0 * 12 + 3], 0f)  // White rook on a1 -> channel 3
            assertEquals(1f, whiteTokens[2 * 12 + 2], 0f)  // White bishop on c1 -> channel 2
            assertEquals(1f, whiteTokens[4 * 12 + 5], 0f)  // White king on e1 -> channel 5

            // 2. Same starting piece layout with Black to move mirrors squares vertically without swapping colors.
            val blackSameLayout = ChessEngine.initialState().copy(turn = PieceColor.BLACK)
            MaiaMoveEngine.chooseMoveVsComputerWithFallback(blackSameLayout, AiDifficulty.EASY)
            val blackMirrorTokens = capturedTokens.last()
            assertEquals(1f, blackMirrorTokens[12 * 12 + 6], 0f) // Black pawn on e7 -> square 12, channel 6
            assertEquals(1f, blackMirrorTokens[52 * 12 + 0], 0f) // White pawn on e2 -> square 52, channel 0
            assertEquals(1f, blackMirrorTokens[59 * 12 + 4], 0f) // White queen on d1 -> square 59, channel 4
            assertEquals(1f, blackMirrorTokens[1 * 12 + 7], 0f)  // Black knight on b8 -> square 1, channel 7

            // 3. After 1. e4, Black to move with highest logit at 796 returns e7e5.
            val afterE4 = ChessEngine.applyMove(whiteStart, whiteSel.move!!)
            val blackSel = MaiaMoveEngine.chooseMoveVsComputerWithFallback(afterE4, AiDifficulty.EASY)
            assertFalse(blackSel.usedMaiaFallback)
            assertEquals(sq("e7"), blackSel.move?.from)
            assertEquals(sq("e5"), blackSel.move?.to)

            // 4. Pawn on a7 with highest logit at 4096 returns a8 queen promotion; check h7g8n = 4347 too.
            val promoBoard = MutableList<Piece?>(64) { null }.apply {
                this[sq("e1").index] = Piece(PieceColor.WHITE, PieceType.KING)
                this[sq("h8").index] = Piece(PieceColor.BLACK, PieceType.KING)
                this[sq("a7").index] = Piece(PieceColor.WHITE, PieceType.PAWN)
            }
            val promoState = ChessState(board = promoBoard, turn = PieceColor.WHITE)
            nextLogits = FloatArray(MaiaEngine.NUM_MOVE_LOGITS) { -10f }.apply { this[4096] = 8f }
            val promoSel = MaiaMoveEngine.chooseMoveVsComputerWithFallback(promoState, AiDifficulty.HARD)
            assertFalse(promoSel.usedMaiaFallback)
            assertEquals(sq("a7"), promoSel.move?.from)
            assertEquals(sq("a8"), promoSel.move?.to)
            assertEquals(PieceType.QUEEN, promoSel.move?.promotion)

            val knightUnderpromo = ChessMove(
                from = sq("h7"),
                to = sq("g8"),
                piece = Piece(PieceColor.WHITE, PieceType.PAWN),
                promotion = PieceType.KNIGHT
            )
            assertEquals(4347, MaiaEngine.movePolicyIndex(knightUnderpromo, PieceColor.WHITE))
        } finally {
            MaiaEngine.resetForTest()
        }
    }

    @Test
    fun maiaEngineLoadsTheSessionOnceAndFallsBackOnFailure() {
        var factoryCalls = 0
        var closeCalls = 0
        var returnNullSession = false
        var returnNullLogits = false
        val loadedModels = mutableListOf<MaiaModel>()

        val deterministicMidgame = run {
            var s = ChessEngine.initialState()
            listOf("e2" to "e4", "e7" to "e5", "g1" to "f3", "b8" to "c6", "f1" to "c4", "g8" to "f6")
                .forEach { (fromStr, toStr) ->
                    val mv = ChessEngine.legalMovesFrom(s, sq(fromStr)).first { it.to == sq(toStr) }
                    s = ChessEngine.applyMove(s, mv)
                }
            s
        }

        try {
            MaiaEngine.resetForTest(
                testModelDir = File("/fake/maia"),
                activeModel = MaiaModel.M5
            ) { _, model ->
                factoryCalls++
                loadedModels.add(model)
                if (returnNullSession) {
                    null
                } else {
                    object : MaiaSession {
                        override fun moveLogits(tokens: FloatArray, eloSelf: Float, eloOppo: Float): FloatArray? {
                            if (returnNullLogits) return null
                            return FloatArray(MaiaEngine.NUM_MOVE_LOGITS) { 0f }.apply { this[796] = 1f }
                        }
                        override fun close() {
                            closeCalls++
                        }
                    }
                }
            }

            // 1. Multiple calls with the same active model load the session only once.
            repeat(3) {
                val sel = MaiaMoveEngine.chooseMoveVsComputerWithFallback(ChessEngine.initialState(), AiDifficulty.EASY)
                assertFalse(sel.usedMaiaFallback)
                assertNotNull(sel.move)
            }
            assertEquals(1, factoryCalls)
            assertEquals(listOf(MaiaModel.M5), loadedModels)
            assertEquals(0, closeCalls)

            // 2. Switching active model closes the old session and lazily loads the new model on next move.
            MaiaEngine.setActiveModel(MaiaModel.M23)
            assertEquals(1, closeCalls)
            assertEquals(1, factoryCalls)

            val sel23 = MaiaMoveEngine.chooseMoveVsComputerWithFallback(ChessEngine.initialState(), AiDifficulty.EASY)
            assertFalse(sel23.usedMaiaFallback)
            assertEquals(2, factoryCalls)
            assertEquals(listOf(MaiaModel.M5, MaiaModel.M23), loadedModels)

            // 3. Factory returning null falls back to StrongChessEngine for the same position.
            returnNullSession = true
            MaiaEngine.setActiveModel(MaiaModel.M79)
            val expectedStrong = StrongChessEngine.chooseMoveVsComputer(deterministicMidgame, AiDifficulty.EASY)
            val nullFactorySel = MaiaMoveEngine.chooseMoveVsComputerWithFallback(deterministicMidgame, AiDifficulty.EASY)
            assertTrue(nullFactorySel.usedMaiaFallback)
            assertEquals(expectedStrong, nullFactorySel.move)

            // 4. Session whose moveLogits returns null falls back to StrongChessEngine as well.
            returnNullSession = false
            returnNullLogits = true
            val nullLogitsSel = MaiaMoveEngine.chooseMoveVsComputerWithFallback(deterministicMidgame, AiDifficulty.EASY)
            assertTrue(nullLogitsSel.usedMaiaFallback)
            assertEquals(expectedStrong, nullLogitsSel.move)
        } finally {
            MaiaEngine.resetForTest()
        }
    }

    @Test
    fun viewModelPlaysMaiaMoveAndFallsBackOnceWhenMaiaIsNotReady() = runTest(testDispatcher) {
        var sessionCloses = 0
        var failInference = false

        try {
            MaiaEngine.resetForTest(
                testModelDir = File("/fake/maia"),
                activeModel = MaiaModel.M5
            ) { _, _ ->
                object : MaiaSession {
                    override fun moveLogits(tokens: FloatArray, eloSelf: Float, eloOppo: Float): FloatArray? {
                        if (failInference) return null
                        return FloatArray(MaiaEngine.NUM_MOVE_LOGITS) { -10f }.apply { this[796] = 10f }
                    }
                    override fun close() {
                        sessionCloses++
                    }
                }
            }

            // 1. Working fake session plays e2e4 (for Maia as White) with NO fallback announcement,
            // and switching away from Maia shuts down the session.
            val vmOk = ChessViewModel(
                computeDispatcher = testDispatcher,
                aiDelayMs = 0L,
                demoMoveIntervalOverrideMs = 50L
            )
            val emittedOk = mutableListOf<AudioFeedbackEvent>()
            val collectorOk = launch { vmOk.audioEvents.collect { emittedOk.add(it) } }
            advanceUntilIdle()

            vmOk.onLanguageUpdated(AppLanguage.HINDI, "hi-voice", supportsHindi = true)
            vmOk.setMaiaActiveModel(MaiaModel.M5)
            vmOk.selectDefaultEngine(EngineChoice.MAIA)
            vmOk.startVsComputerGame(PieceColor.BLACK, AiDifficulty.EASY)
            advanceUntilIdle()

            val firstMaiaMove = vmOk.uiState.value.moveHistory.firstOrNull()
            assertEquals(sq("e2"), firstMaiaMove?.from)
            assertEquals(sq("e4"), firstMaiaMove?.to)
            assertEquals(
                0,
                emittedOk.count { it.speech.contains(ChessStrings.maiaFallbackAnnouncement(AppLanguage.HINDI)) }
            )

            vmOk.openEngineSettings()
            vmOk.selectDefaultEngine(EngineChoice.CLASSIC)
            assertTrue("Switching away from Maia must shut down its session", sessionCloses >= 1)
            collectorOk.cancel()

            // 2. Failing fake session falls back to StrongChessEngine and announces fallback ONCE across moves.
            failInference = true
            EngineLearning.beginNewGame()
            val vmFail = ChessViewModel(
                computeDispatcher = testDispatcher,
                aiDelayMs = 0L,
                demoMoveIntervalOverrideMs = 50L
            )
            val emittedFail = mutableListOf<AudioFeedbackEvent>()
            val collectorFail = launch { vmFail.audioEvents.collect { emittedFail.add(it) } }
            advanceUntilIdle()

            vmFail.onLanguageUpdated(AppLanguage.HINDI, "hi-voice", supportsHindi = true)
            vmFail.setMaiaActiveModel(MaiaModel.M5)
            vmFail.selectDefaultEngine(EngineChoice.MAIA)
            vmFail.startVsComputerGame(PieceColor.WHITE, AiDifficulty.EASY)
            advanceUntilIdle()

            repeat(3) {
                val whiteMove = ChessEngine.allLegalMoves(vmFail.uiState.value.gameState).first()
                vmFail.onSquareTapped(whiteMove.from)
                vmFail.onSquareTapped(whiteMove.to)
                advanceUntilIdle()
            }
            val move4 = ChessEngine.allLegalMoves(vmFail.uiState.value.gameState).first()
            val beforeBlack4 = ChessEngine.applyMove(vmFail.uiState.value.gameState, move4)
            val expectedMove4 = StrongChessEngine.chooseMoveVsComputer(
                state = beforeBlack4,
                difficulty = AiDifficulty.EASY,
                recentPositionKeys = (vmFail.uiState.value.history + vmFail.uiState.value.gameState + beforeBlack4)
                    .groupingBy { it.positionKey() }
                    .eachCount()
            )
            vmFail.onSquareTapped(move4.from)
            vmFail.onSquareTapped(move4.to)
            advanceUntilIdle()

            assertEquals(expectedMove4, vmFail.uiState.value.moveHistory.lastOrNull())
            assertEquals(
                1,
                emittedFail.count { it.speech.contains(ChessStrings.maiaFallbackAnnouncement(AppLanguage.HINDI)) }
            )
            collectorFail.cancel()

            // 3. No model in use also falls back to StrongChessEngine and announces fallback ONCE across moves.
            failInference = false
            EngineLearning.beginNewGame()
            val vmNoModel = ChessViewModel(
                computeDispatcher = testDispatcher,
                aiDelayMs = 0L,
                demoMoveIntervalOverrideMs = 50L
            )
            val emittedNoModel = mutableListOf<AudioFeedbackEvent>()
            val collectorNoModel = launch { vmNoModel.audioEvents.collect { emittedNoModel.add(it) } }
            advanceUntilIdle()

            vmNoModel.onLanguageUpdated(AppLanguage.HINDI, "hi-voice", supportsHindi = true)
            vmNoModel.setMaiaActiveModel(null)
            vmNoModel.selectDefaultEngine(EngineChoice.MAIA)
            vmNoModel.startVsComputerGame(PieceColor.WHITE, AiDifficulty.EASY)
            advanceUntilIdle()

            repeat(3) {
                val whiteMove = ChessEngine.allLegalMoves(vmNoModel.uiState.value.gameState).first()
                vmNoModel.onSquareTapped(whiteMove.from)
                vmNoModel.onSquareTapped(whiteMove.to)
                advanceUntilIdle()
            }
            val noModelMove4 = ChessEngine.allLegalMoves(vmNoModel.uiState.value.gameState).first()
            val noModelBefore4 = ChessEngine.applyMove(vmNoModel.uiState.value.gameState, noModelMove4)
            val expectedNoModelMove4 = StrongChessEngine.chooseMoveVsComputer(
                state = noModelBefore4,
                difficulty = AiDifficulty.EASY,
                recentPositionKeys = (vmNoModel.uiState.value.history + vmNoModel.uiState.value.gameState + noModelBefore4)
                    .groupingBy { it.positionKey() }
                    .eachCount()
            )
            vmNoModel.onSquareTapped(noModelMove4.from)
            vmNoModel.onSquareTapped(noModelMove4.to)
            advanceUntilIdle()

            assertEquals(expectedNoModelMove4, vmNoModel.uiState.value.moveHistory.lastOrNull())
            assertEquals(
                1,
                emittedNoModel.count { it.speech.contains(ChessStrings.maiaFallbackAnnouncement(AppLanguage.HINDI)) }
            )
            collectorNoModel.cancel()
        } finally {
            MaiaEngine.resetForTest()
        }
    }

    @Test
    fun turnAnnouncementOffSilencesTheTurnLineInEveryMode() = runTest(testDispatcher) {
        // 1. Two Players: switch off vs switch on
        val twoPlayerVm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)
        twoPlayerVm.onLanguageUpdated(AppLanguage.HINDI, "hi-voice", supportsHindi = true)
        twoPlayerVm.setTurnAnnouncementEnabled(false)
        twoPlayerVm.startTwoPlayerGame()
        assertFalse(twoPlayerVm.uiState.value.lastAnnouncement.contains("की चाल है"))

        twoPlayerVm.onSquareTapped(sq("e2"))
        twoPlayerVm.onSquareTapped(sq("e4"))
        val quietMove = twoPlayerVm.uiState.value.lastAnnouncement
        assertTrue("Expected Hindi move wording in: $quietMove", quietMove.contains("पर गया"))
        assertFalse("Turn line must be omitted when switch is off: $quietMove", quietMove.contains("की चाल है"))
        assertFalse("Turn line must be omitted when switch is off: $quietMove", quietMove.contains("चाल है"))

        // Switch ON -> same move ends with black's turn in Hindi
        twoPlayerVm.setTurnAnnouncementEnabled(true)
        twoPlayerVm.onSquareTapped(sq("d7"))
        twoPlayerVm.onSquareTapped(sq("d5"))
        assertTrue(twoPlayerVm.uiState.value.lastAnnouncement.endsWith("अब सफ़ेद की चाल है।"))

        // Undo in Two Players with switch off -> exact "चाल वापस ली गई।"
        twoPlayerVm.setTurnAnnouncementEnabled(false)
        twoPlayerVm.onUndo()
        assertEquals("चाल वापस ली गई।", twoPlayerVm.uiState.value.lastAnnouncement)

        // Voice move in Two Players with switch off -> starts with "सुना:" and has no turn line
        twoPlayerVm.selectVoiceInputLanguage(VoiceInputLanguage.ENGLISH)
        twoPlayerVm.updateDownloadedVoicePacks(setOf(VoiceInputLanguage.ENGLISH))
        twoPlayerVm.onVoiceRecognitionResult(listOf("e", "four"))
        val voiceAnnouncement = twoPlayerVm.uiState.value.lastAnnouncement
        assertTrue("Expected Hindi heard prefix: $voiceAnnouncement", voiceAnnouncement.startsWith("सुना:"))
        assertFalse("Voice move must omit turn line when switch is off: $voiceAnnouncement", voiceAnnouncement.contains("की चाल है"))

        // 2. Play vs Computer: start + moves with aiDelayMs = 0L
        val vsVm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L)
        val vsEvents = mutableListOf<AudioFeedbackEvent>()
        val vsCollector = launch { vsVm.audioEvents.collect { vsEvents.add(it) } }
        vsVm.onLanguageUpdated(AppLanguage.HINDI, "hi-voice", supportsHindi = true)
        vsVm.setTurnAnnouncementEnabled(false)
        vsVm.startVsComputerGame(PieceColor.WHITE, AiDifficulty.EASY)
        advanceUntilIdle()
        assertFalse(vsVm.uiState.value.lastAnnouncement.contains("की चाल है"))

        vsVm.onSquareTapped(sq("e2"))
        vsVm.onSquareTapped(sq("e4"))
        advanceUntilIdle()
        for (ev in vsEvents) {
            assertFalse("Unexpected turn speech in VsComputer event.speech: ${ev.speech}", ev.speech.contains("की चाल है"))
            assertFalse("Unexpected turn speech in VsComputer event.followUpSpeech: ${ev.followUpSpeech}", (ev.followUpSpeech ?: "").contains("की चाल है"))
            assertFalse("Unexpected turn speech in VsComputer event.trailingSpeech: ${ev.trailingSpeech}", (ev.trailingSpeech ?: "").contains("की चाल है"))
        }
        vsCollector.cancel()

        // 3. Puzzles (mate-in-1 and mate-in-2 with defence reply)
        val mateInTwo = ChessPuzzleRepository.puzzles.first { it.mateIn == 2 }
        val puzzleVm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)
        puzzleVm.onLanguageUpdated(AppLanguage.HINDI, "hi-voice", supportsHindi = true)
        puzzleVm.setTurnAnnouncementEnabled(false)
        puzzleVm.startRandomPuzzleSession(listOf(mateInTwo))
        assertFalse(puzzleVm.uiState.value.lastAnnouncement.contains("की चाल है"))

        puzzleVm.onSquareTapped(sq(mateInTwo.keyFrom))
        puzzleVm.onSquareTapped(sq(mateInTwo.keyTo))
        val winningMoveQuiet = puzzleVm.uiState.value.lastAnnouncement
        assertFalse("Puzzle move 1 must omit turn line when switch is off: $winningMoveQuiet", winningMoveQuiet.contains("की चाल है"))
        advanceUntilIdle()
        val replyQuiet = puzzleVm.uiState.value.lastAnnouncement
        assertFalse("Puzzle defence reply must omit turn line when switch is off: $replyQuiet", replyQuiet.contains("की चाल है"))

        // With switch ON, puzzle winning move 1 DOES include the turn line
        puzzleVm.setTurnAnnouncementEnabled(true)
        puzzleVm.startRandomPuzzleSession(listOf(mateInTwo))
        puzzleVm.onSquareTapped(sq(mateInTwo.keyFrom))
        puzzleVm.onSquareTapped(sq(mateInTwo.keyTo))
        val winningMoveWithTurn = puzzleVm.uiState.value.lastAnnouncement
        assertTrue("Puzzle move 1 with switch on must include turn line: $winningMoveWithTurn", winningMoveWithTurn.contains("की चाल है"))

        // 4. Live Computer vs Computer demo: Move explanation ON, Turn announcement OFF
        val demoVm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)
        val demoEvents = mutableListOf<AudioFeedbackEvent>()
        val demoCollector = launch { demoVm.audioEvents.collect { demoEvents.add(it) } }
        demoVm.onLanguageUpdated(AppLanguage.HINDI, "hi-voice", supportsHindi = true)
        demoVm.setMoveExplanationEnabled(true)
        demoVm.setTurnAnnouncementEnabled(false)
        demoVm.startComputerDemo(whiteLevel = 1, blackLevel = 1, userSide = PieceColor.WHITE)
        advanceTimeBy(200L)
        for (ev in demoEvents) {
            assertFalse("Demo speech must omit turn line: ${ev.speech}", ev.speech.contains("की चाल है") || ev.speech.contains("to move"))
            assertFalse("Demo followUpSpeech must omit turn line: ${ev.followUpSpeech}", (ev.followUpSpeech ?: "").contains("की चाल है") || (ev.followUpSpeech ?: "").contains("to move"))
            assertFalse("Demo trailingSpeech must omit turn line: ${ev.trailingSpeech}", (ev.trailingSpeech ?: "").contains("की चाल है") || (ev.trailingSpeech ?: "").contains("to move"))
        }
        demoVm.stopDemo()
        demoCollector.cancel()
    }

    @Test
    fun startAndStatusAnnouncementsRespectTheTurnSwitch() {
        val initial = ChessEngine.initialState()
        val puzzle = ChessPuzzleRepository.puzzles.first()
        val puzzleState = ChessEngine.fromFen(puzzle.fen)

        // Exact outputs with announceTurn = false
        assertEquals("दो खिलाड़ी। नया खेल।", ChessStrings.twoPlayersStart(AppLanguage.HINDI, announceTurn = false))
        assertEquals("Two players. New game.", ChessStrings.twoPlayersStart(AppLanguage.ENGLISH_US, announceTurn = false))
        assertEquals(
            "कंप्यूटर के साथ खेल, आसान स्तर। आप सफ़ेद खेल रहे हैं।",
            ChessStrings.vsComputerStart(PieceColor.WHITE, AiDifficulty.EASY, AppLanguage.HINDI, includeDifficulty = true, announceTurn = false)
        )
        assertEquals(
            "Computer vs Computer, Level 5. You chose white.",
            ChessStrings.demoStarted(5, PieceColor.WHITE, AppLanguage.ENGLISH_US, announceTurn = false)
        )
        assertEquals(
            "डेमो रुक गया। आप कोई भी मोहरा चल सकते हैं या डेमो फिर शुरू करें।",
            ChessStrings.demoPaused(PieceColor.WHITE, AppLanguage.HINDI, announceTurn = false)
        )
        assertEquals(
            "डेमो फिर से शुरू हुआ।",
            ChessStrings.demoResumed(PieceColor.WHITE, AppLanguage.HINDI, announceTurn = false)
        )
        assertEquals(
            "ए 5 खाली है।",
            ChessStrings.emptySquare(sq("a5"), PieceColor.WHITE, AppLanguage.HINDI, announceTurn = false)
        )
        assertEquals(
            "प्रमोशन रद्द किया गया।",
            ChessStrings.promotionCanceled(PieceColor.WHITE, AppLanguage.HINDI, announceTurn = false)
        )
        assertEquals(
            "चाल वापस ली गई।",
            ChessStrings.moveUndone(initial, AppLanguage.HINDI, announceTurn = false)
        )

        // Check branch on moveUndone stays untouched even with announceTurn = false
        val checkState = ChessEngine.fromFen("4k3/8/8/8/8/8/4Q3/4K3 b - - 0 1")
        assertEquals(
            ChessStrings.moveUndone(checkState, AppLanguage.HINDI, announceTurn = true),
            ChessStrings.moveUndone(checkState, AppLanguage.HINDI, announceTurn = false)
        )

        val patternHindi = ChessStrings.patternDemoStarted(DemoPattern.CHECKMATE, PieceColor.WHITE, PieceColor.WHITE, AppLanguage.HINDI, announceTurn = false)
        val patternEnglish = ChessStrings.patternDemoStarted(DemoPattern.EN_PASSANT, PieceColor.WHITE, PieceColor.WHITE, AppLanguage.ENGLISH_US, announceTurn = false)
        val puzzleHindi = ChessStrings.puzzleStartAnnouncement(puzzle, 0, 1, puzzleState, AppLanguage.HINDI, announceTurn = false)
        val puzzleEnglish = ChessStrings.puzzleStartAnnouncement(puzzle, 0, 1, puzzleState, AppLanguage.ENGLISH_US, announceTurn = false)

        assertFalse(patternHindi.contains("की चाल है"))
        assertFalse(patternEnglish.contains("to move", ignoreCase = true))
        assertFalse(puzzleHindi.contains("की चाल है"))
        assertFalse(puzzleEnglish.contains("to move", ignoreCase = true))

        val allOffResults = listOf(
            ChessStrings.twoPlayersStart(AppLanguage.HINDI, announceTurn = false),
            ChessStrings.twoPlayersStart(AppLanguage.ENGLISH_US, announceTurn = false),
            ChessStrings.vsComputerStart(PieceColor.WHITE, AiDifficulty.EASY, AppLanguage.HINDI, includeDifficulty = true, announceTurn = false),
            ChessStrings.vsComputerStart(PieceColor.WHITE, AiDifficulty.EASY, AppLanguage.ENGLISH_US, includeDifficulty = false, announceTurn = false),
            ChessStrings.demoStarted(5, PieceColor.WHITE, AppLanguage.HINDI, announceTurn = false),
            ChessStrings.demoStarted(5, PieceColor.WHITE, AppLanguage.ENGLISH_US, announceTurn = false),
            patternHindi,
            patternEnglish,
            puzzleHindi,
            puzzleEnglish,
            ChessStrings.demoPaused(PieceColor.WHITE, AppLanguage.HINDI, announceTurn = false),
            ChessStrings.demoPaused(PieceColor.WHITE, AppLanguage.ENGLISH_US, announceTurn = false),
            ChessStrings.demoResumed(PieceColor.WHITE, AppLanguage.HINDI, announceTurn = false),
            ChessStrings.demoResumed(PieceColor.WHITE, AppLanguage.ENGLISH_US, announceTurn = false),
            ChessStrings.emptySquare(sq("a5"), PieceColor.WHITE, AppLanguage.HINDI, announceTurn = false),
            ChessStrings.emptySquare(sq("a5"), PieceColor.WHITE, AppLanguage.ENGLISH_US, announceTurn = false),
            ChessStrings.promotionCanceled(PieceColor.WHITE, AppLanguage.HINDI, announceTurn = false),
            ChessStrings.promotionCanceled(PieceColor.WHITE, AppLanguage.ENGLISH_US, announceTurn = false),
            ChessStrings.moveUndone(initial, AppLanguage.HINDI, announceTurn = false),
            ChessStrings.moveUndone(initial, AppLanguage.ENGLISH_US, announceTurn = false)
        )
        allOffResults.forEach { text ->
            assertFalse("Double space found in: '$text'", text.contains("  "))
        }

        // Verify announceTurn = true defaults match existing strings identically
        assertEquals("दो खिलाड़ी। नया खेल। अब सफ़ेद की चाल है।", ChessStrings.twoPlayersStart(AppLanguage.HINDI))
        assertEquals("Two players. New game. White to move.", ChessStrings.twoPlayersStart(AppLanguage.ENGLISH_US))
        assertEquals(
            "कंप्यूटर के साथ खेल, आसान स्तर। आप सफ़ेद खेल रहे हैं। अब सफ़ेद की चाल है।",
            ChessStrings.vsComputerStart(PieceColor.WHITE, AiDifficulty.EASY, AppLanguage.HINDI)
        )
        assertEquals(
            "Computer vs Computer, Level 5. You chose white. White to move.",
            ChessStrings.demoStarted(5, PieceColor.WHITE, AppLanguage.ENGLISH_US)
        )
        assertEquals(
            "डेमो रुक गया। अब सफ़ेद की चाल है। आप कोई भी मोहरा चल सकते हैं या डेमो फिर शुरू करें।",
            ChessStrings.demoPaused(PieceColor.WHITE, AppLanguage.HINDI)
        )
        assertEquals("डेमो फिर से शुरू हुआ। अब सफ़ेद की चाल है।", ChessStrings.demoResumed(PieceColor.WHITE, AppLanguage.HINDI))
        assertEquals("ए 5 खाली है। अब सफ़ेद की चाल है।", ChessStrings.emptySquare(sq("a5"), PieceColor.WHITE, AppLanguage.HINDI))
        assertEquals("प्रमोशन रद्द किया गया। अब सफ़ेद की चाल है।", ChessStrings.promotionCanceled(PieceColor.WHITE, AppLanguage.HINDI))
        assertEquals("चाल वापस ली गई। अब सफ़ेद की चाल है।", ChessStrings.moveUndone(initial, AppLanguage.HINDI))
    }

    @Test
    fun deletingAVoicePackUpdatesStateAndAnnouncesIt() = runTest(testDispatcher) {
        val vm = ChessViewModel(computeDispatcher = testDispatcher, aiDelayMs = 0L, demoMoveIntervalOverrideMs = 50L)
        val emitted = mutableListOf<AudioFeedbackEvent>()
        val collector = launch { vm.audioEvents.collect { emitted.add(it) } }
        advanceUntilIdle()

        vm.updateDownloadedVoicePacks(setOf(VoiceInputLanguage.HINDI, VoiceInputLanguage.ENGLISH))
        vm.onLanguageUpdated(AppLanguage.HINDI, "hi-voice", supportsHindi = true)
        vm.onVoicePackDeleted(VoiceInputLanguage.HINDI)
        advanceUntilIdle()

        assertEquals(setOf(VoiceInputLanguage.ENGLISH), vm.uiState.value.downloadedVoicePacks)
        assertEquals("हिंदी मॉडल डिलीट हो गया।", vm.uiState.value.lastAnnouncement)
        assertEquals("हिंदी मॉडल डिलीट हो गया।", emitted.last().speech)

        vm.onLanguageUpdated(AppLanguage.ENGLISH_US, "en-voice", supportsHindi = false)
        vm.onVoicePackDeleted(VoiceInputLanguage.HINDI)
        advanceUntilIdle()
        assertEquals("Hindi model deleted.", vm.uiState.value.lastAnnouncement)
        assertEquals("Hindi model deleted.", emitted.last().speech)

        vm.onVoicePackDeleted(VoiceInputLanguage.ENGLISH)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.downloadedVoicePacks.isEmpty())
        assertEquals("English model deleted.", vm.uiState.value.lastAnnouncement)
        assertEquals("English model deleted.", emitted.last().speech)

        collector.cancel()
    }
}


