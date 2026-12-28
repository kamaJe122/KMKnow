package com.kamaje122.kmknow.model

import kotlinx.serialization.Serializable

@Serializable
enum class PopupPosition(val label: String) {
    BOTTOM("底部抽屜小浮窗（類 iOS Look Up）"),
    CENTER("畫面中央懸浮小卡"),
    TOP("畫面上方小浮窗（不擋下方段落）")
}

@Serializable
enum class ThemeMode(val label: String) {
    SYSTEM("跟隨系統深淺色"),
    LIGHT("清爽淺色毛玻璃"),
    DARK("深色 OLED 護眼")
}

@Serializable
enum class FontScaleMode(val label: String, val multiplier: Float) {
    COMPACT("緊湊（同畫面顯示更多）", 0.92f),
    NORMAL("標準（預設舒適閱讀）", 1.0f),
    LARGE("偏大（長文輕鬆閱讀）", 1.12f)
}

@Serializable
data class AppSettings(
    // 1. 選字觸發方式
    val enableProcessTextMenu: Boolean = true,
    val enableShareMenu: Boolean = true,
    val preferTrueOverlayWindow: Boolean = false,

    // 2. 小浮窗外觀與互動
    val popupPosition: PopupPosition = PopupPosition.BOTTOM,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val fontScaleMode: FontScaleMode = FontScaleMode.NORMAL,
    val showOneLineBanner: Boolean = true,
    val showThumbnails: Boolean = true,
    val dismissOnOutsideTap: Boolean = true,
    val backdropDimAlpha: Float = 0.32f,
    val showTtsButton: Boolean = true,
    val showInlineSearchEdit: Boolean = true,

    // 3. 萬用搜尋來源與「一句話精準解釋」設定
    val enableZhWikipedia: Boolean = true,
    val enableEnWikiFallback: Boolean = true,
    val enableWikidataAndSlang: Boolean = true,
    val enableAutoTranslateForeign: Boolean = true,
    val enableContextMentions: Boolean = true,
    val enableMoedict: Boolean = true,
    val enableEnglishDictionary: Boolean = true,
    val smartQueryNormalize: Boolean = true,
    val showIdentityBadges: Boolean = true,

    // 4. 快捷延伸搜尋按鈕
    val showWikiAction: Boolean = true,
    val showGoogleAction: Boolean = true,
    val showMapsAction: Boolean = true,
    val showNewsAction: Boolean = true,
    val showYoutubeAction: Boolean = true,

    // 5. 選用 Gemini AI 進階濃縮
    val enableAiSummary: Boolean = false,
    val geminiModel: String = "gemini-2.5-flash",

    // 6. 紀錄與更新
    val saveHistory: Boolean = true,
    val maxHistoryCount: Int = 100,
    val autoCheckUpdateOnLaunch: Boolean = true
)

@Serializable
data class EntityCard(
    val title: String,
    val originalName: String = "",
    val shortRole: String = "",
    val identityBadges: List<String> = emptyList(),
    val summary: String,
    val translatedSummary: String = "",
    val fullExtract: String = "",
    val thumbnailUrl: String? = null,
    val pageUrl: String = "",
    val sourceLabel: String = "維基百科",
    val languageCode: String = "zh-TW"
)

@Serializable
data class MentionSnippet(
    val articleTitle: String,
    val snippetText: String,
    val pageUrl: String,
    val sourceLabel: String = "相關條目提及"
)

@Serializable
data class DictionarySense(
    val partOfSpeech: String = "",
    val definition: String,
    val example: String = ""
)

@Serializable
data class DictionaryEntry(
    val word: String,
    val phonetic: String = "",
    val sourceLabel: String = "教育部萌典",
    val senses: List<DictionarySense> = emptyList()
)

@Serializable
data class LookUpResult(
    val rawQuery: String,
    val normalizedQuery: String,
    val categoryBadge: String = "",
    val oneLineExplanation: String = "",
    val primaryEntity: EntityCard? = null,
    val secondaryEntities: List<EntityCard> = emptyList(),
    val contextMentions: List<MentionSnippet> = emptyList(),
    val dictionaryEntry: DictionaryEntry? = null,
    val aiOverview: String? = null,
    val fetchedAtMillis: Long = System.currentTimeMillis()
) {
    val hasAnyContent: Boolean
        get() = oneLineExplanation.isNotBlank() ||
            primaryEntity != null ||
            secondaryEntities.isNotEmpty() ||
            contextMentions.isNotEmpty() ||
            dictionaryEntry != null ||
            !aiOverview.isNullOrBlank()

    val headlineTitle: String
        get() = primaryEntity?.title
            ?: dictionaryEntry?.word
            ?: secondaryEntities.firstOrNull()?.title
            ?: normalizedQuery

    val quickPreviewSubtitle: String
        get() = oneLineExplanation.takeIf { it.isNotBlank() }?.take(90)
            ?: primaryEntity?.shortRole?.takeIf { it.isNotBlank() }
            ?: primaryEntity?.summary?.lineSequence()?.firstOrNull()?.take(80)
            ?: dictionaryEntry?.senses?.firstOrNull()?.definition?.take(80)
            ?: contextMentions.firstOrNull()?.let { "提及於《${it.articleTitle}》：${it.snippetText.take(60)}" }
            ?: aiOverview?.take(80)
            ?: "點擊查看完整解釋"
}

@Serializable
data class HistoryRecord(
    val id: String,
    val query: String,
    val displayTitle: String,
    val subtitle: String,
    val thumbnailUrl: String? = null,
    val bookmarked: Boolean = false,
    val timestampMillis: Long = System.currentTimeMillis(),
    val cachedResult: LookUpResult? = null
)
