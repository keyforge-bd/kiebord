package com.codepotro.borno.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.codepotro.borno.common.model.KeyDef
import com.codepotro.borno.common.model.KeyType
import com.codepotro.borno.common.model.ShiftState

@Immutable
data class KeyboardColorScheme(
    val containerBackground: Color,
    val keyBackground: Color,
    val keyForeground: Color,
    val keyBorder: Color,
    val keyShadow: Color = Color(0x00000000),
    val actionKeyBackground: Color,
    val actionKeyForeground: Color,
    val shiftActiveColor: Color,
    val accentColor: Color,
    val moreKeysBackground: Color,
    val guidelineColor: Color,
    val suggestionBackground: Color,
    val suggestionForeground: Color,
    val keyPressedBackground: Color = Color.Unspecified,
    val keyPressedForeground: Color = Color.Unspecified,
    val flatKeyForeground: Color = Color.Unspecified,
    val activeOptionHighlightColor: Color = Color.Unspecified,
    val fontPath: String? = null,
    val themeSpec: KeyboardThemeSpec? = null,
    val modifierKeyForeground: Color = Color.Unspecified,
    val modifierKeyBackground: Color = Color.Unspecified,
    val accentForeground: Color = Color.Unspecified,
    val isAdaptive: Boolean = false,
    val keyCornerRadiusDp: Float? = null,
    val isLiquid: Boolean = false,
    /** User Key Roundness override (dp); wins over theme/spec radius when set. */
    val keyRoundnessOverrideDp: Float? = null
) {

    // Translucent key colours (e.g. #21ffffff white at 13% over a dark
    // container) must be composited over the container before contrast
    // math; treating them as opaque white flipped white labels to black
    // on dark themes (Oceanic Abyss preview, unreadable).
    private fun compositeOver(fg: Color, bg: Color): Color {
        if (fg == Color.Unspecified) return bg
        val a = fg.alpha.coerceIn(0f, 1f)
        return Color(
            red = fg.red * a + bg.red * (1f - a),
            green = fg.green * a + bg.green * (1f - a),
            blue = fg.blue * a + bg.blue * (1f - a),
            alpha = 1f
        )
    }

    fun withKeyRoundness(dp: Float): KeyboardColorScheme =
        copy(keyRoundnessOverrideDp = dp.coerceIn(0f, 32f))

    /** Liquid tint: 0 = more clear (translucent keys), 0.5 default, 1 = more tinted (solid). */
    fun withLiquidTint(amount: Float): KeyboardColorScheme {
        if (!isLiquid) return this
        val a = amount.coerceIn(0f, 1f)
        val keyAlpha = 0.38f + a * 0.62f
        return copy(
            keyBackground = keyBackground.copy(alpha = keyAlpha),
            actionKeyBackground = actionKeyBackground.copy(alpha = (keyAlpha + 0.12f).coerceAtMost(1f)),
            moreKeysBackground = moreKeysBackground.copy(alpha = (keyAlpha + 0.25f).coerceAtMost(1f)),
            keyBorder = keyBorder.copy(alpha = 0.25f + a * 0.55f)
        )
    }
    val effectiveActiveOptionHighlight: Color
        get() {
            if (activeOptionHighlightColor != Color.Unspecified) return activeOptionHighlightColor
            if (accentColor != Color.Unspecified && ThemeColorUtils.contrastRatio(accentColor, containerBackground) >= 1.25f) {
                return accentColor
            }
            if (shiftActiveColor != Color.Unspecified && ThemeColorUtils.contrastRatio(shiftActiveColor, containerBackground) >= 1.25f) {
                return shiftActiveColor
            }
            val isDark = themeSpec?.isDark ?: ThemeColorUtils.isColorDark(containerBackground)
            return if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
        }

    val effectiveFontFamily: androidx.compose.ui.text.font.FontFamily?
        get() {
            val path = fontPath ?: themeSpec?.fontPath ?: return null
            return try {
                val file = java.io.File(path)
                if (file.exists() && file.isFile && file.canRead()) {
                    val typeface = android.graphics.Typeface.createFromFile(file)
                    if (typeface != null) androidx.compose.ui.text.font.FontFamily(typeface) else null
                } else null
            } catch (_: Throwable) {
                null
            }
        }
    fun resolveKeycapVisual(
        rowIndex: Int = 0,
        keyIndex: Int = 0,
        key: KeyDef,
        isPressed: Boolean = false,
        showKeyBorders: Boolean = true,
        showKeyShadows: Boolean = true,
        size: Size = Size.Zero,
        scaleFactor: Float = 1.0f
    ): ResolvedKeyVisual {
        val spec = themeSpec
        if (spec != null) {
            val style = spec.resolveKeycapStyle(rowIndex, keyIndex, key)
            val explicitOverride = spec.resolvePerKeyOverride(rowIndex, keyIndex, key)
            val bgHex = if (isPressed) (style.pressedBackground ?: style.background) else style.background
            val fgHex = if (isPressed) (style.pressedForeground ?: style.foreground) else style.foreground

            val isComma = key.type == KeyType.CHARACTER && (key.label == "," || key.label == "،")
            val isActionOrModifier = key.type == KeyType.SHIFT || key.type == KeyType.DELETE || key.type == KeyType.ACTION || key.type == KeyType.SYMBOLS || isComma
            val hasExplicitKeyBg = explicitOverride?.background != null
            val isPillColoredKey = key.type == KeyType.ACTION || key.type == KeyType.SYMBOLS || key.type == KeyType.SPACE || hasExplicitKeyBg

            val hasContainerBackdrop = spec.background.gradient != null || spec.background.image != null
            val flatKeyBg = if (hasContainerBackdrop) Color.Transparent else containerBackground

            val defaultBg = when {
                key.type == KeyType.ACTION -> accentColor
                key.type == KeyType.SYMBOLS -> actionKeyBackground
                key.type == KeyType.SPACE || key.type == KeyType.SWITCH_LANGUAGE || key.type == KeyType.EMOJI -> if (showKeyBorders || key.type == KeyType.SPACE) keyBackground else flatKeyBg
                showKeyBorders -> if (isActionOrModifier) actionKeyBackground else keyBackground
                else -> flatKeyBg
            }

            val baseBgColor = if (showKeyBorders || hasExplicitKeyBg) {
                if (bgHex != null) cachedParseHex(bgHex, defaultBg) else defaultBg
            } else {
                when {
                    key.type == KeyType.ACTION -> if (bgHex != null) cachedParseHex(bgHex, accentColor) else accentColor
                    key.type == KeyType.SPACE -> {
                        val spaceHex = spec.spaceKey?.background ?: style.background
                        if (spaceHex != null) cachedParseHex(spaceHex, keyBackground) else keyBackground
                    }
                    key.type == KeyType.SYMBOLS -> {
                        val symHex = style.background
                        if (symHex != null) cachedParseHex(symHex, actionKeyBackground) else actionKeyBackground
                    }
                    else -> flatKeyBg
                }
            }

            val activeBgColor = if (isPressed) {
                when {
                    style.pressedBackground != null -> cachedParseHex(style.pressedBackground)
                    key.type == KeyType.ACTION -> accentColor.copy(alpha = 0.8f)
                    keyPressedBackground != Color.Unspecified -> keyPressedBackground
                    else -> accentColor.copy(alpha = 0.28f)
                }
            } else {
                baseBgColor
            }

            val fgColor = when {
                explicitOverride?.foreground != null -> cachedParseHex(explicitOverride.foreground, keyForeground)
                key.type == KeyType.SPACE && spec.spaceKey?.foreground != null -> cachedParseHex(spec.spaceKey.foreground, keyForeground)
                key.type == KeyType.ACTION -> if (fgHex != null) cachedParseHex(fgHex, actionKeyForeground) else actionKeyForeground
                isPressed && keyPressedForeground != Color.Unspecified -> keyPressedForeground
                !showKeyBorders && style.flatForeground != null -> cachedParseHex(style.flatForeground)
                !showKeyBorders && flatKeyForeground != Color.Unspecified -> flatKeyForeground
                !showKeyBorders -> {
                    val baseFg = if (fgHex != null) cachedParseHex(fgHex) else keyForeground
                    ThemeColorUtils.ensureContrast(baseFg, containerBackground)
                }
                fgHex != null -> cachedParseHex(fgHex)
                else -> keyForeground
            }

            val stroke = style.stroke
            val strokeColor = if (showKeyBorders && stroke != null && stroke.widthDp > 0f) {
                val parsed = cachedParseHex(stroke.color, keyBorder)
                parsed.copy(alpha = (parsed.alpha * stroke.alpha).coerceIn(0f, 1f))
            } else {
                Color.Transparent
            }

            val strokeWidth = if (showKeyBorders && stroke != null && stroke.widthDp > 0f) {
                stroke.widthDp.dp
            } else {
                0.dp
            }

            val hasKeyTile = showKeyBorders || isPillColoredKey
            val shadow = style.shadow
            val shadowColor = if (showKeyShadows && hasKeyTile) {
                if (shadow != null && shadow.elevationDp > 0f) {
                    val parsed = cachedParseHex(shadow.color, keyShadow)
                    if (parsed.alpha > 0.8f) parsed.copy(alpha = 0.28f) else parsed
                } else if (keyShadow.alpha > 0.01f) {
                    if (keyShadow.alpha > 0.8f) keyShadow.copy(alpha = 0.28f) else keyShadow
                } else {
                    Color.Transparent
                }
            } else {
                Color.Transparent
            }

            val shadowElevation = if (showKeyShadows && hasKeyTile) {
                if (shadow != null && shadow.elevationDp > 0f) {
                    shadow.elevationDp.dp
                } else if (keyShadow.alpha > 0.01f) {
                    (1.5f * scaleFactor).dp
                } else {
                    0.dp
                }
            } else {
                0.dp
            }

            val isPill = if (keyRoundnessOverrideDp != null) false else style.isPill ?: (style.cornerRadiusDp == null && (key.type == KeyType.ACTION || key.type == KeyType.SYMBOLS || (!showKeyBorders && key.type == KeyType.SPACE)))
            val cornerRadius = (keyRoundnessOverrideDp ?: style.cornerRadiusDp)?.dp

            val brush = if (!isPressed && (showKeyBorders || key.type == KeyType.ACTION || key.type == KeyType.SPACE)) {
                style.gradient?.toBrush(size)
            } else {
                null
            }

            return ResolvedKeyVisual(
                backgroundColor = activeBgColor,
                backgroundBrush = brush,
                // Theme audit v27: some bundled/custom themes put white
                // labels on light enter/pressed colours (contrast <3).
                foregroundColor = ThemeColorUtils.ensureContrast(
                    fgColor,
                    compositeOver(activeBgColor, containerBackground),
                    minContrast = 3.5f
                ),
                strokeColor = strokeColor,
                strokeWidthDp = strokeWidth,
                shadowColor = shadowColor,
                shadowElevationDp = shadowElevation,
                cornerRadiusDp = cornerRadius,
                isPill = isPill,
                skin = style.skin,
                alpha = style.alpha
            )
        }

        val isPunctuationModifier = key.type == KeyType.CHARACTER && (key.label == "," || key.label == "،" || key.label == "." || key.label == "।")
        val isModifierKey = key.type == KeyType.SHIFT || key.type == KeyType.DELETE || key.type == KeyType.SYMBOLS || isPunctuationModifier
        val isActionKey = key.type == KeyType.ACTION
        val effectiveModifierBg = if (modifierKeyBackground != Color.Unspecified) modifierKeyBackground else actionKeyBackground
        val effectiveModifierFg = if (modifierKeyForeground != Color.Unspecified) modifierKeyForeground else keyForeground

        val isPillColoredKey = isActionKey || key.type == KeyType.SPACE || key.type == KeyType.SYMBOLS
        val baseBackground = when {
            isActionKey -> if (isAdaptive) actionKeyBackground else accentColor
            key.type == KeyType.SPACE -> keyBackground
            showKeyBorders && isModifierKey -> effectiveModifierBg
            showKeyBorders -> keyBackground
            !isAdaptive && key.type == KeyType.SYMBOLS -> actionKeyBackground
            else -> containerBackground
        }

        val activeBackground = if (isPressed) {
            if (isActionKey) {
                if (isAdaptive) actionKeyBackground.copy(alpha = 0.8f) else accentColor.copy(alpha = 0.8f)
            } else if (showKeyBorders && isModifierKey && isAdaptive) {
                effectiveModifierBg.copy(alpha = 0.75f)
            } else if (keyPressedBackground != Color.Unspecified) {
                keyPressedBackground
            } else {
                accentColor.copy(alpha = 0.28f)
            }
        } else {
            baseBackground
        }

        val fg = when {
            isActionKey -> actionKeyForeground
            isPressed && keyPressedForeground != Color.Unspecified -> keyPressedForeground
            key.type == KeyType.SPACE -> keyForeground
            !showKeyBorders && flatKeyForeground != Color.Unspecified -> flatKeyForeground
            !showKeyBorders -> ThemeColorUtils.ensureContrast(keyForeground, containerBackground)
            isModifierKey && effectiveModifierFg != Color.Unspecified -> effectiveModifierFg
            else -> keyForeground
        }

        val isPillShape = isActionKey || key.type == KeyType.SYMBOLS || (!showKeyBorders && key.type == KeyType.SPACE)
        val hasTile = showKeyBorders || isActionKey || key.type == KeyType.SPACE || (!isAdaptive && key.type == KeyType.SYMBOLS)
        val strokeCol = if (showKeyBorders && keyBorder.alpha > 0.01f) keyBorder else Color.Transparent
        val strokeWidth = if (showKeyBorders && keyBorder.alpha > 0.01f) 0.5.dp else 0.dp
        val shadowCol = if (showKeyShadows && hasTile && keyShadow.alpha > 0.01f) keyShadow else Color.Transparent
        val shadowElevation = if (showKeyShadows && hasTile && keyShadow.alpha > 0.01f) (1.5f * scaleFactor).dp else 0.dp

        return ResolvedKeyVisual(
            backgroundColor = activeBackground,
            backgroundBrush = null,
            foregroundColor = ThemeColorUtils.ensureContrast(
                fg,
                compositeOver(activeBackground, containerBackground),
                minContrast = 3.5f
            ),
            strokeColor = strokeCol,
            strokeWidthDp = strokeWidth,
            shadowColor = shadowCol,
            shadowElevationDp = shadowElevation,
            cornerRadiusDp = (keyRoundnessOverrideDp ?: keyCornerRadiusDp)?.dp,
            isPill = isPillShape && keyRoundnessOverrideDp == null && keyCornerRadiusDp == null,
            skin = null,
            alpha = 1.0f
        )
    }

    fun getCustomIconName(keyType: KeyType, shiftState: ShiftState = ShiftState.UNSHIFTED): String? {
        val icons = themeSpec?.icons ?: return null
        return when (keyType) {
            KeyType.SHIFT -> when (shiftState) {
                ShiftState.UNSHIFTED -> icons.shift
                ShiftState.ONE_SHOT -> icons.shiftOneShot ?: icons.shift
                ShiftState.CAPS_LOCK -> icons.capsLock ?: icons.shift
            }
            KeyType.DELETE -> icons.backspace
            KeyType.ACTION -> icons.action
            KeyType.SWITCH_LANGUAGE -> icons.language
            KeyType.EMOJI -> icons.emoji
            KeyType.MORE_KEYS -> icons.moreKeys
            else -> null
        }
    }

    fun getCustomIcon(key: KeyDef, shiftState: ShiftState = ShiftState.UNSHIFTED): String? {
        val icons = themeSpec?.icons ?: return null
        val label = key.label.lowercase().trim()
        when (label) {
            "emoji", "\uD83D\uDE00" -> if (!icons.emoji.isNullOrBlank()) return icons.emoji
            "settings" -> if (!icons.settings.isNullOrBlank()) return icons.settings
            "voice", "mic" -> if (!icons.voice.isNullOrBlank()) return icons.voice
            "search" -> if (!icons.search.isNullOrBlank()) return icons.search
        }
        return getCustomIconName(key.type, shiftState)
    }

    companion object {
        private val hexColorCache = java.util.concurrent.ConcurrentHashMap<String, Color>(128)

        private fun cachedParseHex(hex: String): Color {
            hexColorCache[hex]?.let { return it }
            val parsed = ThemeColorUtils.parseHexColor(hex)
            hexColorCache[hex] = parsed
            return parsed
        }

        private fun cachedParseHex(hex: String, fallback: Color): Color {
            hexColorCache[hex]?.let { return it }
            val parsed = ThemeColorUtils.parseHexColor(hex, fallback)
            if (parsed != fallback) {
                hexColorCache[hex] = parsed
            }
            return parsed
        }

        val DefaultDark = KeyboardColorScheme(
            containerBackground = Color(0xFF222222),
            keyBackground = Color(0xFF424242),
            keyForeground = Color(0xFFFFFFFF),
            keyBorder = Color(0x00000000),
            keyShadow = Color(0x4D000000),
            actionKeyBackground = Color(0xFF313131),
            actionKeyForeground = Color(0xFFFFFFFF),
            shiftActiveColor = Color(0xFF426DEF),
            accentColor = Color(0xFF426DEF),
            moreKeysBackground = Color(0xFF424242),
            guidelineColor = Color(0xFF426DEF),
            suggestionBackground = Color(0xFF222222),
            suggestionForeground = Color(0xBFFFFFFF),
            keyPressedBackground = Color(0xFF1D1D1D),
            keyPressedForeground = Color(0xFFFFFFFF)
        )

        val AmoledBlack = KeyboardColorScheme(
            containerBackground = Color(0xFF000000),
            keyBackground = Color(0xFF18181B),
            keyForeground = Color(0xFFFFFFFF),
            keyBorder = Color(0xFF222225),
            keyShadow = Color(0x00000000),
            actionKeyBackground = Color(0xFF111113),
            actionKeyForeground = Color(0xFF04294E),
            shiftActiveColor = Color(0xFFA8C7FA),
            accentColor = Color(0xFFA8C7FA),
            moreKeysBackground = Color(0xFF232328),
            guidelineColor = Color(0xFFA8C7FA),
            suggestionBackground = Color(0xFF000000),
            suggestionForeground = Color(0xFFFFFFFF)
        )

        val DefaultLight = KeyboardColorScheme(
            containerBackground = Color(0xFFE9EAEE),
            keyBackground = Color(0xFFFFFFFF),
            keyForeground = Color(0xFF000000),
            keyBorder = Color(0x00000000),
            keyShadow = Color(0x4D000000),
            actionKeyBackground = Color(0xFFDCDFE5),
            actionKeyForeground = Color(0xFFFFFFFF),
            shiftActiveColor = Color(0xFF90CAF9),
            accentColor = Color(0xFF1973EA),
            moreKeysBackground = Color(0xFFFFFFFF),
            guidelineColor = Color(0xFF1973EA),
            suggestionBackground = Color(0xFFE9EAEE),
            suggestionForeground = Color(0xB3000000),
            keyPressedBackground = Color(0xFFC1C8CD),
            keyPressedForeground = Color(0xFF000000)
        )

        val TokyoNight = KeyboardColorScheme(
            containerBackground = Color(0xFF1A1B26),
            keyBackground = Color(0xFF24283B),
            keyForeground = Color(0xFFC0CAF5),
            keyBorder = Color(0xFF292E42),
            keyShadow = Color(0x00000000),
            actionKeyBackground = Color(0xFF1F2335),
            actionKeyForeground = Color(0xFF1A1B26),
            shiftActiveColor = Color(0xFF7AA2F7),
            accentColor = Color(0xFF7AA2F7),
            moreKeysBackground = Color(0xFF2E334B),
            guidelineColor = Color(0xFF7AA2F7),
            suggestionBackground = Color(0xFF1A1B26),
            suggestionForeground = Color(0xFFC0CAF5)
        )

        val Nord = KeyboardColorScheme(
            containerBackground = Color(0xFF2E3440),
            keyBackground = Color(0xFF3B4252),
            keyForeground = Color(0xFFECEFF4),
            keyBorder = Color(0xFF434C5E),
            keyShadow = Color(0x00000000),
            actionKeyBackground = Color(0xFF353B49),
            actionKeyForeground = Color(0xFF2E3440),
            shiftActiveColor = Color(0xFF88C0D0),
            accentColor = Color(0xFF88C0D0),
            moreKeysBackground = Color(0xFF434C5E),
            guidelineColor = Color(0xFF88C0D0),
            suggestionBackground = Color(0xFF2E3440),
            suggestionForeground = Color(0xFFECEFF4)
        )
        // --- Original modern themes (v2) ---
        val CleanLight = KeyboardColorScheme(
            containerBackground = Color(0xFFF2F4F7), keyBackground = Color(0xFFFFFFFF),
            keyForeground = Color(0xFF1A1C1E), keyBorder = Color(0xFFE1E4EA), keyShadow = Color(0x1A000000),
            actionKeyBackground = Color(0xFFE4E8EF), actionKeyForeground = Color(0xFF1A1C1E),
            shiftActiveColor = Color(0xFF2563EB), accentColor = Color(0xFF2563EB),
            moreKeysBackground = Color(0xFFFFFFFF), guidelineColor = Color(0xFF2563EB),
            suggestionBackground = Color(0xFFF2F4F7), suggestionForeground = Color(0xFF3A3F47),
            keyPressedBackground = Color(0xFFDCE6F7), keyPressedForeground = Color(0xFF1A1C1E),
            keyCornerRadiusDp = 10f
        )
        val SoftPastel = KeyboardColorScheme(
            containerBackground = Color(0xFFF7EEF5), keyBackground = Color(0xFFFFFFFF),
            keyForeground = Color(0xFF4A3548), keyBorder = Color(0xFFF0DCEB), keyShadow = Color(0x1AC48BB8),
            actionKeyBackground = Color(0xFFF3DFF0), actionKeyForeground = Color(0xFF4A3548),
            shiftActiveColor = Color(0xFFC257A8), accentColor = Color(0xFFC257A8),
            moreKeysBackground = Color(0xFFFFF7FC), guidelineColor = Color(0xFFC257A8),
            suggestionBackground = Color(0xFFF7EEF5), suggestionForeground = Color(0xFF6B4E68),
            keyPressedBackground = Color(0xFFF6D7EE), keyPressedForeground = Color(0xFF4A3548),
            keyCornerRadiusDp = 14f
        )
        val MidnightGradient = KeyboardColorScheme(
            containerBackground = Color(0xFF14102B), keyBackground = Color(0xFF241D47),
            keyForeground = Color(0xFFEDE9FF), keyBorder = Color(0xFF3A2F6B), keyShadow = Color(0x66000000),
            actionKeyBackground = Color(0xFF1C1638), actionKeyForeground = Color(0xFFEDE9FF),
            shiftActiveColor = Color(0xFFA78BFA), accentColor = Color(0xFF8B5CF6),
            moreKeysBackground = Color(0xFF2B2154), guidelineColor = Color(0xFFA78BFA),
            suggestionBackground = Color(0xFF14102B), suggestionForeground = Color(0xFFCFC6F5),
            keyPressedBackground = Color(0xFF3B2A7A), keyPressedForeground = Color(0xFFFFFFFF),
            keyCornerRadiusDp = 12f
        )
        val RoundedMint = KeyboardColorScheme(
            containerBackground = Color(0xFFE7F4EE), keyBackground = Color(0xFFFFFFFF),
            keyForeground = Color(0xFF17352A), keyBorder = Color(0xFFCFE8DB), keyShadow = Color(0x1A2E7D5B),
            actionKeyBackground = Color(0xFFD3EBDF), actionKeyForeground = Color(0xFF17352A),
            shiftActiveColor = Color(0xFF0E9F6E), accentColor = Color(0xFF0E9F6E),
            moreKeysBackground = Color(0xFFF4FBF7), guidelineColor = Color(0xFF0E9F6E),
            suggestionBackground = Color(0xFFE7F4EE), suggestionForeground = Color(0xFF33584A),
            keyPressedBackground = Color(0xFFC9EBDA), keyPressedForeground = Color(0xFF17352A),
            keyCornerRadiusDp = 18f
        )
        val LiquidLight = KeyboardColorScheme(
            containerBackground = Color(0xFFDCE8F2), keyBackground = Color(0xFFFFFFFF),
            keyForeground = Color(0xFF14202E), keyBorder = Color(0xFFFFFFFF), keyShadow = Color(0x14000000),
            actionKeyBackground = Color(0xFFC9D9EA), actionKeyForeground = Color(0xFF14202E),
            shiftActiveColor = Color(0xFF2F7FE0), accentColor = Color(0xFF2F7FE0),
            moreKeysBackground = Color(0xFFF4F9FD), guidelineColor = Color(0xFF2F7FE0),
            suggestionBackground = Color(0xFFDCE8F2), suggestionForeground = Color(0xFF2C4258),
            keyPressedBackground = Color(0xFFBFD9F2), keyPressedForeground = Color(0xFF14202E),
            keyCornerRadiusDp = 10f, isLiquid = true
        )
        val LiquidDark = KeyboardColorScheme(
            containerBackground = Color(0xFF10161F), keyBackground = Color(0xFF5A6B7E),
            keyForeground = Color(0xFFF2F7FC), keyBorder = Color(0xFFB9CCDE), keyShadow = Color(0x40000000),
            actionKeyBackground = Color(0xFF39485A), actionKeyForeground = Color(0xFFF2F7FC),
            shiftActiveColor = Color(0xFF6FB3F2), accentColor = Color(0xFF4A9BE8),
            moreKeysBackground = Color(0xFF232F3D), guidelineColor = Color(0xFF6FB3F2),
            suggestionBackground = Color(0xFF10161F), suggestionForeground = Color(0xFFC7D6E6),
            keyPressedBackground = Color(0xFF2E4A68), keyPressedForeground = Color(0xFFFFFFFF),
            keyCornerRadiusDp = 10f, isLiquid = true
        )
        val RgbWave = KeyboardColorScheme(
            containerBackground = Color(0xFF0B0B18), keyBackground = Color(0xFF1B1B33),
            keyForeground = Color(0xFFF2F2FF), keyBorder = Color(0xFFFF3EA5), keyShadow = Color(0x40000000),
            actionKeyBackground = Color(0xFF1B1B33), actionKeyForeground = Color(0xFFF2F2FF),
            shiftActiveColor = Color(0xFF00E5FF), accentColor = Color(0xFFFF3EA5),
            moreKeysBackground = Color(0xFF1B1B33), guidelineColor = Color(0xFFFF3EA5),
            suggestionBackground = Color(0xFF0B0B18), suggestionForeground = Color(0xFFF2F2FF),
            keyPressedBackground = Color(0xFFFF3EA5), keyPressedForeground = Color(0xFFFFFFFF),
            keyCornerRadiusDp = 12f
        )
        val RgbAmoled = KeyboardColorScheme(
            containerBackground = Color(0xFF000000), keyBackground = Color(0xFF0A0A0A),
            keyForeground = Color(0xFFFFFFFF), keyBorder = Color(0xFFFF3EA5), keyShadow = Color(0x40000000),
            actionKeyBackground = Color(0xFF0A0A0A), actionKeyForeground = Color(0xFFFFFFFF),
            shiftActiveColor = Color(0xFF00E5FF), accentColor = Color(0xFFFF3EA5),
            moreKeysBackground = Color(0xFF0A0A0A), guidelineColor = Color(0xFFFF3EA5),
            suggestionBackground = Color(0xFF000000), suggestionForeground = Color(0xFFFFFFFF),
            keyPressedBackground = Color(0xFFFF3EA5), keyPressedForeground = Color(0xFFFFFFFF),
            keyCornerRadiusDp = 12f
        )
        val TapWaveLight = KeyboardColorScheme(
            containerBackground = Color(0xFFF4F7FB), keyBackground = Color(0xFFFFFFFF),
            keyForeground = Color(0xFF16202E), keyBorder = Color(0xFF2F7FE0), keyShadow = Color(0x40000000),
            actionKeyBackground = Color(0xFFFFFFFF), actionKeyForeground = Color(0xFF16202E),
            shiftActiveColor = Color(0xFF2F7FE0), accentColor = Color(0xFF2F7FE0),
            moreKeysBackground = Color(0xFFFFFFFF), guidelineColor = Color(0xFF2F7FE0),
            suggestionBackground = Color(0xFFF4F7FB), suggestionForeground = Color(0xFF16202E),
            keyPressedBackground = Color(0xFF2F7FE0), keyPressedForeground = Color(0xFFFFFFFF),
            keyCornerRadiusDp = 14f
        )
        val TapWaveDark = KeyboardColorScheme(
            containerBackground = Color(0xFF0E141D), keyBackground = Color(0xFF1C2836),
            keyForeground = Color(0xFFEAF3FC), keyBorder = Color(0xFF4A9BE8), keyShadow = Color(0x40000000),
            actionKeyBackground = Color(0xFF1C2836), actionKeyForeground = Color(0xFFEAF3FC),
            shiftActiveColor = Color(0xFF4A9BE8), accentColor = Color(0xFF4A9BE8),
            moreKeysBackground = Color(0xFF1C2836), guidelineColor = Color(0xFF4A9BE8),
            suggestionBackground = Color(0xFF0E141D), suggestionForeground = Color(0xFFEAF3FC),
            keyPressedBackground = Color(0xFF4A9BE8), keyPressedForeground = Color(0xFF0E141D),
            keyCornerRadiusDp = 14f
        )
        val KiebordTrail = KeyboardColorScheme(
            containerBackground = Color(0xFF10131F), keyBackground = Color(0xFF1E2438),
            keyForeground = Color(0xFFE8ECFF), keyBorder = Color(0xFF7C6CFF), keyShadow = Color(0x40000000),
            actionKeyBackground = Color(0xFF1E2438), actionKeyForeground = Color(0xFFE8ECFF),
            shiftActiveColor = Color(0xFF7C6CFF), accentColor = Color(0xFF7C6CFF),
            moreKeysBackground = Color(0xFF1E2438), guidelineColor = Color(0xFF7C6CFF),
            suggestionBackground = Color(0xFF10131F), suggestionForeground = Color(0xFFE8ECFF),
            keyPressedBackground = Color(0xFF7C6CFF), keyPressedForeground = Color(0xFFFFFFFF),
            keyCornerRadiusDp = 14f
        )
        val KiebordAurora = KeyboardColorScheme(
            containerBackground = Color(0xFF07181C), keyBackground = Color(0xFF12333A),
            keyForeground = Color(0xFFE2FFF7), keyBorder = Color(0xFF2EE6A8), keyShadow = Color(0x40000000),
            actionKeyBackground = Color(0xFF12333A), actionKeyForeground = Color(0xFFE2FFF7),
            shiftActiveColor = Color(0xFF2EE6A8), accentColor = Color(0xFF2EE6A8),
            moreKeysBackground = Color(0xFF12333A), guidelineColor = Color(0xFF2EE6A8),
            suggestionBackground = Color(0xFF07181C), suggestionForeground = Color(0xFFE2FFF7),
            keyPressedBackground = Color(0xFF2EE6A8), keyPressedForeground = Color(0xFF07181C),
            keyCornerRadiusDp = 14f
        )
        val KiebordTrace = KeyboardColorScheme(
            containerBackground = Color(0xFF141414), keyBackground = Color(0xFF232323),
            keyForeground = Color(0xFFF5F5F5), keyBorder = Color(0xFFFFC24B), keyShadow = Color(0x40000000),
            actionKeyBackground = Color(0xFF232323), actionKeyForeground = Color(0xFFF5F5F5),
            shiftActiveColor = Color(0xFFFFC24B), accentColor = Color(0xFFFFC24B),
            moreKeysBackground = Color(0xFF232323), guidelineColor = Color(0xFFFFC24B),
            suggestionBackground = Color(0xFF141414), suggestionForeground = Color(0xFFF5F5F5),
            keyPressedBackground = Color(0xFFFFC24B), keyPressedForeground = Color(0xFF141414),
            keyCornerRadiusDp = 10f
        )
        val KiebordFlame = KeyboardColorScheme(
            containerBackground = Color(0xFF1C0E08), keyBackground = Color(0xFF33200F),
            keyForeground = Color(0xFFFFF1E2), keyBorder = Color(0xFFFF7A29), keyShadow = Color(0x40000000),
            actionKeyBackground = Color(0xFF33200F), actionKeyForeground = Color(0xFFFFF1E2),
            shiftActiveColor = Color(0xFFFF7A29), accentColor = Color(0xFFFF7A29),
            moreKeysBackground = Color(0xFF33200F), guidelineColor = Color(0xFFFF7A29),
            suggestionBackground = Color(0xFF1C0E08), suggestionForeground = Color(0xFFFFF1E2),
            keyPressedBackground = Color(0xFFFF7A29), keyPressedForeground = Color(0xFF1C0E08),
            keyCornerRadiusDp = 14f
        )
        val ReactiveStrokeDark = KeyboardColorScheme(
            containerBackground = Color(0xFF0A0A0C), keyBackground = Color(0xFF141418),
            keyForeground = Color(0xFFF2F2F5), keyBorder = Color(0xFF00E5FF), keyShadow = Color(0x40000000),
            actionKeyBackground = Color(0xFF141418), actionKeyForeground = Color(0xFFF2F2F5),
            shiftActiveColor = Color(0xFF00E5FF), accentColor = Color(0xFF00E5FF),
            moreKeysBackground = Color(0xFF141418), guidelineColor = Color(0xFF00E5FF),
            suggestionBackground = Color(0xFF0A0A0C), suggestionForeground = Color(0xFFF2F2F5),
            keyPressedBackground = Color(0xFF00E5FF), keyPressedForeground = Color(0xFF0A0A0C),
            keyCornerRadiusDp = 10f
        )
        val ReactiveStrokeLight = KeyboardColorScheme(
            containerBackground = Color(0xFFF7F7F9), keyBackground = Color(0xFFFFFFFF),
            keyForeground = Color(0xFF17171C), keyBorder = Color(0xFF2563EB), keyShadow = Color(0x40000000),
            actionKeyBackground = Color(0xFFFFFFFF), actionKeyForeground = Color(0xFF17171C),
            shiftActiveColor = Color(0xFF2563EB), accentColor = Color(0xFF2563EB),
            moreKeysBackground = Color(0xFFFFFFFF), guidelineColor = Color(0xFF2563EB),
            suggestionBackground = Color(0xFFF7F7F9), suggestionForeground = Color(0xFF17171C),
            keyPressedBackground = Color(0xFF2563EB), keyPressedForeground = Color(0xFFFFFFFF),
            keyCornerRadiusDp = 10f
        )
    }
}

val KeyboardColorScheme.effectiveToolbarBackground: Color
    get() {
        val hasBackdrop = themeSpec?.background?.gradient != null || themeSpec?.background?.image != null
        if (hasBackdrop) {
            val sugSpec = themeSpec?.suggestionBackground
            val isExplicitlySolid = sugSpec?.solidColor != null &&
                !ThemeColorUtils.isTransparent(sugSpec.solidColor) &&
                sugSpec.solidColor != themeSpec.background.solidColor
            if (isExplicitlySolid && suggestionBackground != Color.Unspecified && suggestionBackground.alpha > 0.05f) {
                return suggestionBackground
            }
            return Color.Transparent
        }
        return if (suggestionBackground != Color.Unspecified && suggestionBackground.alpha > 0.05f) {
            suggestionBackground
        } else {
            containerBackground
        }
    }

val KeyboardColorScheme.effectiveToolbarForeground: Color
    get() {
        val hasBackdrop = themeSpec?.background?.gradient != null || themeSpec?.background?.image != null
        val fgCandidate = if (suggestionForeground != Color.Unspecified && suggestionForeground.alpha > 0.05f) {
            suggestionForeground
        } else {
            keyForeground
        }
        if (hasBackdrop) {
            return fgCandidate
        }
        val targetBg = effectiveToolbarBackground
        return if (targetBg.alpha > 0.05f) {
            ThemeColorUtils.ensureContrast(fgCandidate, targetBg)
        } else {
            fgCandidate
        }
    }

val KeyboardColorScheme.effectiveMoreKeysBackground: Color
    get() {
        val hasImageBackdrop = themeSpec?.background?.image != null
        return if (hasImageBackdrop) {
            val isDarkTheme = themeSpec?.isDark ?: ThemeColorUtils.isColorDark(containerBackground)
            val fallback = if (isDarkTheme) Color(0xFF242428) else Color(0xFFFFFFFF)
            ThemeColorUtils.ensureFullOpacity(moreKeysBackground, fallback)
        } else {
            moreKeysBackground
        }
    }


