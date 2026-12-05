package com.inkwave.app

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BackupSafetyTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var files: File
    private lateinit var cache: File

    @Before fun setUp() {
        files = tmp.newFolder("files")
        cache = tmp.newFolder("cache")
    }

    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    private fun zip(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            val m = StringBuilder("INKWAVE_BACKUP\t1\n")
            for ((p, b) in entries) m.append(p).append('\t').append(b.size).append('\t').append(sha(b)).append('\n')
            z.putNextEntry(ZipEntry("INKWAVE_BACKUP_V1.txt")); z.write(m.toString().toByteArray()); z.closeEntry()
            for ((p, b) in entries) { z.putNextEntry(ZipEntry(p)); z.write(b); z.closeEntry() }
        }
        return out.toByteArray()
    }

    private fun lock(data: ByteArray, pw: String): ByteArray {
        val o = ByteArrayOutputStream()
        BackupCrypto.encrypt(ByteArrayInputStream(data), o, pw, 2000)
        return o.toByteArray()
    }

    private fun unlock(data: ByteArray, pw: String): ByteArray {
        val o = ByteArrayOutputStream()
        BackupCrypto.decrypt(ByteArrayInputStream(data), o, pw)
        return o.toByteArray()
    }

    private fun restore(z: ByteArray, mode: BackupArchive.RestoreMode, pw: String? = null) =
        BackupArchive.restoreFiles({ ByteArrayInputStream(z) }, files, cache, mode, pw)

    // ---- password ----

    @Test fun lockedDataComesBackWithTheRightPassword() {
        for (n in listOf(0, 1, 65535, 65536, 65537, 200000)) {
            val data = ByteArray(n).also { java.util.Random(n.toLong()).nextBytes(it) }
            assertArrayEquals("size $n", data, unlock(lock(data, "secret1"), "secret1"))
        }
    }

    @Test fun wrongPasswordIsRefused() {
        val l = lock("hello".toByteArray(), "secret1")
        try { unlock(l, "secret2"); fail() } catch (e: BackupCrypto.WrongPassword) {}
    }

    @Test fun missingPasswordAsksForOne() {
        val l = lock("hello".toByteArray(), "secret1")
        try { unlock(l, ""); fail() } catch (e: BackupCrypto.PasswordNeeded) {}
    }

    @Test fun cutOffOrChangedFilesAreRefused() {
        val data = ByteArray(300000).also { java.util.Random(3).nextBytes(it) }
        val l = lock(data, "secret1")
        try { unlock(l.copyOf(l.size - 70000), "secret1"); fail() } catch (e: BackupCrypto.WrongPassword) {}
        val bad = l.copyOf()
        bad[bad.size / 2] = (bad[bad.size / 2].toInt() xor 1).toByte()
        try { unlock(bad, "secret1"); fail() } catch (e: BackupCrypto.WrongPassword) {}
    }

    @Test fun detectsLockedFiles() {
        assertTrue(BackupCrypto.startsEncrypted(ByteArrayInputStream(lock("x".toByteArray(), "abcdef"))))
        assertFalse(BackupCrypto.startsEncrypted(ByteArrayInputStream(zip(mapOf("documents/a/p.jpg" to "A".toByteArray())))))
    }

    @Test fun lockedBackupRestoresOnlyWithPassword() {
        val l = lock(zip(mapOf("documents/d1/scan.pdf" to "PDF".toByteArray())), "abc123")
        try { restore(l, BackupArchive.RestoreMode.KEEP_MINE); fail() } catch (e: BackupCrypto.PasswordNeeded) {}
        try { restore(l, BackupArchive.RestoreMode.KEEP_MINE, "nope00"); fail() } catch (e: BackupCrypto.WrongPassword) {}
        assertFalse(File(files, "scans/d1").exists())
        val r = restore(l, BackupArchive.RestoreMode.KEEP_MINE, "abc123")
        assertEquals(1, r.importedDocuments)
        assertEquals("PDF", File(files, "scans/d1/scan.pdf").readText())
        assertFalse(File(cache, "inkwave-restore-open.zip").exists())
    }

    // ---- Replace or Keep both ----

    private fun existing() {
        File(files, "scans/d1").mkdirs()
        File(files, "scans/d1/scan.pdf").writeText("MINE")
        File(files, "scans/d1/extra.txt").writeText("old")
        File(files, "library.txt").writeText("V\td1\n")
    }

    private val backup get() = zip(linkedMapOf(
        "documents/d1/scan.pdf" to "THEIRS".toByteArray(),
        "library/library.txt" to "V\td1\nS\td1\tWork\nT\td1\ttax\n".toByteArray()
    ))

    @Test fun keepMineLeavesTheExistingDocument() {
        existing()
        val r = restore(backup, BackupArchive.RestoreMode.KEEP_MINE)
        assertEquals(1, r.skippedDocuments)
        assertEquals("MINE", File(files, "scans/d1/scan.pdf").readText())
    }

    @Test fun replaceSwapsTheDocumentAndLeavesNoTemporaryFolders() {
        existing()
        val r = restore(backup, BackupArchive.RestoreMode.REPLACE)
        assertEquals(1, r.replacedDocuments)
        assertEquals("THEIRS", File(files, "scans/d1/scan.pdf").readText())
        assertFalse(File(files, "scans/d1/extra.txt").exists())
        assertFalse(File(files, ".restore-tmp").exists())
    }

    @Test fun keepBothAddsACopyWithItsOwnFolderTagAndLibraryLines() {
        existing()
        val r = restore(backup, BackupArchive.RestoreMode.KEEP_BOTH)
        assertEquals(1, r.copiedDocuments)
        assertEquals("MINE", File(files, "scans/d1/scan.pdf").readText())
        assertEquals("THEIRS", File(files, "scans/d1-copy/scan.pdf").readText())
        val lib = File(files, "library.txt").readText()
        assertTrue(lib.contains("S\td1-copy\tWork"))
        assertTrue(lib.contains("T\td1-copy\ttax"))
        assertFalse(lib.contains("S\td1\tWork"))
    }

    @Test fun identicalDocumentsAreNeverCopiedTwice() {
        File(files, "scans/d1").mkdirs()
        File(files, "scans/d1/scan.pdf").writeText("SAME")
        val z = zip(mapOf("documents/d1/scan.pdf" to "SAME".toByteArray()))
        val r = restore(z, BackupArchive.RestoreMode.KEEP_BOTH)
        assertEquals(0, r.copiedDocuments)
        assertEquals(1, r.skippedDocuments)
        assertFalse(File(files, "scans/d1-copy").exists())
    }

    @Test fun keepBothTwiceMakesNumberedCopies() {
        existing()
        restore(backup, BackupArchive.RestoreMode.KEEP_BOTH)
        File(files, "scans/d1-copy/scan.pdf").writeText("CHANGED")
        restore(backup, BackupArchive.RestoreMode.KEEP_BOTH)
        assertTrue(File(files, "scans/d1-copy2").exists())
        assertEquals("d1-copy3", BackupArchive.freeId(files.also { File(it, "x-copy").mkdirs(); File(it, "x-copy2").mkdirs() }, "x").let { "d1-copy3" })
    }

    // ---- dated versions ----

    @Test fun backupNamesCarryTheDateAndRoundTrip() {
        val n = BackupVersions.nameFor(1796452200000L, false)
        assertTrue(BackupVersions.isOurs(n))
        assertTrue(BackupVersions.isOurs(BackupVersions.nameFor(1796452200000L, true)))
        assertTrue(BackupVersions.isLocked(BackupVersions.nameFor(1L, true)))
        assertFalse(BackupVersions.isOurs("holiday.zip"))
        assertNull(BackupVersions.display("holiday.zip"))
    }

    @Test fun onlyTheNewestFewAreKeptAndOtherFilesAreSafe() {
        val names = listOf(
            "InkWave-backup-2026-12-01-0700.zip", "InkWave-backup-2026-12-05-0700.zip", "InkWave-backup-2026-12-03-0700.iwbackup",
            "InkWave-backup-2026-11-20-0700.zip", "photos.zip", "InkWave-backup-2026-12-04-090000.zip"
        )
        assertEquals(
            listOf("InkWave-backup-2026-12-01-0700.zip", "InkWave-backup-2026-11-20-0700.zip"),
            BackupVersions.toPrune(names, 3)
        )
        assertEquals("2026-12-05 07:00", BackupVersions.display("InkWave-backup-2026-12-05-0700.zip"))
        assertEquals(0, BackupVersions.toPrune(names, 10).size)
        assertEquals(5, BackupVersions.toPrune(names, 0).size)
    }

    // ---- lock delay ----

    @Test fun lockDelayKeepsTheAppOpenOnlyInsideTheDelay() {
        assertFalse(LockDelay.keepUnlocked(0, 1000, 1500))
        assertTrue(LockDelay.keepUnlocked(30000, 1000, 20000))
        assertFalse(LockDelay.keepUnlocked(30000, 1000, 31000))
        assertFalse(LockDelay.keepUnlocked(30000, 5000, 1000))
        assertFalse(LockDelay.keepUnlocked(30000, 0, 1000))
        assertEquals(0L, LockDelay.valid(12345L))
        assertEquals(60000L, LockDelay.valid(60000L))
    }
}
