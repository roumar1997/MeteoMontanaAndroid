package com.meteomontana.android.ui.screens.gyms

import com.meteomontana.android.R
import com.meteomontana.android.util.AppText
import kotlin.coroutines.cancellation.CancellationException
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.model.gym.Gym
import com.meteomontana.android.domain.usecase.gym.GetCachedGymsUseCase
import com.meteomontana.android.domain.usecase.gym.GetGymFavoritesUseCase
import com.meteomontana.android.domain.usecase.gym.GetGymUseCase
import com.meteomontana.android.domain.usecase.gym.RecordGymSessionUseCase
import com.meteomontana.android.domain.usecase.gym.SetGymFavoriteUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class GymDetailState(
    val gym: Gym? = null,
    val loadFailed: Boolean = false,
    val favorite: Boolean = false,
    /** Ya hay entreno apuntado hoy en este rocódromo. */
    val trainedToday: Boolean = false,
    /** Algo que no se ha podido guardar, ya en palabras de la persona. */
    val failure: String? = null
)

/** Ficha de un rocódromo: la ficha (de la copia local al instante), el favorito y «Quién va hoy». */
@HiltViewModel
class GymDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getCachedGyms: GetCachedGymsUseCase,
    private val getGym: GetGymUseCase,
    private val getFavorites: GetGymFavoritesUseCase,
    private val setFavorite: SetGymFavoriteUseCase,
    private val recordSession: RecordGymSessionUseCase
) : ViewModel() {

    val gymId: Long = savedStateHandle.get<String>("gymId")?.toLongOrNull() ?: -1L

    private val _state = MutableStateFlow(
        GymDetailState(gym = getCachedGyms().firstOrNull { it.id == gymId }, trainedToday = recordSession.hasSessionToday(gymId))
    )
    val state: StateFlow<GymDetailState> = _state

    /** Ya ha tocado la estrella: lo que llegue tarde del servidor no la cambia. */
    private var favoriteTouched = false

    init { load() }

    /** La copia local ya pinta la ficha; el servidor la refresca (precio, horario, verificación). */
    fun load() {
        _state.update { it.copy(loadFailed = false) }
        viewModelScope.launch {
            attempt { getGym.execute(gymId) }
                .onSuccess { g -> _state.update { it.copy(gym = g) } }
                .onFailure { _state.update { s -> s.copy(loadFailed = s.gym == null) } }
        }
        viewModelScope.launch {
            attempt { getFavorites.execute() }.onSuccess { ids -> if (!favoriteTouched) _state.update { it.copy(favorite = gymId in ids) } }
        }
    }

    /** Marcar «Aquí» ya apunta el entreno en el servidor: se relee para que el botón lo refleje. */
    fun hereMarked() {
        viewModelScope.launch {
            attempt { recordSession.refresh() }.onSuccess { refreshTrained() }
        }
    }

    /** Tras cerrar la hoja de entreno: relee si hoy ya hay sesión apuntada en este rocódromo. */
    fun refreshTrained() = _state.update { it.copy(trainedToday = recordSession.hasSessionToday(gymId)) }

    /** Quita el entreno de hoy con todo lo que tenga apuntado. Funciona sin red. */
    fun removeTodaysSession() {
        viewModelScope.launch {
            attempt { recordSession.undo(gymId) }.onFailure { _state.update { it.copy(failure = AppText.get(R.string.gp_train_failed)) } }
            refreshTrained()
        }
    }

    fun toggleFavorite() {
        val now = !_state.value.favorite
        favoriteTouched = true
        _state.update { it.copy(favorite = now) }
        viewModelScope.launch {
            attempt { setFavorite.execute(gymId, now) }
                .onFailure { _state.update { s -> s.copy(favorite = !now, failure = AppText.get(R.string.gp_favorite_failed)) } }
        }
    }

    fun failureSeen() = _state.update { it.copy(failure = null) }

    /** Como `runCatching`, pero salir de la pantalla no cuenta como un fallo. */
    private suspend fun <T> attempt(block: suspend () -> T): Result<T> = runCatching { block() }.onFailure { if (it is CancellationException) throw it }
}
