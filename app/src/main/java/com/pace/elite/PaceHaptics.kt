package com.pace.elite

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlin.math.abs

/** 全局触感控制器；默认禁用，旧 PaceApp 不受影响。 */
class PaceHaptics internal constructor(
    private val feedback: HapticFeedback?,
    val enabled: Boolean
) {
    fun tap() = perform(HapticFeedbackType.ContextClick)
    fun confirm() = perform(HapticFeedbackType.Confirm)
    fun reject() = perform(HapticFeedbackType.Reject)
    fun tick() = perform(HapticFeedbackType.SegmentTick)
    fun toggle(on: Boolean) = perform(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
    fun longPress() = perform(HapticFeedbackType.LongPress)
    fun gestureEnd() = perform(HapticFeedbackType.GestureEnd)
    fun threshold() = perform(HapticFeedbackType.GestureThresholdActivate)

    private fun perform(type: HapticFeedbackType) {
        if (enabled && feedback != null) feedback.performHapticFeedback(type)
    }
}

val LocalPaceHaptics = staticCompositionLocalOf { PaceHaptics(null, false) }

@Composable
fun rememberPaceHaptics(enabled: Boolean): PaceHaptics {
    val feedback = LocalHapticFeedback.current
    return remember(feedback, enabled) { PaceHaptics(feedback, enabled) }
}

/** 全应用共享的“双击顶栏回顶”请求。 */
internal object PaceScrollToTop {
    val requests = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    fun request() { requests.tryEmit(Unit) }
}

@Composable
internal fun rememberTopScrollListState(): LazyListState {
    val state = rememberLazyListState()
    LaunchedEffect(state) {
        PaceScrollToTop.requests.collect {
            if (state.firstVisibleItemIndex != 0 || state.firstVisibleItemScrollOffset != 0) {
                state.animateScrollToItem(0)
            }
        }
    }
    return state
}

/** 观察型横向滑动：不消费事件，仅在 Tab 根页识别左右滑切 Tab。 */
@Composable
internal fun Modifier.tabSwipe(enabled: Boolean, onSwipe: (Int) -> Unit): Modifier {
    val threshold = with(LocalDensity.current) { 72.dp.toPx() }
    if (!enabled) return this
    val swipe by rememberUpdatedState(onSwipe)
    return pointerInput(enabled, threshold) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var dx = 0f
            var dy = 0f
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                dx = change.position.x - down.position.x
                dy = change.position.y - down.position.y
                if (!change.pressed) break
            } while (true)
            if (abs(dx) >= threshold && abs(dx) > abs(dy) * 1.6f) {
                swipe(if (dx < 0f) 1 else -1)
            }
        }
    }
}
