package com.pace.elite.v2.feature.me

import com.pace.elite.Profile
import com.pace.elite.TemplatePlan
import com.pace.elite.testProfile
import com.pace.elite.v2.data.AppStateRepository
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MeUiStateTest {
    private class FakeRepository(
        private val data: JSONObject,
        private val profile: Profile
    ) : AppStateRepository {
        override val state: JSONObject get() = data
        override fun profile(): Profile = profile
        override fun template(): TemplatePlan = TemplatePlan()
        override fun daily(iso: String): JSONObject? = data.optJSONObject("daily")?.optJSONObject(iso)
        override fun done(iso: String): Boolean = data.optJSONObject("done")?.optBoolean(iso, false) == true
        override fun setDaily(iso: String, record: JSONObject) = Unit
        override fun clearDaily(iso: String) = Unit
    }

    @Test fun projectsProfileActivitiesHealthAndSyncState() {
        val older = JSONObject().put("id", "a1").put("date", "2026-12-01").put("start", "2026-12-01T07:00:00")
        val newer = JSONObject().put("id", "a2").put("date", "2026-12-20").put("start", "2026-12-20T08:00:00")
        val data = JSONObject()
            .put(
                "garmin", JSONObject()
                    .put("connected", true)
                    .put("activities", JSONArray().put(older).put(newer))
            )
            .put("daily", JSONObject().put("2026-12-20", JSONObject().put("hrv", 70).put("pain", 0)))
        val state = buildMeUiState(
            FakeRepository(data, testProfile()),
            MeRuntime(dark = true, syncing = true)
        )

        assertEquals(2, state.acts.size)
        assertEquals("a2", state.acts[0].optString("id"))
        assertEquals("a1", state.acts[1].optString("id"))
        assertTrue(state.connected)
        assertTrue(state.syncing)
        assertTrue(state.dark)
        assertTrue(state.records.any { it.optString("date") == "2026-12-20" })
        assertEquals("测试运动员", state.profile.name)
    }
}
