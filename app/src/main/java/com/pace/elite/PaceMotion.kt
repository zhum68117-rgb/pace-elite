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
                if (canSeek) {
                    sought = true
                    state.seekTo(event.progress.coerceIn(0f, 1f), destination)
                }
            }
            onBack()
        } catch (_: CancellationException) {
            if (sought) scope.launch {
                state.animateTo(route, spring(dampingRatio = .86f, stiffness = 430f))
            }
        }
    }
    return transition
}

/** Drives a dialog's scale/fade directly from Android's predictive-back gesture progress. */
@Composable
internal fun rememberPredictiveDismissProgress(onDismiss: () -> Unit): State<Float> {
    val progressState = remember { mutableFloatStateOf(0f) }
    PredictiveBackHandler(enabled = true) { progress ->
        try {
            progress.collect { event -> progressState.floatValue = event.progress.coerceIn(0f, 1f) }
            onDismiss()
        } finally {
            progressState.floatValue = 0f
        }
    }
    return progressState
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
        base.copy(refract = GlassRefract(1.42f), edge = base.edge.copy(width = 15f, thickness = 16f))
    }
    val material = remember(dark, floating) {
        GlassMaterial(
            blurRadius = if (floating) 20.dp else 12.dp,
            first = GlassColorLayer(
                if (dark) Color(0xFF0C1016).copy(alpha = if (floating) .84f else .58f)
                else Color.White.copy(alpha = if (floating) .84f else .64f),
                GlassColorBlendMode.SrcOver
            )
        )
    }
    val fallback = Modifier.clip(shape).background(if (dark) Color(0xFF14181F) else Color(0xFFF6F7FA))
    val surface = if (enabled) glassPanel(
        backdrop = source, shape = shape, style = style, material = material, shading = true,
        shadow = if (floating) GlassShadows.Regular else null, fallback = fallback
    ) else then(fallback)
    return surface.clip(shape).border(.7.dp, paceEdge(dark), shape)
}

internal fun paceEdge(dark: Boolean): Brush = if (dark)
    Brush.linearGradient(listOf(Color(0x33E4EBF5), Color(0x142A3340), Color(0x1A4A5668), Color(0x14E4EBF5)))
else Brush.linearGradient(listOf(Color(0xF2FFFFFF), Color(0xBEFFFFFF), Color(0x99D4DAE3), Color(0xCCFFFFFF)))

/** Calm, mostly opaque cards with a hairline edge and restrained elevation. */
internal fun Modifier.paceSurface(dark: Boolean, radius: Dp): Modifier {
    val shape = RoundedCornerShape(radius)
    val fill = if (dark) listOf(Color(0xF514181F), Color(0xEC10141A))
    else listOf(Color(0xFAFFFFFF), Color(0xF7FAFBFD))
    val shadowModifier = this.shadow(
        if (dark) 7.dp else 9.dp, shape, clip = false,
        ambientColor = Color.Black.copy(alpha = if (dark) .16f else .05f),
        spotColor = PaceVisual.Blue.copy(alpha = if (dark) .07f else .055f)
    )
    return shadowModifier.clip(shape).background(Brush.linearGradient(fill)).border(.75.dp, paceEdge(dark), shape)
}

internal fun Modifier.paceAction(primary: Boolean, enabled: Boolean, dark: Boolean): Modifier {
    val shape = RoundedCornerShape(50)
    val fill = when {
        !enabled -> if (dark) listOf(Color(0xFF202630), Color(0xFF242B35)) else listOf(Color(0xFFE4E8F0), Color(0xFFDFE4EC))
        primary && dark -> listOf(Color(0xFFE6EEFF), Color(0xFFC4D7FF))
        primary -> listOf(Color(0xFF4A79ED), Color(0xFF2D5BD4))
        dark -> listOf(Color(0xFF232A34), Color(0xFF1B2129))
        else -> listOf(Color(0xFFF3F5F9), Color(0xFFE9EDF4))
    }
    val shadowModifier = if (enabled) {
        this.shadow(
            if (primary) 7.dp else 2.dp, shape, clip = false,
            ambientColor = (if (primary) PaceVisual.Blue else Color.Black).copy(
                alpha = when { primary && !dark -> .18f; primary -> .10f; dark -> .18f; else -> .07f }),
            spotColor = (if (primary) PaceVisual.Blue else Color.Black).copy(
                alpha = when { primary && !dark -> .26f; primary -> .13f; dark -> .16f; else -> .08f })
        )
    } else this
    return shadowModifier.elasticPress(enabled, .05f).clip(shape).background(Brush.linearGradient(fill))
        .border(.75.dp, Brush.verticalGradient(listOf(
            Color.White.copy(alpha = if (dark) .18f else .46f),
            Color.White.copy(alpha = if (dark) .02f else .08f)
        )), shape)
}

@Composable
internal fun PaceFeaturePanel(
    source: LayerBackdrop?, dark: Boolean, modifier: Modifier = Modifier,
    padding: Dp = 18.dp, onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val panelShape = RoundedCornerShape(26.dp)
    val surface = modifier.fillMaxWidth().elasticPress(onClick != null, .016f)
        .shadow(10.dp, panelShape, clip = false,
            ambientColor = Color.Black.copy(alpha = if (dark) .22f else .08f),
            spotColor = PaceVisual.Blue.copy(alpha = if (dark) .09f else .06f))
        .paceGlass(source, dark, 26.dp)
        .background(Brush.linearGradient(if (dark) listOf(
            Color(0xFF171C24).copy(alpha = .95f),
            Color(0xFF10141A).copy(alpha = .92f),
            Color(0xFF24365A).copy(alpha = .18f)
        ) else listOf(
            Color.White.copy(alpha = .97f),
            Color(0xFFFBFCFE).copy(alpha = .92f),
            Color(0xFFEAF0FF).copy(alpha = .36f)
        )))
        .drawWithCache {
            val w = size.width
            val h = size.height
            val tint = PaceVisual.Blue.copy(alpha = if (dark) .10f else .06f)
            val bloom = Brush.radialGradient(listOf(tint, tint.copy(alpha = 0f)),
                center = Offset(w, 0f), radius = w * .78f)
            onDrawBehind { drawCircle(bloom, radius = w * .78f, center = Offset(w, 0f)) }
        }
        .border(.7.dp, paceEdge(dark), panelShape)
    Column(
        surface.then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)).padding(padding),
        content = content
    )
}

@Composable
internal fun Modifier.flatHeader(source: LayerBackdrop?, dark: Boolean): Modifier {
    val tint = if (dark) Color(0xFF0B0E13) else Color(0xFFF4F5F7)
    val active = LocalRealGlass.current
    // The effect and compositor must share the ramp. A uniform blur ignores progressiveGradient.
    val ramp = ProgressiveBlur.Top.copy(curve = 1.25f)
    val panel = if (active && source != null) drawBackdrop(
        backdrop = source, shape = { RectangleShape },
        effects = { progressiveBlur(22.dp.toPx(), gradient = ramp) },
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
