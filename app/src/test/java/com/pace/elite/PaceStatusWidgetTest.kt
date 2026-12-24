package com.pace.elite

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PaceStatusWidgetTest {
    private val profile = Profile(onboarded = true, baseHrv = 65, baseRhr = 52)

    private fun day(
        status: String? = "amber",
        score: Int = 85,
        items: List<PlanItem> = listOf(PlanItem("rest", "全休", "全休"))
    ) = PlanDay(
        iso = "2026-12-24", dow = "四", role = "恢复优先", tone = "rest",
        rawItems = items, items = items, dynStatus = status, dynScore = score
    )

    private fun healthRow(
        date: String = "2026-12-24", hrv: Double = 66.0, rhr: Double = 50.0,
        sleepH: Double = 7.3, sleepScore: Int = 77
    ) = JSONObject().put("date", date).put("hrv", hrv).put("rhr", rhr)
        .put("sleepH", sleepH).put("sleepScore", sleepScore)

    private fun state(
        daily: JSONObject? = null,
        health: JSONArray? = null,
        trainingStatus: Any? = null
    ): JSONObject {
        val garmin = JSONObject()
        if (health != null) garmin.put("health", health)
        if (trainingStatus != null) garmin.put("trainingStatus", trainingStatus)
        val s = JSONObject()
        if (daily != null) s.put("daily", daily)
        s.put("garmin", garmin)
        return s
    }

    private fun history(n: Int, hrv: Double, rhr: Double): JSONArray {
        val arr = JSONArray()
        val today = LocalDate.parse("2026-12-24")
        for (i in 0 until n) arr.put(healthRow(date = today.minusDays(i.toLong()).toString(), hrv = hrv, rhr = rhr))
        return arr
    }

    /* ---------- 头部文案（与首页 STATUS 段一致） ---------- */

    @Test fun headlineMatchesHomeStatusSection() {
        assertEquals("今天好好休息", PaceStatusWidget.headlineFor("red", rest = true, notice = false))
        assertEquals("优先恢复", PaceStatusWidget.headlineFor("red", rest = false, notice = false))
        assertEquals("调整今天的节奏", PaceStatusWidget.headlineFor("amber", rest = false, notice = false))
        assertEquals("恢复指标正常", PaceStatusWidget.headlineFor("green", rest = false, notice = true))
        assertEquals("今天是休息日", PaceStatusWidget.headlineFor("green", rest = true, notice = false))
        assertEquals("恢复正常", PaceStatusWidget.headlineFor("green", rest = false, notice = false))
        assertEquals("今天感觉如何？", PaceStatusWidget.headlineFor(null, rest = false, notice = false))
    }

    /* ---------- 25×25 LED 面板几何 ---------- */

    @Test fun ledFieldAndRingGeometry() {
        assertEquals(481, PaceLedPanel.field.size)
        assertEquals(60, PaceLedPanel.ring.size)
        val first = PaceLedPanel.ring.first()
        assertEquals(12, first % 25)
        assertTrue(first / 25 <= 1)
    }

    @Test fun ringLightsOneDotPerPoint() {
        assertEquals(0, PaceLedPanel.litRing(null))
        assertEquals(0, PaceLedPanel.litRing(0))
        assertEquals(30, PaceLedPanel.litRing(50))
        assertEquals(51, PaceLedPanel.litRing(85))
        assertEquals(60, PaceLedPanel.litRing(100))
        assertEquals(60, PaceLedPanel.litRing(130))
    }

    @Test fun litCellsCombineRingAndLedDigits() {
        assertEquals(85, PaceLedPanel.litCells(85).size)
        assertEquals(51, PaceLedPanel.litCells(85).count { it in PaceLedPanel.ring.toSet() })
        assertEquals(3, PaceLedPanel.litCells(null).size)
    }

    /* ---------- 点阵条：14 粒 / 四舍五入 ---------- */

    @Test fun barLightsRoundedShareOfTenCells() {
        assertEquals(0, PaceStatusWidget.barLit(null))
        assertEquals(0, PaceStatusWidget.barLit(0))
        assertEquals(5, PaceStatusWidget.barLit(50))
        assertEquals(8, PaceStatusWidget.barLit(77))
        assertEquals(9, PaceStatusWidget.barLit(85))
        assertEquals(10, PaceStatusWidget.barLit(96))
        assertEquals(10, PaceStatusWidget.barLit(99))
        assertEquals(10, PaceStatusWidget.barLit(100))
        assertEquals(10, PaceStatusWidget.barLit(140))
    }

    @Test fun redCursorSitsOnTheLastLitRingLed() {
        assertNull(PaceLedPanel.headCell(null))
        assertNull(PaceLedPanel.headCell(0))
        assertEquals(PaceLedPanel.ring[50], PaceLedPanel.headCell(85))   // 51 lit → index 50
        assertEquals(PaceLedPanel.ring[59], PaceLedPanel.headCell(100))  // full ring → last
        assertTrue(PaceLedPanel.headCell(85) in PaceLedPanel.ring.toList())
    }

    @Test fun barsOnlyFitOnFourColumnCards() {
        assertTrue(PaceStatusWidget.showsBars(0))
        assertTrue(PaceStatusWidget.showsBars(368))   // 4×2, as reported by the launcher
        assertTrue(PaceStatusWidget.showsBars(300))
        assertFalse(PaceStatusWidget.showsBars(299))
        assertFalse(PaceStatusWidget.showsBars(276))  // 3×2
    }

    @Test fun numberTextFormatsDigitsAndMissingValues() {
        assertEquals("—", PaceStatusWidget.numberText(null))
        assertEquals("66", PaceStatusWidget.numberText(66.4, 0))
        assertEquals("51", PaceStatusWidget.numberText(51.0, 0))
        assertEquals("7.3", PaceStatusWidget.numberText(7.3, 1))
        assertEquals("21", PaceStatusWidget.numberText(21.0))
    }

    @Test fun levelColorUsesBatteryThresholds() {
        assertEquals(PaceWidget.LIGHT_NONE, PaceStatusWidget.levelColor(null))
        assertEquals(PaceWidget.LIGHT_GREEN, PaceStatusWidget.levelColor(80))
        assertEquals(PaceWidget.LIGHT_GREEN, PaceStatusWidget.levelColor(100))
        assertEquals(PaceWidget.LIGHT_AMBER, PaceStatusWidget.levelColor(79))
        assertEquals(PaceWidget.LIGHT_AMBER, PaceStatusWidget.levelColor(60))
        assertEquals(PaceWidget.LIGHT_RED, PaceStatusWidget.levelColor(59))
        assertEquals(PaceWidget.LIGHT_RED, PaceStatusWidget.levelColor(0))
    }

    /* ---------- 当天记录合并 ---------- */

    @Test fun dailyRecordOverridesGarminHealthRow() {
        val daily = JSONObject().put("2026-12-24", JSONObject().put("hrv", 70).put("rhr", 51))
        val health = JSONArray().put(healthRow())
        val rec = PaceStatusWidget.mergedRecord(state(daily = daily, health = health), "2026-12-24")
        assertNotNull(rec)
        assertEquals(70.0, rec!!.optDouble("hrv"), 0.0)
        assertEquals(51.0, rec.optDouble("rhr"), 0.0)
        assertEquals(7.3, rec.optDouble("sleepH"), 0.0)
    }

    @Test fun missingRecordReturnsNull() {
        assertNull(PaceStatusWidget.mergedRecord(state(), "2026-12-24"))
        val health = JSONArray().put(healthRow(date = "2026-12-23"))
        assertNull(PaceStatusWidget.mergedRecord(state(health = health), "2026-12-24"))
    }

    /* ---------- 三条健康点阵条 ---------- */

    @Test fun barsFallBackToProfileBaselineWithoutHistory() {
        // 只有今天一行 → Garmin 滚动基线不足（hrvDays<14 / rhrDays<7），退回资料基准：baseHrv 65 / baseRhr 52
        val s = state(health = JSONArray().put(healthRow(hrv = 65.0, rhr = 52.0, sleepH = 7.3, sleepScore = 77)))
        val bars = PaceStatusWidget.healthBars(s, profile, "2026-12-24", PaceStatusWidget.mergedRecord(s, "2026-12-24"))
        assertEquals(listOf("HRV", "静息心率", "睡眠"), bars.map { it.label })
        assertEquals(listOf("65", "52", "7.3"), bars.map { it.num })
        assertEquals(listOf("ms", "bpm", "h"), bars.map { it.unit })
        assertEquals(listOf(100, 100, 77), bars.map { it.level })
    }

    @Test fun barsUseGarminRollingBaselineWhenEnoughDays() {
        // 20 天历史：基线 HRV 60 / 静息 50；今天 HRV 54（90%）、静息 50（100%）
        val arr = history(20, hrv = 60.0, rhr = 50.0)
        arr.put(0, healthRow(hrv = 54.0, rhr = 50.0, sleepH = 7.3, sleepScore = 77))
        val s = state(health = arr)
        val bars = PaceStatusWidget.healthBars(s, profile, "2026-12-24", PaceStatusWidget.mergedRecord(s, "2026-12-24"))
        assertEquals("54", bars[0].num)
        assertEquals("ms", bars[0].unit)
        assertEquals(90, bars[0].level)
        assertEquals(100, bars[1].level)
        assertEquals(77, bars[2].level)
    }

    @Test fun rhrBarIsInvertedAndClamped() {
        // 静息心率高于基线 → 电量下降；高于基线很多 → 夹到 0
        val s = state(health = JSONArray().put(healthRow(hrv = 65.0, rhr = 65.0)))
        val bars = PaceStatusWidget.healthBars(s, profile, "2026-12-24", PaceStatusWidget.mergedRecord(s, "2026-12-24"))
        assertEquals(80, bars[1].level)   // 52 / 65 = 80%
    }

    @Test fun sleepFallsBackToHoursWhenNoSleepScore() {
        val row = JSONObject().put("date", "2026-12-24").put("hrv", 65).put("rhr", 52).put("sleepH", 6.0)
        val s = state(health = JSONArray().put(row))
        val bars = PaceStatusWidget.healthBars(s, profile, "2026-12-24", PaceStatusWidget.mergedRecord(s, "2026-12-24"))
        assertEquals("6.0", bars[2].num)
        assertEquals("h", bars[2].unit)
        assertEquals(75, bars[2].level)   // 6h / 8h
    }

    @Test fun missingMetricsGiveDashAndNoLevel() {
        val bars = PaceStatusWidget.healthBars(state(), profile, "2026-12-24", null)
        assertEquals(listOf("—", "—", "—"), bars.map { it.num })
        assertEquals(listOf(null, null, null), bars.map { it.level })
    }

    /* ---------- infoFor ---------- */

    @Test fun statusInfoShowsScoreHeadlineAndBars() {
        val daily = JSONObject().put("2026-12-24", JSONObject().put("hrv", 70).put("rhr", 51))
        val health = JSONArray().put(healthRow())
        val info = PaceStatusWidget.infoFor(state(daily = daily, health = health), profile, day())
        assertEquals("amber", info.status)
        assertEquals(Integer.valueOf(85), info.score)
        assertEquals("调整今天的节奏", info.headline)
        assertEquals("HRV", info.bars[0].label)
        assertEquals("70", info.bars[0].num)
        assertEquals("51", info.bars[1].num)
        assertEquals("7.3", info.bars[2].num)
        assertEquals(77, info.bars[2].level)
        assertEquals("2026-12-24", info.iso)
    }

    @Test fun noRecordMeansNoScoreAndEmptyBars() {
        val info = PaceStatusWidget.infoFor(state(), profile, day())
        assertEquals("amber", info.status)
        assertNull(info.score)
        assertEquals("调整今天的节奏", info.headline)
        assertTrue(info.bars.all { it.level == null && it.num == "—" })
    }

    @Test fun noAssessmentHasNoScoreAndAsksForData() {
        val info = PaceStatusWidget.infoFor(state(), profile, day(status = null, score = 100))
        assertNull(info.score)
        assertEquals("今天感觉如何？", info.headline)
    }
}
