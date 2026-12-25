package com.meteomontana.android.ui.screens.schools.explore

import com.meteomontana.android.domain.util.LineRows
import com.meteomontana.android.domain.util.LineRow
import com.meteomontana.android.ui.icons.CumbreIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.util.GeoSpot
import com.meteomontana.android.domain.util.SchoolKind
import com.meteomontana.android.ui.components.floating.PillFlow
import com.meteomontana.android.ui.components.floating.floatingCardColor
import com.meteomontana.android.ui.screens.schools.ExploreLinesViewModel
import com.meteomontana.android.ui.screens.schools.SchoolListViewModel
import com.meteomontana.android.ui.screens.schools.StyleFilter
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.util.CatalogLabels

/** Qué escuelas y sectores están desplegados. Empiezan plegados: se ven todas de un vistazo. */
@Stable
class LinesOpenState {
    var schools by mutableStateOf(setOf<String>())
    var sectors by mutableStateOf(setOf<String>())
    fun toggleSchool(id: String) { schools = if (id in schools) schools - id else schools + id }
    fun toggleSector(key: String) { sectors = if (key in sectors) sectors - key else sectors + key }
}

/** Pestaña «Vías y bloques»: cuántas líneas hay en cada escuela y, dentro, sector a sector. */
@Composable
internal fun rememberLinesTab(
    vm: SchoolListViewModel, explore: ExploreLinesViewModel, selected: String?, hasLocation: Boolean,
    open: LinesOpenState, actions: SchoolsTabActions, onFilter: (FilterFocus) -> Unit
): TrayTab {
    val groups by explore.groups.collectAsStateWithLifecycle()
    val flat by explore.sortedHits.collectAsStateWithLifecycle()
    val hits by explore.hits.collectAsStateWithLifecycle()
    val grouped by explore.grouped.collectAsStateWithLifecycle()
    val failed by explore.failed.collectAsStateWithLifecycle()
    val loading by explore.loading.collectAsStateWithLifecycle()
    val query by explore.query.collectAsStateWithLifecycle()
    val filters by vm.filters.collectAsStateWithLifecycle()
    val scores by vm.scores.collectAsStateWithLifecycle()
    val ranges by vm.rangeScores.collectAsStateWithLifecycle()
    val days by vm.selectedDays.collectAsStateWithLifecycle()
    val location by vm.userLocation.collectAsStateWithLifecycle()
    val catalog = remember(hits) { vm.catalogoCompleto().associateBy { it.id } }
    fun score(id: String) = if (days.isNotEmpty()) ranges[id]?.combinedScore else scores[id]?.todayScore

    val pins = remember(groups, catalog, scores, ranges, days, selected) { SchoolsPins.lines(groups, catalog, ::score, selected) }
    val frame = remember(groups, catalog, location) {
        trayFrame(groups.mapNotNull { g -> catalog[g.schoolId]?.let { GeoSpot(it.lat, it.lon) } }, location?.lat, location?.lon)
    }
    val rows = remember(groups, flat, grouped, open.schools, open.sectors, query) {
        if (grouped) LineRows.grouped(groups, open.schools, open.sectors, searching = query.isNotBlank()) else LineRows.flat(flat)
    }
    fun kind(schoolId: String) = SchoolKind.from(catalog[schoolId]?.style)
    val count = if (loading && hits.isEmpty()) stringResource(R.string.fl_searching) else if (failed && hits.isEmpty()) "–" else linesCount(hits.size)
    val nothing = if (query.isBlank()) stringResource(R.string.fl_lines_none) else stringResource(R.string.fl_lines_none_query, query.trim())
    val lead = buildList {
        add(TrayItem("chips") { LineFilterChips(vm, explore, onFilter) })
        if (!hasLocation) add(TrayItem("location") { LocationCard(actions.requestLocation) })
        if (hits.isNotEmpty()) add(TrayItem("count") {
            LinesCountBar(
                inSchools(count, groups.size), stringResource(if (grouped) R.string.fl_as_list else R.string.fl_by_school),
                if (grouped) CumbreIcons.List else Icons.Outlined.ViewAgenda, explore::toggleGrouped
            )
        })
    }
    return TrayTab(
        pins = pins, frame = frame,
        frameKey = "lines|${filters.maxDistanceKm}|${location != null}|${groups.map { it.schoolId }.sorted().hashCode()}",
        countText = if (hits.isEmpty()) count else pluralStringResource(R.plurals.fl_lines_pill, hits.size, hits.size), summary = stringResource(R.string.fl_mini_tap), lead = lead,
        pinCard = groups.find { it.schoolId == selected }?.let { g ->
            catalog[g.schoolId]?.let { s ->
                {
                    SchoolPinCard(
                        s, score(s.id), if (days.isEmpty()) scores[s.id]?.dryRock else null, vm.distanceTo(s.lat, s.lon), linesText(g.hits, kind(s.id)),
                        actions.openSchool, actions.pin
                    )
                }
            }
        }
    ) {
        if (loading && hits.isEmpty()) skeletonCards()
        else if (hits.isEmpty()) {
            if (failed) messageCard(R.string.fl_lines_failed, R.string.common_retry, explore::retry)
            else messageCard(nothing, R.string.fl_filters_clear) { explore.setQuery(""); vm.clearAllFilters(); explore.clearAll() }
        }
        else rows.forEach { row ->
            trayItem(row.key, row::class.simpleName.orEmpty()) {
                when (row) {
                    is LineRow.School -> LineSchoolCard(
                        row, kind(row.group.schoolId), score(row.group.schoolId), scores[row.group.schoolId]?.dryRock,
                        if (days.isNotEmpty()) ranges[row.group.schoolId] else null,
                        catalog[row.group.schoolId]?.let { vm.distanceTo(it.lat, it.lon).toInt() }
                    ) { open.toggleSchool(row.group.schoolId) }
                    is LineRow.Sector -> LineSectorRow(row, kind(row.schoolId)) { open.toggleSector(LineRows.sectorKey(row.schoolId, row.bucket.name)) }
                    is LineRow.Line -> LineResultRow(row, showSchool = !grouped) { actions.openLine(row.hit.schoolId, row.hit.lineId, row.hit.lineName ?: row.hit.blockName) }
                }
            }
        }
    }
}

/** Un chip por filtro, con lo elegido a la vista; cada uno abre la hoja en su sección. «Con vídeo» se pone y se quita aquí mismo. */
@Composable
private fun LineFilterChips(vm: SchoolListViewModel, explore: ExploreLinesViewModel, onFilter: (FilterFocus) -> Unit) {
    val filters by vm.filters.collectAsStateWithLifecycle()
    val grades by explore.grades.collectAsStateWithLifecycle()
    val video by explore.withVideo.collectAsStateWithLifecycle()
    val height by explore.height.collectAsStateWithLifecycle()
    val sort by explore.sortBy.collectAsStateWithLifecycle()
    PillFlow(Modifier.padding(bottom = 8.dp)) {
        LineChip(grades.label ?: stringResource(R.string.fl_grade), grades.active) { onFilter(FilterFocus.GRADE) }
        LineChip(stringResource(R.string.fl_video_with), video, opens = false) { explore.setWithVideo(!video) }
        val style = filters.style
        LineChip(stringResource(if (style == StyleFilter.All) R.string.fl_both_kinds else style.labelRes), style != StyleFilter.All) { onFilter(FilterFocus.WHAT) }
        val rocks = filters.rockTypes
        LineChip(
            when (rocks.size) { 0 -> stringResource(R.string.fl_rock_short); 1 -> CatalogLabels.rock(rocks[0]); else -> "${CatalogLabels.rock(rocks[0])} +${rocks.size - 1}" },
            rocks.isNotEmpty()
        ) { onFilter(FilterFocus.ROCK) }
        LineChip(when (height) { null -> stringResource(R.string.fl_height_short); "TALL" -> "+1,70"; else -> "−1,70" }, height != null) { onFilter(FilterFocus.HEIGHT) }
        LineChip(stringResource(sort.shortLabel), sort != com.meteomontana.android.ui.screens.schools.ExploreSortBy.Distance) { onFilter(FilterFocus.SORT) }
    }
}

@Composable
private fun LineChip(label: String, active: Boolean, opens: Boolean = true, onClick: () -> Unit) {
    val bg = if (active) MaterialTheme.colorScheme.onBackground else floatingCardColor()
    val fg = if (active) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.shadow(2.dp, CircleShape).clip(CircleShape).background(bg)
            .then(if (opens) Modifier.clickable(onClick = onClick) else Modifier.toggleable(active, role = Role.Switch) { onClick() })
            .defaultMinSize(minHeight = 34.dp).padding(start = 13.dp, end = if (opens) 6.dp else 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = fg, fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, maxLines = 1)
        if (opens) Icon(CumbreIcons.ChevronDown, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
    }
}
