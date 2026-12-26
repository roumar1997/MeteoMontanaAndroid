package com.meteomontana.android.chat

import com.google.android.gms.tasks.Tasks
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.WriteBatch
import com.meteomontana.android.data.chat.FirebaseChatService
import com.meteomontana.android.data.chat.countOf
import com.meteomontana.android.data.chat.dateOf
import com.meteomontana.android.data.chat.textOf
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Date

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

    private fun fields(vararg values: Pair<String, Any>) = mockk<DocumentSnapshot>().also { doc ->
        values.forEach { (field, value) -> every { doc.get(field) } returns value }
    }

    @Test fun `un campo con otro tipo no cierra la app`() {
        val good = fields("text" to "hola", "unread_me" to 3L, "lastAt" to Timestamp(Date(1_000)))
        assertEquals("hola", good.textOf("text"))
        assertEquals(3L, good.countOf("unread_me"))
        assertEquals(Date(1_000), good.dateOf("lastAt"))

        val tampered = fields("text" to 7L, "unread_me" to "tres", "lastAt" to "ayer")
        assertNull(tampered.textOf("text"))
        assertNull(tampered.countOf("unread_me"))
        assertNull(tampered.dateOf("lastAt"))
    }
}
