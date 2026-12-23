package com.pace.elite

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * 学术文献检索层：只用免费、稳定的公开 API（Europe PMC 主检索，OpenAlex 兜底，
 * PubMed esummary / Crossref 校验），不抓普通网页、不引入任何新依赖。
 *
 * 所有网络调用都通过可注入的 transport（url -> body）完成，单元测试用假 HTTP 夹具离线验证。
 */

/** 一条文献记录。仅保留做证据判断需要的字段。 */
data class LitRecord(
    val title: String,
    val journal: String,
    val year: Int,
    val pmid: String,
    val doi: String,
    val abstract: String,
    val pubTypes: List<String>,
    val isPreprint: Boolean,
    val citedBy: Int,
    val source: String
) {
    val isReview: Boolean get() = pubTypes.any {
        it.contains("review", true) || it.contains("meta-analysis", true) || it.contains("systematic", true)
    }
    val isRct: Boolean get() = pubTypes.any { it.contains("randomized", true) || it.contains("controlled trial", true) }
    val key: String get() = when {
        pmid.isNotBlank() -> "PMID:$pmid"
        doi.isNotBlank() -> "DOI:${doi.lowercase()}"
        else -> "T:" + title.lowercase().take(40)
    }
    val url: String get() = when {
        pmid.isNotBlank() -> "https://pubmed.ncbi.nlm.nih.gov/$pmid/"
        doi.isNotBlank() -> "https://doi.org/$doi"
        else -> ""
    }
}

object WebLit {
    private val QUERY_FIELDS = setOf("TITLE_ABS", "TITLE", "ABSTRACT", "AUTH", "JOURNAL")
    private val OPERATORS = setOf("AND", "OR", "NOT")

    /** 供检索使用的 plain text（去掉字段前缀和引号，给 OpenAlex 兜底）。 */
    fun plainQuery(query: String): String {
        val s = query.replace(Regex("\\b(TITLE_ABS|TITLE|ABSTRACT|AUTH|JOURNAL)\\s*:", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\"([^\"]*)\"")) { " " + Regex("[^\\p{L}\\p{N}]+").replace(it.groupValues[1], " ") + " " }
            .replace(Regex("\\b(AND|OR|NOT)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return s.take(300)
    }

    /**
     * Europe PMC 查询语法白名单校验。
     * 允许：TITLE_ABS:"..." / TITLE:"..." / ABSTRACT:"..." / AUTH:"..." / JOURNAL:"..."、
     * 裸词（字母数字与连字符）、AND / OR / NOT、括号。其余字符一律拒绝，防注入。
     */
    fun validQuery(raw: String): Boolean {
        val s = raw.trim()
        if (s.isEmpty() || s.length > 320) return false
        val tokens = tokenize(s) ?: return false
        if (tokens.isEmpty()) return false
        return parseExpr(tokens, 0, 0) == tokens.size
    }

    private fun tokenize(q: String): List<String>? {
        val out = ArrayList<String>()
        var i = 0
        while (i < q.length) {
            val ch = q[i]
            when {
                ch.isWhitespace() -> i++
                ch == '(' || ch == ')' -> { out += ch.toString(); i++ }
                ch == '"' -> {
                    val end = q.indexOf('"', i + 1)
                    if (end < 0) return null
                    val body = q.substring(i + 1, end)
                    if (!validPhrase(body)) return null
                    out += "\"" + body + "\""
                    i = end + 1
                }
                ch.isLetter() -> {
                    var j = i
                    while (j < q.length && (q[j].isLetterOrDigit() || q[j] == '_')) j++
                    val word = q.substring(i, j)
                    if (j < q.length && q[j] == ':') {
                        if (word !in QUERY_FIELDS) return null
                        if (j + 1 >= q.length || q[j + 1] != '"') return null
                        val end = q.indexOf('"', j + 2)
                        if (end < 0) return null
                        val body = q.substring(j + 2, end)
                        if (!validPhrase(body)) return null
                        out += "$word:\"$body\""
                        i = end + 1
                    } else {
                        out += word
                        i = j
                    }
                }
                ch.isDigit() -> {
                    var j = i
                    while (j < q.length && (q[j].isLetterOrDigit() || q[j] == '-')) j++
                    out += q.substring(i, j)
                    i = j
                }
                else -> return null
            }
        }
        return out
    }

    /** 引号内允许的字符：字母数字（含希腊字母与 ₂ 等下标数字）、空格、- _ + . , ' % / 括号。 */
    private fun validPhrase(body: String): Boolean =
        body.isNotBlank() && body.length <= 120 && body.all { ch ->
            ch.isLetterOrDigit() || ch in " -_+.,'%/()" || ch in "₀₁₂₃₄₅₆₇₈₉²³⁴"
        }

    private fun parseExpr(t: List<String>, start: Int, depth: Int): Int? {
        if (depth > 6) return null
        var i = parseTerm(t, start, depth + 1) ?: return null
        while (i < t.size && (t[i] == "AND" || t[i] == "OR" || t[i] == "NOT")) {
            i = parseTerm(t, i + 1, depth + 1) ?: return null
        }
        return i
    }

    private fun parseTerm(t: List<String>, start: Int, depth: Int): Int? {
        if (start >= t.size) return null
        var i = start
        if (t[i] == "NOT") i++
        if (i >= t.size) return null
        val tok = t[i]
        if (tok == "(") {
            val end = parseExpr(t, i + 1, depth) ?: return null
            if (end >= t.size || t[end] != ")") return null
            return end + 1
        }
        if (tok == ")" || tok in OPERATORS) return null
        return i + 1
    }

    // ───────────────────────── 传输 ─────────────────────────

    /** 429 / 503 做最多 2 次短退避重试（350ms、700ms）；其余错误直接抛出。 */
    fun httpGet(url: String, timeoutMs: Int = 12_000): String {
        var attempt = 0
        while (true) {
            try {
                return httpGetOnce(url, timeoutMs)
            } catch (e: java.io.IOException) {
                val msg = e.message ?: ""
                attempt++
                if (attempt <= 2 && (msg == "HTTP 429" || msg == "HTTP 503")) {
                    try {
                        Thread.sleep(350L * attempt)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        throw e
                    }
                    continue
                }
                throw e
            }
        }
    }

    private fun httpGetOnce(url: String, timeoutMs: Int): String {
        val u = URL(url)
        if (!"https".equals(u.protocol, ignoreCase = true) || u.host.isNullOrEmpty() || u.userInfo != null) {
            throw IllegalArgumentException("HTTPS required")
        }
        val conn = u.openConnection() as HttpURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.requestMethod = "GET"
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "PaceElite/4.0 (Android; literature lookup)")
            val code = conn.responseCode
            if (code == 429) throw java.io.IOException("HTTP 429")
            if (code < 200 || code >= 300) throw java.io.IOException("HTTP $code")
            val bytes = conn.inputStream.use { it.readNBytes(2 * 1024 * 1024) }
            return String(bytes, StandardCharsets.UTF_8)
        } finally {
            conn.disconnect()
        }
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    fun europePmcUrl(query: String, pageSize: Int): String =
        "https://www.ebi.ac.uk/europepmc/webservices/rest/search?query=${enc(query)}" +
            "&format=json&resultType=core&pageSize=${pageSize.coerceIn(1, 25)}"

    fun openAlexUrl(query: String, perPage: Int): String =
        "https://api.openalex.org/works?search=${enc(query)}&per-page=${perPage.coerceIn(1, 25)}"

    fun pubmedSummaryUrl(pmids: List<String>): String =
        "https://eutils.ncbi.nlm.nih.gov/entrez/eutils/esummary.fcgi?db=pubmed&retmode=json&id=${enc(pmids.joinToString(","))}"

    fun crossrefUrl(doi: String): String =
        "https://api.crossref.org/works/${enc(doi)}"

    // ───────────────────────── 检索 ─────────────────────────

    fun searchEuropePmc(query: String, limit: Int, transport: (String) -> String): List<LitRecord> {
        if (!validQuery(query)) return emptyList()
        val body = transport(europePmcUrl(query, limit))
        return parseEuropePmc(body)
    }

    fun searchOpenAlex(query: String, limit: Int, transport: (String) -> String): List<LitRecord> {
        val q = plainQuery(query)
        if (q.isBlank()) return emptyList()
        val body = transport(openAlexUrl(q, limit))
        return parseOpenAlex(body)
    }

    /** 校验 PMID 是否真实存在，返回 pmid -> 标题 的映射。 */
    fun verifyPmids(pmids: List<String>, transport: (String) -> String): Map<String, String> {
        val clean = pmids.map { it.trim() }.filter { it.matches(Regex("\\d{5,9}")) }.distinct().take(20)
        if (clean.isEmpty()) return emptyMap()
        return parsePubmedSummary(transport(pubmedSummaryUrl(clean)))
    }

    /** 校验 DOI 是否真实存在，返回 Crossref 标题或 null。 */
    fun verifyDoiTitle(doi: String, transport: (String) -> String): String? {
        val clean = doi.trim().lowercase()
        if (!clean.matches(Regex("10\\.\\d{4,9}/[a-z0-9._;()/\\-]+"))) return null
        return try {
            val root = JSONObject(transport(crossrefUrl(clean)))
            root.optJSONObject("message")?.optJSONArray("title")?.optString(0)?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    // ───────────────────────── 解析 ─────────────────────────

    private fun cleanText(s: String?): String =
        (s ?: "").replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()

    private fun isPreprintType(types: List<String>, journal: String, source: String): Boolean {
        if (source.equals("PPR", true)) return true
        if (types.any { it.contains("preprint", true) }) return true
        val j = journal.lowercase()
        return j.contains("biorxiv") || j.contains("medrxiv") || j.contains("research square") ||
            j.contains("preprint") || j.contains("ssrn")
    }

    fun parseEuropePmc(json: String): List<LitRecord> {
        val out = ArrayList<LitRecord>()
        val arr = runCatching {
            JSONObject(json).optJSONObject("resultList")?.optJSONArray("result")
        }.getOrNull() ?: return out
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val source = o.optString("source", "")
            val title = cleanText(o.optString("title", ""))
            if (title.isBlank()) continue
            val pmid = o.optString("pmid", "").trim().ifBlank {
                if (source == "MED" && o.optString("id", "").matches(Regex("\\d{5,9}"))) o.optString("id", "") else ""
            }
            val doi = o.optString("doi", "").trim().removePrefix("https://doi.org/").removePrefix("http://dx.doi.org/")
            val journal = cleanText(o.optString("journalTitle", "").ifBlank {
                o.optJSONObject("journalInfo")?.optJSONObject("journal")?.optString("title", "") ?: ""
            }.ifBlank { o.optString("bookOrReportDetails", "") })
            val year = o.optString("pubYear", "").toIntOrNull()
                ?: o.optString("firstPublicationDate", "").take(4).toIntOrNull() ?: 0
            val types = ArrayList<String>()
            val pt = o.optJSONObject("pubTypeList")?.optJSONArray("pubType")
            if (pt != null) for (j in 0 until pt.length()) pt.optString(j).takeIf { it.isNotBlank() }?.let { types += it }
            val preprint = isPreprintType(types, journal, source)
            out += LitRecord(
                title = title, journal = journal, year = year, pmid = pmid, doi = doi,
                abstract = cleanText(o.optString("abstractText", "")),
                pubTypes = types, isPreprint = preprint,
                citedBy = o.optInt("citedByCount", 0), source = "europepmc"
            )
        }
        return out
    }

    fun parseOpenAlex(json: String): List<LitRecord> {
        val out = ArrayList<LitRecord>()
        val arr = runCatching { JSONObject(json).optJSONArray("results") }.getOrNull() ?: return out
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val title = cleanText(o.optString("display_name", "").ifBlank { o.optString("title", "") })
            if (title.isBlank()) continue
            val doi = o.optString("doi", "").trim().removePrefix("https://doi.org/").removePrefix("http://doi.org/")
            val pmid = o.optJSONObject("ids")?.optString("pmid", "")?.let { id ->
                Regex("(\\d{5,9})").find(id)?.groupValues?.get(1) ?: ""
            } ?: ""
            val journal = cleanText(
                o.optJSONObject("primary_location")?.optJSONObject("source")?.optString("display_name", "") ?: ""
            )
            val year = o.optInt("publication_year", 0)
            val type = o.optString("type", "")
            val types = if (type.isNotBlank()) listOf(type) else emptyList()
            val abstract = rebuildInverted(o.optJSONObject("abstract_inverted_index"))
            out += LitRecord(
                title = title, journal = journal, year = year, pmid = pmid, doi = doi,
                abstract = abstract, pubTypes = types,
                isPreprint = type.equals("preprint", true) || isPreprintType(types, journal, ""),
                citedBy = o.optInt("cited_by_count", 0), source = "openalex"
            )
        }
        return out
    }

    private fun rebuildInverted(inv: JSONObject?): String {
        inv ?: return ""
        val words = ArrayList<Pair<Int, String>>()
        for (w in inv.keys()) {
            val arr = inv.optJSONArray(w) ?: continue
            for (i in 0 until arr.length()) words += arr.optInt(i) to w
        }
        if (words.isEmpty()) return ""
        val size = (words.maxOf { it.first } + 1).coerceAtMost(4000)
        val slots = arrayOfNulls<String>(size)
        for ((pos, w) in words) if (pos in 0 until size) slots[pos] = w
        return cleanText(slots.filterNotNull().joinToString(" "))
    }

    fun parsePubmedSummary(json: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        val root = runCatching { JSONObject(json).optJSONObject("result") }.getOrNull() ?: return out
        for (uid in root.optJSONArray("uids")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()) {
            root.optJSONObject(uid)?.let { out[uid] = cleanText(it.optString("title", "")) }
        }
        return out
    }

    /** 标题归一化，用于去重。 */
    fun titleKey(title: String): String =
        title.lowercase().replace(Regex("[^a-z0-9\\u4e00-\\u9fff]+"), "").take(80)
}
