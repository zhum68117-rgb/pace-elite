package com.pace.elite

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
    val layoutDirection = LocalLayoutDirection.current
    // Keep Monday through Sunday aligned on both partial weeks.
    val firstSlot = java.time.LocalDate.parse(week.days.first().iso).dayOfWeek.value - 1
    val index = week.days.indexOfFirst { it.iso == selection }.let { if (it < 0) -1 else it + firstSlot }
    val position = animateFloatAsState(index.coerceAtLeast(0).toFloat(), spring(.66f, 520f), label = "Selected day")
    val ink = PaceN.ink(dark)
    val onInk = if (dark) Color(0xFF0B0C0F) else Color.White
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(PaceN.raised(dark)).padding(3.dp)
    ) {
        if (index >= 0) Box(Modifier.matchParentSize()) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(1f / 7)
                .graphicsLayer {
                    translationX = size.width * position.value.coerceIn(-.12f, 6.12f) * if (layoutDirection == LayoutDirection.Ltr) 1f else -1f
                    val tension = abs(index - position.value).coerceAtMost(1f)
                    scaleX = 1f + tension * .08f
                    scaleY = 1f - tension * .04f
                }.padding(horizontal = 1.dp).clip(RoundedCornerShape(15.dp)).background(ink))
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
                val label = animateColorAsState(if (selected) onInk else c.onBackground, label = "Date ink")
                val dim = animateColorAsState(if (selected) onInk.copy(alpha = .6f) else c.onBackgroundVariant, label = "Date dim")
                val dot = when {
                    day.isNotice -> if (dark) Color(0xFFFFBB65) else Color(0xFFB8580F)
                    done -> if (dark) Color(0xFF6FE0A0) else Color(0xFF0E925F)
                    day.dynStatus == "red" || day.tone == "hard" -> Color(0xFFFF695C)
                    day.dynStatus == "amber" -> Color(0xFFE99722)
                    day.tone == "low" -> PaceN.display(dark)
                    else -> c.onBackgroundVariant.copy(alpha = .40f)
                }
                Column(Modifier.weight(1f).elasticPress(depth = .07f).clip(RoundedCornerShape(15.dp))
                    .semantics { contentDescription = day.iso + " " + day.calendarTitle + if (done) " 已完成" else "" }
                    .selectable(selected, role = Role.Tab) { onDay(day.iso) }
                    .padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(day.dow, color = dim.value, fontSize = 10.sp, fontFamily = PaceMono,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text(day.iso.takeLast(2).trimStart('0'), modifier = Modifier.pacePop(selected, .15f),
                        color = label.value, fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = PaceMono)
                    Spacer(Modifier.height(1.dp))
                    Text(day.calendarTitle, color = if (day.isNotice && !selected) dot else dim.value,
                        fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(5.dp))
                    val width = animateDpAsState(if (done) 14.dp else 5.dp, spring(.5f, 510f), label = "Completed day")
                    Box(Modifier.width(width.value).height(4.dp).pacePop(done, .18f).clip(CircleShape).background(dot))
                }
            }
        }
    }
}

/** Nothing hardware tile: squared ink block, monochrome glyph, hairline frame. */
@Composable
internal fun PaceSportBadge(type: String?, dark: Boolean) {
    val c = MiuixTheme.colorScheme
    val icon = when (type) {
        "rest" -> V4IconKind.Moon
        "rehab" -> V4IconKind.Yoga
        "test" -> V4IconKind.Walk
        else -> v4ActivityIcon(type.orEmpty())
    }
    val shape = RoundedCornerShape(13.dp)
    Box(Modifier.size(42.dp).clip(shape).background(PaceN.raised(dark)).border(1.dp, c.outline, shape),
        contentAlignment = Alignment.Center) {
        V4Icon(icon, c.onBackground, Modifier.size(23.dp), strokeWidth = 1.9f)
    }
}
