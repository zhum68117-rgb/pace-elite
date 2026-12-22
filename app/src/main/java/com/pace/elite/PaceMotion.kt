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
import androidx.compose.ui.draw.drawBehind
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

/** A [Transition] plus the edge-swipe modifier that drives the same seekable timeline. */
internal class PacePageTransition(
    val transition: Transition<PaceRoute>,
    val swipeModifier: Modifier
)

/** A single timeline drives the content, fixed header and floating dock, including cancelled edge swipes. */
@Composable
internal fun rememberPageTransition(
    route: PaceRoute,
    parent: PaceRoute?,
    onBack: () -> Unit
): PacePageTransition {
    val state = remember { SeekableTransitionState(route) }
    val transition = rememberTransition(state, label = "Pace navigation")
    val scope = rememberCoroutineScope()
    LaunchedEffect(route) { state.animateTo(route) }
    val session = remember { PaceBackGestureSession() }
    val currentRoute by rememberUpdatedState(route)
    val currentParent by rememberUpdatedState(parent)
    val currentOnBack by rememberUpdatedState(onBack)

    fun begin() {
        val destination = currentParent ?: return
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
                if (sought) state.animateTo(currentRoute, tween(220, easing = PaceEase))
            } else {
                currentOnBack()
            }
        }
    }

    fun progress(p: Float) {
        session.channel?.trySend(p)
    }

    fun cancel() {
        val channel = session.channel
        session.channel = null
        session.cancelled = true
        channel?.close()
    }

    fun finish() {
        val channel = session.channel
        session.channel = null
        if (channel == null) {
            currentOnBack()
        } else {
            channel.trySend(1f)
            channel.close()
        }
    }

    val bridge = rememberPaceBackBridge(
        enabled = parent != null,
        onStart = { begin() },
        onProgress = { p -> progress(p) },
        onCancel = { cancel() },
        onInvoked = { finish() }
    )
    val swipe = remember(bridge, parent != null) { Modifier.paceBackSwipe(parent != null, bridge) }
    DisposableEffect(bridge) {
        onDispose {
            session.cancelled = true
            session.job?.cancel()
            session.channel?.close()
            session.channel = null
        }
    }
    return remember(transition, swipe) { PacePageTransition(transition, swipe) }
}

/** State used by full-screen dialogs to follow a predictive-back drag. */
internal data class PacePredictiveDismiss(
    val progress: State<Float>,
    val swipeModifier: Modifier
)

/** Drives a dialog's scale/fade and supports the same edge-swipe fallback as page navigation. */
@Composable
internal fun rememberPredictiveDismiss(onDismiss: () -> Unit): PacePredictiveDismiss {
    val progressState = remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val bridge = rememberPaceBackBridge(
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
    val swipe = remember(bridge) { Modifier.paceBackSwipe(true, bridge) }
    return remember(bridge) { PacePredictiveDismiss(progressState, swipe) }
}

/** Nothing motion: one ease-out curve (cubic-bezier(.25,.1,.25,1)); no spring, no bounce. */
private val PaceEase = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

internal fun AnimatedContentTransitionScope<PaceRoute>.paceTransform(header: Boolean): ContentTransform {
    val forward = initialState.forwardTo(targetState)
    val tabs = initialState.root && targetState.root
    val sign = if (forward) 1 else -1
    val duration = when { header -> 300; tabs -> 240; else -> 320 }
    val slide = tween<IntOffset>(durationMillis = duration, easing = PaceEase)
    if (header) {
        // Keep labels on separate sides of the moving edge even if a back swipe is held midway.
        return (slideInHorizontally(slide) { it * sign } togetherWith
            slideOutHorizontally(slide) { -it * sign }).using(null)
    }
    val incoming = when { tabs -> .30f; forward -> 1f; else -> .24f }
    val outgoing = when { tabs -> .30f; forward -> .24f; else -> 1f }
    // Secondary screens carry their own background. Keep the top page opaque during a back drag.
    val enter = slideInHorizontally(slide) { (it * incoming).toInt() * sign } + when {
        tabs -> fadeIn(tween(180, easing = PaceEase))
        forward -> EnterTransition.None
        else -> fadeIn(tween(200, easing = PaceEase), initialAlpha = .70f)
    }
    val exit = slideOutHorizontally(slide) { -(it * outgoing).toInt() * sign } + when {
        tabs -> fadeOut(tween(160, easing = PaceEase))
        forward -> fadeOut(tween(160, easing = PaceEase), targetAlpha = .80f)
        else -> ExitTransition.None
    }
    // Every entry keeps the same stacking order on push, pop and cancelled back.
    // A second pop must not put both pages at the same z-index.
    return (enter togetherWith exit).apply { targetContentZIndex = targetState.depth.toFloat() }.using(null)
}

internal val LocalRealGlass = staticCompositionLocalOf { true }

/**
 * Nothing OS surface: a flat paper block with a 1dp hairline. No blur, no gradient, no shadow.
 * Kept under the old name so every call-site keeps its signature.
 */
@Composable
internal fun Modifier.paceGlass(
    source: LayerBackdrop?, dark: Boolean, radius: Dp, floating: Boolean = false
): Modifier = paceSurface(dark, radius)

internal fun paceEdge(dark: Boolean): Brush = SolidColor(PaceN.border(dark))

/** Paper block: flat fill + hairline stroke. Hierarchy comes from spacing, not elevation. */
internal fun Modifier.paceSurface(dark: Boolean, radius: Dp): Modifier {
    val shape = RoundedCornerShape(radius)
    val fill = PaceN.surface(dark)
    val line = PaceN.border(dark)
    return this.clip(shape).background(fill).border(1.dp, line, shape)
}

/** Nothing hardware actions: ink pill for primary, hairline outline for secondary. Flat, no shadow. */
internal fun Modifier.paceAction(primary: Boolean, enabled: Boolean, dark: Boolean): Modifier {
    val shape = RoundedCornerShape(PaceN.ControlRadius)
    val fill = when {
        !enabled -> PaceN.raised(dark)
        primary -> PaceN.display(dark)
        else -> Color.Transparent
    }
    val line = when {
        !enabled -> PaceN.border(dark)
        primary -> Color.Transparent
        else -> PaceN.borderVisible(dark)
    }
    return elasticPress(enabled, .05f).clip(shape)
        .background(fill)
        .border(1.dp, line, shape)
}

@Composable
internal fun PaceFeaturePanel(
    source: LayerBackdrop?, dark: Boolean, modifier: Modifier = Modifier,
    padding: Dp = 16.dp, onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val surface = modifier.fillMaxWidth().elasticPress(onClick != null, .016f).paceSurface(dark, PaceN.CardRadius)
    Column(
        surface.then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)).padding(padding),
        content = content
    )
}

/** Sticky top bar: solid paper + 1dp hairline; nothing floats over the list. */
@Composable
internal fun Modifier.flatHeader(source: LayerBackdrop?, dark: Boolean): Modifier {
    val tint = PaceN.bg(dark)
    val line = PaceN.border(dark)
    return this.background(tint).drawBehind {
        drawLine(line, Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), 1.dp.toPx())
    }
}
