package com.meteomontana.android.ui.presence

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.core.ui.R
import com.meteomontana.android.domain.chat.PlaceChatLog
import com.meteomontana.android.domain.model.SchoolPresence
import com.meteomontana.android.domain.model.presence.PresencePlace
import com.meteomontana.android.domain.model.presence.TooFarFromPlaceException
import com.meteomontana.android.domain.port.AuthService
import com.meteomontana.android.domain.port.LocationProvider
import com.meteomontana.android.domain.usecase.presence.ClearPlacePresenceUseCase
import com.meteomontana.android.domain.usecase.presence.GetPlacePresenceUseCase
import com.meteomontana.android.domain.usecase.presence.MarkPlacePresenceUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Un aviso corto para quien usa la app. */
data class PresenceNotice(@StringRes val text: Int, val arg: Int? = null)

data class PresenceUiState(
    val people: List<SchoolPresence> = emptyList(),
    val here: Boolean = false,
    val busy: Boolean = false,
    /** Ya se sabe quién hay (o falló): hasta entonces no se pinta «nadie». */
    val loaded: Boolean = false,
    val myUid: String? = null,
    val notice: PresenceNotice? = null
)

/** «Aquí» de una escuela o un rocódromo. Se marca pulsando, nunca solo, y con la ubicación del móvil delante. */
@HiltViewModel
class PlacePresenceViewModel @Inject constructor(
    private val getPresence: GetPlacePresenceUseCase,
    private val markPresence: MarkPlacePresenceUseCase,
    private val clearPresence: ClearPlacePresenceUseCase,
    private val location: LocationProvider,
    private val chats: PlaceChatLog,
    auth: AuthService
) : ViewModel() {
    private val _state = MutableStateFlow(PresenceUiState(myUid = auth.currentUid()))
    val state: StateFlow<PresenceUiState> = _state.asStateFlow()

    private var place: PresencePlace? = null
    private var name = ""

    fun load(place: PresencePlace, name: String) {
        this.place = place
        this.name = name
        viewModelScope.launch { refresh(place, updateSelf = true) }
    }

    fun hasLocationPermission() = location.hasPermission()

    fun toggle() {
        val target = place ?: return
        if (_state.value.busy) return
        val wasHere = _state.value.here
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val notice = if (wasHere) clear(target) else mark(target)
            val done = notice.text == R.string.here_on || notice.text == R.string.here_off
            _state.update { it.copy(busy = false, notice = notice, here = if (done) !wasHere else wasHere) }
            // Lo que se acaba de hacer manda: la lista puede llegar un poco por detrás.
            refresh(target, updateSelf = !done)
        }
    }

    fun noticeShown() = _state.update { it.copy(notice = null) }

    fun locationDenied() = _state.update { it.copy(notice = PresenceNotice(R.string.here_no_location)) }

    private suspend fun mark(target: PresencePlace): PresenceNotice = attempt(R.string.here_error_mark) {
        val at = location.current() ?: return@attempt PresenceNotice(R.string.here_no_location)
        try {
            markPresence.execute(target, at.lat, at.lon)
            chats.join(target, name, System.currentTimeMillis())
            PresenceNotice(R.string.here_on)
        } catch (e: TooFarFromPlaceException) {
            PresenceNotice(R.string.here_too_far, e.place.radiusKm)
        }
    }

    private suspend fun clear(target: PresencePlace): PresenceNotice = attempt(R.string.here_error_clear) {
        clearPresence.execute(target)
        PresenceNotice(R.string.here_off)
    }

    private suspend fun attempt(@StringRes error: Int, block: suspend () -> PresenceNotice): PresenceNotice =
        try { block() } catch (e: CancellationException) { throw e } catch (_: Exception) { PresenceNotice(error) }

    private suspend fun refresh(target: PresencePlace, updateSelf: Boolean) {
        try {
            val people = getPresence.execute(target)
            _state.update { s ->
                s.copy(people = people, loaded = true, here = if (updateSelf) s.myUid != null && people.any { it.uid == s.myUid } else s.here)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            _state.update { it.copy(loaded = true, notice = it.notice ?: PresenceNotice(R.string.here_error_load)) }
        }
    }
}
