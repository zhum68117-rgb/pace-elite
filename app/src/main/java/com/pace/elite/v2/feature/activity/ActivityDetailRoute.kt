package com.pace.elite.v2.feature.activity

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pace.elite.v2.data.ActivityStateRepository

/** Activity detail entry: ViewModel wraps the legacy loader/cache without changing it. */
@Composable
internal fun ActivityDetailRoute(
    repository: ActivityStateRepository,
    runtime: ActivityDetailRuntime
) {
    val factory = remember(repository) { ActivityDetailViewModel.factory(repository, runtime) }
    val model: ActivityDetailViewModel = viewModel(factory = factory)
    LaunchedEffect(runtime) { model.setRuntime(runtime) }
    val state by model.uiState.collectAsStateWithLifecycle()

    ActivityDetailScreen(
        state = state,
        onAction = { action -> model.onAction(action) }
    )
}
