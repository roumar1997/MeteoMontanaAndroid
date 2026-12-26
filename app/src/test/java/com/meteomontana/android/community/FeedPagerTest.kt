package com.meteomontana.android.community

import com.meteomontana.android.EsTextSource
import com.meteomontana.android.domain.model.FeedPost
import com.meteomontana.android.domain.usecase.feed.DeleteFeedPostUseCase
import com.meteomontana.android.domain.usecase.feed.LikeFeedPostUseCase
import com.meteomontana.android.domain.usecase.feed.UnlikeFeedPostUseCase
import com.meteomontana.android.ui.screens.community.FeedPager
import com.meteomontana.android.ui.screens.community.FeedPostActions
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.UnknownHostException

/** La lista de publicaciones: páginas, «me gusta» que se deshacen si fallan y qué se enseña cuando no hay red. */
@OptIn(ExperimentalCoroutinesApi::class)
class FeedPagerTest {
    init { EsTextSource.install() }

    private val like: LikeFeedPostUseCase = mockk()
    private val delete: DeleteFeedPostUseCase = mockk()
    private val unlike: UnlikeFeedPostUseCase = mockk()
    private val actions = FeedPostActions(like, unlike, delete)

    private fun TestScope.pager(fetch: suspend (Long?) -> List<FeedPost>) = FeedPager(this, actions, fetch).also { it.load(); advanceUntilIdle() }
    private val FeedPager.ids get() = state.value.posts.map { it.id }

    /** El servidor quita de la página a gente bloqueada: con una corta se daba por terminado el Feed. */
    @Test fun `una pagina corta no es la ultima, una vacia si`() = runTest {
        val pager = pager { before -> if (before == null) listOf(post(5), post(4)) else if (before == 4L) listOf(post(2)) else emptyList() }
        assertFalse(pager.state.value.endReached)
        assertFalse(pager.state.value.loading)
        pager.loadMore(); advanceUntilIdle()
        assertFalse(pager.state.value.endReached)
        pager.loadMore(); advanceUntilIdle()
        assertEquals(listOf(5L, 4L, 2L), pager.ids)
        assertTrue(pager.state.value.endReached)
    }

    @Test fun `tirar para recargar empieza de cero sin vaciar mientras llega`() = runTest {
        var hold: CompletableDeferred<List<FeedPost>>? = null
        val pager = pager { before -> hold?.await() ?: if (before == null) page(40) else page(before - 1) }
        pager.loadMore(); advanceUntilIdle()
        hold = CompletableDeferred()
        pager.load(); advanceUntilIdle()
        // Se tira mientras ya se estaba poniendo al día sola: cuenta igual.
        pager.load(pulled = true); advanceUntilIdle()
        assertEquals(40, pager.ids.size)
        hold!!.complete(page(40).drop(1)); advanceUntilIdle()
        assertEquals((39L downTo 21L).toList(), pager.ids)
        assertFalse(pager.state.value.refreshing)
        assertFalse(pager.state.value.endReached)
    }

    @Test fun `una recarga pedida antes del me gusta no lo apaga`() = runTest {
        coEvery { like(1) } returns 4L
        var hold: CompletableDeferred<List<FeedPost>>? = null
        val pager = pager { hold?.await() ?: listOf(post(1, likes = 3)) }
        hold = CompletableDeferred()
        pager.load(); advanceUntilIdle()
        pager.toggleLike(pager.state.value.posts.first()); advanceUntilIdle()
        hold!!.complete(listOf(post(1, likes = 3))); advanceUntilIdle()
        assertTrue(pager.state.value.posts.first().likedByMe)
        assertEquals(4, pager.state.value.posts.first().likeCount)
    }

    @Test fun `dos toques seguidos se mandan en orden y queda el ultimo`() = runTest {
        val answer = CompletableDeferred<Long>()
        val sent = mutableListOf<String>()
        coEvery { like(1) } coAnswers { sent += "si"; answer.await() }
        coEvery { unlike(1) } answers { sent += "no"; 3L }
        val pager = pager { listOf(post(1, likes = 3)) }
        val painted = pager.state.value.posts.first()
        pager.toggleLike(painted); advanceUntilIdle()
        pager.toggleLike(painted); advanceUntilIdle()
        assertEquals("el segundo espera al primero", listOf("si"), sent)
        answer.complete(4); advanceUntilIdle()
        assertEquals(listOf("si", "no"), sent)
        assertFalse(pager.state.value.posts.first().likedByMe)
        assertEquals(3, pager.state.value.posts.first().likeCount)
    }

    @Test fun `el me gusta se ve al momento y luego vale lo que dice el servidor`() = runTest {
        coEvery { like(1) } returns 10L
        val pager = pager { listOf(post(1, likes = 3)) }
        pager.toggleLike(pager.state.value.posts.first())
        assertEquals(4, pager.state.value.posts.first().likeCount)
        advanceUntilIdle()
        assertEquals(10, pager.state.value.posts.first().likeCount)
        assertTrue(pager.state.value.posts.first().likedByMe)
    }

    @Test fun `el me gusta que falla vuelve a como estaba`() = runTest {
        coEvery { like(1) } throws RuntimeException("500")
        val pager = pager { listOf(post(1, likes = 3)) }
        pager.toggleLike(pager.state.value.posts.first()); advanceUntilIdle()
        assertEquals(3, pager.state.value.posts.first().likeCount)
        assertFalse(pager.state.value.posts.first().likedByMe)
    }

    @Test fun `la pagina siguiente se pide desde la ultima y no repite`() = runTest {
        val pager = pager { before -> if (before == null) page(40) else listOf(post(21), post(20)).also { assertEquals(21L, before) } }
        pager.loadMore(); advanceUntilIdle()
        assertEquals((40L downTo 20L).toList(), pager.ids)
    }

    @Test fun `si la pagina siguiente falla se puede reintentar`() = runTest {
        var broken = true
        val pager = pager { before -> if (before == null) page(40) else if (broken) throw UnknownHostException() else listOf(post(20)) }
        pager.loadMore(); advanceUntilIdle()
        assertTrue(pager.state.value.moreFailed)
        assertFalse(pager.state.value.loadingMore)
        broken = false
        pager.loadMore(); advanceUntilIdle()
        assertFalse(pager.state.value.moreFailed)
        assertEquals(21, pager.ids.size)
    }

    @Test fun `al ponerse al dia no se pierde lo que ya se habia bajado`() = runTest {
        var newest = 40L
        val pager = pager { before -> if (before == null) page(newest) else page(before - 1) }
        pager.loadMore(); advanceUntilIdle()
        newest = 41
        pager.load(); advanceUntilIdle()
        assertEquals((41L downTo 1L).toList(), pager.ids)
    }

    @Test fun `si han entrado mas de una pagina no deja un hueco en medio`() = runTest {
        var newest = 40L
        val pager = pager { before -> if (before == null) page(newest) else page(before - 1) }
        newest = 100
        pager.load(); advanceUntilIdle()
        assertEquals((100L downTo 81L).toList(), pager.ids)
        assertFalse(pager.state.value.endReached)
    }

    @Test fun `lo borrado en otro sitio desaparece al ponerse al dia`() = runTest {
        var gone = false
        val pager = pager { if (gone) page(41).filter { it.id != 40L } + post(21) else page(40) }
        gone = true
        pager.load(); advanceUntilIdle()
        assertFalse(40L in pager.ids)
    }

    @Test fun `una pagina que llega cuando la lista ya es otra no se cuela`() = runTest {
        val late = CompletableDeferred<List<FeedPost>>()
        var newest = 40L
        val pager = pager { before -> if (before == null) page(newest) else late.await() }
        pager.loadMore()
        newest = 100
        pager.load(); advanceUntilIdle()
        late.complete(page(20)); advanceUntilIdle()
        assertEquals((100L downTo 81L).toList(), pager.ids)
        assertFalse(pager.state.value.loadingMore)
    }

    @Test fun `sin red y con algo que ensenar la lista se queda`() = runTest {
        var down = false
        val pager = pager { if (down) throw UnknownHostException() else listOf(post(1)) }
        down = true
        pager.load(pulled = true); advanceUntilIdle()
        assertEquals(listOf(1L), pager.ids)
        assertFalse(pager.state.value.refreshing)
        assertFalse(pager.state.value.offline)
    }

    @Test fun `sin red y sin nada se dice que no hay conexion`() = runTest {
        val pager = pager { throw UnknownHostException() }
        assertTrue(pager.state.value.offline)
        assertNull(pager.state.value.error)
    }

    @Test fun `otro fallo sin nada que ensenar se explica`() = runTest {
        val pager = pager { throw IllegalStateException("x") }
        assertNotNull(pager.state.value.error)
    }

    @Test fun `solo se quita de la lista lo que se ha borrado de verdad`() = runTest {
        coEvery { delete(1) } throws RuntimeException("500")
        coEvery { delete(2) } returns Unit
        val pager = pager { listOf(post(2), post(1)) }
        val results = mutableListOf<Boolean>()
        pager.delete(post(1)) { results += it }; advanceUntilIdle()
        pager.delete(post(2)) { results += it }; advanceUntilIdle()
        assertEquals(listOf(false, true), results)
        assertEquals(listOf(1L), pager.ids)
    }

    @Test fun `los comentarios no bajan de cero`() {
        assertEquals(1, post(1).withComments(1).commentCount)
        assertEquals(0, post(1).withComments(-1).commentCount)
    }
}
