package com.pace.elite

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime

/** A model response is accepted as a whole. Only data projected from validated PlanDay objects is persisted. */
internal object CoachPlanCodec {
    private val cardio = setOf("elliptical", "running", "test")
    private val zones = setOf("warm", "e1", "e2", "z3", "z4", "z5", "rec", "walk", "run")
    private val dose = Regex("""^(\d{1,2})\s*(?:组\s*[×xX*]?|[×xX*])\s*(\d{1,3})(?!\d)""")
    private fun JSONObject.text(name: String, limit: Int) =
        (opt(name) as? String)?.trim()?.takeIf { it.isNotEmpty() && it.length <= limit }

    private fun setting(s: JSONObject, key: String, default: String, max: Int): String? {
        if (s.isNull(key)) return default
        val value = s.optString(key).trim()
        if (value in setOf("", "–", "-", "—")) return default
        if (!Regex("""\d{1,3}(?:[-–~至]\d{1,3})?""").matches(value)) return null
        return value.takeIf { Regex("""\d+""").findAll(it).all { match -> match.value.toInt() <= max } }
    }

    fun item(o: JSONObject): PlanItem? {
        val type = o.text("type", 16) ?: return null
        val segs = o.optJSONArray("segs") ?: if (o.isNull("segs")) JSONArray() else return null
        val list = o.optJSONArray("list") ?: if (o.isNull("list")) JSONArray() else return null
        if (type == "rest") return if (segs.length() == 0 && list.length() == 0)
            PlanItem("rest", "全休", "全休", note = "今天不安排训练。") else null
        val title = o.text("title", 60) ?: return null
        val short = o.text("short", 16) ?: title.take(16)
        val note = o.text("note", 180).orEmpty()
        if (type in cardio) {
            if (segs.length() !in 1..32 || list.length() != 0) return null
            val parsed = (0 until segs.length()).map { index ->
                val s = segs.optJSONObject(index) ?: return null
                val minutes = (s.opt("min") as? Number)?.toDouble() ?: return null
                if (minutes !in 1.0..120.0 || minutes % 1 != 0.0) return null
                val zone = s.text("zone", 8)?.takeIf { it in zones } ?: return null
                if (type == "elliptical" && zone in setOf("walk", "run")) return null
                val running = type != "elliptical"
                Seg(s.text("label", 32) ?: return null, minutes.toInt(),
                    if (running) "–" else setting(s, "res", "1", 30) ?: return null,
                    if (running) "–" else setting(s, "inc", "4", 30) ?: return null,
                    setting(s, "rpm", if (running) "–" else "80", if (running) 220 else 120) ?: return null,
                    zone)
            }
            return PlanItem(type, short, title, segs = parsed, note = note)
        }
        if (type !in setOf("rehab", "strength") || list.length() !in 1..8 || segs.length() != 0) return null
        var totalSets = 0
        val exercises = (0 until list.length()).map { index ->
            val exercise = list.optJSONObject(index) ?: return null
            val detail = exercise.text("detail", 80) ?: return null
            val prescription = dose.find(detail) ?: return null
            val sets = prescription.groupValues[1].toInt()
            val amount = prescription.groupValues[2].toInt()
            val maxAmount = if (Regex("""^\s*(秒|s)""").containsMatchIn(detail.substring(prescription.range.last + 1))) 90 else 30
            if (sets !in 1..6 || amount !in 1..maxAmount) return null
            totalSets += sets
            StrengthItem(exercise.text("name", 40) ?: return null, detail)
        }
        if (totalSets > if (type == "rehab") 15 else 24) return null
        return PlanItem(type, short, title, list = exercises, note = note)
    }

    fun day(iso: String, o: JSONObject): PlanDay? {
        if (o.text("date", 10) != iso || runCatching { LocalDate.parse(iso) }.isFailure) return null
        val arr = o.optJSONArray("items") ?: return null
        if (arr.length() !in 1..3) return null
        val items = (0 until arr.length()).map { item(arr.optJSONObject(it) ?: return null) ?: return null }
        if (items.any { it.type == "rest" } && items.size != 1) return null
        if (items.count { it.list.isNotEmpty() } > 1 || items.count { it.segs.isNotEmpty() } > 1) return null
        val all = items.flatMap { it.segs }
        if (all.sumOf { it.min } > 150 || all.filter { it.zone in setOf("z3", "z4", "z5") }.sumOf { it.min } > 40 ||
            all.filter { it.zone == "z5" }.sumOf { it.min } > 10) return null
        val tone = o.text("tone", 8)?.takeIf { it in setOf("low", "hard", "rest", "test") } ?: return null
        val role = o.text("role", 32) ?: return null
        val reason = o.text("reason", 180).orEmpty()
        val day = PlanDay(iso, dowOf(iso), role, tone, items, items, dynDetail = reason)
        return when {
            items.first().type == "rest" -> day.copy(role = "全休", tone = "rest")
            TrainingSafety.isQuality(day) -> day.copy(tone = if (items.any { it.type == "test" }) "test" else "hard")
            else -> day
        }
    }

    private fun encode(day: PlanDay): JSONObject = JSONObject().apply {
        put("date", day.iso)
        put("source", "ai")
        put("schemaVersion", 1)
        put("role", day.role)
        put("tone", day.tone)
        put("reason", day.dynDetail.take(180))
        put("items", JSONArray().apply {
            for (item in day.items) put(JSONObject().apply {
                put("type", item.type)
                put("title", item.title)
                put("short", item.short)
                put("note", item.note)
                put("segs", JSONArray().apply {
                    for (s in item.segs) put(JSONObject().put("label", s.label).put("min", s.min)
                        .put("res", s.res).put("inc", s.inc).put("rpm", s.rpm).put("zone", s.zone))
                })
                put("list", JSONArray().apply {
                    for (e in item.list) put(JSONObject().put("name", e.name).put("detail", e.detail))
                })
            })
        })
    }

    data class Response(val model: String?, val reason: String, val summary: String, val days: List<PlanDay>)

    fun decode(text: String, iso: String, initialize: Boolean, expectedDays: Int = if (initialize) 7 else 1): Response? {
        if (text.length > 65536) return null
        val root = CoachKnowledge.extractJson(text) ?: return null
        val code = if (initialize) root.text("modelCode", 40)?.takeIf { id -> CoachKnowledge.presets.any { it.code == id } }
            ?: return null else null
        val summary = root.text("summary", 400) ?: return null
        val reason = root.text("reason", 600) ?: return null
        val days = if (initialize) root.optJSONArray("days") ?: return null
            else JSONArray().put(root.optJSONObject("day") ?: return null)
        if (expectedDays !in 1..7 || (!initialize && expectedDays != 1) || days.length() != expectedDays) return null
        val start = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return null
        val parsed = (0 until days.length()).map {
            day(start.plusDays(it.toLong()).toString(), days.optJSONObject(it) ?: return null) ?: return null
        }
        return Response(code, reason, summary, parsed)
    }

    /** The caller passes a private copy to ensure incomplete updates are never published. */
    fun install(state: JSONObject, p: Profile, template: TemplatePlan, response: Response): String {
        val first = response.days.firstOrNull()?.iso ?: return "没有可用的课表。"
        if (response.days.any { !p.canSchedule(it.iso) } || !p.canSchedule(LocalDate.now().toString()))
            return "课表超出本期训练日期，未采用此次调整。"
        val coach = state.optJSONObject("coach") ?: JSONObject().also { state.put("coach", it) }
        val plans = coach.optJSONObject("dayPlans") ?: JSONObject().also { coach.put("dayPlans", it) }
        val now = LocalDateTime.now().toString()
        val rehab = TrainingSafety.inRehab(p)
        val selected = when {
            rehab -> "rehab_return"
            response.model == "rehab_return" -> CoachKnowledge.activeModel(p, state)
            else -> response.model
        }
        if (selected != null) {
            coach.put("model", selected).put("modelName", CoachKnowledge.modelName(selected))
            if (response.model != null) {
                coach.put("modelReason", when {
                    selected == "rehab_return" -> "按当前伤情使用低冲击康复模型。"
                    response.model == "rehab_return" -> "当前非伤病康复期，使用常规训练模型。"
                    else -> response.reason
                })
                coach.put("modelUpdatedAt", now)
                coach.put("modelSource", "ai")
            }
        }
        fun locked(iso: String) = state.manualOverride(iso).isNotBlank() ||
            state.optJSONObject("done")?.optBoolean(iso, false) == true
        val editable = response.days.filterNot { locked(it.iso) }
        for (day in editable) plans.put(day.iso, encode(day))
        // Use the same calendar pass as rendering, including neighboring manual days and deload weeks.
        val weeks = PlanEngine.generateWeeks(p, template, state)
        val calendar = response.days.mapNotNull { weeks.dayForDate(it.iso) }.associateBy { it.iso }
        for (day in editable) {
            val safe = calendar[day.iso]
            if (safe == null) plans.remove(day.iso) else plans.put(day.iso, encode(safe))
        }
        val today = calendar[first]
        val summary = when {
            locked(first) -> "今天已完成或有手动安排，原课表已保留。"
            today == null -> "今天不在当前周期内，未修改当天课表。"
            today.dynStatus in setOf("red", "amber") -> today.dynDetail
            today.items != response.days.first().items || today.items.all { it.type == "rest" } -> "今日安排为${today.items.joinToString(" + ") { it.short }}。"
            else -> response.summary
        }
        val count = editable.count { calendar.containsKey(it.iso) }
        val msg = if (response.model != null) "已初始化训练模型，更新 $count 天课表"
            else if (count == 0) summary else "今日课表已更新为${today?.items?.joinToString(" + ") { it.short }}"
        coach.put("lastAdjustAt", now).put("lastSummary", summary)
        state.put("aiSummary", summary)
        val log = state.optJSONArray("aiLog") ?: JSONArray().also { state.put("aiLog", it) }
        log.put(JSONObject().put("role", "coach").put("text", "$first $msg。$summary"))
        while (log.length() > 40) log.remove(0)
        return msg
    }
}
