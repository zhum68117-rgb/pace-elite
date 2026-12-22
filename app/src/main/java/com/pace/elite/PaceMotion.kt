package com.pace.elite

import android.animation.ValueAnimator
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.blur.*
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.*

/** Observe the gesture without taking ownership away from clickable, scroll or accessibility. */
internal fun Modifier.elasticPress(enabled: Boolean = true, depth: Float = .045f): Modifier =
    if (!enabled || !ValueAnimator.areAnimatorsEnabled()) this else composed {
        val pressure = remember { Animatable(0f) }
        var origin by remember { mutableStateOf(TransformOrigin.Center) }
        graphicsLayer {
            val p = pressure.value
            scaleX = 1f - depth * p
            scaleY = 1f - depth * 1.18f * p
            transformOrigin = origin
        }.pointerInput(pressure) {
            coroutineScope {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val start = down.position
                    origin = TransformOrigin(.35f + .3f * (start.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f), .5f)
                    // A list drag often starts on a control. Wait briefly before compressing it.
                    val push = launch {
                        delay(42)
                        pressure.animateTo(1f, spring(.90f, 1450f))
                    }
                    var cancelled = false
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        cancelled = change == null || (change.position - start).getDistance() > viewConfiguration.touchSlop ||
                            event.changes.size > 1
                    } while (!cancelled && change?.pressed == true)
                    push.cancel()
                    launch {
                        if (!cancelled && pressure.value < .75f) {
                            pressure.animateTo(.75f, tween(38, easing = LinearOutSlowInEasing))
                        }
                        pressure.animateTo(0f, spring(if (cancelled) 1f else .52f, 720f))
                    }
                }
            }
        }
    }

internal data class PaceRoute(val key: String, val depth: Int) {
    val tab: Int? get() = key.removePrefix("tab:").toIntOrNull()
    val root: Boolean get() = depth == 0
    fun forwardTo(next: PaceRoute): Boolean =
        if (root && next.root) (next.tab ?: 0) > (tab ?: 0) else next.depth >= depth
}

/** A destination and its parent are derived from the same immutable stack for gestures and button back. */
internal data class PaceNavigation(val tab: Int = 0, private val pages: List<String> = emptyList()) {
    val page: String? get() = pages.lastOrNull()
    fun containsPage(name: String) = name in pages
    val current: PaceRoute get() = routeAt(pages.size)
    val parent: PaceRoute? get() = if (pages.isEmpty()) null else routeAt(pages.size - 1)
    private fun routeAt(depth: Int) = PaceRoute(if (depth == 0) "tab:$tab" else "page:${pages[depth - 1]}", depth)
    fun open(target: String?): PaceNavigation = when {
        target == page -> this
        target == null -> copy(pages = pages.dropLast(1))
        else -> copy(pages = pages + target)
    }
}

/** A single timeline drives the content, fixed header and floating dock, including cancelled edge swipes. */
@Composable
internal fun rememberPageTransition(
    route: PaceRoute,
    parent: PaceRoute?,
    onBack: () -> Unit
): Transition<PaceRoute> {
    val state = remember { SeekableTransitionState(route) }
    val transition = rememberTransition(state, label = "Pace navigation")
    val scope = rememberCoroutineScope()
    LaunchedEffect(route) { state.animateTo(route) }
    PredictiveBackHandler(enabled = parent != null) { progress ->
        val destination = parent ?: return@PredictiveBackHandler
        val canSeek = state.currentState == route && state.targetState == route
        var sought = false
        try {
            progress.collect { event ->
                if (canSeek && event.progress > 0f) {
                    sought = true
                    state.seekTo((event.progress * .63f).coerceIn(0f, .63f), destination)
                }
            }
            onBack()
        } catch (_: CancellationException) {
            if (sought) scope.launch { state.animateTo(route, tween(190, easing = FastOutSlowInEasing)) }
        }
    }
    return transition
}

internal fun AnimatedContentTransitionScope<PaceRoute>.paceTransform(header: Boolean): ContentTransform {
    val forward = initialState.forwardTo(targetState)
    val tabs = initialState.root && targetState.root
    val sign = if (forward) 1 else -1
    val slide = spring<IntOffset>(dampingRatio = .87f, stiffness = if (tabs) 580f else 440f,
        visibilityThreshold = IntOffset(1, 1))
    if (header) {
        // Keep labels on separate sides of the moving edge even if a back swipe is held midway.
        return (slideInHorizontally(slide) { it * sign } togetherWith
            slideOutHorizontally(slide) { -it * sign }).using(null)
    }
    val incoming = when { tabs -> .38f; forward -> 1f; else -> .26f }
    val outgoing = when { tabs -> .38f; forward -> .26f; else -> 1f }
    // Secondary screens carry their own background. Keep the top page opaque during a back drag.
    val enter = slideInHorizontally(slide) { (it * incoming).toInt() * sign } + when {
        tabs -> fadeIn(tween(150, 12)) + scaleIn(spring(.68f, 565f), initialScale = .972f)
        forward -> EnterTransition.None
        else -> fadeIn(tween(175), initialAlpha = .75f) + scaleIn(spring(.68f, 525f), initialScale = .945f)
    }
    val exit = slideOutHorizontally(slide) { -(it * outgoing).toInt() * sign } + when {
        tabs -> fadeOut(tween(122)) + scaleOut(tween(155), targetScale = .984f)
        forward -> fadeOut(tween(145), targetAlpha = .75f) + scaleOut(tween(205), targetScale = .949f)
        else -> ExitTransition.None
    }
    // Every entry keeps the same stacking order on push, pop and cancelled back.
    // A second pop must not put both pages at the same z-index.
    return (enter togetherWith exit).apply { targetContentZIndex = targetState.depth.toFloat() }.using(null)
}

internal val LocalRealGlass = staticCompositionLocalOf { true }

/** Capture only already-rendered layers. Text and controls are drawn after the material. */
@Composable
internal fun Modifier.paceGlass(
    source: LayerBackdrop?, dark: Boolean, radius: Dp, floating: Boolean = false
): Modifier {
    val shape = remember(radius) { GlassShape(radius) }
    val enabled = LocalRealGlass.current && source != null
    val style = remember(dark) {
        val base = GlassDefaults.style(dark)
        base.copy(refract = GlassRefract(1.46f), edge = base.edge.copy(width = 18f, thickness = 20f))
    }
    val material = remember(dark, floating) {
        GlassMaterial(
            blurRadius = if (floating) 22.dp else 14.dp,
            first = GlassColorLayer(
                if (dark) Color(0xFF0A1930).copy(alpha = if (floating) .76f else .42f)
                else Color.White.copy(alpha = if (floating) .72f else .40f),
                GlassColorBlendMode.SrcOver
            )
        )
    }
    val fallback = Modifier.clip(shape).background(if (dark) Color(0xFF12243E) else Color(0xFFF3F8FF))
    val surface = if (enabled) glassPanel(
        backdrop = source, shape = shape, style = style, material = material, shading = true,
        shadow = if (floating) GlassShadows.Regular else null, fallback = fallback
    ) else then(fallback)
    return surface.clip(shape).border(.65.dp, paceEdge(dark), shape)
}

internal fun paceEdge(dark: Boolean): Brush = if (dark)
    Brush.linearGradient(listOf(Color(0x70D9ECFF), Color(0x263C6B96), Color(0x304B8FC0), Color(0x58C7E9FF)))
else Brush.linearGradient(listOf(Color.White, Color(0xD9FFFFFF), Color(0x6688A9CA), Color(0xE6FFFFFF)))

/** Soft luminous surfaces for repeated list items. Only prominent panels sample the live backdrop. */
internal fun Modifier.paceSurface(dark: Boolean, radius: Dp): Modifier {
    val shape = RoundedCornerShape(radius)
    val fill = if (dark) listOf(Color(0xF01C304D), Color(0xE6112037))
    else listOf(Color(0xFAFFFFFF), Color(0xEBF4F9FF))
    val shadowModifier = Modifier.shadow(
        if (dark) 12.dp else 15.dp, shape, clip = false,
        ambientColor = Color.Black.copy(alpha = if (dark) .20f else .07f),
        spotColor = if (dark) PaceVisual.Blue.copy(alpha = .16f) else PaceVisual.Blue.copy(alpha = .12f)
    )
    return shadowModifier.clip(shape).background(Brush.linearGradient(fill)).border(.8.dp, paceEdge(dark), shape)
}

internal fun Modifier.paceAction(primary: Boolean, enabled: Boolean, dark: Boolean): Modifier {
    val shape = RoundedCornerShape(50)
    val fill = when {
        !enabled -> if (dark) listOf(Color(0xFF263750), Color(0xFF2B3B55)) else listOf(Color(0xFFDDE7F5), Color(0xFFD5E1F2))
        primary && dark -> listOf(Color(0xFFCAE6FF), Color(0xFF97C0FF))
        primary -> listOf(Color(0xFF4698FF), Color(0xFF1766E8), Color(0xFF0EA6CB))
        dark -> listOf(Color(0xFF2E4262), Color(0xFF1D304D))
        else -> listOf(Color(0xFFF0F6FF), Color(0xFFDEEDFF))
    }
    val shadowModifier = if (enabled) {
        Modifier.shadow(
            if (primary) 11.dp else 5.dp, shape, clip = false,
            ambientColor = (if (primary) PaceVisual.Blue else Color.Black).copy(alpha = if (primary && !dark) .28f else .14f),
            spotColor = (if (primary) PaceVisual.Blue else Color.Black).copy(alpha = if (primary && !dark) .42f else .18f)
        )
    } else Modifier
    return shadowModifier.elasticPress(enabled, .055f).clip(shape).background(Brush.linearGradient(fill))
        .border(.8.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) .26f else .64f),
            Color.White.copy(alpha = if (dark) .03f else .12f))), shape)
}

@Composable
internal fun PaceFeaturePanel(
    source: LayerBackdrop?, dark: Boolean, modifier: Modifier = Modifier,
    padding: Dp = 17.dp, onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val accent = if (dark) Color(0xFF8FD5FF) else Color(0xFF2478F4)
    val base = if (dark) Color(0xFF10243E) else Color.White
    val panelShape = RoundedCornerShape(24.dp)
    val surface = modifier.fillMaxWidth().elasticPress(onClick != null, .018f)
        .shadow(14.dp, panelShape, clip = false,
            ambientColor = Color.Black.copy(alpha = if (dark) .22f else .09f),
            spotColor = PaceVisual.Blue.copy(alpha = if (dark) .20f else .13f))
        .paceGlass(source, dark, 24.dp)
        .background(Brush.linearGradient(listOf(
            base.copy(alpha = if (dark) .82f else .90f),
            base.copy(alpha = if (dark) .54f else .68f),
            accent.copy(alpha = if (dark) .10f else .075f)
        )))
        .drawWithCache {
            // Layered curves echo a running track and a soft aqua light bloom behind the content.
            val w = size.width
            val h = size.height
            val paths = (0..7).map { i ->
                val n = i * 6.dp.toPx()
                Path().apply {
                    moveTo(w * .34f + n, h + 14.dp.toPx())
                    cubicTo(w * .76f + n, h * .92f, w * .68f + n, h * .13f, w + n, -10.dp.toPx())
                }
            }
            val stroke = Stroke(1.05.dp.toPx())
            val tint = Brush.linearGradient(listOf(accent.copy(alpha = 0f), accent.copy(alpha = if (dark) .22f else .14f)),
                start = Offset(w * .46f, h * .66f), end = Offset(w, 0f))
            val bloom = Brush.radialGradient(
                listOf(PaceVisual.Aqua.copy(alpha = if (dark) .20f else .13f), Color.Transparent),
                center = Offset(w * .93f, h * .02f), radius = w * .72f
            )
            onDrawBehind {
                drawCircle(bloom, radius = w * .72f, center = Offset(w * .93f, h * .02f))
                paths.forEach { drawPath(it, tint, style = stroke) }
            }
        }
        .border(.65.dp, paceEdge(dark), panelShape)
    Column(
        surface.then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)).padding(padding),
        content = content
    )
}

@Composable
internal fun Modifier.flatHeader(source: LayerBackdrop?, dark: Boolean): Modifier {
    val tint = if (dark) Color(0xFF0A1729) else Color(0xFFF4F8FF)
    val active = LocalRealGlass.current
    // The effect and compositor must share the ramp. A uniform blur ignores progressiveGradient.
    val ramp = ProgressiveBlur.Top.copy(curve = 1.25f)
    val panel = if (active && source != null) drawBackdrop(
        backdrop = source, shape = { RectangleShape },
        effects = { progressiveBlur(24.dp.toPx(), gradient = ramp) },
        progressiveGradient = ramp
    ) else this
    return panel.background(Brush.verticalGradient(
        0f to tint.copy(alpha = .94f),
        .50f to tint.copy(alpha = if (active) .76f else .90f),
        .75f to tint.copy(alpha = if (active) .46f else .66f),
        .93f to tint.copy(alpha = .055f),
        1f to tint.copy(alpha = 0f)
    ))
}
