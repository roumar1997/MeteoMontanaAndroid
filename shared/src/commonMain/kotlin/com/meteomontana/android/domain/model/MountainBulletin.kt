package com.meteomontana.android.domain.model

/** Boletín de montaña de AEMET para un macizo (mismos campos que el DTO). */
data class MountainBulletin(
    val area: String,
    val areaName: String,
    val day: Int,
    /** nubosidad, pcp, tormentas, temperatura, viento, isocero, iso10, v1500, v3000. */
    val texts: Map<String, String>,
    val spots: List<MountainSpot>
) {
    /** Lo que dice AEMET de las tormentas si espera alguna; null si no. AEMET escribe siempre en español, sea cual sea el idioma de la app. */
    val stormWarning: String?
        get() = texts["tormentas"]?.trim()?.removeSuffix(".")?.takeIf { it.isNotEmpty() && !it.startsWith(NO_STORMS, ignoreCase = true) }

    private companion object { const val NO_STORMS = "No se esperan" }
}

data class MountainSpot(
    val nombre: String,
    val altitud: String,
    val minima: Int,
    val maxima: Int
)
