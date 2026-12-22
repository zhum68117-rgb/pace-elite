package com.pace.elite

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke

enum class V4IconKind {
    Run, Treadmill, Elliptical, Bike, Strength, Walk, Swim, Yoga, Other,
    Heart, Hrv, Moon, Stress, SleepScore,
    Sync, Profile, Ai, Theme, Zones, Backup, Info, Settings, Template, Calendar, History, Health, Route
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

/** Clean flat symbols on a 24×24 grid: solid shapes first, minimal strokes only where needed. */
@Composable
fun V4Icon(kind: V4IconKind, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val u = size.minDimension / 24f
        fun o(x: Float, y: Float) = Offset(x * u, y * u)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float, w: Float = 2.3f) =
            drawLine(tint, o(x1, y1), o(x2, y2), strokeWidth = w * u, cap = StrokeCap.Round)
        fun stroke(w: Float = 2.0f) = Stroke(w * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun path(block: Path.() -> Unit, fill: Boolean = true, w: Float = 2.0f) {
            val p = Path().apply(block)
            if (fill) drawPath(p, tint) else drawPath(p, tint, style = stroke(w))
        }
        fun poly(vararg pts: Pair<Float, Float>, close: Boolean = true, fill: Boolean = true) {
            path({ pts.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x * u, y * u) else lineTo(x * u, y * u) }; if (close) close() }, fill)
        }
        fun dot(cx: Float, cy: Float, r: Float) = drawCircle(tint, r * u, o(cx, cy))
        fun ring(cx: Float, cy: Float, r: Float, w: Float = 2.0f) = drawCircle(tint, r * u, o(cx, cy), style = Stroke(w * u))

        when (kind) {
            // ---- sports ----
            V4IconKind.Run -> {
                dot(16.2f, 4.4f, 2.1f)
                line(14.2f, 8.4f, 11.2f, 13.2f, 3.6f)
                line(14.4f, 9.0f, 17.8f, 10.8f, 2.3f)
                line(17.8f, 10.8f, 19.4f, 8.0f, 2.3f)
                line(13.8f, 8.6f, 10.2f, 9.8f, 2.3f)
                line(10.2f, 9.8f, 7.6f, 7.6f, 2.3f)
                line(11.2f, 13.2f, 13.8f, 16.0f, 2.8f)
                line(13.8f, 16.0f, 12.8f, 20.2f, 2.5f)
                line(11.2f, 13.2f, 8.2f, 15.8f, 2.8f)
                line(8.2f, 15.8f, 5.0f, 17.6f, 2.5f)
            }
            V4IconKind.Walk -> {
                dot(12.6f, 4.4f, 2.2f)
                line(12.2f, 8.2f, 11.6f, 13.6f, 3.4f)
                line(12.0f, 9.6f, 8.8f, 12.0f, 2.3f)
                line(8.8f, 12.0f, 8.2f, 14.4f, 2.3f)
                line(12.0f, 9.6f, 15.0f, 11.6f, 2.3f)
                line(15.0f, 11.6f, 15.6f, 14.0f, 2.3f)
                line(11.6f, 13.6f, 9.2f, 17.2f, 2.7f)
                line(9.2f, 17.2f, 9.0f, 20.4f, 2.4f)
                line(11.6f, 13.6f, 14.0f, 17.2f, 2.7f)
                line(14.0f, 17.2f, 14.6f, 20.4f, 2.4f)
            }
            V4IconKind.Treadmill -> {
                drawRoundRect(tint, o(2.6f, 17.2f), Size(18.8f * u, 3.2f * u), CornerRadius(1.6f * u))
                line(18.4f, 16.8f, 18.8f, 6.4f, 2.4f)
                drawRoundRect(tint, o(16.2f, 3.2f), Size(5.2f * u, 3.4f * u), CornerRadius(1.2f * u))
                line(18.2f, 10.8f, 12.8f, 10.8f, 2.0f)
                line(6.0f, 17.2f, 12.0f, 9.4f, 2.0f)
            }
            V4IconKind.Elliptical -> {
                drawRoundRect(tint, o(2.6f, 18.4f), Size(18.8f * u, 2.6f * u), CornerRadius(1.3f * u))
                ring(6.0f, 14.8f, 3.0f, 2.2f)
                line(8.6f, 14.8f, 17.8f, 14.8f, 2.2f)
                line(10.8f, 14.8f, 10.8f, 7.0f, 2.4f)
                line(10.8f, 7.0f, 14.0f, 5.2f, 2.2f)
                line(14.0f, 5.2f, 15.2f, 7.2f, 2.0f)
                line(15.0f, 14.8f, 17.8f, 10.4f, 2.2f)
            }
            V4IconKind.Bike -> {
                ring(5.6f, 16.8f, 3.1f, 2.0f)
                ring(18.4f, 16.8f, 3.1f, 2.0f)
                line(5.6f, 16.8f, 9.2f, 9.8f, 2.2f)
                line(9.2f, 9.8f, 14.6f, 16.8f, 2.2f)
                line(9.2f, 9.8f, 15.4f, 9.8f, 2.2f)
                line(15.4f, 9.8f, 18.4f, 16.8f, 2.2f)
                line(14.6f, 16.8f, 15.4f, 9.8f, 2.2f)
                line(8.0f, 8.2f, 11.6f, 8.2f, 2.2f)
                line(15.4f, 9.8f, 16.8f, 6.6f, 2.2f)
                line(16.8f, 6.6f, 19.4f, 6.6f, 2.2f)
            }
            V4IconKind.Strength -> {
                drawRoundRect(tint, o(3.0f, 7.2f), Size(3.4f * u, 9.6f * u), CornerRadius(1.5f * u))
                drawRoundRect(tint, o(17.6f, 7.2f), Size(3.4f * u, 9.6f * u), CornerRadius(1.5f * u))
                drawRoundRect(tint, o(7.2f, 9.2f), Size(2.6f * u, 5.6f * u), CornerRadius(1.2f * u))
                drawRoundRect(tint, o(14.2f, 9.2f), Size(2.6f * u, 5.6f * u), CornerRadius(1.2f * u))
                drawRoundRect(tint, o(9.6f, 10.8f), Size(4.8f * u, 2.4f * u), CornerRadius(1.0f * u))
            }
            V4IconKind.Swim -> {
                dot(16.4f, 5.8f, 1.9f)
                line(13.8f, 8.8f, 10.2f, 10.8f, 2.6f)
                line(13.8f, 8.8f, 17.2f, 10.6f, 2.6f)
                path({ moveTo(2.8f * u, 16.4f * u); cubicTo(5.0f * u, 14.0f * u, 7.4f * u, 18.6f * u, 10.0f * u, 16.4f * u); cubicTo(12.4f * u, 14.0f * u, 14.8f * u, 18.6f * u, 17.4f * u, 16.4f * u); cubicTo(19.0f * u, 15.0f * u, 20.4f * u, 15.8f * u, 21.4f * u, 16.4f * u) }, false, 2.3f)
                path({ moveTo(2.8f * u, 20.4f * u); cubicTo(5.0f * u, 18.0f * u, 7.4f * u, 22.6f * u, 10.0f * u, 20.4f * u); cubicTo(12.4f * u, 18.0f * u, 14.8f * u, 22.6f * u, 17.4f * u, 20.4f * u); cubicTo(19.0f * u, 19.0f * u, 20.4f * u, 19.8f * u, 21.4f * u, 20.4f * u) }, false, 2.3f)
            }
            V4IconKind.Yoga -> {
                dot(12f, 4.4f, 2.2f)
                line(12f, 8.2f, 12f, 14f, 3.0f)
                line(12f, 9.4f, 7.6f, 11.6f, 2.4f)
                line(7.6f, 11.6f, 5.0f, 14.4f, 2.4f)
                line(12f, 9.4f, 16.4f, 11.6f, 2.4f)
                line(16.4f, 11.6f, 19.0f, 14.4f, 2.4f)
                path({ moveTo(5.2f * u, 16.4f * u); cubicTo(8.0f * u, 14.2f * u, 10.4f * u, 15.0f * u, 12f * u, 15.8f * u); cubicTo(13.6f * u, 15.0f * u, 16.0f * u, 14.2f * u, 18.8f * u, 16.4f * u); cubicTo(16.2f * u, 19.4f * u, 7.8f * u, 19.4f * u, 5.2f * u, 16.4f * u); close() }, true)
            }
            V4IconKind.Other -> {
                ring(12f, 12f, 8.2f, 1.9f)
                dot(8.2f, 12f, 1.1f); dot(12f, 12f, 1.1f); dot(15.8f, 12f, 1.1f)
            }

            // ---- health ----
            V4IconKind.Heart -> {
                // clean solid heart, Apple Health style
                path({
                    moveTo(12f * u, 20.4f * u)
                    cubicTo(10.4f * u, 19.4f * u, 3.2f * u, 14.6f * u, 3.2f * u, 8.9f * u)
                    cubicTo(3.2f * u, 5.8f * u, 5.6f * u, 3.8f * u, 8.4f * u, 3.8f * u)
                    cubicTo(10.0f * u, 3.8f * u, 11.3f * u, 4.6f * u, 12f * u, 6.0f * u)
                    cubicTo(12.7f * u, 4.6f * u, 14.0f * u, 3.8f * u, 15.6f * u, 3.8f * u)
                    cubicTo(18.4f * u, 3.8f * u, 20.8f * u, 5.8f * u, 20.8f * u, 8.9f * u)
                    cubicTo(20.8f * u, 14.6f * u, 13.6f * u, 19.4f * u, 12f * u, 20.4f * u)
                    close()
                })
            }
            V4IconKind.Hrv -> {
                // simple rounded pulse line
                path({
                    moveTo(2.4f * u, 12.4f * u); lineTo(6.2f * u, 12.4f * u)
                    lineTo(8.4f * u, 7.6f * u); lineTo(11.2f * u, 16.6f * u)
                    lineTo(13.6f * u, 5.8f * u); lineTo(16.2f * u, 14.8f * u)
                    lineTo(18.0f * u, 11.2f * u); lineTo(21.6f * u, 11.2f * u)
                }, false, 2.4f)
            }
            V4IconKind.Moon -> {
                // solid crescent, no clutter
                path({
                    moveTo(19.6f * u, 15.4f * u)
                    cubicTo(18.4f * u, 18.6f * u, 14.8f * u, 20.6f * u, 11.2f * u, 19.6f * u)
                    cubicTo(6.8f * u, 18.4f * u, 4.0f * u, 13.8f * u, 5.4f * u, 9.2f * u)
                    cubicTo(6.2f * u, 6.4f * u, 8.2f * u, 4.4f * u, 10.6f * u, 3.8f * u)
                    cubicTo(8.8f * u, 7.4f * u, 9.2f * u, 12.0f * u, 12.4f * u, 14.8f * u)
                    cubicTo(14.6f * u, 16.6f * u, 17.2f * u, 16.8f * u, 19.6f * u, 15.4f * u)
                    close()
                })
            }
            V4IconKind.Stress -> {
                // solid minimal bolt
                path({
                    moveTo(13.4f * u, 2.8f * u); lineTo(7.0f * u, 13.4f * u); lineTo(11.6f * u, 13.4f * u)
                    lineTo(10.4f * u, 21.2f * u); lineTo(17.2f * u, 10.2f * u); lineTo(12.6f * u, 10.2f * u)
                    close()
                })
            }
            V4IconKind.SleepScore -> {
                // simple solid four-point sparkle
                path({
                    moveTo(12f * u, 2.8f * u)
                    cubicTo(12.6f * u, 8.4f * u, 15.6f * u, 11.4f * u, 21.2f * u, 12f * u)
                    cubicTo(15.6f * u, 12.6f * u, 12.6f * u, 15.6f * u, 12f * u, 21.2f * u)
                    cubicTo(11.4f * u, 15.6f * u, 8.4f * u, 12.6f * u, 2.8f * u, 12f * u)
                    cubicTo(8.4f * u, 11.4f * u, 11.4f * u, 8.4f * u, 12f * u, 2.8f * u)
                    close()
                })
            }
            V4IconKind.Health -> {
                ring(12f, 12f, 8.0f, 2.0f)
                line(12f, 7.0f, 12f, 17.0f, 2.2f)
                line(7.0f, 12f, 17f, 12f, 2.2f)
            }
            V4IconKind.Route -> {
                dot(6f, 17f, 2.2f)
                dot(18f, 7f, 2.2f)
                line(7.2f, 15.2f, 11.2f, 10.8f, 2.4f)
                line(12.8f, 10.8f, 16.8f, 8.2f, 2.4f)
            }

            // ---- app / utility ----
            V4IconKind.Sync -> {
                drawArc(tint, -55f, 245f, false, style = stroke(2.2f))
                poly(18.4f to 3.2f, 19.4f to 8.0f, 14.8f to 7.0f)
                drawArc(tint, 125f, 245f, false, style = stroke(2.2f))
                poly(5.6f to 20.8f, 4.6f to 16.0f, 9.2f to 17.0f)
            }
            V4IconKind.Profile -> {
                dot(12f, 7.8f, 3.6f)
                path({ moveTo(4.4f * u, 20.6f * u); cubicTo(4.4f * u, 16.6f * u, 8.0f * u, 14.4f * u, 12f * u, 14.4f * u); cubicTo(16.0f * u, 14.4f * u, 19.6f * u, 16.6f * u, 19.6f * u, 20.6f * u); close() })
            }
            V4IconKind.Ai -> {
                path({
                    moveTo(12f * u, 2.8f * u)
                    cubicTo(12.5f * u, 8.2f * u, 15.8f * u, 11.5f * u, 21.2f * u, 12f * u)
                    cubicTo(15.8f * u, 12.5f * u, 12.5f * u, 15.8f * u, 12f * u, 21.2f * u)
                    cubicTo(11.5f * u, 15.8f * u, 8.2f * u, 12.5f * u, 2.8f * u, 12f * u)
                    cubicTo(8.2f * u, 11.5f * u, 11.5f * u, 8.2f * u, 12f * u, 2.8f * u)
                    close()
                })
                dot(19.2f, 4.8f, 1.4f)
            }
            V4IconKind.Theme -> {
                // half-filled circle
                ring(12f, 12f, 8.2f, 2.0f)
                path({ moveTo(12f * u, 3.8f * u); lineTo(12f * u, 20.2f * u); cubicTo(16.6f * u, 20.2f * u, 20.2f * u, 16.6f * u, 20.2f * u, 12f * u); cubicTo(20.2f * u, 7.4f * u, 16.6f * u, 3.8f * u, 12f * u, 3.8f * u); close() })
            }
            V4IconKind.Zones -> {
                ring(12f, 12f, 8.4f, 2.0f)
                line(8.2f, 12.2f, 10.8f, 14.8f, 2.2f)
                line(10.8f, 14.8f, 16.0f, 9.2f, 2.2f)
            }
            V4IconKind.Backup -> {
                line(12f, 4.0f, 12f, 14.0f, 2.4f)
                poly(8.0f to 10.2f, 12f to 14.6f, 16.0f to 10.2f)
                path({ moveTo(4.6f * u, 15.4f * u); lineTo(4.6f * u, 19.6f * u); lineTo(19.4f * u, 19.6f * u); lineTo(19.4f * u, 15.4f * u) }, false, 2.3f)
            }
            V4IconKind.Info -> {
                ring(12f, 12f, 8.2f, 2.0f)
                line(12f, 10.8f, 12f, 16.2f, 2.2f)
                dot(12f, 7.6f, 1.1f)
            }
            V4IconKind.Settings -> {
                ring(12f, 12f, 3.0f, 2.0f)
                ring(12f, 12f, 7.6f, 2.0f)
                for (i in 0..7) {
                    val a = (Math.PI / 4.0 * i).toFloat()
                    line(12f + kotlin.math.cos(a) * 7.4f, 12f + kotlin.math.sin(a) * 7.4f, 12f + kotlin.math.cos(a) * 10.2f, 12f + kotlin.math.sin(a) * 10.2f, 2.2f)
                }
            }
            V4IconKind.Template -> {
                drawRoundRect(tint, o(5f, 3.4f), Size(14f * u, 17.2f * u), CornerRadius(3f * u), style = stroke(2.0f))
                line(8.6f, 8.6f, 15.4f, 8.6f, 2.0f)
                line(8.6f, 12.4f, 15.4f, 12.4f, 2.0f)
                line(8.6f, 16.2f, 12.8f, 16.2f, 2.0f)
            }
            V4IconKind.Calendar -> {
                drawRoundRect(tint, o(3.6f, 5f), Size(16.8f * u, 15.6f * u), CornerRadius(3f * u), style = stroke(2.0f))
                line(3.6f, 10f, 20.4f, 10f, 2.0f)
                line(8.2f, 3.2f, 8.2f, 6.6f, 2.2f)
                line(15.8f, 3.2f, 15.8f, 6.6f, 2.2f)
            }
            V4IconKind.History -> {
                circleOutlineArc(tint, u)
                poly(12f to 8f, 12f to 12.6f, 15.4f to 14.8f, close = false, fill = false)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.circleOutlineArc(tint: Color, u: Float) {
    drawCircle(tint, 8.2f * u, Offset(12f * u, 12f * u), style = Stroke(2.0f * u))
    drawLine(tint, Offset(12f * u, 7.4f * u), Offset(12f * u, 12.1f * u), strokeWidth = 2.0f * u, cap = StrokeCap.Round)
    drawLine(tint, Offset(12f * u, 12.1f * u), Offset(15.2f * u, 14.0f * u), strokeWidth = 2.0f * u, cap = StrokeCap.Round)
}
