package com.pace.elite

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    Text(title, color = c.onBackgroundVariant, fontSize = 12.sp, modifier = Modifier.padding(top = 9.dp, bottom = 6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        listOf("一", "二", "三", "四", "五", "六", "日").forEachIndexed { i, label ->
            val on = i in active
            val enabled = i in available
            val bg by animateColorAsState(if (on) c.primary else c.surfaceContainerHigh.copy(alpha = if (enabled) .6f else .22f))
            Box(Modifier.weight(1f).height(38.dp).pacePop(on).elasticPress(enabled).clip(RoundedCornerShape(11.dp))
                .background(bg).semantics { contentDescription = "$title，周$label" }
                .toggleable(value = on, enabled = enabled, role = Role.Button) { select(i) },
                contentAlignment = Alignment.Center) {
                Text(label, color = if (on) c.onPrimary else c.onBackground.copy(alpha = if (enabled) 1f else .3f),
                    fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

internal data class ProfileChange(val key: String, val label: String, val current: String, val next: String, val detail: String)

@Composable
internal fun ProfileChangeRow(change: ProfileChange, selected: Boolean, toggle: (Boolean) -> Unit) {
    val c = MiuixTheme.colorScheme
    val bg by animateColorAsState(if (selected) c.primary.copy(alpha = .10f) else c.surfaceContainerHigh.copy(alpha = .35f))
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(RoundedCornerShape(12.dp))
        .background(bg).toggleable(selected, role = Role.Checkbox, onValueChange = toggle)
        .padding(horizontal = 11.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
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
        Box(Modifier.size(19.dp).pacePop(selected, .18f).clip(RoundedCornerShape(6.dp)).background(if (selected) c.primary else c.outline.copy(alpha = .35f)),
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
