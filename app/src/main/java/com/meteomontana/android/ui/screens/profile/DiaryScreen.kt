package com.meteomontana.android.ui.screens.profile

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.usecase.journal.Diary
import com.meteomontana.android.domain.usecase.journal.DiaryFilter
import com.meteomontana.android.domain.usecase.journal.JournalStatsCalculator
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.FloatingSegment
import com.meteomontana.android.ui.components.floating.FloatingSegmented
import com.meteomontana.android.ui.components.floating.SheetField
import com.meteomontana.android.ui.components.LocalFeatureFlags
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.navigation.Destination
import com.meteomontana.android.ui.screens.FloatingListPage

internal enum class DiaryTab { BOULDERS, ROUTES, GYM }

/** Cómo se abre el diario: en qué lista y, si se viene de una escuela, solo lo de allí. */
internal data class DiaryOpening(val tab: DiaryTab? = null, val hardest: Boolean = false, val school: String? = null, val sector: String? = null) {
    companion object {
        private const val SCHOOL = "school:"
        private const val SECTOR = "|sector:"

        fun of(filter: String?): DiaryOpening = when {
            filter == null -> DiaryOpening()
            filter.startsWith(SCHOOL) -> DiaryOpening(
                school = filter.removePrefix(SCHOOL).substringBefore(SECTOR), sector = filter.substringAfter(SECTOR, "").ifEmpty { null }
            )
            filter == DIARY_BOULDERS -> DiaryOpening(DiaryTab.BOULDERS)
            filter == DIARY_ROUTES -> DiaryOpening(DiaryTab.ROUTES)
            filter == DIARY_HARDEST -> DiaryOpening(hardest = true)
            else -> DiaryOpening()
        }
    }
}

internal const val DIARY_HARDEST = "grade-max"

internal val FilterSaver = listSaver<DiaryFilter, Any>(
    save = { listOf(it.query, it.grades.toList(), it.onsight, it.flash) },
    restore = { @Suppress("UNCHECKED_CAST") DiaryFilter(it[0] as String, (it[1] as List<String>).toSet(), it[2] as Boolean, it[3] as Boolean) }
)

/** El diario de una persona: lo hecho en roca (bloques o vías) por meses, y lo de rocódromo. */
@Composable
internal fun DiaryScreen(opening: DiaryOpening, onBack: () -> Unit, go: (Destination) -> Unit, vm: DiaryViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var picked by rememberSaveable { mutableStateOf(opening.tab) }
    var filter by rememberSaveable(stateSaver = FilterSaver) { mutableStateOf(DiaryFilter()) }
    var selected by remember { mutableStateOf<JournalSession?>(null) }
    if (opening.hardest) LaunchedEffect(state.infoReady) {
        if (!state.infoReady || picked != null) return@LaunchedEffect
        val top = state.done.maxByOrNull { JournalStatsCalculator.gradeRank(state.gradeOf(it).orEmpty()) } ?: return@LaunchedEffect
        picked = if (Diary.isRoute(top)) DiaryTab.ROUTES else DiaryTab.BOULDERS
        filter = DiaryFilter(grades = setOfNotNull(state.gradeOf(top)?.lowercase()?.substringAfterLast('/')))
    }
    val here = remember(state, opening) { state.here(opening) }
    // Quien solo escala vías no abre su diario en una lista vacía.
    val tab = picked ?: if (here.isNotEmpty() && here.all(Diary::isRoute)) DiaryTab.ROUTES else DiaryTab.BOULDERS
    val gym = if (opening.school == null && LocalFeatureFlags.current.isGymsEnabled) rememberGymDiary(vm.uid) else null
    val title = opening.sector ?: opening.school ?: stringResource(if (vm.own) R.string.pf_diary else R.string.dy_title_other)
    FloatingListPage(title, onBack, actions = {
        here.firstOrNull()?.schoolId?.takeIf { opening.school != null }?.let { id -> OpenLink { go(Destination.SchoolDetail(id)) } }
        if (gym != null && tab == DiaryTab.GYM) gym.SortButton()
    }) {
        val ofTab = if (opening.school != null) here else here.filter { Diary.isRoute(it) == (tab == DiaryTab.ROUTES) }
        if (opening.school == null) item(key = "tabs") { DiaryTabs(here, state.known, gym, tab) { picked = it; filter = filter.copy(grades = emptySet()) } }
        if (gym != null && tab == DiaryTab.GYM) gymDiary(gym, go) else {
            if (ofTab.isNotEmpty()) item(key = "filters") { DiaryFilters(ofTab, state, filter) { filter = it } }
            val rows = Diary.filter(ofTab, state.info, filter)
            if (rows.isEmpty()) item(key = "notice") {
                if (ofTab.isNotEmpty()) EmptyNotice(CumbreIcons.Search, stringResource(R.string.dy_nothing_match), null)
                else DiaryNotice(
                    state, CumbreIcons.Book, stringResource(if (tab == DiaryTab.ROUTES) R.string.dy_empty_routes else R.string.dy_empty_boulders),
                    if (vm.own) stringResource(R.string.dy_empty_own) else null
                ) { vm.load() }
            }
            diaryMonths(rows, state, opening.school == null, go, if (vm.own) ({ selected = it }) else null)
        }
    }
    selected?.let { e -> DiaryEntryActions(e, state, vm) { selected = null } }
    gym?.Sheets()
}

/** Lo hecho que toca enseñar: todo, o solo lo de esa escuela y ese sector. */
private fun DiaryState.here(opening: DiaryOpening): List<JournalSession> {
    val school = opening.school ?: return done
    val there = Diary.inSchool(done, school)
    return if (opening.sector == null) there else Diary.inSector(there, info, opening.sector)
}

internal fun LazyListScope.diaryMonths(
    rows: List<JournalSession>, state: DiaryState, withSchool: Boolean, go: (Destination) -> Unit, onMore: ((JournalSession) -> Unit)?
) = Diary.months(rows).forEach { month ->
    cardOf(month.month, month.entries, { it.id }, header = { GroupTitle(monthName(month.month), month.entries.size) }) { e ->
        DiaryRow(
            e, state, ascentPlace(e, state.info[e.id], withSchool = withSchool), { go(Destination.SchoolDetail(e.schoolId.orEmpty(), e.blockName, e.lineId)) },
            onMore?.let { more -> { more(e) } }
        )
    }
}

@Composable
private fun DiaryTabs(done: List<JournalSession>, known: Boolean, gym: GymDiary?, tab: DiaryTab, onPick: (DiaryTab) -> Unit) {
    val routes = done.count(Diary::isRoute)
    FloatingSegmented(
        listOfNotNull(
            FloatingSegment(DiaryTab.BOULDERS, tabLabel(stringResource(R.string.pf_boulders), (done.size - routes).takeIf { known })),
            FloatingSegment(DiaryTab.ROUTES, tabLabel(stringResource(R.string.pf_routes), routes.takeIf { known })),
            gym?.let { FloatingSegment(DiaryTab.GYM, tabLabel(stringResource(R.string.pf_gym), it.state.summary.ascents.takeIf { _ -> it.state.summaryKnown })) }
        ), tab, onPick, Modifier.fillMaxWidth().padding(bottom = 10.dp)
    )
}

/** Buscar por nombre, escuela, sector o número de piedra, y elegir grados (varios a la vez) y cómo salió. */
@Composable
internal fun DiaryFilters(entries: List<JournalSession>, state: DiaryState, filter: DiaryFilter, onChange: (DiaryFilter) -> Unit) {
    val grades = remember(entries, state.info) { Diary.grades(entries, state.info) }
    androidx.compose.foundation.layout.Column(Modifier.padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SheetField(filter.query, { onChange(filter.copy(query = it)) }, stringResource(R.string.dy_search), Modifier.fillMaxWidth().testTag("diary_search"), leading = {
            Icon(CumbreIcons.Search, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        })
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val none = filter.grades.isEmpty() && !filter.onsight && !filter.flash
            ChoicePill(stringResource(R.string.dy_all_count, entries.size), none, { onChange(DiaryFilter(filter.query)) })
            grades.forEach { (g, n) ->
                val on = g in filter.grades
                GradeFilterPill(g, "${g.uppercase()} · $n", on) { onChange(filter.copy(grades = if (on) filter.grades - g else filter.grades + g)) }
            }
            if (filter.flash || entries.any { it.alFlash }) ChoicePill(stringResource(R.string.dy_flash), filter.flash, { onChange(filter.copy(flash = !filter.flash)) })
            if (filter.onsight || entries.any { it.aVista }) ChoicePill(stringResource(R.string.dy_onsight), filter.onsight, { onChange(filter.copy(onsight = !filter.onsight)) })
        }
    }
}
