package com.pace.elite.v2.feature.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pace.elite.OnboardingIntroSection
import com.pace.elite.PaceBackground
import com.pace.elite.PaceDotGlyph
import com.pace.elite.PaceFormNote
import com.pace.elite.ProfileBasicsSection
import com.pace.elite.ProfileBaselineSection
import com.pace.elite.ProfileScheduleSection
import com.pace.elite.V4Button

@Composable
internal fun OnboardingScreen(state: OnboardingUiState, onAction: (OnboardingAction) -> Unit) {
    Box(Modifier.fillMaxSize()) {
        PaceBackground(Modifier.matchParentSize(), state.dark, 0)
        LazyColumn(
            Modifier.widthIn(max = 720.dp).fillMaxSize().align(Alignment.TopCenter)
                .imePadding().navigationBarsPadding().statusBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 44.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(32.dp)
        ) {
            item(key = "intro") { OnboardingIntroSection(state.dark, state.completed, state.total) }
            item(key = "basics") {
                ProfileBasicsSection(
                    dark = state.dark,
                    name = state.name, goal = state.goal, goalDate = state.goalDate,
                    mode = state.mode, injury = state.injury,
                    onName = { onAction(OnboardingAction.Name(it)) },
                    onGoal = { onAction(OnboardingAction.Goal(it)) },
                    onGoalDate = { onAction(OnboardingAction.GoalDate(it)) },
                    onMode = { onAction(OnboardingAction.Mode(it)) },
                    onInjury = { onAction(OnboardingAction.Injury(it)) }
                )
            }
            item(key = "baseline") {
                ProfileBaselineSection(
                    dark = state.dark,
                    lthr = state.lthr, baseRhr = state.baseRhr, baseHrv = state.baseHrv, resBase = state.resBase,
                    onLthr = { onAction(OnboardingAction.Lthr(it)) },
                    onBaseRhr = { onAction(OnboardingAction.BaseRhr(it)) },
                    onBaseHrv = { onAction(OnboardingAction.BaseHrv(it)) },
                    onResBase = { onAction(OnboardingAction.ResBase(it)) }
                )
            }
            item(key = "schedule") {
                ProfileScheduleSection(
                    dark = state.dark,
                    startDate = state.startDate,
                    onStartDate = { onAction(OnboardingAction.StartDate(it)) },
                    trainDays = state.trainDays,
                    choice = state.choice,
                    onToggleDay = { onAction(OnboardingAction.ToggleDay(it)) },
                    onLongDay = { onAction(OnboardingAction.SetLongDay(it)) },
                    onQualityDay = { onAction(OnboardingAction.SetQualityDay(it)) },
                    hint = state.scheduleHint
                ) {
                    if (state.problem != null) {
                        Spacer(Modifier.height(4.dp))
                        PaceFormNote(state.problem, state.dark, alert = true)
                    }
                    if (state.goalPast) {
                        PaceFormNote("目标日期已过，保存后本期计划将结束。", state.dark)
                    }
                    Spacer(Modifier.height(10.dp))
                    V4Button(
                        "完成并开始使用", Modifier.fillMaxWidth(), primary = true,
                        enabled = state.problem == null, dark = state.dark, dot = PaceDotGlyph.Check
                    ) { onAction(OnboardingAction.Done) }
                }
            }
        }
    }
}
