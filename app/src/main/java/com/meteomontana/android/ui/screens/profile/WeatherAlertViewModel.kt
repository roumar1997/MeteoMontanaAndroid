package com.meteomontana.android.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.R
import com.meteomontana.android.data.saved.CachedSchoolsRepository
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.model.SchoolAlerts
import com.meteomontana.android.domain.model.WeekendAlert
import com.meteomontana.android.domain.port.LocationProvider
import com.meteomontana.android.domain.usecase.profile.GetSchoolAlertsUseCase
import com.meteomontana.android.domain.usecase.profile.GetWeekendAlertUseCase
import com.meteomontana.android.domain.usecase.profile.UpdateSchoolAlertsUseCase
import com.meteomontana.android.domain.usecase.profile.UpdateWeekendAlertUseCase
import com.meteomontana.android.domain.usecase.schools.SchoolLinesExplorer
import com.meteomontana.android.util.AppText
import com.meteomontana.android.util.toUserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class WeatherAlertState(
    val loading: Boolean = true,
    /** Sin saber lo que hay guardado no se enseña nada: guardar encima lo borraría. */
    val error: String? = null,
    val alert: WeekendAlert? = null,
    /** null = este servidor todavía no tiene estos avisos: no se ofrecen. */
    val schools: SchoolAlerts? = null,
    val names: Map<String, String> = emptyMap(),
    val results: List<School> = emptyList(),
    val saving: Boolean = false,
    val saved: Boolean = false,
    val failure: String? = null
) {
    val nearby: Boolean get() = alert?.mode.equals(NEARBY, ignoreCase = true)

    companion object {
        const val NEARBY = "NEARBY"
        const val SCHOOLS = "SCHOOLS"
        const val MAX_SCHOOLS = 3
        const val DEFAULT_RADIUS = 50
        const val DEFAULT_THRESHOLD = 70
    }
}

/** Avisos del tiempo: comparar escuelas para el fin de semana, buen rato hoy, vuelve a estar seca y mucho viento. */
@HiltViewModel
class WeatherAlertViewModel @Inject constructor(
    private val getWeekendAlert: GetWeekendAlertUseCase,
    private val updateWeekendAlert: UpdateWeekendAlertUseCase,
    private val getSchoolAlerts: GetSchoolAlertsUseCase,
    private val updateSchoolAlerts: UpdateSchoolAlertsUseCase,
    private val cachedSchools: CachedSchoolsRepository,
    private val location: LocationProvider
) : ViewModel() {
    private val _state = MutableStateFlow(WeatherAlertState())
    val state: StateFlow<WeatherAlertState> = _state.asStateFlow()
    private var catalog: List<School> = emptyList()
    private var savedSchools: SchoolAlerts? = null

    init { load() }

    fun load() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val alert = getWeekendAlert()
                savedSchools = attempt { getSchoolAlerts() }
                _state.update { it.copy(loading = false, alert = alert, schools = savedSchools) }
                // Los nombres son un adorno: sin ellos las escuelas elegidas siguen elegidas.
                catalog = attempt { cachedSchools.load() }.orEmpty()
                _state.update { s -> s.copy(names = catalog.associate { it.id to it.name }) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.toUserMessage()) }
            }
        }
    }

    fun edit(change: WeekendAlert.() -> WeekendAlert) = _state.update { it.copy(alert = it.alert?.change()) }

    fun editSchools(change: SchoolAlerts.() -> SchoolAlerts) = _state.update { it.copy(schools = it.schools?.change()) }

    fun toggleDay(day: Int) = edit { copy(alertDays = if (day in alertDays) alertDays - day else (alertDays + day).sorted()) }

    fun setNearby(on: Boolean) = edit {
        if (on) copy(mode = WeatherAlertState.NEARBY, radiusKm = radiusKm ?: WeatherAlertState.DEFAULT_RADIUS) else copy(mode = WeatherAlertState.SCHOOLS)
    }

    fun search(query: String) {
        val q = SchoolLinesExplorer.fold(query)
        val chosen = _state.value.alert?.schoolIds.orEmpty()
        _state.update { s -> s.copy(results = if (q.length < MIN_QUERY) emptyList() else catalog.filter { it.id !in chosen && q in SchoolLinesExplorer.fold(it.name) }.take(MAX_RESULTS)) }
    }

    fun add(id: String) {
        _state.update { it.copy(results = emptyList()) }
        edit { if (schoolIds.size >= WeatherAlertState.MAX_SCHOOLS || id in schoolIds) this else copy(schoolIds = schoolIds + id) }
    }

    fun remove(id: String) = edit { copy(schoolIds = schoolIds - id) }

    fun save() {
        val alert = _state.value.alert ?: return
        if (_state.value.saving) return
        val nearby = _state.value.nearby
        val missing = when {
            !alert.enabled -> null
            !nearby && alert.schoolIds.isEmpty() -> R.string.weekend_alert_screen_v4_elige_al_menos_una_escuela
            alert.alertDays.isEmpty() -> R.string.weekend_alert_screen_v4_elige_al_menos_un_dia
            else -> null
        }
        if (missing != null) return _state.update { it.copy(failure = AppText.get(missing)) }
        _state.update { it.copy(saving = true, failure = null) }
        viewModelScope.launch {
            try {
                val placed = if (nearby) alert.fromHere() else alert.copy(radiusKm = null, lat = null, lon = null)
                if (placed == null) {
                    _state.update { it.copy(saving = false, failure = AppText.get(R.string.weekend_alert_screen_v4_no_pudimos_obtener_tu_ubicacion)) }
                    return@launch
                }
                updateWeekendAlert(placed)
                _state.value.schools?.takeIf { it != savedSchools }?.let { savedSchools = updateSchoolAlerts(it) }
                _state.update { it.copy(saving = false, saved = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, failure = e.toUserMessage()) }
            }
        }
    }

    /** Por cercanía se mide desde donde estoy al guardar; sin GPS vale el último sitio, y sin ninguno no se puede. */
    private suspend fun WeekendAlert.fromHere(): WeekendAlert? {
        val here = attempt { location.current() }
        val lat = here?.lat ?: lat
        val lon = here?.lon ?: lon
        return if (lat == null || lon == null) null else copy(lat = lat, lon = lon)
    }

    fun dismissFailure() = _state.update { it.copy(failure = null) }

    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private companion object {
        const val MIN_QUERY = 2
        const val MAX_RESULTS = 20
    }
}
