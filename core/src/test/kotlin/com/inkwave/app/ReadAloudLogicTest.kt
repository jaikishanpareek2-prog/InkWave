package com.inkwave.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadAloudLogicTest {
    @Test fun splitsSentences() {
        val s = ReadAloudLogic.sentences("Hello there. How are you? I am fine! Thanks.")
        assertEquals(listOf("Hello there.", "How are you?", "I am fine!", "Thanks."), s)
    }

    @Test fun keepsAbbreviationsAndInitials() {
        val s = ReadAloudLogic.sentences("Dr. Smith met J. Brown at 5 p.m. today. They talked.")
        assertEquals(2, s.size)
        assertTrue(s[0].startsWith("Dr. Smith met J. Brown"))
    }

    @Test fun russian() {
        val s = ReadAloudLogic.sentences("Это первое предложение. Это второе, т.е. короткое. «Третье» тоже есть.")
        assertEquals(3, s.size)
        assertEquals("Это первое предложение.", s[0])
    }

    @Test fun paragraphsSplit() {
        val s = ReadAloudLogic.sentences("First paragraph without a stop\n\nSecond paragraph")
        assertEquals(listOf("First paragraph without a stop", "Second paragraph"), s)
    }

    @Test fun longSentenceIsCut() {
        val long = (1..200).joinToString(" ") { "word$it" }
        val s = ReadAloudLogic.sentences(long, 100)
        assertTrue(s.size > 1)
        assertTrue(s.all { it.length <= 100 })
        assertEquals(long, s.joinToString(" "))
    }

    @Test fun emptyText() {
        assertTrue(ReadAloudLogic.sentences("  \n\n ").isEmpty())
    }

    @Test fun wavRoundTrip() {
        val f = ReadAloudLogic.WavFmt(1, 1, 22050, 16)
        val data = ByteArray(1000) { it.toByte() }
        val wav = ReadAloudLogic.wavHeader(f, data.size.toLong()) + data
        val i = ReadAloudLogic.parseWav(wav)!!
        assertEquals(22050, i.fmt.sampleRate); assertEquals(16, i.fmt.bits); assertEquals(1, i.fmt.channels)
        assertEquals(44, i.dataOffset); assertEquals(1000, i.dataLen)
    }

    @Test fun wavWithExtraChunkAndTooLongLength() {
        val f = ReadAloudLogic.WavFmt(1, 1, 16000, 16)
        val head = ReadAloudLogic.wavHeader(f, 10)
        val list = "LIST".toByteArray() + byteArrayOf(4, 0, 0, 0) + byteArrayOf(1, 2, 3, 4)
        val b = head.copyOfRange(0, 36) + list + "data".toByteArray() + byteArrayOf(-1, -1, -1, 127) + ByteArray(20)
        val i = ReadAloudLogic.parseWav(b)!!
        assertEquals(36 + 12 + 8, i.dataOffset); assertEquals(20, i.dataLen)
    }

    @Test fun wavRejectsOther() {
        assertNull(ReadAloudLogic.parseWav(ByteArray(10)))
        assertNull(ReadAloudLogic.parseWav(ByteArray(100)))
        assertNotNull(ReadAloudLogic.parseWav(ReadAloudLogic.wavHeader(ReadAloudLogic.WavFmt(1, 2, 44100, 16), 0) + ByteArray(4)))
    }
}
