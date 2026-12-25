package com.pace.elite.v2.feature.me

import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pace.elite.v4ActStart
import com.pace.elite.v4MergedHealth
import com.pace.elite.v2.data.AppStateRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

internal class MeViewModel(
    private val repository: AppStateRepository,
    initialRuntime: MeRuntime
) : ViewModel() {
    private var runtime: MeRuntime = initialRuntime

    private val _uiState = MutableStateFlow(buildState())
    val uiState: StateFlow<MeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            snapshotFlow { repository.state }.collect { refresh() }
        }
    }

    fun setRuntime(next: MeRuntime) {
        if (next == runtime) return
        runtime = next
        refresh()
    }

    private fun refresh() {
        _uiState.value = buildState()
    }

    private fun buildState(): MeUiState = buildMeUiState(repository, runtime)

    companion object {
        fun factory(
            repository: AppStateRepository,
            initialRuntime: MeRuntime
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { MeViewModel(repository, initialRuntime) }
        }
    }
}

/** 纯映射：Me 页的身份、汇总、数据与近期活动全部由旧 store 投影。 */
internal fun buildMeUiState(
    repository: AppStateRepository,
    runtime: MeRuntime
): MeUiState {
    val data = repository.state
    val profile = repository.profile()
    val garminState = data.optJSONObject("garmin") ?: JSONObject()
    val activities = garminState.optJSONArray("activities") ?: JSONArray()
    val acts = (0 until activities.length())
        .mapNotNull { activities.optJSONObject(it) }
        .sortedByDescending { v4ActStart(it) }
    val health = garminState.optJSONArray("health") ?: JSONArray()
    val records = v4MergedHealth(data, health)
    return MeUiState(
        dark = runtime.dark,
        profile = profile,
        acts = acts,
        connected = garminState.optBoolean("connected", false),
        garminState = garminState,
        records = records,
        syncing = runtime.syncing
    )
}
