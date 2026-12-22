package com.pace.elite

import android.graphics.Paint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.theme.MiuixTheme

val BackIcon: ImageVector by lazy {
    ImageVector.Builder("Back", 24.dp, 24.dp, 24f, 24f)
        .addPath(
            pathData = PathParser().parsePathString("M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z").toNodes(),
            fill = SolidColor(Color.Black)
        ).build()
}

@Composable
fun V4AppBar(
    title: String,
    dark: Boolean,
    onBack: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    subtitle: String? = null,
    icon: V4IconKind? = null,
    brand: Boolean = false
) {
    val c = MiuixTheme.colorScheme
    @Composable fun HeaderAction(onClick: () -> Unit, description: String? = null, content: @Composable () -> Unit) {
        Box(
            Modifier.size(42.dp).elasticPress(depth = .10f)
                .shadow(6.dp, CircleShape, clip = false,
                    ambientColor = Color.Black.copy(alpha = .08f), spotColor = PaceVisual.Blue.copy(alpha = .10f))
                .clip(CircleShape)
                .background(c.surfaceContainerHigh.copy(alpha = .68f))
                .border(.75.dp, c.outline.copy(alpha = .58f), CircleShape)
                .then(if (description == null) Modifier else Modifier.semantics { contentDescription = description })
                .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center
        ) { content() }
    }
    Row(
        Modifier.fillMaxWidth().height(54.dp)
            .padding(start = if (onBack == null) 18.dp else 8.dp, end = if (onSettings == null) 18.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            HeaderAction(onBack, "返回") {
                Icon(BackIcon, contentDescription = null, tint = c.onBackground, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(7.dp))
        }
        if (brand) {
            PaceBrandMark(Modifier.size(36.dp), 12.dp)
            Spacer(Modifier.width(10.dp))
        } else if (icon != null) {
            PaceIconBadge(icon, size = 34.dp)
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = c.onBackground,
                fontSize = if (onBack == null) 24.sp else 20.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-.25).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrEmpty()) {
                Text(subtitle, color = c.onBackgroundVariant, fontSize = 11.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (brand) {
            val now = java.time.LocalDate.now()
            Box(
                Modifier.clip(RoundedCornerShape(50))
                    .background(c.primary.copy(alpha = .10f))
                    .border(.7.dp, c.primary.copy(alpha = .16f), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text("${now.monthValue}月${now.dayOfMonth}日  周${"一二三四五六日"[now.dayOfWeek.value - 1]}",
                    color = c.primary, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
        if (onSettings != null) {
            HeaderAction(onSettings, "设置") {
                V4Icon(V4IconKind.Settings, c.onBackground, Modifier.size(21.dp))
            }
        }
    }
}

@Composable
fun V4Card(
    dark: Boolean,
    modifier: Modifier = Modifier,
    radius: Dp = 22.dp,
    padding: Dp = 14.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) = GlassBox(null, dark, modifier, radius, padding, onClick, content)

@Composable
fun V4SectionLabel(text: String, right: String? = null, onRight: (() -> Unit)? = null, icon: V4IconKind? = null) {
    val c = MiuixTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            PaceIconBadge(icon, size = 28.dp)
        } else {
            Box(Modifier.width(4.dp).height(16.dp).clip(RoundedCornerShape(3.dp))
                .background(Brush.verticalGradient(listOf(c.primary, PaceVisual.Aqua))))
        }
        Spacer(Modifier.width(8.dp))
        Text(text, color = c.onBackground, fontSize = 15.sp, fontWeight = FontWeight.Bold,
            letterSpacing = .15.sp, modifier = Modifier.weight(1f))
        if (!right.isNullOrEmpty()) {
            Text(
                right, color = c.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.then(
                    if (onRight != null) Modifier.elasticPress().clip(RoundedCornerShape(50))
                        .background(c.primary.copy(alpha = .10f))
                        .border(.65.dp, c.primary.copy(alpha = .16f), RoundedCornerShape(50))
                        .clickable(role = Role.Button, onClick = onRight)
                    else Modifier
                ).padding(horizontal = if (onRight != null) 10.dp else 4.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
fun V4StatusPill(status: String, label: String? = null) {
    val dark = MiuixTheme.colorScheme.onBackground.luminance() > 0.5f
    val (bg, fg) = when (status) {
        "green" -> (if (dark) Color(0x2E4CD964) else Color(0xFFE0F5E7)) to (if (dark) Color(0xFF86E494) else Color(0xFF11713B))
        "amber" -> (if (dark) Color(0x33FFB300) else Color(0xFFFFF0D6)) to (if (dark) Color(0xFFFFCC66) else Color(0xFF9A5B00))
        "red" -> (if (dark) Color(0x33FF453A) else Color(0xFFFFE2DF)) to (if (dark) Color(0xFFFF968D) else Color(0xFFC52320))
        else -> (if (dark) Color(0x332F6FE0) else Color(0xFFE6EEFF)) to (if (dark) Color(0xFFA8C7FA) else Color(0xFF1768E8))
    }
    val text = label ?: when (status) {
        "green" -> "绿灯 · 正常训练"
        "amber" -> "黄灯 · 调整训练"
        "red" -> "红灯 · 恢复优先"
        else -> "未评估"
    }
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(bg)
            .border(.8.dp, fg.copy(alpha = .20f), RoundedCornerShape(50))
            .padding(start = 9.dp, end = 11.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(fg))
        Spacer(Modifier.width(6.dp))
        Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun V4TinyPill(text: String, color: Color? = null) {
    val c = MiuixTheme.colorScheme
    val fg = color ?: c.onBackgroundVariant
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(fg.copy(alpha = 0.11f))
            .border(.65.dp, fg.copy(alpha = .16f), RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(text, color = fg, fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
fun V4Button(
    text: String,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    enabled: Boolean = true,
    dark: Boolean = MiuixTheme.colorScheme.onBackground.luminance() > .5f,
    compact: Boolean = false,
    onClick: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    val fg = when {
        !enabled -> c.onBackgroundVariant.copy(alpha = .77f)
        primary -> if (dark) Color(0xFF082953) else Color.White
        else -> c.primary
    }
    Box(
        modifier.defaultMinSize(minHeight = if (compact) 36.dp else 46.dp)
            .paceAction(primary, enabled, dark)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (compact) 13.dp else 18.dp, vertical = if (compact) 8.dp else 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = fg, fontSize = if (compact) 12.sp else 14.sp,
            fontWeight = FontWeight.Bold, letterSpacing = .1.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun V4Tile(
    modifier: Modifier = Modifier,
    dark: Boolean = false,
    padding: Dp = 9.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val tint = remember(dark) {
        Brush.linearGradient(if (dark) listOf(Color(0x38BBD7FF), Color(0x1466B8FF))
            else listOf(Color(0xD9F0F7FF), Color(0xB8E5F1FF)))
    }
    Column(
        modifier.clip(shape).background(tint)
            .border(.75.dp, if (dark) Color(0x2ED4E7FF) else Color(0x99FFFFFF), shape)
            .padding(padding),
        content = content
    )
}

@Composable
fun V4Divider() {
    val c = MiuixTheme.colorScheme
    Box(Modifier.fillMaxWidth().height(1.dp)
        .background(Brush.horizontalGradient(listOf(c.outline.copy(alpha = 0f), c.outline.copy(alpha = .72f), c.outline.copy(alpha = 0f)))))
}

private fun niceNum(v: Float): String = when {
    abs(v) >= 100 -> v.roundToInt().toString()
    abs(v) >= 10 -> ((v * 10).roundToInt() / 10f).toString().removeSuffix(".0")
    else -> ((v * 100).roundToInt() / 100f).toString().removeSuffix(".0")
}

private fun smoothPath(pts: List<Offset>): Path {
    val p = Path()
    if (pts.isEmpty()) return p
    p.moveTo(pts[0].x, pts[0].y)
    if (pts.size == 2) { p.lineTo(pts[1].x, pts[1].y); return p }
    for (i in 0 until pts.size - 1) {
        val a = pts[i]
        val b = pts[i + 1]
        // Keep the interpolated segment within the two measured endpoints.
        val middle = (a.x + b.x) / 2f
        p.cubicTo(middle, a.y, middle, b.y, b.x, b.y)
    }
    return p
}

@Composable
fun V4LineChart(
    values: List<Float?>,
    labels: List<String>,
    color: Color,
    modifier: Modifier = Modifier,
    reference: Pair<Float, Float>? = null,
    yFormat: (Float) -> String = { niceNum(it) },
    showAxes: Boolean = true,
    showDots: Boolean = true,
    unit: String = "",
    xPositions: List<Float>? = null,
    selectedIndex: Int? = null,
    onSelect: ((Int?) -> Unit)? = null
) {
    val runs = remember(values) { chartRuns(values) }
    val valid = remember(values) { values.filterNotNull().filter { it.isFinite() } }
    val c = MiuixTheme.colorScheme
    val dark = c.onBackground.luminance() > 0.5f
    val gridColor = c.outline.copy(alpha = if (dark) 0.50f else 0.70f)
    val textColor = c.onBackgroundVariant
    val green = if (dark) Color(0xFF7DDB8A) else Color(0xFF146C2E)

    val startPadding = if (showAxes) 34.dp else 3.dp
    val endPadding = if (showAxes) 12.dp else 8.dp
    val fractions = remember(values.size, xPositions) { chartFractions(values.size, xPositions) }
    val local = remember(values, labels, xPositions) { mutableStateOf<Int?>(null) }
    val current = rememberUpdatedState(if (onSelect == null) local.value else selectedIndex)
    val select = rememberUpdatedState(onSelect)
    val interactive = if (!showAxes || valid.isEmpty()) modifier else {
        modifier.pointerInput(values, labels, fractions, startPadding, endPadding) {
            val left = startPadding.toPx()
            val right = endPadding.toPx()
            awaitEachGesture {
                val down = awaitFirstDown()
                val width = size.width - left - right
                if (width <= 0) return@awaitEachGesture
                fun nearest(x: Float) = nearestChartPoint(values, fractions, ((x - left) / width).coerceIn(0f, 1f))
                val first = nearest(down.position.x) ?: return@awaitEachGesture
                val drag = ChartScrub(current.value, first, viewConfiguration.touchSlop)
                var last = current.value
                fun report() {
                    if (last == drag.selection) return
                    last = drag.selection
                    val callback = select.value
                    if (callback != null) callback(last) else local.value = last
                }
                report()
                while (true) {
                    val change = awaitPointerEvent().changes.singleOrNull()
                    if (change == null || change.id != down.id || change.isConsumed) {
                        drag.cancel()
                        report()
                        break
                    }
                    val delta = change.position - down.position
                    if (!drag.move(delta.x, delta.y, nearest(change.position.x) ?: first, !change.pressed)) {
                        report()
                        break
                    }
                    if (drag.horizontal || !change.pressed) change.consume()
                    report()
                    if (!change.pressed) break
                }
            }
        }
    }
    // Draw paths once per size and series. Reading current.value only in the draw phase keeps
    // horizontal inspection from rebuilding all of the cubic segments on each pointer event.
    val surface = c.surfaceContainer
    val plot = remember(values, fractions, labels, reference, color, showAxes, showDots, unit,
        xPositions != null, yFormat, surface, gridColor, textColor, green, dark, onSelect == null) {
        Modifier.drawWithCache {
            if (valid.isEmpty()) {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.color = textColor.toArgb(); textSize = 11.sp.toPx(); textAlign = Paint.Align.CENTER
                }
                return@drawWithCache onDrawBehind {
                    drawContext.canvas.nativeCanvas.drawText("暂无足够数据", size.width / 2f, size.height / 2f, paint)
                }
            }
            val padL = startPadding.toPx()
            val padR = endPadding.toPx()
            val padT = if (showAxes) 12.dp.toPx() else 5.dp.toPx()
            val padB = if (showAxes) 24.dp.toPx() else 5.dp.toPx()
            val w = size.width - padL - padR
            val h = size.height - padT - padB
            if (w <= 0f || h <= 0f) return@drawWithCache onDrawBehind {}

            var minV = valid.min()
            var maxV = valid.max()
            if (abs(maxV - minV) < 0.0001f) { minV -= 1f; maxV += 1f }
            val span = maxV - minV
            minV -= span * 0.18f
            maxV += span * 0.18f
            if (reference != null) {
                val r0 = reference.first; val r1 = reference.second
                if (r1 >= minV && r0 <= maxV) {
                    minV = min(minV, r0 - span * 0.04f)
                    maxV = max(maxV, r1 + span * 0.04f)
                }
            }
            if (valid.min() >= 0f) minV = max(0f, minV)
            val range = max(0.0001f, maxV - minV)
            fun yOf(v: Float): Float = padT + h * (1f - (v - minV) / range)
            fun xOf(i: Int) = padL + w * fractions[i]
            fun pointAt(i: Int) = Offset(xOf(i), yOf(values[i]!!))
            val paths = runs.map { run ->
                val pts = run.map { pointAt(it) }
                val line = smoothPath(pts)
                val area = Path().apply {
                    addPath(line)
                    lineTo(pts.last().x, padT + h)
                    lineTo(pts.first().x, padT + h)
                    close()
                }
                Triple(pts, line, area)
            }
            val gradient = Brush.verticalGradient(
                listOf(color.copy(alpha = if (dark) 0.34f else 0.24f), color.copy(alpha = 0f)),
                startY = padT, endY = padT + h
            )
            val stroke = Stroke(width = if (showAxes) 2.6.dp.toPx() else 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val axis = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = textColor.toArgb(); textSize = 9.sp.toPx(); textAlign = Paint.Align.LEFT
            }
            val xPaint = Paint(axis)
            val tooltip = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = surface.toArgb()
                textSize = 12.sp.toPx()
                textAlign = Paint.Align.CENTER
            }
            val ticks = if (xPositions != null) listOf(0, 1, 2)
                else listOf(0, (values.size - 1) / 2, values.lastIndex).distinct()
            val yLabels = (0..3).map { yFormat(maxV - range * it / 3f) }
            onDrawBehind {
                if (reference != null) {
                    val top = yOf(reference.second).coerceIn(padT, padT + h)
                    val bottom = yOf(reference.first).coerceIn(padT, padT + h)
                    if (bottom > top) {
                        drawRect(green.copy(alpha = if (dark) 0.15f else 0.09f), topLeft = Offset(padL, top), size = Size(w, bottom - top))
                        drawLine(green.copy(alpha = 0.40f), Offset(padL, top), Offset(padL + w, top), strokeWidth = 1f)
                        drawLine(green.copy(alpha = 0.40f), Offset(padL, bottom), Offset(padL + w, bottom), strokeWidth = 1f)
                    }
                }
                if (showAxes) {
                    for (i in 0..3) {
                        val y = padT + h * i / 3f
                        drawLine(gridColor.copy(alpha = if (i == 3) 0.9f else gridColor.alpha * 0.7f), Offset(padL, y), Offset(size.width - padR, y), strokeWidth = 1f)
                        drawContext.canvas.nativeCanvas.drawText(yLabels[i], 0f, y + 3.dp.toPx(), axis)
                    }
                    ticks.forEachIndexed { k, idx ->
                        val label = labels.getOrNull(idx) ?: ""
                        if (label.isNotEmpty()) {
                            xPaint.textAlign = when {
                                ticks.size == 1 -> Paint.Align.CENTER
                                k == 0 -> Paint.Align.LEFT
                                k == ticks.lastIndex -> Paint.Align.RIGHT
                                else -> Paint.Align.CENTER
                            }
                            val x = if (xPositions != null) padL + w * k / 2f else xOf(idx)
                            drawContext.canvas.nativeCanvas.drawText(label, x, size.height - 5.dp.toPx(), xPaint)
                        }
                    }
                }

                for ((pts, line, area) in paths) {
                    if (pts.size > 1) {
                        drawPath(area, gradient)
                        drawPath(line, color, style = stroke)
                    }
                    if (pts.size == 1 || (showAxes && showDots && valid.size <= 24)) {
                        pts.forEach { p -> drawCircle(color, radius = 2.2.dp.toPx(), center = p) }
                    }
                }
                val selected = current.value?.takeIf { values.getOrNull(it)?.isFinite() == true }
                val marker = pointAt(selected ?: runs.last().last)
                if (selected != null) {
                    drawLine(color.copy(alpha = 0.50f), Offset(marker.x, padT), Offset(marker.x, padT + h), strokeWidth = 1.dp.toPx())
                }
                val radius = when {
                    selected != null -> 4.dp.toPx()
                    showAxes -> 2.6.dp.toPx()
                    else -> 2.2.dp.toPx()
                }
                if (selected != null) drawCircle(color.copy(alpha = .15f), radius * 2.5f, marker)
                drawCircle(surface, radius + 1.7.dp.toPx(), marker)
                drawCircle(color, radius, marker)
                if (selected != null && onSelect == null && showAxes) {
                    val date = labels.getOrNull(selected).orEmpty()
                    val reading = yFormat(values[selected]!!)
                    val label = listOf(date, listOf(reading, unit).filter { it.isNotBlank() }.joinToString(" "))
                        .filter { it.isNotBlank() }.joinToString(" · ")
                    val width = (tooltip.measureText(label) + 22.dp.toPx()).coerceAtMost(size.width)
                    val height = tooltip.descent() - tooltip.ascent() + 11.dp.toPx()
                    val x = (marker.x - width / 2).coerceIn(0f, size.width - width)
                    val y = if (marker.y < padT + height + 14.dp.toPx()) padT + h - height else padT
                    drawRoundRect(textColor, Offset(x, y), Size(width, height), CornerRadius(height / 2))
                    val baseline = y + (height - tooltip.ascent() - tooltip.descent()) / 2
                    drawContext.canvas.nativeCanvas.drawText(label, x + width / 2, baseline, tooltip)
                }
            }
        }
    }
    Spacer(interactive.then(plot))
}

/** Compact health trend sparkline: smooth, gradient-filled, no axes. */
@Composable
fun V4Spark(
    values: List<Float?>,
    color: Color,
    modifier: Modifier = Modifier
) {
    V4LineChart(values, emptyList(), color, modifier, showAxes = false, showDots = false)
}

// Keep frame updates in the draw phase. Clear a stale reading immediately when data disappears.
@Composable
private fun ringProgress(fraction: Float?): State<Float> {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(fraction) {
        if (fraction == null) progress.snapTo(0f)
        else progress.animateTo(fraction, spring(dampingRatio = .84f, stiffness = 158f, visibilityThreshold = .001f))
    }
    return progress.asState()
}

@Composable
fun V4ScoreRing(score: Int?, status: String, size: Dp = 84.dp) {
    val c = MiuixTheme.colorScheme
    val dark = c.onBackground.luminance() > 0.5f
    val (accent, highlight) = when (status) {
        "green" -> if (dark) Color(0xFF52CD91) to Color(0xFF9EEDAA) else Color(0xFF0D925F) to Color(0xFF33CC88)
        "amber" -> if (dark) Color(0xFFFFA142) to Color(0xFFFFDB74) else Color(0xFFCC7400) to Color(0xFFFFBB35)
        "red" -> if (dark) Color(0xFFFF6565) to Color(0xFFFFA985) else Color(0xFFD93336) to Color(0xFFFF775D)
        else -> c.primary to c.primary
    }
    val gradient = remember(accent, highlight) { Brush.linearGradient(listOf(highlight, accent)) }
    val fraction = score?.takeIf { it in 0..100 }?.div(100f)
    val progress = ringProgress(fraction)
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val diameter = this.size.minDimension
            val stroke = Stroke(diameter * .079f, cap = StrokeCap.Round)
            val inset = diameter * .105f
            val arcSize = Size(diameter - 2 * inset, diameter - 2 * inset)
            val topLeft = Offset(inset, inset)
            val track = c.onBackgroundVariant.copy(alpha = if (dark) .19f else .13f)
            drawCircle(
                Brush.radialGradient(listOf(accent.copy(alpha = if (dark) .16f else .11f), accent.copy(alpha = 0f)),
                    center = center, radius = diameter * .52f),
                diameter * .52f, center
            )
            drawCircle(track, diameter * .5f - inset, style = stroke)
            val ticks = c.onBackgroundVariant.copy(alpha = .38f)
            repeat(50) { index ->
                rotate(index * 7.2f) {
                    val major = index % 5 == 0
                    drawLine(if (major) ticks else track,
                        Offset(center.x, diameter * .011f), Offset(center.x, diameter * if (major) .049f else .031f),
                        strokeWidth = diameter * if (major) .014f else .010f, cap = StrokeCap.Round)
                }
            }
            val value = if (fraction != null) progress.value.coerceIn(0f, 1f) else 0f
            if (value > 0f) {
                drawArc(accent.copy(alpha = if (dark) .20f else .15f), -90f, value * 360f, false,
                    topLeft, arcSize, style = Stroke(stroke.width * 1.7f, cap = StrokeCap.Round))
                drawArc(gradient, -90f, value * 360f, false, topLeft, arcSize, style = stroke)
                rotate(value * 360f) {
                    drawCircle(Color.White.copy(alpha = .92f), diameter * .019f, Offset(center.x, inset))
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (fraction == null) "—" else score.toString(), color = c.onBackground,
                fontSize = if (size >= 96.dp) 28.sp else 23.sp, fontWeight = FontWeight.Bold)
            Text("恢复分", color = c.onBackgroundVariant, fontSize = 10.sp)
        }
    }
}

@Composable
fun V4MetricRing(value: Double?, range: Pair<Float, Float>, color: Color, size: Dp = 36.dp) {
    val c = MiuixTheme.colorScheme
    val span = range.second - range.first
    val fraction = if (value != null && value.isFinite() && span.isFinite() && span > 0f) {
        // Preserve the existing reference interval and its 35% margin at either end.
        ((value - range.first + span * .35) / (span * 1.7)).coerceIn(0.0, 1.0).toFloat()
    } else null
    val progress = ringProgress(fraction)
    Canvas(Modifier.size(size)) {
        val stroke = Stroke(3.4.dp.toPx(), cap = StrokeCap.Round)
        val inset = stroke.width / 2f
        drawCircle(c.onBackgroundVariant.copy(alpha = .15f), this.size.minDimension / 2f - inset, style = stroke)
        val p = if (fraction != null) progress.value.coerceIn(0f, 1f) else 0f
        if (p > 0f) {
            drawArc(color, -90f, 360f * p, false,
                topLeft = Offset(inset, inset), size = Size(this.size.width - stroke.width, this.size.height - stroke.width),
                style = stroke)
        }
    }
}

@Composable
fun V4HealthRing(key: String, value: Double?, range: Pair<Float, Float>, color: Color, size: Dp = 36.dp) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        V4MetricRing(value, range, color, size)
        V4Icon(v4HealthIcon(key), color.copy(alpha = 0.92f), Modifier.size(size * 0.42f))
    }
}

@Composable
fun V4RouteMap(route: JSONArray, color: Color, dark: Boolean, modifier: Modifier = Modifier) {
    val c = MiuixTheme.colorScheme
    Canvas(modifier.clip(RoundedCornerShape(14.dp)).background(c.surfaceContainerHigh.copy(alpha = 0.55f))) {
        val pts = mutableListOf<Offset>()
        var minLat = Double.MAX_VALUE; var maxLat = -Double.MAX_VALUE
        var minLon = Double.MAX_VALUE; var maxLon = -Double.MAX_VALUE
        for (i in 0 until route.length()) {
            val p = route.optJSONArray(i) ?: continue
            val lat = p.optDouble(0, Double.NaN); val lon = p.optDouble(1, Double.NaN)
            if (lat.isNaN() || lon.isNaN()) continue
            pts += Offset(lon.toFloat(), lat.toFloat())
            minLat = minOf(minLat, lat); maxLat = maxOf(maxLat, lat)
            minLon = minOf(minLon, lon); maxLon = maxOf(maxLon, lon)
        }
        val grid = c.outline.copy(alpha = if (dark) 0.35f else 0.45f)
        var gx = 0f
        while (gx < size.width) { drawLine(grid, Offset(gx, 0f), Offset(gx, size.height), 1f); gx += 28.dp.toPx() }
        var gy = 0f
        while (gy < size.height) { drawLine(grid, Offset(0f, gy), Offset(size.width, gy), 1f); gy += 28.dp.toPx() }
        if (pts.size < 2) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = c.onBackgroundVariant.toArgb(); textSize = 11.sp.toPx(); textAlign = Paint.Align.CENTER
            }
            drawContext.canvas.nativeCanvas.drawText("暂无 GPS 路线", size.width / 2f, size.height / 2f, paint)
            return@Canvas
        }
        val pad = 16.dp.toPx()
        val spanX = max(1e-6, maxLon - minLon); val spanY = max(1e-6, maxLat - minLat)
        val scale = minOf((size.width - pad * 2) / spanX.toFloat(), (size.height - pad * 2) / spanY.toFloat())
        val offX = (size.width - spanX.toFloat() * scale) / 2f
        val offY = (size.height - spanY.toFloat() * scale) / 2f
        fun mapOff(p: Offset) = Offset(offX + (p.x - minLon).toFloat() * scale, offY + (maxLat - p.y).toFloat() * scale)
        val path = Path()
        pts.forEachIndexed { idx, p ->
            val o = mapOff(p)
            if (idx == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
        }
        drawPath(path, Color.Black.copy(alpha = 0.22f), style = Stroke(7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, color, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val first = mapOff(pts.first()); val last = mapOff(pts.last())
        drawCircle(Color.White, 7.dp.toPx(), first)
        drawCircle(Color(0xFF18A058), 5.dp.toPx(), first)
        drawCircle(Color.White, 7.dp.toPx(), last)
        drawCircle(Color(0xFFE53935), 5.dp.toPx(), last)
    }
}

// Geometry is fixed across activities, themes and lazy-list item lifetimes.
private data class BodyRegion(val slug: String, val path: Path, val isLeft: Boolean)

private fun bodyRegions(parts: List<BodyMusclePath>, back: Boolean) = parts.flatMap { part ->
    part.paths.map { svg ->
        val path = PathParser().parsePathString(svg).toPath()
        BodyRegion(part.slug, path, anatomicalLeft(path.getBounds().center.x, back))
    }
}

private val frontRegions by lazy { bodyRegions(V4BodyFront, false) }
private val backRegions by lazy { bodyRegions(V4BodyBack, true) }

@Composable
internal fun V4BodyHeatmap(report: StrengthReport, dark: Boolean, modifier: Modifier = Modifier) {
    val c = MiuixTheme.colorScheme
    val none = if (dark) Color(0xFF303A4C) else Color(0xFFDCE4F0)
    val main = if (dark) Color(0xFFFF8A80) else Color(0xFFE53935)
    val second = if (dark) Color(0xFFFFC857) else Color(0xFFF9A825)

    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(210.dp)) {
            val top = 4.dp.toPx()
            val labelH = 20.dp.toPx()
            val scale = min((size.height - top - labelH) / 1448f, (size.width / 2.15f) / 724f)
            val bodyW = 724f * scale
            val bodyH = 1448f * scale
            fun drawModel(data: List<BodyRegion>, cx: Float, viewShiftX: Float = 0f) {
                val left = cx - bodyW * 0.5f
                withTransform({
                    translate(left - viewShiftX * scale, top)
                    scale(scale, scale, pivot = Offset.Zero)
                }) {
                    data.forEach { (slug, path, isLeft) ->
                        val muscles = if (isLeft) report.left else report.right
                        val fill = when (slug) {
                            in muscles.primary -> main
                            in muscles.secondary -> second
                            else -> none
                        }
                        drawPath(path, fill)
                        drawPath(path, fill, style = Stroke(1.2f, join = StrokeJoin.Round))
                    }
                }
            }
            drawModel(frontRegions, size.width * 0.28f)
            drawModel(backRegions, size.width * 0.72f, 724f)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = c.onBackgroundVariant.toArgb(); textSize = 10.sp.toPx(); textAlign = Paint.Align.CENTER
            }
            drawContext.canvas.nativeCanvas.drawText("正面", size.width * 0.28f, top + bodyH + 14.dp.toPx(), paint)
            drawContext.canvas.nativeCanvas.drawText("背面", size.width * 0.72f, top + bodyH + 14.dp.toPx(), paint)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            listOf(
                "主要" to main,
                "次要" to second,
                "非目标" to none
            ).forEach { (label, color) ->
                Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                Spacer(Modifier.width(4.dp))
                Text(label, color = c.onBackgroundVariant, fontSize = 10.sp)
                Spacer(Modifier.width(12.dp))
            }
        }
    }
}
