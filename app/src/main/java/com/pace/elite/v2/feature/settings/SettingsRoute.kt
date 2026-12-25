package com.pace.elite.v2.feature.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pace.elite.v2.data.SettingsStateRepository

/** Settings vertical slice entry; platform launchers live here, business writes in ViewModel. */
@Composable
internal fun SettingsRoute(
    repository: SettingsStateRepository,
    runtime: SettingsRuntime,
    onSync: () -> Unit,
    onConnect: () -> Unit,
    onLogout: () -> Unit,
    onOpenTemplate: () -> Unit,
    onOpenAi: () -> Unit,
    onOpenData: () -> Unit,
    onOpenHrZones: () -> Unit,
    onMessage: (String) -> Unit
) {
    val factory = remember(repository) { SettingsViewModel.factory(repository, runtime) }
    val model: SettingsViewModel = viewModel(factory = factory)
    LaunchedEffect(runtime) { model.setRuntime(runtime) }
    LaunchedEffect(model) { model.messages.collect { onMessage(it) } }
    val state by model.uiState.collectAsStateWithLifecycle()

    val notifyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) model.onAction(SettingsAction.ToggleNotify(true))
        else model.onAction(SettingsAction.NotifyPermissionDenied)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) model.onAction(SettingsAction.ImportActivities(uris))
    }

    SettingsScreen(
        state = state,
        onAction = { action ->
            when (action) {
                SettingsAction.PickImportFiles -> if (!state.importing) importLauncher.launch(arrayOf("*/*"))
                is SettingsAction.ToggleNotify -> {
                    if (action.enabled && !repository.canPostNotifications()) {
                        notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else model.onAction(action)
                }
                SettingsAction.Sync -> onSync()
                SettingsAction.Connect -> onConnect()
                SettingsAction.Logout -> onLogout()
                SettingsAction.OpenTemplate -> onOpenTemplate()
                SettingsAction.OpenAi -> onOpenAi()
                SettingsAction.OpenData -> onOpenData()
                SettingsAction.OpenHrZones -> onOpenHrZones()
                is SettingsAction.ShowMessage -> onMessage(action.message)
                else -> model.onAction(action)
            }
        }
    )
}
