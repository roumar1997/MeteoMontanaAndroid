package com.meteomontana.android.domain.util

/** El rótulo de un sector en el mapa de su escuela. */
object SectorLabel {
    /** Desde qué zoom se enseñan: más lejos se montarían unos sobre otros. */
    const val MIN_ZOOM = 13.5

    private const val MAX_LETTERS = 18

    /** [hidden] = piedras recogidas bajo el sector: se cuentan aunque el nombre no quepa entero. */
    fun of(name: String, hidden: Int): String = short(name).uppercase() + if (hidden > 0) " (+$hidden)" else ""

    /** Un nombre largo, recortado. */
    fun short(name: String): String {
        val clean = name.trim()
        return if (clean.length <= MAX_LETTERS) clean else clean.take(MAX_LETTERS - 1).trimEnd() + "…"
    }
}
