package com.kamaje122.kmknow.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.net.Uri
import androidx.core.content.FileProvider
import com.kamaje122.kmknow.BuildConfig
import com.kamaje122.kmknow.engine.PermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.regex.Pattern

data class OtaReleaseInfo(
    val tagName: String,
    val cleanVersion: String,
    val remoteVersionCode: Int,
    val title: String,
    val changelog: String,
    val apkDownloadUrl: String,
    val htmlPageUrl: String,
    val sizeBytes: Long,
    val hasNewerUpdate: Boolean
)

sealed interface OtaState {
    data object Idle : OtaState
    data object Checking : OtaState
    data class Checked(val info: OtaReleaseInfo) : OtaState
    data class Downloading(val info: OtaReleaseInfo, val progressPercent: Int) : OtaState
    data class ReadyToInstall(val info: OtaReleaseInfo, val apkFile: File) : OtaState
    data class Error(val message: String) : OtaState
}

/**
 * 內建 GitHub Releases (kamaJe122/KMKnow) 一鍵檢查、進度下載與覆蓋安裝更新引擎。
 * 同時相容 v1.0.<build>、v<ver>-b<build> 與 [build:<N>] 版本標記格式。
 */
object AppUpdater {

    const val GITHUB_REPO = BuildConfig.GITHUB_REPO
    const val RELEASES_PAGE_URL = "https://github.com/$GITHUB_REPO/releases"
    const val RELEASES_LATEST_PAGE_URL = "https://github.com/$GITHUB_REPO/releases/latest"

    private val BUILD_TAG_REGEX = Pattern.compile("-b(\\d+)$")
    private val BUILD_NOTE_REGEX = Pattern.compile("\\[build:(\\d+)]")
    private val V1_DOT_PATCH_REGEX = Pattern.compile("^v?1\\.0\\.(\\d+)$")

    fun currentVersionCode(context: Context): Int = runCatching {
        val info: PackageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        info.longVersionCode.toInt()
    }.getOrDefault(BuildConfig.VERSION_CODE)

    fun currentVersionName(context: Context): String = runCatching {
        val info: PackageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        info.versionName ?: BuildConfig.VERSION_NAME
    }.getOrDefault(BuildConfig.VERSION_NAME)

    suspend fun checkLatestRelease(context: Context): Result<OtaReleaseInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val apiUrl = "https://api.github.com/repos/$GITHUB_REPO/releases/latest?t=${System.currentTimeMillis()}"
                val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    useCaches = false
                    connectTimeout = 12_000
                    readTimeout = 12_000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("Cache-Control", "no-cache")
                    setRequestProperty("User-Agent", "KMKnow-Android-OTA")
                }
                try {
                    when (val code = conn.responseCode) {
                        in 200..299 -> {
                            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                            parseReleaseJson(
                                jsonText = body,
                                localVersionCode = currentVersionCode(context),
                                localVersionName = currentVersionName(context)
                            )
                        }
                        404 -> error("GitHub 目前尚無已發佈的 Release 版本")
                        else -> error("無法連線至 GitHub 更新伺服器 (HTTP $code)")
                    }
                } finally {
                    conn.disconnect()
                }
            }
        }

    fun parseReleaseJson(
        jsonText: String,
        localVersionCode: Int,
        localVersionName: String
    ): OtaReleaseInfo {
        val json = JSONObject(jsonText)
        val tagName = json.optString("tag_name", "").trim()
        val title = json.optString("name", tagName).ifBlank { tagName }
        val changelog = json.optString("body", "").trim()
        val htmlUrl = json.optString("html_url", RELEASES_LATEST_PAGE_URL).ifBlank { RELEASES_LATEST_PAGE_URL }
        val assets = json.optJSONArray("assets")

        var apkUrl = ""
        var apkSize = 0L
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val assetName = asset.optString("name", "")
                if (assetName.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.optString("browser_download_url", "")
                    apkSize = asset.optLong("size", 0L)
                    break
                }
            }
        }

        if (apkUrl.isBlank()) {
            error("最新 Release ($tagName) 中尚未包含可下載的 .apk 安裝檔")
        }

        val cleanVersion = tagName
            .removePrefix("v")
            .removePrefix("V")
            .replace(Regex("-b\\d+$"), "")

        val remoteCode = parseRemoteVersionCode(tagName, changelog)
        val hasNewer = when {
            remoteCode > 0 -> remoteCode > localVersionCode
            else -> isSemVerNewer(cleanVersion, localVersionName)
        }

        return OtaReleaseInfo(
            tagName = tagName,
            cleanVersion = cleanVersion,
            remoteVersionCode = remoteCode,
            title = title,
            changelog = changelog,
            apkDownloadUrl = apkUrl,
            htmlPageUrl = htmlUrl,
            sizeBytes = apkSize,
            hasNewerUpdate = hasNewer
        )
    }

    suspend fun downloadUpdateApk(
        context: Context,
        info: OtaReleaseInfo,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "ota_updates").apply { mkdirs() }
            val tempFile = File(dir, "KM-Know-update.apk.part")
            val destFile = File(dir, "KM-Know-${info.cleanVersion}.apk")
            if (tempFile.exists()) tempFile.delete()

            var conn = (URL(info.apkDownloadUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "KMKnow-Android-OTA")
            }

            try {
                var redirects = 0
                while (conn.responseCode in 300..399 && redirects < 6) {
                    val nextUrl = conn.getHeaderField("Location") ?: break
                    conn.disconnect()
                    conn = (URL(nextUrl).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = true
                        connectTimeout = 15_000
                        readTimeout = 30_000
                        setRequestProperty("User-Agent", "KMKnow-Android-OTA")
                    }
                    redirects++
                }

                val code = conn.responseCode
                if (code !in 200..299) {
                    error("下載 APK 失敗 (HTTP $code)")
                }

                val totalBytes = conn.contentLengthLong.takeIf { it > 0 } ?: info.sizeBytes
                var downloaded = 0L
                var lastReportedPct = -1

                conn.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0) {
                                val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                if (pct != lastReportedPct) {
                                    lastReportedPct = pct
                                    onProgress(pct)
                                }
                            }
                        }
                        output.flush()
                    }
                }

                if (destFile.exists()) destFile.delete()
                if (!tempFile.renameTo(destFile)) {
                    tempFile.copyTo(destFile, overwrite = true)
                    tempFile.delete()
                }
                onProgress(100)
                destFile
            } finally {
                conn.disconnect()
            }
        }
    }

    fun installOrRequestPermission(context: Context, apkFile: File): Result<Boolean> = runCatching {
        if (!PermissionHelper.canInstallUnknownApps(context)) {
            PermissionHelper.openInstallUnknownAppsSettings(context)
            false
        } else {
            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.apkprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
            true
        }
    }

    fun openGithubReleasesInBrowser(context: Context) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES_PAGE_URL)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun parseRemoteVersionCode(tagName: String, body: String): Int {
        val mTag = BUILD_TAG_REGEX.matcher(tagName)
        if (mTag.find()) {
            mTag.group(1)?.toIntOrNull()?.let { return it }
        }
        val mNote = BUILD_NOTE_REGEX.matcher(body)
        if (mNote.find()) {
            mNote.group(1)?.toIntOrNull()?.let { return it }
        }
        val cleanTag = tagName.replace(Regex("-b\\d+$"), "")
        val mPatch = V1_DOT_PATCH_REGEX.matcher(cleanTag)
        if (mPatch.find()) {
            mPatch.group(1)?.toIntOrNull()?.let { return it }
        }
        return -1
    }

    fun isSemVerNewer(remote: String, local: String): Boolean {
        val rParts = remote.split(".").map { it.toIntOrNull() ?: 0 }
        val lParts = local.split(".").map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val rv = rParts.getOrElse(i) { 0 }
            val lv = lParts.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }
}
