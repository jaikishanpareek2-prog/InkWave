# InkWave handoff (13 Dec 2026)

Repo `jaikishanpareek2-prog/InkWave` (public, GPLv3), package `com.inkwave.app`. Built only through GitHub CI, nothing is device tested. Owner builds in Termux on a Galaxy A12.

## How we work
- Propose a batch, wait for a clear "Yes", build, push to main, wait for all 3 checks green, short warm report.
- Reports in English, Russian for everything visible in the app. No hyphens in prose, few emojis, honest limits.
- Every build gives `inkwave.apk` (full) and `inkwave-free.apk` (no internet). Every tool must work free, for life.
- Checks: "Build InkWave", "Check InkWave", "Core on Windows and Linux". Failure log: `gh run view <id> --log-failed`.
- Branch deletion is blocked by the proxy: the owner deletes branches on GitHub himself.

## Done
- UI refinement phases 0 to 7 (InkSpec, state panels, bottom bar, My scans grid/list, landscape page editor, PDF zoom, Privacy and About pages, 48 dp actions).
- 14 new OpenCV scan filters (`CvFilters.kt`), old filter code removed.
- Material 3 Expressive migration: buttons, chips, toggles, switch, slider, top bar, loading and wavy progress.
- Home cleanup: hero Scan card removed, greeting and date at top right, six most used tools in Quick actions.
- Settings is a grouped list. Motion and Language are in Accessibility, Printer is in Documents. Make it yours is a plain list. 9 palettes with round 3 colour swatches.
- Bottom bar is the plain Material 3 NavigationBar with Scan highlighted in the middle (the official ShortNavigationBar showed only one item).
- Branch `lotus`: snapshot of the old layout, own releases (`lotus<run>-<id>`).
- Audit fixes: scan file provider path boundary (`PathGuard` plus tests), WebView hardening (no mixed content, only http, https, about), "Coming soon" fallback removed, lint summary shows OldTargetApi, Dependabot for Actions.

## Remaining
1. **Target SDK 33 to current.** Test notifications, media and document access, background work, edge to edge. Own batch.
2. **Licences and provenance (release blocker).** Exact `tess.aar` origin and traineddata variant; licence texts for Leptonica, libjpeg, libpng, Bouncy Castle (see `NOTICE.md` TODOs); decision on ML Kit Translate and the GPL additional permission; full transitive SBOM.
3. **Pin GitHub Actions to commit SHAs** (checkout, setup-java, setup-gradle, wrapper-validation, upload and download artifact). Needs real SHAs from GitHub.
4. **Device tests.** No androidTest suite. Smoke tests: camera and crop, large multipage PDF, OCR, backup and restore, app lock, free build offline, WebDAV and Drive.
5. **Big files to split carefully:** Office.kt, OfOld.kt (check whether still used), ScanEdit.kt, Camera.kt, InkHome.kt, ToolActivityParts.kt, ThemeStudio.kt.
6. **Old UI.** Office.kt and OfOld.kt use legacy views; PDF editor and crop screen are not restyled; about 11 screens could use the shared header (advised not yet). Screenshot baselines for light, dark, OLED, large fonts, Russian.
7. **Small items:** Language Back button returns to the Settings list instead of Accessibility; raw threads in Drive and WebDAV; arm64 only (state it in store text).
8. **Owner to do:** delete 7 merged branches on GitHub (audit/phase1-2, feature/m3-batch5, 6, 7, feature/m3-expressive, feature/m3-merged, feature/pageops33). Keep windows, fix/print-and-backup-restore-ui, fix/restore-printer-tab, theme/consistent-settings-tools, lotus.
9. Waiting for screenshots of Home, Settings, Make it yours, Colors and My scans to check the latest UI.
