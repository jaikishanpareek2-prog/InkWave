# InkWave privacy policy

InkWave is a private PDF toolkit and scanner. It has no accounts, no analytics, no ads and no tracking. Your documents stay on your phone unless you choose a feature that sends something away, and every such feature is listed here.

Last updated: 12 December 2026.

## What stays on the phone
Scanning, OCR, all PDF tools, Read aloud, Translate on the phone, Bookmarks, Extract, Flatten and fix, Page size, Compare (without the optional summary), Safe redaction and Header and footer work fully on the phone. Files are processed in the app's own storage and in temporary files that are deleted afterwards. A small local problem log (time, kind of error, place in the code, never document content) can be copied or cleared in Phone check. It is never sent anywhere.

## The free version
The free version has no internet permission at all. It cannot send anything.

## The full version: optional online features
The full version has the internet permission. Each feature below runs only when you use it.

| Feature | Who is contacted | What is sent |
| --- | --- | --- |
| Web page to PDF | The website you type in | A normal page request. Cookies are cleared for every new address and when you leave. |
| Translate on the phone (first use of a language) | Google (ML Kit) | A request to download the language pack. The text you translate is not sent. |
| Translate with your own server | The LibreTranslate server you enter | The text being translated. |
| Compare summary | The chat service address you enter | Only the list of changed passages. The key is stored locked in the phone's secure storage. |
| Cloud folders | The WebDAV or Nextcloud server you enter | Your files, and the login you enter (the password is stored locked). |
| Google Drive backup | Google Drive | An optional backup ZIP into InkWave's private Drive app folder. |
| Extra reading packs | GitHub (this project's releases) | A download request for an OCR or language pack, checked by checksum. |
| Currency convert | frankfurter.dev (European Central Bank rates) | The currencies you pick. |
| Book and article lookup | Open Library or Crossref | The ISBN, title or DOI you tap. |
| Product lookup for a barcode | Open Food Facts | The barcode number. |
| Scan name spell check | LanguageTool | Only the short scan name, never the page. |

These services have their own privacy policies. InkWave does not add anything else to these requests.

## Permissions
Camera (scanning) and notifications (optional job messages). The full version also asks for internet.

## Your control
You can delete documents, backups and the problem log inside the app. Android backup is off. Uninstalling the app removes its data from the phone.

## Contact
Open an issue at https://github.com/jaikishanpareek2-prog/InkWave
