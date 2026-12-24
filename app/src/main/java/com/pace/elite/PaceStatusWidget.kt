package com.pace.elite

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * 「今日状态」桌面小组件：一块 25×25 的 LED Glyph 面板就是主角。
 *
 * · 未点亮的 LED → 静态 25×25 灯阵（ic_wm_field，@color/pace_w_matrix_dim，跟随系统深浅色）
 * · 点亮的环     → 恢复分刻度：从 12 点顺时针点亮 round(score% × 60) 颗 LED
 * · 点亮的字     → 环内 5×7 点阵数字（分数未知时显示一枚短横）
 * · 呼吸动效     → ViewFlipper 在 100% / 55% 两个灯阵帧之间缓慢交叉淡化（2.2 s）
 * · 文字         → STATUS、状态圆点 + 绿灯/黄灯/红灯、一行头条、一行等宽健康数据
 */
class PaceStatusWidgetProvider : AppWidgetProvider() {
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
                PaceStatusWidget.updateAll(app)
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }, "pace-status-widget").start()
    }
}

/** 一条健康读数：label / Doto 展示数字 / 单位 / 0..100 的“电量”（相对个人基线或睡眠分，null = 无数据）。 */
internal data class PaceHealthBar(val label: String, val num: String, val unit: String, val level: Int?)

internal data class PaceStatusInfo(
    val status: String?,     // green / amber / red / null
    val score: Int?,         // 0..100；今日没有 HRV / 静息心率记录时为 null
    val headline: String,    // 调整今天的节奏 / 今天是休息日 / …
    val bars: List<PaceHealthBar>,  // 永远是 3 条：HRV / 静息心率 / 睡眠
    val iso: String
)

/** 25×25 LED Glyph 面板的几何：灯环、点阵数字与位图绘制。 */
internal object PaceLedPanel {
    const val N = 25
    const val PANEL_DP = 120
    private const val RING_LO = 11.6f
    private const val LIMIT = 12.3f

    private val DIGITS: Map<Char, Array<String>> = mapOf(
        '0' to arrayOf("01110", "10001", "10011", "10101", "11001", "10001", "01110"),
        '1' to arrayOf("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
        '2' to arrayOf("01110", "10001", "00001", "00010", "00100", "01000", "11111"),
        '3' to arrayOf("11110", "00001", "00001", "01110", "00001", "00001", "11110"),
        '4' to arrayOf("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
        '5' to arrayOf("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
        '6' to arrayOf("00110", "01000", "10000", "11110", "10001", "10001", "01110"),
        '7' to arrayOf("11111", "00001", "00010", "00100", "01000", "01000", "01000"),
        '8' to arrayOf("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
        '9' to arrayOf("01110", "10001", "10001", "01111", "00001", "00010", "01100"),
        '-' to arrayOf("00000", "00000", "00000", "01110", "00000", "00000", "00000")
    )

    /** 圆内全部 25×25 格子（y*25+x）。 */
    val field: IntArray = (0 until N * N).filter { i ->
        val dx = i % N - 12
        val dy = i / N - 12
        dx * dx + dy * dy <= LIMIT * LIMIT
    }.toIntArray()

    /** 最外圈 LED，从 12 点顺时针排序（分数刻度环）。 */
    val ring: IntArray = field.filter { i ->
        hypot((i % N - 12).toFloat(), (i / N - 12).toFloat()) >= RING_LO
    }.sortedBy { i ->
        val a = Math.toDegrees(atan2((i % N - 12).toDouble(), -(i / N - 12).toDouble()))
        (a + 360.0) % 360.0
    }.toIntArray()

    /** 点亮多少颗环上 LED：round(score% × ring.size)。 */
    fun litRing(score: Int?): Int =
        if (score == null) 0 else ((score.coerceIn(0, 100) * ring.size + 50) / 100)

    /** 点亮的所有格子：刻度环 + 5×7 点阵数字（分数未知时是一枚短横）。 */
    fun litCells(score: Int?): Set<Int> {
        val out = HashSet<Int>()
        val lit = litRing(score)
        for (k in 0 until lit) out.add(ring[k])
        val text = score?.toString() ?: "-"
        val cols = text.length * 6 - 1
        var cx = (N - cols) / 2
        val y0 = 9
        for (ch in text) {
            val glyph = DIGITS[ch] ?: continue
            for (r in 0 until 7) for (c in 0 until 5) {
                if (glyph[r][c] == '1') out.add((y0 + r) * N + cx + c)
            }
            cx += 6
        }
        return out
    }

    /** 红色游标：刻度环上最后一颗点亮的 LED（环为空时没有游标）。 */
    fun headCell(score: Int?): Int? {
        val n = litRing(score)
        return if (n <= 0) null else ring[n - 1]
    }

    private fun drawCells(px: Int, cells: Collection<Int>, alpha: Int, radiusScale: Float = 1f): Bitmap {
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ALPHA_8)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            this.alpha = alpha
        }
        val cell = px / N.toFloat()
        val r = cell * 0.285f * radiusScale
        for (i in cells) {
            val x = i % N
            val y = i / N
            canvas.drawCircle((x + 0.5f) * cell, (y + 0.5f) * cell, r, paint)
        }
        return bmp
    }

    /** ALPHA_8 掩码位图：只画点亮的 LED（ImageView 用 android:tint 着色，黑白随深浅色）。 */
    fun bitmap(px: Int, score: Int?, alpha: Int): Bitmap = drawCells(px, litCells(score), alpha)

    /** 只画一枚 LED 的掩码位图：环头红色游标（略大 15%）。 */
    fun headBitmap(px: Int, score: Int?): Bitmap {
        val head = headCell(score) ?: return drawCells(px, emptyList(), 255)
        return drawCells(px, listOf(head), 255, radiusScale = 1.15f)
    }
}

internal object PaceStatusWidget {
    const val BAR_DOTS = 10

    private val BAR_ICON_IDS = intArrayOf(R.id.widget_b1_icon, R.id.widget_b2_icon, R.id.widget_b3_icon)
    private val BAR_LABEL_IDS = intArrayOf(R.id.widget_b1_label, R.id.widget_b2_label, R.id.widget_b3_label)
    private val BAR_NUM_IDS = intArrayOf(R.id.widget_b1_num, R.id.widget_b2_num, R.id.widget_b3_num)
    private val BAR_UNIT_IDS = intArrayOf(R.id.widget_b1_unit, R.id.widget_b2_unit, R.id.widget_b3_unit)
    private val BAR_PCT_IDS = intArrayOf(R.id.widget_b1_pct, R.id.widget_b2_pct, R.id.widget_b3_pct)
    private val BAR_DOT_IDS: Array<IntArray> = arrayOf(
        intArrayOf(R.id.widget_b1_d0, R.id.widget_b1_d1, R.id.widget_b1_d2, R.id.widget_b1_d3, R.id.widget_b1_d4, R.id.widget_b1_d5, R.id.widget_b1_d6, R.id.widget_b1_d7, R.id.widget_b1_d8, R.id.widget_b1_d9),
        intArrayOf(R.id.widget_b2_d0, R.id.widget_b2_d1, R.id.widget_b2_d2, R.id.widget_b2_d3, R.id.widget_b2_d4, R.id.widget_b2_d5, R.id.widget_b2_d6, R.id.widget_b2_d7, R.id.widget_b2_d8, R.id.widget_b2_d9),
        intArrayOf(R.id.widget_b3_d0, R.id.widget_b3_d1, R.id.widget_b3_d2, R.id.widget_b3_d3, R.id.widget_b3_d4, R.id.widget_b3_d5, R.id.widget_b3_d6, R.id.widget_b3_d7, R.id.widget_b3_d8, R.id.widget_b3_d9)
    )
    private val EMPTY_BARS = listOf(
        PaceHealthBar("HRV", "—", "ms", null),
        PaceHealthBar("静息心率", "—", "bpm", null),
        PaceHealthBar("睡眠", "—", "h", null)
    )
    private val EMPTY = PaceStatusInfo(null, null, "今天感觉如何？", EMPTY_BARS, "")

    /** 与首页 STATUS 段一致的头条文案。 */
    fun headlineFor(status: String?, rest: Boolean, notice: Boolean): String = when (status) {
        "red" -> if (rest) "今天好好休息" else "优先恢复"
        "amber" -> "调整今天的节奏"
        "green" -> if (notice) "恢复指标正常" else if (rest) "今天是休息日" else "恢复正常"
        else -> "今天感觉如何？"
    }

    /** Doto 展示数字：缺失 → "—"；digits 控制小数位。 */
    fun numberText(value: Double?, digits: Int = 0): String {
        if (value == null || !value.isFinite()) return "—"
        return if (digits <= 0) value.roundToInt().toString() else String.format(Locale.US, "%.${digits}f", value)
    }

    /** 点阵条 / 百分比的“电量”颜色：≥80 绿，60–79 琥珀，<60 红，无数据灰（PaceN.Success / Warning / Accent）。 */
    fun levelColor(level: Int?): Int = when {
        level == null -> PaceWidget.LIGHT_NONE
        level >= 80 -> PaceWidget.LIGHT_GREEN
        level >= 60 -> PaceWidget.LIGHT_AMBER
        else -> PaceWidget.LIGHT_RED
    }

    /** 10 格点阵条点亮几格：round(level% × 10)。 */
    fun barLit(level: Int?): Int = if (level == null) 0 else ((level.coerceIn(0, 100) * BAR_DOTS + 50) / 100)

    /** 卡片宽度 ≥ 300dp（4 列）时才放得下点阵条；3×2 窄卡片只显示读数。 */
    fun showsBars(minWidthDp: Int): Boolean = minWidthDp <= 0 || minWidthDp >= 300

    /** 当天记录 = Garmin health 行 + 手填 daily 行（手填优先）。 */
    fun mergedRecord(state: JSONObject, iso: String): JSONObject? {
        var out: JSONObject? = null
        val health = state.optJSONObject("garmin")?.optJSONArray("health")
        if (health != null) {
            for (i in 0 until health.length()) {
                val row = health.optJSONObject(i) ?: continue
                if (row.optString("date", "") == iso) {
                    out = JSONObject(row.toString())
                    break
                }
            }
        }
        val daily = state.optJSONObject("daily")?.optJSONObject(iso)
        if (daily != null) {
            val merged = out ?: JSONObject()
            val it = daily.keys()
            while (it.hasNext()) {
                val k = it.next()
                merged.put(k, daily.opt(k))
            }
            out = merged
        }
        return out
    }

    /**
     * 三条“电量”点阵条（0..100）：
     * · HRV      = 今日 HRV ÷ 个人基线（Garmin ≥14 天滚动中位数，否则资料里的基准值）
     * · 静息心率 = 个人基线 ÷ 今日静息心率（越低越“满”）
     * · 睡眠     = Garmin 睡眠分（没有睡眠分时用 睡眠小时 ÷ 8h）
     */
    fun healthBars(state: JSONObject, profile: Profile, iso: String, rec: JSONObject?): List<PaceHealthBar> {
        val baseline = PlanAdapt.healthBaseline(state, iso)
        val hrvValue = CoachKnowledge.num(rec, "hrv")?.takeIf { it > 0 }
        val rhrValue = CoachKnowledge.num(rec, "rhr")?.takeIf { it > 0 }
        val sleepH = CoachKnowledge.num(rec, "sleepH")?.takeIf { it > 0 }
        val sleepScore = CoachKnowledge.num(rec, "sleepScore")?.takeIf { it > 0 }

        val hrvBase = baseline.hrvMedian?.takeIf { baseline.hrvDays >= 14 && it > 0 }
            ?: profile.baseHrv.toDouble().takeIf { it > 0 }
        val rhrBase = baseline.rhrMean?.takeIf { baseline.rhrDays >= 7 && it > 0 }
            ?: profile.baseRhr.toDouble().takeIf { it > 0 }

        val hrvLevel = if (hrvValue != null && hrvBase != null) (hrvValue / hrvBase * 100).roundToInt().coerceIn(0, 100) else null
        val rhrLevel = if (rhrValue != null && rhrBase != null && rhrBase > 0) (rhrBase / rhrValue * 100).roundToInt().coerceIn(0, 100) else null
        val sleepLevel = when {
            sleepScore != null -> sleepScore.roundToInt().coerceIn(0, 100)
            sleepH != null -> (sleepH / 8.0 * 100).roundToInt().coerceIn(0, 100)
            else -> null
        }
        val sleepNum = when {
            sleepH != null -> numberText(sleepH, 1)
            sleepScore != null -> numberText(sleepScore, 0)
            else -> "—"
        }
        val sleepUnit = if (sleepH != null) "h" else if (sleepScore != null) "分" else "h"
        return listOf(
            PaceHealthBar("HRV", numberText(hrvValue, 0), "ms", hrvLevel),
            PaceHealthBar("静息心率", numberText(rhrValue, 0), "bpm", rhrLevel),
            PaceHealthBar("睡眠", sleepNum, sleepUnit, sleepLevel)
        )
    }

    /** 把状态数据翻译成小组件内容（纯函数，JSONObject 输入，便于单测）。 */
    fun infoFor(state: JSONObject, profile: Profile, day: PlanDay): PaceStatusInfo {
        val iso = day.iso
        val rec = mergedRecord(state, iso)
        val status = day.dynStatus
        val hasData = PlanEngine.hasPrimaryMetrics(rec)
        val score = if (status != null && hasData) day.dynScore.coerceIn(0, 100) else null
        val headline = headlineFor(status, day.isRestDay, day.isNotice)
        return PaceStatusInfo(status, score, headline, healthBars(state, profile, iso, rec), iso)
    }

    fun todayInfo(context: Context): PaceStatusInfo {
        val today = LocalDate.now().toString()
        var info = EMPTY.copy(iso = today)
        try {
            val store = PaceStore(context.applicationContext)
            val p = store.profile()
            if (p.onboarded) {
                val day = PlanEngine.generateWeeks(p, store.template(), store.data).dayForDate(today)
                    ?: p.dateNotice(today, store.data)
                info = infoFor(store.data, p, day)
            }
        } catch (_: Exception) {
        }
        return info
    }

    fun views(context: Context, info: PaceStatusInfo, minWidthDp: Int, minHeightDp: Int): RemoteViews {
        val strip = PaceWidget.shapeFor(minHeightDp) == PaceWidgetShape.Strip
        if (strip) return stripViews(context, info, minWidthDp)
        val v = RemoteViews(context.packageName, R.layout.pace_status_widget)

        val (label, color) = PaceWidget.statusLabel(info.status)
        v.setImageViewResource(R.id.widget_status_dot, PaceWidget.dotRes(color))
        v.setTextViewText(R.id.widget_status, label)

        // 呼吸灯阵：两帧 ALPHA_8 掩码，ImageView 的 android:tint=@color/pace_w_display 负责黑白随深浅色；
        // 环头红色游标是单独一枚掩码位图，android:tint=@color/pace_w_red。
        val px = (PaceLedPanel.PANEL_DP * context.resources.displayMetrics.density).roundToInt().coerceAtLeast(32)
        v.setImageViewBitmap(R.id.widget_led_a, PaceLedPanel.bitmap(px, info.score, 255))
        v.setImageViewBitmap(R.id.widget_led_b, PaceLedPanel.bitmap(px, info.score, 140))
        v.setInt(R.id.widget_led_a, "setColorFilter", color)
        v.setInt(R.id.widget_led_b, "setColorFilter", color)
        v.setImageViewBitmap(R.id.widget_led_head, PaceLedPanel.headBitmap(px, info.score))
        v.setViewVisibility(R.id.widget_unit, if (info.score != null) View.VISIBLE else View.GONE)

        v.setTextViewText(R.id.widget_headline, info.headline)
        bindBars(v, info.bars)
        val barVis = if (showsBars(minWidthDp)) View.VISIBLE else View.GONE
        v.setViewVisibility(R.id.widget_b1_bar, barVis)
        v.setViewVisibility(R.id.widget_b2_bar, barVis)
        v.setViewVisibility(R.id.widget_b3_bar, barVis)

        PaceWidget.dateOf(info.iso)?.let { d ->
            v.setTextViewText(R.id.widget_date, "${d.month} · ${d.day} · ${d.week}")
        }
        v.setContentDescription(R.id.widget_root, describe(info))
        v.setOnClickPendingIntent(R.id.widget_root, PaceWidget.openApp(context))
        return v
    }

    private fun bindBars(v: RemoteViews, bars: List<PaceHealthBar>) {
        for (i in 0 until 3) {
            val bar = bars.getOrNull(i) ?: PaceHealthBar("", "—", "", null)
            v.setTextViewText(BAR_LABEL_IDS[i], bar.label)
            v.setTextViewText(BAR_NUM_IDS[i], bar.num)
            v.setTextViewText(BAR_UNIT_IDS[i], bar.unit)
            v.setTextViewText(BAR_PCT_IDS[i], bar.level?.let { "$it%" } ?: "—")
            val color = levelColor(bar.level)
            v.setTextColor(BAR_PCT_IDS[i], color)
            v.setInt(BAR_ICON_IDS[i], "setColorFilter", color)
            val lit = barLit(bar.level)
            val fill = PaceWidget.dotRes(color)
            for (k in 0 until BAR_DOTS) {
                v.setImageViewResource(BAR_DOT_IDS[i][k], if (k < lit) fill else R.drawable.pace_widget_dot_dim)
            }
        }
    }

    private fun stripViews(context: Context, info: PaceStatusInfo, minWidthDp: Int): RemoteViews {
        val v = RemoteViews(context.packageName, R.layout.pace_status_widget_compact)
        v.setTextViewText(R.id.widget_s_score, info.score?.let { "$it 分" } ?: "— 分")
        v.setTextViewText(R.id.widget_s_headline, info.headline)
        if (PaceWidget.showsStatus(minWidthDp)) {
            val (label, color) = PaceWidget.statusLabel(info.status)
            v.setImageViewResource(R.id.widget_s_dot, PaceWidget.dotRes(color))
            v.setTextViewText(R.id.widget_s_status, label)
        } else {
            v.setViewVisibility(R.id.widget_s_dot, View.GONE)
            v.setViewVisibility(R.id.widget_s_status, View.GONE)
        }
        v.setContentDescription(R.id.widget_root, describe(info))
        v.setOnClickPendingIntent(R.id.widget_root, PaceWidget.openApp(context))
        return v
    }

    private fun describe(info: PaceStatusInfo): String {
        val state = PaceWidget.statusLabel(info.status).first
        val score = info.score?.let { "，恢复分 $it 分" }.orEmpty()
        return "今日状态：$state$score，${info.headline}。轻点打开 Pace Elite"
    }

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

    /** 界面已经算好的状态直接推送，避免重复读盘与排课。 */
    fun push(context: Context, info: PaceStatusInfo) {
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

    private fun ids(context: Context): IntArray = try {
        val mgr = AppWidgetManager.getInstance(context) ?: return IntArray(0)
        mgr.getAppWidgetIds(ComponentName(context, PaceStatusWidgetProvider::class.java)) ?: IntArray(0)
    } catch (_: Exception) {
        IntArray(0)
    }

    private fun optionsOf(mgr: AppWidgetManager, id: Int): Pair<Int, Int> {
        val o = try { mgr.getAppWidgetOptions(id) } catch (_: Exception) { null } ?: return 0 to 0
        return o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) to
            o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
    }
}
