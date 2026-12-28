package com.meteomontana.android.ui.screens.schools.explore

import com.meteomontana.android.ui.components.TrayFold
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.meteomontana.android.domain.util.GeoFrame
import com.meteomontana.android.domain.util.GeoSpot
import com.meteomontana.android.domain.util.SchoolMapFrame
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.pinmap.MapPin

/** Tarjeta suelta que va antes de los resultados (avisos, chips, contador…). */
class TrayItem(val key: String, val content: @Composable () -> Unit)

/** Lo que cada pestaña de Escuelas pone en la bandeja común: sus puntos, sus textos y sus tarjetas. */
class TrayTab(
    val pins: List<MapPin>,
    val frame: GeoFrame?,
    val frameKey: String,
    val countText: String,
    val summary: String,
    val lead: List<TrayItem>,
    /** La tarjeta del punto tocado; null si no hay ninguno o ya no está en la lista. */
    val pinCard: (@Composable () -> Unit)? = null,
    val clustered: Boolean = false,
    /** Lo que se despliega desde el lado del contador. */
    val fold: TrayFold? = null,
    val cards: LazyListScope.() -> Unit
)

/** Lo que se encuadra: los puntos y a ti. La ventana de mapa es baja y un círculo de 50 km los dejaría diminutos. */
internal fun trayFrame(spots: List<GeoSpot>, userLat: Double?, userLon: Double?): GeoFrame? {
    if (spots.isEmpty()) return null
    val me = if (userLat != null && userLon != null) listOf(GeoSpot(userLat, userLon)) else emptyList()
    return SchoolMapFrame.of(spots + me, null, null, null)
}

/** Una tarjeta con los márgenes laterales de la bandeja. */
internal fun LazyListScope.trayItem(key: Any, type: String, content: @Composable () -> Unit) =
    item(key = key, contentType = type) { Box(Modifier.padding(horizontal = Floating.Side)) { content() } }
