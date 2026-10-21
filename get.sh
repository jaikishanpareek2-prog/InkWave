cd "$HOME/inkwave-gradle"
U=$(gh api user -q .login)
R="$U/inkwave"
echo "Waiting for the build to start..."
sleep 10
ID=$(gh run list -R "$R" -L 1 --json databaseId -q '.[0].databaseId')
if ! gh run watch "$ID" -R "$R" --exit-status >/dev/null 2>&1; then
  echo "BUILD FAILED. Send me these lines:"
  gh run view "$ID" -R "$R" --log-failed 2>&1 | grep -E "e: |error:|What went wrong|Could not|FAILURE|Execution failed|not found|##\[error\]|Caused by|More than one|Duplicate|duplicate|Could not resolve" | cut -c1-220 | head -40
  exit 1
fi
rm -rf /sdcard/Download/iw-gh
gh release download -R "$R" --pattern inkwave.apk -D /sdcard/Download/iw-gh --clobber
cp /sdcard/Download/iw-gh/inkwave.apk /sdcard/Download/inkwave-gradle.apk
echo "DONE: Downloads/inkwave-gradle.apk"
