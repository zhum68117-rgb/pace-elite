package com.pace.elite

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class StrengthHeatmapTest {
    private fun report(json: String) = strengthReport(JSONArray(json))

    @Test fun nestedCandidatesAndUnitsSurviveCacheRoundTrip() {
        val response = JSONObject("""{"exerciseSets":[
            {"setType":"REST","duration":58.1},
            {"setType":"ACTIVE","weight":20411.65,"duration":31.4,"repetitionCount":8,
             "exercises":[{"name":"SQUAT","category":"SQUAT","probability":11},
                          {"name":"OVERHEAD_BARBELL_PRESS","category":"SHOULDER_PRESS","probability":89}]},
            {"setType":"active","weightKg":10,"durationMs":18500,"reps":7,
             "exercise":{"exerciseName":"overheadBarbellPress","category":{"key":"SHOULDER_PRESS"}}}
        ]}""")
        val rows = GarminExerciseSets.parse(response)
        assertEquals(2, rows.length())
        assertEquals(1, rows.getJSONObject(0).getInt("index"))
        val result = strengthReport(JSONArray(rows.toString()))
        assertEquals(setOf("deltoids"), result.left.primary)
        assertEquals(0, result.unknown)
        val group = result.groups.single()
        assertEquals(2, group.sets)
        assertEquals(15, group.reps)
        assertEquals(20.41165, group.maxWeight, 0.00001)
        assertEquals(49.9, group.duration, 0.0001)
    }

    @Test fun legacyGramCacheAndExplicitUnitsAreNotInterchanged() {
        val result = report("""[
          {"name":"LEG_CURL","reps":5,"weight":39000,"durationSec":15},
          {"name":"SQUAT","weight":20,"weightUnit":"lb","reps":2},
          {"name":"PLANK","weightKg":4,"weight":3,"durationSec":5000},
          {"name":"CURL","weight":0.5,"weightUnit":"kg"},
          {"name":"ROW","weight":-1}
        ]""")
        assertEquals(listOf(39.0, 20 * 0.45359237, 4.0, 0.5, 0.0), result.groups.map { it.maxWeight })
        assertEquals(5000.0, result.groups.elementAt(2).duration, 0.0)
    }

    @Test fun unknownOrTiedCandidatesKeepTheirSetsWithoutInventingTargets() {
        val result = report("""[
          {"setType":"ACTIVE","repetitionCount":9,"exercises":[
           {"category":"UNKNOWN","name":null,"probability":99.6},{"category":"CURL","probability":0.4}]},
          {"setType":"ACTIVE","repetitionCount":1,"exercises":[
           {"category":"CURL","probability":50},{"category":"BENCH_PRESS","probability":50}]},
          {"setType":"ACTIVE","exercises":[{"category":"SQUAT","probability":0}]},
          {"setType":"REST","reps":12,"name":"PLANK"}
        ]""")
        assertEquals(3, result.count)
        assertEquals(3, result.unknown)
        assertEquals(10, result.groups.single().reps)
        assertEquals("未识别动作", result.groups.single().name)
        assertTrue(result.left.primary.isEmpty() && result.right.primary.isEmpty())
    }

    @Test fun exactMovementsOverrideGenericCategoriesAndSubstringMatches() {
        val examples = listOf(
            Triple("FLYE", "INCLINE_REVERSE_FLYE", setOf("deltoids", "trapezius")),
            Triple("ROW", "FACE_PULL", setOf("deltoids", "trapezius")),
            Triple("CURL", "DUMBBELL_WRIST_CURL", setOf("forearm")),
            Triple("PLANK", "SIDE_PLANK", setOf("obliques")),
            Triple("SQUAT", "LEG_PRESS", setOf("quadriceps")),
            Triple("HIP_STABILITY", "SLIDING_HIP_ADDUCTION", setOf("adductors")),
            Triple("DEADLIFT", "ROMANIAN_DEADLIFT", setOf("gluteal", "hamstring")),
            Triple("BANDED_EXERCISES", "DEADLIFT", setOf("gluteal", "hamstring")),
            Triple("DEADLIFT", "DEADLIFT", setOf("hamstring", "lower-back"))
        )
        examples.forEach { (category, name, expected) ->
            assertEquals(name, expected, GarminMuscles.resolve(category, name)?.primary)
        }
        assertNull(GarminMuscles.resolve("", "BALL_THROW"))
        assertNull(GarminMuscles.resolve("", "BUTTERFLY_STROKE"))
        assertNull(GarminMuscles.resolve("", "NARROW_STANCE"))
    }

    @Test fun categoryOnlyAndLocalizedNamesRemainSupported() {
        val result = report("""[
          {"setType":"ACTIVE","exercises":[{"category":"LEG_CURL","name":null}]},
          {"exerciseName":"反向飞鸟","category":"FLYE"},
          {"name":"RDL"},{"name":"弹力带蟹步"},{"name":"mystery"}
        ]""")
        assertEquals(5, result.count)
        assertEquals(1, result.unknown)
        assertEquals("腿弯举", result.groups.first().name)
        assertEquals(setOf("hamstring","deltoids","trapezius","gluteal"), result.right.primary)
        assertFalse("chest" in result.right.secondary)
    }

    @Test fun leftAndRightAreAggregatedSeparatelyWithPrimaryPriority() {
        val result = report("""[
          {"exercise":{"exerciseName":"LEG_CURL","exerciseSide":"LEFT"}},
          {"name":"right-leg-press"},
          {"exerciseName":"LEG_PRESS","side":"L"}
        ]""")
        assertEquals(setOf("hamstring","quadriceps"), result.left.primary)
        assertEquals(setOf("quadriceps"), result.right.primary)
        assertFalse("hamstring" in result.left.secondary)
        assertTrue("hamstring" in result.right.secondary)
        assertEquals(3, result.groups.size)
        assertEquals("腿弯举 · 左", result.groups.first().name)
        assertTrue(anatomicalLeft(423f, false))
        assertFalse(anatomicalLeft(280f, false))
        assertTrue(anatomicalLeft(985f, true))
        assertFalse(anatomicalLeft(1170f, true))
    }

    @Test fun singleLegDoesNotImplyASideAndUprightIsNotRight() {
        val result = report("""[{"name":"SINGLE_LEG_HIP_RAISE"},{"name":"DUMBBELL_UPRIGHT_ROW"}]""")
        assertEquals(result.left, result.right)
        assertTrue("gluteal" in result.left.primary && "deltoids" in result.left.primary)
    }

    @Test fun localizedSidesAndNestedMovementTakePriorityOverSetLabels() {
        val result = report("""[
          {"name":"左侧平板支撑"},
          {"exercise":"RIGHT_LEG_CURL"},
          {"exercise":{},"displayName":"第 3 组","exercises":[{"name":"BARBELL_WRIST_CURL","category":"CURL","side":"right"}]}
        ]""")
        assertEquals(0, result.unknown)
        assertEquals(setOf("obliques"), result.left.primary)
        assertEquals(setOf("hamstring", "forearm"), result.right.primary)
    }

    @Test fun duplicateNamesAcrossEquipmentAreSeparateGroups() {
        val result = report("""[
          {"name":"ROW","category":"ROW"},
          {"name":"ROW","category":"SLED"},
          {"name":"ROW","category":"SUSPENSION"}
        ]""")
        assertEquals(listOf("划船","雪橇划船","悬吊划船"), result.groups.map { it.name })
    }

    @Test fun everyProjectedCatalogEntryUsesOnlyExistingBodyPaths() {
        val slugs = (V4BodyFront + V4BodyBack).map { it.slug }.toSet()
        var count = 0
        var category = ""
        val seen = mutableSetOf<String>()
        for (line in garminMuscleData.lineSequence().filter { it.isNotEmpty() }) {
            if (line.startsWith('@')) {
                category = line.drop(1)
                continue
            }
            val (primary, secondary, ids) = line.split('|')
            fun parts(s: String) = s.split(',').filter(String::isNotEmpty).toSet()
            assertTrue(slugs.containsAll(parts(primary) + parts(secondary)))
            assertTrue(parts(primary).intersect(parts(secondary)).isEmpty())
            for (id in ids.split(' ').filter { it != "*" }) {
                val key = GarminMuscles.normalize(id)
                assertTrue(seen.add("$category/$key"))
                assertEquals("$category/$id", MuscleTargets(parts(primary), parts(secondary)),
                    GarminMuscles.resolve(category, key))
                count++
            }
        }
        assertEquals(1536, count)
    }
}
