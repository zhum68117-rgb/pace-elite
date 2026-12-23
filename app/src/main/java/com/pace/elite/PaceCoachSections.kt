package com.pace.elite

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Coach page: briefing ↔ conversation.
 * Briefing shows only Today advice + Training status; sending a message replaces it with the
 * conversation thread. The composer stays docked above the tab bar in both states.
 */

internal data class CoachChatMessage(val role: String, val text: String)

@Composable
internal fun CoachBriefingHeader(
    dark: Boolean,
    historyCount: Int,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = MiuixTheme.colorScheme
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        CoachAvatar(dark, Modifier.size(32.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("AI 教练", color = PaceN.display(dark), style = PaceT.ItemTitle)
            Text("今日简报", color = c.onBackgroundVariant, style = PaceT.Meta)
        }
        if (historyCount > 0) {
            Box(
                Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 44.dp)
                    .elasticPress(depth = .03f).clip(RoundedCornerShape(PaceN.ControlRadius))
                    .clickable(role = Role.Button, onClick = onOpenHistory).padding(horizontal = 4.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Text("历史对话 $historyCount", color = PaceN.display(dark), style = PaceT.Meta, maxLines = 1)
            }
        }
    }
}

@Composable
private fun CoachAvatar(dark: Boolean, modifier: Modifier = Modifier) {
    val shape = CircleShape
    Box(
        modifier.clip(shape).background(PaceN.surface(dark)).border(1.dp, PaceN.borderVisible(dark), shape),
        contentAlignment = Alignment.Center
    ) {
        PaceDotIcon(PaceDotGlyph.Star, PaceN.display(dark), Modifier.size(17.dp))
    }
}

@Composable
private fun CoachStatCell(label: String, value: String, dark: Boolean, modifier: Modifier = Modifier) {
    val c = MiuixTheme.colorScheme
    Column(modifier) {
        Text(label, color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1)
        Spacer(Modifier.height(5.dp))
        Text(
            value, color = PaceN.display(dark), style = PaceT.Value15,
            maxLines = 2, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun CoachTodaySection(
    store: PaceStore,
    dark: Boolean,
    profile: Profile,
    today: PlanDay,
    rec: JSONObject?,
    status: String,
    coachDesc: String,
    aiSummary: String?,
    currentWeek: PlanWeek?,
    doneDays: Int,
    onRecovery: () -> Unit,
    onOpenTraining: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    val done = !today.isNotice && store.done(today.iso)
    val resting = today.isRestDay
    val headline = when {
        status == "red" -> "恢复优先"
        today.isNotice -> today.role
        resting -> "今天是休息日"
        status == "green" -> "恢复正常"
        status == "amber" -> "降低强度"
        else -> "先记录恢复数据"
    }
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("TODAY", PaceDotGlyph.Heart, dark, right = "记录恢复", onRight = onRecovery)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            if (status == "red" || status == "amber") {
                PaceDotIcon(
                    PaceDotGlyph.Alert,
                    if (status == "red") PaceN.accentText(dark) else PaceN.Warning,
                    Modifier.size(20.dp).padding(top = 2.dp)
                )
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    headline,
                    color = if (status == "red") PaceN.accentText(dark) else PaceN.display(dark),
                    style = PaceT.HeroTitle, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                if (!aiSummary.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    PaceMarkdownText(aiSummary, dark, color = c.onBackground)
                } else if (coachDesc.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(coachDesc, color = c.onBackgroundVariant, style = PaceT.Body15)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        PaceHairline(dark)
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().elasticPress(depth = .02f).clip(RoundedCornerShape(PaceN.ControlRadius))
                .clickable(role = Role.Button, onClick = onRecovery).padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            listOf("hrv" to profile.baseHrv, "rhr" to profile.baseRhr).forEach { (key, base) ->
                val isHrv = key == "hrv"
                val reading = TrainingSafety.metric(rec, key)?.roundToInt()
                val diff = if (reading != null && base > 0) reading - base else null
                val value = reading?.let { if (isHrv) "$it ms" else "$it bpm" } ?: "未记录"
                val manual = rec?.optJSONObject("_manual")?.optBoolean(key) == true
                Column(Modifier.weight(1f)) {
                    Text(
                        (if (isHrv) "HRV" else "静息心率") + if (manual) " · 手填" else "",
                        color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(value, color = PaceN.display(dark), style = PaceT.Value15, maxLines = 1)
                    Spacer(Modifier.height(3.dp))
                    val change = when {
                        diff == null -> ""
                        diff > 0 -> " · +$diff"
                        diff < 0 -> " · $diff"
                        else -> " · 持平"
                    }
                    Text(
                        if (base > 0) "个人基准 $base$change" else "未设基准",
                        color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        PaceHairline(dark)
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (today.isNotice) PaceDotIcon(PaceDotGlyph.Calendar, c.onBackground, Modifier.size(28.dp))
            else PaceSportBadge(today.items.firstOrNull()?.type, dark)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (today.isNotice) "${profile.goal} · ${profile.goalDate}"
                    else if (today.adjustedManual) "${today.calendarTitle}暂缓 · ${today.role}" else today.role,
                    color = PaceN.display(dark), style = PaceT.ItemTitle,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (!today.isNotice && !resting && today.workoutDescription != today.role) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        today.workoutDescription, color = c.onBackgroundVariant, style = PaceT.Body15,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            V4Button(
                when {
                    today.isNotice -> if (store.profile().planDates()?.goal?.toString().orEmpty() < today.iso) "设置目标" else "查看计划"
                    done -> "已完成"
                    resting -> "查看安排"
                    else -> "去训练"
                },
                compact = true, primary = !done, dark = dark,
                signal = !done && !resting && !today.isNotice && status != "red",
                dot = if (!done && !resting && !today.isNotice) PaceDotGlyph.Play else null,
                onClick = onOpenTraining
            )
        }
        dayTrainingTarget(today, profile)?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = c.onBackground, style = PaceT.Value15)
        }
        if (currentWeek != null && !today.isNotice) {
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("本周已完成 $doneDays 天", color = c.onBackgroundVariant, style = PaceT.Meta)
                Spacer(Modifier.width(16.dp))
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    currentWeek.days.forEach { d ->
                        val dayDone = !d.isNotice && store.done(d.iso)
                        Box(
                            Modifier.weight(1f).height(4.dp)
                                .background(if (dayDone) PaceN.display(dark) else PaceN.border(dark))
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CoachTrainingSection(
    dark: Boolean,
    m: V4TrainingSummary,
    onOpenTrainingStatus: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("TRAINING", PaceDotGlyph.TrainingLoad, dark)
        Spacer(Modifier.height(20.dp))
        Column(
            Modifier.fillMaxWidth().elasticPress(depth = .018f).clip(RoundedCornerShape(PaceN.ControlRadius))
                .clickable(role = Role.Button, onClick = onOpenTrainingStatus).padding(vertical = 4.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("训练状态", color = PaceN.display(dark), style = PaceT.ItemTitle, modifier = Modifier.weight(1f))
                Text("查看详情", color = PaceN.display(dark), style = PaceT.Meta)
                Spacer(Modifier.width(8.dp))
                PaceChevron(c.onBackgroundVariant)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                if (m.tone == "red" || m.tone == "amber") {
                    PaceDotIcon(
                        PaceDotGlyph.Alert,
                        if (m.tone == "red") PaceN.accentText(dark) else PaceN.Warning,
                        Modifier.size(16.dp).padding(top = 2.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        m.label,
                        color = if (m.tone == "red") PaceN.accentText(dark) else c.onBackground,
                        style = PaceT.Body15
                    )
                    if (m.tone != "none" && m.desc.isNotBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(m.desc, color = c.onBackgroundVariant, style = PaceT.Meta)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            PaceHairline(dark)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                CoachStatCell("近期负荷", if (m.acute == null) "—" else v4NumText(m.acute), dark, Modifier.weight(1f))
                CoachStatCell(
                    "训练重点",
                    m.focus?.let { if (m.focusCached) "${it.title}（缓存）" else it.title } ?: "待同步",
                    dark, Modifier.weight(1.25f)
                )
                CoachStatCell("摄氧量", if (m.vo2 == null) "—" else v4NumText(m.vo2, 0), dark, Modifier.weight(0.9f))
            }
        }
    }
}

@Composable
internal fun CoachChatTopBar(
    dark: Boolean,
    onBackToBriefing: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = MiuixTheme.colorScheme
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 44.dp)
                .elasticPress(depth = .03f).clip(RoundedCornerShape(PaceN.ControlRadius))
                .clickable(role = Role.Button, onClick = onBackToBriefing).padding(horizontal = 4.dp, vertical = 6.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(8.dp, 14.dp)) {
                    val stroke = 1.5.dp.toPx()
                    drawLine(c.onBackground, Offset(size.width * .75f, size.height * .18f), Offset(size.width * .25f, size.height * .50f), stroke, StrokeCap.Round)
                    drawLine(c.onBackground, Offset(size.width * .25f, size.height * .50f), Offset(size.width * .75f, size.height * .82f), stroke, StrokeCap.Round)
                }
                Spacer(Modifier.width(7.dp))
                Text("今日简报", color = PaceN.display(dark), style = PaceT.Meta)
            }
        }
        Spacer(Modifier.weight(1f))
        Text("AI 对话", color = c.onBackgroundVariant, style = PaceT.Meta)
    }
}

@Composable
internal fun CoachChatThread(
    messages: List<CoachChatMessage>,
    sending: Boolean,
    error: String?,
    dark: Boolean,
    onOpenAi: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = MiuixTheme.colorScheme
    val state = rememberLazyListState()
    val total = messages.size + (if (sending) 1 else 0) + (if (!error.isNullOrBlank()) 1 else 0)
    LaunchedEffect(total) {
        if (total > 0) state.animateScrollToItem(total - 1)
    }
    LazyColumn(
        state = state,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (total == 0) {
            item(key = "empty") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    CoachAvatar(dark, Modifier.size(28.dp))
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 14.dp, bottomStart = 14.dp, bottomEnd = 14.dp))
                            .background(PaceN.raised(dark)).padding(12.dp)
                    ) {
                        Text("问教练任何训练、恢复或课表问题。", color = c.onBackgroundVariant, style = PaceT.Body15)
                    }
                }
            }
        }
        itemsIndexed(messages, key = { index, _ -> index }) { _, message ->
            CoachMessageBubble(message, dark)
        }
        if (sending) {
            item(key = "typing") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    CoachAvatar(dark, Modifier.size(28.dp))
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(topStart = 4.dp, topEnd = 14.dp, bottomStart = 14.dp, bottomEnd = 14.dp))
                            .background(PaceN.raised(dark)).padding(horizontal = 14.dp, vertical = 12.dp)
                    ) { TypingDots(dark) }
                }
            }
        }
        if (!error.isNullOrBlank()) {
            item(key = "error") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    CoachAvatar(dark, Modifier.size(28.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 14.dp, bottomStart = 14.dp, bottomEnd = 14.dp))
                            .background(PaceN.raised(dark)).padding(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.Top) {
                            PaceDotIcon(PaceDotGlyph.Alert, PaceN.accentText(dark), Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(error, color = PaceN.accentText(dark), style = PaceT.Body15, modifier = Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "打开 AI 配置", color = PaceN.display(dark), style = PaceT.Meta,
                            modifier = Modifier.elasticPress(depth = .03f).clip(RoundedCornerShape(PaceN.ControlRadius))
                                .clickable(role = Role.Button, onClick = onOpenAi).padding(horizontal = 4.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CoachMessageBubble(message: CoachChatMessage, dark: Boolean) {
    val c = MiuixTheme.colorScheme
    if (message.role == "user") {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Box(
                Modifier.widthIn(max = 280.dp)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp))
                    .background(PaceN.display(dark)).padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(message.text, color = PaceN.bg(dark), style = PaceT.Body15)
            }
        }
    } else {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            CoachAvatar(dark, Modifier.size(28.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("AI 教练", color = c.onBackgroundVariant, style = PaceT.Meta)
                Spacer(Modifier.height(5.dp))
                Box(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 14.dp, bottomStart = 14.dp, bottomEnd = 14.dp))
                        .background(PaceN.raised(dark)).padding(12.dp)
                ) {
                    PaceMarkdownText(message.text, dark, color = c.onBackground)
                }
            }
        }
    }
}

@Composable
private fun TypingDots(dark: Boolean) {
    val phase by rememberInfiniteTransition(label = "Coach typing").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "Coach typing phase"
    )
    Canvas(Modifier.size(32.dp, 12.dp)) {
        val radius = 2.2.dp.toPx()
        val y = size.height / 2f
        val color = PaceN.display(dark)
        for (i in 0 until 3) {
            val wave = 0.55f + 0.45f * ((sin((phase + i * .22f) * 2f * PI).toFloat() + 1f) / 2f)
            drawCircle(color.copy(alpha = wave.coerceIn(.25f, 1f)), radius, Offset(size.width * (i + 1) / 4f, y))
        }
    }
}

@Composable
internal fun CoachComposer(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    sending: Boolean,
    dark: Boolean,
    modifier: Modifier = Modifier
) {
    val c = MiuixTheme.colorScheme
    val canSend = value.isNotBlank() && !sending
    val shape = RoundedCornerShape(PaceN.ControlRadius)
    Column(modifier.fillMaxWidth().background(PaceN.bg(dark))) {
        PaceHairline(dark)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = !sending,
                textStyle = PaceT.Body15.copy(color = c.onBackground),
                cursorBrush = SolidColor(PaceN.display(dark)),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
                maxLines = 4,
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp)
                    .clip(shape).background(PaceN.surface(dark)).border(1.dp, PaceN.borderVisible(dark), shape)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) Text("问教练…", color = c.onBackgroundVariant, style = PaceT.Body15)
                        inner()
                    }
                }
            )
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(44.dp).clip(CircleShape)
                    .background(if (canSend) PaceN.display(dark) else PaceN.raised(dark))
                    .then(
                        if (canSend) Modifier.elasticPress(depth = .04f).clickable(role = Role.Button, onClick = onSend)
                        else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.size(18.dp)) {
                    val color = if (canSend) PaceN.bg(dark) else PaceN.disabled(dark)
                    val stroke = 1.8.dp.toPx()
                    drawLine(color, Offset(size.width * .5f, size.height * .82f), Offset(size.width * .5f, size.height * .18f), stroke, StrokeCap.Round)
                    drawLine(color, Offset(size.width * .24f, size.height * .45f), Offset(size.width * .5f, size.height * .18f), stroke, StrokeCap.Round)
                    drawLine(color, Offset(size.width * .76f, size.height * .45f), Offset(size.width * .5f, size.height * .18f), stroke, StrokeCap.Round)
                }
            }
        }
    }
}
