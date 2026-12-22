package com.pace.elite

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class DailyLoadChartTest {
    private val end = LocalDate.of(2026, 12, 16)

    private fun activity(load: Any, benefit: String, offset: Long = 0) = JSONObject()
        .put("date", end.minusDays(offset).toString()).put("load", load).put("trainingEffectLabel", benefit)

    @Test fun multipleSessionsStackByGarminBenefitAndKeepAllDetails() {
        val rows = JSONArray().put(activity(224, "THRESHOLD")).put(activity(7, "RECOVERY"))
            .put(activity(91, "BASE")).put(activity(25, "ANAEROBIC_CAPACITY")).put(activity(2, "OTHER"))
        val day = dailyLoads(rows, end, 7).last()
        assertEquals(5, day.entries.size)
        assertEquals(349.0, day.total!!, 0.001)
        assertEquals(98.0, day.segments.getValue(LoadKind.LOW), 0.001)
        assertEquals(224.0, day.segments.getValue(LoadKind.HIGH), 0.001)
        assertEquals(25.0, day.segments.getValue(LoadKind.ANAEROBIC), 0.001)
        assertEquals(2.0, day.segments.getValue(LoadKind.UNKNOWN), 0.001)
    }

    @Test fun windowIncludesBothEndsAndNeverBorrowsFutureActivities() {
        val rows = JSONArray()
        for (offset in listOf(28L, 27L, 7L, 6L, 0L, -1L)) rows.put(activity(5, "SPRINT", offset))
        for (count in listOf(7, 28)) {
            val days = dailyLoads(rows, end, count)
            assertEquals(count, days.size)
            assertEquals(end.minusDays(count - 1L), days.first().date)
            assertEquals(end, days.last().date)
            assertEquals(5.0, days.first().total!!, 0.001)
            assertEquals(if (count == 7) 2 else 4, days.count { it.total != null })
        }
    }

    @Test fun missingAndInvalidAreNotConvertedToZero() {
        val rows = JSONArray().put(activity("NaN", "BASE")).put(activity(-1, "UNKNOWN"))
            .put(activity(JSONObject.NULL, "VO2_MAX")).put(activity("0", "BASE", 1))
        val days = dailyLoads(rows, end, 7)
        assertTrue(days.last().entries.all { it.load == null })
        assertNull(days.last().total)
        assertNull(days.first().total)
        assertEquals(0.0, days[5].total!!, 0.0)
    }

    @Test fun legacyRecordsKeepFractionalLoadWithoutInventingBenefit() {
        val rows = JSONArray().put(JSONObject().put("start", end.toString() + " 08:20:00")
            .put("trainingLoad", 34.8).put("typeKey", "running").put("avgHR", 170).put("teAnaerobic", 4.5))
        val day = dailyLoads(rows, end, 7).last()
        assertEquals(34.8, day.total!!, 0.001)
        assertEquals(LoadKind.UNKNOWN, day.entries.single().kind)
    }

    @Test fun directFocusOverridesConflictingLabelsAndAmbiguousMessagesStayUnknown() {
        val rows = JSONArray().put(activity(11, "BASE").put("activityTrainingLoadFocus", "HIGH_AEROBIC"))
            .put(JSONObject().put("date", end.toString()).put("activityTrainingLoad", "7")
                .put("aerobicTrainingEffectMessage", "TEMPO").put("anaerobicTrainingEffectMessage", "SPRINT"))
        val day = dailyLoads(rows, end, 7).last()
        assertEquals(LoadKind.HIGH, day.entries.first().kind)
        assertEquals(LoadKind.UNKNOWN, day.entries.last().kind)
        assertEquals(18.0, day.total!!, 0.0)
    }
}
