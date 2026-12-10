package com.codepotro.borno.kiebord.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun parseTag_valid() {
        assertEquals(48 to "0.3.6-screenshot.19", UpdateChecker.parseTag("v48-0.3.6-screenshot.19"))
        assertEquals(1 to "1.0", UpdateChecker.parseTag("v1-1.0"))
        assertEquals(100 to "2.0-beta.1", UpdateChecker.parseTag("  v100-2.0-beta.1  "))
    }

    @Test
    fun parseTag_invalid() {
        assertNull(UpdateChecker.parseTag("0.3.6"))
        assertNull(UpdateChecker.parseTag("v48"))
        assertNull(UpdateChecker.parseTag("v-1.0"))
        assertNull(UpdateChecker.parseTag("vabc-1.0"))
        assertNull(UpdateChecker.parseTag(""))
    }

    @Test
    fun apkFileName_singleDotBeforeApk() {
        // Only one dot in the whole name: the one before "apk", so Android
        // file managers always see an installable .apk (no manual rename).
        assertEquals("Kiebord-0-3-6-35.apk", UpdateChecker.apkFileName("0.3.6.35"))
        assertEquals("Kiebord-0-3-7.apk", UpdateChecker.apkFileName("0.3.7"))
        assertEquals(
            "Kiebord-0-3-6-screenshot-19.apk",
            UpdateChecker.apkFileName("0.3.6-screenshot.19")
        )
        assertEquals(1, UpdateChecker.apkFileName("0.3.6.35").count { it == '.' })
    }

    @Test
    fun isUpdateAvailable_onlyWhenNewer() {
        assertTrue(UpdateChecker.isUpdateAvailable(47, 48))
        assertFalse(UpdateChecker.isUpdateAvailable(48, 48))
        assertFalse(UpdateChecker.isUpdateAvailable(49, 48))
    }

    @Test
    fun shouldAutoCheck_dailyThrottle() {
        val day = UpdateChecker.AUTO_CHECK_INTERVAL_MS
        assertTrue(UpdateChecker.shouldAutoCheck(nowMs = 1_000_000L, lastCheckMs = 0L))
        assertFalse(UpdateChecker.shouldAutoCheck(nowMs = 1_000_000L + day - 1, lastCheckMs = 1_000_000L))
        assertTrue(UpdateChecker.shouldAutoCheck(nowMs = 1_000_000L + day, lastCheckMs = 1_000_000L))
        assertTrue(UpdateChecker.shouldAutoCheck(nowMs = 1_000_000L + day * 7, lastCheckMs = 1_000_000L))
    }

    @Test
    fun notifyOncePerNewVersion() {
        assertTrue(UpdateNotification.shouldNotify(73, 74, 0))
        assertFalse(UpdateNotification.shouldNotify(73, 74, 74))
        assertTrue(UpdateNotification.shouldNotify(73, 75, 74))
        assertFalse(UpdateNotification.shouldNotify(74, 74, 0))
    }
}
