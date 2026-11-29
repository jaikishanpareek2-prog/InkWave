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
    data class RestoreResult(val importedDocuments: Int, val skippedDocuments: Int, val importedSignatures: Int)

    private const val MANIFEST = "INKWAVE_BACKUP_V1.txt"
    private const val MAX_ENTRIES = 20000
    private const val MAX_BYTES = 4294967296L

    // Manual, Drive and automatic backups can overlap, so only one export or restore runs at a time.
    private val lock = Any()

    fun export(context: Context, destination: Uri) = synchronized(lock) { exportLocked(context, destination) }

    fun restore(context: Context, source: Uri): RestoreResult = synchronized(lock) { restoreLocked(context, source) }

    private fun exportLocked(context: Context, destination: Uri) {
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
        val temp = File.createTempFile("inkwave-backup", ".zip", context.cacheDir)
        try {
            val manifest = buildString {
                append("INKWAVE_BACKUP\t1\n")
                files.forEach { (file, path) -> append(path).append('\t').append(file.length()).append('\t').append(hash(file)).append('\n') }
            }
            ZipOutputStream(FileOutputStream(temp).buffered()).use { zip ->
                zip.putNextEntry(ZipEntry(MANIFEST))
                zip.write(manifest.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                files.forEach { (file, path) ->
                    require(safe(path)) { "Unsafe file path." }
                    zip.putNextEntry(ZipEntry(path))
                    FileInputStream(file).use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
            val output = if (destination.scheme == "file") {
                val target = File(destination.path ?: error("Invalid file destination."))
                target.parentFile?.mkdirs()
                // Write next to the target, then rename, so an interrupted write never leaves a half file under the real name.
                val part = File(target.path + ".part")
                try {
                    FileOutputStream(part).use { out -> FileInputStream(temp).use { it.copyTo(out) } }
                    check(part.renameTo(target)) { "Cannot write to the selected destination." }
                } finally { part.delete() }
                return
            } else context.contentResolver.openOutputStream(destination, "wt")
            output?.use { out -> FileInputStream(temp).use { it.copyTo(out) } }
                ?: error("Cannot write to the selected destination.")
        } finally { temp.delete() }
    }

    private fun restoreLocked(context: Context, source: Uri): RestoreResult =
        restoreFiles({ openBackupInput(context, source) }, context.filesDir, context.cacheDir)

    /**
     * The restore itself, free of Android parts so it can be tested on a computer.
     * Older local ZIPs used scans/... plus library.txt without a manifest. They stay restorable
     * while all newly created local and Drive backups use V1.
     */
    internal fun restoreFiles(open: () -> java.io.InputStream, filesDir: File, cacheDir: File): RestoreResult {
        val firstEntry = open().use { raw -> ZipInputStream(raw).use { zip -> zip.nextEntry?.name } }
        require(firstEntry != null) { "The selected backup is empty." }
        if (firstEntry != MANIFEST) return restoreLegacy(open, filesDir, cacheDir)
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
            var imported = 0
            var skipped = 0
            docs.listFiles()?.filter { it.isDirectory }?.forEach { doc ->
                val target = File(scans, doc.name)
                if (target.exists()) skipped++ else { importFolder(filesDir, doc, target); imported++ }
            }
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
            if (library.isFile) mergeLibrary(library, File(filesDir, "library.txt"))
            return RestoreResult(imported, skipped, sigs)
        } finally { stage.deleteRecursively() }
    }

    private fun openBackupInput(context: Context, source: Uri): java.io.InputStream =
        if (source.scheme == "file") {
            FileInputStream(File(source.path ?: error("Invalid backup file.")))
        } else context.contentResolver.openInputStream(source) ?: error("Cannot read backup.")

    /** Safely imports the previous local ZIP format for backwards compatibility. */
    private fun restoreLegacy(open: () -> java.io.InputStream, filesDir: File, cacheDir: File): RestoreResult {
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
            var imported = 0
            var skipped = 0
            incomingScans.listFiles()?.filter { it.isDirectory }?.forEach { doc ->
                val target = File(destination, doc.name)
                if (target.exists()) skipped++ else { importFolder(filesDir, doc, target); imported++ }
            }
            val incomingLibrary = File(stage, "library.txt")
            if (incomingLibrary.isFile) mergeLibrary(incomingLibrary, File(filesDir, "library.txt"))
            return RestoreResult(imported, skipped, 0)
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

    private fun mergeLibrary(src: File, dst: File) {
        val lines = linkedMapOf<String, String>()
        if (dst.isFile) dst.readLines().filter { it.isNotBlank() }.forEach { lines[key(it)] = it }
        src.readLines().filter { it.isNotBlank() }.forEach { lines.putIfAbsent(key(it), it) }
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
        return when (p.firstOrNull()) { "V", "S" -> p.take(2).joinToString("\t"); else -> line }
    }
}
