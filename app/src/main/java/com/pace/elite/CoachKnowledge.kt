package com.pace.elite

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.max

data class CoachModelPreset(
    val code: String,
    val name: String,
    val summary: String,
    val weekly: String,
    val intensity: String,
    val rehab: String
)

data class TrainingGate(
    val status: String? = null,
    val reason: String = "",
    val acwr: Double? = null,
    val scale: Double = 1.0
)

object CoachKnowledge {
    val presets = listOf(
        CoachModelPreset(
            code = "rehab_return",
            name = "低冲击康复—跑量重建",
            summary = "以低冲击交叉训练、肌腱/关节负荷管理和渐进回归跑步为主线，先解决伤情和耐受，再叠加有氧与力量。",
            weekly = "3-4 天低冲击有氧 + 2 次康复力量/HSS + 1-2 天完全恢复；恢复周每 3-4 周出现一次。",
            intensity = "以 E1/E2 低强度为主，仅在无痛、次日恢复良好且通过动作筛查后安排短阈值或闸门测试。",
            rehab = "疼痛不高于 2-3/10 且不持续加重；肌腱康复采用渐进负荷、等长/慢速离心→重慢速抗阻（HSR）→弹跳/跑跳回归；疼痛超过 4/10 或夜间痛加重则停止并降级。"
        ),
        CoachModelPreset(
            code = "norway_double",
            name = "挪威双阈值（适配版）",
            summary = "以高频次低于乳酸阈值/第二通气阈的稳定训练建立有氧能力，把高强度分散到可控的阈值课中；对非精英人群不直接照搬精英的双练和高跑量。",
            weekly = "每周 1-2 次阈值课（紫区/阈值下段），其余为 E1/E2 低强度；长课维持有氧耐力；力量 2 次且避开关键阈值课前 24 小时；每 4 周减量。",
            intensity = "阈值目标以可控呼吸/心率/主观用力为准；有乳酸监测时参考个体阈值，不用固定乳酸值或心率百分比替代实测；绝不把每次阈值做成比赛。",
            rehab = "伤病期先做交叉训练阈值；回归跑步时保持单次阈值不超过 2 组，下一日必须低强度；疼痛>3/10、HRV 明显下降或静息心率明显升高时改为 E1。"
        ),
        CoachModelPreset(
            code = "daniels",
            name = "Daniels 跑者公式（E/M/T/I/R）",
            summary = "以轻松跑 E 为主体，配合马拉松配速 M、阈值 T、间歇 I、重复 R；质量课每周不超过 2 次，按目标成绩与 VDOT/当前能力设定配速。",
            weekly = "E 占多数，1-2 次 T/M 质量课，I 课只在健康且基础充分时使用；R 只用于短距离跑姿/速度，不能累积疲劳。",
            intensity = "T 课接近乳酸阈值但不是全力；I 课刺激最大摄氧量；R 课短、休息足；康复期不使用 I/R，改用椭圆机 E/T 或低冲击阈值。",
            rehab = "跑量回归遵循走跑交替和疼痛监控；先恢复轻松跑耐受，再引入 T，最后才考虑 I/R；力量训练以膝关节/髋外展/后链稳定性为主。"
        ),
        CoachModelPreset(
            code = "polarized",
            name = "极化 80/20",
            summary = "约 80% 低强度有氧 + 20% 高质量强度，用两极化替代中等强度过多堆积；适合基础健康、跑量恢复期和赛季前的有氧构建。",
            weekly = "每周 1 次阈值或短脉冲质量课 + 1 次长低强度课，其余 E1/E2；力量与康复穿插，质量课前后各保留低强度日。",
            intensity = "低强度严格可控（能完整说话/心率 E1-E2）；高强度课短而足量休息；不使用连续多日高强度。",
            rehab = "伤病期高强度比重降到 10% 以下，以交叉训练 E2 为主；疼痛或 HRV 明显异常时优先把质量课转为 E1。"
        ),
        CoachModelPreset(
            code = "block_periodization",
            name = "分块周期化（Bompa）",
            summary = "把赛季拆成基础期、专项期、强化期、减量期；每块聚焦 1-2 个能力，在恢复周后进入下一块，避免同时堆所有刺激。",
            weekly = "基础期：有氧容量 + 力量/动作模式；专项期：阈值 + 专项耐力；强化期：比赛配速/速度；减量期：大幅减量、保强度。",
            intensity = "每块有明确主刺激；高强度区块不连续超过 2-3 周；每 3-4 周安排减量/恢复周。",
            rehab = "康复期作为独立基础块，先恢复关节活动度、肌腱负荷和有氧容量；只有通过无痛阈值/跑跳测试才进入专项块。"
        )
    )

    private val KNOWLEDGE_CORE = """
你是 Pace Elite 的首席循证耐力、体能与康复教练。必须用中文回答，严格区分“证据支持的共识”“个体化假设”“医疗红旗”。不做诊断，不声称保证成绩。
【服务对象】用户是马拉松/长跑运动员，可能有膝外侧肌腱（股二头肌腱/髂胫束附近）康复期和跑步回归需求。计划须遵守伤情、目标日期、可用训练日、LTHR、静息心率、HRV、疼痛和近期负荷等资料。
【知识框架】
1. 周期化：Bompa & Buzzichelli《周期训练理论与方法》第6版——宏观周期→中周期→小周期；基础/专项/强化/减量；渐进超负荷、恢复周、专项性、个体化。不要每天随机堆强度。
2. Daniels《丹尼尔斯经典跑步训练法》——E/M/T/I/R 五类训练：E 轻松有氧为主体，M 马拉松专项配速，T 阈值，I 间歇刺激 VO2max，R 速度/跑姿恢复；每周最多 2 次质量课，质量课之间保留低强度；跑量渐进原则（每周通常不超过约 5-10% 的长期趋势，且不能机械照搬）。
3. 挪威双阈值/阈值下训练（Casado、Sandbakk、Talsnes 等研究与教练实践；Andreas Almgren 的理念：高频次可控阈值、低强度容量、速度储备与马拉松专项结合、个体化反馈；Almgren 属精英个案/教练实践，不能复制其 200+ km/周或一日两练）。对非精英：每周 1-2 次阈值课，强度低于比赛阈值、分成可控段落；乳酸可用时以约 2.5-3.0 mmol/L 以下为阈值下上限参考，无心测时用可控呼吸/心率约 85-90% LTHR，避免把阈值课跑成比赛；伤病或恢复红灯时暂停强度训练。
4. NSCA《速度训练指南》《爆发力训练指南》：速度/爆发力质量优先但不适合康复期硬上；短间歇、足休息、动作质量；力量与速度训练需 48-72 小时恢复；先基础力量/关节稳定性，再增强式/弹跳回归。
5. 运动生理学：渐进超负荷、特异适应、急性:慢性负荷、减量（比赛前 1-2 周明显减量保强度）、能量可用性和营养影响恢复。
6. 运动损伤康复/肌动学：肌腱康复以渐进负荷为核心；早中期等长/慢速离心→重慢速抗阻（HSR，约 70-90% 1RM 仅在进阶康复且动作可控时）；弹跳/跑跳回归需无痛且次日不加重；疼痛评分监控：训练中 0-3/10 且次日恢复可接受可继续，超过 4/10、夜间痛、肿胀、交锁或明显跛行应停止并建议就医；髌股/膝外侧肌腱问题重视髋外展/臀中肌、股四头/腘绳肌力量、步频和负荷管理；回归跑步用走跑交替和 24 小时反应监测。
7. 训练调整：以 HRV 和静息心率相对个人基准的变化及多日趋势评估恢复。默认睡眠质量为高，睡眠数据不进入恢复判断和模型请求。只有用户明确将当日睡眠质量选为低时，才纳入这一条提示。训练负荷、主观疲劳、疼痛和伤情仍可调整当天训练内容。
8. 安全规则：不提供医疗诊断；出现胸痛、晕厥、异常呼吸困难、明显肿胀/交锁、疼痛急剧加重或夜间痛，停止训练并建议就医。不要把高风险动作分配给疼痛/康复期用户。
【个性化模型选择】根据用户资料、伤情、当前能力、目标距离/日期、训练日、LTHR、近期活动与训练状态，从 rehab_return / norway_double / daniels / polarized / block_periodization 选择最合适的主模型（可混合），说明理由和限制。每次训练计划必须具体到：日期、训练类型、目标时长/组数/强度区间/心率或主观用力、康复动作与技术要点、预期疲劳和调整条件。
【动态调整】HRV 与静息心率正常且用户未手动标记睡眠质量低时，恢复灯保持绿色。无伤用户的恢复有氧默认恢复跑，按 E1 心率区间控制；伤病康复期默认椭圆机（单车可选），同样按 E1 心率控制。主观疲劳达到 4/5 或疼痛达到 2/10 时改为低冲击 E1；疲劳达到 5/5、疼痛达到 4/10 或出现红旗时安排全休。训练负荷、连续质量课和伤情仍可降低当日训练强度，但不把正常 HRV/静息心率改成黄灯。给出简明执行建议。
【数据完整性】只使用上下文中提供的数据；缺失时明确说“缺少…”，不要编造。回答简洁但可执行。
""".trimIndent()

    val references = listOf(
        "Bompa & Buzzichelli《周期训练理论与方法（第6版）》",
        "Jack Daniels《丹尼尔斯经典跑步训练法》",
        "NSCA《速度训练指南》《爆发力训练指南》",
        "运动生理学；运动损伤解剖学（康复训练）；基础肌动学（第4版）",
        "Casado / Sandbakk / Talsnes 等关于挪威阈值与双阈值训练的公开研究综述",
        "Andreas Almgren 的公开访谈与训练理念（精英个案，不能直接照搬）",
        "Granero-Gallegos 等 2020 HRV-guided training 系统综述/荟萃分析",
        "Gabbett 2016 及后续关于 ACWR 的批评性证据",
        "Impellizzeri 等，ACWR 的局限（PMID 32502973）；HRV 指导训练综述（PMID 34639599）",
        "Oliveira 等 2024《Sports Medicine》训练强度分布元分析（17 项研究，n=437）",
        "Casado, Foster, Bakken, Tjelta 2023《IJERPH》乳酸引导阈值间歇综述",
        "Kelemen 等 2024《SJSP》挪威双阈值系统综述",
        "Talsnes 等 2024《Frontiers in Physiology》单次长课与两次短课的急性生理比较",
        "Jones 等 2025《Scand J Med Sci Sports》生理韧性（durability）综述",
        "Qin 等 2025 ACWR 元分析；Mikkelsen 等 2019 热适应综述",
        "Pfeiffer 等 2017 / Miall 等 2018 高碳水摄入与肠道训练；Jeukendrup 2014 碳水综述",
        "Mujika & Padilla 2003 减量元分析；Proske & Morgan 2001 离心重复训练效应",
        "反风车 李昊城《跑者日历》EP365 / EP367（教练访谈，C 级）",
        "Laursen & Jenkins 2002 长距离跑周期化综述；Stöggl & Sperlich 2014 极化训练对照研究"
    )

    fun preset(code: String): CoachModelPreset = presets.firstOrNull { it.code == code } ?: presets.first()

    fun modelName(code: String): String = preset(code).name

    fun systemPrompt(): String = KNOWLEDGE_CORE + "\n" + CoachKnowledgeV2.rules +
        "\n比赛成绩预测只以应用内「佳明成绩预测」显示的 Garmin Connect 原始用时为准。不要自行预测成绩、从训练或配速反推完赛用时、补算缺失距离，或将训练配速说成比赛预测。缺项请提示同步佳明。" + "\n【参考来源】" + references.joinToString("；") + "。"

    fun chatSystemPrompt(): String = systemPrompt() +
        "\n回答用简洁中文；如果建议会改变训练，请明确今天/本周怎么改、强度/时长、监测指标和何时停止，并按 v2 规则附 [依据: 等级|来源]。" +
        "\n" + CoachMemory.rules +
        "\n" + CHAT_PLAN_RULES

    /** 对话里可选输出的“今日课表建议”隐藏块说明（只有真要改今天的课表时才输出）。 */
    private val CHAT_PLAN_RULES = """
【可选的今日课表修改建议】如果回答要把今天的训练改成一套具体可执行的课表，请在回答末尾再追加一个隐藏块（程序解析，不显示给用户）：
```plan
{"summary":"一句话说明改动","day":{"date":"YYYY-MM-DD","tone":"low|hard|rest|test","role":"今日主题","reason":"依据","items":[{"type":"running|elliptical|strength|rehab|rest|test","short":"短名称","title":"完整标题","note":"执行要点","segs":[{"label":"热身","min":10,"zone":"warm"},{"label":"主段","min":20,"zone":"z4"},{"label":"冷身","min":5,"zone":"warm"}],"list":[]}]}}
```
- date 必须是今天；zone 只能是 warm/e1/e2/z3/z4/z5/rec/run/walk；分钟为正整数；有氧与力量/康复不能同一条 item 混用；rest 必须单独一条。
- 每天至多 150 分钟、z3 以上合计 ≤ 40 分钟、z5 ≤ 10 分钟；疼痛 ≥4/10、康复期或恢复红灯时只输出 rest。
- 不需要改课表（只是解释、鼓励或回答问题）就不要输出这个块。
""".trimIndent()

    fun num(obj: JSONObject?, key: String): Double? {
        if (obj == null || !obj.has(key) || obj.isNull(key)) return null
        val v = obj.optDouble(key, Double.NaN)
        return if (v.isFinite()) v else null
    }

    fun numAny(root: Any?, vararg keys: String): Double? {
        fun walk(any: Any?, depth: Int): Double? {
            if (any == null || depth > 5) return null
            when (any) {
                is JSONObject -> {
                    for (k in keys) if (any.has(k) && !any.isNull(k)) {
                        val v = any.optDouble(k, Double.NaN)
                        if (v.isFinite()) return v
                    }
                    for (k in any.keys()) walk(any.opt(k), depth + 1)?.let { return it }
                }
                is JSONArray -> for (i in 0 until any.length()) walk(any.opt(i), depth + 1)?.let { return it }
            }
            return null
        }
        return walk(root, 0)
    }

    fun strAny(root: Any?, vararg keys: String): String? {
        fun walk(any: Any?, depth: Int): String? {
            if (any == null || depth > 5) return null
            when (any) {
                is JSONObject -> {
                    for (k in keys) if (any.has(k) && !any.isNull(k)) {
                        val s = (any.opt(k) as? String)?.trim()
                        if (!s.isNullOrEmpty() && s != "null") return s
                    }
                    for (k in any.keys()) walk(any.opt(k), depth + 1)?.let { return it }
                }
                is JSONArray -> for (i in 0 until any.length()) walk(any.opt(i), depth + 1)?.let { return it }
            }
            return null
        }
        return walk(root, 0)
    }

    fun inferModel(profile: Profile, state: JSONObject): String {
        if (TrainingSafety.inRehab(profile)) return "rehab_return"
        val days = try { ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.parse(profile.goalDate)).toInt() } catch (_: Exception) { 70 }
        return when {
            days > 16 * 7 -> "block_periodization"
            profile.goal.contains("全马") || profile.goal.contains("马拉松") || profile.longDay > 0 && profile.trainDays.size >= 5 -> "norway_double"
            else -> "daniels"
        }
    }

    internal fun activeModel(profile: Profile, state: JSONObject): String {
        if (TrainingSafety.inRehab(profile)) return "rehab_return"
        val saved = state.optJSONObject("coach")?.optString("model", "").orEmpty()
            .takeIf { it != "rehab_return" && presets.any { preset -> preset.code == it } }
        return saved ?: inferModel(profile, state)
    }

    fun recentDaily(state: JSONObject, days: Int): List<JSONObject> {
        val daily = state.optJSONObject("daily") ?: return emptyList()
        val today = LocalDate.now()
        return daily.keys().asSequence().mapNotNull { k ->
            val d = try { LocalDate.parse(k) } catch (_: Exception) { return@mapNotNull null }
            if (!d.isAfter(today) && ChronoUnit.DAYS.between(d, today) < days) daily.optJSONObject(k)?.let { JSONObject(it.toString()).put("date", k) } else null
        }.sortedBy { it.optString("date", "") }.toList()
    }

    fun recentHealth(state: JSONObject, days: Int): List<JSONObject> {
        val g = state.optJSONObject("garmin") ?: return emptyList()
        val h = g.optJSONArray("health") ?: return emptyList()
        val today = LocalDate.now()
        val list = mutableListOf<JSONObject>()
        for (i in 0 until h.length()) {
            val o = h.optJSONObject(i) ?: continue
            val ds = o.optString("date", "")
            val d = try { LocalDate.parse(ds.take(10)) } catch (_: Exception) { null }
            if (d != null && !d.isAfter(today) && ChronoUnit.DAYS.between(d, today) < days) list += o
        }
        return list.sortedBy { it.optString("date", "") }
    }

    fun recentActivities(state: JSONObject, days: Int): List<JSONObject> {
        val arr = state.optJSONObject("garmin")?.optJSONArray("activities") ?: return emptyList()
        val today = LocalDate.now()
        val out = mutableListOf<JSONObject>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val ds = o.optString("date", o.optString("start", "").take(10))
            val d = try { LocalDate.parse(ds.take(10)) } catch (_: Exception) { null }
            if (d != null && !d.isAfter(today) && ChronoUnit.DAYS.between(d, today) < days) out += o
        }
        return out.sortedByDescending { it.optString("date", it.optString("start", "")) }
    }

    fun trainingGate(state: JSONObject, iso: String) = TrainingSafety.gate(state, iso)

    // Keep sleep readings out of all coaching requests unless the user explicitly marked this date low.
    internal fun recoveryContext(record: JSONObject): String {
        val clean = JSONObject()
        for (key in record.keys()) {
            val value = record.opt(key)
            if (key.contains("sleep", ignoreCase = true)) {
                if (key == "sleepQuality" && value == "low") clean.put(key, value)
                continue
            }
            if (key == "note" && value is String && Regex("睡眠|睡觉|入睡|sleep", RegexOption.IGNORE_CASE).containsMatchIn(value)) continue
            if (key != "_manual") clean.put(key, value)
        }
        return clean.toString()
    }

    fun buildContext(state: JSONObject, profile: Profile, template: TemplatePlan, iso: String, question: String? = null): String {
        val sb = StringBuilder()
        sb.appendLine("【恢复判断】仅依据 HRV 与静息心率相对个人基准的变化和趋势。两者正常时默认绿灯。睡眠数据不参与；仅当今日记录明确为 sleepQuality=low 时提示用户，默认值是高。疼痛、主观疲劳与伤情可调整运动类型或安排休息。")
        sb.appendLine("【用户资料】目标=${profile.goal} ${profile.goalDate}；模式=${profile.mode}；伤情=${profile.injury}；LTHR=${profile.lthr}；基准静息心率=${profile.baseRhr}；基准HRV=${profile.baseHrv}；训练日（周一=0，周日=6）=${profile.trainDays}；长课日=${profile.longDay}；质量日=${profile.qualityDay}；模板=E1 ${template.e1Min}min/E2 ${template.e2Min}min/长课 ${template.longMin}min/Z3 ${template.z3Min}min/阈值 ${template.reps}×${template.workMin}min 休 ${template.restMin}min")
        val daysToGoal = try { ChronoUnit.DAYS.between(LocalDate.parse(iso), LocalDate.parse(profile.goalDate)).toInt() } catch (_: Exception) { -1 }
        sb.appendLine("【日期】当前=$iso；距目标=$daysToGoal 天；星期=${dowOf(iso)}")
        val coach = state.optJSONObject("coach") ?: JSONObject()
        val model = activeModel(profile, state)
        sb.appendLine("【当前模型】${modelName(model)}（code=$model）")
        val rec = PlanEngine.recordForDate(state, iso)
        sb.appendLine("【今日恢复】${rec?.let(::recoveryContext) ?: "未记录"}。未记录的症状不能视为无痛。")
        sb.appendLine("【心率区间 bpm】" + listOf("warm", "e1", "e2", "z3", "z4", "z5", "rec").joinToString { "$it=${PlanEngine.hrText(profile, it)}" })
        sb.appendLine("【近 14 天恢复记录】")
        for (d in recentDaily(state, 14)) sb.appendLine("${d.optString("date", "?")}: ${recoveryContext(d)}")
        sb.appendLine("【近 14 天 Garmin 健康数据】")
        for (d in recentHealth(state, 14)) sb.appendLine("${d.optString("date", "?")}: ${recoveryContext(d)}")
        val ts = state.optJSONObject("garmin")?.opt("trainingStatus")
        val garmin = state.optJSONObject("garmin")
        val focus = GarminFocusSync.current(garmin)
        val status = JSONObject().apply {
            put("状态", TrainingSafety.statusLabel(ts))
            put("近期负荷", numAny(ts, "dailyTrainingLoadAcute", "acuteTrainingLoad", "acuteLoad"))
            put("慢性负荷", numAny(ts, "dailyTrainingLoadChronic", "chronicTrainingLoad", "chronicLoad"))
            put("摄氧量", numAny(ts, "vo2Max", "vo2MaxValue", "vo2MaxPreciseValue", "vo2MaxRunning"))
        }
        val gate = trainingGate(state, iso)
        sb.appendLine("【佳明】最近同步=${state.optJSONObject("garmin")?.optString("lastSync", "").orEmpty()}。过期记录仅作参考。")
        sb.appendLine("训练状态=$status；ACWR=${gate.acwr ?: "缺"}。")
        val source = if (garmin?.optBoolean("trainingFocusCached") == true) "上次缓存" else "佳明"
        sb.appendLine("训练重点（$source）=${focus?.title ?: "缺"} ${focus?.json() ?: ""}。缺项不可按零计算，不得仅因某一项偏低而增加强度。")
        sb.appendLine("【近 14 天活动，缺失值未列出】")
        for (a in recentActivities(state, 14).take(40)) {
            val brief = JSONObject()
            for (k in listOf("date", "start", "typeKey", "name", "durationSec", "distanceM", "avgHR", "maxHR", "load", "teAerobic", "teAnaerobic", "vo2"))
                if (!a.isNull(k)) brief.put(k, a.opt(k))
            sb.appendLine(brief.toString().take(500))
        }
        val weeks = PlanEngine.generateWeeks(profile, template, state)
        val span = profile.planDates()?.workoutDaysFrom(iso) ?: 0
        val last = addDays(iso, span - 1).toString()
        sb.appendLine("【排课范围】目标日当天及以后不排课，手动安排及已完成日期不可改动。恢复有氧默认按 E1 心率控制。")
        if (span == 0) sb.appendLine("今天不在训练期内，不要生成训练安排。")
        for (i in 0 until span) {
            val date = addDays(iso, i).toString()
            val week = weeks.getOrNull(weeks.indexForDate(date)) ?: continue
            val day = week.days.first { it.iso == date }
            sb.appendLine("${day.iso} ${week.label} ${day.role} ${day.dynStatus ?: "未评估"}；" +
                day.items.joinToString { it.title + " " + it.segs.joinToString { seg -> "${seg.zone} ${seg.min}分" } +
                    it.list.joinToString { ex -> ex.name + ex.detail } })
        }
        for (key in listOf("done", "checks", "overrides")) {
            val src = state.optJSONObject(key) ?: continue
            val data = JSONObject()
            val first = addDays(iso, -27).toString()
            for (k in src.keys()) {
                if (k.take(10) !in first..last) continue
                if (key == "overrides" && (!profile.canSchedule(k) || state.manualOverride(k).isBlank())) continue
                data.put(k, src.opt(k))
            }
            sb.appendLine("$key=${data.toString().take(1600)}")
        }
        // 用户手动改过的周（换长课日/质量日、整周 85%/70% 缩放）：AI 调整时必须保留，不能撤销。
        val weekEdits = state.optJSONObject("weekEdits")
        if (weekEdits != null && weekEdits.length() > 0) {
            val rows = weekEdits.keys().asSequence().sorted().mapNotNull { k ->
                weekEdits.optJSONObject(k)?.let { e ->
                    val parts = ArrayList<String>()
                    if (e.has("longDay")) parts += "长课日=${e.optInt("longDay")}"
                    if (e.has("qualityDay")) parts += "质量日=${e.optInt("qualityDay")}"
                    if (e.has("scale")) parts += "缩放=${e.optDouble("scale", 1.0)}"
                    "$k(${parts.joinToString(",")})"
                }
            }.toList()
            if (rows.isNotEmpty()) sb.appendLine("【用户手动改过的周 weekEdits（必须保留）】" + rows.joinToString("；").take(600))
        }
        // Plan vs actual: the last 14 days, with the manually linked activity, completion flag and AI verdict.
        val actsAll = garmin?.optJSONArray("activities") ?: JSONArray()
        val links = state.optJSONObject("activityLinks") ?: JSONObject()
        val reviews = state.optJSONObject("dayReviews") ?: JSONObject()
        sb.appendLine("【计划 vs 实际｜最近 14 天】计划=当日课表；实际=当天活动（[已关联]=用户手动关联到该天）")
        for (k in 13 downTo 0) {
            val d = addDays(iso, -k).toString()
            val pd = weeks.dayForDate(d)
            val planned = pd?.takeIf { !it.isNotice }?.let { day ->
                day.calendarTitle + "｜" + day.items.joinToString(" + ") { it.title } + "（" +
                    day.items.sumOf { item -> item.segs.sumOf { it.min } } + "分）"
            } ?: "无课表"
            val linkedId = links.optString(d, "")
            val acts = ArrayList<JSONObject>()
            for (a in 0 until actsAll.length()) {
                val o = actsAll.optJSONObject(a) ?: continue
                if (o.optString("date", o.optString("start", "").take(10)) == d) acts += o
            }
            val actual = if (acts.isEmpty()) "无活动" else acts.joinToString("；") { a ->
                (if (a.optString("id", "") == linkedId && linkedId.isNotEmpty()) "[已关联] " else "") +
                    a.optString("name", a.optString("typeKey", "活动")) + " " +
                    "%.2fkm".format(Locale.ROOT, a.optDouble("distanceM", 0.0) / 1000.0) + " " +
                    "${(a.optDouble("durationSec", 0.0) / 60.0).roundToInt()}分" +
                    (if (a.optDouble("avgHR", 0.0) > 0) " 均心${a.optDouble("avgHR", 0.0).roundToInt()}" else "")
            }
            val done = if (state.optJSONObject("done")?.optBoolean(d, false) == true) "已完成" else "未完成"
            val verdict = reviews.optJSONObject(d)?.optString("verdict", "").orEmpty()
            if (pd != null && !pd.isNotice || acts.isNotEmpty()) {
                sb.appendLine("$d｜计划=$planned｜实际=$actual｜$done" + if (verdict.isNotBlank()) "｜AI评判=$verdict" else "")
            }
        }
        val locked = state.optJSONObject("dayPlans")?.keys()?.asSequence()?.filter { key ->
            state.optJSONObject("dayPlans")?.optJSONObject(key)?.optString("origin", "user") == "user"
        }?.toList().orEmpty()
        if (locked.isNotEmpty()) sb.appendLine("【用户手动编辑的日期（不要修改这些天的课表）】" + locked.joinToString("、"))
        sb.appendLine(CoachKnowledgeV2.contextBlock(state, profile, iso, template))
        CoachMemory.block(state).takeIf { it.isNotBlank() }?.let { sb.appendLine(it) }
        if (!question.isNullOrBlank()) CoachKnowledgeV2.questionBlock(question).takeIf { it.isNotBlank() }?.let { sb.appendLine(it) }
        return sb.toString()
    }

    fun extractJson(text: String): JSONObject? {
        // 模型可能在严格 JSON 之后追加隐藏记忆块；先剥掉再解析。
        val cleaned = CoachMemory.strip(text).trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        if (!cleaned.startsWith('{') || !cleaned.endsWith('}')) return null
        return runCatching {
            val tokener = org.json.JSONTokener(cleaned)
            val root = tokener.nextValue() as? JSONObject
            root?.takeIf { tokener.nextClean().code == 0 }
        }.getOrNull()
    }

    private const val PLAN_RULES = "严格按日期顺序。每天 1–3 项，最多一项有氧和一项力量或康复。rest 单独使用，不带动作。仅有氧、跑步或测试填写 segs，分钟为正整数，每天至多 150 分钟，Z3 及以上合计不超过 40 分钟，Z5 至多 10 分钟。仅力量或康复填写 list，detail 用 3×10 次或 3×30 秒格式，每动作最多 6 组。禁止连续质量课，疼痛达到 4/10、严重疲劳或存在红旗时只可全休。"

    fun modelInitPrompt(state: JSONObject, profile: Profile, template: TemplatePlan, iso: String): String {
        val count = profile.planDates()?.workoutDaysFrom(iso) ?: 0
        if (count == 0) return "今天不在训练期内，不生成课表。"
        return """
${buildContext(state, profile, template, iso)}
【任务】请根据以上全部资料，先为这名运动员选择/调整一个主训练模型并给出详细理由，然后生成从 $iso 到 ${addDays(iso, count - 1)} 的连续 $count 天个性化课表（包含休息日）。
可用模型 code：rehab_return（低冲击康复/跑量重建）、norway_double（挪威双阈值适配版）、daniels（Daniels E/M/T/I/R）、polarized（80/20极化）、block_periodization（分块周期化）。
要求：必须尊重伤情与康复红线；每个训练项具体到强度、时长、组数、心率区间或RPE；避免连续高强度；给出康复动作；如果没有足够数据要明确说明。
$PLAN_RULES
只输出严格 JSON（不要 markdown）：
{"modelCode":"rehab_return|norway_double|daniels|polarized|block_periodization","modelName":"中文模型名","reason":"200字内理由","summary":"今日核心建议(120字内)","days":[{"date":"YYYY-MM-DD","role":"今日角色","tone":"rest|low|hard|test","reason":"为什么","items":[{"type":"elliptical|running|strength|rehab|rest|test","short":"短名称","title":"完整标题","note":"执行要点与监测","segs":[{"label":"段落","min":10,"res":"1","inc":"4-6","rpm":"80-84","zone":"warm|e1|e2|z3|z4|z5|rec"}],"list":[{"name":"动作","detail":"3×10 次，保留余力"}]}]}]}
""".trimIndent()
    }

    fun adjustPrompt(state: JSONObject, profile: Profile, template: TemplatePlan, iso: String): String {
        if (!profile.canSchedule(iso)) return "今天不在训练期内，不生成课表。"
        return """
${buildContext(state, profile, template, iso)}
【任务】请作为教练，根据今日恢复、训练状态、负荷焦点、近期活动和伤情，对 $iso 的课表做一次动态调整（不是简单复述模板）。若恢复绿灯可保持并给出小幅渐进/技术重点；黄灯降低强度或时长15-25%；红灯改为休息/康复/低冲击E1；康复疼痛优先。必须输出可直接执行的今日课表。
$PLAN_RULES
只输出严格 JSON（不要 markdown）：
{"summary":"今日建议(100字内)","reason":"调整依据(80字内)","day":{"date":"$iso","role":"角色","tone":"rest|low|hard|test","reason":"原因","items":[{"type":"elliptical|running|strength|rehab|rest|test","short":"短名称","title":"完整标题","note":"执行要点","segs":[{"label":"段落","min":10,"res":"1","inc":"4-6","rpm":"80-84","zone":"warm|e1|e2|z3|z4|z5|rec"}],"list":[{"name":"动作","detail":"3×10 次，保留余力"}]}]}}
""".trimIndent()
    }

    fun parsePlanDay(iso: String, o: JSONObject) = CoachPlanCodec.day(iso, o)

    internal fun needsAssessment(coach: JSONObject?, iso: String): Boolean {
        if (presets.none { it.code == coach?.optString("model", "") }) return true
        val updated = runCatching { LocalDate.parse(coach?.optString("modelUpdatedAt", "")?.take(10)) }.getOrNull() ?: return true
        return ChronoUnit.DAYS.between(updated, LocalDate.parse(iso)) !in 0..27
    }

    internal fun requestPlan(iso: String, initialize: Boolean, prompt: String,
                             expectedDays: Int = if (initialize) 7 else 1, send: (String) -> String): CoachPlanCodec.Response? {
        if (expectedDays !in 1..7) return null
        val first = CoachPlanCodec.decode(send(prompt), iso, initialize, expectedDays)
        if (first != null) return first
        return CoachPlanCodec.decode(send(prompt + "\n上一次输出未通过校验。请重新生成完整、严格、符合日期和剂量要求的 JSON，省略所有解释和代码围栏。"), iso, initialize, expectedDays)
    }

    /** Judge whether the manually linked activity actually completed the planned session. */
    fun completionPrompt(state: JSONObject, profile: Profile, template: TemplatePlan, iso: String, activityId: String): String {
        val weeks = PlanEngine.generateWeeks(profile, template, state)
        val day = weeks.dayForDate(iso)
        val act = recentActivities(state, 60).firstOrNull { it.optString("id", "") == activityId }
        val sb = StringBuilder()
        sb.appendLine("【日期】$iso（周${dowOf(iso)}）")
        val planned = day?.let { d ->
            d.calendarTitle + "｜" + d.items.joinToString(" + ") { item ->
                item.title + " " + item.segs.joinToString { "${it.zone} ${it.min}分" } + item.list.joinToString { " ${it.name} ${it.detail}" }
            }
        } ?: "无课表"
        sb.appendLine("【当日课表】$planned")
        sb.appendLine("【心率区间 bpm】" + listOf("warm", "e1", "e2", "z3", "z4", "z5").joinToString { "$it=${PlanEngine.hrText(profile, it)}" })
        sb.appendLine("【恢复与目标】目标=${profile.goal} ${profile.goalDate}；伤情=${profile.injury}；模式=${profile.mode}")
        val brief = JSONObject()
        if (act != null) {
            for (k in listOf("date", "typeKey", "name", "durationSec", "distanceM", "avgHR", "maxHR", "cadence", "load", "teAerobic", "teAnaerobic"))
                if (!act.isNull(k)) brief.put(k, act.opt(k))
        }
        sb.appendLine("【用户手动关联的实际活动】" + (if (act != null) brief.toString() else "未找到该活动"))
        sb.appendLine("【今日恢复记录】" + (PlanEngine.recordForDate(state, iso)?.let(::recoveryContext) ?: "未记录"))
        sb.appendLine("【任务】只依据以上数据判断这份课表的完成情况：是否完成（完成 / 部分完成 / 未完成 / 超量）、强度或时长是否偏离、下一次要注意什么。不预测成绩、不做医疗诊断、不编造缺失数据。")
        sb.appendLine("只输出严格 JSON（不要 markdown）：")
        sb.appendLine("{\"verdict\":\"完成|部分完成|未完成|超量\",\"score\":0-100的整数,\"comment\":\"100 字以内的中文评语\"}")
        return sb.toString()
    }

    internal fun parseCompletion(text: String): JSONObject? {
        val root = extractJson(text) ?: return null
        val verdict = root.optString("verdict", "").trim().takeIf { it in setOf("完成", "部分完成", "未完成", "超量") } ?: return null
        val score = root.optInt("score", -1).takeIf { it in 0..100 } ?: -1
        val comment = root.optString("comment", "").trim().take(240)
        return JSONObject().put("verdict", verdict).put("score", score).put("comment", comment)
    }

    internal fun requestCompletion(prompt: String, send: (String) -> String): JSONObject? {
        parseCompletion(send(prompt))?.let { return it }
        return parseCompletion(send(prompt + "\n上一次输出未通过校验。请只输出规定的严格 JSON，不要任何解释或代码围栏。"))
    }

    fun localAdapt(store: PaceStore, profile: Profile, template: TemplatePlan, iso: String): String {
        if (!profile.canSchedule(iso)) return profile.dateNotice(iso, store.data).dynDetail
        if (store.done(iso)) return "今日训练已完成，保留原记录。"
        val local = JSONObject(store.data.toString())
        local.remove("_rev")   // 副本被改动过，不能沿用原状态的修订号缓存键
        local.optJSONObject("dayPlans")?.optJSONObject(iso)?.takeIf { it.optString("origin", "ai") == "ai" }?.let {
            local.optJSONObject("dayPlans")?.remove(iso)
        }
        val day = PlanEngine.generateWeeks(profile, template, local).dayForDate(iso)
        val detail = day?.dynDetail?.takeIf { it.isNotBlank() } ?: "本地规则已按恢复与负荷自动调整"
        store.mutate { st ->
            val coach = st.optJSONObject("coach") ?: JSONObject().also { st.put("coach", it) }
            val plans = st.optJSONObject("dayPlans")
            if (plans != null && plans.optJSONObject(iso)?.optString("origin", "ai") == "ai") plans.remove(iso)
            st.put("aiSummary", detail)
            coach.put("lastAdjustAt", java.time.LocalDateTime.now().toString())
            coach.put("lastSummary", detail)
            if (!coach.has("model") || coach.optString("model", "").isBlank()) {
                val code = inferModel(profile, st)
                coach.put("model", code); coach.put("modelName", modelName(code))
                coach.put("modelReason", "根据用户资料、伤情和训练日自动选择")
            }
        }
        return detail
    }

    fun calendarDaysBack(iso: String, days: Int): List<String> {
        val base = try { LocalDate.parse(iso) } catch (_: Exception) { LocalDate.now() }
        return (0 until days).map { base.minusDays(it.toLong()).toString() }.toList()
    }
}
