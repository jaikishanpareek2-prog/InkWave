package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterListTest {
    @Test fun namesMatchFilterCount() {
        assertEquals(CvFilters.COUNT, FILTERS_EN.size)
        assertEquals(CvFilters.COUNT, FILTERS_RU.size)
    }

    @Test fun namesAreFilled() {
        for (n in FILTERS_EN + FILTERS_RU) assertTrue(n.isNotBlank())
        assertEquals("Original", FILTERS_EN[0])
    }
}
