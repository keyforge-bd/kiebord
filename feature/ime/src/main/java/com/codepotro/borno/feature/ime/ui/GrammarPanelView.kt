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
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Close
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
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
    modifier: Modifier = Modifier,
    cloudMode: Boolean = false,
    cloudProvider: String = "gemini",
    onModeChange: (Boolean) -> Unit = {},
    screenshotThumbnail: Bitmap? = null,
    onScreenshotTap: () -> Unit = {},
    onScreenshotDismiss: () -> Unit = {},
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
    val restore = !isSensitive && GrammarSession.fresh() &&
        GrammarSession.text.isNotBlank()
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
    LaunchedEffect(editedText, result, resultProvider, status) {
        if (!isSensitive) {
            GrammarSession.save(editedText, result, resultProvider, status)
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

    val canCheck = !isSensitive && editedText.isNotBlank() && !checking
    val canClear = !checking && (editedText.isNotEmpty() || result != null)
    fun clearAll() {
        editedText = ""
        result = null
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
    LaunchedEffect(Unit) {
        if (!isSensitive) runCatching { textFocus.requestFocus() }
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
    val showApply = !isSensitive && result != null && result != editedText
    // 14sp text, 4 lines visible in both boxes (user 2026-12-12).
    val textBoxHeight = 84.dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(panelBg)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header: back + Grammar + segmented On-device|Cloud right.
        Row(
            modifier = Modifier.fillMaxWidth().height(40.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(surfaceBg)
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
            Spacer(Modifier.width(10.dp))
            Text(
                text = "Grammar",
                color = headerFg,
                fontFamily = fontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(surfaceBg)
                    .padding(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(false to "On-device", true to "Cloud").forEach { (isCloud, label) ->
                    val selected = cloud == isCloud
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) accentBg else Color.Transparent)
                            .clickable(enabled = !checking) {
                                cloud = isCloud
                                onModeChange(isCloud)
                            }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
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
            Spacer(Modifier.width(8.dp))
            // Clear/New right of the segmented control (user
            // 2026-12-12): wipes text, result and 3-min memory.
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(surfaceBg)
                    .clickable(enabled = canClear) { clearAll() }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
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
        }

        // Screenshot pill inside the panel (panel covers toolbar).
        if (!isSensitive && screenshotThumbnail != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .height(35.dp)
                        .clip(CircleShape)
                        .background(surfaceBg)
                        .clickable(onClick = onScreenshotTap)
                        .padding(start = 4.dp, end = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Image(
                        bitmap = screenshotThumbnail.asImageBitmap(),
                        contentDescription = "Recent screenshot",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(27.dp).clip(RoundedCornerShape(6.dp))
                    )
                    Text(
                        text = "Screenshot",
                        color = surfaceFg,
                        fontFamily = fontFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(35.dp)
                        .clip(CircleShape)
                        .background(surfaceBg)
                        .clickable(onClick = onScreenshotDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Dismiss screenshot",
                        tint = surfaceFg,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Text(
            text = "Your text",
            color = mutedFg,
            fontFamily = fontFamily,
            fontSize = 12.sp,
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(textBoxHeight)
                .clip(RoundedCornerShape(12.dp))
                .background(surfaceBg)
                .padding(horizontal = 12.dp, vertical = 6.dp)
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
                            result = null
                            status = ""
                        }
                    },
                    textStyle = TextStyle(
                        color = surfaceFg,
                        fontFamily = fontFamily,
                        fontSize = 14.sp,
                        lineHeight = 18.sp
                    ),
                    cursorBrush = SolidColor(accentBg.copy(alpha = cursorAlpha)),
                    modifier = Modifier
                        .fillMaxSize()
                        .focusRequester(textFocus)
                        .verticalScroll(rememberScrollState()),
                    decorationBox = { inner ->
                        if (editedText.isEmpty()) {
                            Text(
                                text = "Type or paste text here",
                                color = surfaceFg.copy(alpha = 0.5f),
                                fontFamily = fontFamily,
                                fontSize = 14.sp,
                                lineHeight = 18.sp
                            )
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
                .padding(horizontal = 12.dp, vertical = 6.dp)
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

        val statusLine = listOf(resultProvider, status)
            .filter { it.isNotBlank() }
            .joinToString(" • ")
        if (statusLine.isNotBlank()) {
            Text(
                text = statusLine,
                color = mutedFg,
                fontFamily = fontFamily,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(Modifier.weight(1f))

        Row(
            modifier = Modifier.fillMaxWidth().height(44.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (canCheck) accentBg else surfaceBg)
                    .clickable(enabled = canCheck) {
                        val text = editedText
                        if (!cloud) {
                            checking = true
                            scope.launch {
                                val corrected = withContext(Dispatchers.Default) {
                                    // Bundled pack: installs offline on
                                    // first use, no download needed.
                                    val words = if (GrammarEnPack.ensureInstalled(context)) {
                                        runCatching {
                                            GrammarEnPack.wordsFile(context)
                                                .readLines()
                                                .mapNotNull { line ->
                                                    val parts = line.split('\t')
                                                    if (parts.size == 2) {
                                                        parts[0] to (parts[1].toIntOrNull() ?: 0)
                                                    } else null
                                                }.toMap()
                                        }.getOrNull()
                                    } else null
                                    GrammarChecker.correct(text, words)
                                }
                                result = corrected
                                resultProvider = "On-device"
                                status = if (corrected == text) {
                                    "No changes needed"
                                } else {
                                    "Checked on-device"
                                }
                                checking = false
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
                                    result = cloudResult.corrected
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
            if (showApply) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentBg)
                        .clickable {
                            val corrected = result ?: return@clickable
                            if (onApply(corrected)) {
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
        }

        // Bottom row like the emoji panel (user 2026-12-12):
        // ABC (back to keys, normal place) | space | backspace.
        // Space/backspace edit the Grammar text at the cursor.
        Row(
            modifier = Modifier.fillMaxWidth().height(44.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(64.dp)
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(surfaceBg)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "ABC",
                    color = surfaceFg,
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(surfaceBg)
                    .clickable(enabled = !isSensitive) {
                        val sel = fieldValue.selection
                        val newText = fieldValue.text.replaceRange(sel.start, sel.end, " ")
                        fieldValue = TextFieldValue(newText, TextRange(sel.start + 1))
                        editedText = newText
                        result = null
                        status = ""
                    },
                contentAlignment = Alignment.Center
            ) {}
            Box(
                modifier = Modifier
                    .width(64.dp)
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(surfaceBg)
                    .clickable(enabled = !isSensitive) {
                        val sel = fieldValue.selection
                        if (!sel.collapsed) {
                            val newText = fieldValue.text.removeRange(sel.start, sel.end)
                            fieldValue = TextFieldValue(newText, TextRange(sel.start))
                            editedText = newText
                            result = null
                            status = ""
                        } else if (sel.start > 0) {
                            // Delete one grapheme-ish unit: step back
                            // over combining marks so Bangla kar/virama
                            // do not leave a broken half behind.
                            var from = sel.start - 1
                            while (from > 0 &&
                                Character.getType(fieldValue.text[from]) in
                                intArrayOf(
                                    Character.NON_SPACING_MARK.toInt(),
                                    Character.COMBINING_SPACING_MARK.toInt()
                                )
                            ) from--
                            val newText = fieldValue.text.removeRange(from, sel.start)
                            fieldValue = TextFieldValue(newText, TextRange(from))
                            editedText = newText
                            result = null
                            status = ""
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Backspace,
                    contentDescription = "Backspace",
                    tint = surfaceFg,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

/** Theme colors can be translucent; the panel itself is opaque. */
private fun opaque(color: Color, fallback: Color): Color =
    if (color == Color.Unspecified) fallback else color.copy(alpha = 1f)


/**
 * Grammar panel memory (user 2026-12-12): text + result survive
 * keyboard off/on for 3 minutes, then are forgotten. In-process
 * only, never written to disk; sensitive fields never save.
 */
internal object GrammarSession {
    private const val TTL_MS = 3 * 60 * 1000L
    var text: String = ""
        private set
    var result: String? = null
        private set
    var provider: String = ""
        private set
    var status: String = ""
        private set
    private var savedAt: Long = 0L

    fun fresh(): Boolean =
        savedAt != 0L && System.currentTimeMillis() - savedAt < TTL_MS

    fun clear() {
        text = ""
        result = null
        provider = ""
        status = ""
        savedAt = 0L
    }

    fun save(text: String, result: String?, provider: String, status: String) {
        this.text = text
        this.result = result
        this.provider = provider
        this.status = status
        savedAt = System.currentTimeMillis()
    }
}
