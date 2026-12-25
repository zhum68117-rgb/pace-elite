package com.pace.elite

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs

/**
 * Nothing calendar strip: monochrome dates, inversion for the selected day, at most one red
 * signal for a red-light day. Titles wrap to two lines inside a fixed-height slot so no label
 * can ever grow wider or taller than its cell.
 */
@Composable
internal fun PaceWeekStrip(
    week: PlanWeek, selection: String, store: PaceStore, dark: Boolean, onDay: (String) -> Unit,
    todayIso: String? = null
) {
    val doneDays = remember(week, store.data) {
        week.days.filter { !it.isNotice && store.done(it.iso) }.map { it.iso }.toSet()
    }
    PaceWeekStrip(week, selection, doneDays, dark, onDay, todayIso)
}

/** v2 纯状态重载：调用方直接传入已完成日期，不把 store 带进 Composable。 */
@Composable
internal fun PaceWeekStrip(
    week: PlanWeek, selection: String, doneDays: Set<String>, dark: Boolean, onDay: (String) -> Unit,
    todayIso: String? = null
) {
    val c = MiuixTheme.colorScheme
    val layoutDirection = LocalLayoutDirection.current
    val firstSlot = java.time.LocalDate.parse(week.days.first().iso).dayOfWeek.value - 1
    val index = week.days.indexOfFirst { it.iso == selection }.let { if (it < 0) -1 else it + firstSlot }
    val position = animateFloatAsState(index.coerceAtLeast(0).toFloat(), spring(.66f, 520f), label = "Selected day")
    val ink = PaceN.display(dark)
    val onInk = PaceN.bg(dark)
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(PaceN.BlockRadius))) {
        if (index >= 0) Box(Modifier.matchParentSize()) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(1f / 7)
                .graphicsLayer {
                    translationX = size.width * position.value.coerceIn(-.12f, 6.12f) * if (layoutDirection == LayoutDirection.Ltr) 1f else -1f
                    val tension = abs(index - position.value).coerceAtMost(1f)
                    scaleX = 1f + tension * .04f
                    scaleY = 1f - tension * .03f
                }.padding(horizontal = 1.dp).clip(RoundedCornerShape(PaceN.BlockRadius)).background(ink))
        }
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            repeat(7) { slot ->
                val day = week.days.getOrNull(slot - firstSlot)
                if (day == null) {
                    Spacer(Modifier.weight(1f))
                    return@repeat
                }
                val selected = selection == day.iso
                val done = !day.isNotice && day.iso in doneDays
                val label by animateColorAsState(if (selected) onInk else c.onBackground, label = "Date ink")
                val dim by animateColorAsState(if (selected) onInk.copy(alpha = .62f) else c.onBackgroundVariant, label = "Date dim")
                val marker = when {
                    day.dynStatus == "red" && !selected -> PaceN.Accent
                    selected -> onInk
                    done -> PaceN.display(dark)
                    day.isNotice -> PaceN.muted(dark)
                    else -> PaceN.borderVisible(dark)
                }
                Column(
                    Modifier.weight(1f).elasticPress(depth = .05f).clip(RoundedCornerShape(PaceN.BlockRadius))
                        .semantics { contentDescription = day.iso + " " + day.calendarTitle + if (done) " 已完成" else "" }
                        .selectable(selected, role = Role.Tab) { onDay(day.iso) }
                        .padding(horizontal = 1.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        day.dow.takeLast(1), color = dim, fontFamily = SpaceMono, fontSize = 9.sp,
                        lineHeight = 11.sp, fontWeight = FontWeight.Normal
                    )
                    val isToday = todayIso != null && day.iso == todayIso
                    Box(
                        Modifier.size(26.dp).then(
                            if (isToday && !selected) Modifier.border(1.dp, PaceN.display(dark), CircleShape) else Modifier
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            day.iso.takeLast(2).trimStart('0'), modifier = Modifier.pacePop(selected, .10f),
                            color = label, fontSize = 17.sp, lineHeight = 21.sp,
                            fontWeight = FontWeight.Bold, fontFamily = SpaceMono
                        )
                    }
                    Box(Modifier.fillMaxWidth().heightIn(min = 23.dp), contentAlignment = Alignment.TopCenter) {
                        Text(
                            day.calendarTitle,
                            color = if (selected) onInk.copy(alpha = .72f) else dim,
                            style = PaceT.Caption.copy(fontSize = 9.5.sp, lineHeight = 11.5.sp),
                            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 1.dp)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    val width = animateDpAsState(if (done) 12.dp else 4.dp, spring(.5f, 510f), label = "Completed day")
                    Box(Modifier.width(width.value).height(4.dp).pacePop(done, .12f)
                        .clip(RoundedCornerShape(1.dp)).background(marker))
                }
            }
        }
    }
}

/** Nothing dot-matrix sport tile: 36dp, no fill — one hairline outline and a 20dp dot glyph. */
@Composable
internal fun PaceSportBadge(type: String?, dark: Boolean) {
    val c = MiuixTheme.colorScheme
    val dot = when (type) {
        "rest" -> PaceDotGlyph.Moon
        "rehab" -> PaceDotGlyph.Yoga
        "test" -> PaceDotGlyph.Walk
        else -> v4ActivityDot(type.orEmpty())
    }
    val shape = RoundedCornerShape(8.dp)
    Box(Modifier.size(36.dp).clip(shape).border(1.dp, PaceN.borderVisible(dark), shape),
        contentAlignment = Alignment.Center) {
        PaceDotIcon(dot, c.onBackground, Modifier.size(20.dp))
    }
}
