package com.pace.elite

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** Unified day overlays, week edits, AI suggestion confirmation and completion review. */
class PlanLinkageTest {
    private val date = LocalDate.now()
    private val iso = date.toString()
    private val p = testProfile(goalDate = date.plusWeeks(18).toString(), mode = "running", injury = "无伤病", trainDays = (0..6).toList())
    private val template = TemplatePlan()

    private fun state(): JSONObject = JSONObject()
        .put("daily", JSONObject().put(iso, JSONObject().put("hrv", 80).put("pain", 0).put("fatigue", 1)))
        .put("coach", JSONObject().put("model", "daniels"))
        .put("garmin", JSONObject())

    private fun userDay(): PlanDay {
        val item = PlanItem("running", "阈值 4×5", "阈值 4×5", segs = listOf(
            Seg("热身", 10, "–", "–", "–", "warm"),
            Seg("主段", 20, "–", "–", "–", "z4"),
            Seg("冷身", 5, "–", "–", "–", "warm")
        ))
        val items = listOf(item)
        return PlanDay(iso, dowOf(iso), "自定义阈值", "hard", items, items, origin = "user")
    }

    private fun workout(zone: String = "z4", minutes: Int = 20) = JSONObject().put("type", "running")
        .put("title", "跑步").put("short", "跑步").put("note", "保持可控")
        .put("segs", JSONArray().put(JSONObject().put("zone", zone).put("min", minutes).put("label", "主段")))
    private fun day(offset: Int = 0, item: JSONObject = workout()) = JSONObject()
        .put("date", date.plusDays(offset.toLong()).toString()).put("tone", "low").put("role", "训练")
        .put("items", JSONArray().put(item))
    private fun response() = JSONObject().put("summary", "建议按计划执行").put("reason", "数据充足").put("day", day())

    @Test fun userEditedDayIsUsedVerbatimAsUserOrigin() {
        val st = state()
        val day = userDay()
        st.put("dayPlans", JSONObject().put(iso, CoachPlanCodec.encodeDay(day).put("origin", "user")))
        // 把质量日/长课日挪到与今天不相邻的位置，避免“质量课之间需保留恢复日”的日期相关触发。
        val dow = date.dayOfWeek.value - 1
        val prof = p.copy(qualityDay = (dow + 2) % 7, longDay = (dow + 4) % 7)
        val got = PlanEngine.generateWeeks(prof, template, st).dayForDate(iso)!!
        assertEquals("user", got.origin)
        assertEquals("自定义阈值", got.calendarTitle)
        val segs = got.items.single().segs
        assertEquals(3, segs.size)
        assertEquals(20, segs[1].min)
        assertEquals("z4", segs[1].zone)
    }

    @Test fun userEditedDayCanAddASessionOnARestWeekday() {
        val onlyMon = p.copy(trainDays = listOf(0), longDay = 0, qualityDay = -1)
        val weeks = PlanEngine.generateWeeks(onlyMon, template, state())
        val week = weeks[weeks.indexForDate(iso)]
        val thursday = LocalDate.parse(week.start).plusDays(3).toString()
        assertTrue("rest day baseline", weeks.dayForDate(thursday)!!.isRestDay)
        val extra = listOf(PlanItem("running", "E1", "E1 30min",
            segs = listOf(Seg("主段", 30, "–", "–", "–", "e1"))))
        val st = state().put("dayPlans", JSONObject().put(thursday, CoachPlanCodec.encodeDay(
            PlanDay(thursday, dowOf(thursday), "加练", "low", extra, extra, origin = "user")
        ).put("origin", "user")))
        val got = PlanEngine.generateWeeks(onlyMon, template, st).dayForDate(thursday)!!
        assertEquals("user", got.origin)
        assertEquals("加练", got.calendarTitle)
        assertFalse(got.isRestDay)
    }

    @Test fun weekEditMovesLongDayAndScalesVolume() {
        val st = state()
        val weeks = PlanEngine.generateWeeks(p, template, st)
        val idx = (0 until weeks.size).firstOrNull { i ->
            val w = weeks[i]
            val thu = LocalDate.parse(w.start).plusDays(3).toString()
            val sat = LocalDate.parse(w.start).plusDays(5).toString()
            w.days.any { it.iso == thu } && w.days.any { it.iso == sat } &&
                LocalDate.parse(thu) < LocalDate.parse(p.goalDate) && LocalDate.parse(sat) < LocalDate.parse(p.goalDate)
        } ?: error("no suitable week")
        val wk = weeks[idx]
        val thu = LocalDate.parse(wk.start).plusDays(3).toString()
        val sat = LocalDate.parse(wk.start).plusDays(5).toString()
        val full = JSONObject(st.toString()).put("weekEdits", JSONObject().put(wk.start, JSONObject().put("longDay", 3).put("qualityDay", 2).put("scale", 1.0)))
        val scaled = JSONObject(st.toString()).put("weekEdits", JSONObject().put(wk.start, JSONObject().put("longDay", 3).put("qualityDay", 2).put("scale", 0.7)))
        val wFull = PlanEngine.generateWeeks(p, template, full)
        val wScaled = PlanEngine.generateWeeks(p, template, scaled)
        assertTrue("moved long session on Thursday", wFull.dayForDate(thu)!!.calendarTitle.contains("长"))
        val thuFull = wFull.dayForDate(thu)!!.items.sumOf { it.segs.sumOf { s -> s.min } }
        val thuScaled = wScaled.dayForDate(thu)!!.items.sumOf { it.segs.sumOf { s -> s.min } }
        assertTrue("scaled week is shorter ($thuScaled < $thuFull)", thuScaled < thuFull)
        // Saturday is no longer the long day.
        assertFalse(wFull.dayForDate(sat)!!.calendarTitle.contains("长"))
    }

    @Test fun weekEditMovesQualityDayWithinTheWeek() {
        val st = state()
        val weeks = PlanEngine.generateWeeks(p, template, st)
        val idx = (0 until weeks.size).firstOrNull { i ->
            val w = weeks[i]
            val wed = LocalDate.parse(w.start).plusDays(2).toString()
            val d = w.days.firstOrNull { it.iso == wed }
            d != null && LocalDate.parse(wed) < LocalDate.parse(p.goalDate) && TrainingSafety.isQuality(d)
        } ?: error("no non-deload week")
        val wk = weeks[idx]
        val wed = LocalDate.parse(wk.start).plusDays(2).toString()
        val fri = LocalDate.parse(wk.start).plusDays(4).toString()
        val edited = JSONObject(st.toString()).put("weekEdits", JSONObject().put(wk.start, JSONObject().put("longDay", 5).put("qualityDay", 4).put("scale", 1.0)))
        val w2 = PlanEngine.generateWeeks(p, template, edited)
        assertTrue(TrainingSafety.isQuality(w2.dayForDate(fri)!!))
        assertFalse(TrainingSafety.isQuality(w2.dayForDate(wed)!!))
    }

    @Test fun aiSuggestionStaysPendingUntilApplied() {
        val st = state()
        val resp = requireNotNull(CoachPlanCodec.decode(response().toString(), iso, false))
        val suggestion = CoachPlanCodec.buildSuggestion(st, p, template, resp)
        assertNotNull(suggestion)
        assertFalse("building a suggestion must not write dayPlans", st.has("dayPlans"))
        assertTrue(st.getJSONObject("coach").optString("lastAdjustAt", "").isEmpty())
        st.put("dayPlanSuggestions", suggestion)
        val msg = CoachPlanCodec.applySuggestion(st, p)
        assertTrue(msg.contains("已应用") || msg.contains("课表已更新"))
        val stored = st.getJSONObject("dayPlans").getJSONObject(iso)
        assertEquals("ai", stored.getString("origin"))
        assertFalse(st.has("dayPlanSuggestions"))
        assertTrue(st.getJSONObject("coach").optString("lastAdjustAt", "").isNotEmpty())
    }

    @Test fun appliedAiSuggestionNeverOverwritesAUserDay() {
        val st = state().put("dayPlans", JSONObject().put(iso, CoachPlanCodec.encodeDay(userDay()).put("origin", "user")))
        val resp = requireNotNull(CoachPlanCodec.decode(response().toString(), iso, false))
        val suggestion = CoachPlanCodec.buildSuggestion(st, p, template, resp)
        assertNotNull(suggestion)
        assertEquals(0, suggestion!!.getJSONArray("days").length())
        st.put("dayPlanSuggestions", suggestion)
        CoachPlanCodec.applySuggestion(st, p)
        val stored = st.getJSONObject("dayPlans").getJSONObject(iso)
        assertEquals("user", stored.getString("origin"))
        assertEquals("自定义阈值", stored.getString("role"))
    }

    @Test fun storedOverlayParserKeepsUserDosesButRejectsBrokenItems() {
        val loose = JSONObject()
            .put("role", "大课")
            .put("tone", "hard")
            .put("items", JSONArray().put(JSONObject()
                .put("type", "running").put("title", "阈值 6×8").put("short", "阈值")
                .put("segs", JSONArray().put(JSONObject().put("label", "主段").put("min", 60).put("zone", "z4")))))
        val parsed = parseDayPlanStored(iso, loose)
        assertNotNull(parsed)
        assertEquals(60, parsed!!.items.single().segs.single().min)
        assertNull(parseDayPlanStored(iso, JSONObject().put("items", JSONArray())))
        assertNull(parseDayPlanStored(iso, JSONObject().put("items", JSONArray().put(JSONObject().put("title", "缺类型")))))
    }

    @Test fun templatePulsesFollowTheTemplate() {
        val t = TemplatePlan(pulsesReps = 10, pulsesWorkMin = 2, pulsesRestMin = 1)
        val day = PlanEngine.presetDay(p, t, "pulses", iso)!!
        val segs = day.items.first().segs
        assertEquals(1 + 10 * 2 + 1, segs.size)
        assertTrue(day.items.first().title.contains("10×2/1"))
        assertEquals(2, segs[1].min)
        assertEquals(1, segs[2].min)
    }

    @Test fun completionReviewParsesOnlyValidVerdictsAndRetriesOnce() {
        val ok = CoachKnowledge.parseCompletion("""{"verdict":"完成","score":88,"comment":"按计划完成"}""")
        assertEquals("完成", ok!!.getString("verdict"))
        assertEquals(88, ok.getInt("score"))
        assertNull(CoachKnowledge.parseCompletion("""{"verdict":"优秀"}"""))
        assertNull(CoachKnowledge.parseCompletion("not json"))
        var calls = 0
        val retried = CoachKnowledge.requestCompletion("p") { text ->
            calls++
            if (calls == 1) "not json" else """{"verdict":"部分完成","score":60,"comment":"时长不足"}"""
        }
        assertEquals("部分完成", retried!!.getString("verdict"))
        assertEquals(2, calls)
    }

    @Test fun completionPromptCarriesPlanAndLinkedActivityOnly() {
        val st = state()
        st.put("garmin", JSONObject().put("activities", JSONArray().put(JSONObject()
            .put("id", "a1").put("date", iso).put("typeKey", "running").put("name", "晨跑")
            .put("durationSec", 1500).put("distanceM", 5000).put("avgHR", 151))))
        st.put("activityLinks", JSONObject().put(iso, "a1"))
        val prompt = CoachKnowledge.completionPrompt(st, p, template, iso, "a1")
        assertTrue(prompt.contains("用户手动关联的实际活动"))
        assertTrue(prompt.contains("晨跑"))
        assertTrue(prompt.contains("完成|部分完成|未完成|超量"))
    }

    @Test fun buildContextListsPlanVersusActualAndUserLockedDays() {
        val st = state()
        st.put("garmin", JSONObject().put("activities", JSONArray().put(JSONObject()
            .put("id", "a1").put("date", iso).put("typeKey", "running").put("name", "晨跑")
            .put("durationSec", 1500).put("distanceM", 5000).put("avgHR", 151))))
        st.put("activityLinks", JSONObject().put(iso, "a1"))
        st.put("dayPlans", JSONObject().put(iso, CoachPlanCodec.encodeDay(userDay()).put("origin", "user")))
        val ctx = CoachKnowledge.buildContext(st, p, template, iso)
        assertTrue(ctx.contains("计划 vs 实际"))
        assertTrue(ctx.contains("[已关联] 晨跑"))
        assertTrue(ctx.contains("用户手动编辑的日期"))
    }
}
