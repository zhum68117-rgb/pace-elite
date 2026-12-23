package com.pace.elite

import org.json.JSONObject

/**
 * 教练对话里的“可应用到今日课表”的隐藏块：
 * 模型在回答末尾追加 ```plan {"summary":"…","day":{…}}```，程序解析后生成待确认建议，
 * 用户点“应用到今日课表”才会真正写入 dayPlans（与 AI 课表调整同一套 dayPlanSuggestions 机制）。
 */
internal object CoachChatPlan {
    private val blockRe = Regex("```plan\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)

    /** 拆出（干净正文, 建议 JSON）。没有块或不是合法 JSON 时返回 null。 */
    fun split(raw: String): Pair<String, JSONObject?> {
        val m = blockRe.find(raw) ?: return raw.trim() to null
        val body = m.groupValues[1].trim()
        val clean = raw.replaceRange(m.range, "").replace(Regex("\\n{3,}"), "\n\n").trim()
        val obj = runCatching { JSONObject(body) }.getOrNull()
        return clean to obj
    }
}
