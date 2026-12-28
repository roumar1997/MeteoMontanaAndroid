package com.meteomontana.android.community

import com.meteomontana.android.domain.model.FeedComment
import com.meteomontana.android.domain.repository.FeedRepository
import com.meteomontana.android.domain.usecase.feed.AddFeedCommentUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class AddFeedCommentTest {
    private val repo: FeedRepository = mockk()
    private val add = AddFeedCommentUseCase(repo)

    private fun comment(id: String, text: String) =
        FeedComment(id = id, postId = 1, uid = "uid1", author = ana, text = text, createdAt = "2026-12-28T10:00:00", mine = true)

    @Test fun `si se guardo pero se perdio la respuesta, reintentar no lo repite`() = runTest {
        coEvery { repo.addComment(1, "hola", null) } throws java.io.IOException()
        coEvery { repo.getComments(1) } returns listOf(comment("viejo", "hola"), comment("nuevo", "hola"))
        runCatching { add(1, "hola", null, setOf("viejo")) }
        assertEquals("nuevo", add(1, "hola", null, setOf("viejo")).id)
        coVerify(exactly = 1) { repo.addComment(any(), any(), any()) }
    }

    @Test fun `si no se guardo, reintentar lo manda aunque ya hubiera otro igual`() = runTest {
        coEvery { repo.addComment(1, "hola", null) } throws java.io.IOException() andThen comment("nuevo", "hola")
        coEvery { repo.getComments(1) } returns listOf(comment("viejo", "hola"))
        runCatching { add(1, "hola", null, setOf("viejo")) }
        assertEquals("nuevo", add(1, "hola", null, setOf("viejo")).id)
    }

    @Test fun `repetir a proposito uno que salio bien no mira nada`() = runTest {
        coEvery { repo.addComment(1, "jaja", null) } returns comment("a", "jaja") andThen comment("b", "jaja")
        assertEquals(listOf("a", "b"), listOf(add(1, "jaja", null, emptySet()).id, add(1, "jaja", null, setOf("a")).id))
        coVerify(exactly = 0) { repo.getComments(any()) }
    }
}
