package com.kamaje122.kmknow.engine

import com.kamaje122.kmknow.model.DictionaryEntry
import com.kamaje122.kmknow.model.DictionarySense
import com.kamaje122.kmknow.model.EntityCard
import com.kamaje122.kmknow.model.MentionSnippet
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

data class WikiSearchHit(
    val title: String,
    val snippet: String
)

/**
 * 純函式 JSON 解析器：解析維基百科 REST / MediaWiki API、Wikidata、維基詞典、萌典與英文辭典回應。
 */
object LookUpParser {

    private val HTML_TAG_REGEX = Regex("<[^>]+>")
    private val HAS_CJK = Regex("[\\u4E00-\\u9FFF]")
    private val HTML_ENTITIES = mapOf(
        "&quot;" to "\"",
        "&amp;" to "&",
        "&lt;" to "<",
        "&gt;" to ">",
        "&#39;" to "'",
        "&nbsp;" to " "
    )

    fun stripHtml(input: String): String {
        var result = input.replace(HTML_TAG_REGEX, "")
        for ((entity, plain) in HTML_ENTITIES) {
            result = result.replace(entity, plain)
        }
        return result.replace(Regex("\\s+"), " ").trim()
    }

    fun parseWikiSearchHits(jsonText: String): List<WikiSearchHit> {
        val root = JSONObject(jsonText)
        val searchArr = root.optJSONObject("query")?.optJSONArray("search") ?: return emptyList()
        val list = mutableListOf<WikiSearchHit>()
        for (i in 0 until searchArr.length()) {
            val item = searchArr.getJSONObject(i)
            val title = item.optString("title", "").trim()
            val snippet = stripHtml(item.optString("snippet", ""))
            if (title.isNotBlank()) {
                list += WikiSearchHit(title = title, snippet = snippet)
            }
        }
        return list
    }

    fun parseWikidataSearch(jsonText: String, query: String): WikidataBrief? {
        val searchArr = JSONObject(jsonText).optJSONArray("search") ?: return null
        if (searchArr.length() == 0) return null

        for (i in 0 until minOf(searchArr.length(), 3)) {
            val item = searchArr.getJSONObject(i)
            val label = item.optString("label", "").trim()
            val desc = item.optString("description", "").trim()
            if (label.isBlank() || desc.isBlank()) continue
            if (desc.equals("Wikimedia disambiguation page", true) || desc.contains("消歧義")) continue

            val aliasesArr = item.optJSONArray("aliases")
            val aliasMatched = buildList {
                add(label)
                if (aliasesArr != null) {
                    for (j in 0 until aliasesArr.length()) {
                        add(aliasesArr.optString(j, ""))
                    }
                }
            }.any { QueryNormalizer.isStrongTitleMatch(query, it) }

            if (i == 0 || aliasMatched) {
                return WikidataBrief(
                    label = label,
                    description = desc,
                    isEnglishDescription = !HAS_CJK.containsMatchIn(desc)
                )
            }
        }
        return null
    }

    fun parseWiktionaryExtract(jsonText: String): String? {
        val pages = JSONObject(jsonText).optJSONObject("query")?.optJSONObject("pages") ?: return null
        val keys = pages.keys()
        if (!keys.hasNext()) return null
        val page = pages.getJSONObject(keys.next())
        if (page.has("missing")) return null
        val raw = page.optString("extract", "").trim()
        if (raw.isBlank()) return null

        // 過濾掉發音／詞源標題，抓出實際釋義行
        val meaningfulLines = raw.lines()
            .map { it.trim() }
            .filter { line ->
                line.isNotEmpty() &&
                    !line.startsWith("==") &&
                    !line.startsWith("國際音標") &&
                    !line.startsWith("拼音") &&
                    !line.startsWith("注音") &&
                    line.length >= 4
            }
            .filterNot { it.length <= 6 && !it.contains(" ") && !it.contains("，") && !it.contains("（") && !it.contains("(") }
            .take(3)

        if (meaningfulLines.isEmpty()) return null
        return meaningfulLines.joinToString("；")
    }

    fun parseWikiRestSummary(
        jsonText: String,
        isEnglish: Boolean,
        fallbackFullExtract: String = ""
    ): EntityCard? {
        val obj = JSONObject(jsonText)
        val type = obj.optString("type", "")
        if (type.contains("not_found") || type.contains("disambiguation")) {
            return null
        }

        val displayTitleRaw = obj.optJSONObject("titles")?.optString("display")
            ?.takeIf { it.isNotBlank() }
            ?: obj.optString("displaytitle").takeIf { it.isNotBlank() }
            ?: obj.optString("title")

        val cleanTitle = stripHtml(displayTitleRaw)
        if (cleanTitle.isBlank()) return null

        val description = obj.optString("description", "").trim()
        val restExtract = obj.optString("extract", "").trim()
        val bestFullExtract = cleanWikiSections(
            if (fallbackFullExtract.length > restExtract.length) fallbackFullExtract else restExtract
        )
        if (bestFullExtract.isBlank() && description.isBlank()) return null

        val thumbUrl = obj.optJSONObject("thumbnail")?.optString("source")?.takeIf { it.isNotBlank() }
        val pageUrl = obj.optJSONObject("content_urls")
            ?.optJSONObject("mobile")
            ?.optString("page")
            ?.takeIf { it.isNotBlank() }
            ?: buildWikiUrl(cleanTitle, isEnglish)

        val identity = IdentityExtractor.extract(
            title = cleanTitle,
            description = description,
            extractText = bestFullExtract,
            isEnglishSource = isEnglish
        )

        return EntityCard(
            title = cleanTitle,
            originalName = identity.originalName,
            shortRole = identity.shortRole,
            identityBadges = identity.badges,
            summary = IdentityExtractor.conciseSummary(bestFullExtract, if (isEnglish) 280 else 210),
            fullExtract = bestFullExtract,
            thumbnailUrl = thumbUrl,
            pageUrl = pageUrl,
            sourceLabel = if (isEnglish) "英文維基百科" else "繁體中文維基百科",
            languageCode = if (isEnglish) "en" else "zh-TW"
        )
    }

    fun parseWikiQueryExtract(jsonText: String): Triple<String, String?, String?>? {
        val pages = JSONObject(jsonText).optJSONObject("query")?.optJSONObject("pages") ?: return null
        val keys = pages.keys()
        if (!keys.hasNext()) return null
        val page = pages.getJSONObject(keys.next())
        if (page.has("missing")) return null
        val extract = cleanWikiSections(page.optString("extract", ""))
        val desc = page.optString("description", "").takeIf { it.isNotBlank() }
        val thumb = page.optJSONObject("thumbnail")?.optString("source")?.takeIf { it.isNotBlank() }
        return Triple(extract, desc, thumb)
    }

    fun buildMentionSnippets(
        hits: List<WikiSearchHit>,
        excludedTitles: Set<String>,
        isEnglish: Boolean = false
    ): List<MentionSnippet> {
        val excludedCompact = excludedTitles.map { QueryNormalizer.compactForCompare(it) }.toSet()
        return hits
            .filter { hit ->
                hit.snippet.isNotBlank() &&
                    QueryNormalizer.compactForCompare(hit.title) !in excludedCompact
            }
            .take(3)
            .map { hit ->
                MentionSnippet(
                    articleTitle = hit.title,
                    snippetText = hit.snippet,
                    pageUrl = buildWikiUrl(hit.title, isEnglish),
                    sourceLabel = if (isEnglish) "英文維基相關提及" else "中文維基相關條目提及"
                )
            }
    }

    fun parseMoedict(jsonText: String): DictionaryEntry? {
        val obj = JSONObject(jsonText)
        val rawTitle = stripHtml(obj.optString("title", "")).replace("`", "").replace("~", "")
        if (rawTitle.isBlank()) return null
        val heteronyms = obj.optJSONArray("heteronyms") ?: return null
        if (heteronyms.length() == 0) return null

        val firstHet = heteronyms.getJSONObject(0)
        val bopomofo = firstHet.optString("bopomofo", "").trim()
        val defs = firstHet.optJSONArray("definitions") ?: return null

        val senses = mutableListOf<DictionarySense>()
        for (i in 0 until minOf(defs.length(), 4)) {
            val d = defs.getJSONObject(i)
            val defText = stripHtml(d.optString("def", "")).replace("`", "").replace("~", "")
            if (defText.isBlank()) continue
            val pos = stripHtml(d.optString("type", "")).replace("`", "").replace("~", "")
            val exArr = d.optJSONArray("example")
            val example = if (exArr != null && exArr.length() > 0) {
                stripHtml(exArr.optString(0, "")).replace("`", "").replace("~", "")
            } else ""
            senses += DictionarySense(
                partOfSpeech = pos,
                definition = defText,
                example = example
            )
        }
        if (senses.isEmpty()) return null

        return DictionaryEntry(
            word = rawTitle,
            phonetic = bopomofo,
            sourceLabel = "教育部重編國語辭典（萌典）",
            senses = senses
        )
    }

    fun parseEnglishDictionary(jsonText: String): DictionaryEntry? {
        val arr = JSONArray(jsonText)
        if (arr.length() == 0) return null
        val first = arr.getJSONObject(0)
        val word = first.optString("word", "").trim()
        if (word.isBlank()) return null

        var phonetic = first.optString("phonetic", "").trim()
        if (phonetic.isBlank()) {
            val phoneticsArr = first.optJSONArray("phonetics")
            if (phoneticsArr != null) {
                for (i in 0 until phoneticsArr.length()) {
                    val p = phoneticsArr.getJSONObject(i).optString("text", "").trim()
                    if (p.isNotBlank()) {
                        phonetic = p
                        break
                    }
                }
            }
        }

        val meanings = first.optJSONArray("meanings") ?: return null
        val senses = mutableListOf<DictionarySense>()
        for (i in 0 until meanings.length()) {
            val m = meanings.getJSONObject(i)
            val pos = m.optString("partOfSpeech", "")
            val defs = m.optJSONArray("definitions") ?: continue
            for (j in 0 until minOf(defs.length(), 2)) {
                val d = defs.getJSONObject(j)
                val defText = d.optString("definition", "").trim()
                if (defText.isNotBlank()) {
                    senses += DictionarySense(
                        partOfSpeech = pos,
                        definition = defText,
                        example = d.optString("example", "").trim()
                    )
                }
                if (senses.size >= 4) break
            }
            if (senses.size >= 4) break
        }
        if (senses.isEmpty()) return null

        return DictionaryEntry(
            word = word,
            phonetic = phonetic,
            sourceLabel = "英英／單字辭典",
            senses = senses
        )
    }

    fun cleanWikiSections(raw: String): String {
        val lines = raw.lines()
        val out = mutableListOf<String>()
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            if (trimmed.startsWith("==") && trimmed.endsWith("==")) {
                val sec = trimmed.trim('=').trim().lowercase()
                if (sec in setOf("參考資料", "参考文献", "外部連結", "參見", "references", "see also", "external links", "notes")) {
                    break
                }
                continue
            }
            out += trimmed
        }
        return out.joinToString("\n\n").trim()
    }

    fun buildWikiUrl(title: String, isEnglish: Boolean): String {
        val encoded = URLEncoder.encode(title.replace(' ', '_'), "UTF-8")
        return if (isEnglish) {
            "https://en.m.wikipedia.org/wiki/$encoded"
        } else {
            "https://zh.m.wikipedia.org/zh-tw/$encoded"
        }
    }
}
