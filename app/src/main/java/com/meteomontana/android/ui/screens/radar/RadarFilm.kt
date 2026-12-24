package com.meteomontana.android.ui.screens.radar

import android.graphics.Bitmap
import java.time.Duration
import java.time.LocalDateTime

/** Día que enseña el radar. */
enum class RadarDay { HOY, AYER }

/** Una imagen del radar: cuándo se tomó y, en cuanto se descarga, su dibujo. */
data class RadarFrameUi(
    val ts: String,
    /** Hora de España, «2026-07-03T18:40». */
    val capturedAt: String,
    val bitmap: Bitmap? = null
) {
    /** «18:40». */
    val timeLabel: String get() = capturedAt.substringAfter('T').take(5)
}

/**
 * ¿Se queda la imagen [i] de una película de [size]? Un día son hasta 144: para no llenar la memoria va una de cada tres
 * (cada media hora) salvo la última hora ([keepLast]), que es la que más importa y va entera.
 */
internal fun radarKeepsFrame(i: Int, size: Int, keepLast: Int = 7): Boolean = i >= (size - keepLast).coerceAtLeast(0) || i % 3 == 0

/** El radar tarda unos minutos en publicar cada imagen; más allá de esto ya no es «ahora». */
private const val NOW_MINUTES = 40L

/** ¿La imagen es de ahora mismo? Si el servicio se ha parado, la última puede ser de hace horas. */
internal fun isRadarNow(capturedAt: String, now: LocalDateTime): Boolean {
    val at = runCatching { LocalDateTime.parse(capturedAt) }.getOrNull() ?: return false
    return Duration.between(at, now).toMinutes() <= NOW_MINUTES
}

/** Al llegar una lista nueva, las imágenes que ya se tenían no se descargan otra vez. */
internal fun mergeFrames(fresh: List<RadarFrameUi>, old: List<RadarFrameUi>): List<RadarFrameUi> {
    val have = old.filter { it.bitmap != null }.associateBy { it.ts }
    return fresh.map { have[it.ts] ?: it }
}
