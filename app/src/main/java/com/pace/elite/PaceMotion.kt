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

/** Nothing motion: one crisp ease-out curve — fast off the mark, soft landing, no spring, no bounce. */
internal val PaceEase = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** One timing set for every navigation transition in the app (milliseconds). */
internal object PaceMotion {
    /** push / pop: the moving page and the page beneath are locked to the same clock. */
    const val PAGE = 260
    /** header follows the page on that same clock, with a fraction of the travel. */
    const val HEADER = 260
    /** tab switch is a fade-through — the old page is gone before the new one arrives. */
    const val TAB_OUT = 90
    const val TAB_GAP = 70
    const val TAB_IN = 180
    /** bottom tab bar / overlay chrome. */
    const val BAR = 180
    /** transient page payloads and saved state are released after the transition has finished. */
    const val CLEANUP = 320
}

/**
 * The app's navigation vocabulary (no spring, no bounce):
 *
 * · push / pop — the child page slides a full width, the page underneath parallaxes 26 % the other
 *   way. The moving child is always the top layer: on push it is the new page, on pop it is the page
 *   leaving, so the parent is uncovered from beneath. Both layers share one clock (260 ms).
 * · tabs — fade-through: the old tab fades out in 90 ms, the new one fades in after a 70 ms beat.
 *   No travel, no scale — only the content changes.
 * · header — the same page direction at 12 % travel, same clock, so it reads as part of the page.
 */
internal fun AnimatedContentTransitionScope<PaceRoute>.paceTransform(header: Boolean): ContentTransform {
    val forward = initialState.forwardTo(targetState)
    val tabs = initialState.root && targetState.root
    val sign = if (forward) 1 else -1

    if (tabs) {
        val enter = fadeIn(tween(PaceMotion.TAB_IN, delayMillis = PaceMotion.TAB_GAP, easing = PaceEase))
        val exit = fadeOut(tween(PaceMotion.TAB_OUT, easing = PaceEase))
        return (enter togetherWith exit).apply { targetContentZIndex = 1f }.using(null)
    }

    if (header) {
        val travel = 0.12f
        val enter = slideInHorizontally(tween(PaceMotion.HEADER, easing = PaceEase)) {
                (it * travel * sign).toInt()
            } + fadeIn(tween(PaceMotion.HEADER - 60, delayMillis = 30, easing = PaceEase), initialAlpha = .35f)
        val exit = slideOutHorizontally(tween(PaceMotion.HEADER, easing = PaceEase)) {
                (-it * travel * sign).toInt()
            } + fadeOut(tween(PaceMotion.HEADER - 80, easing = PaceEase), targetAlpha = .40f)
        return (enter togetherWith exit).apply { targetContentZIndex = if (forward) 1f else -1f }.using(null)
    }

    val back = 0.26f
    val enter = slideInHorizontally(tween(PaceMotion.PAGE, easing = PaceEase)) {
            (it * if (forward) 1f else back).toInt() * sign
        } + fadeIn(tween(PaceMotion.PAGE - 40, delayMillis = 40, easing = PaceEase), initialAlpha = .90f)
    val exit = slideOutHorizontally(tween(PaceMotion.PAGE, easing = PaceEase)) {
            (it * if (forward) back else 1f).toInt() * -sign
        } + fadeOut(tween(PaceMotion.PAGE - 40, easing = PaceEase), targetAlpha = .92f)
    // push → the new page sits on top; pop → the page leaving stays on top and uncovers its parent.
    return (enter togetherWith exit).apply { targetContentZIndex = if (forward) 1f else -1f }.using(null)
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
