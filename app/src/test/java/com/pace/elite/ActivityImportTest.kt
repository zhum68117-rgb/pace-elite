package com.pace.elite

import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt

/** FIT / TCX / GPX import (also inside ZIP): decoded on-device into the same shape as a synced activity. */
class ActivityImportTest {

    private val tcx = """
        <?xml version="1.0" encoding="UTF-8"?>
        <TrainingCenterDatabase xmlns="http://www.garmin.com/xmlschemas/TrainingCenterDatabase/v2">
          <Activities>
            <Activity Sport="Running">
              <Id>2026-12-20T07:00:00Z</Id>
              <Lap StartTime="2026-12-20T07:00:00Z">
                <TotalTimeSeconds>600</TotalTimeSeconds>
                <DistanceMeters>2000</DistanceMeters>
                <Calories>150</Calories>
                <AverageHeartRateBpm><Value>150</Value></AverageHeartRateBpm>
                <MaximumHeartRateBpm><Value>170</Value></MaximumHeartRateBpm>
                <Intensity>Active</Intensity>
                <Cadence>86</Cadence>
                <Track>
                  <Trackpoint>
                    <Time>2026-12-20T07:00:00Z</Time>
                    <Position><LatitudeDegrees>31.20</LatitudeDegrees><LongitudeDegrees>121.40</LongitudeDegrees></Position>
                    <AltitudeMeters>10</AltitudeMeters><DistanceMeters>0</DistanceMeters>
                    <HeartRateBpm><Value>140</Value></HeartRateBpm><Cadence>84</Cadence>
                  </Trackpoint>
                  <Trackpoint>
                    <Time>2026-12-20T07:05:00Z</Time>
                    <Position><LatitudeDegrees>31.21</LatitudeDegrees><LongitudeDegrees>121.40</LongitudeDegrees></Position>
                    <AltitudeMeters>12</AltitudeMeters><DistanceMeters>1000</DistanceMeters>
                    <HeartRateBpm><Value>150</Value></HeartRateBpm><Cadence>86</Cadence>
                  </Trackpoint>
                  <Trackpoint>
                    <Time>2026-12-20T07:10:00Z</Time>
                    <Position><LatitudeDegrees>31.22</LatitudeDegrees><LongitudeDegrees>121.40</LongitudeDegrees></Position>
                    <AltitudeMeters>9</AltitudeMeters><DistanceMeters>2000</DistanceMeters>
                    <HeartRateBpm><Value>160</Value></HeartRateBpm><Cadence>88</Cadence>
                  </Trackpoint>
                </Track>
              </Lap>
            </Activity>
          </Activities>
        </TrainingCenterDatabase>
    """.trimIndent()

    private val gpx = """
        <?xml version="1.0" encoding="UTF-8"?>
        <gpx version="1.1" xmlns="http://www.topografix.com/GPX/1/1"
             xmlns:gpxtpx="http://www.garmin.com/xmlschemas/TrackPointExtension/v1">
          <trk>
            <name>Morning Run</name>
            <type>running</type>
            <trkseg>
              <trkpt lat="31.2000" lon="121.4000"><ele>10</ele><time>2026-12-20T07:00:00Z</time></trkpt>
              <trkpt lat="31.2010" lon="121.4000"><ele>12</ele><time>2026-12-20T07:01:00Z</time>
                <extensions><gpxtpx:TrackPointExtension><gpxtpx:hr>150</gpxtpx:hr><gpxtpx:cad>172</gpxtpx:cad></gpxtpx:TrackPointExtension></extensions>
              </trkpt>
              <trkpt lat="31.2020" lon="121.4000"><ele>11</ele><time>2026-12-20T07:02:00Z</time>
                <extensions><gpxtpx:TrackPointExtension><gpxtpx:hr>160</gpxtpx:hr><gpxtpx:cad>174</gpxtpx:cad></gpxtpx:TrackPointExtension></extensions>
              </trkpt>
            </trkseg>
          </trk>
        </gpx>
    """.trimIndent()

    @Test fun tcxImportBuildsSummarySamplesAndLaps() {
        val result = ActivityFileImporter.importBytes("run.tcx", tcx.toByteArray())
        assert(result.problem.isEmpty()) { result.problem }
        val item = result.activities.single()
        val a = item.summary
        assert(a.getString("id").matches(Regex("[0-9A-Za-z_-]+")))
        assert(a.getBoolean("imported"))
        assert(a.getString("typeKey") == "running")
        assert(a.getString("name") == "跑步")
        val expectedDate = Instant.parse("2026-12-20T07:00:00Z").atZone(ZoneId.systemDefault()).toLocalDate().toString()
        assert(a.getString("date") == expectedDate)
        assert(abs(a.getDouble("durationSec") - 600.0) < 0.01)
        assert(abs(a.getDouble("distanceM") - 2000.0) < 0.01)
        assert(abs(a.getDouble("avgHR") - 150.0) < 0.01)
        assert(abs(a.getDouble("maxHR") - 160.0) < 0.01)
        assert(a.getBoolean("cadSpm"))
        // 84/86/88 is a half-cadence stream and must be doubled to steps per minute.
        assert(abs(a.getDouble("cadence") - 172.0) < 0.01) { "cadence=${a.opt("cadence")}" }
        assert(abs(a.getDouble("elevGain") - 2.0) < 0.01)

        val detail = item.detail
        assert(detail.getBoolean("_local"))
        val samples = detail.getJSONArray("samples")
        assert(samples.length() == 3)
        assert(abs(samples.getJSONObject(2).getDouble("t") - 600.0) < 0.01)
        assert(abs(samples.getJSONObject(1).getDouble("speed") - 1000.0 / 300.0) < 0.01)
        assert(detail.getJSONArray("route").length() == 3)
        val laps = detail.getJSONArray("splits")
        assert(laps.length() == 1)
        val lap = laps.getJSONObject(0)
        assert(abs(lap.getDouble("durationSec") - 600.0) < 0.01)
        assert(abs(lap.getDouble("distanceM") - 2000.0) < 0.01)
        assert(abs(lap.getDouble("avgHR") - 150.0) < 0.01)
        assert(abs(lap.getDouble("cadence") - 172.0) < 0.01)
        assert(lap.getString("intensityType") == "ACTIVE")
    }

    @Test fun gpxImportComputesDistanceSpeedAndHeartRate() {
        val result = ActivityFileImporter.importBytes("morning.gpx", gpx.toByteArray())
        assert(result.problem.isEmpty()) { result.problem }
        val item = result.activities.single()
        val a = item.summary
        assert(a.getString("name") == "Morning Run")
        assert(a.getString("typeKey") == "running")
        assert(abs(a.getDouble("durationSec") - 120.0) < 0.01)
        assert(a.getDouble("distanceM") in 215.0..230.0) { "distance=${a.opt("distanceM")}" }
        assert(abs(a.getDouble("avgHR") - 155.0) < 0.01)
        assert(abs(a.getDouble("cadence") - 173.0) < 0.01)
        val samples = item.detail.getJSONArray("samples")
        assert(samples.length() == 3)
        assert(samples.getJSONObject(1).getDouble("hr") == 150.0)
        assert(samples.getJSONObject(1).getDouble("speed") > 1.5)
        assert(item.detail.getJSONArray("route").length() == 3)
        assert(item.detail.getJSONArray("splits").length() == 0)
    }

    @Test fun zipImportReadsNestedActivityAndIgnoresOtherEntries() {
        val buffer = ByteArrayOutputStream()
        ZipOutputStream(buffer).use { zip ->
            zip.putNextEntry(ZipEntry("export/activities/run.tcx"))
            zip.write(tcx.toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("export/summary.json"))
            zip.write("{}".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("__MACOSX/export/._run.tcx"))
            zip.write(byteArrayOf(0, 1, 2, 3))
            zip.closeEntry()
        }
        val result = ActivityFileImporter.importBytes("bundle.zip", buffer.toByteArray())
        assert(result.problem.isEmpty()) { result.problem }
        assert(result.activities.size == 1)
        assert(result.activities.single().summary.getString("typeKey") == "running")
    }

    @Test fun unsupportedFileReportsProblemInsteadOfThrowing() {
        val result = ActivityFileImporter.importBytes("notes.txt", "hello".toByteArray())
        assert(result.activities.isEmpty())
        assert(result.skipped == 1)
        assert(result.problem.contains("不支持"))
    }

    @Test fun fitRawRecordsLapsAndPositionBecomeAnActivity() {
        val raw = JSONObject(
            """
            {"sport":1,"subSport":0,"calories":320,
             "records":[
               {"ts":1000,"hr":140,"cad":176,"speed":2.8,"dist":0,"lat":31.2,"lon":121.4,"alt":10},
               {"ts":1060,"hr":150,"cad":178,"speed":3.0,"dist":168,"lat":31.201,"lon":121.4,"alt":12},
               {"ts":1120,"hr":160,"cad":180,"speed":3.0,"dist":348}
             ],
             "laps":[{"startTs":1000,"endTs":1120,"timerSec":120,"dist":348,"avgHr":150,"avgCad":178}]}
            """.trimIndent()
        )
        val item = ActivityFileImporter.fromFitRaw(raw, "morning.fit") ?: error("activity expected")
        val a = item.summary
        assert(a.getString("typeKey") == "running")
        assert(a.getString("name") == "跑步")
        val expectedDate = Instant.ofEpochSecond(1000L + 631065600L).atZone(ZoneId.systemDefault()).toLocalDate().toString()
        assert(a.getString("date") == expectedDate)
        assert(abs(a.getDouble("durationSec") - 120.0) < 0.01)
        assert(abs(a.getDouble("distanceM") - 348.0) < 0.01)
        assert(abs(a.getDouble("avgHR") - 150.0) < 0.01)
        assert(abs(a.getDouble("maxHR") - 160.0) < 0.01)
        assert(abs(a.getDouble("cadence") - 178.0) < 0.01)
        assert(abs(a.getDouble("calories") - 320.0) < 0.01)
        assert(a.getBoolean("cadSpm"))
        val detail = item.detail
        assert(detail.getBoolean("_local"))
        assert(detail.getJSONArray("samples").length() == 3)
        assert(detail.getJSONArray("route").length() == 2)
        val lap = detail.getJSONArray("splits").getJSONObject(0)
        assert(abs(lap.getDouble("durationSec") - 120.0) < 0.01)
        assert(abs(lap.getDouble("distanceM") - 348.0) < 0.01)
        assert(abs(lap.getDouble("avgHR") - 150.0) < 0.01)
    }

    @Test fun fitWithoutRecordsIsRejected() {
        val raw = JSONObject("""{"sport":1,"records":[],"laps":[{"timerSec":60,"dist":200}]}""")
        assert(ActivityFileImporter.fromFitRaw(raw, "empty.fit") == null)
    }

    @Test fun reimportReplacesSameActivityAndNeverDuplicates() {
        val first = ActivityFileImporter.importBytes("run.tcx", tcx.toByteArray()).activities.single()
        val existing = JSONArray()
            .put(JSONObject().put("id", "garmin-1").put("start", "2026-12-01 07:00:00"))
            .put(JSONObject().put("name", "旧记录（没有 id）").put("date", "2026-11-20"))
            .put(first.summary)
        val again = ImportedActivity(JSONObject(first.summary.toString()).put("name", "重命名"), first.detail)
        val merged = mergeImportedActivities(existing, listOf(again))
        assert(merged.length() == 3)
        assert(merged.getJSONObject(0).getString("id") == first.summary.getString("id"))
        assert(merged.getJSONObject(0).getString("name") == "重命名")
        assert(merged.getJSONObject(1).getString("id") == "garmin-1")
        assert(merged.getJSONObject(2).getString("name") == "旧记录（没有 id）")
    }

    @Test fun autoSyncIsIncrementalUnlessHistoryIsIncompleteOrManualFullRequested() {
        assert(!garminNeedsFullHistory(manualFull = false, historyComplete = true, historyVersion = GARMIN_HISTORY_VERSION))
        assert(garminNeedsFullHistory(manualFull = true, historyComplete = true, historyVersion = GARMIN_HISTORY_VERSION))
        assert(garminNeedsFullHistory(manualFull = false, historyComplete = false, historyVersion = GARMIN_HISTORY_VERSION))
        assert(garminNeedsFullHistory(manualFull = false, historyComplete = true, historyVersion = 0))
    }
}
