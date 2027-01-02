# Changelog

All notable changes to InkWave. Development builds are published as pre-releases; official releases come from version tags.

## Unreleased
- Audit fix: Excel files with a huge empty gap between rows no longer shift later data to the wrong row; reading stops at the gap.
- Audit fixes: page thumbnails in tools are limited by memory size; Markup undo keeps the last 100 steps; QR reader stops its worker when closed; page size ignores invalid numbers; Smart Split size guard.
- Audit fixes: Settings cleanup keeps scan and edit drafts; every scan gets its own folder; long PDFs say exactly which pages were left out; scanned Word pages are never blank; a bad picture no longer stops Word, PowerPoint or Extract; PowerPoint pages of other sizes fit the slide; Word paragraphs continue across page breaks.
- Fixes from the audit: a killed scan editor comes back to the same page and name, picture extraction never leaves a half written file in the zip, a language pack counts as installed only when it has the exact checked size, and the View toggle and Download buttons are bigger and have a label for TalkBack.
- New tool PDF to PowerPoint: one slide per page with real editable text boxes in place, pictures where they were, OCR for scanned pages (or keep them as pictures).
- New tool Enhance scan: cleans every page of a scanned PDF (Magic colour, Sharp text, Shadows out, Document, Black and white), straightens tilted pages, shows page 1 before and after, saves a new PDF.
- New tool PDF to Excel: finds tables by the layout of the text (and OCR for scans) and makes an .xlsx, one sheet per page, numbers as real numbers.
- Scan editor: new Adjust panel with Brightness, Contrast, Sharpness and Shadow removal sliders on top of any filter, live preview, Reset, same settings for all pages; saved in drafts.
- Three new scan filters: Magic colour (colour kept, paper white, even light), Shadows out (only shadows go) and Sharp text (clean grey page, crisp text).
- The "PDF saved" window of every page tool now shows the result: first page, page count and size.
- Every single file tool (PDF to Word, Smart Split, Extract, Flatten, Page size) now opens with a file card: first page picture, page count and file size.
- New tool Smart Split: cut a PDF every N pages, by file size, at bookmarks (named after them) or at blank pages; all parts in one zip.
- New tool PDF to Word: makes an editable .docx on the phone with headings, paragraphs, bold text and pictures; scanned pages are read with OCR. Open or share when done.
- Page pictures in Merge, Reorder and the other page tools now load right away: own workers, visible pages first, no more waiting behind saves, failed pictures retried.

### Smaller audit fixes (batch 6)
- Form fill: typed values show in viewers that rebuild field looks.
- Page size: a big margin on a small sheet no longer gives a blank page.
- Backups with the maximum number of files restore (the file list limit was too small).
- Downloading a language or quality pack never removes the pack you already have, and leaving the Models screen stops the download.
- Erase pictures saved in the same minute no longer share a name; accessibility settings are read again after a failed first read.

### Honest results and leaks (audit batch 5)
- Erase, Signature, PDF to pictures, Extract pictures and the phone check report say Saved only when the file was really written.
- Merge, crop, layout and the other page tools fail clearly if a page cannot be drawn, instead of finishing with a page missing.
- Clear temporary files leaves files used in the last 10 minutes alone, so an open viewer or running job is not broken.
- Bookmarks no longer crash on an empty PDF; Recovery says so when a restore could not be written.
- A corrupt PDF no longer leaves a file handle open in Translate, text reading and import.

### Crash and data fixes (audit batch 4)
- Scanning a QR code with a broken mail link no longer crashes the app.
- Camera: every shot is saved to the draft at once, so shots can be recovered if the app is killed.
- Camera: an empty copy of a gallery photo is a failed copy, so your original is never deleted after it.
- Meta, Form fill and Translate refuse a PDF too large for the phone's memory instead of crashing.
- Sharing to InkWave reads the right item for one file or many.
- Compare, Bookmarks and Clean no longer crash if the document closes while a page is drawing.

### Trash moved to Settings
- The Trash chip is gone from My scans. Settings, Trash now holds deleted scans: tap one to restore it (with its folder and favourite mark) or delete it for good, or empty the whole Trash.

### Smaller fixes (audit batch 3)
- Backups with one very large file can be restored (restore limit now matches the backup limit).
- Backup file names include milliseconds, so two backups in one second never share a name.
- Opening a WebDAV PDF no longer deletes the cached copy of another PDF that is still open.
- Edit PDF and Tools finish a Save that is still running before they clean up when you leave.
- Each PDF viewer screen has its own private copy of a streamed PDF.
- The Office tool only offers Word, Excel and PDF files, and a very large PDF (over 300 MB) is refused clearly.

### Steadier scanning and viewing (audit batch 2)
- Scanning many pages uses much less memory: pictures that are replaced are released straight away.
- Two quick taps on a text language no longer mix up the results; a crop that finishes late no longer lands on the wrong page.
- The scan editor keeps your page and scan name when the screen restarts (dark mode, font size).
- Camera releases its preview and background thread when you leave.
- Password PDFs: after you enter the password, Search, Print, bookmarks and import use the readable copy.
- PDFs from apps that give a stream (not a file) now open through a private copy.
- Office pages that fail to draw no longer leak memory; closing a PDF while a page is drawing is safe.

### Safer data (audit batch 1)
- Tags are no longer erased from My scans when you mark a favourite or move a scan.
- A protected backup is never written unprotected: if the screen restarts while choosing where to save, nothing is saved and you are told.
- Backups are checked as they are written and rebuilt if a scan changed meanwhile, so they restore cleanly.
- A restore cut off half way puts the original document back when the app starts.
- Library file writes are done one at a time, and Smart scan tags are kept.
- Scan editor: no crash after deleting pages in the camera strip; a copied page has its own photo; ID card mode warns when there are more than two pages.
- Office documents each get their own temporary file; Save no longer says Saved when nothing was written (Office, Tools, Edit PDF, Main, Translate, Doc read, Compare).

### Motion and screen reader fixes
- Motion and feel opens on its own page, not over Make it yours; Back returns to Accessibility.
- Names for TalkBack: Home search field, App Lock delete key, Notifications back button.
- QA robot: all 11 flows pass; it only counts InkWave crashes.

### Run full check
- About, Phone check: one button runs about 25 real tests on the phone (storage, filters, PDF merge, split, lock, OCR in English and Russian, backup lock, key store, colour contrast, tool texts, screens) and writes a plain report that can be copied, sent or saved. It uses small samples made on the spot, never your documents.

### Look fixes
- Motion and feel sheet: the list keeps its place when you change a setting, and the old Moving shapes switch (for tiles that no longer exist) is gone.
- Palette swatches and accents stay close to their name (Amber is amber, not green); one header style on every Settings page; dialogs have round corners all round; Notifications rows have their own icons; Signatures uses the shared empty panel; Merge/Multi page, Compress/Flatten and Clean up pages have different icons; the Scan label lines up; About says LiteRT.

### Audit fixes
- Accessibility, Motion and feel now opens the Motion sheet instead of Mode.
- Back from Language returns to Accessibility, and from Printer to Documents.
- Release SBOM now lists every resolved library, not only direct ones.
- Scan file provider now only serves files strictly inside the scans folder (new PathGuard with tests).
- Web page capture blocks mixed content and only follows http and https links.
- Removed the unused "Coming soon" fallback; lint summary now shows the target SDK warning; weekly update checks for GitHub Actions.

### Clearer tool names
- "Extra reading" is now "Scan languages", "Cloud folders" is "Nextcloud and WebDAV", and "Delete pages" says it is for pages you choose yourself.

### Settings list
- Settings is a grouped list (Appearance, Documents, Protection, Phone and access, About) instead of coloured tiles. Make it yours shows the current mode and colour.
- Language is under Accessibility, together with Motion and feel. Printer is under Documents.

### Scan back in the bar
- Scan is a highlighted button in the middle of the home bar again (Home, Documents, Scan, Tools, Settings).

### Material 3 Expressive, stage 3
- Switches use the official Switch, plain sliders use the official Slider (colour sliders keep their gradient track), and screen headers use the official TopAppBar. Dialogs already used the official AlertDialog.

### Material 3 Expressive, stage 2
- Buttons use the official Material 3 Expressive Button with press shape change, text buttons use TextButton, plain filter chips use FilterChip and toggles use ToggleButton. Chips with long press or icons keep the InkWave version.

### Material 3 Expressive, stage 1
- Home uses the official ShortNavigationBar (Home, Documents, Tools, Settings) with an extended Scan button above it.
- Loading uses the official LoadingIndicator and wavy progress line.

### UI refinement, phase 7
- My scans: the document menu button is 48 dp and has a spoken label.

### UI refinement, phase 6
- Settings: the Privacy page now tells the truth about internet use (and says the free version has none), About shows the licence, a source code link and the full list of open source parts, and Documents has a Clear temporary files row. The Accessibility tile mentions the screen reader.

### UI refinement, phase 5
- PDF viewer: zoom out and zoom in buttons next to the page number (pinch and double tap still work), a proper icon for the More menu, and a clearer screen when a PDF cannot be opened.
- Signature list uses the shared close icon.

### New scan filters
- The 7 old filters are replaced by 14 made with OpenCV: Original, Auto, Document, Black and white, Strong B&W, Receipt, Whiteboard, Book, Vivid, Soft, Warm, Cool, Grey, Sepia. Shadows and uneven light are removed on the paper filters. No new library: OpenCV was already used for page edges.
- Smart scan now picks Document for normal pages. Old drafts with an unknown filter number open as Original.

### UI refinement, phase 4
- The page editor has a landscape layout: the page fills the left side and the page switcher, filters, tools and Save sit in a scrolling panel on the right. Portrait is unchanged.

### UI refinement, phase 3
- My scans can show documents as a list or as a grid with large thumbnails. The choice is remembered.
- My scans: clearer loading and empty messages, selected cards are announced to screen readers, and Print moved into the document menu so rows are less crowded.
- Home shows the last tools you used as a quick row.

### UI refinement, phase 2
- Home has a bottom bar: Home, Documents, a centre Scan button, Tools and Settings. It hides while the keyboard is open.
- The header no longer repeats Settings and My scans, and the quick actions no longer repeat Scan and My scans.

### UI refinement, phase 1
- Shared layout numbers (`InkSpec`) and one shared empty, loading, error and done panel (`InkStatePanel`).
- Batch queue no longer reports false name clashes on a second run.
- Drive backup: toggling the daily backup no longer restarts the screen. WebDAV save errors are logged.
- README: the internet list and the backup encryption text now match the app.
- Accessibility: a TalkBack section in Settings (status, spoken progress and results, larger 56 dp buttons, link to Android accessibility settings). Errors and saved files are announced to screen readers. Animations turn off when Android's remove animations is on. Compare marks use a dashed frame for old words and a solid frame for new words, not only colour. Safe redaction lets you add boxes by typing percentages and lists each box with a Remove button.
- Icons: the eight newest tools (Bookmarks, Read aloud, Extract, Flatten and fix, Web page to PDF, Page size, Clean up pages, Attachments) now each have their own icon on the new home screen instead of a shared one.
- New tool Clean up pages: finds blank pages and repeated pages in a PDF, shows each with a picture, you choose which to remove and save a new PDF (strict, normal or loose). Works offline.
- New tool Attachments: lists the files hidden inside a PDF, saves one or all (zip), removes them, and adds files into a PDF. The files are never opened by the app. Works offline.
- Safety: big PDFs are checked against the phone's memory before heavy work, and Flatten, Page size, Extract and text reading now say so instead of crashing. The Compare chat key is now stored locked in the phone's secure storage (an older plain key is locked automatically). Late results never touch a screen you already closed. The web page tool now starts every address clean (no old cookies, history or cache) and uses Safe Browsing. New privacy policy in docs/PRIVACY.md.
- New tool Web page to PDF: opens a web page in the phone's own browser engine (type an address in the full version; .html files from the phone in both versions) and saves it as PDF, or sends it to the print dialog for neater page breaks. No outside service, so no limits. Cookies are cleared when you leave.
- New tool Page size: puts every page on A4, A3, A5, Letter, Legal or your own size, with margins, either the whole page (Fit) or the sheet filled (Fill). Text stays text. Works offline.
- New tool Extract text and pictures: saves all the text of a PDF, scan or photo as a .txt file (scans are read on the phone), and saves the pictures inside a PDF as one zip in their own quality. Works offline, no limits.
- New tool Flatten and fix: flatten form fields into the page, turn every page into a picture so nothing can be edited, or rebuild a damaged PDF that will not open (it checks that all pages are there). The original is never changed. Works offline.
- New tool Bookmarks: builds a clickable table of contents for a PDF. It suggests headings from big or bold lines, you rename, move, indent, add or remove entries, and the file is saved with bookmarks. Works offline, text PDFs only.
- New tool Read aloud: the phone's own voice reads a PDF, scan, photo or text file sentence by sentence with the sentence highlighted, speed, voice language, sleep timer, and saving as a WAV audio file. No limits, works offline if the phone has the voice.
- Translate document has no limits: it translates on the phone (each language pack downloads once, then it works offline) or through your own LibreTranslate server. The public MyMemory service (small daily limit) and the unofficial Google web address are removed, so nothing can run out for people who use the app.
- New tool Compare PDFs: pick an old and a new version; it finds words that were added, removed or changed, lists them with page numbers, marks them in red (old) and green (new) on the pages, and saves a change report as PDF. Text PDFs are read directly, scans on the phone. The full version can also write a short summary through a chat service you set up (any OpenAI compatible address and key); only the list of changed passages is sent.
- New tool Header and footer: text at the top and bottom of pages with {page}, {total} and {date}. Watermark gets a picture mode, and Watermark, Page numbers and Header and footer can now go on a page range (like 1-3, 5, 8-) and on odd or even pages only.
- New tool Safe redaction: draw black boxes (or let it find emails, phone numbers, card numbers, IBANs, links and words you type), and every page with a box is saved as a picture with the boxes burned in, so the text underneath is really gone. The new file carries no old title or author, and the app checks that no text is left on the redacted pages. Works fully offline.
- New tool Translate document: reads the text of a PDF, scan or photo on the phone (you can fix it), translates it (full version, internet: free public service or your own LibreTranslate server) and saves the result as PDF or text. The free version reads and saves the text but does not translate. Target languages are the ones the saved PDF can write: English, Russian, Spanish, German, French, Italian, Portuguese, Turkish, Polish, Ukrainian.
- Dependency record: `docs/DEPENDENCIES.md` lists every library, bundled file and model with version, source, licence and checksum. The Check workflow fails if a library or an AAR changes without being recorded, and every build now publishes `sbom.json` (CycloneDX parts list, direct libraries only).
- Code layout: the biggest files (Tools, Edit PDF, Library, Main) are split by job. No behaviour change.
- Landscape and wide screens: Library, Edit PDF, Tools, Settings, Batch queue, Recovery, Extra reading, Receipts and cards, PDF details, Fill form, Photos to PDF, Cloud folders and Phone check now rotate. Simple list and form screens keep a comfortable width. The camera, scan editor, Home, code scanner, ID photo and Erase stay portrait.
- Errors: about 120 broad catches now go through one handler. Fatal system errors are no longer swallowed, and every other caught error is noted in a small problem log (time, kind of error, place in the code, never document content). Phone check can copy or clear it.
- Fix: pictures are now always brought to the size limit (a 4000 px photo no longer stays at full size).
- PDF import checks free space first, uses smaller page pictures when space is tight, and stops with a clear message if the phone runs out of room.
- Rotate and crop: after signatures or marks are removed, a banner offers Undo, and the warning says exactly what will be removed.
- Search inside scans matches the start of words only (no more hits in the middle of a word). New switch to pause reading scans in the background and a button to delete the search text.
- Backups: a failed cleanup of old backups is now shown as a warning, and a successful one is reported.
- Tests: the free version's tests now run in every build, with a contract test that it has no online parts.
- Phone check: Settings, About has a checklist of things to try on your phone, with a button that copies the ones not yet checked.
- Build: the pure logic now lives in a separate core module (no Android parts) with its tests, checked on Windows and Linux in a new workflow. Groundwork for a Windows app.
- Full version: Extra reading. Download more text reading languages (German, French, Spanish, Italian, Portuguese, Dutch, Polish, Ukrainian, Turkish, Arabic, Hindi, Chinese, Japanese, Korean) or the best quality English and Russian. Files are checked against a fixed checksum before use and can be deleted.
- Build: the publishing step is separate and the only one allowed to write; lint checks release builds too; get.sh also fetches the free APK.
- Full version: optional online spelling fix for new scan names (off by default, only the short name is sent to LanguageTool, never the page).
- New: Batch queue. Pick many PDFs, choose one action (compress, rotate, remove hidden details, lock with a password) and a folder. Results are saved as new files, originals stay untouched, failures are listed and can be retried.
- New: Recovery center. One place for an unfinished scan, an unfinished PDF edit, the Trash and the last copy of folders, tags and favourites.
- Scanner: smart names and tags. Receipts, invoices, contracts, statements, IDs, certificates and tickets are recognised on the phone, the scan is named after them (for receipts and invoices with the shop and the date on the paper) and gets a tag. Can be turned off in Settings.
- New: Receipts and cards. Reads a photo of a receipt (shop, date, items, tax, total, CSV export) or a business card (name, title, company, phones, emails, sites, address, add to contacts) in English or Russian. Fields stay editable. In the full version the total can be converted with ECB rates.
- Accessibility: screen reader names for round buttons, headings, switches that announce on or off, selected chips, busy messages read aloud, and 48 dp touch targets when a screen reader is on.
- Viewer: Reading look (Normal, Night, Sepia, a dimmer, and Night when the phone is in dark mode). It changes only how pages look.
- New: home screen widgets, a Scan button and a Recent PDFs list (names are hidden when App Lock is on).
- Viewer: bookmarks (a ribbon next to the page number, a Bookmarks list, rename, delete, and save a copy of the PDF with the bookmarks inside).
- New (full version): Cloud folders for Nextcloud, ownCloud and WebDAV: browse, open PDFs, send PDFs, new folders, and "Save to a cloud folder" after a result. The login is locked with a key in the phone secure storage.
- Compress: shows the current size, describes each level, can aim for a size you pick (online not needed), and shows before and after so you can save or try another level.
- New: PDF details (title, author, subject, keywords, remove hidden details; in the full version an optional lookup by ISBN or DOI from Open Library and Crossref).

- New: Scan codes (QR and barcodes from the camera or a photo, history, Quick Settings tile, and in the full version a product lookup and a "where does it lead" link check).
- New: Fill form, for PDFs with form fields (text, boxes, choices), with an option to lock the answers.

- Scanner: a small AI model now finds the page, OpenCV sharpens the corners, edges are the backup.
- Scanner: page finding now uses OpenCV (native) with InkWave's own detector as a backup.
- Scanner: the camera outlines the page it sees, optional Auto capture (button A) takes the photo when the page holds still, shots and imported photos arrive cropped to the page, and the crop screen has an Auto button.
- Two versions: **full** (optional Google Drive backup) and **free** (no Google parts, no internet permission).
- Library: sort (newest, oldest, name, pages), tags with filter, select all, share many PDFs at once. Folders and favorites as before.
- Backup: optional password (AES 256), Replace or Keep both on restore, dated backups in a folder you choose with daily automatic copies.
- App Lock: lock delay (immediately, 30 seconds, 1, 5, 15 minutes) and fingerprint prompt on start.
- Protect options (print, copy, edit), watermark and page number options with live preview.
- Viewer: search, contents, pages overview, password PDFs, resume last page. Edit PDF keeps unfinished edits for 7 days.
- Scanner: tap to focus, grid, page strip, searchable scans, photos to PDF with page size and margin.
- Accessibility: text size, high contrast, reduced animation, compact lists. English and Russian everywhere.
- Release channel: development builds are pre-releases (never marked latest); only the newest 10 are kept.

## ID photo (unreleased)
- New tool ID photo: cuts the person out on the phone, plain backgrounds, passport sizes at 300 dpi, oval guide, single photo or print sheet (10 x 15 cm, A4). No claim of official compliance.
