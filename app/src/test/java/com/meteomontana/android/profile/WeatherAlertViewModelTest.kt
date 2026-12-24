package com.meteomontana.android.profile

import com.meteomontana.android.EsTextSource
import com.meteomontana.android.data.saved.CachedSchoolsRepository
import com.meteomontana.android.domain.model.SchoolAlerts
import com.meteomontana.android.domain.model.WeekendAlert
import com.meteomontana.android.domain.port.LocationProvider
import com.meteomontana.android.domain.usecase.profile.GetSchoolAlertsUseCase
import com.meteomontana.android.domain.usecase.profile.GetWeekendAlertUseCase
import com.meteomontana.android.domain.usecase.profile.UpdateSchoolAlertsUseCase
import com.meteomontana.android.domain.usecase.profile.UpdateWeekendAlertUseCase
import com.meteomontana.android.ui.screens.profile.WeatherAlertViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Alerta de tiempo: guardar nunca puede borrar unos ajustes que no se han llegado a ver. */
@OptIn(ExperimentalCoroutinesApi::class)
class WeatherAlertViewModelTest {
    init { EsTextSource.install() }

    private val get: GetWeekendAlertUseCase = mockk()
    private val update: UpdateWeekendAlertUseCase = mockk()
    private val getSchools: GetSchoolAlertsUseCase = mockk()
    private val updateSchools: UpdateSchoolAlertsUseCase = mockk()
    private val catalog: CachedSchoolsRepository = mockk()
    private val location: LocationProvider = mockk()
    private val saved = WeekendAlert(enabled = true, notifyDay = 4, notifyHour = 20, schoolIds = listOf("zarza"))

    @Before fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        coEvery { get() } returns saved
        coEvery { getSchools() } returns SchoolAlerts()
        coEvery { catalog.load() } returns emptyList()
        coEvery { update(any()) } answers { firstArg() }
        coEvery { updateSchools(any()) } answers { firstArg() }
        coEvery { location.current() } returns null
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm() = WeatherAlertViewModel(get, update, getSchools, updateSchools, catalog, location)

    @Test fun `si no se sabe lo guardado no se deja guardar encima`() = runTest {
        coEvery { get() } throws RuntimeException("500")
        val vm = vm(); advanceUntilIdle()
        assertNotNull(vm.state.value.error)
        vm.save(); advanceUntilIdle()
        coVerify(exactly = 0) { update(any()) }
    }

    @Test fun `sin el catalogo las escuelas elegidas no se pierden`() = runTest {
        coEvery { catalog.load() } throws RuntimeException("sin red")
        val sent = slot<WeekendAlert>()
        coEvery { update(capture(sent)) } returns saved
        val vm = vm(); advanceUntilIdle()
        vm.save(); advanceUntilIdle()
        assertEquals(listOf("zarza"), sent.captured.schoolIds)
        assertTrue(vm.state.value.saved)
    }

    @Test fun `en un servidor sin los avisos nuevos no se ofrecen ni se mandan`() = runTest {
        coEvery { getSchools() } throws RuntimeException("404")
        val vm = vm(); advanceUntilIdle()
        assertNull(vm.state.value.schools)
        vm.save(); advanceUntilIdle()
        assertTrue(vm.state.value.saved)
        coVerify(exactly = 0) { updateSchools(any()) }
    }

    @Test fun `los avisos de escuela solo se mandan si cambian`() = runTest {
        val vm = vm(); advanceUntilIdle()
        vm.editSchools { copy(dry = true) }
        vm.save(); advanceUntilIdle()
        coVerify(exactly = 1) { updateSchools(SchoolAlerts(dry = true)) }
    }

    @Test fun `encendida y sin escuelas ni dias se explica que falta`() = runTest {
        val vm = vm(); advanceUntilIdle()
        vm.remove("zarza"); vm.save(); advanceUntilIdle()
        assertNotNull(vm.state.value.failure)
        vm.dismissFailure(); vm.add("pedriza")
        vm.state.value.alert!!.alertDays.forEach(vm::toggleDay)
        vm.save(); advanceUntilIdle()
        assertNotNull(vm.state.value.failure)
        coVerify(exactly = 0) { update(any()) }
    }

    @Test fun `cerca de mi sin GPS usa el ultimo sitio y sin ninguno avisa`() = runTest {
        val vm = vm(); advanceUntilIdle()
        vm.setNearby(true); vm.save(); advanceUntilIdle()
        assertNotNull(vm.state.value.failure)
        coEvery { get() } returns saved.copy(mode = "NEARBY", radiusKm = 25, lat = 40.0, lon = -4.0)
        val sent = slot<WeekendAlert>()
        coEvery { update(capture(sent)) } returns saved
        val other = vm(); advanceUntilIdle()
        other.save(); advanceUntilIdle()
        assertEquals(40.0, sent.captured.lat)
        assertEquals(25, sent.captured.radiusKm)
    }
}
