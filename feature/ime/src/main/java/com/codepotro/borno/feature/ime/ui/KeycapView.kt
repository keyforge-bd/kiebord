package com.codepotro.borno.feature.ime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.outlined.KeyboardReturn
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Search
import com.codepotro.borno.feature.ime.action.ActionKeyType
import com.codepotro.borno.feature.ime.action.ActionKeyVisual

import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Mood
import androidx.compose.material.icons.outlined.SpaceBar
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import com.codepotro.borno.feature.ime.R
import com.codepotro.borno.common.model.KeyDef
import com.codepotro.borno.common.model.KeyType
import com.codepotro.borno.common.model.ShiftState
import com.codepotro.borno.theme.KeyboardColorScheme
import com.codepotro.borno.theme.KiebordTheme
import com.codepotro.borno.theme.effectiveMoreKeysBackground
import com.codepotro.borno.data.prefs.KiebordPreferences
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Checks whether the given string contains any Bengali characters (letters, vowel signs, digits, punctuation).
 */
fun isBanglaText(str: String?): Boolean {
    if (str.isNullOrEmpty()) return false
    for (i in 0 until str.length) {
        val c = str[i]
        if ((c in '\u0980'..'\u09FF') || c == '\u0964' || c == '\u0965') {
            return true
        }
    }
    return false
}

/**
 * A key captured at touch-down must never commit after the layout
 * changed under the finger (user screenshot 2026-12-11: English UI,
 * text "hh yl" + Bengali ৃ — the Jatiyo home-row key captured before
 * a globe/spacebar-swipe switch to English committed on release).
 * Empty captured id = caller did not supply one, keep old behaviour.
 */
internal fun shouldCommitCapturedKey(capturedLayoutId: String, currentLayoutId: String): Boolean =
    capturedLayoutId.isEmpty() || capturedLayoutId == currentLayoutId

/**
 * Defence in depth for the same bug (recurrence 2026-12-11 through
 * the gap-tap proximity fallback's stale rows): the built-in English
 * layout contains no Bengali letter/kar key, long-press or flick —
 * only Bengali digits, ৳ and ঃ in more-keys. A Bengali letter/kar
 * reaching the service while English is active can only be a stale
 * key captured from a Bangla layout, so it must never commit.
 */
internal fun isStaleBanglaKeyForEnglishLayout(activeLayoutId: String, text: String): Boolean {
    if (activeLayoutId != "en_qwerty" || text.isEmpty()) return false
    return text.any { c ->
        c in '\u0980'..'\u09FF' && c !in '\u09E6'..'\u09EF' && c != '\u09F3' && c != '\u0983'
    }
}

/**
 * Same stale-key defence generalised to the other built-in alpha
 * layouts (audit 2026-12-11, user: "emon somossa ar kothaw ache
 * naki khujo — ekta word e arekta dhuka"). Only scripts that cannot
 * come from the active layout's own keys/long-press/flick are
 * dropped; symbols, number, math and custom layouts are untouched,
 * phonetic Bangla keeps Latin input, and the legitimate cross-script
 * more-keys (Bengali digits/৳/ঃ on English, ﷺ on জাতীয় 2004) stay.
 */
internal fun isStaleCrossScriptKey(activeLayoutId: String, text: String): Boolean {
    if (text.isEmpty()) return false
    val hasBengaliLetter = text.any { c ->
        c in '\u0980'..'\u09FF' && c !in '\u09E6'..'\u09EF' && c != '\u09F3' && c != '\u0983'
    }
    val hasArabicLetter = text.any { c ->
        (c in '\u0621'..'\u064A' || c in '\u066E'..'\u06D3') && c != '\uFDFa'
    }
    // Turkish-specific letters are Latin Extended, not a-z: a stale
    // Turkish candidate/key (\u011f/\u015f/\u0131/\u0130) slipped
    // past the a-z check into English/Bangla/Arabic/math layouts.
    // \u00e7/\u00f6/\u00fc stay allowed on English (loanwords).
    val hasTurkishLetter = text.any { c ->
        c == '\u011F' || c == '\u011E' || c == '\u015F' || c == '\u015E' ||
            c == '\u0131' || c == '\u0130'
    }
    val hasLatinLetter = text.any { c -> c in 'a'..'z' || c in 'A'..'Z' } || hasTurkishLetter
    return when {
        activeLayoutId == "en_qwerty" ->
            hasBengaliLetter || hasArabicLetter || hasTurkishLetter
        activeLayoutId.startsWith("tr_") ->
            hasBengaliLetter || hasArabicLetter
        // Arabic layout has no Latin keys: a stale Latin/Turkish
        // learned word must not commit there either.
        activeLayoutId == "ar_arabic" || activeLayoutId.startsWith("ar_") ->
            hasBengaliLetter || hasLatinLetter
        activeLayoutId in setOf(
            "bn_national", "bn_national_2004", "bn_probhat", "bn_easy",
            "bn_unijoy", "bn_inscript", "bn_inscript_borno", "bn_akkhor"
        ) -> hasLatinLetter || hasArabicLetter
        activeLayoutId.startsWith("bn_") -> hasArabicLetter || hasTurkishLetter
        else -> false
    }
}

/**
 * Candidate (suggestion/learned/personal/next-word/gesture) guard:
 * stricter than the key guard. Learned/personal words get NO bypass
 * (a word learned on one layout stayed tappable after switching and
 * committed cross-script), and layouts with no word candidates of
 * their own (symbols/number/math) drop letter candidates from the
 * previous alpha layout. Math keeps Latin/Greek variables, so only
 * Bengali/Arabic/Turkish-specific letters are stale there. Custom
 * layouts keep the key guard's verdict (script unknown).
 */
internal fun isCrossScriptCandidate(activeLayoutId: String, text: String): Boolean {
    if (text.isEmpty()) return false
    if (isStaleCrossScriptKey(activeLayoutId, text)) return true
    val hasBengaliLetter = text.any { c ->
        c in '\u0980'..'\u09FF' && c !in '\u09E6'..'\u09EF' && c != '\u09F3' && c != '\u0983'
    }
    val hasArabicLetter = text.any { c ->
        (c in '\u0621'..'\u064A' || c in '\u066E'..'\u06D3') && c != '\uFDFa'
    }
    val hasTurkishLetter = text.any { c ->
        c == '\u011F' || c == '\u011E' || c == '\u015F' || c == '\u015E' ||
            c == '\u0131' || c == '\u0130'
    }
    val hasLetter = text.any { it.isLetter() }
    return when {
        activeLayoutId == "borno_math" ->
            hasBengaliLetter || hasArabicLetter || hasTurkishLetter
        activeLayoutId.startsWith("symbols") || activeLayoutId.startsWith("num_") ||
            activeLayoutId.endsWith("_symbols") || activeLayoutId.endsWith("_symbols_more") ->
            hasLetter
        else -> false
    }
}

/**
 * Freeze a captured CHARACTER key's content at touch-down: the
 * service resolves textToCommit with the shift state at RELEASE, so
 * the other thumb toggling Shift/Caps (or auto-cap firing) while a
 * finger was down committed a different character than the keycap
 * showed when pressed. Encoding the captured text/more-keys/flick
 * into both shift slots makes every downstream resolver (service,
 * translator source, emoji-search query) commit what was pressed.
 */
internal fun capturedKeyContent(key: KeyDef, capturedShift: ShiftState): KeyDef {
    if (key.type != KeyType.CHARACTER) return key
    val text = key.textToCommit(capturedShift)
    val more = key.moreKeys(capturedShift)
    val flick = key.flickUp(capturedShift)
    return key.copy(
        commitText = text,
        shiftedCommitText = text,
        moreKeys = more,
        shiftedMoreKeys = more,
        flickUp = flick,
        shiftedFlickUp = flick
    )
}

@Composable
fun KeycapView(
    key: KeyDef,
    shiftState: ShiftState,
    layoutId: String = "",
    actionKeyVisual: ActionKeyVisual = ActionKeyVisual.DefaultEnter,
    modifier: Modifier = Modifier,
    rowIndex: Int = 0,
    keyIndex: Int = 0,
    isBottomRow: Boolean = false,
    isSlidingSymbolMode: Boolean = false,
    isSlidingShiftMode: Boolean = false,
    showKeyBorders: Boolean = true,
    showKeyShadows: Boolean = true,
    showSecondaryKeys: Boolean = true,
    showKeyPopups: Boolean = true,
    compactGaps: Boolean = false,
    gapScale: Float = 0.5f,
    rowHeight: Dp = 61.dp,
    scaleFactor: Float = (rowHeight.value / (if (rowHeight.value >= 58f) 61f else 54f)).coerceIn(0.4f, 1.6f),
    onKeyPress: (KeyDef) -> Unit = {},
    onKeyTap: (KeyDef) -> Unit,
    onKeyLongPress: (KeyDef) -> Unit = {},
    onKeyPositioned: (KeyDef, LayoutCoordinates) -> Unit = { _, _ -> },
    onShowMoreKeys: (KeyDef, LayoutCoordinates) -> Unit = { _, _ -> },
    onMoreKeysHover: (LayoutCoordinates, Offset) -> Unit = { _, _ -> },
    onMoreKeysCommit: () -> Unit = {},
    onSlidingDragStart: (KeyDef, LayoutCoordinates, Offset) -> Unit = { _, _, _ -> },
    onSlidingDragMove: (Offset) -> Unit = {},
    onSlidingDragEnd: (Offset) -> Unit = {},
    onSpacebarTrackpad: (Int) -> Unit = {},
    onSpacebarTrackpadEnd: () -> Unit = {},
    onSpacebarSwipeMove: (Float) -> Unit = {},
    onSpacebarSwipeEnd: (Float) -> Unit = {},
    onSpacebarDwellReady: () -> Unit = {},
    onDeleteSwipeMove: (Float) -> Unit = {},
    onDeleteSwipeEnd: () -> Unit = {},
    onDeleteSwipeCancel: () -> Unit = {},
    onDeleteLongPressEnd: () -> Unit = {},
    fastDeleteEnabled: Boolean = false,
    selectiveDeleteEnabled: Boolean = true,
    spacebarSwipeMode: String = KiebordPreferences.SPACEBAR_MODE_SWIPE_LAYOUT_HOLD_CURSOR,
    cursorTrackpadEnabled: Boolean = true,
    onFastDelete: () -> Unit = {},
    onGestureStart: (LayoutCoordinates, Offset) -> Unit = { _, _ -> },
    onGestureMove: (LayoutCoordinates, Offset) -> Unit = { _, _ -> },
    onGestureEnd: () -> Unit = {},
    onPointerCancel: () -> Unit = {},
    isInteractive: Boolean = true,
    gestureTypingEnabled: Boolean = true,
    longPressDelayMs: Long = 300L,
    longPressPrimaryShortcutsEnabled: Boolean = true,
    longPressPrimaryShortcutsSecondary: Boolean = true
) {
    val colorScheme = KiebordTheme.colorScheme
    val density = LocalDensity.current
    val viewConfiguration = LocalViewConfiguration.current
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    // Capped scale factor for font, icons, and horizontal spacing:
    // When keyboard height increases, font/horizontal scaling MUST NOT increase beyond 1.0f,
    // otherwise keycap labels and bottom row keys expand horizontally and overlap.
    val fontScaleFactor = scaleFactor.coerceAtMost(1.0f)
    val iconScaleFactor = scaleFactor.coerceAtMost(1.0f)
    var isPressed by remember { mutableStateOf(false) }
    var isMoreKeysActive by remember { mutableStateOf(false) }
    var keyCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    // Fully resolved keycap styling from rich themebase or flat color scheme
    val keyVisual = remember(colorScheme, rowIndex, keyIndex, key, isPressed, showKeyBorders, showKeyShadows, scaleFactor) {
        colorScheme.resolveKeycapVisual(
            rowIndex = rowIndex,
            keyIndex = keyIndex,
            key = key,
            isPressed = isPressed,
            showKeyBorders = showKeyBorders,
            showKeyShadows = showKeyShadows,
            scaleFactor = scaleFactor
        )
    }

    val activeBackground = keyVisual.backgroundColor
    val bgBrush = keyVisual.backgroundBrush
    val foregroundColor = keyVisual.foregroundColor
    val displaySymbolLabel = key.displayLabel(shiftState)

    // Key shape: stadium pills for action/sym keys or custom pill/radius specs from theme
    val isPillColoredKey = key.type == KeyType.SPACE || key.type == KeyType.SYMBOLS || key.type == KeyType.ACTION
    val customRadiusDp = keyVisual.cornerRadiusDp
    val keyShape = if (keyVisual.isPill) {
        RoundedCornerShape(percent = 50)
    } else if (customRadiusDp != null) {
        RoundedCornerShape(customRadiusDp)
    } else {
        RoundedCornerShape((8 * scaleFactor).coerceAtLeast(3f).dp)
    }

    // In flat theme (!showKeyBorders), reduce height of Space bar, Sym key, and Enter key
    val isReducedHeightKey = !showKeyBorders && isPillColoredKey
    val gapMultiplier = 0.4f + gapScale.coerceIn(0f, 1f) * 1.2f
    val horizontalPadding = ((if (compactGaps) 1.5f else 2.8f) * fontScaleFactor * gapMultiplier).coerceIn(0.4f, 6.0f).dp
    val verticalPadding = ((if (compactGaps) {
        if (isReducedHeightKey) 5.5f else 2.2f
    } else {
        if (isReducedHeightKey) 8.5f else 4.2f
    }) * scaleFactor * gapMultiplier).coerceIn(0.8f, 12.0f).dp

    // Capture latest parameters in updated states to allow pointerInput without gesture cancellation
    val currentKey = rememberUpdatedState(key)
    val currentLayoutId = rememberUpdatedState(layoutId)
    val currentOnKeyPress = rememberUpdatedState(onKeyPress)
    val currentOnTap = rememberUpdatedState(onKeyTap)
    val currentOnLongPress = rememberUpdatedState(onKeyLongPress)
    val currentOnDeleteSwipeMove = rememberUpdatedState(onDeleteSwipeMove)
    val currentOnDeleteSwipeEnd = rememberUpdatedState(onDeleteSwipeEnd)
    val currentOnDeleteSwipeCancel = rememberUpdatedState(onDeleteSwipeCancel)
    val currentOnDeleteLongPressEnd = rememberUpdatedState(onDeleteLongPressEnd)
    val currentFastDeleteEnabled = rememberUpdatedState(fastDeleteEnabled)
    val currentSelectiveDeleteEnabled = rememberUpdatedState(selectiveDeleteEnabled)
    val currentSpacebarSwipeMode = rememberUpdatedState(spacebarSwipeMode)
    val currentCursorTrackpadEnabled = rememberUpdatedState(cursorTrackpadEnabled)
    val currentOnFastDelete = rememberUpdatedState(onFastDelete)
    val currentOnShowMoreKeys = rememberUpdatedState(onShowMoreKeys)
    val currentOnMoreKeysHover = rememberUpdatedState(onMoreKeysHover)
    val currentOnMoreKeysCommit = rememberUpdatedState(onMoreKeysCommit)
    val currentOnSlidingStart = rememberUpdatedState(onSlidingDragStart)
    val currentOnSlidingMove = rememberUpdatedState(onSlidingDragMove)
    val currentOnSlidingEnd = rememberUpdatedState(onSlidingDragEnd)
    val currentOnSpacebarTrackpad = rememberUpdatedState(onSpacebarTrackpad)
    val currentOnSpacebarTrackpadEnd = rememberUpdatedState(onSpacebarTrackpadEnd)
    val currentOnSpacebarSwipeMove = rememberUpdatedState(onSpacebarSwipeMove)
    val currentOnSpacebarSwipeEnd = rememberUpdatedState(onSpacebarSwipeEnd)
    val currentOnSpacebarDwellReady = rememberUpdatedState(onSpacebarDwellReady)
    val currentOnGestureStart = rememberUpdatedState(onGestureStart)
    val currentOnGestureMove = rememberUpdatedState(onGestureMove)
    val currentOnGestureEnd = rememberUpdatedState(onGestureEnd)
    val currentOnPointerCancel = rememberUpdatedState(onPointerCancel)
    val currentGestureTypingEnabled = rememberUpdatedState(gestureTypingEnabled)
    val currentLongPressDelay = rememberUpdatedState(longPressDelayMs)
    val currentLongPressPrimaryShortcutsEnabled = rememberUpdatedState(longPressPrimaryShortcutsEnabled)
    val currentLongPressPrimaryShortcutsSecondary = rememberUpdatedState(longPressPrimaryShortcutsSecondary)
    val currentShiftState = rememberUpdatedState(shiftState)

    val isSpecialNoPopupKey = key.type == KeyType.SPACE || key.commitText == "\u200C" || displaySymbolLabel.contains("ZWNJ") || displaySymbolLabel.contains("\n")
    val showCircularPopup = showKeyPopups && isPressed && key.type == KeyType.CHARACTER && !isSlidingSymbolMode && !isSlidingShiftMode && !isMoreKeysActive && !isSpecialNoPopupKey

    // Key styling: cleanly toggles between keyborder mode (keycap boxes) and flat mode (no boxes except accent pills)
    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(if (showCircularPopup) 50f else 0f)
            .onGloballyPositioned { coords ->
                keyCoordinates = coords
                onKeyPositioned(key, coords)
            }
            .pointerInput(isInteractive) {
                    if (!isInteractive) return@pointerInput
                    coroutineScope {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val initialKey = currentKey.value
                            val initialLayoutId = currentLayoutId.value
                            val initialShiftState = currentShiftState.value
                            val initialDownPos = down.position
                            isPressed = true
                            isMoreKeysActive = false
                            currentOnKeyPress.value(initialKey)

                            val isSymbolsToggleKey = initialKey.type == KeyType.SYMBOLS || initialKey.label == "?123" || initialKey.label == "?১২৩" || initialKey.label == "ABC"
                            var isSlidingDrag = false
                            var isSpacebarDwellReady = false
                            var isSpacebarSwipingLayout = false
                            var spacebarSwipeEnded = false
                            var initialSpacebarSwipeX = 0f
                            var isSpacebarTrackpadActive = false
                            var isGestureTyping = false
                            var isDeleteSwipeActive = false
                            var isFastDeleteArmed = false
                            val fastDeleteThresholdPx = with(density) { 56.dp.toPx() }
                            val fastDeleteCancelThresholdPx = with(density) { 20.dp.toPx() }
                            val deleteSwipeThresholdPx = maxOf(viewConfiguration.touchSlop, with(density) { 16.dp.toPx() })
                            var gestureEnded = false
                            var releasedNormally = false
                            var lastTrackpadX = 0f
                            var lastTrackpadEventX = 0f
                            var lastTrackpadEventTimeMs = down.uptimeMillis
                            var smoothedTrackpadVelocity = 0f
                            val trackpadBaseStepPx = with(density) { 15.dp.toPx() }

                            val isSlidingInitiator = initialKey.slidingInput || initialKey.type == KeyType.SHIFT || isSymbolsToggleKey
                            val hasDirectMoreKeysOnSymbolToggle = isSymbolsToggleKey && initialKey.moreKeys.isNotEmpty()

                            val spacebarDwellJob = if (initialKey.type == KeyType.SPACE) {
                                launch {
                                    delay(400L)
                                    isSpacebarDwellReady = true
                                    currentOnSpacebarDwellReady.value()
                                }
                            } else null

                            var isLongPressTriggered = false
                            var isDeleteLongPressActive = false
                            // SPACE excluded: its 400ms dwell job governs holds;
                            // the generic long-press job set isLongPressTriggered
                            // and swallowed normal 300-400ms space taps.
                            val longPressJob = if (initialKey.type == KeyType.SPACE ||
                                ((isSlidingInitiator || isSymbolsToggleKey) && !hasDirectMoreKeysOnSymbolToggle)) null else launch {
                                val delayDuration = if (initialKey.type == KeyType.DELETE) {
                                    currentLongPressDelay.value.coerceIn(250L, 400L)
                                } else {
                                    currentLongPressDelay.value
                                }
                                delay(delayDuration)
                                // Layout changed under the finger: the
                                // captured key belongs to the old layout,
                                // never fire its long-press/more-keys.
                                if (!shouldCommitCapturedKey(initialLayoutId, currentLayoutId.value)) {
                                    isLongPressTriggered = true
                                    return@launch
                                }
                                val coords = keyCoordinates
                                isLongPressTriggered = true
                                // More-keys of the shift state the finger
                                // pressed under, not a later toggle.
                                val activeMoreKeys = initialKey.moreKeys(
                                    initialShiftState,
                                    includePrimaryShortcuts = currentLongPressPrimaryShortcutsEnabled.value,
                                    primaryShortcutsSecondary = currentLongPressPrimaryShortcutsSecondary.value
                                )
                                if (initialKey.type == KeyType.DELETE) {
                                    isDeleteLongPressActive = true
                                    var repeatCount = 0
                                    while (isActive) {
                                        if (!shouldCommitCapturedKey(initialLayoutId, currentLayoutId.value)) break
                                        currentOnLongPress.value(initialKey)
                                        repeatCount++
                                        val interval = when {
                                            repeatCount < 10 -> 50L
                                            repeatCount < 25 -> 38L
                                            else -> 28L
                                        }
                                        delay(interval)
                                    }
                                } else if (initialKey.type == KeyType.SPACE) {
                                    // Handled via spacebarDwellJob
                                } else if (activeMoreKeys.isNotEmpty() && coords != null && coords.isAttached) {
                                    isMoreKeysActive = true
                                    currentOnShowMoreKeys.value(initialKey.copy(moreKeys = activeMoreKeys), coords)
                                } else {
                                    currentOnLongPress.value(
                                        capturedKeyContent(initialKey, initialShiftState)
                                    )
                                }
                            }

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break

                                if (!change.pressed) {
                                    // Touch released!
                                    releasedNormally = true
                                    spacebarDwellJob?.cancel()
                                    longPressJob?.cancel()
                                    val wasMoreKeysActive = isMoreKeysActive
                                    isMoreKeysActive = false
                                val delta = change.position - initialDownPos
                                if (!shouldCommitCapturedKey(initialLayoutId, currentLayoutId.value)) {
                                    // Layout switched while this finger
                                    // was down (other thumb globe/spacebar
                                    // swipe): captured key is from the old
                                    // layout — drop the whole gesture,
                                    // commit nothing.
                                    change.consume()
                                    if (isDeleteSwipeActive) {
                                        isDeleteSwipeActive = false
                                        currentOnDeleteSwipeCancel.value()
                                    }
                                    if (wasMoreKeysActive || isGestureTyping || isSlidingDrag) {
                                        currentOnPointerCancel.value()
                                    }
                                    isGestureTyping = false
                                    gestureEnded = true
                                    isSlidingDrag = false
                                    isFastDeleteArmed = false
                                    spacebarSwipeEnded = true
                                } else if (isFastDeleteArmed) {
                                    change.consume()
                                    currentOnFastDelete.value()
                                } else if (isDeleteSwipeActive) {
                                    if (delta.x < -deleteSwipeThresholdPx) {
                                        currentOnDeleteSwipeEnd.value()
                                    } else {
                                        currentOnDeleteSwipeCancel.value()
                                    }
                                } else if (isSpacebarSwipingLayout) {
                                    val effectiveDeltaX = delta.x - initialSpacebarSwipeX
                                    spacebarSwipeEnded = true
                                    currentOnSpacebarSwipeEnd.value(effectiveDeltaX)
                                } else if (isSpacebarTrackpadActive) {
                                    // Trackpad gesture completed, don't emit normal space tap
                                } else if (isSpacebarDwellReady) {
                                    // Held down space for cursor dwell without dragging
                                } else if (isGestureTyping) {
                                    val coords = keyCoordinates
                                    if (coords != null && coords.isAttached) {
                                        currentOnGestureMove.value(coords, change.position)
                                    }
                                    gestureEnded = true
                                    currentOnGestureEnd.value()
                                } else if (isSlidingDrag) {
                                    currentOnSlidingEnd.value(delta)
                                } else if (wasMoreKeysActive) {
                                    change.consume()
                                    currentOnMoreKeysCommit.value()
                                } else if (isDeleteLongPressActive || isLongPressTriggered) {
                                    change.consume()
                                    // Handled during long-press, do NOT emit tap on release
                                } else {
                                    change.consume()
                                    currentOnTap.value(
                                        capturedKeyContent(initialKey, initialShiftState)
                                    )
                                }
                                break
                            }

                            // Layout changed mid-touch: ignore moves
                            // (gesture trail, hover, swipe) until release,
                            // which the release guard drops entirely.
                            if (!shouldCommitCapturedKey(initialLayoutId, currentLayoutId.value)) {
                                continue
                            }

                            val currentPos = change.position
                            val delta = currentPos - initialDownPos
                            val distance = delta.getDistance()

                                                        // Swipe on Delete key:
                            // 1. Sliding left selects range (Selective Delete)
                            // 2. Sliding up arms Fast Delete (deletes all text before cursor on release)
                            if (initialKey.type == KeyType.DELETE) {
                                if (currentFastDeleteEnabled.value && !isDeleteSwipeActive) {
                                    if (delta.y < -fastDeleteThresholdPx && Math.abs(delta.y) > Math.abs(delta.x) * 1.25f) {
                                        if (!isFastDeleteArmed) {
                                            isFastDeleteArmed = true
                                            longPressJob?.cancel()
                                            isPressed = false
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        }
                                        change.consume()
                                    } else if (isFastDeleteArmed && delta.y > -fastDeleteCancelThresholdPx) {
                                        isFastDeleteArmed = false
                                        change.consume()
                                    } else if (isFastDeleteArmed) {
                                        change.consume()
                                    }
                                }

                                if (!isFastDeleteArmed && !isDeleteLongPressActive && currentSelectiveDeleteEnabled.value) {
                                    if (delta.x < -deleteSwipeThresholdPx) {
                                        if (!isDeleteSwipeActive) {
                                            isDeleteSwipeActive = true
                                            longPressJob?.cancel()
                                            isPressed = false
                                        }
                                        change.consume()
                                        currentOnDeleteSwipeMove.value(delta.x)
                                    } else if (isDeleteSwipeActive) {
                                        change.consume()
                                        currentOnDeleteSwipeMove.value(delta.x.coerceAtMost(0f))
                                    }
                                }
                            }

                            // Spacebar handling:
                            // 1. Swiping immediately (before 220ms dwell) triggers active layout sliding switch!
                            // 2. Holding still for 220ms (dwell ready) then sliding left/right activates cursor movement!
                            if (initialKey.type == KeyType.SPACE) {
                                val nowMs = change.uptimeMillis
                                val rawDt = nowMs - lastTrackpadEventTimeMs
                                val dxEvent = Math.abs(delta.x - lastTrackpadEventX)
                                if (dxEvent > 0.5f) {
                                    val dt = rawDt.coerceIn(4L, 50L).toFloat()
                                    val instVelocity = dxEvent / dt // px per ms
                                    smoothedTrackpadVelocity = if (smoothedTrackpadVelocity == 0f) {
                                        instVelocity
                                    } else {
                                        smoothedTrackpadVelocity * 0.45f + instVelocity * 0.55f
                                    }
                                    lastTrackpadEventX = delta.x
                                    lastTrackpadEventTimeMs = nowMs
                                } else if (rawDt > 80L) {
                                    smoothedTrackpadVelocity = 0f
                                    lastTrackpadEventTimeMs = nowMs
                                }
                                val velocityDpPerMs = smoothedTrackpadVelocity / density.density.coerceAtLeast(1f)
                                // Velocity-based step scaling (Borno Classic style, density-independent):
                                // slow (~0 dp/ms) -> ~18 dp/char; fast (>=1.2 dp/ms) -> ~5.25 dp/char
                                val velocityScale = (1.2f - velocityDpPerMs * 0.7f).coerceIn(0.35f, 1.35f)
                                val dynamicStepPx = (trackpadBaseStepPx * velocityScale).coerceAtLeast(1f)

                                val isSwipeCursorMode = currentSpacebarSwipeMode.value == KiebordPreferences.SPACEBAR_MODE_SWIPE_CURSOR_HOLD_LAYOUT
                                if (!isSpacebarDwellReady) {
                                    if (isSwipeCursorMode) {
                                        if (currentCursorTrackpadEnabled.value) {
                                            val diffFromLast = delta.x - lastTrackpadX
                                            if (isSpacebarTrackpadActive || Math.abs(diffFromLast) > dynamicStepPx) {
                                                if (!isSpacebarTrackpadActive) {
                                                    spacebarDwellJob?.cancel()
                                                    longPressJob?.cancel()
                                                    isSpacebarTrackpadActive = true
                                                    isPressed = false
                                                }
                                                change.consume()
                                                if (diffFromLast > dynamicStepPx) {
                                                    val steps = (diffFromLast / dynamicStepPx).toInt()
                                                    lastTrackpadX += steps * dynamicStepPx
                                                    currentOnSpacebarTrackpad.value(steps)
                                                } else if (diffFromLast < -dynamicStepPx) {
                                                    val steps = ((lastTrackpadX - delta.x) / dynamicStepPx).toInt()
                                                    lastTrackpadX -= steps * dynamicStepPx
                                                    currentOnSpacebarTrackpad.value(-steps)
                                                }
                                            }
                                        }
                                    } else {
                                        val swipeActivationPx = with(density) { 30.dp.toPx() }
                                        val absX = Math.abs(delta.x)
                                        val absY = Math.abs(delta.y)
                                        if (isSpacebarSwipingLayout || (absX > swipeActivationPx && absX > absY * 1.35f)) {
                                            if (!isSpacebarSwipingLayout) {
                                                spacebarDwellJob?.cancel()
                                                longPressJob?.cancel()
                                                isSpacebarSwipingLayout = true
                                                isPressed = false
                                                initialSpacebarSwipeX = delta.x
                                            }
                                            change.consume()
                                            val effectiveDeltaX = delta.x - initialSpacebarSwipeX
                                            currentOnSpacebarSwipeMove.value(effectiveDeltaX)
                                        }
                                    }
                                } else {
                                    if (isSwipeCursorMode) {
                                        val swipeActivationPx = with(density) { 20.dp.toPx() }
                                        val absX = Math.abs(delta.x)
                                        val absY = Math.abs(delta.y)
                                        if (isSpacebarSwipingLayout || (absX > swipeActivationPx && absX > absY * 1.2f)) {
                                            if (!isSpacebarSwipingLayout) {
                                                isSpacebarSwipingLayout = true
                                                isPressed = false
                                                initialSpacebarSwipeX = delta.x
                                            }
                                            change.consume()
                                            val effectiveDeltaX = delta.x - initialSpacebarSwipeX
                                            currentOnSpacebarSwipeMove.value(effectiveDeltaX)
                                        }
                                    } else if (currentCursorTrackpadEnabled.value) {
                                        change.consume()
                                        val diffFromLast = delta.x - lastTrackpadX
                                        if (diffFromLast > dynamicStepPx) {
                                            isSpacebarTrackpadActive = true
                                            val steps = (diffFromLast / dynamicStepPx).toInt()
                                            lastTrackpadX += steps * dynamicStepPx
                                            currentOnSpacebarTrackpad.value(steps)
                                        } else if (diffFromLast < -dynamicStepPx) {
                                            isSpacebarTrackpadActive = true
                                            val steps = ((lastTrackpadX - delta.x) / dynamicStepPx).toInt()
                                            lastTrackpadX -= steps * dynamicStepPx
                                            currentOnSpacebarTrackpad.value(-steps)
                                        }
                                    }
                                }
                            }

                            // Sliding input detector for ?123 and Shift:
                            // Only active if dragged outside the key boundaries and covered at least the key length minimum
                            if (isSlidingInitiator) {
                                val coords = keyCoordinates
                                val keyWidth = coords?.size?.width?.toFloat() ?: with(density) { 50.dp.toPx() }
                                val keyHeight = coords?.size?.height?.toFloat() ?: with(density) { 44.dp.toPx() }
                                val minKeyLength = minOf(keyWidth, keyHeight)

                                val isOutsideKey = if (coords != null && coords.isAttached) {
                                    currentPos.x < 0f || currentPos.x > keyWidth ||
                                    currentPos.y < 0f || currentPos.y > keyHeight
                                } else {
                                    distance >= minKeyLength
                                }

                                if (isOutsideKey && distance >= minKeyLength) {
                                    if (!isSlidingDrag) {
                                        isSlidingDrag = true
                                        isPressed = false
                                        longPressJob?.cancel()
                                        if (coords != null && coords.isAttached) {
                                            currentOnSlidingStart.value(initialKey, coords, initialDownPos)
                                        }
                                    }
                                }
                            }

                            // Gesture typing detector on character keys
                            if (currentGestureTypingEnabled.value && initialKey.type == KeyType.CHARACTER && !isMoreKeysActive && !isSlidingDrag) {
                                val gestureThresholdPx = with(density) { 28.dp.toPx() }
                                if (!isGestureTyping && distance > gestureThresholdPx) {
                                    longPressJob?.cancel()
                                    isGestureTyping = true
                                    isPressed = false
                                    isMoreKeysActive = false
                                    val coords = keyCoordinates
                                    if (coords != null && coords.isAttached) {
                                        currentOnGestureStart.value(coords, initialDownPos)
                                        currentOnGestureMove.value(coords, currentPos)
                                    }
                                } else if (isGestureTyping) {
                                    val coords = keyCoordinates
                                    if (coords != null && coords.isAttached) {
                                        currentOnGestureMove.value(coords, currentPos)
                                    }
                                }
                            }

                            if (isGestureTyping) {
                                change.consume()
                            } else if (isSlidingDrag) {
                                change.consume()
                                currentOnSlidingMove.value(delta)
                            } else if (isMoreKeysActive) {
                                change.consume()
                                val coords = keyCoordinates
                                if (coords != null && coords.isAttached) {
                                    currentOnMoreKeysHover.value(coords, currentPos)
                                }
                            }
                        }
                            } finally {
                                spacebarDwellJob?.cancel()
                                longPressJob?.cancel()
                                if (isSpacebarSwipingLayout && !spacebarSwipeEnded) {
                                    spacebarSwipeEnded = true
                                    currentOnSpacebarSwipeEnd.value(0f)
                                }
                                if (isSpacebarTrackpadActive) {
                                    isSpacebarTrackpadActive = false
                                    currentOnSpacebarTrackpadEnd.value()
                                }
                                if (isDeleteLongPressActive) {
                                    isDeleteLongPressActive = false
                                    currentOnDeleteLongPressEnd.value()
                                }
                                if (!releasedNormally) {
                                    // Pointer cancelled (second finger
                                    // opened a panel, keyboard hidden,
                                    // layout changed): never commit the
                                    // popup char / swipe word the user
                                    // did not release on, and clear
                                    // delete-swipe/sliding state so the
                                    // next gesture starts clean.
                                    if (isDeleteSwipeActive) {
                                        isDeleteSwipeActive = false
                                        currentOnDeleteSwipeCancel.value()
                                    }
                                    if (isMoreKeysActive || isGestureTyping || isSlidingDrag) {
                                        currentOnPointerCancel.value()
                                    }
                                } else {
                                    if (isGestureTyping && !gestureEnded) {
                                        gestureEnded = true
                                        currentOnGestureEnd.value()
                                    }
                                    if (isMoreKeysActive) {
                                        isMoreKeysActive = false
                                        currentOnMoreKeysCommit.value()
                                    }
                                }
                                isPressed = false
                                isMoreKeysActive = false
                            }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = horizontalPadding, vertical = verticalPadding)
                .then(
                    if (keyVisual.shadowElevationDp > 0.dp && keyVisual.shadowColor.alpha > 0.01f) {
                        Modifier.shadow(
                            elevation = keyVisual.shadowElevationDp,
                            shape = keyShape,
                            clip = false,
                            ambientColor = keyVisual.shadowColor,
                            spotColor = keyVisual.shadowColor
                        )
                    } else {
                        Modifier
                    }
                )
                .clip(keyShape)
                .then(
                    if (bgBrush != null) {
                        Modifier.background(bgBrush)
                    } else {
                        Modifier.background(activeBackground)
                    }
                )
                .then(
                    if (keyVisual.strokeWidthDp > 0.dp && keyVisual.strokeColor.alpha > 0.01f) {
                        Modifier.border(
                            width = keyVisual.strokeWidthDp,
                            color = keyVisual.strokeColor,
                            shape = keyShape
                        )
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
        // Flick up preview badge in top right corner (hidden when sliding symbol/shift mode is active, secondary keys disabled, or no moreKeys exist)
        val activeFlickUp = key.flickUp(shiftState)
        val activeMoreKeys = key.moreKeys(
            shiftState,
            includePrimaryShortcuts = longPressPrimaryShortcutsEnabled,
            primaryShortcutsSecondary = longPressPrimaryShortcutsSecondary
        )
        if (showSecondaryKeys && !activeFlickUp.isNullOrEmpty() && activeMoreKeys.isNotEmpty() && key.type == KeyType.CHARACTER && !isSlidingSymbolMode && !isSlidingShiftMode) {
            val isBanglaBadge = isBanglaText(activeFlickUp)
            val badgeFontSize = if (isBanglaBadge) 10f else 11.5f
            Text(
                text = activeFlickUp,
                color = if (isPressed && colorScheme.keyPressedForeground != Color.Unspecified) {
                    colorScheme.keyPressedForeground.copy(alpha = 0.7f)
                } else {
                    colorScheme.keyForeground.copy(alpha = 0.5f)
                },
                fontSize = (badgeFontSize * fontScaleFactor).coerceAtLeast(6.0f).sp,
                fontWeight = FontWeight.Normal,
                fontFamily = KiebordTheme.fontFamily,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = (2.2f * fontScaleFactor).dp, end = (3.8f * fontScaleFactor).dp)
            )
        }

        // Custom icon override lookup from theme
        val customIconName = colorScheme.getCustomIcon(key, shiftState)
        val customIconResId = remember(customIconName) {
            if (!customIconName.isNullOrBlank()) {
                context.resources.getIdentifier(customIconName, "drawable", context.packageName)
            } else 0
        }
        val customIconFile = remember(customIconName, customIconResId) {
            if (!customIconName.isNullOrBlank() && customIconResId == 0) {
                try {
                    val f = java.io.File(customIconName)
                    if (f.exists() && f.isFile && f.canRead()) f else null
                } catch (_: Throwable) {
                    null
                }
            } else null
        }
        val customFileBitmap = remember(customIconFile) {
            customIconFile?.let { file ->
                try {
                    BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
                } catch (_: Throwable) {
                    null
                }
            }
        }

        // Key content: Custom Icon / Vector Material Icons vs Typography label
        val actionIconSize = (22 * iconScaleFactor).coerceAtLeast(12f).dp
        if (customIconResId != 0) {
            Icon(
                painter = painterResource(customIconResId),
                contentDescription = key.label,
                tint = foregroundColor,
                modifier = Modifier.size(actionIconSize)
            )
        } else if (customFileBitmap != null) {
            Icon(
                bitmap = customFileBitmap,
                contentDescription = key.label,
                tint = foregroundColor,
                modifier = Modifier.size(actionIconSize)
            )
        } else when (key.type) {
            KeyType.SHIFT -> {
                val shiftIconSize = (25f * iconScaleFactor).coerceAtLeast(14f).dp
                when (shiftState) {
                    ShiftState.UNSHIFTED -> {
                        Icon(
                            painter = painterResource(R.drawable.ic_shift),
                            contentDescription = "Shift",
                            tint = foregroundColor,
                            modifier = Modifier.size(shiftIconSize)
                        )
                    }
                    ShiftState.ONE_SHOT -> {
                        Icon(
                            painter = painterResource(R.drawable.ic_shift_active),
                            contentDescription = "Shift One-Shot",
                            tint = foregroundColor,
                            modifier = Modifier.size(shiftIconSize)
                        )
                    }
                    ShiftState.CAPS_LOCK -> {
                        Icon(
                            painter = painterResource(R.drawable.ic_caps_lock),
                            contentDescription = "Caps Lock",
                            tint = foregroundColor,
                            modifier = Modifier.size(shiftIconSize)
                        )
                    }
                }
            }
            KeyType.DELETE -> {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Backspace,
                    contentDescription = "Backspace",
                    tint = foregroundColor,
                    modifier = Modifier.size(actionIconSize)
                )
            }
            KeyType.ACTION -> {
                if (actionKeyVisual.customLabel != null) {
                    Text(
                        text = actionKeyVisual.customLabel,
                        color = foregroundColor,
                        fontSize = (13f * fontScaleFactor).coerceAtLeast(8f).sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = KiebordTheme.fontFamily,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                } else {
                    val icon = when (actionKeyVisual.type) {
                        ActionKeyType.SEARCH -> Icons.Outlined.Search
                        ActionKeyType.SEND -> Icons.AutoMirrored.Outlined.Send
                        ActionKeyType.GO -> Icons.AutoMirrored.Outlined.ArrowForward
                        ActionKeyType.NEXT -> Icons.AutoMirrored.Outlined.ArrowForward
                        ActionKeyType.DONE -> Icons.Outlined.Check
                        ActionKeyType.PREVIOUS -> Icons.AutoMirrored.Outlined.ArrowBack
                        ActionKeyType.ENTER, ActionKeyType.CUSTOM_LABEL -> Icons.AutoMirrored.Outlined.KeyboardReturn
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = actionKeyVisual.contentDescription,
                        tint = foregroundColor,
                        modifier = Modifier.size(actionIconSize)
                    )
                }
            }
            KeyType.EMOJI -> {
                Icon(
                    imageVector = Icons.Outlined.Mood,
                    contentDescription = "Emoji",
                    tint = foregroundColor,
                    modifier = Modifier.size((20 * iconScaleFactor).coerceAtLeast(11f).dp)
                )
            }
            KeyType.SWITCH_LANGUAGE -> {
                Icon(
                    imageVector = Icons.Outlined.Language,
                    contentDescription = "Switch Language",
                    tint = foregroundColor,
                    modifier = Modifier.size((20 * iconScaleFactor).coerceAtLeast(11f).dp)
                )
            }
            KeyType.SPACE -> {
                val spaceLabel = if (key.label.isEmpty()) "" else key.displayLabel(shiftState).ifBlank { "English" }
                if (spaceLabel.isNotEmpty()) {
                    Text(
                        text = spaceLabel,
                        color = foregroundColor,
                        fontSize = (15.5f * fontScaleFactor).coerceAtLeast(8f).sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = KiebordTheme.fontFamily,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.SpaceBar,
                        contentDescription = "Space",
                        tint = foregroundColor,
                        modifier = Modifier.size((22 * iconScaleFactor).coerceAtLeast(12f).dp)
                    )
                }
            }
            else -> {
                val isBangla = isBanglaText(displaySymbolLabel)
                val isMultiline = displaySymbolLabel.contains("\n")
                val baseCharSize = if (isMultiline) {
                    11.5f
                } else if (displaySymbolLabel.length > 2) {
                    if (isBangla) 15f else 17f
                } else if (displaySymbolLabel.length > 1) {
                    if (isBangla) 18.5f else 21f
                } else {
                    if (isBangla) 22.5f else 26f
                }
                val rawSize = if (isMultiline) 11.5f else if (key.type == KeyType.SYMBOLS) (if (isBangla) 15f else 17f) else baseCharSize
                val textSize = (rawSize * fontScaleFactor).coerceAtLeast(8.5f).sp
                val isUppercase = displaySymbolLabel.length == 1 && displaySymbolLabel.first().isUpperCase()
                val verticalShift = if (isUppercase) (1.2f * fontScaleFactor).dp else 0.dp
                Text(
                    text = displaySymbolLabel,
                    color = foregroundColor,
                    fontSize = textSize,
                    fontWeight = if (key.type == KeyType.SYMBOLS) FontWeight.Bold else FontWeight.Medium,
                    fontFamily = KiebordTheme.fontFamily,
                    maxLines = if (isMultiline) 2 else 1,
                    softWrap = isMultiline,
                    modifier = if (verticalShift > 0.dp) Modifier.offset(y = verticalShift) else Modifier,
                    style = androidx.compose.ui.text.TextStyle(
                        fontFamily = KiebordTheme.fontFamily,
                        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                        lineHeight = if (isMultiline) (12f * fontScaleFactor).sp else textSize,
                        lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                            alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                            trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.Both
                        ),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                )
            }
        }
    }

        // Circular Keypress Preview Popup
        if (showCircularPopup) {
            val popupDiameter = (52 * scaleFactor).coerceIn(44f, 60f).dp
            val defaultGapDp = (12 * scaleFactor).coerceIn(8f, 16f).dp
            val defaultOffsetY = -(popupDiameter + defaultGapDp)

            val coords = keyCoordinates
            val (clampedOffsetX, clampedOffsetY) = if (coords != null && coords.isAttached) {
                try {
                    val rootCoords = coords.findRootCoordinates()
                    val rootWidth = rootCoords.size.width.toFloat()
                    val rootPos = coords.positionInRoot()
                    val keyCenterX = rootPos.x + coords.size.width / 2f
                    val halfPopupPx = with(density) { (popupDiameter / 2).toPx() }
                    val marginPx = with(density) { 6.dp.toPx() }
                    val minCenterX = halfPopupPx + marginPx
                    val maxCenterX = rootWidth - halfPopupPx - marginPx
                    val nudgePx = when {
                        keyCenterX < minCenterX -> minCenterX - keyCenterX
                        keyCenterX > maxCenterX -> maxCenterX - keyCenterX
                        else -> 0f
                    }
                    val offsetX = with(density) { nudgePx.toDp() }

                    // Prevent popup from being cut off at the top of the keyboard window
                    val keyTopInRoot = with(density) { rootPos.y.toDp() }
                    val minTopDp = 4.dp
                    val offsetY = (keyTopInRoot + defaultOffsetY).coerceAtLeast(minTopDp) - keyTopInRoot
                    offsetX to offsetY
                } catch (_: Exception) {
                    0.dp to defaultOffsetY
                }
            } else {
                0.dp to defaultOffsetY
            }

            val isLight = colorScheme == KeyboardColorScheme.DefaultLight
            val popupBg = colorScheme.effectiveMoreKeysBackground
            val popupFg = com.codepotro.borno.theme.ThemeColorUtils.ensureContrast(
                foreground = colorScheme.keyForeground,
                background = popupBg,
                minContrast = 3.0f
            )

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(x = clampedOffsetX, y = clampedOffsetY)
                    .wrapContentSize(align = Alignment.Center, unbounded = true)
                    .requiredSize(popupDiameter)
                    .aspectRatio(1f, matchHeightConstraintsFirst = false)
                    .shadow(
                        elevation = (4 * scaleFactor).dp,
                        shape = CircleShape,
                        clip = false,
                        ambientColor = Color(0x38000000),
                        spotColor = Color(0x30000000)
                    )
                    .clip(CircleShape)
                    .background(popupBg)
                    .then(
                        if (!isLight && colorScheme.keyBorder.alpha > 0.01f) {
                            Modifier.border(
                                width = 0.5.dp,
                                color = Color(0x22FFFFFF),
                                shape = CircleShape
                            )
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                val isBanglaPreview = isBanglaText(displaySymbolLabel)
                val popupFontSize = if (isBanglaPreview) 23.5f else 27f
                Text(
                    text = displaySymbolLabel,
                    color = popupFg,
                    fontSize = (popupFontSize * scaleFactor).coerceIn(18f, 34f).sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = KiebordTheme.fontFamily,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    style = androidx.compose.ui.text.TextStyle(
                        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                        lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                            alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                            trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.Both
                        )
                    )
                )
            }
        }
    }
}
