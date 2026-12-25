package com.pace.elite.v2.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pace.elite.PaceN
import com.pace.elite.SettingsAboutSection
import com.pace.elite.SettingsConnectionSection
import com.pace.elite.SettingsDataSection
import com.pace.elite.SettingsPreferencesSection
import com.pace.elite.pullRebound

/** Settings v2：Screen → Section → Item/Atom；平台权限与文件选择由 Route 处理。 */
@Composable
internal fun SettingsScreen(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit
) {
    LazyColumn(
        Modifier.fillMaxSize().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        item(key = "connection") {
            SettingsConnectionSection(
                dark = state.dark,
                connected = state.connected,
                garminState = state.garminState,
                syncing = state.syncing,
                importing = state.importing,
                hasAi = state.hasAi,
                aiModel = state.aiModel,
                onSync = { onAction(SettingsAction.Sync) },
                onConnect = { onAction(SettingsAction.Connect) },
                onLogout = { onAction(SettingsAction.Logout) },
                onImport = { onAction(SettingsAction.PickImportFiles) },
                onOpenAi = { onAction(SettingsAction.OpenAi) }
            )
        }
        item(key = "preferences") {
            SettingsPreferencesSection(
                dark = state.dark,
                theme = state.theme,
                profile = state.profile,
                template = state.template,
                onTheme = { theme -> onAction(SettingsAction.SetTheme(theme)) },
                onOpenTemplate = { onAction(SettingsAction.OpenTemplate) },
                onOpenHrZones = { onAction(SettingsAction.OpenHrZones) },
                notifyEnabled = state.notifyEnabled,
                onNotify = { enabled -> onAction(SettingsAction.ToggleNotify(enabled)) },
                showHaptics = true,
                hapticsEnabled = state.hapticsEnabled,
                onHaptics = { enabled -> onAction(SettingsAction.ToggleHaptics(enabled)) }
            )
        }
        item(key = "data") {
            SettingsDataSection(state.dark) { onAction(SettingsAction.OpenData) }
        }
        item(key = "about") {
            SettingsAboutSection(state.dark) { message -> onAction(SettingsAction.ShowMessage(message)) }
        }
    }
}
