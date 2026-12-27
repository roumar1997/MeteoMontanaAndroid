package com.meteomontana.android.ui.screens.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.usecase.journal.Diary
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.navigation.Destination
import com.meteomontana.android.ui.screens.FloatingListPage
import com.meteomontana.android.ui.screens.schools.explore.rowTitle
import com.meteomontana.android.ui.theme.scoreColor
import androidx.compose.ui.graphics.Color
import com.meteomontana.android.ui.screens.meetups.MeetupTag

/** Lo que se está probando y aún no ha salido, por escuelas, con la nota que tiene hoy cada una. */
@Composable
internal fun ProjectsScreen(onBack: () -> Unit, go: (Destination) -> Unit, vm: DiaryViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.loadScores() }
    var picked by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val count = state.projects.count(Diary::isRoute)
    // Si solo hay vías, se abre en vías.
    val routes = picked ?: (count > 0 && count == state.projects.size)
    val shown = state.projects.filter { Diary.isRoute(it) == routes }
    FloatingListPage(stringResource(R.string.pf_projects), onBack) {
        item(key = "tabs") {
            Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ChoicePill(tabLabel(stringResource(R.string.pf_boulders), (state.projects.size - count).takeIf { state.known }), !routes, { picked = false })
                ChoicePill(tabLabel(stringResource(R.string.pf_routes), count.takeIf { state.known }), routes, { picked = true })
            }
        }
        if (shown.isEmpty()) item(key = "notice") {
            DiaryNotice(
                state, CumbreIcons.Circle, stringResource(if (routes) R.string.dy_projects_empty_routes else R.string.dy_projects_empty_boulders),
                if (vm.own) stringResource(R.string.dy_projects_empty_note) else null
            ) { vm.load() }
        }
        Diary.bySchool(shown).forEach { school ->
            cardOf("school-${school.id ?: school.name}", school.entries, { it.id }, header = {
                SchoolHead(school.name.ifBlank { stringResource(R.string.dy_school_missing) }, school.id?.let { state.places.score(it) }, school.id?.let { id -> { go(Destination.SchoolDetail(id)) } })
            }) { e ->
                DiaryRow(e, state, ascentPlace(e, state.info[e.id], withSchool = false, withDate = false), { go(Destination.SchoolDetail(e.schoolId.orEmpty(), e.blockName, e.lineId)) })
            }
        }
    }
}

/** Mientras no se sabe cuántos hay, la pestaña va sin número. */
@Composable
internal fun tabLabel(name: String, count: Int?) = if (count == null) name else stringResource(R.string.dy_count, name, count)

@Composable
private fun SchoolHead(name: String, score: Int?, onOpen: (() -> Unit)?) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(name, Modifier.weight(1f, fill = false), style = rowTitle(18))
        if (score != null) MeetupTag(stringResource(R.string.dy_today, score), Color.White, scoreColor(score))
    }
    if (onOpen != null) OpenLink(onOpen)
}
