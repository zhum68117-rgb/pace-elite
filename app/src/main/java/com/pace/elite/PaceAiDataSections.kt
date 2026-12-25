package com.pace.elite

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * AI coach configuration, backup/reset, recovery entry and schedule override — rebuilt as
 * Screen → Section → Item/Atom. Each screen keeps one filled primary action; every other
 * action is a mono text action. No cards, no pills: hairlines and whitespace only.
 */

/* ------------------------------------------------------------------ AI coach */

/** Section 1 — endpoint, model and key. Saving is a secondary outline action. */
@Composable
internal fun AiAccessSection(
    dark: Boolean,
    baseUrl: String,
    model: String,
    apiKey: String,
    autoAdjust: Boolean,
    saved: Boolean,
    thinkLevel: ThinkLevel,
    webSearch: Boolean,
    onBaseUrl: (String) -> Unit,
    onModel: (String) -> Unit,
    onApiKey: (String) -> Unit,
    onAutoAdjust: (Boolean) -> Unit,
    onThinkLevel: (ThinkLevel) -> Unit,
    onWebSearch: (Boolean) -> Unit,
    onSave: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("ACCESS", PaceDotGlyph.Star, dark, right = if (apiKey.isBlank()) "未配置" else model)
        Spacer(Modifier.height(14.dp))
        PaceFormField("API Base URL", baseUrl, onBaseUrl, placeholder = "https://api.deepseek.com/v1")
        Spacer(Modifier.height(10.dp))
        PaceFormField("模型", model, onModel, placeholder = "deepseek-chat")
        Spacer(Modifier.height(10.dp))
        PaceFormField(
            "API Key（仅保存在本机）", apiKey, onApiKey,
            keyboardType = KeyboardType.Password, placeholder = "sk-..."
        )
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth()
                .toggleable(value = autoAdjust, role = Role.Checkbox, onValueChange = onAutoAdjust)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(Modifier.padding(top = 2.dp)) { PaceCheckSquare(autoAdjust, dark) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("自动调整课表", color = c.onBackground, style = PaceT.Body15)
                Spacer(Modifier.height(2.dp))
                Text(
                    "同步、资料或日期变化时向所填服务发送相关训练和健康数据",
                    color = c.onBackgroundVariant, style = PaceT.Meta.copy(lineHeight = 16.sp)
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("默认思考强度", color = c.onBackground, style = PaceT.Body15)
        Spacer(Modifier.height(4.dp))
        Text(
            "低：1 条检索 / 3 篇；中：3 条 / 5 篇；高：迭代补查 + 魔鬼代言人",
            color = c.onBackgroundVariant, style = PaceT.Meta.copy(lineHeight = 16.sp)
        )
        Spacer(Modifier.height(10.dp))
        PaceSegmentedChoice(
            options = listOf(
                ThinkLevel.LOW.key to "低",
                ThinkLevel.MID.key to "中",
                ThinkLevel.HIGH.key to "高"
            ),
            selected = thinkLevel.key,
            onSelect = { onThinkLevel(ThinkLevel.of(it)) }
        )
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth()
                .toggleable(value = webSearch, role = Role.Switch, onValueChange = onWebSearch)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(Modifier.padding(top = 2.dp)) { PaceCheckSquare(webSearch, dark) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("联网检索文献", color = c.onBackground, style = PaceT.Body15)
                Spacer(Modifier.height(2.dp))
                Text(
                    "默认检索 Europe PMC / OpenAlex 并校验引用；无网或 0 命中自动回退本地知识卡。对话输入框上方可临时切换。",
                    color = c.onBackgroundVariant, style = PaceT.Meta.copy(lineHeight = 16.sp)
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        V4Button(
            if (saved) "配置已保存" else "保存配置",
            Modifier.fillMaxWidth(), primary = false, dark = dark
        ) { onSave() }
    }
}

/** Section 2 — current training model and the screen's single filled action. */
@Composable
internal fun AiModelSection(
    dark: Boolean,
    canPlan: Boolean,
    notice: String,
    presetName: String,
    presetSummary: String,
    reason: String,
    busy: Boolean,
    enabled: Boolean,
    primary: Boolean = true,
    onInit: () -> Unit,
    onLocalRefresh: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("MODEL", PaceDotGlyph.Grid, dark)
        Spacer(Modifier.height(14.dp))
        if (!canPlan && notice.isNotBlank()) {
            PaceFormNote(notice, dark, alert = true)
            Spacer(Modifier.height(6.dp))
        }
        Text(presetName, color = PaceN.display(dark), style = PaceT.HeroTitle, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(6.dp))
        Text(presetSummary, color = c.onBackgroundVariant, style = PaceT.Body15)
        if (reason.isNotEmpty()) PaceFormNote("AI 评估：$reason", dark)
        Spacer(Modifier.height(16.dp))
        V4Button(
            if (busy) "AI 分析中…" else "AI 评估并初始化训练模型",
            Modifier.fillMaxWidth(), primary = primary, enabled = enabled, dark = dark, dot = PaceDotGlyph.Star
        ) { onInit() }
        Spacer(Modifier.height(4.dp))
        PaceTextAction(
            if (busy) "分析中…" else "按本机规则刷新今日课表",
            dark, enabled = canPlan && !busy
        ) { onLocalRefresh() }
    }
}

/** Pending AI suggestion: shown for confirmation; nothing reaches the plan until「应用建议」. */
@Composable
internal fun AiSuggestionSection(
    dark: Boolean,
    suggestion: JSONObject,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    val days = suggestion.optJSONArray("days") ?: JSONArray()
    val diff = suggestion.optJSONArray("diff")
    val shown = minOf(days.length(), 7)
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader(
            "SUGGESTION", PaceDotGlyph.Star, dark,
            right = "待应用 · ${if (diff != null) diff.length() else days.length()} 天"
        )
        Spacer(Modifier.height(12.dp))
        Text(
            suggestion.optString("summary", "").ifBlank { "AI 已生成新的课表建议" },
            color = PaceN.display(dark), style = PaceT.HeroTitle, maxLines = 3, overflow = TextOverflow.Ellipsis
        )
        val reason = suggestion.optString("reason", "")
        if (reason.isNotBlank()) PaceFormNote(reason, dark)
        Spacer(Modifier.height(8.dp))
        PaceHairline(dark)
        Spacer(Modifier.height(4.dp))
        if (diff != null) {
            val count = minOf(diff.length(), 10)
            for (i in 0 until count) {
                val d = diff.optJSONObject(i) ?: continue
                val before = jsonTitleList(d.optJSONArray("before"))
                val after = jsonTitleList(d.optJSONArray("after"))
                val locked = d.optBoolean("locked", false)
                Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.Top) {
                    Text(
                        d.optString("date", "").take(10), color = c.onBackgroundVariant, style = PaceT.Meta,
                        modifier = Modifier.width(96.dp), maxLines = 1
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (locked) "$before → 已锁定，跳过" else "$before → $after",
                            color = if (d.optBoolean("changed", true) && !locked) PaceN.display(dark) else c.onBackgroundVariant,
                            style = PaceT.Body15, maxLines = 2, overflow = TextOverflow.Ellipsis
                        )
                        if (d.optBoolean("changed", true) && !locked) {
                            Text("原：$before", color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (i < count - 1) PaceHairline(dark)
            }
            if (diff.length() > count) {
                PaceFormNote("共 ${diff.length()} 天差异，仅显示前 $count 天。", dark)
            }
        } else for (i in 0 until shown) {
            val d = days.optJSONObject(i) ?: continue
            val items = d.optJSONArray("items") ?: JSONArray()
            val titles = (0 until items.length()).mapNotNull { k ->
                items.optJSONObject(k)?.optString("title", "")?.takeIf { it.isNotBlank() }
            }.joinToString(" + ")
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    d.optString("date", "").take(10), color = c.onBackgroundVariant, style = PaceT.Meta,
                    modifier = Modifier.width(96.dp), maxLines = 1
                )
                Text(
                    titles.ifBlank { d.optString("role", "") }, color = c.onBackground, style = PaceT.Body15,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
            }
            if (i < shown - 1) PaceHairline(dark)
        }
        Spacer(Modifier.height(14.dp))
        V4Button("应用建议", Modifier.fillMaxWidth(), primary = true, dark = dark, dot = PaceDotGlyph.Check) { onApply() }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            PaceTextAction("丢弃建议", dark) { onDismiss() }
        }
        PaceFormNote(
            if (suggestion.optString("source", "adjust") == "init")
                "应用后更新训练模型与接下来的课表；已手动修改或已完成的日期不会被覆盖。"
            else "应用后只更新今天这一天；已手动修改或已完成的日期不会被覆盖。",
            dark
        )
    }
}

/** Section 3 — today's dynamic session and the advice thread. */
@Composable
internal fun AiTodaySection(
    dark: Boolean,
    canPlan: Boolean,
    scheduleTitle: String,
    workout: String,
    dynDetail: String,
    busy: Boolean,
    aiEnabled: Boolean,
    answer: String,
    onAdjust: () -> Unit,
    onAdvice: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("TODAY", PaceDotGlyph.Chat, dark, right = scheduleTitle)
        Spacer(Modifier.height(14.dp))
        if (!canPlan) {
            Text(dynDetail, color = c.onBackground, style = PaceT.Body15)
            return@Column
        }
        Text(
            "今日课表 · $workout", color = PaceN.display(dark), style = PaceT.ItemTitle,
            maxLines = 2, overflow = TextOverflow.Ellipsis
        )
        if (dynDetail.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(dynDetail, color = c.onBackgroundVariant, style = PaceT.Caption)
        }
        Spacer(Modifier.height(12.dp))
        PaceHairline(dark)
        Spacer(Modifier.height(4.dp))
        PaceTextAction(if (busy) "AI 调整中…" else "AI 动态调整今日课表", dark, enabled = aiEnabled) { onAdjust() }
        PaceTextAction(if (busy) "分析中…" else "生成今日建议", dark, enabled = aiEnabled) { onAdvice() }
        if (answer.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            PaceHairline(dark)
            Spacer(Modifier.height(12.dp))
            PaceMarkdownText(answer, dark, color = c.onBackground)
        } else {
            Spacer(Modifier.height(4.dp))
            PaceFormNote("配置 API Key 后可生成个性化训练模型、动态课表与恢复建议。", dark)
        }
    }
}

/* ------------------------------------------------------- Data backup & reset */

/** Backup section — editable JSON block plus import (filled) and copy (text action). */
@Composable
internal fun DataBackupSection(
    dark: Boolean,
    text: String,
    onText: (String) -> Unit,
    onCopy: () -> Unit,
    onImport: () -> Unit,
    snapshotDay: String? = null,
    onExportFile: () -> Unit = {},
    onImportFile: () -> Unit = {},
    onRestoreSnapshot: () -> Unit = {}
) {
    val c = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("BACKUP", PaceDotGlyph.Download, dark)
        Spacer(Modifier.height(14.dp))
        Text("本机数据（JSON）", color = c.onBackgroundVariant, style = PaceT.Meta, maxLines = 1)
        Spacer(Modifier.height(8.dp))
        val shape = RoundedCornerShape(PaceN.ControlRadius)
        BasicTextField(
            value = text, onValueChange = onText,
            textStyle = TextStyle(color = c.onBackground, fontFamily = SpaceMono, fontSize = 11.sp, lineHeight = 16.sp),
            cursorBrush = SolidColor(PaceN.display(dark)),
            modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 320.dp)
                .clip(shape).border(1.dp, PaceN.borderVisible(dark), shape)
                .padding(12.dp).verticalScroll(rememberScrollState())
        )
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            V4Button(
                "导入 JSON", Modifier.weight(1f), primary = true, dark = dark, dot = PaceDotGlyph.Download
            ) { onImport() }
            Spacer(Modifier.width(12.dp))
            PaceTextAction("复制数据", dark, align = Alignment.CenterEnd) { onCopy() }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PaceTextAction("导出文件", dark) { onExportFile() }
            Spacer(Modifier.width(14.dp))
            PaceTextAction("从文件导入", dark) { onImportFile() }
            Spacer(Modifier.weight(1f))
            if (snapshotDay != null) {
                PaceTextAction("恢复 $snapshotDay 快照", dark, align = Alignment.CenterEnd) { onRestoreSnapshot() }
            }
        }
    }
}

/** Reset section — the one destructive action on this screen; the second tap fills red. */
@Composable
internal fun DataResetSection(dark: Boolean, confirm: Boolean, onReset: () -> Unit) {
    val c = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("RESET", PaceDotGlyph.Alert, dark)
        Spacer(Modifier.height(14.dp))
        Text(
            "重置会清空每日记录、训练完成状态、佳明连接与健康缓存，请先复制备份。",
            color = c.onBackgroundVariant, style = PaceT.Body15
        )
        Spacer(Modifier.height(16.dp))
        V4Button(
            if (confirm) "再次点击确认清空全部本机数据" else "重置本机数据",
            Modifier.fillMaxWidth(), primary = false, signal = confirm, dark = dark
        ) { onReset() }
    }
}

/* ------------------------------------------------------- Schedule override */

@Composable
private fun OverrideOptionRow(
    dark: Boolean,
    title: String,
    detail: String,
    pace: String?,
    active: Boolean,
    onClick: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    val ink = if (active) PaceN.display(dark) else c.onBackground
    val ring by androidx.compose.animation.animateColorAsState(
        if (active) PaceN.display(dark) else PaceN.borderVisible(dark),
        androidx.compose.animation.core.tween(160), label = "Override ring"
    )
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).elasticPress(depth = .02f)
            .clip(RoundedCornerShape(PaceN.ControlRadius))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(16.dp).clip(CircleShape).border(1.5.dp, ring, CircleShape), contentAlignment = Alignment.Center) {
            if (active) Box(Modifier.size(8.dp).clip(CircleShape).background(PaceN.display(dark)))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = ink, style = PaceT.ItemTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(detail, color = c.onBackgroundVariant, style = PaceT.Meta)
            if (!pace.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text("主段 $pace/km", color = if (active) PaceN.display(dark) else c.onBackgroundVariant, style = PaceT.Meta)
            }
        }
    }
}

/** Schedule override — one hairline list of choices; tapping a row saves immediately. */
@Composable
internal fun OverrideOptionsSection(
    dark: Boolean,
    iso: String,
    selected: String,
    options: Map<String, PlanDay>,
    onPick: (String?) -> Unit
) {
    val c = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("SCHEDULE · $iso 周${dowOf(iso)}", PaceDotGlyph.Calendar, dark)
        Spacer(Modifier.height(10.dp))
        Text("点选即保存。暂缓的课程会保留在课表中。", color = c.onBackgroundVariant, style = PaceT.Caption)
        if (options.isEmpty()) {
            PaceFormNote("日期已超出当前周期，请返回课表重新选择。", dark)
            return@Column
        }
        val groups = options.entries.groupBy { (_, day) ->
            if (day.adjustedManual) day.items.joinToString(" + ") { it.title.replace("min", " 分钟") } else ""
        }
        for ((substitute, entries) in groups) {
            if (groups.size > 1 || substitute.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text(
                    if (substitute.isBlank()) "当前可执行" else "暂缓以下课程 · 改为 $substitute",
                    color = c.onBackgroundVariant, style = PaceT.Meta.copy(lineHeight = 16.sp), maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            } else {
                Spacer(Modifier.height(8.dp))
            }
            entries.forEachIndexed { index, (key, day) ->
                val items = if (day.adjustedManual) day.rawItems else day.items
                val detail = when {
                    key.isBlank() -> day.items.joinToString(" + ") { it.title.replace("min", " 分钟") }
                    key == "rest" -> "不安排训练"
                    items.size > 1 -> items.joinToString(" + ") {
                        if (it.segs.isNotEmpty()) it.title.replace("min", " 分钟") else it.short
                    }
                    else -> items.first().title.replace("min", " 分钟")
                }
                val pace = day.items.firstNotNullOfOrNull { it.mainStep()?.suggestedPace }
                OverrideOptionRow(
                    dark = dark,
                    title = manualChoices[key] ?: "恢复默认",
                    detail = detail,
                    pace = pace,
                    active = key == selected,
                    onClick = { onPick(key.takeIf { it.isNotBlank() }) }
                )
                if (index < entries.lastIndex) PaceHairline(dark)
            }
        }
        val common = options.values.filter { it.adjustedManual }.map { it.dynReasons.toSet() }
            .reduceOrNull { a, b -> a.intersect(b) }.orEmpty()
        if (common.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            PaceFormNote("调整原因 · " + common.joinToString("；"), dark)
        }
    }
}

/** Section — what the coach has come to believe, and let the user correct/forget it. */
@Composable
internal fun AiBeliefsSection(
    dark: Boolean,
    beliefs: List<JSONObject>,
    onDelete: (String) -> Unit,
    onClear: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    val active = beliefs.count { it.optString("status", "active") == "active" }
    Column(Modifier.fillMaxWidth()) {
        PaceSectionHeader("COACH BELIEFS", PaceDotGlyph.Grid, dark, right = if (beliefs.isEmpty()) "空" else "$active 条")
        Spacer(Modifier.height(10.dp))
        if (beliefs.isEmpty()) {
            Text(
                "AI 教练还没有形成长期判断。多聊几次后，它会记住并在证据冲突时修正。",
                color = c.onBackgroundVariant, style = PaceT.Body15
            )
        } else {
            beliefs.take(30).forEach { b ->
                val retired = b.optString("status", "active") == "retired"
                Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Text(
                            b.optString("claim", ""),
                            color = if (retired) c.onBackgroundVariant else c.onBackground,
                            style = PaceT.Body15, modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "删除", color = c.onBackgroundVariant, style = PaceT.Meta,
                            modifier = Modifier.testTag("belief_delete_" + b.optString("id", ""))
                                .elasticPress(depth = .03f).clip(RoundedCornerShape(PaceN.ControlRadius))
                                .clickable(role = Role.Button) { onDelete(b.optString("id", "")) }
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    val meta = ArrayList<String>()
                    meta += if (retired) "已退休" else "置信 ${b.optInt("confidence", 0)}"
                    meta += "支持 ${b.optInt("hits", 0)} / 反驳 ${b.optInt("misses", 0)}"
                    val basis = b.optString("basis", "").trim()
                    if (basis.isNotEmpty()) meta += basis
                    Text(meta.joinToString(" · "), color = c.onBackgroundVariant, style = PaceT.Meta)
                }
                PaceHairline(dark)
            }
            if (beliefs.size > 30) {
                PaceFormNote("共 ${beliefs.size} 条，仅显示置信度最高的 30 条。", dark)
            }
            Spacer(Modifier.height(4.dp))
            PaceTextAction("清空全部信念", dark) { onClear() }
        }
    }
}

private fun jsonTitleList(arr: JSONArray?): String {
    if (arr == null || arr.length() == 0) return "无安排"
    return (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { t -> t.isNotBlank() } }.joinToString(" + ").ifBlank { "无安排" }
}
