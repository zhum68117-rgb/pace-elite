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

/** Shared luminous accents used to echo ColorOS' airy, aqua-glass visual language. */
internal object PaceVisual {
    val Blue = Color(0xFF2478F4)
    val Aqua = Color(0xFF18B8D9)
    val Mint = Color(0xFF35C7A3)
    val Violet = Color(0xFF7867EE)

    fun primaryStops(dark: Boolean): List<Color> = if (dark) {
        listOf(Color(0xFFC4E2FF), Color(0xFF9BC4FF))
    } else {
        listOf(Color(0xFF3E90FF), Color(0xFF1766E8))
    }

    fun aquaStops(dark: Boolean): List<Color> = if (dark) {
        listOf(Color(0xFF8EEAFA), Color(0xFF5AC7DF))
    } else {
        listOf(Color(0xFF26A7FF), Color(0xFF0E9FC4))
    }
}

@Composable
internal fun PaceBrandMark(modifier: Modifier = Modifier, radius: Dp = 11.dp) {
    val shape = RoundedCornerShape(radius)
    Box(
        modifier
            .shadow(10.dp, shape, clip = false, ambientColor = PaceVisual.Blue.copy(alpha = .28f),
                spotColor = PaceVisual.Blue.copy(alpha = .42f))
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF4B9BFF), Color(0xFF1C67E8), Color(0xFF12A6C7))))
            .border(.65.dp, Color.White.copy(alpha = .32f), shape),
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
                Brush.linearGradient(listOf(Color(0xFF4B9BFF), Color(0xFF1C67E8)), start = Offset(0f, 0f), end = Offset(w, h)),
                topLeft = Offset(hl, ht),
                size = Size(hw, hh),
                cornerRadius = CornerRadius(hh / 2f)
            )
        }
    }
}

/** Rounded tonal icon tile shared by list rows and section headers. */
@Composable
internal fun PaceIconBadge(
    icon: V4IconKind,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    size: Dp = 36.dp
) {
    val c = MiuixTheme.colorScheme
    val accent = tint ?: c.primary
    val shape = RoundedCornerShape(size * .31f)
    Box(
        modifier.size(size).clip(shape)
            .background(Brush.linearGradient(listOf(accent.copy(alpha = .22f), accent.copy(alpha = .08f))))
            .border(.65.dp, accent.copy(alpha = .22f), shape),
        contentAlignment = Alignment.Center
    ) {
        V4Icon(icon, accent, Modifier.size(size * .53f))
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
        if (selected) c.primary else c.surfaceContainerHigh.copy(alpha = .72f),
        label = "Choice chip fill"
    )
    val ink by animateColorAsState(
        if (selected) c.onPrimary else c.onBackground,
        label = "Choice chip ink"
    )
    val shadowModifier = if (selected) {
        Modifier.shadow(8.dp, shape, clip = false, ambientColor = c.primary.copy(alpha = .22f),
            spotColor = c.primary.copy(alpha = .42f))
    } else Modifier
    Box(
        modifier
            .then(shadowModifier)
            .elasticPress(depth = .035f)
            .pacePop(selected, .045f)
            .clip(shape)
            .background(fill)
            .border(1.dp, if (selected) Color.Transparent else c.outline.copy(alpha = .78f), shape)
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

/** Capsule segmented control with a soft inset track and moving visual emphasis. */
@Composable
internal fun PaceSegmentedChoice(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = MiuixTheme.colorScheme
    val trackShape = RoundedCornerShape(18.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(trackShape)
            .background(c.surfaceContainerHigh.copy(alpha = .56f))
            .border(1.dp, c.outline.copy(alpha = .62f), trackShape)
            .padding(4.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEach { (key, label) ->
            val isSelected = key == selected
            val fill by animateColorAsState(
                if (isSelected) c.primary else Color.Transparent,
                animationSpec = spring(dampingRatio = .72f, stiffness = 520f),
                label = "Segment fill"
            )
            val ink by animateColorAsState(
                if (isSelected) c.onPrimary else c.onBackgroundVariant,
                label = "Segment ink"
            )
            val itemShape = RoundedCornerShape(14.dp)
            Box(
                Modifier
                    .weight(1f)
                    .then(if (isSelected) Modifier.shadow(7.dp, itemShape, clip = false,
                        ambientColor = c.primary.copy(alpha = .20f), spotColor = c.primary.copy(alpha = .34f))
                    else Modifier)
                    .pacePop(isSelected, .035f)
                    .elasticPress(depth = .035f)
                    .clip(itemShape)
                    .background(fill)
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
    val dark = c.onBackground.luminanceSafe() > .5f
    val safe = fraction.coerceIn(0f, 1f)
    Box(
        modifier
            .height(6.dp)
            .clip(CircleShape)
            .background(c.primary.copy(alpha = if (dark) .18f else .12f))
    ) {
        if (safe > 0f) {
            Box(
                Modifier.fillMaxHeight().fillMaxWidth(safe).clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(c.primary, PaceVisual.Aqua)))
            )
        }
    }
}

private fun Color.luminanceSafe(): Float = (0.2126f * red + 0.7152f * green + 0.0722f * blue)
