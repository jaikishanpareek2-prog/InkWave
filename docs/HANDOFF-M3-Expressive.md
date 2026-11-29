# InkWave: Material 3 Expressive conversion, handoff report 4

Date: 2026-11-28. Package com.inkwave.app. Updated 2026-11-29 at commit eef123a (build 151 and Check 8 green). Single main branch, no feature branches.

## 1. Goal and rules (Jaikishan)
- Convert every pixel of InkWave to the new Material 3 Expressive look, keeping InkWave's own identity (cookie shapes, Theme Studio, accent colors, fonts): Google's quality underneath, InkWave's personality on top, a little bolder.
- Work in batches of two features, each finished completely, only after a clear "yes".
- Everything visible needs English and Russian (tr(en, ru)). No tick marks (use words or dots). Never call the app or work "cheap".
- All work now happens on main through short feature branches, fast forwarded to main once the GitHub build is green (no force pushes).

## 2. Status by screen (17 screens)
All 17 screens are now in the new look: Home, Library, Camera, Scan editor, Office viewer, Backup and Restore, Drive backup, Settings hub, App lock settings, PIN lock screen, Notifications, Markup, Sign, EditPdf, Tools, Main dialogs, Theme Studio.
Notes from the final check (from reading the source; not verified on a device):
- Main.kt still contains an older native View home as a fallback that is never reached while the Compose home (setInkHome) runs.
- Theme Studio keeps fixed shapes inside its small preview mockups on purpose (they preview a chosen style, not the current one). Its bottom sheet uses 32dp.
- Drive backup was already built from the shared pieces; error messages are now short and friendly (no raw exception text).
- Still optional and needing approval: unify ExpressiveUi.kt with ExpKit.kt/ExpMotion.kt; sweep raw Material widgets in finished files.

## 3. Batches shipped
- 1 and 2: theme (MaterialExpressiveTheme, MotionScheme.expressive, full color roles, shape mapping), InkUi (press spring 0.95, shape morph, 56dp buttons, 64dp FAB, 48dp chips, bold rows), ExpressiveUi (ExWaveBar, ExTitle, ExToggle, ExSearch, ExFloatingPill), ScUi, Library.
- 3: Home polish, Scan editor, Camera.
- 4: Office viewer, Backup and Restore.
- 5 (build 137): App lock (bold 40 title, round tonal back, springy 20dp dots, 68dp bold keys, OK key says "OK"), Notifications (round back, InkSwitch).
- 6 (build 139): Markup (48dp chips, plain tool names EN/RU, 44dp swatches with spring ring), Sign (same panels), SgBigButton 56dp.
- 7 (build 142): EditPdf (pill native chips, thicker swatch ring, 52dp EpBigButton with shape token, text field shape), Tools (56dp buttons, 48dp chips, 32dp sheet and dialog corners, bolder undo bar).

## 4. Technical notes
- Compose only except native View screens (Camera.kt, Tools.kt, EditPdf.kt). Native palette (NativeInkPalette) has only bg, surface, surface2, primary, onPrimary, text, subtle, outline: no surface3 (this broke build 141 once).
- Ink.colors has secondaryContainer but not onSecondaryContainer (use Ink.colors.text). InkSwitch takes only (checked).
- Tokens: Ink.colors, Ink.shapes (small, medium, large, card, cardAlt, button, chip, sheet, hero), Ink.motion, Ink.cfg, ShapeStyle (CLASSIC, SOFT, EXPRESSIVE, ROUNDED, PILL, SHARP).
- Springs: spatial (0.8, 380), fastSpatial (0.6, 800), slowSpatial (0.8, 200), effects (1.0, 1600).
- Toolchain: AGP 9.5.0, Gradle 9.6.0, Kotlin Compose plugin 2.2.21, Compose BOM 2026.11.01 (Material 3 1.5.0), compileSdk release(37){minorApiLevel=1}, minSdk 26, targetSdk 33, useLegacyPackaging = true.

## 5. Build and release workflow
- No Android SDK in the sandbox, so GitHub Actions compiles (about 6 minutes) and publishes a private release b<run>-<id> with inkwave.apk. A push to main also builds.
- build.yml triggers list branch names; add each new feature branch.
- Per batch: branch from origin/main, edit, commit, push, wait for green, check main has not moved (git ls-remote), then git push origin <branch>:main (fast forward only).
- gh works over REST only. The stop hook's "unpushed commits" alarm is false (shallow clone): verify with git ls-remote.
- Commit trailers: Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com> and Claude-Session: https://claude.ai/code/session_011ZeMVBbXtvjNyqcnBshGUj

## 6. Open items and risks
- Nothing is visually verified by the assistant (no device). Jaikishan tested build 116 only; builds 117 to 142 need his testing, especially App lock keypad, Markup chips, Sign, EditPdf chips.
- Old branches left in place: feature/m3-expressive, feature/m3-merged, feature/m3-batch5 to 7, fix/print-and-backup-restore-ui, fix/restore-printer-tab, theme/consistent-settings-tools. Delete only if he asks.
- Watch: Markup tool chips in Russian on small screens; PIN keypad on short phones.

## 7. Next steps (ask "yes" first)
1. Batch 8: Main dialogs and Drive backup.
2. Batch 9: Theme Studio, InkDialogs, Theme.kt, then the final sweep.
3. Optional helper set unification, then a last full report.

## 8. Audit work since report 4 (all on main, CI green)
- push.sh is fast forward only; builds only from main; official releases only from a v* tag on main with a required signing key (release.yml); APK signature verified; build notes show the signing key and certificate SHA-256.
- Version code = 1000 + CI run number; dev versionName 1.2.0-dev.N.
- Check workflow (unit tests, debug build, lint) runs on every push and pull request; 3 lint errors fixed.
- Printer respects page ranges (PrintPageSelection, 10 unit tests); not yet tried on a real printer job.
- OfficeActivity accepts only content:// links.
- Gradle wrapper 9.6.0 added; CI uses it with wrapper validation.
- Still to do: backup and restore audit, OCR concurrency and temp files, App Lock review (screenshots and task preview), dependency review, README, NOTICE, OFL licence text, a full final report.
- Old branches remain on GitHub (the sandbox cannot delete branches); delete them on GitHub.
