package com.pace.elite

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class ActivityDetailTest {
    private val summary = JSONObject("""{"id":"42","name":"新名称","durationSec":99}""")
    private val cached = JSONObject("""
        {"activity":{"id":"42","name":"旧名称","cadence":81},
         "samples":[{"t":0,"hr":100},{"t":1,"hr":110}],"splits":[{"index":1}]}
    """)
    private val now = 100_000_000L
    private val states = mutableListOf<ActivityDetailState>()
    private var saved: JSONObject? = null
    private var calls = 0

    private fun load(
        local: JSONObject? = cached,
        connected: Boolean = true,
        force: Boolean = false,
        response: () -> JSONObject = { error("network unavailable") }
    ) = runBlocking {
        val loader = ActivityDetailLoader({ local }, { calls++; response() }, { _, data -> saved = data }, { now })
        loader.load(summary, connected, force) { states += it }
    }

    @Test fun detailKeepsCompleteSnapshotUntilRefreshOrConnectionChange() = runBlocking {
        var reads = 0
        val loader = ActivityDetailLoader({ reads++; cached }, { cached }, { _, _ -> }, { now })
        val visit = DetailVisit(summary)
        visit.load(loader, false)
        val ready = visit.state
        assertFalse(ready.loading)
        assertTrue(ready.detail.has("samples") && ready.detail.has("splits"))
        visit.load(loader, false)
        assertSame(ready, visit.state)
        assertEquals(1, reads)
        visit.load(loader, true)
        assertEquals(2, reads)
        visit.load(loader, true, force = true)
        assertEquals(3, reads)
        assertTrue(DetailVisit(summary).state.loading)
    }

    @Test fun legacyRunningCurveAndLapAreConvertedOnceWithoutMutatingCache() {
        summary.put("typeKey", "trail_running").put("cadence", 170)
        cached.put("samples", JSONArray("""[{"cad":84},{"cad":86},{"cad":0}]"""))
        cached.put("splits", JSONArray("""[{"cadence":88}]"""))
        load(connected = false)
        val detail = states.single().detail
        GarminService.normalizeRunCadence(detail)
        assertEquals(listOf(168f, 172f, null), ActivitySeries(detail.getJSONArray("samples")).cadence.values)
        assertEquals(170, detail.getJSONObject("activity").getInt("cadence"))
        assertEquals(176, detail.getJSONArray("splits").getJSONObject(0).getInt("cadence"))
        assertEquals(84, cached.getJSONArray("samples").getJSONObject(0).getInt("cad"))
    }

    @Test fun fullStepSeriesKeepsWalkingBreakAndCorrectsSingleFootAverage() {
        summary.put("typeKey", "running")
        cached.put("samples", JSONArray("""[{"cad":170},{"cad":88},{"cad":180}]"""))
        load(connected = false)
        val detail = states.single().detail
        assertEquals(162, detail.getJSONObject("activity").getInt("cadence"))
        assertEquals(88, detail.getJSONArray("samples").getJSONObject(1).getInt("cad"))
    }

    @Test fun nonRunningCadenceIsNeverDoubled() {
        cached.put("samples", JSONArray("""[{"cad":84},{"cad":86}]"""))
        for (sport in listOf("cycling", "elliptical", "walking")) {
            summary.put("typeKey", sport)
            load(connected = false)
            val detail = states.last().detail
            assertEquals(81, detail.getJSONObject("activity").getInt("cadence"))
            assertEquals(84, detail.getJSONArray("samples").getJSONObject(0).getInt("cad"))
        }
    }

    @Test fun freshCacheUsesCurrentSummaryWithoutNetworkOrMutation() {
        cached.put("_cachedAt", now - 1)
        load()
        val result = states.single()
        assertFalse(result.loading)
        assertEquals(0, calls)
        assertEquals("新名称", result.detail.getJSONObject("activity").getString("name"))
        assertEquals(81, result.detail.getJSONObject("activity").getInt("cadence"))
        assertEquals("旧名称", cached.getJSONObject("activity").getString("name"))
    }

    @Test fun offlineAndMismatchedIdsNeverReturnOtherActivity() {
        cached.getJSONObject("activity").put("id", "43")
        load(connected = false)
        assertEquals(0, calls)
        assertSame(summary, states.single().detail)
        assertFalse(states.single().loading)
    }

    @Test fun failedRefreshKeepsLegacyCacheAndSuppressesRawErrors() {
        load()
        assertEquals(1, calls)
        assertTrue(states.first().loading)
        assertTrue(states.last().failed)
        assertFalse(states.last().notice.contains("network unavailable"))
        assertEquals(2, states.last().detail.getJSONArray("samples").length())
        assertNull(saved)
    }

    @Test fun emptySubResponsesDoNotErasePreviouslySavedCurves() {
        cached.put("_cachedAt", now - 2)
        load(force = true) {
            JSONObject("""{"activity":{"id":"42"},"samples":[],"splits":[{"index":2}]}""")
        }
        assertEquals(1, calls)
        assertTrue(saved!!.getBoolean("_partial"))
        assertEquals(99, saved!!.getJSONObject("activity").getInt("durationSec"))
        assertEquals(2, saved!!.getJSONArray("samples").length())
        assertEquals(2, saved!!.getJSONArray("splits").getJSONObject(0).getInt("index"))
        assertSame(saved, states.last().detail)
    }

    @Test fun wrongResponseDoesNotPoisonCache() {
        load { JSONObject("""{"activity":{"id":"41"}}""") }
        assertTrue(states.last().failed)
        assertNull(saved)
    }

    @Test fun stalePartialCacheIsRetriedSoonerThanCompleteCache() {
        cached.put("_cachedAt", now - 600_000).put("_partial", true)
        load { cached }
        assertEquals(1, calls)
        assertFalse(states.last().failed)
        assertFalse(saved!!.getBoolean("_partial"))
    }

    @Test fun cancelDuringBlockingRequestDoesNotPublishOrWrite() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val loader = ActivityDetailLoader({ null }, {
            entered.complete(Unit)
            check(release.await(4, TimeUnit.SECONDS))
            cached
        }, { _, data -> saved = data })
        val job = launch { loader.load(summary, true, false) { states += it } }
        withTimeout(4_000) { entered.await() }
        job.cancel()
        release.countDown()
        job.join()
        assertTrue(states.single().loading)
        assertNull(saved)
    }

    @Test fun chartRespectsRecordedTimeAndGaps() {
        val series = ActivitySeries(JSONArray("""
            [{"t":0,"hr":121,"cad":70},{"t":2,"hr":130,"cad":0},{"t":7,"cad":72},{"t":10,"hr":120,"cad":75}]
        """))
        assertEquals(listOf(0f, 0.2f, 0.7f, 1f), series.positions)
        assertEquals(listOf(0..1, 3..3), chartRuns(series.heartRate.values))
        assertEquals(listOf(0..0, 2..3), chartRuns(series.cadence.values))
        assertEquals(2.0, v4Zones(JSONObject(), series, 177).sumOf { it.seconds }, 0.001)
    }

    @Test fun longPauseAndDuplicateSamplesDoNotCreatePhantomZoneTime() {
        val series = ActivitySeries(JSONArray("""
            [{"t":0,"hr":130},{"t":1,"hr":140},{"t":1,"hr":150},{"t":300,"hr":180},{"t":301,"hr":181}]
        """))
        assertEquals(2, chartRuns(series.heartRate.values).size)
        val zones = v4Zones(JSONObject(), series, 175)
        assertEquals(2.0, zones.sumOf { it.seconds }, 0.001)
        assertTrue(zones.all { it.estimated })
    }

    @Test fun officialZoneSecondsWorkWithoutPercentOrSampleData() {
        val detail = JSONObject("""{"hrZones":[{"zone":1,"seconds":40},{"zone":2,"seconds":120}]}""")
        val zones = v4Zones(detail, ActivitySeries(JSONArray()), 170)
        assertEquals(listOf(25.0, 75.0), zones.map { it.percent })
        assertTrue(zones.none { it.estimated })
    }

    @Test fun missingTimestampsCannotBeUsedToEstimateZoneDuration() {
        val series = ActivitySeries(JSONArray("""[{"hr":133},{"hr":139}]"""))
        assertFalse(series.timed)
        assertTrue(v4Zones(JSONObject(), series, 175).isEmpty())
        assertNull(series.pace.bounds)
        assertEquals(emptyList<IntRange>(), chartRuns(listOf(Float.NaN, null, Float.NEGATIVE_INFINITY)))
    }

    @Test fun pointSelectionUsesElapsedTimeAndSkipsMissingValues() {
        val positions = listOf(0f, 0.05f, 0.25f, 1f)
        val values = listOf(100f, 110f, null, 125f)
        assertEquals(1, nearestChartPoint(values, positions, 0.25f))
        assertEquals(3, nearestChartPoint(values, positions, 0.95f))
        assertNull(nearestChartPoint(listOf(null, Float.NaN), listOf(0f, 1f), 0.1f))
    }

    @Test fun emptySummaryDoesNotSuppressRetriesForSixHours() {
        load(JSONObject("""{"activity":{"id":"42"}}""").put("_cachedAt", now - 600_001L)) { cached }
        assertEquals(1, calls)
        assertEquals(2, saved!!.getJSONArray("samples").length())
    }

    @Test fun twoWidelySeparatedSamplesDoNotImplyContinuousRecording() {
        val series = ActivitySeries(JSONArray("""[{"t":0,"hr":100},{"t":900,"hr":130}]"""))
        assertEquals(2, chartRuns(series.heartRate.values).size)
        assertTrue(v4Zones(JSONObject(), series, 165).isEmpty())
    }

    @Test fun explicitZeroIsDifferentFromAnOmittedMetric() {
        cached.getJSONObject("activity").put("distanceM", 100.0)
        load { JSONObject("""{"activity":{"id":"42","distanceM":0}}""") }
        val activity = saved!!.getJSONObject("activity")
        assertEquals(0.0, activity.getDouble("distanceM"), 0.0)
        assertEquals(99, activity.getInt("durationSec"))
    }
}
