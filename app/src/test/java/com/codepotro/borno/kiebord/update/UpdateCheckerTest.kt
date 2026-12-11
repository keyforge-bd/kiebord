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
    fun parseTestChannelJson_valid() {
        val info = UpdateChecker.parseTestChannelJson(
            """{"versionCode":90,"versionName":"0.3.30","apkName":"Kiebord-0-3-30.apk","sizeBytes":34944049}"""
        )
        assertEquals(90, info?.versionCode)
        assertEquals("0.3.30", info?.versionName)
        assertEquals(true, info?.isTest)
        assertEquals(
            "https://github.com/keyforge-bd/kiebord-releases/releases/download/" +
                "test-channel/Kiebord-0-3-30.apk",
            info?.apkUrl
        )
    }

    @Test
    fun parseTestChannelJson_rejectsTamperedOrBroken() {
        // APK name must be the constructed dash name for the version.
        assertNull(UpdateChecker.parseTestChannelJson(
            """{"versionCode":90,"versionName":"0.3.30","apkName":"evil.apk"}"""))
        assertNull(UpdateChecker.parseTestChannelJson(
            """{"versionCode":0,"versionName":"0.3.30","apkName":"Kiebord-0-3-30.apk"}"""))
        assertNull(UpdateChecker.parseTestChannelJson("not json"))
        assertNull(UpdateChecker.parseTestChannelJson("{}"))
    }

    @Test
    fun parseTestChannelJson_rejectsOverflowingVersionCode() {
        // 4294970295 wrapped to 999 via Long.toInt() before the fix.
        assertNull(UpdateChecker.parseTestChannelJson(
            """{"versionCode":4294970295,"versionName":"0.3.30","apkName":"Kiebord-0-3-30.apk"}"""))
    }

    @Test
    fun pickNewer_testOnlyWhenStrictlyNewer() {
        fun rel(code: Int, test: Boolean) = UpdateChecker.ReleaseInfo(
            code, "0.3.$code", "https://example.invalid/x.apk",
            "Kiebord-0-3-$code.apk", -1L, "", test
        )
        assertEquals(90, UpdateChecker.pickNewer(rel(88, false), rel(90, true))?.versionCode)
        assertEquals(false, UpdateChecker.pickNewer(rel(90, false), rel(90, true))?.isTest)
        assertEquals(90, UpdateChecker.pickNewer(rel(90, false), rel(89, true))?.versionCode)
        assertEquals(90, UpdateChecker.pickNewer(null, rel(90, true))?.versionCode)
        assertEquals(88, UpdateChecker.pickNewer(rel(88, false), null)?.versionCode)
        assertNull(UpdateChecker.pickNewer(null, null))
    }

    @Test
    fun parseReleaseAtom_ignoresTestChannelEntry() {
        // The fixed test-channel prerelease sits in the same atom feed;
        // its tag must never be picked as a public update (this is what
        // keeps test builds away from public users, old updaters too).
        val xml = """
            <feed>
              <entry><link href="https://github.com/keyforge-bd/kiebord-releases/releases/tag/test-channel"/></entry>
              <entry><link href="https://github.com/keyforge-bd/kiebord-releases/releases/tag/v88-0.3.28"/></entry>
            </feed>
        """.trimIndent()
        val info = UpdateChecker.parseReleaseAtom(xml)
        assertEquals(88, info?.versionCode)
        assertEquals(false, info?.isTest)
    }

    @Test
    fun notifyOncePerNewVersion() {
        assertTrue(UpdateNotification.shouldNotify(73, 74, 0))
        assertFalse(UpdateNotification.shouldNotify(73, 74, 74))
        assertTrue(UpdateNotification.shouldNotify(73, 75, 74))
        assertFalse(UpdateNotification.shouldNotify(74, 74, 0))
    }
}
