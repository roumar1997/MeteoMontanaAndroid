package com.meteomontana.android.ui.screens.detail

import com.meteomontana.android.ui.components.TodayStage
import com.meteomontana.android.ui.icons.CumbreIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.clickable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.SectorHours
import com.meteomontana.android.domain.model.UserLocation
import com.meteomontana.android.domain.util.StoneFilter
import com.meteomontana.android.ui.assistant.photo.SchoolPhotoFinderViewModel
import com.meteomontana.android.ui.assistant.photo.SchoolPhotoSheet
import com.meteomontana.android.ui.components.LocalSchoolRestrictions
import com.meteomontana.android.ui.components.RestrictionsPill
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.components.floating.FloatingSegment
import com.meteomontana.android.ui.components.floating.FloatingSegmented
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.guide.guideTarget
import com.meteomontana.android.ui.screens.schools.map.MapChipsActions
import com.meteomontana.android.ui.screens.schools.map.MapChipsRow
import com.meteomontana.android.ui.screens.schools.map.MapChipsState
import com.meteomontana.android.ui.screens.schools.map.MapPlacesRows
import com.meteomontana.android.ui.screens.schools.map.SchoolMapControls
import com.meteomontana.android.ui.screens.schools.map.WholeSchoolPill
import com.meteomontana.android.ui.theme.Sans

@Composable
internal fun BackIcon(onBack: () -> Unit) =
    FloatingHeaderIcon(CumbreIcons.ChevronLeft, stringResource(R.string.fl_back), onBack)

/** Cabecera, pestañas y avisos: lo mismo en las cuatro pestañas. */
@Composable
internal fun SchoolDetailTop(
    s: SchoolDetailUiState.Success,
    tab: SchoolTab,
    ui: SchoolDetailUi,
    models: SchoolDetailModels,
    exits: SchoolDetailExits,
    onTab: (SchoolTab) -> Unit
) {
    val finder: SchoolPhotoFinderViewModel = hiltViewModel()
    SchoolHeader(s, ui, models, finder, exits.onBack)
    SchoolPhotoSheet(finder, s.school.name) { blockId -> finder.cancel(); models.detail.openBlock(blockId) }
    Row(Modifier.padding(horizontal = Floating.Side), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        FloatingSegmented(
        listOf(
            tabSegment(SchoolTab.MAP, R.string.fl_tab_map), tabSegment(SchoolTab.BLOCKS, R.string.fl_tab_guide),
            tabSegment(SchoolTab.WEATHER, R.string.fl_tab_weather), tabSegment(SchoolTab.NOTES, R.string.fl_tab_notes)
        ),
        tab, onTab, Modifier.weight(1f).guideTarget("detail.tabs")
        )
        SchoolMoreButton(s, ui, models)
    }
    s.offlineSnapshotAt?.let { NoticeCard { OfflineBanner(it) } }
    s.forecastCachedAt?.let { NoticeCard { StaleForecastBanner(it, models.detail::load) } }
}

@Composable
private fun tabSegment(tab: SchoolTab, label: Int) = FloatingSegment(tab, stringResource(label), modifier = Modifier.testTag("detail_tab_${tab.name}"))

@Composable
private fun NoticeCard(content: @Composable () -> Unit) = Box(Modifier.padding(horizontal = Floating.Side).floatingCard()) { content() }

/** Lo propio del mapa: chips, sectores y parkings, y la columna de botones. */
@Composable
internal fun SchoolMapTop(
    s: SchoolDetailUiState.Success,
    guide: SchoolBlocksViewModel.UiState,
    ui: SchoolDetailUi,
    models: SchoolDetailModels,
    user: UserLocation?,
    windOn: Boolean,
    onWind: () -> Unit,
    /** Hasta dónde llegan los chips, en píxeles desde arriba. */
    onChipsBottom: (Float) -> Unit,
    /** Va a un sector o parking; quien llama hace sitio para verlo. */
    onPlace: (Block) -> Unit
) {
    val aspect by models.aspects.selected.collectAsStateWithLifecycle()
    val aspects by models.aspects.orientations.collectAsStateWithLifecycle()
    val restrictions = LocalSchoolRestrictions.current
    val presence by models.presence.state.collectAsStateWithLifecycle()
    Column(Modifier.onGloballyPositioned { onChipsBottom(it.boundsInRoot().bottom) }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(Modifier.padding(horizontal = Floating.Side)) {
            MapChipsRow(
                MapChipsState(gradeLabel(guide), guide.stoneFilter.isActive || guide.withBeta, s.forecast?.current, windOn, aspect, aspects.isNotEmpty(), presence.people.size),
                MapChipsActions(
                    onGrade = { ui.sheet = DetailSheet.GRADE }, onWind = onWind, onAspect = { ui.sheet = DetailSheet.ASPECT },
                    onPeople = { ui.sheet = DetailSheet.PEOPLE }, onPropose = { ui.map.proposal.start() }
                )
            ) { restrictions?.let { RestrictionsPill(it.restrictions) { ui.sheet = DetailSheet.RESTRICTIONS } } }
        }
        MapPlacesRows(s.blocks, user, ui.map.litPlace, onPlace)
    }
    val wholeSchool = { ui.map.frameSchool(s.blocks) }
    Row(Modifier.fillMaxWidth().padding(horizontal = Floating.Side)) {
        // A la izquierda queda sitio para la brújula.
        Box(Modifier.weight(1f).padding(start = 48.dp, end = 6.dp), contentAlignment = Alignment.Center) { WholeSchoolPill(ui.map.away, wholeSchool) }
        SchoolMapControls(
            onLayers = { ui.sheet = DetailSheet.LAYERS }, onSchool = wholeSchool,
            onMe = user?.let { u -> { ui.map.flyTo(u.lat, u.lon, 16.0) } }
        )
    }
}

/** Qué pone el chip: los grados elegidos (hasta dos), cuántos son, o lo otro que esté filtrando. */
@Composable
internal fun gradeLabel(state: SchoolBlocksViewModel.UiState, countsBeta: Boolean = true): String = when {
    state.grades.size > 2 -> stringResource(R.string.fl_grades_n, state.grades.size)
    state.grades.isNotEmpty() -> state.grades.sortedBy { g -> StoneFilter.gradeRows(state.grades).flatten().indexOf(g) }.joinToString(" ") { it.uppercase() }
    state.discipline == StoneFilter.BOULDER -> stringResource(R.string.fl_only_boulders)
    state.discipline == StoneFilter.ROUTE -> stringResource(R.string.fl_only_routes)
    countsBeta && state.betas.isNotEmpty() -> stringResource(R.string.fl_with_beta)
    else -> stringResource(R.string.fl_grade)
}

/** La tarjeta de hoy, o qué pasa con el tiempo mientras no lo hay. */
@Composable
internal fun TodayOnMap(s: SchoolDetailUiState.Success, hours: List<SectorHours>, stage: TodayStage, onRetry: () -> Unit, onStage: (TodayStage) -> Unit) {
    val side = Modifier.padding(horizontal = Floating.Side)
    val forecast = s.forecast
    if (forecast != null) SchoolTodayCard(forecast, hours, stage, side, onStage) else WeatherPending(s.forecastError, onRetry, side)
}

@Composable
internal fun WeatherPending(error: String?, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().floatingCard().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val style = TextStyle(fontFamily = Sans, fontSize = 14.sp)
        if (error == null) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
            Text(stringResource(R.string.school_detail_screen_v2_cargando_el_tiempo), color = MaterialTheme.colorScheme.onSurfaceVariant, style = style)
        } else {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.school_detail_screen_v2_tiempo_no_disponible), color = MaterialTheme.colorScheme.onBackground, style = style.copy(fontWeight = FontWeight.SemiBold))
                Text(error, color = MaterialTheme.colorScheme.onSurfaceVariant, style = style.copy(fontSize = 13.sp))
            }
            Text(stringResource(R.string.common_retry), Modifier.clickable(onClick = onRetry).padding(8.dp), color = MaterialTheme.colorScheme.primary, style = style)
        }
    }
}
