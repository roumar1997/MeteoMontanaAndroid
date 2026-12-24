package com.meteomontana.android.domain.util

import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber

/** Inicial del día de la semana bajo cada celda de un tramo. En español el miércoles es «X». */
object DayLetters {
    private const val ES = "LMXJVSD"
    private const val EN = "MTWTFSS"

    /** [iso] = «2026-06-17»; si no se entiende, sus dos últimas cifras. */
    fun of(iso: String, lang: String): String {
        val day = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return iso.takeLast(2)
        return (if (lang == "en") EN else ES)[day.dayOfWeek.isoDayNumber - 1].toString()
    }
}
