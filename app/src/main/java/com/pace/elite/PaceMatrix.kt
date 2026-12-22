package com.pace.elite

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow

/**
 * Dot-matrix language borrowed from the MIT-licensed vibe-nothing-ui-design project:
 * every cell is a complete round dot, with no masks or clipped pixels.
 */
enum class PaceDotGlyph {
    Home, Run, Chat, User, Heart, Moon, Bolt, Calendar, Clock, Download, Info, Gear,
    Plus, Check, Close, Star, Signal, Grid, Folder, Search, Play,
    Pace, Cadence, Alert, Trend, TrainingLoad, Sync, Zones, HrvWave, HealthPulse, Route,
    Treadmill, Elliptical, Bike, Strength, Walk, Swim, Yoga, Other, Theme
}

/**
 * 16×16 functional dot icons for navigation and section labels. Every lit cell is a complete
 * round dot; shapes are rasterized from the app's 24×24 monoline geometry so the dot language
 * and the line language share the same silhouettes.
 */
private val PaceDotGlyphs: Map<PaceDotGlyph, List<String>> = mapOf(
    PaceDotGlyph.Home to listOf(
        "................", "................", "................", "......####......",
        ".....##..##.....", "....##....##....", "...#........#...", "..#..........#..",
        "..#..........#..", "..#...####...#..", "..#..##..##..#..", "..#..##..##..#..",
        "..##.##..##.##..", "...####..####...", "................", "................"
    ),
    PaceDotGlyph.Run to listOf(
        "................", "................", "........####....", "........#..#....",
        ".....###.##.....", "....##.##.......", "....#..#.#......", "......##.####...",
        "......#.........", ".......#........", "...###..#.......", "...##...#.......",
        "........#.......", ".......#........", ".......#........", "................"
    ),
    PaceDotGlyph.Chat to listOf(
        "................", "................", ".......##.......", ".....###.###....",
        "....#......##...", "...#........##..", "...#..#.##...#..", "..#..######..#..",
        "..##..#####..#..", "...#........##..", "...##.......#...", "...#......##....",
        "...#######......", "...#............", "................", "................"
    ),
    PaceDotGlyph.User to listOf(
        "................", "................", "................", "......####......",
        ".....##..##.....", ".....#....#.....", ".....##..##.....", "......####......",
        "................", ".....######.....", "....#......#....", "...#........#...",
        "...#........#...", "...#........#...", "................", "................"
    ),
    PaceDotGlyph.Heart to listOf(
        "................", "................", "...####..####...", "..#####..#####..",
        ".######..######.", ".##############.", ".##############.", "..############..",
        "..############..", "...##########...", "....########....", ".....######.....",
        "......####......", ".......##.......", "................", "................"
    ),
    PaceDotGlyph.Moon to listOf(
        "................", "................", ".......#........", ".....##.........",
        "....##..........", "....##..........", "....##..........", "....##..........",
        "....##..........", "....###.........", ".....###...##...", "......######....",
        "........##......", "................", "................", "................"
    ),
    PaceDotGlyph.Bolt to listOf(
        "................", "................", "................", "........#.......",
        ".......##.......", ".......#........", "......##........", ".....######.....",
        ".....######.....", "........##......", "........#.......", ".......##.......",
        ".......#........", "................", "................", "................"
    ),
    PaceDotGlyph.Calendar to listOf(
        "................", ".....#....#.....", ".....#....#.....", "...##########...",
        "..##.#....#.##..", "..#..........#..", "..############..", "..#..........#..",
        "..#..........#..", "..#..........#..", "..#..........#..", "..#..........#..",
        "..##........##..", "...##########...", "................", "................"
    ),
    PaceDotGlyph.Clock to listOf(
        "................", "................", ".....######.....", "....##....##....",
        "...#........#...", "..##...##...##..", "..#....##....#..", "..#....##....#..",
        "..#.....##...#..", "..#......##..#..", "..##........##..", "...#........#...",
        "....##....##....", ".....######.....", "................", "................"
    ),
    PaceDotGlyph.Download to listOf(
        "................", "................", "................", ".......##.......",
        ".......##.......", ".......##.......", ".....#.##.#.....", ".....######.....",
        "......####......", ".......##.......", "..#..........#..", "..#..........#..",
        "..##........##..", "...##########...", "................", "................"
    ),
    PaceDotGlyph.Info to listOf(
        "................", "................", "......####......", "....##....##....",
        "...##..##..##...", "...#...##...#...", "..#..........#..", "..#....##....#..",
        "..#....##....#..", "..#....##....#..", "...#...##...#...", "...##......##...",
        "....##....##....", "......####......", "................", "................"
    ),
    PaceDotGlyph.Gear to listOf(
        "................", "................", "................", "........###.....",
        "..#######..###..", "........#.##....", "....###..##.....", "..###.########..",
        "..###.########..", "....#####.......", "......##.#......", "..#####..#####..",
        ".......###......", "................", "................", "................"
    ),
    PaceDotGlyph.Plus to listOf(
        "................", "................", "................", ".......##.......",
        ".......##.......", ".......##.......", ".......##.......", "...##########...",
        "...##########...", ".......##.......", ".......##.......", ".......##.......",
        ".......##.......", "................", "................", "................"
    ),
    PaceDotGlyph.Check to listOf(
        "................", "................", "................", "................",
        "............#...", "...........##...", "..........##....", ".........##.....",
        "...#....##......", "....#...#.......", ".....#.#........", "......#.........",
        "................", "................", "................", "................"
    ),
    PaceDotGlyph.Close to listOf(
        "................", "................", "................", "...#........#...",
        "....#......#....", ".....#....#.....", "......#..#......", ".......##.......",
        ".......##.......", "......#..#......", ".....#....#.....", "....#......#....",
        "...#........#...", "................", "................", "................"
    ),
    PaceDotGlyph.Star to listOf(
        "................", "................", "............#...", "............#...",
        ".......##.......", ".......##.......", "......####......", "....########....",
        "....########....", "......####......", ".......##.......", ".......##.......",
        "................", "................", "................", "................"
    ),
    PaceDotGlyph.Signal to listOf(
        "................", "................", "...........##...", "..........##.#..",
        "..........#..#..", ".........#####..", ".......###......", "......##........",
        "......#.........", "......#.........", "..####..........", "..#..#..........",
        "..#.##..........", "...##...........", "................", "................"
    ),
    PaceDotGlyph.Grid to listOf(
        "................", "................", "...###....###...", "..#...#..#...#..",
        "..#...#..#...#..", "..#...#..#...#..", "...###....###...", "................",
        "................", "...###....###...", "..#...#..#...#..", "..#...#..#...#..",
        "..#...#..#...#..", "...###....###...", "................", "................"
    ),
    PaceDotGlyph.Folder to listOf(
        "................", "................", "................", "...####.........",
        "..#....#........", "..#....########.", "..#...........#.", "..#...........#.",
        "..#...........#.", "..#...........#.", "..#...........#.", "..#############.",
        "................", "................", "................", "................"
    ),
    PaceDotGlyph.Search to listOf(
        "................", "................", "......##........", "....###.##......",
        "...##.....#.....", "...#......#.....", "..##.......#....", "..##.......#....",
        "...#......##....", "...#......#.....", "....##..###.....", "......###..#....",
        "............#...", ".............#..", "................", "................"
    ),
    PaceDotGlyph.Play to listOf(
        "................", "................", "................", ".....#..........",
        ".....##.........", ".....####.......", ".....######.....", ".....#######....",
        ".....#######....", ".....######.....", ".....####.......", ".....##.........",
        ".....#..........", "................", "................", "................"
    ),
    PaceDotGlyph.Pace to listOf(
        "................", "................", "................", "................",
        "......####......", "....###..###....", "...##.....###...", "...#.....##.#...",
        "..##....##..##..", "..#....##....#..", "..#....##....#..", "................",
        "................", "................", "................", "................"
    ),
    PaceDotGlyph.Cadence to listOf(
        "................", "................", "....##..........", "....##..........",
        "....##..........", "....###.........", "...####....#....", "...####...###...",
        "...####....#....", "....###...###...", "....##...####...", ".........####...",
        ".........####...", "..........###...", "..........###...", "................"
    ),
    PaceDotGlyph.Alert to listOf(
        "................", "................", "................", ".......##.......",
        "......####......", "......#..#......", ".....######.....", ".....#.##.#.....",
        "....#..##..#....", "....#..##..#....", "...#...##...#...", "..##...##...##..",
        "..############..", "................", "................", "................"
    ),
    PaceDotGlyph.Trend to listOf(
        "................", "................", "................", "................",
        ".........###....", "..........##....", ".........#.#....", "....##..#.......",
        "...#####........", "..##..#.........", "..#.............", "................",
        "................", "................", "................", "................"
    ),
    PaceDotGlyph.TrainingLoad to listOf(
        "................", "................", "................", "........##......",
        "........##......", "........##......", ".....##.##......", ".....##.##.##...",
        ".....##.##.##...", "..##.##.##.##...", "..##.##.##.##...", "..##.##.##.##...",
        "..##.##.##.##...", "................", "................", "................"
    ),
    PaceDotGlyph.Sync to listOf(
        "................", "................", "................", "......####..#...",
        "....##....###...", "...##......##...", "...#.....####...", "...#........#...",
        "...#........#...", "...####.....#...", "...##......##...", "...###....##....",
        "...#..####......", "................", "................", "................"
    ),
    PaceDotGlyph.Zones to listOf(
        "................", "................", ".....######.....", "...##......##...",
        "..##..####..##..", "..#..##..##..#..", ".##.#......#.##.", ".#..#......#..#.",
        ".#..#......#..#.", ".#..#......#..#.", ".##.#......#.##.", "................",
        "................", "................", "................", "................"
    ),
    PaceDotGlyph.HrvWave to listOf(
        "................", "................", "................", "................",
        ".....#..........", ".....##.........", "....#.#..#......", "....#.#.###.....",
        ".####.#.#.#####.", "......###.......", ".......##.......", ".......#........",
        "................", "................", "................", "................"
    ),
    PaceDotGlyph.HealthPulse to listOf(
        "................", "................", "...##########...", "..##........##..",
        "..#..........#..", "..#....#.....#..", "..#...##.....#..", "..#.####.###.#..",
        "..#.###.####.#..", "..#.....##...#..", "..#.....#....#..", "..#..........#..",
        "..##........##..", "...##########...", "................", "................"
    ),
    PaceDotGlyph.Route to listOf(
        "................", "................", "...........##...", "..........##.#..",
        "..........#..#..", ".........#####..", ".......###......", "......##........",
        "......#.........", "......#.........", "..####..........", "..#..#..........",
        "..#.##..........", "...##...........", "................", "................"
    ),
    PaceDotGlyph.Treadmill to listOf(
        "................", ".......###......", ".......#.##.....", "....##.###......",
        "...##.###....#..", "..##..##...##...", ".....#..##.##...", "....##...##.#...",
        ".....##.....#...", "....#.##....#...", ".####..#....#...", "......##....#...",
        "......#.....#...", "....##########..", "..####.......##.", "................"
    ),
    PaceDotGlyph.Elliptical to listOf(
        "................", "................", "................", "...........####.",
        "...........##...", "..........##....", "..........#.....", ".###....###.....",
        ".#.##...#.#.....", "##..#######.....", ".#.##.....#.....", "..##...####.....",
        "......##..#.....", "..############..", "................", "................"
    ),
    PaceDotGlyph.Bike to listOf(
        "................", "................", "...#.....####...", "...##....####...",
        ".....######.....", ".....######.....", "....###...#.....", ".####.##...####.",
        "##.###.#..###.##", "#..#.######.#..#", "#..#.##..##.#..#", "##...#....#...##",
        ".####......####.", "................", "................", "................"
    ),
    PaceDotGlyph.Strength to listOf(
        "................", "................", "................", "................",
        "...#........#...", "...#........#...", ".#.#.##..##.#.#.", ".#.#.######.#.#.",
        ".#.#.######.#.#.", ".#.#.##..##.#.#.", "...#........#...", "...#........#...",
        "................", "................", "................", "................"
    ),
    PaceDotGlyph.Walk to listOf(
        "................", ".......###......", ".......#.#......", ".......###......",
        "........#.......", "........#.......", ".......###......", "......#####.....",
        "......###.#.....", ".....####.#.....", "......####......", "......#..#......",
        "......#..#......", "......#..#......", "................", "................"
    ),
    PaceDotGlyph.Swim to listOf(
        "................", "..........##....", ".....#...####...", "....###..#..#...",
        ".....#.#.#..#...", ".....##.#.##....", "...##...##......", "...#............",
        "....##....##....", "..##.#####..##..", "..#....#.....#..", "....##....##....",
        "...####..####...", ".##...###....##.", "................", "................"
    ),
    PaceDotGlyph.Yoga to listOf(
        "................", ".......##.......", "......####......", "......#..#......",
        "......####......", ".......##.......", ".....######.....", ".....#....#.....",
        "....#......#....", "....#.#..#.#....", ".######..######.", "....##....##....",
        "...#...##...#...", "...##########...", "....##..####....", "................"
    ),
    PaceDotGlyph.Other to listOf(
        "................", "................", "......####......", "....##....##....",
        "...##......##...", "...#........#...", "..#..........#..", "..#.########.#..",
        "..#.########.#..", "..#..........#..", "...#........#...", "...##......##...",
        "....##....##....", "......####......", "................", "................"
    ),
    PaceDotGlyph.Theme to listOf(
        "................", "................", ".....######.....", "....#..##..#....",
        "...#...##...#...", "..#....##....#..", "..#....##....#..", "..#....##....#..",
        "..#....##....#..", "..#....##....#..", "..#....##....#..", "...#...##...#...",
        "....#..##..#....", ".....######.....", "................", "................"
    )
)

@Composable
fun PaceDotIcon(glyph: PaceDotGlyph, tint: Color, modifier: Modifier = Modifier) {
    val rows = remember(glyph) { PaceDotGlyphs[glyph].orEmpty() }
    Canvas(modifier) {
        val n = 16
        val cell = size.minDimension / n
        val r = cell * .295f
        val ox = (size.width - cell * n) / 2f
        val oy = (size.height - cell * n) / 2f
        for (y in rows.indices) {
            val row = rows[y]
            for (x in row.indices) {
                if (row[x] == '#') {
                    drawCircle(tint, r, Offset(ox + (x + .5f) * cell, oy + (y + .5f) * cell))
                }
            }
        }
    }
}

fun paceDotFor(kind: V4IconKind?): PaceDotGlyph? = when (kind) {
    V4IconKind.Home -> PaceDotGlyph.Home
    V4IconKind.Coach -> PaceDotGlyph.Chat
    V4IconKind.Profile -> PaceDotGlyph.User
    V4IconKind.Heart -> PaceDotGlyph.Heart
    V4IconKind.Health -> PaceDotGlyph.HealthPulse
    V4IconKind.Hrv -> PaceDotGlyph.HrvWave
    V4IconKind.Moon -> PaceDotGlyph.Moon
    V4IconKind.Stress -> PaceDotGlyph.Bolt
    V4IconKind.History -> PaceDotGlyph.Clock
    V4IconKind.Calendar -> PaceDotGlyph.Calendar
    V4IconKind.Backup -> PaceDotGlyph.Download
    V4IconKind.Sync -> PaceDotGlyph.Sync
    V4IconKind.Info -> PaceDotGlyph.Info
    V4IconKind.Settings -> PaceDotGlyph.Gear
    V4IconKind.Ai, V4IconKind.SleepScore -> PaceDotGlyph.Star
    V4IconKind.Template -> PaceDotGlyph.Grid
    V4IconKind.Zones -> PaceDotGlyph.Zones
    V4IconKind.Route -> PaceDotGlyph.Route
    V4IconKind.Run -> PaceDotGlyph.Run
    V4IconKind.Treadmill -> PaceDotGlyph.Treadmill
    V4IconKind.Elliptical -> PaceDotGlyph.Elliptical
    V4IconKind.Bike -> PaceDotGlyph.Bike
    V4IconKind.Strength -> PaceDotGlyph.Strength
    V4IconKind.Walk -> PaceDotGlyph.Walk
    V4IconKind.Swim -> PaceDotGlyph.Swim
    V4IconKind.Yoga -> PaceDotGlyph.Yoga
    V4IconKind.Other -> PaceDotGlyph.Other
    V4IconKind.TrainingLoad -> PaceDotGlyph.TrainingLoad
    V4IconKind.Trend -> PaceDotGlyph.Trend
    V4IconKind.Pace -> PaceDotGlyph.Pace
    V4IconKind.Cadence -> PaceDotGlyph.Cadence
    V4IconKind.Alert -> PaceDotGlyph.Alert
    V4IconKind.Theme -> PaceDotGlyph.Theme
    else -> null
}

fun v4ActivityDot(cat: String): PaceDotGlyph = when (cat) {
    "run", "running" -> PaceDotGlyph.Run
    "treadmill" -> PaceDotGlyph.Treadmill
    "elliptical" -> PaceDotGlyph.Elliptical
    "bike" -> PaceDotGlyph.Bike
    "strength" -> PaceDotGlyph.Strength
    "walk" -> PaceDotGlyph.Walk
    "swim" -> PaceDotGlyph.Swim
    "yoga" -> PaceDotGlyph.Yoga
    else -> PaceDotGlyph.Other
}

enum class PaceMatrixGlyph { Power, Play, Heart, Live, Arrow, Sound, Smiley, Plus, Pulse, Moon, Check, Clock }

/**
 * 25×25 circular Glyph Matrix: dim off-LED texture, lit round dots, and a diagonal dot-by-dot
 * wake animation. Signal glyphs (LIVE / alert) use signal red and pulse gently.
 */
@Composable
fun PaceGlyphMatrix(
    glyph: PaceMatrixGlyph,
    modifier: Modifier = Modifier,
    signal: Boolean = false,
    tint: Color? = null,
    wakeKey: Any? = glyph,
    pulse: Boolean = true,
    contentDescription: String? = null
) {
    val c = MiuixTheme.colorScheme
    val dark = c.onBackground.luminance() > .5f
    val display = PaceN.display(dark)
    val lit = when {
        signal -> PaceN.Accent
        tint != null -> tint
        else -> display
    }
    val dim = display.copy(alpha = if (dark) .085f else .075f)
    val mask = remember(glyph) {
        Array(25) { y -> BooleanArray(25) { x -> matrixGlyphOn(glyph, x, y) } }
    }
    val wake = remember { Animatable(1f) }
    LaunchedEffect(wakeKey, glyph, signal) {
        wake.snapTo(0f)
        wake.animateTo(1f, tween(820, easing = PaceEase))
    }
    val beat = rememberInfiniteTransition(label = "Matrix beat").animateFloat(
        initialValue = .68f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1250, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "Matrix signal"
    ).value
    val litColor = if (signal && pulse) {
        lit.copy(alpha = .62f + .38f * beat)
    } else {
        lit
    }
    Canvas(
        modifier
            .then(if (contentDescription == null) Modifier else Modifier.semantics {
                this.contentDescription = contentDescription
            })
    ) {
        val n = 25
        val cell = size.minDimension / n
        val radius = cell * .285f
        val ox = (size.width - cell * n) / 2f
        val oy = (size.height - cell * n) / 2f
        for (y in 0 until n) for (x in 0 until n) {
            val dx = x - 12f
            val dy = y - 12f
            if (dx * dx + dy * dy > 12.3f * 12.3f) continue
            val center = Offset(ox + (x + .5f) * cell, oy + (y + .5f) * cell)
            val order = (x + y) / 48f
            val litNow = mask[y][x] && wake.value > order
            if (litNow) {
                drawCircle(litColor, radius, center)
            } else {
                drawCircle(dim, radius * .86f, center)
            }
        }
    }
}

/** A single red signal dot with a quiet mechanical pulse, used by the active tab and alerts. */
@Composable
fun PaceSignalDot(modifier: Modifier = Modifier, color: Color = PaceN.Accent, pulsing: Boolean = true) {
    val beat = rememberInfiniteTransition(label = "Signal dot").animateFloat(
        initialValue = .72f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "Signal dot pulse"
    ).value
    Box(
        modifier
            .graphicsLayer {
                val k = if (pulsing) .78f + .32f * beat else 1f
                scaleX = k
                scaleY = k
                alpha = if (pulsing) .62f + .38f * beat else 1f
            }
            .clip(CircleShape)
            .background(color)
    )
}

private fun distToSegment(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
    val vx = bx - ax
    val vy = by - ay
    val wx = px - ax
    val wy = py - ay
    val len2 = vx * vx + vy * vy
    val t = if (len2 <= 0.0001f) 0f else ((wx * vx + wy * vy) / len2).coerceIn(0f, 1f)
    val dx = px - (ax + t * vx)
    val dy = py - (ay + t * vy)
    return hypot(dx, dy)
}

private fun polylineHit(x: Float, y: Float, points: List<Pair<Float, Float>>, half: Float = .82f): Boolean {
    for (i in 0 until points.lastIndex) {
        val a = points[i]
        val b = points[i + 1]
        if (distToSegment(x, y, a.first, a.second, b.first, b.second) <= half) return true
    }
    return false
}

private fun matrixGlyphOn(glyph: PaceMatrixGlyph, xi: Int, yi: Int): Boolean {
    val x = xi.toFloat()
    val y = yi.toFloat()
    val c = 12f
    return when (glyph) {
        PaceMatrixGlyph.Power -> {
            val d = hypot(x - c, y - c)
            val ring = d >= 6.5f && d <= 8.4f && !(y < c - 1f && abs(x - c) <= 2.3f)
            val bar = abs(x - c) <= 1f && y >= c - 9f && y <= c - .5f
            ring || bar
        }
        PaceMatrixGlyph.Play -> {
            val rx = x - (c - 6f)
            if (rx < 0f || x > c + 7f) false else abs(y - c) <= (13f - rx) / 13f * 7f
        }
        PaceMatrixGlyph.Heart -> {
            val px = (x - c) / 7.6f
            val py = -(y - c - 1.6f) / 7.6f
            val v = (px * px + py * py - 1f).pow(3) - px * px * py.pow(3)
            v <= 0f
        }
        PaceMatrixGlyph.Live -> hypot(x - c, y - c) <= 6f
        PaceMatrixGlyph.Arrow -> {
            val bar = abs(x - c) <= 1f && y >= c - 3f && y <= c + 8f
            val head = y >= c - 9f && y <= c - 3f && abs(x - c) <= (y - (c - 9f)) * .86f
            bar || head
        }
        PaceMatrixGlyph.Sound -> {
            val cols = listOf(-8 to 4, -4 to 8, 0 to 6, 4 to 9, 8 to 4)
            cols.any { (off, h) ->
                abs(x - (c + off)) <= 1f && y <= c + 8f && y >= c + 8f - h
            }
        }
        PaceMatrixGlyph.Smiley -> {
            val d = hypot(x - c, y - c)
            val ring = d >= 9.5f && d <= 11f
            val eyes = hypot(x - (c - 4f), y - (c - 3f)) <= 1.4f ||
                hypot(x - (c + 4f), y - (c - 3f)) <= 1.4f
            val md = hypot(x - c, y - (c - 2f))
            val smile = md >= 6f && md <= 7.3f && y > c + 1f
            ring || eyes || smile
        }
        PaceMatrixGlyph.Plus ->
            (abs(x - c) <= 1f && abs(y - c) <= 8f) || (abs(y - c) <= 1f && abs(x - c) <= 8f)
        PaceMatrixGlyph.Pulse -> polylineHit(
            x, y,
            listOf(
                3f to 12f, 8f to 12f, 9f to 10f, 10f to 14f, 12f to 7f,
                14f to 15f, 15f to 12f, 21f to 12f
            )
        )
        PaceMatrixGlyph.Moon -> {
            val body = hypot(x - c, y - c) <= 8.6f
            val cut = hypot(x - (c + 5.5f), y - (c - 2.5f)) >= 7.5f
            body && cut
        }
        PaceMatrixGlyph.Check -> polylineHit(x, y, listOf(4f to 13f, 9f to 18f, 20f to 6f), half = .95f)
        PaceMatrixGlyph.Clock -> {
            val d = hypot(x - c, y - c)
            val ring = d >= 8.4f && d <= 10.2f
            val hands = polylineHit(x, y, listOf(12f to 12f, 12f to 7f), .85f) ||
                polylineHit(x, y, listOf(12f to 12f, 16f to 14f), .85f)
            ring || hands
        }
    }
}
