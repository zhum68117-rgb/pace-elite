package com.pace.elite

import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.roundToInt

/** A preview of values available from Garmin. Missing fields leave the edited profile untouched. */
internal data class GarminProfileDraft(
    val name: String?,
    val lthr: Int?,
    val rhr: Int?,
    val hrv: Int?,
    val sleep: Double?,
    val rhrDays: Int,
    val hrvDays: Int,
    val sleepDays: Int
)

private fun Map<String, Double>.baselineMedian(): Double? {
    if (size < 7) return null
    val ordered = values.sorted()
    return (ordered[(size - 1) / 2] + ordered[size / 2]) / 2.0
}

internal fun garminProfileDraft(garmin: JSONObject, today: LocalDate): GarminProfileDraft {
    // Restrict the candidate dates to complete local days, excluding today's recovery reading.
    val dates = (1L..28L).mapTo(hashSetOf()) { today.minusDays(it).toString() }
    val rhr = mutableMapOf<String, Double>()
    val hrv = mutableMapOf<String, Double>()
    val sleep = mutableMapOf<String, Double>()
    val health = garmin.optJSONArray("health")
    if (health != null) {
        for (i in 0 until health.length()) {
            val row = health.optJSONObject(i) ?: continue
            val date = row.opt("date") as? String ?: continue
            if (date !in dates) continue
            // A partial update may supply just one metric. Keep the last valid value per metric/day.
            TrainingSafety.metric(row, "rhr")?.takeIf { it in 20.0..220.0 }?.let { rhr[date] = it }
            TrainingSafety.metric(row, "hrv")?.takeIf { it in 1.0..500.0 }?.let { hrv[date] = it }
            TrainingSafety.metric(row, "sleepH")?.let { sleep[date] = it }
        }
    }
    return GarminProfileDraft(
        name = (garmin.opt("profileName") as? String)?.trim()?.takeIf {
            it.isNotEmpty() && !it.equals("null", ignoreCase = true)
        },
        lthr = garmin.optDouble("runningLthr", Double.NaN).takeIf { it in 80.0..240.0 }?.roundToInt(),
        rhr = rhr.baselineMedian()?.roundToInt(),
        hrv = hrv.baselineMedian()?.roundToInt(),
        sleep = sleep.baselineMedian()?.let { (it * 10).roundToInt() / 10.0 },
        rhrDays = rhr.size,
        hrvDays = hrv.size,
        sleepDays = sleep.size
    )
}
