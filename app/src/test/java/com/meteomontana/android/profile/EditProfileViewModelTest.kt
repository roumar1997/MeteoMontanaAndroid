package com.meteomontana.android.profile

import com.meteomontana.android.EsTextSource
import com.meteomontana.android.data.api.dto.UpdateProfileRequest
import com.meteomontana.android.domain.model.PrivateProfile
import com.meteomontana.android.domain.usecase.profile.GetMyProfileUseCase
import com.meteomontana.android.domain.usecase.profile.UpdateMyProfileUseCase
import com.meteomontana.android.ui.screens.profile.EditProfileViewModel
import com.meteomontana.android.domain.usecase.profile.Gender
import com.meteomontana.android.domain.usecase.profile.ProfileForm
import io.mockk.coEvery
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import androidx.lifecycle.SavedStateHandle
import org.junit.Test

/** Editar perfil: lo que se manda y que un fallo nunca se lleve lo escrito. */
@OptIn(ExperimentalCoroutinesApi::class)
class EditProfileViewModelTest {
    init { EsTextSource.install() }

    private val get: GetMyProfileUseCase = mockk()
    private val update: UpdateMyProfileUseCase = mockk()
    private val profile = PrivateProfile(
        uid = "me", email = "e", username = "yo", displayName = "Yo", photoUrl = null,
        bio = "hola", topGrade = null, isPublic = true, isAdmin = false, isPremium = false
    )

    @Before fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        coEvery { get() } returns profile
    }

    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `al abrir sale lo que ya tengo`() = runTest {
        val vm = EditProfileViewModel(get, update, SavedStateHandle()); advanceUntilIdle()
        assertEquals(ProfileForm("Yo", "yo", "hola", isPrivate = false, gender = Gender.UNSPECIFIED), vm.state.value.form)
    }

    /** Al salir a por la foto Android puede cerrar la app: lo escrito tiene que seguir al volver. */
    @Test fun `lo escrito sobrevive a que Android cierre la app`() = runTest {
        val saved = SavedStateHandle()
        val vm = EditProfileViewModel(get, update, saved); advanceUntilIdle()
        org.junit.Assert.assertFalse(vm.state.value.changed)
        vm.edit { copy(name = "Ana") }
        org.junit.Assert.assertTrue(vm.state.value.changed)
        val again = EditProfileViewModel(get, update, saved); advanceUntilIdle()
        assertEquals("Ana", again.state.value.form.name)
    }

    @Test fun `sin conexion se dice y se puede reintentar`() = runTest {
        coEvery { get() } throws RuntimeException("500")
        val vm = EditProfileViewModel(get, update, SavedStateHandle()); advanceUntilIdle()
        assertNotNull(vm.state.value.error)
        coEvery { get() } returns profile
        vm.load(); advanceUntilIdle()
        assertNull(vm.state.value.error)
        assertEquals("Yo", vm.state.value.form.name)
    }

    @Test fun `guardar manda lo escrito, la biografia vacia y no indicar el genero`() = runTest {
        val sent = slot<UpdateProfileRequest>()
        coEvery { update(capture(sent)) } returns profile
        val vm = EditProfileViewModel(get, update, SavedStateHandle()); advanceUntilIdle()
        vm.edit { copy(name = " Ana ", bio = "", isPrivate = true) }
        vm.save(); advanceUntilIdle()
        assertTrue(vm.state.value.saved)
        assertEquals(UpdateProfileRequest(username = "yo", displayName = "Ana", bio = "", isPublic = false, gender = "UNSPECIFIED"), sent.captured)
    }

    @Test fun `si no se puede guardar, lo escrito sigue ahi`() = runTest {
        coEvery { update(any()) } throws RuntimeException("no")
        val vm = EditProfileViewModel(get, update, SavedStateHandle()); advanceUntilIdle()
        vm.edit { copy(name = "Ana") }
        vm.save(); advanceUntilIdle()
        assertEquals("Ana", vm.state.value.form.name)
        assertNotNull(vm.state.value.failure)
        assertFalse(vm.state.value.saved)
    }

    @Test fun `cambiar la foto no pisa lo que se esta escribiendo`() = runTest {
        val vm = EditProfileViewModel(get, update, SavedStateHandle()); advanceUntilIdle()
        vm.edit { copy(bio = "a medias") }
        coEvery { get() } returns profile.copy(photoUrl = "nueva")
        vm.photoChanged(); advanceUntilIdle()
        assertEquals("nueva", vm.state.value.profile?.photoUrl)
        assertEquals("a medias", vm.state.value.form.bio)
    }

    @Test fun `el usuario va en minusculas y sin espacios`() = assertEquals("ana_roca", ProfileForm.cleanUsername("Ana Roca"))
}
