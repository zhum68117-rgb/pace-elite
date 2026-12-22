package com.pace.elite

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Nothing palette notes: cobalt and aqua are gone. The only hues that survive are the signal
 * colours — success green, warning amber and the single accent red (one per screen).
 */
internal object PaceVisual {
    val Blue = PaceN.InteractiveLight
    val Aqua = PaceN.InteractiveLight
    val Mint = PaceN.Success
    val Violet = PaceN.Warning

    fun primaryStops(dark: Boolean): List<Color> = listOf(PaceN.display(dark))
    fun aquaStops(dark: Boolean): List<Color> = listOf(PaceN.interactive(dark))
}

/** The recurring Nothing 2×2 dot-matrix mark: section bullet, list accent, empty-state glyph. */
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

@Composable
internal fun PaceBrandMark(modifier: Modifier = Modifier, radius: Dp = 12.dp) {
    val shape = RoundedCornerShape(radius)
    Image(
        painter = painterResource(R.drawable.pace_brand),
        contentDescription = "Pace Elite",
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(shape).border(1.dp, MiuixTheme.colorScheme.outline, shape)
    )
}

/** Bare monochrome glyph, no decorative tile. Prefers the 16×16 dot-matrix set. */
@Composable
internal fun PaceIconBadge(
    icon: V4IconKind,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    size: Dp = 36.dp
) {
    val c = MiuixTheme.colorScheme
    val dot = paceDotFor(icon)
    if (dot != null) {
        PaceDotIcon(dot, tint ?: c.onBackground, modifier.size(size * .62f))
    } else {
        V4Icon(icon, tint ?: c.onBackground, modifier.size(size * .68f), strokeWidth = 1.5f)
    }
}

/** Nothing chip: 1px border-visible outline, no fill; active = display text + display border. */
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
    val inkFill by animateColorAsState(if (selected) PaceN.display(dark) else Color.Transparent, tween(180), label = "Chip fill")
    val ink by animateColorAsState(if (selected) PaceN.bg(dark) else c.onBackgroundVariant, tween(180), label = "Chip ink")
    val line by animateColorAsState(if (selected) PaceN.display(dark) else PaceN.borderVisible(dark), tween(180), label = "Chip line")
    Box(
        modifier
            .elasticPress(depth = .03f)
            .clip(shape)
            .background(inkFill)
            .border(1.dp, line, shape)
            .toggleable(value = selected, role = Role.RadioButton, onValueChange = { if (it) onClick() })
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text.uppercase(), color = ink, style = PaceT.Label,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

/** Nothing segmented control: 1px border-visible capsule, active segment inverts. */
@Composable
internal fun PaceSegmentedChoice(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = MiuixTheme.colorScheme
    val dark = c.onBackground.luminance() > .5f
    val trackShape = RoundedCornerShape(8.dp)
    val itemShape = RoundedCornerShape(6.dp)
    Row(
        modifier.fillMaxWidth().clip(trackShape)
            .border(1.dp, PaceN.borderVisible(dark), trackShape)
            .padding(3.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEach { (key, label) ->
            val isSelected = key == selected
            val thumb by animateColorAsState(
                if (isSelected) PaceN.display(dark) else Color.Transparent, tween(200), label = "Segment thumb")
            val ink by animateColorAsState(
                if (isSelected) PaceN.bg(dark) else c.onBackgroundVariant, tween(200), label = "Segment ink")
            Box(
                Modifier.weight(1f).elasticPress(depth = .03f).clip(itemShape)
                    .background(thumb)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(key) })
                    .padding(horizontal = 4.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label, color = ink, style = PaceT.Label,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Segmented progress bar — the signature Nothing data-viz: discrete square-ended blocks, 2dp gaps. */
@Composable
internal fun PaceProgressBar(fraction: Float, modifier: Modifier = Modifier, segments: Int = 24, color: Color? = null) {
    val c = MiuixTheme.colorScheme
    val dark = c.onBackground.luminance() > .5f
    val safe = fraction.coerceIn(0f, 1f)
    val animated by animateFloatAsState(safe, tween(520, easing = PaceEase), label = "Progress segments")
    val fill = color ?: PaceN.display(dark)
    Canvas(modifier.fillMaxWidth().height(8.dp)) {
        val gap = 2.dp.toPx()
        val w = (size.width - gap * (segments - 1)) / segments
        val lit = (animated * segments).toInt()
        for (i in 0 until segments) {
            val x = i * (w + gap)
            drawRect(if (i < lit) fill else PaceN.border(dark), Offset(x, 0f), androidx.compose.ui.geometry.Size(w, size.height))
        }
    }
}

private fun Color.luminance(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue
