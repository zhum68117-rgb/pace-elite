package com.pace.elite

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
            if (s != null && g != null) {
                PaceTypography { PaceApp(s, g) }
            } else {
                Box(
                    Modifier.fillMaxSize()
                        .background(if (isSystemInDarkTheme()) Color.Black else Color(0xFFF2F2F2))
                )
            }
        }
    }
}
