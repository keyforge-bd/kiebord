package com.codepotro.borno.kiebord.update

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: UpdateChecker.ReleaseInfo) : UpdateState
    data class Downloading(val release: UpdateChecker.ReleaseInfo, val percent: Int) : UpdateState
    data class Ready(val release: UpdateChecker.ReleaseInfo, val file: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

private fun formatSize(bytes: Long): String =
    if (bytes <= 0) "" else " • %.1f MB".format(bytes / 1_000_000.0)

/**
 * "Check for updates" card for Settings → About.
 * Manual check always; also auto-checks once when the card first shows
 * if the daily throttle allows.
 */
@Composable
fun UpdateCheckCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<UpdateState>(UpdateState.Idle) }
    var downloadPercent by remember { mutableIntStateOf(0) }
    var notificationsOn by remember {
        mutableStateOf(UpdateNotification.notificationsEnabled(context))
    }
    // Test channel (user's phone only): hidden opt-in, tap the
    // "Current version" line 7 times. Default OFF = public channel,
    // test builds are never offered. See UpdateChecker.
    var testChannelOn by remember {
        mutableStateOf(UpdateChecker.testChannelEnabled(context))
    }
    var versionTapCount by remember { mutableIntStateOf(0) }
    var recheckPending by remember { mutableStateOf(false) }
    // Permission is requested ONLY from this Settings button tap,
    // never on first open (user removed the first-open prompt).
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsOn = UpdateNotification.notificationsEnabled(context)
        if (granted) UpdateNotification.checkNow(context)
    }
    DisposableEffect(context) {
        val owner = context as? LifecycleOwner
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsOn = UpdateNotification.notificationsEnabled(context)
            }
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }

    fun check() {
        if (state is UpdateState.Downloading) return
        if (state is UpdateState.Checking) {
            // Toggling the test channel mid-check (hero line) used to
            // be dropped, leaving the stale public-only result on
            // screen. Queue one re-check for when this one lands.
            recheckPending = true
            return
        }
        state = UpdateState.Checking
        scope.launch {
            try {
                val release = withContext(Dispatchers.IO) {
                    UpdateChecker.fetchLatestRelease(context)
                }
                val current = UpdateChecker.currentVersionCode(context)
                state = if (release != null &&
                    UpdateChecker.isUpdateAvailable(current, release.versionCode)
                ) {
                    UpdateNotification.notifyIfUpdate(context, release)
                    UpdateState.Available(release)
                } else {
                    UpdateState.UpToDate
                }
            } catch (e: Exception) {
                state = UpdateState.Failed(e.message ?: "Update check failed")
            }
            if (recheckPending) {
                recheckPending = false
                check()
            }
        }
    }

    fun download(release: UpdateChecker.ReleaseInfo) {
        downloadPercent = 0
        state = UpdateState.Downloading(release, 0)
        scope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    UpdateChecker.downloadApk(context, release) { percent ->
                        if (percent >= 0) downloadPercent = percent
                    }
                }
                state = UpdateState.Ready(release, file)
                if (UpdateChecker.canInstallPackages(context)) {
                    UpdateChecker.installApk(context, file)
                }
            } catch (e: Exception) {
                state = UpdateState.Failed(e.message ?: "Download failed")
            }
        }
    }

    // The hero "Version x" line at the top of About toggles the same
    // test channel (user tapped that line and nothing happened — it
    // was not wired). Stay in sync and re-check when it flips.
    DisposableEffect(context) {
        val prefs = context.getSharedPreferences(
            UpdateChecker.PREFS, Context.MODE_PRIVATE
        )
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == UpdateChecker.KEY_TEST_CHANNEL) {
                testChannelOn = UpdateChecker.testChannelEnabled(context)
                check()
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (UpdateChecker.shouldAutoCheck(
                System.currentTimeMillis(), UpdateChecker.lastCheckMs(context)
            )
        ) {
            check()
        }
    }

    Card(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "App updates",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            // Full-width, tall tap target + feedback: the bare text
            // line was a tiny target with no sign taps were counting,
            // so 7 taps felt like nothing happened (user 2026-12-10).
            Text(
                text = "Current version ${UpdateChecker.currentVersionName(context)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        versionTapCount++
                        if (versionTapCount >= 7) {
                            versionTapCount = 0
                            testChannelOn = UpdateChecker.toggleTestChannel(context)
                            Toast.makeText(
                                context,
                                if (testChannelOn) "Test channel: On"
                                else "Test channel: Off",
                                Toast.LENGTH_SHORT
                            ).show()
                            // No explicit check(): the prefs
                            // listener above already re-checks;
                            // calling both fetched twice.
                        } else if (versionTapCount >= 3) {
                            Toast.makeText(
                                context,
                                "${7 - versionTapCount} more taps to turn " +
                                    "test channel ${if (testChannelOn) "off" else "on"}",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                    .padding(vertical = 8.dp)
            )
            if (testChannelOn) {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Test channel: On — test builds appear here",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        testChannelOn = false
                        // Prefs listener re-checks; no second fetch.
                        UpdateChecker.setTestChannelEnabled(context, false)
                    }) { Text("Turn off") }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (notificationsOn) {
                        "Update notifications: On"
                    } else {
                        "Update notifications: Off"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                if (!notificationsOn) {
                    OutlinedButton(onClick = {
                        if (Build.VERSION.SDK_INT >= 33) {
                            notificationPermissionLauncher.launch(
                                android.Manifest.permission.POST_NOTIFICATIONS
                            )
                        } else {
                            UpdateNotification.openNotificationSettings(context)
                        }
                    }) { Text("Turn on") }
                }
            }
            if (!notificationsOn) {
                Text(
                    text = "Turn on to get a notification when a new version is ready.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(12.dp))

            when (val s = state) {
                UpdateState.Idle -> {
                    Button(onClick = { check() }) { Text("Check for updates") }
                }
                UpdateState.Checking -> {
                    Text("Checking for updates…", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                UpdateState.UpToDate -> {
                    Text(
                        "You're on the latest version ✓",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { check() }) { Text("Check again") }
                }
                is UpdateState.Available -> {
                    Text(
                        "New version ${s.release.versionName}" +
                            (if (s.release.isTest) " (test)" else "") +
                            " available" + formatSize(s.release.sizeBytes),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { download(s.release) }) {
                        Text("Download & install")
                    }
                }
                is UpdateState.Downloading -> {
                    Text(
                        "Downloading ${s.release.versionName}… $downloadPercent%",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { downloadPercent / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                is UpdateState.Ready -> {
                    if (UpdateChecker.canInstallPackages(context)) {
                        Text(
                            "Downloaded ${s.release.versionName}. If the installer " +
                                "didn't open, tap Install.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { UpdateChecker.installApk(context, s.file) }) {
                            Text("Install update")
                        }
                    } else {
                        Text(
                            "Downloaded ${s.release.versionName}. Allow Kiebord to " +
                                "install apps, then tap Install.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = {
                            UpdateChecker.openInstallPermissionSettings(context)
                        }) { Text("Allow install permission") }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = { UpdateChecker.installApk(context, s.file) }) {
                            Text("Install update")
                        }
                    }
                }
                is UpdateState.Failed -> {
                    Text(
                        "Update check failed: ${s.message}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { check() }) { Text("Retry") }
                }
            }
        }
    }
}

/**
 * Silent auto-check when Settings opens (throttled to once a day).
 * Shows a dialog only when a newer version exists; errors stay silent.
 * Place once near the settings root.
 */
@Composable
fun UpdateAutoCheckDialog() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var available by remember { mutableStateOf<UpdateChecker.ReleaseInfo?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var downloadPercent by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    // Downloaded APK kept when install permission is missing, so granting
    // it and coming back offers Install instead of a dead end + re-download.
    var downloadedFile by remember { mutableStateOf<java.io.File?>(null) }

    LaunchedEffect(Unit) {
        if (!UpdateChecker.shouldAutoCheck(
                System.currentTimeMillis(), UpdateChecker.lastCheckMs(context)
            )
        ) {
            return@LaunchedEffect
        }
        try {
            val release = withContext(Dispatchers.IO) {
                UpdateChecker.fetchLatestRelease(context)
            }
            if (release != null && UpdateChecker.isUpdateAvailable(
                    UpdateChecker.currentVersionCode(context), release.versionCode
                )
            ) {
                UpdateNotification.notifyIfUpdate(context, release)
                available = release
            }
        } catch (_: Exception) {
            // Silent: auto-check must never nag on network errors.
        }
    }

    val release = available ?: return
    AlertDialog(
        onDismissRequest = { if (!downloading) available = null },
        title = { Text("Update available") },
        text = {
            Column {
                Text(
                    "Kiebord ${release.versionName}" +
                        (if (release.isTest) " (test)" else "") + " is available" +
                        formatSize(release.sizeBytes) +
                        ". Settings and clipboard stay as they are."
                )
                if (downloading) {
                    Spacer(Modifier.height(12.dp))
                    Text("Downloading… $downloadPercent%")
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { downloadPercent / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                error?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !downloading,
                onClick = {
                    val ready = downloadedFile
                    if (ready != null && ready.exists()) {
                        if (UpdateChecker.canInstallPackages(context)) {
                            available = null
                            downloadedFile = null
                            UpdateChecker.installApk(context, ready)
                        } else {
                            UpdateChecker.openInstallPermissionSettings(context)
                        }
                        return@Button
                    }
                    downloading = true
                    error = null
                    downloadPercent = 0
                    scope.launch {
                        try {
                            val file = withContext(Dispatchers.IO) {
                                UpdateChecker.downloadApk(context, release) { percent ->
                                    if (percent >= 0) downloadPercent = percent
                                }
                            }
                            downloading = false
                            if (UpdateChecker.canInstallPackages(context)) {
                                available = null
                                UpdateChecker.installApk(context, file)
                            } else {
                                downloadedFile = file
                                error = "Downloaded. Allow installing apps from Kiebord, " +
                                    "then tap Install."
                                UpdateChecker.openInstallPermissionSettings(context)
                            }
                        } catch (e: Exception) {
                            downloading = false
                            error = "Download failed: ${e.message ?: "unknown error"}"
                        }
                    }
                }
            ) { Text(if (downloadedFile != null) "Install" else "Download & install") }
        },
        dismissButton = {
            TextButton(
                enabled = !downloading,
                onClick = { available = null }
            ) { Text("Later") }
        }
    )
}
