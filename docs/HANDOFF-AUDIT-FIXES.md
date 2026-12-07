# InkWave: audit and repair handoff for the next Claude session

Written 2026-12-01, updated 2026-12-04 (see section 000 first). Repo: github.com/jaikishanpareek2-prog/InkWave (private), package com.inkwave.app. Main is at 0f85ecb (Build and Check both green). This file is also in the repo as docs/HANDOFF-AUDIT-FIXES.md.

Read this whole file before touching anything. Part 1 to 4 tell you who the user is, the rules, and the exact state. Part 5 is the work still open, in order. Part 6 lists traps I hit. The appendix is the full problem audit with a status for every item.

---

## 00000. Update 2026-12-07 (batches 16 to 27 of features, read first)

All pushed with CI green. Nothing is tested on a device. Rules unchanged: propose 2 features, wait for a clear "Yes", very short warm replies, no hyphens in prose, English and Russian for everything visible, every feature complete with its internet part (full flavour only). Every build must make two files: inkwave.apk (internet) and inkwave-free.apk (no internet).
- Scanner: PageFinder.kt (OpenCV edges plus FairScan TFLite mask in PageModel.kt, own DocDetect as backup), live outline, Auto capture, Auto crop. Models are fetched in CI by scripts/fetch_models.sh with pinned SHA-256 (assets/models is gitignored).
- Tools added (ids in TOOLS must stay in ascending order, the list is indexed by position): 21 Scan codes (QrActivity, CodeParse, CodeDecode, QrOnline), 22 Fill form (FormFillActivity), 23 PDF details (MetaActivity, MetaId, MetaOnline), 24 Cloud folders (WebDAV, full only), 25 Receipts and cards (DocReadActivity, DocFields, Fx), 26 Batch queue (BatchActivity, BatchLogic, BatchPdf), 27 Recovery center (RecoveryActivity, uses ScanTrash, ScanDraft, EditDraft, LibraryStore .bak), 28 Extra reading (ModelsActivity, ModelPacks, PackFetch, full only).
- Online pattern: the same object in src/full and src/free with `const val available` (QrOnline, MetaOnline, CloudDav, Fx, NameOnline, PackFetch). Pure logic stays in main with JVM tests.
- Viewer: bookmarks (BookmarkLogic), reading look (ReadingLook). Widgets.kt: Scan and Recent widgets. Compress has size choice and before and after.
- Smart names: NameSuggest (receipt, invoice, contract, statement, ID, certificate, ticket) names the scan and adds a tag; optional online typo fix NamePolish plus NameOnline (LanguageTool, short name only, off by default). Settings has Smart tags and the online switch.
- Accessibility: scTap has a role and 48 dp targets when touch exploration is on; ScRound takes a description; headings, switch state, selected chips, live busy text. Reduce motion follows the system animation scale (already existed).
- Extra reading downloads: tessdata_fast (language packs) and tessdata_best (English and Russian) pinned to commits and SHA-256 in ModelPacks.kt. A downloaded file goes to files/ocr/tessdata, Delete lets OcrData copy the bundled one back. Extra languages show as chips in the scan text dialog.
- Cleanup: get.sh uses ~/storage/downloads (fallback /sdcard/Download) and also fetches the free APK; build.yml split into a read only build job and a publish job that alone has contents: write (the signing key never reaches the job that can write); lint now also checks release builds.
- Core module: core/ (Kotlin JVM, package com.inkwave.app) holds the pure logic and its tests (DocFields, BatchLogic, NameSuggest, NamePolish, TitleGuess, CodeParse, CodeDecode, MetaId, LibraryOrder with ScanItem, LibraryStore, ScanTrash, ModelPacks, LockoutLogic, PrintPageSelection, DocDetect, IdPhotoLogic, DavParse, SafeXml, DeviceChecks). app depends on it. .github/workflows/core.yml runs ./gradlew -p ci-core :core:test on Windows and Linux with no Android SDK. DeviceCheckActivity (Settings, About) is the in app phone checklist.
- Audit fixes (docs/ChatGPT audit 2026-12-07): ImageBounds (exact image fit), ImportBudget (PDF import space), undo for rotate and crop (ScanEdit rememberEdit), TextMatch (word start search), IndexPrefs switch, LocalFolderBackup.pruneNote, free flavour tests in all workflows (FreeContractTest, FullContractTest), Diag/DiagLog (every catch Throwable calls Diag.handle(e) first; keep doing that), activities unlocked for rotation with configChanges (see manifest), PageFrame width cap in ScUi.kt. Still open from that audit: splitting the giant files, design system contract, SBOM and dependency provenance, target SDK review, real TalkBack and device tests.
- Still open: Windows app screens (the core and CI base exist); user decisions (public repo for Orion, delete old b1 to b220 releases, bottom navigation, default language, auto rename now exists with an off switch, v1.0.0 timing, old branches, reviewing internal docs); a device test of everything; ISBN and WebDAV never tried against real services.

---

## 0000. Update 2026-12-05 (batches 7 to 15, read first)

All pushed with CI green (Build InkWave and Check InkWave). Nothing was tested on a device by Claude. The user installs the APK and checks the "please check" lists.
- Batch 7 to 10: photos to PDF (PhotoPdf.kt), viewer search, contents, pages overview, password PDFs, resume (PdfViewer.kt, PdfViewerExtras.kt), Edit PDF drafts (EditDraft.kt), signature cleanup, saved PDF dialog (ResultUi.kt).
- Batch 11: StampKit.kt (watermark and page number options, live preview), ProtectOpts.kt (print, copy, edit limits with a random owner password).
- Batch 12: LibraryOrder.kt (LibSort, LibTags), tags stored as "T<TAB>id<TAB>tag" lines in library.txt (older versions ignore them), select all, share many, scrolling bulk bar.
- Batch 13: BackupCrypto.kt (chunked AES 256 GCM, PBKDF2; file starts with INKWAVEENC1), BackupArchive RestoreMode (KEEP_MINE, REPLACE, KEEP_BOTH with id remap "-copy"), BackupVersions.kt and LocalFolderBackup.kt (SAF folder, dated names, prune, daily FolderBackupWorker without password), LockDelay in LockoutLogic.kt, auto fingerprint on the lock screen.
- Batch 15: product flavours "full" and "free" (src/full has Drive code, INTERNET and DriveBackupActivity; src/free has a stub CloudBackup). CI builds both; inkwave.apk is full, inkwave-free.apk is free; scripts/verify_apk.sh --no-network checks that the free APK has no INTERNET permission and no Google code. Dev builds are pre-releases, newest 10 kept. SigDialogs.kt (ComposeOverlay) replaced the old View pop-ups; InkDialogs.kt and TouchPad.kt were deleted. Gradle task names now carry the flavour (assembleFullRelease, lintFreeDebug, testFullDebugUnitTest). A pinned androidx.fragment 1.8.5 is needed because lint fails without the Drive library in the free flavour.
- Still open: old dev releases b1 to b220 are not pre-releases and were not deleted (user decision); PdfPageSubset still loads in memory; BackHandler shim kept; screenshots; public repo and Orion listing (user decisions); batch 14 (ID photo background, Smart Erase: needs open models and licence check); batch 16 (core extraction, Windows).

## 000. Update 2026-12-04 (newest, read this first, then section 00)

Head of main: de950a3 (Build and Check green). Nothing has been tested on a device by Claude. The user installs each APK himself and reports back. Free plan: replies must stay very short.

### Where the work stands
A full audit of every file was written on 2026-12-04 (docs/FULL-AUDIT-2026-12-04.md, 16 batch plan in its section 10). Batches 1 to 6 are DONE and pushed. The user says "Yes" before each batch; always propose the next one and wait.

| Batch | What | Commit |
|---|---|---|
| 1 | Stop silent work loss: Leave on the arrow, confirm before marks are removed, honest save results, delete signature confirm | 7cdf8e4 |
| 2 | Information vs action look | 421c977 |
| 3 | My scans: tap opens, grouped action menu, load off main thread | e1e45c9, 6621df5 |
| 4 | Search: Home finds scans by name and text, OCR text saved per scan | b83eab1 |
| 5 | In-app language, Accessibility page, text size | 67769b6 |
| 6 | Camera: tap to focus, grid, shutter haptic and blink, page strip with retake and delete, safe mode switch | 7b55452, de950a3 |

### What each batch added (new code and rules to keep)
- Batch 2 look rules (ScUi.kt, InkUi.kt): ScPill is INFORMATION only: flat, outlined, small grey text, never pressable (a `tone` makes it filled for the Compare hold button). ScChip is the filled ACTION chip. InkRow has `action` (coloured icon badge, only for pressable rows) and `chevron` (arrow for rows that open another screen); information rows show a plain icon. InkSection header icon is small and plain. ScRow shows a chevron unless danger. inkClick fades to 0.8 alpha while pressed (works with reduced motion). Pass `action = true` on every InkRow that you make clickable.
- Batch 3 (Library.kt): tapping a card calls openPdf; the ⋯ button opens ActionsDlg with groups (Open and edit, Share and print, Organise). load() reads library.txt, trash and scan folders on a Thread and applies the result on the UI thread guarded by loadGen; `loading` shows a spinner on first load. Trashing removes the item from `all` immediately. LESSON: when replacing a function by index slicing, check what lies between the start and end markers (I once deleted six helpers and CI caught it).
- Batch 4 (ScanSearch.kt, InkHome.kt, Library.kt): ScanText stores page text in `ocr.txt` inside each scan folder (first line INKWAVE_TEXT 1, pages separated by form feed). ScanText.matches = every typed word present, any order, case insensitive. ScanSearch.search(root, query) scans meta.txt and ocr.txt. ScanIndexer reads p{n}.jpg pages with OcrKit (language eng, or rus when the app language is Russian) for scans without ocr.txt, started from InkHome LaunchedEffect(refresh), one scan at a time, cancelled when Home leaves; a ScPill shows progress. Library search also uses text hits (snippet under the name). Tests: ScanSearchTest. Known gaps: scans edited later are not re-read; scans saved in another language are not re-read; backups do not yet carry ocr.txt specially (it lives in the scan folder so it travels with it).
- Batch 5 (AppLang.kt, InkSettings.kt, InkTheme.kt): AppLang choice system, en or ru, stored in prefs inkwave_lang, applied by Locale.setDefault in InkWaveApplication.onCreate and on change; tr() reads Locale.getDefault(). MainActivity recreates on resume when AppLang.stamp changed. Settings hub got Language and Accessibility tiles (pages 6 and 7). ThemeConfig has textScale (1, 1.15, 1.3; pref tscale) applied in InkWaveTheme through LocalDensity fontScale. SettingsScreen now takes cfg and onCfg. Tests: AppLangTest. Not done: Android 13 per-app language entry, Russian labels in Android system dialogs.
- Batch 6 (Camera.kt, CamFocus.kt): tap to focus sends AF and AE regions (CamFocus.toSensor maps a tap to the sensor for orientation 90 or 270; tested), grid lines toggle saved in prefs inkwave_cam, haptic on shutter if ThemeStore haptics, white blink when motion is animated, page strip in Batch and ID modes with Retake (retakeIdx, replaces the page and stays in the camera) and Delete, and CamFocus.canSwitch blocks switching to or from ID card mode while pages exist. Not done and NOT approved: automatic edge detection (user did not clearly say yes). Tests: CamFocusTest.

### Remaining plan (ask for yes before each, two features each, finish fully)
7 scan save written in a stream plus signature quality plus signatures manager. 8 result screen for every tool plus Photos to PDF with preview, order, rotate, page size. 9 viewer search, thumbnails, outline, last page, password box. 10 Edit PDF keeps annotations, warns before rasterising, autosave. 11 Protect options plus watermark and page numbers. 12 folders, tags, sort, multi select. 13 backup password, versions, Replace or Keep both, app lock delay and auto biometric. 14 ID photo background plus Smart Erase (open models, licence check, his yes needed). 15 free flavour without Play Services, release channel fixes, changelog, NOTICE, screenshots, public repo prep, cleanup (native pop ups to ScDialog, delete InkDialogs.kt, NativeTheme.kt, TouchPad.kt, BackHandler shim, stray AndroidManifest.xml.before_internet, PdfPageSubset temp file). 16 core extraction and desktop CI spike for Windows. Optional, needs his yes: automatic edge detection in the camera.

### Decisions only the user can make
Make the repo public for Orion (it is private; every main push is also published as a latest release); a free flavour without Google Drive and play-services-auth (Orion blocker); default language; bottom bar navigation (not approved); automatic scan rename (advice: only suggest); open models for ID photo (MediaPipe selfie segmentation, verify licence) and auto edge detection; when to cut v1.0.0; deleting old GitHub branches (sandbox cannot); reviewing the internal docs in docs/ before going public.

### How to work (short version)
Read this file and docs/FULL-AUDIT-2026-12-04.md. Work on main only, commit small, `git fetch` then rebase then push, then wait for BOTH workflows (Build InkWave and Check InkWave, about 9 to 12 minutes) green on the exact SHA with `gh run list`; failure log: `gh run view <id> --log-failed`. There is no Android SDK in the sandbox, so every compile error shows up only in CI: write conservative Kotlin, import extension functions explicitly (detectTapGestures needed an import), and do not read Compose state such as Ink.motion inside non-composable lambdas (capture it first). Everything visible needs English and Russian via tr(). No hyphens in prose, no tick marks in UI. The sandbox git remote prints a "repository moved" notice on push; ignore it, the push works.

---

## 00. Update 2026-12-02 (latest, read before section 0)

### The user's current direction
Jaikishan wants InkWave to be the best, big APK is fine (200+ MB ok), and plans to publish it on the Orion store and make his girlfriend proud. He said the inside screens (camera, editors, tools) did not look premium next to Home, and sent screen recordings of another scanner app as inspiration for the camera mode strip, a tools hub with grouped icon grids, a bottom bar, and an ID photo size list. He wants InkWave's own identity, not a copy (do not copy that app's name, logo or branding). He is on the free plan: keep replies very short, warm, no hyphens in prose, a few emojis, English and Russian for everything visible, no tick marks, never build before his clear "Yes", batches of two, finish each feature fully. Nothing has been tested on a device by Claude.

### Built since the earlier report (all on main, CI Build and Check green)
- Camera.kt: CameraActivity is now a ComponentActivity with Compose chrome (CameraScreen, CamSide, CamHelp) around the unchanged Camera2 engine (TextureView in a FrameLayout passed to AndroidView). Close, flash (only when hasFlash), a round "?" help button that opens CamHelp (explains Single, Batch, ID card, Flash), a short "Front side / Back side" label only in ID card mode, a mode strip (Single, Batch, ID card) with an animated underline, My scans and Photos side buttons, a ring shutter, and a Done button in batch and ID modes. The bottom is a solid rounded panel; the preview fits above it. State: mode, pageCount, helpDlg, flashOn, hasFlash are Compose state.
- New icons in InkHome.kt IconKind: CLOSE, FLASH, IMAGE, ROTATE_L, ROTATE_R, CROP, PLUS, COPY, PEN, MARKUP, TEXT, TRASH, UNDO, SELECT, STAR, MORE. Use InkIcon, never text symbols.
- ScUi.kt: ScChoice (selected state solid in the main colour, no tick, hpad param) and ScAction (icon above a name, min 76 x 72 dp).
- ScanEdit.kt: filter chips use ScChoice, page switcher uses BACK and CHEVRON icons, the action row is ScAction items in three groups with dividers (Retake, Left, Right, Crop | Add page, Copy, Earlier, Later | Sign, Markup, Read text), title shows a MARKUP icon instead of a pencil glyph.
- Tools.kt page editor: ScAction row (All, Rotate, Delete, Duplicate, Undo, Earlier, Later, Add PDF); labels lost ✍ and ✏.
- EditPdf.kt: undo is a round UNDO icon button, bottom bar is three ScAction items, text dialog uses ScChoice for B, I and alignment, busy dialog is BusyDialog, "OK" is translated. Markup.kt tool chips use ScChoice. Sign.kt 5 degree buttons use rotate icons.
- Library.kt: STAR and MORE icons replace the star and three dot glyphs, chips use leading icons, floating action pill says "Favorite" in words.
- Remaining text glyph: Sign.kt:207 (native TextView "✕") only.
- Not changed: the Tools hub on Home (already Home style: ExToggle chips, ToolTile). Settings screens had no glyphs or plain chips.

### Decisions pending with the user (do not decide for him)
1. ID photo background feature. Findings: Google ML Kit selfie segmentation (com.google.mlkit:segmentation-selfie:16.0.0-beta6) adds about 4.5 MB and works offline, but it is a closed SDK with Google terms (not read) and in beta. The Orion store is for open source and cleaned apps, so Claude recommended an open model: MediaPipe selfie segmentation (believed Apache 2.0, VERIFY the licence text) with the open TensorFlow Lite (LiteRT) runtime. He has not yet answered "Yes, open model". Then build: pick a photo or take one, segment the person, fill a plain background colour, crop to common ID sizes (visa, passport, ID card list with search and tabs as in his reference), save into My scans. Needs bitmap care (use SafeBitmap) and unit tests for the sizing and mask maths.
2. Orion store listing. Research (github.com/RookieEnough/Orion-Store): apps are listed from public releases on GitHub, GitLab or Codeberg, submitted through the Orion client or a repository submission form, approved before going live; no fee or review rules were found. InkWave's repo jaikishanpareek2-prog/InkWave is private, so he must decide whether to make the repo or its releases public. Do not change visibility yourself. Also needed before publishing: first official v* release (release.yml was never executed), release signing identity kept as is, NOTICE.md TODOs, privacy note, screenshots.
3. Other AI features he liked in the reference (all need his yes, one at a time, each with a licence check, and none can be tested without his phone): offline translation (ML Kit translate is closed; look for an open alternative), Smart Erase (needs an inpainting model; plain blur or paint over looks bad), Restore Photo, Count, Formula, photo translation. Honest limit told to him: Claude cannot train a model here, only integrate existing ones.

### Suggested next batches (ask him first)
A. ID photo background plus ID size list (see decision 1). B. Camera mode strip extra modes that already work end to end (for example Extract text via OCR, Sign) only when finished completely; no buttons that do nothing. C. Accessibility pass (performClick on the 8 touch listeners listed in lint, contentDescriptions, 48 dp targets) and rotation support for the portrait locked screens. D. Editor state for ToolActivity and EditPdf after process death. E. targetSdk review (his decision). F. Navigation stages 3 to 7 (bottom bar concept not approved).

## 0. Status on 2026-12-02 (earlier part of the same day)

Head of main: f428323 (CI Build and Check both green on it). Nothing has been tested on a device by Claude, including the shrinker (minify) release build.

Built in the latest session, all pushed with tests: Cancel for long jobs (JobCancel.kt: JobCancel, JobCancelled, BusyDialog, progressOf); safe picture loading (SafeBitmap.kt); ScanDraft.kt (unfinished scan saved to cache/scan_draft.txt on ScanEditActivity.onStop, restored in onCreate when the session is empty, cleared on save or when the screen is finishing, kept by TempFiles.sweepAll for 7 days together with cache/scan_raw); progress bars; wording unification; Backup screen honesty note; CI now prints lint-summary.txt in the log.

Conventions that new code must follow:
- Long job: `val j = JobCancel()`, worker calls `j.check()` between steps, UI code starts with `if (j.cancelled) return`, cancel action clears busy, deletes the temp output and toasts "Cancelled" / "Отменено". Show it with `BusyDialog(msg, cancelAction)`.
- Progress: end the busy message with " n / total" and the dialog draws a bar. Guard with `if (!j.cancelled)` so a late update cannot re-open the dialog.
- Pictures: use SafeBitmap.decode, never a bare BitmapFactory.decodeFile on user or page files.
- Temp files: TempFiles.fresh and delete them; the start up sweep only keeps the scan draft.

Lint (Android Lint, debug): 167 findings, 154 warnings and 13 hints, zero errors. Biggest groups: UseKtx 62 (SharedPreferences.edit), DrawAllocation 23 (Main.kt custom views), DiscouragedApi 16 and LockedOrientationActivity 16 (portrait locked screens; ignored by Android 16 on large screens), AutoboxingStateCreation 13 (mutableLongStateOf), ClickableViewAccessibility 8 (Camera.kt:224, Main.kt:232, Markup.kt:335 and others need performClick), ExifInterface 6 (use androidx.exifinterface), ConfigurationScreenWidthHeight 3. Read the full list in the "Show the short report in the log" step of Check InkWave (the artifact download is blocked from the sandbox, the log is not).

Recommended next pair (ask him first, he must say yes): (a) accessibility pass: performClick on the 8 touch listeners, contentDescriptions, 48 dp targets; (b) editor state for ToolActivity and EditPdf plus a "Leave without saving?" prompt. After that: rotation support for the portrait locked screens (bigger, needs his yes), targetSdk review (his decision, behaviour changes), navigation stages 3 to 7 (bottom bar concept not approved).

Also on main after this report was first written: commit 3eb6f60 "Touch areas, labels and Leave without saving" (not by this session: adds TouchPad.kt, Camera.kt/ScanEdit.kt/Sign.kt/Tools.kt changes). Read that diff before touching accessibility or the Back prompt; items 3 and 8 in section 5 may be partly done by it.

Corrections to older text below: the App Lock clock, flash cover and backup restore tests were done by his own commit d483b82; the lint count 165 is now 167; Appendix A statuses for A6 (partly), A9, A10, A13, A21 (partly) have moved as described in section 5.

## 1. The user and the rules (do not break these)

Jaikishan is a seafarer (deck officer) who builds Android apps on a Galaxy A12 in Termux, with no PC. He has worked very hard on InkWave and wants top quality, no shortcuts. Never call the app or its work "cheap".

How to work with him (these come from his saved preferences and from this project):
- Never build until he clearly says yes. Propose a batch of 2 features, wait for "yes", then build both completely. Finish each feature fully; do not split a feature into "now" and "later".
- Short, calm, warm replies. Short lists only for steps and options. No hyphens in prose. A few emojis (💛 🌷 😊 🥰). Be honest about limits before trying. Admit mistakes simply.
- Everything visible needs English and Russian, written as tr("English", "Русский"). No tick marks anywhere in the UI (use words or dots).
- He chose a single main branch: "I want a single main that has everything, no branches needed". Commit small and directly to main, then run the build and checks. Never force push, rewrite history, or delete branches. Old branches (audit/phase1-2, feature/m3-*, fix/*, theme/*) still exist on GitHub; the sandbox cannot delete them, he must.
- Do not publish an official release (v* tag), do not change the package name, signing identity, or user data format without a migration plan, do not expose secrets, and never claim something was tested on a device. Nothing has been tested by me on a phone, ever. He tests the APKs himself.
- If a change risks user documents, installs, signing, backups or compatibility: stop and explain first.
- His memory file /areas/inkwave.md holds the look and quality wishes. The memory tools are available in the session.

Commit trailers (end every commit message with these two lines):
Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com>
Claude-Session: https://claude.ai/code/session_011ZeMVBbXtvjNyqcnBshGUj
(If your session gives you a different attribution reminder, follow that one.)

## 2. Environment and workflow facts

- The sandbox has no Android SDK and cannot reach Google Maven. GitHub Actions is the only compiler. Build.yml and Check.yml both run on every push to main, about 4 to 9 minutes (the release build now uses a shrinker and is slower). You must wait for BOTH to be green on your exact commit SHA. Unit tests and lint run first in a quality gate; a failing test fails the build.
- gh works over REST only. GraphQL, secrets listing and branch deletion are blocked. `gh run list --branch main --limit 2 --json name,status,conclusion,headSha` works. `gh run view <id> --log-failed` is noisy: filter with grep for `FAILED|error:|e: file`.
- The stop hook "unpushed commits" alarm is false (shallow clone). Verify with `git ls-remote origin main`.
- IMPORTANT: someone else also pushes to main. Commit 24ab4dc ("Shrinker: protect WorkManager, Room and Google libraries") arrived between my sessions, enabling the shrinker. Another Claude session also produced a navigation audit (see section 4.8). Always `git fetch origin main` and fast forward before editing; at the start of this session my local checkout was on a stale branch.
- Work directory in the sandbox: /home/claude/inkwave. Source: app/src/main/java/com/inkwave/app/. Tests: app/src/test/java/com/inkwave/app/. Manifest: app/src/main/AndroidManifest.xml.
- Toolchain: AGP 9.5.0, Gradle 9.6.0 wrapper, Kotlin Compose plugin 2.2.21, Compose BOM 2026.11.01 (Material 3 1.5.0), compileSdk 37 minor 1, minSdk 26, targetSdk 33, Bouncy Castle 1.87, PdfBox Android 2.0.27.0, Tesseract4Android. Build outputs a private release per build with inkwave.apk; the user downloads from there.
- Versioning: versionCode = 100000 + git commit count (scripts/version.sh, needs fetch-depth 0). Official releases only from a v* tag on the tip of main (release.yml, never run so far, no official release exists). Signed with the release key (cert SHA-256 272c33b69f68e07ae3e1899570accbc2d5398c51b29ef2fa76d6630e79e711e1 is pinned in the workflows).
- Python edit scripts with exact string replace worked well (assert the old text is present). Edit/Read tools also fine.

## 3. Code map (what lives where)

Design system: Ink.colors / Ink.shapes / Ink.motion / Ink.cfg (InkUi.kt, InkTheme.kt, ThemeStudio.kt), ShapeStyle, tr(en, ru). Components: ScDialog, ScRow, ScTextBtn, ScRound, InkText, InkButton, InkCard, ExWaveBar, ExWaveSpinner, ExToggle, Modifier.scTap (ScUi.kt, ExpressiveUi.kt, InkUi.kt). Ink.colors has secondaryContainer but NOT onSecondaryContainer. Native View screens (Camera.kt, Tools.kt, EditPdf.kt) use NativeInkPalette (bg, surface, surface2, primary, onPrimary, text, subtle, outline only).

Screens (each its own Activity, all portrait locked except the Office viewer and the new PDF viewer): MainActivity (Home, Main.kt + InkHome.kt, also runs Compress/Protect/Unlock flows), LibraryActivity (My scans), CameraActivity, ScanEditActivity, ToolActivity (one screen for most tools), EditPdfActivity, MarkupActivity, SignPlaceActivity, OfficeActivity (Word/Excel viewer), PdfViewActivity (new), ShareInActivity (new), SettingsActivity, ThemeStudioActivity, NotificationSettingsActivity, BackupRestoreActivity, DriveBackupActivity, AppLockActivity, AppLockSettingsActivity.

Scan storage: files/scans/<id>/ holds p0.jpg.., thumb.jpg, scan.pdf, meta.txt (line 1 name, line 2 created ms, line 3 page count). meta.txt is written last; a folder without it is not listed. ScanProvider (authority com.inkwave.app.scans) serves content://com.inkwave.app.scans/<id>/scan.pdf and pN.jpg. The library list (folders, favourites, which scan is in which folder) is files/library.txt with lines F\t<folder>, V\t<id>, S\t<id>\t<folder>.

## 4. What was done since the last handoff (docs/HANDOFF-REPAIR-MISSION.md covers everything before)

All on main, each with CI green:

4.1 Problem audit written (the appendix of this file). It is read from code only; nothing was seen on a screen.

4.2 d2064e0 Trash and Saved sheet.
- ScanTrash.kt: deleting a scan renames files/scans/<id> to files/trash/<id> and writes trash.txt (3 lines: deletedAt ms, folder or empty, favourite 1/0). Kept 30 days (KEEP_DAYS). list, restore (refuses if id exists), deleteForever, empty, purgeExpired (called when My scans loads). Trash is NOT part of backups, and Settings storage usage does not count it (open item).
- Library.kt: delete dialogs now say "Move to Trash"; button "To Trash"; a Trash chip with count; TrashList with TrashCard (thumbnail, days left); dialogs TrashItem (Restore, Delete for good), DeleteForever, EmptyTrash; restoring puts the folder (re-adds it if it was deleted) and favourite back.
- ScanEdit.kt: after saving, the dialog (ScanDlg.Saved, still a dialog and not a real bottom sheet) offers Open, Share, Print, My scans, Done. savedUri() = content://com.inkwave.app.scans/<id>/scan.pdf.
- Tests: ScanTrashTest.

4.3 8d81c3e In-app PDF viewer and Share to InkWave.
- PdfViewer.kt: PdfViewActivity (exported, VIEW filter application/pdf, content scheme only, handles rotation via configChanges, so it is the only screen that can rotate). Page by page LazyColumn with PdfRenderer, LruCache 40 MB, render width capped at 2000 px, pinch zoom 1x to 4x (two finger gesture on the Initial pass so one finger still scrolls), double tap 1x/2x, tap toggles bars, page pill "3 / 12" opens a go to page slider, Print, menu (Tools, Share, Open in another app, Document info, Add to My scans). Falls back to a private copy (cache/work/viewer_copy.pdf, cap 250 MB) when the file is not seekable. Password protected files show a message pointing to Unlock. PdfViewMath holds the pure helpers (tested).
- Every Open button now uses PdfViewActivity.open(ctx, uri): My scans, Home Recent (openScanPdf), the Saved dialog, tool results in Main.kt and Tools.kt. My scans Actions also has "Open in another app".
- OfficeActivity no longer has the application/pdf VIEW filter (it only handles Word/Excel).
- ShareIn.kt: ShareInActivity (exported, portrait) accepts ACTION_SEND of application/pdf or image/*, and SEND_MULTIPLE of image/*. A PDF opens in the viewer. Pictures are copied (max 40, max 64 MB each) into cache/scan_raw and go straight to ScanEditActivity; ScanSession.reset() is called first, so a scan in progress is replaced. Only content:// links are accepted. ShareInRules is tested.
- Tests: PdfViewMathTest, ShareInRulesTest.

4.4 03d8b6d Tools from a document and Add to My scans.
- DocTools.kt: DocTools.IDS = [16 Edit PDF, 6 Compress, 9 Protect, 10 Unlock, 11 Sign, 12 Markup, 1 Split, 2 Rotate, 3 Reorder, 15 Delete pages, 7 Watermark, 8 Page numbers, 5 PDF to images]; DocTools.launch(ctx, id, uri) sends intent.data with a read grant. DocToolsDialog lists them (viewer menu and My scans Actions "Tools"). Merge, Images to PDF, Word and Excel, Print are not included.
- ToolActivity.onCreate and EditPdfActivity.onCreate: if intent.data is set they load that file instead of showing the picker.
- MainActivity "docMode": for tools 6, 9, 10 it is started with extra docTool and skips the Home UI; finishIfDoc() closes it at every end of the flow (cancel, saved dialog close or open, errors, save picker cancelled) so Back returns to the document. If you add flows to Main.kt, call finishIfDoc() at their ends.
- PdfImport.kt: "Add to My scans" (viewer menu, only for files not already in InkWave): copies the original PDF to scan.pdf, renders each page to pN.jpg (long side 1800, JPEG 88), thumb from page 1, meta.txt last; any failure deletes the folder. Limits 500 pages and 250 MB. Tested: PdfImportTest.

4.5 4bf42f9 and 0f85ecb Temp files and library save.
- TempFiles.kt: fresh(cacheDir, prefix, suffix) creates unique files in cache/work (prefix padded to 3 characters because File.createTempFile throws on shorter), delete(), sweepAll() called in InkWaveApplication.onCreate (removes cache/work, the LEGACY fixed names, cache/scan_raw contents, inkwave-*.zip and inkwave-restore-* leftovers). Used by Main.kt (3 tool runs, deleted after save or when the save place is not chosen), Tools.kt (runExport, deleted on finish), EditPdf.kt (src, out, pages), Library.kt (searchable PDF), OfficeActivity (deletes office_save.pdf and office_view.pdf on finish), SignPlaceActivity and MarkupActivity (delete the handed over page picture on finish).
- LibraryStore.kt: parse/serialize/write/read for library.txt. Write goes to library.txt.tmp, fsync, copy the previous file to library.txt.bak, then atomic move. read falls back to .bak. Line format unchanged (BackupArchive.mergeLibrary merges it line by line, so do NOT add header or footer lines to the file). saveLib shows a toast on failure.
- Tests: LibraryStoreTest, TempFilesTest (about 113 unit tests in total, all green).
- A first push of this batch failed CI because TempFilesTest caught the 2 character prefix bug; fixed in 0f85ecb. Always read the failing test name before guessing.

4.6 Corrections to my own audit (the appendix still shows the original text, with a status table first):
- A5 was WRONG: Protect already asks for the password twice ("The two passwords are different").
- B57 was WRONG: Compress only shrinks images inside the PDF (shrinkImage in Main.kt); text is not turned into pictures.
- B4 is obsolete: PDFs now open in PdfViewActivity.
- Items marked "(check)" in the appendix are suspicions from reading code, not confirmed facts.

4.7 Things that were NOT checked on a device (all of them): everything in 4.2 to 4.5, plus the shrinker build (24ab4dc, minify is now on; release APK may behave differently from debug: PdfBox, Bouncy Castle, Tesseract, WorkManager, Google Drive libraries, reflection). The first thing the user should test is that the latest APK starts and opens a PDF, a scan, OCR, Drive backup.

4.8 The other session's navigation audit (user pasted it): proposes a bottom bar "Home | Files | Scan | Tools | More" with stages 0 to 7. Stages 0 (Saved sheet), 1 (Trash) and 2 (PDF viewer) are done. Stage 3 (shared top bar for the older View screens Tools, Camera, EditPdf, Markup, Sign), 4 (bottom bar shell, the riskiest: App Lock cover is attached per activity through InkWaveApplication lifecycle callbacks, back stack must be Home then exit), 5 (Files: Recent, Imported, sort, Open PDF import), 6 (Tools tab with recent tools; "start from this document" is now done via DocTools), 7 (predictive back, transitions, tablet and fold layout) are open and need his approval of the concept first (he has not yet answered that question: "Do you approve the concept (bottom bar Home, Files, Scan, Tools, More)?"). I recommended doing it last. One design note I gave him: a raised Scan button and the Home scan card duplicate each other, so one should go.

---

## 5. Open work, in recommended order (each needs his clear "yes", two at a time)

1. DONE (commit d483b82, by the user): App Lock clock (LockoutLogic uses elapsedRealtime plus BOOT_COUNT), opaque cover before the lock screen, BackupRestoreTest. Not device tested. Do not redo.
2. DONE (bfb05aa, 1e5fef2): Cancel in Compress, Protect, Make PDF, Tools exports, Search PDF, scan editor OCR, viewer Add to My scans; progress bar where the busy text ends in "n / total". NOT done: Cancel for backup, restore, Drive upload, EditPdf OCR/open; WorkManager or foreground service for long jobs (Android may still kill the process when the app is left).
3. PARTLY DONE (db3dc8f): the scan editor keeps an unfinished scan (ScanDraft). STILL OPEN: ToolActivity (pages list) and EditPdf still lose work on process death; the scan editor and Tools still have no "Leave without saving?" prompt on Back.
4. PARTLY DONE (bfb05aa): SafeBitmap.decode (inSampleSize, max side 2600; 3000 for Search PDF) used in Sign, Markup, SearchPdf. STILL OPEN: recycle discipline elsewhere (about 22 recycle calls app wide), OCR page decodes, EditPdf, thumbnails.
5. PARTLY DONE: Backup screen now says the ZIP is not encrypted and theme/settings are not included (db3dc8f). STILL OPEN: decide with him (needs a migration plan, an older app rejects unknown paths because BackupArchive.allowed is strict) whether to add theme and settings; optional encryption; Trash is not backed up; more tests.
6. Platform: targetSdk 33 is too old for Google Play (needs his decision, behaviour changes: predictive back, edge to edge, partial photo access, foreground service types); add android:enableOnBackInvokedCallback; review the 165 lint findings (lint only fails on errors now); update old dependencies (activity-compose 1.9.0, core-ktx 1.13.1, biometric 1.1.0, work 2.9.0, play-services-auth 22.0.0); document the Google Cloud OAuth client and certificate registration for Drive backup; handle phones without Google Play services (Drive screen).
7. PARTLY DONE (f428323): "Scan document", "Photos to PDF", "Backup and Restore" unified. STILL OPEN: plurals (English and Russian, Russian needs 1 / 2 to 4 / 5+), ты versus вы mix, "OK" hard coded, dates in US format, strings glued from pieces (BackupRestoreActivity.kt:52), "Printer" versus "Print PDF".
8. Accessibility: only about 35 contentDescriptions; icon only buttons in native View screens; custom canvas views (crop handles, signature box, markup canvas) are unreachable by TalkBack; many 32 to 47 dp touch targets (should be 48 dp minimum, he often wears gloves at sea); fixed heights break with large font and Russian; live regions for busy and errors.
9. Missing features he cares about (all need approval): automatic edge detection (corners start at a fixed 4 percent inset; no live outline; no auto capture), camera tap to focus, pinch zoom, torch, grid; My scans sort options and OCR text search; list/grid; folder in folder; select all; share to InkWave for several PDFs (merge); default save folder and "Save and share" in one step; Share button in the Tools result dialog (the Saved dialog of Tools only has Open and Close); text watermark options (opacity, size, angle, image); page number options; Compress with target size; PDF to images PNG and dpi; split every N pages; PDF search inside the viewer (PdfRenderer has no text, would need PdfBox text extraction); AcroForm filling; redaction (Edit PDF draws over text, old text may remain underneath: privacy risk); signing with certificates (Bouncy Castle is bundled); reduced motion setting (the wavy bar and springs always play); onboarding, About page with licences, help, changelog.
10. Smaller known issues to fold into the above: Settings storage usage does not count the Trash; Home "Recent documents" and the Saved dialog do not offer tools; Library names are cleaned by a regex that drops brackets and plus signs; two scans with the same name share a file name when shared; the Camera permission denied dialog is non cancelable (check it links to Settings); toasts are the only error channel and are generic; the notification permission is only requested from the settings toggle (check); notification text "Check the text before you use it" repeats.
11. Docs and licences: NOTICE.md still has TODOs (exact versions of the bundled Tesseract and PdfBox files, Leptonica, libjpeg, libpng and Bouncy Castle licence texts); README, docs/AUDIT-REPORT-2026-11-29.md and the older handoffs describe an older state: update to the current commit and features (Trash, viewer, share in, tools from a document).
12. For the user (tell him, do not do): install the latest APK and run the device test list below; delete the old GitHub branches himself; decide when to push a v* tag for the first official release (release.yml, get.sh and push.sh were never executed).

## 6. Traps and lessons

- PdfRenderer takes ownership of the ParcelFileDescriptor and closes it with the renderer. To probe a file, open a second descriptor.
- PdfRenderer only allows one page open at a time: all page renders in PvDoc are synchronized.
- File.createTempFile needs a prefix of at least 3 characters.
- Exported activities (PdfViewActivity, OfficeActivity, ShareInActivity) must accept content:// only.
- A forwarded intent needs FLAG_GRANT_READ_URI_PERMISSION plus clipData for the receiving activity to read the uri.
- MainActivity recreates itself in onResume when the theme signature changes; in docMode that restarts the flow (rare, acceptable).
- BackupArchive.mergeLibrary merges library.txt line by line; any new line type must stay compatible with that and with older app versions that ignore unknown lines.
- Native palette has no surface3 (Batch 7 build failed on it once); InkSwitch takes only (checked).
- Do not call Ink.colors.onSecondaryContainer (does not exist).
- Lint and unit tests gate the build; a deprecated API warning flood in logs is normal (startActivityForResult, BasicTextField, Slider), not a failure.
- The sandbox shell is not a phone: nothing here has run on Android.
- The summary of a long session can be stale: re-read files before editing; before saying "X is missing" grep for it.

## 7. Device test list for the user (everything is untested)

1. Install the newest build from the GitHub release. App opens; Home, My scans, Settings look right in light, dark and OLED.
2. Scan a document, save it. The new dialog shows Open, Share, Print, My scans, Done. Try Open (in app viewer), Share, Print.
3. My scans: delete a scan, see the Trash chip count, open Trash, Restore it (folder and star back), Delete for good, Empty Trash. Leave a scan in Trash and check it is not in a backup.
4. PDF viewer: open a long PDF; pinch zoom, double tap, scroll fast, page pill and slider, rotate the phone, Share, Print, Open in another app, Document info; open a password protected PDF (message appears).
5. From Files or WhatsApp share a PDF to InkWave (opens viewer, menu Add to My scans, thumbnail and Share as pictures work); share 1 to 3 photos (go to the scan editor).
6. Viewer menu Tools: run Compress and Protect (Back returns to the document), Unlock, Sign, Markup, Split, Watermark, PDF to images, Edit PDF; and from My scans Actions Tools.
7. Run Compress twice quickly; unlock a PDF and check no copy stays (cache is swept on next start).
8. Create a folder, star a scan, kill the app, reopen: folder and star remain.
9. Release specific: OCR, Search PDF, Word/Excel open, Drive backup, backup export and restore, App Lock with fingerprint (the shrinker build was never tested).
10. Russian: switch the phone language and read every new screen (viewer, Trash, Tools dialog, Saved dialog, share messages).

---

# Appendix A. Status of every audit item

Legend: DONE (fixed on main), PARTLY, WRONG (my audit was wrong), OBSOLETE, OPEN (default for everything not listed).

DONE: A1 delete permanent (now Trash, 30 days). A2 temp copies never cleaned (TempFiles, swept at start). A3 shared fixed temp name (unique names). A13 library list written in place (LibraryStore atomic write with .bak). B3 no share target (ShareInActivity, PDFs and pictures, not multi PDF merge). B5 no PDF reader (PdfViewActivity; no text search). B28 after saving a scan only My scans or Close (now Open, Share, Print, My scans, Done; the Tools result dialog still has only Open and Close).
PARTLY: A14 swallowed errors (library save now toasts; many empty catch blocks remain). A15 raw Thread use (unchanged). B26 no recent list for tool outputs (PDFs can now be added to My scans from the viewer). B34 portrait lock (viewer rotates; every other screen is still portrait).
WRONG: A5 (Protect has confirmation), B57 (Compress keeps text).
OBSOLETE: B4 (PDF open path moved to PdfViewActivity).
NEW since the audit: Settings storage usage ignores the Trash; Tools result dialog has no Share; viewer has no text search.

# Appendix B. The full original problem audit (as written before the fixes)

# InkWave: problems audit (problems only)

Date: 2026-12-01. Code: main at 0d8589a.

How this was done: I read the source (manifest, Gradle, every area of the app) and searched it for patterns. I cannot run the app or see pixels, so anything about how a screen looks or feels is marked "check on phone". Everything else is read straight from the code.

Severity: A = can lose data, leak something, or break a feature. B = clearly wrong or missing for users. C = polish or consistency.

---

## 1. Data safety and privacy

A1. Delete in My scans is permanent. No trash, no undo, for one scan or many ("Delete N scans?" then gone). Other scanners keep a Recently deleted bin for 30 days.
A2. Temporary copies of your documents stay in the cache folder and are never cleaned up. Fixed names such as inkwave_tmp.pdf, inkwave_edit_src.pdf, inkwave_edit_out.pdf, office_save.pdf, inkwave_search.pdf, markup_page.jpg, sign_page.jpg. After Unlock, the password free copy stays on the phone until Android clears the cache. Nothing deletes them on exit or at start.
A3. The same fixed temp name (inkwave_tmp.pdf) is shared by Compress, Protect and Unlock. Two quick runs, or a run while another is still saving, can overwrite each other's output.
A4. Protect uses the same password for opening and for owner rights, and AccessPermission() allows everything. So there is no real permission control (no "no copy", "no print", "no edit" choices), and whoever can open it can strip the protection.
A5. Protect has no password confirmation field and no strength hint. A typo locks the person out of their own file for good.
A6. Backup is a plain ZIP with a SHA-256. It checks integrity but does not encrypt. Scans of IDs, contracts and receipts sit readable in Drive or wherever the ZIP is stored. Settings does not say this clearly.
A7. Backup does not contain: theme and settings, notification settings, App Lock PIN, OCR language data, favourites state is only in the library list. A restored phone looks and behaves like a new install.
A8. Restore only adds. There is no "replace everything" or "undo this restore". Existing documents with the same id are skipped even if the backup version is newer.
A9. FIXED in d483b82 (elapsed clock plus boot count). Needs phone check.
A10. Mostly FIXED in d483b82 (opaque cover). Needs phone check.
A11. App Lock has no "lock after N minutes away" choice and no "lock immediately" versus "lock after delay" setting (check in settings screen).
A12. The Privacy page says "No account, no tracking", while the app asks for INTERNET and offers Google sign in for Drive. The wording is true for tracking but incomplete: it should say clearly what goes to Google, when, and that it is optional.
A13. Library scan folders, favourites and moves are saved as a tab separated text file written in place (writeText). A crash while writing can empty the library list (folders, favourites). No temp file and rename like the backup code has.
A14. saveLib and many other places swallow every error silently (19 empty catch blocks). A failed save looks like success.
A15. Raw threads started by Thread { } in 10 files, with results posted back with runOnUiThread. If the screen closes or the process dies mid save, work is lost with no message, and posting back to a closed screen can crash.

## 2. Stability and memory

A16. Almost no state survives the system killing the app. Only a few screens use saved instance state (7 mentions for 10 files). The Tools editor (merge, split, reorder, delete, sign, markup) keeps its pages list only in memory: if Android kills it while you are in the camera or picker, or you switch app for a while on a 3 GB phone like the Galaxy A12, the work is gone.
A17. EditPdf has "Leave without saving?" but the scanner editor and Tools editors do not protect unsaved work the same way (check on phone).
A18. Bitmaps: only 22 recycle calls across the whole app, and several decodes without a size limit (Sign.kt:98, Markup.kt:446, Markup and Sign page decodes, SearchPdf.kt:60 decodes every page at full size). Big photos or long documents can run out of memory on low RAM phones. Bitmap ownership is not defined.
A19. OCR on a big page or Search PDF with many pages decodes full size pages one by one with no progress count, no cancel, and no memory guard.
A20. Large PDFs: Tools loads pages through a single thread executor with an 80 item bitmap cache. A 300 page file can make the page grid slow or run out of memory (check on phone with a large file).
A21. There is no cancel button on any long operation (merge, compress, OCR, searchable PDF, backup, restore, Drive upload). The only choice is to wait or kill the app.
A22. The Office viewer opens a file inside a size and zip limit (good), but when a file is "too big" the message does not say how big is allowed.
A23. Android 14+ foreground restrictions: long saves run on plain threads. If the person leaves the app during a long Compress or Backup, Android may stop the process and the output is lost. Nothing uses a foreground service or WorkManager for user started long jobs.

## 3. Build, platform and release

A24. targetSdk is 33. Google Play now requires a much newer target for new apps and updates, and Android 14 to 16 behaviour changes (predictive back, edge to edge, partial photo access, foreground service types, exact alarm limits) are not applied. The app is not ready for Play as it is.
A25. The manifest does not opt in to predictive back (enableOnBackInvokedCallback). Back animation is the old style, even though the whole app is Material 3 Expressive.
A26. isMinifyEnabled is false. The APK is larger than needed and not obfuscated. Not shrinking means PdfBox, Bouncy Castle and Tesseract ship in full (APK size: check the release asset).
A27. 165 lint findings were never reviewed. Unknown how many are real bugs. Lint only fails on errors.
A28. Dependencies are old next to the toolchain: activity-compose 1.9.0, core-ktx 1.13.1, biometric 1.1.0, work-runtime 2.9.0, play-services-auth 22.0.0, while Compose BOM is 2026.11. PdfBox Android is 2.0.27.0 (a community port, last released years ago). Mixed old and new increases the risk of subtle bugs.
A29. Google sign in for Drive needs the signing certificate registered in a Google Cloud OAuth client. Nothing in the repo documents this. If the release key changes or is not registered, Drive backup fails for everyone with a vague message.
A30. Google Play services is a hard dependency. On phones without it (some Huawei, degoogled ROMs), the Drive feature breaks or the app crashes on that screen. There is no check that hides or explains it.
A31. NOTICE.md still has a TODO: exact versions of the bundled Tesseract and PdfBox files, plus the Leptonica, libjpeg, libpng and Bouncy Castle licence texts. The app does not show open source licences anywhere inside the app (About page).
A32. No crash reporting and no way for a user to send a log. When something fails the person only sees a short toast.
A33. release.yml, get.sh and push.sh were never run. Nothing has been tested on a device by me. No official release exists.
A34. Not tested: no UI tests, no tests for Tools, Library, Scan, EditPdf, camera, Drive, Office rendering. Only 7 small unit test files exist.

## 4. Features that are missing (what other scanners and PDF apps have)

B1. No automatic edge detection. Corners start at a fixed box (4 percent inset) and the person drags them every time. Every well known scanner finds the page edges itself and can capture automatically.
B2. No auto capture, no live page outline on the camera, no tap to focus, no pinch zoom, no exposure control, no grid or level line, no front or rear switch, no timer, no volume key shutter. Camera only has flash and shutter (and ID mode).
B3. No import of existing photos and PDFs into a scan with cleanup: picker exists in Camera, but there is no "Share to InkWave". The manifest has no ACTION_SEND or SEND_MULTIPLE filter, so you cannot send a PDF or photo from Gallery, Files, WhatsApp or Telegram to InkWave. This is the most common way people use PDF tools.
B4. InkWave can open Word, Excel and PDF files (Office viewer), but there is no PowerPoint, no ODF, no text, no CSV, no image, no HTML. The Office viewer opens PDF via a VIEW filter, but with a plain PDF opened it only offers conversion paths, not a full reader (check on phone).
B5. No built in PDF reader with page by page view, zoom, text selection, search in the document, bookmarks, or night reading mode. "Open" hands the file to another app.
B6. No text search inside scans (My scans searches names only, not the OCR text). The Search PDF feature exists but you must do it per scan.
B7. My scans has no sort options (name, date, size, pages), no list versus grid view, no filter by type, no tags. Sorting is fixed: favourites first, then newest.
B8. No folder inside folder, no folder colours, no drag to organise, no "select all".
B9. No page thumbnails strip with drag reorder inside the scan editor (check on phone): pages move with "Move left, Move right" buttons.
B10. No handwriting or highlight in the scan editor itself (Markup is a separate screen). No eraser, no shapes, no arrows, no stamps, no date stamp in Markup (check on phone).
B11. Sign: no typed signature, no date field, no initials, no saved multiple signature management beyond add and remove, no certificate signing despite Bouncy Castle being bundled.
B12. Fill forms: no AcroForm field filling.
B13. Edit PDF: only three fonts (Sans, Serif, Mono), no custom fonts, no real Cyrillic font control, no text colour check, no undo and redo for edit steps (check), no redaction (true black out), no link editing, no annotations list.
B14. Compress: three levels only. No target size, no preview of result size before saving, no per image quality control. Result only shows "A MB to B MB" in a toast that disappears.
B15. Protect: no choice of AES 256, no permissions. Unlock: needs the password, no batch.
B16. Missing PDF tools that competitors list: OCR to text file or Word, PDF to Word or Excel, extract images, extract text, crop pages, resize page to A4 or Letter, add header and footer, flatten, repair, compare, redact, grayscale, N up layout, metadata editor, page labels.
B17. No batch processing and no queue of several files at once for Compress, Protect, Watermark.
B18. Watermark: only text. No image watermark, no opacity, size, angle, colour, or position choice (check in Tools).
B19. Page numbers: four fixed styles only. No start number, no choice of font size, margin, position top or left, no range.
B20. Images to PDF: no page size choice, no margin, no orientation or fit option, no image quality, no compression choice (check in Tools).
B21. PDF to images: only JPEG, no PNG, no resolution (dpi) choice, no page range.
B22. Split: only "keep chosen pages". No split every N pages, no split by size, no split by bookmarks, no extract to many files.
B23. Merge: no per file page range, no add outline or bookmarks.
B24. Printing: a page range, copies and paper size depend on the Android print system. No preview inside InkWave before printing.
B25. No widgets, no app shortcuts (long press icon: Scan, Merge), no quick settings tile, no scan from the lock screen.
B26. No home screen search by scan text, no recent files list for Tools output (the saved PDF is placed where the person picked once, then InkWave forgets it).
B27. Saved output location: every Save opens the system file chooser (ACTION_CREATE_DOCUMENT) each time. There is no default folder setting, no "save to Documents/InkWave", no auto naming rule, no "Save and share" in one step.
B28. After saving, the only choices are Open, Print, Close. No Share button in the result dialog for Tools outputs (Library has share, Tools result does not).
B29. No cloud choices other than Google Drive. No Dropbox, OneDrive, WebDAV, Nextcloud, or Send to email.
B30. No scheduled or automatic local backup. No backup reminder.
B31. No onboarding or first run tour. A new person lands on Home with an empty workspace and no explanation of ID mode, Smart helpers, or the tools.
B32. No in app help, no tips, no FAQ, no feedback or contact link, no changelog, no "What's new" screen, no update checker (builds come from GitHub releases).
B33. No language setting. The app follows the phone language, and only Russian and English exist. Any other phone language silently shows English. No in app switch, no Android 13 per app language entry (no localeConfig).
B34. No tablet, landscape, foldable or desktop mode: every activity is locked to portrait (screenOrientation="portrait" on all 17). On a tablet or foldable this wastes space, and people who scan with a phone held sideways cannot rotate the editor. Android 16 ignores orientation locks on large screens, so layouts built for narrow portrait will stretch (check on a tablet).
B35. No themed (monochrome) icon support is wired for Android 13 (a mono drawable exists, check the adaptive icon file references it).
B36. No haptics settings, no sound settings, no reduce motion setting. Expressive animations (wavy bar, springs, shape morph) always play. People with motion sensitivity cannot turn them down, and Android's "remove animations" setting is not checked (check in code: no reference to animator duration scale).

## 5. Wrong or odd behaviour

B37. The scan editor warns "Signature and markup removed because the page changed. Sign and mark last." So any filter, rotation or crop after signing silently deletes the signature. Easy to lose work; the order is a trap.
B38. Smart helpers rename a scan from its first words. It can read private text (names, numbers) into the file name and the library. It does this on a low priority thread, and compares the old default name; if the person renamed at the same moment, a race can happen.
B39. The scan default name is "Scan yyyy-MM-dd HH:mm" in a fixed US date format, in both languages. Dates in My scans also use that format (not the phone's date style, no relative dates).
B40. The page count label "p." (Home) and "стр." / "pages" (Library) are inconsistent. Home uses " p." in English; Library uses " pages".
B41. Plural handling is missing in Russian and English: "Delete 1 scans?" and "Deleted: 1 pages". Russian needs 1 / 2 to 4 / 5 plural forms (сканов, скана, скан). Strings are built by joining text, so these are wrong.
B42. Strings with numbers are glued from pieces ("Page " + n + " / " + total, "Delete " + n + " scans?"). Not translatable properly, and word order cannot change.
B43. About 25 toasts are the only error channel. Toasts disappear in a few seconds, cannot be re read, and Android 13+ may suppress them for apps in the background. Important errors (restore failed, save failed) should stay on screen.
B44. Error text is generic: "Could not save", "Could not make the PDF", "Could not prepare the page". No reason (no space, file damaged, permission lost, memory) and no next step.
B45. The unknown PDF error: "may be locked" while a file is merged. There is no prompt to enter the password inside Merge, Split and others; the person has to go to Unlock first.
B46. Unlock and Protect: wrong password messages differ by tool, and Protect says "already protected" through code err = 3 (check the exact message on phone).
B47. Drive: the UI says "Restore the latest cloud copy" but there is no list of copies, no choice of which copy, no delete of old cloud copies, no size or date shown for the backup, no "last manual backup" time.
B48. Drive automatic backup runs "about once a day on an unmetered network". There is no choice of time, no choice of Wi-Fi only versus any network, no choice of only when charging, and there is no visible log of past runs except the last result.
B49. Backup and Restore: the restore success message is built in English with Kotlin string templates inside tr(...) (BackupRestoreActivity.kt:52), so the text order is fixed and numbers cannot be formatted per language.
B50. Notifications: channels exist, but there is no Android notification channel settings shortcut per channel, and the app asks for permission from the settings page toggle only (check that first use also asks at a good moment).
B51. Library: renaming a scan keeps the old name in the file system for sharing as a PDF only via metadata. If two scans have the same name, shared files have identical names and may overwrite each other in the receiving app.
B52. Library file names are cleaned with a regex that keeps only letters, digits, space, dot, dash, underscore. Names with brackets, plus, comma, or non Latin punctuation lose characters (check examples).
B53. In Edit PDF, "Tap any text with a dotted box to change it": only text blocks PdfBox could read are editable. Scanned pages go through OCR first ("Reading the scanned page, please wait...") with no progress, and results of OCR editing are not checked for accuracy before replacing the original look.
B54. Edit PDF replaces text by drawing over (background box "bg") rather than editing the PDF text objects (check). The old text can remain underneath and be selectable or copyable. This is a privacy risk when used to hide information.
B55. Markup and Sign on a PDF only allow ONE page at a time ("Tap ONE page to sign"). Signing a 10 page contract means ten runs, and each run rebuilds the document (check quality and file size growth).
B56. Markup and Sign render the page to a JPEG at quality 90 and place it back (cache files markup_page.jpg, sign_page.jpg). That means signed or marked pages may become flat images: text no longer selectable, file bigger, quality lower (check on phone).
B57. Compress works by re rendering pages (check): text may become images, search and selection can be lost. The result dialog shows only sizes in a toast.
B58. Page numbers, watermark and the text based tools draw with fixed fonts. Russian text in a watermark needs a font with Cyrillic (check on phone that "КОПИЯ" renders).
B59. Camera: flash is single shot only (FLASH_MODE_SINGLE) with auto exposure; there is no torch for dark documents. Capture uses the highest JPEG size and a fixed sensor orientation value, so some devices may save rotated photos (the editor corrects by EXIF only in decode: check on different phones).
B60. Camera permission: the denied path is a dialog with setCancelable(false) (Camera.kt:342). Check that it offers a link to Settings and does not trap the person.
B61. No handling of "Don't ask again" for notifications and camera beyond a one time prompt (check).
B62. Back handling is inconsistent: four screens use OnBackPressedCallback, others rely on the default; a few ask "Leave without saving?" and the rest do not.

## 6. Design and visual problems (read from code, check on phone)

C1. Two design systems still coexist: Compose screens use Ink.colors and the new components, while Camera, Tools and EditPdf are native Android Views styled by hand with a smaller palette (no surface3, no onSecondaryContainer, only 8 colours). They can never look or animate exactly the same as the Compose screens.
C2. The Material 3 Expressive pieces were rebuilt by hand (ExWaveBar, ExToggle, ExpToggleGroup, shape morph). Real Material 3 Expressive components (button groups, split buttons, loading indicator, FAB menu, toolbars, carousel) are used only partially, so spacing, sizes and motion differ from other Expressive apps.
C3. 25 places use fixed 30 to 47 dp sizes for height and touch targets. Some pills are 32 dp tall (page count pill). Below 48 dp touch size fails accessibility and is hard for thick fingers or sea gloves.
C4. Text sizes are given as plain numbers (InkText size = 14) and many components have fixed heights (chips 40 dp, 44 dp, 48 dp, 56 dp). With the phone font set to Large or Largest, labels will clip or wrap badly, especially in Russian where words are longer (Markup chips, PIN keypad, Tools bottom bar). Check on phone with font size at maximum.
C5. Hardcoded colours remain in 9 files (OfOld, InkTheme, ThemeStudio, Sign, EditPdf and others) plus the brand colours INDIGO, CORAL, SAFFRON, AQUA, ORCHID, SKY used for tool tiles. They are fixed light tones that do not adapt to theme or contrast settings.
C6. Tool tile colour pairs (c1, c2) are fixed per tool. With custom themes in Theme Studio they may clash, and some pairs are low contrast against text (SAFFRON with AQUA) (check).
C7. Contrast: subtle text and pale accent colours on tonal containers are not checked against a minimum ratio in any theme. Theme Studio allows custom accent colours with no contrast warning.
C8. The shapes are not consistent across the app: the hard coded corner radii (24 dp, 28 dp) in Camera and other native Views do not follow the chosen shape style (Classic, Soft, Expressive, Rounded, Pill, Sharp).
C9. Icons: IconKind uses custom drawn icons and Unicode symbols together (⚡, ★, ✍, ✏, ◀, ▶, 💛). Unicode glyphs render differently per phone and font, may show as empty boxes on old devices, and can look like emoji on some and monochrome on others. It also goes against the rule of no tick marks / consistent iconography.
C10. Labels such as "Sign ✍", "Markup ✏", "◀ Move", "Move ▶" mix symbols with words and break in Russian screen readers (the glyphs are read aloud).
C11. The plus sign inside labels ("+ Page", "+ Folder", "+ New folder...") is text, not an icon. Inconsistent with other add buttons.
C12. Typography: three bundled fonts (Comfortaa, Manrope, Nunito) are chosen by the theme, but native Views (Camera, Tools, EditPdf) and system dialogs may fall back to the system font (check mixed fonts on one screen). Comfortaa has weak Cyrillic support (check how Russian looks in that font).
C13. Splash and launch: the window theme starts with a plain window, then Compose draws Home. A white or dark flash can show before Home on cold start (check on phone). No Android 12 splash screen API configuration is visible.
C14. Home screen has many sections stacked (greeting, search, scan card, quick actions, recent, all tools, section chips). On a small phone (A12, 6.5 inch, 720p) this is long scrolling; the primary action is far from the thumb (check on phone).
C15. Home quick actions repeat the "All tools" content (Merge, Compress, Protect, Sign appear twice), and two buttons do the same (a big Scan card and a Scan quick action).
C16. The search on Home mixes tools, scans and settings in one list, but the empty result says only "Nothing found". No suggestions, no recent searches.
C17. Greeting changes by hour ("Good night" before 5) but not by name. It cannot be turned off, and the text is not time zone aware if the phone changes zone (check).
C18. Empty states are written text only ("Your workspace is empty"): no illustration, and the same empty state does not exist on Library with a guide (check).
C19. Settings hub has nine tiles with different sizes and rotation angles (195f, 40f, 75f are decorative values). Tiles carry only short descriptions; Documents shows usage "..." while loading (a literal "..." placeholder text, check on phone).
C20. Loading states: "Opening...", "Working on your PDF..." only show a busy message. No progress bar with percentage for long jobs (Compress, Search PDF, Backup). Only page counters for some.
C21. Dialogs are custom (ScDialog) but some places still use Android AlertDialog (Main.kt imports android.app.AlertDialog, Camera.kt dialog with a cancel disabled). They look different and may ignore the theme.
C22. Dialog buttons use text only buttons, while important destructive actions ("Delete", "Leave") are not visually distinct in all dialogs (some use danger style in rows, not in dialog buttons).
C23. "OK" is hard coded in English in several places (Library folder dialog, App Lock key). Russian users see "OK" (it is common, but not consistent with "Готово" used elsewhere).
C24. Toasts are not themed: they appear in the system style, not InkWave style, and in dark or OLED themes they look foreign.
C25. System bars: the app uses setDecorFitsSystemWindows(false) but does not call enableEdgeToEdge for all screens (only some). Status and navigation bar icon colours can be wrong in some themes (check light theme with dark status icons).
C26. Navigation: there is no bottom navigation or persistent tab bar; every screen is a separate Activity with a custom open and close animation. Moving between Home, My scans, Tools and Settings is always Back based. Shared element transitions are missing, and the old Activity animations (ink_open_enter) are not Material motion.
C27. Many screens are separate Activities, which means each one re reads theme and settings from storage on open (ThemeStore.load(act) in every activity). A short flash of the old theme is possible when changing theme (check Theme Studio apply).

## 7. Information, notices and wording problems

C28. In App notices: no explanation before the camera permission request about why the camera is needed. No explanation before the notification permission (check).
C29. ocrNote says "Check the text before you use it" in the dialog and again in a notification. Repeated every time with no "don't show again".
C30. OCR: only works for the languages downloaded (bundled tessdata). The language list and file size are not shown. No explanation of accuracy limits for handwriting, tables, or Russian.
C31. Privacy and About pages are one paragraph each. No version history link, no source link, no licence screen, no support contact, no "what we store" table.
C32. The About page shows version text; the dev builds show "1.2.0-dev.N" without telling it is a test build. No separation between dev and official in the UI.
C33. Terms such as "Smart helpers" are vague. The setting says it "picks a good filter for each page" and "names a new scan from its first words", but does not say it runs OCR and uses some CPU.
C34. The note "The change applies the next time you press Scan" appears as small text (Settings). Easy to miss.
C35. Printing: the Print help text tells people how to find printer plugins but the app can not detect which printer is connected or whether a print service is installed.
C36. Mixed tone and voice in text: friendly ("Saved 💛") in one place, formal ("Please try again", "Google Drive permission was not granted.") elsewhere, and short robotic labels in the Tools. Russian uses both "ты" ("Выбери", "Нажми") and "вы" ("Выберите", "Отсканируйте") in different screens. This is inconsistent.
C37. English capitalisation is inconsistent: "Scan Document" and "Scan document", "Backup & Restore" and "Backup and Restore", "Photos to PDF" and "Images to PDF" and "Фото в PDF" for both.
C38. Tool names differ between Home and Tools: "Images to PDF" (Tools list) versus "Photos to PDF" (Home). "Printer" (Settings tile) versus "Print PDF" (tool).
C39. "Split" says "Keep chosen pages", while "Delete pages" is a separate tool doing the opposite. Two tools for nearly one job, plus Reorder also deletes pages. Confusing for new people.
C40. Descriptions are very short ("Stamp your mark", "Turn pages around") and do not say what the tool will output (a new file? changes the original?). Nowhere does the app say clearly that the original file is never changed.
C41. Settings text lines such as "Your document stays yours" and "Your data stays yours" are marketing lines repeated in several places instead of concrete facts.

## 8. Accessibility

C42. Only about 35 contentDescription entries exist. Many icon only buttons (camera side buttons, page tools, drag handles, chips with icons) are native Views or Compose items without labels (check with TalkBack). One Compose icon has contentDescription = null.
C43. Native View screens (Camera, Tools, EditPdf) draw pages and handles on custom views (Canvas). TalkBack cannot reach pages, crop handles, signature box or markup canvas at all. The core scanning workflow is not usable without sight.
C44. Gestures: drag to reorder pages, long press for folder menu, corner dragging. No accessible alternative actions are provided for several (check). Long press only for folder menu and rename.
C45. Colour only meaning: selected chips and toggles rely on colour and shape; check that selected state is also announced (Role and selected semantics are not set in custom clickable items: check inkClick).
C46. No haptic or sound feedback setting, no larger touch mode, no high contrast theme, no colour blind safe check in Theme Studio.
C47. Live regions: busy messages and errors are not announced automatically to screen readers (check).
C48. Keyboard and external input: no focus order or key handling on any screen. On Chromebooks, tablets with keyboards, and Samsung DeX, the app is touch only.

## 9. Performance (check on phone)

C49. Every activity builds the theme from storage each time. Heavy decorative animations (shape morph, wavy bar, spring entrance of every tile) run during scrolling. On a Galaxy A12 (Helio P35, 3 to 4 GB) expect dropped frames. Not measured.
C50. Library loads all scan folders and reads meta.txt for each one, on the main thread? (load() is called in onResume and reads files synchronously, check). With hundreds of scans, opening My scans can freeze for a moment.
C51. Thumbnails are decoded from thumb.jpg through an LruCache of 40, with no size cap by memory, on the UI path for some views (check).
C52. Settings Documents usage counts files on a background thread (good) but shows "..." and is recalculated each time.
C53. Sorting and filtering run on the full list on every keystroke of search (computeShown inside remember keyed on text). Fine for small lists, slow for large.
C54. OCR runs on the main bundle Tesseract with a serial lock: one OCR at a time, and a long OCR blocks Smart helpers and Search PDF.
C55. APK size: two ABIs (arm64-v8a and armeabi-v7a), legacy native library packaging, no resource shrinking. Download size larger than needed. Not measured.

## 10. Process and documentation problems

C56. README, NOTICE, handoff and audit documents describe a state that moved (builds 141 to 167). They are not tied to the final commit and build.
C57. Old branches still exist on GitHub (audit/phase1-2, feature/m3-*, fix/*, theme/*). They clutter the repository and the workflow triggers still list some of them.
C58. The "device test list" has not been run by anyone. All changes since build 116 (about 50 builds) are untested on a real phone.
C59. No issue tracker, no changelog file, no contributing note. A future helper must read long handoff documents to know the state.
C60. No automated check that every visible string has both English and Russian (a missing translation shows English silently). No check for Cyrillic fonts.

---

## Count

156 problems: 34 in class A (data, stability, release), 62 in class B (missing or wrong behaviour), 60 in class C (design, wording, accessibility, performance, process). Items marked "check" are suspicions from reading code that need your phone to confirm.

## What I could not judge from code

Real colours and contrast, spacing, alignment, animation feel, how it looks in each theme, how big the touch areas feel with a thumb, speed on the A12, and how Russian text fits. Those need your phone or screenshots. If you send me screenshots of any screen, I can add a true pixel level section.

## Suggested order to fix (only after your yes)

1. Data safety: undo or trash for delete, atomic library save, temp file cleanup, unique temp names, password confirmation, App Lock clock.
2. Share to InkWave (send PDF or photo from other apps) and automatic edge detection.
3. State saving for editors, cancel buttons, progress for long jobs.
4. Accessibility labels and text scale tests, minimum touch sizes.
5. Language quality: plurals, one voice (ты or вы), one set of names.
6. targetSdk and library updates, lint review.


## Update: Cancel and safe pictures
Built after this report: JobCancel.kt (cooperative Cancel, BusyDialog) wired into compress, protect, make PDF, tool exports, Search PDF, OCR in the scan editor and Add to My scans in the viewer. SafeBitmap.kt decodes Sign, Markup and Search PDF pictures with a sample size. Tests: JobCancelTest, SafeBitmapTest. Not device tested. Steps that cannot be interrupted (a single PdfBox save, a single OCR call) finish in the background and are discarded.
