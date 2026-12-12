package com.codepotro.borno.feature.ime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codepotro.borno.feature.ime.grammar.GrammarChecker
import com.codepotro.borno.feature.ime.grammar.GrammarCloudChecker
import com.codepotro.borno.theme.KiebordTheme
import com.codepotro.borno.theme.ThemeColorUtils
import kotlinx.coroutines.launch

private enum class GrammarMode(val label: String, val provider: String?) {
    ON_DEVICE("On-device", null),
    GEMINI("Gemini", "gemini"),
    GROQ("Groq", "groq")
}

/**
 * Grammar check panel. Shows [sourceText], lets the user pick
 * On-device (default) / Gemini / Groq, and runs a check ONLY
 * when the Check button is tapped — opening the panel or
 * switching chips never sends anything anywhere. Check is
 * disabled for empty text and in sensitive fields, where the
 * source is not shown either.
 *
 * A differing result gets an Apply button: [onApply] returns
 * true when the correction was written back (panel closes),
 * false when the field text has changed since the check
 * (panel stays open and says so instead of overwriting).
 *
 * Opaque panel in the keyboard theme colors; no animation.
 */
@Composable
fun GrammarPanelView(
    sourceText: String,
    isSensitive: Boolean,
    geminiModel: String,
    groqModel: String,
    height: Dp,
    modifier: Modifier = Modifier,
    onClose: () -> Unit,
    onApply: (String) -> Boolean
) {
    val colorScheme = KiebordTheme.colorScheme
    val fontFamily = KiebordTheme.fontFamily
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cloudChecker = remember(context) { GrammarCloudChecker(context) }

    var mode by remember { mutableStateOf(GrammarMode.ON_DEVICE) }
    // Keyed on the source: a new field/selection must not keep
    // showing (or applying) the previous text's correction.
    var result by remember(sourceText) { mutableStateOf<String?>(null) }
    var resultProvider by remember(sourceText) { mutableStateOf("") }
    var status by remember(sourceText) { mutableStateOf("") }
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

    val canCheck = !isSensitive && sourceText.isNotBlank() && !checking
    // Sensitive can flip on for the same source text: a result
    // checked before that must not stay visible or applicable.
    val showApply = !isSensitive && result != null && result != sourceText

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(panelBg)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header: back + title
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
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
            Text(
                text = "Grammar",
                color = headerFg,
                fontFamily = fontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Source text (never shown for sensitive fields)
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
                .weight(0.85f)
                .clip(RoundedCornerShape(12.dp))
                .background(surfaceBg)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = when {
                    isSensitive ->
                        "Hidden — grammar check is unavailable in sensitive fields"
                    sourceText.isBlank() -> "No text to check"
                    else -> sourceText
                },
                color = if (isSensitive || sourceText.isBlank()) {
                    surfaceFg.copy(alpha = 0.65f)
                } else {
                    surfaceFg
                },
                fontFamily = fontFamily,
                fontSize = 15.sp,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            )
        }

        // Mode chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GrammarMode.entries.forEach { entry ->
                val selected = entry == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(19.dp))
                        .background(if (selected) accentBg else surfaceBg)
                        .clickable(enabled = !checking) { mode = entry }
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = entry.label,
                        color = if (selected) accentFg else surfaceFg,
                        fontFamily = fontFamily,
                        fontWeight = if (selected) {
                            FontWeight.SemiBold
                        } else {
                            FontWeight.Normal
                        },
                        fontSize = 14.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Result
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1.15f)
                .clip(RoundedCornerShape(12.dp))
                .background(surfaceBg)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = if (isSensitive) {
                    "Unavailable in sensitive fields"
                } else {
                    result
                } ?: when {
                    checking -> "Checking…"
                    mode == GrammarMode.ON_DEVICE ->
                        "Tap Check for on-device correction"
                    else ->
                        "Tap Check — this text is sent to ${mode.label} " +
                            "only when you tap"
                },
                color = if (result != null) {
                    surfaceFg
                } else {
                    surfaceFg.copy(alpha = 0.65f)
                },
                fontFamily = fontFamily,
                fontSize = 15.sp,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            )
        }

        // Provider / status line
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

        // Check / Apply
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (canCheck) accentBg else surfaceBg)
                    .clickable(enabled = canCheck) {
                        val provider = mode.provider
                        if (provider == null) {
                            val corrected = GrammarChecker.correct(sourceText)
                            result = corrected
                            resultProvider = "On-device"
                            status = if (corrected == sourceText) {
                                "No changes needed"
                            } else {
                                "Checked on-device"
                            }
                        } else {
                            checking = true
                            result = null
                            resultProvider = mode.label
                            status = ""
                            scope.launch {
                                try {
                                    val cloud = cloudChecker.correct(
                                        text = sourceText,
                                        preferredProvider = provider,
                                        geminiModel = geminiModel,
                                        groqModel = groqModel
                                    )
                                    result = cloud.corrected
                                    resultProvider = when (cloud.provider) {
                                        "gemini" -> "Gemini"
                                        "groq" -> "Groq"
                                        else -> mode.label
                                    }
                                    status = when {
                                        cloud.corrected == null -> cloud.status
                                        cloud.corrected == sourceText ->
                                            listOf(cloud.status, "No changes needed")
                                                .filter { it.isNotBlank() }
                                                .joinToString(" • ")
                                        else -> cloud.status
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
                    color = if (canCheck) {
                        accentFg
                    } else {
                        surfaceFg.copy(alpha = 0.5f)
                    },
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    maxLines = 1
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
                                // Field moved on since the check:
                                // drop the stale correction instead
                                // of overwriting newer text.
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
    }
}

/** Theme colors can be translucent; the panel itself is opaque. */
private fun opaque(color: Color, fallback: Color): Color =
    if (color == Color.Unspecified) fallback else color.copy(alpha = 1f)
