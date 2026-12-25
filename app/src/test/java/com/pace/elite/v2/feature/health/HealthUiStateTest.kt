package com.pace.elite.v2.feature.health

import com.pace.elite.Profile
import com.pace.elite.TemplatePlan
import com.pace.elite.testProfile
import com.pace.elite.v2.data.AppStateRepository
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HealthUiStateTest {
    private class FakeRepository(
        private val data: JSONObject,
        private val profile: Profile = testProfile()
    ) : AppStateRepository {
        override val state: JSONObject get() = data
        override fun profile(): Profile = profile
        override fun template(): TemplatePlan = TemplatePlan()
        override fun daily(iso: String): JSONObject? = data.optJSONObject("daily")?.optJSONObject(iso)
        override fun done(iso: String): Boolean = false
        override fun setDaily(iso: String, record: JSONObject) = Unit
        override fun clearDaily(iso: String) = Unit
    }

    private fun sampleData(): JSONObject {
        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        return JSONObject().put(
            "daily", JSONObject()
                .put(today.toString(), JSONObject().put("hrv", 72).put("rhr", 48).put("pain", 0))
                .put(yesterday.toString(), JSONObject().put("hrv", 68).put("rhr", 50).put("pain", 0))
        )
    }

    @Test fun overviewStateUsesRangeAndRecords() {
        val state = buildHealthUiState(
            FakeRepository(sampleData()),
            HealthRuntime(dark = true, detailKey = null),
            rangeDays = 7
        )

        assertTrue(state.dark)
        assertNull(state.detailKey)
        assertNull(state.detail)
        assertEquals(7, state.rangeDays)
        assertEquals(2, state.records.size)
    }

    @Test fun detailStateProjectsSeriesAverageAndStatus() {
        val state = buildHealthUiState(
            FakeRepository(sampleData()),
            HealthRuntime(dark = false, detailKey = "hrv"),
            rangeDays = 7
        )

        val detail = state.detail
        assertNotNull(detail)
        assertEquals("hrv", detail!!.def.key)
        assertEquals(2, detail.valid.size)
        assertEquals(70.0, detail.avg!!, 0.001)
        assertEquals(7, detail.values.size)
        assertEquals(7, detail.labels.size)
        assertEquals(7, detail.rangeDays)
        assertTrue(detail.status in setOf("ok", "warn", "none"))
    }

    @Test fun unknownMetricFallsBackToFirstDefinition() {
        val state = buildHealthUiState(
            FakeRepository(sampleData()),
            HealthRuntime(dark = false, detailKey = "does-not-exist"),
            rangeDays = 30
        )
        assertEquals("rhr", state.detail!!.def.key)
    }
}
