package com.pace.elite.v2.feature.template

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pace.elite.TemplatePlan
import com.pace.elite.v2.data.SecondaryStateRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class TemplateUiState(
    val dark: Boolean,
    val e1: String, val e2: String, val longMin: String, val z3: String,
    val reps: String, val work: String, val rest: String,
    val pulsesReps: String, val pulsesWork: String, val pulsesRest: String,
    val saved: Boolean
)

internal sealed interface TemplateAction {
    data class E1(val value: String) : TemplateAction
    data class E2(val value: String) : TemplateAction
    data class LongMin(val value: String) : TemplateAction
    data class Z3(val value: String) : TemplateAction
    data class Reps(val value: String) : TemplateAction
    data class Work(val value: String) : TemplateAction
    data class Rest(val value: String) : TemplateAction
    data class PulsesReps(val value: String) : TemplateAction
    data class PulsesWork(val value: String) : TemplateAction
    data class PulsesRest(val value: String) : TemplateAction
    data object Save : TemplateAction
    data object ResetDefaults : TemplateAction
}

internal class TemplateViewModel(
    private val repository: SecondaryStateRepository,
    initialDark: Boolean
) : ViewModel() {
    private var dark = initialDark
    private val base = repository.template()
    private var state = TemplateUiState(
        dark = dark,
        e1 = base.e1Min.toString(), e2 = base.e2Min.toString(), longMin = base.longMin.toString(), z3 = base.z3Min.toString(),
        reps = base.reps.toString(), work = base.workMin.toString(), rest = base.restMin.toString(),
        pulsesReps = base.pulsesReps.toString(), pulsesWork = base.pulsesWorkMin.toString(), pulsesRest = base.pulsesRestMin.toString(),
        saved = false
    )
    private val _uiState = MutableStateFlow(state)
    val uiState: StateFlow<TemplateUiState> = _uiState.asStateFlow()
    private val _saved = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val savedEvents: SharedFlow<Unit> = _saved.asSharedFlow()

    fun setDark(value: Boolean) {
        if (value == dark) return
        dark = value
        state = state.copy(dark = value)
        _uiState.value = state
    }

    fun onAction(action: TemplateAction) {
        state = when (action) {
            is TemplateAction.E1 -> state.copy(e1 = action.value, saved = false)
            is TemplateAction.E2 -> state.copy(e2 = action.value, saved = false)
            is TemplateAction.LongMin -> state.copy(longMin = action.value, saved = false)
            is TemplateAction.Z3 -> state.copy(z3 = action.value, saved = false)
            is TemplateAction.Reps -> state.copy(reps = action.value, saved = false)
            is TemplateAction.Work -> state.copy(work = action.value, saved = false)
            is TemplateAction.Rest -> state.copy(rest = action.value, saved = false)
            is TemplateAction.PulsesReps -> state.copy(pulsesReps = action.value, saved = false)
            is TemplateAction.PulsesWork -> state.copy(pulsesWork = action.value, saved = false)
            is TemplateAction.PulsesRest -> state.copy(pulsesRest = action.value, saved = false)
            TemplateAction.Save -> {
                repository.saveTemplate(composePlan(repository.template()))
                _saved.tryEmit(Unit)
                state.copy(saved = true)
            }
            TemplateAction.ResetDefaults -> {
                val d = TemplatePlan()
                val next = state.copy(
                    e1 = d.e1Min.toString(), e2 = d.e2Min.toString(), longMin = d.longMin.toString(), z3 = d.z3Min.toString(),
                    reps = d.reps.toString(), work = d.workMin.toString(), rest = d.restMin.toString(),
                    pulsesReps = d.pulsesReps.toString(), pulsesWork = d.pulsesWorkMin.toString(), pulsesRest = d.pulsesRestMin.toString(),
                    saved = true
                )
                repository.saveTemplate(d)
                _saved.tryEmit(Unit)
                next
            }
        }
        _uiState.value = state
    }

    private fun composePlan(fallback: TemplatePlan): TemplatePlan = TemplatePlan(
        e1Min = state.e1.toIntOrNull() ?: fallback.e1Min,
        e2Min = state.e2.toIntOrNull() ?: fallback.e2Min,
        longMin = state.longMin.toIntOrNull() ?: fallback.longMin,
        z3Min = state.z3.toIntOrNull() ?: fallback.z3Min,
        reps = state.reps.toIntOrNull() ?: fallback.reps,
        workMin = state.work.toIntOrNull() ?: fallback.workMin,
        restMin = state.rest.toIntOrNull() ?: fallback.restMin,
        pulsesReps = (state.pulsesReps.toIntOrNull() ?: fallback.pulsesReps).coerceIn(3, 30),
        pulsesWorkMin = (state.pulsesWork.toIntOrNull() ?: fallback.pulsesWorkMin).coerceIn(1, 5),
        pulsesRestMin = (state.pulsesRest.toIntOrNull() ?: fallback.pulsesRestMin).coerceIn(1, 5)
    )

    companion object {
        fun factory(repository: SecondaryStateRepository, initialDark: Boolean) = viewModelFactory {
            initializer { TemplateViewModel(repository, initialDark) }
        }
    }
}

@Composable
internal fun TemplateRoute(
    repository: SecondaryStateRepository,
    dark: Boolean,
    onSaved: () -> Unit
) {
    val factory = remember(repository, dark) { TemplateViewModel.factory(repository, dark) }
    val model: TemplateViewModel = viewModel(factory = factory)
    LaunchedEffect(dark) { model.setDark(dark) }
    LaunchedEffect(model) { model.savedEvents.collect { onSaved() } }
    val state by model.uiState.collectAsStateWithLifecycle()
    TemplateScreen(state, onAction = { model.onAction(it) })
}
