package com.meteomontana.android.radar

import android.graphics.Bitmap
import com.meteomontana.android.EsTextSource
import com.meteomontana.android.domain.model.RadarBounds
import com.meteomontana.android.domain.usecase.radar.GetRadarFramesUseCase
import com.meteomontana.android.ui.screens.radar.RadarDay
import com.meteomontana.android.ui.screens.radar.RadarFrameStore
import com.meteomontana.android.ui.screens.radar.RadarFrameUi
import com.meteomontana.android.ui.screens.radar.RadarViewModel
import com.meteomontana.android.ui.screens.radar.isRadarNow
import com.meteomontana.android.ui.screens.radar.mergeFrames
import com.meteomontana.android.ui.screens.weather.ScoredSchoolsSource
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** El radar: cada día con sus imágenes, y «ahora» solo si es de ahora. */
@OptIn(ExperimentalCoroutinesApi::class)
class RadarViewModelTest {
    init { EsTextSource.install() }

    private val dispatcher = StandardTestDispatcher()
    private val getFrames: GetRadarFramesUseCase = mockk()
    private val store: RadarFrameStore = mockk()
    private val schools: ScoredSchoolsSource = mockk()
    private val today = LocalDate.now(ZoneId.of("Europe/Madrid"))
    private val todayKey = today.format(DateTimeFormatter.ofPattern("yyyyMMdd"))
    private val yesterdayKey = today.minusDays(1).format(DateTimeFormatter.ofPattern("yyyyMMdd"))

    private fun film(vararg ts: String) = com.meteomontana.android.domain.model.RadarFrames(
        "es", RadarBounds(44.0, -10.0, 35.0, 5.0), ts.map { com.meteomontana.android.domain.model.RadarFrameRef(it, "${today}T00:00") }
    )

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { schools.load() } returns emptyFlow()
        coEvery { store.load(any(), any()) } returns mockk<Bitmap>()
        coEvery { store.prune() } returns Unit
        coEvery { getFrames(date = todayKey) } returns film("h1", "h2")
        coEvery { getFrames(date = yesterdayKey) } returns film("a1", "a2", "a3")
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm() = RadarViewModel(getFrames, store, schools)

    @Test fun `baja las imagenes de hoy y queda listo`() = runTest {
        val vm = vm(); vm.refresh(); advanceUntilIdle()
        assertTrue(vm.state.value.ready)
        assertEquals(listOf("h1", "h2"), vm.state.value.frames.map { it.ts })
    }

    @Test fun `al pasar a ayer no se ven las imagenes de hoy`() = runTest {
        val vm = vm(); vm.refresh(); advanceUntilIdle()
        vm.choose(RadarDay.AYER)
        assertTrue(vm.state.value.frames.isEmpty())
        advanceUntilIdle()
        assertEquals(3, vm.state.value.frames.size)
    }

    @Test fun `una respuesta tardia de hoy no pisa a ayer`() = runTest {
        coEvery { getFrames(date = todayKey) } coAnswers { delay(5_000); film("h1", "h2") }
        val vm = vm(); vm.refresh(); vm.choose(RadarDay.AYER); advanceUntilIdle()
        assertEquals(RadarDay.AYER, vm.state.value.day)
        assertEquals("a1", vm.state.value.frames.first().ts)
    }

    @Test fun `una imagen que no llega se salta`() = runTest {
        coEvery { store.load(any(), "h1") } returns null
        val vm = vm(); vm.refresh(); advanceUntilIdle()
        assertEquals(listOf("h2"), vm.state.value.frames.map { it.ts })
    }

    @Test fun `si falla se avisa y se puede reintentar`() = runTest {
        coEvery { getFrames(date = todayKey) } throws java.net.UnknownHostException()
        val vm = vm(); vm.refresh(); advanceUntilIdle()
        assertNotNull(vm.state.value.error)
        coEvery { getFrames(date = todayKey) } returns film("h1")
        vm.retry(); advanceUntilIdle()
        assertTrue(vm.state.value.ready)
    }

    @Test fun `ahora es de hace un rato, no de hace horas`() {
        val now = LocalDateTime.parse("2026-12-24T18:00")
        assertTrue(isRadarNow("2026-12-24T17:40", now))
        assertFalse(isRadarNow("2026-12-24T09:40", now))
    }

    @Test fun `las imagenes que ya se tenian no se bajan otra vez`() {
        val bitmap: Bitmap = mockk()
        val merged = mergeFrames(listOf(RadarFrameUi("a", ""), RadarFrameUi("b", "")), listOf(RadarFrameUi("a", "", bitmap)))
        assertSame(bitmap, merged[0].bitmap)
        assertEquals(null, merged[1].bitmap)
    }
}
