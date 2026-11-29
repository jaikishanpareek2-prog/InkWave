#!/bin/sh
# Usage: verify_apk.sh <apk> <expected version code> <expected package>
# Fails unless the packaged APK really has that package name and version code.
set -e
APK="$1"; CODE="$2"; PKG="$3"
[ -s "$APK" ] || { echo "APK missing or empty: $APK" >&2; exit 1; }
AAPT2=$(ls "$ANDROID_HOME"/build-tools/*/aapt2 | sort -V | tail -1)
INFO=$("$AAPT2" dump badging "$APK" | head -1)
echo "$INFO"
echo "$INFO" | grep -q "name='$PKG'" || { echo "Wrong package name" >&2; exit 1; }
echo "$INFO" | grep -q "versionCode='$CODE'" || { echo "Wrong version code (expected $CODE)" >&2; exit 1; }
