package com.meteomontana.android.ui.screens.radar

import android.graphics.Bitmap
import com.meteomontana.android.domain.util.RadarFilm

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
    val timeLabel: String get() = RadarFilm.timeLabel(capturedAt)
}

/** Al llegar una lista nueva, las imágenes que ya se tenían no se descargan otra vez. */
internal fun mergeFrames(fresh: List<RadarFrameUi>, old: List<RadarFrameUi>): List<RadarFrameUi> {
    val have = old.filter { it.bitmap != null }.associateBy { it.ts }
    return fresh.map { have[it.ts] ?: it }
}
