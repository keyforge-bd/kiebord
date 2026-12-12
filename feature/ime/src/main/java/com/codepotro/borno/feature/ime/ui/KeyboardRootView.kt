package com.codepotro.borno.feature.ime.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import com.codepotro.borno.data.prefs.KiebordPreferences
import com.codepotro.borno.feature.ime.NativeEngine
import com.codepotro.borno.feature.ime.translit.PhoneticTransliteration
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.ui.text.style.TextOverflow
import com.codepotro.borno.feature.ime.ui.onehanded.OneHandedSideBar
import com.codepotro.borno.feature.ime.ui.floating.FloatingCornerResizers
import com.codepotro.borno.feature.ime.ui.floating.FloatingLandingHintRect
import com.codepotro.borno.feature.ime.ui.floating.FloatingMoveHandleBar
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Close
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.codepotro.borno.feature.ime.screenshot.RecentScreenshotManager
import androidx.compose.ui.res.painterResource
import com.codepotro.borno.feature.ime.R
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import com.codepotro.borno.theme.ResolvedKeyVisual
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.codepotro.borno.feature.ime.voice.VoiceInputState
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.codepotro.borno.common.model.KeyDef
import com.codepotro.borno.common.model.KeyRow
import com.codepotro.borno.common.model.KeyType
import com.codepotro.borno.common.model.KeyboardLayoutDef
import com.codepotro.borno.common.model.ShiftState
import com.codepotro.borno.data.layout.PredefinedLayouts
import com.codepotro.borno.feature.ime.clipboard.SandboxedClipboardManager
import com.codepotro.borno.feature.ime.gesture.KeyCentroid
import com.codepotro.borno.feature.ime.ui.clipboard.ClipboardPanelView
import com.codepotro.borno.feature.ime.ui.GrammarPanelView
import com.codepotro.borno.feature.ime.ui.emoji.EmojiPanelView
import com.codepotro.borno.feature.ime.ui.emoji.EmojiRowBar
import com.codepotro.borno.feature.ime.ui.emoji.EmojiSearchCardView
import com.codepotro.borno.feature.ime.ui.emoji.EmojiSearchBarRow
import com.codepotro.borno.feature.ime.ui.emoji.EmojiSearchResultsGrid
import com.codepotro.borno.feature.ime.ui.emoji.EmojiSearchResultsStrip
import com.codepotro.borno.feature.ime.ui.emoji.EmojiSearchCatalog
import com.codepotro.borno.feature.ime.ui.resizer.LiveResizerOverlay
import com.codepotro.borno.feature.ime.action.ActionKeyVisual
import com.codepotro.borno.feature.ime.action.SpacebarLayoutSwipeHelper
import com.codepotro.borno.feature.ime.ui.textedit.TextAction
import com.codepotro.borno.feature.ime.ui.textedit.TextEditPanelView
import com.codepotro.borno.feature.ime.ui.suggestion.ExpandedSuggestionsPanelView
import com.codepotro.borno.feature.ime.ui.suggestion.SuggestionCandidate
import com.codepotro.borno.feature.ime.ui.suggestion.SuggestionLongPressDialog
import com.codepotro.borno.feature.ime.ui.suggestion.SuggestionStripView
import com.codepotro.borno.feature.ime.autofill.InlineAutofillItem
import com.codepotro.borno.feature.ime.ui.autofill.InlineAutofillStrip
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import com.codepotro.borno.feature.ime.ui.toolbar.ReorderableToolbar
import com.codepotro.borno.feature.ime.ui.toolbar.ToolbarAction
import com.codepotro.borno.feature.ime.ui.toolbar.ToolsDrawerView
import com.codepotro.borno.feature.ime.ui.dialog.LanguageSelectionDialog
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.codepotro.borno.theme.KiebordTheme
import com.codepotro.borno.theme.KeyboardColorScheme
import com.codepotro.borno.theme.ThemeColorUtils
import com.codepotro.borno.theme.effectiveToolbarBackground
import com.codepotro.borno.theme.effectiveToolbarForeground

fun resolveEffectiveKey(
    key: KeyDef,
    displayLayout: KeyboardLayoutDef,
    isBottomRow: Boolean,
    isEmailField: Boolean,
    showEmojiKey: Boolean
): KeyDef {
    return when {
        key.type == KeyType.SPACE && key.label.isBlank() -> {
            if (displayLayout.id == PredefinedLayouts.NumberPadPassword.id || key.label.isEmpty()) {
                if (key.label.isEmpty()) key else key.copy(label = "", commitText = key.commitText ?: " ")
            } else {
                val spaceLabel = if (displayLayout.isSymbolsLayout()) {
                    "Space"
                } else {
                    displayLayout.displayName ?: PredefinedLayouts.displayName(displayLayout.id)
                }
                key.copy(label = spaceLabel)
            }
        }
        key.type == KeyType.SWITCH_LANGUAGE && showEmojiKey -> key.copy(type = KeyType.EMOJI, icon = "emoji")
        isEmailField && isBottomRow && key.label == "," && !displayLayout.isSymbolsLayout() -> {
            key.copy(label = "@", commitText = "@", shiftedCommitText = "@", shiftedLabel = "@")
        }
        else -> key
    }
}

/**
 * Surfaces that must never stack (user device screenshot 2026-12-10:
 * translator bar + emoji search card together; translator left open
 * behind the emoji panel; emoji search staying after tapping other
 * tools). Opening any one of these closes every other one. The tools
 * drawer and expanded suggestions are key-area overlays and may stay
 * with the translator bar, but never with emoji search.
 *
 * One compatible pair: TRANSLATOR + VOICE. Dictating while the
 * translator is open must keep the translator open and route the
 * transcript into the translator source (user, 2026-12-10: pressing
 * the voice button turned the translator off, so voice translation
 * could never work). The voice bar overlays the toolbar row below
 * the translator card, so the two never stack visually.
 */
enum class KeyboardSurface {
    TRANSLATOR, EMOJI_SEARCH, EMOJI, CLIPBOARD, TEXT_EDIT, RESIZER, VOICE, GRAMMAR
}

/**
 * After opening [opening], exactly that surface is open — except the
 * translator/voice pair, which stays open together in either order.
 */
fun openSurfaceExclusively(
    opening: KeyboardSurface,
    currentlyOpen: Set<KeyboardSurface>
): Set<KeyboardSurface> = when {
    opening == KeyboardSurface.VOICE &&
        KeyboardSurface.TRANSLATOR in currentlyOpen ->
        setOf(KeyboardSurface.TRANSLATOR, KeyboardSurface.VOICE)
    opening == KeyboardSurface.TRANSLATOR &&
        KeyboardSurface.VOICE in currentlyOpen ->
        setOf(KeyboardSurface.TRANSLATOR, KeyboardSurface.VOICE)
    else -> setOf(opening)
}

/** Surfaces that must close when [opening] opens. */
fun surfacesToCloseOnOpen(
    opening: KeyboardSurface,
    currentlyOpen: Set<KeyboardSurface>
): Set<KeyboardSurface> = currentlyOpen - openSurfaceExclusively(opening, currentlyOpen)

/**
 * Emoji row shows only over the plain keyboard: any open panel/bar
 * (translator included) hides it, so bars never stack.
 */
fun isEmojiRowVisible(
    showEmojiRow: Boolean,
    isTranslateOpen: Boolean,
    isEmojiSearchOpen: Boolean,
    isToolsDrawerOpen: Boolean,
    isSuggestionsExpanded: Boolean,
    isTextEditOpen: Boolean,
    isClipboardOpen: Boolean,
    isEmojiOpen: Boolean
): Boolean = showEmojiRow && !isTranslateOpen && !isEmojiSearchOpen &&
    !isToolsDrawerOpen && !isSuggestionsExpanded && !isTextEditOpen &&
    !isClipboardOpen && !isEmojiOpen

/**
 * Bottom space below the keys. The default chin padding (22dp portrait) is
 * sized for gesture navigation, where the nav inset is small. On phones with
 * a 3-button navigation bar (inset ~48dp, e.g. Infinix SMART 8 Pro) adding
 * both left a big empty gap below the keys, so there the chin only adds a
 * small 4dp clearance above the nav buttons. Gesture-nav phones are unchanged.
 */
internal fun keyboardBottomPadding(navBarBottom: Dp, chinPadding: Dp): Dp {
    val extra = if (navBarBottom >= 40.dp) chinPadding.coerceIn(0.dp, 4.dp) else chinPadding
    return (navBarBottom + extra).coerceAtLeast(0.dp)
}

/**
 * Back (toolbar arrow while tools are expanded, or system back while the
 * keyboard is shown) returns from the number pad to the previous alpha
 * layout. Anywhere else back keeps its normal meaning (0.3.20).
 */
internal fun shouldReturnToAlphaOnBack(
    isNumberPadActive: Boolean,
    backContextActive: Boolean
): Boolean = isNumberPadActive && backContextActive

/**
 * The single X beside the screenshot + copy pills dismisses BOTH pills
 * (user, 2026-12-10): the screenshot is remembered as dismissed and the
 * copied-text quick-paste preview is cleared, so neither pill stays in
 * the toolbar row after the cross is tapped.
 */
internal fun dismissScreenshotAndCopyPills(
    dismissScreenshot: () -> Unit,
    clearQuickPaste: () -> Unit
) {
    dismissScreenshot()
    clearQuickPaste()
}

/**
 * Full panels overlay the stationary keyboard: taps on empty panel
 * area must not fall through to the toolbar/keys underneath, but
 * scroll drags must reach the panel content. Consuming EVERY pointer
 * event (0.3.24) also consumed the moves, so the emoji grid (an
 * AndroidView RecyclerView) and the clipboard grid could not scroll
 * at all (user report 2026-12-10). Consume only press/release;
 * moves pass through to the scrolling child.
 */
private fun Modifier.consumePanelTapsOnly(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            if (event.type == PointerEventType.Press ||
                event.type == PointerEventType.Release
            ) {
                event.changes.forEach { it.consume() }
            }
        }
    }
}

/**
 * Single temporary Undo OR Redo pill in the toolbar row (Gboard-style):
 * shown for 1 second after an edit / Undo / Redo, never pinned, never
 * permanent, never both at once. Sits beside the screenshot / copy pill
 * when one of those is showing.
 */
@Composable
private fun HistoryPill(
    action: String,
    scaleFactor: Float,
    colorScheme: KeyboardColorScheme,
    onClick: () -> Unit
) {
    val isRedo = action == "REDO"
    val pillHeight = (35 * scaleFactor).coerceIn(24f, 40f).dp
    val pillFontSize = (14 * scaleFactor).coerceIn(10f, 15f).sp
    val iconSize = (24 * scaleFactor).coerceIn(16f, 26f).dp
    val pillPaddingH = (14 * scaleFactor).coerceIn(8f, 16f).dp
    val background = if (isRedo) colorScheme.actionKeyBackground else colorScheme.keyBackground
    val foreground = if (isRedo) {
        ThemeColorUtils.ensureContrast(
            foreground = colorScheme.actionKeyForeground,
            background = colorScheme.actionKeyBackground,
            minContrast = 4.0f
        )
    } else {
        colorScheme.keyForeground
    }
    Row(
        modifier = Modifier
            .height(pillHeight)
            .clip(CircleShape)
            .background(background)
            .clickable { onClick() }
            .padding(horizontal = pillPaddingH),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Icon(
            painter = painterResource(id = if (isRedo) R.drawable.ic_redo else R.drawable.ic_undo),
            contentDescription = if (isRedo) "Redo" else "Undo",
            tint = foreground,
            modifier = Modifier.size(iconSize)
        )
        Text(
            text = if (isRedo) "Redo" else "Undo",
            color = foreground,
            fontSize = pillFontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun KeyboardRootView(
    layout: KeyboardLayoutDef,
    primaryAlphaLayout: KeyboardLayoutDef = layout,
    isEmailField: Boolean = false,
    isIncognitoMode: Boolean = false,
    shiftState: ShiftState,
    isBornoEasyKarMode: Boolean = false,
    bornoEasyTypedCluster: String = "",
    onKeyTap: (KeyDef) -> Unit,
    onKeyLongPress: (KeyDef) -> Unit,
    onTextAction: (TextAction, Boolean) -> Boolean = { _, _ -> false },
    onSpacebarTrackpadStart: () -> Unit = {},
    onSpacebarTrackpadMove: ((Int) -> Boolean)? = null,
    onSpacebarTrackpadEnd: () -> Unit = {},
    onThemeToggle: () -> Unit = {},
    onOpenThemeSettings: () -> Unit = onThemeToggle,
    defaultOneHandedMode: String = "OFF",
    onOneHandedModeChange: ((String) -> Unit)? = null,
    suggestions: List<SuggestionCandidate> = emptyList(),
    inlineAutofillItems: List<InlineAutofillItem> = emptyList(),
    selectedCandidateIndex: Int = -1,
    suggestionBarMode: String = KiebordPreferences.SUGGESTION_BAR_MODE_SCROLLABLE,
    onCandidateSelect: (SuggestionCandidate) -> Unit = {},
    onUnlearnWord: (String) -> Unit = {},
    hasPersonalMapping: (String) -> Boolean = { false },
    onSetMapping: (String) -> Unit = {},
    clipboardManager: SandboxedClipboardManager? = null,
    onPasteClip: (String) -> Unit = {},
    recentScreenshotManager: RecentScreenshotManager? = null,
    onScreenshotTap: () -> Unit = {},
    onScreenshotItemTap: (com.codepotro.borno.feature.ime.screenshot.RecentScreenshot) -> Unit = {},
    showRecentScreenshot: Boolean = false,
    clipboardScreenshotCount: Int = 5,
    copyPreviewDurationSec: Int = 5,
    emojiPagerMode: String = "vertical",
    translatorBarSizePercent: Int = 70,
    translatorEngine: String = "mlkit",
    translatorMode: String = "idiomatic",
    translatorSourceLang: String = "auto",
    translatorTargetLang: String = "bn",
    translatorTargetExplicit: Boolean = false,
    onTranslatorLanguagesChange: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onTranslatorModeChange: (String) -> Unit = {},
    translatorGeminiModel: String = "gemini-3.5-flash-lite",
    translatorGroqModel: String = "openai/gpt-oss-20b",
    translatorKeepOpen: Boolean = false,
    phoneticAutoCorrect: Boolean = true,
    suggestionChoiceFor: (String) -> String? = { null },
    onConsumeOneShotShift: () -> Unit = {},
    isPasswordField: Boolean = false,
    // Number/phone/datetime editor (service-computed): translator
    // and grammar must treat it like a password field.
    isSensitiveEditor: Boolean = false,
    emojiFontPath: String = "",
    keyGapScale: Float = 0.5f,
    rowHeightScale: Float = 1.0f,
    onRequestTypedText: () -> String = { "" },
    onInsertText: (String) -> Unit = {},
    onReplaceTextBeforeCursor: (String, String) -> Boolean = { _, _ -> false },
    grammarCloudMode: Boolean = false,
    grammarCloudProvider: String = "gemini",
    onGrammarModeChange: (Boolean) -> Unit = {},
    onTranslateComposing: (String) -> Unit = {},
    onTranslateCommit: () -> Unit = {},
    onTranslateCancel: () -> Unit = {},
    onTranslateOpenChange: (Boolean) -> Unit = {},
    onTranslatorVoiceSinkChange: (((String, Boolean, Boolean) -> Unit)?) -> Unit = {},
    onHardwareIsolatedKeySinkChange: (((String, String) -> Boolean)?) -> Unit = {},
    onOpenClipboardSettings: () -> Unit = {},
    historyCanUndo: Boolean = false,
    historyCanRedo: Boolean = false,
    undoPillUntilMs: Long = 0L,
    undoPillAction: String? = null,
    onHistoryUndo: () -> Unit = {},
    onHistoryRedo: () -> Unit = {},
    onGestureCommit: (List<Offset>, List<KeyCentroid>, Float) -> Unit = { _, _, _ -> },
    onGestureLivePredict: ((List<Offset>, List<KeyCentroid>, Float) -> String?)? = null,
    suggestionsEnabled: Boolean = true,
    initialRowHeight: Dp? = null,
    heightScalePortrait: Float = 1.0f,
    heightScaleLandscape: Float = 1.0f,
    chinPaddingPortraitDp: Float = 22.0f,
    chinPaddingLandscapeDp: Float = 8.0f,
    horizontalMarginPortraitDp: Float = 0.0f,
    horizontalMarginLandscapeDp: Float = 0.0f,
    onResizerValuesChange: ((isLandscape: Boolean, heightScale: Float, chinPaddingDp: Float, horizontalMarginDp: Float) -> Unit)? = null,
    defaultShowNumberRow: Boolean = false,
    extraRowOverrides: Map<String, Boolean> = emptyMap(),
    onNumberRowToggle: ((Boolean) -> Unit)? = null,
    showKeyBorders: Boolean = true,
    showKeyShadows: Boolean = true,
    defaultShowSecondaryKeys: Boolean = true,
    onSecondaryKeysToggle: ((Boolean) -> Unit)? = null,
    defaultShowKeyPopups: Boolean = true,
    onKeyPopupsToggle: ((Boolean) -> Unit)? = null,
    showGlobeKey: Boolean = true,
    showEmojiKey: Boolean = false,
    defaultShowEmojiRow: Boolean = false,
    recentEmojis: List<String> = emptyList(),
    onEmojiRowToggle: ((Boolean) -> Unit)? = null,
    onRecordRecentEmoji: ((String) -> Unit)? = null,
    defaultTraditionalMode: Boolean = false,
    alphaLayoutId: String = "",
    onTraditionalModeToggle: ((Boolean) -> Unit)? = null,
    onKeyPress: (KeyDef) -> Unit = {},
    onDeleteSwipeMove: (Float) -> Unit = {},
    onDeleteSwipeEnd: () -> Unit = {},
    onDeleteSwipeCancel: () -> Unit = {},
    onDeleteLongPressEnd: () -> Unit = {},
    fastDeleteEnabled: Boolean = false,
    selectiveDeleteEnabled: Boolean = true,
    spacebarSwipeMode: String = KiebordPreferences.SPACEBAR_MODE_SWIPE_LAYOUT_HOLD_CURSOR,
    onFastDelete: () -> Unit = {},
    navBarBottomInset: Dp = 0.dp,
    applySystemInsets: Boolean = true,
    isInteractive: Boolean = true,
    initialPinnedTools: List<ToolbarAction>? = null,
    initialDrawerTools: List<ToolbarAction>? = null,
    onToolbarToolsChange: ((List<ToolbarAction>, List<ToolbarAction>) -> Unit)? = null,
    onHeightScaleChange: ((Float) -> Unit)? = null,
    enabledLayoutIds: List<String> = emptyList(),
    onSwitchToLayout: (String) -> Unit = {},
    onOpenLanguagesSettings: () -> Unit = {},
    onOpenInputMethodPicker: () -> Unit = {},
    gestureTypingEnabled: Boolean = true,
    showGestureTrail: Boolean = true,
    longPressDelayMs: Long = 300L,
    longPressPrimaryShortcutsEnabled: Boolean = true,
    longPressPrimaryShortcutsSecondary: Boolean = true,
    cursorTrackpadEnabled: Boolean = true,
    inputSessionId: Int = 0,
    actionKeyVisual: ActionKeyVisual = ActionKeyVisual.DefaultEnter,
    vibrationEnabled: Boolean = true,
    voiceInputState: VoiceInputState = VoiceInputState.Idle,
    voicePunctuationStatus: String = "",
    voicePunctuationProvider: String = "",
    voicePunctuationState: String = "idle",
    onStartVoiceTyping: () -> Unit = {},
    // Explicit-language start for the EN/BN chip: the plain start
    // lambda captures the layout from composition time, so calling
    // it right after a layout switch could restart recognition in
    // the OLD language (BN chip tap kept listening in English).
    onStartVoiceTypingInLanguage: (String) -> Unit = {},
    onDismissVoiceTyping: () -> Unit = {},
    // Provider-icon tap: re-check the whole dictated session's
    // punctuation with the selected provider/model and fix it.
    onVoiceProviderTap: () -> Unit = {},
    // Persisted provider choice for the long-press popup:
    // "gemini" / "groq" / "ondevice" (default on-device).
    voiceProviderChoice: String = "ondevice",
    onVoiceProviderChoose: (String) -> Unit = {},
    voiceTypingEnabled: Boolean = true,
    isNumberPadActive: Boolean = false,
    onToggleNumberPad: () -> Unit = {},
    enablePopupHeadroom: Boolean = isInteractive,
    isFloatingMode: Boolean = false,
    floatingWidthPortraitDp: Float = 320.0f,
    floatingWidthLandscapeDp: Float = 420.0f,
    floatingHeightScalePortrait: Float = 1.0f,
    floatingHeightScaleLandscape: Float = 0.95f,
    floatingOffsetRatioXPortrait: Float = 0.5f,
    floatingOffsetRatioYPortrait: Float = 0.7f,
    floatingOffsetRatioXLandscape: Float = 0.5f,
    floatingOffsetRatioYLandscape: Float = 0.7f,
    onFloatingModeChange: ((Boolean) -> Unit)? = null,
    onFloatingSizeChange: ((isLandscape: Boolean, widthDp: Float, heightScale: Float) -> Unit)? = null,
    onFloatingPositionChange: ((isLandscape: Boolean, ratioX: Float, ratioY: Float) -> Unit)? = null,
    onFloatingTouchableRegionChanged: ((android.graphics.Region?) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colorScheme = KiebordTheme.colorScheme
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val performHaptic: (HapticFeedbackType) -> Unit = { type ->
        if (vibrationEnabled) {
            try {
                haptic.performHapticFeedback(type)
            } catch (_: Exception) {}
        }
    }

    var rootCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var rootWidthPx by remember { mutableFloatStateOf(0f) }

    val cellCoordinatesMap = remember { android.util.SparseArray<LayoutCoordinates>(64) }

    var moreKeysState by remember { mutableStateOf<MoreKeysPopupState?>(null) }
    var selectedMoreKeyIndex by remember { mutableIntStateOf(0) }
    var quickDragState by remember { mutableStateOf<QuickSymbolDragState?>(null) }
    var isSlidingSymbolMode by remember { mutableStateOf(false) }
    var isSlidingShiftMode by remember { mutableStateOf(false) }
    var slidingInitiatorKey by remember { mutableStateOf<KeyDef?>(null) }
    var dragStartPosInRoot by remember { mutableStateOf<Offset?>(null) }
    val coroutineScope = rememberCoroutineScope()
    var slidingHoveredKey by remember { mutableStateOf<KeyDef?>(null) }
    var slidingHoveredBounds by remember { mutableStateOf<Rect?>(null) }
    var slidingDwellJob by remember { mutableStateOf<Job?>(null) }
    var gestureTrail by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var fadingTrail by remember { mutableStateOf<List<Offset>>(emptyList()) }
    val trailFadeAlpha = remember { Animatable(1f) }
    var fadingTrailJob by remember { mutableStateOf<Job?>(null) }
    var cachedCentroids by remember { mutableStateOf<List<KeyCentroid>>(emptyList()) }
    var cachedKeyWidthPx by remember { mutableFloatStateOf(60f) }
    var liveGestureCandidate by remember { mutableStateOf<String?>(null) }
    var livePredictJob by remember { mutableStateOf<Job?>(null) }
    var lastPredictTimeMs by remember { mutableStateOf(0L) }

    var isLanguagePickerOpen by remember { mutableStateOf(false) }
    var longPressedCandidateTarget by remember { mutableStateOf<SuggestionCandidate?>(null) }
    var isEditingExistingMapping by remember { mutableStateOf(false) }
    var isSpacebarSwiping by remember { mutableStateOf(false) }
    var spacebarSwipeDeltaX by remember { mutableFloatStateOf(0f) }

    val activeAlphaLayoutId = remember(layout.id, primaryAlphaLayout.id) {
        SpacebarLayoutSwipeHelper.resolveActiveAlphaLayoutId(layout, primaryAlphaLayout)
    }
    val effectiveLayoutList = remember(enabledLayoutIds, activeAlphaLayoutId) {
        SpacebarLayoutSwipeHelper.resolveEffectiveLayoutList(enabledLayoutIds, activeAlphaLayoutId)
    }
    val currentLayoutIndex = remember(effectiveLayoutList, activeAlphaLayoutId) {
        SpacebarLayoutSwipeHelper.resolveCurrentIndex(effectiveLayoutList, activeAlphaLayoutId)
    }
    val commitThresholdPx = with(density) { 56.dp.toPx() }
    val n = effectiveLayoutList.size
    val targetSwipeIndex = if (isSpacebarSwiping && n > 1) {
        SpacebarLayoutSwipeHelper.resolveTargetIndex(n, currentLayoutIndex, spacebarSwipeDeltaX, commitThresholdPx)
    } else currentLayoutIndex

    // Phase 5, 6 & 8: Toolbar, Emoji, Resizer, Number row, TextEdit, Clipboard, and Tools Drawer states
    // Undo/Redo are NOT pinned and NOT permanent: one temporary pill
    // appears in the toolbar row for 1 second after an edit (Undo) or
    // after Undo (Redo), Gboard-style. They cannot be pinned.
    val defaultPinned = listOf(
        ToolbarAction.EMOJI,
        ToolbarAction.TEXT_EDIT,
        ToolbarAction.TRANSLATE,
        ToolbarAction.CLIPBOARD,
        ToolbarAction.SETTINGS
    )
    val defaultDrawer = listOf(
        ToolbarAction.RESIZER,
        ToolbarAction.FLOATING,
        ToolbarAction.NUMBER_ROW_TOGGLE,
        ToolbarAction.SECONDARY_KEYS_TOGGLE,
        ToolbarAction.KEY_POPUP_TOGGLE,
        ToolbarAction.ONE_HANDED,
        ToolbarAction.THEME_TOGGLE,
        ToolbarAction.TRADITIONAL_MODE,
        ToolbarAction.EMOJI_ROW_TOGGLE,
        ToolbarAction.GRAMMAR
    )
    var pinnedTools by remember(initialPinnedTools) {
        var pinned = (initialPinnedTools ?: defaultPinned).filter { it != ToolbarAction.SHARE_BORNO && it != ToolbarAction.UNDO && it != ToolbarAction.REDO }.distinct()
        // Translator icon must be visible in the top toolbar (user
        // request): migrate ONLY the untouched pre-translator default
        // list. Forcing TRANSLATE into every saved list made it
        // impossible to remove from the toolbar (it came back on the
        // prefs echo and evicted another pinned tool).
        val oldDefaultPinned = listOf(
            ToolbarAction.EMOJI, ToolbarAction.TEXT_EDIT, ToolbarAction.NUMBER_PAD,
            ToolbarAction.CLIPBOARD, ToolbarAction.SETTINGS
        )
        if (pinned == oldDefaultPinned) {
            pinned = pinned.map { if (it == ToolbarAction.NUMBER_PAD) ToolbarAction.TRANSLATE else it }
        }
        // 0.3.7 (versionCode 66) briefly shipped a default with TRANSLATE
        // shifted left of TEXT_EDIT; restore the approved toolbar order
        // for that untouched default list.
        val shiftedDefaultPinned = listOf(
            ToolbarAction.EMOJI, ToolbarAction.TRANSLATE, ToolbarAction.TEXT_EDIT,
            ToolbarAction.CLIPBOARD, ToolbarAction.SETTINGS
        )
        if (pinned == shiftedDefaultPinned) {
            pinned = defaultPinned
        }
        mutableStateOf(pinned)
    }
    var drawerTools by remember(initialDrawerTools, initialPinnedTools) {
        val pSet = pinnedTools.toSet()
        val dList = ((initialDrawerTools ?: defaultDrawer).filter { it != ToolbarAction.SHARE_BORNO && it != ToolbarAction.UNDO && it != ToolbarAction.REDO && it !in pSet } +
            ToolbarAction.values().filter { it != ToolbarAction.SHARE_BORNO && it != ToolbarAction.UNDO && it != ToolbarAction.REDO && it !in pSet }).distinct()
        mutableStateOf(dList)
    }

    // Hit-testing bounding boxes in root coordinates
    val toolbarItemBounds = remember { mutableMapOf<ToolbarAction, Rect>() }
    val drawerItemBounds = remember { mutableMapOf<ToolbarAction, Rect>() }
    var drawerContainerBounds by remember { mutableStateOf<Rect?>(null) }

    val updateTools: (List<ToolbarAction>, List<ToolbarAction>) -> Unit = { newPinned, newDrawer ->
        val sanitizedPinned = newPinned.filter { it != ToolbarAction.SHARE_BORNO && it != ToolbarAction.UNDO && it != ToolbarAction.REDO }.distinct()
        val pinnedSet = sanitizedPinned.toSet()
        val allActions = ToolbarAction.values().filter { it != ToolbarAction.SHARE_BORNO && it != ToolbarAction.UNDO && it != ToolbarAction.REDO }
        val sanitizedDrawer = (newDrawer.filter { it != ToolbarAction.SHARE_BORNO && it != ToolbarAction.UNDO && it != ToolbarAction.REDO && it !in pinnedSet } +
            allActions.filter { it !in pinnedSet }).distinct()

        toolbarItemBounds.keys.retainAll(sanitizedPinned.toSet())
        drawerItemBounds.keys.retainAll(sanitizedDrawer.toSet())

        pinnedTools = sanitizedPinned
        drawerTools = sanitizedDrawer
        onToolbarToolsChange?.invoke(sanitizedPinned, sanitizedDrawer)
    }

    val interchangeTools: (ToolbarAction, ToolbarAction) -> Unit = { act1, act2 ->
        if (act1 != act2) {
            val isAct1Pinned = pinnedTools.contains(act1)
            val isAct2Pinned = pinnedTools.contains(act2)
            if (isAct1Pinned && !isAct2Pinned) {
                val pIdx = pinnedTools.indexOf(act1)
                val dIdx = drawerTools.indexOf(act2)
                val newPinned = pinnedTools.toMutableList()
                val newDrawer = drawerTools.toMutableList()
                if (pIdx != -1) newPinned[pIdx] = act2
                if (dIdx != -1) newDrawer[dIdx] = act1
                updateTools(newPinned, newDrawer)
            } else if (!isAct1Pinned && isAct2Pinned) {
                val dIdx = drawerTools.indexOf(act1)
                val pIdx = pinnedTools.indexOf(act2)
                val newPinned = pinnedTools.toMutableList()
                val newDrawer = drawerTools.toMutableList()
                if (pIdx != -1) newPinned[pIdx] = act1
                if (dIdx != -1) newDrawer[dIdx] = act2
                updateTools(newPinned, newDrawer)
            }
        }
    }

    // Active drag session across toolbar and drawer
    var activeDraggingFromToolbar by remember { mutableStateOf<ToolbarAction?>(null) }
    var activeDraggingFromDrawer by remember { mutableStateOf<ToolbarAction?>(null) }
    var currentFingerInRoot by remember { mutableStateOf<Offset?>(null) }

    val moveToolbarToDrawer: (ToolbarAction) -> Unit = { toolbarAct ->
        if (pinnedTools.contains(toolbarAct)) {
            val newPinned = (pinnedTools - toolbarAct).distinct()
            val newDrawer = (drawerTools + toolbarAct).distinct()
            updateTools(newPinned, newDrawer)
        }
    }

    val moveDrawerToToolbar: (ToolbarAction) -> Unit = { drawerAct ->
        if (drawerTools.contains(drawerAct)) {
            if (pinnedTools.size >= 5) {
                // Toolbar is already at capacity (5 tools max): swap with the slot at finger position
                val finger = currentFingerInRoot
                val targetIndex = if (finger != null && rootWidthPx > 0f) {
                    val slotWidth = rootWidthPx / pinnedTools.size
                    (finger.x / slotWidth).toInt().coerceIn(0, pinnedTools.lastIndex)
                } else {
                    pinnedTools.lastIndex
                }
                val targetToolbarAct = pinnedTools[targetIndex]
                interchangeTools(drawerAct, targetToolbarAct)
            } else {
                // Toolbar has space (< 5 items): ADD TO TOOLBAR at finger slot position!
                val finger = currentFingerInRoot
                val newPinned = pinnedTools.toMutableList()
                if (finger != null && rootWidthPx > 0f && pinnedTools.isNotEmpty()) {
                    val slotWidth = rootWidthPx / (pinnedTools.size + 1)
                    val targetIndex = (finger.x / slotWidth).toInt().coerceIn(0, newPinned.size)
                    newPinned.add(targetIndex, drawerAct)
                } else {
                    newPinned.add(drawerAct)
                }
                val newDrawer = (drawerTools - drawerAct).distinct()
                updateTools(newPinned.distinct(), newDrawer)
            }
        }
    }

    var isToolbarOptionsVisible by remember { mutableStateOf(false) }
    var isFloating by remember(isFloatingMode) { mutableStateOf(isFloatingMode) }
    var oneHandedSide by remember(defaultOneHandedMode, isFloating) { mutableStateOf(if (isFloating) "OFF" else defaultOneHandedMode) } // "OFF", "RIGHT", "LEFT"
    var oneHandedSideWidth by remember { mutableFloatStateOf(64f) }
    var isEmojiOpen by remember { mutableStateOf(false) }
    var isEmojiSearchOpen by remember { mutableStateOf(false) }
    var emojiSearchQuery by remember { mutableStateOf("") }
    // All panel/bar state lives together so closeOtherSurfaces() below
    // can enforce one-surface-at-a-time from every open path.
    var isClipboardOpen by remember { mutableStateOf(false) }
    var isTextEditOpen by remember { mutableStateOf(false) }
    var isToolsDrawerOpen by remember { mutableStateOf(false) }
    var isSuggestionsExpanded by remember { mutableStateOf(false) }
    var isResizerOpen by remember { mutableStateOf(false) }
    var isGrammarOpen by remember { mutableStateOf(false) }
    // ABC behaviour (user 2026-12-12): Grammar opens panel-only,
    // keys do NOT open directly; ABC tap shows keys below panel.
    var grammarKeysOpen by remember { mutableStateOf(false) }
    // Grammar exit animation (device 2026-12-12, "animation
    // still wrong"): the panel stays composed while it sinks
    // out, so heights/layout must keep the OPEN values until
    // the exit finishes. Before, closing flipped isGrammarOpen
    // at once: panel height collapsed to 200dp, toolbar+keys
    // restored under the sinking panel, total height jumped =
    // flicker/overlap, unlike the other panels.
    var grammarShown by remember { mutableStateOf(false) }
    var grammarLastKeysOpen by remember { mutableStateOf(false) }
    var grammarSourceText by remember { mutableStateOf("") }
    // Keys below the Grammar panel edit its text (user 2026-12-12):
    // root bumps this after each routed key, panel re-syncs.
    var grammarTextVersion by remember { mutableIntStateOf(0) }

    // "Keep Translator Open" setting: session holder survives keyboard
    // hide/reopen (composition disposal) within the process.
    var isTranslateOpen by remember {
        mutableStateOf(translatorKeepOpen && TranslateSessionState.open)
    }
    // Voice flow: mic -> "Speak now" bar above the keyboard (back,
    // language label, status, mic). No minimized voice toolbar.
    var voiceLanguageRestartPending by remember { mutableStateOf(false) }
    // EN/BN label tap: layout switch lands, then restart recognition in
    // the new voice language.
    LaunchedEffect(layout.language) {
        if (voiceLanguageRestartPending) {
            voiceLanguageRestartPending = false
            onDismissVoiceTyping()
            onStartVoiceTyping()
        }
    }
    // Dismiss/hide/error must not leave a restart armed to fire
    // spontaneously on a later layout-language change.
    LaunchedEffect(voiceInputState) {
        if (voiceInputState !is VoiceInputState.Listening) {
            voiceLanguageRestartPending = false
        }
    }
    var translateInput by remember { mutableStateOf("") }
    // Raw Latin keystrokes for phonetic Bangla layouts; the source bar (and
    // ML Kit) must see Bangla script, exactly as typed, never transliteration.
    var translateRawInput by remember {
        mutableStateOf(if (translatorKeepOpen && TranslateSessionState.open) TranslateSessionState.rawInput else "")
    }
    // Cursor position in raw-input coordinates (tap-to-place in source bar).
    var translateCursorRaw by remember {
        mutableIntStateOf(if (translatorKeepOpen && TranslateSessionState.open) TranslateSessionState.cursorRaw else 0)
    }
    var translateCursorDisplay by remember { mutableIntStateOf(0) }
    var translateConfirmRequest by remember { mutableIntStateOf(0) }

    // One surface at a time (2026-12-10; translator+voice pair is the
    // one exception): every panel/bar open path
    // goes through closeOtherSurfaces() first. Closing the translator
    // this way COMMITS the translated text, same as toolbar toggle /
    // opening clipboard, so it never vanishes. Emoji search closing
    // clears its query. Tools/suggestions/language-picker overlays
    // close too; they re-open from the toolbar when wanted.
    fun closeTranslatorSurface() {
        if (!isTranslateOpen) return
        // Closing mid-dictation: stop voice too, or the recognizer's
        // final result falls through to the editor as raw transcript
        // on top of the committed translation.
        if (voiceInputState is VoiceInputState.Listening) onDismissVoiceTyping()
        translateConfirmRequest = 0
        onTranslateCommit()
        isTranslateOpen = false
        translateInput = ""
        translateRawInput = ""
        translateCursorRaw = 0
        translateCursorDisplay = 0
    }
    fun closeEmojiSearchSurface() {
        if (!isEmojiSearchOpen) return
        isEmojiSearchOpen = false
        emojiSearchQuery = ""
    }
    fun closeOtherSurfaces(opening: KeyboardSurface) {
        val currentlyOpen = buildSet {
            if (isTranslateOpen) add(KeyboardSurface.TRANSLATOR)
            if (isEmojiSearchOpen) add(KeyboardSurface.EMOJI_SEARCH)
            if (isEmojiOpen) add(KeyboardSurface.EMOJI)
            if (isClipboardOpen) add(KeyboardSurface.CLIPBOARD)
            if (isTextEditOpen) add(KeyboardSurface.TEXT_EDIT)
            if (isResizerOpen) add(KeyboardSurface.RESIZER)
            if (isGrammarOpen) add(KeyboardSurface.GRAMMAR)
            if (voiceInputState is VoiceInputState.Listening) add(KeyboardSurface.VOICE)
        }
        surfacesToCloseOnOpen(opening, currentlyOpen).forEach { surface ->
            when (surface) {
                KeyboardSurface.TRANSLATOR -> closeTranslatorSurface()
                KeyboardSurface.EMOJI_SEARCH -> closeEmojiSearchSurface()
                KeyboardSurface.EMOJI -> isEmojiOpen = false
                KeyboardSurface.CLIPBOARD -> isClipboardOpen = false
                KeyboardSurface.TEXT_EDIT -> isTextEditOpen = false
                KeyboardSurface.RESIZER -> isResizerOpen = false
                KeyboardSurface.GRAMMAR -> { isGrammarOpen = false; grammarKeysOpen = false }
                KeyboardSurface.VOICE -> onDismissVoiceTyping()
            }
        }
        isToolsDrawerOpen = false
        isToolbarOptionsVisible = false
        isSuggestionsExpanded = false
        isLanguagePickerOpen = false
    }
    fun transliterateTranslateRaw(raw: String): String {
        // Symbols layout id is bn_borno_symbols etc. — punctuation (? . , !)
        // must NOT revert the Bangla source to raw Banglish.
        val baseLayoutId = layout.id.removeSuffix("_symbols_more")
            .removeSuffix("_symbols").removeSuffix("_1").removeSuffix("_2")
        return if ((baseLayoutId == "bn_borno" || baseLayoutId == "bn_avro") && NativeEngine.isAvailable()) {
            // Same word resolution as normal composing (autocorrect +
            // remembered suggestion choice + native engine), so Avro/Borno
            // in the translator reads exactly like normal typing:
            // "amra" -> আমরা (not আম্রা), "apni" -> আপনি, "bolle" -> বললে.
            // Token = letters only, matching the normal composing buffer
            // (space/punctuation/digits finish the word and stay literal).
            Regex("[A-Za-z]+").replace(raw) { m ->
                PhoneticTransliteration.resolve(baseLayoutId, m.value, phoneticAutoCorrect, suggestionChoiceFor)
            }
        } else raw
    }
    fun refreshTranslateInput() {
        translateCursorRaw = translateCursorRaw.coerceIn(0, translateRawInput.length)
        translateInput = transliterateTranslateRaw(translateRawInput)
        translateCursorDisplay = transliterateTranslateRaw(
            translateRawInput.substring(0, translateCursorRaw)
        ).length.coerceIn(0, translateInput.length)
    }
    fun insertTranslateSource(text: String) {
        val at = translateCursorRaw.coerceIn(0, translateRawInput.length)
        translateRawInput = translateRawInput.substring(0, at) + text + translateRawInput.substring(at)
        translateCursorRaw = at + text.length
        refreshTranslateInput()
    }
    fun rawIndexForDisplay(displayIndex: Int): Int {
        var best = translateRawInput.length
        var bestDiff = Int.MAX_VALUE
        for (i in 0..translateRawInput.length) {
            val len = transliterateTranslateRaw(translateRawInput.substring(0, i)).length
            val diff = kotlin.math.abs(len - displayIndex)
            // Tie: later raw index, so tap at a grapheme end puts the
            // cursor after it and backspace deletes that grapheme.
            if (diff < bestDiff || (diff == bestDiff && i > best)) { bestDiff = diff; best = i }
        }
        return best
    }
    fun placeTranslateCursor(displayIndex: Int) {
        // Snap the tap to a grapheme boundary in the display text first
        // (Bangla conjuncts / vowel signs must not split), then map to
        // raw keystrokes. Backspace then deletes exactly before the
        // tapped position.
        val snapped = run {
            val idx = displayIndex.coerceIn(0, translateInput.length)
            if (idx == 0 || idx == translateInput.length) idx else {
                val it = java.text.BreakIterator.getCharacterInstance()
                it.setText(translateInput)
                val before = it.preceding(idx + 1).takeIf { i -> i != java.text.BreakIterator.DONE } ?: idx
                val after = it.following(idx - 1).takeIf { i -> i != java.text.BreakIterator.DONE } ?: idx
                if (idx - before <= after - idx) before else after
            }
        }
        translateCursorRaw = rawIndexForDisplay(snapped)
        refreshTranslateInput()
    }
    fun replaceTranslateDisplayRange(start: Int, end: Int, text: String) {
        val from = rawIndexForDisplay(start.coerceIn(0, translateInput.length))
        val to = rawIndexForDisplay(end.coerceIn(0, translateInput.length)).coerceAtLeast(from)
        translateRawInput = translateRawInput.substring(0, from) + text + translateRawInput.substring(to)
        translateCursorRaw = from + text.length
        refreshTranslateInput()
    }
    LaunchedEffect(isTranslateOpen, translateRawInput, translateCursorRaw, translatorKeepOpen) {
        if (translatorKeepOpen) {
            TranslateSessionState.open = isTranslateOpen
            TranslateSessionState.rawInput = if (isTranslateOpen) translateRawInput else ""
            TranslateSessionState.cursorRaw = if (isTranslateOpen) translateCursorRaw else 0
        } else {
            TranslateSessionState.open = false
            TranslateSessionState.rawInput = ""
            TranslateSessionState.cursorRaw = 0
        }
    }
    // Restored session: show Bangla display text for the kept raw input.
    LaunchedEffect(Unit) { if (isTranslateOpen) refreshTranslateInput() }
    // Service must know translator is open even before any output exists,
    // otherwise tapping the send box triggers normal recompose/selection
    // handling that fights the translator cursor/backspace.
    LaunchedEffect(isTranslateOpen, inputSessionId) { onTranslateOpenChange(isTranslateOpen) }
    // Voice typing while translator is open: transcript goes into the
    // translator SOURCE (partial results replace the previous partial),
    // never directly into the send box. Translation updates live.
    var voiceSegmentStart by remember { mutableIntStateOf(-1) }
    var voiceSegmentLength by remember { mutableIntStateOf(0) }
    // Last finalized translator voice segment, so an async Gemini
    // punctuation revision can replace exactly that segment.
    var lastVoiceFinalStart by remember { mutableIntStateOf(-1) }
    var lastVoiceFinalLength by remember { mutableIntStateOf(0) }
    LaunchedEffect(isTranslateOpen, inputSessionId) {
        // New session/open: previous utterance segment is finished,
        // or the next dictation would replace its text.
        voiceSegmentStart = -1; voiceSegmentLength = 0
        lastVoiceFinalStart = -1; lastVoiceFinalLength = 0
        if (!isTranslateOpen) { onTranslatorVoiceSinkChange(null) }
        else onTranslatorVoiceSinkChange { text, isFinal, isRevision ->
            val clean = text.trim()
            if (isRevision) {
                // Async Gemini punctuation for the last final
                // segment: replace only that range, only if it
                // still holds the same words.
                val start = lastVoiceFinalStart
                if (clean.isNotEmpty() && start >= 0) {
                    val s = start.coerceIn(0, translateRawInput.length)
                    val e = (s + lastVoiceFinalLength)
                        .coerceIn(s, translateRawInput.length)
                    val existing = translateRawInput.substring(s, e)
                    if (com.codepotro.borno.feature.ime.voice
                            .VoiceSessionTracker
                            .isPunctuationOnlyRevision(existing, clean)
                    ) {
                        val prefix = translateRawInput.substring(0, s)
                        val insert = if (prefix.isNotEmpty() &&
                            !prefix.last().isWhitespace() &&
                            !existing.startsWith(" ")
                        ) " $clean" else clean
                        translateRawInput = prefix + insert +
                            translateRawInput.substring(e)
                        lastVoiceFinalLength = insert.length
                        refreshTranslateInput()
                    }
                }
                return@onTranslatorVoiceSinkChange
            }
            if (clean.isNotEmpty()) {
                if (voiceSegmentStart < 0) {
                    // New utterance at cursor; add separating space if needed.
                    val at = translateCursorRaw.coerceIn(0, translateRawInput.length)
                    val needsSpace = at > 0 && !translateRawInput[at - 1].isWhitespace()
                    val insert = if (needsSpace) " $clean" else clean
                    voiceSegmentStart = at
                    translateRawInput = translateRawInput.substring(0, at) + insert + translateRawInput.substring(at)
                    voiceSegmentLength = insert.length
                    translateCursorRaw = at + insert.length
                } else {
                    val start = voiceSegmentStart.coerceIn(0, translateRawInput.length)
                    val end = (start + voiceSegmentLength).coerceIn(start, translateRawInput.length)
                    val prefix = translateRawInput.substring(0, start)
                    // Separator needed when the text before the segment
                    // does NOT end with whitespace (this was inverted:
                    // partials glued to the previous word, or double-spaced).
                    val insert = if (prefix.isNotEmpty() && !prefix.last().isWhitespace()) " $clean" else clean
                    translateRawInput = prefix + insert + translateRawInput.substring(end)
                    voiceSegmentLength = insert.length
                    translateCursorRaw = start + insert.length
                }
                refreshTranslateInput()
            }
            if (isFinal) {
                lastVoiceFinalStart = voiceSegmentStart
                lastVoiceFinalLength = voiceSegmentLength
                voiceSegmentStart = -1; voiceSegmentLength = 0
            }
        }
    }
    LaunchedEffect(layout.id) { if (isTranslateOpen) refreshTranslateInput() }
    // Translator backspace rule: delete ONLY edits the translator source.
    // The translated composing text in the send box is derived from the
    // source (TranslateHeaderView re-translates on input change), so it must
    // never be deleted directly in the editor.
    fun deleteTranslateSourceChar() {
        val end = translateCursorRaw.coerceIn(0, translateRawInput.length)
        if (end == 0) return
        val it = java.text.BreakIterator.getCharacterInstance()
        it.setText(translateRawInput)
        val start = it.preceding(end).takeIf { i -> i != java.text.BreakIterator.DONE } ?: (end - 1)
        val from = start.coerceAtLeast(0)
        translateRawInput = translateRawInput.substring(0, from) + translateRawInput.substring(end)
        translateCursorRaw = from
        refreshTranslateInput()
    }
    fun deleteTranslateSourceWord() {
        val end = translateCursorRaw.coerceIn(0, translateRawInput.length)
        if (end == 0) return
        val before = translateRawInput.substring(0, end)
        val trimmed = before.trimEnd()
        val cut = trimmed.lastIndexOf(' ')
        val from = if (cut < 0) 0 else cut + 1
        translateRawInput = translateRawInput.substring(0, from) + translateRawInput.substring(end)
        translateCursorRaw = from
        refreshTranslateInput()
    }

    // Grammar panel key routing (bug hunt 2026-12-12): every
    // input path edits the panel text while it is open, never
    // the editor behind it. Raw keystrokes transliterate as a
    // run on Bangla phonetic layouts, like the translator.
    fun grammarEdit(updated: String, keepRawSuffix: Boolean = false) {
        if (updated != com.codepotro.borno.feature.ime.ui.GrammarSession.text) {
            // Preserve result/status: backspace cuts the SOURCE
            // text, it must not wipe the result box (2026-12-12).
            com.codepotro.borno.feature.ime.ui.GrammarSession.save(
                updated,
                com.codepotro.borno.feature.ime.ui.GrammarSession.result,
                com.codepotro.borno.feature.ime.ui.GrammarSession.provider,
                com.codepotro.borno.feature.ime.ui.GrammarSession.status,
                baseText = grammarSourceText,
                keepRawSuffix = keepRawSuffix
            )
            grammarTextVersion++
        }
    }
    fun grammarAppendKey(raw: String) =
        grammarEdit(
            com.codepotro.borno.feature.ime.ui.GrammarSession.appendKey(raw) { transliterateTranslateRaw(it) },
            keepRawSuffix = true
        )
    fun grammarAppendDirect(direct: String) =
        grammarEdit(com.codepotro.borno.feature.ime.ui.GrammarSession.appendDirect(direct))
    fun grammarDeleteKey() =
        grammarEdit(
            com.codepotro.borno.feature.ime.ui.GrammarSession.deleteKey { transliterateTranslateRaw(it) },
            keepRawSuffix = true
        )

    // Hardware keyboard isolation: while translator/emoji-search/a
    // panel owns input, physical keys route here instead of the
    // editor behind the surface. Panels without a text target
    // swallow keys (consumed, no editor edit).
    val hardwareIsolated = isTranslateOpen || isEmojiSearchOpen ||
        isGrammarOpen ||
        isClipboardOpen || isTextEditOpen || isEmojiOpen ||
        isToolsDrawerOpen || isResizerOpen || isLanguagePickerOpen
    LaunchedEffect(hardwareIsolated, isTranslateOpen, isEmojiSearchOpen, isGrammarOpen, inputSessionId, layout.id) {
        if (!hardwareIsolated) {
            onHardwareIsolatedKeySinkChange(null)
        } else {
            onHardwareIsolatedKeySinkChange { action, text ->
                when {
                    isTranslateOpen -> when (action) {
                        "CHAR" -> {
                            if (!isStaleCrossScriptKey(layout.id, text)) {
                                insertTranslateSource(text)
                            }
                            true
                        }
                        "SPACE" -> { insertTranslateSource(" "); true }
                        "DELETE" -> { deleteTranslateSourceChar(); true }
                        "ENTER" -> { translateConfirmRequest++; true }
                        else -> true
                    }
                    isEmojiSearchOpen -> when (action) {
                        "CHAR" -> {
                            if (!isStaleCrossScriptKey(layout.id, text)) {
                                emojiSearchQuery += text
                            }
                            true
                        }
                        "SPACE" -> { emojiSearchQuery += " "; true }
                        "DELETE" -> {
                            if (emojiSearchQuery.isNotEmpty()) {
                                val q = emojiSearchQuery
                                emojiSearchQuery =
                                    q.substring(0, q.offsetByCodePoints(q.length, -1))
                            }
                            true
                        }
                        else -> true
                    }
                    isGrammarOpen -> when (action) {
                        "CHAR" -> {
                            if (!isPasswordField && !isIncognitoMode &&
                                !isStaleCrossScriptKey(layout.id, text)
                            ) grammarAppendDirect(text)
                            true
                        }
                        "SPACE" -> { grammarAppendDirect(" "); true }
                        "DELETE" -> { grammarDeleteKey(); true }
                        "ENTER" -> { grammarAppendDirect("\n"); true }
                        else -> true
                    }
                    else -> true // panel open: swallow, never editor
                }
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose { onHardwareIsolatedKeySinkChange(null) }
    }
    val handleKeyTapUnified: (KeyDef) -> Unit = { key ->
        if (gestureTrail.isNotEmpty() || fadingTrail.isNotEmpty() || liveGestureCandidate != null) {
            livePredictJob?.cancel()
            livePredictJob = null
            fadingTrailJob?.cancel()
            fadingTrailJob = null
            gestureTrail = emptyList()
            fadingTrail = emptyList()
            liveGestureCandidate = null
        }
        if (isToolbarOptionsVisible && (key.type == KeyType.CHARACTER || key.type == KeyType.DELETE || key.type == KeyType.SPACE)) {
            isToolbarOptionsVisible = false
        }
        if (voiceInputState is VoiceInputState.Listening) {
            onDismissVoiceTyping()
        }
        if (isGrammarOpen && key.type != KeyType.SHIFT &&
            key.type != KeyType.SYMBOLS &&
            key.type != KeyType.SWITCH_LANGUAGE && key.type != KeyType.EMOJI
        ) {
            // Keys below the Grammar panel edit the panel text,
            // never the editor (bug hunt 2026-12-12: the keys
            // were non-interactive, and Enter/other keys leaked
            // to the editor). Sensitive fields: swallow only.
            if (!isPasswordField && !isIncognitoMode) {
                when (key.type) {
                    KeyType.CHARACTER -> {
                        val text = key.textToCommit(shiftState)
                        if (!isStaleCrossScriptKey(layout.id, text)) {
                            grammarAppendKey(text)
                        }
                        if (shiftState == ShiftState.ONE_SHOT) {
                            onConsumeOneShotShift()
                        }
                    }
                    KeyType.SPACE -> grammarAppendKey(" ")
                    KeyType.DELETE -> grammarDeleteKey()
                    KeyType.ACTION -> grammarAppendDirect("\n")
                    else -> Unit // swallow, never editor
                }
            }
        } else if (isTranslateOpen && !isEmojiSearchOpen && key.type != KeyType.SHIFT && key.type != KeyType.SYMBOLS &&
            key.type != KeyType.SWITCH_LANGUAGE && key.type != KeyType.EMOJI
        ) {
            // Gboard-style: typing edits the translator source text, not the editor.
            when (key.type) {
                // Shift-aware, exactly like normal typing: Avro uppercase
                // letters are different phonetics (T=ট, D=ড, N=ণ, S=শ),
                // so commitText/label alone would always insert lowercase.
                KeyType.CHARACTER -> {
                    if (!isStaleCrossScriptKey(layout.id, key.textToCommit(shiftState))) {
                        insertTranslateSource(key.textToCommit(shiftState))
                    }
                    if (shiftState == ShiftState.ONE_SHOT) onConsumeOneShotShift()
                }
                KeyType.SPACE -> insertTranslateSource(" ")
                KeyType.DELETE -> deleteTranslateSourceChar()
                KeyType.ACTION -> translateConfirmRequest++
                else -> onKeyTap(key)
            }
        } else if (key.type == KeyType.EMOJI) {
            closeOtherSurfaces(KeyboardSurface.EMOJI)
            isEmojiOpen = true
        } else if (isEmojiSearchOpen) {
            when (key.type) {
                KeyType.CHARACTER -> {
                    val text = key.commitText ?: key.label
                    if (!isStaleCrossScriptKey(layout.id, text)) {
                        emojiSearchQuery += text
                    }
                }
                KeyType.DELETE -> {
                    // Empty query: no-op. Falling through deleted a
                    // character in the editor behind the search card.
                    if (emojiSearchQuery.isNotEmpty()) {
                        // Delete a whole code point: dropLast(1) split
                        // surrogate pairs (emoji in the query).
                        val q = emojiSearchQuery
                        val cut = q.offsetByCodePoints(q.length, -1)
                        emojiSearchQuery = q.substring(0, cut)
                    }
                }
                KeyType.SPACE -> {
                    emojiSearchQuery += " "
                }
                KeyType.ACTION -> {
                    // Empty/1-char query returns catalog defaults; Enter
                    // must not insert one (it inserted a smiley).
                    val topEmoji = if (emojiSearchQuery.trim().length >= 2)
                        EmojiSearchCatalog.search(emojiSearchQuery).firstOrNull() else null
                    if (topEmoji != null) {
                        val keyDef = KeyDef(label = topEmoji, type = KeyType.CHARACTER)
                        onKeyPress(keyDef)
                        onKeyTap(keyDef)
                        onRecordRecentEmoji?.invoke(topEmoji)
                    }
                    isEmojiSearchOpen = false
                    emojiSearchQuery = ""
                }
                else -> onKeyTap(key)
            }
        } else {
            onKeyTap(key)
        }
    }

    // Long-press repeat / swipe / fast delete must follow the same rule as
    // tap backspace while the translator is open. Previously these called
    // the service directly and deleted in the send box, so deletion
    // alternated between translator (tap) and send box (hold/swipe).
    // Same rule for emoji search: hold/swipe/fast delete edit the search
    // query only. They previously fell through to the service and deleted
    // text in the editor while the query stayed untouched.
    fun deleteEmojiSearchWord() {
        val trimmed = emojiSearchQuery.trimEnd()
        val cut = trimmed.lastIndexOf(' ')
        emojiSearchQuery = if (cut >= 0) trimmed.substring(0, cut + 1) else ""
    }
    val handleKeyLongPressUnified: (KeyDef) -> Unit = { key ->
        // Long-press shortcut character (more-key/flick) belongs to
        // the isolated surface: translator CHARACTER previously fell
        // through to the service and inserted into the editor behind
        // the translator; emoji-search appended the plain label.
        fun longPressChar(): String {
            val more = key.moreKeys(shiftState)
            return when {
                more.isNotEmpty() -> more.first()
                !key.flickUp(shiftState).isNullOrEmpty() -> key.flickUp(shiftState)!!
                else -> key.textToCommit(shiftState)
            }
        }
        when {
            isEmojiSearchOpen && key.type == KeyType.DELETE ->
                emojiSearchQuery = emojiSearchQuery.dropLast(1)
            isTranslateOpen && key.type == KeyType.DELETE -> deleteTranslateSourceChar()
            isGrammarOpen && key.type == KeyType.DELETE -> grammarDeleteKey()
            isGrammarOpen && key.type == KeyType.CHARACTER -> {
                val text = longPressChar()
                if (!text.startsWith("ACTION_") && !text.startsWith("action:") &&
                    !isStaleCrossScriptKey(layout.id, text) &&
                    !isPasswordField && !isIncognitoMode
                ) grammarAppendKey(text)
            }
            isEmojiSearchOpen && key.type == KeyType.CHARACTER -> {
                val text = longPressChar()
                if (!text.startsWith("ACTION_") && !text.startsWith("action:") &&
                    !isStaleCrossScriptKey(layout.id, text)
                ) emojiSearchQuery += text
            }
            isTranslateOpen && key.type == KeyType.CHARACTER -> {
                val text = longPressChar()
                if (!text.startsWith("ACTION_") && !text.startsWith("action:") &&
                    !isStaleCrossScriptKey(layout.id, text)
                ) insertTranslateSource(text)
            }
            isTranslateOpen || isEmojiSearchOpen || isGrammarOpen -> Unit // never editor
            else -> onKeyLongPress(key)
        }
    }
    val handleDeleteSwipeMoveUnified: (Float) -> Unit = { deltaX ->
        if (!isTranslateOpen && !isEmojiSearchOpen && !isGrammarOpen) {
            onDeleteSwipeMove(deltaX)
        }
    }
    val handleDeleteSwipeEndUnified: () -> Unit = {
        when {
            isEmojiSearchOpen -> deleteEmojiSearchWord()
            isTranslateOpen -> deleteTranslateSourceWord()
            isGrammarOpen -> grammarEdit(
                com.codepotro.borno.feature.ime.ui.GrammarSession.deleteWord()
            )
            else -> onDeleteSwipeEnd()
        }
    }
    val handleDeleteSwipeCancelUnified: () -> Unit = {
        if (!isTranslateOpen && !isEmojiSearchOpen && !isGrammarOpen) {
            onDeleteSwipeCancel()
        }
    }
    val handleFastDeleteUnified: () -> Unit = {
        when {
            isTranslateOpen -> {
                translateRawInput = ""; translateCursorRaw = 0; refreshTranslateInput()
            }
            isEmojiSearchOpen -> emojiSearchQuery = ""
            isGrammarOpen -> grammarEdit("")
            else -> onFastDelete()
        }
    }

    val hoveredDrawerAction: ToolbarAction? = if (currentFingerInRoot != null) {
        val finger = currentFingerInRoot!!
        val activeDrag = activeDraggingFromToolbar ?: activeDraggingFromDrawer
        if (activeDrag != null) {
            val validDrawerBounds = drawerItemBounds.filterKeys { it in drawerTools && it != activeDrag }
            validDrawerBounds.entries.firstOrNull { (_, rect) ->
                rect.inflate(14f).contains(finger)
            }?.key
        } else null
    } else null

    val isOverDrawerBlankSpace: Boolean = if (activeDraggingFromToolbar != null && currentFingerInRoot != null && hoveredDrawerAction == null) {
        drawerContainerBounds?.contains(currentFingerInRoot!!) ?: false
    } else false

    var showNumberRow by remember(defaultShowNumberRow) { mutableStateOf(defaultShowNumberRow) }
    var showEmojiRow by remember(defaultShowEmojiRow) { mutableStateOf(defaultShowEmojiRow) }
    var showSecondaryKeys by remember(defaultShowSecondaryKeys) { mutableStateOf(defaultShowSecondaryKeys) }
    var showKeyPopups by remember(defaultShowKeyPopups) { mutableStateOf(defaultShowKeyPopups) }
    // Keyed by alpha layout too: two layouts with the same default
    // must not share a toggled value across a switch.
    var traditionalMode by remember(alphaLayoutId, defaultTraditionalMode) {
        mutableStateOf(defaultTraditionalMode)
    }

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val screenHeightDp = configuration.screenHeightDp.dp
    val popupHeadroomDp = if (!enablePopupHeadroom || isFloating) 0.dp else if (isLandscape) 28.dp else 56.dp

    val activeInitialFloatingWidth = if (isLandscape) floatingWidthLandscapeDp.dp else floatingWidthPortraitDp.dp
    val activeInitialFloatingHeightScale = if (isLandscape) floatingHeightScaleLandscape else floatingHeightScalePortrait
    val activeInitialFloatingRatioX = if (isLandscape) floatingOffsetRatioXLandscape else floatingOffsetRatioXPortrait
    val activeInitialFloatingRatioY = if (isLandscape) floatingOffsetRatioYLandscape else floatingOffsetRatioYPortrait

    var currentFloatingWidth by remember(isLandscape, activeInitialFloatingWidth) {
        mutableStateOf(activeInitialFloatingWidth)
    }
    var currentFloatingHeightScale by remember(isLandscape, activeInitialFloatingHeightScale) {
        mutableFloatStateOf(activeInitialFloatingHeightScale)
    }
    var currentFloatingRatioX by remember(isLandscape, activeInitialFloatingRatioX) {
        mutableFloatStateOf(activeInitialFloatingRatioX)
    }
    var currentFloatingRatioY by remember(isLandscape, activeInitialFloatingRatioY) {
        mutableFloatStateOf(activeInitialFloatingRatioY)
    }

    var isDraggingFloating by remember { mutableStateOf(false) }
    var floatingDragOffset by remember { mutableStateOf(Offset.Zero) }
    var landingHintBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    var floatingKeyboardBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    var isOverLandingZone by remember { mutableStateOf(false) }

    // When in sliding symbol mode from ?123, seamlessly switch display to Symbols layout
    val displayLayout = if (isSlidingSymbolMode) PredefinedLayouts.resolveSymbolsLayout(layout) else layout

    val isDisplayBornoEasy = PredefinedLayouts.isBornoEasy(displayLayout.id)
    val isPrimaryBornoEasy = PredefinedLayouts.isBornoEasy(primaryAlphaLayout.id)
    val isBornoEasyLayout = isDisplayBornoEasy || isPrimaryBornoEasy
    val isNumberLayout = PredefinedLayouts.isNumberLayout(displayLayout.id)

    // Baseline row heights for portrait
    val baseStandardPortraitRowHeight = if (showNumberRow) 54.dp else 61.dp
    val baseBornoEasyPortraitRowHeight = if (showNumberRow) 43.dp else 48.dp
    val basePortraitRowHeight = when {
        isDisplayBornoEasy -> baseBornoEasyPortraitRowHeight
        showNumberRow -> 54.dp
        else -> 61.dp
    }

    // Baseline row heights for landscape
    val baseLandscapeBottomRowHeight = remember(screenHeightDp, showNumberRow) {
        val totalStandardLandscapeRows = if (showNumberRow) 5f else 4f
        ((screenHeightDp * 0.60f - 38.dp - 4.dp).coerceAtLeast(110.dp) / totalStandardLandscapeRows)
    }
    val baseLandscapeBornoEasyRowHeight = remember(screenHeightDp, showNumberRow) {
        val totalBornoEasyLandscapeRows = if (showNumberRow) 7f else 6f
        ((screenHeightDp * 0.62f - 38.dp - 4.dp).coerceAtLeast(110.dp) / totalBornoEasyLandscapeRows)
    }
    val baseLandscapeRowHeight = if (isDisplayBornoEasy) baseLandscapeBornoEasyRowHeight else baseLandscapeBottomRowHeight

    val activeBaseRowHeight = if (isLandscape) baseLandscapeRowHeight else basePortraitRowHeight
    val activeHeightScale = if (isFloating) {
        currentFloatingHeightScale
    } else if (isLandscape) {
        heightScaleLandscape
    } else {
        heightScalePortrait
    }
    val activeTargetRowHeight = if (initialRowHeight != null && !isLandscape && !isFloating) {
        initialRowHeight
    } else {
        activeBaseRowHeight * activeHeightScale * rowHeightScale.coerceIn(0.7f, 1.2f)
    }

    val activeChinPadding = if (isLandscape) chinPaddingLandscapeDp.dp else chinPaddingPortraitDp.dp
    val activeHorizontalMargin = if (isLandscape) horizontalMarginLandscapeDp.dp else horizontalMarginPortraitDp.dp

    var keyRowHeight by remember(isLandscape, isFloating, activeTargetRowHeight) { mutableStateOf(activeTargetRowHeight) }
    val scaleFactor = (keyRowHeight.value / (if (activeBaseRowHeight.value > 0f) activeBaseRowHeight.value else 61f)).coerceIn(0.4f, 1.6f)
    val toolbarHeight = if (isLandscape) (38 * scaleFactor).coerceIn(32f, 44f).dp else (44 * scaleFactor).dp

    // Unified bottom row height across ALL layouts using scaleFactor
    val bottomRowHeight = (if (isLandscape) baseLandscapeBottomRowHeight else baseStandardPortraitRowHeight) * scaleFactor
    val standardRowHeight = (if (isLandscape) baseLandscapeBottomRowHeight else baseStandardPortraitRowHeight) * scaleFactor
    val bornoEasyRowHeight = (if (isLandscape) baseLandscapeBornoEasyRowHeight else baseBornoEasyPortraitRowHeight) * scaleFactor

    // Target keyboard height to match primary layout height
    val targetKeyboardHeight = remember(
        isPrimaryBornoEasy,
        showNumberRow,
        standardRowHeight,
        bornoEasyRowHeight,
        bottomRowHeight,
        scaleFactor
    ) {
        val topNumberHeight = if (showNumberRow) (50 * scaleFactor).dp else 0.dp
        if (isPrimaryBornoEasy) {
            topNumberHeight + (bornoEasyRowHeight * 5) + bottomRowHeight
        } else {
            topNumberHeight + (standardRowHeight * 3) + bottomRowHeight
        }
    }

    val numberUpperRowHeight = remember(targetKeyboardHeight, bottomRowHeight) {
        ((targetKeyboardHeight - bottomRowHeight) / 3).coerceAtLeast(40.dp)
    }

    var chinPadding by remember(isLandscape, activeChinPadding) {
        mutableStateOf(activeChinPadding)
    }
    var horizontalMargin by remember(isLandscape, activeHorizontalMargin) {
        mutableStateOf(activeHorizontalMargin)
    }

    // Snapshot state for Resizer Cancel button
    var savedRowHeight by remember { mutableStateOf(keyRowHeight) }
    var savedChinPadding by remember { mutableStateOf(chinPadding) }
    var savedHorizontalMargin by remember { mutableStateOf(horizontalMargin) }

    var dragRowHeight by remember(isLandscape, keyRowHeight) { mutableStateOf(keyRowHeight) }
    var dragChinPadding by remember(isLandscape, chinPadding) { mutableStateOf(chinPadding) }
    var dragHorizontalMargin by remember(isLandscape, horizontalMargin) { mutableStateOf(horizontalMargin) }

    val hoveredToolbarAction: ToolbarAction? = if (activeDraggingFromDrawer != null && currentFingerInRoot != null) {
        val finger = currentFingerInRoot!!
        val toolbarHeightPx = with(density) { toolbarHeight.toPx() }
        if (finger.y <= toolbarHeightPx * 2.2f && pinnedTools.isNotEmpty()) {
            val validToolbarBounds = toolbarItemBounds.filterKeys { it in pinnedTools && it != activeDraggingFromDrawer }
            validToolbarBounds.entries.firstOrNull { (_, rect) ->
                rect.inflate(14f).contains(finger)
            }?.key
        } else null
    } else null
    val context = LocalContext.current
    // Gboard-style single Undo OR Redo pill in the toolbar row: shown
    // for 1 second after a batch delete / paste / cut / undo / redo,
    // then the toolbar/suggestions return. Typing dismisses it at once
    // (service clears the pill on a fresh edit).
    var undoPillVisible by remember(undoPillUntilMs, undoPillAction) {
        mutableStateOf(undoPillAction != null && undoPillUntilMs > android.os.SystemClock.uptimeMillis())
    }
    LaunchedEffect(undoPillUntilMs, undoPillAction) {
        val remaining = undoPillUntilMs - android.os.SystemClock.uptimeMillis()
        if (undoPillAction != null && remaining > 0) {
            undoPillVisible = true
            delay(remaining)
        }
        undoPillVisible = false
    }
    val showHistoryPill = undoPillVisible && when (undoPillAction) {
        "UNDO" -> historyCanUndo
        "REDO" -> historyCanRedo
        else -> false
    }
    val quickPasteClip = clipboardManager?.quickPasteClip

    val quickPasteVisible = clipboardManager?.inputViewVisible == true
    val quickPasteEpoch = clipboardManager?.quickPasteShowEpoch ?: 0
    LaunchedEffect(quickPasteClip, copyPreviewDurationSec, quickPasteVisible, quickPasteEpoch) {
        // Timer runs only while the keyboard is up; hiding pauses it
        // (effect cancels) and the next show restarts the full
        // duration, so a copy made before opening the keyboard still
        // gets its pill.
        if (quickPasteClip != null && quickPasteVisible) {
            delay(copyPreviewDurationSec.coerceIn(2, 60) * 1000L)
            clipboardManager?.clearQuickPaste()
        }
    }

    LaunchedEffect(isClipboardOpen) {
        if (isClipboardOpen) {
            clipboardManager?.syncFromSystemClipboard(context)
        }
    }

    // Obey navigation bar insets across all Android versions
    val composeNavBottom = if (applySystemInsets) {
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    } else {
        0.dp
    }
    val effectiveNavBarBottom = if (applySystemInsets) maxOf(navBarBottomInset, composeNavBottom) else 0.dp
    val totalBottomPadding = if (isFloating) 2.dp else keyboardBottomPadding(effectiveNavBarBottom, chinPadding)

    LaunchedEffect(isFloating, floatingKeyboardBoundsInRoot, isDraggingFloating, landingHintBoundsInRoot) {
        if (isFloating) {
            val kb = floatingKeyboardBoundsInRoot
            if (kb != null && !kb.isEmpty) {
                val headroomPx = with(density) { 48.dp.toPx() }
                val resizerMarginPx = with(density) { 24.dp.toPx() }
                val region = android.graphics.Region(
                    (kb.left - resizerMarginPx).roundToInt().coerceAtLeast(0),
                    (kb.top - maxOf(headroomPx, resizerMarginPx)).roundToInt().coerceAtLeast(0),
                    (kb.right + resizerMarginPx).roundToInt(),
                    (kb.bottom + resizerMarginPx).roundToInt()
                )
                if (isDraggingFloating) {
                    landingHintBoundsInRoot?.let { dock ->
                        if (!dock.isEmpty) {
                            region.op(
                                dock.left.roundToInt(),
                                dock.top.roundToInt(),
                                dock.right.roundToInt(),
                                dock.bottom.roundToInt(),
                                android.graphics.Region.Op.UNION
                            )
                        }
                    }
                }
                onFloatingTouchableRegionChanged?.invoke(region)
            } else {
                onFloatingTouchableRegionChanged?.invoke(null)
            }
        } else {
            onFloatingTouchableRegionChanged?.invoke(null)
        }
    }

    // Reset toolbar options & expanded suggestions visibility when suggestions clear
    LaunchedEffect(suggestions.isEmpty()) {
        if (suggestions.isEmpty()) {
            isToolbarOptionsVisible = false
            isSuggestionsExpanded = false
        }
    }


    val layoutSupportsShift = remember(displayLayout) { displayLayout.hasShiftKey() }
    val effectiveShiftState = if (!layoutSupportsShift) {
        ShiftState.UNSHIFTED
    } else if (isSlidingShiftMode) {
        ShiftState.ONE_SHOT
    } else {
        shiftState
    }
    val isShiftActive = effectiveShiftState != ShiftState.UNSHIFTED
    val isSymbolLayout = displayLayout.isSymbolsLayout()
    val isMoreSymbolsLayout = displayLayout.isMoreSymbolsLayout()
    val baseAlphaLayout = if (isSymbolLayout) (if (isSlidingSymbolMode) layout else primaryAlphaLayout) else displayLayout

    val keyboardRows: List<KeyRow> = remember(displayLayout, baseAlphaLayout, showNumberRow, extraRowOverrides, isShiftActive, isBornoEasyKarMode, bornoEasyTypedCluster, showGlobeKey) {
        val numberRow: List<KeyRow> = if (showNumberRow && !isNumberLayout && !isMoreSymbolsLayout) {
            val baseRow = displayLayout.numberRow
                ?: (if (isSymbolLayout) baseAlphaLayout.numberRow else null)
                ?: PredefinedLayouts.createNumberRow(if (isSymbolLayout) baseAlphaLayout.language else displayLayout.language)
            listOf(baseRow)
        } else {
            emptyList()
        }
        val extraRowsToRender: List<KeyRow> = if (isSymbolLayout) {
            displayLayout.resolveExtraRowsForSymbols(baseAlphaLayout, extraRowOverrides)
        } else {
            displayLayout.extraRows.filter { extraRow ->
                val primaryId = displayLayout.id.removeSuffix("_symbols").removeSuffix("_symbols_more").removeSuffix("_1").removeSuffix("_2")
                extraRowOverrides["${displayLayout.id}_${extraRow.id}"]
                    ?: extraRowOverrides["${primaryId}_${extraRow.id}"]
                    ?: extraRowOverrides[extraRow.id]
                    ?: extraRow.defaultEnabled
            }.map { KeyRow(it.keys) }
        }
        val coreRowsToRender: List<KeyRow> = if (isSymbolLayout) {
            displayLayout.resolveCoreRowsForSymbols(showNumberRow)
        } else if (PredefinedLayouts.isBornoEasy(displayLayout.id)) {
            val firstRow = PredefinedLayouts.getBornoEasyFirstRow(isBornoEasyKarMode, bornoEasyTypedCluster)
            listOf(firstRow) + displayLayout.rows.drop(1)
        } else {
            displayLayout.rows
        }
        val allRows = numberRow + extraRowsToRender + coreRowsToRender
        if (!showGlobeKey) {
            allRows.map { row ->
                if (row.keys.any { it.type == KeyType.SWITCH_LANGUAGE }) {
                    val removedWeight = row.keys.filter { it.type == KeyType.SWITCH_LANGUAGE }.sumOf { it.widthWeight.toDouble() }.toFloat()
                    val hasSpace = row.keys.any { it.type == KeyType.SPACE }
                    row.copy(
                        keys = row.keys.filter { it.type != KeyType.SWITCH_LANGUAGE }.map { key ->
                            if (hasSpace && key.type == KeyType.SPACE) {
                                key.copy(widthWeight = key.widthWeight + removedWeight)
                            } else {
                                key
                            }
                        }
                    )
                } else {
                    row
                }
            }
        } else {
            allRows
        }
    }

    val isQwertyBasedLayout = displayLayout.isQwertyBased()
    val isEffectiveGestureTypingEnabled = gestureTypingEnabled && isQwertyBasedLayout

    val extractCentroids: (LayoutCoordinates) -> Pair<List<KeyCentroid>, Float> = { rCoords ->
        val centroids = mutableListOf<KeyCentroid>()
        var totalWidth = 0f
        var count = 0
        for (r in keyboardRows.indices) {
            val row = keyboardRows[r]
            for (c in row.keys.indices) {
                val k = row.keys[c]
                val coords = cellCoordinatesMap.get((r shl 16) or (c and 0xFFFF))
                if (k.type == KeyType.CHARACTER && coords != null && coords.isAttached) {
                    val topLeft = rCoords.localPositionOf(coords, Offset.Zero)
                    val width = coords.size.width.toFloat()
                    val height = coords.size.height.toFloat()
                    val cx = topLeft.x + width / 2f
                    val cy = topLeft.y + height / 2f
                    val ch = if (k.label.isNotEmpty()) k.label.lowercase() else ""
                    if (ch.isNotEmpty()) {
                        centroids.add(KeyCentroid(ch, cx, cy))
                        totalWidth += width
                        count++
                    }
                }
            }
        }
        val keyWidthPx = if (count > 0) totalWidth / count else 60f
        Pair(centroids, keyWidthPx)
    }

    // Clear key coordinate cache whenever primary active layout changes (not during sliding symbol mode)
    LaunchedEffect(layout.id) {
        cellCoordinatesMap.clear()
        gestureTrail = emptyList()
        // Popup/sliding state captured from the old layout must not
        // commit its characters into the new layout. The dwell and
        // live-predict jobs must die too: left running, the dwell
        // job re-opened the old layout's more-keys popup after the
        // switch and live-predict resurrected its glide candidate
        // (audit 2026-12-11).
        slidingDwellJob?.cancel()
        slidingDwellJob = null
        livePredictJob?.cancel()
        livePredictJob = null
        fadingTrailJob?.cancel()
        fadingTrailJob = null
        fadingTrail = emptyList()
        liveGestureCandidate = null
        cachedCentroids = emptyList()
        moreKeysState = null
        quickDragState = null
        slidingHoveredKey = null
        slidingHoveredBounds = null
        slidingInitiatorKey = null
        isSlidingSymbolMode = false
        isSlidingShiftMode = false
    }

    LaunchedEffect(isSlidingSymbolMode, isSlidingShiftMode) {
        gestureTrail = emptyList()
        cellCoordinatesMap.clear()
        if (!isSlidingSymbolMode && !isSlidingShiftMode) {
            slidingDwellJob?.cancel()
            slidingDwellJob = null
            slidingHoveredKey = null
            slidingHoveredBounds = null
        }
    }

    LaunchedEffect(inputSessionId) {
        if (inputSessionId > 0) {
            isSlidingSymbolMode = false
            isSlidingShiftMode = false
            slidingInitiatorKey = null
            quickDragState = null
            isToolsDrawerOpen = false
            isToolbarOptionsVisible = false
            // Keyboard hidden/finished: default translator must not come
            // back (fresh normal keyboard). With "Keep Translator Open"
            // on, translator + its text return as they were.
            if (isPasswordField || isIncognitoMode || isSensitiveEditor) {
                // New editor is sensitive: translator must not stay
                // open over it or re-send composing text into it.
                // Close WITHOUT committing; source state is kept so
                // reopening in a normal field restores it.
                if (isTranslateOpen) {
                    onTranslateCancel()
                    isTranslateOpen = false
                }
            } else if (!translatorKeepOpen) {
                isTranslateOpen = false
                translateInput = ""
                translateRawInput = ""
                translateCursorRaw = 0
                translateCursorDisplay = 0
            } else if (isTranslateOpen) {
                refreshTranslateInput()
            }
            isEmojiOpen = false
            isEmojiSearchOpen = false
            emojiSearchQuery = ""
            isTextEditOpen = false
            // Keyboard off/on: Grammar panel returns to keys like
            // other panels (user 2026-12-12); its text/result stay
            // in the panel's 3-minute memory, not on screen.
            isGrammarOpen = false
            grammarKeysOpen = false
            isClipboardOpen = false
            isResizerOpen = false
            isSuggestionsExpanded = false
            isLanguagePickerOpen = false
            longPressedCandidateTarget = null
            moreKeysState = null
            livePredictJob?.cancel()
            livePredictJob = null
            fadingTrailJob?.cancel()
            fadingTrailJob = null
            gestureTrail = emptyList()
            fadingTrail = emptyList()
            liveGestureCandidate = null
            clipboardManager?.syncFromSystemClipboard(context)
        }
    }

    LaunchedEffect(suggestionBarMode) {
        if (suggestionBarMode == KiebordPreferences.SUGGESTION_BAR_MODE_SCROLLABLE) {
            isSuggestionsExpanded = false
        }
    }

    val isKeysInteractive = isInteractive && !isResizerOpen
    val hasTopNumberRow = showNumberRow && !isNumberLayout && !isMoreSymbolsLayout
    val keyboardContentHeight = remember(
        isNumberLayout,
        targetKeyboardHeight,
        keyboardRows,
        bottomRowHeight,
        bornoEasyRowHeight,
        standardRowHeight,
        scaleFactor,
        hasTopNumberRow,
        isDisplayBornoEasy,
        isMoreSymbolsLayout,
        showNumberRow
    ) {
        if (isNumberLayout) {
            targetKeyboardHeight
        } else {
            var total = 0.dp
            keyboardRows.forEachIndexed { index, _ ->
                val isBottom = index == keyboardRows.lastIndex
                val isTopNumber = hasTopNumberRow && index == 0
                val isMoreSymbolsTopRow = isMoreSymbolsLayout && showNumberRow && index == 0
                total += when {
                    isBottom -> bottomRowHeight
                    isTopNumber || isMoreSymbolsTopRow -> (50 * scaleFactor).dp
                    isDisplayBornoEasy -> bornoEasyRowHeight
                    else -> standardRowHeight
                }
            }
            total
        }
    }

    val emojiRowHeight = if (isLandscape) (37 * scaleFactor).coerceIn(30f, 44f).dp else (43 * scaleFactor).coerceIn(36f, 50f).dp
    val isEmojiRowVisible = isEmojiRowVisible(
        showEmojiRow, isTranslateOpen, isEmojiSearchOpen, isToolsDrawerOpen,
        isSuggestionsExpanded, isTextEditOpen, isClipboardOpen, isEmojiOpen
    )
    val effectiveEmojiRowHeight = if (isEmojiRowVisible) emojiRowHeight else 0.dp

    fun calculateTotalKeyboardHeight(rowHeightDp: Dp): Dp {
        val s = (rowHeightDp.value / (if (activeBaseRowHeight.value > 0f) activeBaseRowHeight.value else 61f)).coerceIn(0.4f, 1.6f)
        val tbHeight = if (isLandscape) (38 * s).coerceIn(32f, 44f).dp else (44 * s).dp
        val eRowHeight = if (isEmojiRowVisible) (if (isLandscape) (37 * s).coerceIn(30f, 44f).dp else (43 * s).dp) else 0.dp
        val bRow = (if (isLandscape) baseLandscapeBottomRowHeight else baseStandardPortraitRowHeight) * s
        val content = if (isNumberLayout) {
            val topNum = if (showNumberRow) (50 * s).dp else 0.dp
            val stdRow = (if (isLandscape) baseLandscapeBottomRowHeight else baseStandardPortraitRowHeight) * s
            val bEasyRow = (if (isLandscape) baseLandscapeBornoEasyRowHeight else baseBornoEasyPortraitRowHeight) * s
            if (isPrimaryBornoEasy) {
                topNum + (bEasyRow * 5) + bRow
            } else {
                topNum + (stdRow * 3) + bRow
            }
        } else {
            var total = 0.dp
            val stdRow = (if (isLandscape) baseLandscapeBottomRowHeight else baseStandardPortraitRowHeight) * s
            val bEasyRow = (if (isLandscape) baseLandscapeBornoEasyRowHeight else baseBornoEasyPortraitRowHeight) * s
            keyboardRows.forEachIndexed { index, _ ->
                val isBottom = index == keyboardRows.lastIndex
                val isTopNumber = hasTopNumberRow && index == 0
                val isMoreSymbolsTopRow = isMoreSymbolsLayout && showNumberRow && index == 0
                total += when {
                    isBottom -> bRow
                    isTopNumber || isMoreSymbolsTopRow -> (50 * s).dp
                    isDisplayBornoEasy -> bEasyRow
                    else -> stdRow
                }
            }
            total
        }
        return tbHeight + content + eRowHeight
    }

    val committedKeyboardHeight = toolbarHeight + keyboardContentHeight + effectiveEmojiRowHeight
    // Grammar ABC behaviour (user 2026-12-12): panel-only first
    // (panel takes the whole keyboard height, like other panels);
    // after ABC tap the compact panel (2-line boxes, no A
    // logo, Check at right side, no bottom row) above keys at 200dp and
    // the keyboard grows taller, keys below editing panel text.
    // Effective layout holds through the exit slide (see
    // grammarShown above): same panel animation as the other
    // panels, exit finishes before keyboard heights swap back.
    val grammarComposed = isGrammarOpen || grammarShown
    val grammarEffectiveKeysOpen =
        if (isGrammarOpen) grammarKeysOpen else grammarLastKeysOpen
    val isGrammarPanelOnly = grammarPanelOnly(grammarComposed, grammarEffectiveKeysOpen)
    val grammarPanelHeight = if (isGrammarPanelOnly) committedKeyboardHeight else 163.dp
    val committedTotalHeight = popupHeadroomDp + totalBottomPadding + when {
        isGrammarPanelOnly -> grammarPanelHeight
        grammarComposed -> committedKeyboardHeight + grammarPanelHeight
        else -> committedKeyboardHeight
    }
    val dragKeyboardHeight = calculateTotalKeyboardHeight(dragRowHeight)
    val dragBottomPadding = keyboardBottomPadding(effectiveNavBarBottom, dragChinPadding)
    val dragTotalHeight = popupHeadroomDp + dragKeyboardHeight + dragBottomPadding

    // Stable envelope height for the resizer window to eliminate GPU buffer recreation & relayout flicker on lower Android versions
    val resizerEnvelopeHeight = remember(isLandscape, activeBaseRowHeight, effectiveNavBarBottom) {
        val maxAllowedRowHeight = (activeBaseRowHeight * 1.45f).coerceAtMost(90.dp)
        val maxKbHeight = calculateTotalKeyboardHeight(maxAllowedRowHeight)
        val maxBottom = (effectiveNavBarBottom + 64.dp).coerceAtLeast(0.dp)
        popupHeadroomDp + maxKbHeight + maxBottom
    }
    val activeRootHeight = if (isResizerOpen) maxOf(committedTotalHeight, resizerEnvelopeHeight) else committedTotalHeight

    val handleToolbarAction: (ToolbarAction) -> Unit = { action ->
        when (action) {
            ToolbarAction.TEXT_EDIT -> {
                closeOtherSurfaces(KeyboardSurface.TEXT_EDIT)
                isTextEditOpen = true
            }
            ToolbarAction.EMOJI -> {
                if (isEmojiOpen) {
                    isEmojiOpen = false
                } else {
                    closeOtherSurfaces(KeyboardSurface.EMOJI)
                    isEmojiOpen = true
                }
            }
            ToolbarAction.RESIZER -> {
                if (isFloating) {
                    performHaptic(HapticFeedbackType.LongPress)
                } else {
                    if (!isResizerOpen) {
                        savedRowHeight = keyRowHeight
                        savedChinPadding = chinPadding
                        savedHorizontalMargin = horizontalMargin
                        dragRowHeight = keyRowHeight
                        dragChinPadding = chinPadding
                        dragHorizontalMargin = horizontalMargin
                        closeOtherSurfaces(KeyboardSurface.RESIZER)
                    }
                    isResizerOpen = !isResizerOpen
                }
            }
            ToolbarAction.NUMBER_ROW_TOGGLE -> {
                showNumberRow = !showNumberRow
                onNumberRowToggle?.invoke(showNumberRow)
            }
            ToolbarAction.SECONDARY_KEYS_TOGGLE -> {
                showSecondaryKeys = !showSecondaryKeys
                onSecondaryKeysToggle?.invoke(showSecondaryKeys)
            }
            ToolbarAction.KEY_POPUP_TOGGLE -> {
                showKeyPopups = !showKeyPopups
                onKeyPopupsToggle?.invoke(showKeyPopups)
            }
            ToolbarAction.THEME_TOGGLE -> {
                isToolsDrawerOpen = false
                isToolbarOptionsVisible = false
                isEmojiOpen = false
                closeEmojiSearchSurface()
                isTextEditOpen = false
                isClipboardOpen = false
                isResizerOpen = false
                isSuggestionsExpanded = false
                isLanguagePickerOpen = false
                onOpenThemeSettings()
            }
            ToolbarAction.TRANSLATE -> {
                if (isTranslateOpen) {
                    // Closing via toolbar: COMMIT the translated text in
                    // the send box (user bug: it vanished on close).
                    closeTranslatorSurface()
                    isToolsDrawerOpen = false
                    isToolbarOptionsVisible = false
                    isSuggestionsExpanded = false
                } else {
                    closeOtherSurfaces(KeyboardSurface.TRANSLATOR)
                    isTranslateOpen = true
                }
            }
            ToolbarAction.GRAMMAR -> {
                if (isGrammarOpen) {
                    isGrammarOpen = false
                    grammarKeysOpen = false
                } else {
                    // Explicit Grammar tap only: capture the text
                    // before cursor for the panel. Nothing is sent
                    // anywhere until Check is tapped in the panel;
                    // general typing is never auto-sent to cloud.
                    grammarSourceText = if (isPasswordField || isIncognitoMode || isSensitiveEditor) "" else onRequestTypedText()
                    closeOtherSurfaces(KeyboardSurface.GRAMMAR)
                    grammarKeysOpen = false
                    isGrammarOpen = true
                }
            }
            ToolbarAction.CLIPBOARD -> {
                if (isClipboardOpen) {
                    isClipboardOpen = false
                } else {
                    // closeOtherSurfaces commits + clears the translator
                    // like toolbar close; keeping the source made
                    // reopening re-show (and re-commit) the same
                    // translation beside the committed text.
                    closeOtherSurfaces(KeyboardSurface.CLIPBOARD)
                    isClipboardOpen = true
                }
                if (isClipboardOpen) {
                    clipboardManager?.syncFromSystemClipboard(context)
                    // Password/incognito: service clear() dropped panel
                    // screenshots, but opening the panel here reloaded them.
                    recentScreenshotManager?.refreshClipboard(
                        showRecentScreenshot && !isPasswordField && !isIncognitoMode,
                        clipboardScreenshotCount)
                }
            }
            ToolbarAction.FLOATING -> {
                isToolsDrawerOpen = false
                isToolbarOptionsVisible = false
                isEmojiOpen = false
                closeEmojiSearchSurface()
                isTextEditOpen = false
                isClipboardOpen = false
                isResizerOpen = false
                isSuggestionsExpanded = false
                isLanguagePickerOpen = false
                val nextFloating = !isFloating
                isFloating = nextFloating
                if (nextFloating) {
                    oneHandedSide = "OFF"
                    onOneHandedModeChange?.invoke("OFF")
                }
                onFloatingModeChange?.invoke(nextFloating)
            }
            ToolbarAction.ONE_HANDED -> {
                if (isFloating) {
                    performHaptic(HapticFeedbackType.LongPress)
                } else {
                    oneHandedSide = when (oneHandedSide) {
                        "OFF" -> "RIGHT"
                        "RIGHT" -> "LEFT"
                        else -> "OFF"
                    }
                    onOneHandedModeChange?.invoke(oneHandedSide)
                }
            }
            ToolbarAction.SETTINGS -> {
                isToolsDrawerOpen = false
                isToolbarOptionsVisible = false
                isEmojiOpen = false
                closeEmojiSearchSurface()
                isTextEditOpen = false
                isClipboardOpen = false
                isResizerOpen = false
                isSuggestionsExpanded = false
                isLanguagePickerOpen = false
                try {
                    val activityClass = runCatching {
                        Class.forName("${context.packageName}.MainActivity")
                    }.getOrNull() ?: Class.forName("com.codepotro.borno.kiebord.MainActivity")
                    val intent = android.content.Intent(context, activityClass).apply {
                        flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                            android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP
                        putExtra("navigate_to", "main")
                    }
                    context.startActivity(intent)
                } catch (_: Exception) {}
            }
            ToolbarAction.TRADITIONAL_MODE -> {
                traditionalMode = !traditionalMode
                onTraditionalModeToggle?.invoke(traditionalMode)
            }
            ToolbarAction.UNDO -> {
                onTextAction(TextAction.UNDO, false)
            }
            ToolbarAction.REDO -> {
                onTextAction(TextAction.REDO, false)
            }
            ToolbarAction.NUMBER_PAD -> {
                isToolsDrawerOpen = false
                isEmojiOpen = false
                closeEmojiSearchSurface()
                isTextEditOpen = false
                isClipboardOpen = false
                isResizerOpen = false
                isSuggestionsExpanded = false
                onToggleNumberPad()
            }
            ToolbarAction.EMOJI_ROW_TOGGLE -> {
                showEmojiRow = !showEmojiRow
                onEmojiRowToggle?.invoke(showEmojiRow)
            }
            ToolbarAction.SHARE_BORNO -> Unit
        }
    }

    val isActionActive: (ToolbarAction) -> Boolean = { action ->
        when (action) {
            ToolbarAction.NUMBER_ROW_TOGGLE -> showNumberRow
            ToolbarAction.EMOJI_ROW_TOGGLE -> showEmojiRow
            ToolbarAction.SECONDARY_KEYS_TOGGLE -> showSecondaryKeys
            ToolbarAction.KEY_POPUP_TOGGLE -> showKeyPopups
            ToolbarAction.TRADITIONAL_MODE -> traditionalMode
            ToolbarAction.FLOATING -> isFloating
            ToolbarAction.ONE_HANDED -> !isFloating && oneHandedSide != "OFF"
            ToolbarAction.EMOJI -> isEmojiOpen
            ToolbarAction.RESIZER -> !isFloating && isResizerOpen
            ToolbarAction.CLIPBOARD -> isClipboardOpen
            ToolbarAction.GRAMMAR -> isGrammarOpen
            ToolbarAction.TRANSLATE -> isTranslateOpen
            ToolbarAction.TEXT_EDIT -> isTextEditOpen
            ToolbarAction.NUMBER_PAD -> isNumberPadActive
            else -> false
        }
    }

    val isToolEnabled: (ToolbarAction) -> Boolean = { action ->
        when {
            // Gboard-style: Undo/Redo grey out when history is empty.
            action == ToolbarAction.UNDO -> historyCanUndo
            action == ToolbarAction.REDO -> historyCanRedo
            isFloating -> action != ToolbarAction.RESIZER && action != ToolbarAction.ONE_HANDED
            else -> true
        }
    }

    val oneHandedStart = if (!isFloating && oneHandedSide == "RIGHT") oneHandedSideWidth.dp else 0.dp
    val oneHandedEnd = if (!isFloating && oneHandedSide == "LEFT") oneHandedSideWidth.dp else 0.dp

    val keyboardStartInset = if (isFloating) 8.dp else (6.dp + horizontalMargin + oneHandedStart)
    val keyboardEndInset = if (isFloating) 8.dp else (6.dp + horizontalMargin + oneHandedEnd)

    val floatingWidthPx = with(density) { currentFloatingWidth.toPx() }
    val rootHeightPx = rootCoordinates?.size?.height?.toFloat() ?: with(density) { screenHeightDp.toPx() }
    val keyboardSurfaceHeightPx = with(density) { (toolbarHeight + keyboardContentHeight + totalBottomPadding + 26.dp).toPx() }

    val floatingScreenMarginPx = with(density) { 16.dp.toPx() }
    val maxFloatingX = (rootWidthPx - floatingWidthPx - floatingScreenMarginPx * 2).coerceAtLeast(0f)
    val maxFloatingY = (rootHeightPx - keyboardSurfaceHeightPx - floatingScreenMarginPx * 2).coerceAtLeast(0f)

    val baseFloatingX = floatingScreenMarginPx + maxFloatingX * currentFloatingRatioX.coerceIn(0f, 1f)
    val baseFloatingY = floatingScreenMarginPx + maxFloatingY * currentFloatingRatioY.coerceIn(0f, 1f)

    val activeFloatingX = (baseFloatingX + floatingDragOffset.x).coerceIn(
        floatingScreenMarginPx,
        floatingScreenMarginPx + maxFloatingX
    )
    val activeFloatingY = (baseFloatingY + floatingDragOffset.y).coerceIn(
        floatingScreenMarginPx,
        floatingScreenMarginPx + maxFloatingY
    )

    val keyboardLeftPx = if (isFloating) {
        activeFloatingX + with(density) { keyboardStartInset.toPx() }
    } else {
        with(density) { keyboardStartInset.toPx() }
    }
    val keyboardRightPx = if (isFloating) {
        activeFloatingX + with(density) { (currentFloatingWidth - keyboardEndInset).toPx() }
    } else if (rootWidthPx > 0f) {
        (rootWidthPx - with(density) { keyboardEndInset.toPx() }).coerceAtLeast(keyboardLeftPx + 100f)
    } else {
        1080f
    }
    val effectiveKeyboardWidthPx = (keyboardRightPx - keyboardLeftPx).coerceAtLeast(100f)

    val containerBgBrush = remember(colorScheme, rootWidthPx) {
        colorScheme.themeSpec?.background?.toBrush(Size(if (rootWidthPx > 0f) rootWidthPx else 1080f, 1000f))
    }
    val bgImageSpec = colorScheme.themeSpec?.background?.image

    // More-keys overlay fade restored (v35): was always fine, removed
    // only in the v33 all-off sweep.
    val moreKeysOverlayAlpha by animateFloatAsState(
        targetValue = if (moreKeysState != null) 1f else 0f,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "moreKeysOverlayAlpha"
    )

    var translatorStatus by remember { mutableStateOf("") }
    var packRetryRequest by remember { mutableStateOf(0) }
    val KeyboardInnerContent: @Composable () -> Unit = {
        val topBarStartInset = if (isFloating) 0.dp else oneHandedStart
        val topBarEndInset = if (isFloating) 0.dp else oneHandedEnd

        // Full panels animate in/out with the same slide+fade flow as the
        // translator panel (220-240ms in, 180ms out, FastOutSlowInEasing).
        val activePanel = when {
            isTextEditOpen -> "textedit"
            isClipboardOpen -> "clipboard"
            isEmojiOpen -> "emoji"
            else -> "keyboard"
        }
        val panelLogContext = LocalContext.current
        LaunchedEffect(activePanel, isTranslateOpen, isToolsDrawerOpen) {
            com.codepotro.borno.data.DebugLog.log(panelLogContext,
                "panel=$activePanel translator=$isTranslateOpen tools=$isToolsDrawerOpen")
        }
        // Single panel at a time (v34 smooth slide): AnimatedContent kept
        // BOTH old and new panels composed during its SizeTransform, so
        // panels ghosted over the keys on device. Here exactly one of
        // keyboard / textedit / clipboard / emoji is composed. Opening a
        // panel swaps instantly and the panel rises into place; closing
        // keeps the panel composed while it sinks (panelExiting), and
        // only then does the keyboard swap back in and rise. Panels are
        // the same height as the keyboard, so no height jump, and two
        // panels are never visible at once.
        var displayedPanel by remember { mutableStateOf(activePanel) }
        var panelExiting by remember { mutableStateOf(false) }
        // Dhakka fix (2026-12-10): one motion per transition.
        // Panel close = panel sinks, keyboard appears stationary
        // (no second rise). Panel-to-panel = stationary swap
        // (no rise). Keyboard -> panel keeps the v35 rise.
        var keyboardRiseOnReturn by remember { mutableStateOf(true) }
        var panelEnterSlide by remember { mutableStateOf(true) }
        LaunchedEffect(activePanel) {
            when {
                activePanel == displayedPanel -> panelExiting = false
                activePanel == "keyboard" -> panelExiting = true
                else -> {
                    panelExiting = false
                    panelEnterSlide = displayedPanel == "keyboard"
                    displayedPanel = activePanel
                }
            }
        }
        // Tools/suggestions overlay the keys: keys stay hidden until the
        // exit slide has fully finished (shown flags flip in
        // onShownChange), otherwise transparent-on-gradient panels would
        // show the keys through them mid-exit = ghost.
        var toolsPanelShown by remember { mutableStateOf(false) }
        var suggestionsPanelShown by remember { mutableStateOf(false) }
        val suggestionsWanted =
            suggestionBarMode != KiebordPreferences.SUGGESTION_BAR_MODE_SCROLLABLE &&
                isSuggestionsExpanded && suggestions.isNotEmpty()
        run {
            val panel = displayedPanel
        // Full panel overlays the stationary keyboard and slides its
        // full height over it (enter) / off it (exit): one continuous
        // motion, keyboard revealed underneath, no blank strip and
        // no keyboard pop at the end (device video 2026-12-10).
        // Same v35 slide type/timing, only the travel distance.
        Box(modifier = Modifier.fillMaxWidth()) {
        if (panel == "textedit") {
          key(panel) {
          PanelAnimatedVisibility(
            visible = !panelExiting,
            modifier = Modifier
                .matchParentSize()
                .zIndex(5f),
            contentModifier = Modifier
                .fillMaxSize()
                .then(
                    if (containerBgBrush != null) Modifier.background(containerBgBrush)
                    else Modifier.background(colorScheme.containerBackground.copy(alpha = 1f))
                )
                .consumePanelTapsOnly(),
            slideDistance = toolbarHeight + keyboardContentHeight + 90.dp,
            contentAlignment = Alignment.BottomCenter,
            onExitFinished = { keyboardRiseOnReturn = false; displayedPanel = "keyboard"; panelExiting = false },
            enterSlide = panelEnterSlide
          ) {
            TextEditPanelView(
                onTextAction = { action, isSelecting -> onTextAction(action, isSelecting) },
                onClose = { isTextEditOpen = false },
                height = toolbarHeight + keyboardContentHeight,
                modifier = Modifier.padding(start = topBarStartInset, end = topBarEndInset)
            )
          }
          } // key(panel)
        } else if (panel == "clipboard") {
          key(panel) {
          PanelAnimatedVisibility(
            visible = !panelExiting,
            modifier = Modifier
                .matchParentSize()
                .zIndex(5f),
            contentModifier = Modifier
                .fillMaxSize()
                .then(
                    if (containerBgBrush != null) Modifier.background(containerBgBrush)
                    else Modifier.background(colorScheme.containerBackground.copy(alpha = 1f))
                )
                .consumePanelTapsOnly(),
            slideDistance = toolbarHeight + keyboardContentHeight + 90.dp,
            contentAlignment = Alignment.BottomCenter,
            onExitFinished = { keyboardRiseOnReturn = false; displayedPanel = "keyboard"; panelExiting = false },
            enterSlide = panelEnterSlide
          ) {
            ClipboardPanelView(
                clips = clipboardManager?.clips ?: emptyList(),
                onClipClick = { clip ->
                    onPasteClip(clip.text)
                    clipboardManager?.clearQuickPaste()
                },
                onTogglePin = { clip -> clipboardManager?.togglePin(clip) },
                onDeleteClip = { clip -> clipboardManager?.deleteClip(clip) },
                onClearAll = { clipboardManager?.clearAllUnpinned() },
                onOpenSettings = {
                    isClipboardOpen = false
                    onOpenClipboardSettings()
                },
                onClose = { isClipboardOpen = false },
                height = toolbarHeight + keyboardContentHeight,
                modifier = Modifier.padding(start = topBarStartInset, end = topBarEndInset),
                onSyncRequest = { clipboardManager?.syncFromSystemClipboard(context) },
                onPurgeExpired = { clipboardManager?.purgeExpiredClips() },
                screenshots = recentScreenshotManager?.clipboardScreenshots ?: emptyList(),
                onScreenshotClick = { shot -> onScreenshotItemTap(shot) }
            )
          }
          } // key(panel)
        } else if (panel == "emoji") {
          key(panel) {
          PanelAnimatedVisibility(
            visible = !panelExiting,
            modifier = Modifier
                .matchParentSize()
                .zIndex(5f),
            contentModifier = Modifier
                .fillMaxSize()
                .then(
                    if (containerBgBrush != null) Modifier.background(containerBgBrush)
                    else Modifier.background(colorScheme.containerBackground.copy(alpha = 1f))
                )
                .consumePanelTapsOnly(),
            slideDistance = toolbarHeight + keyboardContentHeight + 90.dp,
            contentAlignment = Alignment.BottomCenter,
            onExitFinished = { keyboardRiseOnReturn = false; displayedPanel = "keyboard"; panelExiting = false },
            enterSlide = panelEnterSlide
          ) {
            EmojiPanelView(
                onEmojiSelected = { emoji ->
                    val keyDef = KeyDef(label = emoji, commitText = emoji, type = KeyType.CHARACTER)
                    onKeyPress(keyDef)
                    handleKeyTapUnified(keyDef)
                    onRecordRecentEmoji?.invoke(emoji)
                },
                onDelete = {
                    val keyDef = KeyDef(type = KeyType.DELETE)
                    onKeyPress(keyDef)
                    handleKeyTapUnified(keyDef)
                },
                onSpace = {
                    val keyDef = KeyDef(label = " ", type = KeyType.SPACE)
                    onKeyPress(keyDef)
                    handleKeyTapUnified(keyDef)
                },
                onClose = {
                    performHaptic(HapticFeedbackType.TextHandleMove)
                    isEmojiOpen = false
                },
                onOpenSearch = {
                    performHaptic(HapticFeedbackType.TextHandleMove)
                    // Translator must not stay open above the search
                    // card (user screenshot 2026-12-10): one surface.
                    closeOtherSurfaces(KeyboardSurface.EMOJI_SEARCH)
                    isEmojiSearchOpen = true
                    emojiSearchQuery = ""
                },
                modifier = Modifier,
                height = toolbarHeight + keyboardContentHeight,
                showKeyBorders = showKeyBorders,
                pagerMode = emojiPagerMode,
                emojiFontPath = emojiFontPath
            )
          }
          } // key(panel)
        }
          // Pre-warm the emoji picker (1dp, invisible) while the
          // keyboard is up so its data/RecyclerView are ready before
          // the panel slides in: no blank panel + staged grid pop.
          if (panel == "keyboard") {
              androidx.compose.ui.viewinterop.AndroidView(
                  factory = { ctx -> androidx.emoji2.emojipicker.EmojiPickerView(ctx) },
                  modifier = Modifier.size(1.dp).graphicsLayer { alpha = 0f }
              )
          }
          // Keyboard stays composed stationary underneath the panel
          // overlay; it rises only on first show. Column keeps the
          // translator/toolbar/keyboard rows in vertical flow (without
          // it they stack and the toolbar hides behind the number row).
          PanelSlideIn(modifier = Modifier.fillMaxWidth(), animate = keyboardRiseOnReturn) {
          Column(modifier = Modifier.fillMaxWidth()) {
            // Compact Grammar reserve: the overlay panel sits
            // in this space, toolbar+keys below it.
            if (grammarComposed && grammarEffectiveKeysOpen) {
                Spacer(Modifier.fillMaxWidth().height(grammarPanelHeight))
            }
            // Translator slot: height changes ONCE to its final value;
            // the card rises/sinks inside its clipped slot (v34 slide,
            // alpha always 1). No per-frame window resize = no flash.
            PanelAnimatedVisibility(visible = isTranslateOpen, enterSlide = false, exitSlide = false) {
                TranslateHeaderView(
                    sizePercent = translatorBarSizePercent,
                    engine = translatorEngine,
                    translationMode = translatorMode,
                    initialSourceCode = translatorSourceLang,
                    initialTargetCode = translatorTargetLang,
                    initialTargetExplicit = translatorTargetExplicit,
                    onLanguagesChange = onTranslatorLanguagesChange,
                    onTranslationModeChange = onTranslatorModeChange,
                    onStatusChange = { translatorStatus = it },
                    packRetryRequest = packRetryRequest,
                    geminiModel = translatorGeminiModel,
                    groqModel = translatorGroqModel,
                    isPasswordField = isPasswordField,
                    isIncognitoMode = isIncognitoMode,
                    isSensitiveEditor = isSensitiveEditor,
                    input = translateInput,
                    onInputChange = { voiceSegmentStart = -1; voiceSegmentLength = 0; translateRawInput = it; translateCursorRaw = it.length; refreshTranslateInput() },
                    cursorIndex = translateCursorDisplay,
                    onCursorTap = { placeTranslateCursor(it) },
                    onReplaceDisplayRange = { a, b, text -> voiceSegmentStart = -1; voiceSegmentLength = 0; replaceTranslateDisplayRange(a, b, text) },
                    onPasteText = { voiceSegmentStart = -1; voiceSegmentLength = 0; insertTranslateSource(it) },
                    confirmRequest = translateConfirmRequest,
                    sessionKey = inputSessionId,
                    onClose = {
                        // X mid-dictation: stop voice, or the final
                        // transcript lands raw in the editor after the
                        // translation was already committed.
                        if (voiceInputState is VoiceInputState.Listening) onDismissVoiceTyping()
                        voiceSegmentStart = -1; voiceSegmentLength = 0
                        translateConfirmRequest = 0
                        isTranslateOpen = false; translateInput = ""; translateRawInput = ""; translateCursorRaw = 0; translateCursorDisplay = 0
                    },
                    onInsertText = onInsertText,
                    onComposingText = onTranslateComposing,
                    onCommitComposing = onTranslateCommit,
                    onCancelComposing = onTranslateCancel,
                    onSourceLanguageChange = { code ->
                        // Source bar typing must match the source language/script.
                        when (code) {
                            "bn" -> if (layout.language != "bn") {
                                onSwitchToLayout(
                                    enabledLayoutIds.firstOrNull { it == "bn_borno" }
                                        ?: enabledLayoutIds.firstOrNull { it.startsWith("bn_") && !it.contains("symbols") }
                                        ?: "bn_borno"
                                )
                            }
                            "en" -> if (layout.language != "en") {
                                onSwitchToLayout(
                                    enabledLayoutIds.firstOrNull { it == "en_qwerty" } ?: "en_qwerty"
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .padding(start = topBarStartInset, end = topBarEndInset)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 24.dp, bottomEnd = 24.dp))
                        .background(colorScheme.containerBackground.copy(alpha = 1f))
                        .border(1.dp, colorScheme.keyForeground.copy(alpha = 0.18f), RoundedCornerShape(24.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
              }
            PanelAnimatedVisibility(visible = isEmojiSearchOpen, enterSlide = false, exitSlide = false) {
                EmojiSearchCardView(
                    query = emojiSearchQuery,
                    onQueryChange = { emojiSearchQuery = it },
                    onEmojiSelected = { emoji ->
                        val keyDef = KeyDef(label = emoji, type = KeyType.CHARACTER)
                        onKeyPress(keyDef)
                        onKeyTap(keyDef)
                        onRecordRecentEmoji?.invoke(emoji)
                    },
                    onClose = {
                        performHaptic(HapticFeedbackType.TextHandleMove)
                        closeOtherSurfaces(KeyboardSurface.EMOJI)
                        isEmojiOpen = true
                    },
                    colorScheme = colorScheme,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = topBarStartInset, end = topBarEndInset)
                )
              }
            PanelAnimatedVisibility(visible = isEmojiRowVisible, enterSlide = false, exitSlide = false) {
                EmojiRowBar(
                    recentEmojis = recentEmojis,
                    onEmojiClick = { emoji ->
                        if (voiceInputState is VoiceInputState.Listening) onDismissVoiceTyping()
                        onKeyTap(KeyDef(label = emoji, commitText = emoji, type = KeyType.CHARACTER))
                    },
                    onRecordRecentEmoji = onRecordRecentEmoji,
                    onHideClick = {
                        showEmojiRow = false
                        onEmojiRowToggle?.invoke(false)
                    },
                    height = emojiRowHeight,
                    scaleFactor = scaleFactor,
                    colorScheme = colorScheme,
                    vibrationEnabled = vibrationEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = topBarStartInset, end = topBarEndInset)
                )
              }

            // Voice bar overlays the toolbar row (same height) so it
            // can sink out on close revealing the stationary toolbar,
            // instead of vanishing instantly (exit pop dhakka).
            val voiceListening = voiceInputState is VoiceInputState.Listening
            var lastVoiceStatus by remember { mutableStateOf("") }
            LaunchedEffect(voiceInputState) {
                if (voiceInputState is VoiceInputState.Listening) {
                    lastVoiceStatus = voiceInputState.statusText
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    // Grammar panel-only: toolbar collapses, only
                    // the panel shows until ABC is tapped.
                    .height(toolbarHeight)
                    .clipToBounds()
            ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(toolbarHeight)
                    .padding(start = topBarStartInset, end = topBarEndInset)
                    .background(colorScheme.effectiveToolbarBackground)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                    val isToolsExpanded = isToolsDrawerOpen || isToolbarOptionsVisible || isSuggestionsExpanded
                    val leadingButtonSize = (34 * scaleFactor).coerceAtLeast(25f).dp
                    val micButtonSize = (34 * scaleFactor).coerceAtLeast(25f).dp
                    val trailingBalanceWidth = if (voiceTypingEnabled) {
                        (leadingButtonSize - micButtonSize).coerceAtLeast(0.dp)
                    } else {
                        leadingButtonSize
                    }

                    // 1. Expand / Back / Toggle button on far left
                    Box(
                        modifier = Modifier
                            .size(leadingButtonSize)
                            .clip(CircleShape)
                            .background(
                                if (isToolsExpanded) Color(0x22FFFFFF) else Color.Transparent
                            )
                            .clickable {
                                when {
                                    isSuggestionsExpanded -> {
                                        performHaptic(HapticFeedbackType.TextHandleMove)
                                        isSuggestionsExpanded = false
                                    }
                                    isToolsDrawerOpen || isToolbarOptionsVisible -> {
                                        isToolsDrawerOpen = false
                                        isToolbarOptionsVisible = false
                                        // Back from the number pad returns to the
                                        // previous alpha layout, not just closes
                                        // the drawer (user expectation, 0.3.20).
                                        if (shouldReturnToAlphaOnBack(isNumberPadActive, backContextActive = true)) {
                                            onToggleNumberPad()
                                        }
                                    }
                                    else -> {
                                        // Emoji search card must not stay
                                        // above the tools drawer.
                                        closeEmojiSearchSurface()
                                        isToolsDrawerOpen = true
                                        isToolbarOptionsVisible = true
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isToolsExpanded) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = when {
                                    isSuggestionsExpanded -> "Collapse Suggestions"
                                    isToolsDrawerOpen -> "Close Tools"
                                    isToolbarOptionsVisible -> "Show Suggestions"
                                    else -> "All Tools"
                                },
                                tint = colorScheme.effectiveToolbarForeground,
                                modifier = Modifier.size((20 * scaleFactor).coerceAtLeast(16f).dp)
                            )
                        } else if (isIncognitoMode) {
                            Icon(
                                painter = painterResource(R.drawable.ic_incognito),
                                contentDescription = "Incognito Mode",
                                tint = colorScheme.effectiveToolbarForeground,
                                modifier = Modifier.size((24 * scaleFactor).coerceAtLeast(18f).dp)
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_kiebord_top),
                                contentDescription = "All Tools",
                                tint = colorScheme.effectiveToolbarForeground,
                                modifier = Modifier.size((26 * scaleFactor).coerceAtLeast(18f).dp)
                            )
                        }
                    }

                    val isGesturing = gestureTrail.isNotEmpty() || (fadingTrail.isNotEmpty() && suggestions.isEmpty())
                    val displayedSuggestions = when {
                        isGesturing -> {
                            if (suggestionsEnabled && liveGestureCandidate != null) {
                                listOf(SuggestionCandidate(text = liveGestureCandidate!!, isPrimary = true))
                            } else {
                                emptyList()
                            }
                        }
                        else -> suggestions
                    }

                    // 2. Main content: Voice Typing Status OR Inline Autofill OR Suggestion Strip OR Quick Paste/Undo Pill OR Toolbar Options
                    if (voiceInputState is VoiceInputState.Listening) {
                        VoiceTypingCenterBar(
                            statusText = voicePunctuationStatus.ifEmpty { voiceInputState.statusText },
                            scaleFactor = scaleFactor,
                            colorScheme = colorScheme,
                            onClick = onDismissVoiceTyping,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    } else if (inlineAutofillItems.isNotEmpty()) {
                        // Password/credential chips from the system
                        // autofill service, in the same toolbar row
                        // (no height change). They outrank suggestions
                        // and pills: in a password field those are
                        // suppressed anyway, and hiding a claimed
                        // autofill chip would lose the fill entirely
                        // (no dropdown fallback once inline is used).
                        InlineAutofillStrip(
                            items = inlineAutofillItems,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(horizontal = 4.dp)
                        )
                        if (trailingBalanceWidth > 0.dp) {
                            Spacer(modifier = Modifier.width(trailingBalanceWidth))
                        }
                    } else if (!isGesturing && !isToolbarOptionsVisible && !isToolsDrawerOpen &&
                        !isTranslateOpen && !isEmojiSearchOpen &&
                        !isPasswordField && !isIncognitoMode &&
                        recentScreenshotManager?.pendingScreenshot != null
                    ) {
                        // Recent screenshot pill: tap to insert/send, X to dismiss for good.
                        val screenshot = recentScreenshotManager!!.pendingScreenshot!!
                        val pillHeight = (35 * scaleFactor).coerceIn(24f, 40f).dp
                        val pillFontSize = (14 * scaleFactor).coerceIn(10f, 15f).sp
                        PanelSlideIn(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            slideDistance = 12.dp,
                            durationMillis = 200
                        ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                        ) {
                            Row(
                                modifier = Modifier
                                    .height(pillHeight)
                                    .clip(CircleShape)
                                    .background(colorScheme.keyBackground)
                                    .clickable { onScreenshotTap() }
                                    .padding(start = 2.dp, end = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val thumb = screenshot.thumbnail
                                if (thumb != null) {
                                    Image(
                                        bitmap = thumb.asImageBitmap(),
                                        contentDescription = "Recent screenshot",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(pillHeight - 4.dp)
                                            .clip(RoundedCornerShape(7.dp))
                                    )
                                }
                                Text(
                                    text = "Screenshot",
                                    color = colorScheme.effectiveToolbarForeground,
                                    fontSize = pillFontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                            // Copy pill beside the screenshot pill: both
                            // show together (user, 2026-12-10), copy text
                            // ellipsizes to fit the remaining row width.
                            if (quickPasteClip != null) {
                                val textToPaste = quickPasteClip.text
                                val shown = quickPasteClip.displayText
                                val ellipsized = if (shown.length > 20) shown.take(20) + "…" else shown
                                Row(
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .height(pillHeight)
                                        .clip(CircleShape)
                                        .background(colorScheme.keyBackground)
                                        .clickable {
                                            onPasteClip(textToPaste)
                                            clipboardManager?.clearQuickPaste()
                                        }
                                        .padding(horizontal = (14 * scaleFactor).coerceIn(8f, 16f).dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Assignment,
                                        contentDescription = "Quick paste",
                                        tint = colorScheme.effectiveToolbarForeground,
                                        modifier = Modifier.size((18 * scaleFactor).coerceIn(12f, 20f).dp)
                                    )
                                    Text(
                                        text = ellipsized,
                                        color = colorScheme.effectiveToolbarForeground,
                                        fontSize = pillFontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            // Screenshot pill + single Undo/Redo pill side
                            // by side (Gboard-style). The X hides only
                            // while the 1-second history pill shows, so
                            // the row fits; it returns right after.
                            if (showHistoryPill && undoPillAction != null) {
                                HistoryPill(
                                    action = undoPillAction,
                                    scaleFactor = scaleFactor,
                                    colorScheme = colorScheme,
                                    onClick = {
                                        if (undoPillAction == "REDO") onHistoryRedo() else onHistoryUndo()
                                    }
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(pillHeight)
                                        .clip(CircleShape)
                                        .background(colorScheme.keyBackground)
                                        .clickable {
                                            // One cross clears the whole row:
                                            // screenshot pill AND copy pill.
                                            dismissScreenshotAndCopyPills(
                                                dismissScreenshot = { recentScreenshotManager?.dismiss() },
                                                clearQuickPaste = { clipboardManager?.clearQuickPaste() }
                                            )
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Dismiss screenshot and copied text",
                                        tint = colorScheme.effectiveToolbarForeground,
                                        modifier = Modifier.size((18 * scaleFactor).coerceIn(12f, 20f).dp)
                                    )
                                }
                            }
                        }
                        }
                        if (trailingBalanceWidth > 0.dp) {
                            Spacer(modifier = Modifier.width(trailingBalanceWidth))
                        }
                    } else if (!isGesturing && !isToolbarOptionsVisible && !isToolsDrawerOpen &&
                        !isTranslateOpen && !isEmojiSearchOpen &&
                        !isPasswordField && !isIncognitoMode &&
                        showHistoryPill && undoPillAction != null
                    ) {
                        // Single temporary Undo OR Redo pill in the toolbar
                        // row (1 second, typing dismisses). A copied-text
                        // pill, when showing, sits beside it.
                        val pillHeight = (35 * scaleFactor).coerceIn(24f, 40f).dp
                        val pillFontSize = (14 * scaleFactor).coerceIn(10f, 15f).sp
                        val pillIconSize = (18 * scaleFactor).coerceIn(12f, 20f).dp
                        val pillPaddingH = (14 * scaleFactor).coerceIn(8f, 16f).dp
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy((10 * scaleFactor).coerceIn(6f, 12f).dp, Alignment.CenterHorizontally)
                        ) {
                            if (quickPasteClip != null) {
                                val textToPaste = quickPasteClip.text
                                val shown = quickPasteClip.displayText
                                val ellipsized = if (shown.length > 20) shown.take(20) + "…" else shown
                                Row(
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .height(pillHeight)
                                        .clip(CircleShape)
                                        .background(colorScheme.keyBackground)
                                        .clickable {
                                            onPasteClip(textToPaste)
                                            clipboardManager?.clearQuickPaste()
                                        }
                                        .padding(horizontal = pillPaddingH),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Assignment,
                                        contentDescription = "Quick paste",
                                        tint = colorScheme.effectiveToolbarForeground,
                                        modifier = Modifier.size(pillIconSize)
                                    )
                                    Text(
                                        text = ellipsized,
                                        color = colorScheme.effectiveToolbarForeground,
                                        fontSize = pillFontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            HistoryPill(
                                action = undoPillAction,
                                scaleFactor = scaleFactor,
                                colorScheme = colorScheme,
                                onClick = {
                                    if (undoPillAction == "REDO") onHistoryRedo() else onHistoryUndo()
                                }
                            )
                        }
                        if (trailingBalanceWidth > 0.dp) {
                            Spacer(modifier = Modifier.width(trailingBalanceWidth))
                        }
                    } else if (displayedSuggestions.isNotEmpty() && !isToolbarOptionsVisible && !isToolsDrawerOpen) {
                        SuggestionStripView(
                            candidates = displayedSuggestions,
                            onCandidateClick = { candidate ->
                                isSuggestionsExpanded = false
                                                    clipboardManager?.clearQuickPaste()
                                when {
                                    // Search open: candidate goes to the
                                    // query, never the editor behind it.
                                    isEmojiSearchOpen -> {
                                        if (candidate.isEmoji) {
                                            // Emoji candidate: insert it and
                                            // close search. Appending the glyph
                                            // to the query made it unmatchable
                                            // ("No emoji found").
                                            val keyDef = KeyDef(label = candidate.text, type = KeyType.CHARACTER)
                                            onKeyPress(keyDef)
                                            onKeyTap(keyDef)
                                            onRecordRecentEmoji?.invoke(candidate.text)
                                            isEmojiSearchOpen = false
                                            emojiSearchQuery = ""
                                        } else {
                                            emojiSearchQuery =
                                                if (emojiSearchQuery.isEmpty() || emojiSearchQuery.endsWith(" "))
                                                    emojiSearchQuery + candidate.text
                                                else emojiSearchQuery + " " + candidate.text
                                        }
                                    }
                                    isTranslateOpen -> insertTranslateSource(candidate.text + " ")
                                    isGrammarOpen -> grammarAppendDirect(candidate.text + " ")
                                    else -> onCandidateSelect(candidate)
                                }
                            },
                            onCandidateLongClick = { candidate ->
                                if (!isEmojiSearchOpen && !isTranslateOpen && !isGrammarOpen && candidate.text.isNotBlank()) {
                                    isEditingExistingMapping = hasPersonalMapping(candidate.text)
                                    longPressedCandidateTarget = candidate
                                }
                            },
                            mode = suggestionBarMode,
                            selectedCandidateIndex = selectedCandidateIndex,
                            isExpanded = isSuggestionsExpanded,
                            scaleFactor = scaleFactor,
                            isFloating = isFloating,
                            onExpandToggle = if (suggestionBarMode == KiebordPreferences.SUGGESTION_BAR_MODE_SCROLLABLE) null else {
                                {
                                    performHaptic(HapticFeedbackType.TextHandleMove)
                                    isSuggestionsExpanded = !isSuggestionsExpanded
                                    if (isSuggestionsExpanded) {
                                        closeEmojiSearchSurface()
                                        isToolsDrawerOpen = false
                                        isClipboardOpen = false
                                        isEmojiOpen = false
                                        isTextEditOpen = false
                                        isResizerOpen = false
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    } else if (!isGesturing && !isToolbarOptionsVisible && !isToolsDrawerOpen && !isTranslateOpen && !isEmojiSearchOpen && !isPasswordField && !isIncognitoMode && quickPasteClip != null) {
                        val pillHeight = (35 * scaleFactor).coerceIn(24f, 40f).dp
                        val pillFontSize = (14 * scaleFactor).coerceIn(10f, 15f).sp
                        val pillIconSize = (18 * scaleFactor).coerceIn(12f, 20f).dp
                        val undoIconSize = (24 * scaleFactor).coerceIn(16f, 26f).dp
                        val pillPaddingH = (14 * scaleFactor).coerceIn(8f, 16f).dp
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy((10 * scaleFactor).coerceIn(6f, 12f).dp, Alignment.CenterHorizontally)
                        ) {
                            if (quickPasteClip != null) {
                                val textToPaste = quickPasteClip.text
                                val shown = quickPasteClip.displayText
                                val ellipsized = if (shown.length > 20) shown.take(20) + "…" else shown
                                Row(
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .height(pillHeight)
                                        .clip(CircleShape)
                                        .background(colorScheme.keyBackground)
                                        .clickable {
                                            onPasteClip(textToPaste)
                                            clipboardManager?.clearQuickPaste()
                                        }
                                        .padding(horizontal = pillPaddingH),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Assignment,
                                        contentDescription = "Quick paste",
                                        tint = colorScheme.effectiveToolbarForeground,
                                        modifier = Modifier.size(pillIconSize)
                                    )
                                    Text(
                                        text = ellipsized,
                                        color = colorScheme.effectiveToolbarForeground,
                                        fontSize = pillFontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            // Cross beside the text pill alone too
                            // (user, 2026-12-10): tapping it clears
                            // the copied-text pill.
                            Box(
                                modifier = Modifier
                                    .size(pillHeight)
                                    .clip(CircleShape)
                                    .background(colorScheme.keyBackground)
                                    .clickable { clipboardManager?.clearQuickPaste() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Dismiss copied text",
                                    tint = colorScheme.effectiveToolbarForeground,
                                    modifier = Modifier.size(pillIconSize)
                                )
                            }
                        }
                        if (trailingBalanceWidth > 0.dp) {
                            Spacer(modifier = Modifier.width(trailingBalanceWidth))
                        }
                    } else {
                        ReorderableToolbar(
                            pinnedTools = pinnedTools,
                            onPinnedToolsChange = { updateTools(it, drawerTools) },
                            onInterchangeWithDrawer = { toolbarAct, drawerAct ->
                                interchangeTools(toolbarAct, drawerAct)
                            },
                            onMoveToDrawer = { toolbarAct ->
                                moveToolbarToDrawer(toolbarAct)
                            },
                            onActionClick = handleToolbarAction,
                            rootCoordinates = rootCoordinates,
                            onReportItemBounds = { act, bounds -> toolbarItemBounds[act] = bounds },
                            hoveredDrawerAction = hoveredDrawerAction,
                            isOverDrawerBlankSpace = isOverDrawerBlankSpace,
                            hoveredByDrawerAction = hoveredToolbarAction,
                            isActionActive = isActionActive,
                            isToolEnabled = isToolEnabled,
                            isEmojiActive = isEmojiOpen,
                            isResizerActive = isResizerOpen,
                            isNumberRowActive = showNumberRow,
                            isSecondaryKeysActive = showSecondaryKeys,
                            isOneHandedActive = oneHandedSide != "OFF",
                            isTextEditActive = isTextEditOpen,
                            isClipboardActive = isClipboardOpen,
                            isTraditionalModeActive = traditionalMode,
                            isNumberPadActive = isNumberPadActive,
                            isEmojiRowActive = showEmojiRow,
                            isCustomizeMode = isToolsDrawerOpen,
                            scaleFactor = scaleFactor,
                            onDraggingStateChange = { action, fingerPos ->
                                activeDraggingFromToolbar = action
                                currentFingerInRoot = fingerPos
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }

                    // 3. Right edge key: Voice key with filled mic icon
                    if (voiceTypingEnabled) {
                        val isVoiceActive = voiceInputState is VoiceInputState.Listening
                        val micIconSize = (20f * scaleFactor).coerceAtLeast(16f).dp

                        val activeAlpha = if (isVoiceActive) {
                            val infiniteTransition = rememberInfiniteTransition(label = "VoicePulse")
                            val pulseAlpha by infiniteTransition.animateFloat(
                                initialValue = 0.55f,
                                targetValue = 1.0f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(650, easing = LinearEasing),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "VoicePulseAlpha"
                            )
                            pulseAlpha
                        } else {
                            1.0f
                        }

                        val micBgColor = when {
                            isVoiceActive -> colorScheme.accentColor.copy(alpha = activeAlpha)
                            colorScheme.keyBackground.alpha < 0.85f -> colorScheme.containerBackground
                            else -> colorScheme.keyBackground
                        }
                        Box(
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .size(micButtonSize)
                                .clip(CircleShape)
                                .background(micBgColor)
                                .clickable {
                                    if (isVoiceActive) {
                                        onDismissVoiceTyping()
                                    } else {
                                        // Voice closes other panels, but
                                        // NOT the translator: dictation
                                        // goes into the translator source
                                        // and the translator stays open
                                        // (closeOtherSurfaces keeps the
                                        // translator+voice pair together).
                                        closeOtherSurfaces(KeyboardSurface.VOICE)
                                        onStartVoiceTyping()
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_mic),
                                contentDescription = if (isVoiceActive) "Stop Voice Typing" else "Start Voice Typing",
                                tint = if (isVoiceActive) Color.White else ThemeColorUtils.ensureContrast(colorScheme.keyForeground, micBgColor),
                                modifier = Modifier.size(micIconSize)
                            )
                        }
                    }
                }
            PanelAnimatedVisibility(visible = voiceListening) {
                SpeakNowBar(
                    statusText = lastVoiceStatus,
                    errorStatus = voicePunctuationStatus,
                    provider = voicePunctuationProvider,
                    providerState = voicePunctuationState,
                    colorScheme = colorScheme,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(toolbarHeight)
                        .padding(start = topBarStartInset, end = topBarEndInset)
                        // Voice bar overlays the toolbar; consume taps
                        // in its gaps so toolbar buttons underneath
                        // cannot fire through it.
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent().changes.forEach { it.consume() }
                                }
                            }
                        },
                    languageLabel = primaryAlphaLayout.language.uppercase().take(2).ifBlank { "EN" },
                    onBack = { voiceLanguageRestartPending = false; onDismissVoiceTyping() },
                    onLanguageTap = {
                        // Cycle voice language BN <-> EN. Primary alpha
                        // layout, not the symbols layout ("sym").
                        // Restart recognition DIRECTLY in the new
                        // language: layout switch stops voice, and
                        // relying on a pending flag + LaunchedEffect
                        // lost the restart (flag cleared when voice
                        // state went Idle), so BN never listened.
                        val toBn = primaryAlphaLayout.language != "bn"
                        voiceLanguageRestartPending = false
                        onSwitchToLayout(
                            if (toBn) enabledLayoutIds.firstOrNull { it == "bn_borno" }
                                ?: enabledLayoutIds.firstOrNull { it.startsWith("bn_") && !it.contains("symbols") }
                                ?: "bn_borno"
                            else enabledLayoutIds.firstOrNull { it == "en_qwerty" } ?: "en_qwerty"
                        )
                        onDismissVoiceTyping()
                        onStartVoiceTypingInLanguage(if (toBn) "bn" else "en")
                    },
                    onMic = { voiceLanguageRestartPending = false; onDismissVoiceTyping() },
                    onProviderTap = onVoiceProviderTap,
                    providerChoice = voiceProviderChoice,
                    onProviderChoose = onVoiceProviderChoose
                )
            }
            } // voice overlay Box

                // Main content area below the top bar (height = keyboardContentHeight)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        // Grammar panel-only: keys collapse to 0
                        // until ABC tap; then keys below panel.
                        .height(keyboardContentHeight)
                        .clipToBounds()
                        .padding(start = keyboardStartInset, end = keyboardEndInset)
                ) {
                    // Grammar sits ABOVE the keys and the keys edit its
                    // text, so it must not disable them (bug hunt 2026-12-12).
                    val isAnyPanelOpen = (isSuggestionsExpanded && suggestions.isNotEmpty()) || isToolsDrawerOpen || isClipboardOpen || isEmojiOpen
                    val areKeysInteractive = isKeysInteractive && !isAnyPanelOpen && !isGrammarPanelOnly
                    var keyboardColumnCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

                    val handleKeyPress: (KeyDef) -> Unit = { keyDef ->
                        if (voiceInputState is VoiceInputState.Listening) {
                            onDismissVoiceTyping()
                        }
                        if (moreKeysState != null) {
                            moreKeysState = null
                        }
                                    clipboardManager?.clearQuickPaste()
                        onKeyPress(keyDef)
                    }

                    // 1. Keyboard rows (ALWAYS retained in the composition tree for instant zero-lag collapse!)
                    // Hidden while an overlay panel (tools drawer / expanded
                    // suggestions) is open: those panels are transparent over
                    // a gradient backdrop, so retained keys showed through
                    // them as a ghost/double-row overlay on device.
                    val overlayPanelOpen = isToolsDrawerOpen || toolsPanelShown || suggestionsPanelShown ||
                        (isSuggestionsExpanded && suggestions.isNotEmpty())
                    // The proximity fallback below runs in a pointerInput
                    // coroutine that only restarts when its keys change.
                    // Capturing keyboardRows/displayLayout directly froze
                    // the rows of whichever layout was active when the
                    // coroutine started: after Jatiyo -> English, a gap
                    // tap left of "a" still resolved through the stale
                    // Jatiyo rows and committed ৃ into English text
                    // (user report 2026-12-11, recurrence of the 0.3.35
                    // bug through a path that fix did not cover). Read
                    // the current values through updated states, and
                    // restart (cancelling any in-flight gap tap) when
                    // the layout changes.
                    val currentKeyboardRows = rememberUpdatedState(keyboardRows)
                    val currentDisplayLayout = rememberUpdatedState(displayLayout)
                    val currentIsEmailField = rememberUpdatedState(isEmailField)
                    val currentShowEmojiKey = rememberUpdatedState(showEmojiKey)
                    val currentHandleKeyPress = rememberUpdatedState(handleKeyPress)
                    val currentHandleKeyTapUnified = rememberUpdatedState(handleKeyTapUnified)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = if (overlayPanelOpen) 0f else 1f }
                            .onGloballyPositioned { keyboardColumnCoords = it }
                            .pointerInput(areKeysInteractive, layout.id, displayLayout.id) {
                                if (!areKeysInteractive) return@pointerInput
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = true)
                                    if (moreKeysState != null) return@awaitEachGesture
                                    val up = waitForUpOrCancellation()
                                    if (up != null && !up.isConsumed && moreKeysState == null) {
                                        up.consume()
                                        val rCoords = rootCoordinates ?: return@awaitEachGesture
                                        val cCoords = keyboardColumnCoords ?: return@awaitEachGesture
                                        if (!rCoords.isAttached || !cCoords.isAttached) return@awaitEachGesture
                                        val rootTapPos = rCoords.localPositionOf(cCoords, up.position)
                                        var closestKey: KeyDef? = null
                                        var minDistance = Float.MAX_VALUE
                                        val rowsNow = currentKeyboardRows.value

                                        for (r in rowsNow.indices) {
                                            val row = rowsNow[r]
                                            for (c in row.keys.indices) {
                                                val coords = cellCoordinatesMap.get((r shl 16) or (c and 0xFFFF))
                                                if (coords != null && coords.isAttached) {
                                                    val keyTopLeft = rCoords.localPositionOf(coords, Offset.Zero)
                                                    val keyWidth = coords.size.width.toFloat()
                                                    val keyHeight = coords.size.height.toFloat()
                                                    val keyRect = Rect(keyTopLeft, Size(keyWidth, keyHeight))
                                                    val dx = when {
                                                        rootTapPos.x < keyRect.left -> keyRect.left - rootTapPos.x
                                                        rootTapPos.x > keyRect.right -> rootTapPos.x - keyRect.right
                                                        else -> 0f
                                                    }
                                                    val dy = when {
                                                        rootTapPos.y < keyRect.top -> keyRect.top - rootTapPos.y
                                                        rootTapPos.y > keyRect.bottom -> rootTapPos.y - keyRect.bottom
                                                        else -> 0f
                                                    }
                                                    val dist = Math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
                                                    if (dist < minDistance) {
                                                        minDistance = dist
                                                        val rawKey = row.keys[c]
                                                        closestKey = resolveEffectiveKey(
                                                            key = rawKey,
                                                            displayLayout = currentDisplayLayout.value,
                                                            isBottomRow = r == rowsNow.lastIndex,
                                                            isEmailField = currentIsEmailField.value,
                                                            showEmojiKey = currentShowEmojiKey.value
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        val maxProximityDistPx = with(density) { 68.dp.toPx() }
                                        if (closestKey != null && minDistance <= maxProximityDistPx) {
                                            currentHandleKeyPress.value(closestKey)
                                            currentHandleKeyTapUnified.value(closestKey)
                                            performHaptic(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                }
                            }
                    ) {
                        // Shared MoreKeys & key press handlers for NumberRowBar and keyboard rows

                    val openMoreKeysForAnchor: (KeyDef, Rect) -> Unit = openMoreKeys@{ keyDef, keyRect ->
                        val rawItems = if (keyDef.isEnterKey()) keyDef.resolveActionMoreKeys(keyDef.moreKeys) else keyDef.moreKeys
                        val effectiveItems = KeyDef.applyPrimaryShortcutPreference(
                            items = rawItems,
                            includePrimaryShortcuts = longPressPrimaryShortcutsEnabled,
                            primaryShortcutsSecondary = longPressPrimaryShortcutsSecondary
                        )
                        if (effectiveItems.isEmpty()) return@openMoreKeys
                        val dims = MoreKeysLayoutHelper.calculateDimensions(
                            density = density.density,
                            scaleFactor = scaleFactor,
                            keyboardWidthPx = effectiveKeyboardWidthPx,
                            maxColumns = keyDef.moreKeysColumns ?: 5
                        )
                        val anchorXInKeyboard = (keyRect.center.x - keyboardLeftPx).coerceAtLeast(0f)
                        val layoutResult = MoreKeysLayoutHelper.computeLayout(
                            itemCount = effectiveItems.size,
                            columnsHint = keyDef.moreKeysColumns,
                            anchorCenterX = anchorXInKeyboard,
                            keyboardWidthPx = effectiveKeyboardWidthPx,
                            columnWidthPx = dims.itemWidthPx + dims.colGapPx
                        )
                        val totalWidthPx = dims.totalWidthPx(layoutResult.numColumns)
                        val totalHeightPx = dims.totalHeightPx(layoutResult.numRows)

                        val marginPx = with(density) { 4.dp.toPx() }
                        val minLeftPx = keyboardLeftPx + marginPx
                        val maxLeftPx = (keyboardRightPx - totalWidthPx - marginPx).coerceAtLeast(minLeftPx)
                        val idealLeft = keyRect.center.x - (layoutResult.leftKeys * (dims.itemWidthPx + dims.colGapPx) + dims.itemWidthPx / 2f + dims.horizontalPaddingPx)
                        val clampedLeft = idealLeft.coerceIn(minLeftPx, maxLeftPx)

                        val gapDp = (10 * scaleFactor).coerceIn(6f, 14f).dp
                        val gapPx = with(density) { gapDp.toPx() }
                        val idealTop = keyRect.top - totalHeightPx - gapPx
                        val minTopDp = 4.dp
                        val minTopPx = with(density) { minTopDp.toPx() }
                        val popupTop = if (idealTop < minTopPx) minTopPx else idealTop

                        val pivotFractionX = if (totalWidthPx > 0f) {
                            ((keyRect.center.x - clampedLeft) / totalWidthPx).coerceIn(0.06f, 0.94f)
                        } else {
                            0.5f
                        }

                        // Generous hit-test bounding box with slop so user doesn't accidentally cancel
                        val slopHorizontalPx = with(density) { (48 * scaleFactor).dp.toPx() }
                        val slopTopPx = with(density) { (48 * scaleFactor).dp.toPx() }
                        val slopBottomPx = with(density) { (64 * scaleFactor).dp.toPx() }

                        val allowedLeft = minOf(clampedLeft, keyRect.left) - slopHorizontalPx
                        val allowedRight = maxOf(clampedLeft + totalWidthPx, keyRect.right) + slopHorizontalPx
                        val allowedTop = popupTop - slopTopPx
                        val allowedBottom = keyRect.bottom + slopBottomPx

                        selectedMoreKeyIndex = layoutResult.defaultItemIndex
                        moreKeysState = MoreKeysPopupState(
                            anchorKey = keyDef,
                            anchorRect = keyRect,
                            items = effectiveItems,
                            dims = dims,
                            layoutResult = layoutResult,
                            clampedLeft = clampedLeft,
                            popupTop = popupTop,
                            pivotFractionX = pivotFractionX,
                            allowedLeft = allowedLeft,
                            allowedRight = allowedRight,
                            allowedTop = allowedTop,
                            allowedBottom = allowedBottom,
                            selectedIndex = layoutResult.defaultItemIndex
                        )
                    }

                    val updateMoreKeysHoverFromRoot: (Offset) -> Boolean = { fingerPosInRoot ->
                        val state = moreKeysState
                        if (state != null) {
                            val isWithinBounds = fingerPosInRoot.x in state.allowedLeft..state.allowedRight &&
                                fingerPosInRoot.y in state.allowedTop..state.allowedBottom

                            if (!isWithinBounds) {
                                false
                            } else {
                                // While finger is resting on or touching the anchor key, lock hover to default item
                                val isTouchingAnchorKey = fingerPosInRoot.y >= state.anchorRect.top - 8f &&
                                    kotlin.math.abs(fingerPosInRoot.x - state.anchorRect.center.x) <= state.anchorRect.width / 2f + 16f

                                val targetItemIndex = if (isTouchingAnchorKey) {
                                    state.layoutResult.defaultItemIndex
                                } else {
                                    val relX = fingerPosInRoot.x - (state.clampedLeft + state.dims.horizontalPaddingPx)
                                    val relY = fingerPosInRoot.y - (state.popupTop + state.dims.verticalPaddingPx)

                                    val rowStep = state.dims.itemHeightPx + state.dims.rowGapPx
                                    val colStep = state.dims.itemWidthPx + state.dims.colGapPx

                                    val hoveredRow = if (state.layoutResult.numRows > 1 && rowStep > 0f) {
                                        (relY / rowStep).toInt().coerceIn(0, state.layoutResult.numRows - 1)
                                    } else {
                                        0
                                    }

                                    val hoveredCol = if (colStep > 0f) {
                                        (relX / colStep).toInt().coerceIn(0, state.layoutResult.numColumns - 1)
                                    } else {
                                        0
                                    }

                                    state.layoutResult.grid.getOrNull(hoveredRow)?.getOrNull(hoveredCol)
                                        ?: run {
                                            val rowList = state.layoutResult.grid.getOrNull(hoveredRow) ?: emptyList()
                                            rowList.filterNotNull().minByOrNull { itemIdx ->
                                                val coords = state.layoutResult.itemPositions[itemIdx] ?: Pair(0, 0)
                                                kotlin.math.abs(coords.second - hoveredCol)
                                            }
                                        }
                                }

                                if (targetItemIndex != null && targetItemIndex != selectedMoreKeyIndex) {
                                    selectedMoreKeyIndex = targetItemIndex
                                }
                                true
                            }
                        } else {
                            false
                        }
                    }

                    val handleShowMoreKeys: (KeyDef, LayoutCoordinates) -> Unit = { keyDef, keyCoords ->
                        val rCoords = rootCoordinates
                        if (rCoords != null && rCoords.isAttached && keyCoords.isAttached) {
                            val localTopLeft = rCoords.localPositionOf(keyCoords, Offset.Zero)
                            val size = keyCoords.size
                            val keyRect = Rect(
                                localTopLeft,
                                Size(size.width.toFloat(), size.height.toFloat())
                            )
                            openMoreKeysForAnchor(keyDef, keyRect)
                        }
                    }

                    val handleMoreKeysHover: (LayoutCoordinates, Offset) -> Unit = { keyCoords, touchPosInKey ->
                        val rCoords = rootCoordinates
                        if (rCoords != null && rCoords.isAttached && keyCoords.isAttached) {
                            val fingerPosInRoot = rCoords.localPositionOf(keyCoords, touchPosInKey)
                            val isInside = updateMoreKeysHoverFromRoot(fingerPosInRoot)
                            if (!isInside) {
                                moreKeysState = null
                            }
                        }
                    }

                    val handleMoreKeysCommit: () -> Unit = {
                        val state = moreKeysState
                        if (state != null) {
                            val selectedChar = state.items.getOrNull(selectedMoreKeyIndex)
                                ?: state.items.firstOrNull()
                            if (!selectedChar.isNullOrEmpty()) {
                                // Editor ACTION shortcuts (paste/undo/cut/
                                // newline/select) must not act on the
                                // editor behind translator/emoji-search.
                                val isolatedAction = (isTranslateOpen || isEmojiSearchOpen) &&
                                    selectedChar in setOf(
                                        "ACTION_NEW_LINE", "ACTION_NEWLINE", "action:newline", "NEWLINE",
                                        "ACTION_SELECT_ALL", "action:select_all", "SELECT_ALL",
                                        "ACTION_CUT", "action:cut", "CUT",
                                        "ACTION_COPY", "action:copy", "COPY",
                                        "ACTION_PASTE", "action:paste", "PASTE",
                                        "ACTION_UNDO", "action:undo", "UNDO",
                                        "ACTION_REDO", "action:redo", "REDO"
                                    )
                                if (!isolatedAction) when (selectedChar) {
                                    "ACTION_EMOJI", "action:emoji", "EMOJI" -> {
                                        closeOtherSurfaces(KeyboardSurface.EMOJI)
                                        isEmojiOpen = true
                                    }
                                    "ACTION_NEW_LINE", "ACTION_NEWLINE", "action:newline", "NEWLINE" -> {
                                        onTextAction(TextAction.NEW_LINE, false)
                                    }
                                    "ACTION_SELECT_ALL", "action:select_all", "SELECT_ALL" -> {
                                        onTextAction(TextAction.SELECT_ALL, true)
                                    }
                                    "ACTION_CUT", "action:cut", "CUT" -> {
                                        onTextAction(TextAction.CUT, false)
                                    }
                                    "ACTION_COPY", "action:copy", "COPY" -> {
                                        onTextAction(TextAction.COPY, false)
                                    }
                                    "ACTION_PASTE", "action:paste", "PASTE" -> {
                                        onTextAction(TextAction.PASTE, false)
                                    }
                                    "ACTION_UNDO", "action:undo", "UNDO" -> {
                                        onTextAction(TextAction.UNDO, false)
                                    }
                                    "ACTION_REDO", "action:redo", "REDO" -> {
                                        onTextAction(TextAction.REDO, false)
                                    }
                                    "ACTION_SETTINGS", "action:settings", "SETTINGS" -> {
                                        handleToolbarAction(ToolbarAction.SETTINGS)
                                    }
                                    "ACTION_ONE_HANDED", "action:one_handed", "ONE_HANDED" -> {
                                        handleToolbarAction(ToolbarAction.ONE_HANDED)
                                    }
                                    else -> {
                                        val charToCommit = when (selectedChar) {
                                            "ZWNJ", "ZW\nNJ" -> "\u200C"
                                            "ZWJ" -> "\u200D"
                                            else -> selectedChar
                                        }
                                        handleKeyTapUnified(KeyDef(label = selectedChar, commitText = charToCommit, type = KeyType.CHARACTER))
                                    }
                                }
                            }
                        }
                        moreKeysState = null
                    }

                    // Pointer cancellation (panel opens via second
                    // finger, keyboard hidden, layout change): drop
                    // popup/gesture/sliding state WITHOUT committing.
                    val handlePointerCancel: () -> Unit = {
                        moreKeysState = null
                        livePredictJob?.cancel()
                        livePredictJob = null
                        gestureTrail = emptyList()
                        fadingTrailJob?.cancel()
                        fadingTrailJob = null
                        fadingTrail = emptyList()
                        liveGestureCandidate = null
                        slidingDwellJob?.cancel()
                        slidingDwellJob = null
                        slidingHoveredKey = null
                        slidingHoveredBounds = null
                        slidingInitiatorKey = null
                        val wasSymbolSliding = isSlidingSymbolMode
                        isSlidingSymbolMode = false
                        isSlidingShiftMode = false
                        quickDragState = null
                        dragStartPosInRoot = null
                        if (wasSymbolSliding) {
                            cellCoordinatesMap.clear()
                        }
                    }

                    // Keyboard rows (stable layout without recomposition shifts)
                    if (displayLayout.id == "num_extended" && keyboardRows.size >= 4) {
                        NumberPadExtendedLayout(
                            keyboardRows = keyboardRows,
                            layoutId = layout.id,
                            numberUpperRowHeight = numberUpperRowHeight,
                            bottomRowHeight = bottomRowHeight,
                            scaleFactor = scaleFactor,
                            areKeysInteractive = areKeysInteractive,
                            colorScheme = colorScheme,
                            showKeyBorders = showKeyBorders,
                            showKeyShadows = showKeyShadows,
                            showSecondaryKeys = showSecondaryKeys,
                            showKeyPopups = showKeyPopups,
                            actionKeyVisual = actionKeyVisual,
                            longPressDelayMs = longPressDelayMs,
                            handleKeyPress = handleKeyPress,
                            handleKeyTapUnified = handleKeyTapUnified,
                            onKeyLongPress = handleKeyLongPressUnified,
                            onDeleteSwipeMove = handleDeleteSwipeMoveUnified,
                            onDeleteSwipeEnd = handleDeleteSwipeEndUnified,
                            onDeleteSwipeCancel = handleDeleteSwipeCancelUnified,
                            onDeleteLongPressEnd = onDeleteLongPressEnd,
                            fastDeleteEnabled = fastDeleteEnabled,
                            selectiveDeleteEnabled = selectiveDeleteEnabled,
                            onFastDelete = handleFastDeleteUnified,
                            handleShowMoreKeys = handleShowMoreKeys,
                            handleMoreKeysHover = handleMoreKeysHover,
                            handleMoreKeysCommit = handleMoreKeysCommit,
                            handlePointerCancel = handlePointerCancel
                        )
                    } else {
                        keyboardRows.forEachIndexed { rowIndex, row ->
                        val isBottomRow = rowIndex == keyboardRows.lastIndex
                        val isTopNumberRow = hasTopNumberRow && rowIndex == 0
                        val isMoreSymbolsTopRow = isMoreSymbolsLayout && showNumberRow && rowIndex == 0
                        val currentRowHeight = when {
                            isBottomRow -> bottomRowHeight
                            isTopNumberRow || isMoreSymbolsTopRow -> (50 * scaleFactor).dp
                            isNumberLayout -> numberUpperRowHeight
                            isDisplayBornoEasy -> bornoEasyRowHeight
                            else -> standardRowHeight
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(currentRowHeight)
                                .then(if (isTopNumberRow || isMoreSymbolsTopRow) Modifier.padding(bottom = 1.dp) else Modifier)
                        ) {
                        if (row.startPaddingDp > 0f) {
                            Spacer(
                                modifier = Modifier
                                    .width((row.startPaddingDp * scaleFactor).dp)
                                    .fillMaxHeight()
                            )
                        }
                        if (row.startPaddingWeight > 0f) {
                            Spacer(
                                modifier = Modifier
                                    .weight(row.startPaddingWeight.coerceAtMost(10f))
                                    .fillMaxHeight()
                            )
                        }

                        row.keys.forEachIndexed { keyIndex, key ->
                            val effectiveKey = resolveEffectiveKey(
                                key = key,
                                displayLayout = displayLayout,
                                isBottomRow = isBottomRow,
                                isEmailField = isEmailField,
                                showEmojiKey = showEmojiKey
                            )

                            val cellShiftState = if (isTopNumberRow) ShiftState.UNSHIFTED else effectiveShiftState

                            key("cell_${rowIndex}_$keyIndex") {
                                KeycapView(
                                key = effectiveKey,
                                shiftState = cellShiftState,
                                layoutId = layout.id,
                                actionKeyVisual = actionKeyVisual,
                                rowIndex = rowIndex,
                                keyIndex = keyIndex,
                                isBottomRow = isBottomRow,
                                isSlidingSymbolMode = isSlidingSymbolMode,
                                isSlidingShiftMode = isSlidingShiftMode,
                                showKeyBorders = showKeyBorders,
                                showKeyShadows = showKeyShadows,
                                showSecondaryKeys = showSecondaryKeys && !isTopNumberRow,
                                showKeyPopups = showKeyPopups,
                                compactGaps = isDisplayBornoEasy && !isBottomRow,
                                gapScale = keyGapScale,
                                isInteractive = areKeysInteractive,
                                rowHeight = currentRowHeight,
                                scaleFactor = scaleFactor,
                                gestureTypingEnabled = isEffectiveGestureTypingEnabled,
                                longPressDelayMs = longPressDelayMs,
                                longPressPrimaryShortcutsEnabled = longPressPrimaryShortcutsEnabled,
                                longPressPrimaryShortcutsSecondary = longPressPrimaryShortcutsSecondary,
                                modifier = Modifier
                                    .weight(effectiveKey.safeWidthWeight)
                                    .fillMaxHeight(),
                                onKeyPress = handleKeyPress,
                                onKeyTap = handleKeyTapUnified,
                                onKeyLongPress = { keyDef ->
                                    if (keyDef.type == KeyType.SWITCH_LANGUAGE || keyDef.type == KeyType.EMOJI) {
                                        closeEmojiSearchSurface()
                                        isLanguagePickerOpen = true
                                        performHaptic(HapticFeedbackType.LongPress)
                                    } else {
                                        handleKeyLongPressUnified(keyDef)
                                    }
                                },
                                onDeleteSwipeMove = handleDeleteSwipeMoveUnified,
                                onDeleteSwipeEnd = handleDeleteSwipeEndUnified,
                                onDeleteSwipeCancel = handleDeleteSwipeCancelUnified,
                                onDeleteLongPressEnd = onDeleteLongPressEnd,
                                fastDeleteEnabled = fastDeleteEnabled,
                                selectiveDeleteEnabled = selectiveDeleteEnabled,
                                spacebarSwipeMode = spacebarSwipeMode,
                                cursorTrackpadEnabled = cursorTrackpadEnabled,
                                onFastDelete = handleFastDeleteUnified,
                                onSpacebarSwipeMove = { deltaX ->
                                    if (n > 1) {
                                        isSpacebarSwiping = true
                                        spacebarSwipeDeltaX = deltaX
                                    }
                                },
                                onSpacebarSwipeEnd = { finalDeltaX ->
                                    if (isSpacebarSwiping && n > 1) {
                                        val newLayoutId = SpacebarLayoutSwipeHelper.resolveSwipeTargetLayoutId(
                                            effectiveLayoutList = effectiveLayoutList,
                                            activeAlphaLayoutId = activeAlphaLayoutId,
                                            deltaX = finalDeltaX,
                                            commitThresholdPx = commitThresholdPx
                                        )
                                        if (newLayoutId != null) {
                                            onSwitchToLayout(newLayoutId)
                                        }
                                    }
                                    isSpacebarSwiping = false
                                    spacebarSwipeDeltaX = 0f
                                },
                                onSpacebarDwellReady = {
                                    performHaptic(HapticFeedbackType.TextHandleMove)
                                },
                                onKeyPositioned = { _, coords ->
                                    cellCoordinatesMap.put((rowIndex shl 16) or (keyIndex and 0xFFFF), coords)
                                },
                                onSpacebarTrackpad = { steps ->
                                    if (cursorTrackpadEnabled && steps != 0) {
                                        onSpacebarTrackpadStart()
                                        val didMove = if (onSpacebarTrackpadMove != null) {
                                            onSpacebarTrackpadMove(steps)
                                        } else {
                                            val action = if (steps > 0) TextAction.MOVE_RIGHT else TextAction.MOVE_LEFT
                                            var movedAny = false
                                            repeat(Math.abs(steps)) {
                                                if (onTextAction(action, false)) movedAny = true
                                            }
                                            movedAny
                                        }
                                        if (didMove) {
                                            performHaptic(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                },
                                onSpacebarTrackpadEnd = {
                                    if (cursorTrackpadEnabled) {
                                        onSpacebarTrackpadEnd()
                                    }
                                },
                                onShowMoreKeys = handleShowMoreKeys,
                                onMoreKeysHover = handleMoreKeysHover,
                                onMoreKeysCommit = handleMoreKeysCommit,
                                onPointerCancel = handlePointerCancel,
                                onSlidingDragStart = { initiatorKey: KeyDef, keyCoords: LayoutCoordinates, initialDownPos: Offset ->
                                    val rCoords = rootCoordinates
                                    if (rCoords != null && rCoords.isAttached && keyCoords.isAttached) {
                                        slidingDwellJob?.cancel()
                                        slidingDwellJob = null
                                        slidingHoveredKey = null
                                        slidingHoveredBounds = null
                                        moreKeysState = null

                                        slidingInitiatorKey = initiatorKey
                                        if (initiatorKey.type == KeyType.SHIFT) {
                                            isSlidingShiftMode = true
                                            isSlidingSymbolMode = false
                                        } else {
                                            isSlidingSymbolMode = true
                                            isSlidingShiftMode = false
                                            cellCoordinatesMap.clear()
                                        }

                                        val downInRoot = rCoords.localPositionOf(keyCoords, initialDownPos)
                                        val keyCenterInRoot = rCoords.localPositionOf(
                                            keyCoords,
                                            Offset(keyCoords.size.width.toFloat() / 2f, keyCoords.size.height.toFloat() / 2f)
                                        )
                                        dragStartPosInRoot = downInRoot
                                        quickDragState = QuickSymbolDragState(
                                            startOffset = keyCenterInRoot,
                                            currentOffset = keyCenterInRoot
                                        )
                                    }
                                },
                                onSlidingDragMove = { deltaFromDown: Offset ->
                                    val rCoords = rootCoordinates
                                    val startPos = dragStartPosInRoot
                                    if (rCoords != null && startPos != null) {
                                        val currentFingerInRoot = startPos + deltaFromDown

                                        val currentMoreKeys = moreKeysState
                                        if (currentMoreKeys != null) {
                                            val isInside = updateMoreKeysHoverFromRoot(currentFingerInRoot)
                                            if (isInside) {
                                                quickDragState = quickDragState?.copy(
                                                    currentOffset = currentFingerInRoot
                                                )
                                            } else {
                                                moreKeysState = null
                                            }
                                        } else {
                                            // Find hovered key in root by inspecting the currently displayed keyboard rows
                                    var hoveredKey: KeyDef? = null
                                    var hoveredBounds: Rect? = null
                                    for (r in keyboardRows.indices) {
                                        val row = keyboardRows[r]
                                        for (c in row.keys.indices) {
                                            val coords = cellCoordinatesMap.get((r shl 16) or (c and 0xFFFF))
                                            if (coords != null && coords.isAttached) {
                                                val topLeft = rCoords.localPositionOf(coords, Offset.Zero)
                                                val rect = Rect(
                                                    topLeft,
                                                    Size(coords.size.width.toFloat(), coords.size.height.toFloat())
                                                )
                                                if (rect.contains(currentFingerInRoot)) {
                                                    val rawKey = row.keys[c]
                                                    val effectiveKey = resolveEffectiveKey(
                                                        key = rawKey,
                                                        displayLayout = displayLayout,
                                                        isBottomRow = r == keyboardRows.lastIndex,
                                                        isEmailField = isEmailField,
                                                        showEmojiKey = showEmojiKey
                                                    )
                                                    hoveredKey = effectiveKey
                                                    hoveredBounds = rect
                                                    break
                                                }
                                            }
                                        }
                                        if (hoveredKey != null) break
                                    }

                                    if (hoveredKey != slidingHoveredKey) {
                                        slidingDwellJob?.cancel()
                                        slidingDwellJob = null
                                        slidingHoveredKey = hoveredKey
                                        slidingHoveredBounds = hoveredBounds

                                        if (hoveredKey != null && hoveredKey.moreKeys(effectiveShiftState, includePrimaryShortcuts = longPressPrimaryShortcutsEnabled).isNotEmpty()) {
                                            val targetKey = hoveredKey
                                            val targetBounds = hoveredBounds!!
                                            slidingDwellJob = coroutineScope.launch {
                                                delay(260L)
                                                openMoreKeysForAnchor(targetKey, targetBounds)
                                                performHaptic(HapticFeedbackType.LongPress)
                                            }
                                        }
                                    }

                                    val isShiftDrag = isSlidingShiftMode || slidingInitiatorKey?.type == KeyType.SHIFT
                                    val isSpecialNoPopupKey = hoveredKey != null && (
                                        hoveredKey.type == KeyType.SPACE ||
                                        hoveredKey.type == KeyType.SYMBOLS ||
                                        hoveredKey.type == KeyType.SHIFT ||
                                        hoveredKey.commitText == "\u200C" ||
                                        hoveredKey.label.contains("ZWNJ") ||
                                        hoveredKey.label.replace("\n", "") == "ZWNJ"
                                    )
                                    val symbol = if (hoveredKey != null && !isSpecialNoPopupKey) {
                                        if (isShiftDrag) {
                                            if (hoveredKey.type == KeyType.CHARACTER) {
                                                hoveredKey.displayLabel(ShiftState.ONE_SHOT)
                                            } else null
                                        } else {
                                            if (hoveredKey.label.isNotEmpty()) hoveredKey.label else null
                                        }
                                    } else {
                                        null
                                    }

                                            quickDragState = quickDragState?.copy(
                                                currentOffset = currentFingerInRoot,
                                                hoveredKey = hoveredKey,
                                                hoveredKeyBounds = hoveredBounds,
                                                hoveredSymbol = symbol
                                            )
                                        }
                                    }
                                },
                                onSlidingDragEnd = { deltaFromDown: Offset ->
                                    slidingDwellJob?.cancel()
                                    slidingDwellJob = null

                                    val hasMoved = deltaFromDown.getDistance() > 24f
                                    val keyToCommit = slidingHoveredKey
                                    val initiator = slidingInitiatorKey
                                    val isShiftDrag = isSlidingShiftMode || initiator?.type == KeyType.SHIFT

                                    if (moreKeysState != null) {
                                        handleMoreKeysCommit()
                                    } else if (hasMoved && keyToCommit != null && (keyToCommit.label.isNotEmpty() || !keyToCommit.commitText.isNullOrEmpty())) {
                                        if (isShiftDrag) {
                                            if (keyToCommit.type == KeyType.CHARACTER) {
                                                val shiftedKey = keyToCommit.copy(
                                                    commitText = keyToCommit.textToCommit(ShiftState.ONE_SHOT),
                                                    label = keyToCommit.displayLabel(ShiftState.ONE_SHOT)
                                                )
                                                handleKeyTapUnified(shiftedKey)
                                            }
                                        } else {
                                            if (keyToCommit.type != KeyType.SYMBOLS) {
                                                handleKeyTapUnified(keyToCommit)
                                            }
                                        }
                                    } else if (!hasMoved) {
                                        if (isShiftDrag) {
                                            handleKeyTapUnified(initiator ?: KeyDef(type = KeyType.SHIFT))
                                        } else {
                                            handleKeyTapUnified(initiator ?: KeyDef("?123", type = KeyType.SYMBOLS))
                                        }
                                    }

                                    slidingHoveredKey = null
                                    slidingHoveredBounds = null
                                    slidingInitiatorKey = null
                                    val wasSymbolSliding = isSlidingSymbolMode
                                    isSlidingSymbolMode = false
                                    isSlidingShiftMode = false
                                    quickDragState = null
                                    dragStartPosInRoot = null
                                    if (wasSymbolSliding) {
                                        cellCoordinatesMap.clear()
                                    }
                                },
                                onGestureStart = { keyCoords: LayoutCoordinates, posInKey: Offset ->
                                    if (isEffectiveGestureTypingEnabled) {
                                        val rCoords = rootCoordinates
                                        if (rCoords != null && rCoords.isAttached && keyCoords.isAttached) {
                                            val rootPos = rCoords.localPositionOf(keyCoords, posInKey)
                                            fadingTrailJob?.cancel()
                                            fadingTrailJob = null
                                            fadingTrail = emptyList()
                                            coroutineScope.launch { trailFadeAlpha.snapTo(1f) }
                                            livePredictJob?.cancel()
                                            livePredictJob = null
                                            liveGestureCandidate = null
                                            val (c, kw) = extractCentroids(rCoords)
                                            cachedCentroids = c
                                            cachedKeyWidthPx = kw
                                            gestureTrail = listOf(rootPos)
                                        }
                                    }
                                },
                                onGestureMove = { keyCoords: LayoutCoordinates, posInKey: Offset ->
                                    if (isEffectiveGestureTypingEnabled) {
                                        val rCoords = rootCoordinates
                                        if (rCoords != null && rCoords.isAttached && keyCoords.isAttached) {
                                            val rootPos = rCoords.localPositionOf(keyCoords, posInKey)
                                            val lastPos = gestureTrail.lastOrNull()
                                            if (lastPos == null || (rootPos - lastPos).getDistance() >= 8f) {
                                                val updatedTrail = gestureTrail + rootPos
                                                gestureTrail = updatedTrail

                                                if (onGestureLivePredict != null && updatedTrail.size >= 4) {
                                                    val now = SystemClock.uptimeMillis()
                                                    if (now - lastPredictTimeMs >= 50L && (livePredictJob == null || livePredictJob?.isCompleted == true)) {
                                                        lastPredictTimeMs = now
                                                        val centroids = cachedCentroids
                                                        val kw = cachedKeyWidthPx
                                                        if (centroids.isNotEmpty()) {
                                                            livePredictJob = coroutineScope.launch(Dispatchers.Default) {
                                                                if (gestureTrail.isNotEmpty() && updatedTrail.size >= 4) {
                                                                    val predicted = onGestureLivePredict(updatedTrail, centroids, kw)
                                                                    if (predicted != null && gestureTrail.isNotEmpty()) {
                                                                        withContext(Dispatchers.Main) {
                                                                            if (gestureTrail.isNotEmpty()) {
                                                                                liveGestureCandidate = predicted
                                                                            }
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                },
                                onGestureEnd = {
                                    livePredictJob?.cancel()
                                    livePredictJob = null
                                    val trail = gestureTrail
                                    gestureTrail = emptyList()

                                    if (trail.size >= 2) {
                                        fadingTrail = trail
                                        fadingTrailJob?.cancel()
                                        fadingTrailJob = coroutineScope.launch {
                                            trailFadeAlpha.snapTo(1f)
                                            trailFadeAlpha.animateTo(
                                                targetValue = 0f,
                                                animationSpec = tween(durationMillis = 200, easing = LinearOutSlowInEasing)
                                            )
                                            fadingTrail = emptyList()
                                            liveGestureCandidate = null
                                        }
                                    } else {
                                        liveGestureCandidate = null
                                    }

                                    if (isEffectiveGestureTypingEnabled) {
                                        var totalDist = 0f
                                        for (i in 1 until trail.size) {
                                            totalDist += (trail[i] - trail[i - 1]).getDistance()
                                        }
                                        val minGestureDistPx = with(density) { 48.dp.toPx() }
                                        if (trail.size >= 4 && totalDist >= minGestureDistPx) {
                                            val glideWord = liveGestureCandidate
                                            if (isTranslateOpen || isEmojiSearchOpen || isGrammarOpen) {
                                                // Decode the FINAL trail (the
                                                // live candidate is throttled
                                                // and may be stale/null on a
                                                // fast swipe), and never let
                                                // the word fall through into
                                                // the editor behind emoji
                                                // search / translator.
                                                val centroids = cachedCentroids
                                                val keyWidthPx = cachedKeyWidthPx
                                                val toEmojiSearch = isEmojiSearchOpen
                                                val toGrammar = isGrammarOpen
                                                coroutineScope.launch(Dispatchers.Default) {
                                                    val decoded = if (centroids.isNotEmpty()) {
                                                        onGestureLivePredict?.invoke(trail, centroids, keyWidthPx)
                                                    } else null
                                                    val word = decoded?.takeIf { it.isNotBlank() }
                                                        ?: glideWord?.takeIf { it.isNotBlank() }
                                                    if (word != null) {
                                                        withContext(Dispatchers.Main) {
                                                            if (toEmojiSearch) {
                                                                if (isEmojiSearchOpen) {
                                                                    emojiSearchQuery = if (
                                                                        emojiSearchQuery.isEmpty() ||
                                                                        emojiSearchQuery.endsWith(" ")
                                                                    ) {
                                                                        emojiSearchQuery + word
                                                                    } else {
                                                                        emojiSearchQuery + " " + word
                                                                    }
                                                                }
                                                            } else if (toGrammar) {
                                                                if (isGrammarOpen) {
                                                                    grammarAppendDirect(word + " ")
                                                                }
                                                            } else if (isTranslateOpen) {
                                                                insertTranslateSource(word + " ")
                                                            }
                                                        }
                                                    }
                                                }
                                            } else {
                                                val centroids = cachedCentroids
                                                val keyWidthPx = cachedKeyWidthPx
                                                if (centroids.isNotEmpty()) {
                                                    onGestureCommit(trail, centroids, keyWidthPx)
                                                } else {
                                                    val rCoords = rootCoordinates
                                                    if (rCoords != null && rCoords.isAttached) {
                                                        val (c, kw) = extractCentroids(rCoords)
                                                        onGestureCommit(trail, c, kw)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            )
                        }
                    }

                        if (row.endPaddingWeight > 0f) {
                            Spacer(
                                modifier = Modifier
                                    .weight(row.endPaddingWeight.coerceAtMost(10f))
                                    .fillMaxHeight()
                            )
                        }
                        if (row.endPaddingDp > 0f) {
                            Spacer(
                                modifier = Modifier
                                    .width((row.endPaddingDp * scaleFactor).dp)
                                    .fillMaxHeight()
                            )
                        }
                    }
                }
            }
            }

            // 2. Full-screen panels (Tools Drawer, Clipboard, Emoji)
            PanelAnimatedVisibility(
                visible = isToolsDrawerOpen && !isGrammarPanelOnly,
                onShownChange = { toolsPanelShown = it }
            ) {
                ToolsDrawerView(
                    drawerTools = drawerTools,
                    onDrawerToolsChange = { updateTools(pinnedTools, it) },
                    onInterchangeWithToolbar = { drawerAct, toolbarAct ->
                        interchangeTools(drawerAct, toolbarAct)
                    },
                    onMoveToToolbar = { drawerAct ->
                        moveDrawerToToolbar(drawerAct)
                    },
                    onToolClick = handleToolbarAction,
                    height = keyboardContentHeight,
                    rootCoordinates = rootCoordinates,
                    onReportItemBounds = { act, bounds -> drawerItemBounds[act] = bounds },
                    onReportContainerBounds = { bounds -> drawerContainerBounds = bounds },
                    hoveredDrawerAction = hoveredDrawerAction,
                    isOverDrawerBlankSpace = isOverDrawerBlankSpace,
                    hoveredToolbarAction = hoveredToolbarAction,
                    isActionActive = isActionActive,
                    scaleFactor = scaleFactor,
                    isLandscape = isLandscape,
                    isFloating = isFloating,
                    isToolEnabled = isToolEnabled,
                    onDraggingStateChange = { action, fingerPos ->
                        activeDraggingFromDrawer = action
                        currentFingerInRoot = fingerPos
                    }
                )
              }

            // 3. Expanded Suggestions Panel: overlay on top of keyboard keys
            PanelAnimatedVisibility(
                visible = suggestionsWanted && !isGrammarPanelOnly,
                onShownChange = { suggestionsPanelShown = it }
            ) {
                ExpandedSuggestionsPanelView(
                    candidates = suggestions,
                    onCandidateClick = { candidate ->
                        isSuggestionsExpanded = false
                        when {
                            isTranslateOpen -> insertTranslateSource(candidate.text + " ")
                            isGrammarOpen -> grammarAppendDirect(candidate.text + " ")
                            else -> onCandidateSelect(candidate)
                        }
                    },
                    onCandidateLongClick = { candidate ->
                        if (!isEmojiSearchOpen && !isTranslateOpen && !isGrammarOpen && candidate.text.isNotBlank()) {
                            isEditingExistingMapping = hasPersonalMapping(candidate.text)
                            longPressedCandidateTarget = candidate
                        }
                    },
                    onDelete = {
                        handleKeyTapUnified(KeyDef(type = KeyType.DELETE))
                    },
                    onEnter = {
                        isSuggestionsExpanded = false
                        handleKeyTapUnified(KeyDef(type = KeyType.ACTION))
                    },
                    height = keyboardContentHeight,
                    scaleFactor = scaleFactor,
                    isFloating = isFloating,
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(10f)
                )
              }
          } // Column (keyboard panel vertical flow)
          } // PanelSlideIn (keyboard rise)
        // Grammar overlay (back-flash fix 2026-12-12, plan:
        // same animation as the other panels): Large Grammar
        // slides its full height over the stationary keyboard
        // and sinks back revealing it, exactly like emoji/
        // clipboard/text-edit. The old in-flow slot collapsed
        // toolbar+keys to 0 and swapped the whole height in
        // one frame on Back = flash/dhakka; instant in/out
        // (0.3.128) still flashed. Compact (keys open) is the
        // same overlay at 165dp over a reserved spacer, keys
        // below editing the panel text; its Back is instant
        // like the translator slot (height shrinks once).
        PanelAnimatedVisibility(
            visible = isGrammarOpen,
            modifier = Modifier
                .fillMaxWidth()
                .height(grammarPanelHeight)
                .zIndex(5f),
            contentModifier = Modifier
                .fillMaxSize()
                .then(
                    if (containerBgBrush != null) Modifier.background(containerBgBrush)
                    else Modifier.background(colorScheme.containerBackground.copy(alpha = 1f))
                )
                .consumePanelTapsOnly(),
            slideDistance = if (grammarEffectiveKeysOpen) 12.dp
                else toolbarHeight + keyboardContentHeight + 90.dp,
            contentAlignment = if (grammarEffectiveKeysOpen) {
                Alignment.TopStart
            } else {
                Alignment.BottomCenter
            },
            enterSlide = true,
            exitSlide = !grammarEffectiveKeysOpen,
            onShownChange = { grammarShown = it }
        ) {
                GrammarPanelView(
                    sourceText = grammarSourceText,
                    isSensitive = isPasswordField || isIncognitoMode,
                    geminiModel = translatorGeminiModel,
                    groqModel = translatorGroqModel,
                    cloudMode = grammarCloudMode,
                    cloudProvider = grammarCloudProvider,
                    onModeChange = onGrammarModeChange,
                    // Header pill only in panel-only mode; with
                    // keys shown the toolbar pill already shows
                    // it (duplicate pill, device 2026-12-12).
                    screenshotThumbnail = if (isPasswordField || isIncognitoMode ||
                        grammarEffectiveKeysOpen
                    ) null
                        else recentScreenshotManager?.pendingScreenshot?.thumbnail,
                    onScreenshotTap = onScreenshotTap,
                    onScreenshotDismiss = { recentScreenshotManager?.dismiss() },
                    height = grammarPanelHeight,
                    textVersion = grammarTextVersion,
                    keysOpen = grammarEffectiveKeysOpen,
                    onAbcTap = {
                        grammarKeysOpen = !grammarKeysOpen
                        grammarLastKeysOpen = grammarKeysOpen
                    },
                    modifier = Modifier.padding(start = topBarStartInset, end = topBarEndInset),
                    onClose = { isGrammarOpen = false; grammarKeysOpen = false },
                    onApply = { corrected -> onReplaceTextBeforeCursor(grammarSourceText, corrected) }
                )
            }
        } // Box (keyboard + panel overlay)
        } // single-panel swap
    }
    }

    Box(
        modifier = modifier
            .then(if (isFloating) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            .onGloballyPositioned { coords ->
                rootCoordinates = coords
                rootWidthPx = coords.size.width.toFloat()
            }
    ) {
        if (!isFloating && popupHeadroomDp > 0.dp) {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(popupHeadroomDp)
            )
        }
        if (!isFloating && isResizerOpen) {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(activeRootHeight)
            )
        }

        if (!isFloating) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(top = popupHeadroomDp)
                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    .then(
                        if (containerBgBrush != null) {
                            Modifier.background(containerBgBrush)
                        } else {
                            Modifier.background(colorScheme.containerBackground.copy(alpha = 1f))
                        }
                    )
            ) {
                if (bgImageSpec != null) {
                    com.codepotro.borno.theme.ThemeImageBackgroundView(
                        spec = bgImageSpec,
                        modifier = Modifier.matchParentSize()
                    )
                }
                // Whole keyboard UI top padding: +1dp (reduced from +6dp, then +3dp).
                val topGap = 1.dp
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(top = topGap, bottom = totalBottomPadding)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        KeyboardInnerContent()
                    }
                }

                // Translator status at the very bottom of the keyboard:
                // absolute overlay in reserved space, fade in/out only —
                // appearing/disappearing never moves the keyboard/bar.
                val statusAlpha by animateFloatAsState(
                    targetValue = if (isTranslateOpen && translatorStatus.isNotEmpty()) 1f else 0f,
                    animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                    label = "translatorStatusAlpha"
                )
                if (statusAlpha > 0.01f && translatorStatus.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = totalBottomPadding + 1.dp, start = 16.dp, end = 16.dp)
                            .zIndex(90f)
                            .graphicsLayer { alpha = statusAlpha }
                            .clip(RoundedCornerShape(50))
                            .clickable(enabled = translatorStatus.startsWith("Language pack download failed")) { packRetryRequest++ }
                            .background(colorScheme.containerBackground.copy(alpha = 0.92f))
                            .border(1.dp, colorScheme.keyForeground.copy(alpha = 0.18f), RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            translatorStatus,
                            color = colorScheme.keyForeground.copy(alpha = 0.85f),
                            fontSize = 10.sp, maxLines = 1, softWrap = false,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }

                if (moreKeysOverlayAlpha > 0.005f) {
                    val isLight = colorScheme == KeyboardColorScheme.DefaultLight
                    val overlayColor = if (isLight) {
                        Color.White.copy(alpha = 0.38f)
                    } else {
                        colorScheme.containerBackground.copy(alpha = 0.45f)
                    }
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .zIndex(85f)
                            .graphicsLayer { alpha = moreKeysOverlayAlpha }
                            .background(overlayColor)
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .offset { IntOffset(activeFloatingX.roundToInt(), activeFloatingY.roundToInt()) }
                    .width(currentFloatingWidth)
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) {
                            floatingKeyboardBoundsInRoot = coords.boundsInRoot()
                        }
                    }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(elevation = 12.dp, shape = RoundedCornerShape(18.dp))
                        .border(1.2.dp, colorScheme.accentColor.copy(alpha = 0.40f), RoundedCornerShape(18.dp))
                        .clip(RoundedCornerShape(18.dp))
                        .then(
                            if (containerBgBrush != null) {
                                Modifier.background(containerBgBrush)
                            } else {
                                Modifier.background(colorScheme.containerBackground.copy(alpha = 1f))
                            }
                        )
                ) {
                    if (bgImageSpec != null) {
                        com.codepotro.borno.theme.ThemeImageBackgroundView(
                            spec = bgImageSpec,
                            modifier = Modifier.matchParentSize()
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                bottom = totalBottomPadding
                            )
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            KeyboardInnerContent()

                            FloatingMoveHandleBar(
                                isDragging = isDraggingFloating,
                                handleColor = colorScheme.keyForeground,
                                accentColor = colorScheme.accentColor,
                                onDragStart = {
                                    isDraggingFloating = true
                                },
                                onDrag = { dx, dy ->
                                    floatingDragOffset += Offset(dx, dy)
                                    val curKbRect = Rect(
                                        activeFloatingX,
                                        activeFloatingY,
                                        activeFloatingX + floatingWidthPx,
                                        activeFloatingY + keyboardSurfaceHeightPx
                                    )
                                    val hovering = landingHintBoundsInRoot?.let { dock ->
                                        dock.overlaps(curKbRect) || (curKbRect.center.y > dock.top && curKbRect.center.x in dock.left..dock.right)
                                    } ?: false
                                    if (hovering != isOverLandingZone) {
                                        if (hovering) {
                                            performHaptic(HapticFeedbackType.LongPress)
                                        }
                                        isOverLandingZone = hovering
                                    }
                                },
                                onDragEnd = {
                                    if (isOverLandingZone) {
                                        isOverLandingZone = false
                                        isDraggingFloating = false
                                        floatingDragOffset = Offset.Zero
                                        isFloating = false
                                        onFloatingModeChange?.invoke(false)
                                    } else {
                                        isDraggingFloating = false
                                        val newRatioX = if (maxFloatingX > 0f) ((activeFloatingX - floatingScreenMarginPx) / maxFloatingX).coerceIn(0f, 1f) else 0.5f
                                        val newRatioY = if (maxFloatingY > 0f) ((activeFloatingY - floatingScreenMarginPx) / maxFloatingY).coerceIn(0f, 1f) else 0.7f
                                        currentFloatingRatioX = newRatioX
                                        currentFloatingRatioY = newRatioY
                                        floatingDragOffset = Offset.Zero
                                        onFloatingPositionChange?.invoke(isLandscape, newRatioX, newRatioY)
                                    }
                                },
                                onDragCancel = {
                                    isDraggingFloating = false
                                    floatingDragOffset = Offset.Zero
                                    isOverLandingZone = false
                                }
                            )
                        }
                    }

                    if (moreKeysOverlayAlpha > 0.005f) {
                        val isLight = colorScheme == KeyboardColorScheme.DefaultLight
                        val overlayColor = if (isLight) {
                            Color.White.copy(alpha = 0.38f)
                        } else {
                            colorScheme.containerBackground.copy(alpha = 0.45f)
                        }
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .zIndex(85f)
                                .graphicsLayer { alpha = moreKeysOverlayAlpha }
                                .background(overlayColor)
                        )
                    }
                }

                FloatingCornerResizers(
                    currentWidth = currentFloatingWidth,
                    currentHeightScale = currentFloatingHeightScale,
                    minWidth = 240.dp,
                    maxWidth = with(density) { (rootWidthPx - (floatingScreenMarginPx * 2)).coerceAtLeast(240.dp.toPx()).toDp() },
                    accentColor = colorScheme.accentColor,
                    onSizeChange = { newW, newHScale ->
                        currentFloatingWidth = newW
                        currentFloatingHeightScale = newHScale
                    },
                    onCommitSize = { newW, newHScale ->
                        currentFloatingWidth = newW
                        currentFloatingHeightScale = newHScale
                        onFloatingSizeChange?.invoke(isLandscape, newW.value, newHScale)
                    },
                    modifier = Modifier.matchParentSize()
                )
            }

            FloatingLandingHintRect(
                isVisible = isFloating && isDraggingFloating,
                isHovered = isOverLandingZone,
                accentColor = colorScheme.accentColor,
                onBoundsChanged = { landingHintBoundsInRoot = it },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        // 1. Guideline overlay for sliding symbol input (in outer Box matching rootCoordinates)
        QuickSymbolDragOverlay(
            state = quickDragState,
            isMoreKeysOpen = moreKeysState != null,
            scaleFactor = scaleFactor,
            keyboardWidthPx = if (rootWidthPx > 0f) rootWidthPx else 1080f,
            modifier = Modifier
                .matchParentSize()
                .zIndex(95f)
        )

        // 2. Borno Keyboard rounded pill MoreKeys floating popup
        MoreKeysPopup(
            state = moreKeysState,
            selectedIndexProvider = { selectedMoreKeyIndex },
            keyboardWidthPx = effectiveKeyboardWidthPx,
            keyboardLeftPx = keyboardLeftPx,
            keyboardRightPx = keyboardRightPx,
            scaleFactor = scaleFactor,
            modifier = Modifier.zIndex(100f)
        )

        // 3. Live Keyboard Resizer Overlay (Borno Keyboard 4-way drag handles)
        if (!isFloating && isResizerOpen) {
            LiveResizerOverlay(
                dragRowHeight = dragRowHeight,
                dragChinPadding = dragChinPadding,
                dragHorizontalMargin = dragHorizontalMargin,
                rectHeight = dragKeyboardHeight,
                rectBottomPadding = dragBottomPadding,
                oneHandedStart = oneHandedStart,
                oneHandedEnd = oneHandedEnd,
                baseRowHeight = activeBaseRowHeight,
                effectiveNavBarBottom = effectiveNavBarBottom,
                onDragRowHeightChange = { dragRowHeight = it },
                onDragChinPaddingChange = { dragChinPadding = it },
                onDragHorizontalMarginChange = { dragHorizontalMargin = it },
                onCommitDrag = {
                    keyRowHeight = dragRowHeight
                    chinPadding = dragChinPadding
                    horizontalMargin = dragHorizontalMargin
                },
                onReset = {
                    val defaultChin = if (isLandscape) 8.dp else 22.dp
                    // Saved scale 1.0 still renders through the
                    // Settings row-height factor, so the reset
                    // preview must include it or the keyboard
                    // jumps taller on the prefs echo.
                    val resetRowHeight =
                        activeBaseRowHeight * rowHeightScale.coerceIn(0.7f, 1.2f)
                    dragRowHeight = resetRowHeight
                    dragChinPadding = defaultChin
                    dragHorizontalMargin = 0.dp
                    keyRowHeight = resetRowHeight
                    chinPadding = defaultChin
                    horizontalMargin = 0.dp
                    onResizerValuesChange?.invoke(
                        isLandscape,
                        1.0f,
                        defaultChin.value,
                        0f
                    )
                },
                onDone = {
                    keyRowHeight = dragRowHeight
                    chinPadding = dragChinPadding
                    horizontalMargin = dragHorizontalMargin
                    // dragRowHeight already includes the Settings
                    // row-height factor; divide it back out or
                    // Done (even without dragging) absorbs it into
                    // heightScale and the echo applies it twice,
                    // compounding on every resizer use.
                    val rowFactor = rowHeightScale.coerceIn(0.7f, 1.2f)
                    val scale = (dragRowHeight.value / ((if (activeBaseRowHeight.value > 0f) activeBaseRowHeight.value else 61f) * rowFactor)).coerceIn(0.6f, 1.5f)
                    onResizerValuesChange?.invoke(
                        isLandscape,
                        scale,
                        dragChinPadding.value,
                        dragHorizontalMargin.value
                    )
                    isResizerOpen = false
                },
                onCancel = {
                    dragRowHeight = savedRowHeight
                    dragChinPadding = savedChinPadding
                    dragHorizontalMargin = savedHorizontalMargin
                    keyRowHeight = savedRowHeight
                    chinPadding = savedChinPadding
                    horizontalMargin = savedHorizontalMargin
                    isResizerOpen = false
                },
                modifier = Modifier
                    .matchParentSize()
                    .zIndex(80f)
            )
        }

        // 4. Single-colored Gesture Trail Overlay with smooth fade-out
        if (isEffectiveGestureTypingEnabled && showGestureTrail) {
            val active = gestureTrail
            val fading = fadingTrail
            val currentAlpha = if (active.isNotEmpty()) 1f else trailFadeAlpha.value
            val currentTrail = if (active.isNotEmpty()) active else fading
            if (currentTrail.size >= 2 && currentAlpha > 0f) {
                GestureTrailOverlay(
                    trail = currentTrail,
                    accentColor = colorScheme.accentColor,
                    fadeAlpha = currentAlpha,
                    modifier = Modifier.matchParentSize()
                )
            }
        }

        // 5. Spacebar Layout Slider Floating Popup Overlay
        if (isSpacebarSwiping && effectiveLayoutList.size > 1) {
            val spaceKeyCoords = run {
                for (r in keyboardRows.indices) {
                    val row = keyboardRows[r]
                    for (c in row.keys.indices) {
                        if (row.keys[c].type == KeyType.SPACE) {
                            return@run cellCoordinatesMap.get((r shl 16) or (c and 0xFFFF))
                        }
                    }
                }
                null
            }
            SpacebarLayoutSliderOverlay(
                activeLayouts = effectiveLayoutList,
                currentIndex = currentLayoutIndex,
                swipeDeltaX = spacebarSwipeDeltaX,
                commitThresholdPx = commitThresholdPx,
                spaceKeyCoords = spaceKeyCoords,
                rootCoordinates = rootCoordinates,
                scaleFactor = scaleFactor,
                totalBottomPadding = totalBottomPadding,
                keyRowHeight = bottomRowHeight,
                keyboardLeftPx = keyboardLeftPx,
                keyboardRightPx = keyboardRightPx,
                modifier = Modifier.zIndex(90f)
            )
        }

        // 6. Language Selection Modal Dialog (Long-press on globe key)
        if (isLanguagePickerOpen) {
            val globeKeyCoords = run {
                for (r in keyboardRows.indices) {
                    val row = keyboardRows[r]
                    for (c in row.keys.indices) {
                        val k = row.keys[c]
                        if (k.type == KeyType.SWITCH_LANGUAGE || k.type == KeyType.EMOJI) {
                            return@run cellCoordinatesMap.get((r shl 16) or (c and 0xFFFF))
                        }
                    }
                }
                null
            }

            val keyboardSurfaceHeightDp = remember(committedKeyboardHeight, totalBottomPadding) {
                committedKeyboardHeight + totalBottomPadding
            }

            val (globeBottomOffsetDp, horizontalOffsetDp, maxDialogHeightDp) = remember(
                globeKeyCoords,
                rootCoordinates,
                popupHeadroomDp,
                bottomRowHeight,
                totalBottomPadding,
                keyboardSurfaceHeightDp,
                keyboardLeftPx,
                keyboardRightPx,
                rootWidthPx,
                oneHandedSide,
                isLandscape
            ) {
                val rCoords = rootCoordinates
                val globeBounds = if (globeKeyCoords != null && globeKeyCoords.isAttached &&
                    rCoords != null && rCoords.isAttached) {
                    try {
                        rCoords.localBoundingBoxOf(globeKeyCoords)
                    } catch (_: Exception) {
                        null
                    }
                } else null

                val bottomOffset = if (globeBounds != null) {
                    val rootHeightPx = rCoords?.size?.height?.toFloat() ?: 0f
                    val spaceFromBottomPx = (rootHeightPx - globeBounds.top).coerceAtLeast(0f)
                    with(density) { spaceFromBottomPx.toDp() } + 4.dp
                } else {
                    bottomRowHeight + totalBottomPadding + 4.dp
                }

                val hOffset = if (oneHandedSide != "OFF" && rootWidthPx > 0f) {
                    val activeCenterX = keyboardLeftPx + (keyboardRightPx - keyboardLeftPx) / 2f
                    val rootCenterX = rootWidthPx / 2f
                    with(density) { (activeCenterX - rootCenterX).toDp() }
                } else {
                    0.dp
                }

                val maxAllowedHeight = (keyboardSurfaceHeightDp - bottomOffset - 4.dp).coerceAtLeast(160.dp)
                Triple(bottomOffset, hOffset, maxAllowedHeight)
            }

            LanguageSelectionDialog(
                currentLayoutId = activeAlphaLayoutId,
                enabledLayoutIds = effectiveLayoutList,
                onSelectLayout = { selectedId ->
                    isLanguagePickerOpen = false
                    onSwitchToLayout(selectedId)
                },
                onMoreLayouts = {
                    isLanguagePickerOpen = false
                    isToolsDrawerOpen = false
                    isToolbarOptionsVisible = false
                    onOpenLanguagesSettings()
                },
                onOtherKeyboards = {
                    isLanguagePickerOpen = false
                    onOpenInputMethodPicker()
                },
                onDismiss = { isLanguagePickerOpen = false },
                bottomOffsetDp = globeBottomOffsetDp,
                horizontalOffsetDp = horizontalOffsetDp,
                maxAvailableHeightDp = maxDialogHeightDp,
                modifier = Modifier
                    .padding(top = popupHeadroomDp)
                    .matchParentSize()
            )
        }

        // 7. Suggestion Long-Press Action Dialog (Set/Edit Mapping & Remove Word for learned words)
        if (longPressedCandidateTarget != null) {
            val candidate = longPressedCandidateTarget!!
            SuggestionLongPressDialog(
                word = candidate.text,
                isLearned = candidate.isLearned,
                hasMapping = isEditingExistingMapping,
                onSetMapping = {
                    onSetMapping(candidate.text)
                    longPressedCandidateTarget = null
                    performHaptic(HapticFeedbackType.LongPress)
                },
                onRemoveWord = {
                    onUnlearnWord(candidate.text)
                    longPressedCandidateTarget = null
                    performHaptic(HapticFeedbackType.LongPress)
                },
                onDismiss = { longPressedCandidateTarget = null },
                modifier = Modifier
                    .padding(top = popupHeadroomDp)
                    .matchParentSize()
            )
        }

        // 8. One-Handed Mode Side Control Bar (Padding Adjuster '=', Expand, and Direction '<' / '>')
        if (!isFloating && oneHandedSide != "OFF") {
            OneHandedSideBar(
                oneHandedSide = oneHandedSide,
                sideWidth = oneHandedSideWidth.dp,
                vibrationEnabled = vibrationEnabled,
                onAdjustPaddingDelta = { deltaPx ->
                    val deltaDp = deltaPx / density.density
                    if (oneHandedSide == "LEFT") {
                        oneHandedSideWidth = (oneHandedSideWidth - deltaDp).coerceIn(48f, 130f)
                    } else {
                        oneHandedSideWidth = (oneHandedSideWidth + deltaDp).coerceIn(48f, 130f)
                    }
                },
                onCyclePaddingPreset = {
                    oneHandedSideWidth = when {
                        oneHandedSideWidth < 62f -> 76f
                        oneHandedSideWidth < 86f -> 100f
                        else -> 56f
                    }
                },
                onExpand = {
                    oneHandedSide = "OFF"
                    onOneHandedModeChange?.invoke("OFF")
                },
                onSwitchDirection = {
                    val nextSide = if (oneHandedSide == "LEFT") "RIGHT" else "LEFT"
                    oneHandedSide = nextSide
                    onOneHandedModeChange?.invoke(nextSide)
                },
                modifier = Modifier
                    .padding(top = popupHeadroomDp)
                    .height(committedKeyboardHeight)
                    .align(if (oneHandedSide == "LEFT") Alignment.TopEnd else Alignment.TopStart)
            )
        }
    }
}

/**
 * Floating rounded pill overlay displayed when swiping horizontally on the spacebar
 * to slide through active keyboard layouts. Displays a single layout name at a time,
 * smoothly translating in 1:1 direct tracking with the thumb swipe, with clear commitment
 * threshold and gentle rubber-band clamping.
 */
@Composable
fun SpacebarLayoutSliderOverlay(
    activeLayouts: List<String>,
    currentIndex: Int,
    swipeDeltaX: Float,
    commitThresholdPx: Float,
    spaceKeyCoords: LayoutCoordinates? = null,
    rootCoordinates: LayoutCoordinates? = null,
    scaleFactor: Float = 1.0f,
    totalBottomPadding: Dp = 8.dp,
    keyRowHeight: Dp = 61.dp,
    keyboardLeftPx: Float = 0f,
    keyboardRightPx: Float = 0f,
    modifier: Modifier = Modifier
) {
    val colorScheme = KiebordTheme.colorScheme
    val density = LocalDensity.current
    val n = activeLayouts.size
    if (n <= 1) return

    // Exact spacebar bounds in root coordinates
    val (anchorCenterX, anchorTopY, spaceWidthPx) = if (spaceKeyCoords != null && spaceKeyCoords.isAttached &&
        rootCoordinates != null && rootCoordinates.isAttached) {
        try {
            val spaceBounds = rootCoordinates.localBoundingBoxOf(spaceKeyCoords)
            Triple(spaceBounds.center.x, spaceBounds.top, spaceBounds.width)
        } catch (_: Exception) {
            val fallbackRootHeight = rootCoordinates?.size?.height?.toFloat() ?: 0f
            val spaceTop = fallbackRootHeight - with(density) { (totalBottomPadding + keyRowHeight).toPx() }
            val fallbackWidth = (keyboardRightPx - keyboardLeftPx) * 0.55f
            Triple(keyboardLeftPx + (keyboardRightPx - keyboardLeftPx) / 2f, spaceTop, fallbackWidth)
        }
    } else {
        val fallbackRootHeight = rootCoordinates?.size?.height?.toFloat() ?: 0f
        val spaceTop = fallbackRootHeight - with(density) { (totalBottomPadding + keyRowHeight).toPx() }
        val fallbackWidth = (keyboardRightPx - keyboardLeftPx) * 0.55f
        Triple(keyboardLeftPx + (keyboardRightPx - keyboardLeftPx) / 2f, spaceTop, fallbackWidth)
    }

    // Balanced pill dimensions: at least the width of the spacebar itself
    val spaceWidthDp = with(density) { spaceWidthPx.toDp() }
    val maxAllowedWidthDp = with(density) { (keyboardRightPx - keyboardLeftPx - 16f).toDp() }
    val popupWidth = maxOf(spaceWidthDp, (180 * scaleFactor).dp).coerceAtMost(maxAllowedWidthDp)
    val popupHeight = (46 * scaleFactor).coerceIn(42f, 52f).dp
    val defaultGapDp = (12 * scaleFactor).coerceIn(8f, 16f).dp

    val popupWidthPx = with(density) { popupWidth.toPx() }
    val popupHeightPx = with(density) { popupHeight.toPx() }
    val defaultGapPx = with(density) { defaultGapDp.toPx() }

    val slotPx = with(density) { (popupWidth * 0.5f).toPx() }

    val absDelta = Math.abs(swipeDeltaX)
    val clampedAbs = if (absDelta <= slotPx) {
        absDelta
    } else {
        slotPx + (absDelta - slotPx) * 0.22f
    }
    val signedOffset = if (swipeDeltaX >= 0f) clampedAbs else -clampedAbs
    val isCommitted = absDelta >= commitThresholdPx

    val leftIndex = (currentIndex + 1) % n
    val centerIndex = currentIndex
    val rightIndex = (currentIndex - 1 + n) % n

    val leftTranslationX = -slotPx + signedOffset
    val centerTranslationX = signedOffset
    val rightTranslationX = slotPx + signedOffset

    val targetIndex = when {
        swipeDeltaX >= commitThresholdPx -> leftIndex
        swipeDeltaX <= -commitThresholdPx -> rightIndex
        else -> centerIndex
    }

    // Position popup so its bottom edge is exactly `defaultGapPx` (12dp) above the spacebar's top edge
    // This gives the exact same offset from the touch point as standard key popups
    val minTopPx = with(density) { 6.dp.toPx() }
    val idealTopPx = anchorTopY - defaultGapPx - popupHeightPx
    val clampedTopPx = if (idealTopPx < minTopPx) minTopPx else idealTopPx

    // Horizontally center above spacebar, clamped within keyboard bounds
    val marginPx = with(density) { 6.dp.toPx() }
    val minLeftPx = keyboardLeftPx + marginPx
    val maxLeftPx = (keyboardRightPx - popupWidthPx - marginPx).coerceAtLeast(minLeftPx)
    val idealLeftPx = anchorCenterX - (popupWidthPx / 2f)
    val clampedLeftPx = idealLeftPx.coerceIn(minLeftPx, maxLeftPx)

    val popupBg = colorScheme.moreKeysBackground
    val isDarkPopup = ThemeColorUtils.isColorDark(popupBg)
    val candidateColor = when {
        colorScheme.accentColor != Color.Unspecified -> colorScheme.accentColor
        colorScheme.shiftActiveColor != Color.Unspecified -> colorScheme.shiftActiveColor
        else -> colorScheme.keyForeground
    }
    val activeLabelColor = ThemeColorUtils.adjustContrast(
        color = candidateColor,
        background = popupBg,
        minContrast = 2.8f
    )
    val pillShape = RoundedCornerShape(percent = 50)

    Box(
        modifier = modifier
            .offset { IntOffset(clampedLeftPx.roundToInt(), clampedTopPx.roundToInt()) }
            .wrapContentSize()
    ) {
        Row(
            modifier = Modifier
                .requiredSize(width = popupWidth, height = popupHeight)
                .shadow(
                    elevation = (4 * scaleFactor).dp,
                    shape = pillShape,
                    clip = false,
                    ambientColor = Color(0x38000000),
                    spotColor = Color(0x30000000)
                )
                .clip(pillShape)
                .background(popupBg)
                .border(
                    width = 1.dp,
                    color = if (isCommitted) activeLabelColor else (if (isDarkPopup) Color(0x33FFFFFF) else Color(0x1F000000)),
                    shape = pillShape
                )
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                contentDescription = null,
                tint = if (swipeDeltaX <= -commitThresholdPx) {
                    activeLabelColor
                } else {
                    colorScheme.keyForeground.copy(alpha = 0.35f)
                },
                modifier = Modifier.size(18.dp)
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clipToBounds(),
                contentAlignment = Alignment.Center
            ) {
                // Item incoming from left (selected when swiping right)
                val leftName = PredefinedLayouts.displayName(activeLayouts[leftIndex])
                val leftDist = Math.abs(leftTranslationX)
                val leftProgress = (leftDist / slotPx).coerceIn(0f, 1f)
                val leftAlpha = (1f - leftProgress * 0.75f).coerceIn(0.15f, 1f)
                val leftScale = (1f - leftProgress * 0.12f).coerceIn(0.88f, 1f)
                val isLeftTarget = targetIndex == leftIndex
                Text(
                    text = leftName,
                    color = if (isLeftTarget) activeLabelColor else colorScheme.keyForeground.copy(alpha = 0.75f),
                    fontSize = (15.5f * scaleFactor).coerceIn(14f, 18f).sp,
                    fontWeight = if (isLeftTarget) FontWeight.SemiBold else FontWeight.Normal,
                    fontFamily = KiebordTheme.fontFamily,
                    maxLines = 1,
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = leftTranslationX
                            alpha = leftAlpha
                            scaleX = leftScale
                            scaleY = leftScale
                        }
                )

                // Current center item
                val centerName = PredefinedLayouts.displayName(activeLayouts[centerIndex])
                val centerDist = Math.abs(centerTranslationX)
                val centerProgress = (centerDist / slotPx).coerceIn(0f, 1f)
                val centerAlpha = (1f - centerProgress * 0.75f).coerceIn(0.15f, 1f)
                val centerScale = (1f - centerProgress * 0.12f).coerceIn(0.88f, 1f)
                val isCenterTarget = targetIndex == centerIndex
                Text(
                    text = centerName,
                    color = if (isCenterTarget) activeLabelColor else colorScheme.keyForeground.copy(alpha = 0.75f),
                    fontSize = (15.5f * scaleFactor).coerceIn(14f, 18f).sp,
                    fontWeight = if (isCenterTarget) FontWeight.SemiBold else FontWeight.Normal,
                    fontFamily = KiebordTheme.fontFamily,
                    maxLines = 1,
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = centerTranslationX
                            alpha = centerAlpha
                            scaleX = centerScale
                            scaleY = centerScale
                        }
                )

                // Item incoming from right (selected when swiping left)
                val rightName = PredefinedLayouts.displayName(activeLayouts[rightIndex])
                val rightDist = Math.abs(rightTranslationX)
                val rightProgress = (rightDist / slotPx).coerceIn(0f, 1f)
                val rightAlpha = (1f - rightProgress * 0.75f).coerceIn(0.15f, 1f)
                val rightScale = (1f - rightProgress * 0.12f).coerceIn(0.88f, 1f)
                val isRightTarget = targetIndex == rightIndex
                Text(
                    text = rightName,
                    color = if (isRightTarget) activeLabelColor else colorScheme.keyForeground.copy(alpha = 0.75f),
                    fontSize = (15.5f * scaleFactor).coerceIn(14f, 18f).sp,
                    fontWeight = if (isRightTarget) FontWeight.SemiBold else FontWeight.Normal,
                    fontFamily = KiebordTheme.fontFamily,
                    maxLines = 1,
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = rightTranslationX
                            alpha = rightAlpha
                            scaleX = rightScale
                            scaleY = rightScale
                        }
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = if (swipeDeltaX >= commitThresholdPx) {
                    activeLabelColor
                } else {
                    colorScheme.keyForeground.copy(alpha = 0.35f)
                },
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Single-colored, smoothly tapering and fading gesture trail overlay.
 * Renders an ink-ribbon comet trailing the fingertip that dynamically evaporates at the tail.
 */
@Composable
fun GestureTrailOverlay(
    trail: List<Offset>,
    accentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    fadeAlpha: Float = 1f
) {
    if (trail.size < 2 || fadeAlpha <= 0f) return

    val maxTrailDistance = with(LocalDensity.current) { 220.dp.toPx() }
    val baseHeadWidthPx = with(LocalDensity.current) { 9.dp.toPx() }
    val baseTailWidthPx = with(LocalDensity.current) { 1.5.dp.toPx() }

    val headWidthPx = baseHeadWidthPx * (0.35f + 0.65f * fadeAlpha)
    val tailWidthPx = baseTailWidthPx * (0.35f + 0.65f * fadeAlpha)
    val visiblePoints = remember { ArrayList<Offset>(64) }

    androidx.compose.foundation.Canvas(modifier = modifier) {
        // Collect visible trailing points backwards from current fingertip up to maxTrailDistance
        visiblePoints.clear()
        visiblePoints.add(trail.last())
        var accumulatedDist = 0f

        for (i in trail.size - 1 downTo 1) {
            val pHead = trail[i]
            val pPrev = trail[i - 1]
            val segDist = (pHead - pPrev).getDistance()
            if (accumulatedDist + segDist <= maxTrailDistance) {
                accumulatedDist += segDist
                visiblePoints.add(pPrev)
            } else {
                // Interpolate cutoff point to smoothly terminate the tail
                val remaining = maxTrailDistance - accumulatedDist
                if (remaining > 0f && segDist > 0f) {
                    val ratio = remaining / segDist
                    val cutoff = Offset(
                        pHead.x + (pPrev.x - pHead.x) * ratio,
                        pHead.y + (pPrev.y - pHead.y) * ratio
                    )
                    visiblePoints.add(cutoff)
                }
                break
            }
        }

        if (visiblePoints.size < 2) {
            visiblePoints.clear()
            visiblePoints.add(trail.last())
            visiblePoints.add(trail[trail.size - 2])
        }

        // visiblePoints was collected [head -> tail]. Index from n - 1 downTo 1 to draw [tail -> head]
        val n = visiblePoints.size

        // Draw single-colored ribbon tapering quadratically from tail to head
        for (step in 0 until n - 1) {
            val p0 = visiblePoints[n - 1 - step]
            val p1 = visiblePoints[n - 2 - step]
            val progress = (step + 1).toFloat() / (n - 1).toFloat()
            // Quadratic easing gives that slender comet tail and rounded fingertip
            val widthFactor = progress * progress
            val strokeWidth = tailWidthPx + widthFactor * (headWidthPx - tailWidthPx)
            val alpha = (0.08f + progress * 0.77f) * fadeAlpha

            drawLine(
                color = accentColor.copy(alpha = alpha),
                start = p0,
                end = p1,
                strokeWidth = strokeWidth,
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )
        }

        // Smooth rounded fingertip at the head
        val headPoint = visiblePoints[0]
        drawCircle(
            color = accentColor.copy(alpha = 0.85f * fadeAlpha),
            radius = headWidthPx / 2f,
            center = headPoint
        )
    }
}


/**
 * "Speak now" bar above the keyboard.
 * Back (stop voice) | language label (tap: BN/EN) | provider icon | status | mic.
 */
@Composable
private fun SpeakNowBar(
    statusText: String,
    errorStatus: String = "",
    provider: String = "",
    providerState: String = "idle",
    colorScheme: KeyboardColorScheme,
    modifier: Modifier = Modifier,
    languageLabel: String,
    onBack: () -> Unit,
    onLanguageTap: () -> Unit,
    onMic: () -> Unit,
    onProviderTap: () -> Unit = {},
    providerChoice: String = "ondevice",
    onProviderChoose: (String) -> Unit = {}
) {
    Row(
        modifier = modifier
            .background(colorScheme.effectiveToolbarBackground)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape)
                .background(colorScheme.keyBackground)
                .clickable { onBack() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.AutoMirrored.Outlined.ArrowBack, "Stop voice typing",
                tint = colorScheme.effectiveToolbarForeground, modifier = Modifier.size(20.dp)
            )
        }
        Box(
            Modifier.width(38.dp).height(40.dp).clip(RoundedCornerShape(50))
                .background(colorScheme.keyBackground)
                .clickable { onLanguageTap() },
            contentAlignment = Alignment.Center
        ) {
            Text(languageLabel, color = colorScheme.effectiveToolbarForeground, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        // Provider logo next to language button (user screenshot
        // 2026-12-11): same adaptive circle as back/BN buttons,
        // logo centred inside, animates while working; only an
        // error changes it (amber "!" in the same circle).
        if (provider == "gemini" || provider == "groq" || provider == "ondevice") {
            VoiceProviderIcon(
                provider = provider,
                state = providerState,
                fg = colorScheme.effectiveToolbarForeground,
                circleBackground = colorScheme.keyBackground,
                popupBackground = colorScheme.effectiveToolbarBackground,
                onTap = onProviderTap,
                choice = providerChoice,
                onChoose = onProviderChoose
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                statusText,
                color = colorScheme.effectiveToolbarForeground,
                fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                textAlign = TextAlign.Center
            )
            // Error/quota status: small line below "Speak now" (user-approved design),
            // same bar height, no layout/animation change.
            if (errorStatus.isNotEmpty()) {
                Text(
                    errorStatus,
                    color = colorScheme.effectiveToolbarForeground.copy(alpha = 0.75f),
                    fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
        Box(
            Modifier.padding(end = 4.dp).size(34.dp).clip(CircleShape)
                .background(colorScheme.accentColor)
                .clickable { onMic() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_mic),
                contentDescription = "Pause voice typing",
                tint = Color.White, modifier = Modifier.size(20.dp)
            )
        }
    }
}



/**
 * Voice-bar provider logo (user 2026-12-11): same 40dp adaptive
 * circle as the back/BN buttons (keyBackground follows the
 * theme), provider logo centred inside at 20dp. Working =
 * logo pulse + slow rotate in the middle of the circle
 * (on-device outline pulses without rotating). Only an error
 * changes the mark: amber "!" in the same adaptive circle.
 * Done/idle show the plain logo — no green flash.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VoiceProviderIcon(
    provider: String, state: String, fg: Color, circleBackground: Color,
    popupBackground: Color = circleBackground,
    onTap: () -> Unit = {},
    choice: String = "ondevice",
    onChoose: (String) -> Unit = {}
) {
    // Normally ONE logo circle (user design 2026-12-12).
    // Long-press reveals the other two provider logos side by
    // side in their own round circles above; tapping one
    // selects it and the choice persists. Tap (no long-press)
    // still re-checks punctuation, unchanged.
    var showChoices by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    Box(contentAlignment = Alignment.Center) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(circleBackground)
            .combinedClickable(
                onClickLabel = "Re-check punctuation",
                onLongClickLabel = "Choose voice provider",
                role = androidx.compose.ui.semantics.Role.Button,
                onClick = { onTap() },
                onLongClick = { showChoices = true }
            ),
        contentAlignment = Alignment.Center
    ) {
        when (state) {
            "working" -> {
                val transition = rememberInfiniteTransition(label = "voiceProviderPulse")
                val pulse by transition.animateFloat(
                    initialValue = 0.85f, targetValue = 1.15f,
                    animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
                    label = "voiceProviderScale"
                )
                val spin by transition.animateFloat(
                    initialValue = 0f, targetValue = 90f,
                    animationSpec = infiniteRepeatable(tween(2400), RepeatMode.Restart),
                    label = "voiceProviderSpin"
                )
                Canvas(Modifier.size(20.dp).graphicsLayer {
                    scaleX = pulse; scaleY = pulse
                    rotationZ = if (provider == "ondevice") 0f else spin
                    alpha = 0.65f + (pulse - 0.85f) / 0.30f * 0.35f
                }) { drawVoiceProviderIcon(provider, fg, null) }
            }
            "error" -> {
                val pop = remember(provider) { Animatable(0.6f) }
                LaunchedEffect(provider) {
                    pop.animateTo(1.15f, tween(180)); pop.animateTo(1f, tween(160))
                }
                Text(
                    "!", color = Color(0xFFF9AB00), fontSize = 20.sp,
                    lineHeight = 20.sp, textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.graphicsLayer {
                        scaleX = pop.value; scaleY = pop.value
                    }
                )
            }
            else -> Canvas(Modifier.size(20.dp)) {
                drawVoiceProviderIcon(provider, fg, null)
            }
        }
    }
    if (showChoices) {
        val others = listOf("gemini", "groq", "ondevice")
            .filter { it != choice }
        // Geometry (alignment fix 2026-12-12): popup is
        // 6 padding + 40 circle + 6 gap + 40 circle + 6
        // padding = 98dp wide, 52dp tall. Centre it on the
        // 40dp anchor: x = (40 - 98) / 2 = -29dp (was -24dp,
        // 6dp right of centre). y leaves a 6dp gap above the
        // anchor: -(52 + 6) = -58dp (was -52dp, touching).
        Popup(
            alignment = Alignment.TopStart,
            offset = IntOffset(
                x = with(density) { (-29).dp.roundToPx() },
                y = with(density) { (-58).dp.roundToPx() }
            ),
            onDismissRequest = { showChoices = false },
            properties = PopupProperties(focusable = true)
        ) {
            // Slide in beautifully (user 2026-12-12): the two
            // choice circles rise from the logo button and
            // settle, one short ease-out, no spring.
            val slide = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                slide.animateTo(
                    1f,
                    tween(200, easing = FastOutSlowInEasing)
                )
            }
            Row(
                // Same 6dp as the edge padding and the bar's
                // own spacing, so gaps look uniform.
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .graphicsLayer {
                        translationY = (1f - slide.value) *
                            with(density) { 14.dp.toPx() }
                        val scale = 0.85f + slide.value * 0.15f
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .shadow(8.dp, RoundedCornerShape(50))
                    .clip(RoundedCornerShape(50))
                    // Toolbar colour behind, key colour circles
                    // on top — same pairing as the bar itself.
                    // (Both were circleBackground, so the round
                    // circles were invisible inside the pill.)
                    .background(popupBackground)
                    .padding(6.dp)
            ) {
                others.forEach { option ->
                    Box(
                        Modifier.size(40.dp).clip(CircleShape)
                            .background(circleBackground)
                            .clickable(
                                onClickLabel = when (option) {
                                    "gemini" -> "Use Gemini"
                                    "groq" -> "Use Groq"
                                    else -> "Use on-device model"
                                },
                                role = androidx.compose.ui.semantics.Role.Button
                            ) {
                                showChoices = false
                                onChoose(option)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(Modifier.size(20.dp)) {
                            drawVoiceProviderIcon(option, fg, null)
                        }
                    }
                }
            }
        }
    }
    }
}

/** [override] recolours the whole glyph if ever needed. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawVoiceProviderIcon(
    provider: String, fg: Color, override: Color?
) {
    if (provider == "ondevice") {
        val color = override ?: fg
        val w = size.width * 0.62f; val h = size.height * 0.92f
        drawRoundRect(color,
            topLeft = Offset((size.width - w) / 2f, (size.height - h) / 2f),
            size = Size(w, h), cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.22f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(size.minDimension * 0.09f))
        drawCircle(color, size.minDimension * 0.055f,
            Offset(center.x, size.height * 0.82f))
    } else if (provider == "groq") {
        val color = override ?: Color(0xFFF55036)
        val r = size.minDimension / 2f
        drawArc(color, -40f, 300f, false,
            topLeft = Offset(center.x - r * 0.76f, center.y - r * 0.76f),
            size = Size(r * 1.52f, r * 1.52f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(r * 0.30f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        drawArc(color, 120f, 260f, false,
            topLeft = Offset(center.x - r * 0.40f, center.y - r * 0.40f),
            size = Size(r * 0.80f, r * 0.80f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(r * 0.26f, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        drawCircle(color, r * 0.16f, center)
    } else {
        val sz = size.minDimension; val c = sz / 2f; val inner = sz * 0.16f
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(c, 0f)
            quadraticBezierTo(c + inner, c - inner, sz, c)
            quadraticBezierTo(c + inner, c + inner, c, sz)
            quadraticBezierTo(c - inner, c + inner, 0f, c)
            quadraticBezierTo(c - inner, c - inner, c, 0f)
            close()
        }
        if (override != null) drawPath(path, override)
        else drawPath(path, brush = Brush.linearGradient(
            listOf(Color(0xFF4285F4), Color(0xFF9B72CB), Color(0xFFD96570))))
    }
}

@Composable
private fun VoiceTypingCenterBar(
    statusText: String,
    scaleFactor: Float,
    colorScheme: KeyboardColorScheme,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "VoiceDots")
    val dotScale by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "DotScale"
    )

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        // Fixed-width indicator container so pulsating dots never shift the text
        Box(
            modifier = Modifier.width((30 * scaleFactor).dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy((4 * scaleFactor).dp)
            ) {
                Box(
                    modifier = Modifier
                        .size((6 * scaleFactor).dp)
                        .graphicsLayer {
                            scaleX = dotScale
                            scaleY = dotScale
                        }
                        .clip(CircleShape)
                        .background(colorScheme.accentColor)
                )
                Box(
                    modifier = Modifier
                        .size((8 * scaleFactor).dp)
                        .graphicsLayer {
                            val s = 2.05f - dotScale
                            scaleX = s
                            scaleY = s
                        }
                        .clip(CircleShape)
                        .background(colorScheme.accentColor)
                )
                Box(
                    modifier = Modifier
                        .size((6 * scaleFactor).dp)
                        .graphicsLayer {
                            scaleX = dotScale
                            scaleY = dotScale
                        }
                        .clip(CircleShape)
                        .background(colorScheme.accentColor)
                )
            }
        }

        Spacer(modifier = Modifier.width((8 * scaleFactor).dp))

        // Stable text container so text start position remains identical
        Box(
            modifier = Modifier.widthIn(min = (100 * scaleFactor).dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = statusText,
                color = colorScheme.accentColor,
                fontSize = (15 * scaleFactor).coerceIn(12f, 17f).sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun NumberPadExtendedLayout(
    keyboardRows: List<KeyRow>,
    layoutId: String = "",
    numberUpperRowHeight: Dp,
    bottomRowHeight: Dp,
    scaleFactor: Float,
    areKeysInteractive: Boolean,
    colorScheme: KeyboardColorScheme,
    showKeyBorders: Boolean,
    showKeyShadows: Boolean,
    showSecondaryKeys: Boolean,
    showKeyPopups: Boolean,
    actionKeyVisual: ActionKeyVisual,
    longPressDelayMs: Long,
    handleKeyPress: (KeyDef) -> Unit,
    handleKeyTapUnified: (KeyDef) -> Unit,
    onKeyLongPress: (KeyDef) -> Unit,
    onDeleteSwipeMove: (Float) -> Unit,
    onDeleteSwipeEnd: () -> Unit,
    onDeleteSwipeCancel: () -> Unit,
    onDeleteLongPressEnd: () -> Unit = {},
    fastDeleteEnabled: Boolean = false,
    selectiveDeleteEnabled: Boolean = true,
    onFastDelete: () -> Unit = {},
    handleShowMoreKeys: (KeyDef, LayoutCoordinates) -> Unit,
    handleMoreKeysHover: (LayoutCoordinates, Offset) -> Unit = { _, _ -> },
    handleMoreKeysCommit: () -> Unit = {},
    handlePointerCancel: () -> Unit = {}
) {
    val extendedOperators = remember { listOf("+", "-", "*", "/", "(", ")", "#") }
    val opScrollState = rememberScrollState()
    val topRowsHeight = numberUpperRowHeight * 3
    val scrollbarColor = colorScheme.accentColor.takeIf { it != Color.Unspecified } ?: colorScheme.keyForeground

    val fontScaleFactor = scaleFactor.coerceAtMost(1.0f)
    val horizontalPadding = (2.8f * fontScaleFactor).coerceIn(1.2f, 3.2f).dp
    val verticalPadding = (4.2f * scaleFactor).coerceIn(1.5f, 6.0f).dp

    val sampleKeyDef = remember { KeyDef(label = "+", type = KeyType.CHARACTER) }
    val baseVisual = colorScheme.resolveKeycapVisual(
        rowIndex = 0,
        keyIndex = 0,
        key = sampleKeyDef,
        isPressed = false,
        showKeyBorders = showKeyBorders,
        showKeyShadows = showKeyShadows,
        scaleFactor = scaleFactor
    )
    val baseVisualPressed = colorScheme.resolveKeycapVisual(
        rowIndex = 0,
        keyIndex = 0,
        key = sampleKeyDef,
        isPressed = true,
        showKeyBorders = showKeyBorders,
        showKeyShadows = showKeyShadows,
        scaleFactor = scaleFactor
    )
    val containerShape = RoundedCornerShape(baseVisual.cornerRadiusDp ?: (8 * scaleFactor).coerceAtLeast(3f).dp)
    val containerBrush = baseVisual.backgroundBrush

    // Top section: Left scrollable operator strip + Right 3x3 numeric grid & right column
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(topRowsHeight)
    ) {
        // Left Column: Scrollable operator strip container (width 14%)
        Box(
            modifier = Modifier
                .weight(1.4f)
                .fillMaxHeight()
                .padding(horizontal = horizontalPadding, vertical = verticalPadding)
                .then(
                    if (showKeyShadows && baseVisual.shadowElevationDp > 0.dp && baseVisual.shadowColor.alpha > 0.01f) {
                        Modifier.shadow(
                            elevation = baseVisual.shadowElevationDp,
                            shape = containerShape,
                            clip = false,
                            ambientColor = baseVisual.shadowColor,
                            spotColor = baseVisual.shadowColor
                        )
                    } else Modifier
                )
                .clip(containerShape)
                .then(
                    if (containerBrush != null) {
                        Modifier.background(containerBrush, shape = containerShape)
                    } else {
                        Modifier.background(baseVisual.backgroundColor, shape = containerShape)
                    }
                )
                .then(
                    if (showKeyBorders && baseVisual.strokeWidthDp > 0.dp && baseVisual.strokeColor.alpha > 0.01f) {
                        Modifier.border(
                            width = baseVisual.strokeWidthDp,
                            color = baseVisual.strokeColor,
                            shape = containerShape
                        )
                    } else Modifier
                )
        ) {
            val innerHeight = topRowsHeight - verticalPadding * 2
            val opKeyHeight = innerHeight / 4

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        val fadeHeight = 16.dp.toPx()
                        val maxScroll = opScrollState.maxValue
                        val currentScroll = opScrollState.value.toFloat()

                        // Top fading edge when scrolled down
                        if (currentScroll > 0f) {
                            val topAlpha = (currentScroll / fadeHeight).coerceIn(0f, 1f)
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.Black),
                                    startY = 0f,
                                    endY = fadeHeight
                                ),
                                topLeft = Offset.Zero,
                                size = Size(size.width, fadeHeight),
                                blendMode = BlendMode.DstIn,
                                alpha = topAlpha
                            )
                        }

                        // Bottom fading edge when more items below
                        if (maxScroll > 0 && currentScroll < maxScroll.toFloat()) {
                            val bottomAlpha = ((maxScroll - currentScroll) / fadeHeight).coerceIn(0f, 1f)
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color.Black, Color.Transparent),
                                    startY = size.height - fadeHeight,
                                    endY = size.height
                                ),
                                topLeft = Offset(0f, size.height - fadeHeight),
                                size = Size(size.width, fadeHeight),
                                blendMode = BlendMode.DstIn,
                                alpha = bottomAlpha
                            )
                        }

                        // Scrollbar track & thumb indicator
                        if (maxScroll > 0) {
                            val totalHeight = size.height
                            val visibleRatio = totalHeight / (totalHeight + maxScroll)
                            val thumbHeight = (totalHeight * visibleRatio).coerceIn(18.dp.toPx(), totalHeight)
                            val scrollFraction = currentScroll / maxScroll.toFloat()
                            val thumbY = (totalHeight - thumbHeight) * scrollFraction
                            val thumbWidth = 2.5.dp.toPx()
                            val thumbX = size.width - thumbWidth - 1.5.dp.toPx()

                            drawRoundRect(
                                color = scrollbarColor.copy(alpha = 0.12f),
                                topLeft = Offset(thumbX, 0f),
                                size = Size(thumbWidth, totalHeight),
                                cornerRadius = CornerRadius(thumbWidth / 2f, thumbWidth / 2f)
                            )

                            drawRoundRect(
                                color = scrollbarColor.copy(alpha = 0.65f),
                                topLeft = Offset(thumbX, thumbY),
                                size = Size(thumbWidth, thumbHeight),
                                cornerRadius = CornerRadius(thumbWidth / 2f, thumbWidth / 2f)
                            )
                        }
                    }
                    .verticalScroll(opScrollState)
            ) {
                extendedOperators.forEachIndexed { index, op ->
                    key("ext_op_$op") {
                        ScrollableOperatorKey(
                            operator = op,
                            height = opKeyHeight,
                            scaleFactor = scaleFactor,
                            isInteractive = areKeysInteractive,
                            visual = baseVisual,
                            pressedVisual = baseVisualPressed,
                            showDivider = showKeyBorders && index < extendedOperators.lastIndex,
                            onClick = {
                                val keyDef = KeyDef(label = op, commitText = op)
                                handleKeyPress(keyDef)
                                handleKeyTapUnified(keyDef)
                            },
                            onLongClick = {
                                val keyDef = KeyDef(label = op, commitText = op)
                                handleKeyPress(keyDef)
                                handleKeyTapUnified(keyDef)
                            }
                        )
                    }
                }
            }
        }

        // Right Section: 3 Rows of 4 keys (width 8.6f)
        Column(
            modifier = Modifier
                .weight(8.6f)
                .fillMaxHeight()
        ) {
            for (rIdx in 0..2) {
                val row = keyboardRows[rIdx]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(numberUpperRowHeight)
                ) {
                    row.keys.drop(1).forEachIndexed { keyIndex, key ->
                        key("cell_${rIdx}_${keyIndex + 1}") {
                            KeycapView(
                                key = key,
                                shiftState = ShiftState.UNSHIFTED,
                                layoutId = layoutId,
                                actionKeyVisual = actionKeyVisual,
                                rowIndex = rIdx,
                                keyIndex = keyIndex + 1,
                                isBottomRow = false,
                                isSlidingSymbolMode = false,
                                isSlidingShiftMode = false,
                                showKeyBorders = showKeyBorders,
                                showKeyShadows = showKeyShadows,
                                showSecondaryKeys = showSecondaryKeys,
                                showKeyPopups = showKeyPopups,
                                compactGaps = false,
                                gapScale = 0.5f,
                                isInteractive = areKeysInteractive,
                                rowHeight = numberUpperRowHeight,
                                scaleFactor = scaleFactor,
                                gestureTypingEnabled = false,
                                longPressDelayMs = longPressDelayMs,
                                modifier = Modifier
                                    .weight(key.safeWidthWeight)
                                    .fillMaxHeight(),
                                onKeyPress = handleKeyPress,
                                onKeyTap = handleKeyTapUnified,
                                onKeyLongPress = onKeyLongPress,
                                onDeleteSwipeMove = onDeleteSwipeMove,
                                onDeleteSwipeEnd = onDeleteSwipeEnd,
                                onDeleteSwipeCancel = onDeleteSwipeCancel,
                                onDeleteLongPressEnd = onDeleteLongPressEnd,
                                fastDeleteEnabled = fastDeleteEnabled,
                                selectiveDeleteEnabled = selectiveDeleteEnabled,
                                onFastDelete = onFastDelete,
                                onShowMoreKeys = handleShowMoreKeys,
                                onMoreKeysHover = handleMoreKeysHover,
                                onMoreKeysCommit = handleMoreKeysCommit,
                                onPointerCancel = handlePointerCancel
                            )
                        }
                    }
                }
            }
        }
    }

    // Bottom Row: ABC, Space, 0, ., ,, Enter
    val bottomRow = keyboardRows[3]
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(bottomRowHeight)
    ) {
        bottomRow.keys.forEachIndexed { keyIndex, key ->
            val effectiveKey = if (key.type == KeyType.SPACE && key.label.isBlank()) {
                key.copy(label = "Space")
            } else {
                key
            }
            key("cell_3_$keyIndex") {
                KeycapView(
                    key = effectiveKey,
                    shiftState = ShiftState.UNSHIFTED,
                    layoutId = layoutId,
                    actionKeyVisual = actionKeyVisual,
                    rowIndex = 3,
                    keyIndex = keyIndex,
                    isBottomRow = true,
                    isSlidingSymbolMode = false,
                    isSlidingShiftMode = false,
                    showKeyBorders = showKeyBorders,
                    showKeyShadows = showKeyShadows,
                    showSecondaryKeys = showSecondaryKeys,
                    showKeyPopups = showKeyPopups,
                    compactGaps = false,
                                gapScale = 0.5f,
                    isInteractive = areKeysInteractive,
                    rowHeight = bottomRowHeight,
                    scaleFactor = scaleFactor,
                    gestureTypingEnabled = false,
                    longPressDelayMs = longPressDelayMs,
                    modifier = Modifier
                        .weight(effectiveKey.safeWidthWeight)
                        .fillMaxHeight(),
                    onKeyPress = handleKeyPress,
                    onKeyTap = handleKeyTapUnified,
                    onKeyLongPress = onKeyLongPress,
                    onDeleteSwipeMove = onDeleteSwipeMove,
                    onDeleteSwipeEnd = onDeleteSwipeEnd,
                    onDeleteSwipeCancel = onDeleteSwipeCancel,
                    onDeleteLongPressEnd = onDeleteLongPressEnd,
                    fastDeleteEnabled = fastDeleteEnabled,
                    onFastDelete = onFastDelete,
                    onShowMoreKeys = handleShowMoreKeys,
                    onMoreKeysHover = handleMoreKeysHover,
                    onMoreKeysCommit = handleMoreKeysCommit,
                    onPointerCancel = handlePointerCancel
                )
            }
        }
    }
}

@Composable
private fun ScrollableOperatorKey(
    operator: String,
    height: Dp,
    scaleFactor: Float,
    isInteractive: Boolean,
    visual: ResolvedKeyVisual,
    pressedVisual: ResolvedKeyVisual,
    showDivider: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var isPressed by remember { mutableStateOf(false) }
    val fontScaleFactor = scaleFactor.coerceAtMost(1.0f)
    val backgroundBrush = visual.backgroundBrush
    val pressedBrush = pressedVisual.backgroundBrush
    val currentOnClick = rememberUpdatedState(onClick)
    val currentOnLongClick = rememberUpdatedState(onLongClick)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .then(
                if (isPressed) {
                    if (pressedBrush != null) {
                        Modifier.background(pressedBrush)
                    } else {
                        Modifier.background(pressedVisual.backgroundColor)
                    }
                } else {
                    if (backgroundBrush != null) {
                        Modifier.background(backgroundBrush)
                    } else {
                        Modifier.background(visual.backgroundColor)
                    }
                }
            )
            .pointerInput(isInteractive) {
                if (!isInteractive) return@pointerInput
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        tryAwaitRelease()
                        isPressed = false
                    },
                    onTap = { currentOnClick.value() },
                    onLongPress = {
                        val onLong = currentOnLongClick.value
                        if (onLong != null) {
                            onLong()
                        } else {
                            currentOnClick.value()
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = operator,
            color = if (isPressed) pressedVisual.foregroundColor else visual.foregroundColor,
            fontSize = (20 * fontScaleFactor).coerceAtLeast(14f).sp,
            fontWeight = FontWeight.Medium,
            fontFamily = KiebordTheme.fontFamily,
            textAlign = TextAlign.Center
        )

        if (showDivider && visual.strokeWidthDp > 0.dp && visual.strokeColor.alpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(visual.strokeWidthDp)
                    .align(Alignment.BottomCenter)
                    .background(visual.strokeColor.copy(alpha = 0.35f))
            )
        }
    }
}


/** Kept translator session for the "Keep Translator Open" setting. */
private object TranslateSessionState {
    var open: Boolean = false
    var rawInput: String = ""
    var cursorRaw: Int = 0
}
