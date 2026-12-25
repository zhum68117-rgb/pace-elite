package com.pace.elite.v2.feature.home

import com.pace.elite.Profile
import com.pace.elite.TemplatePlan
import com.pace.elite.testProfile
import com.pace.elite.v2.data.AppStateRepository
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HomeUiStateTest {
    private class FakeRepository(
        private val data: JSONObject,
        private val profile: Profile,
        private val template: TemplatePlan = TemplatePlan(),
        private val daily: Map<String, JSONObject> = emptyMap()
    ) : AppStateRepository {
        override val state: JSONObject get() = data
        override fun profile(): Profile = profile
        override fun template(): TemplatePlan = template
        override fun daily(iso: String): JSONObject? = daily[iso]
        override fun done(iso: String): Boolean = data.optJSONObject("done")?.optBoolean(iso, false) == true
        override fun setDaily(iso: String, record: JSONObject) = Unit
        override fun clearDaily(iso: String) = Unit
    }

    @Test fun mapsRecoveryAndTodayFromRepository() {
        val today = LocalDate.now().toString()
        val profile = testProfile()
        val dailyRecord = JSONObject().put("hrv", 72).put("rhr", 46).put("sleepQuality", "low")
        val data = JSONObject()
            .put("done", JSONObject().put(today, true))
            .put("daily", JSONObject().put(today, dailyRecord))
            .put("garmin", JSONObject().put("connected", true))
        val repo = FakeRepository(data, profile, daily = mapOf(today to dailyRecord))

        val state = buildHomeUiState(
            repo,
            HomeRuntime(todayIso = today, pushing = false, dark = true),
            recoveryOpen = false,
            recoveryDate = today
        )

        assertEquals(today, state.today.iso)
        assertTrue(state.dark)
        assertEquals("72 ms", state.recovery.hrvText)
        assertEquals("46 bpm", state.recovery.rhrText)
        assertEquals("低", state.recovery.sleepText)
        assertEquals("基准 78", state.recovery.hrvNote)
        assertTrue(state.todaySummary.connected)
        assertEquals(!state.today.isNotice, state.todaySummary.done)
        assertNotNull(state.week)
        assertEquals(7, state.week!!.week.days.size)
    }

    @Test fun keepsEditingDateIndependentFromTodayRecovery() {
        val today = LocalDate.now().toString()
        val yesterday = LocalDate.now().minusDays(1).toString()
        val profile = testProfile()
        val data = JSONObject().put("done", JSONObject())
        val oldRecord = JSONObject().put("hrv", 60)
        val repo = FakeRepository(data, profile, daily = mapOf(yesterday to oldRecord))

        val state = buildHomeUiState(
            repo,
            HomeRuntime(todayIso = today, dark = false),
            recoveryOpen = true,
            recoveryDate = yesterday
        )

        assertTrue(state.recovery.open)
        assertEquals(yesterday, state.recovery.editingIso)
        assertEquals("60", JSONObject(state.recovery.editingRecordJson!!).optString("hrv"))
        assertFalse(state.recovery.editingRecordJson.isNullOrBlank())
    }
}
