package com.pace.elite

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser

enum class V4IconKind {
    Run, Treadmill, Elliptical, Bike, Strength, Walk, Swim, Yoga, Other,
    Heart, Hrv, Moon, Stress, SleepScore,
    Sync, Update, Profile, Ai, Theme, Zones, Backup, Info, Settings, Template, Calendar, History, Health, Route,
    Home, Coach, TrainingLoad, Trend, Pace, Cadence, Alert
}

fun v4ActivityIcon(cat: String): V4IconKind = when (cat) {
    "run", "running" -> V4IconKind.Run
    "treadmill" -> V4IconKind.Treadmill
    "elliptical" -> V4IconKind.Elliptical
    "bike" -> V4IconKind.Bike
    "strength" -> V4IconKind.Strength
    "walk" -> V4IconKind.Walk
    "swim" -> V4IconKind.Swim
    "yoga" -> V4IconKind.Yoga
    else -> V4IconKind.Other
}

fun v4HealthIcon(key: String): V4IconKind = when (key) {
    "rhr" -> V4IconKind.Heart
    "hrv" -> V4IconKind.Hrv
    "sleepH" -> V4IconKind.Moon
    "stress" -> V4IconKind.Stress
    "sleepScore" -> V4IconKind.SleepScore
    else -> V4IconKind.Info
}

/**
 * Nothing iconography: monoline 24×24 grid, 1.5-unit stroke, round caps and joins, no fills.
 * generous corner radii and consistent optical weight. Every glyph is stroke-only so
 * icons stay crisp at 16–28dp in both light and dark theme.
 */
private val V4IconPaths: Map<V4IconKind, List<String>> = mapOf(
    // Sport pictograms follow the open Iconoir geometry (MIT): full figures with two arms and
    // two legs, so running/walking never collapse into a one-armed silhouette.
    V4IconKind.Run to listOf(
        "M15 7 C16.1046 7 17 6.1046 17 5 C17 3.8954 16.1046 3 15 3 C13.8954 3 13 3.8954 13 5 C13 6.1046 13.8954 7 15 7 Z",
        "M12.6133 8.2669 L9.3051 12.4021 L13.4403 16.5374 L11.3727 21.0861",
        "M6.4104 9.5075 L9.7973 6.1993 L12.6132 8.2669 L15.508 11.5752 H19.2297",
        "M8.8915 15.7103 L7.651 16.5374 H4.3428"
    ),
    V4IconKind.Treadmill to listOf(
        "M13 6 C14.1046 6 15 5.1046 15 4 C15 2.8954 14.1046 2 13 2 C11.8954 2 11 2.8954 11 4 C11 5.1046 11.8954 6 13 6 Z",
        "M10.6132 7.2669 L7.3049 11.4021 L11.4402 15.5374 L9.3726 20.0861",
        "M4.4104 8.5075 L7.7973 5.1993 L10.6132 7.2669 L13.508 10.5752 H15.2297",
        "M6.8915 14.7103 L5.651 15.5374 H2.3428",
        "M3.3428 21.5374 L18.651 19.5374 V8",
        "M20.8915 6 L18.651 8 L17 9.5",
        "M20.8914 21.7103 L18.6509 19.5374"
    ),
    V4IconKind.Elliptical to listOf(
        "M3.4 20.6 H20.6",
        "M6.6 14.2 a2.6 2.6 0 1 1 -5.2 0 a2.6 2.6 0 1 1 5.2 0",
        "M6.6 14.2 H14.7",
        "M16.3 20.6 V8.0",
        "M16.3 8.0 L19.4 5.2",
        "M17.9 5.2 H21.0",
        "M11.4 16.8 H16.3",
        "M11.4 16.8 L9.8 20.6",
        "M16.3 11.2 H13.4 L11.9 14.2"
    ),
    V4IconKind.Bike to listOf(
        "M5 19 C7.2091 19 9 17.2091 9 15 C9 12.7909 7.2091 11 5 11 C2.7909 11 1 12.7909 1 15 C1 17.2091 2.7909 19 5 19 Z",
        "M8.5 7.5 H14.5",
        "M19 15 L15 7.5 H14.5",
        "M14.5 7.5 L16.5 4.5 H14",
        "M16.5 4.5 H18.5",
        "M5 15 L8.5 7.5 L12 14 H15",
        "M8.5 7.5 C8.1667 6.5 7 4.5 5 4.5",
        "M19 19 C21.2091 19 23 17.2091 23 15 C23 12.7909 21.2091 11 19 11 C16.7909 11 15 12.7909 15 15 C15 17.2091 16.7909 19 19 19 Z"
    ),
    V4IconKind.Strength to listOf(
        "M2.5 9.5 V14.5",
        "M5.5 7.5 V16.5",
        "M9 9 V15",
        "M15 9 V15",
        "M18.5 7.5 V16.5",
        "M21.5 9.5 V14.5",
        "M9 12 H15"
    ),
    V4IconKind.Walk to listOf(
        "M14.8 4.2 a1.9 1.9 0 1 1 -3.8 0 a1.9 1.9 0 1 1 3.8 0",
        "M12.5 8.0 L12.0 13.4",
        "M12.4 9.2 L9.6 11.5 L9.0 14.0",
        "M12.4 9.2 L15.2 11.3 L15.8 13.8",
        "M12.0 13.4 L9.7 16.7 L9.3 20.3",
        "M12.0 13.4 L14.1 16.6 L14.8 20.2"
    ),
    V4IconKind.Swim to listOf(
        "M3 15 C5.4828 15 7.3448 12 7.3448 12 C7.3448 12 9.2069 15 11.6897 15 C14.1724 15 16.6552 12 16.6552 12 C16.6552 12 19.1379 15 21 15",
        "M3 20 C5.4828 20 7.3448 17 7.3448 17 C7.3448 17 9.2069 20 11.6897 20 C14.1724 20 16.6552 17 16.6552 17 C16.6552 17 19.1379 20 21 20",
        "M5 10.5 L9 8 L7.8131 6.5163 C7.3682 5.9602 7.4715 5.1464 8.0412 4.7191 C8.5785 4.3161 9.3373 4.4048 9.7672 4.9207 L14 10",
        "M16.5 8 C17.8807 8 19 6.8807 19 5.5 C19 4.1193 17.8807 3 16.5 3 C15.1193 3 14 4.1193 14 5.5 C14 6.8807 15.1193 8 16.5 8 Z"
    ),
    V4IconKind.Yoga to listOf(
        "M14.5714 15.0036 L15.4286 16.8486 C15.4286 16.8486 19.2857 17.6678 19.2857 19.6162 C19.2857 21 17.5714 21 17.5714 21 H13 L10.75 19.75",
        "M9.4286 15.0036 L8.5715 16.8486 C8.5715 16.8486 4.7144 17.6678 4.7144 19.6162 C4.7144 21 6.4286 21 6.4286 21 H8.5 L10.75 19.75 L13.5 18",
        "M3 15.9261 C3 15.9261 5.1429 15.4649 6.4286 15.0036 C7.7143 8.546 11.5714 9.0072 12 9.0072 C12.4286 9.0072 16.2857 8.546 17.5714 15.0036 C18.8571 15.4649 21 15.9261 21 15.9261",
        "M12 7 C13.1046 7 14 6.1046 14 5 C14 3.8954 13.1046 3 12 3 C10.8954 3 10 3.8954 10 5 C10 6.1046 10.8954 7 12 7 Z"
    ),
    V4IconKind.Other to listOf(
        "M20.2 12 a8.2 8.2 0 1 1 -16.4 0 a8.2 8.2 0 1 1 16.4 0",
        "M9.3 12 a1.1 1.1 0 1 1 -2.2 0 a1.1 1.1 0 1 1 2.2 0",
        "M13.1 12 a1.1 1.1 0 1 1 -2.2 0 a1.1 1.1 0 1 1 2.2 0",
        "M16.9 12 a1.1 1.1 0 1 1 -2.2 0 a1.1 1.1 0 1 1 2.2 0"
    ),
    V4IconKind.Heart to listOf("M12 19.6 C11.1 18.9 4.4 14.7 4.4 9.5 C4.4 6.6 6.6 4.5 9.1 4.5 C10.5 4.5 11.5 5.2 12 6.2 C12.5 5.2 13.5 4.5 14.9 4.5 C17.4 4.5 19.6 6.6 19.6 9.5 C19.6 14.7 12.9 18.9 12 19.6 Z"),
    V4IconKind.Hrv to listOf("M2.6 12.2 H6.2 L8.6 6.8 L11.4 17.4 L14.0 9.6 L15.8 12.2 H21.4"),
    V4IconKind.Moon to listOf("M19.8 14.6 C18.4 17.5 15.3 19.3 12.1 18.7 C7.9 17.9 4.9 14.2 5.4 9.9 C5.9 6.5 8.7 3.9 12.0 3.5 C9.2 5.9 8.0 9.8 9.6 13.1 C11.2 16.3 15.2 17.3 19.8 14.6 Z"),
    V4IconKind.Stress to listOf("M13.4 3.2 L6.6 13.4 H11.6 L10.6 20.8 L17.4 10.6 H12.4 Z"),
    V4IconKind.SleepScore to listOf(
        "M12 3.4 C12.7 8.6 15.4 11.3 20.6 12 C15.4 12.7 12.7 15.4 12 20.6 C11.3 15.4 8.6 12.7 3.4 12 C8.6 11.3 11.3 8.6 12 3.4 Z",
        "M20.0 4.4 a1.3 1.3 0 1 1 -2.6 0 a1.3 1.3 0 1 1 2.6 0"
    ),
    V4IconKind.Sync to listOf(
        "M4.6 12.6 A7.5 7.5 0 0 1 18.8 9.4",
        "M19.2 5.2 V9.6 H14.8",
        "M19.4 11.4 A7.5 7.5 0 0 1 5.2 14.6",
        "M4.8 18.8 V14.4 H9.2"
    ),
    V4IconKind.Update to listOf(
        "M20.5 12 a8.5 8.5 0 1 1 -17 0 a8.5 8.5 0 1 1 17 0",
        "M12 7.4 V16.4",
        "M8.2 12.7 L12 16.5 L15.8 12.7"
    ),
    V4IconKind.Profile to listOf(
        "M15.3 8.1 a3.3 3.3 0 1 1 -6.6 0 a3.3 3.3 0 1 1 6.6 0",
        "M4.8 20.2 C4.8 16.4 8.0 13.9 12 13.9 C16 13.9 19.2 16.4 19.2 20.2"
    ),
    V4IconKind.Ai to listOf(
        "M10.8 5.4 C11.5 10.1 13.9 12.5 18.6 13.2 C13.9 13.9 11.5 16.3 10.8 21 C10.1 16.3 7.7 13.9 3.0 13.2 C7.7 12.5 10.1 10.1 10.8 5.4 Z",
        "M18.8 3.4 C19.0 4.9 19.5 5.4 21.0 5.6 C19.5 5.8 19.0 6.3 18.8 7.8 C18.6 6.3 18.1 5.8 16.6 5.6 C18.1 5.4 18.6 4.9 18.8 3.4 Z"
    ),
    V4IconKind.Theme to listOf(
        "M20.2 12 a8.2 8.2 0 1 1 -16.4 0 a8.2 8.2 0 1 1 16.4 0",
        "M12 3.8 A8.2 8.2 0 0 1 12 20.2 Z"
    ),
    V4IconKind.Zones to listOf(
        "M20.2 12 a8.2 8.2 0 1 1 -16.4 0 a8.2 8.2 0 1 1 16.4 0",
        "M16.6 12 a4.6 4.6 0 1 1 -9.2 0 a4.6 4.6 0 1 1 9.2 0",
        "M13.2 12 a1.2 1.2 0 1 1 -2.4 0 a1.2 1.2 0 1 1 2.4 0"
    ),
    V4IconKind.Backup to listOf(
        "M12 4.2 V14.6",
        "M7.8 10.4 L12 14.7 L16.2 10.4",
        "M4.4 15.6 V18.4 A1.2 1.2 0 0 0 5.6 19.6 H18.4 A1.2 1.2 0 0 0 19.6 18.4 V15.6"
    ),
    V4IconKind.Info to listOf(
        "M20.2 12 a8.2 8.2 0 1 1 -16.4 0 a8.2 8.2 0 1 1 16.4 0",
        "M12 11.2 V16.4",
        "M13.15 7.9 a1.15 1.15 0 1 1 -2.3 0 a1.15 1.15 0 1 1 2.3 0"
    ),
    V4IconKind.Settings to listOf(
        "M3.8 7.2 H12.2",
        "M17.0 7.2 H20.2",
        "M16.9 7.2 a2.3 2.3 0 1 1 -4.6 0 a2.3 2.3 0 1 1 4.6 0",
        "M3.8 12 H6.0",
        "M10.7 12 H20.2",
        "M10.7 12 a2.3 2.3 0 1 1 -4.6 0 a2.3 2.3 0 1 1 4.6 0",
        "M3.8 16.8 H10.0",
        "M14.7 16.8 H20.2",
        "M14.7 16.8 a2.3 2.3 0 1 1 -4.6 0 a2.3 2.3 0 1 1 4.6 0"
    ),
    V4IconKind.Template to listOf(
        "M8.2 3.4 H15.8 A3.2 3.2 0 0 1 19 6.6 V17.4 A3.2 3.2 0 0 1 15.8 20.6 H8.2 A3.2 3.2 0 0 1 5 17.4 V6.6 A3.2 3.2 0 0 1 8.2 3.4 Z",
        "M8.6 8.6 H15.4",
        "M8.6 12.2 H15.4",
        "M8.6 15.8 H12.6"
    ),
    V4IconKind.Calendar to listOf(
        "M7.6 5.0 H16.4 A3.6 3.6 0 0 1 20 8.6 V16.8 A3.6 3.6 0 0 1 16.4 20.4 H7.6 A3.6 3.6 0 0 1 4 16.8 V8.6 A3.6 3.6 0 0 1 7.6 5.0 Z",
        "M4 10.0 H20",
        "M8.4 3.0 V6.4",
        "M15.6 3.0 V6.4"
    ),
    V4IconKind.History to listOf(
        "M3.8 7.4 V12.0 H8.4",
        "M3.8 12 a8.4 8.4 0 1 0 8.4 -8.4",
        "M12.2 7.8 V12.4 L15.6 14.4"
    ),
    V4IconKind.Health to listOf(
        "M7.4 3.8 H16.6 A3.6 3.6 0 0 1 20.2 7.4 V16.6 A3.6 3.6 0 0 1 16.6 20.2 H7.4 A3.6 3.6 0 0 1 3.8 16.6 V7.4 A3.6 3.6 0 0 1 7.4 3.8 Z",
        "M7.0 12.0 H9.4 L11.0 8.8 L13.0 15.2 L14.6 12.0 H17.0"
    ),
    V4IconKind.Route to listOf(
        "M8.0 17.6 a2.2 2.2 0 1 1 -4.4 0 a2.2 2.2 0 1 1 4.4 0",
        "M20.4 6.4 a2.2 2.2 0 1 1 -4.4 0 a2.2 2.2 0 1 1 4.4 0",
        "M7.9 16.2 C11.0 13.4 8.4 10.6 12.2 10.2 C15.2 9.9 14.4 8.4 16.2 7.6"
    ),
    V4IconKind.Home to listOf("M4.4 10.6 L12 4.4 L19.6 10.6 V18.0 A2.0 2.0 0 0 1 17.6 20.0 H15.0 V14.6 H9.0 V20.0 H6.4 A2.0 2.0 0 0 1 4.4 18.0 Z"),
    V4IconKind.Coach to listOf(
        "M20.2 11.5 C20.2 15.4 16.5 18.6 12 18.6 C11.0 18.6 10.0 18.4 9.1 18.1 L4.6 19.8 L6.0 15.9 C5.0 14.7 4.4 13.2 4.4 11.5 C4.4 7.6 7.8 4.4 12.3 4.4 C16.8 4.4 20.2 7.6 20.2 11.5 Z",
        "M10.9 11.5 a1.05 1.05 0 1 1 -2.1 0 a1.05 1.05 0 1 1 2.1 0",
        "M13.3 11.5 a1.05 1.05 0 1 1 -2.1 0 a1.05 1.05 0 1 1 2.1 0",
        "M15.7 11.5 a1.05 1.05 0 1 1 -2.1 0 a1.05 1.05 0 1 1 2.1 0"
    ),
)

private val V4IconParsed = mutableMapOf<V4IconKind, List<Path>>()

private fun iconPaths(kind: V4IconKind): List<Path> = V4IconParsed.getOrPut(kind) {
    V4IconPaths[kind].orEmpty().map { d ->
        PathParser().parsePathString(d).toPath(Path())
    }
}

private const val V4IconGrid = 24f
private const val V4IconStroke = 1.5f

@Composable
fun V4Icon(kind: V4IconKind, tint: Color, modifier: Modifier = Modifier, strokeWidth: Float = V4IconStroke) {
    val paths = remember(kind) { iconPaths(kind) }
    Canvas(modifier) {
        val unit = size.minDimension / V4IconGrid
        val ox = (size.width - V4IconGrid * unit) / 2f
        val oy = (size.height - V4IconGrid * unit) / 2f
        withTransform({
            translate(ox, oy)
            scale(unit, unit, pivot = Offset.Zero)
        }) {
            val style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            paths.forEach { path -> drawPath(path, tint, style = style) }
        }
    }
}
