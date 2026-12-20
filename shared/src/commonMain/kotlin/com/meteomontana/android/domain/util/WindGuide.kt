package com.meteomontana.android.domain.util

/**
 * Cómo se cuenta el viento en las dos apps: cuándo es «mucho», hacia dónde apunta la flecha y qué dice la tarjeta de
 * la lista. La dirección llega como en meteorología (grados desde los que sopla); la flecha apunta HACIA donde va.
 */
object WindGuide {
    const val STRONG_SPEED_KMH = 25
    const val STRONG_GUST_KMH = 45

    private val POINTS = listOf("N", "NE", "E", "SE", "S", "SO", "O", "NO")

    fun isStrongSpeed(kmh: Int): Boolean = kmh >= STRONG_SPEED_KMH

    fun isStrongGust(kmh: Int): Boolean = kmh >= STRONG_GUST_KMH

    /** Rumbo (0 = norte, 90 = este) hacia el que va el viento. */
    fun headingDegrees(fromDegrees: Int): Int = (fromDegrees + 180).mod(360)

    /** De dónde viene, en ocho puntos (en español; cada app lo traduce). */
    fun compassFrom(fromDegrees: Int): String = POINTS[((fromDegrees.mod(360) + 22) / 45) % POINTS.size]

    /** Lo que dice la tarjeta: la hora más ventosa si alguna es fuerte; si no, el viento de ahora. Null sin datos. */
    fun cardSpeed(hourlyWind: List<Int>): Int? {
        val max = hourlyWind.maxOrNull() ?: return null
        return if (isStrongSpeed(max)) max else hourlyWind.first()
    }
}
