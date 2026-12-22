package com.pace.elite

import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit

internal fun planDate(value: String): LocalDate? {
    val raw = value.trim()
    if (raw.length != 10) return null
    return runCatching { LocalDate.parse(raw) }.getOrNull()?.takeIf { it.year in 1..9999 }
}

/** The race is visible in the calendar, but only earlier days can have workouts. */
internal data class PlanDates(val start: LocalDate, val goal: LocalDate) {
    fun workoutDaysFrom(iso: String): Int {
        val day = planDate(iso) ?: return 0
        if (day < start || day >= goal) return 0
        return ChronoUnit.DAYS.between(day, goal).coerceAtMost(7).toInt()
    }
}

internal fun Profile.planDates(): PlanDates? {
    val start = planDate(startDate) ?: return null
    val end = planDate(goalDate) ?: return null
    return if (start <= end) PlanDates(start, end) else null
}

internal fun Profile.canSchedule(iso: String) = (planDates()?.workoutDaysFrom(iso) ?: 0) > 0
internal val Profile.goalDayTitle get() = if (goal.trim() == "康复") "目标日" else "比赛日"

internal fun Profile.dateNotice(iso: String, state: JSONObject): PlanDay {
    val period = planDates()
    val date = planDate(iso)
    val (title, text) = when {
        period == null || date == null -> "请检查计划日期" to "请在个人资料中核对开始日期和目标日期。"
        date < period.start -> "计划尚未开始" to "${period.start} 开始训练，${period.goal} 为$goalDayTitle。"
        date == period.goal -> goalDayTitle to "$goal · ${period.goal}，当天不另排训练。"
        date > period.goal -> "本期计划已结束" to "$goal · ${period.goal} 已结束。设置新目标后可继续排课。"
        else -> "暂无课表" to "请核对当前计划日期。"
    }
    val assessment = PlanEngine.recordForDate(state, iso)?.takeIf(PlanEngine::hasMetrics)
        ?.let { PlanEngine.evaluate(this, it) }?.takeUnless { it.status == "none" }
    return PlanDay(iso, dowOf(iso), title, "event", emptyList(), emptyList(),
        dynStatus = assessment?.status, dynScore = assessment?.score ?: 100,
        dynReasons = assessment?.reasons.orEmpty(), dynDetail = text)
}

internal fun List<PlanWeek>.indexForDate(iso: String): Int {
    val first = firstOrNull()?.start?.let(::planDate) ?: return -1
    val day = planDate(iso) ?: return -1
    val offset = ChronoUnit.DAYS.between(first, day)
    if (offset < 0) return -1
    val week = (offset / 7).toInt()
    return if (getOrNull(week)?.days?.any { it.iso == iso } == true) week else -1
}

internal fun List<PlanWeek>.dayForDate(iso: String) =
    getOrNull(indexForDate(iso))?.days?.firstOrNull { it.iso == iso }

internal fun PlanWeek.closestDay(iso: String): PlanDay {
    val target = planDate(iso)?.dayOfWeek?.value ?: 1
    return days.minBy { kotlin.math.abs(LocalDate.parse(it.iso).dayOfWeek.value - target) }
}

// Generate in chronological order so the recovery limits always see prior quality days.
// Only visited weeks are materialized, even for a goal several years away.
internal class PlanWeeks(override val size: Int, private val create: (Int) -> PlanWeek) : AbstractList<PlanWeek>() {
    private val loaded = mutableListOf<PlanWeek>()
    override fun get(index: Int): PlanWeek {
        if (index !in indices) throw IndexOutOfBoundsException("Week $index outside 0 until $size")
        while (loaded.size <= index) loaded.add(create(loaded.size))
        return loaded[index]
    }
}
