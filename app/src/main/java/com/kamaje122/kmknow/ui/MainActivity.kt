package com.kamaje122.kmknow.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ManageSearch
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kamaje122.kmknow.permission.AppPermissions
import com.kamaje122.kmknow.ui.screens.HomeScreen
import com.kamaje122.kmknow.ui.screens.SettingsScreen
import com.kamaje122.kmknow.ui.theme.KmEmerald
import com.kamaje122.kmknow.ui.theme.KmKnowTheme
import com.kamaje122.kmknow.update.OtaState

class MainActivity : ComponentActivity() {

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            val vm: MainViewModel = viewModel()
            val settings by vm.settings.collectAsState()
            val otaState by vm.otaState.collectAsState()
            var selectedTab by rememberSaveable { mutableIntStateOf(0) }

            val hasNewUpdate = (otaState as? OtaState.Checked)?.info?.hasNewerUpdate == true

            KmKnowTheme(themeMode = settings.themeMode) {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = {
                                Text(
                                    text = if (selectedTab == 0) "KM Know" else "KM Know・全功能設定總覽",
                                    fontWeight = FontWeight.ExtraBold
                                )
                            },
                            actions = {
                                if (hasNewUpdate && selectedTab != 1) {
                                    IconButton(onClick = { selectedTab = 1 }) {
                                        Icon(
                                            Icons.Rounded.SystemUpdateAlt,
                                            contentDescription = "有新版本可更新",
                                            tint = KmEmerald
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { selectedTab = if (selectedTab == 0) 1 else 0 }
                                ) {
                                    Icon(
                                        imageVector = if (selectedTab == 0) {
                                            Icons.Rounded.Settings
                                        } else {
                                            Icons.AutoMirrored.Rounded.ManageSearch
                                        },
                                        contentDescription = "切換設定與首頁"
                                    )
                                }
                            }
                        )
                    },
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                icon = {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.ManageSearch,
                                        contentDescription = null
                                    )
                                },
                                label = { Text("查詢與紀錄") }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (hasNewUpdate) Badge()
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Settings, contentDescription = null)
                                    }
                                },
                                label = { Text("全功能設定總覽") }
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (selectedTab == 0) {
                            HomeScreen(
                                viewModel = vm,
                                onNavigateToSettings = { selectedTab = 1 }
                            )
                        } else {
                            SettingsScreen(viewModel = vm)
                        }
                    }
                }
            }
        }
    }

    /** 每一版第一次打開時，把還沒開的權限一次列出來 */
    override fun onResume() {
        super.onResume()
        if (AppPermissions.due(this) > 0) AppPermissions.open(this)
    }
}
