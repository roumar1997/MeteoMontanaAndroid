package com.meteomontana.android.ui.screens.community

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.TopContributor
import com.meteomontana.android.domain.usecase.social.GetTopContributorsUseCase
import com.meteomontana.android.util.AppText
import com.meteomontana.android.util.CalendarLabels
import com.meteomontana.android.util.toUserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.YearMonth
import javax.inject.Inject

/** De cuándo es la clasificación: de siempre ([month] null) o de un mes. */
data class RankingScope(val month: YearMonth? = null) {
    fun label(): String = month?.let { CalendarLabels.monthsShort()[it.monthValue - 1].lowercase().replaceFirstChar(Char::uppercase) } ?: AppText.get(R.string.w_total)

    companion object {
        /** De siempre y los seis últimos meses, el actual primero. */
        fun options(now: YearMonth = YearMonth.now()): List<RankingScope> = listOf(RankingScope()) + (0L until 6L).map { RankingScope(now.minusMonths(it)) }
    }
}

/** [people] null: aún no se sabe. */
data class RankingState(val scope: RankingScope = RankingScope(), val people: List<TopContributor>? = null, val refreshing: Boolean = false, val error: String? = null)

@HiltViewModel
class RankingViewModel @Inject constructor(private val getTopContributors: GetTopContributorsUseCase) : ViewModel() {
    val scopes: List<RankingScope> = RankingScope.options()

    private val _state = MutableStateFlow(RankingState())
    val state: StateFlow<RankingState> = _state.asStateFlow()
    private var loading: Job? = null

    init { load() }

    fun select(scope: RankingScope) {
        if (scope == _state.value.scope) return
        _state.value = RankingState(scope)
        load()
    }

    fun refresh() {
        _state.update { it.copy(refreshing = it.people != null, error = null) }
        load()
    }

    /** Al cambiar de mes se deja de esperar al anterior: si llegara después, saldría en el que no es. */
    private fun load() {
        loading?.cancel()
        val month = _state.value.scope.month
        loading = viewModelScope.launch {
            val result = runCatching { getTopContributors(PEOPLE, month?.year, month?.monthValue) }
            _state.update { s ->
                result.fold({ s.copy(people = it, refreshing = false, error = null) }, { s.copy(refreshing = false, error = it.toUserMessage()) })
            }
        }
    }

    private companion object { const val PEOPLE = 20 }
}
