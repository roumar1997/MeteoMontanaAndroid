package com.meteomontana.android.domain.util

import kotlinx.datetime.Clock

/** Las notas son las de la hora en curso: con la lista abierta, al cambiar de hora hay que pedir las nuevas. */
object NextHour {
    private const val HOUR = 3_600_000L
    /** Un poco después, para no pedirlas justo cuando el servidor aún está en la hora de antes. */
    private const val MARGIN = 5_000L

    fun waitMillis(): Long = waitMillis(Clock.System.now().toEpochMilliseconds())

    fun waitMillis(now: Long): Long = HOUR - now % HOUR + MARGIN
}
