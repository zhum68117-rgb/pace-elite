package com.pace.elite

import org.junit.Assert.*
import org.junit.Test

class ChartScrubTest {
    @Test fun dragKeepsTheReadingEvenWhenRevisitingTheOriginalSample() {
        val drag = ChartScrub(2, 2, 10f)
        assertTrue(drag.move(45f, 2f, 5, false))
        assertTrue(drag.horizontal)
        assertEquals(5, drag.selection)
        assertTrue(drag.move(1f, 40f, 2, true))
        assertEquals(2, drag.selection)
    }

    @Test fun tapHoldsFirstPointDespiteSmallJitterAndSecondTapClearsIt() {
        val tap = ChartScrub(null, 1, 10f)
        tap.move(4f, 2f, 2, true)
        assertEquals(1, tap.selection)
        val second = ChartScrub(1, 1, 10f)
        second.move(4f, 3f, 2, true)
        assertNull(second.selection)
    }

    @Test fun scrollingAndCancellationRestorePreviousSelection() {
        val drag = ChartScrub(2, 4, 10f)
        assertFalse(drag.move(4f, 13f, 8, false))
        assertFalse(drag.horizontal)
        assertEquals(2, drag.selection)
        val cancelled = ChartScrub(null, 3, 10f)
        cancelled.move(30f, 1f, 6, false)
        cancelled.cancel()
        assertNull(cancelled.selection)
    }

    @Test fun pointLookupUsesTimeSkipsMissingMeasurementsAndHandlesOneDay() {
        val fractions = chartFractions(5, listOf(0f, .03f, .64f, .84f, 1f))
        val values = listOf(100f, 120f, null, 160f, 150f)
        assertEquals(1, nearestChartPoint(values, fractions, .32f))
        assertEquals(3, nearestChartPoint(values, fractions, .64f))
        assertEquals(listOf(.5f), chartFractions(1, null))
        assertEquals(listOf(0f, .5f, 1f), chartFractions(3, null))
        assertEquals(emptyList<Float>(), chartFractions(0, null))
    }
}
