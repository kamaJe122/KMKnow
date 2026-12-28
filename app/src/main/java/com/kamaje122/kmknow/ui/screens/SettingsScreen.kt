package com.kamaje122.kmknow.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.kamaje122.kmknow.BuildConfig
import com.kamaje122.kmknow.engine.GoogleMapsClient
import com.kamaje122.kmknow.engine.PermissionHelper
import com.kamaje122.kmknow.model.FontScaleMode
import com.kamaje122.kmknow.model.PopupPosition
import com.kamaje122.kmknow.model.ThemeMode
import com.kamaje122.kmknow.permission.AppPermissions
import com.kamaje122.kmknow.ui.MainViewModel
import com.kamaje122.kmknow.ui.components.OtaUpdateCard
import com.kamaje122.kmknow.ui.theme.KmAmber
import com.kamaje122.kmknow.ui.theme.KmEmerald
import com.kamaje122.kmknow.update.AppUpdater
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 整理過的全功能設定選單（v1.1 更新版）：
 * 1. 最上方「快速分類跳轉列」＋「📋 全功能與設定狀態總覽表」一次看完全部萬用查詢、一句話解釋、浮窗與更新狀態
 * 2. 下方單頁完整展開所有設定分區，不藏任何深層子選單
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val s by viewModel.settings.collectAsState()
    val perms by viewModel.permissions.collectAsState()
    val history by viewModel.allHistory.collectAsState()
    val hasGeminiKey by viewModel.hasGeminiKey.collectAsState()
    val mapsKey by viewModel.mapsApiKey.collectAsState()
    val otaState by viewModel.otaState.collectAsState()

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    var showApiKeyDialog by remember { mutableStateOf(false) }
    var showMapsKeyDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
    }

    val bookmarkCount = remember(history) { history.count { it.bookmarked } }

    val quickJumpSections = remember {
        listOf(
            "📋 狀態總覽表" to 1,
            "🎯 觸發選單" to 2,
            "🪟 浮窗外觀" to 3,
            "💡 一句話萬用知識庫" to 4,
            "✨ AI 進階濃縮" to 5,
            "🔐 權限" to 6,
            "🔄 內建更新" to 7,
            "🗂️ 資料與關於" to 8
        )
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ── 頂部快速分類導覽列 ──
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "全功能設定選單導覽（單頁完整總覽・點分類可快速跳轉）",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        quickJumpSections.forEach { (label, targetIdx) ->
                            AssistChip(
                                onClick = {
                                    scope.launch { listState.animateScrollToItem(targetIdx) }
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        // ── 0. 📋 功能與設定狀態總覽表（同步更新萬用查詢＋一句話精準解釋全項目） ──
        item {
            SettingsSectionCard(
                title = "📋 功能與設定狀態總覽表",
                subtitle = "一次檢視 KM Know 全部功能、一句話精準解釋引擎、萬用知識來源、浮窗樣式與授權狀態"
            ) {
                OverviewStatusRow("💡", "置頂「一句話精準解釋」", if (s.showOneLineBanner) "🟢 已開啟（全類型自動濃縮）" else "⚪ 已隱藏")
                OverviewStatusRow("✂️", "選取文字選單（KM Know）", if (s.enableProcessTextMenu) "🟢 已啟用（免權限）" else "⚪ 已停用")
                OverviewStatusRow("📤", "分享選單查詢（KM Know 查詢）", if (s.enableShareMenu) "🟢 已啟用" else "⚪ 已停用")
                OverviewStatusRow("🪟", "小浮窗顯示模式", if (s.preferTrueOverlayWindow && perms.overlayGranted) "🟢 可拖曳上層懸浮窗" else "🟢 半透明快速小浮窗")
                OverviewStatusRow("📍", "小浮窗預設位置", s.popupPosition.label.substringBefore("（"))
                OverviewStatusRow("🎨", "外觀主題 ／ 字級", "${s.themeMode.label} ／ ${s.fontScaleMode.label.substringBefore("（")}")
                OverviewStatusRow("🌐", "萬用速查（流行語／科技財經／Wikidata）", if (s.enableWikidataAndSlang) "🟢 開啟" else "⚪ 關閉")
                OverviewStatusRow("🔤", "外文單字／整句自動繁中翻譯解釋", if (s.enableAutoTranslateForeign) "🟢 開啟" else "⚪ 關閉")
                OverviewStatusRow("🇹🇼", "繁中維基 ／ 英文維基跨語翻譯補齊", "${if (s.enableZhWikipedia) "🟢 繁中" else "⚪ 繁中"}・${if (s.enableEnWikiFallback) "🟢 跨語" else "⚪ 跨語"}")
                OverviewStatusRow("📕", "萌典國語辭典 ／ 英文字典", "${if (s.enableMoedict) "🟢 萌典" else "⚪ 萌典"}・${if (s.enableEnglishDictionary) "🟢 英文字典" else "⚪ 英文字典"}")
                OverviewStatusRow("🏷️", "智慧分類標籤 ＆ 選字容錯", if (s.showIdentityBadges && s.smartQueryNormalize) "🟢 開啟" else "⚙️ 部分自訂")
                OverviewStatusRow("📍", "Google 地圖資訊（店名、地點）", if (!s.showMapsAction) "⚪ 已隱藏" else if (mapsKey.isNotBlank()) "🟢 直接顯示在小浮窗" else "⚪ 選用（沒有金鑰時按了會打開地圖 App）")
                OverviewStatusRow("✨", "Gemini AI 進階一句話濃縮", if (s.enableAiSummary && hasGeminiKey) "🟢 已啟用" else "⚪ 選用（免開即有內建一句話解釋）")
                OverviewStatusRow("🔐", "上層懸浮窗 ／ 安裝更新權限", "${if (perms.overlayGranted) "🟢 浮窗" else "⚪ 浮窗"}・${if (perms.installPackagesGranted) "🟢 安裝" else "⚪ 安裝"}")
                OverviewStatusRow("🗂️", "查詢紀錄 ／ 已收藏詞條", "${history.size} 筆紀錄（⭐ $bookmarkCount 筆收藏）")
                OverviewStatusRow("🔄", "App 內建自動檢查更新", if (s.autoCheckUpdateOnLaunch) "🟢 開啟" else "⚪ 手動檢查")
                OverviewStatusRow("📦", "目前版本", viewModel.currentVersionLabel)
            }
        }

        // ── 1. 🎯 選字觸發與入口設定 ──
        item {
            SettingsSectionCard(
                title = "1️⃣ 🎯 選字觸發與入口設定",
                subtitle = "控制選取文字後有哪些入口可以喚醒 KM Know 小浮窗"
            ) {
                SettingSwitchRow(
                    title = "選取文字浮動選單顯示「KM Know」",
                    description = "在任何網頁或 App 反白選字後，直接點擊「複製 / 全選 / KM Know」彈出小浮窗（推薦必開・免任何權限）",
                    checked = s.enableProcessTextMenu,
                    onCheckedChange = { viewModel.setProcessTextMenuEnabled(it) }
                )
                HorizontalDivider()
                SettingSwitchRow(
                    title = "系統分享選單顯示「KM Know 查詢」",
                    description = "部分封閉式 App 不顯示擴充選字按鈕時，可點「分享 → KM Know 查詢」同樣直接彈出小浮窗",
                    checked = s.enableShareMenu,
                    onCheckedChange = { viewModel.setShareMenuEnabled(it) }
                )
                HorizontalDivider()
                SettingSwitchRow(
                    title = "預設直接使用「可拖曳上層懸浮小視窗」",
                    description = if (perms.overlayGranted) {
                        "已取得上層浮窗權限：選字查詢會直接以可自由拖曳、可縮成膠囊球的懸浮窗開啟，後方網頁可同時滑動！"
                    } else {
                        "選用進階模式：需先於下方「5️⃣ 系統權限」開啟上層顯示浮窗權限（未開啟時仍可在半透明小浮窗右上角點 📌 臨時切換）"
                    },
                    checked = s.preferTrueOverlayWindow,
                    onCheckedChange = { want ->
                        if (want && !perms.overlayGranted) {
                            PermissionHelper.openOverlayPermissionSettings(context)
                        }
                        viewModel.updateSettings { it.copy(preferTrueOverlayWindow = want) }
                    }
                )
                HorizontalDivider()
                Text(
                    text = "💡 下拉控制中心磁貼：可從手機頂部下拉控制中心 → 編輯磁貼 → 將「KM Know 查詢」拖入面板，複製任何文字後點一下即可查詢！",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // ── 2. 🪟 小浮窗位置、外觀與互動 ──
        item {
            SettingsSectionCard(
                title = "2️⃣ 🪟 小浮窗位置、外觀與互動",
                subtitle = "打造最順手的類 iOS Look Up 閱讀浮窗版面"
            ) {
                SettingSwitchRow(
                    title = "置頂醒目顯示「💡 一句話精準解釋」橫幅",
                    description = "在小浮窗最上方直接用一句最白話的繁體中文告訴你選取的字詞／句子是什麼意思，不用先讀長篇百科",
                    checked = s.showOneLineBanner,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(showOneLineBanner = v) } }
                )

                HorizontalDivider()
                Text("小浮窗彈出位置", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PopupPosition.entries.forEach { pos ->
                        FilterChip(
                            selected = s.popupPosition == pos,
                            onClick = { viewModel.updateSettings { it.copy(popupPosition = pos) } },
                            label = { Text(pos.label) }
                        )
                    }
                }

                HorizontalDivider()
                Text("深淺色外觀主題", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = s.themeMode == mode,
                            onClick = { viewModel.updateSettings { it.copy(themeMode = mode) } },
                            label = { Text(mode.label) }
                        )
                    }
                }

                HorizontalDivider()
                Text("小浮窗文字大小", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FontScaleMode.entries.forEach { scale ->
                        FilterChip(
                            selected = s.fontScaleMode == scale,
                            onClick = { viewModel.updateSettings { it.copy(fontScaleMode = scale) } },
                            label = { Text(scale.label) }
                        )
                    }
                }

                HorizontalDivider()
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("背景暗化遮罩透明度", style = MaterialTheme.typography.bodyLarge)
                        Text("${(s.backdropDimAlpha * 100).roundToInt()}%", fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = s.backdropDimAlpha,
                        onValueChange = { alpha ->
                            viewModel.updateSettings { it.copy(backdropDimAlpha = alpha) }
                        },
                        valueRange = 0.08f..0.65f
                    )
                }

                HorizontalDivider()
                SettingSwitchRow(
                    title = "顯示條目圖片與照片縮圖",
                    description = "在詳細卡片右側自動載入相關圖片或肖像",
                    checked = s.showThumbnails,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(showThumbnails = v) } }
                )
                HorizontalDivider()
                SettingSwitchRow(
                    title = "點擊小浮窗外部空白處立即關閉",
                    description = "看完一句話解釋後隨手點一下背後的文章即可瞬間回到原網頁",
                    checked = s.dismissOnOutsideTap,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(dismissOnOutsideTap = v) } }
                )
                HorizontalDivider()
                SettingSwitchRow(
                    title = "顯示 🔊 語音朗讀按鈕",
                    description = "一鍵朗讀一句話解釋或中英文單字發音",
                    checked = s.showTtsButton,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(showTtsButton = v) } }
                )
                HorizontalDivider()
                SettingSwitchRow(
                    title = "顯示 ✏️ 浮窗內微調搜尋按鈕",
                    description = "不小心少選或多選一兩個字時，可直接在小浮窗內修改重搜",
                    checked = s.showInlineSearchEdit,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(showInlineSearchEdit = v) } }
                )
            }
        }

        // ── 3. 💡 萬用搜尋來源與「一句話精準解釋」設定 ──
        item {
            SettingsSectionCard(
                title = "3️⃣ 💡 萬用搜尋來源與「一句話精準解釋」引擎",
                subtitle = "涵蓋專有名詞、科技財經縮寫、現代流行語、成語、外文單字／句子、人物、作品與地點"
            ) {
                SettingSwitchRow(
                    title = "現代流行語、科技財經縮寫 ＋ Wikidata 維基數據＋維基詞典",
                    description = "選取像「ETF、OLED、OTA、LLM、情緒價值、破防、內卷、FOMO、煤氣燈效應」等各類新詞或縮寫時，直接給出最精準白話的一句話定義",
                    checked = s.enableWikidataAndSlang,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(enableWikidataAndSlang = v) } }
                )
                HorizontalDivider()
                SettingSwitchRow(
                    title = "外文單字／整句外文／純英文百科自動繁中翻譯",
                    description = "選取英文／日文等外語單字、片語或整句話時直接給出繁體中文意思與各詞性解釋；若百科僅有英文條目亦自動翻成繁體中文！",
                    checked = s.enableAutoTranslateForeign,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(enableAutoTranslateForeign = v) } }
                )
                HorizontalDivider()
                SettingSwitchRow(
                    title = "繁體中文維基百科（台灣正體 zh-TW 自動轉換）",
                    description = "涵蓋各領域專有名詞、歷史、科學、影視作品、地點與人物介紹，自動轉為台灣繁體用語",
                    checked = s.enableZhWikipedia,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(enableZhWikipedia = v) } }
                )
                HorizontalDivider()
                SettingSwitchRow(
                    title = "英文維基百科跨語言智慧補齊",
                    description = "中文維基尚無獨立條目時自動跨查英文維基並搭配繁中翻譯呈現",
                    checked = s.enableEnWikiFallback,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(enableEnWikiFallback = v) } }
                )
                HorizontalDivider()
                SettingSwitchRow(
                    title = "教育部重編國語辭典（萌典）",
                    description = "選取中文成語或詞彙時，自動附帶注音符號、詞性、釋義與典故例句",
                    checked = s.enableMoedict,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(enableMoedict = v) } }
                )
                HorizontalDivider()
                SettingSwitchRow(
                    title = "英文音標與英英辭典補充",
                    description = "選取單一英文單字時補充國際音標與英文原意例句",
                    checked = s.enableEnglishDictionary,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(enableEnglishDictionary = v) } }
                )
                HorizontalDivider()
                SettingSwitchRow(
                    title = "顯示相關條目提及段落",
                    description = "一併列出提及該詞彙或人物的相關條目上下文片段",
                    checked = s.enableContextMentions,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(enableContextMentions = v) } }
                )
                HorizontalDivider()
                SettingSwitchRow(
                    title = "智慧標點正規化、雙語括號拆解與漏字容錯",
                    description = "自動修正全形點號（．/・→·）、拆解中英括號，並支援少選字前綴匹配",
                    checked = s.smartQueryNormalize,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(smartQueryNormalize = v) } }
                )
                HorizontalDivider()
                SettingSwitchRow(
                    title = "顯示自動分類與屬性標籤徽章",
                    description = "自動標示「💰 財經術語 / 💻 科技名詞 / 💬 流行語 / 📕 成語詞彙 / 🔤 外文翻譯 / 👤 人物 / 🎬 作品」等類型標籤",
                    checked = s.showIdentityBadges,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(showIdentityBadges = v) } }
                )
                HorizontalDivider()
                Text(
                    text = "浮窗底部快捷延伸按鈕（勾選要顯示的項目）：",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = s.showWikiAction,
                        onClick = { viewModel.updateSettings { it.copy(showWikiAction = !s.showWikiAction) } },
                        label = { Text("📖 維基全文") }
                    )
                    FilterChip(
                        selected = s.showGoogleAction,
                        onClick = { viewModel.updateSettings { it.copy(showGoogleAction = !s.showGoogleAction) } },
                        label = { Text("🔍 Google 搜尋") }
                    )
                    FilterChip(
                        selected = s.showMapsAction,
                        onClick = { viewModel.updateSettings { it.copy(showMapsAction = !s.showMapsAction) } },
                        label = { Text("📍 Google 地圖") }
                    )
                    FilterChip(
                        selected = s.showNewsAction,
                        onClick = { viewModel.updateSettings { it.copy(showNewsAction = !s.showNewsAction) } },
                        label = { Text("📰 新聞動態") }
                    )
                    FilterChip(
                        selected = s.showYoutubeAction,
                        onClick = { viewModel.updateSettings { it.copy(showYoutubeAction = !s.showYoutubeAction) } },
                        label = { Text("▶️ YouTube") }
                    )
                }
                if (s.showMapsAction) {
                    Text(
                        text = if (mapsKey.isNotBlank()) {
                            "📍 已設定 Google 地圖金鑰：選到店名時按「Google 地圖」，評分、營業時間、電話直接顯示在小浮窗裡。"
                        } else {
                            "📍 還沒有 Google 地圖金鑰：按「Google 地圖」會打開地圖 App。貼上免費金鑰後，評分、營業時間、電話會直接顯示在小浮窗裡。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilledTonalButton(onClick = { showMapsKeyDialog = true }) {
                        Text(if (mapsKey.isNotBlank()) "🔑 修改／清除 Google 地圖金鑰" else "🔑 設定 Google 地圖金鑰（選用）")
                    }
                }
            }
        }

        // ── 4. ✨ 選用：Gemini AI 進階一句話濃縮 ──
        item {
            SettingsSectionCard(
                title = "4️⃣ ✨ 選用：Gemini AI 進階一句話濃縮",
                subtitle = "內建引擎免金鑰即會自動合成「一句話精準解釋」；若填入個人 Gemini API Key，可進一步用 AI 針對冷門長句做語境濃縮"
            ) {
                SettingSwitchRow(
                    title = "使用 Gemini AI 強化一句話解釋",
                    description = if (hasGeminiKey) {
                        "已設定 Gemini API Key（模型：${s.geminiModel}）"
                    } else {
                        "選用功能：尚未設定 API Key（不設定也完全不影響內建一句話解釋功能）"
                    },
                    checked = s.enableAiSummary && hasGeminiKey,
                    onCheckedChange = { want ->
                        if (want && !hasGeminiKey) {
                            showApiKeyDialog = true
                        } else {
                            viewModel.updateSettings { it.copy(enableAiSummary = want) }
                        }
                    }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { showApiKeyDialog = true }) {
                        Text(if (hasGeminiKey) "🔑 修改／清除 Gemini API Key" else "🔑 設定 Gemini API Key（選用）")
                    }
                }
            }
        }

        // ── 5. 🔐 系統權限檢查清單 ──
        item {
            SettingsSectionCard(
                title = "5️⃣ 🔐 系統權限檢查清單",
                subtitle = "核心「選字彈出小浮窗」免任何權限即可使用；下方兩項皆為進階選用權限"
            ) {
                PermissionRowItem(
                    title = "1. 選字工具列 ＆ 分享查詢核心",
                    description = "透過 Android 原生 PROCESS_TEXT 與半透明浮窗技術運作，不讀取螢幕隱私、免無障礙服務",
                    granted = true,
                    readyLabel = "免權限已就緒",
                    onAction = {}
                )
                HorizontalDivider()
                PermissionRowItem(
                    title = "2. 上層顯示浮窗權限（選用・可拖曳懸浮窗）",
                    description = "開啟後可把小浮窗釘選在網頁上方自由拖曳位置、縮成小膠囊，邊滑原文邊看解釋",
                    granted = perms.overlayGranted,
                    readyLabel = "已開啟",
                    onAction = { PermissionHelper.openOverlayPermissionSettings(context) }
                )
                HorizontalDivider()
                PermissionRowItem(
                    title = "3. 安裝不明應用程式權限（App 內直接安裝更新需要）",
                    description = "讓 KM Know 下載新版 APK 後可直接在 App 內呼叫系統安裝程式覆蓋升級",
                    granted = perms.installPackagesGranted,
                    readyLabel = "已允許",
                    onAction = { PermissionHelper.openInstallUnknownAppsSettings(context) }
                )
                OutlinedButton(onClick = { AppPermissions.open(context) }, modifier = Modifier.fillMaxWidth()) {
                    Text("查看全部權限（每次更新後會自動檢查）")
                }
            }
        }

        // ── 6. 🔄 App 內建下載更新 (GitHub Releases OTA) ──
        item {
            SettingsSectionCard(
                title = "6️⃣ 🔄 App 內建下載更新",
                subtitle = "直接連線 GitHub Releases (${AppUpdater.GITHUB_REPO}) 檢查、下載新版 APK 並在 App 內一鍵覆蓋安裝"
            ) {
                SettingSwitchRow(
                    title = "開啟 App 時自動檢查新版本",
                    description = "發現新版時於首頁與設定頁自動顯示一鍵下載並安裝提示",
                    checked = s.autoCheckUpdateOnLaunch,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoCheckUpdateOnLaunch = v) } }
                )
                OtaUpdateCard(
                    currentVersionLabel = viewModel.currentVersionLabel,
                    otaState = otaState,
                    onCheckUpdate = { viewModel.checkLatestUpdate() },
                    onDownloadUpdate = { viewModel.downloadAndInstallUpdate(it) },
                    onInstallApk = { viewModel.installDownloadedApk(it) },
                    compactBannerOnly = false
                )
            }
        }

        // ── 7. 🗂️ 查詢紀錄與收藏管理 ──
        item {
            SettingsSectionCard(
                title = "7️⃣ 🗂️ 查詢紀錄與收藏管理",
                subtitle = "已儲存 ${history.size} 筆查詢（含 $bookmarkCount 筆 ⭐ 收藏，離線也能重開小浮窗）"
            ) {
                SettingSwitchRow(
                    title = "自動儲存查詢紀錄與離線快取",
                    description = "關閉後不再自動記錄新查詢（手動點 ⭐ 收藏的項目仍會保留）",
                    checked = s.saveHistory,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(saveHistory = v) } }
                )
                HorizontalDivider()
                Text("歷史紀錄保留上限（不含已收藏項目）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(50, 100, 300).forEach { limit ->
                        FilterChip(
                            selected = s.maxHistoryCount == limit,
                            onClick = { viewModel.updateSettings { it.copy(maxHistoryCount = limit) } },
                            label = { Text("最多 $limit 筆") }
                        )
                    }
                }
                HorizontalDivider()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { viewModel.clearHistory(keepBookmarks = true) }) {
                        Text("清除一般紀錄（保留收藏）")
                    }
                    OutlinedButton(onClick = { showClearConfirm = true }) {
                        Text("🧹 全部清空", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        // ── 8. ℹ️ 關於 KM Know ──
        item {
            SettingsSectionCard(
                title = "8️⃣ ℹ️ 關於 KM Know",
                subtitle = "專為 Android 打造的類 Apple Look Up 萬用選字「一句話精準解釋」小浮窗"
            ) {
                OverviewStatusRow("", "應用程式名稱", "KM Know")
                OverviewStatusRow("", "版本與建置號", viewModel.currentVersionLabel)
                OverviewStatusRow("", "套件識別碼", BuildConfig.APPLICATION_ID)
                OverviewStatusRow("", "GitHub 專案", AppUpdater.GITHUB_REPO)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { viewModel.openLookUpPopup("ETF") }) {
                        Text("✨ 測試一句話精準解釋")
                    }
                    OutlinedButton(onClick = { AppUpdater.openGithubReleasesInBrowser(context) }) {
                        Text("前往 GitHub 頁面")
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showApiKeyDialog) {
        var keyDraft by remember { mutableStateOf(viewModel.getGeminiApiKey()) }
        AlertDialog(
            onDismissRequest = { showApiKeyDialog = false },
            title = { Text("設定 Gemini API Key（選用）", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "金鑰僅儲存於您手機本機，直接連線至 Google Gemini 官方 API，針對複雜長句或冷門詞彙強化濃縮為一句繁體中文精準解釋。留空儲存即可清除並停用。",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = keyDraft,
                        onValueChange = { keyDraft = it },
                        singleLine = true,
                        label = { Text("Gemini API Key (AIza...)") },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveGeminiApiKey(keyDraft)
                        viewModel.updateSettings { it.copy(enableAiSummary = keyDraft.trim().isNotBlank()) }
                        showApiKeyDialog = false
                    }
                ) {
                    Text("儲存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showApiKeyDialog = false }) { Text("取消") }
            }
        )
    }

    if (showMapsKeyDialog) {
        MapsKeyDialog(
            current = mapsKey,
            onSave = {
                viewModel.saveMapsApiKey(it)
                showMapsKeyDialog = false
            },
            onDismiss = { showMapsKeyDialog = false }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("確定清空所有紀錄與收藏？") },
            text = { Text("這會刪除所有查詢歷史與已收藏的詞條快取，您的功能設定不會受影響。") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearHistory(keepBookmarks = false)
                        showClearConfirm = false
                    }
                ) {
                    Text("確定清空")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    subtitle: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            content()
        }
    }
}

@Composable
private fun OverviewStatusRow(icon: String, label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon.isNotEmpty()) {
            Text(text = icon, modifier = Modifier.width(26.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PermissionRowItem(
    title: String,
    description: String,
    granted: Boolean,
    readyLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = if (granted) KmEmerald else KmAmber,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(8.dp))
        if (granted) {
            Surface(
                color = KmEmerald.copy(alpha = 0.15f),
                shape = CircleShape
            ) {
                Text(
                    text = readyLabel,
                    color = KmEmerald,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        } else {
            FilledTonalButton(onClick = onAction) {
                Text("前往開啟")
            }
        }
    }
}

@Composable
private fun MapsKeyDialog(current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("設定 Google 地圖金鑰（選用）", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "用你自己的免費金鑰（Maps Demo Key，不用信用卡，每天 100 次）。金鑰只存在這支手機，按下「📍 Google 地圖」時才會把選取的文字送給 Google。留空儲存就是清除。",
                    style = MaterialTheme.typography.bodySmall
                )
                TextButton(onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GoogleMapsClient.KEY_PAGE))) }
                }) { Text("① 打開 Google 的免費金鑰頁面") }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    label = { Text("② 貼上金鑰") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = { Button(onClick = { onSave(draft) }) { Text("儲存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
