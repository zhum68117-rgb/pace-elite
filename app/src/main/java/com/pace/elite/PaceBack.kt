package com.pace.elite

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

/**
 * Standard, non-predictive back handling.
 *
 * Predictive back is deliberately disabled in the manifest; the system delivers back after the
 * gesture completes and the app plays its own enter/exit transition for every page and overlay.
 */
@Composable
internal fun PaceBackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}
