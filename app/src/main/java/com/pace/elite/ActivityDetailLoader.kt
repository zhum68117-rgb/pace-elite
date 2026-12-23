package com.pace.elite

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal data class ActivityDetailState(
    val detail: JSONObject,
    val loading: Boolean = false,
    val notice: String = "",
    val failed: Boolean = false
)

private val detailSections = listOf("samples", "route", "splits", "exerciseSets", "hrZones", "heartRateZones")
private val activityIdPattern = Regex("[0-9A-Za-z_-]+")
private const val FRESH_MS = 6 * 60 * 60 * 1000L
private const val PARTIAL_MS = 10 * 60 * 1000L

private fun JSONObject.hasRows(key: String) = (optJSONArray(key)?.length() ?: 0) > 0
private fun JSONObject.summary() = optJSONObject("activity") ?: this

// Legacy entries have no unit marker. Convert a private copy once, off the UI thread.
private fun JSONObject.withStepCadence(): JSONObject {
    if (optBoolean("_runSpm") || !GarminService.isRun(summary())) return this
    return JSONObject(toString()).also { GarminService.normalizeRunCadence(it) }
}

// The list and detail endpoints expose different summary fields. Avoid changing
// either input: Compose uses each published detail object as an immutable snapshot.
private fun combineDetail(previous: JSONObject, update: JSONObject): JSONObject {
    val merged = JSONObject()
    val activity = JSONObject()
    for (source in listOf(previous, update)) {
        val summary = source.summary()
        for (key in summary.keys()) {
            if (key in detailSections || key == "_runSpm" || summary.isNull(key)) continue
            val value = summary.opt(key)
            if (activity.has(key) && (value == "" || value == "unknown")) continue
            activity.put(key, value)
        }
        for (key in detailSections) if (source.hasRows(key)) merged.put(key, source.optJSONArray(key))
        for (key in listOf("metrics", "fit", "avgCadence", "_cachedAt", "_partial", "_runSpm", "_local")) {
            if (!source.isNull(key)) merged.put(key, source.opt(key))
        }
    }
    return merged.put("activity", activity)
}

/**
 * Read and serialize the potentially large detail off the main thread. Publish
 * local data before any HTTP request. Cancellation must not update a later page.
 */
internal class ActivityDetailLoader(
    private val read: (String) -> JSONObject?,
    private val fetch: (String) -> JSONObject,
    private val save: (String, JSONObject) -> Unit,
    private val now: () -> Long = System::currentTimeMillis
) {
    suspend fun load(
        summary: JSONObject,
        connected: Boolean,
        force: Boolean,
        publish: (ActivityDetailState) -> Unit
    ) {
        val id = summary.summary().optString("id", "")
        if (!id.matches(activityIdPattern) || id == "null") {
            val local = withContext(Dispatchers.IO) { summary.withStepCadence() }
            publish(ActivityDetailState(local, notice = "缺少有效的活动编号，仅显示本机记录。"))
            return
        }
        val local = withContext(Dispatchers.IO) {
            val cached = read(id)?.takeIf { it.summary().optString("id", "") == id }
            when {
                cached == null -> summary.withStepCadence()
                cached.optBoolean("_runSpm") -> combineDetail(cached, summary.withStepCadence())
                else -> combineDetail(cached, summary).withStepCadence()
            }
        }
        val hasDetail = detailSections.any { local.hasRows(it) }
        val partial = local.optBoolean("_partial", false)
        val localOnly = local.optBoolean("_local", false) || summary.optBoolean("imported", false)
        val cachedAt = local.optLong("_cachedAt", 0L)
        val maxAge = if (partial || !hasDetail) PARTIAL_MS else FRESH_MS
        val fresh = cachedAt > 0 && now() - cachedAt in 0L until maxAge
        if (!connected || localOnly || (!force && fresh)) {
            val notice = when {
                localOnly -> ""
                !connected -> "未连接佳明，当前显示本机记录。"
                partial -> "部分明细来自上次缓存。"
                else -> ""
            }
            publish(ActivityDetailState(local, notice = notice))
            return
        }
        publish(ActivityDetailState(local, loading = true, notice = if (hasDetail) "正在更新本机记录…" else ""))
        val result = try {
            withContext(Dispatchers.IO) {
                val network = fetch(id)
                ensureActive()
                check(network.optJSONObject("activity")?.optString("id", "") == id)
                val retained = detailSections.any { local.hasRows(it) && !network.hasRows(it) }
                val merged = combineDetail(local, network).withStepCadence()
                    .put("_cachedAt", now())
                    .put("_partial", retained)
                ensureActive()
                save(id, merged)
                ActivityDetailState(merged, notice = if (retained) "部分明细未返回，已沿用本机记录。" else "")
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            ActivityDetailState(local, notice = if (hasDetail) "更新失败，已保留本机明细。" else "暂时无法加载明细，已保留活动摘要。", failed = true)
        }
        publish(result)
    }
}
