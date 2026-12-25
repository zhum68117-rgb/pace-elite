package com.pace.elite.v2.feature.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pace.elite.DataBackupSection
import com.pace.elite.DataResetSection
import com.pace.elite.PaceFormNote
import com.pace.elite.PaceN
import com.pace.elite.pullRebound

@Composable
internal fun DataBackupScreen(state: DataBackupUiState, onAction: (DataBackupAction) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize().imePadding().navigationBarsPadding().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        item(key = "backup") {
            DataBackupSection(
                dark = state.dark,
                text = state.text,
                onText = { onAction(DataBackupAction.TextChanged(it)) },
                onCopy = { onAction(DataBackupAction.Copy) },
                onImport = { onAction(DataBackupAction.ImportJson) },
                snapshotDay = state.snapshotDay,
                onExportFile = { onAction(DataBackupAction.ExportFile) },
                onImportFile = { onAction(DataBackupAction.ImportFile) },
                onRestoreSnapshot = { onAction(DataBackupAction.RestoreSnapshot) }
            )
        }
        item(key = "reset") {
            DataResetSection(state.dark, state.confirmReset) { onAction(DataBackupAction.Reset) }
        }
        item(key = "note") {
            PaceFormNote("备份不含 API Key 和佳明令牌。导入会退出佳明并关闭自动调整，请重新配置。", state.dark)
        }
    }
}
