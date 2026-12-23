package com.pace.elite

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Both manual and automatic planning use one in-flight request. A newer recovery/sync event wins. */
internal class CoachPlanRunner(private val store: PaceStore, private val scope: CoroutineScope) {
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf("")
        private set
    private var pending = false
    private var reassess = false

    fun start(manual: Boolean, initialize: Boolean, notify: (String) -> Unit) {
        val ai = store.data.optJSONObject("ai") ?: return
        if (store.aiKey().isBlank() || (!manual && !ai.optBoolean("autoAdjust", false))) return
        reassess = reassess || initialize
        if (busy) {
            pending = true
            return
        }
        busy = true
        message = ""
        scope.launch {
            try {
                var explicit = manual
                do {
                    pending = false
                    val snapshot = store.data
                    val config = snapshot.optJSONObject("ai") ?: break
                    if (!explicit && !config.optBoolean("autoAdjust", false)) break
                    val key = store.aiKey()
                    if (key.isBlank()) break
                    val date = LocalDate.now().toString()
                    val profile = store.profile()
                    val remaining = profile.planDates()?.workoutDaysFrom(date) ?: 0
                    if (remaining == 0) {
                        reassess = false
                        if (explicit) message = profile.dateNotice(date, snapshot).dynDetail
                        break
                    }
                    val template = store.template()
                    val init = reassess || CoachKnowledge.needsAssessment(snapshot.optJSONObject("coach"), date)
                    reassess = false
                    explicit = false
                    if (!init && (store.done(date) || store.override(date).isNotBlank())) {
                        message = "今日已完成或有手动安排，保留原课表。"
                        break
                    }
                    try {
                        val response = withContext(Dispatchers.IO) {
                            val prompt = if (init) CoachKnowledge.modelInitPrompt(snapshot, profile, template, date)
                                else CoachKnowledge.adjustPrompt(snapshot, profile, template, date)
                            val url = config.optString("baseUrl", "").trim().trimEnd('/') + "/chat/completions"
                            CoachKnowledge.requestPlan(date, init, prompt, if (init) remaining else 1) {
                                GarminService.postChatPublic(url, key, config.optString("model").trim(), CoachKnowledge.systemPrompt(), it)
                            }
                        }
                        if (pending) {
                            reassess = reassess || init
                            continue
                        }
                        message = when {
                            date != LocalDate.now().toString() || snapshot !== store.data -> "日期或资料已变，未采用旧回复，保留当前课表。"
                            response == null -> "AI 两次回复均未通过课表校验，已保留原计划。"
                            else -> {
                                var built: JSONObject? = null
                                store.mutate { st ->
                                    built = CoachPlanCodec.buildSuggestion(st, profile, template, response)
                                    if (built != null) st.put("dayPlanSuggestions", built)
                                }
                                if (built == null) "课表超出本期训练日期，未生成建议。"
                                else "AI 建议已生成，请在 AI 教练配置页确认应用。"
                            }
                        }
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (e: Exception) {
                        message = "AI 调整失败，已保留原计划。" + coachError(e)
                    }
                } while (pending)
                if (message.isNotBlank()) notify(message)
            } finally {
                busy = false
                pending = false
                reassess = false
            }
        }
    }
}

internal fun coachError(error: Exception) = when {
    error is java.net.SocketTimeoutException -> "请求超时，请稍后再试。"
    error.message == "HTTP 401" || error.message == "HTTP 403" -> "请检查 API Key 和模型权限。"
    error.message == "HTTP 402" -> "请检查账户余额。"
    error.message == "HTTP 429" -> "请求受限，请稍后再试或检查配额。"
    error.message == "HTTPS required" -> "请填写有效的 HTTPS 接入地址。"
    else -> "请检查网络、模型及接入配置。"
}
