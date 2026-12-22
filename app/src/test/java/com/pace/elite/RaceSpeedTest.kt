package com.pace.elite

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class RaceSpeedTest {
    private fun garmin(snapshot: JSONObject) = JSONObject().put("racePredictions", snapshot)
    private val times = JSONObject().put("time5K",1180).put("time10K",2481)
        .put("timeHalfMarathon",5530).put("timeMarathon",11690)
    private val speeds = raceSpeeds(garmin(times))

    @Test fun usesRaceDistancesInsteadOfWorkoutLengths() {
        assertEquals(listOf("3:56","4:08","4:22","4:37"), speeds.map { it.paceText })
        assertEquals(listOf("15.3","14.5","13.7","13.0"), speeds.map { it.speedText })
        assertEquals(5530.0 / 21.0975, speeds[2].pace, 1e-9)
        assertEquals(11690.0 / 42.195, speeds[3].pace, 1e-9)
    }

    @Test fun velocityUsesRawTimeEvenWhenPaceRounds() {
        val speed = RaceSpeed(RaceDistance.TEN, 2391)
        assertEquals("3:59", speed.paceText)
        assertEquals("15.1", speed.speedText)
        assertEquals("4:00", RaceSpeed(RaceDistance.FIVE,1199).paceText)
    }

    @Test fun noInterpolationFromIntervalsOrOtherRaces() {
        assertTrue(raceSpeeds(JSONObject().put("intervalResults",times)).isEmpty())
        val invalid = JSONObject().put("time5K","NaN").put("time10K",0)
            .put("timeHalfMarathon",JSONObject.NULL).put("timeMarathon",86400)
        assertTrue(raceSpeeds(garmin(invalid)).isEmpty())
        val only = raceSpeeds(garmin(JSONObject().put("time10K","2400")))
        assertEquals(RaceDistance.TEN,only.single().distance)
    }

    @Test fun averagePaceStillUsesMeasuredSpeedOrDuration() {
        val run = JSONObject().put("durationSec",2400).put("distanceM",8000)
        assertEquals(300.0, activityPace(run)!!, 0.001)
        assertEquals(250.0, activityPace(run.put("avgSpeed", 4.0))!!, 0.001)
        assertNull(activityPace(JSONObject()))
    }

    @Test fun defaultSelectionUnderstandsChineseGoals() {
        assertEquals(RaceDistance.TEN,RaceDistance.forGoal("10 km"))
        assertEquals(RaceDistance.HALF,RaceDistance.forGoal("半马"))
        assertEquals(RaceDistance.FULL,RaceDistance.forGoal("全程马拉松"))
        assertNull(RaceDistance.forGoal("康复"))
    }

    @Test fun cacheAndRefreshRemainDistinct() {
        val g = garmin(times.put("calendarDate","2026-12-17")).put("connected",true)
        assertEquals("Garmin Connect · 2026-12-17", predictionSource(g))
        mergeRacePredictions(g, JSONObject())
        assertEquals("佳明缓存 · 2026-12-17",predictionSource(g))
        mergeRacePredictions(g,garmin(JSONObject().put("time5K",1200).put("calendarDate","2026-12-18")))
        assertEquals("4:00",raceSpeeds(g).single().paceText)
        assertEquals("Garmin Connect · 2026-12-18",predictionSource(g))
    }
    @Test fun mileageIncludesIndoorAndOutdoorButNotBikeOrBadData() {
        fun activity(key: String,m: Int) = JSONObject().put("name","跑步").put("typeKey",key).put("distanceM",m)
        val acts = listOf(activity("trail_running",1500),activity("treadmill_running",450),
            activity("running", -110),activity("cycling",55000),activity("walking",4200))
        assertEquals(1950.0,runningMeters(acts),0.0)
    }

    @Test fun predictionQuestionsUseOnlyGarminTimes() {
        for (text in listOf("能预测我的半马成绩吗","5 km能跑多快","预测一下10公里","预计完赛多久","race prediction"))
            assertTrue(text, asksForRacePrediction(text))
        for (text in listOf("明早想跑10公里怎么热身","今天适合做阈值课吗","怎么提高半马成绩"))
            assertFalse(text, asksForRacePrediction(text))
        val partial = garmin(JSONObject().put("time5K",1180))
            .put("intervalResults",times).put("activities",times)
        val reply = garminPredictionReply(partial)
        assertTrue(reply.contains("5 km 19:40"))
        assertFalse(reply.contains("10 km"))
        assertTrue(garminPredictionReply(JSONObject().put("intervalResults",times)).contains("暂无"))
        assertTrue(garminPredictionReply(null).contains("暂无"))
    }

    @Test fun predictionSnapshotIsNotReusedForADifferentAccount() {
        val g = garmin(times).put("account","runner").put("cacheAccount","runner")
        g.checkPredictionOwner(JSONObject().put("account","runner").put("cacheAccount","id:42"))
        assertEquals(4,raceSpeeds(g).size)
        g.put("cacheAccount","id:42")
        g.checkPredictionOwner(JSONObject().put("account","renamed").put("cacheAccount","id:42"))
        assertEquals(4,raceSpeeds(g).size)
        g.checkPredictionOwner(JSONObject().put("account","runner").put("cacheAccount","id:55"))
        assertTrue(raceSpeeds(g).isEmpty())
        assertNull(TrainingPace.from(testProfile(mode="running",injury="无"),g))
    }
}
