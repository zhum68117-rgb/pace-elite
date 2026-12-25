package com.pace.elite

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import java.time.LocalDate

/**
 * Secondary form screens (profile, onboarding, template, AI coach, backup, recovery, override),
 * rebuilt as Screen → Section → Item/Atom. State, callbacks and navigation are unchanged; only the
 * layout now follows the Nothing scale: section header + hairline rows + one filled action.
 */

@Composable
fun V4ProfileScreen(
    profile: Profile,
    dark: Boolean,
    backdrop: LayerBackdrop?,
    garmin: JSONObject,
    syncing: Boolean,
    todayIso: String,
    onSync: () -> Unit,
    onSave: (Profile) -> Unit
) {
    var name by remember { mutableStateOf(profile.name) }
    var goal by remember { mutableStateOf(profile.goal) }
    var goalDate by remember { mutableStateOf(profile.goalDate) }
    var mode by remember { mutableStateOf(profile.mode) }
    var injury by remember { mutableStateOf(profile.injury) }
    var lthr by remember { mutableStateOf(profile.lthr.toString()) }
    var baseRhr by remember { mutableStateOf(profile.baseRhr.toString()) }
    var baseHrv by remember { mutableStateOf(profile.baseHrv.toString()) }
    var startDate by remember { mutableStateOf(profile.startDate) }
    var resBase by remember { mutableStateOf(profile.resBase.toString()) }
    var longDay by remember { mutableStateOf(profile.longDay) }
    var qualityDay by remember { mutableStateOf(profile.qualityDay) }
    var trainDays by remember { mutableStateOf(profile.trainDays.toSet()) }

    val connected = garmin.optBoolean("connected")
    val draft = remember(garmin, todayIso) { garminProfileDraft(garmin, LocalDate.parse(todayIso)) }
    val lastSync = garmin.optString("lastSync").take(16)
    val issue = garmin.optString("error")
    val canFill = listOfNotNull(draft.rhr, draft.hrv, draft.name, draft.lthr).isNotEmpty()
    var filled by remember(draft) { mutableStateOf(false) }
    var excluded by remember(draft) { mutableStateOf(emptySet<String>()) }
    val changes = listOfNotNull(
        draft.name?.let { ProfileChange("name", "姓名", name, it, "") },
        draft.lthr?.let { ProfileChange("lthr", "阈值心率", lthr, it.toString(), "跑步 · bpm") },
        draft.rhr?.let { ProfileChange("rhr", "静息心率", baseRhr, it.toString(), "${draft.rhrDays} 天 · bpm") },
        draft.hrv?.let { ProfileChange("hrv", "HRV", baseHrv, it.toString(), "${draft.hrvDays} 天 · ms") },
    )
    val missing = listOfNotNull(
        if (draft.rhr == null) "静息心率 ${draft.rhrDays}/7 天" else null,
        if (draft.hrv == null) "HRV ${draft.hrvDays}/7 天" else null,
    )
    val choice = weekChoices(trainDays, longDay, qualityDay)
    val candidate = profile.copy(
        onboarded = true, name = name.trim(), goal = goal.trim(), goalDate = goalDate.trim(),
        injury = injury.trim(), mode = mode,
        lthr = lthr.toIntOrNull() ?: 0, baseRhr = baseRhr.toIntOrNull() ?: 0, baseHrv = baseHrv.toIntOrNull() ?: 0,
        startDate = startDate.trim(), resBase = resBase.toIntOrNull() ?: 0,
        trainDays = trainDays.toList().sorted(), longDay = choice.long ?: -1, qualityDay = choice.quality ?: -1
    )
    val problem = profileProblem(candidate)
    val hint = when {
        problem != null -> problem
        goalDate.trim() < todayIso -> "目标日期已过，保存后本期计划将结束。"
        startDate.trim() == goalDate.trim() -> "开始日与目标日相同，仅显示目标日。"
        else -> null
    }
    val scheduleHint = when (trainDays.size) {
        0 -> "未选择训练日，默认安排全休。"
        1 -> "每周只选一天时，不单独安排质量课。"
        else -> "灰色为不可选日期。长课日与质量课日分开安排。"
    }

    LazyColumn(
        Modifier.fillMaxSize().imePadding().navigationBarsPadding().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        item(key = "sync") {
            ProfileSyncSection(
                dark = dark, connected = connected, lastSync = lastSync, issue = issue, syncing = syncing,
                canFill = canFill, changes = changes, excluded = excluded, filled = filled, missing = missing,
                onToggle = { change, include ->
                    excluded = if (include) excluded - change.key else excluded + change.key
                    filled = false
                },
                onFill = {
                    changes.filter { it.key !in excluded && it.current != it.next }.forEach { change ->
                        when (change.key) {
                            "name" -> name = change.next
                            "lthr" -> lthr = change.next
                            "rhr" -> baseRhr = change.next
                            "hrv" -> baseHrv = change.next
                        }
                    }
                    filled = true
                },
                onSync = onSync
            )
        }
        item(key = "basics") {
            ProfileBasicsSection(
                dark = dark, name = name, goal = goal, goalDate = goalDate, mode = mode, injury = injury,
                onName = { name = it }, onGoal = { goal = it }, onGoalDate = { goalDate = it },
                onMode = { mode = it }, onInjury = { injury = it }
            )
        }
        item(key = "baseline") {
            ProfileBaselineSection(
                dark = dark, lthr = lthr, baseRhr = baseRhr, baseHrv = baseHrv, resBase = resBase,
                onLthr = { lthr = it }, onBaseRhr = { baseRhr = it }, onBaseHrv = { baseHrv = it }, onResBase = { resBase = it }
            )
        }
        item(key = "schedule") {
            ProfileScheduleSection(
                dark = dark, startDate = startDate, onStartDate = { startDate = it },
                trainDays = trainDays, choice = choice,
                onToggleDay = { index -> trainDays = if (index in trainDays) trainDays - index else trainDays + index },
                onLongDay = { index ->
                    if (index == choice.quality) qualityDay = choice.long ?: qualityDay
                    longDay = index
                },
                onQualityDay = { qualityDay = it },
                hint = scheduleHint
            ) {
                Spacer(Modifier.height(6.dp))
                if (hint != null) PaceFormNote(hint, dark, alert = problem != null)
                Spacer(Modifier.height(8.dp))
                V4Button(
                    "保存个人设置", Modifier.fillMaxWidth(), primary = true, enabled = problem == null,
                    dark = dark, dot = PaceDotGlyph.Check
                ) {
                    filled = false
                    onSave(candidate)
                }
                Spacer(Modifier.height(4.dp))
                PaceFormNote("修改保存后会重新计算本周期训练安排。", dark)
            }
        }
    }
}

/**
 * 首次启动引导：不预置任何个人信息，每一项都要用户自己填完才能进入。
 * 填完保存后 onboarded=true，主界面才可见。
 */
@Composable
fun V4OnboardingScreen(
    dark: Boolean,
    todayIso: String,
    initial: Profile,
    onDone: (Profile) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var goal by remember { mutableStateOf(initial.goal) }
    var goalDate by remember { mutableStateOf(initial.goalDate) }
    var mode by remember { mutableStateOf(initial.mode) }
    var injury by remember { mutableStateOf(initial.injury) }
    var lthr by remember { mutableStateOf(if (initial.lthr > 0) initial.lthr.toString() else "") }
    var baseRhr by remember { mutableStateOf(if (initial.baseRhr > 0) initial.baseRhr.toString() else "") }
    var baseHrv by remember { mutableStateOf(if (initial.baseHrv > 0) initial.baseHrv.toString() else "") }
    var resBase by remember { mutableStateOf(if (initial.resBase > 0) initial.resBase.toString() else "") }
    var startDate by remember { mutableStateOf(initial.startDate) }
    var trainDays by remember { mutableStateOf(initial.trainDays.toSet()) }
    var longDay by remember { mutableStateOf(initial.longDay) }
    var qualityDay by remember { mutableStateOf(initial.qualityDay) }

    val choice = weekChoices(trainDays, longDay, qualityDay)
    val candidate = initial.copy(
        onboarded = true, name = name.trim(), goal = goal.trim(), goalDate = goalDate.trim(),
        injury = injury.trim(), mode = mode,
        lthr = lthr.toIntOrNull() ?: 0, baseRhr = baseRhr.toIntOrNull() ?: 0, baseHrv = baseHrv.toIntOrNull() ?: 0,
        startDate = startDate.trim(), resBase = resBase.toIntOrNull() ?: 0,
        trainDays = trainDays.toList().sorted(), longDay = choice.long ?: -1, qualityDay = choice.quality ?: -1
    )
    val problem = profileProblem(candidate)
    val checks = listOf(
        name.isNotBlank(),
        goal.isNotBlank(),
        goalDate.isNotBlank(),
        mode.isNotBlank(),
        injury.isNotBlank(),
        (lthr.toIntOrNull() ?: 0) > 0,
        (baseRhr.toIntOrNull() ?: 0) > 0,
        (baseHrv.toIntOrNull() ?: 0) > 0,
        (resBase.toIntOrNull() ?: 0) > 0,
        startDate.isNotBlank(),
        trainDays.isNotEmpty()
    )
    val completed = checks.count { it }
    val scheduleHint = when (trainDays.size) {
        0 -> "请选择可训练日"
        1 -> "每周一天时不安排质量课"
        else -> ""
    }

    Box(Modifier.fillMaxSize()) {
        PaceBackground(Modifier.matchParentSize(), dark, 0)
        LazyColumn(
            Modifier.fillMaxSize().imePadding().navigationBarsPadding().statusBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 44.dp),
            verticalArrangement = Arrangement.spacedBy(32.dp)
        ) {
            item(key = "intro") { OnboardingIntroSection(dark, completed, checks.size) }
            item(key = "basics") {
                ProfileBasicsSection(
                    dark = dark, name = name, goal = goal, goalDate = goalDate, mode = mode, injury = injury,
                    onName = { name = it }, onGoal = { goal = it }, onGoalDate = { goalDate = it },
                    onMode = { mode = it }, onInjury = { injury = it }
                )
            }
            item(key = "baseline") {
                ProfileBaselineSection(
                    dark = dark, lthr = lthr, baseRhr = baseRhr, baseHrv = baseHrv, resBase = resBase,
                    onLthr = { lthr = it }, onBaseRhr = { baseRhr = it }, onBaseHrv = { baseHrv = it }, onResBase = { resBase = it }
                )
            }
            item(key = "schedule") {
                ProfileScheduleSection(
                    dark = dark, startDate = startDate, onStartDate = { startDate = it },
                    trainDays = trainDays, choice = choice,
                    onToggleDay = { index -> trainDays = if (index in trainDays) trainDays - index else trainDays + index },
                    onLongDay = { index ->
                        if (index == choice.quality) qualityDay = choice.long ?: qualityDay
                        longDay = index
                    },
                    onQualityDay = { qualityDay = it },
                    hint = scheduleHint
                ) {
                    if (problem != null) {
                        Spacer(Modifier.height(4.dp))
                        PaceFormNote(problem, dark, alert = true)
                    }
                    if (goalDate.trim().isNotEmpty() && goalDate.trim() < todayIso) {
                        PaceFormNote("目标日期已过，保存后本期计划将结束。", dark)
                    }
                    Spacer(Modifier.height(10.dp))
                    V4Button(
                        "完成并开始使用", Modifier.fillMaxWidth(), primary = true, enabled = problem == null,
                        dark = dark, dot = PaceDotGlyph.Check
                    ) { onDone(candidate) }
                }
            }
        }
    }
}

@Composable
fun V4TemplateScreen(
    template: TemplatePlan,
    dark: Boolean,
    backdrop: LayerBackdrop?,
    onSave: (TemplatePlan) -> Unit
) {
    var e1 by remember { mutableStateOf(template.e1Min.toString()) }
    var e2 by remember { mutableStateOf(template.e2Min.toString()) }
    var longMin by remember { mutableStateOf(template.longMin.toString()) }
    var z3 by remember { mutableStateOf(template.z3Min.toString()) }
    var reps by remember { mutableStateOf(template.reps.toString()) }
    var work by remember { mutableStateOf(template.workMin.toString()) }
    var rest by remember { mutableStateOf(template.restMin.toString()) }
    var pulsesReps by remember { mutableStateOf(template.pulsesReps.toString()) }
    var pulsesWork by remember { mutableStateOf(template.pulsesWorkMin.toString()) }
    var pulsesRest by remember { mutableStateOf(template.pulsesRestMin.toString()) }
    var saved by remember { mutableStateOf(false) }
    LazyColumn(
        Modifier.fillMaxSize().imePadding().navigationBarsPadding().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        item(key = "aerobic") {
            TemplateAerobicSection(
                dark = dark, e1 = e1, e2 = e2, longMin = longMin, z3 = z3,
                onE1 = { e1 = it; saved = false }, onE2 = { e2 = it; saved = false },
                onLongMin = { longMin = it; saved = false }, onZ3 = { z3 = it; saved = false }
            )
        }
        item(key = "interval") {
            TemplateIntervalSection(
                dark = dark, reps = reps, work = work, rest = rest,
                onReps = { reps = it; saved = false }, onWork = { work = it; saved = false }, onRest = { rest = it; saved = false }
            )
        }
        item(key = "pulses") {
            TemplatePulsesSection(
                dark = dark, reps = pulsesReps, work = pulsesWork, rest = pulsesRest,
                onReps = { pulsesReps = it; saved = false }, onWork = { pulsesWork = it; saved = false }, onRest = { pulsesRest = it; saved = false }
            )
        }
        item(key = "save") {
            Column(Modifier.fillMaxWidth()) {
                V4Button(
                    if (saved) "已保存" else "保存模板", Modifier.fillMaxWidth(), primary = true,
                    dark = dark, dot = PaceDotGlyph.Check
                ) {
                    onSave(TemplatePlan(
                        e1Min = e1.toIntOrNull() ?: template.e1Min, e2Min = e2.toIntOrNull() ?: template.e2Min,
                        longMin = longMin.toIntOrNull() ?: template.longMin, z3Min = z3.toIntOrNull() ?: template.z3Min,
                        reps = reps.toIntOrNull() ?: template.reps, workMin = work.toIntOrNull() ?: template.workMin,
                        restMin = rest.toIntOrNull() ?: template.restMin,
                        pulsesReps = (pulsesReps.toIntOrNull() ?: template.pulsesReps).coerceIn(3, 30),
                        pulsesWorkMin = (pulsesWork.toIntOrNull() ?: template.pulsesWorkMin).coerceIn(1, 5),
                        pulsesRestMin = (pulsesRest.toIntOrNull() ?: template.pulsesRestMin).coerceIn(1, 5)
                    ))
                    saved = true
                }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    PaceTextAction("恢复默认", dark) {
                        val d = TemplatePlan()
                        e1 = d.e1Min.toString(); e2 = d.e2Min.toString(); longMin = d.longMin.toString(); z3 = d.z3Min.toString()
                        reps = d.reps.toString(); work = d.workMin.toString(); rest = d.restMin.toString()
                        pulsesReps = d.pulsesReps.toString(); pulsesWork = d.pulsesWorkMin.toString(); pulsesRest = d.pulsesRestMin.toString()
                        onSave(d); saved = true
                    }
                }
                Spacer(Modifier.height(4.dp))
                PaceFormNote("模板只影响后续生成的计划；已手动修改的日期保持覆盖。", dark)
            }
        }
    }
}

@Composable
internal fun V4AiScreen(
    store: PaceStore,
    dark: Boolean,
    backdrop: LayerBackdrop?,
    profile: Profile,
    planRunner: CoachPlanRunner,
    todayIso: String,
    onToast: (String) -> Unit
) {
    val ai = store.data.optJSONObject("ai") ?: JSONObject()
    var baseUrl by remember { mutableStateOf(ai.optString("baseUrl", "https://api.deepseek.com/v1")) }
    var model by remember { mutableStateOf(ai.optString("model", "deepseek-chat")) }
    var apiKey by remember { mutableStateOf(store.aiKey()) }
    var autoAdjust by remember { mutableStateOf(ai.optBoolean("autoAdjust", false)) }
    var thinkLevel by remember { mutableStateOf(ThinkLevel.of(ai.optString("thinkLevel", "mid"))) }
    var webSearch by remember { mutableStateOf(ai.optBoolean("webSearch", true)) }
    var asking by remember { mutableStateOf(false) }
    val busy = asking || planRunner.busy
    var saved by remember { mutableStateOf(false) }
    val canPlan = profile.canSchedule(todayIso)
    var answer by remember(todayIso, canPlan) { mutableStateOf(if (canPlan) store.data.optString("aiSummary", "") else "") }
    val scope = rememberCoroutineScope()
    val template = store.template()
    val coach = store.data.optJSONObject("coach") ?: JSONObject()
    val currentCode = if (TrainingSafety.inRehab(profile)) "rehab_return" else coach.optString("model", "").ifBlank { CoachKnowledge.inferModel(profile, store.data) }
    val currentPreset = CoachKnowledge.preset(currentCode)
    val todayDay = remember(store.data, todayIso) {
        PlanEngine.generateWeeks(profile, template, store.data).dayForDate(todayIso) ?: profile.dateNotice(todayIso, store.data)
    }

    LaunchedEffect(planRunner.message) {
        if (canPlan && planRunner.message.isNotBlank()) answer = planRunner.message + "\n" + store.data.optString("aiSummary", "")
    }

    fun appendLog(role: String, text: String) {
        store.mutate { st ->
            val arr = st.optJSONArray("aiLog") ?: JSONArray().also { st.put("aiLog", it) }
            arr.put(JSONObject().put("role", role).put("text", text))
            while (arr.length() > 40) arr.remove(0)
        }
    }
    fun persistConfig() {
        val blob = SecretStore.encrypt(apiKey)   // API Key 只以 Keystore 密文落盘
        store.mutate { st ->
            val cfg = st.optJSONObject("ai") ?: JSONObject().also { st.put("ai", it) }
            cfg.put("baseUrl", baseUrl); cfg.put("model", model); cfg.put("autoAdjust", autoAdjust)
            cfg.put("apiKey", blob)
        }
    }
    fun saveConfig() {
        persistConfig()
        saved = true
        onToast("AI 配置已保存")
    }
    fun ask(prompt: String, systemPrompt: String, onDone: (String) -> Unit) {
        if (apiKey.isBlank()) { answer = "请先填写并保存 API Key"; return }
        persistConfig()
        asking = true
        scope.launch {
            try {
                val url = baseUrl.trimEnd('/') + "/chat/completions"
                val raw = withContext(Dispatchers.IO) { GarminService.postChatPublic(url, apiKey, model, systemPrompt, prompt) }
                val txt = CoachMemory.strip(raw)
                answer = txt
                onDone(txt)
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (e: Exception) {
                answer = "AI 调用失败。" + coachError(e)
            } finally {
                asking = false
            }
        }
    }

    val aiEnabled = canPlan && apiKey.isNotBlank() && !busy
    val suggestion = store.planSuggestion()
    val beliefs = remember(store.data) {
        CoachMemory.list(store.data).sortedWith(
            compareByDescending<JSONObject> { it.optString("status", "active") != "retired" }
                .thenByDescending { it.optInt("confidence", 0) }
        )
    }
    LazyColumn(
        Modifier.fillMaxSize().imePadding().navigationBarsPadding().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        item(key = "access") {
            AiAccessSection(
                dark = dark, baseUrl = baseUrl, model = model, apiKey = apiKey, autoAdjust = autoAdjust, saved = saved,
                thinkLevel = thinkLevel, webSearch = webSearch,
                onBaseUrl = { baseUrl = it; saved = false },
                onModel = { model = it; saved = false },
                onApiKey = { apiKey = it; saved = false },
                onAutoAdjust = { autoAdjust = it; saved = false },
                onThinkLevel = { v ->
                    thinkLevel = v
                    store.mutate { st ->
                        val cfg = st.optJSONObject("ai") ?: JSONObject().also { st.put("ai", it) }
                        cfg.put("thinkLevel", v.key)
                    }
                },
                onWebSearch = { v ->
                    webSearch = v
                    store.mutate { st ->
                        val cfg = st.optJSONObject("ai") ?: JSONObject().also { st.put("ai", it) }
                        cfg.put("webSearch", v)
                    }
                },
                onSave = { saveConfig() }
            )
        }
        if (suggestion != null) {
            item(key = "suggestion") {
                AiSuggestionSection(
                    dark = dark, suggestion = suggestion,
                    onApply = {
                        var msg = ""
                        store.mutate { msg = CoachPlanCodec.applySuggestion(it, profile) }
                        onToast(msg)
                    },
                    onDismiss = { store.clearPlanSuggestion(); onToast("已丢弃 AI 建议") }
                )
            }
        }
        item(key = "model") {
            AiModelSection(
                dark = dark, canPlan = canPlan, notice = todayDay.dynDetail,
                presetName = currentPreset.name, presetSummary = currentPreset.summary,
                reason = coach.optString("modelReason", ""), busy = busy, enabled = aiEnabled,
                primary = suggestion == null,
                onInit = { persistConfig(); planRunner.start(manual = true, initialize = true, notify = onToast) },
                onLocalRefresh = {
                    val msg = CoachKnowledge.localAdapt(store, profile, template, todayIso)
                    answer = msg
                    onToast(msg)
                }
            )
        }
        item(key = "beliefs") {
            AiBeliefsSection(
                dark = dark, beliefs = beliefs,
                onDelete = { id -> store.mutate { st -> CoachMemory.remove(st, id) } },
                onClear = { store.mutate { st -> CoachMemory.clear(st) } }
            )
        }
        item(key = "today") {
            AiTodaySection(
                dark = dark, canPlan = canPlan, scheduleTitle = todayDay.calendarTitle,
                workout = todayDay.workoutDescription, dynDetail = todayDay.dynDetail,
                busy = busy, aiEnabled = aiEnabled, answer = answer,
                onAdjust = { persistConfig(); planRunner.start(manual = true, initialize = false, notify = onToast) },
                onAdvice = {
                    if (todayDay.dynStatus in setOf("red", "amber")) {
                        answer = todayDay.dynDetail + "\n" + todayDay.items.firstOrNull()?.note.orEmpty()
                    } else {
                        val prompt = CoachKnowledge.buildContext(store.data, profile, template, todayIso, "今日训练建议 恢复 强度 怎么练") +
                            "\n【任务】请结合以上全部数据，给出简洁可执行的今日训练与恢复建议（3条以内），不做医疗诊断。"
                        ask(prompt, CoachKnowledge.chatSystemPrompt()) { txt ->
                            store.mutate { it.put("aiSummary", txt) }
                            appendLog("coach", "今日建议：\n$txt")
                            onToast("今日建议已更新")
                        }
                    }
                }
            )
        }
        item(key = "note") {
            PaceFormNote("知识库基于 Bompa 周期化、Daniels 跑步、NSCA 速度与爆发力、运动康复与近年双阈值/HRV 文献（证据 A/B/C 分级）。教练对话在输入框上方可切换思考强度（低/中/高）与联网：联网时检索 Europe PMC / OpenAlex 免费文献并校验引用，无网或 0 命中自动退回本地知识卡。API Key 仅保存在本机；建议不构成医疗诊断。", dark)
        }
    }
}

@Composable
fun V4DataScreen(
    store: PaceStore,
    dark: Boolean,
    backdrop: LayerBackdrop?,
    onClearSession: () -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    var text by remember { mutableStateOf(store.exportState()) }
    var confirmReset by remember { mutableStateOf(false) }
    var snapshotDay by remember { mutableStateOf(store.latestSnapshotDay()) }

    fun importRaw(raw: String) {
        if (store.importState(raw)) {
            text = store.exportState()
            onClearSession(); onToast("已导入，请重新连接佳明")
        } else onToast("JSON 格式不正确")
    }

    // 系统文件选择器：导出 / 导入 .json 备份文件（不依赖剪贴板）。
    val exportFile = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            context.contentResolver.openOutputStream(uri)?.use { it.write(store.exportState().toByteArray()) }
            onToast("已导出备份文件")
        } catch (_: Exception) {
            onToast("导出失败")
        }
    }
    val importFile = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
            importRaw(raw)
        } catch (_: Exception) {
            onToast("读取文件失败")
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().imePadding().navigationBarsPadding().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(32.dp)
    ) {
        item(key = "backup") {
            DataBackupSection(
                dark = dark, text = text, onText = { text = it },
                onCopy = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("PaceElite", store.exportState()))
                    onToast("已复制到剪贴板")
                },
                onImport = { importRaw(text) },
                snapshotDay = snapshotDay,
                onExportFile = { exportFile.launch("PaceElite-${store.latestSnapshotDay() ?: "backup"}.json") },
                onImportFile = { importFile.launch(arrayOf("application/json", "text/plain", "*/*")) },
                onRestoreSnapshot = {
                    if (store.restoreLatestSnapshot()) {
                        text = store.exportState(); confirmReset = false
                        onClearSession(); onToast("已从快照恢复，请重新连接佳明")
                    } else onToast("没有可用快照")
                }
            )
        }
        item(key = "reset") {
            DataResetSection(dark, confirmReset) {
                if (confirmReset) {
                    onClearSession(); store.resetAll(); text = store.exportState(); confirmReset = false
                    onToast("已重置本机数据")
                } else confirmReset = true
            }
        }
        item(key = "note") {
            PaceFormNote("备份不含 API Key 和佳明令牌。导入会退出佳明并关闭自动调整，请重新配置。", dark)
        }
    }
}

@Composable
fun V4DailyScreen(
    iso: String,
    record: JSONObject?,
    dark: Boolean,
    backdrop: LayerBackdrop?,
    onSave: (JSONObject) -> Unit,
    onClear: () -> Unit
) {
    LazyColumn(
        Modifier.fillMaxSize().imePadding().navigationBarsPadding().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp)
    ) {
        item {
            Column(Modifier.fillMaxWidth()) {
                PaceSectionHeader("RECOVERY · $iso", PaceDotGlyph.HealthPulse, dark)
                Spacer(Modifier.height(16.dp))
                DailyFields(iso, record, onSave, onClear)
            }
        }
    }
}

@Composable
fun V4OverrideScreen(
    iso: String,
    dark: Boolean,
    selected: String,
    options: Map<String, PlanDay>,
    onPick: (String?) -> Unit
) {
    LazyColumn(
        Modifier.fillMaxSize().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = PaceN.PageTop, bottom = 40.dp)
    ) {
        item {
            OverrideOptionsSection(dark, iso, selected, options, onPick)
        }
    }
}
