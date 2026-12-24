package com.pace.elite

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import java.time.LocalDate

/** 快捷设置磁贴：一键打卡今天，副标题显示今日课表与完成状态。 */
class PaceTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        super.onClick()
        try {
            val store = PaceStore(applicationContext)
            val p = store.profile()
            val today = LocalDate.now().toString()
            if (p.onboarded && p.canSchedule(today)) {
                store.toggleDone(today)
                PaceWidget.updateAll(applicationContext)
            }
        } catch (_: Exception) {
        }
        refresh()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        try {
            val store = PaceStore(applicationContext)
            val p = store.profile()
            val today = LocalDate.now().toString()
            tile.label = "今日打卡"
            if (!p.onboarded || !p.canSchedule(today)) {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= 29) tile.subtitle = "打开应用完成设置"
                tile.updateTile()
                return
            }
            val day = PlanEngine.generateWeeks(p, store.template(), store.data).dayForDate(today)
                ?: p.dateNotice(today, store.data)
            val done = store.done(today)
            if (Build.VERSION.SDK_INT >= 29) {
                tile.subtitle = if (done) "已完成 · ${day.calendarTitle}" else day.calendarTitle
            }
            tile.state = if (done) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        } catch (_: Exception) {
        }
        tile.updateTile()
    }
}
