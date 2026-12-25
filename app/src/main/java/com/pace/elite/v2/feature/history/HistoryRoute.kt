package com.pace.elite.v2.feature.history

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pace.elite.v2.data.AppStateRepository
import org.json.JSONObject

/** History vertical slice entry: Route → ViewModel → immutable UiState → Stateless Screen. */
@Composable
internal fun HistoryRoute(
    repository: AppStateRepository,
    runtime: HistoryRuntime,
    onOpenActivity: (JSONObject) -> Unit
) {
    val factory = remember(repository) { HistoryViewModel.factory(repository, runtime) }
    val model: HistoryViewModel = viewModel(factory = factory)
    LaunchedEffect(runtime) { model.setRuntime(runtime) }
    val state by model.uiState.collectAsStateWithLifecycle()

    HistoryScreen(
        state = state,
        onAction = { action ->
            when (action) {
                is HistoryAction.OpenActivity -> onOpenActivity(action.activity)
                else -> model.onAction(action)
            }
        }
    )
}
