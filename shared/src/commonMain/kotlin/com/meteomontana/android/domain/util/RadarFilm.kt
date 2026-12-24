package com.meteomontana.android.domain.util

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/** La película del radar: qué imágenes se quedan y cuándo la última es de ahora. */
object RadarFilm {
    private const val LAST_HOUR = 7
    private const val STEP = 3

    /** El radar tarda unos minutos en publicar cada imagen; más allá de esto ya no es «ahora». */
    private const val NOW_MINUTES = 40L

    /**
     * ¿Se queda la imagen [i] de una película de [size]? Un día son hasta 144: para no llenar la memoria va una de cada tres
     * (cada media hora) salvo la última hora, que es la que más importa y va entera.
     */
    fun keeps(i: Int, size: Int): Boolean = i >= (size - LAST_HOUR).coerceAtLeast(0) || i % STEP == 0

    /** ¿La imagen es de ahora mismo? Si el servicio se ha parado, la última puede ser de hace horas. Las dos, hora de España. */
    fun isNow(capturedAt: String, now: String): Boolean {
        val at = instant(capturedAt) ?: return false
        val current = instant(now) ?: return false
        return (current - at).inWholeMinutes <= NOW_MINUTES
    }

    /** «18:40» de «2026-07-03T18:40». */
    fun timeLabel(capturedAt: String): String = capturedAt.substringAfter('T').take(5)

    private fun instant(text: String) =
        runCatching { LocalDateTime.parse(text).toInstant(TimeZone.of("Europe/Madrid")) }.getOrNull()
}
