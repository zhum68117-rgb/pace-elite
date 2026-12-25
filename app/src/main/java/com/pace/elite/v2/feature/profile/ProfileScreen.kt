package com.pace.elite.v2.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import com.pace.elite.ProfileBasicsSection
import com.pace.elite.ProfileBaselineSection
import com.pace.elite.ProfileScheduleSection
import com.pace.elite.ProfileSyncSection
import com.pace.elite.V4Button
import com.pace.elite.pullRebound

@Composable
internal fun ProfileScreen(state: ProfileUiState, onAction: (ProfileAction) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize().imePadding().navigationBarsPadding().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        item(key = "sync") {
            ProfileSyncSection(
                dark = state.dark,
                connected = state.connected,
                lastSync = state.lastSync,
                issue = state.issue,
                syncing = state.syncing,
                canFill = state.canFill,
                changes = state.changes,
                excluded = state.excluded,
                filled = state.filled,
                missing = state.missing,
                onToggle = { change, include -> onAction(ProfileAction.ToggleExcluded(change, include)) },
                onFill = { onAction(ProfileAction.FillFromGarmin) },
                onSync = { onAction(ProfileAction.Sync(state.connected)) }
            )
        }
        item(key = "basics") {
            ProfileBasicsSection(
                dark = state.dark,
                name = state.name, goal = state.goal, goalDate = state.goalDate,
                mode = state.mode, injury = state.injury,
                onName = { onAction(ProfileAction.Name(it)) },
                onGoal = { onAction(ProfileAction.Goal(it)) },
                onGoalDate = { onAction(ProfileAction.GoalDate(it)) },
                onMode = { onAction(ProfileAction.Mode(it)) },
                onInjury = { onAction(ProfileAction.Injury(it)) }
            )
        }
        item(key = "baseline") {
            ProfileBaselineSection(
                dark = state.dark,
                lthr = state.lthr, baseRhr = state.baseRhr, baseHrv = state.baseHrv, resBase = state.resBase,
                onLthr = { onAction(ProfileAction.Lthr(it)) },
                onBaseRhr = { onAction(ProfileAction.BaseRhr(it)) },
                onBaseHrv = { onAction(ProfileAction.BaseHrv(it)) },
                onResBase = { onAction(ProfileAction.ResBase(it)) }
            )
        }
        item(key = "schedule") {
            ProfileScheduleSection(
                dark = state.dark,
                startDate = state.startDate,
                onStartDate = { onAction(ProfileAction.StartDate(it)) },
                trainDays = state.trainDays,
                choice = state.choice,
                onToggleDay = { onAction(ProfileAction.ToggleDay(it)) },
                onLongDay = { onAction(ProfileAction.SetLongDay(it)) },
                onQualityDay = { onAction(ProfileAction.SetQualityDay(it)) },
                hint = state.scheduleHint
            ) {
                Spacer(Modifier.height(6.dp))
                if (state.hint != null) PaceFormNote(state.hint, state.dark, alert = state.problem != null)
                Spacer(Modifier.height(8.dp))
                V4Button(
                    "保存个人设置", Modifier.fillMaxWidth(), primary = true, enabled = state.problem == null,
                    dark = state.dark, dot = PaceDotGlyph.Check
                ) { onAction(ProfileAction.Save) }
                Spacer(Modifier.height(4.dp))
                PaceFormNote("修改保存后会重新计算本周期训练安排。", state.dark)
            }
        }
    }
}
