package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.HourForecast
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Lo mejor del día, qué horas han pasado y cuándo es de noche. */
class DayHoursTest {
    private val dawn = "2026-12-25T00:00"

    private fun day(scores: Map<Int, Int>, rest: Int = 40, date: String = "2026-12-25") = (0..23).map { h ->
        HourForecast("${date}T${h.toString().padStart(2, '0')}:00", 10.0, 50.0, 5.0, 0.0, 0, 0, null, scores[h] ?: rest, "")
    }

    private fun best(hours: List<HourForecast>, now: String) = DayHours.best(hours, now, 40.4, -3.7)

    @Test
    fun `las tardes de invierno son de noche y las de verano no`() {
        val evening = mapOf(11 to 80, 19 to 95, 20 to 95)
        assertEquals(HourRun(11, 11), best(day(evening), dawn))
        assertEquals(HourRun(19, 20), best(day(evening, date = "2026-06-21"), "2026-06-21T00:00"))
    }

    @Test
    fun `junta las horas seguidas que casi igualan a la mejor`() {
        val hours = day(mapOf(12 to 76, 13 to 88, 14 to 93, 15 to 87, 16 to 90, 17 to 85, 18 to 73))
        assertEquals(HourRun(13, 17), best(hours, dawn))
    }

    @Test
    fun `una noche estupenda no cuenta si de dia tambien se puede`() {
        assertEquals(HourRun(11, 11), best(day(mapOf(3 to 99, 11 to 70)), dawn))
    }

    @Test
    fun `lo que ya ha pasado no se recomienda`() {
        val hours = day(mapOf(10 to 95, 17 to 70, 18 to 66))
        assertEquals(HourRun(17, 17), best(hours, "2026-12-25T16:20"))
    }

    @Test
    fun `sin ninguna hora buena no hay mejor rato`() {
        assertNull(best(day(mapOf(13 to 54)), dawn))
        assertNull(best(emptyList(), dawn))
    }

    @Test
    fun `el tramo no baja de lo escalable aunque la mejor sea justa`() {
        assertEquals(HourRun(13, 13), best(day(mapOf(12 to 52, 13 to 57, 14 to 51)), dawn))
    }

    @Test
    fun `la hora en curso no ha pasado`() {
        val hours = day(emptyMap())
        assertFalse(DayHours.isPast(hours[16], "2026-12-25T16:40"))
        assertTrue(DayHours.isPast(hours[15], "2026-12-25T16:40"))
    }

    @Test
    fun `las proximas horas empiezan en la que esta en curso`() {
        val next = day(emptyMap()).fromNow(3, "2026-12-25T14:45")
        assertEquals(listOf("14", "15", "16"), next.map { it.time.substring(11, 13) })
        assertEquals(3, day(emptyMap()).fromNow(3, "2026-12-27T10:00").size)
    }

    @Test
    fun `separa las horas de cada dia`() {
        val two = day(emptyMap()) + day(emptyMap(), date = "2026-12-26")
        assertEquals(24, DayHours.of(two, "2026-12-26").size)
    }

    @Test
    fun `de noche segun el sitio y la epoca`() {
        // En Madrid anochece sobre las 18 en diciembre y casi a las 22 en junio.
        assertTrue(Daylight.isNight("2026-12-25T19:00", 40.4, -3.7))
        assertFalse(Daylight.isNight("2026-12-25T16:00", 40.4, -3.7))
        assertFalse(Daylight.isNight("2026-06-21T20:00", 40.4, -3.7))
        assertTrue(Daylight.isNight("2026-06-21T23:00", 40.4, -3.7))
        assertTrue(Daylight.isNight("2026-12-25T07:00", 40.4, -3.7))
        assertFalse(Daylight.isNight("2026-12-25T09:00", 40.4, -3.7))
    }
}
