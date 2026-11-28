# InkWave: Material 3 Expressive conversion, handoff report 4

Date: 2026-11-28. Package com.inkwave.app. Main at 28b25a8 (build 142 green) plus this report.

## 1. Goal and rules (Jaikishan)
- Convert every pixel of InkWave to the new Material 3 Expressive look, keeping InkWave's own identity (cookie shapes, Theme Studio, accent colors, fonts): Google's quality underneath, InkWave's personality on top, a little bolder.
- Work in batches of two features, each finished completely, only after a clear "yes".
- Everything visible needs English and Russian (tr(en, ru)). No tick marks (use words or dots). Never call the app or work "cheap".
- All work now happens on main through short feature branches, fast forwarded to main once the GitHub build is green (no force pushes).

## 2. Status by screen (17 screens)
Done (14): Home, Library, Camera, Scan editor, Office viewer, Backup and Restore, Settings hub, App lock settings, PIN lock screen, Notifications, Markup, Sign, EditPdf, Tools.
Left (3 screens plus helpers):
1. Main.kt dialogs and 7 native view styling spots.
2. DriveBackupActivity.kt: uses shared pieces, needs a visual check.
3. ThemeStudio.kt: Compose already; 8 hard coded shapes do not follow the shape style.
4. Helpers: InkDialogs.kt (3 raw dialog buttons), Theme.kt (native theme helper).
Final sweep: raw Material widgets still present in finished files (InkHome, ScanEdit, InkUi, OfficeView, ExpKit). Optional, needs approval: unify ExpressiveUi.kt with ExpKit.kt/ExpMotion.kt.
About 25 other files are logic only (backup, OCR, filters, Office engine, search, printer, workers) and need no conversion.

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
