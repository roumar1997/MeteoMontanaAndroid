package com.meteomontana.android.ui.meetups

import androidx.compose.foundation.layout.size
import com.meteomontana.android.core.ui.R
import com.meteomontana.android.domain.model.MeetupGearItem
import com.meteomontana.android.util.CalendarLabels

fun gearLabelRes(item: String): Int = when (item) {
    MeetupGearItem.ROPE -> R.string.gear_rope
    MeetupGearItem.GRIGRI -> R.string.gear_grigri
    MeetupGearItem.QUICKDRAWS -> R.string.gear_quickdraws
    else -> R.string.gear_crashpad
}

fun formatDayMonth(iso: String): String {
    val parts = iso.split("-")
    if (parts.size != 3) return iso
    val month = parts[1].toIntOrNull() ?: return iso
    val day = parts[2].toIntOrNull() ?: return iso
    return "$day ${monthNames().getOrElse(month - 1) { "?" }}"
}

fun monthNames() = (1..12).map(CalendarLabels::monthInDate)

/** Un día de quedada partido para pintarlo: el número y el mes del recuadro, la fecha entera y cuántos días faltan. */
data class MeetupDay(val number: String, val month: String, val full: String, val daysLeft: Int)

fun meetupDay(iso: String, today: java.time.LocalDate = java.time.LocalDate.now(), lang: String = com.meteomontana.android.util.AppText.lang()): MeetupDay? {
    val day = runCatching { java.time.LocalDate.parse(iso) }.getOrNull() ?: return null
    fun write(pattern: String) = day.format(java.time.format.DateTimeFormatter.ofPattern(pattern, java.util.Locale(lang)))
    return MeetupDay(
        number = day.dayOfMonth.toString(), month = write("MMM").replace(".", "").uppercase(),
        full = write(com.meteomontana.android.domain.util.LongDate.pattern(lang)).replaceFirstChar { it.uppercase() },
        daysLeft = java.time.temporal.ChronoUnit.DAYS.between(today, day).toInt()
    )
}

/** «Jue 24»; si cae lejos, también el mes: «Jue 24 feb». */
fun formatWeekday(iso: String, today: java.time.LocalDate = java.time.LocalDate.now()): String {
    val day = runCatching { java.time.LocalDate.parse(iso) }.getOrNull() ?: return iso
    val far = kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(today, day)) > 27
    val text = day.format(java.time.format.DateTimeFormatter.ofPattern(if (far) "EEE d MMM" else "EEE d", java.util.Locale(com.meteomontana.android.util.AppText.lang())))
    return text.replace(".", "").replaceFirstChar { it.uppercase() }
}
