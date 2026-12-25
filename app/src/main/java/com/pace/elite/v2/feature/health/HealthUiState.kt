package com.pace.elite.v2.feature.health

import com.pace.elite.HealthDef
import org.json.JSONObject

internal data class HealthRuntime(
    val dark: Boolean,
    val detailKey: String? = null
)

internal data class HealthUiState(
    val dark: Boolean,
    val detailKey: String?,
    val rangeDays: Int,
    val records: List<JSONObject>,
    val detail: HealthDetailUiState?
)

internal data class HealthDetailUiState(
    val def: HealthDef,
    val valid: List<Pair<String, Double>>,
    val range: Pair<Float, Float>,
    val avg: Double?,
    val status: String,
    val values: List<Float?>,
    val labels: List<String>,
    val rangeDays: Int
)

internal sealed interface HealthAction {
    data class SetRange(val days: Int) : HealthAction
    data class SelectMetric(val key: String) : HealthAction
    data object OpenDaily : HealthAction
}
