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
 * 純函式 JSON 解析器：解析維基百科 REST / MediaWiki API、萌典、英文辭典回應，方便完整單元測試。
 */
object LookUpParser {

    private val HTML_TAG_REGEX = Regex("<[^>]+>")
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

    fun parseWikiRestSummary(
        jsonText: String,
        isEnglish: Boolean,
        fallbackFullExtract: String = ""
    ): EntityCard? {
        val obj = JSONObject(jsonText)
        if (obj.optString("type") == "https://mediawiki.org/wiki/HyperSwitch/errors/not_found") {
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
                // 遇到「參考資料 / See also / References」之後就停止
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
