package com.meteomontana.android.chat

import com.meteomontana.android.domain.chat.ChatCard
import com.meteomontana.android.domain.chat.ChatLink
import com.meteomontana.android.domain.chat.ResolveChatCardUseCase
import com.meteomontana.android.domain.model.Meetup
import com.meteomontana.android.domain.repository.MeetupRepository
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ResolveChatCardTest {
    private val meetups: MeetupRepository = mockk()
    private val resolve = ResolveChatCardUseCase(mockk(), mockk(), meetups, mockk())

    @Test fun `la que falla por la red se vuelve a probar sola`() = runTest {
        val meetup: Meetup = mockk()
        coEvery { meetups.getMeetup("q") } throws java.io.IOException() andThen meetup
        assertEquals(listOf(null, ChatCard.Meetup(meetup)), resolve.watch(ChatLink.Meetup("q")).toList())
    }

    @Test fun `la que ya no existe se deja de buscar`() = runTest {
        coEvery { meetups.getMeetup("q") } returns null
        assertEquals(listOf(null, null, null, null), resolve.watch(ChatLink.Meetup("q")).toList())
    }
}
