package com.meteomontana.android.ui.components

import com.meteomontana.android.domain.util.oneDecimal
import com.meteomontana.android.util.AppText

import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Approach

/** «1,2 km · +80 m · 25 min», con lo que se sepa del camino. */
internal fun summaryLine(a: Approach): String {
    val parts = mutableListOf<String>()
    a.distanceM?.let { d ->
        parts += if (d >= 1000) "${oneDecimal(d / 1000.0, AppText.lang())} km" else "$d m"
    }
    a.ascentM?.let { parts += "+$it m" }
    a.durationMin?.let { parts += AppText.get(R.string.approaches_section_v4_min, it) }
    if (a.pins.isNotEmpty()) parts += AppText.plural(R.plurals.apr_pins, a.pins.size, a.pins.size)
    return parts.joinToString(" · ")
}
