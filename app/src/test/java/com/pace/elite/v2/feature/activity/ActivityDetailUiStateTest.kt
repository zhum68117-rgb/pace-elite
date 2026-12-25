package com.pace.elite.v2.feature.activity

import com.pace.elite.ActivityDetailState
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityDetailUiStateTest {
    private fun detail(loading: Boolean = false): ActivityDetailState {
        val activity = JSONObject()
            .put("id", "a1").put("name", "晨跑").put("typeKey", "running")
            .put("date", "2026-12-23").put("durationSec", 1800.0).put("distanceM", 5000.0).put("avgHR", 150.0)
        val samples = JSONArray()
            .put(JSONObject().put("t", 0).put("hr", 130).put("cad", 170).put("speed", 2.8))
            .put(JSONObject().put("t", 60).put("hr", 150).put("cad", 175).put("speed", 3.0))
            .put(JSONObject().put("t", 120).put("hr", 160).put("cad", 178).put("speed", 3.2))
        val route = JSONArray()
            .put(JSONArray().put(31.20).put(121.40))
            .put(JSONArray().put(31.21).put(121.41))
        val splits = JSONArray().put(
            JSONObject().put("name", "Lap 1").put("durationSec", 600.0)
                .put("distanceM", 2000.0).put("cadence", 175.0)
        )
        val full = JSONObject()
            .put("activity", activity)
            .put("samples", samples)
            .put("route", route)
            .put("splits", splits)
        return ActivityDetailState(full, loading = loading)
    }

    @Test fun projectsKpisChartsZonesAndContext() {
        val state = buildActivityDetailUiState(
            frame = detail(),
            connected = true,
            dark = true,
            lthr = 180,
            strength = null
        )

        assertTrue(state.dark)
        assertTrue(state.connected)
        assertFalse(state.loading)
        assertEquals("a1", state.activity.optString("id"))
        assertEquals("run", state.category)
        assertTrue(state.isRun)
        assertTrue(state.kpis.isNotEmpty())
        assertNotNull(state.hrRange)
        assertNotNull(state.paceRange)
        assertNotNull(state.cadenceRange)
        assertEquals(3, state.labels.size)
        assertTrue(state.zones.isNotEmpty())
        assertTrue(state.hasLapCadence)
        assertTrue(state.hasPerformanceDetail)
        assertTrue(state.hasContext)
    }

    @Test fun summaryOnlyLoadingFrameHasNoPerformanceDetail() {
        val summary = JSONObject()
            .put("id", "a2").put("name", "活动").put("typeKey", "other")
            .put("durationSec", 1200.0).put("distanceM", 3000.0)
        val frame = ActivityDetailState(JSONObject().put("activity", summary), loading = true)
        val state = buildActivityDetailUiState(frame, connected = false, dark = false, lthr = 180, strength = null)

        assertTrue(state.loading)
        assertFalse(state.connected)
        assertFalse(state.hasPerformanceDetail)
        assertFalse(state.hasContext)
        assertTrue(state.labels.isEmpty())
    }
}
