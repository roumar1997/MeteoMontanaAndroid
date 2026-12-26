package com.meteomontana.android.ui.screens.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.meteomontana.android.R
import com.meteomontana.android.domain.usecase.journal.ClimbCharts
import com.meteomontana.android.domain.usecase.journal.RockFilter
import com.meteomontana.android.ui.icons.CumbreIcons

/** «Todo»: roca y rocódromo juntos. Cada número abre su lado. */
@Composable
internal fun AllStats(m: ProfilePageModel, ui: ProfileStatsUi) {
    val gym = m.gym.summary
    val known = m.gym.summaryKnown
    val rockLog = m.journal.rock
    val facts = remember(rockLog) { rockLog.facts(RockFilter()) }
    val lines = remember(rockLog) { rockLog.lines(RockFilter()) }
    val rock = { ui.scope = StatsScope.ROCK }
    val indoor = { ui.scope = StatsScope.GYM }
    // Un día en cada sitio cuenta aparte, como siempre.
    if (known) (facts.days + gym.sessions).let { PanelTitle(pluralStringResource(R.plurals.ps_days, it, it)) }
    Column(Modifier.padding(top = 5.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TilePair(
            { DataTile(CumbreIcons.Mountain, "${facts.days}", stringResource(R.string.pf_days_rock), it, rock) },
            { DataTile(CumbreIcons.Calendar, if (known) "${gym.sessions}" else "—", stringResource(R.string.ps_sessions), it, indoor) }
        )
        TilePair(
            { DataTile(CumbreIcons.DoubleCheck, "${facts.ascents}", stringResource(R.string.pf_ascents_rock), it, rock) },
            { DataTile(CumbreIcons.DoubleCheck, if (known) "${gym.ascents}" else "—", stringResource(R.string.ps_gym_ascents), it, indoor) }
        )
        TilePair(
            { DataTile(CumbreIcons.Medal, facts.maxGrade?.uppercase() ?: "—", stringResource(R.string.ps_rock_max), it, rock) },
            { DataTile(CumbreIcons.Medal, gym.maxGrade?.uppercase()?.takeIf { known } ?: "—", stringResource(R.string.ps_gym_max), it, indoor) }
        )
    }
    val columns = remember(lines, gym.items) { ClimbCharts.allGradeColumns(lines, gym.items) }
    if (columns.isEmpty()) return
    val grade = ui.allGrade?.takeIf { g -> columns.any { it.key == g } } ?: columns.last().key
    PanelTitle(stringResource(if (m.person.own) R.string.ps_grades_own else R.string.ps_grades_other))
    HintText(stringResource(R.string.pf_touch_grade), Modifier.fillMaxWidth())
    ColumnChart(columns.map { ChartColumn(it.key, columnLabel(it.key), it.count, gradeBarColor(it.key)) }, grade, { ui.allGrade = it })
    val total = columns.first { it.key == grade }.count
    val onRock = ClimbCharts.inColumn(lines, grade).size
    val name = if (grade == ClimbCharts.EASY) stringResource(R.string.pf_easy_or_less) else grade.uppercase()
    PanelTitle("$name · ${pluralStringResource(R.plurals.pf_ascents_count, total, total)}")
    PanelLine(stringResource(R.string.ps_split, onRock, total - onRock))
}
