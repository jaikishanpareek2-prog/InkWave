# InkWave audit and repair report, 2026-11-29

Final state: main at 5eb26c4. Build 161 and Check 18 both green. APK: https://github.com/jaikishanpareek2-prog/InkWave/releases/tag/b161-46285502881
Signing: release key, certificate SHA-256 272c33b69f68e07ae3e1899570accbc2d5398c51b29ef2fa76d6630e79e711e1 (verified by apksigner in CI). Version 1.2.0-dev.161, version code 1161.
Main was only moved by normal fast forward commits. No force push was used. No official release was published (no v* tag exists).

Method and limits: everything was done by reading the source and by GitHub Actions (compile, lint, unit tests, apksigner). No phone or emulator was available, so nothing below is verified on a device.

## 1. Original issues found
Force push in push.sh; feature branches publishing "latest" releases; silent debug signing fallback; lint manual and non-blocking, no tests; printer ignored page ranges; fixed versionCode 2; unfilled OFL licence; outdated README and NOTICE; no Gradle wrapper; Bouncy Castle 1.72 with 12 known advisories; half-restored documents; shared temp files in backup and OCR; App Lock content visible in recents and screenshots; lockout could last too long after a clock change.

## 2. Status of each item
| Item | Status |
| --- | --- |
| push.sh force push removed, fast forward only, refuses off main | FIXED BUT NOT FULLY VERIFIED (script not run) |
| Builds only from main; feature branches no longer publish | FIXED AND VERIFIED |
| Official release workflow (tag v*, on main, signing required, checksum) | FIXED BUT NOT FULLY VERIFIED (never run, needs a tag) |
| No silent debug signing for official releases | FIXED AND VERIFIED (code path) / release workflow unrun |
| Signature verified before publish, key and cert shown in notes | FIXED AND VERIFIED |
| CI checks: unit tests, debug build, lint, no continue-on-error on checks | FIXED AND VERIFIED |
| 3 lint errors (lock back button, OCR constants) | FIXED AND VERIFIED (lint passes) |
| Monotonic version code and clear dev version names | FIXED AND VERIFIED |
| Upgrade install over the old APK | NOT FIXED / BLOCKED: needs a device. Signing key is unchanged (release key) |
| Printer page ranges | FIXED BUT NOT FULLY VERIFIED (selection logic unit tested; real print job not tried) |
| OfficeActivity only accepts content:// | FIXED BUT NOT FULLY VERIFIED |
| Gradle wrapper 9.6.0, CI uses it with validation | FIXED AND VERIFIED |
| Material 3 Expressive on all 17 screens | FIXED BUT NOT FULLY VERIFIED (source and compile; no visual check) |
| Drive backup friendly errors; auto backup retry cap | FIXED BUT NOT FULLY VERIFIED |
| Restore atomic per document and signature; serialized export and restore; safe local write | FIXED BUT NOT FULLY VERIFIED (path rules unit tested; flow not) |
| Backup integrity, path safety, limits, staging, duplicates | INVESTIGATED, NO CHANGE REQUIRED |
| OCR language data setup, one OCR job at a time | FIXED BUT NOT FULLY VERIFIED |
| App Lock: FLAG_SECURE, lockout cap, saved failed tries | FIXED BUT NOT FULLY VERIFIED (lockout rules unit tested) |
| App Lock flash of content before the lock screen | NOT FIXED: needs a device test, risk of locking out |
| App Lock lockout can be shortened by moving the clock forward | NOT FIXED |
| No PIN reset or recovery | INVESTIGATED, NO CHANGE (by design, documented as a limitation) |
| Bouncy Castle 1.72 to 1.87, with 3 protect/unlock tests | FIXED BUT NOT FULLY VERIFIED (tests pass; not tried on a phone) |
| Other dependencies (activity, core, work) | INVESTIGATED, NO CHANGE REQUIRED (no known vulnerabilities; not upgraded blindly) |
| targetSdk 33 | NOT FIXED: needs device testing before any raise |
| OFL licence notices from the fonts' own metadata | FIXED AND VERIFIED |
| README (EN and RU) and NOTICE match the real build | FIXED AND VERIFIED (reviewed against source) |
| Licence texts for Leptonica, libjpeg, libpng, Bouncy Castle; exact versions of tess.aar and pdfbox.aar | NOT FIXED (marked TODO in NOTICE.md) |
| Camera capture, edge detection, auto and manual crop, perspective correction | NOT FIXED: not reviewed in this audit |
| Full regression test plan on a device (scan, PDF tools, Android 8, ARMv7) | BLOCKED: needs a device |
| Stray AndroidManifest.xml.before_internet in repo | NOT FIXED (left, harmless) |
| Old branches on GitHub | NOT FIXED: sandbox cannot delete branches |

## 3. Tests that exist now (all pass in CI, Check 18)
PrintPageSelectionTest (10), BackupPathTest (6), AppLockLockoutTest (3), PdfProtectionTest (3).
Not covered by automated tests: export and restore flow, OCR, camera, the UI, Drive.

## 4. Security notes
Backups are plain ZIP files (not encrypted by InkWave); Drive copies go to the private app folder. allowBackup=false stays (InkWave has its own backup). Exported components: launcher, OfficeActivity (view intents for Word, Excel, PDF). INTERNET is used only for optional Drive backup. No analytics or tracking.

## 5. What a backup contains
Documents, library list (folders, favorites), saved signatures. Not themes or settings, notification settings, the App Lock PIN, or OCR data.

## 6. Where to look
docs/HANDOFF-M3-Expressive.md (design work), README.md, NOTICE.md, .github/workflows (build, check, release).

## 7. Recommended next steps
1. Install build 161 and test: print one page, a range and two ranges; protect and unlock a PDF; backup and restore with several documents; App Lock (recents preview); open a Word, Excel and PDF file from another app.
2. Delete the old branches on GitHub (Branches page).
3. Review camera edge detection and cropping.
4. Decide on the App Lock launch flash fix and a reboot-proof lockout timer.
5. Add missing licence texts and library versions to NOTICE.md.
6. When ready for an official release, push a tag such as v1.2.0.
