package com.pace.elite.v2.feature.dayedit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pace.elite.CoachPlanCodec
import com.pace.elite.PlanDay
import com.pace.elite.PlanEngine
import com.pace.elite.PlanItem
import com.pace.elite.Seg
import com.pace.elite.StrengthItem
import com.pace.elite.TrainingSafety
import com.pace.elite.dayForDate
import com.pace.elite.dowOf
import com.pace.elite.parseDayPlanStored
import com.pace.elite.v2.data.SecondaryStateRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDateTime

internal data class DayEditorRuntime(val iso: String, val dark: Boolean = false)
internal data class DayEditorUiState(
    val dark: Boolean,
    val iso: String,
    val title: String,
    val items: List<PlanItem>,
    val hasStored: Boolean,
    val cardioType: String,
    val issue: String?
)

internal sealed interface DayEditorAction {
    data class Title(val value: String) : DayEditorAction
    data class ApplyPreset(val type: String) : DayEditorAction
    data class ItemTitle(val index: Int, val value: String) : DayEditorAction
    data class SegMin(val item: Int, val seg: Int, val value: String) : DayEditorAction
    data class SegZone(val item: Int, val seg: Int, val zone: String) : DayEditorAction
    data class AddSeg(val item: Int) : DayEditorAction
    data class RemoveSeg(val item: Int, val seg: Int) : DayEditorAction
    data class ExerciseName(val item: Int, val exercise: Int, val value: String) : DayEditorAction
    data class ExerciseDetail(val item: Int, val exercise: Int, val value: String) : DayEditorAction
    data class AddExercise(val item: Int) : DayEditorAction
    data class RemoveExercise(val item: Int, val exercise: Int) : DayEditorAction
    data class RemoveItem(val index: Int) : DayEditorAction
    data object AddCardio : DayEditorAction
    data object AddStrength : DayEditorAction
    data class Note(val item: Int, val value: String) : DayEditorAction
    data object Save : DayEditorAction
    data object RestoreDefault : DayEditorAction
}

private data class EditorInitial(val title: String, val items: List<PlanItem>)

internal class DayEditorViewModel(
    private val repository: SecondaryStateRepository,
    initialRuntime: DayEditorRuntime
) : ViewModel() {
    private var runtime = initialRuntime
    private var title: String
    private var items: List<PlanItem>
    private var problem: String? = null
    private var hasStored: Boolean

    private val _uiState: MutableStateFlow<DayEditorUiState>
    val uiState: StateFlow<DayEditorUiState>
    private val _done = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val doneEvents: SharedFlow<String> = _done.asSharedFlow()

    init {
        val initial = editorInitial(initialRuntime.iso)
        title = initial.title
        items = initial.items
        hasStored = repository.dayPlan(initialRuntime.iso) != null || repository.overrideValue(initialRuntime.iso).isNotBlank()
        _uiState = MutableStateFlow(buildState())
        uiState = _uiState.asStateFlow()
    }

    fun setRuntime(next: DayEditorRuntime) {
        if (next == runtime) return
        val isoChanged = next.iso != runtime.iso
        runtime = next
        if (isoChanged) {
            val initial = editorInitial(next.iso)
            title = initial.title
            items = initial.items
            problem = null
            hasStored = repository.dayPlan(next.iso) != null || repository.overrideValue(next.iso).isNotBlank()
        }
        refresh()
    }

    fun onAction(action: DayEditorAction) {
        when (action) {
            is DayEditorAction.Title -> { title = action.value; problem = null }
            is DayEditorAction.ApplyPreset -> applyPreset(action.type)
            is DayEditorAction.ItemTitle -> updateItem(action.index) {
                it.copy(title = action.value, short = it.short.ifBlank { action.value.take(16) })
            }
            is DayEditorAction.SegMin -> action.value.toIntOrNull()?.let { m ->
                updateSeg(action.item, action.seg) { it.copy(min = m) }
            }
            is DayEditorAction.SegZone -> updateSeg(action.item, action.seg) { it.copy(zone = action.zone) }
            is DayEditorAction.AddSeg -> updateItem(action.item) { p ->
                val elliptical = p.type == "elliptical"
                p.copy(segs = p.segs + Seg(
                    "分段 ${p.segs.size + 1}", 5,
                    if (elliptical) "1" else "–", if (elliptical) "4" else "–",
                    if (elliptical) "80" else "–", "e1"
                ))
            }
            is DayEditorAction.RemoveSeg -> updateItem(action.item) {
                it.copy(segs = it.segs.filterIndexed { k, _ -> k != action.seg })
            }
            is DayEditorAction.ExerciseName -> updateExercise(action.item, action.exercise) {
                it.copy(name = action.value)
            }
            is DayEditorAction.ExerciseDetail -> updateExercise(action.item, action.exercise) {
                it.copy(detail = action.value)
            }
            is DayEditorAction.AddExercise -> updateItem(action.item) {
                it.copy(list = it.list + StrengthItem("", "3×10"))
            }
            is DayEditorAction.RemoveExercise -> updateItem(action.item) {
                it.copy(list = it.list.filterIndexed { k, _ -> k != action.exercise })
            }
            is DayEditorAction.RemoveItem -> {
                items = items.filterIndexed { k, _ -> k != action.index }
                problem = null
            }
            DayEditorAction.AddCardio -> {
                val kind = cardioType()
                items = items.filterNot { it.type == "rest" } + PlanItem(
                    kind, "有氧", "有氧训练",
                    segs = listOf(Seg(
                        "主段", 20,
                        if (kind == "elliptical") "1" else "–",
                        if (kind == "elliptical") "4" else "–",
                        if (kind == "elliptical") "80" else "–", "e1"
                    ))
                )
                problem = null
            }
            DayEditorAction.AddStrength -> {
                items = items.filterNot { it.type == "rest" } + PlanItem(
                    "strength", "力量", "力量训练",
                    list = listOf(StrengthItem("动作 1", "3×10"))
                )
                problem = null
            }
            is DayEditorAction.Note -> updateItem(action.item) { it.copy(note = action.value) }
            DayEditorAction.Save -> save()
            DayEditorAction.RestoreDefault -> {
                repository.clearDayPlan(runtime.iso)
                _done.tryEmit("已还原为默认课表")
            }
        }
        refresh()
    }

    private fun applyPreset(type: String) {
        val profile = repository.profile()
        val template = repository.template()
        val preset = PlanEngine.presetDay(profile, template, type, runtime.iso)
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

    private fun updateItem(index: Int, change: (PlanItem) -> PlanItem) {
        items = items.mapIndexed { i, item -> if (i == index) change(item) else item }
        problem = null
    }

    private fun updateSeg(itemIndex: Int, segIndex: Int, change: (Seg) -> Seg) =
        updateItem(itemIndex) { item ->
            item.copy(segs = item.segs.mapIndexed { k, s -> if (k == segIndex) change(s) else s })
        }

    private fun updateExercise(itemIndex: Int, exIndex: Int, change: (StrengthItem) -> StrengthItem) =
        updateItem(itemIndex) { item ->
            item.copy(list = item.list.mapIndexed { k, e -> if (k == exIndex) change(e) else e })
        }

    private fun save() {
        val issue = validateDayEditor(title, items)
        if (issue != null) {
            problem = issue
            return
        }
        val clean = items.map { it.copy(title = it.title.trim(), note = it.note.trim()) }
        val tone = when {
            clean.all { it.type == "rest" } -> "rest"
            clean.any { it.type == "test" } -> "test"
            clean.any { item -> item.segs.any { it.zone in setOf("z3", "z4", "z5") } } -> "hard"
            else -> "low"
        }
        val day = PlanDay(runtime.iso, dowOf(runtime.iso), title.trim().take(32), tone, clean, clean, origin = "user")
        val json = CoachPlanCodec.encodeDay(day).put("origin", "user").put("updatedAt", LocalDateTime.now().toString())
        repository.putDayPlan(runtime.iso, json)
        _done.tryEmit("已保存当天训练安排")
    }

    private fun editorInitial(iso: String): EditorInitial {
        val stored = repository.dayPlan(iso)?.let { parseDayPlanStored(iso, it) }
        if (stored != null) return EditorInitial(stored.calendarTitle, stored.items)
        val generated = PlanEngine.generateWeeks(repository.profile(), repository.template(), repository.state).dayForDate(iso)
        if (generated != null && !generated.isNotice) return EditorInitial(generated.calendarTitle, generated.items)
        return EditorInitial("训练", emptyList())
    }

    private fun cardioType(): String =
        if (repository.profile().mode == "elliptical" || TrainingSafety.inRehab(repository.profile())) "elliptical"
        else "running"

    private fun refresh() {
        _uiState.value = buildState()
    }

    private fun buildState(): DayEditorUiState = DayEditorUiState(
        dark = runtime.dark,
        iso = runtime.iso,
        title = title,
        items = items,
        hasStored = hasStored,
        cardioType = cardioType(),
        issue = problem ?: validateDayEditor(title, items)
    )

    companion object {
        fun factory(repository: SecondaryStateRepository, initial: DayEditorRuntime) = viewModelFactory {
            initializer { DayEditorViewModel(repository, initial) }
        }
    }
}

@Composable
internal fun DayEditorRoute(
    repository: SecondaryStateRepository,
    runtime: DayEditorRuntime,
    onDone: (String) -> Unit
) {
    val factory = remember(repository) { DayEditorViewModel.factory(repository, runtime) }
    val model: DayEditorViewModel = viewModel(factory = factory)
    LaunchedEffect(runtime) { model.setRuntime(runtime) }
    LaunchedEffect(model) { model.doneEvents.collect { onDone(it) } }
    val state by model.uiState.collectAsStateWithLifecycle()
    DayEditorScreen(state, onAction = { model.onAction(it) })
}


internal fun validateDayEditor(title: String, items: List<PlanItem>): String? {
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
