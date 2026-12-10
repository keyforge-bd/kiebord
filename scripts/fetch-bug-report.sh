#!/bin/bash
# Fetch a Kiebord bug report uploaded from Settings > About > Send bug report.
# Usage: fetch-bug-report.sh <report-link-or-id>
# Report contains debug log events/error codes/timings only — no typed
# text, no API key (enforced in DebugLog + upload code).
# Since 0.3.42 the app tries filebin -> paste.rs -> dpaste -> restful-api
# and shows a link (or a bare restful-api id from older builds).
set -e
ID="$1"
if [ -z "$ID" ]; then echo "usage: $0 <report-link-or-id>" >&2; exit 1; fi
case "$ID" in
  http://*|https://*) curl -sL "$ID" ;;
  *) curl -s "https://api.restful-api.dev/objects/$ID" ;;
esac
echo
