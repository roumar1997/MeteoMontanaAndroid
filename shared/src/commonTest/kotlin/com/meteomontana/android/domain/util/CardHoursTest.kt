package com.meteomontana.android.domain.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CardHoursTest {
    private val lat = 40.5
    private val lon = -4.1

    @Test fun theBestHourIsNeverAtNight() {
        val card = CardHours.of(listOf(90, 91, 90, 85, 81, 84, 98, 100, 97, 97), lat, lon, "2026-12-24T14:45")
        assertEquals(listOf(14, 15, 16, 17, 18, 19, 20, 21, 22, 23), card.hours)
        assertEquals(1, card.best)
    }

    @Test fun inSummerTheEveningCounts() {
        assertEquals(3, CardHours.of(listOf(40, 50, 80, 95, 99), lat, lon, "2026-07-10T18:10").best)
    }

    @Test fun afterSunsetThereIsNoBestHour() {
        val card = CardHours.of(List(10) { 90 }, lat, lon, "2026-12-24T20:05")
        assertNull(card.best)
        assertEquals(5, card.hours.last())
    }
}
