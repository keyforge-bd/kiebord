#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
OUT="${1:-/tmp/grammar-en-pack}"
mkdir -p "$OUT"
python3 - "$OUT" <<'PYEOF'
import hashlib, os, sys, zipfile
out=sys.argv[1]; src="packs/grammar-en"; files=["words.txt","NOTICE.txt"]
path=os.path.join(out,"kiebord-grammar-en-pack-v1.zip")
with zipfile.ZipFile(path,"w",zipfile.ZIP_DEFLATED,compresslevel=9) as z:
    for name in files:
        info=zipfile.ZipInfo(name,date_time=(2026,12,12,0,0,0)); info.external_attr=0o644<<16
        z.writestr(info,open(os.path.join(src,name),'rb').read())
d=open(path,'rb').read(); print(f"{path} size={len(d)} sha256={hashlib.sha256(d).hexdigest()}")
for n in files:
    d=open(os.path.join(src,n),'rb').read(); print(f"  {n} size={len(d)} sha256={hashlib.sha256(d).hexdigest()}")
PYEOF
