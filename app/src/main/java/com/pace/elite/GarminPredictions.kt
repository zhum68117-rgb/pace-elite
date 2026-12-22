package com.pace.elite

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun GarminPredictionCard(garmin: JSONObject, goal: String, dark: Boolean, syncing: Boolean, sync: () -> Unit) {
    val c = MiuixTheme.colorScheme
    val connected = garmin.optBoolean("connected")
    val speeds = remember(garmin) { raceSpeeds(garmin).associateBy { it.distance } }
    val target = RaceDistance.forGoal(goal)
    val featured = target?.let { speeds[it] } ?: speeds.values.firstOrNull()
    val summary = featured?.let {
        "${it.distance.label} · ${raceClock(it.seconds)}" + if (garmin.hasCachedPredictions()) " · 佳明缓存" else ""
    } ?: if (connected) "暂无预测" else "未连接佳明"
    FoldSection("佳明成绩预测", right = when {
        syncing -> "同步中…"
        connected -> "刷新预测"
        else -> "连接佳明"
    }, onRight = if (syncing) null else sync, icon = V4IconKind.Run, summary = summary) {
        V4Card(dark, padding = 14.dp) {
            val muted = c.onBackgroundVariant
            if (speeds.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PaceGlyphMatrix(
                        PaceMatrixGlyph.Arrow, Modifier.size(54.dp),
                        tint = muted, wakeKey = "prediction:$connected:$syncing"
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        if (syncing) "正在读取比赛预测…" else "暂无预测用时",
                        color = muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.weight(1f)
                    )
                }
                return@V4Card
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp)) {
                Text("距离", Modifier.weight(.86f), color = muted, fontSize = 11.sp)
                Text("预测用时", Modifier.weight(1.18f), color = muted, fontSize = 11.sp, textAlign = TextAlign.End)
                Text("配速 /km", Modifier.weight(1f), color = muted, fontSize = 11.sp, textAlign = TextAlign.End)
                Text("时速 km/h", Modifier.weight(1.03f), color = muted, fontSize = 11.sp, textAlign = TextAlign.End)
            }
            Spacer(Modifier.height(4.dp))
            for (distance in RaceDistance.entries) {
                val speed = speeds[distance]
                val highlight = distance == target && speed != null
                val ink = when {
                    highlight -> c.primary
                    speed == null -> muted
                    else -> c.onBackground
                }
                Row(Modifier.fillMaxWidth().heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.primary.copy(alpha = if (highlight) .11f else 0f))
                    .padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(distance.label, Modifier.weight(.86f), color = ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text(speed?.let { raceClock(it.seconds) } ?: "—", Modifier.weight(1.18f), color = ink, fontSize = 16.sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
                    Text(speed?.paceText ?: "—", Modifier.weight(1f), color = ink, fontSize = 13.sp, textAlign = TextAlign.End)
                    Text(speed?.speedText ?: "—", Modifier.weight(1.03f), color = ink, fontSize = 13.sp, textAlign = TextAlign.End)
                }
            }
            Spacer(Modifier.height(6.dp))
            V4Divider()
            Row(Modifier.fillMaxWidth().padding(top = 10.dp, start = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                V4Icon(if (garmin.hasCachedPredictions()) V4IconKind.History else V4IconKind.Sync,
                    muted, Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(predictionSource(garmin), Modifier.weight(1f), color = muted, fontSize = 11.sp)
                if (speeds.size < RaceDistance.entries.size) {
                    Text("— 佳明未提供", color = muted, fontSize = 11.sp)
                }
            }
        }
    }
}
