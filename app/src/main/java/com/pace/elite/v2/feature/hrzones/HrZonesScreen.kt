package com.pace.elite.v2.feature.hrzones

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pace.elite.HrZonesSection
import com.pace.elite.PaceFormNote
import com.pace.elite.PaceN
import com.pace.elite.pullRebound

@Composable
internal fun HrZonesScreen(state: HrZonesUiState) {
    LazyColumn(
        Modifier.fillMaxSize().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        item(key = "zones") { HrZonesSection(state.profile, state.dark) }
        item(key = "note") {
            PaceFormNote("心率区间基于个人阈值心率；身体恢复不足时，避免按区间强行追强度。", state.dark)
        }
    }
}
