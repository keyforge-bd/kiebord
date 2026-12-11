package com.codepotro.borno.kiebord.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.codepotro.borno.data.ProviderQuotaState
import com.codepotro.borno.data.prefs.KiebordPreferences
import com.codepotro.borno.data.voice.EnglishPunctuationPack
import com.codepotro.borno.data.voice.PunctuationPack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun VoiceTypingScreen(
    preferences: KiebordPreferences,
    onUpdateVoiceTypingEnabled: (Boolean) -> Unit,
    onUpdateVoiceTypingProvider: (String) -> Unit,
    onUpdateVoicePunctuationMode: (String) -> Unit = {}
) {
    val scrollState = rememberScrollState()
    val colors = LocalSettingsColors.current
    val context = LocalContext.current

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
    }
    // Grant/revoke in Android Settings must reflect on return.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasMicPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }


    // Bangla punctuation model download pack (optional, ~16 MB).
    // Dari/comma source is selected separately below: Google, Pause,
    // or YellowMIST (downloaded model, fully offline). Downloading
    // the model selects YellowMIST; deleting it returns to Pause.
    val scope = rememberCoroutineScope()
    var punctInstalled by remember { mutableStateOf(PunctuationPack.isInstalled(context)) }
    var punctDownloading by remember { mutableStateOf(false) }
    var punctProgress by remember { mutableStateOf(0) }
    var punctError by remember { mutableStateOf(false) }
    var punctEnInstalled by remember {
        mutableStateOf(EnglishPunctuationPack.isInstalled(context))
    }
    var punctEnDownloading by remember { mutableStateOf(false) }
    var punctEnProgress by remember { mutableStateOf(0) }
    var punctEnError by remember { mutableStateOf(false) }
    // Gemini/Groq credit state (exhausted / reset estimate /
    // reset done), refreshed on resume and every 30s while open
    // so the countdown and the reset flip show live.
    var quotaNowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            quotaNowMs = System.currentTimeMillis()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        quotaNowMs = System.currentTimeMillis()
        punctInstalled = PunctuationPack.isInstalled(context)
        punctEnInstalled = EnglishPunctuationPack.isInstalled(context)
    }

    fun downloadEnglishModel() {
        if (punctEnInstalled || punctEnDownloading) return
        punctEnDownloading = true
        punctEnError = false
        punctEnProgress = 0
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    EnglishPunctuationPack.downloadAndInstall(context) { pct ->
                        punctEnProgress = pct
                    }
                }
                punctEnInstalled = true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                punctEnError = true
            } finally {
                punctEnDownloading = false
            }
        }
    }

    fun deleteEnglishModel() {
        scope.launch {
            withContext(Dispatchers.IO) { EnglishPunctuationPack.delete(context) }
            punctEnInstalled = false
            punctEnError = false
        }
    }

    // Latest mode, readable from the download coroutine: the
    // captured preferences snapshot never changes mid-download.
    val latestPunctuationMode by rememberUpdatedState(
        preferences.voicePunctuationMode
    )

    fun downloadPunctuationModel() {
        if (punctInstalled || punctDownloading) return
        val modeAtStart = preferences.voicePunctuationMode
        punctDownloading = true
        punctError = false
        punctProgress = 0
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    PunctuationPack.downloadAndInstall(context) { pct ->
                        punctProgress = pct
                    }
                }
                punctInstalled = true
                // Download korle Yellow: a finished download selects
                // the YellowMIST mode by itself — unless the user
                // picked Google/Pause while it was downloading;
                // that explicit choice wins over the auto-select.
                if (latestPunctuationMode == modeAtStart) {
                    onUpdateVoicePunctuationMode(
                        KiebordPreferences.VOICE_PUNCTUATION_YELLOW
                    )
                }
            } catch (e: CancellationException) {
                // Screen left mid-download: not a download failure
                // (the blocking download itself continues and the
                // pack installs; ON_RESUME refreshes the state).
                throw e
            } catch (_: Throwable) {
                punctError = true
            } finally {
                punctDownloading = false
            }
        }
    }

    fun deletePunctuationModel() {
        scope.launch {
            withContext(Dispatchers.IO) { PunctuationPack.delete(context) }
            punctInstalled = false
            punctError = false
            // Yellow cannot run without its model: fall back to
            // Google speech punctuation (user 2026-12-12) instead
            // of leaving a dead selection.
            if (latestPunctuationMode ==
                KiebordPreferences.VOICE_PUNCTUATION_YELLOW
            ) {
                onUpdateVoicePunctuationMode(
                    KiebordPreferences.VOICE_PUNCTUATION_GOOGLE
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(4.dp))

        // 1. Master Toggle
        SettingsGroup {
            SettingsToggleItem(
                title = "Enable Voice Typing",
                subtitle = "Show microphone voice key on keyboard toolbar for dictation",
                icon = Icons.Outlined.Mic,
                checked = preferences.voiceTypingEnabled,
                position = GroupPosition.ALONE,
                onCheckedChange = onUpdateVoiceTypingEnabled
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // 2. Provider Selection
        SettingsCategoryHeader(title = "Speech Recognition Provider")

        SettingsGroup {
            SettingsRadioOption(
                title = "Google Speech Recognizer",
                subtitle = "Default speech recognition engine with live continuous dictation",
                selected = preferences.voiceTypingProvider == KiebordPreferences.VOICE_PROVIDER_GOOGLE,
                position = GroupPosition.ALONE,
                onSelect = { onUpdateVoiceTypingProvider(KiebordPreferences.VOICE_PROVIDER_GOOGLE) }
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // 3. Dari/comma source: exactly one of Google / Pause /
        // YellowMIST runs. YellowMIST needs its downloaded model;
        // tapping it before download starts that download and the
        // mode is selected when the download finishes.
        SettingsCategoryHeader(title = "Voice Punctuation (Dari / Comma)")

        SettingsGroup {
            SettingsRadioOption(
                title = "Google",
                subtitle = "Only the punctuation Google speech recognition gives",
                selected = preferences.voicePunctuationMode ==
                    KiebordPreferences.VOICE_PUNCTUATION_GOOGLE,
                position = GroupPosition.TOP,
                onSelect = {
                    onUpdateVoicePunctuationMode(
                        KiebordPreferences.VOICE_PUNCTUATION_GOOGLE
                    )
                }
            )
            SettingsRadioOption(
                title = "Pause",
                subtitle = "Comma on a short pause, dari or ? at the end",
                selected = preferences.voicePunctuationMode ==
                    KiebordPreferences.VOICE_PUNCTUATION_PAUSE,
                position = GroupPosition.MIDDLE,
                onSelect = {
                    onUpdateVoicePunctuationMode(
                        KiebordPreferences.VOICE_PUNCTUATION_PAUSE
                    )
                }
            )
            SettingsRadioOption(
                title = "KeyForgePunct (test)",
                subtitle = when {
                    punctDownloading ->
                        "Downloading the offline model… $punctProgress%"
                    punctInstalled ->
                        "Test model, comma still weak (Bangla dari/comma, English if its pack is installed)"
                    else ->
                        "Tap to download the offline model (about 16 MB), " +
                            "then KeyForgePunct is selected"
                },
                selected = preferences.voicePunctuationMode ==
                    KiebordPreferences.VOICE_PUNCTUATION_YELLOW,
                position = GroupPosition.MIDDLE,
                onSelect = {
                    if (punctInstalled) {
                        onUpdateVoicePunctuationMode(
                            KiebordPreferences.VOICE_PUNCTUATION_YELLOW
                        )
                    } else {
                        downloadPunctuationModel()
                    }
                }
            )
            SettingsRadioOption(
                title = "Gemini",
                subtitle = "Dictated text is sent with your API keys " +
                    "(Settings > Translator). Gemini runs first; if its " +
                    "limit ends, Groq takes over automatically, and " +
                    "Gemini returns when the limit resets. If both " +
                    "limits end, on-device punctuation continues and " +
                    "the mic stays on. Long-press the voice-bar logo " +
                    "to switch provider; the choice is saved.",
                selected = preferences.voicePunctuationMode ==
                    KiebordPreferences.VOICE_PUNCTUATION_GEMINI,
                position = GroupPosition.MIDDLE,
                onSelect = {
                    onUpdateVoicePunctuationMode(
                        KiebordPreferences.VOICE_PUNCTUATION_GEMINI
                    )
                }
            )
            SettingsRadioOption(
                title = "Groq",
                subtitle = "Groq runs first; if its limit ends, " +
                    "Gemini takes over automatically, and Groq " +
                    "returns when the limit resets. If both limits " +
                    "end, on-device punctuation continues.",
                selected = preferences.voicePunctuationMode ==
                    KiebordPreferences.VOICE_PUNCTUATION_GROQ,
                position = GroupPosition.BOTTOM,
                onSelect = {
                    onUpdateVoicePunctuationMode(
                        KiebordPreferences.VOICE_PUNCTUATION_GROQ
                    )
                }
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Gemini/Groq credit: exhausted, when it resets
        // (estimate), and reset done (user 2026-12-11).
        SettingsCategoryHeader(title = "Gemini / Groq Credit")
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = colors.cardBackground
            ),
            border = BorderStroke(1.dp, colors.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp)
            ) {
                ProviderCreditRow(
                    label = "Gemini",
                    info = ProviderQuotaState.info(context, "gemini", quotaNowMs),
                    nowMs = quotaNowMs
                )
                Spacer(modifier = Modifier.height(12.dp))
                ProviderCreditRow(
                    label = "Groq",
                    info = ProviderQuotaState.info(context, "groq", quotaNowMs),
                    nowMs = quotaNowMs
                )
                Text(
                    text = "Reset time is an estimate — the provider does " +
                        "not give an exact time. After it passes, the " +
                        "keyboard tries again and switches back by itself.",
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // 4. Bangla Punctuation Model (download pack)
        SettingsCategoryHeader(title = "Bangla Punctuation Model")

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (punctInstalled) colors.activeCardBg else colors.cardBackground
            ),
            border = BorderStroke(
                1.dp,
                if (punctInstalled) colors.activeCardBorder else colors.cardBorder
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (punctInstalled) {
                        Icons.Outlined.CheckCircle
                    } else {
                        Icons.Outlined.Download
                    },
                    contentDescription = null,
                    tint = if (punctInstalled) colors.activeCardIcon else colors.textSecondary,
                    modifier = Modifier.size(32.dp)
                )

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (punctInstalled) {
                            "Punctuation Model Installed"
                        } else {
                            "Download Punctuation Model"
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (punctInstalled) colors.activeCardText else colors.textPrimary
                    )
                    Text(
                        text = when {
                            punctDownloading -> "Downloading… $punctProgress%"
                            punctError -> "Download failed. Check your internet and try again."
                            punctInstalled &&
                                preferences.voicePunctuationMode ==
                                KiebordPreferences.VOICE_PUNCTUATION_YELLOW ->
                                "KeyForgePunct (test) is selected above and runs fully offline. Comma is still weak."
                            punctInstalled ->
                                "Model downloaded. Select KeyForgePunct (test) above to use it."
                            else -> "Better Bangla dari/comma in voice typing, fully " +
                                "offline after download (KeyForgePunct test model, comma weak, about " +
                                "16 MB). Downloading selects KeyForgePunct; " +
                                "Google and Pause work without it."
                        },
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = if (punctInstalled) {
                            colors.activeCardSubtext
                        } else {
                            colors.textSecondary
                        },
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (punctInstalled) {
                            deletePunctuationModel()
                        } else {
                            downloadPunctuationModel()
                        }
                    },
                    enabled = !punctDownloading,
                    shape = CircleShape,
                    modifier = Modifier.height(36.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = androidx.compose.ui.graphics.Color.White
                    )
                ) {
                    Text(
                        text = when {
                            punctDownloading -> "$punctProgress%"
                            punctInstalled -> "Delete"
                            punctError -> "Retry"
                            else -> "Download"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }


        Spacer(modifier = Modifier.height(20.dp))

        // 4b. English Punctuation Model (download pack)
        SettingsCategoryHeader(title = "English Punctuation Model")

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (punctEnInstalled) colors.activeCardBg else colors.cardBackground
            ),
            border = BorderStroke(
                1.dp,
                if (punctEnInstalled) colors.activeCardBorder else colors.cardBorder
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (punctEnInstalled) {
                        Icons.Outlined.CheckCircle
                    } else {
                        Icons.Outlined.Download
                    },
                    contentDescription = null,
                    tint = if (punctEnInstalled) colors.activeCardIcon else colors.textSecondary,
                    modifier = Modifier.size(32.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (punctEnInstalled) {
                            "English Model Installed"
                        } else {
                            "Download English Model"
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (punctEnInstalled) colors.activeCardText else colors.textPrimary
                    )
                    Text(
                        text = when {
                            punctEnDownloading -> "Downloading… $punctEnProgress%"
                            punctEnError -> "Download failed. Check your internet and try again."
                            punctEnInstalled ->
                                "English voice punctuation runs offline in " +
                                    "YellowMIST/Gemini mode. Delete returns English to the Pause rule."
                            else -> "Better English comma/period/question in voice " +
                                "typing, fully offline after download " +
                                "(Edge-Punct model, about 8 MB)."
                        },
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = if (punctEnInstalled) {
                            colors.activeCardSubtext
                        } else {
                            colors.textSecondary
                        },
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (punctEnInstalled) deleteEnglishModel()
                        else downloadEnglishModel()
                    },
                    enabled = !punctEnDownloading,
                    shape = CircleShape,
                    modifier = Modifier.height(36.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = androidx.compose.ui.graphics.Color.White
                    )
                ) {
                    Text(
                        text = when {
                            punctEnDownloading -> "$punctEnProgress%"
                            punctEnInstalled -> "Delete"
                            punctEnError -> "Retry"
                            else -> "Download"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // 5. Microphone Permission Status Card
        SettingsCategoryHeader(title = "Microphone Permission")

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (hasMicPermission) colors.activeCardBg else colors.warningCardBg
            ),
            border = BorderStroke(
                1.dp,
                if (hasMicPermission) colors.activeCardBorder else colors.warningCardBorder
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (hasMicPermission) Icons.Outlined.CheckCircle else Icons.Outlined.MicOff,
                    contentDescription = null,
                    tint = if (hasMicPermission) colors.activeCardIcon else colors.warningCardText,
                    modifier = Modifier.size(32.dp)
                )

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hasMicPermission) "Microphone Access Granted" else "Microphone Permission Needed",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (hasMicPermission) colors.activeCardText else colors.warningCardText
                    )
                    Text(
                        text = if (hasMicPermission) {
                            "Ready to transcribe voice according to your current keyboard layout language."
                        } else {
                            "Microphone access is required to capture audio for speech recognition."
                        },
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = if (hasMicPermission) colors.activeCardSubtext else colors.warningCardSubtext,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }

                if (!hasMicPermission) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        shape = CircleShape,
                        modifier = Modifier.height(36.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.warningBtnBg,
                            contentColor = colors.warningBtnText
                        )
                    ) {
                        Text(
                            text = "Grant",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))
    }
}


@Composable
private fun ProviderCreditRow(
    label: String,
    info: ProviderQuotaState.Info,
    nowMs: Long
) {
    val colors = LocalSettingsColors.current
    val timeFmt = remember {
        java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault())
    }
    val (headline, detail, headlineColor) = when (info.status) {
        ProviderQuotaState.Status.EXHAUSTED -> {
            val minsLeft = ((info.cooldownUntilMs - nowMs) / 60_000L)
                .coerceAtLeast(1L)
            Triple(
                "$label — Credit exhausted",
                "Resets about ${timeFmt.format(java.util.Date(info.cooldownUntilMs))} " +
                    "(in about $minsLeft min). The other provider / " +
                    "on-device keeps working meanwhile.",
                colors.warningCardText
            )
        }
        ProviderQuotaState.Status.RESET_DONE -> Triple(
            "$label — Reset done ✓",
            "Limit reset about " +
                "${timeFmt.format(java.util.Date(info.cooldownUntilMs))} — " +
                if (label == "Gemini") {
                    "$label is available again and will be used first."
                } else {
                    // Groq is the fallback, never used first.
                    "$label is available again as the fallback."
                },
            colors.activeCardText
        )
        ProviderQuotaState.Status.AVAILABLE -> Triple(
            "$label — Available ✓",
            if (info.lastSuccessMs > 0L) {
                "Last worked ${timeFmt.format(java.util.Date(info.lastSuccessMs))}. " +
                    "No exhausted credit right now."
            } else {
                "No limit hit yet."
            },
            colors.activeCardText
        )
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = headline,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = headlineColor
        )
        Text(
            text = detail,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = colors.textSecondary,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}
