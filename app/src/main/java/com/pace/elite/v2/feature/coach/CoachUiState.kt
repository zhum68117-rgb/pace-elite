package com.pace.elite.v2.feature.coach

import com.pace.elite.CoachChatMessage
import com.pace.elite.PlanDay
import com.pace.elite.PlanWeek
import com.pace.elite.Profile
import com.pace.elite.ThinkLevel
import com.pace.elite.V4TrainingSummary
import org.json.JSONObject

internal data class CoachRuntime(
    val todayIso: String,
    val dark: Boolean = false
)

internal data class CoachUiState(
    val dark: Boolean,
    val chatOpen: Boolean,
    val input: String,
    val messages: List<CoachChatMessage>,
    val sending: Boolean,
    val phase: String,
    val error: String?,
    val thinkLevel: ThinkLevel,
    val webSearch: Boolean,
    val chatSuggestion: JSONObject?,
    val briefing: CoachBriefingUiState
)

internal data class CoachBriefingUiState(
    val profile: Profile,
    val today: PlanDay,
    val rec: JSONObject?,
    val status: String,
    val coachDesc: String,
    val aiSummary: String?,
    val currentWeek: PlanWeek?,
    val doneDays: Int,
    val todayDone: Boolean,
    val weekDoneDays: Set<String>,
    val buttonLabel: String,
    val training: V4TrainingSummary
)

internal sealed interface CoachAction {
    data class InputChanged(val value: String) : CoachAction
    data object Send : CoachAction
    data object Stop : CoachAction
    data object OpenChat : CoachAction
    data object CloseChat : CoachAction
    data object ClearChat : CoachAction
    data class DeleteMessage(val logIndex: Int) : CoachAction
    data class SetThinkLevel(val level: ThinkLevel) : CoachAction
    data class SetWebSearch(val enabled: Boolean) : CoachAction
    data object ApplySuggestion : CoachAction
    data object DismissSuggestion : CoachAction
    data object OpenAiConfig : CoachAction
    data object OpenTrainingStatus : CoachAction
    data object OpenRecovery : CoachAction
    data object OpenTraining : CoachAction
}
