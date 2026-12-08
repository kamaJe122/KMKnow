package com.kamaje122.kmknow

import com.kamaje122.kmknow.engine.LookUpParser
import com.kamaje122.kmknow.engine.ModernTermsGlossary
import com.kamaje122.kmknow.engine.OneLineExplainer
import com.kamaje122.kmknow.engine.TranslatorClient
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OneLineExplainerTest {

    @Test
    fun explainsModernBuzzwordAndFinanceAcronymInOneSentence() {
        val buzz = ModernTermsGlossary.find("情緒價值")
        assertNotNull(buzz)
        val res1 = OneLineExplainer.synthesize(
            rawQuery = "情緒價值",
            glossaryHit = buzz,
            wikidataBrief = null,
            translatedWikidataDesc = null,
            primaryEntity = null,
            translatedEnSummary = null,
            wiktionaryDef = null,
            dictionaryEntry = null,
            translationOutcome = null,
            mentions = emptyList(),
            aiOverview = null
        )
        assertTrue(res1.categoryBadge.contains("流行語"))
        assertTrue(res1.oneLineExplanation.contains("正向情緒"))

        val etf = ModernTermsGlossary.find("ETF")
        assertNotNull(etf)
        assertTrue(etf!!.oneLineExplanation.contains("股票"))
    }

    @Test
    fun explainsForeignWordAndSentenceWithTraditionalChineseTranslation() {
        val gtxJson = """
            [[["短暫的","ephemeral",null,null,1]],[["形容詞",["短命的","短暫的"]]], "en"]
        """.trimIndent()
        val trans = TranslatorClient.parseGtxResponse("ephemeral", gtxJson)
        assertNotNull(trans)

        val wordHeadline = OneLineExplainer.synthesize(
            rawQuery = "ephemeral",
            glossaryHit = null,
            wikidataBrief = null,
            translatedWikidataDesc = null,
            primaryEntity = null,
            translatedEnSummary = null,
            wiktionaryDef = null,
            dictionaryEntry = trans!!.dictionaryEntry,
            translationOutcome = trans,
            mentions = emptyList(),
            aiOverview = null
        )
        assertTrue(wordHeadline.categoryBadge.contains("外文"))
        assertTrue(wordHeadline.oneLineExplanation.contains("形容詞"))
        assertTrue(wordHeadline.oneLineExplanation.contains("短暫的"))
    }

    @Test
    fun parsesWikidataBriefCorrectly() {
        val wdJson = """
            {
              "search": [
                {
                  "label": "指數股票型基金",
                  "description": "在證券交易所交易，提供投資人參與指數表現的指數基金",
                  "aliases": ["ETF"]
                }
              ]
            }
        """.trimIndent()
        val brief = LookUpParser.parseWikidataSearch(wdJson, "ETF")
        assertNotNull(brief)
        assertTrue(brief!!.description.contains("證券交易所"))
    }
}
