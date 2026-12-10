package com.codepotro.borno.feature.ime.ui.hardware

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codepotro.borno.common.model.KeyboardLayoutDef
import com.codepotro.borno.data.prefs.KiebordPreferences
import com.codepotro.borno.feature.ime.autofill.InlineAutofillItem
import com.codepotro.borno.feature.ime.ui.autofill.InlineAutofillStrip
import com.codepotro.borno.feature.ime.ui.suggestion.SuggestionCandidate
import com.codepotro.borno.feature.ime.ui.suggestion.SuggestionStripView
import com.codepotro.borno.theme.KiebordTheme
import com.codepotro.borno.theme.effectiveToolbarBackground
import com.codepotro.borno.theme.effectiveToolbarForeground

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HardwareKeyboardBar(
    activeLayout: KeyboardLayoutDef,
    suggestions: List<SuggestionCandidate>,
    inlineAutofillItems: List<InlineAutofillItem> = emptyList(),
    selectedCandidateIndex: Int = -1,
    navBarBottomInset: Dp,
    onCandidateSelect: (SuggestionCandidate) -> Unit,
    onCycleLayout: () -> Unit,
    onOpenLayoutSettings: () -> Unit,
    onExpandSoftKeyboard: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = KiebordTheme.colorScheme
    val fontFamily = KiebordTheme.fontFamily
    val bgColor = if (colorScheme.effectiveToolbarBackground.alpha >= 0.05f) {
        colorScheme.effectiveToolbarBackground
    } else {
        colorScheme.containerBackground
    }
    val fgColor = colorScheme.effectiveToolbarForeground
    val accentColor = colorScheme.accentColor

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(bgColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.75.dp)
                .background(fgColor.copy(alpha = 0.12f))
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = 0.16f))
                    .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .combinedClickable(
                        onClick = onCycleLayout,
                        onLongClick = onOpenLayoutSettings
                    )
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = activeLayout.effectiveDisplayName(),
                    color = fgColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = fontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.CenterStart
            ) {
                if (inlineAutofillItems.isNotEmpty()) {
                    // Claimed inline autofill must stay visible here
                    // too, or the fill is lost in compact-bar mode.
                    InlineAutofillStrip(
                        items = inlineAutofillItems,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (suggestions.isNotEmpty()) {
                    SuggestionStripView(
                        candidates = suggestions,
                        onCandidateClick = onCandidateSelect,
                        mode = KiebordPreferences.SUGGESTION_BAR_MODE_SCROLLABLE,
                        selectedCandidateIndex = selectedCandidateIndex,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(fgColor.copy(alpha = 0.08f))
                    .clickable(onClick = onExpandSoftKeyboard),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Keyboard,
                    contentDescription = "Show on-screen keyboard",
                    tint = fgColor.copy(alpha = 0.82f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        if (navBarBottomInset > 0.dp) {
            Spacer(modifier = Modifier.height(navBarBottomInset))
        }
    }
}
