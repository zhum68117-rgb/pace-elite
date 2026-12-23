package com.pace.elite

import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** 从比赛日倒排出来的一周结构。取代过去 `w % 12` 的模运算。 */
internal data class WeekStage(
    val weeksOut: Int,      // 0 = 比赛周
    val taper: Boolean,     // 赛前减量期（最后 1–2 周）
    val deload: Boolean,    // 建设期内的每 4 周减量周
    val phase: String,      // 基础期 / 专项期 / 强化期 / 减量期 / 比赛周
    val growth: Int,        // 0..2 自适应递增档（来自上周完成度与恢复）
    val qualityGrowth: Int, // 质量课专用递增档：上周质量课没完成就顺延一档
    val factor: Double,     // 0.9..1.0 自适应缩放
    val note: String        // 为什么这样调
) {
    val label: String get() = when {
        weeksOut == 0 -> "比赛周"
        taper -> "减量期"
        deload -> "减量周"
        else -> phase
    }
}

/** 上周的完成/恢复/评判信号，用来驱动下一周的 growth / factor。 */
internal data class WeekSignal(
    val adherence: Double?,   // 已完成 / 已过期计划训练日；null = 该周还没有可评估的日子
    val redDays: Int,         // 该周 evaluate() 判为 red 的天数
    val over: Int,            // AI 评判「超量」
    val partial: Int,         // AI 评判「部分完成」
    val missed: Int,          // AI 评判「未完成」
    val missedQuality: Boolean // 该周质量课日已过期但没完成
)

/** 本地 EWMA 负荷（无 Garmin ACWR 时的兜底，也用于上下文）。 */
internal data class LoadState(
    val atl: Double,     // 7 日指数负荷
    val ctl: Double,     // 42 日指数负荷
    val ratio: Double,   // ATL / CTL
    val samples: Int,    // 近 42 天里有负荷的天数
    val unit: String     // "load" 或 "分钟"
)

/** 由 Garmin 健康数据滚动算出的 HRV / 静息心率个人基线。 */
data class HealthBaseline(
    val hrvDays: Int,
    val hrvMeanLn: Double?,   // ln(rMSSD) 均值
    val hrvSdLn: Double?,
    val hrvMedian: Double?,   // 线性中位数，便于显示
    val rhrDays: Int,
    val rhrMean: Double?,
    val rhrSd: Double?
)

/** 心率锚点（HRR 储备心率区间），HRmax 优先用活动观测到的最高心率。 */
internal data class HrAnchors(
    val hrMax: Int,
    val hrr: Int,
    val lt1: IntRange,
    val lt2: IntRange,
    val hrMaxSource: String,
    val garminLthr: Int?,
    val lthrDrift: Int?
)

/** 一节阈值课的具体处方（组数 × 每组分钟 × 休息）。 */
internal data class ThresholdSpec(val reps: Int, val workMin: Int, val restMin: Int, val note: String)

internal object PlanAdapt {

    // ───────────── 1. 倒排周期化 ─────────────

    fun taperWeeks(totalWeeks: Int): Int = when {
        totalWeeks <= 3 -> 0
        totalWeeks <= 7 -> 1
        else -> 2
    }

    fun stage(totalWeeks: Int, weeksOut: Int, growth: Int, qualityGrowth: Int, factor: Double, note: String = ""): WeekStage {
        val tw = taperWeeks(totalWeeks)
        val taper = weeksOut in 0 until tw
        val toTaper = weeksOut - tw                          // >0 = 还在建设期
        // 每 4 周一个减量周：从计划第 1 周开始数（第 4、8、12… 周），第一个周期周不减量。
        val idx = totalWeeks - 1 - weeksOut
        val deload = !taper && weeksOut > 0 && idx % 4 == 3
        val phase = when {
            weeksOut == 0 -> "比赛周"
            taper -> "减量期"
            else -> {
                val build = (totalWeeks - tw - 1).coerceAtLeast(1)
                val frac = toTaper.toDouble() / build
                when {
                    frac > 0.62 -> "基础期"
                    frac > 0.30 -> "专项期"
                    else -> "强化期"
                }
            }
        }
        return WeekStage(min(weeksOut, 9999), taper, deload, phase, growth.coerceIn(0, 2),
            qualityGrowth.coerceIn(0, 2), factor.coerceIn(0.85, 1.0), note)
    }

    // ───────────── 2. 自适应剂量信号 ─────────────

    fun signal(state: JSONObject, profile: Profile, ws: LocalDate, trainDays: Set<Int>, qualityDay: Int,
               today: LocalDate, qualityExpected: Boolean, planStart: LocalDate = LocalDate.MIN): WeekSignal? {
        // 只评估“计划开始之后、且已经完整过去”的周：本周还在进行中，开始前的空周也不算 0% 完成。
        if (!ws.plusDays(6).isBefore(today)) return null
        if (ws.isBefore(planStart)) return null
        val done = state.optJSONObject("done") ?: JSONObject()
        val daily = state.optJSONObject("daily")
        val reviews = state.optJSONObject("dayReviews")
        // 8：Garmin 同步来的活动也算“练了”，不再只认手动打卡。
        val actDays = HashSet<String>()
        for (a in CoachKnowledge.recentActivities(state, 40)) {
            val d = a.optString("date", a.optString("start", "")).take(10)
            if (d.length == 10) actDays += d
        }
        fun trained(iso: String) = done.optBoolean(iso, false) || iso in actDays
        var planned = 0
        var completed = 0
        var redDays = 0
        var over = 0
        var partial = 0
        var missed = 0
        for (i in 0..6) {
            val d = ws.plusDays(i.toLong())
            if (d.isAfter(today)) continue
            val iso = d.toString()
            val dow = d.dayOfWeek.value - 1
            if (dow in trainDays) {
                planned++
                if (trained(iso)) completed++
            }
            daily?.optJSONObject(iso)?.let { rec ->
                if (PlanEngine.hasMetrics(rec) && PlanEngine.evaluate(profile, rec).status == "red") redDays++
            }
            when (reviews?.optJSONObject(iso)?.optString("verdict", "").orEmpty()) {
                "超量" -> over++
                "部分完成" -> partial++
                "未完成" -> missed++
            }
        }
        var missedQuality = false
        if (qualityExpected && qualityDay in 0..6) {
            val qd = ws.plusDays(qualityDay.toLong())
            if (!qd.isAfter(today)) {
                val iso = qd.toString()
                missedQuality = !trained(iso) && reviews?.optJSONObject(iso) == null
            }
        }
        if (planned == 0 && redDays == 0 && over + partial + missed == 0) return null
        return WeekSignal(if (planned == 0) null else completed.toDouble() / planned, redDays, over, partial, missed, missedQuality)
    }

    /** 上周完成 ≥85% 且无红灯 → 递增一档；<60% / 连续红灯 / 超量 / 缺质量课 → 回退一档。 */
    fun nextGrowth(prev: Int, s: WeekSignal): Int = when {
        s.redDays >= 2 -> 0
        s.over > 0 -> max(prev - 1, 0)
        s.missed > 0 || s.missedQuality -> max(prev - 1, 0)
        s.adherence == null -> prev
        s.adherence >= 0.85 && s.redDays == 0 && s.partial < 2 -> min(prev + 1, 2)
        s.adherence < 0.60 -> max(prev - 1, 0)
        else -> prev
    }

    fun nextFactor(s: WeekSignal): Double = when {
        s.redDays >= 2 || s.over > 0 -> 0.9
        s.adherence != null && s.adherence < 0.60 -> 0.9
        s.partial >= 2 -> 0.95
        else -> 1.0
    }

    fun noteFor(s: WeekSignal): String = when {
        s.redDays >= 2 -> "上周 2 天红灯→回退"
        s.over > 0 -> "上周超量→降 10%"
        s.missed > 0 || s.missedQuality -> "上周质量课未完成→顺延"
        s.adherence == null -> ""
        s.adherence >= 0.85 -> "上周完成 ${(s.adherence * 100).roundToInt()}%→递增"
        s.adherence < 0.60 -> "上周完成 ${(s.adherence * 100).roundToInt()}%→回退"
        else -> "上周完成 ${(s.adherence * 100).roundToInt()}%→持平"
    }

    // ───────────── 3. 专项化质量课 ─────────────

    /** 质量课类型：阶段 × 目标距离（5K/10K/半马/全马），完全动态。 */
    fun qualityType(phase: String, distance: RaceDistance?, ord: Int, model: String): String {
        if (model == "rehab_return") return "e1"
        if (phase == "比赛周") return "e1"
        if (phase == "减量期") return "threshold"            // 减量保强度：只留短阈值
        val seq: List<String> = when (phase) {
            "基础期" -> listOf("subThreshold", "subThreshold", "threshold")
            "专项期" -> when (distance) {
                RaceDistance.FIVE -> listOf("pulses", "pulses", "threshold")
                RaceDistance.TEN -> listOf("threshold", "pulses", "threshold")
                RaceDistance.HALF -> listOf("threshold", "subThreshold", "threshold")
                RaceDistance.FULL -> listOf("subThreshold", "threshold", "threshold")
                null -> listOf("threshold", "threshold", "pulses")
            }
            else -> when (distance) {   // 强化期
                RaceDistance.FIVE -> listOf("pulses", "threshold", "pulses")
                RaceDistance.TEN -> listOf("threshold", "pulses", "threshold")
                RaceDistance.HALF -> listOf("threshold", "threshold", "subThreshold")
                RaceDistance.FULL -> listOf("threshold", "subThreshold", "threshold")
                null -> listOf("threshold", "pulses", "threshold")
            }
        }
        return seq[((ord % seq.size) + seq.size) % seq.size]
    }

    /** 阈值课专项化：距离越短→单段越短、组数越多；越接近比赛→越专项；减量期保强度降容量。 */
    fun thresholdSpec(distance: RaceDistance?, phase: String, template: TemplatePlan, shrink: Boolean): ThresholdSpec {
        val tReps = template.reps.coerceIn(1, 10)
        val tWork = template.workMin.coerceIn(1, 15)
        val tRest = template.restMin.coerceIn(1, 8)
        if (distance == null) {
            val reps = if (shrink) max(1, (tReps * 0.6).roundToInt()) else tReps
            return ThresholdSpec(reps, tWork, tRest, "模板")
        }
        // (组数, 每组分钟, 休息秒→分钟)
        val (r, w, rest) = when (distance) {
            RaceDistance.FIVE -> when (phase) {
                "基础期" -> Triple(6, 4, 1)
                "专项期" -> Triple(8, 3, 1)
                "强化期" -> Triple(10, 2, 1)
                else -> Triple(4, 3, 1)
            }
            RaceDistance.TEN -> when (phase) {
                "基础期" -> Triple(5, 5, 2)
                "专项期" -> Triple(6, 5, 2)
                "强化期" -> Triple(8, 4, 1)
                else -> Triple(4, 4, 2)
            }
            RaceDistance.HALF -> when (phase) {
                "基础期" -> Triple(3, 10, 2)
                "专项期" -> Triple(4, 8, 2)
                "强化期" -> Triple(5, 6, 2)
                else -> Triple(3, 6, 2)
            }
            RaceDistance.FULL -> when (phase) {
                "基础期" -> Triple(2, 20, 3)
                "专项期" -> Triple(3, 12, 2)
                "强化期" -> Triple(4, 10, 2)
                else -> Triple(2, 12, 3)
            }
        }
        val reps = if (shrink) max(1, (r * 0.6).roundToInt()) else r
        return ThresholdSpec(reps, w, rest, "${distance.label}·$phase")
    }

    // ───────────── 10. 力量渐进（4 周线性波浪） ─────────────

    private fun bumpReps(rest: String): String {
        val m = Regex("""^(\d+)(?:–(\d+))?""").find(rest) ?: return rest
        val next = rest.getOrNull(m.range.last + 1)
        if (next == 's' || next == '秒') return rest        // 时间型动作（30–45s）不加次数
        val a = m.groupValues[1].toInt()
        val b = m.groupValues[2].toIntOrNull()
        val tail = rest.substring(m.range.last + 1)
        return if (b != null) "${a + 2}–${b + 2}$tail" else "${a + 2}$tail"
    }

    /** growth 1 → 每组多 1 组；growth 2 → 再多 2 次；减量/减量期 → 少 1 组。组数上限 5。 */
    fun progressStrength(list: List<StrengthItem>, growth: Int, deload: Boolean): List<StrengthItem> {
        if (growth <= 0 && !deload) return list
        val head = Regex("""^(\d+)\s*×\s*(.+)$""")
        return list.map { item ->
            val m = head.find(item.detail) ?: return@map item
            var sets = m.groupValues[1].toInt()
            var rest = m.groupValues[2]
            if (deload) sets = (sets - 1).coerceAtLeast(1)
            else if (growth >= 1) sets = (sets + 1).coerceAtMost(5)
            if (!deload && growth >= 2) rest = bumpReps(rest)
            item.copy(detail = "$sets×$rest")
        }
    }

    // ───────────── 4. 本地 EWMA 负荷 ─────────────

    fun loadState(state: JSONObject, iso: String): LoadState? {
        val acts = CoachKnowledge.recentActivities(state, 42)
        if (acts.isEmpty()) return null
        var useLoad = false
        for (a in acts) if ((CoachKnowledge.num(a, "load") ?: 0.0) > 0) { useLoad = true; break }
        val byDay = HashMap<String, Double>()
        for (a in acts) {
            val d = a.optString("date", a.optString("start", "")).take(10)
            if (d.length != 10) continue
            val v = if (useLoad) (CoachKnowledge.num(a, "load") ?: 0.0).coerceAtLeast(0.0)
            else (CoachKnowledge.num(a, "durationSec") ?: 0.0).coerceAtLeast(0.0) / 60.0
            if (v <= 0) continue
            byDay[d] = (byDay[d] ?: 0.0) + v
        }
        if (byDay.isEmpty()) return null
        val end = runCatching { LocalDate.parse(iso) }.getOrNull() ?: LocalDate.now()
        var atl = 0.0
        var ctl = 0.0
        for (i in 41 downTo 0) {
            val d = end.minusDays(i.toLong()).toString()
            val v = byDay[d] ?: 0.0
            atl += (v - atl) / 7.0
            ctl += (v - ctl) / 42.0
        }
        if (ctl <= 0.0) return null
        return LoadState(atl, ctl, atl / ctl, byDay.size, if (useLoad) "load" else "分钟")
    }

    // ───────────── 5. 动态 HRV / 静息心率基线 ─────────────

    fun healthBaseline(state: JSONObject, iso: String): HealthBaseline {
        val end = runCatching { LocalDate.parse(iso) }.getOrNull() ?: LocalDate.now()
        val health = state.optJSONObject("garmin")?.optJSONArray("health") ?: return HealthBaseline(0, null, null, null, 0, null, null)
        val hrvLn = ArrayList<Double>()
        val rhr = ArrayList<Double>()
        val rhrRecent = ArrayList<Double>()
        for (i in 0 until health.length()) {
            val o = health.optJSONObject(i) ?: continue
            val d = runCatching { LocalDate.parse(o.optString("date", "").take(10)) }.getOrNull() ?: continue
            val age = ChronoUnit.DAYS.between(d, end)
            if (age !in 0..42) continue
            val h = CoachKnowledge.num(o, "hrv")?.takeIf { it > 0 }
            if (h != null) hrvLn += ln(h)
            val r = CoachKnowledge.num(o, "rhr")?.takeIf { it in 25.0..120.0 }
            if (r != null) {
                rhr += r
                if (age in 0..6) rhrRecent += r
            }
        }
        fun mean(xs: List<Double>) = if (xs.isEmpty()) null else xs.sum() / xs.size
        fun sd(xs: List<Double>, m: Double?): Double? {
            if (xs.size < 3 || m == null) return null
            return sqrt(xs.sumOf { (it - m) * (it - m) } / (xs.size - 1))
        }
        val mHrv = mean(hrvLn)
        val rbase = if (rhrRecent.size >= 3) mean(rhrRecent) else mean(rhr)
        return HealthBaseline(
            hrvDays = hrvLn.size, hrvMeanLn = mHrv, hrvSdLn = sd(hrvLn, mHrv),
            hrvMedian = mHrv?.let { exp(it) },
            rhrDays = rhr.size, rhrMean = rbase, rhrSd = sd(rhr, mean(rhr))
        )
    }

    // ───────────── 6/12. 心率锚点（HRmax 用 Garmin 活动观测值校正） ─────────────

    fun anchors(profile: Profile, state: JSONObject): HrAnchors? {
        if (profile.lthr !in 80..240) return null
        val observed = CoachKnowledge.recentActivities(state, 180)
            .mapNotNull { CoachKnowledge.num(it, "maxHR")?.takeIf { v -> v in 100.0..230.0 } }
            .maxOrNull()?.roundToInt()
        val est = (profile.lthr / 0.885).roundToInt()
        val fromActivity = observed != null && observed > est
        val hrMax = max(est, observed ?: 0).coerceIn(profile.lthr + 5, 220)
        val rhr = profile.baseRhr
        val hrr = if (rhr in 25..120 && rhr < hrMax) hrMax - rhr else 0
        if (hrr <= 0) return null
        fun band(a: Double, b: Double) = (rhr + hrr * a).roundToInt()..(rhr + hrr * b).roundToInt()
        val garminLthr = state.optJSONObject("garmin")?.optInt("runningLthr", 0)?.takeIf { it in 80..240 }
        return HrAnchors(hrMax, hrr, band(0.75, 0.82), band(0.85, 0.89),
            if (fromActivity) "活动观测最高心率 $observed" else "LTHR÷0.885 估算",
            garminLthr, garminLthr?.let { it - profile.lthr })
    }

    /** 某一天所在周的阶段（用于 AI 上下文；不含自适应信号）。 */
    fun stageFor(profile: Profile, iso: String): WeekStage? {
        val period = profile.planDates() ?: return null
        val date = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return null
        val monday = period.start.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
        val total = (ChronoUnit.WEEKS.between(monday, period.goal).toInt() + 1).coerceAtLeast(1)
        val fromStart = ChronoUnit.WEEKS.between(monday, date).toInt().coerceAtLeast(0)
        return stage(total, (total - 1 - fromStart).coerceAtLeast(0), 0, 0, 1.0)
    }

    /** 整段计划的结构摘要（给 AI 上下文的“周期阶段”块）。 */
    fun outline(profile: Profile): String {
        val period = profile.planDates() ?: return ""
        val monday = period.start.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
        val total = (ChronoUnit.WEEKS.between(monday, period.goal).toInt() + 1).coerceAtLeast(1)
        val tw = taperWeeks(total)
        return "总 $total 周（倒排）：基础/专项/强化期共 ${(total - tw).coerceAtLeast(0)} 周（每 4 周一个减量周）+ 赛前减量 $tw 周"
    }
}
