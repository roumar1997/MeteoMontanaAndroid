package com.meteomontana.android.ui.screens.profile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.OnTabReselect
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingMapControls
import com.meteomontana.android.ui.components.floating.FloatingMiniBar
import com.meteomontana.android.ui.components.floating.FloatingPill
import com.meteomontana.android.ui.components.floating.FloatingSegment
import com.meteomontana.android.ui.components.floating.FloatingSegmented
import com.meteomontana.android.ui.components.floating.MapControl
import com.meteomontana.android.ui.components.pinmap.rememberPinMapState
import com.meteomontana.android.ui.guide.guideTarget
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.navigation.Destination
import kotlinx.coroutines.launch

/** Lo que la página necesita de quien la pone: el sitio que hay y qué hacer fuera de ella. */
internal class ProfilePageHost(
    /** Lo que ocupan el reloj y la barra de pestañas. */
    val top: Dp,
    val bottom: Dp,
    val go: (Destination) -> Unit,
    /** Trae todo otra vez y vuelve cuando ha terminado. */
    val refresh: suspend () -> Unit,
    val onPhotoChanged: () -> Unit,
    /** Cuánto hay que subir la burbuja de Cumbri; null = se aparta. */
    val onBubble: (Dp?) -> Unit,
    val bar: @Composable () -> Unit
)

private enum class Tab { SUMMARY, STATS }

/** Lo que asoma el mapa entre las pestañas y la tarjeta de Estadísticas. */
private val MAP_GAP = 40.dp

/** Por debajo de esto el mapa no se ve: la página entera se desliza. */
private val MIN_MAP = 120.dp

/**
 * El perfil, el mío o el de otra persona: detrás, el mapa de dónde ha escalado; encima, quién es y sus tarjetas. En
 * Estadísticas la tarjeta se desliza por encima del mapa.
 */
@Composable
internal fun ProfilePage(m: ProfilePageModel, host: ProfilePageHost, startInStats: Boolean = false, startInGym: Boolean = false) {
    var tab by rememberSaveable { mutableStateOf(if (startInStats) Tab.STATS else Tab.SUMMARY) }
    var onlyMap by rememberSaveable { mutableStateOf(false) }
    val stats = rememberProfileStatsUi(gym = startInGym)
    val pins = rememberPinMapState()
    val map = remember(pins) { ProfileMapState(pins) }
    val density = LocalDensity.current
    var barHeight by remember { mutableStateOf(0.dp) }
    var headHeight by remember { mutableStateOf(0.dp) }
    var cardsHeight by remember { mutableStateOf(0.dp) }
    val summaryScroll = rememberScrollState()
    val statsList = rememberLazyListState()
    BackHandler(onlyMap) { onlyMap = false }
    OnTabReselect {
        onlyMap = false
        pins.home()
        if (tab == Tab.STATS) statsList.animateScrollToItem(0) else summaryScroll.animateScrollTo(0)
    }

    val segmented: @Composable () -> Unit = {
        FloatingSegmented(
            listOf(
                FloatingSegment(Tab.SUMMARY, stringResource(R.string.pf_summary)),
                FloatingSegment(Tab.STATS, stringResource(R.string.pf_stats), modifier = Modifier.guideTarget("profile.stats"))
            ), tab, { tab = it }
        )
    }
    val identity: @Composable () -> Unit = {
        ProfileIdentityCard(
            m.person, m.rewards, { host.go(Destination.FollowList(m.person.uid, "following")) }, { host.go(Destination.FollowList(m.person.uid, "followers")) },
            { host.go(Destination.ProfileTitle) }, host.onPhotoChanged
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val summary = tab == Tab.SUMMARY || m.person.locked
        val free = maxHeight - host.bottom - barHeight - headHeight - cardsHeight
        val measured = headHeight > 0.dp && cardsHeight > 0.dp
        val cramped = summary && !onlyMap && measured && free < MIN_MAP
        LaunchedEffect(summary, cramped, cardsHeight) { host.onBubble(if (summary && !cramped) cardsHeight else null) }

        // Sin sitio para todo, el mapa se encuadra en la franja que se ve antes de deslizar.
        val covered = if (cramped) (maxHeight - barHeight - headHeight - MIN_MAP).coerceAtLeast(0.dp) else host.bottom + cardsHeight
        ProfileMap(m.journal.climbed, map, top = barHeight + headHeight, bottom = covered, ready = summary && measured)
        if (summary) Column(Modifier.fillMaxSize()) {
            // La barra de iconos se queda quieta: si no hay sitio para todo, lo que se desliza es lo de debajo.
            Box(Modifier.fillMaxWidth().onSizeChanged { barHeight = with(density) { it.height.toDp() } }.padding(top = host.top + 6.dp).padding(horizontal = Floating.Side)) { host.bar() }
            Column(Modifier.fillMaxWidth().weight(1f).then(if (cramped) Modifier.verticalScroll(summaryScroll) else Modifier)) {
                Column(
                    Modifier.fillMaxWidth().onSizeChanged { headHeight = with(density) { it.height.toDp() } }.padding(horizontal = Floating.Side).padding(top = Floating.Gap),
                    verticalArrangement = Arrangement.spacedBy(Floating.Gap)
                ) {
                    if (!onlyMap) {
                        identity()
                        if (!m.person.locked) segmented()
                    }
                }
                Box(if (cramped) Modifier.fillMaxWidth().height(MIN_MAP) else Modifier.fillMaxWidth().weight(1f)) {
                    if (!m.person.locked) MapButtons(m, map, onlyMap) { onlyMap = !onlyMap }
                }
                Column(
                    Modifier.fillMaxWidth().onSizeChanged { cardsHeight = with(density) { it.height.toDp() } }.padding(horizontal = Floating.Side).padding(bottom = Floating.Gap),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) { SummaryBottom(m, host.go, onlyMap) { onlyMap = false } }
                Spacer(Modifier.height(host.bottom))
            }
        } else StatsList(m, stats, host, statsList, identity, segmented)
    }
    if (map.picked.isNotEmpty()) SchoolsHereSheet(m, map.picked, host.go) { map.picked = emptyList() }
}

@Composable
private fun ColumnScope.SummaryBottom(m: ProfilePageModel, go: (Destination) -> Unit, onlyMap: Boolean, onBack: () -> Unit) {
    val schools = m.journal.climbed.size
    val ascents = m.journal.done.size
    when {
        m.person.locked -> LockedCard(m.person.blocked)
        onlyMap -> FloatingMiniBar(
            pluralStringResource(if (m.person.own) R.plurals.pf_map_own else R.plurals.pf_map_other, schools, schools),
            pluralStringResource(R.plurals.pf_ascents_rock_count, ascents, ascents), CumbreIcons.ChevronUp, onBack
        )
        else -> ProfileSummaryCards(m, go)
    }
}

/** Ver solo el mapa, encuadrar todas y, si se ha acercado, volver a verlas todas. */
@Composable
private fun MapButtons(m: ProfilePageModel, map: ProfileMapState, onlyMap: Boolean, onExpand: () -> Unit) = Box(Modifier.fillMaxSize().padding(vertical = Floating.Gap, horizontal = 10.dp)) {
    if (map.zoomedIn) Box(Modifier.align(Alignment.TopStart)) {
        FloatingPill(stringResource(R.string.pf_all_schools), { map.showAll(m.journal.climbed) }, leading = CumbreIcons.ChevronLeft)
    }
    FloatingMapControls(
        listOf(
            MapControl(if (onlyMap) CumbreIcons.Shrink else CumbreIcons.Expand, stringResource(if (onlyMap) R.string.pf_show_cards else R.string.pf_only_map), onExpand),
            MapControl(CumbreIcons.Viewfinder, stringResource(R.string.pf_fit_all), { map.showAll(m.journal.climbed) })
        ), Modifier.align(Alignment.TopEnd)
    )
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun StatsList(
    m: ProfilePageModel, stats: ProfileStatsUi, host: ProfilePageHost, list: LazyListState, identity: @Composable () -> Unit, segmented: @Composable () -> Unit
) {
    var refreshing by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(top = host.top + 6.dp)) {
        Box(Modifier.padding(horizontal = Floating.Side)) { host.bar() }
        PullToRefreshBox(refreshing, { scope.launch { refreshing = true; try { host.refresh() } finally { refreshing = false } } }, Modifier.weight(1f)) {
            LazyColumn(
                Modifier.fillMaxSize(), list,
                contentPadding = PaddingValues(start = Floating.Side, end = Floating.Side, top = Floating.Gap, bottom = host.bottom + Floating.Gap)
            ) {
                item(key = "identity") { Box(Modifier.padding(bottom = Floating.Gap)) { identity() } }
                stickyHeader(key = "tabs") { Box(Modifier.padding(bottom = MAP_GAP)) { segmented() } }
                statsPanel(m, stats, host.go)
            }
        }
    }
}
