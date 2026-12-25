package com.pace.elite.v2.feature.coach

import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.pace.elite.CoachChatMessage
import com.pace.elite.CoachKnowledge
import com.pace.elite.CoachResearch
import com.pace.elite.PlanEngine
import com.pace.elite.ResearchSource
import com.pace.elite.ThinkLevel
import com.pace.elite.TrainingSafety
import com.pace.elite.asksForRacePrediction
import com.pace.elite.baseDesc
import com.pace.elite.dateNotice
import com.pace.elite.dayForDate
import com.pace.elite.garminPredictionReply
import com.pace.elite.indexForDate
import com.pace.elite.planDates
import com.pace.elite.v2.data.CoachStateRepository
import com.pace.elite.v4MergedHealth
import com.pace.elite.v4TrainingSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

internal class CoachViewModel(
    private val repository: CoachStateRepository,
    initialRuntime: CoachRuntime
) : ViewModel() {
    private var runtime: CoachRuntime = initialRuntime
    private var chatOpen: Boolean = false
    private var input: String = ""
    private var thinkLevel: ThinkLevel = ThinkLevel.of(
        repository.state.optJSONObject("ai")?.optString("thinkLevel", "mid") ?: "mid"
    )
    private var webSearch: Boolean =
        repository.state.optJSONObject("ai")?.optBoolean("webSearch", true) ?: true

    private val _uiState = MutableStateFlow(buildState())
    val uiState: StateFlow<CoachUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            snapshotFlow { repository.state }.collect { refresh() }
        }
        viewModelScope.launch {
            snapshotFlow { repository.chatState() }.collect { refresh() }
        }
    }

    fun setRuntime(next: CoachRuntime) {
        if (next == runtime) return
        runtime = next
        refresh()
    }

    fun onAction(action: CoachAction) {
        when (action) {
            is CoachAction.InputChanged -> {
                input = action.value
                _uiState.value = _uiState.value.copy(input = action.value)
            }
            CoachAction.OpenChat -> {
                chatOpen = true
                _uiState.value = _uiState.value.copy(chatOpen = true)
            }
            CoachAction.CloseChat -> {
                chatOpen = false
                _uiState.value = _uiState.value.copy(chatOpen = false)
            }
            CoachAction.Send -> sendMessage()
            CoachAction.Stop -> {
                repository.cancelChat()
                refresh()
            }
            CoachAction.ClearChat -> {
                repository.clearChatLog()
                refresh()
            }
            is CoachAction.DeleteMessage -> {
                repository.deleteChatAt(action.logIndex)
                refresh()
            }
            is CoachAction.SetThinkLevel -> {
                thinkLevel = action.level
                repository.setAiPrefs(thinkLevel.key, webSearch)
                refresh()
            }
            is CoachAction.SetWebSearch -> {
                webSearch = action.enabled
                repository.setAiPrefs(thinkLevel.key, webSearch)
                refresh()
            }
            CoachAction.ApplySuggestion -> {
                repository.applyTodaySuggestion(_uiState.value.briefing.profile)
                refresh()
            }
            CoachAction.DismissSuggestion -> {
                repository.clearPlanSuggestion()
                refresh()
            }
            CoachAction.OpenAiConfig,
            CoachAction.OpenTrainingStatus,
            CoachAction.OpenRecovery,
            CoachAction.OpenTraining -> Unit // 导航由 Route 上抛给外壳。
        }
    }

    /** 与旧 V4CoachScreen.sendMessage 完全一致的编排：先做安全拦截与快捷回答，再走多轮对话。 */
    private fun sendMessage() {
        val q = input.trim()
        if (q.isBlank() || _uiState.value.sending) return
        chatOpen = true
        repository.clearChatError()
        val data = repository.state
        val config = data.optJSONObject("ai") ?: JSONObject()
        val key = repository.aiKey()
        input = ""
        refresh()

        if (key.isEmpty()) {
            repository.appendChat("user", q)
            repository.failChat("请先在 AI 教练配置中填写 DeepSeek API Key。")
            refresh()
            return
        }
        val todayIso = runtime.todayIso
        val urgent = TrainingSafety.stopAdvice(JSONObject().put("note", q)) ?:
            TrainingSafety.stopAdvice(repository.daily(todayIso))
        if (urgent != null) {
            repository.appendChat("user", q)
            repository.appendChat("coach", urgent)
            refresh()
            return
        }
        if (asksForRacePrediction(q)) {
            repository.appendChat("user", q)
            repository.appendChat("coach", garminPredictionReply(data.optJSONObject("garmin")))
            refresh()
            return
        }

        // 多轮上下文：取本轮提问之前最近的对话（最多 6 条），随请求一并发出。
        val history = CoachResearch.recentTurns(_uiState.value.messages)
        repository.appendChat("user", q)
        refresh()
        val context = CoachKnowledge.buildContext(
            data, _uiState.value.briefing.profile, repository.template(), todayIso, q
        )
        repository.sendChat(
            question = q,
            history = history,
            level = thinkLevel,
            webEnabled = webSearch,
            baseUrl = config.optString("baseUrl", "https://api.deepseek.com/v1"),
            model = config.optString("model", "deepseek-chat"),
            apiKey = key,
            context = context,
            systemPrompt = CoachKnowledge.chatSystemPrompt()
        )
        refresh()
    }

    private fun refresh() {
        _uiState.value = buildState()
    }

    private fun buildState(): CoachUiState =
        buildCoachUiState(repository, runtime, chatOpen, input, thinkLevel, webSearch)

    companion object {
        fun factory(
            repository: CoachStateRepository,
            initialRuntime: CoachRuntime
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { CoachViewModel(repository, initialRuntime) }
        }
    }
}

/** 纯映射：Coach 简报、对话与输入态全部从旧 store / runner 投影，不重写业务算法。 */
internal fun buildCoachUiState(
    repository: CoachStateRepository,
    runtime: CoachRuntime,
    chatOpen: Boolean,
    input: String,
    thinkLevel: ThinkLevel,
    webSearch: Boolean
): CoachUiState {
    val data = repository.state
    val profile = repository.profile()
    val template = repository.template()
    val todayIso = runtime.todayIso
    val weeks = PlanEngine.generateWeeks(profile, template, data)
    val today = weeks.dayForDate(todayIso) ?: profile.dateNotice(todayIso, data)
    val todayWeek = weeks.indexForDate(today.iso)
    val rec = PlanEngine.recordForDate(data, today.iso)
    val ev = if (rec != null && PlanEngine.hasMetrics(rec)) PlanEngine.evaluate(profile, rec) else null
    val garminState = data.optJSONObject("garmin") ?: JSONObject()
    val activities = garminState.optJSONArray("activities") ?: JSONArray()
    val health = garminState.optJSONArray("health") ?: JSONArray()
    val records = v4MergedHealth(data, health)
    val vo2Fallback = records
        .mapNotNull { it.optDouble("vo2", Double.NaN).takeIf { v -> v.isFinite() && v > 0 } }
        .lastOrNull()
    val training = v4TrainingSummary(garminState, activities, vo2Fallback)
    val status = today.dynStatus ?: ev?.status ?: "none"
    val aiSummary = data.optString("aiSummary", "").takeIf {
        it.isNotBlank() && !today.isNotice && today.dynStatus !in setOf("amber", "red") &&
            !today.adjustedManual && !it.contains(today.role) && !it.contains(today.workoutDescription)
    }
    val currentWeek = weeks.getOrNull(todayWeek)
    val doneDays = currentWeek?.days?.count { !it.isNotice && repository.done(it.iso) } ?: 0
    val coachDesc = when {
        status == "none" -> ""
        today.isNotice && status in setOf("amber", "red") -> today.dynReasons.joinToString("；")
        else -> today.dynDetail.ifBlank { baseDesc(ev) }
    }
    val todayDone = !today.isNotice && repository.done(today.iso)
    val weekDoneDays = currentWeek?.days
        ?.filter { !it.isNotice && repository.done(it.iso) }
        ?.map { it.iso }
        ?.toSet()
        .orEmpty()
    val buttonLabel = when {
        today.isNotice -> if (profile.planDates()?.goal?.toString().orEmpty() < today.iso) "设置目标" else "查看计划"
        todayDone -> "已完成"
        today.isRestDay -> "查看安排"
        else -> "去训练"
    }
    val messages = coachMessagesFrom(data)
    val chatState = repository.chatState()
    val suggestion = data.optJSONObject("dayPlanSuggestions")
        ?.takeIf { it.length() > 0 && it.optString("source") == "chat" }

    return CoachUiState(
        dark = runtime.dark,
        chatOpen = chatOpen,
        input = input,
        messages = messages,
        sending = chatState.sending,
        phase = chatState.phase,
        error = chatState.error,
        thinkLevel = thinkLevel,
        webSearch = webSearch,
        chatSuggestion = suggestion,
        briefing = CoachBriefingUiState(
            profile = profile,
            today = today,
            rec = rec,
            status = status,
            coachDesc = coachDesc,
            aiSummary = aiSummary,
            currentWeek = currentWeek,
            doneDays = doneDays,
            todayDone = todayDone,
            weekDoneDays = weekDoneDays,
            buttonLabel = buttonLabel,
            training = training
        )
    )
}

internal fun coachMessagesFrom(data: JSONObject): List<CoachChatMessage> {
    val arr = data.optJSONArray("aiLog") ?: JSONArray()
    return (0 until arr.length()).mapNotNull { i ->
        val o = arr.optJSONObject(i) ?: return@mapNotNull null
        val text = o.optString("text", "").trim()
        if (text.isEmpty()) null else {
            val sources = ArrayList<ResearchSource>()
            o.optJSONArray("sources")?.let { sa ->
                for (j in 0 until sa.length()) {
                    ResearchSource.fromJson(sa.optJSONObject(j))?.let { sources += it }
                }
            }
            CoachChatMessage(
                if (o.optString("role", "coach") == "user") "user" else "coach",
                text, sources, o.optString("note", ""), i
            )
        }
    }
}
