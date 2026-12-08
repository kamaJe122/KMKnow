package com.kamaje122.kmknow.engine

import com.kamaje122.kmknow.model.DictionaryEntry
import com.kamaje122.kmknow.model.EntityCard
import com.kamaje122.kmknow.model.MentionSnippet

data class WikidataBrief(
    val label: String,
    val description: String,
    val isEnglishDescription: Boolean
)

data class SynthesizedHeadline(
    val categoryBadge: String,
    val oneLineExplanation: String
)

/**
 * 萬用「一句話精準解釋」合成器：
 * 不論使用者選取的是「人名、專有名詞、科技縮寫、成語、流行語、外文單字、整句外文、地點、影視作品」，
 * 自動判斷類型並在小浮窗最上方產生一句最直白、好懂的台灣繁體中文精準解釋。
 */
object OneLineExplainer {

    private val HAS_CJK = Regex("[\\u4E00-\\u9FFF]")

    fun synthesize(
        rawQuery: String,
        glossaryHit: GlossaryHit?,
        wikidataBrief: WikidataBrief?,
        translatedWikidataDesc: String?,
        primaryEntity: EntityCard?,
        translatedEnSummary: String?,
        wiktionaryDef: String?,
        dictionaryEntry: DictionaryEntry?,
        translationOutcome: TranslationOutcome?,
        mentions: List<MentionSnippet>,
        aiOverview: String?
    ): SynthesizedHeadline {
        // 1. 若使用者主動開啟了 Gemini AI，優先採用 AI 濃縮的一句話並加上智慧分類
        if (!aiOverview.isNullOrBlank()) {
            val cat = glossaryHit?.categoryBadge
                ?: detectCategory(rawQuery, primaryEntity, dictionaryEntry, translationOutcome)
            return SynthesizedHeadline(
                categoryBadge = cat,
                oneLineExplanation = cleanSingleParagraph(aiOverview, maxChars = 140)
            )
        }

        // 2. 現代流行語／高頻專有名詞精準速查庫命中
        if (glossaryHit != null) {
            return SynthesizedHeadline(
                categoryBadge = glossaryHit.categoryBadge,
                oneLineExplanation = glossaryHit.oneLineExplanation
            )
        }

        val category = detectCategory(rawQuery, primaryEntity, dictionaryEntry, translationOutcome)

        // 3. 整句外文／片語（超過 2 個空白的外文句子且無百科專有條目完全吻合時）：直接給出最直白的句意翻譯解釋
        val wordCount = rawQuery.trim().split(Regex("\\s+")).size
        val isForeignSentence = !HAS_CJK.containsMatchIn(rawQuery) && wordCount >= 4 &&
            (primaryEntity == null || !QueryNormalizer.isStrongTitleMatch(rawQuery, primaryEntity.title))
        if (isForeignSentence && !translationOutcome?.translatedText.isNullOrBlank()) {
            return SynthesizedHeadline(
                categoryBadge = "🔤 外文句意翻譯",
                oneLineExplanation = "中文意思：「${translationOutcome!!.translatedText}」"
            )
        }

        // 4. 單一外文單字（若有雙語詞典 + 無特定人物專有名詞衝突，優先給出最實用的中文詞性與意思）
        val bilingDict = translationOutcome?.dictionaryEntry
        if (!HAS_CJK.containsMatchIn(rawQuery) && wordCount == 1 && bilingDict != null &&
            (primaryEntity == null || rawQuery.first().isLowerCase())
        ) {
            val topSenses = bilingDict.senses.take(2).joinToString("；") { s ->
                if (s.partOfSpeech.isNotBlank()) "${s.partOfSpeech}：${s.definition}" else s.definition
            }
            return SynthesizedHeadline(
                categoryBadge = "🔤 外文詞彙解釋",
                oneLineExplanation = topSenses
            )
        }

        // 5. 中文成語／詞彙命中教育部萌典（且並非百科專有人物／影視）
        if (dictionaryEntry != null && dictionaryEntry.sourceLabel.contains("萌典") && primaryEntity == null) {
            val firstSense = dictionaryEntry.senses.firstOrNull()
            if (firstSense != null) {
                val phoneticPart = if (dictionaryEntry.phonetic.isNotBlank()) "（${dictionaryEntry.phonetic}）" else ""
                return SynthesizedHeadline(
                    categoryBadge = "📕 詞彙／成語解釋",
                    oneLineExplanation = "${dictionaryEntry.word}$phoneticPart：${cleanFirstSentence(firstSense.definition, 115)}"
                )
            }
        }

        // 6. 維基詞典命中（如現代流行語「破防」等）
        if (!wiktionaryDef.isNullOrBlank() && primaryEntity == null) {
            return SynthesizedHeadline(
                categoryBadge = "💬 詞語／流行語解釋",
                oneLineExplanation = cleanSingleParagraph(wiktionaryDef, 120)
            )
        }

        // 7. 繁中維基百科主條目命中：優先結合 Wikidata 一句話定義或維基首句核心解釋
        if (primaryEntity != null && primaryEntity.languageCode != "en") {
            val firstSentence = extractCoreChineseDefinition(primaryEntity.title, primaryEntity.summary)
            val wdDesc = when {
                wikidataBrief != null && !wikidataBrief.isEnglishDescription && wikidataBrief.description.length >= 6 ->
                    wikidataBrief.description
                !translatedWikidataDesc.isNullOrBlank() && translatedWikidataDesc.length >= 6 ->
                    translatedWikidataDesc
                else -> ""
            }
            val combined = when {
                firstSentence.length >= 12 -> firstSentence
                wdDesc.isNotBlank() && firstSentence.isNotBlank() && !firstSentence.contains(wdDesc) ->
                    "$wdDesc。$firstSentence"
                wdDesc.isNotBlank() -> wdDesc
                else -> cleanFirstSentence(primaryEntity.summary, 120)
            }
            return SynthesizedHeadline(
                categoryBadge = category,
                oneLineExplanation = combined
            )
        }

        // 8. 英文維基百科主條目命中：使用自動翻成繁體中文的一句話解釋！
        if (primaryEntity != null && primaryEntity.languageCode == "en") {
            val zhLine = when {
                !translatedEnSummary.isNullOrBlank() -> cleanFirstSentence(translatedEnSummary, 125)
                !translatedWikidataDesc.isNullOrBlank() -> translatedWikidataDesc
                primaryEntity.shortRole.isNotBlank() -> primaryEntity.shortRole
                else -> cleanFirstSentence(primaryEntity.summary, 125)
            }
            return SynthesizedHeadline(
                categoryBadge = category,
                oneLineExplanation = zhLine
            )
        }

        // 9. Wikidata 單獨命中（即使維基沒長文，Wikidata 常有精準一句話定義）
        if (wikidataBrief != null && wikidataBrief.description.isNotBlank()) {
            val desc = if (wikidataBrief.isEnglishDescription && !translatedWikidataDesc.isNullOrBlank()) {
                translatedWikidataDesc
            } else {
                wikidataBrief.description
            }
            val prefix = if (!wikidataBrief.label.equals(rawQuery, true)) "「${wikidataBrief.label}」：" else ""
            return SynthesizedHeadline(
                categoryBadge = category,
                oneLineExplanation = "$prefix$desc"
            )
        }

        // 10. 萌典／英文字典／維基詞典／翻譯兜底
        if (dictionaryEntry != null && dictionaryEntry.senses.isNotEmpty()) {
            val s = dictionaryEntry.senses.first()
            val pos = if (s.partOfSpeech.isNotBlank()) "[${s.partOfSpeech}] " else ""
            return SynthesizedHeadline(
                categoryBadge = category,
                oneLineExplanation = "$pos${cleanFirstSentence(s.definition, 120)}"
            )
        }

        if (!wiktionaryDef.isNullOrBlank()) {
            return SynthesizedHeadline(
                categoryBadge = "💬 詞語解釋",
                oneLineExplanation = cleanSingleParagraph(wiktionaryDef, 120)
            )
        }

        if (mentions.isNotEmpty()) {
            val top = mentions.first()
            return SynthesizedHeadline(
                categoryBadge = "📄 關聯內容線索",
                oneLineExplanation = "出現在《${top.articleTitle}》：${cleanSingleParagraph(top.snippetText, 105)}"
            )
        }

        if (!translationOutcome?.translatedText.isNullOrBlank() &&
            !translationOutcome!!.translatedText.equals(rawQuery.trim(), ignoreCase = true)
        ) {
            return SynthesizedHeadline(
                categoryBadge = "🔤 語意直譯",
                oneLineExplanation = "繁中語意：「${translationOutcome.translatedText}」"
            )
        }

        return SynthesizedHeadline(
            categoryBadge = "🔍 快速查詢",
            oneLineExplanation = "目前公開百科與辭典尚無「$rawQuery」的現成定義，可點下方 Google／新聞一鍵查看最新網頁解釋。"
        )
    }

    /**
     * 從維基首段去掉冗長音標與括號原文，提煉出最乾淨的一句話定義
     */
    fun extractCoreChineseDefinition(title: String, summary: String): String {
        val noParens = summary
            .replace(Regex("（[^）]{0,110}）"), "")
            .replace(Regex("\\([^)]{0,110}\\)"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleanFirstSentence(noParens, maxChars = 115)
    }

    fun detectCategory(
        rawQuery: String,
        entity: EntityCard?,
        dict: DictionaryEntry?,
        trans: TranslationOutcome?
    ): String {
        val text = "${entity?.shortRole.orEmpty()} ${entity?.summary.orEmpty()}".lowercase()
        return when {
            text.contains("演員") || text.contains("歌手") || text.contains("導演") ||
                text.contains("編劇") || text.contains("作家") || text.contains("政治") ||
                text.contains("出生") || text.contains("actor") || text.contains("writer") ||
                text.contains("singer") || text.contains("politician") ||
                Regex("\\d{4}年.*生").containsMatchIn(text) -> "👤 人物介紹"

            text.contains("虛構角色") || text.contains("主角") || text.contains("配角") ||
                text.contains("fictional character") -> "🎭 作品角色"

            text.contains("電視劇") || text.contains("影集") || text.contains("電影") ||
                text.contains("動畫") || text.contains("漫畫") || text.contains("遊戲") ||
                text.contains("小說") || text.contains("television series") || text.contains("film") -> "🎬 影視／作品"

            text.contains("基金") || text.contains("股票") || text.contains("金融") ||
                text.contains("經濟") || text.contains("銀行") || text.contains("貨幣") -> "💰 財經／商業"

            text.contains("技術") || text.contains("協定") || text.contains("軟體") ||
                text.contains("二極體") || text.contains("人工智慧") || text.contains("演算法") ||
                text.contains("晶片") || text.contains("作業系統") -> "💻 科技／專有名詞"

            text.contains("公司") || text.contains("企業") || text.contains("組織") ||
                text.contains("機構") || text.contains("品牌") -> "🏢 品牌／組織"

            text.contains("城市") || text.contains("國家") || text.contains("地區") ||
                text.contains("島嶼") || text.contains("建築") || text.contains("景點") -> "📍 地點／地標"

            dict != null && dict.sourceLabel.contains("萌典") -> "📕 成語／中文詞彙"
            !HAS_CJK.containsMatchIn(rawQuery) && (dict != null || trans != null) -> "🔤 外文詞彙／術語"
            else -> "📖 知識概念速解"
        }
    }

    private fun cleanFirstSentence(text: String, maxChars: Int): String {
        val single = text.replace(Regex("\\s+"), " ").trim()
        if (single.isEmpty()) return ""
        val endIdx = single.indexOfFirst { it == '。' || it == '！' || it == '？' }
        val first = if (endIdx in 8 until maxChars) {
            single.substring(0, endIdx + 1)
        } else if (single.length <= maxChars) {
            single
        } else {
            // 英文句點切分
            var enCut = -1
            for (i in 25 until minOf(single.length, maxChars)) {
                if (single[i] == '.' && (i + 1 >= single.length || single[i + 1] == ' ')) {
                    enCut = i + 1
                    break
                }
            }
            if (enCut > 0) single.substring(0, enCut) else single.take(maxChars).trimEnd() + "…"
        }
        return first.trim()
    }

    private fun cleanSingleParagraph(text: String, maxChars: Int): String {
        val cleaned = text.replace(Regex("\\s+"), " ").trim()
        return if (cleaned.length <= maxChars) cleaned else cleaned.take(maxChars).trimEnd() + "…"
    }
}
