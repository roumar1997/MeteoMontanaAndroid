package com.meteomontana.android.domain.util

/** Hacia dónde mira un mapa. */
data class CameraSpot(val lat: Double, val lon: Double, val zoom: Double, val bearing: Double)

/**
 * Colocar algo acerca el mapa a un sitio donde puede no haber nada: al dejarlo sin enviar, vuelve a donde estaba. Cada mapa le
 * cuenta por dónde va la propuesta y ella dice si hay que moverlo. La usan las dos apps.
 */
class PlacingCamera {
    private var before: CameraSpot? = null

    /**
     * @param onMap se está señalando algo en el mapa. @param open la propuesta sigue, aunque la tape una hoja.
     * @param sent se acaba de enviar: ahí hay algo nuevo que ver, y el mapa se queda. @param now dónde está el mapa.
     * @return a dónde llevar el mapa, o null si se queda.
     */
    fun update(onMap: Boolean, open: Boolean, sent: Boolean, now: CameraSpot?): CameraSpot? {
        when {
            sent -> before = null
            onMap -> if (before == null) before = now
            !open -> return before.also { before = null }
        }
        return null
    }
}
