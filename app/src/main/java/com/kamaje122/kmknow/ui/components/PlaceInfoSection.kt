package com.kamaje122.kmknow.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kamaje122.kmknow.engine.GoogleMapsClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private sealed interface PlaceState {
    data object Asking : PlaceState
    data class Done(val found: GoogleMapsClient.Found?) : PlaceState
    data class Failed(val why: String) : PlaceState
}

/** 選到店名或地點時：Google 地圖上的評分、營業時間、電話，加上直接打開的按鈕 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun PlaceInfoSection(query: String, apiKey: String, fontMul: Float) {
    val context = LocalContext.current
    var state by remember(query) { mutableStateOf<PlaceState>(PlaceState.Asking) }
    var attempt by remember(query) { mutableIntStateOf(0) }
    val view = remember { BringIntoViewRequester() }

    LaunchedEffect(query, attempt) {
        state = PlaceState.Asking
        state = withContext(Dispatchers.IO) {
            try {
                PlaceState.Done(GoogleMapsClient.search(apiKey, query))
            } catch (e: GoogleMapsClient.Failure) {
                PlaceState.Failed(e.message.orEmpty())
            }
        }
    }
    // 這一塊在最下面，內容變長時捲到看得見
    LaunchedEffect(state) { view.bringIntoView() }

    Card(
        modifier = Modifier.fillMaxWidth().bringIntoViewRequester(view),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        )
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "📍 Google 地圖資訊",
                fontWeight = FontWeight.ExtraBold,
                fontSize = (14f * fontMul).sp,
                color = MaterialTheme.colorScheme.primary
            )
            when (val now = state) {
                PlaceState.Asking -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("正在找「${query.take(28)}」…", fontSize = (13.5f * fontMul).sp)
                }

                is PlaceState.Failed -> {
                    Text(now.why, color = MaterialTheme.colorScheme.error, fontSize = (13.5f * fontMul).sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(onClick = { attempt++ }, label = { Text("🔄 再試一次") })
                        AssistChip(
                            onClick = { openExternalUrl(context, GoogleMapsClient.searchUrl(query)) },
                            label = { Text("🗺️ 直接打開地圖") }
                        )
                    }
                }

                is PlaceState.Done -> {
                    val found = now.found
                    if (found == null) {
                        Text("Google 地圖上找不到這個地點。", fontSize = (13.5f * fontMul).sp)
                    } else {
                        if (found.text.isNotEmpty()) {
                            Text(found.text, fontSize = (14f * fontMul).sp, lineHeight = (21f * fontMul).sp)
                        }
                        PlaceLinks(found)
                    }
                    Text(
                        text = "資料來自 Google Maps。不是你要的那家？按右上角 ✏️ 加上地區再查。",
                        fontSize = (11.5f * fontMul).sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaceLinks(found: GoogleMapsClient.Found) {
    val context = LocalContext.current
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        val only = found.places.singleOrNull()
        if (only != null) {
            listOf("🗺️ 打開地圖" to only.mapUrl, "🧭 路線" to only.directionsUrl, "⭐ 評論" to only.reviewsUrl)
                .filter { it.second.isNotEmpty() }
                .forEach { (label, url) ->
                    AssistChip(onClick = { openExternalUrl(context, url) }, label = { Text(label) })
                }
        } else {
            found.places.forEachIndexed { i, place ->
                if (place.mapUrl.isNotEmpty()) {
                    AssistChip(
                        onClick = { openExternalUrl(context, place.mapUrl) },
                        label = { Text("${GoogleMapsClient.number(i)} 打開地圖") }
                    )
                }
            }
        }
        if (found.text.isNotEmpty()) {
            AssistChip(
                onClick = { copyToClipboard(context, "Google 地圖", found.text) },
                label = { Text("📋 複製") }
            )
        }
    }
}
