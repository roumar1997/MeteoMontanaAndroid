package com.meteomontana.android.ui.screens.schools.map

import android.graphics.Color
import com.meteomontana.android.domain.usecase.map.SectorArea
import org.maplibre.android.annotations.PolygonOptions
import org.maplibre.android.annotations.PolylineOptions
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap

/** El contorno de cada zona, con un velo claro dentro. Va antes que las piedras, para quedar debajo. */
internal fun MapLibreMap.drawAreas(areas: List<SectorArea>) = areas.filter { it.outline.isNotEmpty() }.forEach { area ->
    val ring = area.outline.map { LatLng(it.lat, it.lon) }
    addPolygon(PolygonOptions().addAll(ring).fillColor(VEIL).strokeColor(Color.TRANSPARENT).alpha(VEIL_ALPHA))
    addPolyline(PolylineOptions().addAll(ring + ring.first()).color(Color.WHITE).width(2.2f))
}

private val VEIL = Color.parseColor("#F4F2EC")
private const val VEIL_ALPHA = 0.34f
