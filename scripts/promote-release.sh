#!/usr/bin/env bash
# Promote a DRAFT test release to public Latest — ONLY after the user
# has tested the build on his phone and explicitly approved it.
#
# Test-first flow (user decision 2026-12-10):
#   push -> CI builds -> DRAFT release in keyforge-bd/kiebord-releases
#        -> APK delivered to user in chat -> he tests
#        -> approve -> THIS script -> public Latest -> updater offers it
#        -> reject  -> draft stays draft (or is deleted at his direction);
#                      public users never see it.
#
# Usage: scripts/promote-release.sh v89-0.3.29
set -euo pipefail

TAG="${1:?usage: promote-release.sh <tag> e.g. v89-0.3.29}"
REPO="keyforge-bd/kiebord-releases"

case "$TAG" in
  v[0-9]*-*) ;;
  *) echo "Tag must look like v<versionCode>-<versionName>, got: $TAG" >&2; exit 1 ;;
esac
VERSION="${TAG#v*-}"

# Release must exist, still be a draft, and carry exactly one APK asset.
read -r IS_DRAFT ASSET_COUNT APK_NAME < <(
  gh release view "$TAG" --repo "$REPO" --json isDraft,assets \
    --jq '[.isDraft, (.assets | length), (.assets[0].name // "-")] | @tsv'
)
if [ "$IS_DRAFT" != "true" ]; then
  echo "$TAG is not a draft (already public?) — nothing to promote." >&2
  exit 1
fi
if [ "$ASSET_COUNT" != "1" ] || [ "${APK_NAME##*.}" != "apk" ]; then
  echo "$TAG must have exactly one .apk asset, found $ASSET_COUNT ($APK_NAME)." >&2
  exit 1
fi
EXPECTED="Kiebord-${VERSION//./-}.apk"
if [ "$APK_NAME" != "$EXPECTED" ]; then
  echo "Asset name $APK_NAME != expected $EXPECTED (updater constructs this name)." >&2
  exit 1
fi

gh release edit "$TAG" --repo "$REPO" \
  --draft=false --latest \
  --title "Kiebord ${VERSION}"

# Verify: public, latest, and visible in the updater's atom feed.
gh release view "$TAG" --repo "$REPO" --json isDraft,tagName,url \
  --jq '"promoted: \(.tagName) draft=\(.isDraft) \(.url)"'
LATEST_TAG=$(gh api "repos/$REPO/releases/latest" --jq .tag_name)
if [ "$LATEST_TAG" != "$TAG" ]; then
  echo "WARNING: latest release is $LATEST_TAG, not $TAG." >&2
  exit 1
fi
echo "latest release is $TAG."
if curl -fsSL -A "Kiebord-UpdateCheck/1.0 (Android)" \
     "https://github.com/$REPO/releases.atom" | grep -q "releases/tag/$TAG"; then
  echo "atom feed contains $TAG — in-app updater will offer it."
else
  echo "WARNING: $TAG not in atom feed yet (feed cache?) — recheck before telling users." >&2
  exit 1
fi
