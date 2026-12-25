package com.pace.elite.v2.feature.me

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pace.elite.MeDataSection
import com.pace.elite.MeProfileSection
import com.pace.elite.MeRecentSection
import com.pace.elite.PaceN
import com.pace.elite.pullRebound
import com.pace.elite.rememberTopScrollListState
import com.pace.elite.v2.motion.StaggeredSection
import com.pace.elite.v2.motion.rememberStaggeredSections

/**
 * Me v2：Screen → Section → Item/Atom。
 * 只消费 MeUiState 并上抛 MeAction；三块 Section 沿用既有统一样式。
 */
@Composable
internal fun MeScreen(
    state: MeUiState,
    onAction: (MeAction) -> Unit
) {
    val stagger = rememberStaggeredSections(3)
    val listState = rememberTopScrollListState()
    LazyColumn(
        Modifier.fillMaxSize().pullRebound(),
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        item {
            StaggeredSection(stagger[0]) {
                MeProfileSection(
                    dark = state.dark,
                    profile = state.profile,
                    acts = state.acts,
                    onOpenProfile = { onAction(MeAction.OpenProfile) }
                )
            }
        }
        item {
            StaggeredSection(stagger[1]) {
                MeDataSection(
                    dark = state.dark,
                    connected = state.connected,
                    garminState = state.garminState,
                    records = state.records,
                    syncing = state.syncing,
                    onSync = { onAction(MeAction.Sync) },
                    onConnect = { onAction(MeAction.Connect) },
                    onOpenHealth = { metric -> onAction(MeAction.OpenHealth(metric)) }
                )
            }
        }
        item {
            StaggeredSection(stagger[2]) {
                MeRecentSection(
                    dark = state.dark,
                    acts = state.acts,
                    onOpenActivity = { act -> onAction(MeAction.OpenActivity(act)) },
                    onOpenHistory = { onAction(MeAction.OpenHistory) }
                )
            }
        }
    }
}
