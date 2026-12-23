package com.pace.elite

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

/**
 * Activity detail, rebuilt as Screen → Section → Item/Atom.
 * Three sections: ActivityOverviewSection, PerformanceSection, ContextSection.
 * No cards, no gradients, no shadows; hierarchy comes from spacing, hairlines and type.
 */

@Composable
internal fun PaceHairline(dark: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(PaceN.border(dark)))
}

/** Section heading: 16dp dot icon + ALL CAPS Mono label + optional trailing text action. */
@Composable
internal fun PaceSectionHeader(
    title: String,
    icon: PaceDotGlyph,
    dark: Boolean,
    right: String? = null,
    onRight: (() -> Unit)? = null,
    rightColor: Color? = null
) {
    val c = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
            PaceDotIcon(icon, c.onBackgroundVariant, Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                title.uppercase(), color = c.onBackgroundVariant, style = PaceT.Meta,
                modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (!right.isNullOrBlank()) {
                Text(
                    right, color = rightColor ?: if (onRight != null) PaceN.display(dark) else c.onBackgroundVariant,
                    style = PaceT.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.then(
                        if (onRight == null) Modifier else Modifier.elasticPress()
                            .clip(RoundedCornerShape(PaceN.ControlRadius))
                            .clickable(role = Role.Button, onClick = onRight)
                    ).padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        PaceHairline(dark)
    }
}

@Composable
internal fun ActivityOverviewSection(
    act: JSONObject,
    cat: String,
    dark: Boolean,
    notice: String = "",
    failed: Boolean = false
) {
    val c = MiuixTheme.colorScheme
    val dur = act.detailMetric("durationSec")
    val dist = act.detailMetric("distanceM")
    val hr = act.detailMetric("avgHR")
    val title = act.optString("name", "").ifEmpty { "训练详情" }
    val meta = listOfNotNull(
        v4CatLabel(cat),
        v4ActStart(act).replace("T", " ").take(16).takeIf { it.isNotBlank() }
    ).joinToString("  ·  ")
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("ACTIVITY", v4ActivityDot(cat), dark)
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PaceSportBadge(cat, dark)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title, color = PaceN.display(dark), style = PaceT.HeroTitle,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                if (meta.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(meta, color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        PaceHairline(dark)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth()) {
            HeroValue("DURATION", if (dur > 0) v4FmtDuration(dur) else "—", dark, Modifier.weight(1f))
            HeroValue("DISTANCE", v4FmtDist(dist), dark, Modifier.weight(1f))
            HeroValue("AVG HR", if (hr > 0) "${hr.roundToInt()} bpm" else "—", dark, Modifier.weight(1f))
        }
        if (notice.isNotBlank()) {
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (failed) {
                    PaceDotIcon(PaceDotGlyph.Alert, PaceN.accentText(dark), Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    notice,
                    color = if (failed) PaceN.accentText(dark) else c.onBackgroundVariant,
                    style = PaceT.Meta
                )
            }
        }
    }
}

@Composable
private fun HeroValue(label: String, value: String, dark: Boolean, modifier: Modifier = Modifier) {
    val c = MiuixTheme.colorScheme
    Column(modifier.padding(end = 8.dp)) {
        Text(label, color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1)
        Spacer(Modifier.height(6.dp))
        Text(
            value, color = PaceN.display(dark), style = PaceT.HeroMono, maxLines = 1,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(
                minFontSize = 14.sp, maxFontSize = 20.sp, stepSize = 1.sp
            )
        )
    }
}

@Composable
internal fun PerformanceSection(
    dark: Boolean,
    kpis: List<Triple<String, String, String>>,
    kpiKey: String,
    series: ActivitySeries,
    labels: List<String>,
    zones: List<V4ZoneRow>,
    hrRange: Pair<Float, Float>?,
    paceRange: Pair<Float, Float>?,
    cadenceRange: Pair<Float, Float>?,
    showPace: Boolean,
    cadenceSteps: Boolean,
    cadenceUnit: String,
    rightAction: String? = null,
    onRight: (() -> Unit)? = null
) {
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("PERFORMANCE", PaceDotGlyph.TrainingLoad, dark, right = rightAction, onRight = onRight)
        Spacer(Modifier.height(20.dp))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            if (kpis.isNotEmpty()) StatGridItem(kpis, kpiKey, dark)
            if (hrRange != null || zones.isNotEmpty()) HeartRateItem(series, labels, zones, hrRange, dark)
            if (showPace && paceRange != null) MetricChartItem(
                title = "配速曲线",
                values = remember(series) { series.pace.values.map { it?.let { v -> -v } } },
                labels = labels,
                rangeText = "${v4Pace(paceRange.first.toDouble())}–${v4Pace(paceRange.second.toDouble())} /km",
                series = series, unit = "/km", dark = dark,
                yFormat = { v4Pace((-it).toDouble()) }
            )
            if (cadenceRange != null) MetricChartItem(
                title = if (cadenceSteps) "步频曲线" else "踏频曲线", values = series.cadence.values,
                labels = labels,
                rangeText = "${cadenceRange.first.roundToInt()}–${cadenceRange.second.roundToInt()} $cadenceUnit",
                series = series, unit = cadenceUnit, dark = dark,
                yFormat = { it.roundToInt().toString() }
            )
        }
    }
}

@Composable
private fun StatGridItem(kpis: List<Triple<String, String, String>>, key: String, dark: Boolean) {
    val c = MiuixTheme.colorScheme
    val rows = kpis.chunked(3)
    Column(Modifier.fillMaxWidth()) {
        Text("关键指标", color = PaceN.display(dark), style = PaceT.ItemTitle)
        Spacer(Modifier.height(12.dp))
        PaceHairline(dark)
        FoldRows(rows.size, "组指标", "kpi:$key", limit = 2) { i ->
            if (i > 0) PaceHairline(dark)
            val row = rows[i]
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                row.forEach { (label, value, unit) ->
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            label.uppercase(), color = c.onBackgroundVariant, style = PaceT.Meta,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(5.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                value, color = PaceN.display(dark), style = PaceT.Value15,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            if (unit.isNotBlank()) {
                                Spacer(Modifier.width(4.dp))
                                Text(unit, color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1)
                            }
                        }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun HeartRateItem(
    series: ActivitySeries,
    labels: List<String>,
    zones: List<V4ZoneRow>,
    range: Pair<Float, Float>?,
    dark: Boolean
) {
    val c = MiuixTheme.colorScheme
    var selected by rememberSaveable(series, series.heartRate.values) { mutableStateOf<Int?>(null) }
    val readout = selected?.let { index ->
        series.heartRate.values.getOrNull(index)?.let { value ->
            val time = if (series.timed) v4TimeClock(series.seconds[index]) else "第 ${index + 1} 点"
            "$time · ${value.roundToInt()} bpm"
        }
    }
    val rangeText = range?.let { "${it.first.roundToInt()}–${it.second.roundToInt()} bpm" }
        ?: if (zones.isNotEmpty() && zones.first().estimated) "按阈值心率估算" else "佳明"
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (range != null) "心率与分区" else "心率分区", color = PaceN.display(dark),
                style = PaceT.ItemTitle, modifier = Modifier.weight(1f), maxLines = 1
            )
            Text(readout ?: rangeText, color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (range != null) {
            Spacer(Modifier.height(12.dp))
            V4LineChart(
                series.heartRate.values, labels, PaceN.display(dark),
                modifier = Modifier.fillMaxWidth().height(170.dp),
                yFormat = { it.roundToInt().toString() }, showDots = series.heartRate.values.size <= 32,
                unit = "bpm", xPositions = series.positions,
                selectedIndex = selected, onSelect = { selected = it }
            )
        }
        if (zones.isNotEmpty()) {
            if (range != null) Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("HEART RATE ZONES", color = c.onBackgroundVariant, style = PaceT.Meta, modifier = Modifier.weight(1f))
                Text(if (zones.first().estimated) "按阈值心率估算" else "佳明", color = c.onBackgroundVariant, style = PaceT.Meta)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().height(8.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                zones.filter { it.percent > 0 }.forEach { z ->
                    Box(
                        Modifier.weight(z.percent.toFloat().coerceAtLeast(Float.MIN_VALUE))
                            .fillMaxHeight().background(v4ZoneColor(z.zone, dark))
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            zones.forEachIndexed { idx, z ->
                if (idx > 0) PaceHairline(dark)
                val zoneRange = when {
                    z.minHR > 0 && z.maxHR > 0 -> "${z.minHR.roundToInt()}–${z.maxHR.roundToInt()}"
                    z.minHR > 0 -> "≥${z.minHR.roundToInt()}"
                    z.maxHR > 0 -> "<${z.maxHR.roundToInt()}"
                    else -> ""
                }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(v4ZoneColor(z.zone, dark)))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        z.name, color = c.onBackground, style = PaceT.Body15,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                    if (zoneRange.isNotEmpty()) {
                        Text(
                            "$zoneRange bpm", color = c.onBackgroundVariant, style = PaceT.Meta,
                            maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.width(80.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        "${z.percent.roundToInt()}%", color = PaceN.display(dark), style = PaceT.Meta,
                        maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.width(40.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (z.seconds == 0.0 && z.percent > 0) "—" else v4FmtDuration(z.seconds),
                        color = c.onBackgroundVariant, style = PaceT.Meta,
                        maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.width(54.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricChartItem(
    title: String,
    values: List<Float?>,
    labels: List<String>,
    rangeText: String,
    series: ActivitySeries,
    unit: String,
    dark: Boolean,
    yFormat: (Float) -> String
) {
    val c = MiuixTheme.colorScheme
    var selected by rememberSaveable(series, values, title) { mutableStateOf<Int?>(null) }
    val readout = selected?.let { index ->
        values.getOrNull(index)?.let { value ->
            val time = if (series.timed) v4TimeClock(series.seconds[index]) else "第 ${index + 1} 点"
            "$time · ${yFormat(value)} $unit"
        }
    }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = PaceN.display(dark), style = PaceT.ItemTitle, modifier = Modifier.weight(1f), maxLines = 1)
            Text(readout ?: rangeText, color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(12.dp))
        V4LineChart(
            values, labels, PaceN.display(dark),
            modifier = Modifier.fillMaxWidth().height(170.dp),
            yFormat = yFormat, showDots = values.size <= 32, unit = unit, xPositions = series.positions,
            selectedIndex = selected, onSelect = { selected = it }
        )
    }
}

@Composable
internal fun ContextSection(
    dark: Boolean,
    actId: String,
    route: JSONArray,
    splits: JSONArray,
    isRun: Boolean,
    isElliptical: Boolean,
    hasLapCadence: Boolean,
    strength: StrengthReport?
) {
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("CONTEXT", PaceDotGlyph.Route, dark)
        Spacer(Modifier.height(20.dp))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            if (route.length() >= 2) RouteItem(route, dark)
            if (splits.length() > 0) SplitsItem(splits, actId, isRun, isElliptical, hasLapCadence, dark)
            if (strength != null && strength.count > 0) StrengthItem(strength, dark)
        }
    }
}

@Composable
private fun RouteItem(route: JSONArray, dark: Boolean) {
    val c = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(PaceN.BlockRadius)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("运动路线", color = PaceN.display(dark), style = PaceT.ItemTitle, modifier = Modifier.weight(1f))
            Text("${route.length()} 个轨迹点", color = c.onBackgroundVariant, style = PaceT.Meta)
        }
        Spacer(Modifier.height(12.dp))
        V4RouteMap(
            route, PaceN.display(dark), dark,
            Modifier.fillMaxWidth().height(200.dp).clip(shape).border(1.dp, PaceN.border(dark), shape)
        )
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(PaceN.display(dark)))
            Spacer(Modifier.width(6.dp))
            Text("起点", color = c.onBackgroundVariant, style = PaceT.Meta)
            Spacer(Modifier.width(16.dp))
            Box(Modifier.size(6.dp).clip(CircleShape).background(PaceN.Accent))
            Spacer(Modifier.width(6.dp))
            Text("终点", color = c.onBackgroundVariant, style = PaceT.Meta)
        }
    }
}

@Composable
private fun SplitsItem(
    splits: JSONArray,
    actId: String,
    isRun: Boolean,
    isElliptical: Boolean,
    hasLapCadence: Boolean,
    dark: Boolean
) {
    val c = MiuixTheme.colorScheme
    val divider = PaceN.border(dark)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("分段", color = PaceN.display(dark), style = PaceT.ItemTitle, modifier = Modifier.weight(1f))
            Text("${splits.length()}", color = c.onBackgroundVariant, style = PaceT.Meta)
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp)
                .drawBehind { drawLine(divider, Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), 1.dp.toPx()) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("#", color = c.onBackgroundVariant, style = PaceT.Meta, modifier = Modifier.width(22.dp))
            Text("分段", color = c.onBackgroundVariant, style = PaceT.Meta, modifier = Modifier.weight(1.2f))
            Text("用时", color = c.onBackgroundVariant, style = PaceT.Meta, modifier = Modifier.weight(1f))
            if (isElliptical) {
                if (hasLapCadence) Text("踏频", color = c.onBackgroundVariant, style = PaceT.Meta, modifier = Modifier.weight(1f))
                Text("均心", color = c.onBackgroundVariant, style = PaceT.Meta, modifier = Modifier.weight(1f))
            } else {
                Text("距离", color = c.onBackgroundVariant, style = PaceT.Meta, modifier = Modifier.weight(1f))
                Text("均心", color = c.onBackgroundVariant, style = PaceT.Meta, modifier = Modifier.weight(0.8f))
                if (isRun && hasLapCadence) Text("步频", color = c.onBackgroundVariant, style = PaceT.Meta, modifier = Modifier.weight(.85f))
                Text("配速", color = c.onBackgroundVariant, style = PaceT.Meta, modifier = Modifier.weight(1.1f))
            }
        }
        FoldRows(splits.length(), "个分段", "splits:$actId", limit = 3) { i ->
            val s = splits.optJSONObject(i) ?: return@FoldRows
            val dur = s.detailMetric("durationSec")
            val dist = s.detailMetric("distanceM")
            val hr = s.detailMetric("avgHR")
            val sp = s.detailMetric("avgSpeed")
            val pace = when {
                sp > 0.3 -> v4Pace(1000.0 / sp)
                dur > 0 && dist > 50 -> v4Pace(dur / (dist / 1000.0))
                else -> "—"
            }
            val metaColor = c.onBackgroundVariant
            Row(
                Modifier.fillMaxWidth().padding(vertical = 10.dp)
                    .drawBehind { drawLine(divider, Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), 1.dp.toPx()) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(s.optInt("index", i + 1).toString(), color = metaColor, style = PaceT.Meta, modifier = Modifier.width(22.dp))
                Text(
                    lapLabel(s, i), color = c.onBackground, style = PaceT.Meta,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1.2f)
                )
                Text(if (dur > 0) v4FmtDuration(dur) else "—", color = c.onBackground, style = PaceT.Meta, modifier = Modifier.weight(1f), maxLines = 1)
                if (isElliptical) {
                    if (hasLapCadence) Text(
                        s.detailMetric("cadence").takeIf { it > 0 }?.roundToInt()?.toString() ?: "—",
                        color = c.onBackground, style = PaceT.Meta, modifier = Modifier.weight(1f), maxLines = 1
                    )
                    Text(if (hr > 0) hr.roundToInt().toString() else "—", color = c.onBackground, style = PaceT.Meta, modifier = Modifier.weight(1f), maxLines = 1)
                } else {
                    Text(
                        if (dist >= 1000) v4Dp((dist / 1000).toFloat(), 2) + "km" else "${dist.roundToInt()}m",
                        color = c.onBackground, style = PaceT.Meta, modifier = Modifier.weight(1f), maxLines = 1
                    )
                    Text(if (hr > 0) hr.roundToInt().toString() else "—", color = c.onBackground, style = PaceT.Meta, modifier = Modifier.weight(0.8f), maxLines = 1)
                    if (isRun && hasLapCadence) Text(
                        s.detailMetric("cadence").takeIf { it > 0 }?.roundToInt()?.toString() ?: "—",
                        color = c.onBackground, style = PaceT.Meta, modifier = Modifier.weight(.85f), maxLines = 1
                    )
                    Text(pace, color = c.onBackground, style = PaceT.Meta, modifier = Modifier.weight(1.1f), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun StrengthItem(report: StrengthReport, dark: Boolean) {
    val c = MiuixTheme.colorScheme
    val divider = PaceN.border(dark)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("力量训练", color = PaceN.display(dark), style = PaceT.ItemTitle, modifier = Modifier.weight(1f))
            Text("${report.count} 组", color = c.onBackgroundVariant, style = PaceT.Meta)
        }
        Spacer(Modifier.height(12.dp))
        if (report.unknown < report.count) {
            V4BodyHeatmap(report, dark, Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
        }
        val note = when (report.unknown) {
            report.count -> "暂无可识别的目标肌群"
            0 -> "按动作或类别估算肌群"
            else -> "有 ${report.unknown} 组未计入热力图"
        }
        Text(note, color = c.onBackgroundVariant, style = PaceT.Meta)
        Spacer(Modifier.height(8.dp))
        report.groups.forEachIndexed { idx, g ->
            if (idx > 0) PaceHairline(dark)
            Row(
                Modifier.fillMaxWidth().padding(vertical = 10.dp)
                    .drawBehind { drawLine(divider, Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), 1.dp.toPx()) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(g.name, color = c.onBackground, style = PaceT.Body15, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val meta = buildString {
                    append("${g.sets} 组")
                    if (g.reps > 0) append(" · ${g.reps} 次")
                    if (g.maxWeight > 0) append(" · 最大 ${v4NumText(g.maxWeight, 1)}kg")
                    if (g.duration > 0) append(" · ${v4FmtDuration(g.duration)}")
                }
                Text(meta, color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
