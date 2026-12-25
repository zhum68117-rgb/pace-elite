package com.pace.elite.v2.feature.home

import com.pace.elite.PlanDay
import com.pace.elite.PlanWeek
import org.json.JSONObject

/** 由 v2 外壳传入的瞬时状态；结构性数据全部来自 AppStateRepository。 */
internal data class HomeRuntime(
    val todayIso: String,
    val syncing: Boolean = false,
    val pushing: Boolean = false,
    val dark: Boolean = false
)

internal data class HomeUiState(
    val dark: Boolean,
    val todayIso: String,
    val today: PlanDay,
    val recovery: HomeRecoveryUiState,
    val todaySummary: HomeTodayUiState,
    val week: HomeWeekUiState?
)

internal data class HomeRecoveryUiState(
    val status: String,
    val headline: String,
    val description: String,
    val extra: String,
    val score: Int?,
    val hrvText: String,
    val hrvNote: String?,
    val rhrText: String,
    val rhrNote: String?,
    val sleepText: String,
    val injuryText: String?,
    val open: Boolean,
    val editingIso: String,
    val editingRecordJson: String?
)

internal data class HomeTodayUiState(
    val done: Boolean,
    val active: Boolean,
    val connected: Boolean,
    val pushing: Boolean,
    val title: String,
    val description: String,
    val targetText: String?,
    val note: String?,
    val buttonLabel: String,
    val showSyncAction: Boolean,
    val syncLabel: String
)

internal data class HomeWeekUiState(
    val week: PlanWeek,
    val doneDays: Set<String>,
    val totalDays: Int
)

/** 页面仅向 ViewModel 发送动作，不直接触碰 store。 */
internal sealed interface HomeAction {
    data object OpenHealth : HomeAction
    data object OpenTraining : HomeAction
    data object ConnectGarmin : HomeAction
    data object PushWorkout : HomeAction
    data object ToggleRecovery : HomeAction
    data class SelectRecoveryDate(val iso: String) : HomeAction
    data class SaveRecovery(val iso: String, val record: JSONObject) : HomeAction
    data class ClearRecovery(val iso: String) : HomeAction
}
