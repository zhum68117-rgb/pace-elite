package com.pace.elite

import android.animation.ValueAnimator
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class PaceTabItem(val icon: V4IconKind, val label: String, val description: String)

private val PaceTabs = listOf(
    PaceTabItem(V4IconKind.Home, "主页", "主页"),
    PaceTabItem(V4IconKind.Run, "训练", "训练"),
    PaceTabItem(V4IconKind.Coach, "教练", "教练"),
    PaceTabItem(V4IconKind.Profile, "我的", "我的")
)

private val FlowCobalt = Color(0xFF4F7DFF)
private val FlowCyan = Color(0xFF35D3FF)
private val FlowViolet = Color(0xFF9A7BFF)

/**
 * ColorOS 17 "流光" dock in a Nothing-OS ink capsule:
 * - an aurora spotlight slides between tabs with a springy settle
 * - a conic light ring orbits the capsule edge
 * - a soft luminous band keeps drifting across the glass
 * - the active tab lights a five-dot Glyph strip (the only bright accent inside the dock)
 */
@Composable
internal fun PaceTabBar(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    backdrop: LayerBackdrop?,
    dark: Boolean,
    modifier: Modifier = Modifier
) {
    val animate = ValueAnimator.areAnimatorsEnabled()
    val selection = remember { Animatable(selectedIndex.toFloat()) }
    LaunchedEffect(selectedIndex) {
        if (animate) selection.animateTo(selectedIndex.toFloat(), spring(dampingRatio = .74f, stiffness = 360f))
        else selection.snapTo(selectedIndex.toFloat())
    }
    val flow: State<Float>? = if (animate) {
        val transition = rememberInfiniteTransition(label = "Pace flow")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable<Float>(tween(7600, easing = LinearEasing)),
            label = "Pace flow phase"
        )
    } else null
    val shape = RoundedCornerShape(34.dp)
    val ink = if (dark) listOf(Color(0xFF1B1F27), Color(0xFF0E1015))
    else listOf(Color(0xFF181B22), Color(0xFF08090C))
    val hairline = if (dark) Color(0xFF2F3542) else Color(0xFF20242D)
    val accent = if (dark) Color(0xFF8FB0FF) else Color(0xFF7FA4FF)

    Box(
        modifier
            .fillMaxWidth()
            .height(68.dp)
            .shadow(
                if (dark) 0.dp else 16.dp, shape, clip = false,
                ambientColor = Color.Black.copy(alpha = .18f),
                spotColor = Color.Black.copy(alpha = .22f)
            )
            .clip(shape)
            .background(Brush.verticalGradient(ink))
            .border(1.dp, hairline, shape)
            .drawBehind {
                val w = size.width
                val h = size.height
                val pad = 6.dp.toPx()
                val itemW = (w - pad * 2f) / PaceTabs.size
                val centerX = pad + itemW * (selection.value + 0.5f)
                val p = flow?.value

                // 1. Aurora spotlight that travels with the selected tab.
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            FlowCobalt.copy(alpha = .30f),
                            FlowCyan.copy(alpha = .10f),
                            Color.Transparent
                        ),
                        center = Offset(centerX, h * .55f),
                        radius = itemW * .92f
                    ),
                    radius = itemW * .92f,
                    center = Offset(centerX, h * .55f)
                )

                // 2. Soft luminous band drifting across the glass.
                if (p != null) {
                    val sweep = ((p * 1.15f + .08f) % 1f)
                    val sx = -w * .3f + sweep * (w * 1.6f)
                    val band = w * .24f
                    drawRect(
                        Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                FlowCyan.copy(alpha = .07f),
                                Color.White.copy(alpha = .075f),
                                FlowViolet.copy(alpha = .06f),
                                Color.Transparent
                            ),
                            start = Offset(sx - band, 0f), end = Offset(sx + band, h)
                        ),
                        topLeft = Offset.Zero, size = Size(w, h)
                    )
                }

                // 3. Top specular so the capsule reads as hardware, not a flat blob.
                drawRect(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = .09f), Color.Transparent),
                        startY = 0f, endY = h * .46f
                    ),
                    topLeft = Offset.Zero, size = Size(w, h)
                )

                // 4. Light comet orbiting the capsule edge (ColorOS 17 style flow light).
                if (p != null) {
                    val inset = 1.dp.toPx()
                    val edge = Path().apply {
                        addRoundRect(
                            RoundRect(
                                left = inset, top = inset, right = w - inset, bottom = h - inset,
                                cornerRadius = CornerRadius(h * .5f, h * .5f)
                            )
                        )
                    }
                    val measure = PathMeasure().apply { setPath(edge, false) }
                    val total = measure.length
                    if (total > 0f) {
                        fun segment(from: Float, length: Float): Path {
                            val out = Path()
                            val a = ((from % total) + total) % total
                            val b = a + length
                            if (b <= total) {
                                measure.getSegment(a, b, out, true)
                            } else {
                                measure.getSegment(a, total, out, true)
                                measure.getSegment(0f, b - total, out, false)
                            }
                            return out
                        }
                        val head = p * total
                        val tail = segment(head - total * .30f, total * .30f)
                        val core = segment(head - total * .14f, total * .14f)
                        val tailColor = if (dark) FlowCyan else Color(0xFF5AD8FF)
                        val coreColor = if (dark) Color(0xFFEAF4FF) else Color(0xFFD9F2FF)
                        drawPath(tail, tailColor.copy(alpha = .16f), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(tail, tailColor.copy(alpha = .62f), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(core, coreColor.copy(alpha = .95f), style = Stroke(1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        // A second, dimmer comet on the opposite side.
                        val head2 = (p + .5f) * total
                        val tail2 = segment(head2 - total * .16f, total * .16f)
                        drawPath(tail2, FlowViolet.copy(alpha = .40f), style = Stroke(1.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }

                // 5. Selected capsule: a lit glass slab behind the active tab.
                val slabLeft = pad + itemW * selection.value
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(accent.copy(alpha = .18f), accent.copy(alpha = .045f)),
                        startY = 4.dp.toPx(), endY = h - 4.dp.toPx()
                    ),
                    topLeft = Offset(slabLeft + 5.dp.toPx(), 5.dp.toPx()),
                    size = Size(itemW - 10.dp.toPx(), h - 10.dp.toPx()),
                    cornerRadius = CornerRadius((h - 10.dp.toPx()) * .5f, (h - 10.dp.toPx()) * .5f)
                )
            }
    ) {
        Row(
            Modifier.matchParentSize().padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PaceTabs.forEachIndexed { i, item ->
                val selected = i == selectedIndex
                val iconScale by animateFloatAsState(
                    if (selected) 1f else .94f,
                    spring(.62f, 520f),
                    label = "Glyph icon scale"
                )
                val tint by animateColorAsState(
                    if (selected) Color(0xFFF7F8FA) else Color(0xFF8A91A0),
                    tween(200),
                    label = "Glyph tint"
                )
                val interaction = remember { MutableInteractionSource() }
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .elasticPress(depth = .05f)
                        .semantics {
                            contentDescription = item.description
                            this.selected = selected
                        }
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Tab
                        ) { onSelect(i) }
                        .padding(top = 9.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    V4Icon(
                        item.icon, tint,
                        Modifier.size(22.dp).graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                        strokeWidth = if (selected) 2.0f else 1.8f
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        item.label,
                        color = tint,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        letterSpacing = .4.sp,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(4.dp))
                    GlyphStrip(selected, flow, accent, Modifier.width(18.dp).height(3.5.dp))
                }
            }
        }
    }
}

/** Five-dot dot-matrix strip: the Nothing-style "Glyph" cue for the active tab. */
@Composable
private fun GlyphStrip(selected: Boolean, phase: State<Float>?, accent: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val count = 5
        val r = size.height / 2f
        val gap = (size.width - 2 * r) / (count - 1)
        val p = phase?.value
        for (i in 0 until count) {
            val cx = r + gap * i
            if (selected) {
                val wave = if (p == null) 1f else {
                    val t = (p * 2f + i * 0.13f) % 1f
                    1f - abs(t * 2f - 1f)
                }
                drawCircle(accent.copy(alpha = .42f + .58f * wave), r, Offset(cx, size.height / 2f))
            } else {
                drawCircle(Color.White.copy(alpha = .16f), r * .82f, Offset(cx, size.height / 2f))
            }
        }
    }
}
