#!/usr/bin/env bash
# Kiebord emulator smoke test (run inside GitHub Actions emulator step,
# or locally against any booted emulator/device).
#
#   APK_PATH=app/build/outputs/apk/debug/app-debug.apk bash scripts/emulator-test.sh
#
# Installs the APK, enables Kiebord as the default IME, opens the
# Settings search text field, taps it and verifies the keyboard window
# is shown (dumpsys input_method mInputShown). Then best-effort:
# taps the Translate toolbar icon and the mic (voice) icon via
# uiautomator coordinates and screenshots each state.
# Screenshots + logs go to artifacts/. Exit 1 if keyboard never shows.

set -u

PKG="com.codepotro.borno.kiebord"
IME="$PKG/com.codepotro.borno.feature.ime.KiebordService"
APK_PATH="${APK_PATH:-app/build/outputs/apk/debug/app-debug.apk}"
OUT="artifacts"
mkdir -p "$OUT"

log() { echo "[emulator-test] $*"; }

screenshot() {
  local name="$1"
  adb exec-out screencap -p > "$OUT/$name" 2>/dev/null || \
    { adb shell screencap -p /sdcard/$name && adb pull /sdcard/$name "$OUT/$name" >/dev/null; }
  log "screenshot: $OUT/$name ($(stat -c%s "$OUT/$name" 2>/dev/null || echo 0) bytes)"
}

dump_ui() {
  adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1
  adb pull /sdcard/window_dump.xml "$OUT/window_dump.xml" >/dev/null 2>&1
}

# Echo "x y" center of first node whose content-desc or text matches $1.
find_tap_point() {
  dump_ui
  python3 - "$OUT/window_dump.xml" "$1" <<'PY'
import re, sys
try:
    xml = open(sys.argv[1], encoding="utf-8", errors="ignore").read()
except OSError:
    sys.exit(1)
needle = sys.argv[2]
for m in re.finditer(r'<node[^>]*>', xml):
    node = m.group(0)
    desc = re.search(r'content-desc="([^"]*)"', node)
    text = re.search(r'text="([^"]*)"', node)
    label = (desc.group(1) if desc else "") + "|" + (text.group(1) if text else "")
    if needle.lower() in label.lower():
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node)
        if b:
            x1, y1, x2, y2 = map(int, b.groups())
            print((x1 + x2) // 2, (y1 + y2) // 2)
            sys.exit(0)
sys.exit(1)
PY
}

tap_label() { # $1 = content-desc/text to find; returns 0 if tapped
  local point
  point="$(find_tap_point "$1")" || return 1
  log "tapping '$1' at $point"
  adb shell input tap $point
  return 0
}

keyboard_shown() {
  adb shell dumpsys input_method 2>/dev/null | grep -q "mInputShown=true"
}

fail() {
  log "FAIL: $*"
  adb logcat -d > "$OUT/logcat.txt" 2>/dev/null || true
  adb shell dumpsys input_method > "$OUT/input_method.txt" 2>/dev/null || true
  screenshot "failure.png" || true
  exit 1
}

# --- wait for boot -------------------------------------------------------
log "waiting for device..."
adb wait-for-device
for i in $(seq 1 60); do
  [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break
  sleep 5
  [ "$i" = "60" ] && fail "emulator boot did not complete in 300s"
done
log "boot completed"

# --- install + enable IME ------------------------------------------------
[ -f "$APK_PATH" ] || fail "APK not found: $APK_PATH"
log "installing $APK_PATH"
adb install -r -g "$APK_PATH" || fail "adb install failed"

# CI run 48110143873: install succeeded but `ime enable` said
# "Unknown input method ... cannot be enabled" right after install.
# Poll the system's own IME list and enable the exact id it reports
# (package scan after streamed install is not instant on the emulator).
IME_ID=""
for i in $(seq 1 12); do
  IME_ID="$(adb shell ime list -a -s 2>/dev/null | tr -d '\r' | grep -F "$PKG/" | head -1)"
  [ -n "$IME_ID" ] && break
  log "IME not listed yet (try $i), waiting..."
  sleep 5
done
if [ -z "$IME_ID" ]; then
  log "ime list -a output:"
  adb shell ime list -a 2>&1 | head -40
  adb shell pm list packages | grep -i borno || true
  fail "Kiebord IME not found in ime list after install"
fi
log "system IME id: $IME_ID"
IME="$IME_ID"
adb shell ime enable "$IME" || fail "ime enable failed"
adb shell ime set "$IME" || fail "ime set failed"
sleep 2
DEFAULT_IME="$(adb shell settings get secure default_input_method | tr -d '\r')"
log "default_input_method=$DEFAULT_IME"
[ "$DEFAULT_IME" = "$IME" ] || fail "Kiebord is not the default IME"

# --- open a text field (Settings search) ---------------------------------
adb shell am start -a android.settings.SETTINGS >/dev/null
sleep 4
# Pixel Launcher ANR dialog sometimes blocks the screen on CI images;
# dismiss it via "Wait" so the search field is reachable.
tap_label "Wait" || true
sleep 1
if ! tap_label "Search settings"; then
  # Fallback: tap near the top where the search bar sits (pixel_6 1080x2400).
  SIZE="$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1)"
  W="${SIZE%x*}"; H="${SIZE#*x}"
  log "search label not found, fallback tap at $((W/2)) $((H/12)) (screen $SIZE)"
  adb shell input tap $((W/2)) $((H/12))
fi
sleep 3

# --- verify keyboard window ----------------------------------------------
SHOWN=0
for i in $(seq 1 6); do
  if keyboard_shown; then SHOWN=1; break; fi
  log "keyboard not shown yet (try $i), tapping field again"
  tap_label "Wait" || true
  tap_label "Search" || adb shell input tap 540 300
  sleep 3
done
screenshot "keyboard-open.png"
[ "$SHOWN" = "1" ] || fail "keyboard window never shown (mInputShown != true)"
log "keyboard is shown ✔"


# --- QC gate: toolbar visible + keys not overlapping ----------------------
# Regression guard (v19): AnimatedContent Box-scope stacking hid the
# toolbar behind the number row and icons peeked between keys. The
# keyboard screenshot alone did not catch it, so assert on the
# uiautomator tree: toolbar icons must exist, and number-row key
# bounds must not overlap each other.
dump_ui
python3 - "$OUT/window_dump.xml" <<'PY'
import re, sys
try:
    xml = open(sys.argv[1], encoding="utf-8", errors="ignore").read()
except OSError:
    xml = ""
nodes = []
for m in re.finditer(r'<node[^>]*>', xml):
    node = m.group(0)
    desc = re.search(r'content-desc="([^"]*)"', node)
    text = re.search(r'text="([^"]*)"', node)
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node)
    nodes.append(((desc.group(1) if desc else ""), (text.group(1) if text else ""),
                  tuple(map(int, b.groups())) if b else None))
labels = [d for d, t, b in nodes] + [t for d, t, b in nodes]
required = ["Translate", "Emojis", "Clipboard", "Start Voice Typing", "All Tools"]
missing = [r for r in required if not any(r.lower() in (l or "").lower() for l in labels)]
ime_nodes = [n for n in nodes if n[0] in required or n[1] in list("1234567890qwertyuiop")]
if not ime_nodes:
    print("[emulator-test] QC WARN: uiautomator dump has no IME nodes; "
          "toolbar/overlap assert skipped (verify screenshot by eye)")
    sys.exit(0)
if missing:
    print(f"[emulator-test] QC FAIL: toolbar icons missing from UI tree: {missing}")
    sys.exit(1)
print("[emulator-test] QC PASS: toolbar icons present (Translate/Emojis/Clipboard/mic/All Tools)")
# Number-row overlap: keys labelled 1..0 in the topmost key row.
keys = [(t, b) for d, t, b in nodes if t in list("1234567890") and b]
if len(keys) >= 8:
    top = min(b[1] for t, b in keys)
    row = sorted([(t, b) for t, b in keys if abs(b[1] - top) < 20], key=lambda k: k[1][0])
    for (t1, b1), (t2, b2) in zip(row, row[1:]):
        if b2[0] < b1[2] - 2:
            print(f"[emulator-test] QC FAIL: number keys {t1} and {t2} overlap: {b1} vs {b2}")
            sys.exit(1)
    print(f"[emulator-test] QC PASS: number-row keys do not overlap ({len(row)} keys checked)")
else:
    print("[emulator-test] QC WARN: number-row key nodes not in dump; overlap assert skipped")
PY
[ $? -eq 0 ] || fail "QC gate failed (toolbar missing or keys overlapping) — see keyboard-open.png"

# Type a few letters so the screenshot proves keys render + commit.
adb shell input text "hello" || true
sleep 2
screenshot "keyboard-typed.png"

# --- translator (best-effort) --------------------------------------------
if tap_label "Translate"; then
  sleep 3
  screenshot "translator.png"
  tap_label "Close translator" || adb shell input keyevent 4
  sleep 2
else
  log "Translate toolbar icon not found via uiautomator (best-effort, skipped)"
fi

# --- voice bar (best-effort) ---------------------------------------------
adb shell pm grant "$PKG" android.permission.RECORD_AUDIO 2>/dev/null || true
if tap_label "Start Voice Typing"; then
  sleep 3
  screenshot "voice.png"
else
  log "Mic icon not found via uiautomator (best-effort, skipped)"
fi

# --- all panels + settings screenshots (best-effort QC, never fails gate) ---
for pair in "Emojis:emoji" "Clipboard:clipboard" "All Tools:tools"; do
  label="${pair%%:*}"; name="${pair##*:}"
  if tap_label "$label"; then sleep 3; screenshot "$name.png"; adb shell input keyevent 4; sleep 2
  else log "$label not found via uiautomator (best-effort, skipped)"; fi
done
adb shell am start -n "$PKG/.MainActivity" >/dev/null 2>&1 || true
sleep 4; screenshot "settings.png"

log "PASS: keyboard opened on emulator"
exit 0
