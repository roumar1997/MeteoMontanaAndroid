package com.meteomontana.android.ui.screens.profile

import com.meteomontana.android.domain.usecase.journal.ProfileJournalState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.usecase.journal.GetAchievementRarityUseCase
import com.meteomontana.android.domain.usecase.journal.SyncMyAchievementsUseCase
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
            if (_state.value.rarity == null) launch { attempt { getRarity() }?.let { r -> _state.update { it.rated(r) } } }
            val logged = attempt { diary.logged(uid) }
            if (logged == null) {
                _state.update { it.missed() }
                return@launch
            }
            _state.update { it.received(logged, today()) }
            shareAchievements()
            attempt { diary.info(_state.value.entries) }?.let { info -> _state.update { it.described(info) } }
        }.also { job = it }
    }

    private suspend fun loadPlaces() = schools.load().collect { places ->
        _state.update { it.placed(places, today()) }
        shareAchievements()
    }

    /** Los míos se apuntan en el servidor cuando cambian; si falla, se repite la próxima vez que se abra el perfil. */
    private suspend fun shareAchievements() {
        val s = _state.value
        if (uid != null || s.entries.isEmpty() || s.places.schools.isEmpty()) return
        val mine = s.achievements.filter { it.unlocked }
        val ids = mine.map { it.id }.toSet()
        if (ids != synced && attempt { syncAchievements(mine) } != null) synced = ids
    }

    private fun today(): String = LocalDate.now().toString()

    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
