package com.pace.elite

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class CoachPlanTest {
    private val date = LocalDate.now()
    private val iso = date.toString()
    private val p = testProfile(goalDate = date.plusWeeks(18).toString(), mode = "running", injury = "无伤病", trainDays = (0..6).toList())
    private val template = TemplatePlan()
    private fun record(pain: Int = 0) = JSONObject().put("pain", pain).put("fatigue", 1).put("hrv", 80)
    private fun state(pain: Int = 0) = JSONObject().put("daily", JSONObject().put(iso, record(pain)))
        .put("coach", JSONObject().put("model", "daniels")).put("garmin", JSONObject())
    private fun workout(zone: String = "z4", minutes: Int = 20) = JSONObject().put("type", "running")
        .put("title", "跑步").put("short", "跑步").put("note", "保持可控")
        .put("segs", JSONArray().put(JSONObject().put("zone", zone).put("min", minutes).put("label", "主段")))
    private fun day(offset: Int = 0, item: JSONObject = workout()) = JSONObject()
        .put("date", date.plusDays(offset.toLong()).toString()).put("tone", "low").put("role", "训练")
        .put("items", JSONArray().put(item))
    private fun response(d: JSONObject = day()) = JSONObject().put("summary", "建议按计划执行").put("reason", "数据充足").put("day", d)
    private fun week() = response().apply {
        remove("day")
        put("modelCode", "polarized")
        put("modelName", "伪造名称")
        put("days", JSONArray().also { arr -> repeat(7) { arr.put(day(it)) } })
    }
    private fun install(st: JSONObject, json: JSONObject = response(), profile: Profile = p) =
        CoachPlanCodec.install(st, profile, template, requireNotNull(CoachPlanCodec.decode(json.toString(), iso, json.has("days"))))
    private fun today(st: JSONObject, profile: Profile = p) =
        PlanEngine.generateWeeks(profile, template, st).flatMap { it.days }.first { it.iso == iso }
    private fun saved(st: JSONObject) = st.getJSONObject("coach").getJSONObject("dayPlans").getJSONObject(iso)

    @Test fun unrelatedNumbersAndStringsNeverBecomeGarminMetrics() {
        val ts = JSONObject("""{"deviceId":98765,"notes":"OVERREACHING","nested":{"calendarDate":"2026-01-01","load":22}}""")
        assertNull(TrainingSafety.loadRatio(ts))
        assertEquals("", TrainingSafety.statusLabel(ts))
        assertEquals(1.5, TrainingSafety.loadRatio(ts.put("metrics", JSONObject("""{"dailyTrainingLoadAcute":150,"dailyTrainingLoadChronic":100}""")))!!, 0.001)
        assertNull(TrainingSafety.loadRatio(JSONObject("""{"acute":150,"chronic":0}""")))
    }
    @Test fun highAcwrIsNotAutomaticRedAndNeverProjectsOntoOtherDays() {
        val st = state()
        st.getJSONObject("garmin").put("trainingStatus", JSONObject().put("acwr", 1.7))
        // 3.9.0 起 HRV/静息心率正常就保持绿灯；高负荷比只作为提示并把当天改成恢复跑。
        val day = today(st)
        assertEquals("green", day.dynStatus)
        assertTrue(day.dynReasons.any { it.contains("负荷比") })
        assertTrue(day.items.single().title.startsWith("恢复跑 E1"))
        assertNull(CoachKnowledge.trainingGate(st, date.plusDays(1).toString()).status)
        st.getJSONObject("garmin").put("trainingStatusDate", date.minusDays(5).toString())
        assertNull(CoachKnowledge.trainingGate(st, iso).acwr)
    }
    @Test fun recentLoadAndPainWorseningReduceIntensity() {
        val st = state(2)
        st.getJSONObject("daily").put(date.minusDays(1).toString(), record(1))
        st.getJSONObject("garmin").put("activities", JSONArray().put(JSONObject().put("date", iso).put("load", 123)))
        val gate = CoachKnowledge.trainingGate(st, iso)
        assertTrue(gate.reason.contains("高负荷"))
        assertTrue(gate.reason.contains("24 小时"))
        install(st)
        assertFalse(TrainingSafety.isQuality(today(st)))
    }
    @Test fun dailyRecordsAreNotReusedAndMissingValuesAreNotGreen() {
        val st = state()
        st.getJSONObject("daily").remove(iso)
        st.getJSONObject("daily").put(date.minusDays(1).toString(), record())
        assertNull(PlanEngine.recordForDate(st, iso))
        assertEquals("none", PlanEngine.evaluate(p, JSONObject("""{"rhr":0,"hrv":0,"sleepH":-1}""")).status)
        assertTrue(CoachKnowledge.recentDaily(st, 3).single().has("date"))
    }
    @Test fun singleLowHrvDoesNotDoubleCountItsGarminStatus() {
        val ev = PlanEngine.evaluate(p, JSONObject("""{"hrv":52,"hrvStatus":"LOW"}"""))
        assertEquals("amber", ev.status)
        assertEquals(1, ev.warn)
        assertEquals(0, ev.bad)
    }
    @Test fun warningSymptomsOverrideEvenManualIntervalsAndNoGarminPush() {
        val st = state().put("overrides", JSONObject().put(iso, "threshold"))
        st.getJSONObject("daily").put(iso, JSONObject().put("note", "今天膝盖交锁，无法负重"))
        val d = today(st)
        assertEquals("red", d.dynStatus)
        assertEquals("rest", d.items.single().type)
        assertEquals(0, GarminWorkouts.buildPayloads(d, p).length())
        assertTrue(d.dynDetail.contains("就医"))
        assertNull(TrainingSafety.stopAdvice(JSONObject().put("note", "没有胸痛，无明显肿胀")))
        assertTrue(TrainingSafety.stopAdvice(JSONObject().put("note", "胸痛伴呼吸困难"))!!.contains("急救"))
    }
    @Test fun parserRejectsInvalidExercisesIntervalsAndWrongDates() {
        val bad = listOf(day(1), day(-1), day().put("date", "2027-02-30"), day().put("items", JSONArray()),
            day(item = workout("z9")), day(item = workout(minutes = 0)), day(item = workout("e1", 121)),
            day(item = workout("z5", 11)), day(item = workout().put("type", "bad")),
            day(item = workout().put("type", "strength")), day(item = workout().put("type", "rest")),
            day(item = workout().put("title", "a".repeat(300))), day().put("tone", "intense"))
        for (d in bad) assertNull(d.toString(), CoachPlanCodec.decode(response(d).toString(), iso, false))
    }
    @Test fun fullWeekMustBeContiguousWithKnownModel() {
        assertNull(CoachPlanCodec.decode(week().put("modelCode", "unknown").toString(), iso, true))
        assertNull(CoachPlanCodec.decode(week().apply { getJSONArray("days").remove(6) }.toString(), iso, true))
        assertNull(CoachPlanCodec.decode(week().apply { getJSONArray("days").put(5, day(4)) }.toString(), iso, true))
        assertNull(CoachPlanCodec.decode("bad json", iso, true))
        assertNull(CoachPlanCodec.decode("{}{}", iso, false))
    }
    @Test fun badJsonIsRetriedOnceAndNoNetworkErrorRetry() {
        var calls = 0
        val plan = CoachKnowledge.requestPlan(iso, false, "prompt") { if (++calls == 1) "{}" else "```json\n" + response() + "\n```" }
        assertNotNull(plan)
        assertEquals(2, calls)
        calls = 0
        assertNull(CoachKnowledge.requestPlan(iso, true, "prompt") { calls++; "bad" })
        assertEquals(2, calls)
        calls = 0
        assertTrue(runCatching { CoachKnowledge.requestPlan(iso, true, "prompt") { calls++; error("HTTP 429") } }.isFailure)
        assertEquals(1, calls)
    }
    @Test fun severePainIsBlockedBeforePersistenceAndUnsafeSummaryIsDiscarded() {
        val st = state(4)
        install(st)
        assertEquals("rest", saved(st).getJSONArray("items").getJSONObject(0).getString("type"))
        assertFalse(st.getString("aiSummary").contains("按计划执行"))
        assertEquals("rest", today(st).items.single().type)
    }
    @Test fun redAndAmberNeverLeaveZ5OrIncreaseDuration() {
        for (pain in listOf(2, 4)) {
            val st = state(pain)
            install(st, response(day(item = workout("z5", 8))))
            val d = today(st)
            assertFalse(TrainingSafety.isQuality(d))
            assertTrue(d.items.flatMap { it.segs }.sumOf { it.min } <= 8)
        }
    }
    @Test fun nonTrainingAndCompletedDaysRemainProtected() {
        val st = state().put("done", JSONObject().put(iso, true))
        val prior = day(item = workout("e1"))
        st.getJSONObject("coach").put("dayPlans", JSONObject().put(iso, prior))
        install(st, week())
        assertSame(prior, saved(st))
        val manual = state().put("overrides", JSONObject().put(iso, "rest"))
        install(manual, week())
        assertFalse(manual.getJSONObject("coach").getJSONObject("dayPlans").has(iso))
        assertEquals("rest", today(manual).items.single().type)
        val off = state()
        install(off, response(), p.copy(trainDays = emptyList()))
        assertEquals("rest", saved(off).getString("tone"))
    }
    @Test fun rehabStopsRunningEvenOnGreenAndOverridesModelName() {
        val st = state()
        val injured = p.copy(injury = "膝外侧肌腱康复期")
        install(st, week(), injured)
        assertEquals("rehab_return", st.getJSONObject("coach").getString("model"))
        assertEquals(CoachKnowledge.modelName("rehab_return"), st.getJSONObject("coach").getString("modelName"))
        assertFalse(today(st, injured).items.any { it.type == "running" })
    }
    @Test fun fiveModelsAndThreeReadinessLevelsProduceExecutablePlans() {
        for (model in CoachKnowledge.presets) for ((pain, light) in listOf(0 to "green", 2 to "green", 5 to "red")) {
            val st = state(pain)
            st.getJSONObject("coach").put("model", model.code)
            val plan = PlanEngine.generateWeeks(p, template, st)
            val days = plan.flatMap { it.days }
            assertEquals(p.startDate, days.first().iso)
            assertEquals(p.goalDate, days.last().iso)
            assertTrue(days.last().isNotice)
            assertEquals(days.size, days.map { it.iso }.distinct().size)
            assertTrue(days.dropLast(1).all { it.items.isNotEmpty() && it.items.all { item -> item.segs.all { it.min > 0 } } })
            assertEquals(light, days.first { it.iso == iso }.dynStatus)
            assertFalse(days.zipWithNext().any { TrainingSafety.isQuality(it.first) && TrainingSafety.isQuality(it.second) })
        }
    }
    @Test fun modelAssessmentExpiresAfterFourWeeksAndLocalInferenceIsNotAiAssessment() {
        val coach = JSONObject().put("model", "daniels")
        assertTrue(CoachKnowledge.needsAssessment(coach, iso))
        assertFalse(CoachKnowledge.needsAssessment(coach.put("modelUpdatedAt", date.minusDays(27).toString()), iso))
        assertTrue(CoachKnowledge.needsAssessment(coach.put("modelUpdatedAt", date.minusDays(28).toString()), iso))
    }
    @Test fun contextIncludesEvidenceButExcludesApiKeyAndAccount() {
        val st = state().put("ai", JSONObject().put("apiKey", "secret-key")).put("checks", JSONObject().put(iso, "done-check"))
        st.getJSONObject("garmin").put("account", "secret-account")
        val context = CoachKnowledge.buildContext(st, p, template, iso)
        assertFalse(context.contains("secret-"))
        assertTrue(context.contains("done-check"))
        assertTrue(context.contains(PlanEngine.hrText(p, "z4")))
        assertTrue(context.contains(date.plusDays(6).toString()))
    }
    @Test fun rehabRejectsDisguisedRunningAndJumpExercises() {
        for (item in listOf(workout("e1"), JSONObject("""{"type":"rehab","title":"康复","list":[{"name":"跳箱","detail":"3×10 次"}]}"""))) {
            val st = state()
            install(st, response(day(item = item)), testProfile(goalDate = date.plusWeeks(16).toString(), injury = "膝外侧肌腱康复期", trainDays = (0..6).toList()))
            assertTrue(saved(st).getJSONArray("items").getJSONObject(0).getString("type") in setOf("elliptical", "rest"))
        }
    }

    @Test fun unboundedStrengthDoseAndMalformedChatAreRejected() {
        val strength = JSONObject("""{"type":"strength","title":"下肢","list":[{"name":"提踵","detail":"3×10 次"}]}""")
        assertNotNull(CoachPlanCodec.item(strength))
        for (dose in listOf("9×10", "103×10", "3×1000", "3×90 次", "随便练")) {
            strength.getJSONArray("list").getJSONObject(0).put("detail", dose)
            assertNull(CoachPlanCodec.item(strength))
        }
        assertTrue(runCatching { GarminService.parseChatResponse("""{"choices":[{"message":{"content":null}}]}""") }.isFailure)
        assertTrue(runCatching { GarminService.parseChatResponse("""{"choices":[{"finish_reason":"length","message":{"content":"truncated"}}]}""") }.isFailure)
        assertEquals("可用", GarminService.parseChatResponse("""{"choices":[{"message":{"content":" 可用 "}}]}"""))
    }

    @Test fun sportAndDoseReachWatchPayload() {
        val st = state()
        install(st, response(day(item = workout("e1"))))
        val payload = GarminWorkouts.buildPayloads(today(st), p).getJSONObject(0)
        assertEquals("running", payload.getJSONObject("sportType").getString("sportTypeKey"))
        val step = payload.getJSONArray("workoutSegments").getJSONObject(0).getJSONArray("workoutSteps").getJSONObject(0)
        assertEquals(1200, step.getInt("endConditionValue"))
        assertTrue(step.getInt("targetValueOne") < step.getInt("targetValueTwo"))
    }

    @Test fun incompleteWeekNearCycleBoundaryStillIncludesNextSevenDays() {
        for (weeksAgo in listOf(11L, 12L, 23L, 29L)) {
            val profile = p.copy(startDate = date.minusWeeks(weeksAgo).toString())
            val days = PlanEngine.generateWeeks(profile, template, state()).flatMap { it.days }.map { it.iso }
            assertEquals(profile.goalDate, days.last())
            assertTrue(days.zipWithNext().all { (a, b) -> LocalDate.parse(a).plusDays(1).toString() == b })
            repeat(7) { assertTrue(date.plusDays(it.toLong()).toString() in days) }
        }
    }

    @Test fun retiredOverrideNeverLocksTheCoachOrLeaksToItsContext() {
        val st = state().put("overrides", JSONObject().put(iso,"interval").put(date.plusDays(1).toString(),"e1"))
        val context = CoachKnowledge.buildContext(st, p, template, iso)
        assertFalse(context.contains("interval"))
        assertTrue(context.contains("e1"))
        install(st, response(day(item = workout("e2"))))
        assertEquals("e2", today(st).items.single().mainStep()?.zone)
        assertTrue(st.manualOverride(iso).isEmpty())
        assertTrue(CoachKnowledge.systemPrompt().contains("佳明成绩预测"))
    }

    @Test fun shorterRaceWeekReplyMustMatchRemainingDays() {
        for (left in 1..7) {
            val profile = p.copy(goalDate = date.plusDays(left.toLong()).toString())
            val st = state()
            val prompt = CoachKnowledge.modelInitPrompt(st, profile, template, iso)
            assertTrue(prompt.contains("到 ${date.plusDays(left - 1L)} 的连续 $left 天"))
            val reply = week().apply {
                val days = getJSONArray("days")
                while (days.length() > left) days.remove(days.length() - 1)
            }
            var calls = 0
            val result = CoachKnowledge.requestPlan(iso,true,prompt,left) {
                if (++calls == 1) week().toString() else reply.toString()
            }!!
            assertEquals(if (left == 7) 1 else 2, calls)
            assertEquals(left, result.days.size)
            CoachPlanCodec.install(st,profile,template,result)
            val written = st.getJSONObject("coach").getJSONObject("dayPlans")
            assertEquals(left,written.length())
            assertFalse(written.has(profile.goalDate))
        }
    }

    @Test fun raceDayAndExpiredPlanDoNotTriggerAiOrModifyData() {
        val reply = CoachPlanCodec.decode(week().toString(),iso,true)!!
        for (offset in listOf(0L, -1L, 2L)) {
            val profile = p.copy(goalDate = date.plusDays(offset).toString())
            val st = state()
            val before = st.toString()
            CoachPlanCodec.install(st, profile, template, reply)
            assertEquals(before,st.toString())
            if (offset <= 0) {
                val count = profile.planDates()?.workoutDaysFrom(iso) ?: 0
                assertNull(CoachKnowledge.requestPlan(iso,true,"",count) { error("should not send") })
                assertFalse(CoachKnowledge.modelInitPrompt(st, profile, template, iso).contains("days"))
            }
        }
    }
}
