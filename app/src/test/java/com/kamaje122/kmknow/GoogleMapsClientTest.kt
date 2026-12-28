package com.kamaje122.kmknow

import com.kamaje122.kmknow.engine.GoogleMapsClient
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/** 真的走網路，只有 Google 是假的：照官方工具說明的格式回答，店名是虛構的。 */
class GoogleMapsClientTest {
    private val official = GoogleMapsClient.endpoint
    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private var reply = 200 to ""
    private var head = ""
    private var asked = JSONObject()

    init {
        GoogleMapsClient.endpoint = "http://127.0.0.1:${socket.localPort}/mcp"
        thread(isDaemon = true) {
            while (!socket.isClosed) runCatching {
                socket.accept().use { s ->
                    val input = s.getInputStream()
                    val h = StringBuilder()
                    while (!h.endsWith("\r\n\r\n")) h.append(input.read().toChar())
                    head = h.toString()
                    val length = Regex("(?i)content-length: (\\d+)").find(h)!!.groupValues[1].toInt()
                    asked = JSONObject(input.readNBytes(length).decodeToString())
                    val body = reply.second.toByteArray()
                    s.getOutputStream().apply {
                        write("HTTP/1.1 ${reply.first} X\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        write(body)
                        flush()
                    }
                }
            }
        }
    }

    @After
    fun close() {
        GoogleMapsClient.endpoint = official
        socket.close()
    }

    private fun answer(text: String, isError: Boolean = false) = JSONObject().put("jsonrpc", "2.0").put("id", 1).put(
        "result",
        JSONObject().put("isError", isError)
            .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", text)))
    ).toString()

    private fun failure(http: Int, body: String): String {
        reply = http to body
        try {
            GoogleMapsClient.search("k", "山海小館")
        } catch (e: GoogleMapsClient.Failure) {
            return e.message!!
        }
        fail("應該要失敗")
        return ""
    }

    @Test
    fun asksTheOfficialToolWithTheSelectedText() {
        assertEquals("https://mapstools.googleapis.com/mcp", official)
        reply = 200 to answer("{}")
        assertNull(GoogleMapsClient.search("my-key", "  山海小館\n 信義店 "))

        assertTrue(Regex("(?i)x-goog-api-key: my-key\r\n").containsMatchIn(head))
        val params = asked.getJSONObject("params")
        assertEquals("tools/call", asked.getString("method"))
        assertEquals("search_places", params.getString("name"))
        val q = params.getJSONObject("arguments")
        assertEquals("山海小館 信義店 地址 評分 營業時間 電話", q.getString("textQuery"))
        assertEquals("zh-TW", q.getString("languageCode"))
        assertEquals("TW", q.getString("regionCode"))
        assertEquals(3, q.getInt("pageSize"))
    }

    @Test
    fun turnsCitationsIntoNumbersThatMatchTheButtons() {
        val given = """{"summary":"找到兩家：\n* **山海小館**，評分 4.6，營業到 21:00 [0]\n* **山海小館 二店**，電話 02-0000-0000 [1, 7]",
            "places":[
              {"id":"a","googleMapsLinks":{"placeUrl":"https://maps.google.com/?cid=1","directionsUrl":"https://maps.google.com/dir1","reviewsUrl":"javascript:alert(1)"}},
              {"id":"b","location":{"latitude":25.03,"longitude":121.56}}]}"""
        reply = 200 to "event: message\ndata: " + answer(given)
        val found = GoogleMapsClient.search("k", "山海小館")!!

        assertEquals("找到兩家：\n・山海小館，評分 4.6，營業到 21:00 ①\n・山海小館 二店，電話 02-0000-0000 ②", found.text)
        assertEquals(2, found.places.size)
        assertEquals("https://maps.google.com/?cid=1", found.places[0].mapUrl)
        assertEquals("https://maps.google.com/dir1", found.places[0].directionsUrl)
        assertEquals("只開 https 的連結", "", found.places[0].reviewsUrl)
        assertEquals(
            "https://www.google.com/maps/search/?api=1&query=25.03,121.56&query_place_id=b",
            found.places[1].mapUrl
        )
    }

    @Test
    fun oneShopNeedsNoNumber() {
        reply = 200 to answer("""{"summary":"**山海小館**：評分 4.6 [0]。","places":[{"id":"a"}]}""")
        assertEquals("山海小館：評分 4.6。", GoogleMapsClient.search("k", "山海小館")!!.text)
    }

    @Test
    fun explainsWhatWentWrong() {
        assertEquals("金鑰不對，請到 KM Know 設定重新貼上一次。",
            failure(200, answer("API key not valid. Please pass a valid API key.", isError = true)))
        assertEquals("今天的免費次數用完了，明天會恢復。", failure(429, "{}"))
        assertTrue(failure(403, """{"error":{"message":"Permission denied"}}""").contains("Maps Demo Key"))
        assertEquals("Google 地圖暫時沒有回應，請晚點再試。", failure(503, "down"))
        socket.close()
        assertEquals("連不到 Google 地圖，請檢查網路。", failure(200, ""))
    }

    @Test
    fun opensTheMapWithoutAKey() {
        assertEquals(
            "https://www.google.com/maps/search/?api=1&query=%E5%B1%B1%E6%B5%B7+A%26B",
            GoogleMapsClient.searchUrl(" 山海\nA&B ")
        )
    }
}
