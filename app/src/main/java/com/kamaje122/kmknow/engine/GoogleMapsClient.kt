package com.kamaje122.kmknow.engine

import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Google 官方的地圖 MCP 伺服器（一次 POST 的 JSON-RPC）：用選取的文字找店家或地點。
 * 只有使用者按下「📍 Google 地圖」才會問；答案不寫進查詢紀錄。
 */
object GoogleMapsClient {
    /** 只有測試會改 */
    internal var endpoint = "https://mapstools.googleapis.com/mcp"

    /** 免費拿金鑰的頁面 */
    const val KEY_PAGE = "https://mapsplatform.google.com/maps-demo-key/"

    private const val MAX_PLACES = 3

    /** 可以直接給使用者看的失敗原因 */
    class Failure(message: String) : Exception(message)

    /** Google 的清單只有連結；店名、評分、電話都寫在 [text] 裡，超過一家時用 ①②③ 對到 [places] */
    data class Found(val text: String, val places: List<Place>)
    data class Place(val mapUrl: String, val directionsUrl: String, val reviewsUrl: String)

    fun number(i: Int): String = ('①' + i).toString()

    /** 不用金鑰：直接在 Google 地圖 App 搜尋 */
    fun searchUrl(text: String): String =
        "https://www.google.com/maps/search/?api=1&query=" + URLEncoder.encode(clean(text), "UTF-8")

    private fun clean(text: String) = text.trim().replace(Regex("\\s+"), " ").take(200)

    // ── 問與答 ──────────────────────────────────────────────

    /** Google 的說明：要店家細節時，把想知道的項目一起寫進去 */
    internal fun question(text: String): JSONObject = JSONObject()
        .put("textQuery", clean(text) + " 地址 評分 營業時間 電話")
        .put("languageCode", "zh-TW")
        .put("regionCode", "TW")
        .put("pageSize", MAX_PLACES)

    /** 找不到地點 = null */
    internal fun found(answer: JSONObject): Found? {
        val list = answer.optJSONArray("places")
        val places = (0 until minOf(list?.length() ?: 0, MAX_PLACES)).map { i ->
            val one = list!!.optJSONObject(i)
            val links = one?.optJSONObject("googleMapsLinks")
            fun link(name: String) = links?.optString(name).orEmpty().takeIf { it.startsWith("https://") }.orEmpty()
            Place(link("placeUrl").ifEmpty { linkFromPosition(one) }, link("directionsUrl"), link("reviewsUrl"))
        }
        if (places.isEmpty()) return null
        val text = CITE.replace(answer.optString("summary")) { m ->
            if (places.size == 1) "" else m.groupValues[1].split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in places.indices }
                .joinToString("") { " " + number(it) }
        }.replace("**", "").replace(Regex("(?m)^\\s*[*-] "), "・").trim()
        return Found(text, places)
    }

    private val CITE = Regex("""\s*\[(\d+(?:\s*,\s*\d+)*)]""")

    private fun linkFromPosition(place: JSONObject?): String {
        val at = place?.optJSONObject("location") ?: return ""
        return "https://www.google.com/maps/search/?api=1&query=${at.optDouble("latitude")},${at.optDouble("longitude")}" +
            "&query_place_id=${place.optString("id")}"
    }

    // ── 連線（要在背景執行緒）──────────────────────────────

    fun search(key: String, text: String): Found? = found(call(key, "search_places", question(text)))

    private fun call(key: String, tool: String, arguments: JSONObject): JSONObject {
        var conn: HttpURLConnection? = null
        try {
            val body = JSONObject().put("jsonrpc", "2.0").put("id", 1).put("method", "tools/call")
                .put("params", JSONObject().put("name", tool).put("arguments", arguments)).toString().toByteArray()
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 7_000
                readTimeout = 20_000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json, text/event-stream")
                setRequestProperty("X-Goog-Api-Key", key)
                setFixedLengthStreamingMode(body.size)
            }
            conn.outputStream.use { it.write(body) }
            val http = conn.responseCode
            val answer = (if (http < 400) conn.inputStream else conn.errorStream)
                ?.use { it.readBytes().decodeToString() }.orEmpty()
            return unwrap(http, answer)
        } catch (e: IOException) {
            throw Failure("連不到 Google 地圖，請檢查網路。")
        } catch (e: IllegalArgumentException) {
            throw Failure("金鑰裡有不能用的字，請重新複製貼上一次。")
        } finally {
            conn?.disconnect()
        }
    }

    internal fun unwrap(http: Int, body: String): JSONObject {
        // 也可能包成 event stream
        val text = body.trim().let { if (it.startsWith("{")) it else it.substringAfter("data:", "").trim() }
        try {
            val all = JSONObject(text)
            all.optJSONObject("error")?.let { throw failure(http, it.optString("message")) }
            val result = all.getJSONObject("result")
            val said = result.optJSONArray("content")?.optJSONObject(0)?.optString("text").orEmpty()
            if (result.optBoolean("isError")) throw failure(http, said)
            return result.optJSONObject("structuredContent") ?: JSONObject(said)
        } catch (e: JSONException) {
            throw failure(http, "")
        }
    }

    private fun failure(http: Int, said: String): Failure {
        val s = said.lowercase()
        return Failure(
            when {
                "api key not valid" in s || "api key expired" in s ->
                    "金鑰不對，請到 KM Know 設定重新貼上一次。"
                http == 429 || "quota" in s || "resource_exhausted" in s || "rate limit" in s ->
                    "今天的免費次數用完了，明天會恢復。"
                http == 401 || http == 403 || "permission denied" in s || "has not been used" in s || "is disabled" in s ->
                    "這把金鑰不能用在 Google 地圖 MCP。請用 Maps Demo Key，或在 Google Cloud 啟用「Maps Grounding Lite API」。"
                http >= 500 -> "Google 地圖暫時沒有回應，請晚點再試。"
                else -> "Google 地圖查不到：" + said.ifEmpty { "HTTP $http" }
            }
        )
    }
}
