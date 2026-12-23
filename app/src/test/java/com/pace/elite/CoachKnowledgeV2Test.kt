package com.pace.elite

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CoachKnowledgeV2Test {
    private val iso = LocalDate.now().toString()
    private val p = testProfile(goalDate = LocalDate.now().plusWeeks(16).toString(), lthr = 180, baseRhr = 48)
    private val template = TemplatePlan()

    private fun run(daysAgo: Long, km: Double, min: Int) = JSONObject()
        .put("date", LocalDate.now().minusDays(daysAgo).toString())
        .put("typeKey", "running").put("distanceM", km * 1000).put("durationSec", min * 60)

    private fun stateWith(acts: List<JSONObject>) = JSONObject()
        .put("garmin", JSONObject().put("activities", JSONArray().also { a -> acts.forEach(a::put) }))

    @Test fun everyCardIsGradedSourcedAndUnique() {
        assertTrue(CoachKnowledgeV2.cards.size >= 40)
        assertEquals(CoachKnowledgeV2.cards.size, CoachKnowledgeV2.cards.map { it.id }.toSet().size)
        for (c in CoachKnowledgeV2.cards) {
            assertTrue(c.id, c.evidence in setOf("A", "B", "C"))
            assertTrue(c.id, c.source.isNotBlank())
            assertTrue(c.id, c.text.length >= 12)
            assertTrue(c.id, c.keywords.isNotEmpty())
            assertTrue(c.id, c.layer in setOf("原则", "门控", "课型", "评判"))
        }
        val layers = CoachKnowledgeV2.cards.groupBy { it.layer }.mapValues { it.value.size }
        assertTrue(layers.getValue("原则") >= 10)
        assertTrue(layers.getValue("门控") >= 8)
        assertTrue(layers.getValue("课型") >= 8)
        assertTrue(layers.getValue("评判") >= 3)
    }

    @Test fun retrievalFollowsTheQuestion() {
        val double = CoachKnowledgeV2.search("我现在能上双阈值一天两练吗").map { it.id }
        assertTrue(double.toString(), double.any { it in setOf("P07", "G06", "S03") })

        val pain = CoachKnowledgeV2.search("今天膝盖疼还能跑阈值吗").map { it.id }
        assertTrue(pain.toString(), pain.any { it in setOf("G01", "G02", "P11") })

        val carb = CoachKnowledgeV2.search("比赛补给吃多少碳水合适").map { it.id }
        assertTrue(carb.toString(), carb.any { it == "S10" })

        assertTrue(CoachKnowledgeV2.search("   ").isEmpty())
        assertTrue(CoachKnowledgeV2.search("今天天气不错").size <= 5)
    }

    @Test fun lowVolumeNeverUnlocksDoubleThreshold() {
        val c = CoachKnowledgeV2.capacity(stateWith(listOf(run(1, 8.0, 45), run(3, 10.0, 55))), p, iso)
        assertFalse(c.doubleThreshold)
        assertEquals("入门", c.level)
        assertEquals(2, c.sessions)
        assertTrue(c.reasons.any { it.contains("6 次") })
        assertTrue(c.lt1.first > p.baseRhr)
        assertTrue(c.lt1.last < c.lt2.first)
        assertTrue(c.lt2.last <= c.hrMax)
        assertTrue(c.thresholdBudgetMin in 15..90)
    }

    @Test fun highVolumeUnlocksOnlyWithFrequencyAndGreenGate() {
        val six = (1L..6L).map { run(it, 14.0, 70) }
        val ok = CoachKnowledgeV2.capacity(stateWith(six), p, iso)
        assertTrue(ok.doubleThreshold)
        assertEquals("精英量", ok.level)
        assertEquals(6, ok.sessions)
        assertEquals(84.0, ok.weeklyKm, 0.01)
        assertEquals(90, ok.thresholdBudgetMin)

        // 5 次/周 即使 80km 也不解锁
        val five = (1L..5L).map { run(it, 16.0, 70) }
        val no = CoachKnowledgeV2.capacity(stateWith(five), p, iso)
        assertFalse(no.doubleThreshold)
        assertTrue(no.reasons.any { it.contains("6 次") })

        // 康复期直接否决
        val rehab = CoachKnowledgeV2.capacity(stateWith(six), p.copy(injury = "膝外侧肌腱康复期"), iso)
        assertFalse(rehab.doubleThreshold)
        assertTrue(rehab.reasons.any { it.contains("康复") })
    }

    @Test fun capacityIsComputedNotStaged() {
        // 同一份资料，只改近期数据 → 门控实时变化，没有固定“先练 N 周”的状态
        val st = stateWith((1L..6L).map { run(it, 14.0, 70) })
        assertTrue(CoachKnowledgeV2.capacity(st, p, iso).doubleThreshold)
        st.getJSONObject("garmin").put("activities", JSONArray().put(run(1, 6.0, 35)))
        assertFalse(CoachKnowledgeV2.capacity(st, p, iso).doubleThreshold)
    }

    @Test fun contextBlockAnchorsAndNeverLeaksSleepScores() {
        val ctx = CoachKnowledgeV2.contextBlock(stateWith(emptyList()), p, iso)
        assertTrue(ctx.contains("HRR"))
        assertTrue(ctx.contains("LT1"))
        assertTrue(ctx.contains("LT2"))
        assertTrue(ctx.contains("双阈值日=不可"))
        assertFalse(ctx.contains("sleepH"))
        assertFalse(ctx.contains("sleepScore"))
        assertTrue(ctx.contains("依据"))

        val c = CoachKnowledgeV2.capacity(stateWith(emptyList()), p, iso)
        assertEquals(203, c.hrMax)
        assertEquals(155, c.hrr)
        assertEquals(164..175, c.lt1)
        assertEquals(180..186, c.lt2)
        assertNull(c.lt1Pace)
    }

    @Test fun chatContextInjectsRetrievedCardsOnlyWhenQuestionGiven() {
        val st = stateWith(emptyList())
        val plain = CoachKnowledge.buildContext(st, p, template, iso)
        assertFalse(plain.contains("检索到的教练知识卡"))
        val asked = CoachKnowledge.buildContext(st, p, template, iso, "我想加量，能上双阈值吗")
        assertTrue(asked.contains("检索到的教练知识卡"))
        assertTrue(asked.contains("[P0") || asked.contains("[G0") || asked.contains("[S0"))
    }

    @Test fun systemPromptCarriesV2RulesAndOldGuardrails() {
        val sp = CoachKnowledge.systemPrompt()
        assertTrue(sp.contains("证据优先"))
        assertTrue(sp.contains("24 小时疼痛规则"))
        assertTrue(sp.contains("依据"))
        assertTrue(sp.contains("佳明成绩预测"))
        assertTrue(CoachKnowledge.chatSystemPrompt().contains("依据"))
        assertTrue(CoachKnowledge.references.any { it.contains("Oliveira") })
        assertNotNull(CoachKnowledgeV2.card("G01"))
    }
}
