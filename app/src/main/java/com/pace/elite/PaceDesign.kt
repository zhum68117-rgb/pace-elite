package com.pace.elite

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Restrained cobalt accents for a quiet, premium glass language. */
internal object PaceVisual {
    val Blue = Color(0xFF3A6BE8)
    val Aqua = Color(0xFF6AA9F2)
    val Mint = Color(0xFF4E9F88)
    val Violet = Color(0xFF786FE0)

    fun primaryStops(dark: Boolean): List<Color> = if (dark) {
        listOf(Color(0xFFE6EEFF), Color(0xFFB9CFFF))
    } else {
        listOf(Color(0xFF4B79ED), Color(0xFF2B58D6))
    }

    fun aquaStops(dark: Boolean): List<Color> = if (dark) {
        listOf(Color(0xFFD8E7FF), Color(0xFFABC8FF))
    } else {
        listOf(Color(0xFF6D9FF2), Color(0xFF4C7BE0))
    }
}

/** Tiny 2×2 dot-matrix glyph: the single recurring Nothing-style motif. */
@Composable
internal fun PaceGlyphDots(modifier: Modifier = Modifier, tint: Color, lit: Float = 1f) {
    Canvas(modifier) {
        val r = size.minDimension * .17f
        val xs = floatArrayOf(size.width * .27f, size.width * .73f)
        val ys = floatArrayOf(size.height * .27f, size.height * .73f)
        for (y in ys) for (x in xs) {
            drawCircle(tint.copy(alpha = .30f + .70f * lit), r, Offset(x, y))
        }
    }
}

/** Technical monospace for dates, counts and numeric read-outs. */
internal val PaceMono = FontFamily.Monospace

@Composable
internal fun PaceBrandMark(modifier: Modifier = Modifier, radius: Dp = 11.dp) {
    val shape = RoundedCornerShape(radius)
    Image(
        painter = painterResource(R.drawable.pace_brand),
        contentDescription = "Pace Elite",
        contentScale = ContentScale.Crop,
        modifier = modifier
            .shadow(8.dp, shape, clip = false,
                ambientColor = Color.Black.copy(alpha = .20f),
                spotColor = Color.Black.copy(alpha = .26f))
            .clip(shape)
            .border(.6.dp, Color.White.copy(alpha = .12f), shape)
    )
}

/** Bare accent glyph: grouping comes from typography and paper blocks, not decorative tiles. */
@Composable
internal fun PaceIconBadge(
    icon: V4IconKind,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    size: Dp = 36.dp
) {
    val c = MiuixTheme.colorScheme
    V4Icon(icon, tint ?: c.primary, modifier.size(size * .68f))
}

@Composable
internal fun PaceChoiceChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = MiuixTheme.colorScheme
    val dark = c.onBackground.luminance() > .5f
    val shape = RoundedCornerShape(50)
    val inkFill = if (dark) Color(0xFFF2F4F8) else Color(0xFF111318)
    val fill by animateColorAsState(if (selected) inkFill else Color.Transparent, label = "Choice chip fill")
    val ink by animateColorAsState(
        if (selected) (if (dark) Color(0xFF0B0C0F) else Color.White) else c.onBackground,
        label = "Choice chip ink"
    )
    val line by animateColorAsState(
        if (selected) Color.Transparent else c.outline.copy(alpha = .95f),
        label = "Choice chip line"
    )
    Box(
        modifier
            .elasticPress(depth = .03f)
            .pacePop(selected, .035f)
            .clip(shape)
            .background(fill)
            .border(1.dp, line, shape)
            .toggleable(value = selected, role = Role.RadioButton, onValueChange = { if (it) onClick() })
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = ink,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Hairline track with a monochrome ink thumb: Nothing OS style segmented control. */
@Composable
internal fun PaceSegmentedChoice(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = MiuixTheme.colorScheme
    val dark = c.onBackground.luminance() > .5f
    val trackShape = RoundedCornerShape(16.dp)
    val itemShape = RoundedCornerShape(13.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(trackShape)
            .border(1.dp, c.outline.copy(alpha = .95f), trackShape)
            .padding(3.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEach { (key, label) ->
            val isSelected = key == selected
            val thumb by animateColorAsState(
                if (isSelected) (if (dark) Color(0xFFF2F4F8) else Color(0xFF111318)) else Color.Transparent,
                animationSpec = spring(dampingRatio = .78f, stiffness = 560f),
                label = "Segment thumb"
            )
            val ink by animateColorAsState(
                if (isSelected) (if (dark) Color(0xFF0B0C0F) else Color.White) else c.onBackgroundVariant,
                label = "Segment ink"
            )
            Box(
                Modifier
                    .weight(1f)
                    .pacePop(isSelected, .025f)
                    .elasticPress(depth = .03f)
                    .clip(itemShape)
                    .background(thumb)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(key) })
                    .padding(horizontal = 4.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    color = ink,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun PaceProgressBar(fraction: Float, modifier: Modifier = Modifier) {
    val c = MiuixTheme.colorScheme
    val safe = fraction.coerceIn(0f, 1f)
    Box(
        modifier
            .height(4.dp)
            .clip(CircleShape)
            .background(c.onBackground.copy(alpha = .10f))
    ) {
        if (safe > 0f) {
            Box(
                Modifier.fillMaxHeight().fillMaxWidth(safe).clip(CircleShape)
                    .background(c.primary)
            )
        }
    }
}

private fun Color.luminance(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue
