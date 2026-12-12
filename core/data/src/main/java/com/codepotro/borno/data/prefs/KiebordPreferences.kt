package com.codepotro.borno.data.prefs

/**
 * Immutable snapshot of all user-configurable settings and preferences for Kiebord.
 */
data class KiebordPreferences(
    // Appearance & Theming
    val theme: String = THEME_DEFAULT_DARK,
    val keyboardHeightScale: Float = 1.0f,
    val keyboardHeightScaleLandscape: Float = 1.0f,
    val chinPaddingPortraitDp: Float = 22.0f,
    val chinPaddingLandscapeDp: Float = 8.0f,
    val horizontalMarginPortraitDp: Float = 0.0f,
    val horizontalMarginLandscapeDp: Float = 0.0f,
    val showNumberRow: Boolean = false,
    val showKeyBorders: Boolean = true,
    // Liquid theme tint: 0 = more clear, 0.5 = default, 1 = more tinted.
    val themeTintAmount: Float = 0.5f,
    // Key corner radius (dp). Default 10 = moderate rounded rectangle (Borno reference), not pill.
    val keyRoundnessDp: Float = 10f,
    val keyGapScalePortrait: Float = 0.5f,
    val keyGapScaleLandscape: Float = 0.5f,
    val rowHeightScalePortrait: Float = 1.0f,
    val rowHeightScaleLandscape: Float = 1.0f,
    val keyboardFontId: String = "default",
    val emojiFontPath: String = "",
    val emojiFontName: String = "",
    val emojiPagerMode: String = "vertical",
    val showKeyShadows: Boolean = true,
    val showKeyPopups: Boolean = true,
    val showSecondaryKeys: Boolean = true,
    val showGlobeKey: Boolean = true,
    val showEmojiKey: Boolean = false,
    val showEmojiRow: Boolean = false,
    val recentEmojis: List<String> = emptyList(),

    // Preferences & Haptics
    val vibrateOnKeypress: Boolean = true,
    val vibrationType: String = VIBRATION_TYPE_HAPTIC,
    val vibrationStrength: Int = 50, // 0 - 100%
    val soundOnKeypress: Boolean = false,
    val soundVolume: Int = 100, // 1 - 100%
    val longPressDelayMs: Int = 300, // 100 - 600 ms
    val longPressPrimaryShortcutsEnabled: Boolean = true,
    val longPressPrimaryShortcutsSecondary: Boolean = true,
    val cursorTrackpadEnabled: Boolean = true,
    val spacebarSwipeMode: String = SPACEBAR_MODE_SWIPE_LAYOUT_HOLD_CURSOR,
    val oneHandedMode: String = ONE_HANDED_OFF,
    val isFloatingMode: Boolean = false,
    val floatingWidthPortraitDp: Float = 320.0f,
    val floatingWidthLandscapeDp: Float = 420.0f,
    val floatingHeightScalePortrait: Float = 1.0f,
    val floatingHeightScaleLandscape: Float = 0.95f,
    val floatingOffsetRatioXPortrait: Float = 0.5f,
    val floatingOffsetRatioYPortrait: Float = 0.7f,
    val floatingOffsetRatioXLandscape: Float = 0.5f,
    val floatingOffsetRatioYLandscape: Float = 0.7f,
    val longPressDeleteEnabled: Boolean = true,
    val selectiveDeleteEnabled: Boolean = true,
    val selectiveDeleteMode: String = DELETE_MODE_WORD,
    val fastDeleteEnabled: Boolean = false,
    val volumeKeyGesturesEnabled: Boolean = false,
    val volumeKeyGestureAction: String = VOLUME_ACTION_MOVE_CURSOR,

    // Keyboard Layouts
    val primaryLayoutId: String = LAYOUT_EN_QWERTY,
    // Fresh-install default layouts (user, 2026-12-10): English, Avro,
    // Jatiyo. Existing installs keep their saved layouts; installs that
    // never saved a layout set keep the legacy default (see
    // defaultEnabledLayoutIds) so an update never changes their layouts.
    val enabledLayoutIds: Set<String> = linkedSetOf(
        LAYOUT_EN_QWERTY,
        LAYOUT_BN_AVRO,
        LAYOUT_BN_NATIONAL
    ),

    // Corrections & Suggestions
    val suggestionsEnabled: Boolean = true,
    val nextWordPrediction: Boolean = true,
    val phoneticAutoCorrect: Boolean = true,
    val bengaliSmartPhonetic: Boolean = true,
    val bengaliShowRawInputCandidate: Boolean = true,
    val bornoRememberSuggestionChoice: Boolean = false,
    val learnedWordsEnabled: Boolean = true,
    val gestureTypingEnabled: Boolean = true,
    val showGestureTrail: Boolean = true,
    val autoCapitalization: Boolean = true,
    val doubleSpacePeriod: Boolean = true,
    val autoSpaceAfterSuggestion: Boolean = true,
    val autoSpaceAfterSuggestionDisabledLanguages: Set<String> = emptySet(),
    val autoSpaceAfterPunctuation: Boolean = true,
    val removeSpaceBeforePunctuation: Boolean = true,
    // Traditional (Bijoy-order) mode is PER LAYOUT. Default ON only for
    // জাতীয় (BSTI/2004), which follow Bijoy key positions (ি/ে typed before
    // the consonant); default OFF for প্রভাত and downloadable packs, which
    // use modern order — a global ON flipped their kar onto the next
    // consonant (কেমন -> কমেন). Overrides remember the user's toggle per
    // layout; the legacy global value only seeds the জাতীয় layouts.
    val traditionalMode: Boolean = true,
    val traditionalModeOverrides: Map<String, Boolean> = emptyMap(),
    val suggestionBarMode: String = SUGGESTION_BAR_MODE_SCROLLABLE,
    val emojiSuggestions: Boolean = true,

    // Toolbar rearrangement persistence
    val pinnedTools: List<String> = listOf("EMOJI", "TEXT_EDIT", "TRANSLATE", "CLIPBOARD", "SETTINGS"),
    val drawerTools: List<String> = listOf("RESIZER", "FLOATING", "NUMBER_ROW_TOGGLE", "SECONDARY_KEYS_TOGGLE", "KEY_POPUP_TOGGLE", "ONE_HANDED", "THEME_TOGGLE", "TRADITIONAL_MODE", "EMOJI_ROW_TOGGLE", "GRAMMAR"),

    // Voice Typing
    val voiceTypingEnabled: Boolean = true,
    val voiceTypingProvider: String = VOICE_PROVIDER_GOOGLE,
    // Voice dari/comma source, selected separately in Settings >
    // Voice Typing: Google recognizer punctuation only, the pause
    // rule, or the downloaded YellowMIST model. Existing installs
    // with the model already downloaded default to YellowMIST in the
    // repository (their previous behaviour); everyone else Pause.
    val voicePunctuationMode: String = VOICE_PUNCTUATION_PAUSE,
    // Grammar tool: ondevice or cloud; cloud provider gemini/groq.
    val grammarMode: String = GRAMMAR_ON_DEVICE,
    val grammarCloudProvider: String = "gemini",

    val autoDeleteRecentClips: Boolean = false,
    val autoDeleteRecentClipsDurationHours: Int = 24,
    // Show the latest screenshot (last 60 min) as a tappable thumbnail above the keyboard.
    // Opt-in, local-only; requires the Photos permission. Default off.
    val showRecentScreenshot: Boolean = false,
    // Screenshot pill stay time in seconds; 0 = until dismissed. Default 15.
    val screenshotPillDurationSec: Int = 15,
    // Copied-text preview pill stay time in seconds. Default 5 (was hardcoded 8).
    val copyPreviewDurationSec: Int = 5,
    // Screenshots shown in clipboard panel. Default 5.
    val clipboardScreenshotCount: Int = 5,
    // Translator bar size percent: 70 compact (default), 100 large.
    val translatorBarSizePercent: Int = 70,
    // Translator engine: "mlkit" on-device (default) or "gemini"
    // with the user's own API key (opt-in, translator text only).
    val translatorEngine: String = "mlkit",
    // Gemini translation mode: "idiomatic" (default, natural sense-for-sense)
    // or "literal" (close word-for-word).
    val translatorMode: String = "idiomatic",
    // Last user-selected translator languages; default Auto -> Bangla
    // only on first ever open, then the user's pick sticks across
    // close/reopen and restarts.
    val translatorSourceLang: String = "auto",
    val translatorTargetLang: String = "bn",
    val translatorTargetExplicit: Boolean = false,
    // Editable Gemini model name; alias tracks latest stable Flash.
    val translatorGeminiModel: String = "gemini-3.5-flash-lite",
    // Groq model is a SEPARATE pref: sharing one model field made Groq
    // and Gemini overwrite each other in Settings/test.
    val translatorGroqModel: String = "openai/gpt-oss-20b",
    // Keep translator open (with its text) when keyboard closes/reopens.
    // Default off: keyboard off = translator off, fresh normal keyboard.
    val translatorKeepOpen: Boolean = false,

    // Layout-specific dynamic extra row overrides ("${layoutId}_${rowId}" -> Boolean)
    val extraRowOverrides: Map<String, Boolean> = emptyMap(),

    // Physical / Hardware Keyboard
    val hardwareKeyboardEnabled: Boolean = true,
    val hardwareShowToolbar: Boolean = true,
    val hardwareShowOnScreenKeyboard: Boolean = false,
    val hardwareLayoutSwitchShortcut: String = HW_SHORTCUT_CTRL_SPACE,
    val hardwareBanglaDigits: Boolean = true,
    val hardwareEnglishCompose: Boolean = true,
    val hardwareCandidateSelection: Boolean = true,
    val hardwareDoubleSpacePeriod: Boolean = true,

    // Onboarding / Setup status
    val setupCompleted: Boolean = false
) {
    fun isExtraRowEnabled(layoutId: String, rowId: String, default: Boolean = true): Boolean {
        return extraRowOverrides["${layoutId}_${rowId}"] ?: default
    }

    fun isAutoSpaceAfterSuggestionLanguageEnabled(languageCode: String): Boolean {
        val lang = when {
            languageCode.startsWith("bn") -> "bn"
            languageCode.startsWith("en") -> "en"
            else -> languageCode.lowercase().trim()
        }
        return lang !in autoSpaceAfterSuggestionDisabledLanguages
    }

    fun isAutoSpaceAfterSuggestionEnabled(languageCode: String): Boolean {
        if (!autoSpaceAfterSuggestion) return false
        return isAutoSpaceAfterSuggestionLanguageEnabled(languageCode)
    }

    /** Effective Traditional mode for [layoutId]: user override, else per-layout default. */
    fun traditionalModeFor(layoutId: String): Boolean =
        traditionalModeOverrides[layoutId]
            ?: if (layoutId in TRADITIONAL_DEFAULT_LAYOUTS) traditionalMode else false

    companion object {
        /** Layouts whose key positions follow Bijoy order (Traditional default ON). */
        val TRADITIONAL_DEFAULT_LAYOUTS = setOf("bn_national", "bn_national_2004")
        const val GRAMMAR_ON_DEVICE = "ondevice"
        const val GRAMMAR_CLOUD = "cloud"
        const val VOICE_PROVIDER_GOOGLE = "google"
        const val VOICE_PUNCTUATION_GOOGLE = "google"
        const val VOICE_PUNCTUATION_PAUSE = "pause"
        const val VOICE_PUNCTUATION_YELLOW = "yellow"
        const val VOICE_PUNCTUATION_GEMINI = "gemini"
        const val VOICE_PUNCTUATION_GROQ = "groq"
        val VOICE_PUNCTUATION_MODES = setOf(
            VOICE_PUNCTUATION_GOOGLE,
            VOICE_PUNCTUATION_PAUSE,
            VOICE_PUNCTUATION_YELLOW,
            VOICE_PUNCTUATION_GEMINI,
            VOICE_PUNCTUATION_GROQ
        )

        const val THEME_DEFAULT_DARK = "default_dark"
        const val THEME_AMOLED_BLACK = "amoled_black"
        const val THEME_TOKYO_NIGHT = "tokyo_night"
        const val THEME_NORD = "nord"
        const val THEME_DEFAULT_LIGHT = "default_light"
        const val THEME_ADAPTIVE = "dynamic_adaptive"
        fun isLiquidTheme(themeId: String): Boolean =
            themeId == "liquid_auto" || themeId == "liquid_light" || themeId == "liquid_dark"
        const val THEME_ADAPTIVE_STROKED = "dynamic_adaptive_stroked"

        fun isAdaptiveTheme(themeId: String): Boolean {
            return themeId == THEME_ADAPTIVE || themeId == THEME_ADAPTIVE_STROKED || themeId == "dynamic_adaptive_light_keys"
        }

        const val ONE_HANDED_OFF = "off"
        const val ONE_HANDED_LEFT = "left"
        const val ONE_HANDED_RIGHT = "right"

        const val DELETE_MODE_WORD = "word"
        const val DELETE_MODE_CHARACTER = "character"

        const val SPACEBAR_MODE_SWIPE_LAYOUT_HOLD_CURSOR = "swipe_layout_hold_cursor"
        const val SPACEBAR_MODE_SWIPE_CURSOR_HOLD_LAYOUT = "swipe_cursor_hold_layout"

        const val VOLUME_ACTION_MOVE_CURSOR = "move_cursor"
        const val VOLUME_ACTION_SWITCH_LAYOUT = "switch_layout"

        const val VIBRATION_TYPE_HAPTIC = "haptic"
        const val VIBRATION_TYPE_VIBRATION = "vibration"

        const val SUGGESTION_BAR_MODE_NORMAL = "normal"
        const val SUGGESTION_BAR_MODE_SCROLLABLE = "scrollable"

        const val LAYOUT_EN_QWERTY = "en_qwerty"
        const val LAYOUT_BN_BORNO = "bn_borno"
        const val LAYOUT_BN_AVRO = "bn_avro"
        const val LAYOUT_BN_PROBHAT = "bn_probhat"
        const val LAYOUT_BN_NATIONAL = "bn_national"
        const val LAYOUT_BN_EASY = "bn_easy"
        const val LAYOUT_AR_ARABIC = "ar_arabic"

        /**
         * Enabled layouts when none were ever saved. Fresh installs get
         * English + Avro + Jatiyo; an existing install (setup already
         * completed / primary or order already saved) that never saved an
         * enabled set keeps the old English + Borno + Jatiyo default, so
         * updating never changes an existing user's layouts.
         */
        fun defaultEnabledLayoutIds(isExistingInstall: Boolean): LinkedHashSet<String> =
            if (isExistingInstall) {
                linkedSetOf(LAYOUT_EN_QWERTY, LAYOUT_BN_BORNO, LAYOUT_BN_NATIONAL)
            } else {
                linkedSetOf(LAYOUT_EN_QWERTY, LAYOUT_BN_AVRO, LAYOUT_BN_NATIONAL)
            }

        const val HW_SHORTCUT_CTRL_SPACE = "ctrl_space"
        const val HW_SHORTCUT_SHIFT_SPACE = "shift_space"
        const val HW_SHORTCUT_ALT_SHIFT = "alt_shift"
        const val HW_SHORTCUT_META_SPACE = "meta_space"
    }
}
