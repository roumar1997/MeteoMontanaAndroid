package com.meteomontana.android.ui.screens.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.chat.BoardChoice
import com.meteomontana.android.domain.chat.ChatSendables
import com.meteomontana.android.domain.chat.MyLine
import com.meteomontana.android.domain.chat.SchoolChoice
import com.meteomontana.android.domain.model.Meetup
import com.meteomontana.android.domain.port.LocationProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** null en una lista: aún se está cargando. */
data class SendToChatUi(
    val query: String = "",
    val lines: List<MyLine>? = null,
    val schools: List<SchoolChoice>? = null,
    val boards: List<BoardChoice>? = null,
    val meetups: List<Meetup>? = null
)

/** La búsqueda de «Mandar al chat»: espera a que se deje de teclear y se queda con lo último pedido. */
@HiltViewModel
class SendToChatViewModel @Inject constructor(private val sendables: ChatSendables, private val location: LocationProvider) : ViewModel() {
    private val _ui = MutableStateFlow(SendToChatUi())
    val ui: StateFlow<SendToChatUi> = _ui.asStateFlow()

    private var search: Job? = null

    /** Cambia lo escrito y busca; con [now] no espera. */
    fun find(kind: SendKind, query: String, now: Boolean = false) {
        _ui.update { it.copy(query = query) }
        search?.cancel()
        search = viewModelScope.launch {
            if (!now) delay(PAUSE)
            when (kind) {
                SendKind.LINE -> sendables.lines(query).let { found -> _ui.update { it.copy(lines = found) } }
                SendKind.SCHOOL -> showSchools(query)
                SendKind.BOARD -> sendables.boards(query).let { found -> _ui.update { it.copy(boards = found) } }
                SendKind.MEETUP -> sendables.meetups(query).let { found -> _ui.update { it.copy(meetups = found) } }
            }
        }
    }

    private suspend fun showSchools(query: String) {
        val at = try { location.current() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        val shown = sendables.schools(query, at?.lat, at?.lon)
        _ui.update { it.copy(schools = shown) }
        val scored = sendables.withScores(shown)
        _ui.update { it.copy(schools = scored) }
    }

    private companion object {
        const val PAUSE = 300L
    }
}
