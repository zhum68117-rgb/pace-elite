package com.pace.elite

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/** Keep missing measurements as gaps, including dropped sensor packets. */
internal fun chartRuns(values: List<Float?>): List<IntRange> = buildList {
    var start = -1
    for (i in values.indices) {
        if (values[i]?.isFinite() == true) {
            if (start < 0) start = i
        } else if (start >= 0) {
            add(start until i)
            start = -1
        }
    }
    if (start >= 0) add(start..values.lastIndex)
}

/** Choose a real measurement closest in time, never the interpolated curve. */
internal fun nearestChartPoint(values: List<Float?>, positions: List<Float>, target: Float): Int? {
    if (!target.isFinite() || values.size != positions.size) return null
    var nearest: Int? = null
    var distance = Float.POSITIVE_INFINITY
    for (index in values.indices) {
        if (values[index]?.isFinite() != true) continue
        val delta = abs(positions[index] - target)
        if (delta < distance) {
            distance = delta
            nearest = index
        }
    }
    return nearest
}

internal data class ActivityLine(val values: List<Float?>) {
    val bounds: Pair<Float, Float>? = values.filterNotNull().takeIf { it.size >= 2 }?.let { it.min() to it.max() }
}

/** All metrics share the same timeline. X positions are elapsed time, not sample indices. */
internal class ActivitySeries(samples: JSONArray) {
    val seconds: List<Double>
    val positions: List<Float>
    val heartRate: ActivityLine
    val cadence: ActivityLine
    val pace: ActivityLine
    val timed: Boolean

    init {
        val rows = List(samples.length()) { samples.optJSONObject(it) }
        timed = rows.any { it?.optDouble("t", Double.NaN)?.isFinite() == true }
        val times = ArrayList<Double>()
        val points = ArrayList<JSONObject?>()
        for ((index, row) in rows.withIndex()) {
            val t = if (timed) row?.optDouble("t", Double.NaN) ?: Double.NaN else index.toDouble()
            if (!t.isFinite() || t < 0 || (times.isNotEmpty() && t <= times.last())) continue
            points += row
            times += t
        }
        // Garmin may downsample long sessions. Only break at unusually long
        // intervals relative to this recording's normal sampling cadence.
        val intervals = times.zipWithNext { a, b -> b - a }.sorted()
        val typical = intervals.getOrNull((intervals.size - 1).coerceAtLeast(0) / 2) ?: 0.0
        val gap = if (intervals.size < 2) 30.0 else maxOf(30.0, 4 * typical)
        val elapsed = ArrayList<Double>()
        val hr = ArrayList<Float?>()
        val cad = ArrayList<Float?>()
        val paceValues = ArrayList<Float?>()
        for (i in times.indices) {
            val t = times[i]
            if (i > 0 && t - times[i - 1] > gap) {
                elapsed += (t + times[i - 1]) / 2
                hr.add(null)
                cad.add(null)
                paceValues.add(null)
            }
            val row = points[i]
            fun positive(key: String) = row?.optDouble(key, Double.NaN)?.toFloat()?.takeIf { it.isFinite() && it > 0 }
            elapsed += t
            hr += positive("hr")
            cad += positive("cad")
            paceValues += positive("speed")?.takeIf { it > 0.4f }?.let { 1000f / it }
        }
        seconds = elapsed
        val first = elapsed.firstOrNull() ?: 0.0
        val span = (elapsed.lastOrNull() ?: first) - first
        positions = elapsed.map { if (span > 0.0) ((it - first) / span).toFloat() else 0.5f }
        heartRate = ActivityLine(hr)
        cadence = ActivityLine(cad)
        pace = ActivityLine(paceValues)
    }
}

internal data class V4ZoneRow(
    val zone: Int, val name: String, val seconds: Double, val percent: Double,
    val minHR: Double, val maxHR: Double, val estimated: Boolean = false
)

internal fun v4Zones(detail: JSONObject, series: ActivitySeries, lthr: Int): List<V4ZoneRow> {
    val external = detail.optJSONArray("hrZones")?.takeIf { it.length() > 0 } ?: detail.optJSONArray("heartRateZones")
    val zones = mutableListOf<V4ZoneRow>()
    if (external != null) {
        for (i in 0 until external.length()) {
            val z = external.optJSONObject(i) ?: continue
            fun number(key: String) = z.optDouble(key, 0.0).takeIf { it.isFinite() && it > 0 } ?: 0.0
            val seconds = number("seconds").takeIf { it > 0 } ?: number("secsInZone")
            val num = z.optInt("zone", i + 1)
            zones += V4ZoneRow(num, z.optString("name", "Z$num"), seconds, number("percent"), number("minHR"), number("maxHR"))
        }
        val total = zones.sumOf { it.seconds }
        val percentTotal = zones.sumOf { it.percent }
        if (total > 0 || percentTotal > 0) {
            return zones.map { z ->
                // Some responses omit percentages, or express them as fractions.
                val fraction = if (total > 0) z.seconds / total else z.percent / percentTotal
                z.copy(percent = fraction * 100)
            }
        }
    }
    if (!series.timed || lthr <= 0) return emptyList()
    val secs = DoubleArray(5)
    for (i in 1 until series.seconds.size) {
        val hr = series.heartRate.values[i - 1] ?: continue
        if (series.heartRate.values[i] == null) continue
        val dt = series.seconds[i] - series.seconds[i - 1]
        val ratio = hr.toDouble() / lthr
        val zi = when {
            ratio < 0.80 -> 0
            ratio < 0.90 -> 1
            ratio < 0.95 -> 2
            ratio < 1.0 -> 3
            else -> 4
        }
        secs[zi] += dt
    }
    val total = secs.sum()
    if (total <= 0) return emptyList()
    val names = listOf("Z1 轻松", "Z2 有氧", "Z3 节奏", "Z4 阈值", "Z5 冲刺")
    val bounds = listOf(0.0 to 0.80, 0.80 to 0.90, 0.90 to 0.95, 0.95 to 1.0, 1.0 to 0.0)
    return secs.indices.filter { secs[it] > 0 }.map { i ->
        V4ZoneRow(i + 1, names[i], secs[i], secs[i] / total * 100, lthr * bounds[i].first, lthr * bounds[i].second, estimated = true)
    }
}
