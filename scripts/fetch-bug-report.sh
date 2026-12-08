#!/bin/bash
# Fetch a Kiebord bug report uploaded from Settings > About > Send bug report.
# Usage: fetch-bug-report.sh <report-id>
# Report contains debug log events/error codes/timings only — no typed
# text, no API key (enforced in DebugLog + upload code).
set -e
ID="$1"
if [ -z "$ID" ]; then echo "usage: $0 <report-id>" >&2; exit 1; fi
curl -s "https://api.restful-api.dev/objects/$ID"
echo
