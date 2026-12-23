# InkWave

**English** | [Русский](#русский)

InkWave is a private PDF toolkit and document scanner for Android, written in Kotlin with Jetpack Compose and its own Material 3 Expressive style. It works offline: your scans stay on your phone.

## What it does
- Scan pages with the camera, crop with draggable corners, choose a filter (including a smart filter), and get a warning when a page looks blurry
- Read text on a page offline (Tesseract) and save searchable PDFs
- Sign and mark up pages
- A library with folders, tags, favorites, sorting, multi select, sharing and printing
- Backup and restore with an optional password, dated backups in a folder you choose, and (full version only) an optional Google Drive backup
- App lock with biometrics, themes, English and Russian

## Android compatibility
Android 8.0 (API 26) and newer. Built for arm64-v8a (64 bit phones). targetSdk 33, compileSdk 37.1.

## Permissions
- Camera: scanning.
- Notifications (Android 13 and newer): optional job notifications, with per category switches in the app.
- Internet: only the full version has this permission. It is used only by optional features: Google Drive and WebDAV backup, translation, currency rates, book and food lookups, name checks, the AI compare summary, language pack downloads and the web page tool. Every one is listed in docs/PRIVACY.md. The free version has no internet permission and no Google parts at all. Scanning, OCR and PDF tools work offline.
InkWave has no analytics or tracking. `android:allowBackup` is off; InkWave has its own backup (below).

## Privacy
See [docs/PRIVACY.md](docs/PRIVACY.md) for every online feature and what it sends.

## Backup and restore
A backup is a ZIP file with a manifest and SHA-256 checks. It contains your scanned documents, the library list (folders, tags, favorites) and your saved signatures. You can lock it with a password (AES 256, key from the password with PBKDF2). On restore you choose what happens to documents you already have: keep yours, replace them, or keep both. It does not contain theme or app settings, notification settings, the App Lock PIN, or OCR language data. Restore checks the archive, stages it first, adds new documents and keeps existing ones. The optional Google Drive backup stores the same ZIP in InkWave's private Drive app folder.

## OCR
Offline Tesseract OCR with English and Russian language data bundled in the app.

## Build
Requirements: JDK 17 and the Android SDK (compileSdk 37.1). The Gradle wrapper (Gradle 9.6.0) is included. Android Gradle Plugin 9.5.0, Kotlin Compose plugin 2.2.21, Compose BOM 2026.11.01 (Material 3 1.5.0).

```
./gradlew :app:assembleFullDebug :app:assembleFreeDebug   # debug APKs, debug signing key
./gradlew :app:testFullDebugUnitTest                       # unit tests
./gradlew :app:lintFullDebug :app:lintFreeDebug            # Android lint

# Two versions: "full" (optional Google Drive backup) and "free" (no Google parts, no internet permission).
```

## CI and releases
- Every push to `main` runs `Build InkWave` (release APK, signature verified, published as a development build) and `Check InkWave` (unit tests, debug build, lint).
- Development builds are signed with the release key when the secrets `KS_B64`, `KS_PASS` and `KS_ALIAS` are set and valid; otherwise with the debug key. The release notes say which key signed the APK, with its certificate SHA-256.
- Official releases come only from a version tag such as `v1.2.0` on a commit that is on `main` (`Official release` workflow). They fail if the signing secrets are missing or invalid and never use the debug key.
- Version code is 1000 plus the CI run number, so it always increases. APKs signed with different keys cannot update each other: always install builds signed with the same key.

## Known limitations
- Not every screen has been tested on real devices by the automated checks; the checks compile, lint and run unit tests only.
- Printing page ranges and Drive backup are covered by code review and unit tests, not by device tests.
- Third party license texts for some bundled native libraries are still to be added (see `NOTICE.md`).

## Windows app and code signing

A Windows version of InkWave is developed on the `windows` branch. Code signing policy: see [CODE_SIGNING_POLICY.md](CODE_SIGNING_POLICY.md). Free code signing provided by [SignPath.io](https://signpath.io), certificate by [SignPath Foundation](https://signpath.org).

## License
InkWave is free software under the **GNU General Public License, version 3** (see `LICENSE`). Credits and licenses of the libraries and fonts it uses are in `NOTICE.md`, together with an additional permission for Google Play services and ML Kit.

Copyright (C) 2026 Jaikishan Pareek

---

## Русский

InkWave это приватный набор инструментов для PDF и сканер документов для Android. Он написан на Kotlin с Jetpack Compose и собственным стилем Material 3 Expressive. Работает без интернета: ваши сканы остаются на телефоне.

### Что умеет
- Сканировать страницы камерой, обрезать по перетаскиваемым углам, выбирать фильтр (в том числе умный) и получать предупреждение, если страница размыта
- Распознавать текст на странице без интернета (Tesseract) и сохранять PDF с поиском
- Подписывать страницы и делать пометки
- Библиотека с папками, избранным, отправкой и печатью
- Резервная копия и восстановление, по желанию копия в Google Drive
- Блокировка приложения биометрией, темы, английский и русский языки

### Совместимость
Android 8.0 (API 26) и новее. arm64-v8a (64 битные телефоны). targetSdk 33, compileSdk 37.1.

### Разрешения
- Камера: сканирование.
- Уведомления (Android 13 и новее): по желанию, с переключателями по категориям в приложении.
- Интернет: только для необязательной копии в Google Диск. Сканирование, OCR и PDF работают без интернета.
В InkWave нет аналитики и слежки. `android:allowBackup` выключен, у приложения своя резервная копия.

### Резервная копия
ZIP-файл с манифестом и проверкой SHA-256. В нём ваши документы, список библиотеки (папки, избранное) и сохранённые подписи. В нём нет тем и настроек, настроек уведомлений, PIN блокировки и языковых данных OCR. Восстановление проверяет архив, сначала раскладывает его во временную папку, добавляет новые документы и сохраняет существующие. Копия в Google Диск хранит тот же ZIP в закрытой папке приложения.

### Сборка
Нужны JDK 17 и Android SDK. Gradle wrapper (Gradle 9.6.0) в репозитории. Команды: `./gradlew :app:assembleFullDebug :app:assembleFreeDebug`, `./gradlew :app:testFullDebugUnitTest`, `./gradlew :app:lintFullDebug :app:lintFreeDebug`. Официальные релизы только по тегу `v1.2.0` на коммите из `main`, подписываются только ключом релиза.

### Лицензия
InkWave это свободное программное обеспечение по лицензии **GNU General Public License, версия 3** (см. `LICENSE`). Благодарности и лицензии библиотек и шрифтов находятся в `NOTICE.md`, там же дополнительное разрешение для Google Play services и ML Kit.

Copyright (C) 2026 Jaikishan Pareek

## Backups: integrity and optional encryption

An InkWave backup without a password is a plain ZIP file. Each file in it has a SHA-256 fingerprint in the manifest. This is an integrity check, not encryption: it finds damaged or changed files before a restore, but anyone who has the ZIP can read the documents inside. A backup locked with a password is encrypted (AES 256 GCM, key from the password with PBKDF2) and cannot be read without it. Keep backups in a private place. Restore checks the whole archive first and imports nothing if a single file is wrong.
