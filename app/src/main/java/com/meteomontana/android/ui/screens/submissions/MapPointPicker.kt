package com.meteomontana.android.ui.screens.submissions

import android.location.Geocoder
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.meteomontana.android.R
import com.meteomontana.android.data.map.withMapLibre
import com.meteomontana.android.ui.screens.schools.SATELLITE_RASTER_STYLE
import com.meteomontana.android.ui.screens.schools.currentLocation
import com.meteomontana.android.ui.theme.Terra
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
    var keyboard: SoftwareKeyboardController? = null
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var center by remember { mutableStateOf(start ?: (40.4 to -3.7)) }
    var query by remember { mutableStateOf("") }
    var notFound by remember { mutableStateOf(false) }
    val card = cardColor()

    fun goTo(lat: Double, lon: Double, zoom: Double) {
        map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lon), zoom))
    }

    fun search() {
        keyboard?.hide()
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
        keyboard = LocalSoftwareKeyboardController.current
        val mapView = remember {
            MapView(context.withMapLibre(), MapLibreMapOptions.createFromAttributes(context).textureMode(true)).apply {
                onCreate(null); onStart(); onResume()
                getMapAsync { m ->
                    m.setStyle(Style.Builder().fromJson(SATELLITE_RASTER_STYLE))
                    m.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(center.first, center.second), if (start != null) 16.0 else 5.0))
                    m.addOnCameraIdleListener {
                        m.cameraPosition.target?.let { center = it.latitude to it.longitude }
                    }
                    map = m
                }
            }
        }
        DisposableEffect(Unit) { onDispose { mapView.onPause(); mapView.onStop(); mapView.onDestroy() } }

        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

            // La punta del pin marca el centro exacto.
            Icon(Icons.Filled.Place, null, tint = Terra,
                modifier = Modifier.align(Alignment.Center).size(48.dp).offset(y = (-22).dp))

            Column(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextField(
                    value = query,
                    onValueChange = { query = it; notFound = false },
                    placeholder = { Text(stringResource(R.string.map_pick_search)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, null, tint = Terra) },
                    trailingIcon = {
                        Icon(Icons.Outlined.Close, null, modifier = Modifier.clip(CircleShape).clickable(onClick = onDismiss).padding(8.dp))
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                    shape = CircleShape,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = card, unfocusedContainerColor = card,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    stringResource(if (notFound) R.string.map_pick_none else R.string.map_pick_move),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.clip(CircleShape).background(card).padding(horizontal = 14.dp, vertical = 6.dp)
                        .align(Alignment.CenterHorizontally)
                )
            }

            Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.align(Alignment.End).clip(CircleShape).background(card)
                    .clickable {
                        scope.launch { currentLocation(context)?.let { goTo(it.lat, it.lon, 17.0) } }
                    }.padding(12.dp)) {
                    Icon(Icons.Outlined.MyLocation, stringResource(R.string.map_pick_here), tint = Terra)
                }
                Button(
                    onClick = { onPick(center.first, center.second) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Terra, contentColor = Color.White),
                    shape = CircleShape
                ) { Text(stringResource(R.string.map_pick_use)) }
            }
        }
    }
}
