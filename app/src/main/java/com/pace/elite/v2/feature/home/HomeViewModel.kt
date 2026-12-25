package com.pace.elite.v2.feature.home

import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pace.elite.CoachKnowledge
import com.pace.elite.EvalResult
import com.pace.elite.PlanEngine
import com.pace.elite.dayForDate
import com.pace.elite.dayTrainingTarget
import com.pace.elite.dateNotice
import com.pace.elite.hasPaceInjury
import com.pace.elite.indexForDate
import com.pace.elite.planDates
import com.pace.elite.v2.data.AppStateRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.roundToInt

internal class HomeViewModel(
    private val repository: AppStateRepository,
    initialRuntime: HomeRuntime
) : ViewModel() {
    private var runtime: HomeRuntime = initialRuntime
    private var recoveryOpen: Boolean = false
    private var recoveryDate: String = initialRuntime.todayIso

    private val _uiState = MutableStateFlow(buildState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            // 过渡期观察旧 store 的 Compose state；数据层独立后此处无需改 ViewModel 接口。
            snapshotFlow { repository.state }.collect { _uiState.value = buildState() }
        }
    }

    fun setRuntime(next: HomeRuntime) {
        if (next == runtime) return
        val dayChanged = next.todayIso != runtime.todayIso
        runtime = next
        if (dayChanged) {
            recoveryOpen = false
            recoveryDate = next.todayIso
        }
        _uiState.value = buildState()
    }

    fun onAction(action: HomeAction) {
        when (action) {
            HomeAction.ToggleRecovery -> {
                recoveryOpen = !recoveryOpen
                _uiState.value = buildState()
            }
            is HomeAction.SelectRecoveryDate -> {
                recoveryDate = action.iso
                _uiState.value = buildState()
            }
            is HomeAction.SaveRecovery -> {
                repository.setDaily(action.iso, action.record)
                recoveryOpen = false
                recoveryDate = runtime.todayIso
                _uiState.value = buildState()
            }
            is HomeAction.ClearRecovery -> {
                repository.clearDaily(action.iso)
                _uiState.value = buildState()
            }
            HomeAction.OpenHealth,
            HomeAction.OpenTraining,
            HomeAction.ConnectGarmin,
            HomeAction.PushWorkout -> Unit // 导航/同步由 Route 上抛给外壳，ViewModel 不持有导航职责。
        }
    }

    private fun buildState(): HomeUiState =
        buildHomeUiState(repository, runtime, recoveryOpen, recoveryDate)

    companion object {
        fun factory(
            repository: AppStateRepository,
            initialRuntime: HomeRuntime
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { HomeViewModel(repository, initialRuntime) }
        }
    }
}

/** 纯映射函数：把旧 store 的数据投影成不可变 UiState，便于单测与后续替换数据源。 */
internal fun buildHomeUiState(
    repository: AppStateRepository,
    runtime: HomeRuntime,
    recoveryOpen: Boolean,
    recoveryDate: String
): HomeUiState {
    val data = repository.state
    val profile = repository.profile()
    val template = repository.template()
    val todayIso = runtime.todayIso
    val weeks = PlanEngine.generateWeeks(profile, template, data)
    val todayWeek = weeks.indexForDate(todayIso)
    val today = weeks.dayForDate(todayIso) ?: profile.dateNotice(todayIso, data)

    val evToday = today.dynStatus?.let { EvalResult(it, today.dynScore, today.dynReasons, 0, 0, 0) }
    val status = evToday?.status ?: "none"
    val rec = PlanEngine.recordForDate(data, todayIso)
    val hasData = PlanEngine.hasPrimaryMetrics(rec)
    val score = evToday?.score?.takeIf { hasData }
    val headline = when (status) {
        "red" -> if (today.isRestDay) "今天好好休息" else "优先恢复"
        "amber" -> "调整今天的节奏"
        "green" -> if (today.isNotice) "恢复指标正常" else if (today.isRestDay) "今天是休息日" else "恢复正常"
        else -> "今天感觉如何？"
    }
    val description = when {
        evToday == null -> "同步佳明或记录 HRV、静息心率。"
        today.isNotice -> evToday.reasons.firstOrNull().orEmpty()
        status == "green" -> today.dynDetail.ifBlank { "已记录的恢复指标正常。" }
        else -> evToday.reasons.firstOrNull() ?: today.dynDetail
    }
    val extra = if (status == "red" || status == "amber") today.dynReasons.drop(1).joinToString("；") else ""
    val hrv = CoachKnowledge.num(rec, "hrv")
    val rhr = CoachKnowledge.num(rec, "rhr")
    val sleepText = when {
        rec == null -> "—"
        rec.optString("sleepQuality") == "low" -> "低"
        else -> "高"
    }
    val recovery = HomeRecoveryUiState(
        status = status,
        headline = headline,
        description = description,
        extra = extra,
        score = score,
        hrvText = hrv?.let { "${it.roundToInt()} ms" } ?: "—",
        hrvNote = if (profile.baseHrv > 0) "基准 ${profile.baseHrv}" else null,
        rhrText = rhr?.let { "${it.roundToInt()} bpm" } ?: "—",
        rhrNote = if (profile.baseRhr > 0) "基准 ${profile.baseRhr}" else null,
        sleepText = sleepText,
        injuryText = if (hasPaceInjury(profile)) "伤病 · " + profile.injury else null,
        open = recoveryOpen,
        editingIso = recoveryDate,
        editingRecordJson = repository.daily(recoveryDate)?.toString()
    )

    val done = !today.isNotice && repository.done(today.iso)
    val resting = today.isRestDay
    val workout = today.items.firstOrNull()
    val title = when {
        today.adjustedManual -> "${today.calendarTitle} · 暂缓"
        resting -> "休息日"
        workout?.type == "elliptical" -> "低冲击有氧"
        else -> today.role
    }
    val todayDescription = if (today.isNotice) today.dynDetail
    else if (resting) "今日不安排训练"
    else (if (today.adjustedManual) "当前执行 · " else "") + today.workoutDescription
    val targetText = if (today.items.any { it.type == "running" }) dayTrainingTarget(today, profile) else null
    val note = if (today.dynStatus in setOf("red", "amber") && workout?.note?.isNotBlank() == true) workout.note else null
    val connected = data.optJSONObject("garmin")?.optBoolean("connected", false) == true
    val buttonLabel = when {
        today.isNotice -> if (profile.planDates()?.goal?.toString().orEmpty() < today.iso) "设置目标" else "查看计划"
        done -> "已完成"
        resting -> "查看安排"
        else -> "进入训练"
    }
    val showSyncAction = !resting && !today.isNotice
    val syncLabel = when {
        runtime.pushing -> "正在推送…"
        connected && today.adjustedManual -> "同步调整后的课"
        connected -> "同步到手表"
        else -> "连接佳明"
    }
    val todaySummary = HomeTodayUiState(
        done = done,
        active = !done && !resting && !today.isNotice,
        connected = connected,
        pushing = runtime.pushing,
        title = title,
        description = todayDescription,
        targetText = targetText,
        note = note,
        buttonLabel = buttonLabel,
        showSyncAction = showSyncAction,
        syncLabel = syncLabel
    )

    val week = weeks.getOrNull(todayWeek)?.let { raw ->
        val doneDays = raw.days
            .filter { d -> !d.isNotice && repository.done(d.iso) }
            .map { d -> d.iso }
            .toSet()
        HomeWeekUiState(
            week = raw,
            doneDays = doneDays,
            totalDays = raw.days.count { d -> !d.isNotice }
        )
    }

    return HomeUiState(
        dark = runtime.dark,
        todayIso = todayIso,
        today = today,
        recovery = recovery,
        todaySummary = todaySummary,
        week = week
    )
}
