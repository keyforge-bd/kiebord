package com.codepotro.borno.feature.ime.clipboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

data class ClipboardEntry(
    val id: String = java.util.UUID.randomUUID().toString(),
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false,
    val isOtp: Boolean = false
)

class SandboxedClipboardManager internal constructor(
    private val filesDir: File,
    private val systemClipboard: ClipboardManager? = null,
    context: Context? = null
) {
    private val appContext = context?.applicationContext

    constructor(context: Context) : this(
        filesDir = context.applicationContext.filesDir,
        systemClipboard = context.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager,
        context = context
    )

    val clips = mutableStateListOf<ClipboardEntry>()

    var quickPasteClip by mutableStateOf<ClipboardEntry?>(null)

    private val otpPattern = Regex("^\\b\\d{4,8}\\b$")
    private val storageFile by lazy { File(filesDir, "kiebord_clipboard_v1.json") }
    private val ioScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
    private val fileWriteMutex = Mutex()

    private var lastSyncedText: String? = null
    private var lastSyncedTimestamp: Long = 0L
    // Hash (never the text) of a clip seen while capture was suppressed
    // (password/incognito field or EXTRA_IS_SENSITIVE). Without this the
    // gate only DELAYED capture: the same clip was synced into plaintext
    // history as soon as a normal field focused.
    private var suppressedClipHash: String? = null
    private var suppressedClipTimestamp: Long = 0L

    private fun clipHash(text: String): String =
        java.security.MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    // Set by the IME service from the current editor: while a password or
    // incognito field is focused, nothing may enter plaintext history or
    // the quick-paste pill, whichever path (clip listener, panel open,
    // TextEdit copy) tries to capture it.
    @Volatile
    var captureSuppressed: Boolean = false
        set(value) {
            field = value
            // A quick-paste pill from a normal field must not stay
            // visible after tapping into a password/incognito field.
            if (value) quickPasteClip = null
        }

    @Volatile
    private var autoDeleteRecentClipsEnabled: Boolean = false
    @Volatile
    private var autoDeleteRecentClipsDurationHours: Int = 24

    init {
        loadAutoDeletePolicyFromPrefs()
        loadClipsFromDiskSync()
        purgeExpiredRecentClipsFromPrefs()
        if (appContext != null) {
            ioScope.launch {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    syncFromSystemClipboard()
                }
            }
        }
    }

    private fun extractPrimaryClipText(cm: ClipboardManager, callingContext: Context? = null): String? {
        if (!cm.hasPrimaryClip()) return null
        val clipData = cm.primaryClip ?: return null
        for (i in 0 until clipData.itemCount) {
            val item = clipData.getItemAt(i) ?: continue
            // No coerceToText fallback: it turned image/URI clips (incl.
            // our own screenshot URI clip) into "content://..." text
            // clips + pill. Only real text/html clips are history.
            val text = item.text?.toString()
                ?: item.htmlText?.let {
                    runCatching {
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                            android.text.Html.fromHtml(it, android.text.Html.FROM_HTML_MODE_COMPACT).toString()
                        } else {
                            @Suppress("DEPRECATION")
                            android.text.Html.fromHtml(it).toString()
                        }
                    }.getOrNull()
                }
                ?: item.htmlText

            if (!text.isNullOrBlank()) {
                return text
            }
        }
        return null
    }

    private fun clearSystemClipboardIfMatching(predicate: (String, Long) -> Boolean) {
        try {
            val cm = (appContext?.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                ?: systemClipboard
                ?: return
            val currentText = extractPrimaryClipText(cm)?.trim() ?: return
            val clipTimestamp = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                try { cm.primaryClipDescription?.timestamp ?: 0L } catch (_: Exception) { 0L }
            } else 0L
            if (predicate(currentText, clipTimestamp)) {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    cm.clearPrimaryClip()
                } else {
                    cm.setPrimaryClip(ClipData.newPlainText("", ""))
                }
                lastSyncedText = null
                lastSyncedTimestamp = 0L
            }
        } catch (_: Exception) {}
    }

    fun syncFromSystemClipboard(callingContext: Context? = null, forceNotify: Boolean = false) {
        try {
            purgeExpiredOtps()
            purgeExpiredRecentClipsFromPrefs()
            val cm = (callingContext?.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                ?: (appContext?.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                ?: systemClipboard
                ?: return

            // Sensitive clips (passwords marked by the source app) must
            // never enter plaintext history or the quick-paste pill.
            val sensitive = if (android.os.Build.VERSION.SDK_INT >= 33) {
                try {
                    cm.primaryClipDescription?.extras
                        ?.getBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE) == true
                } catch (_: Exception) { false }
            } else false
            val foundText = extractPrimaryClipText(cm, callingContext) ?: return
            val trimmed = foundText.trim()
            if (trimmed.isEmpty()) return

            val clipTimestamp = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                try {
                    cm.primaryClipDescription?.timestamp ?: 0L
                } catch (_: Exception) { 0L }
            } else {
                0L
            }

            if (captureSuppressed || sensitive) {
                // Remember only that this exact clip was seen suppressed,
                // so entering a normal field later cannot capture it.
                // A fresh copy of the same text gets a new timestamp and
                // is captured normally.
                suppressedClipHash = clipHash(trimmed)
                suppressedClipTimestamp = clipTimestamp
                return
            }
            if (suppressedClipHash == clipHash(trimmed) &&
                (clipTimestamp == 0L || clipTimestamp == suppressedClipTimestamp)
            ) return

            val now = System.currentTimeMillis()
            if (autoDeleteRecentClipsEnabled && clipTimestamp > 0L) {
                val cutoff = now - (autoDeleteRecentClipsDurationHours.coerceIn(1, 48) * 3600_000L)
                val isPinnedMatch = clips.any { it.isPinned && it.text == trimmed }
                if (!isPinnedMatch && clipTimestamp < cutoff) {
                    clearSystemClipboardIfMatching { text, _ -> text == trimmed }
                    return
                }
            }

            val isNewCopy = forceNotify || (trimmed != lastSyncedText) || (clipTimestamp > 0L && clipTimestamp != lastSyncedTimestamp)

            if (clipTimestamp > 0L) {
                lastSyncedTimestamp = clipTimestamp
            }
            lastSyncedText = trimmed

            if (isNewCopy) {
                val effectiveTimestamp = if (clipTimestamp in 1L..now) clipTimestamp else now
                addClip(trimmed, notifyQuickPaste = true, timestamp = effectiveTimestamp)
            }
        } catch (_: Exception) {}
    }

    fun addClip(
        text: String,
        notifyQuickPaste: Boolean = true,
        timestamp: Long = System.currentTimeMillis()
    ): ClipboardEntry? {
        if (captureSuppressed) return null
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null

        val existingIndex = clips.indexOfFirst { it.text == trimmed }
        val entry = if (existingIndex >= 0) {
            val existing = clips[existingIndex]
            clips.removeAt(existingIndex)
            val updated = existing.copy(id = java.util.UUID.randomUUID().toString(), timestamp = timestamp)
            clips.add(0, updated)
            updated
        } else {
            val isOtp = isPotentialOtp(trimmed)
            val newEntry = ClipboardEntry(
                id = java.util.UUID.randomUUID().toString(),
                text = trimmed,
                timestamp = timestamp,
                isOtp = isOtp
            )
            clips.add(0, newEntry)
            newEntry
        }

        trimUnpinnedToLimit()

        if (notifyQuickPaste) {
            quickPasteClip = entry
        }

        saveClipsToDisk()
        return entry
    }

    fun clearQuickPaste() {
        quickPasteClip = null
    }

    fun togglePin(entry: ClipboardEntry) {
        val index = clips.indexOfFirst { it.id == entry.id }
        if (index >= 0) {
            val updated = entry.copy(isPinned = !entry.isPinned)
            clips[index] = updated
            saveClipsToDisk()
        }
    }

    fun deleteClip(entry: ClipboardEntry) {
        clips.removeAll { it.id == entry.id }
        if (quickPasteClip?.id == entry.id) {
            quickPasteClip = null
        }
        clearSystemClipboardIfMatching { text, _ -> text == entry.text.trim() }
        saveClipsToDisk()
    }

    fun deleteClips(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val idSet = ids.toSet()
        val deletedTexts = clips.filter { it.id in idSet }.map { it.text.trim() }.toSet()
        clips.removeAll { it.id in idSet }
        if (quickPasteClip?.id in idSet) {
            quickPasteClip = null
        }
        clearSystemClipboardIfMatching { text, _ -> text in deletedTexts }
        saveClipsToDisk()
    }

    fun clearAllUnpinned() {
        val unpinnedTexts = clips.filter { !it.isPinned }.map { it.text.trim() }.toSet()
        clips.removeAll { !it.isPinned }
        if (quickPasteClip?.isPinned == false) {
            quickPasteClip = null
        }
        clearSystemClipboardIfMatching { text, _ -> text in unpinnedTexts }
        saveClipsToDisk()
    }

    fun clearAll() {
        clips.clear()
        quickPasteClip = null
        clearSystemClipboardIfMatching { _, _ -> true }
        saveClipsToDisk()
    }

    suspend fun importParsedClips(
        items: List<BornoImportItem>,
        replaceExisting: Boolean
    ): BornoImportResult = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
        if (replaceExisting) {
            clips.clear()
            quickPasteClip = null
            var pinnedCount = 0
            val deduplicated = mutableListOf<ClipboardEntry>()
            val seenTexts = mutableSetOf<String>()

            for (item in items) {
                val trimmed = item.text.trim()
                if (trimmed.isEmpty()) continue
                if (seenTexts.add(trimmed)) {
                    if (item.isPinned) pinnedCount++
                    deduplicated.add(
                        ClipboardEntry(
                            text = trimmed,
                            // Refresh: keeping backup timestamps let the
                            // 1-48h auto-delete purge the restore on the
                            // next sync, right after "Imported N".
                            timestamp = System.currentTimeMillis(),
                            isPinned = item.isPinned,
                            isOtp = isPotentialOtp(trimmed)
                        )
                    )
                } else if (item.isPinned) {
                    val idx = deduplicated.indexOfFirst { it.text == trimmed }
                    if (idx >= 0 && !deduplicated[idx].isPinned) {
                        deduplicated[idx] = deduplicated[idx].copy(isPinned = true)
                        pinnedCount++
                    }
                }
            }
            clips.addAll(deduplicated)
            trimUnpinnedToLimit()
            saveClipsToDiskAwait()
            BornoImportResult(
                totalFound = items.size,
                importedCount = deduplicated.size,
                updatedPinnedCount = 0,
                skippedDuplicates = items.size - deduplicated.size
            )
        } else {
            var importedCount = 0
            var updatedPinnedCount = 0
            var skippedDuplicates = 0
            val toAdd = mutableListOf<ClipboardEntry>()

            for (item in items) {
                val trimmed = item.text.trim()
                if (trimmed.isEmpty()) continue

                // Also dedupe within this backup file: toAdd is not merged
                // into clips until after the loop, so a repeated text in the
                // same file would otherwise be imported twice.
                val pendingIndex = toAdd.indexOfFirst { it.text == trimmed }
                if (pendingIndex >= 0) {
                    val pending = toAdd[pendingIndex]
                    if (item.isPinned && !pending.isPinned) {
                        toAdd[pendingIndex] = pending.copy(isPinned = true)
                        updatedPinnedCount++
                    } else {
                        skippedDuplicates++
                    }
                    continue
                }

                val existingIndex = clips.indexOfFirst { it.text == trimmed }
                if (existingIndex >= 0) {
                    val existing = clips[existingIndex]
                    if (item.isPinned && !existing.isPinned) {
                        clips[existingIndex] = existing.copy(isPinned = true)
                        updatedPinnedCount++
                    } else {
                        skippedDuplicates++
                    }
                } else {
                    toAdd.add(
                        ClipboardEntry(
                            text = trimmed,
                            timestamp = System.currentTimeMillis(),
                            isPinned = item.isPinned,
                            isOtp = isPotentialOtp(trimmed)
                        )
                    )
                    importedCount++
                }
            }
            clips.addAll(0, toAdd)
            // Merge import could leave quick-paste pointing at a replaced
            // entry; and the 50-unpinned cap was bypassed entirely.
            quickPasteClip = null
            trimUnpinnedToLimit()
            saveClipsToDiskAwait()
            BornoImportResult(
                totalFound = items.size,
                importedCount = importedCount,
                updatedPinnedCount = updatedPinnedCount,
                skippedDuplicates = skippedDuplicates
            )
        }
    }

    suspend fun importBornoClipboardBackup(
        inputStream: java.io.InputStream,
        replaceExisting: Boolean = false
    ): Result<BornoImportResult> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val items = BornoClipboardBackupHelper.parseBornoBackup(inputStream)
            if (items.isEmpty()) {
                throw IllegalArgumentException("No valid clipboard items found in backup file.")
            }
            importParsedClips(items, replaceExisting)
        }
    }

    suspend fun exportClipboardBackup(
        outputStream: java.io.OutputStream
    ): Result<Int> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val snapshot = clips.toList()
            val success = BornoClipboardBackupHelper.writeBornoBackup(snapshot, outputStream)
            if (!success) {
                throw java.io.IOException("Failed to write clipboard backup to output stream.")
            }
            snapshot.size
        }
    }

    fun purgeOldClips() {
        val pinned = clips.filter { it.isPinned }
        val recentUnpinned = clips.filter { !it.isPinned }.take(5)
        clips.clear()
        clips.addAll((pinned + recentUnpinned).distinctBy { it.id })
        saveClipsToDisk()
    }

    private fun purgeExpiredOtps() {
        val now = System.currentTimeMillis()
        val fiveMinutes = 5 * 60 * 1000L
        val expiredOtps = clips.filter { it.isOtp && !it.isPinned && (now - it.timestamp > fiveMinutes) }
        if (expiredOtps.isNotEmpty()) {
            val expiredIds = expiredOtps.map { it.id }.toSet()
            clips.removeAll { it.id in expiredIds }
            if (quickPasteClip?.id in expiredIds) {
                quickPasteClip = null
            }
            // Match by text AND age: a fresh re-copy of the same OTP
            // (newer clip timestamp than the expired entry) must not be
            // cleared before syncFromSystemClipboard can read it.
            clearSystemClipboardIfMatching { text, clipTs ->
                expiredOtps.any { it.text.trim() == text && (clipTs == 0L || clipTs <= it.timestamp) }
            }
            saveClipsToDisk()
        }
    }

    fun updateAutoDeletePolicy(enabled: Boolean, durationHours: Int) {
        val clamped = durationHours.coerceIn(1, 48)
        autoDeleteRecentClipsEnabled = enabled
        autoDeleteRecentClipsDurationHours = clamped
        val ctx = appContext
        if (ctx != null) {
            try {
                ctx.getSharedPreferences("kiebord_fast_cache", Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean("auto_delete_recent_clips", enabled)
                    .putInt("auto_delete_recent_clips_duration_hours", clamped)
                    .apply()
            } catch (_: Exception) {}
        }
        if (enabled) {
            purgeExpiredRecentClips(clamped)
        }
    }

    fun purgeExpiredClips() {
        purgeExpiredOtps()
        purgeExpiredRecentClipsFromPrefs()
    }

    fun purgeExpiredRecentClips(durationHours: Int) {
        val now = System.currentTimeMillis()
        val cutoff = now - (durationHours.coerceIn(1, 48) * 3600_000L)
        val expired = clips.filter { !it.isPinned && it.timestamp < cutoff }
        if (expired.isNotEmpty()) {
            val expiredIds = expired.map { it.id }.toSet()
            clips.removeAll { it.id in expiredIds }
            if (quickPasteClip?.id in expiredIds) {
                quickPasteClip = null
            }
            clearSystemClipboardIfMatching { text, clipTs ->
                expired.any { it.text.trim() == text && (clipTs == 0L || clipTs <= it.timestamp) }
            }
            saveClipsToDisk()
        }
    }

    private fun loadAutoDeletePolicyFromPrefs() {
        val ctx = appContext ?: return
        try {
            val prefs = ctx.getSharedPreferences("kiebord_fast_cache", Context.MODE_PRIVATE)
            autoDeleteRecentClipsEnabled = prefs.getBoolean("auto_delete_recent_clips", autoDeleteRecentClipsEnabled)
            autoDeleteRecentClipsDurationHours = prefs.getInt("auto_delete_recent_clips_duration_hours", autoDeleteRecentClipsDurationHours).coerceIn(1, 48)
        } catch (_: Exception) {}
    }

    private fun purgeExpiredRecentClipsFromPrefs() {
        loadAutoDeletePolicyFromPrefs()
        if (autoDeleteRecentClipsEnabled) {
            purgeExpiredRecentClips(autoDeleteRecentClipsDurationHours)
        }
    }

    private fun isPotentialOtp(text: String): Boolean {
        return otpPattern.matches(text) || (text.length in 4..8 && text.all { it.isDigit() })
    }

    private fun writeClipsToFileDirect(snapshot: List<ClipboardEntry>) {
        try {
            val sb = StringBuilder()
            sb.append("[\n")
            for (i in snapshot.indices) {
                val entry = snapshot[i]
                sb.append("  {\n")
                sb.append("    \"id\": \"").append(BornoClipboardBackupHelper.escapeJson(entry.id)).append("\",\n")
                sb.append("    \"text\": \"").append(BornoClipboardBackupHelper.escapeJson(entry.text)).append("\",\n")
                sb.append("    \"timestamp\": ").append(entry.timestamp).append(",\n")
                sb.append("    \"isPinned\": ").append(entry.isPinned).append(",\n")
                sb.append("    \"isOtp\": ").append(entry.isOtp).append("\n")
                sb.append("  }")
                if (i < snapshot.size - 1) sb.append(",")
                sb.append("\n")
            }
            sb.append("]\n")

            val parent = storageFile.parentFile
            if (parent != null && !parent.exists()) {
                parent.mkdirs()
            }
            val tempFile = File(filesDir, "kiebord_clipboard_v1.tmp")
            tempFile.writeText(sb.toString())
            if (tempFile.exists()) {
                // Rename over the old file atomically; deleting first left
                // a window where a crash lost the whole history.
                if (!tempFile.renameTo(storageFile)) {
                    if (storageFile.exists()) storageFile.delete()
                    tempFile.renameTo(storageFile)
                }
            }
        } catch (_: Exception) {}
    }

    // Launch order != mutex order on the parallel IO dispatcher, so an
    // older snapshot (pre-delete / pre-import) could write after a newer
    // one and resurrect deleted clips on restart. Generation-check it.
    private val saveGeneration = java.util.concurrent.atomic.AtomicLong(0)

    private fun saveClipsToDisk() {
        val snapshot = clips.toList()
        val generation = saveGeneration.incrementAndGet()
        ioScope.launch {
            fileWriteMutex.withLock {
                if (generation == saveGeneration.get()) {
                    writeClipsToFileDirect(snapshot)
                }
            }
        }
    }

    suspend fun saveClipsToDiskAwait() {
        // Snapshot on the caller's (Main) thread: clips is a Compose
        // snapshot list mutated there; copying it on IO could race.
        val snapshot = clips.toList()
        val generation = saveGeneration.incrementAndGet()
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            fileWriteMutex.withLock {
                if (generation == saveGeneration.get()) {
                    writeClipsToFileDirect(snapshot)
                }
            }
        }
    }

    private fun trimUnpinnedToLimit() {
        val unpinned = clips.filter { !it.isPinned }
        if (unpinned.size > 50) {
            val excess = unpinned.drop(50).map { it.id }.toSet()
            clips.removeAll { it.id in excess }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun loadClipsFromDiskSync() {
        try {
            if (!storageFile.exists()) return
            val jsonStr = storageFile.readText()
            if (jsonStr.isBlank()) return
            val parsed = BornoClipboardBackupHelper.MiniJson.parse(jsonStr) as? List<Map<String, Any?>> ?: return
            val loaded = mutableListOf<ClipboardEntry>()
            for (map in parsed) {
                val id = (map["id"] as? String)?.takeIf { it.isNotBlank() } ?: java.util.UUID.randomUUID().toString()
                val text = map["text"] as? String ?: ""
                val timestamp = when (val t = map["timestamp"]) {
                    is Number -> t.toLong()
                    is String -> t.toLongOrNull() ?: System.currentTimeMillis()
                    else -> System.currentTimeMillis()
                }
                val isPinned = map["isPinned"] as? Boolean ?: (map["isPinned"] == 1 || map["isPinned"] == "1")
                val isOtp = map["isOtp"] as? Boolean ?: (map["isOtp"] == 1 || map["isOtp"] == "1")
                if (text.isNotBlank()) {
                    loaded.add(
                        ClipboardEntry(
                            id = id,
                            text = text,
                            timestamp = timestamp,
                            isPinned = isPinned,
                            isOtp = isOtp
                        )
                    )
                }
            }
            clips.clear()
            clips.addAll(loaded)
        } catch (_: Exception) {}
    }

    companion object {
        @Volatile
        private var instance: SandboxedClipboardManager? = null

        fun getInstance(context: Context): SandboxedClipboardManager {
            return instance ?: synchronized(this) {
                instance ?: SandboxedClipboardManager(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }
}
