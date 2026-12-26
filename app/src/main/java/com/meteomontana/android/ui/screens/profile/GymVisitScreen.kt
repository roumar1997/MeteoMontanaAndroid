package com.meteomontana.android.ui.screens.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.gym.GymBreakdown
import com.meteomontana.android.domain.model.gym.GymSummaryDay
import com.meteomontana.android.domain.model.gym.GymSummaryGym
import com.meteomontana.android.ui.components.GradePill
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.navigation.Destination
import com.meteomontana.android.ui.screens.FloatingListPage
import com.meteomontana.android.ui.screens.gyms.WorkoutPage
import com.meteomontana.android.ui.screens.schools.map.openDirections
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.util.CatalogLabels
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Lo que una persona ha hecho en un rocódromo: su máximo, el reparto con la escala de esa sala y sus días. */
@Composable
internal fun GymVisitScreen(uid: String?, gymId: Long, onBack: () -> Unit, go: (Destination) -> Unit, home: HomeGymViewModel = hiltViewModel()) {
    val diary = rememberGymDiary(uid)
    val mine by home.state.collectAsStateWithLifecycle()
    val gym = remember(gymId, diary.state) { diary.gym(gymId) }
    val visit = diary.state.summary.byGym.firstOrNull { it.gymId == gymId }?.let(GymBreakdown::visitWithoutBoards)
    val context = LocalContext.current
    var logging by remember { mutableStateOf<LocalDate?>(null) }
    FloatingListPage(visit?.name ?: gym?.name ?: stringResource(R.string.pf_gym_unknown), onBack) {
        item(key = "sum") {
            Column(Modifier.padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (visit == null) MenuCard { SheetNote(stringResource(R.string.gv_empty), Modifier.padding(vertical = 8.dp)) } else VisitCard(visit, diary)
                VisitActions(diary.own && gym != null, gymId == mine.current?.id, { logging = LocalDate.now() }, { home.set(gymId) }) { gym?.let { openDirections(context, it.lat, it.lon) } }
                if (mine.failed) SheetNote(stringResource(R.string.pf_home_gym_pending))
                MenuCard { MenuRow(CumbreIcons.House, stringResource(R.string.gv_open), { go(Destination.GymDetail(gymId)) }) }
            }
        }
        if (visit == null) return@FloatingListPage
        val shares = GymBreakdown.byColor(visit.items).map { VisitShare(it.key, it.count, true) } + GymBreakdown.byGrade(visit.items).reversed().map { (g, n) -> VisitShare(g, n, false) }
        val top = shares.maxOfOrNull { it.count } ?: 1
        cardOf("grades", shares, { it.key }, header = { GroupTitle(stringResource(R.string.gv_grades), shares.sumOf { it.count }) }) { s -> ShareRow(s, top, diary, gymId) }
        cardOf("days", visit.days, { it.date }, header = { GroupTitle(stringResource(R.string.gv_days), visit.sessions) }) { d ->
            DayRow(d, if (diary.own && gym != null) ({ logging = LocalDate.parse(d.date) }) else null)
        }
    }
    logging?.let { day -> gym?.let { WorkoutPage(it, { logging = null; diary.reload() }, day) } }
}

private data class VisitShare(val key: String, val count: Int, val isColor: Boolean)

@Composable
private fun VisitCard(v: GymSummaryGym, diary: GymDiary) = MenuCard {
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            GradePill(v.maxGrade)
            val ascents = pluralStringResource(R.plurals.gv_ascents, v.ascents, v.ascents)
            val sessions = pluralStringResource(R.plurals.gv_sessions, v.sessions, v.sessions)
            val best = v.maxGrade?.uppercase()?.let { stringResource(if (diary.own) R.string.gv_max_here else R.string.gv_max_here_other, it) } ?: stringResource(R.string.gv_no_max)
            TwoLines(listOfNotNull(ascents, gymProjects(v.items), sessions).joinToString(" · "), best, Modifier.weight(1f))
        }
        ShareStrip(v.items, { diary.colorOf(v.gymId, it) })
    }
}

@Composable
private fun VisitActions(canLog: Boolean, isMine: Boolean, onLog: () -> Unit, onMine: () -> Unit, onDirections: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (canLog) WideButton(stringResource(R.string.gv_log), onLog, Modifier.fillMaxWidth(), icon = CumbreIcons.Plus)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (canLog) WideButton(
            stringResource(if (isMine) R.string.gv_mine else R.string.gv_make_mine), onMine, Modifier.weight(1f), look = WideButtonLook.Soft, enabled = !isMine,
            icon = if (isMine) CumbreIcons.Check else CumbreIcons.House
        )
        WideButton(stringResource(R.string.gv_directions), onDirections, Modifier.weight(1f), look = WideButtonLook.Soft, icon = CumbreIcons.Directions)
    }
}

@Composable
private fun ShareRow(s: VisitShare, top: Int, diary: GymDiary, gymId: Long) = Row(
    Modifier.fillMaxWidth().heightIn(min = 42.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
) {
    val color = if (s.isColor) diary.colorOf(gymId, s.key) ?: MaterialTheme.colorScheme.onSurfaceVariant else gradeBarColor(s.key)
    val bold = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    Text(if (s.isColor) CatalogLabels.holdColor(s.key) else s.key.uppercase(), Modifier.weight(0.5f), color = MaterialTheme.colorScheme.onBackground, style = bold)
    ShareBar(s.count, top, color, Modifier.weight(1f))
    Text("${s.count}", color = MaterialTheme.colorScheme.onBackground, style = bold)
}

/** Un día de entreno; en el mío, tocarlo lo abre para corregirlo. */
@Composable
private fun DayRow(d: GymSummaryDay, onEdit: (() -> Unit)?) = Row(
    Modifier.fillMaxWidth().then(if (onEdit != null) Modifier.clickable(role = Role.Button, onClick = onEdit) else Modifier).heightIn(min = 52.dp).padding(vertical = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
) {
    val own = GymBreakdown.withoutBoards(d.items)
    val onBoards = GymBreakdown.boardCount(d.items)
    val rest = d.ascents - onBoards
    val detail = listOfNotNull(
        if (rest > 0) pluralStringResource(R.plurals.gv_ascents, rest, rest) else null,
        if (onBoards > 0) stringResource(R.string.gv_on_boards, onBoards) else null,
        gymProjects(d.items)
    ).joinToString(" · ").ifEmpty { stringResource(R.string.gv_none_that_day) }
    TwoLines(dayLabel(d.date), detail, Modifier.weight(1f))
    GradePill(GymBreakdown.maxGrade(own))
    if (onEdit != null) Icon(CumbreIcons.Pencil, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** «mié 18 nov 2026» en el idioma del móvil; si la fecha no se entiende, el texto tal cual. */
internal fun dayLabel(iso: String): String =
    runCatching { LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.getDefault())) }.getOrDefault(iso)
