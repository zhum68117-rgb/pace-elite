package com.pace.elite

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale

/**
 * Training log, rebuilt as filter bar + hairline-separated group blocks.
 * Group and type switches are mono text toggles (no pills); rows have no cards.
 */

@Composable
internal fun HistoryFilterBar(
    filter: String,
    group: String,
    dark: Boolean,
    onFilter: (String) -> Unit,
    onGroup: (String) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            listOf("month" to "按月", "week" to "按周", "year" to "按年").forEach { (key, label) ->
                HistoryTab(label, selected = key == group, dark = dark) { onGroup(key) }
            }
        }
        Spacer(Modifier.height(2.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                "all" to "全部", "run" to "跑步", "treadmill" to "跑步机", "elliptical" to "椭圆机",
                "bike" to "骑行", "strength" to "力量", "walk" to "步行", "swim" to "游泳", "yoga" to "瑜伽", "other" to "其他"
            ).forEach { (key, label) ->
                HistoryTab(label, selected = key == filter, dark = dark) { onFilter(key) }
            }
        }
    }
}

@Composable
private fun HistoryTab(label: String, selected: Boolean, dark: Boolean, onClick: () -> Unit) {
    val c = MiuixTheme.colorScheme
    Box(
        Modifier.elasticPress(depth = .03f).clip(RoundedCornerShape(PaceN.ControlRadius))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, color = if (selected) PaceN.display(dark) else c.onBackgroundVariant,
            style = PaceT.Meta.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
            maxLines = 1, softWrap = false
        )
    }
}

@Composable
internal fun HistoryGroupBlock(
    label: String,
    list: List<JSONObject>,
    group: String,
    filter: String,
    dark: Boolean,
    onOpen: (JSONObject) -> Unit
) {
    val c = MiuixTheme.colorScheme
    val totalSec = list.sumOf { it.optDouble("durationSec", 0.0) }
    val totalDist = list.sumOf { it.optDouble("distanceM", 0.0) }
    val showVolume = group != "year" && filter in listOf("all", "run", "treadmill")
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                label, color = PaceN.display(dark), style = PaceT.ItemTitle,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            if (showVolume) {
                Spacer(Modifier.width(10.dp))
                Text(
                    (if (group == "week") "周跑量 " else "月跑量 ") +
                        "%.2f km".format(Locale.ROOT, runningMeters(list) / 1000),
                    color = PaceN.display(dark), style = PaceT.Value15, maxLines = 1
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "${list.size} 次 · ${v4FmtDuration(totalSec)}" + if (totalDist > 0) " · 总距离 ${v4FmtDist(totalDist)}" else "",
            color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(10.dp))
        PaceHairline(dark)
        FoldRows(list.size, "次训练", "$group:$filter:$label") { i ->
            val act = list[i]
            HistoryActivityRow(act, dark) { onOpen(act) }
            if (i < list.size - 1) PaceHairline(dark)
        }
    }
}

@Composable
internal fun HistoryActivityRow(act: JSONObject, dark: Boolean, onClick: () -> Unit) {
    val c = MiuixTheme.colorScheme
    val cat = v4ActivityCat(act)
    Row(
        Modifier.fillMaxWidth().elasticPress(depth = .02f).clip(RoundedCornerShape(PaceN.ControlRadius))
            .clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PaceSportBadge(cat, dark)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                act.optString("name", "").ifEmpty { v4CatLabel(cat) }, color = PaceN.display(dark),
                style = PaceT.ItemTitle, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                v4ActMeta(act, showDate = true), color = c.onBackgroundVariant,
                style = PaceT.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        PaceChevron(c.onBackgroundVariant)
    }
}
