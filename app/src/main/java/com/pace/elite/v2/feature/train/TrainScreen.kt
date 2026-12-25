package com.pace.elite.v2.feature.train

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pace.elite.PaceDotGlyph
import com.pace.elite.PaceFormNote
import com.pace.elite.PaceN
import com.pace.elite.PaceReveal
import com.pace.elite.PaceSectionHeader
import com.pace.elite.PaceSegmentedChoice
import com.pace.elite.PaceT
import com.pace.elite.PaceTextAction
import com.pace.elite.PaceWeekStrip
import com.pace.elite.PaceWeekdayPicker
import com.pace.elite.TrainActualSection
import com.pace.elite.TrainBoundarySection
import com.pace.elite.TrainDaySection
import com.pace.elite.TrainSessionSection
import com.pace.elite.pullRebound
import com.pace.elite.rememberTopScrollListState
import com.pace.elite.v2.motion.dayContentEnter
import com.pace.elite.v2.motion.dayContentExit
import com.pace.elite.v2.motion.StaggeredSection
import com.pace.elite.v2.motion.rememberStaggeredSections
import com.pace.elite.v2.motion.weekEnter
import com.pace.elite.v2.motion.weekExit
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Train v2：Screen → Section → Item/Atom。
 * 只消费 TrainUiState 并上抛 TrainAction；周切换按方向共享轴 X，日内切换轻淡入。
 */
@Composable
internal fun TrainScreen(
    state: TrainUiState,
    onAction: (TrainAction) -> Unit
) {
    val stagger = rememberStaggeredSections(2)
    val listState = rememberTopScrollListState()
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp).pullRebound(),
        state = listState,
        contentPadding = PaddingValues(top = PaceN.PageTop, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        state.week?.let { week ->
            item {
                StaggeredSection(stagger[0]) {
                    TrainWeekSection(week, state.dark, onAction)
                }
            }
        }
        item {
            StaggeredSection(if (state.week == null) stagger[0] else stagger[1]) {
                AnimatedContent(
                    targetState = state.body,
                    contentKey = { it.selectedIso },
                    transitionSpec = {
                        val fromWeek = initialState.weekIndex
                        val toWeek = targetState.weekIndex
                        if (fromWeek != toWeek) {
                            val direction = if (toWeek > fromWeek) 1 else -1
                            (weekEnter(direction) togetherWith weekExit(direction)) using SizeTransform(clip = false)
                        } else {
                            (dayContentEnter() togetherWith dayContentExit()) using SizeTransform(clip = false)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = "train body"
                ) { body ->
                    TrainBodySection(body, onAction)
                }
            }
        }
    }
}

@Composable
private fun TrainWeekSection(
    state: TrainWeekUiState,
    dark: Boolean,
    onAction: (TrainAction) -> Unit
) {
    val c = MiuixTheme.colorScheme
    val week = state.week
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("WEEK", PaceDotGlyph.Calendar, dark)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                week.label, color = c.onBackgroundVariant, style = PaceT.Meta,
                modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(12.dp))
            Text(
                state.goalLine, color = c.onBackgroundVariant,
                style = PaceT.Meta, maxLines = 1
            )
        }
        if (week.note.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(week.note, color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(10.dp))
        PaceWeekStrip(
            week, state.selectedIso, state.doneDays, dark,
            onDay = { iso -> onAction(TrainAction.SelectIso(iso)) },
            todayIso = state.todayIso
        )
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PaceTextAction(
                "‹ 上一周", dark, Modifier.weight(1f),
                enabled = state.weekIndex > 0, align = Alignment.CenterStart
            ) {
                state.prevTargetIso?.let { onAction(TrainAction.SelectIso(it)) }
            }
            PaceTextAction(
                if (state.upcoming) "首日" else "今天", dark,
                Modifier.weight(1f), align = Alignment.Center
            ) {
                onAction(TrainAction.SelectIso(state.todayTargetIso))
            }
            PaceTextAction(
                "下一周 ›", dark, Modifier.weight(1f),
                enabled = state.weekIndex < state.weekCount - 1, align = Alignment.CenterEnd
            ) {
                state.nextTargetIso?.let { onAction(TrainAction.SelectIso(it)) }
            }
        }
        var adjustOpen by rememberSaveable(week.start) { mutableStateOf(false) }
        PaceTextAction(if (adjustOpen) "收起本周调整" else "调整本周", dark) { adjustOpen = !adjustOpen }
        PaceReveal(adjustOpen) {
            state.adjust?.let { adjust ->
                TrainWeekAdjustPanel(week.start, adjust, dark, onAction)
            }
        }
    }
}

@Composable
private fun TrainWeekAdjustPanel(
    weekStart: String,
    state: TrainWeekAdjustUiState,
    dark: Boolean,
    onAction: (TrainAction) -> Unit
) {
    val c = MiuixTheme.colorScheme
    val train = state.trainDays
    if (train.isEmpty()) return
    val longDay = state.longDay
    val qualityDay = state.qualityDay
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        PaceWeekdayPicker(
            "本周长课日",
            setOfNotNull(longDay?.takeIf { it in 0..6 }),
            train,
            select = { i ->
                onAction(TrainAction.SetLongDay(weekStart, i, qualityDay, state.scale))
            }
        )
        PaceWeekdayPicker(
            "本周质量课日",
            setOfNotNull(qualityDay?.takeIf { it in 0..6 }),
            train - setOfNotNull(longDay),
            select = { i ->
                onAction(TrainAction.SetQualityDay(weekStart, longDay, i, state.scale))
            }
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("本周时长", color = c.onBackgroundVariant, style = PaceT.Meta, modifier = Modifier.weight(1f))
            if (state.hasEdit) PaceTextAction("恢复默认", dark) { onAction(TrainAction.ClearWeekEdit(weekStart)) }
        }
        Spacer(Modifier.height(8.dp))
        PaceSegmentedChoice(
            options = listOf("1.0" to "100%", "0.85" to "85%", "0.7" to "70%"),
            selected = state.scaleKey,
            onSelect = { key ->
                onAction(TrainAction.SetWeekScale(weekStart, longDay, qualityDay, key))
            }
        )
        PaceFormNote("只影响这一周：可把长课日 / 质量课日挪到本周其它可训练日，或按 85% / 70% 缩放有氧与阈值时长。", dark)
    }
}

@Composable
private fun TrainBodySection(
    body: TrainBodyUiState,
    onAction: (TrainAction) -> Unit
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(32.dp)) {
        if (body.boundary) {
            TrainBoundarySection(
                body.day, body.dark,
                onDaily = { onAction(TrainAction.OpenDaily(body.day.iso)) },
                onProfile = { onAction(TrainAction.OpenProfile) }
            )
            return@Column
        }
        TrainDaySection(
            body.day, body.dark, done = body.done, connected = body.connected, pushing = body.pushing,
            todayIso = body.todayIso, profile = body.profile,
            onDone = { onAction(TrainAction.ToggleDone(body.day.iso)) },
            onOpenOverride = { onAction(TrainAction.OpenOverride(body.day.iso)) },
            onOpenDaily = { onAction(TrainAction.OpenDaily(body.day.iso)) },
            onPushWorkout = { onAction(TrainAction.PushWorkout) },
            onRevertDay = { onAction(TrainAction.RevertDay) }
        )
        if (!body.day.isRestDay) {
            TrainActualSection(
                body.day, body.dark, body.activities, body.linked, body.review, body.reviewing, body.aiReady,
                onLink = { id -> onAction(TrainAction.LinkActivity(id)) },
                onReview = { onAction(TrainAction.ReviewActivity) },
                onOpenActivity = { act -> onAction(TrainAction.OpenActivity(act)) }
            )
        }
        TrainSessionSection(body.day, body.profile, body.dark)
    }
}
