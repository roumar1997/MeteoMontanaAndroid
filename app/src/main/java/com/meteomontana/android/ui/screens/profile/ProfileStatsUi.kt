package com.meteomontana.android.ui.screens.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.usecase.journal.RockDay
import com.meteomontana.android.domain.usecase.journal.RockFilter
import com.meteomontana.android.domain.usecase.journal.RockLog
import com.meteomontana.android.domain.util.GradeSpan

internal enum class StatsTab { GRADES, MONTHS, PLACES, DATA, BOARDS, COLORS }

/** Roca y rocódromo juntos, o cada uno con sus apartados. */
internal enum class StatsScope { ALL, ROCK, GYM }

internal const val BOULDER = "BOULDER"
internal const val ROUTE = "ROUTE"

/** Lo que la persona tiene elegido en Estadísticas. Sobrevive a salir y volver. */
@Stable
internal class ProfileStatsUi(
    scope: StatsScope = StatsScope.ROCK, rockTab: StatsTab = StatsTab.GRADES, gymTab: StatsTab = StatsTab.GRADES, discipline: String = BOULDER,
    filter: RockFilter = RockFilter()
) {
    var scope by mutableStateOf(scope)
    var rockTab by mutableStateOf(rockTab)
    var gymTab by mutableStateOf(gymTab)
    var discipline by mutableStateOf(discipline)

    /** Año, día y grados que se miran en roca. */
    var filter by mutableStateOf(filter)
        private set
    val year: String? get() = filter.year
    var allGrade by mutableStateOf<String?>(null)
    var grade by mutableStateOf<String?>(null)
    var gymGrade by mutableStateOf<String?>(null)
    var month by mutableStateOf<String?>(null)
    var gymMonth by mutableStateOf<String?>(null)

    /** Lo hecho de la modalidad elegida, con los filtros puestos. */
    fun pick(rock: RockLog, filter: RockFilter = this.filter): List<JournalSession> = rock.lines(filter, discipline)

    fun choose(discipline: String) { this.discipline = discipline; grade = null; month = null }

    fun chooseYear(year: String?) = narrow(filter.inYear(year))

    fun tapGrade(grade: String) = narrow(filter.tapGrade(grade))

    fun anyGrade() = narrow(filter.anyGrade())

    fun anyDay() = narrow(filter.onDay(null))

    /** El panel se queda con lo de ese día, a la vista entero: si solo hizo vías, se enseñan las vías. */
    fun chooseDay(day: RockDay) {
        narrow(filter.onDay(day.day))
        if (day.entries.none { it.discipline == discipline }) day.entries.firstOrNull()?.let { discipline = it.discipline }
        rockTab = StatsTab.GRADES
    }

    private fun narrow(next: RockFilter) { filter = next; grade = null; month = null }
}

@Composable
internal fun rememberProfileStatsUi(gym: Boolean = false): ProfileStatsUi = rememberSaveable(
    saver = listSaver(
        save = { listOf(it.scope.name, it.rockTab.name, it.gymTab.name, it.discipline, it.year, it.filter.day, it.filter.grades.from, it.filter.grades.to) },
        restore = {
            ProfileStatsUi(
                StatsScope.valueOf(it[0]!!), StatsTab.valueOf(it[1]!!), StatsTab.valueOf(it[2]!!), it[3]!!, RockFilter(it[4], it[5], GradeSpan(it[6], it[7]))
            )
        }
    )
) { ProfileStatsUi(if (gym) StatsScope.GYM else StatsScope.ROCK) }
