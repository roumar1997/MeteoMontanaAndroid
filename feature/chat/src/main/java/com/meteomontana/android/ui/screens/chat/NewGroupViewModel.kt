package com.meteomontana.android.ui.screens.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.data.api.KtorChatPushApi
import com.meteomontana.android.domain.model.PublicProfile
import com.meteomontana.android.domain.port.AuthService
import com.meteomontana.android.domain.usecase.social.GetFollowersUseCase
import com.meteomontana.android.domain.usecase.social.GetFollowingUseCase
import com.meteomontana.android.util.toUserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

data class NewGroupState(
    val loading: Boolean = true,
    /** Gente a la que sigues o que te sigue. */
    val contacts: List<PublicProfile> = emptyList(),
    /** No se ha podido traer a la gente. */
    val error: String? = null,
    val creating: Boolean = false,
    /** No se ha podido crear el grupo: lo escrito y lo elegido siguen ahí. */
    val failure: String? = null
)

@HiltViewModel
class NewGroupViewModel @Inject constructor(
    private val authService: AuthService,
    private val getFollowers: GetFollowersUseCase,
    private val getFollowing: GetFollowingUseCase,
    private val chatPushApi: KtorChatPushApi
) : ViewModel() {
    private val _state = MutableStateFlow(NewGroupState())
    val state: StateFlow<NewGroupState> = _state.asStateFlow()

    init { load() }

    fun load() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            attempt { people() }
                .onSuccess { people -> _state.update { it.copy(loading = false, contacts = people) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.toUserMessage()) } }
        }
    }

    fun create(name: String, members: Set<String>, onCreated: (String) -> Unit) {
        if (name.isBlank() || members.isEmpty() || _state.value.creating) return
        _state.update { it.copy(creating = true, failure = null) }
        viewModelScope.launch {
            attempt { chatPushApi.createGroup(name.trim(), members.toList()) }
                .onSuccess { id -> _state.update { it.copy(creating = false) }; onCreated(id) }
                .onFailure { e -> _state.update { it.copy(creating = false, failure = e.toUserMessage()) } }
        }
    }

    private suspend fun people(): List<PublicProfile> = coroutineScope {
        val me = authService.currentUid() ?: return@coroutineScope emptyList()
        val followers = async { getFollowers(me) }
        val following = async { getFollowing(me) }
        (followers.await() + following.await()).distinctBy { it.uid }.sortedBy { (it.username ?: it.displayName).orEmpty().lowercase() }
    }

    private suspend fun <T> attempt(block: suspend () -> T): Result<T> = runCatching { block() }.onFailure { if (it is CancellationException) throw it }
}
