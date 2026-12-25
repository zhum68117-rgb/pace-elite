package com.pace.elite.v2.feature.hrzones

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
import com.pace.elite.Profile
import com.pace.elite.v2.data.AppStateRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class HrZonesUiState(
    val dark: Boolean,
    val profile: Profile
)

internal class HrZonesViewModel(
    private val repository: AppStateRepository,
    initialDark: Boolean
) : ViewModel() {
    private var dark = initialDark
    private val _uiState = MutableStateFlow(HrZonesUiState(dark, repository.profile()))
    val uiState: StateFlow<HrZonesUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch { snapshotFlow { repository.state }.collect { refresh() } }
    }

    fun setDark(value: Boolean) {
        if (value == dark) return
        dark = value
        refresh()
    }

    private fun refresh() {
        _uiState.value = HrZonesUiState(dark, repository.profile())
    }

    companion object {
        fun factory(repository: AppStateRepository, initialDark: Boolean) = viewModelFactory {
            initializer { HrZonesViewModel(repository, initialDark) }
        }
    }
}

@Composable
internal fun HrZonesRoute(repository: AppStateRepository, dark: Boolean) {
    val factory = remember(repository) { HrZonesViewModel.factory(repository, dark) }
    val model: HrZonesViewModel = viewModel(factory = factory)
    LaunchedEffect(dark) { model.setDark(dark) }
    val state by model.uiState.collectAsStateWithLifecycle()
    HrZonesScreen(state)
}
