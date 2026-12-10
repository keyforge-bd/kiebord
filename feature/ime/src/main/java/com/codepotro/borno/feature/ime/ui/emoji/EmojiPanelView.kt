package com.codepotro.borno.feature.ime.ui.emoji

import android.content.Context
import android.content.res.ColorStateList
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.emoji2.emojipicker.EmojiPickerView
import com.codepotro.borno.common.model.KeyDef
import com.codepotro.borno.common.model.KeyType
import com.codepotro.borno.feature.ime.R
import com.codepotro.borno.theme.KeyboardColorScheme
import com.codepotro.borno.theme.KiebordTheme
import com.codepotro.borno.theme.ResolvedKeyVisual
import com.codepotro.borno.theme.ThemeColorUtils

/**
 * Attaches Back-to-Keyboard and Emoji Search buttons to the category tab row
 * right before the AndroidX EmojiPicker categories.
 */
/**
 * Sharpens emoji glyph rendering without changing any size: anti-aliased,
 * subpixel, linear-text paint on every TextView inside the picker.
 */
/**
 * Emoji grid columns for a panel width: ~44dp cells so glyphs render big
 * and sharp (10 columns of small glyphs looked blurry, 0.3.20).
 * Portrait 360-412dp -> 8-9 columns; landscape clamps at 22.
 */
internal fun emojiGridColumnCount(totalWidthDp: Float): Int =
    (totalWidthDp / 44f).toInt().coerceIn(8, 22)

private fun sharpenEmojiTextViews(view: View) {
    if (view is android.widget.TextView) {
        view.paint.flags = view.paint.flags or
            android.graphics.Paint.ANTI_ALIAS_FLAG or
            android.graphics.Paint.SUBPIXEL_TEXT_FLAG or
            android.graphics.Paint.LINEAR_TEXT_FLAG
    }
    if (view is ViewGroup) {
        for (i in 0 until view.childCount) {
            sharpenEmojiTextViews(view.getChildAt(i))
        }
    }
}

private fun attachHeaderControls(
    picker: EmojiPickerView,
    onClose: () -> Unit,
    onOpenSearch: () -> Unit,
    colorScheme: KeyboardColorScheme
) {
    sharpenEmojiTextViews(picker)
    try {
        val header = picker.findViewById<View>(androidx.emoji2.emojipicker.R.id.emoji_picker_header) ?: return
        val parent = header.parent as? ViewGroup ?: return
        if (parent.findViewWithTag<View>("kiebord_emoji_nav") != null) return

        val headerIdx = parent.indexOfChild(header)
        parent.removeView(header)

        val context = picker.context
        val density = context.resources.displayMetrics.density
        val btnSizePx = (38 * density).toInt()
        val iconPadPx = (8 * density).toInt()

        val topNavRow = LinearLayout(context).apply {
            tag = "kiebord_emoji_nav"
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                header.layoutParams?.height ?: ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val outValue = TypedValue()
        context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, outValue, true)
        val selectableBackgroundRes = outValue.resourceId

        val navIconColor = ThemeColorUtils.ensureContrast(
            foreground = colorScheme.keyForeground,
            background = colorScheme.containerBackground,
            minContrast = 3.5f
        ).toArgb()

        // 1. Back to keyboard button
        val backBtn = ImageView(context).apply {
            setImageResource(R.drawable.ic_emoji_arrow_back)
            imageTintList = ColorStateList.valueOf(navIconColor)
            contentDescription = "Back to keyboard"
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(iconPadPx, iconPadPx, iconPadPx, iconPadPx)
            if (selectableBackgroundRes != 0) {
                setBackgroundResource(selectableBackgroundRes)
            }
            isClickable = true
            isFocusable = true
            isHapticFeedbackEnabled = true
            setOnClickListener { onClose() }
        }

        // 2. Search icon button
        val searchBtn = ImageView(context).apply {
            setImageResource(R.drawable.ic_emoji_search)
            imageTintList = ColorStateList.valueOf(navIconColor)
            contentDescription = "Search emojis"
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(iconPadPx, iconPadPx, iconPadPx, iconPadPx)
            if (selectableBackgroundRes != 0) {
                setBackgroundResource(selectableBackgroundRes)
            }
            isClickable = true
            isFocusable = true
            isHapticFeedbackEnabled = true
            setOnClickListener { onOpenSearch() }
        }

        val btnParams = LinearLayout.LayoutParams(btnSizePx, btnSizePx).apply {
            gravity = Gravity.CENTER_VERTICAL
        }

        topNavRow.addView(backBtn, btnParams)
        topNavRow.addView(searchBtn, btnParams)

        header.layoutParams = LinearLayout.LayoutParams(
            0,
            ViewGroup.LayoutParams.MATCH_PARENT,
            1f
        )
        topNavRow.addView(header)

        parent.addView(topNavRow, headerIdx)
    } catch (_: Exception) {}
}

@Composable
private fun EmojiBottomKey(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    baseBackground: Color,
    keyShape: Shape,
    verticalPadding: Dp,
    showShadow: Boolean,
    colorScheme: KeyboardColorScheme,
    borderColor: Color = Color.Transparent,
    borderWidth: Dp = 0.dp,
    content: @Composable BoxScope.() -> Unit
) {
    var isPressed by remember { mutableStateOf(false) }
    val activeBg = if (isPressed) {
        if (colorScheme.keyPressedBackground != Color.Unspecified) colorScheme.keyPressedBackground
        else colorScheme.accentColor.copy(alpha = 0.28f)
    } else {
        baseBackground
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .padding(horizontal = 3.dp, vertical = verticalPadding)
            .then(
                if (showShadow && colorScheme.keyShadow.alpha > 0.01f) {
                    Modifier.shadow(
                        elevation = 1.5.dp,
                        shape = keyShape,
                        clip = false,
                        ambientColor = colorScheme.keyShadow,
                        spotColor = colorScheme.keyShadow
                    )
                } else Modifier
            )
            .clip(keyShape)
            .background(activeBg)
            .then(
                if (borderWidth > 0.dp && borderColor.alpha > 0.01f) {
                    Modifier.border(width = borderWidth, color = borderColor, shape = keyShape)
                } else Modifier
            )
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        isPressed = true
                        tryAwaitRelease()
                        isPressed = false
                    },
                    onTap = { onClick() }
                )
            },
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
fun EmojiPanelView(
    onEmojiSelected: (String) -> Unit,
    onDelete: () -> Unit,
    onSpace: () -> Unit,
    onClose: () -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 290.dp,
    showKeyBorders: Boolean = true,
    pagerMode: String = "vertical",
    emojiFontPath: String = ""
) {
    val colorScheme = KiebordTheme.colorScheme
    val context = LocalContext.current

    val isDark = colorScheme.containerBackground.luminance() < 0.5f
    val themeResId = if (isDark) R.style.Theme_Kiebord_EmojiPicker_Dark else R.style.Theme_Kiebord_EmojiPicker_Light

    val themedContext = remember(context, themeResId) {
        ContextThemeWrapper(context, themeResId)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(
                if (colorScheme.themeSpec?.background?.gradient != null ||
                    colorScheme.themeSpec?.background?.image != null
                ) androidx.compose.ui.graphics.Color.Transparent else colorScheme.containerBackground
            )
    ) {
        if (pagerMode == "horizontal") {
            val customFont = remember(emojiFontPath) {
                if (emojiFontPath.isBlank()) null else try {
                    androidx.compose.ui.text.font.FontFamily(androidx.compose.ui.text.font.Font(java.io.File(emojiFontPath)))
                } catch (_: Exception) { null }
            }
            val allEmojis = remember { EmojiSearchCatalog.allEmojis() }
            androidx.compose.foundation.lazy.grid.LazyHorizontalGrid(
                rows = androidx.compose.foundation.lazy.grid.GridCells.Fixed(5),
                modifier = Modifier.fillMaxWidth().weight(1f).padding(6.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)
            ) {
                items(allEmojis.size) { idx ->
                    val emoji = allEmojis[idx]
                    Box(
                        modifier = Modifier.size(44.dp)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                            .clickable { onEmojiSelected(emoji) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(emoji, fontSize = 28.sp, fontFamily = customFont)
                    }
                }
            }
        } else BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val totalWidthDp = maxWidth
            // Dynamic column calculation:
            // Cell ~44dp wide so glyphs render bigger and sharper
            // (10 columns of small glyphs looked blurry, 0.3.20).
            // In portrait (~360-412dp), this yields 8-9 columns.
            // In landscape (~700-1000dp), this yields 15-22 columns.
            val calculatedColumns = remember(totalWidthDp) {
                emojiGridColumnCount(totalWidthDp.value)
            }

            AndroidView(
                factory = {
                    EmojiPickerView(themedContext).apply {
                        isHapticFeedbackEnabled = true
                        emojiGridColumns = calculatedColumns
                        setOnEmojiPickedListener { item ->
                            onEmojiSelected(item.emoji)
                        }

                        setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
                            override fun onChildViewAdded(parent: View?, child: View?) {
                                attachHeaderControls(this@apply, onClose, onOpenSearch, colorScheme)
                            }
                            override fun onChildViewRemoved(parent: View?, child: View?) {}
                        })

                        post {
                            attachHeaderControls(this, onClose, onOpenSearch, colorScheme)
                        }
                    }
                },
                update = { picker ->
                    if (picker.emojiGridColumns != calculatedColumns) {
                        picker.emojiGridColumns = calculatedColumns
                    }
                    attachHeaderControls(picker, onClose, onOpenSearch, colorScheme)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
            )
        }

        // 2. Bottom Action Bar: [ABC], [Spacebar], [Delete] following keyboard key colors and shapes
        val abcVisual = remember(colorScheme, showKeyBorders) {
            colorScheme.resolveKeycapVisual(
                key = KeyDef(label = "ABC", type = KeyType.SYMBOLS),
                showKeyBorders = showKeyBorders
            )
        }
        val spaceVisual = remember(colorScheme, showKeyBorders) {
            colorScheme.resolveKeycapVisual(
                key = KeyDef(label = " ", type = KeyType.SPACE),
                showKeyBorders = showKeyBorders
            )
        }
        val deleteVisual = remember(colorScheme, showKeyBorders) {
            colorScheme.resolveKeycapVisual(
                key = KeyDef(label = "", type = KeyType.DELETE),
                showKeyBorders = showKeyBorders
            )
        }

        fun resolveBottomKeyShape(visual: ResolvedKeyVisual): RoundedCornerShape = when {
            visual.isPill -> RoundedCornerShape(percent = 50)
            visual.cornerRadiusDp != null -> RoundedCornerShape(visual.cornerRadiusDp!!)
            else -> RoundedCornerShape(8.dp)
        }

        val abcFg = abcVisual.foregroundColor
        val deleteFg = deleteVisual.foregroundColor

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 3.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // "ABC" return key (left)
            val abcShape = resolveBottomKeyShape(abcVisual)
            EmojiBottomKey(
                onClick = onClose,
                baseBackground = abcVisual.backgroundColor,
                keyShape = abcShape,
                verticalPadding = if (showKeyBorders) 3.dp else 6.dp,
                showShadow = showKeyBorders,
                colorScheme = colorScheme,
                borderColor = abcVisual.strokeColor,
                borderWidth = abcVisual.strokeWidthDp,
                modifier = Modifier.width(64.dp)
            ) {
                Text(
                    text = "ABC",
                    color = abcFg,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Spacebar keycap (center)
            val spaceShape = resolveBottomKeyShape(spaceVisual)
            EmojiBottomKey(
                onClick = onSpace,
                baseBackground = spaceVisual.backgroundColor,
                keyShape = spaceShape,
                verticalPadding = if (showKeyBorders) 3.dp else 6.dp,
                showShadow = showKeyBorders,
                colorScheme = colorScheme,
                borderColor = spaceVisual.strokeColor,
                borderWidth = spaceVisual.strokeWidthDp,
                modifier = Modifier.weight(1f)
            ) {}

            // Delete / Backspace keycap (right)
            val deleteShape = resolveBottomKeyShape(deleteVisual)
            EmojiBottomKey(
                onClick = onDelete,
                baseBackground = deleteVisual.backgroundColor,
                keyShape = deleteShape,
                verticalPadding = 3.dp,
                showShadow = showKeyBorders,
                colorScheme = colorScheme,
                borderColor = deleteVisual.strokeColor,
                borderWidth = deleteVisual.strokeWidthDp,
                modifier = Modifier.width(64.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Backspace,
                    contentDescription = "Backspace",
                    tint = deleteFg,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
