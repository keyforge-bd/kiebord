package com.codepotro.borno.feature.ime.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Spellcheck
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codepotro.borno.data.grammar.GrammarEnPack
import com.codepotro.borno.feature.ime.grammar.GrammarChecker
import com.codepotro.borno.feature.ime.grammar.GrammarCloudChecker
import com.codepotro.borno.theme.KiebordTheme
import com.codepotro.borno.theme.ThemeColorUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Grammar panel (user 2026-12-12): header back + "Grammar" +
 * On-device|Cloud segmented control on the right (no provider
 * names in the panel; Gemini/Groq choice lives in Settings >
 * Grammar). Source text is editable directly in the panel
 * (14sp, 4 lines visible, scrolls), result below it the same.
 * Check runs only on tap. Recent-screenshot pill shows inside
 * the panel too, since the panel covers the toolbar.
 */
@Composable
fun GrammarPanelView(
    sourceText: String,
    isSensitive: Boolean,
    geminiModel: String,
    groqModel: String,
    height: Dp,
    textVersion: Int = 0,
    modifier: Modifier = Modifier,
    cloudMode: Boolean = false,
    cloudProvider: String = "gemini",
    onModeChange: (Boolean) -> Unit = {},
    screenshotThumbnail: Bitmap? = null,
    onScreenshotTap: () -> Unit = {},
    onScreenshotDismiss: () -> Unit = {},
    // ABC behaviour (user 2026-12-12): Grammar opens panel-only,
    // keys do NOT open directly; ABC tap shows/hides the keys
    // below the panel.
    keysOpen: Boolean = false,
    onAbcTap: () -> Unit = {},
    onClose: () -> Unit,
    onApply: (String) -> Boolean
) {
    val colorScheme = KiebordTheme.colorScheme
    val fontFamily = KiebordTheme.fontFamily
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cloudChecker = remember(context) { GrammarCloudChecker(context) }

    var cloud by remember(cloudMode) { mutableStateOf(cloudMode) }
    // 3-minute memory (user 2026-12-12): keyboard off/on within
    // 3 minutes restores the panel text + result; after that it
    // is forgotten. Sensitive fields never save or restore.
    // Restore only for the SAME captured text: restoring into a
    // different field made Apply delete that field's text and
    // insert the old field's correction (bug hunt 2026-12-12).
    val restore = !isSensitive && GrammarSession.fresh() &&
        GrammarSession.text.isNotBlank() &&
        sourceText == GrammarSession.baseText
    var editedText by remember(sourceText) {
        mutableStateOf(if (restore) GrammarSession.text else sourceText)
    }
    var result by remember(sourceText) {
        mutableStateOf(if (restore) GrammarSession.result else null)
    }
    var resultProvider by remember(sourceText) {
        mutableStateOf(if (restore) GrammarSession.provider else "")
    }
    var status by remember(sourceText) {
        mutableStateOf(if (restore) GrammarSession.status else "")
    }
    // Which source text the result belongs to. Editing the
    // source (e.g. backspace) must cut the SOURCE, not wipe the
    // result box (device 2026-12-12): result stays visible, but
    // Apply only shows while it still matches the source.
    var resultFor by remember(sourceText) {
        mutableStateOf(if (restore) GrammarSession.resultFor else "")
    }
    LaunchedEffect(editedText, result, resultProvider, status, resultFor) {
        if (!isSensitive) {
            GrammarSession.save(
                editedText, result, resultProvider, status, sourceText,
                resultFor = resultFor
            )
        }
    }
    var checking by remember(sourceText) { mutableStateOf(false) }

    val panelBg = opaque(colorScheme.containerBackground, Color(0xFF1B1B1F))
    val surfaceBg = opaque(colorScheme.keyBackground, panelBg)
    val accentBg = opaque(colorScheme.accentColor, surfaceBg)
    val headerFg = ThemeColorUtils.ensureContrast(
        colorScheme.keyForeground, panelBg, minContrast = 3.5f
    )
    val surfaceFg = ThemeColorUtils.ensureContrast(
        colorScheme.keyForeground, surfaceBg, minContrast = 4.0f
    )
    val accentFg = ThemeColorUtils.ensureContrast(
        if (colorScheme.accentForeground != Color.Unspecified) {
            colorScheme.accentForeground
        } else {
            colorScheme.actionKeyForeground
        },
        accentBg,
        minContrast = 4.0f
    )
    val mutedFg = headerFg.copy(alpha = 0.65f)

    val textBoxHeight = if (keysOpen) 48.dp else 70.dp
    val canCheck = !isSensitive && editedText.isNotBlank() && !checking
    val canClear = !checking && (editedText.isNotEmpty() || result != null)
    fun clearAll() {
        editedText = ""
        result = null
        resultFor = ""
        resultProvider = ""
        status = ""
        GrammarSession.clear()
    }
    // Blinking cursor (user 2026-12-12): the field takes focus on
    // open/tap and the cursor brush blinks like a normal editor.
    val textFocus = remember { FocusRequester() }
    var fieldValue by remember(sourceText) {
        mutableStateOf(
            TextFieldValue(editedText, TextRange(editedText.length))
        )
    }
    // Focus on open AND on ABC keys toggle: tapping ABC used to
    // steal focus and the cursor disappeared with keys on
    // (device 2026-12-12). Buttons are also non-focusable now.
    LaunchedEffect(keysOpen) {
        // Focus after the enter slide: requesting focus in the
        // same frame as the layout swap made the IME window
        // reconfigure mid-animation (teal flash/jerk frames,
        // device video 2026-12-12). Cursor overlay shows meanwhile.
        kotlinx.coroutines.delay(240)
        if (!isSensitive) runCatching { textFocus.requestFocus() }
    }
    // Keys below the panel edited the text (root routed them
    // through GrammarSession): re-sync field + cursor to end.
    LaunchedEffect(textVersion) {
        if (textVersion > 0 && GrammarSession.text != editedText) {
            editedText = GrammarSession.text
            fieldValue = TextFieldValue(
                GrammarSession.text, TextRange(GrammarSession.text.length)
            )
            // Result stays; Apply hides via resultFor mismatch.
        }
    }
    // Clear (or any external reset) empties the field + cursor too.
    LaunchedEffect(editedText) {
        if (editedText.isEmpty() && fieldValue.text.isNotEmpty()) {
            fieldValue = TextFieldValue("", TextRange(0))
        }
    }
    val cursorTransition = rememberInfiniteTransition(label = "grammarCursor")
    val cursorAlpha by cursorTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 1060
                1f at 0
                1f at 529
                0f at 530
                0f at 1059
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "grammarCursorAlpha"
    )
    // Apply ALWAYS shows after Check (user 2026-12-12), even
    // when no changes were needed; it hides only if the source
    // is edited after the check (resultFor mismatch).
    val showApply = !isSensitive && result != null && resultFor == editedText
    // Underline + suggestion (user 2026-12-12, like other
    // grammar checkers): wrong words in the source box are
    // underlined after Check; tapping one (cursor inside it)
    // shows "wrong -> suggestion" in the status slot.
    val changes = remember(editedText, result, resultFor) {
        val corrected = result
        if (corrected != null && resultFor == editedText) {
            GrammarChecker.changes(editedText, corrected)
        } else {
            emptyList()
        }
    }
    val underlineTransformation = remember(changes, accentBg) {
        VisualTransformation { text ->
            val annotated = buildAnnotatedString {
                append(text.text)
                changes.forEach { change ->
                    if (change.end > change.start &&
                        change.end <= text.text.length
                    ) {
                        addStyle(
                            SpanStyle(
                                color = accentBg,
                                textDecoration = TextDecoration.Underline
                            ),
                            change.start,
                            change.end
                        )
                    }
                }
            }
            TransformedText(annotated, OffsetMapping.Identity)
        }
    }
    // 14sp text boxes: full panel 3 lines (66dp), compact
    // (keys shown) 2 lines (48dp), FIXED height. They used to
    // be weight(1f, fill=false) sharing the column with the
    // spacer, which shrank each box below its lines and
    // clipped the text (device 2026-12-12); the spacer alone
    // absorbs the slack now, buttons stay 44dp.


    @Composable
    fun CheckButton(modifier: Modifier) {
        Box(
            modifier = modifier
                .height(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (canCheck) accentBg else surfaceBg)
                .focusProperties { canFocus = false }
                .clickable(enabled = canCheck) {
                    val text = editedText
                    if (!cloud) {
                        // Same cap as cloud: unbounded paste ran
                        // ~340 regex passes + pack scans with no
                        // way to cancel, sticking "Checking..."
                        // (bug hunt 2026-12-12).
                        if (text.length > 4000) {
                            status = "Text too long — check a shorter part"
                            return@clickable
                        }
                        checking = true
                        scope.launch {
                          try {
                            val corrected = withContext(Dispatchers.Default) {
                                // Bundled pack: installs offline on
                                // first use, no download needed.
                                val words = if (GrammarEnPack.ensureInstalled(context)) {
                                    GrammarEnPack.words(context)
                                } else null
                                GrammarChecker.correct(text, words)
                            }
                            // Edited while checking: the result
                            // belongs to the old text, discard it
                            // instead of resurrecting it over
                            // the edit (bug hunt 2026-12-12).
                            if (editedText != text) return@launch
                            result = corrected
                            resultFor = text
                            resultProvider = "On-device"
                            status = if (corrected == text) {
                                "No changes needed"
                            } else {
                                "Checked on-device"
                            }
                          } catch (_: Exception) {
                            status = "Check failed — try again"
                          } finally {
                            // Any failure used to leave checking=true
                            // for the whole panel session.
                            checking = false
                          }
                        }
                    } else {
                        checking = true
                        result = null
                        resultProvider = "Cloud"
                        status = ""
                        scope.launch {
                            try {
                                val cloudResult = cloudChecker.correct(
                                    text = text,
                                    preferredProvider = cloudProvider,
                                    geminiModel = geminiModel,
                                    groqModel = groqModel
                                )
                                if (editedText != text) return@launch
                                result = cloudResult.corrected
                                resultFor = if (cloudResult.corrected != null) text else ""
                                resultProvider = "Cloud"
                                status = when {
                                    cloudResult.corrected == null -> cloudResult.status
                                    cloudResult.corrected == text ->
                                        listOf(cloudResult.status, "No changes needed")
                                            .filter { it.isNotBlank() }
                                            .joinToString(" • ")
                                    else -> cloudResult.status
                                }
                            } finally {
                                checking = false
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (checking) "Checking…" else "Check",
                color = if (canCheck) accentFg else surfaceFg.copy(alpha = 0.5f),
                fontFamily = fontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                maxLines = 1,
                textAlign = TextAlign.Center
            )
        }
    }

    @Composable
    fun ApplyButton(modifier: Modifier) {
        Box(
            modifier = modifier
                .height(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accentBg)
                .focusProperties { canFocus = false }
                .clickable {
                    val corrected = result ?: return@clickable
                    if (onApply(corrected)) {
                        GrammarSession.clear()
                        onClose()
                    } else {
                        result = null
                        status = "Text changed — check again"
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Apply",
                color = accentFg,
                fontFamily = fontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                maxLines = 1
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(panelBg)
            // Header gaps reduced in BOTH modes (user
            // 2026-12-12): less empty space above/below the
            // On-device|Cloud segmented control — top padding
            // 4dp, gaps 5dp. Compact panel height drops in
            // KeyboardRootView so no slack reappears above the
            // status line; full height stays keyboard height.
            .padding(
                start = 12.dp, end = 12.dp,
                top = if (keysOpen) 2.dp else 4.dp,
                bottom = if (keysOpen) 2.dp else 8.dp
            ),
        // Compact: every gap 2dp - header/box, box/box,
        // box/suggestion-status, status/toolbar (user
        // 2026-12-12). Full keeps the roomier spacing.
        verticalArrangement = Arrangement.spacedBy(
            if (keysOpen) 2.dp else 5.dp
        )
    ) {
        // Header: back + Grammar + segmented On-device|Cloud right.
        Row(
            modifier = Modifier.fillMaxWidth()
                .height(34.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(surfaceBg)
                    .focusProperties { canFocus = false }
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = surfaceFg,
                    modifier = Modifier.size(20.dp)
                )
            }
            // Compact layout when keys are shown (user
            // 2026-12-12): no A logo in the header.
            if (!keysOpen) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Outlined.Spellcheck,
                    contentDescription = "Grammar",
                    tint = headerFg,
                    modifier = Modifier.size(24.dp)
                )
            }
            // Screenshot pill beside the Grammar icon in the header,
            // panel-only mode only: with keys shown the toolbar
            // screenshot pill is already visible below, and both
            // together duplicated it (device 2026-12-12).
            if (!keysOpen && !isSensitive && screenshotThumbnail != null) {
                Spacer(Modifier.width(8.dp))
                Row(
                    modifier = Modifier
                        .height(32.dp)
                        .clip(CircleShape)
                        .background(surfaceBg)
                        .focusProperties { canFocus = false }
                        .clickable(onClick = onScreenshotTap)
                        .padding(start = 3.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Image(
                        bitmap = screenshotThumbnail.asImageBitmap(),
                        contentDescription = "Recent screenshot",
                        contentScale = ContentScale.Crop,
                        // Wider preview (user 2026-12-12): a square
                        // 28dp crop showed almost nothing of the
                        // screenshot; 48x28 keeps header height.
                        modifier = Modifier.width(48.dp).height(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                    )
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .focusProperties { canFocus = false }
                            .clickable(onClick = onScreenshotDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Dismiss screenshot",
                            tint = surfaceFg,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(surfaceBg)
                    .padding(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(false to "On-device", true to "Cloud").forEach { (isCloud, label) ->
                    val selected = cloud == isCloud
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) accentBg else Color.Transparent)
                            .focusProperties { canFocus = false }
                            .clickable(enabled = !checking) {
                                cloud = isCloud
                                onModeChange(isCloud)
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (selected) accentFg else surfaceFg,
                            fontFamily = fontFamily,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 14.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(
                if (keysOpen) 2.dp else 6.dp
            )
        ) {
        if (!keysOpen) {
            Text(
                text = "Your text",
                color = mutedFg,
                fontFamily = fontFamily,
                fontSize = 12.sp,
                maxLines = 1
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(textBoxHeight)
                .clip(RoundedCornerShape(12.dp))
                .background(surfaceBg)
                // Tap anywhere in the box places focus/cursor in
                // the field (user 2026-12-12: cursor was missing).
                .clickable(enabled = !isSensitive) {
                    runCatching { textFocus.requestFocus() }
                }
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            if (isSensitive) {
                Text(
                    text = "Hidden — grammar check is unavailable in sensitive fields",
                    color = surfaceFg.copy(alpha = 0.65f),
                    fontFamily = fontFamily,
                    fontSize = 14.sp,
                    lineHeight = 18.sp
                )
            } else {
                BasicTextField(
                    value = fieldValue,
                    onValueChange = {
                        fieldValue = it
                        if (it.text != editedText) {
                            editedText = it.text
                            // Result stays; Apply hides via
                            // resultFor mismatch.
                        }
                    },
                    textStyle = TextStyle(
                        color = surfaceFg,
                        fontFamily = fontFamily,
                        fontSize = 14.sp,
                        lineHeight = 18.sp
                    ),
                    // High-contrast brush: the accent-coloured
                    // cursor did not show on device (2026-12-12).
                    cursorBrush = SolidColor(surfaceFg),
                    visualTransformation = underlineTransformation,
                    modifier = Modifier
                        .fillMaxSize()
                        .focusRequester(textFocus)
                        .verticalScroll(rememberScrollState()),
                    decorationBox = { inner ->
                        if (editedText.isEmpty()) {
                            // Explicit blinking cursor bar before
                            // the placeholder: in the IME window
                            // the field may not hold focus yet, so
                            // the BasicTextField cursor alone was
                            // invisible on device (2026-12-12).
                            Row(verticalAlignment = Alignment.Top) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 2.dp, end = 3.dp)
                                        .width(2.dp)
                                        .height(17.dp)
                                        .graphicsLayer { alpha = cursorAlpha }
                                        .background(
                                            surfaceFg,
                                            RoundedCornerShape(1.dp)
                                        )
                                        .testTag("grammarCursorBar")
                                )
                                Text(
                                    text = "Type or paste text here",
                                    color = surfaceFg.copy(alpha = 0.5f),
                                    fontFamily = fontFamily,
                                    fontSize = 14.sp,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                        inner()
                    }
                )
            }
        }

        // Result, same 14sp / 4-line scroll box.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(textBoxHeight)
                .clip(RoundedCornerShape(12.dp))
                .background(surfaceBg)
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            Text(
                text = if (isSensitive) {
                    "Unavailable in sensitive fields"
                } else {
                    result
                } ?: when {
                    checking -> "Checking…"
                    cloud -> "Tap Check — this text is sent to the cloud only when you tap"
                    else -> "Tap Check for on-device correction"
                },
                color = if (result != null) surfaceFg else surfaceFg.copy(alpha = 0.65f),
                fontFamily = fontFamily,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            )
        }

        // Status slot is ALWAYS reserved (fixed 18dp, one line):
        // appearing only after Check shifted/squashed everything
        // below it in the fixed-height panel (device 2026-12-12,
        // buttons crushed + panel flicker/jump).
        val cursorAt = fieldValue.selection.start
        val tappedChange = changes.firstOrNull {
            cursorAt in it.start..it.end
        }
        val statusLine = when {
            tappedChange != null && tappedChange.original.isEmpty() ->
                "Add: ${tappedChange.suggestion}"
            tappedChange != null ->
                "${tappedChange.original} → " +
                    tappedChange.suggestion.ifEmpty { "(remove)" }
            changes.isNotEmpty() ->
                listOf(
                    resultProvider,
                    "${changes.size} suggestion" +
                        (if (changes.size == 1) "" else "s") +
                        " — tap underlined word"
                ).filter { it.isNotBlank() }.joinToString(" • ")
            else -> listOf(resultProvider, status)
                .filter { it.isNotBlank() }
                .joinToString(" • ")
        }
        // Status sits bottom-left directly under the boxes.
        // No spacer pushing it down in compact: that spacer +
        // the reserved slot + bottom padding was the big empty
        // gap above the toolbar (device 2026-12-12). The slot
        // itself stays reserved so Check never shifts layout.
        Text(
            text = statusLine,
            color = mutedFg,
            fontFamily = fontFamily,
            fontSize = 12.sp,
            lineHeight = if (keysOpen) 16.sp else 18.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
                .height(if (keysOpen) 16.dp else 18.dp)
        )
        if (!keysOpen) Spacer(Modifier.weight(1f))
        }
        if (keysOpen) {
            Column(
                modifier = Modifier.width(84.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CheckButton(Modifier.fillMaxWidth())
                if (showApply) ApplyButton(Modifier.fillMaxWidth())
            }
        }
        }

        // Bottom one row, FULL panel only: ABC | Clear | Check |
        // Apply, same size buttons. Compact has NO bottom row:
        // Check/Apply sit at the right side of the text boxes
        // (user 2026-12-12).
        if (!keysOpen) Row(
            modifier = Modifier.fillMaxWidth().height(44.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // ABC shows the keys below the panel, full panel
            // only — no ABC in compact (keys shown) (user
            // 2026-12-12). Back closes the panel from compact.
            if (!keysOpen) Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (keysOpen) accentBg else surfaceBg)
                    .focusProperties { canFocus = false }
                    .clickable(onClick = onAbcTap),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "ABC",
                    color = if (keysOpen) accentFg else surfaceFg,
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1
                )
            }
            // Clear in the bottom row, full panel only — no
            // Clear in compact (keys shown) (user 2026-12-12).
            if (!keysOpen) Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(surfaceBg)
                    .focusProperties { canFocus = false }
                    .clickable(enabled = canClear) { clearAll() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Clear",
                    color = if (canClear) surfaceFg else surfaceFg.copy(alpha = 0.5f),
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
            CheckButton(Modifier.weight(1f))
            if (showApply) ApplyButton(Modifier.weight(1f))

        }

    }
}

/**
 * ABC behaviour (user 2026-12-12): Grammar opens panel-only —
 * the keyboard keys do NOT open directly. Keys show below the
 * panel only after the ABC button is tapped, and hide again on
 * the next ABC tap while the panel stays open.
 */
fun grammarKeysVisible(grammarOpen: Boolean, abcPressed: Boolean): Boolean =
    grammarOpen && abcPressed

/** Panel-only mode: Grammar open, keys hidden (toolbar+keys collapse). */
fun grammarPanelOnly(grammarOpen: Boolean, abcPressed: Boolean): Boolean =
    grammarOpen && !abcPressed

/** Theme colors can be translucent; the panel itself is opaque. */
private fun opaque(color: Color, fallback: Color): Color =
    if (color == Color.Unspecified) fallback else color.copy(alpha = 1f)


/**
 * Grammar panel memory (user 2026-12-12): text + result survive
 * keyboard off/on for 3 minutes, then are forgotten. In-process
 * only, never written to disk; sensitive fields never save.
 */
object GrammarSession {
    private const val TTL_MS = 3 * 60 * 1000L
    var text: String = ""
        private set
    // Editor text captured when Grammar was opened; the 3-minute
    // restore and Apply are only valid for this exact base.
    var baseText: String = ""
        private set
    // Raw keystrokes typed with the keys below the panel since
    // the last direct edit, and the display text before them.
    // Bangla phonetic layouts commit Latin letters; the display
    // suffix is transliterated from the whole raw run, exactly
    // like the translator (single chars cannot transliterate).
    private var rawSuffix: String = ""
    private var suffixBase: String = ""

    var result: String? = null
        private set
    var provider: String = ""
        private set
    var status: String = ""
        private set
    var resultFor: String = ""
        private set
    private var savedAt: Long = 0L

    fun fresh(): Boolean =
        savedAt != 0L && System.currentTimeMillis() - savedAt < TTL_MS

    fun clear() {
        text = ""
        baseText = ""
        rawSuffix = ""
        suffixBase = ""
        result = null
        resultFor = ""
        provider = ""
        status = ""
        savedAt = 0L
    }

    fun save(
        text: String,
        result: String?,
        provider: String,
        status: String,
        baseText: String = this.baseText,
        keepRawSuffix: Boolean = false,
        resultFor: String = this.resultFor
    ) {
        // A direct panel edit (paste / field typing) invalidates
        // the raw keystroke run; key routing passes keepRawSuffix.
        if (!keepRawSuffix && text != this.text) {
            rawSuffix = ""
            suffixBase = text
        }
        this.text = text
        this.baseText = baseText
        this.result = result
        this.provider = provider
        this.status = status
        this.resultFor = resultFor
        savedAt = System.currentTimeMillis()
    }

    /** One key below the panel: append raw, re-transliterate run. */
    fun appendKey(raw: String, transliterate: (String) -> String): String {
        if (rawSuffix.isEmpty()) suffixBase = text
        rawSuffix += raw
        return suffixBase + transliterate(rawSuffix)
    }

    /** Direct text (hardware key, gesture word, suggestion). */
    fun appendDirect(direct: String): String {
        rawSuffix = ""
        suffixBase = text + direct
        return suffixBase
    }

    /** Backspace: drop one raw keystroke, else one grapheme. */
    fun deleteKey(transliterate: (String) -> String): String {
        if (rawSuffix.isNotEmpty()) {
            rawSuffix = rawSuffix.dropLast(1)
            return suffixBase + transliterate(rawSuffix)
        }
        if (text.isEmpty()) return text
        // Grapheme boundary, like the translator delete: removing
        // one UTF-16 unit split emoji surrogate pairs / ZWJ
        // sequences and Apply inserted the broken half
        // (bug hunt 2026-12-12).
        val iterator = java.text.BreakIterator.getCharacterInstance()
        iterator.setText(text)
        var from = iterator.preceding(text.length)
        if (from == java.text.BreakIterator.DONE) from = text.length - 1
        val updated = text.removeRange(from, text.length)
        suffixBase = updated
        return updated
    }

    /** Delete-swipe: drop the last word of the panel text. */
    fun deleteWord(): String {
        rawSuffix = ""
        val trimmed = text.trimEnd()
        // Newline/tab are word separators too: space-only search
        // wiped the whole multi-line panel text on swipe-delete.
        val cut = trimmed.lastIndexOfAny(charArrayOf(' ', '\n', '\t'))
        val updated = if (cut >= 0) trimmed.substring(0, cut + 1) else ""
        suffixBase = updated
        return updated
    }
}
