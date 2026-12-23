package com.pace.elite

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDate

/**
 * Me tab, rebuilt as Screen → Section → Item/Atom with three sections:
 * MeProfileSection (identity + totals), MeDataSection (Garmin sync + latest health readings),
 * MeRecentSection (last three activities). No cards, no pills, no fold sections.
 */

@Composable
internal fun MeProfileSection(
    dark: Boolean,
    profile: Profile,
    acts: List<JSONObject>,
    onOpenProfile: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    val totalSec = remember(acts) { sumActivityValues(acts, "durationSec") }
    val totalDist = remember(acts) { sumActivityValues(acts, "distanceM") }
    val modeLabel = when {
        TrainingSafety.inRehab(profile) -> "伤病期低冲击"
        profile.mode == "elliptical" -> "低冲击训练"
        profile.mode == "runwalk" -> "走跑交替"
        profile.mode == "running" -> "跑步训练"
        else -> profile.mode
    }
    val summary = listOf(profile.goal, profile.goalDate, modeLabel).filter { it.isNotBlank() }.joinToString("  ·  ")
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("PROFILE", PaceDotGlyph.User, dark, right = "编辑资料", onRight = onOpenProfile)
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier.fillMaxWidth().elasticPress(depth = .02f).clip(RoundedCornerShape(PaceN.ControlRadius))
                .clickable(role = Role.Button, onClick = onOpenProfile).padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(PaceN.display(dark)),
                contentAlignment = Alignment.Center
            ) {
                Text(profile.name.take(1).ifEmpty { "运" }, color = PaceN.bg(dark), style = PaceT.HeroTitle)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    profile.name, color = PaceN.display(dark), style = PaceT.HeroTitle,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (summary.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        summary, color = c.onBackgroundVariant, style = PaceT.Meta,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                if (hasPaceInjury(profile)) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "伤病 · " + profile.injury, color = c.onBackgroundVariant, style = PaceT.Meta,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        PaceHairline(dark)
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth()) {
            MeStatCell("训练次数", acts.size.toString(), dark, Modifier.weight(1f))
            MeStatCell("总时长", totalClock(totalSec), dark, Modifier.weight(1f))
            MeStatCell("总距离", v4Dp((totalDist / 1000).toFloat(), 2) + " km", dark, Modifier.weight(1f))
        }
    }
}

@Composable
private fun MeStatCell(label: String, value: String, dark: Boolean, modifier: Modifier = Modifier) {
    val c = MiuixTheme.colorScheme
    Column(modifier) {
        Text(label.uppercase(), color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1)
        Spacer(Modifier.height(6.dp))
        Text(value, color = PaceN.display(dark), style = PaceT.Value15, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun MeDataSection(
    dark: Boolean,
    connected: Boolean,
    garminState: JSONObject,
    records: List<JSONObject>,
    syncing: Boolean,
    onSync: () -> Unit,
    onConnect: () -> Unit,
    onOpenHealth: (String) -> Unit
) {
    val c = MiuixTheme.colorScheme
    val lastSync = garminState.optString("lastSync", "").replace("T", " ").take(16)
    val error = garminState.optString("error", "")
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("DATA", PaceDotGlyph.Sync, dark, right = "查看健康", onRight = { onOpenHealth("") })
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Garmin Connect 中国区", color = PaceN.display(dark), style = PaceT.ItemTitle,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    if (connected) garminSyncLabel(lastSync, LocalDate.now()) else "未连接 · 同步训练与健康数据",
                    color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(10.dp))
            V4Button(
                if (syncing) "同步中…" else if (connected) "全部同步" else "连接",
                compact = true, enabled = !syncing, dark = dark
            ) { if (connected) onSync() else onConnect() }
        }
        if (error.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                PaceDotIcon(PaceDotGlyph.Alert, PaceN.accentText(dark), Modifier.size(14.dp).padding(top = 1.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "同步提示：$error", color = PaceN.accentText(dark), style = PaceT.Meta,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        PaceHairline(dark)
        Spacer(Modifier.height(14.dp))
        Text(v4HealthSummary(records, HEALTH_DEFS), color = c.onBackgroundVariant, style = PaceT.Body15)
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth()) {
            HEALTH_DEFS.forEach { def ->
                val value = records.lastOrNull { CoachKnowledge.num(it, def.key) != null }
                    ?.let { CoachKnowledge.num(it, def.key) }
                val range = v4HealthRange(records, def)
                val status = v4HealthStatus(value, range)
                Column(
                    Modifier.weight(1f).elasticPress(depth = .02f).clip(RoundedCornerShape(PaceN.ControlRadius))
                        .clickable(role = Role.Button) { onOpenHealth(def.key) }.padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    V4HealthRing(def.key, value, range, healthColor(def.key, dark), 34.dp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (value == null) "—" else v4HealthValue(value, def),
                        color = when (status) {
                            "warn" -> PaceN.accentText(dark)
                            "none" -> PaceN.muted(dark)
                            else -> PaceN.display(dark)
                        },
                        style = PaceT.Value15, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (status == "warn") {
                            PaceDotIcon(PaceDotGlyph.Alert, PaceN.accentText(dark), Modifier.size(11.dp))
                            Spacer(Modifier.width(3.dp))
                        }
                        Text(def.short, color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
internal fun MeRecentSection(
    dark: Boolean,
    acts: List<JSONObject>,
    onOpenActivity: (JSONObject) -> Unit,
    onOpenHistory: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("LOG", PaceDotGlyph.Clock, dark, right = "全部 ${acts.size}", onRight = onOpenHistory)
        if (acts.isEmpty()) {
            Spacer(Modifier.height(14.dp))
            Text("暂无训练记录", color = c.onBackgroundVariant, style = PaceT.Body15)
        } else {
            Spacer(Modifier.height(4.dp))
            val shown = acts.take(3)
            shown.forEachIndexed { idx, act ->
                HistoryActivityRow(act, dark) { onOpenActivity(act) }
                if (idx < shown.lastIndex) PaceHairline(dark)
            }
            if (acts.size > 3) {
                PaceTextAction("查看全部 ${acts.size} 条记录", dark) { onOpenHistory() }
            }
        }
    }
}
