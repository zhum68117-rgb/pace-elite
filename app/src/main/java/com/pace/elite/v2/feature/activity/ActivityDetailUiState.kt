package com.pace.elite.v2.feature.activity

import com.pace.elite.ActivitySeries
import com.pace.elite.StrengthReport
import com.pace.elite.V4ZoneRow
import org.json.JSONArray
import org.json.JSONObject

internal data class ActivityDetailRuntime(
    val activityId: String,
    val summary: JSONObject?,
    val dark: Boolean
)

internal data class ActivityDetailUiState(
    val dark: Boolean,
    val connected: Boolean,
    val loading: Boolean,
    val notice: String,
    val failed: Boolean,
    val activity: JSONObject,
    val category: String,
    val route: JSONArray,
    val splits: JSONArray,
    val isRun: Boolean,
    val isElliptical: Boolean,
    val hasLapCadence: Boolean,
    val kpis: List<Triple<String, String, String>>,
    val series: ActivitySeries,
    val labels: List<String>,
    val zones: List<V4ZoneRow>,
    val hrRange: Pair<Float, Float>?,
    val paceRange: Pair<Float, Float>?,
    val cadenceRange: Pair<Float, Float>?,
    val strength: StrengthReport?,
    val hasPerformanceDetail: Boolean,
    val hasContext: Boolean
)

internal sealed interface ActivityDetailAction {
    data object Refresh : ActivityDetailAction
}
