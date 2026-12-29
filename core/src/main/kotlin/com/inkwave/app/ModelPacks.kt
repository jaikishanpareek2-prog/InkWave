package com.inkwave.app

import java.io.File
import java.security.MessageDigest

/**
 * Optional downloads: more OCR languages and a higher quality English and Russian reader.
 * Every file has a pinned address (a fixed commit) and a pinned SHA-256, and is only used after both match.
 * Files go to the same folder OcrData uses, so a download is used at once and Delete returns to the bundled one.
 */
object ModelPacks {
    class Pack(val id: String, val lang: String, val en: String, val ru: String, val url: String, val sha: String, val size: Long, val quality: Boolean)

    private const val FAST = "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/87416418657359cb625c412a48b6e1d6d41c29bd/"
    private const val BEST = "https://raw.githubusercontent.com/tesseract-ocr/tessdata_best/e12c65a915945e4c28e237a9b52bc4a8f39a0cec/"
    const val BEST_MIN = 10_000_000L

    private fun f(code: String, en: String, ru: String, sha: String, size: Long) =
        Pack("lang_$code", code, en, ru, "$FAST$code.traineddata", sha, size, false)

    val ALL: List<Pack> = listOf(
        Pack("best_eng", "eng", "English, best quality", "Английский, лучшее качество", BEST + "eng.traineddata", "8280aed0782fe27257a68ea10fe7ef324ca0f8d85bd2fd145d1c2b560bcb66ba", 15400601, true),
        Pack("best_rus", "rus", "Russian, best quality", "Русский, лучшее качество", BEST + "rus.traineddata", "b617eb6830ffabaaa795dd87ea7fd251adfe9cf0efe05eb9a2e8128b7728d6b6", 15301764, true),
        f("deu", "German", "Немецкий", "19d219bbb6672c869d20a9636c6816a81eb9a71796cb93ebe0cb1530e2cdb22d", 1525436),
        f("fra", "French", "Французский", "ced037562e8c80c13122dece28dd477d399af80911a28791a66a63ac1e3445ca", 1130365),
        f("spa", "Spanish", "Испанский", "6f2e04d02774a18f01bed44b1111f2cd7f3ba7ac9dc4373cd3f898a40ea6b464", 2294433),
        f("ita", "Italian", "Итальянский", "b8f89e1e785118dac4d51ae042c029a64edb5c3ee42ef73027a6d412748d8827", 2701314),
        f("por", "Portuguese", "Португальский", "c4932b937207a9514b7514d518b931a99938c02a28a5a5a553f8599ed58b7deb", 1982756),
        f("nld", "Dutch", "Нидерландский", "ced0e5e046a84c908a6aa7accbef9a232c4a5d9a8276691b81c6ee64d02963f6", 6050296),
        f("pol", "Polish", "Польский", "c4476cdbc0e33d898d32345122b7be1cbf85ace15f920f06c7714756e1ef79b2", 4765518),
        f("ukr", "Ukrainian", "Украинский", "d59e53e2bded32f4445f124b4b00240fcac7e8044c003ab822ccb94f0b3db59b", 3825102),
        f("tur", "Turkish", "Турецкий", "7393381111e1152420fc4092cb44eef4237580d21b92bf30d7d221aad192c6b7", 4550554),
        f("ara", "Arabic", "Арабский", "e3206d3dc87fd50c24a0fb9f01838615911d25168f4e64415244b67d2bb3e729", 1432056),
        f("hin", "Hindi", "Хинди", "4c73ffc59d497c186b19d1e90f5d721d678ea6b2e277b719bee4e2af12271825", 1122751),
        f("chi_sim", "Chinese (simplified)", "Китайский (упрощённый)", "a5fcb6f0db1e1d6d8522f39db4e848f05984669172e584e8d76b6b3141e1f730", 2469156),
        f("jpn", "Japanese", "Японский", "1f5de9236d2e85f5fdf4b3c500f2d4926f8d9449f28f5394472d9e8d83b91b4d", 2471260),
        f("kor", "Korean", "Корейский", "6b85e11d9bbf07863b97b3523b1b112844c43e713df8b66418a081fd1060b3b2", 1677415)
    )

    fun dir(filesDir: File) = File(File(filesDir, "ocr"), "tessdata")
    fun fileOf(filesDir: File, lang: String) = File(dir(filesDir), "$lang.traineddata")

    fun installed(filesDir: File, p: Pack): Boolean {
        val f = fileOf(filesDir, p.lang)
        return if (p.quality) f.length() >= BEST_MIN else f.length() > 0
    }

    /** Extra languages the person has downloaded (not English or Russian), in list order. */
    fun extras(filesDir: File): List<Pack> = ALL.filter { !it.quality && installed(filesDir, it) }

    fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = s.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** True only when the downloaded file is exactly the pinned one. */
    fun verified(f: File, p: Pack): Boolean = f.length() == p.size && sha256(f).equals(p.sha, ignoreCase = true)

    /** Puts a verified file in place. Returns false and leaves everything as it was when it does not match. */
    fun install(tmp: File, filesDir: File, p: Pack): Boolean {
        if (!verified(tmp, p)) return false
        val dst = fileOf(filesDir, p.lang)
        dst.parentFile?.mkdirs()
        // The new file is put beside the old one first and then swapped in with one rename,
        // so a failure never leaves the person without the language they already had.
        val part = File(dst.parentFile, dst.name + ".part")
        return try {
            tmp.copyTo(part, true)
            try {
                java.nio.file.Files.move(part.toPath(), dst.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
            } catch (e: java.nio.file.AtomicMoveNotSupportedException) {
                java.nio.file.Files.move(part.toPath(), dst.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            }
            tmp.delete()
            true
        } catch (e: java.io.IOException) { part.delete(); false }
    }

    /** Removing a language deletes its file. Removing a quality pack deletes the file too, and InkWave copies the bundled one back when needed. */
    fun remove(filesDir: File, p: Pack): Boolean = fileOf(filesDir, p.lang).let { !it.exists() || it.delete() }

    fun totalBytes(filesDir: File): Long = ALL.filter { installed(filesDir, it) }.sumOf { fileOf(filesDir, it.lang).length() }
}
