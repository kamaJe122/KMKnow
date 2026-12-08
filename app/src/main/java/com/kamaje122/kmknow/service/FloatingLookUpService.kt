package com.kamaje122.kmknow.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.kamaje122.kmknow.engine.PermissionHelper
import com.kamaje122.kmknow.kmApp
import com.kamaje122.kmknow.model.LookUpResult
import com.kamaje122.kmknow.ui.components.LookUpCardContent
import com.kamaje122.kmknow.ui.components.LookUpUiState
import com.kamaje122.kmknow.ui.theme.KmKnowTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 真實上層可拖曳懸浮小視窗服務 (SYSTEM_ALERT_WINDOW)：
 * 讓使用者一邊在後方滑動原本的文章網頁，一邊將「他是誰」小浮窗自由拖曳或縮成迷你膠囊球。
 */
class FloatingLookUpService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var searchJob: Job? = null

    private var windowManager: WindowManager? = null
    private var composeView: ComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var overlayOwner: OverlayComposeOwner? = null

    private var uiState by mutableStateOf<LookUpUiState>(LookUpUiState.Loading(""))
    private var minimized by mutableStateOf(false)
    private var isBookmarked by mutableStateOf(false)

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
        tts = TextToSpeech(this) { status ->
            ttsReady = (status == TextToSpeech.SUCCESS)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!PermissionHelper.canDrawOverlays(this)) {
            Toast.makeText(this, "請先允許「上層顯示浮窗」權限", Toast.LENGTH_SHORT).show()
            stopSelf()
            return START_NOT_STICKY
        }

        if (intent?.action == ACTION_DISMISS) {
            stopSelf()
            return START_NOT_STICKY
        }

        val query = intent?.getStringExtra(EXTRA_QUERY)?.trim().orEmpty()
        val preloadedJson = intent?.getStringExtra(EXTRA_PRELOADED_RESULT_JSON)
        val preloaded = preloadedJson?.let {
            runCatching { jsonCodec.decodeFromString<LookUpResult>(it) }.getOrNull()
        }

        ensureOverlayAttached()
        minimized = false

        if (preloaded != null) {
            uiState = LookUpUiState.Success(preloaded)
            isBookmarked = kmApp.repository.isResultBookmarked(preloaded)
        } else if (query.isNotBlank()) {
            performLookUp(query)
        }

        return START_NOT_STICKY
    }

    private fun performLookUp(query: String) {
        searchJob?.cancel()
        val repo = kmApp.repository
        uiState = LookUpUiState.Loading(query)

        searchJob = serviceScope.launch {
            val settings = repo.settings.value
            val res = kmApp.lookUpEngine.lookUp(
                rawText = query,
                settings = settings,
                geminiApiKey = repo.getGeminiApiKey()
            )
            res.onSuccess { lookUpResult ->
                repo.recordLookUp(lookUpResult)
                isBookmarked = repo.isResultBookmarked(lookUpResult)
                uiState = LookUpUiState.Success(lookUpResult)
            }.onFailure { err ->
                val cached = repo.findCachedResult(query)
                if (cached != null) {
                    isBookmarked = repo.isResultBookmarked(cached)
                    uiState = LookUpUiState.Success(cached)
                } else {
                    uiState = LookUpUiState.Error(query, err.message ?: "網路連線失敗")
                }
            }
        }
    }

    private fun ensureOverlayAttached() {
        if (composeView != null) return

        val dm = resources.displayMetrics
        val cardWidthPx = (dm.widthPixels * 0.92f).roundToInt().coerceAtMost((420 * dm.density).roundToInt())

        val params = WindowManager.LayoutParams(
            cardWidthPx,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = (dm.heightPixels * 0.16f).roundToInt()
        }
        layoutParams = params

        val owner = OverlayComposeOwner().also {
            it.onCreate()
            overlayOwner = it
        }

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)

            setContent {
                val settings by kmApp.repository.settings.collectAsState()
                KmKnowTheme(themeMode = settings.themeMode) {
                    val dragMod = Modifier.pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val lp = this@FloatingLookUpService.layoutParams ?: return@detectDragGestures
                            lp.x += dragAmount.x.roundToInt()
                            lp.y += dragAmount.y.roundToInt()
                            runCatching { windowManager?.updateViewLayout(this@apply, lp) }
                        }
                    }

                    if (minimized) {
                        val label = when (val s = uiState) {
                            is LookUpUiState.Success -> s.result.headlineTitle
                            is LookUpUiState.Loading -> s.query
                            is LookUpUiState.Error -> s.query
                        }
                        Box(modifier = Modifier.padding(6.dp)) {
                            Surface(
                                onClick = {
                                    setWindowWidthWrap(false)
                                    minimized = false
                                },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shadowElevation = 10.dp,
                                modifier = dragMod.widthIn(max = 240.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = label,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    IconButton(
                                        onClick = { stopSelf() },
                                        modifier = Modifier.size(26.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "關閉",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Box(modifier = Modifier.padding(6.dp)) {
                            LookUpCardContent(
                                uiState = uiState,
                                settings = settings,
                                isBookmarked = isBookmarked,
                                isOverlayMode = true,
                                dragHeaderModifier = dragMod,
                                onSearchQuery = { q ->
                                    setFocusableForInput(false)
                                    performLookUp(q)
                                },
                                onToggleBookmark = { res ->
                                    isBookmarked = kmApp.repository.toggleBookmarkForResult(res)
                                },
                                onSpeak = { text, lang -> speakText(text, lang) },
                                onMinimizeOverlay = {
                                    setFocusableForInput(false)
                                    setWindowWidthWrap(true)
                                    minimized = true
                                },
                                onEditFocusChange = { editing ->
                                    setFocusableForInput(editing)
                                },
                                onDismiss = { stopSelf() }
                            )
                        }
                    }
                }
            }
        }

        composeView = view
        runCatching { windowManager?.addView(view, params) }
    }

    private fun setFocusableForInput(focusable: Boolean) {
        val lp = layoutParams ?: return
        val v = composeView ?: return
        lp.flags = if (focusable) {
            lp.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        } else {
            lp.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        runCatching { windowManager?.updateViewLayout(v, lp) }
    }

    private fun setWindowWidthWrap(wrap: Boolean) {
        val lp = layoutParams ?: return
        val v = composeView ?: return
        val dm = resources.displayMetrics
        lp.width = if (wrap) {
            WindowManager.LayoutParams.WRAP_CONTENT
        } else {
            (dm.widthPixels * 0.92f).roundToInt().coerceAtMost((420 * dm.density).roundToInt())
        }
        runCatching { windowManager?.updateViewLayout(v, lp) }
    }

    private fun speakText(text: String, langCode: String) {
        if (!ttsReady) return
        val locale = if (langCode.startsWith("en", true)) Locale.US else Locale.TAIWAN
        tts?.language = locale
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "km_overlay_tts")
    }

    override fun onDestroy() {
        searchJob?.cancel()
        serviceScope.cancel()
        tts?.stop()
        tts?.shutdown()
        composeView?.let { v ->
            runCatching { windowManager?.removeView(v) }
        }
        composeView = null
        overlayOwner?.onDestroy()
        overlayOwner = null
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_QUERY = "extra_query"
        private const val EXTRA_PRELOADED_RESULT_JSON = "extra_preloaded_result_json"
        private const val ACTION_DISMISS = "com.kamaje122.kmknow.ACTION_DISMISS_OVERLAY"

        private val jsonCodec = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        fun show(context: Context, query: String, preloadedResult: LookUpResult? = null) {
            val intent = Intent(context, FloatingLookUpService::class.java).apply {
                putExtra(EXTRA_QUERY, query)
                if (preloadedResult != null) {
                    putExtra(EXTRA_PRELOADED_RESULT_JSON, jsonCodec.encodeToString(preloadedResult))
                }
            }
            context.startService(intent)
        }
    }
}

private class OverlayComposeOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    fun onCreate() {
        savedStateController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
    }

    fun onDestroy() {
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        store.clear()
    }
}
