package com.meteomontana.android.ui.screens.chat

import com.meteomontana.android.domain.chat.ChatMessages
import com.meteomontana.android.domain.chat.ChatPerson
import com.meteomontana.android.util.AppText
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.content.Context
import com.meteomontana.android.domain.port.AuthService
import com.meteomontana.android.domain.chat.ChatLinks
import com.meteomontana.android.domain.port.ChatService
import com.meteomontana.android.domain.usecase.schools.GetRangeScoresUseCase
import com.meteomontana.android.domain.usecase.meetups.GetMeetupByConversationUseCase
import com.meteomontana.android.domain.usecase.meetups.UpdateMyGearUseCase
import com.meteomontana.android.domain.model.MeetupMember
import com.meteomontana.android.domain.model.Meetup
import com.meteomontana.android.domain.model.MeetupGearLine
import com.meteomontana.android.domain.model.MeetupGearStatus
import com.meteomontana.android.ui.meetups.totalGearSummary
import com.meteomontana.android.feature.chat.R
import com.meteomontana.android.push.MutedChatsStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

// Estado y ViewModel del chat de grupo (separados de la pantalla).

data class GroupChatUiState(
    val convId: String,
    val name: String = AppText.get(R.string.w_group),
    val messages: List<ChatService.ChatMessage> = emptyList(),
    /** Quién es cada persona, para su nombre y su foto. */
    val people: Map<String, ChatPerson> = emptyMap(),
    val myUid: String = "",
    val canWrite: Boolean = false,
    val loading: Boolean = true,
    /** true si la ventana en vivo llegó llena → hay mensajes anteriores por cargar. */
    val canLoadMore: Boolean = false,
    val replyingTo: ChatService.ChatMessage? = null,
    // Datos de la quedada asociada (si esta conversación es de una quedada).
    val meetupId: String? = null,
    val schoolLat: Double? = null,
    val schoolLon: Double? = null,
    val schoolName: String? = null,
    val muted: Boolean = false,
    val gearSummary: String? = null,
    /** Material pedido y cubierto (con la mochila de quien usa la app ya sumada); vacio si no se pidio. */
    val gearLines: List<MeetupGearLine> = emptyList(),
    val members: List<MeetupMember> = emptyList(),
    val discipline: String? = null,
    val myGearJson: String? = null,
    val isGym: Boolean = false,
    val placeName: String? = null,
    val firstDay: String? = null,
    /** Nota de la escuela para el primer día. */
    val dayScore: Int? = null,
    val sendFailed: Boolean = false
)

@HiltViewModel
class GroupChatViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val appContext: Context,
    private val chatService: ChatService,
    private val authService: AuthService,
    private val chatPeople: ChatPeople,
    private val getRangeScores: GetRangeScoresUseCase,
    private val getMeetupByConversation: GetMeetupByConversationUseCase,
    private val notifyGroupMessage: com.meteomontana.android.domain.usecase.chat.NotifyGroupMessageUseCase,
    private val updateMyGearUseCase: UpdateMyGearUseCase,
    private val getMyProfile: com.meteomontana.android.domain.usecase.profile.GetMyProfileUseCase,
    private val getMeetupInviteLink: com.meteomontana.android.domain.usecase.meetups.GetMeetupInviteLinkUseCase
) : ViewModel() {
    private val convId: String = checkNotNull(savedStateHandle["convId"])
    private val me: String = authService.currentUid() ?: ""

    private val _state = MutableStateFlow(
        GroupChatUiState(convId = convId, myUid = me,
            muted = MutedChatsStore.isMuted(appContext, convId))
    )
    val state: StateFlow<GroupChatUiState> = _state.asStateFlow()

    private var myMochila: String? = null

    private fun gearLinesOf(meetup: Meetup): List<MeetupGearLine> =
        MeetupGearStatus.lines(MeetupGearStatus.withMochilas(meetup, mapOf(me to myMochila)))

    // Ventana en vivo creciente (igual que el chat 1-a-1): empieza en 50 y +50 al
    // pulsar "Mensajes anteriores". Recorta las lecturas de Firestore al abrir.
    private val messageLimit = MutableStateFlow(ChatService.MESSAGE_PAGE)

    /** Carga otra página de mensajes anteriores (aumenta la ventana en vivo). */
    fun loadOlder() {
        messageLimit.value += ChatService.MESSAGE_PAGE
    }

    init {
        // Quedada asociada a esta conversación (para abrir su detalle desde el
        // título y para el botón "Cómo llegar"). Si no es de una quedada, no pasa nada.
        viewModelScope.launch {
            myMochila = runCatching { getMyProfile().gearJson }.getOrNull()
            val meetup = getMeetupByConversation.execute(convId)
            if (meetup != null) {
                val members = meetup.members
                val gear = totalGearSummary(members, meetup.discipline, meetup.gymId != null)
                val myGear = members.firstOrNull { it.uid == me }?.gearJson
                _state.value = _state.value.copy(
                    meetupId = meetup.id,
                    schoolLat = meetup.schoolLat,
                    schoolLon = meetup.schoolLon,
                    schoolName = meetup.schoolName,
                    isGym = meetup.isGymMeetup,
                    placeName = meetup.placeName ?: meetup.schoolName,
                    firstDay = meetup.days.firstOrNull(),
                    gearSummary = gear.ifEmpty { null },
                    gearLines = gearLinesOf(meetup),
                    members = members,
                    discipline = meetup.discipline,
                    myGearJson = myGear
                )
                loadDayScore(meetup)
            }
        }
        // Datos del grupo (nombre, participantes) + si "borré para mí".
        viewModelScope.launch {
            chatService.observeMyConversations().collect { convs ->
                val conv = convs.firstOrNull { it.id == convId } ?: return@collect
                val people = chatPeople.resolve(conv.participants)
                _state.value = _state.value.copy(
                    name = conv.name ?: AppText.get(R.string.w_group),
                    canWrite = me in conv.participants,
                    people = people
                )
            }
        }
        // Mensajes del grupo (ventana creciente).
        viewModelScope.launch {
            @OptIn(ExperimentalCoroutinesApi::class)
            messageLimit.flatMapLatest { chatService.observeMessages(convId, it) }.collect { msgs ->
                val people = chatPeople.resolve(msgs.map { it.fromUid })
                _state.value = _state.value.copy(
                    messages = msgs, people = people, loading = false,
                    canLoadMore = msgs.size >= messageLimit.value
                )
                runCatching { chatService.markRead(convId) }
            }
        }
    }

    private suspend fun loadDayScore(meetup: Meetup) {
        val day = meetup.days.firstOrNull() ?: return
        if (meetup.schoolId.isBlank()) return
        val score = runCatching { getRangeScores(listOf(meetup.schoolId), listOf(day)) }.getOrNull()?.firstOrNull()?.days?.firstOrNull()?.score
        _state.value = _state.value.copy(dayScore = score)
    }

    fun sendFailedShown() { _state.value = _state.value.copy(sendFailed = false) }

    fun startReply(msg: ChatService.ChatMessage) { _state.value = _state.value.copy(replyingTo = msg) }
    fun cancelReply() { _state.value = _state.value.copy(replyingTo = null) }

    /** Comparte el enlace de invitación al grupo (lo genera el backend). */
    fun shareInvite(context: Context, meetupId: String, groupName: String) {
        viewModelScope.launch {
            val link = runCatching { getMeetupInviteLink.execute(meetupId) }.getOrNull() ?: return@launch
            val text = com.meteomontana.android.domain.util.MeetupShareText.of(groupName, null, emptyList(), link, com.meteomontana.android.util.AppText.lang())
            val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(android.content.Intent.EXTRA_TEXT, text)
            }
            runCatching {
                context.startActivity(android.content.Intent.createChooser(intent, context.getString(R.string.share_utils_v3_invitar_al_grupo)))
            }
        }
    }

    /** Silenciar / reactivar notificaciones de este grupo (solo en este móvil). */
    fun toggleMute() {
        val newMuted = !_state.value.muted
        MutedChatsStore.setMuted(appContext, convId, newMuted)
        _state.value = _state.value.copy(muted = newMuted)
    }

    fun updateMyGear(gearJson: String) {
        val meetupId = _state.value.meetupId ?: return
        viewModelScope.launch {
            try {
                val updated = updateMyGearUseCase.execute(meetupId, gearJson)
                val members = updated.members
                val gear = totalGearSummary(members, updated.discipline, updated.gymId != null)
                val myGear = members.firstOrNull { it.uid == me }?.gearJson
                _state.value = _state.value.copy(
                    gearSummary = gear.ifEmpty { null },
                    gearLines = gearLinesOf(updated),
                    members = members,
                    myGearJson = myGear
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.value = _state.value.copy(sendFailed = true)
            }
        }
    }

    fun send(text: String) {
        if (!_state.value.canWrite || text.isBlank()) return
        val reply = _state.value.replyingTo?.let(ChatMessages::quoted)
        _state.value = _state.value.copy(replyingTo = null)
        viewModelScope.launch {
            val ok = runCatching {
                chatService.sendGroupMessage(
                    convId, text,
                    replyToId = reply?.id, replyText = reply?.text, replyFromUid = reply?.fromUid
                )
            }.isSuccess
            if (ok) runCatching { notifyGroupMessage(convId, ChatLinks.preview(text)) }
            else _state.value = _state.value.copy(sendFailed = true)
        }
    }
}
