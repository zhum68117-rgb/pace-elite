package com.pace.elite.v2.feature.backup

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pace.elite.v2.data.SecondaryStateRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class DataBackupUiState(
    val dark: Boolean,
    val text: String,
    val confirmReset: Boolean,
    val snapshotDay: String?
)

internal sealed interface DataBackupAction {
    data class TextChanged(val value: String) : DataBackupAction
    data class ImportRaw(val raw: String) : DataBackupAction
    data object ImportJson : DataBackupAction
    data object Reset : DataBackupAction
    data object RestoreSnapshot : DataBackupAction
    data object Copy : DataBackupAction
    data object ExportFile : DataBackupAction
    data object ImportFile : DataBackupAction
}

internal sealed interface DataBackupEvent {
    data class Message(val text: String) : DataBackupEvent
    data object ClearSession : DataBackupEvent
}

internal class DataBackupViewModel(
    private val repository: SecondaryStateRepository,
    initialDark: Boolean
) : ViewModel() {
    private var state = DataBackupUiState(
        dark = initialDark,
        text = repository.exportState(),
        confirmReset = false,
        snapshotDay = repository.latestSnapshotDay()
    )
    private val _uiState = MutableStateFlow(state)
    val uiState: StateFlow<DataBackupUiState> = _uiState.asStateFlow()
    private val _events = MutableSharedFlow<DataBackupEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<DataBackupEvent> = _events.asSharedFlow()

    fun setDark(value: Boolean) {
        if (value == state.dark) return
        state = state.copy(dark = value)
        _uiState.value = state
    }

    fun onAction(action: DataBackupAction) {
        when (action) {
            is DataBackupAction.TextChanged -> {
                state = state.copy(text = action.value)
                _uiState.value = state
            }
            is DataBackupAction.ImportRaw -> importRaw(action.raw)
            DataBackupAction.ImportJson -> importRaw(state.text)
            DataBackupAction.Reset -> {
                if (state.confirmReset) {
                    repository.resetAll()
                    state = state.copy(
                        text = repository.exportState(),
                        snapshotDay = repository.latestSnapshotDay(),
                        confirmReset = false
                    )
                    _uiState.value = state
                    _events.tryEmit(DataBackupEvent.ClearSession)
                    _events.tryEmit(DataBackupEvent.Message("已重置本机数据"))
                } else {
                    state = state.copy(confirmReset = true)
                    _uiState.value = state
                }
            }
            DataBackupAction.RestoreSnapshot -> {
                if (repository.restoreLatestSnapshot()) {
                    state = state.copy(
                        text = repository.exportState(),
                        snapshotDay = repository.latestSnapshotDay(),
                        confirmReset = false
                    )
                    _uiState.value = state
                    _events.tryEmit(DataBackupEvent.ClearSession)
                    _events.tryEmit(DataBackupEvent.Message("已从快照恢复，请重新连接佳明"))
                } else {
                    _events.tryEmit(DataBackupEvent.Message("没有可用快照"))
                }
            }
            DataBackupAction.Copy,
            DataBackupAction.ExportFile,
            DataBackupAction.ImportFile -> Unit // 平台能力由 Route 处理。
        }
    }

    private fun importRaw(raw: String) {
        if (repository.importState(raw)) {
            state = state.copy(
                text = repository.exportState(),
                snapshotDay = repository.latestSnapshotDay(),
                confirmReset = false
            )
            _uiState.value = state
            _events.tryEmit(DataBackupEvent.ClearSession)
            _events.tryEmit(DataBackupEvent.Message("已导入，请重新连接佳明"))
        } else {
            _events.tryEmit(DataBackupEvent.Message("JSON 格式不正确"))
        }
    }

    companion object {
        fun factory(repository: SecondaryStateRepository, initialDark: Boolean) = viewModelFactory {
            initializer { DataBackupViewModel(repository, initialDark) }
        }
    }
}

@Composable
internal fun DataBackupRoute(
    repository: SecondaryStateRepository,
    dark: Boolean,
    onClearSession: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val haptics = com.pace.elite.LocalPaceHaptics.current
    val factory = remember(repository) { DataBackupViewModel.factory(repository, dark) }
    val model: DataBackupViewModel = viewModel(factory = factory)
    LaunchedEffect(dark) { model.setDark(dark) }
    LaunchedEffect(model) {
        model.events.collect { event ->
            when (event) {
                is DataBackupEvent.Message -> {
                    if (event.text.contains("失败") || event.text.contains("不正确") || event.text.contains("没有可用")) haptics.reject()
                    else haptics.confirm()
                    onMessage(event.text)
                }
                DataBackupEvent.ClearSession -> onClearSession()
            }
        }
    }
    val state by model.uiState.collectAsStateWithLifecycle()

    val exportFile = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            context.contentResolver.openOutputStream(uri)?.use { it.write(repository.exportState().toByteArray()) }
            onMessage("已导出备份文件")
        } catch (_: Exception) {
            onMessage("导出失败")
        }
    }
    val importFile = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
            model.onAction(DataBackupAction.ImportRaw(raw))
        } catch (_: Exception) {
            onMessage("读取文件失败")
        }
    }

    DataBackupScreen(
        state = state,
        onAction = { action ->
            when (action) {
                DataBackupAction.Copy -> {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("PaceElite", repository.exportState()))
                    onMessage("已复制到剪贴板")
                }
                DataBackupAction.ExportFile -> exportFile.launch("PaceElite-${repository.latestSnapshotDay() ?: "backup"}.json")
                DataBackupAction.ImportFile -> importFile.launch(arrayOf("application/json", "text/plain", "*/*"))
                else -> model.onAction(action)
            }
        }
    )
}
