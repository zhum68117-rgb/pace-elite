package com.pace.elite.v2.feature.coach

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pace.elite.CoachBriefingHeader
import com.pace.elite.CoachChatThread
import com.pace.elite.CoachChatTopBar
import com.pace.elite.CoachComposer
import com.pace.elite.CoachTodaySection
import com.pace.elite.CoachTrainingSection
import com.pace.elite.PaceBackHandler
import com.pace.elite.PaceN
import com.pace.elite.pullRebound
import com.pace.elite.rememberTopScrollListState
import com.pace.elite.v2.motion.coachModeEnter
import com.pace.elite.v2.motion.coachModeExit
import com.pace.elite.v2.motion.StaggeredSection
import com.pace.elite.v2.motion.rememberStaggeredSections

/**
 * Coach v2：Screen → Section → Item/Atom。
 * 简报与对话共用底部输入框；内部切换用共享轴 X，最终静态布局与旧页面一致。
 */
@Composable
internal fun CoachScreen(
    state: CoachUiState,
    onAction: (CoachAction) -> Unit
) {
    val dark = state.dark
    val briefing = state.briefing
    val stagger = rememberStaggeredSections(3)
    val listState = rememberTopScrollListState()
    // System back returns from the conversation to the briefing before leaving the Coach tab.
    PaceBackHandler(enabled = state.chatOpen) { onAction(CoachAction.CloseChat) }

    Column(
        Modifier.fillMaxSize().imePadding().padding(bottom = 62.dp).navigationBarsPadding()
    ) {
        AnimatedContent(
            targetState = state.chatOpen,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                val forward = targetState
                (coachModeEnter(forward) togetherWith coachModeExit(forward)) using SizeTransform(clip = false)
            },
            label = "coach mode"
        ) { chatOpen ->
            if (chatOpen) {
                Column(Modifier.fillMaxSize()) {
                    CoachChatTopBar(
                        dark = dark,
                        onBackToBriefing = { onAction(CoachAction.CloseChat) },
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 6.dp),
                        canClear = state.messages.isNotEmpty(),
                        onClear = { onAction(CoachAction.ClearChat) }
                    )
                    CoachChatThread(
                        messages = state.messages,
                        sending = state.sending,
                        error = state.error,
                        dark = dark,
                        onOpenAi = { onAction(CoachAction.OpenAiConfig) },
                        modifier = Modifier.weight(1f),
                        onDelete = { idx -> onAction(CoachAction.DeleteMessage(idx)) },
                        suggestion = state.chatSuggestion,
                        onApplySuggestion = { onAction(CoachAction.ApplySuggestion) },
                        onDismissSuggestion = { onAction(CoachAction.DismissSuggestion) }
                    )
                }
            } else {
                LazyColumn(
                    Modifier.fillMaxSize().pullRebound(),
                    state = listState,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(28.dp)
                ) {
                    item(key = "briefing") {
                        StaggeredSection(stagger[0]) {
                            CoachBriefingHeader(
                                dark = dark,
                                historyCount = state.messages.size,
                                onOpenHistory = { onAction(CoachAction.OpenChat) }
                            )
                        }
                    }
                    item(key = "today") {
                        StaggeredSection(stagger[1]) {
                            CoachTodaySection(
                                dark = dark,
                                profile = briefing.profile,
                                today = briefing.today,
                                rec = briefing.rec,
                                status = briefing.status,
                                coachDesc = briefing.coachDesc,
                                aiSummary = briefing.aiSummary,
                                currentWeek = briefing.currentWeek,
                                doneDays = briefing.doneDays,
                                done = briefing.todayDone,
                                weekDoneDays = briefing.weekDoneDays,
                                buttonLabel = briefing.buttonLabel,
                                onRecovery = { onAction(CoachAction.OpenRecovery) },
                                onOpenTraining = { onAction(CoachAction.OpenTraining) }
                            )
                        }
                    }
                    item(key = "training") {
                        StaggeredSection(stagger[2]) {
                            CoachTrainingSection(
                                dark = dark,
                                m = briefing.training,
                                onOpenTrainingStatus = { onAction(CoachAction.OpenTrainingStatus) }
                            )
                        }
                    }
                }
            }
        }
        CoachComposer(
            value = state.input,
            onValueChange = { onAction(CoachAction.InputChanged(it)) },
            onSend = { onAction(CoachAction.Send) },
            sending = state.sending,
            dark = dark,
            phase = if (state.sending) state.phase else "",
            thinkLevel = state.thinkLevel,
            onThinkLevel = { onAction(CoachAction.SetThinkLevel(it)) },
            webSearch = state.webSearch,
            onWebSearch = { onAction(CoachAction.SetWebSearch(it)) },
            onStop = { onAction(CoachAction.Stop) }
        )
    }
}
