package com.pace.elite

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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

internal data class CoachChatMessage(
    val role: String,
    val text: String,
    val sources: List<ResearchSource> = emptyList(),
    val note: String = "",
    /** 对应 store 里 aiLog 的下标（用于单条删除），非 store 来源的消息为 -1。 */
    val logIndex: Int = -1
)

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
    dark: Boolean,
    profile: Profile,
    today: PlanDay,
    rec: JSONObject?,
    status: String,
    coachDesc: String,
    aiSummary: String?,
    currentWeek: PlanWeek?,
    doneDays: Int,
    done: Boolean,
    weekDoneDays: Set<String>,
    buttonLabel: String,
    onRecovery: () -> Unit,
    onOpenTraining: () -> Unit
) {
    val c = MiuixTheme.colorScheme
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
                buttonLabel,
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
                        val dayDone = !d.isNotice && d.iso in weekDoneDays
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
    modifier: Modifier = Modifier,
    canClear: Boolean = false,
    onClear: (() -> Unit)? = null
) {
    val c = MiuixTheme.colorScheme
    var confirmClear by remember { mutableStateOf(false) }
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
        if (canClear && onClear != null) {
            Text(
                if (confirmClear) "确认清空？" else "清空对话",
                color = if (confirmClear) PaceN.accentText(dark) else c.onBackgroundVariant,
                style = PaceT.Meta,
                modifier = Modifier.testTag("coach_clear")
                    .elasticPress(depth = .03f).clip(RoundedCornerShape(PaceN.ControlRadius))
                    .clickable(role = Role.Button) {
                        if (confirmClear) { confirmClear = false; onClear() } else confirmClear = true
                    }
                    .padding(horizontal = 6.dp, vertical = 8.dp)
            )
        } else {
            Text("AI 对话", color = c.onBackgroundVariant, style = PaceT.Meta)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CoachChatThread(
    messages: List<CoachChatMessage>,
    sending: Boolean,
    error: String?,
    dark: Boolean,
    onOpenAi: () -> Unit,
    modifier: Modifier = Modifier,
    onDelete: (Int) -> Unit = {},
    suggestion: JSONObject? = null,
    onApplySuggestion: () -> Unit = {},
    onDismissSuggestion: () -> Unit = {}
) {
    val c = MiuixTheme.colorScheme
    val state = rememberLazyListState()
    val total = messages.size + (if (sending) 1 else 0) + (if (!error.isNullOrBlank()) 1 else 0)
    LaunchedEffect(total) {
        if (total > 0) state.animateScrollToItem(total - 1)
    }
    LazyColumn(
        state = state,
        modifier = modifier.fillMaxWidth().testTag("coach_thread"),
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
            Box(
                Modifier.fillMaxWidth().testTag("coach_msg")
                    .combinedClickable(onClick = {}, onLongClick = {
                        if (message.logIndex >= 0) onDelete(message.logIndex)
                    })
            ) {
                CoachMessageBubble(message, dark)
            }
        }
        if (suggestion != null) {
            item(key = "plan_suggestion") {
                Column(
                    Modifier.fillMaxWidth().testTag("coach_plan_suggestion")
                        .clip(RoundedCornerShape(PaceN.ControlRadius))
                        .border(1.dp, PaceN.borderVisible(dark), RoundedCornerShape(PaceN.ControlRadius))
                        .padding(12.dp)
                ) {
                    Text(
                        if (suggestion.optJSONArray("diff") != null) "教练建议调整训练安排" else "教练建议修改今日课表",
                        color = c.onBackgroundVariant, style = PaceT.Meta
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(suggestion.optString("summary", ""), color = c.onBackground, style = PaceT.Body15)
                    val diff = suggestion.optJSONArray("diff")
                    if (diff != null && diff.length() > 0) {
                        Spacer(Modifier.height(6.dp))
                        for (i in 0 until minOf(diff.length(), 3)) {
                            val row = diff.optJSONObject(i) ?: continue
                            val after = (0 until (row.optJSONArray("after")?.length() ?: 0))
                                .mapNotNull { row.optJSONArray("after")?.optString(it) }
                                .joinToString(" + ").ifBlank { "无安排" }
                            Text(
                                "${row.optString("date", "").take(10)} → $after" + if (row.optBoolean("locked", false)) "（锁定）" else "",
                                color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (diff.length() > 3) {
                            Text("等 ${diff.length()} 天变更，可在 AI 教练配置页确认", color = c.onBackgroundVariant, style = PaceT.Meta)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        V4Button("应用到今日课表", Modifier.weight(1f), primary = true, dark = dark, compact = true) { onApplySuggestion() }
                        Spacer(Modifier.width(8.dp))
                        PaceTextAction("忽略", dark) { onDismissSuggestion() }
                    }
                }
            }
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
                if (message.note.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(message.note, color = c.onBackgroundVariant, style = PaceT.Meta)
                }
                if (message.sources.isNotEmpty()) {
                    CoachSourceList(message.sources, dark)
                }
            }
        }
    }
}

/** 回答下方的可折叠来源清单：点标题展开/收起，点条目用系统浏览器打开原文。 */
@Composable
private fun CoachSourceList(sources: List<ResearchSource>, dark: Boolean) {
    val c = MiuixTheme.colorScheme
    val ctx = LocalContext.current
    var open by remember(sources) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(
            Modifier.testTag("coach_sources").elasticPress(depth = .03f).clip(RoundedCornerShape(PaceN.ControlRadius))
                .clickable(role = Role.Button) { open = !open }
                .padding(horizontal = 2.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("来源 (${sources.size})", color = c.onBackgroundVariant, style = PaceT.Meta)
            Spacer(Modifier.width(6.dp))
            Canvas(Modifier.size(9.dp, 6.dp)) {
                val stroke = 1.3.dp.toPx()
                val col = c.onBackgroundVariant
                if (open) {
                    drawLine(col, Offset(0f, size.height * .75f), Offset(size.width * .5f, size.height * .25f), stroke, StrokeCap.Round)
                    drawLine(col, Offset(size.width * .5f, size.height * .25f), Offset(size.width, size.height * .75f), stroke, StrokeCap.Round)
                } else {
                    drawLine(col, Offset(0f, size.height * .25f), Offset(size.width * .5f, size.height * .75f), stroke, StrokeCap.Round)
                    drawLine(col, Offset(size.width * .5f, size.height * .75f), Offset(size.width, size.height * .25f), stroke, StrokeCap.Round)
                }
            }
        }
        if (open) {
            sources.forEach { src ->
                Column(
                    Modifier.fillMaxWidth()
                        .clickable(role = Role.Button, enabled = src.url.isNotBlank()) {
                            if (src.url.isNotBlank()) {
                                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(src.url))) }
                            }
                        }
                        .padding(vertical = 8.dp)
                ) {
                    Text(
                        "${src.n}. ${src.title}", color = c.onBackground, style = PaceT.Body15,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    val meta = ArrayList<String>()
                    if (src.journal.isNotBlank()) meta += src.journal
                    if (src.year > 0) meta += src.year.toString()
                    if (src.pmid.isNotBlank()) meta += "PMID ${src.pmid}"
                    else if (src.doi.isNotBlank()) meta += "DOI ${src.doi}"
                    if (meta.isNotEmpty()) {
                        Text(
                            meta.joinToString(" · ") + if (src.url.isNotBlank()) "  ↗" else "",
                            color = c.onBackgroundVariant, style = PaceT.Meta,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (src != sources.last()) PaceHairline(dark)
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
    modifier: Modifier = Modifier,
    phase: String = "",
    thinkLevel: ThinkLevel = ThinkLevel.MID,
    onThinkLevel: (ThinkLevel) -> Unit = {},
    webSearch: Boolean = true,
    onWebSearch: (Boolean) -> Unit = {},
    onStop: () -> Unit = {}
) {
    val c = MiuixTheme.colorScheme
    val canSend = value.isNotBlank() && !sending
    val shape = RoundedCornerShape(PaceN.ControlRadius)
    Column(modifier.fillMaxWidth().background(PaceN.bg(dark))) {
        PaceHairline(dark)
        if (phase.isNotBlank()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(phase, color = c.onBackgroundVariant, style = PaceT.Meta)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PaceSegmentedChoice(
                options = listOf(
                    ThinkLevel.LOW.key to "低",
                    ThinkLevel.MID.key to "中",
                    ThinkLevel.HIGH.key to "高"
                ),
                selected = thinkLevel.key,
                onSelect = { onThinkLevel(ThinkLevel.of(it)) },
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(10.dp))
            Row(
                Modifier.testTag("coach_web_toggle")
                    .semantics {
                        contentDescription = "联网检索"
                        stateDescription = if (webSearch) "已开启" else "已关闭"
                    }
                    .elasticPress(depth = .03f).clip(RoundedCornerShape(PaceN.ControlRadius))
                    .clickable(role = Role.Switch) { onWebSearch(!webSearch) }
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Canvas(Modifier.size(8.dp)) {
                    val r = size.minDimension / 2f
                    if (webSearch) drawCircle(PaceN.display(dark), r)
                    else drawCircle(PaceN.disabled(dark), r, style = androidx.compose.ui.graphics.drawscope.Stroke(1.2.dp.toPx()))
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    if (webSearch) "联网" else "离线",
                    color = if (webSearch) PaceN.display(dark) else c.onBackgroundVariant,
                    style = PaceT.Meta
                )
            }
        }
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
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp).testTag("coach_input")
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
                Modifier.size(44.dp).clip(CircleShape).testTag("coach_send")
                    .semantics { contentDescription = if (sending) "停止生成" else "发送" }
                    .background(if (sending || canSend) PaceN.display(dark) else PaceN.raised(dark))
                    .then(
                        when {
                            sending -> Modifier.elasticPress(depth = .04f).clickable(role = Role.Button, onClick = onStop)
                            canSend -> Modifier.elasticPress(depth = .04f).clickable(role = Role.Button, onClick = onSend)
                            else -> Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.size(18.dp)) {
                    val color = if (sending || canSend) PaceN.bg(dark) else PaceN.disabled(dark)
                    if (sending) {
                        // 停止生成：实心方块
                        val side = size.minDimension * .42f
                        drawRoundRect(
                            color,
                            topLeft = Offset((size.width - side) / 2f, (size.height - side) / 2f),
                            size = Size(side, side),
                            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                        )
                    } else {
                        val stroke = 1.8.dp.toPx()
                        drawLine(color, Offset(size.width * .5f, size.height * .82f), Offset(size.width * .5f, size.height * .18f), stroke, StrokeCap.Round)
                        drawLine(color, Offset(size.width * .24f, size.height * .45f), Offset(size.width * .5f, size.height * .18f), stroke, StrokeCap.Round)
                        drawLine(color, Offset(size.width * .76f, size.height * .45f), Offset(size.width * .5f, size.height * .18f), stroke, StrokeCap.Round)
                    }
                }
            }
        }
    }
}
