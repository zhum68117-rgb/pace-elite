package com.pace.elite

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal val HEALTH_DEFS = listOf(
    HealthDef("rhr", "静息心率", "静息", "bpm", 0, 40f to 55f, PaceN.PrimaryDark),
    HealthDef("hrv", "HRV", "HRV", "ms", 0, 55f to 95f, PaceN.PrimaryDark),
    HealthDef("sleepH", "睡眠时长", "睡眠", "h", 1, 7f to 9f, PaceN.PrimaryDark),
    HealthDef("stress", "压力", "压力", "", 0, 0f to 35f, PaceN.PrimaryDark),
    HealthDef("sleepScore", "睡眠分数", "睡眠分", "", 0, 80f to 100f, PaceN.PrimaryDark)
)

data class HealthDef(
    val key: String, val label: String, val short: String, val unit: String,
    val digits: Int, val defaultRange: Pair<Float, Float>, val color: Color
)

internal fun healthColor(key: String, dark: Boolean): Color = PaceN.display(dark)

internal fun v4Dp(value: Float, digits: Int): String = String.format(Locale.US, "%.${digits}f", value)

internal fun v4NumText(v: Double, digits: Int = 0): String = when {
    digits <= 0 || abs(v - v.roundToInt()) < 0.05 -> v.roundToInt().toString()
    else -> v4Dp(v.toFloat(), digits)
}

internal fun v4FmtDuration(sec: Double): String {
    val s = sec.coerceAtLeast(0.0).roundToInt()
    if (s < 60) return "${s}s"
    val h = s / 3600; val m = (s % 3600) / 60; val r = s % 60
    return when {
        h > 0 -> "${h}h ${m.toString().padStart(2, '0')}m"
        else -> "${m}m ${r.toString().padStart(2, '0')}s"
    }
}

internal fun v4FmtDist(m: Double): String = when {
    m <= 0.0 -> "—"
    m >= 1000.0 -> v4Dp((m / 1000).toFloat(), 2) + " km"
    else -> m.roundToInt().toString() + " m"
}

internal fun v4Pace(secPerKm: Double): String {
    if (!secPerKm.isFinite() || secPerKm <= 0 || secPerKm > 3600) return "—"
    val t = secPerKm.roundToInt()
    return "${t / 60}:${(t % 60).toString().padStart(2, '0')}"
}

private fun v4PaceFromSpeed(speedMps: Double): String =
    if (speedMps > 0.2) v4Pace(1000.0 / speedMps) + "/km" else "—"

internal fun v4TimeClock(sec: Double): String {
    val s = sec.coerceAtLeast(0.0).roundToInt()
    val h = s / 3600; val m = (s % 3600) / 60; val r = s % 60
    return if (h > 0) "$h:${m.toString().padStart(2, '0')}:${r.toString().padStart(2, '0')}" else "$m:${r.toString().padStart(2, '0')}"
}

internal fun v4ActivityCat(act: JSONObject): String {
    val t = sequenceOf("typeKey", "type", "name").map { act.optString(it, "").trim().lowercase() }
        .firstOrNull { it.isNotBlank() && it != "unknown" && it != "null" }.orEmpty()
    return when {
        t.contains("treadmill") || t.contains("室内跑") -> "treadmill"
        t.contains("running") || t == "run" || t.endsWith("_run") || t.contains("跑步") || t.contains("慢跑") || t.contains("越野跑") || t == "跑" -> "run"
        t.contains("elliptical") || t.contains("cross_trainer") || t.contains("椭圆") -> "elliptical"
        t.contains("cycl") || t.contains("bik") || t.contains("骑行") -> "bike"
        t.contains("strength") || t.contains("力量") || t.contains("weight") -> "strength"
        t.contains("walk") || t.contains("步行") || t.contains("hike") -> "walk"
        t.contains("swim") || t.contains("游泳") -> "swim"
        t.contains("yoga") || t.contains("瑜伽") -> "yoga"
        else -> "other"
    }
}

internal fun v4CatLabel(cat: String): String = when (cat) {
    "run" -> "跑步"; "treadmill" -> "跑步机"; "elliptical" -> "椭圆机"; "bike" -> "骑行"
    "strength" -> "力量"; "walk" -> "步行"; "swim" -> "游泳"; "yoga" -> "瑜伽"; else -> "其他"
}

private fun v4CatChar(cat: String): String = when (cat) {
    "run" -> "跑"; "treadmill" -> "跑"; "elliptical" -> "椭"; "bike" -> "骑"
    "strength" -> "力"; "walk" -> "走"; "swim" -> "泳"; "yoga" -> "瑜"; else -> "运"
}

private fun v4CatColor(cat: String, dark: Boolean): Color = PaceN.display(dark)

internal fun hasPaceInjury(profile: Profile): Boolean =
    profile.injury.trim().let { it.isNotEmpty() && !it.equals("无", true) && !it.equals("none", true) }

internal fun v4ActStart(act: JSONObject): String = act.optString("start", "").ifEmpty { act.optString("date", "") }

private fun v4ActDateShort(act: JSONObject): String {
    val d = act.optString("date", "").ifEmpty { v4ActStart(act).take(10) }
    return try { val ld = LocalDate.parse(d); "${ld.monthValue}月${ld.dayOfMonth}日" } catch (_: Exception) { d }
}

internal fun v4ActMeta(act: JSONObject, showDate: Boolean): String {
    val parts = mutableListOf<String>()
    if (showDate) v4ActDateShort(act).takeIf { it.isNotBlank() }?.let { parts += it }
    val dur = act.optDouble("durationSec", 0.0)
    if (dur > 0) parts += v4FmtDuration(dur)
    val dist = act.optDouble("distanceM", 0.0)
    if (dist > 0) parts += v4FmtDist(dist)
    val hr = act.optDouble("avgHR", 0.0)
    if (hr > 0) parts += "均心 ${hr.roundToInt()}"
    return parts.joinToString(" · ")
}

@Composable
private fun V4TopChevron(color: Color = MiuixTheme.colorScheme.onBackgroundVariant) {
    Text("›", color = color, fontSize = 17.sp, lineHeight = 17.sp)
}

private fun v4JsonValue(rec: JSONObject?, key: String): Double? {
    if (rec == null || !rec.has(key) || rec.isNull(key)) return null
    return try { rec.optDouble(key).takeIf { it.isFinite() } } catch (_: Exception) { null }
}

// ---------------------------------------------------------------------------
// Home
// ---------------------------------------------------------------------------

@Composable
fun V4HomeScreen(
    store: PaceStore,
    dark: Boolean,
    backdrop: LayerBackdrop?,
    profile: Profile,
    today: PlanDay,
    weeks: List<PlanWeek>,
    todayWeek: Int,
    connected: Boolean,
    garminState: JSONObject,
    activities: JSONArray,
    health: JSONArray,
    syncing: Boolean,
    pushing: Boolean,
    onSync: () -> Unit,
    onConnect: () -> Unit,
    onOpenActivity: (JSONObject) -> Unit,
    onOpenHealth: (String) -> Unit,
    onOpenDay: (String) -> Unit,
    onOpenTraining: () -> Unit,
    onPushWorkout: () -> Unit,
    onOpenHistory: () -> Unit,
    onSaveDaily: (String, JSONObject) -> Unit,
    onClearDaily: (String) -> Unit
) {
    val todayIso = today.iso
    LazyColumn(
        Modifier.fillMaxSize().imePadding().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        item {
            HomeStatusSection(
                store, dark, profile, today,
                onOpenHealth = { onOpenHealth("") },
                onSaveDaily = onSaveDaily, onClearDaily = onClearDaily
            )
        }
        item {
            HomeTodaySection(
                store, dark, today, connected = connected, pushing = pushing,
                onOpenTraining = onOpenTraining, onPushWorkout = onPushWorkout, onConnect = onConnect
            )
        }
        if (todayWeek in weeks.indices) {
            val week = weeks.getOrNull(todayWeek)
            if (week != null) item {
                HomeWeekSection(week, todayIso, dark, store, onOpenTraining = onOpenTraining)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Me
// ---------------------------------------------------------------------------

@Composable
fun V4MeScreen(
    store: PaceStore,
    dark: Boolean,
    backdrop: LayerBackdrop?,
    profile: Profile,
    template: TemplatePlan,
    connected: Boolean,
    garminState: JSONObject,
    activities: JSONArray,
    health: JSONArray,
    syncing: Boolean,
    onSync: () -> Unit,
    onConnect: () -> Unit,
    onLogout: () -> Unit,
    onOpenHealth: (String) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenActivity: (JSONObject) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit
) {
    val acts = remember(activities) {
        (0 until activities.length()).mapNotNull { activities.optJSONObject(it) }.sortedByDescending { v4ActStart(it) }
    }
    val records = remember(store.data, health) { v4MergedHealth(store, health) }
    LazyColumn(
        Modifier.fillMaxSize().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        item { MeProfileSection(dark, profile, acts, onOpenProfile = onOpenProfile) }
        item {
            MeDataSection(
                dark, connected, garminState, records, syncing,
                onSync = onSync, onConnect = onConnect, onOpenHealth = onOpenHealth
            )
        }
        item { MeRecentSection(dark, acts, onOpenActivity = onOpenActivity, onOpenHistory = onOpenHistory) }
    }
}

// ---------------------------------------------------------------------------
// Training status
// ---------------------------------------------------------------------------

internal data class V4TrainingSummary(
    val label: String,
    val desc: String,
    val tone: String,
    val acute: Double?,
    val chronic: Double?,
    val ratio: Double?,
    val vo2: Double?,
    val focus: GarminFocus?,
    val focusCached: Boolean,
)

private fun v4FindJson(root: Any?, keys: List<String>): Any? {
    var found: Any? = null
    fun walk(node: Any?) {
        when (node) {
            is JSONObject -> {
                val it = node.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    val v = node.opt(k)
                    if (keys.any { it.equals(k, ignoreCase = true) } && (v is Number || v is String)) found = v
                    else if (v is JSONObject || v is JSONArray) walk(v)
                }
            }
            is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i))
        }
    }
    walk(root)
    return found
}

private fun v4FindNum(root: Any?, keys: List<String>): Double? {
    val v = v4FindJson(root, keys) ?: return null
    return when (v) {
        is Number -> v.toDouble()
        is String -> v.toDoubleOrNull()
        else -> null
    }?.takeIf { it.isFinite() }
}

internal fun v4TrainingTone(raw: String): Pair<String, String> {
    val s = raw.uppercase()
    return when {
        s.contains("PEAKING") || (s.contains("PRODUCTIVE") && !s.contains("UNPRODUCTIVE")) -> "高效训练" to "训练负荷有效，体能与状态正在提升"
        s.contains("MAINTAINING") -> "保持状态" to "负荷稳定，保持当前训练节奏"
        s.contains("RECOVERY") -> "恢复状态" to "近期负荷偏低，帮助身体恢复"
        s.contains("UNPRODUCTIVE") -> "低效训练" to "负荷偏高但收益有限，注意调整结构"
        s.contains("OVERREACHING") || s.contains("OVERLOAD") -> "过度负荷" to "近期负荷偏大，优先恢复"
        s.contains("DETRAINING") -> "训练下降" to "训练量不足，状态有所回落"
        s.contains("NO_STATUS") || s.isBlank() || s == "NONE" -> "数据不足" to "继续同步训练数据后显示训练状态"
        else -> raw.ifBlank { "暂无数据" } to "根据近期训练与恢复动态更新"
    }
}

internal fun v4TrainingToneCode(raw: String): String {
    val s = raw.uppercase()
    return when {
        s.contains("PEAKING") || (s.contains("PRODUCTIVE") && !s.contains("UNPRODUCTIVE")) -> "green"
        s.contains("OVERREACHING") || s.contains("OVERLOAD") -> "red"
        s.contains("UNPRODUCTIVE") || s.contains("RECOVERY") || s.contains("DETRAINING") -> "amber"
        s.contains("MAINTAINING") -> "blue"
        else -> "none"
    }
}

internal fun v4TrainingSummary(
    garmin: JSONObject,
    activities: JSONArray,
    vo2Fallback: Double?
): V4TrainingSummary {
    val tsRoot = garmin.opt("trainingStatus")
    val lbRoot = garmin.opt("loadBalance")
    val rawStatus = TrainingSafety.statusLabel(tsRoot)
    val rawFeedback = (v4FindJson(tsRoot, listOf("trainingStatusFeedbackPhrase", "feedbackPhrase", "trainingStatusDescription")) as? String)?.trim()
        ?: ""
    val (label, defaultDesc) = v4TrainingTone(rawStatus)
    val desc = if (rawFeedback.isNotEmpty() && !rawFeedback.contains("_") && rawFeedback.length > 3) rawFeedback else defaultDesc
    val acute = v4FindNum(tsRoot, listOf(
        "acuteTrainingLoad", "trainingLoadAcute", "acuteLoad", "dailyTrainingLoadAcute",
        "dailyTrainingLoadAcuteValue", "acuteTrainingLoadValue"
    )) ?: v4FindNum(lbRoot, listOf("acuteTrainingLoad", "acuteLoad", "dailyTrainingLoadAcute"))
    val chronic = v4FindNum(tsRoot, listOf(
        "chronicTrainingLoad", "trainingLoadChronic", "chronicLoad", "dailyTrainingLoadChronic",
        "dailyTrainingLoadChronicValue", "chronicTrainingLoadValue"
    )) ?: v4FindNum(lbRoot, listOf("chronicTrainingLoad", "chronicLoad", "dailyTrainingLoadChronic"))
    val ratio = TrainingSafety.loadRatio(tsRoot) ?: TrainingSafety.loadRatio(lbRoot)
    val vo2 = v4FindNum(tsRoot, listOf("vo2Max", "vo2MaxValue", "vo2MaxPreciseValue", "vo2MaxRunning", "vo2MaxCycling", "vo2MaxCyclingPreciseValue", "vo2MaxRunningPreciseValue"))
        ?: v4FindNum(lbRoot, listOf("vo2Max", "vo2MaxValue", "vo2MaxPreciseValue"))
        ?: vo2Fallback
    val focus = GarminFocusSync.current(garmin)
    val cached = garmin.optBoolean("trainingFocusCached") || !garmin.optBoolean("connected")
    return V4TrainingSummary(
        label = if (rawStatus.isBlank() && acute == null && activities.length() == 0) "暂无数据" else label,
        desc = desc,
        tone = v4TrainingToneCode(rawStatus),
        acute = acute, chronic = chronic, ratio = ratio, vo2 = vo2,
        focus = focus, focusCached = cached
    )
}

@Composable
fun V4TrainingStatusScreen(
    store: PaceStore,
    dark: Boolean,
    backdrop: LayerBackdrop?,
    profile: Profile,
    garminState: JSONObject,
    activities: JSONArray,
    health: JSONArray,
    goal: String,
    syncing: Boolean,
    onSync: () -> Unit,
    onSyncPredictions: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    val records = remember(store.data, health) { v4MergedHealth(store, health) }
    val vo2Fallback = records.mapNotNull { it.optDouble("vo2", Double.NaN).takeIf { v -> v.isFinite() && v > 0 } }.lastOrNull()
    val m = remember(garminState, activities, profile, vo2Fallback) {
        v4TrainingSummary(garminState, activities, vo2Fallback)
    }
    val connected = garminState.optBoolean("connected")
    val focusSyncedAt = garminState.optString("trainingFocusSynced")
    LazyColumn(
        Modifier.fillMaxSize().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        item {
            TrainingStatusSection(
                dark = dark, m = m, connected = connected, syncing = syncing,
                focusSyncedAt = focusSyncedAt, onSync = onSync
            )
        }
        if (connected) {
            item {
                TrainingPredictionSection(garminState, goal, dark, syncing, onSyncPredictions)
            }
            item {
                TrainingLoadSection(activities, dark, onOpenHistory)
            }
            item {
                Text("数据不构成医疗诊断。", color = c.onBackgroundVariant, style = PaceT.Meta)
            }
        }
    }
}

@Composable
internal fun V4CoachScreen(
    store: PaceStore,
    dark: Boolean,
    backdrop: LayerBackdrop?,
    profile: Profile,
    today: PlanDay,
    weeks: List<PlanWeek>,
    todayWeek: Int,
    garminState: JSONObject,
    activities: JSONArray,
    health: JSONArray,
    chatRunner: CoachChatRunner,
    onOpenAi: () -> Unit,
    onOpenTrainingStatus: () -> Unit,
    onRecovery: () -> Unit,
    onSyncPredictions: () -> Unit,
    syncing: Boolean,
    onOpenTraining: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    val rec = PlanEngine.recordForDate(store.data, today.iso)
    val ev = if (rec != null && PlanEngine.hasMetrics(rec)) PlanEngine.evaluate(profile, rec) else null
    val records = remember(store.data, health) { v4MergedHealth(store, health) }
    val vo2Fallback = records.mapNotNull { it.optDouble("vo2", Double.NaN).takeIf { v -> v.isFinite() && v > 0 } }.lastOrNull()
    val m = remember(garminState, activities, profile, vo2Fallback) {
        v4TrainingSummary(garminState, activities, vo2Fallback)
    }
    val status = today.dynStatus ?: ev?.status ?: "none"
    val aiSummary = store.data.optString("aiSummary", "").takeIf {
        it.isNotBlank() && !today.isNotice && today.dynStatus !in setOf("amber", "red") &&
            !today.adjustedManual && !it.contains(today.role) && !it.contains(today.workoutDescription)
    }
    val currentWeek = weeks.getOrNull(todayWeek)
    val doneDays = currentWeek?.days?.count { !it.isNotice && store.done(it.iso) } ?: 0
    val coachDesc = when {
        status == "none" -> ""
        today.isNotice && status in setOf("amber", "red") -> today.dynReasons.joinToString("；")
        else -> today.dynDetail.ifBlank { baseDesc(ev) }
    }
    val messages = remember(store.data) {
        val arr = store.data.optJSONArray("aiLog") ?: JSONArray()
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val text = o.optString("text", "").trim()
            if (text.isEmpty()) null else {
                val srcs = ArrayList<ResearchSource>()
                o.optJSONArray("sources")?.let { sa ->
                    for (j in 0 until sa.length()) ResearchSource.fromJson(sa.optJSONObject(j))?.let { srcs += it }
                }
                CoachChatMessage(
                    if (o.optString("role", "coach") == "user") "user" else "coach",
                    text, srcs, o.optString("note", ""), i
                )
            }
        }
    }
    val aiConfig = store.data.optJSONObject("ai") ?: JSONObject()
    var thinkLevel by remember { mutableStateOf(ThinkLevel.of(aiConfig.optString("thinkLevel", "mid"))) }
    var webSearch by remember { mutableStateOf(aiConfig.optBoolean("webSearch", true)) }
    var chatOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var input by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val sending = chatRunner.sending
    val chatError = chatRunner.error
    val phase = chatRunner.phase
    val chatSuggestion = store.data.optJSONObject("dayPlanSuggestions")
        ?.takeIf { it.length() > 0 && it.optString("source") == "chat" }

    fun persistAiPrefs(level: ThinkLevel = thinkLevel, web: Boolean = webSearch) {
        store.mutate { st ->
            val cfg = st.optJSONObject("ai") ?: JSONObject().also { st.put("ai", it) }
            cfg.put("thinkLevel", level.key); cfg.put("webSearch", web)
        }
    }

    // System back returns from the conversation to the briefing before leaving the Coach tab.
    PaceBackHandler(enabled = chatOpen) { chatOpen = false }

    fun sendMessage() {
        val q = input.trim()
        if (q.isBlank() || sending) return
        chatOpen = true
        chatRunner.clearError()
        val config = store.data.optJSONObject("ai") ?: JSONObject()
        val key = store.aiKey()
        input = ""
        if (key.isEmpty()) {
            chatRunner.appendLog("user", q)
            chatRunner.fail("请先在 AI 教练配置中填写 DeepSeek API Key。")
            return
        }
        val urgent = TrainingSafety.stopAdvice(JSONObject().put("note", q)) ?:
            TrainingSafety.stopAdvice(store.daily(today.iso))
        if (urgent != null) {
            chatRunner.appendLog("user", q)
            chatRunner.appendLog("coach", urgent)
            return
        }
        if (asksForRacePrediction(q)) {
            chatRunner.appendLog("user", q)
            chatRunner.appendLog("coach", garminPredictionReply(store.data.optJSONObject("garmin")))
            return
        }
        // 多轮上下文：取本轮提问之前最近的对话（最多 6 条），随请求一并发出。
        val history = CoachResearch.recentTurns(messages)
        chatRunner.appendLog("user", q)
        val context = CoachKnowledge.buildContext(store.data, profile, store.template(), today.iso, q)
        chatRunner.send(
            question = q, history = history, level = thinkLevel, webEnabled = webSearch,
            baseUrl = config.optString("baseUrl", "https://api.deepseek.com/v1"),
            model = config.optString("model", "deepseek-chat"),
            apiKey = key,
            context = context,
            systemPrompt = CoachKnowledge.chatSystemPrompt()
        )
    }

    Column(
        Modifier.fillMaxSize().imePadding().padding(bottom = 62.dp).navigationBarsPadding()
    ) {
        if (chatOpen) {
            CoachChatTopBar(
                dark = dark,
                onBackToBriefing = { chatOpen = false },
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 6.dp),
                canClear = messages.isNotEmpty(),
                onClear = { chatRunner.clearLog() }
            )
            CoachChatThread(
                messages = messages,
                sending = sending,
                error = chatError,
                dark = dark,
                onOpenAi = onOpenAi,
                modifier = Modifier.weight(1f),
                onDelete = { idx -> chatRunner.deleteLogAt(idx) },
                suggestion = chatSuggestion,
                onApplySuggestion = { store.mutate { CoachPlanCodec.applySuggestion(it, profile) } },
                onDismissSuggestion = { store.clearPlanSuggestion() }
            )
        } else {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().pullRebound(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                item(key = "briefing") {
                    CoachBriefingHeader(
                        dark = dark,
                        historyCount = messages.size,
                        onOpenHistory = { chatOpen = true }
                    )
                }
                item(key = "today") {
                    val todayDone = !today.isNotice && store.done(today.iso)
                    val weekDoneDays = currentWeek?.days
                        ?.filter { !it.isNotice && store.done(it.iso) }
                        ?.map { it.iso }
                        ?.toSet()
                        .orEmpty()
                    val buttonLabel = when {
                        today.isNotice -> if (store.profile().planDates()?.goal?.toString().orEmpty() < today.iso) "设置目标" else "查看计划"
                        todayDone -> "已完成"
                        today.isRestDay -> "查看安排"
                        else -> "去训练"
                    }
                    CoachTodaySection(
                        dark = dark,
                        profile = profile,
                        today = today,
                        rec = rec,
                        status = status,
                        coachDesc = coachDesc,
                        aiSummary = aiSummary,
                        currentWeek = currentWeek,
                        doneDays = doneDays,
                        done = todayDone,
                        weekDoneDays = weekDoneDays,
                        buttonLabel = buttonLabel,
                        onRecovery = onRecovery,
                        onOpenTraining = onOpenTraining
                    )
                }
                item(key = "training") {
                    CoachTrainingSection(dark = dark, m = m, onOpenTrainingStatus = onOpenTrainingStatus)
                }
            }
        }
        CoachComposer(
            value = input,
            onValueChange = { input = it },
            onSend = { sendMessage() },
            sending = sending,
            dark = dark,
            phase = if (sending) phase else "",
            thinkLevel = thinkLevel,
            onThinkLevel = { level -> thinkLevel = level; persistAiPrefs(level = level) },
            webSearch = webSearch,
            onWebSearch = { on -> webSearch = on; persistAiPrefs(web = on) },
            onStop = { chatRunner.cancel() }
        )
    }
}

internal fun baseDesc(ev: EvalResult?): String = when (ev?.status) {
    "green" -> "恢复状态良好，按当前训练计划执行并关注训练感受。"
    "amber" -> "恢复一般，建议降低强度或缩短时长，避免高强度堆叠。"
    "red" -> "恢复不足，优先休息并留意疼痛反应。"
    else -> "同步佳明或记录今日恢复数据。"
}

// ---------------------------------------------------------------------------
// Settings
// ---------------------------------------------------------------------------

@Composable
fun V4SettingsScreen(
    store: PaceStore,
    dark: Boolean,
    profile: Profile,
    template: TemplatePlan,
    connected: Boolean,
    garminState: JSONObject,
    syncing: Boolean,
    onSync: () -> Unit,
    onConnect: () -> Unit,
    onLogout: () -> Unit,
    onOpenTemplate: () -> Unit,
    onOpenAi: () -> Unit,
    onTheme: (String) -> Unit,
    onOpenData: () -> Unit,
    onOpenHrZones: () -> Unit,
    onMessage: (String) -> Unit
) {
    val theme = store.theme()
    val ai = store.data.optJSONObject("ai") ?: JSONObject()
    val hasAi = store.aiKey().isNotEmpty()
    val aiModel = ai.optString("model", "deepseek-chat")
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var importing by remember { mutableStateOf(false) }
    var notifyOn by remember { mutableStateOf(store.data.optJSONObject("notify")?.optBoolean("enabled", false) == true) }
    fun applyNotify(on: Boolean) {
        notifyOn = on
        store.mutate { st ->
            val n = st.optJSONObject("notify") ?: JSONObject().also { st.put("notify", it) }
            n.put("enabled", on)
        }
        if (on) {
            PaceNotify.ensureChannel(context)
            PaceNotify.scheduleReminder(context)
        } else {
            PaceNotify.cancelReminder(context)
            PaceNotify.cancel(context)
        }
    }
    val notifyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) applyNotify(true) else { notifyOn = false; onMessage("未授予通知权限，已保持关闭") }
    }
    val onToggleNotify: (Boolean) -> Unit = { want ->
        if (!want) applyNotify(false)
        else if (android.os.Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            notifyPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else applyNotify(true)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty() || importing) return@rememberLauncherForActivityResult
        importing = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try { ActivityFileImporter.importUris(context, uris) }
                catch (e: Exception) { ActivityImportResult(problem = "导入失败：" + (e.message ?: "无法读取文件")) }
            }
            val saved = store.addImportedActivities(result.activities)
            importing = false
            onMessage(when {
                saved > 0 && result.skipped > 0 -> "已导入 $saved 条活动，跳过 ${result.skipped} 个文件"
                saved > 0 -> "已导入 $saved 条活动"
                result.problem.isNotBlank() -> result.problem
                else -> "没有可导入的活动文件"
            })
        }
    }
    LazyColumn(
        Modifier.fillMaxSize().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        item(key = "connection") {
            SettingsConnectionSection(
                dark = dark,
                connected = connected,
                garminState = garminState,
                syncing = syncing,
                importing = importing,
                hasAi = hasAi,
                aiModel = aiModel,
                onSync = onSync,
                onConnect = onConnect,
                onLogout = onLogout,
                onImport = { if (!importing) importLauncher.launch(arrayOf("*/*")) },
                onOpenAi = onOpenAi
            )
        }
        item(key = "preferences") {
            SettingsPreferencesSection(
                dark = dark,
                theme = theme,
                profile = profile,
                template = template,
                onTheme = onTheme,
                onOpenTemplate = onOpenTemplate,
                onOpenHrZones = onOpenHrZones,
                notifyEnabled = notifyOn,
                onNotify = onToggleNotify
            )
        }
        item(key = "data") { SettingsDataSection(dark, onOpenData) }
        item(key = "about") { SettingsAboutSection(dark, onMessage) }
    }
}

@Composable
fun V4HrZonesScreen(profile: Profile, dark: Boolean, backdrop: LayerBackdrop?) {
    LazyColumn(
        Modifier.fillMaxSize().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        item(key = "zones") { HrZonesSection(profile, dark) }
        item(key = "note") {
            PaceFormNote("心率区间基于个人阈值心率；身体恢复不足时，避免按区间强行追强度。", dark)
        }
    }
}

// ---------------------------------------------------------------------------
// Health helpers
// ---------------------------------------------------------------------------

private fun v4MergedHealth(store: PaceStore, health: JSONArray): List<JSONObject> =
    v4MergedHealth(store.data, health)

internal fun v4MergedHealth(data: JSONObject, health: JSONArray): List<JSONObject> {
    val map = sortedMapOf<String, JSONObject>()
    val gh = data.optJSONObject("garmin")?.optJSONArray("health") ?: health
    for (i in 0 until gh.length()) {
        val h = gh.optJSONObject(i) ?: continue
        val d = h.optString("date", ""); if (d.isEmpty()) continue
        map[d] = JSONObject(h.toString())
    }
    val daily = data.optJSONObject("daily")
    if (daily != null) {
        for (d in daily.keys()) {
            val rec = daily.optJSONObject(d) ?: continue
            if (!PlanEngine.hasMetrics(rec) && HEALTH_DEFS.none { v4JsonValue(rec, it.key) != null }) continue
            val merged = map[d] ?: JSONObject().put("date", d)
            for (k in rec.keys()) merged.put(k, rec.opt(k))
            merged.put("date", d)
            map[d] = merged
        }
    }
    return map.values.toList()
}

internal fun v4HealthRange(records: List<JSONObject>, def: HealthDef): Pair<Float, Float> {
    if (def.key == "rhr") {
        val last = records.lastOrNull { v4JsonValue(it, "rhrLow") != null && v4JsonValue(it, "rhrHigh") != null }
        if (last != null) return v4JsonValue(last, "rhrLow")!!.toFloat() to v4JsonValue(last, "rhrHigh")!!.toFloat()
    }
    if (def.key == "hrv") {
        val last = records.lastOrNull { v4JsonValue(it, "hrvLow") != null && v4JsonValue(it, "hrvHigh") != null }
        if (last != null) return v4JsonValue(last, "hrvLow")!!.toFloat() to v4JsonValue(last, "hrvHigh")!!.toFloat()
    }
    return def.defaultRange
}

internal fun v4HealthValue(v: Double, def: HealthDef): String = v4NumText(v, def.digits) + if (def.unit.isNotEmpty()) " ${def.unit}" else ""

internal fun v4HealthStatus(value: Double?, range: Pair<Float, Float>): String = when {
    value == null -> "none"
    value < range.first || value > range.second -> "warn"
    else -> "ok"
}

internal fun v4HealthSummary(records: List<JSONObject>, defs: List<HealthDef> = HEALTH_DEFS): String {
    var ok = 0; var warn = 0; var none = 0
    defs.forEach { def ->
        val value = records.lastOrNull { v4JsonValue(it, def.key) != null }?.let { v4JsonValue(it, def.key) }
        when (v4HealthStatus(value, v4HealthRange(records, def))) {
            "ok" -> ok++; "warn" -> warn++; else -> none++
        }
    }
    return when {
        records.isEmpty() -> "暂无健康数据"
        warn > 0 && none > 0 -> "$warn 项需关注 · $none 项缺失"
        warn > 0 -> "$warn 项指标需关注"
        none > 0 -> "部分指标缺失 · $ok 项在范围内"
        else -> "所有指标均在范围内"
    }
}

internal fun v4HealthSeries(records: List<JSONObject>, def: HealthDef, days: Int): Pair<List<Float?>, List<String>> {
    val end = LocalDate.now()
    val start = end.minusDays((days - 1).toLong())
    val byDate = HashMap<String, JSONObject>()
    records.forEach { r -> byDate[r.optString("date", "")] = r }
    val values = ArrayList<Float?>()
    val labels = ArrayList<String>()
    var d = start
    while (!d.isAfter(end)) {
        val iso = d.toString()
        values += byDate[iso]?.let { v4JsonValue(it, def.key)?.toFloat() }
        labels += "${d.monthValue}/${d.dayOfMonth}"
        d = d.plusDays(1)
    }
    return values to labels
}

internal fun v4HealthSeriesValid(records: List<JSONObject>, key: String, days: Int): List<Pair<String, Double>> {
    val end = LocalDate.now()
    val start = end.minusDays((days - 1).toLong())
    val list = mutableListOf<Pair<String, Double>>()
    records.forEach { r ->
        val d = r.optString("date", "")
        try {
            val ld = LocalDate.parse(d)
            if (!ld.isBefore(start) && !ld.isAfter(end)) v4JsonValue(r, key)?.let { list += d to it }
        } catch (_: Exception) {}
    }
    return list.sortedBy { it.first }
}

internal fun v4ZoneColor(num: Int, dark: Boolean): Color = when (num) {
    1 -> PaceN.display(dark).copy(alpha = .30f)
    2 -> PaceN.display(dark).copy(alpha = .45f)
    3 -> PaceN.display(dark).copy(alpha = .60f)
    4 -> PaceN.display(dark).copy(alpha = .80f)
    else -> PaceN.Accent
}

@Composable
fun V4HealthScreen(
    store: PaceStore,
    dark: Boolean,
    backdrop: LayerBackdrop?,
    detailKey: String?,
    health: JSONArray,
    onDetailChange: (String?) -> Unit,
    onOpenDaily: () -> Unit
) {
    val c = MiuixTheme.colorScheme
    val records = remember(store.data, health) { v4MergedHealth(store, health) }
    var rangeDays by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(30) }
    val overviewScroll = rememberLazyListState()
    val slide = spring<IntOffset>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)

    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = PaceN.PageTop)) {
        HealthRangeToggle(rangeDays) { rangeDays = it }
        Spacer(Modifier.height(6.dp))
        AnimatedContent(
            targetState = detailKey,
            modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
            transitionSpec = {
                val sign = when {
                    initialState == null -> 1
                    targetState == null -> -1
                    HEALTH_DEFS.indexOfFirst { it.key == targetState } >
                        HEALTH_DEFS.indexOfFirst { it.key == initialState } -> 1
                    else -> -1
                }
                (slideInHorizontally(slide) { it * sign } togetherWith
                    slideOutHorizontally(slide) { -it * sign }).using(null)
            },
            label = "healthDetailTransition"
        ) { detailState ->
            if (detailState == null) {
                LazyColumn(
                    Modifier.fillMaxSize().pullRebound(),
                    state = overviewScroll,
                    contentPadding = PaddingValues(top = 8.dp, bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(32.dp)
                ) {
                    item { HealthStatusSection(records, rangeDays, dark, onOpenDaily = onOpenDaily) }
                    item { HealthMetricsSection(records, rangeDays, dark, onDetail = onDetailChange) }
                    item {
                        Text(
                            "参考范围优先采用佳明同步的 7 天动态范围，其次为默认健康参考；数据不构成医疗诊断。",
                            color = c.onBackgroundVariant, style = PaceT.Meta
                        )
                    }
                }
            } else {
                val def = HEALTH_DEFS.firstOrNull { it.key == detailState } ?: HEALTH_DEFS[0]
                val key = def.key
                val valid = v4HealthSeriesValid(records, key, rangeDays)
                val range = v4HealthRange(records, def)
                val avg = v4RangeAverage(records, key, rangeDays)
                val status = v4HealthStatus(avg, range)
                val series = v4HealthSeries(records, def, rangeDays)
                LazyColumn(
                    Modifier.fillMaxSize().pullRebound(),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(32.dp)
                ) {
                    item {
                        Column(Modifier.fillMaxWidth()) {
                            HealthMetricTabs(key, dark) { onDetailChange(it) }
                            Spacer(Modifier.height(16.dp))
                            HealthMetricHeroSection(
                                def, avg, range, status, rangeDays, series.first, series.second, valid, dark
                            )
                        }
                    }
                    item { HealthHistorySection(def, valid, range, rangeDays, dark) }
                    item {
                        Text(
                            if (rangeDays == 1) "今天范围仅展示当日记录；切换到 7 天可查看趋势曲线。"
                            else "图表为最近 $rangeDays 天趋势；平滑曲线用于观察方向，数值以记录为准。",
                            color = c.onBackgroundVariant, style = PaceT.Meta
                        )
                    }
                }
            }
        }
    }
}

internal fun v4RangeAverage(records: List<JSONObject>, key: String, days: Int): Double? {
    val valid = v4HealthSeriesValid(records, key, days)
    return if (valid.isEmpty()) null else valid.map { it.second }.average()
}

internal fun v4HealthSummaryRange(records: List<JSONObject>, days: Int): String {
    var ok = 0; var warn = 0; var none = 0
    HEALTH_DEFS.forEach { def ->
        when (v4HealthStatus(v4RangeAverage(records, def.key, days), v4HealthRange(records, def))) {
            "ok" -> ok++; "warn" -> warn++; else -> none++
        }
    }
    val prefix = if (days == 1) "今天" else "近 ${days} 天"
    return when {
        records.isEmpty() -> "暂无健康数据"
        warn > 0 && none > 0 -> "$prefix · $warn 项需关注 · $none 项缺失"
        warn > 0 -> "$prefix · $warn 项指标需关注"
        none > 0 -> "$prefix · $ok 项在范围内"
        else -> "$prefix · 所有指标均在范围内"
    }
}

// ---------------------------------------------------------------------------
// History
// ---------------------------------------------------------------------------

internal fun v4ActLocalDate(act: JSONObject): LocalDate? {
    val s = act.optString("date", "").ifEmpty { v4ActStart(act).take(10) }
    return try { LocalDate.parse(s) } catch (_: Exception) { null }
}

internal fun runningMeters(list: List<JSONObject>): Double =
    list.sumOf {
        if (v4ActivityCat(it) in setOf("run", "treadmill"))
            it.optDouble("distanceM", 0.0).takeIf { d -> d.isFinite() && d > 0 } ?: 0.0
        else 0.0
    }

@Composable
fun V4HistoryScreen(
    activities: JSONArray,
    dark: Boolean,
    backdrop: LayerBackdrop?,
    onOpenActivity: (JSONObject) -> Unit
) {
    val c = MiuixTheme.colorScheme
    var filter by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("all") }
    var group by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("month") }
    val acts = remember(activities) {
        (0 until activities.length()).mapNotNull { activities.optJSONObject(it) }
            .sortedByDescending { v4ActStart(it) }
    }
    val filtered = acts.filter { filter == "all" || v4ActivityCat(it) == filter }
    val groups: List<Pair<String, List<JSONObject>>> = when (group) {
        "year" -> filtered.groupBy { (v4ActLocalDate(it)?.year ?: 0).toString() }
            .entries.sortedByDescending { it.key }.map { (k, v) -> (if (k == "0") "未知年份" else "${k}年") to v }
        "week" -> filtered.groupBy { act ->
            val d = v4ActLocalDate(act)
            if (d == null) "0000-00-00" else d.minusDays((d.dayOfWeek.value - 1).toLong()).toString()
        }.entries.sortedByDescending { it.key }.map { (k, v) ->
            val label = try {
                val s = LocalDate.parse(k); val e = s.plusDays(6)
                "${s.year}年${s.monthValue}月${s.dayOfMonth}日 – ${e.monthValue}月${e.dayOfMonth}日"
            } catch (_: Exception) { "未知日期" }
            label to v
        }
        else -> filtered.groupBy { act ->
            val d = v4ActLocalDate(act)
            if (d == null) "0000-00" else "${d.year}-${d.monthValue.toString().padStart(2, '0')}"
        }.entries.sortedByDescending { it.key }.map { (k, v) ->
            val label = try { val d = LocalDate.parse("$k-01"); "${d.year}年${d.monthValue}月" } catch (_: Exception) { "未知日期" }
            label to v
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp)
    ) {
        item {
            HistoryFilterBar(filter, group, dark, onFilter = { filter = it }, onGroup = { group = it })
        }
        if (groups.isEmpty()) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(top = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    PaceGlyphMatrix(
                        PaceMatrixGlyph.Clock, Modifier.size(56.dp),
                        tint = c.onBackgroundVariant, wakeKey = "history-empty"
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("暂无训练记录", color = c.onBackgroundVariant, style = PaceT.Body15)
                }
            }
        } else {
            items(groups.size, key = { "$group:$filter:${groups[it].first}" }) { idx ->
                val (label, list) = groups[idx]
                HistoryGroupBlock(label, list, group, filter, dark) { onOpenActivity(it) }
            }
            item {
                Text(
                    "共 ${filtered.size} 条记录 · 点击任一条查看心率、配速、路线与分段详情",
                    color = c.onBackgroundVariant, style = PaceT.Meta
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Activity detail
// ---------------------------------------------------------------------------

internal fun JSONObject.detailMetric(key: String) =
    optDouble(key, Double.NaN).takeIf { it.isFinite() && it > 0.0 } ?: 0.0

internal fun v4DetailKpis(act: JSONObject): List<Triple<String, String, String>> {
    val out = mutableListOf<Triple<String, String, String>>()
    val dur = act.detailMetric("durationSec")
    val dist = act.detailMetric("distanceM")
    val avgHR = act.detailMetric("avgHR")
    val maxHR = act.detailMetric("maxHR")
    val avgSpeed = act.detailMetric("avgSpeed")
    val cat = v4ActivityCat(act)
    if (dur > 0) out += Triple("训练时长", v4FmtDuration(dur), "")
    if (dist > 0) out += Triple("距离", v4FmtDist(dist), "")
    if (cat == "run" || cat == "treadmill" || cat == "walk") {
        val pace = activityPace(act)?.let(::v4Pace) ?: "—"
        out += Triple("平均配速", pace, "/km")
    } else if (avgSpeed > 0.3) {
        out += Triple("平均速度", v4Dp((avgSpeed * 3.6).toFloat(), 1), "km/h")
    }
    if (avgHR > 0) out += Triple("平均心率", avgHR.roundToInt().toString(), "bpm")
    if (maxHR > 0) out += Triple("最大心率", maxHR.roundToInt().toString(), "bpm")
    if (act.detailMetric("calories") > 0) out += Triple("卡路里", act.detailMetric("calories").roundToInt().toString(), "kcal")
    if (act.detailMetric("load") > 0) out += Triple("训练负荷", act.detailMetric("load").roundToInt().toString(), "")
    if (act.detailMetric("teAerobic") > 0) out += Triple("有氧效果", v4Dp(act.detailMetric("teAerobic").toFloat(), 1), "")
    if (act.detailMetric("teAnaerobic") > 0) out += Triple("无氧效果", v4Dp(act.detailMetric("teAnaerobic").toFloat(), 1), "")
    if (act.detailMetric("cadence") > 0) {
        val steps = cat == "run" || cat == "treadmill" || cat == "walk"
        out += Triple(if (steps) "平均步频" else "平均踏频", act.detailMetric("cadence").roundToInt().toString(), if (steps) "步/分" else "rpm")
    }
    if (act.detailMetric("elevGain") > 0) out += Triple("累计爬升", act.detailMetric("elevGain").roundToInt().toString(), "m")
    if (act.detailMetric("vo2") > 0) out += Triple("最大摄氧量", v4Dp(act.detailMetric("vo2").toFloat(), 0), "ml/kg")
    if (out.isEmpty()) {
        out += Triple("训练时长", "—", "")
        out += Triple("距离", "—", "")
        out += Triple("平均心率", "—", "bpm")
    }
    return out
}

internal fun lapLabel(lap: JSONObject, index: Int): String {
    val name = lap.optString("name", "")
    return when (lap.optString("intensityType").ifBlank { name }.uppercase()) {
        "WARMUP", "WARM_UP" -> "热身"
        "COOLDOWN", "COOL_DOWN" -> "冷身"
        "REST", "RECOVERY" -> "恢复"
        "INTERVAL", "WORK" -> "快段"
        else -> name.ifBlank { "分段 ${index + 1}" }
    }
}

// Keep the rendered snapshot while a child page is on top. Restoring the list against
// a temporary summary would clamp its scroll position before charts and laps reappear.
internal class DetailVisit(private val summary: JSONObject) {
    var state by mutableStateOf(ActivityDetailState(summary, loading = true))
        private set
    private var loadedConnection: Boolean? = null

    suspend fun load(loader: ActivityDetailLoader, connected: Boolean, force: Boolean = false) {
        if (!force && !state.loading && loadedConnection == connected) return
        loader.load(summary, connected, force = force) {
            state = it
            loadedConnection = connected
        }
    }
}

@Composable
internal fun V4ActivityDetailScreen(
    visit: DetailVisit,
    loader: ActivityDetailLoader,
    connected: Boolean,
    dark: Boolean,
    backdrop: LayerBackdrop?,
    lthr: Int
) {
    val c = MiuixTheme.colorScheme
    var request by remember(visit) { mutableIntStateOf(0) }
    val result = visit.state
    LaunchedEffect(visit, connected, request) {
        visit.load(loader, connected, force = request > 0)
    }
    val d = result.detail
    val loading = result.loading
    val act = d.optJSONObject("activity") ?: d
    val cat = v4ActivityCat(act)
    val samples = d.optJSONArray("samples") ?: JSONArray()
    val route = d.optJSONArray("route") ?: JSONArray()
    val splits = d.optJSONArray("splits") ?: JSONArray()
    val sets = d.optJSONArray("exerciseSets") ?: JSONArray()
    val strength = if (sets.length() > 0) key(sets) {
        produceState<StrengthReport?>(null) {
            value = withContext(Dispatchers.Default) { strengthReport(sets) }
        }.value
    } else null
    val series = remember(d) { ActivitySeries(samples) }
    val zones = remember(d, lthr) { v4Zones(d, series, lthr) }
    val labels = remember(series) {
        if (!series.timed || series.seconds.size < 2) emptyList() else {
            val start = series.seconds.first()
            val end = series.seconds.last()
            listOf(start, (start + end) / 2, end).map { v4TimeClock(it) }
        }
    }
    val hrMM = series.heartRate.bounds
    val paceMM = series.pace.bounds
    val cadMM = series.cadence.bounds
    val isRun = cat == "run" || cat == "treadmill"
    val isElliptical = cat == "elliptical"
    val hasLapCadence = remember(d, isElliptical) {
        (isElliptical || isRun) && (0 until splits.length()).any { (splits.optJSONObject(it)?.detailMetric("cadence") ?: 0.0) > 0 }
    }

    val kpis = remember(act) { v4DetailKpis(act) }
    val hasPerformanceDetail = hrMM != null || zones.isNotEmpty() || (isRun && paceMM != null) || cadMM != null
    val hasContext = route.length() >= 2 || splits.length() > 0 || (strength != null && strength.count > 0)
    LazyColumn(
        Modifier.fillMaxSize().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        item(key = "overview") {
            ActivityOverviewSection(act, cat, dark, result.notice, result.failed)
        }
        item(key = "performance") {
            PerformanceSection(
                dark = dark,
                kpis = kpis,
                kpiKey = act.optString("id"),
                series = series,
                labels = labels,
                zones = zones,
                hrRange = hrMM,
                paceRange = paceMM,
                cadenceRange = cadMM,
                showPace = isRun,
                cadenceSteps = isRun || cat == "walk",
                cadenceUnit = if (isRun || cat == "walk") "步/分" else "rpm",
                rightAction = when {
                    !connected -> null
                    loading -> "加载中…"
                    result.failed -> "重试"
                    else -> "刷新明细"
                },
                onRight = if (loading || !connected) null else ({ request++ })
            )
        }
        if (hasContext) {
            item(key = "context") {
                ContextSection(
                    dark = dark,
                    actId = act.optString("id"),
                    route = route,
                    splits = splits,
                    isRun = isRun,
                    isElliptical = isElliptical,
                    hasLapCadence = hasLapCadence,
                    strength = strength
                )
            }
        }
        if (!hasPerformanceDetail && !hasContext && !loading && !result.failed) {
            item(key = "empty") {
                Text("暂无更多训练明细", color = c.onBackgroundVariant, style = PaceT.Meta)
            }
        }
    }
}
