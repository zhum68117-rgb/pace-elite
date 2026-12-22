package com.pace.elite

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale

internal data class FocusBand(val load: Double?, val min: Double? = null, val max: Double? = null)

internal data class GarminFocus(
    val low: FocusBand, val high: FocusBand, val anaerobic: FocusBand,
    val feedback: String?, val date: LocalDate?, val primary: Boolean = false
) {
    val bands get() = listOf(low, high, anaerobic)
    val title get() = when (val key = feedback?.uppercase(Locale.ROOT)?.replace('-', '_')?.replace(' ', '_')) {
        null -> "佳明未提供评价"
        "BALANCED", "BALANCE", "TRAINING_LOAD_BALANCED" -> "训练负荷均衡"
        "NOT_ENOUGH_DATA", "INSUFFICIENT_DATA", "NO_DATA" -> "数据不足"
        "BELOW_TARGET", "BELOW_TARGETS" -> "低于目标"
        "ABOVE_TARGET", "ABOVE_TARGETS" -> "高于目标"
        else -> {
            val band = when {
                key.startsWith("ANAEROBIC_") -> "无氧"
                key.startsWith("AEROBIC_LOW_") || key.startsWith("LOW_AEROBIC_") -> "低强度有氧"
                key.startsWith("AEROBIC_HIGH_") || key.startsWith("HIGH_AEROBIC_") -> "高强度有氧"
                else -> null
            }
            when {
                band == null -> feedback
                key.endsWith("_SHORTAGE") || key.endsWith("_DEFICIT") -> "缺乏$band"
                key.endsWith("_FOCUS") -> "侧重$band"
                key.endsWith("_EXCESS") || key.endsWith("_OVERAGE") -> "${band}过量"
                else -> feedback
            }
        }
    } ?: "佳明未提供评价"

    // Persist a single coherent record. No account identifiers or device IDs in the AI summary.
    fun json() = JSONObject().apply {
        put("calendarDate", date?.toString())
        put("trainingBalanceFeedbackPhrase", feedback)
        put("primaryTrainingDevice", primary)
        listOf("AerobicLow", "AerobicHigh", "Anaerobic").zip(bands).forEach { (name, band) ->
            put("monthlyLoad$name", band.load)
            put("monthlyLoad${name}TargetMin", band.min)
            put("monthlyLoad${name}TargetMax", band.max)
        }
    }
}

internal object GarminFocusSync {
    private const val DEVICES = "metricsTrainingLoadBalanceDTOMap"
    private val chooser = compareBy<GarminFocus> { it.primary }
        .thenBy { it.date }.thenBy { it.bands.count { b -> b.load != null } }
        .thenBy { it.feedback != null }.thenBy { it.bands.count { b -> b.min != null } }

    private fun JSONObject.number(key: String): Double? {
        val value = opt(key)
        return when (value) {
            is Number -> value.toDouble()
            is String -> value.trim().toDoubleOrNull()
            else -> null
        }?.takeIf { it.isFinite() && it >= 0 }
    }

    private fun JSONObject.band(name: String, vararg legacy: String): FocusBand {
        val key = "monthlyLoad$name"
        val load = number(key) ?: legacy.firstNotNullOfOrNull { old ->
            listOf("", "Load", "TrainingLoad", "Value", "TrainingLoadValue").firstNotNullOfOrNull { number(old + it) }
        }
        val min = number(key + "TargetMin")
        val max = number(key + "TargetMax")
        return if (min != null && max != null && min <= max) FocusBand(load, min, max) else FocusBand(load)
    }

    private fun record(row: JSONObject, today: LocalDate): GarminFocus? {
        val rawDate = sequenceOf("calendarDate", "date").mapNotNull { row.opt(it) as? String }
            .firstOrNull { it.isNotBlank() }
        val date = rawDate?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() ?: return null }
        if (date != null && date > today) return null
        val feedback = (row.opt("trainingBalanceFeedbackPhrase") as? String)?.trim()
            ?.takeIf { it.isNotBlank() && !it.equals("null", true) && it.length <= 120 }
        val result = GarminFocus(
            row.band("AerobicLow", "aerobicLow", "lowAerobic", "trainingBalanceAerobicLow"),
            row.band("AerobicHigh", "aerobicHigh", "highAerobic", "trainingBalanceAerobicHigh"),
            row.band("Anaerobic", "anaerobic", "trainingBalanceAnaerobic"),
            feedback, date, row.optBoolean("primaryTrainingDevice") || row.optInt("primaryTrainingDevice") == 1
        )
        return result.takeIf { it.bands.any { b -> b.load != null } || feedback != null }
    }

    // Older responses can be one list of named bands. Never fold device snapshots into that list.
    private fun namedBands(rows: JSONArray, today: LocalDate): GarminFocus? {
        val flat = JSONObject()
        for (i in 0 until rows.length()) {
            val r = rows.optJSONObject(i) ?: continue
            if (r.has("deviceId") || r.has("calendarDate") || r.has("date")) continue
            val label = listOf("loadType", "type", "label", "name", "focus", "category")
                .firstNotNullOfOrNull { r.opt(it) as? String }?.filter { it.isLetter() }?.lowercase()
            val key = when (label) {
                "lowaerobic", "aerobiclow" -> "monthlyLoadAerobicLow"
                "highaerobic", "aerobichigh" -> "monthlyLoadAerobicHigh"
                "anaerobic" -> "monthlyLoadAnaerobic"
                else -> continue
            }
            val value = listOf("value", "load", "trainingLoad", "loadValue", "trainingLoadValue", "amount")
                .firstNotNullOfOrNull { r.number(it) } ?: continue
            flat.put(key, value)
        }
        return record(flat, today)
    }

    private fun read(root: Any?, today: LocalDate, depth: Int = 0): List<GarminFocus> {
        if (depth > 5) return emptyList()
        return when (root) {
            is JSONArray -> (0 until root.length()).flatMap { read(root.opt(it), today, depth + 1) }
                .ifEmpty { listOfNotNull(namedBands(root, today)) }
            is JSONObject -> {
                val map = root.optJSONObject(DEVICES)
                val devices = map?.keys()?.asSequence()?.sorted()?.flatMap {
                    read(map.opt(it), today, depth + 1).asSequence()
                }?.toList().orEmpty()
                if (devices.isNotEmpty()) devices
                else listOf("mostRecentTrainingLoadBalance", "trainingLoadBalance", "loadBalance", "loadFocus", "data")
                    .flatMap { read(root.opt(it), today, depth + 1) }.ifEmpty { listOfNotNull(record(root, today)) }
            }
            else -> emptyList()
        }
    }

    fun select(balance: Any?, status: Any?, today: LocalDate = LocalDate.now()): GarminFocus? {
        val direct = read(balance, today)
        val aggregated = read(status, today)
        return (direct + aggregated).maxWithOrNull(chooser)
    }

    fun current(g: JSONObject?, today: LocalDate = LocalDate.now()): GarminFocus? {
        if (g == null) return null
        return g.optJSONObject("trainingFocus")?.let { record(it, today) }
            ?: select(g.opt("loadBalance"), g.opt("trainingStatus"), today)
    }

    fun mergeMetrics(g: JSONObject, result: JSONObject, today: LocalDate = LocalDate.now()) {
        val prior = current(g, today)
        val balance = result.opt("loadBalance")
        val incoming = select(balance, result.opt("trainingStatus"), today)
        val accept = incoming != null && (prior?.date == null ||
            incoming.date != null && incoming.date >= prior.date)
        val effective = if (accept) incoming else prior
        if (effective != null) g.put("trainingFocus", effective.json())
        g.put("trainingFocusCached", !accept && prior != null)
        if (accept) g.put("trainingFocusSynced", today.toString())
        if (!result.isNull("trainingStatus")) {
            g.put("trainingStatus", result.opt("trainingStatus"))
            g.put("trainingStatusDate", today.toString())
        }
        // A 200 response with a null DTO map is not a fresh balance or a new ACWR sample.
        val direct = select(balance, null, today)
        if (direct != null || TrainingSafety.loadRatio(balance) != null) {
            val sampled = direct?.date ?: today
            val old = runCatching { LocalDate.parse(g.optString("loadBalanceDate")) }.getOrNull()
            if (old == null || sampled >= old) {
                g.put("loadBalance", balance)
                g.put("loadBalanceDate", sampled.toString())
            }
        }
    }
}
