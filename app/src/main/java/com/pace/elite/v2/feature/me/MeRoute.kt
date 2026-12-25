package com.pace.elite.v2.feature.me

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pace.elite.v2.data.AppStateRepository
import org.json.JSONObject

/** Me vertical slice entry: Route → ViewModel → immutable UiState → Stateless Screen. */
@Composable
internal fun MeRoute(
    repository: AppStateRepository,
    runtime: MeRuntime,
    onSync: () -> Unit,
    onConnect: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenHealth: (String) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenActivity: (JSONObject) -> Unit
) {
    val factory = remember(repository) { MeViewModel.factory(repository, runtime) }
    val model: MeViewModel = viewModel(factory = factory)
    LaunchedEffect(runtime) { model.setRuntime(runtime) }
    val state by model.uiState.collectAsStateWithLifecycle()

    MeScreen(
        state = state,
        onAction = { action ->
            when (action) {
                MeAction.OpenProfile -> onOpenProfile()
                is MeAction.OpenHealth -> onOpenHealth(action.metric)
                MeAction.OpenHistory -> onOpenHistory()
                is MeAction.OpenActivity -> onOpenActivity(action.activity)
                MeAction.Sync -> onSync()
                MeAction.Connect -> onConnect()
            }
        }
    )
}
