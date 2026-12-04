package com.example.dtek.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PowerIntervalTest {
    @Test
    fun halfHoursMergeAcrossHourBoundaries() {
        assertEquals(
            listOf(
                PowerInterval(0, 30, true),
                PowerInterval(30, 90, false),
                PowerInterval(90, 210, true),
                PowerInterval(210, 1440, false),
            ),
            PowerInterval.from(
                listOf(Hour.FIRST, Hour.SECOND, Hour.NO, Hour.FIRST) + List(20) { Hour.YES },
            ),
        )
    }

    @Test
    fun allDayAndUnpublishedSchedules() {
        assertEquals(listOf(PowerInterval(0, 1440, false)), PowerInterval.from(List(24) { Hour.YES }))
        assertEquals(listOf(PowerInterval(0, 1440, true)), PowerInterval.from(List(24) { Hour.NO }))
        assertEquals(emptyList<PowerInterval>(), PowerInterval.from(emptyList()))
    }
}
