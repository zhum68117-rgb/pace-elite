package com.pace.elite.v2.feature.status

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
import com.pace.elite.V4TrainingSummary
import com.pace.elite.v2.data.AppStateRepository
import com.pace.elite.v4MergedHealth
import com.pace.elite.v4TrainingSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

internal data class TrainingStatusRuntime(val dark: Boolean, val syncing: Boolean = false)
internal data class TrainingStatusUiState(
    val dark: Boolean,
    val connected: Boolean,
    val syncing: Boolean,
    val summary: V4TrainingSummary,
    val activities: JSONArray,
    val garminState: JSONObject,
    val goal: String
)

internal class TrainingStatusViewModel(
    private val repository: AppStateRepository,
    initialRuntime: TrainingStatusRuntime
) : ViewModel() {
    private var runtime = initialRuntime
    private val _uiState = MutableStateFlow(buildState())
    val uiState: StateFlow<TrainingStatusUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch { snapshotFlow { repository.state }.collect { refresh() } }
    }

    fun setRuntime(next: TrainingStatusRuntime) {
        if (next == runtime) return
        runtime = next
        refresh()
    }

    private fun refresh() {
        _uiState.value = buildState()
    }

    private fun buildState(): TrainingStatusUiState =
        buildTrainingStatusUiState(repository, runtime)

    companion object {
        fun factory(repository: AppStateRepository, initial: TrainingStatusRuntime) = viewModelFactory {
            initializer { TrainingStatusViewModel(repository, initial) }
        }
    }
}

internal fun buildTrainingStatusUiState(
    repository: AppStateRepository,
    runtime: TrainingStatusRuntime
): TrainingStatusUiState {
    val data = repository.state
    val garminState = data.optJSONObject("garmin") ?: JSONObject()
    val activities = garminState.optJSONArray("activities") ?: JSONArray()
    val health = garminState.optJSONArray("health") ?: JSONArray()
    val records = v4MergedHealth(data, health)
    val vo2Fallback = records
        .mapNotNull { it.optDouble("vo2", Double.NaN).takeIf { v -> v.isFinite() && v > 0 } }
        .lastOrNull()
    val summary = v4TrainingSummary(garminState, activities, vo2Fallback)
    return TrainingStatusUiState(
        dark = runtime.dark,
        connected = garminState.optBoolean("connected", false),
        syncing = runtime.syncing,
        summary = summary,
        activities = activities,
        garminState = garminState,
        goal = repository.profile().goal
    )
}

@Composable
internal fun TrainingStatusRoute(
    repository: AppStateRepository,
    runtime: TrainingStatusRuntime,
    onSync: () -> Unit,
    onSyncPredictions: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val factory = remember(repository) { TrainingStatusViewModel.factory(repository, runtime) }
    val model: TrainingStatusViewModel = viewModel(factory = factory)
    LaunchedEffect(runtime) { model.setRuntime(runtime) }
    val state by model.uiState.collectAsStateWithLifecycle()
    TrainingStatusScreen(state, onSync = onSync, onSyncPredictions = onSyncPredictions, onOpenHistory = onOpenHistory)
}
