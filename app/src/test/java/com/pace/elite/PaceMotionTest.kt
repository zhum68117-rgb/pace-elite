package com.pace.elite

import org.junit.Assert.*
import org.junit.Test

class PaceMotionTest {
    @Test fun tabsMoveInDisplayOrder() {
        for (a in 0..3) for (b in 0..3) {
            val from = PaceNavigation(a).current
            val to = PaceNavigation(b).current
            assertEquals(a < b, from.forwardTo(to))
            assertEquals(b, to.tab)
        }
    }

    @Test fun nestedBackPreviewsExactlyTheCommittedDestination() {
        val me = PaceNavigation(3)
        val settings = me.open("settings")
        val profile = settings.open("profile")
        assertEquals(PaceRoute("page:profile", 2), profile.current)
        assertEquals(settings.current, profile.parent)
        assertTrue(settings.current.forwardTo(profile.current))
        assertFalse(profile.current.forwardTo(settings.current))
        assertEquals(profile.parent, profile.open(null).current)
        assertEquals(me.current, settings.parent)
        assertEquals(me, profile.open(null).open(null))
    }

    @Test fun historyKeepsItsPositionBehindDetailDuringTwoPops() {
        val history = PaceNavigation(3).open("history")
        val detail = history.open("detail")
        assertTrue(detail.containsPage("detail"))
        assertTrue(detail.containsPage("history"))
        assertFalse(detail.open(null).containsPage("detail"))
        assertFalse(detail.open(null).open(null).containsPage("history"))
        assertEquals(listOf(2, 1, 0), listOf(detail, history, history.open(null)).map { it.current.depth })
    }

    @Test fun returningToAHighIndexTabIsStillBackwards() {
        val history = PaceNavigation(3).open("history")
        assertFalse(history.current.forwardTo(history.parent!!))
        assertTrue(history.parent!!.forwardTo(history.current))
    }

    @Test fun rapidDuplicateOpenDoesNotStackTheSamePageTwice() {
        val fromCoach = PaceNavigation(2).open("training").open("health")
        assertSame(fromCoach, fromCoach.open("health"))
        assertEquals("training", fromCoach.open("health").open(null).page)
    }

    @Test fun rootHasNoBackPreviewAndCannotUnderflow() {
        val root = PaceNavigation(1)
        assertNull(root.parent)
        assertSame(root, root.open(null))
        assertTrue(root.current.root)
    }

    @Test fun shortCardsNeverHideASingleRow() {
        for (length in 0..4) assertEquals(length, previewCount(length, 3))
        assertEquals(3, previewCount(5, 3))
        assertEquals(2, previewCount(4, 2))
    }

    @Test fun longCardsPreserveEveryRowInOrder() {
        for (count in 0..365) {
            val first = previewCount(count, 3)
            val pages = detailPages(count, first)
            assertTrue(pages.all { it.count() in 1..12 })
            assertEquals((0 until count).toList(), (0 until first).toList() + pages.flatMap { it.toList() })
        }
    }

    @Test fun smallListsAndEmptyHistoryDoNotHaveExtraPages() {
        assertTrue(detailPages(0, 0).isEmpty())
        assertEquals(listOf(3..14), detailPages(15, 3))
        assertEquals(listOf(3..9, 10..15), detailPages(16, 3))
    }
}
