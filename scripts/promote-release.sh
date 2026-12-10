#!/usr/bin/env bash
# Promote a tested build to public Latest — ONLY after the user has
# tested it on his phone and explicitly approved it.
#
# Two channels (user 2026-12-10: "amar ta alada, sobar ta alada"):
#   push -> CI builds -> fixed "test-channel" prerelease
#        (test-channel.json + APK; public updaters skip its tag)
#        -> only the user's phone (test channel ON) sees it in
#           Settings > About / notification -> he tests
#        -> approve -> THIS script publishes the SAME APK as the
#           public v<code>-<version> Latest release -> everyone
#        -> reject  -> test channel keeps it / next fix replaces it;
#                      public users never see it.
# Old drafts (pre-test-channel, e.g. v89-0.3.29) still promote the
# old way: draft -> public Latest.
#
# Usage: scripts/promote-release.sh v90-0.3.30
set -euo pipefail

TAG="${1:?usage: promote-release.sh <tag> e.g. v90-0.3.30}"
REPO="keyforge-bd/kiebord-releases"

case "$TAG" in
  v[0-9]*-*) ;;
  *) echo "Tag must look like v<versionCode>-<versionName>, got: $TAG" >&2; exit 1 ;;
esac
CODE="${TAG#v}"; CODE="${CODE%%-*}"
VERSION="${TAG#v*-}"
EXPECTED="Kiebord-${VERSION//./-}.apk"
NOTES="Kiebord ${VERSION} (versionCode ${CODE}) — signed universal ARM APK (arm64-v8a + armeabi-v7a, works on 32-bit Android Go phones). Install over the previous version; settings and clipboard stay."

verify_public() {
  gh release view "$TAG" --repo "$REPO" --json isDraft,tagName,url \
    --jq '"promoted: \(.tagName) draft=\(.isDraft) \(.url)"'
  local latest
  latest=$(gh api "repos/$REPO/releases/latest" --jq .tag_name)
  if [ "$latest" != "$TAG" ]; then
    echo "WARNING: latest release is $latest, not $TAG." >&2
    exit 1
  fi
  echo "latest release is $TAG."
  if curl -fsSL -A "Kiebord-UpdateCheck/1.0 (Android)" \
       "https://github.com/$REPO/releases.atom" | grep -q "releases/tag/$TAG"; then
    echo "atom feed contains $TAG — public in-app updater will offer it."
  else
    echo "WARNING: $TAG not in atom feed yet (feed cache?) — recheck before telling users." >&2
    exit 1
  fi
}

# Path 1: an existing DRAFT release for this tag (old flow).
if gh release view "$TAG" --repo "$REPO" > /dev/null 2>&1; then
  read -r IS_DRAFT ASSET_COUNT APK_NAME < <(
    gh release view "$TAG" --repo "$REPO" --json isDraft,assets \
      --jq '[.isDraft, (.assets | length), (.assets[0].name // "-")] | @tsv'
  )
  if [ "$IS_DRAFT" != "true" ]; then
    echo "$TAG is already public — nothing to promote." >&2
    exit 1
  fi
  if [ "$ASSET_COUNT" != "1" ] || [ "$APK_NAME" != "$EXPECTED" ]; then
    echo "Draft $TAG must have exactly one asset $EXPECTED, found $ASSET_COUNT ($APK_NAME)." >&2
    exit 1
  fi
  gh release edit "$TAG" --repo "$REPO" \
    --draft=false --latest --title "Kiebord ${VERSION}" --notes "$NOTES"
  verify_public
  exit 0
fi

# Path 2: test channel. The manifest must be exactly this version —
# promoting a stale tag after a newer test build replaced it is refused.
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
gh release download test-channel --repo "$REPO" \
  --pattern test-channel.json --dir "$TMP"
MANIFEST_CODE=$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["versionCode"])' "$TMP/test-channel.json")
MANIFEST_NAME=$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["versionName"])' "$TMP/test-channel.json")
MANIFEST_APK=$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["apkName"])' "$TMP/test-channel.json")
if [ "$MANIFEST_CODE" != "$CODE" ] || [ "$MANIFEST_NAME" != "$VERSION" ] || [ "$MANIFEST_APK" != "$EXPECTED" ]; then
  echo "Test channel holds v$MANIFEST_CODE-$MANIFEST_NAME ($MANIFEST_APK), not $TAG — refusing to promote a stale/mismatched build." >&2
  exit 1
fi
gh release download test-channel --repo "$REPO" \
  --pattern "$EXPECTED" --dir "$TMP"
test -s "$TMP/$EXPECTED"
gh release create "$TAG" "$TMP/$EXPECTED" --repo "$REPO" \
  --title "Kiebord ${VERSION}" --notes "$NOTES" --latest
verify_public
