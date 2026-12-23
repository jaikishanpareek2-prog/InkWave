package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolCatalogTest {
    @Test fun idsAreUniqueAndComplete() {
        val ids = ToolCatalog.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertEquals((0 until ids.size).toList(), ids.sorted())
    }

    @Test fun everyToolHasNamesInBothLanguages() {
        for (t in ToolCatalog.all) {
            assertTrue("tool ${t.id}", t.en.isNotBlank() && t.ru.isNotBlank() && t.descEn.isNotBlank() && t.descRu.isNotBlank())
        }
    }

    @Test fun firstVersionHasTools() {
        assertTrue(ToolCatalog.inPhase(ToolCatalog.Phase.P0).size >= 2)
    }
}
