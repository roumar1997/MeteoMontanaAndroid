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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.gym.AscentEntries
import com.meteomontana.android.domain.model.gym.AscentEntry
import com.meteomontana.android.domain.model.gym.AscentFilter
import com.meteomontana.android.domain.model.gym.AscentKey
import com.meteomontana.android.domain.model.gym.BoardKind
import com.meteomontana.android.domain.model.gym.GymAscentKeys
import com.meteomontana.android.domain.model.gym.GymAscent
import com.meteomontana.android.domain.model.gym.GymBreakdown
import com.meteomontana.android.domain.model.gym.GymSummary
import com.meteomontana.android.domain.model.gym.GymSummaryMonth
import com.meteomontana.android.domain.usecase.journal.ClimbCharts
import com.meteomontana.android.ui.components.GradePill
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.components.okColor
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.navigation.Destination
import com.meteomontana.android.ui.screens.gyms.BoardLogo
import com.meteomontana.android.ui.screens.gyms.boardName
import com.meteomontana.android.ui.screens.gyms.parseHex
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.util.CalendarLabels
import com.meteomontana.android.util.CatalogLabels

/** El rocódromo dentro de Estadísticas: por grado, por mes, por sala, por board y por color. */
internal fun LazyListScope.gymStats(m: ProfilePageModel, ui: ProfileStatsUi, go: (Destination) -> Unit) {
    val s = m.gym.summary
    if (s.ascents == 0) {
        item(key = "gym_empty") {
            PanelSlice {
                PanelNote(stringResource(if (!m.gym.summaryKnown) R.string.pf_load_failed else if (m.person.own) R.string.pf_gym_empty_own else R.string.pf_gym_empty_other))
            }
        }
        return
    }
    when (ui.gymTab) {
        StatsTab.MONTHS -> item(key = "gym_months") { PanelSlice { GymMonths(s, ui) } }
        StatsTab.PLACES -> gymPlaces(m, go)
        StatsTab.BOARDS -> item(key = "gym_boards") { PanelSlice { GymBoards(m, go) } }
        StatsTab.COLORS -> gymColors(m)
        else -> gymGrades(m, ui, go)
    }
}

private fun LazyListScope.gymGrades(m: ProfilePageModel, ui: ProfileStatsUi, go: (Destination) -> Unit) {
    val s = m.gym.summary
    val columns = ClimbCharts.gymGradeColumns(s.items)
    val byColor = GymBreakdown.byColor(s.items).sumOf { it.count }
    val grade = ui.gymGrade ?: columns.lastOrNull { it.count > 0 }?.key
    item(key = "gym_grades") {
        PanelSlice {
            HintText(stringResource(R.string.pf_touch_grade), Modifier.fillMaxWidth().padding(top = 11.dp))
            if (columns.isEmpty()) PanelNote(stringResource(R.string.pf_gym_only_colors))
            else ColumnChart(columns.map { ChartColumn(it.key, columnLabel(it.key), it.count, gradeBarColor(it.key)) }, grade, { ui.gymGrade = it })
            if (grade != null) columns.first { it.key == grade }.count.let { n ->
                PanelTitle("${if (grade == ClimbCharts.EASY) stringResource(R.string.pf_easy_or_less) else grade.uppercase()} · ${pluralStringResource(R.plurals.pf_ascents_count, n, n)}")
            }
        }
    }
    if (grade != null) {
        val keys = GymBreakdown.byGrade(s.items).map { it.first }.filter { ClimbCharts.columnOf(it) == grade }.toSet()
        val rows = AscentEntries.entries(s, AscentFilter.ALL, keys)
        itemsIndexed(rows, key = { i, r -> "g$i${r.gymId}${r.date}${r.key}" }) { i, r ->
            PanelSlice {
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                GymAscentRow(r) { go(if (r.gymId > 0) Destination.GymVisit(r.gymId, m.person.uidOrNull) else Destination.GymBoards(m.person.uidOrNull)) }
            }
        }
    }
    if (byColor > 0) item(key = "gym_by_color") {
        PanelSlice {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { ui.gymTab = StatsTab.COLORS }.padding(vertical = 11.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(CumbreIcons.Palette, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                TwoLines(stringResource(R.string.pf_by_color, byColor), stringResource(R.string.pf_by_color_note), Modifier.weight(1f))
                Icon(CumbreIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** Una ascensión de rocódromo: qué era, dónde y cuándo, y cuántas veces. */
@Composable
internal fun GymAscentRow(r: AscentEntry, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 9.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
) {
    val key = GymAscentKeys.parse(r.key)
    val board = key as? AscentKey.Board
    GradePill(GymAscentKeys.gradeOfKey(r.key))
    val what = when (key) {
        is AscentKey.Board -> r.names.joinToString().ifEmpty { boardName(key.board) }
        is AscentKey.Route -> stringResource(R.string.pf_gym_route)
        else -> stringResource(R.string.pf_gym_block)
    }
    TwoLines(
        what,
        listOfNotNull(
            r.date?.let { shortDay(it) } ?: stringResource(R.string.pf_before), board?.takeIf { r.names.isNotEmpty() }?.let { boardName(it.board) },
            board?.angle?.let { "$it°" }, r.gymName
        ).joinToString(" · "), Modifier.weight(1f)
    )
    Text("×${r.count}", color = MaterialTheme.colorScheme.primary, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 14.sp))
}

@Composable
internal fun TwoLines(title: String, detail: String, modifier: Modifier = Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(title, color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, lineHeight = 18.sp))
    if (detail.isNotEmpty()) Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 12.5.sp, lineHeight = 16.sp))
}

@Composable
private fun GymMonths(s: GymSummary, ui: ProfileStatsUi) {
    val months = s.byMonth
    if (months.isEmpty()) { PanelNote(stringResource(R.string.pf_nothing_here)); return }
    val at = months.indexOfFirst { it.month == ui.gymMonth }.takeIf { it >= 0 } ?: months.indexOfLast { it.ascents > 0 }.coerceAtLeast(0)
    HintText(stringResource(R.string.pf_touch_month), Modifier.fillMaxWidth().padding(top = 11.dp))
    ColumnChart(months.map { ChartColumn(it.month, initial(it), it.ascents, MaterialTheme.colorScheme.primary) }, months[at].month, { ui.gymMonth = it }, fade = true)
    val now = months[at]
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(now.ascents.toString(), color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 34.sp))
        Text(
            pluralStringResource(R.plurals.pf_gym_month, now.ascents, monthName(now.month).lowercase()), color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = TextStyle(fontFamily = Sans, fontSize = 14.sp)
        )
        months.getOrNull(at - 1)?.let { before ->
            val delta = now.ascents - before.ascents
            Text(
                stringResource(if (delta > 0) R.string.pf_more_than else if (delta < 0) R.string.pf_less_than else R.string.pf_same_as, kotlin.math.abs(delta), monthName(before.month).lowercase()),
                color = if (delta > 0) okColor() else MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            )
        }
    }
}

private fun initial(m: GymSummaryMonth): String = m.month.takeLast(2).toIntOrNull()?.let { CalendarLabels.monthsShort().getOrNull(it - 1) }?.take(1)?.uppercase().orEmpty()

private fun LazyListScope.gymPlaces(m: ProfilePageModel, go: (Destination) -> Unit) {
    val gyms = m.gym.summary.byGym.filter { it.ascents > 0 || it.sessions > 0 }
    val top = gyms.maxOfOrNull { it.ascents } ?: 1
    val uid = m.person.uidOrNull
    itemsIndexed(gyms.take(MAX_PLACES), key = { _, g -> "gym_${g.gymId}" }) { i, g ->
        PanelSlice {
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            PlaceRow(g.name ?: stringResource(R.string.pf_gym_unknown), g.ascents, top, g.maxGrade) { go(Destination.GymVisit(g.gymId, uid)) }
        }
    }
    item(key = "gym_places_all") {
        PanelSlice {
            WideButton(stringResource(R.string.pf_gym_all), { go(Destination.GymAscents(uid)) }, Modifier.fillMaxWidth().padding(top = 8.dp), look = WideButtonLook.Soft)
            m.gym.homeGym?.let { home ->
                WideButton(stringResource(if (m.person.own) R.string.pf_home_gym_own else R.string.pf_home_gym_other, home.name), { go(Destination.GymDetail(home.id)) }, Modifier.fillMaxWidth().padding(top = 8.dp), look = WideButtonLook.Soft)
            }
        }
    }
}

@Composable
private fun GymBoards(m: ProfilePageModel, go: (Destination) -> Unit) {
    val uid = m.person.uidOrNull
    BoardKindRows(m.gym.summary.items, uid, go)
    WideButton(stringResource(R.string.pf_boards_all), { go(Destination.GymBoards(uid)) }, Modifier.fillMaxWidth().padding(top = 8.dp), look = WideButtonLook.Soft)
}

/** Cada tablero con lo hecho en él; tocarlo lo abre. */
@Composable
internal fun BoardKindRows(ascents: List<GymAscent>, uid: String?, go: (Destination) -> Unit) {
    val used = GymBreakdown.boardsByKind(ascents).filter { it.first.visible }.toMap()
    BoardKind.selectable.forEachIndexed { i, kind ->
        val items = used[kind].orEmpty()
        val count = items.sumOf { it.count }
        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { go(Destination.GymBoard(kind.wire, uid)) }.heightIn(min = 52.dp).padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            BoardLogo(kind)
            TwoLines(boardName(kind), if (count == 0) stringResource(R.string.pf_board_empty) else pluralStringResource(R.plurals.pf_boulders_count, count, count), Modifier.weight(1f))
            GradePill(GymBreakdown.maxGrade(items))
        }
    }
}

/** Por color de cada sala: lo que se apuntó sin grado. */
private fun LazyListScope.gymColors(m: ProfilePageModel) {
    val colors = GymBreakdown.byColor(m.gym.summary.items)
    if (colors.isEmpty()) {
        item(key = "colors_empty") { PanelSlice { PanelNote(stringResource(R.string.pf_colors_empty)) } }
        return
    }
    val top = colors.maxOf { it.count }
    itemsIndexed(colors, key = { _, c -> "color_${c.key}" }) { i, c ->
        PanelSlice {
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            val color = m.gym.colors[c.key]?.let(::parseHex) ?: MaterialTheme.colorScheme.onSurfaceVariant
            Row(Modifier.fillMaxWidth().heightIn(min = 42.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(18.dp).clip(CircleShape).background(color).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
                Text(CatalogLabels.holdColor(c.key), Modifier.weight(0.6f), color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp))
                ShareBar(c.count, top, color, Modifier.weight(1f))
                Text("${c.count}", color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 14.sp))
            }
        }
    }
}
