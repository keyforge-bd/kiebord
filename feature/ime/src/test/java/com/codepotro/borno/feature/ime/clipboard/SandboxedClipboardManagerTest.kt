package com.codepotro.borno.feature.ime.clipboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SandboxedClipboardManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun testAddClipAndQuickPaste() {
        val manager = SandboxedClipboardManager(filesDir = tempFolder.root)

        val entry = manager.addClip("First clip", notifyQuickPaste = true)
        assertNotNull(entry)
        assertEquals(1, manager.clips.size)
        assertEquals("First clip", manager.clips[0].text)
        assertEquals(entry, manager.quickPasteClip)

        // Adding second clip
        val entry2 = manager.addClip("Second clip", notifyQuickPaste = true)
        assertEquals(2, manager.clips.size)
        assertEquals("Second clip", manager.clips[0].text)
        assertEquals("First clip", manager.clips[1].text)
        assertEquals(entry2, manager.quickPasteClip)
    }

    @Test
    fun testDeleteClipRemovesFromClipsAndClearsQuickPaste() {
        val manager = SandboxedClipboardManager(filesDir = tempFolder.root)

        val entry1 = manager.addClip("Clip 1", notifyQuickPaste = true)!!
        val entry2 = manager.addClip("Clip 2", notifyQuickPaste = true)!!

        assertEquals(2, manager.clips.size)
        assertEquals(entry2, manager.quickPasteClip)

        // Delete the latest copied clip
        manager.deleteClip(entry2)

        assertEquals(1, manager.clips.size)
        assertEquals(entry1.id, manager.clips[0].id)
        assertNull(manager.quickPasteClip)

        // Syncing must NOT resurrect the deleted clip
        manager.syncFromSystemClipboard()
        assertEquals(1, manager.clips.size)
        assertEquals("Clip 1", manager.clips[0].text)
    }

    @Test
    fun testDeleteClipsBatch() {
        val manager = SandboxedClipboardManager(filesDir = tempFolder.root)

        val entry1 = manager.addClip("Item 1")!!
        val entry2 = manager.addClip("Item 2")!!
        val entry3 = manager.addClip("Item 3")!!

        assertEquals(3, manager.clips.size)

        manager.deleteClips(listOf(entry1.id, entry3.id))
        assertEquals(1, manager.clips.size)
        assertEquals(entry2.id, manager.clips[0].id)
    }

    @Test
    fun testTogglePin() {
        val manager = SandboxedClipboardManager(filesDir = tempFolder.root)

        val entry = manager.addClip("Pinnable clip")!!
        assertFalse(manager.clips[0].isPinned)

        manager.togglePin(entry)
        assertTrue(manager.clips[0].isPinned)

        manager.togglePin(manager.clips[0])
        assertFalse(manager.clips[0].isPinned)
    }

    @Test
    fun testClearAllUnpinnedKeepsPinned() {
        val manager = SandboxedClipboardManager(filesDir = tempFolder.root)

        val entry1 = manager.addClip("Unpinned 1")!!
        val entry2 = manager.addClip("Pinned item")!!
        manager.togglePin(entry2)
        val entry3 = manager.addClip("Unpinned 2")!!

        assertEquals(3, manager.clips.size)

        manager.clearAllUnpinned()
        assertEquals(1, manager.clips.size)
        assertEquals("Pinned item", manager.clips[0].text)
        assertTrue(manager.clips[0].isPinned)
    }

    @Test
    fun testClearAll() {
        val manager = SandboxedClipboardManager(filesDir = tempFolder.root)

        manager.addClip("A")
        val b = manager.addClip("B")!!
        manager.togglePin(b)

        assertEquals(2, manager.clips.size)

        manager.clearAll()
        assertEquals(0, manager.clips.size)
        assertNull(manager.quickPasteClip)
    }

    @Test
    fun testDuplicateClipMovedToTop() {
        val manager = SandboxedClipboardManager(filesDir = tempFolder.root)

        manager.addClip("Alpha")
        manager.addClip("Beta")
        assertEquals(2, manager.clips.size)
        assertEquals("Beta", manager.clips[0].text)
        assertEquals("Alpha", manager.clips[1].text)

        // Adding "Alpha" again should move it to index 0
        manager.addClip("Alpha")
        assertEquals(2, manager.clips.size)
        assertEquals("Alpha", manager.clips[0].text)
        assertEquals("Beta", manager.clips[1].text)
    }

    @Test
    fun testPersistenceSaveAndReload() {
        val manager1 = SandboxedClipboardManager(filesDir = tempFolder.root)
        val entry1 = manager1.addClip("Saved clip 1")!!
        manager1.togglePin(entry1)
        manager1.addClip("Saved clip 2")

        // Wait/force synchronous write for test
        kotlinx.coroutines.runBlocking {
            manager1.saveClipsToDiskAwait()
        }

        // New instance loaded from same folder
        val manager2 = SandboxedClipboardManager(filesDir = tempFolder.root)
        assertEquals(2, manager2.clips.size)
        val loaded1 = manager2.clips.firstOrNull { it.text == "Saved clip 1" }
        assertNotNull(loaded1)
        assertTrue(loaded1!!.isPinned)

        val loaded2 = manager2.clips.firstOrNull { it.text == "Saved clip 2" }
        assertNotNull(loaded2)
        assertFalse(loaded2!!.isPinned)
    }

    @Test
    fun testUnpinnedClipsLimitIsEnforced() {
        val manager = SandboxedClipboardManager(filesDir = tempFolder.root)

        for (i in 1..55) {
            manager.addClip("Clip number $i")
        }

        val unpinned = manager.clips.filter { !it.isPinned }
        assertEquals(50, unpinned.size)
        assertEquals("Clip number 55", unpinned[0].text)
        assertEquals("Clip number 6", unpinned.last().text)
    }

    @Test
    fun testPurgeExpiredRecentClips() {
        val manager = SandboxedClipboardManager(filesDir = tempFolder.root)
        val now = System.currentTimeMillis()

        val freshClip = manager.addClip("Fresh clip")!!
        val oldClip = manager.addClip("Old clip")!!
        val pinnedOldClip = manager.addClip("Pinned old clip")!!
        manager.togglePin(pinnedOldClip)

        // Mock timestamps: 5 hours ago for old clips
        val fiveHoursAgo = now - (5 * 3600_000L)
        val idxOld = manager.clips.indexOfFirst { it.id == oldClip.id }
        manager.clips[idxOld] = manager.clips[idxOld].copy(timestamp = fiveHoursAgo)

        val idxPinned = manager.clips.indexOfFirst { it.id == pinnedOldClip.id }
        manager.clips[idxPinned] = manager.clips[idxPinned].copy(timestamp = fiveHoursAgo)

        assertEquals(3, manager.clips.size)

        // Purge clips older than 2 hours
        manager.purgeExpiredRecentClips(durationHours = 2)

        assertEquals(2, manager.clips.size)
        assertTrue(manager.clips.any { it.text == "Fresh clip" })
        assertTrue(manager.clips.any { it.text == "Pinned old clip" })
        assertFalse(manager.clips.any { it.text == "Old clip" })
    }

    @Test
    fun testMultipleRapidClipsAddedAndPreservedOrder() {
        val manager = SandboxedClipboardManager(filesDir = tempFolder.root)

        for (i in 1..10) {
            manager.addClip("Rapid clip $i", notifyQuickPaste = true)
        }

        assertEquals(10, manager.clips.size)
        assertEquals("Rapid clip 10", manager.clips[0].text)
        assertEquals("Rapid clip 1", manager.clips[9].text)
        assertEquals("Rapid clip 10", manager.quickPasteClip?.text)
    }

    @Test
    fun testRapidClipsConcurrentPersistenceSafety() = kotlinx.coroutines.runBlocking {
        val manager1 = SandboxedClipboardManager(filesDir = tempFolder.root)

        for (i in 1..20) {
            manager1.addClip("Item $i")
        }

        manager1.saveClipsToDiskAwait()

        val manager2 = SandboxedClipboardManager(filesDir = tempFolder.root)
        assertEquals(20, manager2.clips.size)
        assertEquals("Item 20", manager2.clips[0].text)
        assertEquals("Item 1", manager2.clips[19].text)
    }

    @Test
    fun testPurgeExpiredRecentClipsClearsExpiredQuickPasteClip() {
        val manager = SandboxedClipboardManager(filesDir = tempFolder.root)
        val threeHoursAgo = System.currentTimeMillis() - (3 * 3600_000L)

        val expired = manager.addClip("Expired quick paste", notifyQuickPaste = true, timestamp = threeHoursAgo)!!
        assertEquals(expired.id, manager.quickPasteClip?.id)

        manager.purgeExpiredRecentClips(durationHours = 1)

        assertTrue(manager.clips.isEmpty())
        assertEquals(null, manager.quickPasteClip)
    }

    @Test
    fun testUpdateAutoDeletePolicyPurgesImmediatelyAndPersistsInMemory() {
        val manager = SandboxedClipboardManager(filesDir = tempFolder.root)
        val now = System.currentTimeMillis()

        manager.addClip("Old unpinned", timestamp = now - (4 * 3600_000L))
        val pinnedOld = manager.addClip("Old pinned", timestamp = now - (4 * 3600_000L))!!
        manager.togglePin(pinnedOld)
        manager.addClip("Recent unpinned", timestamp = now - (30 * 60_000L))

        manager.updateAutoDeletePolicy(enabled = true, durationHours = 2)

        assertEquals(2, manager.clips.size)
        assertFalse(manager.clips.any { it.text == "Old unpinned" })
        assertTrue(manager.clips.any { it.text == "Old pinned" })
        assertTrue(manager.clips.any { it.text == "Recent unpinned" })

        // Subsequent purgeExpiredClips uses the live in-memory policy
        manager.addClip("Another old clip", timestamp = now - (3 * 3600_000L))
        manager.purgeExpiredClips()
        assertFalse(manager.clips.any { it.text == "Another old clip" })
    }

    @Test
    fun testAddClipOverLoadCapRejected() {
        // Bug hunt 2026-12-11: >100k clip showed in history then
        // silently vanished on restart (load cap).
        val manager = SandboxedClipboardManager(filesDir = tempFolder.root)
        assertNull(manager.addClip("x".repeat(100_001)))
        assertTrue(manager.clips.isEmpty())
        assertNotNull(manager.addClip("x".repeat(100_000)))
    }

    @Test
    fun testTogglePinCap() {
        // Pinning past the import/load pinned cap silently dropped
        // the oldest pinned clip on restart.
        val manager = SandboxedClipboardManager(filesDir = tempFolder.root)
        var last: ClipboardEntry? = null
        for (i in 1..201) {
            last = manager.addClip("clip $i", notifyQuickPaste = false)!!
            manager.togglePin(last)
        }
        assertEquals(200, manager.clips.count { it.isPinned })
        assertFalse(manager.clips.first { it.id == last!!.id }.isPinned)
    }

    @Test
    fun testOversizedHistoryFileQuarantinedNotOverwritten() {
        // Oversized file used to load as empty, then the next save
        // overwrote the whole history permanently.
        val storage = java.io.File(tempFolder.root, "kiebord_clipboard_v1.json")
        storage.writeBytes(ByteArray(20 * 1024 * 1024 + 1))
        val manager = SandboxedClipboardManager(filesDir = tempFolder.root)
        assertTrue(manager.clips.isEmpty())
        assertFalse(storage.exists())
        // Fixed quarantine name: backup rules cannot wildcard,
        // so the timestamped name escaped backup exclusions.
        assertTrue(
            java.io.File(tempFolder.root, "kiebord_clipboard_v1.quarantine")
                .exists()
        )
        // Clear-all must not leave quarantined history on disk.
        manager.clearAll()
        assertFalse(
            java.io.File(tempFolder.root, "kiebord_clipboard_v1.quarantine")
                .exists()
        )
    }

    @Test
    fun testMaskedSensitiveAndOtp() {
        val manager = SandboxedClipboardManager(filesDir = tempFolder.root)
        val api = manager.addClip("AIzaSyDUMMYKEY1234567890abcd", notifyQuickPaste = true)!!
        assertTrue(api.isSensitive)
        assertEquals("AIz••••bcd", api.displayText)
        assertEquals(api, manager.quickPasteClip)
        manager.togglePin(api)
        assertFalse(manager.clips.first { it.id == api.id }.isPinned)
        val otp = manager.addClip("482913", notifyQuickPaste = false)!!
        assertTrue(otp.isOtp)
        assertEquals("48••••13", otp.displayText)
        assertEquals("4••••3", ClipboardEntry.maskSensitive("4823"))
        // Session-only: a fresh manager (restart) must not reload them.
        Thread.sleep(300)
        val manager2 = SandboxedClipboardManager(filesDir = tempFolder.root)
        assertTrue(manager2.clips.none { it.isSensitive || it.isOtp })
        val file = java.io.File(tempFolder.root, "kiebord_clipboard_v1.json")
        if (file.exists()) assertFalse(file.readText().contains("482913"))
    }

    @Test
    fun testCaptureSuppressedStillBlocksSensitive() {
        val manager = SandboxedClipboardManager(filesDir = tempFolder.root)
        manager.captureSuppressed = true
        assertNull(manager.addClip("AIzaSyDUMMYKEY1234567890abcd"))
        assertTrue(manager.clips.isEmpty())
    }

    @Test
    fun testShortMaskRevealsNothingAndSensitiveRecopyUnpins() {
        // 1-2 char secrets: first+last masking revealed them whole.
        assertEquals("••••", ClipboardEntry.maskSensitive("a"))
        assertEquals("••••", ClipboardEntry.maskSensitive("ab"))
        val manager = SandboxedClipboardManager(filesDir = tempFolder.root)
        val entry = manager.addClip("hunter2-example", notifyQuickPaste = false)!!
        manager.togglePin(entry)
        assertTrue(manager.clips.first().isPinned)
        // Same text later copied as sensitive: pin must drop, or it
        // could never be unpinned/trimmed (togglePin refuses).
        val recopied = manager.addClip(
            "hunter2-example", notifyQuickPaste = false, sensitive = true
        )!!
        assertTrue(recopied.isSensitive)
        assertFalse(manager.clips.first { it.id == recopied.id }.isPinned)
    }

    @Test
    fun testLabelledAndSpacedOtpAreSessionOnlyAndUnpinnable() {
        // Whole SMS line / spaced code used to sit unmasked in
        // plaintext history + backup with no expiry, and a pure
        // OTP could be pinned yet vanished on restart.
        val manager = SandboxedClipboardManager(filesDir = tempFolder.root)
        val labelled = manager.addClip(
            "482913 is your OTP", notifyQuickPaste = false
        )!!
        assertTrue(labelled.isOtp)
        manager.togglePin(labelled)
        assertFalse(manager.clips.first { it.id == labelled.id }.isPinned)
        val spaced = manager.addClip("123 456", notifyQuickPaste = false)!!
        assertTrue(spaced.isOtp)
        // Keyword-less numbers stay normal clips.
        val order = manager.addClip(
            "Order 482913 confirmed", notifyQuickPaste = false
        )!!
        assertFalse(order.isOtp)
        kotlinx.coroutines.runBlocking { manager.saveClipsToDiskAwait() }
        val file = java.io.File(tempFolder.root, "kiebord_clipboard_v1.json")
        assertFalse(file.readText().contains("482913 is your OTP"))
        assertFalse(file.readText().contains("123 456"))
    }

    @Test
    fun testPurgeExpiredClipsReportsPurgedTexts() {
        // Paste paths refuse a purged text instead of pasting
        // the expired OTP or the previous history clip.
        val manager = SandboxedClipboardManager(filesDir = tempFolder.root)
        val sixMinAgo = System.currentTimeMillis() - 6 * 60_000L
        manager.addClip("482913", notifyQuickPaste = false, timestamp = sixMinAgo)
        manager.addClip("keep me", notifyQuickPaste = false)
        val purged = manager.purgeExpiredClips()
        assertTrue("482913" in purged)
        assertTrue(manager.clips.none { it.text == "482913" })
        assertTrue(manager.clips.any { it.text == "keep me" })
    }
}
