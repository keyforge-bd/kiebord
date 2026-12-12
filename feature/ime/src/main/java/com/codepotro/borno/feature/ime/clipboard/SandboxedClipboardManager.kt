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
    val isOtp: Boolean = false,
    // Sensitive (EXTRA_IS_SENSITIVE / API-key pattern): session-only,
    // never written to disk or backup, shown masked (user 2026-12-11:
    // first+last chars so it is recognizable, not fully hidden).
    val isSensitive: Boolean = false
) {
    val displayText: String
        get() = if (isSensitive || isOtp) maskSensitive(text) else text

    companion object {
        fun maskSensitive(text: String): String {
            val t = text.trim()
            return when {
                // 1-2 chars: first+last would reveal the whole secret.
                t.length <= 2 -> "••••"
                t.length <= 4 -> t.take(1) + "••••" + t.takeLast(1)
                t.length <= 8 -> t.take(2) + "••••" + t.takeLast(2)
                else -> t.take(3) + "••••" + t.takeLast(3)
            }
        }
    }
}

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

    // Input-view visibility for the quick-paste pill timer: the
    // composition survives hide/show, so a plain delay() expired
    // while the keyboard was closed and the pill was never seen
    // (copy, take >5s to open the keyboard, pill already gone).
    // Epoch bumps on every show so the timer restarts full-duration,
    // like the screenshot pill.
    var inputViewVisible by mutableStateOf(false)
        private set
    var quickPasteShowEpoch by mutableStateOf(0)
        private set

    fun onInputViewShown() {
        inputViewVisible = true
        quickPasteShowEpoch++
    }

    fun onInputViewHidden() {
        inputViewVisible = false
    }

    private val otpPattern = Regex("^\\b\\d{4,8}\\b$")
    private val otpKeywordPattern = Regex(
        "(?i)\\b(otp|one[- ]time (password|code|pin)|verification code|" +
            "security code|auth(entication)? code|login code|passcode)\\b|ওটিপি"
    )
    private val otpCodePattern = Regex("\\b\\d{4,8}\\b")
    // API keys copied in a browser are not marked sensitive, but must
    // never land in plaintext clipboard history / quick-paste pill.
    private val apiKeyPattern = Regex("(AIza[0-9A-Za-z_-]{20,}|gsk_[0-9A-Za-z]{20,})")
    private fun looksLikeApiKey(text: String): Boolean = apiKeyPattern.containsMatchIn(text)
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

    // Direct Boot: the IME is directBootAware, so this singleton can
    // be created on the lock screen before first unlock, when
    // credential-encrypted storage (the history file) is unavailable.
    // Loading then yields empty and the first save after unlock would
    // overwrite the whole persisted history. Defer load+save until
    // the user is unlocked (reloadAfterUnlockIfNeeded).
    @Volatile
    private var pendingUnlockReload: Boolean =
        appContext?.let { ctx ->
            val um = ctx.getSystemService(Context.USER_SERVICE) as? android.os.UserManager
            um != null && !um.isUserUnlocked
        } ?: false

    fun reloadAfterUnlockIfNeeded() {
        if (!pendingUnlockReload) return
        val um = appContext?.getSystemService(Context.USER_SERVICE) as? android.os.UserManager
        if (um != null && !um.isUserUnlocked) return
        pendingUnlockReload = false
        // Keep anything copied during the locked period, merged
        // ahead of the persisted history loadClipsFromDiskSync reads.
        val sessionClips = clips.toList()
        loadClipsFromDiskSync()
        val loadedTexts = clips.map { it.text }.toSet()
        val extra = sessionClips.filter { it.text !in loadedTexts }
        if (extra.isNotEmpty()) {
            clips.addAll(0, extra)
            saveClipsToDisk()
        }
    }

    init {
        loadAutoDeletePolicyFromPrefs()
        // Restore before the init sync below: the suppressed hash
        // was memory-only, so a password copied from an unmarked
        // password/incognito field entered plaintext history after
        // an IME process restart (system clipboard survives it).
        loadSuppressedClipFromPrefs()
        if (!pendingUnlockReload) loadClipsFromDiskSync()
        // No purge here: policy may be stale until preferencesFlow's
        // first emission calls updateAutoDeletePolicy().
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

            if (captureSuppressed) {
                // Password/incognito field: nothing captured at all.
                // Remember only that this exact clip was seen suppressed,
                // so entering a normal field later cannot capture it.
                rememberSuppressedClip(clipHash(trimmed), clipTimestamp)
                return
            }
            if (suppressedClipHash == clipHash(trimmed) &&
                (clipTimestamp == 0L || clipTimestamp == suppressedClipTimestamp)
            ) return
            // Sensitive/API clips become masked session-only entries
            // below (never plaintext history), instead of vanishing.
            val isSensitiveClip = sensitive || looksLikeApiKey(trimmed)

            val now = System.currentTimeMillis()
            // Expired OTP still on the system clipboard (purge ran
            // before reading it, so it was re-added fresh with pill).
            if (isPotentialOtp(trimmed) && clipTimestamp > 0L &&
                now - clipTimestamp > 5 * 60 * 1000L &&
                clips.none { it.isPinned && it.text == trimmed }
            ) {
                clearSystemClipboardIfMatching { text, clipTs ->
                    text == trimmed && (clipTs == 0L || clipTs <= clipTimestamp)
                }
                return
            }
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
                addClip(trimmed, notifyQuickPaste = true, timestamp = effectiveTimestamp, sensitive = isSensitiveClip)
            }
        } catch (_: Exception) {}
    }

    fun addClip(
        text: String,
        notifyQuickPaste: Boolean = true,
        timestamp: Long = System.currentTimeMillis(),
        sensitive: Boolean = false
    ): ClipboardEntry? {
        if (captureSuppressed) return null
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.length > MAX_CLIP_CHARS) return null
        val isSensitive = sensitive || looksLikeApiKey(trimmed)

        val existingIndex = clips.indexOfFirst { it.text == trimmed }
        val entry = if (existingIndex >= 0) {
            val existing = clips[existingIndex]
            clips.removeAt(existingIndex)
            val nowSensitive = existing.isSensitive || isSensitive
            // Becoming sensitive must drop any pin: togglePin refuses
            // sensitive entries, so a pinned-then-sensitive entry
            // could never be unpinned or trimmed away.
            val updated = existing.copy(id = java.util.UUID.randomUUID().toString(), timestamp = timestamp, isSensitive = nowSensitive, isOtp = existing.isOtp || isPotentialOtp(trimmed), isPinned = existing.isPinned && !nowSensitive && !(existing.isOtp || isPotentialOtp(trimmed)))
            clips.add(0, updated)
            updated
        } else {
            val isOtp = isPotentialOtp(trimmed)
            val newEntry = ClipboardEntry(
                id = java.util.UUID.randomUUID().toString(),
                text = trimmed,
                timestamp = timestamp,
                isOtp = isOtp,
                isSensitive = isSensitive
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
        // Session-only entries cannot pin forever: OTP/sensitive
        // are never written to disk or backup, so a pinned OTP
        // silently vanished on restart (and never expired).
        if (entry.isSensitive || entry.isOtp) return
        val index = clips.indexOfFirst { it.id == entry.id }
        if (index >= 0) {
            // Import caps pinned at MAX_PINNED_CLIPS and load keeps
            // only MAX_IMPORT_ITEMS + 50 entries: pinning past the
            // cap silently dropped the oldest pinned on restart.
            if (!clips[index].isPinned &&
                clips.count { it.isPinned } >= MAX_PINNED_CLIPS
            ) return
            val updated = clips[index].copy(isPinned = !clips[index].isPinned)
            clips[index] = updated
            saveClipsToDisk()
        }
    }

    fun deleteClip(entry: ClipboardEntry) {
        clips.removeAll { it.id == entry.id }
        if (quickPasteClip?.id == entry.id) {
            quickPasteClip = null
        }
        clearSystemClipboardIfMatching { text, clipTs ->
            text == entry.text.trim() && (clipTs == 0L || clipTs <= entry.timestamp)
        }
        saveClipsToDisk()
    }

    fun deleteClips(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val idSet = ids.toSet()
        val deleted = clips.filter { it.id in idSet }
        clips.removeAll { it.id in idSet }
        if (quickPasteClip?.id in idSet) {
            quickPasteClip = null
        }
        // Timestamp check: deleting an old entry must not kill a
        // fresh re-copy of the same text.
        clearSystemClipboardIfMatching { text, clipTs ->
            deleted.any { it.text.trim() == text && (clipTs == 0L || clipTs <= it.timestamp) }
        }
        saveClipsToDisk()
    }

    fun clearAllUnpinned() {
        val unpinned = clips.filter { !it.isPinned }
        clips.removeAll { !it.isPinned }
        if (quickPasteClip?.isPinned == false) {
            quickPasteClip = null
        }
        clearSystemClipboardIfMatching { text, clipTs ->
            unpinned.any { it.text.trim() == text && (clipTs == 0L || clipTs <= it.timestamp) }
        }
        saveClipsToDisk()
    }

    fun clearAll() {
        // Quarantined history is still the user's clips: "clear
        // all" must not leave it on disk (or in a backup).
        deleteQuarantineFiles()
        val cleared = clips.toList()
        clips.clear()
        quickPasteClip = null
        clearSystemClipboardIfMatching { text, clipTs ->
            cleared.any { it.text.trim() == text && (clipTs == 0L || clipTs <= it.timestamp) }
        }
        saveClipsToDisk()
    }

    suspend fun importParsedClips(
        items: List<BornoImportItem>,
        replaceExisting: Boolean
    ): BornoImportResult = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
        // Caps: a crafted backup must not wedge history/OOM on load.
        // Excess pinned are demoted to unpinned (50-cap then applies).
        // Import must not bypass the capture protections: API keys
        // never enter plaintext history, and unpinned OTPs from a
        // backup are stale by definition (import refreshed their
        // timestamp, giving them a new 5 minutes / pinned forever).
        var importTotalChars = 0
        val cappedItems = items.take(MAX_IMPORT_ITEMS)
            .filter { it.text.trim().length <= MAX_CLIP_CHARS }
            // 200 pinned + 50 unpinned at 100k chars each is ~25M
            // chars: the saved JSON exceeded the 20MB load cap and
            // the whole history loaded as empty on next start.
            .filter { !looksLikeApiKey(it.text.trim()) }
            .filter { !isPotentialOtp(it.text.trim()) } // OTP session-only, pinned or not
            .filter {
                // Charge only items actually kept: charging a dropped
                // over-budget clip pushed the cumulative total past
                // the cap for good, silently dropping every later
                // clip in the backup however small.
                val len = it.text.trim().length
                if (importTotalChars + len <= MAX_IMPORT_TOTAL_CHARS) {
                    importTotalChars += len
                    true
                } else false
            }
        if (replaceExisting) {
            clips.clear()
            quickPasteClip = null
            var pinnedCount = 0
            val deduplicated = mutableListOf<ClipboardEntry>()
            val seenTexts = mutableSetOf<String>()

            for (item in cappedItems) {
                val trimmed = item.text.trim()
                if (trimmed.isEmpty()) continue
                val pin = item.isPinned && !isPotentialOtp(trimmed) && pinnedCount < MAX_PINNED_CLIPS
                if (seenTexts.add(trimmed)) {
                    if (pin) pinnedCount++
                    deduplicated.add(
                        ClipboardEntry(
                            text = trimmed,
                            // Refresh: keeping backup timestamps let the
                            // 1-48h auto-delete purge the restore on the
                            // next sync, right after "Imported N".
                            timestamp = System.currentTimeMillis(),
                            isPinned = pin,
                            isOtp = isPotentialOtp(trimmed)
                        )
                    )
                } else if (pin) {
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
                totalFound = cappedItems.size,
                importedCount = deduplicated.size,
                updatedPinnedCount = 0,
                skippedDuplicates = cappedItems.size - deduplicated.size
            )
        } else {
            var importedCount = 0
            var updatedPinnedCount = 0
            var skippedDuplicates = 0
            val toAdd = mutableListOf<ClipboardEntry>()
            var pinnedTotal = clips.count { it.isPinned }

            for (item in cappedItems) {
                val trimmed = item.text.trim()
                if (trimmed.isEmpty()) continue

                // Also dedupe within this backup file: toAdd is not merged
                // into clips until after the loop, so a repeated text in the
                // same file would otherwise be imported twice.
                val pendingIndex = toAdd.indexOfFirst { it.text == trimmed }
                if (pendingIndex >= 0) {
                    val pending = toAdd[pendingIndex]
                    if (item.isPinned && !pending.isPinned && pinnedTotal < MAX_PINNED_CLIPS) {
                        toAdd[pendingIndex] = pending.copy(isPinned = true)
                        pinnedTotal++
                        updatedPinnedCount++
                    } else {
                        skippedDuplicates++
                    }
                    continue
                }

                val existingIndex = clips.indexOfFirst { it.text == trimmed }
                if (existingIndex >= 0) {
                    val existing = clips[existingIndex]
                    if (item.isPinned && !existing.isPinned && !existing.isSensitive && pinnedTotal < MAX_PINNED_CLIPS) {
                        clips[existingIndex] = existing.copy(isPinned = true)
                        pinnedTotal++
                        updatedPinnedCount++
                    } else {
                        skippedDuplicates++
                    }
                } else {
                    val pin = item.isPinned && !isPotentialOtp(trimmed) && pinnedTotal < MAX_PINNED_CLIPS
                    if (pin) pinnedTotal++
                    toAdd.add(
                        ClipboardEntry(
                            text = trimmed,
                            timestamp = System.currentTimeMillis(),
                            isPinned = pin,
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
                totalFound = cappedItems.size,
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
    ): Result<Int> {
        // Snapshot on Main: clips is mutated there, copying it on IO
        // raced concurrent copy/pin and could fail the export.
        val snapshot = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            clips.filter { !it.isSensitive && !it.isOtp }
        }
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val success = BornoClipboardBackupHelper.writeBornoBackup(snapshot, outputStream)
            if (!success) {
                throw java.io.IOException("Failed to write clipboard backup to output stream.")
            }
            snapshot.size
        }
        }
    }

    fun purgeOldClips() {
        val pinned = clips.filter { it.isPinned }
        val recentUnpinned = clips.filter { !it.isPinned }.take(5)
        clips.clear()
        clips.addAll((pinned + recentUnpinned).distinctBy { it.id })
        saveClipsToDisk()
    }

    /** Returns trimmed texts actually purged, so paste paths can
     *  refuse the expired clip instead of pasting it (or the
     *  next history clip) from a stale pill/system clip. */
    private fun purgeExpiredOtps(): Set<String> {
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
            return expiredOtps.map { it.text.trim() }.toSet()
        }
        return emptySet()
    }

    // Same device-protected storage the preferences repo uses: the
    // CE-context file of the same name was a split-brain copy that
    // Reset (DPS) never cleared, so stale policy purged clips.
    private fun fastCachePrefs(): android.content.SharedPreferences? {
        val ctx = appContext ?: return null
        val dps = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N &&
            !ctx.isDeviceProtectedStorage
        ) ctx.createDeviceProtectedStorageContext() else ctx
        return dps.getSharedPreferences("kiebord_fast_cache", Context.MODE_PRIVATE)
    }

    // Hash + clip timestamp only, never the text: persisted so the
    // suppression survives process death / reboot, when the init
    // sync would otherwise capture the still-current system clip
    // before any editor gate is known.
    private fun rememberSuppressedClip(hash: String, timestamp: Long) {
        suppressedClipHash = hash
        suppressedClipTimestamp = timestamp
        try {
            fastCachePrefs()?.edit()
                ?.putString("suppressed_clip_hash", hash)
                ?.putLong("suppressed_clip_timestamp", timestamp)
                ?.apply()
        } catch (_: Exception) {}
    }

    private fun loadSuppressedClipFromPrefs() {
        try {
            val prefs = fastCachePrefs() ?: return
            suppressedClipHash = prefs.getString("suppressed_clip_hash", null)
            suppressedClipTimestamp = prefs.getLong("suppressed_clip_timestamp", 0L)
        } catch (_: Exception) {}
    }

    fun updateAutoDeletePolicy(enabled: Boolean, durationHours: Int) {
        val clamped = durationHours.coerceIn(1, 48)
        autoDeleteRecentClipsEnabled = enabled
        autoDeleteRecentClipsDurationHours = clamped
        try {
            fastCachePrefs()
                ?.edit()
                ?.putBoolean("auto_delete_recent_clips", enabled)
                ?.putInt("auto_delete_recent_clips_duration_hours", clamped)
                ?.apply()
        } catch (_: Exception) {}
        if (enabled) {
            purgeExpiredRecentClips(clamped)
        }
    }

    fun purgeExpiredClips(): Set<String> =
        purgeExpiredOtps() + purgeExpiredRecentClipsFromPrefs()

    fun purgeExpiredRecentClips(durationHours: Int): Set<String> {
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
            return expired.map { it.text.trim() }.toSet()
        }
        return emptySet()
    }

    private fun loadAutoDeletePolicyFromPrefs() {
        try {
            val prefs = fastCachePrefs() ?: return
            // Defaults, not current in-memory values: after Reset the
            // keys are gone and must read as auto-delete OFF.
            autoDeleteRecentClipsEnabled = prefs.getBoolean("auto_delete_recent_clips", false)
            autoDeleteRecentClipsDurationHours = prefs.getInt("auto_delete_recent_clips_duration_hours", 24).coerceIn(1, 48)
        } catch (_: Exception) {}
    }

    private fun purgeExpiredRecentClipsFromPrefs(): Set<String> {
        loadAutoDeletePolicyFromPrefs()
        return if (autoDeleteRecentClipsEnabled) {
            purgeExpiredRecentClips(autoDeleteRecentClipsDurationHours)
        } else emptySet()
    }

    private fun isPotentialOtp(text: String): Boolean {
        if (otpPattern.matches(text) ||
            (text.length in 4..8 && text.all { it.isDigit() })
        ) return true
        // Spaced/hyphenated code only ("123 456", "123-456").
        if (text.all { it.isDigit() || it == ' ' || it == '-' } &&
            text.count { it.isDigit() } in 4..8 &&
            text.any { it == ' ' || it == '-' }
        ) return true
        // Labelled code copied as a whole SMS line ("482913 is
        // your OTP", "OTP: 482913"): keyword + standalone code.
        // Keyword required so order/amount numbers stay normal
        // clips; without this the code sat unmasked in plaintext
        // history + backup with no expiry.
        return otpKeywordPattern.containsMatchIn(text) &&
            otpCodePattern.containsMatchIn(text)
    }

    private fun writeClipsToFileDirect(snapshotIn: List<ClipboardEntry>) {
        // Sensitive + OTP entries are session-only: never plaintext file.
        // Total budget too: add/pin only capped per-clip chars and
        // pin count, so legal use (200 pinned x 100k) wrote a file
        // over the 20MB load cap and the WHOLE history quarantined
        // empty on restart. Never write a file load will reject:
        // keep newest entries within the import char budget
        // (bug hunt 2026-12-12).
        var budget = MAX_IMPORT_TOTAL_CHARS
        val snapshot = snapshotIn.filter { !it.isSensitive && !it.isOtp }
            .filter { entry ->
                if (entry.text.length <= budget) {
                    budget -= entry.text.length
                    true
                } else false
            }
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
        if (pendingUnlockReload) return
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
        if (pendingUnlockReload) return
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

    /**
     * Move an unloadable history file aside instead of destroying
     * it. Fixed name (backup rules cannot wildcard): the old
     * timestamped quarantine names escaped the backup/data-
     * extraction exclusions, so the full plaintext history rode
     * cloud backup/device transfer and was never deleted.
     */
    private fun quarantineStorageFile() {
        try {
            deleteQuarantineFiles()
            storageFile.renameTo(File(filesDir, QUARANTINE_FILE))
        } catch (_: Exception) {}
    }

    private fun deleteQuarantineFiles() {
        try {
            filesDir.listFiles { f ->
                f.name == QUARANTINE_FILE ||
                    f.name.startsWith("kiebord_clipboard_v1.json.quarantine-")
            }?.forEach { it.delete() }
        } catch (_: Exception) {}
    }

    @Suppress("UNCHECKED_CAST")
    private fun loadClipsFromDiskSync() {
        try {
            if (!storageFile.exists()) return
            if (storageFile.length() > MAX_STORAGE_BYTES) {
                // Never start empty over an oversized file: the next
                // save would overwrite the whole history for good.
                quarantineStorageFile()
                return
            }
            val jsonStr = storageFile.inputStream().use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_STORAGE_BYTES) return
                    out.write(buffer, 0, read)
                }
                out.toString(Charsets.UTF_8.name())
            }
            if (jsonStr.isBlank()) return
            val parsed = BornoClipboardBackupHelper.MiniJson.parse(jsonStr) as? List<Map<String, Any?>>
            if (parsed == null) {
                quarantineStorageFile()
                return
            }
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
                if (text.isNotBlank() && text.length <= MAX_CLIP_CHARS &&
                    !looksLikeApiKey(text.trim()) && !isOtp &&
                    loaded.size < MAX_IMPORT_ITEMS + 50) {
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
        private const val MAX_IMPORT_ITEMS = 500
        private const val MAX_PINNED_CLIPS = 200
        private const val MAX_CLIP_CHARS = 100_000
        private const val MAX_STORAGE_BYTES = 20L * 1024 * 1024
        private const val QUARANTINE_FILE = "kiebord_clipboard_v1.quarantine"
        private const val MAX_IMPORT_TOTAL_CHARS = 5_000_000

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
