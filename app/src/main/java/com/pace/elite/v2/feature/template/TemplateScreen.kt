package com.pace.elite.v2.feature.template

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pace.elite.PaceDotGlyph
import com.pace.elite.PaceFormNote
import com.pace.elite.PaceN
import com.pace.elite.PaceTextAction
import com.pace.elite.TemplateAerobicSection
import com.pace.elite.TemplateIntervalSection
import com.pace.elite.TemplatePulsesSection
import com.pace.elite.V4Button
import com.pace.elite.pullRebound

@Composable
internal fun TemplateScreen(state: TemplateUiState, onAction: (TemplateAction) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize().imePadding().navigationBarsPadding().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        item(key = "aerobic") {
            TemplateAerobicSection(
                state.dark, state.e1, state.e2, state.longMin, state.z3,
                onE1 = { onAction(TemplateAction.E1(it)) },
                onE2 = { onAction(TemplateAction.E2(it)) },
                onLongMin = { onAction(TemplateAction.LongMin(it)) },
                onZ3 = { onAction(TemplateAction.Z3(it)) }
            )
        }
        item(key = "interval") {
            TemplateIntervalSection(
                state.dark, state.reps, state.work, state.rest,
                onReps = { onAction(TemplateAction.Reps(it)) },
                onWork = { onAction(TemplateAction.Work(it)) },
                onRest = { onAction(TemplateAction.Rest(it)) }
            )
        }
        item(key = "pulses") {
            TemplatePulsesSection(
                state.dark, state.pulsesReps, state.pulsesWork, state.pulsesRest,
                onReps = { onAction(TemplateAction.PulsesReps(it)) },
                onWork = { onAction(TemplateAction.PulsesWork(it)) },
                onRest = { onAction(TemplateAction.PulsesRest(it)) }
            )
        }
        item(key = "save") {
            Column(Modifier.fillMaxWidth()) {
                V4Button(
                    if (state.saved) "已保存" else "保存模板", Modifier.fillMaxWidth(), primary = true,
                    dark = state.dark, dot = PaceDotGlyph.Check
                ) { onAction(TemplateAction.Save) }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    PaceTextAction("恢复默认", state.dark) { onAction(TemplateAction.ResetDefaults) }
                }
                Spacer(Modifier.height(4.dp))
                PaceFormNote("模板只影响后续生成的计划；已手动修改的日期保持覆盖。", state.dark)
            }
        }
    }
}
