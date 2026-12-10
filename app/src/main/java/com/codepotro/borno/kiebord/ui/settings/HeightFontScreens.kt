@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.codepotro.borno.kiebord.ui.settings

import android.graphics.Typeface
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codepotro.borno.data.prefs.KiebordPreferences
import com.codepotro.borno.data.layout.PredefinedLayouts
import com.codepotro.borno.feature.ime.ui.KeyboardRootView
import com.codepotro.borno.feature.ime.ui.ScaledKeyboardPreview
import com.codepotro.borno.common.model.ShiftState
import com.codepotro.borno.theme.KiebordTheme
import com.codepotro.borno.theme.ThemeRepository
import java.io.File
import kotlinx.coroutines.launch

@Composable
private fun SizingSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    val colors = LocalSettingsColors.current
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(colors.cardBackground).padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier.clip(CircleShape).background(colors.accent.copy(alpha = 0.15f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) { Text(valueText, color = colors.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            thumb = { NormalSliderThumb() },
            colors = SliderDefaults.colors(
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.divider
            )
        )
    }
}

@Composable
fun KeyboardHeightScreen(
    preferences: KiebordPreferences,
    onUpdateSizing: (isLandscape: Boolean, heightScale: Float, chinDp: Float, gapScale: Float, rowScale: Float) -> Unit
) {
    val colors = LocalSettingsColors.current
    var landscape by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var testText by remember { mutableStateOf("") }

    val heightScale = if (landscape) preferences.keyboardHeightScaleLandscape else preferences.keyboardHeightScale
    val chin = if (landscape) preferences.chinPaddingLandscapeDp else preferences.chinPaddingPortraitDp
    val gap = if (landscape) preferences.keyGapScaleLandscape else preferences.keyGapScalePortrait
    val row = if (landscape) preferences.rowHeightScaleLandscape else preferences.rowHeightScalePortrait

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (landscape) "Landscape Sizing" else "Portrait Sizing",
                color = colors.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Row(
                modifier = Modifier.clip(CircleShape).background(colors.cardBackground).padding(3.dp)
            ) {
                listOf(false to "Portrait", true to "Landscape").forEach { (isLand, label) ->
                    Box(
                        modifier = Modifier.clip(CircleShape)
                            .background(if (landscape == isLand) colors.accent else Color.Transparent)
                            .clickable { landscape = isLand }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(label, color = if (landscape == isLand) Color.White else colors.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Text(
            "Landscape uses its own separate values. Changes apply to the keyboard immediately.",
            color = colors.textSecondary, fontSize = 13.sp
        )

        run {
            val isLand = landscape
            val h = if (isLand) preferences.keyboardHeightScaleLandscape else preferences.keyboardHeightScale
            val c = if (isLand) preferences.chinPaddingLandscapeDp else preferences.chinPaddingPortraitDp
            val g = if (isLand) preferences.keyGapScaleLandscape else preferences.keyGapScalePortrait
            val r = if (isLand) preferences.rowHeightScaleLandscape else preferences.rowHeightScalePortrait
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SizingSlider("Keyboard Height", "${(h * 100).toInt()}%", h * 100f, 70f..130f) {
                    onUpdateSizing(isLand, it / 100f, c, g, r)
                }
                SizingSlider("Bottom Padding", "${c.toInt()} dp", c, 0f..40f) {
                    onUpdateSizing(isLand, h, it, g, r)
                }
                SizingSlider("Key Gaps", "${(g * 100).toInt()}%", g * 100f, 0f..100f) {
                    onUpdateSizing(isLand, h, c, it / 100f, r)
                }
                SizingSlider("Row Height", "${(r * 100).toInt()}%", r * 100f, 70f..120f) {
                    onUpdateSizing(isLand, h, c, g, it / 100f)
                }
            }
        }

        Button(
            onClick = { onUpdateSizing(landscape, 1.0f, if (landscape) 8f else 22f, 0.5f, 1.0f) },
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = colors.cardBackground, contentColor = colors.accent),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) { Text("Reset ${if (landscape) "Landscape" else "Portrait"} Defaults", fontWeight = FontWeight.SemiBold) }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = testText,
                onValueChange = { testText = it },
                placeholder = { Text("Type here") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = { showPreview = !showPreview },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = Color.White)
            ) { Text(if (showPreview) "Hide" else "Show") }
        }

        if (showPreview) {
            val scheme = remember(preferences.theme, preferences.themeTintAmount, preferences.keyRoundnessDp) {
                ThemeRepository.getInstance(context).getColorScheme(preferences.theme, null, null, preferences.themeTintAmount, preferences.keyRoundnessDp)
            }
            KiebordTheme(colorScheme = scheme) {
                Box(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(scheme.containerBackground)
                ) {
                    ScaledKeyboardPreview(modifier = Modifier.fillMaxWidth()) {
                        KeyboardRootView(
                            layout = PredefinedLayouts.EnglishQwerty,
                            shiftState = ShiftState.UNSHIFTED,
                            onKeyTap = {},
                            onKeyLongPress = {},
                            showKeyBorders = preferences.showKeyBorders,
                            showKeyShadows = preferences.showKeyShadows,
                            defaultShowNumberRow = preferences.showNumberRow,
                            showGlobeKey = preferences.showGlobeKey,
                            showEmojiKey = preferences.showEmojiKey,
                            defaultShowSecondaryKeys = false,
                            defaultShowKeyPopups = false,
                            enablePopupHeadroom = false,
                            initialRowHeight = (if (preferences.showNumberRow) 54.dp else 61.dp) * heightScale * row,
                            heightScalePortrait = heightScale,
                            keyGapScale = gap,
                            rowHeightScale = row,
                            applySystemInsets = false,
                            isInteractive = false,
                            navBarBottomInset = chin.dp
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private data class KeyboardFontOption(val id: String, val name: String, val description: String, val family: FontFamily?)

@Composable
fun FontEmojiManagerScreen(
    preferences: KiebordPreferences,
    onUpdateKeyboardFont: (String) -> Unit,
    onUpdateEmojiFont: (path: String, name: String) -> Unit
) {
    val colors = LocalSettingsColors.current
    val context = LocalContext.current
    var emojiTab by remember { mutableStateOf(false) }

    val fontOptions = remember {
        listOf(
            KeyboardFontOption("default", "Kiebord Default", "Built-in keyboard font", null),
            KeyboardFontOption(
                "noto_sans_bengali", "Noto Sans Bengali", "Clean sans-serif Bangla (OFL)",
                FontFamily(Font(com.codepotro.borno.theme.R.font.noto_sans_bengali))
            ),
            KeyboardFontOption(
                "noto_serif_bengali", "Noto Serif Bengali", "Serif Bangla for a classic look (OFL)",
                FontFamily(Font(com.codepotro.borno.theme.R.font.noto_serif_bengali))
            ),
            KeyboardFontOption("system", "System Default", "Your phone's system font", FontFamily.Default)
        )
    }

    val importScope = rememberCoroutineScope()
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = uri.lastPathSegment?.substringAfterLast('/') ?: "emoji-font"
        if (!name.lowercase().endsWith(".ttf") && !name.lowercase().endsWith(".otf")) {
            Toast.makeText(context, "Please choose a .ttf or .otf color emoji font", Toast.LENGTH_LONG).show()
            return@rememberLauncherForActivityResult
        }
        // Copy on IO with a size cap: the picker is */*, so a multi-GB
        // file renamed .ttf previously ANR'd Settings on the main thread
        // and filled storage (other imports already cap; this one missed).
        importScope.launch {
            var dest: File? = null
            try {
                val imported = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val dir = File(context.filesDir, "fonts").apply { mkdirs() }
                    val target = File(dir, "emoji-${System.currentTimeMillis()}-${name}")
                    dest = target
                    val input = context.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("Could not read file")
                    input.use { stream ->
                        target.outputStream().use { out ->
                            val buffer = ByteArray(8192)
                            var total = 0L
                            while (true) {
                                val read = stream.read(buffer)
                                if (read < 0) break
                                total += read
                                require(total <= 30L * 1024 * 1024) { "Font file is too large" }
                                out.write(buffer, 0, read)
                            }
                        }
                    }
                    // Validate it is a real font before applying.
                    if (Typeface.createFromFile(target) == null) {
                        throw IllegalStateException("Invalid font file")
                    }
                    target
                }
                val previousPath = preferences.emojiFontPath
                onUpdateEmojiFont(imported.absolutePath, name)
                // Re-import must not orphan the previous font file.
                if (previousPath.isNotBlank() && previousPath != imported.absolutePath) {
                    deleteImportedEmojiFont(context, previousPath)
                }
                Toast.makeText(context, "Emoji font imported: $name", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                dest?.let { try { it.delete() } catch (_: Exception) {} }
                Toast.makeText(context, "Import failed: ${e.message ?: "invalid font"}", Toast.LENGTH_LONG).show()
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clip(CircleShape).background(colors.cardBackground).padding(4.dp)
        ) {
            listOf(false to "Keyboard Fonts", true to "Emoji Fonts").forEach { (isEmoji, label) ->
                Box(
                    modifier = Modifier.weight(1f).clip(CircleShape)
                        .background(if (emojiTab == isEmoji) colors.accent else Color.Transparent)
                        .clickable { emojiTab = isEmoji }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = if (emojiTab == isEmoji) Color.White else colors.textSecondary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
            }
        }

        run {
            val isEmoji = emojiTab
            if (!isEmoji) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Tap a font to apply it to keys and suggestions.",
                        color = colors.textSecondary, fontSize = 13.sp
                    )
                    fontOptions.forEach { option ->
                        val selected = preferences.keyboardFontId == option.id
                        Column(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .background(colors.cardBackground)
                                .border(if (selected) 2.dp else 1.dp, if (selected) colors.accent else colors.cardBorder, RoundedCornerShape(16.dp))
                                .clickable { onUpdateKeyboardFont(option.id) }
                                .padding(16.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(option.name, color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                    Text(option.description, color = colors.textSecondary, fontSize = 12.sp)
                                }
                                if (selected) Icon(Icons.Outlined.Check, "Selected", tint = colors.accent)
                            }
                            Spacer(Modifier.height(10.dp))
                            Box(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .background(colors.inputBackground).padding(12.dp)
                            ) {
                                Text(
                                    "আমি বাংলায় টাইপ করি ১২৩ ABC",
                                    fontFamily = option.family,
                                    color = colors.textPrimary, fontSize = 16.sp
                                )
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Active Emoji Font", color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    val hasCustom = preferences.emojiFontPath.isNotBlank()
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(colors.cardBackground)
                            .border(2.dp, colors.accent, RoundedCornerShape(16.dp))
                            .padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (hasCustom) preferences.emojiFontName.ifBlank { "Imported emoji font" } else "System Default",
                                    color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    if (hasCustom) "Imported color emoji font" else "Built-in system emoji",
                                    color = colors.textSecondary, fontSize = 12.sp
                                )
                            }
                            Icon(Icons.Outlined.Check, "Active", tint = colors.accent)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("😀 😂 ❤️ 🔥 👍 🎉 😍 🙏", fontSize = 22.sp)
                    }

                    Button(
                        onClick = { importLauncher.launch(arrayOf("*/*")) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) { Text("Import Custom Emoji Font (.ttf / .otf)", fontWeight = FontWeight.SemiBold) }

                    if (hasCustom) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onUpdateEmojiFont("", "") },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = colors.cardBackground, contentColor = colors.accent),
                                modifier = Modifier.weight(1f).height(46.dp)
                            ) { Text("Use System Default") }
                            Button(
                                onClick = {
                                    deleteImportedEmojiFont(context, preferences.emojiFontPath)
                                    onUpdateEmojiFont("", "")
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = colors.cardBackground, contentColor = Color(0xFFE5484D)),
                                modifier = Modifier.weight(1f).height(46.dp)
                            ) {
                                Icon(Icons.Outlined.Delete, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Delete Imported")
                            }
                        }
                        Text(
                            "Imported font applies to the horizontal emoji pager. The vertical system picker keeps system emoji rendering.",
                            color = colors.textSecondary, fontSize = 12.sp
                        )
                    }

                    Text("Downloadable", color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Box(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(colors.cardBackground).padding(16.dp)
                    ) {
                        Text(
                            "No downloadable emoji fonts in this build. Import your own OFL color emoji font (for example Noto Color Emoji) with the button above.",
                            color = colors.textSecondary, fontSize = 13.sp
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}


/** Deletes an imported emoji font only if it canonically lives inside
 *  files/fonts — a restored/migrated preference path must never delete
 *  an unrelated app file. */
private fun deleteImportedEmojiFont(context: android.content.Context, path: String) {
    try {
        if (path.isBlank()) return
        val fontsDir = File(context.filesDir, "fonts").canonicalFile
        val target = File(path).canonicalFile
        if (target.parentFile == fontsDir) target.delete()
    } catch (_: Exception) {}
}
