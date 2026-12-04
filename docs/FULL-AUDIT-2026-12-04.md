# InkWave full audit, December 2026

For Jaikishan, and for any Claude session that continues the work.
State audited: main at 193 commits (versionCode 100193 and above), about 22,000 lines of Kotlin, 1,100 lines of tests.

## 0. How this was done, and what it cannot tell you

- Every Kotlin file was read in full (most by helper readers whose saved notes I used, the last six small files by me), plus the manifest, Gradle files, CI workflows, README, NOTICE, and the docs. Each claim below carries a file and line. I re-checked the most serious ones myself (the heart in the Save toast, the search placeholder, the "latest" release flag, the Play Services dependency).
- Nothing was run on a phone. Everything about look and feel is judged from code, so some points may feel different on the device. Treat the list as a very strong lead, then confirm on the phone.
- "Premium app" comparisons use CamScanner, Adobe Scan, Microsoft Lens, Genius Scan, Smallpdf, iLovePDF, Xodo, Acrobat, WPS Office, Google Drive scanner. They describe what those apps are known to do, not a feature by feature test.

## 1. The verdict in one page

InkWave already has more real features than most free scanners: scanner, many PDF tools, Word and Excel viewing and conversion, OCR in English and Russian, app lock, Drive backup, trash. The weakness is not missing power. It is that the app does not talk clearly to a human, and in a few places it quietly loses work.

The ten findings that matter most:

1. **Actions look like information and information looks like actions.** This is exactly the confusion you described. It comes from five shared building blocks, so fixing them fixes the whole app (section 3).
2. **Silent data loss.** The back arrow in the scan editor deletes an unsaved multi page scan without asking. Rotate and Crop silently delete signatures and markup. A signature can be deleted with one tap. Several save paths skip pages and still say "Saved" (section 4).
3. **A tap on a scan does not open it.** It opens a 12 row action list. Every premium app opens the document.
4. **Search promises more than it does.** Home says "Search tools, scans and settings" but never searches scans. My scans searches names only. There is no search inside text, although you already have OCR.
5. **No language switch.** Russian only appears if the phone itself is set to Russian. Your Russian work is invisible to anyone with an English phone.
6. **Memory risk on a 3 GB phone.** Saving a scan holds every processed page in memory at once.
7. **The scan name changes by itself later.** A background OCR renames the scan to its first words. For a passport or bank paper this puts personal text in the title and in shared file names, and nobody was told.
8. **A heart in the interface.** EditPdf.kt:1317 shows "Saved 💛". It breaks your own no hearts rule.
9. **The official release channel is not ready for Orion.** Every push to main is published as the "latest" GitHub release, even when it was signed with the debug key. Play Services is a closed dependency.
10. **The tools are not built as a flow.** Many tools jump from picker to Save with no preview, no options, and no "where is my file now" moment.

## 2. The psychology: eight human rules InkWave breaks

A person does not read an app. They glance, guess, and tap. They stay only if the guesses come true. These are the eight guesses people make, and where InkWave lets them down.

1. **"If it looks like a button, it is a button. If it is flat text, it is only a label."** Broken by ScPill versus ScChip (ScUi.kt:71 to 116): the information pill and the action chip are drawn the same. The Camera "Front side" label, the page count on Tools, the "3 / 5" counter and the Compare button all look alike. Fix: information becomes flat text or an outlined badge without fill. Only actions get a fill and a press state.
2. **"A row with an icon in a coloured circle is a destination."** Broken by InkRow (InkUi.kt:653): the same row is used for navigation, toggles and plain facts. The Settings Documents, Privacy, About and Printer pages are made of rows that cannot be tapped, next to rows that can (Printer page, "Open system print settings"). Fix: one visual rule. Tappable rows get a chevron and a pressed background. Information rows get no icon circle.
3. **"A decorative header icon is only decoration."** Broken by InkSection (InkUi.kt:411): a 44 dp coloured badge with an icon, the very same shape as the real tappable "My scans" button on Home (InkHome.kt:571). Fix: header icons become small, plain, and uncoloured, or the tappable one changes shape.
4. **"A card that is tappable looks lifted."** Broken by InkCard (InkUi.kt:234): clickable and read only cards look identical. Fix: tappable cards get a visible edge or a chevron and a press response.
5. **"When I touch something, something happens at once."** Broken at InkUi.kt:209 and :216: the only press feedback is a small scale, and it is turned off in reduced motion or performance mode. With those modes on, a tap gives no sign at all. Fix: always give a colour change on press, motion only decorates it.
6. **"I can undo."** Broken in many places: signature delete (ScanEdit.kt:505), rotate and crop clearing marks (ScanEdit.kt:975 to 987), the Leave arrow (ScanEdit.kt:185). Rule: no action that destroys work without either a confirm or an Undo bar.
7. **"The app tells me what happened and where my file is."** Broken after most tool runs: the person gets a toast or a Save dialog, but not "Saved to Documents/InkWave, Open, Share". Rule: every output ends on one result screen with the file name, the place, and three buttons.
8. **"My language is respected."** Broken by the missing language switch (Main.kt:97, tr follows the phone language) and by a few text mismatches, for example the locked PDF message tells you to use "Снять пароль" but the tool is called "Разблокировать" (PdfViewer.kt:319).

## 3. Confusion map (what you see, what a person thinks, what is true)

Severity: High, Medium, Low.

### Systemic (fix once, helps everywhere)

| Where | What the person sees | What they think | What is true | Sev |
|---|---|---|---|---|
| ScUi.kt:71 to 116 | Pills and chips identical | All are buttons | Pills are information | High |
| InkUi.kt:653 InkRow | Icon circle + title + subtitle | A place to go | Sometimes only a fact | High |
| InkUi.kt:411 InkSection | Coloured icon badge | A button | Decoration | High |
| InkUi.kt:234 InkCard | Same card | Tappable | Sometimes not | High |
| ScUi.kt:197 ScRow | Plain text lines | Labels | Real actions (Open, Share, Print, Tools...) | High |
| InkUi.kt:209, 216 | No feedback on touch in reduced motion | Broken app | Feedback disabled | High |

### Home (InkHome.kt)

- :647 The big round scan icon in the middle looks like a second scan button. It does nothing. Only the button under it works. Medium.
- :653 The main button bobs up and down for ever. A moving target is harder to hit and uses battery. Make it still. Medium.
- :592 Search placeholder promises scans, searches tools and settings only. High.
- :576 Only the thin inner text strip takes the tap. The rest of the pill is dead. Medium.
- :890 Returning users see the "workspace is empty" card for a moment before data loads. Looks like their scans vanished. High.
- :946 "Recent documents 12" shows a bare number with no unit and no "See all". Medium.
- :951 Recent rows open the viewer directly, so a scan cannot be edited from here, and there is no date, size or menu. Medium.
- :759 "3 p." is cryptic and looks like a chip. Write "3 pages". Low.

### Camera and scan editor

- Camera.kt: shutter has no haptic, no flash animation, no disabled state, and a silent gap after the tap. In Batch there is no thumbnail of the last page and no way to retake it. High for Batch.
- Camera.kt:509 a failed capture never resets the shooting flag, so the shutter can go dead with no message. Also after leaving the app mid shot. High.
- Camera.kt:188 and :561: the Front or Back label and the ID card flow use the page count, so switching modes with batch pages already taken gives the wrong side. High to Medium.
- ScanEdit.kt:163 to 172 and 266, 273: "Earlier" and "Later" use the same arrow icons as the page switcher, which only changes which page you view. Two arrow pairs, two meanings. High. Use a different move icon and the words "Move left", "Move right".
- ScanEdit.kt:276 to 287: "Compare" works only while pressed, with no hint "Hold to see the original". High.
- ScanEdit.kt:505: a small grey X deletes a saved signature at once. High (data loss).
- ScanEdit.kt:975 and :987 rotate and crop delete signature and markup, with only a toast afterwards. High.
- ScanEdit.kt:1081: after saving, a background OCR renames the scan to its first words. People do not expect the name to change later. High for privacy documents.
- Scan.kt: the pages live only in memory and in cache. If Android closes the app, they are gone. (ScanDraft now covers the scan editor, but not the camera before the editor opens.) High.

### My scans (Library.kt)

- :275 Tap opens a 12 row dialog, "Open" being row one. The More icon (:325) opens the same dialog, so two controls do the same, and the main gesture does the least useful thing. High.
- :123 Search covers names only. "Searchable PDF" (:431, :552) is an export, but a person will think it switches on search in the app. It does not. High.
- :937 and :1005 If the output stream is null the app still says "Saved". High (trust).

### Tools and Edit PDF

- Photos to PDF goes straight from picker to Save: no preview, no order, no rotate, no page size (A4 only), one photo per page, and a photo that fails to decode is skipped silently. High.
- Protect uses the same password for opening and owner rights, AES 128 only, no show password toggle, no warning that a lost password cannot be recovered (Tools.kt:834). High.
- Edit PDF: if PDFBox fails, every page is turned into a picture with no warning (EditPdf.kt:1286). High.
- Edit PDF: setAnnotations(empty) runs on every imported page, so links, form fields and comments on pages are dropped (EditPdf.kt:1265). High.
- Locked PDF in the viewer is a dead end: no password box (PdfViewer.kt:319). Medium.
- Settings hub: the scanner page has one setting. High contrast and Compact sit under "Motion and feel" (InkSettings.kt:913), and there is no text size setting. Medium.

### Office and OCR

- OfficeView: the only line saying "Simple view" scrolls away, and does not say what may be missing (text boxes, headers, footnotes, images in tables, columns beyond 200, rows beyond 20,000). Medium.
- OfficeView has zoom and Save as PDF only. No Share, Print, Open in the PDF viewer, page counter, search. Medium.
- SearchPdf: pages that cannot be decoded are skipped silently, and the result still says success. High.
- OCR reads one language per run (eng or rus), while OcrLayout uses both. Russian pages with English words read badly. Medium.

### Backup and lock

- Backup is plain ZIP with every scan and signature, no password option. Restore skips documents that already exist and only counts them, no "replace" or "keep both" choice. Drive keeps one single backup file that each upload overwrites. Medium to High.
- App lock: biometrics is never offered automatically, no lock delay setting (instant only). Medium.

## 4. Problems and risks, ranked

### A. Data loss and trust (fix first)

1. ScanEdit.kt:185 back arrow ends the screen and clears the draft with no question. Only the system back shows the Leave dialog.
2. ScanEdit.kt:975, :987 rotate and crop delete signatures and markup. Rotate the marks together with the page, or ask first.
3. ScanEdit.kt:1063 to 1072 a page that fails to process is skipped, and the Saved dialog shows success. Abort, or say "2 of 7 pages could not be saved".
4. ScanEdit.kt:505 and Sign.kt:207 to 215 signature delete without confirm or undo.
5. Library.kt:937, :1005 "Saved" shown when nothing was written.
6. SearchPdf.kt:60 skipped pages with a success result.
7. EditPdf.kt:1265 annotations stripped, and :1286 silent rasterise fallback.
8. ScanTrash: if the phone is full, the deletion note cannot be written, and the trash age falls back to the folder time (ScanTrash.kt:45 to 67).
9. Camera.kt:509 dead shutter after a failed capture.
10. ScanEdit.kt:1081 silent rename from OCR text.

### B. Memory and speed

- ScanEdit.kt:1061 to 1071 all pages stay as bitmaps until the end: 15 pages at 2500 x 1800 is more than 270 MB. Compress each page to its file at once and recycle.
- ScanFilters: three full copies per filter run; at save size 3000 px this is about 150 MB at peak per page on a 256 MB heap.
- Library.kt:776 load() runs on the main thread each time the screen resumes. With 1,000 scans that is 1,000 file reads on the UI thread. Move to a background load, cache the list, and page it.
- InkHome.kt:890 no loading state.
- Signature picture is drawn at pad size (about 300 x 150) and upscaled about 3 times, so signatures look soft (Sign.kt:234 to 344, ScanEdit usage). You want top quality: draw it at 3x.

### C. Wording and language

- Heart in the Save toast (EditPdf.kt:1317). The earlier audit also listed an emoji search to do across the app. I searched the Kotlin sources: this is the only one.
- No language switch (Main.kt:97).
- Locked PDF message names a tool that does not exist in Russian (PdfViewer.kt:319).
- "Photos to PDF" naming is now consistent, but check every dialog that still says "Images".

### D. Security and privacy

- Backup ZIP unencrypted. Signatures stored as plain PNG in app storage with no listing or protection beyond the app sandbox.
- App lock covers the app, not individual documents or folders.
- Office readers have a strong zip bomb defence (Office.kt:98 to 180). The kept budget of 120 MB is high for a 3 GB phone; 60 MB is safer.

## 5. What premium apps have and InkWave does not

Size: S is hours, M is a day or two of batches, L is several batches. AI means it needs a model.

### Scanner and camera
| Feature | Seen in | Size |
|---|---|---|
| Live document outline while aiming, auto capture when steady | Adobe Scan, Lens, CamScanner | M (SmartScan exists, check what it does live) |
| Tap to focus, pinch zoom, grid, exposure | all | S |
| Batch thumbnails strip, retake last, reorder | CamScanner, Lens | M |
| Shadow removal, de-noise, de-curl, finger removal | CamScanner, Lens | L (AI for finger and curl) |
| Whiteboard, Book mode (two pages), ID card with background removal | CamScanner | M, AI for background |
| Auto crop to document with magnetic corners in the editor | all | M |
| Remember last filter, default filter, default page size, default quality | Genius Scan, Adobe | S |

### Library
| Feature | Seen in | Size |
|---|---|---|
| Open on tap, long press for the menu, swipe actions | Drive, Adobe | S |
| Search inside the text of every scan (store OCR text) | Adobe, CamScanner, Drive | M |
| Folders you can nest, tags, sort options, list and grid view | Drive, CamScanner | M |
| Multi select with bulk share, merge, move, delete | CamScanner | S to M |
| Storage used, duplicate finder, large files | Files, CamScanner | S |
| Recently deleted with clear date shown | Photos | S (trash exists) |

### Viewer and editing
| Feature | Seen in | Size |
|---|---|---|
| Search in PDF, select and copy text, thumbnails, outline, last page memory, night page mode | Xodo, Acrobat | M to L |
| Highlight, underline, sticky notes, shapes, stamps | Xodo, Acrobat | M (Markup exists in part) |
| Fill forms, sign with saved signature, date stamp | Acrobat Fill and Sign | M |
| Edit text in place with real font matching | Acrobat, PDF Gear | L |
| Password box for locked PDFs | all | S |

### Tools
Present: merge, split, compress, protect, unlock, rotate, reorder, delete pages, photos to PDF, PDF to images, text export, Word and Excel conversion. Missing or partial compared with Smallpdf and iLovePDF: watermark, page numbers, header and footer, crop pages, flatten, redact, compare, repair, PDF to PPT, PPT to PDF, HTML or text to PDF, resize to a page size, extract images, metadata editor, bookmarks, batch run on several files, "recent tools" and favourites. Size: S each, M for redact and compare.

### Convenience and trust
- Onboarding of 3 short cards, then tips shown once at the right moment (a premium app teaches by doing).
- Widgets and a home screen shortcut: Scan, Last scan.
- Share target that also covers text, Word and Excel files (only PDF and images now).
- Automatic backup to a local folder, not only Drive. Several backup versions with dates, restore choosing Replace or Keep both. Optional password for the backup file.
- Language switch, text size, high contrast in an Accessibility page.
- App lock delay, auto biometric prompt, lock for single documents.

### AI features you liked in the other app
ID photo background and sizes, Smart Erase, photo translation, restore photo, count, formula reading. All need models. See section 8 for the plan. Honest limit: I cannot train a model here, only add existing open ones, and nothing can be judged without your phone.

## 6. Design critique

- **Chips.** Today there are four kinds that look the same: filter, action, information, mode. Proposal: Filter chips (solid when chosen, no tick, already done with ScChoice), action tiles (icon over text, done in editors), information badges (flat, no fill), mode tabs (underlined text, done in the camera). Define them once in a short component sheet so nobody invents a fifth.
- **Icon language.** The app now has about 30 icons drawn in code, but Move versus View, Share versus Export, and Save versus Save as are still unclear. Give each verb its own icon and always pair icon with a word.
- **Cards and rows.** Pick one rule: tappable things have a chevron or a visible edge. Information has none.
- **Colour.** Use the main colour only for the one thing you want pressed next on a screen. Today the red appears on chosen filter, Save, and the shutter ring at once on some screens.
- **Type.** Two sizes between 12 and 14 sp carry a lot of important notes (for example the scanner note at 13 sp). Notes that matter should be 14 sp or more with enough contrast.
- **Motion.** Keep it for meaning (a page moving to the folder), remove the endless bobbing, and never let it replace press feedback.
- **Empty and loading states.** Each list needs its own: loading shimmer, empty with one clear button, error with a retry. Home currently shows "empty" while loading.
- **Dialogs.** The Saved dialog and the busy dialog are fine, but the "twelve row" action list should be a bottom sheet with grouped sections (Open and share, Edit, Organise, Delete in red at the end).
- **Accessibility.** 48 dp touch targets (done in the touch area commit for the main controls), content descriptions for every icon button, text scale up to 200 percent, contrast checks on the soft colours.

## 7. If InkWave were built from scratch (my version)

**Structure: four places, one bottom bar.**
1. **Home**: one big Scan button, the three latest scans, three most used tools. Search at the top searches everything (names, text inside, tools, settings) and the placeholder says exactly that.
2. **Files**: all documents, folders, tags, trash. Tap opens. Long press selects.
3. **Tools**: grouped (Organise, Convert, Edit, Protect, Sign), each a short flow: pick, preview with options, run with progress and Cancel, result screen.
4. **Me**: settings in four pages only (Scanning, Look and language, Privacy and lock, Backup), plus About.

**The scan flow:** camera with live outline, batch strip at the bottom, then one review screen where pages can be reordered, filtered all at once, and saved. Saving writes one page at a time. A named draft survives everything.

**The tool flow:** every tool has the same four steps, so a person learns once. The result screen always shows file name, place, Open, Share, and "Do something else with this file" (Sign, Compress, Protect).

**Rules for every screen:** one primary action; every icon has a word; no silent change; undo for anything destructive; the same words for the same things in both languages; the app never changes a name or a file the person did not touch.

**Technical shape:** a small core (documents, scans, jobs, storage) with no Android classes in it, a design system (Ink) that already exists, and thin screens on top. This is also exactly what the Windows version needs (section 9).

## 8. Orion store and release readiness

What Orion is: a store of open source, tracker free apps, listed from public releases on GitHub, GitLab or Codeberg, approved before going live. I did not find its fee or review rules.

Blockers and risks:
1. **Play Services.** Drive backup uses com.google.android.gms:play-services-auth (build.gradle.kts:109, DriveBackupActivity.kt:25 to 27). It is closed source. Fix: make a "free" build flavour without Drive, or move Drive to an open sign in path. The free flavour then needs no INTERNET permission at all (the manifest has only INTERNET, CAMERA, POST_NOTIFICATIONS). That is a strong, honest "no trackers, no network" promise.
2. **Release channel.** build.yml:80 makes every main push a "latest" release, and if the signing secret is missing it signs with the debug key (build.yml:41 to 44, :70). A phone that installs one of those can never update to the real key. Fix: dev builds as prerelease only, official releases only from v tags (release.yml), and refuse to publish if the real key is missing.
3. **Release notes.** One technical line only. Add CHANGELOG.md in English and Russian and use it as the release body.
4. **Store files.** No screenshots, short or long description. Add them (fastlane style folder is fine).
5. **NOTICE.md gaps:** upstream versions of tess.aar and pdfbox.aar, tessdata variant, licence texts for Leptonica, libjpeg, libpng, Bouncy Castle. Needed before going public.
6. **Public repo.** It is private now. Orion needs public releases. The docs folder holds four internal audit and handoff files that talk about audits, repairs and Orion: review or move them before making the repo public. Your decision, not mine.
7. **Build health.** targetSdk 33 with compileSdk 37 (plan to raise, behaviour changes need testing), old libraries (activity-compose 1.9.0, core-ktx 1.13.1, work 2.9.0, play-services-auth 22.0.0), binary tess.aar and pdfbox.aar in app/libs without recorded source, a very loose R8 file (keep everything in com.inkwave.app, no obfuscation, ignore warnings) which makes the APK larger than needed. All fixable, none urgent.

## 9. Windows plan (after Android is stable)

Honest view: a Windows app is a second product, not a recompile. Today the code uses Android Compose, Camera2, SAF, WorkManager, biometric, pdfbox-android, a Tesseract Android binary and Play Services. What can be shared:

- **Backup ZIP format and library file format** are already portable. Keep them unchanged, so scans move between phone and PC.
- **Design system (Ink)** can move to Compose Multiplatform for desktop with modest work.
- **Core logic** (page math, filters on plain arrays, library parsing, trash rules, job cancel, OCR layout, Office readers, SafeXml) is mostly plain Kotlin and can move to a shared module. The unit tests move with it.
- **Replace on Windows:** pdfbox-android with Apache PDFBox or PDFium, Tesseract Android with tess4j, SAF with normal file dialogs, camera with import and a scanner (WIA) or webcam, notifications and lock with Windows equivalents.

Order: (1) finish Android trust fixes and the affordance system, (2) extract a plain Kotlin "core" module and run its tests on desktop in CI, (3) a desktop shell with Library, Viewer and the PDF tools, (4) scanner import, (5) installer and signing. A first useful Windows version is Files plus Tools plus Viewer, without camera.

## 10. Batch plan

Each batch is two features, finished completely, with tests where there is logic, built by CI, and tested by you on the phone before the next. Total: 16 batches for the full list. The first 8 make the app trustworthy and clear; the rest make it complete.

| # | Two features | Why now |
|---|---|---|
| 1 | Data loss fixes (Leave on arrow, rotate and crop keep marks, signature delete confirm, honest save results, null stream, skipped pages, heart removed) + shutter dead bug | Never lose a person's work |
| 2 | Affordance system: split information badges from action chips, tappable rows and cards with chevron and press colour, section header icons | Fixes your main confusion everywhere |
| 3 | Open on tap in My scans with a grouped action sheet + library load off the main thread with loading and empty states | Core daily use |
| 4 | Real search: Home searches scans too, OCR text stored per scan and searched in My scans | Keeps the promise in the placeholder |
| 5 | Language switch (English, Russian, system) + Accessibility page (text size, contrast, motion) with press feedback in every mode | Your Russian and everyone's comfort |
| 6 | Camera: haptic and flash on shutter, batch strip with retake, tap to focus, grid, fix mode and side bugs | The first thing people use |
| 7 | Scan save in a stream (one page at a time) + signature quality and a Signatures manager | Memory and quality |
| 8 | Result screen for every tool (name, place, Open, Share, next step) + Photos to PDF with preview, order, rotate, page size | The tool flow becomes one flow |
| 9 | Viewer: search, thumbnails, outline, last page, password box | Reading experience |
| 10 | Edit PDF: keep annotations, warn before rasterising, autosave and recover | Edit safety |
| 11 | Protect options (separate passwords, AES 256, permissions, show password) + new tools: watermark, page numbers | Parity with Smallpdf |
| 12 | Folders and tags, sort and views, multi select bulk actions | Large libraries |
| 13 | Backup: password, versions with dates, Replace or Keep both, local folder + App lock delay and auto biometric | Safety |
| 14 | ID photo background and sizes list (open model) + Smart Erase (open model) | The wow features, licence checked |
| 15 | Free flavour without Play Services, release channel fixes, changelog, NOTICE, screenshots, public repo prep | Orion |
| 16 | Core extraction and desktop CI spike | Windows start |

Further later batches: Office viewer actions and more formats, onboarding and widgets, redact and compare, offline translation (open engine), targetSdk and dependency upgrade.

## 11. Decisions only you can make

1. Make the repo public for Orion, and when.
2. Whether to ship a free flavour without Google Drive.
3. Which language default: follow the phone, or Russian first.
4. Bottom bar navigation (section 7). Not approved yet.
5. Whether the scan name may ever be changed automatically (my advice: only suggest it).
6. Open models for the AI features: confirm after the licence check.
7. When to cut the first official release (v1.0.0) and sign it with the real key.

## 12. Rules for the next Claude session

Read docs/HANDOFF-AUDIT-FIXES.md first (section 00 and 0 are current). Follow the owner rules there. Start from batch 1 of this plan when he says yes. Do not change package name, signing identity or the data format without his approval and a migration plan. Never claim device testing.

## 13. Addendum: the six small files read last

- **InkDialogs.kt** (native pop-ups). These AlertDialogs use Android's own old Material theme with plain text buttons, not Ink components. Still used in Camera.kt (2 places) and Sign.kt (4 places), so a person sees two dialog styles in one flow: the rounded Ink dialog and this one. Light or dark is chosen by a brightness guess (line 14), not by the real theme mode. Fix: move these pop-ups to ScDialog and delete the file. Medium.
- **InkFonts.kt.** Clean. The cache is a plain HashMap that could be touched by two threads (line 15); harmless today. There is no check that a chosen font has every Cyrillic glyph. Low.
- **InkTint.kt.** Clean. A comment (line 14) says dark tiles are "like Orion", meaning another app is being used as a style reference: fine for a mood, but keep the identity your own. There is no contrast check for custom hues. Low.
- **NativeTheme.kt.** It reads the saved theme from storage on every call (line 20), so every pop-up repeats that work, and any theme mode other than Light and System is treated as dark (line 24). It lacks the error colour and a third surface, which is why native screens cannot match the new look fully. Low to Medium. It disappears with the pop-up move above.
- **PdfPageSubset.kt** (used by printing). It loads the whole PDF into memory (lines 10 and 14), so printing pages from a big PDF can run a 3 GB phone out of memory. PdfBox can use a temporary file instead. A password protected PDF throws a raw error with no friendly message. Medium.
- **TouchPad.kt.** Now used only by Sign.kt:127 since the camera moved to Compose. It overwrites any touch delegate the parent already has, and the larger touch area is not announced to screen readers. When Sign moves fully to Compose it can be deleted. Low.

Batch 1 and 2 of the plan are unchanged. Add to batch 15 (cleanup): move the six native pop-ups to ScDialog, delete InkDialogs.kt, NativeTheme.kt and TouchPad.kt when nothing uses them, and make PdfPageSubset use a temporary file.

## 14. Addendum two: the last files I had not opened

Files read now: `InkWaveBackHandlerCompat.kt`, both `themes.xml` files, the four screen animation files, the stray `AndroidManifest.xml.before_internet`, the repair mission handoff, the test folder listing, and the manifest orientation lines. Resources that are only icons and fonts were listed, not studied (the three font files are binary, the launcher icons are vector drawings).

- **Launch colour flash (themes.xml).** The window background before the app draws is a fixed lavender (`#FFF4F2FA`) in light and a fixed near black in dark. Your own theme can be cream, red or anything else, so every start can flash the wrong colour for a moment, which feels unpolished next to a premium app. Fix: use the Android 12 splash screen with your colour and logo, and set the window colour from the saved theme. Medium.
- **Screen animations ignore your motion setting.** The slide and fade between screens (`res/anim`, 220 to 450 ms) are always on, even in reduced motion and performance mode. Fix: keep them on only in Full mode. Low to Medium (accessibility).
- **All 16 activities are locked to portrait** (manifest). Android 16 ignores this on large screens, and a tablet or a Windows style window would look wrong. This is the rotation batch in the plan.
- **`InkWaveBackHandlerCompat.kt`** declares a function inside the `androidx.activity` package, which belongs to another library. It works today, but a future activity library update could add the same name and break the build. Fix: import `androidx.activity.compose.BackHandler` directly and delete the file. Low.
- **Stray `AndroidManifest.xml.before_internet`** is an old manifest left in the repo (the first audit marked it "not fixed, harmless"). It is out of date and confusing for anyone who makes the repo public. Delete it. Low.
- **Tests.** 17 test files with about 126 tests, all pure Kotlin (no phone tests, no screen tests). They cover lock, backup, print, zip and XML safety, library file, trash, draft, cancel, temp files. They do **not** cover: scan filters and image maths, camera logic, the editors, the tool page maths in `Tools.kt`, Office reading beyond zip and XML safety, old Word and Excel reading, OCR layout, searchable PDF, Library logic, Photos to PDF. Add tests with each batch, starting with the filters and the page tools.
- **Handoff repair mission (older doc).** Its list agrees with this audit. Still open there, and now also in this plan: bitmap ownership, lint classification, licence texts, the unverified release workflow, `get.sh` and `push.sh` never run. Automatic page edge detection is documented as not existing: the crop frame starts at a 4 percent inset and is moved by hand. That is a premium gap (plan batch 6 should include it as a separate feature, with your yes).
- **Old GitHub branches** (`feature/m3-*`, `audit/phase1-2`, `fix/*`, `theme/*`) still exist. Only you can delete them on GitHub. Do this before making the repo public.

That is every file in the repo now: all Kotlin, the manifest and both old and new manifest, Gradle and CI files, scripts, docs, resources, and the test list.
