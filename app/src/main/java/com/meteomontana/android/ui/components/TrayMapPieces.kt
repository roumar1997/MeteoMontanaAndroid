package com.meteomontana.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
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
            if (lat != null && lon != null) map.around(lat, lon) else onRequestLocation()
        }))
    })

/** Algo que se abre y se cierra desde el lado del contador («Comparar favoritas»). */
class TrayFold(val label: String, val icon: ImageVector, val open: Boolean, val onToggle: () -> Unit)

/** «5 quedadas ⌄» o, si la lista tapa puntos, «3 debajo de la lista ⌄». Tocarla deja solo el mapa. Con [fold], los dos en una fila. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrayCountPill(countText: String, tray: MapTrayState, map: PinMapState, fold: TrayFold? = null) = FlowRow(
    Modifier.fillMaxWidth().padding(horizontal = if (fold == null) 0.dp else Floating.Side).padding(bottom = Floating.Gap),
    horizontalArrangement = if (fold == null) Arrangement.Center else Arrangement.SpaceBetween,
    verticalArrangement = Arrangement.spacedBy(6.dp)
) {
    val hidden = map.hiddenBelow
    FloatingCountPill(
        if (hidden > 0) stringResource(R.string.fl_hidden_below, hidden) else countText, highlighted = hidden > 0,
        icon = CumbreIcons.ChevronDown, onClick = { tray.mapOnly = true }
    )
    if (fold != null) FloatingCountPill(
        fold.label, highlighted = false, icon = if (fold.open) CumbreIcons.ChevronUp else CumbreIcons.ChevronDown,
        onClick = fold.onToggle, leading = fold.icon
    )
}

/** Lo que dice el contador: mientras se carga o si falla, un «0» parecería un resultado. */
@Composable
internal fun trayCount(loading: Boolean, failed: Boolean, count: @Composable () -> String): String = when {
    loading -> stringResource(R.string.fl_loading)
    failed -> stringResource(R.string.fl_not_loaded)
    else -> count()
}
