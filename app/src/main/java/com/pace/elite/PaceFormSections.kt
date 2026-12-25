package com.pace.elite

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Shared form atoms and the Profile / Onboarding / Template / HR-zone sections,
 * rebuilt as Screen → Section → Item/Atom. No cards: a field is a mono label and a
 * 1px rule that inverts on focus; hierarchy comes from spacing, hairlines and type only.
 */

@Composable
internal fun PaceFormField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    placeholder: String = ""
) {
    val c = MiuixTheme.colorScheme
    val dark = c.onBackground.luminance() > .5f
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val line by animateColorAsState(
        if (focused) PaceN.display(dark) else PaceN.borderVisible(dark), tween(160), label = "Form field line"
    )
    Column(modifier.padding(vertical = 6.dp)) {
        Text(
            label.uppercase(),
            color = if (focused) PaceN.display(dark) else c.onBackgroundVariant,
            style = PaceT.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().defaultMinSize(minHeight = 30.dp), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty() && placeholder.isNotEmpty()) {
                Text(
                    placeholder, color = c.onBackgroundVariant.copy(alpha = .55f),
                    style = PaceT.Body15, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = singleLine,
                interactionSource = interaction,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                visualTransformation = if (keyboardType == KeyboardType.Password) PasswordVisualTransformation()
                    else VisualTransformation.None,
                textStyle = TextStyle(color = c.onBackground, fontFamily = SpaceMono, fontSize = 15.sp, lineHeight = 22.sp),
                cursorBrush = SolidColor(PaceN.display(dark)),
                modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp)
            )
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(line))
    }
}

/** One-line form note: normal guidance in mono meta, problems get an alert glyph and signal ink. */
@Composable
internal fun PaceFormNote(
    text: String,
    dark: Boolean,
    modifier: Modifier = Modifier,
    alert: Boolean = false
) {
    if (text.isBlank()) return
    val c = MiuixTheme.colorScheme
    Row(modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
        if (alert) {
            PaceDotIcon(PaceDotGlyph.Alert, PaceN.accentText(dark), Modifier.size(14.dp).padding(top = 2.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(
            text,
            color = if (alert) PaceN.accentText(dark) else c.onBackgroundVariant,
            style = PaceT.Meta.copy(lineHeight = 17.sp),
            modifier = Modifier.weight(1f)
        )
    }
}

/** Inline checkbox: a 1px square that inverts to ink when checked. */
@Composable
internal fun PaceCheckSquare(checked: Boolean, dark: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        modifier.size(18.dp).clip(shape)
            .background(if (checked) PaceN.display(dark) else Color.Transparent)
            .border(1.dp, if (checked) PaceN.display(dark) else PaceN.borderVisible(dark), shape),
        contentAlignment = Alignment.Center
    ) {
        if (checked) PaceDotIcon(PaceDotGlyph.Check, PaceN.bg(dark), Modifier.size(12.dp))
    }
}

/** Seven-day picker: mono weekday cells, 1px frames, ink fill for the active days. */
@Composable
internal fun PaceWeekdayPicker(
    title: String,
    active: Set<Int>,
    available: Set<Int>,
    select: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = MiuixTheme.colorScheme
    val dark = c.onBackground.luminance() > .5f
    val haptics = LocalPaceHaptics.current
    Column(modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(title.uppercase(), color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("一", "二", "三", "四", "五", "六", "日").forEachIndexed { index, label ->
                val on = index in active
                val enabled = index in available
                val shape = RoundedCornerShape(PaceN.ControlRadius)
                val fill by animateColorAsState(if (on) PaceN.display(dark) else Color.Transparent, tween(160), label = "Weekday fill")
                Box(
                    Modifier.weight(1f).height(40.dp).elasticPress(enabled, .03f)
                        .clip(shape).background(fill)
                        .border(1.dp, if (on) PaceN.display(dark) else if (enabled) PaceN.borderVisible(dark) else PaceN.border(dark), shape)
                        .semantics { contentDescription = "$title，周$label" }
                        .toggleable(value = on, enabled = enabled, role = Role.Checkbox) { haptics.toggle(!on); select(index) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        color = when { on -> PaceN.bg(dark); enabled -> c.onBackground; else -> PaceN.disabled(dark) },
                        style = PaceT.Value15,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncChangeItem(change: ProfileChange, selected: Boolean, dark: Boolean, toggle: (Boolean) -> Unit) {
    val c = MiuixTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .toggleable(value = selected, role = Role.Checkbox, onValueChange = toggle)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PaceCheckSquare(selected, dark)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                change.label, color = if (selected) c.onBackground else c.onBackgroundVariant,
                style = PaceT.Body15, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (change.detail.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(change.detail, color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(change.current.ifBlank { "—" }, color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1)
            Text(" → ", color = c.onBackgroundVariant, style = PaceT.Meta)
            Text(
                change.next, color = if (selected) PaceN.display(dark) else c.onBackgroundVariant,
                style = PaceT.Value15, maxLines = 1
            )
        }
    }
}

/**
 * Section 1 of Profile — the Garmin bridge. Status row, optional fill-in checklist, one secondary
 * button. Never a primary action: saving the form stays the only filled button on the screen.
 */
@Composable
internal fun ProfileSyncSection(
    dark: Boolean,
    connected: Boolean,
    lastSync: String,
    issue: String,
    syncing: Boolean,
    canFill: Boolean,
    changes: List<ProfileChange>,
    excluded: Set<String>,
    filled: Boolean,
    missing: List<String>,
    onToggle: (ProfileChange, Boolean) -> Unit,
    onFill: () -> Unit,
    onSync: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    val chosen = changes.filter { it.key !in excluded && it.current != it.next }
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("GARMIN", PaceDotGlyph.Sync, dark)
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Garmin Connect 中国区", color = c.onBackground, style = PaceT.Body15, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(
                    when {
                        syncing -> "正在读取资料和健康记录…"
                        !connected -> if (canFill) "未连接 · 显示上次记录" else "连接后可同步姓名、阈值心率和健康基准"
                        lastSync.isNotBlank() -> "已连接 · 上次同步 $lastSync"
                        else -> "已连接，可同步个人资料"
                    },
                    color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            PaceTextAction(
                if (syncing) "同步中…" else if (connected) "全部同步" else "连接佳明",
                dark, enabled = !syncing, align = Alignment.CenterEnd
            ) { onSync() }
        }
        PaceHairline(dark)
        if (issue.isNotBlank() && connected && !syncing) {
            PaceFormNote("上次同步未完整完成，下方可能包含缓存。$issue", dark, alert = true)
        }
        if (canFill) {
            Spacer(Modifier.height(10.dp))
            Text("可从佳明填入", color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1)
            if (changes.isEmpty()) {
                PaceFormNote("所选资料已与当前设置一致。", dark)
            } else {
                changes.forEachIndexed { index, change ->
                    SyncChangeItem(change, change.key !in excluded, dark) { include -> onToggle(change, include) }
                    if (index < changes.lastIndex) PaceHairline(dark)
                }
                Spacer(Modifier.height(6.dp))
                V4Button(
                    text = when {
                        chosen.isNotEmpty() -> "填入所选资料（${chosen.size} 项）"
                        changes.all { it.key in excluded } -> "请选择要填入的资料"
                        else -> "所选资料已一致"
                    },
                    modifier = Modifier.fillMaxWidth(),
                    primary = false,
                    enabled = !syncing && chosen.isNotEmpty(),
                    dark = dark
                ) { onFill() }
                if (filled) PaceFormNote("已填入表单，核对后请在页面底部保存。", dark)
            }
        }
        if (missing.isNotEmpty()) PaceFormNote("记录不足 · " + missing.joinToString("，"), dark)
        if (canFill || (connected && !syncing)) {
            PaceFormNote("基准取近 28 天的中位数，不含今天。每项至少 7 天有效记录，缺项保留原值。", dark)
        }
    }
}

/** Section 2 of Profile — identity: name, goal presets, target date, training mode, injury. */
@Composable
internal fun ProfileBasicsSection(
    dark: Boolean,
    name: String, goal: String, goalDate: String, mode: String, injury: String,
    onName: (String) -> Unit, onGoal: (String) -> Unit, onGoalDate: (String) -> Unit,
    onMode: (String) -> Unit, onInjury: (String) -> Unit
) {
    val c = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("PROFILE", PaceDotGlyph.User, dark)
        Spacer(Modifier.height(14.dp))
        PaceFormField("姓名", name, onName, placeholder = "你的名字")
        Spacer(Modifier.height(10.dp))
        Text("常用目标", color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1)
        Spacer(Modifier.height(8.dp))
        PaceSegmentedChoice(
            options = listOf("5km" to "5km", "10km" to "10km", "半马" to "半马", "全马" to "全马", "康复" to "康复"),
            selected = goal, onSelect = onGoal
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            PaceFormField("目标", goal, onGoal, Modifier.weight(1f), placeholder = "如：半马")
            PaceFormField("比赛 / 目标日期", goalDate, onGoalDate, Modifier.weight(1.15f), placeholder = "YYYY-MM-DD")
        }
        PaceFormNote("训练安排到目标日前一天，目标日单独标记。", dark)
        Spacer(Modifier.height(6.dp))
        Text("训练模式", color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1)
        Spacer(Modifier.height(8.dp))
        PaceSegmentedChoice(
            options = listOf("elliptical" to "低冲击训练", "runwalk" to "走跑交替", "running" to "跑步训练"),
            selected = mode, onSelect = onMode
        )
        Spacer(Modifier.height(12.dp))
        PaceFormField("伤情 / 阶段", injury, onInjury, placeholder = "如：膝外侧肌腱康复期")
    }
}

/** Section 3 of Profile — physiological baselines. A 2 × 2 grid of mono numeric fields. */
@Composable
internal fun ProfileBaselineSection(
    dark: Boolean,
    lthr: String, baseRhr: String, baseHrv: String, resBase: String,
    onLthr: (String) -> Unit, onBaseRhr: (String) -> Unit, onBaseHrv: (String) -> Unit, onResBase: (String) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("BASELINE", PaceDotGlyph.Heart, dark)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            PaceFormField("阈值心率 LTHR", lthr, onLthr, Modifier.weight(1f), KeyboardType.Number, placeholder = "bpm")
            PaceFormField("基准静息心率", baseRhr, onBaseRhr, Modifier.weight(1f), KeyboardType.Number, placeholder = "bpm")
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            PaceFormField("基准 HRV", baseHrv, onBaseHrv, Modifier.weight(1f), KeyboardType.Number, placeholder = "ms")
            PaceFormField("椭圆机基准阻力", resBase, onResBase, Modifier.weight(1f), KeyboardType.Number, placeholder = "0–30")
        }
    }
}

/** Section 4 of Profile — weekly rhythm. Weekday pickers plus a caller-supplied action tail. */
@Composable
internal fun ProfileScheduleSection(
    dark: Boolean,
    startDate: String,
    onStartDate: (String) -> Unit,
    trainDays: Set<Int>,
    choice: WeekChoices,
    onToggleDay: (Int) -> Unit,
    onLongDay: (Int) -> Unit,
    onQualityDay: (Int) -> Unit,
    hint: String,
    tail: @Composable ColumnScope.() -> Unit = {}
) {
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("SCHEDULE", PaceDotGlyph.Calendar, dark)
        Spacer(Modifier.height(14.dp))
        PaceFormField("计划开始日期", startDate, onStartDate, placeholder = "YYYY-MM-DD")
        Spacer(Modifier.height(4.dp))
        PaceWeekdayPicker("可训练日", trainDays, (0..6).toSet(), select = { onToggleDay(it) })
        PaceWeekdayPicker("长课日", setOfNotNull(choice.long), trainDays, select = { onLongDay(it) })
        PaceWeekdayPicker("质量课日", setOfNotNull(choice.quality), trainDays - setOfNotNull(choice.long), select = { onQualityDay(it) })
        if (hint.isNotBlank()) PaceFormNote(hint, dark)
        tail()
    }
}

/** Onboarding intro: brand mark, title, progress count and the 24-segment progress bar. */
@Composable
internal fun OnboardingIntroSection(dark: Boolean, completed: Int, total: Int) {
    val c = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PaceBrandMark(Modifier.size(44.dp), 10.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("PACE ELITE", color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1)
                Spacer(Modifier.height(2.dp))
                Text(
                    "完善个人资料", color = PaceN.display(dark),
                    style = PaceT.PageTitle.copy(fontSize = 26.sp, lineHeight = 30.sp), maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("没有预设值，请逐项填写。资料仅存本机。", color = c.onBackgroundVariant, style = PaceT.Body15)
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("资料完整度", color = c.onBackgroundVariant, style = PaceT.Meta, modifier = Modifier.weight(1f))
            Text("$completed / $total", color = PaceN.display(dark), style = PaceT.Value15, maxLines = 1)
        }
        Spacer(Modifier.height(8.dp))
        PaceProgressBar(completed.toFloat() / total.coerceAtLeast(1), Modifier.fillMaxWidth())
    }
}

/** Template section 1 — aerobic block durations. */
@Composable
internal fun TemplateAerobicSection(
    dark: Boolean,
    e1: String, e2: String, longMin: String, z3: String,
    onE1: (String) -> Unit, onE2: (String) -> Unit, onLongMin: (String) -> Unit, onZ3: (String) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("AEROBIC", PaceDotGlyph.Run, dark, right = "E1 $e1 · E2 $e2 MIN")
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            PaceFormField("E1 时长 min", e1, onE1, Modifier.weight(1f), KeyboardType.Number)
            PaceFormField("E2 时长 min", e2, onE2, Modifier.weight(1f), KeyboardType.Number)
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            PaceFormField("长课 min", longMin, onLongMin, Modifier.weight(1f), KeyboardType.Number)
            PaceFormField("长课 Z3 min", z3, onZ3, Modifier.weight(1f), KeyboardType.Number)
        }
    }
}

/** Template section 2 — threshold intervals. */
@Composable
internal fun TemplateIntervalSection(
    dark: Boolean,
    reps: String, work: String, rest: String,
    onReps: (String) -> Unit, onWork: (String) -> Unit, onRest: (String) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("THRESHOLD", PaceDotGlyph.Heart, dark, right = "$reps 组 · 每组 $work MIN")
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PaceFormField("阈值组数", reps, onReps, Modifier.weight(1f), KeyboardType.Number)
            PaceFormField("每组 min", work, onWork, Modifier.weight(1f), KeyboardType.Number)
            PaceFormField("休息 min", rest, onRest, Modifier.weight(1f), KeyboardType.Number)
        }
    }
}

/** Template section 3 — short pulses (15×1/1 by default): reps plus work / float minutes. */
@Composable
internal fun TemplatePulsesSection(
    dark: Boolean,
    reps: String, work: String, rest: String,
    onReps: (String) -> Unit, onWork: (String) -> Unit, onRest: (String) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("PULSES", PaceDotGlyph.Bolt, dark, right = "$reps 组 · $work/$rest MIN")
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PaceFormField("脉冲组数", reps, onReps, Modifier.weight(1f), KeyboardType.Number)
            PaceFormField("每组 min", work, onWork, Modifier.weight(1f), KeyboardType.Number)
            PaceFormField("浮休 min", rest, onRest, Modifier.weight(1f), KeyboardType.Number)
        }
    }
}

/** HR zones — the only content on the 心率区间 page: one hairline table. */
@Composable
internal fun HrZonesSection(profile: Profile, dark: Boolean) {
    val c = MiuixTheme.colorScheme
    val zones = listOf(
        Triple("warm", "热身 / Z1–Z2", "72–80%"),
        Triple("e1", "E1 轻松", "77–82%"),
        Triple("e2", "E2 有氧 / 长课", "83–87%"),
        Triple("z3", "Z3 节奏", "91–95%"),
        Triple("z4", "Z4 阈值", "96–99%"),
        Triple("z5", "Z5 冲刺", "100–106%"),
        Triple("rec", "恢复", "83–91%")
    )
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("ZONES", PaceDotGlyph.Zones, dark, right = "LTHR ${profile.lthr} BPM")
        Spacer(Modifier.height(8.dp))
        zones.forEachIndexed { index, (key, label, pct) ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(v4ZoneColor(index + 1, dark)))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(label, color = c.onBackground, style = PaceT.ItemTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(2.dp))
                    Text("$pct LTHR", color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1)
                }
                Spacer(Modifier.width(8.dp))
                Text("${PlanEngine.hrText(profile, key)} bpm", color = PaceN.display(dark), style = PaceT.Value15, maxLines = 1)
            }
            if (index < zones.lastIndex) PaceHairline(dark)
        }
    }
}
