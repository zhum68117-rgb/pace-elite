package com.pace.elite.v2.navigation

import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import kotlinx.serialization.Serializable

/* ---------------------------------------------------------------- Top-level tabs */

@Serializable data object HomeRoute
@Serializable data object TrainRoute
@Serializable data object CoachRoute
@Serializable data object MeRoute

/* ---------------------------------------------------------------- Nested graph markers */

@Serializable data object PagesGraph
@Serializable data object HealthGraph
@Serializable data object HistoryGraph

/* ---------------------------------------------------------------- Secondary pages */

@Serializable data object SettingsRoute
@Serializable data object HealthRoute
@Serializable data class HealthMetricRoute(val key: String = "")
@Serializable data object HistoryRoute
@Serializable data class ActivityDetailRoute(val activityId: String = "")
@Serializable data object TrainingStatusRoute
@Serializable data object HrZonesRoute
@Serializable data object ProfileRoute
@Serializable data object TemplateRoute
@Serializable data object AiConfigRoute
@Serializable data object CoachMemoryRoute
@Serializable data object DataBackupRoute
@Serializable data class DailyLogRoute(val iso: String = "")
@Serializable data class EditDayRoute(val iso: String = "")
@Serializable data object OnboardingRoute

/** 一级 Tab 目的地（底部栏只在这 4 个目的地可见）。 */
internal fun NavDestination.isTabDestination(): Boolean =
    hasRoute<HomeRoute>() || hasRoute<TrainRoute>() || hasRoute<CoachRoute>() || hasRoute<MeRoute>()

/** 当前目的地对应的 tab index（非 tab 目的地返回 null）。 */
internal fun NavDestination.tabIndexOf(): Int? = when {
    hasRoute<HomeRoute>() -> 0
    hasRoute<TrainRoute>() -> 1
    hasRoute<CoachRoute>() -> 2
    hasRoute<MeRoute>() -> 3
    else -> null
}
