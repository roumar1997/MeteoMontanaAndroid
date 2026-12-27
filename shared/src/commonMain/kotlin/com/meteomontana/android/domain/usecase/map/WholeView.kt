package com.meteomontana.android.domain.usecase.map

import com.meteomontana.android.domain.util.CameraSpot
import com.meteomontana.android.domain.util.Geo
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow

/** Dónde quedó el mapa al encuadrar la escuela entera, y qué parte de la pantalla estaba libre. */
data class WholeFrame(val camera: CameraSpot, val free: MapFrameRoom)

/** La vista de la escuela entera, y si el mapa se ha ido de ella: entonces sale el botón para volver. La usan las dos apps. */
object WholeView {
    private const val ZOOMED = 0.5
    /** Lo que se puede haber arrastrado el mapa sin que cuente, en puntos de pantalla. */
    private const val DRAGGED = 150.0
    private const val EARTH_AROUND_M = 40_075_016.686
    private const val TILE = 512.0

    /** [whole] = dónde quedó el mapa al encuadrar la escuela; null si aún no se ha encuadrado. */
    fun isAway(whole: CameraSpot?, now: CameraSpot): Boolean {
        whole ?: return false
        if (abs(now.zoom - whole.zoom) > ZOOMED) return true
        val metersPerPoint = EARTH_AROUND_M * cos(now.lat * PI / 180) / (TILE * 2.0.pow(now.zoom))
        return Geo.haversineKm(whole.lat, whole.lon, now.lat, now.lon) * 1000 / metersPerPoint > DRAGGED
    }
}
