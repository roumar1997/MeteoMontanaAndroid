package com.meteomontana.android.domain.usecase.schools

/**
 * Los días elegidos en Escuelas para ver la nota de esos días. Son fechas fijas («AAAA-MM-DD») y no días de la semana: quien eligió
 * este jueves no quiere el que viene. Sin ninguno se mira hoy. Igual en iOS y Android.
 */
object PickedDays {
    const val MAX = 5

    /** Pone o quita [day]. Los que ya pasaron no ocupan sitio. */
    fun toggle(picked: Set<String>, day: String, today: String): Set<String> {
        val now = upcoming(picked, today)
        return when {
            day in picked -> now - day
            now.size >= MAX -> now
            else -> now + day
        }
    }

    /** Los que aún no han pasado: el servidor ya no tiene previsión de los otros. */
    fun upcoming(picked: Set<String>, today: String): Set<String> = picked.filter { it >= today }.toSet()
}
