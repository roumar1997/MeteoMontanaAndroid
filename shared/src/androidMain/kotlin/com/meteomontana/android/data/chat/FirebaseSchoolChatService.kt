package com.meteomontana.android.data.chat

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.meteomontana.android.domain.chat.ChatMessages
import com.meteomontana.android.domain.port.ChatService
import com.meteomontana.android.domain.port.SchoolChatService
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Date

/**
 * Implementación Android del chat ABIERTO de una escuela: colección
 * `school_chats/{schoolId}/messages` (mismas reglas de Firestore que usa
 * iOS — ver `firestore.rules` del repo de la web). Espejo de
 * [IosSchoolChatBridge] pero sin necesitar puente: Android habla con
 * Firestore directamente, igual que [FirebaseChatService].
 */
class FirebaseSchoolChatService(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth
) : SchoolChatService {

    private fun messagesCol(schoolId: String) =
        firestore.collection("school_chats").document(schoolId).collection("messages")

    override fun observeMessages(schoolId: String, limit: Int): Flow<List<ChatService.ChatMessage>> = callbackFlow {
        val listener = messagesCol(schoolId)
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limitToLast(limit.toLong())
            .addSnapshotListener { snap, err ->
                if (err != null) { close(err); return@addSnapshotListener }
                val msgs = snap?.documents?.map { d ->
                    ChatService.ChatMessage(
                        id = d.id,
                        fromUid = d.getString("fromUid") ?: "",
                        text = d.getString("text") ?: "",
                        createdAtMillis = d.getDate("createdAt")?.time,
                        replyToId = d.getString("replyToId"),
                        replyText = d.getString("replyText"),
                        replyFromUid = d.getString("replyFromUid")
                    )
                } ?: emptyList()
                trySend(ChatMessages.recent(msgs, System.currentTimeMillis()))
            }
        awaitClose { listener.remove() }
    }

    @Throws(Exception::class)
    override suspend fun sendMessage(schoolId: String, text: String, replyTo: ChatService.ChatMessage?) {
        val me = auth.currentUser?.uid ?: return
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.length > SchoolChatService.MAX_TEXT) return
        messagesCol(schoolId).document().set(
            buildMap {
                put("fromUid", me)
                put("text", trimmed)
                put("createdAt", Date())
                if (replyTo != null) {
                    put("replyToId", replyTo.id)
                    put("replyText", replyTo.text)
                    put("replyFromUid", replyTo.fromUid)
                }
            }
        ).await()
    }
}
