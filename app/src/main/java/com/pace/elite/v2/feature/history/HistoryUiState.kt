package com.pace.elite.v2.feature.history

import org.json.JSONObject

internal data class HistoryRuntime(
    val dark: Boolean
)

internal data class HistoryUiState(
    val dark: Boolean,
    val filter: String,
    val group: String,
    val totalCount: Int,
    val filteredCount: Int,
    val groups: List<HistoryGroupUiState>
)

internal data class HistoryGroupUiState(
    val label: String,
    val acts: List<JSONObject>
)

internal sealed interface HistoryAction {
    data class SetFilter(val filter: String) : HistoryAction
    data class SetGroup(val group: String) : HistoryAction
    data class OpenActivity(val activity: JSONObject) : HistoryAction
}
