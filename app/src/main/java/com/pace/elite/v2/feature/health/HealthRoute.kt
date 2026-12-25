package com.pace.elite.v2.feature.health

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pace.elite.v2.data.AppStateRepository

/** Health overview / metric vertical slice entry. */
@Composable
internal fun HealthRoute(
    repository: AppStateRepository,
    runtime: HealthRuntime,
    onMetric: (String) -> Unit,
    onOpenDaily: () -> Unit,
    viewModelKey: String = "",
    compactPane: Boolean = false
) {
    val factory = remember(repository) { HealthViewModel.factory(repository, runtime) }
    val model: HealthViewModel = viewModel(key = viewModelKey.takeIf { it.isNotBlank() }, factory = factory)
    LaunchedEffect(runtime) { model.setRuntime(runtime) }
    val state by model.uiState.collectAsStateWithLifecycle()

    HealthScreen(
        state = state,
        compactPane = compactPane,
        onAction = { action ->
            when (action) {
                is HealthAction.SelectMetric -> onMetric(action.key)
                HealthAction.OpenDaily -> onOpenDaily()
                else -> model.onAction(action)
            }
        }
    )
}
