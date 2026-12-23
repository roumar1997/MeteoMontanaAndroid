package com.meteomontana.android.ui.screens.schools.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CloseFullscreen
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.UserLocation
import com.meteomontana.android.ui.components.SchoolsPinPainter
import com.meteomontana.android.ui.components.dismissKeyboardOnScroll
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingCountPill
import com.meteomontana.android.ui.components.floating.FloatingMapControls
import com.meteomontana.android.ui.components.floating.FloatingMiniBar
import com.meteomontana.android.ui.components.floating.FloatingPill
import com.meteomontana.android.ui.components.floating.FloatingRoundButton
import com.meteomontana.android.ui.components.floating.FloatingSegment
import com.meteomontana.android.ui.components.floating.FloatingSegmented
import com.meteomontana.android.ui.components.floating.MapControl
import com.meteomontana.android.ui.components.floating.MapTrayScaffold
import com.meteomontana.android.ui.components.floating.MapTrayState
import com.meteomontana.android.ui.components.pinmap.PinMap
import com.meteomontana.android.ui.components.pinmap.PinMapPadding
import com.meteomontana.android.ui.components.pinmap.PinMapState
import com.meteomontana.android.ui.guide.guideTarget
import kotlinx.coroutines.launch

/** Las tres vistas de Escuelas. */
enum class SchoolsTab { SCHOOLS, LINES, GYMS }

/** La fila del buscador de una pestaña. Los botones que no le tocan van a null. */
class SearchRowState(
    val query: String,
    val onQuery: (String) -> Unit,
    val placeholder: Int,
    val filterCount: Int,
    val onFilters: () -> Unit,
    val favorites: Pair<Boolean, () -> Unit>? = null,
    val favoritesLabel: Int = R.string.fl_only_favorites,
    val days: DaysState? = null
)

class DaysState(val label: String, val open: Boolean, val selected: Set<Int>, val onOpen: () -> Unit, val onToggle: (Int) -> Unit, val onToday: () -> Unit)

/** La bandeja de Escuelas: mapa detrás, controles flotantes y las tarjetas de la pestaña elegida. */
@Composable
internal fun SchoolsTray(
    tab: SchoolsTab,
    content: TrayTab,
    tray: MapTrayState,
    map: PinMapState,
    location: UserLocation?,
    search: SearchRowState,
    gymsEnabled: Boolean,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onTab: (SchoolsTab) -> Unit,
    onPin: (String) -> Unit,
    onRequestLocation: () -> Unit,
    header: @Composable () -> Unit,
    overlay: @Composable BoxScope.() -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // La tarjeta queda entera por debajo del desvanecido del borde.
    val revealGap = with(LocalDensity.current) { 14.dp.roundToPx() }
    val painter = remember(context) { SchoolsPinPainter(context) }
    // Al escribir, el mapa se pliega: si no, el teclado tapa lo que se encuentra.
    LaunchedEffect(search.query.isNotBlank()) { if (search.query.isNotBlank()) tray.collapse() }
    MapTrayScaffold(
        state = tray, isRefreshing = refreshing, onRefresh = onRefresh, listModifier = Modifier.dismissKeyboardOnScroll(), overlay = overlay,
        map = { insets ->
            PinMap(
                content.pins, painter, map, modifier = Modifier.fillMaxSize().guideTarget("schools.map"),
                onSelect = { id -> onPin(id); scope.launch { content.listIndex(id)?.let { tray.reveal(it, gapPx = revealGap) } } },
                userLat = location?.lat, userLon = location?.lon,
                frame = content.frame.takeIf { tray.measured }, frameKey = content.frameKey,
                padding = PinMapPadding(insets.top, insets.bottom), clustered = content.clustered
            )
        },
        mapControls = { collapsed ->
            FloatingMapControls(buildList {
                if (tray.mapOnly) add(MapControl(Icons.Outlined.CloseFullscreen, stringResource(R.string.fl_back_to_list), { tray.mapOnly = false }))
                else add(MapControl(Icons.Outlined.OpenInFull, stringResource(R.string.fl_only_map), { tray.mapOnly = true }))
                if (!collapsed) add(MapControl(Icons.Outlined.Layers, stringResource(R.string.fl_map_layers), { map.satellite = !map.satellite }))
                add(MapControl(Icons.Outlined.MyLocation, stringResource(R.string.explore_location_button), {
                    if (location != null) map.flyTo(location.lat, location.lon, minZoom = 9.0) else onRequestLocation()
                }))
            })
        },
        header = header,
        controls = {
            FloatingSegmented(
                buildList {
                    add(FloatingSegment(SchoolsTab.SCHOOLS, stringResource(R.string.explore_tab_schools)))
                    add(FloatingSegment(SchoolsTab.LINES, stringResource(R.string.fl_tab_lines)))
                    if (gymsEnabled) add(FloatingSegment(SchoolsTab.GYMS, stringResource(R.string.fl_tab_gyms)))
                },
                tab, onTab, Modifier.fillMaxWidth()
            )
            SearchRow(search)
        },
        miniBar = { FloatingMiniBar(content.countText, content.summary, Icons.Outlined.KeyboardArrowUp, { tray.mapOnly = false }) }
    ) {
        item(key = "count-pill", contentType = "pill") {
            Box(Modifier.fillMaxWidth().padding(bottom = Floating.Gap), contentAlignment = Alignment.Center) {
                val hidden = map.hiddenBelow
                FloatingCountPill(
                    if (hidden > 0) stringResource(R.string.fl_hidden_below, hidden) else content.countText, highlighted = hidden > 0,
                    icon = Icons.Outlined.KeyboardArrowDown, onClick = { tray.mapOnly = true }
                )
            }
        }
        content.lead.forEach { lead -> trayItem(lead.key, "lead") { lead.content() } }
        content.cards(this)
    }
}

@Composable
private fun SearchRow(s: SearchRowState) {
    Row(
        Modifier.fillMaxWidth().padding(top = Floating.Gap).guideTarget("schools.filters"),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        FloatingSearchField(s.query, s.onQuery, stringResource(s.placeholder), Modifier.weight(1f).testTag("schools_search"))
        s.favorites?.let { (on, toggle) ->
            FloatingRoundButton(if (on) Icons.Filled.Star else Icons.Outlined.StarBorder, stringResource(s.favoritesLabel), toggle, active = on)
        }
        FloatingRoundButton(Icons.Outlined.Tune, stringResource(R.string.fl_filters), s.onFilters, count = s.filterCount)
        s.days?.let { d ->
            FloatingPill(
                d.label, d.onOpen, active = true, mono = true,
                trailing = if (d.open) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown
            )
        }
    }
    s.days?.let { FloatingDaysRow(it.open, it.selected, it.onToggle, it.onToday) }
}
