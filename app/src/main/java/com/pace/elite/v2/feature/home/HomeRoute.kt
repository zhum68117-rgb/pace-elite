package com.pace.elite.v2.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pace.elite.v2.data.AppStateRepository

/**
 * Home vertical slice entry: Route → ViewModel → immutable UiState → Stateless Screen.
 * Navigation and transient shell states stay with the v2 shell until later slices move them.
 */
@Composable
internal fun HomeRoute(
    repository: AppStateRepository,
    runtime: HomeRuntime,
    onOpenHealth: (String) -> Unit,
    onOpenTraining: () -> Unit,
    onConnect: () -> Unit,
    onPushWorkout: () -> Unit,
    onRecoverySaved: (String) -> Unit,
    onRecoveryCleared: () -> Unit
) {
    val factory = remember(repository) { HomeViewModel.factory(repository, runtime) }
    val model: HomeViewModel = viewModel(factory = factory)
    LaunchedEffect(runtime) { model.setRuntime(runtime) }
    val state by model.uiState.collectAsStateWithLifecycle()

    HomeScreen(
        state = state,
        onAction = { action ->
            when (action) {
                HomeAction.OpenHealth -> onOpenHealth("")
                HomeAction.OpenTraining -> onOpenTraining()
                HomeAction.ConnectGarmin -> onConnect()
                HomeAction.PushWorkout -> onPushWorkout()
                HomeAction.ToggleRecovery,
                is HomeAction.SelectRecoveryDate -> model.onAction(action)
                is HomeAction.SaveRecovery -> {
                    model.onAction(action)
                    onRecoverySaved(action.iso)
                }
                is HomeAction.ClearRecovery -> {
                    model.onAction(action)
                    onRecoveryCleared()
                }
            }
        }
    )
}
