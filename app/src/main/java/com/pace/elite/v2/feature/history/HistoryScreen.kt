package com.pace.elite.v2.feature.history

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pace.elite.HistoryFilterBar
import com.pace.elite.HistoryGroupBlock
import com.pace.elite.PaceGlyphMatrix
import com.pace.elite.PaceMatrixGlyph
import com.pace.elite.PaceN
import com.pace.elite.PaceT
import com.pace.elite.pullRebound
import com.pace.elite.rememberTopScrollListState
import com.pace.elite.v2.motion.MotionSpec
import com.pace.elite.v2.motion.listContentEnter
import com.pace.elite.v2.motion.listContentExit
import org.json.JSONObject
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.animation.core.tween

/**
 * History v2：Screen → Section → Item/Atom。
 * 过滤/分组切换使用 AnimatedContent 分组过渡 + Lazy item 的 animateItem 定位动画。
 */
@Composable
internal fun HistoryScreen(
    state: HistoryUiState,
    onAction: (HistoryAction) -> Unit
) {
    val c = MiuixTheme.colorScheme
    val listState = rememberTopScrollListState()
    LazyColumn(
        Modifier.fillMaxSize().pullRebound(),
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp)
    ) {
        item(key = "filters") {
            HistoryFilterBar(
                state.filter, state.group, state.dark,
                onFilter = { onAction(HistoryAction.SetFilter(it)) },
                onGroup = { onAction(HistoryAction.SetGroup(it)) }
            )
        }
        if (state.groups.isEmpty()) {
            item(key = "empty") {
                Column(
                    Modifier.fillMaxWidth().padding(top = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    PaceGlyphMatrix(
                        PaceMatrixGlyph.Clock, Modifier.size(56.dp),
                        tint = c.onBackgroundVariant, wakeKey = "history-empty"
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.height(12.dp))
                    Text("暂无训练记录", color = c.onBackgroundVariant, style = PaceT.Body15)
                }
            }
        } else {
            items(state.groups.size, key = { idx -> state.groups[idx].label }) { idx ->
                val group = state.groups[idx]
                AnimatedContent(
                    targetState = HistoryGroupView(group.label, group.acts, state.group, state.filter),
                    modifier = Modifier.animateItem(),
                    transitionSpec = {
                        (listContentEnter() togetherWith listContentExit()) using SizeTransform(clip = false)
                    },
                    label = "history group"
                ) { view ->
                    HistoryGroupBlock(
                        view.label, view.acts, view.group, view.filter, state.dark
                    ) { act -> onAction(HistoryAction.OpenActivity(act)) }
                }
            }
            item(key = "footer") {
                AnimatedContent(
                    targetState = state.filteredCount,
                    transitionSpec = {
                        (androidx.compose.animation.fadeIn(
                            tween(180, easing = MotionSpec.Ease)
                        ) togetherWith androidx.compose.animation.fadeOut(
                            tween(100, easing = MotionSpec.Ease)
                        )) using SizeTransform(clip = false)
                    },
                    label = "history count"
                ) { count ->
                    Text(
                        "共 $count 条记录 · 点击任一条查看心率、配速、路线与分段详情",
                        color = c.onBackgroundVariant, style = PaceT.Meta
                    )
                }
            }
        }
    }
}

private data class HistoryGroupView(
    val label: String,
    val acts: List<JSONObject>,
    val group: String,
    val filter: String
)
