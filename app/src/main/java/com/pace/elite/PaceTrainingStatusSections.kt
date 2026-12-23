package com.pace.elite

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Training status, rebuilt as Screen → Section → Item/Atom with three sections:
 * TrainingStatusSection (status + load metrics + focus), TrainingPredictionSection, TrainingLoadSection.
 * No cards, no fold sections; hairlines and the mono type scale only.
 */

/** Tone dot + mono label for Garmin training status (green 高效 / amber 关注 / red 恢复 / blue 稳定). */
@Composable
internal fun TrainingToneBadge(tone: String, dark: Boolean) {
    val c = MiuixTheme.colorScheme
    val dot = when (tone) {
        "green" -> PaceN.Success
        "amber" -> PaceN.Warning
        "red" -> PaceN.Accent
        "blue" -> PaceN.display(dark)
        else -> PaceN.muted(dark)
    }
    val label = when (tone) {
        "green" -> "高效"
        "amber" -> "关注"
        "red" -> "恢复"
        "blue" -> "稳定"
        else -> return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(6.dp))
        Text(label, color = c.onBackground, style = PaceT.Meta, maxLines = 1)
    }
}

@Composable
private fun StatusMetricCell(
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

@Composable
internal fun TrainingStatusSection(
    dark: Boolean,
    m: V4TrainingSummary,
    connected: Boolean,
    syncing: Boolean,
    focusSyncedAt: String,
    onSync: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader(
            "STATUS", PaceDotGlyph.TrainingLoad, dark,
            right = when { !connected -> null; syncing -> "同步中…"; else -> "全部同步" },
            onRight = if (!connected || syncing) null else onSync
        )
        if (!connected) {
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PaceGlyphMatrix(
                    PaceMatrixGlyph.Pulse, Modifier.size(56.dp),
                    tint = c.onBackgroundVariant, wakeKey = "status:none"
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("未连接佳明", color = PaceN.display(dark), style = PaceT.HeroTitle, maxLines = 1)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "连接 Garmin Connect 后查看训练状态、成绩预测与每日负荷。",
                        color = c.onBackgroundVariant, style = PaceT.Body15
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            PaceButton("连接佳明", Modifier.fillMaxWidth()) { onSync() }
            return
        }
        Spacer(Modifier.height(16.dp))
        val matrixTint = when (m.tone) {
            "amber" -> PaceN.Warning
            "green" -> PaceN.Success
            "red" -> null
            else -> c.onBackgroundVariant
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PaceGlyphMatrix(
                if (m.tone == "red") PaceMatrixGlyph.Live else PaceMatrixGlyph.Pulse,
                Modifier.size(56.dp),
                signal = m.tone == "red",
                tint = matrixTint,
                wakeKey = "status:${m.tone}:${m.label}"
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                if (m.tone != "none") {
                    TrainingToneBadge(m.tone, dark)
                    Spacer(Modifier.height(6.dp))
                }
                Text(
                    m.label,
                    color = if (m.tone == "red") PaceN.accentText(dark) else c.onBackground,
                    style = PaceT.HeroTitle, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                if (m.tone != "none" && m.desc.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        m.desc, color = c.onBackgroundVariant, style = PaceT.Body15,
                        maxLines = 3, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        PaceHairline(dark)
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth()) {
            StatusMetricCell(
                "近期负荷", if (m.acute == null) "—" else v4NumText(m.acute),
                if (m.ratio == null) "急性 / 慢性" else "负荷比 ${v4Dp(m.ratio.toFloat(), 2)}",
                dark, Modifier.weight(1f)
            )
            StatusMetricCell(
                "慢性负荷", if (m.chronic == null) "—" else v4NumText(m.chronic),
                "近 4 周基础", dark, Modifier.weight(1f)
            )
            StatusMetricCell(
                "预估摄氧量", if (m.vo2 == null) "—" else v4NumText(m.vo2, 0),
                "ml/kg/min", dark, Modifier.weight(1f)
            )
        }
        if (m.ratio != null) {
            Spacer(Modifier.height(12.dp))
            Text(
                when {
                    m.ratio > 1.3 -> "急性负荷高于慢性负荷，近期训练偏激进，注意安排恢复。"
                    m.ratio < 0.8 -> "急性负荷低于慢性负荷，处于恢复或减量阶段。"
                    else -> "急性负荷与慢性负荷处于合理范围，可稳定推进。"
                },
                color = c.onBackgroundVariant, style = PaceT.Meta
            )
        }
        Spacer(Modifier.height(18.dp))
        PaceHairline(dark)
        Spacer(Modifier.height(14.dp))
        val focus = m.focus
        if (focus != null) {
            TrainingFocusBlock(focus, m.focusCached, focusSyncedAt, dark)
        } else {
            Text("训练重点", color = PaceN.display(dark), style = PaceT.ItemTitle)
            Spacer(Modifier.height(6.dp))
            Text("暂无训练重点 · 同步佳明后显示近 4 周负荷分布", color = c.onBackgroundVariant, style = PaceT.Meta)
        }
    }
}

@Composable
private fun TrainingFocusBlock(focus: GarminFocus, cached: Boolean, syncedAt: String, dark: Boolean) {
    val c = MiuixTheme.colorScheme
    val subtitle = listOfNotNull(
        if (cached) "上次缓存" else "佳明 · 近 4 周",
        focus.date?.let { "截至 $it" } ?: syncedAt.takeIf { it.isNotBlank() }?.let { "同步于 $it" }
    ).joinToString("  ·  ")
    val kinds = listOf(LoadKind.LOW, LoadKind.HIGH, LoadKind.ANAEROBIC)
    val max = focus.bands.maxOf { maxOf(it.load ?: 0.0, it.max ?: 0.0) }.coerceAtLeast(1.0)
    Column(Modifier.fillMaxWidth()) {
        Text(
            focus.title, color = PaceN.display(dark), style = PaceT.ItemTitle,
            maxLines = 2, overflow = TextOverflow.Ellipsis
        )
        if (subtitle.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(4.dp))
        focus.bands.forEachIndexed { i, band -> FocusBandRow(kinds[i], band, max, dark) }
        Spacer(Modifier.height(8.dp))
        Text("方框为佳明目标区间，— 表示缺少读数。", color = c.onBackgroundVariant, style = PaceT.Meta)
    }
}

@Composable
private fun FocusBandRow(kind: LoadKind, band: FocusBand, max: Double, dark: Boolean) {
    val c = MiuixTheme.colorScheme
    val tint = kind.tint(dark)
    val edge = c.onBackground.copy(alpha = .6f)
    val track = c.onBackground.copy(alpha = .08f)
    val lower = band.min
    val upper = band.max
    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(tint))
        Spacer(Modifier.width(8.dp))
        Text(
            kind.label, color = c.onBackground, style = PaceT.Body15,
            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        if (lower != null && upper != null) {
            Text("目标 ${v4NumText(lower)}–${v4NumText(upper)}", color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1)
            Spacer(Modifier.width(10.dp))
        }
        Text(
            band.load?.let { v4NumText(it) } ?: "—", color = PaceN.display(dark),
            style = PaceT.Value15, maxLines = 1
        )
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
            drawLine(
                tint, start,
                Offset(left + width * amount.value.coerceIn(0f, 1f), y),
                7.dp.toPx(), cap = StrokeCap.Round
            )
        }
        if (lower != null && upper != null) {
            val a = left + (width * lower / max).toFloat()
            val b = left + (width * upper / max).toFloat()
            drawRoundRect(
                edge, Offset(a, y - 6.dp.toPx()),
                Size((b - a).coerceAtLeast(1f), 12.dp.toPx()),
                CornerRadius(3.dp.toPx()), style = Stroke(1.dp.toPx())
            )
        }
    }
}

@Composable
internal fun TrainingLoadSection(activities: JSONArray, dark: Boolean, onOpenHistory: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("LOAD", PaceDotGlyph.Trend, dark, right = "查看记录", onRight = onOpenHistory)
        Spacer(Modifier.height(16.dp))
        DailyLoadChart(activities, dark)
    }
}
