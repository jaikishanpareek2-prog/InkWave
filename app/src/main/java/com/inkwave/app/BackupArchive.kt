package com.inkwave.app

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Portable ZIP backup engine. Restore validates the whole archive before merging. */
object BackupArchive {
    /** What to do with a document that is already in the app. */
    enum class RestoreMode { KEEP_MINE, REPLACE, KEEP_BOTH }

    data class RestoreResult(
        val importedDocuments: Int,
        val skippedDocuments: Int,
        val importedSignatures: Int,
        val replacedDocuments: Int = 0,
        val copiedDocuments: Int = 0
    )

    private const val MANIFEST = "INKWAVE_BACKUP_V1.txt"
    private const val MAX_ENTRIES = 20000
    private const val MAX_BYTES = 4294967296L

    // Manual, Drive and automatic backups can overlap, so only one export or restore runs at a time.
    private val lock = Any()

    /** With a [password] the file is locked with AES 256 and cannot be opened without it. */
    fun export(context: Context, destination: Uri, password: String? = null) = synchronized(lock) { exportLocked(context, destination, password) }

    fun restore(context: Context, source: Uri, mode: RestoreMode = RestoreMode.KEEP_MINE, password: String? = null): RestoreResult =
        synchronized(lock) { restoreLocked(context, source, mode, password) }

    private fun exportLocked(context: Context, destination: Uri, password: String?) {
        val files = mutableListOf<Pair<File, String>>()
        val root = context.filesDir
        File(root, "scans").takeIf { it.isDirectory }?.walkTopDown()?.filter { it.isFile }?.forEach {
            files.add(it to "documents/" + it.relativeTo(File(root, "scans")).invariantSeparatorsPath)
        }
        File(root, "library.txt").takeIf { it.isFile }?.let { files.add(it to "library/library.txt") }
        File(root, "signatures").takeIf { it.isDirectory }?.walkTopDown()?.filter { it.isFile }?.forEach {
            files.add(it to "signatures/" + it.relativeTo(File(root, "signatures")).invariantSeparatorsPath)
        }
        require(files.size <= MAX_ENTRIES) { "Too many files to back up." }
        require(files.sumOf { it.first.length() } <= MAX_BYTES) { "Backup is too large." }
        val seenPaths = HashSet<String>()
        files.forEach { (_, path) ->
            require(allowed(path) && seenPaths.add(path)) { "Invalid or duplicate backup path." }
        }
        val zipTemp = File.createTempFile("inkwave-backup", ".zip", context.cacheDir)
        var lockedTemp: File? = null
        try {
            val temp = zipTemp
            // A scan or library write can land while files are being copied. Each file is checked against the
            // manifest as it goes into the archive; if one changed, the archive is built again.
            var consistent = false
            for (attempt in 0 until 4) {
                val manifest = buildString {
                    append("INKWAVE_BACKUP\t1\n")
                    files.forEach { (file, path) -> append(path).append('\t').append(file.length()).append('\t').append(hash(file)).append('\n') }
                }
                val want = HashMap<String, Pair<Long, String>>()
                manifest.lineSequence().drop(1).forEach { l ->
                    val p = l.split('\t')
                    if (p.size == 3) want[p[0]] = p[1].toLong() to p[2]
                }
                var same = true
                ZipOutputStream(FileOutputStream(temp).buffered()).use { zip ->
                    zip.putNextEntry(ZipEntry(MANIFEST))
                    zip.write(manifest.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                    files.forEach { (file, path) ->
                        require(safe(path)) { "Unsafe file path." }
                        zip.putNextEntry(ZipEntry(path))
                        val md = MessageDigest.getInstance("SHA-256")
                        var size = 0L
                        try {
                            FileInputStream(file).use { input ->
                                val buf = ByteArray(32768)
                                while (true) {
                                    val n = input.read(buf)
                                    if (n < 0) break
                                    zip.write(buf, 0, n); md.update(buf, 0, n); size += n
                                }
                            }
                        } catch (e: java.io.FileNotFoundException) { same = false }
                        zip.closeEntry()
                        val w = want[path]
                        if (w == null || w.first != size || w.second != hex(md.digest())) same = false
                    }
                }
                if (same) { consistent = true; break }
                Thread.sleep(400)
            }
            check(consistent) { "Your scans changed while the backup was running. Please try again." }
            val send = if (!password.isNullOrEmpty()) {
                val enc = File.createTempFile("inkwave-backup", ".enc", context.cacheDir)
                lockedTemp = enc
                FileInputStream(temp).use { i -> FileOutputStream(enc).use { o -> BackupCrypto.encrypt(i.buffered(), o.buffered(), password) } }
                enc
            } else temp
            val output = if (destination.scheme == "file") {
                val target = File(destination.path ?: error("Invalid file destination."))
                target.parentFile?.mkdirs()
                // Write next to the target, then rename, so an interrupted write never leaves a half file under the real name.
                val part = File(target.path + ".part")
                try {
                    FileOutputStream(part).use { out -> FileInputStream(send).use { it.copyTo(out) } }
                    check(part.renameTo(target)) { "Cannot write to the selected destination." }
                } finally { part.delete() }
                return
            } else context.contentResolver.openOutputStream(destination, "wt")
            output?.use { out -> FileInputStream(send).use { it.copyTo(out) } }
                ?: error("Cannot write to the selected destination.")
        } finally { zipTemp.delete(); lockedTemp?.delete() }
    }

    private fun restoreLocked(context: Context, source: Uri, mode: RestoreMode, password: String?): RestoreResult =
        restoreFiles({ openBackupInput(context, source) }, context.filesDir, context.cacheDir, mode, password)

    /**
     * The restore itself, free of Android parts so it can be tested on a computer.
     * Older local ZIPs used scans/... plus library.txt without a manifest. They stay restorable
     * while all newly created local and Drive backups use V1.
     */
    internal fun restoreFiles(
        open: () -> java.io.InputStream,
        filesDir: File,
        cacheDir: File,
        mode: RestoreMode = RestoreMode.KEEP_MINE,
        password: String? = null
    ): RestoreResult {
        val locked = open().use { BackupCrypto.startsEncrypted(it) }
        if (!locked) return restorePlain(open, filesDir, cacheDir, mode)
        val dec = File(cacheDir, "inkwave-restore-open.zip")
        dec.delete()
        try {
            open().use { i -> FileOutputStream(dec).use { o -> BackupCrypto.decrypt(i.buffered(), o.buffered(), password ?: "") } }
            return restorePlain({ FileInputStream(dec) }, filesDir, cacheDir, mode)
        } finally { dec.delete() }
    }

    private fun restorePlain(open: () -> java.io.InputStream, filesDir: File, cacheDir: File, mode: RestoreMode): RestoreResult {
        val firstEntry = open().use { raw -> ZipInputStream(raw).use { zip -> zip.nextEntry?.name } }
        require(firstEntry != null) { "The selected backup is empty." }
        if (firstEntry != MANIFEST) return restoreLegacy(open, filesDir, cacheDir, mode)
        val stage = File(cacheDir, "inkwave-restore-stage")
        stage.deleteRecursively()
        check(stage.mkdirs()) { "Cannot prepare restore." }
        try {
            val listed = linkedMapOf<String, Pair<Long, String>>()
            var seenManifest = false
            var total = 0L
            var count = 0
            ZipInputStream(open()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    count++
                    require(count <= MAX_ENTRIES + 1 && !entry.isDirectory && safe(entry.name)) { "Invalid backup entry." }
                    if (!seenManifest) {
                        require(entry.name == MANIFEST) { "Not an InkWave backup." }
                        val bytes = readBounded(zip, 2_000_000L)
                        val lines = bytes.toString(Charsets.UTF_8).lines()
                        require(lines.firstOrNull() == "INKWAVE_BACKUP\t1") { "Unsupported backup version." }
                        lines.drop(1).filter { it.isNotBlank() }.forEach { line ->
                            val p = line.split('\t')
                            require(p.size == 3 && allowed(p[0])) { "Invalid manifest." }
                            val size = p[1].toLongOrNull() ?: error("Invalid file size.")
                            require(size >= 0 && p[2].matches(Regex("[0-9a-f]{64}")) && !listed.containsKey(p[0])) { "Invalid manifest entry." }
                            listed[p[0]] = size to p[2]
                        }
                        seenManifest = true
                    } else {
                        val record = listed.remove(entry.name) ?: error("Unexpected or duplicate file.")
                        val out = child(stage, entry.name)
                        out.parentFile?.mkdirs()
                        val digest = MessageDigest.getInstance("SHA-256")
                        var size = 0L
                        FileOutputStream(out).use { sink ->
                            val buffer = ByteArray(32768)
                            while (true) {
                                val n = zip.read(buffer)
                                if (n < 0) break
                                size += n; total += n
                                require(size <= 1073741824L && total <= MAX_BYTES) { "Backup is too large." }
                                digest.update(buffer, 0, n); sink.write(buffer, 0, n)
                            }
                        }
                        require(size == record.first && hex(digest.digest()) == record.second) { "Backup integrity check failed." }
                    }
                    zip.closeEntry()
                }
            }
            require(seenManifest && listed.isEmpty()) { "Backup is incomplete." }

            val scans = File(filesDir, "scans")
            val docs = File(stage, "documents")
            val placed = placeDocs(docs, scans, filesDir, mode)
            val sigSrc = File(stage, "signatures")
            val sigDst = File(filesDir, "signatures")
            var sigs = 0
            if (sigSrc.isDirectory) {
                sigSrc.walkTopDown().filter { it.isFile }.forEach { file ->
                    val dest = child(sigDst, file.relativeTo(sigSrc).invariantSeparatorsPath)
                    if (!dest.exists()) {
                        dest.parentFile?.mkdirs()
                        val part = File(dest.path + ".part")
                        try {
                            file.copyTo(part, overwrite = true)
                            check(part.renameTo(dest)) { "Cannot restore a signature." }
                        } finally { part.delete() }
                        sigs++
                    }
                }
            }
            val library = File(stage, "library/library.txt")
            if (library.isFile) mergeLibrary(library, File(filesDir, "library.txt"), placed.idMap)
            return RestoreResult(placed.imported, placed.skipped, sigs, placed.replaced, placed.copied)
        } finally { stage.deleteRecursively() }
    }

    private fun openBackupInput(context: Context, source: Uri): java.io.InputStream =
        if (source.scheme == "file") {
            FileInputStream(File(source.path ?: error("Invalid backup file.")))
        } else context.contentResolver.openInputStream(source) ?: error("Cannot read backup.")

    /** Safely imports the previous local ZIP format for backwards compatibility. */
    private fun restoreLegacy(open: () -> java.io.InputStream, filesDir: File, cacheDir: File, mode: RestoreMode): RestoreResult {
        val stage = File(cacheDir, "inkwave-restore-legacy")
        stage.deleteRecursively()
        check(stage.mkdirs()) { "Cannot prepare restore." }
        try {
            var count = 0
            var total = 0L
            var sawScanFile = false
            ZipInputStream(open()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    count++
                    require(count <= MAX_ENTRIES) { "Backup contains too many entries." }
                    val rawName = entry.name
                    require(!rawName.contains('\\') && !rawName.startsWith("/")) { "Invalid backup path." }
                    val name = if (entry.isDirectory) rawName.trimEnd('/') else rawName
                    require(name == "scans" || name == "library.txt" ||
                        (name.startsWith("scans/") && name.split('/').all { it.isNotBlank() && it != "." && it != ".." })) {
                        "This is not a supported InkWave backup."
                    }
                    require(name.split('/').none { it == ".." || it == "." }) { "Invalid backup path." }
                    val out = File(stage, name).canonicalFile
                    require(out.path.startsWith(stage.canonicalPath + File.separator) || out == stage.canonicalFile) {
                        "Invalid backup path."
                    }
                    if (entry.isDirectory) {
                        out.mkdirs()
                    } else {
                        out.parentFile?.mkdirs()
                        FileOutputStream(out).use { sink ->
                            val buffer = ByteArray(32768)
                            while (true) {
                                val n = zip.read(buffer)
                                if (n < 0) break
                                total += n
                                require(total <= MAX_BYTES) { "Backup is too large." }
                                sink.write(buffer, 0, n)
                            }
                        }
                        if (name.startsWith("scans/")) sawScanFile = true
                    }
                    zip.closeEntry()
                }
            }
            val incomingScans = File(stage, "scans")
            require(sawScanFile && incomingScans.isDirectory) { "Not a valid InkWave backup." }
            val destination = File(filesDir, "scans")
            destination.mkdirs()
            val placed = placeDocs(incomingScans, destination, filesDir, mode)
            val incomingLibrary = File(stage, "library.txt")
            if (incomingLibrary.isFile) mergeLibrary(incomingLibrary, File(filesDir, "library.txt"), placed.idMap)
            return RestoreResult(placed.imported, placed.skipped, 0, placed.replaced, placed.copied)
        } finally {
            stage.deleteRecursively()
        }
    }

    private fun readBounded(input: java.io.InputStream, max: Long): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            require(total <= max) { "Backup manifest is too large." }
            output.write(buffer, 0, n)
        }
        return output.toByteArray()
    }

    internal fun allowed(path: String): Boolean {
        if (!safe(path)) return false
        if (path == "library/library.txt") return true
        if (path.startsWith("signatures/")) return path.removePrefix("signatures/").isNotBlank()
        if (path.startsWith("documents/")) {
            val parts = path.split('/')
            return parts.size >= 3 && parts[1].isNotBlank()
        }
        return false
    }

    internal fun safe(path: String): Boolean = path.isNotBlank() && !path.startsWith("/") &&
        !path.contains('\\') && path.split('/').all { it.isNotBlank() && it != "." && it != ".." }

    private fun child(root: File, path: String): File {
        require(safe(path))
        val base = root.canonicalFile
        val out = File(root, path).canonicalFile
        require(out.path.startsWith(base.path + File.separator))
        return out
    }

    private fun hash(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val b = ByteArray(32768)
            while (true) { val n = input.read(b); if (n < 0) break; md.update(b, 0, n) }
        }
        return hex(md.digest())
    }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    /**
     * Copies a document folder into a private staging folder first and moves it into place in one step.
     * If the phone runs out of space or the app is killed half way, no half copied document is left behind
     * (a half copy would otherwise be skipped as "already exists" on the next restore).
     */
    private fun importFolder(filesDir: File, src: File, target: File) {
        val staging = File(filesDir, ".restore-tmp")
        val tmp = File(staging, src.name)
        tmp.deleteRecursively()
        try {
            copyTree(src, tmp)
            target.parentFile?.mkdirs()
            check(tmp.renameTo(target)) { "Cannot finish restoring a document." }
        } finally {
            tmp.deleteRecursively()
            if (staging.isDirectory && staging.list().isNullOrEmpty()) staging.delete()
        }
    }

    private fun copyTree(src: File, dst: File) {
        check(!dst.exists()) { "Restore conflict." }
        if (src.isDirectory) {
            check(dst.mkdirs()) { "Cannot create restored folder." }
            src.listFiles()?.forEach { copyTree(it, File(dst, it.name)) }
        } else { dst.parentFile?.mkdirs(); src.copyTo(dst, overwrite = false) }
    }

    private class Placed(val imported: Int, val skipped: Int, val replaced: Int, val copied: Int, val idMap: Map<String, String>)

    private fun sameScan(a: File, b: File): Boolean {
        val x = File(a, "scan.pdf")
        val y = File(b, "scan.pdf")
        return x.isFile && y.isFile && x.length() == y.length() && hash(x) == hash(y)
    }

    /** Puts the documents of a backup into the scans folder, following [mode] for the ones that already exist. */
    private fun placeDocs(srcRoot: File, scans: File, filesDir: File, mode: RestoreMode): Placed {
        var imported = 0
        var skipped = 0
        var replaced = 0
        var copied = 0
        val idMap = LinkedHashMap<String, String>()
        scans.mkdirs()
        srcRoot.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name }?.forEach { doc ->
            val target = File(scans, doc.name)
            if (!target.exists()) {
                importFolder(filesDir, doc, target); imported++
            } else if (mode == RestoreMode.KEEP_MINE || sameScan(doc, target)) {
                skipped++
            } else if (mode == RestoreMode.REPLACE) {
                replaceFolder(filesDir, doc, target); replaced++
            } else {
                val id = freeId(scans, doc.name)
                importFolder(filesDir, doc, File(scans, id))
                idMap[doc.name] = id
                copied++
            }
        }
        return Placed(imported, skipped, replaced, copied, idMap)
    }

    internal fun freeId(scans: File, base: String): String {
        var n = 1
        while (true) {
            val id = base + (if (n == 1) "-copy" else "-copy$n")
            if (!File(scans, id).exists()) return id
            n++
        }
    }

    /**
     * A restore that was cut off between its two renames leaves the original document only in the staging folder.
     * Called when the app starts: puts such a document back, and clears leftovers.
     */
    fun recoverInterrupted(filesDir: File) {
        try {
            val staging = File(filesDir, ".restore-tmp")
            if (!staging.isDirectory) return
            val scans = File(filesDir, "scans")
            staging.listFiles()?.forEach { f ->
                if (f.name.endsWith(".old")) {
                    val target = File(scans, f.name.removeSuffix(".old"))
                    if (!target.exists()) { scans.mkdirs(); if (f.renameTo(target)) return@forEach }
                    f.deleteRecursively()
                } else f.deleteRecursively()
            }
            if (staging.list().isNullOrEmpty()) staging.delete()
        } catch (e: Throwable) { Diag.handle(e) }
    }

    /** Swaps an existing document for the one in the backup. The old one is only removed after the new one is in place. */
    private fun replaceFolder(filesDir: File, src: File, target: File) {
        val staging = File(filesDir, ".restore-tmp")
        val tmp = File(staging, src.name)
        val old = File(staging, src.name + ".old")
        tmp.deleteRecursively(); old.deleteRecursively()
        try {
            copyTree(src, tmp)
            check(target.renameTo(old)) { "Cannot replace a document." }
            if (!tmp.renameTo(target)) {
                check(old.renameTo(target)) { "Cannot replace a document, and the original could not be put back. A copy is in the restore folder." }
                error("Cannot finish replacing a document.")
            }
        } finally {
            tmp.deleteRecursively()
            if (target.exists()) old.deleteRecursively()
            if (staging.isDirectory && staging.list().isNullOrEmpty()) staging.delete()
        }
    }

    private fun remap(line: String, idMap: Map<String, String>): String {
        if (idMap.isEmpty()) return line
        val p = line.split('\t')
        if (p.size >= 2 && (p[0] == "V" || p[0] == "S" || p[0] == "T")) {
            val n = idMap[p[1]] ?: return line
            return (listOf(p[0], n) + p.drop(2)).joinToString("\t")
        }
        return line
    }

    private fun mergeLibrary(src: File, dst: File, idMap: Map<String, String> = emptyMap()) {
        val lines = linkedMapOf<String, String>()
        if (dst.isFile) dst.readLines().filter { it.isNotBlank() }.forEach { lines[key(it)] = it }
        src.readLines().filter { it.isNotBlank() }.map { remap(it, idMap) }.forEach { lines.putIfAbsent(key(it), it) }
        val tmp = File(dst.parentFile, "library.restore.tmp")
        tmp.writeText(lines.values.joinToString("\n", postfix = if (lines.isEmpty()) "" else "\n"))
        try {
            java.nio.file.Files.move(tmp.toPath(), dst.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE)
        } catch (e: Exception) {
            tmp.delete()
            throw IllegalStateException("Cannot safely finish library restore.", e)
        }
    }

    private fun key(line: String): String {
        val p = line.split('\t')
        return when (p.firstOrNull()) { "V", "S" -> p.take(2).joinToString("\t"); "T" -> p.take(3).joinToString("\t"); else -> line }
    }
}
