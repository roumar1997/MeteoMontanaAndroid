package com.meteomontana.android.ui.screens.schools

import com.meteomontana.android.domain.util.NextHour
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.saveable.listSaver
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.PermissionsGate
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.ui.components.LocalFeatureFlags
import com.meteomontana.android.ui.components.floating.rememberMapTrayState
import com.meteomontana.android.ui.components.pinmap.rememberPinMapState
import com.meteomontana.android.ui.components.rememberKeyboardDismisser
import com.meteomontana.android.ui.guide.GuideController
import com.meteomontana.android.ui.guide.LocalGuideController
import com.meteomontana.android.ui.guide.SharedGuidePrefs
import com.meteomontana.android.ui.onboarding.OnboardingOverlay
import com.meteomontana.android.ui.onboarding.UsernameGate
import com.meteomontana.android.ui.onboarding.isOnboardingDone
import com.meteomontana.android.ui.onboarding.markOnboardingDone
import com.meteomontana.android.ui.screens.gyms.GymReportSheet
import com.meteomontana.android.ui.screens.gyms.GymsViewModel
import com.meteomontana.android.ui.screens.gyms.NewGymSheet
import com.meteomontana.android.ui.screens.gyms.SchoolsLayer
import com.meteomontana.android.ui.screens.gyms.gymActiveFilterCount
import com.meteomontana.android.ui.screens.schools.explore.DaysState
import com.meteomontana.android.ui.screens.schools.explore.FilterFocus
import com.meteomontana.android.ui.screens.schools.explore.GymsFilterSheet
import com.meteomontana.android.ui.screens.schools.explore.LinesFilterSheet
import com.meteomontana.android.ui.screens.schools.explore.LinesOpenState
import com.meteomontana.android.ui.screens.schools.explore.LocationAccess
import com.meteomontana.android.ui.screens.schools.explore.PinActions
import com.meteomontana.android.ui.screens.schools.explore.SchoolsFilterSheet
import com.meteomontana.android.ui.screens.schools.explore.SchoolsFloatingHeader
import com.meteomontana.android.ui.screens.schools.explore.SchoolsHeaderActions
import com.meteomontana.android.ui.screens.schools.explore.SchoolsTab
import com.meteomontana.android.ui.screens.schools.explore.SchoolsTabActions
import com.meteomontana.android.ui.screens.schools.explore.SchoolsTray
import com.meteomontana.android.ui.screens.schools.explore.SearchRowState
import com.meteomontana.android.ui.screens.schools.explore.hasPreciseLocation
import com.meteomontana.android.ui.screens.schools.explore.rememberGymsTab
import com.meteomontana.android.ui.screens.schools.explore.rememberLinesTab
import com.meteomontana.android.ui.screens.schools.explore.rememberLocationAccess
import com.meteomontana.android.ui.screens.schools.explore.rememberSchoolsTab
import com.meteomontana.android.util.CalendarLabels
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val MADRID_LAT = 40.4168
private const val MADRID_LON = -3.7038

/**
 * Pestaña Escuelas: el mapa detrás y, flotando encima, «Escuelas», «Vías y bloques» y «Rocódromos». Esta función solo une
 * las piezas de `explore/`: permisos y bienvenida, qué pestaña hay puesta y qué hoja está abierta.
 */
@Composable
fun SchoolListScreen(
    /** Sube cada vez que se toca la pestaña estando ya en ella: vuelve arriba del todo. */
    volverArribaSignal: Int = 0,
    onSchoolClick: (String) -> Unit,
    onSubmitSchool: () -> Unit = {},
    onSearchUsers: () -> Unit = {},
    onNotifications: () -> Unit = {},
    onChats: () -> Unit = {},
    onCompare: (List<String>) -> Unit = {},
    /** Avisa de si se enseña la bienvenida, que tapa la barra de pestañas y la burbuja. */
    onOnboardingActive: (Boolean) -> Unit = {},
    onGymClick: (Long) -> Unit = {},
    /** Es lo que se está viendo: ni otra pestaña ni algo abierto encima. */
    visible: Boolean = true,
    /** Una vía o bloque concreto: abre su escuela en él. */
    onViaHit: (schoolId: String, viaId: String?, viaName: String?) -> Unit = { s, _, _ -> onSchoolClick(s) },
    viewModel: SchoolListViewModel = hiltViewModel(),
    explore: ExploreLinesViewModel = hiltViewModel(),
    gyms: GymsViewModel = hiltViewModel()
) {
    val access = rememberLocationAccess(viewModel::onLocationGranted)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshUnread(); viewModel.refreshStaleScores() }
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { delay(NextHour.waitMillis()); viewModel.refreshStaleScores() } }
    }
    // Los avisos y las fichas se abren en una capa encima: al cerrarla no hay ON_RESUME.
    LaunchedEffect(visible) { if (visible) { viewModel.refreshFavorites(); viewModel.refreshUnread() } }
    if (!welcomeDone(viewModel, access, onOnboardingActive)) return

    val closeKeyboard = rememberKeyboardDismisser()
    val gymsOn = LocalFeatureFlags.current.isGymsEnabled
    val layer by gyms.layer.collectAsStateWithLifecycle()
    val exploreTab by explore.tab.collectAsStateWithLifecycle()
    val tab = when {
        gymsOn && layer != SchoolsLayer.ROCK -> SchoolsTab.GYMS
        exploreTab == ExploreTab.Blocks -> SchoolsTab.LINES
        else -> SchoolsTab.SCHOOLS
    }
    val scope = rememberCoroutineScope()
    val tray = rememberMapTrayState()
    val map = rememberPinMapState()
    val openLines = remember { LinesOpenState() }
    var selected by rememberSaveable(tab) { mutableStateOf<String?>(null) }
    var sheet by rememberSaveable(stateSaver = SheetSaver) { mutableStateOf<Sheet?>(null) }
    val location by viewModel.userLocation.collectAsStateWithLifecycle()
    val refreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val gymsState by gyms.state.collectAsStateWithLifecycle()
    val unread by viewModel.unreadCount.collectAsStateWithLifecycle()
    val chatUnread by viewModel.chatUnread.collectAsStateWithLifecycle()
    val comparing by viewModel.compareSelection.collectAsStateWithLifecycle()

    LinkExploreToFilters(viewModel, explore)
    LaunchedEffect(volverArribaSignal) { if (volverArribaSignal > 0) { tray.mapOnly = false; map.home(); tray.list.animateScrollToItem(0) } }
    BackHandler(enabled = visible && tray.mapOnly) { tray.mapOnly = false }
    BackHandler(enabled = visible && selected != null) { selected = null }

    // Con el mapa delante; se guarda en la hoja para que recrear la app no lleve el muro a otro sitio.
    val newWall = { sheet = Sheet.NewWall(map.center?.first ?: location?.lat ?: MADRID_LAT, map.center?.second ?: location?.lon ?: MADRID_LON) }
    val setTab: (SchoolsTab) -> Unit = { next ->
        if (next != tab) {
            closeKeyboard()
            viewModel.setQuery(""); explore.setQuery(""); gyms.setQuery("")
            gyms.setLayer(if (next == SchoolsTab.GYMS) SchoolsLayer.ROCODROMOS else SchoolsLayer.ROCK)
            explore.setTab(if (next == SchoolsTab.LINES) ExploreTab.Blocks else ExploreTab.Schools)
            scope.launch { tray.list.scrollToItem(0) }
        }
    }
    // La ficha se abre encima de esta pantalla: sin cerrar el teclado, se quedaría sobre ella.
    val actions = SchoolsTabActions(
        openSchool = { closeKeyboard(); onSchoolClick(it) },
        openLine = { school, line, name -> closeKeyboard(); onViaHit(school, line, name) },
        showGyms = if (gymsOn) ({ setTab(SchoolsTab.GYMS) }) else null,
        requestLocation = access::request,
        pin = PinActions(close = { selected = null }, fix = { sheet = Sheet.Contribute })
    )
    val content = when (tab) {
        SchoolsTab.SCHOOLS -> rememberSchoolsTab(viewModel, selected, access.granted, actions)
        SchoolsTab.LINES -> rememberLinesTab(viewModel, explore, selected, access.granted, openLines, actions) { sheet = Sheet.Filters(it) }
        SchoolsTab.GYMS -> rememberGymsTab(
            gyms, location?.lat, location?.lon, selected, access.granted, access::request,
            onOpenGym = { closeKeyboard(); onGymClick(it) }, onAddWall = newWall,
            pin = PinActions(close = { selected = null }) { gymsState.items.find { it.gym.id.toString() == selected }?.let { sheet = Sheet.FixGym(it.gym.id) } }
        )
    }
    Box(Modifier.fillMaxSize()) {
        SchoolsTray(
            tab = tab, content = content, tray = tray, map = map, location = location,
            search = rememberSearchRow(tab, viewModel, explore, gyms) { sheet = Sheet.Filters(null) },
            gymsEnabled = gymsOn, refreshing = refreshing || (tab == SchoolsTab.GYMS && gymsState.loading && gymsState.all.isNotEmpty()),
            onRefresh = {
                if (tab == SchoolsTab.GYMS) gyms.refresh() else viewModel.refresh()
                if (tab == SchoolsTab.LINES) explore.retry()
            },
            onTab = setTab, onPin = { selected = it },
            onRequestLocation = access::request,
            header = {
                SchoolsFloatingHeader(SchoolsHeaderActions(onSearchUsers, onChats, onNotifications) { sheet = Sheet.Contribute }, unread, chatUnread, tab)
            },
            overlay = {
                if (comparing.isNotEmpty() && tab == SchoolsTab.SCHOOLS) CompareBar(comparing, viewModel::clearCompare, onCompare, Modifier.align(Alignment.BottomCenter))
            }
        )
    }
    when (val s = sheet) {
        null -> Unit
        is Sheet.Filters -> when (tab) {
            SchoolsTab.SCHOOLS -> SchoolsFilterSheet(viewModel, schoolFilterCount(viewModel, explore, tab)) { sheet = null }
            SchoolsTab.LINES -> LinesFilterSheet(viewModel, explore, schoolFilterCount(viewModel, explore, tab), s.focus) { sheet = null }
            SchoolsTab.GYMS -> GymsFilterSheet(gyms) { sheet = null }
        }
        Sheet.Contribute -> AportarSheet(
            onDismiss = { sheet = null }, onPiedra = { sheet = Sheet.StonePhoto }, onEscuela = { sheet = null; onSubmitSchool() },
            onMuro = newWall.takeIf { gymsOn }
        )
        Sheet.StonePhoto -> SubmitBlockPhotoFlow(
            // El catálogo entero: la escuela de la foto puede estar fuera del filtro.
            schools = catalog(viewModel), near = location, seedStore = viewModel.photoSeed,
            onOpenSchool = { id -> sheet = null; onSchoolClick(id) }, onDismiss = { sheet = null }
        )
        is Sheet.FixGym -> gymsState.all.firstOrNull { it.id == s.id }?.let { GymReportSheet(it, onDismiss = { sheet = null }) }
        is Sheet.NewWall -> NewGymSheet(s.lat, s.lon, onDismiss = { sheet = null })
    }
}

/** La hoja abierta encima de la pantalla: como mucho una. */
private sealed interface Sheet {
    data class Filters(val focus: FilterFocus?) : Sheet
    data object Contribute : Sheet
    data object StonePhoto : Sheet
    data class NewWall(val lat: Double, val lon: Double) : Sheet
    data class FixGym(val id: Long) : Sheet
}

/** Las hojas con las que se sale a la cámara o a la galería se vuelven a abrir si Android cierra la app; los filtros, no hace falta. */
private val SheetSaver = listSaver<Sheet?, Any>(
    save = { s ->
        when (s) {
            null, is Sheet.Filters, Sheet.Contribute -> emptyList()
            Sheet.StonePhoto -> listOf("stone")
            is Sheet.NewWall -> listOf("wall", s.lat, s.lon)
            is Sheet.FixGym -> listOf("gym", s.id)
        }
    },
    restore = { v ->
        when (v.firstOrNull()) {
            "stone" -> Sheet.StonePhoto
            "wall" -> Sheet.NewWall(v[1] as Double, v[2] as Double)
            "gym" -> Sheet.FixGym(v[1] as Long)
            else -> null
        }
    }
)

/** Todas las escuelas, al día según van llegando. */
@Composable
private fun catalog(viewModel: SchoolListViewModel): List<School> {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    return remember(state) { viewModel.catalogoCompleto() }
}

/** «Vías y bloques» comparte con Escuelas los filtros comunes, la ubicación y la nota de cada escuela. */
@Composable
private fun LinkExploreToFilters(viewModel: SchoolListViewModel, explore: ExploreLinesViewModel) {
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val location by viewModel.userLocation.collectAsStateWithLifecycle()
    val scores by viewModel.scores.collectAsStateWithLifecycle()
    val ranges by viewModel.rangeScores.collectAsStateWithLifecycle()
    val days by viewModel.selectedDays.collectAsStateWithLifecycle()
    val reachKm by viewModel.reachKm.collectAsStateWithLifecycle()
    LaunchedEffect(filters.style, filters.rockTypes, reachKm, location, scores, ranges, days) {
        explore.setContext(ExploreContext(
            style = filters.style, rockTypes = filters.rockTypes, maxDistanceKm = reachKm,
            lat = location?.lat ?: MADRID_LAT, lon = location?.lon ?: MADRID_LON,
            scoreBySchool = if (days.isNotEmpty()) ranges.mapValues { it.value.combinedScore ?: -1 } else scores.mapValues { it.value.todayScore ?: -1 }
        ))
    }
}

@Composable
private fun schoolFilterCount(viewModel: SchoolListViewModel, explore: ExploreLinesViewModel, tab: SchoolsTab): Int {
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val grades by explore.grades.collectAsStateWithLifecycle()
    val orientations by explore.orientations.collectAsStateWithLifecycle()
    val sort by explore.sortBy.collectAsStateWithLifecycle()
    val height by explore.height.collectAsStateWithLifecycle()
    val video by explore.withVideo.collectAsStateWithLifecycle()
    return activeFilterCount(filters, if (tab == SchoolsTab.LINES) ExploreTab.Blocks else ExploreTab.Schools, grades.active, orientations, sort, height, video)
}

@Composable
private fun rememberSearchRow(
    tab: SchoolsTab, viewModel: SchoolListViewModel, explore: ExploreLinesViewModel, gyms: GymsViewModel, onFilters: () -> Unit
): SearchRowState {
    var daysOpen by rememberSaveable { mutableStateOf(false) }
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val days by viewModel.selectedDays.collectAsStateWithLifecycle()
    val linesQuery by explore.query.collectAsStateWithLifecycle()
    val sort by explore.sortBy.collectAsStateWithLifecycle()
    val gymsState by gyms.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val letters = remember { CalendarLabels.daysShortMonFirst().map { it.uppercase() } }
    val dayState = DaysState(
        label = dayRangeLabel(days, letters, stringResource(R.string.w_today_caps)) { n -> context.getString(R.string.schools_n_days, n) },
        open = daysOpen, selected = days, onOpen = { daysOpen = !daysOpen }, onToggle = viewModel::toggleDay,
        onToday = viewModel::clearDays
    )
    val count = schoolFilterCount(viewModel, explore, tab)
    return when (tab) {
        SchoolsTab.SCHOOLS -> SearchRowState(
            filters.query, viewModel::setQuery, R.string.fl_search_schools, count, onFilters,
            favorites = filters.onlyFavorites to { viewModel.setOnlyFavorites(!filters.onlyFavorites) }, days = dayState
        )
        // El día solo cambia algo si se ordena por nota.
        SchoolsTab.LINES -> SearchRowState(
            linesQuery, explore::setQuery, R.string.fl_search_lines, count, onFilters, days = dayState.takeIf { sort == ExploreSortBy.BestConditions || days.isNotEmpty() }
        )
        SchoolsTab.GYMS -> SearchRowState(
            gymsState.filters.query, gyms::setQuery, R.string.fl_search_gyms, gymActiveFilterCount(gymsState.filters), onFilters,
            favorites = gymsState.filters.onlyFavorites to gyms::toggleFavorites, favoritesLabel = R.string.gym_favs_chip_desc
        )
    }
}

/**
 * Bienvenida, permisos, nombre de usuario y la guía de la primera vez. Devuelve false mientras se enseña la bienvenida.
 * En la primera apertura la ubicación se pide al FINAL de la bienvenida, cuando ya se ha explicado para qué sirve.
 */
@Composable
private fun welcomeDone(viewModel: SchoolListViewModel, access: LocationAccess, onActive: (Boolean) -> Unit): Boolean {
    val context: Context = LocalContext.current
    var welcome by remember { mutableStateOf(!isOnboardingDone(context)) }
    LaunchedEffect(Unit) {
        if (welcome) return@LaunchedEffect
        // Android enseña los permisos de uno en uno: se espera al de notificaciones. Con solo la aproximada se vuelve a
        // pedir, para que el sistema ofrezca la precisa.
        PermissionsGate.open.first { it }
        if (context.hasPreciseLocation()) viewModel.onLocationGranted() else access.ask()
    }
    LaunchedEffect(welcome) { onActive(welcome) }
    if (welcome) {
        OnboardingOverlay(onFinish = { markOnboardingDone(context); welcome = false; access.ask() })
        return false
    }
    UsernameGate()
    val guides = LocalGuideController.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val loaded = (state as? SchoolListUiState.Success)?.schools?.isNotEmpty() == true
    LaunchedEffect(loaded) {
        val prefs = SharedGuidePrefs(context)
        if (!loaded || !prefs.bool(GuideController.KEY_PENDING_SCHOOLS, false)) return@LaunchedEffect
        prefs.setBool(GuideController.KEY_PENDING_SCHOOLS, false)
        if (!guides.enabled) return@LaunchedEffect
        delay(1200)
        guides.start("schools")
    }
    return true
}
