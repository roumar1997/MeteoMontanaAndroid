package com.meteomontana.android.domain.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RadarFilmTest {
    @Test fun lastHourStaysWholeAndBeforeItOneInThree() {
        assertEquals(listOf(0, 3, 4, 5, 6, 7, 8, 9), (0 until 10).filter { RadarFilm.keeps(it, 10) })
    }

    @Test fun shortFilmStaysWhole() = assertTrue((0 until 5).all { RadarFilm.keeps(it, 5) })

    @Test fun nowIsAtMostFortyMinutesOld() {
        assertTrue(RadarFilm.isNow("2026-12-24T18:20", "2026-12-24T19:00:12.123"))
        assertFalse(RadarFilm.isNow("2026-12-24T18:19", "2026-12-24T19:00"))
        assertFalse(RadarFilm.isNow("roto", "2026-12-24T19:00"))
    }

    @Test fun timeLabelIsHourAndMinute() = assertEquals("09:05", RadarFilm.timeLabel("2026-07-03T09:05:12"))

    @Test fun schoolWithoutStonesGetsRoomAroundIt() {
        val f = WeatherFrames.aroundSchool(40.0, -4.0, emptyList())
        assertTrue(f.south < 40.0 && f.north > 40.0 && f.west < -4.0 && f.east > -4.0)
    }
}
