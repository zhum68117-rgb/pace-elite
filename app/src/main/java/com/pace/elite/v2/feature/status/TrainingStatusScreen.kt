package com.pace.elite.v2.feature.status

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pace.elite.PaceN
import com.pace.elite.PaceT
import com.pace.elite.TrainingLoadSection
import com.pace.elite.TrainingPredictionSection
import com.pace.elite.TrainingStatusSection
import com.pace.elite.pullRebound
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun TrainingStatusScreen(
    state: TrainingStatusUiState,
    onSync: () -> Unit,
    onSyncPredictions: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    LazyColumn(
        Modifier.fillMaxSize().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        item {
            TrainingStatusSection(
                dark = state.dark,
                m = state.summary,
                connected = state.connected,
                syncing = state.syncing,
                focusSyncedAt = state.garminState.optString("trainingFocusSynced"),
                onSync = onSync
            )
        }
        if (state.connected) {
            item {
                TrainingPredictionSection(
                    state.garminState, state.goal, state.dark, state.syncing, onSyncPredictions
                )
            }
            item { TrainingLoadSection(state.activities, state.dark, onOpenHistory) }
            item { Text("数据不构成医疗诊断。", color = c.onBackgroundVariant, style = PaceT.Meta) }
        }
    }
}
