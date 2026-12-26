package com.meteomontana.android.ui.screens.users

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.model.PublicProfile
import com.meteomontana.android.domain.usecase.social.GetFollowersUseCase
import com.meteomontana.android.domain.usecase.social.SearchUsersUseCase
import com.meteomontana.android.util.toUserMessage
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

data class SearchUsersState(
    val query: String = "",
    /** null = todavía no ha contestado. */
    val results: List<PublicProfile>? = null,
    val error: String? = null,
    /** Quienes me siguen y yo no. */
    val suggested: List<PublicProfile> = emptyList(),
    val recents: List<RecentUser> = emptyList()
) {
    /** Con menos letras no se busca. */
    val searching: Boolean get() = query.trim().length >= MIN_LETTERS

    private companion object { const val MIN_LETTERS = 2 }
}

/** Buscar gente por nombre o usuario. */
@HiltViewModel
class SearchUsersViewModel @Inject constructor(
    private val searchUsers: SearchUsersUseCase,
    private val getFollowers: GetFollowersUseCase,
    private val recentStore: RecentUsersStore,
    val follow: FollowActions
) : ViewModel() {
    private val _state = MutableStateFlow(SearchUsersState(recents = recentStore.load()))
    val state: StateFlow<SearchUsersState> = _state.asStateFlow()
    private var search: Job? = null

    init { viewModelScope.launch { suggest() } }

    private suspend fun suggest() {
        val me = follow.me ?: return
        // Sin saber a quién sigo no se sugiere a nadie: saldría gente a la que ya sigo.
        val following = follow.store.load() ?: return
        val followers = try {
            getFollowers(me)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return
        }
        _state.update { s -> s.copy(suggested = followers.filter { it.uid !in following && it.uid != me }.distinctBy { it.uid }.take(SUGGESTED)) }
    }

    /** Cada búsqueda cancela la anterior: una respuesta lenta no pisa a la nueva. */
    fun setQuery(q: String) {
        search?.cancel()
        _state.update { it.copy(query = q, results = null, error = null) }
        if (!_state.value.searching) return
        search = viewModelScope.launch {
            delay(DEBOUNCE_MS)
            try {
                val found = searchUsers(q.trim()).distinctBy { it.uid }
                _state.update { it.copy(results = found) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.toUserMessage()) }
            }
        }
    }

    fun retry() = setQuery(_state.value.query)

    fun remember(p: PublicProfile) = _state.update {
        it.copy(recents = recentStore.remember(RecentUser(p.uid, p.displayName ?: p.username ?: "", p.username, p.photoUrl)))
    }

    fun toggle(uid: String) = viewModelScope.launch { follow.toggle(uid) }

    private companion object {
        const val DEBOUNCE_MS = 250L
        const val SUGGESTED = 5
    }
}
