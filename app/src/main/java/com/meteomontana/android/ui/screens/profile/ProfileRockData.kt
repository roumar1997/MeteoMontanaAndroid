package com.meteomontana.android.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.usecase.journal.ClimbCharts
import com.meteomontana.android.domain.usecase.journal.GoalCalculator
import com.meteomontana.android.domain.usecase.journal.JournalStatsCalculator
import com.meteomontana.android.ui.components.floating.FitText
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.components.okColor
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.navigation.Destination
import com.meteomontana.android.ui.theme.Mono
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.util.AppText
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

/** «Datos» en roca: los números grandes y, debajo, cómo va el año. */
@Composable
internal fun RockData(m: ProfilePageModel, ui: ProfileStatsUi, go: (Destination) -> Unit) = Column(
    Modifier.padding(top = 11.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
) {
    val uid = m.person.uidOrNull
    val done = ui.inYear(m.journal.done)
    val facts = remember(done) { ClimbCharts.facts(done) }
    var days by remember { mutableStateOf(false) }
    YearPill(JournalStatsCalculator.availableYears(m.journal.done), ui)
    if (m.person.own) YearGoalTile { go(Destination.YearGoal) }
    TilePair(
        { DataTile(CumbreIcons.DoubleCheck, facts.ascents.toString(), stringResource(R.string.pf_ascents_rock), it) { go(Destination.JournalEntries(uid = uid)) } },
        { DataTile(CumbreIcons.Calendar, facts.days.toString(), stringResource(R.string.pf_days_rock), it) { days = true } }
    )
    TilePair(
        { DataTile(CumbreIcons.Gauge, String.format(Locale.getDefault(), "%.1f", facts.perDay), stringResource(R.string.pf_per_day), it) },
        { DataTile(CumbreIcons.Mountain, facts.schools.toString(), stringResource(R.string.pf_schools), it) { go(Destination.JournalSchools(uid)) } }
    )
    TilePair(
        { DataTile(CumbreIcons.Medal, facts.maxGrade?.uppercase() ?: "—", stringResource(if (m.person.own) R.string.pf_your_max else R.string.pf_their_max), it) { go(Destination.JournalEntries("grade-max", uid)) } },
        { DataTile(CumbreIcons.Flag, m.journal.projects.size.toString(), stringResource(R.string.pf_projects), it) { go(Destination.Projects(uid)) } }
    )
    TilePair(
        { DataTile(CumbreIcons.Bolt, "${facts.flashPercent} %", stringResource(R.string.pf_flash), it) },
        { DataTile(CumbreIcons.Eye, "${facts.onsightPercent} %", stringResource(R.string.pf_onsight), it) }
    )
    SeasonBlocks(m, ui, done)
    if (m.person.own) ShareStatsButton(ui, done)
    if (days) RockDaysSheet(m, done, go) { days = false }
}

@Composable
private fun TilePair(a: @Composable (Modifier) -> Unit, b: @Composable (Modifier) -> Unit) =
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        a(Modifier.weight(1f).fillMaxHeight()); b(Modifier.weight(1f).fillMaxHeight())
    }

@Composable
internal fun DataTile(icon: ImageVector, value: String, label: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) = Row(
    modifier.clip(RoundedCornerShape(15.dp)).background(MaterialTheme.colorScheme.surface)
        .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).heightIn(min = 52.dp).padding(horizontal = 11.dp, vertical = 7.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
) {
    Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
    Column(Modifier.weight(1f)) {
        FitText(value, MaterialTheme.colorScheme.onBackground, TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 18.sp))
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 12.sp, lineHeight = 14.sp))
    }
}

/** Rachas, trimestres, el mejor mes y el año frente al anterior. */
@Composable
private fun SeasonBlocks(m: ProfilePageModel, ui: ProfileStatsUi, done: List<JournalSession>) {
    if (done.isEmpty()) return
    val today = LocalDate.now().toString()
    val summary = remember(done) { JournalStatsCalculator.summary(done, m.journal.entries, today) }
    val progress = remember(done) { JournalStatsCalculator.progression(done, today) }
    if (progress.maxGradePerQuarter.isNotEmpty()) {
        PanelTitle(stringResource(R.string.pf_quarters))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            progress.maxGradePerQuarter.takeLast(5).forEach { (q, g) ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface).padding(vertical = 9.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    com.meteomontana.android.ui.components.GradePill(g)
                    FitText(quarterLabel(q), MaterialTheme.colorScheme.onSurfaceVariant, tinyMono())
                }
            }
        }
    }
    PanelTitle(stringResource(R.string.pf_weeks))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        progress.weeksOut.forEach { out ->
            Box(Modifier.weight(1f).height(18.dp).clip(RoundedCornerShape(5.dp)).background(if (out) okColor() else MaterialTheme.colorScheme.surface))
        }
    }
    val weeks = progress.weeksOut.count { it }
    PanelLine(stringResource(if (m.person.own) R.string.pf_weeks_own else R.string.pf_weeks_other, weeks, progress.weeksOut.size))
    if (summary.currentStreakWeeks > 0) PanelLine(pluralStringResource(R.plurals.pf_streak, summary.currentStreakWeeks, summary.currentStreakWeeks))
    summary.bestMonth?.let { best ->
        Text(
            stringResource(R.string.pf_best_month, monthName(best), summary.bestMonthCount), color = MaterialTheme.colorScheme.onSurfaceVariant, style = lineStyle(),
            modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { ui.chooseYear(best.take(4)); ui.month = best; ui.rockTab = StatsTab.MONTHS }
        )
    }
    if (summary.projectsFallen > 0) PanelLine(pluralStringResource(R.plurals.pf_projects_fallen, summary.projectsFallen, summary.projectsFallen))
    ui.year?.let { YearVersus(m.journal.done, it) }
}

/** «Q3 '26» en los dos idiomas: tercer trimestre. */
private fun quarterLabel(key: String): String = AppText.get(R.string.pf_quarter, key.substringAfter("-Q"), key.take(4).takeLast(2))

@Composable
private fun PanelLine(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = lineStyle())

private fun lineStyle() = TextStyle(fontFamily = Sans, fontSize = 13.sp, lineHeight = 18.sp)

private fun tinyMono() = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 10.sp, platformStyle = NoFontPadding)

@Composable
private fun YearVersus(done: List<JournalSession>, year: String) {
    val c = remember(done, year) { year.toIntOrNull()?.let { GoalCalculator.compareYears(done, year) } } ?: return
    if (c.previousAscents == 0) return
    PanelTitle(stringResource(R.string.pf_versus, c.year, (c.year.toInt() - 1).toString()))
    listOf(
        stringResource(R.string.goal_ascents) to ("${c.ascents}" to "${c.previousAscents}"),
        stringResource(R.string.goal_days) to ("${c.days}" to "${c.previousDays}"),
        stringResource(R.string.pf_max) to ((c.maxGrade?.uppercase() ?: "—") to (c.previousMaxGrade?.uppercase() ?: "—"))
    ).forEach { (label, values) ->
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, style = lineStyle())
            Text(values.first, color = MaterialTheme.colorScheme.onBackground, style = lineStyle().copy(fontWeight = FontWeight.Bold))
            Text("  ·  ${values.second}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = lineStyle())
        }
    }
}

/** El objetivo del año: cuánto lleva, o la invitación a ponerse uno. */
@Composable
private fun YearGoalTile(onClick: () -> Unit) {
    val vm: YearGoalViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { vm.load(); onPauseOrDispose {} }
    if (!state.loaded) return
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(MaterialTheme.colorScheme.surface).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.pf_goal_title, state.year), Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground,
                style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            )
            Text(
                stringResource(if (state.goal == null) R.string.pf_goal_set else R.string.pf_edit), color = MaterialTheme.colorScheme.primary,
                style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            )
            Icon(CumbreIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        }
        state.progress?.let { GoalLines(it) }
    }
}

/** Todos los días que ha escalado en roca; al tocar uno se ve qué hizo. */
@Composable
private fun RockDaysSheet(m: ProfilePageModel, done: List<JournalSession>, go: (Destination) -> Unit, onDismiss: () -> Unit) {
    val days = remember(done) { done.groupBy { it.date }.toSortedMap(compareByDescending { it }).toList() }
    var open by remember { mutableStateOf<String?>(null) }
    FloatingSheet(stringResource(if (m.person.own) R.string.pf_days_own else R.string.pf_days_other), onDismiss) {
        days.forEachIndexed { i, (day, list) ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { open = day.takeIf { it != open } }.heightIn(min = 46.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(shortDay(day), Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp))
                Text(pluralStringResource(R.plurals.pf_ascents_count, list.size, list.size), color = MaterialTheme.colorScheme.onSurfaceVariant, style = lineStyle())
                Icon(if (open == day) CumbreIcons.ChevronUp else CumbreIcons.ChevronDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
            if (open == day) list.forEach { e ->
                val info = m.journal.info[e.id]
                AscentRow(e, info, e.schoolId?.takeIf { info?.deleted != true }?.let { id ->
                    { onDismiss(); go(Destination.SchoolDetail(id, via = e.blockName, viaId = e.lineId)) }
                }, detail = ascentPlace(e, info, withDate = false))
            }
        }
    }
}

@Composable
private fun ShareStatsButton(ui: ProfileStatsUi, done: List<JournalSession>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val label = stringResource(if (ui.discipline == ROUTE) R.string.pf_routes else R.string.pf_boulders)
    WideButton(stringResource(R.string.pf_share_stats), {
        val today = LocalDate.now().toString()
        val list = done.filter { it.discipline == ui.discipline }
        val summary = JournalStatsCalculator.summary(list, done, today)
        scope.launch {
            com.meteomontana.android.ui.share.shareStatsAsImage(
                context = context, periodLabel = ui.year?.let { AppText.get(R.string.stats_screen_v3_mi_en_roca, it) } ?: AppText.get(R.string.stats_screen_v3_mi_diario_en_roca),
                disciplineLabel = label, summary = summary, maxGrade = summary.pyramid.firstOrNull()?.first, progression = JournalStatsCalculator.progression(list, today)
            )
        }
    }, Modifier.fillMaxWidth().padding(top = 6.dp), look = WideButtonLook.Soft, icon = CumbreIcons.Share)
}
