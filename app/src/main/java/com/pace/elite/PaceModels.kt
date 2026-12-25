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

/** Auto sync stays incremental; manual「全部同步」or an unfinished history forces a full history walk. */
internal fun garminNeedsFullHistory(manualFull: Boolean, historyComplete: Boolean, historyVersion: Int): Boolean =
    manualFull || !historyComplete || historyVersion < GARMIN_HISTORY_VERSION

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
    val restMin: Int = 2,
    val pulsesReps: Int = 15,
    val pulsesWorkMin: Int = 1,
    val pulsesRestMin: Int = 1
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
    val manualTitle: String? = null,
    /** "user" for hand-edited days, "ai" for a coach suggestion that was applied, null for generated. */
    val origin: String? = null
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
    val days: List<PlanDay>,
    /** 这一周为什么这样调（例：上周完成 92%→递增；连续缺练 2 周→降阶重建）。空串表示没有信号。 */
    val note: String = ""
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

/**
 * 9：HRR（储备心率）口径的分区带——LTHR ≈ 85% HRmax 时与 HRB 的生理含义对齐：
 * e2 在 LT1 以下，z3 = LT1（75–82% HRR），z4 = LT2（84–89% HRR），z5 在 LT2 以上。
 */
private val HRR = mapOf(
    "warm" to Pair(0.50, 0.62), "e1" to Pair(0.60, 0.70),
    "e2" to Pair(0.68, 0.76), "z3" to Pair(0.76, 0.82),
    "z4" to Pair(0.84, 0.89), "z5" to Pair(0.90, 1.00),
    "rec" to Pair(0.58, 0.70), "run" to Pair(0.64, 0.76)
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
        // 9：有静息心率时用 HRR（Karvonen）分区；缺静息心率才退回 LTHR 百分比旧表。
        val band = HRR[zone]
        if (band != null && profile.lthr in 80..240 && profile.baseRhr in 25..120 && profile.baseRhr < profile.lthr * 0.72) {
            val hrMax = (profile.lthr / 0.885).roundToInt().coerceIn(profile.lthr + 5, 220)
            val hrr = hrMax - profile.baseRhr
            if (hrr > 0) {
                val lo = (profile.baseRhr + hrr * band.first).roundToInt()
                val hi = (profile.baseRhr + hrr * band.second).roundToInt()
                if (hi > lo) return lo to hi
            }
        }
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

    private fun pulseseqs(p: Profile, reps: Int = 15, work: Int = 1, rest: Int = 1): List<Seg> {
        val r = resBase(p).toString()
        val a = mutableListOf(s("热身", 10, r, "6", "82–84", "warm"))
        for (i in 1..reps) {
            a += s("脉冲 $i", work, r, "16", "88–92", "z4")
            a += s("浮休 $i", rest, r, "4", "72–75", "rec")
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

    private fun itemsForType(template: TemplatePlan, profile: Profile, type: String, w: Int, scale: Double = 1.0,
                             stage: WeekStage? = null): List<PlanItem> {
        val deload = stage?.deload ?: (w % 4 == 3)
        // 减量周/减量期保强度降容量；上周质量课欠账（qualityGrowth 掉档）时质量课也顺延缩一档。
        val shrink = stage?.let { it.deload || it.taper || it.qualityGrowth < it.growth } ?: deload
        val growth = stage?.growth ?: min(w % 4, 2)
        val s = if (scale in 0.5..1.25) scale else 1.0
        val e1 = max(15, ((template.e1Min.coerceIn(15, 90) + if (deload) -5 else growth * 5) * s).roundToInt())
        val e2 = max(15, ((template.e2Min.coerceIn(15, 90) + if (deload) -5 else growth * 5) * s).roundToInt())
        val lng = ((template.longMin.coerceIn(40, 150) + if (deload) -10 else growth * 5) * s).roundToInt().coerceIn(40, 150)
        val z3 = (template.z3Min.coerceIn(0, 40) + if (deload) -5 else 0).coerceIn(0, min(lng - 35, 40))
        val work = template.workMin.coerceIn(1, 15)
        val reps = template.reps.coerceIn(1, min(10, 40 / work))
        val rest = template.restMin.coerceIn(1, 8)
        // 7：阈值课按 目标距离 × 阶段 专项化（组数/单段时长/休息），减量周与减量期保强度降容量。
        val spec = if (stage != null) PlanAdapt.thresholdSpec(RaceDistance.forGoal(profile.goal), stage.phase, template, shrink) else null
        val tReps = spec?.reps ?: reps
        val tWork = spec?.workMin ?: work
        val tRest = spec?.restMin ?: rest
        val items = when (type) {
            "rest" -> listOf(restItem())
            "rehab" -> listOf(rehabItem())
            "e1" -> listOf(ell("E1 ${e1}min", "E1 $e1", e1segs(profile, e1)))
            "e2" -> listOf(ell("E2 ${e2}min", "E2 $e2", e2segs(profile, e2)))
            "threshold" -> listOf(ell("阈值 ${tReps}×${tWork}min", "阈值 ${tReps}×${tWork}", z4segs(profile, tReps, tWork, tRest)))
            "subThreshold" -> listOf(ell("可控阈值下 ${tReps}×${tWork}min", "阈值下 ${tReps}×${tWork}",
                z4segs(profile, tReps, tWork, tRest).map { if (it.zone == "z4") it.copy(zone = "z3", label = it.label.replace("Z4", "Z3"), inc = "12") else it },
                "只做一次质量课。以呼吸可控为准，出现疼痛或无法维持动作时停止。"))
            "easyLong" -> listOf(ell("低强度长课 ${lng}min", "长课 $lng", e1segs(profile, lng)))
            "pulses" -> {
                val preps = (if (shrink) (template.pulsesReps.coerceIn(3, 30) * 0.6).roundToInt() else template.pulsesReps.coerceIn(3, 30)).coerceIn(3, 30)
                val pwork = template.pulsesWorkMin.coerceIn(1, 5)
                val prest = template.pulsesRestMin.coerceIn(1, 5)
                listOf(ell("短脉冲 ${preps}×$pwork/$prest", "短脉冲 $preps×$pwork", pulseseqs(profile, preps, pwork, prest)))
            }
            "long" -> listOf(ell("长课 ${lng}min（Z3 ${z3}min）", "长课 $lng", if (z3 == 0) e2segs(profile, lng) else longsegs(profile, lng, z3)))
            "strengthA" -> listOf(if (stage == null) strengthA() else strengthA().copy(
                list = PlanAdapt.progressStrength(STRENGTH_A, stage.growth, deload || stage.taper)),
                ell("E1 ${e1}min", "E1 $e1", e1segs(profile, e1)))
            "strengthB" -> listOf(if (stage == null) strengthB() else strengthB().copy(
                list = PlanAdapt.progressStrength(STRENGTH_B, stage.growth, deload || stage.taper)),
                ell("E2 ${e2}min", "E2 $e2", e2segs(profile, e2)))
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

    fun hasPrimaryMetrics(rec: JSONObject?): Boolean = rec != null && (
        TrainingSafety.metric(rec, "rhr") != null || TrainingSafety.metric(rec, "hrv") != null ||
            rec.optString("hrvStatus", "").uppercase() in setOf("BALANCED", "LOW", "UNBALANCED"))

    // Auxiliary readings can trigger caution but cannot establish readiness on their own.
    fun hasMetrics(rec: JSONObject?): Boolean = rec != null && (
        hasPrimaryMetrics(rec) || (TrainingSafety.metric(rec, "pain") ?: 0.0) >= 2 ||
            (TrainingSafety.metric(rec, "fatigue") ?: 0.0) >= 3 ||
            rec.optString("sleepQuality", "high") == "low" || TrainingSafety.stopAdvice(rec) != null)

    // Never copy a previous day's values into a new day's form, readiness score or prompt.
    // 今日自动预填：daily 还没有这一天时，直接读 Garmin 同步来的当天健康行（只读，不写回表单）。
    fun recordForDate(state: JSONObject, iso: String): JSONObject? {
        state.optJSONObject("daily")?.optJSONObject(iso)?.let { return it }
        val health = state.optJSONObject("garmin")?.optJSONArray("health") ?: return null
        for (i in 0 until health.length()) {
            val row = health.optJSONObject(i) ?: continue
            if (row.optString("date", "") == iso) return row
        }
        return null
    }

    fun evaluate(p: Profile, rec: JSONObject, baseline: HealthBaseline? = null): EvalResult {
        var bad = 0; var warn = 0; var good = 0
        val reasons = mutableListOf<String>()
        TrainingSafety.stopAdvice(rec)?.let { return EvalResult("red", 20, listOf(it), 1, 0, 0) }
        fun has(k: String) = TrainingSafety.metric(rec, k) != null
        // 5：优先用 Garmin 健康数据的滚动基线（≥7 天静息心率 / ≥14 天 HRV），不足才退回资料里的基准值。
        val rhrBase = baseline?.rhrMean?.takeIf { (baseline.rhrDays >= 7) && it in 25.0..120.0 } ?: p.baseRhr.toDouble()
        val hrvBase = baseline?.hrvMedian?.takeIf { (baseline.hrvDays >= 14) && it > 0 } ?: p.baseHrv.toDouble()
        val rollout = baseline != null && baseline.hrvDays >= 14
        if (has("rhr") && rhrBase > 0) {
            val d = rec.optDouble("rhr") - rhrBase
            if (d >= 6) { bad++; reasons += "静息心率偏高 +${d.roundToInt()}" }
            else if (d >= 3) { warn++; reasons += "静息心率略高 +${d.roundToInt()}" } else good++
        }
        if (has("hrv") && hrvBase > 0) {
            val hrvValue = rec.optDouble("hrv")
            val r = hrvValue / hrvBase
            val z: Double? = if (rollout && hrvValue > 0 && baseline != null) {
                val sd = baseline.hrvSdLn
                val meanLn = baseline.hrvMeanLn
                if (sd != null && sd > 0.01 && meanLn != null) (kotlin.math.ln(hrvValue) - meanLn) / sd else null
            } else null
            if (r <= 0.85 || (z != null && z <= -1.5)) { warn++; reasons += "HRV 明显偏低（${(r * 100).roundToInt()}% 基线）" }
            else if (r <= 0.92 || (z != null && z <= -0.8)) { warn++; reasons += "HRV 略低（${(r * 100).roundToInt()}% 基线）" }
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
        // 历史快照：过去的日子（且不是手改/覆盖的日子）用当天冻结下来的判定，不再随今天的状态重算。
        val todayStr = LocalDate.now().toString()
        if (!manual && iso < todayStr) {
            state.optJSONObject("dayEval")?.optJSONObject(iso)?.let { snap ->
                parseDayPlanStored(iso, snap)?.let { frozen ->
                    return frozen.copy(
                        dynStatus = snap.optString("status", "").takeIf { it.isNotBlank() },
                        dynScore = snap.optInt("score", 100),
                        dynDetail = snap.optString("detail", frozen.dynDetail)
                    )
                }
            }
        }
        val rec = recordForDate(state, iso)
        val baseline = if ((state.optJSONObject("garmin")?.optJSONArray("health")?.length() ?: 0) >= 7) PlanAdapt.healthBaseline(state, iso) else null
        val ev = rec?.takeIf(::hasMetrics)?.let { evaluate(p, it, baseline) }?.takeUnless { it.status == "none" }
        val gate = CoachKnowledge.trainingGate(state, iso)
        val hard = TrainingSafety.isQuality(day)
        val rehab = TrainingSafety.inRehab(p)
        val reasons = mutableListOf<String>()
        val today = todayStr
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
        if (rehab && (hard || hasImpact || strength)) reasons += "康复期先确认无痛与次日反应，暂缓高强度、跑跳或重力量"
        val done = state.optJSONObject("done")?.optBoolean(iso, false) == true
        if (iso == today && active && !done && (hard || hasImpact)) {
            // 今日自动预填：Garmin 已同步 HRV/静息心率时只差疼痛这一项，提示也分开说。
            when {
                ev == null || !hasPrimaryMetrics(rec) -> reasons += "请先记录今天的 HRV 或静息心率，并填写疼痛程度"
                pain == null -> reasons += "Garmin 已同步 HRV/静息心率，请补填今日疼痛程度（0–10）"
            }
        }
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

    /** 历史快照：把某天最终的判定与执行内容冻结下来。 */
    fun snapshotDay(day: PlanDay): JSONObject {
        val o = CoachPlanCodec.encodeDay(day)
        o.put("status", day.dynStatus ?: "")
        o.put("score", day.dynScore)
        o.put("detail", day.dynDetail)
        return o
    }

    fun captureDaySnapshot(state: JSONObject, day: PlanDay) {
        if (day.isNotice) return
        val evals = state.optJSONObject("dayEval") ?: JSONObject().also { state.put("dayEval", it) }
        evals.put(day.iso, snapshotDay(day))
    }

    private val calendarLock = Any()
    private var calendarKey: String = ""
    private var calendarValue: List<PlanWeek>? = null

    /**
     * 11：Compose 每帧可能多次调用；同一份状态（内容哈希相同）直接复用上一次的日历。
     * 返回的是只读的 PlanWeeks（按需生成周），不能原地修改。
     */
    fun generateWeeks(profile: Profile, template: TemplatePlan, state: JSONObject): List<PlanWeek> {
        val rev = state.optLong("_rev", Long.MIN_VALUE)
        val key = if (rev != Long.MIN_VALUE) {
            // PaceStore 维护的单调修订号：省掉每次整份状态的 toString 哈希（状态可能上百 KB）。
            profile.hashCode().toString() + "|" + template.hashCode().toString() + "|r" + rev
        } else {
            val snapshot = state.toString()
            profile.hashCode().toString() + "|" + template.hashCode().toString() + "|" + snapshot.length + "|" + snapshot.hashCode()
        }
        synchronized(calendarLock) {
            calendarValue?.let { if (calendarKey == key) return it }
        }
        val built = calendar(profile, template, state)
        synchronized(calendarLock) {
            calendarKey = key
            calendarValue = built
        }
        return built
    }

    /** Evaluate every choice against the same history without saving or rebuilding 10 calendars. */
    internal fun overrideOptions(profile: Profile, template: TemplatePlan, state: JSONObject, iso: String): Map<String, PlanDay> {
        if (!profile.canSchedule(iso)) return emptyMap()
        val previews = linkedMapOf<String, PlanDay>()
        val weeks = calendar(profile, template, state, iso) { key, day -> previews[key] = day }
        weeks.dayForDate(iso)
        return previews
    }

    /** Generated baseline for one course type at one date — the starting point of the day editor presets. */
    fun presetDay(profile: Profile, template: TemplatePlan, type: String, iso: String): PlanDay? {
        if (type !in manualChoices) return null
        val period = profile.planDates() ?: return null
        val date = planDate(iso) ?: return null
        if (date < period.start || date >= period.goal) return null
        val rehab = TrainingSafety.inRehab(profile)
        val sessionProfile = if (rehab) profile.copy(mode = "elliptical") else profile
        val weeks = java.time.temporal.ChronoUnit.WEEKS.between(period.start, date).toInt().coerceAtLeast(0)
        val (role, tone) = ROLE_TONE[type] ?: Pair("训练", "low")
        val startMonday = period.start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val totalWeeks = (java.time.temporal.ChronoUnit.WEEKS.between(startMonday, period.goal).toInt() + 1).coerceAtLeast(1)
        val weeksFromStart = java.time.temporal.ChronoUnit.WEEKS.between(startMonday, date).toInt().coerceAtLeast(0)
        val stage = PlanAdapt.stage(totalWeeks, (totalWeeks - 1 - weeksFromStart).coerceAtLeast(0), 0, 0, 1.0)
        val items = itemsForType(template, sessionProfile, type, weeks % 12, 1.0, stage)
        return PlanDay(iso, dowOf(iso), manualChoices[type] ?: role, tone, items, items, origin = "user")
    }

    private fun calendar(profile: Profile, template: TemplatePlan, state: JSONObject,
                         previewDate: String? = null,
                         preview: ((String, PlanDay) -> Unit)? = null): List<PlanWeek> {
        val train = profile.trainDays.filter { it in 0..6 }.toSet()
        val choices = weekChoices(train, profile.longDay, profile.qualityDay)
        val baseLong = choices.long ?: -1
        val baseQuality = choices.quality ?: -1
        val period = profile.planDates() ?: return emptyList()
        val now = LocalDate.now()
        if (now > period.goal) return emptyList()
        val first = period.start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val elapsed = java.time.temporal.ChronoUnit.WEEKS.between(first, now).coerceAtLeast(0)
        // Retain the current training block and its previous week for the recovery gate.
        val firstWeek = (elapsed / 12 * 12 - 1).coerceAtLeast(0)
        val monday = first.plusWeeks(firstWeek)
        val count = java.time.temporal.ChronoUnit.WEEKS.between(monday, period.goal).toInt() + 1
        val model = CoachKnowledge.activeModel(profile, state)
        val rehab = TrainingSafety.inRehab(profile)
        val sessionProfile = if (rehab) profile.copy(mode = "elliptical") else profile
        val guide = TrainingPace.from(sessionProfile, state.optJSONObject("garmin"))
        // Unified overlay: user-edited days and applied AI days share one store; legacy coach.dayPlans is read as a fallback.
        val dayPlans = state.optJSONObject("dayPlans") ?: state.optJSONObject("coach")?.optJSONObject("dayPlans") ?: JSONObject()
        val weekEdits = state.optJSONObject("weekEdits") ?: JSONObject()
        val previousQuality = mutableListOf<String>()
        // 1：周期化从比赛日倒排，不再用 w % 12 的模运算。
        val totalWeeks = (java.time.temporal.ChronoUnit.WEEKS.between(first, period.goal).toInt() + 1).coerceAtLeast(1)
        val qualityExpected = !rehab && train.size >= 2 && model != "rehab_return"
        var growth = 0
        var factor = 1.0
        var lastNote = ""
        var lapsed = 0      // 8：连续“整周没练”的周数
        return PlanWeeks(count) { index ->
            val ordinal = firstWeek + index
            val w = (ordinal % 12).toInt()
            val ws = monday.plusWeeks(index.toLong())
            val weeksOut = (count - 1 - index).coerceAtLeast(0)
            // 2/3：用上一周的真实完成度、红灯、AI 评判与缺课情况，逐周递推 growth / factor。
            val sig = PlanAdapt.signal(state, profile, ws.minusWeeks(1), train, baseQuality, now, qualityExpected, first)
            if (sig != null) {
                val zero = sig.adherence != null && sig.adherence <= 0.0
                lapsed = if (zero) lapsed + 1 else 0
                growth = PlanAdapt.nextGrowth(growth, sig)
                factor = PlanAdapt.nextFactor(sig)
                lastNote = PlanAdapt.noteFor(sig)
                // 8：连续 2 周以上整周缺练 → 降阶重建（growth 归零，量先压 20–30%）。
                if (lapsed >= 2) {
                    growth = 0
                    factor = minOf(factor, if (lapsed == 2) 0.8 else 0.7)
                    lastNote = "连续缺练 $lapsed 周→降阶重建"
                }
            }
            val qGrowth = if (sig != null && (sig.missedQuality || sig.missed > 0)) max(growth - 1, 0) else growth
            val stage = PlanAdapt.stage(totalWeeks, weeksOut, growth, qGrowth, factor, lastNote)
            val edit = weekEdits.optJSONObject(ws.toString())
            val effLong = edit?.optInt("longDay", baseLong)?.takeIf { it in train } ?: baseLong
            val effQuality = edit?.optInt("qualityDay", baseQuality)?.takeIf { it in train && it != effLong } ?: baseQuality
            val others = train.filter { it != effLong && it != effQuality }.sorted()
            val sA = others.firstOrNull { (it + 1) % 7 != effQuality } ?: others.firstOrNull()
            val sB = others.firstOrNull { sA != null && abs(it - sA) in 2..5 && (it + 1) % 7 != effQuality }
            val wScale = (edit?.optDouble("scale", 1.0)?.takeIf { it.isFinite() && it in 0.3..1.3 } ?: 1.0) *
                stage.factor * (if (stage.taper) 0.75 else 1.0)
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
                        stage.phase == "基础期" || stage.deload -> "easyLong"
                        else -> "long"
                    }
                    i == effQuality -> PlanAdapt.qualityType(stage.phase, RaceDistance.forGoal(profile.goal), ordinal.toInt(), model)
                    model == "rehab_return" && (i == sA || i == sB) -> "rehab"
                    i == sA -> "strengthA"
                    i == sB -> "strengthB"
                    model == "rehab_return" -> if (i % 2 == 0) "e1" else "e2"
                    i % 2 == 0 -> "e1"
                    else -> "e2"
                }
                val rec = state.optJSONObject("daily")?.optJSONObject(iso)
                val planned = dayPlans.optJSONObject(iso)
                    ?.let { parseDayPlanStored(iso, it) }
                    // A hand-edited day may add a session on a rest weekday; an AI/manual-preset day follows the training days.
                    ?.takeIf { i in train || it.origin == "user" }
                    ?.let { stripUnselectedSleepText(it, rec?.optString("sleepQuality") == "low") }
                    ?.let { stored ->
                        val discomfort = (TrainingSafety.metric(rec, "pain") ?: 0.0) >= 2 ||
                            (TrainingSafety.metric(rec, "fatigue") ?: 0.0) >= 4
                        if (!rehab && !discomfort && profile.mode in setOf("running", "runwalk"))
                            stored.asRecoveryRunIfEasy()
                        else stored
                    }
                fun resolve(choice: String): PlanDay {
                    val manual = choice.isNotEmpty() || planned != null
                    val type = if (choice.isNotEmpty()) choice else defaultType
                    val base = planned ?: run {
                        val (role, tone) = ROLE_TONE[type] ?: Pair("训练", "low")
                        val runRole = if (!rehab && profile.mode in setOf("running", "runwalk")) when (type) {
                            "e1" -> if (profile.mode == "runwalk") "恢复走跑" else "恢复跑"
                            "e2" -> if (profile.mode == "runwalk") "轻松走跑" else "轻松跑"
                            "easyLong" -> if (profile.mode == "runwalk") "轻松长课" else "轻松长跑"
                            else -> role
                        } else role
                        val items = itemsForType(template, sessionProfile, type, w, wScale, stage)
                        val prepared = if (rehab) items.map { item ->
                            if (item.type == "elliptical" && item.segs.any { it.zone == "e1" }) item.copy(
                                title = if (item.title.startsWith("椭圆机（单车）")) item.title else "椭圆机（单车） ${item.title}",
                                segs = item.segs.map { it.copy(res = "—", inc = "—", rpm = "—") },
                                note = "伤病康复期低强度有氧，按 E1 心率控制；疼痛加重立即停止。"
                            ) else item
                        } else items
                        val title = if (choice.isNotEmpty()) manualChoices[type] else null
                        PlanDay(iso, DOWS[i], title ?: runRole, tone, prepared, prepared, manualTitle = title)
                    }
                    val actual = effective(profile, base, state, previousQuality, model, manual, stage.deload || stage.taper)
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
            val weekLabel = if (index == count - 1) {
                if (profile.goalDayTitle == "比赛日") "比赛周" else "目标周"
            } else stage.label
            PlanWeek(index, "第 ${ordinal + 1} 周 · $weekLabel", ws.toString(), days, note = if (sig != null) lastNote else "")
        }
    }
}

/** Lenient parser for stored day overlays (hand edits and applied AI days): any dose the user chose is kept. */
internal fun parseDayPlanStored(iso: String, o: JSONObject): PlanDay? {
    val arr = o.optJSONArray("items") ?: return null
    val items = ArrayList<PlanItem>()
    for (i in 0 until arr.length()) {
        val it = arr.optJSONObject(i) ?: continue
        val type = it.optString("type", "").trim().ifBlank { return null }
        val segs = ArrayList<Seg>()
        it.optJSONArray("segs")?.let { sa ->
            for (k in 0 until sa.length()) {
                val sg = sa.optJSONObject(k) ?: continue
                val min = sg.optInt("min", -1)
                if (min <= 0) continue
                segs += Seg(
                    label = sg.optString("label", "").trim().ifBlank { "分段 ${k + 1}" },
                    min = min,
                    res = sg.optString("res", "–"), inc = sg.optString("inc", "–"), rpm = sg.optString("rpm", "–"),
                    zone = sg.optString("zone", "e1").trim().ifBlank { "e1" }
                )
            }
        }
        val list = ArrayList<StrengthItem>()
        it.optJSONArray("list")?.let { la ->
            for (k in 0 until la.length()) {
                val ex = la.optJSONObject(k) ?: continue
                val name = ex.optString("name", "").trim()
                if (name.isEmpty()) continue
                list += StrengthItem(name, ex.optString("detail", "").trim())
            }
        }
        val title = it.optString("title", "").trim().ifBlank { it.optString("short", "").trim().ifBlank { type } }
        items += PlanItem(type, it.optString("short", "").trim().ifBlank { title.take(16) }, title, segs, list, it.optString("note", ""))
    }
    if (items.isEmpty()) return null
    val tone = o.optString("tone", "").takeIf { it in setOf("low", "hard", "rest", "test") }
        ?: when {
            items.all { it.type == "rest" } -> "rest"
            items.any { it.type == "test" } -> "test"
            items.any { item -> item.segs.any { it.zone in setOf("z3", "z4", "z5") } } -> "hard"
            else -> "low"
        }
    val role = o.optString("role", "").trim().ifBlank { "训练" }.take(32)
    return PlanDay(iso, dowOf(iso), role, tone, items, items, dynDetail = o.optString("reason", ""),
        origin = o.optString("origin", "").trim().takeIf { it.isNotEmpty() })
}

/** 每日滚动快照：每天首次写盘时把状态另存一份到 files/backups，保留最近 7 天。 */
internal object PaceSnapshots {
    const val MAX = 7
    fun fileName(day: String): String = "state-$day.json"
    /** 按文件名（ISO 日期前缀）排序后只保留最新 max 份。 */
    fun keep(names: List<String>, max: Int = MAX): List<String> = names.sorted().takeLast(max)
}

class PaceStore(context: Context) {
    private val appDir: java.io.File = context.applicationContext.filesDir
    private val prefs: SharedPreferences = context.getSharedPreferences("pace_elite_state", Context.MODE_PRIVATE)
    private val detailPrefs: SharedPreferences = context.getSharedPreferences("pace_elite_activity_details", Context.MODE_PRIVATE)
    private val webCachePrefs: SharedPreferences = context.getSharedPreferences("pace_elite_web_cache", Context.MODE_PRIVATE)
    var data: JSONObject by mutableStateOf(defaultState())
        private set

    // 写盘：序列化与 SharedPreferences 写入都放到单线程后台执行，并合并过期快照（只写最新一份）。
    // 这些属性必须在 init { load() } 之前初始化（load 里可能触发 save）。
    private val saveExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "pace-state-writer").apply { isDaemon = true }
    }
    private val saveSeq = java.util.concurrent.atomic.AtomicLong(0)
    private val saveLatest = java.util.concurrent.atomic.AtomicLong(0)
    private var keyBlobCache: String? = null
    private var keyPlainCache: String = ""
    // 修订号的起点按实例随机化（进程内单调递增），避免不同实例/不同次启动撞到同一缓存键。
    private var revCounter: Long = (System.nanoTime() and 0xFFFFFFFFL) shl 20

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
            put("webSearch", true); put("thinkLevel", "mid")
        })
        put("aiLog", JSONArray()); put("aiSummary", "")
        put("beliefs", JSONArray())            // 教练信念账本：{id, claim, basis, confidence, hits, misses, createdAt, lastChecked, status}
        put("coach", JSONObject().apply {
            put("model", ""); put("modelName", ""); put("modelReason", "")
            put("dayPlans", JSONObject()); put("lastAdjustAt", ""); put("lastSummary", "")
        })
        put("garmin", JSONObject().apply {
            put("connected", false); put("account", ""); put("activities", JSONArray()); put("health", JSONArray())
            put("lastSync", ""); put("error", ""); put("days", 60)
        })
        put("update", JSONObject().apply { put("url", "") })
        put("dayPlans", JSONObject())          // iso -> stored day overlay {origin, role, tone, items…}
        put("dayPlanSuggestions", JSONObject()) // pending AI suggestion that only applies on confirmation
        put("activityLinks", JSONObject())      // iso -> linked activity id
        put("dayReviews", JSONObject())         // iso -> AI completion verdict for the linked activity
        put("weekEdits", JSONObject())          // week monday iso -> { longDay, qualityDay, scale }
        put("notify", JSONObject().apply { put("enabled", false) })   // 今日训练通知 / 每日 08:00 提醒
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
        var parsedOk = false
        try {
            val raw = prefs.getString("state", "") ?: ""
            if (raw.isNotEmpty()) {
                val parsed = JSONObject(raw)
                deepMerge(fresh, parsed)
                parsedOk = true
            }
        } catch (_: Exception) {}
        if (!parsedOk) {
            // 主状态损坏：退回最近一份每日快照，避免打开应用变成空数据。
            try { latestSnapshotText()?.let { deepMerge(fresh, JSONObject(it)) } } catch (_: Exception) {}
        }
        // 没走完引导的旧状态里可能还留着以前写死的预置资料，清掉，让用户自己填。
        val saved = fresh.optJSONObject("profile")
        if (saved == null || !saved.optBoolean("onboarded", false)) {
            fresh.put("profile", defaultState().optJSONObject("profile"))
        }
        // 3.x / 4.0：AI 的日课表存在 coach.dayPlans，迁移到统一的 dayPlans（origin=ai）。
        val legacy = fresh.optJSONObject("coach")?.optJSONObject("dayPlans")
        if (legacy != null && legacy.length() > 0) {
            val merged = fresh.optJSONObject("dayPlans") ?: JSONObject().also { fresh.put("dayPlans", it) }
            for (k in legacy.keys()) {
                if (merged.has(k)) continue
                val row = legacy.optJSONObject(k) ?: continue
                merged.put(k, JSONObject(row.toString()).put("origin", row.optString("origin", "").ifBlank { "ai" }))
            }
            fresh.optJSONObject("coach")?.remove("dayPlans")
        }
        // API Key 加密迁移：旧版明文 → Keystore AES-GCM 密文；state 里只保留密文。
        var migratedKey = false
        try {
            val ai = fresh.optJSONObject("ai")
            val stored = ai?.optString("apiKey", "").orEmpty()
            if (stored.isNotEmpty() && !stored.startsWith(SecretStore.PREFIX)) {
                ai?.put("apiKey", SecretStore.encrypt(stored))
                migratedKey = true
            }
        } catch (_: Exception) {}
        data = fresh
        if (migratedKey) save()
    }

    /** 当前有效的 API Key 明文（仅在内存里用于请求，不落盘）。 */
    fun aiKey(): String {
        val blob = data.optJSONObject("ai")?.optString("apiKey", "").orEmpty()
        if (blob == keyBlobCache) return keyPlainCache
        val plain = if (blob.isEmpty()) "" else SecretStore.decrypt(blob)
        keyBlobCache = blob
        keyPlainCache = plain
        return plain
    }

    /** 保存 API Key：加密后写入 state.ai.apiKey（空串表示清除）。 */
    fun setAiKey(plain: String) {
        val blob = SecretStore.encrypt(plain)
        keyBlobCache = blob
        keyPlainCache = plain.trim()
        mutate { st ->
            val cfg = st.optJSONObject("ai") ?: JSONObject().also { st.put("ai", it) }
            cfg.put("apiKey", blob)
        }
    }

    fun save() {
        try { data.put("_savedAt", System.currentTimeMillis()) } catch (_: Exception) {}
        val snapshot = data
        val seq = saveSeq.incrementAndGet()
        saveLatest.set(seq)
        try {
            saveExecutor.execute {
                if (seq < saveLatest.get()) return@execute   // 已有更新的快照排队，跳过这次
                try {
                    prefs.edit().putString("state", snapshot.toString()).apply()
                    writeDailySnapshot(snapshot)
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {
        }
    }

    private val backupDir: java.io.File get() = java.io.File(appDir, "backups")

    /** 每天第一次写盘后落一份快照（后台写盘线程），保留最近 7 份。 */
    private fun writeDailySnapshot(snapshot: JSONObject) {
        try {
            val dir = backupDir
            if (!dir.exists() && !dir.mkdirs()) return
            val f = java.io.File(dir, PaceSnapshots.fileName(LocalDate.now().toString()))
            if (f.exists()) return
            f.writeText(snapshot.toString())
            val names = dir.list { _, n -> n.startsWith("state-") && n.endsWith(".json") }?.toList().orEmpty()
            val keep = PaceSnapshots.keep(names).toSet()
            names.filter { it !in keep }.forEach { runCatching { java.io.File(dir, it).delete() } }
        } catch (_: Exception) {
        }
    }

    private fun latestSnapshotText(): String? = try {
        val dir = backupDir
        dir.list { _, n -> n.startsWith("state-") && n.endsWith(".json") }?.sorted()?.lastOrNull()
            ?.let { java.io.File(dir, it).readText() }
    } catch (_: Exception) {
        null
    }

    /** 最新一份每日快照的日期（YYYY-MM-DD；没有快照时 null）。 */
    fun latestSnapshotDay(): String? =
        backupDir.list { _, n -> n.startsWith("state-") && n.endsWith(".json") }?.sorted()?.lastOrNull()
            ?.removePrefix("state-")?.removeSuffix(".json")

    /** 从最新快照恢复（状态损坏 / 误操作时用）。 */
    @Synchronized
    fun restoreLatestSnapshot(): Boolean = latestSnapshotText()?.let { importState(it) } ?: false

    @Synchronized
    fun mutate(block: (JSONObject) -> Unit) {
        val next = JSONObject(data.toString())
        block(next)
        // 单调修订号：让 PlanEngine.generateWeeks 的缓存键不再需要每次把整个状态序列化一遍。
        next.put("_rev", ++revCounter)
        data = next
        captureTodaySnapshot()
        save()
    }

    /** 每天最后一次 mutate 之后的判定冻结成历史快照（见 PlanEngine.effective 的 dayEval 读取）。 */
    private fun captureTodaySnapshot() {
        try {
            val p = profile()
            if (!p.onboarded) return
            val today = LocalDate.now().toString()
            val day = PlanEngine.generateWeeks(p, template(), data).dayForDate(today) ?: return
            PlanEngine.captureDaySnapshot(data, day)
        } catch (_: Exception) {
        }
    }

    fun reload() = load()

    /** 文献检索缓存（7 天 TTL 由 CoachResearch 控制；这里只负责存取与上限 200 条）。 */
    fun webCacheGet(key: String): String? = try {
        webCachePrefs.getString("c_" + key.hashCode().toUInt().toString(16), null)
    } catch (_: Exception) {
        null
    }

    @Synchronized
    fun webCachePut(key: String, value: String) {
        try {
            val k = "c_" + key.hashCode().toUInt().toString(16)
            val ids = webCachePrefs.getString("ids", "").orEmpty().split("|").filter { it.isNotBlank() }.toMutableList()
            ids.remove(k)
            ids.add(0, k)
            val ed = webCachePrefs.edit().putString(k, value)
            while (ids.size > 200) ed.remove(ids.removeAt(ids.lastIndex))
            ed.putString("ids", ids.joinToString("|")).apply()
        } catch (_: Exception) {
        }
    }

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

    /** Merge imported FIT / TCX / GPX activities into the local activity list and cache their detail. */
    @Synchronized
    internal fun addImportedActivities(items: List<ImportedActivity>): Int {
        if (items.isEmpty()) return 0
        mutate { st ->
            val garmin = st.optJSONObject("garmin") ?: JSONObject().also { st.put("garmin", it) }
            val old = garmin.optJSONArray("activities") ?: JSONArray()
            garmin.put("activities", mergeImportedActivities(old, items))
        }
        items.forEach { item ->
            val id = item.summary.optString("id", "")
            if (id.isNotEmpty()) saveActivityDetail(id, item.detail)
        }
        return items.size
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
            z3Min = t.optInt("z3Min", 20), reps = t.optInt("reps", 5), workMin = t.optInt("workMin", 5), restMin = t.optInt("restMin", 2),
            pulsesReps = t.optInt("pulsesReps", 15).coerceIn(3, 30),
            pulsesWorkMin = t.optInt("pulsesWorkMin", 1).coerceIn(1, 5),
            pulsesRestMin = t.optInt("pulsesRestMin", 1).coerceIn(1, 5)
        )
    }

    fun saveTemplate(t: TemplatePlan) {
        mutate { st ->
            st.put("template", JSONObject().apply {
                put("e1Min", t.e1Min); put("e2Min", t.e2Min); put("longMin", t.longMin); put("z3Min", t.z3Min)
                put("reps", t.reps); put("workMin", t.workMin); put("restMin", t.restMin)
                put("pulsesReps", t.pulsesReps); put("pulsesWorkMin", t.pulsesWorkMin); put("pulsesRestMin", t.pulsesRestMin)
            })
        }
    }

    /* ---------------- unified day overlays, week edits, activity links, AI reviews ---------------- */

    fun dayPlan(iso: String): JSONObject? = data.optJSONObject("dayPlans")?.optJSONObject(iso)

    fun putDayPlan(iso: String, plan: JSONObject) {
        mutate { st ->
            val plans = st.optJSONObject("dayPlans") ?: JSONObject().also { st.put("dayPlans", it) }
            plans.put(iso, plan)
            st.optJSONObject("overrides")?.remove(iso)
        }
    }

    fun clearDayPlan(iso: String) {
        mutate { st ->
            st.optJSONObject("dayPlans")?.remove(iso)
            st.optJSONObject("overrides")?.remove(iso)
        }
    }

    fun weekEdit(mondayIso: String): JSONObject? = data.optJSONObject("weekEdits")?.optJSONObject(mondayIso)

    fun setWeekEdit(mondayIso: String, longDay: Int?, qualityDay: Int?, scale: Double) {
        mutate { st ->
            val edits = st.optJSONObject("weekEdits") ?: JSONObject().also { st.put("weekEdits", it) }
            val row = JSONObject()
            if (longDay != null && longDay in 0..6) row.put("longDay", longDay)
            if (qualityDay != null && qualityDay in 0..6) row.put("qualityDay", qualityDay)
            row.put("scale", scale.coerceIn(0.3, 1.3))
            edits.put(mondayIso, row)
        }
    }

    fun clearWeekEdit(mondayIso: String) {
        mutate { it.optJSONObject("weekEdits")?.remove(mondayIso) }
    }

    fun activityLink(iso: String): String = data.optJSONObject("activityLinks")?.optString(iso, "").orEmpty()

    fun setActivityLink(iso: String, activityId: String?) {
        mutate { st ->
            val links = st.optJSONObject("activityLinks") ?: JSONObject().also { st.put("activityLinks", it) }
            if (activityId.isNullOrBlank()) {
                links.remove(iso)
                st.optJSONObject("dayReviews")?.remove(iso)
            } else links.put(iso, activityId)
        }
    }

    fun dayReview(iso: String): JSONObject? = data.optJSONObject("dayReviews")?.optJSONObject(iso)

    fun putDayReview(iso: String, review: JSONObject) {
        mutate { st ->
            val reviews = st.optJSONObject("dayReviews") ?: JSONObject().also { st.put("dayReviews", it) }
            reviews.put(iso, review)
        }
    }

    fun planSuggestion(): JSONObject? = data.optJSONObject("dayPlanSuggestions")?.takeIf { it.length() > 0 }

    fun clearPlanSuggestion() { mutate { it.remove("dayPlanSuggestions") } }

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

/** Merge imported activities into the stored list: same id is replaced, never duplicated; newest first. */
internal fun mergeImportedActivities(existing: JSONArray, items: List<ImportedActivity>): JSONArray {
    val incoming = LinkedHashMap<String, JSONObject>()
    for (item in items) {
        val id = item.summary.optString("id", "")
        if (id.isNotEmpty()) incoming[id] = item.summary
    }
    val merged = ArrayList<JSONObject>()
    val replaced = HashSet<String>()
    for (i in 0 until existing.length()) {
        val a = existing.optJSONObject(i) ?: continue
        val id = a.optString("id", "")
        val replacement = if (id.isNotEmpty()) incoming[id] else null
        if (replacement != null) {
            if (replaced.add(id)) merged += replacement
        } else merged += a
    }
    for ((id, act) in incoming) if (id !in replaced) merged += act
    val out = JSONArray()
    merged.sortedByDescending { it.optString("start", "") }.forEach { out.put(it) }
    return out
}
