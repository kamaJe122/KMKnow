package com.kamaje122.kmknow

import com.kamaje122.kmknow.engine.QueryNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueryNormalizerTest {

    @Test
    fun normalizesFullWidthDotsAndPartialNameMatch() {
        val norm = QueryNormalizer.normalize("「約翰．李斯」")
        assertEquals("約翰·李斯", norm.primary)
        assertEquals("約翰·李斯", norm.zhCandidate)
        // 少選最後一個「高」字時，依然要能判定與「約翰·李斯高」高度匹配
        assertTrue(QueryNormalizer.isStrongTitleMatch(norm.primary, "約翰·李斯高"))
        assertFalse(QueryNormalizer.isStrongTitleMatch(norm.primary, "巔峰戰士"))
    }

    @Test
    fun splitsBilingualParentheticalSelection() {
        val norm = QueryNormalizer.normalize("法蘭西絲卡．嘉蒂納 (Francesca Gardiner)")
        assertEquals("法蘭西絲卡·嘉蒂納", norm.primary)
        assertEquals("Francesca Gardiner", norm.parentheticalAlt)
        assertEquals("法蘭西絲卡·嘉蒂納", norm.zhCandidate)
        assertEquals("Francesca Gardiner", norm.enCandidate)
    }

    @Test
    fun detectsChineseIdiomAndSingleEnglishWord() {
        val idiom = QueryNormalizer.normalize("撲朔迷離")
        assertTrue(idiom.isChineseTermCandidate)
        assertFalse(idiom.isSingleEnglishWord)

        val enWord = QueryNormalizer.normalize("ephemeral")
        assertTrue(enWord.isSingleEnglishWord)
        assertFalse(enWord.isChineseTermCandidate)
    }
}
