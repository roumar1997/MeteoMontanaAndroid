package com.meteomontana.android.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.usecase.journal.DeleteYearGoalUseCase
import com.meteomontana.android.domain.usecase.journal.GetMyJournalUseCase
import com.meteomontana.android.domain.usecase.journal.GetYearGoalUseCase
import com.meteomontana.android.domain.usecase.journal.GoalCalculator
import com.meteomontana.android.domain.usecase.journal.GoalProgress
import com.meteomontana.android.domain.usecase.journal.SaveYearGoalUseCase
import com.meteomontana.android.domain.usecase.journal.YearGoal
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class YearGoalState(
    val year: Int = LocalDate.now().year,
    /** false = aún no se sabe si tiene objetivo. */
    val loaded: Boolean = false,
    val goal: YearGoal? = null,
    val progress: GoalProgress? = null,
    /** No se pudo traer o guardar: se dice, no se hace como que ha ido bien. */
    val failed: Boolean = false
)

/** El objetivo del año: se guarda solo al cambiarlo. */
@HiltViewModel
class YearGoalViewModel @Inject constructor(
    private val getGoal: GetYearGoalUseCase,
    private val saveGoal: SaveYearGoalUseCase,
    private val deleteGoal: DeleteYearGoalUseCase,
    private val getMyJournal: GetMyJournalUseCase
) : ViewModel() {
    private val _state = MutableStateFlow(YearGoalState())
    val state: StateFlow<YearGoalState> = _state.asStateFlow()
    private var journal: List<JournalSession> = emptyList()
    private var saving: Job? = null

    /** Lo último que está de verdad en el servidor: a lo que se vuelve si no se puede guardar. */
    private var stored: YearGoal? = null
    private var pending: YearGoal? = null

    fun load() {
        if (saving?.isActive == true) return
        viewModelScope.launch {
            try {
                stored = getGoal(_state.value.year)
                journal = getMyJournal()
                show(stored)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(failed = true) }
            }
        }
    }

    /** Se ve ya y se guarda al dejar de tocar los botones. */
    fun change(goal: YearGoal) {
        show(goal)
        pending = goal
        send(SETTLE_MS) { stored = saveGoal(goal); pending = null }
    }

    fun remove() {
        show(null)
        pending = null
        send(0) { deleteGoal(_state.value.year); stored = null }
    }

    private fun send(wait: Long, block: suspend () -> Unit) {
        saving?.cancel()
        saving = viewModelScope.launch {
            delay(wait)
            try {
                block()
                _state.update { it.copy(failed = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                show(stored)
                _state.update { it.copy(failed = true) }
            }
        }
    }

    /** Salir justo después de tocar un botón no pierde el cambio: se guarda igual. */
    override fun onCleared() {
        val goal = pending ?: return
        CoroutineScope(Dispatchers.IO).launch { runCatching { saveGoal(goal) } }
    }

    private fun show(goal: YearGoal?) =
        _state.update { it.copy(loaded = true, goal = goal, progress = goal?.let { g -> GoalCalculator.progress(g, journal) }, failed = false) }

    private companion object { const val SETTLE_MS = 600L }
}
