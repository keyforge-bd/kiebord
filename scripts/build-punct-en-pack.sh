#!/usr/bin/env bash
# Build the downloadable English punctuation model pack
# (Edge-Punct-Casing int8 ONNX, Apache-2.0, ~7.6 MB).
# Hosted as a prerelease asset in keyforge-bd/kiebord-releases
# under tag punct-en-pack-v1; the app verifies the zip SHA-256
# hardcoded in EnglishPunctuationPack.kt before extracting.
# Usage: scripts/build-punct-en-pack.sh [out-dir]
set -euo pipefail
cd "$(dirname "$0")/.."
OUT="${1:-/tmp/punct-en-pack}"
mkdir -p "$OUT"
python3 - "$OUT" <<'PYEOF'
import hashlib, os, sys, zipfile
out = sys.argv[1]
src = "packs/punct-en"
files = ["model.int8.onnx", "bpe.vocab", "NOTICE.txt"]
path = os.path.join(out, "kiebord-punct-en-pack-v1.zip")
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
