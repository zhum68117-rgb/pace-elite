package com.pace.elite

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val store = PaceStore(applicationContext)
        val garmin = GarminService(applicationContext)
        setContent { PaceTypography { PaceApp(store, garmin) } }
    }
}
