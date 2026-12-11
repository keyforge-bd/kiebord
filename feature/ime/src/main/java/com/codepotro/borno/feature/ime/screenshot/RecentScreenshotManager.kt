package com.codepotro.borno.feature.ime.screenshot

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Gboard-style "recent screenshot" strip, local-only.
 *
 * When the user has opted in (Settings > Clipboard > Show Recent Screenshot)
 * and granted the Photos permission, [refresh] looks up the newest image in
 * the Screenshots bucket taken within the last [WINDOW_MINUTES] minutes and
 * exposes it as [pendingScreenshot] so the keyboard can show a thumbnail pill.
 * Tapping the pill inserts the image into the editor (handled by the service);
 * dismissing it persists the media id so the same screenshot is not shown
 * again, while a newer screenshot will be.
 *
 * Nothing here touches the network: the query and thumbnail decode happen
 * entirely on-device, and only the single latest screenshot is ever read.
 */
data class RecentScreenshot(
    val mediaId: Long,
    val uri: Uri,
    val mimeType: String,
    val thumbnail: Bitmap?
)

class RecentScreenshotManager(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var refreshJob: Job? = null
    private var lastQueryAtMs = 0L
    private var cachedDismissedId: Long? = null

    var pendingScreenshot by mutableStateOf<RecentScreenshot?>(null)
        private set

    /** Latest screenshots for the clipboard panel (user count, no time window). */
    var clipboardScreenshots by mutableStateOf<List<RecentScreenshot>>(emptyList())
        private set
    private var autoHideJob: Job? = null
    private var clipboardJob: Job? = null
    private var pillDurationSec = 15
    private var observer: ContentObserver? = null
    private var observeEnabled = false
    private var observePillDurationSec = 15
    private var observeClipboardCount = 5
    private var observeDebounceJob: Job? = null

    private val prefs by lazy {
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun hasPermission(): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(appContext, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    /**
     * Re-check MediaStore for a fresh screenshot. Call when the keyboard opens.
     * Any failure (feature off, permission missing/revoked, no screenshot,
     * query error) simply leaves no strip showing.
     */
    fun refresh(enabled: Boolean, pillDurationSec: Int = 15, force: Boolean = false) {
        this.pillDurationSec = pillDurationSec
        if (!enabled || !hasPermission()) {
            // Cancel in-flight query too: it would resurrect the pill
            // after the feature was turned off / permission revoked.
            refreshJob?.cancel()
            autoHideJob?.cancel()
            pendingScreenshot = null
            return
        }
        // Throttle: keyboard can reopen several times a minute; a query
        // younger than 3s with a pill already showing needs no re-check.
        // Still restart the auto-hide timer: it was paused while hidden.
        val now = System.currentTimeMillis()
        if (!force && pendingScreenshot != null && now - lastQueryAtMs < 3_000L) {
            scheduleAutoHide(pendingScreenshot)
            return
        }
        lastQueryAtMs = now
        refreshJob?.cancel()
        refreshJob = scope.launch {
            val found = withContext(Dispatchers.IO) { queryLatestScreenshot() }
            if (!isActive) return@launch
            // A screenshot the user already dismissed (or sent) stays hidden;
            // only a newer media id brings the strip back.
            // High-water mark, not just the last dismissed id: if the
            // newest dismissed screenshot is deleted from the gallery,
            // the query falls back to an older dismissed one, which
            // must not resurrect.
            val pending = found?.takeIf { it.mediaId > dismissedMediaId() }
            // Any image change anywhere (WhatsApp download, camera)
            // fires the observer: if the newest screenshot is the one
            // already showing, keep it and its running auto-hide timer
            // instead of resetting the timer on every photo (the pill
            // effectively never hid in a busy chat). Timer inactive
            // means it was paused while hidden: restart it.
            if (pending != null && pending.mediaId == pendingScreenshot?.mediaId) {
                if (autoHideJob?.isActive != true) scheduleAutoHide(pendingScreenshot)
                return@launch
            }
            pendingScreenshot = pending
            scheduleAutoHide(pending)
        }
    }

    /**
     * Auto-hide after the user's pill duration (0 = until dismissed);
     * dismiss() persists the id so the same screenshot never reappears as
     * a pill (it stays in the clipboard panel). The timer only runs while
     * the keyboard is up: [stopObserving] pauses it and the next [refresh]
     * restarts the full duration, so closing the keyboard quickly does
     * not permanently dismiss a pill the user barely saw.
     */
    private fun scheduleAutoHide(pending: RecentScreenshot?) {
        autoHideJob?.cancel()
        if (pending != null && pillDurationSec > 0) {
            autoHideJob = scope.launch {
                delay(pillDurationSec * 1000L)
                if (pendingScreenshot?.mediaId == pending.mediaId) dismiss()
            }
        }
    }

    /**
     * Live-watch MediaStore while the keyboard is open: a screenshot taken
     * with the keyboard up shows the pill immediately, without needing to
     * close/reopen the keyboard.
     */
    fun startObserving(enabled: Boolean, pillDurationSec: Int = 15, clipboardCount: Int = 5) {
        observeEnabled = enabled
        observePillDurationSec = pillDurationSec
        observeClipboardCount = clipboardCount
        if (!enabled || !hasPermission()) { stopObserving(); return }
        if (observer != null) return
        val obs = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                // MediaStore may fire several times while the file is
                // written; debounce, then force-refresh past the throttle.
                observeDebounceJob?.cancel()
                observeDebounceJob = scope.launch {
                    delay(600)
                    refresh(observeEnabled, observePillDurationSec, force = true)
                    refreshClipboard(observeEnabled, observeClipboardCount)
                }
            }
        }
        try {
            appContext.contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, obs
            )
            observer = obs
        } catch (_: Exception) {
        }
    }

    fun stopObserving() {
        // Keyboard hidden: pause the pill auto-hide timer (see scheduleAutoHide).
        // Cancel an in-flight refresh as well, or it completes while
        // hidden, restarts the timer, and dismiss() persists an id the
        // user never saw.
        refreshJob?.cancel()
        autoHideJob?.cancel()
        observeDebounceJob?.cancel()
        observer?.let {
            try { appContext.contentResolver.unregisterContentObserver(it) } catch (_: Exception) {}
        }
        observer = null
    }

    private var clipboardLoadCount: Int = -1

    /** Load latest screenshots for clipboard panel (same opt-in gate). */
    fun refreshClipboard(enabled: Boolean, count: Int = 5) {
        if (!enabled || !hasPermission()) {
            clipboardJob?.cancel()
            clipboardScreenshots = emptyList()
            return
        }
        // Panel-open refresh used to cancel the keyboard-show preload
        // and restart the same MediaStore query + thumbnail decodes
        // (cancellation does not interrupt the blocking IO), making
        // screenshots arrive later than the preload would have.
        if (clipboardJob?.isActive == true && clipboardLoadCount == count) return
        clipboardJob?.cancel()
        clipboardLoadCount = count
        clipboardJob = scope.launch {
            val reuse = clipboardScreenshots.associate { it.mediaId to it.thumbnail }
            val found = withContext(Dispatchers.IO) {
                queryScreenshots(limit = count.coerceIn(1, 15), windowMinutes = null, reuseThumbs = reuse)
            }
            // A query finishing after clear()/feature-off must not repopulate.
            // Same ids as before (unrelated image change): keep the
            // existing list instead of recomposing the panel grid.
            if (isActive && found.map { it.mediaId } != clipboardScreenshots.map { it.mediaId }) {
                clipboardScreenshots = found
            }
        }
    }

    /** Hide the strip and remember this screenshot so it is not shown again. */
    fun dismiss() {
        autoHideJob?.cancel()
        pendingScreenshot?.let { rememberDismissed(it.mediaId) }
        pendingScreenshot = null
    }

    /** Hide the strip after a successful insert/copy, same persistence as dismiss. */
    fun consume() = dismiss()

    fun clear() {
        stopObserving()
        refreshJob?.cancel()
        clipboardJob?.cancel()
        autoHideJob?.cancel()
        pendingScreenshot = null
        // Password/incognito fields must not show clipboard-panel
        // screenshots loaded in a previous field either.
        clipboardScreenshots = emptyList()
    }

    private fun dismissedMediaId(): Long =
        cachedDismissedId ?: try {
            prefs.getLong(KEY_DISMISSED_MEDIA_ID, -1L)
        } catch (_: Exception) {
            -1L
        }.also { cachedDismissedId = it }

    private fun rememberDismissed(mediaId: Long) {
        try {
            val kept = maxOf(mediaId, dismissedMediaId())
            cachedDismissedId = kept
            prefs.edit().putLong(KEY_DISMISSED_MEDIA_ID, kept).apply()
        } catch (_: Exception) {
        }
    }

    private fun queryLatestScreenshot(): RecentScreenshot? = queryScreenshots(limit = 1, windowMinutes = WINDOW_MINUTES).firstOrNull()

    private fun queryScreenshots(
        limit: Int,
        windowMinutes: Long?,
        reuseThumbs: Map<Long, Bitmap?> = emptyMap()
    ): List<RecentScreenshot> {
        return try {
            val cutoffSeconds = System.currentTimeMillis() / 1000L - (windowMinutes ?: 0L) * 60L
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.MIME_TYPE,
                MediaStore.Images.Media.DATE_ADDED
            )
            // RELATIVE_PATH exists on API 29+; older versions rely on the bucket name.
            val selection: String
            val selectionArgs: Array<String>
            val dateClause = if (windowMinutes != null) " AND ${MediaStore.Images.Media.DATE_ADDED} >= ?" else ""
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                selection = "(${MediaStore.Images.Media.BUCKET_DISPLAY_NAME} = ? OR " +
                    "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ? OR " +
                    "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?)" + dateClause
                // Path SEGMENT match only: "%Screenshots%" also matched
                // ScreenshotsBackup/ and Screenshots-old/ folders.
                selectionArgs = if (windowMinutes != null)
                    arrayOf("Screenshots", "%/Screenshots/%", "Screenshots/%", cutoffSeconds.toString())
                else arrayOf("Screenshots", "%/Screenshots/%", "Screenshots/%")
            } else {
                selection = "${MediaStore.Images.Media.BUCKET_DISPLAY_NAME} = ?" + dateClause
                selectionArgs = if (windowMinutes != null)
                    arrayOf("Screenshots", cutoffSeconds.toString())
                else arrayOf("Screenshots")
            }
            appContext.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                // _ID tiebreak: same-second screenshots otherwise order
                // arbitrarily and limit-1 can pick the older/dismissed one.
                "${MediaStore.Images.Media.DATE_ADDED} DESC, ${MediaStore.Images.Media._ID} DESC"
            )?.use { cursor ->
                val results = mutableListOf<RecentScreenshot>()
                while (cursor.moveToNext() && results.size < limit) {
                    val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID))
                    val mime = cursor.getString(
                        cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
                    )?.takeIf { it.startsWith("image/") } ?: "image/png"
                    val uri = ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id
                    )
                    // Reuse the already-decoded thumbnail for a known
                    // id: observer refreshes re-decoded up to 15
                    // bitmaps per unrelated image change.
                    val thumb = if (reuseThumbs.containsKey(id)) reuseThumbs[id] else loadThumbnail(uri)
                    results += RecentScreenshot(id, uri, mime, thumb)
                }
                results
            } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun loadThumbnail(uri: Uri): Bitmap? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appContext.contentResolver.loadThumbnail(uri, Size(THUMB_PX, THUMB_PX), null)
            } else {
                decodeSampled(uri)
            }
        } catch (_: Exception) {
            try {
                decodeSampled(uri)
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun decodeSampled(uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        appContext.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= THUMB_PX &&
            bounds.outHeight / (sample * 2) >= THUMB_PX
        ) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return appContext.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        }
    }

    companion object {
        private const val PREFS_NAME = "kiebord_recent_screenshot"
        private const val KEY_DISMISSED_MEDIA_ID = "dismissed_media_id"
        private const val WINDOW_MINUTES = 60L
        private const val THUMB_PX = 256
    }
}
