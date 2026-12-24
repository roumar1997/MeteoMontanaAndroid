package com.meteomontana.android.ui.screens.approach

import android.content.Context
import android.view.Gravity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.meteomontana.android.data.map.MapStyles
import com.meteomontana.android.data.map.withMapLibre
import com.meteomontana.android.domain.model.Approach
import com.meteomontana.android.domain.model.ApproachPin
import com.meteomontana.android.domain.model.UserLocation
import com.meteomontana.android.ui.components.MapViewLifecycleEffect
import com.meteomontana.android.ui.components.pinBitmap
import com.meteomontana.android.ui.components.userDotBitmap
import com.meteomontana.android.ui.screens.schools.map.parseWallPath
import org.maplibre.android.annotations.IconFactory
import org.maplibre.android.annotations.Marker
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.annotations.PolylineOptions
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

private const val VERIFIED = 0xFFC2410C.toInt()
private const val UNVERIFIED = 0xFFFFB03A.toInt()
private const val PATH_EDGE = 0xCC000000.toInt()

/**
 * El camino dibujado sobre el satélite, sus chinchetas y dónde estás. El punto azul se mueve contigo; el mapa no, para no
 * pelearse con quien lo está mirando. MapLibre no dibuja líneas discontinuas con anotaciones: sin verificar va en ámbar.
 */
@Composable
internal fun ApproachMap(approach: Approach, user: UserLocation?, top: Dp, bottom: Dp, onPin: (ApproachPin) -> Unit) {
    val context = LocalContext.current
    val path = remember(approach.id) { parseWallPath(approach.pathJson) }
    val view = remember { mutableStateOf<MapView?>(null) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var me by remember { mutableStateOf<Marker?>(null) }
    val tapped by rememberUpdatedState(onPin)
    val pins = remember { mutableMapOf<Marker, ApproachPin>() }
    MapViewLifecycleEffect(view) { map = null }

    val density = LocalDensity.current
    val frame = with(density) { intArrayOf(48.dp.roundToPx(), top.roundToPx(), 48.dp.roundToPx(), bottom.roundToPx()) }
    LaunchedEffect(map) {
        val m = map ?: return@LaunchedEffect
        m.addPolyline(PolylineOptions().addAll(path).color(PATH_EDGE).width(7f))
        m.addPolyline(PolylineOptions().addAll(path).color(if (approach.isVerified) VERIFIED else UNVERIFIED).width(4f))
        val icons = IconFactory.getInstance(context)
        approach.pins.forEach { pin ->
            val look = PinLook.of(pin.kind)
            pins[m.addMarker(MarkerOptions().position(LatLng(pin.lat, pin.lon)).icon(icons.fromBitmap(pinBitmap(look.color, look.sign, sizeDp = 30))))] = pin
        }
        m.setOnMarkerClickListener { marker -> pins[marker]?.let { tapped(it) }; true }
    }
    LaunchedEffect(map, frame.contentToString()) { map?.let { showWhole(it, path + approach.pins.map { p -> LatLng(p.lat, p.lon) }, frame) } }
    LaunchedEffect(map, user) {
        val m = map ?: return@LaunchedEffect
        val at = user?.let { LatLng(it.lat, it.lon) } ?: return@LaunchedEffect
        me?.let { m.removeMarker(it) }
        me = m.addMarker(MarkerOptions().position(at).icon(IconFactory.getInstance(context).fromBitmap(userDotBitmap())))
        if (path.isEmpty()) m.cameraPosition = CameraPosition.Builder().target(at).zoom(15.0).build()
    }
    AndroidView(factory = { c -> createMap(c) { map = it }.also { view.value = it } }, modifier = Modifier.fillMaxSize())
}

private fun createMap(context: Context, onReady: (MapLibreMap) -> Unit): MapView =
    MapView(context.withMapLibre(), MapLibreMapOptions.createFromAttributes(context).textureMode(true)).apply {
        onCreate(null)
        getMapAsync { map ->
            map.uiSettings.apply { isTiltGesturesEnabled = false; isLogoEnabled = false; isAttributionEnabled = false; compassGravity = Gravity.BOTTOM or Gravity.END }
            map.setStyle(Style.Builder().fromJson(MapStyles.satellite)) { onReady(map) }
        }
        onStart()
        onResume()
    }

/** El camino entero dentro de lo que dejan libre la cabecera y la tarjeta. */
private fun showWhole(map: MapLibreMap, points: List<LatLng>, frame: IntArray) {
    if (points.distinct().size < 2) {
        points.firstOrNull()?.let { map.cameraPosition = CameraPosition.Builder().target(it).zoom(16.0).build() }
        return
    }
    val (left, top, right, bottom) = frame
    runCatching { map.moveCamera(CameraUpdateFactory.newLatLngBounds(LatLngBounds.Builder().includes(points).build(), left, top, right, bottom)) }
}
