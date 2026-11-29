# InkWave handoff: audit and repair mission (report 5)

Date: 2026-11-29. Repo jaikishanpareek2-prog/InkWave, package com.inkwave.app. Main at 83baf50 (build 167 and Check 24 green), plus this document.
Earlier reports: docs/HANDOFF-M3-Expressive.md (design work) and docs/AUDIT-REPORT-2026-11-29.md (first audit).

## 1. How we work (Jaikishan's rules)
- One branch only: main. Small commits straight to main (option A, his decision). Never force push, never rewrite history, never delete user data.
- Two items at a time, wait for a clear "yes" before building. Soft, short replies, no hyphens in prose, English and Russian for everything visible, no tick marks in the UI, never call the app "cheap".
- The sandbox has no phone and no Android SDK: GitHub Actions compiles, lints and runs unit tests (about 7 to 9 minutes). Nothing is verified on a device; label such fixes "fixed but not fully verified".
- The sandbox cannot delete GitHub branches. Old branches still exist (feature/m3-*, audit/phase1-2, fix/*, theme/*): Jaikishan can delete them on GitHub.
- Official releases come only from a v* tag on the tip of main (workflow release.yml). No official release exists yet; none may be published without his approval.

## 2. Mission 2 checklist (his second audit document)
| Item | Status |
| --- | --- |
| A. Office XML security (SafeXml: DTD and entities rejected in every encoding, 40 MB limit, parser features where supported) | FIXED AND VERIFIED by tests (JVM parser, not Android's) |
| B. ZIP limits (all entries counted, 10,000 entries, 400 MB total, ratio guard, duplicates, bad names) | FIXED AND VERIFIED by tests |
| 3A. Global version code (100000 + commit count via scripts/version.sh; build 166 = 100163; old codes were below 1300) | FIXED AND VERIFIED |
| 3B/C. Signing pinned to certificate 272c33b6...e711e1; tests and lint gate builds and releases; release workflow order; package and version code check (scripts/verify_apk.sh) | Build workflow VERIFIED. release.yml NOT VERIFIED (never run, needs a tag) |
| 3D. get.sh finds the build of the exact commit, checks success, size and APK shape, never installs | NOT VERIFIED (not run on Termux) |
| 9. push.sh shows changes and asks y/N, fast forward only, refuses off main | NOT VERIFIED (not run) |
| 4. Camera URI grant, clipData, null URI, cleanup, restart safe, no loss on failed copy | FIXED BUT NOT FULLY VERIFIED (needs two camera apps) |
| 5. Printer: unknown page count can no longer print everything; PdfBox fallback counter; 16 tests on real generated PDFs | FIXED AND VERIFIED on generated PDFs; real print job NOT TESTED |
| 6. App Lock: injectable clock, monotonic lockout, reboot handling, flash before lock screen | NOT DONE (next batch) |
| 7. Bitmap ownership and cleanup (only 1 recycle() in scan files; high risk, needs care) | NOT DONE |
| 8. Backup and restore: more tests (corrupt archive, interrupted, duplicate restore, legacy), explain SHA-256 is integrity, not encryption | PARTLY DONE earlier (atomic restore, path tests); the extra tests NOT DONE |
| 10. Lint: 165 findings to classify and fix; targetSdk plan | NOT DONE |
| 11. Licences: exact upstream versions, Leptonica, libjpeg, libpng and Bouncy Castle texts | NOT DONE (TODO in NOTICE.md) |
| 12-16. Regression pass, final report | NOT DONE; needs his phone testing |

## 3. Key technical facts
- Compose UI with Material 3 1.5.0, AGP 9.5.0, Gradle 9.6.0 wrapper, Kotlin Compose plugin 2.2.21, compileSdk 37.1, minSdk 26, targetSdk 33. Bouncy Castle 1.87 from Maven Central (was 1.72 with 12 advisories).
- Tests (JVM unit tests, all green): PrintPageSelectionTest, PrintOutputTest, BackupPathTest, AppLockLockoutTest, PdfProtectionTest, SafeXmlTest, OfZipTest.
- Version code rules: INKWAVE_VERSION_CODE is required in CI (build fails without it). Check.yml asserts it is above 100000, above the old range and deterministic. Release workflow also refuses a code lower than any published one (release notes carry "Version code: N").
- Files added this mission: SafeXml.kt, PdfPageSubset.kt, scripts/version.sh, scripts/verify_apk.sh. OfZip in Office.kt now has Limits.
- App Lock today: PBKDF2 PIN, biometric, lockout via System.currentTimeMillis (wall clock, capped at 10 minutes), FLAG_SECURE while the lock is on, lock screen opens after the page has started showing (flash). Lockout rules are in AppLockPrefs.waitMsForFails.
- Backups: ZIP with manifest and SHA-256 (integrity only, not encryption). Contains documents, library list, signatures. Not themes or settings, notification settings, the App Lock PIN, or OCR data.
- Camera: Camera2 for the built in camera; no automatic edge detection exists (crop frame starts at a 4 percent inset and is moved by hand).

## 4. What to do next (in this order, two items at a time, ask first)
1. App Lock: clock abstraction (elapsedRealtime plus boot count; after a reboot restart the stored wait), tests with a fake clock, then the overlay approach for the flash (opaque view above the content until unlocked, removed on any resume where the session is unlocked). Warn that the flash fix needs his phone test because a mistake could lock him out.
2. Backup and restore tests, then document SHA-256 versus encryption in the README (already says plain ZIP).
3. Lint review of the 165 findings (real fixes versus documented exceptions), then bitmap ownership with care (never recycle a shared bitmap).
4. Licence completion and exact library versions; update README and audit reports to the real commit and build.
5. Optional: automatic page edge detection (new feature, needs his yes), motion setting for the wavy bar and ring, targetSdk upgrade plan.

## 5. What only Jaikishan can do (needs a device)
Install the latest build and test: print one page, a range and two ranges; protect and unlock a PDF; backup and restore with several documents; App Lock and the recents preview; open Word, Excel and PDF files from other apps; phone camera option with two camera apps; look at every screen in dark and light mode and send screenshots of anything off. Delete the old branches on GitHub. Decide when to push a v* tag for the first official release (it will be the first run of release.yml, so treat it as a test).
