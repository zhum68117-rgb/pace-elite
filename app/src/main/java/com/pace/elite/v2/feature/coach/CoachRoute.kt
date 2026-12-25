package com.pace.elite.v2.feature.coach

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pace.elite.v2.data.CoachStateRepository

/**
 * Coach vertical slice entry: Route → ViewModel → immutable UiState → Stateless Screen.
 * Navigation stays with the v2 shell; chat requests remain on the app-scoped runner.
 */
@Composable
internal fun CoachRoute(
    repository: CoachStateRepository,
    runtime: CoachRuntime,
    onOpenAi: () -> Unit,
    onOpenTrainingStatus: () -> Unit,
    onRecovery: () -> Unit,
    onOpenTraining: () -> Unit
) {
    val factory = remember(repository) { CoachViewModel.factory(repository, runtime) }
    val model: CoachViewModel = viewModel(factory = factory)
    LaunchedEffect(runtime) { model.setRuntime(runtime) }
    val state by model.uiState.collectAsStateWithLifecycle()

    CoachScreen(
        state = state,
        onAction = { action ->
            when (action) {
                CoachAction.OpenAiConfig -> onOpenAi()
                CoachAction.OpenTrainingStatus -> onOpenTrainingStatus()
                CoachAction.OpenRecovery -> onRecovery()
                CoachAction.OpenTraining -> onOpenTraining()
                else -> model.onAction(action)
            }
        }
    )
}
