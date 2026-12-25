package com.pace.elite.v2.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.pace.elite.ActivityFileImporter
import com.pace.elite.ActivityImportResult
import com.pace.elite.CoachActionCenter
import com.pace.elite.CoachLongMemory
import com.pace.elite.CoachKnowledge
import com.pace.elite.CoachMemory
import com.pace.elite.CoachPlanRunner
import com.pace.elite.SecretStore
import com.pace.elite.CoachChatRunner
import com.pace.elite.CoachPlanCodec
import com.pace.elite.CoachTurn
import com.pace.elite.GarminService
import com.pace.elite.PaceNotify
import com.pace.elite.PaceStore
import com.pace.elite.Profile
import com.pace.elite.ResearchSource
import com.pace.elite.TemplatePlan
import com.pace.elite.ThinkLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * v2 数据层的最小接口。S1 只暴露 Home 所需能力，避免一次迁移整个数据层。
 *
 * [state] 读取的仍是旧 PaceStore 的 Compose state，因此 ViewModel 可以用
 * `snapshotFlow { repository.state }` 观察变化；写入仍交给旧 store 的既有业务方法。
 */
interface AppStateRepository {
    val state: JSONObject
    fun profile(): Profile
    fun template(): TemplatePlan
    fun daily(iso: String): JSONObject?
    fun done(iso: String): Boolean
    fun setDaily(iso: String, record: JSONObject)
    fun clearDaily(iso: String)
}

/** S2 Train 追加的能力，按垂直切片扩展，不迫使已迁移的 Home 实现无关方法。 */
interface TrainStateRepository : AppStateRepository {
    fun aiReady(): Boolean
    fun activityLink(iso: String): String
    fun setActivityLink(iso: String, activityId: String?)
    fun dayReview(iso: String): JSONObject?
    fun weekEdit(mondayIso: String): JSONObject?
    fun setWeekEdit(mondayIso: String, longDay: Int?, qualityDay: Int?, scale: Double)
    fun clearWeekEdit(mondayIso: String)
    fun clearDayPlan(iso: String)
    fun toggleDone(iso: String)
    suspend fun reviewLinkedActivity(iso: String, activityId: String): String
}

/** 过渡适配器：只做委托，不复制任何业务逻辑，后续可无痛替换为独立 data 实现。 */
class DefaultAppStateRepository(private val store: PaceStore) : TrainStateRepository {
    override val state: JSONObject get() = store.data
    override fun profile(): Profile = store.profile()
    override fun template(): TemplatePlan = store.template()
    override fun daily(iso: String): JSONObject? = store.daily(iso)
    override fun done(iso: String): Boolean = store.done(iso)
    override fun setDaily(iso: String, record: JSONObject) = store.setDaily(iso, record)
    override fun clearDaily(iso: String) = store.clearDaily(iso)

    override fun aiReady(): Boolean = store.aiKey().isNotEmpty()
    override fun activityLink(iso: String): String = store.activityLink(iso)
    override fun setActivityLink(iso: String, activityId: String?) = store.setActivityLink(iso, activityId)
    override fun dayReview(iso: String): JSONObject? = store.dayReview(iso)
    override fun weekEdit(mondayIso: String): JSONObject? = store.weekEdit(mondayIso)
    override fun setWeekEdit(mondayIso: String, longDay: Int?, qualityDay: Int?, scale: Double) =
        store.setWeekEdit(mondayIso, longDay, qualityDay, scale)
    override fun clearWeekEdit(mondayIso: String) = store.clearWeekEdit(mondayIso)
    override fun clearDayPlan(iso: String) = store.clearDayPlan(iso)
    override fun toggleDone(iso: String) = store.toggleDone(iso)
    override suspend fun reviewLinkedActivity(iso: String, activityId: String): String =
        com.pace.elite.reviewLinkedActivity(store, store.profile(), store.template(), iso, activityId)
}

/** S3 Coach 追加的能力：对话运行器与 AI 偏好仍由旧实现承载，v2 只读状态、发动作。 */
data class CoachChatRuntime(
    val sending: Boolean,
    val phase: String,
    val error: String?
)

interface CoachStateRepository : AppStateRepository {
    fun aiKey(): String
    fun setAiPrefs(thinkLevelKey: String, webSearch: Boolean)
    fun chatState(): CoachChatRuntime
    fun clearChatError()
    fun failChat(message: String)
    fun appendChat(role: String, text: String, sources: List<ResearchSource> = emptyList(), note: String = "")
    fun sendChat(
        question: String,
        history: List<CoachTurn>,
        level: ThinkLevel,
        webEnabled: Boolean,
        baseUrl: String,
        model: String,
        apiKey: String,
        context: String,
        systemPrompt: String
    )
    fun cancelChat()
    fun clearChatLog()
    fun deleteChatAt(index: Int)
    fun applyTodaySuggestion(profile: Profile)
    fun clearPlanSuggestion()
}

/** Coach 适配器：复用应用级 CoachChatRunner，请求跨 Tab 继续运行的行为保持不变。 */
internal class DefaultCoachStateRepository(
    private val store: PaceStore,
    private val runner: CoachChatRunner
) : CoachStateRepository, AppStateRepository by DefaultAppStateRepository(store) {
    override fun aiKey(): String = store.aiKey()

    override fun setAiPrefs(thinkLevelKey: String, webSearch: Boolean) {
        store.mutate { st ->
            val cfg = st.optJSONObject("ai") ?: JSONObject().also { st.put("ai", it) }
            cfg.put("thinkLevel", thinkLevelKey)
            cfg.put("webSearch", webSearch)
        }
    }

    override fun chatState(): CoachChatRuntime =
        CoachChatRuntime(sending = runner.sending, phase = runner.phase, error = runner.error)

    override fun clearChatError() = runner.clearError()
    override fun failChat(message: String) = runner.fail(message)
    override fun appendChat(role: String, text: String, sources: List<ResearchSource>, note: String) =
        runner.appendLog(role, text, sources, note)

    override fun sendChat(
        question: String,
        history: List<CoachTurn>,
        level: ThinkLevel,
        webEnabled: Boolean,
        baseUrl: String,
        model: String,
        apiKey: String,
        context: String,
        systemPrompt: String
    ) = runner.send(question, history, level, webEnabled, baseUrl, model, apiKey, context, systemPrompt)

    override fun cancelChat() = runner.cancel()
    override fun clearChatLog() = runner.clearLog()
    override fun deleteChatAt(index: Int) = runner.deleteLogAt(index)

    override fun applyTodaySuggestion(profile: Profile) {
        store.mutate { st -> CoachPlanCodec.applySuggestion(st, profile) }
    }

    override fun clearPlanSuggestion() = store.clearPlanSuggestion()
}

/** 设置页导入结果：保留旧 V4SettingsScreen 的 toast 文案判定。 */
data class SettingsImportOutcome(
    val saved: Int,
    val skipped: Int,
    val problem: String
)

/** S4 Settings 追加的能力：平台权限/文件选择仍由 Route 发起，业务写入与导入落在这里。 */
interface SettingsStateRepository : AppStateRepository {
    fun theme(): String
    fun setTheme(theme: String)
    fun aiReady(): Boolean
    fun notifyEnabled(): Boolean
    fun canPostNotifications(): Boolean
    fun applyNotify(enabled: Boolean)
    fun hapticsEnabled(): Boolean
    fun setHaptics(enabled: Boolean)
    suspend fun importActivities(uris: List<Uri>): SettingsImportOutcome
}

/** Settings 适配器：委托旧 store、通知与活动导入实现，不复制业务算法。 */
internal class DefaultSettingsStateRepository(
    private val store: PaceStore,
    private val context: Context
) : SettingsStateRepository, AppStateRepository by DefaultAppStateRepository(store) {
    override fun theme(): String = store.theme()
    override fun setTheme(theme: String) = store.setTheme(theme)
    override fun aiReady(): Boolean = store.aiKey().isNotEmpty()
    override fun notifyEnabled(): Boolean =
        store.data.optJSONObject("notify")?.optBoolean("enabled", false) == true

    override fun canPostNotifications(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    override fun applyNotify(enabled: Boolean) {
        store.mutate { st ->
            val n = st.optJSONObject("notify") ?: JSONObject().also { st.put("notify", it) }
            n.put("enabled", enabled)
        }
        if (enabled) {
            PaceNotify.ensureChannel(context)
            PaceNotify.scheduleReminder(context)
        } else {
            PaceNotify.cancelReminder(context)
            PaceNotify.cancel(context)
        }
    }

    override fun hapticsEnabled(): Boolean =
        store.data.optJSONObject("ui")?.optBoolean("haptics", true) != false

    override fun setHaptics(enabled: Boolean) {
        store.mutate { st ->
            val ui = st.optJSONObject("ui") ?: JSONObject().also { st.put("ui", it) }
            ui.put("haptics", enabled)
        }
    }

    override suspend fun importActivities(uris: List<Uri>): SettingsImportOutcome {
        val result = withContext(Dispatchers.IO) {
            try {
                ActivityFileImporter.importUris(context, uris)
            } catch (e: Exception) {
                ActivityImportResult(problem = "导入失败：" + (e.message ?: "无法读取文件"))
            }
        }
        val saved = store.addImportedActivities(result.activities)
        return SettingsImportOutcome(saved, result.skipped, result.problem)
    }
}

/** S6 ActivityDetail 使用的缓存/网络接口；ActivityDetailLoader 本身继续复用旧实现。 */
interface ActivityStateRepository : AppStateRepository {
    fun cachedActivityDetail(id: String): JSONObject?
    fun fetchActivityDetail(id: String): JSONObject
    fun saveActivityDetail(id: String, detail: JSONObject)
}

/** 过渡适配器：详情读取、佳明请求与缓存写入仍走旧 PaceStore / GarminService。 */
internal class DefaultActivityStateRepository(
    private val store: PaceStore,
    private val garmin: GarminService
) : ActivityStateRepository, AppStateRepository by DefaultAppStateRepository(store) {
    override fun cachedActivityDetail(id: String): JSONObject? = store.cachedActivityDetail(id)
    override fun fetchActivityDetail(id: String): JSONObject = garmin.performActivityDetail(id)
    override fun saveActivityDetail(id: String, detail: JSONObject) = store.saveActivityDetail(id, detail)
}

/** S7 二级页运行时：AI 规划器仍由应用级 runner 持有。 */
data class AiPlanRuntime(
    val busy: Boolean,
    val message: String
)

/** S7 其余二级页（资料/模板/AI/备份/恢复/日编辑）的过渡数据接口。 */
interface SecondaryStateRepository : AppStateRepository {
    fun saveProfile(p: Profile)
    fun saveTemplate(t: TemplatePlan)

    fun exportState(): String
    fun importState(raw: String): Boolean
    fun resetAll()
    fun latestSnapshotDay(): String?
    fun restoreLatestSnapshot(): Boolean

    fun dayPlan(iso: String): JSONObject?
    fun overrideValue(iso: String): String
    fun putDayPlan(iso: String, json: JSONObject)
    fun clearDayPlan(iso: String)

    fun aiKey(): String
    fun saveAiConfig(baseUrl: String, model: String, apiKeyPlain: String, autoAdjust: Boolean)
    fun setAiThinkLevel(key: String)
    fun setAiWebSearch(enabled: Boolean)
    fun appendAiLog(role: String, text: String)
    fun aiPlanSuggestion(): JSONObject?
    fun applyAiSuggestion(profile: Profile): String
    fun dismissAiSuggestion()
    fun aiBeliefs(): List<JSONObject>
    fun deleteAiBelief(id: String)
    fun clearAiBeliefs()
    fun setAiSummary(text: String)
    fun aiActionHistory(): List<JSONObject>
    fun undoAiAction(): String
    fun aiMemories(): List<JSONObject>
    fun saveAiMemory(id: String?, kind: String, text: String, confidence: Int): String?
    fun deleteAiMemory(id: String): Boolean
    fun localAdapt(profile: Profile, template: TemplatePlan, todayIso: String): String
    fun aiPlanState(): AiPlanRuntime
    fun startAiPlan(manual: Boolean, initialize: Boolean, notify: (String) -> Unit)
    suspend fun askAi(
        baseUrl: String,
        apiKey: String,
        model: String,
        prompt: String,
        systemPrompt: String
    ): String
}

/** S7 适配器：所有业务方法都委托旧实现，不重写算法。 */
internal class DefaultSecondaryStateRepository(
    private val store: PaceStore,
    private val planRunner: CoachPlanRunner
) : SecondaryStateRepository, AppStateRepository by DefaultAppStateRepository(store) {
    override fun saveProfile(p: Profile) = store.saveProfile(p)
    override fun saveTemplate(t: TemplatePlan) = store.saveTemplate(t)

    override fun exportState(): String = store.exportState()
    override fun importState(raw: String): Boolean = store.importState(raw)
    override fun resetAll() = store.resetAll()
    override fun latestSnapshotDay(): String? = store.latestSnapshotDay()
    override fun restoreLatestSnapshot(): Boolean = store.restoreLatestSnapshot()

    override fun dayPlan(iso: String): JSONObject? = store.dayPlan(iso)
    override fun overrideValue(iso: String): String = store.override(iso)
    override fun putDayPlan(iso: String, json: JSONObject) = store.putDayPlan(iso, json)
    override fun clearDayPlan(iso: String) = store.clearDayPlan(iso)

    override fun aiKey(): String = store.aiKey()

    override fun saveAiConfig(baseUrl: String, model: String, apiKeyPlain: String, autoAdjust: Boolean) {
        val blob = SecretStore.encrypt(apiKeyPlain)
        store.mutate { st ->
            val cfg = st.optJSONObject("ai") ?: JSONObject().also { st.put("ai", it) }
            cfg.put("baseUrl", baseUrl)
            cfg.put("model", model)
            cfg.put("autoAdjust", autoAdjust)
            cfg.put("apiKey", blob)
        }
    }

    override fun setAiThinkLevel(key: String) {
        store.mutate { st ->
            val cfg = st.optJSONObject("ai") ?: JSONObject().also { st.put("ai", it) }
            cfg.put("thinkLevel", key)
        }
    }

    override fun setAiWebSearch(enabled: Boolean) {
        store.mutate { st ->
            val cfg = st.optJSONObject("ai") ?: JSONObject().also { st.put("ai", it) }
            cfg.put("webSearch", enabled)
        }
    }

    override fun appendAiLog(role: String, text: String) {
        store.mutate { st ->
            val arr = st.optJSONArray("aiLog") ?: JSONArray().also { st.put("aiLog", it) }
            arr.put(JSONObject().put("role", role).put("text", text))
            while (arr.length() > 40) arr.remove(0)
        }
    }

    override fun aiPlanSuggestion(): JSONObject? = store.planSuggestion()

    override fun applyAiSuggestion(profile: Profile): String {
        var message = ""
        store.mutate { st -> message = CoachActionCenter.applyPending(st, profile) }
        return message
    }

    override fun dismissAiSuggestion() = store.clearPlanSuggestion()

    override fun aiBeliefs(): List<JSONObject> =
        CoachMemory.list(store.data).sortedWith(
            compareByDescending<JSONObject> { it.optString("status", "active") != "retired" }
                .thenByDescending { it.optInt("confidence", 0) }
        )

    override fun deleteAiBelief(id: String) {
        store.mutate { st -> CoachMemory.remove(st, id) }
    }

    override fun clearAiBeliefs() {
        store.mutate { st -> CoachMemory.clear(st) }
    }

    override fun setAiSummary(text: String) {
        store.mutate { it.put("aiSummary", text) }
    }

    override fun aiActionHistory(): List<JSONObject> = CoachActionCenter.history(store.data)

    override fun undoAiAction(): String {
        var message = ""
        store.mutate { st -> message = CoachActionCenter.undoLast(st) }
        return message
    }

    override fun aiMemories(): List<JSONObject> = CoachLongMemory.list(store.data)

    override fun saveAiMemory(id: String?, kind: String, text: String, confidence: Int): String? {
        var saved: String? = null
        store.mutate { st -> saved = CoachLongMemory.upsert(st, id, kind, text, confidence, "manual") }
        return saved
    }

    override fun deleteAiMemory(id: String): Boolean {
        var ok = false
        store.mutate { st -> ok = CoachLongMemory.remove(st, id) }
        return ok
    }

    override fun localAdapt(profile: Profile, template: TemplatePlan, todayIso: String): String =
        CoachKnowledge.localAdapt(store, profile, template, todayIso)

    override fun aiPlanState(): AiPlanRuntime = AiPlanRuntime(planRunner.busy, planRunner.message)

    override fun startAiPlan(manual: Boolean, initialize: Boolean, notify: (String) -> Unit) =
        planRunner.start(manual, initialize, notify)

    override suspend fun askAi(
        baseUrl: String,
        apiKey: String,
        model: String,
        prompt: String,
        systemPrompt: String
    ): String {
        val url = baseUrl.trimEnd('/') + "/chat/completions"
        val raw = withContext(Dispatchers.IO) {
            GarminService.postChatPublic(url, apiKey, model, systemPrompt, prompt)
        }
        return CoachMemory.strip(raw)
    }
}
