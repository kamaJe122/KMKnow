package com.kamaje122.kmknow.engine

data class ExtractedIdentity(
    val originalName: String,
    val shortRole: String,
    val badges: List<String>
)

/**
 * 從中／英文維基百科摘要與描述自動提煉「他是誰」的結構化資訊：
 * - 原名／英文名（例如 John Arthur Lithgow）
 * - 一句話身分職稱（例如 美國演員、音樂人和作家 / 英國電視編劇與影集統籌）
 * - 視覺化身分徽章（🎭 職業、🎂 生卒年份、🎬 代表作線索）
 */
object IdentityExtractor {

    private val EN_NAME_IN_ZH_REGEX = Regex(
        "(?:英語|英文|原文|本名|全名)[：:]\\s*([A-Za-z][A-Za-z0-9\\s.'\\-–—]{2,65})"
    )
    private val SIMPLE_PAREN_EN_REGEX = Regex(
        "[（(]\\s*([A-Z][A-Za-z.'\\-]+(?:\\s+[A-Z][A-Za-z.'\\-]+){1,5})\\s*[，,;；)）]"
    )
    private val ZH_BIRTH_YEAR_REGEX = Regex("(\\d{4}年(?:\\d{1,2}月(?:\\d{1,2}日)?)?)\\s*[—－–~～至-]")
    private val EN_BORN_YEAR_REGEX = Regex("\\bborn\\s+(?:[A-Z][a-z]+\\s+)?(\\d{4})\\b", RegexOption.IGNORE_CASE)

    private val ZH_ROLE_PATTERNS = listOf(
        Regex("是(?:一位|一名|個|一個|一家|一部|一首|一款|一座)?([^。；\\n]{3,38})"),
        Regex("為(?:一位|一名|一個|一部)?([^。；\\n]{3,38})")
    )

    private val EN_IS_A_REGEX = Regex(
        "\\bis\\s+(?:an?|the)\\s+([^.;\\n]{3,65})",
        RegexOption.IGNORE_CASE
    )
    private val EN_KNOWN_FOR_REGEX = Regex(
        "\\bbest known (?:as|for)\\s+([^.;\\n]{4,80})",
        RegexOption.IGNORE_CASE
    )

    private val EN_ROLE_TRANSLATIONS = listOf(
        "television writer" to "電視編劇",
        "screenwriter" to "編劇",
        "showrunner" to "影集節目統籌",
        "executive producer" to "執行製作人",
        "film director" to "電影導演",
        "director" to "導演",
        "producer" to "製作人",
        "actress" to "女演員",
        "actor" to "演員",
        "singer-songwriter" to "創作歌手",
        "singer" to "歌手",
        "musician" to "音樂家",
        "composer" to "作曲家",
        "author" to "作家",
        "novelist" to "小說家",
        "writer" to "作家／編劇",
        "politician" to "政治人物",
        "businessman" to "企業家",
        "entrepreneur" to "創業家",
        "scientist" to "科學家",
        "fictional character" to "虛構角色",
        "character" to "角色",
        "television series" to "電視影集",
        "film" to "電影"
    )

    private val EN_NATIONALITY_TRANSLATIONS = listOf(
        "american" to "美國",
        "british" to "英國",
        "english" to "英國",
        "scottish" to "蘇格蘭",
        "irish" to "愛爾蘭",
        "canadian" to "加拿大",
        "australian" to "澳洲",
        "french" to "法國",
        "german" to "德國",
        "japanese" to "日本",
        "south korean" to "韓國",
        "korean" to "韓國",
        "taiwanese" to "台灣"
    )

    fun extract(
        title: String,
        description: String?,
        extractText: String,
        isEnglishSource: Boolean = false
    ): ExtractedIdentity {
        val cleanDesc = description?.trim()?.takeIf { it.isNotBlank() && !it.equals("None", true) }.orEmpty()
        val firstParagraph = extractText.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()

        val originalName = extractOriginalName(title, firstParagraph, isEnglishSource)
        val birthBadge = extractBirthBadge(cleanDesc, firstParagraph)

        val shortRole = when {
            !isEnglishSource && cleanDesc.isNotBlank() -> cleanDesc
            !isEnglishSource -> extractChineseRole(firstParagraph)
            else -> buildBilingualRoleFromEnglish(cleanDesc, firstParagraph)
        }

        val badges = mutableListOf<String>()
        if (shortRole.isNotBlank()) {
            val icon = pickRoleEmoji(shortRole, firstParagraph)
            badges += "$icon $shortRole"
        }
        if (birthBadge.isNotBlank()) {
            badges += "🎂 $birthBadge"
        }
        if (isEnglishSource) {
            EN_KNOWN_FOR_REGEX.find(extractText)?.groupValues?.getOrNull(1)?.trim()?.let { known ->
                badges += "🎬 代表作：${known.take(48)}"
            }
        }

        return ExtractedIdentity(
            originalName = originalName,
            shortRole = shortRole,
            badges = badges.distinct().take(3)
        )
    }

    /**
     * 將摘要濃縮成最適合小浮窗第一眼閱讀的 2～3 句重點（「他是誰」）
     */
    fun conciseSummary(rawExtract: String, maxChars: Int = 220): String {
        val cleaned = rawExtract
            .lineSequence()
            .filterNot { it.trim().startsWith("==") }
            .joinToString("\n")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.length <= maxChars) return cleaned

        val sentenceEndings = listOf('。', '！', '？', '.')
        var cutIndex = -1
        for (i in 60 until minOf(cleaned.length, maxChars)) {
            val ch = cleaned[i]
            if (ch in sentenceEndings) {
                // 避免切在英文縮寫如 J. K. Rowling
                if (ch == '.' && i + 1 < cleaned.length && cleaned[i + 1].isLetter()) continue
                cutIndex = i + 1
            }
        }
        return if (cutIndex > 0) {
            cleaned.substring(0, cutIndex).trim()
        } else {
            cleaned.take(maxChars).trimEnd() + "…"
        }
    }

    private fun extractOriginalName(title: String, firstParagraph: String, isEnglish: Boolean): String {
        if (isEnglish) return ""
        EN_NAME_IN_ZH_REGEX.find(firstParagraph)?.groupValues?.getOrNull(1)?.trim()?.let { found ->
            val trimmed = found.trimEnd(',', '，', ';', '；', ' ')
            if (!trimmed.equals(title, ignoreCase = true)) return trimmed
        }
        SIMPLE_PAREN_EN_REGEX.find(firstParagraph)?.groupValues?.getOrNull(1)?.trim()?.let { found ->
            if (!found.equals(title, ignoreCase = true)) return found
        }
        return ""
    }

    private fun extractBirthBadge(desc: String, firstParagraph: String): String {
        ZH_BIRTH_YEAR_REGEX.find(firstParagraph)?.groupValues?.getOrNull(1)?.let {
            return "${it}生"
        }
        EN_BORN_YEAR_REGEX.find("$desc $firstParagraph")?.groupValues?.getOrNull(1)?.let {
            return "西元 ${it} 年生"
        }
        return ""
    }

    private fun extractChineseRole(firstParagraph: String): String {
        // 先移除第一句中冗長的括號音標／原文註記，讓「是一位美國演員、音樂人和作家」能被乾淨抓出
        val simplified = firstParagraph.replace(Regex("（[^）]{0,120}）|\\([^)]{0,120}\\)"), "")
        for (pattern in ZH_ROLE_PATTERNS) {
            val m = pattern.find(simplified)
            if (m != null) {
                val role = m.groupValues[1]
                    .substringBefore("，他")
                    .substringBefore("，她")
                    .substringBefore("，曾")
                    .substringBefore("，因")
                    .substringBefore("，以")
                    .trim()
                if (role.length in 2..34) return role
            }
        }
        return ""
    }

    private fun buildBilingualRoleFromEnglish(desc: String, firstParagraph: String): String {
        val source = desc.ifBlank {
            EN_IS_A_REGEX.find(firstParagraph)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        }.replace(Regex("\\(born[^)]*\\)", RegexOption.IGNORE_CASE), "").trim()

        if (source.isBlank()) return ""

        val lower = source.lowercase()
        val zhNat = EN_NATIONALITY_TRANSLATIONS.firstOrNull { lower.contains(it.first) }?.second.orEmpty()
        val matchedRoles = EN_ROLE_TRANSLATIONS
            .filter { lower.contains(it.first) }
            .map { it.second }
            .distinct()
            .take(2)

        return if (matchedRoles.isNotEmpty()) {
            val zhCombined = zhNat + matchedRoles.joinToString("、")
            "$zhCombined（$source）"
        } else {
            source
        }
    }

    private fun pickRoleEmoji(role: String, text: String): String {
        val combined = "$role $text".lowercase()
        return when {
            combined.contains("演員") || combined.contains("actor") || combined.contains("actress") -> "🎭"
            combined.contains("編劇") || combined.contains("導演") || combined.contains("影集") ||
                combined.contains("電視") || combined.contains("電影") || combined.contains("writer") ||
                combined.contains("showrunner") || combined.contains("director") -> "🎬"
            combined.contains("歌手") || combined.contains("音樂") || combined.contains("作曲") ||
                combined.contains("singer") || combined.contains("musician") -> "🎵"
            combined.contains("角色") || combined.contains("小說") || combined.contains("虛構") ||
                combined.contains("character") -> "📖"
            combined.contains("作家") || combined.contains("author") -> "✍️"
            combined.contains("政治") || combined.contains("總統") || combined.contains("politician") -> "🏛️"
            combined.contains("科學") || combined.contains("企業") || combined.contains("創辦") -> "💡"
            else -> "✨"
        }
    }
}
