# InkWave for Windows: plan and tool list

This file is the plan for the Windows app. It lists every Android tool and feature, what each one needs on Windows, and the order to build them in. Nothing here is tested on a real Windows computer yet: the foundation is built and tested only by GitHub Actions.

## Decisions

- **Same language, same core.** Kotlin, with the pure `core` module shared with the Android app (`core/`). Today it already holds the page ranges, split plans, Word, Excel and PowerPoint writers, table finder, library, backup, code reading, redaction, compare, translation and print logic. It is tested on Windows and Linux by "Core on Windows and Linux".
- **Screen:** Compose Multiplatform for Desktop with Material 3, so the Windows app looks and feels like the Android one.
- **PDF engine:** Apache PDFBox 3 on the JVM (Apache-2.0). The Android app uses the same PDFBox family, so results match.
- **Separate Gradle build:** `windows/` has its own `settings.gradle.kts`. The Android build never sees it. Build with `./gradlew -p windows test` and `./gradlew -p windows createDistributable`.
- **Output:** a portable zip with its own Java (no install needed) and an `.msi` installer, both built by the "InkWave for Windows" workflow on `windows-latest`.
- **No scanner:** the Windows app has no scanner or camera scanning. It works with files and photos that already exist.
- **Same rules as Android:** every tool works unlimited, for life, for everyone; offline first; English and Russian for everything visible; nothing uploaded unless the person chooses an online part.
- **Licence:** GPLv3 like the Android app. MuPDF (AGPL) and other copyleft engines are not used without a decision.

## What is built now (foundation)

- App window with side menu by group, tool list with all 46 tools, English and Russian switch, light and dark theme.
- `ToolCatalog` in `core` (ids match the Android app) so both apps use one list.
- `PdfOps` engine on PDFBox, tested: merge and smart split (every N pages, at bookmarks).
- Two working tools: Merge and Smart Split. All other tools show as "Coming".
- Workflow `InkWave for Windows`: runs the engine tests and builds the portable zip and the installer.

## Tools by phase


### First version (built in the foundation)

| Id | Tool | What it does | Windows way | Shared code |
| --- | --- | --- | --- | --- |
| 0 | Merge | Join PDFs into one | PDFBox merge | core: none |
| 42 | Smart Split | Cut by pages, size, bookmarks or blanks | PDFBox, same plan as Android | core: SplitPlan |

### Phase 1: PDF page tools

| Id | Tool | What it does | Windows way | Shared code |
| --- | --- | --- | --- | --- |
| 1 | Split | Keep the pages you choose | PDFBox import pages | core: PageRange |
| 2 | Rotate | Turn pages | PDFBox page rotation | - |
| 3 | Reorder | Move and delete pages | Page grid with PDFBox renderer thumbnails | - |
| 6 | Compress | Make the file smaller | PDFBox image recompression (same method as Android) | core: BatchLogic |
| 7 | Watermark | Stamp text or a picture | PDFBox content stream stamp | - |
| 8 | Page numbers | Number the pages | PDFBox content stream text | - |
| 9 | Protect | Lock with a password | PDFBox StandardProtectionPolicy | - |
| 10 | Unlock | Remove the password | PDFBox load with password, save without encryption | - |
| 15 | Delete pages | Remove pages you choose | Same page grid as Reorder | core: PageRange |
| 17 | Crop pages | Trim page edges | PDFBox crop box | - |
| 18 | Multi page layout | Many pages on one sheet | PDFBox form XObject placing | - |
| 23 | PDF details | Title, author, hidden data | PDFBox document information and XMP | core: MetaId |
| 32 | Header and footer | Text above and below pages | PDFBox content stream text | - |
| 33 | Bookmarks | Make a clickable contents list | PDFBox outline | core: OutlineLogic |
| 35 | Extract text and pictures | Save the words and pictures of a PDF | PDFBox text and image extraction | core: ExtractLogic |
| 36 | Flatten and fix | Fix forms, repair a broken PDF | PDFBox flatten and rebuild | - |
| 38 | Page size | All pages in A4, Letter or your size | PDFBox scale and place pages | core: PageSizeLogic |
| 39 | Clean up pages | Find blank and repeated pages | Render small, compare, find blanks and copies | core: PageCompareLogic |
| 40 | Attachments | See, save and add files inside a PDF | PDFBox embedded files | core: AttachLogic |

### Phase 2: convert, edit and sign

| Id | Tool | What it does | Windows way | Shared code |
| --- | --- | --- | --- | --- |
| 4 | Photos to PDF | Pictures into PDF pages | ImageIO + PDFBox JPEGFactory | core: ImageBounds |
| 5 | PDF to images | Pages to pictures | PDFBox PDFRenderer to PNG/JPG | - |
| 11 | Sign | Add a signature | Signature image on page (PDFBox); digital signing later with BouncyCastle | core: none |
| 12 | Markup | Draw and write | Canvas drawing in Compose, written with PDFBox | - |
| 13 | Print PDF | Print a PDF | java.awt.print with PDFBox PDFPageable | core: PrintPageSelection |
| 16 | Edit PDF | Change text, add text and photos | PDFBox text positions plus overlay (same idea as Android EditPdf) | - |
| 22 | Fill form | Fill a PDF form | PDFBox AcroForm | core: DocFields |
| 26 | Batch queue | One action for many PDFs | Same engine as the tool it repeats | core: BatchLogic |
| 29 | Safe redaction | Black out private data for good | PDFBox black boxes plus removal of the text underneath | core: RedactLogic |
| 31 | Compare PDFs | See what changed between versions | PDFBox text diff and page images | core: DiffLogic, PageCompareLogic |
| 37 | Web page to PDF | Save a web page or .html as PDF | Microsoft Edge headless print to PDF (Edge is on every Windows) | core: WebPageLogic |
| 41 | PDF to Word | Make an editable Word file | PDFBox text positions into the same Word writer | core: DocxWriter, WordLayout |
| 43 | PDF to Excel | Turn tables into a spreadsheet | PDFBox words into the same table finder | core: TableDetect, XlsxWriter |
| 45 | PDF to PowerPoint | Turn pages into editable slides | PDFBox words and pictures into the same slide writer | core: PptxLayout, PptxWriter |

### Phase 3: photos, files and cloud

| Id | Tool | What it does | Windows way | Shared code |
| --- | --- | --- | --- | --- |
| 14 | Word & Excel | Open Office files, save as PDF | Apache POI to read, render through PDFBox or LibreOffice if found | - |
| 19 | Smart Erase | Remove things from a photo | OpenCV inpaint through JVM OpenCV, or ONNX model | needs the LiteRT model converted |
| 20 | ID photo | Passport size, even background | OpenCV + segmentation model (ONNX Runtime) | core: IdPhotoLogic |
| 21 | Scan codes | QR codes and barcodes | ZXing from an image file, webcam later | core: CodeDecode, CodeParse |
| 24 | Nextcloud and WebDAV | Open and save PDFs in your cloud | java.net.http WebDAV client | core: DavParse |
| 25 | Receipts and cards | Photo into fields | OCR plus field templates | core: DocFields |
| 27 | Recovery center | Bring back drafts and the trash | File based drafts and trash | core: ScanTrash, LibraryStore |
| 28 | Scan languages | More languages, better reading | Tess4J language packs from the app | core: ModelPacks |
| 30 | Translate document | Translate a PDF, scan or photo | Online translation API (optional), offline engine to decide | core: TranslateLogic |
| 34 | Read aloud | Listen to a PDF, scan or text | Windows speech (SAPI) through a small bridge | core: ReadAloudLogic |
| 44 | Enhance scan | Clean and straighten scanned pages | OpenCV filters and straightening (same recipes as Android) | needs the filters moved from the app into a shared place |

## Features that are not tools

| Feature | Windows way |
| --- | --- |
| Library of documents, folders, favourites | `LibraryStore` from core, files in the user folder |
| Trash and drafts | `ScanTrash` from core, Settings page like Android |
| Scanner and camera scan | **Not in the Windows app** (owner decision). Scanning stays on the phone. Windows only opens files and photos that already exist |
| Backup and restore | `BackupArchive` logic moved from the app into core, same file format so a backup moves between phone and PC |
| App lock | PIN only at first. Windows Hello later |
| Themes, motion, shapes (Make it yours) | Material 3 colour roles; same theme file format, later |
| Accessibility | Compose semantics, Narrator tested later, keyboard first |
| Languages | English and Russian through `tr()` |
| Offline models (OCR, ID photo, erase, translate) | Tess4J for OCR; ONNX Runtime for the picture models (the Android `.tflite` files must be converted). Packs download on demand like Android |
| Printing | `java.awt.print` |
| Share | Windows "Open with" and save to folder; no share sheet |
| Nextcloud and WebDAV | `java.net.http` with `DavParse` from core |
| Recent tools, search, favourites | `ToolUsageLogic` from core |

## Work to do before many tools can move

1. Move logic that is still inside the Android app (backup archive, scan filters recipes, Office reading) into `core` or a shared JVM module, so Windows can reuse it. Done one tool at a time with tests.
2. Choose the OCR path (Tess4J with downloaded language packs).
3. Choose the picture model path (convert LiteRT models to ONNX, check licences).
4. Code signing for the installer (without it Windows SmartScreen warns). Needs a certificate, which costs money: the owner decides.
5. Ask the Orion store (or any store) for its rules before choosing installer type: msi, exe or msix.

## Honest limits

- Windows Hello and some picture models need Windows only code and real testing on a PC. There is no PC in this workflow, so these come last and will be shipped as "beta" until someone tests them.
- Web page to PDF needs Microsoft Edge. It is on all current Windows 10 and 11 computers.


## Status

45 of the 46 tools work in the Windows app. Recovery center (27) is not built: the Windows app has no scanner, so it has no scan drafts or trash to recover. ID photo and Smart Erase use OpenCV (GrabCut and inpainting), so they are less fine than the trained models on the phone. Translate needs the person's own LibreTranslate server. Nothing has been tested on a real Windows computer, only in CI on windows-latest.
