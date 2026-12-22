package com.pace.elite

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.blur.LayerBackdrop

private data class PaceTabItem(val icon: V4IconKind, val label: String, val description: String)

/** Nothing OS bottom navigation: [ HOME ] TRAIN COACH ME — mono caps, dot for the active tab. */
private val PaceTabs = listOf(
    PaceTabItem(V4IconKind.Home, "HOME", "主页"),
    PaceTabItem(V4IconKind.Run, "TRAIN", "训练"),
    PaceTabItem(V4IconKind.Coach, "COACH", "教练"),
    PaceTabItem(V4IconKind.Profile, "ME", "我的")
)

/**
 * Nothing OS bottom bar: a full-width paper strip with one hairline on top.
 * Active tab = display-ink icon + label and the screen's single red signal dot.
 * Inactive tabs sit at text-disabled. No fill, no pill, no blur, no shadow.
 */
@Composable
internal fun PaceTabBar(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    backdrop: LayerBackdrop?,
    dark: Boolean,
    modifier: Modifier = Modifier
) {
    val border = PaceN.border(dark)
    Column(
        modifier.fillMaxWidth()
            .background(PaceN.bg(dark))
            .drawBehind {
                drawLine(border, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
            }
            .navigationBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PaceTabs.forEachIndexed { i, item ->
                val selected = i == selectedIndex
                val fg by animateColorAsState(
                    if (selected) PaceN.display(dark) else PaceN.disabled(dark), tween(180), label = "Tab ink")
                val interaction = remember { MutableInteractionSource() }
                Column(
                    Modifier.weight(1f).semantics {
                        contentDescription = item.description
                        this.selected = selected
                    }.clickable(interactionSource = interaction, indication = null, role = Role.Tab) { onSelect(i) }
                        .padding(top = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    V4Icon(item.icon, fg, Modifier.size(22.dp), strokeWidth = 1.5f)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        item.label, color = fg, fontSize = 10.sp, fontFamily = SpaceMono,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        letterSpacing = 1.3.sp, maxLines = 1
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier.size(4.dp).clip(CircleShape)
                            .background(if (selected) PaceN.Accent else androidx.compose.ui.graphics.Color.Transparent)
                    )
                }
            }
        }
    }
}
