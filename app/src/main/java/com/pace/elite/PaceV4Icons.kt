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
    Sync, Profile, Ai, Theme, Zones, Backup, Info, Settings, Template, Calendar, History, Health, Route,
    Home, Coach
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
    V4IconKind.Run to listOf(
        "M18.3 5.1 a1.9 1.9 0 1 1 -3.8 0 a1.9 1.9 0 1 1 3.8 0",
        "M14.6 8.4 L12.1 12.9",
        "M14.6 8.4 L17.5 10.1 L19.4 7.9",
        "M12.1 12.9 L14.4 15.4 L13.8 20.1",
        "M12.1 12.9 L9.4 15.8 L5.4 17.5"
    ),
    V4IconKind.Treadmill to listOf(
        "M15.6 3.6 H20.0 A1.2 1.2 0 0 1 21.2 4.8 V6.0 A1.2 1.2 0 0 1 20.0 7.2 H15.6 A1.2 1.2 0 0 1 14.4 6.0 V4.8 A1.2 1.2 0 0 1 15.6 3.6 Z",
        "M18.4 7.2 V12.2",
        "M13.6 12.2 H18.4",
        "M5.2 19.0 L11.8 11.2",
        "M3.2 19.0 H20.8"
    ),
    V4IconKind.Elliptical to listOf(
        "M3.4 20.0 H20.6",
        "M10.1 15.0 a2.9 2.9 0 1 1 -5.8 0 a2.9 2.9 0 1 1 5.8 0",
        "M7.2 15.0 H17.2",
        "M12.4 15.0 V6.4",
        "M12.4 6.4 L15.2 4.2 L17.2 6.2"
    ),
    V4IconKind.Bike to listOf(
        "M9.1 16.4 a3.3 3.3 0 1 1 -6.6 0 a3.3 3.3 0 1 1 6.6 0",
        "M21.5 16.4 a3.3 3.3 0 1 1 -6.6 0 a3.3 3.3 0 1 1 6.6 0",
        "M5.8 16.4 L10.2 10.2 L15.8 10.2 L18.2 16.4",
        "M10.2 10.2 L14.2 16.4 L15.8 10.2",
        "M8.6 8.0 H12.4",
        "M15.8 10.2 L16.8 7.2 H19.4"
    ),
    V4IconKind.Strength to listOf(
        "M4.4 8.0 V16.0",
        "M7.6 9.4 V14.6",
        "M16.4 9.4 V14.6",
        "M19.6 8.0 V16.0",
        "M7.6 12 H16.4"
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
        "M7.9 12.6 a1.9 1.9 0 1 1 -3.8 0 a1.9 1.9 0 1 1 3.8 0",
        "M9.6 10.8 C11.4 9.2 14.4 9.3 16.4 11.0 L18.6 9.4",
        "M3.0 15.6 q2.2 -1.8 4.4 0 t4.4 0 t4.4 0 t4.4 0",
        "M3.0 19.6 q2.2 -1.8 4.4 0 t4.4 0 t4.4 0 t4.4 0"
    ),
    V4IconKind.Yoga to listOf(
        "M13.9 4.3 a1.9 1.9 0 1 1 -3.8 0 a1.9 1.9 0 1 1 3.8 0",
        "M12 8.2 V12.8",
        "M12 9.0 L8.0 11.2 L5.2 14.4",
        "M12 9.0 L16.0 11.2 L18.8 14.4",
        "M5.2 15.2 C7.8 13.8 10.2 14.4 12 15.6 C13.8 14.4 16.2 13.8 18.8 15.2 C16.6 18.4 7.4 18.4 5.2 15.2 Z"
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
        "M12 8.2 V15.8",
        "M8.2 12 H15.8"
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
