package com.meteomontana.android.ui.components.pinmap

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.meteomontana.android.domain.util.GeoFrame
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import kotlin.math.max

/**
 * Un punto del mapa. El dibujo va por clave: puntos con la misma [image] comparten bitmap, y cada bitmap se crea solo
 * cuando el mapa lo va a pintar.
 */
data class MapPin(
    val id: String,
    val lat: Double,
    val lon: Double,
    val image: String,
    /** El mismo dibujo con el nombre debajo, para cuando el mapa está cerca. */
    val labelledImage: String = image,
    /** Pegado al suelo, cuando se distinguen las piedras. Vacío = no se pinta. */
    val closeImage: String = labelledImage,
    /** A mayor número, más arriba se pinta. */
    val order: Int = 0
)

/** Quién sabe dibujar cada clave de [MapPin.image]. Las agrupaciones piden «[CLUSTER_PREFIX]12». */
fun interface PinPainter {
    fun paint(key: String): Bitmap?
}

const val CLUSTER_PREFIX = "cluster:"

/**
 * Lo que tapan las barras y las tarjetas: se encuadra en lo que queda libre. [breath] = aire de más por arriba y por abajo al
 * encuadrar, para puntos grandes o con el nombre debajo (se encuadra su centro, no el dibujo).
 */
data class PinMapPadding(val top: Dp = 0.dp, val bottom: Dp = 0.dp, val sides: Dp = 28.dp, val breath: Dp = 6.dp) {
    companion object {
        /** Los lados cuando el mapa lleva su columna de botones: ningún punto encuadrado queda debajo. */
        val BESIDE_BUTTONS = 72.dp
    }
}

internal const val START_ZOOM = 5.0
private val AROUND_ZOOM = 7.5..9.0

/** Estado que sobrevive a que el mapa se vuelva a crear, y mandos para moverlo desde fuera. */
@Stable
class PinMapState {
    var savedCamera: CameraPosition? = null

    /** Lo último que se encuadró: no se repite hasta que cambie. */
    var fittedKey: String? = null

    /** Satélite por defecto en todos los mapas. */
    var satellite by mutableStateOf(true)

    /** Puntos que quedan debajo de la lista con la cámara parada. */
    var hiddenBelow by mutableIntStateOf(0)
        internal set

    /** Zoom con la cámara parada: quien junta puntos según la distancia los rehace al cambiar. */
    var zoom by mutableDoubleStateOf(START_ZOOM)
        internal set

    internal var map by mutableStateOf<MapLibreMap?>(null)
    internal var paddingPx = IntArray(4)

    /** Lo encuadrado, mientras nadie mueva el mapa: si cambia la parte libre, se vuelve a encuadrar en ella. */
    internal var holding: GeoFrame? = null

    /** Lo último que la pantalla ha pedido encuadrar, se haya movido o no el mapa después. */
    internal var asked: GeoFrame? = null

    /** Adónde se ha llevado el mapa (un punto tocado, dónde estoy), mientras nadie lo mueva: si cambia la parte libre, se vuelve ahí. */
    internal var aim: CameraPosition? = null

    /** Lo que pide la pantalla. Si es lo que se está viendo y cambia (otro sitio libre), se encuadra ya lo nuevo. */
    internal fun ask(frame: GeoFrame) {
        if (holding != null && holding == asked) holding = frame
        asked = frame
    }

    val center: Pair<Double, Double>? get() = map?.cameraPosition?.target?.let { it.latitude to it.longitude }

    /** Lleva el punto al centro de la parte libre, sin alejar. */
    fun flyTo(lat: Double, lon: Double, minZoom: Double = 0.0) { map?.let { look(lat, lon, max(it.cameraPosition.zoom, minZoom)) } }

    /** Lo que se veía antes de tocar un punto; null = no se ha ido a ninguno, o ya lo ha movido alguien. */
    private var before: CameraPosition? = null
    private var beforeHeld: GeoFrame? = null

    /** Se ha tocado un punto: se va a él, y al cerrar su ficha se vuelve ([leave]). */
    fun visit(lat: Double, lon: Double) {
        if (before == null) { before = map?.cameraPosition; beforeHeld = holding }
        flyTo(lat, lon)
    }

    /** Se ha cerrado la ficha: el mapa vuelve a donde estaba, para que no queden puntos debajo de la lista. */
    fun leave() {
        val back = before ?: return
        val held = beforeHeld
        before = null
        val target = back.target
        if (held != null) fit(held) else if (target != null) look(target.latitude, target.longitude, back.zoom)
    }

    /** Volver a tocar la pestaña: el mapa vuelve a lo que enseña la pantalla, por lejos que se haya ido (Álvaro, 2026-12-25). */
    fun home() { asked?.let { fit(it) } }

    /** Dónde estoy, con sitio alrededor: ni más cerca que ver los pueblos de al lado ni más lejos que la comarca. */
    fun around(lat: Double, lon: Double) = look(lat, lon, (asked?.let(::zoomFor) ?: AROUND_ZOOM.endInclusive).coerceIn(AROUND_ZOOM))

    private fun look(lat: Double, lon: Double, zoom: Double) {
        aim = CameraPosition.Builder().target(LatLng(lat, lon)).zoom(zoom).build()
        aimAgain()
    }

    internal fun aimAgain() {
        val m = map ?: return
        val at = aim ?: return
        holding = null
        val target = CameraPosition.Builder().target(at.target).zoom(at.zoom)
            .padding(paddingPx.map { it.toDouble() }.toDoubleArray()).build()
        runCatching { m.animateCamera(CameraUpdateFactory.newCameraPosition(target), 400) }
    }

    fun zoomIn(lat: Double, lon: Double, by: Double = 2.0) {
        val m = map ?: return
        letGo()
        runCatching { m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lon), m.cameraPosition.zoom + by), 400) }
    }

    /** Los botones + y −: acerca o aleja sin mover el centro. */
    fun zoomBy(delta: Double) {
        letGo()
        runCatching { map?.animateCamera(CameraUpdateFactory.zoomBy(delta), 250) }
    }

    /** El mapa ya no enseña lo que se le pidió: lo ha movido alguien. */
    internal fun letGo() { holding = null; aim = null; before = null }

    /** A qué zoom quedaría [frame] encuadrado; null si el mapa aún no está. */
    fun zoomFor(frame: GeoFrame): Double? = map?.let { m ->
        runCatching { m.getCameraForLatLngBounds(bounds(frame), paddingPx)?.zoom }.getOrNull()
    }

    private fun bounds(f: GeoFrame) = LatLngBounds.from(f.north, f.east, f.south, f.west)

    /** Encuadra [frame] dentro de la parte libre. */
    fun fit(frame: GeoFrame, animate: Boolean = true) {
        val m = map ?: return
        holding = frame
        aim = null
        before = null
        runCatching {
            val (l, t, r, b) = paddingPx
            val update = CameraUpdateFactory.newLatLngBounds(bounds(frame), l, t, r, b)
            if (animate) m.animateCamera(update, 400) else m.moveCamera(update)
        }
    }
}

@Composable
fun rememberPinMapState(): PinMapState = remember { PinMapState() }
