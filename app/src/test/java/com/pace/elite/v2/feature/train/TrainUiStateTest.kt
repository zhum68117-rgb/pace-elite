package com.pace.elite.v2.feature.train

import com.pace.elite.Profile
import com.pace.elite.TemplatePlan
import com.pace.elite.testProfile
import com.pace.elite.v2.data.TrainStateRepository
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TrainUiStateTest {
    private class FakeTrainRepository(
        private val data: JSONObject,
        private val profile: Profile,
        private val template: TemplatePlan = TemplatePlan(),
        var ai: Boolean = false
    ) : TrainStateRepository {
        override val state: JSONObject get() = data
        override fun profile(): Profile = profile
        override fun template(): TemplatePlan = template
        override fun daily(iso: String): JSONObject? = data.optJSONObject("daily")?.optJSONObject(iso)
        override fun done(iso: String): Boolean = data.optJSONObject("done")?.optBoolean(iso, false) == true
        override fun setDaily(iso: String, record: JSONObject) = Unit
        override fun clearDaily(iso: String) = Unit
        override fun aiReady(): Boolean = ai
        override fun activityLink(iso: String): String =
            data.optJSONObject("activityLinks")?.optString(iso, "").orEmpty()
        override fun setActivityLink(iso: String, activityId: String?) = Unit
        override fun dayReview(iso: String): JSONObject? = data.optJSONObject("dayReviews")?.optJSONObject(iso)
        override fun weekEdit(mondayIso: String): JSONObject? =
            data.optJSONObject("weekEdits")?.optJSONObject(mondayIso)
        override fun setWeekEdit(mondayIso: String, longDay: Int?, qualityDay: Int?, scale: Double) = Unit
        override fun clearWeekEdit(mondayIso: String) = Unit
        override fun clearDayPlan(iso: String) = Unit
        override fun toggleDone(iso: String) = Unit
        override suspend fun reviewLinkedActivity(iso: String, activityId: String): String = "ok"
    }

    @Test fun mapsWeekSelectionAndDirectionTargets() {
        val today = LocalDate.now().toString()
        val profile = testProfile()
        val data = JSONObject()
            .put("done", JSONObject().put(today, true))
            .put("garmin", JSONObject().put("connected", true))
        val state = buildTrainUiState(
            FakeTrainRepository(data, profile),
            TrainRuntime(todayIso = today, selectedIso = today, dark = true),
            reviewingIso = null
        )

        val week = state.week
        assertNotNull(week)
        assertEquals(today, week!!.selectedIso)
        assertEquals(0, week.weekIndex)
        assertTrue(week.weekCount > 1)
        assertNull(week.prevTargetIso)
        assertNotNull(week.nextTargetIso)
        assertTrue(week.doneDays.contains(today))
        assertTrue(week.goalLine.startsWith("比赛日"))
        assertTrue(state.body.connected)
        assertTrue(state.body.dark)
        assertFalse(state.body.boundary)
        assertEquals(today, state.body.day.iso)
    }

    @Test fun mapsDayActivitiesLinkedReviewAndAiState() {
        val today = LocalDate.now().toString()
        val profile = testProfile()
        val data = JSONObject()
            .put(
                "garmin", JSONObject()
                    .put("connected", true)
                    .put(
                        "activities", org.json.JSONArray()
                            .put(JSONObject().put("id", "a1").put("name", "晨跑").put("date", today).put("start", today + "T07:00:00"))
                            .put(JSONObject().put("id", "a2").put("name", "旧跑").put("date", "2020-01-01").put("start", "2020-01-01T07:00:00"))
                    )
            )
            .put("activityLinks", JSONObject().put(today, "a1"))
            .put("dayReviews", JSONObject().put(today, JSONObject().put("activityId", "a1").put("verdict", "良好").put("score", 90)))
        val state = buildTrainUiState(
            FakeTrainRepository(data, profile, ai = true),
            TrainRuntime(todayIso = today, selectedIso = today, pushing = true),
            reviewingIso = today
        )

        assertEquals(1, state.body.activities.size)
        assertEquals("a1", state.body.linked?.optString("id"))
        assertEquals("良好", state.body.review?.optString("verdict"))
        assertTrue(state.body.reviewing)
        assertTrue(state.body.aiReady)
        assertTrue(state.body.pushing)
    }

    @Test fun projectsWeekEditIntoAdjustPanelState() {
        val today = LocalDate.now().toString()
        val profile = testProfile()
        val base = JSONObject()
        val start = java.time.LocalDate.now()
            .with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
            .toString()
        base.put("weekEdits", JSONObject().put(start, JSONObject().put("longDay", 2).put("qualityDay", 1).put("scale", 0.85)))
        val state = buildTrainUiState(
            FakeTrainRepository(base, profile),
            TrainRuntime(todayIso = today, selectedIso = today),
            reviewingIso = null
        )

        val adjust = state.week?.adjust
        assertNotNull(adjust)
        assertEquals(2, adjust!!.longDay)
        assertEquals(1, adjust.qualityDay)
        assertEquals("0.85", adjust.scaleKey)
        assertTrue(adjust.hasEdit)
    }
}
