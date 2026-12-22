package com.pace.elite

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs

@Composable
internal fun PaceWeekStrip(week: PlanWeek, selection: String, store: PaceStore, dark: Boolean, onDay: (String) -> Unit) {
    val c = MiuixTheme.colorScheme
    val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
    // Keep Monday through Sunday aligned on both partial weeks.
    val firstSlot = java.time.LocalDate.parse(week.days.first().iso).dayOfWeek.value - 1
    val index = week.days.indexOfFirst { it.iso == selection }.let { if (it < 0) -1 else it + firstSlot }
    val position = animateFloatAsState(index.coerceAtLeast(0).toFloat(), spring(.61f, 485f), label = "Selected day")
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(c.surfaceContainerHigh.copy(alpha = .32f))
            .border(.7.dp, c.outline.copy(alpha = .38f), RoundedCornerShape(20.dp))
            .padding(2.dp)
    ) {
        if (index >= 0) Box(Modifier.matchParentSize()) {
            val fill = if (dark) listOf(Color(0xFFD0E9FF), c.primary, Color(0xFF76DBF2))
            else listOf(Color(0xFF58AEFF), c.primary, Color(0xFF14A8CF))
            Box(Modifier.fillMaxHeight().fillMaxWidth(1f / 7)
                .graphicsLayer {
                    translationX = size.width * position.value.coerceIn(-.12f, 6.12f) * if (layoutDirection == LayoutDirection.Ltr) 1f else -1f
                    val tension = abs(index - position.value).coerceAtMost(1f)
                    scaleX = 1f + tension * .13f
                    scaleY = 1f - tension * .06f
                }.padding(horizontal = 1.dp).clip(RoundedCornerShape(17.dp))
                .background(Brush.linearGradient(fill)))
        }
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            repeat(7) { slot ->
                val day = week.days.getOrNull(slot - firstSlot)
                if (day == null) {
                    Spacer(Modifier.weight(1f))
                    return@repeat
                }
                val selected = selection == day.iso
                val done = !day.isNotice && store.done(day.iso)
                val label = animateColorAsState(if (selected) c.onPrimary else c.onBackground, label = "Date ink")
                val dot = when {
                    day.isNotice -> if (dark) Color(0xFFFFBB65) else Color(0xFFB8580F)
                    done -> if (dark) Color(0xFF7DDB8A) else Color(0xFF188038)
                    day.dynStatus == "red" || day.tone == "hard" -> Color(0xFFFF695C)
                    day.dynStatus == "amber" -> Color(0xFFE99722)
                    day.tone == "low" -> c.primary
                    else -> c.onBackgroundVariant.copy(alpha = .42f)
                }
                Column(Modifier.weight(1f).elasticPress(depth = .07f).clip(RoundedCornerShape(16.dp))
                    .then(if (day.isNotice && !selected) Modifier.background(dot.copy(alpha = .12f)) else Modifier)
                    .semantics { contentDescription = day.iso + " " + day.calendarTitle + if (done) " 已完成" else "" }
                    .selectable(selected, role = Role.Tab) { onDay(day.iso) }
                    .padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(day.dow, color = label.value.copy(alpha = .85f), fontSize = 11.sp)
                    Text(day.iso.takeLast(2).trimStart('0'), modifier = Modifier.pacePop(selected, .15f), color = label.value, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(day.calendarTitle, color = if (day.isNotice && !selected) dot else label.value, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(5.dp))
                    val width = androidx.compose.animation.core.animateDpAsState(
                        if (done) 15.dp else 5.dp, spring(.5f, 510f), label = "Completed day")
                    Box(Modifier.width(width.value).height(5.dp).pacePop(done, .18f).clip(CircleShape)
                        .background(if (selected && day.dynStatus != "red" && day.dynStatus != "amber") c.onPrimary else dot))
                }
            }
        }
    }
}

@Composable
internal fun PaceSportBadge(type: String?, dark: Boolean) {
    val icon = when (type) {
        "rest" -> V4IconKind.Moon
        "rehab" -> V4IconKind.Yoga
        "test" -> V4IconKind.Walk
        else -> v4ActivityIcon(type.orEmpty())
    }
    val tint = when (type) {
        "elliptical" -> if (dark) Color(0xFF66EDC3) else Color(0xFF008269)
        "strength" -> if (dark) Color(0xFFFFA381) else Color(0xFFBF4818)
        "rehab", "rest" -> if (dark) Color(0xFFD4BBFF) else Color(0xFF7052C2)
        else -> MiuixTheme.colorScheme.primary
    }
    val shape = RoundedCornerShape(15.dp)
    Box(Modifier.size(42.dp).clip(shape)
        .background(Brush.linearGradient(listOf(tint.copy(alpha = .22f), tint.copy(alpha = .08f))))
        .border(.75.dp, tint.copy(alpha = .20f), shape),
        contentAlignment = Alignment.Center) {
        V4Icon(icon, tint, Modifier.size(24.dp))
    }
}
