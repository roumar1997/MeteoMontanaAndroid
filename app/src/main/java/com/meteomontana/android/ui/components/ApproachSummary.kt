package com.meteomontana.android.ui.components

import com.meteomontana.android.util.AppText

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Approach
import java.util.Locale

/** «1,2 km · +80 m · 25 min», con lo que se sepa del camino. */
internal fun summaryLine(a: Approach): String {
    val parts = mutableListOf<String>()
    a.distanceM?.let { d ->
        parts += if (d >= 1000) String.format(Locale.US, "%.1f km", d / 1000.0) else "$d m"
    }
    a.ascentM?.let { parts += "+$it m" }
    a.durationMin?.let { parts += AppText.get(R.string.approaches_section_v4_min, it) }
    val pinCount = a.pins.size
    if (pinCount > 0) parts += if (pinCount == 1) AppText.get(R.string.approaches_section_v4_1_chincheta) else "$pinCount chinchetas"
    return parts.joinToString(" · ")
}
