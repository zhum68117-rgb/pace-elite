package com.pace.elite.v2.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pace.elite.Profile
import com.pace.elite.WeekChoices
import com.pace.elite.profileProblem
import com.pace.elite.v2.data.SecondaryStateRepository
import com.pace.elite.weekChoices
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class OnboardingRuntime(val todayIso: String, val dark: Boolean = false)
internal data class OnboardingUiState(
    val dark: Boolean,
    val name: String,
    val goal: String,
    val goalDate: String,
    val mode: String,
    val injury: String,
    val lthr: String,
    val baseRhr: String,
    val baseHrv: String,
    val resBase: String,
    val startDate: String,
    val trainDays: Set<Int>,
    val longDay: Int,
    val qualityDay: Int,
    val choice: WeekChoices,
    val problem: String?,
    val completed: Int,
    val total: Int,
    val scheduleHint: String,
    val goalPast: Boolean
)

internal sealed interface OnboardingAction {
    data class Name(val value: String) : OnboardingAction
    data class Goal(val value: String) : OnboardingAction
    data class GoalDate(val value: String) : OnboardingAction
    data class Mode(val value: String) : OnboardingAction
    data class Injury(val value: String) : OnboardingAction
    data class Lthr(val value: String) : OnboardingAction
    data class BaseRhr(val value: String) : OnboardingAction
    data class BaseHrv(val value: String) : OnboardingAction
    data class ResBase(val value: String) : OnboardingAction
    data class StartDate(val value: String) : OnboardingAction
    data class ToggleDay(val index: Int) : OnboardingAction
    data class SetLongDay(val index: Int) : OnboardingAction
    data class SetQualityDay(val index: Int) : OnboardingAction
    data object Done : OnboardingAction
}

internal class OnboardingViewModel(
    private val repository: SecondaryStateRepository,
    initialRuntime: OnboardingRuntime
) : ViewModel() {
    private var runtime = initialRuntime
    private val base: Profile = repository.profile()
    private var name = base.name
    private var goal = base.goal
    private var goalDate = base.goalDate
    private var mode = base.mode
    private var injury = base.injury
    private var lthr = if (base.lthr > 0) base.lthr.toString() else ""
    private var baseRhr = if (base.baseRhr > 0) base.baseRhr.toString() else ""
    private var baseHrv = if (base.baseHrv > 0) base.baseHrv.toString() else ""
    private var resBase = if (base.resBase > 0) base.resBase.toString() else ""
    private var startDate = base.startDate
    private var trainDays = base.trainDays.toSet()
    private var longDay = base.longDay
    private var qualityDay = base.qualityDay

    private val _uiState = MutableStateFlow(buildState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    fun setRuntime(next: OnboardingRuntime) {
        if (next == runtime) return
        runtime = next
        refresh()
    }

    fun onAction(action: OnboardingAction) {
        when (action) {
            is OnboardingAction.Name -> name = action.value
            is OnboardingAction.Goal -> goal = action.value
            is OnboardingAction.GoalDate -> goalDate = action.value
            is OnboardingAction.Mode -> mode = action.value
            is OnboardingAction.Injury -> injury = action.value
            is OnboardingAction.Lthr -> lthr = action.value
            is OnboardingAction.BaseRhr -> baseRhr = action.value
            is OnboardingAction.BaseHrv -> baseHrv = action.value
            is OnboardingAction.ResBase -> resBase = action.value
            is OnboardingAction.StartDate -> startDate = action.value
            is OnboardingAction.ToggleDay -> {
                trainDays = if (action.index in trainDays) trainDays - action.index else trainDays + action.index
            }
            is OnboardingAction.SetLongDay -> {
                val choice = weekChoices(trainDays, longDay, qualityDay)
                if (action.index == choice.quality) qualityDay = choice.long ?: qualityDay
                longDay = action.index
            }
            is OnboardingAction.SetQualityDay -> qualityDay = action.index
            OnboardingAction.Done -> {
                val candidate = buildCandidate()
                if (profileProblem(candidate) == null) repository.saveProfile(candidate)
            }
        }
        refresh()
    }

    private fun refresh() {
        _uiState.value = buildState()
    }

    private fun buildCandidate(): Profile {
        val choice = weekChoices(trainDays, longDay, qualityDay)
        return base.copy(
            onboarded = true, name = name.trim(), goal = goal.trim(), goalDate = goalDate.trim(),
            injury = injury.trim(), mode = mode,
            lthr = lthr.toIntOrNull() ?: 0, baseRhr = baseRhr.toIntOrNull() ?: 0,
            baseHrv = baseHrv.toIntOrNull() ?: 0, startDate = startDate.trim(),
            resBase = resBase.toIntOrNull() ?: 0,
            trainDays = trainDays.toList().sorted(), longDay = choice.long ?: -1, qualityDay = choice.quality ?: -1
        )
    }

    private fun buildState(): OnboardingUiState {
        val choice = weekChoices(trainDays, longDay, qualityDay)
        val candidate = buildCandidate()
        val checks = listOf(
            name.isNotBlank(),
            goal.isNotBlank(),
            goalDate.isNotBlank(),
            mode.isNotBlank(),
            injury.isNotBlank(),
            (lthr.toIntOrNull() ?: 0) > 0,
            (baseRhr.toIntOrNull() ?: 0) > 0,
            (baseHrv.toIntOrNull() ?: 0) > 0,
            (resBase.toIntOrNull() ?: 0) > 0,
            startDate.isNotBlank(),
            trainDays.isNotEmpty()
        )
        return OnboardingUiState(
            dark = runtime.dark,
            name = name, goal = goal, goalDate = goalDate, mode = mode, injury = injury,
            lthr = lthr, baseRhr = baseRhr, baseHrv = baseHrv, resBase = resBase, startDate = startDate,
            trainDays = trainDays, longDay = longDay, qualityDay = qualityDay, choice = choice,
            problem = profileProblem(candidate),
            completed = checks.count { it },
            total = checks.size,
            scheduleHint = when (trainDays.size) {
                0 -> "请选择可训练日"
                1 -> "每周一天时不安排质量课"
                else -> ""
            },
            goalPast = goalDate.trim().isNotEmpty() && goalDate.trim() < runtime.todayIso
        )
    }

    companion object {
        fun factory(repository: SecondaryStateRepository, initial: OnboardingRuntime) = viewModelFactory {
            initializer { OnboardingViewModel(repository, initial) }
        }
    }
}

@Composable
internal fun OnboardingRoute(repository: SecondaryStateRepository, runtime: OnboardingRuntime) {
    val factory = remember(repository) { OnboardingViewModel.factory(repository, runtime) }
    val model: OnboardingViewModel = viewModel(factory = factory)
    LaunchedEffect(runtime) { model.setRuntime(runtime) }
    val state by model.uiState.collectAsStateWithLifecycle()
    OnboardingScreen(state, onAction = { model.onAction(it) })
}
