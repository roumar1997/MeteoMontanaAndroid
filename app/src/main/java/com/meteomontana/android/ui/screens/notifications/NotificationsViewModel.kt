package com.meteomontana.android.ui.screens.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.model.Notification
import com.meteomontana.android.domain.usecase.notifications.DeleteAllNotificationsUseCase
import com.meteomontana.android.domain.usecase.notifications.DeleteNotificationUseCase
import com.meteomontana.android.domain.usecase.notifications.GetMyNotificationsUseCase
import com.meteomontana.android.domain.usecase.notifications.MarkAllNotificationsReadUseCase
import com.meteomontana.android.domain.usecase.notifications.MarkNotificationReadUseCase
import com.meteomontana.android.domain.usecase.notifications.NotificationGroup
import com.meteomontana.android.domain.usecase.notifications.NotificationGrouping
import com.meteomontana.android.ui.screens.users.FollowActions
import com.meteomontana.android.ui.screens.users.FollowMark
import com.meteomontana.android.util.toUserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneOffset
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

data class NotificationsState(
    val loading: Boolean = true,
    /** No se ha podido traer la bandeja. */
    val error: String? = null,
    val items: List<Notification> = emptyList(),
    /** Algo que no se ha podido borrar. */
    val failure: String? = null
) {
    val groups: List<NotificationGroup> = NotificationGrouping.group(items)
    val anyUnread: Boolean = items.any { it.readAt == null }
}

/** La bandeja de avisos. Lo que se borra se quita al momento y, si el servidor no lo borra, vuelve a salir y se cuenta. */
@HiltViewModel
class NotificationsViewModel @Inject constructor(
    private val getMine: GetMyNotificationsUseCase,
    private val markRead: MarkNotificationReadUseCase,
    private val markAllRead: MarkAllNotificationsReadUseCase,
    private val deleteOne: DeleteNotificationUseCase,
    private val deleteEvery: DeleteAllNotificationsUseCase,
    val follow: FollowActions
) : ViewModel() {
    private val _state = MutableStateFlow(NotificationsState())
    val state: StateFlow<NotificationsState> = _state.asStateFlow()

    init { load() }

    fun load() {
        _state.update { it.copy(loading = it.items.isEmpty(), error = null) }
        viewModelScope.launch {
            attempt { getMine() }
                .onSuccess { inbox ->
                    follow.know(inbox.items.mapNotNull { n -> n.actorUid?.let { it to markOf(n) } }.toMap())
                    _state.update { it.copy(loading = false, items = inbox.items) }
                }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.toUserMessage()) } }
        }
    }

    fun toggleFollow(uid: String) = viewModelScope.launch { follow.toggle(uid) }

    /** Al tocar un aviso (o un grupo de me gusta) queda leído. */
    fun open(group: NotificationGroup) {
        val unread = group.members.filter { it.readAt == null }.map { it.id }
        if (unread.isEmpty()) return
        seen { it.id in unread }
        viewModelScope.launch { unread.forEach { id -> attempt { markRead(id) } } }
    }

    fun readAll() {
        if (!_state.value.anyUnread) return
        seen { true }
        viewModelScope.launch { attempt { markAllRead() } }
    }

    fun delete(group: NotificationGroup) = remove(group.members) { group.memberIds.forEach { deleteOne(it) } }

    fun deleteAll() = remove(_state.value.items) { deleteEvery() }

    fun failureSeen() {
        follow.dismissFailure()
        _state.update { it.copy(failure = null) }
    }

    private fun remove(gone: List<Notification>, onServer: suspend () -> Unit) {
        val ids = gone.map { it.id }.toSet()
        _state.update { s -> s.copy(items = s.items.filter { it.id !in ids }) }
        viewModelScope.launch {
            attempt { onServer() }.onFailure { e ->
                _state.update { s -> s.copy(items = (s.items + gone).distinctBy { it.id }.sortedByDescending { it.createdAt }, failure = e.toUserMessage()) }
            }
        }
    }

    private fun seen(which: (Notification) -> Boolean) {
        val now = LocalDateTime.now(ZoneOffset.UTC).toString()
        _state.update { s -> s.copy(items = s.items.map { if (it.readAt == null && which(it)) it.copy(readAt = now) else it }) }
    }

    private fun markOf(n: Notification): FollowMark = when {
        n.iFollowActor -> FollowMark.Following
        n.followRequested -> FollowMark.Requested
        else -> FollowMark.None
    }

    private suspend fun <T> attempt(block: suspend () -> T): Result<T> = runCatching { block() }.onFailure { if (it is CancellationException) throw it }
}
