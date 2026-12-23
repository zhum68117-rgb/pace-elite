package com.pace.elite

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDateTime

/** Asks the configured AI coach to judge whether the linked activity completed the planned session. */
internal suspend fun reviewLinkedActivity(
    store: PaceStore, profile: Profile, template: TemplatePlan, iso: String, activityId: String
): String {
    val data = store.data
    val ai = data.optJSONObject("ai") ?: JSONObject()
    val key = store.aiKey()
    if (key.isBlank()) return "请先在「AI 教练配置」填写 API Key"
    val base = ai.optString("baseUrl", "").trim().trimEnd('/')
    if (base.isEmpty()) return "请先在「AI 教练配置」填写 API 地址"
    val model = ai.optString("model", "deepseek-chat").trim()
    val prompt = CoachKnowledge.completionPrompt(data, profile, template, iso, activityId)
    val parsed = withContext(Dispatchers.IO) {
        val url = "$base/chat/completions"
        CoachKnowledge.requestCompletion(prompt) {
            GarminService.postChatPublic(url, key, model, CoachKnowledge.chatSystemPrompt(), it)
        }
    } ?: return "AI 回复无法解析，请重试"
    store.putDayReview(iso, parsed.put("activityId", activityId).put("at", LocalDateTime.now().toString()))
    return "AI 评判：${parsed.optString("verdict")}"
}
