package com.meteomontana.android.domain.util

/** El nombre que alguien le puso a su quedada; null si es el automático («Quedada en Zarzalejo»), que solo repite el sitio. */
object MeetupTitle {
    private val automatic = listOf("", "Quedada en ", "Meetup at ")

    fun own(name: String, place: String?): String? {
        val written = name.trim()
        val where = place?.trim().orEmpty()
        return written.takeIf { it.isNotEmpty() && automatic.none { start -> it.equals(start + where, ignoreCase = true) } }
    }
}
