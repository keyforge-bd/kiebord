package com.codepotro.borno.kiebord.update

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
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
    private const val CHANNEL_ID = "kiebord_updates"
    private const val NOTIFICATION_ID = 2401
    private const val REQUEST_CODE = 2401

    fun scheduleDailyCheck(context: Context, onCheckDone: (() -> Unit)? = null) {
        try {
            val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pending = PendingIntent.getBroadcast(
                context, REQUEST_CODE,
                Intent(context, UpdateCheckReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarm.setInexactRepeating(
                AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + UpdateChecker.AUTO_CHECK_INTERVAL_MS,
                UpdateChecker.AUTO_CHECK_INTERVAL_MS,
                pending
            )
        } catch (_: Throwable) {
        }
        // Also check now if the daily throttle allows (first run / stale).
        if (UpdateChecker.shouldAutoCheck(
                System.currentTimeMillis(), UpdateChecker.lastCheckMs(context)
            )
        ) {
            checkAndNotify(context.applicationContext, onCheckDone)
        } else {
            onCheckDone?.invoke()
        }
    }

    private fun canPostNotification(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false
        return try {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        } catch (_: Throwable) { true }
    }

    fun checkAndNotify(context: Context, onDone: (() -> Unit)? = null) {
        thread(name = "kiebord-update-check") {
            try {
                // Notification can't post: do NOT fetch, or fetch's
                // markChecked consumes the shared 24h throttle and
                // the in-app update dialog never shows either.
                if (!canPostNotification(context)) return@thread
                val release = UpdateChecker.fetchLatestRelease(context) ?: return@thread
                if (!UpdateChecker.isUpdateAvailable(
                        UpdateChecker.currentVersionCode(context), release.versionCode
                    )
                ) return@thread
                notifyUpdate(context, release.versionName)
            } catch (_: Throwable) {
                // Silent: next daily alarm retries.
            } finally {
                onDone?.invoke()
            }
        }
    }

    private fun notifyUpdate(context: Context, versionName: String) {
        if (!canPostNotification(context)) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID, "App updates", NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "New Kiebord version available" }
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
            .setContentIntent(pending)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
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
        UpdateNotification.scheduleDailyCheck(context.applicationContext) {
            pending.finish()
        }
    }
}
