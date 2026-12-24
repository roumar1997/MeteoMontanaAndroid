package com.meteomontana.android.ui.screens.detail.guide

import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.components.floating.FloatingTextButton
import com.meteomontana.android.ui.components.BubbleRoom
import com.meteomontana.android.ui.icons.CumbreIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.LineSearchHit
import com.meteomontana.android.domain.model.SectorHours
import com.meteomontana.android.domain.usecase.schools.BetaHeights
import com.meteomontana.android.domain.usecase.schools.GuideView
import com.meteomontana.android.domain.usecase.schools.SchoolGuide
import com.meteomontana.android.domain.usecase.schools.SchoolLinesExplorer
import com.meteomontana.android.ui.components.LocalSheetInsets
import com.meteomontana.android.ui.components.SkeletonGradeRow
import com.meteomontana.android.ui.components.SkeletonList
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingPill
import com.meteomontana.android.ui.components.floating.FloatingRoundButton
import com.meteomontana.android.ui.guide.guideTarget
import com.meteomontana.android.ui.screens.detail.Center
import com.meteomontana.android.ui.screens.detail.GuideExtras
import com.meteomontana.android.ui.screens.detail.SchoolBlocksViewModel
import com.meteomontana.android.ui.screens.detail.gradeLabel
import com.meteomontana.android.ui.components.FloatingSearchField
import com.meteomontana.android.ui.screens.schools.explore.LineGroupTitle
import com.meteomontana.android.ui.screens.schools.explore.LineResultRow
import com.meteomontana.android.ui.screens.schools.explore.LineRow
import com.meteomontana.android.ui.theme.Sans

/** Lo que la guía pide hacer FUERA de ella: abrir una piedra, verla en el mapa, el diario. */
class GuideActions(
    val onOpen: (lineId: String?, blockId: String) -> Unit,
    val onShowOnMap: (blockId: String) -> Unit,
    /** Apuntarla o, si ya está hecha, corregirla. */
    val onTick: (LineSearchHit) -> Unit,
    /** ¿Ha llegado ya su entrada del diario? Sin ella no se puede corregir, solo quitar. */
    val canEdit: (LineSearchHit) -> Boolean,
    val onUnmark: (LineSearchHit) -> Unit,
    val onToggleProject: (LineSearchHit, Boolean) -> Unit
)

/**
 * Pestaña GUÍA: buscar, filtrar, las más repetidas y los sectores. Con algo puesto en los filtros, en vez de sectores salen
 * los ascensos que casan. Solo pinta: filtrar, ordenar y agrupar lo hacen `SchoolLinesExplorer` y `SchoolGuide` (shared).
 */
@Composable
fun GuidePage(
    viewModel: SchoolBlocksViewModel,
    schoolName: String,
    hours: List<SectorHours>,
    list: LazyListState,
    actions: GuideActions,
    onGrade: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var filters by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { viewModel.loadIfNeeded() }
    val guide = remember(state.all, state.filter, state.betaLineIds) { state.guideView }
    val top = remember(state.all, state.order) { if (state.isFiltering) null else state.highlights }
    val ticks = rememberTicks(state, actions)
    LazyColumn(
        Modifier.fillMaxSize(), list,
        contentPadding = PaddingValues(start = Floating.Side, end = Floating.Side, top = 4.dp, bottom = LocalSheetInsets.current.bottom + BubbleRoom)
    ) {
        when {
            state.loading -> item { SkeletonList(count = 6, modifier = Modifier.floatingCard()) { SkeletonGradeRow() } }
            state.failed -> item { GuideMessage(stringResource(R.string.blocks_load_failed), stringResource(R.string.common_retry)) { viewModel.loadIfNeeded(force = true) } }
            !state.hasLines -> item { GuideMessage(stringResource(R.string.blocks_none_drawn)) }
            else -> {
                item(key = "filters") { GuideFilters(state, guide, viewModel, onGrade) { filters = true } }
                when {
                    guide == null -> item { SkeletonList(count = 3, modifier = Modifier.floatingCard()) { SkeletonGradeRow() } }
                    guide.sectors.isEmpty() -> item { GuideMessage(stringResource(R.string.blocks_none_match), stringResource(R.string.fl_filters_clear)) { viewModel.clearFilters() } }
                    state.isFiltering -> matchingLines(guide, ticks, actions)
                    else -> {
                        if (!top.isNullOrEmpty()) item(key = "podium") { GuidePodium(top, state.order, viewModel::setOrder, actions) }
                        item(key = "sectors") { SectorsCard(guide, hours, state) { viewModel.openSector(it.key) } }
                        item(key = "extras") { GuideExtras(state, viewModel, schoolName) }
                    }
                }
            }
        }
    }
    if (filters) GuideFilterSheet(state, guide, viewModel) { filters = false }
}

/** Con filtros: los ascensos que casan, en una tarjeta por sector. */
private fun LazyListScope.matchingLines(guide: GuideView, ticks: GuideTicks, actions: GuideActions) {
    guide.sectors.forEach { sector ->
        val lines = sector.blocks.flatMap { it.lines }
        item(key = "t-${sector.key}") { LineGroupTitle(sectorTitle(sector)) }
        itemsIndexed(lines, key = { _, h -> "l-${sector.key}-${h.blockId}-${h.lineId}" }) { i, h ->
            LineResultRow(
                LineRow.Line(h.copy(sectorName = null), inSector = false, first = false, last = i == lines.lastIndex), showSchool = false,
                onClick = { actions.onOpen(h.lineId, h.blockId) }, trailing = { TickButton(h, ticks) }
            )
        }
    }
}

@Composable
private fun GuideMessage(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, style = TextStyle(fontFamily = Sans, fontSize = 14.sp))
        if (action != null) FloatingTextButton(action, onClick = onAction)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GuideFilters(state: SchoolBlocksViewModel.UiState, guide: GuideView?, vm: SchoolBlocksViewModel, onGrade: () -> Unit, onMore: () -> Unit) {
    val more = listOf(state.faces.isNotEmpty(), state.onlyNotDone, state.betas.any { it != BetaHeights.ANY }).count { it }
    Column(Modifier.padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FloatingSearchField(state.query, vm::setQuery, stringResource(R.string.fl_guide_search), Modifier.fillMaxWidth().guideTarget("detail_blocks.search"))
        FlowRow(
            Modifier.fillMaxWidth().guideTarget("detail_blocks.filters"),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically
        ) {
            FloatingPill(gradeLabel(state, countsBeta = false), onGrade, active = state.grades.isNotEmpty() || state.discipline != null, leading = CumbreIcons.Sliders, minHeight = 36.dp)
            FloatingPill(stringResource(R.string.fl_with_beta), { vm.toggleBeta(BetaHeights.ANY) }, active = state.withBeta, leading = Icons.Outlined.PlayCircle, minHeight = 36.dp)
            FloatingRoundButton(CumbreIcons.More, stringResource(R.string.fl_more_filters), onMore, active = more > 0, count = more)
            if (guide != null) Text(
                pluralStringResource(R.plurals.fl_stones, guide.blockCount, guide.blockCount) + " · " + pluralStringResource(R.plurals.fl_lines, guide.lineCount, guide.lineCount),
                // Si no cabe al lado de los botones, baja entero a su línea.
                Modifier.padding(horizontal = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                style = TextStyle(fontFamily = Sans, fontSize = 12.5.sp)
            )
        }
    }
}
