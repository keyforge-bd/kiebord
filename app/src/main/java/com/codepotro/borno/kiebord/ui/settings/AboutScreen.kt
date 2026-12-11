package com.codepotro.borno.kiebord.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.codepotro.borno.kiebord.R
import com.codepotro.borno.kiebord.update.UpdateCheckCard
import com.codepotro.borno.kiebord.update.UpdateChecker
import com.codepotro.borno.data.DebugLog

private const val GITHUB_REPO_URL = "https://github.com/JayedAhsan/Kiebord"
private const val GITHUB_ISSUES_URL = "https://github.com/JayedAhsan/Kiebord/issues"
private const val SUPPORT_URL = "https://jayed.me/support-kiebord"

private data class OpenSourceLib(
    val name: String,
    val author: String,
    val license: String,
    val description: String,
    val url: String = ""
)

private fun openUrl(context: Context, url: String) {
    if (url == "#" || url.isBlank()) {
        Toast.makeText(context, "Link coming soon", Toast.LENGTH_SHORT).show()
        return
    }
    val targetUrl = if (!url.startsWith("http://") && !url.startsWith("https://")) {
        "https://$url"
    } else {
        url
    }
    try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl))
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, "Could not open browser", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun AboutCircularButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit
) {
    val colors = LocalSettingsColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(88.dp)
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(containerColor)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun OpenSourceLicenseItem(lib: OpenSourceLib) {
    val colors = LocalSettingsColors.current
    val context = LocalContext.current
    val isClickable = lib.url.isNotBlank()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.inputBackground)
            .then(
                if (isClickable) {
                    Modifier.clickable { openUrl(context, lib.url) }
                } else Modifier
            )
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = lib.name,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.accent.copy(alpha = 0.15f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = lib.license,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.accent
                )
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = lib.author,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = lib.description,
            fontSize = 11.sp,
            color = colors.textSecondary.copy(alpha = 0.85f),
            lineHeight = 15.sp
        )
    }
}

@Composable
fun AboutScreen(
    onResetDefaults: () -> Unit = {},
    onBack: () -> Unit = {}
) {
    val scrollState = rememberScrollState()
    val context = LocalContext.current
    val colors = LocalSettingsColors.current

    var showLicensesDialog by remember { mutableStateOf(false) }
    var heroVersionTapCount by remember { mutableIntStateOf(0) }

    val openSourceLibraries = remember {
        listOf(
            OpenSourceLib(
                name = "AndroidX & Jetpack Compose",
                author = "Google LLC / The Android Open Source Project",
                license = "Apache 2.0",
                description = "Modern declarative UI toolkit, Material 3 design components, runtime lifecycle, and foundation utilities."
            ),
            OpenSourceLib(
                name = "AndroidX Emoji2 & EmojiPicker",
                author = "Google LLC / The Android Open Source Project",
                license = "Apache 2.0",
                description = "Emoji compatibility font renderer and integrated interactive emoji picker."
            ),
            OpenSourceLib(
                name = "emojilib",
                author = "Mu-An Chiou (muan) / contributors",
                license = "MIT",
                description = "Keyword dictionary for emoji search and exact keyword matching.",
                url = "https://github.com/muan/emojilib"
            ),
            OpenSourceLib(
                name = "Kotlin & Kotlin Coroutines",
                author = "JetBrains s.r.o. / Kotlin Foundation",
                license = "Apache 2.0",
                description = "Modern programming language and asynchronous coroutine primitives for concurrent processing."
            ),
            OpenSourceLib(
                name = "AndroidX DataStore",
                author = "Google LLC / The Android Open Source Project",
                license = "Apache 2.0",
                description = "Modern, transactional, thread-safe asynchronous key-value data storage solution."
            ),
            OpenSourceLib(
                name = "Rust Native Engine (memmap2, parking_lot, jni-rs)",
                author = "Various Contributors",
                license = "MIT / Apache 2.0",
                description = "High-performance memory mapping, synchronization primitives, and JNI bridge for the spatial typing core."
            ),
            OpenSourceLib(
                name = "AOSP LatinIME",
                author = "Google LLC / The Android Open Source Project",
                license = "Apache 2.0",
                description = "Reference keyboard service architecture, key event dispatching, and gesture typing pipeline from the Android Open Source Project.",
                url = "https://android.googlesource.com/platform/packages/inputmethods/LatinIME/"
            ),
            OpenSourceLib(
                name = "Khipro Classic & Khipro Dark (m17n Touchscreen Rules)",
                author = "Khipro Team (rank_coder)",
                license = "MIT",
                description = "Touchscreen-optimized m17n input method rules for Bangla typing (https://github.com/KhiproTeam/khipro-mim-touchscreen and https://github.com/KhiproTeam/khipro-dark-m17n).",
                url = "https://github.com/KhiproTeam/khipro-mim-touchscreen"
            ),
            OpenSourceLib(
                name = "BornoTSF & Bangla Layout Standards",
                author = "Jayed Ahsan Saad / Open Source Community",
                license = "GPL 3.0 / Open Standard",
                description = "Core phonetic transliteration engine ported from BornoTSF, alongside National (BSTI) and Probhat specifications."
            ),
            OpenSourceLib(
                name = "YellowMIST-Punct (Bangla voice punctuation model)",
                author = "Olaverse / YellowMIST contributors",
                license = "Apache 2.0",
                description = "Optional downloadable Bangla punctuation model for voice typing dari/comma (Settings > Voice Typing; int8 ONNX, runs fully offline).",
                url = "https://huggingface.co/olaverse/YellowMIST-Punct-1.0-INN"
            ),
            OpenSourceLib(
                name = "Edge-Punct-Casing (English voice punctuation model)",
                author = "Jian You (Cisco) / sherpa-onnx contributors",
                license = "Apache 2.0",
                description = "Optional downloadable English punctuation model for voice typing (Settings > Voice Typing; int8 ONNX, runs fully offline).",
                url = "https://huggingface.co/frankyoujian/Edge-Punct-Casing"
            ),
            OpenSourceLib(
                name = "ONNX Runtime",
                author = "Microsoft Corporation",
                license = "MIT",
                description = "On-device inference runtime for the Bangla voice punctuation model.",
                url = "https://onnxruntime.ai/"
            ),
            OpenSourceLib(
                name = "Material Symbols & Google Icons",
                author = "Google LLC",
                license = "Apache 2.0",
                description = "Standard system and keyboard icons designed by Google."
            )
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            title = {
                Text(
                    text = "Open Source Licenses",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Kiebord is the result of over 6 years of development on Borno Keyboard and heavily relies on its foundational source code and transliteration architecture, though Borno Keyboard itself is closed source. This codebase underwent an intensive AI-driven migration and heavy refactoring (transitioning from Java & C++ to modern Kotlin & Rust), with each change carefully reviewed and verified by me. Kiebord also proudly builds upon many remarkable open-source components. We gratefully acknowledge the following projects:",
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    openSourceLibraries.forEach { lib ->
                        OpenSourceLicenseItem(lib = lib)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicensesDialog = false }) {
                    Text(
                        text = "Close",
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accent
                    )
                }
            },
            containerColor = colors.dialogBackground,
            shape = RoundedCornerShape(20.dp)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 20.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        // Hero Brand Section
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = "Kiebord Logo",
                modifier = Modifier.size(84.dp)
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Kiebord",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )

            // Same hidden 7-tap test-channel toggle as the App updates
            // card: this hero line is the version text a user taps
            // first, and it used to do nothing (user 2026-12-10).
            Text(
                text = "Version " + remember(context) {
                    try {
                        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
                    } catch (_: Exception) { "?" }
                },
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = colors.textSecondary,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .clickable {
                        heroVersionTapCount++
                        if (heroVersionTapCount >= 7) {
                            heroVersionTapCount = 0
                            val on = UpdateChecker.toggleTestChannel(context)
                            Toast.makeText(
                                context,
                                if (on) "Test channel: On" else "Test channel: Off",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else if (heroVersionTapCount >= 3) {
                            val on = UpdateChecker.testChannelEnabled(context)
                            Toast.makeText(
                                context,
                                "${7 - heroVersionTapCount} more taps to turn " +
                                    "test channel ${if (on) "off" else "on"}",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                    .padding(horizontal = 24.dp, vertical = 8.dp)
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Kiebord (Borno Community Edition) is a FREE, Open Source IME for Android",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }

        Spacer(modifier = Modifier.height(28.dp))

        UpdateCheckCard()

        Spacer(modifier = Modifier.height(16.dp))

        // Debug log: event/error/timing only, no typed text or API key.
        var debugLogText by remember { mutableStateOf("") }
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text("Debug log", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            Text("Gemini result, panel events, crashes. No typed text or API key is logged.",
                fontSize = 12.sp, color = colors.textSecondary)
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(modifier = Modifier.clip(RoundedCornerShape(50)).background(colors.accent)
                    .clickable { debugLogText = DebugLog.read(context) }
                    .padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text("Show log", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(modifier = Modifier.clip(RoundedCornerShape(50)).background(colors.accent)
                    .clickable {
                        val log = DebugLog.read(context); debugLogText = log
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("Kiebord debug log", log))
                        Toast.makeText(context, "Debug log copied", Toast.LENGTH_SHORT).show()
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text("Copy log", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(modifier = Modifier.clip(RoundedCornerShape(50)).background(colors.accent)
                    .clickable {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Kiebord debug log")
                            putExtra(Intent.EXTRA_TEXT, DebugLog.read(context))
                        }
                        context.startActivity(Intent.createChooser(send, "Share debug log"))
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text("Share", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            // Opt-in bug upload (default OFF): only on explicit tap.
            val bugPrefs = remember { context.getSharedPreferences("kiebord_debug", Context.MODE_PRIVATE) }
            var bugUploadOn by remember { mutableStateOf(bugPrefs.getBoolean("bug_upload", false)) }
            var bugReportId by remember { mutableStateOf("") }
            var bugReportLink by remember { mutableStateOf("") }
            var bugSending by remember { mutableStateOf(false) }
            val bugScope = rememberCoroutineScope()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Bug report upload", fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary, modifier = Modifier.weight(1f))
                Box(modifier = Modifier.clip(RoundedCornerShape(50))
                    .background(if (bugUploadOn) colors.accent else colors.accent.copy(alpha = 0.25f))
                    .clickable {
                        bugUploadOn = !bugUploadOn
                        bugPrefs.edit().putBoolean("bug_upload", bugUploadOn).apply()
                    }
                    .padding(horizontal = 14.dp, vertical = 7.dp)) {
                    Text(if (bugUploadOn) "ON" else "OFF", color = Color.White,
                        fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            Text("Off by default. If ON and you tap Send, only the debug log above " +
                "(events, error codes, timings) is uploaded so Muse receives it automatically. " +
                "The report link is also shown below with a Copy link button. " +
                "Typed text and your API key are NEVER included.",
                fontSize = 12.sp, color = colors.textSecondary)
            if (bugUploadOn) {
                Spacer(modifier = Modifier.height(8.dp))
                Box(modifier = Modifier.clip(RoundedCornerShape(50)).background(colors.accent)
                    .clickable {
                        // In-flight guard: a double-tap ran two uploads
                        // in parallel and the slower one overwrote the
                        // result text last (stale "failed" over "sent").
                        if (bugSending) return@clickable
                        bugSending = true
                        bugReportId = "Sending…"
                        bugReportLink = ""
                        bugScope.launch {
                          try {
                            val (resultMessage, resultLink) = withContext(Dispatchers.IO) {
                                try {
                                    // User 2026-12-11: log app theke direct
                                    // pathano jay na. Old flow sent the raw
                                    // last 3000 chars to one free relay
                                    // (phone: HTTP 405 / timeout) with one
                                    // fallback and 4s/6s timeouts - too
                                    // tight on mobile data. Now: collapse
                                    // repeated panel events so the payload
                                    // is small and the crash lines survive,
                                    // then try relays in order until one
                                    // accepts. filebin verified 2026-12-11
                                    // (PUT, no account, link fetchable).
                                    val rawLog = DebugLog.read(context)
                                    if (rawLog.startsWith("(empty") || rawLog == "(unreadable)") {
                                        // Uploading the placeholder reported
                                        // "sent" for a content-free report.
                                        return@withContext ("Log ekhono empty — keyboard use kore " +
                                            "problem-ta abar ghoti-ye tarpor Send koro.") to ""
                                    }
                                    // Unique send header: the watcher
                                    // dedupes by content hash, so re-sending
                                    // an unchanged log was silently dropped
                                    // while the app claimed success.
                                    val log = "kiebord-bug-report send=" +
                                        System.currentTimeMillis() + "-" +
                                        (1..6).map {
                                            "abcdefghijklmnopqrstuvwxyz0123456789".random()
                                        }.joinToString("") + "\n" +
                                        DebugLog.collapseForUpload(rawLog)
                                    val body = log.toByteArray(Charsets.UTF_8)
                                    fun send(method: String, url: String, bytes: ByteArray,
                                             contentType: String): Pair<Int, String> {
                                        val conn = (java.net.URL(url)
                                            .openConnection() as java.net.HttpURLConnection).apply {
                                            requestMethod = method
                                            connectTimeout = 8000; readTimeout = 20000
                                            doOutput = true
                                            instanceFollowRedirects = false
                                            setFixedLengthStreamingMode(bytes.size)
                                            setRequestProperty("Content-Type", contentType)
                                            setRequestProperty("Accept", "application/json, text/plain")
                                            setRequestProperty("User-Agent",
                                                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36")
                                        }
                                        try {
                                            conn.outputStream.use { it.write(bytes) }
                                            val code = conn.responseCode
                                            // Cap the body read: a relay
                                            // answering with an endless /
                                            // huge body must not OOM or
                                            // hang the upload (readTimeout
                                            // is per-read, not overall).
                                            val resp = (if (code in 200..299) conn.inputStream else conn.errorStream)
                                                ?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                                                    val sb = StringBuilder()
                                                    val buf = CharArray(4096)
                                                    while (sb.length < 65_536) {
                                                        val n = reader.read(buf)
                                                        if (n < 0) break
                                                        sb.append(buf, 0, n)
                                                    }
                                                    sb.toString()
                                                } ?: ""
                                            val location = conn.getHeaderField("Location") ?: ""
                                            return code to if (resp.isNotBlank()) resp else location
                                        } finally {
                                            conn.disconnect()
                                        }
                                    }
                                    suspend fun attempt(block: () -> String?): String? {
                                        // Consent is checked before EVERY
                                        // relay: toggling upload OFF or
                                        // leaving the screen mid-flight
                                        // must stop further uploads, not
                                        // run all five relays to the end.
                                        currentCoroutineContext().ensureActive()
                                        if (!bugPrefs.getBoolean("bug_upload", false)) {
                                            throw CancellationException("bug upload turned off")
                                        }
                                        return try { block() } catch (e: CancellationException) {
                                            throw e
                                        } catch (_: Throwable) { null }
                                    }
                                    // Auto watcher inbox (user 2026-12-11:
                                    // "oi link copy kora zay na, emon system
                                    // koro ami pathale tumi auto porte
                                    // parba"). Upload to a daily-rotating
                                    // filebin inbox whose name is derived
                                    // from the UTC date; Muse's watcher
                                    // polls today/yesterday/tomorrow bins
                                    // and reads new logs automatically -
                                    // no link for the user to copy. The
                                    // derivation phrase is in public source,
                                    // so this is casual-privacy + spam
                                    // filtering, not secrecy: the log still
                                    // contains events/crashes only, never
                                    // typed text or API keys, and bins
                                    // expire on filebin after ~7 days.
                                    val inboxSent = attempt {
                                        val utcDate = java.text.SimpleDateFormat(
                                            "yyyy-MM-dd", java.util.Locale.US).apply {
                                            timeZone = java.util.TimeZone.getTimeZone("UTC")
                                        }.format(java.util.Date())
                                        val digest = java.security.MessageDigest
                                            .getInstance("SHA-256")
                                            .digest("kiebord-log-inbox-v1:$utcDate"
                                                .toByteArray(Charsets.UTF_8))
                                        val inboxBin = "kiebord-" + digest.joinToString("") {
                                            "%02x".format(it)
                                        }.take(20)
                                        val fileName = "log-" + System.currentTimeMillis() +
                                            "-" + (1..6).map {
                                                "abcdefghijklmnopqrstuvwxyz0123456789".random()
                                            }.joinToString("") + ".txt"
                                        val (code, resp) = send("PUT",
                                            "https://filebin.net/$inboxBin/$fileName", body,
                                            "text/plain; charset=utf-8")
                                        // A captive portal / intercepting
                                        // proxy answering 200 with a login
                                        // page is not a delivered log.
                                        val looksHtml = resp.trimStart().startsWith("<")
                                        if (code in 200..299 && !looksHtml)
                                            "https://filebin.net/$inboxBin/$fileName" else null
                                    }
                                    if (inboxSent != null) {
                                        // User 2026-12-11: link-ta-o thaka
                                        // uchit, copy link system-ta-o dorkar.
                                        // Auto watcher stays; the direct link
                                        // is shown too with a Copy link button.
                                        return@withContext ("Log sent ✓ — Muse will get it " +
                                            "automatically.\n$inboxSent") to inboxSent
                                    }
                                    val bin = "kiebord-" + (1..12).map {
                                        "abcdefghijklmnopqrstuvwxyz0123456789".random()
                                    }.joinToString("")
                                    val link = attempt {
                                        val (code, resp) = send("PUT",
                                            "https://filebin.net/$bin/log.txt", body,
                                            "text/plain; charset=utf-8")
                                        if (code in 200..299 && !resp.trimStart().startsWith("<"))
                                            "https://filebin.net/$bin/log.txt" else null
                                    } ?: attempt {
                                        val (code, resp) = send("POST", "https://paste.rs/", body,
                                            "text/plain; charset=utf-8")
                                        val url = resp.trim()
                                        if (code in 200..299 && url.startsWith("http")) url else null
                                    } ?: attempt {
                                        val form = "syntax=text&expiry_days=30&content=" +
                                            java.net.URLEncoder.encode(log, "UTF-8")
                                        val (code, resp) = send("POST", "https://dpaste.com/api/v2/",
                                            form.toByteArray(Charsets.UTF_8),
                                            "application/x-www-form-urlencoded")
                                        val url = resp.trim()
                                        if ((code in 200..399) && url.startsWith("http")) url else null
                                    } ?: attempt {
                                        val payload = org.json.JSONObject()
                                            .put("name", "kiebord-bug-report")
                                            .put("data", org.json.JSONObject()
                                                .put("log", log)
                                                .put("ts", System.currentTimeMillis()))
                                            .toString()
                                        val (code, resp) = send("POST",
                                            "https://api.restful-api.dev/objects",
                                            payload.toByteArray(Charsets.UTF_8),
                                            "application/json; charset=utf-8")
                                        val id = try {
                                            org.json.JSONObject(resp).optString("id")
                                        } catch (_: Throwable) { "" }
                                        if (code in 200..299 && id.isNotBlank()) id else null
                                    }
                                    if (link != null) {
                                        ("Report ID: $link — chat-e ei link-ta pathao") to link
                                    } else {
                                        ("Upload failed — sob relay fail korlo. Wi-Fi-te abar try koro, " +
                                            "na hole Copy log diye chat-e paste koro.") to ""
                                    }
                                } catch (e: CancellationException) {
                                    // Leaving the screen / toggling OFF
                                    // cancels: never swallow it into a
                                    // fake "failed" or keep uploading.
                                    throw e
                                } catch (e: Throwable) {
                                    "Upload failed — Wi-Fi-te abar try koro, na hole Copy log diye chat-e paste koro." to ""
                                }
                            }
                            bugReportId = resultMessage
                            bugReportLink = resultLink
                          } catch (e: CancellationException) {
                            bugReportId = "Upload cancelled."
                            throw e
                          } finally {
                            bugSending = false
                          }
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text("Send bug report", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                if (bugReportId.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(bugReportId, fontSize = 12.sp, color = colors.textSecondary)
                }
                if (bugReportLink.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(modifier = Modifier.clip(RoundedCornerShape(50)).background(colors.accent)
                        .clickable {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE)
                                as android.content.ClipboardManager
                            cm.setPrimaryClip(android.content.ClipData.newPlainText(
                                "Kiebord report link", bugReportLink))
                            Toast.makeText(context, "Report link copied",
                                Toast.LENGTH_SHORT).show()
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text("Copy link", color = Color.White, fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (debugLogText.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(debugLogText, fontSize = 11.sp, color = colors.textSecondary,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(colors.accent.copy(alpha = 0.08f)).padding(10.dp))
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        SettingsCategoryHeader(title = "About & Licensing")

        SettingsGroup {
            SettingsNavigationItem(
                title = "Maintainer",
                subtitle = "Jayed Ahsan Saad (Codepotro)",
                icon = Icons.Outlined.Person,
                position = GroupPosition.TOP,
                onClick = { openUrl(context, "https://jayed.me") }
            )

            SettingsNavigationItem(
                title = "Contributor",
                subtitle = "keyforge-bd",
                icon = Icons.Outlined.Person,
                position = GroupPosition.MIDDLE,
                onClick = { openUrl(context, "https://github.com/keyforge-bd") }
            )

            SettingsNavigationItem(
                title = "License",
                subtitle = "GNU General Public License v3.0",
                icon = Icons.Outlined.Policy,
                position = GroupPosition.MIDDLE,
                onClick = { openUrl(context, GITHUB_REPO_URL) }
            )

            SettingsNavigationItem(
                title = "Open Source Licenses",
                subtitle = "Third-party libraries, tools & notices",
                icon = Icons.Outlined.Code,
                position = GroupPosition.BOTTOM,
                onClick = { showLicensesDialog = true }
            )
        }

        Spacer(modifier = Modifier.height(32.dp))

        // Circular Action Buttons with text labels below
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Top
        ) {
            // Git Repo button
            AboutCircularButton(
                icon = Icons.Outlined.Code,
                label = "Git Repo",
                containerColor = colors.iconBackground,
                contentColor = colors.textPrimary,
                onClick = { openUrl(context, GITHUB_REPO_URL) }
            )

            // Report Issue button
            AboutCircularButton(
                icon = Icons.Outlined.BugReport,
                label = "Report Issue",
                containerColor = colors.iconBackground,
                contentColor = colors.textPrimary,
                onClick = { openUrl(context, GITHUB_ISSUES_URL) }
            )

            // Support button with warm golden yellow branding
            AboutCircularButton(
                icon = Icons.Outlined.Coffee,
                label = "Support",
                containerColor = Color(0xFFFFAF02),
                contentColor = Color(0xFF1F1200),
                onClick = { openUrl(context, SUPPORT_URL) }
            )
        }

        Spacer(modifier = Modifier.height(32.dp))
    }
}
