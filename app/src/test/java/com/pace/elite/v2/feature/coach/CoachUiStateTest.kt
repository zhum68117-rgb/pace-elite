package com.pace.elite.v2.feature.coach

import com.pace.elite.v2.data.CoachChatRuntime
import com.pace.elite.CoachTurn
import com.pace.elite.Profile
import com.pace.elite.ResearchSource
import com.pace.elite.TemplatePlan
import com.pace.elite.ThinkLevel
import com.pace.elite.testProfile
import com.pace.elite.v2.data.CoachStateRepository
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CoachUiStateTest {
    private class FakeCoachRepository(
        private val data: JSONObject,
        private val profile: Profile,
        private val template: TemplatePlan = TemplatePlan(),
        private val chat: CoachChatRuntime = CoachChatRuntime(false, "", null)
    ) : CoachStateRepository {
        override val state: JSONObject get() = data
        override fun profile(): Profile = profile
        override fun template(): TemplatePlan = template
        override fun daily(iso: String): JSONObject? = data.optJSONObject("daily")?.optJSONObject(iso)
        override fun done(iso: String): Boolean = data.optJSONObject("done")?.optBoolean(iso, false) == true
        override fun setDaily(iso: String, record: JSONObject) = Unit
        override fun clearDaily(iso: String) = Unit
        override fun aiKey(): String = "test-key"
        override fun setAiPrefs(thinkLevelKey: String, webSearch: Boolean) = Unit
        override fun chatState(): CoachChatRuntime = chat
        override fun clearChatError() = Unit
        override fun failChat(message: String) = Unit
        override fun appendChat(role: String, text: String, sources: List<ResearchSource>, note: String) = Unit
        override fun sendChat(
            question: String, history: List<CoachTurn>, level: ThinkLevel, webEnabled: Boolean,
            baseUrl: String, model: String, apiKey: String, context: String, systemPrompt: String
        ) = Unit
        override fun cancelChat() = Unit
        override fun clearChatLog() = Unit
        override fun deleteChatAt(index: Int) = Unit
        override fun applyTodaySuggestion(profile: Profile) = Unit
        override fun clearPlanSuggestion() = Unit
    }

    @Test fun mapsBriefingChatMessagesAndRuntimeState() {
        val today = LocalDate.now().toString()
        val source = ResearchSource(
            n = 1, id = "p1", title = "Evidence title", journal = "Journal",
            year = 2025, pmid = "123", doi = "", url = "https://example.org"
        )
        val log = JSONArray()
            .put(JSONObject().put("role", "user").put("text", "今天怎么练"))
            .put(JSONObject().put("role", "coach").put("text", "按恢复情况执行").put("sources", JSONArray().put(source.toJson())))
        val data = JSONObject()
            .put("daily", JSONObject().put(today, JSONObject().put("hrv", 70).put("rhr", 46).put("pain", 0)))
            .put("done", JSONObject().put(today, true))
            .put("aiLog", log)
            .put("dayPlanSuggestions", JSONObject().put("source", "chat").put("summary", "调整"))
        val chat = CoachChatRuntime(sending = true, phase = "正在思考…", error = "网络错误")
        val state = buildCoachUiState(
            FakeCoachRepository(data, testProfile(), chat = chat),
            CoachRuntime(todayIso = today, dark = true),
            chatOpen = true,
            input = "继续问",
            thinkLevel = ThinkLevel.HIGH,
            webSearch = false
        )

        assertTrue(state.dark)
        assertTrue(state.chatOpen)
        assertEquals("继续问", state.input)
        assertTrue(state.sending)
        assertEquals("正在思考…", state.phase)
        assertEquals("网络错误", state.error)
        assertEquals(ThinkLevel.HIGH, state.thinkLevel)
        assertFalse(state.webSearch)
        assertEquals(2, state.messages.size)
        assertEquals("user", state.messages[0].role)
        assertEquals("coach", state.messages[1].role)
        assertEquals("Evidence title", state.messages[1].sources.first().title)
        assertEquals(0, state.messages[0].logIndex)
        assertEquals(1, state.messages[1].logIndex)
        assertEquals("调整", state.chatSuggestion?.optString("summary"))
        assertEquals(today, state.briefing.today.iso)
        assertTrue(state.briefing.todayDone)
        assertTrue(state.briefing.weekDoneDays.contains(today))
        assertEquals("已完成", state.briefing.buttonLabel)
        assertNotNull(state.briefing.training)
    }

    @Test fun skipsBlankLogEntriesButKeepsOriginalLogIndex() {
        val data = JSONObject().put(
            "aiLog", JSONArray()
                .put(JSONObject().put("role", "user").put("text", "   "))
                .put(JSONObject().put("role", "coach").put("text", "回答"))
        )
        val messages = coachMessagesFrom(data)
        assertEquals(1, messages.size)
        assertEquals("回答", messages[0].text)
        assertEquals(1, messages[0].logIndex)
    }
}
