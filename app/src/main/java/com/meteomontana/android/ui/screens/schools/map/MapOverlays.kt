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
import com.meteomontana.android.domain.model.Current
import com.meteomontana.android.ui.components.shimmer
import kotlinx.coroutines.delay
import org.maplibre.android.maps.MapView

/** Sin conexión las teselas pueden no acabar nunca de pintarse: a los pocos segundos se quita el esqueleto igual. */
private const val MAP_WAIT_MILLIS = 4_000L

/** Mientras el mapa no está pintado, un esqueleto como el del resto de la app; después, el viento si [wind] no es null. */
@Composable
internal fun MapOverlays(state: SchoolMapState, wind: Current?) {
    val view = state.view
    var painted by remember(view) { mutableStateOf(false) }
    DisposableEffect(view) {
        val listener = MapView.OnDidFinishRenderingMapListener { fully -> if (fully) painted = true }
        view?.addOnDidFinishRenderingMapListener(listener)
        onDispose { view?.removeOnDidFinishRenderingMapListener(listener) }
    }
    LaunchedEffect(view) { delay(MAP_WAIT_MILLIS); painted = true }
    if (!painted) {
        Box(Modifier.fillMaxSize().shimmer().background(MaterialTheme.colorScheme.surfaceVariant))
        return
    }
    val from = wind?.windDirection ?: return
    MapWindStreaks(from, wind.windSpeed) { state.map?.cameraPosition?.bearing?.toFloat() ?: 0f }
}
