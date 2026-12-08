package com.kamaje122.kmknow.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.kamaje122.kmknow.engine.PermissionHelper
import com.kamaje122.kmknow.kmApp
import com.kamaje122.kmknow.model.LookUpResult
import com.kamaje122.kmknow.model.PopupPosition
import com.kamaje122.kmknow.service.FloatingLookUpService
import com.kamaje122.kmknow.ui.components.LookUpCardContent
import com.kamaje122.kmknow.ui.components.LookUpUiState
import com.kamaje122.kmknow.ui.theme.KmKnowTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * 接收 Android 全系統選字選單 (ACTION_PROCESS_TEXT)、分享選單 (ACTION_SEND) 與快速磁貼的小浮窗 Activity。
 * 採用半透明背景直接疊在原本閱讀的瀏覽器／App 上方，點外部即可瞬間關閉回到原文！
 */
class LookUpPopupActivity : ComponentActivity() {

    private var uiState by mutableStateOf<LookUpUiState>(LookUpUiState.Loading(""))
    private var isBookmarked by mutableStateOf(false)
    private var activeJob: Job? = null
    private var fromClipboardPending by mutableStateOf(false)

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        tts = TextToSpeech(this) { status ->
            ttsReady = (status == TextToSpeech.SUCCESS)
        }

        handleIncomingIntent(intent)

        setContent {
            val settings by kmApp.repository.settings.collectAsState()

            // 若由下拉控制中心磁貼啟動，待視窗取得焦點後讀取剪貼簿字詞並立即搜尋
            LaunchedEffect(fromClipboardPending) {
                if (fromClipboardPending) {
                    delay(140)
                    val clip = PermissionHelper.readClipboardText(this@LookUpPopupActivity)
                    fromClipboardPending = false
                    if (!clip.isNullOrBlank()) {
                        dispatchOrSearch(clip)
                    } else {
                        uiState = LookUpUiState.Error(
                            query = "剪貼簿",
                            message = "剪貼簿目前沒有文字。請先在任意畫面複製字詞，或點右上角 ✏️ 直接輸入搜尋！"
                        )
                    }
                }
            }

            KmKnowTheme(themeMode = settings.themeMode) {
                val cardAlignment = when (settings.popupPosition) {
                    PopupPosition.BOTTOM -> Alignment.BottomCenter
                    PopupPosition.CENTER -> Alignment.Center
                    PopupPosition.TOP -> Alignment.TopCenter
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = settings.backdropDimAlpha.coerceIn(0.05f, 0.75f)))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (settings.dismissOnOutsideTap) {
                                closeSmoothly()
                            }
                        }
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    contentAlignment = cardAlignment
                ) {
                    // 阻擋卡片內點擊穿透到背景遮罩
                    Box(
                        modifier = Modifier
                            .widthIn(max = 500.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { /* consume */ }
                    ) {
                        LookUpCardContent(
                            uiState = uiState,
                            settings = settings,
                            isBookmarked = isBookmarked,
                            isOverlayMode = false,
                            onSearchQuery = { newQuery -> startLookUp(newQuery) },
                            onToggleBookmark = { res ->
                                isBookmarked = kmApp.repository.toggleBookmarkForResult(res)
                            },
                            onSpeak = { text, lang -> speakText(text, lang) },
                            onPinToOverlay = { query, preloaded ->
                                pinToTrueOverlay(query, preloaded)
                            },
                            onDismiss = { closeSmoothly() }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) {
            closeSmoothly()
            return
        }

        if (intent.getBooleanExtra(EXTRA_FROM_CLIPBOARD, false)) {
            uiState = LookUpUiState.Loading("讀取剪貼簿中…")
            fromClipboardPending = true
            return
        }

        val extractedText = extractQueryFromIntent(intent)
        if (extractedText.isNullOrBlank()) {
            Toast.makeText(this, "未偵測到選取的文字", Toast.LENGTH_SHORT).show()
            closeSmoothly()
            return
        }

        dispatchOrSearch(extractedText)
    }

    private fun dispatchOrSearch(query: String) {
        val settings = kmApp.repository.settings.value
        if (settings.preferTrueOverlayWindow && PermissionHelper.canDrawOverlays(this)) {
            FloatingLookUpService.show(this, query)
            closeSmoothly()
            return
        }
        startLookUp(query)
    }

    private fun startLookUp(query: String) {
        activeJob?.cancel()
        val repo = kmApp.repository
        uiState = LookUpUiState.Loading(query)

        activeJob = lifecycleScope.launch {
            val settings = repo.settings.value
            val result = kmApp.lookUpEngine.lookUp(
                rawText = query,
                settings = settings,
                geminiApiKey = repo.getGeminiApiKey()
            )
            result.onSuccess { res ->
                repo.recordLookUp(res)
                isBookmarked = repo.isResultBookmarked(res)
                uiState = LookUpUiState.Success(res)
            }.onFailure { err ->
                val cached = repo.findCachedResult(query)
                if (cached != null) {
                    isBookmarked = repo.isResultBookmarked(cached)
                    uiState = LookUpUiState.Success(cached)
                } else {
                    uiState = LookUpUiState.Error(query, err.message ?: "連線失敗，請檢查網路")
                }
            }
        }
    }

    private fun pinToTrueOverlay(query: String, preloaded: LookUpResult?) {
        if (!PermissionHelper.canDrawOverlays(this)) {
            Toast.makeText(
                this,
                "請先允許「上層顯示浮窗」權限，即可把小浮窗釘在網頁上邊滑邊看！",
                Toast.LENGTH_LONG
            ).show()
            PermissionHelper.openOverlayPermissionSettings(this)
            return
        }
        FloatingLookUpService.show(this, query, preloaded)
        closeSmoothly()
    }

    private fun extractQueryFromIntent(intent: Intent): String? {
        intent.getStringExtra(EXTRA_DIRECT_QUERY)?.trim()?.takeIf { it.isNotBlank() }?.let { return it }

        if (intent.action == Intent.ACTION_PROCESS_TEXT) {
            val cs = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
            cs?.toString()?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        }

        if (intent.action == Intent.ACTION_SEND) {
            val shared = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                ?: intent.getStringExtra(Intent.EXTRA_TEXT)
            shared?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        }

        return null
    }

    private fun speakText(text: String, langCode: String) {
        if (!ttsReady) return
        val locale = if (langCode.startsWith("en", true)) Locale.US else Locale.TAIWAN
        tts?.language = locale
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "km_popup_tts")
    }

    private fun closeSmoothly() {
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, android.R.anim.fade_out)
    }

    override fun onDestroy() {
        activeJob?.cancel()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_DIRECT_QUERY = "extra_direct_query"
        const val EXTRA_FROM_CLIPBOARD = "extra_from_clipboard"

        fun createDirectIntent(context: Context, query: String): Intent =
            Intent(context, LookUpPopupActivity::class.java).apply {
                putExtra(EXTRA_DIRECT_QUERY, query)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

        fun createFromClipboardIntent(context: Context): Intent =
            Intent(context, LookUpPopupActivity::class.java).apply {
                putExtra(EXTRA_FROM_CLIPBOARD, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
    }
}
