package com.pace.elite

import android.animation.ValueAnimator
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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

/** A destination and its parent are derived from the same immutable stack for back and transitions. */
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

/** Nothing motion: one crisp ease-out curve, no spring and no bounce. */
internal val PaceEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * Pages lead with a short travel + fade: forward entries come from the right, exits settle left;
 * back reverses that with the outgoing page lifting away. Tabs use a quieter fade-through.
 */
internal fun AnimatedContentTransitionScope<PaceRoute>.paceTransform(header: Boolean): ContentTransform {
    val forward = initialState.forwardTo(targetState)
    val tabs = initialState.root && targetState.root
    val sign = if (forward) 1 else -1

    if (header) {
        val enter = fadeIn(tween(180, delayMillis = 20, easing = PaceEase), initialAlpha = .55f) +
            slideInHorizontally(tween(280, easing = PaceEase)) { (it * 0.16f).toInt() * sign }
        val exit = fadeOut(tween(160, easing = PaceEase), targetAlpha = .45f) +
            slideOutHorizontally(tween(240, easing = PaceEase)) { -(it * 0.12f).toInt() * sign }
        return (enter togetherWith exit).using(null)
    }

    if (tabs) {
        val enter = fadeIn(tween(230, easing = PaceEase)) +
            slideInHorizontally(tween(300, easing = PaceEase)) { (it * 0.06f).toInt() * sign } +
            scaleIn(tween(300, easing = PaceEase), initialScale = 0.988f)
        val exit = fadeOut(tween(180, easing = PaceEase)) +
            slideOutHorizontally(tween(220, easing = PaceEase)) { -(it * 0.04f).toInt() * sign } +
            scaleOut(tween(220, easing = PaceEase), targetScale = 0.992f)
        return (enter togetherWith exit).apply { targetContentZIndex = 0f }.using(null)
    }

    val enter = slideInHorizontally(tween(320, easing = PaceEase)) {
            (it * if (forward) 1f else 0.22f).toInt() * sign
        } +
        (if (forward) EnterTransition.None else fadeIn(tween(180, easing = PaceEase), initialAlpha = .72f)) +
        scaleIn(tween(320, easing = PaceEase), initialScale = .994f)
    val exit = slideOutHorizontally(tween(320, easing = PaceEase)) {
            (it * if (forward) 0.22f else 1f).toInt() * -sign
        } +
        fadeOut(tween(240, easing = PaceEase), targetAlpha = if (forward) .55f else .90f) +
        scaleOut(tween(320, easing = PaceEase), targetScale = .992f)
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

/** Nothing hardware actions: ink fill for primary, signal red for the single main action, hairline outline otherwise. */
internal fun Modifier.paceAction(primary: Boolean, enabled: Boolean, dark: Boolean, signal: Boolean = false): Modifier {
    val shape = RoundedCornerShape(PaceN.ControlRadius)
    val fill = when {
        !enabled -> PaceN.raised(dark)
        signal -> PaceN.Accent
        primary -> PaceN.display(dark)
        else -> Color.Transparent
    }
    val line = when {
        !enabled -> PaceN.border(dark)
        primary || signal -> Color.Transparent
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
