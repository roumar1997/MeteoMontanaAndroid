package com.meteomontana.android.ui.screens.users

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.model.PublicProfile
import com.meteomontana.android.domain.usecase.social.GetFollowersUseCase
import com.meteomontana.android.domain.usecase.social.GetFollowingUseCase
import com.meteomontana.android.domain.usecase.social.RemoveFollowerUseCase
import com.meteomontana.android.util.toUserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FollowListState(
    val loading: Boolean = true,
    /** No se ha podido traer la lista. */
    val error: String? = null,
    val people: List<PublicProfile> = emptyList(),
    /** Por qué no se ha podido quitar a alguien. */
    val failure: String? = null
)

/** Quién sigue a una persona o a quién sigue ella. */
@HiltViewModel
class FollowListViewModel @Inject constructor(
    saved: SavedStateHandle,
    private val getFollowers: GetFollowersUseCase,
    private val getFollowing: GetFollowingUseCase,
    private val removeFollower: RemoveFollowerUseCase,
    val follow: FollowActions
) : ViewModel() {
    private val uid: String = checkNotNull(saved["uid"])
    val followers: Boolean = saved.get<String>("mode") == "followers"
    private val mine = uid == follow.me

    /** Solo puedo quitar seguidores de los míos. */
    val canRemove: Boolean = followers && mine
    private val _state = MutableStateFlow(FollowListState())
    val state: StateFlow<FollowListState> = _state.asStateFlow()

    init { load() }

    fun load() {
        _state.update { it.copy(loading = it.people.isEmpty(), error = null) }
        viewModelScope.launch {
            try {
                val since = follow.store.moment()
                val people = (if (followers) getFollowers(uid) else getFollowing(uid)).distinctBy { it.uid }
                if (mine && !followers) follow.store.knowFollowing(people.map { it.uid }.toSet(), since)
                _state.update { it.copy(loading = false, people = people) }
                if (!mine || followers) follow.store.load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.toUserMessage()) }
            }
        }
    }

    fun toggle(uid: String) = viewModelScope.launch { follow.toggle(uid) }

    /** Deja de seguirme. La fila solo se va si el servidor lo ha hecho. */
    fun remove(uid: String) = viewModelScope.launch {
        try {
            removeFollower(uid)
            _state.update { s -> s.copy(people = s.people.filter { it.uid != uid }) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(failure = e.toUserMessage()) }
        }
    }

    fun dismissFailure() {
        follow.dismissFailure()
        _state.update { it.copy(failure = null) }
    }
}
