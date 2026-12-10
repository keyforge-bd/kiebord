package com.codepotro.borno.kiebord.update

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.codepotro.borno.kiebord.MainActivity
import com.codepotro.borno.kiebord.R
import kotlin.concurrent.thread

/**
 * Daily background update check + system notification.
 * AlarmManager (inexact, no exact-alarm permission) fires once a day;
 * if a newer release exists, posts "Kiebord update available" whose
 * tap opens Settings > About (App updates card). No user data sent —
 * same public atom-feed check as the in-app updater.
 */
object UpdateNotification {
    // New channel id: an existing channel's importance cannot be
    // lowered by the app, so the silent channel needs its own id.
    private const val CHANNEL_ID = "kiebord_updates_silent_v2"
    private const val OLD_CHANNEL_ID = "kiebord_updates"
    private const val NOTIFICATION_ID = 2401
    private const val REQUEST_CODE = 2401
    private const val PREFS = "update_notification"
    private const val KEY_NEXT_ALARM_MS = "next_alarm_ms"
    private const val KEY_LAST_BG_CHECK_MS = "last_bg_check_ms"
    private const val KEY_NOTIFIED_VERSION = "notified_version_code"
    private const val KEY_NOTIFIED_TEST_VERSION = "notified_test_version_code"
    private const val BG_CHECK_INTERVAL_MS = 60L * 60 * 1000
    // Throttle slightly under the alarm interval: an inexact alarm
    // firing a few minutes early must not waste the tick and gap
    // successful checks to ~2h.
    private const val BG_CHECK_THROTTLE_MS = 50L * 60 * 1000

    /** Pure logic (unit-tested): notify once per new version. */
    fun shouldNotify(currentVersionCode: Int, releaseVersionCode: Int, lastNotifiedVersionCode: Int): Boolean =
        UpdateChecker.isUpdateAvailable(currentVersionCode, releaseVersionCode) &&
            releaseVersionCode != lastNotifiedVersionCode

    fun scheduleDailyCheck(
        context: Context,
        forceRearm: Boolean = false,
        onCheckDone: (() -> Unit)? = null
    ) {
        val now = System.currentTimeMillis()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!notificationsEnabled(context)) {
            // No hourly RTC_WAKEUP for a notification that can never
            // post. App-open / keyboard-show / Settings grant re-arm
            // once notifications are enabled.
            try {
                val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                alarm.cancel(
                    PendingIntent.getBroadcast(
                        context, REQUEST_CODE,
                        Intent(context, UpdateCheckReceiver::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
            } catch (_: Throwable) {
            }
            prefs.edit().putLong(KEY_NEXT_ALARM_MS, 0L).apply()
            onCheckDone?.invoke()
            return
        }
        // Do NOT push the alarm 24h ahead on every app open (that was
        // why the notification never came: opening Settings daily kept
        // deferring the alarm forever). Only (re)arm when no future
        // alarm is recorded.
        val recordedTrigger = prefs.getLong(KEY_NEXT_ALARM_MS, 0L)
        // forceRearm (boot): reboot/force-stop clears all alarms, so
        // a still-future recorded trigger proves nothing; re-arm at
        // the recorded time instead of skipping and going dead.
        if (forceRearm || recordedTrigger <= now ||
            recordedTrigger > now + BG_CHECK_INTERVAL_MS
        ) {
            val trigger = if (forceRearm && recordedTrigger > now &&
                recordedTrigger <= now + BG_CHECK_INTERVAL_MS
            ) recordedTrigger else now + BG_CHECK_INTERVAL_MS
            try {
                val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                val pending = PendingIntent.getBroadcast(
                    context, REQUEST_CODE,
                    Intent(context, UpdateCheckReceiver::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarm.setInexactRepeating(
                    AlarmManager.RTC_WAKEUP, trigger,
                    BG_CHECK_INTERVAL_MS, pending
                )
                prefs.edit().putLong(KEY_NEXT_ALARM_MS, trigger).apply()
            } catch (_: Throwable) {
            }
        }
        // Also check now if the background throttle allows. This uses
        // its own timestamp, separate from the in-app dialog check, so
        // an in-app fetch can no longer starve the notification.
        if (UpdateChecker.shouldAutoCheck(
                now, prefs.getLong(KEY_LAST_BG_CHECK_MS, 0L), BG_CHECK_THROTTLE_MS
            )
        ) {
            checkAndNotify(context.applicationContext, onCheckDone)
        } else {
            onCheckDone?.invoke()
        }
    }

    fun notificationsEnabled(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false
        return try {
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                return false
            }
            // App-level enabled is not enough: if the user blocked
            // just the "App updates" channel, notify() is silently
            // dropped yet the version was marked notified, so
            // unblocking later never re-notified that version.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                    as NotificationManager
                val channel = manager.getNotificationChannel(CHANNEL_ID)
                if (channel != null &&
                    channel.importance == NotificationManager.IMPORTANCE_NONE
                ) return false
                // The v2 channel must not resurrect notifications for
                // a user who blocked the old "App updates" channel:
                // until v2 exists, the old channel's opt-out stands.
                if (channel == null) {
                    val oldChannel = manager.getNotificationChannel(OLD_CHANNEL_ID)
                    if (oldChannel != null &&
                        oldChannel.importance == NotificationManager.IMPORTANCE_NONE
                    ) return false
                }
            }
            true
        } catch (_: Throwable) { true }
    }

    fun checkAndNotify(context: Context, onDone: (() -> Unit)? = null) {
        thread(name = "kiebord-update-check") {
            try {
                // Notification can't post: do NOT fetch, or fetch's
                // markChecked consumes the shared 24h throttle and
                // the in-app update dialog never shows either.
                if (!notificationsEnabled(context)) return@thread
                // Claim the throttle BEFORE fetching: stamping only
                // after a successful release meant offline / no-
                // release users fetched on every app open (schedule
                // runs from MainActivity) and alarm+open could fetch
                // and notify twice.
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putLong(KEY_LAST_BG_CHECK_MS, System.currentTimeMillis()).apply()
                val release = UpdateChecker.fetchLatestRelease(context, markChecked = false) ?: return@thread
                notifyIfUpdate(context, release)
            } catch (_: Throwable) {
                // Silent: next daily alarm retries.
            } finally {
                onDone?.invoke()
            }
        }
    }

    /**
     * Posts the update notification for [release] if it is newer and
     * this version has not been notified yet. Called from the
     * background check and from in-app checks, so finding an update
     * in Settings also leaves a notification. No-op without the
     * notification permission (never requested here — the user turns
     * it on from Settings > About > App updates).
     */
    fun notifyIfUpdate(context: Context, release: UpdateChecker.ReleaseInfo) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // Test and public markers are separate: notified for test
        // v92 must not suppress the promoted public v92 notification.
        val markerKey = if (release.isTest) KEY_NOTIFIED_TEST_VERSION else KEY_NOTIFIED_VERSION
        if (!shouldNotify(
                UpdateChecker.currentVersionCode(context), release.versionCode,
                prefs.getInt(markerKey, 0)
            )
        ) return
        if (!notificationsEnabled(context)) return
        // Mark notified only when the post actually went out: a
        // permission revoked between check and post (or a
        // SecurityException) used to mark it anyway, so that
        // version never notified again.
        val posted = notifyUpdate(
            context, release.versionName + if (release.isTest) " (test)" else ""
        )
        if (posted) prefs.edit().putInt(markerKey, release.versionCode).apply()
    }

    /** Force a check now (e.g. right after the user grants permission). */
    fun checkNow(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_LAST_BG_CHECK_MS, 0L).apply()
        checkAndNotify(context.applicationContext)
    }

    fun openNotificationSettings(context: Context) {
        try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            } else {
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + context.packageName)
                )
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Throwable) {
        }
    }

    private fun notifyUpdate(context: Context, versionName: String): Boolean {
        if (!notificationsEnabled(context)) return false
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID, "App updates", NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "New Kiebord version available (silent)"
                    setSound(null, null)
                    enableVibration(false)
                }
            )
        }
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            putExtra("navigate_to", "about")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context, REQUEST_CODE, tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Kiebord update available")
            .setContentText("Version $versionName is ready — tap to update")
            .setAutoCancel(true)
            // Silent = no sound/vibration (channel), but visible
            // in the shade: IMPORTANCE_LOW + setSilent collapsed it
            // so the user never saw new-build notifications.
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pending)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }
}

class UpdateCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        // Single path (boot re-arm + alarm tick): scheduleDailyCheck
        // already checks when the throttle allows; calling
        // checkAndNotify again fetched twice. goAsync keeps the
        // process alive for the background thread.
        val pending = goAsync()
        val isBoot = intent?.action == Intent.ACTION_BOOT_COMPLETED
        UpdateNotification.scheduleDailyCheck(
            context.applicationContext, forceRearm = isBoot
        ) {
            pending.finish()
        }
    }
}
