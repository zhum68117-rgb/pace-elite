package com.pace.elite

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ScheduleAndPredictionTest {
    private fun choicesFor(state: JSONObject) = JSONObject().also { state.put("overrides", it) }
    private val iso = LocalDate.now().toString()
    private val p = testProfile(goalDate = LocalDate.now().plusWeeks(16).toString(), trainDays = emptyList())
    private fun plan(state: JSONObject) = PlanEngine.generateWeeks(p, TemplatePlan(), state)
        .flatMap { it.days }.single { it.iso == iso }

    @Test fun editsPersistOnCompletedDaysAndResetToAutomatic() {
        val state = JSONObject().put("done", JSONObject().put(iso, true))
        val choices = choicesFor(state)
        for (key in listOf("e1","e2","rest","rehab")) {
            choices.put(iso, key)
            val day = plan(JSONObject(state.toString()))
            assertEquals(manualChoices[key], day.calendarTitle)
            assertFalse(day.adjustedManual)
            assertEquals(day.rawItems,day.items)
            assertTrue(state.getJSONObject("done").getBoolean(iso))
        }
        choices.remove(iso)
        assertNull(plan(state).manualTitle)
        assertEquals("rest",plan(state).items.single().type)
    }

    @Test fun amberRetainsChosenPlanAndSyncsOnlyRecoveryUntilReassessment() {
        val state = JSONObject().put("daily", JSONObject().put(iso,JSONObject().put("pain",2)))
        val choices = choicesFor(state)
        for (key in listOf("threshold","pulses","e2")) {
            choices.put(iso,key)
            val day = plan(state)
            assertEquals("amber",day.dynStatus)
            assertEquals(manualChoices[key],day.calendarTitle)
            assertTrue(day.adjustedManual)
            assertTrue(day.dynReasons.isNotEmpty())
            assertTrue(day.items.single().title.contains("椭圆机"))
            assertFalse(TrainingSafety.isQuality(day))
            assertFalse(GarminWorkouts.buildPayloads(day,p).toString().contains(day.rawItems.first().title))
        }
        state.remove("daily")
        // 没有当天记录时 3.9.0 会提示「请先记录」并降级成恢复跑；补上正常记录后应恢复 E2。
        assertTrue(plan(state).dynReasons.any { it.contains("请先记录") })
        state.put("daily", JSONObject().put(iso, JSONObject().put("hrv", 78).put("pain", 0)))
        assertFalse(plan(state).adjustedManual)
        assertTrue(plan(state).items.single().title.contains("E2"))
    }

    @Test fun matchingManualE1IsNotListedAsPostponed() {
        val state = JSONObject().put("daily", JSONObject().put(iso,JSONObject().put("pain",2)))
        choicesFor(state).put(iso,"e1")
        val day = PlanEngine.generateWeeks(p,TemplatePlan(e1Min = 25),state)
            .flatMap { it.days }.single { it.iso == iso }
        assertEquals("amber",day.dynStatus)
        assertEquals("E1 轻松",day.calendarTitle)
        // 疼痛 2/10 时，即使是手选的 E1 跑步也会被换成低冲击椭圆机。
        assertTrue(day.adjustedManual)
        assertEquals("椭圆机（单车）E1 25min",day.items.single().title)
        assertEquals(25,day.items.single().segs.sumOf { it.min })
    }

    @Test fun redStillRequiresRestEvenWhenManual() {
        val state = JSONObject().put("daily", JSONObject().put(iso,JSONObject().put("pain",5)))
        val choices = choicesFor(state).put(iso,"long")
        assertEquals("长课",plan(state).calendarTitle)
        assertEquals(0,GarminWorkouts.buildPayloads(plan(state),p).length())
        choices.put(iso,"rest")
        assertFalse(plan(state).adjustedManual)
        assertEquals("全休",plan(state).calendarTitle)
    }

    @Test fun onlyGarminSnapshotsAreShownAndNoMissingTimesAreInferred() {
        val g = JSONObject()
        mergeRacePredictions(g,JSONObject().put("intervalResults", JSONObject().put("time5K",1234)))
        assertFalse(g.has("racePredictions"))
        fun update(date: String, key: String, value: Int) {
            mergeRacePredictions(g,JSONObject().put("racePredictions", JSONObject().put("calendarDate",date).put(key,value)))
        }
        update("2026-12-15","time5K",1234)
        mergeRacePredictions(g,JSONObject())
        assertTrue(g.getBoolean("racePredictionsCached"))
        assertEquals(1234,g.getJSONObject("racePredictions").getInt("time5K"))
        update("2026-12-16","time10K",2480)
        assertFalse(g.getBoolean("racePredictionsCached"))
        assertFalse(g.getJSONObject("racePredictions").has("time5K"))
        update("2026-12-14","time5K",1000)
        assertEquals(2480,g.getJSONObject("racePredictions").getInt("time10K"))
    }

    @Test fun oldOverridesCannotReplaceRestOrSendRetiredWorkoutsToWatch() {
        val legacy = JSONObject().put("date",iso).put("work",1600).put("reps",3).put("rest",120).put("pace",240)
        val state = JSONObject().put("overrides",JSONObject().put(iso,"interval"))
            .put("intervalPlans", JSONObject().put(iso, legacy))
            .put("intervalResults", JSONObject().put("old",legacy))
            .put("done",JSONObject().put(iso,true))
        val before = state.toString()
        val day = plan(state)
        assertEquals("", state.manualOverride(iso))
        assertEquals(plan(JSONObject()), day)
        assertEquals(0, GarminWorkouts.buildPayloads(day, p).length())
        assertEquals(before, state.toString())
        assertEquals(day, plan(JSONObject(before)))
        assertEquals(day, PlanEngine.overrideOptions(p,TemplatePlan(),state,iso).getValue(""))
    }

    @Test fun retiredChoiceHasNoEffectOnTheRestOfTheCalendar() {
        val active = testProfile(goalDate = LocalDate.now().plusWeeks(16).toString(), mode="running", injury="无", trainDays=(0..6).toList())
        val next = LocalDate.now().plusDays(1).toString()
        val overrides = JSONObject().put(next, "threshold")
        val g = JSONObject().put("racePredictions", JSONObject().put("time10K",2480))
        val state = JSONObject().put("overrides",overrides).put("garmin",g)
            .put("daily",JSONObject().put(iso, JSONObject().put("hrv", 78).put("pain", 0)))
        val expected = PlanEngine.generateWeeks(active,TemplatePlan(),state)
        for (value in listOf("interval", "unknown", "null")) {
            overrides.put(iso, value)
            assertEquals(expected, PlanEngine.generateWeeks(active,TemplatePlan(),state))
            assertEquals("threshold", state.manualOverride(next))
        }
    }

    @Test fun undatedLatestResponseUsesItsSyncDateAndOnlyItsOwnDistances() {
        val g = JSONObject().put("connected", true).put("racePredictions",
            JSONObject().put("calendarDate","2026-12-16").put("time10K",2425))
        val response = JSONObject().put("racePredictions",
            JSONObject().put("time5K",1200).put("timeMarathon",0).put("fetchedAt","2026-12-17 08:30"))
        mergeRacePredictions(g,response)
        assertEquals("Garmin Connect · 同步于 2026-12-17",predictionSource(g))
        assertEquals(RaceDistance.FIVE,raceSpeeds(g).single().distance)
        assertFalse(g.getJSONObject("racePredictions").has("timeMarathon"))
        response.getJSONObject("racePredictions").put("time5K",1500).put("fetchedAt","2026-12-11 08:30")
        mergeRacePredictions(g,response)
        assertEquals(1200,raceSpeeds(g).single().seconds)
        assertTrue(g.hasCachedPredictions())
    }

    @Test fun noPredictionIsSynthesizedFromPreviousResultsOrRunningPaces() {
        val g = JSONObject().put("connected",true).put("racePredictions",JSONObject().put("time5K",-1))
        val data = JSONObject().put("time5K",1150)
        mergeRacePredictions(g,JSONObject().put("predictions",data).put("intervalResults",data))
        assertFalse(g.has("racePredictions"))
        assertFalse(g.hasCachedPredictions())
        assertTrue(raceSpeeds(g).isEmpty())
    }

    @Test fun readinessDoesNotTurnAScheduledRestDayIntoATrainingInstruction() {
        val state = JSONObject().put("daily",JSONObject().put(iso,JSONObject().put("hrv",78).put("pain",0)))
        val day = plan(state)
        assertTrue(day.isRestDay)
        assertEquals("green",day.dynStatus)
        assertTrue(day.dynDetail.contains("休息"))
        assertNull(dayTrainingTarget(day,p))
        choicesFor(state).put(iso,"e2")
        assertFalse(plan(state).isRestDay)
        assertTrue(plan(state).workoutDescription.contains("40 分钟"))
    }
}
