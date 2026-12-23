package com.pace.elite

import org.json.JSONArray
import org.json.JSONObject

/**
 * 联网教练对话流水线：
 * 规划查询 → Europe PMC/OpenAlex 检索 → 程序预筛 → 注入证据 → 模型成文 → 引用校验 → 来源清单。
 * 无网/超时/429/0 命中自动退回本地知识卡，并标注“本次未联网”。
 * 全部同步执行，网络与 LLM 调用都可注入，方便离线单测。
 */

enum class ThinkLevel(val key: String, val label: String) {
    LOW("low", "低"), MID("mid", "中"), HIGH("high", "高");

    companion object {
        fun of(key: String?): ThinkLevel = entries.firstOrNull { it.key == key } ?: MID
    }
}

data class ThinkBudget(
    val level: ThinkLevel,
    val maxQueries: Int,
    val topK: Int,
    val abstractChars: Int,
    val maxRounds: Int,
    val devilAdvocate: Boolean,
    val contradictionSeek: Boolean
)

/** UI 展示用的来源条目（存进 aiLog 的 JSON，点开用系统浏览器打开 url）。 */
data class ResearchSource(
    val n: Int,
    val id: String,
    val title: String,
    val journal: String,
    val year: Int,
    val pmid: String,
    val doi: String,
    val url: String
) {
    fun toJson(): JSONObject = JSONObject()
        .put("n", n).put("id", id).put("title", title).put("journal", journal)
        .put("year", year).put("pmid", pmid).put("doi", doi).put("url", url)

    companion object {
        fun fromJson(o: JSONObject?): ResearchSource? {
            o ?: return null
            val title = o.optString("title", "").trim()
            if (title.isEmpty()) return null
            return ResearchSource(
                n = o.optInt("n", 1), id = o.optString("id", ""), title = title,
                journal = o.optString("journal", ""), year = o.optInt("year", 0),
                pmid = o.optString("pmid", ""), doi = o.optString("doi", ""), url = o.optString("url", "")
            )
        }
    }
}

/** 一轮多轮对话消息（role: user / assistant）。 */
data class CoachTurn(val role: String, val content: String) {
    fun toJson(): JSONObject = JSONObject().put("role", role).put("content", content)
}

data class ResearchOutcome(
    val answer: String,
    val sources: List<ResearchSource>,
    val usedWeb: Boolean,
    val note: String
)

internal object CoachResearch {
    const val NOTE_LOCAL = ""
    const val NOTE_OFFLINE = "本次未联网 · 本地知识卡作答"
    const val DEFAULT_WEB_BUDGET_MS = 30_000L
    private const val CACHE_TTL_MS = 7L * 24 * 3600 * 1000
    private const val MAX_CALL_MS = 12_000L
    private const val MIN_CALL_MS = 800L

    /** 多轮上下文的裁剪：取最近 maxTurns 条，单条超过 maxCharsPerTurn 截断。 */
    fun recentTurns(
        messages: List<CoachChatMessage>,
        maxTurns: Int = 6,
        maxCharsPerTurn: Int = 900
    ): List<CoachTurn> {
        if (maxTurns <= 0) return emptyList()
        val out = ArrayList<CoachTurn>()
        for (m in messages.takeLast(maxTurns)) {
            val text = m.text.trim()
            if (text.isEmpty()) continue
            val content = if (text.length > maxCharsPerTurn) text.take(maxCharsPerTurn).trimEnd() + "…" else text
            out += CoachTurn(if (m.role == "user") "user" else "assistant", content)
        }
        return out
    }

    private fun historyBlock(history: List<CoachTurn>): String {
        if (history.isEmpty()) return ""
        return "【最近对话】\n" + history.joinToString("\n") {
            (if (it.role == "user") "用户" else "教练") + "：" + it.content.take(400)
        }
    }

    fun budget(level: ThinkLevel): ThinkBudget = when (level) {
        ThinkLevel.LOW -> ThinkBudget(level, maxQueries = 1, topK = 3, abstractChars = 500, maxRounds = 1, devilAdvocate = false, contradictionSeek = false)
        ThinkLevel.MID -> ThinkBudget(level, maxQueries = 3, topK = 5, abstractChars = 900, maxRounds = 1, devilAdvocate = false, contradictionSeek = false)
        ThinkLevel.HIGH -> ThinkBudget(level, maxQueries = 3, topK = 8, abstractChars = 1200, maxRounds = 3, devilAdvocate = true, contradictionSeek = true)
    }

    // ───────────────────────── 低档本地查询（省一次规划 LLM 往返） ─────────────────────────

    private val LOCAL_TERMS: List<Pair<Regex, String>> = listOf(
        Regex("髌腱|髌骨|跳跃膝|膝前痛") to "patellar tendinopathy",
        Regex("跟腱") to "achilles tendinopathy",
        Regex("髂胫束|itbs", RegexOption.IGNORE_CASE) to "iliotibial band syndrome",
        Regex("足底|足跟") to "plantar fasciitis",
        Regex("胫骨|外胫夹") to "medial tibial stress syndrome",
        Regex("应力性骨折|疲劳骨折") to "stress fracture",
        Regex("半月板") to "meniscus",
        Regex("前交叉|acl", RegexOption.IGNORE_CASE) to "anterior cruciate ligament",
        Regex("踝|扭伤") to "ankle sprain",
        Regex("肌腱|腱病") to "tendinopathy",
        Regex("马拉松|全马") to "marathon",
        Regex("半马|半程马拉松") to "half marathon",
        Regex("越野") to "trail running",
        Regex("阈值|乳酸") to "lactate threshold",
        Regex("间歇|hiit", RegexOption.IGNORE_CASE) to "interval training",
        Regex("极化|两极化|80/20") to "polarized training",
        Regex("强度分布") to "training intensity distribution",
        Regex("跑量|训练量") to "running volume",
        Regex("长距离|长课|lsd", RegexOption.IGNORE_CASE) to "long distance running",
        Regex("步频") to "cadence",
        Regex("配速|速度") to "running speed",
        Regex("力量|抗阻") to "strength training",
        Regex("离心") to "eccentric exercise",
        Regex("康复|伤后") to "rehabilitation",
        Regex("重返|return to sport", RegexOption.IGNORE_CASE) to "return to sport",
        Regex("心率变异性|hrv", RegexOption.IGNORE_CASE) to "heart rate variability",
        Regex("静息心率|rhr", RegexOption.IGNORE_CASE) to "resting heart rate",
        Regex("睡眠") to "sleep",
        Regex("恢复") to "recovery",
        Regex("过度训练|过量训练") to "overtraining",
        Regex("训练负荷|负荷") to "training load",
        Regex("碳水") to "carbohydrate",
        Regex("蛋白") to "protein",
        Regex("补水|水合|电解质") to "hydration",
        Regex("缺铁|铁蛋白|贫血") to "iron deficiency",
        Regex("高原|低氧") to "altitude training",
        Regex("热身") to "warm-up",
        Regex("拉伸") to "stretching",
        Regex("碳板|跑鞋") to "running shoes",
        Regex("月经|女性") to "menstrual cycle",
        Regex("青少年") to "adolescent athletes",
        Regex("老年|高龄") to "masters athletes",
        Regex("咖啡因") to "caffeine",
        Regex("心脏|心血管") to "cardiovascular",
        Regex("vo2|摄氧量", RegexOption.IGNORE_CASE) to "maximal oxygen uptake"
    )

    /** 低档：不调模型，直接用本地中英术语表拼一条 Europe PMC 查询；没命中返回 null。 */
    internal fun localQuery(question: String): String? {
        val q = question.lowercase()
        val hits = LinkedHashSet<String>()
        for ((re, term) in LOCAL_TERMS) if (re.containsMatchIn(q)) hits += term
        if (hits.isEmpty()) return null
        val query = hits.take(2).joinToString(" AND ") { "TITLE_ABS:\"$it\"" }
        return query.takeIf { WebLit.validQuery(it) }
    }

    // ───────────────────────── 入口 ─────────────────────────

    fun run(
        question: String,
        level: ThinkLevel,
        webEnabled: Boolean,
        context: String,
        systemPrompt: String,
        history: List<CoachTurn> = emptyList(),
        chat: (systemPrompt: String, history: List<CoachTurn>, userPrompt: String) -> String,
        transport: (url: String, timeoutMs: Int) -> String = { url, timeoutMs -> WebLit.httpGet(url, timeoutMs) },
        cacheGet: (String) -> String? = { null },
        cachePut: (String, String) -> Unit = { _, _ -> },
        webBudgetMs: Long = DEFAULT_WEB_BUDGET_MS,
        onStatus: (String) -> Unit = {}
    ): ResearchOutcome {
        val b = budget(level)
        if (!webEnabled) {
            onStatus("正在思考…")
            val raw = chat(systemPrompt + "\n" + LOCAL_NOTE, history, context + "\n【用户问题】" + question)
            return ResearchOutcome(raw, emptyList(), false, NOTE_LOCAL)
        }

        onStatus("正在检索文献…")
        val asked = LinkedHashSet<String>()
        // 低档：本地能直接拼出查询就不用再调一次模型做规划（省一次 LLM 往返）。
        val localLow = if (b.level == ThinkLevel.LOW) localQuery(question) else null
        val planned: List<String>? = if (localLow != null) listOf(localLow) else try {
            planQueries(question, b, chat, history)
        } catch (e: Exception) {
            null
        }
        if (planned == null) {
            // 规划调用失败：大概率模型服务不可用，交给本地兜底 chat（若也失败会向上抛给 UI）
            onStatus("正在本地作答…")
            val raw = chat(systemPrompt + "\n" + LOCAL_NOTE, history, context + "\n【用户问题】" + question)
            return ResearchOutcome(raw, emptyList(), false, NOTE_OFFLINE)
        }
        asked += planned
        if (planned.isNotEmpty()) {
            // 检索总预算：规划完成之后开始计时，所有网络调用共享这一个 deadline。
            val deadline = System.currentTimeMillis() + webBudgetMs.coerceAtLeast(0L)
            var found = retrieve(planned, b, transport, cacheGet, cachePut, deadline)
            // 0 命中：换个说法改写一次查询再试（低档跳过以控制延迟）。
            if (found.isEmpty() && b.level != ThinkLevel.LOW && deadline - System.currentTimeMillis() > 4_000) {
                val more = try { rephraseQueries(question, b, chat, history, asked) } catch (e: Exception) { emptyList() }
                if (more.isNotEmpty()) {
                    asked += more
                    found = retrieve(more, b, transport, cacheGet, cachePut, deadline)
                }
            }
            if (found.isNotEmpty()) {
                var round = 1
                while (round < b.maxRounds && found.size < b.topK * 3 && deadline - System.currentTimeMillis() > 4_000) {
                    val more = try { gapQueries(question, found, b, chat, history, asked) } catch (e: Exception) { emptyList() }
                    if (more.isEmpty()) break
                    asked += more
                    val before = found.size
                    found = rank(dedupe(found + retrieve(more, b, transport, cacheGet, cachePut, deadline)))
                    round++
                    if (found.size <= before) break
                }
                val top = found.take(b.topK)
                onStatus("正在研判证据…")
                val userPrompt = context + "\n" + evidenceBlock(top, b) + "\n【用户问题】" + question
                val raw = chat(systemPrompt + "\n" + researchRules(b), history, userPrompt)
                val (clean, used) = sanitizeCitations(raw, top)
                // 二次核验：正文实际引用的 PMID 再用 PubMed esummary 确认存在；失败/不可用时不误删。
                val verified = verifyCitedSources(used, transport, deadline)
                if (verified.size == used.size) return ResearchOutcome(clean, used, true, "")
                val okPmid = verified.map { it.pmid }.filter { it.isNotBlank() }.toSet()
                val okDoi = verified.map { it.doi }.filter { it.isNotBlank() }.map(::normalizeDoi).toSet()
                val cleaned = stripDisallowed(clean, okPmid, okDoi)
                return ResearchOutcome(cleaned, verified.mapIndexed { i, src -> src.copy(n = i + 1) }, true, "")
            }
        }
        onStatus("正在本地作答…")
        val raw = chat(systemPrompt + "\n" + LOCAL_NOTE, history, context + "\n【用户问题】" + question)
        return ResearchOutcome(raw, emptyList(), false, if (planned.isEmpty()) NOTE_LOCAL else NOTE_OFFLINE)
    }

    // ───────────────────────── 查询规划 ─────────────────────────

    internal fun planSystemPrompt(b: ThinkBudget): String = """
你是医学/运动科学文献检索助手。把用户的中文训练、恢复、伤病或营养问题改写成 Europe PMC 检索式。
只输出严格 JSON（不要 markdown）：
{"search":true,"queries":["TITLE_ABS:\"...\" AND TITLE_ABS:\"...\""]}
规则：
1) 最多 ${b.maxQueries} 条查询；每条 ≤ 120 字符；全英文。
2) 只能用 TITLE_ABS:"..."、TITLE:"..."、ABSTRACT:"..."、AUTH:"..."、JOURNAL:"..." 这几种字段；连接词只用 AND / OR / NOT 和括号；引号内只用字母、数字、空格、连字符、下划线。
3) 每条查询 2–4 个核心概念（例如 TITLE_ABS:"trail running" AND TITLE_ABS:"tendinopathy"）。
4) 纯个人执行问题（如“今天该不该跑”“帮我看下今天数据”）不需要文献，输出 {"search":false,"queries":[]}；
   涉及训练方法、伤病康复、恢复、强度分布、营养、生理机制的问题，输出 search:true。
5) 不要输出任何解释。
""".trimIndent()

    internal fun planQueries(
        question: String, b: ThinkBudget,
        chat: (String, List<CoachTurn>, String) -> String,
        history: List<CoachTurn> = emptyList()
    ): List<String>? {
        val hist = historyBlock(history).let { if (it.isEmpty()) "" else it + "\n" }
        val raw = chat(planSystemPrompt(b), history, hist + "用户问题：$question\n只输出严格 JSON。")
        val root = CoachKnowledge.extractJson(raw) ?: return null
        if (!root.optBoolean("search", true)) return emptyList()
        val arr = root.optJSONArray("queries") ?: return emptyList()
        val out = LinkedHashSet<String>()
        for (i in 0 until arr.length()) {
            val q = arr.optString(i).trim()
            if (WebLit.validQuery(q)) out += q
            if (out.size >= b.maxQueries) break
        }
        return out.toList()
    }

    private fun gapSystemPrompt(b: ThinkBudget): String = """
你在做迭代式文献检索。根据已有文献标题，判断还缺什么证据，再给出最多 2 条新的 Europe PMC 检索式，用来补齐相反结论、其他人群或机制证据。
只输出严格 JSON：{"queries":["TITLE_ABS:\"...\" AND TITLE_ABS:\"...\""]}
规则同前：只能用 TITLE_ABS/TITLE/ABSTRACT/AUTH/JOURNAL 字段与 AND/OR/NOT/括号；全英文；每条 ≤ 120 字符；不要重复已有查询；没有值得补的检索时输出 {"queries":[]}。
""".trimIndent()

    private fun gapQueries(
        question: String, found: List<LitRecord>, b: ThinkBudget,
        chat: (String, List<CoachTurn>, String) -> String,
        history: List<CoachTurn>, asked: Set<String>
    ): List<String> {
        val titles = found.take(8).joinToString("\n") { "- ${it.title} (${it.year})" }
        val hist = historyBlock(history).let { if (it.isEmpty()) "" else it + "\n" }
        val raw = chat(
            gapSystemPrompt(b), history,
            hist + "原始问题：$question\n已有文献：\n$titles\n已用查询：${asked.joinToString(" | ")}\n只输出严格 JSON。"
        )
        return parseNewQueries(raw, asked, 2)
    }

    private fun rephraseSystemPrompt(): String = """
上一次文献检索没有任何命中。请把用户问题换个说法或更宽泛地表达，给出最多 2 条新的 Europe PMC 检索式。
只输出严格 JSON：{"queries":["TITLE_ABS:\"...\""]}
规则同前：只能用 TITLE_ABS/TITLE/ABSTRACT/AUTH/JOURNAL 字段与 AND/OR/NOT/括号；全英文；每条 ≤ 120 字符；不要重复已用查询；没有更好的改写就输出 {"queries":[]}。
""".trimIndent()

    private fun rephraseQueries(
        question: String, b: ThinkBudget,
        chat: (String, List<CoachTurn>, String) -> String,
        history: List<CoachTurn>, asked: Set<String>
    ): List<String> {
        val hist = historyBlock(history).let { if (it.isEmpty()) "" else it + "\n" }
        val raw = chat(
            rephraseSystemPrompt(), history,
            hist + "原始问题：$question\n已用查询：${asked.joinToString(" | ")}\n只输出严格 JSON。"
        )
        return parseNewQueries(raw, asked, 2)
    }

    private fun parseNewQueries(raw: String, asked: Set<String>, limit: Int): List<String> {
        val root = CoachKnowledge.extractJson(raw) ?: return emptyList()
        val arr = root.optJSONArray("queries") ?: return emptyList()
        val out = ArrayList<String>()
        for (i in 0 until arr.length()) {
            val q = arr.optString(i).trim()
            if (q.isEmpty() || q in asked || !WebLit.validQuery(q)) continue
            out += q
            if (out.size >= limit) break
        }
        return out
    }

    // ───────────────────────── 检索与预筛 ─────────────────────────

    internal fun retrieve(
        queries: List<String>, b: ThinkBudget,
        transport: (url: String, timeoutMs: Int) -> String,
        cacheGet: (String) -> String?,
        cachePut: (String, String) -> Unit,
        deadline: Long = Long.MAX_VALUE
    ): List<LitRecord> {
        val all = ArrayList<LitRecord>()
        for (q in queries) {
            val key = "lit:v1:${b.level.key}:${b.topK}:" + q.lowercase()
            val cached = cacheGet(key)?.let(::decodeCache)
            if (cached != null) {
                all += cached
                continue
            }
            if (deadline - System.currentTimeMillis() < MIN_CALL_MS) break   // 总预算用尽：不再发起新请求
            val t1 = minOf(MAX_CALL_MS, (deadline - System.currentTimeMillis()).coerceAtLeast(MIN_CALL_MS)).toInt()
            val epmc = try { WebLit.searchEuropePmc(q, b.topK * 2) { url -> transport(url, t1) } } catch (e: Exception) { emptyList() }
            var got = epmc
            if (got.isEmpty()) {
                val left = deadline - System.currentTimeMillis()
                if (left >= MIN_CALL_MS) {
                    val t2 = minOf(MAX_CALL_MS, left).toInt()
                    got = try { WebLit.searchOpenAlex(q, b.topK * 2) { url -> transport(url, t2) } } catch (e: Exception) { emptyList() }
                }
            }
            if (got.isNotEmpty()) {
                cachePut(key, encodeCache(got))
                all += got
            }
        }
        return rank(dedupe(all))
    }

    private fun encodeCache(items: List<LitRecord>): String {
        val arr = JSONArray()
        for (r in items) {
            arr.put(JSONObject().put("title", r.title).put("journal", r.journal).put("year", r.year)
                .put("pmid", r.pmid).put("doi", r.doi).put("abstract", r.abstract)
                .put("types", JSONArray(r.pubTypes)).put("preprint", r.isPreprint)
                .put("citedBy", r.citedBy).put("source", r.source))
        }
        return JSONObject().put("t", System.currentTimeMillis()).put("items", arr).toString()
    }

    private fun decodeCache(raw: String): List<LitRecord>? {
        return try {
            val root = JSONObject(raw)
            if (System.currentTimeMillis() - root.optLong("t", 0) > CACHE_TTL_MS) return null
            val arr = root.optJSONArray("items") ?: return null
            val out = ArrayList<LitRecord>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val types = ArrayList<String>()
                o.optJSONArray("types")?.let { t -> for (j in 0 until t.length()) types += t.optString(j) }
                out += LitRecord(
                    o.optString("title", ""), o.optString("journal", ""), o.optInt("year", 0),
                    o.optString("pmid", ""), o.optString("doi", ""), o.optString("abstract", ""),
                    types, o.optBoolean("preprint", false), o.optInt("citedBy", 0), o.optString("source", "")
                )
            }
            out.ifEmpty { null }
        } catch (_: Exception) {
            null
        }
    }

    internal fun dedupe(list: List<LitRecord>): List<LitRecord> {
        val seen = HashSet<String>()
        val out = ArrayList<LitRecord>()
        for (r in list) {
            if (r.title.isBlank()) continue
            val keys = listOfNotNull(
                r.pmid.takeIf { it.isNotBlank() }?.let { "p:$it" },
                r.doi.takeIf { it.isNotBlank() }?.let { "d:${it.lowercase()}" },
                "t:" + WebLit.titleKey(r.title)
            )
            if (keys.any { it in seen }) continue
            seen += keys
            out += r
        }
        return out
    }

    /** 程序预筛打分：综述/RCT 加分，近 15 年加分，预印本减分，被引数封顶加 3。 */
    internal fun score(r: LitRecord): Int {
        var s = 0
        if (r.isReview) s += 3
        if (r.isRct) s += 2
        s += when { r.year >= 2015 -> 2; r.year >= 2005 -> 1; else -> 0 }
        if (r.isPreprint) s -= 3
        if (r.abstract.length >= 200) s += 1
        s += minOf(r.citedBy / 200, 3)
        return s
    }

    internal fun rank(list: List<LitRecord>): List<LitRecord> = list.sortedWith(
        compareByDescending<LitRecord> { score(it) }.thenByDescending { it.year }.thenBy { it.title }
    )

    // ───────────────────────── 证据与成文 ─────────────────────────

    internal fun evidenceBlock(top: List<LitRecord>, b: ThinkBudget): String {
        val sb = StringBuilder("【本次检索到的文献｜只能引用以下编号，清单之外的 PMID/DOI 一律不得出现】\n")
        top.forEachIndexed { i, r ->
            val meta = ArrayList<String>()
            if (r.pmid.isNotBlank()) meta += "PMID:${r.pmid}"
            if (r.doi.isNotBlank()) meta += "DOI:${r.doi}"
            if (r.year > 0) meta += r.year.toString()
            if (r.journal.isNotBlank()) meta += r.journal
            if (r.pubTypes.isNotEmpty()) meta += r.pubTypes.joinToString("/")
            if (r.isPreprint) meta += "预印本·未同行评审"
            if (r.citedBy > 0) meta += "被引 ${r.citedBy}"
            sb.appendLine("[${i + 1}] " + meta.joinToString(" | "))
            sb.appendLine("标题：${r.title}")
            val abs = r.abstract.trim()
            if (abs.isNotEmpty()) {
                sb.appendLine("摘要：${abs.take(b.abstractChars)}" + if (abs.length > b.abstractChars) "…" else "")
            } else {
                sb.appendLine("摘要：无（仅有标题）")
            }
        }
        return sb.toString().trimEnd()
    }

    internal fun researchRules(b: ThinkBudget): String {
        val sb = StringBuilder()
        sb.appendLine("【联网回答规则（必须遵守）】")
        sb.appendLine("1. 只依据上方【本次检索到的文献】与上下文中的用户数据；引用文献写作 [PMID:12345678] 或 [DOI:10.xxxx/yyy]，只能引用清单内的编号，禁止编造清单外的 PMID/DOI/URL。")
        sb.appendLine("2. 固定五段结构，用 Markdown 二级标题，顺序不变：")
        sb.appendLine("   ## 结论（正文第一行写：置信度：高/中/低）")
        sb.appendLine("   ## 依据")
        sb.appendLine("   ## 反向证据（如未检索到相反证据，写明“未检索到，但检索偏倚可能”）")
        sb.appendLine("   ## 对你的意味")
        sb.appendLine("   ## 什么情况下我会改主意")
        sb.appendLine("3. 证据只决定方向，用户数据决定剂量：数据 > 文献 > 观点。置信度不得高于底层证据质量；只有 C 级证据、预印本或个案时置信度最高为“低”。")
        sb.appendLine("4. 若清单文献不支持该问题或互相矛盾，直接写“证据不足/存在分歧”，不硬凑结论。只有摘要时注明“仅摘要”。")
        sb.appendLine("5. 每条关键判断仍附 [依据: 等级|来源] 标注（等级 A/B/C 来自你的知识规则）。")
        if (b.level != ThinkLevel.LOW) {
            sb.appendLine("6. 每条关键依据先做三态判定与质量分，格式：[支持|质量 7/10] 或 [反驳|质量 6/10] 或 [证据不足|质量 4/10]，质量分按 设计/人群匹配/样本量/效应量/结局相关性/对照 综合给出。")
        }
        if (b.devilAdvocate) {
            sb.appendLine("7. 追加一段“## 魔鬼代言人”：写出反对你结论的最强论证，并说明什么新证据能推翻你。")
            sb.appendLine("8. 对每条关键依据注明它能支持的范围（支持到什么程度、不能外推到什么）。")
        }
        sb.appendLine("9. 回答末尾按【信念账本】追加隐藏 memory 块。")
        return sb.toString().trimEnd()
    }

    internal val LOCAL_NOTE = "【本次未联网】没有检索外部文献，只使用上下文中的本地教练知识卡；在回答里简短注明“本次未联网，基于本地知识”，不要编造 PMID/DOI。"

    // ───────────────────────── 引用校验 ─────────────────────────

    private val BRACKET = Regex("\\[(?:PMID|DOI)\\s*[:：]\\s*([A-Za-z0-9./_()\\-]+)]", RegexOption.IGNORE_CASE)
    private val PMID_BARE = Regex("PMID\\s*[:：]?\\s*(\\d{5,9})", RegexOption.IGNORE_CASE)
    private val DOI_BARE = Regex("10\\.\\d{4,9}/[^\\s\\]\\[)）,，。;；]+")

    internal fun normalizeDoi(doi: String): String = doi.trim().trimEnd('.', ',', ';', ')').lowercase()

    /** 删除回答里不在本次文献清单中的 PMID/DOI，返回（清理后的正文, 实际被引用的来源）。 */
    internal fun sanitizeCitations(raw: String, top: List<LitRecord>): Pair<String, List<ResearchSource>> {
        val allowedPmid = top.map { it.pmid }.filter { it.isNotBlank() }.toSet()
        val allowedDoi = top.map { it.doi }.filter { it.isNotBlank() }.map(::normalizeDoi).toSet()
        val text = stripDisallowed(raw, allowedPmid, allowedDoi)

        val hits = ArrayList<Pair<Int, LitRecord>>()
        for (r in top) {
            var pos = Int.MAX_VALUE
            if (r.pmid.isNotBlank()) {
                val m = Regex("PMID\\s*[:：]?\\s*${Regex.escape(r.pmid)}", RegexOption.IGNORE_CASE).find(text)
                if (m != null) pos = minOf(pos, m.range.first)
            }
            if (r.doi.isNotBlank()) {
                val m = Regex(Regex.escape(r.doi), RegexOption.IGNORE_CASE).find(text)
                if (m != null) pos = minOf(pos, m.range.first)
            }
            if (pos != Int.MAX_VALUE) hits += pos to r
        }
        val order = if (hits.isEmpty()) top else hits.sortedBy { it.first }.map { it.second }
        val sources = order.mapIndexed { i, r ->
            ResearchSource(
                n = i + 1,
                id = if (r.pmid.isNotBlank()) "PMID:${r.pmid}" else if (r.doi.isNotBlank()) "DOI:${r.doi}" else "T:${r.title.take(20)}",
                title = r.title, journal = r.journal, year = r.year,
                pmid = r.pmid, doi = r.doi, url = r.url
            )
        }
        return text to sources
    }

    /** 删除不在白名单内的 [PMID:…] / PMID:… / 10.xxxx/…. */
    internal fun stripDisallowed(text: String, allowedPmid: Set<String>, allowedDoi: Set<String>): String {
        var out = BRACKET.replace(text) { m ->
            val token = m.groupValues[1].trim()
            val ok = if (token.all { it.isDigit() }) token in allowedPmid else normalizeDoi(token) in allowedDoi
            if (ok) m.value else ""
        }
        out = PMID_BARE.replace(out) { m -> if (m.groupValues[1] in allowedPmid) m.value else "" }
        out = DOI_BARE.replace(out) { m -> if (normalizeDoi(m.value) in allowedDoi) m.value else "" }
        return out.replace(Regex("[ \\t]{2,}"), " ").replace(Regex("\\n{3,}"), "\n\n").trim()
    }

    /**
     * 二次核验：用 PubMed esummary 确认正文实际引用的 PMID 真实存在。
     * 核验服务不可用 / 超时返回原列表，不误删已通过白名单的引用。
     */
    internal fun verifyCitedSources(
        used: List<ResearchSource>,
        transport: (url: String, timeoutMs: Int) -> String,
        deadline: Long
    ): List<ResearchSource> {
        val pmids = used.map { it.pmid }.filter { it.isNotBlank() }.distinct()
        if (pmids.isEmpty()) return used
        val left = deadline - System.currentTimeMillis()
        if (left < 1_500) return used
        val summary = try {
            WebLit.verifyPmids(pmids) { url -> transport(url, minOf(4_000L, left).toInt()) }
        } catch (e: Exception) {
            return used
        }
        if (summary.isEmpty()) return used
        return used.filter { it.pmid.isBlank() || it.pmid in summary }
    }
}
