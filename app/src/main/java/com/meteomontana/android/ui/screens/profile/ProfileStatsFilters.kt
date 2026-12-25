package com.meteomontana.android.ui.screens.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.usecase.journal.ClimbCharts
import com.meteomontana.android.domain.usecase.journal.JournalStatsCalculator
import com.meteomontana.android.ui.components.GradeSpanPicker
import com.meteomontana.android.ui.components.floating.FloatingPill
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.navigation.Destination
import com.meteomontana.android.ui.theme.Sans

/** Qué parte del diario se mira: el año, un día suelto y unos grados. Valen para todos los apartados de roca. */
@Composable
internal fun FilterPills(m: ProfilePageModel, ui: ProfileStatsUi, go: (Destination) -> Unit) {
    YearPill(JournalStatsCalculator.availableYears(m.journal.done), ui)
    DayPill(m, ui, go)
    GradesPill(ui)
}

/** Con un día elegido, tocarla lo quita. */
@Composable
private fun DayPill(m: ProfilePageModel, ui: ProfileStatsUi, go: (Destination) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val day = ui.filter.day
    FloatingPill(
        day?.let { shortDay(it) } ?: stringResource(R.string.ps_day), { if (day != null) ui.anyDay() else open = true }, active = day != null,
        trailing = if (day != null) CumbreIcons.Close else CumbreIcons.ChevronDown, minHeight = 36.dp
    )
    if (open) RockDaysSheet(m, ui, go) { open = false }
}

@Composable
private fun GradesPill(ui: ProfileStatsUi) {
    var open by remember { mutableStateOf(false) }
    val grades = ui.filter.grades
    FloatingPill(grades.label ?: stringResource(R.string.fl_grade), { open = true }, active = grades.active, trailing = CumbreIcons.ChevronDown, minHeight = 36.dp)
    if (open) FloatingSheet(stringResource(R.string.ps_which_grades), { open = false }) {
        GradeSpanPicker(ClimbCharts.ladder, grades, ui::tapGrade)
        if (grades.active) WideButton(stringResource(R.string.ps_clear), ui::anyGrade, Modifier.fillMaxWidth().padding(top = 10.dp), look = WideButtonLook.Soft)
    }
}

/** Los días que ha escalado en roca; al tocar uno se ve qué hizo y se puede dejar el panel solo con él. */
@Composable
internal fun RockDaysSheet(m: ProfilePageModel, ui: ProfileStatsUi, go: (Destination) -> Unit, onDismiss: () -> Unit) {
    val days = remember(m.journal.done, ui.filter) { ui.filter.days(m.journal.done) }
    var open by remember { mutableStateOf<String?>(null) }
    FloatingSheet(stringResource(if (m.person.own) R.string.pf_days_own else R.string.pf_days_other), onDismiss) {
        if (days.isEmpty()) PanelNote(stringResource(R.string.pf_nothing_here))
        days.forEachIndexed { i, d ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            val on = open == d.day
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { open = d.day.takeIf { !on } }.heightIn(min = 46.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(shortDay(d.day), Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp))
                Text(
                    pluralStringResource(R.plurals.pf_ascents_count, d.entries.size, d.entries.size), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = TextStyle(fontFamily = Sans, fontSize = 13.sp, lineHeight = 18.sp)
                )
                Icon(if (on) CumbreIcons.ChevronUp else CumbreIcons.ChevronDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
            if (!on) return@forEachIndexed
            d.entries.forEach { e ->
                val info = m.journal.info[e.id]
                AscentRow(e, info, e.schoolId?.takeIf { info?.deleted != true }?.let { id ->
                    { onDismiss(); go(Destination.SchoolDetail(id, via = e.blockName, viaId = e.lineId)) }
                }, detail = ascentPlace(e, info, withDate = false))
            }
            WideButton(
                stringResource(R.string.ps_only_day), { ui.chooseDay(d); onDismiss() }, Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp), look = WideButtonLook.Soft
            )
        }
    }
}
