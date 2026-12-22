package com.pace.elite

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class TrainingPaceTest {
    private val now = LocalDate.now()
    private val iso = now.toString()
    private val profile = testProfile(goalDate = LocalDate.now().plusWeeks(16).toString(), mode = "running", injury = "无", lthr = 180, baseRhr = 48, trainDays = emptyList())
    private val template = TemplatePlan()
    private val times = JSONObject().put("time5K", 1180).put("time10K", 2481)
        .put("timeHalfMarathon", 5530).put("timeMarathon", 11690).put("calendarDate", iso)
    private val garmin = JSONObject().put("racePredictions", times)
    private val state = JSONObject().put("coach", JSONObject().put("model", "daniels")).put("garmin", garmin)
        .put("daily", JSONObject().put(iso, JSONObject().put("hrv", 78).put("pain", 0)))
        .put("overrides", JSONObject().put(iso, "e2"))
    private fun current(p: Profile = profile) = PlanEngine.generateWeeks(p, template, state)
        .flatMap { it.days }.first { it.iso == iso }
    private fun bounds(s: String) = s.split("–").map {
        val (minutes, seconds) = it.split(":")
        minutes.toInt() * 60 + seconds.toInt()
    }
    private fun steps(day: PlanDay) = GarminWorkouts.buildPayloads(day, profile).getJSONObject(0)
        .getJSONArray("workoutSegments").getJSONObject(0).getJSONArray("workoutSteps")

    @Test fun effortIncreasesWithZoneAndUsesReadableBounds() {
        val guide = TrainingPace.from(profile, garmin)!!
        val zones = listOf("warm", "e1", "e2", "z3", "z4", "z5").map { bounds(guide.forZone(it)!!) }
        assertTrue(zones.all { it.first() <= it.last() && it.all { sec -> sec % 5 == 0 } })
        assertTrue(zones.zipWithNext().all { (a,b) -> a.average() > b.average() })
        assertEquals(guide.forZone("warm"), guide.forZone("rec"))
        assertNull(guide.forZone("walk"))
        assertNull(guide.forZone("other"))
    }

    @Test fun bothHeartRateAndRacePredictionAffectPace() {
        val ref = TrainingPace.from(profile, garmin)!!.forZone("e1")!!
        assertNotEquals(ref, TrainingPace.from(profile.copy(baseRhr = 70), garmin)!!.forZone("e1"))
        garmin.put("racePredictions", JSONObject().put("time10K", 3200))
        val slower = TrainingPace.from(profile, garmin)!!.forZone("e1")!!
        assertTrue(bounds(slower).first() > bounds(ref).last())
    }

    @Test fun invalidHeartRateAndRehabProfilesNeverGetTargets() {
        for (p in listOf(profile.copy(mode = "elliptical"), profile.copy(mode = "runwalk"),
            profile.copy(injury = "膝外侧肌腱康复期"), profile.copy(lthr = 0), profile.copy(baseRhr = 0),
            profile.copy(lthr = 115, baseRhr = 96))) assertNull(TrainingPace.from(p, garmin))
        val rehabProfile = profile.copy(injury = "膝外侧肌腱康复期")
        assertTrue(current(rehabProfile).items.all { it.paceSource == null })
    }

    @Test fun noFallbackFromLapsOrInvalidRaceTimes() {
        assertNull(TrainingPace.from(profile, null))
        garmin.remove("racePredictions")
        state.put("intervalResults", times)
        assertNull(current().items.single().mainStep()!!.suggestedPace)
        assertTrue(dayTrainingTarget(current(), profile)!!.endsWith("150–156 bpm"))
        garmin.put("racePredictions", JSONObject().put("time5K", 1).put("time10K", "NaN").put("timeMarathon", 85000))
        assertNull(TrainingPace.from(profile, garmin))
    }

    @Test fun previewAndSavedRunUseTheSameTargetsWithoutFlaggingAManualSubstitution() {
        val before = state.toString()
        val selected = PlanEngine.overrideOptions(profile, template, state, iso).getValue("e2")
        val saved = current()
        assertEquals(selected, saved)
        assertEquals(before, state.toString())
        assertFalse(saved.adjustedManual)
        val item = saved.items.single()
        assertEquals("佳明缓存 · $iso", item.paceSource)
        assertEquals(listOf("warm", "e2", "warm"), item.segs.map { it.zone })
        assertTrue(item.segs.all { it.suggestedPace != null })
        assertEquals("主段建议 4:55–5:10/km · 150–156 bpm", dayTrainingTarget(saved, profile))
    }

    @Test fun normalAutomaticCalendarGeneratesPacesAndLeavesStrengthAlone() {
        state.remove("overrides")
        val plan = PlanEngine.generateWeeks(profile.copy(trainDays = (0..6).toList()), template, state)
            .flatMap { it.days }.filter { it.iso >= iso }.flatMap { it.items }
        assertTrue(plan.any { it.type == "running" && it.mainStep()?.suggestedPace != null })
        assertTrue(plan.any { it.type == "strength" })
        assertTrue(plan.filter { it.type != "running" }.all { it.paceSource == null })
    }

    @Test fun blockedOrUnassessedDayHasNoPaceEvenInPreview() {
        for (rec in listOf(JSONObject(), JSONObject().put("hrv",78).put("pain",5))) {
            state.getJSONObject("daily").put(iso, rec)
            val day = current()
            assertTrue(day.adjustedManual)
            assertTrue((day.items + day.rawItems).flatMap { it.segs }.none { it.suggestedPace != null })
            assertNull(PlanEngine.overrideOptions(profile, template, state, iso).getValue("e2").items.single().paceSource)
        }
    }

    @Test fun thresholdStepsKeepWarmupWorkRecoveryAndCooldown() {
        state.getJSONObject("overrides").put(iso,"threshold")
        val day = current()
        assertFalse(day.adjustedManual)
        val steps = steps(day)
        assertEquals(12, steps.length())
        assertEquals("warmup", steps.getJSONObject(0).getJSONObject("stepType").getString("stepTypeKey"))
        assertEquals("cooldown", steps.getJSONObject(11).getJSONObject("stepType").getString("stepTypeKey"))
        assertEquals(300, steps.getJSONObject(1).getInt("endConditionValue"))
        assertEquals(120, steps.getJSONObject(2).getInt("endConditionValue"))
        assertTrue(steps.getJSONObject(2).isNull("targetValueOne"))
        assertTrue((0 until steps.length()).all {
            steps.getJSONObject(it).getJSONObject("endCondition").getString("conditionTypeKey") == "time"
        })
    }

    @Test fun watchRetainsTimeAndHeartRateTargetAndIncludesSuggestedPace() {
        val work = steps(current()).getJSONObject(1)
        assertEquals(1800, work.getInt("endConditionValue"))
        assertEquals(150, work.getInt("targetValueOne"))
        assertEquals(156, work.getInt("targetValueTwo"))
        assertTrue(work.getString("description").contains("4:55–5:10/km"))
    }
}
