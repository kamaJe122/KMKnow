package com.kamaje122.kmknow.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kamaje122.kmknow.engine.PermissionHelper
import com.kamaje122.kmknow.kmApp
import com.kamaje122.kmknow.model.AppSettings
import com.kamaje122.kmknow.model.HistoryRecord
import com.kamaje122.kmknow.service.FloatingLookUpService
import com.kamaje122.kmknow.update.AppUpdater
import com.kamaje122.kmknow.update.OtaReleaseInfo
import com.kamaje122.kmknow.update.OtaState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class PermissionSnapshot(
    val overlayGranted: Boolean = false,
    val installPackagesGranted: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repo = application.kmApp.repository

    val settings: StateFlow<AppSettings> = repo.settings
    val allHistory: StateFlow<List<HistoryRecord>> = repo.history
    val hasGeminiKey: StateFlow<Boolean> = repo.hasApiKey
    val mapsApiKey: StateFlow<String> = repo.mapsApiKey

    val historySearchQuery = MutableStateFlow("")
    val onlyBookmarksFilter = MutableStateFlow(false)

    val filteredHistory: StateFlow<List<HistoryRecord>> = combine(
        repo.history,
        historySearchQuery,
        onlyBookmarksFilter
    ) { list, q, onlySaved ->
        val trimmed = q.trim().lowercase()
        list.filter { item ->
            (!onlySaved || item.bookmarked) &&
                (trimmed.isEmpty() ||
                    item.displayTitle.lowercase().contains(trimmed) ||
                    item.query.lowercase().contains(trimmed) ||
                    item.subtitle.lowercase().contains(trimmed))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _permissions = MutableStateFlow(readPermissions())
    val permissions: StateFlow<PermissionSnapshot> = _permissions.asStateFlow()

    private val _otaState = MutableStateFlow<OtaState>(OtaState.Idle)
    val otaState: StateFlow<OtaState> = _otaState.asStateFlow()

    val currentVersionLabel: String =
        "v${AppUpdater.currentVersionName(appContext)} (build ${AppUpdater.currentVersionCode(appContext)})"

    init {
        if (repo.settings.value.autoCheckUpdateOnLaunch) {
            checkLatestUpdate(silentIfNoRelease = true)
        }
    }

    fun refreshPermissions() {
        _permissions.value = readPermissions()
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        repo.updateSettings(transform)
    }

    fun setProcessTextMenuEnabled(enabled: Boolean) {
        PermissionHelper.setProcessTextAliasEnabled(appContext, enabled)
        repo.updateSettings { it.copy(enableProcessTextMenu = enabled) }
    }

    fun setShareMenuEnabled(enabled: Boolean) {
        PermissionHelper.setShareAliasEnabled(appContext, enabled)
        repo.updateSettings { it.copy(enableShareMenu = enabled) }
    }

    fun getGeminiApiKey(): String = repo.getGeminiApiKey()

    fun saveGeminiApiKey(key: String) {
        repo.setGeminiApiKey(key)
    }

    fun saveMapsApiKey(key: String) {
        repo.setMapsApiKey(key)
    }

    fun openLookUpPopup(query: String) {
        val clean = query.trim()
        if (clean.isBlank()) return
        val s = repo.settings.value
        if (s.preferTrueOverlayWindow && PermissionHelper.canDrawOverlays(appContext)) {
            FloatingLookUpService.show(appContext, clean)
        } else {
            appContext.startActivity(LookUpPopupActivity.createDirectIntent(appContext, clean))
        }
    }

    fun toggleBookmark(recordId: String) {
        repo.toggleBookmark(recordId)
    }

    fun deleteHistoryItem(recordId: String) {
        repo.deleteHistoryItem(recordId)
    }

    fun clearHistory(keepBookmarks: Boolean) {
        repo.clearHistory(keepBookmarks = keepBookmarks)
    }

    fun checkLatestUpdate(silentIfNoRelease: Boolean = false) {
        viewModelScope.launch {
            _otaState.value = OtaState.Checking
            AppUpdater.checkLatestRelease(appContext)
                .onSuccess { info ->
                    _otaState.value = OtaState.Checked(info)
                }
                .onFailure { err ->
                    _otaState.value = if (silentIfNoRelease) {
                        OtaState.Idle
                    } else {
                        OtaState.Error(err.message ?: "檢查更新失敗")
                    }
                }
        }
    }

    fun downloadAndInstallUpdate(info: OtaReleaseInfo) {
        viewModelScope.launch {
            _otaState.value = OtaState.Downloading(info, 0)
            AppUpdater.downloadUpdateApk(appContext, info) { pct ->
                _otaState.value = OtaState.Downloading(info, pct)
            }.onSuccess { apkFile ->
                _otaState.value = OtaState.ReadyToInstall(info, apkFile)
                AppUpdater.installOrRequestPermission(appContext, apkFile)
            }.onFailure { err ->
                _otaState.value = OtaState.Error(err.message ?: "下載更新檔失敗")
            }
        }
    }

    fun installDownloadedApk(apkFile: File) {
        AppUpdater.installOrRequestPermission(appContext, apkFile)
    }

    private fun readPermissions(): PermissionSnapshot = PermissionSnapshot(
        overlayGranted = PermissionHelper.canDrawOverlays(appContext),
        installPackagesGranted = PermissionHelper.canInstallUnknownApps(appContext)
    )
}
