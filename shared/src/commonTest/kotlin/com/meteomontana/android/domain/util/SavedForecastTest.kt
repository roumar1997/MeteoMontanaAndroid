package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.Current
import com.meteomontana.android.domain.model.DayForecast
import com.meteomontana.android.domain.model.Forecast
import com.meteomontana.android.domain.model.HourForecast
import com.meteomontana.android.domain.model.SchoolScore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Una previsión guardada enseña lo de la hora que es, no lo de cuando se descargó. */
class SavedForecastTest {
    private val dates = listOf("2026-12-25", "2026-12-26")

    private fun forecast(rainAt: String? = null) = Forecast(
        "z", "Zarzalejo", 40.5, -4.1,
        Current("2026-12-25T09:00", 5.0, 60.0, 4.0, 0.0, 0, 0, null, 0.0, 0.0, true, 30, "Malo", emptyList()),
        dates.flatMap { d -> (0..23).map { h ->
            val time = "${d}T${h.toString().padStart(2, '0')}:00"
            HourForecast(time, h.toDouble(), 50.0, 5.0, if (time == rainAt) 3.0 else 0.0, 0, 0, null, 50 + h, "")
        } },
        dates.map { DayForecast(it, 10.0, 0.0, 0.0, 60, "") }, null, null
    )

    @Test
    fun `la nota y las barras empiezan en la hora de ahora`() {
        val score = SchoolScore.fromSaved("z", forecast(), "2026-12-26T16:20:00")!!
        assertEquals(66, score.todayScore)
        assertEquals((66..73).toList(), score.hourlyScores)
        assertTrue(score.dryRock)
    }

    @Test
    fun `lo que ha llovido desde que se descargo moja la roca`() {
        assertFalse(SchoolScore.fromSaved("z", forecast("2026-12-26T03:00"), "2026-12-26T16:20:00")!!.dryRock)
    }

    @Test
    fun `una copia que ya no llega a hoy no da nota`() {
        assertNull(SchoolScore.fromSaved("z", forecast(), "2026-12-28T10:00:00"))
    }

    @Test
    fun `en la misma hora no se toca nada`() {
        assertEquals(30, forecast().startingAt("2026-12-25T09:40:00")?.current?.score)
    }
}
