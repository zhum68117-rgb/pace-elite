package com.pace.elite

import androidx.compose.foundation.Canvas
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.math.min

/**
 * Nothing OS design tokens (see /licenses for the bundled OFL fonts).
 *
 * Dark is the reference mode: OLED black, #111 surfaces, white display text, #999 secondary.
 * Light is the same system on warm off-white paper. Red (#D71921) is an interrupt, not a brand wash:
 * at most one red element per screen (active signal, urgent state, destructive action).
 */
internal object PaceN {
    /* Dark */
    val Black = Color(0xFF000000)
    val Surface = Color(0xFF0C0C0C)
    val Raised = Color(0xFF171717)
    val Border = Color(0xFF262626)
    val BorderVisible = Color(0xFF3A3A3A)
    val DisabledDark = Color(0xFF5A5A5A)
    val SecondaryDark = Color(0xFF8C8C8C)
    val PrimaryDark = Color(0xFFEDEDED)
    val DisplayDark = Color(0xFFFFFFFF)

    /* Light */
    val Paper = Color(0xFFF2F2F2)
    val Card = Color(0xFFFFFFFF)
    val RaisedLight = Color(0xFFEDEDED)
    val BorderLight = Color(0xFFE2E2E2)
    val BorderVisibleLight = Color(0xFFCFCFCF)
    val DisabledLight = Color(0xFF9A9A9A)
    val SecondaryLight = Color(0xFF585A5A)
    val PrimaryLight = Color(0xFF1C1C1C)
    val DisplayLight = Color(0xFF000000)

    /* Signal colours — accent red is for genuine signals only. */
    val Accent = Color(0xFFD71921)
    val AccentTextDark = Color(0xFFFF4438)
    val AccentTextLight = Color(0xFFC2141C)
    val Success = Color(0xFF4A9E5C)
    val Warning = Color(0xFFD4A843)
    val InteractiveDark = Color(0xFFEDEDED)
    val InteractiveLight = Color(0xFF1C1C1C)

    /* Layout rhythm: 4dp base grid, sticky header 58dp. */
    val HeaderHeight = 58.dp
    val PageTop = 72.dp
    val CardRadius = 8.dp
    val ControlRadius = 6.dp
    val BlockRadius = 6.dp

    fun bg(dark: Boolean) = if (dark) Black else Paper
    fun surface(dark: Boolean) = if (dark) Surface else Card
    fun raised(dark: Boolean) = if (dark) Raised else RaisedLight
    fun border(dark: Boolean) = if (dark) Border else BorderLight
    fun borderVisible(dark: Boolean) = if (dark) BorderVisible else BorderVisibleLight
    fun disabled(dark: Boolean) = if (dark) DisabledDark else DisabledLight
    fun secondary(dark: Boolean) = if (dark) SecondaryDark else SecondaryLight
    fun primaryText(dark: Boolean) = if (dark) PrimaryDark else PrimaryLight
    fun display(dark: Boolean) = if (dark) DisplayDark else DisplayLight
    fun interactive(dark: Boolean) = display(dark)
    /** Foreground signal red: brightened on dark, darkened on light. */
    fun accentText(dark: Boolean) = if (dark) AccentTextDark else AccentTextLight
    /** The single red — use once per screen. */
    fun accent(dark: Boolean) = Accent
    fun muted(dark: Boolean) = if (dark) Color(0xFF5A5A5A) else Color(0xFF9A9A9A)
    /** Ink-filled surfaces: white in dark mode, black in light mode. */
    fun ink(dark: Boolean) = display(dark)
}

/** Space Grotesk — body / UI. */
internal val SpaceGrotesk = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Light),
    Font(R.font.space_grotesk, FontWeight.Normal),
    Font(R.font.space_grotesk, FontWeight.Medium),
    Font(R.font.space_grotesk, FontWeight.Bold)
)

/** Space Mono — labels, data, instrument read-outs. */
internal val SpaceMono = FontFamily(
    Font(R.font.space_mono, FontWeight.Normal),
    Font(R.font.space_mono_bold, FontWeight.Bold)
)

/** Doto — dot-matrix display face (36sp and above only). */
internal val DotoFont = FontFamily(
    Font(R.font.doto, FontWeight.Normal),
    Font(R.font.doto, FontWeight.Bold)
)

/** Kept for call-sites that still name the old alias. */
internal val PaceMono = SpaceMono

/** Shared Nothing type scale. */
internal object PaceT {
    /** 11sp ALL-CAPS mono label, 0.08em tracking. */
    val Label = TextStyle(fontFamily = SpaceMono, fontWeight = FontWeight.Normal, fontSize = 11.sp, letterSpacing = 0.08.em)
    val LabelBold = TextStyle(fontFamily = SpaceMono, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 0.08.em)
    /** 12sp mono caption. */
    val Mono = TextStyle(fontFamily = SpaceMono, fontWeight = FontWeight.Normal, fontSize = 12.sp, letterSpacing = 0.02.em)
    val MonoBold = TextStyle(fontFamily = SpaceMono, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 0.02.em)
    /** Body copy — Space Grotesk. */
    val Body = TextStyle(fontFamily = SpaceGrotesk, fontSize = 15.sp, lineHeight = 22.sp)
    val BodySmall = TextStyle(fontFamily = SpaceGrotesk, fontSize = 13.sp, lineHeight = 19.sp)
    val Caption = TextStyle(fontFamily = SpaceGrotesk, fontSize = 12.sp, lineHeight = 17.sp)
    /** Headings — Space Grotesk. */
    val Heading = TextStyle(fontFamily = SpaceGrotesk, fontSize = 24.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.01).em)
    val Subheading = TextStyle(fontFamily = SpaceGrotesk, fontSize = 18.sp, fontWeight = FontWeight.Medium)
    val PageTitle = TextStyle(fontFamily = SpaceGrotesk, fontSize = 30.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.02).em, lineHeight = 34.sp)
    /** Display numerals — Doto, 36sp+ only. */
    // Doto stays at regular weight so adjacent round dots remain separate.
    val Display = TextStyle(fontFamily = DotoFont, fontWeight = FontWeight.Normal, fontSize = 44.sp, letterSpacing = (-0.02).em, lineHeight = 46.sp)
    val DisplaySmall = TextStyle(fontFamily = DotoFont, fontWeight = FontWeight.Normal, fontSize = 36.sp, lineHeight = 38.sp)

    /** 10sp ALL-CAPS mono micro-label. */
    val Micro = TextStyle(fontFamily = SpaceMono, fontWeight = FontWeight.Normal, fontSize = 10.sp, letterSpacing = 0.10.em)

    /** Detail / settings scale: exactly three sizes (24 / 15 / 11) and two weights (Regular + Medium). */
    val HeroTitle = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Medium, fontSize = 20.sp, lineHeight = 24.sp, letterSpacing = (-0.02).em)
    val HeroMono = TextStyle(fontFamily = SpaceMono, fontWeight = FontWeight.Normal, fontSize = 20.sp, lineHeight = 24.sp, letterSpacing = (-0.02).em)
    val ItemTitle = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp)
    val Body15 = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp)
    val Value15 = TextStyle(fontFamily = SpaceMono, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 20.sp)
    val Meta = TextStyle(fontFamily = SpaceMono, fontWeight = FontWeight.Normal, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.08.em)
}

/** 5×7 dot-matrix glyphs used as a fallback for the in-app dot numerals. */
private val GLYPH_5X7: Map<Char, Array<String>> = mapOf(
    '0' to arrayOf("01110", "10001", "10011", "10101", "11001", "10001", "01110"),
    '1' to arrayOf("00100", "01100", "00100", "00100", "00100", "00100", "01110"),
    '2' to arrayOf("01110", "10001", "00001", "00010", "00100", "01000", "11111"),
    '3' to arrayOf("11110", "00001", "00001", "01110", "00001", "00001", "11110"),
    '4' to arrayOf("00010", "00110", "01010", "10010", "11111", "00010", "00010"),
    '5' to arrayOf("11111", "10000", "11110", "00001", "00001", "10001", "01110"),
    '6' to arrayOf("00110", "01000", "10000", "11110", "10001", "10001", "01110"),
    '7' to arrayOf("11111", "00001", "00010", "00100", "01000", "01000", "01000"),
    '8' to arrayOf("01110", "10001", "10001", "01110", "10001", "10001", "01110"),
    '9' to arrayOf("01110", "10001", "10001", "01111", "00001", "00010", "01100"),
    ':' to arrayOf("00000", "00100", "00100", "00000", "00100", "00100", "00000"),
    '.' to arrayOf("00000", "00000", "00000", "00000", "00000", "00110", "00110"),
    '-' to arrayOf("00000", "00000", "00000", "01110", "00000", "00000", "00000"),
    '/' to arrayOf("00001", "00001", "00010", "00100", "01000", "10000", "10000"),
    '%' to arrayOf("11001", "11001", "00010", "00100", "01000", "10011", "10011"),
    ' ' to arrayOf("000", "000", "000", "000", "000", "000", "000")
)

/** Dot-matrix numerals for compact display moments where Doto's 36sp floor would not fit. */
@Composable
internal fun PaceGlyphDigits(text: String, color: Color, modifier: Modifier = Modifier, dotScale: Float = .40f) {
    Canvas(modifier) {
        if (text.isEmpty()) return@Canvas
        var columns = 0
        for (ch in text) columns += if (ch == ' ') 3 else 6
        columns -= 1
        if (columns <= 0) return@Canvas
        val cell = min(size.width / columns, size.height / 7f)
        val radius = cell * dotScale
        var x0 = (size.width - cell * columns) / 2f
        val y0 = (size.height - cell * 7f) / 2f
        for (ch in text) {
            val glyph = GLYPH_5X7[ch] ?: continue
            if (ch != ' ') {
                for (row in 0 until 7) {
                    val line = glyph[row]
                    val len = line.length
                    for (col in 0 until len) {
                        if (line[col] == '1') {
                            drawCircle(color, radius, Offset(x0 + (col + .5f) * cell, y0 + (row + .5f) * cell))
                        }
                    }
                }
            }
            x0 += cell * if (ch == ' ') 3 else 6
        }
    }
}

/** A dotted hairline rule: Nothing's nod to hardware marking (used sparingly). */
@Composable
internal fun PaceDotRule(color: Color, modifier: Modifier = Modifier, dotSize: Float = 2f, gap: Float = 6f) {
    Canvas(modifier) {
        val step = (dotSize + gap) * density
        var x = dotSize * density / 2f
        while (x < size.width) {
            drawCircle(color, dotSize * density / 2f, Offset(x, size.height / 2f))
            x += step
        }
    }
}

/** Installs Space Grotesk as the default paragraph font for every Text in the tree. */
@Composable
internal fun PaceTypography(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalTextStyle provides TextStyle(fontFamily = SpaceGrotesk, fontSize = 14.sp, lineHeight = 20.sp),
        content = content
    )
}
