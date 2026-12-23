package com.pace.elite

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class UsabilityTest {
    private val today = LocalDate.now()
    private val iso = today.toString()

    @Test fun previewMatchesActualCalendarAndDoesNotMutateHistory() {
        val profile = testProfile(goalDate = LocalDate.now().plusWeeks(16).toString())
        val template = TemplatePlan()
        for (pain in listOf(0,2,5)) {
            val state = JSONObject().put("daily", JSONObject().put(iso, JSONObject().put("pain",pain).put("hrv",78)))
                .put("overrides",JSONObject().put(iso,"strengthA")).put("done",JSONObject().put(iso,true))
            val before = state.toString()
            val choices = PlanEngine.overrideOptions(profile, template, state, iso)
            assertEquals(manualChoices.keys + "", choices.keys)
            assertEquals(before, state.toString())
            choices.forEach { (key, projected) ->
                val copy = JSONObject(before)
                if (key.isEmpty()) copy.getJSONObject("overrides").remove(iso)
                else copy.getJSONObject("overrides").put(iso,key)
                val actual = PlanEngine.generateWeeks(profile,template,copy).flatMap { it.days }.single { it.iso == iso }
                assertEquals(key, actual, projected)
                assertEquals(GarminWorkouts.buildPayloads(actual,profile).toString(),
                    GarminWorkouts.buildPayloads(projected,profile).toString())
            }
        }
    }

    @Test fun previewIncludesPreviousQualityDayRestrictions() {
        val profile = testProfile(goalDate = LocalDate.now().plusWeeks(16).toString(), injury="无", mode="running", trainDays=emptyList())
        val next = today.plusDays(1).toString()
        val state = JSONObject().put("daily",JSONObject().put(iso,JSONObject().put("hrv",78).put("pain",0)))
            .put("overrides",JSONObject().put(iso,"threshold"))
        val option = PlanEngine.overrideOptions(profile,TemplatePlan(),state,next).getValue("pulses")
        assertTrue(option.adjustedManual)
        assertTrue(option.dynReasons.any { it.contains("质量课") })
    }

    @Test fun weeklyDaysAreDistinctAvailableAndConsistent() {
        assertEquals(WeekChoices(null,null),weekChoices(emptySet(),3,4))
        assertEquals(WeekChoices(3,null),weekChoices(setOf(3),3,3))
        assertEquals(WeekChoices(5,2),weekChoices(setOf(2,3,5),4,5))
        assertEquals(WeekChoices(3,5),weekChoices(setOf(2,3,5),3,5))
        val profile = testProfile(goalDate = LocalDate.now().plusWeeks(16).toString(), mode="running",injury="无",trainDays=listOf(1,4),longDay=3,qualityDay=4)
        val state = JSONObject().put("coach",JSONObject().put("model","daniels"))
        val second = PlanEngine.generateWeeks(profile,TemplatePlan(),state).first { it.start > iso }
        assertTrue(TrainingSafety.isQuality(second.days[1]))
        assertTrue(second.days[1].rawItems.any { it.segs.any { step -> step.zone in setOf("z3", "z4") } })
        assertTrue(second.days[4].rawItems.single().title.contains("长课"))
    }

    @Test fun invalidNumbersNeverBecomeNormalOrBlankReadings() {
        for ((key,value) in listOf("pain" to "11","pain" to "1.4","rhr" to "0","hrv" to "501","fatigue" to "0")) {
            val result = parseDailyInput(mapOf(key to value, "note" to "检查"))
            assertNotNull(key, result.issue)
            assertNull(key, result.row)
        }
        assertNull(parseDailyInput(emptyMap()).row)
        val ok = parseDailyInput(mapOf("sleepH" to "7,5", "pain" to "0","note" to "  轻松  ","rhr" to "")).row!!
        assertFalse(ok.has("sleepH"))
        assertFalse(ok.has("rhr"))
        assertEquals(0,ok.getInt("pain"))
        assertEquals("轻松",ok.getString("note"))
    }

    @Test fun totalHoursNeverWrapAndIgnoreInvalidSamples() {
        val rows = listOf(360000,-60,1230,"NaN","Infinity").map { JSONObject().put("durationSec",it) }
        assertEquals("100:20",totalClock(sumActivityValues(rows,"durationSec")))
        assertEquals("0:01",totalClock(65.0))
        assertEquals("0:00",totalClock(0.0))
    }

    @Test fun syncStatusIncludesDayWithoutAccountIdentifier() {
        assertEquals("已连接 · 今天 07:03 同步",garminSyncLabel("$iso 07:03",today))
        assertEquals("已连接 · 昨天 23:56 同步",garminSyncLabel("${today.minusDays(1)}T23:56",today))
        assertEquals("已连接 · 等待首次同步",garminSyncLabel("",today))
    }

    @Test fun undatedPredictionCannotReplaceDatedSnapshot() {
        val cache = JSONObject().put("racePredictions",JSONObject().put("time5K",1201).put("calendarDate",iso))
            .put("lastSync","unchanged")
        mergeRacePredictions(cache,JSONObject().put("racePredictions",JSONObject().put("time5K",1100)))
        assertTrue(cache.getBoolean("racePredictionsCached"))
        assertEquals(1201,cache.getJSONObject("racePredictions").getInt("time5K"))
        assertEquals("unchanged",cache.getString("lastSync"))
    }
}
