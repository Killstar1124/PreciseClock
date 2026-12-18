package com.preciseclock.lh.overlay

import android.content.Intent
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.core.net.toUri
import com.preciseclock.lh.R
import com.preciseclock.lh.data.Prefs
import com.preciseclock.lh.ui.isOverlayEffectivelyRunning
import com.preciseclock.lh.ui.openOverlayNow

/**
 * 快捷设置磁贴：下拉状态栏、编辑磁贴即可添加「精确时钟」。
 * 点击行为与首页右下角启动浮钮一致——运行中点一下关闭，未运行点一下启动已启用的通道。
 * 无悬浮窗权限时拉起授权页（磁贴里无法走 Activity 的授权回调，故用 startActivityAndCollapse）。
 */
class ClockTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        val prefs = Prefs.get(applicationContext)
        val permitted = Settings.canDrawOverlays(this)
        val running = isOverlayEffectivelyRunning(prefs, permitted)
        if (running) {
            OverlayController.hide(this)
            Toast.makeText(this, R.string.home_launch_closed, Toast.LENGTH_SHORT).show()
        } else {
            val hasOverlay = prefs.overlayWindow
            if (!hasOverlay && !prefs.islandOn) {
                Toast.makeText(this, R.string.home_launch_no_channel, Toast.LENGTH_SHORT).show()
                updateTile()
                return
            }
            if (hasOverlay && !permitted && !prefs.islandOn) {
                // 无权限：磁贴无法接收授权回调，直接打开系统授权页。
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    "package:$packageName".toUri()
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val pending = android.app.PendingIntent.getActivity(
                    this, 0, intent,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                )
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    startActivityAndCollapse(pending)
                } else {
                    @Suppress("DEPRECATION")
                    startActivityAndCollapse(intent)
                }
                return
            }
            openOverlayNow(this, prefs)
        }
        updateTile()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val prefs = Prefs.get(applicationContext)
        val permitted = Settings.canDrawOverlays(this)
        val running = isOverlayEffectivelyRunning(prefs, permitted)
        tile.state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_label)
        tile.contentDescription = getString(if (running) R.string.tile_state_on else R.string.tile_state_off)
        tile.icon = android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_tile_clock)
        tile.updateTile()
    }
}
