package com.pace.elite.v2.feature.ai

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pace.elite.CoachLongMemory
import com.pace.elite.EditorChipRow
import com.pace.elite.PaceDotGlyph
import com.pace.elite.PaceFormField
import com.pace.elite.PaceFormNote
import com.pace.elite.PaceHairline
import com.pace.elite.PaceN
import com.pace.elite.PaceSectionHeader
import com.pace.elite.PaceT
import com.pace.elite.PaceTextAction
import com.pace.elite.V4Button
import com.pace.elite.pullRebound
import com.pace.elite.v2.data.SecondaryStateRepository
import com.pace.elite.v2.motion.MotionSpec
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal data class CoachMemoryUiState(
    val dark: Boolean,
    val memories: List<JSONObject>,
    val draftText: String,
    val draftKind: String,
    val confidence: Int,
    val editingId: String?
)

internal sealed interface CoachMemoryAction {
    data class TextChanged(val value: String) : CoachMemoryAction
    data class KindChanged(val kind: String) : CoachMemoryAction
    data class Edit(val id: String) : CoachMemoryAction
    data class Delete(val id: String) : CoachMemoryAction
    data object Save : CoachMemoryAction
    data object Cancel : CoachMemoryAction
}

internal class CoachMemoryViewModel(
    private val repository: SecondaryStateRepository,
    initialDark: Boolean
) : ViewModel() {
    private var dark = initialDark
    private var draftText = ""
    private var draftKind = "preference"
    private var confidence = 80
    private var editingId: String? = null
    private var memories: List<JSONObject> = repository.aiMemories()

    private val _uiState = MutableStateFlow(buildState())
    val uiState: StateFlow<CoachMemoryUiState> = _uiState.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        viewModelScope.launch { snapshotFlow { repository.state }.collect { refresh() } }
    }

    fun setDark(value: Boolean) {
        if (value == dark) return
        dark = value
        refresh()
    }

    fun onAction(action: CoachMemoryAction) {
        when (action) {
            is CoachMemoryAction.TextChanged -> draftText = action.value
            is CoachMemoryAction.KindChanged -> draftKind = action.kind
            is CoachMemoryAction.Edit -> {
                val row = memories.firstOrNull { it.optString("id") == action.id } ?: return
                editingId = action.id
                draftKind = row.optString("kind", "preference")
                draftText = row.optString("text", "")
                confidence = row.optInt("confidence", 80).coerceIn(0, 100)
            }
            is CoachMemoryAction.Delete -> {
                if (repository.deleteAiMemory(action.id)) {
                    if (editingId == action.id) clearDraft()
                    _messages.tryEmit("已删除记忆")
                }
            }
            CoachMemoryAction.Save -> {
                if (draftText.isNotBlank()) {
                    repository.saveAiMemory(editingId, draftKind, draftText, confidence)
                    _messages.tryEmit(if (editingId == null) "已添加记忆" else "已保存记忆")
                    clearDraft()
                }
            }
            CoachMemoryAction.Cancel -> clearDraft()
        }
        refresh()
    }

    private fun clearDraft() {
        editingId = null
        draftText = ""
        confidence = 80
    }

    private fun refresh() {
        memories = repository.aiMemories()
        _uiState.value = buildState()
    }

    private fun buildState(): CoachMemoryUiState = CoachMemoryUiState(
        dark = dark,
        memories = memories,
        draftText = draftText,
        draftKind = draftKind,
        confidence = confidence,
        editingId = editingId
    )

    companion object {
        fun factory(repository: SecondaryStateRepository, initialDark: Boolean) = viewModelFactory {
            initializer { CoachMemoryViewModel(repository, initialDark) }
        }
    }
}

@Composable
internal fun CoachMemoryRoute(
    repository: SecondaryStateRepository,
    dark: Boolean,
    onMessage: (String) -> Unit
) {
    val factory = remember(repository) { CoachMemoryViewModel.factory(repository, dark) }
    val model: CoachMemoryViewModel = viewModel(factory = factory)
    LaunchedEffect(dark) { model.setDark(dark) }
    LaunchedEffect(model) { model.messages.collect { onMessage(it) } }
    val state by model.uiState.collectAsStateWithLifecycle()
    val onAction: (CoachMemoryAction) -> Unit = { model.onAction(it) }

    val c = MiuixTheme.colorScheme
    val deleteThreshold = with(LocalDensity.current) { 88.dp.toPx() }
    LazyColumn(
        Modifier.fillMaxSize().imePadding().navigationBarsPadding().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp)
    ) {
        item(key = "intro") {
            Column(Modifier.fillMaxWidth()) {
                PaceSectionHeader("COACH MEMORY", PaceDotGlyph.Grid, state.dark, right = "${state.memories.size} 条")
                Spacer(Modifier.height(12.dp))
                Text(
                    "AI 会自动记住长期有效的伤病、偏好、可训练日、课表反应、失败原因和目标；你也可以在这里新增、修改或删除。左滑一条可快速删除。",
                    color = c.onBackgroundVariant, style = PaceT.Body15
                )
            }
        }
        item(key = "editor") {
            Column(Modifier.fillMaxWidth()) {
                PaceSectionHeader("${if (state.editingId == null) "ADD MEMORY" else "EDIT MEMORY"}", PaceDotGlyph.Star, state.dark)
                Spacer(Modifier.height(12.dp))
                EditorChipRow(
                    options = CoachLongMemory.kinds,
                    selected = state.draftKind,
                    onSelect = { onAction(CoachMemoryAction.KindChanged(it)) }
                )
                Spacer(Modifier.height(8.dp))
                PaceFormField(
                    "记忆内容", state.draftText,
                    { onAction(CoachMemoryAction.TextChanged(it)) },
                    placeholder = "例如：左膝在长课后容易不适，长课不要连续两周加量"
                )
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    V4Button(
                        if (state.editingId == null) "添加记忆" else "保存修改",
                        Modifier.weight(1f), primary = true, enabled = state.draftText.isNotBlank(),
                        dark = state.dark, dot = PaceDotGlyph.Check
                    ) { onAction(CoachMemoryAction.Save) }
                    if (state.editingId != null) {
                        Spacer(Modifier.width(10.dp))
                        PaceTextAction("取消", state.dark) { onAction(CoachMemoryAction.Cancel) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                PaceFormNote("手动记忆默认置信 80；AI 自动记忆会在每次对话后根据新信息更新。", state.dark)
            }
        }
        if (state.memories.isEmpty()) {
            item(key = "empty") {
                Text("还没有长期记忆。多和教练聊几次，或在上方手动添加。", color = c.onBackgroundVariant, style = PaceT.Body15)
            }
        } else {
            items(state.memories.size, key = { idx -> state.memories[idx].optString("id") }) { idx ->
                val m = state.memories[idx]
                val id = m.optString("id")
                AnimatedContent(
                    targetState = m.toString(),
                    transitionSpec = {
                        (fadeIn(tween(160, easing = MotionSpec.Ease)) togetherWith fadeOut(tween(100, easing = MotionSpec.Ease))) using SizeTransform(clip = false)
                    },
                    modifier = Modifier.fillMaxWidth().pointerInput(id, deleteThreshold) {
                        var total = 0f
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { change, drag -> total += drag; change.consume() },
                            onDragEnd = {
                                if (total < -deleteThreshold) onAction(CoachMemoryAction.Delete(id))
                                total = 0f
                            },
                            onDragCancel = { total = 0f }
                        )
                    },
                    label = "memory row"
                ) { raw ->
                    val row = runCatching { JSONObject(raw) }.getOrNull() ?: m
                    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                CoachLongMemory.kindLabel(row.optString("kind")),
                                color = PaceN.display(state.dark), style = PaceT.Meta, modifier = Modifier.weight(1f)
                            )
                            Text(
                                (if (row.optString("source") == "ai") "AI" else "手动") + " · ${row.optInt("confidence", 80)}%",
                                color = c.onBackgroundVariant, style = PaceT.Meta
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(row.optString("text"), color = c.onBackground, style = PaceT.Body15)
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            PaceTextAction("编辑", state.dark) { onAction(CoachMemoryAction.Edit(id)) }
                            Spacer(Modifier.width(16.dp))
                            PaceTextAction("删除", state.dark, enabled = true) { onAction(CoachMemoryAction.Delete(id)) }
                            Spacer(Modifier.weight(1f))
                            Text(row.optString("updatedAt", "").take(10), color = c.onBackgroundVariant, style = PaceT.Meta)
                        }
                        if (idx < state.memories.lastIndex) PaceHairline(state.dark)
                    }
                }
            }
        }
    }
}
