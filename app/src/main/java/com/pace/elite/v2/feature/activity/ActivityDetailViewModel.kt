package com.pace.elite.v2.feature.activity

import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pace.elite.ActivityDetailLoader
import com.pace.elite.ActivityDetailState
import com.pace.elite.ActivitySeries
import com.pace.elite.StrengthReport
import com.pace.elite.detailMetric
import com.pace.elite.strengthReport
import com.pace.elite.v2.data.ActivityStateRepository
import com.pace.elite.v4ActivityCat
import com.pace.elite.v4DetailKpis
import com.pace.elite.v4TimeClock
import com.pace.elite.v4Zones
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

internal class ActivityDetailViewModel(
    private val repository: ActivityStateRepository,
    initialRuntime: ActivityDetailRuntime
) : ViewModel() {
    private var runtime: ActivityDetailRuntime = initialRuntime
    private var summary: JSONObject = resolveSummary(initialRuntime.activityId, initialRuntime.summary)
    private var loadedId: String = summary.optString("id", initialRuntime.activityId)
    private var detailState: ActivityDetailState = ActivityDetailState(summary, loading = true)
    private var loadedConnection: Boolean? = null
    private var lastConnected: Boolean = currentConnected()
    private var strength: StrengthReport? = null
    private var strengthKey: String? = null
    private var loadJob: Job? = null
    private var strengthJob: Job? = null
    private val loader = ActivityDetailLoader(
        repository::cachedActivityDetail,
        repository::fetchActivityDetail,
        repository::saveActivityDetail
    )

    private val _uiState = MutableStateFlow(buildState())
    val uiState: StateFlow<ActivityDetailUiState> = _uiState.asStateFlow()

    init {
        loadInternal(force = false, connected = lastConnected)
        viewModelScope.launch {
            snapshotFlow { repository.state }.collect { onStoreChanged() }
        }
    }

    fun setRuntime(next: ActivityDetailRuntime) {
        if (next == runtime) return
        val idChanged = next.activityId != runtime.activityId
        runtime = next
        if (idChanged) {
            loadJob?.cancel()
            strengthJob?.cancel()
            summary = resolveSummary(next.activityId, next.summary)
            loadedId = summary.optString("id", next.activityId)
            detailState = ActivityDetailState(summary, loading = true)
            loadedConnection = null
            strength = null
            strengthKey = null
            lastConnected = currentConnected()
            refresh()
            loadInternal(force = false, connected = lastConnected)
        } else {
            if (summary.length() <= 2 && next.summary != null && next.summary.optString("id", "") == next.activityId) {
                summary = next.summary
            }
            refresh()
        }
    }

    fun onAction(action: ActivityDetailAction) {
        when (action) {
            ActivityDetailAction.Refresh -> {
                val connected = currentConnected()
                lastConnected = connected
                loadInternal(force = true, connected = connected)
            }
        }
    }

    private fun onStoreChanged() {
        val connected = currentConnected()
        refresh()
        if (connected != lastConnected) {
            lastConnected = connected
            loadInternal(force = false, connected = connected)
        }
    }

    private fun currentConnected(): Boolean =
        repository.state.optJSONObject("garmin")?.optBoolean("connected", false) == true

    private fun resolveSummary(id: String, hint: JSONObject?): JSONObject {
        if (hint != null && hint.optString("id", "") == id) return hint
        val activities = repository.state.optJSONObject("garmin")?.optJSONArray("activities") ?: JSONArray()
        for (i in 0 until activities.length()) {
            val act = activities.optJSONObject(i) ?: continue
            if (act.optString("id", "") == id) return act
        }
        return hint ?: JSONObject().put("id", id)
    }

    private fun loadInternal(force: Boolean, connected: Boolean) {
        if (!force && !detailState.loading && loadedConnection == connected) return
        val summarySnapshot = summary
        val id = summarySnapshot.optString("id", runtime.activityId)
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            loader.load(summarySnapshot, connected, force) { published ->
                if (loadedId == id) {
                    detailState = published
                    loadedConnection = connected
                    updateStrength(published.detail)
                    refresh()
                }
            }
        }
    }

    private fun updateStrength(detail: JSONObject) {
        val sets = detail.optJSONArray("exerciseSets") ?: JSONArray()
        val key = if (sets.length() > 0) sets.toString() else null
        if (key == strengthKey) return
        strengthKey = key
        strength = null
        strengthJob?.cancel()
        if (key != null) {
            strengthJob = viewModelScope.launch {
                val report = withContext(Dispatchers.Default) { strengthReport(sets) }
                if (strengthKey == key) {
                    strength = report
                    refresh()
                }
            }
        }
    }

    private fun refresh() {
        _uiState.value = buildState()
    }

    private fun buildState(): ActivityDetailUiState =
        buildActivityDetailUiState(detailState, currentConnected(), runtime.dark, repository.profile().lthr, strength)

    companion object {
        fun factory(
            repository: ActivityStateRepository,
            initialRuntime: ActivityDetailRuntime
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { ActivityDetailViewModel(repository, initialRuntime) }
        }
    }
}

internal fun buildActivityDetailUiState(
    frame: ActivityDetailState,
    connected: Boolean,
    dark: Boolean,
    lthr: Int,
    strength: StrengthReport?
): ActivityDetailUiState {
    val d = frame.detail
    val act = d.optJSONObject("activity") ?: d
    val cat = v4ActivityCat(act)
    val samples = d.optJSONArray("samples") ?: JSONArray()
    val route = d.optJSONArray("route") ?: JSONArray()
    val splits = d.optJSONArray("splits") ?: JSONArray()
    val series = ActivitySeries(samples)
    val zones = v4Zones(d, series, lthr)
    val labels = if (!series.timed || series.seconds.size < 2) emptyList() else {
        val start = series.seconds.first()
        val end = series.seconds.last()
        listOf(start, (start + end) / 2, end).map { v4TimeClock(it) }
    }
    val hrRange = series.heartRate.bounds
    val paceRange = series.pace.bounds
    val cadenceRange = series.cadence.bounds
    val isRun = cat == "run" || cat == "treadmill"
    val isElliptical = cat == "elliptical"
    val hasLapCadence = (isElliptical || isRun) && (0 until splits.length()).any {
        (splits.optJSONObject(it)?.detailMetric("cadence") ?: 0.0) > 0.0
    }
    val kpis = v4DetailKpis(act)
    val hasPerformanceDetail = hrRange != null || zones.isNotEmpty() ||
        (isRun && paceRange != null) || cadenceRange != null
    val hasContext = route.length() >= 2 || splits.length() > 0 ||
        (strength != null && strength.count > 0)
    return ActivityDetailUiState(
        dark = dark,
        connected = connected,
        loading = frame.loading,
        notice = frame.notice,
        failed = frame.failed,
        activity = act,
        category = cat,
        route = route,
        splits = splits,
        isRun = isRun,
        isElliptical = isElliptical,
        hasLapCadence = hasLapCadence,
        kpis = kpis,
        series = series,
        labels = labels,
        zones = zones,
        hrRange = hrRange,
        paceRange = paceRange,
        cadenceRange = cadenceRange,
        strength = strength,
        hasPerformanceDetail = hasPerformanceDetail,
        hasContext = hasContext
    )

}
