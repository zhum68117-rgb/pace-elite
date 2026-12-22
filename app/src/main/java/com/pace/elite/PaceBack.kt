package com.pace.elite

import android.os.Build
import android.os.SystemClock
import android.window.BackEvent
import android.window.OnBackAnimationCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.abs

/**
 * One return gesture, two possible input paths:
 *  - Android 14+ native [OnBackAnimationCallback] (stock Android / Pixel);
 *  - an in-app edge-swipe fallback for OEM builds (notably ColorOS 17 on OnePlus) that register
 *    the callback but never forward onBackProgressed and never take over the touch pointer.
 *
 * Both paths share one bridge so a gesture can never pop twice if a delayed system callback
 * arrives after the local edge swipe has already completed.
 */
internal class PaceBackBridge(private val now: () -> Long = { SystemClock.uptimeMillis() }) {
    internal var onBegin: () -> Unit = {}
    internal var onProgress: (Float) -> Unit = {}
    internal var onCancel: () -> Unit = {}
    internal var onFinish: () -> Unit = {}

    private var nativeActive = false
    private var nativeGotProgress = false
    private var fallbackActive = false
    private var nativeCommitted = false
    private var lastEndAt = 0L
    private var lastEndFromFallback = false
    private var lastFallbackCommitted = false

    fun nativeStart() {
        if (fallbackActive) {
            // Keep listening: if stock Android starts delivering progress, take over seamlessly.
            nativeActive = true
            nativeGotProgress = false
            return
        }
        if (nativeActive) return
        nativeActive = true
        nativeGotProgress = false
        nativeCommitted = false
        onBegin()
    }

    fun nativeProgress(progress: Float) {
        if (fallbackActive) {
            // Native progress is real: the window owns the gesture now and the local fallback yields.
            fallbackActive = false
            nativeActive = true
            nativeGotProgress = true
            onProgress(progress)
            return
        }
        if (!nativeActive) return
        nativeGotProgress = true
        onProgress(progress)
    }

    fun nativeCancel() {
        if (fallbackActive) {
            nativeActive = false
            nativeGotProgress = false
            return
        }
        if (!nativeActive) return
        nativeActive = false
        nativeGotProgress = false
        markEnd(fromFallback = false, committed = false)
        onCancel()
    }

    fun nativeInvoked() {
        if (fallbackActive) {
            // ColorOS 17 may still invoke at release. Let the local pointer-up decide, but remember
            // the system's decision so a conservative local threshold can never swallow a real back.
            nativeCommitted = true
            return
        }
        if (!nativeActive) {
            val now = now()
            // Duplicate callback right after a completed local swipe: never pop twice.
            if (lastEndFromFallback && lastFallbackCommitted && now - lastEndAt < 400L) return
            // A cancelled local swipe followed by a system invoke means the system committed:
            // honour it. A stale timestamp falls through to the normal hardware/3-button path.
            lastEndFromFallback = false
            lastEndAt = 0L
            onBegin()
            onFinish()
            return
        }
        nativeActive = false
        nativeGotProgress = false
        nativeCommitted = false
        markEnd(fromFallback = false, committed = false)
        onFinish()
    }

    fun fallbackStart(): Boolean {
        val now = now()
        if (now - lastEndAt < 320L) return false
        if (nativeActive && nativeGotProgress) return false
        if (nativeActive && !nativeGotProgress) {
            // The system called onBackStarted but is not forwarding progress (ColorOS 17).
            // Reuse the session opened by nativeStart and drive it from raw pointer coordinates.
            nativeActive = false
            fallbackActive = true
            nativeCommitted = false
            return true
        }
        nativeActive = false
        fallbackActive = true
        nativeCommitted = false
        onBegin()
        return true
    }

    fun fallbackProgress(progress: Float) {
        if (fallbackActive) onProgress(progress)
    }

    fun fallbackCancel() {
        if (!fallbackActive) return
        fallbackActive = false
        if (nativeCommitted) {
            nativeCommitted = false
            markEnd(fromFallback = true, committed = true)
            onFinish()
        } else {
            markEnd(fromFallback = true, committed = false)
            onCancel()
        }
    }

    fun fallbackFinish() {
        if (!fallbackActive) return
        fallbackActive = false
        nativeCommitted = false
        markEnd(fromFallback = true, committed = true)
        onFinish()
    }

    private fun markEnd(fromFallback: Boolean, committed: Boolean) {
        nativeActive = false
        nativeGotProgress = false
        nativeCommitted = false
        lastEndAt = now()
        lastEndFromFallback = fromFallback
        lastFallbackCommitted = committed
    }

    fun dispose() {
        if (fallbackActive) {
            fallbackActive = false
            onCancel()
        }
        nativeActive = false
        nativeGotProgress = false
        nativeCommitted = false
    }
}

@Composable
internal fun rememberPaceBackBridge(
    enabled: Boolean,
    onStart: () -> Unit = {},
    onProgress: (Float) -> Unit = {},
    onCancel: () -> Unit = {},
    onInvoked: () -> Unit
): PaceBackBridge {
    val bridge = remember { PaceBackBridge() }
    val currentStart by rememberUpdatedState(onStart)
    val currentProgress by rememberUpdatedState(onProgress)
    val currentCancel by rememberUpdatedState(onCancel)
    val currentInvoked by rememberUpdatedState(onInvoked)
    SideEffect {
        bridge.onBegin = { currentStart() }
        bridge.onProgress = { p -> currentProgress(p) }
        bridge.onCancel = { currentCancel() }
        bridge.onFinish = { currentInvoked() }
    }
    DisposableEffect(bridge) {
        onDispose { bridge.dispose() }
    }
    rememberSystemPredictiveBack(
        enabled = enabled,
        onStart = { bridge.nativeStart() },
        onProgress = { p -> bridge.nativeProgress(p) },
        onCancel = { bridge.nativeCancel() },
        onInvoked = { bridge.nativeInvoked() }
    )
    return bridge
}

/**
 * Edge-swipe fallback that never consumes pointer events, so taps, vertical scrolling and
 * horizontally scrollable content keep working. It only engages after a clearly horizontal
 * drag that began inside the left or right 26dp edge strip.
 */
internal fun Modifier.paceBackSwipe(enabled: Boolean, bridge: PaceBackBridge): Modifier =
    if (!enabled) this else pointerInput(enabled, bridge) {
        if (!enabled) return@pointerInput
        val edge = 26.dp.toPx()
        val slop = viewConfiguration.touchSlop
        val commitAt = 0.28f
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val width = size.width.toFloat()
            if (width <= 0f) return@awaitEachGesture
            val dir = when {
                down.position.x <= edge -> 1f
                down.position.x >= width - edge -> -1f
                else -> 0f
            }
            if (dir == 0f) return@awaitEachGesture
            var active = false
            var settled = false
            var progress = 0f
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (event.changes.size > 1) {
                        if (active) {
                            bridge.fallbackCancel()
                            active = false
                            settled = true
                        }
                        break
                    }
                    if (!change.pressed) {
                        if (active) {
                            settled = true
                            active = false
                            if (progress >= commitAt) bridge.fallbackFinish() else bridge.fallbackCancel()
                        }
                        break
                    }
                    val dx = change.position.x - down.position.x
                    val dy = change.position.y - down.position.y
                    val along = dx * dir
                    if (!active) {
                        // A vertical scroll that happens to begin near an edge belongs to the list.
                        if (abs(dy) > slop && abs(dy) > abs(dx) * 1.15f) break
                        if (along > slop && abs(dx) > abs(dy) * 1.15f) {
                            if (bridge.fallbackStart()) {
                                active = true
                                progress = ((along - slop) / (width * 0.48f)).coerceIn(0f, 1f)
                                bridge.fallbackProgress(progress)
                            } else {
                                break
                            }
                        }
                    } else {
                        progress = ((along - slop) / (width * 0.48f)).coerceIn(0f, 1f)
                        bridge.fallbackProgress(progress)
                    }
                }
            } finally {
                if (active && !settled) {
                    // Pointer stream was cancelled (window took it over, view detached, etc.).
                    // A deep drag is still a committed back; a shallow one snaps back.
                    if (progress >= 0.55f) bridge.fallbackFinish() else bridge.fallbackCancel()
                }
            }
        }
    }

/**
 * 直接向窗口的 OnBackInvokedDispatcher 注册系统预测性返回回调（Android 14+ 的 OnBackAnimationCallback）。
 *
 * 页面转场不依赖 androidx.navigationevent / activity-compose 的 PredictiveBackHandler 中间层：
 * 手势的 start / progress / cancel / invoke 直接来自系统窗口；部分 OEM 不转发 progress 时，
 * 上层 [rememberPaceBackBridge] 会用 [paceBackSwipe] 兜底。Android 13 使用普通返回回调。
 */
@Composable
internal fun rememberSystemPredictiveBack(
    enabled: Boolean,
    onStart: () -> Unit = {},
    onProgress: (Float) -> Unit = {},
    onCancel: () -> Unit = {},
    onInvoked: () -> Unit
) {
    if (Build.VERSION.SDK_INT < 34) {
        BackHandler(enabled = enabled, onBack = onInvoked)
        return
    }
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentStart by rememberUpdatedState(onStart)
    val currentProgress by rememberUpdatedState(onProgress)
    val currentCancel by rememberUpdatedState(onCancel)
    val currentInvoked by rememberUpdatedState(onInvoked)

    DisposableEffect(enabled, view, lifecycleOwner) {
        if (!enabled) return@DisposableEffect onDispose {}
        val dispatcher = view.findOnBackInvokedDispatcher()
            ?: return@DisposableEffect onDispose {}
        val callback = object : OnBackAnimationCallback {
            override fun onBackStarted(backEvent: BackEvent) {
                // Do not report progress here: ColorOS 17 delivers onBackStarted but never
                // onBackProgressed. Treating the start event as real progress would disable
                // the edge-swipe fallback on that device.
                currentStart()
            }

            override fun onBackProgressed(backEvent: BackEvent) {
                currentProgress(backEvent.progress)
            }

            override fun onBackCancelled() {
                currentCancel()
            }

            override fun onBackInvoked() {
                currentInvoked()
            }
        }
        var registered = false
        fun register() {
            if (registered) return
            dispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
            registered = true
        }
        fun unregister() {
            if (!registered) return
            dispatcher.unregisterOnBackInvokedCallback(callback)
            registered = false
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> register()
                Lifecycle.Event.ON_STOP -> unregister()
                else -> Unit
            }
        }
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) register()
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregister()
        }
    }
}
