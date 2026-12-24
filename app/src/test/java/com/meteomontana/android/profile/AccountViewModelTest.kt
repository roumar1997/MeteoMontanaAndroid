package com.meteomontana.android.profile

import com.meteomontana.android.data.auth.AuthManager
import com.meteomontana.android.domain.usecase.profile.DeleteMyAccountUseCase
import com.meteomontana.android.ui.screens.profile.AccountViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Borrar la cuenta: la sesión solo se cierra si de verdad se ha borrado. */
@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModelTest {
    private val delete = mockk<DeleteMyAccountUseCase>()
    private val auth = mockk<AuthManager>(relaxed = true)

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm() = AccountViewModel(mockk(relaxed = true), mockk(relaxed = true), delete, auth)

    @Test fun `si falla sigue la sesion y se avisa`() = runTest {
        coEvery { delete() } throws java.io.IOException()
        val vm = vm()
        vm.deleteAccount()
        assertTrue(vm.state.value.deleteFailed)
        assertFalse(vm.state.value.deleting)
        coVerify(exactly = 0) { auth.signOut() }
    }

    @Test fun `si se borra se cierra la sesion`() = runTest {
        coEvery { delete() } returns Unit
        val vm = vm()
        vm.deleteAccount()
        assertFalse(vm.state.value.deleteFailed)
        coVerify(exactly = 1) { auth.signOut() }
    }
}
