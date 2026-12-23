package com.pace.elite

import org.json.JSONObject
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Convert Garmin's existing race times to a common Daniels/Gilbert fitness scale.
 * Only the active running program consumes this estimate. Never create race times
 * or feed recorded laps, predicted paces or previous workouts back into the model.
 */
internal class TrainingPace private constructor(private val ranges: Map<String, String>, val source: String) {
    fun forZone(zone: String): String? = ranges[zone]

    fun apply(day: PlanDay): PlanDay {
        if (day.dynStatus in setOf("red","amber") || day.rawItems != day.items ||
            day.items.none { it.type == "running" }) return day
        val planned = day.items.map { item ->
            if (item.type != "running") return@map item
            val steps = item.segs.map { step ->
                step.copy(suggestedPace = forZone(step.zone))
            }
            if (steps.none { it.suggestedPace != null }) item else item.copy(segs = steps, paceSource = source)
        }
        // Preserve manual override equality. Only a recovery substitution counts as a changed plan.
        return day.copy(items = planned, rawItems = planned)
    }

    companion object {
        fun from(profile: Profile, garmin: JSONObject?): TrainingPace? {
            if (garmin == null || profile.mode != "running" || TrainingSafety.inRehab(profile) ||
                profile.lthr !in 80..240 || profile.baseRhr !in 25..120 ||
                profile.baseRhr >= profile.lthr * .72) return null

            val scores = raceSpeeds(garmin).mapNotNull { prediction ->
                val minutes = prediction.seconds / 60.0
                val v = prediction.distance.km * 1000 / minutes
                val cost = -4.60 + .182258 * v + .000104 * v * v
                val fraction = .8 + .1894393 * exp(-.012778 * minutes) + .2989558 * exp(-.1932605 * minutes)
                (cost / fraction).takeIf { it in 15.0..90.0 }
            }.sorted()
            if (scores.isEmpty()) return null
            val fitness = (scores[(scores.size - 1) / 2] + scores[scores.size / 2]) / 2

            // Product heuristic, not a measured threshold. Interpolate from resting
            // oxygen cost to a threshold anchor and limit each zone to its intended effort.
            fun seconds(hr: Int, band: ClosedFloatingPointRange<Double>): Int {
                // 9：心率带改为 HRR 口径后，这里用（zone 心率 − 静息）/（LTHR − 静息）换算成
                // “相对阈值的努力比例”，所以配速仍然同时受静息心率、阈值心率与成绩预测影响。
                val ratio = (hr - profile.baseRhr).toDouble() / (profile.lthr - profile.baseRhr)
                val demand = 3.5 + ratio * (.88 * fitness - 3.5)
                val cost = fitness * (demand / fitness).coerceIn(band)
                val metresPerMinute = (sqrt(.182258 * .182258 + 4 * .000104 * (cost + 4.6)) - .182258) / .000208
                return (60000.0 / metresPerMinute / 5).roundToInt() * 5
            }
            val bands = mapOf("warm" to 0.50..0.65, "e1" to 0.57..0.70, "e2" to 0.65..0.75,
                "run" to 0.57..0.75, "z3" to 0.74..0.83, "z4" to 0.82..0.88, "z5" to 0.88..0.96)
            val ranges = buildMap {
                for ((zone, band) in bands) {
                    val (low, high) = PlanEngine.hrRange(profile, zone) ?: continue
                    val fast = seconds(high, band)
                    val slow = seconds(low, band)
                    if (fast < 120 || slow > 900 || slow < fast) continue
                    put(zone, if (fast == slow) raceClock(fast) else "${raceClock(fast)}–${raceClock(slow)}")
                }
                // Heart rate can stay high after a work rep. Never ask a runner to chase it during recovery.
                get("warm")?.let { put("rec", it) }
            }
            return TrainingPace(ranges, predictionSource(garmin))
        }
    }
}

internal fun PlanItem.mainStep(): Seg? = segs.filter { it.zone !in setOf("warm", "rec", "walk") }
    .maxByOrNull { it.seconds }

internal fun Seg.trainingTarget(profile: Profile): String? {
    val range = PlanEngine.hrText(profile, zone)
    if (range == "—") return null
    return suggestedPace?.let { "主段建议 $it/km · $range bpm" } ?: "主段心率 $range bpm"
}

internal fun dayTrainingTarget(day: PlanDay, profile: Profile): String? {
    val main = day.items.mapNotNull { it.mainStep() }.maxByOrNull { it.seconds } ?: return null
    if (main.zone == "run" && day.items.any { it.type == "test" }) return null
    return main.trainingTarget(profile)
}
