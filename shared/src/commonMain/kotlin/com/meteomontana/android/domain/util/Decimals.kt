package com.meteomontana.android.domain.util

import kotlin.math.abs
import kotlin.math.roundToLong

private val POINT_IN_NUMBER = Regex("""(\d)\.(\d)""")

/** Un decimal, con la coma o el punto del idioma ([lang] = "es" o "en"), no del móvil: «0,4» y «0.4». */
fun oneDecimal(value: Double, lang: String): String {
    val tenths = (abs(value) * 10).roundToLong()
    val sign = if (value < 0 && tenths != 0L) "-" else ""
    return localDecimals("$sign${tenths / 10}.${tenths % 10}", lang)
}

/** Los números que ya vienen escritos («0.0 mm»), con la coma del español. */
fun localDecimals(text: String, lang: String): String =
    if (lang == "es") text.replace(POINT_IN_NUMBER, "$1,$2") else text

/** Una distancia a pie como se dice: «350 m», «1,2 km». */
fun shortDistance(km: Double, lang: String): String =
    if (km < 1.0) "${(km * 1000).toInt()} m" else "${oneDecimal(km, lang)} km"
