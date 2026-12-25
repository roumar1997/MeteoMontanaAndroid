package com.meteomontana.android.ui.screens.weather

import com.meteomontana.android.domain.model.ScoredSchools
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.FavoriteSchool
import com.meteomontana.android.domain.model.Forecast
import com.meteomontana.android.domain.model.UserLocation
import com.meteomontana.android.domain.port.LocationProvider
import com.meteomontana.android.domain.usecase.blocks.GetBlocksUseCase
import com.meteomontana.android.domain.usecase.favorites.GetMyFavoritesUseCase
import com.meteomontana.android.util.toUserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Una escuela elegida en Tiempo. Sin ninguna elegida se mira el tiempo de donde está la persona. */
data class WeatherPlace(val id: String, val name: String)

/** Por qué no hay previsión que enseñar. */
sealed interface WeatherProblem {
    data object NoPermission : WeatherProblem
    data object NoFix : WeatherProblem
    data class Failed(val message: String) : WeatherProblem
}

data class WeatherUiState(
    val favorites: List<FavoriteSchool> = emptyList(),
    /** Null = «Tu ubicación». */
    val place: WeatherPlace? = null,
    val me: UserLocation? = null,
    val forecast: Forecast? = null,
    val problem: WeatherProblem? = null,
    val onMap: ScoredSchools = ScoredSchools(),
    /** Piedras, parkings y sectores de la escuela elegida. */
    val stones: List<Block> = emptyList(),
    /** Sube cada vez que se elige un sitio, también el mismo: el mapa vuelve a él aunque se hubiera movido. */
    val picks: Int = 0
)

/**
 * Pestaña Tiempo: la previsión de un sitio y lo que se pinta en su mapa. Cambiar de sitio anula lo que se estuviera pidiendo,
 * y lo que ya se ha visto se enseña al momento mientras llega lo nuevo. Un fallo nunca borra lo que hay en pantalla.
 */
@HiltViewModel
class WeatherViewModel @Inject constructor(
    private val placeForecast: PlaceForecast,
    private val getMyFavorites: GetMyFavoritesUseCase,
    private val getBlocks: GetBlocksUseCase,
    private val scoredSchools: ScoredSchoolsSource,
    private val locationProvider: LocationProvider
) : ViewModel() {
    private val _state = MutableStateFlow(WeatherUiState())
    val state: StateFlow<WeatherUiState> = _state.asStateFlow()

    /** Lo último visto de cada sitio (clave null = donde estás). */
    private val seen = mutableMapOf<String?, Forecast>()
    private var placeJob: Job? = null
    private var aroundJob: Job? = null

    /** Al entrar en la pestaña, y al volver a ella: el sitio elegido se queda como estaba. */
    fun refresh() {
        loadPlace(_state.value.place)
        aroundJob?.cancel()
        aroundJob = viewModelScope.launch {
            launch { attempt { getMyFavorites() }?.let { list -> _state.update { it.copy(favorites = list.distinctBy { f -> f.id }) } } }
            scoredSchools.load().collect { fresh ->
                // La copia del móvil viene sin notas: no apaga las que ya se ven.
                _state.update { s -> s.copy(onMap = if (fresh.scores.isEmpty()) fresh.copy(scores = s.onMap.scores) else fresh) }
            }
        }
    }

    fun choose(place: WeatherPlace?) {
        _state.update { it.copy(picks = it.picks + 1) }
        if (place?.id == _state.value.place?.id && _state.value.forecast != null) return
        _state.update {
            it.copy(place = place, forecast = seen[place?.id], problem = null, stones = place?.let { p -> getBlocks.cached(p.id) }.orEmpty())
        }
        loadPlace(place)
    }

    fun retry() {
        _state.update { it.copy(problem = null) }
        loadPlace(_state.value.place)
    }

    private fun loadPlace(place: WeatherPlace?) {
        placeJob?.cancel()
        placeJob = viewModelScope.launch {
            if (place == null) return@launch loadHere()
            launch { attempt { getBlocks(place.id) }?.let { blocks -> _state.update { it.copy(stones = blocks) } } }
            show(place.id, ForecastTarget.School(place.id))
        }
    }

    private suspend fun loadHere() {
        if (!locationProvider.hasPermission()) {
            _state.update { it.copy(me = null, forecast = null, problem = WeatherProblem.NoPermission) }
            return
        }
        val me = attempt { locationProvider.current() } ?: _state.value.me
        if (me == null) {
            _state.update { it.copy(problem = WeatherProblem.NoFix.takeIf { _ -> _state.value.forecast == null }) }
            return
        }
        _state.update { it.copy(me = me) }
        show(null, ForecastTarget.Spot(me.lat, me.lon))
    }

    private suspend fun show(key: String?, target: ForecastTarget) {
        try {
            val forecast = placeForecast(target)
            seen[key] = forecast
            _state.update { it.copy(forecast = forecast, problem = null) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(problem = if (it.forecast == null) WeatherProblem.Failed(e.toUserMessage()) else null) }
        }
    }

    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
