package com.codepotro.borno.feature.ime

import com.codepotro.borno.feature.ime.history.EditHistory

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import kotlin.math.roundToInt
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.provider.Settings
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InlineSuggestionsRequest
import android.view.inputmethod.InlineSuggestionsResponse
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import com.codepotro.borno.feature.ime.screenshot.RecentScreenshotManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.codepotro.borno.common.model.KeyDef
import com.codepotro.borno.common.model.KeyType
import com.codepotro.borno.common.model.KeyboardLayoutDef
import com.codepotro.borno.common.model.ShiftState
import com.codepotro.borno.data.dictionary.BornoSuggestionChoiceRepository
import com.codepotro.borno.data.dictionary.PersonalDictionaryRepository
import com.codepotro.borno.data.dictionary.UserDictionaryRepository
import com.codepotro.borno.data.langpack.LanguagePackRepository
import com.codepotro.borno.data.layout.LayoutRepository
import com.codepotro.borno.data.layout.PredefinedLayouts
import com.codepotro.borno.feature.ime.autofill.InlineAutofill
import com.codepotro.borno.feature.ime.autofill.InlineAutofillItem
import com.codepotro.borno.feature.ime.clipboard.SandboxedClipboardManager
import com.codepotro.borno.feature.ime.gesture.CrossLanguageGestureDecoder
import com.codepotro.borno.feature.ime.gesture.KeyCentroid
import com.codepotro.borno.feature.ime.hardware.HardwareImeHost
import com.codepotro.borno.feature.ime.hardware.HardwareKeyEventProcessor
import com.codepotro.borno.feature.ime.hardware.HardwareKeyboardDetector
import com.codepotro.borno.feature.ime.ui.hardware.HardwareKeyboardBar
import com.codepotro.borno.feature.ime.lifecycle.KeyboardViewLifecycleOwner
import com.codepotro.borno.feature.ime.translit.BengaliBstiEngine
import com.codepotro.borno.feature.ime.translit.BornoTransliterationManager
import com.codepotro.borno.feature.ime.translit.GenericTransliterationManager
import com.codepotro.borno.feature.ime.translit.TransliterationManager
import com.codepotro.borno.feature.ime.ui.emoji.EmojiFontManager
import com.codepotro.borno.feature.ime.ui.emoji.EmojiSearchCatalog
import androidx.compose.ui.unit.dp
import com.codepotro.borno.data.prefs.KiebordPreferences
import com.codepotro.borno.data.prefs.KiebordPreferencesRepository
import com.codepotro.borno.feature.ime.translit.TransliterationManagerFactory
import com.codepotro.borno.feature.ime.action.ActionKeyResolver
import com.codepotro.borno.feature.ime.action.AutoSpaceUtils
import com.codepotro.borno.feature.ime.action.ActionKeyVisual
import com.codepotro.borno.feature.ime.action.CapsModeUtils
import com.codepotro.borno.feature.ime.action.ComposingWordUtils
import com.codepotro.borno.feature.ime.action.DirectDeleteHelper
import com.codepotro.borno.feature.ime.action.InputModeResolver
import com.codepotro.borno.feature.ime.action.SymbolModeAutoReturnState
import com.codepotro.borno.feature.ime.ui.KeyboardRootView
import com.codepotro.borno.feature.ime.ui.isStaleBanglaKeyForEnglishLayout
import com.codepotro.borno.feature.ime.ui.isCrossScriptCandidate
import com.codepotro.borno.feature.ime.ui.isStaleCrossScriptKey
import com.codepotro.borno.feature.ime.ui.shouldReturnToAlphaOnBack
import com.codepotro.borno.feature.ime.ui.suggestion.SuggestionCandidate
import com.codepotro.borno.feature.ime.ui.textedit.TextAction
import com.codepotro.borno.feature.ime.ui.toolbar.ToolbarAction
import com.codepotro.borno.feature.ime.voice.BanglaPunctuationModel
import com.codepotro.borno.feature.ime.voice.EnglishPunctuationModel
import com.codepotro.borno.feature.ime.voice.GeminiVoicePunctuator
import com.codepotro.borno.feature.ime.voice.VoiceGeminiBatchPolicy
import com.codepotro.borno.feature.ime.voice.VoiceInputManager
import com.codepotro.borno.feature.ime.voice.VoicePunctuationMode
import com.codepotro.borno.feature.ime.voice.VoiceRecheckSnapshot
import com.codepotro.borno.feature.ime.voice.VoiceSessionTracker
import com.codepotro.borno.feature.ime.voice.VoiceTextEdit
import com.codepotro.borno.theme.GradientType
import com.codepotro.borno.theme.KeyboardColorScheme
import com.codepotro.borno.theme.KiebordTheme
import com.codepotro.borno.theme.ThemeColorUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class KiebordService : InputMethodService() {

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private lateinit var preferencesRepo: KiebordPreferencesRepository
    private var preferencesState by mutableStateOf(KiebordPreferences())
    private var currentEditorInfoState by mutableStateOf<EditorInfo?>(null)
    private lateinit var voiceInputManager: VoiceInputManager
    private lateinit var banglaPunctuationModel: BanglaPunctuationModel
    private lateinit var englishPunctuationModel: EnglishPunctuationModel
    private lateinit var voiceSessionTracker: VoiceSessionTracker
    // Separate tracker for translator voice segments, so its pause
    // commas never mix with normal editor dictation.
    private lateinit var translatorVoiceTracker: VoiceSessionTracker
    private var isApplyingVoiceEdit: Boolean = false

    private val lifecycleOwner = KeyboardViewLifecycleOwner()
    private var transliterationManager: TransliterationManager =
        TransliterationManagerFactory.create("bn_borno", preferencesState.phoneticAutoCorrect) { currentInputConnection }
    private val composingBuffer = StringBuilder()
    // Exact text recomposeWordAtCursor claimed from the editor. While
    // the buffer still equals it, the user has not typed/edited the
    // word, so finish/cursor-move must not learn it: merely tapping
    // into someone else's/document text (and hiding the keyboard)
    // was feeding those words + bigrams into the personal dictionary.
    private var recomposedWordSnapshot: String? = null
    // Translator live composing (send box) is owned by TranslateHeaderView.
    // While active, normal composing machinery (recompose word at cursor,
    // onUpdateSelection cleanup) must not touch the editor: recompose
    // would claim the last word of the translator output as a normal
    // composing region, so the next full output would replace only that
    // word and append beside the rest — the Bangla->Bangla duplicate.
    private var translatorComposingActive: Boolean = false
    // Translator panel open (even with empty output): editor selection /
    // recompose must not fight translator tap-cursor + backspace.
    private var translatorOpen: Boolean = false
    private var translatorVoiceSink: ((String, Boolean, Boolean) -> Unit)? = null
    // Editor identity (package|field|inputType) the live voice /
    // translator session started in. Async results (recognizer,
    // Gemini revision, ML Kit/cloud translation) must never land in
    // a different editor than the one they started in — switching
    // field mid-dictation duplicated/deleted text in the new field,
    // and a kept translator re-sent its composing text into a
    // password field (audit 2026-12-11).
    private var voiceEditorKey: String? = null
    private var voiceSessionInputId: Int = -1
    // Hardware keys while an isolated surface (translator / emoji
    // search / clipboard / text-edit / emoji / tools) is open are
    // routed to that surface by KeyboardRootView, never the editor.
    private var hardwareIsolatedKeySink: ((String, String) -> Boolean)? = null
    // Shift state saved on entering symbols/number-pad, restored on
    // return: typing a symbol consumed the one-shot/caps meant for
    // the next letter.
    private var shiftBeforeSymbols: ShiftState? = null
    private var manualShiftBeforeSymbols: Boolean = false
    private lateinit var geminiVoicePunctuator: GeminiVoicePunctuator
    private var voicePunctuationStatus by mutableStateOf("")
    private var voicePunctuationProvider by mutableStateOf("")
    // Translator-style icon state: idle/working/done/error.
    private var voicePunctuationState by mutableStateOf("idle")
    private var voicePunctuationStateSeq = 0
    private var pendingGeminiRevisions = 0
    // Provider-icon tap on-device re-check in flight (model
    // inference off-thread); a second tap meanwhile is ignored
    // instead of racing two revisions of the same session.
    private var voiceRecheckInFlight = false
    // Batched Gemini session revision (user 2026-12-11): finals
    // accumulate, one call re-reads the whole session at enough
    // context or mic off, instead of one call per utterance.
    private var geminiPendingSegments = 0
    private var geminiPendingWords = 0
    // Raw segments already covered by a flush, for sessions too
    // long to send whole (punctuator cap); short sessions always
    // re-send from segment 0 so first/last marks stay consistent.
    private var geminiCheckpointSegment = 0
    // Bumped on voice start/dismiss so a slow punctuation call from a
    // previous session cannot overwrite the new session's icon/status.
    private var voicePunctuationGeneration = 0
    private var lastTranslatorComposingText: String = ""
    private var composingCursorOffset: Int = 0
    private var composingStartOffset: Int = -1
    private var pendingComposingStart: Int = -1
    private var pendingComposingEnd: Int = -1
    private var pendingComposingSel: Int = -1
    private var lastKnownSelStart: Int = -1
    private var lastKnownSelEnd: Int = -1
    private var isSpacebarTrackpadActive: Boolean = false
    private var isDeleteLongPressActive: Boolean = false
    private var suppressRecomposeUntilMs: Long = 0L
    private var cursorMoveRecomposeJob: kotlinx.coroutines.Job? = null
    private var deleteRecomposeJob: kotlinx.coroutines.Job? = null
    private var lastDeleteTapTimeMs: Long = 0L
    private val gestureDecoder = CrossLanguageGestureDecoder()
    private var lastGestureCommittedWord: String = ""
    private var isGestureAlternativeActive: Boolean = false
    private var lastSpaceTapTime: Long = 0L
    private var lastAutoSpacePunctuationTime: Long = 0L
    private var rawNextWordPredictions: List<String> = emptyList()
    private var nextWordManualShiftActive: Boolean = false

    private fun isM17nLayout(): Boolean {
        return activeLayout.processor == "m17n" ||
                !activeLayout.rules.isNullOrBlank() ||
                NativeEngine.isM17nLayoutReady(activeLayout.id)
    }

    private fun isTransliterationLayout(): Boolean {
        if (PredefinedLayouts.isNumberLayout(activeLayout.id)) return false
        if (isM17nLayout()) return true
        return TransliterationManagerFactory.isTransliterationLayout(activeLayout.id)
    }

    private fun isPhoneticLayout(layout: KeyboardLayoutDef = activeLayout): Boolean {
        return layout.id == KiebordPreferences.LAYOUT_BN_BORNO ||
                layout.id == KiebordPreferences.LAYOUT_BN_AVRO
    }

    private fun shouldAutoCapitalize(): Boolean {
        if (!preferencesState.autoCapitalization) return false
        val layoutToCheck = if (activeLayout.isSymbolsLayout() || PredefinedLayouts.isNumberLayout(activeLayout.id)) {
            primaryAlphaLayout
        } else {
            activeLayout
        }
        if (layoutToCheck.noAutoCapitalization) return false
        if (isBanglaLayout(layoutToCheck)) return false
        if (isPhoneticLayout(layoutToCheck)) return false
        if (!layoutToCheck.hasShiftKey()) return false
        val info = currentEditorInfoState ?: currentInputEditorInfo
        if (!InputModeResolver.isGeneralTextInput(info)) return false
        if (InputModeResolver.isSearchOrWebAddressField(info)) return false
        return true
    }

    private fun canLearnFromCurrentEditor(): Boolean {
        val info = currentEditorInfoState ?: currentInputEditorInfo ?: return false
        if (!preferencesState.learnedWordsEnabled) return false
        if (activeLayout.noLearnedWords || primaryAlphaLayout.noLearnedWords) return false
        if (InputModeResolver.isIncognitoMode(info)) return false
        if (InputModeResolver.isPasswordField(info)) return false
        if (InputModeResolver.isDirectCommit(info)) return false
        return true
    }

    private fun isDedicatedNumberKey(key: KeyDef): Boolean {
        if (key.type != KeyType.CHARACTER) return false
        val label = key.label
        if (label.length == 1 && (label[0].isDigit())) {
            return true
        }
        return activeLayout.numberRow?.keys?.any { it.label == label } == true ||
                PredefinedLayouts.createNumberRow(activeLayout.language).keys.any { it.label == label }
    }

    // TYPE_TEXT_FLAG_CAP_CHARACTERS: editor wants EVERY character
    // capitalised, not just the first (ONE_SHOT is consumed per char).
    private fun isCapCharactersField(
        info: EditorInfo? = currentEditorInfoState ?: currentInputEditorInfo
    ): Boolean {
        val inputType = info?.inputType ?: return false
        return (inputType and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT &&
            (inputType and InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS) != 0 &&
            !InputModeResolver.isPasswordField(info)
    }

    private fun rearmCapCharactersShift(): Boolean {
        if (!isCapCharactersField() || shiftState == ShiftState.CAPS_LOCK) return false
        shiftState = ShiftState.ONE_SHOT
        manualShiftOneShot = false
        return true
    }

    // Gesture word may be stale (cursor moved by trackpad/selection
    // without onUpdateSelection clearing it): only delete it when the
    // text before the cursor still IS that word. Always clears state.
    private fun deleteGestureWordIfStillBeforeCursor(ic: InputConnection): Boolean {
        val word = lastGestureCommittedWord
        lastGestureCommittedWord = ""
        isGestureAlternativeActive = false
        if (word.isEmpty()) return false
        val textBefore = try {
            ic.getTextBeforeCursor(word.length, 0)?.toString() ?: ""
        } catch (_: Exception) { "" }
        if (!textBefore.endsWith(word)) return false
        ic.deleteSurroundingText(word.length, 0)
        return true
    }

    // Alpha layout to RETURN to from symbols/number-pad: in a password
    // field that is the forced English layout, never the user's Bangla
    // primary (which symbols entry no longer overwrites).
    private fun alphaLayoutForCurrentEditor(): KeyboardLayoutDef {
        val info = currentEditorInfoState ?: currentInputEditorInfo
        return if (InputModeResolver.isPasswordField(info) && !isEnglishLayout(primaryAlphaLayout)) {
            layoutRepo.getLayout(KiebordPreferences.LAYOUT_EN_QWERTY)
        } else primaryAlphaLayout
    }

    private fun updateAutoCapitalizationState(
        ic: InputConnection? = currentInputConnection,
        info: EditorInfo? = currentEditorInfoState ?: currentInputEditorInfo
    ) {
        // Caps lock is a manual user state: auto-capitalization being
        // inapplicable (search/URL/Bangla field, pref off) must not clear it.
        if (shiftState == ShiftState.CAPS_LOCK) return
        if (isCapCharactersField(info)) {
            shiftState = ShiftState.ONE_SHOT
            manualShiftOneShot = false
            return
        }
        if (!shouldAutoCapitalize()) {
            shiftState = ShiftState.UNSHIFTED
            return
        }

        val inputType = info?.inputType ?: InputType.TYPE_CLASS_TEXT
        var reqModes = 0
        if ((inputType and InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS) != 0) {
            reqModes = reqModes or android.text.TextUtils.CAP_MODE_CHARACTERS
        }
        if ((inputType and InputType.TYPE_TEXT_FLAG_CAP_WORDS) != 0) {
            reqModes = reqModes or android.text.TextUtils.CAP_MODE_WORDS
        }
        if ((inputType and InputType.TYPE_TEXT_FLAG_CAP_SENTENCES) != 0) {
            reqModes = reqModes or android.text.TextUtils.CAP_MODE_SENTENCES
        }

        // For general natural language fields (such as multiline AI chat prompts) where explicit
        // cap flags might not be declared in XML, default to sentence capitalization.
        if (reqModes == 0) {
            reqModes = android.text.TextUtils.CAP_MODE_SENTENCES
        }

        var capsMode = 0
        try {
            capsMode = ic?.getCursorCapsMode(reqModes) ?: 0
        } catch (_: Exception) {}

        if (capsMode == 0 && ic != null) {
            try {
                val textBefore = ic.getTextBeforeCursor(128, 0)?.toString() ?: ""
                capsMode = CapsModeUtils.getCapsMode(textBefore, reqModes)
            } catch (_: Exception) {}
        }

        shiftState = if (capsMode != 0) ShiftState.ONE_SHOT else ShiftState.UNSHIFTED
        manualShiftOneShot = false
    }

    private fun isExtraCompositionChar(text: String): Boolean {
        if (text.isEmpty()) return false
        return activeLayout.isExtraCompositionChar(text) || primaryAlphaLayout.isExtraCompositionChar(text)
    }

    private fun ensureLayoutProcessorInitialized(layout: KeyboardLayoutDef) {
        if (layout.processor == "m17n" && !layout.rules.isNullOrBlank()) {
            NativeEngine.ensureM17nInitialized(this@KiebordService, layout.id, layout.rules!!)
        }
    }

    private fun ensureLanguagePackActive(layout: KeyboardLayoutDef) {
        val pack = languagePackRepo.getPackForLayout(layout.id)
        if (pack != null) {
            val dictFile = languagePackRepo.getDictionaryFile(pack.id)
            if (dictFile != null && dictFile.exists()) {
                NativeEngine.ensureInitializedFromPath(pack.language, dictFile.absolutePath)
            }
            val foldingJson = languagePackRepo.getCharFoldingJson(pack.id)
            if (!foldingJson.isNullOrBlank()) {
                NativeEngine.registerCharFolding(pack.language, foldingJson)
            }
        }
        val rows = layout.rows.map { row ->
            row.keys.mapNotNull { it.label }.filter { it.length == 1 }.joinToString("")
        }.filter { it.isNotEmpty() }
        if (rows.isNotEmpty()) {
            NativeEngine.registerLayoutProximityRows(layout.id, rows.toTypedArray())
        }
    }

    private fun getTransliterationManager(): TransliterationManager {
        if (isM17nLayout() && !NativeEngine.isM17nLayoutReady(activeLayout.id)) {
            ensureLayoutProcessorInitialized(activeLayout)
        }
        if (transliterationManager.layoutId != activeLayout.id) {
            transliterationManager = TransliterationManagerFactory.create(
                activeLayout.id,
                preferencesState.phoneticAutoCorrect
            ) { currentInputConnection }
        } else {
            (transliterationManager as? GenericTransliterationManager)?.isAutoCorrectEnabled = preferencesState.phoneticAutoCorrect
        }
        (transliterationManager as? GenericTransliterationManager)?.let { mgr ->
            mgr.suggestionChoiceProvider = { raw ->
                if (::bornoSuggestionChoiceRepo.isInitialized &&
                    !InputModeResolver.isIncognitoMode(currentEditorInfoState ?: currentInputEditorInfo) &&
                    preferencesState.bornoRememberSuggestionChoice &&
                    activeLayout.id == KiebordPreferences.LAYOUT_BN_BORNO
                ) {
                    bornoSuggestionChoiceRepo.getChoice(raw)
                } else null
            }
        }
        return transliterationManager
    }

    // Configurable state
    private var primaryAlphaLayout by mutableStateOf(PredefinedLayouts.EnglishQwerty)
    private var activeLayout by mutableStateOf(PredefinedLayouts.EnglishQwerty)
    private var shiftState by mutableStateOf(ShiftState.UNSHIFTED)
    // True only when ONE_SHOT came from the user tapping Shift (not
    // auto-capitalization). Gates the Shift+Enter newline override so
    // Send/Search stays reachable at sentence starts.
    private var manualShiftOneShot by mutableStateOf(false)
    private var lastShiftTapTime: Long = 0L
    private var isSymbolsMode by mutableStateOf(false)
    private var returnNumberLayout: KeyboardLayoutDef? = null
    private val symbolModeAutoReturn = SymbolModeAutoReturnState()
    private var colorScheme by mutableStateOf(KeyboardColorScheme.DefaultDark)
    private var navBarInsetBottomPx by mutableIntStateOf(0)
    private var activeSuggestions by mutableStateOf<List<SuggestionCandidate>>(emptyList())

    // Autofill is the classic system dropdown (Borno style, user
    // direction 2026-12-11); inline chips are OFF, see
    // onCreateInlineSuggestionsRequest. This state stays only so
    // any leftover chip from an older session is cleared and the
    // dormant strip never draws. The keyboard never sees the
    // password; the autofill service renders the dropdown.
    private var inlineAutofillItems by mutableStateOf<List<InlineAutofillItem>>(emptyList())
    // Bumped on every response / clear so chips still inflating for a
    // field the user already left are dropped instead of appearing
    // in the next app.
    private var inlineAutofillGeneration = 0
    // Editor (package + field) the system last asked us to build an
    // inline-suggestions request for. A response is accepted ONLY
    // while this still matches the current editor: a slow autofill
    // service can deliver the previous field's response after the
    // user already switched app, and publishing it put a Rail Sheba
    // credential chip into the Muse chat message field, where it
    // then never went away (user device 2026-12-11, critical).
    // Cleared together with the chips on every field/window exit.
    private var inlineAutofillArmedEditor: String? = null

    private fun inlineAutofillEditorKey(info: EditorInfo?): String? {
        if (info == null) return null
        return (info.packageName ?: "?") + "#" + info.fieldId + "#" + info.inputType
    }
    private lateinit var clipboardManager: SandboxedClipboardManager
    private lateinit var recentScreenshotManager: RecentScreenshotManager
    private val clipboardListener = ClipboardManager.OnPrimaryClipChangedListener {
        clipboardManager.syncFromSystemClipboard(this, forceNotify = true)
    }
    private lateinit var userDictionaryRepo: UserDictionaryRepository
    private lateinit var bornoSuggestionChoiceRepo: BornoSuggestionChoiceRepository
    private lateinit var personalDictionaryRepo: PersonalDictionaryRepository
    private lateinit var languagePackRepo: LanguagePackRepository
    private lateinit var layoutRepo: LayoutRepository
    private var selectionAnchor: Int? = null
    private var selectionCursor: Int? = null
    private var inputSessionId by mutableIntStateOf(0)
    // Gboard-style multi-step undo/redo history (see EditHistory).
    private val editHistory = EditHistory()
    private var historyCanUndo by mutableStateOf(false)
    private var historyCanRedo by mutableStateOf(false)
    private var undoPillUntilMs by mutableStateOf(0L)
    // Which single pill is showing: "UNDO" after an edit, "REDO"
    // after tapping Undo (Gboard-style, never both, never pinned).
    private var undoPillAction by mutableStateOf<String?>(null)
    private var historyBaseline: String? = null
    private var historyEditorKey: String? = null
    private var lastHistoryRecordMs: Long = 0L
    private var applyingHistory: Boolean = false
    private var historyCaptureDepth: Int = 0
    private var isBornoEasyKarMode by mutableStateOf(false)
    private var bornoEasyTypedCluster by mutableStateOf("")

    private lateinit var hardwareKeyboardDetector: HardwareKeyboardDetector
    private var isHardwareKeyboardConnected by mutableStateOf(false)
    private var hardwareForceExpandSoftKeyboard by mutableStateOf(false)
    private var sessionInitializedInOnStartInput: Boolean = false
    private var hardwareKeyProcessorInstance: HardwareKeyEventProcessor? = null
    // Highlighted suggestion for hardware Tab/Arrows candidate selection
    // (-1 = none; Tab activates, Enter commits, Escape cancels).
    private var hardwareCandidateIndex by mutableIntStateOf(-1)
    // True only while a hardware Space press is being handled, so the
    // double-space period follows the hardware setting, not the
    // soft-keyboard one.
    private var hardwareSpaceActive: Boolean = false
    private var hardwareDoubleSpaceAllowed: Boolean = false
    private var lastHardwarePrefsKey: String = ""
    // After a raw hardware key (support off / English compose off),
    // onUpdateSelection must not recompose the word or refill
    // suggestions, or the setting is defeated one letter later.
    private var hardwareRawPassthroughUntilMs: Long = 0L
    private var prevHardwareEnabled: Boolean? = null
    private var prevHardwareCandidateSelection: Boolean? = null
    private var prevShowRecentScreenshot: Boolean? = null

    private fun getOrCreateHardwareKeyProcessor(): HardwareKeyEventProcessor {
        return hardwareKeyProcessorInstance ?: HardwareKeyEventProcessor(createHardwareImeHost()).also {
            hardwareKeyProcessorInstance = it
        }
    }

    private fun isSystemShowSoftWithHardKeyboard(): Boolean {
        return try {
            Settings.Secure.getInt(contentResolver, "show_ime_with_hard_keyboard", 0) != 0
        } catch (_: Exception) {
            false
        }
    }

    private fun isCompactHardwareBarMode(): Boolean {
        // Compact Suggestion Bar shows only when physical-keyboard
        // support and the bar itself are on, and neither the
        // Show On-Screen Keyboard setting, the system
        // show-soft-with-hard-keyboard setting, nor the bar's own
        // expand button asks for the full touch keyboard.
        return isHardwareKeyboardConnected &&
            preferencesState.hardwareKeyboardEnabled &&
            preferencesState.hardwareShowToolbar &&
            !preferencesState.hardwareShowOnScreenKeyboard &&
            !hardwareForceExpandSoftKeyboard &&
            !isSystemShowSoftWithHardKeyboard()
    }

    private fun createHardwareImeHost(): HardwareImeHost = object : HardwareImeHost {
        override val activeLayout: KeyboardLayoutDef
            get() = this@KiebordService.activeLayout
        override val isComposing: Boolean
            get() = getTransliterationManager().isComposing || composingBuffer.isNotEmpty()
        override val isTransliterationLayout: Boolean
            get() = this@KiebordService.isTransliterationLayout()
        override val isM17nLayout: Boolean
            get() = this@KiebordService.isM17nLayout()
        override val isHardwareKeyboardEnabled: Boolean
            get() = preferencesState.hardwareKeyboardEnabled
        override val hardwareLayoutSwitchShortcut: String
            get() = preferencesState.hardwareLayoutSwitchShortcut
        override val hardwareBanglaDigits: Boolean
            get() = preferencesState.hardwareBanglaDigits
        override val hardwareEnglishCompose: Boolean
            get() = preferencesState.hardwareEnglishCompose
        override val hardwareCandidateSelection: Boolean
            get() = preferencesState.hardwareCandidateSelection
        override val hardwareDoubleSpacePeriod: Boolean
            get() = preferencesState.hardwareDoubleSpacePeriod
        override val isHardwareCandidateUiVisible: Boolean
            get() = isInputViewShown && preferencesState.suggestionsEnabled &&
                !translatorOpen && hardwareIsolatedKeySink == null

        override val isHardwareInputIsolated: Boolean
            get() = translatorOpen || hardwareIsolatedKeySink != null

        override fun handleHardwareIsolatedKey(action: String, text: String): Boolean =
            hardwareIsolatedKeySink?.invoke(action, text) ?: false

        override fun isPasswordOrNullInput(): Boolean {
            val info = currentEditorInfoState ?: currentInputEditorInfo
            return info == null || info.inputType == InputType.TYPE_NULL || InputModeResolver.isPasswordField(info)
        }

        override fun isDirectCommitEditor(): Boolean {
            val info = currentEditorInfoState ?: currentInputEditorInfo
            return InputModeResolver.isDirectCommit(info) || isUrlOrCodeField()
        }

        override fun isRawPassthroughEditor(): Boolean {
            val info = currentEditorInfoState ?: currentInputEditorInfo
            return InputModeResolver.isDirectCommit(info)
        }

        override fun isPrecededByDigit(): Boolean {
            val prev = currentInputConnection?.getTextBeforeCursor(1, 0)?.lastOrNull()
            return prev != null && isDigitChar(prev)
        }

        override fun handleHardwareCharacter(text: String) {
            handleKeyTap(
                KeyDef(
                    label = text,
                    shiftedLabel = text,
                    commitText = text,
                    shiftedCommitText = text,
                    type = KeyType.CHARACTER
                )
            )
        }

        override fun handleHardwareSpace(allowDoubleSpacePeriod: Boolean) {
            // Do not reset lastSpaceTapTime here: the SPACE branch uses
            // it to spot the second quick Space. The flag makes that
            // branch follow the hardware double-space setting.
            hardwareSpaceActive = true
            hardwareDoubleSpaceAllowed = allowDoubleSpacePeriod
            try {
                handleKeyTap(KeyDef(" ", type = KeyType.SPACE))
            } finally {
                hardwareSpaceActive = false
                hardwareDoubleSpaceAllowed = false
            }
        }

        override fun hardwareCandidateCount(): Int = activeSuggestions.size

        override fun moveHardwareCandidateSelection(delta: Int): Boolean {
            val count = activeSuggestions.size
            if (count == 0) return false
            hardwareCandidateIndex = if (hardwareCandidateIndex < 0) {
                if (delta >= 0) 0 else count - 1
            } else {
                (hardwareCandidateIndex + delta).mod(count)
            }
            return true
        }

        override fun hasHardwareCandidateSelection(): Boolean =
            hardwareCandidateIndex in activeSuggestions.indices

        override fun commitHardwareCandidateSelection(): Boolean {
            val candidate = activeSuggestions.getOrNull(hardwareCandidateIndex) ?: return false
            hardwareCandidateIndex = -1
            handleCandidateSelect(candidate)
            return true
        }

        override fun clearHardwareCandidateSelection() {
            hardwareCandidateIndex = -1
        }

        override fun selectHardwareCandidate(index: Int): Boolean {
            val candidate = activeSuggestions.getOrNull(index) ?: return false
            hardwareCandidateIndex = -1
            handleCandidateSelect(candidate)
            return true
        }

        override fun handleHardwareBackspace(): Boolean {
            handleKeyTap(KeyDef(type = KeyType.DELETE))
            return true
        }

        override fun finishComposing() {
            this@KiebordService.finishComposing()
        }

        override fun switchLayoutNext() {
            switchLayoutRelative(forward = true)
        }
    }

    data class TrailingClusterInfo(
        val cluster: String,
        val endsWithConsonant: Boolean,
        val endsWithHasanta: Boolean
    )

    private fun isBengaliConsonantChar(c: Char): Boolean {
        return (c in '\u0995'..'\u09B9') || (c in '\u09DC'..'\u09DF') || c == '\u09CE'
    }

    private fun extractTrailingBengaliCluster(text: String): TrailingClusterInfo {
        if (text.isEmpty()) return TrailingClusterInfo("", endsWithConsonant = false, endsWithHasanta = false)

        val lastChar = text.last()
        // Decomposed nukta consonants (য় = য + ়, ড়, ঢ়) end in U+09BC,
        // e.g. text committed by the phonetic engine or already in the
        // editor. The kar row must still appear after them (দেয়া, কুমড়ো),
        // so treat consonant+nukta as ending in a consonant.
        val endsWithNuktaConsonant = lastChar == '\u09BC' && text.length >= 2 &&
            isBengaliConsonantChar(text[text.length - 2])
        if (isBengaliConsonantChar(lastChar) || endsWithNuktaConsonant) {
            var i = if (endsWithNuktaConsonant) text.length - 2 else text.length - 1
            while (i >= 2) {
                val prevHasantaIdx = if (i >= 2 && text[i - 1] == '\u09BC') i - 2 else i - 1
                if (prevHasantaIdx >= 1 && text[prevHasantaIdx] == '\u09CD') {
                    val prevConsonantIdx = if (prevHasantaIdx >= 2 && text[prevHasantaIdx - 1] == '\u09BC') prevHasantaIdx - 2 else prevHasantaIdx - 1
                    if (isBengaliConsonantChar(text[prevConsonantIdx])) {
                        i = prevConsonantIdx
                    } else {
                        break
                    }
                } else {
                    break
                }
            }
            val cluster = text.substring(i)
            return TrailingClusterInfo(cluster, endsWithConsonant = true, endsWithHasanta = false)
        }

        if (lastChar == '\u09CD') {
            return TrailingClusterInfo("", endsWithConsonant = false, endsWithHasanta = true)
        }

        return TrailingClusterInfo("", endsWithConsonant = false, endsWithHasanta = false)
    }

    private fun updateBornoEasyStateFromText(text: String) {
        if (!PredefinedLayouts.isBornoEasy(activeLayout.id)) return
        val info = extractTrailingBengaliCluster(text)
        if (info.endsWithConsonant) {
            isBornoEasyKarMode = true
            bornoEasyTypedCluster = info.cluster
        } else {
            isBornoEasyKarMode = false
            bornoEasyTypedCluster = ""
        }
    }

    override fun onCreate() {
        super.onCreate()
        // Cloudflare backup was removed in 0.3.69 (user: bad daw);
        // delete its leftover encrypted credential + Keystore alias
        // so a saved token does not sit on-device with no UI to
        // remove it (and never rides Auto Backup). Idempotent.
        try { deleteSharedPreferences("cloudflare_key_store") } catch (_: Exception) {}
        try {
            java.security.KeyStore.getInstance("AndroidKeyStore").apply {
                load(null)
                if (containsAlias("kiebord_cloudflare_key")) {
                    deleteEntry("kiebord_cloudflare_key")
                }
            }
        } catch (_: Exception) {}
        com.codepotro.borno.data.DebugLog.installCrashHandler(this)
        com.codepotro.borno.data.DebugLog.log(this, "service onCreate")
        preferencesRepo = KiebordPreferencesRepository.getInstance(this)
        layoutRepo = LayoutRepository.getInstance(this)
        languagePackRepo = LanguagePackRepository.getInstance(this)
        clipboardManager = SandboxedClipboardManager.getInstance(this)
        recentScreenshotManager = RecentScreenshotManager(this)
        try {
            (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                ?.addPrimaryClipChangedListener(clipboardListener)
        } catch (_: Exception) {}
        clipboardManager.syncFromSystemClipboard(this)
        userDictionaryRepo = UserDictionaryRepository.getInstance(this)
        bornoSuggestionChoiceRepo = BornoSuggestionChoiceRepository.getInstance(this)
        personalDictionaryRepo = PersonalDictionaryRepository.getInstance(this)
        banglaPunctuationModel = BanglaPunctuationModel(this)
        englishPunctuationModel = EnglishPunctuationModel(this)
        geminiVoicePunctuator = GeminiVoicePunctuator(this)
        voiceSessionTracker = VoiceSessionTracker(
            modelPunctuator = banglaPunctuationModel::punctuateOrNull,
            englishModelPunctuator = englishPunctuationModel::punctuateOrNull,
            // Google / Pause / Yellow, selected in Settings > Voice
            // Typing; read per result so the choice applies live.
            punctuationModeProvider = {
                VoicePunctuationMode.fromPreference(
                    preferencesState.voicePunctuationMode
                )
            }
        )
        translatorVoiceTracker = VoiceSessionTracker(
            modelPunctuator = banglaPunctuationModel::punctuateOrNull,
            englishModelPunctuator = englishPunctuationModel::punctuateOrNull,
            punctuationModeProvider = {
                VoicePunctuationMode.fromPreference(
                    preferencesState.voicePunctuationMode
                )
            }
        )
        voiceInputManager = VoiceInputManager(this).apply {
            onPartialResult = partial@{ text ->
                if (!voiceResultBelongsToCurrentEditor()) return@partial
                val sink = translatorVoiceSink
                // Translator voice gets the same dari/koma/prosno as
                // normal voice typing; raw transcript bypassed it.
                if (sink != null) sink(translatorVoiceTracker.punctuateSegment(text, false), false, false)
                else if (currentInputConnection == null) {
                    // No editor: tracker state must not advance for
                    // an edit that cannot land, or the next field
                    // gets a duplication / blind delete.
                    voiceSessionTracker.reset()
                } else applyVoiceEdit(voiceSessionTracker.onPartialResult(text, ::readTextBeforeCursorForVoice))
            }
            onFinalResult = final@{ text ->
                if (!voiceResultBelongsToCurrentEditor()) return@final
                // On-device modes punctuate synchronously here:
                // flash the device icon green (done), like the
                // translator. Gemini mode goes working instead
                // inside maybeGeminiPunctuate.
                if (!isCloudVoicePunctuationMode()) {
                    voicePunctuationProvider = "ondevice"
                    setVoicePunctuationState("done", resetAfterMs = 1200)
                }
                val sink = translatorVoiceSink
                if (sink != null) {
                    sink(translatorVoiceTracker.punctuateSegment(text, true), true, false)
                    // Revision applies only to the SAME translator
                    // session/editor that dictated it, never to a
                    // sink registered by a later editor/session.
                    val revisionSession = inputSessionId
                    maybeGeminiPunctuate(text) { candidate ->
                        if (translatorOpen && translatorVoiceSink === sink &&
                            revisionSession == inputSessionId &&
                            !isSensitiveOrNumberEditor()
                        ) sink.invoke(candidate, true, true)
                    }
                } else if (currentInputConnection == null) {
                    voiceSessionTracker.reset()
                } else {
                    applyVoiceEdit(voiceSessionTracker.onFinalResult(text, ::readTextBeforeCursorForVoice))
                    updateSuggestions()
                    // Batched async Gemini revision: this final is
                    // tracked with every other word of the session
                    // and one call re-reads the whole session when
                    // the batch policy says so (enough context or
                    // mic off). Fallback text is already in the
                    // editor; the mic keeps listening meanwhile.
                    queueGeminiSessionRevision(text)
                }
            }
            onSpeechDismissed = {
                // Mic off: flush the batched whole-session Gemini
                // revision (short sessions stay on-device). A
                // pending revision still needs the session
                // tracking; the next voice start resets it anyway.
                flushGeminiSessionRevision(micOff = true)
                if (pendingGeminiRevisions == 0) voiceSessionTracker.reset()
                translatorVoiceTracker.reset()
                // End the translator voice segment too, or the next
                // utterance replaces the previously dictated text.
                translatorVoiceSink?.invoke("", true, false)
                // Translator owns composing; finishing it here would
                // commit the translation unexpectedly.
                if (!translatorOpen) currentInputConnection?.finishComposingText()
            }
        }
        lifecycleOwner.onCreate()
        EmojiFontManager.initEmojiCompat(this)
        hardwareKeyboardDetector = HardwareKeyboardDetector(this) { connected ->
            isHardwareKeyboardConnected = connected
            if (!connected) {
                hardwareForceExpandSoftKeyboard = false
                hardwareKeyProcessorInstance?.reset()
            }
            try {
                updateInputViewShown()
                window?.window?.decorView?.requestLayout()
            } catch (_: Exception) {}
        }
        isHardwareKeyboardConnected = hardwareKeyboardDetector.isConnected
        hardwareKeyboardDetector.start()

        val cachedLayoutId = try {
            getSharedPreferences("kiebord_runtime", Context.MODE_PRIVATE)
                .getString("last_active_layout_id", null)
        } catch (_: Exception) { null }
        if (cachedLayoutId != null) {
            primaryAlphaLayout = layoutRepo.getLayout(cachedLayoutId)
            activeLayout = primaryAlphaLayout
        }

        ensureLayoutProcessorInitialized(primaryAlphaLayout)

        val initialLang = if (isBanglaLayout(activeLayout)) "bn" else "en"
        val secondaryLang = if (initialLang == "bn") "en" else "bn"
        serviceScope.launch(Dispatchers.IO) {
            NativeEngine.ensureInitialized(this@KiebordService, initialLang)
            ensureLayoutProcessorInitialized(primaryAlphaLayout)
            ensureLanguagePackActive(primaryAlphaLayout)
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                updateSuggestions()
            }
            NativeEngine.ensureInitialized(this@KiebordService, secondaryLang)
        }

        serviceScope.launch {
            preferencesRepo.preferencesFlow.collect { prefs ->
                preferencesState = prefs
                val hardwarePrefsKey = listOf(
                    prefs.hardwareKeyboardEnabled, prefs.hardwareShowToolbar,
                    prefs.hardwareShowOnScreenKeyboard, prefs.hardwareLayoutSwitchShortcut,
                    prefs.hardwareBanglaDigits, prefs.hardwareEnglishCompose,
                    prefs.hardwareCandidateSelection, prefs.hardwareDoubleSpacePeriod
                ).joinToString("|")
                if (hardwarePrefsKey != lastHardwarePrefsKey) {
                    lastHardwarePrefsKey = hardwarePrefsKey
                    if (!prefs.hardwareKeyboardEnabled) {
                        hardwareKeyProcessorInstance?.reset()
                        hardwareCandidateIndex = -1
                        hardwareForceExpandSoftKeyboard = false
                        // Turning support off mid-word must not leave a
                        // live composing span + candidate bar behind
                        // for raw keys to edit around.
                        if (prevHardwareEnabled == true) {
                            finishComposing()
                            activeSuggestions = emptyList()
                        }
                    }
                    if (!prefs.hardwareCandidateSelection &&
                        prevHardwareCandidateSelection == true
                    ) {
                        hardwareCandidateIndex = -1
                    }
                    if (!prefs.hardwareShowToolbar &&
                        !prefs.hardwareShowOnScreenKeyboard
                    ) {
                        // Expanded bar must not keep the full keyboard
                        // forced after both show-settings go off.
                        hardwareForceExpandSoftKeyboard = false
                    }
                    prevHardwareEnabled = prefs.hardwareKeyboardEnabled
                    prevHardwareCandidateSelection = prefs.hardwareCandidateSelection
                    // Also on first emission: a field opened before
                    // DataStore emitted was forced into the compact
                    // bar from default prefs, and skipping the update
                    // left the full keyboard up when real prefs say
                    // support/bar/on-screen are off.
                    try {
                        updateInputViewShown()
                        window?.window?.decorView?.requestLayout()
                    } catch (_: Exception) {}
                }
                if (prevShowRecentScreenshot != null &&
                    prevShowRecentScreenshot != prefs.showRecentScreenshot
                ) {
                    // Screenshot opt-in toggled while keyboard is up
                    // (split-screen Settings): apply now, not on the
                    // next start-view. Off clears pill + observer;
                    // on refreshes + observes in a non-sensitive field.
                    if (!prefs.showRecentScreenshot) {
                        recentScreenshotManager.clear()
                    } else if (isInputViewShown &&
                        !InputModeResolver.isPasswordField(currentEditorInfoState) &&
                        !InputModeResolver.isIncognitoMode(currentEditorInfoState)
                    ) {
                        recentScreenshotManager.refresh(true, prefs.screenshotPillDurationSec)
                        recentScreenshotManager.refreshClipboard(true, prefs.clipboardScreenshotCount)
                        recentScreenshotManager.startObserving(
                            true, prefs.screenshotPillDurationSec, prefs.clipboardScreenshotCount
                        )
                    }
                }
                prevShowRecentScreenshot = prefs.showRecentScreenshot
                clipboardManager.updateAutoDeletePolicy(
                    enabled = prefs.autoDeleteRecentClips,
                    durationHours = prefs.autoDeleteRecentClipsDurationHours
                )
                (transliterationManager as? GenericTransliterationManager)?.isAutoCorrectEnabled = prefs.phoneticAutoCorrect
                val isDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
                colorScheme = com.codepotro.borno.theme.ThemeRepository.getInstance(this@KiebordService).getColorScheme(prefs.theme, this@KiebordService, isDark = isDark, tintAmount = prefs.themeTintAmount, keyRoundnessDp = prefs.keyRoundnessDp)
                syncNavigationBarAppearance()
                val availableMeta = layoutRepo.getAvailableLayouts().map { it.id }.toSet()
                val enabledIds = prefs.enabledLayoutIds.toList().filter { id ->
                    id in availableMeta || id == KiebordPreferences.LAYOUT_AR_ARABIC
                }.ifEmpty { listOf(KiebordPreferences.LAYOUT_EN_QWERTY) }

                val targetPrimaryId = if (enabledIds.contains(prefs.primaryLayoutId)) {
                    prefs.primaryLayoutId
                } else {
                    enabledIds.first()
                }

                val targetPrimary = layoutRepo.getLayout(targetPrimaryId)
                if (primaryAlphaLayout.id != targetPrimary.id || !enabledIds.contains(primaryAlphaLayout.id)) {
                    // Same protections as switchToLayout (Settings
                    // change / late prefs emission): voice stop,
                    // gesture + delayed-recompose cancel, composing
                    // finish, suggestion/space-timing reset. The
                    // prefs path previously skipped voice/gesture,
                    // so dictation in the old layout's language
                    // kept inserting into the new layout.
                    applyLayoutSwitchProtections()
                    primaryAlphaLayout = targetPrimary
                    ensureLayoutProcessorInitialized(targetPrimary)
                    activeLayout = when {
                        isSymbolsMode ->
                            PredefinedLayouts.resolveSymbolsLayout(targetPrimary)
                        PredefinedLayouts.isNumberLayout(activeLayout.id) ->
                            activeLayout
                        else -> targetPrimary
                    }
                    updateAutoCapitalizationState()
                }
                try {
                    getSharedPreferences("kiebord_runtime", Context.MODE_PRIVATE)
                        .edit()
                        .putString("last_active_layout_id", primaryAlphaLayout.id)
                        .apply()
                } catch (_: Exception) {}
                updateSuggestions()
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (::hardwareKeyboardDetector.isInitialized) {
            hardwareKeyboardDetector.onConfigurationChanged(newConfig)
            isHardwareKeyboardConnected = hardwareKeyboardDetector.isConnected
        }
        if (KiebordPreferences.isAdaptiveTheme(preferencesState.theme) || preferencesState.theme == "liquid_auto") {
            val isDark = (newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            colorScheme = com.codepotro.borno.theme.ThemeRepository.getInstance(this).getColorScheme(preferencesState.theme, this, isDark = isDark, tintAmount = preferencesState.themeTintAmount, keyRoundnessDp = preferencesState.keyRoundnessDp)
        }
        syncNavigationBarAppearance()
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onEvaluateInputViewShown(): Boolean {
        // With a physical keyboard, force the input view only when
        // something should be on screen: the compact bar, the full
        // on-screen keyboard, or a bar-expanded keyboard. Support off,
        // or bar + on-screen both off, leaves it to the system.
        val hardwareWantsView = isHardwareKeyboardConnected &&
            preferencesState.hardwareKeyboardEnabled &&
            (preferencesState.hardwareShowToolbar ||
                preferencesState.hardwareShowOnScreenKeyboard ||
                hardwareForceExpandSoftKeyboard)
        return super.onEvaluateInputViewShown() || hardwareWantsView
    }

    private var floatingTouchableRegionInWindow by mutableStateOf<android.graphics.Region?>(null)

    // Window drawable is only visible through the rounded top corners,
    // so it must match the theme background at the TOP edge (gradient
    // start), not the navigation-bar (bottom) colour — otherwise a
    // different-colour line/strip shows at the top and sides.
    private fun resolveWindowBackgroundColor(): Color {
        val fallback = colorScheme.containerBackground.copy(alpha = 1f)
        val gradient = colorScheme.themeSpec?.background?.gradient
        if (gradient != null && gradient.colors.isNotEmpty()) {
            val hex = if (gradient.type == GradientType.LINEAR && kotlin.math.sin(Math.toRadians(gradient.angle.toDouble())) < 0.0) {
                gradient.colors.last()
            } else {
                gradient.colors.first()
            }
            return ThemeColorUtils.parseHexColor(hex, fallback).copy(alpha = 1f)
        }
        return fallback
    }

    private fun resolveNavigationBarColor(): Color {
        val fallback = colorScheme.containerBackground.copy(alpha = 1f)
        val gradient = colorScheme.themeSpec?.background?.gradient
        if (gradient != null && gradient.colors.isNotEmpty()) {
            val hex = if (gradient.type == GradientType.LINEAR && kotlin.math.sin(Math.toRadians(gradient.angle.toDouble())) < 0.0) {
                gradient.colors.first()
            } else {
                gradient.colors.last()
            }
            return ThemeColorUtils.parseHexColor(hex, fallback).copy(alpha = 1f)
        }
        return fallback
    }

    @Suppress("DEPRECATION")
    private fun syncNavigationBarAppearance(win: Window? = window?.window) {
        val targetWindow = win ?: return
        try {
            targetWindow.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION)
            targetWindow.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)

            if (preferencesState.isFloatingMode && !isCompactHardwareBarMode()) {
                targetWindow.navigationBarColor = android.graphics.Color.TRANSPARENT
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    targetWindow.navigationBarDividerColor = android.graphics.Color.TRANSPARENT
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    targetWindow.isNavigationBarContrastEnforced = false
                }
                val isSystemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
                WindowInsetsControllerCompat(targetWindow, targetWindow.decorView).isAppearanceLightNavigationBars = !isSystemDark
            } else {
                val navBgColor = resolveNavigationBarColor()
                targetWindow.navigationBarColor = navBgColor.toArgb()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    targetWindow.navigationBarDividerColor = android.graphics.Color.TRANSPARENT
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    targetWindow.isNavigationBarContrastEnforced = false
                }
                val isDarkNavBg = ThemeColorUtils.isColorDark(navBgColor)
                WindowInsetsControllerCompat(targetWindow, targetWindow.decorView).isAppearanceLightNavigationBars = !isDarkNavBg
            }
        } catch (_: Exception) {}
    }

    private fun updateWindowLayoutForFloating(isFloating: Boolean) {
        try {
            val win = window?.window ?: return
            val layoutParams = win.attributes
            val effectiveFloating = isFloating && !isCompactHardwareBarMode()
            if (effectiveFloating) {
                win.setLayout(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT
                )
                layoutParams.gravity = android.view.Gravity.FILL
            } else {
                win.setLayout(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                )
                layoutParams.gravity = android.view.Gravity.BOTTOM
            }
            win.attributes = layoutParams
        } catch (_: Exception) {}
    }

    private fun applyOpaqueWindowBackground(win: Window) {
        try {
            if (preferencesState.isFloatingMode && !isCompactHardwareBarMode()) {
                win.setBackgroundDrawable(
                    android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT)
                )
                win.decorView.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                return
            }
            val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val headroomPx = ((if (isLandscape) 28f else 56f) * resources.displayMetrics.density).roundToInt()
            val solid = android.graphics.drawable.ColorDrawable(resolveWindowBackgroundColor().toArgb())
            val layers = android.graphics.drawable.LayerDrawable(arrayOf(solid))
            layers.setLayerInsetTop(0, headroomPx)
            win.setBackgroundDrawable(layers)
            win.decorView.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        } catch (_: Exception) {}
    }

    override fun onConfigureWindow(win: Window, isFullscreen: Boolean, isCandidatesOnly: Boolean) {
        super.onConfigureWindow(win, false, isCandidatesOnly)
        // OPAQUE window background: a translucent/transparent IME window
        // let the system Material teal dim flash over the WHOLE screen on
        // panel height changes (device video). Solid container colour,
        // inset below the key-popup headroom so the chat above the
        // keyboard stays visible; no dim, no window animation.
        try {
            applyOpaqueWindowBackground(win)
            win.clearFlags(
                WindowManager.LayoutParams.FLAG_DIM_BEHIND or
                    WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS or
                    WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION
            )
            win.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            win.attributes = win.attributes.apply {
                dimAmount = 0f
                windowAnimations = 0
            }
        } catch (_: Exception) {}
        lifecycleOwner.attachToView(win.decorView)
        updateWindowLayoutForFloating(preferencesState.isFloatingMode)
        syncNavigationBarAppearance(win)
    }

    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        // Panel height changes (Grammar ABC/compact) can make the
        // system restore the teal dim behind the IME window for a
        // few frames (frame-checked device video 2026-12-12:
        // whole-screen teal on Grammar open). onComputeInsets runs
        // on every layout change; re-clear ONLY if it came back,
        // so this never relayout-loops.
        try {
            val win = window?.window
            if (win != null && (win.attributes.flags and
                    WindowManager.LayoutParams.FLAG_DIM_BEHIND != 0 ||
                    win.attributes.dimAmount != 0f)
            ) {
                enforceOpaqueNoDimWindow()
            }
        } catch (_: Exception) {}
        val decorView = window?.window?.decorView ?: return
        val decorHeight = decorView.height
        if (decorHeight <= 0) return

        if (isCompactHardwareBarMode()) {
            outInsets.contentTopInsets = 0
            outInsets.visibleTopInsets = 0
            outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_CONTENT
            return
        }

        if (preferencesState.isFloatingMode) {
            outInsets.contentTopInsets = decorHeight
            outInsets.visibleTopInsets = decorHeight
            outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
            val region = floatingTouchableRegionInWindow
            if (region != null && !region.isEmpty) {
                outInsets.touchableRegion.set(region)
            } else {
                outInsets.touchableRegion.setEmpty()
            }
        } else {
            val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            val headroomDp = if (isLandscape) 28f else 56f
            val headroomPx = (headroomDp * resources.displayMetrics.density).roundToInt()
            val keyboardTopInWindow = headroomPx.coerceIn(0, decorHeight)
            outInsets.contentTopInsets = keyboardTopInWindow
            outInsets.visibleTopInsets = keyboardTopInWindow
            outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_CONTENT
        }
    }

    override fun onCreateInputView(): View {
        window?.window?.decorView?.let { decorView ->
            lifecycleOwner.attachToView(decorView)
        }

        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnLifecycleDestroyed(lifecycleOwner))
            lifecycleOwner.attachToView(this)
        }

        ViewCompat.setOnApplyWindowInsetsListener(composeView) { _, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            navBarInsetBottomPx = nav.bottom.coerceAtLeast(0)
            insets
        }

        composeView.setContent {
            val compactHardwareMode = isCompactHardwareBarMode()
            androidx.compose.runtime.LaunchedEffect(preferencesState.isFloatingMode, compactHardwareMode) {
                updateWindowLayoutForFloating(preferencesState.isFloatingMode)
                // Floating uses a transparent window background, docked an
                // opaque inset one: toggling must re-apply it (and clear
                // dim), else docked->floating keeps the opaque slab over
                // the chat and floating->docked stays see-through/teal.
                enforceOpaqueNoDimWindow()
                syncNavigationBarAppearance()
                window?.window?.decorView?.requestLayout()
            }
            androidx.compose.runtime.LaunchedEffect(colorScheme) {
                syncNavigationBarAppearance()
                window?.window?.let { applyOpaqueWindowBackground(it) }
            }

            val density = LocalDensity.current
            val navBarBottomDp = with(density) { navBarInsetBottomPx.toDp() }

            val defaultPinnedActions = listOf(ToolbarAction.EMOJI, ToolbarAction.TEXT_EDIT, ToolbarAction.TRANSLATE, ToolbarAction.CLIPBOARD, ToolbarAction.SETTINGS)
            val pinnedToolbarActions = preferencesState.pinnedTools.mapNotNull { name ->
                try { ToolbarAction.valueOf(name) } catch (_: Exception) { null }
            }.filter { it != ToolbarAction.SHARE_BORNO && it != ToolbarAction.UNDO && it != ToolbarAction.REDO }.distinct()
            val pinnedSet = pinnedToolbarActions.toSet()
            val drawerToolbarActions = (preferencesState.drawerTools.mapNotNull { name ->
                try { ToolbarAction.valueOf(name) } catch (_: Exception) { null }
            }.filter { it != ToolbarAction.SHARE_BORNO && it != ToolbarAction.UNDO && it != ToolbarAction.REDO && it !in pinnedSet } + ToolbarAction.values().filter { it != ToolbarAction.SHARE_BORNO && it != ToolbarAction.UNDO && it != ToolbarAction.REDO && it !in pinnedSet }).distinct()

            val voiceInputState by voiceInputManager.state.collectAsState()

            // A new suggestion list invalidates the hardware highlight.
            androidx.compose.runtime.LaunchedEffect(activeSuggestions) {
                hardwareCandidateIndex = -1
            }

            val currentActionVisual = remember(currentEditorInfoState, shiftState, manualShiftOneShot) {
                ActionKeyResolver.resolve(currentEditorInfoState, shiftState, manualShiftOneShot)
            }
            val isEmailField = remember(currentEditorInfoState) {
                InputModeResolver.isEmailField(currentEditorInfoState)
            }
            val isIncognitoMode = remember(currentEditorInfoState) {
                InputModeResolver.isIncognitoMode(currentEditorInfoState)
            }
            val isPasswordField = remember(currentEditorInfoState) {
                InputModeResolver.isPasswordField(currentEditorInfoState)
            }
            val availableLayoutIds = remember(preferencesState.enabledLayoutIds) {
                layoutRepo.getAvailableLayouts().map { it.id }.toSet()
            }

            KiebordTheme(
                colorScheme = colorScheme,
                fontFamily = when (preferencesState.keyboardFontId) {
                    "noto_sans_bengali" -> androidx.compose.ui.text.font.FontFamily(androidx.compose.ui.text.font.Font(com.codepotro.borno.theme.R.font.noto_sans_bengali))
                    "noto_serif_bengali" -> androidx.compose.ui.text.font.FontFamily(androidx.compose.ui.text.font.Font(com.codepotro.borno.theme.R.font.noto_serif_bengali))
                    else -> null
                }
            ) {
                if (compactHardwareMode) {
                    HardwareKeyboardBar(
                        activeLayout = activeLayout,
                        suggestions = activeSuggestions,
                        inlineAutofillItems = inlineAutofillItems,
                        selectedCandidateIndex = hardwareCandidateIndex,
                        navBarBottomInset = navBarBottomDp,
                        onCandidateSelect = ::handleCandidateSelect,
                        onCycleLayout = { switchLayoutRelative(forward = true) },
                        onOpenLayoutSettings = ::openLanguagesSettings,
                        onExpandSoftKeyboard = {
                            hardwareForceExpandSoftKeyboard = true
                            window?.window?.decorView?.requestLayout()
                        }
                    )
                } else {
                KeyboardRootView(
                    layout = activeLayout,
                    primaryAlphaLayout = primaryAlphaLayout,
                    isEmailField = isEmailField,
                    isIncognitoMode = isIncognitoMode,
                    isNumberPadActive = activeLayout.id == PredefinedLayouts.NumberPadExtended.id,
                    onToggleNumberPad = {
                        finishComposing()
                        clearLayoutBoundSuggestionState()
                        cancelDelayedRecomposeJobs()
                        resetSpaceTiming()
                        gestureCommitJob?.cancel()
                        isSymbolsMode = false
                        symbolModeAutoReturn.reset()
                        if (activeLayout.id == PredefinedLayouts.NumberPadExtended.id) {
                            activeLayout = alphaLayoutForCurrentEditor()
                            restoreShiftAfterSymbols()
                        } else {
                            saveShiftBeforeSymbols()
                            activeLayout = PredefinedLayouts.NumberPadExtended
                        }
                    },
                    actionKeyVisual = currentActionVisual,
                    shiftState = shiftState,
                    isBornoEasyKarMode = isBornoEasyKarMode,
                    bornoEasyTypedCluster = bornoEasyTypedCluster,
                    inputSessionId = inputSessionId,
                    navBarBottomInset = navBarBottomDp,
                    vibrationEnabled = preferencesState.vibrateOnKeypress,
                    voiceInputState = voiceInputState,
                    voicePunctuationStatus = voicePunctuationStatus,
                    voicePunctuationProvider = voicePunctuationProvider,
                    voicePunctuationState = voicePunctuationState,
                    onStartVoiceTyping = {
                        startVoiceTypingIn(primaryAlphaLayout.language)
                    },
                    onStartVoiceTypingInLanguage = { language ->
                        startVoiceTypingIn(language)
                    },
                    onDismissVoiceTyping = {
                        voicePunctuationGeneration++
                        voiceInputManager.stop()
                    },
                    onVoiceProviderTap = { recheckVoicePunctuation() },
                    voiceProviderChoice = voiceProviderChoice(),
                    onVoiceProviderChoose = { chooseVoiceProvider(it) },
                    voiceTypingEnabled = preferencesState.voiceTypingEnabled && !isPasswordField && !isIncognitoMode &&
                        !PredefinedLayouts.isNumberLayout(activeLayout.id),
                    onKeyPress = { keyDef ->
                        if (keyDef.type == KeyType.DELETE) {
                            deleteRecomposeJob?.cancel()
                            deleteRecomposeJob = null
                            cursorMoveRecomposeJob?.cancel()
                            cursorMoveRecomposeJob = null
                        }
                        performKeyFeedback(keyDef)
                    },
                    onKeyTap = ::handleKeyTap,
                    onKeyLongPress = ::handleKeyLongPress,
                    onTextAction = ::handleTextAction,
                    onSpacebarTrackpadStart = ::handleSpacebarTrackpadStart,
                    onSpacebarTrackpadMove = ::handleSpacebarTrackpadMove,
                    onSpacebarTrackpadEnd = ::handleSpacebarTrackpadEnd,
                    suggestions = activeSuggestions,
                    inlineAutofillItems = inlineAutofillItems,
                    selectedCandidateIndex = hardwareCandidateIndex,
                    suggestionBarMode = preferencesState.suggestionBarMode,
                    onCandidateSelect = ::handleCandidateSelect,
                    hasPersonalMapping = { word ->
                        personalDictionaryRepo.findByWord(word, resolvePersonalDictLanguage()) != null
                    },
                    onSetMapping = ::openPersonalDictionaryForMapping,
                    onUnlearnWord = { word ->
                        userDictionaryRepo.unlearnWord(word)
                        val removedChoice = bornoSuggestionChoiceRepo.unlearnWord(word)
                        if (removedChoice) {
                            val translitMgr = getTransliterationManager()
                            (translitMgr as? GenericTransliterationManager)?.refreshComposing()
                        }
                        updateSuggestions()
                    },
                    clipboardManager = clipboardManager,
                    recentScreenshotManager = recentScreenshotManager,
                    onScreenshotTap = {
                        if (!translatorOpen) insertRecentScreenshot()
                    },
                    onScreenshotItemTap = { shot ->
                        if (!translatorOpen) insertScreenshot(shot)
                    },
                    showRecentScreenshot = preferencesState.showRecentScreenshot,
                    clipboardScreenshotCount = preferencesState.clipboardScreenshotCount,
                    copyPreviewDurationSec = preferencesState.copyPreviewDurationSec,
                    emojiPagerMode = preferencesState.emojiPagerMode,
                    translatorBarSizePercent = preferencesState.translatorBarSizePercent,
                    translatorEngine = preferencesState.translatorEngine,
                    translatorMode = preferencesState.translatorMode,
                    translatorSourceLang = preferencesState.translatorSourceLang,
                    translatorTargetLang = preferencesState.translatorTargetLang,
                    translatorTargetExplicit = preferencesState.translatorTargetExplicit,
                    onTranslatorLanguagesChange = { source, target, explicit ->
                        serviceScope.launch {
                            preferencesRepo.updateTranslatorLanguages(source, target, explicit)
                        }
                    },
                    onTranslatorModeChange = { mode ->
                        serviceScope.launch { preferencesRepo.updateTranslatorMode(mode) }
                    },
                    translatorGeminiModel = preferencesState.translatorGeminiModel,
                    translatorGroqModel = preferencesState.translatorGroqModel,
                    translatorKeepOpen = preferencesState.translatorKeepOpen,
                    phoneticAutoCorrect = preferencesState.phoneticAutoCorrect,
                    suggestionChoiceFor = { raw ->
                        if (::bornoSuggestionChoiceRepo.isInitialized &&
                            preferencesState.bornoRememberSuggestionChoice &&
                            activeLayout.id == KiebordPreferences.LAYOUT_BN_BORNO
                        ) {
                            bornoSuggestionChoiceRepo.getChoice(raw)
                        } else null
                    },
                    onConsumeOneShotShift = {
                        if (shiftState == ShiftState.ONE_SHOT) shiftState = ShiftState.UNSHIFTED
                    },
                    isPasswordField = InputModeResolver.isPasswordField(currentEditorInfoState),
                    isSensitiveEditor = isSensitiveOrNumberEditor(),
                    emojiFontPath = preferencesState.emojiFontPath,
                    keyGapScale = if (resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) preferencesState.keyGapScaleLandscape else preferencesState.keyGapScalePortrait,
                    rowHeightScale = if (resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) preferencesState.rowHeightScaleLandscape else preferencesState.rowHeightScalePortrait,
                    onRequestTypedText = {
                        // Grammar capture: ask for one extra char so
                        // truncation is detectable. A raw last-500
                        // started mid-word/mid-sentence and Apply
                        // rewrote that fragment (spurious capital,
                        // "fixed" partial word) 500 chars back
                        // (bug hunt 2026-12-12). Drop the partial
                        // first word when truncated; Apply's exact
                        // suffix check still guards the replace.
                        try {
                            val raw = currentInputConnection
                                ?.getTextBeforeCursor(501, 0)?.toString() ?: ""
                            if (raw.length <= 500) raw else {
                                val boundary = raw.indexOfFirst { it.isWhitespace() }
                                val trimmed = if (boundary in 0..200) {
                                    raw.substring(boundary + 1)
                                } else raw.substring(1)
                                // Never start on a lone low surrogate.
                                if (trimmed.firstOrNull()?.isLowSurrogate() == true) {
                                    trimmed.substring(1)
                                } else trimmed
                            }
                        } catch (_: Exception) { "" }
                    },
                    onInsertText = { text ->
                        // Translator insert must never land in a
                        // password/incognito/number editor the user
                        // switched to while it was open.
                        if (!isSensitiveOrNumberEditor()) captureEdit {
                            finishComposing()
                            currentInputConnection?.commitText(text, 1)
                            updateSuggestions()
                        }
                    },
                    grammarCloudMode = preferencesState.grammarMode ==
                        KiebordPreferences.GRAMMAR_CLOUD,
                    grammarCloudProvider = preferencesState.grammarCloudProvider,
                    onGrammarModeChange = { cloud ->
                        serviceScope.launch {
                            preferencesRepo.updateGrammarMode(
                                if (cloud) KiebordPreferences.GRAMMAR_CLOUD
                                else KiebordPreferences.GRAMMAR_ON_DEVICE
                            )
                        }
                    },
                    onReplaceTextBeforeCursor = { original, corrected ->
                        // Grammar Apply: replace ONLY if the editor
                        // still ends with the exact text captured when
                        // Grammar was opened; never blind-delete.
                        var applied = false
                        if (original.isEmpty() && corrected.isNotBlank() &&
                            !isSensitiveOrNumberEditor()) {
                            // Direct text typed in the Grammar panel:
                            // insert the correction at the cursor.
                            captureEdit {
                                finishComposing()
                                val ic = currentInputConnection
                                if (ic != null) {
                                    ic.commitText(corrected, 1)
                                    applied = true
                                    updateSuggestions()
                                }
                            }
                        } else if (original.isNotEmpty() && corrected.isNotBlank() &&
                            !isSensitiveOrNumberEditor()) {
                            captureEdit {
                                finishComposing()
                                val ic = currentInputConnection
                                val before = try {
                                    ic?.getTextBeforeCursor(original.length, 0)?.toString() ?: ""
                                } catch (_: Throwable) { "" }
                                if (ic != null && before == original) {
                                    ic.deleteSurroundingText(original.length, 0)
                                    ic.commitText(corrected, 1)
                                    applied = true
                                    updateSuggestions()
                                }
                            }
                        }
                        applied
                    },
                    onTranslateComposing = { text ->
                        if (isSensitiveOrNumberEditor()) {
                            translatorComposingActive = false
                            lastTranslatorComposingText = ""
                            return@KeyboardRootView
                        }
                        // Gboard-style live translation in the send box.
                        // REPLACE the composing region, never append: skip
                        // re-sends of the same text, and skip when the
                        // editor already ends with it as committed text
                        // (keep-open reopen after the editor committed the
                        // composing text on hide would otherwise duplicate).
                        val ic = currentInputConnection
                        if (text.isNotEmpty() && text == lastTranslatorComposingText) {
                            val before = try {
                                ic?.getTextBeforeCursor(text.length, 0)?.toString() ?: ""
                            } catch (_: Throwable) { "" }
                            if (before == text && !translatorComposingActive) {
                                // Already committed in the editor; do not append again.
                            } else {
                                translatorComposingActive = true
                                try { ic?.setComposingText(text, 1) } catch (_: Throwable) {}
                            }
                        } else {
                            lastTranslatorComposingText = text
                            translatorComposingActive = text.isNotEmpty()
                            try { ic?.setComposingText(text, 1) } catch (_: Throwable) {}
                        }
                    },
                    onTranslateCommit = {
                        if (isSensitiveOrNumberEditor()) {
                            translatorComposingActive = false
                            lastTranslatorComposingText = ""
                            return@KeyboardRootView
                        }
                        captureEdit {
                            translatorComposingActive = false
                            lastTranslatorComposingText = ""
                            try { currentInputConnection?.finishComposingText() } catch (_: Throwable) {}
                            try { updateSuggestions() } catch (_: Throwable) {}
                        }
                    },
                    onTranslateCancel = {
                        historyBaseline = null
                        translatorComposingActive = false
                        lastTranslatorComposingText = ""
                        try {
                            currentInputConnection?.setComposingText("", 1)
                            currentInputConnection?.finishComposingText()
                        } catch (_: Throwable) {}
                    },
                    onTranslateOpenChange = { open ->
                        translatorOpen = open
                        if (open) freezeHistoryBaseline()
                    },
                    onTranslatorVoiceSinkChange = { sink -> translatorVoiceSink = sink },
                    onHardwareIsolatedKeySinkChange = { sink ->
                        hardwareIsolatedKeySink = sink
                    },
                    onPasteClip = { clipText ->
                        if (translatorOpen) return@KeyboardRootView
                        // Expired OTP must not paste from a stale pill/
                        // panel row rendered before expiry: purge
                        // alone was not enough, the captured clipText
                        // was then committed unconditionally.
                        val purged = clipboardManager.purgeExpiredClips()
                        if (clipText.trim() in purged &&
                            clipboardManager.clips.none {
                                it.text.trim() == clipText.trim()
                            }
                        ) return@KeyboardRootView
                        captureEdit(showPill = true) {
                            val ic = currentInputConnection
                            finishComposing()
                            lastGestureCommittedWord = ""
                            isGestureAlternativeActive = false
                            ic?.commitText(clipText, 1)
                            updateSuggestions()
                        }
                    },
                    onOpenClipboardSettings = ::openClipboardSettings,
                    historyCanUndo = historyCanUndo,
                    historyCanRedo = historyCanRedo,
                    undoPillUntilMs = undoPillUntilMs,
                    undoPillAction = undoPillAction,
                    onHistoryUndo = { if (!translatorOpen) performHistoryUndo() },
                    onHistoryRedo = { if (!translatorOpen) performHistoryRedo() },
                    onGestureCommit = ::handleGestureCommit,
                    onGestureLivePredict = ::predictLiveGestureCandidate,
                    suggestionsEnabled = preferencesState.suggestionsEnabled,
                    gestureTypingEnabled = preferencesState.gestureTypingEnabled && activeLayout.isQwertyBased(),
                    showGestureTrail = preferencesState.showGestureTrail,
                    longPressDelayMs = preferencesState.longPressDelayMs.toLong(),
                    longPressPrimaryShortcutsEnabled = preferencesState.longPressPrimaryShortcutsEnabled,
                    longPressPrimaryShortcutsSecondary = preferencesState.longPressPrimaryShortcutsSecondary,
                    cursorTrackpadEnabled = preferencesState.cursorTrackpadEnabled,
                    heightScalePortrait = preferencesState.keyboardHeightScale,
                    heightScaleLandscape = preferencesState.keyboardHeightScaleLandscape,
                    chinPaddingPortraitDp = preferencesState.chinPaddingPortraitDp,
                    chinPaddingLandscapeDp = preferencesState.chinPaddingLandscapeDp,
                    horizontalMarginPortraitDp = preferencesState.horizontalMarginPortraitDp,
                    horizontalMarginLandscapeDp = preferencesState.horizontalMarginLandscapeDp,
                    onResizerValuesChange = { isLandscape, scale, chinDp, marginDp ->
                        serviceScope.launch {
                            preferencesRepo.updateKeyboardResizerValues(isLandscape, scale, chinDp, marginDp)
                        }
                    },
                    defaultShowNumberRow = preferencesState.showNumberRow,
                    extraRowOverrides = preferencesState.extraRowOverrides,
                    onNumberRowToggle = { enabled ->
                        serviceScope.launch { preferencesRepo.updateShowNumberRow(enabled) }
                    },
                    showKeyBorders = preferencesState.showKeyBorders,
                    showKeyShadows = preferencesState.showKeyShadows,
                    defaultShowSecondaryKeys = preferencesState.showSecondaryKeys,
                    onSecondaryKeysToggle = { enabled ->
                        serviceScope.launch { preferencesRepo.updateShowSecondaryKeys(enabled) }
                    },
                    defaultShowKeyPopups = preferencesState.showKeyPopups,
                    onKeyPopupsToggle = { enabled ->
                        serviceScope.launch { preferencesRepo.updateShowKeyPopups(enabled) }
                    },
                    showGlobeKey = preferencesState.showGlobeKey,
                    showEmojiKey = preferencesState.showEmojiKey,
                    defaultShowEmojiRow = preferencesState.showEmojiRow,
                    recentEmojis = preferencesState.recentEmojis,
                    onEmojiRowToggle = { enabled ->
                        serviceScope.launch { preferencesRepo.updateShowEmojiRow(enabled) }
                    },
                    onRecordRecentEmoji = { emoji ->
                        serviceScope.launch { preferencesRepo.recordRecentEmoji(emoji) }
                    },
                    defaultTraditionalMode = preferencesState.traditionalModeFor(primaryAlphaLayout.id),
                    alphaLayoutId = primaryAlphaLayout.id,
                    onTraditionalModeToggle = { enabled ->
                        // Alpha layout id, never symbols/number: toggling
                        // while symbols were up wrote the override for
                        // the symbols id and the alpha layout kept its
                        // old mode.
                        serviceScope.launch {
                            preferencesRepo.updateTraditionalMode(primaryAlphaLayout.id, enabled)
                        }
                    },
                    initialPinnedTools = pinnedToolbarActions,
                    initialDrawerTools = drawerToolbarActions,
                    onToolbarToolsChange = { newPinned, newDrawer ->
                        serviceScope.launch {
                            preferencesRepo.updateToolbarTools(
                                newPinned.map { it.name },
                                newDrawer.map { it.name }
                            )
                        }
                    },
                    onHeightScaleChange = { scale ->
                        serviceScope.launch {
                            preferencesRepo.updateKeyboardHeightScale(scale)
                        }
                    },
                    onDeleteSwipeMove = ::handleDeleteSwipeMove,
                    onDeleteSwipeEnd = ::handleDeleteSwipeEnd,
                    onDeleteSwipeCancel = ::handleDeleteSwipeCancel,
                    onDeleteLongPressEnd = ::handleDeleteLongPressEnd,
                    fastDeleteEnabled = preferencesState.fastDeleteEnabled &&
                        !InputModeResolver.isPasswordField(currentEditorInfoState) &&
                        !PredefinedLayouts.isNumberLayout(activeLayout.id),
                    selectiveDeleteEnabled = preferencesState.selectiveDeleteEnabled &&
                        !InputModeResolver.isPasswordField(currentEditorInfoState) &&
                        !PredefinedLayouts.isNumberLayout(activeLayout.id),
                    spacebarSwipeMode = preferencesState.spacebarSwipeMode,
                    onFastDelete = ::handleFastDelete,
                    enabledLayoutIds = preferencesState.enabledLayoutIds.toList().filter { id ->
                        id in availableLayoutIds || id == KiebordPreferences.LAYOUT_AR_ARABIC
                    }.ifEmpty { listOf(KiebordPreferences.LAYOUT_EN_QWERTY) },
                    onSwitchToLayout = ::switchToLayout,
                    onOpenLanguagesSettings = ::openLanguagesSettings,
                    onOpenInputMethodPicker = ::openInputMethodPicker,
                    onOpenThemeSettings = ::openThemeSettings,
                    defaultOneHandedMode = when (preferencesState.oneHandedMode) {
                        KiebordPreferences.ONE_HANDED_LEFT -> "LEFT"
                        KiebordPreferences.ONE_HANDED_RIGHT -> "RIGHT"
                        else -> "OFF"
                    },
                    onOneHandedModeChange = { mode ->
                        if (!preferencesState.isFloatingMode) {
                            serviceScope.launch {
                                val prefMode = when (mode) {
                                    "LEFT" -> KiebordPreferences.ONE_HANDED_LEFT
                                    "RIGHT" -> KiebordPreferences.ONE_HANDED_RIGHT
                                    else -> KiebordPreferences.ONE_HANDED_OFF
                                }
                                preferencesRepo.updateOneHandedMode(prefMode)
                            }
                        }
                    },
                    isFloatingMode = preferencesState.isFloatingMode,
                    floatingWidthPortraitDp = preferencesState.floatingWidthPortraitDp,
                    floatingWidthLandscapeDp = preferencesState.floatingWidthLandscapeDp,
                    floatingHeightScalePortrait = preferencesState.floatingHeightScalePortrait,
                    floatingHeightScaleLandscape = preferencesState.floatingHeightScaleLandscape,
                    floatingOffsetRatioXPortrait = preferencesState.floatingOffsetRatioXPortrait,
                    floatingOffsetRatioYPortrait = preferencesState.floatingOffsetRatioYPortrait,
                    floatingOffsetRatioXLandscape = preferencesState.floatingOffsetRatioXLandscape,
                    floatingOffsetRatioYLandscape = preferencesState.floatingOffsetRatioYLandscape,
                    onFloatingModeChange = { enabled ->
                        serviceScope.launch {
                            if (enabled && preferencesState.oneHandedMode != KiebordPreferences.ONE_HANDED_OFF) {
                                preferencesRepo.updateOneHandedMode(KiebordPreferences.ONE_HANDED_OFF)
                            }
                            preferencesRepo.updateFloatingMode(enabled)
                        }
                    },
                    onFloatingSizeChange = { isLandscape, widthDp, heightScale ->
                        serviceScope.launch {
                            preferencesRepo.updateFloatingSize(isLandscape, widthDp, heightScale)
                        }
                    },
                    onFloatingPositionChange = { isLandscape, ratioX, ratioY ->
                        serviceScope.launch {
                            preferencesRepo.updateFloatingPosition(isLandscape, ratioX, ratioY)
                        }
                    },
                    onFloatingTouchableRegionChanged = { region ->
                        floatingTouchableRegionInWindow = region
                        window?.window?.decorView?.requestLayout()
                    },
                    onThemeToggle = ::openThemeSettings
                )
                }
            }
        }
        return composeView
    }


    // Re-apply on every show: system window reconfiguration can restore
    // the Material teal dim/background between shows (whole-screen teal
    // flash in device video), even though onConfigureWindow cleared it.
    private fun enforceOpaqueNoDimWindow() {
        try {
            val win = window?.window ?: return
            applyOpaqueWindowBackground(win)
            win.clearFlags(
                WindowManager.LayoutParams.FLAG_DIM_BEHIND or
                    WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS or
                    WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION
            )
            win.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            win.attributes = win.attributes.apply {
                dimAmount = 0f
                windowAnimations = 0
            }
        } catch (_: Exception) {}
    }

    private var lastUpdateCheckBroadcastMs = 0L

    override fun onWindowShown() {
        super.onWindowShown()
        clipboardManager.reloadAfterUnlockIfNeeded()
        clipboardManager.onInputViewShown()
        enforceOpaqueNoDimWindow()
        // Update notification check also from keyboard show (the app
        // may not be opened for days, so the daily alarm + app-open
        // check alone missed new builds). Throttled to 1h here and
        // again in UpdateNotification; silent, no user data.
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastUpdateCheckBroadcastMs > 50L * 60 * 1000) {
            lastUpdateCheckBroadcastMs = nowMs
            try {
                sendBroadcast(
                    Intent().setClassName(
                        packageName,
                        "com.codepotro.borno.kiebord.update.UpdateCheckReceiver"
                    )
                )
            } catch (_: Exception) {
            }
        }
        lifecycleOwner.onStart()
        syncNavigationBarAppearance()
        window?.window?.decorView?.let { ViewCompat.requestApplyInsets(it) }
        val info = currentEditorInfoState ?: currentInputEditorInfo
        updateClipboardCaptureGate(info)
        if (!clipboardManager.captureSuppressed) {
            clipboardManager.syncFromSystemClipboard(this)
            serviceScope.launch {
                delay(150)
                clipboardManager.syncFromSystemClipboard(this@KiebordService)
            }
        } else {
            clipboardManager.purgeExpiredClips()
        }
    }

    /** Icon state with optional timed return to idle; a newer
     *  transition cancels the pending reset via the seq guard. */
    private fun setVoicePunctuationState(state: String, resetAfterMs: Long = 0) {
        val seq = ++voicePunctuationStateSeq
        voicePunctuationState = state
        if (resetAfterMs > 0) {
            serviceScope.launch {
                delay(resetAfterMs)
                if (voicePunctuationStateSeq == seq) {
                    voicePunctuationState = "idle"
                }
            }
        }
    }

    private fun isCloudVoicePunctuationMode(): Boolean =
        preferencesState.voicePunctuationMode ==
            KiebordPreferences.VOICE_PUNCTUATION_GEMINI ||
            preferencesState.voicePunctuationMode ==
            KiebordPreferences.VOICE_PUNCTUATION_GROQ

    /** Provider chosen in the long-press popup; persisted in
     *  the same preference Settings uses, so it stays always
     *  (user 2026-12-12). Default with no choice saved is the
     *  on-device/mobile model (repository default: model if
     *  downloaded, otherwise Google speech punctuation). */
    private fun voiceProviderChoice(): String = when (
        preferencesState.voicePunctuationMode
    ) {
        KiebordPreferences.VOICE_PUNCTUATION_GEMINI -> "gemini"
        KiebordPreferences.VOICE_PUNCTUATION_GROQ -> "groq"
        // Google mode shows the on-device circle; long-press
        // then offers Gemini + Groq as the other two.
        KiebordPreferences.VOICE_PUNCTUATION_GOOGLE -> "ondevice"
        else -> "ondevice"
    }

    private fun chooseVoiceProvider(choice: String) {
        // Invalidate any in-flight cloud/on-device revision from
        // the OLD provider: without this its result landed after
        // the switch, flipped the logo back to the old provider
        // and overwrote the "select kora hoyeche" status (bug
        // hunt 2026-12-12). Pending counts still settle in their
        // finally blocks; dictated text itself is untouched.
        voicePunctuationGeneration++
        val mode = when (choice) {
            "gemini" -> KiebordPreferences.VOICE_PUNCTUATION_GEMINI
            "groq" -> KiebordPreferences.VOICE_PUNCTUATION_GROQ
            // On-device choice: the mobile model when downloaded;
            // if it is not downloaded, Google speech punctuation
            // runs instead (user 2026-12-12).
            else -> if (banglaPunctuationModel.isPackInstalled()) {
                KiebordPreferences.VOICE_PUNCTUATION_YELLOW
            } else {
                KiebordPreferences.VOICE_PUNCTUATION_GOOGLE
            }
        }
        // Optimistic local state so the icon switches at once;
        // DataStore flow then confirms the same value.
        preferencesState = preferencesState.copy(
            voicePunctuationMode = mode
        )
        serviceScope.launch {
            preferencesRepo.updateVoicePunctuationMode(mode)
        }
        voicePunctuationProvider = if (isCloudVoicePunctuationMode()) {
            geminiVoicePunctuator.expectedProvider(choice)
        } else {
            "ondevice"
        }
        setVoicePunctuationState("idle")
        showVoicePunctuationStatus(
            when (choice) {
                "gemini" -> "Gemini select করা হয়েছে"
                "groq" -> "Groq select করা হয়েছে"
                // No pack downloaded: Google punctuation runs,
                // not the on-device model — say so honestly.
                else -> if (mode ==
                    KiebordPreferences.VOICE_PUNCTUATION_GOOGLE
                ) {
                    "Model নেই — Google punctuation চলছে"
                } else {
                    "On-device model select করা হয়েছে"
                }
            }
        )
        if (mode != KiebordPreferences.VOICE_PUNCTUATION_PAUSE &&
            mode != KiebordPreferences.VOICE_PUNCTUATION_GOOGLE
        ) {
            banglaPunctuationModel.preload()
            englishPunctuationModel.preload()
        }
    }

    /** Voice-bar status line with timed clear (same 5s as the
     *  quota status); a newer status is never cleared by an
     *  older timer. */
    private fun showVoicePunctuationStatus(status: String) {
        voicePunctuationStatus = status
        serviceScope.launch {
            delay(5000)
            if (voicePunctuationStatus == status) {
                voicePunctuationStatus = ""
            }
        }
    }

    /**
     * Provider-icon tap (user 2026-12-11): re-check the WHOLE
     * dictated session's punctuation with the selected
     * provider/model and fix the errors in place.
     * - Gemini mode: forced whole-session call now (batch wait
     *   and short-session skip bypassed, cache bypassed like
     *   translator logo regenerate; quota cooldowns still
     *   respected, Groq fallback, then on-device re-check).
     * - Pause/Yellow/KeyForge: on-device re-run per segment,
     *   existing correct marks merged in.
     * - Google mode: no punctuation engine of ours to re-check
     *   with (Google-only was the user's selection), say so.
     * Editor guards: same editor/session dictation started in,
     * never password/incognito/number, never translator voice
     * (that text lives in the translator source, not this
     * editor session), never with a selection, and the tracker
     * revision itself verifies the dictated text still sits
     * right before the cursor — moved/edited text is dropped,
     * never blind-deleted. Mic keeps listening throughout.
     */
    private fun recheckVoicePunctuation() {
        if (!::voiceInputManager.isInitialized ||
            !voiceInputManager.isListening
        ) return
        // Every guard answers on the status line: a tap that
        // silently does nothing reads as a dead button.
        if (pendingGeminiRevisions > 0 || voiceRecheckInFlight) {
            showVoicePunctuationStatus("Recheck চলছে…")
            return
        }
        if (translatorOpen || translatorVoiceSink != null) {
            showVoicePunctuationStatus(
                "Translator voice-এ recheck নেই"
            )
            return
        }
        if (isSensitiveOrNumberEditor() ||
            currentInputConnection == null ||
            (voiceEditorKey != null &&
                voiceEditorKey != editorKeyOf(
                    currentEditorInfoState ?: currentInputEditorInfo
                ))
        ) {
            showVoicePunctuationStatus(
                "এই field-এ recheck হবে না"
            )
            return
        }
        val selected = try {
            currentInputConnection?.getSelectedText(0)?.toString()
        } catch (_: Throwable) {
            null
        }
        if (!selected.isNullOrEmpty()) {
            showVoicePunctuationStatus(
                "Selection সরিয়ে recheck করো"
            )
            return
        }
        // Dictated portion of this voice session only — text
        // that was already in the editor is never re-checked
        // or sent anywhere (user 2026-12-11: পুরনো গুলো
        // recheck করতে হবে না, voice-টুকুই recheck করবে).
        // Google mode never populates session segments, so its
        // snapshot is always null: checking snapshot first made
        // the Google explanation unreachable and the tap falsely
        // said "say something first" with text on screen.
        if (VoicePunctuationMode.fromPreference(
                preferencesState.voicePunctuationMode
            ) == VoicePunctuationMode.GOOGLE
        ) {
            showVoicePunctuationStatus(
                "Google mode-এ recheck নেই — KeyForge/Pause/Gemini-Groq নাও"
            )
            return
        }
        val snapshot = voiceSessionTracker.recheckSnapshot()
        if (snapshot == null) {
            // A live partial alone cannot be re-checked (the
            // recognizer overwrites it); say so honestly instead
            // of "say something first" while text is on screen.
            showVoicePunctuationStatus(
                if (voiceSessionTracker.hasLivePartial) {
                    "কথা শেষ হলে recheck করো"
                } else {
                    "আগে কিছু বলো — তারপর recheck"
                }
            )
            return
        }
        when (val mode = VoicePunctuationMode.fromPreference(
            preferencesState.voicePunctuationMode
        )) {
            VoicePunctuationMode.GOOGLE ->
                showVoicePunctuationStatus(
                    "Google mode-এ recheck নেই — KeyForge/Pause/Gemini-Groq নাও"
                )
            VoicePunctuationMode.GEMINI,
            VoicePunctuationMode.GROQ -> {
                if (!flushGeminiSessionRevision(
                        micOff = false,
                        force = true,
                        recheckSnapshot = snapshot
                    )
                ) {
                    // Guard raced (editor/mode changed): the
                    // on-device re-check still fixes what it can.
                    onDeviceVoiceRecheck(snapshot, mode)
                }
            }
            VoicePunctuationMode.PAUSE,
            VoicePunctuationMode.YELLOW ->
                onDeviceVoiceRecheck(snapshot, mode)
        }
    }

    /** On-device whole-session re-check; model inference runs
     *  off-thread on the snapshot, the edit lands on the main
     *  thread only if every editor guard still holds. */
    private fun onDeviceVoiceRecheck(
        snapshot: VoiceRecheckSnapshot,
        mode: VoicePunctuationMode,
        keepStatus: Boolean = false
    ) {
        if (voiceRecheckInFlight) return
        voiceRecheckInFlight = true
        val generation = voicePunctuationGeneration
        val revisionSession = inputSessionId
        val revisionEditorKey =
            editorKeyOf(currentEditorInfoState ?: currentInputEditorInfo)
        voicePunctuationProvider = "ondevice"
        setVoicePunctuationState("working")
        if (!keepStatus) voicePunctuationStatus = ""
        serviceScope.launch {
            try {
                val candidate = withContext(Dispatchers.IO) {
                    // KeyForge pack installed but still loading:
                    // wait briefly so the re-check really runs
                    // the model instead of silently falling back
                    // to the pause rule (same result as before =
                    // "recheck does nothing" on device).
                    if (mode != VoicePunctuationMode.PAUSE) {
                        // Wait for the model the dictated script
                        // actually uses: Bangla-only waiting left
                        // English re-check silently on the pause
                        // rule while its pack loaded. A failed
                        // (corrupt) load stops the wait at once.
                        val dictated = snapshot.rawSegments
                            .joinToString(" ")
                        val waits = listOf(
                            Triple(
                                dictated.any { it in '\u0980'..'\u09FF' } &&
                                    banglaPunctuationModel.isPackInstalled(),
                                { banglaPunctuationModel.isReady() ||
                                    banglaPunctuationModel.isLoadFailed() },
                                { banglaPunctuationModel.preload() }
                            ),
                            Triple(
                                dictated.any { it in 'a'..'z' || it in 'A'..'Z' } &&
                                    englishPunctuationModel.isPackInstalled(),
                                { englishPunctuationModel.isReady() ||
                                    englishPunctuationModel.isLoadFailed() },
                                { englishPunctuationModel.preload() }
                            )
                        ).filter { it.first }
                        waits.forEach { it.third() }
                        var waitedMs = 0
                        while (waits.any { !it.second() } &&
                            waitedMs < 3000
                        ) {
                            Thread.sleep(100)
                            waitedMs += 100
                        }
                    }
                    voiceSessionTracker.onDeviceRecheckCandidate(
                        snapshot, mode
                    )
                }
                // Same generation/session/editor, not sensitive,
                // not translator, no selection: or drop it and
                // the dictated text stands exactly as it was.
                val selectedNow = try {
                    currentInputConnection?.getSelectedText(0)
                        ?.toString()
                } catch (_: Throwable) {
                    null
                }
                if (generation == voicePunctuationGeneration &&
                    revisionSession == inputSessionId &&
                    revisionEditorKey == editorKeyOf(
                        currentEditorInfoState ?: currentInputEditorInfo
                    ) &&
                    !isSensitiveOrNumberEditor() &&
                    !translatorOpen && translatorVoiceSink == null &&
                    selectedNow.isNullOrEmpty()
                ) {
                    if (candidate == null) {
                        setVoicePunctuationState(
                            "error", resetAfterMs = 5000
                        )
                        if (!keepStatus) {
                            showVoicePunctuationStatus(
                                "Recheck করা যায়নি — লেখা আগেরটাই আছে"
                            )
                        }
                    } else {
                        val edit = voiceSessionTracker.reviseFinalRange(
                            0, snapshot.endIndex, candidate,
                            ::readTextBeforeCursorForVoice
                        )
                        if (edit == null) {
                            // Editor text moved/edited since
                            // dictation: dropped, never blind-
                            // deleted, and say so honestly.
                            setVoicePunctuationState(
                                "error", resetAfterMs = 5000
                            )
                            if (!keepStatus) {
                                showVoicePunctuationStatus(
                                    "Recheck করা যায়নি — লেখা আগেরটাই আছে"
                                )
                            }
                        } else {
                            applyVoiceEdit(edit)
                            updateSuggestions()
                            setVoicePunctuationState(
                                "done", resetAfterMs = 1200
                            )
                            if (!keepStatus) {
                                showVoicePunctuationStatus(
                                    if (edit.isNoOp) {
                                        "Recheck done — punctuation ঠিক আছে"
                                    } else {
                                        "Recheck done — punctuation ঠিক করা হয়েছে"
                                    }
                                )
                            }
                        }
                    }
                } else if (generation == voicePunctuationGeneration) {
                    // Guard dropped it (selection/translator/
                    // sensitive raced in): do not leave the
                    // icon spinning on a re-check that will
                    // never land.
                    setVoicePunctuationState("idle")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                if (generation == voicePunctuationGeneration) {
                    setVoicePunctuationState(
                        "error", resetAfterMs = 5000
                    )
                }
            } finally {
                voiceRecheckInFlight = false
            }
        }
    }

    /**
     * Gemini voice punctuation: only in Gemini mode, only the
     * dictated final utterance, one request (quota guard inside
     * the punctuator caches/cools down). Status shows in the
     * voice bar; mic is never touched here.
     */
    /** One dictated final joins the Gemini batch; flush only
     *  when the policy says enough context gathered. While
     *  waiting, the bar honestly shows the on-device done state
     *  (that punctuation is already in the editor), not a
     *  spinning Gemini logo for a call not yet made. */
    private fun queueGeminiSessionRevision(rawText: String) {
        if (!isCloudVoicePunctuationMode()) return
        val raw = rawText.trim()
        if (raw.isEmpty()) return
        geminiPendingSegments++
        geminiPendingWords += raw.split(' ').count { it.isNotBlank() }
        if (!flushGeminiSessionRevision(micOff = false)) {
            // Batch still gathering: on-device punctuation is in
            // the editor, but the icon must keep showing the
            // provider that will actually run next (Gemini, or
            // Groq during its cooldown, or on-device when both
            // are limited) — flipping to the phone icon here made
            // it look like all three providers run at once.
            voicePunctuationProvider = geminiVoicePunctuator.expectedProvider(voiceProviderChoice())
            setVoicePunctuationState("done", resetAfterMs = 1200)
        }
    }

    /** Returns true when a Gemini call was actually started.
     *  [force] = provider-icon tap re-check: whole session now,
     *  cache bypassed, on-device re-check if the cloud call
     *  cannot produce a candidate (quota/no key/error). */
    private fun flushGeminiSessionRevision(
        micOff: Boolean,
        force: Boolean = false,
        recheckSnapshot: VoiceRecheckSnapshot? = null
    ): Boolean {
        // Revision belongs to the editor/session dictation started
        // in; after a switch it must not apply to the new field
        // (and never to password/incognito/number).
        if (isSensitiveOrNumberEditor() ||
            (voiceEditorKey != null &&
                voiceEditorKey != editorKeyOf(currentEditorInfoState ?: currentInputEditorInfo))
        ) {
            geminiPendingSegments = 0
            geminiPendingWords = 0
            return false
        }
        if (!isCloudVoicePunctuationMode()) {
            geminiPendingSegments = 0
            geminiPendingWords = 0
            return false
        }
        when (VoiceGeminiBatchPolicy.decide(
            pendingSegments = geminiPendingSegments,
            pendingWords = geminiPendingWords,
            sessionWords = voiceSessionTracker.sessionWordCount,
            micOff = micOff,
            force = force
        )) {
            VoiceGeminiBatchPolicy.Decision.WAIT -> return false
            VoiceGeminiBatchPolicy.Decision.SKIP_ONDEVICE -> {
                geminiPendingSegments = 0
                geminiPendingWords = 0
                return false
            }
            VoiceGeminiBatchPolicy.Decision.FLUSH -> Unit
        }
        val end = voiceSessionTracker.rawSegmentCount
        if (end <= 0) {
            geminiPendingSegments = 0
            geminiPendingWords = 0
            return false
        }
        // Whole session when it fits the punctuator cap (the
        // normal case: first/last marks re-read together).
        // A forced icon re-check of a longer session chunks the
        // WHOLE session into cap-sized ranges, run in order:
        // sending only from the last checkpoint re-checked just
        // the tail while the status claimed the whole session
        // was done. A normal flush of a long session still
        // sends from the last checkpoint, trimmed to fit.
        val ranges = mutableListOf<Pair<Int, Int>>()
        if (force && voiceSessionTracker.sessionRawText().length >
            GeminiVoicePunctuator.MAX_CHARS
        ) {
            var chunkStart = 0
            while (chunkStart < end) {
                var chunkEnd = chunkStart + 1
                while (chunkEnd < end &&
                    voiceSessionTracker.sessionRawText(
                        chunkStart, chunkEnd + 1
                    ).length <= GeminiVoicePunctuator.MAX_CHARS
                ) chunkEnd++
                ranges += chunkStart to chunkEnd
                chunkStart = chunkEnd
            }
        } else {
            var start = 0
            if (voiceSessionTracker.sessionRawText().length >
                GeminiVoicePunctuator.MAX_CHARS
            ) {
                start = geminiCheckpointSegment.coerceIn(0, end - 1)
                while (start < end - 1 &&
                    voiceSessionTracker.sessionRawText(start, end).length >
                    GeminiVoicePunctuator.MAX_CHARS
                ) start++
            }
            ranges += start to end
        }
        geminiPendingSegments = 0
        geminiPendingWords = 0
        geminiCheckpointSegment = end
        fun runRange(index: Int, anyChanged: Boolean) {
            if (index >= ranges.size) {
                if (recheckSnapshot != null) {
                    showVoicePunctuationStatus(
                        if (anyChanged) {
                            "Recheck done — punctuation ঠিক করা হয়েছে"
                        } else {
                            "Recheck done — punctuation ঠিক আছে"
                        }
                    )
                }
                return
            }
            val (rangeStart, rangeEnd) = ranges[index]
            if (voiceSessionTracker.sessionRawText(rangeStart, rangeEnd)
                    .isBlank()
            ) {
                runRange(index + 1, anyChanged)
                return
            }
            maybeGeminiPunctuate(
                voiceSessionTracker.sessionRawText(rangeStart, rangeEnd),
                forceRefresh = force,
                onFallback = {
                    // Failed/quota range must not be skipped by
                    // the next flush: checkpoint was advanced
                    // before the async call, restore it to this
                    // range (unless a newer flush moved it).
                    if (geminiCheckpointSegment == end) {
                        geminiCheckpointSegment = rangeStart
                    }
                    if (force && recheckSnapshot != null) {
                        // Quota/no key/error: the tap still fixes
                        // what the on-device model/rules can,
                        // whole session, keeping quota status up.
                        onDeviceVoiceRecheck(
                            recheckSnapshot,
                            VoicePunctuationMode.fromPreference(
                                preferencesState.voicePunctuationMode
                            ),
                            keepStatus = true
                        )
                    }
                }
            ) { candidate ->
                val edit = voiceSessionTracker.reviseFinalRange(
                    rangeStart, rangeEnd, candidate,
                    ::readTextBeforeCursorForVoice
                )
                if (edit == null) {
                    if (recheckSnapshot != null) {
                        setVoicePunctuationState(
                            "error", resetAfterMs = 5000
                        )
                        showVoicePunctuationStatus(
                            "Recheck করা যায়নি — লেখা আগেরটাই আছে"
                        )
                    }
                } else {
                    applyVoiceEdit(edit)
                    updateSuggestions()
                    runRange(index + 1, anyChanged || !edit.isNoOp)
                }
            }
        }
        runRange(0, false)
        return true
    }

    private fun maybeGeminiPunctuate(
        rawText: String,
        forceRefresh: Boolean = false,
        // Provider-icon tap re-check only: cloud produced no
        // candidate (quota/no key/error), run the on-device
        // whole-session re-check instead of doing nothing.
        onFallback: (() -> Unit)? = null,
        applyCandidate: (String) -> Unit
    ) {
        if (!isCloudVoicePunctuationMode()) return
        val raw = rawText.trim()
        if (raw.isEmpty()) return
        if (isSensitiveOrNumberEditor()) return
        pendingGeminiRevisions++
        val generation = voicePunctuationGeneration
        val revisionSession = inputSessionId
        val revisionEditorKey = editorKeyOf(currentEditorInfoState ?: currentInputEditorInfo)
        // Show the provider this call will actually start with;
        // without this the previous utterance's logo pulses while
        // queued. Quota-aware: during Gemini's cooldown that is
        // Groq, not a hardcoded Gemini logo (user 2026-12-11:
        // limit শেষ, Groq চলছে, কিন্তু Groq logo দেখায় না).
        voicePunctuationProvider = geminiVoicePunctuator.expectedProvider(voiceProviderChoice())
        setVoicePunctuationState("working")
        serviceScope.launch {
            var candidate: String? = null
            try {
                val result = geminiVoicePunctuator.punctuate(
                    raw,
                    preferencesState.translatorGeminiModel,
                    preferencesState.translatorGroqModel,
                    onProvider = {
                        if (generation == voicePunctuationGeneration) {
                            voicePunctuationProvider = it
                            // A queued call starting now must restore
                            // the pulse an earlier completion may have
                            // ended.
                            setVoicePunctuationState("working")
                        }
                    },
                    forceRefresh = forceRefresh,
                    preferredProvider = voiceProviderChoice()
                )
                candidate = result.candidate
                // Only the last queued revision publishes a terminal
                // state; an earlier completion must not stop the
                // pulse while the next call is still queued/running.
                // A stale session publishes nothing at all.
                if (generation == voicePunctuationGeneration) {
                    if (pendingGeminiRevisions > 1) {
                        setVoicePunctuationState("working")
                    } else {
                        voicePunctuationProvider = result.provider
                        if (result.candidate != null) {
                            setVoicePunctuationState("done", resetAfterMs = 1200)
                        } else if (result.status.isNotEmpty()) {
                            // Error: amber "!" while the status
                            // line below shows (5s), then idle.
                            setVoicePunctuationState("error", resetAfterMs = 5000)
                        } else {
                            setVoicePunctuationState("idle")
                        }
                        if (result.status.isNotEmpty()) {
                            voicePunctuationStatus = result.status
                            launch {
                                delay(5000)
                                if (voicePunctuationStatus == result.status) {
                                    voicePunctuationStatus = ""
                                }
                            }
                        } else {
                            // Success must not leave the previous
                            // utterance's fallback status line up.
                            voicePunctuationStatus = ""
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Fallback punctuation already stands.
                if (generation == voicePunctuationGeneration) {
                    if (pendingGeminiRevisions > 1) {
                        setVoicePunctuationState("working")
                    } else {
                        setVoicePunctuationState("error", resetAfterMs = 5000)
                    }
                }
            } finally {
                pendingGeminiRevisions--
            }
            // Applying the revision is outside the network try: an
            // editor failure here must not flip a successful result
            // to the error icon.
            try {
                // Same session + same editor + not sensitive, or the
                // revision is dropped (fallback text stands).
                if (generation == voicePunctuationGeneration &&
                    revisionSession == inputSessionId &&
                    revisionEditorKey ==
                        editorKeyOf(currentEditorInfoState ?: currentInputEditorInfo) &&
                    !isSensitiveOrNumberEditor()
                ) {
                    if (candidate != null) {
                        applyCandidate(candidate)
                    } else {
                        onFallback?.invoke()
                    }
                }
            } catch (_: Throwable) {
                // Editor gone; fallback text already stands.
            }
        }
    }

    private fun readTextBeforeCursorForVoice(length: Int): String? {
        if (length <= 0) return ""
        val ic = currentInputConnection ?: return null
        return try {
            ic.getTextBeforeCursor(length, 0)?.toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun applyVoiceEdit(edit: VoiceTextEdit) {
        if (edit.isNoOp) return
        if (isSensitiveOrNumberEditor()) return
        if (voiceEditorKey != null &&
            voiceEditorKey != editorKeyOf(currentEditorInfoState ?: currentInputEditorInfo)
        ) return
        captureEdit { applyVoiceEditInternal(edit) }
    }

    private fun applyVoiceEditInternal(edit: VoiceTextEdit) {
        val ic = currentInputConnection ?: return
        isApplyingVoiceEdit = true
        try {
            ic.beginBatchEdit()
            try {
                ic.finishComposingText()
                if (edit.deleteBeforeCursor > 0) {
                    ic.deleteSurroundingText(edit.deleteBeforeCursor, 0)
                }
                if (edit.textToInsert.isNotEmpty()) {
                    ic.commitText(edit.textToInsert, 1)
                }
            } finally {
                ic.endBatchEdit()
            }
        } finally {
            isApplyingVoiceEdit = false
        }
    }

    private fun editorKeyOf(info: EditorInfo?): String? =
        info?.let { "${it.packageName}|${it.fieldId}|${it.inputType}" }

    /** Password / incognito / number-PIN editor: no translator
     *  composing, voice, or async revision may land here. */
    private fun isSensitiveOrNumberEditor(
        info: EditorInfo? = currentEditorInfoState ?: currentInputEditorInfo
    ): Boolean =
        InputModeResolver.isPasswordField(info) ||
            InputModeResolver.isIncognitoMode(info) ||
            PredefinedLayouts.isNumberLayout(activeLayout.id) ||
            (info != null &&
                (info.inputType and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_NUMBER) ||
            (info != null &&
                (info.inputType and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_PHONE) ||
            (info != null &&
                (info.inputType and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_DATETIME)

    /**
     * A recognizer result belongs only to the editor/session voice
     * started in. On mismatch (field switched mid-dictation, incl.
     * into number/PIN/password) stop the session and drop the
     * result: applying it deleted/inserted the tracked segment in
     * the new field (duplicate text).
     */
    private fun voiceResultBelongsToCurrentEditor(): Boolean {
        val startedKey = voiceEditorKey ?: return !isSensitiveOrNumberEditor()
        val nowKey = editorKeyOf(currentEditorInfoState ?: currentInputEditorInfo)
        if (startedKey == nowKey && !isSensitiveOrNumberEditor()) return true
        stopVoiceTypingSession(flushRevision = false)
        return false
    }

    private fun cancelDelayedRecomposeJobs() {
        cursorMoveRecomposeJob?.cancel()
        cursorMoveRecomposeJob = null
        deleteRecomposeJob?.cancel()
        deleteRecomposeJob = null
        suppressRecomposeUntilMs = 0L
    }

    private fun resetSpaceTiming() {
        lastSpaceTapTime = 0L
        lastAutoSpacePunctuationTime = 0L
    }

    /**
     * Everything a layout change must tear down, shared by
     * switchToLayout and the preferences-driven primary change:
     * pending gesture decode, live voice (old language), composing
     * word, layout-bound suggestions, delayed recompose jobs (they
     * recomposed the old layout's word in the new layout), space
     * timing (double-space/auto-space counted across the switch),
     * shift and BornoEasy kar state.
     */
    private fun applyLayoutSwitchProtections() {
        gestureCommitJob?.cancel()
        if (::voiceInputManager.isInitialized && voiceInputManager.isListening) {
            voicePunctuationGeneration++
            stopVoiceTypingSession()
        }
        finishComposing()
        clearLayoutBoundSuggestionState()
        cancelDelayedRecomposeJobs()
        resetSpaceTiming()
        returnNumberLayout = null
        isBornoEasyKarMode = false
        bornoEasyTypedCluster = ""
        shiftState = ShiftState.UNSHIFTED
        manualShiftOneShot = false
        lastShiftTapTime = 0L
        shiftBeforeSymbols = null
    }

    /**
     * Start dictation in an explicit language. The EN/BN chip
     * passes the NEW language directly: reading the layout here
     * after a switch raced composition state and recognition
     * restarted in the old language (BN chip kept listening EN).
     */
    private fun startVoiceTypingIn(language: String) {
        // Password/incognito/number-PIN: dictation would
        // send audio to the recognizer and commit into a
        // sensitive field.
        val editorInfo = currentEditorInfoState ?: currentInputEditorInfo
        if (InputModeResolver.isPasswordField(editorInfo) ||
            InputModeResolver.isIncognitoMode(editorInfo) ||
            isSensitiveOrNumberEditor()
        ) return
        voiceEditorKey =
        editorKeyOf(currentEditorInfoState ?: currentInputEditorInfo)
        voiceSessionInputId = inputSessionId
        if (!translatorOpen) finishComposing()
        lastGestureCommittedWord = ""
        isGestureAlternativeActive = false
        voiceSessionTracker.reset()
        geminiPendingSegments = 0
        geminiPendingWords = 0
        geminiCheckpointSegment = 0
        voicePunctuationGeneration++
        voicePunctuationProvider =
        if (isCloudVoicePunctuationMode()) {
            geminiVoicePunctuator.expectedProvider(
                voiceProviderChoice()
            )
        } else "ondevice"
        voicePunctuationStatus = ""
        setVoicePunctuationState("idle")
        // Yellow mode only: load the Bangla
        // punctuation model in the background while
        // the user speaks; if it is not ready by the
        // final result, the pause rule alone
        // punctuates that utterance. Google/Pause
        // modes never load the model.
        if (preferencesState.voicePunctuationMode ==
        KiebordPreferences.VOICE_PUNCTUATION_YELLOW ||
        isCloudVoicePunctuationMode()
        ) {
        banglaPunctuationModel.preload()
        englishPunctuationModel.preload()
        }
        voiceInputManager.start(language)
        }

    private fun stopVoiceTypingSession(flushRevision: Boolean = true) {
        if (::voiceInputManager.isInitialized) {
            // stop() also cancels a pending mic-permission start, which
            // isListening alone would miss (keyboard hidden, not yet listening).
            voiceInputManager.stop()
        }
        // Keyboard hiding is mic off: flush the batched session
        // revision. An EDITOR SWITCH must not flush: the revision
        // would apply to the new field. Invalidate the generation
        // so any in-flight Gemini call drops its result, and reset
        // tracking so no segment is replayed into the next field.
        if (flushRevision) {
            flushGeminiSessionRevision(micOff = true)
            if (pendingGeminiRevisions == 0) voiceSessionTracker.reset()
        } else {
            voicePunctuationGeneration++
            geminiPendingSegments = 0
            geminiPendingWords = 0
            geminiCheckpointSegment = 0
            voiceSessionTracker.reset()
            translatorVoiceTracker.reset()
        }
        voiceEditorKey = null
        voiceSessionInputId = -1
    }

    // ---- Autofill: classic dropdown (Borno style) ----
    //
    // User direction 2026-12-11 ("Bornote evabe ase", "Chip e to
    // hoitese na", "Koro"): inline toolbar chips kept failing on
    // device (cut-off chip, tap closing the target app, a stale
    // Rail Sheba chip stuck in the Muse chat field), while Borno
    // shows the system autofill DROPDOWN anchored under the field
    // (credential + "Get from Proton Pass" rows). So inline
    // suggestions are OFF: method.xml declares
    // supportsInlineSuggestions="false" and this request returns
    // null, which makes Android use the classic dropdown UI that
    // the autofill service renders itself. The chip strip code
    // stays dormant (items always empty) so this is reversible;
    // the response handler below still drops anything unexpected
    // and returns false, which also falls back to the dropdown.
    // The keyboard never sees the password either way.

    override fun onCreateInlineSuggestionsRequest(
        uiExtras: Bundle
    ): InlineSuggestionsRequest? {
        // No inline chips: clear any leftovers from an older build's
        // session and let the system show the dropdown instead.
        clearInlineAutofill()
        return null
    }

    override fun onInlineSuggestionsResponse(
        response: InlineSuggestionsResponse
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        // Stale-response guard (critical, user device 2026-12-11):
        // accept only while armed for the CURRENT editor. Switching
        // app/field or hiding the keyboard disarms (clearInline-
        // Autofill), so a late response for the previous field can
        // never publish its credential chip into the next app.
        val currentKey =
            inlineAutofillEditorKey(currentInputEditorInfo ?: currentEditorInfoState)
        if (inlineAutofillArmedEditor == null ||
            inlineAutofillArmedEditor != currentKey
        ) {
            com.codepotro.borno.data.DebugLog.log(
                this, "inline autofill stale response dropped"
            )
            return false
        }
        // Inflate first, publish only chips that really inflated:
        // publishing un-inflated items left a blank toolbar centre
        // on device (2026-12-11) and suppressed the dropdown too.
        // Clear the previous response's chips NOW: they stayed live
        // and tappable for the whole inflation window (up to the
        // timeout) after a new response arrived, so a tap could
        // fill with the stale credential.
        if (inlineAutofillItems.isNotEmpty()) inlineAutofillItems = emptyList()
        val generation = ++inlineAutofillGeneration
        return try {
            InlineAutofill.inflateItems(this, response) { items ->
                if (generation == inlineAutofillGeneration) {
                    com.codepotro.borno.data.DebugLog.log(
                        this, "inline autofill chips inflated=" + items.size
                    )
                    inlineAutofillItems = items
                }
            }
            true
        } catch (_: Throwable) {
            // Never let an autofill response take the IME down;
            // returning false lets the system use the classic
            // dropdown instead. Bump the generation so a late
            // inflation from this response cannot publish chips
            // alongside that dropdown.
            clearInlineAutofill()
            false
        }
    }

    private fun clearInlineAutofill() {
        inlineAutofillGeneration++
        inlineAutofillArmedEditor = null
        if (inlineAutofillItems.isNotEmpty()) {
            // Tap-fill diagnosis (user 2026-12-11: app closes on
            // autofill tap, but the log had no crash stack): record
            // when live chips are cleared so the next log shows
            // whether the strip was torn down around the tap.
            com.codepotro.borno.data.DebugLog.log(
                this, "inline autofill chips cleared=" + inlineAutofillItems.size
            )
            inlineAutofillItems = emptyList()
        }
    }

    override fun onWindowHidden() {
        // Chips are NOT cleared here: hide/show in the same field
        // must keep them (the system may not re-send the response).
        // The stale-chip protection is the armed-editor guard: the
        // next onStartInputView for a different editor clears them
        // before drawing, and a late response for the old field is
        // dropped. That pair was missing when a Rail Sheba chip
        // stayed in the Muse chat field (user device 2026-12-11).
        clipboardManager.onInputViewHidden()
        stopVoiceTypingSession()
        resetSwipeDeleteState()
        finishComposing()
        super.onWindowHidden()
        navBarInsetBottomPx = 0
        lifecycleOwner.onStop()
    }

    override fun onFinishInput() {
        // Autofill chips belong to the field being left; never carry
        // a credential chip into the next app/field.
        clearInlineAutofill()
        // Undo history belongs to the editor being left. Clearing
        // only on editor-key change kept it across two same-type
        // fields with fieldId -1 (WebView forms), where undo could
        // delete matching text in the wrong field. Hide/show in
        // one field goes through onFinishInputView, not here.
        editHistory.clear()
        historyBaseline = null
        historyEditorKey = null
        clearUndoPill()
        publishHistory()
        // Translator composing belongs to the left editor too.
        translatorComposingActive = false
        lastTranslatorComposingText = ""
        cancelDelayedRecomposeJobs()
        resetSpaceTiming()
        // Leaving a password/incognito field: capture gate must not
        // stay armed, or the next normal copy is hash-marked
        // suppressed and permanently blocked from history.
        if (::clipboardManager.isInitialized) clipboardManager.captureSuppressed = false
        stopVoiceTypingSession(flushRevision = false)
        resetSwipeDeleteState()
        rawNextWordPredictions = emptyList()
        nextWordManualShiftActive = false
        finishComposing()
        symbolModeAutoReturn.reset()
        sessionInitializedInOnStartInput = false
        hardwareForceExpandSoftKeyboard = false
        hardwareKeyProcessorInstance?.reset()
        super.onFinishInput()
    }

    // Clipboard capture follows the CURRENT editor: password/incognito
    // fields suppress every capture path (listener, panel, TextEdit).
    private fun updateClipboardCaptureGate(info: EditorInfo?) {
        clipboardManager.captureSuppressed =
            InputModeResolver.isPasswordField(info) || InputModeResolver.isIncognitoMode(info)
    }


    // ---- Undo/redo history (Gboard-style, multi-step) ----

    private fun historyEnabled(): Boolean {
        val info = currentEditorInfoState ?: currentInputEditorInfo
        return !InputModeResolver.isPasswordField(info) &&
            !InputModeResolver.isIncognitoMode(info) &&
            !InputModeResolver.isDirectCommit(info)
    }

    private fun isComposingActiveForHistory(): Boolean =
        composingBuffer.isNotEmpty() || transliterationManager.isComposing ||
            translatorComposingActive

    private fun historySnapshot(): String? {
        val ic = currentInputConnection ?: return null
        return try {
            val before = ic.getTextBeforeCursor(1200, 0)?.toString() ?: ""
            val selected = ic.getSelectedText(0)?.toString() ?: ""
            val after = ic.getTextAfterCursor(300, 0)?.toString() ?: ""
            before + selected + after
        } catch (_: Throwable) {
            null
        }
    }

    private fun publishHistory(showPill: Boolean = false, pillAction: String? = null) {
        historyCanUndo = editHistory.canUndo
        historyCanRedo = editHistory.canRedo
        if (showPill) {
            // One temporary pill only, for 1 second: Undo after an
            // edit, Redo after Undo, Undo after Redo.
            val action = pillAction ?: when {
                historyCanUndo -> "UNDO"
                historyCanRedo -> "REDO"
                else -> null
            }
            undoPillAction = action
            undoPillUntilMs = if (action != null) SystemClock.uptimeMillis() + 3000L else 0L
        }
    }

    private fun clearUndoPill() {
        undoPillAction = null
        undoPillUntilMs = 0L
    }

    private fun freezeHistoryBaseline() {
        if (historyEnabled() && historyBaseline == null) {
            historyBaseline = historySnapshot()
        }
    }

    /**
     * Runs one edit and records it in the undo history by diffing the
     * editor snapshot around it. While a composing region is active the
     * baseline stays frozen at the pre-word state, so the finished word
     * (space/candidate/gesture commit) records as one op.
     */
    private fun <T> captureEdit(showPill: Boolean = false, block: () -> T): T {
        if (!historyEnabled() || applyingHistory || historyCaptureDepth > 0) return block()
        historyCaptureDepth++
        try {
            return captureEditInternal(showPill, block)
        } finally {
            historyCaptureDepth--
        }
    }

    private fun <T> captureEditInternal(showPill: Boolean, block: () -> T): T {
        val before = historySnapshot() ?: return block()
        val result = block()
        if (isComposingActiveForHistory()) {
            // Typing dismisses the temporary Undo/Redo pill at once.
            if (!showPill) clearUndoPill()
            if (historyBaseline == null) historyBaseline = before
            return result
        }
        val base = historyBaseline ?: before
        historyBaseline = null
        val after = historySnapshot() ?: return result
        val op = EditHistory.diff(base, after) ?: run {
            // Long-press delete records each step during the hold, so
            // at release there is no new diff — still show the pill,
            // but only when an undo actually exists and no REDO pill
            // is up: a no-op gesture (delete at text start, paste
            // with empty clipboard) must not resurrect a stale UNDO
            // pill or clobber the REDO pill after an undo.
            // Recency gate (same 4s burst window as recording): the
            // hold's last recorded step is fresh at release, an old
            // typing edit is not.
            if (showPill && editHistory.canUndo && undoPillAction != "REDO" &&
                SystemClock.uptimeMillis() - lastHistoryRecordMs <= 4000L)
                publishHistory(showPill = true, pillAction = "UNDO")
            else if (!showPill) clearUndoPill()
            return result
        }
        val now = SystemClock.uptimeMillis()
        if (now - lastHistoryRecordMs > 4000L) editHistory.breakBurst()
        if (editHistory.record(op)) {
            lastHistoryRecordMs = now
            // Batch delete/paste/cut always; also a word-sized delete
            // or a longer insert from any path, so the pill is not
            // limited to swipe/fast-delete only.
            if (showPill || op.deleted.length >= 3 || op.inserted.length >= 12)
                publishHistory(showPill = true, pillAction = "UNDO")
            else {
                // A fresh edit (typing etc.) dismisses the pill.
                clearUndoPill()
                publishHistory()
            }
        } else {
            // Record rejected (huge replace/paste): redo stack was
            // cleared inside record(), but canRedo/pill state was
            // never republished, so a stale Redo pill stayed up
            // and tapping it ran the editor's own redo.
            clearUndoPill()
            publishHistory()
        }
        return result
    }


    private fun performHistoryUndo(): Boolean {
        val ic = currentInputConnection ?: return false
        if (!historyEnabled()) return false
        if (isComposingActiveForHistory()) captureEdit { finishComposing() }
        applyingHistory = true
        try {
            while (true) {
                val op = editHistory.peekUndo() ?: run {
                    publishHistory()
                    return false
                }
                // Full context: inserted text alone matching is not
                // enough (same word elsewhere / raw edit since) —
                // the text before it must match the recorded context.
                val ok = EditHistory.contextValidForUndo(
                    op,
                    currentInputConnection?.getTextBeforeCursor(
                        op.contextBefore.length + op.inserted.length + 1, 0
                    )?.toString()
                ) && currentInputConnection?.getSelectedText(0).isNullOrEmpty()
                if (!ok) {
                    // Cursor moved away from this edit; drop the stale
                    // op instead of deleting/inserting at the wrong place.
                    editHistory.discardTopUndo()
                    continue
                }
                ic.beginBatchEdit()
                try {
                    if (op.inserted.isNotEmpty()) {
                        ic.deleteSurroundingText(op.inserted.length, 0)
                    }
                    if (op.deleted.isNotEmpty()) {
                        ic.commitText(op.deleted, 1)
                    }
                } finally {
                    ic.endBatchEdit()
                }
                editHistory.commitUndo()
                historyBaseline = null
                publishHistory(showPill = true, pillAction = "REDO")
                updateSuggestions()
                return true
            }
        } finally {
            applyingHistory = false
        }
    }

    private fun performHistoryRedo(): Boolean {
        val ic = currentInputConnection ?: return false
        if (!historyEnabled()) return false
        if (isComposingActiveForHistory()) captureEdit { finishComposing() }
        applyingHistory = true
        try {
            while (true) {
                val op = editHistory.peekRedo() ?: run {
                    publishHistory()
                    return false
                }
                val ok = EditHistory.contextValidForRedo(
                    op,
                    currentInputConnection?.getTextBeforeCursor(
                        op.contextBefore.length + op.deleted.length + 1, 0
                    )?.toString()
                ) && currentInputConnection?.getSelectedText(0).isNullOrEmpty()
                if (!ok) {
                    editHistory.discardTopRedo()
                    continue
                }
                ic.beginBatchEdit()
                try {
                    if (op.deleted.isNotEmpty()) {
                        ic.deleteSurroundingText(op.deleted.length, 0)
                    }
                    if (op.inserted.isNotEmpty()) {
                        ic.commitText(op.inserted, 1)
                    }
                } finally {
                    ic.endBatchEdit()
                }
                editHistory.commitRedo()
                historyBaseline = null
                publishHistory(showPill = true, pillAction = "UNDO")
                updateSuggestions()
                return true
            }
        } finally {
            applyingHistory = false
        }
    }

    private fun initializeInputSession(info: EditorInfo?, restarting: Boolean) {
        // Editor switch while dictating (incl. into number/PIN):
        // stop + reset BEFORE the new session is set up, or the
        // recognizer kept inserting the old field's segment into
        // the new field. Same-editor restart keeps dictation.
        val newEditorKey = editorKeyOf(info)
        if (::voiceInputManager.isInitialized && voiceInputManager.isListening &&
            (voiceEditorKey != null && voiceEditorKey != newEditorKey ||
                isSensitiveOrNumberEditor(info))
        ) {
            stopVoiceTypingSession(flushRevision = false)
        }
        currentEditorInfoState = info
        updateClipboardCaptureGate(info)
        // Undo history belongs to one editor field (Gboard keeps it
        // across keyboard hide/show in the same field, drops it when
        // leaving the app/field). Password/incognito never record.
        val editorKey = info?.let {
            "${it.packageName}|${it.fieldId}|${it.inputType}"
        }
        // restarting=true can be a field switch inside one WebView
        // (same package, fieldId -1, same inputType -> same key, and
        // no onFinishInput), so history must not survive it either:
        // undo could delete/insert matching text in the wrong field.
        if (restarting || editorKey != historyEditorKey ||
            InputModeResolver.isPasswordField(info) ||
            InputModeResolver.isIncognitoMode(info)
        ) {
            editHistory.clear()
            historyBaseline = null
            clearUndoPill()
            publishHistory()
        }
        historyEditorKey = editorKey
        // A pending gesture decode belongs to the previous field.
        gestureCommitJob?.cancel()
        val isPass = InputModeResolver.isPasswordField(info)
        if (PredefinedLayouts.isBornoEasy(activeLayout.id) && !isPass) {
            val before = currentInputConnection?.getTextBeforeCursor(10, 0)?.toString() ?: ""
            updateBornoEasyStateFromText(before)
        }
        isSymbolsMode = false
        returnNumberLayout = null
        symbolModeAutoReturn.reset()
        if (!restarting) {
            shiftState = ShiftState.UNSHIFTED
            lastShiftTapTime = 0L
        }
        val availableMeta = layoutRepo.getAvailableLayouts().map { it.id }.toSet()
        val enabledIds = preferencesState.enabledLayoutIds.toList().filter { id ->
            id in availableMeta || id == KiebordPreferences.LAYOUT_AR_ARABIC
        }.ifEmpty { listOf(KiebordPreferences.LAYOUT_EN_QWERTY) }
        val cachedLayoutId = try {
            getSharedPreferences("kiebord_runtime", Context.MODE_PRIVATE)
                .getString("last_active_layout_id", null)
        } catch (_: Exception) { null }
        val resolvedLayoutId = when {
            cachedLayoutId != null && cachedLayoutId in enabledIds -> cachedLayoutId
            primaryAlphaLayout.id in enabledIds -> primaryAlphaLayout.id
            preferencesState.primaryLayoutId in enabledIds -> preferencesState.primaryLayoutId
            else -> enabledIds.first()
        }
        if (resolvedLayoutId != primaryAlphaLayout.id) {
            primaryAlphaLayout = layoutRepo.getLayout(resolvedLayoutId)
        }
        ensureLayoutProcessorInitialized(primaryAlphaLayout)
        val inputType = info?.inputType ?: 0
        val inputClass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        val numberLayout = PredefinedLayouts.resolveNumberLayout(inputClass, variation)
        activeLayout = when {
            numberLayout != null -> numberLayout
            isPass && !isEnglishLayout(primaryAlphaLayout) -> {
                val enLayout = layoutRepo.getLayout(KiebordPreferences.LAYOUT_EN_QWERTY)
                ensureLayoutProcessorInitialized(enLayout)
                enLayout
            }
            else -> primaryAlphaLayout
        }
        if (!isPass) {
            updateAutoCapitalizationState(currentInputConnection, info)
        } else {
            shiftState = ShiftState.UNSHIFTED
        }
        getTransliterationManager().reset()
        clearComposingState()
        isSpacebarTrackpadActive = false
        isDeleteLongPressActive = false
        cursorMoveRecomposeJob?.cancel()
        cursorMoveRecomposeJob = null
        deleteRecomposeJob?.cancel()
        deleteRecomposeJob = null
        lastDeleteTapTimeMs = 0L
        suppressRecomposeUntilMs = 0L
        lastKnownSelStart = info?.initialSelStart ?: -1
        lastKnownSelEnd = info?.initialSelEnd ?: -1
        lastGestureCommittedWord = ""
        isGestureAlternativeActive = false
        // Next-word predictions belong to the previous field: clearing
        // only the visible list let Shift resurrect them over a password
        // field (and a tap inserted one into the password).
        rawNextWordPredictions = emptyList()
        nextWordManualShiftActive = false
        activeSuggestions = emptyList()
        resetSwipeDeleteState()
        lastSpaceTapTime = 0L
        lastAutoSpacePunctuationTime = 0L
        selectionAnchor = null
        selectionCursor = null
        hardwareKeyProcessorInstance?.reset()
        if (!isPass) {
            val recomposed = if (lastKnownSelStart >= 0 && lastKnownSelStart == lastKnownSelEnd) {
                recomposeWordAtCursor(currentInputConnection, lastKnownSelStart, lastKnownSelEnd)
            } else {
                recomposeWordAtCursor()
            }
            updateSuggestions(knownNotInWord = !recomposed && lastKnownSelStart >= 0 && lastKnownSelStart == lastKnownSelEnd)
        } else {
            activeSuggestions = emptyList()
        }
    }

    /**
     * Tap on the recent-screenshot pill: insert the image into the editor when
     * it accepts image content (WhatsApp/Messenger/Muse etc.), otherwise copy
     * the image URI to the system clipboard so the user can long-press paste.
     * Local-only — the screenshot never leaves the device from here.
     */
    private fun insertRecentScreenshot() {
        val screenshot = recentScreenshotManager.pendingScreenshot ?: return
        insertScreenshot(screenshot)
    }

    fun insertScreenshot(screenshot: com.codepotro.borno.feature.ime.screenshot.RecentScreenshot) {
        val ic = currentInputConnection
        val info = currentEditorInfoState ?: currentInputEditorInfo
        finishComposing()
        var inserted = false
        if (ic != null && info != null) {
            val mimeTypes = EditorInfoCompat.getContentMimeTypes(info)
            val acceptsImage = mimeTypes.any { type ->
                type == "*/*" || type == "image/*" || type == screenshot.mimeType ||
                    (type.endsWith("/*") && screenshot.mimeType.startsWith(type.removeSuffix("*")))
            }
            if (acceptsImage) {
                inserted = try {
                    val contentInfo = InputContentInfoCompat(
                        screenshot.uri,
                        android.content.ClipDescription(
                            "Screenshot", arrayOf(screenshot.mimeType)
                        ),
                        null
                    )
                    InputConnectionCompat.commitContent(
                        ic, info, contentInfo,
                        InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,
                        null
                    )
                } catch (_: Exception) {
                    false
                }
            }
        }
        if (!inserted) {
            try {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(
                    ClipData.newUri(contentResolver, "Screenshot", screenshot.uri)
                )
                Toast.makeText(
                    this,
                    "Screenshot copied — long-press and tap Paste",
                    Toast.LENGTH_SHORT
                ).show()
            } catch (_: Exception) {
                Toast.makeText(this, "Could not insert screenshot", Toast.LENGTH_SHORT).show()
                return
            }
        }
        if (recentScreenshotManager.pendingScreenshot?.mediaId == screenshot.mediaId) {
            recentScreenshotManager.consume()
        }
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        // Drop any chips from the previous editor before the system
        // sends fresh inline suggestions for this field - including
        // on restart: a WebView/in-app-browser form is ONE View, so
        // moving username -> password arrives as restarting=true,
        // and the username credential chip stayed visible/tappable
        // in the password field (and an in-flight inflation for the
        // old field could still publish into the new one, since the
        // generation was never bumped). Bug hunt 2026-12-11.
        clearInlineAutofill()
        currentEditorInfoState = attribute
        sessionInitializedInOnStartInput = false
        if (::hardwareKeyboardDetector.isInitialized) {
            isHardwareKeyboardConnected = hardwareKeyboardDetector.refresh()
        }
        if (isHardwareKeyboardConnected && preferencesState.hardwareKeyboardEnabled) {
            initializeInputSession(attribute, restarting)
            sessionInitializedInOnStartInput = true
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        // Belt and braces against a stale chip surviving an app
        // switch: if this view session is for a different editor
        // than the chips were armed for, drop them before the
        // keyboard draws. Same editor (hide/show in one field)
        // keeps its chips.
        if (inlineAutofillArmedEditor != null &&
            inlineAutofillArmedEditor != inlineAutofillEditorKey(info)
        ) {
            clearInlineAutofill()
        }
        enforceOpaqueNoDimWindow()
        if (!::voiceInputManager.isInitialized || !voiceInputManager.isListening) {
            voiceSessionTracker.reset()
        }
        if (KiebordPreferences.isAdaptiveTheme(preferencesState.theme) || preferencesState.theme == "liquid_auto") {
            val isDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            colorScheme = com.codepotro.borno.theme.ThemeRepository.getInstance(this).getColorScheme(preferencesState.theme, this, isDark = isDark, tintAmount = preferencesState.themeTintAmount, keyRoundnessDp = preferencesState.keyRoundnessDp)
        }
        syncNavigationBarAppearance()
        updateClipboardCaptureGate(info)
        val isPass = InputModeResolver.isPasswordField(info) || InputModeResolver.isIncognitoMode(info)
        if (isPass) {
            // restartInput into a password/incognito field while
            // dictating (or with a pending mic-permission start) must
            // not keep listening/committing into the sensitive field,
            // and no pending Gemini revision may flush into it.
            stopVoiceTypingSession(flushRevision = false)
        }
        if (!isPass) {
            clipboardManager.syncFromSystemClipboard(this)
            // Catch a screenshot taken in the last hour so it can be sent in one tap.
            recentScreenshotManager.refresh(preferencesState.showRecentScreenshot, preferencesState.screenshotPillDurationSec)
            // Preload clipboard screenshots before the panel opens:
            // loading only on open inserted the screenshot row
            // ~400ms later and reflowed the whole grid (dhakka).
            recentScreenshotManager.refreshClipboard(
                preferencesState.showRecentScreenshot,
                preferencesState.clipboardScreenshotCount
            )
            recentScreenshotManager.startObserving(preferencesState.showRecentScreenshot, preferencesState.screenshotPillDurationSec, preferencesState.clipboardScreenshotCount)
        } else {
            clipboardManager.purgeExpiredClips()
            recentScreenshotManager.clear()
        }
        window?.window?.decorView?.let { decorView ->
            lifecycleOwner.attachToView(decorView)
        }
        lifecycleOwner.onStart()
        inputSessionId++
        if (!sessionInitializedInOnStartInput) {
            initializeInputSession(info, restarting)
        }
        sessionInitializedInOnStartInput = false
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        // Tap-to-place cursor elsewhere: space timing from the old
        // position must not turn the next space into a period or
        // swallow it as auto-space. Our own typing moves the
        // selection forward in small steps with a composing span.
        if (candidatesStart < 0 && candidatesEnd < 0 &&
            composingBuffer.isEmpty() &&
            (newSelStart < oldSelStart || newSelStart - oldSelStart > 2 ||
                newSelStart != newSelEnd)
        ) {
            resetSpaceTiming()
            editHistory.breakBurst()
        }
        lastKnownSelStart = newSelStart
        lastKnownSelEnd = newSelEnd
        // A collapsed selection that is not our own anchor==cursor point
        // means the user tapped elsewhere / the app cleared the field:
        // the stored text-edit anchor/cursor are stale and the next
        // Left/Right would resurrect the old range (or index past a
        // shortened text). Our own setSelection calls report the exact
        // {anchor, cursor} range, so they survive this.
        if (newSelStart == newSelEnd && selectionAnchor != null &&
            !(selectionAnchor == newSelStart && selectionCursor == newSelStart)
        ) {
            selectionAnchor = null
            selectionCursor = null
        }
        // Translator owns the composing region; recompose/cleanup here
        // would split it and duplicate the output (Bangla->Bangla bug).
        if (translatorComposingActive || translatorOpen) return
        if ((::voiceInputManager.isInitialized && voiceInputManager.isListening) || isApplyingVoiceEdit) {
            return
        }
        if (SystemClock.uptimeMillis() < hardwareRawPassthroughUntilMs) {
            // Raw hardware typing: no recompose, no suggestions.
            if (activeSuggestions.isNotEmpty()) activeSuggestions = emptyList()
            return
        }
        if (PredefinedLayouts.isBornoEasy(activeLayout.id) && composingBuffer.isEmpty()) {
            val before = currentInputConnection?.getTextBeforeCursor(10, 0)?.toString() ?: ""
            updateBornoEasyStateFromText(before)
        }
        val translitMgr = getTransliterationManager()
        val ic = currentInputConnection
        val info = currentEditorInfoState ?: currentInputEditorInfo
        val isPassOrPin = InputModeResolver.isPasswordField(info) ||
                InputModeResolver.isDirectCommit(info) ||
                PredefinedLayouts.isNumberLayout(activeLayout.id)

        if (isDeleteLongPressActive || isSwipeDeleting) {
            if (candidatesStart >= 0 && candidatesEnd > candidatesStart) {
                ic?.finishComposingText()
            }
            return
        }
        if (isSpacebarTrackpadActive || SystemClock.uptimeMillis() < suppressRecomposeUntilMs) {
            if (composingBuffer.isEmpty() && !translitMgr.isComposing && candidatesStart >= 0 && candidatesEnd > candidatesStart) {
                ic?.finishComposingText()
            }
            return
        }

        val isStaleSelectionCollapse = oldSelStart != oldSelEnd &&
                newSelStart == newSelEnd &&
                candidatesStart < 0 &&
                candidatesEnd < 0

        if (translitMgr.isComposing) {
            if (isStaleSelectionCollapse) {
                return
            }
            // For active phonetic/m17n transliteration, moving away from candidatesEnd commits it.
            val cursorMovedAway = candidatesStart < 0 ||
                    candidatesEnd < 0 ||
                    newSelStart != candidatesEnd ||
                    newSelEnd != candidatesEnd ||
                    newSelStart < candidatesStart ||
                    newSelEnd > candidatesEnd

            if (cursorMovedAway) {
                val wordToLearn = translitMgr.currentTransliteration.trim()
                if (canLearnFromCurrentEditor() && wordToLearn.length >= UserDictionaryRepository.MIN_LEARN_LENGTH) {
                    val prevWord = getPrecedingWord(excludeComposing = true).takeIf { it.isNotBlank() }
                    userDictionaryRepo.recordWord(wordToLearn, prevWord)
                }

                translitMgr.reset()
                clearComposingState()
                lastGestureCommittedWord = ""
                isGestureAlternativeActive = false

                ic?.finishComposingText()
                if (!isPassOrPin) {
                    val collapsed = newSelStart == newSelEnd
                    val recomposed = if (collapsed) recomposeWordAtCursor(ic, newSelStart, newSelEnd) else false
                    if (shiftState != ShiftState.CAPS_LOCK) {
                        updateAutoCapitalizationState()
                    }
                    updateSuggestions(knownNotInWord = collapsed && !recomposed)
                } else {
                    activeSuggestions = emptyList()
                }
                return
            }
            return
        }

        if (composingBuffer.isNotEmpty()) {
            if (isStaleSelectionCollapse) {
                return
            }
            val cursorInsideComposing = newSelStart == newSelEnd &&
                    candidatesStart >= 0 &&
                    candidatesEnd > candidatesStart &&
                    newSelStart in candidatesStart..candidatesEnd

            if (cursorInsideComposing) {
                pendingComposingStart = -1
                pendingComposingEnd = -1
                pendingComposingSel = -1
                composingStartOffset = candidatesStart
                val spanLen = candidatesEnd - candidatesStart
                if (spanLen == composingBuffer.length) {
                    val newOffset = (newSelStart - candidatesStart).coerceIn(0, composingBuffer.length)
                    val offsetChanged = newOffset != composingCursorOffset
                    composingCursorOffset = newOffset
                    if (offsetChanged && !isPassOrPin && activeSuggestions.isEmpty()) {
                        updateSuggestions()
                    }
                    return
                }
                // Composing span length changed externally; re-sync with editor text.
                clearComposingState()
                if (!isPassOrPin) {
                    val recomposed = recomposeWordAtCursor(ic, newSelStart, newSelEnd)
                    updateSuggestions(knownNotInWord = !recomposed)
                }
                return
            }

            // Guard against in-flight onUpdateSelection(-1, -1) callbacks or editors that
            // don't echo candidatesStart back after setComposingRegion.
            if (newSelStart == newSelEnd && candidatesStart < 0 && candidatesEnd < 0) {
                if (pendingComposingStart >= 0 && newSelStart == pendingComposingSel) {
                    return
                }
                val composingEndOffset = composingStartOffset + composingBuffer.length
                if (composingStartOffset >= 0 && newSelStart in composingStartOffset..composingEndOffset) {
                    composingCursorOffset = (newSelStart - composingStartOffset).coerceIn(0, composingBuffer.length)
                    if (pendingComposingStart < 0) {
                        val ok = try {
                            ic?.setComposingRegion(composingStartOffset, composingEndOffset) ?: false
                        } catch (_: Exception) {
                            false
                        }
                        if (ok) {
                            pendingComposingStart = composingStartOffset
                            pendingComposingEnd = composingEndOffset
                            pendingComposingSel = newSelStart
                        }
                    }
                    if (!isPassOrPin && activeSuggestions.isEmpty()) {
                        updateSuggestions()
                    }
                    return
                }
            }

            // Cursor moved outside the active composing region, selection became non-empty,
            // or the host editor invalidated the composing span.
            val wordToLearn = BengaliBstiEngine.cleanPending(composingBuffer.toString()).trim()
            if (composingBuffer.toString() != recomposedWordSnapshot &&
                canLearnFromCurrentEditor() && wordToLearn.length >= UserDictionaryRepository.MIN_LEARN_LENGTH) {
                val prevWord = getPrecedingWord(excludeComposing = true).takeIf { it.isNotBlank() }
                userDictionaryRepo.recordWord(wordToLearn, prevWord)
            }

            clearComposingState()
            lastGestureCommittedWord = ""
            isGestureAlternativeActive = false

            val collapsed = newSelStart == newSelEnd
            var recomposed = false
            ic?.beginBatchEdit()
            try {
                if (candidatesStart >= 0 && candidatesEnd > candidatesStart) {
                    ic?.finishComposingText()
                }
                if (!isPassOrPin && collapsed) {
                    recomposed = recomposeWordAtCursor(ic, newSelStart, newSelEnd)
                }
            } finally {
                ic?.endBatchEdit()
            }
            if (!isPassOrPin) {
                if (shiftState != ShiftState.CAPS_LOCK) {
                    updateAutoCapitalizationState()
                }
                updateSuggestions(knownNotInWord = collapsed && !recomposed)
            } else {
                activeSuggestions = emptyList()
            }
            return
        }

        if (isGestureAlternativeActive && lastGestureCommittedWord.isNotEmpty()) {
            val textBefore = ic?.getTextBeforeCursor(lastGestureCommittedWord.length + 1, 0)?.toString() ?: ""
            if (textBefore.endsWith(lastGestureCommittedWord)) {
                return
            } else {
                isGestureAlternativeActive = false
                lastGestureCommittedWord = ""
            }
        }
        if (!isPassOrPin) {
            val collapsed = newSelStart == newSelEnd
            val recomposed = if (collapsed) recomposeWordAtCursor(ic, newSelStart, newSelEnd) else false
            if (shiftState != ShiftState.CAPS_LOCK) {
                updateAutoCapitalizationState()
            }
            updateSuggestions(knownNotInWord = collapsed && !recomposed)
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        clipboardManager.onInputViewHidden()
        clearInlineAutofill()
        gestureCommitJob?.cancel()
        recentScreenshotManager.stopObserving()
        translatorComposingActive = false
        translatorOpen = false
        translatorVoiceSink = null
        isSpacebarTrackpadActive = false
        isDeleteLongPressActive = false
        cursorMoveRecomposeJob?.cancel()
        cursorMoveRecomposeJob = null
        deleteRecomposeJob?.cancel()
        deleteRecomposeJob = null
        lastDeleteTapTimeMs = 0L
        suppressRecomposeUntilMs = 0L
        finishComposing()
        symbolModeAutoReturn.reset()
        lastKnownSelStart = -1
        lastKnownSelEnd = -1
        super.onFinishInputView(finishingInput)
        if (::voiceInputManager.isInitialized) {
            voiceInputManager.stop()
        }
        // stop() -> onSpeechDismissed flushes the Gemini revision
        // and keeps tracking while one is pending; resetting here
        // unconditionally killed that revision on keyboard hide
        // (mic-tap-off worked, hide did not; bug hunt 2026-12-12).
        if (pendingGeminiRevisions == 0) voiceSessionTracker.reset()
        lastGestureCommittedWord = ""
        isGestureAlternativeActive = false
        lastSpaceTapTime = 0L
        lastAutoSpacePunctuationTime = 0L
        selectionAnchor = null
        selectionCursor = null
        activeSuggestions = emptyList()
        rawNextWordPredictions = emptyList()
        nextWordManualShiftActive = false
        resetSwipeDeleteState()
        if (finishingInput) {
            if (::clipboardManager.isInitialized) clipboardManager.captureSuppressed = false
            lifecycleOwner.onStop()
        }
    }

    override fun onDestroy() {
        // Bump the autofill generation so an inflation still in
        // flight cannot publish into the destroyed service.
        clearInlineAutofill()
        super.onDestroy()
        if (::hardwareKeyboardDetector.isInitialized) {
            hardwareKeyboardDetector.stop()
        }
        hardwareKeyProcessorInstance?.reset()
        hardwareKeyProcessorInstance = null
        if (::voiceInputManager.isInitialized) {
            voiceInputManager.destroy()
        }
        try {
            (getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                ?.removePrimaryClipChangedListener(clipboardListener)
        } catch (_: Exception) {}
        if (::recentScreenshotManager.isInitialized) {
            recentScreenshotManager.clear()
        }
        serviceScope.cancel()
        lifecycleOwner.onDestroy()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        userDictionaryRepo.trimMemory(level)
    }

    override fun onLowMemory() {
        super.onLowMemory()
        userDictionaryRepo.trimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
    }

    private fun switchLayoutRelative(forward: Boolean) {
        val available = layoutRepo.getAvailableLayouts().map { it.id }.toSet()
        val enabledList = preferencesState.enabledLayoutIds.toList().filter { id ->
            id in available || id == KiebordPreferences.LAYOUT_AR_ARABIC
        }.ifEmpty { listOf(KiebordPreferences.LAYOUT_EN_QWERTY) }
        if (enabledList.size <= 1) return
        val currentIndex = enabledList.indexOf(primaryAlphaLayout.id).let { if (it >= 0) it else 0 }
        val nextIndex = if (forward) {
            (currentIndex + 1) % enabledList.size
        } else {
            (currentIndex - 1 + enabledList.size) % enabledList.size
        }
        switchToLayout(enabledList[nextIndex])
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        // System back from the number pad returns to the previous alpha
        // layout instead of hiding the keyboard (0.3.20).
        if (keyCode == KeyEvent.KEYCODE_BACK &&
            shouldReturnToAlphaOnBack(
                isNumberPadActive = activeLayout.id == PredefinedLayouts.NumberPadExtended.id,
                backContextActive = isInputViewShown
            )
        ) {
            finishComposing()
            clearLayoutBoundSuggestionState()
            cancelDelayedRecomposeJobs()
            resetSpaceTiming()
            isSymbolsMode = false
            symbolModeAutoReturn.reset()
            activeLayout = alphaLayoutForCurrentEditor()
            restoreShiftAfterSymbols()
            return true
        }
        if (isInputViewShown && preferencesState.volumeKeyGesturesEnabled) {
            when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    when (preferencesState.volumeKeyGestureAction) {
                        KiebordPreferences.VOLUME_ACTION_MOVE_CURSOR -> {
                            handleTextAction(TextAction.MOVE_LEFT, isSelecting = false)
                            return true
                        }
                        KiebordPreferences.VOLUME_ACTION_SWITCH_LAYOUT -> {
                            if (event?.repeatCount == 0) {
                                switchLayoutRelative(forward = false)
                            }
                            return true
                        }
                    }
                }
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    when (preferencesState.volumeKeyGestureAction) {
                        KiebordPreferences.VOLUME_ACTION_MOVE_CURSOR -> {
                            handleTextAction(TextAction.MOVE_RIGHT, isSelecting = false)
                            return true
                        }
                        KiebordPreferences.VOLUME_ACTION_SWITCH_LAYOUT -> {
                            if (event?.repeatCount == 0) {
                                switchLayoutRelative(forward = true)
                            }
                            return true
                        }
                    }
                }
            }
        }
        if (event != null && event.deviceId != KeyCharacterMap.VIRTUAL_KEYBOARD) {
            if (getOrCreateHardwareKeyProcessor().onKeyDown(keyCode, event)) {
                return true
            }
            val rawPassthrough = !preferencesState.hardwareKeyboardEnabled ||
                (!preferencesState.hardwareEnglishCompose &&
                    activeLayout.language == "en")
            val isModifierOnly = keyCode == KeyEvent.KEYCODE_SHIFT_LEFT ||
                keyCode == KeyEvent.KEYCODE_SHIFT_RIGHT ||
                keyCode == KeyEvent.KEYCODE_CTRL_LEFT ||
                keyCode == KeyEvent.KEYCODE_CTRL_RIGHT ||
                keyCode == KeyEvent.KEYCODE_ALT_LEFT ||
                keyCode == KeyEvent.KEYCODE_ALT_RIGHT ||
                keyCode == KeyEvent.KEYCODE_META_LEFT ||
                keyCode == KeyEvent.KEYCODE_META_RIGHT ||
                keyCode == KeyEvent.KEYCODE_CAPS_LOCK
            if (rawPassthrough && !isModifierOnly) {
                hardwareRawPassthroughUntilMs = SystemClock.uptimeMillis() + 300L
                hardwareCandidateIndex = -1
                if (activeSuggestions.isNotEmpty()) activeSuggestions = emptyList()
                // Raw edit bypasses captureEdit: tracked undo ops no
                // longer describe the editor, drop them.
                if (editHistory.canUndo || editHistory.canRedo) {
                    editHistory.clear()
                    historyBaseline = null
                    clearUndoPill()
                    publishHistory()
                }
                resetSpaceTiming()
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (isInputViewShown && preferencesState.volumeKeyGesturesEnabled) {
            if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                return true
            }
        }
        val hwProcessor = hardwareKeyProcessorInstance
        if (hwProcessor != null && event != null && event.deviceId != KeyCharacterMap.VIRTUAL_KEYBOARD) {
            if (hwProcessor.onKeyUp(keyCode, event)) {
                return true
            }
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun saveShiftBeforeSymbols() {
        if (shiftBeforeSymbols == null) {
            shiftBeforeSymbols = shiftState
            manualShiftBeforeSymbols = manualShiftOneShot
        }
    }

    private fun restoreShiftAfterSymbols() {
        val saved = shiftBeforeSymbols ?: return
        shiftBeforeSymbols = null
        // Caps/one-shot meant for the next LETTER survives a symbols
        // round-trip; auto-cap may still raise one-shot after.
        shiftState = saved
        manualShiftOneShot = manualShiftBeforeSymbols && saved == ShiftState.ONE_SHOT
        // Auto-cap only raises from unshifted; it must not clear a
        // restored manual one-shot/caps.
        if (saved == ShiftState.UNSHIFTED) updateAutoCapitalizationState()
    }

    private fun exitSymbolsModeToPrimaryLayout() {
        if (!isSymbolsMode) return
        isSymbolsMode = false
        symbolModeAutoReturn.onExitSymbolsMode()
        cancelDelayedRecomposeJobs()
        resetSpaceTiming()
        val targetNumberLayout = returnNumberLayout
        returnNumberLayout = null
        if (targetNumberLayout != null) {
            activeLayout = targetNumberLayout
            shiftState = ShiftState.UNSHIFTED
            activeSuggestions = emptyList()
            return
        }
        activeLayout = alphaLayoutForCurrentEditor()
        restoreShiftAfterSymbols()
        val editorInfo = currentEditorInfoState ?: currentInputEditorInfo
        if (InputModeResolver.isPasswordField(editorInfo)) {
            activeSuggestions = emptyList()
        } else {
            updateSuggestions()
        }
    }

    /**
     * Suggestion/glide-alternative state belongs to the layout that
     * produced it. Left alive across a layout switch, the old
     * layout's candidates stayed tappable and committed cross-script
     * words into the new layout, and updateSuggestions() early-returned
     * on the stale gesture-alternative flag (audit 2026-12-11).
     */
    private fun clearLayoutBoundSuggestionState() {
        activeSuggestions = emptyList()
        rawNextWordPredictions = emptyList()
        nextWordManualShiftActive = false
        lastGestureCommittedWord = ""
        isGestureAlternativeActive = false
    }

    fun switchToLayout(layoutId: String) {
        // Spacebar-swipe/volume switch bypasses the tap path that
        // stops voice etc.: full shared teardown (gesture, voice,
        // composing, suggestions, delayed recompose, space timing).
        applyLayoutSwitchProtections()
        primaryAlphaLayout = layoutRepo.getLayout(layoutId)
        ensureLayoutProcessorInitialized(primaryAlphaLayout)
        activeLayout = if (!isSymbolsMode) {
            primaryAlphaLayout
        } else {
            PredefinedLayouts.resolveSymbolsLayout(primaryAlphaLayout)
        }
        updateAutoCapitalizationState()
        try {
            getSharedPreferences("kiebord_runtime", Context.MODE_PRIVATE)
                .edit()
                .putString("last_active_layout_id", layoutId)
                .apply()
        } catch (_: Exception) {}
        serviceScope.launch {
            preferencesRepo.updatePrimaryLayoutId(layoutId)
        }
        serviceScope.launch(Dispatchers.IO) {
            ensureLanguagePackActive(primaryAlphaLayout)
        }
        updateSuggestions()
    }

    private fun getMainActivityClass(): Class<*> {
        return runCatching {
            Class.forName("${packageName}.MainActivity")
        }.getOrNull() ?: Class.forName("com.codepotro.borno.kiebord.MainActivity")
    }

    fun openLanguagesSettings() {
        try {
            val intent = Intent(this, getMainActivityClass()).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("navigate_to", "layouts")
            }
            startActivity(intent)
        } catch (_: Exception) {}
    }

    fun openThemeSettings() {
        try {
            val intent = Intent(this, getMainActivityClass()).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("navigate_to", "themes")
            }
            startActivity(intent)
        } catch (_: Exception) {}
    }

    fun openClipboardSettings() {
        try {
            val intent = Intent(this, getMainActivityClass()).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("navigate_to", "clipboard")
            }
            startActivity(intent)
        } catch (_: Exception) {}
    }

    private fun resolvePersonalDictLanguage(): String = when {
        isBanglaLayout(activeLayout) -> com.codepotro.borno.data.dictionary.PersonalDictionaryEntry.LANG_BN
        isEnglishLayout(activeLayout) -> com.codepotro.borno.data.dictionary.PersonalDictionaryEntry.LANG_EN
        else -> com.codepotro.borno.data.dictionary.PersonalDictionaryEntry.LANG_ALL
    }

    fun openPersonalDictionaryForMapping(word: String) {
        val cleanWord = word.trim()
        if (cleanWord.isEmpty()) return
        try {
            val intent = Intent(this, getMainActivityClass()).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("navigate_to", "personal_dictionary")
                putExtra("prefill_phrase", cleanWord)
                putExtra("prefill_language", resolvePersonalDictLanguage())
                putExtra("focus_shortcut", true)
            }
            startActivity(intent)
        } catch (_: Exception) {}
    }

    fun openInputMethodPicker() {
        try {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showInputMethodPicker()
        } catch (_: Exception) {}
    }

    private fun clearComposingState() {
        recomposedWordSnapshot = null
        composingBuffer.clear()
        composingCursorOffset = 0
        composingStartOffset = -1
        pendingComposingStart = -1
        pendingComposingEnd = -1
        pendingComposingSel = -1
    }

    private fun isComposingAllowedForCurrentEditor(): Boolean {
        if (isSymbolsMode || PredefinedLayouts.isNumberLayout(activeLayout.id)) return false
        val info = currentEditorInfoState ?: currentInputEditorInfo
        if (InputModeResolver.isPasswordField(info) || InputModeResolver.isDirectCommit(info)) return false
        return true
    }

    private fun isRecomposableWordChar(c: Char): Boolean {
        return when {
            activeLayout.id == "bn_probhat" || activeLayout.processor == "bn_fixed" -> isBengaliChar(c.toString())
            activeLayout.id == "bn_easy" -> isBengaliChar(c.toString()) || c == '\u200C' || c == '\u200D'
            isTransliterationLayout() && isBanglaLayout(activeLayout) ->
                isBengaliChar(c.toString()) || c == '\u200C' || c == '\u200D'
            else -> isComposingLetter(c.toString(), activeLayout)
        }
    }

    private fun recomposeWordAtCursor(
        ic: InputConnection? = currentInputConnection,
        selStart: Int? = null,
        selEnd: Int? = null
    ): Boolean {
        if ((::voiceInputManager.isInitialized && voiceInputManager.isListening) || isApplyingVoiceEdit) return false
        if (translatorComposingActive || translatorOpen) return false
        if (isDeleteLongPressActive || isSwipeDeleting || isSpacebarTrackpadActive || SystemClock.uptimeMillis() < suppressRecomposeUntilMs) return false
        if (ic == null || !isComposingAllowedForCurrentEditor()) return false
        if (selStart != null && selEnd != null && selStart != selEnd) return false
        if (selStart == null || selEnd == null) {
            if (!ic.getSelectedText(0).isNullOrEmpty()) return false
        }
        if (isTransliterationLayout() && getTransliterationManager().isComposing) return false

        // Fetch text around cursor AND absolute cursor offset atomically so setComposingRegion
        // can never be misaligned with a stale selStart/lastKnownSelStart (which would underline
        // spaces/wrong characters and corrupt the sentence on edit/delete).
        var textBefore: String? = null
        var textAfter: String? = null
        var cursorPos = -1

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val surrounding = try { ic.getSurroundingText(64, 64, 0) } catch (_: Exception) { null }
            if (surrounding != null) {
                val sStart = surrounding.selectionStart
                val sEnd = surrounding.selectionEnd
                val sText = surrounding.text
                if (sStart != sEnd) return false
                if (sStart >= 0 && sStart <= sText.length && surrounding.offset >= 0) {
                    textBefore = sText.subSequence(0, sStart).toString()
                    textAfter = sText.subSequence(sStart, sText.length).toString()
                    cursorPos = surrounding.offset + sStart
                }
            }
        }

        if (textBefore == null || textAfter == null || cursorPos < 0) {
            val ext = try { ic.getExtractedText(ExtractedTextRequest(), 0) } catch (_: Exception) { null }
            val extText = ext?.text
            if (ext != null && extText != null) {
                if (ext.selectionStart != ext.selectionEnd) return false
                val relCursor = ext.selectionStart
                if (relCursor >= 0 && relCursor <= extText.length && ext.startOffset >= 0) {
                    textBefore = extText.subSequence((relCursor - 64).coerceAtLeast(0), relCursor).toString()
                    textAfter = extText.subSequence(relCursor, (relCursor + 64).coerceAtMost(extText.length)).toString()
                    cursorPos = ext.startOffset + relCursor
                }
            }
        }

        // Never guess a composing region when the editor cannot report an atomic cursor position.
        if (textBefore == null || textAfter == null || cursorPos < 0) return false

        val around = ComposingWordUtils.extractWordAroundCursor(textBefore, textAfter, ::isRecomposableWordChar)
            ?: return false
        if (around.charsBeforeCursor <= 0) return false
        if (cursorPos < around.charsBeforeCursor) return false

        val wordStart = cursorPos - around.charsBeforeCursor
        val wordEnd = cursorPos + around.charsAfterCursor
        lastKnownSelStart = cursorPos
        lastKnownSelEnd = cursorPos

        if (composingBuffer.toString() == around.word && composingStartOffset == wordStart) {
            composingCursorOffset = around.charsBeforeCursor
            return true
        }

        val ok = try {
            ic.setComposingRegion(wordStart, wordEnd)
        } catch (_: Exception) {
            false
        }
        if (ok) {
            composingBuffer.clear()
            composingBuffer.append(around.word)
            recomposedWordSnapshot = around.word
            composingCursorOffset = around.charsBeforeCursor
            composingStartOffset = wordStart
            pendingComposingStart = wordStart
            pendingComposingEnd = wordEnd
            pendingComposingSel = cursorPos
            return true
        }
        return false
    }

    private fun syncComposingTextToEditor(ic: InputConnection, newText: String, newCursorOffset: Int) {
        if (newText.isEmpty()) {
            ic.setComposingText("", 1)
            ic.finishComposingText()
            clearComposingState()
            return
        }
        composingBuffer.clear()
        composingBuffer.append(newText)
        composingCursorOffset = newCursorOffset.coerceIn(0, newText.length)
        if (composingCursorOffset == newText.length || composingStartOffset < 0) {
            ic.setComposingText(newText, 1)
        } else {
            val targetCursor = composingStartOffset + composingCursorOffset
            ic.beginBatchEdit()
            ic.setComposingText(newText, 1)
            ic.setSelection(targetCursor, targetCursor)
            ic.endBatchEdit()
        }
    }

    private fun finishComposing() {
        val ic = currentInputConnection
        val translitMgr = getTransliterationManager()
        var wasComposing = false
        if (translitMgr.isComposing) {
            val word = translitMgr.currentTransliteration.trim()
            if (canLearnFromCurrentEditor() && word.length >= UserDictionaryRepository.MIN_LEARN_LENGTH) {
                val prevWord = getPrecedingWord(excludeComposing = true).takeIf { it.isNotBlank() }
                userDictionaryRepo.recordWord(word, prevWord)
            }
            translitMgr.reset()
            wasComposing = true
        }
        if (composingBuffer.isNotEmpty()) {
            val word = composingBuffer.toString().trim()
            val clean = BengaliBstiEngine.cleanPending(word)
            if (composingBuffer.toString() != recomposedWordSnapshot &&
                canLearnFromCurrentEditor() && clean.length >= UserDictionaryRepository.MIN_LEARN_LENGTH) {
                val prevWord = getPrecedingWord(excludeComposing = true).takeIf { it.isNotBlank() }
                userDictionaryRepo.recordWord(clean, prevWord)
            }
            if (clean != word) {
                ic?.setComposingText(clean, 1)
            }
            clearComposingState()
            wasComposing = true
        }
        if (wasComposing) {
            ic?.finishComposingText()
        }
    }

    private val audioManager: android.media.AudioManager? by lazy(LazyThreadSafetyMode.NONE) {
        getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
    }

    private val vibratorService: Vibrator? by lazy(LazyThreadSafetyMode.NONE) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private val clickVibrationEffect: VibrationEffect? by lazy(LazyThreadSafetyMode.NONE) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
        } else null
    }

    private var cachedOneShotStrength: Int = -1
    private var cachedOneShotEffect: VibrationEffect? = null

    private fun performKeyFeedback(key: KeyDef? = null) {
        if (preferencesState.soundOnKeypress) {
            try {
                val soundEffect = when (key?.type) {
                    KeyType.DELETE -> android.media.AudioManager.FX_KEYPRESS_DELETE
                    KeyType.SPACE -> android.media.AudioManager.FX_KEYPRESS_SPACEBAR
                    KeyType.ACTION -> android.media.AudioManager.FX_KEYPRESS_RETURN
                    else -> android.media.AudioManager.FX_KEYPRESS_STANDARD
                }
                val volume = (preferencesState.soundVolume / 100f).coerceIn(0.01f, 1.0f)
                audioManager?.playSoundEffect(soundEffect, volume)
            } catch (_: Exception) {}
        }
        if (!preferencesState.vibrateOnKeypress) return
        try {
            if (preferencesState.vibrationType == KiebordPreferences.VIBRATION_TYPE_HAPTIC) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    clickVibrationEffect?.let { vibratorService?.vibrate(it) }
                } else {
                    window?.window?.decorView?.performHapticFeedback(
                        HapticFeedbackConstants.KEYBOARD_TAP,
                        HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
                    )
                }
            } else {
                // Vibration mode: duration and amplitude scaled by vibrationStrength
                val strength = preferencesState.vibrationStrength
                val durationMs = (10L + (strength * 30L / 100L)).coerceIn(5L, 60L)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val effect = if (cachedOneShotStrength == strength && cachedOneShotEffect != null) {
                        cachedOneShotEffect!!
                    } else {
                        val amplitude = (strength * 255 / 100).coerceIn(1, 255)
                        VibrationEffect.createOneShot(durationMs, amplitude).also {
                            cachedOneShotStrength = strength
                            cachedOneShotEffect = it
                        }
                    }
                    vibratorService?.vibrate(effect)
                } else {
                    @Suppress("DEPRECATION")
                    vibratorService?.vibrate(durationMs)
                }
            }
        } catch (_: Exception) {
            try {
                window?.window?.decorView?.performHapticFeedback(
                    HapticFeedbackConstants.KEYBOARD_TAP,
                    HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
                )
            } catch (_: Exception) {}
        }
    }

    private fun handleKeyTap(key: KeyDef) {
        if (key.type == KeyType.CHARACTER || key.type == KeyType.DELETE ||
            key.type == KeyType.SPACE || key.type == KeyType.ACTION
        ) {
            captureEdit { handleKeyTapInternal(key) }
        } else {
            handleKeyTapInternal(key)
        }
    }

    private fun handleKeyTapInternal(key: KeyDef) {
        isSpacebarTrackpadActive = false
        isDeleteLongPressActive = false
        cursorMoveRecomposeJob?.cancel()
        cursorMoveRecomposeJob = null
        deleteRecomposeJob?.cancel()
        deleteRecomposeJob = null
        suppressRecomposeUntilMs = 0L
        if (::voiceInputManager.isInitialized && voiceInputManager.isListening) {
            voiceInputManager.stop()
        }
        val ic = currentInputConnection ?: return

        if (key.type != KeyType.DELETE) {
            lastGestureCommittedWord = ""
            isGestureAlternativeActive = false
            lastDeleteTapTimeMs = 0L
        }
        if (key.type != KeyType.SPACE) {
            lastSpaceTapTime = 0L
            lastAutoSpacePunctuationTime = 0L
        }
        if (key.type != KeyType.SHIFT) {
            lastShiftTapTime = 0L
        }

        when (key.type) {
            KeyType.CHARACTER -> {
                        val effectiveShift = when {
                    !activeLayout.hasShiftKey() || isDedicatedNumberKey(key) -> ShiftState.UNSHIFTED
                    else -> shiftState
                }
                val initialShiftState = shiftState
                val text = key.textToCommit(effectiveShift)
                // Stale Bangla-layout key (e.g. Jatiyo ৃ) reaching the
                // service while English is active: drop it, commit
                // nothing (recurrence 2026-12-11 via proximity rows).
                if (isStaleCrossScriptKey(activeLayout.id, text)) return
                symbolModeAutoReturn.onCharacterTyped(isSymbolsMode && activeLayout.isSymbolsLayout(), text)

                val editorInfo = currentEditorInfoState ?: currentInputEditorInfo
                val isPass = InputModeResolver.isPasswordField(editorInfo)
                val isDirect = isPass || PredefinedLayouts.isNumberLayout(activeLayout.id) ||
                        InputModeResolver.isDirectCommit(editorInfo)

                if (isDirect) {
                    composingBuffer.clear()
                    try {
                        if (editorInfo?.inputType == InputType.TYPE_NULL) {
                            for (c in text) sendKeyChar(c)
                        } else {
                            ic.beginBatchEdit()
                            ic.commitText(text, 1)
                            ic.endBatchEdit()
                        }
                    } catch (_: Exception) {
                        try {
                            for (c in text) sendKeyChar(c)
                        } catch (_: Exception) {}
                    }
                    if (initialShiftState == ShiftState.ONE_SHOT && shiftState == ShiftState.ONE_SHOT) {
                        if (!rearmCapCharactersShift() &&
                            (!shouldAutoCapitalize() || !isSentenceTerminator(text))) {
                            shiftState = ShiftState.UNSHIFTED
                            manualShiftOneShot = false
                        }
                    }
                    activeSuggestions = emptyList()
                    return
                }

                when {
                    isTransliterationLayout() -> {
                        if (isTransliterableChar(text) || isBengaliOrModifier(text) || isExtraCompositionChar(text)) {
                            val translitMgr = getTransliterationManager()
                            ic.beginBatchEdit()
                            try {
                                if (!translitMgr.isComposing && composingBuffer.isNotEmpty()) {
                                    ic.finishComposingText()
                                    clearComposingState()
                                }
                                if (!translitMgr.isComposing && shouldRemoveSpaceBeforePunctuation(text)) {
                                    val textBefore = ic.getTextBeforeCursor(1, 0)
                                    if (textBefore != null && textBefore.endsWith(" ")) {
                                        ic.deleteSurroundingText(1, 0)
                                    }
                                }
                                translitMgr.handleCharacter(text)
                            } finally {
                                ic.endBatchEdit()
                            }
                        } else {
                            val translitMgr = getTransliterationManager()
                            val word = translitMgr.currentTransliteration.trim().trimEnd { isPunctuationChar(it) }
                            if (canLearnFromCurrentEditor() && preferencesState.learnedWordsEnabled && !activeLayout.noLearnedWords && !primaryAlphaLayout.noLearnedWords &&
                                translitMgr.isComposing && word.length >= UserDictionaryRepository.MIN_LEARN_LENGTH
                            ) {
                                val prevWord = getPrecedingWord(excludeComposing = true)
                                userDictionaryRepo.recordWord(word, prevWord)
                            }
                            finishComposing()
                            commitCharacterWithPunctuationHandling(ic, text)
                        }
                    }
                    // English and other alphabetic / extension layouts
                    !isBanglaLayout() && !PredefinedLayouts.isNumberLayout(activeLayout.id) && !activeLayout.isSymbolsLayout() -> {
                        if (InputModeResolver.isDirectCommit(editorInfo)) {
                            finishComposing()
                            commitCharacterWithPunctuationHandling(ic, text)
                        } else if (isComposingLetter(text, activeLayout)) {
                            if (composingBuffer.isEmpty() || composingCursorOffset == composingBuffer.length) {
                                composingBuffer.append(text)
                                composingCursorOffset = composingBuffer.length
                                ic.setComposingText(composingBuffer.toString(), 1)
                            } else {
                                val (updated, newOffset) = ComposingWordUtils.insertAtCursor(
                                    composingBuffer.toString(),
                                    composingCursorOffset,
                                    text
                                )
                                syncComposingTextToEditor(ic, updated, newOffset)
                            }
                        } else {
                            val word = composingBuffer.toString().trim()
                            if (canLearnFromCurrentEditor() && preferencesState.learnedWordsEnabled && word.length >= UserDictionaryRepository.MIN_LEARN_LENGTH) {
                                val prevWord = getPrecedingWord(excludeComposing = true)
                                userDictionaryRepo.recordWord(word, prevWord)
                            }
                            finishComposing()
                            commitCharacterWithPunctuationHandling(ic, text)
                        }
                    }
                    // Bengali Probhat layout
                    activeLayout.id == "bn_probhat" && !preferencesState.traditionalModeFor(activeLayout.id) -> {
                        if (isBengaliChar(text)) {
                            if (composingBuffer.isEmpty() || composingCursorOffset == composingBuffer.length) {
                                composingBuffer.append(text)
                                composingCursorOffset = composingBuffer.length
                                ic.setComposingText(composingBuffer.toString(), 1)
                            } else {
                                val (updated, newOffset) = ComposingWordUtils.insertAtCursor(
                                    composingBuffer.toString(),
                                    composingCursorOffset,
                                    text
                                )
                                syncComposingTextToEditor(ic, updated, newOffset)
                            }
                        } else {
                            val word = composingBuffer.toString().trim()
                            if (canLearnFromCurrentEditor() && preferencesState.learnedWordsEnabled && word.length >= UserDictionaryRepository.MIN_LEARN_LENGTH) {
                                val prevWord = getPrecedingWord(excludeComposing = true)
                                userDictionaryRepo.recordWord(word, prevWord)
                            }
                            finishComposing()
                            commitCharacterWithPunctuationHandling(ic, text)
                        }
                    }
                    // Bengali Borno Easy layout
                    activeLayout.id == "bn_easy" -> {
                        if (isBornoEasyKarMode && key.commitText == "") {
                            // Key 0 in Kar mode tapped -> inherent vowel confirmed, no kar added
                            isBornoEasyKarMode = false
                            bornoEasyTypedCluster = ""
                        } else if (isBengaliChar(text) || text == "\u200C" || text == "\u200D") {
                            if (composingBuffer.isEmpty() || composingCursorOffset == composingBuffer.length) {
                                composingBuffer.append(text)
                                composingCursorOffset = composingBuffer.length
                                ic.setComposingText(composingBuffer.toString(), 1)
                                updateBornoEasyStateFromText(composingBuffer.toString())
                            } else {
                                val (updated, newOffset) = ComposingWordUtils.insertAtCursor(
                                    composingBuffer.toString(),
                                    composingCursorOffset,
                                    text
                                )
                                syncComposingTextToEditor(ic, updated, newOffset)
                                updateBornoEasyStateFromText(updated.substring(0, newOffset))
                            }
                        } else {
                            val word = composingBuffer.toString().trim()
                            if (canLearnFromCurrentEditor() && preferencesState.learnedWordsEnabled && word.length >= UserDictionaryRepository.MIN_LEARN_LENGTH) {
                                val prevWord = getPrecedingWord(excludeComposing = true)
                                userDictionaryRepo.recordWord(word, prevWord)
                            }
                            finishComposing()
                            commitCharacterWithPunctuationHandling(ic, text)
                            isBornoEasyKarMode = false
                            bornoEasyTypedCluster = ""
                        }
                    }
                    // Bengali National (BSTI) layout
                    activeLayout.processor == "bn_fixed" -> {
                        if (isBengaliChar(text)) {
                            if (composingBuffer.isEmpty() || composingCursorOffset == composingBuffer.length) {
                                composingBuffer.append(text)
                                val isTraditional = preferencesState.traditionalModeFor(activeLayout.id)
                                val transformed = if (text == "র্") { // explicit reph macro: both modes
                                    BengaliBstiEngine.applyRephReordering(composingBuffer.toString())
                                } else {
                                    var res = composingBuffer.toString()
                                    var idx = 0
                                    val isMacro = text.length > 1
                                    while (idx < text.length) {
                                        val cp = text.codePointAt(idx)
                                        res = BengaliBstiEngine.applyBstiRules(res, cp, isTraditional, isMacro)
                                        idx += Character.charCount(cp)
                                    }
                                    res
                                }
                                composingBuffer.clear()
                                composingBuffer.append(transformed)
                                composingCursorOffset = composingBuffer.length
                                ic.setComposingText(composingBuffer.toString(), 1)
                            } else {
                                val (updated, newOffset) = ComposingWordUtils.insertAtCursor(
                                    composingBuffer.toString(),
                                    composingCursorOffset,
                                    text
                                )
                                syncComposingTextToEditor(ic, updated, newOffset)
                            }
                        } else {
                            val cleanWord = BengaliBstiEngine.cleanPending(composingBuffer.toString().trim())
                            if (canLearnFromCurrentEditor() && preferencesState.learnedWordsEnabled && cleanWord.length >= UserDictionaryRepository.MIN_LEARN_LENGTH) {
                                val prevWord = getPrecedingWord(excludeComposing = true)
                                userDictionaryRepo.recordWord(cleanWord, prevWord)
                            }
                            finishComposing()
                            commitCharacterWithPunctuationHandling(ic, text)
                        }
                    }
                    // Other layouts (Symbols, etc.)
                    else -> {
                        val word = composingBuffer.toString().trim()
                        if (canLearnFromCurrentEditor() && preferencesState.learnedWordsEnabled && word.length >= UserDictionaryRepository.MIN_LEARN_LENGTH) {
                            val prevWord = getPrecedingWord(excludeComposing = true)
                            userDictionaryRepo.recordWord(word, prevWord)
                        }
                        finishComposing()
                        commitCharacterWithPunctuationHandling(ic, text)
                    }
                }

                // If in one-shot shift mode, revert to unshifted after one character (unless a sentence terminator just set ONE_SHOT)
                if (initialShiftState == ShiftState.ONE_SHOT && shiftState == ShiftState.ONE_SHOT) {
                    if (!rearmCapCharactersShift() &&
                        (!shouldAutoCapitalize() || !isSentenceTerminator(text))) {
                        shiftState = ShiftState.UNSHIFTED
                        manualShiftOneShot = false
                    }
                }

                updateSuggestions()
            }
            KeyType.SHIFT -> {
                val now = SystemClock.uptimeMillis()
                val isDoubleTap = (now - lastShiftTapTime) <= 350L
                shiftState = when {
                    shiftState == ShiftState.CAPS_LOCK -> {
                        lastShiftTapTime = 0L
                        ShiftState.UNSHIFTED
                    }
                    shiftState == ShiftState.ONE_SHOT && isDoubleTap -> {
                        lastShiftTapTime = 0L
                        ShiftState.CAPS_LOCK
                    }
                    shiftState == ShiftState.ONE_SHOT -> {
                        lastShiftTapTime = now
                        ShiftState.UNSHIFTED
                    }
                    else -> {
                        lastShiftTapTime = now
                        ShiftState.ONE_SHOT
                    }
                }
                manualShiftOneShot = shiftState == ShiftState.ONE_SHOT
                if (activeLayout.hasShiftKey() &&
                    !isTransliterationLayout() &&
                    composingBuffer.isEmpty() &&
                    !getTransliterationManager().isComposing &&
                    rawNextWordPredictions.isNotEmpty()
                ) {
                    nextWordManualShiftActive = true
                    refreshNextWordSuggestionCasing()
                }
            }
            KeyType.DELETE -> {
                if (shiftState == ShiftState.ONE_SHOT) {
                    shiftState = ShiftState.UNSHIFTED
                }
                val editorInfo = currentEditorInfoState ?: currentInputEditorInfo
                val isPass = InputModeResolver.isPasswordField(editorInfo)
                val isDirect = isPass || InputModeResolver.isDirectCommit(editorInfo) || PredefinedLayouts.isNumberLayout(activeLayout.id)

                val selectedText = ic.getSelectedText(0)
                if (!selectedText.isNullOrEmpty()) {
                    symbolModeAutoReturn.onBulkDelete()
                    val translitMgr = getTransliterationManager()
                    if (translitMgr.isComposing) {
                        translitMgr.reset()
                    }
                    if (composingBuffer.isNotEmpty()) {
                        clearComposingState()
                    }
                    suppressRecomposeUntilMs = SystemClock.uptimeMillis() + 250L
                    ic.finishComposingText()
                    ic.commitText("", 1)
                    activeSuggestions = emptyList()
                    return
                }

                // Direct-commit editors (TYPE_NULL/terminal/non-text)
                // must receive DEL itself; the transliteration buffer
                // must not eat it.
                if (!isDirect && isTransliterationLayout() && getTransliterationManager().handleDelete()) {
                    updateSuggestions()
                    return
                }

                if (isDirect) {
                    composingBuffer.clear()
                    try {
                        DirectDeleteHelper.deleteBeforeCursor(
                            ic = ic,
                            editorInfo = editorInfo,
                            isPasswordField = isPass,
                            isNumberLayout = PredefinedLayouts.isNumberLayout(activeLayout.id),
                            isDirectCommit = true
                        )
                    } catch (_: Exception) {
                        try {
                            sendNavKeyEvent(ic, KeyEvent.KEYCODE_DEL, isSelecting = false)
                        } catch (_: Exception) {}
                    }
                    activeSuggestions = emptyList()
                    symbolModeAutoReturn.onDelete(isSymbolsMode && activeLayout.isSymbolsLayout())
                    return
                }

                if (lastGestureCommittedWord.isNotEmpty() &&
                    deleteGestureWordIfStillBeforeCursor(ic)) {
                    updateSuggestions()
                    return
                }
                if (isTransliterationLayout() && getTransliterationManager().handleDelete()) {
                    updateSuggestions()
                    return
                }
                // If composing in English, Bengali Probhat or National
                if (composingBuffer.isNotEmpty()) {
                    val deletion = ComposingWordUtils.deleteBeforeCursor(
                        composingBuffer.toString(),
                        composingCursorOffset
                    )
                    if (deletion != null) {
                        lastDeleteTapTimeMs = SystemClock.uptimeMillis()
                        val (updated, newOffset) = deletion
                        syncComposingTextToEditor(ic, updated, newOffset)
                        if (PredefinedLayouts.isBornoEasy(activeLayout.id)) {
                            updateBornoEasyStateFromText(
                                if (composingBuffer.isNotEmpty()) {
                                    composingBuffer.substring(0, composingCursorOffset.coerceIn(0, composingBuffer.length))
                                } else ""
                            )
                        }
                        updateSuggestions()
                        return
                    }
                    // Cursor is at offset 0 of the composing word: finish composing and delete before word.
                    finishComposing()
                }

                val nowMs = SystemClock.uptimeMillis()
                val isRapidDeleteTap = (nowMs - lastDeleteTapTimeMs) < 180L
                lastDeleteTapTimeMs = nowMs

                val textBefore = ic.getTextBeforeCursor(16, 0)
                val deleteLen = if (!textBefore.isNullOrEmpty()) EmojiSearchCatalog.getDeleteLengthBeforeCursor(textBefore) else 1
                val deleted = ic.deleteSurroundingText(deleteLen, 0)
                symbolModeAutoReturn.onDelete(isSymbolsMode && activeLayout.isSymbolsLayout())
                if (deleted && lastKnownSelStart >= 0 && lastKnownSelStart == lastKnownSelEnd) {
                    lastKnownSelStart = (lastKnownSelStart - deleteLen).coerceAtLeast(0)
                    lastKnownSelEnd = lastKnownSelStart
                }
                if (!deleted && (InputModeResolver.isDirectCommit(editorInfo) || editorInfo?.inputType == InputType.TYPE_NULL)) {
                    sendNavKeyEvent(ic, KeyEvent.KEYCODE_DEL, isSelecting = false)
                }
                if (isRapidDeleteTap) {
                    activeSuggestions = emptyList()
                    suppressRecomposeUntilMs = nowMs + 180L
                    deleteRecomposeJob?.cancel()
                    val recomposeSession = inputSessionId
                    val recomposeLayout = activeLayout.id
                    deleteRecomposeJob = serviceScope.launch {
                        kotlinx.coroutines.delay(180L)
                        if (isDeleteLongPressActive) return@launch
                        if (recomposeSession != inputSessionId ||
                            recomposeLayout != activeLayout.id
                        ) return@launch
                        suppressRecomposeUntilMs = 0L
                        val currentIc = currentInputConnection ?: return@launch
                        if (PredefinedLayouts.isBornoEasy(activeLayout.id)) {
                            val before = currentIc.getTextBeforeCursor(10, 0)?.toString() ?: ""
                            updateBornoEasyStateFromText(before)
                        }
                        val recomposed = recomposeWordAtCursor(currentIc, lastKnownSelStart, lastKnownSelEnd)
                        if (shiftState != ShiftState.CAPS_LOCK) {
                            updateAutoCapitalizationState()
                        }
                        updateSuggestions(knownNotInWord = !recomposed)
                    }
                } else {
                    if (PredefinedLayouts.isBornoEasy(activeLayout.id)) {
                        val before = ic.getTextBeforeCursor(10, 0)?.toString() ?: ""
                        updateBornoEasyStateFromText(before)
                    }
                    val recomposed = recomposeWordAtCursor(ic)
                    if (shiftState != ShiftState.CAPS_LOCK) {
                        updateAutoCapitalizationState()
                    }
                    updateSuggestions(knownNotInWord = !recomposed)
                }
            }
            KeyType.ACTION -> {
                finishComposing()
                if (PredefinedLayouts.isBornoEasy(activeLayout.id)) {
                    isBornoEasyKarMode = false
                    bornoEasyTypedCluster = ""
                }
                val editorInfo = currentEditorInfoState ?: currentInputEditorInfo
                val isPass = InputModeResolver.isPasswordField(editorInfo)
                val isDirect = isPass || InputModeResolver.isDirectCommit(editorInfo) || PredefinedLayouts.isNumberLayout(activeLayout.id)

                val visual = ActionKeyResolver.resolve(editorInfo, shiftState, manualShiftOneShot)
                if (visual.isAction) {
                    // Perform what the key SHOWS: raw editorInfo.actionId
                    // can differ from the resolved visual action.
                    val handled = ic.performEditorAction(visual.actionId)
                    if (!handled && visual.actionId == EditorInfo.IME_ACTION_UNSPECIFIED) {
                        sendKeyChar('\n')
                    }
                } else {
                    sendKeyChar('\n')
                    // Shift+Enter newline consumes the manual one-shot,
                    // or the next Enter is a newline again, not Send.
                    if (manualShiftOneShot && shiftState == ShiftState.ONE_SHOT) {
                        shiftState = ShiftState.UNSHIFTED; manualShiftOneShot = false
                    }
                    if (!rearmCapCharactersShift() &&
                        shouldAutoCapitalize() && shiftState == ShiftState.UNSHIFTED) {
                        shiftState = ShiftState.ONE_SHOT; manualShiftOneShot = false
                    }
                }
                if (isDirect) {
                    activeSuggestions = emptyList()
                } else {
                    updateSuggestions()
                }
            }
            KeyType.SPACE -> {
                val shouldExitSymbolsOnSpace = symbolModeAutoReturn.shouldReturnToAlphaOnSpace(
                    isSymbolsMode && activeLayout.isSymbolsLayout()
                )
                val editorInfo = currentEditorInfoState ?: currentInputEditorInfo
                val isPass = InputModeResolver.isPasswordField(editorInfo)
                val isDirect = isPass || PredefinedLayouts.isNumberLayout(activeLayout.id) ||
                        InputModeResolver.isDirectCommit(editorInfo)

                if (isDirect) {
                    composingBuffer.clear()
                    try {
                        if (editorInfo?.inputType == InputType.TYPE_NULL) {
                            sendKeyChar(' ')
                        } else {
                            ic.beginBatchEdit()
                            ic.commitText(" ", 1)
                            ic.endBatchEdit()
                        }
                    } catch (_: Exception) {
                        try { sendKeyChar(' ') } catch (_: Exception) {}
                    }
                    lastSpaceTapTime = SystemClock.uptimeMillis()
                    activeSuggestions = emptyList()
                    if (shouldExitSymbolsOnSpace) {
                        exitSymbolsModeToPrimaryLayout()
                    }
                    return
                }

                if (PredefinedLayouts.isBornoEasy(activeLayout.id)) {
                    isBornoEasyKarMode = false
                    bornoEasyTypedCluster = ""
                }
                val translitMgr = getTransliterationManager()
                if (translitMgr.isComposing) {
                    val raw = translitMgr.currentRawInput
                    val shortcutMatch = if (raw.isNotBlank()) {
                        personalDictionaryRepo.getShortcutMatches(raw, "bn").firstOrNull()?.word
                    } else null
                    val committed = shortcutMatch ?: translitMgr.currentTransliteration
                    val cleanCommitted = committed.trim().trimEnd { isPunctuationChar(it) }
                    if (canLearnFromCurrentEditor() && preferencesState.learnedWordsEnabled && !activeLayout.noLearnedWords && !primaryAlphaLayout.noLearnedWords &&
                        cleanCommitted.length >= UserDictionaryRepository.MIN_LEARN_LENGTH
                    ) {
                        val prevWord = getPrecedingWord(excludeComposing = true).takeIf { it.isNotBlank() }
                        userDictionaryRepo.recordWord(cleanCommitted, prevWord)
                    }
                    ic.commitText(committed + " ", 1)
                    translitMgr.reset()
                    lastSpaceTapTime = SystemClock.uptimeMillis()
                } else if (composingBuffer.isNotEmpty()) {
                    if (composingCursorOffset < composingBuffer.length) {
                        // Mid-word space splits the word at the cursor without replacing the whole word.
                        ic.beginBatchEdit()
                        try {
                            finishComposing()
                            ic.commitText(" ", 1)
                        } finally {
                            ic.endBatchEdit()
                        }
                        lastSpaceTapTime = SystemClock.uptimeMillis()
                    } else {
                        val raw = composingBuffer.toString()
                        val config = resolveSuggestionConfig(activeLayout)
                        val shortcutMatch = personalDictionaryRepo.getShortcutMatches(raw, config.dictLang).firstOrNull()?.word
                        val committed = shortcutMatch ?: BengaliBstiEngine.cleanPending(raw)
                        val cleanCommitted = committed.trim()
                        if (canLearnFromCurrentEditor() && preferencesState.learnedWordsEnabled && cleanCommitted.length >= UserDictionaryRepository.MIN_LEARN_LENGTH) {
                            val prevWord = getPrecedingWord(excludeComposing = true).takeIf { it.isNotBlank() }
                            userDictionaryRepo.recordWord(cleanCommitted, prevWord)
                        }
                        ic.commitText(committed + " ", 1)
                        clearComposingState()
                        lastSpaceTapTime = SystemClock.uptimeMillis()
                    }
                } else {
                    val now = SystemClock.uptimeMillis()

                    // If user reflexively presses space right after auto-spaced punctuation, consume redundant space tap
                    if (lastAutoSpacePunctuationTime > 0L && (now - lastAutoSpacePunctuationTime) < 1500L) {
                        val textBefore = ic.getTextBeforeCursor(2, 0)
                        if (textBefore != null && textBefore.endsWith(" ")) {
                            lastAutoSpacePunctuationTime = 0L
                            // Swallowed tap does not count either: the
                            // NEXT tap is the first manual space.
                            lastSpaceTapTime = 0L
                            if (shouldExitSymbolsOnSpace) {
                                exitSymbolsModeToPrimaryLayout()
                            } else {
                                updateSuggestions()
                            }
                            return
                        }
                    }
                    lastAutoSpacePunctuationTime = 0L

                    val isDoubleSpace = (if (hardwareSpaceActive) {
                        hardwareDoubleSpaceAllowed &&
                            preferencesState.hardwareDoubleSpacePeriod
                    } else {
                        preferencesState.doubleSpacePeriod
                    }) &&
                            !activeLayout.noDoubleSpacePeriod &&
                            !primaryAlphaLayout.noDoubleSpacePeriod &&
                            !isUrlOrCodeField() &&
                            (now - lastSpaceTapTime <= 500L)

                    if (isDoubleSpace) {
                        val textBefore = ic.getTextBeforeCursor(2, 0)
                        if (textBefore != null && textBefore.endsWith(" ") && textBefore.length >= 2 &&
                            !textBefore[textBefore.length - 2].isWhitespace() &&
                            !isPunctuationChar(textBefore[textBefore.length - 2])
                        ) {
                            ic.deleteSurroundingText(1, 0)
                            val puncToInsert = if (isBanglaLayout(activeLayout)) "। " else ". "
                            ic.commitText(puncToInsert, 1)
                            if (shouldAutoCapitalize() && shiftState == ShiftState.UNSHIFTED) {
                                shiftState = ShiftState.ONE_SHOT; manualShiftOneShot = false
                            }
                            lastSpaceTapTime = 0L
                            if (shouldExitSymbolsOnSpace) {
                                exitSymbolsModeToPrimaryLayout()
                            } else {
                                updateSuggestions()
                            }
                            return
                        }
                    }

                    // Auto-capitalization if previous character was sentence-ending punctuation
                    val textBefore = ic.getTextBeforeCursor(1, 0)
                    ic.commitText(" ", 1)
                    lastSpaceTapTime = now
                    if (shouldAutoCapitalize() && shiftState == ShiftState.UNSHIFTED && textBefore != null) {
                        val lastChar = textBefore.lastOrNull()
                        if (lastChar != null && isSentenceTerminatorChar(lastChar)) {
                            shiftState = ShiftState.ONE_SHOT; manualShiftOneShot = false
                        }
                    }
                }
                if (shouldExitSymbolsOnSpace) {
                    exitSymbolsModeToPrimaryLayout()
                } else {
                    updateSuggestions()
                }
            }
            KeyType.SYMBOLS -> {
                finishComposing()
                clearLayoutBoundSuggestionState()
                cancelDelayedRecomposeJobs()
                resetSpaceTiming()
                gestureCommitJob?.cancel()
                // Kar cluster belongs to the alpha composing session;
                // it must not survive a symbols round-trip.
                isBornoEasyKarMode = false
                bornoEasyTypedCluster = ""
                // Password/number fields force a temporary layout:
                // entering symbols from it must not overwrite the
                // user's real primary (e.g. Bangla) layout.
                val symbolsEditorInfo = currentEditorInfoState ?: currentInputEditorInfo
                val activeIsForcedLayout = InputModeResolver.isPasswordField(symbolsEditorInfo) ||
                    PredefinedLayouts.isNumberLayout(activeLayout.id)
                when (key.label) {
                    "?123", "?১২৩", "*#", "* #" -> {
                        if (!isSymbolsMode) {
                            if (PredefinedLayouts.isNumberLayout(activeLayout.id)) {
                                returnNumberLayout = activeLayout
                            } else {
                                returnNumberLayout = null
                                if (!activeIsForcedLayout) primaryAlphaLayout = activeLayout
                            }
                            saveShiftBeforeSymbols()
                            isSymbolsMode = true
                            symbolModeAutoReturn.onEnterSymbolsMode()
                        }
                        activeLayout = PredefinedLayouts.resolveSymbolsLayout(
                            if (activeIsForcedLayout) activeLayout else primaryAlphaLayout
                        )
                    }
                    "=\\<", "=<" -> {
                        if (!isSymbolsMode) {
                            saveShiftBeforeSymbols()
                            symbolModeAutoReturn.onEnterSymbolsMode()
                        }
                        isSymbolsMode = true
                        activeLayout = primaryAlphaLayout.effectiveMoreSymbolsLayout() ?: PredefinedLayouts.SymbolsMore
                    }
                    "ABC" -> {
                        isSymbolsMode = false
                        symbolModeAutoReturn.onExitSymbolsMode()
                        val targetNumberLayout = returnNumberLayout
                        returnNumberLayout = null
                        if (targetNumberLayout != null) {
                            activeLayout = targetNumberLayout
                            shiftState = ShiftState.UNSHIFTED
                        } else {
                            activeLayout = alphaLayoutForCurrentEditor()
                            restoreShiftAfterSymbols()
                        }
                    }
                    else -> {
                        if (isSymbolsMode || PredefinedLayouts.isNumberLayout(activeLayout.id)) {
                            isSymbolsMode = false
                            returnNumberLayout = null
                            symbolModeAutoReturn.onExitSymbolsMode()
                            activeLayout = alphaLayoutForCurrentEditor()
                            restoreShiftAfterSymbols()
                        } else {
                            returnNumberLayout = null
                            if (!activeIsForcedLayout) primaryAlphaLayout = activeLayout
                            saveShiftBeforeSymbols()
                            isSymbolsMode = true
                            symbolModeAutoReturn.onEnterSymbolsMode()
                            activeLayout = PredefinedLayouts.resolveSymbolsLayout(
                                if (activeIsForcedLayout) activeLayout else primaryAlphaLayout
                            )
                        }
                    }
                }
                if (isSymbolsMode || PredefinedLayouts.isNumberLayout(activeLayout.id)) {
                    activeSuggestions = emptyList()
                } else {
                    serviceScope.launch {
                        updateSuggestions()
                    }
                }
            }
            KeyType.SWITCH_LANGUAGE -> {
                val availableMeta = layoutRepo.getAvailableLayouts().map { it.id }.toSet()
                val enabledIds = preferencesState.enabledLayoutIds.toList().filter { id ->
                    id in availableMeta || id == KiebordPreferences.LAYOUT_AR_ARABIC
                }.ifEmpty { listOf(KiebordPreferences.LAYOUT_EN_QWERTY) }

                if (enabledIds.size > 1) {
                    val currentIndex = enabledIds.indexOf(primaryAlphaLayout.id)
                    val nextIndex = if (currentIndex >= 0) (currentIndex + 1) % enabledIds.size else 0
                    val nextId = enabledIds[nextIndex]
                    switchToLayout(nextId)
                }
            }
            KeyType.EMOJI -> {
                // Handled in KeyboardRootView
            }
            KeyType.MORE_KEYS -> {
                // Secondary popups
            }
        }
    }

    private fun handleKeyLongPress(key: KeyDef) {
        captureEdit { handleKeyLongPressInternal(key) }
    }

    private fun handleKeyLongPressInternal(key: KeyDef) {
        if (key.type == KeyType.SWITCH_LANGUAGE || key.type == KeyType.EMOJI) {
            return
        }
        if (key.type == KeyType.SPACE) {
            return
        }
        if (key.type == KeyType.DELETE) {
            handleLongPressDelete()
            return
        }
        val ic = currentInputConnection ?: return
        val currentShiftState = if (!activeLayout.hasShiftKey() || isDedicatedNumberKey(key)) ShiftState.UNSHIFTED else shiftState
        val currentMoreKeys = key.moreKeys(currentShiftState)
        val currentFlickUp = key.flickUp(currentShiftState)
        val charToInsert = when {
            currentMoreKeys.isNotEmpty() -> currentMoreKeys.first()
            !currentFlickUp.isNullOrEmpty() -> currentFlickUp
            key.type == KeyType.CHARACTER -> key.textToCommit(currentShiftState)
            else -> ""
        }
        if (charToInsert.isEmpty()) return
        // Long-press/flick had no stale-key defence: a captured
        // old-layout key could commit its more-key cross-script.
        if (isStaleCrossScriptKey(activeLayout.id, charToInsert)) return
        lastGestureCommittedWord = ""
        isGestureAlternativeActive = false
        // A long-press character consumes ONE_SHOT like a tap does
        // (only when it actually used the shifted form).
        val consumeLongPressShift = {
            if (currentShiftState == ShiftState.ONE_SHOT && shiftState == ShiftState.ONE_SHOT &&
                !rearmCapCharactersShift()) {
                shiftState = ShiftState.UNSHIFTED
                manualShiftOneShot = false
            }
        }

        val editorInfo = currentEditorInfoState ?: currentInputEditorInfo
        val isPass = InputModeResolver.isPasswordField(editorInfo)
        val isDirect = isPass || PredefinedLayouts.isNumberLayout(activeLayout.id) ||
                InputModeResolver.isDirectCommit(editorInfo)
        if (isDirect) {
            finishComposing()
            try {
                if (editorInfo?.inputType == InputType.TYPE_NULL) {
                    for (c in charToInsert) sendKeyChar(c)
                } else {
                    ic.beginBatchEdit()
                    ic.commitText(charToInsert, 1)
                    ic.endBatchEdit()
                }
            } catch (_: Exception) {
                try { for (c in charToInsert) sendKeyChar(c) } catch (_: Exception) {}
            }
            consumeLongPressShift()
            activeSuggestions = emptyList()
            return
        }

        if (isTransliterationLayout() && (isTransliterableChar(charToInsert) || isBengaliOrModifier(charToInsert) || isExtraCompositionChar(charToInsert))) {
            val translitMgr = getTransliterationManager()
            ic.beginBatchEdit()
            try {
                if (!translitMgr.isComposing && composingBuffer.isNotEmpty()) {
                    ic.finishComposingText()
                    clearComposingState()
                }
                if (!translitMgr.isComposing && shouldRemoveSpaceBeforePunctuation(charToInsert)) {
                    val textBefore = ic.getTextBeforeCursor(1, 0)
                    if (textBefore != null && textBefore.endsWith(" ")) {
                        ic.deleteSurroundingText(1, 0)
                    }
                }
                translitMgr.handleCharacter(charToInsert)
            } finally {
                ic.endBatchEdit()
            }
        } else {
            finishComposing()
            commitCharacterWithPunctuationHandling(ic, charToInsert)
        }
        consumeLongPressShift()
        updateSuggestions()
    }

    private var isSwipeDeleting = false
    private var swipeDeleteInitialCursor = -1
    private var swipeDeleteInitialText = ""

    // A swipe interrupted by a field/app change or keyboard hide must not
    // leave the flag/snapshot stuck: onUpdateSelection and recompose
    // early-return while it is set, and the next swipe would reuse the
    // previous field's absolute offsets.
    private fun resetSwipeDeleteState() {
        isSwipeDeleting = false
        swipeDeleteInitialCursor = -1
        swipeDeleteInitialText = ""
    }

    private fun handleDeleteSwipeMove(deltaX: Float) {
        val ic = currentInputConnection ?: return
        val editorInfo = currentEditorInfoState ?: currentInputEditorInfo
        if (InputModeResolver.isPasswordField(editorInfo) || PredefinedLayouts.isNumberLayout(activeLayout.id)) {
            return
        }
        if (!isSwipeDeleting) {
            isSwipeDeleting = true
            freezeHistoryBaseline()
            finishComposing()
            val req = ExtractedTextRequest().apply { token = 0; flags = 0 }
            val ext = ic.getExtractedText(req, 0)
            swipeDeleteInitialCursor = ext?.let { it.startOffset + it.selectionEnd } ?: -1
            swipeDeleteInitialText = ic.getTextBeforeCursor(1024, 0)?.toString() ?: ""
        }

        val absDistance = (-deltaX).coerceAtLeast(0f)
        val density = resources.displayMetrics.density
        val textLen = swipeDeleteInitialText.length

        val charsToSelect = if (preferencesState.selectiveDeleteMode == KiebordPreferences.DELETE_MODE_WORD) {
            val stepPx = 28f * density
            val wordsToSelect = (absDistance / stepPx).toInt().coerceAtLeast(0)
            var idx = textLen
            var wordsFound = 0
            while (idx > 0 && wordsFound < wordsToSelect) {
                while (idx > 0 && swipeDeleteInitialText[idx - 1].isWhitespace()) {
                    idx--
                }
                while (idx > 0 && !swipeDeleteInitialText[idx - 1].isWhitespace()) {
                    idx--
                }
                wordsFound++
            }
            textLen - idx
        } else {
            val stepPx = 11f * density
            (absDistance / stepPx).toInt().coerceIn(0, textLen)
        }

        if (swipeDeleteInitialCursor != -1) {
            // Absolute cursor: do NOT clamp into the 1024-char snapshot
            // length, or in long documents the selection (and deletion)
            // lands around offset 1024 instead of at the real cursor.
            val cur = swipeDeleteInitialCursor
            val start = (cur - charsToSelect).coerceAtLeast(0)
            ic.setSelection(start, cur)
        } else {
            val start = (textLen - charsToSelect).coerceIn(0, textLen)
            ic.setSelection(start, textLen)
        }
    }

    private fun handleDeleteSwipeEnd() {
        captureEdit(showPill = true) { handleDeleteSwipeEndInternal() }
    }

    private fun handleDeleteSwipeEndInternal() {
        val wasSwipeDeleting = isSwipeDeleting
        resetSwipeDeleteState()
        val ic = currentInputConnection ?: return
        if (wasSwipeDeleting) {
            val translitMgr = getTransliterationManager()
            if (translitMgr.isComposing) {
                translitMgr.reset()
            }
            if (composingBuffer.isNotEmpty()) {
                clearComposingState()
            }
            val selectedText = ic.getSelectedText(0)?.toString()
            if (!selectedText.isNullOrEmpty()) {
                symbolModeAutoReturn.onBulkDelete()
                suppressRecomposeUntilMs = SystemClock.uptimeMillis() + 250L
                ic.beginBatchEdit()
                try {
                    ic.finishComposingText()
                    ic.commitText("", 1)
                } finally {
                    ic.endBatchEdit()
                }
                }
            activeSuggestions = emptyList()
        }
    }

    private fun handleDeleteSwipeCancel() {
        historyBaseline = null
        val wasSwipeDeleting = isSwipeDeleting
        val initialCursor = swipeDeleteInitialCursor
        val textLen = swipeDeleteInitialText.length
        resetSwipeDeleteState()
        val ic = currentInputConnection ?: return
        if (wasSwipeDeleting) {
            if (initialCursor != -1) {
                ic.setSelection(initialCursor, initialCursor)
            } else {
                ic.setSelection(textLen, textLen)
            }
        }
    }
    private fun handleFastDelete() {
        captureEdit(showPill = true) { handleFastDeleteInternal() }
    }

    private fun handleFastDeleteInternal() {
        val ic = currentInputConnection ?: return
        val editorInfo = currentEditorInfoState ?: currentInputEditorInfo
        if (InputModeResolver.isPasswordField(editorInfo) || PredefinedLayouts.isNumberLayout(activeLayout.id)) {
            return
        }
        finishComposing()

        val textBefore = ic.getTextBeforeCursor(6144, 0)?.toString() ?: ""
        val selectedText = ic.getSelectedText(0)?.toString()

        val textToDelete = if (!selectedText.isNullOrEmpty()) {
            selectedText
        } else {
            textBefore
        }

        if (textToDelete.isNotEmpty()) {
            symbolModeAutoReturn.onBulkDelete()
            if (!selectedText.isNullOrEmpty()) {
                // deleteSurroundingText deletes BEFORE the selection, not
                // the selection itself — commit empty to remove it.
                ic.commitText("", 1)
            } else {
                ic.deleteSurroundingText(textToDelete.length, 0)
            }
            ic.finishComposingText()
        }

        if (isTransliterationLayout()) {
            getTransliterationManager().reset()
        }
        clearComposingState()
        lastGestureCommittedWord = ""
        updateSuggestions()
    }

    private fun handleLongPressDelete() {
        val ic = currentInputConnection ?: return

        val editorInfo = currentEditorInfoState ?: currentInputEditorInfo
        var shouldPerformDirectDelete = false
        ic.beginBatchEdit()
        try {
            if (!isDeleteLongPressActive) {
                isDeleteLongPressActive = true
                freezeHistoryBaseline()
                cursorMoveRecomposeJob?.cancel()
                cursorMoveRecomposeJob = null
                deleteRecomposeJob?.cancel()
                deleteRecomposeJob = null
                suppressRecomposeUntilMs = 0L
            }

            // Always ensure no composing buffer or editor underline remains while hold-deleting
            val translitMgr = getTransliterationManager()
            if (translitMgr.isComposing) {
                translitMgr.reset()
            }
            if (composingBuffer.isNotEmpty()) {
                if (composingBuffer.contains("\u200B")) {
                    ic.setComposingText(BengaliBstiEngine.cleanPending(composingBuffer.toString()), 1)
                }
                clearComposingState()
            }
            ic.finishComposingText()
            if (activeSuggestions.isNotEmpty()) {
                activeSuggestions = emptyList()
            }

            // 1. If text is highlighted / selected, delete the whole selection first
            val selectedText = ic.getSelectedText(0)
            if (!selectedText.isNullOrEmpty()) {
                ic.commitText("", 1)
                return
            }

            // 2. Gesture-committed word (only if still before cursor;
            // stale state falls through to a normal delete)
            if (lastGestureCommittedWord.isNotEmpty() &&
                deleteGestureWordIfStillBeforeCursor(ic)) {
                return
            }

            shouldPerformDirectDelete = true
        } finally {
            ic.endBatchEdit()
        }

        if (shouldPerformDirectDelete) {
            val isPass = InputModeResolver.isPasswordField(editorInfo)
            val isNumLayout = PredefinedLayouts.isNumberLayout(activeLayout.id)
            val deletedCount = DirectDeleteHelper.deleteBeforeCursor(
                ic = ic,
                editorInfo = editorInfo,
                isPasswordField = isPass,
                isNumberLayout = isNumLayout,
                isDirectCommit = isPass || isNumLayout || InputModeResolver.isDirectCommit(editorInfo)
            )
            symbolModeAutoReturn.onDelete(isSymbolsMode && activeLayout.isSymbolsLayout())
            if (deletedCount > 0 && lastKnownSelStart >= 0 && lastKnownSelStart == lastKnownSelEnd) {
                lastKnownSelStart = (lastKnownSelStart - deletedCount).coerceAtLeast(0)
                lastKnownSelEnd = lastKnownSelStart
            }
        }
    }

    private fun handleDeleteLongPressEnd() {
        if (!isDeleteLongPressActive) return
        isDeleteLongPressActive = false
        captureEdit(showPill = true) { }
        suppressRecomposeUntilMs = SystemClock.uptimeMillis() + 250L
        deleteRecomposeJob?.cancel()
        val recomposeSession = inputSessionId
        val recomposeLayout = activeLayout.id
        deleteRecomposeJob = serviceScope.launch {
            kotlinx.coroutines.delay(250L)
            if (isDeleteLongPressActive) return@launch
            if (recomposeSession != inputSessionId ||
                recomposeLayout != activeLayout.id
            ) return@launch
            suppressRecomposeUntilMs = 0L
            val ic = currentInputConnection ?: return@launch
            ic.finishComposingText()
            if (PredefinedLayouts.isBornoEasy(activeLayout.id)) {
                val before = ic.getTextBeforeCursor(10, 0)?.toString() ?: ""
                updateBornoEasyStateFromText(before)
            }
            if (shiftState != ShiftState.CAPS_LOCK) {
                updateAutoCapitalizationState()
            }
            activeSuggestions = emptyList()
        }
    }

    private fun isTransliterableChar(text: String): Boolean {
        if (text.length != 1) return false
        val c = text[0]
        if (isM17nLayout()) {
            return (c in 'a'..'z') || (c in 'A'..'Z') || (c in '0'..'9') ||
                    c == '/' || c == '\\' || c == '.' || c == ':' || c == '$' ||
                    c == '&' || c == '*' || c == '~' || c == '^' || c == '+' ||
                    c == '-' || c == '_' || c == '\'' || c == '"' || c == '`' ||
                    c == ';' || c == '?' || c == '!'
        }
        return (c in 'a'..'z') || (c in 'A'..'Z')
    }

    private fun isComposingLetter(text: String, layout: KeyboardLayoutDef = activeLayout): Boolean {
        if (text.isEmpty()) return false
        val rules = languagePackRepo.getScriptRules(layout.language.ifEmpty { layout.id })
        if (rules != null) {
            return text.all { rules.allowedCharacters.contains(it) || rules.wordConnectors.contains(it) }
        }
        return text.all { it.isLetter() || it == '\'' || it == '’' }
    }

    private fun isUrlOrCodeField(): Boolean {
        return InputModeResolver.isUrlOrCodeField(currentInputEditorInfo)
    }

    private fun isDigitChar(c: Char): Boolean {
        return (c in '0'..'9') || (c in '\u09E6'..'\u09EF')
    }

    private fun isPunctuationChar(c: Char): Boolean {
        return c == '.' || c == ',' || c == '!' || c == '?' ||
               c == ':' || c == ';' || c == '।' || c == '॥' ||
               c == '-' || c == '/' || c == '(' || c == ')' ||
               c == '[' || c == ']' || c == '{' || c == '}' ||
               c == '"' || c == '\'' || c == '`' || c == '~' ||
               c == '@' || c == '#' || c == '$' || c == '%' ||
               c == '^' || c == '&' || c == '*' || c == '_' ||
               c == '+' || c == '=' || c == '<' || c == '>' ||
               c == '|' || c == '\\'
    }

    private fun shouldRemoveSpaceBeforePunctuation(puncText: String): Boolean {
        if (!preferencesState.removeSpaceBeforePunctuation) return false
        if (activeLayout.noRemoveSpaceBeforePunctuation || primaryAlphaLayout.noRemoveSpaceBeforePunctuation) return false
        if (isExtraCompositionChar(puncText)) return false
        if (isUrlOrCodeField()) return false
        return isRemoveSpaceBeforePunctuation(puncText)
    }

    private fun isRemoveSpaceBeforePunctuation(str: String): Boolean {
        if (str.length != 1) return false
        val c = str[0]
        return c == '.' || c == ',' || c == '!' || c == '?' ||
               c == ':' || c == ';' || c == '।' || c == '॥' ||
               c == ')' || c == ']' || c == '}' || c == '—' || c == '%'
    }

    private fun isAutoSpacePunctuation(str: String): Boolean {
        if (str.length != 1) return false
        val c = str[0]
        return c == '.' || c == ',' || c == '!' || c == '?' ||
               c == ':' || c == ';' || c == '।' || c == '॥'
    }

    private fun isSentenceTerminator(str: String): Boolean {
        return str == "." || str == "!" || str == "?" || str == "।" || str == "॥"
    }

    private fun isSentenceTerminatorChar(c: Char): Boolean {
        return c == '.' || c == '!' || c == '?' || c == '।' || c == '॥'
    }

    private fun shouldAutoSpaceAfterPunctuation(textBefore: String, puncText: String): Boolean {
        if (activeLayout.noAutoSpace || primaryAlphaLayout.noAutoSpace) return false
        val precedingChar = textBefore.lastOrNull() ?: return false
        // Do not auto-space if preceded by whitespace
        if (precedingChar.isWhitespace()) return false

        // Do not auto-space for decimal numbers, formatted thousands, or timestamps: e.g. 3.14, 1,000, 10:30, ৩.১৪
        if (isDigitChar(precedingChar) && (puncText == "." || puncText == "," || puncText == ":")) {
            return false
        }

        // Do not auto-space for repeated punctuation: e.g. .., ,, --
        if (puncText.isNotEmpty() && precedingChar == puncText[0]) {
            return false
        }

        // Do not auto-space between consecutive sentence terminators: e.g. ?!, !?, .!
        if (isSentenceTerminatorChar(precedingChar) && isSentenceTerminator(puncText)) {
            return false
        }

        // Do not auto-space for path/url-like prefixes: e.g. ./, ../
        if (precedingChar == '/' || precedingChar == '\\' || precedingChar == '~' || precedingChar == ':' || precedingChar == '@') {
            return false
        }

        val lower = textBefore.lowercase()
        if (puncText == ":" && (lower.endsWith("http") || lower.endsWith("https") || lower.endsWith("ftp"))) {
            return false
        }
        if (puncText == "." && (lower.endsWith("www") || lower.contains("://") || lower.contains("www."))) {
            return false
        }

        return true
    }

    private fun commitCharacterWithPunctuationHandling(ic: InputConnection, text: String) {
        val inUrlOrCode = isUrlOrCodeField()
        val isAutoPunc = isAutoSpacePunctuation(text)

        val canRemoveSpace = shouldRemoveSpaceBeforePunctuation(text)
        val canAutoSpace = preferencesState.autoSpaceAfterPunctuation && !inUrlOrCode && isAutoPunc

        val textBefore = ic.getTextBeforeCursor(20, 0)?.toString() ?: ""

        if (textBefore.endsWith(" ")) {
            val nonSpacePrefix = textBefore.trimEnd(' ')
            val precedingChar = nonSpacePrefix.lastOrNull()

            if (canRemoveSpace && precedingChar != null && !precedingChar.isWhitespace()) {
                // Remove the space before the punctuation
                ic.deleteSurroundingText(1, 0)

                if (canAutoSpace && shouldAutoSpaceAfterPunctuation(nonSpacePrefix, text)) {
                    ic.commitText(text + " ", 1)
                    val now = SystemClock.uptimeMillis()
                    // Auto-inserted space is NOT a manual tap: it must
                    // not arm double-space-period for the next tap.
                    lastSpaceTapTime = 0L
                    lastAutoSpacePunctuationTime = now
                    if (isSentenceTerminator(text) && shouldAutoCapitalize() && shiftState == ShiftState.UNSHIFTED) {
                        shiftState = ShiftState.ONE_SHOT; manualShiftOneShot = false
                    }
                    return
                } else {
                    ic.commitText(text, 1)
                    lastAutoSpacePunctuationTime = 0L
                    return
                }
            } else if (canAutoSpace && precedingChar != null && shouldAutoSpaceAfterPunctuation(nonSpacePrefix, text)) {
                // Space before punctuation was not removed, but auto-space is enabled
                ic.commitText(text + " ", 1)
                val now = SystemClock.uptimeMillis()
                lastSpaceTapTime = 0L
                lastAutoSpacePunctuationTime = now
                if (isSentenceTerminator(text) && shouldAutoCapitalize() && shiftState == ShiftState.UNSHIFTED) {
                    shiftState = ShiftState.ONE_SHOT; manualShiftOneShot = false
                }
                return
            }
        } else {
            // Not preceded by a space (e.g. typing a punctuation immediately after a word)
            if (canAutoSpace && textBefore.isNotEmpty()) {
                if (shouldAutoSpaceAfterPunctuation(textBefore, text)) {
                    ic.commitText(text + " ", 1)
                    val now = SystemClock.uptimeMillis()
                    // Auto-inserted space is NOT a manual tap: it must
                    // not arm double-space-period for the next tap.
                    lastSpaceTapTime = 0L
                    lastAutoSpacePunctuationTime = now
                    if (isSentenceTerminator(text) && shouldAutoCapitalize() && shiftState == ShiftState.UNSHIFTED) {
                        shiftState = ShiftState.ONE_SHOT; manualShiftOneShot = false
                    }
                    return
                }
            }
        }

        lastAutoSpacePunctuationTime = 0L
        ic.commitText(text, 1)
    }

    private fun isBengaliChar(text: String): Boolean {
        if (text.isEmpty()) return false
        return text.all { c ->
            (c in '\u0980'..'\u09FF') || c == '\u200B' || c == '\u200C' || c == '\u200D'
        }
    }

    private fun isWordSeparator(c: Char): Boolean {
        return c.isWhitespace() || c == '.' || c == ',' || c == '!' || c == '?' ||
               c == ':' || c == ';' || c == '।' || c == '॥' || c == '/' || c == '\\' ||
               c == '(' || c == ')' || c == '[' || c == ']' || c == '{' || c == '}' ||
               c == '<' || c == '>' || c == '"' || c == '\'' || c == '`' || c == '@' ||
               c == '#' || c == '$' || c == '%' || c == '^' || c == '&' || c == '*' ||
               c == '-' || c == '+' || c == '=' || c == '|' || c == '~'
    }

    private fun handleSpacebarTrackpadStart() {
        if (!isSpacebarTrackpadActive) {
            // Cursor is about to move; onUpdateSelection early-returns
            // during trackpad moves, so clear gesture state here.
            lastGestureCommittedWord = ""
            isGestureAlternativeActive = false
            isSpacebarTrackpadActive = true
            cursorMoveRecomposeJob?.cancel()
            cursorMoveRecomposeJob = null
            suppressRecomposeUntilMs = 0L
            finishComposing()
        }
    }

    private fun handleSpacebarTrackpadMove(steps: Int): Boolean {
        if (steps == 0) return false
        val ic = currentInputConnection ?: return false
        handleSpacebarTrackpadStart()

        val absSteps = kotlin.math.abs(steps)
        if (lastKnownSelStart >= 0 && lastKnownSelStart == lastKnownSelEnd) {
            selectionAnchor = null
            selectionCursor = null
            if (steps < 0) {
                if (lastKnownSelStart <= 0) return false
                val before = ic.getTextBeforeCursor(absSteps * 2, 0)?.toString() ?: ""
                if (before.isEmpty()) return false
                var idx = before.length
                var remaining = absSteps
                while (remaining > 0 && idx > 0) {
                    val cp = Character.codePointBefore(before, idx)
                    idx -= Character.charCount(cp)
                    remaining--
                }
                val charDelta = before.length - idx
                if (charDelta <= 0) return false
                val newPos = (lastKnownSelStart - charDelta).coerceAtLeast(0)
                lastKnownSelStart = newPos
                lastKnownSelEnd = newPos
                ic.setSelection(newPos, newPos)
                return true
            } else {
                val after = ic.getTextAfterCursor(absSteps * 2, 0)?.toString() ?: ""
                if (after.isEmpty()) return false
                var idx = 0
                var remaining = absSteps
                while (remaining > 0 && idx < after.length) {
                    val cp = Character.codePointAt(after, idx)
                    idx += Character.charCount(cp)
                    remaining--
                }
                if (idx <= 0) return false
                val newPos = lastKnownSelEnd + idx
                lastKnownSelStart = newPos
                lastKnownSelEnd = newPos
                ic.setSelection(newPos, newPos)
                return true
            }
        }

        val action = if (steps > 0) TextAction.MOVE_RIGHT else TextAction.MOVE_LEFT
        var movedAny = false
        repeat(absSteps) {
            if (handleTextAction(action, isSelecting = false)) movedAny = true
        }
        return movedAny
    }

    private fun handleSpacebarTrackpadEnd() {
        if (!isSpacebarTrackpadActive) return
        isSpacebarTrackpadActive = false
        suppressRecomposeUntilMs = 0L
        cursorMoveRecomposeJob?.cancel()
        cursorMoveRecomposeJob = null
        val ic = currentInputConnection ?: return
        val info = currentEditorInfoState ?: currentInputEditorInfo
        val isPassOrPin = InputModeResolver.isPasswordField(info) ||
                InputModeResolver.isDirectCommit(info) ||
                PredefinedLayouts.isNumberLayout(activeLayout.id)
        if (!isPassOrPin && lastKnownSelStart >= 0 && lastKnownSelStart == lastKnownSelEnd) {
            val recomposed = recomposeWordAtCursor(ic, lastKnownSelStart, lastKnownSelEnd)
            if (shiftState != ShiftState.CAPS_LOCK) {
                updateAutoCapitalizationState()
            }
            updateSuggestions(knownNotInWord = !recomposed)
        }
    }

    /** After a Shift+DPAD nav key, re-read the selection so the moving
     *  cursor edge (the one that is not the anchor) stays tracked. */
    private fun updateSelectionCursorAfterNav(ic: android.view.inputmethod.InputConnection) {
        val anchor = selectionAnchor ?: return
        val ext = ic.getExtractedText(ExtractedTextRequest(), 0) ?: return
        val textLen = ext.text?.length ?: return
        val base = ext.startOffset.coerceAtLeast(0)
        val startAbs = base + ext.selectionStart.coerceIn(0, textLen)
        val endAbs = base + ext.selectionEnd.coerceIn(0, textLen)
        selectionCursor = when {
            startAbs == anchor -> endAbs
            endAbs == anchor -> startAbs
            kotlin.math.abs(startAbs - anchor) >= kotlin.math.abs(endAbs - anchor) -> startAbs
            else -> endAbs
        }
    }

    private fun handleTextAction(action: TextAction, isSelecting: Boolean): Boolean {
        // Cursor moves / edits via text-edit panel invalidate
        // double-space + auto-space timing from the old position.
        resetSpaceTiming()
        val mutating = action == TextAction.CUT || action == TextAction.PASTE ||
            action == TextAction.DELETE_BACKWARD || action == TextAction.DELETE_FORWARD ||
            action == TextAction.NEW_LINE
        return if (mutating) {
            captureEdit(showPill = action != TextAction.NEW_LINE) {
                handleTextActionInternal(action, isSelecting)
            }
        } else {
            if (action != TextAction.UNDO && action != TextAction.REDO) {
                // Cursor/selection moves break the typing burst.
                editHistory.breakBurst()
            }
            handleTextActionInternal(action, isSelecting)
        }
    }

    private fun handleTextActionInternal(action: TextAction, isSelecting: Boolean): Boolean {
        val ic = currentInputConnection ?: return false
        val isCursorMoveOnly = !isSelecting && when (action) {
            TextAction.MOVE_LEFT,
            TextAction.MOVE_RIGHT,
            TextAction.MOVE_UP,
            TextAction.MOVE_DOWN,
            TextAction.WORD_LEFT,
            TextAction.WORD_RIGHT,
            TextAction.LINE_START,
            TextAction.LINE_END -> true
            else -> false
        }
        if (isCursorMoveOnly) {
            if (!isSpacebarTrackpadActive) {
                // Discrete cursor move (arrow / volume keys): suppress composing briefly.
                cursorMoveRecomposeJob?.cancel()
                cursorMoveRecomposeJob = null
                suppressRecomposeUntilMs = SystemClock.uptimeMillis() + 300L
                finishComposing()
            }
        } else {
            finishComposing()
        }

        val moved: Boolean = when (action) {
            TextAction.MOVE_LEFT -> {
                if (!isSelecting && lastKnownSelStart >= 0 && lastKnownSelStart == lastKnownSelEnd) {
                    selectionAnchor = null
                    selectionCursor = null
                    if (lastKnownSelStart <= 0) {
                        false
                    } else {
                        val before = ic.getTextBeforeCursor(2, 0)
                        val step = if (before != null && before.length >= 2 &&
                            Character.isSurrogatePair(before[before.length - 2], before[before.length - 1])
                        ) 2 else 1
                        val newPos = (lastKnownSelStart - step).coerceAtLeast(0)
                        lastKnownSelStart = newPos
                        lastKnownSelEnd = newPos
                        ic.setSelection(newPos, newPos)
                        true
                    }
                } else {
                    val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
                    if (extracted != null && extracted.text != null) {
                        // ExtractedText offsets are relative to startOffset;
                        // setSelection/selectionAnchor are absolute. In a
                        // long document (partial extracted text) mixing the
                        // two jumped the cursor near the document start.
                        val base = extracted.startOffset.coerceAtLeast(0)
                        val text = extracted.text
                        val textLen = text.length
                        val start = extracted.selectionStart.coerceIn(0, textLen)
                        val end = extracted.selectionEnd.coerceIn(0, textLen)
                        if (isSelecting) {
                            val anchor = selectionAnchor ?: (base + start)
                            val curAbs = selectionCursor ?: (base + if (start == end) start else if (anchor == base + start) end else start)
                            // Stale anchor/cursor (text cleared/shortened
                            // outside the panel) must not index past the
                            // extracted text and crash the IME.
                            val cur = (curAbs - base).coerceIn(0, textLen)
                            if (cur <= 0) {
                                false
                            } else {
                                val step = if (cur >= 2 && Character.isSurrogatePair(text[cur - 2], text[cur - 1])) 2 else 1
                                val newCur = base + (cur - step).coerceIn(0, textLen)
                                selectionAnchor = anchor
                                selectionCursor = newCur
                                ic.setSelection(minOf(anchor, newCur), maxOf(anchor, newCur))
                                true
                            }
                        } else {
                            selectionAnchor = null
                            selectionCursor = null
                            if (base + start <= 0 && base + end <= 0) {
                                false
                            } else {
                                val step = if (start >= 2 && Character.isSurrogatePair(text[start - 2], text[start - 1])) 2 else 1
                                val newPos = base + if (start != end) start else (start - step).coerceIn(0, textLen)
                                lastKnownSelStart = newPos
                                lastKnownSelEnd = newPos
                                ic.setSelection(newPos, newPos)
                                true
                            }
                        }
                    } else {
                        val before = ic.getTextBeforeCursor(1, 0)
                        if (before.isNullOrEmpty()) {
                            false
                        } else {
                            sendNavKeyEvent(ic, KeyEvent.KEYCODE_DPAD_LEFT, isSelecting)
                            true
                        }
                    }
                }
            }
            TextAction.MOVE_RIGHT -> {
                if (!isSelecting && lastKnownSelStart >= 0 && lastKnownSelStart == lastKnownSelEnd) {
                    selectionAnchor = null
                    selectionCursor = null
                    val after = ic.getTextAfterCursor(2, 0)
                    if (after.isNullOrEmpty()) {
                        false
                    } else {
                        val step = if (after.length >= 2 && Character.isSurrogatePair(after[0], after[1])) 2 else 1
                        val newPos = lastKnownSelEnd + step
                        lastKnownSelStart = newPos
                        lastKnownSelEnd = newPos
                        ic.setSelection(newPos, newPos)
                        true
                    }
                } else {
                    val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
                    if (extracted != null && extracted.text != null) {
                        val base = extracted.startOffset.coerceAtLeast(0)
                        val text = extracted.text
                        val textLen = text.length
                        val start = extracted.selectionStart.coerceIn(0, textLen)
                        val end = extracted.selectionEnd.coerceIn(0, textLen)
                        if (isSelecting) {
                            val anchor = selectionAnchor ?: (base + start)
                            val curAbs = selectionCursor ?: (base + if (start == end) end else if (anchor == base + end) start else end)
                            val cur = (curAbs - base).coerceIn(0, textLen)
                            if (cur >= textLen) {
                                false
                            } else {
                                val step = if (cur + 1 < textLen && Character.isSurrogatePair(text[cur], text[cur + 1])) 2 else 1
                                val newCur = base + (cur + step).coerceIn(0, textLen)
                                selectionAnchor = anchor
                                selectionCursor = newCur
                                ic.setSelection(minOf(anchor, newCur), maxOf(anchor, newCur))
                                true
                            }
                        } else {
                            selectionAnchor = null
                            selectionCursor = null
                            if (start >= textLen && end >= textLen) {
                                false
                            } else {
                                val step = if (end + 1 < textLen && Character.isSurrogatePair(text[end], text[end + 1])) 2 else 1
                                val newPos = base + if (start != end) end else (end + step).coerceIn(0, textLen)
                                lastKnownSelStart = newPos
                                lastKnownSelEnd = newPos
                                ic.setSelection(newPos, newPos)
                                true
                            }
                        }
                    } else {
                        val after = ic.getTextAfterCursor(1, 0)
                        if (after.isNullOrEmpty()) {
                            false
                        } else {
                            sendNavKeyEvent(ic, KeyEvent.KEYCODE_DPAD_RIGHT, isSelecting)
                            true
                        }
                    }
                }
            }
            TextAction.MOVE_UP -> {
                // Keep the anchor while selecting: nulling it made the
                // next Left/Right re-derive it from the selection edge
                // and expand instead of shrinking toward the anchor.
                if (!isSelecting) {
                    selectionAnchor = null
                    selectionCursor = null
                }
                val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
                if (extracted != null && extracted.text != null) {
                    val base = extracted.startOffset.coerceAtLeast(0)
                    val text = extracted.text.toString()
                    val start = extracted.selectionStart.coerceIn(0, text.length)
                    // "First line" is only knowable when the extracted
                    // window starts at the document start.
                    val firstLine = base == 0 && !text.substring(0, start).contains('\n')
                    if (firstLine && start <= 0) {
                        false
                    } else if (firstLine && !isSelecting) {
                        ic.setSelection(0, 0)
                        true
                    } else {
                        sendNavKeyEvent(ic, KeyEvent.KEYCODE_DPAD_UP, isSelecting)
                        if (isSelecting) updateSelectionCursorAfterNav(ic)
                        true
                    }
                } else {
                    val before = ic.getTextBeforeCursor(200, 0)?.toString() ?: ""
                    if (!before.contains('\n') && before.isEmpty()) {
                        false
                    } else {
                        sendNavKeyEvent(ic, KeyEvent.KEYCODE_DPAD_UP, isSelecting)
                        true
                    }
                }
            }
            TextAction.MOVE_DOWN -> {
                if (!isSelecting) {
                    selectionAnchor = null
                    selectionCursor = null
                }
                val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
                if (extracted != null && extracted.text != null) {
                    val base = extracted.startOffset.coerceAtLeast(0)
                    val text = extracted.text.toString()
                    val end = extracted.selectionEnd.coerceIn(0, text.length)
                    val lastLine = !text.substring(end).contains('\n')
                    if (lastLine && end >= text.length && base == 0) {
                        false
                    } else if (lastLine && !isSelecting && base == 0) {
                        ic.setSelection(text.length, text.length)
                        true
                    } else {
                        sendNavKeyEvent(ic, KeyEvent.KEYCODE_DPAD_DOWN, isSelecting)
                        if (isSelecting) updateSelectionCursorAfterNav(ic)
                        true
                    }
                } else {
                    val after = ic.getTextAfterCursor(200, 0)?.toString() ?: ""
                    if (!after.contains('\n') && after.isEmpty()) {
                        false
                    } else {
                        sendNavKeyEvent(ic, KeyEvent.KEYCODE_DPAD_DOWN, isSelecting)
                        true
                    }
                }
            }
            TextAction.WORD_LEFT -> {
                val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
                if (extracted != null && extracted.text != null) {
                    val text = extracted.text.toString()
                    val textLen = text.length
                    val base = extracted.startOffset.coerceAtLeast(0)
                    val start = extracted.selectionStart.coerceIn(0, textLen)
                    val end = extracted.selectionEnd.coerceIn(0, textLen)
                    val cur = (if (isSelecting) ((selectionCursor ?: (base + start)) - base) else start).coerceIn(0, textLen)
                    if (cur <= 0) {
                        false
                    } else {
                        var idx = cur - 1
                        while (idx > 0 && text[idx].isWhitespace()) {
                            idx--
                        }
                        while (idx > 0 && !text[idx - 1].isWhitespace() && !isWordSeparator(text[idx - 1])) {
                            idx--
                        }
                        val target = idx.coerceIn(0, textLen)
                        if (target == cur) {
                            false
                        } else {
                            if (isSelecting) {
                                val anchor = selectionAnchor ?: (base + start)
                                selectionAnchor = anchor
                                selectionCursor = base + target
                                ic.setSelection(minOf(anchor, base + target), maxOf(anchor, base + target))
                            } else {
                                selectionAnchor = null
                                selectionCursor = null
                                ic.setSelection(base + target, base + target)
                            }
                            true
                        }
                    }
                } else {
                    val before = ic.getTextBeforeCursor(1, 0)
                    if (before.isNullOrEmpty()) {
                        false
                    } else {
                        sendNavKeyEvent(ic, KeyEvent.KEYCODE_DPAD_LEFT, isSelecting, isWord = true)
                        true
                    }
                }
            }
            TextAction.WORD_RIGHT -> {
                val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
                if (extracted != null && extracted.text != null) {
                    val text = extracted.text.toString()
                    val textLen = text.length
                    val base = extracted.startOffset.coerceAtLeast(0)
                    val start = extracted.selectionStart.coerceIn(0, textLen)
                    val end = extracted.selectionEnd.coerceIn(0, textLen)
                    val cur = (if (isSelecting) ((selectionCursor ?: (base + end)) - base) else end).coerceIn(0, textLen)
                    if (cur >= textLen) {
                        false
                    } else {
                        var idx = cur
                        while (idx < textLen && text[idx].isWhitespace()) {
                            idx++
                        }
                        while (idx < textLen && !text[idx].isWhitespace() && !isWordSeparator(text[idx])) {
                            idx++
                        }
                        val target = idx.coerceIn(0, textLen)
                        if (target == cur) {
                            false
                        } else {
                            if (isSelecting) {
                                val anchor = selectionAnchor ?: (base + start)
                                selectionAnchor = anchor
                                selectionCursor = base + target
                                ic.setSelection(minOf(anchor, base + target), maxOf(anchor, base + target))
                            } else {
                                selectionAnchor = null
                                selectionCursor = null
                                ic.setSelection(base + target, base + target)
                            }
                            true
                        }
                    }
                } else {
                    val after = ic.getTextAfterCursor(1, 0)
                    if (after.isNullOrEmpty()) {
                        false
                    } else {
                        sendNavKeyEvent(ic, KeyEvent.KEYCODE_DPAD_RIGHT, isSelecting, isWord = true)
                        true
                    }
                }
            }
            TextAction.LINE_START -> {
                val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
                if (extracted != null && extracted.text != null) {
                    val text = extracted.text.toString()
                    val textLen = text.length
                    val base = extracted.startOffset.coerceAtLeast(0)
                    val start = extracted.selectionStart.coerceIn(0, textLen)
                    val end = extracted.selectionEnd.coerceIn(0, textLen)
                    val cur = (if (isSelecting) ((selectionCursor ?: (base + start)) - base) else start).coerceIn(0, textLen)
                    if (cur <= 0) {
                        false
                    } else {
                        val prevNewline = text.lastIndexOf('\n', (cur - 1).coerceAtLeast(0))
                        val target = if (prevNewline == -1) 0 else (prevNewline + 1).coerceIn(0, textLen)
                        if (target == cur) {
                            false
                        } else {
                            if (isSelecting) {
                                val anchor = selectionAnchor ?: (base + start)
                                selectionAnchor = anchor
                                selectionCursor = base + target
                                ic.setSelection(minOf(anchor, base + target), maxOf(anchor, base + target))
                            } else {
                                selectionAnchor = null
                                selectionCursor = null
                                ic.setSelection(base + target, base + target)
                            }
                            true
                        }
                    }
                } else {
                    val before = ic.getTextBeforeCursor(1, 0)
                    if (before.isNullOrEmpty()) {
                        false
                    } else {
                        sendNavKeyEvent(ic, KeyEvent.KEYCODE_MOVE_HOME, isSelecting)
                        true
                    }
                }
            }
            TextAction.LINE_END -> {
                val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
                if (extracted != null && extracted.text != null) {
                    val text = extracted.text.toString()
                    val textLen = text.length
                    val base = extracted.startOffset.coerceAtLeast(0)
                    val start = extracted.selectionStart.coerceIn(0, textLen)
                    val end = extracted.selectionEnd.coerceIn(0, textLen)
                    val cur = (if (isSelecting) ((selectionCursor ?: (base + end)) - base) else end).coerceIn(0, textLen)
                    if (cur >= textLen) {
                        false
                    } else {
                        val nextNewline = text.indexOf('\n', cur)
                        val target = if (nextNewline == -1) textLen else nextNewline.coerceIn(0, textLen)
                        if (target == cur) {
                            false
                        } else {
                            if (isSelecting) {
                                val anchor = selectionAnchor ?: (base + start)
                                selectionAnchor = anchor
                                selectionCursor = base + target
                                ic.setSelection(minOf(anchor, base + target), maxOf(anchor, base + target))
                            } else {
                                selectionAnchor = null
                                selectionCursor = null
                                ic.setSelection(base + target, base + target)
                            }
                            true
                        }
                    }
                } else {
                    val after = ic.getTextAfterCursor(1, 0)
                    if (after.isNullOrEmpty()) {
                        false
                    } else {
                        sendNavKeyEvent(ic, KeyEvent.KEYCODE_MOVE_END, isSelecting)
                        true
                    }
                }
            }
            TextAction.SELECT -> {
                val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
                if (isSelecting) {
                    // Only enable select mode without selecting any text to the left.
                    if (extracted != null && extracted.text != null) {
                        val base = extracted.startOffset.coerceAtLeast(0)
                        val textLen = extracted.text.length
                        val start = extracted.selectionStart.coerceIn(0, textLen)
                        val end = extracted.selectionEnd.coerceIn(0, textLen)
                        selectionAnchor = base + start
                        selectionCursor = base + end
                    } else {
                        selectionAnchor = null
                        selectionCursor = null
                    }
                } else {
                    selectionAnchor = null
                    selectionCursor = null
                    if (extracted != null && extracted.text != null) {
                        val end = extracted.startOffset.coerceAtLeast(0) +
                            extracted.selectionEnd.coerceIn(0, extracted.text.length)
                        ic.setSelection(end, end)
                    } else {
                        sendNavKeyEvent(ic, KeyEvent.KEYCODE_DPAD_RIGHT, false)
                    }
                }
                true
            }
            TextAction.SELECT_ALL -> {
                ic.performContextMenuAction(android.R.id.selectAll)
                // Anchor at selection start, cursor at end: nulling both
                // made Left/Right after Select-all dead (anchor re-derived
                // as the edge being moved).
                val ext = ic.getExtractedText(ExtractedTextRequest(), 0)
                if (ext != null && ext.text != null) {
                    val base = ext.startOffset.coerceAtLeast(0)
                    val textLen = ext.text.length
                    selectionAnchor = base + ext.selectionStart.coerceIn(0, textLen)
                    selectionCursor = base + ext.selectionEnd.coerceIn(0, textLen)
                } else {
                    selectionAnchor = null
                    selectionCursor = null
                }
                true
            }
            TextAction.CUT -> {
                selectionAnchor = null
                selectionCursor = null
                finishComposing()
                if (clipboardManager.captureSuppressed) {
                    // Password/incognito: never read the text ourselves or
                    // write it to the system clipboard (that bypassed the
                    // editor's copy protection and leaked the secret into
                    // clipboard history). Let the editor decide.
                    ic.performContextMenuAction(android.R.id.cut)
                    return true
                }
                val selected = ic.getSelectedText(0)?.toString()
                if (!selected.isNullOrEmpty()) {
                    val copiedEntry = clipboardManager.addClip(selected)
                    try {
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("text", selected).apply {
                            // OTP/API-key: flag sensitive or Android's
                            // clipboard preview shows the full secret.
                            if (copiedEntry?.isSensitive == true || copiedEntry?.isOtp == true) {
                                description.extras = android.os.PersistableBundle().apply {
                                    putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
                                }
                            }
                        })
                    } catch (_: Exception) {}
                    ic.performContextMenuAction(android.R.id.cut)
                } else {
                    // If not selected explicitly, select all text then cut
                    val before = ic.getTextBeforeCursor(100000, 0)?.toString() ?: ""
                    val after = ic.getTextAfterCursor(100000, 0)?.toString() ?: ""
                    val fullText = before + after
                    if (fullText.isNotEmpty()) {
                        val copiedEntry = clipboardManager.addClip(fullText)
                        try {
                            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("text", fullText).apply {
                            // OTP/API-key: flag sensitive or Android's
                            // clipboard preview shows the full secret.
                            if (copiedEntry?.isSensitive == true || copiedEntry?.isOtp == true) {
                                description.extras = android.os.PersistableBundle().apply {
                                    putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
                                }
                            }
                        })
                        } catch (_: Exception) {}
                        ic.performContextMenuAction(android.R.id.selectAll)
                        ic.performContextMenuAction(android.R.id.cut)
                    }
                }
                serviceScope.launch {
                    delay(80)
                    clipboardManager.syncFromSystemClipboard(this@KiebordService, forceNotify = true)
                }
                true
            }
            TextAction.COPY -> {
                selectionAnchor = null
                selectionCursor = null
                finishComposing()
                if (clipboardManager.captureSuppressed) {
                    ic.performContextMenuAction(android.R.id.copy)
                    return true
                }
                val selected = ic.getSelectedText(0)?.toString()
                if (!selected.isNullOrEmpty()) {
                    val copiedEntry = clipboardManager.addClip(selected)
                    try {
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("text", selected).apply {
                            // OTP/API-key: flag sensitive or Android's
                            // clipboard preview shows the full secret.
                            if (copiedEntry?.isSensitive == true || copiedEntry?.isOtp == true) {
                                description.extras = android.os.PersistableBundle().apply {
                                    putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
                                }
                            }
                        })
                    } catch (_: Exception) {}
                    ic.performContextMenuAction(android.R.id.copy)
                } else {
                    // If not selected explicitly, select all text then copy
                    val before = ic.getTextBeforeCursor(100000, 0)?.toString() ?: ""
                    val after = ic.getTextAfterCursor(100000, 0)?.toString() ?: ""
                    val fullText = before + after
                    if (fullText.isNotEmpty()) {
                        val originalCursor = before.length
                        val copiedEntry = clipboardManager.addClip(fullText)
                        try {
                            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("text", fullText).apply {
                            // OTP/API-key: flag sensitive or Android's
                            // clipboard preview shows the full secret.
                            if (copiedEntry?.isSensitive == true || copiedEntry?.isOtp == true) {
                                description.extras = android.os.PersistableBundle().apply {
                                    putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
                                }
                            }
                        })
                        } catch (_: Exception) {}
                        ic.performContextMenuAction(android.R.id.selectAll)
                        ic.performContextMenuAction(android.R.id.copy)
                        // Unselect text after copying by restoring cursor position
                        ic.setSelection(originalCursor, originalCursor)
                        serviceScope.launch {
                            delay(40)
                            ic.setSelection(originalCursor, originalCursor)
                        }
                    }
                }
                serviceScope.launch {
                    delay(80)
                    clipboardManager.syncFromSystemClipboard(this@KiebordService, forceNotify = true)
                }
                true
            }
            TextAction.PASTE -> {
                selectionAnchor = null
                selectionCursor = null
                finishComposing()
                lastGestureCommittedWord = ""
                // Expired OTP still on the system clipboard must be
                // purged BEFORE paste reads it (sync clears it).
                val sysTextBeforePurge =
                    (getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)
                        ?.primaryClip?.let { data ->
                            (0 until data.itemCount).firstNotNullOfOrNull { i ->
                                data.getItemAt(i)?.text?.toString()
                                    ?.takeIf { it.isNotEmpty() }
                            }
                        }
                val purgedTexts = clipboardManager.purgeExpiredClips()
                clipboardManager.syncFromSystemClipboard(this)
                // Text items only: coerceToText turned an image/screenshot
                // clip into a literal "content://..." paste. No text item
                // falls through to the editor's own paste below.
                val sysClipData = (getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)
                    ?.primaryClip
                val sysClip = sysClipData?.let { data ->
                    (0 until data.itemCount).firstNotNullOfOrNull { i ->
                        data.getItemAt(i)?.text?.toString()?.takeIf { it.isNotEmpty() }
                    }
                }
                // History fallback only when there is no system clip at
                // all; an image clip must reach the editor's own paste.
                // The system clip was an expired OTP/auto-delete
                // clip and purge just cleared it: paste NOTHING.
                // Falling back pasted the previous history clip,
                // and the editor's own paste is equally wrong.
                val purgedSystemClip = sysTextBeforePurge != null &&
                    sysTextBeforePurge.trim() in purgedTexts &&
                    sysClip == null
                val textToPaste = sysClip ?: if (!purgedSystemClip &&
                    (sysClipData == null || sysClipData.itemCount == 0)
                ) clipboardManager.clips.firstOrNull()?.text else null
                if (purgedSystemClip) {
                    finishComposing()
                } else if (!textToPaste.isNullOrEmpty()) {
                    ic.commitText(textToPaste, 1)
                    finishComposing()
                } else {
                    ic.performContextMenuAction(android.R.id.paste)
                    finishComposing()
                }
                updateSuggestions()
                true
            }
            TextAction.UNDO -> {
                selectionAnchor = null
                selectionCursor = null
                if (!performHistoryUndo()) {
                    ic.performContextMenuAction(android.R.id.undo)
                }
                true
            }
            TextAction.REDO -> {
                selectionAnchor = null
                selectionCursor = null
                if (!performHistoryRedo()) {
                    ic.performContextMenuAction(android.R.id.redo)
                }
                true
            }
            TextAction.DELETE_BACKWARD -> {
                selectionAnchor = null
                selectionCursor = null
                val selected = ic.getSelectedText(0)
                if (!selected.isNullOrEmpty()) {
                    ic.commitText("", 1)
                } else {
                    val textBefore = ic.getTextBeforeCursor(16, 0)
                    val deleteLen = if (!textBefore.isNullOrEmpty()) EmojiSearchCatalog.getDeleteLengthBeforeCursor(textBefore) else 1
                    ic.deleteSurroundingText(deleteLen, 0)
                }
                true
            }
            TextAction.DELETE_FORWARD -> {
                selectionAnchor = null
                selectionCursor = null
                val selected = ic.getSelectedText(0)
                if (!selected.isNullOrEmpty()) {
                    ic.commitText("", 1)
                } else {
                    ic.deleteSurroundingText(0, 1)
                }
                true
            }
            TextAction.ENTER -> {
                selectionAnchor = null
                selectionCursor = null
                val visual = ActionKeyResolver.resolve(currentInputEditorInfo, shiftState, manualShiftOneShot)
                if (visual.isAction) {
                    val handled = ic.performEditorAction(visual.actionId)
                    if (!handled && visual.actionId == EditorInfo.IME_ACTION_UNSPECIFIED) {
                        sendKeyChar('\n')
                    }
                } else {
                    sendKeyChar('\n')
                    if (manualShiftOneShot && shiftState == ShiftState.ONE_SHOT) {
                        shiftState = ShiftState.UNSHIFTED; manualShiftOneShot = false
                    }
                    if (!rearmCapCharactersShift() &&
                        shouldAutoCapitalize() && shiftState == ShiftState.UNSHIFTED) {
                        shiftState = ShiftState.ONE_SHOT; manualShiftOneShot = false
                    }
                }
                true
            }
            TextAction.NEW_LINE -> {
                selectionAnchor = null
                selectionCursor = null
                finishComposing()
                sendKeyChar('\n')
                if (manualShiftOneShot && shiftState == ShiftState.ONE_SHOT) {
                    shiftState = ShiftState.UNSHIFTED; manualShiftOneShot = false
                }
                if (!rearmCapCharactersShift() &&
                    shouldAutoCapitalize() && shiftState == ShiftState.UNSHIFTED) {
                    shiftState = ShiftState.ONE_SHOT; manualShiftOneShot = false
                }
                true
            }
        }
        if (isCursorMoveOnly) {
            if (moved && !isSpacebarTrackpadActive) {
                val recomposeSession = inputSessionId
                val recomposeLayout = activeLayout.id
                cursorMoveRecomposeJob?.cancel()
                cursorMoveRecomposeJob = serviceScope.launch {
                    delay(300L)
                    if (recomposeSession != inputSessionId ||
                        recomposeLayout != activeLayout.id
                    ) return@launch
                    suppressRecomposeUntilMs = 0L
                    val currentIc = currentInputConnection ?: return@launch
                    val info = currentEditorInfoState ?: currentInputEditorInfo
                    val isPassOrPin = InputModeResolver.isPasswordField(info) ||
                            InputModeResolver.isDirectCommit(info) ||
                            PredefinedLayouts.isNumberLayout(activeLayout.id)
                    if (!isPassOrPin && lastKnownSelStart >= 0 && lastKnownSelStart == lastKnownSelEnd) {
                        val recomposed = recomposeWordAtCursor(currentIc, lastKnownSelStart, lastKnownSelEnd)
                        if (shiftState != ShiftState.CAPS_LOCK) {
                            updateAutoCapitalizationState()
                        }
                        updateSuggestions(knownNotInWord = !recomposed)
                    }
                }
            }
        } else {
            updateSuggestions()
        }
        return moved
    }

    private fun isPrecedingWordDelimiter(c: Char): Boolean {
        return c.isWhitespace() || when (c) {
            ',', '.', ';', ':', '!', '?', '"', '\'', '(', ')', '[', ']', '{', '}' -> true
            else -> false
        }
    }

    private fun lastToken(s: String): String {
        var end = s.length
        while (end > 0 && isPrecedingWordDelimiter(s[end - 1])) {
            end--
        }
        if (end == 0) return ""
        var start = end
        while (start > 0 && !isPrecedingWordDelimiter(s[start - 1])) {
            start--
        }
        return s.substring(start, end)
    }

    private fun secondToLastToken(s: String): String {
        var end = s.length
        while (end > 0 && isPrecedingWordDelimiter(s[end - 1])) {
            end--
        }
        while (end > 0 && !isPrecedingWordDelimiter(s[end - 1])) {
            end--
        }
        while (end > 0 && isPrecedingWordDelimiter(s[end - 1])) {
            end--
        }
        if (end == 0) return ""
        var start = end
        while (start > 0 && !isPrecedingWordDelimiter(s[start - 1])) {
            start--
        }
        return s.substring(start, end)
    }

    private fun getPrecedingWord(excludeComposing: Boolean = false): String {
        val ic = currentInputConnection ?: return ""
        val text = ic.getTextBeforeCursor(100, 0)?.toString() ?: return ""
        if (text.isEmpty()) return ""

        val translitMgr = getTransliterationManager()
        val isCurrentlyComposing = translitMgr.isComposing || composingBuffer.isNotEmpty()

        val textToProcess = if (excludeComposing && isCurrentlyComposing) {
            val composing = when {
                translitMgr.isComposing -> translitMgr.currentTransliteration
                composingBuffer.isNotEmpty() -> composingBuffer.toString()
                else -> ""
            }
            val raw = if (translitMgr.isComposing) translitMgr.currentRawInput else ""

            when {
                composing.isNotEmpty() && text.endsWith(composing) -> text.dropLast(composing.length)
                composing.isNotEmpty() && text.trimEnd().endsWith(composing) -> text.trimEnd().dropLast(composing.length)
                raw.isNotEmpty() && text.endsWith(raw) -> text.dropLast(raw.length)
                raw.isNotEmpty() && text.trimEnd().endsWith(raw) -> text.trimEnd().dropLast(raw.length)
                else -> return secondToLastToken(text)
            }
        } else {
            text
        }

        return lastToken(textToProcess)
    }

    private fun handleCandidateSelect(candidate: SuggestionCandidate) {
        captureEdit { handleCandidateSelectInternal(candidate) }
    }

    private fun handleCandidateSelectInternal(candidate: SuggestionCandidate) {
        // Defensive: a stale suggestion must never commit into a
        // password/direct-commit field.
        val selectEditorInfo = currentEditorInfoState ?: currentInputEditorInfo
        if (InputModeResolver.isPasswordField(selectEditorInfo) ||
            InputModeResolver.isDirectCommit(selectEditorInfo)) {
            activeSuggestions = emptyList()
            rawNextWordPredictions = emptyList()
            nextWordManualShiftActive = false
            return
        }
        // A candidate produced by the previous layout must not
        // commit cross-script after a switch. Learned/personal get
        // no bypass: a word learned on Bangla/Turkish/Arabic stayed
        // tappable on English/math/symbols and committed there.
        // Only the exact raw input the user just typed is exempt.
        if (candidate.text.trim() != candidate.rawInput &&
            isCrossScriptCandidate(activeLayout.id, candidate.text.trim())
        ) {
            clearLayoutBoundSuggestionState()
            updateSuggestions()
            return
        }
        performKeyFeedback()
        if (PredefinedLayouts.isBornoEasy(activeLayout.id)) {
            isBornoEasyKarMode = false
            bornoEasyTypedCluster = ""
        }
        val ic = currentInputConnection ?: return
        val candidateText = candidate.text.trim()
        val activeLang = activeLayout.language.ifEmpty {
            if (activeLayout.id.startsWith("bn")) "bn"
            else if (activeLayout.id.startsWith("en")) "en"
            else activeLayout.id.substringBefore('_')
        }
        val prefAutoSpaceEnabled = preferencesState.isAutoSpaceAfterSuggestionEnabled(activeLang)
        val remainingInComposing = if (composingBuffer.isNotEmpty()) {
            (composingBuffer.length - composingCursorOffset.coerceIn(0, composingBuffer.length)).coerceAtLeast(0)
        } else 0
        val rawAfterCursor = ic.getTextAfterCursor(remainingInComposing + 1, 0)
        val textAfterWord = if (composingBuffer.isNotEmpty()) {
            ComposingWordUtils.textAfterComposingWord(rawAfterCursor, composingBuffer.length, composingCursorOffset)
        } else {
            rawAfterCursor
        }
        val shouldInsertSpace = AutoSpaceUtils.shouldAutoSpaceAfterSuggestion(
            isPreferenceEnabled = prefAutoSpaceEnabled,
            layoutNoAutoSpace = activeLayout.noAutoSpace || primaryAlphaLayout.noAutoSpace,
            candidateText = candidateText,
            textAfterCursor = textAfterWord
        )
        val textToCommit = if (shouldInsertSpace) "$candidateText " else candidateText

        if (EmojiSearchCatalog.isEmoji(candidateText)) {
            val translitMgr = getTransliterationManager()
            if (translitMgr.isComposing) {
                translitMgr.commitCustom(textToCommit)
            } else {
                ic.commitText(textToCommit, 1)
                clearComposingState()
            }
            serviceScope.launch { preferencesRepo.recordRecentEmoji(candidateText) }
            if (shiftState == ShiftState.ONE_SHOT) {
                shiftState = ShiftState.UNSHIFTED
            }
            if (shouldInsertSpace) {
                lastSpaceTapTime = 0L
                lastAutoSpacePunctuationTime = SystemClock.uptimeMillis()
            }
            updateSuggestions()
            return
        }

        if (isGestureAlternativeActive && lastGestureCommittedWord.isNotEmpty()) {
            val prevWord = getPrecedingWord(excludeComposing = true)
            if (canLearnFromCurrentEditor() && preferencesState.learnedWordsEnabled && candidateText.length >= UserDictionaryRepository.MIN_LEARN_LENGTH) {
                repeat(3) {
                    userDictionaryRepo.recordWord(candidateText, prevWord, isGesture = true)
                }
            }
            // Only replace the gesture word if it is still there;
            // stale state just commits the alternative at the cursor.
            deleteGestureWordIfStillBeforeCursor(ic)
            ic.commitText(textToCommit, 1)
            if (shouldInsertSpace) {
                lastSpaceTapTime = 0L
                lastAutoSpacePunctuationTime = SystemClock.uptimeMillis()
            }
            updateSuggestions()
            return
        }

        if (canLearnFromCurrentEditor() && preferencesState.learnedWordsEnabled && candidateText.length >= UserDictionaryRepository.MIN_LEARN_LENGTH) {
            val prevWord = getPrecedingWord(excludeComposing = true)
            userDictionaryRepo.recordWord(candidateText, prevWord)
        }
        val translitMgr = getTransliterationManager()
        if (canLearnFromCurrentEditor() &&
            preferencesState.bornoRememberSuggestionChoice &&
            activeLayout.id == KiebordPreferences.LAYOUT_BN_BORNO &&
            translitMgr.isComposing
        ) {
            val raw = translitMgr.currentRawInput.trim()
            if (raw.length > BornoSuggestionChoiceRepository.MIN_RAW_LENGTH && candidateText.isNotEmpty() && candidateText != raw) {
                bornoSuggestionChoiceRepo.recordChoice(raw, candidateText)
            }
        }
        if (translitMgr.isComposing) {
            if (prefAutoSpaceEnabled) {
                translitMgr.commitCustom(textToCommit)
            } else {
                translitMgr.setCustomComposing(candidateText)
            }
        } else if (composingBuffer.isNotEmpty()) {
            if (prefAutoSpaceEnabled) {
                ic.commitText(textToCommit, 1)
                clearComposingState()
            } else {
                composingBuffer.clear()
                composingBuffer.append(candidateText)
                composingCursorOffset = composingBuffer.length
                ic.setComposingText(composingBuffer.toString(), 1)
            }
        } else {
            if (prefAutoSpaceEnabled) {
                ic.commitText(textToCommit, 1)
            } else {
                composingBuffer.clear()
                composingBuffer.append(candidateText)
                composingCursorOffset = composingBuffer.length
                ic.setComposingText(composingBuffer.toString(), 1)
            }
        }
        if (shiftState == ShiftState.ONE_SHOT) {
            shiftState = ShiftState.UNSHIFTED
        }
        if (shouldInsertSpace) {
            lastSpaceTapTime = 0L
            lastAutoSpacePunctuationTime = SystemClock.uptimeMillis()
        }
        updateSuggestions()
    }

    private fun isBengaliChar(c: Char): Boolean = c in '\u0980'..'\u09FF'
    private fun isBengaliOrModifier(text: String): Boolean =
        text.isNotEmpty() && text.all { c -> isBengaliChar(c) || c == '\u200C' || c == '\u200D' }
    private fun isLatinChar(c: Char): Boolean = (c in 'a'..'z') || (c in 'A'..'Z')

    private fun containsBengaliText(text: String): Boolean = text.any { isBengaliChar(it) }
    private fun containsLatinText(text: String): Boolean = text.any { isLatinChar(it) }

    private fun isBanglaLayout(layout: com.codepotro.borno.common.model.KeyboardLayoutDef = activeLayout): Boolean {
        return layout.language == "bn" || layout.id.startsWith("bn")
    }

    private fun isEnglishLayout(layout: com.codepotro.borno.common.model.KeyboardLayoutDef = activeLayout): Boolean {
        if (isBanglaLayout(layout)) return false
        return layout.language == "en" || layout.id.startsWith("en") || layout.gestureMode.equals("qwerty", ignoreCase = true)
    }

    private fun getGestureLanguage(layout: com.codepotro.borno.common.model.KeyboardLayoutDef = activeLayout): String {
        val gestureModel = layout.gestureMode?.trim()?.lowercase()?.takeIf {
            it.isNotEmpty() && it != "qwerty" && it != "spatial" && it != "direct"
        }
        return gestureModel ?: when {
            isBanglaLayout(layout) -> layout.id
            layout.language.isNotEmpty() -> layout.language
            else -> "en"
        }
    }

    private fun isQwertyBasedLayout(layoutId: String): Boolean {
        val layout = if (layoutId == activeLayout.id) activeLayout else layoutRepo.getCachedLayout(layoutId)
        return layout?.isQwertyBased()
            ?: (layoutId == "en_qwerty" || layoutId == "bn_borno" || layoutId == "bn_avro")
    }

    internal fun formatSuggestionCandidateCase(
        word: String,
        typedPrefix: String,
        currentShiftState: ShiftState = shiftState
    ): String = com.codepotro.borno.feature.ime.action.SuggestionCasingUtils.formatCandidate(word, typedPrefix, currentShiftState)

    private data class LanguageSuggestionConfig(
        val dictLang: String,
        val cleanPrefix: (String) -> String = { it },
        val isValidCandidate: (String) -> Boolean = { true }
    )

    private fun resolveSuggestionConfig(layout: com.codepotro.borno.common.model.KeyboardLayoutDef): LanguageSuggestionConfig {
        val lang = when {
            isBanglaLayout(layout) -> "bn"
            layout.language.isNotEmpty() -> layout.language.lowercase()
            layout.id.startsWith("bn") -> "bn"
            layout.id.startsWith("en") -> "en"
            else -> "en"
        }
        val pack = languagePackRepo.getPackForLayout(layout.id)
        val dictFile = pack?.let { languagePackRepo.getDictionaryFile(it.id) }
        if (dictFile != null && dictFile.exists()) {
            NativeEngine.ensureInitializedFromPath(pack.language, dictFile.absolutePath)
        }
        return when (lang) {
            "bn" -> LanguageSuggestionConfig(
                dictLang = "bn",
                cleanPrefix = { BengaliBstiEngine.cleanPending(it) },
                isValidCandidate = { !containsLatinText(it) }
            )
            "en" -> LanguageSuggestionConfig(
                dictLang = "en",
                cleanPrefix = { it },
                isValidCandidate = { !containsBengaliText(it) }
            )
            else -> LanguageSuggestionConfig(
                dictLang = lang,
                cleanPrefix = { it },
                // tr/ar/math/custom: dictionary words from another
                // script are stale, not candidates for this layout.
                isValidCandidate = {
                    !isCrossScriptCandidate(layout.id, it.trim())
                }
            )
        }
    }

    private fun filterCandidatesForLayout(candidates: List<SuggestionCandidate>): List<SuggestionCandidate> {
        if (candidates.isEmpty()) return emptyList()
        val isBangla = isBanglaLayout()
        val isEnglish = isEnglishLayout()
        return candidates.filter { cand ->
            val text = cand.text
            // Learned/personal candidates are filtered like any
            // other (all layouts incl. tr/ar/math/symbols): the
            // isLearned bypass let cross-script words through.
            if (cand.rawInput != null && cand.text == cand.rawInput &&
                !isCrossScriptCandidate(activeLayout.id, text.trim())
            ) {
                true
            } else if (isCrossScriptCandidate(activeLayout.id, text.trim())) {
                false
            } else {
                when {
                    isBangla -> !containsLatinText(text)
                    isEnglish -> !containsBengaliText(text)
                    else -> true
                }
            }
        }
    }

    private fun filterAndMarkCandidates(candidates: List<SuggestionCandidate>): List<SuggestionCandidate> {
        val filtered = filterCandidatesForLayout(candidates)
        if (filtered.isEmpty()) return emptyList()
        val marked = markLearnedCandidates(filtered)
        val hasExplicitPrimary = marked.any { it.isPrimary }
        return if (hasExplicitPrimary) {
            marked
        } else {
            marked.mapIndexed { idx, cand ->
                if (cand.isPrimary != (idx == 0)) cand.copy(isPrimary = (idx == 0)) else cand
            }
        }
    }

    private var gestureCommitJob: kotlinx.coroutines.Job? = null

    private fun handleGestureCommit(
        trail: List<androidx.compose.ui.geometry.Offset>,
        centroids: List<KeyCentroid>,
        keyWidthPx: Float
    ) {
        val editorInfo = currentEditorInfoState ?: currentInputEditorInfo
        if (!preferencesState.gestureTypingEnabled || !activeLayout.isQwertyBased() ||
            InputModeResolver.isDirectCommit(editorInfo) || InputModeResolver.isPasswordField(editorInfo)) return
        if (trail.size < 2 || centroids.isEmpty()) return

        gestureCommitJob?.cancel()
        val gestureSession = inputSessionId
        val gestureLayoutId = activeLayout.id
        val gestureSelStart = lastKnownSelStart
        val gestureSelEnd = lastKnownSelEnd
        gestureCommitJob = serviceScope.launch(kotlinx.coroutines.Dispatchers.Default) {
            val lang = getGestureLanguage(activeLayout)
            val learnedWords = if (preferencesState.learnedWordsEnabled &&
                !InputModeResolver.isIncognitoMode(editorInfo)) {
                val all = userDictionaryRepo.getLearnedGestureWords(20)
                if (isBanglaLayout()) {
                    all.filter { !containsLatinText(it) }
                } else {
                    all.filter { !containsBengaliText(it) }
                }
            } else emptyList()

            val rawCandidates = gestureDecoder.decodeGesture(trail, centroids, keyWidthPx, lang, learnedWords)
            val candidates = filterCandidatesForLayout(rawCandidates)

            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                // Decode is async: if the user switched field/app (incl.
                // into a password field) or moved the cursor meanwhile,
                // the word must not land in the new place.
                val nowInfo = currentEditorInfoState ?: currentInputEditorInfo
                val stillSamePlace = gestureSession == inputSessionId &&
                    gestureLayoutId == activeLayout.id &&
                    preferencesState.gestureTypingEnabled &&
                    gestureSelStart == lastKnownSelStart && gestureSelEnd == lastKnownSelEnd &&
                    !InputModeResolver.isPasswordField(nowInfo) &&
                    !InputModeResolver.isDirectCommit(nowInfo)
                if (stillSamePlace && candidates.isNotEmpty()) {
                    // Gesture words must follow Shift/auto-cap like typed
                    // suggestions, and a tap-typed composing prefix is the
                    // start of this same word, not a separate word.
                    val translitMgr = getTransliterationManager()
                    val composingPrefix = when {
                        composingBuffer.isNotEmpty() -> composingBuffer.toString()
                        translitMgr.isComposing -> translitMgr.currentRawInput
                        else -> ""
                    }
                    val casedCandidates = candidates.map { cand ->
                        cand.copy(
                            text = com.codepotro.borno.feature.ime.action.SuggestionCasingUtils
                                .formatCandidate(cand.text.trim(), composingPrefix, shiftState)
                        )
                    }
                    val primary = casedCandidates.first()
                    val primaryText = primary.text.trim()
                    val activeLang = activeLayout.language.ifEmpty {
                        if (activeLayout.id.startsWith("bn")) "bn"
                        else if (activeLayout.id.startsWith("en")) "en"
                        else activeLayout.id.substringBefore('_')
                    }
                    val ic = currentInputConnection
                    val shouldInsertSpace = AutoSpaceUtils.shouldAutoSpaceAfterSuggestion(
                        isPreferenceEnabled = preferencesState.isAutoSpaceAfterSuggestionEnabled(activeLang),
                        layoutNoAutoSpace = activeLayout.noAutoSpace || primaryAlphaLayout.noAutoSpace,
                        candidateText = primaryText,
                        textAfterCursor = ic?.getTextAfterCursor(1, 0)
                    )
                    val textToCommit = if (shouldInsertSpace) "$primaryText " else primaryText
                    if (canLearnFromCurrentEditor() && preferencesState.learnedWordsEnabled && primaryText.length >= UserDictionaryRepository.MIN_LEARN_LENGTH) {
                        val prevWord = getPrecedingWord(excludeComposing = true)
                        userDictionaryRepo.recordWord(primaryText, prevWord, isGesture = true)
                    }
                    // Do NOT finishComposing() first: that commits the
                    // tap-typed prefix as its own word ("hel" + swipe
                    // "hello" -> "helhello"). commitText replaces the
                    // composing region, so just drop our composing state.
                    if (translitMgr.isComposing) translitMgr.reset()
                    if (composingBuffer.isNotEmpty()) clearComposingState()
                    lastGestureCommittedWord = textToCommit
                    isGestureAlternativeActive = preferencesState.suggestionsEnabled
                    captureEdit { ic?.commitText(textToCommit, 1) }
                    if (shiftState == ShiftState.ONE_SHOT) {
                        shiftState = ShiftState.UNSHIFTED
                    }
                    if (shouldInsertSpace) {
                        lastSpaceTapTime = 0L
                        lastAutoSpacePunctuationTime = SystemClock.uptimeMillis()
                    }

                    // Suggestion strip off: commit the word only, do
                    // not resurrect the alternatives strip.
                    activeSuggestions = if (preferencesState.suggestionsEnabled) {
                        filterAndMarkCandidates(casedCandidates.take(12))
                    } else {
                        emptyList()
                    }
                }
            }
        }
    }

    private fun predictLiveGestureCandidate(
        trail: List<androidx.compose.ui.geometry.Offset>,
        centroids: List<KeyCentroid>,
        keyWidthPx: Float
    ): String? {
        if (!preferencesState.gestureTypingEnabled || !activeLayout.isQwertyBased()) return null
        if (trail.size < 4 || centroids.isEmpty()) return null
        val lang = getGestureLanguage(activeLayout)
        val rawCandidates = gestureDecoder.decodeGesture(trail, centroids, keyWidthPx, lang, emptyList())
        val candidates = filterCandidatesForLayout(rawCandidates)
        return candidates.firstOrNull()?.text?.trim()
    }

    private fun markLearnedCandidates(candidates: List<SuggestionCandidate>): List<SuggestionCandidate> {
        val personalized = !InputModeResolver.isIncognitoMode(currentEditorInfoState ?: currentInputEditorInfo)
        val checkLearnedWords = personalized && preferencesState.learnedWordsEnabled
        val checkBornoChoices = personalized && preferencesState.bornoRememberSuggestionChoice && activeLayout.id == KiebordPreferences.LAYOUT_BN_BORNO
        if (!checkLearnedWords && !checkBornoChoices) return candidates

        return candidates.map { cand ->
            if (cand.isLearned) cand else {
                val isLearnedInDict = checkLearnedWords && userDictionaryRepo.isLearned(cand.text)
                val isLearnedInChoice = checkBornoChoices && bornoSuggestionChoiceRepo.isChoiceWord(cand.text)
                cand.copy(isLearned = isLearnedInDict || isLearnedInChoice)
            }
        }
    }

    private fun hasDoubleOrGreaterSpacing(): Boolean {
        val ic = currentInputConnection ?: return false
        val textBefore = ic.getTextBeforeCursor(40, 0)?.toString() ?: return false
        val trailingWhitespace = textBefore.takeLastWhile { it.isWhitespace() }
        if (trailingWhitespace.length >= 2 || trailingWhitespace.contains('\n')) return true
        val nonWhitespace = textBefore.dropLast(trailingWhitespace.length)
        if (nonWhitespace.isNotEmpty() && isSentenceTerminatorChar(nonWhitespace.last())) {
            return true
        }
        return false
    }

    private fun refreshNextWordSuggestionCasing() {
        if (rawNextWordPredictions.isEmpty() || !activeLayout.hasShiftKey()) return
        val editorInfo = currentEditorInfoState ?: currentInputEditorInfo
        if (!preferencesState.suggestionsEnabled ||
            InputModeResolver.isPasswordField(editorInfo) ||
            InputModeResolver.isDirectCommit(editorInfo) ||
            InputModeResolver.shouldSuppressSuggestions(editorInfo)) {
            rawNextWordPredictions = emptyList()
            nextWordManualShiftActive = false
            activeSuggestions = emptyList()
            return
        }
        val formattedMerged = rawNextWordPredictions.map {
            com.codepotro.borno.feature.ime.action.SuggestionCasingUtils.formatNextWordCandidate(
                word = it,
                shiftState = shiftState,
                forceLowercaseWhenUnshifted = nextWordManualShiftActive
            )
        }.distinct()
        activeSuggestions = filterAndMarkCandidates(formattedMerged.mapIndexed { idx, word ->
            SuggestionCandidate(text = word, isPrimary = idx == 0)
        })
    }

    private fun updateSuggestions(knownNotInWord: Boolean = false) {
        val editorInfo = currentEditorInfoState ?: currentInputEditorInfo
        // Incognito / IME_FLAG_NO_PERSONALIZED_LEARNING: learning was
        // already blocked, but personal shortcuts, remembered choices
        // and learned completions/next-words were still SHOWN there.
        // Plain dictionary/transliteration candidates stay.
        val personalized = !InputModeResolver.isIncognitoMode(editorInfo)
        if (!preferencesState.suggestionsEnabled || activeLayout.noSuggestions || primaryAlphaLayout.noSuggestions ||
            !NativeEngine.isAvailable() || isSymbolsMode || PredefinedLayouts.isNumberLayout(activeLayout.id) ||
            InputModeResolver.isPasswordField(editorInfo) ||
            InputModeResolver.isDirectCommit(editorInfo) ||
            InputModeResolver.shouldSuppressSuggestions(editorInfo)) {
            rawNextWordPredictions = emptyList()
            nextWordManualShiftActive = false
            activeSuggestions = emptyList()
            return
        }

        if (isGestureAlternativeActive && lastGestureCommittedWord.isNotEmpty()) {
            rawNextWordPredictions = emptyList()
            nextWordManualShiftActive = false
            return
        }

        if (isTransliterationLayout()) {
            rawNextWordPredictions = emptyList()
            nextWordManualShiftActive = false
            val translitMgr = getTransliterationManager()
            if (translitMgr.isComposing) {
                val raw = translitMgr.currentRawInput
                val translit = translitMgr.currentTransliteration
                val primaryWord = if (translit.isNotEmpty() && !containsLatinText(translit)) {
                    translit
                } else ""

                val list = mutableListOf<SuggestionCandidate>()

                val personalShortcuts = if (personalized && raw.isNotBlank()) {
                    personalDictionaryRepo.getShortcutMatches(raw, "bn")
                } else emptyList()

                if (personalShortcuts.isNotEmpty()) {
                    for (entry in personalShortcuts) {
                        if (list.none { it.text == entry.word }) {
                            list.add(SuggestionCandidate(text = entry.word, isPrimary = list.isEmpty(), rawInput = raw, isLearned = true))
                        }
                    }
                    if (list.none { it.text == raw }) {
                        list.add(SuggestionCandidate(text = raw, isPrimary = false, rawInput = raw))
                    }
                } else {
                    if (preferencesState.bengaliShowRawInputCandidate && raw.isNotBlank()) {
                        list.add(SuggestionCandidate(text = raw, isPrimary = false, rawInput = raw))
                    }
                }

                val isBornoRememberedChoice = personalized && preferencesState.bornoRememberSuggestionChoice &&
                        activeLayout.id == KiebordPreferences.LAYOUT_BN_BORNO &&
                        bornoSuggestionChoiceRepo.hasChoice(raw)

                if (primaryWord.isNotEmpty() && list.none { it.text == primaryWord }) {
                    list.add(
                        SuggestionCandidate(
                            text = primaryWord,
                            isPrimary = list.none { it.isPrimary },
                            rawInput = raw,
                            isLearned = isBornoRememberedChoice
                        )
                    )
                }

                if (isBornoRememberedChoice && NativeEngine.isAvailable()) {
                    val defaultTranslit = NativeEngine.transliterate(activeLayout.id, raw)
                    if (defaultTranslit.isNotEmpty() && defaultTranslit != primaryWord && !containsLatinText(defaultTranslit) && list.none { it.text == defaultTranslit }) {
                        list.add(SuggestionCandidate(text = defaultTranslit, isPrimary = false, rawInput = raw))
                    }
                }

                val personalPrefixes = if (!personalized) emptyList() else
                    (if (raw.isNotBlank()) personalDictionaryRepo.getPrefixMatches(raw, "bn", 3) else emptyList()) +
                        (if (primaryWord.isNotEmpty()) personalDictionaryRepo.getPrefixMatches(primaryWord, "bn", 3) else emptyList())
                for (entry in personalPrefixes) {
                    if (list.size < 12 && list.none { it.text == entry.word }) {
                        list.add(SuggestionCandidate(text = entry.word, isPrimary = false, isLearned = true))
                    }
                }

                // 2b. If phonetic auto-correct modified the word, offer literal uncorrected transliteration as alternative candidate
                if (preferencesState.phoneticAutoCorrect && (activeLayout.id == KiebordPreferences.LAYOUT_BN_BORNO || activeLayout.id == KiebordPreferences.LAYOUT_BN_AVRO)) {
                    val literalTranslit = if (NativeEngine.isAvailable()) {
                        NativeEngine.transliterate(activeLayout.id, raw)
                    } else raw
                    if (literalTranslit.isNotEmpty() && literalTranslit != primaryWord && !containsLatinText(literalTranslit)) {
                        list.add(SuggestionCandidate(text = literalTranslit, isPrimary = false, rawInput = raw))
                    }
                }

                val phoneticAlts = if (raw.isNotBlank() && activeLayout.id == KiebordPreferences.LAYOUT_BN_BORNO) {
                    NativeEngine.queryTransliterationAlternatives(activeLayout.id, raw)
                        .filter { it.isNotEmpty() && it != primaryWord && !containsLatinText(it) }
                } else emptyList()

                // 3. User learned words matching primary transliteration prefix or phonetic alternatives
                // Prioritize personalized learned vocabulary immediately after primary transliteration (like in English)
                if (personalized && preferencesState.learnedWordsEnabled) {
                    val learnedCandidates = mutableListOf<String>()

                    // Match completions for primary transliteration prefix (e.g. "আম" -> "আমাদের", "আমার")
                    if (primaryWord.isNotEmpty()) {
                        learnedCandidates.addAll(
                            userDictionaryRepo.getCompletions(primaryWord, 5) { !containsLatinText(it) }
                        )
                    }

                    // Check exact learned matches and prefix completions for phonetic alternatives
                    for (alt in phoneticAlts) {
                        if (userDictionaryRepo.isLearned(alt)) {
                            learnedCandidates.add(alt)
                        }
                        learnedCandidates.addAll(
                            userDictionaryRepo.getCompletions(alt, 2) { !containsLatinText(it) }
                        )
                    }

                    for (w in learnedCandidates.distinct()) {
                        if (w != primaryWord && list.size < 12 && list.none { it.text == w }) {
                            list.add(SuggestionCandidate(text = w, isPrimary = false))
                        }
                    }
                }

                // 4. Phonetic transliteration alternatives for raw Latin input
                val hasComplexKarLower = raw.contains("ou", ignoreCase = true) ||
                        raw.contains("oi", ignoreCase = true) ||
                        (raw.contains("ri") && !raw.contains("rri"))
                for ((idx, alt) in phoneticAlts.withIndex()) {
                    if (list.size < 12 && list.none { it.text == alt }) {
                        val isLearned = personalized && userDictionaryRepo.isLearned(alt)
                        val isDirectComplexKarAlt = hasComplexKarLower && idx == 0
                        val isDictWord = isLearned || isDirectComplexKarAlt || NativeEngine.isDictionaryWord(alt, "bn")
                        if (isDictWord) {
                            list.add(SuggestionCandidate(text = alt, isPrimary = false))
                        }
                    }
                }

                // 5. Dictionary completions from bn.dict matching primary transliteration prefix
                if (primaryWord.isNotEmpty() && list.size < 12) {
                    val dictMatches = if (preferencesState.bengaliSmartPhonetic && activeLayout.id == KiebordPreferences.LAYOUT_BN_BORNO) {
                        NativeEngine.querySuggestions(primaryWord, activeLayout.id, 12)
                    } else {
                        NativeEngine.querySuggestions(primaryWord, "bn_exact", 12)
                    }.filter { it != primaryWord && !containsLatinText(it) }

                    for (match in dictMatches) {
                        if (list.size < 12 && list.none { it.text == match }) {
                            list.add(SuggestionCandidate(text = match, isPrimary = false))
                        }
                    }
                }

                insertEmojiSuggestions(list, raw)
                activeSuggestions = filterAndMarkCandidates(list.take(12))
                return
            } else if (composingBuffer.isEmpty()) {
                val notInWord = if (knownNotInWord) {
                    true
                } else {
                    val ic = currentInputConnection
                    val textBefore = ic?.getTextBeforeCursor(2, 0)?.toString() ?: ""
                    val textAfter = ic?.getTextAfterCursor(2, 0)?.toString() ?: ""
                    ComposingWordUtils.shouldPredictNextWord(textBefore, textAfter, ::isRecomposableWordChar)
                }
                if (!preferencesState.nextWordPrediction ||
                    hasDoubleOrGreaterSpacing() ||
                    !notInWord
                ) {
                    activeSuggestions = emptyList()
                    return
                }
                val prev = getPrecedingWord()
                val learnedNext = if (personalized && preferencesState.learnedWordsEnabled && prev.isNotEmpty()) {
                    userDictionaryRepo.getNextWords(prev, 5) { !containsLatinText(it) }
                } else emptyList()
                val predLang = if (isBanglaLayout(activeLayout)) "bn" else activeLayout.id
                val predictions = if (prev.isNotEmpty()) {
                    NativeEngine.queryNextWords(prev, predLang, 10).filter { !containsLatinText(it) }
                } else emptyList()
                val merged = (learnedNext + predictions).distinct().take(12)
                activeSuggestions = filterAndMarkCandidates(merged.mapIndexed { idx, word ->
                    SuggestionCandidate(text = word, isPrimary = idx == 0)
                })
                return
            }
            // When !translitMgr.isComposing && composingBuffer.isNotEmpty(), fall through
            // to whole-word dictionary suggestions for the re-composed word under the cursor.
        }

        val config = resolveSuggestionConfig(activeLayout)
        val prefix = config.cleanPrefix(composingBuffer.toString())
        if (prefix.isNotEmpty()) {
            rawNextWordPredictions = emptyList()
            nextWordManualShiftActive = false
            val queryPrefix = if (containsLatinText(prefix)) prefix.lowercase() else prefix
            val personalShortcuts = if (personalized) personalDictionaryRepo.getShortcutMatches(prefix, config.dictLang) else emptyList()
            val shortcutWords = personalShortcuts.map { it.word }.distinct()
            val personalPrefixes = if (personalized) personalDictionaryRepo.getPrefixMatches(prefix, config.dictLang, 4) else emptyList()
            val otherPersonalWords = personalPrefixes.map { it.word }.filter { it !in shortcutWords && it != prefix }.distinct()

            val personalWords = (personalShortcuts + personalPrefixes).distinctBy { it.id }.map { it.word }

            val learned = if (personalized && preferencesState.learnedWordsEnabled) {
                val direct = userDictionaryRepo.getCompletions(prefix, 4, config.isValidCandidate)
                val lower = if (containsLatinText(prefix) && prefix != prefix.lowercase()) {
                    userDictionaryRepo.getCompletions(prefix.lowercase(), 4, config.isValidCandidate)
                } else emptyList()
                (direct + lower).distinct()
            } else emptyList()
            val matches = NativeEngine.querySuggestions(queryPrefix, config.dictLang, 12)
                .filter(config.isValidCandidate)

            val rawMergedWords = if (shortcutWords.isNotEmpty()) {
                (shortcutWords + listOf(prefix) + otherPersonalWords + learned + matches).distinct().take(12)
            } else {
                (personalWords + learned + matches).distinct().take(12)
            }

            val mergedWords = rawMergedWords.map { formatSuggestionCandidateCase(it, prefix) }.distinct()

            val candidateList = if (mergedWords.isNotEmpty()) {
                mergedWords.mapIndexed { i, w ->
                    val isPersonal = personalWords.any { it.equals(w, ignoreCase = true) }
                    SuggestionCandidate(
                        text = w,
                        isPrimary = i == 0,
                        rawInput = prefix,
                        isLearned = isPersonal
                    )
                }.toMutableList()
            } else {
                val formattedPrefix = formatSuggestionCandidateCase(prefix, prefix)
                if (config.isValidCandidate(formattedPrefix)) {
                    mutableListOf(SuggestionCandidate(text = formattedPrefix, isPrimary = true))
                } else mutableListOf()
            }

            val isEnglishLayout = config.dictLang == "en" || activeLayout.language == "en" || (!isBanglaLayout(activeLayout) && activeLayout.id.startsWith("en"))
            if (isEnglishLayout) {
                insertEmojiSuggestions(candidateList, prefix)
            }

            activeSuggestions = filterAndMarkCandidates(candidateList)
        } else {
            val notInWord = if (knownNotInWord) {
                true
            } else {
                val ic = currentInputConnection
                val textBefore = ic?.getTextBeforeCursor(2, 0)?.toString() ?: ""
                val textAfter = ic?.getTextAfterCursor(2, 0)?.toString() ?: ""
                ComposingWordUtils.shouldPredictNextWord(textBefore, textAfter, ::isRecomposableWordChar)
            }
            if (!preferencesState.nextWordPrediction ||
                hasDoubleOrGreaterSpacing() ||
                !notInWord
            ) {
                rawNextWordPredictions = emptyList()
                nextWordManualShiftActive = false
                activeSuggestions = emptyList()
                return
            }
            val prev = getPrecedingWord()
            val learnedNext = if (personalized && preferencesState.learnedWordsEnabled && prev.isNotEmpty()) {
                userDictionaryRepo.getNextWords(prev, 5, config.isValidCandidate)
            } else emptyList()
            val predictions = if (prev.isNotEmpty()) {
                NativeEngine.queryNextWords(prev, config.dictLang, 10).filter(config.isValidCandidate)
            } else emptyList()
            val merged = (learnedNext + predictions).distinct().take(12)
            rawNextWordPredictions = merged
            nextWordManualShiftActive = false
            val formattedMerged = if (activeLayout.hasShiftKey()) {
                merged.map {
                    com.codepotro.borno.feature.ime.action.SuggestionCasingUtils.formatNextWordCandidate(
                        word = it,
                        shiftState = shiftState,
                        forceLowercaseWhenUnshifted = false
                    )
                }.distinct()
            } else {
                merged
            }
            activeSuggestions = filterAndMarkCandidates(formattedMerged.mapIndexed { idx, word ->
                SuggestionCandidate(text = word, isPrimary = idx == 0)
            })
        }
    }

    private fun insertEmojiSuggestions(
        candidateList: MutableList<SuggestionCandidate>,
        rawPrefix: String
    ) {
        val isScrollable = preferencesState.suggestionBarMode == KiebordPreferences.SUGGESTION_BAR_MODE_SCROLLABLE
        EmojiSearchCatalog.insertEmojiSuggestions(
            candidateList = candidateList,
            rawPrefix = rawPrefix,
            isScrollable = isScrollable,
            emojiSuggestionsEnabled = preferencesState.emojiSuggestions
        )
    }

    private fun sendNavKeyEvent(
        ic: InputConnection,
        keyCode: Int,
        isSelecting: Boolean,
        isWord: Boolean = false
    ) {
        var meta = 0
        if (isSelecting) {
            meta = meta or KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
        }
        if (isWord) {
            meta = meta or KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
        }
        DirectDeleteHelper.sendVirtualKeyEvent(ic, keyCode, meta, SystemClock.uptimeMillis())
    }
}
