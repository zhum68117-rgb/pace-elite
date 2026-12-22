package com.pace.elite

import org.json.JSONArray

internal data class MuscleTargets(val primary: Set<String>, val secondary: Set<String>)

internal object GarminMuscles {
    private val byCategory = mutableMapOf<String, MutableMap<String, MuscleTargets>>()
    private val unambiguous = mutableMapOf<String, MuscleTargets?>()
    private val separators = Regex("[^A-Z0-9\u3400-\u9FFF]+")
    private val camel = Regex("([a-z])([A-Z])")

    init {
        var entries = mutableMapOf<String, MuscleTargets>()
        fun muscles(s: String) = if (s.isEmpty()) emptySet() else s.split(',').toSet()
        for (line in garminMuscleData.lineSequence()) {
            if (line.isEmpty()) continue
            if (line.startsWith('@')) {
                entries = mutableMapOf()
                byCategory[line.drop(1)] = entries
                continue
            }
            val (primary, secondary, ids) = line.split('|')
            val targets = MuscleTargets(muscles(primary), muscles(secondary))
            for (id in ids.split(' ')) {
                val key = id.trim('_')
                entries[key] = targets
                // A name like ROW has different targets for suspension, sled and free weights.
                if (key != "*") {
                    unambiguous[key] = if (key in unambiguous && unambiguous[key] != targets) null else targets
                }
            }
        }
    }

    private val labels = mapOf(
        "SIT_UP" to "仰卧起坐", "TRICEPS_EXTENSION" to "三头肌伸展", "FLYE" to "胸部飞鸟",
        "BENCH_PRESS" to "卧推", "BARBELL_BENCH_PRESS" to "杠铃卧推", "DUMBBELL_BENCH_PRESS" to "哑铃卧推",
        "LATERAL_RAISE" to "侧平举", "FRONT_RAISE" to "前平举", "SHOULDER_PRESS" to "肩部推举",
        "OVERHEAD_BARBELL_PRESS" to "杠铃过顶推举", "CURL" to "二头弯举", "PULL_UP" to "引体向上",
        "ROW" to "划船", "SEATED_CABLE_ROW" to "坐姿绳索划船", "DUMBBELL_ROW" to "哑铃划船",
        "LAT_PULLDOWN" to "高位下拉", "SQUAT" to "深蹲", "LUNGE" to "弓步", "STEP_UP" to "登阶",
        "DEADLIFT" to "硬拉", "ROMANIAN_DEADLIFT" to "罗马尼亚硬拉", "STRAIGHT_LEG_DEADLIFT" to "直腿硬拉",
        "LEG_PRESS" to "腿举", "LEG_CURL" to "腿弯举", "LEG_EXTENSION" to "腿屈伸",
        "CALF_RAISE" to "提踵", "GLUTE_BRIDGE" to "臀桥", "PLANK" to "平板支撑", "CORE" to "核心",
        "SIDE_PLANK" to "侧平板支撑", "DEAD_BUG" to "死虫", "RUSSIAN_TWIST" to "俄罗斯转体",
        "CRUNCH" to "卷腹", "PUSH_UP" to "俯卧撑", "SHRUG" to "耸肩", "FACE_PULL" to "面拉",
        "SINGLE_LEG_HIP_RAISE" to "单腿桥", "HIP_RAISE" to "臀部抬升", "LEG_ADDUCTION" to "髋内收",
        "LEG_ABDUCTION" to "髋外展", "LATERAL_BAND_WALKS" to "弹力带蟹步", "GOOD_MORNING" to "早安式",
        "DUMBBELL_WRIST_CURL" to "哑铃腕弯举", "INCLINE_REVERSE_FLYE" to "上斜反向飞鸟"
    )
    private val aliases = labels.entries.associate { it.value to it.key } + mapOf(
        "RDL" to "ROMANIAN_DEADLIFT", "SINGLE_LEG_ROMANIAN_DEADLIFT" to "ROMANIAN_DEADLIFT",
        "STIFF_LEG_DEADLIFT" to "STRAIGHT_LEG_DEADLIFT", "单腿硬拉" to "SINGLE_LEG_BARBELL_DEADLIFT",
        "腿后弯举" to "LEG_CURL", "俯卧腿弯举" to "LEG_CURL", "坐姿腿弯举" to "LEG_CURL",
        "等长腿弯举" to "LEG_CURL", "弹力带腿弯举" to "LEG_CURL", "北欧挺" to "LEG_CURL",
        "NORDIC_CURL" to "LEG_CURL", "NORDIC_HAMSTRING_CURL" to "LEG_CURL",
        "台阶提踵" to "CALF_RAISE", "HIP_THRUST" to "HIP_RAISE", "臀推" to "HIP_RAISE",
        "单腿臀桥" to "SINGLE_LEG_HIP_RAISE", "HIP_BRIDGE" to "HIP_RAISE",
        "HIP_ADDUCTION" to "LEG_ADDUCTION", "HIP_ABDUCTION" to "LEG_ABDUCTION",
        "分腿蹲" to "LUNGE", "蟹步" to "LATERAL_BAND_WALKS", "侧抬腿" to "SIDE_LYING_LEG_RAISE",
        "平板" to "PLANK", "侧平板" to "SIDE_PLANK", "PUSHUP" to "PUSH_UP", "PULLUP" to "PULL_UP",
        "BICEPS_CURL" to "CURL", "BICEP_CURL" to "CURL", "弯举" to "CURL", "腕弯举" to "DUMBBELL_WRIST_CURL",
        "WRIST_CURL" to "DUMBBELL_WRIST_CURL", "反向飞鸟" to "INCLINE_REVERSE_FLYE",
        "REVERSE_FLY" to "INCLINE_REVERSE_FLYE", "REVERSE_FLYE" to "INCLINE_REVERSE_FLYE",
        "REAR_DELT_FLY" to "INCLINE_REVERSE_FLYE", "DUMBBELL_REVERSE_FLY" to "INCLINE_REVERSE_FLYE",
        "CHEST_FLY" to "FLYE", "胸部推举" to "BENCH_PRESS", "肩推" to "SHOULDER_PRESS",
        "OHP" to "SHOULDER_PRESS", "弹力带划船" to "ROW", "三头肌下压" to "TRICEPS_EXTENSION"
    )

    fun normalize(raw: String) = raw.trim().replace(camel, "$1_$2").uppercase()
        .replace(separators, "_").trim('_').takeUnless { it == "NULL" || it == "UNKNOWN" }.orEmpty()

    fun label(name: String): String = when (name) {
        "BICEP_CURL", "BICEPS_CURL" -> "二头弯举"
        "CHEST_PRESS" -> "胸部推举"
        "CHEST_FLY" -> "胸部飞鸟"
        else -> labels[name]
    } ?: name.split('_').joinToString(" ") {
        it.lowercase().replaceFirstChar { c -> c.uppercase() }
    }.ifBlank { "未识别动作" }

    fun resolve(category: String, name: String): MuscleTargets? {
        val cat = aliases[category] ?: category
        val id = aliases[name] ?: name
        val exact = byCategory[cat]?.get(name) ?: byCategory[cat]?.get(id)
        if (exact != null) return exact
        // Prefer a specific movement over a category estimate. Do not match arbitrary substrings.
        return byCategory[id]?.get("*") ?: unambiguous[id] ?: when (id) {
            "GLUTE_BRIDGE" -> byCategory["HIP_RAISE"]?.get("*")
            "CHEST_PRESS" -> byCategory["BENCH_PRESS"]?.get("*")
            else -> byCategory[cat]?.get("*")
        }
    }
}

private enum class Side { LEFT, RIGHT, BOTH }
internal data class StrengthGroup(
    val name: String, var sets: Int = 0, var reps: Int = 0, var maxWeight: Double = 0.0, var duration: Double = 0.0
)

internal data class StrengthReport(
    val groups: Collection<StrengthGroup>, val unknown: Int,
    val left: MuscleTargets, val right: MuscleTargets
) {
    val count = groups.sumOf { it.sets }
}

// Path coordinates use two adjacent 724-unit views. Anatomical left is mirrored on the front.
internal fun anatomicalLeft(centerX: Float, back: Boolean) = if (back) centerX < 1086f else centerX > 362f

internal fun strengthReport(sets: JSONArray): StrengthReport {
    val rows = GarminExerciseSets.parse(sets)
    val groups = linkedMapOf<String, StrengthGroup>()
    val left = mutableSetOf<String>()
    val leftAssist = mutableSetOf<String>()
    val right = mutableSetOf<String>()
    val rightAssist = mutableSetOf<String>()
    var unknown = 0
    for (i in 0 until rows.length()) {
        val row = rows.getJSONObject(i)
        val category = GarminMuscles.normalize(row.optString("category"))
        val raw = GarminMuscles.normalize(row.optString("name"))
        val tokens = raw.split('_')
        val side = when (GarminMuscles.normalize(row.optString("side"))) {
            "LEFT", "L", "左", "左侧" -> Side.LEFT
            "RIGHT", "R", "右", "右侧" -> Side.RIGHT
            "" -> when {
                "LEFT" in tokens && "RIGHT" !in tokens || raw.startsWith("左") -> Side.LEFT
                "RIGHT" in tokens && "LEFT" !in tokens || raw.startsWith("右") -> Side.RIGHT
                else -> Side.BOTH
            }
            else -> Side.BOTH
        }
        val stripped = tokens.filterNot { it == "LEFT" || it == "RIGHT" }.joinToString("_")
            .removePrefix("左").removePrefix("右").trim('_')
        val name = if (stripped.startsWith("侧") && GarminMuscles.resolve("", stripped) == null) {
            stripped.removePrefix("侧").trim('_')
        } else stripped
        val targets = GarminMuscles.resolve(category, name)
        if (targets == null || targets.primary.isEmpty()) {
            unknown++
        } else {
            if (side != Side.RIGHT) { left += targets.primary; leftAssist += targets.secondary }
            if (side != Side.LEFT) { right += targets.primary; rightAssist += targets.secondary }
        }
        val suffix = when (side) { Side.LEFT -> " · 左"; Side.RIGHT -> " · 右"; Side.BOTH -> "" }
        val equipment = when (category) {
            "SLED" -> "雪橇"
            "SUSPENSION" -> "悬吊"
            "BANDED_EXERCISES" -> "弹力带"
            "SANDBAG" -> "沙袋"
            else -> ""
        }
        val movement = GarminMuscles.label(name.ifEmpty { category })
        val label = if (movement.startsWith(equipment)) movement + suffix else equipment + movement + suffix
        val group = groups.getOrPut(label) { StrengthGroup(label) }
        group.sets++
        group.reps += row.optInt("reps")
        group.duration += row.optDouble("durationSec", 0.0)
        group.maxWeight = maxOf(group.maxWeight, row.optDouble("weightKg", 0.0))
    }
    return StrengthReport(groups.values, unknown, MuscleTargets(left, leftAssist - left), MuscleTargets(right, rightAssist - right))
}
