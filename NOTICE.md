
# Notices and credits

InkWave, Copyright (C) 2026 Jaikishan Pareek, is free software: you can redistribute it and modify it under the terms of the GNU General Public License version 3 (see `LICENSE`).

## Additional permission under GNU GPL version 3, section 7
The copyright holder of InkWave's own code gives you additional permission to combine and convey InkWave with the Google Play services Auth library (`com.google.android.gms:play-services-auth`), which is distributed under its own terms and is not covered by the GPL. This permission covers only the code written by the copyright holder.

## Libraries (as declared in `app/build.gradle.kts`)
| Library | Use | License |
| --- | --- | --- |
| AndroidX Compose (BOM 2026.11.01): ui, foundation, animation, material3 (1.5.0) | Interface | Apache License 2.0 |
| AndroidX graphics-shapes 1.0.1 | Expressive shapes | Apache License 2.0 |
| AndroidX activity-compose 1.9.0, core-ktx 1.13.1, biometric 1.1.0, work-runtime-ktx 2.9.0 | Platform support | Apache License 2.0 |
| Bouncy Castle bcprov, bcpkix, bcutil (jdk15to18) 1.87, from Maven Central | Cryptography for protected PDFs | Bouncy Castle License (MIT style) |
| Google Play services Auth 22.0.0 | Google Drive sign in (optional Drive backup, full version only; the free version does not contain it) | Google terms (proprietary), see the additional permission above |
| Google ML Kit Translate 17.0.3 | Offline translation in Translate document (full version only; language models are downloaded when used) | ML Kit terms of service (proprietary). The additional permission above names only Play services Auth, so the copyright holder should decide whether to extend it to ML Kit |

## Bundled binaries (`app/libs`, `app/src/main/assets`)
| File | What it is | License |
| --- | --- | --- |
| `app/libs/tess.aar` | Tesseract4Android 4.9.0 (package `cz.adaptech.tesseract4android`), the official release from JitPack, with native Tesseract, Leptonica, libjpeg and libpng 1.6.48 for arm64-v8a (the only ABI InkWave ships) | Apache License 2.0 for Tesseract4Android and Tesseract. Leptonica, libjpeg and libpng keep their own permissive licenses, reproduced in the `licenses` folder |
| `app/libs/pdfbox.aar` | PdfBox Android port (package `com.tom_roush.pdfbox`) | Apache License 2.0 |
| `app/src/main/assets/tessdata/eng.traineddata`, `rus.traineddata` | Tesseract trained language data for English and Russian | Apache License 2.0 (Tesseract project). Both files are the `tessdata_fast` variant. |

Versions, sources and checksums of every library and bundled file are in `docs/DEPENDENCIES.md` (checked on every build). `tess.aar` is byte for byte the official Tesseract4Android 4.9.0 release from JitPack (SHA-256 `bce5d6413a1a5ae3d7240033fbbc851ba3217d0a08d9769400e17a077f42cb2a`).

## Fonts
Comfortaa, Manrope and Nunito are licensed under the SIL Open Font License 1.1. The copyright lines below are read from the fonts' own metadata.
- Comfortaa, Copyright 2011 The Comfortaa Project Authors (https://github.com/alexeiva/comfortaa), Reserved Font Name "Comfortaa"
- Manrope, Copyright 2019 The Manrope Project Authors (https://github.com/googlefonts/manrope)
- Nunito, Copyright 2014 The Nunito Project Authors (https://github.com/googlefonts/nunito)

License texts are in the `licenses` folder: `Apache-2.0.txt`, `OFL-1.1.txt`, `Leptonica.txt`, `libjpeg-IJG.txt`, `libpng.txt` and `BouncyCastle.txt`.

## Ideas
The animated expressive shapes were inspired by the look of Orion Store. No code from it was copied.

## ID photo models and runtime

| Component | Use | License |
|---|---|---|
| `selfie_segmenter.tflite` (Google MediaPipe Selfie Segmentation, downloaded at build time by `scripts/fetch_models.sh`, SHA-256 pinned) | Finds the person in an ID photo, on the phone, offline | Apache License 2.0 (as stated on the model card) |
| TensorFlow Lite 2.16.1 (`org.tensorflow:tensorflow-lite`) | Runs the model | Apache License 2.0 |
| `fairscan_segmentation.tflite` (FairScan segmentation model v1.2.0, downloaded at build time by `scripts/fetch_models.sh`, SHA-256 pinned) | Finds the page in the camera and crop screens, on the phone, offline | GNU GPL v3 (as stated by its repository) |
| ZXing core 3.5.3 (`com.google.zxing:core`) | Reads QR codes and barcodes, on the phone | Apache License 2.0 |
| OkHttp 4.12.0 and Okio (`com.squareup.okhttp3:okhttp`, full version only) | Talks to your own WebDAV cloud server | Apache License 2.0 |
| Open Library and Crossref (online, full version only, only when you tap Look up) | Book and article details for PDF details | Open data (CC0 and public facts) |
| Open Food Facts (online, full version only, only when you tap Look up) | Product names for barcodes | Open Database License (data) |
| OpenCV 4.9.0 (`org.opencv:opencv`) | Finds the page edges and applies the 14 scan filters, on the phone | Apache License 2.0 |

## Currency rates (full version, optional)
Exchange rates come from frankfurter.dev, which republishes European Central Bank reference rates. Requested only when you tap Convert.

## Spelling check for scan names (full version, optional, off by default)
The short scan name (never the page) can be sent to the public LanguageTool service (api.languagetool.org) to fix small reading mistakes. Only when you turn it on in Settings.

## Text reading language files (full version, optional downloads)
Language files come from the Tesseract projects tessdata_fast and tessdata_best (Apache License 2.0), downloaded only when you tap Download in Scan languages, from fixed commits, and checked with a SHA-256 before use.

## Windows app (separate `windows` branch)
The Windows version uses JetBrains Compose Multiplatform (Apache License 2.0), Apache PDFBox 3.0.5 (Apache License 2.0), Tess4J 5.13.0 with Tesseract (Apache License 2.0) and OpenCV 4.9.0 through `org.openpnp:opencv` (Apache License 2.0). The full list with versions is in `docs/DEPENDENCIES.md` on that branch.
