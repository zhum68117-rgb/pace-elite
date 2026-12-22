package com.pace.elite

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ProfileValidationTest {
    private val future = LocalDate.now().plusWeeks(16).toString()
    private val valid = testProfile(goalDate = future)

    @Test fun freshProfileHasNoPrefilledPersonalData() {
        val p = Profile()
        assertEquals("", p.name)
        assertEquals("", p.goal)
        assertEquals("", p.goalDate)
        assertEquals("", p.mode)
        assertEquals("", p.injury)
        assertEquals(0, p.lthr)
        assertEquals(0, p.baseRhr)
        assertEquals(0, p.baseHrv)
        assertEquals(0.0, p.baseSleep, 0.0)
        assertEquals(0, p.resBase)
        assertEquals("", p.startDate)
        assertTrue(p.trainDays.isEmpty())
        assertEquals(-1, p.longDay)
        assertEquals(-1, p.qualityDay)
        assertFalse(p.onboarded)
        assertFalse(p.isComplete())
        assertNotNull(profileProblem(p))
    }

    @Test fun fullyFilledProfilePasses() {
        assertNull(profileProblem(valid))
        assertTrue(valid.isComplete())
    }

    @Test fun everyPersonalFieldIsRequired() {
        val cases = listOf(
            "name" to valid.copy(name = " "),
            "goal" to valid.copy(goal = ""),
            "goalDate empty" to valid.copy(goalDate = ""),
            "goalDate format" to valid.copy(goalDate = "2027/04/18"),
            "goalDate invalid day" to valid.copy(goalDate = "2026-02-30"),
            "startDate empty" to valid.copy(startDate = ""),
            "startDate invalid" to valid.copy(startDate = "2026-02-30"),
            "mode empty" to valid.copy(mode = ""),
            "mode unknown" to valid.copy(mode = "swim"),
            "injury empty" to valid.copy(injury = ""),
            "lthr 0" to valid.copy(lthr = 0),
            "lthr low" to valid.copy(lthr = 79),
            "lthr high" to valid.copy(lthr = 241),
            "rhr 0" to valid.copy(baseRhr = 0),
            "rhr high" to valid.copy(baseRhr = 121),
            "hrv 0" to valid.copy(baseHrv = 0),
            "hrv high" to valid.copy(baseHrv = 301),
            "resBase negative" to valid.copy(resBase = -1),
            "resBase high" to valid.copy(resBase = 31),
            "trainDays empty" to valid.copy(trainDays = emptyList()),
            "longDay missing" to valid.copy(longDay = -1),
            "longDay not a training day" to valid.copy(trainDays = listOf(1, 2, 3), longDay = 5, qualityDay = 2),
            "qualityDay missing" to valid.copy(qualityDay = -1),
            "qualityDay equals longDay" to valid.copy(qualityDay = valid.longDay)
        )
        for ((label, p) in cases) assertNotNull(label, profileProblem(p))
    }

    @Test fun datesAndHeartRatesMustBeConsistent() {
        assertNotNull(profileProblem(valid.copy(startDate = future, goalDate = LocalDate.parse(future).minusDays(1).toString())))
        assertNotNull(profileProblem(valid.copy(lthr = 90, baseRhr = 95)))
        assertNotNull(profileProblem(valid.copy(lthr = 90, baseRhr = 90)))
        assertNull(profileProblem(valid.copy(lthr = 180, baseRhr = 48)))
    }

    @Test fun singleTrainingDayNeedsNoSeparateQualityDay() {
        val p = valid.copy(trainDays = listOf(3), longDay = 3, qualityDay = -1)
        assertNull(profileProblem(p))
    }

    @Test fun lowImpactModeNeedsRehabPhase() {
        val p = valid.copy(mode = "elliptical")
        assertNotNull(profileProblem(p))
        assertNull(profileProblem(p.copy(injury = "膝外侧肌腱康复期")))
    }

    @Test fun goalDateInThePastIsValidButProducesNoPlan() {
        val p = valid.copy(startDate = LocalDate.now().minusDays(30).toString(), goalDate = LocalDate.now().minusDays(2).toString())
        assertNull(profileProblem(p))
        assertEquals(0, PlanEngine.generateWeeks(p, TemplatePlan(), JSONObject()).size)
    }

    @Test fun surroundingWhitespaceIsIgnored() {
        assertNull(profileProblem(valid.copy(name = "  张三  ", goal = " 10km ", injury = " 无伤病 ")))
        assertNotNull(profileProblem(valid.copy(name = "   ")))
    }
}
