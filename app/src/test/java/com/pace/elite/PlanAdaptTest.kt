package com.pace.elite

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** 1 倒排周期化 / 2 自适应剂量 / 3 评判回流 / 4 EWMA / 5 动态基线 / 6+12 锚点 / 7 专项化 / 11 缓存 */
class PlanAdaptTest {
    private val today: LocalDate = LocalDate.now()
    private val monday: LocalDate = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    private val iso = today.toString()
    private val template = TemplatePlan()

    private fun prof(goal: String = "全马 4:00", weeks: Long = 16, train: List<Int> = (0..6).toList(), long: Int = 5, quality: Int = 2,
                     start: LocalDate = monday) =
        testProfile(goal = goal, goalDate = monday.plusWeeks(weeks).toString(), startDate = start.toString(),
            trainDays = train, longDay = long, qualityDay = quality)

    private fun weeks(p: Profile, state: JSONObject = JSONObject()) = PlanEngine.generateWeeks(p, template, state)

    // ───────── 1. 倒排周期化 ─────────

    @Test fun taperAndDeloadAreAnchoredToRaceDay() {
        val w = weeks(prof(weeks = 16))
        assertEquals(17, w.size)
        assertEquals("比赛周", w.last().label.substringAfter("· ").trim())
        assertEquals("减量期", w[w.size - 2].label.substringAfter("· "))
        // 第 4/8/12 周是减量周（index 3/7/11），第一个周期周不是减量周
        assertEquals("减量周", w[3].label.substringAfter("· "))
        assertEquals("减量周", w[7].label.substringAfter("· "))
        assertEquals("减量周", w[11].label.substringAfter("· "))
        assertFalse(w[0].label.contains("减量"))
        // 同一目标日往前挪一周，减量周/减量期跟着比赛日一起挪
        val moved = weeks(prof(weeks = 15))
        assertEquals("减量期", moved[moved.size - 2].label.substringAfter("· "))
        assertTrue(moved.last().label.endsWith("比赛周"))
    }

    @Test fun deloadAndTaperKeepShortQualityInsteadOfCancellingIt() {
        val p = prof()
        val w = weeks(p)
        val wedDeload = w[3].days.first { LocalDate.parse(it.iso).dayOfWeek.value - 1 == 2 }
        assertTrue("deload 周保留质量课", TrainingSafety.isQuality(wedDeload))
        val spec = wedDeload.items.flatMap { it.segs }.filter { it.zone in setOf("z3", "z4") }
        assertTrue(spec.isNotEmpty())
        val normalWed = w[2].days.first { LocalDate.parse(it.iso).dayOfWeek.value - 1 == 2 }
        val normalReps = normalWed.items.flatMap { it.segs }.count { it.zone == "z3" || it.zone == "z4" }
        assertTrue("减量周组数更少", spec.size < normalReps)
    }

    // ───────── 2. 自适应剂量 ─────────

    private fun doneWeek(ws: LocalDate, days: IntRange = 0..6): JSONObject {
        val done = JSONObject()
        for (i in days) done.put(ws.plusDays(i.toLong()).toString(), true)
        return done
    }

    @Test fun fullAdherenceRaisesNextWeekVolumeAndMissedQualityHoldsItBack() {
        val lastMonday = monday.minusWeeks(1)
        val started = prof(start = monday.minusWeeks(2))   // 让“上周”落在计划期内
        val base = JSONObject()
        val good = JSONObject().put("done", doneWeek(lastMonday))

        fun e1Minutes(st: JSONObject): Int = weeks(started, st).flatMap { it.days }
            .filter { it.iso > iso && it.dynStatus == null }
            .mapNotNull { d -> d.items.singleOrNull()?.takeIf { it.title.startsWith("E1 ") } }
            .first().segs.sumOf { it.min }

        val plain = e1Minutes(base)
        val raised = e1Minutes(good)
        assertTrue("完成度 100% 后下一周 E1 应递增（$raised > $plain）", raised > plain)

        // 上周质量课欠账：不递增，并按“顺延”回退一档
        val missed = JSONObject().put("done", doneWeek(lastMonday))
            .put("dayReviews", JSONObject().put(lastMonday.plusDays(2).toString(), JSONObject().put("verdict", "未完成")))
        val held = e1Minutes(missed)
        assertTrue("缺质量课后不应继续递增（$held < $raised）", held < raised)
    }

    @Test fun reviewVerdictAndRecoverySignalsDriveTheRules() {
        val perfect = WeekSignal(1.0, 0, 0, 0, 0, false)
        val over = WeekSignal(1.0, 0, 1, 0, 0, false)
        val heavy = WeekSignal(1.0, 2, 0, 0, 0, false)
        val poor = WeekSignal(0.4, 0, 0, 0, 0, false)
        val partial = WeekSignal(1.0, 0, 0, 2, 0, false)
        assertEquals(1, PlanAdapt.nextGrowth(0, perfect))
        assertEquals(2, PlanAdapt.nextGrowth(1, perfect))
        assertEquals(2, PlanAdapt.nextGrowth(2, perfect))
        assertEquals(0, PlanAdapt.nextGrowth(2, heavy))       // 两天红灯 → 清零
        assertEquals(1, PlanAdapt.nextGrowth(2, over))        // 超量 → 回退一档
        assertEquals(1, PlanAdapt.nextGrowth(2, poor))        // 完成度 <60% → 回退一档
        assertEquals(2, PlanAdapt.nextGrowth(2, partial))     // 2 次部分完成 → 不涨也不跌
        assertEquals(1.0, PlanAdapt.nextFactor(perfect), 0.001)
        assertEquals(0.9, PlanAdapt.nextFactor(over), 0.001)
        assertEquals(0.9, PlanAdapt.nextFactor(poor), 0.001)
        assertEquals(0.95, PlanAdapt.nextFactor(partial), 0.001)
    }

    // ───────── 3. 评判回流（状态 → 下周课表） ─────────

    @Test fun overshootReviewShrinksTheFollowingWeek() {
        val lastMonday = monday.minusWeeks(1)
        val st = JSONObject().put("done", doneWeek(lastMonday))
            .put("dayReviews", JSONObject().put(lastMonday.plusDays(2).toString(), JSONObject().put("verdict", "超量")))
        val w = weeks(prof(), st)
        val after = w.dropWhile { it.start <= iso }.first()
        // factor 0.9 体现在 E1 时长上：35+5(growth) → ×0.9 ≈ 36，低于无评判时的 40
        val e1 = after.days.mapNotNull { d -> d.items.singleOrNull()?.takeIf { it.title.startsWith("E1 ") } }.firstOrNull()
        assertNotNull(e1)
        assertTrue(e1!!.segs.sumOf { it.min } < 40)
    }

    // ───────── 7. 专项化质量课 ─────────

    @Test fun qualityTypeIsPhaseAndDistanceSpecific() {
        assertEquals("subThreshold", PlanAdapt.qualityType("基础期", RaceDistance.FULL, 0, "daniels"))
        assertEquals("pulses", PlanAdapt.qualityType("强化期", RaceDistance.FIVE, 0, "daniels"))
        assertEquals("threshold", PlanAdapt.qualityType("减量期", RaceDistance.FULL, 0, "daniels"))
        assertEquals("e1", PlanAdapt.qualityType("比赛周", RaceDistance.FULL, 0, "daniels"))
        assertEquals("e1", PlanAdapt.qualityType("强化期", RaceDistance.FIVE, 0, "rehab_return"))
        // 5K 强化期的轮换里既有短脉冲也有阈值，但不会出现 subThreshold
        val five = (0..5).map { PlanAdapt.qualityType("强化期", RaceDistance.FIVE, it, "daniels") }.toSet()
        assertTrue(five.contains("pulses") && five.contains("threshold"))
        assertFalse(five.contains("subThreshold"))
    }

    @Test fun thresholdSpecMatchesDistanceAndPhase() {
        val km5 = PlanAdapt.thresholdSpec(RaceDistance.FIVE, "强化期", template, shrink = false)
        assertEquals(10, km5.reps); assertEquals(2, km5.workMin); assertEquals(1, km5.restMin)
        val full = PlanAdapt.thresholdSpec(RaceDistance.FULL, "基础期", template, shrink = false)
        assertEquals(2, full.reps); assertEquals(20, full.workMin); assertEquals(3, full.restMin)
        val half = PlanAdapt.thresholdSpec(RaceDistance.HALF, "专项期", template, shrink = false)
        assertEquals(4, half.reps); assertEquals(8, half.workMin)
        val shrunk = PlanAdapt.thresholdSpec(RaceDistance.FIVE, "强化期", template, shrink = true)
        assertEquals(6, shrunk.reps)
        val unknown = PlanAdapt.thresholdSpec(null, "强化期", TemplatePlan(reps = 4, workMin = 6, restMin = 2), shrink = false)
        assertEquals(4, unknown.reps); assertEquals(6, unknown.workMin); assertEquals(2, unknown.restMin)
    }

    @Test fun generatedCalendarUsesDistanceSpecificQualitySessions() {
        val marathon = weeks(prof(goal = "全马 4:00", weeks = 16))
        val qualityDays = marathon.flatMap { it.days }.filter { TrainingSafety.isQuality(it) && it.dynStatus == null }
        assertTrue(qualityDays.isNotEmpty())
        assertTrue("全马课表应出现阈值/阈值下/长课，而不是 5K 的短脉冲",
            qualityDays.any { d -> d.items.any { it.title.contains("阈值") } || d.items.any { it.title.contains("长课") } })
        val fiveK = weeks(prof(goal = "5km", weeks = 16))
        val pulses = fiveK.flatMap { it.days }.count { d -> d.items.any { it.title.contains("短脉冲") } }
        val marathonPulses = marathon.flatMap { it.days }.count { d -> d.items.any { it.title.contains("短脉冲") } }
        assertTrue("5K 课表的短脉冲应多于全马课表（$pulses vs $marathonPulses）", pulses > marathonPulses)
    }

    // ───────── 4. 本地 EWMA 负荷 ─────────

    private fun acts(days: Int, load: Double): JSONArray = JSONArray().also { arr ->
        for (i in 0 until days) arr.put(JSONObject().put("date", today.minusDays(i.toLong()).toString())
            .put("typeKey", "running").put("distanceM", 8000).put("durationSec", 2700).put("load", load))
    }

    @Test fun localEwmaLoadFeedsTheGateWhenGarminGivesNoAcwr() {
        val st = JSONObject().put("garmin", JSONObject().put("activities", acts(10, 100.0)))
        val load = PlanAdapt.loadState(st, iso)
        assertNotNull(load)
        assertTrue("10 天 100 负荷的急性/慢性比应明显 >1.35，实际 ${load!!.ratio}", load.ratio > 1.35)
        assertEquals(10, load.samples)
        assertEquals("load", load.unit)

        val gate = TrainingSafety.gate(st, iso)
        assertNotNull("佳明没有 ACWR 时 gate 应使用本地 EWMA", gate.acwr)
        assertEquals(load.ratio, gate.acwr!!, 0.001)
        assertTrue(gate.reason.contains("负荷比"))

        assertNull(PlanAdapt.loadState(JSONObject(), iso))
    }

    // ───────── 5. 动态 HRV / 静息心率基线 ─────────

    private fun health(days: Int, hrv: Double, rhr: Double): JSONArray = JSONArray().also { arr ->
        for (i in 0 until days) arr.put(JSONObject().put("date", today.minusDays(i.toLong()).toString())
            .put("hrv", hrv).put("rhr", rhr))
    }

    @Test fun rollingHealthBaselineReplacesTheFrozenProfileBase() {
        val st = JSONObject().put("garmin", JSONObject().put("health", health(20, 60.0, 46.0)))
        val b = PlanAdapt.healthBaseline(st, iso)
        assertEquals(20, b.hrvDays)
        assertEquals(20, b.rhrDays)
        assertEquals(60.0, b.hrvMedian!!, 0.5)
        assertEquals(46.0, b.rhrMean!!, 0.5)

        val p = testProfile(baseHrv = 90, baseRhr = 55)   // 老资料里的固定基准已经过期
        // 今日 HRV 52 相对 60 的滚动基线只是略低；相对过期的 90 会被误判成严重掉线
        val rec = JSONObject().put("hrv", 52).put("rhr", 47).put("pain", 0)
        val withBase = PlanEngine.evaluate(p, rec, b)
        val without = PlanEngine.evaluate(p, rec, null)
        assertTrue(withBase.status != "red")
        assertTrue("动态基线不应比过期基准更严厉：${withBase.status} vs ${without.status}",
            withBase.score >= without.score)
    }

    // ───────── 6 + 12. 心率锚点 ─────────

    @Test fun anchorsUseObservedMaxHrAndFlagGarminLthrDrift() {
        val p = testProfile(lthr = 180, baseRhr = 48)
        val est = PlanAdapt.anchors(p, JSONObject())!!
        assertEquals(203, est.hrMax)     // 180 / 0.885
        assertEquals(155, est.hrr)
        assertEquals(164..175, est.lt1)
        assertEquals(180..186, est.lt2)
        assertNull(est.garminLthr)

        val st = JSONObject().put("garmin", JSONObject()
            .put("activities", JSONArray().put(JSONObject().put("date", iso).put("typeKey", "running").put("maxHR", 212.0)))
            .put("runningLthr", 186))
        val a = PlanAdapt.anchors(p, st)!!
        assertEquals("活动里见过的最高心率优先校正 HRmax", 212, a.hrMax)
        assertEquals(186, a.garminLthr)
        assertEquals(6, a.lthrDrift)
        assertTrue(a.hrMaxSource.contains("212"))
    }

    // ───────── 11. 缓存 ─────────

    @Test fun identicalStateReusesTheCalendarAndChangedStateRebuilds() {
        val p = prof()
        val st = JSONObject().put("daily", JSONObject().put(iso, JSONObject().put("hrv", 80).put("pain", 0)))
        val a = PlanEngine.generateWeeks(p, template, st)
        val b = PlanEngine.generateWeeks(p, template, st)
        assertSame(a, b)
        val changed = JSONObject(st.toString()).put("dayReviews", JSONObject().put(iso, JSONObject().put("verdict", "完成")))
        val c = PlanEngine.generateWeeks(p, template, changed)
        assertNotSame(a, c)
    }

    // ───────── 8. 漏练 / 中断 ─────────

    @Test fun twoBlankWeeksTriggerARampBackDown() {
        val started = prof(start = monday.minusWeeks(3))
        fun e1Minutes(st: JSONObject): Int = weeks(started, st).flatMap { it.days }
            .filter { it.iso > iso && it.dynStatus == null }
            .mapNotNull { d -> d.items.singleOrNull()?.takeIf { it.title.startsWith("E1 ") } }
            .first().segs.sumOf { it.min }

        val twoWeeksAgo = monday.minusWeeks(2)
        val lastWeek = monday.minusWeeks(1)
        // 前两周都完成 → 正常递增
        val trained = JSONObject().put("done", JSONObject().also { d ->
            for (i in 0..6) { d.put(twoWeeksAgo.plusDays(i.toLong()).toString(), true); d.put(lastWeek.plusDays(i.toLong()).toString(), true) }
        })
        // 连续两周整周没练（也没有 Garmin 活动）→ 降阶重建
        val blank = JSONObject()
        val normal = e1Minutes(trained)
        val rebuilt = e1Minutes(blank)
        assertTrue("连续缺练 2 周后应降阶（$rebuilt < $normal）", rebuilt < normal)
        assertTrue(rebuilt <= 29)   // 35 × 0.8 = 28
    }

    @Test fun syncedGarminActivitiesCountAsTrainingWithoutManualCheckIn() {
        val started = prof(start = monday.minusWeeks(2))
        val lastMonday = monday.minusWeeks(1)
        val acts = JSONArray()
        for (i in 0..6) acts.put(JSONObject().put("date", lastMonday.plusDays(i.toLong()).toString())
            .put("typeKey", "running").put("distanceM", 8000.0).put("durationSec", 2700.0))
        val st = JSONObject().put("garmin", JSONObject().put("activities", acts))   // 没有 done 打卡
        val e1 = weeks(started, st).flatMap { it.days }
            .filter { it.iso > iso && it.dynStatus == null }
            .mapNotNull { d -> d.items.singleOrNull()?.takeIf { it.title.startsWith("E1 ") } }
            .first().segs.sumOf { it.min }
        assertTrue("Garmin 活动应视同完成，继续递增（E1=$e1）", e1 == 40 || e1 > 35)
    }

    // ───────── 9. HRR 心率分区 ─────────

    @Test fun heartRateZonesUseReserveHeartRateAndFallBackSafely() {
        val p = testProfile(lthr = 180, baseRhr = 48)   // HRmax≈203, HRR=155
        val e2 = PlanEngine.hrRange(p, "e2")!!
        val z3 = PlanEngine.hrRange(p, "z3")!!
        val z4 = PlanEngine.hrRange(p, "z4")!!
        val z5 = PlanEngine.hrRange(p, "z5")!!
        assertEquals(153 to 166, e2)
        assertEquals(166 to 175, z3)     // LT1 76–82% HRR
        assertEquals(178 to 186, z4)     // LT2 84–89% HRR
        assertEquals(188 to 203, z5)
        assertTrue(e2.first < e2.second && e2.second <= z3.first && z3.second < z4.first && z4.second < z5.first)
        // 静息心率缺失 → 退回旧的 LTHR 百分比表
        val fallback = testProfile(lthr = 180, baseRhr = 0)
        assertEquals(172 to 178, PlanEngine.hrRange(fallback, "z4")!!)
        // 静息心率更高的人，同一分区的绝对心率上移
        val highRhr = PlanEngine.hrRange(testProfile(lthr = 180, baseRhr = 64), "z4")!!
        assertTrue(highRhr.first > z4.first)
    }

    // ───────── 10. 力量渐进 ─────────

    @Test fun strengthProgressesBySetThenRepsAndDeloadsBySet() {
        val base = listOf(StrengthItem("弹力带腿弯举", "4×6–8｜3s 下 / 2s 停 / 3s 上"))
        assertEquals(base, PlanAdapt.progressStrength(base, 0, false))
        val g1 = PlanAdapt.progressStrength(base, 1, false)
        assertTrue(g1.first().detail.startsWith("5×6–8"))
        val g2 = PlanAdapt.progressStrength(base, 2, false)
        assertTrue(g2.first().detail.startsWith("5×8–10"))
        val deload = PlanAdapt.progressStrength(base, 2, true)
        assertTrue(deload.first().detail.startsWith("3×6–8"))
        // 组数封顶 5；时间型动作（30–45s）不加次数
        val capped = PlanAdapt.progressStrength(listOf(StrengthItem("x", "5×10")), 2, false)
        assertEquals("5×12", capped.first().detail)
        val timed = PlanAdapt.progressStrength(listOf(StrengthItem("平板", "3×30–45s")), 2, false)
        assertEquals("4×30–45s", timed.first().detail)
    }

    @Test fun generatedStrengthDaysFollowTheWeeklyGrowth() {
        val started = prof(start = monday.minusWeeks(2))
        val lastMonday = monday.minusWeeks(1)
        val done = JSONObject()
        for (i in 0..6) done.put(lastMonday.plusDays(i.toLong()).toString(), true)
        // 固定取“本周”而不是“今天之后”，避免测试结果随星期几变化（周四会撞上减量周）。
        fun firstStrength(st: JSONObject) = weeks(started, st).first { it.start == monday.toString() }
            .days.flatMap { it.items }.first { it.type == "strength" && it.list.isNotEmpty() }.list.first()
        val plain = firstStrength(JSONObject())
        val boosted = firstStrength(JSONObject().put("done", done))
        assertEquals(plain.name, boosted.name)
        assertEquals(plain.detail.substringBefore("×").toInt() + 1, boosted.detail.substringBefore("×").toInt())
    }
}
