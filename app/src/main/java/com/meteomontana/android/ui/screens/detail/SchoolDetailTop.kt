package com.meteomontana.android.ui.screens.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBackIos
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarBorder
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
import com.meteomontana.android.ui.assistant.photo.SchoolPhotoButton
import com.meteomontana.android.ui.assistant.photo.SchoolPhotoFinderViewModel
import com.meteomontana.android.ui.assistant.photo.SchoolPhotoSheet
import com.meteomontana.android.ui.components.LocalSchoolRestrictions
import com.meteomontana.android.ui.components.RestrictionsPill
import com.meteomontana.android.ui.components.floating.FitText
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingHeader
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
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif

@Composable
internal fun BackIcon(onBack: () -> Unit) =
    FloatingHeaderIcon(Icons.AutoMirrored.Outlined.ArrowBackIos, stringResource(R.string.fl_back), onBack)

/** Cabecera, pestañas y avisos: lo mismo en las cuatro pestañas. */
@Composable
internal fun SchoolDetailTop(
    s: SchoolDetailUiState.Success,
    tab: SchoolTab,
    ui: SchoolDetailUi,
    models: SchoolDetailModels,
    onBack: () -> Unit,
    onTab: (SchoolTab) -> Unit
) {
    val finder: SchoolPhotoFinderViewModel = hiltViewModel()
    FloatingHeader(Modifier.padding(horizontal = Floating.Side)) {
        BackIcon(onBack)
        Box(Modifier.weight(1f).padding(end = 6.dp)) {
            FitText(s.school.name, MaterialTheme.colorScheme.onBackground,
                TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp, platformStyle = NoFontPadding))
        }
        FloatingHeaderIcon(
            if (s.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
            stringResource(if (s.isFavorite) R.string.fl_unfavorite else R.string.fl_favorite), models.detail::toggleFavorite,
            tint = if (s.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        FloatingHeaderIcon(Icons.Outlined.Search, stringResource(R.string.fl_search), { ui.sheet = DetailSheet.SEARCH })
        SchoolPhotoButton(s.school, finder, Modifier.guideTarget("detail.photo"))
        FloatingHeaderIcon(Icons.Filled.MoreVert, stringResource(R.string.fl_menu), { ui.sheet = DetailSheet.MENU }, Modifier.testTag("detail_menu"))
    }
    SchoolPhotoSheet(finder, s.school.name) { blockId -> finder.cancel(); models.detail.openBlock(blockId) }
    FloatingSegmented(
        listOf(
            tabSegment(SchoolTab.MAP, R.string.fl_tab_map), tabSegment(SchoolTab.BLOCKS, R.string.fl_tab_guide),
            tabSegment(SchoolTab.WEATHER, R.string.fl_tab_weather), tabSegment(SchoolTab.NOTES, R.string.fl_tab_notes)
        ),
        tab, onTab, Modifier.padding(horizontal = Floating.Side).guideTarget("detail.tabs")
    )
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
    /** Va a un sector o parking; quien llama hace sitio para verlo. */
    onPlace: (Block) -> Unit
) {
    val aspect by models.aspects.selected.collectAsStateWithLifecycle()
    val aspects by models.aspects.orientations.collectAsStateWithLifecycle()
    val restrictions = LocalSchoolRestrictions.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(Modifier.padding(horizontal = Floating.Side)) {
            MapChipsRow(
                MapChipsState(gradeLabel(guide), guide.stoneFilter.isActive || guide.withBeta, s.forecast?.current, windOn, aspect, aspects.isNotEmpty(), models.presence.people.size),
                MapChipsActions(
                    onGrade = { ui.sheet = DetailSheet.GRADE }, onWind = onWind, onAspect = { ui.sheet = DetailSheet.ASPECT },
                    onPeople = { ui.sheet = DetailSheet.PEOPLE }, onPropose = { ui.map.proposal.proposeOpen = true }
                )
            ) { restrictions?.let { RestrictionsPill(it.restrictions) { ui.sheet = DetailSheet.RESTRICTIONS } } }
        }
        MapPlacesRows(s.blocks, user, ui.map.litPlace, onPlace)
    }
    Box(Modifier.fillMaxWidth().padding(horizontal = Floating.Side), contentAlignment = Alignment.CenterEnd) {
        SchoolMapControls(
            onLayers = { ui.sheet = DetailSheet.LAYERS }, onSchool = { ui.map.litPlace = null; ui.map.frameSchool(s.blocks) },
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
