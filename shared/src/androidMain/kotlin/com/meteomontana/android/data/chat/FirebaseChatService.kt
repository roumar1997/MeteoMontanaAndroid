package com.meteomontana.android.data.chat

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.meteomontana.android.domain.port.ChatService
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Date

private fun Date?.toMillis(): Long? = this?.time

class FirebaseChatService(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth
) : ChatService {

    private val convsCol = firestore.collection("conversations")

    override fun convIdFor(uidA: String, uidB: String): String =
        listOf(uidA, uidB).sorted().joinToString("_")

    override fun observeMyConversations(): Flow<List<ChatService.Conversation>> = callbackFlow {
        val me = auth.currentUser?.uid ?: run { close(); return@callbackFlow }
        val listener = convsCol
            .whereArrayContains("participants", me)
            .orderBy("lastAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snap, err ->
                // NO propagar el error: cerrar el Flow limpio. Un PERMISSION_DENIED
                // es ESPERADO al salir de un grupo o al hacer logout (dejas de tener
                // acceso a esa colección) — propagarlo con close(err) crasheaba la app
                // (excepción sin capturar en el colector). Cerrar sin error solo detiene
                // las actualizaciones de ese listener.
                if (err != null) { close(); return@addSnapshotListener }
                val list = snap?.documents?.mapNotNull { doc ->
                    val participants = (doc.get("participants") as? List<*>)
                        ?.filterIsInstance<String>() ?: emptyList()
                    if (participants.isEmpty()) return@mapNotNull null
                    ChatService.Conversation(
                        id = doc.id,
                        participants = participants,
                        lastMessage = doc.textOf("lastMessage"),
                        lastFromUid = doc.textOf("lastFromUid"),
                        lastAtMillis = doc.dateOf("lastAt").toMillis(),
                        unreadCount = doc.countOf("unread_$me") ?: 0L,
                        clearedAtMillis = doc.dateOf("cleared_$me").toMillis(),
                        isGroup = doc.flagOf("isGroup") ?: false,
                        name = doc.textOf("name")
                    )
                } ?: emptyList()
                trySend(list)
            }
        awaitClose { listener.remove() }
    }

    override fun observeMessages(convId: String, limit: Int): Flow<List<ChatService.ChatMessage>> = callbackFlow {
        val listener = convsCol.document(convId).collection("messages")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limitToLast(limit.toLong())
            .addSnapshotListener { snap, err ->
                // NO propagar el error: cerrar el Flow limpio. Un PERMISSION_DENIED
                // es ESPERADO al salir de un grupo o al hacer logout (dejas de tener
                // acceso a esa colección) — propagarlo con close(err) crasheaba la app
                // (excepción sin capturar en el colector). Cerrar sin error solo detiene
                // las actualizaciones de ese listener.
                if (err != null) { close(); return@addSnapshotListener }
                val msgs = snap?.documents?.map { d ->
                    ChatService.ChatMessage(
                        id = d.id,
                        fromUid = d.textOf("fromUid") ?: "",
                        text = d.textOf("text") ?: "",
                        createdAtMillis = d.dateOf("createdAt").toMillis(),
                        replyToId = d.textOf("replyToId"),
                        replyText = d.textOf("replyText"),
                        replyFromUid = d.textOf("replyFromUid")
                    )
                } ?: emptyList()
                trySend(msgs)
            }
        awaitClose { listener.remove() }
    }

    // El mensaje y el documento de la conversación van en un solo lote: se guardan (y se encolan sin red) los dos o ninguno.
    // Por separado, salir del chat entre medias dejaba el mensaje entregado pero sin «sin leer» ni último mensaje.
    // Las reglas exigen que la conversación exista ya (la crea el servidor) y que `participants` no cambie.
    override suspend fun sendMessage(
        otherUid: String,
        text: String,
        replyToId: String?,
        replyText: String?,
        replyFromUid: String?
    ) {
        val me = auth.currentUser?.uid ?: return
        if (text.isBlank() || text.length > 1000) return
        val convId = convIdFor(me, otherUid)
        val ref = convsCol.document(convId)
        val msgRef = ref.collection("messages").document()
        val now = Date()
        firestore.batch().set(msgRef, messageData(me, text, now, replyToId, replyText, replyFromUid)).set(
            ref,
            mapOf(
                "participants" to listOf(me, otherUid).sorted(),
                "lastMessage" to text.trim(),
                "lastFromUid" to me,
                "lastAt" to now,
                "unread_$otherUid" to FieldValue.increment(1)
            ),
            SetOptions.merge()
        ).commit().await()
    }

    override suspend fun sendGroupMessage(
        convId: String,
        text: String,
        replyToId: String?,
        replyText: String?,
        replyFromUid: String?
    ) {
        val me = auth.currentUser?.uid ?: return
        if (text.isBlank() || text.length > 1000) return
        val ref = convsCol.document(convId)
        // Necesito los participantes para subir el contador de no-leídos a todos
        // menos a mí. El doc del grupo lo creó el backend (con participants).
        val snap = ref.get().await()
        val participants = (snap.get("participants") as? List<*>)
            ?.filterIsInstance<String>() ?: emptyList()
        val now = Date()
        val update = hashMapOf<String, Any>(
            "lastMessage" to text.trim(),
            "lastFromUid" to me,
            "lastAt" to now
        )
        participants.filter { it != me }.forEach { uid ->
            update["unread_$uid"] = FieldValue.increment(1)
        }
        firestore.batch()
            .set(ref.collection("messages").document(), messageData(me, text, now, replyToId, replyText, replyFromUid))
            .set(ref, update, SetOptions.merge())
            .commit().await()
    }

    /** Construye el documento del mensaje; añade los campos de respuesta solo si
     *  es una respuesta (mantiene limpios los mensajes normales). */
    private fun messageData(
        me: String, text: String, now: Date,
        replyToId: String?, replyText: String?, replyFromUid: String?
    ): Map<String, Any> {
        val data = hashMapOf<String, Any>(
            "fromUid" to me,
            "text" to text.trim(),
            "createdAt" to now
        )
        if (replyToId != null) {
            data["replyToId"] = replyToId
            if (replyText != null) data["replyText"] = replyText
            if (replyFromUid != null) data["replyFromUid"] = replyFromUid
        }
        return data
    }

    override suspend fun markRead(convId: String) {
        val me = auth.currentUser?.uid ?: return
        convsCol.document(convId).set(
            mapOf("unread_$me" to 0),
            SetOptions.merge()
        ).await()
    }

    override suspend fun markUnread(convId: String) {
        val me = auth.currentUser?.uid ?: return
        convsCol.document(convId).set(
            mapOf("unread_$me" to 1),
            SetOptions.merge()
        ).await()
    }

    override suspend fun deleteConversation(convId: String) {
        // "Borrar para mí": marca cleared_<me> = ahora. No toca los datos del otro.
        val me = auth.currentUser?.uid ?: return
        convsCol.document(convId).set(
            mapOf("cleared_$me" to Date()),
            SetOptions.merge()
        ).await()
    }
}

// Un campo con otro tipo (un cliente manipulado) no puede cerrar la app: `getString`, `getLong` y `getDate` lanzan si no cuadra.
fun DocumentSnapshot.textOf(field: String): String? = get(field) as? String
fun DocumentSnapshot.countOf(field: String): Long? = (get(field) as? Number)?.toLong()
fun DocumentSnapshot.flagOf(field: String): Boolean? = get(field) as? Boolean
fun DocumentSnapshot.dateOf(field: String): java.util.Date? = (get(field) as? com.google.firebase.Timestamp)?.toDate()
