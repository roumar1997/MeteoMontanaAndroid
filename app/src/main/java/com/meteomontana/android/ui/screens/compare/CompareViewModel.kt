package com.meteomontana.android.ui.screens.compare

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.port.LocationProvider
import com.meteomontana.android.domain.usecase.schools.GetSchoolByIdUseCase
import com.meteomontana.android.domain.usecase.weather.ComparedSchool
import com.meteomontana.android.domain.usecase.weather.SchoolComparison
import com.meteomontana.android.domain.usecase.forecast.GetForecastUseCase
import com.meteomontana.android.domain.util.Geo
import com.meteomontana.android.util.toUserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

data class CompareState(
    val loading: Boolean = true,
    val schools: List<ComparedSchool> = emptyList(),
    /** Escuelas cuya previsión no se ha podido traer: las demás se comparan igual. */
    val missing: Int = 0,
    /** Por qué, si no ha llegado ninguna. */
    val error: String? = null
)

/** Compara dos o tres escuelas elegidas en la lista. */
@HiltViewModel
class CompareViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val getForecast: GetForecastUseCase,
    private val getSchool: GetSchoolByIdUseCase,
    private val location: LocationProvider
) : ViewModel() {
    private val ids = saved.get<String>("ids").orEmpty().split(",").filter { it.isNotBlank() }
    private val _state = MutableStateFlow(CompareState())
    val state: StateFlow<CompareState> = _state.asStateFlow()

    init { load() }

    fun load() {
        _state.update { it.copy(loading = it.schools.isEmpty(), error = null) }
        viewModelScope.launch {
            val results = coroutineScope { ids.map { id -> async { attempt { compared(id) } } }.awaitAll() }
            val schools = results.mapNotNull { it.getOrNull() }
            _state.value = CompareState(
                loading = false, schools = schools, missing = results.size - schools.size,
                error = if (schools.isEmpty()) results.firstNotNullOfOrNull { it.exceptionOrNull() }?.toUserMessage().orEmpty() else null
            )
        }
    }

    private suspend fun compared(id: String): ComparedSchool = coroutineScope {
        val rock = async { attempt { getSchool(id) }.getOrNull()?.rockType }
        val here = async { attempt { location.current() }.getOrNull() }
        val forecast = getForecast(id)
        SchoolComparison.of(forecast, rock.await(), here.await()?.let { Geo.haversineKm(it.lat, it.lon, forecast.lat, forecast.lon) })
    }

    private suspend fun <T> attempt(block: suspend () -> T): Result<T> = runCatching { block() }.onFailure { if (it is CancellationException) throw it }
}
