package com.pace.elite

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
import kotlin.math.max

@Composable
fun V4Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    placeholder: String = ""
) {
    val c = MiuixTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(14.dp)
    val fill by animateColorAsState(
        if (focused) c.surfaceContainerHigh.copy(alpha = .76f) else c.surfaceContainerHigh.copy(alpha = .44f),
        label = "Field fill"
    )
    val line by animateColorAsState(
        if (focused) c.primary else c.outline.copy(alpha = .62f),
        label = "Field border"
    )
    val lineWidth by animateDpAsState(if (focused) 1.25.dp else 1.dp, label = "Field border width")
    Column(modifier.padding(vertical = 5.dp)) {
        Row(
            Modifier.padding(start = 2.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label,
                color = if (focused) c.primary else c.onBackgroundVariant,
                fontSize = 12.sp,
                fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Medium
            )
        }
        Box(
            Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                .clip(shape)
                .background(fill)
                .border(lineWidth, line, shape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty() && placeholder.isNotEmpty()) {
                Text(placeholder, color = c.onBackgroundVariant.copy(alpha = 0.56f), fontSize = 14.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = singleLine,
                interactionSource = interaction,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                visualTransformation = if (keyboardType == KeyboardType.Password) androidx.compose.ui.text.input.PasswordVisualTransformation()
                    else androidx.compose.ui.text.input.VisualTransformation.None,
                textStyle = TextStyle(color = c.onBackground, fontSize = 14.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp),
                cursorBrush = SolidColor(c.primary),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun V4PageList(content: @Composable ColumnScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize().imePadding().navigationBarsPadding().pullRebound(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 66.dp, bottom = 40.dp),
        content = { item { Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content) } }
    )
}

private fun Profile.toJson(): JSONObject = JSONObject().apply {
    put("onboarded", true); put("name", name); put("goal", goal); put("goalDate", goalDate)
    put("mode", mode); put("injury", injury); put("lthr", lthr); put("baseRhr", baseRhr)
    put("baseHrv", baseHrv); put("baseSleep", baseSleep); put("resBase", resBase)
    put("startDate", startDate); put("trainDays", JSONArray(trainDays)); put("longDay", longDay); put("qualityDay", qualityDay)
}

private fun TemplatePlan.toJson(): JSONObject = JSONObject().apply {
    put("e1Min", e1Min); put("e2Min", e2Min); put("longMin", longMin); put("z3Min", z3Min)
    put("reps", reps); put("workMin", workMin); put("restMin", restMin)
}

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
    val c = MiuixTheme.colorScheme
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
    val chosen = changes.filter { it.key !in excluded && it.current != it.next }

    V4PageList {
        FoldSection("佳明同步", icon = V4IconKind.Sync, summary = if (connected) "已连接 · $lastSync" else "连接与资料回填") {
            V4Card(dark, padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Garmin Connect 中国区", color = c.onBackground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(when {
                            syncing -> "正在读取资料和健康记录…"
                            !connected -> if (canFill) "未连接 · 显示上次记录" else "连接后可同步姓名、阈值心率和健康基准"
                            lastSync.isNotBlank() -> "上次同步 $lastSync"
                            else -> "已连接，可同步个人资料"
                        }, color = c.onBackgroundVariant, fontSize = 11.sp)
                    }
                    Spacer(Modifier.width(6.dp))
                    V4Button(when {
                        syncing -> "同步中…"
                        connected -> "同步佳明"
                        else -> "连接佳明"
                    }, primary = true, enabled = !syncing, compact = true, dark = dark, onClick = onSync)
                }
                if (issue.isNotBlank() && connected && !syncing) {
                    Text("上次同步未完整完成，下方可能包含缓存。$issue", color = c.onBackgroundVariant, fontSize = 11.sp)
                }
                if (canFill || (connected && !syncing)) {
                    Spacer(Modifier.height(12.dp))
                    if (canFill) {
                        Text("当前设置 → 佳明可用值", color = c.onBackgroundVariant, fontSize = 12.sp)
                        Spacer(Modifier.height(5.dp))
                        changes.forEach { change ->
                            ProfileChangeRow(change, change.key !in excluded) { include ->
                                excluded = if (include) excluded - change.key else excluded + change.key
                                filled = false
                            }
                        }
                    }
                    val missing = listOfNotNull(
                        if (draft.rhr == null) "静息心率 ${draft.rhrDays}/7 天" else null,
                        if (draft.hrv == null) "HRV ${draft.hrvDays}/7 天" else null,
                    )
                    if (missing.isNotEmpty()) Text("记录不足 · " + missing.joinToString("，"), color = c.onBackgroundVariant,
                        fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                    Text("基准取近 28 天的中位数，不含今天。每项至少 7 天有效记录，缺项保留原值。",
                        color = c.onBackgroundVariant, fontSize = 11.sp, lineHeight = 16.sp, modifier = Modifier.padding(vertical = 8.dp))
                    if (canFill) V4Button(when {
                        chosen.isNotEmpty() -> "填入所选资料（${chosen.size} 项）"
                        changes.all { it.key in excluded } -> "请选择要填入的资料"
                        else -> "所选资料已一致"
                    }, Modifier.fillMaxWidth(), primary = false, enabled = !syncing && chosen.isNotEmpty(), dark = dark) {
                        for (change in chosen) when (change.key) {
                            "name" -> name = change.next
                            "lthr" -> lthr = change.next
                            "rhr" -> baseRhr = change.next
                            "hrv" -> baseHrv = change.next
                        }
                        filled = true
                    }
                    if (filled) Text("已填入表单，核对后请在页面底部保存。", color = c.primary, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        FoldSection("基本资料", icon = V4IconKind.Profile, summary = "$name · $goal · $goalDate") {
            V4Card(dark, padding = 14.dp) {
                V4Field("姓名", name, { name = it }, placeholder = "你的名字")
                Text("目标预设", color = c.onBackgroundVariant, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("5km", "10km", "半马", "全马", "康复").forEach { g ->
                        PaceChoiceChip(g, selected = goal == g, onClick = { goal = g })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    V4Field("目标", goal, { goal = it }, Modifier.weight(1f))
                    V4Field("比赛 / 目标日期", goalDate, { goalDate = it }, Modifier.weight(1.2f), placeholder = "YYYY-MM-DD")
                }
                Text("训练安排到目标日前一天，目标日单独标记。", color = c.onBackgroundVariant, fontSize = 11.sp)
                Text("训练模式", color = c.onBackgroundVariant, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp))
                PaceSegmentedChoice(
                    options = listOf("elliptical" to "低冲击训练", "runwalk" to "走跑交替", "running" to "跑步训练"),
                    selected = mode,
                    onSelect = { mode = it }
                )
                V4Field("伤情/阶段", injury, { injury = it }, placeholder = "如：膝外侧肌腱康复期")
            }
        }

        FoldSection("心率与基准", icon = V4IconKind.Heart, summary = "阈值 $lthr bpm · HRV $baseHrv ms") {
            V4Card(dark, padding = 14.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    V4Field("阈值心率 LTHR", lthr, { lthr = it }, Modifier.weight(1f), KeyboardType.Number)
                    V4Field("椭圆机基准阻力", resBase, { resBase = it }, Modifier.weight(1f), KeyboardType.Number)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    V4Field("基准静息心率", baseRhr, { baseRhr = it }, Modifier.weight(1f), KeyboardType.Number)
                    V4Field("基准 HRV", baseHrv, { baseHrv = it }, Modifier.weight(1f), KeyboardType.Number)
                }
            }
        }

        val choice = weekChoices(trainDays, longDay, qualityDay)
        FoldSection("周期设置", icon = V4IconKind.Calendar, summary = "每周 ${trainDays.size} 天 · $startDate 起") {
            V4Card(dark, padding = 14.dp) {
                V4Field("计划开始日期", startDate, { startDate = it }, Modifier.fillMaxWidth(), placeholder = "YYYY-MM-DD")
                WeekChoiceRow("可训练日", trainDays, (0..6).toSet()) { index ->
                    trainDays = if (index in trainDays) trainDays - index else trainDays + index
                }
                WeekChoiceRow("长课日", setOfNotNull(choice.long), trainDays) { index ->
                    if (index == choice.quality) qualityDay = choice.long ?: qualityDay
                    longDay = index
                }
                WeekChoiceRow("质量课日", setOfNotNull(choice.quality), trainDays - setOfNotNull(choice.long)) {
                    qualityDay = it
                }
                val scheduleHint = when (trainDays.size) {
                    0 -> "未选择训练日，默认安排全休。"
                    1 -> "每周只选一天时，不单独安排质量课。"
                    else -> "灰色为不可选日期。长课日与质量课日分开安排。"
                }
                Text(scheduleHint, color = c.onBackgroundVariant, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
        val candidate = profile.copy(
            onboarded = true, name = name.trim(), goal = goal.trim(), goalDate = goalDate.trim(),
            injury = injury.trim(), mode = mode,
            lthr = lthr.toIntOrNull() ?: 0, baseRhr = baseRhr.toIntOrNull() ?: 0, baseHrv = baseHrv.toIntOrNull() ?: 0,
            startDate = startDate.trim(), resBase = resBase.toIntOrNull() ?: 0,
            trainDays = trainDays.toList().sorted(), longDay = choice.long ?: -1, qualityDay = choice.quality ?: -1
        )
        val problem = profileProblem(candidate)
        val hint = problem ?: when {
            goalDate.trim() < todayIso -> "目标日期已过，保存后本期计划将结束。"
            startDate.trim() == goalDate.trim() -> "开始日与目标日相同，仅显示目标日。"
            else -> null
        }
        if (hint != null) Text(hint, color = c.primary, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(10.dp))
        V4Button("保存个人设置", Modifier.fillMaxWidth(), primary = true, enabled = problem == null, dark = dark) {
            filled = false
            onSave(candidate)
        }
        V4FooterNote("修改保存后会重新计算本周期训练安排。")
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
    val c = MiuixTheme.colorScheme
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

    Box(Modifier.fillMaxSize()) {
        PaceBackground(Modifier.matchParentSize(), dark, 0)
        LazyColumn(
            Modifier.fillMaxSize().imePadding().navigationBarsPadding().statusBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 44.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                PaceFeaturePanel(null, dark, padding = 18.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PaceBrandMark(Modifier.size(46.dp), 14.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("PACE ELITE", color = c.onBackgroundVariant, fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold, letterSpacing = 1.8.sp,
                                fontFamily = PaceMono)
                            Text("完善个人资料", color = c.onBackground, fontSize = 24.sp,
                                fontWeight = FontWeight.Bold, letterSpacing = (-0.35).sp,
                                modifier = Modifier.padding(top = 1.dp))
                        }
                        V4TinyPill("仅存本机", c.onBackgroundVariant)
                    }
                    Spacer(Modifier.height(11.dp))
                    Text(
                        "资料没有预设值，需要你逐项填写。课表、心率区间和恢复判断都会以这里为准，保存后即可开始。",
                        color = c.onBackgroundVariant, fontSize = 12.sp, lineHeight = 19.sp
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("资料完整度", color = c.onBackgroundVariant, fontSize = 11.sp,
                            fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Text("$completed / ${checks.size}", color = c.primary, fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(7.dp))
                    PaceProgressBar(completed.toFloat() / checks.size.coerceAtLeast(1), Modifier.fillMaxWidth())
                }
            }
            item {
                FoldSection("基本资料", icon = V4IconKind.Profile, summary = "姓名 · 目标 · 伤情") {
                    V4Card(dark, padding = 16.dp) {
                        V4Field("姓名", name, { name = it }, placeholder = "你的名字")
                        V4Field("训练目标", goal, { goal = it }, placeholder = "如：10km / 半马 / 全马 / 康复")
                        Text("常用目标", color = c.onBackgroundVariant, fontSize = 11.sp,
                            modifier = Modifier.padding(top = 6.dp, bottom = 5.dp))
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            listOf("5km", "10km", "半马", "全马", "康复").forEach { g ->
                                PaceChoiceChip(g, selected = goal == g, onClick = { goal = g })
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        V4Field("比赛 / 目标日期", goalDate, { goalDate = it }, placeholder = "YYYY-MM-DD")
                        Text("训练安排到目标日前一天，目标日单独标记。", color = c.onBackgroundVariant,
                            fontSize = 11.sp, modifier = Modifier.padding(start = 2.dp))
                        Text("训练模式", color = c.onBackgroundVariant, fontSize = 11.sp,
                            modifier = Modifier.padding(top = 8.dp, bottom = 5.dp))
                        PaceSegmentedChoice(
                            options = listOf("elliptical" to "低冲击训练", "runwalk" to "走跑交替", "running" to "跑步训练"),
                            selected = mode,
                            onSelect = { mode = it }
                        )
                        Spacer(Modifier.height(3.dp))
                        V4Field("伤情 / 阶段", injury, { injury = it }, placeholder = "没有伤病请填「无伤病」")
                    }
                }
            }
            item {
                FoldSection("心率与基准", icon = V4IconKind.Heart, summary = "阈值心率 · 静息心率 · HRV") {
                    V4Card(dark, padding = 16.dp) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            V4Field("阈值心率 LTHR", lthr, { lthr = it }, Modifier.weight(1f), KeyboardType.Number, placeholder = "bpm")
                            V4Field("基准静息心率", baseRhr, { baseRhr = it }, Modifier.weight(1f), KeyboardType.Number, placeholder = "bpm")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            V4Field("基准 HRV", baseHrv, { baseHrv = it }, Modifier.weight(1f), KeyboardType.Number, placeholder = "ms")
                            V4Field("椭圆机基准阻力", resBase, { resBase = it }, Modifier.weight(1f), KeyboardType.Number, placeholder = "0–30")
                        }
                    }
                }
            }
            item {
                FoldSection("周期设置", icon = V4IconKind.Calendar, summary = "每周 ${trainDays.size} 天 · $startDate 起") {
                    V4Card(dark, padding = 16.dp) {
                        V4Field("计划开始日期", startDate, { startDate = it }, Modifier.fillMaxWidth(), placeholder = "YYYY-MM-DD")
                        WeekChoiceRow("可训练日", trainDays, (0..6).toSet()) { index ->
                            trainDays = if (index in trainDays) trainDays - index else trainDays + index
                        }
                        WeekChoiceRow("长课日", setOfNotNull(choice.long), trainDays) { index ->
                            if (index == choice.quality) qualityDay = choice.long ?: qualityDay
                            longDay = index
                        }
                        WeekChoiceRow("质量课日", setOfNotNull(choice.quality), trainDays - setOfNotNull(choice.long)) {
                            qualityDay = it
                        }
                        val scheduleHint = when (trainDays.size) {
                            0 -> "请先选择每周哪几天可以训练。"
                            1 -> "每周只选一天时，不单独安排质量课。"
                            else -> "灰色为不可选日期。长课日与质量课日分开安排。"
                        }
                        Text(scheduleHint, color = c.onBackgroundVariant, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
            item {
                if (problem != null) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(c.surfaceContainerHigh.copy(alpha = .55f))
                            .border(.75.dp, c.outline.copy(alpha = .55f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(6.dp).clip(RoundedCornerShape(50)).background(c.primary))
                        Spacer(Modifier.width(9.dp))
                        Text(problem, color = c.onBackgroundVariant, fontSize = 12.sp, lineHeight = 18.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                }
                V4Button("完成并开始使用", Modifier.fillMaxWidth(), primary = true, enabled = problem == null, dark = dark) {
                    onDone(candidate)
                }
                if (goalDate.trim().isNotEmpty() && goalDate.trim() < todayIso) {
                    Text("目标日期已过，保存后本期计划将结束。", color = c.primary, fontSize = 12.sp,
                        modifier = Modifier.padding(top = 8.dp, start = 4.dp))
                }
                Text("所有资料只保存在本机，可随时在「我的 → 个人资料」修改。",
                    color = c.onBackgroundVariant.copy(alpha = .82f), fontSize = 11.sp,
                    modifier = Modifier.padding(top = 10.dp, start = 4.dp, end = 4.dp))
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
    val c = MiuixTheme.colorScheme
    var e1 by remember { mutableStateOf(template.e1Min.toString()) }
    var e2 by remember { mutableStateOf(template.e2Min.toString()) }
    var longMin by remember { mutableStateOf(template.longMin.toString()) }
    var z3 by remember { mutableStateOf(template.z3Min.toString()) }
    var reps by remember { mutableStateOf(template.reps.toString()) }
    var work by remember { mutableStateOf(template.workMin.toString()) }
    var rest by remember { mutableStateOf(template.restMin.toString()) }
    var saved by remember { mutableStateOf(false) }
    V4PageList {
        FoldSection("有氧时长", icon = V4IconKind.Run, summary = "E1 $e1 分钟 · E2 $e2 分钟") {
            V4Card(dark, padding = 14.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    V4Field("E1 时长 min", e1, { e1 = it; saved = false }, Modifier.weight(1f), KeyboardType.Number)
                    V4Field("E2 时长 min", e2, { e2 = it; saved = false }, Modifier.weight(1f), KeyboardType.Number)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    V4Field("长课 min", longMin, { longMin = it; saved = false }, Modifier.weight(1f), KeyboardType.Number)
                    V4Field("长课 Z3 min", z3, { z3 = it; saved = false }, Modifier.weight(1f), KeyboardType.Number)
                }
            }
        }
        FoldSection("阈值间歇", icon = V4IconKind.Heart, summary = "$reps 组 · 每组 $work 分钟") {
            V4Card(dark, padding = 14.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    V4Field("阈值组数", reps, { reps = it; saved = false }, Modifier.weight(1f), KeyboardType.Number)
                    V4Field("每组 min", work, { work = it; saved = false }, Modifier.weight(1f), KeyboardType.Number)
                    V4Field("休息 min", rest, { rest = it; saved = false }, Modifier.weight(1f), KeyboardType.Number)
                }
            }
        }
        V4Card(dark, padding = 14.dp) {
            V4Button(if (saved) "已保存" else "保存模板", Modifier.fillMaxWidth(), primary = true, dark = dark) {
                onSave(TemplatePlan(
                    e1Min = e1.toIntOrNull() ?: template.e1Min, e2Min = e2.toIntOrNull() ?: template.e2Min,
                    longMin = longMin.toIntOrNull() ?: template.longMin, z3Min = z3.toIntOrNull() ?: template.z3Min,
                    reps = reps.toIntOrNull() ?: template.reps, workMin = work.toIntOrNull() ?: template.workMin,
                    restMin = rest.toIntOrNull() ?: template.restMin
                ))
                saved = true
            }
            Spacer(Modifier.height(8.dp))
            V4Button("恢复默认", Modifier.fillMaxWidth(), primary = false, dark = dark) {
                val d = TemplatePlan()
                e1 = d.e1Min.toString(); e2 = d.e2Min.toString(); longMin = d.longMin.toString(); z3 = d.z3Min.toString()
                reps = d.reps.toString(); work = d.workMin.toString(); rest = d.restMin.toString()
                onSave(d); saved = true
            }
        }
        V4FooterNote("模板只影响后续生成的计划；已手动修改的日期保持覆盖。")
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
    val c = MiuixTheme.colorScheme
    val ai = store.data.optJSONObject("ai") ?: JSONObject()
    var baseUrl by remember { mutableStateOf(ai.optString("baseUrl", "https://api.deepseek.com/v1")) }
    var model by remember { mutableStateOf(ai.optString("model", "deepseek-chat")) }
    var apiKey by remember { mutableStateOf(ai.optString("apiKey", "")) }
    var autoAdjust by remember { mutableStateOf(ai.optBoolean("autoAdjust", false)) }
    var question by remember { mutableStateOf("") }
    val predictionQuery = remember(question) { asksForRacePrediction(question) }
    var showPrediction by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    val busy = asking || planRunner.busy
    var saved by remember { mutableStateOf(false) }
    var chatReply by remember { mutableStateOf("") }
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
        store.mutate { st ->
            st.put("ai", JSONObject().apply {
                put("baseUrl", baseUrl); put("model", model); put("apiKey", apiKey); put("autoAdjust", autoAdjust)
            })
        }
    }
    fun saveConfig() {
        persistConfig()
        saved = true
        onToast("AI 配置已保存")
    }
    fun ask(prompt: String, systemPrompt: String, chat: Boolean = false, onDone: (String) -> Unit) {
        fun display(message: String) {
            if (chat) chatReply = message else answer = message
        }
        if (apiKey.isBlank()) { display("请先填写并保存 API Key"); return }
        persistConfig()
        asking = true
        scope.launch {
            try {
                val url = baseUrl.trimEnd('/') + "/chat/completions"
                val txt = withContext(Dispatchers.IO) { GarminService.postChatPublic(url, apiKey, model, systemPrompt, prompt) }
                display(txt)
                onDone(txt)
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (e: Exception) {
                display("AI 调用失败。" + coachError(e))
            } finally {
                asking = false
            }
        }
    }

    V4PageList {
        FoldSection("AI 接入配置", icon = V4IconKind.Ai, initiallyOpen = apiKey.isBlank(), summary = if (apiKey.isBlank()) "未配置" else model) {
            V4Card(dark, padding = 14.dp) {
                V4Field("API Base URL", baseUrl, { baseUrl = it; saved = false }, placeholder = "https://api.deepseek.com/v1")
                V4Field("模型", model, { model = it; saved = false }, placeholder = "deepseek-chat")
                V4Field("API Key（仅保存在本机）", apiKey, { apiKey = it; saved = false }, keyboardType = KeyboardType.Password, placeholder = "sk-...")
                Row(
                    Modifier.fillMaxWidth().elasticPress(depth = .02f).clip(RoundedCornerShape(12.dp)).clickable { autoAdjust = !autoAdjust; saved = false }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(18.dp).clip(RoundedCornerShape(5.dp))
                            .background(if (autoAdjust) c.primary else c.surfaceContainerHigh)
                            .border(1.dp, c.outline, RoundedCornerShape(5.dp)), contentAlignment = Alignment.Center
                    ) { if (autoAdjust) Text("✓", color = c.onPrimary, fontSize = 12.sp) }
                    Spacer(Modifier.width(8.dp))
                    Text("自动调整课表（同步、资料或日期变化时向所填服务发送相关训练和健康数据）", color = c.onBackground, fontSize = 12.sp)
                }
                Spacer(Modifier.height(4.dp))
                V4Button(if (saved) "配置已保存" else "保存配置", Modifier.fillMaxWidth(), primary = false, dark = dark) { saveConfig() }
            }
        }

        FoldSection("训练模型", icon = V4IconKind.Template, summary = currentPreset.name) {
            V4Card(dark, padding = 14.dp) {
                if (!canPlan) Text(todayDay.dynDetail, color = c.primary, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
                Text(currentPreset.name, color = c.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(currentPreset.summary, color = c.onBackgroundVariant, fontSize = 12.sp, lineHeight = 18.sp)
                val reason = coach.optString("modelReason", "")
                if (reason.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("AI 评估：$reason", color = c.onBackgroundVariant, fontSize = 12.sp, lineHeight = 18.sp)
                }
                Spacer(Modifier.height(10.dp))
                V4Button(if (busy) "AI 分析中…" else "AI 评估并初始化训练模型", Modifier.fillMaxWidth(), primary = true,
                    enabled = canPlan && apiKey.isNotBlank() && !busy, dark = dark) {
                    persistConfig()
                    planRunner.start(manual = true, initialize = true, notify = onToast)
                }
                Spacer(Modifier.height(6.dp))
                V4Button("按本机规则刷新今日课表", Modifier.fillMaxWidth(), primary = false,
                    enabled = canPlan && !busy, dark = dark) {
                    val msg = CoachKnowledge.localAdapt(store, profile, template, todayIso)
                    answer = msg
                    onToast(msg)
                }
            }
        }

        FoldSection("今日动态课表与建议", icon = V4IconKind.Ai, summary = todayDay.calendarTitle) {
            V4Card(dark, padding = 14.dp) {
                if (canPlan) {
                    Text("今日课表 · ${todayDay.workoutDescription}", color = c.onBackground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    if (todayDay.dynDetail.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(todayDay.dynDetail, color = c.onBackgroundVariant, fontSize = 11.sp, lineHeight = 16.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    V4Divider()
                    Spacer(Modifier.height(8.dp))
                }
                if (!canPlan) {
                    Text(todayDay.dynDetail, color = c.onBackground, fontSize = 13.sp)
                    return@V4Card
                }
                V4Button(if (busy) "AI 调整中…" else "AI 动态调整今日课表", Modifier.fillMaxWidth(), primary = true,
                    enabled = canPlan && apiKey.isNotBlank() && !busy, dark = dark) {
                    persistConfig()
                    planRunner.start(manual = true, initialize = false, notify = onToast)
                }
                Spacer(Modifier.height(6.dp))
                V4Button(if (busy) "分析中…" else "生成今日建议", Modifier.fillMaxWidth(), primary = false,
                    enabled = canPlan && apiKey.isNotBlank() && !busy, dark = dark) {
                    if (todayDay.dynStatus in setOf("red", "amber")) {
                        answer = todayDay.dynDetail + "\n" + todayDay.items.firstOrNull()?.note.orEmpty()
                        return@V4Button
                    }
                    val prompt = CoachKnowledge.buildContext(store.data, profile, template, todayIso) +
                        "\n【任务】请结合以上全部数据，给出简洁可执行的今日训练与恢复建议（3条以内），不做医疗诊断。"
                    ask(prompt, CoachKnowledge.chatSystemPrompt()) { txt ->
                        store.mutate { it.put("aiSummary", txt) }
                        appendLog("coach", "今日建议：\n$txt")
                        onToast("今日建议已更新")
                    }
                }
                if (answer.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    V4Divider()
                    Spacer(Modifier.height(10.dp))
                    Text(answer, color = c.onBackgroundVariant, fontSize = 13.sp, lineHeight = 19.sp)
                } else {
                    Spacer(Modifier.height(8.dp))
                    Text("配置 API Key 后可生成个性化训练模型、动态课表与恢复建议。", color = c.onBackgroundVariant, fontSize = 12.sp)
                }
            }
        }

        V4SectionLabel("向 AI 教练提问", icon = V4IconKind.Ai)
        V4Card(dark, padding = 14.dp) {
            V4Field("问题", question, { question = it; showPrediction = false }, placeholder = "例如：今天适合做阈值课吗？")
            Spacer(Modifier.height(4.dp))
            V4Button(when {
                busy -> "回答中…"
                predictionQuery -> "查看佳明预测"
                else -> "发送问题"
            }, Modifier.fillMaxWidth(), primary = false,
                enabled = (predictionQuery || apiKey.isNotBlank()) && question.isNotBlank() && !busy, dark = dark) {
                val q = question.trim()
                chatReply = ""
                showPrediction = false
                val urgent = TrainingSafety.stopAdvice(JSONObject().put("note", q)) ?: TrainingSafety.stopAdvice(store.daily(todayIso))
                if (urgent != null) {
                    chatReply = urgent
                    onToast(urgent)
                    return@V4Button
                }
                if (predictionQuery) {
                    showPrediction = true
                    return@V4Button
                }
                question = ""
                appendLog("user", q)
                val prompt = CoachKnowledge.buildContext(store.data, profile, template, todayIso) + "\n【用户问题】$q"
                ask(prompt, CoachKnowledge.chatSystemPrompt(), chat = true) { txt -> appendLog("coach", txt) }
            }
            if (chatReply.isNotBlank()) Text(chatReply, color = c.onBackground, fontSize = 13.sp,
                lineHeight = 20.sp, modifier = Modifier.padding(top = 10.dp))
            if (showPrediction) Text(garminPredictionReply(store.data.optJSONObject("garmin")),
                color = c.onBackground, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 10.dp))
        }
        V4FooterNote("知识库基于 Bompa 周期化、Daniels 跑步、NSCA 速度与爆发力、运动康复与近年双阈值/HRV 文献；API Key 仅保存在本机；建议不构成医疗诊断。")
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
    val c = MiuixTheme.colorScheme
    val context = LocalContext.current
    var text by remember { mutableStateOf(store.exportState()) }
    var confirmReset by remember { mutableStateOf(false) }
    V4PageList {
        FoldSection("本机数据（JSON）", icon = V4IconKind.Backup, summary = "导入或复制本机数据") {
            V4Card(dark, padding = 14.dp) {
                val shape = RoundedCornerShape(14.dp)
                BasicTextField(
                    value = text, onValueChange = { text = it },
                    textStyle = TextStyle(color = c.onBackground, fontSize = 11.sp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp, max = 320.dp)
                        .clip(shape).background(c.surfaceContainerHigh.copy(alpha = 0.45f))
                        .border(1.dp, c.outline.copy(alpha = 0.45f), shape).padding(10.dp)
                        .verticalScroll(rememberScrollState())
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    V4Button("复制数据", Modifier.weight(1f), primary = false, dark = dark) {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("PaceElite", store.exportState()))
                        onToast("已复制到剪贴板")
                    }
                    V4Button("导入 JSON", Modifier.weight(1f), primary = true, dark = dark) {
                        if (store.importState(text)) { onClearSession(); onToast("已导入，请重新连接佳明") } else onToast("JSON 格式不正确")
                    }
                }
            }
        }
        V4SectionLabel("重置", icon = V4IconKind.Backup)
        V4Card(dark, padding = 14.dp) {
            V4Button(if (confirmReset) "再次点击确认清空全部本机数据" else "重置本机数据", Modifier.fillMaxWidth(), primary = false, dark = dark) {
                if (confirmReset) {
                    onClearSession(); store.resetAll(); text = store.exportState(); confirmReset = false
                    onToast("已重置本机数据")
                } else confirmReset = true
            }
            if (confirmReset) {
                Spacer(Modifier.height(6.dp))
                Text("重置会清空每日记录、训练完成状态、佳明连接与健康缓存，请先复制备份。", color = Color(0xFFD9382E), fontSize = 11.sp)
            }
        }
        V4FooterNote("备份不含 API Key 和佳明令牌。导入会退出佳明并关闭自动调整，请重新配置。")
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
    V4PageList {
        FoldSection("恢复指标 · $iso", icon = V4IconKind.Health, retainDraft = true) {
            V4Card(dark, padding = 14.dp) {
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
    val c = MiuixTheme.colorScheme
    V4PageList {
        V4SectionLabel("$iso · 周${dowOf(iso)}", icon = V4IconKind.Calendar)
        Text("点选即保存。暂缓的课程会保留在课表中。", color = c.onBackgroundVariant, fontSize = 12.sp)
        if (options.isEmpty()) V4FooterNote("日期已超出当前周期，请返回课表重新选择。")
        val groups = options.entries.groupBy { (_, day) ->
            if (day.adjustedManual) day.items.joinToString(" + ") { it.title.replace("min", " 分钟") } else ""
        }
        for ((substitute, entries) in groups) {
            if (groups.size > 1 || substitute.isNotEmpty()) {
                Text(if (substitute.isBlank()) "当前可执行" else "暂缓以下课程 · 改为$substitute",
                    color = if (substitute.isBlank()) c.primary else if (dark) Color(0xFFFFC379) else Color(0xFF914508),
                    fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 6.dp, start = 3.dp))
            }
            entries.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((key, day) in pair) {
                        val active = key == selected
                        val shape = RoundedCornerShape(16.dp)
                        val items = if (day.adjustedManual) day.rawItems else day.items
                        val detail = when {
                            key.isBlank() -> day.items.joinToString(" + ") { it.title.replace("min", " 分钟") }
                            key == "rest" -> "不安排训练"
                            items.size > 1 -> items.joinToString(" + ") {
                                if (it.segs.isNotEmpty()) it.title.replace("min", " 分钟") else it.short
                            }
                            else -> items.first().title.replace("min", " 分钟")
                        }
                        Column(Modifier.weight(1f).fillMaxHeight().elasticPress().clip(shape)
                            .background(if (active) c.primary else c.surfaceContainerHigh.copy(alpha = .82f))
                            .clickable(role = androidx.compose.ui.semantics.Role.Button) { onPick(key.takeIf { it.isNotBlank() }) }
                            .padding(horizontal = 13.dp, vertical = 11.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(manualChoices[key] ?: "恢复默认", color = if (active) c.onPrimary else c.onBackground,
                                    fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                                if (active) Text("✓", color = c.onPrimary, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(detail, color = if (active) c.onPrimary else c.onBackgroundVariant,
                                fontSize = 12.sp, lineHeight = 17.sp)
                            day.items.firstNotNullOfOrNull { it.mainStep()?.suggestedPace }?.let { pace ->
                                Text("主段 $pace/km", color = if (active) c.onPrimary else c.primary,
                                    fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
        val common = options.values.filter { it.adjustedManual }.map { it.dynReasons.toSet() }
            .reduceOrNull { a, b -> a.intersect(b) }.orEmpty()
        if (common.isNotEmpty()) V4FooterNote("调整原因 · " + common.joinToString("；"))
    }
}
