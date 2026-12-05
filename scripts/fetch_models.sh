#!/bin/sh
# Downloads the on device models into the app assets and checks their SHA-256.
# Local builds without the model still work: the ID photo screen then only crops.
set -eu
DIR="$(dirname "$0")/../app/src/main/assets/models"
mkdir -p "$DIR"
FILE="$DIR/selfie_segmenter.tflite"
URL="https://storage.googleapis.com/mediapipe-models/image_segmenter/selfie_segmenter/float16/latest/selfie_segmenter.tflite"
SHA="191ac9529ae506ee0beefa6b2c945a172dab9d07d1e802a290a4e4038226658b"
if [ -f "$FILE" ] && [ "$(sha256sum "$FILE" | cut -d' ' -f1)" = "$SHA" ]; then echo "model already present"; exit 0; fi
curl -fsSL --retry 3 -o "$FILE" "$URL"
GOT="$(sha256sum "$FILE" | cut -d' ' -f1)"
echo "model size: $(wc -c < "$FILE") bytes, sha256: $GOT"
if [ "$GOT" != "$SHA" ]; then echo "::error::Model checksum differs from the pinned one"; rm -f "$FILE"; exit 1; fi
