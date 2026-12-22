package com.pace.elite

import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

internal fun raceClock(seconds: Int): String =
    if (seconds >= 3600) String.format(Locale.ROOT, "%d:%02d:%02d", seconds/3600, seconds/60%60, seconds%60)
    else String.format(Locale.ROOT, "%d:%02d", seconds/60, seconds%60)

internal enum class RaceDistance(val label: String, val km: Double, val field: String) {
    FIVE("5 km", 5.0, "time5K"),
    TEN("10 km", 10.0, "time10K"),
    HALF("半马", 21.0975, "timeHalfMarathon"),
    FULL("全马", 42.195, "timeMarathon");

    companion object {
        fun forGoal(goal: String): RaceDistance? {
            val text = goal.lowercase(Locale.ROOT).replace(" ", "")
            return when {
                "半马" in text || "half" in text || text.startsWith("21.") -> HALF
                "全马" in text || "马拉松" in text || "marathon" in text || text.startsWith("42.") -> FULL
                Regex("""^10(k|公里|千米)""").containsMatchIn(text) -> TEN
                Regex("""^5(k|公里|千米)""").containsMatchIn(text) -> FIVE
                else -> null
            }
        }
    }
}

internal data class RaceSpeed(val distance: RaceDistance, val seconds: Int) {
    val pace = seconds / distance.km
    val paceText get() = raceClock(pace.roundToInt())
    val speedText get() = String.format(Locale.ROOT, "%.1f", 3600.0 / pace)
}

internal fun raceSpeeds(garmin: JSONObject): List<RaceSpeed> {
    val snapshot = garmin.optJSONObject("racePredictions") ?: return emptyList()
    return RaceDistance.entries.mapNotNull { distance ->
        val value = snapshot.optDouble(distance.field, Double.NaN)
        if (!value.isFinite() || value < 1 || value >= 86400 || value % 1.0 != 0.0) null
        else RaceSpeed(distance, value.toInt())
    }
}

private fun JSONObject.validDate(field: String): String {
    val raw = optString(field, "").take(10)
    return if (raw.length != 10) "" else runCatching { LocalDate.parse(raw).toString() }.getOrDefault("")
}

internal fun JSONObject.hasCachedPredictions(): Boolean =
    !optBoolean("connected") || optBoolean("racePredictionsCached")

internal fun predictionSource(garmin: JSONObject): String {
    val source = if (garmin.hasCachedPredictions()) "佳明缓存" else "Garmin Connect"
    val snapshot = garmin.optJSONObject("racePredictions") ?: return source
    val date = snapshot.validDate("calendarDate")
    if (date.isNotEmpty()) return "$source · $date"
    val fetched = snapshot.validDate("fetchedAt")
    return if (fetched.isEmpty()) source else "$source · 同步于 $fetched"
}

/** Preserve one Garmin response as a unit. A partial response never borrows other times. */
internal fun mergeRacePredictions(garmin: JSONObject, result: JSONObject) {
    val previous = garmin.optJSONObject("racePredictions")?.takeIf { raceSpeeds(garmin).isNotEmpty() }
    val fresh = result.optJSONObject("racePredictions")
    val speeds = raceSpeeds(result)
    val oldDate = previous?.validDate("calendarDate").orEmpty()
    val date = fresh?.validDate("calendarDate").orEmpty()
    val fetched = fresh?.validDate("fetchedAt").orEmpty()
    // The latest endpoint sometimes returns a sync timestamp without a prediction date.
    val stale = if (date.isNotEmpty()) date < oldDate else
        fetched < maxOf(oldDate, previous?.validDate("fetchedAt").orEmpty())
    if (fresh == null || speeds.isEmpty() || stale) {
        if (previous == null) garmin.remove("racePredictions")
        garmin.put("racePredictionsCached", previous != null)
        return
    }
    val snapshot = JSONObject()
    for (speed in speeds) snapshot.put(speed.distance.field, speed.seconds)
    if (date.isNotBlank()) snapshot.put("calendarDate", date)
    if (fetched.isNotBlank()) snapshot.put("fetchedAt", fresh.getString("fetchedAt"))
    garmin.put("racePredictions", snapshot)
    garmin.put("racePredictionsCached", false)
}

// A stale backup can be opened while another Garmin account is signed in.
// Invalidate just the prediction snapshot before associating new credentials.
internal fun JSONObject.checkPredictionOwner(incoming: JSONObject) {
    if (!has("racePredictions")) return
    val previous = optString("cacheAccount", "").ifBlank { optString("account", "") }
    val current = incoming.optString("cacheAccount", "").ifBlank { incoming.optString("account", "") }
    if (current.isBlank() || current == previous) return
    if (!previous.startsWith("id:") && previous == incoming.optString("account", "")) return
    remove("racePredictions")
    remove("racePredictionsCached")
}

private val raceTerm = Regex("成绩|完赛|比赛|半马|全马|马拉松|(?:5|10|五|十)(?:公里|千米|k)|race|marathon")
private val predictionTerm = Regex("预测|预估|估算|预计|能跑(多[快久少]|进)|跑得进|多久能|要多久|能否破|能破|predict")

internal fun asksForRacePrediction(question: String): Boolean {
    val text = question.lowercase(Locale.ROOT).replace(" ", "")
    return "佳明预测" in text || "garmin预测" in text ||
        (predictionTerm.containsMatchIn(text) && raceTerm.containsMatchIn(text))
}

internal fun garminPredictionReply(garmin: JSONObject?): String {
    val times = garmin?.let(::raceSpeeds).orEmpty()
    if (garmin == null || times.isEmpty()) return "暂无佳明比赛预测。请在「教练 → 佳明成绩预测」连接或刷新佳明。"
    return predictionSource(garmin) + "\n" + times.joinToString("  ·  ") {
        "${it.distance.label} ${raceClock(it.seconds)}"
    } + if (times.size < RaceDistance.entries.size) "。其余距离暂无佳明预测。" else ""
}

internal fun activityPace(act: JSONObject): Double? {
    val speed = act.optDouble("avgSpeed", Double.NaN)
    val duration = act.optDouble("durationSec", Double.NaN)
    val distance = act.optDouble("distanceM", Double.NaN)
    val pace = when {
        speed.isFinite() && speed > .3 -> 1000.0 / speed
        duration.isFinite() && duration > 0 && distance.isFinite() && distance > 50 -> duration * 1000.0 / distance
        else -> return null
    }
    return pace.takeIf { it in 1.0..3600.0 }
}
