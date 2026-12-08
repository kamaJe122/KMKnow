package com.kamaje122.kmknow.engine

import com.kamaje122.kmknow.model.DictionaryEntry
import com.kamaje122.kmknow.model.DictionarySense
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class TranslationOutcome(
    val translatedText: String,
    val detectedSourceLang: String,
    val dictionaryEntry: DictionaryEntry? = null
)

/**
 * 免金鑰即時繁體中文 (zh-TW) 語意翻譯與雙語詞性解析：
 * 1. 當使用者選取外文單字、片語或整句外文時，直接翻譯為自然繁體中文並抓出各詞性中文釋義
 * 2. 當百科／Wikidata 僅有英文解釋時，自動轉譯為繁體中文供「一句話精準解釋」使用
 */
object TranslatorClient {

    fun translateToTraditionalChinese(
        text: String,
        includeDictionary: Boolean = false
    ): TranslationOutcome? = runCatching {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return null
        val encoded = URLEncoder.encode(trimmed.take(500), "UTF-8")
        val bdParam = if (includeDictionary) "&dt=bd" else ""
        val url =
            "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=zh-TW&dt=t$bdParam&q=$encoded"

        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5_500
            readTimeout = 6_500
            setRequestProperty("User-Agent", LookUpEngine.USER_AGENT)
            setRequestProperty("Accept-Language", "zh-TW,zh-Hant;q=0.95")
        }
        try {
            if (conn.responseCode !in 200..299) return null
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseGtxResponse(originalWord = trimmed, jsonText = body)
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    fun parseGtxResponse(originalWord: String, jsonText: String): TranslationOutcome? {
        val root = JSONArray(jsonText)
        val sentencesArr = root.optJSONArray(0)
        val sb = StringBuilder()
        if (sentencesArr != null) {
            for (i in 0 until sentencesArr.length()) {
                val seg = sentencesArr.optJSONArray(i) ?: continue
                val piece = seg.optString(0, "")
                if (piece.isNotBlank()) sb.append(piece)
            }
        }
        val translated = sb.toString().trim()
        val detectedLang = root.optString(2, "auto")

        // 解析雙語詞性陣列 root[1]：[["形容詞", ["短命的", "短暫的"], ...], ["名詞", ["無常的事物"], ...]]
        val bdArr = root.optJSONArray(1)
        val senses = mutableListOf<DictionarySense>()
        if (bdArr != null) {
            for (i in 0 until minOf(bdArr.length(), 4)) {
                val posEntry = bdArr.optJSONArray(i) ?: continue
                val posName = posEntry.optString(0, "").trim()
                val wordsArr = posEntry.optJSONArray(1) ?: continue
                val meanings = mutableListOf<String>()
                for (j in 0 until minOf(wordsArr.length(), 5)) {
                    val w = wordsArr.optString(j, "").trim()
                    if (w.isNotBlank()) meanings += w
                }
                if (meanings.isNotEmpty()) {
                    senses += DictionarySense(
                        partOfSpeech = posName,
                        definition = meanings.joinToString("、")
                    )
                }
            }
        }

        if (translated.isBlank() && senses.isEmpty()) return null

        val dictEntry = if (senses.isNotEmpty()) {
            DictionaryEntry(
                word = originalWord,
                phonetic = if (translated.isNotBlank() && !translated.equals(originalWord, true)) "直譯：$translated" else "",
                sourceLabel = "繁中雙語詞典",
                senses = senses
            )
        } else null

        return TranslationOutcome(
            translatedText = translated,
            detectedSourceLang = detectedLang,
            dictionaryEntry = dictEntry
        )
    }
}
