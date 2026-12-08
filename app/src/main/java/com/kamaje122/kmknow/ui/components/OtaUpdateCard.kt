package com.kamaje122.kmknow.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.kamaje122.kmknow.engine.PermissionHelper
import com.kamaje122.kmknow.ui.theme.KmEmerald
import com.kamaje122.kmknow.update.AppUpdater
import com.kamaje122.kmknow.update.OtaReleaseInfo
import com.kamaje122.kmknow.update.OtaState
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OtaUpdateCard(
    currentVersionLabel: String,
    otaState: OtaState,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: (OtaReleaseInfo) -> Unit,
    onInstallApk: (File) -> Unit,
    compactBannerOnly: Boolean = false
) {
    val context = LocalContext.current
    var canInstall by remember { mutableStateOf(PermissionHelper.canInstallUnknownApps(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        canInstall = PermissionHelper.canInstallUnknownApps(context)
    }

    val hasNew = (otaState as? OtaState.Checked)?.info?.hasNewerUpdate == true ||
        otaState is OtaState.Downloading ||
        otaState is OtaState.ReadyToInstall

    if (compactBannerOnly && !hasNew) return

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (hasNew) {
                KmEmerald.copy(alpha = 0.16f)
            } else {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.SystemUpdateAlt,
                    contentDescription = null,
                    tint = if (hasNew) KmEmerald else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hasNew) "🆕 發現新版本可一鍵安裝更新" else "App 內建線上直接下載更新",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "目前版本：$currentVersionLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            when (otaState) {
                OtaState.Idle -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onCheckUpdate) {
                            Text("🔍 檢查並下載最新 APK")
                        }
                        OutlinedButton(onClick = { AppUpdater.openGithubReleasesInBrowser(context) }) {
                            Icon(
                                Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("GitHub 下載頁")
                        }
                    }
                }

                OtaState.Checking -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("正在向 GitHub Releases 檢查最新版本…")
                    }
                }

                is OtaState.Checked -> {
                    val info = otaState.info
                    if (info.hasNewerUpdate) {
                        Text(
                            text = "最新版本：v${info.cleanVersion}" +
                                if (info.sizeBytes > 0) "（${formatMegabytes(info.sizeBytes)}）" else "",
                            fontWeight = FontWeight.Bold
                        )
                        if (info.changelog.isNotBlank() && !compactBannerOnly) {
                            Text(
                                text = info.changelog.take(360),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onDownloadUpdate(info) }) {
                                Text("⬇️ 直接下載並安裝 v${info.cleanVersion}")
                            }
                            OutlinedButton(onClick = { AppUpdater.openGithubReleasesInBrowser(context) }) {
                                Text("GitHub 下載頁")
                            }
                        }
                    } else {
                        Text(
                            text = "✅ 目前已是最新版本（GitHub 最新發佈：v${info.cleanVersion}）",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onCheckUpdate) {
                                Text("🔄 重新檢查")
                            }
                            OutlinedButton(onClick = { onDownloadUpdate(info) }) {
                                Text("⬇️ 重新下載覆蓋安裝")
                            }
                            OutlinedButton(onClick = { AppUpdater.openGithubReleasesInBrowser(context) }) {
                                Text("GitHub 頁面")
                            }
                        }
                    }
                }

                is OtaState.Downloading -> {
                    Text(
                        text = "正在下載 KM Know v${otaState.info.cleanVersion}… ${otaState.progressPercent}%",
                        fontWeight = FontWeight.SemiBold
                    )
                    LinearProgressIndicator(
                        progress = { (otaState.progressPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                is OtaState.ReadyToInstall -> {
                    Text(
                        text = "📦 v${otaState.info.cleanVersion} 安裝檔已下載完成！",
                        fontWeight = FontWeight.Bold
                    )
                    if (!canInstall) {
                        Text(
                            text = "💡 首次更新請允許「安裝不明應用程式」權限，點擊下方按鈕開啟後返回，再點一次即可直接覆蓋安裝。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(onClick = { onInstallApk(otaState.apkFile) }) {
                        Text(if (canInstall) "📲 立即安裝更新" else "🔐 前往允許安裝權限並升級")
                    }
                }

                is OtaState.Error -> {
                    Text(
                        text = "⚠️ ${otaState.message}",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onCheckUpdate) { Text("🔁 重試檢查") }
                        OutlinedButton(onClick = { AppUpdater.openGithubReleasesInBrowser(context) }) {
                            Text("開啟 GitHub 下載頁")
                        }
                    }
                }
            }
        }
    }
}

private fun formatMegabytes(bytes: Long): String =
    String.format("%.1f MB", bytes.toDouble() / (1024.0 * 1024.0))
