package com.kamaje122.kmknow.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPasteSearch
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kamaje122.kmknow.engine.PermissionHelper
import com.kamaje122.kmknow.model.HistoryRecord
import com.kamaje122.kmknow.ui.MainViewModel
import com.kamaje122.kmknow.ui.components.OtaUpdateCard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SAMPLE_TRY_TERMS = listOf(
    "約翰．李斯",
    "法蘭西絲卡．嘉蒂納 (Francesca Gardiner)",
    "鄧不利多",
    "撲朔迷離",
    "ephemeral"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onNavigateToSettings: () -> Unit
) {
    val context = LocalContext.current
    val historyItems by viewModel.filteredHistory.collectAsState()
    val filterQuery by viewModel.historySearchQuery.collectAsState()
    val onlyBookmarks by viewModel.onlyBookmarksFilter.collectAsState()
    val otaState by viewModel.otaState.collectAsState()

    var directInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 0. 若 GitHub 有新版本，首頁頂部自動提示一鍵下載更新
        item {
            OtaUpdateCard(
                currentVersionLabel = viewModel.currentVersionLabel,
                otaState = otaState,
                onCheckUpdate = { viewModel.checkLatestUpdate() },
                onDownloadUpdate = { viewModel.downloadAndInstallUpdate(it) },
                onInstallApk = { viewModel.installDownloadedApk(it) },
                compactBannerOnly = true
            )
        }

        // 1. 選字查詢教學與一鍵實測體驗卡
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.TouchApp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "選取文字 → 秒彈小浮窗告訴你他是誰",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "類 Apple「查詢 (Look Up)」體驗・免切換畫面",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = "在 Chrome、LINE、新聞或任何 App 反白選取人名或詞彙 → 點選浮動工具列上的「KM Know」（若工具列較擠請點右側 ⋮ → KM Know），就會直接在原畫面上彈出小浮窗介紹！",
                        style = MaterialTheme.typography.bodyMedium
                    )

                    Text(
                        text = "👇 點擊下方範例直接體驗小浮窗（含少選一字與中英括號容錯）：",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SAMPLE_TRY_TERMS.forEach { sample ->
                            AssistChip(
                                onClick = { viewModel.openLookUpPopup(sample) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                label = { Text(sample) }
                            )
                        }
                    }
                }
            }
        }

        // 2. 主動輸入或查剪貼簿快速欄
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "直接輸入或查詢剪貼簿",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = directInput,
                            onValueChange = { directInput = it },
                            singleLine = true,
                            placeholder = { Text("輸入人名、影集、成語或單字…") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (directInput.isNotEmpty()) {
                                    IconButton(onClick = { directInput = "" }) {
                                        Icon(Icons.Rounded.Clear, contentDescription = "清除")
                                    }
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    if (directInput.isNotBlank()) {
                                        viewModel.openLookUpPopup(directInput)
                                    }
                                }
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (directInput.isNotBlank()) {
                                    viewModel.openLookUpPopup(directInput)
                                }
                            }
                        ) {
                            Text("查詢")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                val clip = PermissionHelper.readClipboardText(context)
                                if (!clip.isNullOrBlank()) {
                                    viewModel.openLookUpPopup(clip)
                                } else {
                                    Toast.makeText(context, "剪貼簿目前沒有文字", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) {
                            Icon(
                                Icons.Rounded.ContentPasteSearch,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("查詢目前剪貼簿文字")
                        }

                        FilledTonalButton(onClick = onNavigateToSettings) {
                            Text("⚙️ 全功能設定總覽")
                        }
                    }
                }
            }
        }

        // 3. 收藏與最近查詢紀錄標題 + 篩選
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "查詢紀錄與收藏 (${historyItems.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = !onlyBookmarks,
                            onClick = { viewModel.onlyBookmarksFilter.value = false },
                            label = { Text("全部") }
                        )
                        FilterChip(
                            selected = onlyBookmarks,
                            onClick = { viewModel.onlyBookmarksFilter.value = true },
                            label = { Text("⭐ 已收藏") }
                        )
                    }
                }

                OutlinedTextField(
                    value = filterQuery,
                    onValueChange = { viewModel.historySearchQuery.value = it },
                    singleLine = true,
                    placeholder = { Text("篩選曾查過的人物或詞條…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (filterQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.historySearchQuery.value = "" }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "清除")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (historyItems.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Text(
                        text = if (onlyBookmarks) {
                            "目前還沒有收藏的人物或詞條。在小浮窗點擊書籤圖示即可收藏！"
                        } else {
                            "目前還沒有查詢紀錄。點擊上方體驗膠囊，或在瀏覽網頁時反白選取文字點「KM Know」試試看！"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(historyItems, key = { it.id }) { item ->
                HistoryItemCard(
                    record = item,
                    onOpen = { viewModel.openLookUpPopup(item.query) },
                    onToggleBookmark = { viewModel.toggleBookmark(item.id) },
                    onDelete = { viewModel.deleteHistoryItem(item.id) }
                )
            }
        }

        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun HistoryItemCard(
    record: HistoryRecord,
    onOpen: () -> Unit,
    onToggleBookmark: () -> Unit,
    onDelete: () -> Unit
) {
    val timeStr = remember(record.timestampMillis) {
        SimpleDateFormat("MM/dd HH:mm", Locale.TAIWAN).format(Date(record.timestampMillis))
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!record.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = record.thumbnailUrl,
                    contentDescription = record.displayTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
                Spacer(Modifier.width(12.dp))
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = record.displayTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (record.query != record.displayTitle) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "（選字：${record.query}）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = record.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = timeStr,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            IconButton(onClick = onToggleBookmark) {
                Icon(
                    imageVector = if (record.bookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = "收藏",
                    tint = if (record.bookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = "刪除",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
