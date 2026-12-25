package com.pace.elite.v2.feature.daily

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pace.elite.DailyFields
import com.pace.elite.PaceDotGlyph
import com.pace.elite.PaceN
import com.pace.elite.PaceSectionHeader
import com.pace.elite.pullRebound
import org.json.JSONObject

@Composable
internal fun DailyLogScreen(state: DailyLogUiState, onAction: (DailyLogAction) -> Unit) {
    val record = remember(state.recordJson) { state.recordJson?.let { JSONObject(it) } }
    LazyColumn(
        Modifier.fillMaxSize().imePadding().navigationBarsPadding().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp)
    ) {
        item {
            Column(Modifier.fillMaxWidth()) {
                PaceSectionHeader("RECOVERY · ${state.iso}", PaceDotGlyph.HealthPulse, state.dark)
                Spacer(Modifier.height(16.dp))
                DailyFields(
                    state.iso, record,
                    onSave = { onAction(DailyLogAction.Save(it)) },
                    onClear = { onAction(DailyLogAction.Clear) }
                )
            }
        }
    }
}
