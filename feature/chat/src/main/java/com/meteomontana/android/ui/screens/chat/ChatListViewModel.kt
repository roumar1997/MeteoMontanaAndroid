package com.meteomontana.android.ui.screens.chat

import com.meteomontana.android.domain.chat.BlockedPeople
import com.meteomontana.android.domain.chat.ChatDirectory
import com.meteomontana.android.domain.chat.ChatInbox
import com.meteomontana.android.domain.chat.ChatPerson
import com.meteomontana.android.domain.chat.ChatRow
import com.meteomontana.android.domain.chat.ChatRows
import com.meteomontana.android.domain.chat.ChatTarget
import com.meteomontana.android.domain.chat.ChatWords
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.chat.ChatMutes
import com.meteomontana.android.domain.chat.PlaceChat
import com.meteomontana.android.domain.chat.PlaceChatLog
import com.meteomontana.android.domain.model.Meetup
import com.meteomontana.android.domain.model.PublicProfile
import com.meteomontana.android.domain.model.presence.PlaceNow
import com.meteomontana.android.domain.model.presence.PresencePlace
import com.meteomontana.android.domain.port.AuthService
import com.meteomontana.android.domain.port.ChatService
import com.meteomontana.android.domain.port.LocationProvider
import com.meteomontana.android.domain.port.SchoolChatService
import com.meteomontana.android.domain.usecase.meetups.GetMeetupsUseCase
import com.meteomontana.android.domain.usecase.presence.GetPlacesWithPeopleUseCase
import com.meteomontana.android.domain.usecase.schools.GetSchoolByIdUseCase
import com.meteomontana.android.domain.usecase.social.GetFollowersUseCase
import com.meteomontana.android.domain.usecase.social.GetFollowingUseCase
import com.meteomontana.android.feature.chat.R
import com.meteomontana.android.util.AppText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ChatListUi(
    val rows: List<ChatRow> = emptyList(),
    /** Con gente ahora cerca, y las favoritas. */
    val places: List<PlaceNow> = emptyList(),
    val loading: Boolean = true
)

/** Todas las conversaciones juntas: personas, grupos, quedadas y los sitios en los que has participado. */
@HiltViewModel
class ChatListViewModel @Inject constructor(
    private val mutes: ChatMutes,
    private val chatService: ChatService,
    private val inbox: ChatInbox,
    private val blocked: BlockedPeople,
    private val placeChats: SchoolChatService,
    private val log: PlaceChatLog,
    private val people: ChatDirectory,
    private val getMeetups: GetMeetupsUseCase,
    private val getSchool: GetSchoolByIdUseCase,
    private val getPlacesWithPeople: GetPlacesWithPeopleUseCase,
    private val location: LocationProvider,
    private val getFollowers: GetFollowersUseCase,
    private val getFollowing: GetFollowingUseCase,
    authService: AuthService
) : ViewModel() {
    private val me: String = authService.currentUid().orEmpty()
    private val _ui = MutableStateFlow(ChatListUi())
    val ui: StateFlow<ChatListUi> = _ui.asStateFlow()

    private val _contacts = MutableStateFlow<List<PublicProfile>>(emptyList())

    /** A quién puedo escribir: seguidores y seguidos, sin repetir. */
    val contacts: StateFlow<List<PublicProfile>> = _contacts.asStateFlow()

    private var conversationRows = emptyList<ChatRow>()
    private val placeRows = mutableMapOf<PresencePlace, ChatRow>()
    private val meetups = MutableStateFlow<Map<String, Meetup>>(emptyMap())
    private var watching: Job? = null

    init {
        viewModelScope.launch {
            combine(inbox.conversations(), meetups, mutes.observe()) { convs, byConv, _ -> convs.filterNot(ChatRows::isHidden) to byConv }
                .catch { _ui.update { it.copy(loading = false) } }
                .collectLatest { (convs, byConv) ->
                    people.watch(ChatRows.peopleIn(convs, me)).collect { known ->
                        conversationRows = convs.map { conversationRow(it, byConv[it.id], known) }
                        publish()
                    }
                }
        }
        viewModelScope.launch { meetups.value = orEmpty { getMeetups.execute() }.associateBy { it.conversationId } }
    }

    /** Cada vez que se enseña la lista: la gente que hay y los chats de sitios cambian mientras estás en otra pantalla. */
    fun refresh() {
        viewModelScope.launch { mutes.sync() }
        viewModelScope.launch {
            val at = try { location.current() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            val places = orEmpty { getPlacesWithPeople.execute(at?.lat, at?.lon) }
            _ui.update { it.copy(places = places) }
        }
        val mine = log.all()
        placeRows.keys.retainAll(mine.map { it.place }.toSet())
        publish()
        watching?.cancel()
        watching = viewModelScope.launch { mine.forEach { launch { watchPlace(it) } } }
    }

    fun loadContacts() {
        if (_contacts.value.isNotEmpty() || me.isEmpty()) return
        viewModelScope.launch {
            _contacts.value = (orEmpty { getFollowers(me) } + orEmpty { getFollowing(me) }).distinctBy { it.uid }
                .sortedBy { (it.displayName ?: it.username ?: "").lowercase() }
        }
    }

    /** La quita de la lista al momento; si el servidor no puede, vuelve y se avisa. Un sitio solo se quita de este móvil. */
    fun delete(row: ChatRow, onFailed: () -> Unit) {
        when (val target = row.target) {
            is ChatTarget.Place -> { log.leave(target.place); placeRows.remove(target.place) }
            is ChatTarget.Group, is ChatTarget.Person -> deleteConversation(row, onFailed)
        }
        publish()
    }

    fun markUnread(row: ChatRow) {
        val convId = when (val t = row.target) { is ChatTarget.Group -> t.convId; is ChatTarget.Person -> t.convId; is ChatTarget.Place -> return }
        viewModelScope.launch { runCatching { chatService.markUnread(convId) } }
    }

    private fun deleteConversation(row: ChatRow, onFailed: () -> Unit) {
        conversationRows = conversationRows.filterNot { it.key == row.key }
        viewModelScope.launch {
            try { chatService.deleteConversation(row.key) } catch (e: CancellationException) { throw e } catch (_: Exception) {
                if (conversationRows.none { it.key == row.key }) { conversationRows = conversationRows + row; publish() }
                onFailed()
            }
        }
    }

    private fun publish() = _ui.update { it.copy(rows = conversationRows + placeRows.values, loading = false) }

    private fun conversationRow(c: ChatService.Conversation, meetup: Meetup?, known: Map<String, ChatPerson>): ChatRow =
        ChatRows.conversation(c, meetup, me, known, mutes.isMuted(c.id), words())

    private fun words() = ChatWords(AppText.get(R.string.w_group), AppText.get(R.string.school_presence_row_v3_tu), AppText.get(R.string.chat_group_created))

    private suspend fun watchPlace(chat: PlaceChat) {
        val place = chat.place
        val school = (place as? PresencePlace.School)?.let { s -> try { getSchool(s.id) } catch (e: CancellationException) { throw e } catch (_: Exception) { null } }
        combine(placeChats.observeMessages(place.chatId, ChatRows.PLACE_WINDOW), mutes.observe(), blocked.observe()) { messages, _, list -> list.visible(messages) }.catch { }.collectLatest { messages -> people.watch(listOfNotNull(messages.lastOrNull()?.fromUid)).collect { known ->
            placeRows[place] = ChatRows.place(
                chat, if (place is PresencePlace.Gym) chat.name else AppText.get(R.string.chat_of_place, chat.name), messages, me, known,
                mutes.isMuted(place.chatId), words(), school?.lat, school?.lon
            )
            publish()
        } }
    }

    private suspend fun <T> orEmpty(load: suspend () -> List<T>): List<T> =
        try { load() } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }

}
