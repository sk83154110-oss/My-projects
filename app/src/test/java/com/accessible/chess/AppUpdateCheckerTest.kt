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
}
