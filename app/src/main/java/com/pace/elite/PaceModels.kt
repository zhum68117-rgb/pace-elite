package com.pace.elite

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val DOWS = listOf("一", "二", "三", "四", "五", "六", "日")

/** Bump to re-run one full activity-history backfill for installs that closed history too early. */
internal const val GARMIN_HISTORY_VERSION = 2

/**
 * 个人资料。没有任何预制值：未填写的字段是空字符串 / 0 / -1，
 * 首次启动必须先走完引导，把下面每一项都填好才进入主界面。
 */
data class Profile(
    val onboarded: Boolean = false,
    val name: String = "",
    val goal: String = "",
    val goalDate: String = "",
    val mode: String = "",
    val injury: String = "",
    val lthr: Int = 0,
    val baseRhr: Int = 0,
    val baseHrv: Int = 0,
    val baseSleep: Double = 0.0,
    val resBase: Int = 0,
    val startDate: String = "",
    val trainDays: List<Int> = emptyList(),
    val longDay: Int = -1,
    val qualityDay: Int = -1
)

/** 返回个人资料第一处没填好或不合法的原因；全部通过时返回 null。 */
internal fun profileProblem(p: Profile): String? {
    val start = planDate(p.startDate)
    val goal = planDate(p.goalDate)
    return when {
        p.name.isBlank() -> "请填写姓名"
        p.name.trim().length > 24 -> "姓名请控制在 24 个字以内"
        p.goal.isBlank() -> "请填写训练目标"
        goal == null -> "请填写有效的比赛或目标日期（YYYY-MM-DD）"
        start == null -> "请填写有效的计划开始日期（YYYY-MM-DD）"
        start > goal -> "计划开始日期不能晚于比赛或目标日期"
        p.mode !in setOf("running", "runwalk", "elliptical") -> "请选择训练模式"
        p.injury.isBlank() -> "请填写伤情/阶段，没有伤病请填「无伤病」"
        p.mode == "elliptical" && !TrainingSafety.inRehab(p) -> "低冲击训练仅用于康复期，请在伤情/阶段中写明伤情，或改选其他训练模式"
        p.lthr !in 80..240 -> "阈值心率 LTHR 请填写 80–240 之间的数字"
        p.baseRhr !in 25..120 -> "基准静息心率请填写 25–120 之间的数字"
        p.baseHrv !in 5..300 -> "基准 HRV 请填写 5–300 之间的数字"
        p.baseRhr >= p.lthr -> "基准静息心率必须低于阈值心率"
        p.resBase !in 0..30 -> "椭圆机基准阻力请填写 0–30 之间的数字"
        p.trainDays.isEmpty() -> "请至少选择一个可训练日"
        p.longDay !in 0..6 || p.longDay !in p.trainDays -> "请选择长课日"
        p.trainDays.size >= 2 && (p.qualityDay !in 0..6 || p.qualityDay !in p.trainDays) -> "请选择质量课日"
        p.trainDays.size >= 2 && p.qualityDay == p.longDay -> "长课日和质量课日不能是同一天"
        else -> null
    }
}

internal fun Profile.isComplete(): Boolean = profileProblem(this) == null

data class TemplatePlan(
    val e1Min: Int = 35,
    val e2Min: Int = 40,
    val longMin: Int = 90,
    val z3Min: Int = 20,
    val reps: Int = 5,
    val workMin: Int = 5,
    val restMin: Int = 2
)

data class Seg(
    val label: String,
    val min: Int,
    val res: String,
    val inc: String,
    val rpm: String,
    val zone: String,
    val seconds: Int = min * 60,
    val suggestedPace: String? = null
)

data class StrengthItem(
    val name: String,
    val detail: String
)

data class PlanItem(
    val type: String,
    val short: String,
    val title: String,
    val segs: List<Seg> = emptyList(),
    val list: List<StrengthItem> = emptyList(),
    val note: String = "",
    val paceSource: String? = null
)

data class PlanDay(
    val iso: String,
    val dow: String,
    val role: String,
    val tone: String,
    val rawItems: List<PlanItem>,
    val items: List<PlanItem>,
    val dynStatus: String? = null,
    val dynScore: Int = 100,
    val dynReasons: List<String> = emptyList(),
    val dynDetail: String = "",
    val manualTitle: String? = null
) {
    val calendarTitle get() = manualTitle ?: role
    val isNotice get() = items.isEmpty()
    val isRestDay get() = items.isNotEmpty() && items.all { it.type == "rest" }
    val workoutDescription get() = if (isNotice) role else items.joinToString(" + ") { it.title.replace("min", " 分钟") }
    val adjustedManual get() = manualTitle != null && rawItems != items
}

data class PlanWeek(
    val index: Int,
    val label: String,
    val start: String,
    val days: List<PlanDay>
)

data class EvalResult(
    val status: String,
    val score: Int,
    val reasons: List<String>,
    val bad: Int,
    val warn: Int,
    val good: Int
)

data class HealthPoint(val date: String, val value: Double?)

private val REHAB = listOf(
    StrengthItem("等长腿弯举", "5×40s"),
    StrengthItem("靠墙股四头等长", "3×45s"),
    StrengthItem("提踵", "2×15"),
    StrengthItem("髋 90/90", "2×8/侧")
)

private val STRENGTH_A = listOf(
    StrengthItem("弹力带腿弯举（俯卧/坐姿）", "4×6–8｜3s 下 / 2s 停 / 3s 上"),
    StrengthItem("RDL", "3×8–10｜3s 下"),
    StrengthItem("台阶提踵", "3×12–15｜2s 上 / 2s 下"),
    StrengthItem("弹力带蟹步", "3×15 步/侧｜慢"),
    StrengthItem("单腿桥（屈膝 30–40°）", "3×8/侧｜2s 顶")
)

private val STRENGTH_B = listOf(
    StrengthItem("弹力带划船", "3×12"),
    StrengthItem("俯卧撑", "3×8–12（力竭前 2 次停）"),
    StrengthItem("臀桥", "3×12"),
    StrengthItem("北欧挺", "3×3–5（慢放 4s）"),
    StrengthItem("死虫 / 平板", "3×30–45s")
)

internal val manualChoices = linkedMapOf(
    "rest" to "全休", "rehab" to "康复日课", "e1" to "E1 轻松", "e2" to "E2 轻松",
    "strengthA" to "力量 A", "strengthB" to "力量 B", "threshold" to "Z4 阈值",
    "pulses" to "短脉冲", "long" to "长课"
)

// Backups can contain retired courses. Keep historical data, but only active
// manual choices may replace a scheduled workout or lock a date for the coach.
internal fun JSONObject.manualOverride(iso: String): String =
    optJSONObject("overrides")?.optString(iso, "")?.takeIf { it in manualChoices }.orEmpty()

private val ROLE_TONE = mapOf(
    "rest" to Pair("全休", "rest"), "rehab" to Pair("康复日课", "rest"),
    "e1" to Pair("恢复 A", "low"), "e2" to Pair("恢复 B", "low"),
    "strengthA" to Pair("激活 A", "low"), "strengthB" to Pair("激活 B", "low"),
    "threshold" to Pair("峰值 A", "hard"), "pulses" to Pair("峰值 A", "hard"),
    "easyLong" to Pair("有氧长课", "low"), "subThreshold" to Pair("阈值下", "hard"),
    "long" to Pair("峰值 B", "hard"), "test" to Pair("测试", "test")
)

private val HRB = mapOf(
    "warm" to Pair(0.72, 0.80), "e1" to Pair(0.767, 0.822),
    "e2" to Pair(0.833, 0.867), "z3" to Pair(0.91, 0.945),
    "z4" to Pair(0.956, 0.989), "z5" to Pair(1.0, 1.056),
    "rec" to Pair(0.83, 0.91), "run" to Pair(0.78, 0.86)
)

private val sleepText = Regex("睡眠|睡觉|入睡|sleep", RegexOption.IGNORE_CASE)

private fun stripUnselectedSleepText(day: PlanDay, allowLowQuality: Boolean): PlanDay {
    if (allowLowQuality) return day
    val items = day.items.map { item ->
        val title = if (sleepText.containsMatchIn(item.title)) when (item.type) {
            "running" -> "恢复跑"
            "elliptical" -> "低冲击有氧"
            "strength" -> "力量训练"
            else -> item.short
        } else item.title
        item.copy(title = title, note = if (sleepText.containsMatchIn(item.note)) "" else item.note)
    }
    val role = if (sleepText.containsMatchIn(day.role)) "训练" else day.role
    val detail = if (sleepText.containsMatchIn(day.dynDetail)) "" else day.dynDetail
    return day.copy(role = role, items = items, rawItems = items, dynDetail = detail)
}

private fun PlanDay.asRecoveryRunIfEasy(): PlanDay {
    val items = items.map { item ->
        val isEasy = item.type == "elliptical" && item.segs.isNotEmpty() &&
            item.segs.all { it.zone in setOf("warm", "e1", "rec") }
        if (!isEasy) item else {
            val minutes = item.segs.sumOf { it.min }
            item.copy(type = "running", short = "恢复跑", title = "恢复跑 E1 ${minutes}min",
                segs = item.segs.map { it.copy(res = "—", inc = "—", rpm = "—") },
                note = "恢复跑按 E1 心率控制，保持轻松、能交谈。")
        }
    }
    if (items == this.items) return this
    val role = if (role.contains("恢复") || role.contains("轻松")) "恢复跑" else role
    return copy(role = role, items = items, rawItems = items)
}

fun dowOf(isoDate: String): String {
    return try { DOWS[LocalDate.parse(isoDate).dayOfWeek.value - 1] } catch (_: Exception) { "一" }
}

fun addDays(isoDate: String, n: Int): LocalDate =
    try { LocalDate.parse(isoDate).plusDays(n.toLong()) } catch (_: Exception) { LocalDate.now().plusDays(n.toLong()) }

object PlanEngine {
    fun resBase(profile: Profile): Int = profile.resBase

    fun hrRange(profile: Profile, zone: String): Pair<Int, Int>? {
        val (low, high) = HRB[zone] ?: return null
        if (profile.lthr !in 80..240) return null
        return (profile.lthr * low).roundToInt() to (profile.lthr * high).roundToInt()
    }

    fun hrText(profile: Profile, zone: String): String {
        val (low, high) = hrRange(profile, zone) ?: return "—"
        return "$low–$high"
    }

    private fun s(label: String, min: Int, res: String, inc: String, rpm: String, zone: String) =
        Seg(label, min, res, inc, rpm, zone)

    private fun e1segs(p: Profile, m: Int): List<Seg> {
        val r = resBase(p).toString()
        return listOf(
            s("热身", 5, r, "4", "80", "warm"),
            s("E1 主段", max(5, m - 10), r, "4–6", "82–84", "e1"),
            s("冷身", 5, r, "2", "78", "warm")
        )
    }

    private fun e2segs(p: Profile, m: Int): List<Seg> {
        val r = resBase(p).toString()
        return listOf(
            s("热身", 5, r, "4", "80", "warm"),
            s("E2 主段", max(5, m - 10), r, "8–10", "85–86", "e2"),
            s("冷身", 5, r, "2", "78", "warm")
        )
    }

    private fun z4segs(p: Profile, reps: Int, work: Int, rest: Int): List<Seg> {
        val r = resBase(p).toString()
        val a = mutableListOf(s("热身", 12, r, "6", "82–84", "warm"))
        for (i in 1..reps) {
            a += s("Z4 第$i 组", work, r, "16", "84–86", "z4")
            a += s("浮休 $i", rest, r, "4", "72–75", "rec")
        }
        a += s("冷身", 10, r, "2", "78", "warm")
        return a
    }

    private fun longsegs(p: Profile, total: Int, z3: Int): List<Seg> {
        val r = resBase(p).toString()
        val post = max(5, total - 5 - 20 - z3 - 5)
        return listOf(
            s("热身", 5, r, "4", "80", "warm"),
            s("E2 前段", 20, r, "10", "85–86", "e2"),
            s("Z3 tempo", z3, r, "14", "86–88", "z3"),
            s("E2 后段", post, r, "10", "84–86", "e2"),
            s("冷身", 5, r, "2", "78", "warm")
        )
    }

    private fun pulseseqs(p: Profile): List<Seg> {
        val r = resBase(p).toString()
        val a = mutableListOf(s("热身", 10, r, "6", "82–84", "warm"))
        for (i in 1..15) {
            a += s("脉冲 $i", 1, r, "16", "88–92", "z4")
            a += s("浮休 $i", 1, r, "4", "72–75", "rec")
        }
        a += s("冷身", 10, r, "2", "78", "warm")
        return a
    }

    private fun gatesegs(): List<Seg> {
        val a = mutableListOf(s("走 5min", 5, "–", "–", "–", "walk"))
        for (i in 1..6) {
            a += s("跑 1min #$i", 1, "–", "–", "175–180", "run")
            a += s("走 2min #$i", 2, "–", "–", "–", "walk")
        }
        a += s("走 5min", 5, "–", "–", "–", "walk")
        return a
    }

    private fun restItem() = PlanItem("rest", "全休", "全休")

    private fun ell(title: String, short: String, segs: List<Seg>, note: String = "每 5 分钟只调一个旋钮：先坡度，其次转速，阻力只在打滑时 +1。") =
        PlanItem("elliptical", short, title, segs = segs, note = note)

    private fun strengthA() = PlanItem("strength", "力量A", "力量 A · 下肢 HSR（40min）", list = STRENGTH_A, note = "佳明力量模式手动选动作名；别全记成 UNKNOWN。")

    private fun strengthB() = PlanItem("strength", "力量B", "力量 B · 上肢+后链（35min）", list = STRENGTH_B, note = "北欧挺慢放 4s；有痛就停。")

    private fun rehabItem() = PlanItem("rehab", "康复日课", "康复日课 · 10min", list = REHAB, note = "轻度康复活动。")

    private fun testItem() = PlanItem("test", "闸门测试", "闸门测试 · 走跑（约 28min）", segs = gatesegs(), note = "走 5 + 6×(跑 1 / 走 2) + 走 5；7:00–7:30/km、步频 175–180、HR≤155。没过就改 E1 30min。")

    private fun itemsForType(template: TemplatePlan, profile: Profile, type: String, w: Int, scale: Double = 1.0): List<PlanItem> {
        val deload = w % 4 == 3
        val growth = min(w % 4, 2)
        val s = if (scale in 0.5..1.25) scale else 1.0
        val e1 = max(15, ((template.e1Min.coerceIn(15, 90) + if (deload) -5 else growth * 5) * s).roundToInt())
        val e2 = max(15, ((template.e2Min.coerceIn(15, 90) + if (deload) -5 else growth * 5) * s).roundToInt())
        val lng = ((template.longMin.coerceIn(40, 150) + if (deload) -10 else growth * 5) * s).roundToInt().coerceIn(40, 150)
        val z3 = (template.z3Min.coerceIn(0, 40) + if (deload) -5 else 0).coerceIn(0, min(lng - 35, 40))
        val work = template.workMin.coerceIn(1, 15)
        val reps = template.reps.coerceIn(1, min(10, 40 / work))
        val rest = template.restMin.coerceIn(1, 8)
        val items = when (type) {
            "rest" -> listOf(restItem())
            "rehab" -> listOf(rehabItem())
            "e1" -> listOf(ell("E1 ${e1}min", "E1 $e1", e1segs(profile, e1)))
            "e2" -> listOf(ell("E2 ${e2}min", "E2 $e2", e2segs(profile, e2)))
            "threshold" -> listOf(ell("阈值 ${reps}×${work}min", "阈值 ${reps}×${work}", z4segs(profile, reps, work, rest)))
            "subThreshold" -> listOf(ell("可控阈值下 ${reps}×${work}min", "阈值下 ${reps}×${work}",
                z4segs(profile, reps, work, rest).map { if (it.zone == "z4") it.copy(zone = "z3", label = it.label.replace("Z4", "Z3"), inc = "12") else it },
                "只做一次质量课。以呼吸可控为准，出现疼痛或无法维持动作时停止。"))
            "easyLong" -> listOf(ell("低强度长课 ${lng}min", "长课 $lng", e1segs(profile, lng)))
            "pulses" -> listOf(ell("短脉冲 15×1/1", "短脉冲 15×1", pulseseqs(profile)))
            "long" -> listOf(ell("长课 ${lng}min（Z3 ${z3}min）", "长课 $lng", if (z3 == 0) e2segs(profile, lng) else longsegs(profile, lng, z3)))
            "strengthA" -> listOf(strengthA(), ell("E1 ${e1}min", "E1 $e1", e1segs(profile, e1)))
            "strengthB" -> listOf(strengthB(), ell("E2 ${e2}min", "E2 $e2", e2segs(profile, e2)))
            "test" -> listOf(testItem())
            else -> listOf(ell("E1 30min", "E1 30", e1segs(profile, 30)))
        }
        if (profile.mode !in setOf("running", "runwalk") || TrainingSafety.inRehab(profile)) return items
        return items.map { item ->
            if (item.type != "elliptical") item else item.copy(type = "running",
                segs = item.segs.map { it.copy(res = "–", inc = "–", rpm = "–") },
                note = "跑步按分段心率与体感控制，轻松段应能交谈。疼痛加重时停止，可改为休息。")
        }
    }

    private fun phase(w: Int): String = when {
        w % 4 == 3 -> "减量周"
        w < 4 -> "基础期"
        w < 8 -> "专项期"
        w < 10 -> "强化期"
        else -> "减量期"
    }

    fun hasPrimaryMetrics(rec: JSONObject?): Boolean = rec != null && (
        TrainingSafety.metric(rec, "rhr") != null || TrainingSafety.metric(rec, "hrv") != null ||
            rec.optString("hrvStatus", "").uppercase() in setOf("BALANCED", "LOW", "UNBALANCED"))

    // Auxiliary readings can trigger caution but cannot establish readiness on their own.
    fun hasMetrics(rec: JSONObject?): Boolean = rec != null && (
        hasPrimaryMetrics(rec) || (TrainingSafety.metric(rec, "pain") ?: 0.0) >= 2 ||
            (TrainingSafety.metric(rec, "fatigue") ?: 0.0) >= 3 ||
            rec.optString("sleepQuality", "high") == "low" || TrainingSafety.stopAdvice(rec) != null)

    // Never copy a previous day's values into a new day's form, readiness score or prompt.
    fun recordForDate(state: JSONObject, iso: String): JSONObject? = state.optJSONObject("daily")?.optJSONObject(iso)

    fun evaluate(p: Profile, rec: JSONObject): EvalResult {
        var bad = 0; var warn = 0; var good = 0
        val reasons = mutableListOf<String>()
        TrainingSafety.stopAdvice(rec)?.let { return EvalResult("red", 20, listOf(it), 1, 0, 0) }
        fun has(k: String) = TrainingSafety.metric(rec, k) != null
        if (has("rhr") && p.baseRhr > 0) {
            val d = rec.optDouble("rhr") - p.baseRhr
            if (d >= 6) { bad++; reasons += "静息心率偏高 +${d.roundToInt()}" }
            else if (d >= 3) { warn++; reasons += "静息心率略高 +${d.roundToInt()}" } else good++
        }
        if (has("hrv") && p.baseHrv > 0) {
            val r = rec.optDouble("hrv") / p.baseHrv
            if (r <= 0.85) { warn++; reasons += "HRV 明显偏低（${(r * 100).roundToInt()}% 基线）" }
            else if (r <= 0.92) { warn++; reasons += "HRV 略低（${(r * 100).roundToInt()}% 基线）" }
            else good++
        }
        if (!has("hrv") || p.baseHrv <= 0) {
            when (rec.optString("hrvStatus").uppercase()) {
                "LOW" -> { bad++; reasons += "HRV 状态 LOW" }
                "UNBALANCED" -> { warn++; reasons += "HRV 状态 UNBALANCED" }
                "BALANCED" -> good++
            }
        }
        val primaryCount = good + warn + bad
        if (rec.optString("sleepQuality", "high") == "low") {
            warn++
            reasons += "手动标记睡眠质量偏低"
        }
        if (has("fatigue") && rec.optDouble("fatigue") >= 5) {
            bad++; reasons += "主观疲劳高（${rec.optInt("fatigue")}/5）"
        }
        if (has("pain") && rec.optDouble("pain") >= 4) {
            bad++; reasons += "疼痛 ${rec.optInt("pain")}/10"
        }
        if (bad + warn + good == 0) return EvalResult("none", 0, listOf("待补充 HRV 或静息心率"), 0, 0, 0)
        if (reasons.isEmpty()) reasons += if (primaryCount == 2) "HRV 与静息心率均在基准范围内"
            else if (has("rhr")) "静息心率正常，缺少 HRV" else "HRV 正常，缺少静息心率"
        val status: String; val score: Int
        if (bad > 0 || warn >= 3) {
            status = "red"; score = max(20, 100 - bad * 28 - warn * 10)
        } else if (warn > 0) {
            status = "amber"; score = max(45, 100 - warn * 12)
        } else {
            status = "green"; score = if (primaryCount == 2) 100 else 95
        }
        return EvalResult(status, score, reasons, bad, warn, good)
    }

    /** Shared by the calendar, saved AI plans and Garmin payloads. Caps are idempotent on re-read. */
    internal fun effective(p: Profile, day: PlanDay, state: JSONObject, previousQuality: List<String>,
                           model: String, manual: Boolean, deload: Boolean): PlanDay {
        val iso = day.iso
        val rec = recordForDate(state, iso)
        val ev = rec?.takeIf(::hasMetrics)?.let { evaluate(p, it) }?.takeUnless { it.status == "none" }
        val gate = CoachKnowledge.trainingGate(state, iso)
        val hard = TrainingSafety.isQuality(day)
        val rehab = TrainingSafety.inRehab(p)
        val reasons = mutableListOf<String>()
        val today = LocalDate.now().toString()
        val active = day.items.any { it.type != "rest" }
        val pain = TrainingSafety.metric(rec, "pain")
        val fatigue = TrainingSafety.metric(rec, "fatigue") ?: 0.0
        val yesterday = addDays(iso, -1).toString()
        val lastSix = previousQuality.count { it >= addDays(iso, -6).toString() && it < iso }
        val hasImpact = day.items.any { item -> item.type in setOf("test", "running") || item.segs.any { it.zone == "run" } }
        val strength = day.items.any { it.type == "strength" }
        val minutes = day.items.sumOf { item -> item.segs.sumOf { it.min } }
        val highImpactExercise = day.items.any { item -> item.list.any { ex ->
            Regex("跳|冲刺|大重量|力竭|单腿深蹲|波比|jump|sprint", RegexOption.IGNORE_CASE).containsMatchIn(ex.name + ex.detail)
        } }
        if (rehab && (highImpactExercise || minutes > 60)) reasons += "康复期限制冲击动作和过长课时"
        if (hard && (yesterday in previousQuality || lastSix >= if (model == "polarized") 1 else 2))
            reasons += "质量课之间需保留恢复日，限制一周内的次数"
        if (hard && deload && !manual) reasons += "本周减量，取消高强度段"
        if (rehab && (hard || hasImpact || strength)) reasons += "康复期先确认无痛与次日反应，暂缓高强度、跑跳或重力量"
        val done = state.optJSONObject("done")?.optBoolean(iso, false) == true
        if (iso == today && active && !done && (hard || hasImpact) && (ev == null || !hasPrimaryMetrics(rec) || pain == null))
            reasons += "请先记录今天的 HRV 或静息心率，并填写疼痛程度"
        if (gate.reason.isNotBlank()) reasons += gate.reason
        if (ev != null && ev.status != "green") reasons.addAll(0, ev.reasons)
        val red = ev?.status == "red" || gate.status == "red"
        val crossTraining = active && (rehab || (pain ?: 0.0) >= 2 || fatigue >= 4)
        if (crossTraining) reasons += when {
            rehab -> "伤病康复期安排低冲击 E1"
            (pain ?: 0.0) >= 2 -> "疼痛达到 2/10，改做低冲击 E1"
            else -> "主观疲劳偏高，改做低冲击 E1"
        }
        val status = when {
            red -> "red"
            ev?.status == "amber" -> "amber"
            ev?.status == "green" -> "green"
            reasons.isNotEmpty() -> "amber"
            else -> null
        }
        if (status == null && reasons.isEmpty() && !crossTraining) return day
        if (status == "green" && reasons.isEmpty() && !crossTraining) return day.copy(dynStatus = status, dynScore = ev!!.score,
            dynReasons = ev.reasons, dynDetail = day.dynDetail.ifBlank {
                ev.reasons.first() + if (day.isRestDay) "，今天按计划休息。" else "，按计划执行。"
            })
        val stop = TrainingSafety.stopAdvice(rec)
        val mustRest = stop != null || (pain ?: 0.0) >= 4 || (TrainingSafety.metric(rec, "fatigue") ?: 0.0) >= 5
        val cap = if (red) 20 else 30
        // Keep the selection when it already matches the recovery prescription.
        val matchesEasy = !mustRest && minutes in 15..cap && day.items.singleOrNull()?.let { item ->
            item.type == (if (crossTraining) "elliptical" else "running") &&
                item.segs.map { it.zone to it.min } == e1segs(p, minutes).map { it.zone to it.min }
        } == true
        if (manual && (!active || matchesEasy)) return day.copy(dynStatus = status,
            dynScore = min(ev?.score ?: 100, if (red) 65 else 85), dynReasons = reasons,
            dynDetail = stop ?: reasons.joinToString("；"))
        val rest = mustRest || !active || minutes < 15 || day.items.any { it.type == "test" && rehab }
        val note = stop ?: when {
            rest -> "今天不加练。若疼痛持续或加重，请停止训练并评估。"
            crossTraining -> "低冲击恢复有氧，按 E1 心率控制。可选椭圆机（单车）；疼痛加重立即停止。"
            else -> "恢复跑按 E1 心率控制，保持轻松、能交谈；不追配速，疼痛加重立即停止。"
        }
        val safe = if (rest) restItem().copy(note = note) else {
            val duration = min(minutes, cap)
            val segments = e1segs(p, duration).map { it.copy(res = "—", inc = "—", rpm = "—") }
            if (crossTraining) {
                ell("椭圆机（单车）E1 ${duration}min", "低冲击 E1 $duration", segments, note)
            } else {
                PlanItem("running", "恢复跑 $duration", "恢复跑 E1 ${duration}min", segs = segments, note = note)
            }
        }
        val detail = when {
            stop != null -> "今日全休。$stop"
            reasons.isNotEmpty() -> reasons.joinToString("；") + " → " + safe.title
            else -> safe.title
        }
        return day.copy(items = listOf(safe), tone = if (rest) "rest" else "low",
            role = if (rest) "恢复优先" else "轻松恢复", dynStatus = status,
            dynScore = min(ev?.score ?: 100, if (red) 65 else 85), dynReasons = reasons, dynDetail = detail)
    }

    fun generateWeeks(profile: Profile, template: TemplatePlan, state: JSONObject): List<PlanWeek> =
        calendar(profile, template, state)

    /** Evaluate every choice against the same history without saving or rebuilding 10 calendars. */
    internal fun overrideOptions(profile: Profile, template: TemplatePlan, state: JSONObject, iso: String): Map<String, PlanDay> {
        if (!profile.canSchedule(iso)) return emptyMap()
        val previews = linkedMapOf<String, PlanDay>()
        val weeks = calendar(profile, template, state, iso) { key, day -> previews[key] = day }
        weeks.dayForDate(iso)
        return previews
    }

    private fun calendar(profile: Profile, template: TemplatePlan, state: JSONObject,
                         previewDate: String? = null,
                         preview: ((String, PlanDay) -> Unit)? = null): List<PlanWeek> {
        val train = profile.trainDays.filter { it in 0..6 }.toSet()
        val choices = weekChoices(train, profile.longDay, profile.qualityDay)
        val effLong = choices.long ?: -1
        val effQuality = choices.quality ?: -1
        val others = train.filter { it != effLong && it != effQuality }.sorted()
        val sA = others.firstOrNull { (it + 1) % 7 != effQuality } ?: others.firstOrNull()
        val sB = others.firstOrNull { sA != null && abs(it - sA) in 2..5 && (it + 1) % 7 != effQuality }
        val qseq = listOf("threshold", "threshold", "pulses", "threshold", "threshold", "pulses", "threshold", "pulses", "threshold", "threshold", "pulses", "threshold")
        val period = profile.planDates() ?: return emptyList()
        val now = LocalDate.now()
        if (now > period.goal) return emptyList()
        val first = period.start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val elapsed = java.time.temporal.ChronoUnit.WEEKS.between(first, now).coerceAtLeast(0)
        // Retain the current training block and its previous week for the recovery gate.
        val firstWeek = (elapsed / 12 * 12 - 1).coerceAtLeast(0)
        val monday = first.plusWeeks(firstWeek)
        val count = java.time.temporal.ChronoUnit.WEEKS.between(monday, period.goal).toInt() + 1
        val coach = state.optJSONObject("coach") ?: JSONObject()
        val model = CoachKnowledge.activeModel(profile, state)
        val rehab = TrainingSafety.inRehab(profile)
        val sessionProfile = if (rehab) profile.copy(mode = "elliptical") else profile
        val guide = TrainingPace.from(sessionProfile, state.optJSONObject("garmin"))
        val dayPlans = coach.optJSONObject("dayPlans") ?: JSONObject()
        val previousQuality = mutableListOf<String>()
        return PlanWeeks(count) { index ->
            val ordinal = firstWeek + index
            val w = (ordinal % 12).toInt()
            val ws = monday.plusWeeks(index.toLong())
            val days = mutableListOf<PlanDay>()
            previousQuality.removeAll { it < ws.minusDays(6).toString() }
            for (i in 0 until 7) {
                val date = ws.plusDays(i.toLong())
                if (date < period.start) continue
                if (date > period.goal) break
                val iso = date.toString()
                if (date == period.goal) {
                    days += profile.dateNotice(iso, state)
                    break
                }
                val defaultType = when {
                    i !in train -> "rest"
                    profile.mode == "runwalk" && model != "rehab_return" -> if (i == effQuality) "test" else "e1"
                    i == effLong -> when {
                        model == "rehab_return" -> "e1"
                        model == "block_periodization" && w in 4..9 && w % 4 != 3 -> "long"
                        else -> "easyLong"
                    }
                    i == effQuality && w % 4 == 3 -> "e1"
                    i == effQuality -> when (model) {
                        "rehab_return" -> "e1"
                        "norway_double" -> "subThreshold"
                        "block_periodization" -> when (w) {
                            in 0..3 -> "e2"
                            in 4..7 -> "threshold"
                            in 8..9 -> "pulses"
                            else -> "e1"
                        }
                        "daniels" -> qseq[w % 12]
                        "polarized" -> "pulses"
                        else -> qseq[w % 12]
                    }
                    model == "rehab_return" && (i == sA || i == sB) -> "rehab"
                    i == sA -> "strengthA"
                    i == sB -> "strengthB"
                    model == "rehab_return" -> if (i % 2 == 0) "e1" else "e2"
                    i % 2 == 0 -> "e1"
                    else -> "e2"
                }
                fun resolve(choice: String): PlanDay {
                    val manual = choice.isNotEmpty()
                    val type = if (manual) choice else defaultType
                    val custom = if (!manual && i in train)
                        dayPlans.optJSONObject(iso)?.let { CoachKnowledge.parsePlanDay(iso, it) }
                            ?.let { stripUnselectedSleepText(it, state.optJSONObject("daily")?.optJSONObject(iso)?.optString("sleepQuality") == "low") }
                            ?.let { planned ->
                                val discomfort = (TrainingSafety.metric(state.optJSONObject("daily")?.optJSONObject(iso), "pain") ?: 0.0) >= 2 ||
                                    (TrainingSafety.metric(state.optJSONObject("daily")?.optJSONObject(iso), "fatigue") ?: 0.0) >= 4
                                if (!rehab && !discomfort && profile.mode in setOf("running", "runwalk"))
                                    planned.asRecoveryRunIfEasy()
                                else planned
                            } else null
                    val base = custom ?: run {
                        val (role, tone) = ROLE_TONE[type] ?: Pair("训练", "low")
                        val runRole = if (!rehab && profile.mode in setOf("running", "runwalk")) when (type) {
                            "e1" -> if (profile.mode == "runwalk") "恢复走跑" else "恢复跑"
                            "e2" -> if (profile.mode == "runwalk") "轻松走跑" else "轻松跑"
                            "easyLong" -> if (profile.mode == "runwalk") "轻松长课" else "轻松长跑"
                            else -> role
                        } else role
                        val items = itemsForType(template, sessionProfile, type, w)
                        val prepared = if (rehab) items.map { item ->
                            if (item.type == "elliptical" && item.segs.any { it.zone == "e1" }) item.copy(
                                title = if (item.title.startsWith("椭圆机（单车）")) item.title else "椭圆机（单车） ${item.title}",
                                segs = item.segs.map { it.copy(res = "—", inc = "—", rpm = "—") },
                                note = "伤病康复期低强度有氧，按 E1 心率控制；疼痛加重立即停止。"
                            ) else item
                        } else items
                        val title = if (manual) manualChoices[type] else null
                        PlanDay(iso, DOWS[i], title ?: runRole, tone, prepared, prepared, manualTitle = title)
                    }
                    val actual = effective(profile, base, state, previousQuality, model, manual, w % 4 == 3)
                    return guide?.apply(actual) ?: actual
                }
                if (preview != null && iso == previewDate) {
                    preview("", resolve(""))
                    manualChoices.keys.forEach { preview(it, resolve(it)) }
                }
                val safe = resolve(state.manualOverride(iso))
                if (TrainingSafety.isQuality(safe)) previousQuality += iso
                days += safe
            }
            val stage = if (index == count - 1) {
                if (profile.goalDayTitle == "比赛日") "比赛周" else "目标周"
            } else phase(w)
            PlanWeek(index, "第 ${ordinal + 1} 周 · $stage", ws.toString(), days)
        }
    }
}

class PaceStore(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("pace_elite_state", Context.MODE_PRIVATE)
    private val detailPrefs: SharedPreferences = context.getSharedPreferences("pace_elite_activity_details", Context.MODE_PRIVATE)
    var data: JSONObject by mutableStateOf(defaultState())
        private set

    init {
        load()
    }

    private fun defaultState(): JSONObject = JSONObject().apply {
        put("profile", JSONObject().apply {
            put("onboarded", false); put("name", ""); put("goal", ""); put("goalDate", "")
            put("mode", ""); put("injury", ""); put("lthr", 0); put("baseRhr", 0)
            put("baseHrv", 0); put("baseSleep", 0.0); put("resBase", 0); put("startDate", "")
            put("trainDays", JSONArray()); put("longDay", -1); put("qualityDay", -1)
        })
        put("template", JSONObject().apply {
            put("e1Min", 35); put("e2Min", 40); put("longMin", 90); put("z3Min", 20)
            put("reps", 5); put("workMin", 5); put("restMin", 2)
        })
        put("daily", JSONObject()); put("done", JSONObject()); put("checks", JSONObject()); put("overrides", JSONObject())
        put("theme", "system")
        put("ai", JSONObject().apply {
            put("baseUrl", "https://api.deepseek.com/v1"); put("model", "deepseek-chat"); put("apiKey", ""); put("autoAdjust", false)
        })
        put("aiLog", JSONArray()); put("aiSummary", "")
        put("coach", JSONObject().apply {
            put("model", ""); put("modelName", ""); put("modelReason", "")
            put("dayPlans", JSONObject()); put("lastAdjustAt", ""); put("lastSummary", "")
        })
        put("garmin", JSONObject().apply {
            put("connected", false); put("account", ""); put("activities", JSONArray()); put("health", JSONArray())
            put("lastSync", ""); put("error", ""); put("days", 60)
        })
        put("update", JSONObject().apply { put("url", "") })
    }

    private fun deepMerge(target: JSONObject, source: JSONObject) {
        for (k in source.keys()) {
            val v = source.opt(k)
            val old = target.opt(k)
            if (v is JSONObject && old is JSONObject) deepMerge(old, v) else target.put(k, v)
        }
    }

    private fun load() {
        val fresh = defaultState()
        try {
            val raw = prefs.getString("state", "") ?: ""
            if (raw.isNotEmpty()) {
                val parsed = JSONObject(raw)
                deepMerge(fresh, parsed)
            }
        } catch (_: Exception) {}
        // 没走完引导的旧状态里可能还留着以前写死的预置资料，清掉，让用户自己填。
        val saved = fresh.optJSONObject("profile")
        if (saved == null || !saved.optBoolean("onboarded", false)) {
            fresh.put("profile", defaultState().optJSONObject("profile"))
        }
        data = fresh
    }

    fun save() {
        try { data.put("_savedAt", System.currentTimeMillis()) } catch (_: Exception) {}
        prefs.edit().putString("state", data.toString()).apply()
    }

    @Synchronized
    fun mutate(block: (JSONObject) -> Unit) {
        val next = JSONObject(data.toString())
        block(next)
        data = next
        save()
    }

    fun reload() = load()

    fun cachedActivityDetail(id: String): JSONObject? {
        return try {
            val raw = detailPrefs.getString("detail_$id", "") ?: ""
            if (raw.isEmpty()) null else JSONObject(raw)
        } catch (_: Exception) { null }
    }

    @Synchronized
    fun saveActivityDetail(id: String, detail: JSONObject) {
        try {
            val ids = detailPrefs.getString("ids", "").orEmpty()
                .split("|").filter { it.isNotBlank() }.toMutableList()
            ids.remove(id)
            ids.add(0, id)
            val editor = detailPrefs.edit().putString("detail_$id", detail.toString())
            while (ids.size > 8) {
                val drop = ids.removeAt(ids.lastIndex)
                editor.remove("detail_$drop")
            }
            editor.putString("ids", ids.joinToString("|")).apply()
        } catch (_: Exception) {}
    }

    fun exportState(): String = JSONObject(data.toString()).apply { optJSONObject("ai")?.remove("apiKey") }.toString()

    @Synchronized
    fun importState(raw: String): Boolean {
        return try {
            val parsed = JSONObject(raw)
            val fresh = defaultState()
            deepMerge(fresh, parsed)
            fresh.optJSONObject("garmin")?.put("connected", false)
            fresh.optJSONObject("ai")?.put("apiKey", "")?.put("autoAdjust", false)
            data = fresh
            save()
            detailPrefs.edit().clear().apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun resetAll() {
        detailPrefs.edit().clear().apply()
        data = defaultState()
        save()
    }

    fun profile(): Profile {
        val p = data.optJSONObject("profile") ?: JSONObject()
        val days = mutableListOf<Int>()
        val arr = p.optJSONArray("trainDays")
        if (arr != null) for (i in 0 until arr.length()) days += arr.optInt(i)
        val profile = Profile(
            onboarded = p.optBoolean("onboarded", false),
            name = p.optString("name", ""),
            goal = p.optString("goal", ""),
            goalDate = p.optString("goalDate", ""),
            mode = p.optString("mode", ""),
            injury = p.optString("injury", ""),
            lthr = p.optInt("lthr", 0),
            baseRhr = p.optInt("baseRhr", 0),
            baseHrv = p.optInt("baseHrv", 0),
            baseSleep = p.optDouble("baseSleep", 0.0),
            resBase = p.optInt("resBase", 0),
            startDate = p.optString("startDate", ""),
            trainDays = days,
            longDay = p.optInt("longDay", -1),
            qualityDay = p.optInt("qualityDay", -1)
        )
        return if (profile.mode == "elliptical" && !TrainingSafety.inRehab(profile)) profile.copy(mode = "running") else profile
    }

    fun saveProfile(p: Profile) {
        mutate { st ->
            st.put("profile", JSONObject().apply {
                put("onboarded", true); put("name", p.name.trim()); put("goal", p.goal.trim())
                put("goalDate", p.goalDate.trim()); put("mode", p.mode); put("injury", p.injury.trim())
                put("lthr", p.lthr); put("baseRhr", p.baseRhr); put("baseHrv", p.baseHrv)
                put("baseSleep", p.baseSleep); put("resBase", p.resBase); put("startDate", p.startDate.trim())
                put("trainDays", JSONArray(p.trainDays)); put("longDay", p.longDay); put("qualityDay", p.qualityDay)
            })
        }
    }

    fun template(): TemplatePlan {
        val t = data.optJSONObject("template") ?: JSONObject()
        return TemplatePlan(
            e1Min = t.optInt("e1Min", 35), e2Min = t.optInt("e2Min", 40), longMin = t.optInt("longMin", 90),
            z3Min = t.optInt("z3Min", 20), reps = t.optInt("reps", 5), workMin = t.optInt("workMin", 5), restMin = t.optInt("restMin", 2)
        )
    }

    fun theme(): String = data.optString("theme", "system")

    fun setTheme(theme: String) { mutate { it.put("theme", theme) } }

    fun daily(iso: String): JSONObject? = data.optJSONObject("daily")?.optJSONObject(iso)

    fun setDaily(iso: String, rec: JSONObject) {
        mutate { state ->
            val daily = state.optJSONObject("daily") ?: JSONObject().also { state.put("daily", it) }
            val health = state.optJSONObject("garmin")?.optJSONArray("health")
            val watch = health?.let { rows ->
                (0 until rows.length()).firstNotNullOfOrNull { rows.optJSONObject(it)?.takeIf { row -> row.optString("date") == iso } }
            }
            daily.put(iso, mergeManualDaily(daily.optJSONObject(iso), rec, watch))
        }
    }
    fun clearDaily(iso: String) { mutate { it.optJSONObject("daily")?.remove(iso) } }

    fun done(iso: String): Boolean = data.optJSONObject("done")?.optBoolean(iso, false) == true
    fun toggleDone(iso: String) {
        if (!profile().canSchedule(iso)) return
        mutate { state ->
            val done = state.optJSONObject("done") ?: JSONObject().also { state.put("done", it) }
            done.put(iso, !done.optBoolean(iso, false))
        }
    }

    fun override(iso: String): String = data.manualOverride(iso)
    fun setOverride(iso: String, type: String?) {
        require(type == null || type in manualChoices)
        if (type != null && !profile().canSchedule(iso)) return
        mutate { state ->
            val overrides = state.optJSONObject("overrides") ?: JSONObject().also { state.put("overrides", it) }
            if (type == null) overrides.remove(iso) else overrides.put(iso, type)
        }
    }

    fun garminOwner(): String = data.optJSONObject("garmin")?.let {
        it.optString("cacheAccount", "").ifEmpty { it.optString("account", "") }
    }.orEmpty()

    fun applyGarminSync(result: JSONObject) {
        mutate { st ->
            val garmin = st.optJSONObject("garmin") ?: JSONObject().also { st.put("garmin", it) }
            result.optJSONObject("profile")?.let { garmin.checkPredictionOwner(it) }
            garmin.put("connected", true)
            val account = result.optJSONObject("profile")?.optString("account", "") ?: ""
            if (account.isNotEmpty()) garmin.put("account", account)
            result.optJSONObject("profile")?.optString("cacheAccount", "")?.takeIf { it.isNotBlank() }?.let { garmin.put("cacheAccount", it) }
            result.optJSONObject("profile")?.let { info ->
                info.optString("name", "").trim().takeIf { it.isNotEmpty() && it != "null" }?.let {
                    garmin.put("profileName", it)
                }
                info.optInt("runningLthr", 0).takeIf { it in 80..240 }?.let {
                    garmin.put("runningLthr", it)
                    garmin.put("runningLthrSynced", LocalDate.now().toString())
                }
            }
            val acts = result.optJSONArray("activities") ?: JSONArray()
            val actMap = LinkedHashMap<String, JSONObject>()
            val oldActs = garmin.optJSONArray("activities") ?: JSONArray()
            for (i in 0 until oldActs.length()) {
                val a = oldActs.optJSONObject(i) ?: continue
                val id = a.optString("id", "")
                if (id.isNotEmpty()) actMap[id] = JSONObject(a.toString())
            }
            for (i in 0 until acts.length()) {
                val a = acts.optJSONObject(i) ?: continue
                val id = a.optString("id", "")
                if (id.isEmpty()) continue
                val merged = actMap[id] ?: JSONObject()
                // Keep cached detail fields (samples/splits/exerciseSets) and refresh summary fields.
                for (k in a.keys()) if (!a.isNull(k)) merged.put(k, a.opt(k))
                actMap[id] = merged
            }
            val mergedActs = JSONArray()
            actMap.values.sortedByDescending { it.optString("start", "") }.forEach { mergedActs.put(it) }
            garmin.put("activities", mergedActs)
            if (result.optBoolean("activityHistoryComplete", false)) {
                garmin.put("historyComplete", true)
                garmin.put("historyVersion", GARMIN_HISTORY_VERSION)
            }
            val hmap = LinkedHashMap<String, JSONObject>()
            val old = garmin.optJSONArray("health") ?: JSONArray()
            for (i in 0 until old.length()) {
                val h = old.optJSONObject(i) ?: continue
                val d = h.optString("date", ""); if (d.isNotEmpty()) hmap[d] = JSONObject(h.toString())
            }
            val fresh = result.optJSONArray("health") ?: JSONArray()
            for (i in 0 until fresh.length()) {
                val h = fresh.optJSONObject(i) ?: continue
                val d = h.optString("date", ""); if (d.isEmpty()) continue
                val merged = hmap[d] ?: JSONObject()
                for (k in h.keys()) if (!h.isNull(k)) merged.put(k, h.opt(k))
                hmap[d] = merged
            }
            val sorted = JSONArray()
            hmap.keys.sorted().forEach { sorted.put(hmap[it]) }
            garmin.put("health", sorted)
            val warning = result.optString("warning", "")
            val syncedAt = result.optString("syncedAt", "")
            if (warning.isBlank() && syncedAt.isNotBlank()) garmin.put("lastSync", syncedAt)
            garmin.put("error", warning)
            GarminFocusSync.mergeMetrics(garmin, result)
            mergeRacePredictions(garmin, result)
            val daily = st.optJSONObject("daily") ?: JSONObject().also { st.put("daily", it) }
            for (i in 0 until fresh.length()) {
                val h = fresh.optJSONObject(i) ?: continue
                val d = h.optString("date", ""); if (d.isEmpty()) continue
                daily.put(d, mergeWatchDaily(daily.optJSONObject(d), h))
            }
        }
    }

    fun refreshGarminStatus(status: JSONObject) {
        mutate { st ->
            val g = st.optJSONObject("garmin") ?: JSONObject().also { st.put("garmin", it) }
            if (status.optBoolean("connected")) g.checkPredictionOwner(status)
            if ((!status.optBoolean("connected") || !g.optBoolean("connected")) && g.has("racePredictions")) {
                g.put("racePredictionsCached", true)
            }
            if (g.optString("cacheAccount", "").isBlank()) g.put("cacheAccount", g.optString("account", ""))
            g.put("connected", status.optBoolean("connected", false))
            if (status.has("account")) g.put("account", status.optString("account", ""))
            status.optString("cacheAccount", "").takeIf { it.isNotBlank() }?.let { g.put("cacheAccount", it) }
            if (status.has("days")) g.put("days", status.optInt("days", 60))
        }
    }

    fun garminLogout() {
        val owner = garminOwner()
        mutate { st -> st.optJSONObject("garmin")?.apply {
            put("cacheAccount", owner)
            put("connected", false)
            put("account", "")
            put("error", "")
            put("historyComplete", false)
        } }
    }
}

fun JSONObject.arrayOf(key: String): JSONArray = optJSONArray(key) ?: JSONArray()
