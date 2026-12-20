package com.meteomontana.android.ui.screens.schools.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.meteomontana.android.ui.components.shimmer
import com.meteomontana.android.ui.screens.detail.SchoolDetailViewModel
import kotlinx.coroutines.delay
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView

/** Sin conexión las teselas pueden no acabar nunca de pintarse: a los pocos segundos se quita el esqueleto igual. */
private const val MAP_WAIT_MILLIS = 4_000L

/**
 * Lo que va encima del mapa de la escuela: mientras no está pintado, un esqueleto como el del resto de la app (antes
 * se veía gris con las flechas del viento encima, Álvaro, 2026-12-20); después, el viento.
 */
@Composable
internal fun MapOverlays(
    mapView: MapView?,
    map: MapLibreMap?,
    viewModel: SchoolDetailViewModel,
    windOn: Boolean
) {
    var painted by remember(mapView) { mutableStateOf(false) }
    DisposableEffect(mapView) {
        val listener = MapView.OnDidFinishRenderingMapListener { fully -> if (fully) painted = true }
        mapView?.addOnDidFinishRenderingMapListener(listener)
        onDispose { mapView?.removeOnDidFinishRenderingMapListener(listener) }
    }
    LaunchedEffect(mapView) { delay(MAP_WAIT_MILLIS); painted = true }
    if (painted) {
        MapWindStreaks(map, viewModel, windOn)
    } else {
        Box(Modifier.fillMaxSize().shimmer().background(MaterialTheme.colorScheme.surfaceVariant))
    }
}
