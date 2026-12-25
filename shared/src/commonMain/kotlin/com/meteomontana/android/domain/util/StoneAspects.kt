package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.OrientationSummary

/** Hacia dónde mira lo que se está viendo de una piedra. */
object StoneAspects {
    /** Lo votado para esa foto; si nadie ha dicho nada de ella, lo de la piedra entera. [photo] null = la piedra entera. */
    fun shown(all: List<OrientationSummary>, photo: Int?): OrientationSummary? =
        all.firstOrNull { photo != null && it.photoIndex == photo && it.consensus != null } ?: all.firstOrNull { it.photoIndex == null }
}
