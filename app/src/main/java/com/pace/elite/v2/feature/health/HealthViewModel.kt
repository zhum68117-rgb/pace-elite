package com.pace.elite.v2.feature.health

import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pace.elite.HEALTH_DEFS
import com.pace.elite.v2.data.AppStateRepository
import com.pace.elite.v4HealthRange
import com.pace.elite.v4HealthSeries
import com.pace.elite.v4HealthSeriesValid
import com.pace.elite.v4HealthStatus
import com.pace.elite.v4MergedHealth
import com.pace.elite.v4RangeAverage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray

internal class HealthViewModel(
    private val repository: AppStateRepository,
    initialRuntime: HealthRuntime
) : ViewModel() {
    private var runtime: HealthRuntime = initialRuntime
    private var rangeDays: Int = 30

    private val _uiState = MutableStateFlow(buildState())
    val uiState: StateFlow<HealthUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            snapshotFlow { repository.state }.collect { refresh() }
        }
    }

    fun setRuntime(next: HealthRuntime) {
        if (next == runtime) return
        runtime = next
        refresh()
    }

    fun onAction(action: HealthAction) {
        when (action) {
            is HealthAction.SetRange -> {
                rangeDays = action.days
                refresh()
            }
            is HealthAction.SelectMetric,
            HealthAction.OpenDaily -> Unit // 导航由 Route 上抛给外壳。
        }
    }

    private fun refresh() {
        _uiState.value = buildState()
    }

    private fun buildState(): HealthUiState = buildHealthUiState(repository, runtime, rangeDays)

    companion object {
        fun factory(
            repository: AppStateRepository,
            initialRuntime: HealthRuntime
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { HealthViewModel(repository, initialRuntime) }
        }
    }
}

/** 纯映射：健康记录、周期与指标详情全部由旧 store / health 数据投影。 */
internal fun buildHealthUiState(
    repository: AppStateRepository,
    runtime: HealthRuntime,
    rangeDays: Int
): HealthUiState {
    val data = repository.state
    val health = data.optJSONObject("garmin")?.optJSONArray("health") ?: JSONArray()
    val records = v4MergedHealth(data, health)
    val detail = runtime.detailKey?.let { key ->
        val def = HEALTH_DEFS.firstOrNull { it.key == key } ?: HEALTH_DEFS.first()
        val valid = v4HealthSeriesValid(records, def.key, rangeDays)
        val range = v4HealthRange(records, def)
        val avg = v4RangeAverage(records, def.key, rangeDays)
        val status = v4HealthStatus(avg, range)
        val series = v4HealthSeries(records, def, rangeDays)
        HealthDetailUiState(
            def = def,
            valid = valid,
            range = range,
            avg = avg,
            status = status,
            values = series.first,
            labels = series.second,
            rangeDays = rangeDays
        )
    }
    return HealthUiState(
        dark = runtime.dark,
        detailKey = runtime.detailKey,
        rangeDays = rangeDays,
        records = records,
        detail = detail
    )
}
