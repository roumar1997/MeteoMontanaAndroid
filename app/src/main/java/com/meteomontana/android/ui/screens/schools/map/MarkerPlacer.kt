package com.meteomontana.android.ui.screens.schools.map

import com.meteomontana.android.ui.components.fadedIf
import com.meteomontana.android.ui.components.PIEDRA_COLOR
import com.meteomontana.android.ui.components.cachedIcon
import com.meteomontana.android.ui.components.wallPointBitmap
import com.meteomontana.android.ui.components.blockBitmap
import com.meteomontana.android.ui.components.blockKindBitmap
import com.meteomontana.android.ui.components.smallBlockBitmap
import com.meteomontana.android.domain.usecase.map.SectorArea
import com.meteomontana.android.util.AppText
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.width
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.usecase.map.GeoPoint
import org.maplibre.android.annotations.IconFactory
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.annotations.PolylineOptions
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap

/**
 * SINCRONIZA los datos (piedras/parkings/zonas/usuario/previews) con las
 * anotaciones de MapLibre y resuelve marker->Block en los taps.
 *
 * CLASE con estado de INSTANCIA (antes: mapas mutables globales a nivel de
 * fichero — dos mapas vivos habrian colisionado). Cada mapa crea su placer.
 */
internal class MarkerPlacer {

    // Mapa de markers activos para poder mapear marker -> Block al tocar
    private val markerBlockMap = mutableMapOf<Long, Block>()
    private val polylineBlockMap = mutableMapOf<Long, Block>()

    private val userDot = UserDotLayer()

    private val sectorNames = SectorNamesLayer()

    /** Lo que va por encima de los marcadores, en su orden. */
    fun raise(map: MapLibreMap) { sectorNames.raise(map); userDot.raise(map) }

    fun place(
        ctx: android.content.Context,
        map: MapLibreMap,
        blocks: List<Block>,
        ghost: com.meteomontana.android.ui.screens.propose.CorrectionGhost? = null,
        userLoc: com.meteomontana.android.domain.model.UserLocation? = null,
        wallPreview: List<Pair<Double, Double>> = emptyList(),
        headingDeg: Float? = null,
        /** Las que quedarían tapadas por otra puesta en el mismo punto: dónde se pintan. */
        spread: Map<String, GeoPoint> = emptyMap(),
        names: List<SectorName> = emptyList(),
        /** De lejos: los sectores como zonas y las piedras pequeñas. null = de cerca. */
        areas: List<SectorArea>? = null,
        onBlockTap: (Block) -> Unit
    ) {
        map.clear()
        markerBlockMap.clear()
        polylineBlockMap.clear()
    
        val iconFactory = IconFactory.getInstance(ctx)
        areas?.let(map::drawAreas)
        val asArea = areas.orEmpty().filterNot { it.needsPin }.map { it.id }.toSet()
        fun stoneIcon(b: Block, faded: Boolean) =
            if (areas != null) cachedIcon(iconFactory, "small:${b.discipline.uppercase()}") { smallBlockBitmap(ctx, b.discipline) ?: blockBitmap(b.name) }
            else cachedIcon(iconFactory, "block:${b.name}:${b.discipline}:$faded") { (blockKindBitmap(ctx, b.name, b.discipline) ?: blockBitmap(b.name)).fadedIf(faded) }
    
        // Orden de pintado: piedras primero, PARKING/ZONE/SCHOOL después → los
        // sectores no quedan tapados por las piedras.
        val paintOrder = blocks.filterNot { it.id in asArea }.sortedBy {
            com.meteomontana.android.domain.usecase.map.MapGeometry.paintRank(it.type)
        }
        paintOrder.forEach { b ->
            // Si este marker está siendo movido (es el original), lo pintamos semitransparente.
            val isOriginalBeingMoved = ghost != null && (
                (ghost.originalId == null && b.id == "__SCHOOL__") ||
                (ghost.originalId != null && b.id == ghost.originalId)
            )
            val faded = isOriginalBeingMoved
            // MURO (geometry=LINE) con polilínea válida: se pinta como LÍNEA del MISMO
            // color que la piedra (no como marcador) → 1 muro = 1 línea, no 16 pines.
            // El número va en un marcador en el punto medio (tappable, mismo estilo).
            val wallPath = if (b.type.equals("BLOCK", true) && b.geometry.equals("LINE", true))
                parseWallPath(b.path) else emptyList()
            if (wallPath.size >= 2) {
                val polyline = map.addPolyline(
                    PolylineOptions()
                        .addAll(wallPath)
                        .color(android.graphics.Color.parseColor(PIEDRA_COLOR))
                        .alpha(if (faded) 0.35f else 1f)
                        .width(5f)
                )
                polylineBlockMap[polyline.id] = b
                val mid = wallPath[wallPath.size / 2]
                val midMarker = map.addMarker(
                    MarkerOptions()
                        .position(mid)
                        .icon(stoneIcon(b, faded))
                        .title(b.name)
                )
                markerBlockMap[midMarker.id] = b
                return@forEach
            }
    
            val icon = when (b.type.uppercase()) {
                "PARKING" -> cachedIcon(iconFactory, "parking:$isOriginalBeingMoved") {
                    pinBitmap(ctx, R.drawable.ic_map_parking, 38).fadedIf(isOriginalBeingMoved) }
                "ZONE"    -> cachedIcon(iconFactory, "zone:$isOriginalBeingMoved") {
                    pinBitmap(ctx, R.drawable.ic_map_sector, 40).fadedIf(isOriginalBeingMoved) }
                "SCHOOL"  -> cachedIcon(iconFactory, "school:$isOriginalBeingMoved") {
                    pinBitmap(ctx, R.drawable.ic_map_school, 40).fadedIf(isOriginalBeingMoved) }
                else      -> stoneIcon(b, faded)
            }
            val marker = map.addMarker(
                MarkerOptions()
                    .position(spread[b.id]?.let { LatLng(it.lat, it.lon) } ?: LatLng(b.lat, b.lon))
                    .icon(icon)
                    .title(b.name)
            )
            markerBlockMap[marker.id] = b
        }
    
        // Preview del muro en construcción: polilínea terra + un punto numerado por tap.
        if (wallPreview.isNotEmpty()) {
            val pts = wallPreview.map { (lat, lon) -> LatLng(lat, lon) }
            if (pts.size >= 2) {
                map.addPolyline(
                    PolylineOptions()
                        .addAll(pts)
                        .color(android.graphics.Color.parseColor(PIEDRA_COLOR))
                        .width(5f)
                )
            }
            pts.forEachIndexed { idx, p ->
                map.addMarker(
                    MarkerOptions()
                        .position(p)
                        .icon(cachedIcon(iconFactory, "wallpt:${idx + 1}") { wallPointBitmap(idx + 1) })
                )
            }
        }
    
        sectorNames.show(map, names, ctx.resources.displayMetrics.density)
        userDot.show(map, userLoc, headingDeg)

        map.setOnMarkerClickListener { marker ->
            markerBlockMap[marker.id]?.let { onBlockTap(it) }
            true
        }
        // Tocar la LÍNEA de un muro abre su ficha (igual que tocar su número).
        map.setOnPolylineClickListener { polyline ->
            polylineBlockMap[polyline.id]?.let { onBlockTap(it) }
        }
    }
}

/** Parsea el `path` de un muro a LatLng. Delega el parseo en MapGeometry
 *  (shared, testeado por MapGeometryTest) y solo mapea al tipo de MapLibre. */
internal fun parseWallPath(path: String?): List<LatLng> =
    com.meteomontana.android.domain.usecase.map.MapGeometry.parseWallPath(path)
        .map { LatLng(it.lat, it.lon) }
