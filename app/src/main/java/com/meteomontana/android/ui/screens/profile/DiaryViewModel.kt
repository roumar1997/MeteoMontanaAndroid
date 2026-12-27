package com.meteomontana.android.ui.screens.profile

import com.meteomontana.android.domain.model.ScoredSchools
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.model.gym.StyleAttempts
import com.meteomontana.android.domain.usecase.journal.DeleteJournalEntryUseCase
import com.meteomontana.android.domain.usecase.journal.Diary
import com.meteomontana.android.domain.usecase.journal.EditAscentUseCase
import com.meteomontana.android.domain.usecase.journal.ViaCatalogInfo
import com.meteomontana.android.ui.screens.weather.ScoredSchoolsSource
import com.meteomontana.android.util.toUserMessage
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

data class DiaryState(
    val loading: Boolean = true,
    /** No se ha podido traer y no hay nada que enseñar. */
    val error: String? = null,
    val entries: List<JournalSession> = emptyList(),
    val info: Map<String, ViaCatalogInfo> = emptyMap(),
    /** Ya se sabe de qué piedra y sector es cada cosa (o que no se puede saber). */
    val infoReady: Boolean = false,
    val places: ScoredSchools = ScoredSchools(),
    /** Se está guardando o borrando un ascenso. */
    val busy: Boolean = false,
    /** Por qué no se ha podido guardar o borrar. */
    val failure: String? = null
) {
    val done: List<JournalSession> = Diary.done(entries)
    val projects: List<JournalSession> = Diary.projects(entries)
    /** Ya se sabe cuántos hay: sin eso no se dice «0». */
    val known: Boolean get() = entries.isNotEmpty() || (!loading && error == null)

    fun gradeOf(e: JournalSession): String? = Diary.gradeOf(e, info)
}

/** El diario en roca para sus páginas (lista, escuelas, sectores y proyectos), propio o de otra persona. */
@HiltViewModel
class DiaryViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val source: DiarySource,
    private val scored: ScoredSchoolsSource,
    private val deleteEntry: DeleteJournalEntryUseCase,
    private val editAscent: EditAscentUseCase
) : ViewModel() {
    /** De quién es; null = mío. */
    val uid: String? = saved.get<String>("uid")?.takeIf { it.isNotBlank() }
    val own: Boolean get() = uid == null

    private val _state = MutableStateFlow(DiaryState())
    val state: StateFlow<DiaryState> = _state.asStateFlow()

    init { load() }

    fun load(): Job = viewModelScope.launch {
        _state.update { it.copy(loading = it.entries.isEmpty(), error = null) }
        try {
            val entries = source.entries(uid)
            _state.update { it.copy(loading = false, entries = entries) }
            val info = try {
                source.info(entries)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.value.info
            }
            _state.update { it.copy(info = info, infoReady = true) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(loading = false, error = if (it.entries.isEmpty()) e.toUserMessage() else null) }
        }
    }

    /** La nota de hoy de cada escuela, para decir dónde están mejor los proyectos. */
    fun loadScores(): Job = viewModelScope.launch { scored.load().collect { places -> _state.update { it.copy(places = places) } } }

    fun edit(entry: JournalSession, date: LocalDate, style: StyleAttempts, onDone: () -> Unit) = change(onDone) { editAscent(entry, date.toString(), style) }

    /** Sin conexión queda en la cola y no vuelve a salir; solo falla si tampoco se ha podido apuntar. */
    fun delete(entry: JournalSession, onDone: () -> Unit) = change(onDone) {
        try {
            deleteEntry(entry.id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            source.deleteLater(entry.id)
        }
        _state.update { s -> s.copy(entries = s.entries.filter { it.id != entry.id }) }
    }

    fun dismissFailure() = _state.update { it.copy(failure = null) }

    /** Solo se da por hecho si se ha podido guardar; si no, se dice por qué y la lista sigue como estaba. */
    private fun change(onDone: () -> Unit, action: suspend () -> Unit) {
        if (!own || _state.value.busy) return
        _state.update { it.copy(busy = true, failure = null) }
        viewModelScope.launch {
            try {
                action()
                onDone()
                load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(failure = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }
}
