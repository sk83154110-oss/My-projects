package com.accessible.chess

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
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
    fun leelaStrengthMapsLevelsToNodesAndPerLevelMoveTime() {
        assertEquals(10, LeelaStrength.nodesForLevel(1))
        assertEquals(100, LeelaStrength.nodesForLevel(2))
        assertEquals(1000, LeelaStrength.nodesForLevel(3))
        assertEquals(10000, LeelaStrength.nodesForLevel(4))
        assertEquals(1000L, LeelaStrength.moveTimeMsForLevel(1))
        assertEquals(1000L, LeelaStrength.moveTimeMsForLevel(2))
        assertEquals(2000L, LeelaStrength.moveTimeMsForLevel(3))
        assertEquals(4000L, LeelaStrength.moveTimeMsForLevel(4))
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
        assertEquals("Black Leela level", ChessStrings.leelaLevelHeading("black", AppLanguage.ENGLISH_US))
        assertEquals("Black Leela level", ChessStrings.leelaLevelHeading("black", AppLanguage.HINDI))
        assertEquals("White Leela level", ChessStrings.leelaLevelHeading("white", AppLanguage.HINDI))
        assertEquals(
            "Level 1, 10 nodes, 1000 ms",
            ChessStrings.leelaLevelValueText(1, AppLanguage.HINDI)
        )
        assertEquals(
            "Level 3, 1000 nodes, 2000 ms",
            ChessStrings.leelaLevelValueText(3, AppLanguage.ENGLISH_US)
        )
        assertEquals(
            "Level 3, 1000 nodes, 2000 ms",
            ChessStrings.leelaLevelValueText(3, AppLanguage.HINDI)
        )
        assertEquals(
            "Level 4, 10000 nodes, 4000 ms",
            ChessStrings.leelaLevelValueText(4, AppLanguage.HINDI)
        )
        assertEquals(
            "https://storage.lczero.org/files/networks-contrib/t1-256x10-distilled-swa-2432500.pb.gz",
            LeelaNetwork.SMALL.url
        )
    }

    @Test
    fun allSevenLeelaNetworksMatchExactOrderDescriptionsAndUrls() {
        val expected = listOf(
            "Small, about 1.6 GB memory, fastest and lightest, works on most phones" to
                "https://storage.lczero.org/files/networks-contrib/t1-256x10-distilled-swa-2432500.pb.gz",
            "Medium, about 1.8 GB memory, stronger than Small, still fine on a phone" to
                "https://storage.lczero.org/files/networks-contrib/t1-512x15x8h-distilled-swa-3395000.pb.gz",
            "Medium 2, about 1.8 GB memory, a little stronger than Medium, similar memory" to
                "https://storage.lczero.org/files/networks-contrib/big-transformers/t3-512x15x16h-distill2-swa-03477500.pb.gz",
            "Large, about 2.4 GB memory, strong play, needs a phone with plenty of memory" to
                "https://storage.lczero.org/files/768x15x24h-t82-swa-7464000.pb.gz",
            "Large 2, about 2.6 GB memory, a bit stronger than Large, similar memory" to
                "https://storage.lczero.org/files/networks-contrib/BT3-768x15x24h-swa-2790000.pb.gz",
            "Very large, about 4 GB memory, strongest play, needs a lot of memory" to
                "https://storage.lczero.org/files/networks-contrib/big-transformers/BT4-1024x15x32h-swa-6147500.pb.gz",
            "Very large 2, about 4 GB memory, strongest play, needs a lot of memory" to
                "https://storage.lczero.org/files/networks-contrib/BT4-1024x15x32h-swa-6147500-policytune-332.pb.gz"
        )
        val expectedSizesMb = listOf(37, 143, 148, 162, 182, 320, 365)
        assertEquals(7, LeelaNetwork.entries.size)
        expected.forEachIndexed { index, (rowLine, url) ->
            val network = LeelaNetwork.entries[index]
            assertEquals("Row $index mismatch", rowLine, network.rowLine)
            assertEquals("Size $index mismatch", expectedSizesMb[index], network.sizeMb)
            assertEquals("URL $index mismatch", url, network.url)
        }
        assertEquals(LeelaNetwork.SMALL, LeelaNetwork.DEFAULT)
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
            val fakeNetwork = File(tempDir, LeelaNetwork.SMALL.fileName).apply {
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
            assertTrue(written.contains("go nodes 1000 movetime 2000"))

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
                leelaDownload = LeelaDownloadState(LeelaNetwork.SMALL, progress = 0.4f),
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
            .assertTextEquals("Downloading Leela Small network, 40%")

        composeRule.onNodeWithTag("engine_leela_network_progress")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun leelaNetworkScreenShowsRadioRowsAndAdjacentDownloadDeleteButtons() {
        var tappedNetwork: LeelaNetwork? = null
        var downloadedRequested: LeelaNetwork? = null
        var deletedNetwork: LeelaNetwork? = null
        composeRule.setContent {
            LeelaNetworkScreen(
                downloadedNetworks = setOf(LeelaNetwork.SMALL, LeelaNetwork.LARGE),
                activeNetworkId = LeelaNetwork.SMALL.id,
                download = null,
                language = AppLanguage.ENGLISH_US,
                onSelectNetwork = { tappedNetwork = it },
                onDownloadNetwork = { downloadedRequested = it },
                onDeleteNetwork = { deletedNetwork = it },
                onCancelDownload = {},
                onBack = {}
            )
        }

        composeRule.onNodeWithTag("leela_network_warning_heading")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("Some models may not run on your phone. It depends on RAM and storage.")

        composeRule.onNodeWithTag("leela_network_${LeelaNetwork.SMALL.id}")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("Leela Chess Small, 37 MB, downloaded")

        composeRule.onNodeWithTag("leela_network_delete_${LeelaNetwork.SMALL.id}")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("Delete model")
            .performClick()
        assertEquals(LeelaNetwork.SMALL, deletedNetwork)

        composeRule.onNodeWithTag("leela_network_${LeelaNetwork.MEDIUM.id}")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("Leela Chess Medium, 143 MB, available to download")

        composeRule.onNodeWithTag("leela_network_download_${LeelaNetwork.MEDIUM.id}")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("Download model")
            .performClick()
        assertEquals(LeelaNetwork.MEDIUM, downloadedRequested)

        composeRule.onNodeWithTag("leela_network_${LeelaNetwork.LARGE.id}")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("Leela Chess Large, 162 MB, downloaded")

        composeRule.onNodeWithTag("leela_network_${LeelaNetwork.VERY_LARGE_2.id}")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("Leela Chess Very large 2, 365 MB, available to download")
            .performClick()

        assertEquals(LeelaNetwork.VERY_LARGE_2, tappedNetwork)
    }

    @Test
    fun leelaNetworkScreenShowsInlineProgressWhileDownloading() {
        composeRule.setContent {
            LeelaNetworkScreen(
                downloadedNetworks = setOf(LeelaNetwork.SMALL),
                activeNetworkId = LeelaNetwork.SMALL.id,
                download = LeelaDownloadState(LeelaNetwork.MEDIUM, progress = 0.65f),
                language = AppLanguage.ENGLISH_US,
                onSelectNetwork = {},
                onCancelDownload = {},
                onBack = {}
            )
        }

        composeRule.onNodeWithTag("leela_network_${LeelaNetwork.MEDIUM.id}")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("Leela Chess Medium, 143 MB, downloading 65%")

        composeRule.onNodeWithTag("leela_network_progress_${LeelaNetwork.MEDIUM.id}")
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.onNodeWithTag("leela_network_cancel")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun deleteLeelaNetworkRemovesFileAndMarksRowAvailableToDownload() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = LeelaNetworkStore(context)
        val mediumFile = store.networkFile(LeelaNetwork.MEDIUM).apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(1, 2, 3))
        }
        try {
            assertTrue(store.isInstalled(LeelaNetwork.MEDIUM))
            val vm = ChessViewModel()
            vm.updateDownloadedLeelaNetworks(setOf(LeelaNetwork.MEDIUM))
            vm.selectLeelaNetwork(LeelaNetwork.MEDIUM)
            assertEquals(setOf(LeelaNetwork.MEDIUM), vm.uiState.value.downloadedLeelaNetworks)

            store.delete(LeelaNetwork.MEDIUM)
            assertFalse(mediumFile.exists())
            assertFalse(store.isInstalled(LeelaNetwork.MEDIUM))
            vm.onLeelaNetworkDeleted(LeelaNetwork.MEDIUM, nextInUse = null)
            assertFalse(LeelaNetwork.MEDIUM in vm.uiState.value.downloadedLeelaNetworks)
            assertFalse(vm.uiState.value.leelaNetworkInstalled)
        } finally {
            store.delete(LeelaNetwork.MEDIUM)
        }
    }

    @Test
    fun appUpdateCheckerAppendsTimestampCacheBusterToUrl() {
        assertEquals(
            "${AppUpdateChecker.UPDATE_JSON_URL}?t=1700000000123",
            AppUpdateChecker.appendCacheBuster(AppUpdateChecker.UPDATE_JSON_URL, 1700000000123L)
        )
        assertEquals(
            "https://example.com/version.json?foo=1&t=42",
            AppUpdateChecker.appendCacheBuster("https://example.com/version.json?foo=1", 42L)
        )
    }

    @Test
    fun leelaSetActiveNetworkResetsSessionAndSwitchesCurrentNetwork() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val leelaDir = File(context.filesDir, "leela").apply { mkdirs() }
        val smallFile = File(leelaDir, LeelaNetwork.SMALL.fileName).apply { writeBytes(byteArrayOf(1)) }
        val mediumFile = File(leelaDir, LeelaNetwork.MEDIUM.fileName).apply { writeBytes(byteArrayOf(2)) }
        try {
            val written = CopyOnWriteArrayList<String>()
            val firstSession = FakeLeelaSession(written)
            val secondSession = FakeLeelaSession(written)
            var sessionCount = 0

            LeelaEngine.init(context)
            LeelaEngine.resetForTest(
                testBinaryPath = "/fake/liblc0.so",
                testNetworkFile = smallFile,
                timeoutMs = 1_000L,
                handshakeTimeoutMs = 1_000L,
                factory = { _, _ ->
                    sessionCount += 1
                    if (sessionCount == 1) firstSession else secondSession
                }
            )
            LeelaEngine.init(context)
            LeelaEngine.setActiveNetwork(LeelaNetwork.SMALL)
            assertTrue(LeelaEngine.ensureStarted())
            assertEquals(LeelaNetwork.SMALL, LeelaEngine.currentNetwork())

            LeelaEngine.setActiveNetwork(LeelaNetwork.MEDIUM)
            assertTrue(firstSession.destroyed)
            assertEquals(LeelaNetwork.MEDIUM, LeelaEngine.currentNetwork())
            assertTrue(LeelaEngine.ensureStarted())
            assertTrue(written.contains("setoption name WeightsFile value ${mediumFile.absolutePath}"))
        } finally {
            smallFile.delete()
            mediumFile.delete()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun manualUpdateCheckAlwaysOpensDialogEvenWhenAlreadyShown() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(testDispatcher)
        try {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val prefs = context.getSharedPreferences("accessible_chess_settings", Context.MODE_PRIVATE)
            prefs.edit().clear().commit()
            val storage = SettingsStorage(context)
            val v51 = AppUpdateInfo(
                versionCode = 51L,
                versionName = "1.51",
                whatsNew = "Check for Update now always opens the update dialog",
                downloadUrl = "https://example.com/app-debug.apk"
            )
            storage.saveLastShownUpdateVersionCode(51L)

            val launchVm = ChessViewModel(
                computeDispatcher = testDispatcher,
                aiDelayMs = 0L,
                demoMoveIntervalOverrideMs = 10L,
                updateChecker = { UpdateCheckResult.UpdateAvailable(v51) },
                initialSettingsStorage = storage
            )
            launchVm.checkForUpdatesOnLaunch(installedVersionCode = 50L)
            advanceUntilIdle()
            assertNull(launchVm.uiState.value.availableUpdate)

            val manualVm = ChessViewModel(
                computeDispatcher = testDispatcher,
                aiDelayMs = 0L,
                demoMoveIntervalOverrideMs = 10L,
                updateChecker = { UpdateCheckResult.UpdateAvailable(v51) },
                initialSettingsStorage = storage
            )
            manualVm.checkForUpdatesManually(installedVersionCode = 50L)
            advanceUntilIdle()
            assertEquals(v51, manualVm.uiState.value.availableUpdate)
        } finally {
            Dispatchers.resetMain()
        }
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
