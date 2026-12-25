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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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

/**
 * Training tab, rebuilt as Screen → Section → Item/Atom.
 * Three sections: TrainWeekSection (where we are), TrainDaySection (the one task for the day),
 * TrainSessionSection (session detail). No cards: hierarchy is spacing, hairlines and type only.
 */

/** Mono caps text button — the only secondary action shape on this screen. */
@Composable
internal fun PaceTextAction(
    text: String,
    dark: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    align: Alignment = Alignment.CenterStart,
    onClick: () -> Unit
) {
    val haptics = LocalPaceHaptics.current
    Box(
        modifier.heightIn(min = 44.dp).elasticPress(enabled, .03f)
            .clip(RoundedCornerShape(PaceN.ControlRadius))
            .clickable(enabled = enabled, role = Role.Button) { haptics.tap(); onClick() }
            .padding(horizontal = 4.dp),
        contentAlignment = align
    ) {
        Text(
            text, color = if (enabled) PaceN.display(dark) else PaceN.disabled(dark),
            style = PaceT.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

/** Signal dot + mono label — replaces the outlined status pill; red is a signal, never decoration. */
@Composable
internal fun TrainStatusBadge(status: String?, dark: Boolean, noneLabel: String = "计划") {
    val c = MiuixTheme.colorScheme
    val dot = when (status) {
        "green" -> PaceN.Success
        "amber" -> PaceN.Warning
        "red" -> PaceN.Accent
        else -> PaceN.muted(dark)
    }
    val label = when (status) {
        "green" -> "绿灯"
        "amber" -> "黄灯"
        "red" -> "红灯"
        else -> noneLabel
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(6.dp))
        Text(label, color = c.onBackground, style = PaceT.Meta, maxLines = 1)
    }
}

/**
 * Section 1 — where we are: week label, the 7-day strip sitting directly on the paper, and a
 * single row of mono text actions instead of three outlined buttons.
 */
@Composable
internal fun TrainWeekSection(
    week: PlanWeek,
    weekIndex: Int,
    weekCount: Int,
    day: PlanDay,
    dark: Boolean,
    store: PaceStore,
    profile: Profile,
    todayIso: String,
    onSelectIso: (String) -> Unit,
    onSelectWeek: (Int) -> Unit
) {
    val c = MiuixTheme.colorScheme
    val upcoming = todayIso < profile.startDate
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
                "${profile.goalDayTitle} ${profile.goalDate}", color = c.onBackgroundVariant,
                style = PaceT.Meta, maxLines = 1
            )
        }
        if (week.note.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(week.note, color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(10.dp))
        PaceWeekStrip(week, day.iso, store, dark, onSelectIso, todayIso)
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PaceTextAction("‹ 上一周", dark, Modifier.weight(1f), enabled = weekIndex > 0, align = Alignment.CenterStart) {
                onSelectWeek(weekIndex - 1)
            }
            PaceTextAction(if (upcoming) "首日" else "今天", dark, Modifier.weight(1f), align = Alignment.Center) {
                onSelectIso(if (upcoming) profile.startDate else todayIso)
            }
            PaceTextAction("下一周 ›", dark, Modifier.weight(1f), enabled = weekIndex < weekCount - 1, align = Alignment.CenterEnd) {
                onSelectWeek(weekIndex + 1)
            }
        }
        var adjustOpen by rememberSaveable(week.start) { mutableStateOf(false) }
        PaceTextAction(if (adjustOpen) "收起本周调整" else "调整本周", dark) { adjustOpen = !adjustOpen }
        PaceReveal(adjustOpen) {
            WeekAdjustPanel(week, dark, store, profile)
        }
    }
}

/** Week-scoped adjustments: move the long / quality day inside this week and scale its volume. */
@Composable
private fun WeekAdjustPanel(week: PlanWeek, dark: Boolean, store: PaceStore, profile: Profile) {
    val c = MiuixTheme.colorScheme
    val train = profile.trainDays.filter { it in 0..6 }.toSet()
    if (train.isEmpty()) return
    val choices = weekChoices(train, profile.longDay, profile.qualityDay)
    val edit = store.weekEdit(week.start)
    val longDay = edit?.optInt("longDay", choices.long ?: -1)?.takeIf { it in train } ?: (choices.long ?: -1)
    val qualityDay = edit?.optInt("qualityDay", choices.quality ?: -1)?.takeIf { it in train && it != longDay }
        ?: weekChoices(train, longDay, choices.quality ?: -1).quality ?: -1
    val scale = edit?.optDouble("scale", 1.0)?.takeIf { it.isFinite() } ?: 1.0
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        PaceWeekdayPicker("本周长课日", setOfNotNull(longDay.takeIf { it in 0..6 }), train, select = { i ->
            store.setWeekEdit(week.start, i, if (i == qualityDay) null else qualityDay, scale)
        })
        PaceWeekdayPicker("本周质量课日", setOfNotNull(qualityDay.takeIf { it in 0..6 }), train - setOfNotNull(longDay), select = { i ->
            store.setWeekEdit(week.start, longDay, i, scale)
        })
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("本周时长", color = c.onBackgroundVariant, style = PaceT.Meta, modifier = Modifier.weight(1f))
            if (edit != null) PaceTextAction("恢复默认", dark) { store.clearWeekEdit(week.start) }
        }
        Spacer(Modifier.height(8.dp))
        PaceSegmentedChoice(
            options = listOf("1.0" to "100%", "0.85" to "85%", "0.7" to "70%"),
            selected = when {
                scale >= 0.95 -> "1.0"
                scale >= 0.8 -> "0.85"
                else -> "0.7"
            },
            onSelect = { key -> store.setWeekEdit(week.start, longDay.takeIf { it in 0..6 }, qualityDay.takeIf { it in 0..6 }, key.toDouble()) }
        )
        PaceFormNote("只影响这一周：可把长课日 / 质量课日挪到本周其它可训练日，或按 85% / 70% 缩放有氧与阈值时长。", dark)
    }
}

/**
 * Section 2 — the day's single task. One filled action (mark done); "修改" lives as the section's
 * text action, recovery and watch sync are mono text actions under the copy.
 */
@Composable
internal fun TrainDaySection(
    day: PlanDay,
    dark: Boolean,
    done: Boolean,
    connected: Boolean,
    pushing: Boolean,
    todayIso: String,
    profile: Profile,
    onDone: () -> Unit,
    onOpenOverride: () -> Unit,
    onOpenDaily: () -> Unit,
    onPushWorkout: () -> Unit,
    onRevertDay: () -> Unit = {}
) {
    val c = MiuixTheme.colorScheme
    val explanation = if (day.adjustedManual) day.dynReasons.joinToString("；") else day.dynDetail
    val canPush = connected && todayIso < profile.goalDate && day.items.any { it.type != "rest" }
    val pushLabel = when {
        pushing -> "正在同步…"
        day.adjustedManual -> "同步调整后的课"
        else -> "同步到手表"
    }
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("TODAY", PaceDotGlyph.Calendar, dark, right = "修改", onRight = onOpenOverride)
        Spacer(Modifier.height(16.dp))
        Text(
            day.iso + " · 周" + day.dow + when {
                day.origin == "user" -> " · 手动修改"
                day.origin == "ai" -> " · AI 调整"
                day.manualTitle != null -> " · 手动安排"
                else -> ""
            },
            color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                day.calendarTitle, color = PaceN.display(dark), style = PaceT.HeroTitle,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(12.dp))
            TrainStatusBadge(day.dynStatus, dark)
        }
        if (day.adjustedManual) {
            Spacer(Modifier.height(10.dp))
            Text(
                day.rawItems.joinToString(" + ") { it.title.replace("min", " 分钟") } + " · 暂缓",
                color = c.onBackgroundVariant, style = PaceT.Meta
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "当前执行 · " + day.items.joinToString(" + ") { it.title.replace("min", " 分钟") },
                color = PaceN.display(dark), style = PaceT.Body15
            )
        }
        if (explanation.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(explanation, color = c.onBackgroundVariant, style = PaceT.Body15)
        }
        Spacer(Modifier.height(18.dp))
        PaceButton(
            if (done) "已完成" else "标记完成",
            Modifier.fillMaxWidth().pacePop(done, .085f), filled = !done
        ) { onDone() }
        Spacer(Modifier.height(2.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PaceTextAction("恢复记录", dark) { onOpenDaily() }
            if (canPush) {
                Spacer(Modifier.width(18.dp))
                PaceTextAction(pushLabel, dark, enabled = !pushing) { onPushWorkout() }
            }
            if (day.origin != null || day.manualTitle != null) {
                Spacer(Modifier.width(18.dp))
                PaceTextAction("还原默认", dark) { onRevertDay() }
            }
        }
    }
}

/**
 * ACTUAL — today's (or the selected day's) recorded activities. The user links one activity to the
 * session by hand, then may ask the AI coach to judge how completely the session was done.
 */
@Composable
internal fun TrainActualSection(
    day: PlanDay,
    dark: Boolean,
    activities: List<JSONObject>,
    linked: JSONObject?,
    review: JSONObject?,
    reviewing: Boolean,
    aiReady: Boolean,
    onLink: (String?) -> Unit,
    onReview: () -> Unit,
    onOpenActivity: (JSONObject) -> Unit
) {
    val c = MiuixTheme.colorScheme
    val linkedId = linked?.optString("id", "").orEmpty()
    fun meta(a: JSONObject): String {
        val parts = mutableListOf<String>()
        val dur = a.optDouble("durationSec", 0.0); if (dur > 0) parts += v4FmtDuration(dur)
        val dist = a.optDouble("distanceM", 0.0); if (dist > 0) parts += v4FmtDist(dist)
        val hr = a.optDouble("avgHR", 0.0); if (hr > 0) parts += "均心 ${hr.toInt()}"
        return parts.joinToString(" · ")
    }
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader(
            "ACTUAL", PaceDotGlyph.Run, dark,
            right = review?.optString("verdict", "")?.takeIf { it.isNotBlank() }
        )
        Spacer(Modifier.height(12.dp))
        if (activities.isEmpty()) {
            Text("这一天还没有活动记录。同步佳明或导入活动文件后可关联到当天课表。", color = c.onBackgroundVariant, style = PaceT.Meta)
            return@Column
        }
        activities.forEachIndexed { index, act ->
            val id = act.optString("id", "")
            val isLinked = id.isNotEmpty() && id == linkedId
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        act.optString("name", act.optString("typeKey", "活动")), color = PaceN.display(dark),
                        style = PaceT.ItemTitle, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(meta(act), color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(10.dp))
                if (isLinked) Text("已关联", color = PaceN.display(dark), style = PaceT.Meta, maxLines = 1)
                else PaceTextAction("关联", dark, align = Alignment.CenterEnd) { onLink(id) }
            }
            if (index < activities.lastIndex) PaceHairline(dark)
        }
        if (linked != null) {
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PaceTextAction("查看活动详情", dark) { onOpenActivity(linked) }
                if (linkedId.isNotEmpty()) {
                    Spacer(Modifier.width(18.dp))
                    PaceTextAction("取消关联", dark) { onLink(null) }
                }
            }
            Spacer(Modifier.height(4.dp))
            PaceTextAction(
                if (reviewing) "AI 评判中…" else "AI 评判完成情况",
                dark, enabled = !reviewing && aiReady
            ) { onReview() }
            if (!aiReady) PaceFormNote("配置 AI 教练 API Key 后可让 AI 评判这份课表的完成情况。", dark)
            if (review != null) {
                Spacer(Modifier.height(8.dp))
                PaceHairline(dark)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "AI 评判 · " + review.optString("verdict", "—"), color = PaceN.display(dark),
                        style = PaceT.ItemTitle, modifier = Modifier.weight(1f)
                    )
                    val score = review.optInt("score", -1)
                    if (score in 0..100) Text("$score", color = PaceN.display(dark), style = PaceT.Value15)
                }
                val comment = review.optString("comment", "")
                if (comment.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    PaceMarkdownText(comment, dark, color = c.onBackgroundVariant)
                }
            }
        }
    }
}

/**
 * Section 3 — session detail: one block per course item, no card, hairline between items.
 * Segments and strength sets are numbered in mono instead of sitting in tinted circles.
 */
@Composable
internal fun TrainSessionSection(day: PlanDay, profile: Profile, dark: Boolean) {
    val c = MiuixTheme.colorScheme
    val courses = if (day.isRestDay && day.items.all { it.note.isBlank() }) emptyList() else day.items
    val icon = courses.firstOrNull()?.let { v4ActivityDot(it.type) } ?: PaceDotGlyph.Moon
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("SESSION", icon, dark, right = if (courses.size > 1) "共 ${courses.size} 项" else null)
        if (courses.isEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("休息日 · 今日无训练安排", color = c.onBackgroundVariant, style = PaceT.Body15)
        } else {
            Spacer(Modifier.height(2.dp))
            courses.forEachIndexed { index, item ->
                if (index > 0) PaceHairline(dark)
                TrainItemBlock(item, profile, dark)
            }
        }
        if (day.adjustedManual) {
            Spacer(Modifier.height(4.dp))
            var expanded by rememberSaveable(day.iso, day.rawItems) { mutableStateOf(false) }
            Row(
                Modifier.fillMaxWidth().foldTap("暂缓的原课表", expanded) { expanded = !expanded }
                    .heightIn(min = 46.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("暂缓的原课表", color = c.onBackgroundVariant, style = PaceT.Meta, modifier = Modifier.weight(1f))
                FoldIndicator(expanded)
            }
            PaceReveal(expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "仅供查看，当前不会同步这组分段。", color = c.onBackgroundVariant, style = PaceT.Meta,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    day.rawItems.forEach { raw ->
                        TrainItemBlock(raw, profile, dark, showAll = true)
                        PaceHairline(dark)
                    }
                }
            }
        }
    }
}

/** One course item: 36dp dot badge, 15sp medium title, mono meta, optional fold. Never a card. */
@Composable
private fun TrainItemBlock(item: PlanItem, profile: Profile, dark: Boolean, showAll: Boolean = false) {
    val c = MiuixTheme.colorScheme
    val canFold = item.segs.isNotEmpty() || item.list.isNotEmpty()
    var open by rememberSaveable(item.title) { mutableStateOf(showAll || item.segs.size + item.list.size <= 6) }
    val heading = if (canFold) Modifier.foldTap(item.title, open) { open = !open } else Modifier
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().then(heading).padding(top = 14.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PaceSportBadge(item.type, dark)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.title.replace("min", " 分钟"), color = PaceN.display(dark), style = PaceT.ItemTitle,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                if (canFold) {
                    val totalSec = item.segs.sumOf { it.seconds }
                    val duration = if (totalSec % 60 == 0) "${totalSec / 60} 分钟" else raceClock(totalSec)
                    val caption = when {
                        item.segs.isEmpty() -> "${item.list.size} 个动作"
                        duration in item.title.replace("min", " 分钟") -> "共 ${item.segs.size} 段"
                        else -> "共 ${item.segs.size} 段 · $duration"
                    }
                    Text(
                        caption, color = c.onBackgroundVariant, style = PaceT.Meta,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
            if (canFold) {
                Spacer(Modifier.width(10.dp))
                FoldIndicator(open)
            }
        }
        if (item.type == "running" && !showAll) {
            val main = item.mainStep()
            main?.trainingTarget(profile)?.let { target ->
                Text(
                    target, color = PaceN.display(dark), style = PaceT.Value15,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
            val hint = when {
                item.paceSource != null -> "配速估算 · ${item.paceSource}"
                main != null -> "暂无配速参考 · 以心率与体感为准"
                else -> null
            }
            if (hint != null) {
                Text(
                    hint, color = c.onBackgroundVariant, style = PaceT.Meta,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp)
                )
            }
        }
        if (item.note.isNotEmpty()) {
            Text(
                item.note, color = c.onBackgroundVariant, style = PaceT.BodySmall,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        if (canFold) PaceReveal(open) {
            Spacer(Modifier.height(10.dp))
            item.segs.forEachIndexed { index, sg ->
                TrainSegRow(sg, index, item, profile, dark, last = index == item.segs.lastIndex && item.list.isEmpty())
            }
            item.list.forEachIndexed { index, si ->
                TrainStrengthRow(si, index, dark, last = index == item.list.lastIndex)
            }
            if (item.segs.size + item.list.size > 6) {
                Box(
                    Modifier.fillMaxWidth().foldTap(item.title, true) { open = false }.heightIn(min = 44.dp),
                    contentAlignment = Alignment.Center
                ) { FoldIndicator(true) }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun TrainSegRow(sg: Seg, index: Int, item: PlanItem, profile: Profile, dark: Boolean, last: Boolean) {
    val c = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                (index + 1).toString().padStart(2, '0'), color = PaceN.muted(dark), style = PaceT.Meta,
                modifier = Modifier.width(26.dp)
            )
            Column(Modifier.weight(1f)) {
                Text(
                    sg.label, color = c.onBackground, style = PaceT.Body15,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                sg.suggestedPace?.let {
                    Text(
                        "$it/km", color = PaceN.display(dark), style = PaceT.Value15,
                        maxLines = 1, modifier = Modifier.padding(top = 2.dp)
                    )
                }
                if (item.type == "elliptical" && sg.res != "—" && sg.res != "–") {
                    Text(
                        "阻力 ${sg.res} · 坡度 ${sg.inc} · ${sg.rpm} rpm",
                        color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    if (sg.seconds % 60 == 0) "${sg.seconds / 60} 分钟" else raceClock(sg.seconds),
                    color = c.onBackground, style = PaceT.Value15, maxLines = 1
                )
                val hr = PlanEngine.hrText(profile, sg.zone)
                if (item.type == "running" && sg.zone == "rec") {
                    Text(
                        "放松慢跑", color = c.onBackgroundVariant, style = PaceT.Meta,
                        maxLines = 1, modifier = Modifier.padding(top = 2.dp)
                    )
                } else if (hr != "—" && !(item.type == "test" && sg.zone == "run")) {
                    Text(
                        "$hr bpm", color = c.onBackgroundVariant, style = PaceT.Meta,
                        maxLines = 1, modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
        if (!last) PaceHairline(dark)
    }
}

@Composable
private fun TrainStrengthRow(si: StrengthItem, index: Int, dark: Boolean, last: Boolean) {
    val c = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.Top) {
            Text(
                (index + 1).toString().padStart(2, '0'), color = PaceN.muted(dark), style = PaceT.Meta,
                modifier = Modifier.width(26.dp).padding(top = 3.dp)
            )
            Column(Modifier.weight(1f)) {
                Text(
                    si.name, color = c.onBackground, style = PaceT.Body15,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                if (si.detail.isNotBlank()) {
                    Text(
                        si.detail, color = c.onBackgroundVariant, style = PaceT.Meta,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
        if (!last) PaceHairline(dark)
    }
}

/** Boundary days (before the plan, race day, after the plan): one primary action, one text action. */
@Composable
internal fun TrainBoundarySection(day: PlanDay, dark: Boolean, onDaily: () -> Unit, onProfile: () -> Unit) {
    val c = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("PLAN", PaceDotGlyph.Calendar, dark)
        Spacer(Modifier.height(16.dp))
        Text(day.iso + " · 周" + day.dow, color = c.onBackgroundVariant, style = PaceT.Meta)
        Spacer(Modifier.height(8.dp))
        Text(
            day.role, color = PaceN.display(dark), style = PaceT.HeroTitle,
            maxLines = 2, overflow = TextOverflow.Ellipsis
        )
        if (day.dynStatus in setOf("red", "amber")) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TrainStatusBadge(day.dynStatus, dark)
                Spacer(Modifier.width(10.dp))
                Text(
                    day.dynReasons.joinToString("；"), color = c.onBackgroundVariant, style = PaceT.BodySmall,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        if (day.dynDetail.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(day.dynDetail, color = c.onBackgroundVariant, style = PaceT.Body15)
        }
        Spacer(Modifier.height(18.dp))
        PaceButton("设置目标", Modifier.fillMaxWidth()) { onProfile() }
        Spacer(Modifier.height(2.dp))
        PaceTextAction("恢复记录", dark) { onDaily() }
    }
}
