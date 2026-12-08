package com.kamaje122.kmknow.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.kamaje122.kmknow.ui.LookUpPopupActivity

/**
 * 下拉控制中心「KM Know 查詢」磁貼：
 * 遇到不支援選字選單的特殊畫面時，先點「複製」，再下拉點一下磁貼即可直接彈出小浮窗查詢剪貼簿內容！
 */
class QuickLookUpTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            label = "KM Know 查詢"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                subtitle = "查詢剪貼簿字詞"
            }
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val intent = LookUpPopupActivity.createFromClipboardIntent(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                1001,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
