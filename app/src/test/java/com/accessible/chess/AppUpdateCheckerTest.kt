package com.accessible.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun validatesJsonVersionComparisonAndSafeUrls() {
        val validJson = """
            {
              "versionCode": 2,
              "versionName": "2.0",
              "whatsNew": "Faster engine\nand \"bug\" fixes",
              "downloadUrl": "https://example.com/accessible-chess-2.0.apk"
            }
        """.trimIndent()

        // Higher versionCode triggers UpdateAvailable with all parsed fields.
        val available = AppUpdateChecker.evaluateUpdate(validJson, installedVersionCode = 1L)
        assertTrue(available is UpdateCheckResult.UpdateAvailable)
        val info = (available as UpdateCheckResult.UpdateAvailable).info
        assertEquals(2L, info.versionCode)
        assertEquals("2.0", info.versionName)
        assertEquals("Faster engine\nand \"bug\" fixes", info.whatsNew)
        assertEquals("https://example.com/accessible-chess-2.0.apk", info.downloadUrl)

        // Equal or lower versionCode reports UpToDate.
        assertEquals(UpdateCheckResult.UpToDate, AppUpdateChecker.evaluateUpdate(validJson, installedVersionCode = 2L))
        assertEquals(UpdateCheckResult.UpToDate, AppUpdateChecker.evaluateUpdate(validJson, installedVersionCode = 5L))

        // Invalid JSON, missing fields, non-integer versionCode, or unsafe URL schemes return Failed.
        assertEquals(UpdateCheckResult.Failed, AppUpdateChecker.evaluateUpdate("not json", 1L))
        assertEquals(
            UpdateCheckResult.Failed,
            AppUpdateChecker.evaluateUpdate(
                """{"versionCode":"2","versionName":"2.0","downloadUrl":"https://example.com/a.apk"}""",
                1L
            )
        )
        assertEquals(
            UpdateCheckResult.Failed,
            AppUpdateChecker.evaluateUpdate(
                """{"versionCode":2.5,"versionName":"2.0","downloadUrl":"https://example.com/a.apk"}""",
                1L
            )
        )
        assertEquals(
            UpdateCheckResult.Failed,
            AppUpdateChecker.evaluateUpdate(
                """{"versionCode":2,"versionName":"2.0","downloadUrl":"javascript:alert(1)"}""",
                1L
            )
        )
        assertEquals(
            UpdateCheckResult.Failed,
            AppUpdateChecker.evaluateUpdate(
                """{"versionCode":2,"versionName":"2.0","downloadUrl":"file:///sdcard/app.apk"}""",
                1L
            )
        )
        assertEquals(
            UpdateCheckResult.Failed,
            AppUpdateChecker.evaluateUpdate(
                """{"versionCode":0,"versionName":"2.0","downloadUrl":"https://example.com/a.apk"}""",
                1L
            )
        )
        assertFalse(AppUpdateChecker.isSafeHttpUrl("intent://download#Intent;end"))
        assertTrue(AppUpdateChecker.isSafeHttpUrl(AppUpdateChecker.UPDATE_JSON_URL))
    }

    @Test
    fun parsesWhatsNewIntoIndividualSwipeableListItems() {
        val multilineJson = """
            {
              "versionCode": 8,
              "versionName": "1.8",
              "whatsNew": "New game button removed from every screen.\nA sound preview now turns the background music off while it plays.\n\nEnglish voices limited to US, UK and India, matching the chosen variant.\nEnglish grammar and tense fixed in announcements.\nWhat's new now shown as a list, one change per swipe.",
              "downloadUrl": "https://example.com/accessible-chess-1.8.apk"
            }
        """.trimIndent()

        val result = AppUpdateChecker.evaluateUpdate(multilineJson, installedVersionCode = 7L)
        assertTrue(result is UpdateCheckResult.UpdateAvailable)
        val info = (result as UpdateCheckResult.UpdateAvailable).info
        assertEquals(
            listOf(
                "New game button removed from every screen.",
                "A sound preview now turns the background music off while it plays.",
                "English voices limited to US, UK and India, matching the chosen variant.",
                "English grammar and tense fixed in announcements.",
                "What's new now shown as a list, one change per swipe."
            ),
            info.whatsNewItems
        )

        // Also supports whatsNew provided as a JSON array of strings.
        val arrayJson = """
            {
              "versionCode": 8,
              "versionName": "1.8",
              "whatsNew": ["First change.", "Second change."],
              "downloadUrl": "https://example.com/accessible-chess-1.8.apk"
            }
        """.trimIndent()
        val arrayResult = AppUpdateChecker.evaluateUpdate(arrayJson, installedVersionCode = 7L)
        assertTrue(arrayResult is UpdateCheckResult.UpdateAvailable)
        assertEquals(
            listOf("First change.", "Second change."),
            (arrayResult as UpdateCheckResult.UpdateAvailable).info.whatsNewItems
        )
    }
}
