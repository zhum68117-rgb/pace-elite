package com.pace.elite

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal data class WeekChoices(val long: Int?, val quality: Int?)

internal fun weekChoices(days: Set<Int>, long: Int, quality: Int): WeekChoices {
    val available = days.filter { it in 0..6 }.sorted()
    val main = long.takeIf { it in available } ?: available.lastOrNull()
    val second = quality.takeIf { it in available && it != main } ?: available.firstOrNull { it != main }
    return WeekChoices(main, second)
}

@Composable
internal fun WeekChoiceRow(title: String, active: Set<Int>, available: Set<Int>, select: (Int) -> Unit) {
    val c = MiuixTheme.colorScheme
    Text(title, color = c.onBackgroundVariant, fontSize = 12.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
    val trackShape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().clip(trackShape)
            .background(c.surfaceContainerHigh.copy(alpha = .36f))
            .border(.7.dp, c.outline.copy(alpha = .48f), trackShape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        listOf("一", "二", "三", "四", "五", "六", "日").forEachIndexed { i, label ->
            val on = i in active
            val enabled = i in available
            val bg by animateColorAsState(
                when {
                    on -> c.primary
                    enabled -> Color.Transparent
                    else -> c.onBackground.copy(alpha = .03f)
                },
                label = "Weekday fill"
            )
            val itemShape = RoundedCornerShape(12.dp)
            Box(
                Modifier.weight(1f).height(36.dp).pacePop(on).elasticPress(enabled)
                    .clip(itemShape).background(bg)
                    .semantics { contentDescription = "$title，周$label" }
                    .toggleable(value = on, enabled = enabled, role = Role.Button) { select(i) },
                contentAlignment = Alignment.Center
            ) {
                Text(label, color = if (on) c.onPrimary else c.onBackground.copy(alpha = if (enabled) .86f else .28f),
                    fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}

internal data class ProfileChange(val key: String, val label: String, val current: String, val next: String, val detail: String)

@Composable
internal fun ProfileChangeRow(change: ProfileChange, selected: Boolean, toggle: (Boolean) -> Unit) {
    val c = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val bg by animateColorAsState(if (selected) c.primary.copy(alpha = .12f) else c.surfaceContainerHigh.copy(alpha = .40f))
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(shape)
        .background(bg)
        .border(1.dp, if (selected) c.primary.copy(alpha = .25f) else c.outline.copy(alpha = .45f), shape)
        .toggleable(selected, role = Role.Checkbox, onValueChange = toggle)
        .padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(change.label, color = c.onBackground, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            if (change.detail.isNotEmpty()) Text(change.detail, color = c.onBackgroundVariant, fontSize = 10.sp)
        }
        Text(change.current.ifBlank { "—" }, fontSize = 12.sp, color = c.onBackgroundVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 76.dp))
        Text("  →  ", color = c.onBackgroundVariant, fontSize = 11.sp)
        Text(change.next, color = if (selected) c.primary else c.onBackground, fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 86.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.size(21.dp).pacePop(selected, .18f).clip(RoundedCornerShape(7.dp)).background(if (selected) c.primary else c.outline.copy(alpha = .42f)),
            contentAlignment = Alignment.Center) {
            if (selected) Text("✓", color = c.onPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

internal fun sumActivityValues(activities: List<org.json.JSONObject>, key: String): Double =
    activities.sumOf { it.optDouble(key, 0.0).takeIf { n -> n.isFinite() && n > 0 } ?: 0.0 }

internal fun totalClock(seconds: Double): String {
    val minutes = seconds.toLong().coerceAtLeast(0) / 60
    return "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}"
}

internal fun garminSyncLabel(stamp: String, today: java.time.LocalDate): String {
    val date = runCatching { java.time.LocalDateTime.parse(stamp.take(16).replace(' ', 'T')) }.getOrNull()
        ?: return "已连接 · 等待首次同步"
    val day = when (date.toLocalDate()) {
        today -> "今天"
        today.minusDays(1) -> "昨天"
        else -> date.toLocalDate().toString()
    }
    return "已连接 · $day ${date.toLocalTime()} 同步"
}
