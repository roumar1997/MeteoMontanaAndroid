package com.meteomontana.android.ui.screens.gyms

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.R
import com.meteomontana.android.data.local.SharedPrefsKeyValueStore
import com.meteomontana.android.domain.model.gym.BoardAngleMemory
import com.meteomontana.android.domain.model.gym.BoardEntry
import com.meteomontana.android.domain.model.gym.BoardKind
import com.meteomontana.android.domain.model.gym.BoardLog
import com.meteomontana.android.domain.model.gym.BoardLogging
import com.meteomontana.android.domain.model.gym.BoardProblemRepeats
import com.meteomontana.android.domain.model.gym.BoardProblemSuggestion
import com.meteomontana.android.domain.model.gym.BoardProblems
import com.meteomontana.android.domain.model.gym.GymSession
import com.meteomontana.android.domain.model.gym.GymSessionSource
import com.meteomontana.android.domain.model.gym.GymTraining
import com.meteomontana.android.domain.model.gym.WorkoutDraft
import com.meteomontana.android.domain.usecase.gym.GymTrainingUseCase
import com.meteomontana.android.domain.usecase.gym.RecordGymSessionUseCase
import com.meteomontana.android.domain.usecase.gym.SearchBoardProblemsUseCase
import com.meteomontana.android.util.AppText
import com.meteomontana.android.util.toUserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import javax.inject.Inject

/** Un bloque de board tal como está en el formulario. */
data class BoardInput(val board: BoardKind, val grade: String, val angle: Int?, val name: String, val reps: Int, val attempts: Int?)

data class WorkoutState(
    /** Lo apuntado: lo que ya había más lo que se va añadiendo. */
    val log: BoardLog = BoardLog(emptyList(), emptyList()),
    /** Lo que ya había guardado al abrir ese día. */
    val saved: BoardLog = BoardLog(emptyList(), emptyList()),
    val saving: Boolean = false,
    val failure: String? = null,
    /** Nombres parecidos al que se escribe: los propios y los de todas las personas. */
    val suggestions: List<BoardProblemSuggestion> = emptyList(),
    /** El bloque que se edita; null si se apunta uno nuevo o si ese día no está en este móvil. */
    val editing: BoardEntry? = null
) {
    val total: Int get() = log.ascents.sumOf { it.count }

    /** Ya había algo: dejarlo a cero borra el entreno. */
    val hadAscents: Boolean get() = saved.ascents.isNotEmpty()
}

/** Apuntar un entreno: lo hecho un día en un rocódromo (o en boards sin rocódromo). Primero se guarda en el móvil y luego se sube. */
@HiltViewModel
class WorkoutViewModel @Inject constructor(
    private val training: GymTrainingUseCase,
    private val record: RecordGymSessionUseCase,
    private val searchProblems: SearchBoardProblemsUseCase,
    @ApplicationContext context: Context
) : ViewModel() {
    /** La última inclinación elegida en cada tablero, para no tener que elegirla otra vez. */
    val angles = BoardAngleMemory(SharedPrefsKeyValueStore(context, "cumbre_board_prefs"))
    private val _state = MutableStateFlow(WorkoutState())
    val state: StateFlow<WorkoutState> = _state.asStateFlow()
    private var place: Pair<Long, LocalDate>? = null
    private var suggestJob: Job? = null

    /** Abre ese día en ese rocódromo ([GymSession.NO_GYM] = sin rocódromo). Si había algo escrito, se lleva consigo. */
    fun open(gymId: Long, date: LocalDate) {
        val from = place
        if (from == gymId to date) return
        place = gymId to date
        val there = training.session(gymId, date).let { BoardLog(it?.ascents.orEmpty(), it?.boardProblems.orEmpty()) }
        _state.update { s ->
            val log = if (from == null) there else WorkoutDraft.carry(s.log, s.saved, there, keepBlocks = from.first == gymId)
            WorkoutState(log = log, saved = there)
        }
    }

    /** Empieza de cero: lo que quedara a medias de la vez anterior no vuelve a salir. */
    fun reset() {
        suggestJob?.cancel()
        place = null
        _state.value = WorkoutState()
    }

    fun openEntry(entry: BoardEntry) { _state.value = WorkoutState(editing = training.boardEntry(entry)) }

    fun adjust(key: String, delta: Int) = _state.update { s ->
        val next = GymTraining.adjust(s.log.ascents, key, delta)
        s.copy(log = BoardLog(next, BoardProblems.prune(s.log.problems, next)), failure = null)
    }

    fun addBoard(b: BoardInput) {
        clearSuggestions()
        _state.update { it.copy(log = it.log.plus(b), failure = null) }
    }

    private fun BoardLog.plus(b: BoardInput): BoardLog = BoardLogging.add(this, b.board, b.grade, b.angle, b.name, b.reps, b.attempts)

    /** Al escribir el nombre: al instante lo que ya se usó y, tras una pausa corta, también lo de todas las personas. */
    fun onNameChanged(board: BoardKind, text: String) {
        suggestJob?.cancel()
        if (BoardProblemRepeats.nameKey(text).length < BoardProblemRepeats.SUGGEST_MIN_CHARS) return clearSuggestions()
        _state.update { it.copy(suggestions = searchProblems.local(board, text)) }
        suggestJob = viewModelScope.launch {
            delay(SUGGEST_DEBOUNCE_MS)
            try {
                val found = searchProblems.search(board, text)
                _state.update { it.copy(suggestions = found) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Sin red se quedan las propias.
            }
        }
    }

    fun clearSuggestions() {
        suggestJob?.cancel()
        _state.update { it.copy(suggestions = emptyList()) }
    }

    /** Guarda lo apuntado y también la vía ([route], su clave) y el bloque que se estaban poniendo. Si falla, nada cambia. */
    fun save(route: String?, board: BoardInput?, onDone: () -> Unit) {
        val (gymId, date) = place ?: return
        run(onDone) {
            val s = _state.value
            val withRoute = if (route == null) s.log else s.log.copy(ascents = GymTraining.adjust(s.log.ascents, route, 1))
            val log = if (board == null) withRoute else withRoute.plus(board)
            // Hoy se da de alta también la visita; si no hay red, ya se subirá con el entreno.
            if (gymId != GymSession.NO_GYM && log.ascents.isNotEmpty() && date == training.today()) quietly { record.execute(gymId, GymSessionSource.MANUAL) }
            if (log.ascents.isNotEmpty() || s.hadAscents) training.saveAscents(gymId, date, log.ascents, log.problems)
            true
        }
    }

    fun saveEntry(entry: BoardEntry, date: LocalDate, b: BoardInput, onDone: () -> Unit) =
        run(onDone) { training.editBoardEntry(entry, date, b.grade, b.angle, b.name, b.reps, b.attempts) }

    fun deleteEntry(entry: BoardEntry, onDone: () -> Unit) = run(onDone) { training.deleteBoardEntry(entry) }

    fun dismissFailure() = _state.update { it.copy(failure = null) }

    /** Solo se cierra si se ha guardado; [action] devuelve false si ese día no está en este móvil. */
    private fun run(onDone: () -> Unit, action: suspend () -> Boolean) {
        if (_state.value.saving) return
        _state.update { it.copy(saving = true, failure = null) }
        viewModelScope.launch {
            try {
                if (action()) onDone() else _state.update { it.copy(failure = AppText.get(R.string.wk_not_here)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(failure = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(saving = false) }
            }
        }
    }

    private suspend fun quietly(action: suspend () -> Unit) {
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Se intentará otra vez al recuperar la conexión.
        }
    }
}

private const val SUGGEST_DEBOUNCE_MS = 250L
