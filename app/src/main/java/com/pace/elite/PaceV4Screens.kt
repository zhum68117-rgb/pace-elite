package com.pace.elite

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val HEALTH_DEFS = listOf(
    HealthDef("rhr", "静息心率", "静息", "bpm", 0, 40f to 55f, PaceN.PrimaryDark),
    HealthDef("hrv", "HRV", "HRV", "ms", 0, 55f to 95f, PaceN.PrimaryDark),
    HealthDef("sleepH", "睡眠时长", "睡眠", "h", 1, 7f to 9f, PaceN.PrimaryDark),
    HealthDef("stress", "压力", "压力", "", 0, 0f to 35f, PaceN.PrimaryDark),
    HealthDef("sleepScore", "睡眠分数", "睡眠分", "", 0, 80f to 100f, PaceN.PrimaryDark)
)

data class HealthDef(
    val key: String, val label: String, val short: String, val unit: String,
    val digits: Int, val defaultRange: Pair<Float, Float>, val color: Color
)

private fun healthColor(key: String, dark: Boolean): Color = PaceN.display(dark)

private fun v4Dp(value: Float, digits: Int): String = String.format(Locale.US, "%.${digits}f", value)

private fun v4NumText(v: Double, digits: Int = 0): String = when {
    digits <= 0 || abs(v - v.roundToInt()) < 0.05 -> v.roundToInt().toString()
    else -> v4Dp(v.toFloat(), digits)
}

private fun v4FmtDuration(sec: Double): String {
    val s = sec.coerceAtLeast(0.0).roundToInt()
    if (s < 60) return "${s}s"
    val h = s / 3600; val m = (s % 3600) / 60; val r = s % 60
    return when {
        h > 0 -> "${h}h ${m.toString().padStart(2, '0')}m"
        else -> "${m}m ${r.toString().padStart(2, '0')}s"
    }
}

private fun v4FmtDist(m: Double): String = when {
    m <= 0.0 -> "—"
    m >= 1000.0 -> v4Dp((m / 1000).toFloat(), 2) + " km"
    else -> m.roundToInt().toString() + " m"
}

private fun v4Pace(secPerKm: Double): String {
    if (!secPerKm.isFinite() || secPerKm <= 0 || secPerKm > 3600) return "—"
    val t = secPerKm.roundToInt()
    return "${t / 60}:${(t % 60).toString().padStart(2, '0')}"
}

private fun v4PaceFromSpeed(speedMps: Double): String =
    if (speedMps > 0.2) v4Pace(1000.0 / speedMps) + "/km" else "—"

private fun v4TimeClock(sec: Double): String {
    val s = sec.coerceAtLeast(0.0).roundToInt()
    val h = s / 3600; val m = (s % 3600) / 60; val r = s % 60
    return if (h > 0) "$h:${m.toString().padStart(2, '0')}:${r.toString().padStart(2, '0')}" else "$m:${r.toString().padStart(2, '0')}"
}

internal fun v4ActivityCat(act: JSONObject): String {
    val t = sequenceOf("typeKey", "type", "name").map { act.optString(it, "").trim().lowercase() }
        .firstOrNull { it.isNotBlank() && it != "unknown" && it != "null" }.orEmpty()
    return when {
        t.contains("treadmill") || t.contains("室内跑") -> "treadmill"
        t.contains("running") || t == "run" || t.endsWith("_run") || t.contains("跑步") || t.contains("慢跑") || t.contains("越野跑") || t == "跑" -> "run"
        t.contains("elliptical") || t.contains("cross_trainer") || t.contains("椭圆") -> "elliptical"
        t.contains("cycl") || t.contains("bik") || t.contains("骑行") -> "bike"
        t.contains("strength") || t.contains("力量") || t.contains("weight") -> "strength"
        t.contains("walk") || t.contains("步行") || t.contains("hike") -> "walk"
        t.contains("swim") || t.contains("游泳") -> "swim"
        t.contains("yoga") || t.contains("瑜伽") -> "yoga"
        else -> "other"
    }
}

private fun v4CatLabel(cat: String): String = when (cat) {
    "run" -> "跑步"; "treadmill" -> "跑步机"; "elliptical" -> "椭圆机"; "bike" -> "骑行"
    "strength" -> "力量"; "walk" -> "步行"; "swim" -> "游泳"; "yoga" -> "瑜伽"; else -> "其他"
}

private fun v4CatChar(cat: String): String = when (cat) {
    "run" -> "跑"; "treadmill" -> "跑"; "elliptical" -> "椭"; "bike" -> "骑"
    "strength" -> "力"; "walk" -> "走"; "swim" -> "泳"; "yoga" -> "瑜"; else -> "运"
}

private fun v4CatColor(cat: String, dark: Boolean): Color = PaceN.display(dark)

private fun hasPaceInjury(profile: Profile): Boolean =
    profile.injury.trim().let { it.isNotEmpty() && !it.equals("无", true) && !it.equals("none", true) }

private fun v4ActStart(act: JSONObject): String = act.optString("start", "").ifEmpty { act.optString("date", "") }

private fun v4ActDateShort(act: JSONObject): String {
    val d = act.optString("date", "").ifEmpty { v4ActStart(act).take(10) }
    return try { val ld = LocalDate.parse(d); "${ld.monthValue}月${ld.dayOfMonth}日" } catch (_: Exception) { d }
}

private fun v4ActMeta(act: JSONObject, showDate: Boolean): String {
    val parts = mutableListOf<String>()
    if (showDate) v4ActDateShort(act).takeIf { it.isNotBlank() }?.let { parts += it }
    val dur = act.optDouble("durationSec", 0.0)
    if (dur > 0) parts += v4FmtDuration(dur)
    val dist = act.optDouble("distanceM", 0.0)
    if (dist > 0) parts += v4FmtDist(dist)
    val hr = act.optDouble("avgHR", 0.0)
    if (hr > 0) parts += "均心 ${hr.roundToInt()}"
    return parts.joinToString(" · ")
}

@Composable
internal fun V4Chips(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (key, label) ->
            PaceChoiceChip(label, selected = key == selected, onClick = { onSelect(key) })
        }
    }
}

@Composable
private fun V4RangeChips(selected: Int, onSelect: (Int) -> Unit) {
    val c = MiuixTheme.colorScheme
    val dark = c.onBackground.luminance() > 0.5f
    val ranges = listOf(1, 7, 14, 30)
    val trackShape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().clip(trackShape).border(1.dp, PaceN.borderVisible(dark), trackShape)
            .padding(3.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        ranges.forEach { days ->
            val isSelected = days == selected
            val thumb by animateColorAsState(if (isSelected) PaceN.display(dark) else Color.Transparent, tween(200), label = "rangeThumb")
            val ink by animateColorAsState(if (isSelected) PaceN.bg(dark) else c.onBackgroundVariant, tween(200), label = "rangeInk")
            Box(
                Modifier.weight(1f).elasticPress().clip(RoundedCornerShape(9.dp)).background(thumb)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(days) })
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (days == 1) "今天" else "$days 天", color = ink, style = PaceT.Label,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1, softWrap = false
                )
            }
        }
    }
}

@Composable
private fun V4TopChevron(color: Color = MiuixTheme.colorScheme.onBackgroundVariant) {
    Text("›", color = color, fontSize = 17.sp, lineHeight = 17.sp)
}

private fun v4JsonValue(rec: JSONObject?, key: String): Double? {
    if (rec == null || !rec.has(key) || rec.isNull(key)) return null
    return try { rec.optDouble(key).takeIf { it.isFinite() } } catch (_: Exception) { null }
}

@Composable
private fun V4StatusLine(text: String, dark: Boolean, color: Color? = null) {
    val c = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    val tone = color ?: c.onBackgroundVariant
    Box(
        Modifier.fillMaxWidth().clip(shape)
            .border(1.dp, if (color != null) tone.copy(alpha = .50f) else c.outline, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(text, color = if (color != null) tone else c.onBackgroundVariant, style = PaceT.Caption)
    }
}

@Composable
fun V4InfoRow(label: String, value: String, onClick: (() -> Unit)? = null, trailing: String? = null) {
    val c = MiuixTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.elasticPress(depth = .02f).clip(RoundedCornerShape(10.dp)).clickable { onClick() } else Modifier).padding(vertical = 9.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = c.onBackgroundVariant, fontSize = 12.sp, modifier = Modifier.width(74.dp))
        Text(value, color = c.onBackground, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (trailing != null) {
            Text(trailing, color = c.primary, fontSize = 12.sp)
            Spacer(Modifier.width(2.dp))
            V4TopChevron(c.primary)
        }
    }
}

@Composable
fun V4ActivityRow(act: JSONObject, dark: Boolean, showDate: Boolean, onClick: () -> Unit) {
    val c = MiuixTheme.colorScheme
    val cat = v4ActivityCat(act)
    Row(
        Modifier.fillMaxWidth().elasticPress(depth = .025f).clickable { onClick() }.padding(horizontal = 13.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PaceSportBadge(cat, dark)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(act.optString("name", "").ifEmpty { v4CatLabel(cat) }, color = c.onBackground, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(1.dp))
            Text(v4ActMeta(act, showDate), color = c.onBackgroundVariant, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        V4TopChevron()
    }
}

@Composable
fun V4FooterNote(text: String) {
    Text(text, color = MiuixTheme.colorScheme.onBackgroundVariant.copy(alpha = 0.75f), fontSize = 10.sp, lineHeight = 15.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp))
}

// ---------------------------------------------------------------------------
// Home
// ---------------------------------------------------------------------------

@Composable
fun V4HomeScreen(
    store: PaceStore,
    dark: Boolean,
    backdrop: LayerBackdrop?,
    profile: Profile,
    today: PlanDay,
    weeks: List<PlanWeek>,
    todayWeek: Int,
    connected: Boolean,
    garminState: JSONObject,
    activities: JSONArray,
    health: JSONArray,
    syncing: Boolean,
    pushing: Boolean,
    onSync: () -> Unit,
    onConnect: () -> Unit,
    onOpenActivity: (JSONObject) -> Unit,
    onOpenHealth: (String) -> Unit,
    onOpenDay: (String) -> Unit,
    onOpenTraining: () -> Unit,
    onPushWorkout: () -> Unit,
    onOpenHistory: () -> Unit,
    onSaveDaily: (String, JSONObject) -> Unit,
    onClearDaily: (String) -> Unit
) {
    val c = MiuixTheme.colorScheme
    val todayIso = today.iso
    val evToday = today.dynStatus?.let { EvalResult(it, today.dynScore, today.dynReasons, 0, 0, 0) }
    val recentActs = remember(activities) { (0 until activities.length()).mapNotNull { activities.optJSONObject(it) }.sortedByDescending { v4ActStart(it) }.take(1) }

    LazyColumn(
        Modifier.fillMaxSize().imePadding().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 112.dp)
    ) {
        item {
            FoldSection("今日概览", icon = V4IconKind.Heart, summary = when (evToday?.status) {
                "red" -> "恢复优先"
                "amber" -> "调整训练"
                "green" -> if (today.isNotice) "恢复指标正常" else if (today.isRestDay) "今天是休息日" else "恢复正常"
                else -> "待记录恢复数据"
            } + (evToday?.reasons?.firstOrNull()?.let { " · $it" } ?: ""), retainDraft = true) {
                PaceFeaturePanel(backdrop, dark) {
                    val status = evToday?.status ?: "none"
                    val hasData = PlanEngine.hasPrimaryMetrics(PlanEngine.recordForDate(store.data, todayIso))
                    val score = evToday?.score?.takeIf { hasData }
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PaceGlyphMatrix(
                            matrixGlyph, Modifier.size(100.dp),
                            signal = status == "red", tint = matrixTint, wakeKey = status,
                            contentDescription = "恢复状态"
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            val shortPill = when (status) {
                                "green" -> "绿灯"
                                "amber" -> "黄灯"
                                "red" -> "红灯"
                                else -> "未评估"
                            }
                            V4StatusPill(status, shortPill)
                            Spacer(Modifier.height(5.dp))
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                                Text(when (status) {
                                    "red" -> if (today.isRestDay) "今天好好休息" else "优先恢复"
                                    "amber" -> "调整今天的节奏"
                                    "green" -> if (today.isNotice) "恢复指标正常" else if (today.isRestDay) "今天是休息日" else "恢复正常"
                                    else -> "今天感觉如何？"
                                }, color = if (status == "red") PaceN.accentText(dark) else c.onBackground,
                                    style = PaceT.Subheading.copy(fontSize = 20.sp, lineHeight = 25.sp),
                                    fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                if (score != null) {
                                    Spacer(Modifier.width(10.dp))
                                    Row(verticalAlignment = Alignment.Bottom) {
                                        Text(
                                            score.toString(),
                                            color = if (status == "red") PaceN.accentText(dark) else PaceN.display(dark),
                                            style = PaceT.DisplaySmall.copy(fontSize = 36.sp, lineHeight = 36.sp), maxLines = 1
                                        )
                                        Spacer(Modifier.width(2.dp))
                                        Text("分", color = c.onBackgroundVariant, style = PaceT.Micro,
                                            modifier = Modifier.padding(bottom = 3.dp))
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(when {
                                evToday == null -> "同步佳明或记录 HRV、静息心率。"
                                today.isNotice -> evToday.reasons.firstOrNull().orEmpty()
                                status == "green" -> today.dynDetail.ifBlank { "已记录的恢复指标正常。" }
                                else -> evToday.reasons.firstOrNull() ?: today.dynDetail
                            }, color = c.onBackgroundVariant, fontSize = 12.sp, lineHeight = 18.sp)
                        }
                    }
                    if (status == "red" || status == "amber") {
                        val more = today.dynReasons.drop(1).joinToString("；")
                        if (more.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            V4StatusLine(more, dark)
                        }
                    }
                    if (profile.injury.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            PaceDotIcon(PaceDotGlyph.Heart, c.onBackgroundVariant, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (hasPaceInjury(profile)) profile.injury else "无伤病", color = c.onBackgroundVariant, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            Text("查看健康", color = c.primary, fontSize = 12.sp, modifier = Modifier.elasticPress()
                                .clip(CircleShape).clickable { onOpenHealth("") }.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    V4Divider()
                    V4DailyEditor(store, todayIso, onSaveDaily, onClearDaily)
                }
            }
        }
        item {
            FoldSection("训练安排", icon = V4IconKind.Template, summary = today.workoutDescription) {
                V4TodayTrainingCard(
                    store, dark, today, connected, pushing,
                    onOpenTraining = onOpenTraining,
                    onPushWorkout = onPushWorkout,
                    onConnect = onConnect
                )
            }
        }
        if (todayWeek in weeks.indices) item {
            val week = weeks.getOrNull(todayWeek)
            V4SectionLabel("本周节奏", right = "查看训练", onRight = onOpenTraining, icon = V4IconKind.Calendar)
            if (week != null) {
                V4Card(dark, padding = 9.dp) {
                    PaceWeekStrip(week, todayIso, store, dark, onOpenDay)
                }
            }
        }
        if (recentActs.isNotEmpty()) {
            item {
                V4SectionLabel("最近训练", right = "全部", onRight = onOpenHistory, icon = V4IconKind.History)
                V4Card(dark, padding = 0.dp) {
                    recentActs.forEach { act -> V4ActivityRow(act, dark, showDate = true) { onOpenActivity(act) } }
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun V4DailyEditor(
    store: PaceStore,
    todayIso: String,
    onSave: (String, JSONObject) -> Unit,
    onClear: (String) -> Unit
) {
    val c = MiuixTheme.colorScheme
    var dateText by androidx.compose.runtime.saveable.rememberSaveable(todayIso) { mutableStateOf(todayIso) }
    var open by androidx.compose.runtime.saveable.rememberSaveable(todayIso) { mutableStateOf(false) }
    val current = PlanEngine.recordForDate(store.data, todayIso)
    val summary = buildList {
        v4JsonValue(current, "rhr")?.let { add("静息 ${it.roundToInt()} bpm") }
        v4JsonValue(current, "hrv")?.let { add("HRV ${it.roundToInt()} ms") }
        add("睡眠质量 ${if (current?.optString("sleepQuality") == "low") "低" else "高"}")
    }.joinToString(" · ")

    Column {
        Row(
            Modifier.fillMaxWidth().foldTap("恢复数据", open) { open = !open }
                .padding(top = 10.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(summary, color = c.onBackgroundVariant, fontSize = 12.sp, lineHeight = 18.sp,
                modifier = Modifier.weight(1f).padding(end = 8.dp))
            FoldIndicator(open)
        }
        PaceReveal(open, retainDraft = true) {
            Column(Modifier.padding(top = 12.dp)) {
                DailyDateRow(dateText, todayIso) { dateText = it }
                if (dateText != todayIso) {
                    Text("正在编辑 $dateText 的记录，上方仍显示今天的状态。", color = c.onBackgroundVariant,
                        fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                }
                DailyFields(dateText, store.daily(dateText), onSave = {
                    onSave(dateText, it)
                    open = false
                    dateText = todayIso
                }, onClear = { onClear(dateText) })
            }
        }
    }
}

@Composable
private fun V4TodayTrainingCard(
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
    V4Card(dark, padding = 15.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (today.isNotice) PaceDotIcon(PaceDotGlyph.Calendar, c.onBackground, Modifier.size(32.dp))
            else PaceSportBadge(workout?.type, dark)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(when {
                    today.adjustedManual -> "${today.calendarTitle} · 暂缓"
                    resting -> "休息日"
                    workout?.type == "elliptical" -> "低冲击有氧"
                    else -> today.role
                }, color = c.onBackground, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(3.dp))
                Text(if (today.isNotice) today.dynDetail else if (resting) "今日不安排训练" else (if (today.adjustedManual) "当前执行 · " else "") + today.workoutDescription,
                    color = c.onBackgroundVariant, fontSize = 12.sp, lineHeight = 17.sp)
            }
            Spacer(Modifier.width(6.dp))
            V4Button(when {
                today.isNotice -> if (store.profile().planDates()?.goal?.toString().orEmpty() < today.iso) "设置目标" else "查看计划"
                done -> "已完成"
                resting -> "查看安排"
                else -> "进入训练"
            },
                compact = true, primary = !done, dark = dark,
                signal = !done && !resting && !today.isNotice && today.dynStatus != "red",
                dot = if (!done && !resting && !today.isNotice) PaceDotGlyph.Play else null,
                onClick = onOpenTraining)
        }
        if (today.items.any { it.type == "running" }) {
            dayTrainingTarget(today, store.profile())?.let {
                Text(it, color = c.primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 10.dp))
            }
        }
        if (today.dynStatus in setOf("red", "amber") && workout?.note?.isNotBlank() == true) {
            Spacer(Modifier.height(10.dp))
            V4StatusLine(workout.note, dark)
        }
        if (!resting && !today.isNotice) {
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.onBackground.copy(alpha = .07f)))
            Row(Modifier.fillMaxWidth().elasticPress(!pushing, .02f)
                .clickable(enabled = !pushing, onClick = if (connected) onPushWorkout else onConnect)
                .padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                PaceDotIcon(PaceDotGlyph.Download, c.onBackground, Modifier.size(20.dp))
                Spacer(Modifier.width(7.dp))
                Text(when { pushing -> "正在推送到佳明…"; connected && today.adjustedManual -> "同步调整后的课到佳明手表"; connected -> "同步今日课表到佳明手表"
                    else -> "连接佳明后可同步到手表" }, color = if (connected) c.primary else c.onBackgroundVariant,
                    fontSize = 12.sp, modifier = Modifier.weight(1f))
                V4TopChevron(c.primary)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Me
// ---------------------------------------------------------------------------

@Composable
fun V4MeScreen(
    store: PaceStore,
    dark: Boolean,
    backdrop: LayerBackdrop?,
    profile: Profile,
    template: TemplatePlan,
    connected: Boolean,
    garminState: JSONObject,
    activities: JSONArray,
    health: JSONArray,
    syncing: Boolean,
    onSync: () -> Unit,
    onConnect: () -> Unit,
    onLogout: () -> Unit,
    onOpenHealth: (String) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenActivity: (JSONObject) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    val acts = remember(activities) { (0 until activities.length()).mapNotNull { activities.optJSONObject(it) }.sortedByDescending { v4ActStart(it) } }
    val totalSec = remember(acts) { sumActivityValues(acts, "durationSec") }
    val totalDist = remember(acts) { sumActivityValues(acts, "distanceM") }
    val lastSync = garminState.optString("lastSync", "").replace("T", " ").take(16)
    val error = garminState.optString("error", "")
    val records = remember(store.data, health) { v4MergedHealth(store, health) }

    LazyColumn(
        Modifier.fillMaxSize().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 112.dp)
    ) {
        item {
            V4SectionLabel("个人概览", right = "编辑资料", onRight = onOpenProfile, icon = V4IconKind.Profile)
            PaceFeaturePanel(backdrop, dark, onClick = onOpenProfile) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(54.dp).clip(CircleShape).background(PaceN.display(dark)), contentAlignment = Alignment.Center) {
                        Text(profile.name.take(1).ifEmpty { "运" }, color = PaceN.bg(dark), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(profile.name, color = c.onBackground, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(2.dp))
                        Text("${profile.goal} · ${profile.goalDate}", color = c.onBackgroundVariant, fontSize = 12.sp)
                        if (hasPaceInjury(profile)) {
                            Text(profile.injury, color = c.onBackgroundVariant, fontSize = 11.sp)
                        }
                    }
                    V4TinyPill(when { TrainingSafety.inRehab(profile) -> "伤病期低冲击"; profile.mode == "elliptical" -> "低冲击训练"; profile.mode == "runwalk" -> "走跑交替"; profile.mode == "running" -> "跑步训练"; else -> profile.mode }, c.primary)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val totals = listOf(
                        "训练次数" to acts.size.toString(),
                        "总时长 · 时:分" to totalClock(totalSec),
                        "总距离 · km" to v4Dp((totalDist / 1000).toFloat(), 2)
                    )
                    totals.forEach { (label, value) ->
                        V4Tile(Modifier.weight(1f), dark, 9.dp) {
                            Text(label, color = c.onBackgroundVariant, style = PaceT.Micro, maxLines = 1)
                            Spacer(Modifier.height(3.dp))
                            Text(value, color = c.onBackground, fontFamily = SpaceMono, fontWeight = FontWeight.Bold, maxLines = 1,
                                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(
                                    minFontSize = 9.sp, maxFontSize = 18.sp, stepSize = .5.sp))
                        }
                    }
                }
            }
        }
        item {
            V4SectionLabel("数据同步", icon = V4IconKind.Sync)
            V4Card(dark, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PaceIconBadge(V4IconKind.Sync, size = 36.dp)
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Garmin Connect 中国区", color = c.onBackground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            if (connected) garminSyncLabel(lastSync, LocalDate.now())
                            else "未连接 · 同步训练与健康数据",
                            color = c.onBackgroundVariant, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    V4Button(if (syncing) "同步中…" else if (connected) "同步" else "连接", compact = true, enabled = !syncing, dark = dark) {
                        if (connected) onSync() else onConnect()
                    }
                }
                if (error.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    V4StatusLine("同步提示：$error", dark, PaceN.Accent)
                }
            }
        }
        item {
            V4SectionLabel("健康状态", icon = V4IconKind.Health)
            V4Card(dark, padding = 12.dp, onClick = { onOpenHealth("") }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("最近读数", color = c.onBackground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        if (records.isNotEmpty()) Text(v4HealthSummary(records, HEALTH_DEFS), color = c.onBackgroundVariant, style = PaceT.Caption)
                    }
                    V4TopChevron()
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    HEALTH_DEFS.forEach { def ->
                        val rec = records.lastOrNull { v4JsonValue(it, def.key) != null }
                        val value = v4JsonValue(rec, def.key)
                        val range = v4HealthRange(records, def)
                        Column(
                            Modifier.weight(1f).elasticPress().clip(RoundedCornerShape(10.dp)).clickable { onOpenHealth(def.key) }.padding(vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            V4HealthRing(def.key, value, range, healthColor(def.key, dark), 34.dp)
                            Spacer(Modifier.height(2.dp))
                            val healthStatus = v4HealthStatus(value, range)
                            Text(
                                if (value == null) "—" else v4HealthValue(value, def),
                                color = if (healthStatus == "warn") PaceN.accentText(dark) else c.onBackground,
                                fontFamily = SpaceMono, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1
                            )
                            Text(def.short, color = c.onBackgroundVariant, fontSize = 9.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
        item {
            FoldSection("训练记录", right = "全部 ${acts.size}", onRight = onOpenHistory, icon = V4IconKind.History) {
                V4Card(dark, padding = 0.dp) {
                    if (acts.isEmpty()) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            PaceGlyphMatrix(PaceMatrixGlyph.Clock, Modifier.size(44.dp), tint = c.onBackgroundVariant, wakeKey = "me-empty-history")
                            Spacer(Modifier.width(12.dp))
                            Text("暂无训练记录", color = c.onBackgroundVariant, style = PaceT.MonoBold)
                        }
                    } else {
                        acts.take(3).forEachIndexed { idx, act ->
                            if (idx > 0) V4Divider()
                            V4ActivityRow(act, dark, showDate = true) { onOpenActivity(act) }
                        }
                        if (acts.size > 3) {
                            V4Divider()
                            Box(Modifier.fillMaxWidth().clickable { onOpenHistory() }.padding(12.dp), contentAlignment = Alignment.Center) {
                                Text("查看全部 ${acts.size} 条记录", color = c.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Training status
// ---------------------------------------------------------------------------

private data class V4TrainingSummary(
    val label: String,
    val desc: String,
    val tone: String,
    val acute: Double?,
    val chronic: Double?,
    val ratio: Double?,
    val vo2: Double?,
    val focus: GarminFocus?,
    val focusCached: Boolean,
)

private fun v4FindJson(root: Any?, keys: List<String>): Any? {
    var found: Any? = null
    fun walk(node: Any?) {
        when (node) {
            is JSONObject -> {
                val it = node.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    val v = node.opt(k)
                    if (keys.any { it.equals(k, ignoreCase = true) } && (v is Number || v is String)) found = v
                    else if (v is JSONObject || v is JSONArray) walk(v)
                }
            }
            is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i))
        }
    }
    walk(root)
    return found
}

private fun v4FindNum(root: Any?, keys: List<String>): Double? {
    val v = v4FindJson(root, keys) ?: return null
    return when (v) {
        is Number -> v.toDouble()
        is String -> v.toDoubleOrNull()
        else -> null
    }?.takeIf { it.isFinite() }
}

private fun v4TrainingTone(raw: String): Pair<String, String> {
    val s = raw.uppercase()
    return when {
        s.contains("PEAKING") || (s.contains("PRODUCTIVE") && !s.contains("UNPRODUCTIVE")) -> "高效训练" to "训练负荷有效，体能与状态正在提升"
        s.contains("MAINTAINING") -> "保持状态" to "负荷稳定，保持当前训练节奏"
        s.contains("RECOVERY") -> "恢复状态" to "近期负荷偏低，帮助身体恢复"
        s.contains("UNPRODUCTIVE") -> "低效训练" to "负荷偏高但收益有限，注意调整结构"
        s.contains("OVERREACHING") || s.contains("OVERLOAD") -> "过度负荷" to "近期负荷偏大，优先恢复"
        s.contains("DETRAINING") -> "训练下降" to "训练量不足，状态有所回落"
        s.contains("NO_STATUS") || s.isBlank() || s == "NONE" -> "数据不足" to "继续同步训练数据后显示训练状态"
        else -> raw.ifBlank { "暂无数据" } to "根据近期训练与恢复动态更新"
    }
}

private fun v4TrainingToneCode(raw: String): String {
    val s = raw.uppercase()
    return when {
        s.contains("PEAKING") || (s.contains("PRODUCTIVE") && !s.contains("UNPRODUCTIVE")) -> "green"
        s.contains("OVERREACHING") || s.contains("OVERLOAD") -> "red"
        s.contains("UNPRODUCTIVE") || s.contains("RECOVERY") || s.contains("DETRAINING") -> "amber"
        s.contains("MAINTAINING") -> "blue"
        else -> "none"
    }
}

private fun v4TrainingSummary(
    garmin: JSONObject,
    activities: JSONArray,
    vo2Fallback: Double?
): V4TrainingSummary {
    val tsRoot = garmin.opt("trainingStatus")
    val lbRoot = garmin.opt("loadBalance")
    val rawStatus = TrainingSafety.statusLabel(tsRoot)
    val rawFeedback = (v4FindJson(tsRoot, listOf("trainingStatusFeedbackPhrase", "feedbackPhrase", "trainingStatusDescription")) as? String)?.trim()
        ?: ""
    val (label, defaultDesc) = v4TrainingTone(rawStatus)
    val desc = if (rawFeedback.isNotEmpty() && !rawFeedback.contains("_") && rawFeedback.length > 3) rawFeedback else defaultDesc
    val acute = v4FindNum(tsRoot, listOf(
        "acuteTrainingLoad", "trainingLoadAcute", "acuteLoad", "dailyTrainingLoadAcute",
        "dailyTrainingLoadAcuteValue", "acuteTrainingLoadValue"
    )) ?: v4FindNum(lbRoot, listOf("acuteTrainingLoad", "acuteLoad", "dailyTrainingLoadAcute"))
    val chronic = v4FindNum(tsRoot, listOf(
        "chronicTrainingLoad", "trainingLoadChronic", "chronicLoad", "dailyTrainingLoadChronic",
        "dailyTrainingLoadChronicValue", "chronicTrainingLoadValue"
    )) ?: v4FindNum(lbRoot, listOf("chronicTrainingLoad", "chronicLoad", "dailyTrainingLoadChronic"))
    val ratio = TrainingSafety.loadRatio(tsRoot) ?: TrainingSafety.loadRatio(lbRoot)
    val vo2 = v4FindNum(tsRoot, listOf("vo2Max", "vo2MaxValue", "vo2MaxPreciseValue", "vo2MaxRunning", "vo2MaxCycling", "vo2MaxCyclingPreciseValue", "vo2MaxRunningPreciseValue"))
        ?: v4FindNum(lbRoot, listOf("vo2Max", "vo2MaxValue", "vo2MaxPreciseValue"))
        ?: vo2Fallback
    val focus = GarminFocusSync.current(garmin)
    val cached = garmin.optBoolean("trainingFocusCached") || !garmin.optBoolean("connected")
    return V4TrainingSummary(
        label = if (rawStatus.isBlank() && acute == null && activities.length() == 0) "暂无数据" else label,
        desc = desc,
        tone = v4TrainingToneCode(rawStatus),
        acute = acute, chronic = chronic, ratio = ratio, vo2 = vo2,
        focus = focus, focusCached = cached
    )
}

@Composable
private fun V4FocusBars(focus: GarminFocus, dark: Boolean) {
    val c = MiuixTheme.colorScheme
    val max = focus.bands.maxOf { maxOf(it.load ?: 0.0, it.max ?: 0.0) }.coerceAtLeast(1.0)
    val kinds = listOf(LoadKind.LOW, LoadKind.HIGH, LoadKind.ANAEROBIC)
    val labels = kinds.map { it.label }
    val colors = kinds.map { it.tint(dark) }
    val edge = c.onBackground.copy(alpha = .6f)
    val track = c.onBackground.copy(alpha = .08f)
    focus.bands.forEachIndexed { i, band ->
        val tint = colors[i]
        val lower = band.min
        val upper = band.max
        Spacer(Modifier.height(13.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(tint))
            Spacer(Modifier.width(6.dp))
            Text(labels[i], color = c.onBackground, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.width(8.dp))
            Text(if (lower != null && upper != null) "目标 ${v4NumText(lower)}–${v4NumText(upper)}" else "",
                color = c.onBackgroundVariant, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text(band.load?.let { v4NumText(it) } ?: "—", color = c.onBackground, fontSize = 15.sp,
                fontWeight = FontWeight.Bold)
        }
        val amount = animateFloatAsState(((band.load ?: 0.0) / max).toFloat(), spring(.9f, 335f), label = "Garmin load")
        Canvas(Modifier.fillMaxWidth().height(16.dp)) {
            val y = center.y
            val width = size.width - 10.dp.toPx()
            val left = 5.dp.toPx()
            val end = left + width
            val start = Offset(left, y)
            drawLine(track, start, Offset(end, y), 7.dp.toPx(), cap = StrokeCap.Round)
            if (band.load != null && band.load > 0) {
                drawLine(tint, start, Offset(left + width * amount.value.coerceIn(0f, 1f), y),
                    7.dp.toPx(), cap = StrokeCap.Round)
            }
            if (lower != null && upper != null) {
                val a = left + (width * lower / max).toFloat()
                val b = left + (width * upper / max).toFloat()
                drawRoundRect(edge, Offset(a, y - 6.dp.toPx()), Size((b - a).coerceAtLeast(1f), 12.dp.toPx()),
                    CornerRadius(3.dp.toPx()), style = Stroke(1.dp.toPx()))
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    Text("方框为佳明目标区间，— 表示缺少读数。",
        color = c.onBackgroundVariant, fontSize = 11.sp, lineHeight = 16.sp)
}

@Composable
fun V4TrainingStatusScreen(
    store: PaceStore,
    dark: Boolean,
    backdrop: LayerBackdrop?,
    profile: Profile,
    garminState: JSONObject,
    activities: JSONArray,
    health: JSONArray,
    syncing: Boolean,
    onSync: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    val records = remember(store.data, health) { v4MergedHealth(store, health) }
    val vo2Fallback = records.mapNotNull { it.optDouble("vo2", Double.NaN).takeIf { v -> v.isFinite() && v > 0 } }.lastOrNull()
    val m = remember(garminState, activities, profile, vo2Fallback) {
        v4TrainingSummary(garminState, activities, vo2Fallback)
    }
    LazyColumn(
        Modifier.fillMaxSize().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 36.dp)
    ) {
        item {
            FoldSection("当前状态", icon = V4IconKind.Run, summary = m.label) {
                V4Card(dark, padding = 14.dp) {
                    val matrixTint = when (m.tone) {
                        "amber" -> PaceN.Warning
                        "green" -> PaceN.Success
                        "red" -> null
                        else -> c.onBackgroundVariant
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PaceGlyphMatrix(
                            if (m.tone == "red") PaceMatrixGlyph.Live else PaceMatrixGlyph.Pulse,
                            Modifier.size(64.dp),
                            signal = m.tone == "red",
                            tint = if (m.tone == "red") null else matrixTint,
                            wakeKey = "status:${m.tone}:${m.label}"
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                m.label,
                                color = if (m.tone == "red") PaceN.accentText(dark) else c.onBackground,
                                style = PaceT.Subheading.copy(fontSize = 18.sp), fontWeight = FontWeight.Medium
                            )
                            if (m.tone != "none") Text(m.desc, color = c.onBackgroundVariant, style = PaceT.Caption, modifier = Modifier.padding(top = 2.dp))
                        }
                        if (m.tone != "none") {
                            V4StatusPill(m.tone, when (m.tone) { "green" -> "高效"; "amber" -> "关注"; "red" -> "恢复"; "blue" -> "稳定"; else -> null })
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        V4Tile(Modifier.weight(1f).fillMaxHeight(), dark, 10.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PaceDotIcon(PaceDotGlyph.Download, c.onBackgroundVariant, Modifier.size(15.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("近期负荷", color = c.onBackgroundVariant, style = PaceT.Micro, maxLines = 1)
                            }
                            Text(if (m.acute == null) "—" else v4NumText(m.acute), color = c.onBackground,
                                style = PaceT.MonoBold.copy(fontSize = 17.sp), maxLines = 1)
                            Text(if (m.ratio == null) "急性 / 慢性" else "负荷比 ${v4Dp(m.ratio.toFloat(), 2)}",
                                color = c.onBackgroundVariant, style = PaceT.Micro, maxLines = 1)
                        }
                        V4Tile(Modifier.weight(1f).fillMaxHeight(), dark, 10.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PaceDotIcon(PaceDotGlyph.Clock, c.onBackgroundVariant, Modifier.size(15.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("慢性负荷", color = c.onBackgroundVariant, style = PaceT.Micro, maxLines = 1)
                            }
                            Text(if (m.chronic == null) "—" else v4NumText(m.chronic), color = c.onBackground,
                                style = PaceT.MonoBold.copy(fontSize = 17.sp), maxLines = 1)
                            Text("近 4 周基础", color = c.onBackgroundVariant, style = PaceT.Micro, maxLines = 1)
                        }
                        V4Tile(Modifier.weight(1f).fillMaxHeight(), dark, 10.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PaceDotIcon(PaceDotGlyph.Heart, c.onBackgroundVariant, Modifier.size(15.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("预估摄氧量", color = c.onBackgroundVariant, style = PaceT.Micro, maxLines = 1)
                            }
                            Text(if (m.vo2 == null) "—" else v4NumText(m.vo2, 0), color = c.onBackground,
                                style = PaceT.MonoBold.copy(fontSize = 17.sp), maxLines = 1)
                            Text("ml/kg/min", color = c.onBackgroundVariant, style = PaceT.Micro, maxLines = 1)
                        }
                    }
                    if (m.ratio != null) {
                        Spacer(Modifier.height(8.dp))
                        V4StatusLine(
                            when {
                                m.ratio > 1.3 -> "急性负荷高于慢性负荷，近期训练偏激进，注意安排恢复。"
                                m.ratio < 0.8 -> "急性负荷低于慢性负荷，处于恢复或减量阶段。"
                                else -> "急性负荷与慢性负荷处于合理范围，可稳定推进。"
                            }, dark
                        )
                    }
                }
            }
        }
        item {
            FoldSection("训练重点", icon = V4IconKind.Zones) {
                V4Card(dark, padding = 14.dp) {
                    val focus = m.focus
                    val connected = garminState.optBoolean("connected")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(focus?.title ?: "暂无训练重点", color = c.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            val subtitle = focus?.let {
                                listOfNotNull(
                                    if (m.focusCached) "上次缓存" else "佳明 · 近 4 周",
                                    it.date?.let { date -> "截至 $date" } ?: garminState.optString("trainingFocusSynced")
                                        .takeIf { value -> value.isNotBlank() }?.let { value -> "同步于 $value" }
                                ).joinToString("  ")
                            }.orEmpty()
                            if (subtitle.isNotBlank()) Text(subtitle, color = c.onBackgroundVariant,
                                style = PaceT.Caption, modifier = Modifier.padding(top = 3.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        V4Button(when { syncing -> "同步中…"; connected -> "同步"; else -> "连接佳明" },
                            enabled = !syncing, compact = true, primary = false, dark = dark, onClick = onSync)
                    }
                    if (focus != null) V4FocusBars(focus, dark)
                }
            }
        }
        item {
            FoldSection("每日训练负荷", right = "查看记录", onRight = onOpenHistory, icon = V4IconKind.Trend) {
                V4Card(dark, padding = 14.dp) {
                    DailyLoadChart(activities, dark)
                }
            }
        }
        item { V4FooterNote("数据不构成医疗诊断。") }
    }
}

@Composable
fun V4CoachScreen(
    store: PaceStore,
    dark: Boolean,
    backdrop: LayerBackdrop?,
    profile: Profile,
    today: PlanDay,
    weeks: List<PlanWeek>,
    todayWeek: Int,
    garminState: JSONObject,
    activities: JSONArray,
    health: JSONArray,
    onOpenAi: () -> Unit,
    onOpenTrainingStatus: () -> Unit,
    onRecovery: () -> Unit,
    onSyncPredictions: () -> Unit,
    syncing: Boolean,
    onOpenTraining: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    val rec = PlanEngine.recordForDate(store.data, today.iso)
    val ev = if (rec != null && PlanEngine.hasMetrics(rec)) PlanEngine.evaluate(profile, rec) else null
    val records = remember(store.data, health) { v4MergedHealth(store, health) }
    val vo2Fallback = records.mapNotNull { it.optDouble("vo2", Double.NaN).takeIf { v -> v.isFinite() && v > 0 } }.lastOrNull()
    val m = remember(garminState, activities, profile, vo2Fallback) {
        v4TrainingSummary(garminState, activities, vo2Fallback)
    }
    val aiKey = store.data.optJSONObject("ai")?.optString("apiKey", "") ?: ""
    val status = today.dynStatus ?: ev?.status ?: "none"
    val aiSummary = store.data.optString("aiSummary", "").takeIf {
        it.isNotBlank() && !today.isNotice && today.dynStatus !in setOf("amber", "red") &&
            !today.adjustedManual && !it.contains(today.role) && !it.contains(today.workoutDescription)
    }.orEmpty()
    val currentWeek = weeks.getOrNull(todayWeek)
    val doneDays = currentWeek?.days?.count { !it.isNotice && store.done(it.iso) } ?: 0

    LazyColumn(
        Modifier.fillMaxSize().imePadding().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 112.dp)
    ) {
        item {
            FoldSection("今日建议", right = "记录恢复", onRight = onRecovery, icon = V4IconKind.Ai, summary = when (status) {
                "green" -> "恢复正常"; "amber" -> "调整训练"; "red" -> "恢复优先"; else -> "待记录 HRV / 静息心率"
            }) {
                PaceFeaturePanel(backdrop, dark) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(when {
                                status == "red" -> "恢复优先"
                                today.isNotice -> today.role
                                today.isRestDay -> "今天是休息日"
                                status == "green" -> "恢复正常"
                                status == "amber" -> "降低强度"
                                else -> "先记录恢复数据"
                            }, color = c.onBackground, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            val coachDesc = when {
                                status == "none" -> ""
                                today.isNotice && status in setOf("red", "amber") -> today.dynReasons.joinToString("；")
                                else -> today.dynDetail.ifBlank { baseDesc(ev) }
                            }
                            if (coachDesc.isNotBlank()) Text(coachDesc, color = c.onBackgroundVariant,
                                style = PaceT.Caption, modifier = Modifier.padding(top = 3.dp))
                        }
                        if (status == "red" || status == "amber") {
                            PaceDotIcon(
                                PaceDotGlyph.Alert,
                                if (status == "red") PaceN.accentText(dark) else PaceN.Warning,
                                Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        V4StatusPill(status, if (status == "green") "绿灯 · 恢复正常" else null)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onRecovery)
                        .padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf("hrv" to profile.baseHrv, "rhr" to profile.baseRhr).forEach { (key, base) ->
                            val isHrv = key == "hrv"
                            val reading = TrainingSafety.metric(rec, key)?.roundToInt()
                            val diff = if (reading != null && base > 0) reading - base else null
                            val value = reading?.let { if (isHrv) "$it ms" else "$it bpm" } ?: "未记录"
                            val manual = rec?.optJSONObject("_manual")?.optBoolean(key) == true
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    PaceDotIcon(
                                        if (isHrv) PaceDotGlyph.HrvWave else PaceDotGlyph.Heart,
                                        healthColor(key, dark), Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isHrv) "HRV" else "静息心率", color = c.onBackgroundVariant, fontSize = 11.sp)
                                    if (manual) Text(" · 手填", fontSize = 10.sp, color = c.primary)
                                }
                                Text(value, color = c.onBackground, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                val change = when {
                                    diff == null -> ""
                                    diff > 0 -> "  ·  +$diff"
                                    diff < 0 -> "  ·  $diff"
                                    else -> "  ·  持平"
                                }
                                Text(if (base > 0) "个人基准 $base$change" else "未设基准", color = c.onBackgroundVariant, fontSize = 11.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surfaceContainerHigh.copy(alpha = 0.55f)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (today.isNotice) PaceDotIcon(PaceDotGlyph.Calendar, c.onBackground, Modifier.size(28.dp))
                        else PaceSportBadge(today.items.firstOrNull()?.type, dark)
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (today.isNotice) "${profile.goal} · ${profile.goalDate}"
                                else if (today.adjustedManual) "${today.calendarTitle}暂缓 · ${today.role}" else today.role, color = c.onBackground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            if (!today.isRestDay && today.workoutDescription != today.role) {
                                Text(today.workoutDescription, color = c.onBackgroundVariant, fontSize = 11.sp,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        V4Button(when {
                            today.isNotice -> if (weeks.isEmpty()) "设置目标" else "查看计划"
                            store.done(today.iso) -> "已完成"
                            today.isRestDay -> "查看安排"
                            else -> "去训练"
                        }, compact = true, primary = !store.done(today.iso), dark = dark) { onOpenTraining() }
                    }
                    dayTrainingTarget(today, profile)?.let {
                        Text(it, color = c.primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                    }
                    if (currentWeek != null && !today.isNotice) Row(Modifier.padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text("本周已完成 $doneDays 天", color = c.onBackgroundVariant, fontSize = 12.sp)
                        Spacer(Modifier.width(18.dp))
                        currentWeek.days.forEach { d ->
                            val done = !d.isNotice && store.done(d.iso)
                            Box(Modifier.weight(1f).padding(horizontal = 2.dp).height(6.dp)
                                .background(if (done) PaceN.display(dark) else PaceN.border(dark)))
                        }
                    }
                }
            }
        }
        item { GarminPredictionCard(garminState, profile.goal, dark, syncing, onSyncPredictions) }
        item {
            FoldSection("训练状态", right = "查看详情", onRight = onOpenTrainingStatus, icon = V4IconKind.TrainingLoad, summary = m.label) {
                V4Card(dark, padding = 13.dp, onClick = onOpenTrainingStatus) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.label, color = c.onBackground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            if (m.tone != "none") Text(m.desc, color = c.onBackgroundVariant, style = PaceT.Caption)
                        }
                        V4TopChevron()
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        V4Tile(Modifier.weight(1f).fillMaxHeight(), dark, 9.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PaceDotIcon(PaceDotGlyph.Download, c.onBackgroundVariant, Modifier.size(14.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("近期负荷", color = c.onBackgroundVariant, style = PaceT.Micro, maxLines = 1)
                            }
                            Text(if (m.acute == null) "—" else v4NumText(m.acute), color = c.onBackground,
                                style = PaceT.MonoBold.copy(fontSize = 14.sp), maxLines = 1)
                        }
                        V4Tile(Modifier.weight(1f).fillMaxHeight(), dark, 9.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PaceDotIcon(PaceDotGlyph.Grid, c.onBackgroundVariant, Modifier.size(14.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("训练重点", color = c.onBackgroundVariant, style = PaceT.Micro, maxLines = 1)
                            }
                            Text(m.focus?.let { if (m.focusCached) "${it.title}（缓存）" else it.title } ?: "待同步",
                                color = c.onBackground, style = PaceT.Caption.copy(fontWeight = FontWeight.Medium),
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        V4Tile(Modifier.weight(1f).fillMaxHeight(), dark, 9.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PaceDotIcon(PaceDotGlyph.Heart, c.onBackgroundVariant, Modifier.size(14.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("摄氧量", color = c.onBackgroundVariant, style = PaceT.Micro, maxLines = 1)
                            }
                            Text(if (m.vo2 == null) "—" else v4NumText(m.vo2, 0), color = c.onBackground,
                                style = PaceT.MonoBold.copy(fontSize = 14.sp), maxLines = 1)
                        }
                    }
                }
            }
        }
        item {
            FoldSection("AI 教练", icon = V4IconKind.Ai, summary = aiSummary) {
                V4Card(dark, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.Top) {
                        Box(Modifier.size(30.dp).clip(RoundedCornerShape(PaceN.BlockRadius)).border(1.dp, PaceN.borderVisible(dark), RoundedCornerShape(PaceN.BlockRadius)), contentAlignment = Alignment.Center) {
                            PaceDotIcon(PaceDotGlyph.Star, c.onBackground, Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                aiSummary.ifEmpty {
                                    if (aiKey.isEmpty()) "配置 DeepSeek API Key 后生成训练建议。"
                                    else "生成今日训练建议。"
                                },
                                color = if (aiSummary.isEmpty()) c.onBackgroundVariant else c.onBackground,
                                fontSize = 12.sp, lineHeight = 18.sp
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    V4Button("打开 AI 教练中心", Modifier.fillMaxWidth(), primary = true, dark = dark, dot = PaceDotGlyph.Star) { onOpenAi() }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

private fun baseDesc(ev: EvalResult?): String = when (ev?.status) {
    "green" -> "恢复状态良好，按当前训练计划执行并关注训练感受。"
    "amber" -> "恢复一般，建议降低强度或缩短时长，避免高强度堆叠。"
    "red" -> "恢复不足，优先休息并留意疼痛反应。"
    else -> "同步佳明或记录今日恢复数据。"
}

// ---------------------------------------------------------------------------
// Settings
// ---------------------------------------------------------------------------

@Composable
fun V4SettingsScreen(
    store: PaceStore,
    dark: Boolean,
    backdrop: LayerBackdrop?,
    profile: Profile,
    template: TemplatePlan,
    connected: Boolean,
    garminState: JSONObject,
    syncing: Boolean,
    onSync: () -> Unit,
    onConnect: () -> Unit,
    onLogout: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenTemplate: () -> Unit,
    onOpenAi: () -> Unit,
    onTheme: (String) -> Unit,
    onOpenData: () -> Unit,
    onOpenHrZones: () -> Unit,
    onOpenTrainingStatus: () -> Unit,
    onMessage: (String) -> Unit
) {
    val c = MiuixTheme.colorScheme
    val theme = store.theme()
    val ai = store.data.optJSONObject("ai") ?: JSONObject()
    val hasAi = ai.optString("apiKey", "").isNotEmpty()
    val error = garminState.optString("error", "")
    val lastSync = garminState.optString("lastSync", "").replace("T", " ").take(16)

    LazyColumn(
        Modifier.fillMaxSize().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp)
    ) {
        item {
            V4SectionLabel("数据同步", icon = V4IconKind.Sync)
            V4Card(dark, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PaceIconBadge(V4IconKind.Sync, size = 36.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Garmin Connect 中国区", color = c.onBackground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            if (connected) garminSyncLabel(lastSync, LocalDate.now())
                            else "未连接",
                            color = c.onBackgroundVariant, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                        )
                    }
                    V4Button(if (syncing) "同步中…" else if (connected) "同步" else "连接", compact = true, enabled = !syncing, dark = dark) {
                        if (connected) onSync() else onConnect()
                    }
                }
                if (error.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    V4StatusLine("同步提示：$error", dark, PaceN.Accent)
                }
                if (connected) {
                    Spacer(Modifier.height(10.dp))
                    V4Divider()
                    Spacer(Modifier.height(8.dp))
                    Text("退出佳明账号", color = PaceN.Accent, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clickable { onLogout() }.padding(vertical = 4.dp))
                }
            }
        }
        item {
            V4SectionLabel("个人资料", icon = V4IconKind.Profile)
            V4Card(dark, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PaceIconBadge(V4IconKind.Profile, size = 36.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(profile.name, color = c.onBackground, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("${profile.goal} · ${profile.goalDate} · 阈值心率 ${profile.lthr} bpm", color = c.onBackgroundVariant, fontSize = 11.sp)
                    }
                    V4Button("编辑", compact = true, primary = false, dark = dark, onClick = onOpenProfile)
                }
                Spacer(Modifier.height(8.dp))
                V4Divider()
                V4InfoRow("训练模板", "E1 ${template.e1Min}m · E2 ${template.e2Min}m · 长课 ${template.longMin}m", onClick = onOpenTemplate, trailing = "")
            }
        }
        item {
            V4SectionLabel("训练状态", icon = V4IconKind.TrainingLoad)
            V4Card(dark, padding = 12.dp, onClick = onOpenTrainingStatus) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PaceIconBadge(V4IconKind.TrainingLoad, size = 36.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("训练状态", color = c.onBackground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                    V4TopChevron()
                }
            }
        }
        item {
            V4SectionLabel("AI 接入", icon = V4IconKind.Ai)
            V4Card(dark, padding = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PaceIconBadge(V4IconKind.Ai, size = 36.dp)
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text("DeepSeek AI 教练", color = c.onBackground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(if (hasAi) "已配置 · ${ai.optString("model", "deepseek-chat")}" else "未配置 API Key", color = c.onBackgroundVariant, fontSize = 11.sp)
                    }
                    V4Button("配置", compact = true, primary = false, dark = dark, onClick = onOpenAi)
                }
            }
        }
        item {
            FoldSection("外观", icon = V4IconKind.Theme) {
                V4Card(dark, padding = 12.dp) {
                    PaceSegmentedChoice(
                        options = listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色"),
                        selected = theme,
                        onSelect = onTheme
                    )
                }
            }
        }
        item {
            FoldSection("训练强度区间", right = "完整说明", onRight = onOpenHrZones, icon = V4IconKind.Zones, initiallyOpen = false, summary = "阈值 ${profile.lthr} bpm") {
                V4Card(dark, padding = 12.dp) {
                    val zones = listOf(
                        Triple("warm", "热身", "72–80%"),
                        Triple("e1", "轻松 E1", "77–82%"),
                        Triple("e2", "有氧 E2 / 长课", "83–87%"),
                        Triple("z3", "节奏", "91–95%"),
                        Triple("z4", "阈值", "96–99%"),
                        Triple("z5", "冲刺", "100–106%"),
                        Triple("rec", "恢复", "83–91%")
                    )
                    zones.forEachIndexed { idx, (key, label, pct) ->
                        if (idx > 0) V4Divider()
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(v4ZoneColor(idx + 1, dark)))
                            Spacer(Modifier.width(8.dp))
                            Text(label, color = c.onBackground, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            Text(pct, color = c.onBackgroundVariant, fontSize = 11.sp, modifier = Modifier.width(66.dp))
                            Text("${PlanEngine.hrText(profile, key)} bpm", color = c.onBackground, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
        item {
            V4SectionLabel("数据与备份", icon = V4IconKind.Backup)
            V4Card(dark, padding = 12.dp, onClick = onOpenData) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PaceIconBadge(V4IconKind.Backup, size = 36.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("数据备份与重置", color = c.onBackground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                    V4TopChevron()
                }
            }
        }
        item {
            V4SectionLabel("关于", icon = V4IconKind.Info)
            V4Card(dark, padding = 14.dp) {
                val context = LocalContext.current
                val packageName = context.packageName
                val version = remember(packageName) {
                    context.packageManager.getPackageInfo(packageName,
                        android.content.pm.PackageManager.PackageInfoFlags.of(0L)).versionName?.substringBefore("-preview")
                }
                var checking by remember { mutableStateOf(false) }
                var update by remember { mutableStateOf<PaceUpdateInfo?>(null) }
                var updateError by remember { mutableStateOf<String?>(null) }
                val scope = rememberCoroutineScope()
                fun check() {
                    if (checking) return
                    checking = true
                    updateError = null
                    scope.launch {
                        val result = PaceUpdater.checkLatest(version.orEmpty())
                        checking = false
                        result.onSuccess { update = it }
                            .onFailure { updateError = it.message ?: "检查失败" }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("PACE ELITE", color = c.onBackgroundVariant, style = PaceT.LabelBold)
                        Spacer(Modifier.height(1.dp))
                        Text("v${version ?: "—"}", color = PaceN.display(dark), style = PaceT.MonoBold.copy(fontSize = 20.sp))
                    }
                    V4Button(if (checking) "检查中…" else "检查更新", compact = true, primary = false,
                        dark = dark, enabled = !checking,
                        dot = if (checking) PaceDotGlyph.Bolt else PaceDotGlyph.Download) { check() }
                }
                val info = update
                if (info != null && info.updateAvailable) {
                    Spacer(Modifier.height(12.dp))
                    V4Divider()
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PaceGlyphMatrix(
                            PaceMatrixGlyph.Live, Modifier.size(34.dp),
                            signal = true, wakeKey = info.latest.version
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("NEW ${info.latest.version}", color = PaceN.accentText(dark), style = PaceT.MonoBold)
                            if (info.latest.name.isNotBlank()) {
                                Text(info.latest.name, color = c.onBackgroundVariant, style = PaceT.Caption,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    V4Button("前往 GitHub 更新", Modifier.fillMaxWidth(), primary = true, dark = dark,
                        dot = PaceDotGlyph.Download) {
                        if (!PaceUpdater.open(context, info)) onMessage("无法打开浏览器")
                    }
                } else if (info != null) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PaceDotIcon(PaceDotGlyph.Check, c.onBackgroundVariant, Modifier.size(17.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("已是最新版本", color = c.onBackgroundVariant, style = PaceT.Caption)
                    }
                } else if (updateError != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(updateError.orEmpty(), color = PaceN.accentText(dark), style = PaceT.Caption)
                }
            }
        }
    }
}

@Composable
fun V4HrZonesScreen(profile: Profile, dark: Boolean, backdrop: LayerBackdrop?) {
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
    LazyColumn(
        Modifier.fillMaxSize().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp)
    ) {
        item {
            V4Card(dark, padding = 12.dp, modifier = Modifier.padding(bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PaceIconBadge(V4IconKind.Zones, size = 36.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("阈值心率 LTHR ${profile.lthr} bpm", color = c.onBackground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("区间按 LTHR 自动计算，用于训练分段和佳明课表心率目标。", color = c.onBackgroundVariant, fontSize = 11.sp, lineHeight = 16.sp)
                    }
                }
            }
            FoldSection("心率分区明细", icon = V4IconKind.Zones) {
                V4Card(dark, padding = 12.dp) {
                    zones.forEachIndexed { idx, (key, label, pct) ->
                        if (idx > 0) V4Divider()
                        Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(v4ZoneColor(idx + 1, dark)))
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(label, color = c.onBackground, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text("${pct} LTHR", color = c.onBackgroundVariant, fontSize = 10.sp)
                            }
                            Text("${PlanEngine.hrText(profile, key)} bpm", color = c.primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            V4FooterNote("心率区间基于个人阈值心率；身体恢复不足时，避免按区间强行追强度。")
        }
    }
}

// ---------------------------------------------------------------------------
// Health helpers
// ---------------------------------------------------------------------------

private fun v4MergedHealth(store: PaceStore, health: JSONArray): List<JSONObject> {
    val map = sortedMapOf<String, JSONObject>()
    val gh = store.data.optJSONObject("garmin")?.optJSONArray("health") ?: health
    for (i in 0 until gh.length()) {
        val h = gh.optJSONObject(i) ?: continue
        val d = h.optString("date", ""); if (d.isEmpty()) continue
        map[d] = JSONObject(h.toString())
    }
    val daily = store.data.optJSONObject("daily")
    if (daily != null) {
        for (d in daily.keys()) {
            val rec = daily.optJSONObject(d) ?: continue
            if (!PlanEngine.hasMetrics(rec) && HEALTH_DEFS.none { v4JsonValue(rec, it.key) != null }) continue
            val merged = map[d] ?: JSONObject().put("date", d)
            for (k in rec.keys()) merged.put(k, rec.opt(k))
            merged.put("date", d)
            map[d] = merged
        }
    }
    return map.values.toList()
}

private fun v4HealthRange(records: List<JSONObject>, def: HealthDef): Pair<Float, Float> {
    if (def.key == "rhr") {
        val last = records.lastOrNull { v4JsonValue(it, "rhrLow") != null && v4JsonValue(it, "rhrHigh") != null }
        if (last != null) return v4JsonValue(last, "rhrLow")!!.toFloat() to v4JsonValue(last, "rhrHigh")!!.toFloat()
    }
    if (def.key == "hrv") {
        val last = records.lastOrNull { v4JsonValue(it, "hrvLow") != null && v4JsonValue(it, "hrvHigh") != null }
        if (last != null) return v4JsonValue(last, "hrvLow")!!.toFloat() to v4JsonValue(last, "hrvHigh")!!.toFloat()
    }
    return def.defaultRange
}

private fun v4HealthValue(v: Double, def: HealthDef): String = v4NumText(v, def.digits) + if (def.unit.isNotEmpty()) " ${def.unit}" else ""

private fun v4HealthStatus(value: Double?, range: Pair<Float, Float>): String = when {
    value == null -> "none"
    value < range.first || value > range.second -> "warn"
    else -> "ok"
}

private fun v4HealthSummary(records: List<JSONObject>, defs: List<HealthDef> = HEALTH_DEFS): String {
    var ok = 0; var warn = 0; var none = 0
    defs.forEach { def ->
        val value = records.lastOrNull { v4JsonValue(it, def.key) != null }?.let { v4JsonValue(it, def.key) }
        when (v4HealthStatus(value, v4HealthRange(records, def))) {
            "ok" -> ok++; "warn" -> warn++; else -> none++
        }
    }
    return when {
        records.isEmpty() -> "暂无健康数据"
        warn > 0 && none > 0 -> "$warn 项需关注 · $none 项缺失"
        warn > 0 -> "$warn 项指标需关注"
        none > 0 -> "部分指标缺失 · $ok 项在范围内"
        else -> "所有指标均在范围内"
    }
}

private fun v4HealthSeries(records: List<JSONObject>, def: HealthDef, days: Int): Pair<List<Float?>, List<String>> {
    val end = LocalDate.now()
    val start = end.minusDays((days - 1).toLong())
    val byDate = HashMap<String, JSONObject>()
    records.forEach { r -> byDate[r.optString("date", "")] = r }
    val values = ArrayList<Float?>()
    val labels = ArrayList<String>()
    var d = start
    while (!d.isAfter(end)) {
        val iso = d.toString()
        values += byDate[iso]?.let { v4JsonValue(it, def.key)?.toFloat() }
        labels += "${d.monthValue}/${d.dayOfMonth}"
        d = d.plusDays(1)
    }
    return values to labels
}

private fun v4HealthSeriesValid(records: List<JSONObject>, key: String, days: Int): List<Pair<String, Double>> {
    val end = LocalDate.now()
    val start = end.minusDays((days - 1).toLong())
    val list = mutableListOf<Pair<String, Double>>()
    records.forEach { r ->
        val d = r.optString("date", "")
        try {
            val ld = LocalDate.parse(d)
            if (!ld.isBefore(start) && !ld.isAfter(end)) v4JsonValue(r, key)?.let { list += d to it }
        } catch (_: Exception) {}
    }
    return list.sortedBy { it.first }
}

private fun v4ZoneColor(num: Int, dark: Boolean): Color = when (num) {
    1 -> PaceN.display(dark).copy(alpha = .30f)
    2 -> PaceN.display(dark).copy(alpha = .45f)
    3 -> PaceN.display(dark).copy(alpha = .60f)
    4 -> PaceN.display(dark).copy(alpha = .80f)
    else -> PaceN.Accent
}

@Composable
fun V4HealthScreen(
    store: PaceStore,
    dark: Boolean,
    backdrop: LayerBackdrop?,
    detailKey: String?,
    health: JSONArray,
    onDetailChange: (String?) -> Unit,
    onOpenDaily: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    val records = remember(store.data, health) { v4MergedHealth(store, health) }
    var rangeDays by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(30) }
    val overviewScroll = rememberLazyListState()
    val metricScroll = rememberScrollState()
    val slide = spring<IntOffset>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)

    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = PaceN.PageTop)) {
        Column(Modifier.fillMaxWidth()) {
            if (detailKey == null) V4SectionLabel("健康数据", icon = V4IconKind.Health)
            else Spacer(Modifier.height(4.dp))
            V4RangeChips(rangeDays) { rangeDays = it }
        }
        AnimatedContent(
            targetState = detailKey,
            modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
            transitionSpec = {
                val sign = when {
                    initialState == null -> 1
                    targetState == null -> -1
                    HEALTH_DEFS.indexOfFirst { it.key == targetState } >
                        HEALTH_DEFS.indexOfFirst { it.key == initialState } -> 1
                    else -> -1
                }
                // Metric pages share a transparent background. Keep their moving edges adjacent.
                (slideInHorizontally(slide) { it * sign } togetherWith
                    slideOutHorizontally(slide) { -it * sign }).using(null)
            },
            label = "healthDetailTransition"
        ) { detailState ->
            if (detailState == null) {
                LazyColumn(
                    Modifier.fillMaxSize().pullRebound(),
                    state = overviewScroll,
                    contentPadding = PaddingValues(top = 6.dp, bottom = 36.dp)
                ) {
                    item {
                        V4Card(dark, padding = 12.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(if (rangeDays == 1) "今日健康状态" else "近 ${rangeDays} 天健康状态", color = c.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    if (records.isNotEmpty()) Text(v4HealthSummaryRange(records, rangeDays), color = c.onBackgroundVariant, style = PaceT.Caption)
                                }
                                V4Button("记录恢复数据", compact = true, primary = false, dark = dark, onClick = onOpenDaily)
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                HEALTH_DEFS.forEach { def ->
                                    val value = v4RangeAverage(records, def.key, rangeDays)
                                    val range = v4HealthRange(records, def)
                                    val status = v4HealthStatus(value, range)
                                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                        V4HealthRing(def.key, value, range, healthColor(def.key, dark), 38.dp)
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            if (value == null) "—" else v4HealthValue(value, def),
                                            color = if (status == "warn") PaceN.accentText(dark) else c.onBackground,
                                            fontFamily = SpaceMono, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1
                                        )
                                        Text(def.short, color = c.onBackgroundVariant, fontSize = 9.sp)
                                        Spacer(Modifier.height(3.dp))
                                        V4TinyPill(
                                            when (status) { "ok" -> "正常"; "warn" -> "关注"; else -> "缺失" },
                                            when (status) { "ok" -> PaceN.Success; "warn" -> PaceN.accentText(dark); else -> c.onBackgroundVariant }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item {
                        V4SectionLabel("指标详情", icon = V4IconKind.Health)
                        HEALTH_DEFS.forEach { def ->
                            val value = v4RangeAverage(records, def.key, rangeDays)
                            val range = v4HealthRange(records, def)
                            val status = v4HealthStatus(value, range)
                            V4Card(dark, padding = 11.dp, modifier = Modifier.padding(bottom = 8.dp), onClick = { onDetailChange(def.key) }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    V4HealthRing(def.key, value, range, healthColor(def.key, dark), 34.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(def.label, color = c.onBackground, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                            Spacer(Modifier.width(6.dp))
                                            if (status == "warn") {
                                                PaceDotIcon(PaceDotGlyph.Alert, PaceN.accentText(dark), Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                            }
                                            V4TinyPill(
                                                when (status) { "ok" -> "在范围内"; "warn" -> "需关注"; else -> "暂无数据" },
                                                when (status) { "ok" -> PaceN.Success; "warn" -> PaceN.accentText(dark); else -> c.onBackgroundVariant }
                                            )
                                        }
                                        Spacer(Modifier.height(3.dp))
                                        Text("${if (rangeDays == 1) "今日数值" else "近 ${rangeDays} 天均值"} · 参考 ${v4NumText(range.first.toDouble())}–${v4NumText(range.second.toDouble())} ${def.unit}", color = c.onBackgroundVariant, fontSize = 11.sp)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            if (value == null) "—" else v4NumText(value, def.digits),
                                            color = if (status == "warn") PaceN.accentText(dark) else c.onBackground,
                                            fontFamily = SpaceMono, fontSize = 18.sp, fontWeight = FontWeight.Bold
                                        )
                                        if (def.unit.isNotEmpty()) Text(def.unit, color = c.onBackgroundVariant, fontSize = 10.sp)
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    V4TopChevron()
                                }
                            }
                        }
                    }
                    item {
                        V4FooterNote("不构成医疗诊断。")
                    }
                }
            } else {
                val def = HEALTH_DEFS.firstOrNull { it.key == detailState } ?: HEALTH_DEFS[0]
                val key = def.key
                val valid = v4HealthSeriesValid(records, key, rangeDays)
                val range = v4HealthRange(records, def)
                val avg = v4RangeAverage(records, key, rangeDays)
                val status = v4HealthStatus(avg, range)
                val series = v4HealthSeries(records, def, rangeDays)
                val values = series.first
                val labels = series.second
                val validVals = valid.map { it.second }
                val mn = validVals.minOrNull()
                val mx = validVals.maxOrNull()

                LazyColumn(
                    Modifier.fillMaxSize().pullRebound(),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 36.dp)
                ) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(metricScroll),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HEALTH_DEFS.forEach { item ->
                                PaceChoiceChip(item.label, selected = item.key == key, onClick = { onDetailChange(item.key) })
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        V4Card(dark, padding = 14.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${def.label} · ${if (rangeDays == 1) "今日数值" else "近 ${rangeDays} 天均值"}", color = c.onBackgroundVariant, fontSize = 12.sp)
                                    Row(verticalAlignment = Alignment.Bottom) {
                                        if (avg == null) {
                                            Text("—", color = c.onBackgroundVariant, style = PaceT.Mono.copy(fontSize = 28.sp))
                                        } else {
                                            Text(
                                                v4NumText(avg, def.digits),
                                                color = if (status == "warn") PaceN.accentText(dark) else PaceN.display(dark),
                                                style = PaceT.DisplaySmall.copy(fontSize = 40.sp, lineHeight = 42.sp)
                                            )
                                        }
                                        if (avg != null && def.unit.isNotEmpty()) {
                                            Spacer(Modifier.width(5.dp))
                                            Text(def.unit, color = c.onBackgroundVariant, fontSize = 13.sp, modifier = Modifier.padding(bottom = 7.dp))
                                        }
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    V4TinyPill(
                                        when (status) { "ok" -> "在范围内"; "warn" -> "需关注"; else -> "暂无数据" },
                                        when (status) { "ok" -> PaceN.Success; "warn" -> PaceN.accentText(dark); else -> c.onBackgroundVariant }
                                    )
                                    Spacer(Modifier.height(5.dp))
                                    Text("参考 ${v4NumText(range.first.toDouble())}–${v4NumText(range.second.toDouble())} ${def.unit}", color = c.onBackgroundVariant, fontSize = 10.sp)
                                }
                            }
                            FoldSection("趋势与区间", icon = V4IconKind.Trend, identity = "trend:$key") {
                                Spacer(Modifier.height(10.dp))
                                if (rangeDays <= 1) {
                                    Box(
                                        Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(14.dp)).background(c.surfaceContainerHigh.copy(alpha = 0.55f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("今日仅显示当日记录", color = c.onBackgroundVariant, fontSize = 12.sp)
                                            Spacer(Modifier.height(4.dp))
                                            Text("切换到 7 天查看趋势曲线", color = c.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                } else if (valid.isEmpty()) {
                                    Box(
                                        Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(14.dp))
                                            .background(c.surfaceContainerHigh.copy(alpha = .38f))
                                            .border(.7.dp, c.outline.copy(alpha = .45f), RoundedCornerShape(14.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("暂无足够数据，继续记录后显示趋势", color = c.onBackgroundVariant, fontSize = 12.sp)
                                    }
                                } else {
                                    V4LineChart(
                                        values, labels,
                                        if (status == "warn") PaceN.accentText(dark) else healthColor(key, dark),
                                        modifier = Modifier.fillMaxWidth().height(180.dp),
                                        reference = range, unit = def.unit,
                                        yFormat = { v -> v4NumText(v.toDouble(), def.digits) }
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                if (rangeDays <= 1) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        V4StatMini("今日记录", avg?.let { v4HealthValue(it, def) } ?: "—")
                                        V4StatMini("参考下限", v4NumText(range.first.toDouble()))
                                        V4StatMini("参考上限", v4NumText(range.second.toDouble()))
                                    }
                                } else {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        V4StatMini("区间均值", avg?.let { v4HealthValue(it, def) } ?: "—")
                                        V4StatMini("最低", mn?.let { v4HealthValue(it, def) } ?: "—")
                                        V4StatMini("最高", mx?.let { v4HealthValue(it, def) } ?: "—")
                                    }
                                }
                            }
                        }
                    }
                    item {
                        V4SectionLabel("历史记录", icon = V4IconKind.History)
                        V4Card(dark, padding = 0.dp) {
                            val history = valid.sortedByDescending { it.first }.take(14)
                            if (history.isEmpty()) {
                                Text(if (rangeDays == 1) "今天暂无记录" else "最近 ${rangeDays} 天暂无记录", color = c.onBackgroundVariant, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
                            } else {
                                FoldRows(history.size, "条记录", "health:$key:$rangeDays") { idx ->
                                    val (date, value) = history[idx]
                                    if (idx > 0) V4Divider()
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(date, color = c.onBackgroundVariant, fontSize = 11.sp, modifier = Modifier.width(88.dp))
                                        Text(v4HealthValue(value, def), color = c.onBackground, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                        val st = v4HealthStatus(value, range)
                                        V4TinyPill(if (st == "warn") "需关注" else "正常", if (st == "warn") PaceN.Warning else PaceN.Success)
                                    }
                                }
                            }
                        }
                        V4FooterNote(if (rangeDays == 1) "今天范围仅展示当日记录；切换到 7 天可查看趋势曲线。" else "图表为最近 ${rangeDays} 天趋势；平滑曲线用于观察方向，数值以记录为准。")
                    }
                }
            }
        }
    }
}

private fun v4RangeAverage(records: List<JSONObject>, key: String, days: Int): Double? {
    val valid = v4HealthSeriesValid(records, key, days)
    return if (valid.isEmpty()) null else valid.map { it.second }.average()
}

private fun v4HealthSummaryRange(records: List<JSONObject>, days: Int): String {
    var ok = 0; var warn = 0; var none = 0
    HEALTH_DEFS.forEach { def ->
        when (v4HealthStatus(v4RangeAverage(records, def.key, days), v4HealthRange(records, def))) {
            "ok" -> ok++; "warn" -> warn++; else -> none++
        }
    }
    val prefix = if (days == 1) "今天" else "近 ${days} 天"
    return when {
        records.isEmpty() -> "暂无健康数据"
        warn > 0 && none > 0 -> "$prefix · $warn 项需关注 · $none 项缺失"
        warn > 0 -> "$prefix · $warn 项指标需关注"
        none > 0 -> "$prefix · $ok 项在范围内"
        else -> "$prefix · 所有指标均在范围内"
    }
}

@Composable
private fun V4StatMini(label: String, value: String) {
    val c = MiuixTheme.colorScheme
    Column {
        Text(label, color = c.onBackgroundVariant, fontSize = 10.sp)
        Text(value, color = c.onBackground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ---------------------------------------------------------------------------
// History
// ---------------------------------------------------------------------------

private fun v4ActLocalDate(act: JSONObject): LocalDate? {
    val s = act.optString("date", "").ifEmpty { v4ActStart(act).take(10) }
    return try { LocalDate.parse(s) } catch (_: Exception) { null }
}

internal fun runningMeters(list: List<JSONObject>): Double =
    list.sumOf {
        if (v4ActivityCat(it) in setOf("run", "treadmill"))
            it.optDouble("distanceM", 0.0).takeIf { d -> d.isFinite() && d > 0 } ?: 0.0
        else 0.0
    }

@Composable
fun V4HistoryScreen(
    activities: JSONArray,
    dark: Boolean,
    backdrop: LayerBackdrop?,
    onOpenActivity: (JSONObject) -> Unit
) {
    val c = MiuixTheme.colorScheme
    var filter by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("all") }
    var group by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("month") }
    val acts = remember(activities) {
        (0 until activities.length()).mapNotNull { activities.optJSONObject(it) }
            .sortedByDescending { v4ActStart(it) }
    }
    val filtered = acts.filter { filter == "all" || v4ActivityCat(it) == filter }
    val groups: List<Pair<String, List<JSONObject>>> = when (group) {
        "year" -> filtered.groupBy { (v4ActLocalDate(it)?.year ?: 0).toString() }
            .entries.sortedByDescending { it.key }.map { (k, v) -> (if (k == "0") "未知年份" else "${k}年") to v }
        "week" -> filtered.groupBy { act ->
            val d = v4ActLocalDate(act)
            if (d == null) "0000-00-00" else d.minusDays((d.dayOfWeek.value - 1).toLong()).toString()
        }.entries.sortedByDescending { it.key }.map { (k, v) ->
            val label = try {
                val s = LocalDate.parse(k); val e = s.plusDays(6)
                "${s.year}年${s.monthValue}月${s.dayOfMonth}日 – ${e.monthValue}月${e.dayOfMonth}日"
            } catch (_: Exception) { "未知日期" }
            label to v
        }
        else -> filtered.groupBy { act ->
            val d = v4ActLocalDate(act)
            if (d == null) "0000-00" else "${d.year}-${d.monthValue.toString().padStart(2, '0')}"
        }.entries.sortedByDescending { it.key }.map { (k, v) ->
            val label = try { val d = LocalDate.parse("$k-01"); "${d.year}年${d.monthValue}月" } catch (_: Exception) { "未知日期" }
            label to v
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp)
    ) {
        item {
            Spacer(Modifier.height(2.dp))
            V4Chips(
                listOf(
                    "all" to "全部", "run" to "跑步", "treadmill" to "跑步机", "elliptical" to "椭圆机",
                    "bike" to "骑行", "strength" to "力量", "walk" to "步行", "swim" to "游泳", "yoga" to "瑜伽", "other" to "其他"
                ),
                filter
            ) { filter = it }
            Spacer(Modifier.height(8.dp))
            V4Chips(listOf("month" to "按月", "week" to "按周", "year" to "按年"), group) { group = it }
            Spacer(Modifier.height(4.dp))
        }
        if (groups.isEmpty()) {
            item {
                Spacer(Modifier.height(20.dp))
                V4Card(dark, padding = 22.dp) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        PaceGlyphMatrix(PaceMatrixGlyph.Clock, Modifier.size(68.dp), tint = c.onBackgroundVariant, wakeKey = "history-empty")
                        Spacer(Modifier.height(10.dp))
                        Text("暂无训练记录", color = c.onBackgroundVariant, style = PaceT.MonoBold)
                    }
                }
            }
        } else {
            items(groups.size, key = { "$group:$filter:${groups[it].first}" }) { idx ->
                val (label, list) = groups[idx]
                val totalSec = list.sumOf { it.optDouble("durationSec", 0.0) }
                val totalDist = list.sumOf { it.optDouble("distanceM", 0.0) }
                Column(Modifier.padding(top = 8.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(label, color = c.onBackground, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "${list.size} 次 · ${v4FmtDuration(totalSec)}" + if (totalDist > 0) " · 总距离 ${v4FmtDist(totalDist)}" else "",
                                color = c.onBackgroundVariant, fontSize = 11.sp
                            )
                        }
                        if (group != "year" && filter in listOf("all", "run", "treadmill")) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(if (group == "week") "周跑量" else "月跑量", color = c.onBackgroundVariant, fontSize = 11.sp)
                                Text("%.2f km".format(java.util.Locale.ROOT, runningMeters(list) / 1000),
                                    color = c.primary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    V4Card(dark, padding = 0.dp) {
                        FoldRows(list.size, "次训练", "$group:$filter:$label") { i ->
                            val act = list[i]
                            if (i > 0) V4Divider()
                            V4ActivityRow(act, dark, showDate = true) { onOpenActivity(act) }
                        }
                    }
                }
            }
            item { V4FooterNote("共 ${filtered.size} 条记录 · 点击任一条查看心率、配速、路线与分段详情") }
        }
    }
}

// ---------------------------------------------------------------------------
// Activity detail
// ---------------------------------------------------------------------------

private fun JSONObject.detailMetric(key: String) =
    optDouble(key, Double.NaN).takeIf { it.isFinite() && it > 0.0 } ?: 0.0

private fun v4DetailKpis(act: JSONObject): List<Triple<String, String, String>> {
    val out = mutableListOf<Triple<String, String, String>>()
    val dur = act.detailMetric("durationSec")
    val dist = act.detailMetric("distanceM")
    val avgHR = act.detailMetric("avgHR")
    val maxHR = act.detailMetric("maxHR")
    val avgSpeed = act.detailMetric("avgSpeed")
    val cat = v4ActivityCat(act)
    if (dur > 0) out += Triple("训练时长", v4FmtDuration(dur), "")
    if (dist > 0) out += Triple("距离", v4FmtDist(dist), "")
    if (cat == "run" || cat == "treadmill" || cat == "walk") {
        val pace = activityPace(act)?.let(::v4Pace) ?: "—"
        out += Triple("平均配速", pace, "/km")
    } else if (avgSpeed > 0.3) {
        out += Triple("平均速度", v4Dp((avgSpeed * 3.6).toFloat(), 1), "km/h")
    }
    if (avgHR > 0) out += Triple("平均心率", avgHR.roundToInt().toString(), "bpm")
    if (maxHR > 0) out += Triple("最大心率", maxHR.roundToInt().toString(), "bpm")
    if (act.detailMetric("calories") > 0) out += Triple("卡路里", act.detailMetric("calories").roundToInt().toString(), "kcal")
    if (act.detailMetric("load") > 0) out += Triple("训练负荷", act.detailMetric("load").roundToInt().toString(), "")
    if (act.detailMetric("teAerobic") > 0) out += Triple("有氧效果", v4Dp(act.detailMetric("teAerobic").toFloat(), 1), "")
    if (act.detailMetric("teAnaerobic") > 0) out += Triple("无氧效果", v4Dp(act.detailMetric("teAnaerobic").toFloat(), 1), "")
    if (act.detailMetric("cadence") > 0) {
        val steps = cat == "run" || cat == "treadmill" || cat == "walk"
        out += Triple(if (steps) "平均步频" else "平均踏频", act.detailMetric("cadence").roundToInt().toString(), if (steps) "步/分" else "rpm")
    }
    if (act.detailMetric("elevGain") > 0) out += Triple("累计爬升", act.detailMetric("elevGain").roundToInt().toString(), "m")
    if (act.detailMetric("vo2") > 0) out += Triple("最大摄氧量", v4Dp(act.detailMetric("vo2").toFloat(), 0), "ml/kg")
    if (out.isEmpty()) {
        out += Triple("训练时长", "—", "")
        out += Triple("距离", "—", "")
        out += Triple("平均心率", "—", "bpm")
    }
    return out
}

@Composable
private fun V4ChartCard(
    title: String, icon: PaceDotGlyph, right: String, dark: Boolean,
    values: List<Float?>, labels: List<String>, color: Color, series: ActivitySeries,
    yFormat: (Float) -> String = { it.roundToInt().toString() },
    unit: String = ""
) {
    val c = MiuixTheme.colorScheme
    var selected by androidx.compose.runtime.saveable.rememberSaveable(series, values) { mutableStateOf<Int?>(null) }
    val readout = selected?.let { index ->
        values.getOrNull(index)?.let { value ->
            val time = if (series.timed) v4TimeClock(series.seconds[index]) else "第 ${index + 1} 点"
            "$time · ${yFormat(value)} $unit"
        }
    }
    V4Card(dark, padding = 14.dp) {
        var open by androidx.compose.runtime.saveable.rememberSaveable(title) { mutableStateOf(true) }
        Row(Modifier.fillMaxWidth().foldTap(title, open) { open = !open; selected = null }.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            PaceDotIcon(icon, c.onBackground, Modifier.size(21.dp))
            Spacer(Modifier.width(8.dp))
            Text(title, color = c.onBackground, style = PaceT.BodySmall.copy(fontSize = 15.sp), fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Text(readout ?: right, color = if (readout == null) c.onBackgroundVariant else color, fontSize = 10.sp)
            Spacer(Modifier.width(8.dp))
            FoldIndicator(open)
        }
        PaceReveal(open) {
            Spacer(Modifier.height(8.dp))
            V4LineChart(
                values, labels, color,
                modifier = Modifier.fillMaxWidth().height(170.dp),
                yFormat = yFormat, showDots = values.size <= 32, unit = unit, xPositions = series.positions,
                selectedIndex = selected, onSelect = { selected = it }
            )
        }
    }
}

private fun lapLabel(lap: JSONObject, index: Int): String {
    val name = lap.optString("name", "")
    return when (lap.optString("intensityType").ifBlank { name }.uppercase()) {
        "WARMUP", "WARM_UP" -> "热身"
        "COOLDOWN", "COOL_DOWN" -> "冷身"
        "REST", "RECOVERY" -> "恢复"
        "INTERVAL", "WORK" -> "快段"
        else -> name.ifBlank { "分段 ${index + 1}" }
    }
}

// Keep the rendered snapshot while a child page is on top. Restoring the list against
// a temporary summary would clamp its scroll position before charts and laps reappear.
internal class DetailVisit(private val summary: JSONObject) {
    var state by mutableStateOf(ActivityDetailState(summary, loading = true))
        private set
    private var loadedConnection: Boolean? = null

    suspend fun load(loader: ActivityDetailLoader, connected: Boolean, force: Boolean = false) {
        if (!force && !state.loading && loadedConnection == connected) return
        loader.load(summary, connected, force = force) {
            state = it
            loadedConnection = connected
        }
    }
}

@Composable
internal fun V4ActivityDetailScreen(
    visit: DetailVisit,
    loader: ActivityDetailLoader,
    connected: Boolean,
    dark: Boolean,
    backdrop: LayerBackdrop?,
    lthr: Int
) {
    val c = MiuixTheme.colorScheme
    var request by remember(visit) { mutableIntStateOf(0) }
    val result = visit.state
    LaunchedEffect(visit, connected, request) {
        visit.load(loader, connected, force = request > 0)
    }
    val d = result.detail
    val loading = result.loading
    val act = d.optJSONObject("activity") ?: d
    val cat = v4ActivityCat(act)
    val catColor = v4CatColor(cat, dark)
    val samples = d.optJSONArray("samples") ?: JSONArray()
    val route = d.optJSONArray("route") ?: JSONArray()
    val splits = d.optJSONArray("splits") ?: JSONArray()
    val sets = d.optJSONArray("exerciseSets") ?: JSONArray()
    val strength = if (sets.length() > 0) key(sets) {
        produceState<StrengthReport?>(null) {
            value = withContext(Dispatchers.Default) { strengthReport(sets) }
        }.value
    } else null
    val series = remember(d) { ActivitySeries(samples) }
    val zones = remember(d, lthr) { v4Zones(d, series, lthr) }
    val labels = remember(series) {
        if (!series.timed || series.seconds.size < 2) emptyList() else {
            val start = series.seconds.first()
            val end = series.seconds.last()
            listOf(start, (start + end) / 2, end).map { v4TimeClock(it) }
        }
    }
    val hrMM = series.heartRate.bounds
    val paceMM = series.pace.bounds
    val cadMM = series.cadence.bounds
    val isRun = cat == "run" || cat == "treadmill"
    val isElliptical = cat == "elliptical"
    val hasLapCadence = remember(d, isElliptical) {
        (isElliptical || isRun) && (0 until splits.length()).any { (splits.optJSONObject(it)?.detailMetric("cadence") ?: 0.0) > 0 }
    }

    LazyColumn(
        Modifier.fillMaxSize().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp)
    ) {
        item {
            V4Card(dark, padding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PaceSportBadge(cat, dark)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(act.optString("name", "").ifEmpty { "训练详情" }, color = c.onBackground, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(2.dp))
                        Text(v4ActStart(act).replace("T", " ").take(16), color = c.onBackgroundVariant, fontSize = 11.sp)
                    }
                    V4TinyPill(v4CatLabel(cat), catColor)
                }
                Spacer(Modifier.height(12.dp))
                val dur = act.detailMetric("durationSec")
                val dist = act.detailMetric("distanceM")
                val hr = act.detailMetric("avgHR")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("时长", color = c.onBackgroundVariant, style = PaceT.Micro)
                        Text(if (dur > 0) v4FmtDuration(dur) else "—", color = c.onBackground,
                            style = PaceT.MonoBold.copy(fontSize = 16.sp))
                    }
                    Column {
                        Text("距离", color = c.onBackgroundVariant, style = PaceT.Micro)
                        Text(v4FmtDist(dist), color = c.onBackground, style = PaceT.MonoBold.copy(fontSize = 16.sp))
                    }
                    Column {
                        Text("平均心率", color = c.onBackgroundVariant, style = PaceT.Micro)
                        Text(if (hr > 0) "${hr.roundToInt()} bpm" else "—", color = c.onBackground,
                            style = PaceT.MonoBold.copy(fontSize = 16.sp))
                    }
                }
            }
        }
        if (result.notice.isNotEmpty()) {
            item {
                Spacer(Modifier.height(10.dp))
                V4StatusLine(result.notice, dark, if (result.failed) {
                    PaceN.Accent
                } else c.onBackgroundVariant)
            }
        }
        item {
            Spacer(Modifier.height(12.dp))
            V4SectionLabel(
                "关键指标",
                right = when {
                    !connected -> null
                    loading -> "加载中…"
                    result.failed -> "重试"
                    else -> "刷新明细"
                },
                onRight = if (loading || !connected) null else ({ request++ }),
                icon = V4IconKind.Info
            )
            val kpis = v4DetailKpis(act)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val rows = kpis.chunked(3)
                FoldRows(rows.size, "组指标", "kpi:${act.optString("id")}", limit = 2) { i ->
                    val row = rows[i]
                    if (i > 2) Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth().height(72.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (label, value, unit) ->
                            V4Tile(Modifier.weight(1f).fillMaxHeight(), dark, padding = 10.dp) {
                                Text(label, color = c.onBackgroundVariant, style = PaceT.Micro, maxLines = 1)
                                Spacer(Modifier.height(3.dp))
                                Text(value, color = c.onBackground, style = PaceT.MonoBold.copy(fontSize = 16.sp), maxLines = 1)
                                Spacer(Modifier.weight(1f))
                                Text(if (unit.isNotEmpty()) unit else " ", color = c.onBackgroundVariant, style = PaceT.Micro, maxLines = 1)
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f).fillMaxHeight()) }
                    }
                }
            }
        }
        if (hrMM != null) {
            item {
                Spacer(Modifier.height(12.dp))
                V4ChartCard(
                    "心率曲线", PaceDotGlyph.Heart, "${hrMM.first.roundToInt()}–${hrMM.second.roundToInt()} bpm", dark,
                    series.heartRate.values, labels, PaceN.display(dark),
                    series = series, yFormat = { it.roundToInt().toString() }, unit = "bpm"
                )
            }
        }
        if (zones.isNotEmpty()) {
            item {
                Spacer(Modifier.height(12.dp))
                FoldSection("心率分区", right = if (zones.first().estimated) "按阈值心率估算" else "佳明", icon = V4IconKind.Zones) {
                    V4Card(dark, padding = 14.dp) {
                        Row(Modifier.fillMaxWidth().height(12.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            zones.filter { it.percent > 0 }.forEach { z ->
                                val w = z.percent.toFloat().coerceAtLeast(Float.MIN_VALUE)
                                Box(Modifier.weight(w).fillMaxHeight().background(v4ZoneColor(z.zone, dark)))
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        zones.forEachIndexed { idx, z ->
                            if (idx > 0) V4Divider()
                            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(v4ZoneColor(z.zone, dark)))
                                Spacer(Modifier.width(8.dp))
                                Text(z.name, color = c.onBackground, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                val range = when {
                                    z.minHR > 0 && z.maxHR > 0 -> "${z.minHR.roundToInt()}–${z.maxHR.roundToInt()}"
                                    z.minHR > 0 -> "≥${z.minHR.roundToInt()}"
                                    z.maxHR > 0 -> "<${z.maxHR.roundToInt()}"
                                    else -> ""
                                }
                                if (range.isNotEmpty()) Text("$range bpm", color = c.onBackgroundVariant, fontSize = 10.sp, modifier = Modifier.width(84.dp))
                                Text("${z.percent.roundToInt()}%", color = c.onBackground, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(40.dp))
                                Text(if (z.seconds == 0.0 && z.percent > 0) "—" else v4FmtDuration(z.seconds), color = c.onBackgroundVariant, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }

        if (isRun) {
            if (paceMM != null) {
                item {
                    Spacer(Modifier.height(10.dp))
                    V4ChartCard(
                        "配速曲线", PaceDotGlyph.Pace, "${v4Pace(paceMM.first.toDouble())}–${v4Pace(paceMM.second.toDouble())} /km", dark,
                        series.pace.values, labels, PaceN.display(dark),
                        series = series, yFormat = { v4Pace(it.toDouble()) }, unit = "/km"
                    )
                }
            }
        }
        if (cadMM != null) {
            item {
                Spacer(Modifier.height(10.dp))
                val steps = isRun || cat == "walk"
                val unit = if (steps) "步/分" else "rpm"
                V4ChartCard(
                    if (steps) "步频曲线" else "踏频曲线", PaceDotGlyph.Cadence, "${cadMM.first.roundToInt()}–${cadMM.second.roundToInt()} $unit", dark,
                    series.cadence.values, labels, PaceN.display(dark),
                    series = series, yFormat = { it.roundToInt().toString() }, unit = unit
                )
            }
        }
        if (route.length() >= 2) {
            item {
                Spacer(Modifier.height(12.dp))
                FoldSection("运动路线", icon = V4IconKind.Route) {
                    V4Card(dark, padding = 14.dp) {
                        Text("GPS 轨迹", color = c.onBackgroundVariant, fontSize = 11.sp)
                        Spacer(Modifier.height(8.dp))
                        V4RouteMap(route, PaceN.display(dark), dark, Modifier.fillMaxWidth().height(200.dp))
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(PaceN.Success))
                            Spacer(Modifier.width(4.dp))
                            Text("起点", color = c.onBackgroundVariant, fontSize = 10.sp)
                            Spacer(Modifier.width(12.dp))
                            Box(Modifier.size(8.dp).clip(CircleShape).background(PaceN.Accent))
                            Spacer(Modifier.width(4.dp))
                            Text("终点", color = c.onBackgroundVariant, fontSize = 10.sp)
                            Spacer(Modifier.weight(1f))
                            Text("${route.length()} 个轨迹点", color = c.onBackgroundVariant, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
        if (splits.length() > 0) {
            item {
                Spacer(Modifier.height(12.dp))
                V4SectionLabel("分段", icon = V4IconKind.History)
                V4Card(dark, padding = 0.dp) {
                    Row(Modifier.fillMaxWidth().background(c.surfaceContainerHigh.copy(alpha = 0.55f)).padding(horizontal = 12.dp, vertical = 9.dp)) {
                        Text("#", color = c.onBackgroundVariant, fontSize = 10.sp, modifier = Modifier.width(22.dp))
                        Text("分段", color = c.onBackgroundVariant, fontSize = 10.sp, modifier = Modifier.weight(1.2f))
                        Text("用时", color = c.onBackgroundVariant, fontSize = 10.sp, modifier = Modifier.weight(1f))
                        if (isElliptical) {
                            if (hasLapCadence) Text("踏频", color = c.onBackgroundVariant, fontSize = 10.sp, modifier = Modifier.weight(1f))
                            Text("均心", color = c.onBackgroundVariant, fontSize = 10.sp, modifier = Modifier.weight(1f))
                        } else {
                            Text("距离", color = c.onBackgroundVariant, fontSize = 10.sp, modifier = Modifier.weight(1f))
                            Text("均心", color = c.onBackgroundVariant, fontSize = 10.sp, modifier = Modifier.weight(0.8f))
                            if (isRun && hasLapCadence) Text("步频", color = c.onBackgroundVariant, fontSize = 10.sp, modifier = Modifier.weight(.85f))
                            Text("配速", color = c.onBackgroundVariant, fontSize = 10.sp, modifier = Modifier.weight(1.1f))
                        }
                    }
                    FoldRows(splits.length(), "个分段", "splits:${act.optString("id")}") { i ->
                        val s = splits.optJSONObject(i) ?: return@FoldRows
                        V4Divider()
                        val dur = s.detailMetric("durationSec")
                        val dist = s.detailMetric("distanceM")
                        val hr = s.detailMetric("avgHR")
                        val sp = s.detailMetric("avgSpeed")
                        val pace = when {
                            sp > 0.3 -> v4Pace(1000.0 / sp)
                            dur > 0 && dist > 50 -> v4Pace(dur / (dist / 1000.0))
                            else -> "—"
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(s.optInt("index", i + 1).toString(), color = c.onBackgroundVariant, fontSize = 11.sp, modifier = Modifier.width(22.dp))
                            Text(lapLabel(s, i), color = c.onBackground, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1.2f))
                            Text(if (dur > 0) v4FmtDuration(dur) else "—", color = c.onBackground, fontSize = 11.sp, modifier = Modifier.weight(1f))
                            if (isElliptical) {
                                if (hasLapCadence) {
                                    val cadence = s.detailMetric("cadence")
                                    Text(if (cadence > 0) cadence.roundToInt().toString() else "—", color = c.onBackground, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                }
                                Text(if (hr > 0) hr.roundToInt().toString() else "—", color = c.onBackground, fontSize = 11.sp, modifier = Modifier.weight(1f))
                            } else {
                                Text(if (dist >= 1000) v4Dp((dist / 1000).toFloat(), 2) + "km" else "${dist.roundToInt()}m", color = c.onBackground, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                Text(if (hr > 0) hr.roundToInt().toString() else "—", color = c.onBackground, fontSize = 11.sp, modifier = Modifier.weight(0.8f))
                                if (isRun && hasLapCadence) Text(s.detailMetric("cadence").takeIf { it > 0 }?.roundToInt()?.toString() ?: "—", color = c.onBackground, fontSize = 11.sp, modifier = Modifier.weight(.85f))
                                Text(pace, color = c.onBackground, fontSize = 11.sp, modifier = Modifier.weight(1.1f))
                            }
                        }
                    }
                }
            }
        }
        if (strength != null && strength.count > 0) {
            item {
                val report = strength
                Spacer(Modifier.height(12.dp))
                FoldSection("力量训练", right = "${report.count} 组", icon = V4IconKind.Strength) {
                    V4Card(dark, padding = 14.dp) {
                        if (report.unknown < report.count) {
                            V4BodyHeatmap(report, dark, Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                        }
                        val note = when (report.unknown) {
                            report.count -> "暂无可识别的目标肌群，已保留动作记录。"
                            0 -> "按动作或类别估算肌群。未标注侧别时显示双侧。"
                            else -> "有 ${report.unknown} 组未计入热力图。未标注侧别时显示双侧。"
                        }
                        Text(note, color = c.onBackgroundVariant, fontSize = 11.sp)
                        Spacer(Modifier.height(8.dp))
                        report.groups.forEachIndexed { idx, g ->
                            if (idx > 0) V4Divider()
                            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(g.name, color = c.onBackground, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                val meta = buildString {
                                    append("${g.sets} 组")
                                    if (g.reps > 0) append(" · ${g.reps} 次")
                                    if (g.maxWeight > 0) append(" · 最大 ${v4NumText(g.maxWeight, 1)}kg")
                                    if (g.duration > 0) append(" · ${v4FmtDuration(g.duration)}")
                                }
                                Text(meta, color = c.onBackgroundVariant, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
        if (!loading && !result.failed && hrMM == null && cadMM == null && (!isRun || paceMM == null) && route.length() < 2 && splits.length() == 0 && zones.isEmpty() && sets.length() == 0) {
            item {
                Spacer(Modifier.height(12.dp))
                V4Card(dark, padding = 16.dp) {
                    Text("暂无更多训练明细", color = c.onBackgroundVariant, fontSize = 12.sp)
                    Spacer(Modifier.height(4.dp))
                    Text("可在连接佳明后刷新明细。可用指标取决于设备与活动类型。", color = c.onBackgroundVariant.copy(alpha = 0.8f), fontSize = 11.sp)
                }
            }
        }
    }
}
