package com.meteomontana.android.domain.util

import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SchoolMapFrameTest {
    private val madrid = GeoSpot(40.42, -3.70)
    private val near = GeoSpot(40.60, -4.00)
    private val barcelona = GeoSpot(41.38, 2.17)
    private val tenerife = GeoSpot(28.29, -16.62)

    private fun height(f: GeoFrame) = f.north - f.south

    @Test fun aBiggerRadiusZoomsOut() {
        val fifty = assertNotNull(SchoolMapFrame.of(listOf(near), madrid.lat, madrid.lon, 50.0))
        val hundred = assertNotNull(SchoolMapFrame.of(listOf(near), madrid.lat, madrid.lon, 100.0))
        assertTrue(height(hundred) > height(fifty) * 1.9)
    }

    @Test fun allSchoolsIncludesTheCanaryIslands() {
        val f = assertNotNull(SchoolMapFrame.of(listOf(madrid, near, barcelona, tenerife), madrid.lat, madrid.lon, null))
        assertTrue(f.south < 29.0 && f.north > 41.0)
    }

    @Test fun resultsOutsideTheRadiusAreFramedByThemselves() {
        val f = assertNotNull(SchoolMapFrame.of(listOf(barcelona), madrid.lat, madrid.lon, 50.0))
        assertTrue(f.west > 2.0 && height(f) > 0.0)
    }

    @Test fun standingNextToTheOnlySchoolIsNotCloserThanTheSchoolAlone() {
        val alone = assertNotNull(SchoolMapFrame.of(listOf(near), null, null, null))
        val beside = assertNotNull(SchoolMapFrame.of(listOf(near, GeoSpot(near.lat + 0.002, near.lon + 0.004)), null, null, null))
        assertTrue(height(beside) > height(alone) * 0.9)
    }

    @Test fun nothingToShow() = assertNull(SchoolMapFrame.of(emptyList(), null, null, 50.0))
}
