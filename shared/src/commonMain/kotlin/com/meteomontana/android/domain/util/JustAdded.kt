package com.meteomontana.android.domain.util

/** Lo que se acaba de añadir a una lista que ya se veía, para bajar hasta ello. */
object JustAdded {
    /** El id nuevo, si es uno solo. Cuando llega la lista entera (o varios de golpe), nada: no se mueve la pantalla. */
    fun of(before: List<String>, now: List<String>): String? =
        if (before.isEmpty()) null else (now - before.toSet()).singleOrNull()
}
