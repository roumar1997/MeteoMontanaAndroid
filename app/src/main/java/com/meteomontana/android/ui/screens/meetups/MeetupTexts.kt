package com.meteomontana.android.ui.screens.meetups

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R
import java.time.LocalDate

// Textos de quedadas que comparten la lista, los filtros, los avisos y la ficha.

@Composable
internal fun privacyLabel(privacy: String): String = when (privacy) {
    "FOLLOWERS" -> stringResource(R.string.create_meetup_privacy_followers)
    "WOMEN" -> stringResource(R.string.create_meetup_privacy_women)
    else -> stringResource(R.string.create_meetup_privacy_open)
}

@Composable
internal fun disciplineLabel(discipline: String): String = when (discipline) {
    "BOULDER" -> stringResource(com.meteomontana.android.core.ui.R.string.w_boulder)
    "ROUTE" -> stringResource(com.meteomontana.android.core.ui.R.string.w_route)
    "BOTH" -> stringResource(R.string.meetups_screen_v4_bloque_via)
    else -> discipline
}

/** «6a–6c», o un solo grado si el rango es de uno. */
internal fun gradeRange(min: String?, max: String?): String? {
    val from = min?.lowercase() ?: return null
    val to = max?.lowercase() ?: from
    return if (from == to) from else "$from–$to"
}

/** Los próximos [n] días en ISO, hoy el primero. */
internal fun nextDays(n: Int, today: LocalDate = LocalDate.now()): List<String> = (0 until n).map { today.plusDays(it.toLong()).toString() }

/** Cuántos días se pueden elegir al crear, filtrar o pedir avisos. */
internal const val DAYS_AHEAD = 14
