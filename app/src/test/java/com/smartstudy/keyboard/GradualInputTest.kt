package com.smartstudy.keyboard

import com.smartstudy.keyboard.core.GradualInput
import com.smartstudy.keyboard.core.GradualInputSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GradualInputTest {

    @Test
    fun arabicTextChunksAreLossless() {
        val text = "السلام عليكم ورحمة الله وبركاته — نص عربي مع أرقام ١٢٣"
        val chunks = GradualInput.chunk(text, 3)
        assertTrue(GradualInput.isLossless(text, chunks))
        assertEquals(text, chunks.joinToString(""))
    }

    @Test
    fun englishTextChunksAreLossless() {
        val text = "Hello, World! This is a Smart Study Keyboard test."
        val chunks = GradualInput.chunk(text, 5)
        assertTrue(GradualInput.isLossless(text, chunks))
    }

    @Test
    fun multiLineTextKeepsLinesAndPunctuation() {
        val text = "السؤال الأول: عرّف المحاسبة.\nالجواب: علم يهتم بقياس الأحداث الاقتصادية.\n\nملاحظة: يُرجى ذكر المصادر."
        val chunks = GradualInput.chunk(text, 7)
        assertTrue(GradualInput.isLossless(text, chunks))
        assertTrue(chunks.any { it.contains("\n") || chunks.joinToString("").contains("\n") })
    }

    @Test
    fun sessionPauseResumeStop() {
        val s = GradualInputSession("abcdefgh", 2, 10)
        assertEquals("ab", s.next())
        s.pause()
        assertEquals(null, s.next())
        s.resume()
        assertEquals("cd", s.next())
        s.stop()
        assertEquals(null, s.next())
        assertTrue(s.isDone)
    }

    @Test
    fun sessionFinishesAfterLastChunk() {
        val s = GradualInputSession("abc", 1, 5)
        assertEquals("a", s.next())
        assertEquals("b", s.next())
        assertEquals("c", s.next())
        assertEquals(null, s.next())
        assertTrue(s.isDone)
        assertEquals(1f, s.progress(), 0.001f)
    }

    @Test
    fun emptyTextYieldsNoChunks() {
        assertTrue(GradualInput.chunk("", 4).isEmpty())
    }
}
