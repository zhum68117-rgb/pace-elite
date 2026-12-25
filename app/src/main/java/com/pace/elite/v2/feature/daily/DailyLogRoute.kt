package com.pace.elite.v2.feature.daily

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
import com.pace.elite.PlanEngine
import com.pace.elite.v2.data.AppStateRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

internal data class DailyLogRuntime(val iso: String, val dark: Boolean)
internal data class DailyLogUiState(val dark: Boolean, val iso: String, val recordJson: String?)

internal sealed interface DailyLogAction {
    data class Save(val record: JSONObject) : DailyLogAction
    data object Clear : DailyLogAction
}

internal sealed interface DailyLogEvent {
    data class Saved(val iso: String) : DailyLogEvent
    data object Cleared : DailyLogEvent
}

internal class DailyLogViewModel(
    private val repository: AppStateRepository,
    initialRuntime: DailyLogRuntime
) : ViewModel() {
    private var runtime = initialRuntime
    private var recordJson: String? = (repository.daily(runtime.iso)
        ?: PlanEngine.recordForDate(repository.state, runtime.iso))?.toString()

    private val _uiState = MutableStateFlow(DailyLogUiState(runtime.dark, runtime.iso, recordJson))
    val uiState: StateFlow<DailyLogUiState> = _uiState.asStateFlow()
    private val _events = MutableSharedFlow<DailyLogEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<DailyLogEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch { snapshotFlow { repository.state }.collect { refresh() } }
    }

    fun setRuntime(next: DailyLogRuntime) {
        if (next == runtime) return
        val isoChanged = next.iso != runtime.iso
        runtime = next
        if (isoChanged) {
            recordJson = (repository.daily(next.iso) ?: PlanEngine.recordForDate(repository.state, next.iso))?.toString()
        }
        refresh()
    }

    fun onAction(action: DailyLogAction) {
        when (action) {
            is DailyLogAction.Save -> {
                repository.setDaily(runtime.iso, action.record)
                refresh()
                _events.tryEmit(DailyLogEvent.Saved(runtime.iso))
            }
            DailyLogAction.Clear -> {
                repository.clearDaily(runtime.iso)
                refresh()
                _events.tryEmit(DailyLogEvent.Cleared)
            }
        }
    }

    private fun refresh() {
        recordJson = (repository.daily(runtime.iso) ?: PlanEngine.recordForDate(repository.state, runtime.iso))?.toString()
        _uiState.value = DailyLogUiState(runtime.dark, runtime.iso, recordJson)
    }

    companion object {
        fun factory(repository: AppStateRepository, initial: DailyLogRuntime) = viewModelFactory {
            initializer { DailyLogViewModel(repository, initial) }
        }
    }
}

@Composable
internal fun DailyLogRoute(
    repository: AppStateRepository,
    runtime: DailyLogRuntime,
    onSaved: (String) -> Unit,
    onCleared: () -> Unit
) {
    val factory = remember(repository) { DailyLogViewModel.factory(repository, runtime) }
    val model: DailyLogViewModel = viewModel(factory = factory)
    LaunchedEffect(runtime) { model.setRuntime(runtime) }
    LaunchedEffect(model) {
        model.events.collect { event ->
            when (event) {
                is DailyLogEvent.Saved -> onSaved(event.iso)
                DailyLogEvent.Cleared -> onCleared()
            }
        }
    }
    val state by model.uiState.collectAsStateWithLifecycle()
    DailyLogScreen(state, onAction = { model.onAction(it) })
}
