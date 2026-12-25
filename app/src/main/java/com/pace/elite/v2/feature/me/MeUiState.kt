package com.pace.elite.v2.feature.me

import com.pace.elite.Profile
import org.json.JSONObject

internal data class MeRuntime(
    val dark: Boolean,
    val syncing: Boolean = false
)

internal data class MeUiState(
    val dark: Boolean,
    val profile: Profile,
    val acts: List<JSONObject>,
    val connected: Boolean,
    val garminState: JSONObject,
    val records: List<JSONObject>,
    val syncing: Boolean
)

internal sealed interface MeAction {
    data object OpenProfile : MeAction
    data class OpenHealth(val metric: String) : MeAction
    data object OpenHistory : MeAction
    data class OpenActivity(val activity: JSONObject) : MeAction
    data object Sync : MeAction
    data object Connect : MeAction
}
