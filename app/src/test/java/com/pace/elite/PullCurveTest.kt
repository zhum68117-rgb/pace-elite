package com.pace.elite

import org.junit.Assert.*
import org.junit.Test

class PullCurveTest {
    @Test fun noOffsetForUpwardMotionOrEmptyViewport() {
        assertEquals(0f, PullCurve.offset(-10f, 128f), 0f)
        assertEquals(0f, PullCurve.offset(10f, 0f), 0f)
        assertEquals(0f, PullCurve.offset(0f, 128f), 0f)
        assertEquals(0f, PullCurve.dragAt(30f, 0f), 0f)
    }

    @Test fun equalDragStepsMoveLessAndLess() {
        val positions = (0..100).map { PullCurve.offset(it * 25f, 128f) }
        val steps = positions.zipWithNext { a, b -> b - a }
        assertTrue(steps.all { it > 0f })
        assertTrue(steps.zipWithNext().all { (a,b) -> b < a })
        assertTrue(positions.last() < 128f)
    }

    @Test fun regrabbingSpringDoesNotChangeVisiblePosition() {
        for (position in 0..125) {
            val drag = PullCurve.dragAt(position.toFloat(), 128f)
            assertEquals(position.toFloat(), PullCurve.offset(drag, 128f), .001f)
        }
        assertTrue(PullCurve.dragAt(128f, 128f).isFinite())
        assertEquals(0f, PullCurve.dragAt(-2f, 128f), 0f)
    }

    @Test fun reversingHandsExcessDistanceBackToList() {
        assertEquals(-22f, PullCurve.retract(50f, -22f), 0f)
        val dy = -80f
        assertEquals(-30f, dy - PullCurve.retract(50f, dy), 0f)
        assertEquals(0f, PullCurve.retract(0f, dy), 0f)
        assertEquals(0f, PullCurve.retract(50f, 20f), 0f)
    }

    @Test fun releaseVelocityIsDampedAndBounded() {
        val speed = PullCurve.launchSpeed(0f, 100f, 128f)
        assertTrue(speed in 1f..99f)
        assertEquals(speed / 4f, PullCurve.launchSpeed(64f, 100f, 128f), .001f)
        assertEquals(0f, PullCurve.launchSpeed(128f, 100f, 128f), 0f)
        assertEquals(0f, PullCurve.launchSpeed(0f, Float.NaN, 128f), 0f)
        assertTrue(PullCurve.launchSpeed(20f, 999999f, 128f) < 800f)
        assertTrue(PullCurve.launchSpeed(20f, -999999f, 128f) in -300f..0f)
    }

    @Test fun sameGestureScalesAcrossDensities() {
        for (scale in listOf(1f, 1.5f, 2.625f, 3.5f)) {
            val base = PullCurve.offset(200f, 128f)
            assertEquals(base, PullCurve.offset(200f * scale, 128f * scale) / scale, .001f)
            assertEquals(PullCurve.launchSpeed(base, 950f, 128f),
                PullCurve.launchSpeed(base * scale, 950f * scale, 128f * scale) / scale, .001f)
        }
    }
}
