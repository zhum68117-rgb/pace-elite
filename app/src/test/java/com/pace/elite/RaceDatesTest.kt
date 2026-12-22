package com.pace.elite

import java.time.LocalDate
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class RaceDatesTest {
    private val today = LocalDate.now()
    private val template = TemplatePlan()
    private fun iso(offset: Int) = today.plusDays(offset.toLong()).toString()
    private fun profile(left: Int = 2, start: Int = -6) = testProfile(
        mode = "running", injury = "无", startDate = iso(start), goalDate = iso(left),
        trainDays = (0..6).toList()
    )
    private fun weeks(p: Profile, st: JSONObject = JSONObject()) = PlanEngine.generateWeeks(p, template, st)

    @Test fun everyFinishWeekdayStopsOnRaceEvenAcrossTrainingBlocks() {
        for (offset in listOf(0, 7, 77, 84, 126, 168)) for (weekday in 0..6) {
            val p = profile(offset + weekday)
            val w = weeks(p)
            val all = w.flatMap { it.days }
            assertEquals(p.startDate,all.first().iso)
            assertEquals(p.goalDate,all.last().iso)
            assertEquals(offset+weekday+7,all.size)
            assertEquals("比赛日", all.last().role)
            assertTrue(all.last().items.isEmpty())
            assertEquals(1,all.count { it.isNotice })
            assertTrue(w.last().label.endsWith("比赛周"))
            assertTrue(w.all { it.days.size in 1..7 })
            assertEquals(-1,w.indexForDate(iso(offset+weekday+1)))
        }
    }

    @Test fun oldManualAndAiPlansCannotReachTheRaceOrFollowingWeek() {
        val p = profile()
        val st = JSONObject()
        val overrides = JSONObject()
        val plans = JSONObject()
        for (i in 1..10) {
            val key = iso(i)
            overrides.put(key,"long")
            plans.put(key,JSONObject().put("date",key).put("role","旧课"))
        }
        st.put("overrides", overrides).put("coach",JSONObject().put("dayPlans", plans))
            .put("done",JSONObject().put(iso(4),true))
        val before = st.toString()
        val w = weeks(p, st)
        assertEquals("长课",w.dayForDate(iso(1))?.manualTitle)
        assertNull(w.dayForDate(iso(2))?.manualTitle)
        assertNull(w.dayForDate(iso(3)))
        assertTrue(PlanEngine.overrideOptions(p,template,st,iso(1)).isNotEmpty())
        for (i in listOf(2,3,7,10,-7)) assertTrue(PlanEngine.overrideOptions(p,template,st,iso(i)).isEmpty())
        assertEquals(before,st.toString())
    }

    @Test fun staleWorkoutCannotBeSentToWatchAfterMovingRaceEarlier() {
        val st = JSONObject().put("overrides",JSONObject().put(iso(3),"e2"))
        val active = profile(14)
        val workout = weeks(active,st).dayForDate(iso(3))!!
        assertEquals(1, GarminWorkouts.buildPayloads(workout,active).length())
        for (n in 0..3) assertEquals(0, GarminWorkouts.buildPayloads(workout, profile(n)).length())
        assertEquals(0, GarminWorkouts.buildPayloads(workout,profile(14,4)).length())
    }

    @Test fun navigationClampsToRemainingWeekdays() {
        val monday = today.plusDays((8 - today.dayOfWeek.value).toLong())
        val p = profile().copy(goalDate = monday.plusDays(1).toString())
        val w = weeks(p)
        assertEquals(2,w.last().days.size)
        assertEquals(p.goalDate,w.last().closestDay(monday.minusDays(1).toString()).iso)
        assertEquals(monday.toString(),w.last().closestDay(monday.minusDays(7).toString()).iso)
        assertEquals(w.lastIndex,w.indexForDate(p.goalDate))
        assertEquals(-1,w.indexForDate(monday.plusDays(2).toString()))
    }

    @Test fun expiredInvalidAndInvertedDatesHaveNoWorkoutFallback() {
        for (p in listOf(profile(-1),profile(1,2),profile().copy(goalDate="2027-02-29"),
            profile().copy(goalDate=""),profile().copy(startDate="2026-04-31"))) {
            val w = weeks(p)
            assertTrue(w.isEmpty())
            assertEquals(-1,w.indexForDate(iso(0)))
            assertNull(w.dayForDate(iso(0)))
            assertTrue(PlanEngine.overrideOptions(p,template,JSONObject(),iso(0)).isEmpty())
            val marker = p.dateNotice(iso(0),JSONObject())
            assertEquals(iso(0),marker.iso)
            assertTrue(marker.isNotice)
            assertFalse(marker.isRestDay)
            assertNull(dayTrainingTarget(marker,p))
            assertEquals(0,GarminWorkouts.buildPayloads(marker,p).length())
        }
    }

    @Test fun sameDayOnlyShowsTheRaceAndPreservesHealthAlerts() {
        val p = profile(0,0)
        val st = JSONObject().put("daily",JSONObject().put(iso(0),JSONObject().put("pain",5)))
        val marker = weeks(p,st).single().days.single()
        assertTrue(marker.isNotice)
        assertEquals(iso(0),marker.iso)
        assertEquals("red",marker.dynStatus)
        assertTrue(marker.dynReasons.isNotEmpty())
        assertFalse(p.canSchedule(iso(0)))
    }

    @Test fun futureStartUsesActualStartInsteadOfInventingEarlierRestDays() {
        val p = profile(24,12)
        val w = weeks(p)
        assertEquals(iso(12),w.first().days.first().iso)
        assertEquals(-1,w.indexForDate(iso(0)))
        assertEquals("计划尚未开始",p.dateNotice(iso(0),JSONObject()).role)
        assertEquals(0,p.planDates()!!.workoutDaysFrom(iso(0)))
        assertEquals(1,p.planDates()!!.workoutDaysFrom(iso(23)))
        assertEquals(0,p.planDates()!!.workoutDaysFrom(iso(24)))
    }

    @Test fun rehabilitationGoalUsesNeutralEndLabel() {
        val w = weeks(profile(1).copy(goal = "康复"))
        assertEquals("目标日",w.last().days.last().role)
        assertTrue(w.last().label.endsWith("目标周"))
    }

    @Test fun leapDayAndLongHorizonAreSupportedWithoutLoadingAllFutureWorkouts() {
        assertNotNull(planDate("2028-02-29"))
        assertNull(planDate("2027-02-29"))
        val p = profile().copy(goalDate="9999-12-31")
        val w = weeks(p)
        assertTrue(w.size > 100000)
        assertEquals(iso(0),w.dayForDate(iso(0))?.iso)
        assertEquals(7,p.planDates()!!.workoutDaysFrom(iso(0)))
    }
}
