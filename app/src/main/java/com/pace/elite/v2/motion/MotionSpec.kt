package com.pace.elite.v2.motion

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * v2 动效规范（唯一来源）——中等炫酷、克制、无可见回弹。
 *
 * - 缓动：CubicBezier(0.2, 0, 0, 1)（快出慢停）。
 * - 弹簧：damping 0.86–0.88，stiffness 400–480（几乎看不到回弹）。
 * - Tab：共享轴 Z（旧页 fadeOut+scale 1→0.985，90 ms；新页 fadeIn+scale 0.985→1，delay 70，180 ms）。
 * - 二级页 push/pop：子页整屏滑入（spring 420），母页 26% 反向视差 + scale 0.985 + alpha .92。
 * - Tab 首屏 Section：8dp 上移归位 + 淡入，每段错峰 60 ms，总时长 220 ms。
 */
internal object MotionSpec {
    val Ease = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** 页面 push / pop 与视差层：damping 0.88，stiffness 420（标准 spring 仅取 Float 版本；IntOffset 用同参数）。 */
    val PageSpring = spring<Float>(dampingRatio = 0.88f, stiffness = 420f)
    val PageOffsetSpring = spring<IntOffset>(dampingRatio = 0.88f, stiffness = 420f)
    val HeroSpring = spring<Float>(dampingRatio = 0.88f, stiffness = 400f)
    val IndicatorSpring = spring<Float>(dampingRatio = 0.86f, stiffness = 480f)

    const val TAB_OUT = 90
    const val TAB_GAP = 70
    const val TAB_IN = 180
    const val PAGE = 260
    const val BAR = 180
    const val STAGGER_STEP = 60
    const val STAGGER_DURATION = 220
    const val STAGGER_DISTANCE_DP = 8
}

/* ---------------------------------------------------------------- Tabs (shared axis Z) */

internal fun tabEnter(): EnterTransition =
    fadeIn(tween(MotionSpec.TAB_IN, delayMillis = MotionSpec.TAB_GAP, easing = MotionSpec.Ease)) +
        scaleIn(tween(MotionSpec.TAB_IN, delayMillis = MotionSpec.TAB_GAP, easing = MotionSpec.Ease), initialScale = 0.985f)

internal fun tabExit(): ExitTransition =
    fadeOut(tween(MotionSpec.TAB_OUT, easing = MotionSpec.Ease)) +
        scaleOut(tween(MotionSpec.TAB_OUT, easing = MotionSpec.Ease), targetScale = 0.985f)

/* ------------------------------------------------------- Secondary pages (push / pop) */

/** Push: the new page slides a full width from the end; it fades the last 10 % in and settles from 0.992. */
internal fun <S> AnimatedContentTransitionScope<S>.pagePushEnter(): EnterTransition =
    slideIntoContainer(SlideDirection.Start, MotionSpec.PageOffsetSpring) +
        fadeIn(tween(MotionSpec.PAGE - 60, delayMillis = 40, easing = MotionSpec.Ease), initialAlpha = .90f) +
        scaleIn(MotionSpec.PageSpring, initialScale = 0.992f)

/** Push: the page underneath parallaxes 26 % toward the start and settles slightly back. */
internal fun <S> AnimatedContentTransitionScope<S>.pagePushExit(): ExitTransition =
    slideOutOfContainer(SlideDirection.Start, MotionSpec.PageOffsetSpring) { (it * 0.26f).toInt() } + fadeOut(tween(MotionSpec.PAGE - 60, easing = MotionSpec.Ease), targetAlpha = .92f) +
        scaleOut(MotionSpec.PageSpring, targetScale = 0.985f)

/** Pop: the parent returns from a 26 % parallax offset and settles forward. */
internal fun <S> AnimatedContentTransitionScope<S>.pagePopEnter(): EnterTransition =
    slideIntoContainer(SlideDirection.End, MotionSpec.PageOffsetSpring) { (it * 0.26f).toInt() } + fadeIn(tween(MotionSpec.PAGE - 60, easing = MotionSpec.Ease), initialAlpha = .92f) +
        scaleIn(MotionSpec.PageSpring, initialScale = 0.985f)

/** Pop: the page being left slides a full width toward the end and fades slightly. */
internal fun <S> AnimatedContentTransitionScope<S>.pagePopExit(): ExitTransition =
    slideOutOfContainer(SlideDirection.End, MotionSpec.PageOffsetSpring) +
        fadeOut(tween(MotionSpec.PAGE - 60, easing = MotionSpec.Ease), targetAlpha = .90f) +
        scaleOut(MotionSpec.PageSpring, targetScale = 0.992f)

/* ------------------------------------------------------------- Internal shared-axis X */

/** Shared-axis X: content shifts 1/3 width in the navigation direction and fades at the edges. */
internal fun sharedAxisEnter(direction: Int): EnterTransition =
    slideInHorizontally(MotionSpec.PageOffsetSpring) { (it * direction) / 3 } +
        fadeIn(tween(180, easing = MotionSpec.Ease), initialAlpha = .78f)

internal fun sharedAxisExit(direction: Int): ExitTransition =
    slideOutHorizontally(MotionSpec.PageOffsetSpring) { (-it * direction) / 3 } +
        fadeOut(tween(140, easing = MotionSpec.Ease), targetAlpha = .78f)

/** Week switch uses the shared-axis direction (1 = next week, -1 = previous week). */
internal fun weekEnter(direction: Int): EnterTransition = sharedAxisEnter(direction)
internal fun weekExit(direction: Int): ExitTransition = sharedAxisExit(direction)

/** Coach briefing ↔ conversation: forward enters from the end, back enters from the start. */
internal fun coachModeEnter(forward: Boolean): EnterTransition = sharedAxisEnter(if (forward) 1 else -1)
internal fun coachModeExit(forward: Boolean): ExitTransition = sharedAxisExit(if (forward) 1 else -1)

/** List content switch (history filter/group): short fade plus a restrained vertical settle. */
internal fun listContentEnter(): EnterTransition =
    fadeIn(tween(180, easing = MotionSpec.Ease)) +
        slideInVertically(tween(180, easing = MotionSpec.Ease)) { it / 30 }

internal fun listContentExit(): ExitTransition =
    fadeOut(tween(110, easing = MotionSpec.Ease))

/** Loading → content crossfade for activity detail. */
internal fun contentCrossfadeEnter(): EnterTransition =
    fadeIn(tween(220, easing = MotionSpec.Ease))

internal fun contentCrossfadeExit(): ExitTransition =
    fadeOut(tween(140, easing = MotionSpec.Ease))

/** Health range switch: crossfade with a restrained vertical settle. */
internal fun rangeContentEnter(): EnterTransition =
    fadeIn(tween(220, easing = MotionSpec.Ease)) +
        slideInVertically(MotionSpec.PageOffsetSpring) { it / 28 }

internal fun rangeContentExit(): ExitTransition =
    fadeOut(tween(120, easing = MotionSpec.Ease))

/** Day switch inside the same week: a restrained fade only. */
internal fun dayContentEnter(): EnterTransition =
    fadeIn(tween(180, easing = MotionSpec.Ease))

internal fun dayContentExit(): ExitTransition =
    fadeOut(tween(120, easing = MotionSpec.Ease))

/* ------------------------------------------------------------ Tab first-screen stagger */

/** 单个 Section 的交错动画状态；由 Screen 统一持有，LazyColumn 回收 item 时不会重播。 */
internal class StaggeredSectionController internal constructor(initial: Float) {
    internal val progress = Animatable(initial)
}

/**
 * Tab 首屏 Section 交错入场：只动 alpha 与 8dp Y 位移，最终画面与静态 UI 完全一致。
 * 系统关闭动画时直接落到终态，不播放、不闪透明。
 */
@Composable
internal fun rememberStaggeredSections(count: Int): List<StaggeredSectionController> {
    val animated = remember { ValueAnimator.areAnimatorsEnabled() }
    val controllers = remember(count, animated) {
        List(count) { StaggeredSectionController(if (animated) 0f else 1f) }
    }
    LaunchedEffect(controllers, animated) {
        if (!animated) {
            controllers.forEach { it.progress.snapTo(1f) }
            return@LaunchedEffect
        }
        controllers.forEachIndexed { index, controller ->
            launch {
                if (index > 0) delay(index * MotionSpec.STAGGER_STEP.toLong())
                controller.progress.animateTo(1f, tween(MotionSpec.STAGGER_DURATION, easing = MotionSpec.Ease))
            }
        }
    }
    return controllers
}

@Composable
internal fun StaggeredSection(
    controller: StaggeredSectionController,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier.fillMaxWidth().graphicsLayer {
            val progress = controller.progress.value
            alpha = progress
            translationY = (1f - progress) * MotionSpec.STAGGER_DISTANCE_DP.dp.toPx()
        }
    ) {
        content()
    }
}
