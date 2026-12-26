package com.meteomontana.android.community

import android.content.Context
import android.content.SharedPreferences
import com.meteomontana.android.EsTextSource
import com.meteomontana.android.domain.model.FeedPost
import com.meteomontana.android.domain.usecase.feed.FeedScope
import com.meteomontana.android.domain.usecase.feed.GetFeedPageUseCase
import com.meteomontana.android.domain.usecase.feed.FeedFilter
import com.meteomontana.android.domain.usecase.feed.FeedPages
import com.meteomontana.android.ui.screens.community.FeedTab
import com.meteomontana.android.ui.screens.community.FeedViewModel
import com.meteomontana.android.ui.screens.community.feedShareSender
import com.meteomontana.android.ui.screens.share.ShareSender
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Las vistas del Feed: cada una con su lista, y el filtro y la vista que se recuerdan. */
@OptIn(ExperimentalCoroutinesApi::class)
class FeedViewModelTest {
    init { EsTextSource.install() }

    private val editor: SharedPreferences.Editor = mockk(relaxed = true) { every { putString(any(), any()) } returns this }
    private val prefs: SharedPreferences = mockk { every { getString(any(), any()) } returns null; every { edit() } returns editor }
    private val context: Context = mockk { every { getSharedPreferences(any(), any()) } returns prefs }
    private val getFeedPage: GetFeedPageUseCase = mockk()

    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm() = FeedViewModel(context, getFeedPage, mockk(), com.meteomontana.android.domain.social.FollowStore(mockk(relaxed = true)) { "me" })
    private fun FeedViewModel.ids(tab: FeedTab) = pager(tab)!!.state.value.posts.map { it.id }

    @Test fun `lo que llega tarde de una vista no sale en otra`() = runTest {
        val late = CompletableDeferred<List<FeedPost>>()
        coEvery { getFeedPage(FeedScope.ALL, any(), any(), any()) } coAnswers { late.await() }
        coEvery { getFeedPage(FeedScope.MINE, any(), any(), any()) } returns listOf(post(7, mine = true))
        val vm = vm(); advanceUntilIdle()
        vm.selectTab(FeedTab.MINE); advanceUntilIdle()
        late.complete(listOf(post(9))); advanceUntilIdle()
        assertEquals(listOf(7L), vm.ids(FeedTab.MINE))
        assertEquals(listOf(9L), vm.ids(FeedTab.ALL))
    }

    @Test fun `si una vista falla no ensena lo de otra`() = runTest {
        coEvery { getFeedPage(FeedScope.ALL, any(), any(), any()) } returns listOf(post(1))
        coEvery { getFeedPage(FeedScope.MINE, any(), any(), any()) } throws java.net.UnknownHostException()
        val vm = vm(); advanceUntilIdle()
        vm.selectTab(FeedTab.MINE); advanceUntilIdle()
        assertTrue(vm.ids(FeedTab.MINE).isEmpty())
        assertTrue(vm.pager(FeedTab.MINE)!!.state.value.offline)
    }

    @Test fun `la clasificacion no pide publicaciones`() = runTest {
        coEvery { getFeedPage(any(), any(), any(), any()) } returns listOf(post(1))
        val vm = vm(); advanceUntilIdle()
        vm.selectTab(FeedTab.RANKING); advanceUntilIdle()
        assertNull(vm.pager(FeedTab.RANKING))
        coVerify(exactly = 1) { getFeedPage(any(), any(), any(), any()) }
        verify { editor.putString("tab", "RANKING") }
    }

    @Test fun `el filtro separa lo que se hace de lo que se anade`() {
        val posts = listOf(post(4), post(3, kind = "PROJECT_DONE"), post(2, kind = "NEW_BLOCK"), post(1, kind = "NEW_LINE"))
        assertEquals(listOf(4L, 3L), FeedPages.shown(posts, FeedFilter.SENDS, emptySet(), emptySet()).map { it.id })
        assertEquals(listOf(2L, 1L), FeedPages.shown(posts, FeedFilter.NEW_BLOCKS, emptySet(), emptySet()).map { it.id })
        assertEquals(listOf(3L, 2L, 1L), FeedPages.shown(posts, FeedFilter.ALL, setOf("FEED_POST:4"), emptySet()).map { it.id })
    }

    @Test fun `al compartir solo sale el nombre de quien tiene el perfil publico`() {
        val other = feedShareSender(post(1, author = ana.copy(isPublic = true))) as ShareSender.Other
        assertEquals("@ana", other.person?.name)
        assertNull((feedShareSender(post(1, author = ana.copy(isPublic = false))) as ShareSender.Other).person)
        assertNull((feedShareSender(post(1, kind = "NEW_BLOCK", author = ana.copy(isPublic = true))) as ShareSender.Other).person)
        assertEquals(ShareSender.Me(setOf("l1")), feedShareSender(post(1, mine = true)))
    }
}
