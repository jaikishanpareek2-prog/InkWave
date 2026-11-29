package com.inkwave.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupPathTest {
    @Test fun normalDocumentPathIsAllowed() = assertTrue(BackupArchive.allowed("documents/abc123/page1.jpg"))
    @Test fun libraryAndSignatureAreAllowed() {
        assertTrue(BackupArchive.allowed("library/library.txt"))
        assertTrue(BackupArchive.allowed("signatures/sig1.png"))
    }
    @Test fun parentTraversalIsRejected() {
        assertFalse(BackupArchive.safe("documents/../../etc/passwd"))
        assertFalse(BackupArchive.allowed("documents/a/../../x"))
    }
    @Test fun absoluteAndBackslashPathsAreRejected() {
        assertFalse(BackupArchive.safe("/documents/a/b"))
        assertFalse(BackupArchive.safe("documents\\a\\b"))
    }
    @Test fun emptyAndDotSegmentsAreRejected() {
        assertFalse(BackupArchive.safe(""))
        assertFalse(BackupArchive.safe("documents//a"))
        assertFalse(BackupArchive.safe("documents/./a"))
    }
    @Test fun unknownTopLevelFoldersAreRejected() {
        assertFalse(BackupArchive.allowed("settings/theme.json"))
        assertFalse(BackupArchive.allowed("documents/onlyone"))
        assertFalse(BackupArchive.allowed("signatures/"))
    }
}
