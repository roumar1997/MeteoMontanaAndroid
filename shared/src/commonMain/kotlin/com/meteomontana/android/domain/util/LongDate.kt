package com.meteomontana.android.domain.util

/** Cómo se escribe un día entero en cada idioma: «martes 5 de enero», «Tuesday, 5 January». Igual en iOS y Android. */
object LongDate {
    fun pattern(lang: String): String = if (lang == "en") "EEEE, d MMMM" else "EEEE d 'de' MMMM"
}
