package com.meteomontana.android.wind

import com.meteomontana.android.domain.util.WindGuide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WindGuideTest {
    @Test
    fun arrowPointsWhereTheWindGoes() {
        assertEquals(135, WindGuide.headingDegrees(315))
        assertEquals(180, WindGuide.headingDegrees(0))
    }

    @Test
    fun compassNamesTheOrigin() {
        assertEquals("NO", WindGuide.compassFrom(315))
        assertEquals("N", WindGuide.compassFrom(359))
        assertEquals("NE", WindGuide.compassFrom(23))
    }

    @Test
    fun cardShowsTheWorstHourOnlyWhenStrong() {
        assertEquals(28, WindGuide.cardSpeed(listOf(19, 28, 14)))
        assertEquals(9, WindGuide.cardSpeed(listOf(9, 12, 6)))
        assertNull(WindGuide.cardSpeed(emptyList()))
    }
}
