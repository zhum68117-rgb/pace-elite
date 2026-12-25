package com.pace.elite.v2.feature.status

import com.pace.elite.Profile
import com.pace.elite.TemplatePlan
import com.pace.elite.testProfile
import com.pace.elite.v2.data.AppStateRepository
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrainingStatusUiStateTest {
    private class FakeRepository(
        private val data: JSONObject,
        private val profile: Profile = testProfile(goal = "半马")
    ) : AppStateRepository {
        override val state: JSONObject get() = data
        override fun profile(): Profile = profile
        override fun template(): TemplatePlan = TemplatePlan()
        override fun daily(iso: String): JSONObject? = null
        override fun done(iso: String): Boolean = false
        override fun setDaily(iso: String, record: JSONObject) = Unit
        override fun clearDaily(iso: String) = Unit
    }

    @Test fun projectsConnectedTrainingLoadAndGoal() {
        val data = JSONObject().put(
            "garmin", JSONObject()
                .put("connected", true)
                .put("activities", JSONArray().put(JSONObject().put("id", "a1")))
                .put("trainingStatus", JSONObject().put("trainingStatusFeedbackPhrase", "PRODUCTIVE"))
        )
        val state = buildTrainingStatusUiState(
            FakeRepository(data),
            TrainingStatusRuntime(dark = true, syncing = true)
        )
        assertTrue(state.dark)
        assertTrue(state.connected)
        assertTrue(state.syncing)
        assertEquals("半马", state.goal)
        assertEquals(1, state.activities.length())
        assertTrue(state.summary.label.isNotBlank())
    }

    @Test fun disconnectedStateHidesGarminOnlySectionsByFlag() {
        val data = JSONObject().put("garmin", JSONObject().put("connected", false))
        val state = buildTrainingStatusUiState(
            FakeRepository(data),
            TrainingStatusRuntime(dark = false)
        )
        assertFalse(state.connected)
        assertFalse(state.syncing)
        assertEquals(0, state.activities.length())
    }
}
