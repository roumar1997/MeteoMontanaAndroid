package com.meteomontana.android.ui.screens.submissions

import androidx.compose.foundation.layout.height
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import com.meteomontana.android.ui.icons.CumbreIcons
import android.content.Context
import com.meteomontana.android.domain.model.FoundPlace
import com.meteomontana.android.domain.usecase.geo.SearchPlacesUseCase
import android.location.Geocoder
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.theme.Sans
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
import com.meteomontana.android.data.map.newMapView
import com.meteomontana.android.data.map.MapStyles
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
import org.maplibre.android.maps.Style

/**
 * Elegir un punto en el mapa: se busca un sitio del mundo (no las escuelas de la app)
 * para acercarse y se mueve el mapa hasta dejar el pin fijo del centro sobre la piedra.
 */
@Composable
internal fun MapPointPicker(start: Pair<Double, Double>?, searchPlaces: SearchPlacesUseCase, onDismiss: () -> Unit, onPick: (Double, Double) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var center by remember { mutableStateOf(start ?: (40.4 to -3.7)) }
    var zoom by remember { mutableStateOf(0.0) }
    var query by remember { mutableStateOf("") }
    var notFound by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<List<FoundPlace>>(emptyList()) }
    val focus = LocalFocusManager.current

    fun goTo(lat: Double, lon: Double, zoom: Double) {
        map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lon), zoom))
    }

    fun choose(place: FoundPlace) {
        found = emptyList()
        goTo(place.lat, place.lon, 14.0)
    }

    fun search() {
        val asked = query.trim()
        if (asked.isEmpty()) return
        focus.clearFocus()
        scope.launch {
            val places = runCatching { searchPlaces(asked) }.getOrDefault(emptyList()).ifEmpty { searchPlaces.tidy(searchOnDevice(context, asked)) }
            // Mientras contestaba se ha escrito otra cosa.
            if (asked != query.trim()) return@launch
            notFound = places.isEmpty()
            if (places.size == 1) choose(places.first()) else found = places
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        DialogSystemBars(onDark = true)
        val mapView = remember {
            newMapView(context).apply {
                onCreate(null); onStart(); onResume()
                getMapAsync { m ->
                    m.setStyle(Style.Builder().fromJson(MapStyles.satelliteNames))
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
            Image(painterResource(R.drawable.ic_map_school), null, Modifier.align(Alignment.Center).height(PIN_DP.dp).offset(y = -(PIN_DP / 2).dp))

            Column(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(Floating.Side), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FloatingSearchField(query, { query = it; notFound = false; found = emptyList() }, stringResource(R.string.map_pick_search), Modifier.weight(1f), onSearch = ::search)
                    FloatingRoundButton(CumbreIcons.Location, stringResource(R.string.map_pick_here), { scope.launch { currentLocation(context)?.let { goTo(it.lat, it.lon, 17.0) } } })
                }
                if (found.isNotEmpty()) Column(Modifier.fillMaxWidth().floatingCard().padding(horizontal = 16.dp, vertical = 4.dp)) {
                    found.forEachIndexed { i, place ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Box(Modifier.fillMaxWidth().clickable { choose(place) }.heightIn(min = 48.dp).padding(vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
                            Text(place.name, color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontSize = 15.sp, lineHeight = 20.sp))
                        }
                    }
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

/** Fuera de España el servidor no busca: lo hace el móvil. */
@Suppress("DEPRECATION")
private suspend fun searchOnDevice(context: Context, asked: String): List<FoundPlace> = withContext(Dispatchers.IO) {
    runCatching { Geocoder(context, Locale.getDefault()).getFromLocationName(asked, MAX_ON_DEVICE) }.getOrNull().orEmpty().map { a ->
        FoundPlace(a.getAddressLine(0) ?: listOfNotNull(a.featureName, a.adminArea, a.countryName).joinToString(", "), a.latitude, a.longitude)
    }
}

private const val MAX_ON_DEVICE = 5
private const val PIN_DP = 44

/** Desde más lejos, el pin tapa medio valle y el punto no diría nada. */
private const val PRECISE_ZOOM = 13.0
