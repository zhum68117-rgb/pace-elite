package com.pace.elite.v2.feature.settings

import android.net.Uri
import com.pace.elite.Profile
import com.pace.elite.TemplatePlan
import org.json.JSONObject

internal data class SettingsRuntime(
    val dark: Boolean,
    val syncing: Boolean = false
)

internal data class SettingsUiState(
    val dark: Boolean,
    val connected: Boolean,
    val garminState: JSONObject,
    val syncing: Boolean,
    val importing: Boolean,
    val hasAi: Boolean,
    val aiModel: String,
    val theme: String,
    val profile: Profile,
    val template: TemplatePlan,
    val notifyEnabled: Boolean,
    val hapticsEnabled: Boolean
)

internal sealed interface SettingsAction {
    data class SetTheme(val theme: String) : SettingsAction
    data class ToggleNotify(val enabled: Boolean) : SettingsAction
    data class ToggleHaptics(val enabled: Boolean) : SettingsAction
    data object NotifyPermissionDenied : SettingsAction
    data object PickImportFiles : SettingsAction
    data class ImportActivities(val uris: List<Uri>) : SettingsAction
    data object Sync : SettingsAction
    data object Connect : SettingsAction
    data object Logout : SettingsAction
    data object OpenTemplate : SettingsAction
    data object OpenAi : SettingsAction
    data object OpenData : SettingsAction
    data object OpenHrZones : SettingsAction
    data class ShowMessage(val message: String) : SettingsAction
}
