package com.meteomontana.android.chat

import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.WriteBatch
import com.meteomontana.android.data.chat.FirebaseChatService
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Mensaje y conversación viajan en un solo lote, con los mismos campos de siempre: las versiones antiguas leen lo mismo. */
class FirebaseChatBatchTest {
    private val message = mockk<DocumentReference>()
    private val conversation = mockk<DocumentReference> {
        every { collection("messages") } returns mockk { every { document() } returns message }
    }
    private val snapshot = mockk<DocumentSnapshot>()
    private val written = mutableMapOf<DocumentReference, Map<*, *>>()
    private val batch = mockk<WriteBatch>()
    private val conversations = mockk<CollectionReference> { every { document(any()) } returns conversation }
    private val firestore = mockk<FirebaseFirestore> {
        every { collection("conversations") } returns conversations
        every { batch() } returns batch
    }
    private val auth = mockk<FirebaseAuth> { every { currentUser } returns mockk { every { uid } returns "me" } }

    init {
        every { snapshot.get("participants") } returns listOf("me", "b", "c")
        every { conversation.get() } returns Tasks.forResult(snapshot)
        every { batch.set(any(), any<Any>()) } answers { written[firstArg()] = secondArg(); batch }
        every { batch.set(any(), any<Any>(), any<SetOptions>()) } answers { written[firstArg()] = secondArg(); batch }
        every { batch.commit() } returns Tasks.forResult(null)
    }

    @Test fun `entre dos`() = runTest {
        FirebaseChatService(firestore, auth).sendMessage("b", " hola ", null, null, null)
        assertEquals(setOf("fromUid", "text", "createdAt"), written[message]?.keys)
        assertEquals(setOf("participants", "lastMessage", "lastFromUid", "lastAt", "unread_b"), written[conversation]?.keys)
        assertEquals(listOf("b", "me"), written[conversation]?.get("participants"))
        assertEquals("hola", written[message]?.get("text"))
        verify(exactly = 1) { batch.commit() }
    }

    @Test fun `en grupo suma sin leer a todos menos a mi`() = runTest {
        FirebaseChatService(firestore, auth).sendGroupMessage("g", "hola", "m1", "cita", "b")
        assertEquals(setOf("fromUid", "text", "createdAt", "replyToId", "replyText", "replyFromUid"), written[message]?.keys)
        assertEquals(setOf("lastMessage", "lastFromUid", "lastAt", "unread_b", "unread_c"), written[conversation]?.keys)
        verify(exactly = 1) { batch.commit() }
    }
}
