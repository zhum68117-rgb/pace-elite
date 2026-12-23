package com.pace.elite

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Garmin race predictions as a plain three-column table (distance / predicted time / pace):
 * rows separated by hairlines, the goal distance inked and bold — no tinted highlight boxes.
 */
@Composable
internal fun TrainingPredictionSection(
    garmin: JSONObject, goal: String, dark: Boolean, syncing: Boolean, onSync: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    val connected = garmin.optBoolean("connected")
    val speeds = remember(garmin) { raceSpeeds(garmin).associateBy { it.distance } }
    val target = RaceDistance.forGoal(goal)
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader(
            "PREDICTION", PaceDotGlyph.Run, dark,
            right = when { syncing -> "同步中…"; connected -> "刷新"; else -> null },
            onRight = if (syncing || !connected) null else onSync
        )
        Spacer(Modifier.height(16.dp))
        if (speeds.isEmpty()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PaceGlyphMatrix(
                    PaceMatrixGlyph.Arrow, Modifier.size(48.dp),
                    tint = c.onBackgroundVariant, wakeKey = "prediction:$connected:$syncing"
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    if (syncing) "正在读取比赛预测…" else "暂无预测用时",
                    color = c.onBackgroundVariant, style = PaceT.Body15, modifier = Modifier.weight(1f)
                )
            }
            return@Column
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            Text("距离", Modifier.weight(.86f), color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1)
            Text("预测用时", Modifier.weight(1.18f), color = c.onBackgroundVariant, style = PaceT.Meta, textAlign = TextAlign.End, maxLines = 1)
            Text("配速 /km", Modifier.weight(1f), color = c.onBackgroundVariant, style = PaceT.Meta, textAlign = TextAlign.End, maxLines = 1)
        }
        PaceHairline(dark)
        for (distance in RaceDistance.entries) {
            val speed = speeds[distance]
            val highlight = distance == target && speed != null
            val ink = when {
                highlight -> PaceN.display(dark)
                speed == null -> PaceN.muted(dark)
                else -> c.onBackground
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(Modifier.weight(.86f), verticalAlignment = Alignment.CenterVertically) {
                    if (highlight) {
                        Box(Modifier.size(4.dp).clip(CircleShape).background(PaceN.display(dark)))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        distance.label, color = ink,
                        style = if (highlight) PaceT.ItemTitle else PaceT.Body15,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    speed?.let { raceClock(it.seconds) } ?: "—", Modifier.weight(1.18f),
                    color = ink, style = PaceT.Value15, textAlign = TextAlign.End, maxLines = 1
                )
                Text(
                    speed?.paceText ?: "—", Modifier.weight(1f),
                    color = if (speed == null) PaceN.muted(dark) else c.onBackgroundVariant,
                    style = PaceT.Value15, textAlign = TextAlign.End, maxLines = 1
                )
            }
            PaceHairline(dark)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                predictionSource(garmin), color = c.onBackgroundVariant, style = PaceT.Meta,
                modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (speeds.size < RaceDistance.entries.size) {
                Text("— 佳明未提供", color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1)
            }
        }
    }
}
