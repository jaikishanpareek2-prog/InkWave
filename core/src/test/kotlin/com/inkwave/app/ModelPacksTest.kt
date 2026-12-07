package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ModelPacksTest {
    @Test fun registryIsSane() {
        assertEquals(ModelPacks.ALL.size, ModelPacks.ALL.map { it.id }.toSet().size)
        for (p in ModelPacks.ALL) {
            assertTrue(p.url.startsWith("https://raw.githubusercontent.com/tesseract-ocr/"))
            assertTrue(Regex("[0-9a-f]{64}").matches(p.sha))
            assertTrue(p.size > 0)
            assertTrue(p.url.endsWith(p.lang + ".traineddata"))
        }
    }

    @Test fun installVerifiesAndRemoveWorks() {
        val root = Files.createTempDirectory("mp").toFile()
        val tmp = File(root, "dl.tmp")
        tmp.writeBytes("hello".toByteArray())
        val sha = ModelPacks.sha256(tmp)
        assertEquals("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824", sha)
        val good = ModelPacks.Pack("lang_xx", "xx", "X", "Х", "https://example", sha, 5, false)
        val bad = ModelPacks.Pack("lang_xx", "xx", "X", "Х", "https://example", "0".repeat(64), 5, false)
        assertFalse(ModelPacks.install(tmp, root, bad))
        assertFalse(ModelPacks.installed(root, good))
        assertTrue(ModelPacks.install(tmp, root, good))
        assertTrue(ModelPacks.installed(root, good))
        assertTrue(ModelPacks.remove(root, good))
        assertFalse(ModelPacks.installed(root, good))
        root.deleteRecursively()
    }

    @Test fun qualityNeedsBigFile() {
        val root = Files.createTempDirectory("mp2").toFile()
        val p = ModelPacks.ALL.first { it.id == "best_eng" }
        ModelPacks.fileOf(root, "eng").also { it.parentFile!!.mkdirs() }.writeBytes(ByteArray(1000))
        assertFalse(ModelPacks.installed(root, p))
        root.deleteRecursively()
    }
}
