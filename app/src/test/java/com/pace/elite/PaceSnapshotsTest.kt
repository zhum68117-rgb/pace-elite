package com.pace.elite

import org.junit.Assert.assertEquals
import org.junit.Test

class PaceSnapshotsTest {
    @Test fun fileNameUsesIsoDay() {
        assertEquals("state-2026-12-24.json", PaceSnapshots.fileName("2026-12-24"))
    }

    @Test fun keepRetainsNewestSevenDaysSortedByName() {
        val names = listOf(
            "state-2026-12-10.json", "state-2026-12-24.json", "state-2026-12-18.json",
            "state-2026-12-20.json", "state-2026-12-19.json", "state-2026-12-21.json",
            "state-2026-12-22.json", "state-2026-12-23.json", "state-2026-12-17.json"
        )
        val kept = PaceSnapshots.keep(names)
        assertEquals(7, kept.size)
        assertEquals("state-2026-12-18.json", kept.first())
        assertEquals("state-2026-12-24.json", kept.last())
    }

    @Test fun keepReturnsAllWhenFewerThanMax() {
        val names = listOf("state-2026-12-24.json", "state-2026-12-23.json")
        assertEquals(names.sorted(), PaceSnapshots.keep(names, max = 7))
        assertEquals(listOf("state-2026-12-24.json"), PaceSnapshots.keep(names, max = 1))
    }
}
