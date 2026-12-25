package com.pace.elite

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * 教练只读工具：模型可在回答前按需读取本地数据，结果以 JSON 回填给模型。
 * 仅只读；任何课表修改必须走 CoachActionCenter 的结构化确认。
 */
internal object CoachTools {
    private val blockRe = Regex("```tool\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)

    val rules: String = """
【本地只读工具】你可以先调用工具补充数据，最多 3 轮。需要工具时只输出一个隐藏块（程序会执行并把结果回填给你）：
```tool
{"calls":[{"name":"recent_activities","args":{"limit":5,"detail":false}}]}
```
可用工具：
- recent_activities：近期活动与分段/轨迹摘要（args: limit, detail）
- recovery：每日恢复记录 HRV/RHR/疼痛/疲劳/睡眠（args: days）
- training_load：训练状态、急慢性负荷、负荷比、VO2max、训练重点
- plan：当前及历史课表（args: days, historyDays）
- health_trends：健康指标趋势（args: days）
- search_literature：Europe PMC/OpenAlex 检索（args: query, limit）
- memory：长期教练记忆与信念账本
拿到工具结果后再回答；不要编造工具结果；不需要工具时不要输出这个块。
""".trimIndent()

    private data class ToolCall(val name: String, val args: JSONObject)

    private data class ToolOutcome(val tool: String, val ok: Boolean, val result: Any)

    private fun parseCalls(raw: String): Pair<String, List<ToolCall>> {
        val calls = ArrayList<ToolCall>()
        val matches = blockRe.findAll(raw).toList()
        if (matches.isEmpty()) return raw.trim() to emptyList()
        for (m in matches) {
            val root = runCatching { JSONObject(m.groupValues[1].trim()) }.getOrNull() ?: continue
            val arr = root.optJSONArray("calls")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("name", "").trim()
                    if (name.isNotEmpty()) calls += ToolCall(name, o.optJSONObject("args") ?: JSONObject())
                }
            } else {
                val name = root.optString("name", "").trim()
                if (name.isNotEmpty()) calls += ToolCall(name, root.optJSONObject("args") ?: JSONObject())
            }
        }
        var clean = raw
        for (m in matches.reversed()) clean = clean.replaceRange(m.range, "")
        return clean.replace(Regex("\\n{3,}"), "\n\n").trim() to calls
    }

    private fun strip(raw: String): String = parseCalls(raw).first

    /**
     * 包装单次模型对话：若模型输出 tool 块，则执行工具并继续请求，最多 maxRounds 轮。
     * 仅用于最终回答阶段（CoachResearch 的最终 chat / 离线 chat）。
     */
    fun runWithTools(
        rawChat: (String, List<CoachTurn>, String) -> String,
        systemPrompt: String,
        history: List<CoachTurn>,
        userPrompt: String,
        store: PaceStore,
        onStatus: (String) -> Unit = {},
        maxRounds: Int = 3
    ): String {
        var prompt = userPrompt
        for (round in 0 until maxRounds) {
            val raw = rawChat(systemPrompt + "\n" + rules, history, prompt)
            val (clean, calls) = parseCalls(raw)
            if (calls.isEmpty()) return clean
            if (clean.isNotBlank()) prompt = userPrompt + "\n【模型已输出】" + clean
            onStatus("正在读取训练数据…")
            val state = JSONObject(store.data.toString())
            val outcomes = calls.take(6).map { call ->
                val res = runCatching { execute(call.name, call.args, state, store) }.getOrElse { e ->
                    JSONObject().put("error", e.message ?: "工具执行失败")
                }
                ToolOutcome(call.name, !res.has("error"), res)
            }
            val ctx = JSONArray()
            outcomes.forEach { o ->
                val text = o.result.toString().take(7000)
                ctx.put(JSONObject().put("tool", o.tool).put("ok", o.ok).put("result", text))
            }
            prompt = userPrompt + "\n【工具调用查询结果】\n" + ctx.toString() +
                "\n请基于以上结果回答用户。若仍需补充数据可再输出 tool 块（最多 $maxRounds 轮）；否则直接给出最终回答，不要再输出 tool 块。"
        }
        val finalRaw = rawChat(systemPrompt + "\n" + rules + "\n这是最后一轮，请直接作答，不要再调用工具。", history, prompt)
        return strip(finalRaw)
    }

    private fun execute(name: String, args: JSONObject, state: JSONObject, store: PaceStore): JSONObject = when (name) {
        "recent_activities" -> recentActivities(args, state, store)
        "recovery" -> recovery(args, state, store)
        "training_load" -> trainingLoad(state, store)
        "plan" -> plan(args, state, store)
        "health_trends" -> healthTrends(args, state)
        "search_literature" -> searchLiterature(args)
        "memory" -> memory(state)
        else -> JSONObject().put("error", "未知工具：$name")
    }

    private fun recentActivities(args: JSONObject, state: JSONObject, store: PaceStore): JSONObject {
        val limit = args.optInt("limit", 5).coerceIn(1, 20)
        val detail = args.optBoolean("detail", false)
        val arr = state.optJSONObject("garmin")?.optJSONArray("activities") ?: JSONArray()
        val acts = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
            .sortedByDescending { v4ActStart(it) }.take(limit)
        val out = JSONArray()
        for (act in acts) {
            val row = JSONObject()
                .put("id", act.optString("id", ""))
                .put("name", act.optString("name", ""))
                .put("type", v4ActivityCat(act))
                .put("date", act.optString("date", v4ActStart(act).take(10)))
                .put("durationSec", act.optDouble("durationSec", 0.0))
                .put("distanceM", act.optDouble("distanceM", 0.0))
                .put("avgHR", act.optDouble("avgHR", 0.0))
                .put("maxHR", act.optDouble("maxHR", 0.0))
                .put("load", act.optDouble("load", 0.0))
                .put("cadence", act.optDouble("cadence", 0.0))
            if (detail) {
                val d = store.cachedActivityDetail(row.optString("id"))
                if (d != null) {
                    val summary = d.optJSONObject("activity") ?: d
                    val detailOut = JSONObject()
                    val splits = d.optJSONArray("splits")
                    if (splits != null) detailOut.put("splits", splits)
                    val zones = d.optJSONArray("hrZones") ?: d.optJSONArray("heartRateZones")
                    if (zones != null) detailOut.put("hrZones", zones)
                    d.optJSONObject("metrics")?.let { detailOut.put("metrics", it) }
                    val samples = d.optJSONArray("samples")
                    if (samples != null) {
                        val step = (samples.length() / 120).coerceAtLeast(1)
                        val compact = JSONArray()
                        var i = 0
                        while (i < samples.length()) { samples.opt(i)?.let { compact.put(it) }; i += step }
                        detailOut.put("sampleCount", samples.length())
                        detailOut.put("samples", compact)
                    }
                    val route = d.optJSONArray("route")
                    if (route != null) {
                        val step = (route.length() / 120).coerceAtLeast(1)
                        val compact = JSONArray()
                        var i = 0
                        while (i < route.length()) { route.opt(i)?.let { compact.put(it) }; i += step }
                        detailOut.put("routePointCount", route.length())
                        detailOut.put("route", compact)
                    }
                    row.put("detail", detailOut)
                    row.put("summaryNote", summary.optString("name", ""))
                }
            }
            out.put(row)
        }
        return JSONObject().put("activities", out)
    }

    private fun recovery(args: JSONObject, state: JSONObject, store: PaceStore): JSONObject {
        val days = args.optInt("days", 7).coerceIn(1, 60)
        val start = LocalDate.now().minusDays((days - 1).toLong())
        val daily = state.optJSONObject("daily") ?: JSONObject()
        val rows = JSONArray()
        val keys = daily.keys()
        val sorted = ArrayList<String>().also { list -> while (keys.hasNext()) list += keys.next() }
            .filter { runCatching { LocalDate.parse(it) }.getOrNull()?.let { d -> !d.isBefore(start) } == true }
            .sortedDescending()
        for (iso in sorted) {
            val r = daily.optJSONObject(iso) ?: continue
            rows.put(JSONObject(r.toString()).put("date", iso))
        }
        val profile = store.profile()
        val todayRec = PlanEngine.recordForDate(state, LocalDate.now().toString())
        val eval = todayRec?.takeIf(PlanEngine::hasMetrics)?.let { PlanEngine.evaluate(profile, it) }
        return JSONObject()
            .put("days", days)
            .put("records", rows)
            .put("todayStatus", eval?.status ?: "none")
            .put("todayScore", eval?.score ?: JSONObject.NULL)
            .put("todayReasons", JSONArray(eval?.reasons.orEmpty()))
    }

    private fun trainingLoad(state: JSONObject, store: PaceStore): JSONObject {
        val garmin = state.optJSONObject("garmin") ?: JSONObject()
        val activities = garmin.optJSONArray("activities") ?: JSONArray()
        val health = garmin.optJSONArray("health") ?: JSONArray()
        val records = v4MergedHealth(state, health)
        val vo2Fallback = records.mapNotNull { it.optDouble("vo2", Double.NaN).takeIf { v -> v.isFinite() && v > 0 } }.lastOrNull()
        val m = v4TrainingSummary(garmin, activities, vo2Fallback)
        val ratio = m.ratio ?: TrainingSafety.loadRatio(garmin.opt("trainingStatus")) ?: TrainingSafety.loadRatio(garmin.opt("loadBalance"))
        return JSONObject()
            .put("label", m.label)
            .put("desc", m.desc)
            .put("tone", m.tone)
            .put("acute", m.acute ?: JSONObject.NULL)
            .put("chronic", m.chronic ?: JSONObject.NULL)
            .put("ratio", ratio ?: JSONObject.NULL)
            .put("vo2", m.vo2 ?: JSONObject.NULL)
            .put("focus", m.focus?.title ?: "待同步")
            .put("focusCached", m.focusCached)
            .put("activityCount", activities.length())
    }

    private fun plan(args: JSONObject, state: JSONObject, store: PaceStore): JSONObject {
        val days = args.optInt("days", 14).coerceIn(1, 42)
        val history = args.optInt("historyDays", 0).coerceIn(0, 30)
        val profile = store.profile()
        val template = store.template()
        val weeks = PlanEngine.generateWeeks(profile, template, state)
        val today = LocalDate.now()
        val rows = JSONArray()
        for (offset in -history..(days - 1)) {
            val iso = today.plusDays(offset.toLong()).toString()
            val d = weeks.dayForDate(iso) ?: profile.dateNotice(iso, state)
            val items = JSONArray()
            d.items.forEach { item ->
                val segs = JSONArray()
                item.segs.forEach { sg -> segs.put(JSONObject().put("label", sg.label).put("min", sg.min).put("zone", sg.zone)) }
                items.put(JSONObject().put("type", item.type).put("title", item.title).put("note", item.note).put("segs", segs))
            }
            rows.put(JSONObject()
                .put("date", iso)
                .put("role", d.calendarTitle)
                .put("items", items)
                .put("status", d.dynStatus ?: "")
                .put("reasons", JSONArray(d.dynReasons))
                .put("done", state.optJSONObject("done")?.optBoolean(iso, false) == true)
                .put("adjustManual", d.adjustedManual)
                .put("origin", d.origin ?: ""))
        }
        return JSONObject().put("today", today.toString()).put("days", rows)
    }

    private fun healthTrends(args: JSONObject, state: JSONObject): JSONObject {
        val days = args.optInt("days", 30).coerceIn(1, 180)
        val health = state.optJSONObject("garmin")?.optJSONArray("health") ?: JSONArray()
        val records = v4MergedHealth(state, health)
        val start = LocalDate.now().minusDays((days - 1).toLong())
        val metrics = JSONObject()
        for (def in HEALTH_DEFS) {
            val valid = v4HealthSeriesValid(records, def.key, days)
            if (valid.isEmpty()) {
                metrics.put(def.key, JSONObject().put("label", def.label).put("count", 0))
            } else {
                val values = valid.map { it.second }
                metrics.put(def.key, JSONObject()
                    .put("label", def.label)
                    .put("unit", def.unit)
                    .put("count", values.size)
                    .put("avg", values.average())
                    .put("min", values.min())
                    .put("max", values.max())
                    .put("latest", values.last())
                    .put("latestDate", valid.last().first))
            }
        }
        val recent = JSONArray()
        for (r in records.filter { runCatching { LocalDate.parse(it.optString("date")) }.getOrNull()?.let { d -> !d.isBefore(start) } == true }.takeLast(14)) {
            val row = JSONObject().put("date", r.optString("date"))
            for (def in HEALTH_DEFS) r.opt(def.key)?.let { row.put(def.key, it) }
            recent.put(row)
        }
        return JSONObject().put("days", days).put("metrics", metrics).put("recent", recent)
    }

    private fun searchLiterature(args: JSONObject): JSONObject {
        val query = args.optString("query", "").trim().take(160)
        val limit = args.optInt("limit", 3).coerceIn(1, 8)
        if (query.isBlank()) return JSONObject().put("error", "query 不能为空")
        val transport: (String) -> String = { url -> WebLit.httpGet(url) }
        val results = if (WebLit.validQuery(query)) {
            WebLit.searchEuropePmc(query, limit, transport)
        } else {
            WebLit.searchOpenAlex(query, limit, transport)
        }
        val arr = JSONArray()
        for (r in results.take(limit)) {
            val url = when {
                r.pmid.isNotBlank() -> "https://pubmed.ncbi.nlm.nih.gov/${r.pmid}/"
                r.doi.isNotBlank() -> "https://doi.org/${r.doi}"
                else -> ""
            }
            arr.put(JSONObject()
                .put("title", r.title)
                .put("journal", r.journal)
                .put("year", r.year)
                .put("pmid", r.pmid)
                .put("doi", r.doi)
                .put("isPreprint", r.isPreprint)
                .put("url", url))
        }
        return JSONObject().put("query", query).put("results", arr)
    }

    private fun memory(state: JSONObject): JSONObject {
        val beliefs = JSONArray()
        CoachMemory.list(state).filter { it.optString("status", "active") != "retired" }
            .sortedByDescending { it.optInt("confidence", 0) }.take(20)
            .forEach { beliefs.put(it) }
        val memories = JSONArray()
        val arr = state.optJSONArray("coachMemories") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("status", "active") == "active") memories.put(o)
        }
        return JSONObject().put("beliefs", beliefs).put("memories", memories)
    }
}
