package com.meteomontana.android.domain.util

import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber

/** El mensaje con el que se invita a una quedada, igual en Android y en iOS. */
object MeetupShareText {
    private val WEEKDAYS_ES = listOf("lun", "mar", "mié", "jue", "vie", "sáb", "dom")
    private val WEEKDAYS_EN = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    private val MONTHS_ES = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
    private val MONTHS_EN = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    /** [link]: con él puede unirse cualquiera, aunque no os sigáis. Sin él, se dice dónde encontrarla. */
    fun of(name: String, place: String?, days: List<String>, link: String?, lang: String): String {
        val en = lang == "en"
        // «Quedada en Zarzalejo» ya dice qué es y dónde.
        val named = name.startsWith("quedada", ignoreCase = true) || name.startsWith("meetup", ignoreCase = true)
        val what = if (named) name.replaceFirstChar { it.lowercase() } else name
        val where = place?.takeIf { it.isNotBlank() && !SearchText.matches(it, name) }?.let { if (en) " at $it" else " en $it" }.orEmpty()
        val on = days.joinToString(", ") { day(it, en) }.let { if (it.isEmpty()) "" else " ($it)" }
        val invite = when {
            en && named -> "🧗 Join me at the *$what*"
            en -> "🧗 Join me at the meetup *$what*"
            named -> "🧗 Te invito a la *$what*"
            else -> "🧗 Te invito a la quedada *$what*"
        }
        val how = when {
            !link.isNullOrBlank() -> (if (en) "👉 Join from here:\n" else "👉 Únete desde aquí:\n") + link
            en -> "👉 Find it in Cumbre (Meetups tab)"
            else -> "👉 Búscala en Cumbre (pestaña Quedadas)"
        }
        return "$invite$where$on\n$how"
    }

    private fun day(iso: String, en: Boolean): String {
        val date = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return iso
        val week = (if (en) WEEKDAYS_EN else WEEKDAYS_ES)[date.dayOfWeek.isoDayNumber - 1]
        val month = (if (en) MONTHS_EN else MONTHS_ES)[date.monthNumber - 1]
        return if (en) "$week, $month ${date.dayOfMonth}" else "$week ${date.dayOfMonth} $month"
    }
}
