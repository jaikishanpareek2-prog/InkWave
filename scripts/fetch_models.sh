#!/bin/sh
# Downloads the on device models into the app assets and checks their SHA-256.
# Local builds without a model still work: the ID photo screen then only crops, page finding uses edges only.
set -eu
DIR="$(dirname "$0")/../app/src/main/assets/models"
mkdir -p "$DIR"

fetch() {
  FILE="$DIR/$1"; URL="$2"; SHA="$3"
  if [ -f "$FILE" ] && [ "$(sha256sum "$FILE" | cut -d' ' -f1)" = "$SHA" ]; then echo "$1 already present"; return 0; fi
  curl -fsSL --retry 3 -o "$FILE" "$URL"
  GOT="$(sha256sum "$FILE" | cut -d' ' -f1)"
  echo "$1 size: $(wc -c < "$FILE") bytes, sha256: $GOT"
  if [ "$GOT" != "$SHA" ]; then echo "::error::$1 checksum differs from the pinned one"; rm -f "$FILE"; exit 1; fi
}

fetch selfie_segmenter.tflite \
  "https://storage.googleapis.com/mediapipe-models/image_segmenter/selfie_segmenter/float16/latest/selfie_segmenter.tflite" \
  "191ac9529ae506ee0beefa6b2c945a172dab9d07d1e802a290a4e4038226658b"
fetch fairscan_segmentation.tflite \
  "https://github.com/pynicolas/fairscan-segmentation-model/releases/download/v1.2.0/fairscan-segmentation-model.tflite" \
  "96e14d7e610dd0c27b768b228fbc553b4ec119ebe68f3a3594029a25400691d2"
