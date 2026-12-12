package com.codepotro.borno.kiebord.ui.settings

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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.codepotro.borno.data.grammar.GrammarEnPack
import com.codepotro.borno.data.prefs.KiebordPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Settings > Grammar (user 2026-12-12): On-device / Cloud mode,
 * cloud provider Gemini/Groq (own API keys in Translator
 * settings), and the downloadable English spelling pack for
 * on-device correction. Bangla on-device has no good model
 * yet, so Bangla correction runs on Cloud.
 */
@Composable
fun GrammarSettingsScreen(
    preferences: KiebordPreferences,
    onUpdateGrammarMode: (String) -> Unit,
    onUpdateGrammarCloudProvider: (String) -> Unit
) {
    val colors = LocalSettingsColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var packInstalled by remember { mutableStateOf(GrammarEnPack.isInstalled(context)) }
    var downloading by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0) }
    var downloadError by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        packInstalled = GrammarEnPack.isInstalled(context)
    }

    fun downloadPack() {
        if (packInstalled || downloading) return
        downloading = true
        downloadError = false
        progress = 0
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    GrammarEnPack.downloadAndInstall(context) { pct -> progress = pct }
                }
                packInstalled = true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                downloadError = true
            } finally {
                downloading = false
            }
        }
    }

    fun deletePack() {
        // Guard like downloading: a queued second delete could
        // run after a reinstall and delete the fresh pack while
        // the UI showed Installed (bug hunt 2026-12-12).
        if (deleting || downloading) return
        deleting = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { GrammarEnPack.delete(context) }
                packInstalled = false
                downloadError = false
            } finally {
                deleting = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.Top
    ) {
        Spacer(modifier = Modifier.height(4.dp))

        SettingsCategoryHeader(title = "Grammar Check")
        SettingsGroup {
            SettingsRadioOption(
                title = "On-device",
                subtitle = "Rules and spelling on this phone. Nothing is sent anywhere. " +
                    "English spelling needs the pack below; Bangla works best on Cloud.",
                selected = preferences.grammarMode == KiebordPreferences.GRAMMAR_ON_DEVICE,
                position = GroupPosition.TOP,
                onSelect = { onUpdateGrammarMode(KiebordPreferences.GRAMMAR_ON_DEVICE) }
            )
            SettingsRadioOption(
                title = "Cloud",
                subtitle = "Bangla and English, full paragraph. Text is sent only when " +
                    "you tap Check in the Grammar panel, with your own API keys.",
                selected = preferences.grammarMode == KiebordPreferences.GRAMMAR_CLOUD,
                position = GroupPosition.BOTTOM,
                onSelect = { onUpdateGrammarMode(KiebordPreferences.GRAMMAR_CLOUD) }
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        SettingsCategoryHeader(title = "Cloud Provider")
        SettingsGroup {
            SettingsRadioOption(
                title = "Gemini",
                subtitle = "Best Bangla quality. If its limit ends, Groq takes over.",
                selected = preferences.grammarCloudProvider == "gemini",
                position = GroupPosition.TOP,
                onSelect = { onUpdateGrammarCloudProvider("gemini") }
            )
            SettingsRadioOption(
                title = "Groq",
                subtitle = "Faster, bigger free quota. If its limit ends, Gemini takes over.",
                selected = preferences.grammarCloudProvider == "groq",
                position = GroupPosition.BOTTOM,
                onSelect = { onUpdateGrammarCloudProvider("groq") }
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        SettingsCategoryHeader(title = "English Model (On-device)")
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (packInstalled) colors.activeCardBg else colors.cardBackground
            ),
            border = BorderStroke(
                1.dp,
                if (packInstalled) colors.activeCardBorder else colors.cardBorder
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (packInstalled) {
                        Icons.Outlined.CheckCircle
                    } else {
                        Icons.Outlined.Download
                    },
                    contentDescription = null,
                    tint = if (packInstalled) colors.activeCardIcon else colors.textSecondary,
                    modifier = Modifier.size(32.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (packInstalled) {
                            "English Model Installed"
                        } else {
                            "Download English Model"
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (packInstalled) colors.activeCardText else colors.textPrimary
                    )
                    Text(
                        text = when {
                            downloading -> "Downloading… $progress%"
                            downloadError ->
                                "Download failed. Check your internet and try again."
                            packInstalled ->
                                "On-device English spelling correction runs offline. " +
                                    "Delete returns on-device to rules only."
                            else ->
                                "English spelling correction on-device. Built into " +
                                    "the app — installs offline, no internet needed."
                        },
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = if (packInstalled) {
                            colors.activeCardSubtext
                        } else {
                            colors.textSecondary
                        },
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { if (packInstalled) deletePack() else downloadPack() },
                    enabled = !downloading && !deleting,
                    shape = CircleShape,
                    modifier = Modifier.height(36.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = when {
                            downloading -> "$progress%"
                            packInstalled -> "Delete"
                            downloadError -> "Retry"
                            else -> "Download"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))
    }
}
