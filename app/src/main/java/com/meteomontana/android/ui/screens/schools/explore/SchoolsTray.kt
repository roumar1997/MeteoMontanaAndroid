package com.meteomontana.android.ui.screens.schools.explore

import androidx.compose.foundation.layout.Box
import com.meteomontana.android.ui.components.FloatingSearchField
import com.meteomontana.android.ui.icons.CumbreIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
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
import com.meteomontana.android.ui.components.TrayCountPill
import com.meteomontana.android.ui.components.TrayMapControls
import com.meteomontana.android.ui.components.dismissKeyboardOnScroll
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingMiniBar
import com.meteomontana.android.ui.components.floating.FloatingPill
import com.meteomontana.android.ui.components.floating.FloatingRoundButton
import com.meteomontana.android.ui.components.floating.FloatingSegment
import com.meteomontana.android.ui.components.floating.FloatingSegmented
import com.meteomontana.android.ui.components.floating.MapTrayScaffold
import com.meteomontana.android.ui.components.floating.MapTrayState
import com.meteomontana.android.ui.components.pinmap.PinMap
import com.meteomontana.android.ui.components.pinmap.PinMapPadding
import com.meteomontana.android.ui.components.pinmap.PinMapState
import com.meteomontana.android.ui.guide.guideTarget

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

class DaysState(val label: String, val open: Boolean, val selected: Set<String>, val onOpen: () -> Unit, val onToggle: (String) -> Unit, val onToday: () -> Unit)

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
    /** El punto tocado; null = se ha tocado el mapa. */
    onPin: (String?) -> Unit,
    onRequestLocation: () -> Unit,
    header: @Composable () -> Unit,
    overlay: @Composable BoxScope.() -> Unit
) {
    val context = LocalContext.current
    val painter = remember(context) { SchoolsPinPainter(context) }
    LaunchedEffect(content.pinCard == null) { if (content.pinCard == null) map.leave() }
    // Al escribir, el mapa se pliega: si no, el teclado tapa lo que se encuentra.
    val searching = search.query.isNotBlank()
    val typing = searching && WindowInsets.ime.getBottom(LocalDensity.current) > 0
    LaunchedEffect(searching, typing) {
        when {
            typing -> tray.list.scrollToItem(0)
            searching -> tray.collapse()
        }
    }
    MapTrayScaffold(
        state = tray, isRefreshing = refreshing, onRefresh = onRefresh, listModifier = Modifier.dismissKeyboardOnScroll(), overlay = overlay,
        card = content.pinCard, folded = searching, typing = typing,
        map = { insets ->
            PinMap(
                content.pins, painter, map, modifier = Modifier.fillMaxSize(),
                onSelect = { id -> onPin(id); content.pins.find { it.id == id }?.let { map.visit(it.lat, it.lon) } }, onTapEmpty = { onPin(null) },
                userLat = location?.lat, userLon = location?.lon,
                frame = content.frame.takeIf { tray.measured }, frameKey = content.frameKey,
                padding = PinMapPadding(insets.top, insets.bottom, sides = PinMapPadding.BESIDE_BUTTONS), clustered = content.clustered
            )
        },
        mapControls = { collapsed ->
            Box(Modifier.guideTarget("schools.map")) { TrayMapControls(tray, map, location?.lat, location?.lon, collapsed, onRequestLocation) }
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
        miniBar = { FloatingMiniBar(content.countText, content.summary, CumbreIcons.ChevronUp, { tray.mapOnly = false }) }
    ) {
        if (!typing) item(key = "count-pill", contentType = "pill") {
            TrayCountPill(content.countText, tray, map, content.fold)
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
        FloatingRoundButton(CumbreIcons.Sliders, stringResource(R.string.fl_filters), s.onFilters, count = s.filterCount)
        s.days?.let { d ->
            FloatingPill(
                d.label, d.onOpen, active = true, mono = true,
                trailing = if (d.open) CumbreIcons.ChevronUp else CumbreIcons.ChevronDown
            )
        }
    }
    s.days?.let { FloatingDaysRow(it.open, it.selected, it.onToggle, it.onToday) }
}
