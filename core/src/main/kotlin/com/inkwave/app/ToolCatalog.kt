package com.inkwave.app

/**
 * The list of InkWave tools, shared by the Android app and the Windows app.
 * Ids are the same as in the Android app (Main.kt). [phase] says when the Windows app gets the tool.
 */
object ToolCatalog {
    enum class Phase(val label: String) { P0("In the first version"), P1("Next: PDF page tools"), P2("Then: convert, edit and sign"), P3("Later: scanner, photos and cloud") }

    enum class Group { PDF, CONVERT, EDIT, SAFE, SCAN, CLOUD }

    class T(val id: Int, val en: String, val ru: String, val descEn: String, val descRu: String, val phase: Phase, val group: Group)

    val all: List<T> = listOf(
        T(0, "Merge", "Объединить", "Join PDFs into one", "Склей PDF в один", Phase.P0, Group.PDF),
        T(1, "Split", "Разделить", "Keep the pages you choose", "Оставь нужные страницы", Phase.P1, Group.PDF),
        T(2, "Rotate", "Повернуть", "Turn pages", "Поверни страницы", Phase.P1, Group.PDF),
        T(3, "Reorder", "Порядок страниц", "Move and delete pages", "Двигай и удаляй", Phase.P1, Group.PDF),
        T(4, "Photos to PDF", "Фото в PDF", "Pictures into PDF pages", "Фото в страницы", Phase.P2, Group.CONVERT),
        T(5, "PDF to images", "PDF в картинки", "Pages to pictures", "Страницы в картинки", Phase.P2, Group.CONVERT),
        T(6, "Compress", "Сжать", "Make the file smaller", "Уменьши размер файла", Phase.P1, Group.PDF),
        T(7, "Watermark", "Водяной знак", "Stamp text or a picture", "Поставь свой знак", Phase.P1, Group.PDF),
        T(8, "Page numbers", "Номера страниц", "Number the pages", "Пронумеруй страницы", Phase.P1, Group.PDF),
        T(9, "Protect", "Защитить", "Lock with a password", "Закрой паролем", Phase.P1, Group.SAFE),
        T(10, "Unlock", "Разблокировать", "Remove the password", "Сними пароль", Phase.P1, Group.SAFE),
        T(11, "Sign", "Подпись", "Add a signature", "Добавь подпись", Phase.P2, Group.EDIT),
        T(12, "Markup", "Пометки", "Draw and write", "Рисуй и пиши", Phase.P2, Group.EDIT),
        T(13, "Print PDF", "Печать PDF", "Print a PDF", "Распечатать PDF документ", Phase.P2, Group.CONVERT),
        T(14, "Word & Excel", "Word и Excel", "Open Office files, save as PDF", "Открой файлы, сохрани в PDF", Phase.P3, Group.CONVERT),
        T(15, "Delete pages", "Удалить страницы", "Remove pages you choose", "Удали страницы, которые выберешь сам", Phase.P1, Group.PDF),
        T(16, "Edit PDF", "Править PDF", "Change text, add text and photos", "Меняй текст, добавляй текст и фото", Phase.P2, Group.EDIT),
        T(17, "Crop pages", "Обрезать", "Trim page edges", "Обрежь края страниц", Phase.P1, Group.PDF),
        T(18, "Multi page layout", "Несколько страниц на листе", "Many pages on one sheet", "Много страниц на одном листе", Phase.P1, Group.PDF),
        T(19, "Smart Erase", "Умный ластик", "Remove things from a photo", "Убери лишнее с фото", Phase.P3, Group.SCAN),
        T(20, "ID photo", "Фото на документы", "Passport size, even background", "Размер паспорта, ровный фон", Phase.P3, Group.SCAN),
        T(21, "Scan codes", "Сканер кодов", "QR codes and barcodes", "QR коды и штрихкоды", Phase.P3, Group.SCAN),
        T(22, "Fill form", "Заполнить форму", "Fill a PDF form", "Заполни форму в PDF", Phase.P2, Group.EDIT),
        T(23, "PDF details", "Сведения о PDF", "Title, author, hidden data", "Название, автор, скрытые данные", Phase.P1, Group.SAFE),
        T(24, "Nextcloud and WebDAV", "Nextcloud и WebDAV", "Open and save PDFs in your cloud", "Открывай и сохраняй PDF в своём облаке", Phase.P3, Group.CLOUD),
        T(25, "Receipts and cards", "Чеки и карточки", "Photo into fields", "Фото в поля", Phase.P3, Group.SCAN),
        T(26, "Batch queue", "Пакетная очередь", "One action for many PDFs", "Одно действие для многих PDF", Phase.P2, Group.PDF),
        T(27, "Recovery center", "Центр восстановления", "Bring back drafts and the trash", "Вернуть черновики и корзину", Phase.P3, Group.CLOUD),
        T(28, "Scan languages", "Языки сканера", "More languages, better reading", "Больше языков и лучшее качество чтения", Phase.P3, Group.SCAN),
        T(29, "Safe redaction", "Безопасное затирание", "Black out private data for good", "Закрась личные данные навсегда", Phase.P2, Group.SAFE),
        T(30, "Translate document", "Перевод документа", "Translate a PDF, scan or photo", "PDF, скан или фото на другой язык", Phase.P3, Group.SCAN),
        T(31, "Compare PDFs", "Сравнить PDF", "See what changed between versions", "Что изменилось между двумя версиями", Phase.P2, Group.PDF),
        T(32, "Header and footer", "Колонтитулы", "Text above and below pages", "Текст сверху и снизу страниц", Phase.P1, Group.PDF),
        T(33, "Bookmarks", "Закладки", "Make a clickable contents list", "Сделай оглавление с переходами", Phase.P1, Group.PDF),
        T(34, "Read aloud", "Читать вслух", "Listen to a PDF, scan or text", "Слушай PDF, скан или текст", Phase.P3, Group.SCAN),
        T(35, "Extract text and pictures", "Текст и картинки", "Save the words and pictures of a PDF", "Сохрани слова и картинки из PDF", Phase.P1, Group.CONVERT),
        T(36, "Flatten and fix", "Склеить и починить", "Fix forms, repair a broken PDF", "Зафиксируй формы, почини сломанный PDF", Phase.P1, Group.SAFE),
        T(37, "Web page to PDF", "Веб страница в PDF", "Save a web page or .html as PDF", "Сохрани веб страницу или .html как PDF", Phase.P2, Group.CONVERT),
        T(38, "Page size", "Размер страницы", "All pages in A4, Letter or your size", "Все страницы в A4, Letter или свой размер", Phase.P1, Group.PDF),
        T(39, "Clean up pages", "Очистка страниц", "Find blank and repeated pages", "Найди пустые и повторные страницы и убери их", Phase.P1, Group.PDF),
        T(40, "Attachments", "Вложения", "See, save and add files inside a PDF", "Смотри, сохраняй и добавляй файлы внутри PDF", Phase.P1, Group.SAFE),
        T(41, "PDF to Word", "PDF в Word", "Make an editable Word file", "Сделай редактируемый файл Word", Phase.P2, Group.CONVERT),
        T(42, "Smart Split", "Умное разделение", "Cut by pages, size, bookmarks or blanks", "Режь по страницам, размеру, закладкам или пустым", Phase.P0, Group.PDF),
        T(43, "PDF to Excel", "PDF в Excel", "Turn tables into a spreadsheet", "Таблицы из PDF в Excel", Phase.P2, Group.CONVERT),
        T(44, "Enhance scan", "Улучшить скан", "Clean and straighten scanned pages", "Очисти и выровняй сканы", Phase.P3, Group.SCAN),
        T(45, "PDF to PowerPoint", "PDF в PowerPoint", "Turn pages into editable slides", "Страницы PDF в слайды", Phase.P2, Group.CONVERT),
    )

    fun byId(id: Int): T? = all.firstOrNull { it.id == id }

    fun inPhase(p: Phase): List<T> = all.filter { it.phase == p }
}
