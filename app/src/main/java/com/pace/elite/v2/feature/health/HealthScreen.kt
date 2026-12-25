package com.pace.elite.v2.feature.health

import com.pace.elite.v4NumText
import com.pace.elite.v4HealthValue
import com.pace.elite.v4HealthStatus
import com.pace.elite.v4HealthRange
import com.pace.elite.healthColor
import com.pace.elite.elasticPress
import com.pace.elite.V4HealthRing
import com.pace.elite.PaceSectionHeader
import com.pace.elite.PaceHairline
import com.pace.elite.PaceDotGlyph
import com.pace.elite.PaceChevron
import com.pace.elite.CoachKnowledge
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import com.pace.elite.HEALTH_DEFS
import com.pace.elite.HealthHistorySection
import com.pace.elite.HealthMetricHeroSection
import com.pace.elite.HealthMetricsSection
import com.pace.elite.HealthMetricTabs
import com.pace.elite.HealthRangeToggle
import com.pace.elite.HealthStatusSection
import com.pace.elite.PaceN
import com.pace.elite.PaceT
import com.pace.elite.pullRebound
import com.pace.elite.rememberTopScrollListState
import com.pace.elite.v2.motion.rangeContentEnter
import com.pace.elite.v2.motion.rangeContentExit
import com.pace.elite.v2.motion.sharedAxisEnter
import com.pace.elite.v2.motion.sharedAxisExit
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Health v2：Screen → Section → Item/Atom。
 * 周期切换 Crossfade + 轻微纵向位移；指标切换按方向共享轴 X；数字与图表在进入时生长。
 */
@Composable
internal fun HealthScreen(
    state: HealthUiState,
    compactPane: Boolean = false,
    onAction: (HealthAction) -> Unit
) {
    val c = MiuixTheme.colorScheme
    if (compactPane && state.detail == null) {
        CompactHealthPane(state, onAction)
        return
    }
    val overviewScroll = rememberTopScrollListState()
    val detailScroll = rememberTopScrollListState()
    val dark = state.dark

    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = PaceN.PageTop)) {
        HealthRangeToggle(state.rangeDays) { onAction(HealthAction.SetRange(it)) }
        androidx.compose.foundation.layout.Spacer(Modifier.height(6.dp))
        val detail = state.detail
        if (detail == null) {
            AnimatedContent(
                targetState = state.rangeDays,
                modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
                transitionSpec = {
                    (rangeContentEnter() togetherWith rangeContentExit()) using SizeTransform(clip = false)
                },
                label = "health range overview"
            ) { range ->
                LazyColumn(
                    Modifier.fillMaxSize().pullRebound(),
                    state = overviewScroll,
                    contentPadding = PaddingValues(top = 8.dp, bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(32.dp)
                ) {
                    item {
                        HealthStatusSection(
                            state.records, range, dark,
                            onOpenDaily = { onAction(HealthAction.OpenDaily) }
                        )
                    }
                    item {
                        HealthMetricsSection(
                            state.records, range, dark,
                            onDetail = { key -> onAction(HealthAction.SelectMetric(key)) }
                        )
                    }
                    item {
                        Text(
                            "参考范围优先采用佳明同步的 7 天动态范围，其次为默认健康参考；数据不构成医疗诊断。",
                            color = c.onBackgroundVariant, style = PaceT.Meta
                        )
                    }
                }
            }
        } else {
            AnimatedContent(
                targetState = detail,
                modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
                transitionSpec = {
                    if (initialState.def.key != targetState.def.key) {
                        val from = HEALTH_DEFS.indexOfFirst { it.key == initialState.def.key }
                        val to = HEALTH_DEFS.indexOfFirst { it.key == targetState.def.key }
                        val sign = if (to > from) 1 else -1
                        (sharedAxisEnter(sign) togetherWith sharedAxisExit(sign)).using(null)
                    } else {
                        (rangeContentEnter() togetherWith rangeContentExit()) using SizeTransform(clip = false)
                    }
                },
                label = "health detail"
            ) { d ->
                val key = d.def.key
                LazyColumn(
                    Modifier.fillMaxSize().pullRebound(),
                    state = detailScroll,
                    contentPadding = PaddingValues(top = 8.dp, bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(32.dp)
                ) {
                    item {
                        Column(Modifier.fillMaxWidth()) {
                            HealthMetricTabs(key, dark) { next ->
                                onAction(HealthAction.SelectMetric(next))
                            }
                            androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))
                            HealthMetricHeroSection(
                                d.def, d.avg, d.range, d.status, d.rangeDays,
                                d.values, d.labels, d.valid, dark
                            )
                        }
                    }
                    item {
                        HealthHistorySection(d.def, d.valid, d.range, d.rangeDays, dark)
                    }
                    item {
                        Text(
                            if (d.rangeDays == 1) "今天范围仅展示当日记录；切换到 7 天可查看趋势曲线。"
                            else "图表为最近 ${d.rangeDays} 天趋势；平滑曲线用于观察方向，数值以记录为准。",
                            color = c.onBackgroundVariant, style = PaceT.Meta
                        )
                    }
                }
            }
        }
    }
}

/** 平板双栏左栏：只做指标选择，避免把完整概览挤进 320dp 窄栏。 */
@Composable
private fun CompactHealthPane(state: HealthUiState, onAction: (HealthAction) -> Unit) {
    val c = MiuixTheme.colorScheme
    val dark = state.dark
    LazyColumn(
        Modifier.fillMaxSize().pullRebound(),
        contentPadding = PaddingValues(start = 20.dp, end = 16.dp, top = PaceN.PageTop, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "head") {
            Column(Modifier.fillMaxWidth()) {
                PaceSectionHeader("HEALTH", PaceDotGlyph.Grid, dark, right = "${state.records.size} 天")
                Spacer(Modifier.height(10.dp))
                Text("选择指标查看趋势、分区与历史记录。", color = c.onBackgroundVariant, style = PaceT.Meta)
            }
        }
        item(key = "metrics") {
            Column(Modifier.fillMaxWidth()) {
                HEALTH_DEFS.forEach { def ->
                    val value = state.records.lastOrNull { CoachKnowledge.num(it, def.key) != null }
                        ?.let { CoachKnowledge.num(it, def.key) }
                    val range = v4HealthRange(state.records, def)
                    val status = v4HealthStatus(value, range)
                    Row(
                        Modifier.fillMaxWidth().height(64.dp).elasticPress(depth = .02f)
                            .clip(RoundedCornerShape(PaceN.ControlRadius))
                            .clickable(role = Role.Button) { onAction(HealthAction.SelectMetric(def.key)) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        V4HealthRing(def.key, value, range, healthColor(def.key, dark), 30.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(def.label, color = PaceN.display(dark), style = PaceT.ItemTitle, maxLines = 1)
                            Text(
                                "最新值 · 参考 ${v4NumText(range.first.toDouble())}–${v4NumText(range.second.toDouble())} ${def.unit}".trim(),
                                color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (value == null) "—" else v4NumText(value, def.digits),
                            color = when (status) {
                                "warn" -> PaceN.accentText(dark)
                                "none" -> PaceN.muted(dark)
                                else -> PaceN.display(dark)
                            },
                            style = PaceT.Value15, maxLines = 1
                        )
                        Spacer(Modifier.width(8.dp))
                        PaceChevron(c.onBackgroundVariant)
                    }
                    PaceHairline(dark)
                }
            }
        }
        item(key = "note") {
            Text("数据不构成医疗诊断。", color = c.onBackgroundVariant, style = PaceT.Meta)
        }
    }
}
