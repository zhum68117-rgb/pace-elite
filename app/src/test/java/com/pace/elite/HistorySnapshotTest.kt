package com.pace.elite

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** 今日自动预填 / 历史快照 / 周备注 / weekEdits 进 AI 上下文 */
class HistorySnapshotTest {
    private val today = LocalDate.now()
    private val iso = today.toString()
    private val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    private val dow = today.dayOfWeek.value - 1
    private val template = TemplatePlan()

    // 把今天设成质量课日，方便观察“请先记录 / 补填疼痛”这条规则
    private val p = testProfile(goal = "全马 4:00", goalDate = monday.plusWeeks(16).toString(), startDate = monday.toString(),
        trainDays = (0..6).toList(), longDay = (dow + 1) % 7, qualityDay = dow)

    private fun healthRow(date: String = iso) = JSONObject().put("date", date).put("hrv", 80).put("rhr", 48)

    @Test fun readinessFallsBackToTheSyncedGarminHealthRowWhenDailyIsMissing() {
        val st = JSONObject().put("garmin", JSONObject().put("health", JSONArray().put(healthRow())))
        val rec = PlanEngine.recordForDate(st, iso)
        assertNotNull("daily 为空时应退回 Garmin 当天的健康行", rec)
        assertTrue(PlanEngine.hasPrimaryMetrics(rec))
        // 没有 health 行时仍然是 null（不会凭空造数据）
        assertEquals(null, PlanEngine.recordForDate(JSONObject(), iso))
    }

    @Test fun missingPainGetsItsOwnPromptWhenSyncedReadinessExists() {
        val synced = JSONObject().put("garmin", JSONObject().put("health", JSONArray().put(healthRow())))
        val withSynced = PlanEngine.generateWeeks(p, template, synced).dayForDate(iso)!!
        assertTrue(withSynced.dynReasons.any { it.contains("补填今日疼痛") })
        assertFalse(withSynced.dynReasons.any { it.contains("请先记录今天的 HRV") })

        val nothing = PlanEngine.generateWeeks(p, template, JSONObject()).dayForDate(iso)!!
        assertTrue(nothing.dynReasons.any { it.contains("请先记录今天的 HRV 或静息心率") })

        val complete = JSONObject().put("daily", JSONObject().put(iso, JSONObject().put("hrv", 80).put("pain", 0)))
        val ok = PlanEngine.generateWeeks(p, template, complete).dayForDate(iso)!!
        assertFalse(ok.dynReasons.any { it.contains("请先记录") || it.contains("补填今日疼痛") })
    }

    @Test fun pastDayKeepsItsFrozenEvaluationAfterHistoryMovesOn() {
        val yesterday = today.minusDays(1).toString()
        val base = PlanEngine.generateWeeks(p, template, JSONObject()).dayForDate(yesterday)!!
        val frozen = base.copy(dynStatus = "amber", dynScore = 70, dynDetail = "昨天判定：疼痛 2/10 → 恢复跑")
        val st = JSONObject().put("dayEval", JSONObject().put(yesterday, PlanEngine.snapshotDay(frozen)))
        val after = PlanEngine.generateWeeks(p, template, st).dayForDate(yesterday)!!
        assertEquals("amber", after.dynStatus)
        assertEquals(70, after.dynScore)
        assertEquals("昨天判定：疼痛 2/10 → 恢复跑", after.dynDetail)
        // 没有快照的过去日期照常重算（不会凭空长出 dynStatus）
        val plain = PlanEngine.generateWeeks(p, template, JSONObject()).dayForDate(yesterday)!!
        assertEquals(null, plain.dynStatus)
    }

    @Test fun snapshotDoesNotOverrideUserEditedPastDays() {
        val yesterday = today.minusDays(1).toString()
        val st = JSONObject()
            .put("dayEval", JSONObject().put(yesterday, PlanEngine.snapshotDay(
                PlanEngine.generateWeeks(p, template, JSONObject()).dayForDate(yesterday)!!
                    .copy(dynStatus = "amber", dynDetail = "旧判定"))))
            .put("overrides", JSONObject().put(yesterday, "e1"))
        val after = PlanEngine.generateWeeks(p, template, st).dayForDate(yesterday)!!
        assertTrue("手改的日子应走手动逻辑，不用旧快照：${after.dynDetail}", after.manualTitle != null)
    }

    @Test fun weekNoteExplainsWhyVolumeChanged() {
        val started = testProfile(goal = "全马 4:00", goalDate = monday.plusWeeks(16).toString(),
            startDate = monday.minusWeeks(2).toString(), trainDays = (0..6).toList(), longDay = 5, qualityDay = 2)
        val lastMonday = monday.minusWeeks(1)
        val done = JSONObject()
        for (i in 0..6) done.put(lastMonday.plusDays(i.toLong()).toString(), true)
        val w = PlanEngine.generateWeeks(started, template, JSONObject().put("done", done))
        val thisWeek = w.first { it.days.any { d -> d.iso == iso } }
        assertTrue("周备注应说明为什么调量：${thisWeek.note}", thisWeek.note.contains("递增"))
        // 本周之后的周没有新信号 → 不再挂备注（备注只解释“这一次”调整）
        val nextWeek = w.first { it.start > iso }
        assertEquals("", nextWeek.note)
    }

    @Test fun weekEditsArePassedToTheCoachContext() {
        val st = JSONObject().put("weekEdits", JSONObject().put(monday.toString(),
            JSONObject().put("longDay", 4).put("qualityDay", 1).put("scale", 0.85)))
        val ctx = CoachKnowledge.buildContext(st, p, template, iso)
        assertTrue(ctx.contains("weekEdits"))
        assertTrue(ctx.contains("长课日=4"))
        assertTrue(ctx.contains("质量日=1"))
        assertTrue(ctx.contains("缩放=0.85"))
    }
}
