package com.pace.elite

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class GarminFocusTest {
    private val today = LocalDate.of(2026, 12, 15)
    private fun sample(day: LocalDate = today) = JSONObject().apply {
        put("calendarDate", day.toString())
        put("monthlyLoadAerobicLow", 620.5)
        put("monthlyLoadAerobicHigh", "125")
        put("monthlyLoadAnaerobic", 0)
        put("monthlyLoadAerobicHighTargetMin", 200)
        put("monthlyLoadAerobicHighTargetMax", 420)
        put("trainingBalanceFeedbackPhrase", "AEROBIC_HIGH_SHORTAGE")
    }
    private fun devices(vararg rows: JSONObject) = JSONObject().put("metricsTrainingLoadBalanceDTOMap",
        JSONObject().apply { rows.forEachIndexed { i, row -> put("device-private-$i", row) } })
    private fun status(row: JSONObject) = JSONObject().put("mostRecentTrainingLoadBalance", devices(row))

    @Test fun readsMonthlyValuesWithoutReplacingGarminsVerdictWithTheLargestBand() {
        val value = GarminFocusSync.select(devices(sample()), null, today)!!
        assertEquals("缺乏高强度有氧", value.title)
        assertEquals(620.5, value.low.load!!, 0.0)
        assertEquals(FocusBand(125.0, 200.0, 420.0), value.high)
        assertEquals(0.0, value.anaerobic.load!!, 0.0)
        assertEquals(value, GarminFocusSync.select(JSONObject(value.json().toString()), null, today))
    }

    @Test fun primaryDeviceWinsInEitherOrderAndBandsNeverLeakFromOtherDevices() {
        val main = sample(today.minusDays(1)).put("primaryTrainingDevice", true)
            .put("monthlyLoadAerobicHigh", JSONObject.NULL).put("trainingBalanceFeedbackPhrase", "BALANCED")
        val other = sample().put("monthlyLoadAerobicLow", 2300)
        for (source in listOf(devices(main, other), devices(other, main))) {
            val focus = GarminFocusSync.select(source, null, today)!!
            assertNull(focus.high.load)
            assertEquals(620.5, focus.low.load!!, 0.0)
            assertEquals("训练负荷均衡", focus.title)
        }
    }

    @Test fun missingMapAndUnavailableDedicatedEndpointFallBackToAggregate() {
        val empty = JSONObject().put("metricsTrainingLoadBalanceDTOMap", JSONObject.NULL)
        for (direct in listOf(null, empty, JSONArray(), JSONObject())) {
            val focus = GarminFocusSync.select(direct, status(sample()), today)!!
            assertEquals("AEROBIC_HIGH_SHORTAGE", focus.feedback)
        }
    }

    @Test fun noPrimarySelectsNewestValidDateWithoutMixingOrUsingFutureReadings() {
        val past = sample(today.minusDays(2))
        val future = sample(today.plusDays(1)).put("primaryTrainingDevice", true)
        val rows = devices(past, future, sample())
        assertEquals(today, GarminFocusSync.select(rows, null, today)!!.date)
    }

    @Test fun rejectsMissingLoadsNegativeValuesSentinelsAndInvalidRanges() {
        val row = sample().put("monthlyLoadAerobicLow", "NaN").put("monthlyLoadAnaerobic", -1)
            .put("monthlyLoadAerobicHighTargetMin", 500)
        val focus = GarminFocusSync.select(row, null, today)!!
        assertNull(focus.low.load)
        assertNull(focus.anaerobic.load)
        assertNull(focus.high.min)
        assertNull(focus.high.max)
        assertNull(GarminFocusSync.select(JSONObject().put("monthlyLoadAnaerobic", -1), null, today))
        assertNull(GarminFocusSync.select(sample().put("calendarDate", "broken"), null, today))
    }

    @Test fun emptyResponseKeepsPriorFocusAndActualDateAcrossReload() {
        val day = today.minusDays(3)
        val state = JSONObject()
        GarminFocusSync.mergeMetrics(state, JSONObject().put("loadBalance", devices(sample(day))), day)
        val reload = JSONObject(state.toString())
        GarminFocusSync.mergeMetrics(reload, JSONObject().put("loadBalance", JSONObject()
            .put("metricsTrainingLoadBalanceDTOMap", JSONObject.NULL)), today)
        assertTrue(reload.getBoolean("trainingFocusCached"))
        assertEquals(day.toString(), reload.getString("trainingFocusSynced"))
        assertEquals(day.toString(), reload.getString("loadBalanceDate"))
        assertEquals(day, GarminFocusSync.current(reload, today)?.date)
    }

    @Test fun olderAggregateCannotRollBackCacheAndNewerOneRefreshesIt() {
        val g = JSONObject().put("trainingStatus", status(sample(today.minusDays(1))))
        GarminFocusSync.mergeMetrics(g, JSONObject().put("trainingStatus", status(sample(today.minusDays(2)))), today)
        assertTrue(g.getBoolean("trainingFocusCached"))
        assertEquals(today.minusDays(1), GarminFocusSync.current(g, today)?.date)
        GarminFocusSync.mergeMetrics(g, JSONObject().put("trainingStatus", status(sample())), today)
        assertFalse(g.getBoolean("trainingFocusCached"))
        assertEquals(today, GarminFocusSync.current(g, today)?.date)
    }

    @Test fun unknownFeedbackIsNotReinterpretedAndMissingEvaluationIsNeverGuessed() {
        val value = sample().put("trainingBalanceFeedbackPhrase", "UNKNOWN_NEW_CODE")
        assertEquals("UNKNOWN_NEW_CODE", GarminFocusSync.select(value, null, today)!!.title)
        value.remove("trainingBalanceFeedbackPhrase")
        assertEquals("佳明未提供评价", GarminFocusSync.select(value, null, today)!!.title)
    }

    @Test fun legacyArraysRemainReadable() {
        val rows = JSONArray("""[{"type":"LOW_AEROBIC","value":15},{"type":"ANAEROBIC","load":0}]""")
        val focus = GarminFocusSync.select(rows, null, today)!!
        assertEquals(15.0, focus.low.load!!, 0.0)
        assertNull(focus.high.load)
        assertEquals(0.0, focus.anaerobic.load!!, 0.0)
        assertEquals(10.0, GarminFocusSync.select(JSONArray("""[{"anaerobic":10}]"""), null, today)!!.anaerobic.load!!, 0.0)
    }

    @Test fun coachReadsSameFocusWithoutSerializingDeviceIds() {
        val g = JSONObject().put("trainingStatus", status(sample(LocalDate.now())))
        val context = CoachKnowledge.buildContext(JSONObject().put("garmin", g), testProfile(goalDate = LocalDate.now().plusWeeks(16).toString()), TemplatePlan(), LocalDate.now().toString())
        assertTrue(context.contains("缺乏高强度有氧"))
        assertTrue(context.contains("620.5"))
        assertFalse(context.contains("device-private"))
    }
}
