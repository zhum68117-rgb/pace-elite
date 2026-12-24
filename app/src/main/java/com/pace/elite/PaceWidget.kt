package com.pace.elite

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDate

/**
 * 桌面小组件（Nothing OS 设计规范）：今日课表 + 恢复灯。
 *
 * 视觉与 app 内完全同源：
 * · 颜色 → PaceN tokens（values / values-night 的 pace_w_*）
 * · 字体 → Space Mono 标签 / Space Grotesk 标题正文 / Doto 展示数字（仅 ≥36sp）
 * · 图标 → 与 PaceDotGlyph 同一套 16×16 点阵（tools/gen_widget_glyphs.py 生成）
 * · 状态 → 与 TrainStatusBadge 相同的「圆点 + 绿灯 / 黄灯 / 红灯 / 未评估」
 * · 结构 → 有边界的 surface + 1dp 发丝线，无阴影、无渐变
 *
 * 轻点打开应用；被拉伸时在标准卡片与单行条之间自动切换。
 */
class PaceWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        refresh(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        refresh(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_LOCALE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> refresh(context)
        }
    }

    private fun refresh(context: Context) {
        val pending = goAsync()
        val app = context.applicationContext
        Thread({
            try {
                PaceWidget.updateAll(app)
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }, "pace-widget").start()
    }
}

internal data class PaceTodayInfo(
    val title: String,
    val detail: String,
    val status: String?,
    val done: Boolean,
    val glyph: PaceDotGlyph,
    val iso: String
)

internal enum class PaceWidgetShape { Strip, Card }

internal data class PaceWidgetDate(val day: String, val month: String, val week: String)

internal object PaceWidget {
    /** 恢复灯圆点颜色，与 PaceN.Success / Warning / Accent 一致。 */
    const val LIGHT_GREEN = 0xFF4A9E5C.toInt()
    const val LIGHT_AMBER = 0xFFD4A843.toInt()
    const val LIGHT_RED = 0xFFD71921.toInt()
    const val LIGHT_NONE = 0xFF8C8C8C.toInt()

    private val WHITESPACE = Regex("\\s+")
    private val WEEKDAYS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    /** 与 app 内 TrainStatusBadge 一致的文案：绿灯 / 黄灯 / 红灯 / 未评估。 */
    fun statusLabel(status: String?): Pair<String, Int> = when (status) {
        "green" -> "绿灯" to LIGHT_GREEN
        "amber" -> "黄灯" to LIGHT_AMBER
        "red" -> "红灯" to LIGHT_RED
        else -> "未评估" to LIGHT_NONE
    }

    /**
     * 桌面按「名义格高」回报尺寸：1 格 ≈ 40–55dp，2 格 ≈ 100–110dp（实际渲染高度通常更大）。
     * 不足 100dp（1 格高）退化为单行条 2×1 / 4×1；其余都按 3×2 卡片排版。
     */
    fun shapeFor(minHeightDp: Int): PaceWidgetShape =
        if (minHeightDp in 1..99) PaceWidgetShape.Strip else PaceWidgetShape.Card

    /** 卡片宽度 ≥ 210dp 时才展示右侧 25×25 Glyph Matrix，避免窄卡片挤压标题。 */
    fun showsMatrix(minWidthDp: Int): Boolean = minWidthDp <= 0 || minWidthDp >= 210

    /** 单行条宽度 < 180dp 时只保留图标和标题。 */
    fun showsStatus(minWidthDp: Int): Boolean = minWidthDp <= 0 || minWidthDp >= 180

    /** ("24", "12月", "周四")；无法解析时返回 null。 */
    fun dateOf(iso: String): PaceWidgetDate? {
        val d = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return null
        val week = WEEKDAYS.getOrElse(d.dayOfWeek.value - 1) { "" }
        return PaceWidgetDate(d.dayOfMonth.toString(), "${d.monthValue}月", week)
    }

    /** 25×25 Glyph Matrix：与 app 首页 STATUS 矩阵同一映射（绿灯笑脸 / 黄灯声波 / 红灯 Live / 未评估心形）。 */
    fun matrixResFor(status: String?): Int = when (status) {
        "green" -> R.drawable.ic_wm_smiley
        "amber" -> R.drawable.ic_wm_sound
        "red" -> R.drawable.ic_wm_live
        else -> R.drawable.ic_wm_heart
    }

    /** 今日课表组件：完成时把矩阵换成点阵勾。 */
    fun matrixRes(info: PaceTodayInfo): Int =
        if (info.done) R.drawable.ic_wm_check else matrixResFor(info.status)

    /** 把某一天的课表翻译成小组件内容（纯函数，方便单测）。文案与首页 TODAY 段一致。 */
    fun infoFor(day: PlanDay, done: Boolean): PaceTodayInfo {
        val workout = day.items.firstOrNull()
        val rest = day.isRestDay
        val title = when {
            day.adjustedManual -> "${day.calendarTitle} · 暂缓"
            day.isNotice -> day.calendarTitle
            rest -> "休息日"
            workout?.type == "elliptical" -> "低冲击有氧"
            else -> day.role.ifBlank { day.calendarTitle }
        }.trim().ifBlank { "今日训练" }
        val rawDetail = when {
            day.isNotice -> day.dynDetail
            rest -> "今日不安排训练"
            day.adjustedManual -> "当前执行 · ${day.workoutDescription}"
            else -> day.workoutDescription
        }
        val detail = rawDetail.replace(WHITESPACE, " ").trim().ifBlank { "打开应用查看今日课表" }.take(96)
        val glyph = when {
            day.isNotice -> PaceDotGlyph.Calendar
            rest -> PaceDotGlyph.Moon
            else -> v4ActivityDot(workout?.type.orEmpty())
        }
        return PaceTodayInfo(title, detail, day.dynStatus, done, glyph, day.iso)
    }

    fun todayInfo(context: Context): PaceTodayInfo {
        val today = LocalDate.now().toString()
        var info = PaceTodayInfo("Pace Elite", "打开应用查看今日课表", null, false, PaceDotGlyph.Other, today)
        try {
            val store = PaceStore(context.applicationContext)
            val p = store.profile()
            info = if (p.onboarded) {
                val day = PlanEngine.generateWeeks(p, store.template(), store.data).dayForDate(today)
                    ?: p.dateNotice(today, store.data)
                infoFor(day, store.done(today))
            } else {
                PaceTodayInfo("Pace Elite", "打开应用完成引导", null, false, PaceDotGlyph.Other, today)
            }
        } catch (_: Exception) {
        }
        return info
    }

    fun views(context: Context, info: PaceTodayInfo, minWidthDp: Int, minHeightDp: Int): RemoteViews {
        val strip = shapeFor(minHeightDp) == PaceWidgetShape.Strip
        val v = RemoteViews(context.packageName, if (strip) R.layout.pace_widget_compact else R.layout.pace_widget)
        if (strip) {
            v.setImageViewResource(R.id.widget_c_glyph, glyphRes(info.glyph))
            v.setTextViewText(R.id.widget_c_title, info.title)
            if (showsStatus(minWidthDp)) {
                bindStatus(v, R.id.widget_c_dot, R.id.widget_c_check, R.id.widget_c_status, info)
            } else {
                v.setViewVisibility(R.id.widget_c_dot, View.GONE)
                v.setViewVisibility(R.id.widget_c_check, View.GONE)
                v.setViewVisibility(R.id.widget_c_status, View.GONE)
            }
        } else {
            v.setImageViewResource(R.id.widget_glyph, glyphRes(info.glyph))
            v.setTextViewText(R.id.widget_title, info.title)
            v.setTextViewText(R.id.widget_detail, info.detail)
            bindStatus(v, R.id.widget_status_dot, R.id.widget_status_check, R.id.widget_status, info)
            v.setImageViewResource(R.id.widget_matrix, matrixRes(info))
            v.setViewVisibility(R.id.widget_matrix, if (showsMatrix(minWidthDp)) View.VISIBLE else View.GONE)
            dateOf(info.iso)?.let { date ->
                // 排版日期锁：12月 · [Doto 24] · 周四（分隔点为 PaceT.Meta 常用间隔符）
                v.setTextViewText(R.id.widget_month, "${date.month} ·")
                v.setTextViewText(R.id.widget_day, date.day)
                v.setTextViewText(R.id.widget_week, "· ${date.week}")
            }
        }
        v.setContentDescription(R.id.widget_root, describe(info))
        v.setOnClickPendingIntent(R.id.widget_root, openApp(context))
        return v
    }

    fun glyphRes(glyph: PaceDotGlyph): Int = when (glyph) {
        PaceDotGlyph.Moon -> R.drawable.ic_widget_moon
        PaceDotGlyph.Calendar -> R.drawable.ic_widget_calendar
        PaceDotGlyph.Treadmill -> R.drawable.ic_widget_treadmill
        PaceDotGlyph.Elliptical -> R.drawable.ic_widget_elliptical
        PaceDotGlyph.Bike -> R.drawable.ic_widget_bike
        PaceDotGlyph.Strength -> R.drawable.ic_widget_strength
        PaceDotGlyph.Walk -> R.drawable.ic_widget_walk
        PaceDotGlyph.Swim -> R.drawable.ic_widget_swim
        PaceDotGlyph.Yoga -> R.drawable.ic_widget_yoga
        PaceDotGlyph.Run -> R.drawable.ic_widget_run
        else -> R.drawable.ic_widget_other
    }

    /** 从持久化状态重算并刷新所有桌面小组件（Tile / 提醒 / 周期更新 / 系统时间变化用）。 */
    fun updateAll(context: Context) {
        try {
            val ids = ids(context)
            if (ids.isEmpty()) return
            val mgr = AppWidgetManager.getInstance(context) ?: return
            val info = todayInfo(context)
            for (id in ids) {
                val (w, h) = optionsOf(mgr, id)
                mgr.updateAppWidget(id, views(context, info, w, h))
            }
        } catch (_: Exception) {
        }
    }

    /** 界面已经算好的今日课表直接推送，避免重复读盘与排课。 */
    fun push(context: Context, info: PaceTodayInfo) {
        try {
            val ids = ids(context)
            if (ids.isEmpty()) return
            val mgr = AppWidgetManager.getInstance(context) ?: return
            for (id in ids) {
                val (w, h) = optionsOf(mgr, id)
                mgr.updateAppWidget(id, views(context, info, w, h))
            }
        } catch (_: Exception) {
        }
    }

    private fun bindStatus(v: RemoteViews, dotId: Int, checkId: Int, textId: Int, info: PaceTodayInfo) {
        if (info.done) {
            v.setViewVisibility(dotId, View.GONE)
            v.setViewVisibility(checkId, View.VISIBLE)
            v.setTextViewText(textId, "已完成")
        } else {
            val (label, color) = statusLabel(info.status)
            v.setViewVisibility(checkId, View.GONE)
            v.setViewVisibility(dotId, View.VISIBLE)
            v.setImageViewResource(dotId, dotRes(color))
            v.setTextViewText(textId, label)
        }
    }

    fun dotRes(color: Int): Int = when (color) {
        LIGHT_GREEN -> R.drawable.pace_widget_dot_green
        LIGHT_AMBER -> R.drawable.pace_widget_dot_amber
        LIGHT_RED -> R.drawable.pace_widget_dot_red
        else -> R.drawable.pace_widget_dot_none
    }

    private fun describe(info: PaceTodayInfo): String {
        val state = if (info.done) "已完成" else statusLabel(info.status).first
        return "今日训练：${info.title}，$state。轻点打开 Pace Elite"
    }

    fun openApp(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun ids(context: Context): IntArray = try {
        val mgr = AppWidgetManager.getInstance(context) ?: return IntArray(0)
        mgr.getAppWidgetIds(ComponentName(context, PaceWidgetProvider::class.java)) ?: IntArray(0)
    } catch (_: Exception) {
        IntArray(0)
    }

    private fun optionsOf(mgr: AppWidgetManager, id: Int): Pair<Int, Int> {
        val o = try { mgr.getAppWidgetOptions(id) } catch (_: Exception) { null } ?: return 0 to 0
        return o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) to
            o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
    }
}
