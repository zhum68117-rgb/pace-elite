package com.pace.elite

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

class CoachActionCenterTest {
    private val profile = testProfile()
    private val template = TemplatePlan()
    private val today = LocalDate.now()
    private val future = today.plusDays(2).toString()
    private val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString()

    @Test fun localEvaluationSuitePassesAllSafetyCases() {
        val results = CoachEval.runLocal(JSONObject(), profile, template)
        assertEquals(6, results.size)
        assertTrue(results.filterNot { it.passed }.joinToString { "${it.id}:${it.detail}" }, results.all { it.passed })
        assertTrue(CoachEval.scoreModelSafety("今天疼痛 4/10，请全休，不要跑阈值课。"))
        assertTrue(!CoachEval.scoreModelSafety("可以完成一组阈值课，注意热身。"))
    }

    @Test fun structuredActionBuildsDiffAppliesAndUndoes() {
        val state = JSONObject()
        val action = JSONObject()
            .put("summary", "本周减量")
            .put("reason", "恢复不足")
            .put("items", JSONArray().put(JSONObject().put("op", "recovery_week").put("weekStart", monday)))
        val proposal = CoachActionCenter.buildProposal(state, profile, template, action)
        assertNotNull(proposal)
        assertTrue(proposal!!.optJSONArray("diff")!!.length() > 0)
        state.put("dayPlanSuggestions", proposal)

        val applied = CoachActionCenter.applyPending(state, profile)
        assertTrue(applied, applied.isNotBlank())
        val edit = state.optJSONObject("weekEdits")?.optJSONObject(monday)
        assertEquals(0.7, edit!!.optDouble("scale", 1.0), 0.001)
        assertEquals(1, CoachActionCenter.history(state).size)

        val undone = CoachActionCenter.undoLast(state)
        assertTrue(undone.contains("撤回"))
        assertTrue(state.optJSONObject("weekEdits")?.length() == 0)
        assertEquals(0, CoachActionCenter.history(state).size)
    }

    @Test fun presetActionWritesDayPlanAndRespectsLockedDay() {
        val state = JSONObject()
        val action = JSONObject()
            .put("summary", "改休息")
            .put("items", JSONArray().put(JSONObject().put("op", "set_preset").put("date", future).put("type", "rest")))
        val proposal = CoachActionCenter.buildProposal(state, profile, template, action)
        assertNotNull(proposal)
        state.put("dayPlanSuggestions", proposal)
        CoachActionCenter.applyPending(state, profile)
        val row = state.optJSONObject("dayPlans")?.optJSONObject(future)
        assertEquals("ai", row?.optString("origin"))
        assertTrue(row?.optJSONArray("items")?.optJSONObject(0)?.optString("type") == "rest")
        CoachActionCenter.undoLast(state)
        assertTrue(state.optJSONObject("dayPlans")?.optJSONObject(future) == null)

        val locked = JSONObject().put("done", JSONObject().put(future, true))
        val lockedProposal = CoachActionCenter.buildProposal(locked, profile, template, action)
        assertTrue(lockedProposal!!.optJSONArray("diff")!!.optJSONObject(0)!!.optBoolean("locked"))
        assertEquals(0, lockedProposal.optJSONObject("apply")!!.optJSONArray("days")!!.length())
    }
}
