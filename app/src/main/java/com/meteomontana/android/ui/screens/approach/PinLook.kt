package com.meteomontana.android.ui.screens.approach

import androidx.annotation.StringRes
import com.meteomontana.android.R

/** Cómo se ve y cómo se llama cada tipo de chincheta de un camino. */
internal enum class PinLook(val color: Int, val sign: String, @StringRes val label: Int) {
    FORK(0xFFC2410C.toInt(), "◆", R.string.apr_fork),
    HAZARD(0xFFB45309.toInt(), "▲", R.string.apr_hazard),
    KEY(0xFF8E3FBF.toInt(), "★", R.string.apr_key),
    LANDMARK(0xFF5A574F.toInt(), "●", R.string.apr_landmark);

    companion object {
        fun of(kind: String): PinLook = entries.firstOrNull { it.name == kind } ?: LANDMARK
    }
}
