package com.meteomontana.android.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.usecase.journal.ClimbCharts
import com.meteomontana.android.domain.usecase.journal.JournalStatsCalculator
import com.meteomontana.android.ui.components.GradePill
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.FitText
import com.meteomontana.android.ui.components.floating.FloatingSegment
import com.meteomontana.android.ui.components.floating.PillFlow
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.components.floating.floatingCardColor
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.navigation.Destination
import com.meteomontana.android.ui.screens.schools.explore.rowTitle
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.terraFillColor
import com.meteomontana.android.util.CalendarLabels
import java.time.LocalDate

private val PanelRadius = 20.dp

/** Un trozo de la tarjeta blanca de Estadísticas. Va por trozos para que las listas largas no se pinten enteras. */
@Composable
internal fun PanelSlice(first: Boolean = false, last: Boolean = false, content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().background(
        floatingCardColor(),
        RoundedCornerShape(if (first) PanelRadius else 0.dp, if (first) PanelRadius else 0.dp, if (last) PanelRadius else 0.dp, if (last) PanelRadius else 0.dp)
    ).padding(horizontal = 11.dp).padding(top = if (first) 9.dp else 0.dp, bottom = if (last) 16.dp else 0.dp),
    content = content
)

/** Todo lo que va dentro de la tarjeta de Estadísticas: roca o rocódromo, y en cada uno sus apartados. */
internal fun LazyListScope.statsPanel(m: ProfilePageModel, ui: ProfileStatsUi, go: (Destination) -> Unit) {
    val scope = if (m.gymsOn) ui.scope else StatsScope.ROCK
    item(key = "stats_top") { StatsTop(m, ui, scope) }
    when (scope) {
        StatsScope.ALL -> item(key = "all") { PanelSlice { AllStats(m, ui) } }
        StatsScope.ROCK -> rockStats(m, ui, go)
        StatsScope.GYM -> gymStats(m, ui, go)
    }
    item(key = "stats_end") { PanelSlice(last = true) { Spacer(Modifier.height(4.dp)) } }
}

@Composable
private fun StatsTop(m: ProfilePageModel, ui: ProfileStatsUi, scope: StatsScope) = PanelSlice(first = true) {
    if (m.gymsOn) PaperSegmented(
        listOf(
            FloatingSegment(StatsScope.ALL, stringResource(R.string.ps_all)),
            FloatingSegment(StatsScope.ROCK, stringResource(R.string.pf_rock_n, m.stats?.blockCount ?: m.journal.done.size)),
            FloatingSegment(StatsScope.GYM, stringResource(R.string.pf_gym_n, m.gym.summary.ascents))
        ), scope
    ) { ui.scope = it }
    if (scope == StatsScope.ALL) return@PanelSlice
    val gym = scope == StatsScope.GYM
    val tabs = if (gym) listOf(StatsTab.GRADES, StatsTab.MONTHS, StatsTab.PLACES, StatsTab.BOARDS, StatsTab.COLORS)
    else listOf(StatsTab.GRADES, StatsTab.MONTHS, StatsTab.PLACES, StatsTab.DATA)
    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        tabs.forEach { t -> IconTab(t, gym, on = t == if (gym) ui.gymTab else ui.rockTab, Modifier.weight(1f)) { if (gym) ui.gymTab = t else ui.rockTab = t } }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
}

/** Dos opciones dentro de una tarjeta: la misma cápsula de arriba, sobre papel. */
@Composable
internal fun <T> PaperSegmented(options: List<FloatingSegment<T>>, selected: T, modifier: Modifier = Modifier, onSelect: (T) -> Unit) =
    Row(modifier.fillMaxWidth().clip(CircleShape).background(MaterialTheme.colorScheme.surface).padding(3.dp)) {
        options.forEach { o ->
            val on = o.key == selected
            Box(
                Modifier.weight(1f).clip(CircleShape).background(if (on) terraFillColor() else Color.Transparent)
                    .selectable(on, role = Role.Tab) { onSelect(o.key) }.heightIn(min = 34.dp).padding(horizontal = 6.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                FitText(
                    o.label, if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, platformStyle = NoFontPadding)
                )
            }
        }
    }

@Composable
private fun IconTab(tab: StatsTab, gym: Boolean, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val (icon, label) = tab.look(gym)
    val tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier.selectable(on, role = Role.Tab, onClick = onClick).padding(top = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        FitText(stringResource(label), tint, TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, platformStyle = NoFontPadding))
        Box(Modifier.padding(top = 3.dp).fillMaxWidth().height(2.5.dp).background(if (on) MaterialTheme.colorScheme.primary else Color.Transparent))
    }
}

private fun StatsTab.look(gym: Boolean): Pair<ImageVector, Int> = when (this) {
    StatsTab.GRADES -> CumbreIcons.Bars to R.string.pf_tab_grades
    StatsTab.MONTHS -> CumbreIcons.Calendar to R.string.pf_tab_months
    StatsTab.PLACES -> CumbreIcons.Mountain to if (gym) R.string.pf_tab_gyms else R.string.pf_tab_schools
    StatsTab.DATA -> CumbreIcons.Hash to R.string.pf_tab_data
    StatsTab.BOARDS -> CumbreIcons.Grid to R.string.pf_tab_boards
    StatsTab.COLORS -> CumbreIcons.Palette to R.string.pf_tab_colors
}

private fun LazyListScope.rockStats(m: ProfilePageModel, ui: ProfileStatsUi, go: (Destination) -> Unit) {
    val done = m.journal.done
    if (done.isEmpty()) {
        item(key = "rock_empty") { PanelSlice { PanelMessage(m) } }
        return
    }
    when (ui.rockTab) {
        StatsTab.MONTHS -> rockMonths(m, ui, go)
        StatsTab.PLACES -> rockSchools(m, ui, go)
        StatsTab.DATA -> item(key = "rock_data") { PanelSlice { RockData(m, ui, go) } }
        else -> rockGrades(m, ui, go)
    }
}

@Composable
private fun PanelMessage(m: ProfilePageModel) = PanelNote(
    stringResource(
        when {
            m.journal.loading -> R.string.pf_loading
            m.journal.failed -> R.string.pf_load_failed
            m.person.own -> R.string.pf_empty_own
            else -> R.string.pf_empty_other
        }
    )
)

@Composable
internal fun PanelNote(text: String) = Text(
    text, Modifier.fillMaxWidth().padding(vertical = 26.dp, horizontal = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
    style = TextStyle(fontFamily = Sans, fontSize = 14.sp, lineHeight = 20.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
)

/** Bloques o vías, de cuándo y de qué grados, y a la derecha qué se puede tocar. */
@Composable
private fun RockFilters(m: ProfilePageModel, ui: ProfileStatsUi, hint: Int?, go: (Destination) -> Unit) {
    val inYear = ui.filter.on(m.journal.done)
    HintedPills(hint?.let { stringResource(it) }, Modifier.fillMaxWidth().padding(top = 11.dp)) {
        ChoicePill(stringResource(R.string.pf_boulders_n, inYear.count { it.discipline == BOULDER }), ui.discipline == BOULDER, { ui.choose(BOULDER) })
        ChoicePill(stringResource(R.string.pf_routes_n, inYear.count { it.discipline == ROUTE }), ui.discipline == ROUTE, { ui.choose(ROUTE) })
        FilterPills(m, ui, go)
    }
}

/** Pastillas con su pista a la derecha. Con letra grande la pista no se corta: baja a su propia línea. */
@Composable
private fun HintedPills(hint: String?, modifier: Modifier, pills: @Composable () -> Unit) =
    Layout(listOf({ PillFlow(content = pills) }, { if (hint != null) HintText(hint) }), modifier) { (pillsSlot, hintSlot), constraints ->
        val gap = 6.dp.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val left = pillsSlot.first().measure(loose)
        val beside = constraints.maxWidth - left.width - gap
        val below = hintSlot.any { it.maxIntrinsicWidth(Constraints.Infinity) > beside }
        val right = hintSlot.firstOrNull()?.measure(if (below) loose else loose.copy(maxWidth = beside))
        val height = if (right == null) left.height else if (below) left.height + gap + right.height else maxOf(left.height, right.height)
        layout(constraints.maxWidth, height) {
            left.placeRelative(0, if (below) 0 else (height - left.height) / 2)
            right?.placeRelative(constraints.maxWidth - right.width, if (below) left.height + gap else (height - right.height) / 2)
        }
    }

@Composable
internal fun HintText(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant,
    style = TextStyle(fontFamily = Sans, fontSize = 12.5.sp, textAlign = androidx.compose.ui.text.style.TextAlign.End, platformStyle = NoFontPadding)
)

@Composable
internal fun PanelTitle(text: String, modifier: Modifier = Modifier) = Text(text, modifier.padding(top = 10.dp, bottom = 4.dp), style = rowTitle(17))

private fun LazyListScope.rockGrades(m: ProfilePageModel, ui: ProfileStatsUi, go: (Destination) -> Unit) {
    val picked = ui.pick(m.journal.done)
    val columns = ClimbCharts.gradeColumns(picked)
    val day = ui.filter.day
    // De un día se ve todo lo que hizo; un grado, solo si se toca.
    val grade = ui.grade?.takeIf { g -> columns.any { it.key == g } } ?: if (day == null) columns.lastOrNull()?.key else null
    item(key = "rock_grades") {
        PanelSlice {
            RockFilters(m, ui, R.string.pf_touch_grade, go)
            if (columns.isEmpty()) PanelNote(stringResource(R.string.pf_nothing_here))
            else ColumnChart(columns.map { ChartColumn(it.key, columnLabel(it.key), it.count, gradeBarColor(it.key)) }, grade, { ui.grade = it }, Modifier.padding(top = 8.dp))
            if (grade != null) PanelTitle(gradeHeading(grade, columns.first { it.key == grade }.count, ui.discipline))
            else if (day != null && picked.isNotEmpty()) PanelTitle("${shortDay(day)} · ${countOf(picked.size, ui.discipline)}")
        }
    }
    if (grade != null) ascents(ClimbCharts.inColumn(picked, grade), m, go) else if (day != null) ascents(ClimbCharts.inMonth(picked, day), m, go)
}

@Composable
private fun gradeHeading(grade: String, count: Int, discipline: String): String {
    val name = if (grade == ClimbCharts.EASY) stringResource(R.string.pf_easy_or_less) else grade.uppercase()
    return "$name · ${countOf(count, discipline)}"
}

@Composable
private fun countOf(count: Int, discipline: String): String =
    pluralStringResource(if (discipline == ROUTE) R.plurals.pf_routes_count else R.plurals.pf_boulders_count, count, count)

/** Las filas de lo hecho; tocar una la abre en su escuela. */
private fun LazyListScope.ascents(list: List<JournalSession>, m: ProfilePageModel, go: (Destination) -> Unit) = itemsIndexed(list, key = { _, e -> e.id }) { i, e ->
    PanelSlice {
        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        val info = m.journal.info[e.id]
        AscentRow(e, info, e.schoolId?.takeIf { info?.deleted != true }?.let { id -> { go(Destination.SchoolDetail(id, via = e.blockName, viaId = e.lineId)) } })
    }
}

private fun LazyListScope.rockMonths(m: ProfilePageModel, ui: ProfileStatsUi, go: (Destination) -> Unit) {
    val years = JournalStatsCalculator.availableYears(m.journal.done)
    val year = ui.filter.day?.take(4) ?: ui.year ?: years.first()
    val entries = ui.pick(m.journal.done)
    val months = ClimbCharts.months(entries, year)
    val best = months.indices.filter { months[it] > 0 }.maxByOrNull { months[it] }
    val month = ui.month?.takeIf { it.startsWith(year) } ?: best?.let { "$year-${(it + 1).toString().padStart(2, '0')}" }
    item(key = "rock_months") {
        PanelSlice {
            RockFilters(m, ui, null, go)
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(year, Modifier.weight(1f), style = rowTitle(17))
                HintText(stringResource(R.string.pf_touch_month))
            }
            MonthChart(months, year, month) { ui.month = it }
            if (month != null) PanelTitle("${monthName(month, LocalDate.of(year.toIntOrNull() ?: 2000, 1, 1))} · ${countOf(ClimbCharts.inMonth(entries, month).size, ui.discipline)}")
            else PanelNote(stringResource(R.string.pf_nothing_here))
        }
    }
    if (month != null) ascents(ClimbCharts.inMonth(entries, month), m, go)
}

/** Los doce meses de [year], con su inicial debajo. */
@Composable
internal fun MonthChart(counts: List<Int>, year: String, selected: String?, onSelect: (String) -> Unit) = ColumnChart(
    counts.mapIndexed { i, n -> ChartColumn("$year-${(i + 1).toString().padStart(2, '0')}", CalendarLabels.monthsShort()[i].take(1).uppercase(), n, MaterialTheme.colorScheme.primary) },
    selected, onSelect, Modifier.padding(top = 4.dp), fade = true
)

private fun LazyListScope.rockSchools(m: ProfilePageModel, ui: ProfileStatsUi, go: (Destination) -> Unit) {
    val schools = JournalStatsCalculator.progression(ui.filter.on(m.journal.done), LocalDate.now().toString()).perSchool
    val top = schools.firstOrNull()?.second ?: 1
    val uid = m.person.uidOrNull
    item(key = "rock_schools_filter") {
        PanelSlice {
            Box(Modifier.padding(top = 11.dp)) { PillFlow { FilterPills(m, ui, go) } }
            if (schools.isEmpty()) PanelNote(stringResource(R.string.pf_nothing_here))
        }
    }
    itemsIndexed(schools.take(MAX_PLACES), key = { _, s -> "school_${s.first}" }) { i, (name, count, max) ->
        PanelSlice {
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            PlaceRow(name, count, top, max) { go(Destination.JournalSectors(name, uid)) }
        }
    }
    item(key = "rock_schools_all") {
        PanelSlice { WideButton(pluralStringResource(R.plurals.pf_see_schools, schools.size, schools.size), { go(Destination.JournalSchools(uid)) }, Modifier.fillMaxWidth().padding(top = 8.dp), look = WideButtonLook.Soft) }
    }
}

internal const val MAX_PLACES = 12

/** Una escuela o un rocódromo: nombre, barra según lo que ha hecho allí, cuántos y su máximo. */
@Composable
internal fun PlaceRow(name: String, count: Int, top: Int, maxGrade: String?, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 46.dp).padding(vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(name, color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, platformStyle = NoFontPadding))
        ShareBar(count, top, terraFillColor(), Modifier.fillMaxWidth())
    }
    Text("$count", color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 14.sp))
    Box(Modifier.size(width = 46.dp, height = 22.dp), contentAlignment = Alignment.CenterEnd) { GradePill(maxGrade) }
}
