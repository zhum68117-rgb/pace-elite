package com.pace.elite

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class GarminProfileDraftTest {
    private val today = LocalDate.of(2028, 3, 1)
    private fun day(ago: Long) = JSONObject().put("date", today.minusDays(ago).toString())
    private fun draft(rows: JSONArray) = garminProfileDraft(JSONObject().put("health", rows), today)

    @Test fun explicitRunningThresholdAndProfileNameOnly() {
        val garmin = JSONObject().put("account", "login").put("displayName", "id")
            .put("maxHR", 210).put("cyclingLthr", 165)
        assertEquals(GarminProfileDraft(null, null, null, null, null, 0, 0, 0), garminProfileDraft(garmin, today))
        garmin.put("profileName", "  阿宁  ").put("runningLthr", 173)
        val before = garmin.toString()
        val draft = garminProfileDraft(garmin, today)
        assertEquals("阿宁", draft.name)
        assertEquals(173, draft.lthr)
        assertEquals(before, garmin.toString())
        garmin.put("profileName", JSONObject.NULL).put("runningLthr", 999)
        assertNull(garminProfileDraft(garmin, today).name)
        assertNull(garminProfileDraft(garmin, today).lthr)
    }

    @Test fun includesLeapDayAndOldestCompleteDayButNotTodayOrFuture() {
        val rows = JSONArray()
        for (ago in 1L..6L) rows.put(day(ago).put("hrv", 60 + ago))
        for (ago in listOf(-1L, 0L, 29L)) rows.put(day(ago).put("hrv", 99))
        rows.put(JSONObject().put("date", "2028-02-30").put("hrv", 99))
        rows.put(JSONObject().put("hrv", 99)).put(JSONObject.NULL)
        assertEquals(6, draft(rows).hrvDays)
        assertNull(draft(rows).hrv)
        rows.put(day(28).put("hrv", 500))
        assertEquals(7, draft(rows).hrvDays)
        assertEquals(64, draft(rows).hrv)
    }

    @Test fun duplicatePartialRecordsDoNotInflateCountsOrErasePreviousGoodValues() {
        val rows = JSONArray()
        for (ago in 1L..7L) rows.put(day(ago).put("rhr", 40 + ago).put("sleepScore", 90))
        for (ago in 1L..6L) rows.put(day(ago).put("hrv", 70).put("rhr", JSONObject.NULL))
        repeat(10) { rows.put(day(1).put("hrv", 75)) }
        rows.put(day(1).put("rhr", 55)).put(day(1).put("rhr", 0))
        rows.put(day(7).put("hrv", "NaN").put("sleepH", 29))
        rows.put(day(8).put("rhr", 999).put("hrv", -1))
        assertEquals(GarminProfileDraft(null, null, 45, null, null, 7, 6, 0), draft(rows))
    }

    @Test fun evenMedianUsesBothMiddleSamplesAndRoundsOnlyTheFinalBaseline() {
        val rows = JSONArray()
        for (ago in 8L downTo 1L) {
            rows.put(day(ago).put("rhr", 40 + ago).put("hrv", 60 + ago)
                .put("sleepH", if (ago <= 4) 7.12 else 7.82))
        }
        assertEquals(GarminProfileDraft(null, null, 45, 65, 7.5, 8, 8, 8), draft(rows))
    }
}
