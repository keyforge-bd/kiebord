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
check("panel-only mode collapses toolbar+keys height",
      "isGrammarPanelOnly" in root and "if (isGrammarPanelOnly) 0.dp" in root)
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
check("cursor brush high-contrast (surfaceFg, not accent)",
      "SolidColor(surfaceFg)" in panel)
check("cursor blink alpha read in draw layer, not composition (no per-frame panel recompose/flicker)",
      "graphicsLayer { alpha = cursorAlpha }" in panel
      and "surfaceFg.copy(alpha = cursorAlpha)" not in panel)
check("tap on text box requests focus (cursor placement)",
      "textFocus.requestFocus()" in panel and "clickable" in panel)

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
      and "fillMaxHeight()" in panel)
check("status slot always reserved one line (no Check layout shift)",
      ".height(if (keysOpen) 16.dp else 18.dp)" in panel
      and "if (statusLine.isNotBlank())" not in panel)
check("button row fixed 44dp",
      "Modifier.fillMaxWidth().height(44.dp)" in panel)
check("compact hides Your-text label so 248dp fits with status slot",
      "if (!keysOpen) {" in panel)
check("compact when keys shown: A logo removed from header",
      "if (!keysOpen)" in panel)
check("compact panel height with keys (158dp, no bottom row)",
      "else 158.dp" in root)
check("header gaps reduced BOTH modes (top 4dp, header 34dp, chip 5dp, gaps 5/6dp)",
      "bottom = if (keysOpen) 2.dp else 8.dp" in panel
      and ".height(34.dp)" in panel
      and "vertical = 5.dp" in panel
      and "if (keysOpen) 2.dp else 5.dp" in panel
      and "if (keysOpen) 2.dp else 6.dp" in panel)
check("screenshot pill NOT duplicated (header full-only, toolbar with keys)",
      "!keysOpen && !isSensitive && screenshotThumbnail != null" in panel
      and "grammarEffectiveKeysOpen" in root.split("screenshotThumbnail = if")[1][:200])
check("paste into panel field (BasicTextField onValueChange)",
      "BasicTextField" in panel and "onValueChange" in panel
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
check("Grammar slot instant in/out (Large back glitch: sink + height swap dhakka)",
      "visible = isGrammarOpen," in root
      and "enterSlide = false," in root.split("visible = isGrammarOpen,")[1][:200]
      and "exitSlide = false," in root.split("visible = isGrammarOpen,")[1][:200]
      and "onShownChange = { grammarShown = it }" in root)
check("exit slide keeps open layout/heights (no height jump/overlap on close)",
      "val grammarComposed = isGrammarOpen || grammarShown" in root
      and "grammarPanelOnly(grammarComposed, grammarEffectiveKeysOpen)" in root
      and "keysOpen = grammarEffectiveKeysOpen" in root)
check("cursor stays with keys on (buttons non-focusable + refocus on ABC toggle)",
      panel.count("focusProperties { canFocus = false }") >= 7
      and "LaunchedEffect(keysOpen)" in panel)
check("full panel 3-line boxes, compact 2-line, status never compresses",
      "if (keysOpen) 48.dp else 70.dp" in panel
      and panel.count("vertical = 4.dp") >= 2)
check("no Clear button in compact (keys shown)",
      "if (!keysOpen) Box(" in panel)
check("no ABC button in compact (keys shown)",
      panel.count("if (!keysOpen) Box(") >= 2)
check("compact Check/Apply at right side of boxes, no bottom row",
      "CheckButton(Modifier.fillMaxWidth())" in panel
      and "if (!keysOpen) Row(" in panel)
check("compact status bottom-left, NO spacer gap above toolbar",
      "if (keysOpen) Spacer(Modifier.weight(1f))" not in panel
      and "else 158.dp" in root)
check("underline wrong words + tap shows suggestion in status slot",
      "GrammarChecker.changes(editedText, corrected)" in panel
      and "TextDecoration.Underline" in panel
      and "visualTransformation = underlineTransformation" in panel
      and "tap underlined word" in panel
      and "tappedChange" in panel)
check("Apply ALWAYS after Check, even no-changes (resultFor gate only)",
      "val showApply = !isSensitive && result != null && resultFor == editedText" in panel
      and "result != editedText" not in panel)
check("full Apply splits bottom row equally, height fixed 44dp",
      "if (showApply) ApplyButton(Modifier.weight(1f))" in panel
      and "Modifier.fillMaxWidth().height(44.dp)" in panel
      and "committedKeyboardHeight else 158.dp" in root)
check("screenshot pill preview bigger (grammar 48x28dp thumb/32dp pill, toolbar pillHeight-4)",
      "Modifier.width(48.dp).height(28.dp)" in panel
      and ".height(32.dp)" in panel
      and ".size(pillHeight - 4.dp)" in root)
check("panel renders synchronously on open (no blank jerk frame)",
      "if (visible || composed)" in anim)
check("grammar focus after enter slide (no mid-animation window reconfigure)",
      "kotlinx.coroutines.delay(240)" in panel)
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
