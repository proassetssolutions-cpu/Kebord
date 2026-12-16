package com.smartstudy.keyboard

import com.smartstudy.keyboard.core.BackupClip
import com.smartstudy.keyboard.core.BackupCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {

    @Test
    fun roundTripArabicAndEnglish() {
        val items = listOf(
            BackupClip("إجابة نموذجية: التوازن المالي", "سؤال 1", "محاسبة", true, 1000L),
            BackupClip("Answer: The accounting equation", "Q2", null, false, 2000L),
            BackupClip("سطر أول\nسطر ثانٍ\nسطر ثالث", "متعدد الأسطر", "امتحانات", true, 3000L)
        )
        val json = BackupCodec.encode(items, listOf("محاسبة", "امتحانات"))
        val (decoded, folders) = BackupCodec.decode(json)
        assertEquals(2, folders.size)
        assertEquals(3, decoded.size)
        assertEquals(items[0].content, decoded[0].content)
        assertEquals(items[1].content, decoded[1].content)
        assertEquals(items[2].content, decoded[2].content)
        assertTrue(decoded[0].pinned)
        assertEquals("امتحانات", decoded[2].folderName)
    }

    @Test
    fun decodeSkipsBlankItems() {
        val json = """{"version":1,"clips":[{"content":"   ","title":"","folder":null,"pinned":false,"createdAt":0},{"content":"نص صالح","title":"","folder":null,"pinned":false,"createdAt":0}]}"""
        val (decoded, _) = BackupCodec.decode(json)
        assertEquals(1, decoded.size)
    }
}
