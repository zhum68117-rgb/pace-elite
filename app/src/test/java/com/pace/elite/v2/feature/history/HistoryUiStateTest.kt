package com.pace.elite.v2.feature.history

import com.pace.elite.Profile
import com.pace.elite.TemplatePlan
import com.pace.elite.testProfile
import com.pace.elite.v2.data.AppStateRepository
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryUiStateTest {
    private class FakeRepository(private val data: JSONObject) : AppStateRepository {
        override val state: JSONObject get() = data
        override fun profile(): Profile = testProfile()
        override fun template(): TemplatePlan = TemplatePlan()
        override fun daily(iso: String): JSONObject? = null
        override fun done(iso: String): Boolean = false
        override fun setDaily(iso: String, record: JSONObject) = Unit
        override fun clearDaily(iso: String) = Unit
    }

    private fun sampleRepo(): FakeRepository {
        val acts = JSONArray()
            .put(JSONObject().put("id", "a1").put("name", "晨跑").put("typeKey", "running").put("date", "2026-12-23").put("start", "2026-12-23T07:00:00"))
            .put(JSONObject().put("id", "a2").put("name", "椭圆机").put("typeKey", "elliptical").put("date", "2026-11-05").put("start", "2026-11-05T18:00:00"))
            .put(JSONObject().put("id", "a3").put("name", "慢跑").put("typeKey", "running").put("date", "2025-06-01").put("start", "2025-06-01T08:00:00"))
        return FakeRepository(JSONObject().put("garmin", JSONObject().put("activities", acts)))
    }

    @Test fun groupsByMonthDescendingAndFiltersBySport() {
        val repo = sampleRepo()
        val month = buildHistoryUiState(repo, HistoryRuntime(dark = true), filter = "all", group = "month")
        assertTrue(month.dark)
        assertEquals(3, month.totalCount)
        assertEquals(3, month.filteredCount)
        assertEquals(listOf("2026年12月", "2026年11月", "2025年6月"), month.groups.map { it.label })

        val runs = buildHistoryUiState(repo, HistoryRuntime(dark = false), filter = "run", group = "year")
        assertEquals(3, runs.totalCount)
        assertEquals(2, runs.filteredCount)
        assertEquals(listOf("2026年", "2025年"), runs.groups.map { it.label })
        assertEquals(listOf("a1"), runs.groups[0].acts.map { it.optString("id") })
    }

    @Test fun weekGroupingProducesRangeLabels() {
        val state = buildHistoryUiState(
            sampleRepo(), HistoryRuntime(dark = false), filter = "all", group = "week"
        )
        assertEquals(3, state.groups.size)
        assertTrue(state.groups.all { it.label.contains(" – ") || it.label == "未知日期" })
    }
}
