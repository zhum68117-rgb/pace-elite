package com.pace.elite.v2.feature.activity

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pace.elite.ActivityOverviewSection
import com.pace.elite.ContextSection
import com.pace.elite.PaceN
import com.pace.elite.PaceT
import com.pace.elite.PerformanceSection
import com.pace.elite.pullRebound
import com.pace.elite.v2.motion.contentCrossfadeEnter
import com.pace.elite.v2.motion.contentCrossfadeExit
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Activity detail v2：Screen → Section → Item/Atom。
 * loading → content 使用 Crossfade；最终静态布局与旧 V4ActivityDetailScreen 一致。
 */
@Composable
internal fun ActivityDetailScreen(
    state: ActivityDetailUiState,
    onAction: (ActivityDetailAction) -> Unit
) {
    AnimatedContent(
        targetState = state,
        contentKey = { it.loading },
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            (contentCrossfadeEnter() togetherWith contentCrossfadeExit()) using SizeTransform(clip = false)
        },
        label = "activity detail loading"
    ) { frame ->
        ActivityDetailContent(frame, onAction)
    }
}

@Composable
private fun ActivityDetailContent(
    state: ActivityDetailUiState,
    onAction: (ActivityDetailAction) -> Unit
) {
    val c = MiuixTheme.colorScheme
    val rightAction = when {
        !state.connected -> null
        state.loading -> "加载中…"
        state.failed -> "重试"
        else -> "刷新明细"
    }
    val onRight: (() -> Unit)? = if (state.loading || !state.connected) null else ({
        onAction(ActivityDetailAction.Refresh)
    })
    val cadenceSteps = state.isRun || state.category == "walk"
    LazyColumn(
        Modifier.fillMaxSize().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        item(key = "overview") {
            ActivityOverviewSection(state.activity, state.category, state.dark, state.notice, state.failed)
        }
        item(key = "performance") {
            PerformanceSection(
                dark = state.dark,
                kpis = state.kpis,
                kpiKey = state.activity.optString("id"),
                series = state.series,
                labels = state.labels,
                zones = state.zones,
                hrRange = state.hrRange,
                paceRange = state.paceRange,
                cadenceRange = state.cadenceRange,
                showPace = state.isRun,
                cadenceSteps = cadenceSteps,
                cadenceUnit = if (cadenceSteps) "步/分" else "rpm",
                rightAction = rightAction,
                onRight = onRight
            )
        }
        if (state.hasContext) {
            item(key = "context") {
                ContextSection(
                    dark = state.dark,
                    actId = state.activity.optString("id"),
                    route = state.route,
                    splits = state.splits,
                    isRun = state.isRun,
                    isElliptical = state.isElliptical,
                    hasLapCadence = state.hasLapCadence,
                    strength = state.strength
                )
            }
        }
        if (!state.hasPerformanceDetail && !state.hasContext && !state.loading && !state.failed) {
            item(key = "empty") {
                Text("暂无更多训练明细", color = c.onBackgroundVariant, style = PaceT.Meta)
            }
        }
    }
}
