package com.pace.elite

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            var store by remember { mutableStateOf<PaceStore?>(null) }
            var garmin by remember { mutableStateOf<GarminService?>(null) }
            // 状态文件（可能上百 KB 的 JSON）在 IO 线程解析，不阻塞冷启动主线程。
            LaunchedEffect(Unit) {
                val pair = withContext(Dispatchers.IO) {
                    PaceStore(applicationContext) to GarminService(applicationContext)
                }
                store = pair.first
                garmin = pair.second
            }
            val s = store
            val g = garmin
            val density = LocalDensity.current
            // 动态字号：正常跟随系统，上限 1.3 倍，避免 58dp 顶栏 / 62dp 底栏等固定高度结构被撑破。
            val fontSafe = remember(density) { Density(density.density, density.fontScale.coerceAtMost(1.3f)) }
            if (s != null && g != null) {
                CompositionLocalProvider(LocalDensity provides fontSafe) {
                    PaceTypography { com.pace.elite.v2.PaceV2App(s, g) }
                }
            } else {
                Box(
                    Modifier.fillMaxSize()
                        .background(if (isSystemInDarkTheme()) Color.Black else Color(0xFFF2F2F2))
                )
            }
        }
    }
}
