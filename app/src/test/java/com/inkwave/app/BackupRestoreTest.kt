package com.inkwave.app

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BackupRestoreTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var files: File
    private lateinit var cache: File

    @Before fun setUp() {
        files = tmp.newFolder("files")
        cache = tmp.newFolder("cache")
    }

    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    private fun v1(entries: Map<String, ByteArray>, listed: Map<String, ByteArray> = entries, version: String = "1"): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            val m = StringBuilder("INKWAVE_BACKUP\t" + version + "\n")
            for ((p, b) in listed) m.append(p).append('\t').append(b.size).append('\t').append(sha(b)).append('\n')
            z.putNextEntry(ZipEntry("INKWAVE_BACKUP_V1.txt"))
            z.write(m.toString().toByteArray())
            z.closeEntry()
            for ((p, b) in entries) {
                z.putNextEntry(ZipEntry(p))
                z.write(b)
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun legacy(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            for ((p, b) in entries) {
                z.putNextEntry(ZipEntry(p))
                z.write(b)
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun restore(zip: ByteArray) = BackupArchive.restoreFiles({ ByteArrayInputStream(zip) }, files, cache)

    private fun assertFails(block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            return
        }
        fail("The restore should have failed")
    }

    private fun doc(path: String = "documents/d1/p1.jpg", data: String = "AAA") = linkedMapOf(path to data.toByteArray())

    @Test fun restoresDocumentsAndLibrary() {
        val z = v1(linkedMapOf("documents/d1/page1.jpg" to "AAA".toByteArray(), "library/library.txt" to "V\td1\tFirst\n".toByteArray()))
        val r = restore(z)
        assertEquals(1, r.importedDocuments)
        assertEquals(0, r.skippedDocuments)
        assertEquals("AAA", File(files, "scans/d1/page1.jpg").readText())
        assertTrue(File(files, "library.txt").readText().contains("First"))
    }

    @Test fun restoringTheSameBackupTwiceSkipsExistingDocuments() {
        val z = v1(doc())
        restore(z)
        val r = restore(z)
        assertEquals(0, r.importedDocuments)
        assertEquals(1, r.skippedDocuments)
    }

    @Test fun existingLibraryLinesAreKeptWhenMerging() {
        File(files, "library.txt").writeText("V\told\tOld doc\n")
        restore(v1(linkedMapOf("documents/d1/p1.jpg" to "A".toByteArray(), "library/library.txt" to "V\td1\tNew doc\n".toByteArray())))
        val t = File(files, "library.txt").readText()
        assertTrue(t.contains("Old doc"))
        assertTrue(t.contains("New doc"))
    }

    @Test fun changedContentIsRejectedAndNothingIsImported() {
        val z = v1(entries = doc(data = "BBB"), listed = doc(data = "AAA"))
        assertFails { restore(z) }
        assertFalse(File(files, "scans/d1").exists())
        assertFalse(File(cache, "inkwave-restore-stage").exists())
    }

    @Test fun cutOffArchiveIsRejectedAndNothingIsImported() {
        val big = ByteArray(5000)
        java.util.Random(1).nextBytes(big)
        val z = v1(linkedMapOf("documents/d1/p1.jpg" to big))
        assertFails { restore(z.copyOf(z.size / 2)) }
        assertFalse(File(files, "scans/d1").exists())
    }

    @Test fun fileMissingFromTheArchiveIsRejected() {
        val z = v1(entries = emptyMap(), listed = doc())
        assertFails { restore(z) }
        assertFalse(File(files, "scans/d1").exists())
    }

    @Test fun extraFileNotInTheManifestIsRejected() {
        val both = linkedMapOf("documents/d1/p1.jpg" to "A".toByteArray(), "documents/d2/p1.jpg" to "B".toByteArray())
        val z = v1(entries = both, listed = doc(data = "A"))
        assertFails { restore(z) }
        assertFalse(File(files, "scans/d1").exists())
    }

    @Test fun notAZipIsRejected() {
        assertFails { restore("this is not a backup".toByteArray()) }
    }

    @Test fun emptyFileIsRejected() {
        assertFails { restore(ByteArray(0)) }
    }

    @Test fun newerBackupVersionIsRejected() {
        assertFails { restore(v1(doc(), version = "2")) }
        assertFalse(File(files, "scans/d1").exists())
    }

    @Test fun legacyBackupWithoutManifestIsStillRestored() {
        val z = legacy(linkedMapOf("scans/doc1/p1.jpg" to "OLD".toByteArray(), "library.txt" to "V\tdoc1\tOld scan\n".toByteArray()))
        val r = restore(z)
        assertEquals(1, r.importedDocuments)
        assertEquals("OLD", File(files, "scans/doc1/p1.jpg").readText())
        assertTrue(File(files, "library.txt").readText().contains("Old scan"))
    }

    @Test fun legacyBackupWithAParentFolderPathIsRejected() {
        assertFails { restore(legacy(linkedMapOf("scans/../evil.txt" to "x".toByteArray()))) }
        assertFalse(File(files, "evil.txt").exists())
    }
}
