package com.pace.elite.v2.feature.train

import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pace.elite.PlanEngine
import com.pace.elite.Profile
import com.pace.elite.PlanWeek
import com.pace.elite.closestDay
import com.pace.elite.dateNotice
import com.pace.elite.dayForDate
import com.pace.elite.goalDayTitle
import com.pace.elite.indexForDate
import com.pace.elite.v2.data.TrainStateRepository
import com.pace.elite.weekChoices
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

internal class TrainViewModel(
    private val repository: TrainStateRepository,
    initialRuntime: TrainRuntime
) : ViewModel() {
    private var runtime: TrainRuntime = initialRuntime
    private var reviewingIso: String? = null

    private val _uiState = MutableStateFlow(buildState())
    val uiState: StateFlow<TrainUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            snapshotFlow { repository.state }.collect { _uiState.value = buildState() }
        }
    }

    fun setRuntime(next: TrainRuntime) {
        if (next == runtime) return
        runtime = next
        _uiState.value = buildState()
    }

    fun onAction(action: TrainAction) {
        when (action) {
            is TrainAction.ToggleDone -> {
                repository.toggleDone(action.iso)
                refresh()
            }
            is TrainAction.LinkActivity -> {
                repository.setActivityLink(_uiState.value.body.day.iso, action.activityId)
                refresh()
            }
            TrainAction.ReviewActivity -> reviewLinkedActivity()
            TrainAction.RevertDay -> {
                repository.clearDayPlan(_uiState.value.body.day.iso)
                refresh()
                _messages.tryEmit("已还原为默认课表")
            }
            is TrainAction.SetLongDay -> {
                repository.setWeekEdit(
                    action.weekStart, action.day,
                    if (action.day == action.qualityDay) null else action.qualityDay,
                    action.scale
                )
                refresh()
            }
            is TrainAction.SetQualityDay -> {
                repository.setWeekEdit(action.weekStart, action.longDay, action.day, action.scale)
                refresh()
            }
            is TrainAction.SetWeekScale -> {
                repository.setWeekEdit(
                    action.weekStart,
                    action.longDay?.takeIf { it in 0..6 },
                    action.qualityDay?.takeIf { it in 0..6 },
                    action.scaleKey.toDouble()
                )
                refresh()
            }
            is TrainAction.ClearWeekEdit -> {
                repository.clearWeekEdit(action.weekStart)
                refresh()
            }
            is TrainAction.SelectIso,
            is TrainAction.OpenDaily,
            is TrainAction.OpenOverride,
            TrainAction.OpenProfile,
            is TrainAction.OpenActivity,
            TrainAction.PushWorkout -> Unit // 导航/推送由 Route 上抛给外壳。
        }
    }

    private fun reviewLinkedActivity() {
        val body = _uiState.value.body
        val linked = body.linked ?: return
        val activityId = linked.optString("id", "")
        if (activityId.isBlank() || !body.aiReady || reviewingIso == body.day.iso) return
        val iso = body.day.iso
        reviewingIso = iso
        refresh()
        viewModelScope.launch {
            val msg = try {
                repository.reviewLinkedActivity(iso, activityId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                "AI 评判失败：" + (e.message ?: "请稍后重试")
            }
            if (reviewingIso == iso) reviewingIso = null
            refresh()
            _messages.tryEmit(msg)
        }
    }

    private fun refresh() {
        _uiState.value = buildState()
    }

    private fun buildState(): TrainUiState =
        buildTrainUiState(repository, runtime, reviewingIso)

    companion object {
        fun factory(
            repository: TrainStateRepository,
            initialRuntime: TrainRuntime
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { TrainViewModel(repository, initialRuntime) }
        }
    }
}

/** 纯映射：从旧 store 投影出 Train 的不可变状态，不复制排课算法。 */
internal fun buildTrainUiState(
    repository: TrainStateRepository,
    runtime: TrainRuntime,
    reviewingIso: String?
): TrainUiState {
    val data = repository.state
    val profile = repository.profile()
    val template = repository.template()
    val todayIso = runtime.todayIso
    val weeks = PlanEngine.generateWeeks(profile, template, data)
    val todayDay = weeks.dayForDate(todayIso) ?: profile.dateNotice(todayIso, data)
    val selectedDay = weeks.dayForDate(runtime.selectedIso)
        ?: weeks.dayForDate(todayIso)
        ?: weeks.firstOrNull()?.days?.firstOrNull()
        ?: todayDay
    val weekIndex = weeks.indexForDate(selectedDay.iso)
    val week = weeks.getOrNull(weekIndex)

    val connected = data.optJSONObject("garmin")?.optBoolean("connected", false) == true
    val garminActivities = data.optJSONObject("garmin")?.optJSONArray("activities") ?: JSONArray()
    val allActivities = (0 until garminActivities.length()).mapNotNull { garminActivities.optJSONObject(it) }
    val linkedId = repository.activityLink(selectedDay.iso)
    val dayActivities = allActivities
        .filter { it.optString("date", it.optString("start", "").take(10)) == selectedDay.iso }
        .sortedByDescending { it.optString("start", it.optString("date", "")) }
    val linked = if (linkedId.isEmpty()) null else allActivities.firstOrNull { it.optString("id", "") == linkedId }
    val review = repository.dayReview(selectedDay.iso)?.takeIf {
        linkedId.isNotEmpty() && it.optString("activityId", "") == linkedId
    }

    val weekUi = week?.let { current ->
        val doneDays = current.days
            .filter { !it.isNotice && repository.done(it.iso) }
            .map { it.iso }
            .toSet()
        val upcoming = todayIso < profile.startDate
        val prevTarget = weeks.getOrNull(weekIndex - 1)?.closestDay(selectedDay.iso)?.iso
        val nextTarget = weeks.getOrNull(weekIndex + 1)?.closestDay(selectedDay.iso)?.iso
        TrainWeekUiState(
            week = current,
            weekIndex = weekIndex,
            weekCount = weeks.size,
            selectedIso = selectedDay.iso,
            todayIso = todayIso,
            doneDays = doneDays,
            goalLine = "${profile.goalDayTitle} ${profile.goalDate}",
            upcoming = upcoming,
            todayTargetIso = if (upcoming) profile.startDate else todayIso,
            prevTargetIso = prevTarget,
            nextTargetIso = nextTarget,
            adjust = buildWeekAdjust(repository, current, profile)
        )
    }

    val body = TrainBodyUiState(
        weekIndex = weekIndex,
        selectedIso = selectedDay.iso,
        day = selectedDay,
        profile = profile,
        dark = runtime.dark,
        todayIso = todayIso,
        boundary = week == null || selectedDay.isNotice,
        done = repository.done(selectedDay.iso),
        connected = connected,
        pushing = runtime.pushing,
        activities = dayActivities,
        linked = linked,
        review = review,
        reviewing = reviewingIso == selectedDay.iso,
        aiReady = repository.aiReady()
    )

    return TrainUiState(dark = runtime.dark, week = weekUi, body = body)
}

private fun buildWeekAdjust(
    repository: TrainStateRepository,
    week: PlanWeek,
    profile: Profile
): TrainWeekAdjustUiState? {
    val train = profile.trainDays.filter { it in 0..6 }.toSet()
    if (train.isEmpty()) return null
    val choices = weekChoices(train, profile.longDay, profile.qualityDay)
    val edit: JSONObject? = repository.weekEdit(week.start)
    val longDay = edit?.optInt("longDay", choices.long ?: -1)?.takeIf { it in train }
        ?: (choices.long ?: -1)
    val qualityDay = edit?.optInt("qualityDay", choices.quality ?: -1)
        ?.takeIf { it in train && it != longDay }
        ?: weekChoices(train, longDay, choices.quality ?: -1).quality
        ?: -1
    val scale = edit?.optDouble("scale", 1.0)?.takeIf { it.isFinite() } ?: 1.0
    val scaleKey = when {
        scale >= 0.95 -> "1.0"
        scale >= 0.8 -> "0.85"
        else -> "0.7"
    }
    return TrainWeekAdjustUiState(
        trainDays = train,
        longDay = longDay.takeIf { it in 0..6 },
        qualityDay = qualityDay.takeIf { it in 0..6 },
        scale = scale,
        scaleKey = scaleKey,
        hasEdit = edit != null
    )
}
