package com.pace.elite.v2.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pace.elite.DailyDateRow
import com.pace.elite.DailyFields
import com.pace.elite.PaceButton
import com.pace.elite.PaceDotGlyph
import com.pace.elite.PaceDotIcon
import com.pace.elite.PaceGlyphMatrix
import com.pace.elite.PaceHairline
import com.pace.elite.PaceMatrixGlyph
import com.pace.elite.PaceN
import com.pace.elite.PaceReveal
import com.pace.elite.PaceSectionHeader
import com.pace.elite.PaceSportBadge
import com.pace.elite.PaceT
import com.pace.elite.PaceTextAction
import com.pace.elite.PlanDay
import com.pace.elite.TrainStatusBadge
import com.pace.elite.elasticPress
import com.pace.elite.pacePop
import com.pace.elite.pullRebound
import com.pace.elite.rememberTopScrollListState
import com.pace.elite.v2.motion.StaggeredSection
import com.pace.elite.v2.motion.rememberStaggeredSections
import org.json.JSONObject
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Home v2：Screen → Section → Item/Atom。
 * 完全无状态：只消费 HomeUiState 并上抛 HomeAction，不读取 store、不做业务计算。
 * 视觉沿用旧 V4HomeScreen 的三个 Section：STATUS / TODAY / WEEK。
 */
@Composable
internal fun HomeScreen(
    state: HomeUiState,
    onAction: (HomeAction) -> Unit
) {
    val dark = state.dark
    val editingRecord = remember(state.recovery.editingRecordJson) {
        state.recovery.editingRecordJson?.let { JSONObject(it) }
    }
    val stagger = rememberStaggeredSections(3)
    val listState = rememberTopScrollListState()
    LazyColumn(
        Modifier.fillMaxSize().imePadding().pullRebound(),
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        item {
            StaggeredSection(stagger[0]) {
                HomeRecoverySection(
                    state = state.recovery,
                    todayIso = state.todayIso,
                    dark = dark,
                    editingRecord = editingRecord,
                    onAction = onAction
                )
            }
        }
        item {
            StaggeredSection(stagger[1]) {
                HomeTodaySection(
                    state = state.todaySummary,
                    today = state.today,
                    dark = dark,
                    onAction = onAction
                )
            }
        }
        state.week?.let { week ->
            item {
                StaggeredSection(stagger[2]) {
                    HomeWeekSection(
                        state = week,
                        todayIso = state.todayIso,
                        dark = dark,
                        onAction = onAction
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeRecoverySection(
    state: HomeRecoveryUiState,
    todayIso: String,
    dark: Boolean,
    editingRecord: JSONObject?,
    onAction: (HomeAction) -> Unit
) {
    val c = MiuixTheme.colorScheme
    val status = state.status
    val matrixGlyph = when (status) {
        "red" -> PaceMatrixGlyph.Live
        "amber" -> PaceMatrixGlyph.Sound
        "green" -> PaceMatrixGlyph.Smiley
        else -> PaceMatrixGlyph.Heart
    }
    val matrixTint = when (status) {
        "amber" -> PaceN.Warning
        "green" -> PaceN.Success
        "red" -> null
        else -> c.onBackgroundVariant
    }
    val alarm = if (status == "red") PaceN.accentText(dark) else c.onBackgroundVariant

    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader(
            "STATUS", PaceDotGlyph.Heart, dark,
            right = if (state.open) "收起恢复" else "记录恢复",
            onRight = { onAction(HomeAction.ToggleRecovery) }
        )
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PaceGlyphMatrix(
                matrixGlyph, Modifier.size(96.dp),
                signal = status == "red", tint = matrixTint, wakeKey = status,
                contentDescription = "恢复状态"
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                TrainStatusBadge(status.takeIf { it != "none" }, dark, noneLabel = "未评估")
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Text(
                        state.headline,
                        color = if (status == "red") PaceN.accentText(dark) else c.onBackground,
                        style = PaceT.HeroTitle, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (state.score != null) {
                        Spacer(Modifier.width(10.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                state.score.toString(),
                                color = if (status == "red") PaceN.accentText(dark) else PaceN.display(dark),
                                style = PaceT.DisplaySmall, maxLines = 1
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                "分", color = c.onBackgroundVariant, style = PaceT.Meta,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                    }
                }
            }
        }
        if (state.description.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(state.description, color = c.onBackgroundVariant, style = PaceT.Body15)
        }
        if (state.extra.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                if (status == "red") {
                    PaceDotIcon(PaceDotGlyph.Alert, alarm, Modifier.size(14.dp).padding(top = 1.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(state.extra, color = alarm, style = PaceT.Meta, modifier = Modifier.weight(1f))
            }
        }
        if (!state.injuryText.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(state.injuryText, color = c.onBackgroundVariant, style = PaceT.Meta)
        }
        Spacer(Modifier.height(18.dp))
        PaceHairline(dark)
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth()) {
            HomeMetricCell("HRV", state.hrvText, state.hrvNote, dark, Modifier.weight(1f))
            HomeMetricCell("静息心率", state.rhrText, state.rhrNote, dark, Modifier.weight(1f))
            HomeMetricCell("睡眠", state.sleepText, null, dark, Modifier.weight(1f))
        }
        Spacer(Modifier.height(4.dp))
        PaceTextAction("查看健康", dark) { onAction(HomeAction.OpenHealth) }
        PaceReveal(state.open, retainDraft = true) {
            Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                DailyDateRow(state.editingIso, todayIso) { onAction(HomeAction.SelectRecoveryDate(it)) }
                if (state.editingIso != todayIso) {
                    Text(
                        "正在编辑 ${state.editingIso} 的记录，上方仍显示今天的状态。",
                        color = c.onBackgroundVariant, style = PaceT.Meta,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                DailyFields(
                    state.editingIso, editingRecord,
                    onSave = { onAction(HomeAction.SaveRecovery(state.editingIso, it)) },
                    onClear = { onAction(HomeAction.ClearRecovery(state.editingIso)) },
                    savePrimary = false
                )
            }
        }
    }
}

@Composable
private fun HomeMetricCell(
    label: String,
    value: String,
    note: String?,
    dark: Boolean,
    modifier: Modifier = Modifier
) {
    val c = MiuixTheme.colorScheme
    Column(modifier) {
        Text(label.uppercase(), color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1)
        Spacer(Modifier.height(6.dp))
        Text(value, color = PaceN.display(dark), style = PaceT.Value15, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!note.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(note, color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun HomeTodaySection(
    state: HomeTodayUiState,
    today: PlanDay,
    dark: Boolean,
    onAction: (HomeAction) -> Unit
) {
    val c = MiuixTheme.colorScheme
    val resting = today.isRestDay
    val workout = today.items.firstOrNull()
    val icon = when {
        today.isNotice -> PaceDotGlyph.Calendar
        resting -> PaceDotGlyph.Moon
        else -> com.pace.elite.v4ActivityDot(workout?.type.orEmpty())
    }
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("TODAY", icon, dark)
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth().elasticPress(depth = .02f).clip(RoundedCornerShape(PaceN.ControlRadius))
                .clickable(role = Role.Button, onClick = { onAction(HomeAction.OpenTraining) }).padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (today.isNotice) {
                PaceDotIcon(PaceDotGlyph.Calendar, PaceN.display(dark), Modifier.size(28.dp))
                Spacer(Modifier.width(16.dp))
            } else {
                PaceSportBadge(workout?.type, dark)
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    state.title,
                    color = PaceN.display(dark), style = PaceT.HeroTitle,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    state.description,
                    color = c.onBackgroundVariant, style = PaceT.Body15,
                    maxLines = 3, overflow = TextOverflow.Ellipsis
                )
            }
        }
        state.targetText?.let {
            Spacer(Modifier.height(10.dp))
            Text(
                it, color = PaceN.display(dark), style = PaceT.Value15,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
        state.note?.let { note ->
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                PaceDotIcon(PaceDotGlyph.Alert, PaceN.Warning, Modifier.size(14.dp).padding(top = 1.dp))
                Spacer(Modifier.width(6.dp))
                Text(note, color = c.onBackgroundVariant, style = PaceT.Meta, modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(18.dp))
        PaceButton(
            state.buttonLabel,
            Modifier.fillMaxWidth().pacePop(state.done, .085f),
            filled = !state.done,
            signal = state.active && today.dynStatus != "red",
            dot = if (state.active) PaceDotGlyph.Play else null
        ) { onAction(HomeAction.OpenTraining) }
        if (state.showSyncAction) {
            Spacer(Modifier.height(2.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PaceTextAction(state.syncLabel, dark, enabled = !state.pushing) {
                    if (state.connected) onAction(HomeAction.PushWorkout)
                    else onAction(HomeAction.ConnectGarmin)
                }
            }
        }
    }
}

@Composable
private fun HomeWeekSection(
    state: HomeWeekUiState,
    todayIso: String,
    dark: Boolean,
    onAction: (HomeAction) -> Unit
) {
    val c = MiuixTheme.colorScheme
    val week = state.week
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader(
            "WEEK", PaceDotGlyph.Calendar, dark,
            right = "查看训练", onRight = { onAction(HomeAction.OpenTraining) }
        )
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth().elasticPress(depth = .02f).clip(RoundedCornerShape(PaceN.ControlRadius))
                .clickable(role = Role.Button, onClick = { onAction(HomeAction.OpenTraining) }).padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                week.label, color = PaceN.display(dark), style = PaceT.ItemTitle,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                "已完成 ${state.doneDays.size} / ${state.totalDays} 天",
                color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            week.days.forEach { d ->
                val dayDone = state.doneDays.contains(d.iso)
                val fill = when {
                    dayDone -> PaceN.display(dark)
                    d.iso == todayIso -> PaceN.borderVisible(dark)
                    else -> PaceN.border(dark)
                }
                Box(Modifier.weight(1f).height(4.dp).background(fill))
            }
        }
    }
}
