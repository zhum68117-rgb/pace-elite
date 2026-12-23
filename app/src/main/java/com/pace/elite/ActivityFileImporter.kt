package com.pace.elite

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** One activity decoded from a local FIT / TCX / GPX file: list summary + cached detail. */
internal data class ImportedActivity(val summary: JSONObject, val detail: JSONObject)

internal data class ActivityImportResult(
    val activities: List<ImportedActivity> = emptyList(),
    val skipped: Int = 0,
    val problem: String = ""
)

/**
 * Manual activity import for the sync settings: FIT, TCX and GPX files, optionally zipped.
 * Everything is decoded on-device; no account, network or Garmin session is required.
 * The output uses the same summary / detail shape as a synced activity, so the log, totals,
 * charts, zones, laps and route render without any extra code path.
 */
internal object ActivityFileImporter {
    const val MAX_FILE_BYTES = 64 * 1024 * 1024
    private const val MAX_ENTRIES = 400
    private const val MAX_ACTIVITIES = 300
    private const val MAX_SAMPLES = 1200
    private const val MAX_ROUTE = 1200
    private const val FIT_EPOCH_OFFSET = 631065600L
    private val TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    /* ------------------------------------------------------------ entry points */

    fun importUris(context: Context, uris: List<Uri>): ActivityImportResult {
        val resolver = context.contentResolver
        val items = ArrayList<ImportedActivity>()
        var skipped = 0
        var problem = ""
        for (uri in uris) {
            if (items.size >= MAX_ACTIVITIES) { skipped++; continue }
            val display = displayName(context, uri)
            val bytes = try {
                resolver.openInputStream(uri)?.use { readBounded(it, MAX_FILE_BYTES) }
            } catch (_: Exception) { null }
            if (bytes == null || bytes.isEmpty()) {
                skipped++
                problem = "无法读取文件：$display"
                continue
            }
            val res = importBytes(display, bytes)
            items += res.activities
            skipped += res.skipped
            if (res.problem.isNotBlank()) problem = res.problem
        }
        return ActivityImportResult(items, skipped, if (items.isEmpty()) problem else "")
    }

    fun importBytes(name: String, bytes: ByteArray): ActivityImportResult {
        if (bytes.isEmpty()) return ActivityImportResult(skipped = 1, problem = "文件为空：$name")
        if (isZip(bytes)) return importZip(name, bytes)
        return parseSingle(name, bytes)
    }

    /* --------------------------------------------------------------- file forms */

    private fun isZip(bytes: ByteArray): Boolean =
        bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() &&
            (bytes[2] == 0x03.toByte() || bytes[2] == 0x05.toByte() || bytes[2] == 0x07.toByte())

    private fun isFit(bytes: ByteArray): Boolean =
        bytes.size >= 12 && bytes[8] == '.'.code.toByte() && bytes[9] == 'F'.code.toByte() &&
            bytes[10] == 'I'.code.toByte() && bytes[11] == 'T'.code.toByte()

    private fun isSupportedName(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        return lower.endsWith(".fit") || lower.endsWith(".tcx") || lower.endsWith(".gpx")
    }

    private fun importZip(name: String, bytes: ByteArray): ActivityImportResult {
        val items = ArrayList<ImportedActivity>()
        var skipped = 0
        var problem = ""
        var entries = 0
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zin ->
                while (true) {
                    val entry = zin.nextEntry ?: break
                    if (++entries > MAX_ENTRIES) { problem = "压缩包内文件过多"; break }
                    if (entry.isDirectory) continue
                    val path = entry.name.replace('\\', '/')
                    val base = path.substringAfterLast('/')
                    if (base.isBlank() || base.startsWith(".") || path.contains("__MACOSX/")) continue
                    if (!isSupportedName(base)) continue
                    if (items.size >= MAX_ACTIVITIES) { skipped++; continue }
                    val data = readBounded(zin, MAX_FILE_BYTES)
                    if (data == null || data.isEmpty()) { skipped++; problem = "文件过大或为空：$base"; continue }
                    val res = parseSingle(base, data)
                    items += res.activities
                    skipped += res.skipped
                    if (res.problem.isNotBlank()) problem = res.problem
                }
            }
        } catch (_: Exception) {
            if (items.isEmpty()) return ActivityImportResult(skipped = 1, problem = "压缩包无法读取")
        }
        if (items.isEmpty()) {
            return ActivityImportResult(skipped = skipped, problem = problem.ifBlank { "压缩包内没有 FIT / TCX / GPX 文件" })
        }
        return ActivityImportResult(items, skipped, "")
    }

    /** Decode one already-read file (FIT by magic, TCX / GPX by XML root). */
    internal fun parseSingle(name: String, bytes: ByteArray): ActivityImportResult {
        if (isFit(bytes)) {
            return try {
                val raw = GarminService.readFitRaw(bytes)
                val act = fromFitRaw(raw, name)
                if (act != null) ActivityImportResult(listOf(act)) else ActivityImportResult(skipped = 1, problem = "FIT 文件没有运动记录：$name")
            } catch (_: Exception) {
                ActivityImportResult(skipped = 1, problem = "FIT 文件解析失败：$name")
            }
        }
        val text = decodeText(bytes)
        return when {
            text.contains("TrainingCenterDatabase", ignoreCase = true) -> parseTcx(name, text)
            text.contains("<gpx", ignoreCase = true) -> parseGpx(name, text)
            else -> ActivityImportResult(skipped = 1, problem = "不支持的文件格式：$name")
        }
    }

    private fun decodeText(bytes: ByteArray): String {
        val start = if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) 3 else 0
        return String(bytes, start, bytes.size - start, Charsets.UTF_8)
    }

    /* ---------------------------------------------------------------------- FIT */

    /** Convert GarminService.readFitRaw output (FIT epoch seconds, SI units) into an activity. */
    internal fun fromFitRaw(raw: JSONObject, name: String): ImportedActivity? {
        val recArr = raw.optJSONArray("records") ?: JSONArray()
        val recs = ArrayList<JSONObject>()
        for (i in 0 until recArr.length()) recArr.optJSONObject(i)?.let { recs += it }
        val tsList = recs.mapNotNull { r -> r.opt("ts")?.let { (it as? Number)?.toLong() } }.sorted()
        if (tsList.isEmpty()) return null
        val t0 = tsList.first()
        val startInstant = Instant.ofEpochSecond(t0 + FIT_EPOCH_OFFSET)
        val sport = raw.optInt("sport", -1)
        val subSport = raw.optInt("subSport", -1)
        val typeKey = fitTypeKey(sport, subSport, name)
        val points = recs.mapNotNull { r ->
            val ts = (r.opt("ts") as? Number)?.toLong() ?: return@mapNotNull null
            RawPoint(
                t = (ts - t0).toDouble(),
                hr = r.optDouble("hr", Double.NaN),
                cad = r.optDouble("cad", Double.NaN),
                speed = r.optDouble("speed", Double.NaN),
                dist = r.optDouble("dist", Double.NaN),
                lat = r.optDouble("lat", Double.NaN),
                lon = r.optDouble("lon", Double.NaN),
                alt = r.optDouble("alt", Double.NaN)
            )
        }
        val laps = ArrayList<RawLap>()
        val lapArr = raw.optJSONArray("laps") ?: JSONArray()
        for (i in 0 until lapArr.length()) {
            val l = lapArr.optJSONObject(i) ?: continue
            val timer = l.optDouble("timerSec", Double.NaN)
            val startTs = if (l.has("startTs")) l.optLong("startTs") else -1L
            val endTs = if (l.has("endTs")) l.optLong("endTs") else -1L
            val dur = when {
                timer.isFinite() && timer > 0 -> timer
                startTs >= 0 && endTs > startTs -> (endTs - startTs).toDouble()
                else -> 0.0
            }
            laps += RawLap(
                durationSec = dur,
                distanceM = l.optDouble("dist", 0.0).takeIf { it.isFinite() && it > 0 } ?: 0.0,
                avgHR = l.optDouble("avgHr", Double.NaN),
                cadence = l.optDouble("avgCad", Double.NaN)
            )
        }
        val cal = raw.optDouble("calories", 0.0).takeIf { it.isFinite() && it > 0 } ?: 0.0
        val start = startInstant.atZone(ZoneId.systemDefault()).toLocalDateTime()
        return buildImported(defaultName(typeKey), typeKey, start, points, laps, cal)
    }

    private fun fitTypeKey(sport: Int, subSport: Int, fileName: String): String {
        val lower = fileName.lowercase(Locale.ROOT)
        return when (sport) {
            1 -> if (subSport == 1 || lower.contains("treadmill") || lower.contains("跑步机")) "treadmill" else "running"
            2 -> "cycling"
            5 -> "swimming"
            11 -> "walking"
            17 -> "hiking"
            15 -> "rowing"
            10 -> if (lower.contains("strength") || lower.contains("力量")) "strength_training" else "other"
            else -> when {
                lower.contains("yoga") || lower.contains("瑜伽") -> "yoga"
                lower.contains("strength") || lower.contains("力量") -> "strength_training"
                else -> "other"
            }
        }
    }

    /* ---------------------------------------------------------------------- TCX */

    private fun parseTcx(name: String, text: String): ActivityImportResult {
        val root = parseXml(text) ?: return ActivityImportResult(skipped = 1, problem = "TCX 文件解析失败：$name")
        val acts = root.descendantsNamed("Activity")
        if (acts.isEmpty()) return ActivityImportResult(skipped = 1, problem = "TCX 文件里没有活动记录：$name")
        val out = ArrayList<ImportedActivity>()
        var skipped = 0
        for (act in acts) {
            val imported = try { tcxActivity(act) } catch (_: Exception) { null }
            if (imported != null) out += imported else skipped++
        }
        if (out.isEmpty()) return ActivityImportResult(skipped = maxOf(skipped, 1), problem = "TCX 文件里没有可导入的活动：$name")
        return ActivityImportResult(out, skipped)
    }

    private class XmlPoint(
        val instant: Instant?, val hr: Double, val cad: Double, val dist: Double,
        val lat: Double, val lon: Double, val alt: Double
    )

    private fun tcxActivity(act: Element): ImportedActivity? {
        val sport = act.getAttribute("Sport").trim().ifEmpty { act.textOf("Sport") }
        val typeKey = typeFromLabel(sport)
        val idInstant = parseInstant(act.firstChildNamed("Id")?.textContent.orEmpty())
        val notes = act.textOf("Notes").ifBlank { act.textOf("Name") }
        val xmlPoints = ArrayList<XmlPoint>()
        val laps = ArrayList<RawLap>()
        var firstInstant: Instant? = null
        for (lap in act.childrenNamed("Lap")) {
            val lapStart = parseInstant(lap.getAttribute("StartTime"))
            var lapFirst: Instant? = null
            var lapLast: Instant? = null
            val trackpoints = lap.descendantsNamed("Trackpoint")
            for ((idx, tp) in trackpoints.withIndex()) {
                val time = parseInstant(tp.textOf("Time"))
                val inst = time ?: lapStart?.plusSeconds(idx.toLong())
                if (inst != null) {
                    if (lapFirst == null) lapFirst = inst
                    lapLast = inst
                }
                if (inst != null && (firstInstant == null || inst.isBefore(firstInstant))) firstInstant = inst
                val position = tp.firstChildNamed("Position")
                val hr = tp.firstChildNamed("HeartRateBpm")?.textOf("Value")?.toDoubleOrNull() ?: Double.NaN
                xmlPoints += XmlPoint(
                    instant = inst,
                    hr = hr,
                    cad = tp.textOf("Cadence").toDoubleOrNull() ?: Double.NaN,
                    dist = tp.textOf("DistanceMeters").toDoubleOrNull() ?: Double.NaN,
                    lat = position?.textOf("LatitudeDegrees")?.toDoubleOrNull() ?: Double.NaN,
                    lon = position?.textOf("LongitudeDegrees")?.toDoubleOrNull() ?: Double.NaN,
                    alt = tp.textOf("AltitudeMeters").toDoubleOrNull() ?: Double.NaN
                )
            }
            val totalSec = lap.textOf("TotalTimeSeconds").toDoubleOrNull() ?: Double.NaN
            val dur = when {
                totalSec.isFinite() && totalSec > 0 -> totalSec
                lapFirst != null && lapLast != null -> Duration.between(lapFirst, lapLast).toMillis() / 1000.0
                else -> 0.0
            }
            laps += RawLap(
                durationSec = dur,
                distanceM = lap.textOf("DistanceMeters").toDoubleOrNull() ?: 0.0,
                avgHR = lap.firstChildNamed("AverageHeartRateBpm")?.textOf("Value")?.toDoubleOrNull() ?: Double.NaN,
                maxHR = lap.firstChildNamed("MaximumHeartRateBpm")?.textOf("Value")?.toDoubleOrNull() ?: Double.NaN,
                cadence = lap.textOf("Cadence").toDoubleOrNull() ?: Double.NaN,
                calories = lap.textOf("Calories").toDoubleOrNull() ?: Double.NaN,
                intensity = lap.textOf("Intensity")
            )
        }
        val base = idInstant ?: firstInstant ?: return null
        var prevT = 0.0
        val points = ArrayList<RawPoint>()
        for (p in xmlPoints) {
            val t = if (p.instant != null) Duration.between(base, p.instant).toMillis() / 1000.0 else prevT + 1.0
            prevT = t
            points += RawPoint(t = t, hr = p.hr, cad = p.cad, dist = p.dist, lat = p.lat, lon = p.lon, alt = p.alt)
        }
        if (points.isEmpty() && laps.isEmpty()) return null
        val displayName = notes.trim().takeIf { it.isNotEmpty() } ?: defaultName(typeKey)
        return buildImported(displayName, typeKey, base.atZone(ZoneId.systemDefault()).toLocalDateTime(), points, laps, 0.0)
    }

    /* ---------------------------------------------------------------------- GPX */

    private fun parseGpx(name: String, text: String): ActivityImportResult {
        val root = parseXml(text) ?: return ActivityImportResult(skipped = 1, problem = "GPX 文件解析失败：$name")
        val tracks = root.descendantsNamed("trk")
        if (tracks.isEmpty()) return ActivityImportResult(skipped = 1, problem = "GPX 文件里没有轨迹记录：$name")
        val out = ArrayList<ImportedActivity>()
        var skipped = 0
        for (trk in tracks) {
            val imported = try { gpxTrack(trk) } catch (_: Exception) { null }
            if (imported != null) out += imported else skipped++
        }
        if (out.isEmpty()) return ActivityImportResult(skipped = maxOf(skipped, 1), problem = "GPX 文件里没有可导入的轨迹：$name")
        return ActivityImportResult(out, skipped)
    }

    private fun gpxTrack(trk: Element): ImportedActivity? {
        val trkName = trk.textOf("name")
        val typeRaw = trk.textOf("type")
        val typeKey = typeFromLabel(typeRaw.ifBlank { trkName })
        val nodes = trk.descendantsNamed("trkpt")
        if (nodes.size < 2) return null
        val instants = ArrayList<Instant?>()
        val raw = ArrayList<XmlPoint>()
        for (el in nodes) {
            val lat = el.getAttribute("lat").toDoubleOrNull() ?: continue
            val lon = el.getAttribute("lon").toDoubleOrNull() ?: continue
            if (abs(lat) > 90 || abs(lon) > 180) continue
            val time = parseInstant(el.firstChildNamed("time")?.textContent.orEmpty())
            instants += time
            raw += XmlPoint(
                instant = time,
                hr = el.descendantsNamed("hr").firstOrNull()?.textContent?.trim()?.toDoubleOrNull() ?: Double.NaN,
                cad = el.descendantsNamed("cad").firstOrNull()?.textContent?.trim()?.toDoubleOrNull() ?: Double.NaN,
                dist = Double.NaN,
                lat = lat, lon = lon,
                alt = el.firstChildNamed("ele")?.textContent?.trim()?.toDoubleOrNull() ?: Double.NaN
            )
        }
        if (raw.size < 2) return null
        val base = instants.firstOrNull { it != null } ?: return null
        var prevT = 0.0
        val points = ArrayList<RawPoint>()
        for (p in raw) {
            val t = if (p.instant != null) Duration.between(base, p.instant).toMillis() / 1000.0 else prevT + 1.0
            prevT = t
            points += RawPoint(t = t, hr = p.hr, cad = p.cad, lat = p.lat, lon = p.lon, alt = p.alt)
        }
        val displayName = trkName.trim().takeIf { it.isNotEmpty() } ?: defaultName(typeKey)
        return buildImported(displayName, typeKey, base.atZone(ZoneId.systemDefault()).toLocalDateTime(), points, emptyList(), 0.0)
    }

    /* -------------------------------------------------------------- normalisation */

    private data class RawPoint(
        val t: Double,
        val hr: Double = Double.NaN,
        val cad: Double = Double.NaN,
        val speed: Double = Double.NaN,
        val dist: Double = Double.NaN,
        val lat: Double = Double.NaN,
        val lon: Double = Double.NaN,
        val alt: Double = Double.NaN
    )

    private data class RawLap(
        val durationSec: Double = 0.0,
        val distanceM: Double = 0.0,
        val avgHR: Double = Double.NaN,
        val maxHR: Double = Double.NaN,
        val avgSpeed: Double = Double.NaN,
        val cadence: Double = Double.NaN,
        val calories: Double = Double.NaN,
        val intensity: String = ""
    )

    private fun buildImported(
        name: String,
        typeKey: String,
        start: LocalDateTime,
        rawPoints: List<RawPoint>,
        rawLaps: List<RawLap>,
        calories: Double
    ): ImportedActivity? {
        val sorted = rawPoints.filter { it.t.isFinite() && it.t >= 0.0 }.sortedBy { it.t }
        val pts0 = ArrayList<RawPoint>()
        for (p in sorted) if (pts0.isEmpty() || p.t > pts0.last().t) pts0 += p
        if (pts0.isEmpty() && rawLaps.isEmpty()) return null

        val runLike = typeKey == "running" || typeKey == "treadmill"
        // Some exporters write running cadence as cycles/min (~84-90); the app displays steps/min.
        var cadenceScale = 1.0
        if (runLike) {
            val cads = pts0.mapNotNull { p -> p.cad.takeIf { it.isFinite() && it > 0 } }.sorted()
            val median = cads.getOrNull(cads.size / 2) ?: 0.0
            if (median in 40.0..119.0) cadenceScale = 2.0
        }
        val withCad = pts0.map { p ->
            if (cadenceScale != 1.0 && p.cad.isFinite() && p.cad > 0) p.copy(cad = p.cad * cadenceScale) else p
        }
        // Distance: prefer the file's own channel, otherwise accumulate GPS positions.
        var hasDist = withCad.any { it.dist.isFinite() && it.dist > 0 }
        val withDist: List<RawPoint> = if (!hasDist && withCad.count { it.lat.isFinite() && it.lon.isFinite() } >= 2) {
            var acc = 0.0
            var last: RawPoint? = null
            withCad.map { p ->
                if (last != null && p.lat.isFinite() && p.lon.isFinite() && last.lat.isFinite() && last.lon.isFinite()) {
                    acc += haversine(last.lat, last.lon, p.lat, p.lon)
                }
                if (p.lat.isFinite() && p.lon.isFinite()) last = p
                p.copy(dist = acc)
            }.also { hasDist = acc > 0 }
        } else withCad
        // Speed: derive from distance / time where the file has no speed channel.
        val withSpeed = withDist.mapIndexed { i, p ->
            if (p.speed.isFinite() && p.speed >= 0) p else {
                val prev = withDist.getOrNull(i - 1)
                if (prev != null && p.dist.isFinite() && prev.dist.isFinite()) {
                    val dt = p.t - prev.t
                    val dd = p.dist - prev.dist
                    if (dt in 0.05..900.0 && dd >= 0) p.copy(speed = dd / dt) else p
                } else p
            }
        }
        val firstT = withSpeed.firstOrNull()?.t ?: 0.0
        val lastT = withSpeed.lastOrNull()?.t ?: 0.0
        val lapDuration = rawLaps.sumOf { l -> if (l.durationSec.isFinite() && l.durationSec > 0) l.durationSec else 0.0 }
        val lapDist = rawLaps.sumOf { l -> if (l.distanceM.isFinite() && l.distanceM > 0) l.distanceM else 0.0 }
        val duration = when {
            lapDuration > 0 -> lapDuration
            lastT > firstT -> lastT - firstT
            else -> 0.0
        }
        val pointDist = withSpeed.maxOfOrNull { p -> if (p.dist.isFinite() && p.dist >= 0) p.dist else 0.0 } ?: 0.0
        val dist = when {
            pointDist > 0 -> pointDist
            lapDist > 0 -> lapDist
            else -> integrateDistance(withSpeed)
        }
        val hrv = withSpeed.mapNotNull { p -> p.hr.takeIf { it.isFinite() && it > 0 } }
        val avgHr = if (hrv.isEmpty()) Double.NaN else hrv.average()
        val maxHr = hrv.maxOrNull() ?: Double.NaN
        val avgSpeed = when {
            duration > 0 && dist > 0 -> dist / duration
            else -> withSpeed.mapNotNull { p -> p.speed.takeIf { it.isFinite() && it > 0 } }.average().takeIf { it.isFinite() } ?: Double.NaN
        }
        val cadVals = withSpeed.mapNotNull { p -> p.cad.takeIf { it.isFinite() && it > 0 } }
        val cadence = if (cadVals.isNotEmpty()) cadVals.average() else rawLaps.mapNotNull {
            val c = it.cadence
            if (c.isFinite() && c > 0) c * (if (runLike) cadenceScale else 1.0) else null
        }.average().takeIf { it.isFinite() } ?: Double.NaN
        var elevGain = 0.0
        var prevAlt = Double.NaN
        for (p in withSpeed) {
            if (p.alt.isFinite()) {
                if (prevAlt.isFinite() && p.alt > prevAlt) elevGain += p.alt - prevAlt
                prevAlt = p.alt
            }
        }

        val startStr = start.format(TIME_FORMAT)
        val dateStr = start.toLocalDate().toString()
        val summary = JSONObject().apply {
            put("id", importedId(typeKey, start, duration, dist))
            put("name", name)
            put("typeKey", typeKey)
            put("type", typeKey)
            put("start", startStr)
            put("date", dateStr)
            put("durationSec", round2(duration))
            if (dist > 0) put("distanceM", round2(dist))
            if (avgHr.isFinite() && avgHr > 0) put("avgHR", round2(avgHr))
            if (maxHr.isFinite() && maxHr > 0) put("maxHR", round2(maxHr))
            if (avgSpeed.isFinite() && avgSpeed > 0) put("avgSpeed", round4(avgSpeed))
            if (cadence.isFinite() && cadence > 0) {
                put("cadence", round2(cadence))
                if (runLike) put("cadSpm", true)
            }
            if (calories > 0) put("calories", round2(calories))
            if (elevGain > 0) put("elevGain", round2(elevGain))
            put("imported", true)
        }

        val samples = JSONArray()
        val step = maxOf(1, kotlin.math.ceil(withSpeed.size / MAX_SAMPLES.toDouble()).toInt())
        var i = 0
        while (i < withSpeed.size) {
            val p = withSpeed[i]
            val s = JSONObject()
            s.put("t", round2(p.t - firstT))
            if (p.hr.isFinite() && p.hr > 0) s.put("hr", round2(p.hr))
            if (p.cad.isFinite() && p.cad > 0) s.put("cad", round2(p.cad))
            if (p.speed.isFinite() && p.speed >= 0) s.put("speed", round4(p.speed))
            if (p.dist.isFinite() && p.dist >= 0) s.put("dist", round2(p.dist))
            if (p.lat.isFinite() && p.lon.isFinite() && abs(p.lat) <= 90 && abs(p.lon) <= 180) {
                s.put("lat", round6(p.lat)); s.put("lon", round6(p.lon))
            }
            if (p.alt.isFinite()) s.put("alt", round2(p.alt))
            samples.put(s)
            i += step
        }

        val coordinates = withSpeed.filter { it.lat.isFinite() && it.lon.isFinite() }.map { it.lat to it.lon }
        val route = JSONArray()
        if (coordinates.size >= 2) {
            val rstep = maxOf(1, kotlin.math.ceil(coordinates.size / MAX_ROUTE.toDouble()).toInt())
            var j = 0
            while (j < coordinates.size) {
                route.put(JSONArray().put(round6(coordinates[j].first)).put(round6(coordinates[j].second)))
                j += rstep
            }
        }

        val splits = JSONArray()
        var lapIndex = 0
        for (l in rawLaps) {
            val dur = if (l.durationSec.isFinite() && l.durationSec > 0) l.durationSec else 0.0
            val d = if (l.distanceM.isFinite() && l.distanceM > 0) l.distanceM else 0.0
            if (dur <= 0 && d <= 0) continue
            lapIndex++
            val o = JSONObject()
            o.put("index", lapIndex)
            o.put("name", "")
            o.put("durationSec", round2(dur))
            o.put("distanceM", round2(d))
            if (l.avgHR.isFinite() && l.avgHR > 0) o.put("avgHR", round2(l.avgHR))
            if (l.maxHR.isFinite() && l.maxHR > 0) o.put("maxHR", round2(l.maxHR))
            val sp = if (l.avgSpeed.isFinite() && l.avgSpeed > 0) l.avgSpeed else if (dur > 0 && d > 0) d / dur else 0.0
            if (sp > 0) o.put("avgSpeed", round4(sp))
            val c = if (l.cadence.isFinite() && l.cadence > 0) l.cadence * (if (runLike) cadenceScale else 1.0) else 0.0
            if (c > 0) o.put("cadence", round2(c))
            if (l.calories.isFinite() && l.calories > 0) o.put("calories", round2(l.calories))
            if (l.intensity.isNotBlank()) o.put("intensityType", l.intensity.uppercase(Locale.ROOT))
            splits.put(o)
        }

        val detail = JSONObject().apply {
            put("activity", summary)
            put("samples", samples)
            put("route", route)
            put("splits", splits)
            put("hrZones", JSONArray())
            put("_cachedAt", System.currentTimeMillis())
            put("_local", true)
            put("imported", true)
            if (runLike) put("_runSpm", true)
        }
        return ImportedActivity(summary, detail)
    }

    private fun integrateDistance(points: List<RawPoint>): Double {
        var total = 0.0
        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val cur = points[i]
            val dt = cur.t - prev.t
            if (dt <= 0 || dt > 60) continue
            val sp = when {
                cur.speed.isFinite() && cur.speed >= 0 -> cur.speed
                prev.speed.isFinite() && prev.speed >= 0 -> prev.speed
                else -> Double.NaN
            }
            if (sp.isFinite() && sp > 0) total += sp * dt
        }
        return total
    }

    private fun importedId(typeKey: String, start: LocalDateTime, durationSec: Double, distanceM: Double): String {
        val epoch = start.atZone(ZoneId.systemDefault()).toEpochSecond()
        val seed = "$typeKey|$epoch|${durationSec.roundToInt()}|${distanceM.roundToInt()}"
        return "imp-" + epoch + "-" + Integer.toHexString(seed.hashCode())
    }

    private fun defaultName(typeKey: String): String = when (typeKey) {
        "running" -> "跑步"
        "treadmill" -> "跑步机"
        "cycling" -> "骑行"
        "swimming" -> "游泳"
        "walking" -> "步行"
        "hiking" -> "徒步"
        "strength_training" -> "力量训练"
        "yoga" -> "瑜伽"
        "rowing" -> "划船"
        else -> "其他运动"
    }

    private fun typeFromLabel(raw: String): String {
        val t = raw.lowercase(Locale.ROOT)
        return when {
            t.contains("treadmill") || t.contains("室内") -> "treadmill"
            t.contains("run") || t.contains("跑") -> "running"
            t.contains("cycl") || t.contains("bik") || t.contains("骑") -> "cycling"
            t.contains("swim") || t.contains("泳") -> "swimming"
            t.contains("walk") || t.contains("步行") -> "walking"
            t.contains("hike") || t.contains("徒步") -> "hiking"
            t.contains("strength") || t.contains("力量") || t.contains("weight") -> "strength_training"
            t.contains("yoga") || t.contains("瑜伽") -> "yoga"
            t.contains("row") || t.contains("划船") -> "rowing"
            else -> "other"
        }
    }

    /* ------------------------------------------------------------- small helpers */

    private fun parseInstant(raw: String): Instant? {
        val s = raw.trim()
        if (s.isEmpty()) return null
        return try { OffsetDateTime.parse(s).toInstant() } catch (_: DateTimeParseException) {
            try { Instant.parse(s) } catch (_: DateTimeParseException) {
                try { LocalDateTime.parse(s).atZone(ZoneId.systemDefault()).toInstant() } catch (_: DateTimeParseException) { null }
            }
        }
    }

    private fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(min(1.0, sqrt(a)))
    }

    private fun round2(v: Double): Double = Math.round(v * 100.0) / 100.0
    private fun round4(v: Double): Double = Math.round(v * 10000.0) / 10000.0
    private fun round6(v: Double): Double = Math.round(v * 1000000.0) / 1000000.0

    private fun readBounded(input: InputStream, limit: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > limit) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun displayName(context: Context, uri: Uri): String {
        val queried = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        return queried?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "导入文件"
    }

    /* ----------------------------------------------------------------- xml (TCX/GPX) */

    private fun parseXml(text: String): Element? = try {
        val f = DocumentBuilderFactory.newInstance()
        f.isNamespaceAware = true
        runCatching { f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { f.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { f.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        runCatching { f.isExpandEntityReferences = false }
        f.newDocumentBuilder().parse(ByteArrayInputStream(text.toByteArray(Charsets.UTF_8))).documentElement
    } catch (_: Exception) { null }

    private fun Element.local(): String = (localName ?: nodeName ?: "").substringAfter(':')

    private fun Element.children(): List<Element> {
        val out = ArrayList<Element>()
        var n: Node? = firstChild
        while (n != null) {
            if (n is Element) out += n
            n = n.nextSibling
        }
        return out
    }

    private fun Element.childrenNamed(name: String): List<Element> =
        children().filter { it.local().equals(name, ignoreCase = true) }

    private fun Element.firstChildNamed(name: String): Element? =
        children().firstOrNull { it.local().equals(name, ignoreCase = true) }

    private fun Element.descendantsNamed(name: String): List<Element> {
        val out = ArrayList<Element>()
        fun walk(el: Element) {
            for (c in el.children()) {
                if (c.local().equals(name, ignoreCase = true)) out += c
                walk(c)
            }
        }
        walk(this)
        return out
    }

    private fun Element.textOf(name: String): String = firstChildNamed(name)?.textContent?.trim().orEmpty()
}
