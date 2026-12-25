package com.pace.elite.v2.feature.train

import com.pace.elite.PlanDay
import com.pace.elite.PlanWeek
import com.pace.elite.Profile
import org.json.JSONObject

/** 外壳传入的瞬时状态；课表、完成状态、活动与周调整均来自 TrainStateRepository。 */
internal data class TrainRuntime(
    val todayIso: String,
    val selectedIso: String,
    val pushing: Boolean = false,
    val dark: Boolean = false
)

internal data class TrainUiState(
    val dark: Boolean,
    val week: TrainWeekUiState?,
    val body: TrainBodyUiState
)

internal data class TrainWeekUiState(
    val week: PlanWeek,
    val weekIndex: Int,
    val weekCount: Int,
    val selectedIso: String,
    val todayIso: String,
    val doneDays: Set<String>,
    val goalLine: String,
    val upcoming: Boolean,
    val todayTargetIso: String,
    val prevTargetIso: String?,
    val nextTargetIso: String?,
    val adjust: TrainWeekAdjustUiState?
)

internal data class TrainWeekAdjustUiState(
    val trainDays: Set<Int>,
    val longDay: Int?,
    val qualityDay: Int?,
    val scale: Double,
    val scaleKey: String,
    val hasEdit: Boolean
)

internal data class TrainBodyUiState(
    val weekIndex: Int,
    val selectedIso: String,
    val day: PlanDay,
    val profile: Profile,
    val dark: Boolean,
    val todayIso: String,
    val boundary: Boolean,
    val done: Boolean,
    val connected: Boolean,
    val pushing: Boolean,
    val activities: List<JSONObject>,
    val linked: JSONObject?,
    val review: JSONObject?,
    val reviewing: Boolean,
    val aiReady: Boolean
)

internal sealed interface TrainAction {
    data class SelectIso(val iso: String) : TrainAction
    data class ToggleDone(val iso: String) : TrainAction
    data class OpenDaily(val iso: String) : TrainAction
    data class OpenOverride(val iso: String) : TrainAction
    data object OpenProfile : TrainAction
    data class OpenActivity(val activity: JSONObject) : TrainAction
    data object PushWorkout : TrainAction
    data class LinkActivity(val activityId: String?) : TrainAction
    data object ReviewActivity : TrainAction
    data object RevertDay : TrainAction
    data class SetLongDay(val weekStart: String, val day: Int, val qualityDay: Int?, val scale: Double) : TrainAction
    data class SetQualityDay(val weekStart: String, val longDay: Int?, val day: Int, val scale: Double) : TrainAction
    data class SetWeekScale(val weekStart: String, val longDay: Int?, val qualityDay: Int?, val scaleKey: String) : TrainAction
    data class ClearWeekEdit(val weekStart: String) : TrainAction
}
