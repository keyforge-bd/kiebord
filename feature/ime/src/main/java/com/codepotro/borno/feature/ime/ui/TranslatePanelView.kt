package com.codepotro.borno.feature.ime.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codepotro.borno.theme.KiebordTheme
import com.codepotro.borno.theme.ThemeColorUtils
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.codepotro.borno.data.GeminiKeyStore
import kotlinx.coroutines.launch

/** Language pairs whose ML Kit pack is already downloaded this process. */
private val readyPairs = mutableSetOf<String>()

private data class LangOption(val code: String, val label: String)

/** Source-only pseudo language: detect from the typed text. */
private val AUTO_LANGUAGE = LangOption("auto", "Auto")

// All Gboard/ML Kit translator languages (user 2026-12-12):
// Bangla + English first, the rest alphabetical. ML Kit pack
// downloads per pair on first use; Gemini/Groq use the label.
private val LANGUAGES = listOf(
    LangOption(TranslateLanguage.BENGALI, "Bangla"),
    LangOption(TranslateLanguage.ENGLISH, "English"),
    LangOption(TranslateLanguage.AFRIKAANS, "Afrikaans"),
    LangOption(TranslateLanguage.ALBANIAN, "Albanian"),
    LangOption(TranslateLanguage.ARABIC, "Arabic"),
    LangOption(TranslateLanguage.BELARUSIAN, "Belarusian"),
    LangOption(TranslateLanguage.BULGARIAN, "Bulgarian"),
    LangOption(TranslateLanguage.CATALAN, "Catalan"),
    LangOption(TranslateLanguage.CHINESE, "Chinese"),
    LangOption(TranslateLanguage.CROATIAN, "Croatian"),
    LangOption(TranslateLanguage.CZECH, "Czech"),
    LangOption(TranslateLanguage.DANISH, "Danish"),
    LangOption(TranslateLanguage.DUTCH, "Dutch"),
    LangOption(TranslateLanguage.ESPERANTO, "Esperanto"),
    LangOption(TranslateLanguage.ESTONIAN, "Estonian"),
    LangOption(TranslateLanguage.FINNISH, "Finnish"),
    LangOption(TranslateLanguage.FRENCH, "French"),
    LangOption(TranslateLanguage.GALICIAN, "Galician"),
    LangOption(TranslateLanguage.GEORGIAN, "Georgian"),
    LangOption(TranslateLanguage.GERMAN, "German"),
    LangOption(TranslateLanguage.GREEK, "Greek"),
    LangOption(TranslateLanguage.GUJARATI, "Gujarati"),
    LangOption(TranslateLanguage.HAITIAN_CREOLE, "Haitian Creole"),
    LangOption(TranslateLanguage.HEBREW, "Hebrew"),
    LangOption(TranslateLanguage.HINDI, "Hindi"),
    LangOption(TranslateLanguage.HUNGARIAN, "Hungarian"),
    LangOption(TranslateLanguage.ICELANDIC, "Icelandic"),
    LangOption(TranslateLanguage.INDONESIAN, "Indonesian"),
    LangOption(TranslateLanguage.IRISH, "Irish"),
    LangOption(TranslateLanguage.ITALIAN, "Italian"),
    LangOption(TranslateLanguage.JAPANESE, "Japanese"),
    LangOption(TranslateLanguage.KANNADA, "Kannada"),
    LangOption(TranslateLanguage.KOREAN, "Korean"),
    LangOption(TranslateLanguage.LATVIAN, "Latvian"),
    LangOption(TranslateLanguage.LITHUANIAN, "Lithuanian"),
    LangOption(TranslateLanguage.MACEDONIAN, "Macedonian"),
    LangOption(TranslateLanguage.MALAY, "Malay"),
    LangOption(TranslateLanguage.MALTESE, "Maltese"),
    LangOption(TranslateLanguage.MARATHI, "Marathi"),
    LangOption(TranslateLanguage.NORWEGIAN, "Norwegian"),
    LangOption(TranslateLanguage.PERSIAN, "Persian"),
    LangOption(TranslateLanguage.POLISH, "Polish"),
    LangOption(TranslateLanguage.PORTUGUESE, "Portuguese"),
    LangOption(TranslateLanguage.ROMANIAN, "Romanian"),
    LangOption(TranslateLanguage.RUSSIAN, "Russian"),
    LangOption(TranslateLanguage.SLOVAK, "Slovak"),
    LangOption(TranslateLanguage.SLOVENIAN, "Slovenian"),
    LangOption(TranslateLanguage.SPANISH, "Spanish"),
    LangOption(TranslateLanguage.SWAHILI, "Swahili"),
    LangOption(TranslateLanguage.SWEDISH, "Swedish"),
    LangOption(TranslateLanguage.TAGALOG, "Tagalog"),
    LangOption(TranslateLanguage.TAMIL, "Tamil"),
    LangOption(TranslateLanguage.TELUGU, "Telugu"),
    LangOption(TranslateLanguage.THAI, "Thai"),
    LangOption(TranslateLanguage.TURKISH, "Turkish"),
    LangOption(TranslateLanguage.UKRAINIAN, "Ukrainian"),
    LangOption(TranslateLanguage.URDU, "Urdu"),
    LangOption(TranslateLanguage.VIETNAMESE, "Vietnamese"),
    LangOption(TranslateLanguage.WELSH, "Welsh")
)


/**
 * Auto-detect the source language from the typed text: script first
 * (Bengali/Devanagari/Arabic blocks are unambiguous), then common-word
 * scoring for Latin-script languages. Returns an ML Kit language code,
 * or null when there is not enough text to tell.
 */
internal fun detectTranslateLanguage(text: String): String? {
    val t = text.trim()
    if (t.isEmpty()) return null
    var bengali = 0; var devanagari = 0; var arabic = 0; var latin = 0
    // Unambiguous scripts of the other advertised languages
    // (bug hunt 2026-12-12: Chinese/Japanese/Korean/Thai/etc.
    // fell through to English under Auto).
    var han = 0; var kana = 0; var hangul = 0; var thai = 0
    var greek = 0; var hebrew = 0; var georgian = 0; var cyrillic = 0
    var gujarati = 0; var kannada = 0; var tamil = 0; var telugu = 0
    for (c in t) {
        when (c) {
            in '\u0980'..'\u09FF' -> bengali++
            in '\u0900'..'\u097F' -> devanagari++
            in '\u0600'..'\u06FF', in '\u0750'..'\u077F', in '\uFB50'..'\uFDFF' -> arabic++
            in '\u4E00'..'\u9FFF', in '\u3400'..'\u4DBF' -> han++
            in '\u3040'..'\u30FF' -> kana++
            in '\uAC00'..'\uD7AF', in '\u1100'..'\u11FF' -> hangul++
            in '\u0E00'..'\u0E7F' -> thai++
            in '\u0370'..'\u03FF' -> greek++
            in '\u0590'..'\u05FF' -> hebrew++
            in '\u10A0'..'\u10FF' -> georgian++
            in '\u0400'..'\u04FF' -> cyrillic++
            in '\u0A80'..'\u0AFF' -> gujarati++
            in '\u0C80'..'\u0CFF' -> kannada++
            in '\u0B80'..'\u0BFF' -> tamil++
            in '\u0C00'..'\u0C7F' -> telugu++
            in 'a'..'z', in 'A'..'Z', in '\u00C0'..'\u024F' -> latin++
        }
    }
    val scriptCounts = listOf(
        bengali to TranslateLanguage.BENGALI,
        devanagari to TranslateLanguage.HINDI,
        // Urdu-specific letters vs plain Arabic.
        arabic to if (t.any { it in "\u0679\u0688\u0691\u06D2\u06BE" })
            TranslateLanguage.URDU else TranslateLanguage.ARABIC,
        // Kana wins over Han: Japanese mixes both, Chinese has
        // no kana, so kana presence decides before the majority.
        kana to TranslateLanguage.JAPANESE,
        han to TranslateLanguage.CHINESE,
        hangul to TranslateLanguage.KOREAN,
        thai to TranslateLanguage.THAI,
        greek to TranslateLanguage.GREEK,
        hebrew to TranslateLanguage.HEBREW,
        georgian to TranslateLanguage.GEORGIAN,
        // Cyrillic is shared (Russian/Ukrainian/Belarusian/
        // Bulgarian/Macedonian); Russian is the best default.
        cyrillic to TranslateLanguage.RUSSIAN,
        gujarati to TranslateLanguage.GUJARATI,
        kannada to TranslateLanguage.KANNADA,
        tamil to TranslateLanguage.TAMIL,
        telugu to TranslateLanguage.TELUGU
    )
    val (scriptMax, scriptLang) = scriptCounts.maxByOrNull { it.first }!!
    if (kana > 0 && kana + han >= latin) return TranslateLanguage.JAPANESE
    if (scriptMax > 0 && scriptMax >= latin) return scriptLang
    if (latin == 0) return null
    // Latin script: score stopwords; English is the default.
    val words = t.lowercase().split(Regex("[^a-z\u00e0-\u024f]+")).filter { it.isNotEmpty() }.toSet()
    fun score(vararg ws: String) = ws.count { it in words }
    val es = score("el", "la", "los", "las", "de", "que", "es", "en", "una", "por", "para", "con", "gracias", "hola")
    val fr = score("le", "la", "les", "de", "est", "je", "tu", "une", "pour", "avec", "merci", "bonjour", "dans")
    val de = score("der", "die", "das", "und", "ist", "ich", "ein", "eine", "für", "mit", "danke", "nicht", "auf")
    val best = maxOf(es, fr, de)
    if (best < 2) return TranslateLanguage.ENGLISH
    return when (best) {
        es -> TranslateLanguage.SPANISH
        fr -> TranslateLanguage.FRENCH
        else -> TranslateLanguage.GERMAN
    }
}

/**
 * Gboard-style translator header above the keyboard: language bar
 * (source dropdown | swap | target dropdown), typed source text with live
 * translated preview. Keyboard typing edits [input] (intercepted by
 * KeyboardRootView); check / enter inserts, X closes. On-device ML Kit
 * only — typing never leaves the phone; language pack downloads once.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TranslateHeaderView(
    sizePercent: Int = 85,
    engine: String = "mlkit",
    translationMode: String = "idiomatic",
    onTranslationModeChange: (String) -> Unit = {},
    initialSourceCode: String = "auto",
    initialTargetCode: String = "bn",
    initialTargetExplicit: Boolean = false,
    onLanguagesChange: (String, String, Boolean) -> Unit = { _, _, _ -> },
    geminiModel: String = "gemini-3.5-flash-lite",
    groqModel: String = "openai/gpt-oss-20b",
    isPasswordField: Boolean = false,
    isIncognitoMode: Boolean = false,
    // Number/phone/datetime editor: service blocks composing and
    // commit there like password fields, but the panel never knew,
    // so cloud translation still sent the source text and Enter
    // cleared it without inserting (bug hunt 2026-12-12).
    isSensitiveEditor: Boolean = false,
    input: String,
    onInputChange: (String) -> Unit,
    confirmRequest: Int,
    onClose: () -> Unit,
    onInsertText: (String) -> Unit,
    onComposingText: (String) -> Unit = {},
    onCommitComposing: () -> Unit = {},
    onCancelComposing: () -> Unit = {},
    onSourceLanguageChange: (String) -> Unit = {},
    onStatusChange: (String) -> Unit = {},
    packRetryRequest: Int = 0,
    cursorIndex: Int = input.length,
    onCursorTap: (Int) -> Unit = {},
    onReplaceDisplayRange: (Int, Int, String) -> Unit = { _, _, _ -> },
    onPasteText: (String) -> Unit = {},
    sessionKey: Int = 0,
    modifier: Modifier = Modifier
) {
    val colorScheme = KiebordTheme.colorScheme
    // Adaptive: follows current keyboard theme accent (Material You dynamic
    // primary on adaptive themes, theme accent/enter color otherwise).
    val accent = colorScheme.effectiveActiveOptionHighlight
    // Chip/swap label must stay visible on every theme's accent.
    val onAccent = ThemeColorUtils.ensureContrast(
        if (colorScheme.accentForeground != Color.Unspecified) colorScheme.accentForeground else colorScheme.actionKeyForeground,
        accent, minContrast = 3.0f
    )
    val compactBar = sizePercent <= 70
    // Large restores the exact v21 dimensions: v21 rendered this two-row
    // design at scale 0.70 (its default percent), but v22 raised the
    // default to 85, making pills/swap/typing bar oversized ("mota").
    // Compact keeps its own percent scale, unchanged.
    val scale = if (compactBar) sizePercent.coerceIn(60, 110) / 100f else 0.70f
    // First ever open: source Auto, target Bangla (BN). After that the
    // user's last pick is restored from preferences on every reopen.
    var source by remember {
        mutableStateOf(
            if (initialSourceCode == AUTO_LANGUAGE.code) AUTO_LANGUAGE
            else LANGUAGES.firstOrNull { it.code == initialSourceCode } ?: AUTO_LANGUAGE
        )
    }
    var target by remember {
        mutableStateOf(LANGUAGES.firstOrNull { it.code == initialTargetCode } ?: LANGUAGES[0])
    }
    // Once the user picks a target explicitly it must stick — Auto
    // detection must never flip it back (e.g. choosing Bangla while the
    // empty-input assumption is Bangla flipped the pill to English).
    var targetExplicit by remember { mutableStateOf(initialTargetExplicit) }
    // Persisted pair can arrive AFTER first composition (panel opened
    // before DataStore's first emission right after IME process start):
    // remember{} captured Auto->BN defaults and the real saved pair was
    // ignored for that whole composition. Re-sync from the initial
    // props until the user picks/swaps in this composition; after that
    // the user's pick is authoritative (its own prefs echo must not
    // stomp a newer pick).
    var pairTouchedByUser by remember { mutableStateOf(false) }
    LaunchedEffect(initialSourceCode, initialTargetCode, initialTargetExplicit) {
        if (!pairTouchedByUser) {
            source = if (initialSourceCode == AUTO_LANGUAGE.code) AUTO_LANGUAGE
                else LANGUAGES.firstOrNull { it.code == initialSourceCode } ?: AUTO_LANGUAGE
            target = LANGUAGES.firstOrNull { it.code == initialTargetCode } ?: LANGUAGES[0]
            targetExplicit = initialTargetExplicit
        }
    }
    var pickerForSource by remember { mutableStateOf<Boolean?>(null) }
    // Toggle guard: tapping the chip while the popup is open fires BOTH
    // popup outside-dismiss and the chip click; without this the click
    // immediately reopened it, so second press never closed the popup.
    var popupDismissedAt by remember { mutableStateOf(0L) }
    fun togglePicker(forSource: Boolean) {
        if (System.currentTimeMillis() - popupDismissedAt < 350) return
        pickerForSource = if (pickerForSource == forSource) null else forSource
    }
    // Kept during picker exit animation so content does not vanish first.
    var lastPickerForSource by remember { mutableStateOf(true) }
    LaunchedEffect(pickerForSource) { pickerForSource?.let { lastPickerForSource = it } }
    var output by remember { mutableStateOf("") }
    // Which input+pair+mode `output` was produced for. Without this, editing
    // the source then pressing Enter/X/swap before the new translation
    // landed committed the OLD translation and cleared the new source.
    var outputFor by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    // Gemini working indicator: Idle (dim) / Working (pulsing sparkle +
    // shimmer) / Done (green flash) / Error (amber). Overlay only.
    var geminiState by remember { mutableStateOf(GeminiIndicatorState.Idle) }
    // Quota saver: same text+mode+pair never re-requests Gemini.
    val geminiCache = remember { mutableMapOf<String, String>() }
    var activeProvider by remember(engine) { mutableStateOf(if (engine == "auto") "groq" else engine) }
    var geminiWorkingSince by remember { mutableStateOf(0L) }
    LaunchedEffect(geminiState, geminiWorkingSince) {
        when (geminiState) {
            GeminiIndicatorState.Working -> {}
            GeminiIndicatorState.Done -> { delay(800); geminiState = GeminiIndicatorState.Idle }
            GeminiIndicatorState.Error -> { delay(1400); geminiState = GeminiIndicatorState.Idle }
            GeminiIndicatorState.Idle -> {}
        }
    }
    var geminiAppliedFor by remember { mutableStateOf("") }
    // Mode change alone does NOT re-translate (user correction): the
    // selected mode applies only when the provider logo is tapped
    // (regenerate). appliedMode is what translation actually uses.
    var appliedMode by remember { mutableStateOf(translationMode) }
    // Saved mode can arrive after first composition (DataStore
    // not emitted yet at IME start): without re-sync a saved
    // Literal still sent cloud requests until the logo tap
    // (bug hunt 2026-12-12). Once the user changes mode in the
    // popup, the logo-tap rule owns appliedMode again.
    var modeTouchedByUser by remember { mutableStateOf(false) }
    LaunchedEffect(translationMode) {
        if (!modeTouchedByUser) appliedMode = translationMode
    }
    var regenCounter by remember { mutableStateOf(0) }
    var consumedRegen by remember { mutableStateOf(0) }
    var packRetry by remember { mutableStateOf(0) }
    // Status strip tap (pack download failed) retries the download.
    LaunchedEffect(packRetryRequest) { if (packRetryRequest > 0) packRetry++ }
    // Auto source: detect from typed text; target stays user-selected,
    // flipped to Bangla/English opposite when it equals the detected
    // language (Auto must never fall into same-language correction).
    val isAutoSource = source.code == AUTO_LANGUAGE.code
    val detectedCode = if (isAutoSource) detectTranslateLanguage(input) else null
    val effectiveSource = when {
        !isAutoSource -> source
        detectedCode != null -> LANGUAGES.firstOrNull { it.code == detectedCode } ?: LANGUAGES[1]
        // Empty input: assume English so default Auto -> Bangla (BN)
        // shows on first open instead of flipping to English.
        else -> LANGUAGES[1]
    }
    val effectiveTarget = if (isAutoSource && !targetExplicit && target.code == effectiveSource.code) {
        if (effectiveSource.code == TranslateLanguage.BENGALI) LANGUAGES[1] else LANGUAGES[0]
    } else target
    // Reverse FROM/TO (bar swap + Compact chip long-press).
    // Auto -> BN reverses to BN -> EN. Auto -> other target reverses
    // that target with the detected language, or BN when nothing is
    // detected yet (never same-language).
    fun swapLanguages() {
        pairTouchedByUser = true
        if (isAutoSource) {
            // Reverse the pair actually on screen: with Auto + Bangla
            // typed, raw target is BN but effective target flipped to EN,
            // so reversing raw target gave BN->EN again (not reversed).
            val oldTarget = effectiveTarget
            target = when {
                detectedCode != null && detectedCode != oldTarget.code ->
                    LANGUAGES.firstOrNull { it.code == detectedCode } ?: LANGUAGES[0]
                oldTarget.code == TranslateLanguage.BENGALI -> LANGUAGES[1]
                else -> LANGUAGES[0]
            }
            source = oldTarget
        } else {
            val oldSource = source
            source = target; target = oldSource
        }
        targetExplicit = true
        onLanguagesChange(source.code, target.code, true)
        // Only a fresh output becomes the new source; a stale one would
        // replace the user's edited text with the old translation.
        val freshKey = "$appliedMode|${effectiveSource.code}>${effectiveTarget.code}|${input.trim()}"
        if (output.isNotBlank() && outputFor == freshKey) onInputChange(output)
        output = ""; outputFor = ""
    }
    // Pack state is keyed by the EFFECTIVE pair: with Auto source the raw
    // source code is "auto", which never matches a downloaded pair and
    // left the header stuck on "Downloading..." after a language change.
    val effectivePair = "${effectiveSource.code}-${effectiveTarget.code}"
    var packReady by remember(effectivePair) {
        mutableStateOf(effectiveSource.code == effectiveTarget.code || effectivePair in readyPairs)
    }
    var packError by remember(effectivePair) { mutableStateOf("") }
    // ML Kit gives no download progress callback, so progress is estimated
    // from elapsed time (asymptotic, capped at 95% until success = 100%).
    var packProgress by remember(effectivePair) { mutableStateOf(if (packReady) 1f else 0f) }
    var packElapsedSec by remember(effectivePair) { mutableStateOf(0) }
    // All translator messages (status / pack download / pack error) go to
    // the reserved bottom strip in the parent — never grow the bar.
    LaunchedEffect(status, packError, packReady, packProgress) {
        onStatusChange(when {
            packError.isNotEmpty() -> packError
            status.isNotEmpty() -> status
            !packReady -> "Downloading language pack\u2026"
            else -> ""
        })
    }
    val currentPair by rememberUpdatedState(effectivePair)
    val currentInput by rememberUpdatedState(input)
    // Async translation (ML Kit callback / cloud coroutine) belongs
    // to the editor session it started in: a result completing
    // after switching field must not land in the new editor (incl.
    // password/incognito, where composing is blocked entirely).
    val currentSession by rememberUpdatedState(sessionKey)
    val sensitiveEditor = isPasswordField || isIncognitoMode || isSensitiveEditor
    val currentSensitive by rememberUpdatedState(sensitiveEditor)
    // Keyboard layout must match the source language (Bangla source = Bangla typing).
    // Auto: never force a layout switch — user types Bangla (Avro display
    // is Bangla script) or English on whichever layout they are on.
    LaunchedEffect(source) { if (!isAutoSource) onSourceLanguageChange(source.code) }
    val currentOutput by rememberUpdatedState(output)
    var selection by remember { mutableStateOf<IntRange?>(null) }
    var showActions by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var offlineErrorShown by remember { mutableStateOf(false) }
    // Incognito fields promise no personalized learning: on-device only,
    // same as password fields. Source text must not go to Gemini/Groq.
    // Literal mode is on-device ML Kit only (user 2026-12-10: cloud
    // word-for-word output was worse than the phone's own result), so no
    // Gemini/Groq request in Literal; Idiomatic keeps the cloud path.
    // cloudEngine (logo/padding) stays true in Literal so the logo tap
    // can still apply Idiomatic and regenerate — design unchanged.
    val cloudEngine = (engine == "gemini" || engine == "groq" || engine == "auto") && !sensitiveEditor
    val useGemini = cloudTranslationAllowed(engine, appliedMode, isPasswordField, isIncognitoMode, isSensitiveEditor)
    LaunchedEffect(input) { selection = null }

    val translator = remember(effectiveSource, effectiveTarget) {
        // ML Kit throws if source == target; never let that crash the IME.
        if (effectiveSource.code == effectiveTarget.code) null else try {
            Translation.getClient(
                TranslatorOptions.Builder()
                    .setSourceLanguage(effectiveSource.code)
                    .setTargetLanguage(effectiveTarget.code)
                    .build()
            )
        } catch (_: Throwable) { null }
    }
    DisposableEffect(translator) { onDispose { try { translator?.close() } catch (_: Throwable) {} } }

    // Preload the language pack as soon as the header opens / pair changes,
    // so typing does not wait on a download. Pack downloads once, then the
    // translator works fully offline.
    LaunchedEffect(effectivePair, packRetry) {
        val pair = effectivePair
        // Language changed: always start from a clean state for this pair.
        packError = ""; packElapsedSec = 0; busy = false
        if (pair in readyPairs || effectiveSource.code == effectiveTarget.code) {
            packReady = true; packProgress = 1f; return@LaunchedEffect
        }
        packReady = false; packProgress = 0f
        val client = translator
        if (client == null) { packReady = true; packProgress = 1f; return@LaunchedEffect }
        val startedAt = System.currentTimeMillis()
        var finished = false
        val ticker = launch {
            while (isActive && !finished) {
                val elapsedMs = System.currentTimeMillis() - startedAt
                packElapsedSec = (elapsedMs / 1000).toInt()
                packProgress = (0.95f * (1f - kotlin.math.exp(-elapsedMs / 15000f))).coerceIn(0f, 0.95f)
                if (elapsedMs > 60_000 && currentPair == pair) {
                    // No callback for 60s: stop pretending, offer retry.
                    finished = true
                    packError = "Language pack download failed \u2014 tap to retry"
                    break
                }
                delay(250)
            }
        }
        client.downloadModelIfNeeded(DownloadConditions.Builder().build())
            .addOnSuccessListener {
                finished = true; ticker.cancel()
                readyPairs.add(pair)
                // Ignore stale callbacks from a previous language pair.
                if (currentPair == pair) { packReady = true; packError = ""; packProgress = 1f }
            }
            .addOnFailureListener { e ->
                finished = true; ticker.cancel()
                if (currentPair == pair) {
                    packError = "Language pack download failed \u2014 tap to retry"
                }
            }
    }

    fun mlKitTranslate(text: String, fallbackNote: String = "", appliedKey: String = text) {
        if (sensitiveEditor) return
        val client = translator
        val pair = effectivePair
        val requestSession = sessionKey
        if (client == null) {
            output = text; outputFor = appliedKey; status = fallbackNote; busy = false; return
        }
        try {
        client.translate(text)
            .addOnSuccessListener { result ->
                // Pair guard: a stale result from the previous language
                // pair must not land in the send box after a pair change
                // with unchanged input. Error status (offline/cloud) is
                // not erased by the on-device result arriving after it.
                if (currentSession == requestSession && !currentSensitive &&
                    currentInput.trim() == text && currentPair == pair && geminiAppliedFor != appliedKey) {
                    output = result; outputFor = appliedKey
                    if (fallbackNote.isNotEmpty() || status.isEmpty()) status = fallbackNote
                    busy = false
                }
            }
            .addOnFailureListener { e ->
                // Same guard as success: a slow ML Kit failure must not
                // stamp "on-device result shown" over a cloud/cache result.
                if (currentSession == requestSession && !currentSensitive &&
                    currentInput.trim() == text && currentPair == pair && geminiAppliedFor != appliedKey) {
                    status = "No translation found \u2014 on-device result shown"
                    busy = false
                }
            }
        } catch (_: Throwable) {
            if (currentSession == requestSession && !currentSensitive &&
                currentInput.trim() == text && currentPair == pair && geminiAppliedFor != appliedKey) {
                status = "No translation found \u2014 on-device result shown"; busy = false
            }
        }
    }

    // Pair changed: previous Gemini result must not block ML Kit for the
    // new pair (e.g. Bangla->Bangla corrected, then target -> English).
    LaunchedEffect(effectiveSource, effectiveTarget) {
        geminiAppliedFor = ""; output = ""; outputFor = ""; status = ""; busy = false
        geminiState = GeminiIndicatorState.Idle
    }

    // Pack finishing must not restart the effect below: packReady
    // in its keys cancelled an in-flight Gemini/Groq request and
    // sent a second identical one (wasted quota). This separate
    // effect only fills in the on-device result; the cloud guard
    // (geminiAppliedFor) keeps it from overwriting a cloud result.
    LaunchedEffect(packReady) {
        if (!packReady) return@LaunchedEffect
        val text = input.trim()
        if (text.isEmpty()) return@LaunchedEffect
        if (!isAutoSource && source.code == target.code) return@LaunchedEffect
        val appliedKey = "$appliedMode|${effectiveSource.code}>${effectiveTarget.code}|$text"
        if (geminiAppliedFor != appliedKey) {
            mlKitTranslate(text, appliedKey = appliedKey)
        }
    }

    // sessionKey/geminiModel/groqModel must be keys: keep-open field
    // switch (or returning from Settings with a fixed key/model) left
    // the in-flight result discarded by the session guard below with
    // the indicator stuck on Working and no retry for the same text.
    LaunchedEffect(input, effectiveSource, effectiveTarget, engine, appliedMode, regenCounter, isPasswordField, isIncognitoMode, isSensitiveEditor, sessionKey, geminiModel, groqModel) {
        val requestSession = sessionKey
        if (sensitiveEditor) {
            // No translation/composing into password/incognito.
            output = ""; outputFor = ""; busy = false
            geminiState = GeminiIndicatorState.Idle
            return@LaunchedEffect
        }
        // Only the logo-tap run bypasses cache/debounce; later typing
        // keeps the quota saver.
        val isRegen = regenCounter != consumedRegen
        consumedRegen = regenCounter
        val text = input.trim()
        if (text.isEmpty()) {
            output = ""; status = ""; busy = false; geminiAppliedFor = ""
            geminiState = GeminiIndicatorState.Idle
            return@LaunchedEffect
        }
        // Same language both sides (Bangla->Bangla, English->English) =
        // spelling/grammar correction mode, no translation. ML Kit cannot
        // do same-language (client is null), so instant output is the
        // typed text itself and Gemini corrects it.
        val correctionMode = !isAutoSource && source.code == target.code
        val geminiAppliedKey = "$appliedMode|${effectiveSource.code}>${effectiveTarget.code}|$text"
        // Source edited: the previous output is stale. Clear it (and its
        // composing text in the editor) so Enter/X/close cannot commit it
        // while the new translation is still pending.
        if (output.isNotEmpty() && outputFor != geminiAppliedKey) { output = ""; outputFor = "" }
        // Connectivity checked BEFORE the on-device call so the offline
        // note rides with its result; setting it afterwards was erased
        // when the ML Kit callback landed moments later.
        val online = if (!useGemini) true else try {
            val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
                as? android.net.ConnectivityManager
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        } catch (_: Throwable) { true }
        val offlineNote = if (useGemini && !online)
            "No internet \u2014 on-device result shown" else ""
        // Hybrid: ML Kit instant composing first (realtime feel), then
        // Gemini translation replaces it when it arrives — only if the
        // source text is unchanged. Typing again cancels this effect
        // (stale Gemini request abandoned, result discarded).
        if (correctionMode) {
            if (geminiAppliedFor != geminiAppliedKey) { output = text; outputFor = geminiAppliedKey; status = offlineNote }
        } else if (packReady) mlKitTranslate(text, fallbackNote = offlineNote, appliedKey = geminiAppliedKey)
        if (!useGemini) {
            geminiState = GeminiIndicatorState.Idle
            // Literal is on-device by choice — no API-key nag there.
            if (correctionMode && appliedMode != "literal") status = "Add API key in Settings for better translation"
            if (!packReady) busy = false
            return@LaunchedEffect
        }
        // Offline: no cloud request at all, on-device result stays.
        // The note was already handed to the ML Kit call above (or set
        // directly when no on-device call runs: pack not ready).
        if (!online) {
            if (!packReady && !correctionMode) status = offlineNote
            offlineErrorShown = true
            geminiState = GeminiIndicatorState.Idle
            busy = false
            return@LaunchedEffect
        }
        offlineErrorShown = false
        // Indicator starts at debounce, not only when the request fires,
        // so the user sees Gemini is on it right after typing stops.
        geminiWorkingSince = System.currentTimeMillis()
        activeProvider = if (engine == "auto") "groq" else engine
        geminiState = GeminiIndicatorState.Working
        // Gemini translation (opt-in, user's own key): ONLY this translator
        // source text is sent, only in translator mode, never password
        // fields or general keyboard typing. No key / error -> ML Kit stays.
        // Auto: Groq primary, Gemini fallback. Gemini-only/Groq-only use
        // exactly that provider (no other key needed).
        val groqKey = try { withContext(Dispatchers.IO) {
            com.codepotro.borno.data.GroqKeyStore.load(context) } } catch (_: Throwable) { null }
        val geminiOnlyKey = try { withContext(Dispatchers.IO) {
            GeminiKeyStore.load(context) } } catch (_: Throwable) { null }
        val effectiveEngine = when {
            engine == "auto" && !groqKey.isNullOrBlank() -> "groq"
            engine == "auto" -> "gemini"
            else -> engine
        }
        val geminiKey = if (effectiveEngine == "groq") groqKey else geminiOnlyKey
        // Each provider uses ONLY its own saved model (shared field made
        // Groq/Gemini overwrite each other).
        val providerModel = resolveProviderModel(effectiveEngine, geminiModel, groqModel)
        val providerCacheKey = providerCacheKey(engine, effectiveEngine, providerModel, geminiAppliedKey)
        activeProvider = effectiveEngine
        if (geminiKey == null) {
            // Always explain the amber indicator, even when the on-device
            // pack is ready and a result is showing.
            status = "Add API key in Settings for better translation"; busy = false
            geminiState = GeminiIndicatorState.Error
            return@LaunchedEffect
        }
        if (!isRegen) geminiCache[providerCacheKey]?.let { cached ->
            output = cached; outputFor = geminiAppliedKey; status = ""; busy = false
            geminiAppliedFor = geminiAppliedKey
            geminiState = GeminiIndicatorState.Done
            com.codepotro.borno.data.DebugLog.log(context, "gemini cache hit, no request")
            return@LaunchedEffect
        }
        // Quota saver: one request after typing stops (900ms), not per
        // keystroke. Sentence end (space/punctuation) triggers sooner.
        // Logo-tap regenerate: immediate, no debounce.
        if (!isRegen) delay(if (input.lastOrNull() in listOf(' ', '.', '!', '?', '।', ',') || text.lastOrNull() in listOf('.', '!', '?', '।', ',')) 450 else 900)
        if (currentInput.trim() != text || currentSession != requestSession || currentSensitive) {
            // Discarded run must not leave the indicator on Working;
            // the superseding effect run sets its own state.
            if (isActive && geminiState == GeminiIndicatorState.Working) {
                geminiState = GeminiIndicatorState.Idle
            }
            return@LaunchedEffect
        }
        busy = true
        val geminiT0 = System.currentTimeMillis()
        var resultCacheKey = providerCacheKey
        var (result, geminiError) = try {
            when (effectiveEngine) {
                "groq" -> groqTranslate(geminiKey, providerModel, text, effectiveSource.label, effectiveTarget.label, appliedMode)
                else -> geminiTranslate(geminiKey, providerModel, text, effectiveSource.label, effectiveTarget.label, appliedMode)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            null to e.javaClass.simpleName
        }
        // Credit state for Settings: a 429 here is the same
        // exhausted credit the voice path sees.
        if (result == null && geminiError.contains("429")) {
            com.codepotro.borno.data.ProviderQuotaState.recordQuotaHit(
                context, effectiveEngine, System.currentTimeMillis())
        }
        if (result == null && engine == "auto") {
            // Settings promises "Groq first, Gemini backup": a bad/expired
            // primary key (401/403) or 5xx must fall back too, not only 429.
            // Quota fallback: try the other provider once if its key exists.
            try {
                val otherKey = withContext(Dispatchers.IO) {
                    if (effectiveEngine == "groq") GeminiKeyStore.load(context)
                    else com.codepotro.borno.data.GroqKeyStore.load(context)
                }
                if (!otherKey.isNullOrBlank() && currentInput.trim() == text &&
                    currentSession == requestSession && !currentSensitive) {
                    activeProvider = if (effectiveEngine == "groq") "gemini" else "groq"
                    geminiState = GeminiIndicatorState.Working
                    val fb = if (effectiveEngine == "groq")
                        geminiTranslate(otherKey, resolveProviderModel("gemini", geminiModel, groqModel), text, effectiveSource.label, effectiveTarget.label, appliedMode)
                    else groqTranslate(otherKey, resolveProviderModel("groq", geminiModel, groqModel), text, effectiveSource.label, effectiveTarget.label, appliedMode)
                    if (fb.first == null && fb.second.contains("429")) {
                        com.codepotro.borno.data.ProviderQuotaState.recordQuotaHit(
                            context, activeProvider, System.currentTimeMillis())
                    }
                    if (fb.first != null) {
                        result = fb.first; geminiError = ""
                        // Cache under the provider that actually answered,
                        // not the failed primary's key.
                        val fbEngine = if (effectiveEngine == "groq") "gemini" else "groq"
                        resultCacheKey = providerCacheKey(
                            fbEngine, fbEngine, resolveProviderModel(fbEngine, geminiModel, groqModel), geminiAppliedKey)
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Throwable) {}
        }
        if (currentInput.trim() != text || currentSession != requestSession || currentSensitive) {
            busy = false
            if (isActive && geminiState == GeminiIndicatorState.Working) {
                geminiState = GeminiIndicatorState.Idle
            }
            return@LaunchedEffect
        }
        busy = false
        com.codepotro.borno.data.DebugLog.log(context,
            "$effectiveEngine model=$providerModel mode=$appliedMode " +
            if (result != null) "OK ${System.currentTimeMillis() - geminiT0}ms"
            else "FAIL $geminiError ${System.currentTimeMillis() - geminiT0}ms")
        geminiState = if (result != null) GeminiIndicatorState.Done else GeminiIndicatorState.Error
        if (result != null) {
            com.codepotro.borno.data.ProviderQuotaState.recordSuccess(
                context, activeProvider, System.currentTimeMillis())
            // Cap the cache: keys embed the full source text,
            // unbounded growth in a long-lived IME process
            // (bug hunt 2026-12-12).
            if (geminiCache.size > 50) geminiCache.clear()
            geminiCache[resultCacheKey] = result
            // Auto-mode fallback success must also answer the
            // primary key lookup, else re-typing the same text
            // re-hits the exhausted primary and the fallback.
            if (resultCacheKey != providerCacheKey) {
                geminiCache[providerCacheKey] = result
            }
            geminiAppliedFor = geminiAppliedKey
            output = result; outputFor = geminiAppliedKey; status = ""
        } else {
            // Always show WHY amber: error reason was discarded before, so
            // user saw yellow -> grey with no explanation.
            val err = geminiError
            val timedOut = err.contains("SocketTimeout", true) || err.contains("timeout", true)
            val noNet = listOf("UnknownHost", "ConnectException", "Unable to resolve", "Network is unreachable", "Failed to connect")
                .any { err.contains(it, ignoreCase = true) }
            status = when {
                timedOut -> "Taking too long \u2014 on-device result shown"
                noNet -> "No internet \u2014 on-device result shown"
                err.contains("429") -> "Daily limit reached \u2014 on-device result shown"
                err.contains("empty key") -> "Add API key in Settings for better translation"
                err.contains("401") || err.contains("403") || err.contains("400") || err.contains("404") ->
                    "API key not working \u2014 check Settings"
                else -> "No translation found \u2014 on-device result shown"
            }
        }
    }

    // Live translated composing text in the editor/send box (Gboard-style).
    // sessionKey: kept translator reopening in a new editor must re-send
    // the composing text even if output did not change.
    // Composing must REPLACE, never append: send each distinct output
    // once, and nothing after confirm/close (a late setComposingText("")
    // after finishComposingText would start a new composing region and
    // the next output would append beside the committed text).
    var composingClosed by remember { mutableStateOf(false) }
    // (sessionKey, text): the same output must be re-sent once into a
    // NEW editor session, so dedupe is per session, not per text alone.
    var lastComposingSent by remember { mutableStateOf<Pair<Int, String>?>(null) }
    LaunchedEffect(output, sessionKey, sensitiveEditor) {
        if (composingClosed) return@LaunchedEffect
        if (sensitiveEditor) return@LaunchedEffect
        // Initial empty output: sending setComposingText("") here erased
        // the editor's uncommitted composing word on translator open.
        // Empty only clears a translation we previously sent.
        if (output.isEmpty() && lastComposingSent?.second.isNullOrEmpty()) return@LaunchedEffect
        if (lastComposingSent?.first == sessionKey && output == lastComposingSent?.second) return@LaunchedEffect
        lastComposingSent = sessionKey to output
        onComposingText(output)
    }

    fun confirm() {
        if (sensitiveEditor) return
        // Enter commits the translated text and clears the source, but the
        // translator STAYS OPEN for the next line. Only X closes it.
        // Stale output (source edited, new translation pending) never
        // commits and never clears the edited source.
        val freshKey = "$appliedMode|${effectiveSource.code}>${effectiveTarget.code}|${input.trim()}"
        if (outputFor != freshKey) return
        val text = currentOutput.trim()
        if (text.isNotEmpty()) {
            composingClosed = true
            onCommitComposing()
            onInputChange("")
            output = ""; outputFor = ""
            lastComposingSent = sessionKey to ""
            composingClosed = false
        }
    }

    LaunchedEffect(confirmRequest) {
        if (confirmRequest > 0) confirm()
    }

    var panelHeightPx by remember { mutableStateOf(0) }
    Column(
        modifier = modifier
            .onSizeChanged { panelHeightPx = it.height }
            .fillMaxWidth()
            // No animateContentSize: it ran on its own timing, so the card
            // background closed after the content. Outer expand/shrink is
            // the single animation for card + background together.
            .padding(horizontal = (12 * scale).dp, vertical = (6 * scale).dp)
    ) {
        // First-design alignment: full-width language pills left/right,
        // swap circle center, X close circle right.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((10 * scale).dp)) {
            // Compact: fixed short chip (Auto / EN / BN) so detection never
            // widens it and typing keeps the flexible space. Detected
            // language is shown inside the picker popup instead.
            if (compactBar) {
                // Approved compact design: ONE chip "Auto \u21c4 EN \u25be"
                // + typing + sparkle. No separate pills/swap/X.
                val srcShort = if (isAutoSource) "Auto" else source.code.uppercase()
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(accent)
                        // Tap: language popup (as before). Long-press:
                        // reverse FROM/TO.
                        .combinedClickable(
                            onClick = { togglePicker(true) },
                            onLongClick = { swapLanguages() }
                        )
                        .padding(horizontal = (13 * scale).dp, vertical = (13 * scale).dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "$srcShort \u21c4 ${effectiveTarget.code.uppercase()} \u25be",
                        color = onAccent, fontSize = (15 * scale).sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1
                    )
                }
            } else {
            LangDropdown(
                if (isAutoSource && detectedCode != null) "Auto \u00b7 ${effectiveSource.label}" else source.label,
                colorScheme.keyBackground, colorScheme.keyForeground,
                Modifier.weight(1f), scale) {
                togglePicker(true)
            }
            Box(
                modifier = Modifier.size((48 * scale).dp).clip(CircleShape)
                    .background(accent)
                    .clickable { swapLanguages() },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Outlined.SwapHoriz, "Swap languages", tint = onAccent, modifier = Modifier.size((24 * scale).dp)) }
            LangDropdown(effectiveTarget.label, colorScheme.keyBackground, colorScheme.keyForeground, Modifier.weight(1f), scale) {
                togglePicker(false)
            }
            }
            if (compactBar) {
                TranslateTypingBar(
                    compactBar = true, scale = scale, input = input,
                    cursorIndex = cursorIndex, cloudEngine = cloudEngine,
                    geminiState = geminiState, activeProvider = activeProvider,
                    selection = selection,
                    onSelectionChange = { selection = it },
                    onShowActionsChange = { showActions = it },
                    onCursorTap = onCursorTap,
                    onRegenerate = {
                        // Tap logo = regenerate with selected mode.
                        appliedMode = translationMode
                        geminiAppliedFor = ""
                        regenCounter++
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            // Compact has no X: the toolbar translator icon toggles it
            // closed, and typing keeps the extra space. Large keeps X.
            if (!compactBar) {
                Box(
                    modifier = Modifier.size((48 * scale).dp).clip(CircleShape)
                        .background(colorScheme.keyBackground)
                        .clickable { composingClosed = true; onCommitComposing(); onInputChange(""); onClose() },
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Filled.Close, "Close translator", tint = colorScheme.keyForeground, modifier = Modifier.size((24 * scale).dp)) }
            }
        }

        // Language popup opens BELOW the translator (same chip UI,
        // scrolls inside, no vertical list). Overlays toolbar/keys,
        // panel height never changes, outside tap dismisses.
        if (pickerForSource != null) {
            TranslateLanguagePopup(
                panelHeightPx = panelHeightPx,
                compactBar = compactBar,
                isAutoSource = isAutoSource,
                detectedCode = detectedCode,
                effectiveSource = effectiveSource,
                source = source,
                effectiveTarget = effectiveTarget,
                lastPickerForSource = lastPickerForSource,
                translationMode = translationMode,
                onDismiss = { popupDismissedAt = System.currentTimeMillis(); pickerForSource = null },
                onSelectLanguage = { lang, sectionForSource ->
                    pairTouchedByUser = true
                    if (sectionForSource) {
                        source = lang
                        onLanguagesChange(lang.code, target.code, targetExplicit)
                    } else {
                        target = lang; targetExplicit = true
                        onLanguagesChange(source.code, lang.code, true)
                    }
                    if (!compactBar || !sectionForSource) pickerForSource = null
                },
                onTranslationModeChange = { mode ->
                    modeTouchedByUser = true
                    onTranslationModeChange(mode)
                }
            )
        }
        if (!compactBar) {
            Spacer(Modifier.height((8 * scale).dp))
            TranslateTypingBar(
                compactBar = false, scale = scale, input = input,
                cursorIndex = cursorIndex, cloudEngine = cloudEngine,
                geminiState = geminiState, activeProvider = activeProvider,
                selection = selection,
                onSelectionChange = { selection = it },
                onShowActionsChange = { showActions = it },
                onCursorTap = onCursorTap,
                onRegenerate = {
                    appliedMode = translationMode
                    geminiAppliedFor = ""
                    regenCounter++
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (showActions) {
            TranslateActionsRow(
                input = input,
                selection = selection,
                onSelectionChange = { selection = it },
                onShowActionsChange = { showActions = it },
                onReplaceDisplayRange = onReplaceDisplayRange,
                onPasteText = onPasteText
            )
        }
    }
}



/**
 * Translator typing bar (Compact + Large share this exact UI).
 * Extracted from TranslateHeaderView: that single composable exceeded
 * the 255-register limit of old Android ART verifiers (API <= 28
 * VerifyError on translator open). Design/behaviour unchanged.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TranslateTypingBar(
    compactBar: Boolean,
    scale: Float,
    input: String,
    cursorIndex: Int,
    cloudEngine: Boolean,
    geminiState: GeminiIndicatorState,
    activeProvider: String,
    selection: IntRange?,
    onSelectionChange: (IntRange?) -> Unit,
    onShowActionsChange: (Boolean) -> Unit,
    onCursorTap: (Int) -> Unit,
    onRegenerate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = KiebordTheme.colorScheme
    val accent = colorScheme.effectiveActiveOptionHighlight
        // Long text: bar grows to max 3 lines, then scrolls internally.
        // Keyboard keys keep their size; cursor stays visible via scroll.
        var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
        val lineCount = (textLayout?.lineCount ?: 1).coerceIn(1, if (compactBar) 2 else 3)
        val barHeight = (52 + (lineCount - 1) * 22) * scale
        val scrollState = rememberScrollState()
        val density = LocalDensity.current
        LaunchedEffect(cursorIndex, input, textLayout) {
            val layout = textLayout ?: return@LaunchedEffect
            if (input.isEmpty()) return@LaunchedEffect
            val line = try { layout.getLineForOffset(cursorIndex.coerceIn(0, input.length)) } catch (_: Throwable) { return@LaunchedEffect }
            val top = layout.getLineTop(line).toInt()
            val bottom = layout.getLineBottom(line).toInt()
            // Viewport is bar height minus vertical padding; always keep
            // the cursor line fully visible (long text auto-scrolls
            // internally, max 3 lines shown).
            val viewport = with(density) { (barHeight - 16 * scale).dp.roundToPx() }
                .coerceAtLeast(bottom - top)
            val target = when {
                top < scrollState.value -> top
                bottom > scrollState.value + viewport -> bottom - viewport
                else -> scrollState.value
            }.coerceIn(0, scrollState.maxValue.coerceAtLeast(0))
            if (target != scrollState.value) scrollState.animateScrollTo(target)
        }
        Box(modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().height(barHeight.dp).clip(RoundedCornerShape(26.dp))
                .border(1.dp, colorScheme.keyForeground.copy(alpha = 0.35f), RoundedCornerShape(26.dp))
                .padding(start = (16 * scale).dp, top = (8 * scale).dp, end = ((if (cloudEngine) 40 else 16) * scale).dp, bottom = (8 * scale).dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val cursorAlpha by rememberInfiniteTransition(label = "cursor").animateFloat(
                initialValue = 1f, targetValue = 0f,
                animationSpec = infiniteRepeatable(tween(530), RepeatMode.Reverse), label = "cursorAlpha"
            )
            @Composable
            fun Cursor() {
                Box(
                    Modifier.width(2.dp).height((19 * scale).dp)
                        // Blink alpha in draw layer: reading it in
                        // composition recomposed the bar every frame
                        // (translator flicker, device 2026-12-12).
                        .graphicsLayer { alpha = cursorAlpha }
                        .background(accent)
                )
            }
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth()
                    .verticalScroll(scrollState)
                    .pointerInput(input) {
                        detectTapGestures(
                            onTap = { offset ->
                                onSelectionChange(null); onShowActionsChange(false)
                                val layout = textLayout
                                if (layout != null && input.isNotEmpty()) {
                                    onCursorTap(try { layout.getOffsetForPosition(androidx.compose.ui.geometry.Offset(offset.x, offset.y + scrollState.value)).coerceIn(0, input.length) } catch (_: Throwable) { input.length })
                                } else onCursorTap(0)
                            },
                            onLongPress = { offset ->
                                onShowActionsChange(true)
                                val layout = textLayout
                                if (layout != null && input.isNotEmpty()) {
                                    val idx = try { layout.getOffsetForPosition(androidx.compose.ui.geometry.Offset(offset.x, offset.y + scrollState.value)).coerceIn(0, input.length) } catch (_: Throwable) { input.length }
                                    var a = idx; var b = idx
                                    while (a > 0 && !input[a - 1].isWhitespace()) a--
                                    while (b < input.length && !input[b].isWhitespace()) b++
                                    if (b > a) { onSelectionChange(a until b); onCursorTap(b) }
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                if (input.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Cursor()
                        Spacer(Modifier.width(2.dp))
                        Text(
                            "Type here to translate",
                            color = colorScheme.keyForeground.copy(alpha = 0.45f),
                            fontSize = (15 * scale).sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    val sel = selection
                    val annotated = buildAnnotatedString {
                        append(input)
                        if (sel != null && sel.first >= 0 && sel.last < input.length) {
                            addStyle(
                                SpanStyle(background = accent.copy(alpha = 0.35f)),
                                sel.first, sel.last + 1
                            )
                        }
                    }
                    Text(
                        annotated,
                        color = colorScheme.keyForeground,
                        fontSize = (15 * scale).sp,
                        onTextLayout = { textLayout = it }
                    )
                    val layout = textLayout
                    if (layout != null) {
                        val cur = cursorIndex.coerceIn(0, input.length)
                        val cursorX = try { layout.getHorizontalPosition(cur, usePrimaryDirection = true) } catch (_: Throwable) { 0f }
                        val cursorY = try { layout.getLineTop(layout.getLineForOffset(cur)) } catch (_: Throwable) { 0f }
                        Box(
                            Modifier
                                .offset { IntOffset(cursorX.toInt(), cursorY.toInt()) }
                                .width(2.dp).height((19 * scale).dp)
                                .graphicsLayer { alpha = cursorAlpha }
                                .background(accent)
                        )
                    }
                }
            }
        }
        if (cloudEngine) {
            GeminiIndicator(
                state = geminiState,
                provider = activeProvider,
                fg = colorScheme.keyForeground,
                modifier = Modifier.align(Alignment.CenterEnd)
                    .padding(end = (11 * scale).dp)
                    .clip(CircleShape)
                    .clickable { onRegenerate() }
            )
            if (geminiState == GeminiIndicatorState.Working) {
                GeminiShimmerLine(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .padding(horizontal = 26.dp))
            }
        }
        }
}


/**
 * Language + translation-mode popup below the translator bar.
 * Extracted from TranslateHeaderView for the old-Android register
 * limit (see TranslateTypingBar). Design/behaviour unchanged.
 */
@Composable
private fun TranslateLanguagePopup(
    panelHeightPx: Int,
    compactBar: Boolean,
    isAutoSource: Boolean,
    detectedCode: String?,
    effectiveSource: LangOption,
    source: LangOption,
    effectiveTarget: LangOption,
    lastPickerForSource: Boolean,
    translationMode: String,
    onDismiss: () -> Unit,
    onSelectLanguage: (LangOption, Boolean) -> Unit,
    onTranslationModeChange: (String) -> Unit
) {
    val colorScheme = KiebordTheme.colorScheme
    val accent = colorScheme.effectiveActiveOptionHighlight
    val onAccent = ThemeColorUtils.ensureContrast(
        if (colorScheme.accentForeground != Color.Unspecified) colorScheme.accentForeground else colorScheme.actionKeyForeground,
        accent, minContrast = 3.0f
    )
            // Cap popup height to space below the translator inside
            // the keyboard so its bottom (Translation Mode) is never
            // cut off; content scrolls inside instead.
            val popupDensity = LocalDensity.current
            val panelHeightDp = with(popupDensity) { panelHeightPx.toDp() }
            val popupMaxHeight = (LocalConfiguration.current.screenHeightDp.dp * 0.40f - panelHeightDp - 18.dp)
                .coerceIn(170.dp, 260.dp)
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, panelHeightPx + with(LocalDensity.current) { 6.dp.roundToPx() }),
                onDismissRequest = onDismiss,
                properties = PopupProperties(focusable = false)
            ) {
                // Smooth popup enter (v27): content slide/fade inside
                // final bounds, opaque card, no height change.
                // Popup window itself must be transparent, otherwise
                // its square black background shows at the card's
                // rounded bottom corners (left + right).
                val popupView = LocalView.current
                SideEffect {
                    (popupView.parent as? android.view.View)
                        ?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    popupView.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                }
                PanelSlideIn(slideDistance = 8.dp, durationMillis = 200) {
                  val popupScroll = rememberScrollState()
                  var popupHeightPx by remember { mutableStateOf(0) }
                  Box(Modifier.fillMaxWidth(0.96f)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = popupMaxHeight)
                            .shadow(12.dp, RoundedCornerShape(20.dp))
                            .clip(RoundedCornerShape(20.dp))
                            .background(colorScheme.containerBackground.copy(alpha = 1f))
                            .border(1.dp, colorScheme.keyForeground.copy(alpha = 0.18f), RoundedCornerShape(20.dp))
                            .onSizeChanged { popupHeightPx = it.height }
                            .verticalScroll(popupScroll)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        val forSource = lastPickerForSource
                        if (forSource && isAutoSource && detectedCode != null) {
                            Text(
                                "Detected: ${effectiveSource.label}",
                                color = colorScheme.keyForeground.copy(alpha = 0.7f),
                                fontSize = 12.sp,
                                modifier = Modifier.padding(start = 6.dp, top = 4.dp)
                            )
                        }
                        // Compact chip opens one popup with FROM + TO
                        // sections (approved design); Large keeps the
                        // single list for the tapped pill.
                        val sections = if (compactBar) listOf(true, false) else listOf(forSource)
                        sections.forEach { sectionForSource ->
                        if (compactBar) {
                            Text(
                                if (sectionForSource) "TRANSLATE FROM" else "TRANSLATE TO",
                                color = colorScheme.keyForeground.copy(alpha = 0.6f),
                                fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 6.dp, top = 8.dp)
                            )
                        }
                        val options = if (sectionForSource) listOf(AUTO_LANGUAGE) + LANGUAGES else LANGUAGES
                        // FROM 2 rows / TO 2 rows, horizontal scroll
                        // (user 2026-12-12): columns of two pills
                        // scroll sideways, popup height stays short
                        // even with all 59 languages.
                        Spacer(Modifier.height(6.dp))
                        // Open scrolled to the selected language:
                        // with 59 languages in 2 rows the current
                        // pick was off-screen (bug hunt 2026-12-12).
                        val selectedLang =
                            if (sectionForSource) source else effectiveTarget
                        val selectedColumn =
                            (options.indexOf(selectedLang).coerceAtLeast(0)) / 2
                        val rowDensity = LocalDensity.current
                        val rowScroll = rememberScrollState(
                            initial = with(rowDensity) {
                                (selectedColumn * 102).dp.roundToPx()
                            }
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rowScroll)
                        ) {
                            options.chunked(2).forEach { column ->
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    column.forEach { lang ->
                                        val selected = lang == if (sectionForSource) source else effectiveTarget
                                        LangPill(lang.label,
                                            if (selected) accent else colorScheme.keyBackground,
                                            if (selected) onAccent else colorScheme.keyForeground,
                                            Modifier.width(96.dp)) {
                                            onSelectLanguage(lang, sectionForSource)
                                        }
                                    }
                                    if (column.size == 1) Spacer(Modifier.height(36.dp))
                                }
                            }
                        }
                        }
                        // Translation Mode inside the popup, synced with
                        // Settings (same pref_translator_mode).
                        Text(
                            "TRANSLATION MODE",
                            color = colorScheme.keyForeground.copy(alpha = 0.6f),
                            fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 6.dp, top = 10.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            val idiomatic = translationMode != "literal"
                            LangPill("Idiomatic",
                                if (idiomatic) accent else colorScheme.keyBackground,
                                if (idiomatic) onAccent else colorScheme.keyForeground,
                                Modifier.weight(1f)) { onTranslationModeChange("idiomatic") }
                            LangPill("Literal",
                                if (!idiomatic) accent else colorScheme.keyBackground,
                                if (!idiomatic) onAccent else colorScheme.keyForeground,
                                Modifier.weight(1f)) { onTranslationModeChange("literal") }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    // Thin scroll indicator INSIDE the card's right
                    // edge (adaptive accent colour), inset top/bottom
                    // so it never leaves the popup bounds.
                    if (popupScroll.maxValue > 0 && popupHeightPx > 0) {
                        val density = LocalDensity.current
                        val insetPx = with(density) { 10.dp.toPx() }
                        val trackPx = (popupHeightPx - insetPx * 2).coerceAtLeast(1f)
                        val total = popupHeightPx + popupScroll.maxValue
                        val thumbPx = (trackPx * popupHeightPx / total).coerceAtLeast(with(density) { 24.dp.toPx() })
                        val thumbY = with(density) { (insetPx + (trackPx - thumbPx) * popupScroll.value / popupScroll.maxValue).toDp() }
                        Box(
                            Modifier.align(Alignment.TopEnd)
                                .padding(end = 4.dp)
                                .offset(y = thumbY)
                                .width(3.dp).height(with(density) { thumbPx.toDp() })
                                .clip(RoundedCornerShape(50))
                                .background(accent.copy(alpha = 0.65f))
                        )
                    }
                  }
                }
            }
}


/** Long-press Copy/Paste/Select all/Delete row. Extracted for the
 * old-Android register limit; design/behaviour unchanged. */
@Composable
private fun TranslateActionsRow(
    input: String,
    selection: IntRange?,
    onSelectionChange: (IntRange?) -> Unit,
    onShowActionsChange: (Boolean) -> Unit,
    onReplaceDisplayRange: (Int, Int, String) -> Unit,
    onPasteText: (String) -> Unit
) {
    val colorScheme = KiebordTheme.colorScheme
    val clipboard = LocalClipboardManager.current
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                val sel = selection
                LangPill("Copy", colorScheme.keyBackground, colorScheme.keyForeground, Modifier.weight(1f)) {
                    val text = if (sel != null && sel.first >= 0 && sel.last < input.length) input.substring(sel.first, sel.last + 1) else input
                    if (text.isNotEmpty()) clipboard.setText(AnnotatedString(text))
                    onShowActionsChange(false)
                }
                LangPill("Paste", colorScheme.keyBackground, colorScheme.keyForeground, Modifier.weight(1f)) {
                    val text = clipboard.getText()?.text.orEmpty()
                    if (text.isNotEmpty()) {
                        if (sel != null && sel.first >= 0 && sel.last < input.length) {
                            onReplaceDisplayRange(sel.first, sel.last + 1, text)
                        } else onPasteText(text)
                    }
                    onSelectionChange(null); onShowActionsChange(false)
                }
                LangPill("Select all", colorScheme.keyBackground, colorScheme.keyForeground, Modifier.weight(1f)) {
                    if (input.isNotEmpty()) onSelectionChange(0 until input.length)
                }
                if (sel != null) {
                    LangPill("Delete", colorScheme.keyBackground, colorScheme.keyForeground, Modifier.weight(1f)) {
                        onReplaceDisplayRange(sel.first, sel.last + 1, "")
                        onSelectionChange(null); onShowActionsChange(false)
                    }
                }
            }
}

private enum class GeminiIndicatorState { Idle, Working, Done, Error }

/** 4-point Gemini sparkle path inside a [size] square. */
private fun sparklePath(size: Float): Path {
    val c = size / 2f
    val inner = size * 0.16f
    return Path().apply {
        moveTo(c, 0f)
        quadraticBezierTo(c + inner, c - inner, size, c)
        quadraticBezierTo(c + inner, c + inner, c, size)
        quadraticBezierTo(c - inner, c + inner, 0f, c)
        quadraticBezierTo(c - inner, c - inner, c, 0f)
        close()
    }
}

/**
 * Small Gemini sparkle overlay (top-right of the translator bar).
 * Idle: dim grey, static, no animation (battery). Working: gradient
 * sparkle pulsing + slowly rotating. Done: green check flash.
 * Error: amber sparkle with "!". Pure overlay — never shifts layout.
 */
@Composable
private fun GeminiIndicator(
    state: GeminiIndicatorState,
    fg: Color,
    provider: String = "gemini",
    modifier: Modifier = Modifier
) {
        Box(modifier, contentAlignment = Alignment.Center) {
            when (state) {
                GeminiIndicatorState.Working -> {
                    val transition = rememberInfiniteTransition(label = "geminiPulse")
                    val pulse by transition.animateFloat(
                        initialValue = 0.85f, targetValue = 1.15f,
                        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
                        label = "geminiScale"
                    )
                    val spin by transition.animateFloat(
                        initialValue = 0f, targetValue = 90f,
                        animationSpec = infiniteRepeatable(tween(2400), RepeatMode.Restart),
                        label = "geminiSpin"
                    )
                    Canvas(
                        Modifier.size(20.dp).clip(CircleShape).graphicsLayer {
                            scaleX = pulse; scaleY = pulse; rotationZ = spin
                            alpha = 0.65f + (pulse - 0.85f) / 0.30f * 0.35f
                        }
                    ) {
                        if (provider == "groq") drawGroqSwirl(Color(0xFFF55036))
                        else drawPath(
                            sparklePath(size.minDimension),
                            brush = Brush.linearGradient(
                                listOf(Color(0xFF4285F4), Color(0xFF9B72CB), Color(0xFFD96570))
                            )
                        )
                    }
                }
                GeminiIndicatorState.Done, GeminiIndicatorState.Error -> {
                    val pop = remember(state) { Animatable(0.6f) }
                    LaunchedEffect(state) { pop.animateTo(1.15f, tween(180)); pop.animateTo(1f, tween(160)) }
                    val color = if (state == GeminiIndicatorState.Done) Color(0xFF34A853) else Color(0xFFF9AB00)
                    Canvas(Modifier.size(20.dp).clip(CircleShape).graphicsLayer { scaleX = pop.value; scaleY = pop.value }) {
                        // Done: provider logo itself flashes green
                        // (user preference over a separate tick mark).
                        if (provider == "groq") drawGroqSwirl(color)
                        else drawPath(sparklePath(size.minDimension), color)
                    }
                    if (state == GeminiIndicatorState.Error) {
                        Text("!", color = Color(0xFFF9AB00), fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.offset(x = 7.dp, y = (-5).dp))
                    }
                }
                GeminiIndicatorState.Idle -> {
                    Canvas(Modifier.size(20.dp).clip(CircleShape).graphicsLayer { alpha = 0.35f }) {
                        if (provider == "groq") drawGroqSwirl(fg)
                        else drawPath(sparklePath(size.minDimension), fg)
                    }
                }
            }
        }
}

/** Provider's own model only; stored cross-provider/llama values migrate. */
internal fun resolveProviderModel(engine: String, geminiModel: String, groqModel: String): String =
    if (engine == "groq") {
        groqModel.trim().takeIf { it.isNotBlank() && !it.startsWith("gemini") && !it.startsWith("llama") }
            ?: "openai/gpt-oss-20b"
    } else {
        geminiModel.trim().removePrefix("models/")
            .takeIf { it.startsWith("gemini-") } ?: "gemini-3.5-flash-lite"
    }

/** Cache never serves one provider/model's result for another.
 *  The requested engine is part of the key too: an Auto-mode fallback
 *  result dual-written under the failed primary's key must not be
 *  served later to a single-provider ("Groq only") lookup. */
internal fun providerCacheKey(requestedEngine: String, engine: String, model: String, baseKey: String): String =
    "$requestedEngine>$engine|$model|$baseKey"

/** Groq-style orange circular swirl drawn as vector arcs. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGroqSwirl(color: Color) {
    val r = size.minDimension / 2f
    val c = center
    // Outer broken ring, inset with padding: radius 0.76r + stroke
    // half-width 0.15r = 0.91r max extent, inside the circular clip in
    // every state (grey idle / red-orange working / green done), so no
    // flat box-crop edge ever shows.
    drawArc(color, startAngle = -40f, sweepAngle = 300f, useCenter = false,
        topLeft = androidx.compose.ui.geometry.Offset(c.x - r * 0.76f, c.y - r * 0.76f),
        size = androidx.compose.ui.geometry.Size(r * 1.52f, r * 1.52f),
        style = Stroke(width = r * 0.30f, cap = StrokeCap.Round))
    // inner swirl arc
    drawArc(color, startAngle = 120f, sweepAngle = 260f, useCenter = false,
        topLeft = androidx.compose.ui.geometry.Offset(c.x - r * 0.40f, c.y - r * 0.40f),
        size = androidx.compose.ui.geometry.Size(r * 0.80f, r * 0.80f),
        style = Stroke(width = r * 0.26f, cap = StrokeCap.Round))
    drawCircle(color, radius = r * 0.16f, center = c)
}

/** Thin shimmer sweeping along the translator bar's bottom edge. */
@Composable
private fun GeminiShimmerLine(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "geminiShimmer")
    val sweep by transition.animateFloat(
        initialValue = -0.35f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Restart),
        label = "geminiSweep"
    )
    Box(modifier.height(2.dp).clip(RoundedCornerShape(50))
        .background(Color(0xFF9B72CB).copy(alpha = 0.18f))) {
        Box(
            Modifier.fillMaxWidth(0.35f).height(2.dp)
                .offset { IntOffset((sweep * 900).toInt(), 0) }
                .clip(RoundedCornerShape(50))
                .background(Brush.horizontalGradient(
                    listOf(Color.Transparent, Color(0xFF4285F4), Color(0xFFD96570), Color.Transparent)
                ))
        )
    }
}

@Composable
private fun LangDropdown(label: String, bg: Color, fg: Color, modifier: Modifier = Modifier, scale: Float = 1f, onClick: () -> Unit) {
    Row(
        modifier = modifier.clip(RoundedCornerShape(50)).background(bg)
            .clickable { onClick() }.padding(horizontal = (16 * scale).dp, vertical = (13 * scale).dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = fg, fontSize = (15 * scale).sp, fontWeight = FontWeight.Medium)
        Icon(Icons.Filled.ArrowDropDown, null, tint = fg, modifier = Modifier.size((20 * scale).dp))
    }
}

@Composable
private fun LangPill(label: String, bg: Color, fg: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier.clip(RoundedCornerShape(50)).background(bg)
            .clickable { onClick() }.padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
}


/**
 * Cloud (Gemini/Groq) gate: Idiomatic only. Literal mode runs on-device
 * ML Kit alone — no cloud request, no quota use. Password/incognito
 * fields and the on-device engine never use cloud in any mode.
 * Internal so unit tests can verify the gate.
 */
internal fun cloudTranslationAllowed(
    engine: String,
    appliedMode: String,
    isPasswordField: Boolean,
    isIncognitoMode: Boolean,
    isSensitiveEditor: Boolean = false
): Boolean =
    (engine == "gemini" || engine == "groq" || engine == "auto") &&
        appliedMode != "literal" && !isPasswordField && !isIncognitoMode &&
        !isSensitiveEditor

/**
 * Gemini prompt per translation mode. Idiomatic (bhabanubad) must clearly
 * rephrase sense-for-sense; Literal (akkhorik) stays word-for-word.
 * Internal (not private) so unit tests can verify the two modes differ.
 */
internal fun geminiPrompt(
    text: String,
    sourceLabel: String,
    targetLabel: String,
    translationMode: String
): String = if (sourceLabel == targetLabel) {
    "Correct the spelling and grammar of the following $sourceLabel text. " +
        "Keep the same language, meaning, tone and intent — do not translate, " +
        "do not rewrite or add anything. If it is already correct, return it unchanged. " +
        "Reply with ONLY the corrected text, no explanation, no quotes:\n\n" + text
} else if (translationMode == "literal") {
    "Translate the following $sourceLabel text into $targetLabel as " +
        "literally as possible, word for word (akkhorik). Keep the original " +
        "word order, structure and punctuation wherever the target language " +
        "allows. Do NOT rephrase idiomatically, do NOT restructure sentences, " +
        "do not add assumptions, details or implications that are not in the " +
        "text, and do not drop anything. If a phrase is ambiguous and there " +
        "is no context, choose the most literal, ordinary reading. " +
        "Reply with ONLY the translation, no explanation, no quotes:\n\n" + text
} else {
    "Translate the following $sourceLabel text into natural, idiomatic " +
        "$targetLabel (bhabanubad) — sense for sense, the way a native " +
        "speaker would actually say it. Freely restructure the sentence, " +
        "change word order, and use natural idioms and everyday phrasing " +
        "where they fit; a word-for-word rendering is WRONG in this mode. " +
        "Preserve the tone, emotion and intent, but do not invent facts, " +
        "details or implications that are not in the text: if a phrase is " +
        "ambiguous and there is no context, choose the most ordinary " +
        "reading — for example, Bangla for 'how do you come?' must stay " +
        "'How do you come?', never an invented meaning like 'show your face'. " +
        "Reply with ONLY the translation, no explanation, no quotes:\n\n" + text
}

/**
 * Gemini Flash translation with the user's own API key. Key goes in the
 * x-goog-api-key header (never URL, never logged). Returns null on any
 * error so the caller falls back to on-device ML Kit.
 */
// Capped streaming read: readText().take(N) still buffers the whole
// (possibly endless) body first and OOMs before the take.
private fun readTextCapped(input: java.io.InputStream, maxBytes: Int = 200_000): String {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    var total = 0
    while (total <= maxBytes) {
        val read = input.read(buffer)
        if (read < 0) break
        total += read
        out.write(buffer, 0, minOf(read, maxBytes - out.size()).coerceAtLeast(0))
        if (out.size() >= maxBytes) break
    }
    return out.toString(Charsets.UTF_8.name())
}

private suspend fun geminiTranslate(
    apiKey: String,
    model: String,
    text: String,
    sourceLabel: String,
    targetLabel: String,
    translationMode: String = "idiomatic"
): Pair<String?, String> = withContext(Dispatchers.IO) {
    val safeKey = apiKey.filter { !it.isWhitespace() }
    if (safeKey.isEmpty()) return@withContext (null to "empty key")
    val configured = model.trim().removePrefix("models/")
        .takeIf { it.matches(Regex("[A-Za-z0-9._-]+")) }
    // Current stable Flash IDs (Google AI docs, Dec 2026). Never 2.5.
    // Configured model first; on HTTP 503/404 try the next, once each.
    val fallbacks = listOf(
        "gemini-3.5-flash-lite",
        "gemini-3.8-flash",
        "gemini-3.6-flash"
    )
    val candidates = buildList {
        if (configured != null && configured != "gemini-flash-latest" &&
            !configured.startsWith("gemini-2.5")) add(configured)
        addAll(fallbacks)
    }.distinct().take(2) // configured + one fallback max: long chains = late result
    val prompt = geminiPrompt(text, sourceLabel, targetLabel, translationMode)
    val body = org.json.JSONObject()
        .put("contents", org.json.JSONArray().put(
            org.json.JSONObject().put("parts",
                org.json.JSONArray().put(org.json.JSONObject().put("text", prompt)))))
        .put("generationConfig", org.json.JSONObject()
            .put("temperature", if (translationMode == "literal") 0.1 else 0.7)
            // Scale with input: a fixed 1024 silently truncated long
            // pasted paragraphs, and the partial text replaced the
            // complete on-device result in the send box.
            .put("maxOutputTokens", (text.length * 2).coerceIn(1024, 8192)))
        .toString()
    var lastError = "unknown"
    for (candidate in candidates) {
        if (!kotlinx.coroutines.currentCoroutineContext().isActive) throw kotlinx.coroutines.CancellationException()
        try {
            val url = java.net.URL(
                "https://generativelanguage.googleapis.com/v1beta/models/" +
                    java.net.URLEncoder.encode(candidate, "UTF-8") + ":generateContent")
            val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                requestMethod = "POST"; connectTimeout = 8000; readTimeout = 15000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("x-goog-api-key", safeKey)
            }
            val cancelHandle = kotlinx.coroutines.currentCoroutineContext()[
                kotlinx.coroutines.Job]?.invokeOnCompletion { cause ->
                if (cause is kotlinx.coroutines.CancellationException) {
                    try { conn.disconnect() } catch (_: Throwable) {}
                }
            }
            try {
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code !in 200..299) {
                    lastError = "HTTP $code"
                    if (code == 503 || code == 404) continue
                    return@withContext (null to lastError)
                }
                val resp = conn.inputStream.use { readTextCapped(it) }
                val candidate0 = org.json.JSONObject(resp).optJSONArray("candidates")
                    ?.takeIf { it.length() > 0 }?.getJSONObject(0)
                if (candidate0?.optString("finishReason") == "MAX_TOKENS") {
                    return@withContext (null to "truncated")
                }
                val parts = candidate0?.optJSONObject("content")?.optJSONArray("parts")
                // Empty/blocked response is not a model-availability
                // problem: a second full request only burns quota.
                if (parts == null) return@withContext (null to "empty")
                val sb = StringBuilder()
                for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text"))
                val out = sb.toString().trim().takeIf { it.isNotEmpty() }
                if (out != null) return@withContext (out to "")
                return@withContext (null to "empty")
            } finally {
                cancelHandle?.dispose()
                try { conn.disconnect() } catch (_: Throwable) {}
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            // Timeout/network/parse failure: the request may
            // already have consumed quota server-side, and the
            // fallback model would hit the same network. Only
            // HTTP 503/404 (handled above) tries the next model.
            return@withContext (null to e.javaClass.simpleName)
        }
    }
    null to lastError
}

/** Groq OpenAI-compatible chat API, user's own key in Authorization header. */
private suspend fun groqTranslate(
    apiKey: String, model: String, text: String,
    sourceLabel: String, targetLabel: String,
    translationMode: String = "idiomatic"
): Pair<String?, String> = withContext(Dispatchers.IO) {
    val safeKey = apiKey.filter { !it.isWhitespace() }
    if (safeKey.isEmpty()) return@withContext (null to "empty key")
    // llama-* models return 404 model_not_found on device; migrate
    // any stored llama choice to the working default.
    val useModel = model.trim().takeIf { it.isNotBlank() && !it.startsWith("gemini") && !it.startsWith("llama") }
        ?: "openai/gpt-oss-20b"
    val prompt = geminiPrompt(text, sourceLabel, targetLabel, translationMode)
    val body = org.json.JSONObject()
        .put("model", useModel)
        .put("messages", org.json.JSONArray().put(
            org.json.JSONObject().put("role", "user").put("content", prompt)))
        .put("temperature", if (translationMode == "literal") 0.1 else 0.7)
        .put("max_tokens", (text.length * 2).coerceIn(1024, 8192))
        .toString()
    try {
        val conn = (java.net.URL("https://api.groq.com/openai/v1/chat/completions")
            .openConnection() as java.net.HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 8000; readTimeout = 15000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $safeKey")
        }
        // Typing again cancels this request: disconnect so it stops
        // consuming quota instead of running to timeout in parallel
        // with the next request (Gemini path already does this).
        val cancelHandle = kotlinx.coroutines.currentCoroutineContext()[
            kotlinx.coroutines.Job]?.invokeOnCompletion { cause ->
            if (cause is kotlinx.coroutines.CancellationException) {
                try { conn.disconnect() } catch (_: Throwable) {}
            }
        }
        try {
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        if (code !in 200..299) { conn.disconnect(); return@withContext (null to "HTTP $code") }
        val resp = conn.inputStream.use { readTextCapped(it) }
        conn.disconnect()
        val choice0 = org.json.JSONObject(resp).optJSONArray("choices")
            ?.takeIf { it.length() > 0 }?.getJSONObject(0)
        if (choice0?.optString("finish_reason") == "length") {
            return@withContext (null to "truncated")
        }
        val out = choice0?.optJSONObject("message")?.optString("content")?.trim()
            ?.takeIf { it.isNotEmpty() }
        if (out != null) out to "" else null to "empty"
        } finally { cancelHandle?.dispose() }
    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
    catch (e: Throwable) { null to e.javaClass.simpleName }
}
