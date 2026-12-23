package com.meteomontana.android.ui.screens.submissions

import androidx.compose.foundation.layout.height
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import com.meteomontana.android.ui.icons.CumbreIcons
import android.location.Geocoder
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.meteomontana.android.R
import com.meteomontana.android.data.map.withMapLibre
import com.meteomontana.android.ui.screens.schools.SATELLITE_RASTER_STYLE
import com.meteomontana.android.ui.screens.schools.currentLocation
import com.meteomontana.android.ui.components.DialogSystemBars
import com.meteomontana.android.ui.components.FloatingSearchField
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingRoundButton
import com.meteomontana.android.ui.screens.propose.PlacingBar
import com.meteomontana.android.ui.screens.propose.PlacingStep
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

/**
 * Elegir un punto en el mapa: se busca un sitio del mundo (no las escuelas de la app)
 * para acercarse y se mueve el mapa hasta dejar el pin fijo del centro sobre la piedra.
 */
@Composable
internal fun MapPointPicker(start: Pair<Double, Double>?, onDismiss: () -> Unit, onPick: (Double, Double) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var center by remember { mutableStateOf(start ?: (40.4 to -3.7)) }
    var zoom by remember { mutableStateOf(0.0) }
    var query by remember { mutableStateOf("") }
    var notFound by remember { mutableStateOf(false) }

    fun goTo(lat: Double, lon: Double, zoom: Double) {
        map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lon), zoom))
    }

    fun search() {
        scope.launch {
            @Suppress("DEPRECATION")
            val found = withContext(Dispatchers.IO) {
                runCatching { Geocoder(context, Locale.getDefault()).getFromLocationName(query, 1)?.firstOrNull() }.getOrNull()
            }
            notFound = found == null
            if (found != null) goTo(found.latitude, found.longitude, 14.0)
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        DialogSystemBars(onDark = true)
        val mapView = remember {
            MapView(context.withMapLibre(), MapLibreMapOptions.createFromAttributes(context).textureMode(true)).apply {
                onCreate(null); onStart(); onResume()
                getMapAsync { m ->
                    m.setStyle(Style.Builder().fromJson(SATELLITE_RASTER_STYLE))
                    m.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(center.first, center.second), if (start != null) 16.0 else 5.0))
                    m.addOnCameraIdleListener {
                        zoom = m.cameraPosition.zoom
                        m.cameraPosition.target?.let { center = it.latitude to it.longitude }
                    }
                    m.uiSettings.isLogoEnabled = false
                    m.uiSettings.isAttributionEnabled = false
                    map = m
                }
            }
        }
        DisposableEffect(Unit) { onDispose { mapView.onPause(); mapView.onStop(); mapView.onDestroy() } }

        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

            // La punta del pin marca el centro exacto.
            Image(painterResource(R.drawable.ic_map_pin), null, Modifier.align(Alignment.Center).height(PIN_DP.dp).offset(y = -(PIN_DP / 2).dp))

            Column(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(Floating.Side), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FloatingSearchField(query, { query = it; notFound = false }, stringResource(R.string.map_pick_search), Modifier.weight(1f), onSearch = ::search)
                    FloatingRoundButton(CumbreIcons.Location, stringResource(R.string.map_pick_here), { scope.launch { currentLocation(context)?.let { goTo(it.lat, it.lon, 17.0) } } })
                }
            }
            PlacingBar(
                PlacingStep(
                    title = stringResource(R.string.sb_where), note = stringResource(if (zoom >= PRECISE_ZOOM) R.string.map_pick_move else R.string.sb_zoom_in), next = stringResource(R.string.map_pick_use), canGoOn = zoom >= PRECISE_ZOOM,
                    onNext = { onPick(center.first, center.second) }, onCancel = onDismiss, error = stringResource(R.string.map_pick_none).takeIf { notFound }
                ),
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = Floating.Side)
            )
        }
    }
}

private const val PIN_DP = 44

/** Desde más lejos, el pin tapa medio valle y el punto no diría nada. */
private const val PRECISE_ZOOM = 13.0
