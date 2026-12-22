package com.pace.elite

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * 测试专用：给出一份「用户已经填好」的资料。
 * 应用本身不再为 Profile 预置任何默认值（空字符串 / 0 / -1），所以测试要显式提供这些值。
 */
internal fun testProfile(
    name: String = "测试运动员",
    goal: String = "10km",
    goalDate: String = LocalDate.now().plusWeeks(16).toString(),
    mode: String = "running",
    injury: String = "无伤病",
    lthr: Int = 180,
    baseRhr: Int = 48,
    baseHrv: Int = 78,
    baseSleep: Double = 7.5,
    resBase: Int = 1,
    startDate: String = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString(),
    trainDays: List<Int> = (0..6).toList(),
    longDay: Int = 5,
    qualityDay: Int = 2,
    onboarded: Boolean = true
) = Profile(
    onboarded = onboarded, name = name, goal = goal, goalDate = goalDate, mode = mode, injury = injury,
    lthr = lthr, baseRhr = baseRhr, baseHrv = baseHrv, baseSleep = baseSleep, resBase = resBase,
    startDate = startDate, trainDays = trainDays, longDay = longDay, qualityDay = qualityDay
)
