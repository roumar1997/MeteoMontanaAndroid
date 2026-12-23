package com.meteomontana.android.ui.screens.schools.map

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Signpost
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.LocalParking
import androidx.compose.material.icons.outlined.Terrain
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Approach
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.SectorHours
import com.meteomontana.android.domain.model.UserLocation
import com.meteomontana.android.domain.util.Aspect
import com.meteomontana.android.domain.util.Geo
import com.meteomontana.android.domain.util.SectoresDesdeParking
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.FilterSection
import com.meteomontana.android.ui.components.floating.FloatingFilterSheet
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetAction
import com.meteomontana.android.ui.components.floating.SheetToggle
import com.meteomontana.android.ui.screens.schools.explore.stoneName
import com.meteomontana.android.util.AppText
import com.meteomontana.android.util.CatalogLabels

/** Abre la navegación hasta un punto. */
internal fun openDirections(context: Context, lat: Double, lon: Double) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$lat,$lon")))
    }
}

/** Qué se ve en el mapa: parkings, piedras, sectores y el fondo topográfico. */
@Composable
internal fun MapLayersSheet(state: SchoolMapState, onDismiss: () -> Unit) {
    FloatingSheet(stringResource(R.string.fl_layers_title), onDismiss) {
        SheetToggle(Icons.Outlined.LocalParking, stringResource(R.string.fl_layer_parkings), "PARKING" !in state.hiddenTypes) { state.toggleLayer("PARKING") }
        SheetToggle(Icons.Outlined.Landscape, stringResource(R.string.fl_layer_stones), "BLOCK" !in state.hiddenTypes) { state.toggleLayer("BLOCK") }
        SheetToggle(Icons.Outlined.Signpost, stringResource(R.string.fl_layer_sectors), "ZONE" !in state.hiddenTypes) { state.toggleLayer("ZONE") }
        val topo = state.style == MapStyleOption.TOPO
        SheetToggle(Icons.Outlined.Terrain, stringResource(R.string.fl_layer_topo), topo) {
            state.style = if (topo) MapStyleOption.SATELLITE else MapStyleOption.TOPO
        }
    }
}

/** Solo las piedras que miran a un lado, según lo votado. Cada opción dice cuántas hay. */
@Composable
internal fun MapAspectSheet(orientations: Map<String, String>, selected: String?, onSelect: (String?) -> Unit, onDismiss: () -> Unit) {
    val counts = orientations.values.groupingBy { it }.eachCount()
    val shown = selected?.let { counts[it] ?: 0 }
    FloatingFilterSheet(
        title = stringResource(R.string.fl_orientation),
        resultLabel = shown?.let { stringResource(R.string.fl_see, AppText.plural(R.plurals.fl_stones, it, it)) } ?: stringResource(R.string.fl_see_all),
        clearLabel = stringResource(R.string.fl_filters_clear), canClear = selected != null, onClear = { onSelect(null) }, onDismiss = onDismiss
    ) {
        FilterSection("aspect", stringResource(R.string.fl_faces_to)) {
            ChoicePill(stringResource(R.string.fl_all_f), selected == null, { onSelect(null) })
            Aspect.ALL.filter { (counts[it] ?: 0) > 0 }.forEach { a -> ChoicePill("${CatalogLabels.aspect(a)} · ${counts[a]}", a == selected, { onSelect(a) }) }
        }
    }
}

/** Lo que hace falta saber de un sector o de un parking, y a dónde se puede ir desde él. */
@Composable
internal fun MapPlaceSheet(
    state: SchoolMapState,
    place: Block,
    blocks: List<Block>,
    user: UserLocation?,
    hours: SectorHours?,
    approach: Approach?,
    onFollow: (Approach) -> Unit
) {
    val context = LocalContext.current
    val close = { state.place = null }
    val stones = blocks.filter { it.sectorBlockId == place.id && it.type == "BLOCK" }
    val best = hours?.let { h -> h.bestFrom?.let { from -> h.bestTo?.let { stringResource(R.string.fl_best_hours, from, it + 1) } } }
    val subtitle = listOfNotNull(
        if (stones.isEmpty()) null else AppText.plural(R.plurals.fl_stones, stones.size, stones.size),
        best, user?.let { distanceText(it, place) }
    ).joinToString(" · ")
    val fallback = stringResource(if (place.type == "PARKING") R.string.school_map_view_parking_fallback else R.string.school_map_view_sector_fallback)
    FloatingSheet(place.name.ifBlank { fallback }, close, subtitle) {
        stones.forEach { b ->
            SheetAction(Icons.Outlined.Landscape, stoneName(b.name), { close(); state.tap(b, blocks) }, detail = AppText.lineCount(b.lines.size, b.discipline))
        }
        if (approach != null) {
            SheetAction(Icons.AutoMirrored.Outlined.DirectionsWalk, stringResource(R.string.map_card_follow_path), { close(); onFollow(approach) })
        }
        SheetAction(Icons.Outlined.Directions, stringResource(R.string.map_card_directions), { close(); openDirections(context, place.lat, place.lon) })
        if (place.type == "PARKING") SectoresDesdeParking.calcular(place, blocks).forEach { s ->
            SheetAction(Icons.Outlined.Signpost, s.sector.name.ifBlank { stringResource(R.string.school_map_view_sector_fallback) },
                { state.tap(s.sector, blocks) }, detail = s.distanciaTexto)
        }
        if (stones.isNotEmpty()) {
            val folded = place.id in state.collapsedSectors
            SheetAction(
                if (folded) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                stringResource(if (folded) R.string.map_card_show_stones else R.string.map_card_hide_stones),
                { close(); state.toggleSectorStones(place.id) }
            )
        }
    }
}

private fun distanceText(user: UserLocation, place: Block): String {
    val km = Geo.haversineKm(user.lat, user.lon, place.lat, place.lon)
    return if (km < 1.0) "${(km * 1000).toInt()} m" else "%.1f km".format(km)
}
