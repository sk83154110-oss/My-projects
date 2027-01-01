package com.accessible.chess

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.io.path.createTempDirectory

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LeelaEngineTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        LeelaEngine.resetForTest()
    }

    @Test
    fun leelaStrengthMapsLevelsToNodesAndFixedMoveTime() {
        assertEquals(1, LeelaStrength.nodesForLevel(1))
        assertEquals(10, LeelaStrength.nodesForLevel(2))
        assertEquals(100, LeelaStrength.nodesForLevel(3))
        assertEquals(1000, LeelaStrength.nodesForLevel(4))
        assertEquals(1000L, LeelaStrength.MOVE_TIME_MS)
        assertEquals(1, LeelaStrength.normalize(0))
        assertEquals(4, LeelaStrength.normalize(99))
    }

    @Test
    fun leelaStringsAndLicenceMatchStockfishAndMaiaStyle() {
        val expectedSummary =
            "Neural network that learned by playing itself. Strong, positional, and human-like, unlike Stockfish."
        assertEquals(
            "Leela Chess Zero, GPLv3 licence, lczero.org",
            ChessStrings.LEELA_LICENCE_LINE
        )
        assertEquals("Leela Chess Zero", ChessStrings.engineName(EngineChoice.LEELA, AppLanguage.ENGLISH_US))
        assertEquals("Leela Chess Zero", ChessStrings.engineName(EngineChoice.LEELA, AppLanguage.HINDI))
        assertEquals(expectedSummary, ChessStrings.engineSummary(EngineChoice.LEELA, AppLanguage.ENGLISH_US))
        assertEquals(expectedSummary, ChessStrings.engineSummary(EngineChoice.LEELA, AppLanguage.HINDI))
        assertFalse(expectedSummary.contains("MB", ignoreCase = true))
        assertFalse(expectedSummary.contains("download", ignoreCase = true))
        assertEquals(
            "Level 3, 100 nodes, 1000 ms",
            ChessStrings.leelaLevelValueText(3, AppLanguage.ENGLISH_US)
        )
        assertEquals(
            "स्तर 3, 100 नोड, 1000 मिलीसेकंड",
            ChessStrings.leelaLevelValueText(3, AppLanguage.HINDI)
        )
        assertEquals(
            "https://storage.lczero.org/files/networks-contrib/t1-256x10-distilled-swa-2432500.pb.gz",
            LeelaNetworkStore.NETWORK_URL
        )
    }

    @Test
    fun leelaInitUsesNativeLibraryDirLibLc0So() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        LeelaEngine.init(context)
        assertEquals(
            context.applicationInfo.nativeLibraryDir + "/liblc0.so",
            LeelaEngine.resolvedBinaryPath()
        )
    }

    @Test
    fun leelaUciHandshakeConfiguresNetworkRunsNodeLimitedSearchAndQuits() {
        val tempDir = createTempDirectory("leela-uci-test").toFile()
        try {
            val fakeBinaryPath = "/fake/liblc0.so"
            val fakeNetwork = File(tempDir, LeelaNetworkStore.NETWORK_FILE_NAME).apply {
                writeBytes(byteArrayOf(4, 5, 6))
            }
            val written = CopyOnWriteArrayList<String>()
            var startedBinaryPath: String? = null
            val fakeSession = FakeLeelaSession(written)

            LeelaEngine.resetForTest(
                testBinaryPath = fakeBinaryPath,
                testNetworkFile = fakeNetwork,
                timeoutMs = 1_000L,
                handshakeTimeoutMs = 1_000L,
                factory = { binaryPath, _ ->
                    startedBinaryPath = binaryPath
                    fakeSession
                }
            )

            val state = ChessEngine.initialState()
            val selection = LeelaMoveEngine.chooseMoveVsComputerWithFallback(
                state = state,
                difficulty = AiDifficulty.EASY,
                leelaLevel = 3
            )

            assertFalse(selection.usedLeelaFallback)
            assertEquals(fakeBinaryPath, startedBinaryPath)
            assertNotNull(selection.move)
            val expectedMove = ChessEngine.findLegalMoveForUci(state, "e2e4")
            assertEquals(expectedMove?.from, selection.move?.from)
            assertEquals(expectedMove?.to, selection.move?.to)
            assertTrue(written.contains("uci"))
            assertTrue(written.contains("setoption name WeightsFile value ${fakeNetwork.absolutePath}"))
            assertTrue(written.contains("isready"))
            assertTrue(written.contains("position fen ${state.toFen()}"))
            assertTrue(written.contains("go nodes 100 movetime 1000"))

            LeelaEngine.shutdown()
            assertTrue(written.contains("quit"))
            assertTrue(fakeSession.destroyed)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun engineSettingsShowsLeelaChoiceLicenceLevelAndDownloadProgress() {
        composeRule.setContent {
            EngineSettingsScreen(
                selectedEngine = EngineChoice.LEELA,
                separateEnginesEnabled = false,
                selectedWhiteEngine = EngineChoice.LEELA,
                selectedBlackEngine = EngineChoice.LEELA,
                whiteLeelaLevel = 2,
                blackLeelaLevel = 4,
                leelaNetworkInstalled = false,
                leelaDownload = LeelaDownloadState(progress = 0.4f),
                language = AppLanguage.ENGLISH_US,
                onSelectEngine = {},
                onToggleSeparateEngines = {},
                onSelectWhiteEngine = {},
                onSelectBlackEngine = {},
                onBack = {}
            )
        }

        composeRule.onNodeWithTag("engine_single_description")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("Neural network that learned by playing itself. Strong, positional, and human-like, unlike Stockfish.")

        composeRule.onNodeWithTag("engine_leela_licence")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("Leela Chess Zero, GPLv3 licence, lczero.org")

        composeRule.onNodeWithTag("engine_white_leela_level_slider")
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.onNodeWithTag("engine_black_leela_level_slider")
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.onNodeWithTag("engine_leela_network_status")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("Downloading Leela network, 40%")

        composeRule.onNodeWithTag("engine_leela_network_progress")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun setupScreensExposeLeelaEngineChoiceInBothLanguages() {
        var pickedSetupEngine: EngineChoice? = null
        composeRule.setContent {
            VsComputerSetupScreen(
                selectedColor = PieceColor.WHITE,
                selectedDifficulty = AiDifficulty.MEDIUM,
                effectiveOpponentEngine = EngineChoice.CLASSIC,
                selectedLanguage = AppLanguage.HINDI,
                onSelectColor = {},
                onSelectEngine = { pickedSetupEngine = it },
                onSelectDifficulty = {},
                onStart = {},
                onBack = {}
            )
        }

        composeRule.onNodeWithTag("setup_engine_dropdown")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("setup_engine_leela")
            .performClick()
        assertEquals(EngineChoice.LEELA, pickedSetupEngine)
    }

    private class FakeLeelaSession(
        private val written: MutableList<String>
    ) : UciProcessSession {
        private val responses = LinkedBlockingQueue<String>()

        @Volatile
        private var alive = true

        @Volatile
        var destroyed = false
            private set

        override val isAlive: Boolean
            get() = alive

        override fun writeLine(line: String) {
            written += line
            when {
                line == "uci" -> responses.offer("uciok")
                line == "isready" -> responses.offer("readyok")
                line.startsWith("go ") -> responses.offer("bestmove e2e4")
                line == "quit" -> alive = false
            }
        }

        override fun readLine(timeoutMs: Long): String? =
            responses.poll(timeoutMs, TimeUnit.MILLISECONDS)

        override fun destroy() {
            alive = false
            destroyed = true
        }
    }
}
