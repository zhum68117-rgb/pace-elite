package com.pace.elite

import android.animation.ValueAnimator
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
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

private class PaceBackGestureSession {
    var channel: Channel<Float>? = null
    var job: Job? = null
    var cancelled = false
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
    val session = remember { PaceBackGestureSession() }
    val currentRoute by rememberUpdatedState(route)
    val currentParent by rememberUpdatedState(parent)
    val currentOnBack by rememberUpdatedState(onBack)
    rememberSystemPredictiveBack(
        enabled = parent != null,
        onStart = {
            val destination = currentParent ?: return@rememberSystemPredictiveBack
            val canSeek = state.currentState == currentRoute && state.targetState == currentRoute
            session.job?.cancel()
            session.cancelled = false
            val channel = Channel<Float>(Channel.CONFLATED)
            session.channel = channel
            session.job = scope.launch {
                var sought = false
                for (p in channel) {
                    if (canSeek) {
                        sought = true
                        state.seekTo(p.coerceIn(0f, 1f), destination)
                    }
                }
                if (session.cancelled) {
                    if (sought) state.animateTo(currentRoute, spring(dampingRatio = .86f, stiffness = 430f))
                } else {
                    currentOnBack()
                }
            }
        },
        onProgress = { p -> session.channel?.trySend(p) },
        onCancel = {
            val channel = session.channel
            session.channel = null
            session.cancelled = true
            channel?.close()
        },
        onInvoked = {
            val channel = session.channel
            session.channel = null
            if (channel == null) currentOnBack() else {
                channel.trySend(1f)
                channel.close()
            }
        }
    )
    return transition
}

/** Drives a dialog's scale/fade directly from Android's predictive-back gesture progress. */
@Composable
internal fun rememberPredictiveDismissProgress(onDismiss: () -> Unit): State<Float> {
    val progressState = remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    rememberSystemPredictiveBack(
        enabled = true,
        onStart = { progressState.floatValue = 0f },
        onProgress = { p -> progressState.floatValue = p.coerceIn(0f, 1f) },
        onCancel = {
            scope.launch {
                animate(progressState.floatValue, 0f, animationSpec = spring(dampingRatio = .86f, stiffness = 420f)) { value, _ ->
                    progressState.floatValue = value
                }
            }
        },
        onInvoked = {
            progressState.floatValue = 1f
            currentOnDismiss()
        }
    )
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
    Brush.linearGradient(listOf(Color(0x38E4EBF5), Color(0x162A3340), Color(0x1C4A5668), Color(0x18E4EBF5)))
else Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xC8FFFFFF), Color(0xB8D4DAE3), Color(0xD6FFFFFF)))

/**
 * Nothing-OS inspired flat paper block: a quiet tonal fill with no shadow and no outline.
 * Separation comes from whitespace and radius rather than elevation.
 */
internal fun Modifier.paceSurface(dark: Boolean, radius: Dp): Modifier {
    val shape = RoundedCornerShape(radius)
    val fill = if (dark) listOf(Color(0xFF101216), Color(0xFF0D0F13))
    else listOf(Color(0xFFFFFFFF), Color(0xFFFDFDFE))
    return this.clip(shape).background(Brush.verticalGradient(fill))
}

/** Monochrome hardware-style actions: ink fill for primary, hairline outline for secondary. */
internal fun Modifier.paceAction(primary: Boolean, enabled: Boolean, dark: Boolean): Modifier {
    val shape = RoundedCornerShape(50)
    val fill = when {
        !enabled -> listOf(
            if (dark) Color(0xFF1B1E24) else Color(0xFFECEEF1),
            if (dark) Color(0xFF1B1E24) else Color(0xFFECEEF1)
        )
        primary && dark -> listOf(Color(0xFFF5F6F9), Color(0xFFE4E7ED))
        primary -> listOf(Color(0xFF1A1C21), Color(0xFF0B0C0F))
        dark -> listOf(Color(0xFF121418), Color(0xFF121418))
        else -> listOf(Color(0xFFFFFFFF), Color(0xFFFFFFFF))
    }
    val edge = when {
        primary -> Brush.verticalGradient(listOf(
            Color.White.copy(alpha = if (dark) .30f else .14f),
            Color.White.copy(alpha = if (dark) .06f else .0f)
        ))
        else -> Brush.verticalGradient(listOf(
            if (dark) Color(0xFF2C3038) else Color(0xFFD7DAE0),
            if (dark) Color(0xFF23262C) else Color(0xFFE4E6EA)
        ))
    }
    val shadowModifier = if (enabled && primary) this.shadow(
        6.dp, shape, clip = false,
        ambientColor = Color.Black.copy(alpha = if (dark) .30f else .16f),
        spotColor = Color.Black.copy(alpha = if (dark) .30f else .20f)
    ) else this
    return shadowModifier.elasticPress(enabled, .05f).clip(shape)
        .background(Brush.linearGradient(fill))
        .border(.8.dp, edge, shape)
}

@Composable
internal fun PaceFeaturePanel(
    source: LayerBackdrop?, dark: Boolean, modifier: Modifier = Modifier,
    padding: Dp = 18.dp, onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val surface = modifier.fillMaxWidth().elasticPress(onClick != null, .016f).paceSurface(dark, 24.dp)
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
