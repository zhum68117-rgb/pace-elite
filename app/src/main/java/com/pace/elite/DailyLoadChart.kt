package com.pace.elite

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDate
import java.util.Locale
import kotlin.math.*

internal enum class LoadKind(val label: String, val light: Color, val dark: Color) {
    LOW("低强度有氧", Color(0xFF1A1A1A), Color(0xFFE8E8E8)),
    HIGH("高强度有氧", Color(0xB31A1A1A), Color(0xB3E8E8E8)),
    ANAEROBIC("无氧", Color(0x801A1A1A), Color(0x80E8E8E8)),
    UNKNOWN("未知", Color(0x591A1A1A), Color(0x59E8E8E8));

    fun tint(isDark: Boolean) = if (isDark) dark else light
}

internal data class LoadEntry(val activity: String, val load: Double?, val kind: LoadKind, val benefit: String)
internal data class LoadDay(val date: LocalDate, val entries: List<LoadEntry>) {
    val segments = entries.filter { it.load != null }.groupBy { it.kind }
        .mapValues { (_, items) -> items.sumOf { it.load!! } }
    val total = if (segments.isEmpty()) null else segments.values.sum()
}

// A bar represents the load of individual activities, not a breakdown inferred from the monthly totals.
private val unclassifiedChars = Regex("[^A-Z0-9一-龥]")
private fun benefit(code: String): Pair<LoadKind, String>? {
    val n = code.trim().uppercase(Locale.ROOT).replace(unclassifiedChars, "")
    if (n.isEmpty()) return null
    return when {
        n == "LOWAEROBIC" || n == "AEROBICLOW" || n == "低强度有氧" || n == "低有氧" -> LoadKind.LOW to "低强度有氧"
        n == "RECOVERY" || n == "AEROBICRECOVERY" || n == "恢复" || n == "恢复训练" -> LoadKind.LOW to "恢复"
        n == "BASE" || n == "AEROBICBASE" || n == "基础训练" || n == "基础" -> LoadKind.LOW to "基础训练"
        n == "HIGHAEROBIC" || n == "AEROBICHIGH" || n == "高强度有氧" || n == "高有氧" -> LoadKind.HIGH to "高强度有氧"
        n == "TEMPO" || n == "AEROBICTEMPO" || n == "节奏" || n == "节奏训练" -> LoadKind.HIGH to "节奏"
        n == "THRESHOLD" || n == "LACTATETHRESHOLD" || n == "乳酸阈值" || n == "阈值" -> LoadKind.HIGH to "阈值"
        n == "VO2MAX" || n == "最大摄氧量" -> LoadKind.HIGH to "最大摄氧量"
        n == "ANAEROBIC" || n == "无氧" || n == "无氧训练" -> LoadKind.ANAEROBIC to "无氧"
        n == "ANAEROBICCAPACITY" || n == "无氧能力" -> LoadKind.ANAEROBIC to "无氧能力"
        n == "SPRINT" || n == "SPRINTING" || n == "冲刺" -> LoadKind.ANAEROBIC to "冲刺"
        // 带前缀 / 组合的标签（如 TRAINING_EFFECT_LABEL_AEROBIC_BASE）按包含关系兜底
        n.contains("ANAEROBICCAPACITY") -> LoadKind.ANAEROBIC to "无氧能力"
        n.contains("ANAEROBIC") || n.contains("无氧") -> LoadKind.ANAEROBIC to "无氧"
        n.contains("SPRINT") || n.contains("冲刺") -> LoadKind.ANAEROBIC to "冲刺"
        n.contains("VO2") || n.contains("最大摄氧量") -> LoadKind.HIGH to "最大摄氧量"
        n.contains("THRESHOLD") || n.contains("阈值") -> LoadKind.HIGH to "阈值"
        n.contains("TEMPO") || n.contains("节奏") -> LoadKind.HIGH to "节奏"
        n.contains("HIGHAEROBIC") || n.contains("AEROBICHIGH") || n.contains("高强度有氧") -> LoadKind.HIGH to "高强度有氧"
        n.contains("RECOVERY") || n.contains("恢复") -> LoadKind.LOW to "恢复"
        n.contains("BASE") || n.contains("基础") -> LoadKind.LOW to "基础训练"
        n.contains("LOWAEROBIC") || n.contains("AEROBICLOW") || n.contains("低强度有氧") -> LoadKind.LOW to "低强度有氧"
        n.contains("AEROBIC") -> LoadKind.LOW to "低强度有氧"
        else -> null
    }
}

private fun trainingEffectNumber(o: JSONObject, vararg keys: String): Double? =
    keys.firstNotNullOfOrNull { k -> o.optDouble(k, Double.NaN).takeIf { it.isFinite() && it > 0.0 } }

/**
 * 活动记录没有 trainingEffectLabel 时（例如椭圆机等 Garmin 只在详情里给标签的运动），
 * 用 Garmin 自己算出的有氧 / 无氧 Training Effect 数值换算主效益，而不是直接显示“未知”。
 * 分档参考 Garmin Connect：0.8–1.7 恢复 / 1.8–2.7 基础 / 2.8–3.7 节奏 / 3.8–4.7 阈值 / 4.8+ 最大摄氧量。
 */
internal fun benefitFromTrainingEffect(aerobic: Double?, anaerobic: Double?): Pair<LoadKind, String>? {
    val a = aerobic?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
    val an = anaerobic?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
    if (a == 0.0 && an == 0.0) return null
    if (an >= 2.0 && an >= a) return LoadKind.ANAEROBIC to "无氧"
    return when {
        a >= 4.8 -> LoadKind.HIGH to "最大摄氧量"
        a >= 3.8 -> LoadKind.HIGH to "阈值"
        a >= 2.8 -> LoadKind.HIGH to "节奏"
        a >= 1.8 -> LoadKind.LOW to "基础训练"
        else -> LoadKind.LOW to "恢复"
    }
}

private fun JSONObject.loadEntry(): LoadEntry {
    fun label(key: String) = (opt(key) as? String)?.let(::benefit)
    val focus = label("activityTrainingLoadFocus") ?: label("trainingLoadFocus") ?: label("trainingLoadType") ?: label("loadFocus")
    val primary = label("trainingEffectLabel") ?: label("trainingEffectLabelKey") ?: label("primaryBenefit")
    // Generic effect messages and numerical effect scores are not primary benefit categories.
    val category = when {
        focus != null && primary?.first == focus.first -> primary
        focus != null -> focus
        primary != null -> primary
        else -> listOfNotNull(label("aerobicTrainingEffectMessage"), label("anaerobicTrainingEffectMessage"))
            .distinctBy { it.first }.singleOrNull()
    } ?: benefitFromTrainingEffect(
        trainingEffectNumber(this, "teAerobic", "aerobicTrainingEffect", "trainingEffect"),
        trainingEffectNumber(this, "teAnaerobic", "anaerobicTrainingEffect")
    )
    val load = listOf("load", "trainingLoad", "activityTrainingLoad").firstNotNullOfOrNull {
        optDouble(it, Double.NaN).takeIf { n -> n.isFinite() && n >= 0 }
    }
    val name = sequenceOf("name", "activityName").mapNotNull { opt(it) as? String }
        .firstOrNull { it.isNotBlank() && it != "null" } ?: "训练活动"
    val km = optDouble("distanceM", Double.NaN) / 1000
    val distance = if (km.isFinite() && km > 0) " · %.2f km".format(Locale.ROOT, km) else ""
    return LoadEntry(name + distance, load, category?.first ?: LoadKind.UNKNOWN, category?.second ?: "未知")
}

internal fun dailyLoads(activities: JSONArray, end: LocalDate, days: Int): List<LoadDay> {
    require(days == 7 || days == 28)
    val start = end.minusDays(days - 1L)
    val byDate = List(days) { mutableListOf<LoadEntry>() }
    for (index in 0 until activities.length()) {
        val item = activities.optJSONObject(index) ?: continue
        val date = sequenceOf("date", "start", "startTimeLocal").firstNotNullOfOrNull { field ->
            (item.opt(field) as? String)?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
        } ?: continue
        if (date in start..end) byDate[(date.toEpochDay() - start.toEpochDay()).toInt()] += item.loadEntry()
    }
    return byDate.mapIndexed { index, entries -> LoadDay(start.plusDays(index.toLong()), entries) }
}

private val LocalDate.axisLabel get() = "$monthValue/$dayOfMonth"
private fun Double?.loadText() = this?.roundToLong()?.toString() ?: "—"

@Composable
internal fun DailyLoadChart(activities: JSONArray, dark: Boolean) {
    val c = MiuixTheme.colorScheme
    var count by rememberSaveable { mutableIntStateOf(7) }
    val today = LocalDate.now()
    val days = remember(activities, today, count) { dailyLoads(activities, today, count) }
    val last = days.indexOfLast { it.entries.isNotEmpty() }.takeIf { it >= 0 } ?: days.lastIndex
    var selected by remember(days) { mutableIntStateOf(last) }
    val day = days[selected]
    val total = days.mapNotNull { it.total }.takeIf { it.isNotEmpty() }?.sum()
    val missing = days.sumOf { d -> d.entries.count { it.load == null } }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("累计负荷", color = c.onBackgroundVariant, style = PaceT.Meta)
            Spacer(Modifier.height(4.dp))
            Text(total.loadText(), color = PaceN.display(dark), style = PaceT.HeroMono)
            Spacer(Modifier.height(2.dp))
            Text("${days.first().date.axisLabel} – ${today.axisLabel}", color = c.onBackgroundVariant, style = PaceT.Meta)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(7, 28).forEach { n ->
                val on = n == count
                Box(
                    Modifier.elasticPress(depth = .03f).clip(RoundedCornerShape(PaceN.ControlRadius))
                        .clickable(role = Role.Button) { count = n }.padding(horizontal = 10.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "$n 天", color = if (on) PaceN.display(dark) else c.onBackgroundVariant,
                        style = PaceT.Meta.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.Normal), maxLines = 1
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    if (total == null && missing == 0) {
        Text("近 $count 天没有已同步的活动。", color = c.onBackgroundVariant, style = PaceT.Body15)
        return
    }
    LoadColumns(days, selected, dark) { selected = it }
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf(LoadKind.ANAEROBIC, LoadKind.HIGH, LoadKind.LOW, LoadKind.UNKNOWN).forEach { kind ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(kind.tint(dark)))
                Spacer(Modifier.width(4.dp))
                Text(kind.label, color = c.onBackgroundVariant, style = PaceT.Meta)
            }
        }
    }
    if (missing > 0) Text("有 $missing 次活动未提供负荷，未计入累计值。", color = c.onBackgroundVariant, style = PaceT.Meta)
    PaceHairline(dark, Modifier.padding(vertical = 8.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "${day.date.monthValue} 月 ${day.date.dayOfMonth} 日", color = PaceN.display(dark),
            style = PaceT.ItemTitle, modifier = Modifier.weight(1f)
        )
        Text("当日负荷 ${day.total.loadText()}", color = PaceN.display(dark), style = PaceT.Value15)
    }
    if (day.entries.isEmpty()) {
        Text("当日没有已同步的活动", color = c.onBackgroundVariant, style = PaceT.Meta, modifier = Modifier.padding(top = 6.dp))
    }
    for (entry in day.entries) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(entry.kind.tint(dark)))
            Spacer(Modifier.width(7.dp))
            Column(Modifier.weight(1f)) {
                Text(entry.activity, color = c.onBackground, style = PaceT.Body15, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("训练效益 · ${entry.benefit}", color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1)
            }
            Spacer(Modifier.width(10.dp))
            Text(entry.load.loadText(), color = PaceN.display(dark), style = PaceT.Value15, maxLines = 1)
        }
    }
}

@Composable
private fun LoadColumns(days: List<LoadDay>, selected: Int, dark: Boolean, onSelect: (Int) -> Unit) {
    val c = MiuixTheme.colorScheme
    val peak = days.maxOf { it.total ?: 0.0 }
    val magnitude = 10.0.pow(floor(log10(max(1.0, peak / 4))))
    val step = ceil(listOf(1.0, 2.0, 2.5, 5.0, 10.0).firstOrNull { it * magnitude * 4 >= peak }?.times(magnitude) ?: peak / 4)
    val maxLoad = 4 * step
    val label = c.onBackgroundVariant
    val accent = c.primary
    val count = days.size
    val select by rememberUpdatedState(onSelect)
    Row(Modifier.fillMaxWidth()) {
        Column(Modifier.height(170.dp).padding(end = 6.dp), verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End) {
            for (tick in 4 downTo 0) Text((tick * step).loadText(), color = label, style = PaceT.Meta)
        }
        Column(Modifier.weight(1f)) {
            Canvas(Modifier.fillMaxWidth().height(170.dp).semantics {
                contentDescription = "每日训练负荷"
                stateDescription = "${days[selected].date} 负荷 ${days[selected].total.loadText()}"
                progressBarRangeInfo = ProgressBarRangeInfo(selected.toFloat(), 0f..days.lastIndex.toFloat(), days.size - 2)
                setProgress { onSelect(it.roundToInt().coerceIn(days.indices)); true }
            }.pointerInput(count) {
                detectTapGestures { select((it.x / size.width * count).toInt().coerceIn(days.indices)) }
            }.pointerInput(count) {
                detectHorizontalDragGestures { change, _ ->
                    select((change.position.x / size.width * count).toInt().coerceIn(days.indices))
                }
            }) {
                val top = 7.dp.toPx()
                val bottom = size.height - top
                val h = bottom - top
                val slot = size.width / count
                val w = min(23.dp.toPx(), slot * .67f)
                drawRoundRect(accent.copy(alpha = .10f), Offset(slot * selected, 0f), Size(slot, size.height),
                    CornerRadius(5.dp.toPx()))
                repeat(5) { i ->
                    val y = top + h * i / 4
                    drawLine(label.copy(alpha = .18f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                }
                days.forEachIndexed { i, day ->
                    val x = (i + .5f) * slot
                    val sum = day.total ?: return@forEachIndexed
                    if (sum <= 0.0) return@forEachIndexed
                    val y = bottom - (h * sum / maxLoad).toFloat()
                    val radius = CornerRadius(min(w / 2, bottom - y))
                    val left = x - w / 2
                    val mask = Path().apply {
                        addRoundRect(RoundRect(Rect(left, y, left + w, bottom), topLeft = radius, topRight = radius))
                    }
                    clipPath(mask) {
                        var base = bottom
                        for (kind in LoadKind.entries) {
                            val value = day.segments[kind] ?: continue
                            if (value <= 0.0) continue
                            val height = (h * value / maxLoad).toFloat()
                            drawRect(kind.tint(dark), Offset(left, base - height), Size(w, height))
                            base -= height
                        }
                    }
                }
                drawCircle(accent, 2.5.dp.toPx(), Offset(slot * (selected + .5f), bottom + 4.dp.toPx()))
            }
            Row(Modifier.fillMaxWidth()) {
                Text(days.first().date.axisLabel, color = label, style = PaceT.Meta)
                Text("点按或横滑查看", color = label, style = PaceT.Meta, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                Text(days.last().date.axisLabel, color = label, style = PaceT.Meta)
            }
        }
    }
}
