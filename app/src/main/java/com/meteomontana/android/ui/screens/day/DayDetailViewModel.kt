package com.meteomontana.android.ui.screens.day

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.DayForecast
import com.meteomontana.android.domain.model.Forecast
import com.meteomontana.android.domain.model.HourForecast
import com.meteomontana.android.domain.util.DayHours
import com.meteomontana.android.domain.util.HourRun
import com.meteomontana.android.domain.util.nowInSpain
import com.meteomontana.android.ui.screens.weather.ForecastTarget
import com.meteomontana.android.ui.screens.weather.PlaceForecast
import com.meteomontana.android.util.AppText
import com.meteomontana.android.util.toUserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val DAYS = 7

/** Un día visto desde ahora: sus horas y su mejor rato. */
data class DayView(val day: DayForecast, val hours: List<HourForecast>, val best: HourRun?, val now: String)

sealed interface DayDetailUiState {
    data object Loading : DayDetailUiState
    /** [place] null = donde está la persona. */
    data class Loaded(val place: String?, val forecast: Forecast, val index: Int, val view: DayView) : DayDetailUiState {
        val days: List<DayForecast> get() = forecast.days.take(DAYS)

    }
    data class Error(val message: String) : DayDetailUiState
}

/** Un día hora a hora, de una escuela o de donde se está, y los otros días de la semana sin salir de la página. */
@HiltViewModel
class DayDetailViewModel @Inject constructor(savedStateHandle: SavedStateHandle, private val placeForecast: PlaceForecast) : ViewModel() {
    private val schoolId: String? = savedStateHandle.get<String>("schoolId")?.takeIf { it.isNotBlank() }
    private val spot: ForecastTarget.Spot? = savedStateHandle.get<String>("lat")?.toDoubleOrNull()?.let { lat ->
        savedStateHandle.get<String>("lon")?.toDoubleOrNull()?.let { lon -> ForecastTarget.Spot(lat, lon) }
    }
    private val firstDay: Int = savedStateHandle.get<String>("dayIndex")?.toIntOrNull() ?: 0

    private val _state = MutableStateFlow<DayDetailUiState>(DayDetailUiState.Loading)
    val state: StateFlow<DayDetailUiState> = _state.asStateFlow()

    init { load() }

    fun load() {
        _state.value = DayDetailUiState.Loading
        viewModelScope.launch {
            _state.value = try {
                val target = schoolId?.let(ForecastTarget::School) ?: spot ?: error("Sin destino: falta schoolId o lat/lon")
                val forecast = placeForecast(target)
                if (forecast.days.isEmpty()) DayDetailUiState.Error(AppText.get(R.string.day_detail_no_data))
                else loaded(forecast, firstDay.coerceIn(0, minOf(DAYS, forecast.days.size) - 1))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DayDetailUiState.Error(e.toUserMessage())
            }
        }
    }

    fun choose(index: Int) {
        val now = _state.value as? DayDetailUiState.Loaded ?: return
        if (index in now.days.indices) _state.value = loaded(now.forecast, index)
    }

    private fun loaded(forecast: Forecast, index: Int): DayDetailUiState.Loaded {
        val day = forecast.days[index]
        val hours = DayHours.of(forecast.hours, day.date)
        val now = nowInSpain()
        return DayDetailUiState.Loaded(forecast.schoolName.takeIf { schoolId != null }, forecast, index, DayView(day, hours, DayHours.best(hours, now, forecast.lat, forecast.lon), now))
    }
}
