package com.meteomontana.android.screenshots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.meteomontana.android.domain.model.MeetupMember
import com.meteomontana.android.domain.model.presence.PresencePlace
import com.meteomontana.android.domain.port.ChatService.ChatMessage
import com.meteomontana.android.ui.screens.chat.ChatComposer
import com.meteomontana.android.domain.chat.ChatPerson
import com.meteomontana.android.domain.chat.ChatRow
import com.meteomontana.android.domain.chat.ChatRowKind
import com.meteomontana.android.domain.chat.ChatTarget
import com.meteomontana.android.ui.screens.chat.ChatThread
import com.meteomontana.android.ui.screens.chat.ConversationActions
import com.meteomontana.android.ui.screens.chat.ConversationUi
import com.meteomontana.android.ui.screens.chat.GroupChatUiState
import com.meteomontana.android.ui.screens.chat.MeetupChatCard
import com.meteomontana.android.ui.screens.chat.ReplyDraft
import com.meteomontana.android.ui.screens.chat.chatRows
import androidx.compose.material3.MaterialTheme
import com.meteomontana.android.domain.chat.ChatCard
import com.meteomontana.android.domain.chat.ChatLink
import com.meteomontana.android.domain.chat.ResolveChatCardUseCase
import com.meteomontana.android.domain.model.BlockLine
import com.meteomontana.android.ui.screens.chat.ChatCardView
import com.meteomontana.android.ui.screens.chat.ChatCardsViewModel
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/** Chats: los mensajes, la caja de escribir, la tarjeta de una quedada y la lista. Todo con gente inventada. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w411dp-h900dp-xxhdpi")
class ChatScreenshotTest {
    @get:Rule val rule = createComposeRule()

    @Before fun fixedClock() = TimeZone.setDefault(TimeZone.getTimeZone("UTC"))

    private val start = 1_736_935_500_000 // 15 de enero de 2025, 10:05 UTC

    private fun msg(id: Int, from: String, text: String, reply: ChatMessage? = null) =
        ChatMessage("$id", from, text, start + id * 60_000L, reply?.id, reply?.text, reply?.fromUid)

    @Test fun conversation() {
        val question = msg(3, "u2", "¿Alguien ha probado esta? Voy para allá")
        val ui = ConversationUi(
            myUid = "me", loading = false, people = mapOf("u1" to ChatPerson("@ejemplo_uno"), "u2" to ChatPerson("@ejemplo_dos")),
            messages = listOf(
                msg(1, "u1", "Seca del todo. Sopla un poco arriba."), msg(2, "u1", "Estamos al sol"), question,
                msg(4, "u1", "Yo la tengo a medias, te espero", question), msg(5, "me", "Ok"), msg(6, "me", "Subo en media hora con dos crash pads y la mira de https://climbingteams.com")
            )
        )
        val actions = ConversationActions({}, {}, {}, {}, {}, {}, {}, {})
        rule.captureVariants("chat", "conversation") { Box(androidx.compose.ui.Modifier.height(640.dp)) { ChatThread(ui, actions, {}) { _, _, _ -> } } }
    }

    @Test fun composerAndMeetup() {
        val state = GroupChatUiState(
            convId = "c", name = "Mañana de bloque", placeName = "Zarzalejo", firstDay = "2026-12-24", dayScore = 91, schoolLat = 40.5, schoolLon = -4.1,
            gearSummary = "3 crash pads", members = listOf("a", "b", "c").map { MeetupMember(it, it, null, null, null) }
        )
        rule.captureVariants("chat", "composer") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MeetupChatCard(state, {}, {}, {}, { _, _ -> })
                ChatComposer("", {}, {}, {}, null, {})
                ChatComposer("Voy contigo", {}, {}, {}, ReplyDraft("@ejemplo_dos", "¿Alguien ha probado esta? Voy para allá"), {})
            }
        }
    }

    @Test fun list() {
        val rows = listOf(
            ChatRow("1", ChatRowKind.GYM, "Rocódromo de ejemplo", "Ese a 40° es otra cosa", "@ejemplo_dos", start, 2, target = ChatTarget.Place(PresencePlace.Gym(1), "x")),
            ChatRow("2", ChatRowKind.PERSON, "@ejemplo_uno", "Al segundo pegue", "", start, target = ChatTarget.Person("u1", "2")),
            ChatRow("3", ChatRowKind.GROUP, "Los del jueves con un nombre bastante largo", "Una quedada", "Tú", start, 12, muted = true, target = ChatTarget.Group("3"))
        )
        rule.captureVariants("chat", "list") { LazyColumn { chatRows(rows, {}, {}, {}) } }
    }

    @Test fun cards() {
        val line = ChatLink.Line("s", "l")
        val school = ChatLink.School("s")
        val board = ChatLink.Board("KILTER", "Bloque de ejemplo", "7A", 40)
        val gone = ChatLink.School("borrada")
        val resolve = mockk<ResolveChatCardUseCase>()
        every { resolve.watch(any()) } returns flowOf(null)
        every { resolve.watch(line) } returns flowOf(ChatCard.Line(BlockLine("", "Línea de ejemplo", "7a+", "SIT", null, 0), null, 2, "Zarzalejo", "Mundo al revés"))
        every { resolve.watch(school) } returns flowOf(ChatCard.School("Zarzalejo", 40.5, -4.1, 91, dryRock = true))
        every { resolve.watch(board) } returns flowOf(ChatCard.Board("KILTER", "Bloque de ejemplo", "7A", 40))
        val cards = ChatCardsViewModel(resolve)
        rule.captureVariants("chat", "cards") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(line, school, board, gone).forEach { ChatCardView(it, null, cards, MaterialTheme.colorScheme.onBackground) {} }
            }
        }
    }
}
