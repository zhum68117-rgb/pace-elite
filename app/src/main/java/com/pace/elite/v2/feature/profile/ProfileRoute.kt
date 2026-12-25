package com.pace.elite.v2.feature.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pace.elite.GarminProfileDraft
import com.pace.elite.Profile
import com.pace.elite.ProfileChange
import com.pace.elite.WeekChoices
import com.pace.elite.garminProfileDraft
import com.pace.elite.planDates
import com.pace.elite.profileProblem
import com.pace.elite.v2.data.SecondaryStateRepository
import com.pace.elite.weekChoices
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.LocalDate

internal data class ProfileRuntime(val todayIso: String, val syncing: Boolean = false, val dark: Boolean = false)
internal data class ProfileUiState(
    val dark: Boolean,
    val connected: Boolean,
    val lastSync: String,
    val issue: String,
    val syncing: Boolean,
    val canFill: Boolean,
    val changes: List<ProfileChange>,
    val excluded: Set<String>,
    val filled: Boolean,
    val missing: List<String>,
    val name: String,
    val goal: String,
    val goalDate: String,
    val mode: String,
    val injury: String,
    val lthr: String,
    val baseRhr: String,
    val baseHrv: String,
    val startDate: String,
    val resBase: String,
    val trainDays: Set<Int>,
    val longDay: Int,
    val qualityDay: Int,
    val choice: WeekChoices,
    val problem: String?,
    val hint: String?,
    val scheduleHint: String
)

internal sealed interface ProfileAction {
    data class Name(val value: String) : ProfileAction
    data class Goal(val value: String) : ProfileAction
    data class GoalDate(val value: String) : ProfileAction
    data class Mode(val value: String) : ProfileAction
    data class Injury(val value: String) : ProfileAction
    data class Lthr(val value: String) : ProfileAction
    data class BaseRhr(val value: String) : ProfileAction
    data class BaseHrv(val value: String) : ProfileAction
    data class StartDate(val value: String) : ProfileAction
    data class ResBase(val value: String) : ProfileAction
    data class ToggleDay(val index: Int) : ProfileAction
    data class SetLongDay(val index: Int) : ProfileAction
    data class SetQualityDay(val index: Int) : ProfileAction
    data class ToggleExcluded(val change: ProfileChange, val include: Boolean) : ProfileAction
    data object FillFromGarmin : ProfileAction
    data class Sync(val connected: Boolean) : ProfileAction
    data object Save : ProfileAction
}

internal class ProfileViewModel(
    private val repository: SecondaryStateRepository,
    initialRuntime: ProfileRuntime
) : ViewModel() {
    private var runtime = initialRuntime
    private var name = ""
    private var goal = ""
    private var goalDate = ""
    private var mode = ""
    private var injury = ""
    private var lthr = ""
    private var baseRhr = ""
    private var baseHrv = ""
    private var startDate = ""
    private var resBase = ""
    private var trainDays: Set<Int> = emptySet()
    private var longDay: Int = -1
    private var qualityDay: Int = -1
    private var draft: GarminProfileDraft
    private var excluded: Set<String> = emptySet()
    private var filled: Boolean = false

    private val _uiState: MutableStateFlow<ProfileUiState>
    val uiState: StateFlow<ProfileUiState>
    private val _saved = MutableSharedFlow<Profile>(extraBufferCapacity = 2)
    val savedEvents: SharedFlow<Profile> = _saved.asSharedFlow()

    init {
        val p = repository.profile()
        name = p.name; goal = p.goal; goalDate = p.goalDate; mode = p.mode; injury = p.injury
        lthr = p.lthr.toString(); baseRhr = p.baseRhr.toString(); baseHrv = p.baseHrv.toString()
        startDate = p.startDate; resBase = p.resBase.toString()
        trainDays = p.trainDays.toSet(); longDay = p.longDay; qualityDay = p.qualityDay
        draft = currentDraft()
        _uiState = MutableStateFlow(buildState())
        uiState = _uiState.asStateFlow()
        viewModelScope.launch {
            snapshotFlow { repository.state }.collect {
                val next = currentDraft()
                if (next != draft) {
                    draft = next
                    excluded = emptySet()
                    filled = false
                }
                refresh()
            }
        }
    }

    fun setRuntime(next: ProfileRuntime) {
        if (next == runtime) return
        val dateChanged = next.todayIso != runtime.todayIso
        runtime = next
        if (dateChanged) {
            draft = currentDraft()
            excluded = emptySet()
            filled = false
        }
        refresh()
    }

    fun onAction(action: ProfileAction) {
        when (action) {
            is ProfileAction.Name -> name = action.value
            is ProfileAction.Goal -> goal = action.value
            is ProfileAction.GoalDate -> goalDate = action.value
            is ProfileAction.Mode -> mode = action.value
            is ProfileAction.Injury -> injury = action.value
            is ProfileAction.Lthr -> lthr = action.value
            is ProfileAction.BaseRhr -> baseRhr = action.value
            is ProfileAction.BaseHrv -> baseHrv = action.value
            is ProfileAction.StartDate -> startDate = action.value
            is ProfileAction.ResBase -> resBase = action.value
            is ProfileAction.ToggleDay -> {
                trainDays = if (action.index in trainDays) trainDays - action.index else trainDays + action.index
            }
            is ProfileAction.SetLongDay -> {
                val choice = weekChoices(trainDays, longDay, qualityDay)
                if (action.index == choice.quality) qualityDay = choice.long ?: qualityDay
                longDay = action.index
            }
            is ProfileAction.SetQualityDay -> qualityDay = action.index
            is ProfileAction.ToggleExcluded -> {
                excluded = if (action.include) excluded - action.change.key else excluded + action.change.key
                filled = false
            }
            ProfileAction.FillFromGarmin -> {
                currentChanges().filter { it.key !in excluded && it.current != it.next }.forEach { change ->
                    when (change.key) {
                        "name" -> name = change.next
                        "lthr" -> lthr = change.next
                        "rhr" -> baseRhr = change.next
                        "hrv" -> baseHrv = change.next
                    }
                }
                filled = true
            }
            is ProfileAction.Sync, ProfileAction.Save -> when (action) {
                is ProfileAction.Sync -> Unit
                ProfileAction.Save -> save()
            }
        }
        refresh()
    }

    private fun save() {
        val candidate = buildCandidate()
        if (profileProblem(candidate) != null) return
        repository.saveProfile(candidate)
        filled = false
        refresh()
        _saved.tryEmit(candidate)
    }

    private fun refresh() {
        _uiState.value = buildState()
    }

    private fun currentDraft(): GarminProfileDraft {
        val garmin = repository.state.optJSONObject("garmin") ?: JSONObject()
        return garminProfileDraft(garmin, LocalDate.parse(runtime.todayIso))
    }

    private fun currentChanges(): List<ProfileChange> = listOfNotNull(
        draft.name?.let { ProfileChange("name", "姓名", name, it, "") },
        draft.lthr?.let { ProfileChange("lthr", "阈值心率", lthr, it.toString(), "跑步 · bpm") },
        draft.rhr?.let { ProfileChange("rhr", "静息心率", baseRhr, it.toString(), "${draft.rhrDays} 天 · bpm") },
        draft.hrv?.let { ProfileChange("hrv", "HRV", baseHrv, it.toString(), "${draft.hrvDays} 天 · ms") }
    )

    private fun buildCandidate(): Profile {
        val choice = weekChoices(trainDays, longDay, qualityDay)
        return repository.profile().copy(
            onboarded = true, name = name.trim(), goal = goal.trim(), goalDate = goalDate.trim(),
            injury = injury.trim(), mode = mode,
            lthr = lthr.toIntOrNull() ?: 0, baseRhr = baseRhr.toIntOrNull() ?: 0,
            baseHrv = baseHrv.toIntOrNull() ?: 0, startDate = startDate.trim(),
            resBase = resBase.toIntOrNull() ?: 0,
            trainDays = trainDays.toList().sorted(), longDay = choice.long ?: -1, qualityDay = choice.quality ?: -1
        )
    }

    private fun buildState(): ProfileUiState {
        val garmin = repository.state.optJSONObject("garmin") ?: JSONObject()
        val connected = garmin.optBoolean("connected")
        val canFill = listOfNotNull(draft.rhr, draft.hrv, draft.name, draft.lthr).isNotEmpty()
        val changes = currentChanges()
        val missing = listOfNotNull(
            if (draft.rhr == null) "静息心率 ${draft.rhrDays}/7 天" else null,
            if (draft.hrv == null) "HRV ${draft.hrvDays}/7 天" else null
        )
        val choice = weekChoices(trainDays, longDay, qualityDay)
        val candidate = buildCandidate()
        val problem = profileProblem(candidate)
        val hint = when {
            problem != null -> problem
            goalDate.trim() < runtime.todayIso -> "目标日期已过，保存后本期计划将结束。"
            startDate.trim() == goalDate.trim() -> "开始日与目标日相同，仅显示目标日。"
            else -> null
        }
        val scheduleHint = when (trainDays.size) {
            0 -> "未选择训练日，默认安排全休。"
            1 -> "每周只选一天时，不单独安排质量课。"
            else -> "灰色为不可选日期。长课日与质量课日分开安排。"
        }
        return ProfileUiState(
            dark = runtime.dark,
            connected = connected,
            lastSync = garmin.optString("lastSync").take(16),
            issue = garmin.optString("error"),
            syncing = runtime.syncing,
            canFill = canFill,
            changes = changes,
            excluded = excluded,
            filled = filled,
            missing = missing,
            name = name, goal = goal, goalDate = goalDate, mode = mode, injury = injury,
            lthr = lthr, baseRhr = baseRhr, baseHrv = baseHrv, startDate = startDate, resBase = resBase,
            trainDays = trainDays, longDay = longDay, qualityDay = qualityDay, choice = choice,
            problem = problem, hint = hint, scheduleHint = scheduleHint
        )
    }

    companion object {
        fun factory(repository: SecondaryStateRepository, initial: ProfileRuntime) = viewModelFactory {
            initializer { ProfileViewModel(repository, initial) }
        }
    }
}

@Composable
internal fun ProfileRoute(
    repository: SecondaryStateRepository,
    runtime: ProfileRuntime,
    onSync: (Boolean) -> Unit,
    onSaved: (Profile) -> Unit
) {
    val factory = remember(repository) { ProfileViewModel.factory(repository, runtime) }
    val model: ProfileViewModel = viewModel(factory = factory)
    LaunchedEffect(runtime) { model.setRuntime(runtime) }
    LaunchedEffect(model) { model.savedEvents.collect { onSaved(it) } }
    val state by model.uiState.collectAsStateWithLifecycle()
    ProfileScreen(
        state = state,
        onAction = { action ->
            when (action) {
                is ProfileAction.Sync -> onSync(action.connected)
                else -> model.onAction(action)
            }
        }
    )
}
