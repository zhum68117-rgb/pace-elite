package com.pace.elite

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import org.json.JSONObject

private val editableReadings = listOf("rhr", "hrv", "sleepH", "sleepScore")

private fun reading(row: JSONObject?, key: String): Double? =
    TrainingSafety.metric(row, key)?.takeIf {
        when (key) {
            "rhr" -> it in 20.0..220.0
            "hrv" -> it in 1.0..500.0
            else -> true
        }
    }

// v3.8.1 used a single flag for the entire day. Protect local-only days on their first sync.
private fun manualKeys(row: JSONObject?): MutableSet<String> {
    val flags = row?.optJSONObject("_manual")
    return editableReadings.filterTo(mutableSetOf()) { key ->
        reading(row, key) != null &&
            (flags?.optBoolean(key) ?: (row?.optBoolean("garminSynced") != true))
    }
}

private fun JSONObject.withManualKeys(keys: Set<String>): JSONObject = apply {
    if (keys.isEmpty()) remove("_manual")
    else put("_manual", JSONObject().apply { keys.forEach { put(it, true) } })
}

// The compact form rounds to whole numbers or tenths of an hour. Retain the original precision.
private fun matchesForm(key: String, source: Double?, submitted: Double): Boolean {
    source ?: return false
    if (source == submitted) return true
    val shown = if (key != "sleepH" || abs(source - source.roundToInt()) < .05)
        source.roundToInt().toDouble()
    else String.format(Locale.US, "%.1f", source.toFloat()).toDouble()
    return shown == submitted
}

/** The input is the complete form. Omitted fields are cleared. Garmin is the same date's cache row. */
internal fun mergeManualDaily(existing: JSONObject?, input: JSONObject, garmin: JSONObject?): JSONObject {
    val result = existing?.let { JSONObject(it.toString()) } ?: JSONObject()
    val manual = manualKeys(existing)
    for (key in editableReadings) {
        // 3.9 起日常表单不再编辑睡眠时长 / 分数：这些读数归佳明所有，历史的「手动」标记不再锁住同步。
        if (key == "sleepH" || key == "sleepScore") {
            manual.remove(key)
            val watchSleep = reading(garmin, key)
            if (watchSleep != null) {
                result.put(key, garmin!!.get(key))
                result.put("garminSynced", true)
            } else if (input.has(key) && reading(input, key) != null) {
                result.put(key, input.get(key))
            }
            continue
        }
        val old = reading(existing, key)
        val edited = reading(input, key)
        val watch = reading(garmin, key)
        when {
            edited != null && matchesForm(key, old, edited) -> continue
            edited == null || matchesForm(key, watch, edited) -> {
                manual.remove(key)
                if (watch != null) {
                    result.put(key, garmin!!.get(key))
                    result.put("garminSynced", true)
                } else result.remove(key)
            }
            else -> {
                result.put(key, input.get(key))
                manual.add(key)
            }
        }
    }
    for (key in listOf("pain", "fatigue")) {
        if (TrainingSafety.metric(input, key) == null) result.remove(key)
        else result.put(key, input.get(key))
    }
    val requestedQuality = input.optString("sleepQuality", "")
    val savedQuality = when (requestedQuality) {
        "high", "low" -> requestedQuality
        else -> existing?.optString("sleepQuality", "high")?.takeIf { it == "low" } ?: "high"
    }
    result.put("sleepQuality", savedQuality)
    val note = (input.opt("note") as? String)?.trim().orEmpty()
    if (note.isBlank()) result.remove("note") else result.put("note", note)
    return result.withManualKeys(manual)
}

/** A watch sync is a partial patch. Missing or invalid readings must not erase earlier values. */
internal fun mergeWatchDaily(existing: JSONObject?, fresh: JSONObject): JSONObject {
    val result = existing?.let { JSONObject(it.toString()) } ?: JSONObject()
    val manual = manualKeys(existing)
    for (key in editableReadings) {
        if (key !in manual && reading(fresh, key) != null) result.put(key, fresh.get(key))
    }
    if (TrainingSafety.metric(fresh, "stress") != null) result.put("stress", fresh.get("stress"))
    for (key in listOf("vo2", "rhrLow", "rhrHigh", "hrvLow", "hrvHigh")) {
        if ((CoachKnowledge.num(fresh, key) ?: 0.0) > 0) result.put(key, fresh.get(key))
    }
    (fresh.opt("hrvStatus") as? String)?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
        ?.let { result.put("hrvStatus", it) }
    return result.put("garminSynced", true).withManualKeys(manual)
}
