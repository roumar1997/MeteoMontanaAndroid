package com.meteomontana.android.domain.chat

import com.meteomontana.android.domain.port.ChatService
import com.meteomontana.android.domain.repository.ChatPushRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

/** Enviar y salir del chat dejaba al otro sin aviso: el envío se cortaba con la pantalla. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ChatSenderTest {
    private val done = mutableListOf<String>()
    private var written = CompletableDeferred(Unit)
    private var pushFails = false

    private val chat = object : ChatService {
        override fun convIdFor(uidA: String, uidB: String) = "$uidA$uidB"
        override fun observeMyConversations(): Flow<List<ChatService.Conversation>> = emptyFlow()
        override fun observeMessages(convId: String, limit: Int): Flow<List<ChatService.ChatMessage>> = emptyFlow()
        override suspend fun sendMessage(otherUid: String, text: String, replyToId: String?, replyText: String?, replyFromUid: String?) {
            written.await(); done += "write"
        }
        override suspend fun sendGroupMessage(convId: String, text: String, replyToId: String?, replyText: String?, replyFromUid: String?) {
            written.await(); done += "write"
        }
        override suspend fun markRead(convId: String) = Unit
        override suspend fun markUnread(convId: String) = Unit
        override suspend fun deleteConversation(convId: String) = Unit
    }
    private val push = object : ChatPushRepository {
        override suspend fun startConversation(toUid: String) { done += "start" }
        override suspend fun notifyMessage(toUid: String, preview: String) { if (pushFails) error("500"); done += "push" }
        override suspend fun notifyGroup(convId: String, preview: String) { done += "push" }
    }

    private fun TestScope.sender() = ChatSender(chat, push, CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler)))

    @Test fun leavingTheScreenDoesNotCutTheNotice() = runTest {
        written = CompletableDeferred()
        val sender = sender()
        val screen = launch { sender.toGroup("g", "hola", null) }
        runCurrent()
        screen.cancel()
        written.complete(Unit)
        runCurrent()
        assertEquals(listOf("write", "push"), done)
    }

    @Test fun onlyANewConversationIsStarted() = runTest {
        sender().toPerson("beto", "hola", null, exists = false)
        sender().toPerson("beto", "hola", null, exists = true)
        assertEquals(listOf("start", "write", "push", "write", "push"), done)
    }

    @Test fun aFailedNoticeIsNotAFailedMessageButAFailedWriteIs() = runTest {
        pushFails = true
        sender().toPerson("beto", "hola", null, exists = true)
        written = CompletableDeferred<Unit>().apply { completeExceptionally(IllegalStateException("denegado")) }
        assertFails { sender().toPerson("beto", "hola", null, exists = true) }
    }
}
