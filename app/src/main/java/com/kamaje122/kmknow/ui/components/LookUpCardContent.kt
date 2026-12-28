package com.kamaje122.kmknow.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Minimize
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.kamaje122.kmknow.engine.GoogleMapsClient
import com.kamaje122.kmknow.kmApp
import com.kamaje122.kmknow.model.AppSettings
import com.kamaje122.kmknow.model.DictionaryEntry
import com.kamaje122.kmknow.model.EntityCard
import com.kamaje122.kmknow.model.LookUpResult
import com.kamaje122.kmknow.model.MentionSnippet
import java.net.URLEncoder

sealed interface LookUpUiState {
    data class Loading(val query: String) : LookUpUiState
    data class Success(val result: LookUpResult) : LookUpUiState
    data class Error(val query: String, val message: String) : LookUpUiState
}

/**
 * 萬用「一句話精準解釋」＋百科／辭典／跨語翻譯小浮窗卡片：
 * 不論選取人名、專有名詞、科技縮寫、流行語、成語、外文單字或整句外文，
 * 第一眼直接用一句繁體中文精準告訴你它是什麼！
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LookUpCardContent(
    uiState: LookUpUiState,
    settings: AppSettings,
    isBookmarked: Boolean,
    isOverlayMode: Boolean = false,
    dragHeaderModifier: Modifier = Modifier,
    onSearchQuery: (String) -> Unit,
    onToggleBookmark: (LookUpResult) -> Unit,
    onSpeak: (String, String) -> Unit,
    onPinToOverlay: ((String, LookUpResult?) -> Unit)? = null,
    onMinimizeOverlay: (() -> Unit)? = null,
    onEditFocusChange: ((Boolean) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val fontMul = settings.fontScaleMode.multiplier
    var editingQuery by remember { mutableStateOf(false) }
    val currentQuery = when (uiState) {
        is LookUpUiState.Loading -> uiState.query
        is LookUpUiState.Success -> uiState.result.rawQuery
        is LookUpUiState.Error -> uiState.query
    }
    var draftQuery by remember(currentQuery) { mutableStateOf(currentQuery) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 570.dp),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp,
        shadowElevation = 18.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // ── 頂部拖曳把柄與標題工具列 ──
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(dragHeaderModifier)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
                )
                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = if (isOverlayMode) "KM Know 懸浮窗" else "KM Know 速解",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "「$currentQuery」",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (settings.showInlineSearchEdit) {
                        IconButton(
                            onClick = {
                                val next = !editingQuery
                                editingQuery = next
                                onEditFocusChange?.invoke(next)
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Edit,
                                contentDescription = "微調搜尋字詞",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (!isOverlayMode && onPinToOverlay != null) {
                        IconButton(
                            onClick = {
                                val res = (uiState as? LookUpUiState.Success)?.result
                                onPinToOverlay(currentQuery, res)
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Rounded.PictureInPictureAlt,
                                contentDescription = "切換為可拖曳上層懸浮窗",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    if (isOverlayMode && onMinimizeOverlay != null) {
                        IconButton(
                            onClick = onMinimizeOverlay,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Minimize,
                                contentDescription = "縮小為懸浮膠囊",
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "關閉浮窗",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                if (editingQuery) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = draftQuery,
                            onValueChange = { draftQuery = it },
                            singleLine = true,
                            placeholder = { Text("輸入任何字詞、縮寫、流行語或句子…") },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    if (draftQuery.isNotBlank()) {
                                        editingQuery = false
                                        onEditFocusChange?.invoke(false)
                                        onSearchQuery(draftQuery.trim())
                                    }
                                }
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (draftQuery.isNotBlank()) {
                                    editingQuery = false
                                    onEditFocusChange?.invoke(false)
                                    onSearchQuery(draftQuery.trim())
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // ── 內容主體（可捲動） ──
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (uiState) {
                    is LookUpUiState.Loading -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 3.dp)
                            Spacer(Modifier.width(14.dp))
                            Text(
                                text = "正在精準解析「${uiState.query.take(28)}」…",
                                fontSize = (15f * fontMul).sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    is LookUpUiState.Error -> {
                        Text(
                            text = "無法連線取得解釋：${uiState.message}",
                            color = MaterialTheme.colorScheme.error,
                            fontSize = (14f * fontMul).sp
                        )
                        QuickExternalSearchRow(query = uiState.query, selectedText = uiState.query, wikiUrl = null, settings = settings)
                    }

                    is LookUpUiState.Success -> {
                        val result = uiState.result

                        // 1. 置頂核心：「💡 一句話精準解釋」（無論人名、術語、縮寫、流行語、成語、外文單字或句子皆直接給出最直白的一句話！）
                        if (settings.showOneLineBanner && result.oneLineExplanation.isNotBlank()) {
                            OneLineHeroBanner(
                                headlineTitle = result.headlineTitle,
                                categoryBadge = result.categoryBadge,
                                oneLineText = result.oneLineExplanation,
                                fontMul = fontMul,
                                isBookmarked = isBookmarked,
                                showQuickActionsOnBanner = result.primaryEntity == null,
                                showTts = settings.showTtsButton,
                                onSpeak = {
                                    onSpeak("${result.headlineTitle}。${result.oneLineExplanation}", "zh-TW")
                                },
                                onToggleBookmark = { onToggleBookmark(result) },
                                onCopy = {
                                    copyToClipboard(
                                        context,
                                        result.headlineTitle,
                                        "${result.headlineTitle}：${result.oneLineExplanation}"
                                    )
                                }
                            )
                        }

                        // 2. 詳細百科／專有知識卡（人物、科技名詞、作品、地點、概念等）
                        if (result.primaryEntity != null) {
                            PrimaryEntitySection(
                                entity = result.primaryEntity,
                                settings = settings,
                                fontMul = fontMul,
                                isBookmarked = isBookmarked,
                                onToggleBookmark = { onToggleBookmark(result) },
                                onSpeak = {
                                    val speakBody = result.primaryEntity.translatedSummary
                                        .ifBlank { result.primaryEntity.summary }
                                    val speakLang = if (result.primaryEntity.translatedSummary.isNotBlank()) {
                                        "zh-TW"
                                    } else {
                                        result.primaryEntity.languageCode
                                    }
                                    onSpeak("${result.primaryEntity.title}。$speakBody", speakLang)
                                },
                                onCopy = {
                                    val body = result.oneLineExplanation.ifBlank { result.primaryEntity.summary }
                                    copyToClipboard(
                                        context,
                                        result.primaryEntity.title,
                                        "${result.primaryEntity.title}\n$body\n${result.primaryEntity.pageUrl}".trim()
                                    )
                                }
                            )
                        }

                        // 3. 萌典／繁中雙語詞典／英文音標辭典卡
                        if (result.dictionaryEntry != null) {
                            DictionarySection(
                                entry = result.dictionaryEntry,
                                fontMul = fontMul,
                                showTts = settings.showTtsButton,
                                onSpeak = {
                                    val hasCjk = Regex("[\\u4E00-\\u9FFF]").containsMatchIn(result.dictionaryEntry.word)
                                    onSpeak(result.dictionaryEntry.word, if (hasCjk) "zh-TW" else "en")
                                }
                            )
                        }

                        // 4. 次要跨語對照卡
                        result.secondaryEntities.forEach { sec ->
                            SecondaryEntityCard(
                                entity = sec,
                                fontMul = fontMul,
                                onLookUpTitle = { onSearchQuery(sec.title) }
                            )
                        }

                        // 5. 相關條目提及片段
                        if (result.contextMentions.isNotEmpty()) {
                            MentionsSection(
                                mentions = result.contextMentions,
                                fontMul = fontMul,
                                onSelectArticle = { title -> onSearchQuery(title) }
                            )
                        }

                        // 6. 底部快速延伸查詢列
                        QuickExternalSearchRow(
                            query = result.primaryEntity?.title ?: result.rawQuery,
                            selectedText = result.rawQuery,
                            wikiUrl = result.primaryEntity?.pageUrl?.takeIf { it.isNotBlank() },
                            settings = settings
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OneLineHeroBanner(
    headlineTitle: String,
    categoryBadge: String,
    oneLineText: String,
    fontMul: Float,
    isBookmarked: Boolean,
    showQuickActionsOnBanner: Boolean,
    showTts: Boolean,
    onSpeak: () -> Unit,
    onToggleBookmark: () -> Unit,
    onCopy: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "一句話精準解釋",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (categoryBadge.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                        shape = CircleShape
                    ) {
                        Text(
                            text = categoryBadge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Text(
                text = oneLineText,
                fontSize = (15.5f * fontMul).sp,
                lineHeight = (22.5f * fontMul).sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )

            if (showQuickActionsOnBanner) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (showTts) {
                        FilledTonalIconButton(onClick = onSpeak, modifier = Modifier.size(32.dp)) {
                            Icon(
                                Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = "朗讀解釋",
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                    FilledTonalIconButton(onClick = onToggleBookmark, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = "收藏",
                            tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    FilledTonalIconButton(onClick = onCopy, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Rounded.ContentCopy,
                            contentDescription = "複製解釋",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrimaryEntitySection(
    entity: EntityCard,
    settings: AppSettings,
    fontMul: Float,
    isBookmarked: Boolean,
    onToggleBookmark: () -> Unit,
    onSpeak: () -> Unit,
    onCopy: () -> Unit
) {
    var expanded by remember(entity.title) { mutableStateOf(false) }
    val displaySummary = entity.translatedSummary.ifBlank { entity.summary }
    val hasMoreExtract = entity.fullExtract.length > displaySummary.length + 30 ||
        entity.translatedSummary.isNotBlank()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = entity.sourceLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = entity.title,
                    fontSize = (20f * fontMul).sp,
                    lineHeight = (25f * fontMul).sp,
                    fontWeight = FontWeight.ExtraBold
                )
                if (entity.originalName.isNotBlank()) {
                    Text(
                        text = entity.originalName,
                        fontSize = (13f * fontMul).sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (settings.showThumbnails && !entity.thumbnailUrl.isNullOrBlank()) {
                Spacer(Modifier.width(12.dp))
                AsyncImage(
                    model = entity.thumbnailUrl,
                    contentDescription = entity.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 82.dp, height = 96.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
            }
        }

        if (settings.showIdentityBadges && entity.identityBadges.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                entity.identityBadges.forEach { badge ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = badge,
                            fontSize = (12.5f * fontMul).sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        val detailText = when {
            expanded && entity.translatedSummary.isNotBlank() ->
                "${entity.translatedSummary}\n\n【原文補充】\n${entity.fullExtract}"
            expanded -> entity.fullExtract
            else -> displaySummary
        }

        Text(
            text = detailText,
            fontSize = (14.5f * fontMul).sp,
            lineHeight = (22f * fontMul).sp,
            color = MaterialTheme.colorScheme.onSurface
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (settings.showTtsButton) {
                    FilledTonalIconButton(
                        onClick = onSpeak,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "朗讀介紹",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                FilledTonalIconButton(
                    onClick = onToggleBookmark,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = "收藏",
                        tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                FilledTonalIconButton(
                    onClick = onCopy,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "複製介紹", modifier = Modifier.size(17.dp))
                }
            }

            if (hasMoreExtract) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "收合詳細說明 ▴" else "展開詳細說明 ▾")
                }
            }
        }
    }
}

@Composable
private fun DictionarySection(
    entry: DictionaryEntry,
    fontMul: Float,
    showTts: Boolean,
    onSpeak: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.AutoMirrored.Rounded.MenuBook,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = entry.sourceLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (showTts) {
                    IconButton(onClick = onSpeak, modifier = Modifier.size(28.dp)) {
                        Icon(
                            Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "發音",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = entry.word,
                    fontSize = (18f * fontMul).sp,
                    fontWeight = FontWeight.ExtraBold
                )
                if (entry.phonetic.isNotBlank()) {
                    Text(
                        text = entry.phonetic,
                        fontSize = (13.5f * fontMul).sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            entry.senses.forEachIndexed { idx, sense ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "${idx + 1}. ",
                        fontWeight = FontWeight.Bold,
                        fontSize = (13.5f * fontMul).sp
                    )
                    Column {
                        val prefix = if (sense.partOfSpeech.isNotBlank()) "[${sense.partOfSpeech}] " else ""
                        Text(
                            text = "$prefix${sense.definition}",
                            fontSize = (14f * fontMul).sp,
                            lineHeight = (20f * fontMul).sp
                        )
                        if (sense.example.isNotBlank()) {
                            Text(
                                text = "例：${sense.example}",
                                fontSize = (12.5f * fontMul).sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SecondaryEntityCard(
    entity: EntityCard,
    fontMul: Float,
    onLookUpTitle: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onLookUpTitle() }
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "${entity.sourceLabel} 補充：${entity.title}",
                fontWeight = FontWeight.Bold,
                fontSize = (14f * fontMul).sp,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = entity.summary,
                fontSize = (13f * fontMul).sp,
                lineHeight = (19f * fontMul).sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MentionsSection(
    mentions: List<MentionSnippet>,
    fontMul: Float,
    onSelectArticle: (String) -> Unit
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        Text(
            text = "相關條目與上下文提及",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        mentions.forEach { m ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectArticle(m.articleTitle) }
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "《${m.articleTitle}》",
                            fontWeight = FontWeight.Bold,
                            fontSize = (13.5f * fontMul).sp,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { openExternalUrl(context, m.pageUrl) },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "開啟網頁",
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    Text(
                        text = m.snippetText,
                        fontSize = (13f * fontMul).sp,
                        lineHeight = (18.5f * fontMul).sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickExternalSearchRow(
    query: String,
    /** 地圖用原本選的字：百科標題會少掉分店或地區 */
    selectedText: String,
    wikiUrl: String?,
    settings: AppSettings
) {
    val context = LocalContext.current
    val encoded = remember(query) { URLEncoder.encode(query, "UTF-8") }
    val hasAny = (settings.showWikiAction && !wikiUrl.isNullOrBlank()) ||
        settings.showGoogleAction || settings.showMapsAction || settings.showNewsAction || settings.showYoutubeAction

    if (!hasAny) return

    // 按了才查 Google 地圖；沒有金鑰就直接打開地圖 App
    val mapsKey by context.kmApp.repository.mapsApiKey.collectAsState()
    var showPlace by remember(selectedText) { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (settings.showWikiAction && !wikiUrl.isNullOrBlank()) {
                AssistChip(
                    onClick = { openExternalUrl(context, wikiUrl) },
                    label = { Text("📖 維基全文") }
                )
            }
            if (settings.showGoogleAction) {
                AssistChip(
                    onClick = { openExternalUrl(context, "https://www.google.com/search?q=$encoded") },
                    label = { Text("🔍 Google 搜尋") }
                )
            }
            if (settings.showMapsAction) {
                AssistChip(
                    onClick = {
                        if (mapsKey.isBlank()) openExternalUrl(context, GoogleMapsClient.searchUrl(selectedText))
                        else showPlace = !showPlace
                    },
                    label = { Text("📍 Google 地圖") }
                )
            }
            if (settings.showNewsAction) {
                AssistChip(
                    onClick = { openExternalUrl(context, "https://www.google.com/search?q=$encoded&tbm=nws") },
                    label = { Text("📰 新聞動態") }
                )
            }
            if (settings.showYoutubeAction) {
                AssistChip(
                    onClick = { openExternalUrl(context, "https://www.youtube.com/results?search_query=$encoded") },
                    label = { Text("▶️ YouTube") }
                )
            }
        }
        if (showPlace && settings.showMapsAction && mapsKey.isNotBlank()) {
            PlaceInfoSection(query = selectedText, apiKey = mapsKey, fontMul = settings.fontScaleMode.multiplier)
        }
    }
}

internal fun openExternalUrl(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

internal fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(ClipboardManager::class.java)
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "已複製「$label」解釋", Toast.LENGTH_SHORT).show()
}
