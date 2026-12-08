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
 * 多來源並行查詢引擎（類 iOS Look Up 查詢體驗）：
 * 同時整合繁體中文維基百科（zh-TW 正體轉換）、英文維基百科跨語補齊、相關條目提及片段、
 * 教育部重編國語辭典（萌典）、英文單字辭典，以及選用的 Gemini AI 人物速覽。
 */
class LookUpEngine {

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

            supervisorScope {
                val zhSearchDeferred = if (settings.enableZhWikipedia) {
                    async { searchAndFetchWiki(norm.zhCandidate ?: norm.primary, isEnglish = false) }
                } else null

                val enQueryInitial = norm.enCandidate ?: norm.parentheticalAlt
                val enSearchDeferred = if (settings.enableEnWikiFallback && !enQueryInitial.isNullOrBlank()) {
                    async { searchAndFetchWiki(enQueryInitial, isEnglish = true) }
                } else null

                val moedictDeferred = if (settings.enableMoedict && norm.isChineseTermCandidate) {
                    async { fetchMoedict(norm.zhCandidate ?: norm.primary) }
                } else null

                val enDictDeferred = if (settings.enableEnglishDictionary && norm.isSingleEnglishWord) {
                    async { fetchEnglishDictionary(norm.enCandidate ?: norm.primary) }
                } else null

                val zhOutcome = zhSearchDeferred?.await()
                var enOutcome = enSearchDeferred?.await()

                // 跨語言智慧橋接：若使用者只選了純中文譯名（如「法蘭西絲卡．嘉蒂納」），中文維基尚無獨立人物頁面，
                // 但中文搜尋片段中出現「法蘭西絲卡·嘉蒂納（Francesca Gardiner）」，自動從片段抽出英文原名補查英文維基！
                if (enOutcome == null && settings.enableEnWikiFallback && zhOutcome != null && !zhOutcome.isDirectMatch) {
                    val bridgedEnName = extractBridgedEnglishName(
                        zhQuery = norm.zhCandidate ?: norm.primary,
                        hits = zhOutcome.hits
                    )
                    if (!bridgedEnName.isNullOrBlank()) {
                        enOutcome = searchAndFetchWiki(bridgedEnName, isEnglish = true)
                    }
                }

                // 若中文維基完全沒結果且尚未查英文維基，最後嘗試直接查英文維基
                if (enOutcome == null && settings.enableEnWikiFallback && (zhOutcome == null || zhOutcome.topCard == null)) {
                    enOutcome = searchAndFetchWiki(norm.primary, isEnglish = true)
                }

                val dictEntry: DictionaryEntry? = moedictDeferred?.await() ?: enDictDeferred?.await()

                // 決定主卡（他是誰）與次要卡：優先放直接命中該人物／專有名詞的條目
                val primaryEntity: EntityCard?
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
                        if (zhOutcome?.topCard != null) {
                            secondaryEntities += zhOutcome.topCard
                        }
                    }
                    zhOutcome?.topCard != null -> {
                        primaryEntity = zhOutcome.topCard
                        if (enOutcome?.topCard != null) {
                            secondaryEntities += enOutcome.topCard
                        }
                    }
                    else -> {
                        primaryEntity = enOutcome?.topCard
                    }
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
                        mentions = mentions,
                        apiKey = geminiApiKey,
                        model = settings.geminiModel
                    )
                } else null

                LookUpResult(
                    rawQuery = rawText.trim(),
                    normalizedQuery = norm.primary,
                    primaryEntity = primaryEntity,
                    secondaryEntities = secondaryEntities.take(2),
                    contextMentions = mentions.take(3),
                    dictionaryEntry = dictEntry,
                    aiOverview = aiOverview
                )
            }
        }
    }

    private data class WikiOutcome(
        val topCard: EntityCard?,
        val isDirectMatch: Boolean,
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
        if (hits.isEmpty()) return WikiOutcome(null, false, emptyList())

        val topHit = hits.first()
        val encodedTitle = URLEncoder.encode(topHit.title.replace(' ', '_'), "UTF-8")

        // 同步取完整前段內文（避免 REST summary 只有短短一句）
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

        val directMatch = card != null && (
            QueryNormalizer.isStrongTitleMatch(query, card.title) ||
                QueryNormalizer.isStrongTitleMatch(query, topHit.title) ||
                (card.originalName.isNotBlank() && QueryNormalizer.isStrongTitleMatch(query, card.originalName))
            )

        WikiOutcome(
            topCard = card,
            isDirectMatch = directMatch,
            hits = hits
        )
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
        mentions: List<MentionSnippet>,
        apiKey: String,
        model: String
    ): String? = runCatching {
        val contextHint = buildString {
            primaryEntity?.let {
                append("百科資料：${it.title} - ${it.summary}\n")
            }
            if (mentions.isNotEmpty()) {
                append("相關提及：${mentions.joinToString("；") { "《${it.articleTitle}》${it.snippetText}" }}")
            }
        }
        val prompt = """
            使用者在閱讀文章時反白選取了「$query」，想快速知道「他是誰／這是什麼」。
            請用台灣繁體中文，以 2 到 3 句精簡自然的話直接告訴使用者：
            1. 他的身分／職業／是什麼
            2. 最知名的代表作、事蹟或近期關聯作品
            請勿加寒暄或標題符號。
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
            connectTimeout = 7_500
            readTimeout = 8_500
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
        const val USER_AGENT = "KMKnow/1.0 (https://github.com/kamaJe122/KMKnow; Android LookUp)"
    }
}
