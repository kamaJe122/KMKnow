package com.kamaje122.kmknow.engine

data class NormalizedQuery(
    val raw: String,
    val primary: String,
    val parentheticalAlt: String? = null,
    val zhCandidate: String? = null,
    val enCandidate: String? = null,
    val isSingleEnglishWord: Boolean = false,
    val isChineseTermCandidate: Boolean = false
)

/**
 * 智慧處理選取字詞：
 * 1. 自動清理引號、書名號、換行與多餘空白
 * 2. 將外國譯名常見的全形點號（．、・、•、‧）統一轉為維基標準間隔號「·」（例如「約翰．李斯」→「約翰·李斯」）
 * 3. 自動拆解「中文譯名 (English Name)」雙語括號選字（例如「法蘭西絲卡．嘉蒂納 (Francesca Gardiner)」）
 */
object QueryNormalizer {

    private val DOT_VARIANTS = Regex("[．・•‧∙]")
    private val SURROUNDING_QUOTES = Regex("^[「」『』《》〈〉【】\"'“”‘’()（）\\[\\]\\s]+|[「」『』《》〈〉【】\"'“”‘’\\s]+$")
    private val PARENTHETICAL_PAIR = Regex("^(.+?)\\s*[（(]\\s*([^（）()]{2,80})\\s*[)）]$")
    private val HAS_CJK = Regex("[\\u4E00-\\u9FFF]")
    private val HAS_LATIN = Regex("[A-Za-z]")
    private val SINGLE_EN_WORD = Regex("^[A-Za-z][A-Za-z'-]{1,34}$")

    fun normalize(rawInput: String, smartMode: Boolean = true): NormalizedQuery {
        val collapsed = rawInput
            .replace('\n', ' ')
            .replace('\r', ' ')
            .replace('\t', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(140)

        if (!smartMode) {
            return NormalizedQuery(
                raw = collapsed,
                primary = collapsed,
                zhCandidate = collapsed.takeIf { HAS_CJK.containsMatchIn(it) },
                enCandidate = collapsed.takeIf { HAS_LATIN.containsMatchIn(it) },
                isSingleEnglishWord = SINGLE_EN_WORD.matches(collapsed),
                isChineseTermCandidate = isChineseLookupWord(collapsed)
            )
        }

        val stripped = collapsed.replace(SURROUNDING_QUOTES, "").trim()
        val dotFixed = stripped.replace(DOT_VARIANTS, "·")

        val parenMatch = PARENTHETICAL_PAIR.matchEntire(dotFixed)
        if (parenMatch != null) {
            val left = parenMatch.groupValues[1].replace(SURROUNDING_QUOTES, "").trim()
            val right = parenMatch.groupValues[2].replace(SURROUNDING_QUOTES, "").trim()
            if (left.isNotBlank() && right.isNotBlank()) {
                val zh = when {
                    HAS_CJK.containsMatchIn(left) -> left
                    HAS_CJK.containsMatchIn(right) -> right
                    else -> null
                }
                val en = when {
                    HAS_LATIN.containsMatchIn(right) && !HAS_CJK.containsMatchIn(right) -> right
                    HAS_LATIN.containsMatchIn(left) && !HAS_CJK.containsMatchIn(left) -> left
                    else -> null
                }
                return NormalizedQuery(
                    raw = collapsed,
                    primary = left,
                    parentheticalAlt = right,
                    zhCandidate = zh ?: left,
                    enCandidate = en ?: right,
                    isSingleEnglishWord = SINGLE_EN_WORD.matches(en ?: ""),
                    isChineseTermCandidate = zh != null && isChineseLookupWord(zh)
                )
            }
        }

        val hasCjk = HAS_CJK.containsMatchIn(dotFixed)
        val hasLatin = HAS_LATIN.containsMatchIn(dotFixed)

        return NormalizedQuery(
            raw = collapsed,
            primary = dotFixed,
            parentheticalAlt = null,
            zhCandidate = dotFixed.takeIf { hasCjk },
            enCandidate = dotFixed.takeIf { hasLatin && !hasCjk },
            isSingleEnglishWord = SINGLE_EN_WORD.matches(dotFixed),
            isChineseTermCandidate = isChineseLookupWord(dotFixed)
        )
    }

    /**
     * 判斷兩個標題／字詞是否屬於高度相關的人物或專有名詞命中
     * （支援像「約翰·李斯」命中「約翰·李斯高」這種少選最後一兩個字的前綴情況）
     */
    fun isStrongTitleMatch(query: String, candidateTitle: String): Boolean {
        val q = compactForCompare(query)
        val t = compactForCompare(candidateTitle)
        if (q.isBlank() || t.isBlank()) return false
        if (q == t) return true
        if (q.length >= 2 && (t.startsWith(q) || t.endsWith(q))) return true
        if (q.length >= 3 && t.contains(q)) return true
        if (t.length >= 3 && q.contains(t)) return true
        return false
    }

    fun compactForCompare(text: String): String =
        text.lowercase()
            .replace(DOT_VARIANTS, "")
            .replace("·", "")
            .replace(Regex("[\\s()（）「」《》.,'\"-]"), "")

    private fun isChineseLookupWord(s: String): Boolean {
        if (s.contains("·")) return false // 外國人譯名通常不查萌典國語辭典
        val cjkCount = s.count { it in '\u4E00'..'\u9FFF' }
        return cjkCount in 1..6 && cjkCount == s.length
    }
}
