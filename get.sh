#!/bin/bash
# Downloads the APK that belongs to the commit you just pushed. It never installs anything.
set -euo pipefail
cd "$HOME/inkwave-gradle"
U=$(gh api user -q .login)
R="$U/inkwave"
SHA=$(git rev-parse HEAD)
echo "Waiting for the build of commit ${SHA:0:7}..."
RUN=""
for i in $(seq 1 30); do
  RUN=$(gh run list -R "$R" --workflow build.yml --branch main --commit "$SHA" -L 1 --json databaseId -q '.[0].databaseId' 2>/dev/null || true)
  [ -n "$RUN" ] && break
  sleep 10
done
[ -n "$RUN" ] || { echo "No build found for this commit. Did push.sh finish?"; exit 1; }
if ! gh run watch "$RUN" -R "$R" --exit-status >/dev/null 2>&1; then
  echo "BUILD FAILED. Send me these lines:"
  gh run view "$RUN" -R "$R" --log-failed 2>&1 | grep -E "e: |error:|What went wrong|Could not|FAILURE|Execution failed|not found|##\[error\]|Caused by|Duplicate|Could not resolve" | cut -c1-220 | head -40
  exit 1
fi
# The run must be the one for this exact commit, and it must have succeeded.
HEAD_SHA=$(gh run view "$RUN" -R "$R" --json headSha -q .headSha)
CONC=$(gh run view "$RUN" -R "$R" --json conclusion -q .conclusion)
NUM=$(gh run view "$RUN" -R "$R" --json number -q .number)
[ "$HEAD_SHA" = "$SHA" ] || { echo "Build belongs to a different commit. Stopping."; exit 1; }
[ "$CONC" = "success" ] || { echo "Build did not succeed ($CONC). Stopping."; exit 1; }
TAG="b${NUM}-${RUN}"
OUT="/sdcard/Download/iw-gh"
rm -rf "$OUT"
gh release download "$TAG" -R "$R" --pattern inkwave.apk -D "$OUT"
APK="$OUT/inkwave.apk"
[ -s "$APK" ] || { echo "Downloaded APK is missing or empty."; exit 1; }
unzip -l "$APK" 2>/dev/null | grep -q "AndroidManifest.xml" || { echo "This file is not a valid APK."; exit 1; }
NOTES=$(gh release view "$TAG" -R "$R" --json body -q .body)
DEST="/sdcard/Download/inkwave-build${NUM}.apk"
cp "$APK" "$DEST"
echo "DONE: Downloads/inkwave-build${NUM}.apk"
echo "$NOTES"
echo "SHA-256: $(sha256sum "$DEST" | cut -d' ' -f1)"
echo "Not installed. Open the file yourself to install."
