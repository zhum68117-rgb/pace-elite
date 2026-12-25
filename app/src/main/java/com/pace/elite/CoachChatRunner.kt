package com.pace.elite

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * 教练对话请求的状态持有者：挂在 PaceApp 的应用级 scope 上。
 * 切 Tab / 离开教练页时请求继续跑，答案与错误都落回 store，回到页面即可看到；
 * 不再因为页面被回收而取消请求、丢掉已发出的提问回复。
 */
internal class CoachChatRunner(private val store: PaceStore, private val scope: CoroutineScope) {
    var sending by mutableStateOf(false)
        private set
    var phase by mutableStateOf("")
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun clearError() { error = null }
    fun fail(message: String) { error = message }

    fun appendLog(
        role: String,
        text: String,
        sources: List<ResearchSource> = emptyList(),
        note: String = "",
        ops: JSONArray? = null
    ) {
        val today = LocalDate.now().toString()
        store.mutate { st ->
            if (role == "coach") {
                if (ops != null) CoachMemory.apply(st, ops, today)
                CoachMemory.decay(st, today)
            }
            val arr = st.optJSONArray("aiLog") ?: JSONArray().also { st.put("aiLog", it) }
            val row = JSONObject().put("role", role).put("text", text)
            if (sources.isNotEmpty()) row.put("sources", JSONArray().apply { sources.forEach { put(it.toJson()) } })
            if (note.isNotBlank()) row.put("note", note)
            arr.put(row)
            trimLog(arr)
        }
    }

    /** 清空全部对话记录（信念账本不受影响）。 */
    fun clearLog() {
        store.mutate { st -> st.put("aiLog", JSONArray()) }
    }

    /** 删除 aiLog 中指定下标的单条记录。 */
    fun deleteLogAt(index: Int) {
        store.mutate { st ->
            val arr = st.optJSONArray("aiLog") ?: return@mutate
            if (index in 0 until arr.length()) arr.remove(index)
        }
    }

    companion object {
        const val MAX_LOG = 120

        /** 超出上限时从最旧开始丢，并保持“用户 → 教练”成对，不留下孤立的教练回复。 */
        fun trimLog(arr: JSONArray) {
            while (arr.length() > MAX_LOG) {
                val firstRole = arr.optJSONObject(0)?.optString("role", "")
                arr.remove(0)
                if (firstRole == "user" && arr.length() > 0 && arr.optJSONObject(0)?.optString("role") == "coach") arr.remove(0)
            }
        }
    }

    private var token = 0
    private var job: Job? = null

    /** 停止生成：取消协程并断开当前聊天连接；结果丢弃，不写错误提示。 */
    fun cancel() {
        if (!sending) return
        token++
        job?.cancel()
        job = null
        GarminService.cancelActiveChat()
        sending = false
        phase = ""
    }

    fun send(
        question: String,
        history: List<CoachTurn>,
        level: ThinkLevel,
        webEnabled: Boolean,
        baseUrl: String,
        model: String,
        apiKey: String,
        context: String,
        systemPrompt: String
    ) {
        if (sending) return
        sending = true
        error = null
        phase = if (webEnabled) "正在检索文献…" else "正在思考…"
        val myToken = ++token
        val base = baseUrl.trimEnd('/')
        job = scope.launch {
            try {
                val outcome = withContext(Dispatchers.IO) {
                    val longMem = CoachLongMemory.activeSummary(store.data)
                    val effectiveSystem = systemPrompt + "\n" + CoachLongMemory.rules + "\n" + CoachActionCenter.rules +
                        if (longMem.isBlank()) "" else "\n【已记住的长期信息】\n$longMem"
                    CoachResearch.run(
                        question = question, level = level, webEnabled = webEnabled,
                        context = context, systemPrompt = effectiveSystem, history = history,
                        chat = { sp, hist, up ->
                            val rawChat: (String, List<CoachTurn>, String) -> String = { system, turns, prompt ->
                                val arr = JSONArray()
                                turns.forEach { arr.put(it.toJson()) }
                                GarminService.postChatWithHistory("$base/chat/completions", apiKey, model, system, arr, prompt)
                            }
                            if (up.contains("【用户问题】")) {
                                CoachTools.runWithTools(
                                    rawChat = rawChat,
                                    systemPrompt = sp,
                                    history = hist,
                                    userPrompt = up,
                                    store = store,
                                    onStatus = { s -> scope.launch { if (myToken == token) phase = s } }
                                )
                            } else rawChat(sp, hist, up)
                        },
                        transport = { url, timeoutMs -> WebLit.httpGet(url, timeoutMs) },
                        cacheGet = { k -> store.webCacheGet(k) },
                        cachePut = { k, v -> store.webCachePut(k, v) },
                        onStatus = { s -> scope.launch { if (myToken == token) phase = s } }
                    )
                }
                if (myToken != token) return@launch
                val (noMemory, ops) = CoachMemory.split(outcome.answer)
                val (noLong, longOps) = CoachLongMemory.split(noMemory)
                val (noAction, actionJson) = CoachActionCenter.split(noLong)
                val (clean, planJson) = CoachChatPlan.split(noAction)
                val todayIso = LocalDate.now().toString()
                if (longOps != null) {
                    store.mutate { st -> CoachLongMemory.apply(st, longOps, todayIso) }
                }
                val profile = store.profile()
                val template = store.template()
                var proposed = false
                if (actionJson != null) {
                    store.mutate { st ->
                        CoachActionCenter.buildProposal(st, profile, template, actionJson)
                            ?.let { st.put("dayPlanSuggestions", it); proposed = true }
                    }
                }
                if (!proposed && planJson != null) {
                    val iso = LocalDate.now().toString()
                    store.mutate { st ->
                        CoachPlanCodec.buildChatSuggestion(st, profile, template, iso, planJson, clean.take(120))
                            ?.let { st.put("dayPlanSuggestions", it) }
                    }
                }
                appendLog("coach", clean, outcome.sources, outcome.note, ops)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: Exception) {
                if (myToken == token) error = "AI 调用失败。" + coachError(e)
            } finally {
                if (myToken == token) {
                    sending = false
                    phase = ""
                    job = null
                }
            }
        }
    }
}
