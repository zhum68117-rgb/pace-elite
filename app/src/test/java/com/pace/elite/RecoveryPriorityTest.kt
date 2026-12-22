package com.pace.elite

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class RecoveryPriorityTest {
    private val p = testProfile(goalDate = LocalDate.now().plusWeeks(16).toString(), mode = "running", injury = "无", trainDays = (0..6).toList())
    private val iso = LocalDate.now().toString()
    private fun normal() = JSONObject().put("rhr", p.baseRhr).put("hrv", p.baseHrv).put("pain", 0)
    private fun state(rec: JSONObject) = JSONObject()
        .put("daily", JSONObject().put(iso, rec))
        .put("overrides", JSONObject().put(iso, "threshold"))
        .put("garmin", JSONObject().put("health", JSONArray().put(JSONObject(rec.toString()).put("date", iso))))
    private fun today(rec: JSONObject) = PlanEngine.generateWeeks(p, TemplatePlan(), state(rec))
        .flatMap { it.days }.single { it.iso == iso }

    @Test fun lowOrHighSleepScoreCannotChangeReadinessOrPlan() {
        val low = normal().put("sleepScore", 1)
        val high = normal().put("sleepScore", 100)
        assertEquals(PlanEngine.evaluate(p, normal()), PlanEngine.evaluate(p, low))
        assertEquals(today(low), today(high))
        assertEquals("green", PlanEngine.evaluate(p,low).status)
    }

    @Test fun sleepScoreAndNormalSelfReportCannotGrantClearance() {
        val rec = JSONObject().put("sleepScore", 99).put("sleepH", 8).put("pain", 0).put("fatigue", 1)
        assertFalse(PlanEngine.hasMetrics(rec))
        assertEquals("none", PlanEngine.evaluate(p,rec).status)
        assertFalse(TrainingSafety.isQuality(today(rec)))
        assertTrue(PlanEngine.hasPrimaryMetrics(rec.put("hrv", 77)))
    }

    @Test fun restingPulseAndHrvDominateWithOrWithoutSleep() {
        val rec = normal().put("sleepH",5).put("sleepScore",98)
        assertEquals("green",PlanEngine.evaluate(p,rec).status)
        assertEquals("green",PlanEngine.evaluate(p,rec.put("stress",65)).status)
        assertEquals("amber",PlanEngine.evaluate(p,normal().put("hrv",56)).status)
        assertEquals("red",PlanEngine.evaluate(p,normal().put("rhr",p.baseRhr+7)).status)
    }

    @Test fun severePainAndFatigueRemainProtectiveWithoutWatchData() {
        for (rec in listOf(JSONObject().put("pain", 5), JSONObject().put("fatigue", 5))) {
            assertTrue(PlanEngine.hasMetrics(rec))
            assertEquals("red", today(rec).dynStatus)
            assertEquals("rest", today(rec).items.single().type)
        }
    }

    @Test fun aiContextStripsScoreWithoutModifyingHistory() {
        val st=state(normal().put("sleepScore", 12).put("sleepH", 7.4))
        val original=st.toString()
        val context=CoachKnowledge.buildContext(st,p, TemplatePlan(),iso)
        assertFalse(context.contains("sleepScore"))
        assertFalse(context.contains("sleepH"))
        assertTrue(context.contains("hrv"))
        assertTrue(context.contains("rhr"))
        assertEquals(original, st.toString())
    }
}
