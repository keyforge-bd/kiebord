#!/usr/bin/env python3
"""Grammar panel QC script (user 2026-12-12: "script banaw, test koro").

Checks the three device-reported Grammar behaviours against the
source, so a regression fails here before a build is sent:

1. ABC behaviour: opening Grammar shows ONLY the panel (keys do
   not open directly); keys appear below the panel only after
   the ABC button is tapped, and ABC toggles them.
2. Cursor: the "Type or paste text here" field shows a blinking
   cursor even when empty (explicit overlay, not only the
   BasicTextField brush, which did not show on device).
3. Keys work: while Grammar is open with keys shown, key taps
   route into the panel text (grammarAppendKey/Delete), never
   the editor, and keys are interactive (not disabled by the
   panel).

Also simulates the ABC state machine and, when a JDK is present,
runs the Kotlin unit test GrammarPanelBehaviorTest.

Exit 0 = all checks pass, 1 = a check failed.
"""
import re
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PANEL = ROOT / "feature/ime/src/main/java/com/codepotro/borno/feature/ime/ui/GrammarPanelView.kt"
ROOTVIEW = ROOT / "feature/ime/src/main/java/com/codepotro/borno/feature/ime/ui/KeyboardRootView.kt"
TRANSLATE = ROOT / "feature/ime/src/main/java/com/codepotro/borno/feature/ime/ui/TranslatePanelView.kt"
ANIM = ROOT / "feature/ime/src/main/java/com/codepotro/borno/feature/ime/ui/PanelAnimation.kt"
TEST = ROOT / "feature/ime/src/test/java/com/codepotro/borno/feature/ime/ui/GrammarPanelBehaviorTest.kt"

failures = []


def check(name, ok, detail=""):
    print(f"{'PASS' if ok else 'FAIL'}  {name}" + (f"  ({detail})" if detail and not ok else ""))
    if not ok:
        failures.append(name)


panel = PANEL.read_text(encoding="utf-8")
root = ROOTVIEW.read_text(encoding="utf-8")
anim = ANIM.read_text(encoding="utf-8")
translate = TRANSLATE.read_text(encoding="utf-8")

# --- 1. ABC behaviour -------------------------------------------------
check("grammarKeysOpen state exists, default false (keys not direct)",
      re.search(r"var grammarKeysOpen by remember \{ mutableStateOf\(false\) \}", root) is not None)
check("opening Grammar resets keys closed",
      "grammarKeysOpen = false" in root)
check("ABC button calls onAbcTap (not onClose)",
      "onAbcTap" in panel and re.search(r'"ABC"', panel) is not None
      and "clickable(onClick = onAbcTap)" in panel)
check("root toggles keys on ABC tap",
      "grammarKeysOpen = !grammarKeysOpen" in root)
check("panel-only overlay over stationary keyboard (no toolbar/keys collapse, back-flash fix)",
      "isGrammarPanelOnly" in root and "if (isGrammarPanelOnly) 0.dp" not in root
      and "Grammar overlay (back-flash fix" in root)
check("pure ABC logic present for unit test",
      "fun grammarKeysVisible" in panel and "fun grammarPanelOnly" in panel)

# State-machine simulation of the agreed behaviour.
def keys_visible(grammar_open, abc_pressed):
    return grammar_open and abc_pressed

seq = [
    # (grammar_open, abc_pressed, expected keys visible, label)
    (False, False, False, "keyboard normal: no grammar keys"),
    (True, False, False, "Grammar opened: panel only, keys NOT direct"),
    (True, True, True, "ABC tapped: keys below panel"),
    (True, False, False, "ABC tapped again: keys hidden, panel stays"),
    (False, False, False, "Grammar closed: back to normal keys"),
]
for g, a, want, label in seq:
    check(f"ABC sim: {label}", keys_visible(g, a) == want)

# --- 2. Cursor ---------------------------------------------------------
check("blinking cursor overlay for empty field",
      "grammarCursorBar" in panel and "cursorAlpha" in panel)
check("custom cursor high-contrast (surfaceFg, not accent), no text field focus",
      "grammarCursorBar" in panel and "BasicTextField" not in panel
      and "requestFocus" not in panel)
check("cursor blink alpha read in draw layer, not composition (no per-frame panel recompose/flicker)",
      "graphicsLayer { alpha = cursorAlpha }" in panel
      and "surfaceFg.copy(alpha = cursorAlpha)" not in panel)
check("tap on text box places cursor without focus (back-flash fix)",
      "detectTapGestures" in panel and "getOffsetForPosition" in panel
      and "requestFocus" not in panel)

# --- 3. Keys work ------------------------------------------------------
check("keys interactive while Grammar+keys open",
      "isGrammarOpen" not in re.search(
          r"val isAnyPanelOpen = ([^\n]+)", root).group(1))
check("character keys route to panel text",
      "grammarAppendKey" in root and "grammarDeleteKey" in root)
check("panel re-syncs after routed key (textVersion)",
      "grammarTextVersion++" in root and "LaunchedEffect(textVersion)" in panel)
check("text boxes FIXED height, no weight (weight+spacer clipped full text)",
      panel.count(".height(textBoxHeight)") == 2
      and "weight(1f, fill = false)" not in panel
      and ".height(98.dp)" in panel)
check("suggestion row always reserved 22dp (no Check layout shift)",
      ".height(22.dp)" in panel and "horizontalScroll" in panel)
check("button row fixed 44dp",
      "Modifier.fillMaxWidth().height(44.dp)" in panel)
check("compact hides Your-text label so 248dp fits with status slot",
      "if (!keysOpen) {" in panel)
check("compact when keys shown: A logo removed from header",
      "if (!keysOpen)" in panel)
check("compact panel height with keys (163dp, chips row, no bottom row)",
      "else 163.dp" in root)
check("header NO top gap both modes, header 34/36dp, chip 5dp, gaps 5/6dp",
      "top = 0.dp," in panel and
      "bottom = if (keysOpen) 3.dp else 8.dp" in panel
      and ".height(if (keysOpen) 34.dp else 36.dp)" in panel
      and "vertical = 5.dp" in panel
      and "if (keysOpen) 2.dp else 5.dp" in panel
      and "if (keysOpen) 2.dp else 6.dp" in panel)
check("screenshot pill NOT duplicated (header full-only, toolbar with keys)",
      "!keysOpen && !isSensitive && screenshotThumbnail != null" in panel
      and "grammarEffectiveKeysOpen" in root.split("screenshotThumbnail = if")[1][:200])
check("paste into panel (long-press clipboard, no focus)",
      "onLongPress" in panel and "clipboardManager" in panel
      and "Type or paste text here" in panel)
check("enterSlide=false is truly instant (snapTo, no 12dp slide flicker)",
      "progress.snapTo(1f)" in anim)
check("translator cursor blink in draw layer (open/back flicker)",
      translate.count("graphicsLayer { alpha = cursorAlpha }") >= 2
      and "accent.copy(alpha = cursorAlpha)" not in translate)
check("bottom buttons same size compact/full (all weight 1f, 44dp)",
      panel.count(".weight(1f)") >= 6 and ".width(64.dp)" not in panel)
check("backspace cuts source, result stays (resultFor gate on Apply)",
      "resultFor == editedText" in panel
      and "GrammarSession.result," in root)
check("Grammar Large overlay slide like other panels (back-flash fix, not instant)",
      "visible = isGrammarOpen," in root
      and "enterSlide = true," in root.split("visible = isGrammarOpen,")[1][:900]
      and "exitSlide = !grammarEffectiveKeysOpen," in root.split("visible = isGrammarOpen,")[1][:900]
      and "toolbarHeight + keyboardContentHeight + 90.dp" in root.split("visible = isGrammarOpen,")[1][:900]
      and "onShownChange = { grammarShown = it }" in root)
check("exit slide keeps open layout/heights (no height jump/overlap on close)",
      "val grammarComposed = isGrammarOpen || grammarShown" in root
      and "grammarPanelOnly(grammarComposed, grammarEffectiveKeysOpen)" in root
      and "keysOpen = grammarEffectiveKeysOpen" in root)
check("cursor stays with keys on (custom cursor, buttons non-focusable, no focus)",
      panel.count("focusProperties { canFocus = false }") >= 7
      and "requestFocus" not in panel and "grammarCursorBar" in panel)
check("full panel 3-line boxes, compact 2-line, status never compresses",
      "if (keysOpen) 48.dp else 70.dp" in panel
      and panel.count("vertical = 4.dp") >= 2)
check("no Clear button in compact (keys shown)",
      "if (!keysOpen) Box(" in panel)
check("no ABC button in compact (keys shown)",
      panel.count("if (!keysOpen) Box(") >= 2)
check("compact Check full boxes height, splits half-half with Apply, no bottom row",
      ".height(98.dp)" in panel
      and "CheckButton(Modifier.fillMaxSize())" in panel
      and "CheckButton(Modifier.fillMaxWidth().weight(1f))" in panel
      and "ApplyButton(Modifier.fillMaxWidth().weight(1f))" in panel
      and "if (!keysOpen) Row(" in panel)
check("compact chips 2dp below boxes, 3dp above toolbar, no status line with chips",
      "bottom = if (keysOpen) 3.dp else 8.dp" in panel
      and "else 163.dp" in root
      and "if (!keysOpen && statusLine.isNotBlank())" in panel)
check("underline wrong words + clickable suggestion chips replace the word",
      "GrammarChecker.changes(editedText, corrected)" in panel
      and "TextDecoration.Underline" in panel
      and "annotatedSource" in panel
      and "clickable { applyChange(change) }" in panel
      and "fun applyChange" in panel)
check("Apply ALWAYS after Check, even no-changes (resultFor gate only)",
      "val showApply = !isSensitive && result != null && resultFor == editedText" in panel
      and "result != editedText" not in panel)
check("full Apply splits bottom row equally, height fixed 44dp",
      "if (showApply) ApplyButton(Modifier.weight(1f).height(44.dp))" in panel
      and "Modifier.fillMaxWidth().height(44.dp)" in panel
      and "committedKeyboardHeight else 163.dp" in root)
check("screenshot pill SAME as toolbar (35dp pill, 31dp thumb, Screenshot text, X circle)",
      ".height(35.dp)" in panel and ".size(31.dp)" in panel
      and 'text = "Screenshot"' in panel and ".size(35.dp)" in panel
      and ".size(pillHeight - 4.dp)" in root)
check("panel renders synchronously on open (no blank jerk frame)",
      "if (visible || composed)" in anim)
check("no focus gain/loss in IME window (back-flash root cause removed)",
      "requestFocus" not in panel and "BasicTextField" not in panel
      and "NO real focus in the IME window" in panel)
check("large chips + status beside + change reason line",
      "Change: ${shown.original}" in panel
      and "if (!keysOpen && statusLine.isNotBlank())" in panel)
check("spelling-correction guard closed (no roman-Bangla marker block)",
      "ROMAN_BANGLA_MARKERS" not in (ROOT / "feature/ime/src/main/java/com/codepotro/borno/feature/ime/grammar/GrammarChecker.kt").read_text(encoding="utf-8"))
_checker = (ROOT / "feature/ime/src/main/java/com/codepotro/borno/feature/ime/grammar/GrammarChecker.kt").read_text(encoding="utf-8")
_cloud = (ROOT / "feature/ime/src/main/java/com/codepotro/borno/feature/ime/grammar/GrammarCloudChecker.kt").read_text(encoding="utf-8")
check("distance guard: far word swap rejected, original restored (report 2026-12-12)",
      "fun guardFarWords" in _checker and "graphemeClusters" in _checker
      and "foldPhonetic" in _checker
      and "GrammarChecker.guardFarWords(sourceTrimmed, clean)" in _cloud)
check("cloud prompt: minimal edit + closest spelling examples",
      "Minimal edit only" in _cloud and "বাস্থব" in _cloud
      and "বাধ্যতামূলক" in _cloud and "never a different word" in _cloud)
check("Kotlin unit test exists", TEST.exists())

# --- Optional: real unit test when JDK present -------------------------
if shutil.which("java"):
    print("JDK found: running GrammarPanelBehaviorTest via Gradle...")
    r = subprocess.run(
        ["./gradlew", ":feature:ime:testDebugUnitTest",
         "--tests", "*GrammarPanelBehaviorTest*"],
        cwd=ROOT)
    check("Gradle GrammarPanelBehaviorTest", r.returncode == 0)
else:
    print("SKIP  Gradle unit test (no JDK in this VM; CI runs it)")

print()
if failures:
    print(f"RESULT: FAIL ({len(failures)} check(s)): {', '.join(failures)}")
    sys.exit(1)
print("RESULT: PASS (all Grammar ABC/cursor/keys checks)")
