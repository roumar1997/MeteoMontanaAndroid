package com.meteomontana.android.ui.screens.meetups

import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.firebase.auth.FirebaseAuth
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Meetup
import com.meteomontana.android.domain.model.MeetupGearStatus
import com.meteomontana.android.domain.usecase.meetups.MeetupListFilter
import com.meteomontana.android.domain.usecase.meetups.MeetupListing
import com.meteomontana.android.domain.usecase.meetups.MeetupPlace
import com.meteomontana.android.domain.usecase.meetups.MeetupPlaceKind
import com.meteomontana.android.domain.usecase.meetups.MeetupSpot
import com.meteomontana.android.domain.util.GeoSpot
import com.meteomontana.android.ui.components.OnTabReselect
import com.meteomontana.android.ui.components.PinKey
import com.meteomontana.android.ui.components.SchoolsPinPainter
import com.meteomontana.android.ui.components.TrayCountPill
import com.meteomontana.android.ui.components.TrayMapControls
import com.meteomontana.android.ui.components.floating.FloatingMiniBar
import com.meteomontana.android.ui.components.floating.FloatingRoundButton
import com.meteomontana.android.ui.components.floating.FloatingSegment
import com.meteomontana.android.ui.components.floating.FloatingSegmented
import com.meteomontana.android.ui.components.floating.MapTrayScaffold
import com.meteomontana.android.ui.components.floating.rememberMapTrayState
import com.meteomontana.android.ui.components.pinmap.MapPin
import com.meteomontana.android.ui.components.pinmap.PinMap
import com.meteomontana.android.ui.components.pinmap.PinMapPadding
import com.meteomontana.android.ui.components.pinmap.rememberPinMapState
import com.meteomontana.android.ui.components.rainBlue
import com.meteomontana.android.ui.components.rememberIsOnline
import com.meteomontana.android.ui.components.trayCount
import com.meteomontana.android.ui.guide.guideTarget
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.meetups.formatWeekday
import com.meteomontana.android.ui.screens.schools.explore.PinCard
import com.meteomontana.android.ui.screens.schools.explore.PinCardAction
import com.meteomontana.android.ui.screens.schools.explore.PinCardIcon
import com.meteomontana.android.ui.screens.schools.explore.PinCardText
import com.meteomontana.android.ui.screens.schools.explore.rememberLocationAccess
import com.meteomontana.android.ui.screens.schools.explore.trayFrame
import com.meteomontana.android.ui.screens.schools.explore.trayItem
import kotlinx.coroutines.launch

/** A dónde lleva cada toque de Quedadas. */
data class MeetupsActions(
    val onOpen: (String) -> Unit,
    val onCreate: () -> Unit,
    val onAlert: () -> Unit,
    val onEditProfile: () -> Unit
)

/** Quedadas: el mapa detrás, un punto por sitio y una tarjeta por quedada. */
@Composable
fun MeetupsScreen(actions: MeetupsActions, visible: Boolean = true, viewModel: MeetupsViewModel = hiltViewModel()) {
    val state by viewModel.listState.collectAsStateWithLifecycle()
    val alert by viewModel.alertState.collectAsStateWithLifecycle()
    val lat by viewModel.userLat.collectAsStateWithLifecycle()
    val lon by viewModel.userLon.collectAsStateWithLifecycle()
    val online = rememberIsOnline()
    val access = rememberLocationAccess(viewModel::refreshLocation)
    var kind by rememberSaveable { mutableStateOf(MeetupPlaceKind.ALL) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var filtersOpen by rememberSaveable { mutableStateOf(false) }

    // Los avisos, crear y la ficha usan otro ViewModel: al volver, la campana y la lista tienen que decir la verdad.
    // También al volver a la app: han podido pasar días y cambiar el perfil.
    LifecycleResumeEffect(visible) {
        if (visible) { viewModel.dropPastDays(); viewModel.loadAlertState(); viewModel.refreshQuietly(); viewModel.refreshMe() }
        onPauseOrDispose {}
    }
    LaunchedEffect(online) { if (online && state.error != null && state.meetups.isEmpty()) viewModel.loadMeetups() }

    val me = lat?.let { a -> lon?.let { b -> MeetupSpot(a, b) } }
    val listing = remember(state.meetups) { MeetupListing(viewModel.gymCoords().mapValues { (_, c) -> MeetupSpot(c.first, c.second) }) }
    val shown = remember(state.meetups, state.filterPrivacy, state.maxDistanceKm, state.filterDays, state.filterDiscipline, kind, me) {
        listing.visible(state.meetups, MeetupListFilter(kind, state.filterPrivacy, state.maxDistanceKm, state.filterDays, state.filterDiscipline), me)
    }
    LaunchedEffect(shown) {
        viewModel.loadAllDayScores(shown.map { it.schoolId }.filter { it.isNotBlank() }.distinct(), shown.flatMap { it.days }.distinct())
    }
    MeetupsTray(
        MeetupsTrayUi(state, shown, listing, me, kind, selected, alert?.enabled == true, online), actions, viewModel, visible,
        onKind = { kind = it; selected = null }, onSelect = { selected = it }, onFilters = { filtersOpen = true }, onRequestLocation = access::request
    )
    if (filtersOpen) MeetupsFilterSheet(viewModel, state, shown.size, actions.onEditProfile) { filtersOpen = false }
}

/** Todo lo que pinta la bandeja. */
private class MeetupsTrayUi(
    val state: MeetupsUiState, val shown: List<Meetup>, val listing: MeetupListing, val me: MeetupSpot?, val kind: MeetupPlaceKind,
    val selected: String?, val alertOn: Boolean, val online: Boolean
)

@Composable
private fun MeetupsTray(
    ui: MeetupsTrayUi, actions: MeetupsActions, viewModel: MeetupsViewModel, visible: Boolean,
    onKind: (MeetupPlaceKind) -> Unit, onSelect: (String?) -> Unit, onFilters: () -> Unit, onRequestLocation: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val tray = rememberMapTrayState()
    val map = rememberPinMapState()
    val context = LocalContext.current
    val painter = remember(context) { SchoolsPinPainter(context) }
    val revealGap = with(LocalDensity.current) { 14.dp.roundToPx() }
    val scores by viewModel.dayScores.collectAsStateWithLifecycle()
    val myGear by viewModel.myMochila.collectAsStateWithLifecycle()
    val myUid = remember { FirebaseAuth.getInstance().currentUser?.uid.orEmpty() }
    val places = remember(ui.shown) { ui.listing.places(ui.shown) }
    val pins = remember(places, ui.selected) { places.map { it.pin(it.id == ui.selected) } }
    val frame = remember(places, ui.me) { trayFrame(places.map { GeoSpot(it.spot.lat, it.spot.lon) }, ui.me?.lat, ui.me?.lon) }
    val nothing = ui.state.meetups.isEmpty()
    val count = trayCount(ui.state.isLoading && nothing, ui.state.error != null && nothing) {
        if (ui.shown.isEmpty()) stringResource(R.string.fl_meetups_none) else pluralStringResource(R.plurals.fl_meetups, ui.shown.size, ui.shown.size)
    }
    BackHandler(enabled = visible && tray.mapOnly) { tray.mapOnly = false }
    BackHandler(enabled = visible && ui.selected != null) { onSelect(null) }
    LaunchedEffect(ui.selected == null) { if (ui.selected == null) map.leave() }
    OnTabReselect { tray.mapOnly = false; map.home(); tray.list.animateScrollToItem(0) }

    MapTrayScaffold(
        state = tray, isRefreshing = ui.state.isLoading && ui.state.meetups.isNotEmpty(), onRefresh = { viewModel.loadMeetups() },
        map = { insets ->
            PinMap(
                pins, painter, map, modifier = Modifier.fillMaxSize(), userLat = ui.me?.lat, userLon = ui.me?.lon,
                onSelect = { id -> onSelect(id); pins.find { it.id == id }?.let { map.visit(it.lat, it.lon) } }, onTapEmpty = { onSelect(null) },
                frame = frame.takeIf { tray.measured }, frameKey = "${ui.me != null}|${places.map { it.id }.sorted()}",
                padding = PinMapPadding(insets.top, insets.bottom, sides = PinMapPadding.BESIDE_BUTTONS)
            )
        },
        mapControls = { collapsed -> TrayMapControls(tray, map, ui.me?.lat, ui.me?.lon, collapsed, onRequestLocation) },
        header = { MeetupsHeader(ui.shown.size, ui.alertOn, actions, onRefresh = { viewModel.loadMeetups() }) },
        controls = { KindRow(ui.kind, ui.state.activeFilters, onKind, onFilters) },
        card = places.find { it.id == ui.selected }?.let { p ->
            {
                MeetupPinCard(p, actions.onOpen, onClose = { onSelect(null) }) {
                    // La píldora del contador es el primer elemento de la lista.
                    scope.launch { tray.reveal(1 + ui.shown.indexOfFirst { ui.listing.placeId(it) == p.id }, gapPx = revealGap) }
                }
            }
        },
        miniBar = { FloatingMiniBar(count, nextMeetup(ui.shown), CumbreIcons.ChevronUp, { tray.mapOnly = false }) }
    ) {
        item(key = "count-pill", contentType = "pill") { TrayCountPill(count, tray, map) }
        if (ui.shown.isEmpty()) meetupsPlaceholder(
            ui.state, ui.online, filtered = ui.state.activeFilters > 0 || ui.kind != MeetupPlaceKind.ALL, onRetry = { viewModel.loadMeetups() },
            onClear = { onKind(MeetupPlaceKind.ALL); viewModel.clearFilters() }, onCreate = actions.onCreate
        )
        else ui.shown.forEach { m ->
            trayItem(m.id, "meetup") {
                MeetupCard(
                    MeetupGearStatus.withMochilas(m, mapOf(myUid to myGear)), ui.listing.distanceKm(m, ui.me),
                    highlighted = ui.listing.placeId(m) == ui.selected, score = { day -> scores["${m.schoolId}_$day"] }
                ) { actions.onOpen(m.id) }
            }
        }
    }
}

private fun MeetupPlace.pin(selected: Boolean) = MapPin(
    id, spot.lat, spot.lon, PinKey.meetups(meetups.size, isGym, selected), order = if (selected) 1 else 0
)

/** El sitio tocado en el mapa: cuántas quedadas hay y la próxima. Con una se abre; con varias se va a la primera de la lista. */
@Composable
private fun MeetupPinCard(place: MeetupPlace, onOpen: (String) -> Unit, onClose: () -> Unit, onList: () -> Unit) {
    val first = place.meetups.minBy { it.days.minOrNull() ?: it.lastDay }
    val only = place.meetups.singleOrNull()
    PinCard(
        PinCardText(
            first.placeName ?: first.schoolName ?: first.name,
            pluralStringResource(R.plurals.fl_meetups, place.meetups.size, place.meetups.size) + " · " + formatWeekday(first.days.minOrNull() ?: first.lastDay)
        ),
        place.spot.lat to place.spot.lon,
        if (only != null) PinCardAction(stringResource(R.string.tc_open_meetup)) { onOpen(only.id) } else PinCardAction(stringResource(R.string.tc_in_list), onList),
        onClose
    ) { PinCardIcon(if (place.isGym) R.drawable.ic_gym else R.drawable.ic_groups, if (place.isGym) rainBlue() else MaterialTheme.colorScheme.primary) }
}

/** «La próxima: Zarzalejo, Jue 24». */
@Composable
private fun nextMeetup(shown: List<Meetup>): String {
    val next = shown.minByOrNull { it.days.minOrNull() ?: it.lastDay } ?: return stringResource(R.string.meetups_screen_v2_crea_una_para_quedar_a)
    return stringResource(R.string.fl_meetups_next, next.placeName ?: next.schoolName ?: next.name, formatWeekday(next.days.minOrNull() ?: next.lastDay))
}

@Composable
private fun KindRow(kind: MeetupPlaceKind, filters: Int, onKind: (MeetupPlaceKind) -> Unit, onFilters: () -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FloatingSegmented(
            listOf(
                FloatingSegment(MeetupPlaceKind.ALL, stringResource(R.string.meetups_place_all)),
                FloatingSegment(MeetupPlaceKind.ROCK, stringResource(R.string.meetups_place_rock)),
                FloatingSegment(MeetupPlaceKind.GYM, stringResource(R.string.meetups_place_gym))
            ),
            kind, onKind, Modifier.weight(1f)
        )
        FloatingRoundButton(CumbreIcons.Sliders, stringResource(R.string.fl_filters), onFilters, Modifier.guideTarget("meetups.filters"), count = filters)
    }
