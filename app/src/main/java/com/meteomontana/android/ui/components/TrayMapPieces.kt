package com.meteomontana.android.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingCountPill
import com.meteomontana.android.ui.components.floating.FloatingMapControls
import com.meteomontana.android.ui.components.floating.MapControl
import com.meteomontana.android.ui.components.floating.MapTrayState
import com.meteomontana.android.ui.components.pinmap.PinMapState
import com.meteomontana.android.ui.icons.CumbreIcons

// Lo que comparten las bandejas con mapa detrás (Escuelas y Quedadas).

/** Ampliar, capas y dónde estoy. Plegado, las capas se quitan: no caben. */
@Composable
internal fun TrayMapControls(tray: MapTrayState, map: PinMapState, lat: Double?, lon: Double?, collapsed: Boolean, onRequestLocation: () -> Unit) =
    FloatingMapControls(buildList {
        if (tray.mapOnly) add(MapControl(CumbreIcons.Shrink, stringResource(R.string.fl_back_to_list), { tray.mapOnly = false }))
        else add(MapControl(CumbreIcons.Expand, stringResource(R.string.fl_only_map), { tray.mapOnly = true }))
        if (!collapsed) add(MapControl(CumbreIcons.Layers, stringResource(R.string.fl_map_layers), { map.satellite = !map.satellite }))
        add(MapControl(CumbreIcons.Location, stringResource(R.string.explore_location_button), {
            if (lat != null && lon != null) map.flyTo(lat, lon, minZoom = 9.0) else onRequestLocation()
        }))
    })

/** «5 quedadas ⌄» o, si la lista tapa puntos, «3 debajo de la lista ⌄». Tocarla deja solo el mapa. */
@Composable
internal fun TrayCountPill(countText: String, tray: MapTrayState, map: PinMapState) =
    Box(Modifier.fillMaxWidth().padding(bottom = Floating.Gap), contentAlignment = Alignment.Center) {
        val hidden = map.hiddenBelow
        FloatingCountPill(
            if (hidden > 0) stringResource(R.string.fl_hidden_below, hidden) else countText, highlighted = hidden > 0,
            icon = CumbreIcons.ChevronDown, onClick = { tray.mapOnly = true }
        )
    }

/** Lo que dice el contador: mientras se carga o si falla, un «0» parecería un resultado. */
@Composable
internal fun trayCount(loading: Boolean, failed: Boolean, count: @Composable () -> String): String = when {
    loading -> stringResource(R.string.fl_loading)
    failed -> stringResource(R.string.fl_not_loaded)
    else -> count()
}
