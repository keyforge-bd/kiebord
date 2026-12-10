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
# dpaste links from the app are the HTML page URL; the raw log is at
# the same URL with a .txt suffix.
case "$ID" in
  *dpaste.com/*)
    case "$ID" in *.txt) ;; *) ID="${ID%/}.txt" ;; esac
    ;;
esac
# --fail: a 404/expired bin must exit non-zero, not print filebin's
# HTML error page as if it were the report. --max-time: never hang.
case "$ID" in
  http://*|https://*) curl -sfL --max-time 30 "$ID" ;;
  *) curl -sf --max-time 30 "https://api.restful-api.dev/objects/$ID" ;;
esac
echo
