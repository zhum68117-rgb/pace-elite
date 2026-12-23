package com.pace.elite

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

/**
 * Home, rebuilt as Screen → Section → Item/Atom with three sections:
 * HomeStatusSection (recovery signal), HomeTodaySection (today's one workout), HomeWeekSection.
 * No cards: hierarchy comes from spacing, hairlines and the mono type scale only.
 */

@Composable
internal fun HomeStatusSection(
    store: PaceStore,
    dark: Boolean,
    profile: Profile,
    today: PlanDay,
    onOpenHealth: () -> Unit,
    onSaveDaily: (String, JSONObject) -> Unit,
    onClearDaily: (String) -> Unit
) {
    val c = MiuixTheme.colorScheme
    val todayIso = today.iso
    val evToday = today.dynStatus?.let { EvalResult(it, today.dynScore, today.dynReasons, 0, 0, 0) }
    val status = evToday?.status ?: "none"
    val rec = PlanEngine.recordForDate(store.data, todayIso)
    val hasData = PlanEngine.hasPrimaryMetrics(rec)
    val score = evToday?.score?.takeIf { hasData }
    var openRecovery by rememberSaveable(todayIso) { mutableStateOf(false) }
    var dateText by rememberSaveable(todayIso) { mutableStateOf(todayIso) }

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
    val headline = when (status) {
        "red" -> if (today.isRestDay) "今天好好休息" else "优先恢复"
        "amber" -> "调整今天的节奏"
        "green" -> if (today.isNotice) "恢复指标正常" else if (today.isRestDay) "今天是休息日" else "恢复正常"
        else -> "今天感觉如何？"
    }
    val desc = when {
        evToday == null -> "同步佳明或记录 HRV、静息心率。"
        today.isNotice -> evToday.reasons.firstOrNull().orEmpty()
        status == "green" -> today.dynDetail.ifBlank { "已记录的恢复指标正常。" }
        else -> evToday.reasons.firstOrNull() ?: today.dynDetail
    }
    val extra = if (status == "red" || status == "amber") today.dynReasons.drop(1).joinToString("；") else ""
    val alarm = if (status == "red") PaceN.accentText(dark) else c.onBackgroundVariant

    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader(
            "STATUS", PaceDotGlyph.Heart, dark,
            right = if (openRecovery) "收起恢复" else "记录恢复",
            onRight = { openRecovery = !openRecovery }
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
                        headline,
                        color = if (status == "red") PaceN.accentText(dark) else c.onBackground,
                        style = PaceT.HeroTitle, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (score != null) {
                        Spacer(Modifier.width(10.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                score.toString(),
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
        if (desc.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(desc, color = c.onBackgroundVariant, style = PaceT.Body15)
        }
        if (extra.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                if (status == "red") {
                    PaceDotIcon(PaceDotGlyph.Alert, alarm, Modifier.size(14.dp).padding(top = 1.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(extra, color = alarm, style = PaceT.Meta, modifier = Modifier.weight(1f))
            }
        }
        if (hasPaceInjury(profile)) {
            Spacer(Modifier.height(8.dp))
            Text("伤病 · " + profile.injury, color = c.onBackgroundVariant, style = PaceT.Meta)
        }
        Spacer(Modifier.height(18.dp))
        PaceHairline(dark)
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth()) {
            val hrv = CoachKnowledge.num(rec, "hrv")
            val rhr = CoachKnowledge.num(rec, "rhr")
            HomeMetricCell(
                "HRV", hrv?.let { "${it.roundToInt()} ms" } ?: "—",
                if (profile.baseHrv > 0) "基准 ${profile.baseHrv}" else null,
                dark, Modifier.weight(1f)
            )
            HomeMetricCell(
                "静息心率", rhr?.let { "${it.roundToInt()} bpm" } ?: "—",
                if (profile.baseRhr > 0) "基准 ${profile.baseRhr}" else null,
                dark, Modifier.weight(1f)
            )
            HomeMetricCell(
                "睡眠", when {
                    rec == null -> "—"
                    rec.optString("sleepQuality") == "low" -> "低"
                    else -> "高"
                },
                null, dark, Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(4.dp))
        PaceTextAction("查看健康", dark) { onOpenHealth() }
        PaceReveal(openRecovery, retainDraft = true) {
            Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                DailyDateRow(dateText, todayIso) { dateText = it }
                if (dateText != todayIso) {
                    Text(
                        "正在编辑 $dateText 的记录，上方仍显示今天的状态。",
                        color = c.onBackgroundVariant, style = PaceT.Meta,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                DailyFields(
                    dateText, store.daily(dateText),
                    onSave = {
                        onSaveDaily(dateText, it)
                        openRecovery = false
                        dateText = todayIso
                    },
                    onClear = { onClearDaily(dateText) },
                    savePrimary = false
                )
            }
        }
    }
}

@Composable
private fun HomeMetricCell(
    label: String, value: String, note: String?, dark: Boolean, modifier: Modifier = Modifier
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

/**
 * Section 2 — today's one workout. The red signal button stays the only filled action on the
 * screen (green/amber); a resting or finished day falls back to an outline button.
 */
@Composable
internal fun HomeTodaySection(
    store: PaceStore,
    dark: Boolean,
    today: PlanDay,
    connected: Boolean,
    pushing: Boolean,
    onOpenTraining: () -> Unit,
    onPushWorkout: () -> Unit,
    onConnect: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    val done = !today.isNotice && store.done(today.iso)
    val resting = today.isRestDay
    val workout = today.items.firstOrNull()
    val icon = when {
        today.isNotice -> PaceDotGlyph.Calendar
        resting -> PaceDotGlyph.Moon
        else -> v4ActivityDot(workout?.type.orEmpty())
    }
    val active = !done && !resting && !today.isNotice
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("TODAY", icon, dark)
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth().elasticPress(depth = .02f).clip(RoundedCornerShape(PaceN.ControlRadius))
                .clickable(role = Role.Button, onClick = onOpenTraining).padding(vertical = 4.dp),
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
                    when {
                        today.adjustedManual -> "${today.calendarTitle} · 暂缓"
                        resting -> "休息日"
                        workout?.type == "elliptical" -> "低冲击有氧"
                        else -> today.role
                    },
                    color = PaceN.display(dark), style = PaceT.HeroTitle,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (today.isNotice) today.dynDetail
                    else if (resting) "今日不安排训练"
                    else (if (today.adjustedManual) "当前执行 · " else "") + today.workoutDescription,
                    color = c.onBackgroundVariant, style = PaceT.Body15,
                    maxLines = 3, overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (today.items.any { it.type == "running" }) {
            dayTrainingTarget(today, store.profile())?.let {
                Spacer(Modifier.height(10.dp))
                Text(
                    it, color = PaceN.display(dark), style = PaceT.Value15,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (today.dynStatus in setOf("red", "amber") && workout?.note?.isNotBlank() == true) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                PaceDotIcon(PaceDotGlyph.Alert, PaceN.Warning, Modifier.size(14.dp).padding(top = 1.dp))
                Spacer(Modifier.width(6.dp))
                Text(workout.note, color = c.onBackgroundVariant, style = PaceT.Meta, modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(18.dp))
        PaceButton(
            when {
                today.isNotice -> if (store.profile().planDates()?.goal?.toString().orEmpty() < today.iso) "设置目标" else "查看计划"
                done -> "已完成"
                resting -> "查看安排"
                else -> "进入训练"
            },
            Modifier.fillMaxWidth().pacePop(done, .085f),
            filled = !done,
            signal = active && today.dynStatus != "red",
            dot = if (active) PaceDotGlyph.Play else null
        ) { onOpenTraining() }
        if (!resting && !today.isNotice) {
            Spacer(Modifier.height(2.dp))
            val syncLabel = when {
                pushing -> "正在推送…"
                connected && today.adjustedManual -> "同步调整后的课"
                connected -> "同步到手表"
                else -> "连接佳明"
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PaceTextAction(syncLabel, dark, enabled = !pushing) {
                    if (connected) onPushWorkout() else onConnect()
                }
            }
        }
    }
}

/**
 * Section 3 — a compact week progress summary instead of a second copy of the training page's
 * day strip: week label, done / total, and a 7-segment rule. Tapping it opens the training tab.
 */
@Composable
internal fun HomeWeekSection(
    week: PlanWeek,
    todayIso: String,
    dark: Boolean,
    store: PaceStore,
    onOpenTraining: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    val total = week.days.count { !it.isNotice }
    val done = week.days.count { !it.isNotice && store.done(it.iso) }
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("WEEK", PaceDotGlyph.Calendar, dark, right = "查看训练", onRight = onOpenTraining)
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth().elasticPress(depth = .02f).clip(RoundedCornerShape(PaceN.ControlRadius))
                .clickable(role = Role.Button, onClick = onOpenTraining).padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                week.label, color = PaceN.display(dark), style = PaceT.ItemTitle,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(12.dp))
            Text("已完成 $done / $total 天", color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1)
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            week.days.forEach { d ->
                val dayDone = !d.isNotice && store.done(d.iso)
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
