package com.meteomontana.android.ui.screens.schools

import android.graphics.Bitmap
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import org.maplibre.android.annotations.IconFactory
import org.maplibre.android.annotations.Marker
import org.maplibre.android.maps.MapView
import com.meteomontana.android.domain.util.Geo

/**
 * Panel desplegable "VER MAPA" en la pantalla de escuelas.
 * Equivalente a `js/sectors/map-panel.js` de la PWA:
 *  - Toggle negro con eyebrow + chevron.
 *  - Cuando abre, muestra MapView con un marker por escuela visible
 *    (las que ya filtró el viewmodel).
 *  - Color del marker según score (verde / ámbar / rojo).
 *  - Tap en marker → tarjeta abajo con nombre, score, roca, estilo,
 *    km, "Cómo llegar" (Google Maps) y "Ver detalle".
 *  - Cuando cambian los filtros (= cambia `schools`), re-sincroniza
 *    markers automáticamente.
 *
 * Markers se re-pintan con un Bitmap generado a mano (diamante rotado
 * + score blanco encima) para parecerse al pin de la PWA.
 */

/* ─────────────────────────────────────────────────────────────────────────── */

/* ─────────────────────────────────────────────────────────────────────────── */
/*  Markers                                                                    */
/* ─────────────────────────────────────────────────────────────────────────── */

internal val activeMarkers = mutableListOf<Marker>()
internal val markerSchoolBySnippet = mutableMapOf<String, String>()

/** Caché de iconos (ver comentario en syncMarkers: evita corromper el atlas). */
internal val panelIconCache = HashMap<String, org.maplibre.android.annotations.Icon>()
internal fun cachedPanelIcon(
    ctx: android.content.Context,
    key: String,
    make: () -> Bitmap
): org.maplibre.android.annotations.Icon =
    panelIconCache.getOrPut(key) { IconFactory.getInstance(ctx).fromBitmap(make()) }

/** Distancia aproximada en km. Null si no tenemos ubicación del usuario. */
internal fun haversineKm(lat1: Double?, lon1: Double?, lat2: Double, lon2: Double): Double? {
    if (lat1 == null || lon1 == null) return null
    return Geo.haversineKm(lat1, lon1, lat2, lon2)
}
