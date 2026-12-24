package com.meteomontana.android.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.model.JournalStats
import com.meteomontana.android.domain.repository.AchievementRarity
import com.meteomontana.android.domain.usecase.journal.Achievement
import com.meteomontana.android.domain.usecase.journal.AchievementsCalculator
import com.meteomontana.android.domain.usecase.journal.GetAchievementRarityUseCase
import com.meteomontana.android.domain.usecase.journal.Diary
import com.meteomontana.android.domain.usecase.journal.SchoolPlace
import com.meteomontana.android.domain.usecase.journal.SyncMyAchievementsUseCase
import com.meteomontana.android.domain.usecase.journal.ViaCatalogInfo
import com.meteomontana.android.domain.util.ClimbedSchool
import com.meteomontana.android.domain.util.SchoolBubbles
import com.meteomontana.android.domain.util.SchoolSpot
import com.meteomontana.android.ui.screens.weather.ScoredSchools
import com.meteomontana.android.ui.screens.weather.ScoredSchoolsSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** El diario en roca de una persona con todo lo que hace falta para pintarlo. */
data class ProfileJournalState(
    val loading: Boolean = true,
    /** No se pudo traer y no hay nada que enseñar. */
    val failed: Boolean = false,
    /** Cada línea una vez, lo más reciente primero. */
    val entries: List<JournalSession> = emptyList(),
    /** Con las repeticiones, para los logros y los días. */
    val logged: List<JournalSession> = emptyList(),
    /** Foto, piedra, sector y grado de ahora de cada apunte. */
    val info: Map<String, ViaCatalogInfo> = emptyMap(),
    val places: ScoredSchools = ScoredSchools(),
    val climbed: List<ClimbedSchool> = emptyList(),
    val achievements: List<Achievement> = emptyList(),
    /** Cuánta gente tiene cada logro; null = aún no se sabe. */
    val rarity: AchievementRarity? = null
) {
    /** Lo hecho, lo más reciente primero. */
    val done: List<JournalSession> = Diary.done(entries)
    val projects: List<JournalSession> = Diary.projects(entries)

    /** null mientras no se sepa. */
    val stats: JournalStats? = if (loading || failed) null else Diary.stats(entries, info)

    /** El grado que tiene hoy la vía; si ya no está en el catálogo, el que se apuntó. */
    fun gradeOf(e: JournalSession): String? = Diary.gradeOf(e, info)
}

/** Trae el diario de una persona (o el mío) una vez; las pantallas filtran y cuentan con lo que hay aquí. */
@HiltViewModel
class ProfileJournalViewModel @Inject constructor(
    private val diary: DiarySource,
    private val schools: ScoredSchoolsSource,
    private val getRarity: GetAchievementRarityUseCase,
    private val syncAchievements: SyncMyAchievementsUseCase
) : ViewModel() {
    private val _state = MutableStateFlow(ProfileJournalState())
    val state: StateFlow<ProfileJournalState> = _state.asStateFlow()

    private var uid: String? = null
    private var job: Job? = null
    private var synced: Set<String> = emptySet()

    /** [uid] null = el mío. Volver a llamarlo refresca sin vaciar lo que se ve. */
    fun load(uid: String?): Job {
        if (uid != this.uid) _state.value = ProfileJournalState()
        this.uid = uid
        job?.cancel()
        return viewModelScope.launch {
            if (_state.value.places.schools.isEmpty()) launch { loadPlaces() }
            if (_state.value.rarity == null) launch { attempt { getRarity() }?.let { r -> _state.update { it.copy(rarity = r) } } }
            val logged = attempt { diary.logged(uid) }
            if (logged == null) {
                _state.update { it.copy(loading = false, failed = it.entries.isEmpty()) }
                return@launch
            }
            val entries = Diary.clean(logged)
            _state.update { it.copy(loading = false, failed = false, entries = entries, logged = logged).counted() }
            shareAchievements()
            attempt { diary.info(entries) }?.let { info -> _state.update { it.copy(info = info) } }
        }.also { job = it }
    }

    private suspend fun loadPlaces() = schools.load().collect { places ->
        _state.update { it.copy(places = places).counted() }
        shareAchievements()
    }

    private fun ProfileJournalState.counted(): ProfileJournalState = copy(
        climbed = SchoolBubbles.climbed(entries, places.schools.map { SchoolSpot(it.id, it.name, it.lat, it.lon) }),
        achievements = AchievementsCalculator.compute(logged, places.schools.associate { it.id to SchoolPlace(it.region, it.country) }, LocalDate.now().toString())
    )

    /** Los míos se apuntan en el servidor cuando cambian; si falla, se repite la próxima vez que se abra el perfil. */
    private suspend fun shareAchievements() {
        val s = _state.value
        if (uid != null || s.entries.isEmpty() || s.places.schools.isEmpty()) return
        val mine = s.achievements.filter { it.unlocked }
        val ids = mine.map { it.id }.toSet()
        if (ids != synced && attempt { syncAchievements(mine) } != null) synced = ids
    }

    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
