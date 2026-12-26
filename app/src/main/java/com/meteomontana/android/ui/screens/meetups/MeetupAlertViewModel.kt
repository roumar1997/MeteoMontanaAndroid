package com.meteomontana.android.ui.screens.meetups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.MeetupAlertState
import com.meteomontana.android.domain.port.LocationProvider
import com.meteomontana.android.domain.usecase.meetups.GetMeetupAlertUseCase
import com.meteomontana.android.domain.usecase.meetups.SetMeetupAlertUseCase
import com.meteomontana.android.domain.usecase.profile.GetMyProfileUseCase
import com.meteomontana.android.util.AppText
import com.meteomontana.android.util.toUserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** De qué quedadas se quiere un aviso. En los campos nulos (y sin días), «cualquiera». */
data class MeetupAlertForm(
    val enabled: Boolean = false, val days: Set<String> = emptySet(), val discipline: String? = null, val privacy: String? = null,
    val schoolId: String? = null, val schoolName: String? = null, val maxDistanceKm: Int? = null
)

data class MeetupAlertUi(
    val loading: Boolean = true,
    /** Sin saber lo que hay guardado no se enseña nada: guardar encima lo borraría. */
    val error: String? = null,
    val form: MeetupAlertForm? = null,
    /** Todos los días elegidos han pasado ya: así como está, el aviso no puede saltar. */
    val daysExpired: Boolean = false,
    val isWoman: Boolean = false,
    val saving: Boolean = false,
    val saved: Boolean = false,
    val failure: String? = null,
    /** Lo que hay guardado en el servidor. */
    val stored: MeetupAlertForm? = null
) {
    /** Apagados y sin encender, lo demás no cuenta. */
    val changed: Boolean get() = stored != null && !saved && form != stored && (form?.enabled == true || stored.enabled)
}

/** Avisos de quedadas nuevas. La pantalla se cierra cuando el servidor los ha guardado, no antes. */
@HiltViewModel
class MeetupAlertViewModel @Inject constructor(
    private val getAlert: GetMeetupAlertUseCase,
    private val setAlert: SetMeetupAlertUseCase,
    private val getMyProfile: GetMyProfileUseCase,
    private val location: LocationProvider
) : ViewModel() {
    private val _state = MutableStateFlow(MeetupAlertUi())
    val state: StateFlow<MeetupAlertUi> = _state.asStateFlow()
    private var stored: MeetupAlertState? = null

    init { load() }

    fun load() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val alert = getAlert.execute()
                stored = alert
                val chosen = alert.days()
                val ahead = chosen.filter { it >= LocalDate.now().toString() }.toSet()
                _state.update { it.copy(loading = false, form = alert.form(ahead), stored = alert.form(ahead), daysExpired = chosen.isNotEmpty() && ahead.isEmpty()) }
                val gender = attempt { getMyProfile().gender }
                _state.update { it.copy(isWoman = gender == WOMAN) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.toUserMessage()) }
            }
        }
    }

    fun edit(change: MeetupAlertForm.() -> MeetupAlertForm) = _state.update { it.copy(form = it.form?.change()) }

    /** Apagarlos se guarda en el momento; encenderlos, con «Guardar», después de elegir. */
    fun setEnabled(on: Boolean) {
        edit { copy(enabled = on) }
        if (!on && stored?.enabled == true) store(closeWhenDone = false) { setAlert.execute(enabled = false) }
    }

    fun save() {
        val f = _state.value.form ?: return
        store(closeWhenDone = true) {
            val here = if (f.maxDistanceKm == null) null else here() ?: throw NoLocation()
            setAlert.execute(
                enabled = f.enabled, daysCsv = f.days.sorted().joinToString(",").ifEmpty { null }, schoolId = f.schoolId, discipline = f.discipline,
                privacy = f.privacy, maxDistanceKm = f.maxDistanceKm, userLat = here?.first, userLon = here?.second
            )
        }
    }

    fun dismissFailure() = _state.update { it.copy(failure = null) }

    private fun store(closeWhenDone: Boolean, send: suspend () -> MeetupAlertState) {
        if (_state.value.saving) return
        _state.update { it.copy(saving = true, failure = null) }
        viewModelScope.launch {
            try {
                stored = send()
                _state.update { it.copy(saving = false, saved = closeWhenDone, stored = it.form) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // El interruptor vuelve a decir la verdad; lo elegido no se pierde.
                _state.update { s -> s.copy(saving = false, failure = e.message(), form = if (closeWhenDone) s.form else s.form?.copy(enabled = stored?.enabled == true)) }
            }
        }
    }

    /** Por distancia se mide desde donde estoy; sin GPS vale el último sitio guardado. Sin ninguno, el servidor avisaría de todas. */
    private suspend fun here(): Pair<Double, Double>? {
        val now = attempt { location.current() }
        val lat = now?.lat ?: stored?.userLat ?: return null
        val lon = now?.lon ?: stored?.userLon ?: return null
        return lat to lon
    }

    private fun Exception.message(): String = when {
        this is NoLocation -> AppText.get(R.string.meetup_alert_no_location)
        message?.contains("GENDER_REQUIRED") == true -> AppText.get(R.string.meetups_view_model_v4_para_filtrar_por_no_mixto)
        else -> toUserMessage()
    }

    private class NoLocation : Exception()

    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private companion object { const val WOMAN = "WOMAN" }
}

private fun MeetupAlertState.days(): List<String> = daysCsv.orEmpty().split(",").map { it.trim() }.filter { it.isNotEmpty() }

private fun MeetupAlertState.form(days: Set<String>) = MeetupAlertForm(enabled, days, discipline, privacy, schoolId, schoolName, maxDistanceKm)
