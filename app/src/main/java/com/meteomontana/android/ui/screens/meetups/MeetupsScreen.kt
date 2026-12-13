package com.meteomontana.android.ui.screens.meetups

import com.meteomontana.android.ui.components.SkeletonList
import com.meteomontana.android.ui.components.SkeletonCard
import com.meteomontana.android.util.CalendarLabels
import com.meteomontana.android.util.AppText
import androidx.compose.animation.AnimatedVisibility
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import com.meteomontana.android.ui.guide.guideTarget
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Meetup
import com.meteomontana.android.domain.util.Geo
import com.meteomontana.android.ui.theme.EyebrowTextStyle
import com.meteomontana.android.ui.theme.Spacing

@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun MeetupsScreen(
    onMeetupClick: (String) -> Unit = {},
    onOpenChat: (String) -> Unit = {},
    onCreateMeetup: () -> Unit = {},
    onOpenAlert: () -> Unit = {},
    visible: Boolean = true,
    /** Con los filtros abiertos se esconden la barra de pestañas y la burbuja del asistente. */
    onFiltersOpen: (Boolean) -> Unit = {},
    viewModel: MeetupsViewModel = hiltViewModel()
) {
    val state by viewModel.listState.collectAsStateWithLifecycle()
    val alertState by viewModel.alertState.collectAsStateWithLifecycle()
    val schoolResults by viewModel.schoolResults.collectAsStateWithLifecycle()
    val myGender by viewModel.myGender.collectAsStateWithLifecycle()
    val myMochila by viewModel.myMochila.collectAsStateWithLifecycle()
    val myUidForGear = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
    val dayScores by viewModel.dayScores.collectAsStateWithLifecycle()
    val uLat by viewModel.userLat.collectAsStateWithLifecycle()
    val uLon by viewModel.userLon.collectAsStateWithLifecycle()
    var showSchoolFilter by remember { mutableStateOf(false) }
    var showWomenGateDialog by remember { mutableStateOf(false) }
    var mapExpanded by remember { mutableStateOf(true) }
    var placeFilter by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(PlaceFilter.ALL) }
    val gymCoords = remember { viewModel.gymCoords() }
    fun coordsOf(m: Meetup): Pair<Double, Double>? =
        if (m.schoolLat != null && m.schoolLon != null) m.schoolLat!! to m.schoolLon!! else m.gymId?.let { gymCoords[it] }
    var filtersOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = filtersOpen && visible) { filtersOpen = false }
    LaunchedEffect(filtersOpen, visible) { onFiltersOpen(filtersOpen && visible) }
    val screenHeightDp = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp

    // Recarga el estado de la alerta cada vez que la pestaña se hace VISIBLE sin
    // overlay encima (p.ej. al CERRAR la hoja de configurar alerta, que usa otro
    // VM instance) → el icono refleja siempre el estado real (activa/desactivada).
    // Antes se quedaba con el de la primera carga (gris activa / activa desactivada).
    LaunchedEffect(visible) { if (visible) viewModel.loadAlertState() }

    // Sin conexión no es un fallo: se dice claro y, al volver la cobertura, la lista se carga sola.
    val online = com.meteomontana.android.ui.components.rememberIsOnline()
    LaunchedEffect(online) { if (online && state.error != null && state.meetups.isEmpty()) viewModel.loadMeetups() }

    // Filtros aplicados localmente (recomputa cuando llega la ubicación)
    val displayedMeetups = remember(placeFilter, gymCoords, state.meetups, state.filterPrivacy, state.maxDistanceKm, state.filterDays, state.filterDiscipline, uLat, uLon) {
        var list = when (placeFilter) {
            PlaceFilter.ALL -> state.meetups
            PlaceFilter.ROCK -> state.meetups.filter { !it.isGymMeetup }
            PlaceFilter.GYM -> state.meetups.filter { it.isGymMeetup }
        }
        if (state.filterPrivacy != null) list = list.filter { it.privacy == state.filterPrivacy }
        val maxKm = state.maxDistanceKm
        val myLat = uLat
        val myLon = uLon
        if (maxKm != null && myLat != null && myLon != null) {
            list = list.filter { m ->
                val (sLat, sLon) = coordsOf(m) ?: return@filter true
                Geo.haversineKm(myLat, myLon, sLat, sLon) <= maxKm
            }
        }
        if (state.filterDays.isNotEmpty()) list = list.filter { meetup ->
            meetup.days.any { it in state.filterDays }
        }
        val disc = state.filterDiscipline
        if (disc != null) list = list.filter {
            it.discipline == disc || it.discipline == "BOTH" || it.discipline == null
        }
        list
    }

    // Distancia para mostrar en cada card (calculada con la ubicación observada)
    fun distanceFor(meetup: Meetup): Double? {
        val lat = uLat ?: return null
        val lon = uLon ?: return null
        val (sLat, sLon) = coordsOf(meetup) ?: return null
        return Geo.haversineKm(lat, lon, sLat, sLon)
    }

    // Cargar scores de todas las escuelas visibles para los días que aparecen
    LaunchedEffect(displayedMeetups) {
        val schoolIds = displayedMeetups.map { it.schoolId }.filter { it.isNotBlank() }.distinct()
        val allDays = displayedMeetups.flatMap { it.days }.distinct()
        if (schoolIds.isNotEmpty() && allDays.isNotEmpty()) {
            viewModel.loadAllDayScores(schoolIds, allDays)
        }
    }

    // Contar filtros activos
    val activeFilterCount = listOfNotNull(
        state.filterPrivacy, state.filterRelation, state.filterSchoolName,
        state.maxDistanceKm?.toString(), state.filterDiscipline
    ).size + state.filterDays.size

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        // ── Header (fijo) ──
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.meetups_title).uppercase(), style = EyebrowTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                // Solo cuántas hay, y solo si hay: sin el "Quedar a escalar" de relleno cuando está vacío, que
                // repetía lo que ya dice el título (Álvaro, 2026-10-14; igual que en iOS).
                if (displayedMeetups.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.meetups_active_count, displayedMeetups.size),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            // Ayuda fuera de la cápsula de iconos (la píldora con palabra no cabe dentro).
            com.meteomontana.android.ui.components.HelpButton(topicKey = "meetups")
            // Agrupados en una píldora, como el resto de cabeceras de la app
            // (CumbrePillGroup) — se quedaron sueltos aquí, era el único sitio
            // que aún se veía "antiguo" (Rodrigo, con captura, 2026-08-21).
            com.meteomontana.android.ui.components.CumbrePillGroup {
                IconButton(onClick = { viewModel.loadMeetups() }) {
                    Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.meetups_screen_v2_recargar))
                }
                val alertEnabled = alertState?.enabled == true
                IconButton(onClick = onOpenAlert, modifier = Modifier.guideTarget("meetups.alert")) {
                    Icon(
                        if (alertEnabled) Icons.Outlined.NotificationsActive
                        else Icons.Outlined.NotificationsOff,
                        contentDescription = stringResource(R.string.meetups_screen_v2_configurar_alertas),
                        tint = if (alertEnabled) MaterialTheme.colorScheme.primary
                               else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onCreateMeetup, modifier = Modifier.guideTarget("meetups.create")) {
                    Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.meetups_screen_v2_crear_quedada),
                        tint = MaterialTheme.colorScheme.primary)
                }
            }
        }

        PlaceFilterBar(placeFilter, { placeFilter = it }, Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs))
        // Una fila como en Escuelas: MAPA (sí o no) y FILTROS (n) con su ✕.
        com.meteomontana.android.ui.screens.schools.SchoolsToolbar(
            mapOn = mapExpanded, onToggleMap = { mapExpanded = !mapExpanded },
            filtersOpen = filtersOpen, filterCount = activeFilterCount,
            onOpenFilters = { filtersOpen = !filtersOpen }, onClearFilters = { viewModel.clearAllFilters() },
            favsOn = null, onToggleFavs = {}, dayLabel = null,
            modifier = Modifier.padding(vertical = Spacing.xs).guideTarget("meetups.filters")
        )
        HorizontalDivider()
        // ── Todo en LazyColumn scrollable (mapa scrollea con el resto) ──
        when {
            state.isLoading && displayedMeetups.isEmpty() -> {
                SkeletonList(count = 3, dividers = false) { SkeletonCard() }
            }
            state.error != null && displayedMeetups.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(if (online) R.string.meetups_screen_v2_no_se_pudo_cargar else R.string.meetups_offline),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(horizontal = Spacing.lg))
                        Spacer(Modifier.height(Spacing.sm))
                        TextButton(onClick = { viewModel.loadMeetups() }) { Text(stringResource(R.string.common_retry)) }
                    }
                }
            }
            else -> androidx.compose.material3.pulltorefresh.PullToRefreshBox(
                isRefreshing = state.isLoading,
                onRefresh = { viewModel.loadMeetups() },
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = Spacing.xxl +
                        com.meteomontana.android.ui.components.LocalTabBarInset.current)
                ) {
                    // Mapa (dentro del scroll)
                    item(key = "map") {
                        MeetupsMapPanel(
                            meetups = displayedMeetups,
                            expanded = mapExpanded,
                            mapHeight = if (filtersOpen) maxOf(130, screenHeightDp / 5).dp else 240.dp,
                            onSchoolSelected = { schoolId ->
                                val name = displayedMeetups.firstOrNull { it.schoolId == schoolId }?.schoolName
                                    ?: state.meetups.firstOrNull { it.schoolId == schoolId }?.schoolName
                                viewModel.setFilterSchool(schoolId, name)
                                mapExpanded = false
                            },
                            userLat = uLat,
                            userLon = uLon,
                            maxDistanceKm = state.maxDistanceKm,
                            gymCoords = gymCoords,
                            onRadiusChange = { viewModel.setMaxDistance(it) }
                        )
                    }

                    if (displayedMeetups.isEmpty()) {
                        item(key = "empty") {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(Spacing.xxl),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Outlined.Groups, null, Modifier.size(48.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(Spacing.md))
                                Text(stringResource(R.string.meetups_empty), style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(Spacing.sm))
                                Text(stringResource(R.string.meetups_screen_v2_crea_una_para_quedar_a), style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else {
                        items(displayedMeetups, key = { it.id }) { meetup ->
                            MeetupListItem(
                                meetup = com.meteomontana.android.domain.model.MeetupGearStatus.withMochilas(meetup, mapOf((myUidForGear ?: "") to myMochila)),
                                dayScoresMap = dayScores,
                                distanceKm = distanceFor(meetup),
                                onClick = {
                                    if (meetup.joined) onOpenChat(meetup.conversationId)
                                    else onMeetupClick(meetup.id)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (filtersOpen) {
        com.meteomontana.android.ui.screens.schools.FiltersSheet(
            resultCount = null,
            resultLabel = stringResource(R.string.meetups_sheet_see, displayedMeetups.size),
            onClear = { viewModel.clearAllFilters() },
            onDismiss = { filtersOpen = false },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            MeetupsFilterSections(
                state = state, viewModel = viewModel, isWoman = myGender == "WOMAN",
                onWomenGate = { showWomenGateDialog = true }, onPickSchool = { showSchoolFilter = true }
            )
        }
    }
    }

    // Diálogos
    if (showWomenGateDialog) {
        AlertDialog(
            onDismissRequest = { showWomenGateDialog = false },
            title = { Text(stringResource(R.string.meetups_screen_v2_quedadas_no_mixto)) },
            text = {
                Text(stringResource(R.string.meetups_screen_v2_para_ver_y_participar_en))
            },
            confirmButton = {
                TextButton(onClick = { showWomenGateDialog = false }) { Text(stringResource(R.string.meetups_screen_v2_entendido)) }
            }
        )
    }
    if (showSchoolFilter) {
        MeetupSchoolFilterDialog(
            results = schoolResults,
            onQueryChange = { viewModel.searchSchools(it) },
            onSelect = { school ->
                viewModel.setFilterSchool(school.id, school.name)
                showSchoolFilter = false
                viewModel.clearSchoolSearch()
            },
            onDismiss = { showSchoolFilter = false; viewModel.clearSchoolSearch() }
        )
    }
}

