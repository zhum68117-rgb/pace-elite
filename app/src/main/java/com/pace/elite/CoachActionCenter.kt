package com.pace.elite

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters

/**
 * 结构化训练动作中心：
 * - 模型在回答末尾输出隐藏 action 块；
 * - 这里校验并生成逐日 diff，绝不直接修改用户课表；
 * - 用户确认后一次性应用，并保留最近 10 次可撤回快照。
 */
internal object CoachActionCenter {
    const val MAX_HISTORY = 10
    private val blockRe = Regex("```action\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)

    val rules: String = """
【结构化训练动作】当用户要求调整课表、移动长课/质量课、替换课程、生成恢复周/减量周或更新训练模型时，在回答末尾追加隐藏块（程序解析，不显示给用户）：
```action
{"summary":"一句话改动摘要","reason":"依据","items":[{"op":"set_plan","date":"YYYY-MM-DD","plan":{"date":"YYYY-MM-DD","tone":"low|hard|rest|test","role":"主题","reason":"依据","items":[]}},{"op":"set_preset","date":"YYYY-MM-DD","type":"rest|rehab|e1|e2|long|threshold|pulses|strengthA|strengthB|test"},{"op":"week_edit","weekStart":"YYYY-MM-DD","longDay":5,"qualityDay":2,"scale":0.85},{"op":"recovery_week","weekStart":"YYYY-MM-DD"},{"op":"model","code":"训练模型代码"}]}
```
- 只能改当前训练周期内的日期；已完成、用户手改或已锁定的日期程序会自动跳过。
- 每次最多 14 天；不要同时修改已完成日期；恢复周/减量周使用 recovery_week（默认 70% 量）。
- 不需要改课表时不要输出这个块；输出这个块时正文仍要说明改动原因与风险。
""".trimIndent()

    data class SplitResult(val clean: String, val action: JSONObject?)

    fun split(raw: String): SplitResult {
        val m = blockRe.find(raw) ?: return SplitResult(raw.trim(), null)
        val body = m.groupValues[1].trim()
        val clean = raw.replaceRange(m.range, "").replace(Regex("\\n{3,}"), "\n\n").trim()
        val json = runCatching { JSONObject(body) }.getOrNull()
        return SplitResult(clean, json)
    }

    fun strip(raw: String): String = split(raw).clean

    private fun copyObj(o: JSONObject?): JSONObject = if (o == null) JSONObject() else JSONObject(o.toString())

    private fun dayTitles(day: PlanDay?): List<String> =
        day?.items?.map { it.short }.orEmpty().ifEmpty { listOf("无安排") }

    private fun titlesJson(titles: List<String>): JSONArray = JSONArray().also { a -> titles.forEach { a.put(it) } }

    /** 校验 action 并生成待确认提案；没有任何有效改动时返回 null。 */
    fun buildProposal(
        state: JSONObject,
        profile: Profile,
        template: TemplatePlan,
        action: JSONObject
    ): JSONObject? {
        val ops = action.optJSONArray("items") ?: return null
        if (ops.length() == 0 || ops.length() > 24) return null
        val summary = action.optString("summary", "").trim().ifBlank { "AI 建议调整训练安排" }.take(200)
        val reason = action.optString("reason", "").trim().take(300)
        val now = LocalDateTime.now().toString()
        val work = JSONObject(state.toString()).also { it.remove("_rev") }
        val plans = work.optJSONObject("dayPlans") ?: JSONObject().also { work.put("dayPlans", it) }
        val weekEdits = work.optJSONObject("weekEdits") ?: JSONObject().also { work.put("weekEdits", it) }
        val coach = work.optJSONObject("coach") ?: JSONObject().also { work.put("coach", it) }

        val dayDates = LinkedHashSet<String>()
        val weekDates = LinkedHashSet<String>()
        val appliedWeekEdits = JSONObject()
        var modelCode: String? = null
        var modelName: String? = null

        fun putDay(iso: String, day: PlanDay) {
            if (!profile.canSchedule(iso)) return
            dayDates += iso
            if (CoachPlanCodec.lockedDay(state, iso)) return
            plans.put(iso, CoachPlanCodec.encodeDay(day).put("origin", "ai").put("updatedAt", now))
        }

        for (i in 0 until ops.length()) {
            val op = ops.optJSONObject(i) ?: continue
            when (op.optString("op", "").lowercase()) {
                "set_plan" -> {
                    val iso = op.optString("date", "").trim()
                    val plan = op.optJSONObject("plan") ?: continue
                    val day = CoachPlanCodec.day(iso, plan) ?: continue
                    putDay(iso, day)
                }
                "set_preset" -> {
                    val iso = op.optString("date", "").trim()
                    val type = op.optString("type", "").trim()
                    val day = if (type == "rest") {
                        if (profile.canSchedule(iso)) PlanDay(iso, dowOf(iso), "全休", "rest",
                            listOf(PlanItem("rest", "全休", "全休")), listOf(PlanItem("rest", "全休", "全休")), origin = "user")
                        else null
                    } else PlanEngine.presetDay(profile, template, type, iso)
                    if (day != null) putDay(iso, day)
                }
                "week_edit", "recovery_week" -> {
                    val raw = op.optString("weekStart", "").trim()
                    val d = runCatching { LocalDate.parse(raw) }.getOrNull() ?: continue
                    val monday = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString()
                    val old = weekEdits.optJSONObject(monday)
                    val row = copyObj(old)
                    if (op.has("longDay")) row.put("longDay", op.optInt("longDay"))
                    if (op.has("qualityDay")) row.put("qualityDay", op.optInt("qualityDay"))
                    val scale = when {
                        op.optString("op").equals("recovery_week", true) -> op.optDouble("scale", 0.7)
                        op.has("scale") -> op.optDouble("scale", old?.optDouble("scale", 1.0) ?: 1.0)
                        else -> old?.optDouble("scale", 1.0) ?: 1.0
                    }
                    row.put("scale", scale.coerceIn(0.3, 1.3))
                    weekEdits.put(monday, row)
                    appliedWeekEdits.put(monday, JSONObject(row.toString()))
                    weekDates += monday
                }
                "model" -> {
                    val code = op.optString("code", "").trim()
                    if (CoachKnowledge.presets.any { it.code == code }) {
                        modelCode = code
                        modelName = CoachKnowledge.modelName(code)
                        coach.put("model", code).put("modelName", modelName).put("modelReason", reason).put("modelUpdatedAt", now)
                    }
                }
            }
        }

        // 模型变化会影响后续课表：对比未来 14 天，最多展示 14 天差异。
        if (modelCode != null) {
            val today = LocalDate.now()
            for (i in 0 until 14) {
                val iso = today.plusDays(i.toLong()).toString()
                if (profile.canSchedule(iso)) dayDates += iso
            }
        }
        val affected = LinkedHashSet<String>()
        affected += dayDates
        weekDates.forEach { monday ->
            val d = runCatching { LocalDate.parse(monday) }.getOrNull()
            if (d != null) for (i in 0 until 7) affected += d.plusDays(i.toLong()).toString()
        }
        if (affected.isEmpty()) return null

        val beforeWeeks = PlanEngine.generateWeeks(profile, template, state)
        val afterWeeks = PlanEngine.generateWeeks(profile, template, work)
        val diff = JSONArray()
        val applyDays = JSONArray()
        var first = ""
        for (iso in affected.sorted()) {
            if (!profile.canSchedule(iso)) continue
            val before = beforeWeeks.dayForDate(iso)
            val after = afterWeeks.dayForDate(iso)
            val bt = dayTitles(before)
            val at = dayTitles(after)
            val locked = CoachPlanCodec.lockedDay(state, iso)
            if (bt == at && modelCode == null && !locked) continue
            diff.put(JSONObject()
                .put("date", iso)
                .put("before", titlesJson(bt))
                .put("after", titlesJson(at))
                .put("changed", bt != at)
                .put("locked", locked))
            if (first.isEmpty()) first = iso
            if (iso in dayDates && after != null && !locked && bt != at) {
                applyDays.put(CoachPlanCodec.encodeDay(after).put("origin", "ai").put("updatedAt", now))
            }
            if (diff.length() >= 21) break
        }
        val hasWeek = appliedWeekEdits.length() > 0
        if (diff.length() == 0 && !hasWeek && modelCode == null) return null

        val apply = JSONObject()
            .put("days", applyDays)
            .put("weekEdits", appliedWeekEdits)
            .put("modelCode", modelCode ?: "")
            .put("modelName", modelName ?: "")
            .put("modelReason", if (modelCode != null) reason else "")
        return JSONObject()
            .put("at", now)
            .put("source", "action")
            .put("summary", summary)
            .put("reason", reason)
            .put("first", first)
            .put("days", applyDays)
            .put("diff", diff)
            .put("apply", apply)
            .put("modelCode", modelCode ?: "")
            .put("modelName", modelName ?: "")
            .put("modelReason", if (modelCode != null) reason else "")
    }

    private fun snapshot(state: JSONObject, label: String): JSONObject {
        val coach = state.optJSONObject("coach") ?: JSONObject()
        return JSONObject()
            .put("at", LocalDateTime.now().toString())
            .put("label", label.take(80))
            .put("dayPlans", copyObj(state.optJSONObject("dayPlans")))
            .put("weekEdits", copyObj(state.optJSONObject("weekEdits")))
            .put("coach", JSONObject()
                .put("model", coach.optString("model", ""))
                .put("modelName", coach.optString("modelName", ""))
                .put("modelReason", coach.optString("modelReason", "")))
    }

    private fun pushHistory(state: JSONObject, snap: JSONObject) {
        val arr = state.optJSONArray("coachActionHistory") ?: JSONArray().also { state.put("coachActionHistory", it) }
        arr.put(snap)
        while (arr.length() > MAX_HISTORY) arr.remove(0)
    }

    fun history(state: JSONObject): List<JSONObject> {
        val arr = state.optJSONArray("coachActionHistory") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.reversed()
    }

    /** 应用待确认提案；兼容旧的 dayPlanSuggestions 结构。 */
    fun applyPending(state: JSONObject, profile: Profile): String {
        val suggestion = state.optJSONObject("dayPlanSuggestions")?.takeIf { it.length() > 0 }
            ?: return "没有待应用的 AI 建议"
        val label = suggestion.optString("summary", "AI 训练调整")
        val snap = snapshot(state, label)
        val apply = suggestion.optJSONObject("apply")
        if (apply == null) {
            val msg = CoachPlanCodec.applySuggestion(state, profile)
            if (!msg.startsWith("没有")) pushHistory(state, snap)
            return msg
        }
        val now = LocalDateTime.now().toString()
        var applied = 0
        var skipped = 0
        val plans = state.optJSONObject("dayPlans") ?: JSONObject().also { state.put("dayPlans", it) }
        val days = apply.optJSONArray("days") ?: JSONArray()
        for (i in 0 until days.length()) {
            val row = days.optJSONObject(i) ?: continue
            val iso = row.optString("date", "")
            if (iso.isEmpty() || !profile.canSchedule(iso) || CoachPlanCodec.lockedDay(state, iso)) { skipped++; continue }
            plans.put(iso, JSONObject(row.toString()).put("origin", "ai").put("updatedAt", now))
            applied++
        }
        val weekEdits = apply.optJSONObject("weekEdits")
        var changedWeeks = 0
        if (weekEdits != null && weekEdits.length() > 0) {
            val target = state.optJSONObject("weekEdits") ?: JSONObject().also { state.put("weekEdits", it) }
            val keys = weekEdits.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val row = weekEdits.optJSONObject(k) ?: continue
                target.put(k, JSONObject(row.toString()))
                changedWeeks++
            }
        }
        val code = apply.optString("modelCode", "")
        if (code.isNotBlank() && CoachKnowledge.presets.any { it.code == code }) {
            val coach = state.optJSONObject("coach") ?: JSONObject().also { state.put("coach", it) }
            coach.put("model", code)
            coach.put("modelName", CoachKnowledge.modelName(code))
            val r = apply.optString("modelReason", "")
            if (r.isNotBlank()) coach.put("modelReason", r)
            coach.put("modelUpdatedAt", now)
        }
        val changed = applied > 0 || changedWeeks > 0 || code.isNotBlank()
        if (changed) pushHistory(state, snap)
        state.remove("dayPlanSuggestions")
        return when {
            !changed -> "没有可应用的变更"
            applied > 0 && skipped > 0 -> "已应用 $applied 天，跳过 $skipped 天（已完成或已锁定）"
            applied > 0 -> "已应用 $applied 天训练调整"
            changedWeeks > 0 -> "已应用本周训练调整"
            else -> "已更新训练模型"
        }
    }

    fun undoLast(state: JSONObject): String {
        val arr = state.optJSONArray("coachActionHistory") ?: return "没有可撤回的变更"
        if (arr.length() == 0) return "没有可撤回的变更"
        val last = arr.optJSONObject(arr.length() - 1) ?: return "没有可撤回的变更"
        state.put("dayPlans", copyObj(last.optJSONObject("dayPlans")))
        state.put("weekEdits", copyObj(last.optJSONObject("weekEdits")))
        val coach = state.optJSONObject("coach") ?: JSONObject().also { state.put("coach", it) }
        val old = last.optJSONObject("coach") ?: JSONObject()
        if (old.optString("model", "").isNotBlank()) coach.put("model", old.optString("model"))
        if (old.optString("modelName", "").isNotBlank()) coach.put("modelName", old.optString("modelName"))
        if (old.has("modelReason")) coach.put("modelReason", old.optString("modelReason"))
        arr.remove(arr.length() - 1)
        return "已撤回上次课表变更"
    }
}
