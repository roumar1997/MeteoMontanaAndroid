package com.meteomontana.android.ui.screens.submissions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.model.Contribution
import com.meteomontana.android.domain.model.Submission
import com.meteomontana.android.data.saved.ProposalPlaces
import com.meteomontana.android.domain.usecase.contributions.GetMyContributionsUseCase
import com.meteomontana.android.domain.usecase.contributions.ProposalCard
import com.meteomontana.android.domain.usecase.submissions.GetMySubmissionsUseCase
import com.meteomontana.android.util.toUserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface MySubmissionsUiState {
    data object Loading : MySubmissionsUiState
    data class Success(
        val submissions: List<Submission>,
        val contributions: List<Contribution>,
        /** Con qué se reconoce cada una, en el mismo orden que [contributions]. */
        val cards: List<ProposalCard> = contributions.map { ProposalCard.of(it, null) }
    ) : MySubmissionsUiState {
        /** Escuelas nuevas y cambios, juntos y con lo último arriba. */
        internal val all: List<Proposal> =
            (submissions.distinctBy { it.id }.map(Proposal::NewSchool) + contributions.zip(cards, Proposal::Change).distinctBy { it.value.id })
                .sortedByDescending { it.createdAt.orEmpty() }
    }
    data class Error(val message: String) : MySubmissionsUiState
}

@HiltViewModel
class MySubmissionsViewModel @Inject constructor(
    private val getMySubmissions: GetMySubmissionsUseCase,
    private val getMyContributions: GetMyContributionsUseCase,
    private val places: ProposalPlaces
) : ViewModel() {
    private val _state = MutableStateFlow<MySubmissionsUiState>(MySubmissionsUiState.Loading)
    val state: StateFlow<MySubmissionsUiState> = _state.asStateFlow()

    init { load() }

    fun load() {
        val prev = _state.value as? MySubmissionsUiState.Success
        if (prev == null) _state.value = MySubmissionsUiState.Loading
        viewModelScope.launch {
            val subs = runCatching { getMySubmissions() }
            val contribs = runCatching { getMyContributions() }
            // Sin red no debe verse «no tienes envíos»: si fallan las dos, se queda lo anterior o sale el error.
            _state.value = if (subs.isFailure && contribs.isFailure) {
                prev ?: MySubmissionsUiState.Error((subs.exceptionOrNull() ?: Exception()).toUserMessage())
            } else {
                val changes = contribs.getOrNull() ?: prev?.contributions ?: emptyList()
                MySubmissionsUiState.Success(
                    subs.getOrNull() ?: prev?.submissions ?: emptyList(), changes,
                    runCatching { places.cards(changes) }.getOrElse { changes.map { c -> ProposalCard.of(c, null) } }
                )
            }
        }
    }
}
