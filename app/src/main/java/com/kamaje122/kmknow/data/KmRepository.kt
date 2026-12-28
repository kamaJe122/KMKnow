package com.kamaje122.kmknow.data

import android.content.Context
import com.kamaje122.kmknow.model.AppSettings
import com.kamaje122.kmknow.model.HistoryRecord
import com.kamaje122.kmknow.model.LookUpResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class KmRepository(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _history = MutableStateFlow(loadHistory())
    val history: StateFlow<List<HistoryRecord>> = _history.asStateFlow()

    private val _hasApiKey = MutableStateFlow(getGeminiApiKey().isNotBlank())
    val hasApiKey: StateFlow<Boolean> = _hasApiKey.asStateFlow()

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit().putString(KEY_SETTINGS, json.encodeToString(next)).apply()
    }

    fun getGeminiApiKey(): String = prefs.getString(KEY_GEMINI_API_KEY, "")?.trim().orEmpty()

    fun setGeminiApiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        prefs.edit().putString(KEY_GEMINI_API_KEY, trimmed).apply()
        _hasApiKey.value = trimmed.isNotBlank()
    }

    /** 不放進手機的雲端備份，金鑰只留在這支手機 */
    private val mapsKeyFile = File(context.applicationContext.noBackupFilesDir, "google_maps_key")
    private val _mapsApiKey = MutableStateFlow(runCatching { mapsKeyFile.readText() }.getOrDefault(""))

    /** 使用者自己的 Google 地圖金鑰；空的 = 沒有設定 */
    val mapsApiKey: StateFlow<String> = _mapsApiKey.asStateFlow()

    fun setMapsApiKey(apiKey: String) {
        val clean = apiKey.filterNot { it.isWhitespace() }
        if (clean.isEmpty()) mapsKeyFile.delete() else mapsKeyFile.writeText(clean)
        _mapsApiKey.value = clean
    }

    fun recordLookUp(result: LookUpResult) {
        val currentSettings = _settings.value
        val existingList = _history.value
        val normalizedKey = result.normalizedQuery.lowercase()

        val matchedExisting = existingList.firstOrNull {
            it.query.trim().lowercase() == normalizedKey ||
                it.displayTitle.trim().lowercase() == result.headlineTitle.trim().lowercase()
        }

        if (!currentSettings.saveHistory && matchedExisting?.bookmarked != true) {
            return
        }

        val updatedRecord = HistoryRecord(
            id = matchedExisting?.id ?: UUID.randomUUID().toString(),
            query = result.rawQuery.trim(),
            displayTitle = result.headlineTitle,
            subtitle = result.quickPreviewSubtitle,
            thumbnailUrl = result.primaryEntity?.thumbnailUrl ?: matchedExisting?.thumbnailUrl,
            bookmarked = matchedExisting?.bookmarked ?: false,
            timestampMillis = System.currentTimeMillis(),
            cachedResult = result
        )

        val remaining = existingList.filterNot { it.id == updatedRecord.id }
        val combined = listOf(updatedRecord) + remaining

        // 保留所有已收藏項目 + 上限內的最近查詢紀錄
        val bookmarked = combined.filter { it.bookmarked }
        val nonBookmarked = combined.filterNot { it.bookmarked }.take(currentSettings.maxHistoryCount)
        val finalRecords = (bookmarked + nonBookmarked).sortedByDescending { it.timestampMillis }

        saveHistoryList(finalRecords)
    }

    fun toggleBookmark(recordId: String) {
        val updated = _history.value.map {
            if (it.id == recordId) it.copy(bookmarked = !it.bookmarked) else it
        }
        saveHistoryList(updated)
    }

    fun toggleBookmarkForResult(result: LookUpResult): Boolean {
        val normalizedKey = result.normalizedQuery.lowercase()
        val existing = _history.value.firstOrNull {
            it.query.trim().lowercase() == normalizedKey ||
                it.displayTitle.trim().lowercase() == result.headlineTitle.trim().lowercase()
        }
        return if (existing != null) {
            val nextState = !existing.bookmarked
            val updated = _history.value.map {
                if (it.id == existing.id) it.copy(bookmarked = nextState, cachedResult = result) else it
            }
            saveHistoryList(updated)
            nextState
        } else {
            val newRec = HistoryRecord(
                id = UUID.randomUUID().toString(),
                query = result.rawQuery.trim(),
                displayTitle = result.headlineTitle,
                subtitle = result.quickPreviewSubtitle,
                thumbnailUrl = result.primaryEntity?.thumbnailUrl,
                bookmarked = true,
                timestampMillis = System.currentTimeMillis(),
                cachedResult = result
            )
            saveHistoryList(listOf(newRec) + _history.value)
            true
        }
    }

    fun isResultBookmarked(result: LookUpResult?): Boolean {
        if (result == null) return false
        val normalizedKey = result.normalizedQuery.lowercase()
        return _history.value.any {
            it.bookmarked && (
                it.query.trim().lowercase() == normalizedKey ||
                    it.displayTitle.trim().lowercase() == result.headlineTitle.trim().lowercase()
                )
        }
    }

    fun findCachedResult(query: String): LookUpResult? {
        val key = query.trim().lowercase()
        return _history.value.firstOrNull {
            it.query.trim().lowercase() == key || it.displayTitle.trim().lowercase() == key
        }?.cachedResult
    }

    fun deleteHistoryItem(recordId: String) {
        saveHistoryList(_history.value.filterNot { it.id == recordId })
    }

    fun clearHistory(keepBookmarks: Boolean = true) {
        val next = if (keepBookmarks) _history.value.filter { it.bookmarked } else emptyList()
        saveHistoryList(next)
    }

    private fun loadSettings(): AppSettings {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return AppSettings()
        return runCatching { json.decodeFromString<AppSettings>(raw) }.getOrDefault(AppSettings())
    }

    private fun loadHistory(): List<HistoryRecord> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<HistoryRecord>>(raw) }.getOrDefault(emptyList())
    }

    private fun saveHistoryList(list: List<HistoryRecord>) {
        _history.value = list
        prefs.edit().putString(KEY_HISTORY, json.encodeToString(list)).apply()
    }

    companion object {
        private const val PREFS_NAME = "km_know_prefs"
        private const val KEY_SETTINGS = "app_settings_v1"
        private const val KEY_HISTORY = "lookup_history_v1"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key_v1"
    }
}
