package com.pace.elite

import android.os.Build
import android.window.BackEvent
import android.window.OnBackAnimationCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * 直接向窗口的 OnBackInvokedDispatcher 注册系统预测性返回回调（Android 14+ 的 OnBackAnimationCallback）。
 *
 * 页面转场不再依赖 androidx.navigationevent / activity-compose 的 PredictiveBackHandler 中间层：
 * 手势的 start / progress / cancel / invoke 直接来自系统窗口，避免中间层在部分 Android 17 设备上
 * 不转发动画回调时整段跟手转场失效。Android 13 上用普通返回回调兜底。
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
                currentStart()
                currentProgress(backEvent.progress)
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
        // 只在界面可见时占用返回手势，退到后台（ON_STOP）立刻归还给系统。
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
