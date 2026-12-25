package com.pace.elite.v2.feature.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pace.elite.AiAccessSection
import com.pace.elite.AiBeliefsSection
import com.pace.elite.AiModelSection
import com.pace.elite.AiSuggestionSection
import com.pace.elite.AiTodaySection
import com.pace.elite.V4Button
import com.pace.elite.PaceDotGlyph
import com.pace.elite.PaceFormNote
import com.pace.elite.PaceN
import com.pace.elite.PaceSectionHeader
import com.pace.elite.PaceT
import com.pace.elite.LocalPaceHaptics
import com.pace.elite.PaceTextAction
import com.pace.elite.pullRebound
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun AiConfigScreen(state: AiConfigUiState, onAction: (AiConfigAction) -> Unit) {
    val haptics = LocalPaceHaptics.current
    LazyColumn(
        Modifier.fillMaxSize().imePadding().navigationBarsPadding().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        item(key = "access") {
            AiAccessSection(
                dark = state.dark,
                baseUrl = state.baseUrl,
                model = state.model,
                apiKey = state.apiKey,
                autoAdjust = state.autoAdjust,
                saved = state.saved,
                thinkLevel = state.thinkLevel,
                webSearch = state.webSearch,
                onBaseUrl = { onAction(AiConfigAction.BaseUrl(it)) },
                onModel = { onAction(AiConfigAction.Model(it)) },
                onApiKey = { onAction(AiConfigAction.ApiKey(it)) },
                onAutoAdjust = { onAction(AiConfigAction.AutoAdjust(it)) },
                onThinkLevel = { onAction(AiConfigAction.ThinkLevelChanged(it)) },
                onWebSearch = { onAction(AiConfigAction.WebSearch(it)) },
                onSave = { onAction(AiConfigAction.Save) }
            )
        }
        state.suggestion?.let { suggestion ->
            item(key = "suggestion") {
                AiSuggestionSection(
                    dark = state.dark,
                    suggestion = suggestion,
                    onApply = { haptics.confirm(); onAction(AiConfigAction.ApplySuggestion) },
                    onDismiss = { haptics.reject(); onAction(AiConfigAction.DismissSuggestion) }
                )
            }
        }
        item(key = "memory") {
            val c = MiuixTheme.colorScheme
            Column(Modifier.fillMaxWidth()) {
                PaceSectionHeader("COACH MEMORY", PaceDotGlyph.Grid, state.dark)
                Spacer(Modifier.height(10.dp))
                Text(
                    "长期记住伤病、偏好、可训练日、课表反应与失败原因；自动提取，可手动修改。",
                    color = c.onBackgroundVariant, style = PaceT.Meta
                )
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${state.memories.size} 条记忆", color = PaceN.display(state.dark), style = PaceT.Value15, modifier = Modifier.weight(1f))
                    PaceTextAction("管理教练记忆", state.dark) { onAction(AiConfigAction.OpenMemory) }
                }
                if (state.history.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    PaceSectionHeader("RECENT CHANGES", PaceDotGlyph.Clock, state.dark)
                    Spacer(Modifier.height(8.dp))
                    state.history.take(3).forEach { h ->
                        Text("· " + h.optString("label", "训练调整"), color = c.onBackgroundVariant, style = PaceT.Meta)
                        Spacer(Modifier.height(3.dp))
                    }
                    PaceTextAction("撤回上次变更", state.dark) { haptics.confirm(); onAction(AiConfigAction.UndoLastAction) }
                }
            }
        }
        item(key = "model") {
            AiModelSection(
                dark = state.dark,
                canPlan = state.canPlan,
                notice = state.notice,
                presetName = state.presetName,
                presetSummary = state.presetSummary,
                reason = state.reason,
                busy = state.busy,
                enabled = state.aiEnabled,
                primary = state.suggestion == null,
                onInit = { onAction(AiConfigAction.InitModel) },
                onLocalRefresh = { onAction(AiConfigAction.LocalRefresh) }
            )
        }
        item(key = "beliefs") {
            AiBeliefsSection(
                dark = state.dark,
                beliefs = state.beliefs,
                onDelete = { id -> onAction(AiConfigAction.DeleteBelief(id)) },
                onClear = { onAction(AiConfigAction.ClearBeliefs) }
            )
        }
        item(key = "today") {
            AiTodaySection(
                dark = state.dark,
                canPlan = state.canPlan,
                scheduleTitle = state.scheduleTitle,
                workout = state.workout,
                dynDetail = state.dynDetail,
                busy = state.busy,
                aiEnabled = state.aiEnabled,
                answer = state.answer,
                onAdjust = { onAction(AiConfigAction.AdjustToday) },
                onAdvice = { onAction(AiConfigAction.TodayAdvice) }
            )
        }
        item(key = "eval") {
            Column(Modifier.fillMaxWidth()) {
                PaceSectionHeader(
                    "AI EVAL", PaceDotGlyph.Check, state.dark,
                    right = "${state.evalResults.count { it.passed }}/${state.evalResults.size}"
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "本地确定性安全集：疼痛 4/10、HRV 骤降、锁定日期跳过、恢复周、周期边界、长期记忆纠错。",
                    color = MiuixTheme.colorScheme.onBackgroundVariant, style = PaceT.Meta
                )
                Spacer(Modifier.height(8.dp))
                state.evalResults.forEach { r ->
                    Text(
                        (if (r.passed) "PASS · " else "FAIL · ") + r.title + if (!r.passed) "（${r.detail}）" else "",
                        color = if (r.passed) PaceN.display(state.dark) else PaceN.accentText(state.dark),
                        style = PaceT.Meta
                    )
                    Spacer(Modifier.height(3.dp))
                }
                state.evalSummary?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(it, color = PaceN.display(state.dark), style = PaceT.Body15)
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    V4Button("运行本地自检", Modifier.weight(1f), primary = false, dark = state.dark) {
                        haptics.confirm()
                        onAction(AiConfigAction.RunLocalEval)
                    }
                    Spacer(Modifier.width(12.dp))
                    PaceTextAction(
                        if (state.runningEval) "模型自检中…" else "真实模型自检",
                        state.dark, enabled = !state.runningEval && state.apiKey.isNotBlank()
                    ) { haptics.tick(); onAction(AiConfigAction.RunModelEval) }
                }
            }
        }
        item(key = "note") {
            PaceFormNote(
                "知识库基于 Bompa 周期化、Daniels 跑步、NSCA 速度与爆发力、运动康复与近年双阈值/HRV 文献（证据 A/B/C 分级）。教练对话在输入框上方可切换思考强度（低/中/高）与联网：联网时检索 Europe PMC / OpenAlex 免费文献并校验引用，无网或 0 命中自动退回本地知识卡。API Key 仅保存在本机；建议不构成医疗诊断。",
                state.dark
            )
        }
    }
}
