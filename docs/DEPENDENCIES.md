# Dependency record

Every library and bundled file InkWave ships. `scripts/deps.py check` runs in the Check workflow and fails when a library in `app/build.gradle.kts` or `core/build.gradle.kts`, or a file in `app/libs`, is missing here. Each build also writes `sbom.json` (CycloneDX, direct libraries only, transitive libraries are not listed) next to the APKs.

To add or change a library: edit the build file, then update the row below (version, source, licence, checksum), then run `python3 scripts/deps.py check`.

## Libraries from Maven Central or Google Maven
| Coordinate | Source | Licence | Flavour |
| --- | --- | --- | --- |
| androidx.graphics:graphics-shapes:1.0.1 | Google Maven | Apache-2.0 | both |
| com.google.ai.edge.litert:litert:1.4.0 | Maven Central | Apache-2.0 | both |
| org.opencv:opencv:4.12.0 | Maven Central | Apache-2.0 | both |
| com.google.zxing:core:3.5.3 | Maven Central | Apache-2.0 | both, also `core` module |
| org.bouncycastle:bcprov-jdk15to18:1.87 | Maven Central | Bouncy Castle (MIT style) | both |
| org.bouncycastle:bcpkix-jdk15to18:1.87 | Maven Central | Bouncy Castle (MIT style) | both |
| org.bouncycastle:bcutil-jdk15to18:1.87 | Maven Central | Bouncy Castle (MIT style) | both |
| androidx.compose:compose-bom:2026.11.01 | Google Maven | Apache-2.0 | both (sets the Compose versions below) |
| androidx.compose.ui:ui | Google Maven, version from the BOM | Apache-2.0 | both |
| androidx.compose.foundation:foundation | Google Maven, version from the BOM | Apache-2.0 | both |
| androidx.compose.animation:animation | Google Maven, version from the BOM | Apache-2.0 | both |
| androidx.compose.material3:material3 | Google Maven, version from the BOM | Apache-2.0 | both |
| androidx.activity:activity-compose:1.9.0 | Google Maven | Apache-2.0 | both |
| androidx.biometric:biometric:1.1.0 | Google Maven | Apache-2.0 | both |
| androidx.fragment:fragment:1.8.5 | Google Maven | Apache-2.0 | both |
| androidx.core:core-ktx:1.13.1 | Google Maven | Apache-2.0 | both |
| com.google.android.gms:play-services-auth:22.0.0 | Google Maven | Google terms, see NOTICE.md | full only |
| com.squareup.okhttp3:okhttp:4.12.0 | Maven Central | Apache-2.0 | full only |
| com.google.mlkit:translate:17.0.3 | Google Maven | ML Kit terms of service (not Apache-2.0); language models are downloaded by the app when the person uses offline translation | full only |
| androidx.work:work-runtime-ktx:2.9.0 | Google Maven | Apache-2.0 | full only |

Test only: junit 4.13.2 (EPL-1.0).

## Bundled files in `app/libs`
| File | What | Upstream version | Size | SHA-256 |
| --- | --- | --- | --- | --- |
| pdfbox.aar | PdfBox Android port, package `com.tom_roush.pdfbox` | 2.0.27.0 (from the project history, not re-verified against the upstream release) | 3,254,019 bytes | 30277f879cfd571db2a137582c95516a0d4ea6778e945519bc58ca93d57d88c7 |
| tess.aar | Tesseract4Android, package `cz.adaptech.tesseract4android`, arm64-v8a used | Tesseract4Android 4.9.0, official JitPack release (see NOTICE.md) | 12,848,454 bytes | bce5d6413a1a5ae3d7240033fbbc851ba3217d0a08d9769400e17a077f42cb2a |

## Bundled assets
| File | SHA-256 |
| --- | --- |
| app/src/main/assets/tessdata/eng.traineddata | 7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2 |
| app/src/main/assets/tessdata/rus.traineddata | e16e5e036cce1d9ec2b00063cf8b54472625b9e14d893a169e2b0dedeb4df225 |
| app/src/main/res/font/font_comfortaa.ttf (OFL-1.1) | 0fc3f45dc48b614db9c39181502544b37217ecbf8bee2fb35886992bc96c5bd3 |
| app/src/main/res/font/font_manrope.ttf (OFL-1.1) | 3ae11c49db0455a3cc33e37d380f20fdb8c7f8b41dc07625c177e3d87a9d6ae6 |
| app/src/main/res/font/font_nunito.ttf (OFL-1.1) | bb55a5ca5c2042335b3991af27c4d0705d0ef41cac6164ac737fd8f2a1e85207 |

## Models downloaded at build time (`scripts/fetch_models.sh`, SHA-256 pinned there and checked)
| File | Source | SHA-256 |
| --- | --- | --- |
| selfie_segmenter.tflite | Google MediaPipe models | 191ac9529ae506ee0beefa6b2c945a172dab9d07d1e802a290a4e4038226658b |
| fairscan_segmentation.tflite | pynicolas/fairscan-segmentation-model v1.2.0 | 96e14d7e610dd0c27b768b228fbc553b4ec119ebe68f3a3594029a25400691d2 |

## Optional language packs (downloaded by the user, full flavour)
Pinned in `core/.../ModelPacks.kt`: tessdata_fast commit 87416418657359cb625c412a48b6e1d6d41c29bd and tessdata_best commit e12c65a915945e4c28e237a9b52bc4a8f39a0cec, every file checked by SHA-256 before it is installed.
<<<<<<< HEAD

## Windows app (`windows/` build, not shipped in the APK)
| Coordinate | Source | Licence | Flavour |
| --- | --- | --- | --- |
| org.apache.pdfbox:pdfbox:3.0.5 | Maven Central | Apache-2.0 | Windows app |
| org.jetbrains.compose:compose (desktop, material3) 1.9.0 | Maven Central, Google Maven | Apache-2.0 | Windows app |
| net.sourceforge.tess4j:tess4j:5.13.0 (Tesseract OCR for Java, needs the Microsoft Visual C++ Redistributable) | Maven Central | Apache-2.0 | Windows app |
| org.openpnp:opencv:4.9.0-0 (OpenCV with Windows natives) | Maven Central | Apache-2.0 | Windows app |
=======
>>>>>>> main
