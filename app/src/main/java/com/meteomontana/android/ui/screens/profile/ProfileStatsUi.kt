package com.meteomontana.android.ui.screens.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.meteomontana.android.domain.model.JournalSession

internal enum class StatsTab { GRADES, MONTHS, PLACES, DATA, BOARDS, COLORS }

internal const val BOULDER = "BOULDER"
internal const val ROUTE = "ROUTE"

/** Lo que la persona tiene elegido en Estadísticas. Sobrevive a salir y volver. */
@Stable
internal class ProfileStatsUi(
    gym: Boolean = false, rockTab: StatsTab = StatsTab.GRADES, gymTab: StatsTab = StatsTab.GRADES, discipline: String = BOULDER, year: String? = null
) {
    var gym by mutableStateOf(gym)
    var rockTab by mutableStateOf(rockTab)
    var gymTab by mutableStateOf(gymTab)
    var discipline by mutableStateOf(discipline)

    /** null = todo el diario. */
    var year by mutableStateOf(year)
    var grade by mutableStateOf<String?>(null)
    var gymGrade by mutableStateOf<String?>(null)
    var month by mutableStateOf<String?>(null)
    var gymMonth by mutableStateOf<String?>(null)

    /** Lo hecho de la modalidad y el año elegidos. */
    fun pick(done: List<JournalSession>): List<JournalSession> = inYear(done).filter { it.discipline == discipline }

    fun inYear(done: List<JournalSession>): List<JournalSession> = year.let { y -> if (y == null) done else done.filter { it.date.startsWith(y) } }

    fun choose(discipline: String) { this.discipline = discipline; grade = null; month = null }

    fun chooseYear(year: String?) { this.year = year; grade = null; month = null }
}

@Composable
internal fun rememberProfileStatsUi(gym: Boolean = false): ProfileStatsUi = rememberSaveable(
    saver = listSaver(
        save = { listOf(it.gym, it.rockTab.name, it.gymTab.name, it.discipline, it.year) },
        restore = { ProfileStatsUi(it[0] as Boolean, StatsTab.valueOf(it[1] as String), StatsTab.valueOf(it[2] as String), it[3] as String, it[4] as String?) }
    )
) { ProfileStatsUi(gym) }
