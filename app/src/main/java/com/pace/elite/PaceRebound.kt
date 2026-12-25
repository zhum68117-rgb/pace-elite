package com.pace.elite

import android.animation.ValueAnimator
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/** All distances are in pixels. The slope decreases smoothly as the pull approaches its limit. */
internal object PullCurve {
    private const val gain = .56f

    fun offset(drag: Float, limit: Float): Float {
        if (drag <= 0f || limit <= 0f) return 0f
        return limit * (drag * gain / (limit + drag * gain))
    }

    fun dragAt(offset: Float, limit: Float): Float {
        if (limit <= 0f || offset <= 0f) return 0f
        val fraction = (offset / limit).coerceAtMost(.98f)
        return limit * fraction / (gain * (1f - fraction))
    }

    fun retract(drag: Float, dy: Float): Float = dy.coerceIn(-drag.coerceAtLeast(0f), 0f)

    fun launchSpeed(offset: Float, velocity: Float, limit: Float): Float {
        if (limit <= 0f || !velocity.isFinite()) return 0f
        val remaining = (1f - offset / limit).coerceIn(0f, 1f)
        val speed = velocity * gain * remaining * remaining
        return speed.coerceIn(-offset.coerceAtLeast(0f) * 14f, limit * 6f * remaining)
    }
}

/** Consume only the unused downward component after the list and any inner scroller have moved. */
private class PullConnection(
    private val scope: CoroutineScope,
    private val maxPull: Float,
    private val onThreshold: () -> Unit
) : NestedScrollConnection {
    var offset by mutableFloatStateOf(0f)
        private set
    private var thresholdFired = false
    private var limit = maxPull
    private var drag = 0f
    private var motion: Job? = null
    private var fallback: Job? = null
    private var touching = false

    fun resize(height: Int) {
        limit = minOf(maxPull, height * .18f)
    }

    fun down() {
        fallback?.cancel()
        touching = true
        thresholdFired = false
    }

    fun up() {
        touching = false
        if (drag <= 0f) return
        // A cancelled drag (including a system gesture) may never dispatch a fling.
        fallback = scope.launch {
            withFrameNanos { }
            if (!touching && drag > 0f) settle(0f)
        }
    }

    private fun settle(velocity: Float) {
        motion?.cancel()
        drag = 0f
        val initial = offset
        val speed = PullCurve.launchSpeed(initial, velocity, limit)
        if (!ValueAnimator.areAnimatorsEnabled() || (initial == 0f && speed == 0f)) {
            offset = 0f
            return
        }
        motion = scope.launch {
            animate(initial, 0f, initialVelocity = speed,
                animationSpec = spring(dampingRatio = .67f, stiffness = 385f, visibilityThreshold = .3f)) { value, _ ->
                offset = value.coerceIn(-limit * .055f, limit)
            }
            offset = 0f
        }
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || !touching || available.y == 0f ||
            abs(available.x) > abs(available.y)) return Offset.Zero
        if (motion?.isActive == true) {
            motion?.cancel()
            drag = PullCurve.dragAt(offset, limit)
            offset = PullCurve.offset(drag, limit)
        }
        val consumed = PullCurve.retract(drag, available.y)
        if (consumed == 0f) return Offset.Zero
        drag += consumed
        offset = PullCurve.offset(drag, limit)
        if (!thresholdFired && offset >= limit * .62f) { thresholdFired = true; onThreshold() }
        return Offset(0f, consumed)
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || !touching || available.y <= 0f ||
            abs(consumed.x + available.x) > consumed.y + available.y || limit <= 0f) return Offset.Zero
        // Consume the top-edge remainder even with animations disabled. Otherwise the theme
        // applies its own overscroll to long lists and the page jumps when released.
        if (ValueAnimator.areAnimatorsEnabled()) {
            drag += available.y
            offset = PullCurve.offset(drag, limit)
            if (!thresholdFired && offset >= limit * .62f) { thresholdFired = true; onThreshold() }
        } else if (offset != 0f) {
            settle(0f)
        }
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (drag <= 0f) return Velocity.Zero
        settle(available.y)
        return Velocity(0f, available.y)
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        // A fast scroll that reaches the top after lift-off gets a smaller rebound.
        if (touching || available.y <= 0f || abs(consumed.x + available.x) > consumed.y + available.y)
            return Velocity.Zero
        if (available.y > maxPull && motion?.isActive != true) settle(available.y * .42f)
        return Velocity(0f, available.y)
    }
}

@Composable
internal fun Modifier.pullRebound(): Modifier {
    val scope = rememberCoroutineScope()
    val maxPull = with(LocalDensity.current) { 128.dp.toPx() }
    val haptics = LocalPaceHaptics.current
    val pull = remember(scope, maxPull, haptics) { PullConnection(scope, maxPull) { haptics.threshold() } }
    return onSizeChanged { pull.resize(it.height) }
        .pointerInput(pull) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                pull.down()
                try {
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                    } while (event.changes.any { it.pressed })
                } finally {
                    pull.up()
                }
            }
        }
        .nestedScroll(pull)
        .graphicsLayer { translationY = pull.offset }
}
