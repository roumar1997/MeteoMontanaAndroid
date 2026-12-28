package com.meteomontana.android.community

import com.meteomontana.android.domain.model.FeedComment
import com.meteomontana.android.domain.usecase.feed.AddFeedCommentUseCase
import com.meteomontana.android.domain.usecase.feed.DeleteFeedCommentUseCase
import com.meteomontana.android.domain.usecase.feed.GetFeedCommentsUseCase
import com.meteomontana.android.domain.usecase.feed.LikeFeedCommentUseCase
import com.meteomontana.android.domain.usecase.feed.FeedThreads
import com.meteomontana.android.ui.screens.community.FeedCommentsViewModel
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FeedCommentsViewModelTest {
    private val get: GetFeedCommentsUseCase = mockk()
    private val add: AddFeedCommentUseCase = mockk()
    private val delete: DeleteFeedCommentUseCase = mockk()
    private val like: LikeFeedCommentUseCase = mockk()

    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun comment(id: String, parent: String? = null) = FeedComment(
        id = id, postId = 1, uid = "uid1", author = ana, text = id, createdAt = "2026-07-19T11:00:00", mine = true, parentId = parent
    )
    private fun vm() = FeedCommentsViewModel(get, add, delete, like, mockk())

    @Test fun `que no lleguen no es lo mismo que no haber ninguno`() = runTest {
        coEvery { get(1) } throws RuntimeException("500")
        coEvery { get(2) } returns emptyList()
        val vm = vm()
        vm.load(1); advanceUntilIdle()
        assertTrue(vm.state.value.failed)
        assertEquals(null, vm.state.value.total)
        vm.load(2); advanceUntilIdle()
        assertFalse(vm.state.value.failed)
    }

    @Test fun `un comentario que no sale se avisa y no aparece`() = runTest {
        coEvery { get(1) } returns emptyList()
        coEvery { add(1, "hola", null, any()) } throws RuntimeException("500") andThen comment("c1")
        val vm = vm(); vm.load(1); advanceUntilIdle()
        val sent = mutableListOf<Boolean>()
        vm.add("hola", null) { sent += it }; advanceUntilIdle()
        assertTrue(vm.state.value.comments.isEmpty())
        vm.add("hola", null) { sent += it }; advanceUntilIdle()
        assertEquals(listOf(false, true), sent)
        assertEquals(listOf("c1"), vm.state.value.comments.map { it.id })
    }

    @Test fun `borrar que falla lo deja donde estaba`() = runTest {
        coEvery { get(1) } returns listOf(comment("c1"))
        coEvery { delete("c1") } throws RuntimeException("500")
        val vm = vm(); vm.load(1); advanceUntilIdle()
        var done = true
        vm.delete(comment("c1")) { done = it }; advanceUntilIdle()
        assertFalse(done)
        assertEquals(1, vm.state.value.comments.size)
    }

    @Test fun `borrar uno con respuestas las quita y dice cuantos se han ido`() = runTest {
        coEvery { get(1) } returns listOf(comment("a"), comment("a1", "a"), comment("a2", "a1"), comment("b"))
        coEvery { delete("a") } returns Unit
        val vm = vm(); vm.load(1); advanceUntilIdle()
        var done = false
        vm.delete(comment("a")) { done = it }; advanceUntilIdle()
        assertTrue(done)
        assertEquals(1, vm.state.value.total)
        assertEquals(listOf("b"), vm.state.value.comments.map { it.id })
    }

    @Test fun `el me gusta que falla vuelve a como estaba`() = runTest {
        coEvery { get(1) } returns listOf(comment("c1"))
        coEvery { like("c1") } throws RuntimeException("500")
        val vm = vm(); vm.load(1); advanceUntilIdle()
        vm.toggleLike(comment("c1"))
        assertTrue(vm.state.value.comments.first().likedByMe)
        advanceUntilIdle()
        assertFalse(vm.state.value.comments.first().likedByMe)
    }

    @Test fun `cada respuesta va debajo de su hilo`() {
        val list = listOf(comment("a"), comment("b"), comment("a1", "a"), comment("b1", "b"), comment("a2", "a1"), comment("x", "borrado"))
        assertEquals(listOf("a", "a1", "a2", "b", "b1", "x"), FeedThreads.order(list).map { it.id })
    }

    @Test fun `al responder se nombra a quien lo escribio`() {
        assertEquals("@ana ", FeedThreads.mention(comment("c")))
        assertEquals("Ana ", FeedThreads.mention(comment("c").copy(author = ana.copy(username = null))))
    }
}
