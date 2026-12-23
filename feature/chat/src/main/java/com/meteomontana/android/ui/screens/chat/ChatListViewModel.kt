package com.meteomontana.android.ui.screens.chat

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.chat.ChatLinks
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
import com.meteomontana.android.push.MutedChatsStore
import com.meteomontana.android.util.AppText
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** "Borrada para mí" y sin mensajes posteriores → no se muestra. Compartido entre la lista y el badge de no leídos. */
fun isHiddenForMe(c: ChatService.Conversation): Boolean {
    val cleared = c.clearedAtMillis ?: return false
    val last = c.lastAtMillis ?: return true
    return last <= cleared
}

data class ChatListUi(
    val rows: List<ChatRow> = emptyList(),
    /** Con gente ahora cerca, y las favoritas. */
    val places: List<PlaceNow> = emptyList(),
    val loading: Boolean = true
)

/** Todas las conversaciones juntas: personas, grupos, quedadas y los sitios en los que has participado. */
@HiltViewModel
class ChatListViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val chatService: ChatService,
    private val placeChats: SchoolChatService,
    private val log: PlaceChatLog,
    private val people: ChatPeople,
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
            combine(chatService.observeMyConversations(), meetups) { convs, byConv -> convs.filterNot(::isHiddenForMe) to byConv }
                .catch { _ui.update { it.copy(loading = false) } }
                .collect { (convs, byConv) ->
                    val known = people.resolve(convs.flatMap { c -> c.participants.filter { !c.isGroup && it != me } + listOfNotNull(c.lastFromUid.takeIf { c.isGroup }) })
                    conversationRows = convs.map { conversationRow(it, byConv[it.id], known) }
                    publish()
                }
        }
        viewModelScope.launch { meetups.value = orEmpty { getMeetups.execute() }.associateBy { it.conversationId } }
    }

    /** Cada vez que se enseña la lista: la gente que hay y los chats de sitios cambian mientras estás en otra pantalla. */
    fun refresh() {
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

    /** La quita de la lista al momento. Un sitio solo se quita de este móvil. */
    fun delete(row: ChatRow) {
        when (val target = row.target) {
            is ChatTarget.Place -> { log.leave(target.place); placeRows.remove(target.place) }
            is ChatTarget.Group -> deleteConversation(target.convId)
            is ChatTarget.Person -> deleteConversation(target.convId)
        }
        publish()
    }

    fun markUnread(row: ChatRow) {
        val convId = when (val t = row.target) { is ChatTarget.Group -> t.convId; is ChatTarget.Person -> t.convId; is ChatTarget.Place -> return }
        viewModelScope.launch { runCatching { chatService.markUnread(convId) } }
    }

    private fun deleteConversation(convId: String) {
        conversationRows = conversationRows.filterNot { it.key == convId }
        viewModelScope.launch { runCatching { chatService.deleteConversation(convId) } }
    }

    private fun publish() = _ui.update { it.copy(rows = conversationRows + placeRows.values, loading = false) }

    private fun conversationRow(c: ChatService.Conversation, meetup: Meetup?, known: Map<String, ChatPerson>): ChatRow {
        val other = c.participants.firstOrNull { it != me }.orEmpty()
        val kind = when { !c.isGroup -> ChatRowKind.PERSON; meetup == null -> ChatRowKind.GROUP; meetup.isGymMeetup -> ChatRowKind.GYM_MEETUP; else -> ChatRowKind.MEETUP }
        return ChatRow(
            key = c.id, kind = kind,
            title = if (c.isGroup) c.name ?: AppText.get(R.string.w_group) else known[other]?.name ?: other.take(6),
            last = ChatLinks.preview(c.lastMessage.orEmpty()), from = author(c.lastFromUid, known, c.isGroup), atMillis = c.lastAtMillis,
            unread = c.unreadCount, muted = MutedChatsStore.isMuted(context, c.id), photoUrl = known[other]?.photoUrl.takeIf { !c.isGroup },
            lat = meetup?.schoolLat, lon = meetup?.schoolLon, target = if (c.isGroup) ChatTarget.Group(c.id) else ChatTarget.Person(other, c.id)
        )
    }

    private fun author(uid: String?, known: Map<String, ChatPerson>, group: Boolean): String = when {
        uid == null -> ""
        uid == me -> AppText.get(R.string.school_presence_row_v3_tu)
        group -> known[uid]?.name.orEmpty()
        else -> ""
    }

    private suspend fun watchPlace(chat: PlaceChat) {
        val place = chat.place
        val school = (place as? PresencePlace.School)?.let { s -> try { getSchool(s.id) } catch (e: CancellationException) { throw e } catch (_: Exception) { null } }
        placeChats.observeMessages(place.chatId, PLACE_WINDOW).catch { }.collect { messages ->
            val last = messages.lastOrNull()
            val known = people.resolve(listOfNotNull(last?.fromUid))
            placeRows[place] = ChatRow(
                key = place.chatId, kind = if (place is PresencePlace.Gym) ChatRowKind.GYM else ChatRowKind.SCHOOL,
                title = if (place is PresencePlace.Gym) chat.name else AppText.get(R.string.chat_of_place, chat.name),
                last = ChatLinks.preview(last?.text.orEmpty()), from = author(last?.fromUid, known, group = true), atMillis = last?.createdAtMillis ?: chat.readAtMillis,
                unread = messages.count { it.fromUid != me && (it.createdAtMillis ?: 0) > chat.readAtMillis }.toLong(),
                muted = MutedChatsStore.isMuted(context, place.chatId), lat = school?.lat, lon = school?.lon, target = ChatTarget.Place(place, chat.name)
            )
            publish()
        }
    }

    private suspend fun <T> orEmpty(load: suspend () -> List<T>): List<T> =
        try { load() } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }

    private companion object {
        /** Mensajes que se miran de cada sitio: bastan para el último y para contar los nuevos. */
        const val PLACE_WINDOW = 20
    }
}
