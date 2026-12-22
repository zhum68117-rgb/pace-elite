package com.pace.elite

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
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

@Composable
internal fun PaceBrandMark(modifier: Modifier = Modifier, radius: Dp = 11.dp) {
    val shape = RoundedCornerShape(radius)
    Box(
        modifier
            .shadow(6.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = .12f),
                spotColor = PaceVisual.Blue.copy(alpha = .24f))
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF3F6FE8), Color(0xFF264EC5))))
            .border(.6.dp, Color.White.copy(alpha = .26f), shape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val left = w * .28f
            val top = h * .21f
            val stemW = w * .16f
            val stemH = h * .60f
            val bowlW = w * .46f
            val bowlH = h * .37f
            drawRoundRect(
                Color.White,
                topLeft = Offset(left, top),
                size = Size(stemW, stemH),
                cornerRadius = CornerRadius(stemW / 2f)
            )
            drawRoundRect(
                Color.White,
                topLeft = Offset(left, top),
                size = Size(bowlW, bowlH),
                cornerRadius = CornerRadius(bowlH * .48f)
            )
            val hl = left + stemW * .95f
            val ht = top + bowlH * .28f
            val hw = bowlW * .54f
            val hh = bowlH * .44f
            drawRoundRect(
                Brush.linearGradient(listOf(Color(0xFF3F6FE8), Color(0xFF264EC5)), start = Offset(0f, 0f), end = Offset(w, h)),
                topLeft = Offset(hl, ht),
                size = Size(hw, hh),
                cornerRadius = CornerRadius(hh / 2f)
            )
        }
    }
}

/** Quiet tonal tile shared by list rows and page headers. */
@Composable
internal fun PaceIconBadge(
    icon: V4IconKind,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    size: Dp = 36.dp
) {
    val c = MiuixTheme.colorScheme
    val accent = tint ?: c.primary
    val shape = RoundedCornerShape(size * .30f)
    Box(
        modifier.size(size).clip(shape)
            .background(Brush.linearGradient(listOf(c.surfaceContainerHigh.copy(alpha = .88f), c.surfaceContainerHigh.copy(alpha = .60f))))
            .border(.7.dp, c.outline.copy(alpha = .58f), shape),
        contentAlignment = Alignment.Center
    ) {
        V4Icon(icon, accent, Modifier.size(size * .52f))
    }
}

@Composable
internal fun PaceChoiceChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(50)
    val fill by animateColorAsState(
        if (selected) c.primary else c.surfaceContainerHigh.copy(alpha = .50f),
        label = "Choice chip fill"
    )
    val ink by animateColorAsState(
        if (selected) c.onPrimary else c.onBackground,
        label = "Choice chip ink"
    )
    Box(
        modifier
            .elasticPress(depth = .03f)
            .pacePop(selected, .035f)
            .clip(shape)
            .background(fill)
            .border(.8.dp, if (selected) Color.Transparent else c.outline.copy(alpha = .72f), shape)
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

/** Refined segmented control: neutral inset track with an elevated selected thumb. */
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
            .background(c.surfaceContainerHigh.copy(alpha = .52f))
            .border(.75.dp, c.outline.copy(alpha = .55f), trackShape)
            .padding(3.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEach { (key, label) ->
            val isSelected = key == selected
            val thumb by animateColorAsState(
                if (isSelected) (if (dark) Color(0xFF2B3340) else Color.White) else Color.Transparent,
                animationSpec = spring(dampingRatio = .78f, stiffness = 560f),
                label = "Segment thumb"
            )
            val ink by animateColorAsState(
                if (isSelected) c.primary else c.onBackgroundVariant,
                label = "Segment ink"
            )
            Box(
                Modifier
                    .weight(1f)
                    .then(if (isSelected) Modifier.shadow(4.dp, itemShape, clip = false,
                        ambientColor = Color.Black.copy(alpha = if (dark) .28f else .07f),
                        spotColor = Color.Black.copy(alpha = if (dark) .30f else .10f))
                    else Modifier)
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
            .height(5.dp)
            .clip(CircleShape)
            .background(c.onBackground.copy(alpha = .09f))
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
