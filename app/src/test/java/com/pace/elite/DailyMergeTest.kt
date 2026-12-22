package com.pace.elite

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class DailyMergeTest {
    private val watch = JSONObject("""{"hrv":73.65,"rhr":49,"sleepH":7.84,"sleepScore":81,"stress":21,"hrvLow":60,"hrvStatus":"BALANCED","vo2":55}""")

    @Test fun roundedFormDoesNotLockReadingsOrLosePrecision() {
        val original = mergeWatchDaily(null, watch)
        val form = JSONObject("""{"hrv":74,"rhr":49,"sleepH":7.8,"sleepScore":81,"pain":0}""")
        val saved = mergeManualDaily(original, form, watch)
        assertFalse(saved.has("_manual"))
        assertEquals(73.65, saved.getDouble("hrv"), 0.0)
        assertEquals(7.84, saved.getDouble("sleepH"), 0.0)
        val refreshed = mergeWatchDaily(saved, JSONObject("""{"hrv":75,"rhr":51,"sleepH":8,"sleepScore":90}"""))
        assertEquals(75, refreshed.getInt("hrv"))
        assertEquals(51, refreshed.getInt("rhr"))
        assertEquals(8, refreshed.getInt("sleepH"))
        assertEquals(90, refreshed.getInt("sleepScore"))
        assertEquals(0, refreshed.getInt("pain"))
    }

    @Test fun onlyChangedFieldsSurviveLaterSyncAndInputsAreNotModified() {
        val original = mergeWatchDaily(null, watch)
        // 3.9.0 起睡眠读数不在日常表单里，表单只带 hrv / rhr / 主观项。
        val form = JSONObject("""{"hrv":61,"rhr":49,"fatigue":4,"pain":3,"note":"复查"}""")
        val before = listOf(original, form, watch).map { it.toString() }
        val saved = mergeManualDaily(original, form, watch)
        assertEquals(before, listOf(original, form, watch).map { it.toString() })
        val flags = saved.getJSONObject("_manual")
        assertEquals(1, flags.length())
        assertTrue(flags.getBoolean("hrv"))
        assertFalse(flags.has("sleepH"))
        val fresh = JSONObject("""{"hrv":72,"rhr":47,"sleepH":7.4,"sleepScore":76,"stress":32,"pain":0,"note":"ignore","hrvStatus":"LOW"}""")
        val refreshed = mergeWatchDaily(saved, fresh)
        assertEquals(61, refreshed.getInt("hrv"))
        assertEquals(47, refreshed.getInt("rhr"))
        assertEquals(7.4, refreshed.getDouble("sleepH"), 0.0)
        assertEquals(76, refreshed.getInt("sleepScore"))
        assertEquals(32, refreshed.getInt("stress"))
        assertEquals(60, refreshed.getInt("hrvLow"))
        assertEquals("LOW", refreshed.getString("hrvStatus"))
        assertEquals(55, refreshed.getInt("vo2"))
        assertEquals(4, refreshed.getInt("fatigue"))
        assertEquals(3, refreshed.getInt("pain"))
        assertEquals("复查", refreshed.getString("note"))
        assertEquals(49, saved.getInt("rhr"))
        refreshed.getJSONObject("_manual").remove("hrv")
        assertTrue(flags.has("hrv"))
    }

    @Test fun clearingCorrectionsRestoresAvailableWatchDataAndReleasesOverrides() {
        val saved = mergeManualDaily(null, JSONObject("""{"hrv":66,"rhr":58,"sleepH":8,"sleepScore":96,"pain":2}"""), null)
        val restored = mergeManualDaily(saved, JSONObject(), watch)
        assertFalse(restored.has("_manual"))
        assertFalse(restored.has("pain"))
        assertEquals(73.65, restored.getDouble("hrv"), 0.0)
        assertEquals(49, restored.getInt("rhr"))
        // 3.9.0 起表单不再编辑睡眠：睡眠读数归佳明所有，历史「手动」标记不再阻止同步。
        assertEquals(7.84, restored.getDouble("sleepH"), 0.0)
        assertEquals(81, restored.getInt("sleepScore"))
        assertEquals(82, mergeWatchDaily(restored, JSONObject().put("hrv",82)).getInt("hrv"))
        val empty = mergeManualDaily(saved, JSONObject(), JSONObject("""{"hrv":0,"rhr":-1,"sleepScore":101,"sleepH":25}"""))
        assertFalse(empty.has("hrv"))
        assertFalse(empty.has("rhr"))
        // 无效的佳明读数不会覆盖已有睡眠读数。
        assertEquals(8, empty.getInt("sleepH"))
        assertEquals(96, empty.getInt("sleepScore"))
    }

    @Test fun legacyLocalValuesAreProtectedEvenWhenFirstSyncOnlyAddsStress() {
        val local = JSONObject("""{"hrv":66,"rhr":50,"pain":0}""")
        val first = mergeWatchDaily(local, JSONObject().put("stress", 25))
        val second = mergeWatchDaily(first, watch)
        assertEquals(66, second.getInt("hrv"))
        assertEquals(50, second.getInt("rhr"))
        assertEquals(81, second.getInt("sleepScore"))
        assertTrue(second.getBoolean("garminSynced"))
        val legacySynced = JSONObject(local.toString()).put("garminSynced", true)
        assertEquals(49, mergeWatchDaily(legacySynced,watch).getInt("rhr"))
    }

    @Test fun missingAndInvalidSamplesNeverOverwriteGoodReadings() {
        val original = mergeWatchDaily(null, watch)
        val invalid = JSONObject("""{"rhr":999,"hrv":null,"sleepH":0,"sleepScore":-1,"stress":-2,"hrvStatus":"","vo2":0}""")
        assertEquals(original.toString(), mergeWatchDaily(original, invalid).toString())
    }
}
