package com.pace.elite

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Lightweight GitHub Releases updater.
 *
 * The app checks the public release feed in-process and, when a newer build exists, opens the
 * release APK on GitHub in one tap. No account, token or background polling is involved.
 */
internal data class PaceRelease(
    val tag: String,
    val version: String,
    val releaseUrl: String,
    val apkUrl: String?,
    val name: String
)

internal data class PaceUpdateInfo(
    val currentVersion: String,
    val latest: PaceRelease,
    val updateAvailable: Boolean
)

internal object PaceUpdater {
    const val LatestReleaseApi = "https://api.github.com/repos/zhum68117-rgb/pace-elite/releases/latest"
    const val ReleasesPage = "https://github.com/zhum68117-rgb/pace-elite/releases/latest"

    fun normalizeVersion(raw: String): List<Int> {
        val core = raw.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore('+')
        val parts = core.split('.').map { it.toIntOrNull() ?: 0 }
        return List(3) { parts.getOrElse(it) { 0 } }
    }

    fun isNewerVersion(latest: String, current: String): Boolean {
        val a = normalizeVersion(latest)
        val b = normalizeVersion(current)
        for (i in a.indices) {
            if (a[i] != b[i]) return a[i] > b[i]
        }
        return false
    }

    fun parseRelease(json: String): PaceRelease? {
        val obj = JSONObject(json)
        val tag = obj.optString("tag_name").trim().ifBlank { obj.optString("name").trim() }
        val version = tag.removePrefix("v").removePrefix("V")
        val releaseUrl = obj.optString("html_url").trim()
        val assets = obj.optJSONArray("assets")
        val candidates = buildList {
            if (assets != null) for (i in 0 until assets.length()) {
                assets.optJSONObject(i)?.let { add(it) }
            }
        }
        fun isStableApk(name: String): Boolean =
            name.endsWith(".apk", ignoreCase = true) &&
                !name.contains("preview", ignoreCase = true) &&
                !name.contains("debug", ignoreCase = true)

        val asset = candidates.firstOrNull { isStableApk(it.optString("name")) && it.optString("name").startsWith("PaceElite-", ignoreCase = true) }
            ?: candidates.firstOrNull { isStableApk(it.optString("name")) }
        val apkUrl = asset?.optString("browser_download_url")?.trim()?.takeIf { it.isNotEmpty() }
        if (version.isBlank() && releaseUrl.isBlank() && apkUrl == null) return null
        return PaceRelease(
            tag = tag.ifBlank { "v$version" },
            version = version,
            releaseUrl = releaseUrl.ifBlank { ReleasesPage },
            apkUrl = apkUrl,
            name = obj.optString("name").trim()
        )
    }

    suspend fun checkLatest(currentVersion: String, apiUrl: String = LatestReleaseApi): Result<PaceUpdateInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val text = fetch(apiUrl, currentVersion)
                val release = parseRelease(text) ?: throw IOException("发布页格式异常")
                PaceUpdateInfo(
                    currentVersion = currentVersion,
                    latest = release,
                    updateAvailable = isNewerVersion(release.version, currentVersion)
                )
            }
        }

    fun open(context: Context, info: PaceUpdateInfo): Boolean {
        val url = info.latest.apkUrl ?: info.latest.releaseUrl
        if (url.isBlank()) return false
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun fetch(url: String, currentVersion: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", "PaceElite/$currentVersion")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                val msg = when (code) {
                    403, 429 -> "GitHub 请求过于频繁，请稍后重试"
                    404 -> "尚未找到已发布的版本"
                    else -> "检查更新失败（HTTP $code）"
                }
                throw IOException(msg)
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
