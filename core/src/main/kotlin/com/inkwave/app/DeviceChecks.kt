package com.inkwave.app

/** The things to try on a real phone, one line each. Pure data so the app and the tests share it. */
object DeviceChecks {
    class Check(val id: String, val area: String, val en: String, val ru: String)

    val ALL: List<Check> = listOf(
        Check("cam_edges", "Scanner", "Point the camera at a page on a table. A green outline should follow its corners.", "Наведите камеру на страницу на столе. Зелёный контур должен следовать за углами."),
        Check("cam_auto", "Scanner", "Turn on Auto (the A button) and hold still. It should take the photo by itself.", "Включите Авто (кнопка A) и не двигайтесь. Снимок должен сделаться сам."),
        Check("cam_crop", "Scanner", "After a photo, tap Auto on the crop screen. The corners should land on the page.", "После снимка нажмите Авто на экране обрезки. Углы должны встать на страницу."),
        Check("names", "Scanner", "Scan a receipt. It should get a name with the shop and date, and a receipts tag.", "Отсканируйте чек. Он должен получить имя с магазином и датой и тег чеков."),
        Check("qr", "Tools", "Open Scan codes and scan a QR code. The result sheet should offer the right action.", "Откройте Сканер кодов и сканируйте QR. Окно результата должно предложить нужное действие."),
        Check("form", "Tools", "Open Fill form with a PDF form, type in a field and save.", "Откройте Заполнение формы с PDF формой, введите текст в поле и сохраните."),
        Check("details", "Tools", "Open PDF details, change the title, save, and open the new file.", "Откройте Свойства PDF, измените название, сохраните и откройте новый файл."),
        Check("receipt", "Tools", "Open Receipts and cards with a photo of a receipt. Check the total and date.", "Откройте Чеки и визитки с фото чека. Проверьте сумму и дату."),
        Check("card", "Tools", "Read a business card photo and tap Add contact.", "Прочитайте фото визитки и нажмите В контакты."),
        Check("fx", "Tools (full)", "On a receipt, type a currency in Convert and tap it. A rate should appear.", "В чеке укажите валюту в Пересчитать и нажмите. Должен появиться курс."),
        Check("batch", "Tools", "Open Batch queue, add 3 PDFs, compress them into a folder. The originals stay the same.", "Откройте Очередь файлов, добавьте 3 PDF и сожмите в папку. Оригиналы не меняются."),
        Check("recovery", "Tools", "Delete a scan, then restore it from Recovery center.", "Удалите скан и верните его из Центра восстановления."),
        Check("cloud", "Tools (full)", "Add a Nextcloud or WebDAV folder and save a PDF to it.", "Добавьте папку Nextcloud или WebDAV и сохраните в неё PDF."),
        Check("packs", "Tools (full)", "Open Extra reading, download German, then read a page in German.", "Откройте Дополнительное чтение, скачайте немецкий и прочитайте страницу на немецком."),
        Check("compress", "PDF", "Compress a PDF with a target size. The before and after sizes should show.", "Сожмите PDF с целевым размером. Должны показаться размеры до и после."),
        Check("bookmarks", "Viewer", "In the viewer add a bookmark, close the file, open it again and use the bookmark.", "В просмотре добавьте закладку, закройте файл, откройте снова и перейдите по закладке."),
        Check("night", "Viewer", "Open Reading look and choose Night. Text should be easy to read.", "Откройте Режим чтения и выберите Ночь. Текст должен хорошо читаться."),
        Check("widgets", "Home screen", "Add the Scan and Recent widgets. Tap them.", "Добавьте виджеты Скан и Недавние. Нажмите на них."),
        Check("tile", "Home screen", "Add the Scan codes tile to Quick Settings and tap it.", "Добавьте плитку Сканера кодов в быстрые настройки и нажмите."),
        Check("talkback", "Access", "Turn on TalkBack. Round buttons should be read aloud and switches say on or off.", "Включите TalkBack. Круглые кнопки должны озвучиваться, переключатели говорить вкл или выкл."),
        Check("textsize", "Access", "Set Largest text in Settings. Nothing important should be cut off.", "Выберите Самый крупный текст в настройках. Ничего важного не должно обрезаться.")
    )

    fun areas(): List<String> = ALL.map { it.area }.distinct()

    /** A short text the person can paste to Claude: only the lines that were not ticked. */
    fun notDone(done: Set<String>, ru: Boolean): String {
        val left = ALL.filter { it.id !in done }
        if (left.isEmpty()) return if (ru) "Всё проверено." else "Everything checked."
        return left.joinToString("\n") { "- " + it.area + ": " + (if (ru) it.ru else it.en) }
    }
}
