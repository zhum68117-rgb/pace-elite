package com.pace.elite.v2.feature.train

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pace.elite.PlanDay
import com.pace.elite.v2.data.TrainStateRepository
import org.json.JSONObject

/**
 * Train vertical slice entry: Route → ViewModel → immutable UiState → Stateless Screen.
 * Selection stays in the v2 shell for now so Home's「查看训练」and edit flows share the same day.
 */
@Composable
internal fun TrainRoute(
    repository: TrainStateRepository,
    runtime: TrainRuntime,
    onSelectIso: (String) -> Unit,
    onOpenDaily: (String) -> Unit,
    onOpenOverride: (String) -> Unit,
    onOpenActivity: (JSONObject) -> Unit,
    onPushWorkout: (PlanDay) -> Unit,
    onOpenProfile: () -> Unit,
    onMessage: (String) -> Unit
) {
    val factory = remember(repository) { TrainViewModel.factory(repository, runtime) }
    val model: TrainViewModel = viewModel(factory = factory)
    LaunchedEffect(runtime) { model.setRuntime(runtime) }
    LaunchedEffect(model) { model.messages.collect { onMessage(it) } }
    val state by model.uiState.collectAsStateWithLifecycle()

    TrainScreen(
        state = state,
        onAction = { action ->
            when (action) {
                is TrainAction.SelectIso -> onSelectIso(action.iso)
                is TrainAction.OpenDaily -> onOpenDaily(action.iso)
                is TrainAction.OpenOverride -> onOpenOverride(action.iso)
                TrainAction.OpenProfile -> onOpenProfile()
                is TrainAction.OpenActivity -> onOpenActivity(action.activity)
                TrainAction.PushWorkout -> onPushWorkout(state.body.day)
                else -> model.onAction(action)
            }
        }
    )
}
