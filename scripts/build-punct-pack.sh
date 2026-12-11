#!/usr/bin/env bash
# Build the downloadable Bangla punctuation model pack.
# The model (~16 MB) is NOT in the APK (user 2026-12-11: 111 MB APK
# too big; model as download pack, option in Settings > Voice Typing).
# Pack is hosted as a prerelease asset in keyforge-bd/kiebord-releases
# under tag punct-pack-v2; the app verifies the zip SHA-256 hardcoded
# in PunctuationPack.kt before extracting. If the model files change,
# bump the pack version (new tag), rebuild, and update the hash/size
# constants in PunctuationPack.kt in the same commit.
#
# Usage: scripts/build-punct-pack.sh [out-dir]
set -euo pipefail
cd "$(dirname "$0")/.."
OUT="${1:-/tmp/punct-pack}"
mkdir -p "$OUT"
python3 - "$OUT" <<'PYEOF'
import hashlib, os, sys, zipfile
out = sys.argv[1]
src = "packs/punct"
files = ["model.int8.onnx", "vocab.json", "NOTICE.txt", "LICENSE-KeyForgePunct.txt", "MODEL_CARD.md"]
path = os.path.join(out, "kiebord-punct-pack-v2.zip")
with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
    for name in files:
        info = zipfile.ZipInfo(name, date_time=(2026, 12, 11, 0, 0, 0))
        info.external_attr = 0o644 << 16
        with open(os.path.join(src, name), "rb") as f:
            z.writestr(info, f.read())
data = open(path, "rb").read()
print(f"{path} size={len(data)} sha256={hashlib.sha256(data).hexdigest()}")
for name in files:
    p = os.path.join(src, name)
    d = open(p, "rb").read()
    print(f"  {name} size={len(d)} sha256={hashlib.sha256(d).hexdigest()}")
PYEOF
