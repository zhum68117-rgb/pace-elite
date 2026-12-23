package com.pace.elite

import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 教练知识层 v2：证据分级的教练知识卡 + 确定性门控 + 按问题检索。
 * 只生成给模型看的上下文与规则，不参与排课算法本身。
 *
 * 证据等级：A=系统综述/元分析/随机对照；B=叙述性综述/教科书/急性生理试验；C=教练体系与精英个案（Almgren、反风车）。
 */
internal data class CoachCard(
    val id: String,
    val layer: String,
    val title: String,
    val text: String,
    val evidence: String,
    val source: String,
    val keywords: List<String>
) {
    val cite: String get() = "[依据: $evidence|$source]"
}

/** 由近 14 天真实数据实时算出的能力/阈值锚点，用来替换“固定阶段解锁”。 */
internal data class CoachCapacity(
    val weeklyKm: Double,
    val sessions: Int,
    val longestKm: Double,
    val priorWeekKm: Double,
    val trendPct: Int?,
    val weeklyMinutes: Int,
    val hrMax: Int,
    val hrr: Int,
    val lt1: IntRange,
    val lt2: IntRange,
    val lt1Pace: String?,
    val lt2Pace: String?,
    val level: String,
    val doubleThreshold: Boolean,
    val thresholdBudgetMin: Int,
    val gate: String,
    val gateReason: String,
    val reasons: List<String>,
    val load: LoadState? = null,
    val baseline: HealthBaseline? = null,
    val anchors: HrAnchors? = null
)

internal object CoachKnowledgeV2 {

    // ───────────────────────── 知识卡（44 条） ─────────────────────────

    val cards: List<CoachCard> = listOf(
        // 原则 P
        CoachCard("P01", "原则", "强度分布不是核心变量",
            "极化/金字塔/阈值分布在计时赛表现上无显著差异；先保证总量与连续性，再谈分布。",
            "A", "Oliveira 2024 Sports Med 元分析(17研究,n=437)",
            listOf("强度分布", "极化", "金字塔", "哪种好", "80/20")),
        CoachCard("P02", "原则", "阈值课占周量 15–25%",
            "阈值课（含 LT1）合计每周不超过周训练时长的 25%，上限 30%；超了就是在用无氧换有氧。",
            "B", "Casado 2023 IJERPH; Seiler 2010",
            listOf("阈值比例", "占比", "多少", "百分比", "周量")),
        CoachCard("P03", "原则", "阈值有上下限",
            "下限不低于 LT1（75–82% HRR），低于 LT1 的“快跑”只增加疲劳；上限不高于 LT2（85–89% HRR），再快就进入无氧消耗。",
            "B", "Casado 2023 IJERPH",
            listOf("阈值强度", "太快", "太慢", "强度", "区间", "心率")),
        CoachCard("P04", "原则", "保守不冒进",
            "周量增幅按近 2–4 周趋势控制（单周 ≤10%），加量前先看上一周完成度与恢复；宁可少加，不可反复。",
            "B", "Gabbett 2016; Qin 2025 ACWR 元分析",
            listOf("加量", "增加跑量", "增量", "10%", "冒进", "保守", "上量")),
        CoachCard("P05", "原则", "长期一致性大于单次猛课",
            "耐力表现的底座是多年连续训练量、规律长课与力量；一次爆练不如 12 周不掉线。",
            "B", "Jones 2025 Scand J Med Sci Sports 综述",
            listOf("连续", "坚持", "稳定", "长期", "掉线", "一致性")),
        CoachCard("P06", "原则", "长课要带“工作”",
            "长课最后 20–30% 提到马拉松配速或稍快，或在长课中插入 2–3 段节奏段，这是 durability 的主要来源。",
            "B", "Jones 2025 Scand J Med Sci Sports 综述",
            listOf("长课", "长距离", "渐加速", "比赛配速", "长跑", "lsd")),
        CoachCard("P07", "原则", "双阈值是精英结构",
            "一天两练阈值需要 ≥6 次/周且周量 ≥80 km 的基础；大众 3–5 次/周 用 1×LT1 + 1×LT2，不做双练。",
            "B", "Kelemen 2024 SJSP 系统综述; Almgren 个案",
            listOf("双阈值", "一天两练", "两练", "精英", "double", "阿尔姆格伦")),
        CoachCard("P08", "原则", "以短促长 / 以长促短",
            "速度储备与长距离耐力互相支撑：每周保留短加速（strides），长课不掉。",
            "C", "反风车 李昊城《跑者日历》EP365/EP367",
            listOf("速度", "strides", "加速跑", "短", "互相", "速度储备")),
        CoachCard("P09", "原则", "基础速度决定天花板",
            "每周 1–2 次 6×20 秒加速跑（休 45–60 秒，约 95% 速度），放在轻松跑后，不进入红色区。",
            "C", "反风车 李昊城《跑者日历》EP365",
            listOf("加速跑", "跑姿", "步频", "速度", "冲刺")),
        CoachCard("P10", "原则", "教练是手工活",
            "同一课表对不同人效果不同；个体化 > 搬运模板，任何模板都要被当周数据改写。",
            "C", "反风车 李昊城《跑者日历》EP367",
            listOf("个体化", "模板", "手工", "因人而异")),
        CoachCard("P11", "原则", "无伤训练优先级最高",
            "伤病期不做阈值；能连续训练比单次强度重要。",
            "B", "运动损伤康复共识",
            listOf("伤", "疼痛", "受伤", "康复", "无伤")),
        CoachCard("P12", "原则", "高周量是结果不是目标",
            "先有恢复能力（HRV、静息心率、疼痛、主观疲劳），再有量；恢复能力是闸门，不是附属。",
            "B", "Meeusen 2013 过度训练共识",
            listOf("恢复", "恢复能力", "疲劳", "高周量", "堆量")),
        CoachCard("P13", "原则", "阈值拆成两次短课更稳",
            "同样分钟数，分成 2 次短阈值课的生理漂移小于 1 次长课（急性生理证据，非长期成绩证据）。",
            "B", "Talsnes 2024 Frontiers in Physiology",
            listOf("拆分", "两次", "漂移", "一次长课", "分段")),
        CoachCard("P14", "原则", "极化与阈值不是二选一",
            "两者在计时赛上等效，选择看依从性与恢复代价；不必为“流派”换掉能坚持的方案。",
            "A", "Oliveira 2024 Sports Med 元分析",
            listOf("极化", "阈值", "流派", "二选一", "对比")),
        CoachCard("P15", "原则", "阈值课不能“太舒服”",
            "阈值主段心率必须进入 LT1 以上区间；全程低于 LT1 只能算轻松跑，不算阈值刺激。",
            "B", "Casado 2023 IJERPH",
            listOf("太轻松", "没感觉", "强度不够", "阈值没效果", "白跑")),
        CoachCard("P16", "原则", "用锚点不用感觉",
            "强度以 HRR 区间 + 阈值配速 + 说话测试交叉确认；三者冲突以心率区间为准。",
            "B", "Casado 2023 IJERPH; Seiler 2010",
            listOf("心率", "配速", "说话测试", "锚点", "强度怎么定")),

        // 门控 G
        CoachCard("G01", "门控", "24 小时疼痛规则（最高优先）",
            "训练中疼痛 >3/10，或次日晨起比前一天加重 → 取消强度课改 E1/交叉；≥4/10、夜间痛、肿胀 → 全休并提示就医。",
            "B", "运动损伤康复共识（24h 反应）",
            listOf("疼痛", "痛", "膝盖", "膝", "伤", "疼")),
        CoachCard("G02", "门控", "伤病期零阈值",
            "伤情/康复期不安排任何 z3 以上强度，只做低冲击 E1。",
            "B", "运动损伤康复共识",
            listOf("伤", "康复", "伤病", "康复期")),
        CoachCard("G03", "门控", "静息心率 / HRV 降级",
            "静息心率较基线 ↑>7 bpm，或 HRV 连续 2 天低于基线 → 当日降为 E1 或休息。",
            "B", "Nuuttila 2024 个体化 HRV 训练研究",
            listOf("静息心率", "hrv", "心率变异", "恢复差", "降级", "状态不好")),
        CoachCard("G04", "门控", "主观睡眠低 → 取消质量课",
            "仅当用户当天明确标记睡眠质量为低时，取消质量课改 E1；其余睡眠评分不参与判断。",
            "B", "Nuuttila 2024",
            listOf("睡眠", "睡", "没睡好", "失眠", "熬夜")),
        CoachCard("G05", "门控", "跑量不足先别上 LT2",
            "近 7 天 <3 次或 <25 km → 只做 LT1 短段（≤20 分钟），不安排 LT2 或双阈值。",
            "B", "Kelemen 2024 SJSP 系统综述",
            listOf("跑量少", "没基础", "跑量不足", "刚开始", "入门")),
        CoachCard("G06", "门控", "双阈值日门控",
            "同时满足：近 7 天 ≥6 次、≥80 km、无伤病、近 7 天无红灯 → 才标“可评估”；否则默认不给。",
            "B", "Kelemen 2024 SJSP 系统综述; Almgren 个案",
            listOf("双阈值", "一天两练", "两练", "解锁", "能不能")),
        CoachCard("G07", "门控", "连续质量课禁止",
            "两次质量课之间至少隔 48 小时；一周最多 2 次阈值。",
            "B", "Casado 2023 IJERPH",
            listOf("连续", "连两天", "连着", "安排", "质量课")),
        CoachCard("G08", "门控", "ACWR 只是提示灯",
            "ACWR >1.35 提示减量，但不是因果判决；不能只用它判伤或加量。",
            "A", "Qin 2025 ACWR 元分析",
            listOf("acwr", "负荷比", "急慢性", "负荷")),
        CoachCard("G09", "门控", "赛前减量",
            "赛前 2 周总量减 20–25%，强度保留；最后长课 30→25 km 级别的收缩。",
            "A", "Mujika & Padilla 2003 减量元分析; Almgren 实践",
            listOf("赛前", "减量", "taper", "比赛前", "最后长课")),
        CoachCard("G10", "门控", "热适应要低剂量",
            "38–39.5℃ × 50–60 分钟，每周 2–3 次共 5–10 天；不复制精英的热房全量。",
            "A", "Mikkelsen 2019 热适应综述",
            listOf("热", "热适应", "热房", "高温", "桑拿")),
        CoachCard("G11", "门控", "数据不足就不猜",
            "缺跑量/心率/疼痛数据时，不推断，直接写“数据不足”并只问 1–2 个关键问题。",
            "B", "应用内数据完整性规则",
            listOf("没有数据", "缺数据", "不知道", "数据不足")),
        CoachCard("G12", "门控", "恢复能力实时算，不设固定解锁",
            "不使用“必须先练 4 周”这类固定门槛；每次用近 14 天跑量、频次、红灯、疼痛实时判断。",
            "B", "应用设计决定（用户 2026-12 确认）",
            listOf("解锁", "阶段", "什么时候", "资格", "实时")),

        // 课型 S
        CoachCard("S01", "课型", "LT1 连续课",
            "40–60 分钟连续，心率 75–82% HRR；或 6×6 分钟休 1 分钟。",
            "B", "Casado 2023 IJERPH; Almgren 公开训练日志",
            listOf("lt1", "有氧阈", "连续阈值", "节奏跑", "threshold")),
        CoachCard("S02", "课型", "LT2 阈值课",
            "16×1 km 休 30–60 秒，或 5×2 km 休 60–90 秒；心率 85–89% HRR。",
            "B", "Casado 2023 IJERPH; Almgren 公开训练日志",
            listOf("lt2", "阈值课", "间歇", "1km", "2km", "间歇跑")),
        CoachCard("S03", "课型", "双阈值日（仅精英）",
            "早 6×6 分钟阈值 + 晚 25×400 米休 30 秒；仅在门控标“可评估”时提出。",
            "C", "Almgren 公开访谈（精英个案）",
            listOf("双阈值", "双练", "400米", "6x6")),
        CoachCard("S04", "课型", "渐进长课",
            "最后 20–30% 提到比赛配速；或长课中 2–3 段节奏段。",
            "B", "Jones 2025 Scand J Med Sci Sports 综述",
            listOf("长课", "渐进", "比赛配速", "节奏段")),
        CoachCard("S05", "课型", "长课上限",
            "单次长课 ≤3 小时，且不超过个人近 8 周最长距离的 1.3 倍。",
            "B", "Jones 2025; 应用安全上限",
            listOf("长课多长", "最长", "长课上限", "多少公里")),
        CoachCard("S06", "课型", "Strides 加速跑",
            "6×20 秒约 95% 速度，休 45–60 秒，共 2–4 分钟，放在轻松跑末尾。",
            "C", "反风车 李昊城《跑者日历》EP365",
            listOf("strides", "加速跑", "短冲", "跑姿")),
        CoachCard("S07", "课型", "力量 + 增强式",
            "每周 2 次；重力量 3–5 组×4–6 次，增强式低量；与阈值课隔 ≥24 小时。",
            "B", "Jones 2025; NSCA 力量指南",
            listOf("力量", "深蹲", "增强式", "弹跳", "gym")),
        CoachCard("S08", "课型", "下坡离心",
            "每 2 周 1 次或每周 2 次（间隔 ≥72 小时），3–6 周诱导保护效应，赛前 6 周内完成。",
            "B", "Proske & Morgan 2001 重复训练效应",
            listOf("下坡", "离心", "股四头", "越野下坡")),
        CoachCard("S09", "课型", "热适应安排",
            "每周 2–3 次、连续 5–10 天，之后每 5 天一次维持；见 G10 剂量。",
            "A", "Mikkelsen 2019 热适应综述",
            listOf("热适应", "热房", "赛前热")),
        CoachCard("S10", "课型", "碳水补给",
            "训练 60–90 g/h；比赛想上 120 g/h 必须先做 2 周肠道训练，否则胃肠不适。",
            "A", "Pfeiffer 2017; Miall 2018; Jeukendrup 2014",
            listOf("碳水", "补给", "能量胶", "120g", "肠胃")),
        CoachCard("S11", "课型", "赛前碳酸氢盐",
            "0.2–0.3 g/kg，赛前 2–3 小时；必须先训练日试用。",
            "C", "Almgren 公开访谈（精英个案）",
            listOf("碳酸氢盐", "bicarb", "补剂", "赛前补剂")),
        CoachCard("S12", "课型", "恢复周",
            "每 3–4 周一次，总量 −25~30%，强度保留。",
            "B", "Bompa 周期化; Mujika & Padilla 2003",
            listOf("恢复周", "减量周", "deload", "放松周")),

        // 评判 R
        CoachCard("R01", "评判", "完成度看两个维度",
            "时长 ≥90% 且主段心率进入目标区间 = 完成；只有时长没强度 = 部分完成。",
            "B", "应用内评判规则",
            listOf("完成", "完成度", "评判", "算不算")),
        CoachCard("R02", "评判", "超量判定",
            "主段心率超过 LT2 或明显快于目标配速 → 超量/偏离，下次降回区间。",
            "B", "应用内评判规则",
            listOf("超量", "跑快了", "太快了", "偏离")),
        CoachCard("R03", "评判", "缺数据就不评判",
            "缺心率或时长时写“数据不足”，不给分、不猜。",
            "B", "应用内评判规则",
            listOf("数据不足", "没心率", "缺")),
        CoachCard("R04", "评判", "每周复盘看反应",
            "看 24 小时反应与主观疲劳，比看单次配速重要。",
            "B", "应用内评判规则",
            listOf("复盘", "一周", "总结", "回顾"))
    )

    fun card(id: String): CoachCard? = cards.firstOrNull { it.id == id }

    // ───────────────────────── 检索 ─────────────────────────

    private val stopGrams = setOf(
        "怎么", "什么", "可以", "我的", "最近", "今天", "一下", "应该", "是否", "如何", "这个", "那个",
        "我们", "现在", "感觉", "有点", "还是", "或者", "如果", "需要", "没有", "已经", "就是", "不是",
        "要不要", "能不能", "为什么", "怎么样", "应该怎么", "请问", "帮我", "看看", "建议"
    )

    private fun grams(q: String): List<String> {
        val out = LinkedHashSet<String>()
        for (m in Regex("[\\u4e00-\\u9fff]+").findAll(q)) {
            val run = m.value
            for (i in 0 until run.length - 1) {
                val g = run.substring(i, i + 2)
                if (g !in stopGrams) out += g
            }
        }
        return out.toList()
    }

    /** 按用户问题检索最相关的知识卡；纯本地、确定性、无网络。 */
    fun search(query: String, limit: Int = 5): List<CoachCard> {
        val q = query.lowercase(Locale.ROOT).trim()
        if (q.isEmpty() || limit <= 0) return emptyList()
        val gs = grams(q)
        val scored = cards.mapNotNull { c ->
            var score = 0.0
            for (k in c.keywords) {
                val kk = k.lowercase(Locale.ROOT)
                if (kk.isNotEmpty() && q.contains(kk)) score += 2.0 + minOf(kk.length, 8) * 0.5
            }
            val hay = (c.title + " " + c.text).lowercase(Locale.ROOT)
            for (g in gs) if (hay.contains(g)) score += 1.0
            if (score > 0) c to score else null
        }.sortedWith(compareByDescending<Pair<CoachCard, Double>> { it.second }.thenBy { it.first.id })
        return scored.take(limit).map { it.first }
    }

    fun render(list: List<CoachCard>): String =
        list.joinToString("\n") { "[${it.id}·${it.layer}·${it.evidence}级|${it.source}] ${it.title}：${it.text}" }

    /** 供对话检索用：没有命中就返回空串。 */
    fun questionBlock(question: String, limit: Int = 5): String {
        val hit = search(question, limit)
        if (hit.isEmpty()) return ""
        return "【检索到的教练知识卡｜按当前问题】\n" + render(hit)
    }

    val rules: String = """
【知识层 v2｜证据分级 + 门控 + 检索】
- 证据等级：A=系统综述/元分析/随机对照；B=叙述性综述/教科书/急性生理试验；C=教练体系与精英个案（Almgren、反风车）。
- 每条会改变训练的建议后附 [依据: 等级|来源]，例如 [依据: A|Oliveira 2024]；冲突时证据优先 A>B>C，C 级只做取舍倾向，不能单独作为加量或上强度的理由。
- 强度锚点用上下文里的 HRR 阈值区间（LT1/LT2）与阈值配速，不用固定乳酸值或纯“感觉”；阈值下界不低于 LT1（否则是垃圾快跑），上界不高于 LT2。
- 双阈值日（一天两练）仅在上下文标“可评估”时才可提议；否则只给 1 次 LT1 + 1 次 LT2（或更少）。
- 恢复能力与水平按上下文实时数据（近 14 天跑量、频次、疼痛、HRV/静息心率、负荷比）判断，不使用“必须先练 4 周”这类固定门槛。
- 24 小时疼痛规则是最高优先级硬门控，高于任何阈值课：训练中疼痛 >3/10 或次日加重 → 取消强度；≥4/10、夜间痛、肿胀 → 全休并建议就医。
- 质量课按“阶段 × 目标距离”动态选择：基础期以 LT1（阈值下）为主；专项/强化期按 5K→短脉冲与短间歇、10K→阈值+短脉冲、半马/全马→阈值与长段阈值轮换；减量期只留短阈值保强度。
- 首次课表（modelInit）按上下文【周期阶段】的倒排结构给出（含每 4 周减量周、赛前 1–2 周减量）；之后每天用 adjust 根据恢复与完成度调整，而不是重排整张表。
- 需要更细依据时，先看上下文里的【检索到的教练知识卡】；没检索到就在回答里写“依据不足”。
- 结论先行，再给依据；缺失数据写“数据不足”，不编造。
""".trimIndent()

    // ───────────────────────── 确定性门控 ─────────────────────────

    private fun dateOf(a: JSONObject): String = a.optString("date", a.optString("start", "")).take(10)

    private fun isRun(a: JSONObject): Boolean = v4ActivityCat(a).let { it == "run" || it == "treadmill" }

    fun capacity(state: JSONObject, profile: Profile, iso: String): CoachCapacity {
        val today = runCatching { LocalDate.parse(iso) }.getOrNull() ?: LocalDate.now()
        val acts = CoachKnowledge.recentActivities(state, 14).filter(::isRun)
        val cut = today.minusDays(6).toString()
        val last7 = acts.filter { dateOf(it) >= cut }
        val prior = acts.filter { dateOf(it) < cut }

        fun km(list: List<JSONObject>) = list.sumOf { (CoachKnowledge.num(it, "distanceM") ?: 0.0).coerceAtLeast(0.0) / 1000.0 }
        fun mins(list: List<JSONObject>) = list.sumOf { (CoachKnowledge.num(it, "durationSec") ?: 0.0).coerceAtLeast(0.0) / 60.0 }

        val weeklyKm = km(last7)
        val priorKm = km(prior)
        val weeklyMin = mins(last7).roundToInt()
        val longest = last7.maxOfOrNull { (CoachKnowledge.num(it, "distanceM") ?: 0.0) / 1000.0 } ?: 0.0
        val trend = if (priorKm >= 5.0) ((weeklyKm - priorKm) / priorKm * 100.0).roundToInt() else null

        val anchors = PlanAdapt.anchors(profile, state)
        val hrMax = anchors?.hrMax ?: 0
        val hrr = anchors?.hrr ?: 0
        val lt1 = anchors?.lt1 ?: 0..0
        val lt2 = anchors?.lt2 ?: 0..0
        val load = PlanAdapt.loadState(state, iso)
        val baseline = PlanAdapt.healthBaseline(state, iso).takeIf { it.hrvDays > 0 || it.rhrDays > 0 }

        val pace = TrainingPace.from(profile, state.optJSONObject("garmin"))
        val lt1Pace = pace?.forZone("z3")
        val lt2Pace = pace?.forZone("z4")

        val level = when {
            weeklyKm < 25 -> "入门"
            weeklyKm < 55 -> "进阶"
            weeklyKm < 80 -> "高量"
            else -> "精英量"
        }

        val gate = TrainingSafety.gate(state, iso)
        val pain = CoachKnowledge.num(PlanEngine.recordForDate(state, iso), "pain") ?: 0.0

        val reasons = ArrayList<String>()
        if (TrainingSafety.inRehab(profile)) reasons += "康复/伤情期"
        if (last7.size < 6) reasons += "近 7 天跑步 ${last7.size} 次（需 ≥6 次）"
        if (weeklyKm < 80.0) reasons += "近 7 天跑量 %.1f km（需 ≥80 km）".format(Locale.ROOT, weeklyKm)
        if (gate.status == "amber") reasons += "恢复闸门提示：" + gate.reason
        if (pain >= 2.0) reasons += "今日疼痛 %.0f/10".format(Locale.ROOT, pain)
        if (trend != null && trend > 15) reasons += "周量较上周 +$trend%（>15%）"

        val budget = if (weeklyMin <= 0) 0 else (weeklyMin * 0.25).roundToInt().coerceIn(15, 90)

        return CoachCapacity(
            weeklyKm = weeklyKm, sessions = last7.size, longestKm = longest, priorWeekKm = priorKm,
            trendPct = trend, weeklyMinutes = weeklyMin, hrMax = hrMax, hrr = hrr, lt1 = lt1, lt2 = lt2,
            lt1Pace = lt1Pace, lt2Pace = lt2Pace, level = level, doubleThreshold = reasons.isEmpty(),
            thresholdBudgetMin = budget,
            gate = if (gate.status == "amber") "amber" else "green",
            gateReason = gate.reason, reasons = reasons,
            load = load, baseline = baseline, anchors = anchors
        )
    }

    fun contextBlock(state: JSONObject, profile: Profile, iso: String, template: TemplatePlan = TemplatePlan()): String {
        val c = capacity(state, profile, iso)
        val sb = StringBuilder()
        sb.appendLine("【教练知识 v2｜HRR 阈值锚点（实时计算）】")
        if (c.hrMax > 0 && c.hrr > 0) {
            sb.appendLine("HRmax 估算=${c.hrMax} bpm（LTHR÷0.885）；HRR=${c.hrr} bpm；LT1=${c.lt1.first}–${c.lt1.last} bpm（75–82% HRR）；LT2=${c.lt2.first}–${c.lt2.last} bpm（85–89% HRR）；阈值配速 LT1=${c.lt1Pace ?: "缺"}、LT2=${c.lt2Pace ?: "缺"}（佳明成绩预测换算，缺预测则省略）")
        } else {
            sb.appendLine("缺少 LTHR / 静息心率，无法换算 HRR 阈值锚点，只可用说话测试与课表配速。")
        }
        sb.appendLine("近 7 天跑步：%.1f km / %d 次 / 最长 %.1f km / 上周 %.1f km%s".format(
            Locale.ROOT, c.weeklyKm, c.sessions, c.longestKm, c.priorWeekKm,
            c.trendPct?.let { " / 变化 $it%" } ?: ""))
        sb.appendLine("水平=${c.level}；本周阈值课总时长上限≈${c.thresholdBudgetMin} 分钟（近 7 天训练时长的 25%）；双阈值日=${if (c.doubleThreshold) "可评估（满足 ≥6 次/周、≥80 km、无红灯）" else "不可（" + c.reasons.joinToString("；") + "）"}")
        c.anchors?.let { a ->
            if (a.hrMaxSource.isNotBlank()) sb.appendLine("HRmax 来源=${a.hrMaxSource}")
            val drift = a.lthrDrift
            if (drift != null && kotlin.math.abs(drift) >= 2) sb.appendLine("佳明同步 LTHR=${a.garminLthr}（与资料 ${profile.lthr} 差 ${if (drift > 0) "+" else ""}$drift bpm，建议在个人资料里更新）")
        }
        c.load?.let { l ->
            sb.appendLine("近 42 天负荷（本地 EWMA，单位=${l.unit}）：ATL=%.1f、CTL=%.1f、ACWR=%.2f（%d 天有记录）".format(Locale.ROOT, l.atl, l.ctl, l.ratio, l.samples) +
                if (l.ratio > 1.35) " → 偏高，先减量" else "")
        }
        c.baseline?.let { b ->
            val parts = ArrayList<String>()
            if (b.hrvDays >= 14 && b.hrvMedian != null) parts += "HRV 基线（${b.hrvDays}天滚动中位）=%.1f".format(Locale.ROOT, b.hrvMedian)
            if (b.rhrDays >= 7 && b.rhrMean != null) parts += "静息心率基线（近 7 天均）=%.1f".format(Locale.ROOT, b.rhrMean)
            if (parts.isNotEmpty()) sb.appendLine("佳明健康滚动基线：" + parts.joinToString("；") + "（评估优先用滚动基线，不再只用资料里的固定基准）")
        }
        sb.appendLine("恢复闸门=${c.gate}${if (c.gateReason.isNotBlank()) "：" + c.gateReason else ""}。恢复能力与水平按以上实时数据判断，不使用固定“先练 X 周才解锁”的门槛。")
        PlanAdapt.stageFor(profile, iso)?.let { st ->
            val dist = RaceDistance.forGoal(profile.goal)
            val qType = PlanAdapt.qualityType(st.phase, dist, st.weeksOut, CoachKnowledge.activeModel(profile, state))
            val spec = PlanAdapt.thresholdSpec(dist, st.phase, template, st.deload || st.taper)
            sb.appendLine("【周期阶段（倒排自比赛日）】${PlanAdapt.outline(profile)}；本周=${st.phase}${if (st.deload) "（减量周）" else ""}${if (st.taper) "（赛前减量）" else ""}，距比赛 ${st.weeksOut} 周；本周质量课类型=$qType（阈值处方 ${spec.reps}×${spec.workMin}min 休 ${spec.restMin}min，${spec.note}）；减量周/减量期保强度、降容量。")
        }
        sb.appendLine("【输出格式】每条会改变训练的建议附 [依据: 等级|来源]（如 [依据: A|Oliveira 2024]）；A>B>C，冲突时证据优先；数据不足写“数据不足”，不猜。")
        return sb.toString().trimEnd()
    }
}
