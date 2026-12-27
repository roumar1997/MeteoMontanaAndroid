package com.meteomontana.android.domain.chat

import com.meteomontana.android.domain.model.PublicProfile
import com.meteomontana.android.domain.repository.ProfileCache
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ChatDirectoryTest {
    private fun profile(uid: String, name: String?) =
        PublicProfile(uid = uid, username = name, displayName = null, photoUrl = null, bio = null, topGrade = null)

    private class Saved(private val people: Map<String, PublicProfile>) : ProfileCache {
        override suspend fun save(profile: PublicProfile) = Unit
        override suspend fun load(uid: String) = people[uid]
    }

    @Test fun `lo guardado sale al momento sin esperar al servidor`() = runTest {
        val directory = ChatDirectory(Saved(mapOf("a" to profile("a", "ana")))) { delay(60_000); profile(it, it) }
        assertEquals("@ana", directory.watch(listOf("a", "b")).first().getValue("a").name)
        assertEquals(0, currentTime)
    }

    @Test fun `se piden varios a la vez`() = runTest {
        val directory = ChatDirectory { delay(1_000); profile(it, it) }
        val last = directory.watch((1..68).map { "u$it" }).toList().last()
        assertEquals(68, last.size)
        assertEquals(9_000, currentTime)
    }

    @Test fun `quien falla no frena a los demas y se reintenta`() = runTest {
        var broken = true
        val asked = mutableListOf<String>()
        val directory = ChatDirectory { asked += it; if (it == "b" && broken) error("sin red"); profile(it, it) }
        assertEquals(setOf("a"), directory.watch(listOf("a", "b")).toList().last().keys)
        broken = false
        assertEquals(setOf("a", "b"), directory.watch(listOf("a", "b")).toList().last().keys)
        assertEquals(listOf("a", "b", "b"), asked)
    }

    @Test fun `sin nombre de usuario no sale una arroba suelta`() {
        assertTrue(ChatDirectory.nameOf(profile("abcdefgh", " ")) == "abcdef")
    }
}
