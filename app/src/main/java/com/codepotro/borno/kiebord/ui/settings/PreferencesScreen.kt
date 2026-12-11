package com.codepotro.borno.kiebord.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.codepotro.borno.data.GeminiKeyStore
import com.codepotro.borno.data.GroqKeyStore
import com.codepotro.borno.data.CloudflareKeyStore
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codepotro.borno.data.prefs.KiebordPreferences
import com.codepotro.borno.feature.ime.hardware.HardwareKeyboardDetector

@Composable
fun PreferencesScreen(
    preferences: KiebordPreferences,
    onUpdateVibrate: (Boolean) -> Unit,
    onUpdateVibrationType: (String) -> Unit = {},
    onUpdateVibrationStrength: (Int) -> Unit,
    onUpdateSound: (Boolean) -> Unit,
    onUpdateSoundVolume: (Int) -> Unit = {},
    onUpdateLongPressDelay: (Int) -> Unit,
    onUpdateLongPressPrimaryShortcuts: (Boolean) -> Unit = {},
    onUpdateLongPressPrimaryShortcutsSecondary: (Boolean) -> Unit = {},
    onUpdateShowNumberRow: (Boolean) -> Unit,
    onUpdateShowKeyPopups: (Boolean) -> Unit,
    onUpdateShowSecondaryKeys: (Boolean) -> Unit = {},
    onUpdateShowGlobeKey: (Boolean) -> Unit = {},
    onUpdateShowEmojiKey: (Boolean) -> Unit = {},
    onUpdateCursorTrackpad: (Boolean) -> Unit = {},
    onUpdateOneHandedMode: (String) -> Unit,
    onUpdateLongPressDelete: (Boolean) -> Unit = {},
    onUpdateSelectiveDeleteMode: (String) -> Unit = {},
    onUpdateHardwareKeyboardEnabled: (Boolean) -> Unit = {},
    onUpdateHardwareShowToolbar: (Boolean) -> Unit = {},
    onUpdateHardwareShowOnScreenKeyboard: (Boolean) -> Unit = {},
    onUpdateHardwareLayoutSwitchShortcut: (String) -> Unit = {},
    onUpdateHardwareBanglaDigits: (Boolean) -> Unit = {},
    onUpdateHardwareEnglishCompose: (Boolean) -> Unit = {},
    onUpdateHardwareCandidateSelection: (Boolean) -> Unit = {},
    onUpdateHardwareDoubleSpacePeriod: (Boolean) -> Unit = {},
    onUpdateEmojiPagerMode: (String) -> Unit = {},
    onUpdateKeyRoundness: (Float) -> Unit = {},
    onUpdateTranslatorBarSize: (Int) -> Unit = {},
    onUpdateTranslatorEngine: (String) -> Unit = {},
    onUpdateTranslatorMode: (String) -> Unit = {},
    onUpdateTranslatorGeminiModel: (String) -> Unit = {},
    onUpdateTranslatorGroqModel: (String) -> Unit = {},
    onUpdateTranslatorKeepOpen: (Boolean) -> Unit = {},
    onBack: () -> Unit = {}
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(bottom = 32.dp)
    ) {
        SettingsCategoryHeader(title = "Haptic & Acoustic Feedback")

        SettingsGroup(modifier = Modifier.padding(horizontal = 16.dp)) {
            SettingsToggleItem(
                title = "Vibrate on Keypress",
                subtitle = "Subtle tactile feedback on key taps",
                checked = preferences.vibrateOnKeypress,
                position = GroupPosition.TOP,
                onCheckedChange = onUpdateVibrate
            )

            if (preferences.vibrateOnKeypress) {
                // Feedback Type Selector: Haptic vs Vibration
                val colors = LocalSettingsColors.current
                SettingsItemCard(position = GroupPosition.MIDDLE) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isHaptic = preferences.vibrationType == KiebordPreferences.VIBRATION_TYPE_HAPTIC
                        val hapticBg = if (isHaptic) colors.accent.copy(alpha = 0.15f) else colors.inputBackground
                        val hapticBorder = if (isHaptic) colors.accent else colors.inputBorder
                        val hapticTint = if (isHaptic) colors.accent else colors.textSecondary
                        val hapticText = if (isHaptic) colors.accent else colors.textPrimary

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(hapticBg)
                                .border(1.dp, hapticBorder, RoundedCornerShape(10.dp))
                                .clickable { onUpdateVibrationType(KiebordPreferences.VIBRATION_TYPE_HAPTIC) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.TouchApp,
                                    contentDescription = null,
                                    tint = hapticTint,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Haptic",
                                    fontSize = 13.sp,
                                    fontWeight = if (isHaptic) FontWeight.Bold else FontWeight.Medium,
                                    color = hapticText
                                )
                            }
                        }

                        val isVibration = preferences.vibrationType == KiebordPreferences.VIBRATION_TYPE_VIBRATION
                        val vibrationBg = if (isVibration) colors.accent.copy(alpha = 0.15f) else colors.inputBackground
                        val vibrationBorder = if (isVibration) colors.accent else colors.inputBorder
                        val vibrationTint = if (isVibration) colors.accent else colors.textSecondary
                        val vibrationText = if (isVibration) colors.accent else colors.textPrimary

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(vibrationBg)
                                .border(1.dp, vibrationBorder, RoundedCornerShape(10.dp))
                                .clickable { onUpdateVibrationType(KiebordPreferences.VIBRATION_TYPE_VIBRATION) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Vibration,
                                    contentDescription = null,
                                    tint = vibrationTint,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Vibration",
                                    fontSize = 13.sp,
                                    fontWeight = if (isVibration) FontWeight.Bold else FontWeight.Medium,
                                    color = vibrationText
                                )
                            }
                        }
                    }
                }

                // Intensity only drives Vibration mode; in Haptic
                // mode the predefined click ignores it, so showing
                // the slider there was a dead control.
                if (preferences.vibrationType == KiebordPreferences.VIBRATION_TYPE_VIBRATION) run {
                    val strength = preferences.vibrationStrength
                    val strengthLabel = when {
                        strength <= 25 -> "Light ($strength%)"
                        strength <= 65 -> "Medium ($strength%)"
                        else -> "Strong ($strength%)"
                    }

                    SettingsSliderItem(
                        title = "Vibration Intensity",
                        subtitle = "Motor vibration pulse strength",
                        value = strength.toFloat(),
                        valueRange = 10f..100f,
                        steps = 8,
                        valueLabel = strengthLabel,
                        position = GroupPosition.MIDDLE,
                        onValueChange = { onUpdateVibrationStrength(it.toInt()) }
                    )
                }
            }

            SettingsToggleItem(
                title = "Sound on Keypress",
                subtitle = "Audible click feedback when typing (requires device sound on)",
                checked = preferences.soundOnKeypress,
                position = if (preferences.soundOnKeypress) GroupPosition.MIDDLE else GroupPosition.BOTTOM,
                onCheckedChange = onUpdateSound
            )

            AnimatedVisibility(
                visible = preferences.soundOnKeypress,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                val volume = preferences.soundVolume
                val volumeLabel = "$volume%"

                SettingsSliderItem(
                    title = "Sound Volume",
                    subtitle = "Keypress click volume",
                    value = volume.toFloat(),
                    valueRange = 10f..100f,
                    steps = 8,
                    valueLabel = volumeLabel,
                    position = GroupPosition.BOTTOM,
                    onValueChange = { onUpdateSoundVolume(it.toInt()) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        SettingsCategoryHeader(title = "Key Display & Popups")

        SettingsGroup(modifier = Modifier.padding(horizontal = 16.dp)) {
            SettingsToggleItem(
                title = "Dedicated Number Row",
                subtitle = "Display persistent 5th row of digits above letter keys",
                checked = preferences.showNumberRow,
                position = GroupPosition.TOP,
                onCheckedChange = onUpdateShowNumberRow
            )

            SettingsToggleItem(
                title = "Show Globe Key",
                subtitle = "Show language switch key beside Space bar",
                checked = preferences.showGlobeKey,
                position = GroupPosition.MIDDLE,
                onCheckedChange = onUpdateShowGlobeKey
            )

            AnimatedVisibility(
                visible = preferences.showGlobeKey,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                SettingsToggleItem(
                    title = "Replace with Emoji Key",
                    checked = preferences.showEmojiKey,
                    position = GroupPosition.MIDDLE,
                    onCheckedChange = onUpdateShowEmojiKey
                )
            }

            SettingsToggleItem(
                title = "Secondary Key Hints",
                subtitle = "Show secondary symbol hints on the corner of keycaps",
                checked = preferences.showSecondaryKeys,
                position = GroupPosition.MIDDLE,
                onCheckedChange = onUpdateShowSecondaryKeys
            )

            SettingsToggleItem(
                title = "Popup on Keypress",
                subtitle = "Show circular character preview popup when touching keys",
                checked = preferences.showKeyPopups,
                position = GroupPosition.MIDDLE,
                onCheckedChange = onUpdateShowKeyPopups
            )

            SettingsSliderItem(
                title = "Key Roundness",
                subtitle = "Corner radius of keys (10 dp = Borno-style default)",
                value = preferences.keyRoundnessDp,
                valueRange = 0f..32f,
                steps = 31,
                valueLabel = "${preferences.keyRoundnessDp.toInt()} dp",
                position = GroupPosition.BOTTOM,
                onValueChange = onUpdateKeyRoundness
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        SettingsCategoryHeader(title = "Key Touch & Timing")

        SettingsGroup(modifier = Modifier.padding(horizontal = 16.dp)) {
            val delayMs = preferences.longPressDelayMs
            val delayLabel = "$delayMs ms"

            SettingsSliderItem(
                title = "Long-Press Delay",
                subtitle = "Hold duration required to trigger more-keys and symbols",
                value = delayMs.toFloat(),
                valueRange = 100f..600f,
                steps = 9,
                valueLabel = delayLabel,
                position = GroupPosition.TOP,
                onValueChange = { onUpdateLongPressDelay(it.toInt()) }
            )

            SettingsToggleItem(
                title = "Long-Press Primary Shortcuts",
                subtitle = "Show Select All, Cut, Copy, and Paste in key long-press menus",
                checked = preferences.longPressPrimaryShortcutsEnabled,
                position = if (preferences.longPressPrimaryShortcutsEnabled) GroupPosition.MIDDLE else GroupPosition.BOTTOM,
                onCheckedChange = onUpdateLongPressPrimaryShortcuts
            )

            AnimatedVisibility(
                visible = preferences.longPressPrimaryShortcutsEnabled,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                SettingsToggleItem(
                    title = "Make Shortcuts Secondary",
                    subtitle = "Slide to select Cut, Copy, Paste, and Select All instead of triggering by default",
                    checked = preferences.longPressPrimaryShortcutsSecondary,
                    position = GroupPosition.BOTTOM,
                    onCheckedChange = onUpdateLongPressPrimaryShortcutsSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        SettingsCategoryHeader(title = "Physical / USB Keyboard")

        val context = LocalContext.current
        val connectedKeyboardName = remember(context) {
            HardwareKeyboardDetector.getConnectedKeyboardName(context)
        }
        val hwColors = LocalSettingsColors.current

        SettingsGroup(modifier = Modifier.padding(horizontal = 16.dp)) {
            SettingsItemCard(position = GroupPosition.TOP) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Keyboard,
                        contentDescription = null,
                        tint = if (connectedKeyboardName != null) hwColors.accent else hwColors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (connectedKeyboardName != null) "Keyboard Connected" else "No Physical Keyboard Detected",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = hwColors.textPrimary
                        )
                        Text(
                            text = connectedKeyboardName ?: "Connect a USB OTG or Bluetooth keyboard to type with active layouts",
                            fontSize = 12.sp,
                            color = hwColors.textSecondary
                        )
                    }
                }
            }

            SettingsToggleItem(
                title = "Enable Physical Keyboard Support",
                subtitle = "Route USB & Bluetooth keyboards through Phonetic, National, Unijoy, Probhat & m17n engines",
                checked = preferences.hardwareKeyboardEnabled,
                position = if (preferences.hardwareKeyboardEnabled) GroupPosition.MIDDLE else GroupPosition.BOTTOM,
                onCheckedChange = onUpdateHardwareKeyboardEnabled
            )

            AnimatedVisibility(
                visible = preferences.hardwareKeyboardEnabled,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column {
                    SettingsToggleItem(
                        title = "Show Compact Suggestion Bar",
                        subtitle = "Show active layout badge and live candidates when soft keyboard is hidden",
                        checked = preferences.hardwareShowToolbar,
                        position = GroupPosition.MIDDLE,
                        onCheckedChange = onUpdateHardwareShowToolbar
                    )

                    SettingsToggleItem(
                        title = "Show On-Screen Keyboard",
                        subtitle = "Keep full touch keyboard visible while a physical keyboard is connected",
                        checked = preferences.hardwareShowOnScreenKeyboard,
                        position = GroupPosition.MIDDLE,
                        onCheckedChange = onUpdateHardwareShowOnScreenKeyboard
                    )

                    SettingsItemCard(position = GroupPosition.MIDDLE) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Layout Switch Shortcut",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = hwColors.textPrimary
                            )
                            val shortcuts = listOf(
                                KiebordPreferences.HW_SHORTCUT_CTRL_SPACE to "Ctrl+Space",
                                KiebordPreferences.HW_SHORTCUT_SHIFT_SPACE to "Shift+Space",
                                KiebordPreferences.HW_SHORTCUT_ALT_SHIFT to "Alt+Shift",
                                KiebordPreferences.HW_SHORTCUT_META_SPACE to "Meta+Space"
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                shortcuts.forEach { (id, label) ->
                                    val selected = preferences.hardwareLayoutSwitchShortcut == id
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (selected) hwColors.accent.copy(alpha = 0.16f) else hwColors.inputBackground)
                                            .border(1.dp, if (selected) hwColors.accent else hwColors.inputBorder, RoundedCornerShape(8.dp))
                                            .clickable { onUpdateHardwareLayoutSwitchShortcut(id) }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) hwColors.accent else hwColors.textPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    SettingsToggleItem(
                        title = "Bangla Digits on Number Row",
                        subtitle = "Type ০–৯ on Bangla layouts (disable for English 0–9)",
                        checked = preferences.hardwareBanglaDigits,
                        position = GroupPosition.MIDDLE,
                        onCheckedChange = onUpdateHardwareBanglaDigits
                    )

                    SettingsToggleItem(
                        title = "English Suggestions & Shortcuts",
                        subtitle = "Compose English words for suggestions and personal dictionary shortcuts",
                        checked = preferences.hardwareEnglishCompose,
                        position = GroupPosition.MIDDLE,
                        onCheckedChange = onUpdateHardwareEnglishCompose
                    )

                    SettingsToggleItem(
                        title = "Keyboard Candidate Selection",
                        subtitle = "Use Tab / Arrows + Enter or Alt+1–9 to pick suggestions",
                        checked = preferences.hardwareCandidateSelection,
                        position = GroupPosition.MIDDLE,
                        onCheckedChange = onUpdateHardwareCandidateSelection
                    )

                    SettingsToggleItem(
                        title = "Double-Space Period",
                        subtitle = "Insert a period or dari on double-tap Space with physical keyboard",
                        checked = preferences.hardwareDoubleSpacePeriod,
                        position = GroupPosition.BOTTOM,
                        onCheckedChange = onUpdateHardwareDoubleSpacePeriod
                    )
                }
            }
        }

        SettingsCategoryHeader(title = "Translator Bar Size")
        SettingsGroup(modifier = Modifier.padding(horizontal = 16.dp)) {
            SettingsRadioOption(
                title = "Compact",
                subtitle = "One-row translator bar",
                selected = preferences.translatorBarSizePercent <= 70,
                position = GroupPosition.TOP,
                onSelect = { onUpdateTranslatorBarSize(70) }
            )
            SettingsRadioOption(
                title = "Large",
                subtitle = "Bigger translator bar",
                selected = preferences.translatorBarSizePercent > 70,
                position = GroupPosition.BOTTOM,
                onSelect = { onUpdateTranslatorBarSize(100) }
            )
        }

        SettingsCategoryHeader(title = "Translator")
        SettingsGroup(modifier = Modifier.padding(horizontal = 16.dp)) {
            SettingsToggleItem(
                title = "Keep Translator Open",
                subtitle = "Reopen the translator with its text after the keyboard closes",
                checked = preferences.translatorKeepOpen,
                position = GroupPosition.ALONE,
                onCheckedChange = onUpdateTranslatorKeepOpen
            )
        }

        SettingsCategoryHeader(title = "Translator Engine")
        SettingsGroup(modifier = Modifier.padding(horizontal = 16.dp)) {
            SettingsRadioOption(
                title = "On-device (ML Kit)",
                subtitle = "Offline — typing stays on this phone",
                selected = preferences.translatorEngine == "mlkit",
                position = GroupPosition.TOP,
                onSelect = { onUpdateTranslatorEngine("mlkit") }
            )
            SettingsRadioOption(
                title = "Auto (recommended)",
                subtitle = "Gemini/Groq first, then on-device. Needs at least one API key below",
                selected = preferences.translatorEngine == "auto",
                position = GroupPosition.MIDDLE,
                onSelect = { onUpdateTranslatorEngine("auto") }
            )
            SettingsRadioOption(
                title = "Gemini only",
                subtitle = "Best Bangla quality. Only translator text is sent — never regular typing or passwords",
                selected = preferences.translatorEngine == "gemini",
                position = GroupPosition.MIDDLE,
                onSelect = { onUpdateTranslatorEngine("gemini") }
            )
            SettingsRadioOption(
                title = "Groq only",
                subtitle = "Fastest, bigger free quota. Only translator text is sent — never regular typing or passwords",
                selected = preferences.translatorEngine == "groq",
                position = GroupPosition.MIDDLE,
                onSelect = { onUpdateTranslatorEngine("groq") }
            )
            SettingsRadioOption(
                title = "Cloudflare only",
                subtitle = "Free daily quota (Gemma). Only translator/dictated text is sent — never regular typing or passwords",
                selected = preferences.translatorEngine == "cloudflare",
                position = GroupPosition.BOTTOM,
                onSelect = { onUpdateTranslatorEngine("cloudflare") }
            )
        }
        run { // guide + key fields always visible right under provider radio (mockup order)
            var autoKeyProvider by remember { mutableStateOf("groq") }
            val isGroq = preferences.translatorEngine == "groq" ||
                ((preferences.translatorEngine == "auto" || preferences.translatorEngine == "mlkit") && autoKeyProvider == "groq")
            val providerName = if (isGroq) "Groq" else "Gemini"
            val ctx = LocalContext.current
            var keyInput by remember(isGroq) { mutableStateOf("") }
            var hasKey by remember(preferences.translatorEngine, isGroq) { mutableStateOf(if (isGroq) GroqKeyStore.hasKey(ctx) else GeminiKeyStore.hasKey(ctx)) }
            var keyError by remember(isGroq) { mutableStateOf("") }
            // Separate UI state per provider: switching tab shows that
            // provider's own saved model, never the other's.
            var modelInput by remember(isGroq, preferences.translatorGeminiModel, preferences.translatorGroqModel) {
                mutableStateOf(if (isGroq) preferences.translatorGroqModel else preferences.translatorGeminiModel)
            }
            fun saveModel(m: String) {
                if (isGroq) onUpdateTranslatorGroqModel(m) else onUpdateTranslatorGeminiModel(m)
            }
            SettingsGroup(modifier = Modifier.padding(horizontal = 16.dp)) {
                CompositionLocalProvider(
                    LocalTextSelectionColors provides TextSelectionColors(
                        handleColor = MaterialTheme.colorScheme.primary,
                        backgroundColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    )
                ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "How to get a free API key:\n1. Tap a link below and log in\n2. Tap Create API key\n3. Copy it, paste here and Save\n4. Tap the Test button",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Get a free Gemini API key ↗",
                        fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable {
                            try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse("https://aistudio.google.com/apikey"))) } catch (_: Exception) {}
                        }.padding(vertical = 4.dp)
                    )
                    Text(
                        "Get a free Groq API key ↗",
                        fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable {
                            try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse("https://console.groq.com/keys"))) } catch (_: Exception) {}
                        }.padding(vertical = 4.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    if (preferences.translatorEngine == "auto" || preferences.translatorEngine == "mlkit") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("groq" to "Groq key", "gemini" to "Gemini key").forEach { (id, label) ->
                                Box(
                                    modifier = Modifier.clip(RoundedCornerShape(50))
                                        .background(if (autoKeyProvider == id) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable { autoKeyProvider = id }
                                        .padding(horizontal = 14.dp, vertical = 7.dp)
                                ) {
                                    Text(label, fontSize = 13.sp,
                                        color = if (autoKeyProvider == id) MaterialTheme.colorScheme.onPrimary
                                            else MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                    Text(
                        if (hasKey) "$providerName API key saved (encrypted, on this phone only)" else "Enter your $providerName API key",
                        fontSize = 14.sp, fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(10.dp))
                    BasicTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        visualTransformation = PasswordVisualTransformation(),
                        // Password type: keeps the key out of clipboard
                        // capture/suggestions in password-aware IMEs.
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier.clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.primary)
                                .clickable {
                                    if (keyInput.isNotBlank()) {
                                        if (if (isGroq) GroqKeyStore.save(ctx, keyInput) else GeminiKeyStore.save(ctx, keyInput)) {
                                            keyInput = ""; hasKey = true; keyError = ""
                                        } else {
                                            keyError = "Could not save the key — please try again"
                                        }
                                    }
                                }
                                .padding(horizontal = 18.dp, vertical = 9.dp)
                        ) { Text("Save key", color = MaterialTheme.colorScheme.onPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                        if (hasKey) {
                            Box(
                                modifier = Modifier.clip(RoundedCornerShape(50))
                                    .border(1.dp, Color.Gray.copy(alpha = 0.5f), RoundedCornerShape(50))
                                    .clickable { if (isGroq) GroqKeyStore.clear(ctx) else GeminiKeyStore.clear(ctx); hasKey = false }
                                    .padding(horizontal = 18.dp, vertical = 9.dp)
                            ) { Text("Remove key", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                    if (keyError.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(keyError, fontSize = 12.sp, color = Color(0xFFFF8A80))
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("$providerName model", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(8.dp))
                    var modelMenuOpen by remember { mutableStateOf(false) }
                    val geminiModels = if (isGroq) listOf(
                        "openai/gpt-oss-20b", "openai/gpt-oss-120b"
                    ) else listOf(
                        "gemini-3.5-flash-lite", "gemini-3.8-flash",
                        "gemini-3.6-flash", "gemini-3.1-flash-lite"
                    )
                    Box {
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                .clickable { modelMenuOpen = !modelMenuOpen }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (modelInput in geminiModels) modelInput else "Custom: $modelInput",
                                color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp
                            )
                            Text("▾", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 16.sp)
                        }
                        androidx.compose.material3.DropdownMenu(
                            expanded = modelMenuOpen,
                            onDismissRequest = { modelMenuOpen = false }
                        ) {
                            geminiModels.forEach { m ->
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text(when (m) {
                                        "gemini-3.5-flash-lite" -> "$m (fast)"
                                        "openai/gpt-oss-20b" -> "$m (Fast, recommended)"
                                        "openai/gpt-oss-120b" -> "$m (Better quality, slower)"
                                        else -> m
                                    }, color = MaterialTheme.colorScheme.onSurface) },
                                    onClick = {
                                        modelInput = m
                                        saveModel(m)
                                        modelMenuOpen = false
                                    }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Custom model (optional)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    BasicTextField(
                        value = modelInput,
                        onValueChange = { modelInput = it },
                        singleLine = true,
                        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier.clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.primary)
                                .clickable { saveModel(modelInput) }
                                .padding(horizontal = 18.dp, vertical = 9.dp)
                        ) { Text("Save model", color = MaterialTheme.colorScheme.onPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                        Box(
                            modifier = Modifier.clip(RoundedCornerShape(50))
                                .border(1.dp, Color.Gray.copy(alpha = 0.5f), RoundedCornerShape(50))
                                .clickable {
                                    modelInput = if (isGroq) "openai/gpt-oss-20b" else "gemini-3.5-flash-lite"
                                    saveModel(modelInput)
                                }
                                .padding(horizontal = 18.dp, vertical = 9.dp)
                        ) { Text(if (isGroq) "Default (gpt-oss-20b)" else "Fast (Flash-Lite)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                    }
                    Spacer(Modifier.height(12.dp))
                    // Gemini test: key/model/latency check user can run.
                    // Keyed by provider: Groq's "Works" result was still
                    // shown under "Test Gemini" after switching tabs.
                    var testResult by remember(isGroq) { mutableStateOf("") }
                    var testing by remember(isGroq) { mutableStateOf(false) }
                    val testScope = rememberCoroutineScope()
                    Box(
                        modifier = Modifier.clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable(enabled = !testing) {
                                testing = true; testResult = "Testing…"
                                testScope.launch {
                                    testResult = withContext(Dispatchers.IO) {
                                        val key = if (isGroq) GroqKeyStore.load(ctx) else GeminiKeyStore.load(ctx)
                                        if (key.isNullOrBlank()) "No API key saved"
                                        else try {
                                            val t0 = System.currentTimeMillis()
                                            // Test uses ONLY this provider's saved model.
                                            val model = (if (isGroq) preferences.translatorGroqModel
                                                else preferences.translatorGeminiModel).trim()
                                                .removePrefix("models/")
                                                .takeIf { it.isNotBlank() && (isGroq != it.startsWith("gemini")) && !it.startsWith("llama") }
                                                ?: if (isGroq) "openai/gpt-oss-20b" else "gemini-3.5-flash-lite"
                                            val conn = (java.net.URL(
                                                if (isGroq) "https://api.groq.com/openai/v1/chat/completions"
                                                else "https://generativelanguage.googleapis.com/v1beta/models/" +
                                                    java.net.URLEncoder.encode(model, "UTF-8") + ":generateContent")
                                                .openConnection() as java.net.HttpURLConnection).apply {
                                                requestMethod = "POST"; connectTimeout = 8000; readTimeout = 15000
                                                doOutput = true
                                                setRequestProperty("Content-Type", "application/json")
                                                if (isGroq) setRequestProperty("Authorization", "Bearer " + key.filter { !it.isWhitespace() })
                                                else setRequestProperty("x-goog-api-key", key.filter { !it.isWhitespace() })
                                            }
                                            conn.outputStream.use { it.write(
                                                (if (isGroq) "{\"model\":" + org.json.JSONObject.quote(model) + ",\"messages\":[{\"role\":\"user\",\"content\":\"Reply with OK\"}],\"max_tokens\":8}"
                                                 else "{\"contents\":[{\"parts\":[{\"text\":\"Reply with OK\"}]}],\"generationConfig\":{\"maxOutputTokens\":8}}")
                                                    .toByteArray(Charsets.UTF_8)) }
                                            val code = conn.responseCode
                                            val ms = System.currentTimeMillis() - t0
                                            val errBody = if (code in 200..299) "" else try {
                                                conn.errorStream?.use { input ->
                                                    val out = java.io.ByteArrayOutputStream()
                                                    val buffer = ByteArray(4096)
                                                    var total = 0
                                                    while (total <= 16 * 1024) {
                                                        val read = input.read(buffer)
                                                        if (read < 0) break
                                                        total += read
                                                        out.write(buffer, 0, read)
                                                    }
                                                    out.toString(Charsets.UTF_8.name())
                                                }?.replace(Regex("\\s+"), " ")?.take(160) ?: ""
                                            } catch (_: Throwable) { "" }
                                            conn.disconnect()
                                            if (code in 200..299) "\u2713 Works — $providerName OK, $model, ${ms}ms"
                                            else "$providerName error HTTP $code — " + (if (errBody.isNotBlank()) errBody else when (code) {
                                                400, 403 -> "key or model rejected"
                                                404 -> "model not found"
                                                429 -> "limit/quota reached"
                                                503 -> "Gemini busy, try again"
                                                else -> "see Google AI Studio"
                                            })
                                        } catch (e: Throwable) { "Gemini test failed: ${e.javaClass.simpleName}" }
                                    }
                                    testing = false
                                }
                            }
                            .padding(horizontal = 18.dp, vertical = 9.dp)
                    ) { Text(if (testing) "Testing…" else "Test $providerName", color = MaterialTheme.colorScheme.onPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                    if (testResult.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        val testOk = testResult.startsWith("\u2713")
                        Text(
                            testResult, fontSize = 13.sp,
                            fontWeight = if (testOk) FontWeight.Bold else FontWeight.Normal,
                            color = when {
                                testOk -> Color(0xFF2EA86A)
                                testResult == "Testing…" -> MaterialTheme.colorScheme.onSurfaceVariant
                                else -> Color(0xFFFF5252)
                            }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Without a key, or if Gemini returns an error, on-device ML Kit is used instead.",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                }
            }
        }

        SettingsCategoryHeader(title = "Cloudflare Backup (Voice + Translator)")
        run {
            val ctx = LocalContext.current
            var accountInput by remember { mutableStateOf("") }
            var tokenInput by remember { mutableStateOf("") }
            var hasCf by remember { mutableStateOf(CloudflareKeyStore.hasKey(ctx)) }
            var cfEnabled by remember { mutableStateOf(CloudflareKeyStore.isEnabled(ctx)) }
            var cfMsg by remember { mutableStateOf("") }
            var cfTesting by remember { mutableStateOf(false) }
            val cfScope = rememberCoroutineScope()
            SettingsGroup(modifier = Modifier.padding(horizontal = 16.dp)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Off by default (it can be slow — on-device is used instead). Turn it on only if you want Cloudflare Workers AI (Gemma) as backup when Gemini/Groq quota ends. Only dictated or translator text is sent to Cloudflare — never regular typing or passwords. Cloudflare says it does not train on or retain this text.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Use Cloudflare backup", fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        androidx.compose.material3.Switch(checked = cfEnabled, onCheckedChange = { cfEnabled = it; CloudflareKeyStore.setEnabled(ctx, it) })
                    }
                    Text("Get a free Cloudflare Workers AI token ↗", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable { try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://dash.cloudflare.com/?to=/:account/ai/workers-ai"))) } catch (_: Exception) {} }.padding(vertical = 4.dp))
                    Text("Guide: Cloudflare dashboard > AI > Workers AI > Use REST API > create token, copy Account ID and token.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    Text(if (hasCf) "Cloudflare saved (encrypted, on this phone only)" else "Enter Cloudflare Account ID", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(8.dp))
                    BasicTextField(value = accountInput, onValueChange = { accountInput = it }, singleLine = true,
                        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp), cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 12.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("Enter Cloudflare API token", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(8.dp))
                    BasicTextField(value = tokenInput, onValueChange = { tokenInput = it }, visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), singleLine = true,
                        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp), cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 12.dp))
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.primary).clickable {
                            if (accountInput.isNotBlank() && tokenInput.isNotBlank()) {
                                if (CloudflareKeyStore.save(ctx, accountInput, tokenInput)) { accountInput = ""; tokenInput = ""; hasCf = true; cfMsg = "Saved" } else cfMsg = "Could not save — please try again"
                            } else cfMsg = "Enter both Account ID and token"
                        }.padding(horizontal = 18.dp, vertical = 9.dp)) { Text("Save", color = MaterialTheme.colorScheme.onPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                        Box(modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, Color.Gray.copy(alpha = 0.5f), RoundedCornerShape(50)).clickable {
                            if (!cfTesting) { cfTesting = true; cfMsg = "Testing…"; cfScope.launch {
                                cfMsg = withContext(Dispatchers.IO) {
                                    val creds = CloudflareKeyStore.load(ctx) ?: return@withContext "Save Account ID and token first"
                                    try {
                                        val acct = creds.first.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
                                        val conn = (java.net.URL("https://api.cloudflare.com/client/v4/accounts/$acct/ai/v1/chat/completions").openConnection() as java.net.HttpURLConnection).apply {
                                            requestMethod = "POST"; connectTimeout = 8000; readTimeout = 15000; doOutput = true
                                            setRequestProperty("Content-Type", "application/json"); setRequestProperty("Authorization", "Bearer " + creds.second.filter { !it.isWhitespace() })
                                        }
                                        conn.outputStream.use { it.write("{\"model\":\"@cf/google/gemma-4-26b-a4b-it\",\"messages\":[{\"role\":\"user\",\"content\":\"Reply with OK\"}],\"max_tokens\":8}".toByteArray(Charsets.UTF_8)) }
                                        val code = conn.responseCode; conn.disconnect()
                                        when (code) { in 200..299 -> "✓ Works"; 429 -> "Daily limit reached"; 401, 403 -> "Token not working — check Account ID/token"; else -> "HTTP $code" }
                                    } catch (e: Throwable) { "Test failed: ${e.javaClass.simpleName}" }
                                }; cfTesting = false
                            } }
                        }.padding(horizontal = 18.dp, vertical = 9.dp)) { Text("Test Cloudflare", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                        if (hasCf) Box(modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, Color.Gray.copy(alpha = 0.5f), RoundedCornerShape(50)).clickable { CloudflareKeyStore.clear(ctx); hasCf = false; cfMsg = "" }.padding(horizontal = 18.dp, vertical = 9.dp)) { Text("Remove", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                    }
                    if (cfMsg.isNotEmpty()) { Spacer(Modifier.height(8.dp)); Text(cfMsg, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }

        SettingsCategoryHeader(title = "Translation Mode")
        SettingsGroup(modifier = Modifier.padding(horizontal = 16.dp)) {
            SettingsRadioOption(
                title = "Idiomatic",
                subtitle = "Natural, sense-for-sense translation",
                selected = preferences.translatorMode != "literal",
                position = GroupPosition.TOP,
                onSelect = { onUpdateTranslatorMode("idiomatic") }
            )
            SettingsRadioOption(
                title = "Literal",
                subtitle = "Close, word-for-word translation (on-device)",
                selected = preferences.translatorMode == "literal",
                position = GroupPosition.BOTTOM,
                onSelect = { onUpdateTranslatorMode("literal") }
            )
        }
        SettingsCategoryHeader(title = "Emoji Pager")
        SettingsGroup(modifier = Modifier.padding(horizontal = 16.dp)) {
            SettingsRadioOption(
                title = "Vertical",
                subtitle = "Scroll emojis up and down (system picker)",
                selected = preferences.emojiPagerMode != "horizontal",
                position = GroupPosition.TOP,
                onSelect = { onUpdateEmojiPagerMode("vertical") }
            )
            SettingsRadioOption(
                title = "Horizontal",
                subtitle = "Swipe emojis left and right in pages",
                selected = preferences.emojiPagerMode == "horizontal",
                position = GroupPosition.BOTTOM,
                onSelect = { onUpdateEmojiPagerMode("horizontal") }
            )
        }
    }
}
