package com.pace.elite

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 教练信念账本：每次回答后由模型输出一个隐藏的 ```memory {...}``` 块（程序解析，不进正文），
 * 记录它当前相信什么、被什么支持/反驳、置信度多少；下一次对话作为上下文注入，可被证据改写但不可无视。
 * 纯本地、确定性，不依赖网络。
 */
internal object CoachMemory {
    const val MAX = 40
    const val INJECT = 15

    private val blockRe = Regex("```memory\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)

    val rules: String = """
【信念账本】回答的最后追加一个隐藏记忆块（程序会解析，不显示给用户），用三个反引号包裹 memory：
```memory
{"ops":[{"op":"add","claim":"一句话可验证的训练判断","basis":"PMID:12345678 或 本地知识","confidence":60},{"op":"support","id":"B1"},{"op":"refute","id":"B1"},{"op":"update","id":"B1","confidence":45}]}
```
- 每轮最多 3 个 op；claim 不超过 60 字；confidence 为 0–100。
- 已有相关信念时用 support（被本次证据支持）/ refute（被本次证据反驳）/ update（修正置信度），不要重复 add。
- 只记录会长期影响你后续建议的训练信念；不记录一次性事实。
""".trimIndent()

    /** 把回答里的 memory 块拆出来：返回（干净正文, ops）。没有块时 ops 为 null。 */
    fun split(raw: String): Pair<String, JSONArray?> {
        val m = blockRe.find(raw) ?: return raw.trim() to null
        val body = m.groupValues[1].trim()
        val clean = raw.replaceRange(m.range, "").replace(Regex("\\n{3,}"), "\n\n").trim()
        val ops = runCatching { JSONObject(body).optJSONArray("ops") }.getOrNull()
        return clean to ops
    }

    /** 只要正文（剥掉隐藏 memory 块）。 */
    fun strip(raw: String): String = split(raw).first

    private fun arr(state: JSONObject): JSONArray =
        state.optJSONArray("beliefs") ?: JSONArray().also { state.put("beliefs", it) }

    fun list(state: JSONObject): List<JSONObject> {
        val a = state.optJSONArray("beliefs") ?: return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
    }

    private fun today(): String = LocalDate.now().toString()

    private fun nextId(a: JSONArray): String {
        var max = 0
        for (i in 0 until a.length()) {
            val id = a.optJSONObject(i)?.optString("id", "") ?: continue
            if (id.startsWith("B")) id.drop(1).toIntOrNull()?.let { if (it > max) max = it }
        }
        return "B${max + 1}"
    }

    private fun find(a: JSONArray, id: String): JSONObject? {
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            if (o.optString("id", "") == id) return o
        }
        return null
    }

    private fun clampConfidence(v: Int): Int = v.coerceIn(0, 95)

    /**
     * 应用模型返回的 ops。返回成功应用的条数。
     * 支持 op: add / support / refute / update。
     */
    fun apply(state: JSONObject, ops: JSONArray?, date: String = today()): Int {
        ops ?: return 0
        val a = arr(state)
        var applied = 0
        for (i in 0 until ops.length()) {
            val o = ops.optJSONObject(i) ?: continue
            when (o.optString("op", "").lowercase()) {
                "add" -> {
                    val claim = o.optString("claim", "").trim().take(120)
                    if (claim.isEmpty()) continue
                    val existing = (0 until a.length()).mapNotNull { a.optJSONObject(it) }
                        .firstOrNull { it.optString("claim", "") == claim }
                    if (existing != null) {
                        existing.put("hits", existing.optInt("hits", 0) + 1).put("lastChecked", date)
                        applied++
                    } else {
                        a.put(JSONObject()
                            .put("id", nextId(a))
                            .put("claim", claim)
                            .put("basis", o.optString("basis", "").trim().take(160))
                            .put("confidence", clampConfidence(o.optInt("confidence", 55)))
                            .put("hits", 0).put("misses", 0)
                            .put("createdAt", date).put("lastChecked", date)
                            .put("status", "active"))
                        applied++
                    }
                }
                "support", "refute", "update" -> {
                    val target = find(a, o.optString("id", "").trim()) ?: continue
                    if (target.optString("status", "active") == "retired") continue
                    when (o.optString("op", "").lowercase()) {
                        "support" -> {
                            target.put("hits", target.optInt("hits", 0) + 1)
                            target.put("confidence", clampConfidence(target.optInt("confidence", 55) + 5))
                        }
                        "refute" -> {
                            val misses = target.optInt("misses", 0) + 1
                            target.put("misses", misses)
                            target.put("confidence", clampConfidence(target.optInt("confidence", 55) - 10))
                            if (misses >= 2) target.put("status", "retired")
                        }
                        "update" -> if (o.has("confidence")) {
                            target.put("confidence", clampConfidence(o.optInt("confidence", target.optInt("confidence", 55))))
                        }
                    }
                    target.put("lastChecked", date)
                    applied++
                }
            }
        }
        prune(a)
        return applied
    }

    /** 超过 56 天未验证：置信度 −10，并把检查日推到今天，避免每次对话都叠加衰减。 */
    fun decay(state: JSONObject, date: String = today()): Int {
        val a = state.optJSONArray("beliefs") ?: return 0
        val now = runCatching { LocalDate.parse(date) }.getOrNull() ?: return 0
        var changed = 0
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            if (o.optString("status", "active") != "active") continue
            val last = runCatching { LocalDate.parse(o.optString("lastChecked", "").take(10)) }.getOrNull() ?: continue
            if (ChronoUnit.DAYS.between(last, now) >= 56) {
                val conf = clampConfidence(o.optInt("confidence", 55) - 10)
                o.put("confidence", conf)
                o.put("lastChecked", date)
                if (conf <= 10) o.put("status", "retired")
                changed++
            }
        }
        prune(a)
        return changed
    }

    /** 上限 40：先淘汰 retired，再淘汰置信度最低、最久未验证的。 */
    private fun prune(a: JSONArray) {
        while (a.length() > MAX) {
            var dropIdx = -1
            var dropRank = Int.MAX_VALUE
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val retired = if (o.optString("status", "active") == "retired") 0 else 1
                val conf = o.optInt("confidence", 55)
                val rank = retired * 1000 + conf
                if (rank < dropRank) { dropRank = rank; dropIdx = i }
            }
            if (dropIdx < 0) break
            a.remove(dropIdx)
        }
    }

    /** 手动删除一条信念（用户在 AI 配置页里可以纠正/忘记）。 */
    fun remove(state: JSONObject, id: String): Boolean {
        val a = state.optJSONArray("beliefs") ?: return false
        for (i in 0 until a.length()) {
            if (a.optJSONObject(i)?.optString("id", "") == id) {
                a.remove(i)
                return true
            }
        }
        return false
    }

    /** 清空全部信念。 */
    fun clear(state: JSONObject) {
        state.put("beliefs", JSONArray())
    }

    /** 下一次对话注入的 active 信念（按置信度前 15 条）。无内容返回空串。 */
    fun block(state: JSONObject, limit: Int = INJECT): String {
        val rows = list(state)
            .filter { it.optString("status", "active") == "active" }
            .sortedByDescending { it.optInt("confidence", 0) }
            .take(limit)
        if (rows.isEmpty()) return ""
        val sb = StringBuilder("【教练信念账本｜你的长期判断，可被新证据改写但不可无视】\n")
        for (b in rows) {
            val basis = b.optString("basis", "").trim()
            sb.appendLine("- [${b.optString("id", "")}|置信 ${b.optInt("confidence", 0)}|支持 ${b.optInt("hits", 0)}/反驳 ${b.optInt("misses", 0)}] ${b.optString("claim", "")}" +
                if (basis.isNotBlank()) "（依据：$basis）" else "")
        }
        return sb.toString().trimEnd()
    }
}
