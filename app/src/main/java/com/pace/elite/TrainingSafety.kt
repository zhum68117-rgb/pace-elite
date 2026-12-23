package com.pace.elite

import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Thresholds below are conservative scheduling choices, not clinical cutoffs or injury probabilities. */
internal object TrainingSafety {
    private val urgent = Regex("胸痛|胸口痛|晕厥|昏厥|呼吸困难|喘不过气")
    private val joint = Regex("明显肿胀|严重肿胀|无法负重|不能负重|膝盖?锁住|交锁|明显跛行|夜间痛加重|疼痛急剧加重")
    private val negated = Regex("(无|没有|未出现|否认|不再有|未见)(明显的?)?$")
    private fun mentions(text: String, pattern: Regex) = pattern.findAll(text).any {
        !negated.containsMatchIn(text.substring(0, it.range.first).trimEnd())
    }

    fun stopAdvice(record: JSONObject?): String? {
        val note = record?.optString("note", "").orEmpty()
        return when {
            mentions(note, urgent) -> "停止训练。若胸痛、晕厥或呼吸困难正在发生，请立即联系当地急救。"
            mentions(note, joint) -> "停止训练，尽快就医评估。未明确安全前不要进行跑跳或负重测试。"
            else -> null
        }
    }

    fun inRehab(p: Profile): Boolean {
        val injury = p.injury.trim().replace(Regex("无伤病|无伤|无疼痛|无痛|不疼|不痛|没有伤病|没有疼痛|没有不适|已康复|已痊愈"), "")
        return p.goal.contains("康复") ||
            Regex("康复|伤|疼|痛|术后|肌腱炎|肿胀").containsMatchIn(injury)
    }

    fun metric(r: JSONObject?, key: String): Double? = CoachKnowledge.num(r, key)?.takeIf {
        when (key) {
            "pain" -> it in 0.0..10.0
            "fatigue" -> it in 1.0..5.0
            "sleepH" -> it > 0 && it <= 24
            "sleepScore", "stress" -> it in 0.0..100.0
            "rhr", "hrv" -> it > 0
            else -> false
        }
    }

    fun isQuality(day: PlanDay) = day.tone in setOf("hard", "test") || day.items.any { item ->
        item.type == "test" || item.segs.any { it.zone in setOf("z3", "z4", "z5") }
    }

    fun gate(state: JSONObject, iso: String): TrainingGate {
        val today = LocalDate.now()
        if (iso != today.toString()) return TrainingGate()
        val g = state.optJSONObject("garmin")
        fun fresh(key: String): Any? {
            val date = g?.optString(key + "Date", "").orEmpty().ifBlank { g?.optString("lastSync", "").orEmpty() }
            if (date.isNotBlank()) {
                val sampled = runCatching { LocalDate.parse(date.take(10)) }.getOrNull() ?: return null
                if (ChronoUnit.DAYS.between(sampled, today) !in 0..2) return null
            }
            return g?.opt(key)
        }
        val ts = fresh("trainingStatus")
        val lb = fresh("loadBalance")
        // 4：佳明没有给 ACWR 时，用本地 EWMA（7 日 / 42 日）从活动负荷自己算。
        val local = PlanAdapt.loadState(state, iso)?.takeIf { it.samples >= 8 }
        val ratio = loadRatio(ts) ?: loadRatio(lb) ?: local?.ratio
        val status = statusLabel(ts)
        val warnings = mutableListOf<String>()
        if (ratio != null && ratio > 1.35) warnings += "佳明负荷比偏高（%.2f），结合恢复情况减量".format(Locale.ROOT, ratio)
        if (listOf("OVERREACH", "OVERLOAD", "OVER_TRAIN", "UNPRODUCTIVE", "RECOVERY", "INJURED", "DETRAIN", "STRAINED").any { status.contains(it) }) {
            warnings += when {
                status.contains("UNPRODUCTIVE") -> "佳明显示低效训练"
                status.contains("RECOVERY") -> "佳明显示恢复期"
                status.contains("DETRAIN") -> "近期训练量下降，避免急于补量"
                else -> "佳明提示训练负担偏重，请核对恢复状态"
            }
        }
        val acts = CoachKnowledge.recentActivities(state, 2)
        val yesterday = today.minusDays(1).toString()
        for (date in listOf(iso, yesterday)) {
            val onDate = acts.filter { it.optString("date", it.optString("start", "")).take(10) == date }
            val load = onDate.sumOf { CoachKnowledge.num(it, "load")?.coerceAtLeast(0.0) ?: 0.0 }
            val secs = onDate.sumOf { CoachKnowledge.num(it, "durationSec")?.coerceAtLeast(0.0) ?: 0.0 }
            if (load >= 120 || secs >= 4500) warnings += if (date == iso) "今日已有高负荷训练" else "昨日负荷较高，保留恢复日"
        }
        val daily = state.optJSONObject("daily")
        val prior = daily?.optJSONObject(yesterday)
        val current = daily?.optJSONObject(iso)
        val priorPain = metric(prior, "pain")
        val pain = metric(current, "pain")
        if ((priorPain ?: 0.0) >= 4 || (priorPain != null && pain != null && pain >= 2 && pain > priorPain)) {
            warnings += "留意过去 24 小时疼痛反应，暂停加量"
        }
        if (stopAdvice(prior) != null && current == null) warnings += "昨日有警示症状，请先确认恢复情况"
        return if (warnings.isEmpty()) TrainingGate(acwr = ratio)
        else TrainingGate("amber", warnings.joinToString("；"), ratio, 0.85)
    }

    fun statusLabel(ts: Any?) = CoachKnowledge.strAny(ts, "trainingStatusLabel", "trainingStatus", "trainingStatusFeedbackPhrase", "feedbackPhrase").orEmpty().uppercase()
    fun loadRatio(root: Any?): Double? {
        fun field(vararg names: String) = CoachKnowledge.numAny(root, *names)?.takeIf { it >= 0 }
        field("acuteChronicWorkloadRatio", "dailyAcuteChronicWorkloadRatio", "acuteChronicRatio", "acwr", "loadRatio")?.let { return it }
        val acute = field("acuteTrainingLoad", "trainingLoadAcute", "acuteLoad", "acuteLoadValue", "dailyTrainingLoadAcute", "dailyTrainingLoadAcuteValue", "acuteTrainingLoadValue", "acute") ?: return null
        val chronic = field("chronicTrainingLoad", "trainingLoadChronic", "chronicLoad", "chronicLoadValue", "dailyTrainingLoadChronic", "dailyTrainingLoadChronicValue", "chronicTrainingLoadValue", "chronic") ?: return null
        return (acute / chronic).takeIf { chronic > 0 && it.isFinite() }
    }
}
