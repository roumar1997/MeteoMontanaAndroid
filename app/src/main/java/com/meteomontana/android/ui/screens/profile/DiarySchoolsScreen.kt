package com.meteomontana.android.ui.screens.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.usecase.journal.Diary
import com.meteomontana.android.domain.usecase.journal.DiaryFilter
import com.meteomontana.android.domain.usecase.journal.JournalStatsCalculator
import com.meteomontana.android.ui.components.GradePill
import com.meteomontana.android.ui.components.LineThumb
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.navigation.Destination
import com.meteomontana.android.ui.screens.FloatingListPage
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.ui.theme.terraFillColor

/** Las escuelas donde ha escalado una persona, primero en la que más ha hecho. */
@Composable
internal fun DiarySchoolsScreen(onBack: () -> Unit, go: (Destination) -> Unit, vm: DiaryViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val schools = remember(state) { Diary.bySchool(state.done).filter { it.name.isNotBlank() } }
    val top = schools.maxOfOrNull { it.entries.size } ?: 1
    FloatingListPage(stringResource(if (vm.own) R.string.dy_your_schools else R.string.dy_their_schools), onBack) {
        if (schools.isEmpty()) item(key = "notice") {
            DiaryNotice(state, CumbreIcons.Mountain, stringResource(R.string.dy_schools_empty), if (vm.own) stringResource(R.string.dy_empty_own) else null) { vm.load() }
        }
        cardOf("schools", schools, { it.id ?: it.name }) { s ->
            CountedRow(s.name, s.entries.size, top, state.hardest(s.entries)) { go(Destination.JournalSectors(s.name, vm.uid)) }
        }
    }
}

/** Lo hecho en una escuela: por sectores (lo que no tiene, suelto debajo) o, al buscar o elegir grado, las líneas que casan. */
@Composable
internal fun DiarySectorsScreen(school: String, onBack: () -> Unit, go: (Destination) -> Unit, vm: DiaryViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<JournalSession?>(null) }
    var filter by rememberSaveable(stateSaver = FilterSaver) { mutableStateOf(DiaryFilter()) }
    val here = remember(state, school) { Diary.inSchool(state.done, school) }
    val sectors = Diary.sectors(here, state.info)
    val top = sectors.maxOfOrNull { it.count } ?: 1
    FloatingListPage(school, onBack, actions = { here.firstNotNullOfOrNull { it.schoolId }?.let { id -> OpenLink { go(Destination.SchoolDetail(id)) } } }) {
        if (here.isEmpty()) item(key = "notice") { DiaryNotice(state, CumbreIcons.Mountain, stringResource(R.string.dy_school_empty), null) { vm.load() } }
        // Hasta saber de qué sector es cada cosa no se enseña nada: si no, saldría todo como «Sin sector» y se movería.
        if (here.isNotEmpty() && !state.infoReady) return@FloatingListPage item(key = "wait") { DiaryNotice(DiaryState(), CumbreIcons.Mountain, "", null) {} }
        val onMore: ((JournalSession) -> Unit)? = if (vm.own) ({ selected = it }) else null
        if (here.isNotEmpty()) item(key = "filters") { DiaryFilters(here, state, filter) { filter = it } }
        if (here.isNotEmpty() && filter.active) {
            val rows = Diary.filter(here, state.info, filter)
            if (rows.isEmpty()) item(key = "nothing") { EmptyNotice(CumbreIcons.Search, stringResource(R.string.dy_nothing_match), null) }
            diaryMonths(rows, state, withSchool = false, go, onMore)
            return@FloatingListPage
        }
        cardOf("sectors", sectors, { it.name }) { s ->
            CountedRow(s.name, s.count, top, s.maxGrade, thumb = { LineThumb(s.photoUrl, s.linePath, s.maxGrade, side = 46.dp) }) {
                go(Destination.JournalEntries("school:$school|sector:${s.name}", vm.uid))
            }
        }
        val loose = Diary.withoutSector(here, state.info)
        cardOf("loose", loose, { it.id }, header = { GroupTitle(stringResource(R.string.dy_no_sector), loose.size) }) { e ->
            DiaryRow(
                e, state, ascentPlace(e, state.info[e.id], withSchool = false), { go(Destination.SchoolDetail(e.schoolId.orEmpty(), e.blockName, e.lineId)) },
                onMore?.let { more -> { more(e) } }
            )
        }
    }
    selected?.let { e -> DiaryEntryActions(e, state, vm) { selected = null } }
}

private fun DiaryState.hardest(entries: List<JournalSession>): String? = entries.mapNotNull(::gradeOf).maxByOrNull(JournalStatsCalculator::gradeRank)

/** Cuántos en grande, el nombre con su barra frente al que más tiene, y el máximo. */
@Composable
private fun CountedRow(name: String, count: Int, top: Int, maxGrade: String?, thumb: (@Composable () -> Unit)? = null, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 50.dp).padding(vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
) {
    thumb?.invoke()
    Text(
        "$count", Modifier.widthIn(min = 34.dp), color = MaterialTheme.colorScheme.primary,
        style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp, textAlign = TextAlign.Center)
    )
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(name, color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, lineHeight = 18.sp))
        ShareBar(count, top, terraFillColor(), Modifier.fillMaxWidth())
    }
    Box(Modifier.widthIn(min = 44.dp), contentAlignment = Alignment.CenterEnd) { GradePill(maxGrade) }
}
