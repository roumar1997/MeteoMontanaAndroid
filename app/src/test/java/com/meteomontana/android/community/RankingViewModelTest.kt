package com.meteomontana.android.community

import com.meteomontana.android.EsTextSource
import com.meteomontana.android.domain.model.TopContributor
import com.meteomontana.android.domain.usecase.social.GetTopContributorsUseCase
import com.meteomontana.android.ui.screens.community.RankingScope
import com.meteomontana.android.ui.screens.community.RankingViewModel
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class RankingViewModelTest {
    init { EsTextSource.install() }

    private val get: GetTopContributorsUseCase = mockk()

    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun person(uid: String) = mockk<TopContributor> { io.mockk.every { this@mockk.uid } returns uid }

    @Test fun `de siempre y los seis ultimos meses, tambien al cambiar de ano`() {
        val months = RankingScope.options(YearMonth.of(2026, 2)).map { it.month }
        assertEquals(listOf(null, YearMonth.of(2026, 2), YearMonth.of(2026, 1), YearMonth.of(2025, 12)), months.take(4))
        assertEquals(7, months.size)
    }

    @Test fun `lo que llega tarde de un mes no sale en otro`() = runTest {
        coEvery { get(any(), null, null) } coAnswers { delay(1000); listOf(person("siempre")) }
        coEvery { get(any(), any<Int>(), any<Int>()) } returns listOf(person("mes"))
        val vm = RankingViewModel(get)
        testScheduler.runCurrent()
        vm.select(vm.scopes[1]); advanceUntilIdle()
        assertEquals(listOf("mes"), vm.state.value.people?.map { it.uid })
    }

    @Test fun `un fallo se dice y al reintentar se arregla`() = runTest {
        coEvery { get(any(), any(), any()) } throws RuntimeException("500") andThen emptyList()
        val vm = RankingViewModel(get); advanceUntilIdle()
        assertNotNull(vm.state.value.error)
        vm.refresh(); advanceUntilIdle()
        assertNull(vm.state.value.error)
        assertEquals(emptyList<TopContributor>(), vm.state.value.people)
    }
}
