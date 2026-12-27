package com.meteomontana.android.ui.screens.chat

import com.meteomontana.android.domain.chat.ChatDirectory
import com.meteomontana.android.domain.chat.ChatMessages
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.chat.BlockedPeople
import com.meteomontana.android.domain.chat.ChatMutes
import com.meteomontana.android.domain.chat.PlaceChatLog
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.model.SchoolScore
import com.meteomontana.android.domain.model.presence.PresencePlace
import com.meteomontana.android.domain.port.AuthService
import com.meteomontana.android.domain.port.ChatService
import com.meteomontana.android.domain.port.SchoolChatService
import com.meteomontana.android.domain.usecase.schools.GetSchoolByIdUseCase
import com.meteomontana.android.domain.usecase.schools.GetTodayScoresUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PlaceChatUiState(
    val place: PresencePlace,
    val name: String,
    val chat: ConversationUi,
    val muted: Boolean = false,
    /** Solo en las escuelas: dónde está y qué nota tiene hoy. */
    val school: School? = null,
    val today: SchoolScore? = null
)

private const val LISTEN_AGAIN_MS = 5_000L

/** El chat abierto de una escuela o un rocódromo: lo lee y escribe cualquiera, esté allí o no. */
@HiltViewModel
class PlaceChatViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val mutes: ChatMutes,
    private val chat: SchoolChatService,
    private val people: ChatDirectory,
    private val log: PlaceChatLog,
    private val blocked: BlockedPeople,
    private val getSchool: GetSchoolByIdUseCase,
    private val getTodayScores: GetTodayScoresUseCase,
    auth: AuthService
) : ViewModel() {
    private val place: PresencePlace =
        savedStateHandle.get<String>("gymId")?.toLongOrNull()?.let { PresencePlace.Gym(it) } ?: PresencePlace.School(savedStateHandle.get<String>("schoolId").orEmpty())

    private val _state = MutableStateFlow(
        PlaceChatUiState(
            place, savedStateHandle.get<String>("name").orEmpty(),
            ConversationUi(auth.currentUid().orEmpty(), maxLength = SchoolChatService.MAX_TEXT), mutes.isMuted(place.chatId)
        )
    )
    val state: StateFlow<PlaceChatUiState> = _state.asStateFlow()
    private val limit = MutableStateFlow(ChatService.MESSAGE_PAGE)

    init {
        observeMessages()
        (place as? PresencePlace.School)?.let { loadSchool(it.id) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeMessages() {
        viewModelScope.launch {
            val received = limit.flatMapLatest { chat.observeMessages(place.chatId, it) }.retryWhen { _, _ ->
                // Firestore no vuelve a avisar tras un error: hay que escuchar otra vez, o el chat se quedaría parado.
                updateChat { it.copy(loading = false) }
                delay(LISTEN_AGAIN_MS)
                true
            }
            combine(received, blocked.observe()) { all, list -> list.visible(all) to all }.collect { (messages, all) ->
                updateChat { it.copy(messages = messages, loading = false, canLoadMore = all.size >= limit.value) }
                log.read(place, System.currentTimeMillis())
                know(messages.flatMap { listOfNotNull(it.fromUid, it.replyFromUid) })
            }
        }
    }

    /** Aparte: los nombres tardan y no pueden frenar los mensajes siguientes. */
    private fun know(uids: List<String>) {
        viewModelScope.launch {
            people.watch(uids).collect { known -> updateChat { it.copy(people = known) } }
        }
    }

    private fun loadSchool(id: String) {
        viewModelScope.launch {
            val school = orNull { getSchool(id) } ?: return@launch
            _state.update { it.copy(school = school, name = school.name) }
            _state.update { it.copy(today = orNull { getTodayScores(listOf(id)) }?.firstOrNull()) }
        }
    }

    fun loadOlder() { limit.value += ChatService.MESSAGE_PAGE }
    fun reply(message: ChatService.ChatMessage) = updateChat { it.copy(replyingTo = message) }
    fun cancelReply() = updateChat { it.copy(replyingTo = null) }
    fun sendFailedShown() = updateChat { it.copy(failedText = null) }

    fun toggleMute() {
        val muted = !_state.value.muted
        mutes.set(place.chatId, muted)
        _state.update { it.copy(muted = muted) }
    }

    fun send(text: String) {
        if (text.isBlank()) return
        val reply = _state.value.chat.replyingTo?.let(ChatMessages::quoted)
        cancelReply()
        log.join(place, _state.value.name, System.currentTimeMillis())
        viewModelScope.launch {
            try {
                chat.sendMessage(place.chatId, text, reply)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                updateChat { it.copy(failedText = text) }
            }
        }
    }

    private fun updateChat(change: (ConversationUi) -> ConversationUi) = _state.update { it.copy(chat = change(it.chat)) }

    private suspend fun <T> orNull(load: suspend () -> T?): T? =
        try { load() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
}
