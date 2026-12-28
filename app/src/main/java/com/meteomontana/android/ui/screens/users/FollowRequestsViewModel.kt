package com.meteomontana.android.ui.screens.users

import com.meteomontana.android.domain.social.FollowMark
import com.meteomontana.android.domain.social.FollowStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.PublicProfile
import com.meteomontana.android.domain.usecase.social.AcceptFollowRequestUseCase
import com.meteomontana.android.domain.usecase.social.GetMyFollowRequestsUseCase
import com.meteomontana.android.domain.usecase.social.RejectFollowRequestUseCase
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

data class FollowRequestsState(
    val loading: Boolean = true,
    val error: String? = null,
    val people: List<PublicProfile> = emptyList(),
    val busy: Set<String> = emptySet(),
    /** A quiénes ya sigo: a esos solo queda aceptarles. */
    val following: Set<String> = emptySet(),
    val failure: String? = null
)

enum class RequestAnswer { AcceptAndFollow, Accept, Reject }

/** Quién me ha pedido seguirme. Una solicitud solo desaparece cuando el servidor la ha resuelto. */
@HiltViewModel
class FollowRequestsViewModel @Inject constructor(
    private val getRequests: GetMyFollowRequestsUseCase,
    private val accept: AcceptFollowRequestUseCase,
    private val reject: RejectFollowRequestUseCase,
    private val follows: FollowStore
) : ViewModel() {
    private val _state = MutableStateFlow(FollowRequestsState())
    val state: StateFlow<FollowRequestsState> = _state.asStateFlow()

    init {
        load()
        viewModelScope.launch { follows.load() }
        viewModelScope.launch {
            follows.observe().collect { now -> _state.update { it.copy(following = now.marks.filterValues { m -> m == FollowMark.FOLLOWING }.keys) } }
        }
    }

    fun load() {
        _state.update { it.copy(loading = it.people.isEmpty(), error = null) }
        viewModelScope.launch {
            try {
                val people = getRequests()
                _state.update { it.copy(loading = false, people = people) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.toUserMessage()) }
            }
        }
    }

    fun answer(uid: String, answer: RequestAnswer) {
        if (uid in _state.value.busy) return
        _state.update { it.copy(busy = it.busy + uid, failure = null) }
        viewModelScope.launch {
            try {
                if (answer == RequestAnswer.Reject) reject(uid) else accept(uid)
                _state.update { s -> s.copy(people = s.people.filter { it.uid != uid }) }
                if (answer == RequestAnswer.AcceptAndFollow) followBack(uid)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(failure = e.toUserMessage()) }
            } finally {
                _state.update { it.copy(busy = it.busy - uid) }
            }
        }
    }

    /** La solicitud ya está aceptada: si seguirle falla, se dice solo eso. */
    private suspend fun followBack(uid: String) {
        try {
            follows.follow(uid)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            _state.update { it.copy(failure = AppText.get(R.string.ac_accepted_not_followed)) }
        }
    }

    fun dismissFailure() = _state.update { it.copy(failure = null) }
}
