#!/bin/sh
# Usage: verify_apk.sh <apk> <expected version code> <expected package>
# Fails unless the packaged APK really has that package name and version code.
set -e
APK="$1"; CODE="$2"; PKG="$3"; MODE="${4:-}"
[ -s "$APK" ] || { echo "APK missing or empty: $APK" >&2; exit 1; }
AAPT2=$(ls "$ANDROID_HOME"/build-tools/*/aapt2 | sort -V | tail -1)
INFO=$("$AAPT2" dump badging "$APK" | head -1)
echo "$INFO"
echo "$INFO" | grep -q "name='$PKG'" || { echo "Wrong package name" >&2; exit 1; }
echo "$INFO" | grep -q "versionCode='$CODE'" || { echo "Wrong version code (expected $CODE)" >&2; exit 1; }
if [ "$MODE" = "--no-network" ]; then
  # The free version must have no internet permission and no Google parts at all.
  if "$AAPT2" dump permissions "$APK" | grep -q "android.permission.INTERNET"; then echo "Free APK has the INTERNET permission" >&2; exit 1; fi
  if unzip -l "$APK" | grep -qi "com/google/android/gms\|play-services"; then echo "Free APK contains Google Play services files" >&2; exit 1; fi
  if unzip -p "$APK" classes*.dex 2>/dev/null | grep -aq "com/google/android/gms"; then echo "Free APK code mentions Google Play services" >&2; exit 1; fi
fi
