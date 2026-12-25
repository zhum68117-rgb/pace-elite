package com.pace.elite.v2.feature.settings

import android.net.Uri
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pace.elite.v2.data.SettingsImportOutcome
import com.pace.elite.v2.data.SettingsStateRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

internal class SettingsViewModel(
    private val repository: SettingsStateRepository,
    initialRuntime: SettingsRuntime
) : ViewModel() {
    private var runtime: SettingsRuntime = initialRuntime
    private var importing: Boolean = false
    private var notifyEnabled: Boolean = repository.notifyEnabled()
    private var hapticsEnabled: Boolean = repository.hapticsEnabled()

    private val _uiState = MutableStateFlow(buildState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            snapshotFlow { repository.state }.collect { refresh() }
        }
    }

    fun setRuntime(next: SettingsRuntime) {
        if (next == runtime) return
        runtime = next
        refresh()
    }

    fun onAction(action: SettingsAction) {
        when (action) {
            is SettingsAction.SetTheme -> {
                repository.setTheme(action.theme)
                refresh()
            }
            is SettingsAction.ToggleNotify -> applyNotify(action.enabled)
            is SettingsAction.ToggleHaptics -> {
                hapticsEnabled = action.enabled
                repository.setHaptics(action.enabled)
                refresh()
            }
            SettingsAction.NotifyPermissionDenied -> {
                notifyEnabled = false
                refresh()
                _messages.tryEmit("未授予通知权限，已保持关闭")
            }
            is SettingsAction.ImportActivities -> importActivities(action.uris)
            is SettingsAction.ShowMessage -> _messages.tryEmit(action.message)
            SettingsAction.PickImportFiles,
            SettingsAction.Sync,
            SettingsAction.Connect,
            SettingsAction.Logout,
            SettingsAction.OpenTemplate,
            SettingsAction.OpenAi,
            SettingsAction.OpenData,
            SettingsAction.OpenHrZones -> Unit // 平台选择器/导航由 Route 上抛给外壳。
        }
    }

    private fun applyNotify(enabled: Boolean) {
        notifyEnabled = enabled
        repository.applyNotify(enabled)
        refresh()
    }

    private fun importActivities(uris: List<Uri>) {
        if (uris.isEmpty() || importing) return
        importing = true
        refresh()
        viewModelScope.launch {
            val outcome = repository.importActivities(uris)
            importing = false
            refresh()
            _messages.tryEmit(settingsImportMessage(outcome))
        }
    }

    private fun refresh() {
        _uiState.value = buildState()
    }

    private fun buildState(): SettingsUiState =
        buildSettingsUiState(repository, runtime, importing, notifyEnabled, hapticsEnabled)

    companion object {
        fun factory(
            repository: SettingsStateRepository,
            initialRuntime: SettingsRuntime
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { SettingsViewModel(repository, initialRuntime) }
        }
    }
}

/** 纯映射：设置页连接、偏好、通知与导入状态由旧 store 投影。 */
internal fun buildSettingsUiState(
    repository: SettingsStateRepository,
    runtime: SettingsRuntime,
    importing: Boolean,
    notifyEnabled: Boolean,
    hapticsEnabled: Boolean = repository.hapticsEnabled()
): SettingsUiState {
    val data = repository.state
    val garminState = data.optJSONObject("garmin") ?: JSONObject()
    val ai = data.optJSONObject("ai") ?: JSONObject()
    return SettingsUiState(
        dark = runtime.dark,
        connected = garminState.optBoolean("connected", false),
        garminState = garminState,
        syncing = runtime.syncing,
        importing = importing,
        hasAi = repository.aiReady(),
        aiModel = ai.optString("model", "deepseek-chat"),
        theme = repository.theme(),
        profile = repository.profile(),
        template = repository.template(),
        notifyEnabled = notifyEnabled,
        hapticsEnabled = hapticsEnabled
    )
}

/** 与旧 V4SettingsScreen 的导入完成提示一字不差。 */
internal fun settingsImportMessage(outcome: SettingsImportOutcome): String = when {
    outcome.saved > 0 && outcome.skipped > 0 -> "已导入 ${outcome.saved} 条活动，跳过 ${outcome.skipped} 个文件"
    outcome.saved > 0 -> "已导入 ${outcome.saved} 条活动"
    outcome.problem.isNotBlank() -> outcome.problem
    else -> "没有可导入的活动文件"
}
