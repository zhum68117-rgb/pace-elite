package com.pace.elite

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDateTime

internal val EDITOR_ZONES = listOf(
    "warm" to "热身", "e1" to "E1", "e2" to "E2", "z3" to "Z3", "z4" to "Z4", "z5" to "Z5",
    "rec" to "恢复", "walk" to "走", "run" to "跑"
)

private data class EditorInitial(val title: String, val items: List<PlanItem>, val stored: Boolean)

private fun editorInitial(store: PaceStore, iso: String, profile: Profile, template: TemplatePlan): EditorInitial {
    val stored = store.dayPlan(iso)?.let { parseDayPlanStored(iso, it) }
    if (stored != null) return EditorInitial(stored.calendarTitle, stored.items, true)
    val generated = PlanEngine.generateWeeks(profile, template, store.data).dayForDate(iso)
    if (generated != null && !generated.isNotice) return EditorInitial(generated.calendarTitle, generated.items, false)
    return EditorInitial("训练", emptyList(), false)
}

/**
 * Day editor: a full-page form where one day's session can be tuned to the segment / set level.
 * Presets only seed a draft; everything stays editable and is saved as a user-owned day overlay
 * (origin=user) so the AI coach never overwrites it.
 */
@Composable
fun V4DayEditorScreen(
    store: PaceStore,
    iso: String,
    profile: Profile,
    template: TemplatePlan,
    dark: Boolean,
    onDone: (String) -> Unit
) {
    val c = MiuixTheme.colorScheme
    val initial = remember(iso) { editorInitial(store, iso, profile, template) }
    var title by remember(iso) { mutableStateOf(initial.title) }
    var items by remember(iso) { mutableStateOf(initial.items) }
    var problem by remember(iso) { mutableStateOf<String?>(null) }
    val hasStored = remember(iso) { store.dayPlan(iso) != null || store.override(iso).isNotBlank() }
    val cardioType = if (profile.mode == "elliptical" || TrainingSafety.inRehab(profile)) "elliptical" else "running"

    fun updateItem(index: Int, change: (PlanItem) -> PlanItem) {
        items = items.mapIndexed { i, item -> if (i == index) change(item) else item }
        problem = null
    }
    fun updateSeg(itemIndex: Int, segIndex: Int, change: (Seg) -> Seg) =
        updateItem(itemIndex) { item -> item.copy(segs = item.segs.mapIndexed { k, s -> if (k == segIndex) change(s) else s }) }
    fun updateExercise(itemIndex: Int, exIndex: Int, change: (StrengthItem) -> StrengthItem) =
        updateItem(itemIndex) { item -> item.copy(list = item.list.mapIndexed { k, e -> if (k == exIndex) change(e) else e }) }

    fun validate(): String? {
        if (title.trim().isEmpty()) return "请填写当日标题"
        if (items.isEmpty()) return "至少保留一个项目，或选择「全休」"
        if (items.size > 4) return "单日最多 4 个项目"
        if (items.any { it.type == "rest" } && items.size != 1) return "「全休」需单独使用，不能与其它项目并存"
        var cardio = 0
        var strength = 0
        for (item in items) {
            if (item.type == "rest") continue
            if (item.title.trim().isEmpty()) return "有项目缺少标题"
            if (item.segs.isNotEmpty()) {
                cardio++
                if (item.segs.any { it.min !in 1..180 }) return "分段时长需在 1–180 分钟之间"
            } else if (item.list.isNotEmpty()) {
                strength++
                if (item.list.any { it.name.trim().isEmpty() }) return "有力量动作缺少名称"
            }
        }
        if (cardio > 1) return "单日最多一个分段的耐力项目"
        if (strength > 1) return "单日最多一个力量/康复项目"
        val total = items.sumOf { item -> item.segs.sumOf { it.min } }
        if (total > 240) return "单日总时长请控制在 240 分钟以内"
        return null
    }

    LazyColumn(
        Modifier.fillMaxSize().imePadding().navigationBarsPadding().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 44.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp)
    ) {
        item(key = "head") {
            Column(Modifier.fillMaxWidth()) {
                PaceSectionHeader("EDIT DAY", PaceDotGlyph.Calendar, dark, right = "$iso · 周${dowOf(iso)}")
                Spacer(Modifier.height(14.dp))
                PaceFormField("当日标题", title, { title = it; problem = null }, placeholder = "如：阈值 5×6")
            }
        }
        item(key = "presets") {
            Column(Modifier.fillMaxWidth()) {
                PaceSectionHeader("PRESETS", PaceDotGlyph.Grid, dark)
                Spacer(Modifier.height(10.dp))
                Text(
                    "点一下用模板生成草稿，之后可继续逐项修改。",
                    color = c.onBackgroundVariant, style = PaceT.Meta.copy(lineHeight = 16.sp)
                )
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    manualChoices.entries.toList().chunked(5).forEach { row ->
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { (type, label) ->
                                EditorChip(label, selected = false, dark = dark) {
                                    val preset = PlanEngine.presetDay(profile, template, type, iso)
                                    if (preset != null) {
                                        title = preset.calendarTitle
                                        items = preset.items
                                        problem = null
                                    } else if (type == "rest") {
                                        title = "全休"
                                        items = listOf(PlanItem("rest", "全休", "全休"))
                                        problem = null
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "items") {
            Column(Modifier.fillMaxWidth()) {
                PaceSectionHeader("CONTENT", PaceDotGlyph.Run, dark, right = if (items.isNotEmpty()) "${items.size} 项" else null)
                if (items.isEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    PaceFormNote("还没有内容：用上方预设生成，或在下方添加有氧 / 力量项目。", dark)
                }
                items.forEachIndexed { ii, item ->
                    key(ii) {
                        Spacer(Modifier.height(18.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "项目 ${ii + 1} · ${editorTypeLabel(item.type)}", color = c.onBackgroundVariant,
                                style = PaceT.Meta, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            if (items.size > 1) PaceTextAction("删除项目", dark, align = Alignment.CenterEnd) {
                                items = items.filterIndexed { k, _ -> k != ii }
                            }
                        }
                        PaceFormField("标题", item.title, { v ->
                            updateItem(ii) { it.copy(title = v, short = it.short.ifBlank { v.take(16) }) }
                        }, placeholder = "训练名称")
                        if (item.segs.isNotEmpty()) {
                            item.segs.forEachIndexed { si, seg ->
                                Column(Modifier.padding(top = 10.dp)) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        PaceFormField(
                                            "分钟", seg.min.toString(),
                                            { v -> v.toIntOrNull()?.let { m -> updateSeg(ii, si) { s -> s.copy(min = m) } } },
                                            Modifier.width(92.dp), KeyboardType.Number
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            seg.label.ifBlank { "分段 ${si + 1}" }, color = c.onBackgroundVariant, style = PaceT.Meta,
                                            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
                                        )
                                        if (item.segs.size > 1) PaceTextAction("删除", dark, align = Alignment.CenterEnd) {
                                            updateItem(ii) { it.copy(segs = it.segs.filterIndexed { k, _ -> k != si }) }
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    EditorChipRow(EDITOR_ZONES, seg.zone) { z -> updateSeg(ii, si) { s -> s.copy(zone = z) } }
                                }
                            }
                            PaceTextAction("＋ 添加分段", dark) {
                                updateItem(ii) { p ->
                                    val elliptical = p.type == "elliptical"
                                    p.copy(segs = p.segs + Seg(
                                        "分段 ${p.segs.size + 1}", 5,
                                        if (elliptical) "1" else "–", if (elliptical) "4" else "–",
                                        if (elliptical) "80" else "–", "e1"
                                    ))
                                }
                            }
                        }
                        if (item.list.isNotEmpty()) {
                            item.list.forEachIndexed { ei, ex ->
                                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    PaceFormField("动作", ex.name, { v -> updateExercise(ii, ei) { it.copy(name = v) } }, Modifier.weight(1f), placeholder = "动作名")
                                    Spacer(Modifier.width(10.dp))
                                    PaceFormField("组次", ex.detail, { v -> updateExercise(ii, ei) { it.copy(detail = v) } }, Modifier.width(112.dp), placeholder = "3×10")
                                    if (item.list.size > 1) PaceTextAction("删除", dark, align = Alignment.CenterEnd) {
                                        updateItem(ii) { it.copy(list = it.list.filterIndexed { k, _ -> k != ei }) }
                                    }
                                }
                            }
                            PaceTextAction("＋ 添加动作", dark) {
                                updateItem(ii) { it.copy(list = it.list + StrengthItem("", "3×10")) }
                            }
                        }
                        if (item.type != "rest") {
                            PaceFormField("备注", item.note, { v -> updateItem(ii) { it.copy(note = v) } }, placeholder = "执行要点（可选）")
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    PaceTextAction("＋ 添加有氧项目", dark) {
                        items = items.filterNot { it.type == "rest" } + PlanItem(
                            cardioType, "有氧", "有氧训练",
                            segs = listOf(Seg("主段", 20, if (cardioType == "elliptical") "1" else "–",
                                if (cardioType == "elliptical") "4" else "–", if (cardioType == "elliptical") "80" else "–", "e1"))
                        )
                    }
                    Spacer(Modifier.width(18.dp))
                    PaceTextAction("＋ 添加力量项目", dark) {
                        items = items.filterNot { it.type == "rest" } + PlanItem(
                            "strength", "力量", "力量训练",
                            list = listOf(StrengthItem("动作 1", "3×10"))
                        )
                    }
                }
            }
        }
        item(key = "save") {
            Column(Modifier.fillMaxWidth()) {
                val issue = problem ?: validate()
                if (issue != null) PaceFormNote(issue, dark, alert = true)
                Spacer(Modifier.height(8.dp))
                V4Button(
                    "保存当日安排", Modifier.fillMaxWidth(), primary = true, enabled = issue == null,
                    dark = dark, dot = PaceDotGlyph.Check
                ) {
                    val clean = items.map { it.copy(title = it.title.trim(), note = it.note.trim()) }
                    val tone = when {
                        clean.all { it.type == "rest" } -> "rest"
                        clean.any { it.type == "test" } -> "test"
                        clean.any { item -> item.segs.any { it.zone in setOf("z3", "z4", "z5") } } -> "hard"
                        else -> "low"
                    }
                    val day = PlanDay(iso, dowOf(iso), title.trim().take(32), tone, clean, clean, origin = "user")
                    val json = CoachPlanCodec.encodeDay(day).put("origin", "user").put("updatedAt", LocalDateTime.now().toString())
                    store.putDayPlan(iso, json)
                    onDone("已保存当天训练安排")
                }
                if (hasStored) {
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        PaceTextAction("还原为默认课表", dark) {
                            store.clearDayPlan(iso)
                            onDone("已还原为默认课表")
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                PaceFormNote("保存后这一天以「手动修改」为准：AI 建议不会覆盖它；可以在训练页点「还原默认」恢复自动生成。", dark)
            }
        }
    }
}

internal fun editorTypeLabel(type: String): String = when (type) {
    "running" -> "跑步"; "treadmill" -> "跑步机"; "elliptical" -> "椭圆机"; "strength" -> "力量"
    "rehab" -> "康复"; "rest" -> "全休"; "test" -> "测试"; else -> type
}

@Composable
internal fun EditorChip(text: String, selected: Boolean, dark: Boolean, onClick: () -> Unit) {
    val c = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(PaceN.ControlRadius)
    val bg = if (selected) PaceN.display(dark) else Color.Transparent
    val ink = if (selected) PaceN.bg(dark) else c.onBackground
    Box(
        Modifier.elasticPress(depth = .03f).clip(shape).background(bg)
            .border(1.dp, if (selected) PaceN.display(dark) else PaceN.borderVisible(dark), shape)
            .semantics { contentDescription = text; this.selected = selected }
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = ink, style = PaceT.Meta, maxLines = 1) }
}

@Composable
internal fun EditorChipRow(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEach { (key, label) ->
            val dark = MiuixTheme.colorScheme.onBackground.luminance() > .5f
            EditorChip(label, selected = key == selected, dark = dark) { onSelect(key) }
        }
    }
}
