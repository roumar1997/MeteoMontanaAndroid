package com.meteomontana.android.ui.screens.gyms

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.model.gym.Gym
import com.meteomontana.android.domain.model.gym.GymFilters
import com.meteomontana.android.domain.model.gym.GymListItem
import com.meteomontana.android.domain.model.gym.GymOrigin
import com.meteomontana.android.domain.model.gym.GymTrainingPeriod
import com.meteomontana.android.domain.usecase.gym.FilterGymsUseCase
import com.meteomontana.android.domain.usecase.gym.GetCachedGymsUseCase
import com.meteomontana.android.domain.usecase.gym.GetGymFavoritesUseCase
import com.meteomontana.android.domain.usecase.gym.GetGymsUseCase
import com.meteomontana.android.domain.usecase.gym.GymTrainingUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.daysUntil

/** Un rocódromo del selector con lo que se enseña debajo del nombre (distancia, «tu rocódromo» o «hace 2 semanas»). */
data class PickerEntry(val gym: Gym, val distanceKm: Double?, val daysAgo: Int? = null, val isTop: Boolean = false)

data class GymPickerState(
    val query: String = "",
    val results: List<PickerEntry> = emptyList(),
    val favorites: List<PickerEntry> = emptyList(),
    val recents: List<PickerEntry> = emptyList(),
    val nearby: List<PickerEntry> = emptyList()
)

/** Selector de rocódromo para apuntar un entreno: favoritos, recientes y cercanos arriba; con texto, los que coinciden. */
@HiltViewModel
class GymPickerViewModel @Inject constructor(
    getCached: GetCachedGymsUseCase,
    private val getGyms: GetGymsUseCase,
    private val getFavorites: GetGymFavoritesUseCase,
    private val training: GymTrainingUseCase,
    private val filterGyms: FilterGymsUseCase
) : ViewModel() {
    private var all: List<Gym> = getCached()
    private var origin: GymOrigin? = null
    private var favoriteIds: Set<Long> = emptySet()
    private val _state = MutableStateFlow(GymPickerState())
    val state: StateFlow<GymPickerState> = _state

    init {
        recompute()
        viewModelScope.launch {
            runCatching { getGyms.execute() }.onSuccess { all = it; recompute() }
            runCatching { getFavorites.execute() }.onSuccess { favoriteIds = it; recompute() }
        }
    }

    fun setOrigin(lat: Double?, lon: Double?) { origin = if (lat != null && lon != null) GymOrigin(lat, lon) else null; recompute() }

    fun search(q: String) { _state.update { it.copy(query = q) }; recompute() }

    private fun recompute() {
        val q = _state.value.query
        val items = filterGyms(all, GymFilters(query = q), origin, favoriteIds)
        if (q.isNotBlank()) { _state.update { it.copy(results = items.take(20).map(::entry)) }; return }
        val byId = items.associateBy { it.gym.id }
        val today = training.today()
        val sessions = training.summary(GymTrainingPeriod.YEAR, today).sessions
        val topId = sessions.groupingBy { it.gymId }.eachCount().maxByOrNull { it.value }?.key
        val favs = favoriteIds.mapNotNull { byId[it] }.sortedBy { it.distanceKm ?: Double.MAX_VALUE }
        val recents = sessions.sortedByDescending { it.date }.distinctBy { it.gymId }
            .filter { it.gymId !in favoriteIds }.take(4)
            .mapNotNull { s -> byId[s.gymId]?.let { PickerEntry(it.gym, it.distanceKm, daysAgo = s.date.daysUntil(today), isTop = it.gym.id == topId) } }
        val used = favs.map { it.gym.id }.toSet() + recents.map { it.gym.id }.toSet()
        val nearby = items.filter { it.gym.id !in used }.take(6)
        _state.update { s ->
            s.copy(
                results = emptyList(), favorites = favs.map { entry(it, it.gym.id == topId) }, recents = recents,
                nearby = nearby.map(::entry)
            )
        }
    }

    private fun entry(i: GymListItem, top: Boolean = false) = PickerEntry(i.gym, i.distanceKm, isTop = top)
}
