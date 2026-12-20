package com.inkwave.desktop

import java.io.File

/** Runs the same steps on many files. */
object BatchOps {
    class Steps(
        val fix: Boolean = false,
        val compress: Int = -1,            // -1 off, 0 light, 1 medium, 2 strong
        val numbers: Boolean = false,
        val watermark: String = "",
        val password: String = "",
    ) {
        fun any() = fix || compress >= 0 || numbers || watermark.isNotBlank() || password.isNotEmpty()
    }

    /** A free name in [dir]: name-done.pdf, then name-done-2.pdf and so on. */
    fun freeName(dir: File, base: String): File {
        var f = File(dir, "$base-done.pdf")
        var n = 2
        while (f.exists()) f = File(dir, "$base-done-${n++}.pdf")
        return f
    }

    /** Processes one file through the steps in a fixed order. Returns the saved file. */
    fun one(src: File, dir: File, s: Steps): File {
        require(s.any()) { "No steps" }
        val temps = ArrayList<File>()
        fun next(): File = File.createTempFile("ink_b", ".pdf").also { temps.add(it) }
        try {
            var cur = src
            if (s.fix) { val o = next(); CheckOps.flattenAndFix(cur, o, true); cur = o }
            if (s.compress >= 0) { val o = next(); SizeOps.compress(cur, o, listOf(SizeOps.LIGHT, SizeOps.MEDIUM, SizeOps.STRONG)[s.compress.coerceIn(0, 2)]); cur = o }
            if (s.numbers) { val o = next(); StampOps.pageNumbers(cur, o, 4, "{n} / {total}", 1); cur = o }
            if (s.watermark.isNotBlank()) { val o = next(); StampOps.watermark(cur, o, s.watermark.trim(), 64f, 45f, 0.25f); cur = o }
            if (s.password.isNotEmpty()) { val o = next(); SafeOps.protect(cur, o, s.password); cur = o }
            val out = freeName(dir, src.nameWithoutExtension)
            cur.copyTo(out)
            return out
        } finally { temps.forEach { it.delete() } }
    }

    /** Every file is tried; one that fails does not stop the others. onEach gets the file and null for success or a short reason. */
    fun run(files: List<File>, dir: File, s: Steps, onEach: (File, String?) -> Unit) {
        for (f in files) {
            val err = try { one(f, dir, s); null } catch (e: org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException) { "password" } catch (e: Exception) { e.message ?: "error" }
            onEach(f, err)
        }
    }
}
