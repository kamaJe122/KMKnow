package com.kamaje122.kmknow.engine

import com.kamaje122.kmknow.model.AppSettings
import com.kamaje122.kmknow.model.DictionaryEntry
import com.kamaje122.kmknow.model.EntityCard
import com.kamaje122.kmknow.model.LookUpResult
import com.kamaje122.kmknow.model.MentionSnippet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * 萬用多來源並行查詢引擎（v1.1 全面升級）：
 * 不只支援查人名，針對「專有名詞、科技縮寫、財經術語、現代流行語、成語詞彙、外文單字、整句外文、地點品牌、影視作品」
 * 皆會並行查詢並自動在頂部合成一句最精準直白的「💡 一句話精準解釋」。
 */
class LookUpEngine {

    private val hasCjkRegex = Regex("[\\u4E00-\\u9FFF]")

    suspend fun lookUp(
        rawText: String,
        settings: AppSettings,
        geminiApiKey: String = ""
    ): Result<LookUpResult> = withContext(Dispatchers.IO) {
        runCatching {
            val norm = QueryNormalizer.normalize(rawText, settings.smartQueryNormalize)
            if (norm.primary.isBlank()) {
                error("選取的文字為空白")
            }

            val glossaryHit = if (settings.enableWikidataAndSlang) {
                ModernTermsGlossary.find(norm.primary)
                    ?: norm.parentheticalAlt?.let { ModernTermsGlossary.find(it) }
            } else null

            val isNonChineseInput = !hasCjkRegex.containsMatchIn(norm.primary)

            supervisorScope {
                val zhSearchDeferred = if (settings.enableZhWikipedia) {
                    async { searchAndFetchWiki(norm.zhCandidate ?: norm.primary, isEnglish = false) }
                } else null

                val enQueryInitial = norm.enCandidate ?: norm.parentheticalAlt
                val enSearchDeferred = if (settings.enableEnWikiFallback && !enQueryInitial.isNullOrBlank()) {
                    async { searchAndFetchWiki(enQueryInitial, isEnglish = true) }
                } else null

                val wikidataDeferred = if (settings.enableWikidataAndSlang) {
                    async { fetchWikidataBrief(norm.primary) }
                } else null

                val wiktionaryDeferred = if (settings.enableWikidataAndSlang && norm.primary.length <= 10) {
                    async { fetchWiktionaryDefinition(norm.zhCandidate ?: norm.primary) }
                } else null

                val moedictDeferred = if (settings.enableMoedict && norm.isChineseTermCandidate) {
                    async { fetchMoedict(norm.zhCandidate ?: norm.primary) }
                } else null

                val enDictDeferred = if (settings.enableEnglishDictionary && norm.isSingleEnglishWord) {
                    async { fetchEnglishDictionary(norm.enCandidate ?: norm.primary) }
                } else null

                val translateInputDeferred = if (settings.enableAutoTranslateForeign && isNonChineseInput) {
                    async {
                        TranslatorClient.translateToTraditionalChinese(
                            text = norm.raw,
                            includeDictionary = norm.isSingleEnglishWord
                        )
                    }
                } else null

                val zhOutcome = zhSearchDeferred?.await()
                var enOutcome = enSearchDeferred?.await()
                val wikidataBrief = wikidataDeferred?.await()
                val wiktionaryDef = wiktionaryDeferred?.await()
                val moedictEntry = moedictDeferred?.await()
                val enDictEntry = enDictDeferred?.await()
                val translationOutcome = translateInputDeferred?.await()

                // 跨語言智慧橋接：若中文維基非直接命中，嘗試從搜尋片段括號抽出英文原名查英文維基
                if (enOutcome == null && settings.enableEnWikiFallback && zhOutcome != null && !zhOutcome.isDirectMatch) {
                    val bridgedEnName = extractBridgedEnglishName(
                        zhQuery = norm.zhCandidate ?: norm.primary,
                        hits = zhOutcome.hits
                    )
                    if (!bridgedEnName.isNullOrBlank()) {
                        enOutcome = searchAndFetchWiki(bridgedEnName, isEnglish = true)
                    }
                }

                if (enOutcome == null && settings.enableEnWikiFallback && (zhOutcome == null || !zhOutcome.isRelevant)) {
                    enOutcome = searchAndFetchWiki(norm.primary, isEnglish = true)
                }

                // 選擇最精準的主百科卡（嚴格排除不相關的模糊誤中，例如查「情緒價值」絕不誤拿「普世價值」當主卡）
                var primaryEntity: EntityCard? = null
                val secondaryEntities = mutableListOf<EntityCard>()

                when {
                    zhOutcome?.topCard != null && zhOutcome.isDirectMatch -> {
                        primaryEntity = zhOutcome.topCard
                        if (enOutcome?.topCard != null && enOutcome.isDirectMatch) {
                            secondaryEntities += enOutcome.topCard
                        }
                    }
                    enOutcome?.topCard != null && enOutcome.isDirectMatch -> {
                        primaryEntity = enOutcome.topCard
                        if (zhOutcome?.topCard != null && zhOutcome.isRelevant) {
                            secondaryEntities += zhOutcome.topCard
                        }
                    }
                    zhOutcome?.topCard != null && zhOutcome.isRelevant && glossaryHit == null -> {
                        primaryEntity = zhOutcome.topCard
                    }
                    enOutcome?.topCard != null && enOutcome.isRelevant && glossaryHit == null -> {
                        primaryEntity = enOutcome.topCard
                    }
                }

                // 若主百科卡只有英文（或 Wikidata 簡介只有英文），自動翻譯為台灣繁體中文！
                var translatedEnSummary: String? = null
                if (settings.enableAutoTranslateForeign && primaryEntity?.languageCode == "en") {
                    translatedEnSummary = TranslatorClient
                        .translateToTraditionalChinese(primaryEntity.summary, includeDictionary = false)
                        ?.translatedText
                    if (!translatedEnSummary.isNullOrBlank()) {
                        primaryEntity = primaryEntity.copy(translatedSummary = translatedEnSummary)
                    }
                }

                val translatedWikidataDesc = if (
                    settings.enableAutoTranslateForeign &&
                    wikidataBrief != null &&
                    wikidataBrief.isEnglishDescription
                ) {
                    TranslatorClient
                        .translateToTraditionalChinese(wikidataBrief.description, includeDictionary = false)
                        ?.translatedText
                } else null

                // 合併最實用的辭典卡（萌典 > 繁中雙語詞典＋英文音標 > 純英英辭典）
                val mergedDictionary: DictionaryEntry? = when {
                    moedictEntry != null -> moedictEntry
                    translationOutcome?.dictionaryEntry != null && enDictEntry != null -> {
                        translationOutcome.dictionaryEntry.copy(
                            phonetic = listOfNotNull(
                                enDictEntry.phonetic.takeIf { it.isNotBlank() },
                                translationOutcome.dictionaryEntry.phonetic.takeIf { it.isNotBlank() }
                            ).joinToString(" · "),
                            senses = (translationOutcome.dictionaryEntry.senses + enDictEntry.senses.take(2)).take(4)
                        )
                    }
                    translationOutcome?.dictionaryEntry != null -> translationOutcome.dictionaryEntry
                    else -> enDictEntry
                }

                // 若命中內建現代流行語／專有名詞速查庫且維基沒有更精準的主卡，建立一張乾淨詳盡的知識主卡
                if (primaryEntity == null && glossaryHit != null) {
                    primaryEntity = EntityCard(
                        title = glossaryHit.canonicalTitle,
                        shortRole = glossaryHit.categoryBadge.substringAfter(" ", glossaryHit.categoryBadge),
                        identityBadges = listOf(glossaryHit.categoryBadge),
                        summary = glossaryHit.detailNote.ifBlank { glossaryHit.oneLineExplanation },
                        fullExtract = listOf(glossaryHit.oneLineExplanation, glossaryHit.detailNote)
                            .filter { it.isNotBlank() }
                            .distinct()
                            .joinToString("\n\n"),
                        sourceLabel = "KM Know 現代知識速查庫",
                        languageCode = "zh-TW"
                    )
                }

                val excludedTitles = buildSet {
                    primaryEntity?.title?.let { add(it) }
                    secondaryEntities.forEach { add(it.title) }
                }

                val mentions = mutableListOf<MentionSnippet>()
                if (settings.enableContextMentions) {
                    zhOutcome?.hits?.let {
                        mentions += LookUpParser.buildMentionSnippets(it, excludedTitles, isEnglish = false)
                    }
                    if (mentions.size < 2 && enOutcome?.hits != null) {
                        mentions += LookUpParser.buildMentionSnippets(
                            enOutcome.hits,
                            excludedTitles + mentions.map { m -> m.articleTitle },
                            isEnglish = true
                        )
                    }
                }

                val aiOverview = if (settings.enableAiSummary && geminiApiKey.isNotBlank()) {
                    fetchGeminiOverview(
                        query = norm.raw,
                        primaryEntity = primaryEntity,
                        wikidataBrief = wikidataBrief,
                        mentions = mentions,
                        apiKey = geminiApiKey,
                        model = settings.geminiModel
                    )
                } else null

                val headline = OneLineExplainer.synthesize(
                    rawQuery = norm.raw,
                    glossaryHit = glossaryHit,
                    wikidataBrief = wikidataBrief,
                    translatedWikidataDesc = translatedWikidataDesc,
                    primaryEntity = primaryEntity,
                    translatedEnSummary = translatedEnSummary,
                    wiktionaryDef = wiktionaryDef,
                    dictionaryEntry = mergedDictionary,
                    translationOutcome = translationOutcome,
                    mentions = mentions,
                    aiOverview = aiOverview
                )

                LookUpResult(
                    rawQuery = rawText.trim(),
                    normalizedQuery = norm.primary,
                    categoryBadge = headline.categoryBadge,
                    oneLineExplanation = headline.oneLineExplanation,
                    primaryEntity = primaryEntity,
                    secondaryEntities = secondaryEntities.take(2),
                    contextMentions = mentions.take(3),
                    dictionaryEntry = mergedDictionary,
                    aiOverview = aiOverview
                )
            }
        }
    }

    private data class WikiOutcome(
        val topCard: EntityCard?,
        val isDirectMatch: Boolean,
        val isRelevant: Boolean,
        val hits: List<WikiSearchHit>
    )

    private fun searchAndFetchWiki(query: String, isEnglish: Boolean): WikiOutcome? = runCatching {
        val host = if (isEnglish) "https://en.wikipedia.org" else "https://zh.wikipedia.org"
        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val variantParam = if (isEnglish) "" else "&variant=zh-tw"
        val searchUrl =
            "$host/w/api.php?action=query&list=search&srsearch=$encodedQuery&srlimit=4&srprop=snippet$variantParam&format=json"

        val searchJson = httpGet(searchUrl, acceptZhTw = !isEnglish) ?: return null
        val hits = LookUpParser.parseWikiSearchHits(searchJson)
        if (hits.isEmpty()) return WikiOutcome(null, false, false, emptyList())

        val topHit = hits.first()
        val encodedTitle = URLEncoder.encode(topHit.title.replace(' ', '_'), "UTF-8")

        val fullExtractUrl =
            "$host/w/api.php?action=query&titles=$encodedTitle&prop=extracts|pageimages|description&explaintext=1&exchars=650&piprop=thumbnail&pithumbsize=420&redirects=1$variantParam&format=json"
        val fullTriple = httpGet(fullExtractUrl, acceptZhTw = !isEnglish)
            ?.let { LookUpParser.parseWikiQueryExtract(it) }

        val restUrl = "$host/api/rest_v1/page/summary/$encodedTitle"
        val restJson = httpGet(restUrl, acceptZhTw = !isEnglish)

        val card = if (restJson != null) {
            LookUpParser.parseWikiRestSummary(
                jsonText = restJson,
                isEnglish = isEnglish,
                fallbackFullExtract = fullTriple?.first.orEmpty()
            )
        } else if (fullTriple != null && fullTriple.first.isNotBlank()) {
            val identity = IdentityExtractor.extract(
                title = topHit.title,
                description = fullTriple.second,
                extractText = fullTriple.first,
                isEnglishSource = isEnglish
            )
            EntityCard(
                title = topHit.title,
                originalName = identity.originalName,
                shortRole = identity.shortRole,
                identityBadges = identity.badges,
                summary = IdentityExtractor.conciseSummary(fullTriple.first, if (isEnglish) 280 else 210),
                fullExtract = fullTriple.first,
                thumbnailUrl = fullTriple.third,
                pageUrl = LookUpParser.buildWikiUrl(topHit.title, isEnglish),
                sourceLabel = if (isEnglish) "英文維基百科" else "繁體中文維基百科",
                languageCode = if (isEnglish) "en" else "zh-TW"
            )
        } else null

        val compactQ = QueryNormalizer.compactForCompare(query)
        val directMatch = card != null && (
            QueryNormalizer.isStrongTitleMatch(query, card.title) ||
                QueryNormalizer.isStrongTitleMatch(query, topHit.title) ||
                (card.originalName.isNotBlank() && QueryNormalizer.isStrongTitleMatch(query, card.originalName)) ||
                // 縮寫重定向命中（例如查「OLED」→ 維基首段包含「縮寫：OLED」或「(OLED)」）
                (compactQ.length >= 2 && QueryNormalizer.compactForCompare(card.summary).contains(compactQ))
            )

        val relevant = directMatch || (
            card != null && compactQ.length >= 3 &&
                QueryNormalizer.compactForCompare(topHit.snippet).contains(compactQ)
            )

        WikiOutcome(
            topCard = card,
            isDirectMatch = directMatch,
            isRelevant = relevant,
            hits = hits
        )
    }.getOrNull()

    private fun fetchWikidataBrief(query: String): WikidataBrief? = runCatching {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url =
            "https://www.wikidata.org/w/api.php?action=wbsearchentities&search=$encoded&language=zh-tw&uselang=zh-tw&limit=3&format=json"
        val json = httpGet(url, acceptZhTw = true) ?: return null
        LookUpParser.parseWikidataSearch(json, query)
    }.getOrNull()

    private fun fetchWiktionaryDefinition(query: String): String? = runCatching {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url =
            "https://zh.wiktionary.org/w/api.php?action=query&titles=$encoded&prop=extracts&explaintext=1&exchars=320&redirects=1&variant=zh-tw&format=json"
        val json = httpGet(url, acceptZhTw = true) ?: return null
        LookUpParser.parseWiktionaryExtract(json)
    }.getOrNull()

    private fun extractBridgedEnglishName(zhQuery: String, hits: List<WikiSearchHit>): String? {
        val compactQ = QueryNormalizer.compactForCompare(zhQuery)
        if (compactQ.length < 2) return null
        val parenEnRegex = Regex("[（(]\\s*(?:英語：|英文：)?([A-Z][A-Za-z.'\\-]+(?:\\s+[A-Z][A-Za-z.'\\-]+){1,4})\\s*[)）]")
        for (hit in hits) {
            val snippet = hit.snippet
            for (m in parenEnRegex.findAll(snippet)) {
                val beforeIdx = (m.range.first - 20).coerceAtLeast(0)
                val nearbyBefore = QueryNormalizer.compactForCompare(snippet.substring(beforeIdx, m.range.first))
                if (nearbyBefore.endsWith(compactQ) || nearbyBefore.contains(compactQ)) {
                    return m.groupValues[1].trim()
                }
            }
        }
        return null
    }

    private fun fetchMoedict(term: String): DictionaryEntry? = runCatching {
        val encoded = URLEncoder.encode(term, "UTF-8")
        val json = httpGet("https://www.moedict.tw/uni/$encoded", acceptZhTw = true) ?: return null
        LookUpParser.parseMoedict(json)
    }.getOrNull()

    private fun fetchEnglishDictionary(word: String): DictionaryEntry? = runCatching {
        val encoded = URLEncoder.encode(word.lowercase(), "UTF-8")
        val json = httpGet("https://api.dictionaryapi.dev/api/v2/entries/en/$encoded", acceptZhTw = false)
            ?: return null
        LookUpParser.parseEnglishDictionary(json)
    }.getOrNull()

    private fun fetchGeminiOverview(
        query: String,
        primaryEntity: EntityCard?,
        wikidataBrief: WikidataBrief?,
        mentions: List<MentionSnippet>,
        apiKey: String,
        model: String
    ): String? = runCatching {
        val contextHint = buildString {
            wikidataBrief?.let { append("Wikidata：${it.label} - ${it.description}\n") }
            primaryEntity?.let { append("百科資料：${it.title} - ${it.summary}\n") }
            if (mentions.isNotEmpty()) {
                append("相關提及：${mentions.joinToString("；") { "《${it.articleTitle}》${it.snippetText}" }}")
            }
        }
        val prompt = """
            使用者在手機上反白選取了「$query」（可能是人名、專有名詞、縮寫、流行語、成語、外文單字或句子、作品或地點）。
            請直接用台灣繁體中文「一句話（最多不超過 70 字）」精準白話地解釋它是什麼／他是誰／這句話是什麼意思。
            請勿加前綴標題、引號或寒暄。
            $contextHint
        """.trimIndent()

        val apiUrl =
            "https://generativelanguage.googleapis.com/v1beta/models/${model.ifBlank { "gemini-2.5-flash" }}:generateContent?key=$apiKey"
        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", prompt))
                    )
                )
            )
        }.toString()

        val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 8_000
            readTimeout = 10_000
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) return null
            val resp = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            JSONObject(resp)
                .optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun httpGet(url: String, acceptZhTw: Boolean): String? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = 7_000
            readTimeout = 8_000
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
            if (acceptZhTw) {
                setRequestProperty("Accept-Language", "zh-TW,zh-Hant;q=0.95,zh;q=0.8,en;q=0.6")
            }
        }
        return try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else null
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val USER_AGENT = "KMKnow/1.1 (https://github.com/kamaJe122/KMKnow; Android LookUp)"
    }
}
