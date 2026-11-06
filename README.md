# InkWave

**English** | [Русский](#русский)

InkWave is a private PDF toolkit and document scanner for Android, written in Kotlin with Jetpack Compose and its own Material 3 Expressive style. It works offline: your scans stay on your phone.

## What it does
- Scan pages with the camera, crop with draggable corners, choose a filter (including a smart filter), and get a warning when a page looks blurry
- Read text on a page offline (Tesseract) and save searchable PDFs
- Sign and mark up pages
- A library with folders, favorites, sharing and printing
- Backup and restore, and an optional Google Drive backup
- App lock with biometrics, themes, English and Russian

## Build
The app is built with Gradle (Android Gradle Plugin 8.5.2, Kotlin 2.0.21, compileSdk 34, minSdk 26) by GitHub Actions: see `.github/workflows/build.yml`. Release signing uses the repository secrets `KS_B64`, `KS_PASS` and `KS_ALIAS`. Without them the workflow builds with the debug signing key. Third party binaries that the build expects are listed in `NOTICE.md`.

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

### Сборка
Приложение собирается через Gradle (Android Gradle Plugin 8.5.2, Kotlin 2.0.21, compileSdk 34, minSdk 26) в GitHub Actions: см. `.github/workflows/build.yml`. Для подписи релиза используются секреты репозитория `KS_B64`, `KS_PASS` и `KS_ALIAS`. Без них сборка подписывается отладочным ключом. Сторонние файлы, которые нужны сборке, перечислены в `NOTICE.md`.

### Лицензия
InkWave это свободное программное обеспечение по лицензии **GNU General Public License, версия 3** (см. `LICENSE`). Благодарности и лицензии библиотек и шрифтов находятся в `NOTICE.md`, там же дополнительное разрешение для Google Play services и ML Kit.

Copyright (C) 2026 Jaikishan Pareek
