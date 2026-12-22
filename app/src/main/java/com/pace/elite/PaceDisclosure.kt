package com.pace.elite

import android.animation.ValueAnimator
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.MiuixTheme

// Only react to changes, never when a list item first enters the viewport.
@Composable
internal fun Modifier.pacePop(value: Any?, amount: Float = .1f): Modifier {
    if (!ValueAnimator.areAnimatorsEnabled()) return this
    val springScale = remember { Animatable(1f) }
    var previous by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        if (previous != value) {
            previous = value
            springScale.snapTo(1f - amount * .42f)
            springScale.animateTo(1f, spring(.43f, 565f), initialVelocity = amount * 43f)
        }
    }
    return graphicsLayer {
        scaleX = springScale.value
        scaleY = springScale.value
    }
}

@Composable
internal fun PaceReveal(open: Boolean, retainDraft: Boolean = false, content: @Composable () -> Unit) {
    val holder = if (retainDraft) rememberSaveableStateHolder() else null
    val animated = ValueAnimator.areAnimatorsEnabled()
    AnimatedVisibility(
        visible = open,
        enter = if (!animated) EnterTransition.None else
            expandVertically(spring(.77f, 435f), expandFrom = Alignment.Top) +
                fadeIn(tween(150)) + scaleIn(spring(.56f, 525f), initialScale = .965f, transformOrigin = TransformOrigin(.5f, 0f)),
        exit = if (!animated) ExitTransition.None else
            shrinkVertically(spring(.9f, 680f), shrinkTowards = Alignment.Top) + fadeOut(tween(135)),
        label = "Card details"
    ) {
        Column(Modifier.fillMaxWidth()) {
            if (holder != null) holder.SaveableStateProvider("draft", content) else content()
        }
    }
}

@Composable
internal fun FoldIndicator(open: Boolean) {
    val c = MiuixTheme.colorScheme
    val angle = animateFloatAsState(if (open) 180f else 0f, spring(.54f, 520f), label = "Fold chevron")
    val shape = RoundedCornerShape(7.dp)
    Box(Modifier.size(24.dp).pacePop(open, .06f).clip(shape)
        .border(1.dp, c.outline, shape),
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(11.dp).graphicsLayer { rotationZ = angle.value }) {
            val middle = Offset(size.width * .5f, size.height * .68f)
            for (x in listOf(.10f, .90f)) drawLine(c.onBackground, Offset(size.width * x, size.height * .30f),
                middle, 1.6.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
internal fun Modifier.foldTap(title: String, open: Boolean, change: () -> Unit): Modifier {
    val focus = LocalFocusManager.current
    val action = if (open) "收起" else "展开"
    return elasticPress(depth = .026f).clip(RoundedCornerShape(12.dp))
        .semantics { stateDescription = if (open) "已展开" else "已收起" }
        .clickable(role = Role.Button, onClickLabel = action + title) {
            if (open) focus.clearFocus()
            change()
        }
}

/** Only the heading toggles. Sibling actions, chart scrubbing and text fields keep their gestures. */
@Composable
internal fun FoldSection(
    title: String, icon: V4IconKind? = null, right: String? = null, onRight: (() -> Unit)? = null,
    summary: String = "", initiallyOpen: Boolean = true, identity: String = title,
    retainDraft: Boolean = false, content: @Composable () -> Unit
) {
    val c = MiuixTheme.colorScheme
    var open by rememberSaveable(identity) { mutableStateOf(initiallyOpen) }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).foldTap(title, open) { open = !open }
                .heightIn(min = 44.dp).padding(vertical = 6.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    val dot = paceDotFor(icon)
                    if (dot != null) {
                        PaceDotIcon(dot, c.onBackground, Modifier.size(24.dp))
                    } else {
                        V4Icon(icon, c.onBackground, Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(title, color = c.onBackground, style = PaceT.BodySmall.copy(fontSize = 15.sp),
                        fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!open && summary.isNotBlank()) Text(summary, color = c.onBackgroundVariant,
                        style = PaceT.Caption, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (!right.isNullOrBlank()) Text(right, color = if (onRight != null) c.onBackground else c.onBackgroundVariant,
                style = PaceT.Label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 124.dp).then(if (onRight == null) Modifier else
                    Modifier.elasticPress().clip(CircleShape).clickable(role = Role.Button, onClick = onRight))
                    .padding(start = 6.dp, end = 4.dp, top = 10.dp, bottom = 10.dp))
            Spacer(Modifier.width(2.dp))
            Box(Modifier.elasticPress(depth = .04f).clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClickLabel = (if (open) "收起" else "展开") + title) { open = !open }
                .padding(4.dp)) {
                FoldIndicator(open)
            }
        }
        PaceReveal(open, retainDraft, content)
    }
}

internal fun previewCount(count: Int, limit: Int): Int {
    require(count >= 0 && limit > 0)
    return if (count - limit > 1) limit else count
}

// Keep each expanded block bounded even for a year of workouts or a long GPS activity.
internal fun detailPages(count: Int, preview: Int): List<IntRange> {
    require(preview in 0..count)
    val remaining = count - preview
    if (remaining == 0) return emptyList()
    val pages = (remaining + 11) / 12
    val size = (remaining + pages - 1) / pages
    return (preview until count step size).map { it until minOf(count, it + size) }
}

/** Keep the first rows visible and compose only one page of the tail at a time. */
@Composable
internal fun FoldRows(count: Int, unit: String, identity: String, limit: Int = 3,
                      row: @Composable (Int) -> Unit) {
    val c = MiuixTheme.colorScheme
    val preview = previewCount(count, limit)
    for (i in 0 until preview) row(i)
    if (preview == count) return
    var open by rememberSaveable(identity) { mutableStateOf(false) }
    val pages = remember(count, preview) { detailPages(count, preview) }
    var page by rememberSaveable(identity, count) { mutableIntStateOf(0) }
    val current = page.coerceIn(pages.indices)
    val range = pages[current]
    val remaining = count - preview
    @Composable fun control() {
        Row(Modifier.fillMaxWidth().foldTap("其余 $remaining $unit", open) { open = !open }
            .heightIn(min = 44.dp).padding(horizontal = 13.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text(if (open) "共 $count $unit" else "还有 $remaining $unit", color = c.onBackgroundVariant, fontSize = 12.sp)
            FoldIndicator(open)
        }
    }
    @Composable fun pager() {
        if (pages.size <= 1) return
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            @Composable fun step(delta: Int, text: String) {
                val enabled = current + delta in pages.indices
                Text(text, color = if (enabled) c.primary else c.onBackgroundVariant.copy(.48f), fontSize = 12.sp,
                    modifier = Modifier.elasticPress(enabled).clip(CircleShape)
                        .clickable(enabled = enabled, role = Role.Button) { page = current + delta }
                        .padding(horizontal = 10.dp, vertical = 14.dp))
            }
            step(-1, "上一页")
            Text("第 ${range.first + 1}–${range.last + 1} $unit", color = c.onBackgroundVariant,
                fontSize = 12.sp, modifier = Modifier.pacePop(current))
            step(1, "下一页")
        }
    }
    control()
    PaceReveal(open) {
        pager()
        key(current) { for (i in range) row(i) }
        pager()
        if (remaining > 6) control()
    }
}
