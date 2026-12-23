package com.pace.elite

internal data class WeekChoices(val long: Int?, val quality: Int?)

internal fun weekChoices(days: Set<Int>, long: Int, quality: Int): WeekChoices {
    val available = days.filter { it in 0..6 }.sorted()
    val main = long.takeIf { it in available } ?: available.lastOrNull()
    val second = quality.takeIf { it in available && it != main } ?: available.firstOrNull { it != main }
    return WeekChoices(main, second)
}

internal data class ProfileChange(val key: String, val label: String, val current: String, val next: String, val detail: String)

internal fun sumActivityValues(activities: List<org.json.JSONObject>, key: String): Double =
    activities.sumOf { it.optDouble(key, 0.0).takeIf { n -> n.isFinite() && n > 0 } ?: 0.0 }

internal fun totalClock(seconds: Double): String {
    val minutes = seconds.toLong().coerceAtLeast(0) / 60
    return "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}"
}

internal fun garminSyncLabel(stamp: String, today: java.time.LocalDate): String {
    val date = runCatching { java.time.LocalDateTime.parse(stamp.take(16).replace(' ', 'T')) }.getOrNull()
        ?: return "已连接 · 等待首次同步"
    val day = when (date.toLocalDate()) {
        today -> "今天"
        today.minusDays(1) -> "昨天"
        else -> date.toLocalDate().toString()
    }
    return "已连接 · $day ${date.toLocalTime()} 同步"
}
