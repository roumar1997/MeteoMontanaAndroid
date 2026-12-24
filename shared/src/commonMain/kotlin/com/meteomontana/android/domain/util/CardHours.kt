package com.meteomontana.android.domain.util

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/**
 * Las barras de horas de la tarjeta de una escuela: qué hora es cada una y cuál es la mejor para escalar. El servidor las manda
 * desde la hora actual de España, así que se rotulan con ella y no con la del móvil (en Canarias salían corridas una hora).
 */
data class CardHours(val hours: List<Int>, /** La mejor con luz; null si ya no queda ninguna de día. */ val best: Int?) {
    companion object {
        private const val MINUTE_CHARS = 16

        /** Con la hora de ahora mismo: Swift no ve los valores por defecto. */
        fun now(scores: List<Int>, lat: Double, lon: Double): CardHours = of(scores, lat, lon)

        fun of(scores: List<Int>, lat: Double, lon: Double, now: String = nowInSpain()): CardHours {
            val zone = TimeZone.of("Europe/Madrid")
            val start = LocalDateTime.parse(now.take(MINUTE_CHARS)).toInstant(zone)
            val times = scores.indices.map { start.plus(it, DateTimeUnit.HOUR).toLocalDateTime(zone) }
            val best = scores.indices.filter { !Daylight.isNight(times[it].toString(), lat, lon, zone) }.maxByOrNull { scores[it] }
            return CardHours(times.map { it.hour }, best)
        }
    }
}
