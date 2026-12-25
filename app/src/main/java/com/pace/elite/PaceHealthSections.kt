package com.pace.elite

import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import android.animation.ValueAnimator
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Health, rebuilt as Screen → Section → Item/Atom.
 * Overview: HealthStatusSection + HealthMetricsSection. Detail: HealthMetricHeroSection + HealthHistorySection.
 * No cards, no pills: status is shown with value ink + Alert dot, missing data as an em dash.
 */

@Composable
internal fun HealthRangeToggle(selected: Int, onSelect: (Int) -> Unit) {
    val c = MiuixTheme.colorScheme
    val dark = c.onBackground.luminance() > 0.5f
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        listOf(1, 7, 14, 30).forEach { days ->
            val on = days == selected
            Box(
                Modifier.elasticPress(depth = .03f).clip(RoundedCornerShape(PaceN.ControlRadius))
                    .selectable(selected = on, role = Role.Tab) { onSelect(days) }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (days == 1) "今天" else "$days 天",
                    color = if (on) PaceN.display(dark) else c.onBackgroundVariant,
                    style = PaceT.Meta.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.Normal),
                    maxLines = 1, softWrap = false
                )
            }
        }
    }
}

@Composable
internal fun HealthMetricTabs(current: String, dark: Boolean, onSelect: (String) -> Unit) {
    val c = MiuixTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        HEALTH_DEFS.forEach { def ->
            val on = def.key == current
            Box(
                Modifier.elasticPress(depth = .03f).clip(RoundedCornerShape(PaceN.ControlRadius))
                    .selectable(selected = on, role = Role.Tab) { onSelect(def.key) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    def.label, color = if (on) PaceN.display(dark) else c.onBackgroundVariant,
                    style = PaceT.Meta.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.Normal),
                    maxLines = 1, softWrap = false
                )
            }
        }
    }
}

@Composable
internal fun HealthStatusSection(
    records: List<JSONObject>,
    rangeDays: Int,
    dark: Boolean,
    onOpenDaily: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("STATUS", PaceDotGlyph.HealthPulse, dark, right = "记录恢复", onRight = onOpenDaily)
        Spacer(Modifier.height(14.dp))
        Text(v4HealthSummaryRange(records, rangeDays), color = c.onBackgroundVariant, style = PaceT.Body15)
        Spacer(Modifier.height(16.dp))
        PaceHairline(dark)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth()) {
            HEALTH_DEFS.forEach { def ->
                val value = v4RangeAverage(records, def.key, rangeDays)
                val range = v4HealthRange(records, def)
                val status = v4HealthStatus(value, range)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    V4HealthRing(def.key, value, range, healthColor(def.key, dark), 34.dp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (value == null) "—" else v4HealthValue(value, def),
                        color = when (status) {
                            "warn" -> PaceN.accentText(dark)
                            "none" -> PaceN.muted(dark)
                            else -> PaceN.display(dark)
                        },
                        style = PaceT.Value15, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (status == "warn") {
                            PaceDotIcon(PaceDotGlyph.Alert, PaceN.accentText(dark), Modifier.size(11.dp))
                            Spacer(Modifier.width(3.dp))
                        }
                        Text(def.short, color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
internal fun HealthMetricsSection(
    records: List<JSONObject>,
    rangeDays: Int,
    dark: Boolean,
    onDetail: (String) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("METRICS", PaceDotGlyph.Grid, dark)
        Spacer(Modifier.height(4.dp))
        HEALTH_DEFS.forEach { def ->
            val value = v4RangeAverage(records, def.key, rangeDays)
            val range = v4HealthRange(records, def)
            val status = v4HealthStatus(value, range)
            HealthMetricRow(def, value, range, status, rangeDays, dark) { onDetail(def.key) }
        }
    }
}

@Composable
private fun HealthMetricRow(
    def: HealthDef, value: Double?, range: Pair<Float, Float>, status: String, rangeDays: Int,
    dark: Boolean, onClick: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().elasticPress(depth = .02f).clip(RoundedCornerShape(PaceN.ControlRadius))
                .clickable(role = Role.Button, onClick = onClick).padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            V4HealthRing(def.key, value, range, healthColor(def.key, dark), 30.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    def.label, color = PaceN.display(dark), style = PaceT.ItemTitle,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    ("${if (rangeDays == 1) "今日数值" else "近 $rangeDays 天均值"} · 参考 " +
                        "${v4NumText(range.first.toDouble())}–${v4NumText(range.second.toDouble())} ${def.unit}").trim(),
                    color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(10.dp))
            if (status == "warn") {
                PaceDotIcon(PaceDotGlyph.Alert, PaceN.accentText(dark), Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    if (value == null) "—" else v4NumText(value, def.digits),
                    color = when (status) {
                        "warn" -> PaceN.accentText(dark)
                        "none" -> PaceN.muted(dark)
                        else -> PaceN.display(dark)
                    },
                    style = PaceT.Value15, maxLines = 1
                )
                if (def.unit.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(def.unit, color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1)
                }
            }
            Spacer(Modifier.width(8.dp))
            PaceChevron(c.onBackgroundVariant)
        }
        PaceHairline(dark)
    }
}

private fun healthDot(key: String): PaceDotGlyph = when (key) {
    "rhr" -> PaceDotGlyph.Heart
    "hrv" -> PaceDotGlyph.HrvWave
    "stress" -> PaceDotGlyph.Bolt
    "sleepH" -> PaceDotGlyph.Moon
    else -> PaceDotGlyph.Star
}

@Composable
internal fun HealthMetricHeroSection(
    def: HealthDef,
    avg: Double?,
    range: Pair<Float, Float>,
    status: String,
    rangeDays: Int,
    values: List<Float?>,
    labels: List<String>,
    valid: List<Pair<String, Double>>,
    dark: Boolean
) {
    val c = MiuixTheme.colorScheme
    val mn = valid.minOfOrNull { it.second }
    val mx = valid.maxOfOrNull { it.second }
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader(
            def.label, healthDot(def.key), dark,
            right = when (status) { "warn" -> "需关注"; "ok" -> "在范围内"; else -> "暂无数据" },
            rightColor = if (status == "warn") PaceN.accentText(dark) else null
        )
        Spacer(Modifier.height(16.dp))
        Text(
            ("${if (rangeDays == 1) "今日数值" else "近 $rangeDays 天均值"} · 参考 " +
                "${v4NumText(range.first.toDouble())}–${v4NumText(range.second.toDouble())} ${def.unit}").trim(),
            color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            if (avg == null) {
                Text("—", color = PaceN.muted(dark), style = PaceT.DisplaySmall, maxLines = 1)
            } else {
                GrowingHeroNumber(
                    value = avg,
                    digits = def.digits,
                    color = if (status == "warn") PaceN.accentText(dark) else PaceN.display(dark)
                )
                if (def.unit.isNotEmpty()) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        def.unit, color = c.onBackgroundVariant, style = PaceT.Body15,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        PaceHairline(dark)
        Spacer(Modifier.height(16.dp))
        if (rangeDays <= 1) {
            Text("今日仅显示当日记录，切换到 7 天查看趋势曲线。", color = c.onBackgroundVariant, style = PaceT.Body15)
        } else if (valid.isEmpty()) {
            Text("暂无足够数据，继续记录后显示趋势。", color = c.onBackgroundVariant, style = PaceT.Body15)
        } else {
            RevealChart(def.key to rangeDays) {
                V4LineChart(
                    values, labels,
                    if (status == "warn") PaceN.accentText(dark) else healthColor(def.key, dark),
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    reference = range, unit = def.unit,
                    yFormat = { v -> v4NumText(v.toDouble(), def.digits) }
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth()) {
            if (rangeDays <= 1) {
                HealthStatCell("今日记录", avg?.let { v4HealthValue(it, def) } ?: "—", dark, Modifier.weight(1f))
                HealthStatCell("参考下限", v4NumText(range.first.toDouble()), dark, Modifier.weight(1f))
                HealthStatCell("参考上限", v4NumText(range.second.toDouble()), dark, Modifier.weight(1f))
            } else {
                HealthStatCell("区间均值", avg?.let { v4HealthValue(it, def) } ?: "—", dark, Modifier.weight(1f))
                HealthStatCell("最低", mn?.let { v4HealthValue(it, def) } ?: "—", dark, Modifier.weight(1f))
                HealthStatCell("最高", mx?.let { v4HealthValue(it, def) } ?: "—", dark, Modifier.weight(1f))
            }
        }
    }
}


/** Hero 数字从 0 生长到目标值；动画结束后的文案仍是原始 v4NumText。 */
@Composable
private fun GrowingHeroNumber(value: Double, digits: Int, color: Color) {
    val animated = remember { ValueAnimator.areAnimatorsEnabled() }
    val progress = remember { Animatable(if (animated) 0f else 1f) }
    LaunchedEffect(value) {
        if (!animated) {
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        progress.animateTo(1f, tween(520, easing = PaceEase))
    }
    Text(
        v4NumText(if (progress.value >= 1f) value else value * progress.value, digits),
        color = color,
        style = PaceT.DisplaySmall,
        maxLines = 1
    )
}

/** 折线图从左向右揭示；只改变绘制裁切，最终像素与静态图表一致。 */
@Composable
private fun RevealChart(key: Any?, content: @Composable () -> Unit) {
    val animated = remember { ValueAnimator.areAnimatorsEnabled() }
    val reveal = remember { Animatable(if (animated) 0f else 1f) }
    LaunchedEffect(key) {
        if (!animated) {
            reveal.snapTo(1f)
            return@LaunchedEffect
        }
        reveal.snapTo(0f)
        reveal.animateTo(1f, tween(480, easing = PaceEase))
    }
    Box(
        Modifier.fillMaxWidth().drawWithContent {
            clipRect(right = size.width * reveal.value.coerceIn(0f, 1f)) {
                this@drawWithContent.drawContent()
            }
        }
    ) {
        content()
    }
}

@Composable
private fun HealthStatCell(label: String, value: String, dark: Boolean, modifier: Modifier = Modifier) {
    val c = MiuixTheme.colorScheme
    Column(modifier) {
        Text(label.uppercase(), color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1)
        Spacer(Modifier.height(6.dp))
        Text(value, color = PaceN.display(dark), style = PaceT.Value15, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun HealthHistorySection(
    def: HealthDef,
    valid: List<Pair<String, Double>>,
    range: Pair<Float, Float>,
    rangeDays: Int,
    dark: Boolean
) {
    val c = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("HISTORY", PaceDotGlyph.Clock, dark)
        Spacer(Modifier.height(4.dp))
        val history = valid.sortedByDescending { it.first }.take(14)
        if (history.isEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(
                if (rangeDays == 1) "今天暂无记录" else "最近 $rangeDays 天暂无记录",
                color = c.onBackgroundVariant, style = PaceT.Body15
            )
        } else {
            FoldRows(history.size, "条记录", "health:${def.key}:$rangeDays") { idx ->
                val (date, value) = history[idx]
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(date, color = c.onBackgroundVariant, style = PaceT.Meta, modifier = Modifier.width(96.dp))
                    Text(
                        v4HealthValue(value, def), color = PaceN.display(dark),
                        style = PaceT.Value15, modifier = Modifier.weight(1f), maxLines = 1
                    )
                    val st = v4HealthStatus(value, range)
                    if (st == "warn") {
                        PaceDotIcon(PaceDotGlyph.Alert, PaceN.accentText(dark), Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("需关注", color = PaceN.accentText(dark), style = PaceT.Meta, maxLines = 1)
                    } else {
                        Text("正常", color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1)
                    }
                }
                if (idx < history.lastIndex) PaceHairline(dark)
            }
        }
    }
}
