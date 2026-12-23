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

class CoachResearchTest {
    private val epmcJson = """
    {"resultList":{"result":[
      {"source":"MED","id":"11111111","pmid":"11111111","doi":"10.1000/abc",
       "title":"Progressive tendon loading in runners","journalTitle":"Sports Medicine",
       "pubYear":"2023","abstractText":"<h4>Background</h4> Progressive loading is effective for tendinopathy.",
       "pubTypeList":{"pubType":["Review","Journal Article"]},"citedByCount":120},
      {"source":"MED","id":"33333333","pmid":"33333333","doi":"10.1000/def",
       "title":"Running volume and injury risk","journalJournal":"",
       "journalTitle":"BJSM","pubYear":"2008","abstractText":"Old study.",
       "pubTypeList":{"pubType":["Journal Article"]},"citedByCount":5}
    ]}}
    """.trimIndent()

    private val openAlexJson = """
    {"results":[
      {"display_name":"Running injury prevention trial","publication_year":2022,
       "doi":"https://doi.org/10.2000/xyz","ids":{"pmid":"https://pubmed.ncbi.nlm.nih.gov/22222222/"},
       "primary_location":{"source":{"display_name":"BJSM"}},"type":"article","cited_by_count":15,
       "abstract_inverted_index":{"Progressive":[0],"loading":[1],"helps":[2],"runners":[3]}},
      {"display_name":"A preprint about running","publication_year":2025,
       "doi":"https://doi.org/10.2000/pp","primary_location":{"source":{"display_name":"medRxiv"}},
       "type":"preprint","cited_by_count":0}
    ]}
    """.trimIndent()

    // ───────── 查询白名单 ─────────

    @Test fun queryWhitelistAcceptsFieldSyntaxAndRejectsInjection() {
        assertTrue(WebLit.validQuery("TITLE_ABS:\"tendon loading\" AND TITLE_ABS:\"running\""))
        assertTrue(WebLit.validQuery("(TITLE_ABS:\"marathon\" OR TITLE_ABS:\"trail\") NOT TITLE_ABS:\"mice\""))
        assertTrue(WebLit.validQuery("TITLE_ABS:\"heart rate variability\""))
        assertFalse(WebLit.validQuery(""))
        assertFalse(WebLit.validQuery("TITLE_ABS:\"x\" AND"))
        assertTrue(WebLit.validQuery("TITLE_ABS:\"x\""))
        assertFalse(WebLit.validQuery("BODY:\"x\""))             // 非白名单字段（字段名合法但不在集合）
        assertFalse(WebLit.validQuery("TITLE_ABS:x"))            // 字段后必须带引号
        assertFalse(WebLit.validQuery("TITLE_ABS:\"x\"; DROP TABLE"))
        assertFalse(WebLit.validQuery("TITLE_ABS:\"unbalanced"))
        assertFalse(WebLit.validQuery("TITLE_ABS:\"a\\\" OR 1=1\"") )
        // 撇号 / 下标 / 希腊字母等合法科学词应被接受
        assertTrue(WebLit.validQuery("TITLE_ABS:\"women's running\""))
        assertTrue(WebLit.validQuery("TITLE_ABS:\"VO₂max\" AND TITLE_ABS:\"β-alanine\""))
        assertFalse(WebLit.validQuery("(TITLE_ABS:\"a\" AND TITLE_ABS:\"b\""))
        assertFalse(WebLit.validQuery("TITLE_ABS:\"a\" AND AND TITLE_ABS:\"b\""))
    }

    @Test fun plainQueryStripsFieldPrefixesForOpenAlex() {
        assertEquals("tendon loading running", WebLit.plainQuery("TITLE_ABS:\"tendon loading\" AND TITLE_ABS:\"running\""))
    }

    // ───────── 解析 ─────────

    @Test fun europePmcParsesMetaAndReviewType() {
        val list = WebLit.parseEuropePmc(epmcJson)
        assertEquals(2, list.size)
        val r = list[0]
        assertEquals("11111111", r.pmid)
        assertEquals("10.1000/abc", r.doi)
        assertEquals("Sports Medicine", r.journal)
        assertEquals(2023, r.year)
        assertTrue(r.isReview)
        assertTrue(r.abstract.startsWith("Background"))
        assertTrue(r.abstract.contains("Progressive loading"))
        assertFalse(r.isPreprint)
        assertEquals("https://pubmed.ncbi.nlm.nih.gov/11111111/", r.url)
        assertFalse(list[1].isReview)
    }

    @Test fun openAlexParsesInvertedAbstractAndPreprintFlag() {
        val list = WebLit.parseOpenAlex(openAlexJson)
        assertEquals(2, list.size)
        val r = list[0]
        assertEquals("22222222", r.pmid)
        assertEquals("10.2000/xyz", r.doi)
        assertEquals("BJSM", r.journal)
        assertEquals(2022, r.year)
        assertEquals("Progressive loading helps runners", r.abstract)
        assertFalse(r.isPreprint)
        assertTrue(list[1].isPreprint)
    }

    @Test fun pubmedSummaryAndCrossrefVerificationParseRealResponses() {
        val summary = WebLit.parsePubmedSummary("""{"result":{"uids":["12345678"],"12345678":{"title":"A real paper"}}}""")
        assertEquals("A real paper", summary["12345678"])
        val transport: (String) -> String = { url ->
            when {
                url.contains("eutils") -> """{"result":{"uids":["12345678"],"12345678":{"title":"A real paper"}}}"""
                url.contains("crossref") -> """{"message":{"title":["Crossref title"]}}"""
                else -> "{}"
            }
        }
        assertEquals(setOf("12345678"), WebLit.verifyPmids(listOf("12345678", "bad-id"), transport).keys)
        assertEquals("Crossref title", WebLit.verifyDoiTitle("10.1000/abc", transport))
        assertNull(WebLit.verifyDoiTitle("not-a-doi", transport))
    }

    @Test fun dedupeAndRankPreferReviewsAndRecentEvidence() {
        val a = LitRecord("Tendon loading review", "Sports Med", 2023, "11111111", "10.1000/a", "x".repeat(300), listOf("Review"), false, 500, "europepmc")
        val b = a.copy(pmid = "99999999")                         // 同 DOI / 同标题 → 去重
        val c = LitRecord("Old case report", "Case J", 1998, "22222222", "", "short", listOf("Case Reports"), false, 0, "europepmc")
        val d = LitRecord("Preprint on tendon", "medRxiv", 2025, "", "10.2000/pp", "x".repeat(300), listOf("preprint"), true, 0, "openalex")
        val merged = CoachResearch.dedupe(listOf(c, d, a, b))
        assertEquals(3, merged.size)
        val ranked = CoachResearch.rank(merged)
        assertEquals("11111111", ranked.first().pmid)
        assertTrue(CoachResearch.score(a) > CoachResearch.score(c))
        assertTrue(CoachResearch.score(a) > CoachResearch.score(d))
    }

    // ───────── 三档预算 ─────────

    @Test fun thinkLevelBudgetsMatchSpec() {
        val low = CoachResearch.budget(ThinkLevel.LOW)
        assertEquals(1, low.maxQueries); assertEquals(3, low.topK); assertEquals(500, low.abstractChars)
        assertEquals(1, low.maxRounds); assertFalse(low.devilAdvocate); assertFalse(low.contradictionSeek)

        val mid = CoachResearch.budget(ThinkLevel.MID)
        assertEquals(3, mid.maxQueries); assertEquals(5, mid.topK); assertEquals(900, mid.abstractChars)
        assertEquals(1, mid.maxRounds); assertFalse(mid.devilAdvocate)

        val high = CoachResearch.budget(ThinkLevel.HIGH)
        assertEquals(3, high.maxQueries); assertEquals(8, high.topK); assertEquals(1200, high.abstractChars)
        assertEquals(3, high.maxRounds); assertTrue(high.devilAdvocate); assertTrue(high.contradictionSeek)

        assertEquals(ThinkLevel.MID, ThinkLevel.of("unknown"))
        assertEquals(ThinkLevel.HIGH, ThinkLevel.of("high"))
    }

    @Test fun promptsCarryFiveSectionsAndLevelSpecificRules() {
        val low = CoachResearch.researchRules(CoachResearch.budget(ThinkLevel.LOW))
        val high = CoachResearch.researchRules(CoachResearch.budget(ThinkLevel.HIGH))
        for (section in listOf("## 结论", "## 依据", "## 反向证据", "## 对你的意味", "## 什么情况下我会改主意")) {
            assertTrue(section, low.contains(section))
            assertTrue(section, high.contains(section))
        }
        assertFalse(low.contains("魔鬼代言人"))
        assertTrue(high.contains("魔鬼代言人"))
        assertTrue(high.contains("支持|质量"))
        assertTrue(CoachKnowledge.chatSystemPrompt().contains("信念账本"))
        assertTrue(CoachResearch.evidenceBlock(listOf(
            LitRecord("T", "J", 2024, "12345678", "10.1/x", "abstract", listOf("Review"), false, 10, "europepmc")
        ), CoachResearch.budget(ThinkLevel.MID)).contains("PMID:12345678"))
    }

    // ───────── 流水线 ─────────

    private fun fakeChat(calls: MutableList<String>, answer: String): (String, List<CoachTurn>, String) -> String = { sp, _, _ ->
        calls += sp
        when {
            sp.contains("医学/运动科学文献检索助手") -> """{"search":true,"queries":["TITLE_ABS:\"tendon\" AND TITLE_ABS:\"running\""]}"""
            sp.contains("迭代式文献检索") -> """{"queries":[]}"""
            else -> answer
        }
    }

    private fun fakeTransport(calls: MutableList<String>, fail: Boolean = false): (String, Int) -> String = { url, _ ->
        calls += url
        if (fail) throw java.io.IOException("HTTP 429")
        when {
            url.contains("europepmc") -> epmcJson
            url.contains("openalex") -> openAlexJson
            else -> "{}"
        }
    }

    @Test fun onlineRunInjectsEvidenceAndDropsFabricatedCitations() {
        val chatCalls = ArrayList<String>()
        val netCalls = ArrayList<String>()
        val answer = """
## 结论
置信度：中
渐进负荷对髌腱病有效 [PMID:11111111]，伪造的 [PMID:99999999] 与 10.9999/fake 不应保留。
## 依据
[支持|质量 7/10] 综述支持渐进负荷 [PMID:11111111]
## 反向证据
未检索到相反证据。
## 对你的意味
本周保持现量。
## 什么情况下我会改主意
疼痛连续加重。
```memory
{"ops":[{"op":"add","claim":"渐进负荷对髌腱病有效","basis":"PMID:11111111","confidence":60}]}
```
""".trimIndent()
        val outcome = CoachResearch.run(
            question = "髌腱病怎么练",
            level = ThinkLevel.MID,
            webEnabled = true,
            context = "【用户资料】测试",
            systemPrompt = "SYS",
            chat = fakeChat(chatCalls, answer),
            transport = fakeTransport(netCalls)
        )
        assertTrue(outcome.usedWeb)
        assertEquals("", outcome.note)
        assertTrue(outcome.answer.contains("[PMID:11111111]"))
        assertFalse(outcome.answer.contains("99999999"))
        assertFalse(outcome.answer.contains("10.9999/fake"))
        assertEquals(1, outcome.sources.size)
        assertEquals("11111111", outcome.sources[0].pmid)
        assertTrue(outcome.sources[0].url.contains("pubmed.ncbi.nlm.nih.gov/11111111"))
        // 规划 + 最终回答两次模型调用；最终提示词必须带上证据块
        assertEquals(2, chatCalls.size)
        assertTrue(chatCalls[1].contains("## 反向证据"))
        // memory 块由调用方 split 后再存
        val (clean, ops) = CoachMemory.split(outcome.answer)
        assertNotNull(ops)
        assertEquals(1, ops!!.length())
        assertFalse(clean.contains("```memory"))
    }

    @Test fun searchFailureFallsBackToLocalKnowledgeWithOfflineNote() {
        val chatCalls = ArrayList<String>()
        val netCalls = ArrayList<String>()
        val outcome = CoachResearch.run(
            question = "今天怎么练",
            level = ThinkLevel.MID,
            webEnabled = true,
            context = "CTX",
            systemPrompt = "SYS",
            chat = fakeChat(chatCalls, "本地回答"),
            transport = fakeTransport(netCalls, fail = true)
        )
        assertFalse(outcome.usedWeb)
        assertEquals(CoachResearch.NOTE_OFFLINE, outcome.note)
        assertTrue(outcome.sources.isEmpty())
        assertEquals("本地回答", outcome.answer)
        // 最后一次模型调用必须带“本次未联网”的本地提示
        assertTrue(chatCalls.last().contains("本次未联网"))
        assertTrue(netCalls.any { it.contains("europepmc") })
    }

    @Test fun zeroHitFallsBackAndOpenAlexIsUsedWhenEuropePmcEmpty() {
        val chatCalls = ArrayList<String>()
        val netCalls = ArrayList<String>()
        val transport: (String, Int) -> String = { url, _ ->
            netCalls += url
            when {
                url.contains("europepmc") -> """{"resultList":{"result":[]}}"""
                url.contains("openalex") -> openAlexJson
                else -> "{}"
            }
        }
        val outcome = CoachResearch.run(
            question = "跑步伤病预防",
            level = ThinkLevel.MID,
            webEnabled = true,
            context = "CTX", systemPrompt = "SYS",
            chat = fakeChat(chatCalls, "回答"),
            transport = transport
        )
        assertTrue(outcome.usedWeb)
        assertTrue(netCalls.any { it.contains("europepmc") })
        assertTrue(netCalls.any { it.contains("openalex") })
        assertTrue(outcome.sources.isNotEmpty())
    }

    @Test fun webDisabledNeverTouchesNetworkAndNotesStayLocal() {
        val chatCalls = ArrayList<String>()
        val netCalls = ArrayList<String>()
        val outcome = CoachResearch.run(
            question = "今天怎么练",
            level = ThinkLevel.LOW, webEnabled = false,
            context = "CTX", systemPrompt = "SYS",
            chat = fakeChat(chatCalls, "本地回答"),
            transport = fakeTransport(netCalls)
        )
        assertFalse(outcome.usedWeb)
        assertEquals("", outcome.note)
        assertTrue(netCalls.isEmpty())
        assertEquals(1, chatCalls.size)
        assertTrue(chatCalls[0].contains("本次未联网"))
    }

    @Test fun highLevelDoesGapRoundAndMergesMoreSources() {
        val chatCalls = ArrayList<String>()
        val netCalls = ArrayList<String>()
        var gapAsked = 0
        val chat: (String, List<CoachTurn>, String) -> String = { sp, _, _ ->
            chatCalls += sp
            when {
                sp.contains("医学/运动科学文献检索助手") -> """{"search":true,"queries":["TITLE_ABS:\"tendon\""]}"""
                sp.contains("迭代式文献检索") -> {
                    gapAsked++
                    if (gapAsked == 1) """{"queries":["TITLE_ABS:\"preprint\""]}""" else """{"queries":[]}"""
                }
                else -> "## 结论\n置信度：低\n内容 [PMID:11111111] [PMID:22222222]"
            }
        }
        val transport: (String, Int) -> String = { url, _ ->
            netCalls += url
            when {
                url.contains("preprint") -> openAlexJson
                url.contains("europepmc") -> epmcJson
                else -> "{}"
            }
        }
        val outcome = CoachResearch.run(
            question = "跑步伤病", level = ThinkLevel.HIGH, webEnabled = true,
            context = "CTX", systemPrompt = "SYS", chat = chat, transport = transport,
            cacheGet = { null }, cachePut = { _, _ -> }, onStatus = {}
        )
        assertTrue(outcome.usedWeb)
        assertTrue("gap round must be asked", gapAsked >= 1)
        assertEquals(2, outcome.sources.size)
        assertTrue(outcome.answer.contains("魔鬼代言人") || chatCalls.last().contains("魔鬼代言人"))
    }

    @Test fun cachePreventsSecondNetworkRoundTrip() {
        val chatCalls = ArrayList<String>()
        val netCalls = ArrayList<String>()
        val cache = HashMap<String, String>()
        val run = {
            CoachResearch.run(
                question = "髌腱病怎么练", level = ThinkLevel.MID, webEnabled = true,
                context = "CTX", systemPrompt = "SYS",
                chat = fakeChat(chatCalls, "回答 [PMID:11111111]"),
                transport = fakeTransport(netCalls),
                cacheGet = { cache[it] }, cachePut = { k, v -> cache[k] = v }
            )
        }
        val first = run()
        assertTrue(first.usedWeb)
        val afterFirst = netCalls.count { it.contains("europepmc") }
        assertTrue(afterFirst > 0)
        val second = run()
        assertTrue(second.usedWeb)
        // 第二次全部命中检索缓存，不再发起 Europe PMC 请求
        assertEquals(afterFirst, netCalls.count { it.contains("europepmc") })
        assertEquals(1, cache.size)
    }

    // ───────── 多轮上下文 & 检索时间预算 ─────────

    @Test fun conversationHistoryIsSentToPlanningAndAnswer() {
        val chatCalls = ArrayList<Pair<String, String>>()
        val histories = ArrayList<List<CoachTurn>>()
        val chat: (String, List<CoachTurn>, String) -> String = { sp, hist, up ->
            chatCalls += sp to up
            histories += hist
            if (sp.contains("医学/运动科学文献检索助手")) """{"search":false,"queries":[]}""" else "本地回答"
        }
        val turns = listOf(CoachTurn("user", "上周的阈值课怎么样"), CoachTurn("assistant", "完成度不错"))
        val outcome = CoachResearch.run(
            question = "那本周呢", level = ThinkLevel.LOW, webEnabled = true,
            context = "CTX", systemPrompt = "SYS", history = turns, chat = chat
        )
        assertEquals("本地回答", outcome.answer)
        assertEquals(2, histories.size)                       // 规划 + 成文
        assertTrue(histories.all { it == turns })             // 两次模型调用都带上真实对话历史
        assertTrue(chatCalls.first().second.contains("最近对话"))
        assertTrue(chatCalls.first().second.contains("上周的阈值课怎么样"))
    }

    @Test fun recentTurnsKeepsLastSixAndTruncatesLongMessages() {
        val msgs = (0 until 10).map { CoachChatMessage(if (it % 2 == 0) "user" else "coach", "m$it") }
        val turns = CoachResearch.recentTurns(msgs)
        assertEquals(6, turns.size)
        assertEquals("m4", turns.first().content)
        assertEquals("user", turns[0].role)
        assertEquals("assistant", turns[1].role)
        val long = listOf(CoachChatMessage("coach", "x".repeat(2000)))
        val trimmed = CoachResearch.recentTurns(long, maxTurns = 6, maxCharsPerTurn = 100)
        assertEquals(1, trimmed.size)
        assertTrue(trimmed.single().content.length <= 101)
        assertTrue(trimmed.single().content.endsWith("…"))
        assertTrue(CoachResearch.recentTurns(emptyList()).isEmpty())
    }

    @Test fun webBudgetRunsOutBeforeAnyNetworkCall() {
        val chatCalls = ArrayList<String>()
        val netCalls = ArrayList<String>()
        val outcome = CoachResearch.run(
            question = "髌腱病怎么练", level = ThinkLevel.MID, webEnabled = true,
            context = "CTX", systemPrompt = "SYS",
            chat = fakeChat(chatCalls, "本地回答"),
            transport = fakeTransport(netCalls),
            webBudgetMs = 0
        )
        assertFalse(outcome.usedWeb)
        assertEquals(CoachResearch.NOTE_OFFLINE, outcome.note)
        assertTrue("deadline exhausted → no network call", netCalls.isEmpty())
        assertTrue(chatCalls.last().contains("本次未联网"))
    }

    @Test fun perCallTimeoutIsBoundedByRemainingBudget() {
        val chatCalls = ArrayList<String>()
        val timeouts = ArrayList<Int>()
        val outcome = CoachResearch.run(
            question = "髌腱病怎么练", level = ThinkLevel.MID, webEnabled = true,
            context = "CTX", systemPrompt = "SYS",
            chat = fakeChat(chatCalls, "回答 [PMID:11111111]"),
            transport = { url, timeoutMs ->
                timeouts += timeoutMs
                if (url.contains("europepmc")) epmcJson else "{}"
            },
            webBudgetMs = 5_000
        )
        assertTrue(outcome.usedWeb)
        assertTrue(timeouts.isNotEmpty())
        assertTrue(timeouts.all { it in 1..12_000 })
        assertTrue(timeouts.first() <= 5_000)
    }

    // ───────── 二次核验 / 0 命中改写 / 对话课表建议 / 信念管理 ─────────

    @Test fun pubmedVerificationDropsCitationsThatDoNotExist() {
        val chatCalls = ArrayList<String>()
        val answer = "## 结论\n置信度：中\n[PMID:11111111] 与 [PMID:33333333] 都支持。"
        val transport: (String, Int) -> String = { url, _ ->
            when {
                url.contains("europepmc") -> epmcJson
                url.contains("eutils") -> """{"result":{"uids":["11111111"],"11111111":{"title":"Progressive tendon loading in runners"}}}"""
                else -> "{}"
            }
        }
        val outcome = CoachResearch.run(
            question = "髌腱病怎么练", level = ThinkLevel.MID, webEnabled = true,
            context = "CTX", systemPrompt = "SYS",
            chat = fakeChat(chatCalls, answer), transport = transport
        )
        assertTrue(outcome.usedWeb)
        assertTrue(outcome.answer.contains("11111111"))
        assertFalse("PubMed 查不到的 PMID 应从正文删除", outcome.answer.contains("33333333"))
        assertEquals(1, outcome.sources.size)
        assertEquals("11111111", outcome.sources[0].pmid)
    }

    @Test fun pubmedVerificationFailureKeepsWhitelistedCitations() {
        val chatCalls = ArrayList<String>()
        val answer = "## 结论\n[PMID:11111111] [PMID:33333333]"
        val transport: (String, Int) -> String = { url, _ ->
            when {
                url.contains("europepmc") -> epmcJson
                url.contains("eutils") -> throw java.io.IOException("HTTP 503")
                else -> "{}"
            }
        }
        val outcome = CoachResearch.run(
            question = "髌腱病怎么练", level = ThinkLevel.MID, webEnabled = true,
            context = "CTX", systemPrompt = "SYS",
            chat = fakeChat(chatCalls, answer), transport = transport
        )
        assertTrue(outcome.usedWeb)
        assertEquals(2, outcome.sources.size)
        assertTrue(outcome.answer.contains("33333333"))
    }

    @Test fun zeroHitRephrasesOnceAndRecovers() {
        val prompts = ArrayList<String>()
        val chat: (String, List<CoachTurn>, String) -> String = { sp, _, _ ->
            prompts += sp
            when {
                sp.contains("医学/运动科学文献检索助手") -> """{"search":true,"queries":["TITLE_ABS:\"nothing\" AND TITLE_ABS:\"here\""]}"""
                sp.contains("没有任何命中") -> """{"queries":["TITLE_ABS:\"tendon\""]}"""
                else -> "回答 [PMID:11111111]"
            }
        }
        val transport: (String, Int) -> String = { url, _ ->
            when {
                url.contains("nothing") -> """{"resultList":{"result":[]}}"""
                url.contains("europepmc") -> epmcJson
                else -> "{}"
            }
        }
        val outcome = CoachResearch.run(
            question = "髌腱病怎么练", level = ThinkLevel.MID, webEnabled = true,
            context = "CTX", systemPrompt = "SYS", chat = chat, transport = transport
        )
        assertTrue(outcome.usedWeb)
        assertTrue(prompts.any { it.contains("没有任何命中") })
        assertTrue(outcome.sources.isNotEmpty())
    }

    @Test fun chatPlanBlockIsSplitFromAnswerAndValidatedIntoASuggestion() {
        val raw = "结论正文\n```plan\n{\"summary\":\"改成阈值 4×5\",\"day\":{}}\n```"
        val (clean, plan) = CoachChatPlan.split(raw)
        assertEquals("结论正文", clean)
        assertNotNull(plan)
        assertEquals("改成阈值 4×5", plan!!.optString("summary"))
        val (same, none) = CoachChatPlan.split("没有块的正文")
        assertEquals("没有块的正文", same)
        assertNull(none)

        val today = LocalDate.now().toString()
        val dow = LocalDate.now().dayOfWeek.value - 1
        val p = testProfile(
            goalDate = LocalDate.now().plusWeeks(16).toString(), mode = "running", injury = "无伤病",
            trainDays = (0..6).toList(), qualityDay = (dow + 2) % 7, longDay = (dow + 4) % 7
        )
        val state = JSONObject()
            .put("daily", JSONObject().put(today, JSONObject().put("hrv", 80).put("rhr", 48).put("pain", 0).put("fatigue", 1)))
            .put("garmin", JSONObject()).put("coach", JSONObject().put("model", "daniels"))
        val dayJson = JSONObject()
            .put("summary", "今天改成 E1 30 分钟")
            .put("day", JSONObject().put("date", today).put("tone", "low").put("role", "轻松恢复").put("reason", "恢复一般")
                .put("items", JSONArray().put(JSONObject().put("type", "running").put("short", "E1 30")
                    .put("title", "E1 慢跑 30min").put("segs", JSONArray()
                        .put(JSONObject().put("label", "热身").put("min", 5).put("zone", "warm"))
                        .put(JSONObject().put("label", "主段").put("min", 20).put("zone", "e1"))
                        .put(JSONObject().put("label", "冷身").put("min", 5).put("zone", "warm"))))))
        val suggestion = CoachPlanCodec.buildChatSuggestion(state, p, TemplatePlan(), today, dayJson, "fallback")
        assertNotNull(suggestion)
        assertEquals("chat", suggestion!!.optString("source"))
        assertEquals(today, suggestion.optString("first"))
        assertEquals(1, suggestion.optJSONArray("days")?.length())
        // 今天已完成（locked）时不再生成建议
        val doneState = JSONObject(state.toString()).put("done", JSONObject().put(today, true))
        assertNull(CoachPlanCodec.buildChatSuggestion(doneState, p, TemplatePlan(), today, dayJson, "x"))
        // 不合法的 day 直接拒绝
        assertNull(CoachPlanCodec.buildChatSuggestion(state, p, TemplatePlan(), today,
            JSONObject().put("day", JSONObject().put("date", today)), "x"))
    }

    @Test fun coachMemoryCanBeRemovedAndClearedByUser() {
        val state = JSONObject()
        CoachMemory.apply(state, JSONArray()
            .put(JSONObject().put("op", "add").put("claim", "信念一").put("confidence", 60))
            .put(JSONObject().put("op", "add").put("claim", "信念二").put("confidence", 50)), "2026-12-24")
        assertEquals(2, CoachMemory.list(state).size)
        assertTrue(CoachMemory.remove(state, "B1"))
        assertEquals(1, CoachMemory.list(state).size)
        assertFalse(CoachMemory.remove(state, "B99"))
        CoachMemory.clear(state)
        assertTrue(CoachMemory.list(state).isEmpty())
    }

    // ───────── 低档本地查询 & 对话记录裁剪 ─────────

    @Test fun localQueryMapsChineseTermsToEuropePmcFieldSyntax() {
        val q = CoachResearch.localQuery("髌腱病怎么练")
        assertNotNull(q)
        assertTrue(q!!.contains("patellar tendinopathy"))
        assertTrue(WebLit.validQuery(q))
        assertNull(CoachResearch.localQuery("今天天气怎么样"))
        val two = CoachResearch.localQuery("马拉松阈值课怎么安排")
        assertNotNull(two)
        assertTrue(two!!.contains("marathon") && two.contains("lactate threshold"))
        assertTrue(WebLit.validQuery(two))
    }

    @Test fun lowLevelSkipsPlanningLlmCallWhenLocalQueryMatches() {
        val chatCalls = ArrayList<String>()
        val netCalls = ArrayList<String>()
        val outcome = CoachResearch.run(
            question = "髌腱病怎么练", level = ThinkLevel.LOW, webEnabled = true,
            context = "CTX", systemPrompt = "SYS",
            chat = fakeChat(chatCalls, "回答 [PMID:11111111]"),
            transport = fakeTransport(netCalls)
        )
        assertTrue(outcome.usedWeb)
        assertEquals("只有成文这一次模型调用，没有额外规划往返", 1, chatCalls.size)
        assertTrue(chatCalls[0].contains("联网回答规则"))
        assertTrue(netCalls.any { it.contains("europepmc") && it.contains("patellar") })
    }

    @Test fun lowLevelFallsBackToPlanningWhenNoLocalTermMatches() {
        val chatCalls = ArrayList<String>()
        val netCalls = ArrayList<String>()
        val outcome = CoachResearch.run(
            question = "今天适合训练吗", level = ThinkLevel.LOW, webEnabled = true,
            context = "CTX", systemPrompt = "SYS",
            chat = fakeChat(chatCalls, "回答"),
            transport = fakeTransport(netCalls)
        )
        assertTrue(outcome.usedWeb)
        assertEquals("本地没命中 → 仍然让模型规划查询", 2, chatCalls.size)
        assertTrue(chatCalls[0].contains("医学/运动科学文献检索助手"))
    }

    @Test fun trimLogKeepsLimitAndDropsQuestionAnswerPairs() {
        val arr = JSONArray()
        for (i in 0 until 70) {
            arr.put(JSONObject().put("role", "user").put("text", "q$i"))
            arr.put(JSONObject().put("role", "coach").put("text", "a$i"))
        }
        CoachChatRunner.trimLog(arr)
        assertTrue(arr.length() <= CoachChatRunner.MAX_LOG)
        assertEquals("user", arr.optJSONObject(0)?.optString("role"))
        // 最早的那条用户提问不能被丢掉后留下孤立教练回复
        val last = arr.optJSONObject(arr.length() - 1)
        assertEquals("coach", last?.optString("role"))
        assertEquals("a69", last?.optString("text"))
    }

    // ───────── 信念账本 ─────────

    @Test fun memoryOpsAddSupportRefuteRetireAndDedupe() {
        val state = JSONObject()
        val ops1 = JSONArray().put(JSONObject().put("op", "add").put("claim", "渐进负荷对髌腱病有效").put("basis", "PMID:11111111").put("confidence", 60))
        assertEquals(1, CoachMemory.apply(state, ops1, "2026-12-01"))
        assertEquals(1, CoachMemory.list(state).size)
        val b1 = CoachMemory.list(state)[0]
        assertEquals("B1", b1.optString("id"))
        assertEquals(60, b1.optInt("confidence"))
        assertEquals("active", b1.optString("status"))

        // duplicate add must not create a second belief
        assertEquals(1, CoachMemory.apply(state, ops1, "2026-12-02"))
        assertEquals(1, CoachMemory.list(state).size)
        assertEquals(1, b1.optInt("hits"))

        CoachMemory.apply(state, JSONArray().put(JSONObject().put("op", "support").put("id", "B1")), "2026-12-03")
        assertEquals(65, b1.optInt("confidence"))
        assertEquals(2, b1.optInt("hits"))

        CoachMemory.apply(state, JSONArray().put(JSONObject().put("op", "refute").put("id", "B1")), "2026-12-04")
        assertEquals(55, b1.optInt("confidence"))
        assertEquals(1, b1.optInt("misses"))
        assertEquals("active", b1.optString("status"))

        CoachMemory.apply(state, JSONArray().put(JSONObject().put("op", "refute").put("id", "B1")), "2026-12-05")
        assertEquals("retired", b1.optString("status"))

        // retired beliefs are no longer injected
        assertEquals("", CoachMemory.block(state))
    }

    @Test fun memoryDecaysAfter56DaysAndCapsAtForty() {
        val state = JSONObject()
        val beliefs = JSONArray()
        val old = LocalDate.now().minusDays(60).toString()
        for (i in 1..45) {
            beliefs.put(JSONObject().put("id", "B$i").put("claim", "claim $i").put("confidence", 50)
                .put("hits", 0).put("misses", 0).put("status", "active")
                .put("createdAt", old).put("lastChecked", old).put("basis", ""))
        }
        state.put("beliefs", beliefs)
        CoachMemory.apply(state, JSONArray(), LocalDate.now().toString())  // prune to 40
        assertEquals(40, CoachMemory.list(state).size)

        val before = CoachMemory.list(state).first().optInt("confidence")
        val changed = CoachMemory.decay(state, LocalDate.now().toString())
        assertTrue(changed > 0)
        assertEquals(before - 10, CoachMemory.list(state).first().optInt("confidence"))
        // second decay same day must be a no-op (lastChecked was pushed to today)
        assertEquals(0, CoachMemory.decay(state, LocalDate.now().toString()))
    }

    @Test fun memoryBlockInjectsOnlyTop15ActiveOrderedByConfidence() {
        val state = JSONObject()
        val beliefs = JSONArray()
        for (i in 1..20) {
            beliefs.put(JSONObject().put("id", "B$i").put("claim", "c$i").put("confidence", i * 4)
                .put("hits", 0).put("misses", 0).put("status", "active").put("lastChecked", LocalDate.now().toString()))
        }
        beliefs.put(JSONObject().put("id", "B99").put("claim", "retired").put("confidence", 95)
            .put("status", "retired").put("lastChecked", LocalDate.now().toString()))
        state.put("beliefs", beliefs)
        val block = CoachMemory.block(state)
        assertTrue(block.contains("信念账本"))
        assertEquals(15, block.lines().count { it.startsWith("- [") })
        assertFalse(block.contains("retired"))
        assertTrue(block.indexOf("c20") < block.indexOf("c1"))
    }

    @Test fun strictJsonParsingToleratesTrailingMemoryBlock() {
        val raw = "{\"verdict\":\"完成\",\"score\":88,\"comment\":\"好\"}\n```memory\n{\"ops\":[]}\n```"
        val parsed = CoachKnowledge.parseCompletion(raw)
        assertNotNull(parsed)
        assertEquals("完成", parsed!!.getString("verdict"))
        assertEquals(88, parsed.getInt("score"))
        assertEquals("正文", CoachMemory.strip("正文\n```memory\n{\"ops\":[]}\n```"))
    }

    @Test fun splitStripsMemoryBlockAndToleratesGarbage() {
        val raw = "正文内容\n```memory\n{\"ops\":[{\"op\":\"add\",\"claim\":\"x\"}]}\n```\n"
        val (clean, ops) = CoachMemory.split(raw)
        assertEquals("正文内容", clean)
        assertNotNull(ops)
        val (clean2, ops2) = CoachMemory.split("没有记忆块的正文")
        assertEquals("没有记忆块的正文", clean2)
        assertNull(ops2)
        val (clean3, ops3) = CoachMemory.split("正文\n```memory\nnot json\n```")
        assertEquals("正文", clean3)
        assertNull(ops3)
    }
}
