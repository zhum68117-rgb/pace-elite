package com.pace.elite

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * 长期教练记忆（区别于信念账本）：
 * 记录用户长期有效的伤病、偏好、可训练日、对课表的反应、失败原因与目标。
 * 自动从对话提取，也可在“教练记忆”页手动增删改。
 */
internal object CoachLongMemory {
    const val MAX = 60
    private val blockRe = Regex("```longmem\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)

    val kinds: List<Pair<String, String>> = listOf(
        "injury" to "伤病",
        "preference" to "偏好",
        "schedule" to "日程",
        "response" to "课表反应",
        "failure" to "失败原因",
        "goal" to "目标"
    )

    fun kindLabel(kind: String): String = kinds.firstOrNull { it.first == kind }?.second ?: "其他"

    val rules: String = """
【长期教练记忆】当本轮对话出现会长期影响后续训练的信息（伤病、偏好、可训练日、对课表反应、失败原因、长期目标），在回答末尾追加隐藏块（程序解析，不显示给用户）：
```longmem
{"ops":[{"op":"add","kind":"injury|preference|schedule|response|failure|goal","text":"简洁事实，不超过80字","confidence":80},{"op":"update","id":"M1","text":"修正后的事实","confidence":85},{"op":"delete","id":"M1"}]}
```
- 只记录长期有效、用户明确表达或多次出现的信息；不记录一次性事实或猜测。
- 每轮最多 3 个 op；没有值得长期记忆的信息时不要输出这个块。
""".trimIndent()

    fun split(raw: String): Pair<String, JSONArray?> {
        val m = blockRe.find(raw) ?: return raw.trim() to null
        val body = m.groupValues[1].trim()
        val clean = raw.replaceRange(m.range, "").replace(Regex("\\n{3,}"), "\n\n").trim()
        val ops = runCatching { JSONObject(body).optJSONArray("ops") }.getOrNull()
        return clean to ops
    }

    private fun arr(state: JSONObject): JSONArray =
        state.optJSONArray("coachMemories") ?: JSONArray().also { state.put("coachMemories", it) }

    fun list(state: JSONObject): List<JSONObject> {
        val a = state.optJSONArray("coachMemories") ?: return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
            .filter { it.optString("status", "active") != "deleted" }
    }

    fun activeSummary(state: JSONObject): String {
        val rows = list(state).filter { it.optString("status", "active") == "active" }
            .sortedByDescending { it.optInt("confidence", 60) }.take(12)
        if (rows.isEmpty()) return ""
        return rows.joinToString("\n") { "- [${kindLabel(it.optString("kind"))}] ${it.optString("text")}" }
    }

    private fun nextId(a: JSONArray): String {
        var max = 0
        for (i in 0 until a.length()) {
            val id = a.optJSONObject(i)?.optString("id", "") ?: continue
            if (id.startsWith("M")) id.drop(1).toIntOrNull()?.let { if (it > max) max = it }
        }
        return "M${max + 1}"
    }

    fun upsert(
        state: JSONObject,
        id: String?,
        kind: String,
        text: String,
        confidence: Int,
        source: String = "manual",
        date: String = LocalDate.now().toString()
    ): String? {
        val cleanKind = kind.takeIf { k -> kinds.any { it.first == k } } ?: "preference"
        val cleanText = text.trim().take(120)
        if (cleanText.isEmpty()) return null
        val a = arr(state)
        val nowRow = JSONObject()
            .put("kind", cleanKind)
            .put("text", cleanText)
            .put("confidence", confidence.coerceIn(0, 100))
            .put("source", source)
            .put("status", "active")
            .put("updatedAt", date)
        if (!id.isNullOrBlank()) {
            for (i in 0 until a.length()) {
                val row = a.optJSONObject(i) ?: continue
                if (row.optString("id") == id) {
                    row.put("kind", cleanKind).put("text", cleanText)
                        .put("confidence", confidence.coerceIn(0, 100))
                        .put("source", source).put("status", "active").put("updatedAt", date)
                    return id
                }
            }
        }
        val existing = (0 until a.length()).mapNotNull { a.optJSONObject(it) }
            .firstOrNull { it.optString("status", "active") == "active" && it.optString("text") == cleanText }
        if (existing != null) {
            existing.put("confidence", maxOf(existing.optInt("confidence", 60), confidence.coerceIn(0, 100)))
            existing.put("updatedAt", date)
            return existing.optString("id")
        }
        val newId = nextId(a)
        a.put(nowRow.put("id", newId).put("createdAt", date))
        prune(a)
        return newId
    }

    fun remove(state: JSONObject, id: String): Boolean {
        val a = state.optJSONArray("coachMemories") ?: return false
        for (i in 0 until a.length()) {
            val row = a.optJSONObject(i) ?: continue
            if (row.optString("id") == id) {
                row.put("status", "deleted")
                return true
            }
        }
        return false
    }

    fun apply(state: JSONObject, ops: JSONArray?, date: String = LocalDate.now().toString()): Int {
        ops ?: return 0
        var changed = 0
        for (i in 0 until minOf(ops.length(), 3)) {
            val o = ops.optJSONObject(i) ?: continue
            when (o.optString("op", "").lowercase()) {
                "add" -> {
                    val kind = o.optString("kind", "preference")
                    val text = o.optString("text", "")
                    if (upsert(state, null, kind, text, o.optInt("confidence", 75), "ai", date) != null) changed++
                }
                "update" -> {
                    val id = o.optString("id", "").trim()
                    val old = list(state).firstOrNull { it.optString("id") == id } ?: continue
                    val kind = o.optString("kind", old.optString("kind", "preference"))
                    val text = o.optString("text", old.optString("text", ""))
                    if (upsert(state, id, kind, text, o.optInt("confidence", old.optInt("confidence", 75)), "ai", date) != null) changed++
                }
                "delete" -> if (remove(state, o.optString("id", "").trim())) changed++
            }
        }
        return changed
    }

    private fun prune(a: JSONArray) {
        while (a.length() > MAX) {
            var drop = -1
            var rank = Int.MAX_VALUE
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val deleted = if (o.optString("status", "active") == "deleted") 0 else 1
                val r = deleted * 1000 + o.optInt("confidence", 60)
                if (r < rank) { rank = r; drop = i }
            }
            if (drop < 0) break
            a.remove(drop)
        }
    }
}
