package com.pace.elite.v2.feature.dayedit

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pace.elite.EDITOR_ZONES
import com.pace.elite.EditorChip
import com.pace.elite.EditorChipRow
import com.pace.elite.PaceDotGlyph
import com.pace.elite.PaceFormField
import com.pace.elite.PaceFormNote
import com.pace.elite.PaceN
import com.pace.elite.PaceSectionHeader
import com.pace.elite.PaceT
import com.pace.elite.PaceTextAction
import com.pace.elite.V4Button
import com.pace.elite.dowOf
import com.pace.elite.editorTypeLabel
import com.pace.elite.manualChoices
import com.pace.elite.pullRebound
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun DayEditorScreen(state: DayEditorUiState, onAction: (DayEditorAction) -> Unit) {
    val c = MiuixTheme.colorScheme
    LazyColumn(
        Modifier.fillMaxSize().imePadding().navigationBarsPadding().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 44.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp)
    ) {
        item(key = "head") {
            Column(Modifier.fillMaxWidth()) {
                PaceSectionHeader("EDIT DAY", PaceDotGlyph.Calendar, state.dark, right = "${state.iso} · 周${dowOf(state.iso)}")
                Spacer(Modifier.height(14.dp))
                PaceFormField("当日标题", state.title, { onAction(DayEditorAction.Title(it)) }, placeholder = "如：阈值 5×6")
            }
        }
        item(key = "presets") {
            Column(Modifier.fillMaxWidth()) {
                PaceSectionHeader("PRESETS", PaceDotGlyph.Grid, state.dark)
                Spacer(Modifier.height(10.dp))
                Text(
                    "点一下用模板生成草稿，之后可继续逐项修改。",
                    color = c.onBackgroundVariant, style = PaceT.Meta.copy(lineHeight = 16.sp)
                )
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    manualChoices.entries.toList().chunked(5).forEach { row ->
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            row.forEach { (type, label) ->
                                EditorChip(label, selected = false, dark = state.dark) {
                                    onAction(DayEditorAction.ApplyPreset(type))
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "items") {
            Column(Modifier.fillMaxWidth()) {
                PaceSectionHeader("CONTENT", PaceDotGlyph.Run, state.dark, right = if (state.items.isNotEmpty()) "${state.items.size} 项" else null)
                if (state.items.isEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    PaceFormNote("还没有内容：用上方预设生成，或在下方添加有氧 / 力量项目。", state.dark)
                }
                state.items.forEachIndexed { ii, item ->
                    key(ii) {
                        Spacer(Modifier.height(18.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "项目 ${ii + 1} · ${editorTypeLabel(item.type)}", color = c.onBackgroundVariant,
                                style = PaceT.Meta, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            if (state.items.size > 1) PaceTextAction("删除项目", state.dark, align = Alignment.CenterEnd) {
                                onAction(DayEditorAction.RemoveItem(ii))
                            }
                        }
                        PaceFormField("标题", item.title, { v -> onAction(DayEditorAction.ItemTitle(ii, v)) }, placeholder = "训练名称")
                        if (item.segs.isNotEmpty()) {
                            item.segs.forEachIndexed { si, seg ->
                                Column(Modifier.padding(top = 10.dp)) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        PaceFormField(
                                            "分钟", seg.min.toString(),
                                            { v -> onAction(DayEditorAction.SegMin(ii, si, v)) },
                                            Modifier.width(92.dp), KeyboardType.Number
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            seg.label.ifBlank { "分段 ${si + 1}" }, color = c.onBackgroundVariant, style = PaceT.Meta,
                                            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
                                        )
                                        if (item.segs.size > 1) PaceTextAction("删除", state.dark, align = Alignment.CenterEnd) {
                                            onAction(DayEditorAction.RemoveSeg(ii, si))
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    EditorChipRow(EDITOR_ZONES, seg.zone) { z -> onAction(DayEditorAction.SegZone(ii, si, z)) }
                                }
                            }
                            PaceTextAction("＋ 添加分段", state.dark) { onAction(DayEditorAction.AddSeg(ii)) }
                        }
                        if (item.list.isNotEmpty()) {
                            item.list.forEachIndexed { ei, ex ->
                                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    PaceFormField(
                                        "动作", ex.name,
                                        { v -> onAction(DayEditorAction.ExerciseName(ii, ei, v)) },
                                        Modifier.weight(1f), placeholder = "动作名"
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    PaceFormField(
                                        "组次", ex.detail,
                                        { v -> onAction(DayEditorAction.ExerciseDetail(ii, ei, v)) },
                                        Modifier.width(112.dp), placeholder = "3×10"
                                    )
                                    if (item.list.size > 1) PaceTextAction("删除", state.dark, align = Alignment.CenterEnd) {
                                        onAction(DayEditorAction.RemoveExercise(ii, ei))
                                    }
                                }
                            }
                            PaceTextAction("＋ 添加动作", state.dark) { onAction(DayEditorAction.AddExercise(ii)) }
                        }
                        if (item.type != "rest") {
                            PaceFormField("备注", item.note, { v -> onAction(DayEditorAction.Note(ii, v)) }, placeholder = "执行要点（可选）")
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    PaceTextAction("＋ 添加有氧项目", state.dark) { onAction(DayEditorAction.AddCardio) }
                    Spacer(Modifier.width(18.dp))
                    PaceTextAction("＋ 添加力量项目", state.dark) { onAction(DayEditorAction.AddStrength) }
                }
            }
        }
        item(key = "save") {
            Column(Modifier.fillMaxWidth()) {
                if (state.issue != null) PaceFormNote(state.issue, state.dark, alert = true)
                Spacer(Modifier.height(8.dp))
                V4Button(
                    "保存当日安排", Modifier.fillMaxWidth(), primary = true, enabled = state.issue == null,
                    dark = state.dark, dot = PaceDotGlyph.Check
                ) { onAction(DayEditorAction.Save) }
                if (state.hasStored) {
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        PaceTextAction("还原为默认课表", state.dark) { onAction(DayEditorAction.RestoreDefault) }
                    }
                }
                Spacer(Modifier.height(4.dp))
                PaceFormNote("保存后这一天以「手动修改」为准：AI 建议不会覆盖它；可以在训练页点「还原默认」恢复自动生成。", state.dark)
            }
        }
    }
}
