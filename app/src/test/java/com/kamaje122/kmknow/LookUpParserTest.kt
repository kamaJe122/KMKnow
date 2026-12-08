package com.kamaje122.kmknow

import com.kamaje122.kmknow.engine.LookUpParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LookUpParserTest {

    @Test
    fun parsesWikiRestSummaryWithTraditionalChineseDisplayTitle() {
        val sampleJson = """
            {
              "title": "约翰·利思戈",
              "titles": {
                "canonical": "约翰·利思戈",
                "display": "<span lang=\"zh-Hant-TW\" dir=\"ltr\"><span class=\"mw-page-title-main\">約翰·李斯高</span></span>"
              },
              "thumbnail": {
                "source": "https://upload.wikimedia.org/john.jpg"
              },
              "extract": "約翰·阿瑟·李斯高（英語：John Arthur Lithgow，1945年10月19日—）是一位美國演員、音樂人和作家。"
            }
        """.trimIndent()

        val card = LookUpParser.parseWikiRestSummary(sampleJson, isEnglish = false)
        assertNotNull(card)
        assertEquals("約翰·李斯高", card!!.title)
        assertEquals("John Arthur Lithgow", card.originalName)
        assertEquals("https://upload.wikimedia.org/john.jpg", card.thumbnailUrl)
        assertTrue(card.identityBadges.isNotEmpty())
    }

    @Test
    fun parsesMoedictEntry() {
        val moedictJson = """
            {
              "title": "`撲~`朔~`迷~`離~",
              "heteronyms": [
                {
                  "bopomofo": "ㄆㄨ ㄕㄨㄛˋ ㄇㄧˊ ㄌㄧˊ",
                  "definitions": [
                    {
                      "def": "形容事物錯綜複雜，難以明瞭真相。"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val entry = LookUpParser.parseMoedict(moedictJson)
        assertNotNull(entry)
        assertEquals("撲朔迷離", entry!!.word)
        assertEquals("ㄆㄨ ㄕㄨㄛˋ ㄇㄧˊ ㄌㄧˊ", entry.phonetic)
        assertTrue(entry.senses.first().definition.contains("錯綜複雜"))
    }
}
