package com.pace.elite.v2.feature.history

import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pace.elite.v2.data.AppStateRepository
import com.pace.elite.v4ActLocalDate
import com.pace.elite.v4ActStart
import com.pace.elite.v4ActivityCat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.time.LocalDate

internal class HistoryViewModel(
    private val repository: AppStateRepository,
    initialRuntime: HistoryRuntime
) : ViewModel() {
    private var runtime: HistoryRuntime = initialRuntime
    private var filter: String = "all"
    private var group: String = "month"

    private val _uiState = MutableStateFlow(buildState())
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            snapshotFlow { repository.state }.collect { refresh() }
        }
    }

    fun setRuntime(next: HistoryRuntime) {
        if (next == runtime) return
        runtime = next
        refresh()
    }

    fun onAction(action: HistoryAction) {
        when (action) {
            is HistoryAction.SetFilter -> {
                filter = action.filter
                refresh()
            }
            is HistoryAction.SetGroup -> {
                group = action.group
                refresh()
            }
            is HistoryAction.OpenActivity -> Unit // 导航由 Route 上抛给外壳。
        }
    }

    private fun refresh() {
        _uiState.value = buildState()
    }

    private fun buildState(): HistoryUiState =
        buildHistoryUiState(repository, runtime, filter, group)

    companion object {
        fun factory(
            repository: AppStateRepository,
            initialRuntime: HistoryRuntime
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { HistoryViewModel(repository, initialRuntime) }
        }
    }
}

/** 纯映射：沿用旧 V4HistoryScreen 的过滤与月/周/年分组规则。 */
internal fun buildHistoryUiState(
    repository: AppStateRepository,
    runtime: HistoryRuntime,
    filter: String,
    group: String
): HistoryUiState {
    val data = repository.state
    val activities = data.optJSONObject("garmin")?.optJSONArray("activities") ?: JSONArray()
    val acts = (0 until activities.length())
        .mapNotNull { activities.optJSONObject(it) }
        .sortedByDescending { v4ActStart(it) }
    val filtered = acts.filter { filter == "all" || v4ActivityCat(it) == filter }
    val groups: List<Pair<String, List<org.json.JSONObject>>> = when (group) {
        "year" -> filtered.groupBy { (v4ActLocalDate(it)?.year ?: 0).toString() }
            .entries.sortedByDescending { it.key }
            .map { (k, v) -> (if (k == "0") "未知年份" else "${k}年") to v }
        "week" -> filtered.groupBy { act ->
            val d = v4ActLocalDate(act)
            if (d == null) "0000-00-00" else d.minusDays((d.dayOfWeek.value - 1).toLong()).toString()
        }.entries.sortedByDescending { it.key }.map { (k, v) ->
            val label = try {
                val s = LocalDate.parse(k)
                val e = s.plusDays(6)
                "${s.year}年${s.monthValue}月${s.dayOfMonth}日 – ${e.monthValue}月${e.dayOfMonth}日"
            } catch (_: Exception) { "未知日期" }
            label to v
        }
        else -> filtered.groupBy { act ->
            val d = v4ActLocalDate(act)
            if (d == null) "0000-00" else "${d.year}-${d.monthValue.toString().padStart(2, '0')}"
        }.entries.sortedByDescending { it.key }.map { (k, v) ->
            val label = try {
                val d = LocalDate.parse("$k-01")
                "${d.year}年${d.monthValue}月"
            } catch (_: Exception) { "未知日期" }
            label to v
        }
    }

    return HistoryUiState(
        dark = runtime.dark,
        filter = filter,
        group = group,
        totalCount = acts.size,
        filteredCount = filtered.size,
        groups = groups.map { (label, list) -> HistoryGroupUiState(label, list) }
    )
}
